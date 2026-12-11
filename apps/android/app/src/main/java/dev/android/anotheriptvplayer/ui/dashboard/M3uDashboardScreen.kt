package dev.android.anotheriptvplayer.ui.dashboard

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import dev.android.anotheriptvplayer.AnotherIptvPlayerApp
import dev.android.anotheriptvplayer.R
import dev.android.anotheriptvplayer.data.CatalogTextSearch
import dev.android.anotheriptvplayer.data.PlaylistModeStore
import dev.android.anotheriptvplayer.data.PlaylistSetupMode
import dev.android.anotheriptvplayer.data.local.M3uChannelEntity
import dev.android.anotheriptvplayer.ui.LocalPlaylistModeStore
import dev.android.anotheriptvplayer.ui.LocalPlaylistRepository
import dev.android.anotheriptvplayer.ui.components.PlaylistSourceTag
import dev.android.anotheriptvplayer.ui.components.PlaylistSwitcherButton
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.android.anotheriptvplayer.ui.components.TvSafeSearchField
import dev.android.anotheriptvplayer.ui.components.rememberAsyncFiltered
import dev.android.anotheriptvplayer.ui.components.rememberSteppedSearchQuery
import dev.android.anotheriptvplayer.ui.components.tvFocusBorder
import dev.android.anotheriptvplayer.ui.components.tvRowClickable
import kotlinx.coroutines.launch

/**
 * M3U playlist dashboard — single scroll of channels grouped by EXTGRP /
 * `group-title`. iOS counterpart: `M3UDashboardView` + `M3UChannelsView`.
 *
 * Differs from the Xtream dashboard ([PlaylistDashboardScreen]) in two ways:
 *  - M3U has no VOD/series split, just a flat channels list.
 *  - Favourites live in a separate Room table (`m3uFavorite`) keyed by the
 *    channel's deterministic SHA-256 id.
 *
 * Search filters in-memory through [CatalogTextSearch.matches]; a 310K-channel
 * playlist with a `loadPlaylistSuspending` already in `_channels` filters in
 * a single frame.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun M3uDashboardScreen(
    playlistId: String,
    onBack: () -> Unit,
    onPlayChannel: (playlistId: String, channelId: String, url: String, title: String) -> Unit,
    onSelectPlaylist: (String) -> Unit = {},
    onSelectMerged: () -> Unit = {},
    onManagePlaylists: () -> Unit = {},
) {
    val context = LocalContext.current
    val app = context.applicationContext as AnotherIptvPlayerApp
    val repository = LocalPlaylistRepository.current
    val modeStore = LocalPlaylistModeStore.current
    val store = app.m3uContentStore
    val favorites = app.m3uFavoriteStore
    val scope = rememberCoroutineScope()

    val isMerged = playlistId == PlaylistModeStore.MERGED_PLAYLIST_ID
    val allPlaylists by repository.observeAll().collectAsStateWithLifecycle(initialValue = emptyList())
    val setupMode by modeStore.setupMode.collectAsState()
    val mergeStrategy by modeStore.categoryMergeStrategy.collectAsState()

    BackHandler { onBack() }

    val otherGroupLabel = stringResource(R.string.m3u_other_group)
    LaunchedEffect(playlistId, allPlaylists, mergeStrategy) {
        store.ungroupedLabel = otherGroupLabel
        if (isMerged) {
            if (allPlaylists.isNotEmpty()) {
                favorites.track(allPlaylists.map { it.id })
                store.loadMergedPlaylistsSuspending(allPlaylists, mergeStrategy = mergeStrategy)
            }
        } else {
            val playlist = repository.find(playlistId) ?: return@LaunchedEffect
            favorites.track(playlistId)
            store.loadPlaylistSuspending(playlist)
        }
    }

    val isLoading by store.isLoading.collectAsState()
    val channels by store.channels.collectAsState()
    val groupNames by store.groupNames.collectAsState()
    val channelsByGroup by store.channelsByGroup.collectAsState()
    val playlistTagsById by store.playlistTagsById.collectAsState()
    val groupTagsByName by store.groupTagsByName.collectAsState()
    val favoriteIds by favorites.favoriteIds.collectAsState()
    val loadError by store.loadError.collectAsState()

    var query by remember { mutableStateOf("") }
    val steppedSearch = rememberSteppedSearchQuery(query)
    val activeQuery = steppedSearch.activeQuery
    val filtered = rememberAsyncFiltered(activeQuery, channels) {
        if (activeQuery.isBlank()) {
            channels
        } else {
            val tokens = CatalogTextSearch.compileQuery(activeQuery)
            channels.filter { CatalogTextSearch.matchesCompiled(tokens, it.name) }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(R.string.screen_m3u_channels)) },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.tvFocusBorder(CircleShape, width = 2.dp),
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.common_back),
                        )
                    }
                },
                actions = {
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
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            TvSafeSearchField(
                value = query,
                onValueChange = { query = it },
                placeholder = stringResource(R.string.common_search) + "…",
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                textColor = MaterialTheme.colorScheme.onSurface,
                placeholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                iconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                verticalPadding = 12.dp,
                onSubmit = steppedSearch.commitNow,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )

            when {
                isLoading && channels.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                loadError != null && channels.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Text(loadError ?: stringResource(R.string.m3u_load_error_generic), style = MaterialTheme.typography.bodyMedium)
                    }
                }
                activeQuery.isNotBlank() -> {
                    // Flat search results — skip grouping.
                    val state = rememberLazyListState()
                    LazyColumn(
                        state = state,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    ) {
                        items(filtered, key = { it.id }) { channel ->
                            M3uChannelRow(
                                channel = channel,
                                isFavorite = channel.id in favoriteIds,
                                sourceTag = if (isMerged) playlistTagsById[channel.playlistId] else null,
                                onPlay = { onPlayChannel(channel.playlistId, channel.id, channel.url, channel.name) },
                                onToggleFavorite = { scope.launch { favorites.toggle(channel) } },
                            )
                        }
                    }
                }
                else -> {
                    val state = rememberLazyListState()
                    LazyColumn(
                        state = state,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    ) {
                        groupNames.forEach { group ->
                            val list = channelsByGroup[group].orEmpty()
                            if (list.isEmpty()) return@forEach
                            item(key = "header:$group") {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                                ) {
                                    Text(
                                        text = "$group  •  ${list.size}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    if (isMerged) {
                                        PlaylistSourceTag(tag = groupTagsByName[group])
                                    }
                                }
                            }
                            items(list, key = { it.id }) { channel ->
                                M3uChannelRow(
                                    channel = channel,
                                    isFavorite = channel.id in favoriteIds,
                                    sourceTag = if (isMerged) playlistTagsById[channel.playlistId] else null,
                                    onPlay = {
                                        onPlayChannel(channel.playlistId, channel.id, channel.url, channel.name)
                                    },
                                    onToggleFavorite = { scope.launch { favorites.toggle(channel) } },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun M3uChannelRow(
    channel: M3uChannelEntity,
    isFavorite: Boolean,
    sourceTag: String? = null,
    onPlay: () -> Unit,
    onToggleFavorite: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .tvRowClickable(RoundedCornerShape(10.dp), onPlay)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val logo = channel.tvgLogo
                if (!logo.isNullOrBlank()) {
                    AsyncImage(
                        model = logo,
                        contentDescription = null,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surface),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surface),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Default.LiveTv,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = channel.name,
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    channel.groupTitle?.takeIf { it.isNotBlank() }?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (sourceTag != null) {
                    Spacer(Modifier.width(8.dp))
                    PlaylistSourceTag(tag = sourceTag)
                }
            }
            IconButton(
                onClick = onToggleFavorite,
                modifier = Modifier.tvFocusBorder(CircleShape, width = 2.dp),
            ) {
                Icon(
                    imageVector = if (isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                    contentDescription = if (isFavorite) stringResource(R.string.detail_favorite_remove) else stringResource(R.string.detail_favorite_add),
                    tint = if (isFavorite) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
