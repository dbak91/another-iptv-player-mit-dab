package dev.android.anotheriptvplayer.ui

import android.app.Activity
import android.net.Uri
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import dev.android.anotheriptvplayer.data.MultiViewMode
import dev.android.anotheriptvplayer.data.PlaylistModeStore
import dev.android.anotheriptvplayer.data.PlaylistSetupMode
import kotlinx.coroutines.launch
import dev.android.anotheriptvplayer.ui.dashboard.M3uDashboardScreen
import dev.android.anotheriptvplayer.ui.dashboard.PlaylistDashboardScreen
import dev.android.anotheriptvplayer.ui.downloads.DownloadsScreen
import dev.android.anotheriptvplayer.ui.history.WatchHistoryScreen
import dev.android.anotheriptvplayer.model.PlaylistKind
import dev.android.anotheriptvplayer.ui.dashboard.category.LiveCategoryDetailScreen
import dev.android.anotheriptvplayer.ui.dashboard.category.MovieCategoryDetailScreen
import dev.android.anotheriptvplayer.ui.dashboard.category.SeriesCategoryDetailScreen
import dev.android.anotheriptvplayer.ui.dashboard.detail.MovieDetailScreen
import dev.android.anotheriptvplayer.ui.dashboard.detail.SeriesDetailScreen
import dev.android.anotheriptvplayer.ui.favorites.FavoritesScreen
import dev.android.anotheriptvplayer.ui.onboarding.MultiPlaylistSetupScreen
import dev.android.anotheriptvplayer.ui.onboarding.PlaylistModeScreen
import dev.android.anotheriptvplayer.ui.player.PlayerScreen
import dev.android.anotheriptvplayer.ui.player.PlayerViewModel
import dev.android.anotheriptvplayer.ui.playlist.AddM3UPlaylistScreen
import dev.android.anotheriptvplayer.ui.playlist.AddXtreamPlaylistScreen
import dev.android.anotheriptvplayer.ui.playlist.PlaylistScreen

/** Route names for the app's navigation graph. */
private object Routes {
    /** Blank entry route that decides where to go once the playlists have loaded. */
    const val START = "start"
    const val PLAYLIST_MODE = "playlist_mode"
    const val MULTI_SETUP = "multi_setup"
    const val PLAYLISTS = "playlists"
    const val ADD_XTREAM = "add_xtream"
    const val ADD_M3U = "add_m3u"
    const val DASHBOARD = "dashboard"
    const val MOVIE = "movie"
    const val SERIES = "series"
    const val LIVE_CATEGORY = "live_category"
    const val VOD_CATEGORY = "vod_category"
    const val SERIES_CATEGORY = "series_category"
    const val FAVORITES = "favorites"
    const val PLAYER_MOVIE = "player/movie"
    const val PLAYER_SERIES = "player/series"
    const val PLAYER_LIVE = "player/live"
    const val PLAYER_M3U = "player/m3u"
    const val HISTORY = "history"
    const val DOWNLOADS = "downloads"

    fun addXtream(playlistId: String? = null) =
        if (playlistId != null) "$ADD_XTREAM?$ARG_PLAYLIST_ID=$playlistId" else ADD_XTREAM

    fun addM3u(playlistId: String? = null) =
        if (playlistId != null) "$ADD_M3U?$ARG_PLAYLIST_ID=$playlistId" else ADD_M3U

    fun dashboard(playlistId: String) = "$DASHBOARD/$playlistId"

    fun movie(playlistId: String, streamId: Int) = "$MOVIE/$playlistId/$streamId"

    fun series(playlistId: String, seriesId: Int) = "$SERIES/$playlistId/$seriesId"

    fun liveCategory(playlistId: String, categoryId: String) =
        "$LIVE_CATEGORY/$playlistId/${Uri.encode(categoryId)}"

    fun vodCategory(playlistId: String, categoryId: String) =
        "$VOD_CATEGORY/$playlistId/${Uri.encode(categoryId)}"

    fun seriesCategory(playlistId: String, categoryId: String) =
        "$SERIES_CATEGORY/$playlistId/${Uri.encode(categoryId)}"

    fun favorites(playlistId: String, type: String) = "$FAVORITES/$playlistId/$type"

    fun playerMovie(playlistId: String, streamId: Int) =
        "$PLAYER_MOVIE/$playlistId/$streamId"

    fun playerSeries(playlistId: String, episodeId: String) =
        "$PLAYER_SERIES/$playlistId/${Uri.encode(episodeId)}"

    fun playerLive(playlistId: String, streamId: Int) =
        "$PLAYER_LIVE/$playlistId/$streamId"

    fun playerM3u(playlistId: String, channelId: String) =
        "$PLAYER_M3U/$playlistId/${Uri.encode(channelId)}"

    fun history(playlistId: String) = "$HISTORY/$playlistId"
    fun downloads(playlistId: String) = "$DOWNLOADS/$playlistId"
}

private const val ARG_CHANNEL_ID = "channelId"

private const val ARG_STREAM_ID = "streamId"
private const val ARG_SERIES_ID = "seriesId"
private const val ARG_CATEGORY_ID = "categoryId"
private const val ARG_FAV_TYPE = "type"
private const val ARG_EPISODE_ID = "episodeId"

private const val ARG_PLAYLIST_ID = "playlistId"

@Composable
fun AppNavigation() {
    val navController = rememberNavController()
    val lastPlaylistStore = LocalLastPlaylistStore.current
    val playlistRepository = LocalPlaylistRepository.current
    val playlistModeStore = LocalPlaylistModeStore.current
    val contentStore = LocalPlaylistContentStore.current
    val scope = rememberCoroutineScope()
    val activity = LocalContext.current as? Activity

    val playlists by playlistRepository.observeAll().collectAsState(initial = null)
    val setupMode by playlistModeStore.setupMode.collectAsState()
    val multiViewMode by playlistModeStore.multiViewMode.collectAsState()

    fun openPlaylist(id: String) {
        if (id != PlaylistModeStore.MERGED_PLAYLIST_ID) {
            lastPlaylistStore.write(id)
        }
        navController.navigate(Routes.dashboard(id)) {
            if (setupMode == PlaylistSetupMode.Multi) {
                popUpTo(navController.graph.id) { inclusive = true }
            } else {
                popUpTo(Routes.PLAYLISTS) { inclusive = false }
            }
            launchSingleTop = true
        }
    }

    fun backToPlaylists() {
        lastPlaylistStore.clear()
        val fallbackRoute = if (setupMode == PlaylistSetupMode.Multi) Routes.MULTI_SETUP else Routes.PLAYLISTS
        if (!navController.popBackStack(fallbackRoute, inclusive = false)) {
            navController.navigate(fallbackRoute) {
                popUpTo(navController.graph.id) { inclusive = true }
                launchSingleTop = true
            }
        }
    }

    // Short fade for every nav transition.
    NavHost(
        navController = navController,
        startDestination = Routes.START,
        enterTransition = { fadeIn(tween(120)) },
        exitTransition = { fadeOut(tween(120)) },
        popEnterTransition = { fadeIn(tween(120)) },
        popExitTransition = { fadeOut(tween(120)) },
    ) {
        composable(route = Routes.START) {
            // Blank until the playlist table has been read, then resume or open the chooser.
            LaunchedEffect(playlists) {
                val list = playlists ?: return@LaunchedEffect
                if (list.isNotEmpty()) {
                    if (setupMode == null) {
                        playlistModeStore.setSetupMode(
                            if (list.size > 1) PlaylistSetupMode.Multi else PlaylistSetupMode.Single,
                        )
                    }
                    val effectiveSetup = setupMode
                        ?: if (list.size > 1) PlaylistSetupMode.Multi else PlaylistSetupMode.Single
                    if (effectiveSetup == PlaylistSetupMode.Multi &&
                        multiViewMode == MultiViewMode.Merged &&
                        list.size >= 2
                    ) {
                        navController.navigate(Routes.dashboard(PlaylistModeStore.MERGED_PLAYLIST_ID)) {
                            popUpTo(Routes.START) { inclusive = true }
                            launchSingleTop = true
                        }
                        return@LaunchedEffect
                    }
                    val savedId = lastPlaylistStore.read()
                    val resume = savedId?.let { id -> list.firstOrNull { it.id == id } }
                        ?: if (effectiveSetup == PlaylistSetupMode.Multi) list.first() else null
                    if (resume != null) {
                        navController.navigate(Routes.dashboard(resume.id)) {
                            popUpTo(Routes.START) { inclusive = true }
                            launchSingleTop = true
                        }
                        return@LaunchedEffect
                    }
                    if (savedId != null) lastPlaylistStore.clear()
                    val emptyTarget = if (effectiveSetup == PlaylistSetupMode.Multi) Routes.MULTI_SETUP else Routes.PLAYLISTS
                    navController.navigate(emptyTarget) {
                        popUpTo(Routes.START) { inclusive = true }
                        launchSingleTop = true
                    }
                } else {
                    lastPlaylistStore.clear()
                    val target = when (setupMode) {
                        null -> Routes.PLAYLIST_MODE
                        PlaylistSetupMode.Single -> Routes.PLAYLISTS
                        PlaylistSetupMode.Multi -> Routes.MULTI_SETUP
                    }
                    navController.navigate(target) {
                        popUpTo(Routes.START) { inclusive = true }
                        launchSingleTop = true
                    }
                }
            }
        }

        composable(route = Routes.PLAYLIST_MODE) {
            PlaylistModeScreen(
                onSelect = { chosen ->
                    playlistModeStore.setSetupMode(chosen)
                    val dest = if (chosen == PlaylistSetupMode.Single) {
                        Routes.PLAYLISTS
                    } else {
                        Routes.MULTI_SETUP
                    }
                    navController.navigate(dest) {
                        popUpTo(navController.graph.id) { inclusive = true }
                        launchSingleTop = true
                    }
                },
            )
        }

        composable(route = Routes.MULTI_SETUP) {
            val list = playlists.orEmpty()
            MultiPlaylistSetupScreen(
                onAddXtream = { navController.navigate(Routes.addXtream()) },
                onAddM3u = { navController.navigate(Routes.addM3u()) },
                onEditXtream = { id -> navController.navigate(Routes.addXtream(id)) },
                onEditM3u = { id -> navController.navigate(Routes.addM3u(id)) },
                onContinue = { mode, currentList ->
                    playlistModeStore.setSetupMode(PlaylistSetupMode.Multi)
                    playlistModeStore.setMultiViewMode(mode)
                    if (mode == MultiViewMode.Merged && currentList.size >= 2) {
                        openPlaylist(PlaylistModeStore.MERGED_PLAYLIST_ID)
                    } else {
                        val resume = currentList.firstOrNull { it.id == lastPlaylistStore.read() }
                            ?: currentList.firstOrNull()
                        if (resume != null) openPlaylist(resume.id)
                    }
                },
                onBack = if (list.isNotEmpty() && navController.previousBackStackEntry != null) {
                    {
                        if (multiViewMode == MultiViewMode.Merged && list.size >= 2) {
                            openPlaylist(PlaylistModeStore.MERGED_PLAYLIST_ID)
                        } else {
                            val resume = list.firstOrNull { it.id == lastPlaylistStore.read() } ?: list.first()
                            openPlaylist(resume.id)
                        }
                    }
                } else if (list.isEmpty()) {
                    {
                        playlistModeStore.clearSetupMode()
                        navController.navigate(Routes.PLAYLIST_MODE) {
                            popUpTo(navController.graph.id) { inclusive = true }
                        }
                    }
                } else null,
                onSwitchToSingle = {
                    playlistModeStore.setSetupMode(PlaylistSetupMode.Single)
                    navController.navigate(Routes.PLAYLISTS) {
                        popUpTo(navController.graph.id) { inclusive = true }
                    }
                },
            )
        }

        composable(route = Routes.PLAYLISTS) {
            PlaylistScreen(
                onAddXtream = { navController.navigate(Routes.addXtream()) },
                onAddM3u = { navController.navigate(Routes.addM3u()) },
                onEditXtream = { id -> navController.navigate(Routes.addXtream(id)) },
                onEditM3u = { id -> navController.navigate(Routes.addM3u(id)) },
                onOpenPlaylist = ::openPlaylist,
            )
        }

        composable(
            route = "${Routes.ADD_XTREAM}?$ARG_PLAYLIST_ID={$ARG_PLAYLIST_ID}",
            arguments = listOf(
                navArgument(ARG_PLAYLIST_ID) {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
        ) { backStackEntry ->
            val editingId = backStackEntry.arguments?.getString(ARG_PLAYLIST_ID)
            val nextNum = (playlists?.size ?: 0) + 1
            AddXtreamPlaylistScreen(
                editingPlaylistId = editingId,
                defaultName = if (editingId == null && setupMode == PlaylistSetupMode.Multi) "Playlist $nextNum" else null,
                onCancel = { navController.popBackStack() },
                onSaved = { id ->
                    if (editingId != null || setupMode == PlaylistSetupMode.Multi) {
                        lastPlaylistStore.write(id)
                        navController.popBackStack()
                    } else {
                        openPlaylist(id)
                    }
                },
            )
        }

        composable(
            route = "${Routes.ADD_M3U}?$ARG_PLAYLIST_ID={$ARG_PLAYLIST_ID}",
            arguments = listOf(
                navArgument(ARG_PLAYLIST_ID) {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
        ) { backStackEntry ->
            val editingId = backStackEntry.arguments?.getString(ARG_PLAYLIST_ID)
            AddM3UPlaylistScreen(
                editingPlaylistId = editingId,
                onCancel = { navController.popBackStack() },
                onSaved = { id ->
                    if (editingId != null || setupMode == PlaylistSetupMode.Multi) {
                        lastPlaylistStore.write(id)
                        navController.popBackStack()
                    } else {
                        openPlaylist(id)
                    }
                },
            )
        }

        composable(
            route = "${Routes.DASHBOARD}/{$ARG_PLAYLIST_ID}",
            arguments = listOf(
                navArgument(ARG_PLAYLIST_ID) {
                    type = NavType.StringType
                    nullable = false
                },
            ),
        ) { backStackEntry ->
            val id = backStackEntry.arguments?.getString(ARG_PLAYLIST_ID)
                ?: return@composable
            val isMerged = id == PlaylistModeStore.MERGED_PLAYLIST_ID
            val currentPlaylists = playlists.orEmpty()

            // Branch on playlist kind: Xtream dashboards have the
            // Live/VOD/Series triple, M3U has one flat channel list.
            var resolvedKind by androidx.compose.runtime.remember(id, currentPlaylists) {
                androidx.compose.runtime.mutableStateOf<PlaylistKind?>(null)
            }
            androidx.compose.runtime.LaunchedEffect(id, currentPlaylists) {
                resolvedKind = if (isMerged) {
                    if (currentPlaylists.isNotEmpty() && currentPlaylists.all { it.kind == PlaylistKind.M3U }) {
                        PlaylistKind.M3U
                    } else {
                        PlaylistKind.XTREAM
                    }
                } else {
                    playlistRepository.find(id)?.kind ?: PlaylistKind.XTREAM
                }
            }

            val deletePlaylist: () -> Unit = {
                scope.launch {
                    if (isMerged) {
                        lastPlaylistStore.clear()
                        playlistModeStore.setMultiViewMode(MultiViewMode.Manual)
                        navController.navigate(Routes.MULTI_SETUP) {
                            popUpTo(navController.graph.id) { inclusive = true }
                        }
                        currentPlaylists.forEach { playlistRepository.remove(it.id) }
                    } else {
                        val remaining = currentPlaylists.filter { it.id != id }
                        playlistRepository.remove(id)
                        if (setupMode == PlaylistSetupMode.Multi && remaining.isNotEmpty()) {
                            openPlaylist(remaining.first().id)
                        } else {
                            backToPlaylists()
                        }
                    }
                }
            }

            val onDashboardBack: () -> Unit = {
                if (setupMode == PlaylistSetupMode.Multi) {
                    activity?.finish()
                } else {
                    backToPlaylists()
                }
            }
            val onSelectPlaylist: (String) -> Unit = { targetId ->
                playlistModeStore.setMultiViewMode(MultiViewMode.Manual)
                openPlaylist(targetId)
            }
            val onSelectMerged: () -> Unit = {
                playlistModeStore.setMultiViewMode(MultiViewMode.Merged)
                openPlaylist(PlaylistModeStore.MERGED_PLAYLIST_ID)
            }
            val onManagePlaylists: () -> Unit = {
                navController.navigate(Routes.MULTI_SETUP)
            }
            val onUpgradeToMulti: () -> Unit = {
                playlistModeStore.setSetupMode(PlaylistSetupMode.Multi)
                navController.navigate(Routes.MULTI_SETUP)
            }

            when (resolvedKind) {
                PlaylistKind.M3U -> {
                    M3uDashboardScreen(
                        playlistId = id,
                        onBack = onDashboardBack,
                        onPlayChannel = { channelPlaylistId, channelId, _, _ ->
                            navController.navigate(Routes.playerM3u(channelPlaylistId, channelId))
                        },
                        onSelectPlaylist = onSelectPlaylist,
                        onSelectMerged = onSelectMerged,
                        onManagePlaylists = onManagePlaylists,
                    )
                }
                else -> {
                    PlaylistDashboardScreen(
                        playlistId = id,
                        onBack = onDashboardBack,
                        onOpenMovie = { pid, streamId ->
                            navController.navigate(Routes.movie(pid, streamId))
                        },
                        onOpenSeries = { pid, seriesId ->
                            navController.navigate(Routes.series(pid, seriesId))
                        },
                        onOpenLiveCategory = { catId ->
                            navController.navigate(Routes.liveCategory(id, catId))
                        },
                        onOpenVodCategory = { catId ->
                            navController.navigate(Routes.vodCategory(id, catId))
                        },
                        onOpenSeriesCategory = { catId ->
                            navController.navigate(Routes.seriesCategory(id, catId))
                        },
                        onOpenFavorites = { type ->
                            navController.navigate(Routes.favorites(id, type))
                        },
                        onPlayLive = { pid, streamId ->
                            navController.navigate(Routes.playerLive(pid, streamId))
                        },
                        onPlayM3uChannel = { pid, channelId ->
                            navController.navigate(Routes.playerM3u(pid, channelId))
                        },
                        onOpenDownloads = {
                            navController.navigate(Routes.downloads(id))
                        },
                        onOpenHistory = {
                            navController.navigate(Routes.history(id))
                        },
                        onResumeEpisode = { pid, eid ->
                            navController.navigate(Routes.playerSeries(pid, eid))
                        },
                        onSwitchPlaylist = ::backToPlaylists,
                        onEditPlaylist = { navController.navigate(Routes.addXtream(id)) },
                        onSignOut = deletePlaylist,
                        onSelectPlaylist = onSelectPlaylist,
                        onSelectMerged = onSelectMerged,
                        onManagePlaylists = onManagePlaylists,
                        onUpgradeToMulti = onUpgradeToMulti,
                        appVersion = dev.android.anotheriptvplayer.BuildConfig.VERSION_NAME,
                    )
                }
            }
        }

        composable(
            route = "${Routes.MOVIE}/{$ARG_PLAYLIST_ID}/{$ARG_STREAM_ID}",
            arguments = listOf(
                navArgument(ARG_PLAYLIST_ID) {
                    type = NavType.StringType
                    nullable = false
                },
                navArgument(ARG_STREAM_ID) {
                    type = NavType.IntType
                },
            ),
        ) { backStackEntry ->
            val playlistId = backStackEntry.arguments?.getString(ARG_PLAYLIST_ID)
                ?: return@composable
            val streamId = backStackEntry.arguments?.getInt(ARG_STREAM_ID)
                ?: return@composable
            MovieDetailScreen(
                playlistId = playlistId,
                streamId = streamId,
                onBack = { navController.popBackStack() },
                onPlay = {
                    navController.navigate(Routes.playerMovie(playlistId, streamId))
                },
            )
        }

        composable(
            route = "${Routes.PLAYER_MOVIE}/{$ARG_PLAYLIST_ID}/{$ARG_STREAM_ID}",
            arguments = listOf(
                navArgument(ARG_PLAYLIST_ID) { type = NavType.StringType },
                navArgument(ARG_STREAM_ID) { type = NavType.IntType },
            ),
        ) { backStackEntry ->
            val playlistId = backStackEntry.arguments?.getString(ARG_PLAYLIST_ID)
                ?: return@composable
            val streamId = backStackEntry.arguments?.getInt(ARG_STREAM_ID)
                ?: return@composable
            PlayerScreen(
                playlistId = playlistId,
                streamRef = streamId.toString(),
                kind = PlayerViewModel.Kind.MOVIE,
                onBack = { navController.popBackStack() },
            )
        }

        composable(
            route = "${Routes.PLAYER_SERIES}/{$ARG_PLAYLIST_ID}/{$ARG_EPISODE_ID}",
            arguments = listOf(
                navArgument(ARG_PLAYLIST_ID) { type = NavType.StringType },
                navArgument(ARG_EPISODE_ID) { type = NavType.StringType },
            ),
        ) { backStackEntry ->
            val playlistId = backStackEntry.arguments?.getString(ARG_PLAYLIST_ID)
                ?: return@composable
            val episodeId = backStackEntry.arguments?.getString(ARG_EPISODE_ID)
                ?: return@composable
            PlayerScreen(
                playlistId = playlistId,
                streamRef = episodeId,
                kind = PlayerViewModel.Kind.SERIES_EPISODE,
                onBack = { navController.popBackStack() },
                onPlayNextEpisode = { nextId ->
                    // Replace the current player entry so back goes to the
                    // series detail rather than the previous episode.
                    navController.navigate(Routes.playerSeries(playlistId, nextId)) {
                        popUpTo("${Routes.PLAYER_SERIES}/{$ARG_PLAYLIST_ID}/{$ARG_EPISODE_ID}") {
                            inclusive = true
                        }
                        launchSingleTop = true
                    }
                },
            )
        }

        composable(
            route = "${Routes.PLAYER_M3U}/{$ARG_PLAYLIST_ID}/{$ARG_CHANNEL_ID}",
            arguments = listOf(
                navArgument(ARG_PLAYLIST_ID) { type = NavType.StringType },
                navArgument(ARG_CHANNEL_ID) { type = NavType.StringType },
            ),
        ) { backStackEntry ->
            val playlistId = backStackEntry.arguments?.getString(ARG_PLAYLIST_ID)
                ?: return@composable
            val channelId = backStackEntry.arguments?.getString(ARG_CHANNEL_ID)
                ?: return@composable
            PlayerScreen(
                playlistId = playlistId,
                streamRef = channelId,
                kind = PlayerViewModel.Kind.M3U_CHANNEL,
                onBack = { navController.popBackStack() },
            )
        }

        composable(
            route = "${Routes.PLAYER_LIVE}/{$ARG_PLAYLIST_ID}/{$ARG_STREAM_ID}",
            arguments = listOf(
                navArgument(ARG_PLAYLIST_ID) { type = NavType.StringType },
                navArgument(ARG_STREAM_ID) { type = NavType.IntType },
            ),
        ) { backStackEntry ->
            val playlistId = backStackEntry.arguments?.getString(ARG_PLAYLIST_ID)
                ?: return@composable
            val streamId = backStackEntry.arguments?.getInt(ARG_STREAM_ID)
                ?: return@composable
            PlayerScreen(
                playlistId = playlistId,
                streamRef = streamId.toString(),
                kind = PlayerViewModel.Kind.LIVE,
                onBack = { navController.popBackStack() },
            )
        }

        composable(
            route = "${Routes.SERIES}/{$ARG_PLAYLIST_ID}/{$ARG_SERIES_ID}",
            arguments = listOf(
                navArgument(ARG_PLAYLIST_ID) {
                    type = NavType.StringType
                    nullable = false
                },
                navArgument(ARG_SERIES_ID) {
                    type = NavType.IntType
                },
            ),
        ) { backStackEntry ->
            val playlistId = backStackEntry.arguments?.getString(ARG_PLAYLIST_ID)
                ?: return@composable
            val seriesId = backStackEntry.arguments?.getInt(ARG_SERIES_ID)
                ?: return@composable
            SeriesDetailScreen(
                playlistId = playlistId,
                seriesId = seriesId,
                onBack = { navController.popBackStack() },
                onPlayEpisode = { episodeId ->
                    navController.navigate(Routes.playerSeries(playlistId, episodeId))
                },
            )
        }

        composable(
            route = "${Routes.LIVE_CATEGORY}/{$ARG_PLAYLIST_ID}/{$ARG_CATEGORY_ID}",
            arguments = listOf(
                navArgument(ARG_PLAYLIST_ID) { type = NavType.StringType },
                navArgument(ARG_CATEGORY_ID) { type = NavType.StringType },
            ),
        ) { backStackEntry ->
            val playlistId = backStackEntry.arguments?.getString(ARG_PLAYLIST_ID)
                ?: return@composable
            val categoryId = backStackEntry.arguments?.getString(ARG_CATEGORY_ID)
                ?: return@composable
            val mergedM3u by contentStore.mergedM3uChannels.collectAsState()
            LiveCategoryDetailScreen(
                playlistId = playlistId,
                categoryId = categoryId,
                onBack = { navController.popBackStack() },
                onPlayChannel = { pid, streamId ->
                    val m3u = mergedM3u[streamId]
                    if (m3u != null) {
                        navController.navigate(Routes.playerM3u(m3u.playlistId, m3u.id))
                    } else {
                        navController.navigate(Routes.playerLive(pid, streamId))
                    }
                },
            )
        }

        composable(
            route = "${Routes.VOD_CATEGORY}/{$ARG_PLAYLIST_ID}/{$ARG_CATEGORY_ID}",
            arguments = listOf(
                navArgument(ARG_PLAYLIST_ID) { type = NavType.StringType },
                navArgument(ARG_CATEGORY_ID) { type = NavType.StringType },
            ),
        ) { backStackEntry ->
            val playlistId = backStackEntry.arguments?.getString(ARG_PLAYLIST_ID)
                ?: return@composable
            val categoryId = backStackEntry.arguments?.getString(ARG_CATEGORY_ID)
                ?: return@composable
            MovieCategoryDetailScreen(
                playlistId = playlistId,
                categoryId = categoryId,
                onBack = { navController.popBackStack() },
                onOpenMovie = { pid, streamId ->
                    navController.navigate(Routes.movie(pid, streamId))
                },
            )
        }

        composable(
            route = "${Routes.SERIES_CATEGORY}/{$ARG_PLAYLIST_ID}/{$ARG_CATEGORY_ID}",
            arguments = listOf(
                navArgument(ARG_PLAYLIST_ID) { type = NavType.StringType },
                navArgument(ARG_CATEGORY_ID) { type = NavType.StringType },
            ),
        ) { backStackEntry ->
            val playlistId = backStackEntry.arguments?.getString(ARG_PLAYLIST_ID)
                ?: return@composable
            val categoryId = backStackEntry.arguments?.getString(ARG_CATEGORY_ID)
                ?: return@composable
            SeriesCategoryDetailScreen(
                playlistId = playlistId,
                categoryId = categoryId,
                onBack = { navController.popBackStack() },
                onOpenSeries = { pid, seriesId ->
                    navController.navigate(Routes.series(pid, seriesId))
                },
            )
        }

        composable(
            route = "${Routes.FAVORITES}/{$ARG_PLAYLIST_ID}/{$ARG_FAV_TYPE}",
            arguments = listOf(
                navArgument(ARG_PLAYLIST_ID) { type = NavType.StringType },
                navArgument(ARG_FAV_TYPE) { type = NavType.StringType },
            ),
        ) { backStackEntry ->
            val playlistId = backStackEntry.arguments?.getString(ARG_PLAYLIST_ID)
                ?: return@composable
            val type = backStackEntry.arguments?.getString(ARG_FAV_TYPE) ?: "vod"
            FavoritesScreen(
                playlistId = playlistId,
                initialType = type,
                onBack = { navController.popBackStack() },
                onOpenMovie = { pid, streamId ->
                    navController.navigate(Routes.movie(pid, streamId))
                },
                onOpenSeries = { pid, seriesId ->
                    navController.navigate(Routes.series(pid, seriesId))
                },
                onPlayLive = { pid, streamId ->
                    navController.navigate(Routes.playerLive(pid, streamId))
                },
            )
        }


        composable(
            route = "${Routes.HISTORY}/{$ARG_PLAYLIST_ID}",
            arguments = listOf(navArgument(ARG_PLAYLIST_ID) { type = NavType.StringType }),
        ) { backStackEntry ->
            val id = backStackEntry.arguments?.getString(ARG_PLAYLIST_ID) ?: return@composable
            WatchHistoryScreen(
                playlistId = id,
                onBack = { navController.popBackStack() },
                onResumeMovie = { pid, sid -> navController.navigate(Routes.movie(pid, sid)) },
                onResumeSeries = { pid, eid -> navController.navigate(Routes.playerSeries(pid, eid)) },
                onPlayLive = { pid, sid -> navController.navigate(Routes.playerLive(pid, sid)) },
            )
        }

        composable(
            route = "${Routes.DOWNLOADS}/{$ARG_PLAYLIST_ID}",
            arguments = listOf(navArgument(ARG_PLAYLIST_ID) { type = NavType.StringType }),
        ) { backStackEntry ->
            val id = backStackEntry.arguments?.getString(ARG_PLAYLIST_ID) ?: return@composable
            DownloadsScreen(
                playlistId = id,
                onBack = { navController.popBackStack() },
            )
        }

    }
}
