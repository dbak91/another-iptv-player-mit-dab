package dev.android.anotheriptvplayer.ui.dashboard

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import dev.android.anotheriptvplayer.data.CatalogTextSearch
import dev.android.anotheriptvplayer.ui.components.TvSafeSearchField
import dev.android.anotheriptvplayer.ui.components.rememberAsyncFiltered
import dev.android.anotheriptvplayer.ui.components.rememberSteppedSearchQuery
import dev.android.anotheriptvplayer.ui.components.tvFocusBorder
import kotlinx.coroutines.delay
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.android.anotheriptvplayer.data.PlaylistModeStore
import dev.android.anotheriptvplayer.data.PlaylistSetupMode
import dev.android.anotheriptvplayer.data.local.CategoryEntity
import dev.android.anotheriptvplayer.data.local.LiveStreamWithCategory
import dev.android.anotheriptvplayer.data.local.M3uChannelEntity
import dev.android.anotheriptvplayer.data.local.SeriesWithCategory
import dev.android.anotheriptvplayer.data.local.VodStreamWithCategory
import dev.android.anotheriptvplayer.model.Playlist
import dev.android.anotheriptvplayer.model.PlaylistKind
import dev.android.anotheriptvplayer.ui.LocalLogoStore
import dev.android.anotheriptvplayer.ui.LocalPlaylistContentStore
import dev.android.anotheriptvplayer.ui.LocalPlaylistModeStore
import dev.android.anotheriptvplayer.ui.LocalPlaylistRepository
import dev.android.anotheriptvplayer.ui.components.PlaylistSwitcherButton
import androidx.compose.runtime.collectAsState
import kotlinx.coroutines.launch

/**
 * Top-level catalog screen for a playlist — three tabs (Live TV, Movies,
 * Series), each a vertical scroll of categories, each category a
 * horizontal shelf of cards.
 *
 * iOS counterpart: `DashboardView` + `LiveStreamsView` / `VODView` /
 * `SeriesView`. The Android layout collapses those into one screen because
 * the inner views are almost entirely shelf-of-shelves and don't earn
 * their own files until the category-detail / search views land.
 *
 * Bottom NavigationBar swaps the [HorizontalPager] page so swiping
 * sideways and tapping the bar agree on the active tab.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistDashboardScreen(
    playlistId: String,
    onBack: () -> Unit,
    onOpenMovie: (playlistId: String, streamId: Int) -> Unit,
    onOpenSeries: (playlistId: String, seriesId: Int) -> Unit,
    onOpenLiveCategory: (String) -> Unit,
    onOpenVodCategory: (String) -> Unit,
    onOpenSeriesCategory: (String) -> Unit,
    onOpenFavorites: (String) -> Unit,
    onPlayLive: (playlistId: String, streamId: Int) -> Unit,
    appVersion: String,
    // Optional callbacks that surface Downloads / Watch History from the
    // settings tab. Default to no-op so the existing call sites in tests /
    // previews keep working.
    onOpenDownloads: () -> Unit = {},
    onOpenHistory: () -> Unit = {},
    onResumeEpisode: (playlistId: String, episodeId: String) -> Unit = { _, _ -> },
    onPlayM3uChannel: (playlistId: String, channelId: String) -> Unit = { _, _ -> },
    onSwitchPlaylist: () -> Unit = {},
    onEditPlaylist: () -> Unit = {},
    onSignOut: () -> Unit = {},
    onSelectPlaylist: (String) -> Unit = {},
    onSelectMerged: () -> Unit = {},
    onManagePlaylists: () -> Unit = {},
    onUpgradeToMulti: () -> Unit = {},
) {
    val repository = LocalPlaylistRepository.current
    val store = LocalPlaylistContentStore.current
    val modeStore = LocalPlaylistModeStore.current
    val logoStore = LocalLogoStore.current
    val logoModel by logoStore.displayModel.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    val isMerged = playlistId == PlaylistModeStore.MERGED_PLAYLIST_ID
    val allPlaylists by repository.observeAll().collectAsStateWithLifecycle(initialValue = emptyList())
    val setupMode by modeStore.setupMode.collectAsState()
    val mergeStrategy by modeStore.categoryMergeStrategy.collectAsState()
    val otherGroupLabel = stringResource(dev.android.anotheriptvplayer.R.string.m3u_other_group)

    var playlist by remember(playlistId) { mutableStateOf<Playlist?>(null) }
    LaunchedEffect(playlistId, allPlaylists, mergeStrategy) {
        if (isMerged) {
            playlist = null
            if (allPlaylists.isNotEmpty()) {
                store.loadMergedPlaylistsSuspending(
                    allPlaylists,
                    ungroupedLabel = otherGroupLabel,
                    mergeStrategy = mergeStrategy,
                )
            }
        } else {
            playlist = repository.find(playlistId)
            playlist?.let { store.loadPlaylistSuspending(it) }
        }
    }

    val activePlaylistIds = remember(isMerged, playlistId, allPlaylists) {
        if (isMerged) allPlaylists.map { it.id } else listOf(playlistId)
    }

    val isLoading by store.isLoading.collectAsStateWithLifecycle()
    val loadingMessage by store.loadingMessage.collectAsStateWithLifecycle()
    val loadError by store.loadError.collectAsStateWithLifecycle()
    val streamsLoaded by store.streamsLoaded.collectAsStateWithLifecycle()
    val liveCats by store.liveCategories.collectAsStateWithLifecycle()
    val vodCats by store.vodCategories.collectAsStateWithLifecycle()
    val seriesCats by store.seriesCategories.collectAsStateWithLifecycle()
    val liveByCategory by store.liveStreamsByCategoryId.collectAsStateWithLifecycle()
    val vodByCategory by store.vodStreamsByCategoryId.collectAsStateWithLifecycle()
    val seriesByCategory by store.seriesItemsByCategoryId.collectAsStateWithLifecycle()
    val playlistNamesById by store.playlistNamesById.collectAsStateWithLifecycle()
    val playlistTagsById by store.playlistTagsById.collectAsStateWithLifecycle()
    val categoryTagsById by store.categoryTagsById.collectAsStateWithLifecycle()
    val mergedM3uChannels by store.mergedM3uChannels.collectAsStateWithLifecycle()

    var currentPage by rememberSaveable { mutableIntStateOf(0) }
    // Picker sheet — opened from the list icon on content tabs. Holds the
    // type ("live" / "vod" / "series") of the active tab so the sheet's
    // hide/unhide writes the right namespace.
    val pickerSheetState = rememberModalBottomSheetState()
    var pickerType by remember { mutableStateOf<String?>(null) }

    // Home shows the tile grid; picking a tile swaps to the matching tab.
    // Pressing Back from Home returns to the playlist list.
    var onHome by rememberSaveable { mutableStateOf(true) }
    BackHandler {
        if (onHome) onBack() else onHome = true
    }

    // Search text is scoped to the tab it was typed in: switching tabs or
    // going home clears it, so a query can never filter another section.
    var query by remember { mutableStateOf("") }
    LaunchedEffect(currentPage, onHome) { query = "" }
    val steppedSearch = rememberSteppedSearchQuery(query, currentPage, onHome)
    val activeQuery = steppedSearch.activeQuery

    var refreshing by remember { mutableStateOf(false) }
    fun refresh() {
        if (refreshing) return
        if (isMerged) {
            if (allPlaylists.isEmpty()) return
            refreshing = true
            scope.launch {
                try {
                    for (item in allPlaylists) {
                        if (item.kind == PlaylistKind.XTREAM) {
                            store.syncFromNetworkReplacingLocal(item) {}
                        }
                    }
                    store.loadMergedPlaylistsSuspending(
                        allPlaylists,
                        forceReload = true,
                        ungroupedLabel = otherGroupLabel,
                        mergeStrategy = mergeStrategy,
                    )
                } catch (_: Exception) {
                } finally {
                    refreshing = false
                }
            }
            return
        }
        val current = playlist ?: return
        refreshing = true
        scope.launch {
            try {
                store.syncFromNetworkReplacingLocal(current) {}
                store.reloadFromDatabase(current.id)
            } catch (e: Exception) {
                // Leave the existing catalog untouched if the pull fails.
            } finally {
                refreshing = false
            }
        }
    }

    fun openTab(page: Int) {
        currentPage = page
        onHome = false
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                title = {
                    val tabTitleId = TAB_TITLE_IDS.getOrNull(currentPage)
                    if (!onHome && currentPage < CONTENT_TAB_LIMIT) {
                        // Search lives in the bar of each content tab and only
                        // filters that tab's own content.
                        TabSearchField(
                            value = query,
                            onValueChange = { query = it },
                            placeholder = SEARCH_PLACEHOLDERS[currentPage],
                            onSubmit = steppedSearch.commitNow,
                        )
                    } else Text(
                        text = if (onHome) {
                            stringResource(dev.android.anotheriptvplayer.R.string.app_name)
                        } else {
                            tabTitleId?.let { androidx.compose.ui.res.stringResource(it) }
                                ?: stringResource(dev.android.anotheriptvplayer.R.string.screen_playlists)
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = { if (onHome) onBack() else onHome = true }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Geri")
                    }
                },
                actions = {
                    // Content-tab actions: jump to a category + favorites.
                    if (!onHome && currentPage < CONTENT_TAB_LIMIT) {
                        val typeForCurrentTab = tabTypeFor(currentPage)
                        IconButton(onClick = { pickerType = typeForCurrentTab }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.FormatListBulleted,
                                contentDescription = "Kategoriler",
                            )
                        }
                        IconButton(onClick = { onOpenFavorites(typeForCurrentTab) }) {
                            Icon(
                                imageVector = Icons.Default.Star,
                                contentDescription = "Favoriler",
                                tint = Color(0xFFFFC107),
                            )
                        }
                    }
                    // Refresh is available on every screen.
                    IconButton(
                        enabled = (isMerged || playlist != null) && !isLoading && !refreshing,
                        onClick = ::refresh,
                    ) {
                        if (refreshing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh")
                        }
                    }
                    if (setupMode == PlaylistSetupMode.Multi || allPlaylists.size > 1) {
                        PlaylistSwitcherButton(
                            playlists = allPlaylists,
                            activePlaylistId = playlistId,
                            isMerged = isMerged,
                            onSelectPlaylist = onSelectPlaylist,
                            onSelectMerged = onSelectMerged,
                            onManagePlaylists = onManagePlaylists,
                        )
                    }
                },
            )
        },
        bottomBar = {
            // Live TV gives that space to the preview and programme guide;
            // the back arrow returns to the home tiles from there.
            if (!onHome && currentPage != 0) {
                DashboardBottomBar(
                    currentPage = currentPage,
                    onSelect = { index -> currentPage = index },
                )
            }
        },
    ) { innerPadding ->
        when {
            // First-time bootstrap with no categories yet: show the
            // overall spinner + progress message instead of three empty
            // tabs.
            loadError != null && liveCats.isEmpty() && vodCats.isEmpty() && seriesCats.isEmpty() ->
                ErrorState(
                    modifier = Modifier.padding(innerPadding),
                    message = loadError ?: "Bilinmeyen hata",
                    onRetry = {
                        if (isMerged) {
                            scope.launch {
                                store.loadMergedPlaylistsSuspending(
                                    allPlaylists,
                                    forceReload = true,
                                    ungroupedLabel = otherGroupLabel,
                                    mergeStrategy = mergeStrategy,
                                )
                            }
                        } else {
                            val current = playlist ?: return@ErrorState
                            scope.launch { store.loadPlaylistSuspending(current) }
                        }
                    },
                )
            isLoading && liveCats.isEmpty() && vodCats.isEmpty() && seriesCats.isEmpty() ->
                LoadingState(
                    modifier = Modifier.padding(innerPadding),
                    message = loadingMessage,
                )
            onHome ->
                HomeTiles(
                    onLive = { openTab(0) },
                    onMovies = { openTab(1) },
                    onSeries = { openTab(2) },
                    onDownloads = onOpenDownloads,
                    onHistory = onOpenHistory,
                    onSettings = { openTab(3) },
                    modifier = Modifier.padding(innerPadding),
                    logoModel = logoModel,
                )
            else ->
                // Switch tabs directly rather than via HorizontalPager: even
                // with userScrollEnabled = false, a Pager is still a horizontal
                // scrollable layout that D-pad focus search / BringIntoView
                // can slide sideways onto neighbouring tabs.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    when (currentPage) {
                        0 -> LiveTabBody(
                            playlistId = playlistId,
                            categories = liveCats,
                            byCategoryId = liveByCategory,
                            query = activeQuery,
                            streamsLoading = !streamsLoaded,
                            playlistTagsById = if (isMerged) playlistTagsById else emptyMap(),
                            categoryTagsById = if (isMerged) categoryTagsById else emptyMap(),
                            mergedM3uChannels = if (isMerged) mergedM3uChannels else emptyMap(),
                            onOpenCategory = onOpenLiveCategory,
                            onPlayChannel = { pid, sid ->
                                val m3u = if (isMerged) mergedM3uChannels[sid] else null
                                if (m3u != null) onPlayM3uChannel(m3u.playlistId, m3u.id)
                                else onPlayLive(pid, sid)
                            },
                            onResumeMovie = onOpenMovie,
                            onResumeEpisode = onResumeEpisode,
                        )
                        1 -> MoviesTabBody(
                            playlistId = playlistId,
                            activePlaylistIds = activePlaylistIds,
                            categories = vodCats,
                            byCategoryId = vodByCategory,
                            query = activeQuery,
                            streamsLoading = !streamsLoaded,
                            playlistTagsById = if (isMerged) playlistTagsById else emptyMap(),
                            categoryTagsById = if (isMerged) categoryTagsById else emptyMap(),
                            onOpenMovie = onOpenMovie,
                            onOpenCategory = onOpenVodCategory,
                            onResumeMovie = onOpenMovie,
                            onResumeEpisode = onResumeEpisode,
                            onPlayLive = onPlayLive,
                        )
                        2 -> SeriesTabBody(
                            playlistId = playlistId,
                            activePlaylistIds = activePlaylistIds,
                            categories = seriesCats,
                            byCategoryId = seriesByCategory,
                            query = activeQuery,
                            streamsLoading = !streamsLoaded,
                            playlistTagsById = if (isMerged) playlistTagsById else emptyMap(),
                            categoryTagsById = if (isMerged) categoryTagsById else emptyMap(),
                            onOpenSeries = onOpenSeries,
                            onOpenCategory = onOpenSeriesCategory,
                            onResumeMovie = onOpenMovie,
                            onResumeEpisode = onResumeEpisode,
                            onPlayLive = onPlayLive,
                        )
                        3 -> dev.android.anotheriptvplayer.ui.settings.PlaylistSettingsBody(
                            playlistId = playlistId,
                            appVersion = appVersion,
                            onOpenDownloads = onOpenDownloads,
                            onOpenHistory = onOpenHistory,
                            onSwitchPlaylist = onSwitchPlaylist,
                            onEditPlaylist = onEditPlaylist,
                            onSignOut = onSignOut,
                            onManagePlaylists = onManagePlaylists,
                            onSwitchToMerged = onSelectMerged,
                            onSwitchToManual = onSelectPlaylist,
                            onUpgradeToMulti = onUpgradeToMulti,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
        }
    }

    val activePickerType = pickerType
    if (activePickerType != null) {
        // Pick the categories + per-category counts for whichever type the
        // top-bar action exposed. The sheet reads its own hide state via
        // CompositionLocal, so no extra plumbing is needed here.
        val (categoriesForSheet, countsForSheet) = when (activePickerType) {
            "live" -> liveCats to liveByCategory.mapValues { it.value.size }
            "vod" -> vodCats to vodByCategory.mapValues { it.value.size }
            else -> seriesCats to seriesByCategory.mapValues { it.value.size }
        }
        CategoryPickerSheet(
            title = pickerTitleFor(activePickerType),
            playlistId = playlistId,
            contentType = activePickerType,
            categories = categoriesForSheet,
            itemCountsByCategoryId = countsForSheet,
            sheetState = pickerSheetState,
            categoryTagsById = if (isMerged) categoryTagsById else emptyMap(),
            onSelect = {
                // Jump-to-category scroll lands in a follow-up; closing the
                // sheet on selection still matches iOS UX.
                scope.launch { pickerSheetState.hide() }.invokeOnCompletion {
                    pickerType = null
                }
            },
            onDismiss = { pickerType = null },
        )
    }
}

private const val TAB_COUNT = 4
// Tab titles resolved via stringResource at compose time — see TAB_TITLE_IDS.
private val TAB_TITLE_IDS = intArrayOf(
    dev.android.anotheriptvplayer.R.string.screen_live_tv,
    dev.android.anotheriptvplayer.R.string.screen_movies,
    dev.android.anotheriptvplayer.R.string.screen_series,
    dev.android.anotheriptvplayer.R.string.screen_settings,
)
// Settings (3) has no search field or content-tab top-bar actions.
private const val CONTENT_TAB_LIMIT = 3
private val SEARCH_PLACEHOLDERS = arrayOf("Search live TV", "Search movies", "Search series")

/** Compact search box that fits the top app bar; D-pad safe on TV, one tap on phones. */
@Composable
private fun TabSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    onSubmit: () -> Unit = {},
) {
    TvSafeSearchField(
        value = value,
        onValueChange = onValueChange,
        placeholder = placeholder,
        onSubmit = onSubmit,
    )
}

/** Index → iOS-compatible type discriminator. */
private fun tabTypeFor(page: Int): String = when (page) {
    0 -> "live"
    1 -> "vod"
    else -> "series"
}

/** Per-type display string for the picker sheet header. */
@Composable
private fun pickerTitleFor(type: String): String = stringResource(
    when (type) {
        "live" -> dev.android.anotheriptvplayer.R.string.picker_live_categories
        "vod" -> dev.android.anotheriptvplayer.R.string.picker_vod_categories
        else -> dev.android.anotheriptvplayer.R.string.picker_series_categories
    },
)

@Composable
private fun DashboardBottomBar(currentPage: Int, onSelect: (Int) -> Unit) {
    NavigationBar(containerColor = Color(0xCC0B1220)) {
        DashboardTab(
            selected = currentPage == 0,
            icon = Icons.Default.LiveTv,
            label = stringResource(dev.android.anotheriptvplayer.R.string.screen_live_tv),
            onClick = { onSelect(0) },
        )
        DashboardTab(
            selected = currentPage == 1,
            icon = Icons.Default.Movie,
            label = stringResource(dev.android.anotheriptvplayer.R.string.screen_movies),
            onClick = { onSelect(1) },
        )
        DashboardTab(
            selected = currentPage == 2,
            icon = Icons.Default.Tv,
            label = stringResource(dev.android.anotheriptvplayer.R.string.screen_series),
            onClick = { onSelect(2) },
        )
        DashboardTab(
            selected = currentPage == 3,
            icon = Icons.Default.Settings,
            label = stringResource(dev.android.anotheriptvplayer.R.string.screen_settings),
            onClick = { onSelect(3) },
        )
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.DashboardTab(
    selected: Boolean,
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    NavigationBarItem(
        selected = selected,
        onClick = onClick,
        icon = { Icon(icon, contentDescription = null) },
        label = { Text(label) },
        modifier = Modifier.tvFocusBorder(RoundedCornerShape(14.dp), width = 2.dp),
    )
}

// ---- Tab bodies ----

@Composable
private fun LiveTabBody(
    playlistId: String,
    categories: List<CategoryEntity>,
    byCategoryId: Map<String, List<LiveStreamWithCategory>>,
    streamsLoading: Boolean,
    query: String,
    playlistTagsById: Map<String, String> = emptyMap(),
    categoryTagsById: Map<String, String> = emptyMap(),
    mergedM3uChannels: Map<Int, M3uChannelEntity> = emptyMap(),
    onOpenCategory: (String) -> Unit,
    onPlayChannel: (playlistId: String, streamId: Int) -> Unit,
    onResumeMovie: (playlistId: String, streamId: Int) -> Unit = { _, _ -> },
    onResumeEpisode: (playlistId: String, episodeId: String) -> Unit = { _, _ -> },
) {
    val hiddenStore = dev.android.anotheriptvplayer.ui.LocalHiddenCategoryStore.current
    val hiddenIds by hiddenStore.observeHidden(playlistId, "live")
        .collectAsStateWithLifecycle(initialValue = hiddenStore.hiddenIds(playlistId, "live"))
    val visibleCategories = remember(categories, hiddenIds) {
        categories.filter { it.id !in hiddenIds }
    }
    if (visibleCategories.isEmpty()) {
        EmptyTab(message = if (categories.isEmpty()) stringResource(dev.android.anotheriptvplayer.R.string.empty_no_categories) else stringResource(dev.android.anotheriptvplayer.R.string.empty_categories_hidden))
        return
    }
    LiveListBody(
        playlistId = playlistId,
        allCategories = visibleCategories,
        byCategoryId = byCategoryId,
        streamsLoading = streamsLoading,
        onPlayChannel = onPlayChannel,
        query = query,
        playlistTagsById = playlistTagsById,
        categoryTagsById = categoryTagsById,
        mergedM3uChannels = mergedM3uChannels,
    )
}

@Composable
private fun MoviesTabBody(
    playlistId: String,
    activePlaylistIds: List<String>,
    categories: List<CategoryEntity>,
    byCategoryId: Map<String, List<VodStreamWithCategory>>,
    streamsLoading: Boolean,
    query: String,
    playlistTagsById: Map<String, String> = emptyMap(),
    categoryTagsById: Map<String, String> = emptyMap(),
    onOpenMovie: (playlistId: String, streamId: Int) -> Unit,
    onOpenCategory: (String) -> Unit,
    onResumeMovie: (playlistId: String, streamId: Int) -> Unit = { _, _ -> },
    onResumeEpisode: (playlistId: String, episodeId: String) -> Unit = { _, _ -> },
    onPlayLive: (playlistId: String, streamId: Int) -> Unit = { _, _ -> },
) {
    val hiddenStore = dev.android.anotheriptvplayer.ui.LocalHiddenCategoryStore.current
    val hiddenIds by hiddenStore.observeHidden(playlistId, "vod")
        .collectAsStateWithLifecycle(initialValue = hiddenStore.hiddenIds(playlistId, "vod"))
    val visibleCategories = remember(categories, hiddenIds) {
        categories.filter { it.id !in hiddenIds }
    }
    if (visibleCategories.isEmpty()) {
        EmptyTab(message = if (categories.isEmpty()) stringResource(dev.android.anotheriptvplayer.R.string.empty_no_categories) else stringResource(dev.android.anotheriptvplayer.R.string.empty_categories_hidden))
        return
    }
    if (query.isNotBlank()) {
        val results = rememberAsyncFiltered(query, visibleCategories, byCategoryId) {
            val tokens = CatalogTextSearch.compileQuery(query)
            visibleCategories
                .flatMap { byCategoryId[it.id].orEmpty() }
                .filter { CatalogTextSearch.matchesCompiled(tokens, it.stream.name) }
                .distinctBy { it.id }
        }
        if (results.isEmpty()) {
            EmptyTab(message = "No movies found")
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(120.dp),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                gridItems(results, key = { it.id }) { row ->
                    PosterCard(
                        name = row.stream.name,
                        coverUrl = row.stream.streamIcon,
                        kind = ImageKind.Movie,
                        sourceTag = if (playlistTagsById.size > 1) playlistTagsById[row.stream.playlistId] else null,
                        onClick = { onOpenMovie(row.stream.playlistId, row.stream.streamId) },
                    )
                }
            }
        }
        return
    }
    LazyColumn(
        contentPadding = PaddingValues(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "continue-watching") {
            ContinueWatchingShelf(
                playlistIds = activePlaylistIds,
                onResumeMovie = onResumeMovie,
                onResumeSeries = onResumeEpisode,
                onPlayLive = onPlayLive,
            )
        }
        item(key = "recently-added") {
            RecentlyAddedShelf(
                playlistIds = activePlaylistIds,
                onOpenMovie = onOpenMovie,
            )
        }
        items(visibleCategories, key = { "vod_${it.id}" }) { category ->
            val items = byCategoryId[category.id].orEmpty()
            CategoryShelf(
                title = category.name,
                itemCount = items.size,
                streamsLoading = streamsLoading,
                sourceTag = if (playlistTagsById.size > 1) categoryTagsById[category.id] else null,
                onHeaderClick = { onOpenCategory(category.id) },
            ) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(items, key = { it.id }) { row ->
                        PosterCard(
                            name = row.stream.name,
                            coverUrl = row.stream.streamIcon,
                            kind = ImageKind.Movie,
                            sourceTag = if (playlistTagsById.size > 1) playlistTagsById[row.stream.playlistId] else null,
                            onClick = { onOpenMovie(row.stream.playlistId, row.stream.streamId) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SeriesTabBody(
    playlistId: String,
    activePlaylistIds: List<String>,
    categories: List<CategoryEntity>,
    byCategoryId: Map<String, List<SeriesWithCategory>>,
    streamsLoading: Boolean,
    query: String,
    playlistTagsById: Map<String, String> = emptyMap(),
    categoryTagsById: Map<String, String> = emptyMap(),
    onOpenSeries: (playlistId: String, seriesId: Int) -> Unit,
    onOpenCategory: (String) -> Unit,
    onResumeMovie: (playlistId: String, streamId: Int) -> Unit = { _, _ -> },
    onResumeEpisode: (playlistId: String, episodeId: String) -> Unit = { _, _ -> },
    onPlayLive: (playlistId: String, streamId: Int) -> Unit = { _, _ -> },
) {
    val hiddenStore = dev.android.anotheriptvplayer.ui.LocalHiddenCategoryStore.current
    val hiddenIds by hiddenStore.observeHidden(playlistId, "series")
        .collectAsStateWithLifecycle(initialValue = hiddenStore.hiddenIds(playlistId, "series"))
    val visibleCategories = remember(categories, hiddenIds) {
        categories.filter { it.id !in hiddenIds }
    }
    if (visibleCategories.isEmpty()) {
        EmptyTab(message = if (categories.isEmpty()) stringResource(dev.android.anotheriptvplayer.R.string.empty_no_categories) else stringResource(dev.android.anotheriptvplayer.R.string.empty_categories_hidden))
        return
    }
    if (query.isNotBlank()) {
        val results = rememberAsyncFiltered(query, visibleCategories, byCategoryId) {
            val tokens = CatalogTextSearch.compileQuery(query)
            visibleCategories
                .flatMap { byCategoryId[it.id].orEmpty() }
                .filter { CatalogTextSearch.matchesCompiled(tokens, it.series.name) }
                .distinctBy { it.id }
        }
        if (results.isEmpty()) {
            EmptyTab(message = "No series found")
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(120.dp),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                gridItems(results, key = { it.id }) { row ->
                    PosterCard(
                        name = row.series.name,
                        coverUrl = row.series.cover,
                        kind = ImageKind.Series,
                        sourceTag = if (playlistTagsById.size > 1) playlistTagsById[row.series.playlistId] else null,
                        onClick = { onOpenSeries(row.series.playlistId, row.series.seriesId) },
                    )
                }
            }
        }
        return
    }
    LazyColumn(
        contentPadding = PaddingValues(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "continue-watching") {
            ContinueWatchingShelf(
                playlistIds = activePlaylistIds,
                onResumeMovie = onResumeMovie,
                onResumeSeries = onResumeEpisode,
                onPlayLive = onPlayLive,
            )
        }
        items(visibleCategories, key = { "series_${it.id}" }) { category ->
            val items = byCategoryId[category.id].orEmpty()
            CategoryShelf(
                title = category.name,
                itemCount = items.size,
                streamsLoading = streamsLoading,
                sourceTag = if (playlistTagsById.size > 1) categoryTagsById[category.id] else null,
                onHeaderClick = { onOpenCategory(category.id) },
            ) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(items, key = { it.id }) { row ->
                        PosterCard(
                            name = row.series.name,
                            coverUrl = row.series.cover,
                            kind = ImageKind.Series,
                            sourceTag = if (playlistTagsById.size > 1) playlistTagsById[row.series.playlistId] else null,
                            onClick = { onOpenSeries(row.series.playlistId, row.series.seriesId) },
                        )
                    }
                }
            }
        }
    }
}

// ---- State views ----

@Composable
private fun EmptyTab(message: String) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun LoadingState(modifier: Modifier = Modifier, message: String?) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator()
            if (!message.isNullOrEmpty()) {
                Spacer(Modifier.height(12.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ErrorState(modifier: Modifier = Modifier, message: String, onRetry: () -> Unit) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(32.dp),
        ) {
            Icon(
                imageVector = Icons.Default.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(48.dp),
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.height(16.dp))
            Button(onClick = onRetry) {
                Text("Tekrar dene")
            }
        }
    }
}
