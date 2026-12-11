package dev.android.anotheriptvplayer.ui.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import dev.android.anotheriptvplayer.AnotherIptvPlayerApp
import dev.android.anotheriptvplayer.data.CatalogTextSearch
import dev.android.anotheriptvplayer.data.applyOrder
import dev.android.anotheriptvplayer.data.local.CategoryEntity
import dev.android.anotheriptvplayer.data.local.LiveStreamWithCategory
import dev.android.anotheriptvplayer.data.local.M3uChannelEntity
import dev.android.anotheriptvplayer.ui.components.PlaylistSourceTag
import dev.android.anotheriptvplayer.ui.components.rememberAsyncFiltered
import dev.android.anotheriptvplayer.ui.theme.SmartersAccent
import dev.android.anotheriptvplayer.ui.theme.SmartersAccentSoft

/**
 * Live TV as three panes: categories, the channels of the selected category,
 * and a preview + programme guide for the selected channel. One click selects
 * a channel (starts the preview); clicking it again, or the preview, opens the
 * full player. Built for landscape phones and Fire TV, so every row is
 * focusable and highlights under the D-pad.
 *
 * While [query] is set, the categories pane is replaced by search results from
 * every visible category.
 */
@Composable
fun LiveListBody(
    playlistId: String,
    allCategories: List<CategoryEntity>,
    byCategoryId: Map<String, List<LiveStreamWithCategory>>,
    streamsLoading: Boolean,
    onPlayChannel: (playlistId: String, streamId: Int) -> Unit,
    modifier: Modifier = Modifier,
    query: String = "",
    playlistTagsById: Map<String, String> = emptyMap(),
    categoryTagsById: Map<String, String> = emptyMap(),
    mergedM3uChannels: Map<Int, M3uChannelEntity> = emptyMap(),
) {
    val context = LocalContext.current
    val orderStore = remember { (context.applicationContext as AnotherIptvPlayerApp).categoryOrderStore }
    val savedOrder by orderStore.order(playlistId).collectAsStateWithLifecycle()
    // Re-applied on every refresh, so a channel pull never loses the order.
    val categories = remember(allCategories, savedOrder) { allCategories.applyOrder(savedOrder) }
    var showSort by remember { mutableStateOf(false) }

    // Saveable so coming back from the full player lands on the same channel.
    var savedCategoryId by rememberSaveable { mutableStateOf<String?>(null) }
    val selectedId = savedCategoryId?.takeIf { id -> categories.any { it.id == id } }
        ?: categories.firstOrNull()?.id
    var selectedChannelKey by rememberSaveable { mutableStateOf<String?>(null) }

    val searching = query.isNotBlank()
    val searchResults = rememberAsyncFiltered(query, categories, byCategoryId) {
        if (query.isBlank()) {
            emptyList()
        } else {
            val tokens = CatalogTextSearch.compileQuery(query)
            categories
                .flatMap { byCategoryId[it.id].orEmpty() }
                .filter { CatalogTextSearch.matchesCompiled(tokens, it.stream.name) }
                .distinctBy { it.id }
        }
    }
    val channels = if (searching) {
        searchResults
    } else {
        byCategoryId[selectedId].orEmpty()
    }
    val selectedChannel = remember(byCategoryId, selectedChannelKey) {
        selectedChannelKey?.let { key ->
            byCategoryId.values.asSequence().flatten().firstOrNull { it.id == key }?.stream
        }
    }
    val showSourceBadge = playlistTagsById.size > 1

    Row(modifier = modifier.fillMaxSize()) {
        if (!searching) {
            LazyColumn(
                modifier = Modifier
                    .weight(0.24f)
                    .fillMaxHeight()
                    .background(Color(0x99000000)),
            ) {
                item(key = "sort-header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Categories",
                            color = SmartersAccentSoft,
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = { showSort = true }) {
                            Icon(Icons.Default.SwapVert, contentDescription = "Sort categories", tint = Color.White)
                        }
                    }
                }
                items(categories, key = { it.id }) { category ->
                    ListRow(
                        selected = category.id == selectedId,
                        onClick = { savedCategoryId = category.id },
                    ) {
                        Text(
                            text = category.name,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = Color.White,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        if (showSourceBadge) {
                            PlaylistSourceTag(
                                tag = categoryTagsById[category.id],
                                modifier = Modifier.padding(horizontal = 6.dp),
                            )
                        }
                        Text(
                            text = (byCategoryId[category.id]?.size ?: 0).toString(),
                            color = SmartersAccentSoft,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }

        val channelsWeight = if (searching) 0.55f else 0.34f
        if (streamsLoading && channels.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(channelsWeight)
                    .fillMaxHeight(),
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator() }
        } else if (searching && channels.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(channelsWeight)
                    .fillMaxHeight(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "No channels found",
                    color = Color.White,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(channelsWeight)
                    .fillMaxHeight(),
            ) {
                itemsIndexed(channels, key = { _, row -> row.id }) { index, row ->
                    val isSelected = row.id == selectedChannelKey
                    ListRow(
                        selected = isSelected,
                        onClick = {
                            if (isSelected) onPlayChannel(row.stream.playlistId, row.stream.streamId)
                            else selectedChannelKey = row.id
                        },
                    ) {
                        if (!searching) {
                            Text(
                                text = (index + 1).toString(),
                                color = SmartersAccentSoft,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(end = 10.dp),
                            )
                        }
                        AsyncImage(
                            model = row.stream.streamIcon,
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .size(36.dp)
                                .padding(end = 10.dp),
                        )
                        Text(
                            text = row.stream.name,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = Color.White,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f),
                        )
                        if (showSourceBadge) {
                            PlaylistSourceTag(
                                tag = playlistTagsById[row.stream.playlistId],
                                modifier = Modifier.padding(start = 8.dp),
                            )
                        }
                        if (searching) {
                            Text(
                                text = row.categoryName,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = SmartersAccentSoft,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(start = 12.dp),
                            )
                        }
                    }
                }
            }
        }

        LivePreviewPane(
            playlistId = playlistId,
            channel = selectedChannel,
            directStreamUrl = selectedChannel?.streamId?.let { mergedM3uChannels[it]?.url },
            sourceTag = if (showSourceBadge) selectedChannel?.playlistId?.let { playlistTagsById[it] } else null,
            onOpenFullscreen = onPlayChannel,
            modifier = Modifier.weight(if (searching) 0.45f else 0.42f),
        )
    }

    if (showSort) {
        CategoryOrderDialog(
            displayNames = categories.map { it.name },
            savedOrder = savedOrder,
            onSave = { orderStore.setOrder(playlistId, it) },
            onReset = { orderStore.clear(playlistId) },
            onDismiss = { showSort = false },
        )
    }
}

@Composable
private fun ListRow(
    selected: Boolean,
    onClick: () -> Unit,
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val tint = when {
        focused -> SmartersAccent.copy(alpha = 0.55f)
        selected -> SmartersAccent.copy(alpha = 0.35f)
        else -> Color.Transparent
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(tint)
            // Before `clickable` so it sees the D-pad focus `clickable` enables.
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start,
        content = content,
    )
}
