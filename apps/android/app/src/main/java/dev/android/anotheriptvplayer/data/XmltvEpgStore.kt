package dev.android.anotheriptvplayer.data

import android.content.Context
import android.util.Log
import android.util.Xml
import dev.android.anotheriptvplayer.model.Playlist
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.IOException
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit

/** One programme in a channel's guide. */
data class EpgItem(
    val title: String,
    val description: String,
    val startMs: Long,
    val endMs: Long,
)

/**
 * Programme guide read from an XMLTV file (`xmltv.php`), used when the panel's
 * per-channel `get_short_epg` has nothing for a channel.
 *
 * The file covers every channel and can be tens of megabytes, so it is
 * downloaded once into the cache dir, parsed in a single streaming pass, and
 * only the programmes from now to [WINDOW_MS] ahead are kept in memory. The
 * build runs on an app-level scope so quickly switching channels never aborts
 * or repeats it.
 */
class XmltvEpgStore(context: Context) {

    private val cacheDir = context.applicationContext.cacheDir
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .callTimeout(5, TimeUnit.MINUTES)
            .build()
    }

    private class Index(val playlistId: String, val builtAt: Long, val byChannel: Map<String, List<EpgItem>>)

    private var index: Index? = null
    private var pending: Deferred<Index?>? = null
    private var pendingFor: String? = null

    /** Current and upcoming programmes for [epgChannelId], earliest first. Empty on any failure. */
    suspend fun programmes(playlist: Playlist, epgChannelId: String?): List<EpgItem> {
        if (epgChannelId.isNullOrBlank()) return emptyList()
        val idx = indexFor(playlist).await() ?: return emptyList()
        val now = System.currentTimeMillis()
        return idx.byChannel[epgChannelId.trim().lowercase()].orEmpty().filter { it.endMs > now }
    }

    @Synchronized
    private fun indexFor(playlist: Playlist): Deferred<Index?> {
        val now = System.currentTimeMillis()
        index?.takeIf { it.playlistId == playlist.id && now - it.builtAt < MAX_AGE_MS }?.let {
            return scope.async { it }
        }
        pending?.takeIf { pendingFor == playlist.id && it.isActive }?.let { return it }
        val job = scope.async { build(playlist) }
        pending = job
        pendingFor = playlist.id
        return job
    }

    private fun build(playlist: Playlist): Index? {
        val file = File(cacheDir, "xmltv_${playlist.id}.xml")
        val stale = !file.exists() || System.currentTimeMillis() - file.lastModified() > MAX_AGE_MS
        if (stale && !download(playlist, file) && !file.exists()) return null
        return try {
            val idx = Index(playlist.id, System.currentTimeMillis(), parse(file))
            synchronized(this) { index = idx }
            idx
        } catch (e: Exception) {
            Log.w(TAG, "XMLTV parse failed: ${e.javaClass.simpleName}")
            null
        }
    }

    /** Never logs the URL: it carries the account password. */
    private fun download(playlist: Playlist, target: File): Boolean {
        val base = DefaultXtreamConfig.EPG_URL.ifBlank {
            playlist.serverUrl.trim().trimEnd('/') + "/xmltv.php"
        }
        val url = base.toHttpUrlOrNull()?.newBuilder()
            ?.addQueryParameter("username", playlist.username.trim())
            ?.addQueryParameter("password", playlist.password.trim())
            ?.build() ?: return false
        val tmp = File(cacheDir, "${target.name}.part")
        return try {
            client.newCall(Request.Builder().url(url).get().build()).execute().use { response ->
                if (!response.isSuccessful) return false
                val body = response.body ?: return false
                body.byteStream().use { input -> tmp.outputStream().use { input.copyTo(it) } }
            }
            tmp.renameTo(target) || run { target.delete(); tmp.renameTo(target) }
        } catch (e: IOException) {
            Log.w(TAG, "XMLTV download failed: ${e.javaClass.simpleName}")
            tmp.delete()
            false
        }
    }

    private fun parse(file: File): Map<String, List<EpgItem>> {
        val now = System.currentTimeMillis()
        val horizon = now + WINDOW_MS
        val out = HashMap<String, MutableList<EpgItem>>()
        file.inputStream().buffered().use { input ->
            val parser = Xml.newPullParser()
            parser.setInput(input, null)
            var inProgramme = false
            var channel = ""
            var start = 0L
            var stop = 0L
            var title = ""
            var desc = ""
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> when (parser.name) {
                        "programme" -> {
                            inProgramme = true
                            channel = parser.getAttributeValue(null, "channel").orEmpty().trim().lowercase()
                            start = parseTime(parser.getAttributeValue(null, "start"))
                            stop = parseTime(parser.getAttributeValue(null, "stop"))
                            title = ""
                            desc = ""
                        }
                        "title" -> if (inProgramme && title.isEmpty()) title = parser.nextText().trim()
                        "desc" -> if (inProgramme && desc.isEmpty()) desc = parser.nextText().trim()
                    }
                    XmlPullParser.END_TAG -> if (parser.name == "programme") {
                        inProgramme = false
                        if (channel.isNotEmpty() && title.isNotEmpty() && start > 0 && stop > now && start < horizon) {
                            out.getOrPut(channel) { ArrayList() }.add(EpgItem(title, desc, start, stop))
                        }
                    }
                }
                event = parser.next()
            }
        }
        return out.mapValues { (_, items) -> items.sortedBy { it.startMs } }
    }

    /** XMLTV times look like `20261101235500 +0100`; a missing offset is read as UTC. */
    private fun parseTime(raw: String?): Long {
        if (raw.isNullOrBlank()) return 0
        return try {
            val parts = raw.trim().split(' ')
            val local = LocalDateTime.parse(parts[0].take(14), TIME_FORMAT)
            val offset = parts.getOrNull(1)?.takeIf { it.length == 5 }
                ?.let { ZoneOffset.of(it.substring(0, 3) + ":" + it.substring(3)) }
                ?: ZoneOffset.UTC
            local.toInstant(offset).toEpochMilli()
        } catch (e: Exception) {
            0
        }
    }

    private companion object {
        const val TAG = "XmltvEpgStore"
        const val MAX_AGE_MS = 6 * 60 * 60 * 1000L
        const val WINDOW_MS = 24 * 60 * 60 * 1000L
        val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMddHHmmss")
    }
}
