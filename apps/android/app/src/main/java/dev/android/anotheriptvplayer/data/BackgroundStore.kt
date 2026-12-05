package dev.android.anotheriptvplayer.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Holds the user-chosen app background image.
 *
 * The picked image is copied into app-private storage so it survives the
 * source file being moved or deleted. Each pick gets a fresh file name so the
 * image loader never serves a stale cached copy of the previous background.
 * [background] is null while the bundled default image is in use; otherwise it
 * is a [File] (picked from the device) or an asset URI string (a preset).
 *
 * Presets are any images in `assets/backgrounds/`, so a branch only needs to
 * drop pictures there to offer them in the picker.
 */
class BackgroundStore(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _background = MutableStateFlow(current())
    val background: StateFlow<Any?> = _background.asStateFlow()

    private val _focus = MutableStateFlow(loadFocus())

    /**
     * Where the visible crop sits on the image, as x/y fractions in 0..1
     * (0.5 = centred). Lets the user choose which part of a landscape image
     * survives on a screen with a different aspect ratio.
     */
    val focus: StateFlow<Pair<Float, Float>> = _focus.asStateFlow()

    private val _zoom = MutableStateFlow(prefs.getFloat(KEY_ZOOM, 1f))

    /** Extra magnification on top of the cover fit, 1 = none. */
    val zoom: StateFlow<Float> = _zoom.asStateFlow()

    fun setFocus(x: Float, y: Float) {
        val fx = x.coerceIn(0f, 1f)
        val fy = y.coerceIn(0f, 1f)
        prefs.edit().putFloat(KEY_FOCUS_X, fx).putFloat(KEY_FOCUS_Y, fy).apply()
        _focus.value = fx to fy
    }

    fun setCrop(x: Float, y: Float, zoom: Float) {
        setFocus(x, y)
        val z = zoom.coerceIn(1f, MAX_ZOOM)
        prefs.edit().putFloat(KEY_ZOOM, z).apply()
        _zoom.value = z
    }

    private fun loadFocus() =
        prefs.getFloat(KEY_FOCUS_X, CENTER) to prefs.getFloat(KEY_FOCUS_Y, CENTER)

    /** Asset URIs of the bundled preset images, sorted by file name. */
    val presets: List<String> by lazy {
        appContext.assets.list(PRESET_DIR).orEmpty()
            .filter { name -> IMAGE_EXTENSIONS.any { name.endsWith(it, ignoreCase = true) } }
            .sorted()
            .map { "$ASSET_URI_PREFIX$PRESET_DIR/$it" }
    }

    /** Uses one of [presets]. */
    suspend fun setPreset(uri: String) = withContext(Dispatchers.IO) {
        deleteStoredFiles()
        prefs.edit().remove(KEY_FILE).putString(KEY_PRESET, uri).apply()
        setCrop(CENTER, CENTER, 1f)
        _background.value = uri
    }

    /** Copies the picked image into private storage. Returns false if it could not be read. */
    suspend fun setFromUri(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val target = File(appContext.filesDir, "background_${System.currentTimeMillis()}.img")
            val input = appContext.contentResolver.openInputStream(uri)
                ?: error("Cannot open $uri")
            input.use { source -> target.outputStream().use { source.copyTo(it) } }
            deleteStoredFiles(keep = target)
            prefs.edit().putString(KEY_FILE, target.name).remove(KEY_PRESET).apply()
            setCrop(CENTER, CENTER, 1f)
            _background.value = target
        }.isSuccess
    }

    /** Goes back to the bundled default image. */
    suspend fun clear() = withContext(Dispatchers.IO) {
        deleteStoredFiles()
        prefs.edit().remove(KEY_FILE).remove(KEY_PRESET).apply()
        setCrop(CENTER, CENTER, 1f)
        _background.value = null
    }

    private fun current(): Any? {
        // A preset saved by another branding may no longer be bundled; fall back to the default.
        prefs.getString(KEY_PRESET, null)?.takeIf(::presetExists)?.let { return it }
        val name = prefs.getString(KEY_FILE, null) ?: return null
        return File(appContext.filesDir, name).takeIf { it.exists() }
    }

    private fun presetExists(uri: String): Boolean = runCatching {
        appContext.assets.open(uri.removePrefix(ASSET_URI_PREFIX)).close()
    }.isSuccess

    private fun deleteStoredFiles(keep: File? = null) {
        appContext.filesDir.listFiles { f -> f.name.startsWith("background_") && f != keep }
            ?.forEach { it.delete() }
    }

    companion object {
        private const val PREFS_NAME = "appearance"
        private const val KEY_FILE = "backgroundFile"
        private const val KEY_PRESET = "backgroundPreset"
        private const val KEY_FOCUS_X = "backgroundFocusX"
        private const val KEY_FOCUS_Y = "backgroundFocusY"
        private const val KEY_ZOOM = "backgroundZoom"
        const val MAX_ZOOM = 3f
        private const val CENTER = 0.5f
        private const val PRESET_DIR = "backgrounds"
        private const val ASSET_URI_PREFIX = "file:///android_asset/"
        private val IMAGE_EXTENSIONS = listOf(".jpg", ".jpeg", ".png", ".webp")
    }
}
