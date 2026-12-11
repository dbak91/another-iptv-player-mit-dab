package dev.android.anotheriptvplayer.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class PlaylistSetupMode { Single, Multi }

enum class MultiViewMode { Manual, Merged }

enum class CategoryMergeStrategy { Fuzzy, Exact }

/**
 * Persists whether the user picked Single Playlist or Multi-Playlist (up to 3),
 * and in Multi-Playlist mode whether they prefer the Merged catalog or the
 * Manual top-right switcher.
 *
 * `setupMode` starts as `null` ("not chosen yet") so first-run launches prompt
 * right after the phone/TV chooser.
 */
class PlaylistModeStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _setupMode = MutableStateFlow(
        prefs.getString(KEY_SETUP_MODE, null)
            ?.let { runCatching { PlaylistSetupMode.valueOf(it) }.getOrNull() },
    )
    val setupMode: StateFlow<PlaylistSetupMode?> = _setupMode.asStateFlow()

    private val _multiViewMode = MutableStateFlow(
        prefs.getString(KEY_MULTI_VIEW_MODE, null)
            ?.let { runCatching { MultiViewMode.valueOf(it) }.getOrNull() }
            ?: MultiViewMode.Manual,
    )
    val multiViewMode: StateFlow<MultiViewMode> = _multiViewMode.asStateFlow()

    private val _categoryMergeStrategy = MutableStateFlow(
        prefs.getString(KEY_CATEGORY_MERGE_STRATEGY, null)
            ?.let { runCatching { CategoryMergeStrategy.valueOf(it) }.getOrNull() }
            ?: CategoryMergeStrategy.Fuzzy,
    )
    val categoryMergeStrategy: StateFlow<CategoryMergeStrategy> = _categoryMergeStrategy.asStateFlow()

    fun setSetupMode(mode: PlaylistSetupMode) {
        prefs.edit().putString(KEY_SETUP_MODE, mode.name).apply()
        _setupMode.value = mode
    }

    fun setMultiViewMode(mode: MultiViewMode) {
        prefs.edit().putString(KEY_MULTI_VIEW_MODE, mode.name).apply()
        _multiViewMode.value = mode
    }

    fun setCategoryMergeStrategy(strategy: CategoryMergeStrategy) {
        prefs.edit().putString(KEY_CATEGORY_MERGE_STRATEGY, strategy.name).apply()
        _categoryMergeStrategy.value = strategy
    }

    fun clearSetupMode() {
        prefs.edit()
            .remove(KEY_SETUP_MODE)
            .remove(KEY_MULTI_VIEW_MODE)
            .remove(KEY_CATEGORY_MERGE_STRATEGY)
            .apply()
        _setupMode.value = null
        _multiViewMode.value = MultiViewMode.Manual
        _categoryMergeStrategy.value = CategoryMergeStrategy.Fuzzy
    }

    companion object {
        const val MAX_MULTI_PLAYLISTS = 3
        const val MERGED_PLAYLIST_ID = "__merged__"

        private const val PREFS_NAME = "playlist_mode"
        private const val KEY_SETUP_MODE = "setup_mode"
        private const val KEY_MULTI_VIEW_MODE = "multi_view_mode"
        private const val KEY_CATEGORY_MERGE_STRATEGY = "category_merge_strategy"
    }
}
