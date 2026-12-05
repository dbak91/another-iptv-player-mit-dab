package dev.android.anotheriptvplayer.data

import android.app.UiModeManager
import android.content.Context
import android.content.res.Configuration
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class DeviceMode { Mobile, Tv }

/**
 * Remembers whether the user runs the app on a phone/tablet or a TV (Fire TV,
 * Android TV). The same APK serves both, so the choice is asked once on first
 * launch and can be changed later from Settings. `null` means "not chosen yet".
 */
class DeviceModeStore(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _mode = MutableStateFlow(
        prefs.getString(KEY_MODE, null)?.let { runCatching { DeviceMode.valueOf(it) }.getOrNull() },
    )
    val mode: StateFlow<DeviceMode?> = _mode.asStateFlow()

    fun set(value: DeviceMode) {
        prefs.edit().putString(KEY_MODE, value.name).apply()
        _mode.value = value
    }

    /** What the chooser should pre-select: TV when the system says it is one. */
    fun suggested(): DeviceMode {
        val ui = appContext.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
        return if (ui?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION) {
            DeviceMode.Tv
        } else DeviceMode.Mobile
    }

    companion object {
        private const val PREFS_NAME = "device_mode"
        private const val KEY_MODE = "mode"
    }
}
