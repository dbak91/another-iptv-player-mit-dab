package dev.android.anotheriptvplayer.data

import android.content.Context
import android.net.Uri
import dev.android.anotheriptvplayer.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File

/** Bundled club/app emblem asset discovered under `assets/logos/`. */
data class LogoPreset(
    val uri: String,
    val label: String,
)

/** Where the runtime app emblem (home screen & launch splash) comes from. */
sealed interface LogoSource {
    /** Bundled `R.drawable.badge`. */
    data object Default : LogoSource
    data class Preset(val uri: String, val label: String) : LogoSource
    data class LocalFile(val file: File) : LogoSource

    /** Model passed to Compose / Coil (`R.drawable.badge`, asset URI, or private [File]). */
    fun toDisplayModel(): Any = when (this) {
        Default -> R.drawable.badge
        is Preset -> uri
        is LocalFile -> file
    }
}

/**
 * Holds the user-chosen app logo / club emblem shown on the home tile screen,
 * login card, and in-app startup splash overlay on restart.
 *
 * Mirrors [BackgroundStore]: shares the `"appearance"` prefs file, discovers
 * bundled presets under `assets/logos/`, and copies user-picked files into
 * app-private storage under unique timestamped names so Coil never serves a
 * stale cached copy. Uploaded square images on a plain white background can
 * automatically have their white background cut out via [LogoCutout].
 */
class LogoStore(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** Built-in emblem presets from `assets/logos/`, sorted by file name. */
    val presets: List<LogoPreset> by lazy {
        appContext.assets.list(PRESET_DIR).orEmpty()
            .filter { name -> IMAGE_EXTENSIONS.any { name.endsWith(it, ignoreCase = true) } }
            .sorted()
            .map { name ->
                LogoPreset(
                    uri = "$ASSET_URI_PREFIX$PRESET_DIR/$name",
                    label = formatPresetLabel(name),
                )
            }
    }

    private val _source = MutableStateFlow(loadInitialSource())
    val source: StateFlow<LogoSource> = _source.asStateFlow()

    private val _displayModel = MutableStateFlow(_source.value.toDisplayModel())
    val displayModel: StateFlow<Any> = _displayModel.asStateFlow()

    private val _autoCutOutWhite = MutableStateFlow(prefs.getBoolean(KEY_LOGO_CUTOUT_WHITE, true))

    /** When true, uploaded images on a plain white square background are automatically cut out. */
    val autoCutOutWhite: StateFlow<Boolean> = _autoCutOutWhite.asStateFlow()

    /** True when the user has picked a built-in emblem or uploaded image. */
    val hasCustomLogo: Boolean
        get() = _source.value !is LogoSource.Default

    /** Selects one of [presets] as the active logo. */
    suspend fun setPreset(uri: String) = withContext(Dispatchers.IO) {
        prefs.edit()
            .remove(KEY_LOGO_FILE)
            .remove(KEY_LOGO_RAW_FILE)
            .putString(KEY_LOGO_PRESET, uri)
            .apply()
        deleteUnreferencedFiles()
        val label = formatPresetLabel(uri.substringAfterLast('/'))
        updateState(LogoSource.Preset(uri = uri, label = label))
    }

    /**
     * Copies a user-selected image into app-private storage (cutting out plain
     * white borders when [autoCutOutWhite] is enabled) and makes it active.
     * Returns `false` if the stream cannot be read or decoded as an image.
     */
    suspend fun setFromUri(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val stamp = System.currentTimeMillis()
            val rawFile = File(appContext.filesDir, "${RAW_FILE_PREFIX}$stamp.png")
            if (!LogoCutout.saveScaledRawPng(appContext, uri, rawFile)) {
                rawFile.delete()
                return@runCatching false
            }
            val target = File(appContext.filesDir, "${FILE_PREFIX}$stamp.png")
            if (!LogoCutout.renderFromRaw(rawFile, target, cutOutWhite = _autoCutOutWhite.value)) {
                rawFile.delete()
                target.delete()
                return@runCatching false
            }
            prefs.edit()
                .putString(KEY_LOGO_FILE, target.name)
                .putString(KEY_LOGO_RAW_FILE, rawFile.name)
                .remove(KEY_LOGO_PRESET)
                .apply()
            deleteUnreferencedFiles()
            updateState(LogoSource.LocalFile(target))
            true
        }.getOrDefault(false)
    }

    /**
     * Toggles automatic plain-white background cut-out for uploaded images. If a
     * user-uploaded image is currently active and its raw copy exists, it is
     * immediately re-rendered with the new setting.
     */
    suspend fun setAutoCutOutWhite(enabled: Boolean) = withContext(Dispatchers.IO) {
        prefs.edit().putBoolean(KEY_LOGO_CUTOUT_WHITE, enabled).apply()
        _autoCutOutWhite.value = enabled
        if (_source.value !is LogoSource.LocalFile) return@withContext
        val rawName = prefs.getString(KEY_LOGO_RAW_FILE, null) ?: return@withContext
        val rawFile = File(appContext.filesDir, rawName).takeIf { it.exists() } ?: return@withContext
        val target = File(appContext.filesDir, "${FILE_PREFIX}${System.currentTimeMillis()}.png")
        if (LogoCutout.renderFromRaw(rawFile, target, cutOutWhite = enabled)) {
            prefs.edit().putString(KEY_LOGO_FILE, target.name).apply()
            deleteUnreferencedFiles()
            updateState(LogoSource.LocalFile(target))
        } else {
            target.delete()
        }
    }

    /** Restores the bundled default logo (`R.drawable.badge`). */
    suspend fun clear() = withContext(Dispatchers.IO) {
        prefs.edit()
            .remove(KEY_LOGO_FILE)
            .remove(KEY_LOGO_RAW_FILE)
            .remove(KEY_LOGO_PRESET)
            .apply()
        deleteUnreferencedFiles()
        updateState(LogoSource.Default)
    }

    private fun updateState(newSource: LogoSource) {
        _source.value = newSource
        _displayModel.value = newSource.toDisplayModel()
    }

    private fun loadInitialSource(): LogoSource = resolveSelection(
        presetUri = prefs.getString(KEY_LOGO_PRESET, null),
        fileName = prefs.getString(KEY_LOGO_FILE, null),
        presetExists = ::presetExists,
        fileResolver = { name -> File(appContext.filesDir, name).takeIf { it.exists() } },
    )

    private fun presetExists(uri: String): Boolean = runCatching {
        appContext.assets.open(uri.removePrefix(ASSET_URI_PREFIX)).close()
    }.isSuccess

    private fun deleteUnreferencedFiles() {
        val keepNames = buildSet {
            prefs.getString(KEY_LOGO_FILE, null)?.let(::add)
            prefs.getString(KEY_LOGO_RAW_FILE, null)?.let(::add)
        }
        appContext.filesDir
            .listFiles { f -> f.name.startsWith(FILE_PREFIX) && f.name !in keepNames }
            ?.forEach { it.delete() }
    }

    companion object {
        private const val PREFS_NAME = "appearance"
        private const val KEY_LOGO_FILE = "logoFile"
        private const val KEY_LOGO_RAW_FILE = "logoRawFile"
        private const val KEY_LOGO_PRESET = "logoPreset"
        private const val KEY_LOGO_CUTOUT_WHITE = "logoCutOutWhite"
        private const val FILE_PREFIX = "logo_"
        private const val RAW_FILE_PREFIX = "logo_raw_"
        private const val PRESET_DIR = "logos"
        private const val ASSET_URI_PREFIX = "file:///android_asset/"
        private val IMAGE_EXTENSIONS = listOf(".jpg", ".jpeg", ".png", ".webp")
        private val NUMERIC_PREFIX_REGEX = Regex("^\\d+[_-]+")

        /**
         * Resolves the stored preference keys to a [LogoSource], falling back
         * to [LogoSource.Default] if a preset asset or uploaded file is missing.
         */
        internal fun resolveSelection(
            presetUri: String?,
            fileName: String?,
            presetExists: (String) -> Boolean,
            fileResolver: (String) -> File?,
        ): LogoSource {
            if (!presetUri.isNullOrBlank() && presetExists(presetUri)) {
                return LogoSource.Preset(
                    uri = presetUri,
                    label = formatPresetLabel(presetUri.substringAfterLast('/')),
                )
            }
            if (!fileName.isNullOrBlank()) {
                val file = fileResolver(fileName)
                if (file != null) return LogoSource.LocalFile(file)
            }
            return LogoSource.Default
        }

        /**
         * Turns a preset file name like `01_man_utd.png` or `real-madrid.webp`
         * into a readable label (`Man Utd`, `Real Madrid`).
         */
        internal fun formatPresetLabel(fileName: String): String {
            val base = fileName
                .substringAfterLast('/')
                .substringBeforeLast('.')
                .replace(NUMERIC_PREFIX_REGEX, "")
            if (base.isBlank()) return "Logo"
            return base
                .split('_', '-', ' ')
                .filter { it.isNotBlank() }
                .joinToString(" ") { word ->
                    if (word.equals("fc", ignoreCase = true)) {
                        "FC"
                    } else {
                        word.lowercase().replaceFirstChar { it.titlecase() }
                    }
                }
                .ifBlank { "Logo" }
        }
    }
}
