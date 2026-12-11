package dev.android.anotheriptvplayer.ui.dashboard

import android.util.Base64
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.android.anotheriptvplayer.AnotherIptvPlayerApp
import dev.android.anotheriptvplayer.data.EpgItem
import dev.android.anotheriptvplayer.data.PlaybackUrlBuilder
import dev.android.anotheriptvplayer.data.XmltvEpgStore
import dev.android.anotheriptvplayer.data.local.LiveStreamEntity
import dev.android.anotheriptvplayer.model.Playlist
import dev.android.anotheriptvplayer.model.PlaylistKind
import dev.android.anotheriptvplayer.networking.XtreamApiClient
import dev.android.anotheriptvplayer.networking.XtreamEpgListing
import dev.android.anotheriptvplayer.player.MPVPlayer
import dev.android.anotheriptvplayer.player.MPVSurfaceView
import dev.android.anotheriptvplayer.ui.LocalPlaylistRepository
import dev.android.anotheriptvplayer.ui.components.PlaylistSourceTag
import dev.android.anotheriptvplayer.ui.theme.SmartersAccent
import dev.android.anotheriptvplayer.ui.theme.SmartersAccentSoft
import kotlinx.coroutines.CancellationException
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private sealed interface EpgState {
    data object Loading : EpgState
    data object Empty : EpgState
    data class Loaded(val items: List<EpgItem>) : EpgState
}

/**
 * Right-hand pane of the Live list: a small live preview of the selected
 * channel on top and its programme guide below. Clicking the video (or the
 * fullscreen button) hands over to the full player.
 *
 * The preview owns its own [MPVPlayer], created when a channel is first
 * selected and disposed when the pane leaves composition (switching tabs,
 * opening the full player).
 */
@Composable
fun LivePreviewPane(
    playlistId: String,
    channel: LiveStreamEntity?,
    onOpenFullscreen: (playlistId: String, streamId: Int) -> Unit,
    modifier: Modifier = Modifier,
    directStreamUrl: String? = null,
    sourceTag: String? = null,
) {
    val repository = LocalPlaylistRepository.current
    val effectivePlaylistId = channel?.playlistId ?: playlistId
    var playlist by remember(effectivePlaylistId) { mutableStateOf<Playlist?>(null) }
    LaunchedEffect(effectivePlaylistId) { playlist = repository.find(effectivePlaylistId) }

    val loadedPlaylist = playlist
    if (channel == null || loadedPlaylist == null) {
        Box(
            modifier = modifier
                .fillMaxHeight()
                .background(Color(0x99000000)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "Select a channel to preview",
                color = Color.White.copy(alpha = 0.7f),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(16.dp),
            )
        }
        return
    }

    val context = LocalContext.current
    val xmltv = remember { (context.applicationContext as AnotherIptvPlayerApp).xmltvEpgStore }
    val player = remember { runCatching { MPVPlayer(context.applicationContext) }.getOrNull() }
    DisposableEffect(player) { onDispose { player?.dispose() } }

    // Don't keep playing audio while the app is in the background.
    var stopped by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        stopped = true
        player?.pause()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        if (stopped) {
            stopped = false
            player?.play()
        }
    }

    LaunchedEffect(channel.streamId, loadedPlaylist, directStreamUrl) {
        val url = directStreamUrl ?: PlaybackUrlBuilder(loadedPlaylist).liveUrl(channel.streamId, extension = "ts")
        player?.load(
            url = url,
            play = true,
            liveLowLatency = true,
        )
    }

    var epg by remember { mutableStateOf<EpgState>(EpgState.Loading) }
    LaunchedEffect(channel.streamId, loadedPlaylist) {
        epg = EpgState.Loading
        epg = loadEpg(xmltv, loadedPlaylist, channel)
    }

    fun openFullscreen() {
        // Stop the preview first so two streams never overlap.
        player?.pause()
        onOpenFullscreen(channel.playlistId, channel.streamId)
    }

    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(Color(0x99000000)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.5f)
                .background(Color.Black)
                .clickable(onClick = ::openFullscreen),
        ) {
            if (player != null) {
                MPVSurfaceView(player)
                val established by player.isPlaybackEstablished.collectAsStateWithLifecycle()
                val failure by player.playbackFailureMessage.collectAsStateWithLifecycle()
                when {
                    failure != null -> Text(
                        text = "Preview unavailable",
                        color = Color.White.copy(alpha = 0.8f),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.align(Alignment.Center),
                    )
                    !established -> CircularProgressIndicator(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(28.dp),
                        strokeWidth = 2.dp,
                    )
                }
            }
            IconButton(
                onClick = ::openFullscreen,
                modifier = Modifier.align(Alignment.BottomEnd),
            ) {
                Icon(Icons.Default.Fullscreen, contentDescription = "Full screen", tint = Color.White)
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.5f)
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "LIVE",
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(SmartersAccent)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
                if (!sourceTag.isNullOrBlank()) {
                    Spacer(Modifier.width(6.dp))
                    PlaylistSourceTag(tag = sourceTag)
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = channel.name,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Spacer(Modifier.size(6.dp))
            when (val state = epg) {
                EpgState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                }
                EpgState.Empty -> Text(
                    text = "No programme information",
                    color = Color.White.copy(alpha = 0.7f),
                    style = MaterialTheme.typography.bodySmall,
                )
                is EpgState.Loaded -> LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    itemsIndexed(state.items) { index, item ->
                        EpgRow(item, isCurrent = index == 0 && item.startMs <= System.currentTimeMillis())
                    }
                }
            }
        }
    }
}

@Composable
private fun EpgRow(item: EpgItem, isCurrent: Boolean) {
    Column {
        Text(
            text = "${formatTime(item.startMs)} - ${formatTime(item.endMs)}",
            color = SmartersAccentSoft,
            style = MaterialTheme.typography.labelSmall,
        )
        Text(
            text = item.title,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
        )
        if (isCurrent && item.description.isNotBlank()) {
            Text(
                text = item.description,
                color = Color.White.copy(alpha = 0.7f),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

private val timeFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a")

private fun formatTime(epochMs: Long): String =
    timeFormat.format(Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()))

/**
 * Current and upcoming programmes. Tries the panel's per-channel guide first,
 * then the XMLTV file; any failure or empty guide is [EpgState.Empty].
 */
private suspend fun loadEpg(
    xmltv: XmltvEpgStore,
    playlist: Playlist,
    channel: LiveStreamEntity,
): EpgState {
    val now = System.currentTimeMillis()
    val fromPanel = if (playlist.kind == PlaylistKind.XTREAM && channel.streamId > 0) {
        try {
            XtreamApiClient(playlist).getShortEpg(channel.streamId).epgListings
                .mapNotNull { it.toItem() }
                .filter { it.endMs > now }
                .sortedBy { it.startMs }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList()
        }
    } else {
        emptyList()
    }
    if (fromPanel.isNotEmpty()) return EpgState.Loaded(fromPanel)

    val fromXmltv = xmltv.programmes(playlist, channel.epgChannelId)
    return if (fromXmltv.isEmpty()) EpgState.Empty else EpgState.Loaded(fromXmltv.take(8))
}

private fun XtreamEpgListing.toItem(): EpgItem? {
    val start = startTimestamp?.toLongOrNull() ?: return null
    val stop = stopTimestamp?.toLongOrNull() ?: return null
    val title = decodeBase64(title).ifBlank { return null }
    return EpgItem(title, decodeBase64(description), start * 1000, stop * 1000)
}

/** Providers send base64 text; fall back to the raw value if it isn't. */
private fun decodeBase64(value: String?): String {
    if (value.isNullOrBlank()) return ""
    return try {
        String(Base64.decode(value, Base64.DEFAULT), Charsets.UTF_8).trim()
    } catch (e: IllegalArgumentException) {
        value.trim()
    }
}
