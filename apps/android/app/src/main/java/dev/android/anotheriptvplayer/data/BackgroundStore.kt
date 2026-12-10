package dev.android.anotheriptvplayer.data

import android.content.Context
import android.net.Uri
import dev.android.anotheriptvplayer.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/** Whether the backdrop shows one static image or rotates between 2–4 images. */
enum class BackgroundMode {
    STATIC,
    ROTATION,
}

/** Where a background slot gets its image from. */
sealed interface BackgroundSource {
    /** Bundled `R.drawable.default_background`. */
    data object Default : BackgroundSource
    data class Preset(val uri: String) : BackgroundSource
    data class LocalFile(val file: File) : BackgroundSource
}

/** One panel in the 4-slot rotating background setup, with its own crop settings. */
data class BackgroundSlot(
    val source: BackgroundSource,
    val focusX: Float = 0.5f,
    val focusY: Float = 0.5f,
    val zoom: Float = 1f,
) {
    /** Model passed to Coil/crop dialogs (resolves [BackgroundSource.Default] to the drawable id). */
    fun toDisplayModel(): Any = when (source) {
        BackgroundSource.Default -> R.drawable.default_background
        is BackgroundSource.Preset -> source.uri
        is BackgroundSource.LocalFile -> source.file
    }
}

@Serializable
data class StoredRotationSlot(
    val type: String,
    val value: String? = null,
    val focusX: Float = 0.5f,
    val focusY: Float = 0.5f,
    val zoom: Float = 1f,
)

/**
 * Holds the user-chosen app background image(s).
 *
 * Supports two modes:
 * - [BackgroundMode.STATIC]: a single image (the bundled default, a preset from
 *   `assets/backgrounds/`, or a copied local file) with pan/zoom crop.
 * - [BackgroundMode.ROTATION]: a rotation across 2–4 panels configured in the
 *   four-panel picker, defaulting to the bundled preset images.
 *
 * Picked images are copied into app-private storage so they survive the source
 * file being moved or deleted, and each pick gets a fresh file name so Coil
 * never serves a stale cached copy.
 */
class BackgroundStore(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** Asset URIs of the bundled preset images, sorted by file name. */
    val presets: List<String> by lazy {
        appContext.assets.list(PRESET_DIR).orEmpty()
            .filter { name -> IMAGE_EXTENSIONS.any { name.endsWith(it, ignoreCase = true) } }
            .sorted()
            .map { "$ASSET_URI_PREFIX$PRESET_DIR/$it" }
    }

    private val _background = MutableStateFlow(current())
    val background: StateFlow<Any?> = _background.asStateFlow()

    private val _focus = MutableStateFlow(loadFocus())

    /**
     * Where the visible crop sits on the static image, as x/y fractions in 0..1
     * (0.5 = centred). Lets the user choose which part of a landscape image
     * survives on a screen with a different aspect ratio.
     */
    val focus: StateFlow<Pair<Float, Float>> = _focus.asStateFlow()

    private val _zoom = MutableStateFlow(prefs.getFloat(KEY_ZOOM, 1f))

    /** Extra magnification on top of the cover fit for the static image, 1 = none. */
    val zoom: StateFlow<Float> = _zoom.asStateFlow()

    private val _rotationSlots = MutableStateFlow(loadRotationSlots())

    /** Fixed-length 4-element list of rotation panels (`null` = empty panel). */
    val rotationSlots: StateFlow<List<BackgroundSlot?>> = _rotationSlots.asStateFlow()

    private val _mode = MutableStateFlow(loadMode())
    val mode: StateFlow<BackgroundMode> = _mode.asStateFlow()

    private val _rotationIntervalSeconds = MutableStateFlow(loadRotationInterval())
    val rotationIntervalSeconds: StateFlow<Int> = _rotationIntervalSeconds.asStateFlow()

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

    private fun loadMode(): BackgroundMode {
        val hasEnoughSlots = _rotationSlots.value.count { it != null } >= MIN_ROTATION_SLOTS
        return resolveInitialMode(
            storedMode = prefs.getString(KEY_MODE, null),
            hasStaticSelection = prefs.getString(KEY_PRESET, null) != null ||
                prefs.getString(KEY_FILE, null) != null,
            hasEnoughRotationSlots = hasEnoughSlots,
        )
    }

    private fun loadRotationInterval(): Int {
        val stored = prefs.getInt(KEY_ROTATION_INTERVAL_SEC, DEFAULT_ROTATION_INTERVAL_SEC)
        return stored.coerceAtLeast(MIN_ROTATION_INTERVAL_SEC)
    }

    /** Switches between [BackgroundMode.STATIC] and [BackgroundMode.ROTATION]. */
    fun setMode(newMode: BackgroundMode) {
        if (newMode == BackgroundMode.ROTATION) {
            val activeCount = _rotationSlots.value.count { it != null }
            if (activeCount < MIN_ROTATION_SLOTS) {
                val defaults = defaultRotationSlots()
                saveRotationSlots(defaults)
                _rotationSlots.value = defaults
            }
        }
        prefs.edit().putString(KEY_MODE, if (newMode == BackgroundMode.ROTATION) MODE_ROTATION else MODE_STATIC).apply()
        _mode.value = newMode
    }

    fun setRotationIntervalSeconds(seconds: Int) {
        val clamped = seconds.coerceAtLeast(MIN_ROTATION_INTERVAL_SEC)
        prefs.edit().putInt(KEY_ROTATION_INTERVAL_SEC, clamped).apply()
        _rotationIntervalSeconds.value = clamped
    }

    /** Uses one of [presets] as the static background. */
    suspend fun setPreset(uri: String) = withContext(Dispatchers.IO) {
        prefs.edit()
            .remove(KEY_FILE)
            .putString(KEY_PRESET, uri)
            .putString(KEY_MODE, MODE_STATIC)
            .apply()
        deleteUnreferencedFiles()
        setCrop(CENTER, CENTER, 1f)
        _background.value = uri
        _mode.value = BackgroundMode.STATIC
    }

    /** Copies the picked image into private storage as the static background. */
    suspend fun setFromUri(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val target = copyUriToPrivateFile(uri, suffix = "static")
            prefs.edit()
                .putString(KEY_FILE, target.name)
                .remove(KEY_PRESET)
                .putString(KEY_MODE, MODE_STATIC)
                .apply()
            deleteUnreferencedFiles()
            setCrop(CENTER, CENTER, 1f)
            _background.value = target
            _mode.value = BackgroundMode.STATIC
        }.isSuccess
    }

    /** Goes back to the bundled default static image. */
    suspend fun clear() = withContext(Dispatchers.IO) {
        prefs.edit()
            .remove(KEY_FILE)
            .remove(KEY_PRESET)
            .putString(KEY_MODE, MODE_STATIC)
            .apply()
        deleteUnreferencedFiles()
        setCrop(CENTER, CENTER, 1f)
        _background.value = null
        _mode.value = BackgroundMode.STATIC
    }

    /** Assigns a bundled preset to rotation panel [index] (`0..3`). */
    suspend fun setRotationSlotPreset(index: Int, uri: String) = withContext(Dispatchers.IO) {
        updateRotationSlot(index, BackgroundSlot(source = BackgroundSource.Preset(uri)))
    }

    /** Assigns the bundled default image to rotation panel [index] (`0..3`). */
    suspend fun setRotationSlotDefault(index: Int) = withContext(Dispatchers.IO) {
        updateRotationSlot(index, BackgroundSlot(source = BackgroundSource.Default))
    }

    /** Copies a picked device image into rotation panel [index] (`0..3`). */
    suspend fun setRotationSlotFromUri(index: Int, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        if (index !in 0 until MAX_ROTATION_SLOTS) return@withContext false
        runCatching {
            val target = copyUriToPrivateFile(uri, suffix = "slot$index")
            updateRotationSlot(index, BackgroundSlot(source = BackgroundSource.LocalFile(target)))
        }.isSuccess
    }

    /** Updates crop parameters for rotation panel [index] (`0..3`). */
    fun setRotationSlotCrop(index: Int, x: Float, y: Float, zoom: Float) {
        if (index !in 0 until MAX_ROTATION_SLOTS) return
        val updated = _rotationSlots.value.toMutableList()
        val existing = updated[index] ?: return
        updated[index] = existing.copy(
            focusX = x.coerceIn(0f, 1f),
            focusY = y.coerceIn(0f, 1f),
            zoom = zoom.coerceIn(1f, MAX_ZOOM),
        )
        saveRotationSlots(updated)
        _rotationSlots.value = updated
    }

    /**
     * Clears rotation panel [index] (`0..3`). Refuses and returns `false` if doing
     * so would leave fewer than [MIN_ROTATION_SLOTS] images selected.
     */
    suspend fun clearRotationSlot(index: Int): Boolean = withContext(Dispatchers.IO) {
        if (index !in 0 until MAX_ROTATION_SLOTS) return@withContext false
        val current = _rotationSlots.value
        if (current[index] == null) return@withContext true
        val activeAfter = current.count { it != null } - 1
        if (activeAfter < MIN_ROTATION_SLOTS) return@withContext false
        updateRotationSlot(index, null)
        true
    }

    /** Restores the 4 rotation panels to the bundled preset defaults. */
    suspend fun resetRotationToDefaults() = withContext(Dispatchers.IO) {
        val defaults = defaultRotationSlots()
        saveRotationSlots(defaults)
        _rotationSlots.value = defaults
        deleteUnreferencedFiles()
    }

    /** Builds the default 4 panels from the bundled preset images. */
    fun defaultRotationSlots(): List<BackgroundSlot?> {
        return buildDefaultSlotSpecs(presets).map { spec ->
            spec?.let(::resolveStoredSlot)
        }
    }

    private fun updateRotationSlot(index: Int, slot: BackgroundSlot?) {
        if (index !in 0 until MAX_ROTATION_SLOTS) return
        val updated = _rotationSlots.value.toMutableList()
        updated[index] = slot
        saveRotationSlots(updated)
        _rotationSlots.value = updated
        deleteUnreferencedFiles()
    }

    private fun copyUriToPrivateFile(uri: Uri, suffix: String): File {
        val target = File(appContext.filesDir, "background_${System.currentTimeMillis()}_$suffix.img")
        val input = appContext.contentResolver.openInputStream(uri)
            ?: error("Cannot open $uri")
        input.use { source -> target.outputStream().use { source.copyTo(it) } }
        return target
    }

    private fun current(): Any? {
        // A preset saved by another branding may no longer be bundled; fall back to the default.
        prefs.getString(KEY_PRESET, null)?.takeIf(::presetExists)?.let { return it }
        val name = prefs.getString(KEY_FILE, null) ?: return null
        return File(appContext.filesDir, name).takeIf { it.exists() }
    }

    private fun loadRotationSlots(): List<BackgroundSlot?> {
        val saved = loadSavedRotationSlotsOrNull()
        val activeCount = saved.count { it != null }
        if (activeCount >= MIN_ROTATION_SLOTS) return saved
        return defaultRotationSlots()
    }

    private fun loadSavedRotationSlotsOrNull(): List<BackgroundSlot?> {
        val decoded = decodeRotationSlots(prefs.getString(KEY_ROTATION_SLOTS, null))
            ?: return List(MAX_ROTATION_SLOTS) { null }
        return decoded.map { spec -> spec?.let(::resolveStoredSlot) }
    }

    private fun resolveStoredSlot(spec: StoredRotationSlot): BackgroundSlot? {
        val source: BackgroundSource = when (spec.type) {
            TYPE_DEFAULT -> BackgroundSource.Default
            TYPE_PRESET -> {
                val uri = spec.value?.takeIf(::presetExists) ?: return null
                BackgroundSource.Preset(uri)
            }
            TYPE_FILE -> {
                val name = spec.value ?: return null
                val file = File(appContext.filesDir, name).takeIf { it.exists() } ?: return null
                BackgroundSource.LocalFile(file)
            }
            else -> return null
        }
        return BackgroundSlot(
            source = source,
            focusX = spec.focusX.coerceIn(0f, 1f),
            focusY = spec.focusY.coerceIn(0f, 1f),
            zoom = spec.zoom.coerceIn(1f, MAX_ZOOM),
        )
    }

    private fun saveRotationSlots(slots: List<BackgroundSlot?>) {
        val specs = List(MAX_ROTATION_SLOTS) { index ->
            slots.getOrNull(index)?.let { slot ->
                when (val s = slot.source) {
                    BackgroundSource.Default -> StoredRotationSlot(
                        type = TYPE_DEFAULT,
                        focusX = slot.focusX,
                        focusY = slot.focusY,
                        zoom = slot.zoom,
                    )
                    is BackgroundSource.Preset -> StoredRotationSlot(
                        type = TYPE_PRESET,
                        value = s.uri,
                        focusX = slot.focusX,
                        focusY = slot.focusY,
                        zoom = slot.zoom,
                    )
                    is BackgroundSource.LocalFile -> StoredRotationSlot(
                        type = TYPE_FILE,
                        value = s.file.name,
                        focusX = slot.focusX,
                        focusY = slot.focusY,
                        zoom = slot.zoom,
                    )
                }
            }
        }
        prefs.edit().putString(KEY_ROTATION_SLOTS, encodeRotationSlots(specs)).apply()
    }

    private fun presetExists(uri: String): Boolean = runCatching {
        appContext.assets.open(uri.removePrefix(ASSET_URI_PREFIX)).close()
    }.isSuccess

    private fun deleteUnreferencedFiles() {
        val keepNames = buildSet {
            prefs.getString(KEY_FILE, null)?.let(::add)
            _rotationSlots.value.forEach { slot ->
                val local = slot?.source as? BackgroundSource.LocalFile
                if (local != null) add(local.file.name)
            }
        }
        appContext.filesDir.listFiles { f -> f.name.startsWith("background_") && f.name !in keepNames }
            ?.forEach { it.delete() }
    }

    companion object {
        private const val PREFS_NAME = "appearance"
        private const val KEY_FILE = "backgroundFile"
        private const val KEY_PRESET = "backgroundPreset"
        private const val KEY_FOCUS_X = "backgroundFocusX"
        private const val KEY_FOCUS_Y = "backgroundFocusY"
        private const val KEY_ZOOM = "backgroundZoom"
        private const val KEY_MODE = "backgroundMode"
        private const val KEY_ROTATION_SLOTS = "backgroundRotationSlots"
        private const val KEY_ROTATION_INTERVAL_SEC = "backgroundRotationIntervalSeconds"
        private const val MODE_STATIC = "static"
        private const val MODE_ROTATION = "rotation"
        internal const val TYPE_DEFAULT = "default"
        internal const val TYPE_PRESET = "preset"
        internal const val TYPE_FILE = "file"

        const val MIN_ROTATION_SLOTS = 2
        const val MAX_ROTATION_SLOTS = 4
        const val DEFAULT_ROTATION_INTERVAL_SEC = 30
        const val MIN_ROTATION_INTERVAL_SEC = 5
        val ROTATION_INTERVAL_OPTIONS_SEC = listOf(15, 30, 60, 120, 300)

        const val MAX_ZOOM = 3f
        private const val CENTER = 0.5f
        private const val PRESET_DIR = "backgrounds"
        private const val ASSET_URI_PREFIX = "file:///android_asset/"
        private val IMAGE_EXTENSIONS = listOf(".jpg", ".jpeg", ".png", ".webp")
        private val jsonCodec = Json { ignoreUnknownKeys = true }

        /**
         * Resolves startup mode: defaults to [BackgroundMode.ROTATION] on a fresh
         * install (when neither an explicit mode nor a legacy static selection was
         * saved), while preserving explicit static choices.
         */
        internal fun resolveInitialMode(
            storedMode: String?,
            hasStaticSelection: Boolean,
            hasEnoughRotationSlots: Boolean,
        ): BackgroundMode {
            if (!hasEnoughRotationSlots) return BackgroundMode.STATIC
            return when (storedMode) {
                MODE_STATIC -> BackgroundMode.STATIC
                MODE_ROTATION -> BackgroundMode.ROTATION
                else -> if (hasStaticSelection) BackgroundMode.STATIC else BackgroundMode.ROTATION
            }
        }

        /**
         * Builds the initial 4 rotation slot specs from bundled [presets].
         *
         * Prefers `utd_default_*` (or `default_rotation_*`) presets so the 4
         * dedicated rotation images are wired in by default while leaving other
         * presets (e.g. `utd_old_trafford.jpg`, `utd_ferguson_trophies.jpg`)
         * available in the preset picker.
         */
        internal fun buildDefaultSlotSpecs(presets: List<String>): List<StoredRotationSlot?> {
            val defaultTagged = presets.filter { uri ->
                val name = uri.substringAfterLast('/')
                name.startsWith("utd_default_", ignoreCase = true) ||
                    name.startsWith("default_rotation_", ignoreCase = true)
            }
            val utdPresets = presets.filter { uri ->
                uri.substringAfterLast('/').startsWith("utd_", ignoreCase = true)
            }
            val candidatePresets = when {
                defaultTagged.isNotEmpty() -> defaultTagged
                utdPresets.isNotEmpty() -> utdPresets
                else -> presets
            }
            val chosen = buildList {
                if (candidatePresets.size >= MAX_ROTATION_SLOTS) {
                    candidatePresets.take(MAX_ROTATION_SLOTS).forEach {
                        add(StoredRotationSlot(type = TYPE_PRESET, value = it))
                    }
                } else {
                    add(StoredRotationSlot(type = TYPE_DEFAULT))
                    candidatePresets.take(MAX_ROTATION_SLOTS - 1).forEach {
                        add(StoredRotationSlot(type = TYPE_PRESET, value = it))
                    }
                }
            }
            return List(MAX_ROTATION_SLOTS) { index -> chosen.getOrNull(index) }
        }

        internal fun encodeRotationSlots(slots: List<StoredRotationSlot?>): String {
            val normalized = List(MAX_ROTATION_SLOTS) { index -> slots.getOrNull(index) }
            return jsonCodec.encodeToString(normalized)
        }

        internal fun decodeRotationSlots(raw: String?): List<StoredRotationSlot?>? {
            if (raw.isNullOrBlank()) return null
            val decoded = runCatching { jsonCodec.decodeFromString<List<StoredRotationSlot?>>(raw) }
                .getOrNull() ?: return null
            return List(MAX_ROTATION_SLOTS) { index -> decoded.getOrNull(index) }
        }
    }
}
