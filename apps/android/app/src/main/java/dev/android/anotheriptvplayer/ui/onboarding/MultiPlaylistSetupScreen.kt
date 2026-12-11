package dev.android.anotheriptvplayer.ui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MergeType
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.automirrored.filled.Rule
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Spellcheck
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.android.anotheriptvplayer.R
import dev.android.anotheriptvplayer.data.CategoryMergeStrategy
import dev.android.anotheriptvplayer.data.MultiViewMode
import dev.android.anotheriptvplayer.data.PlaylistModeStore
import dev.android.anotheriptvplayer.model.Playlist
import dev.android.anotheriptvplayer.model.PlaylistKind
import dev.android.anotheriptvplayer.ui.LocalPlaylistModeStore
import dev.android.anotheriptvplayer.ui.LocalPlaylistRepository
import dev.android.anotheriptvplayer.ui.components.tvFocusBorder
import dev.android.anotheriptvplayer.ui.theme.SmartersAccent
import dev.android.anotheriptvplayer.ui.theme.SmartersAccentSoft
import kotlinx.coroutines.launch

/**
 * Multi-Playlist setup screen:
 *  - Add, edit, and remove up to 3 playlists (Xtream Codes or M3U).
 *  - Choose how to use them: Attempt Merge (2–3 playlists) or Manual Switcher
 *    (top right of the app).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MultiPlaylistSetupScreen(
    onAddXtream: () -> Unit,
    onAddM3u: () -> Unit,
    onEditXtream: (String) -> Unit,
    onEditM3u: (String) -> Unit,
    onContinue: (MultiViewMode, List<Playlist>) -> Unit,
    onBack: (() -> Unit)? = null,
    onSwitchToSingle: (() -> Unit)? = null,
) {
    val repository = LocalPlaylistRepository.current
    val modeStore = LocalPlaylistModeStore.current
    val playlists by repository.observeAll().collectAsStateWithLifecycle(initialValue = emptyList())
    val savedViewMode by modeStore.multiViewMode.collectAsState()
    val savedMergeStrategy by modeStore.categoryMergeStrategy.collectAsState()
    var selectedViewMode by remember(savedViewMode) { mutableStateOf(savedViewMode) }
    var selectedMergeStrategy by remember(savedMergeStrategy) { mutableStateOf(savedMergeStrategy) }
    var playlistToDelete by remember { mutableStateOf<Playlist?>(null) }
    val scope = rememberCoroutineScope()

    val canAddMore = playlists.size < PlaylistModeStore.MAX_MULTI_PLAYLISTS
    val canMerge = playlists.size >= 2
    val effectiveViewMode = if (selectedViewMode == MultiViewMode.Merged && canMerge) {
        MultiViewMode.Merged
    } else {
        MultiViewMode.Manual
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.multi_setup_title),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(SmartersAccent.copy(alpha = 0.25f))
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = "${playlists.size} / ${PlaylistModeStore.MAX_MULTI_PLAYLISTS}",
                                style = MaterialTheme.typography.labelMedium,
                                color = SmartersAccentSoft,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                },
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.common_back),
                            )
                        }
                    }
                },
                actions = {
                    if (onSwitchToSingle != null && playlists.isEmpty()) {
                        TextButton(onClick = onSwitchToSingle) {
                            Text(stringResource(R.string.multi_setup_use_single))
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    text = stringResource(R.string.multi_setup_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.78f),
                )

                // Added playlists list
                if (playlists.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.empty_no_playlists),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = stringResource(R.string.multi_setup_empty_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        playlists.forEachIndexed { index, playlist ->
                            MultiPlaylistRow(
                                slotNumber = index + 1,
                                playlist = playlist,
                                onEdit = {
                                    when (playlist.kind) {
                                        PlaylistKind.XTREAM -> onEditXtream(playlist.id)
                                        PlaylistKind.M3U -> onEditM3u(playlist.id)
                                    }
                                },
                                onDelete = { playlistToDelete = playlist },
                            )
                        }
                    }
                }

                // Add buttons while under max (3)
                if (canAddMore) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        OutlinedButton(
                            onClick = onAddXtream,
                            modifier = Modifier
                                .weight(1f)
                                .tvFocusBorder(RoundedCornerShape(12.dp), width = 2.dp),
                        ) {
                            Icon(Icons.Default.Dns, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.multi_setup_add_xtream))
                        }
                        OutlinedButton(
                            onClick = onAddM3u,
                            modifier = Modifier
                                .weight(1f)
                                .tvFocusBorder(RoundedCornerShape(12.dp), width = 2.dp),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.PlaylistPlay, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.multi_setup_add_m3u))
                        }
                    }
                } else {
                    Text(
                        text = stringResource(R.string.multi_setup_max_reached, PlaylistModeStore.MAX_MULTI_PLAYLISTS),
                        style = MaterialTheme.typography.bodySmall,
                        color = SmartersAccentSoft,
                    )
                }

                // Mode selection: Merge vs Manual Switcher
                if (playlists.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.multi_setup_mode_header),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        ViewModeOptionCard(
                            icon = Icons.Default.SwapHoriz,
                            title = stringResource(R.string.multi_setup_manual_title),
                            subtitle = stringResource(R.string.multi_setup_manual_subtitle),
                            selected = effectiveViewMode == MultiViewMode.Manual,
                            enabled = true,
                            onClick = { selectedViewMode = MultiViewMode.Manual },
                            modifier = Modifier.weight(1f),
                        )
                        ViewModeOptionCard(
                            icon = Icons.AutoMirrored.Filled.MergeType,
                            title = stringResource(R.string.multi_setup_merge_title),
                            subtitle = if (canMerge) {
                                stringResource(R.string.multi_setup_merge_subtitle)
                            } else {
                                stringResource(R.string.multi_setup_merge_need_two)
                            },
                            selected = effectiveViewMode == MultiViewMode.Merged,
                            enabled = canMerge,
                            onClick = {
                                if (canMerge) selectedViewMode = MultiViewMode.Merged
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }

                    if (effectiveViewMode == MultiViewMode.Merged) {
                        Text(
                            text = stringResource(R.string.merge_strategy_header),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            ViewModeOptionCard(
                                icon = Icons.Default.Spellcheck,
                                title = stringResource(R.string.merge_strategy_fuzzy_title),
                                subtitle = stringResource(R.string.merge_strategy_fuzzy_subtitle),
                                selected = selectedMergeStrategy == CategoryMergeStrategy.Fuzzy,
                                enabled = true,
                                onClick = { selectedMergeStrategy = CategoryMergeStrategy.Fuzzy },
                                modifier = Modifier.weight(1f),
                            )
                            ViewModeOptionCard(
                                icon = Icons.AutoMirrored.Filled.Rule,
                                title = stringResource(R.string.merge_strategy_exact_title),
                                subtitle = stringResource(R.string.merge_strategy_exact_subtitle),
                                selected = selectedMergeStrategy == CategoryMergeStrategy.Exact,
                                enabled = true,
                                onClick = { selectedMergeStrategy = CategoryMergeStrategy.Exact },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    Button(
                        onClick = {
                            modeStore.setMultiViewMode(effectiveViewMode)
                            modeStore.setCategoryMergeStrategy(selectedMergeStrategy)
                            onContinue(effectiveViewMode, playlists)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .tvFocusBorder(RoundedCornerShape(24.dp), width = 2.dp),
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(0.dp))
                        Text(
                            text = if (effectiveViewMode == MultiViewMode.Merged) {
                                stringResource(R.string.multi_setup_continue_merged, playlists.size)
                            } else {
                                stringResource(R.string.multi_setup_continue_manual)
                            },
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))
            }
        }
    }

    playlistToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { playlistToDelete = null },
            icon = { Icon(Icons.Default.Delete, contentDescription = null) },
            title = { Text("Delete playlist?") },
            text = { Text("\"${target.name}\" will be removed.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch { repository.remove(target.id) }
                        playlistToDelete = null
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                ) {
                    Text(stringResource(R.string.common_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { playlistToDelete = null }) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
        )
    }
}

@Composable
private fun MultiPlaylistRow(
    slotNumber: Int,
    playlist: Playlist,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.82f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(SmartersAccent.copy(alpha = 0.25f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = slotNumber.toString(),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = SmartersAccentSoft,
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = playlist.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = if (playlist.kind == PlaylistKind.M3U) "M3U" else "XTREAM",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                Text(
                    text = playlist.serverUrl.ifBlank { "Local file" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(
                onClick = onEdit,
                modifier = Modifier.tvFocusBorder(RoundedCornerShape(8.dp), width = 2.dp),
            ) {
                Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.common_edit))
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.tvFocusBorder(RoundedCornerShape(8.dp), width = 2.dp),
            ) {
                Icon(
                    Icons.Default.Delete,
                    contentDescription = stringResource(R.string.common_delete),
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun ViewModeOptionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(16.dp)
    val borderColor = if (selected) SmartersAccentSoft else Color.White.copy(alpha = 0.18f)
    val bgColor = if (selected) {
        SmartersAccent.copy(alpha = 0.28f)
    } else {
        MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)
    }
    Column(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.48f)
            .clip(shape)
            .background(bgColor)
            .border(width = if (selected) 2.dp else 1.dp, color = borderColor, shape = shape)
            .tvFocusBorder(shape, width = 3.dp)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
            if (selected) {
                Icon(
                    Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = SmartersAccentSoft,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.75f),
        )
    }
}
