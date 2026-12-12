package dev.android.anotheriptvplayer.ui.settings

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.android.anotheriptvplayer.AnotherIptvPlayerApp
import dev.android.anotheriptvplayer.R
import dev.android.anotheriptvplayer.data.BackgroundMode
import dev.android.anotheriptvplayer.data.CategoryMergeStrategy
import dev.android.anotheriptvplayer.data.DefaultXtreamConfig
import dev.android.anotheriptvplayer.data.MultiViewMode
import dev.android.anotheriptvplayer.data.PlaylistContentStore
import dev.android.anotheriptvplayer.data.PlaylistModeStore
import dev.android.anotheriptvplayer.data.PlaylistSetupMode
import dev.android.anotheriptvplayer.model.Playlist
import dev.android.anotheriptvplayer.model.PlaylistKind
import dev.android.anotheriptvplayer.networking.XtreamApiClient
import dev.android.anotheriptvplayer.networking.XtreamAuthResponse
import dev.android.anotheriptvplayer.ui.LocalPlaylistContentStore
import dev.android.anotheriptvplayer.ui.LocalPlaylistModeStore
import dev.android.anotheriptvplayer.ui.LocalPlaylistRepository
import dev.android.anotheriptvplayer.ui.components.AppLogoImage
import dev.android.anotheriptvplayer.ui.components.tvFocusBorder
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * Settings tab body — Kotlin port of iOS `PlaylistSettingsView`, scoped to
 * what the Android app already has wired:
 *  - Playlist info (read-only, password reveal toggle)
 *  - Subscription details (live `verify()` call)
 *  - Catalog row counts
 *  - Server timezone / message
 *  - Adult-content filter toggle (saves + re-syncs)
 *  - About / GitHub link
 *
 * Designed to render inside the dashboard's HorizontalPager — therefore
 * has no top bar / Scaffold of its own; padding is owned by the caller.
 *
 * Downloads, watch-history clear, language picker, and player settings are
 * omitted because the underlying features haven't landed on Android yet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistSettingsBody(
    playlistId: String,
    appVersion: String,
    onOpenDownloads: () -> Unit = {},
    onOpenHistory: () -> Unit = {},
    onSwitchPlaylist: () -> Unit = {},
    onEditPlaylist: () -> Unit = {},
    onSignOut: () -> Unit = {},
    onManagePlaylists: () -> Unit = {},
    onSwitchToMerged: () -> Unit = {},
    onSwitchToManual: (String) -> Unit = {},
    onUpgradeToMulti: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val playlistRepository = LocalPlaylistRepository.current
    val contentStore = LocalPlaylistContentStore.current
    val playlistModeStore = LocalPlaylistModeStore.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val isMerged = playlistId == PlaylistModeStore.MERGED_PLAYLIST_ID
    val allPlaylists by playlistRepository.observeAll().collectAsStateWithLifecycle(initialValue = emptyList())
    val setupMode by playlistModeStore.setupMode.collectAsState()
    val mergeStrategy by playlistModeStore.categoryMergeStrategy.collectAsState()

    var playlist by remember(playlistId) { mutableStateOf<Playlist?>(null) }
    LaunchedEffect(playlistId, allPlaylists) {
        playlist = if (isMerged) null else (allPlaylists.firstOrNull { it.id == playlistId } ?: playlistRepository.find(playlistId))
    }

    var authResponse by remember(playlistId) { mutableStateOf<XtreamAuthResponse?>(null) }
    var isLoadingAuth by remember(playlistId) { mutableStateOf(!isMerged) }
    var authError by remember(playlistId) { mutableStateOf<String?>(null) }

    var stats by remember(playlistId) { mutableStateOf<PlaylistContentStore.CatalogStats?>(null) }

    var isSyncing by remember { mutableStateOf(false) }
    var syncMessage by remember { mutableStateOf<String?>(null) }
    var syncError by remember { mutableStateOf<String?>(null) }

    var passwordRevealed by remember { mutableStateOf(false) }
    var showSignOutConfirm by remember { mutableStateOf(false) }
    var showBackgroundPicker by remember { mutableStateOf(false) }
    var showBackgroundCrop by remember { mutableStateOf(false) }
    var showPresetPicker by remember { mutableStateOf(false) }
    var showRotationPicker by remember { mutableStateOf(false) }
    var showLogoPicker by remember { mutableStateOf(false) }
    var showLogoPresetPicker by remember { mutableStateOf(false) }
    var logoUploadError by remember { mutableStateOf(false) }
    var pendingFileSlotIndex by remember { mutableStateOf<Int?>(null) }
    var presetSlotIndex by remember { mutableStateOf<Int?>(null) }
    var cropSlotIndex by remember { mutableStateOf<Int?>(null) }

    val app = context.applicationContext as AnotherIptvPlayerApp
    val backgroundStore = app.backgroundStore
    val logoStore = app.logoStore
    val pickBackground = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri ->
        val slotIndex = pendingFileSlotIndex
        pendingFileSlotIndex = null
        if (uri != null) scope.launch {
            if (slotIndex != null) {
                if (backgroundStore.setRotationSlotFromUri(slotIndex, uri)) {
                    cropSlotIndex = slotIndex
                    showRotationPicker = false
                    showBackgroundCrop = true
                }
            } else if (backgroundStore.setFromUri(uri)) {
                cropSlotIndex = null
                showBackgroundCrop = true
            }
        }
    }
    val pickLogo = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri != null) scope.launch {
            val saved = logoStore.setFromUri(uri)
            logoUploadError = !saved
        }
    }

    suspend fun reloadStats() {
        stats = if (isMerged) {
            contentStore.fetchStats(allPlaylists.map { it.id })
        } else {
            contentStore.fetchStats(playlistId)
        }
    }

    suspend fun reloadAuth() {
        if (isMerged) {
            isLoadingAuth = false
            return
        }
        val pl = playlist ?: return
        isLoadingAuth = true
        authError = null
        runCatching { XtreamApiClient(pl).verify() }
            .onSuccess { authResponse = it }
            .onFailure { authError = it.message }
        isLoadingAuth = false
    }

    // Initial load: stats + auth.
    LaunchedEffect(playlistId, playlist?.id, allPlaylists.size) {
        if (isMerged) {
            if (allPlaylists.isNotEmpty()) reloadStats()
            isLoadingAuth = false
        } else {
            if (playlist == null) return@LaunchedEffect
            reloadStats()
            reloadAuth()
        }
    }

    if (!isMerged && playlist == null) {
        Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) { CircularProgressIndicator() }
        return
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
            val backgroundMode by backgroundStore.mode.collectAsStateWithLifecycle()
            val currentBackground by backgroundStore.background.collectAsStateWithLifecycle()
            val currentFocus by backgroundStore.focus.collectAsStateWithLifecycle()
            val currentZoom by backgroundStore.zoom.collectAsStateWithLifecycle()
            val rotationSlots by backgroundStore.rotationSlots.collectAsStateWithLifecycle()
            val rotationIntervalSeconds by backgroundStore.rotationIntervalSeconds.collectAsStateWithLifecycle()
            val activeRotationCount = rotationSlots.count { it != null }
            val currentLogoSource by logoStore.source.collectAsStateWithLifecycle()
            val autoCutOutWhite by logoStore.autoCutOutWhite.collectAsStateWithLifecycle()

            // Appearance: background image(s) and app / club emblem.
            SettingsCard(title = "Appearance") {
                ListItem(
                    headlineContent = { Text("Background image") },
                    supportingContent = {
                        Text(
                            if (backgroundMode == BackgroundMode.ROTATION) {
                                "Rotating between $activeRotationCount images."
                            } else {
                                "Choose a static image or a 2–4 image rotation."
                            },
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    trailingContent = {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null)
                    },
                    colors = clickableListItemColors(),
                    modifier = Modifier.clickableEnabled(true) { showBackgroundPicker = true },
                )
                Divider()
                ListItem(
                    headlineContent = { Text(stringResource(R.string.settings_logo_title)) },
                    supportingContent = {
                        Text(
                            stringResource(
                                R.string.settings_logo_subtitle,
                                logoSourceLabel(currentLogoSource),
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    trailingContent = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            AppLogoImage(
                                model = currentLogoSource.toDisplayModel(),
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(RoundedCornerShape(6.dp)),
                            )
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null)
                        }
                    },
                    colors = clickableListItemColors(),
                    modifier = Modifier.clickableEnabled(true) {
                        logoUploadError = false
                        showLogoPicker = true
                    },
                )
            }

            if (showBackgroundCrop) {
                val targetSlotIndex = cropSlotIndex
                if (targetSlotIndex != null) {
                    val slot = rotationSlots.getOrNull(targetSlotIndex)
                    if (slot != null) {
                        BackgroundCropDialog(
                            model = slot.toDisplayModel(),
                            initialX = slot.focusX,
                            initialY = slot.focusY,
                            initialZoom = slot.zoom,
                            onSave = { x, y, zoom ->
                                backgroundStore.setRotationSlotCrop(targetSlotIndex, x, y, zoom)
                                cropSlotIndex = null
                                showBackgroundCrop = false
                                showRotationPicker = true
                            },
                            onDismiss = {
                                cropSlotIndex = null
                                showBackgroundCrop = false
                                showRotationPicker = true
                            },
                        )
                    } else {
                        cropSlotIndex = null
                        showBackgroundCrop = false
                        showRotationPicker = true
                    }
                } else {
                    currentBackground?.let { model ->
                        BackgroundCropDialog(
                            model = model,
                            initialX = currentFocus.first,
                            initialY = currentFocus.second,
                            initialZoom = currentZoom,
                            onSave = { x, y, zoom ->
                                backgroundStore.setCrop(x, y, zoom)
                                showBackgroundCrop = false
                            },
                            onDismiss = { showBackgroundCrop = false },
                        )
                    }
                }
            }

            if (showBackgroundPicker) {
                BackgroundPickerDialog(
                    isRotationActive = backgroundMode == BackgroundMode.ROTATION,
                    onDefault = {
                        scope.launch { backgroundStore.clear() }
                        showBackgroundPicker = false
                    },
                    onFromPresets = {
                        presetSlotIndex = null
                        showBackgroundPicker = false
                        showPresetPicker = true
                    },
                    onRotation = {
                        showBackgroundPicker = false
                        showRotationPicker = true
                    },
                    onAdjustCrop = if (backgroundMode == BackgroundMode.STATIC && currentBackground != null) {
                        {
                            cropSlotIndex = null
                            showBackgroundPicker = false
                            showBackgroundCrop = true
                        }
                    } else {
                        null
                    },
                    onFromFiles = {
                        pendingFileSlotIndex = null
                        showBackgroundPicker = false
                        pickBackground.launch("image/*")
                    },
                    onDismiss = { showBackgroundPicker = false },
                )
            }

            if (showRotationPicker) {
                BackgroundRotationDialog(
                    slots = rotationSlots,
                    intervalSeconds = rotationIntervalSeconds,
                    isRotationActive = backgroundMode == BackgroundMode.ROTATION,
                    onIntervalChange = { backgroundStore.setRotationIntervalSeconds(it) },
                    onPickFileForSlot = { index ->
                        pendingFileSlotIndex = index
                        pickBackground.launch("image/*")
                    },
                    onPickPresetForSlot = { index ->
                        presetSlotIndex = index
                        showRotationPicker = false
                        showPresetPicker = true
                    },
                    onUseDefaultForSlot = { index ->
                        scope.launch { backgroundStore.setRotationSlotDefault(index) }
                    },
                    onCropSlot = { index ->
                        cropSlotIndex = index
                        showRotationPicker = false
                        showBackgroundCrop = true
                    },
                    onClearSlot = { index ->
                        scope.launch { backgroundStore.clearRotationSlot(index) }
                    },
                    onResetDefaults = {
                        scope.launch { backgroundStore.resetRotationToDefaults() }
                    },
                    onConfirmRotation = {
                        backgroundStore.setMode(BackgroundMode.ROTATION)
                        showRotationPicker = false
                    },
                    onDismiss = {
                        showRotationPicker = false
                        if (backgroundMode != BackgroundMode.ROTATION) {
                            showBackgroundPicker = true
                        }
                    },
                )
            }

            if (showPresetPicker) {
                val targetSlot = presetSlotIndex
                BackgroundPresetDialog(
                    presets = backgroundStore.presets,
                    onPreset = { uri ->
                        scope.launch {
                            if (targetSlot != null) {
                                backgroundStore.setRotationSlotPreset(targetSlot, uri)
                                presetSlotIndex = null
                                cropSlotIndex = targetSlot
                            } else {
                                backgroundStore.setPreset(uri)
                                cropSlotIndex = null
                            }
                            showBackgroundCrop = true
                        }
                        showPresetPicker = false
                    },
                    onDismiss = {
                        showPresetPicker = false
                        if (targetSlot != null) {
                            presetSlotIndex = null
                            showRotationPicker = true
                        } else {
                            showBackgroundPicker = true
                        }
                    },
                )
            }

            if (showLogoPicker) {
                LogoPickerDialog(
                    currentSource = currentLogoSource,
                    presetCount = logoStore.presets.size,
                    autoCutOutWhite = autoCutOutWhite,
                    uploadError = logoUploadError,
                    onToggleAutoCutOutWhite = { enabled ->
                        scope.launch { logoStore.setAutoCutOutWhite(enabled) }
                    },
                    onFromPresets = {
                        logoUploadError = false
                        showLogoPicker = false
                        showLogoPresetPicker = true
                    },
                    onFromFiles = {
                        logoUploadError = false
                        pickLogo.launch("image/*")
                    },
                    onDefault = {
                        logoUploadError = false
                        scope.launch { logoStore.clear() }
                        showLogoPicker = false
                    },
                    onDismiss = {
                        logoUploadError = false
                        showLogoPicker = false
                    },
                )
            }

            if (showLogoPresetPicker) {
                LogoPresetDialog(
                    presets = logoStore.presets,
                    currentSource = currentLogoSource,
                    onSelectDefault = {
                        scope.launch { logoStore.clear() }
                        showLogoPresetPicker = false
                    },
                    onSelectPreset = { uri ->
                        scope.launch { logoStore.setPreset(uri) }
                        showLogoPresetPicker = false
                    },
                    onDismiss = {
                        showLogoPresetPicker = false
                        showLogoPicker = true
                    },
                )
            }

            // Playlists & Multi-Playlist Mode.
            SettingsCard(title = stringResource(R.string.settings_card_playlists)) {
                if (setupMode == PlaylistSetupMode.Multi || allPlaylists.size > 1) {
                    ListItem(
                        headlineContent = {
                            Text(
                                stringResource(
                                    R.string.settings_playlists_manage,
                                    allPlaylists.size,
                                    PlaylistModeStore.MAX_MULTI_PLAYLISTS,
                                ),
                            )
                        },
                        supportingContent = {
                            Text(
                                allPlaylists.joinToString(" • ") { it.name }.ifBlank { "No playlists" },
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        trailingContent = {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null)
                        },
                        colors = clickableListItemColors(),
                        modifier = Modifier.clickableEnabled(true) { onManagePlaylists() },
                    )
                    if (allPlaylists.size >= 2) {
                        Divider()
                        ListItem(
                            headlineContent = {
                                Text(
                                    stringResource(
                                        if (isMerged) R.string.settings_playlists_mode_merged
                                        else R.string.settings_playlists_mode_manual,
                                    ),
                                )
                            },
                            colors = clickableListItemColors(),
                            modifier = Modifier.clickableEnabled(true) {
                                if (isMerged) {
                                    playlistModeStore.setMultiViewMode(MultiViewMode.Manual)
                                    allPlaylists.firstOrNull()?.let { onSwitchToManual(it.id) }
                                } else {
                                    playlistModeStore.setMultiViewMode(MultiViewMode.Merged)
                                    onSwitchToMerged()
                                }
                            },
                        )
                        if (isMerged) {
                            Divider()
                            ListItem(
                                headlineContent = {
                                    Text(
                                        stringResource(
                                            if (mergeStrategy == CategoryMergeStrategy.Fuzzy) {
                                                R.string.settings_merge_strategy_fuzzy
                                            } else {
                                                R.string.settings_merge_strategy_exact
                                            },
                                        ),
                                    )
                                },
                                colors = clickableListItemColors(),
                                modifier = Modifier.clickableEnabled(true) {
                                    val next = if (mergeStrategy == CategoryMergeStrategy.Fuzzy) {
                                        CategoryMergeStrategy.Exact
                                    } else {
                                        CategoryMergeStrategy.Fuzzy
                                    }
                                    playlistModeStore.setCategoryMergeStrategy(next)
                                },
                            )
                        }
                    }
                } else {
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.settings_playlists_upgrade_multi)) },
                        supportingContent = {
                            Text(
                                stringResource(R.string.playlist_mode_multi_subtitle),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                        trailingContent = {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null)
                        },
                        colors = clickableListItemColors(),
                        modifier = Modifier.clickableEnabled(true) { onUpgradeToMulti() },
                    )
                }
            }

            // Sync section.
            SettingsCard {
                ListItem(
                    headlineContent = {
                        Text(
                            stringResource(
                                if (isMerged) R.string.settings_re_download_all
                                else R.string.settings_re_download,
                            ),
                        )
                    },
                    supportingContent = {
                        if (isSyncing && syncMessage != null) {
                            Text(
                                text = syncMessage!!,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else if (syncError != null) {
                            Text(
                                text = syncError!!,
                                color = MaterialTheme.colorScheme.error,
                            )
                        } else {
                            Text("Kategoriler, filmler ve dizileri sunucudan yeniden indir.")
                        }
                    },
                    trailingContent = {
                        if (isSyncing) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.Refresh, contentDescription = null)
                        }
                    },
                    colors = clickableListItemColors(),
                    modifier = Modifier.clickableEnabled(!isSyncing) {
                        scope.launch {
                            isSyncing = true
                            syncError = null
                            try {
                                if (isMerged) {
                                    for (item in allPlaylists) {
                                        if (item.kind == PlaylistKind.XTREAM) {
                                            contentStore.syncFromNetworkReplacingLocal(item) { msg ->
                                                syncMessage = "${item.name}: $msg"
                                            }
                                        }
                                    }
                                    reloadStats()
                                    contentStore.loadMergedPlaylistsSuspending(
                                        allPlaylists,
                                        forceReload = true,
                                        mergeStrategy = mergeStrategy,
                                    )
                                } else {
                                    val pl = playlist!!
                                    contentStore.syncFromNetworkReplacingLocal(pl) { msg ->
                                        syncMessage = msg
                                    }
                                    reloadStats()
                                    contentStore.reloadFromDatabaseIfActive(pl.id)
                                }
                            } catch (e: Throwable) {
                                syncError = e.message
                            } finally {
                                isSyncing = false
                                syncMessage = null
                            }
                        }
                    },
                )
            }

            // Playlist info section.
            if (isMerged) {
                SettingsCard(title = stringResource(R.string.settings_card_playlist_info)) {
                    allPlaylists.forEachIndexed { index, item ->
                        if (index > 0) Divider()
                        InfoRow(
                            label = "${index + 1}. ${item.name}",
                            value = if (item.kind == PlaylistKind.M3U) "M3U" else "XTREAM",
                        )
                    }
                }
            } else {
                val pl = playlist!!
                SettingsCard(title = stringResource(R.string.settings_card_playlist_info)) {
                    if (!DefaultXtreamConfig.SERVER_LOCKED) {
                        InfoRow(label = stringResource(R.string.settings_name), value = pl.name)
                        Divider()
                        InfoRow(label = stringResource(R.string.settings_server), value = pl.serverUrl)
                        Divider()
                    }
                    InfoRow(label = stringResource(R.string.settings_user), value = pl.username)
                    Divider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.settings_password),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = if (passwordRevealed) pl.password else "•".repeat(pl.password.length.coerceAtMost(20)),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(end = 8.dp),
                        )
                        IconButton(
                            onClick = { passwordRevealed = !passwordRevealed },
                            modifier = Modifier.tvFocusBorder(CircleShape, width = 2.dp),
                        ) {
                            Icon(
                                imageVector = if (passwordRevealed) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (passwordRevealed) stringResource(R.string.common_hide) else stringResource(R.string.common_show),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }

                // Subscription section.
                SettingsCard(title = stringResource(R.string.settings_card_subscription)) {
                    when {
                        isLoadingAuth -> CenteredHint(stringResource(R.string.settings_loading_info))
                        authError != null -> CenteredHint(
                            text = authError ?: stringResource(R.string.settings_unknown_error),
                            color = MaterialTheme.colorScheme.error,
                        )
                        authResponse?.userInfo != null -> {
                            val user = authResponse!!.userInfo!!
                            InfoRow(label = stringResource(R.string.settings_subscription_status), value = remainingDaysText(LocalContext.current, user.expDate))
                            Divider()
                            InfoRow(
                                label = stringResource(R.string.settings_active_connection),
                                value = user.activeCons ?: "—",
                            )
                            Divider()
                            InfoRow(
                                label = stringResource(R.string.settings_max_connection),
                                value = user.maxConnections.takeUnless { it.isNullOrEmpty() } ?: stringResource(R.string.settings_unlimited),
                            )
                        }
                        else -> CenteredHint(stringResource(R.string.settings_subscription_unknown))
                    }
                }
            }

            // Stats section.
            SettingsCard(title = stringResource(R.string.settings_card_stats)) {
                val s = stats
                if (s == null) {
                    CenteredHint(stringResource(R.string.common_loading))
                } else {
                    InfoRow(label = stringResource(R.string.settings_live_count), value = s.liveCount.toString())
                    Divider()
                    InfoRow(label = stringResource(R.string.settings_vod_count), value = s.vodCount.toString())
                    Divider()
                    InfoRow(label = stringResource(R.string.settings_series_count), value = s.seriesCount.toString())
                }
            }

            // Server info (timezone + message), only when present.
            if (!isMerged) {
                val server = authResponse?.serverInfo
                val rawMessage = authResponse?.userInfo?.message?.trim().orEmpty()
                if (server?.timezone?.isNotBlank() == true || rawMessage.isNotEmpty()) {
                    SettingsCard(title = stringResource(R.string.settings_card_server)) {
                        server?.timezone?.takeIf { it.isNotBlank() }?.let {
                            InfoRow(label = "Zaman dilimi", value = it)
                        }
                        if (rawMessage.isNotEmpty()) {
                            if (server?.timezone?.isNotBlank() == true) Divider()
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = "Mesaj",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                Text(
                                    text = rawMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            // Content management.
            if (!isMerged) {
                val pl = playlist!!
                SettingsCard(title = stringResource(R.string.settings_card_content)) {
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.settings_adult_filter)) },
                        supportingContent = {
                            Text(
                                stringResource(R.string.settings_adult_filter_subtitle),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                        trailingContent = {
                            Switch(
                                enabled = !isSyncing,
                                checked = pl.filterAdultContent,
                                onCheckedChange = { newValue ->
                                    scope.launch {
                                        // Persist the flag first, then re-sync so
                                        // categories/streams reflect the new filter.
                                        val updated = pl.copy(filterAdultContent = newValue)
                                        playlistRepository.update(updated)
                                        playlist = updated
                                        isSyncing = true
                                        syncError = null
                                        try {
                                            contentStore.syncFromNetworkReplacingLocal(updated) { msg ->
                                                syncMessage = msg
                                            }
                                            reloadStats()
                                            contentStore.reloadFromDatabaseIfActive(updated.id)
                                        } catch (e: Throwable) {
                                            syncError = e.message
                                        } finally {
                                            isSyncing = false
                                            syncMessage = null
                                        }
                                    }
                                },
                            )
                        },
                        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
                    )
                }
            }

            // Player preferences — PiP, background playback, 2× long-press.
            // iOS registers these as defaults at app init; we mirror them
            // here with one source-of-truth `PlayerPreferences`.
            SettingsCard(title = stringResource(R.string.settings_card_player)) {
                val playerPrefs = dev.android.anotheriptvplayer.ui.LocalPlayerPreferences.current
                val pip by playerPrefs.pipEnabled.collectAsState()
                val bg by playerPrefs.continuePlayingInBackground.collectAsState()
                val longPress by playerPrefs.speedUpOnLongPress.collectAsState()

                SwitchRow(
                    title = stringResource(R.string.settings_player_pip),
                    subtitle = stringResource(R.string.settings_player_pip_subtitle),
                    checked = pip,
                    onChange = { playerPrefs.setPipEnabled(it) },
                )
                Divider()
                SwitchRow(
                    title = stringResource(R.string.settings_player_bg),
                    subtitle = stringResource(R.string.settings_player_bg_subtitle),
                    checked = bg,
                    onChange = { playerPrefs.setContinuePlayingInBackground(it) },
                )
                Divider()
                SwitchRow(
                    title = stringResource(R.string.settings_player_long_press),
                    subtitle = stringResource(R.string.settings_player_long_press_subtitle),
                    checked = longPress,
                    onChange = { playerPrefs.setSpeedUpOnLongPress(it) },
                )
            }

            // Library — Downloads + Watch History entry points. iOS surfaces
            // these on the dashboard side bar; the Android dashboard funnels
            // them through Settings so the top app bar stays uncluttered.
            SettingsCard(title = stringResource(R.string.settings_card_library)) {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.settings_library_downloads)) },
                    supportingContent = {
                        Text(
                            stringResource(R.string.settings_library_downloads_subtitle),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    trailingContent = {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null)
                    },
                    colors = clickableListItemColors(),
                    modifier = Modifier.clickableEnabled(true) { onOpenDownloads() },
                )
                Divider()
                ListItem(
                    headlineContent = { Text(stringResource(R.string.settings_library_history)) },
                    supportingContent = {
                        Text(
                            stringResource(R.string.settings_library_history_subtitle),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    trailingContent = {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null)
                    },
                    colors = clickableListItemColors(),
                    modifier = Modifier.clickableEnabled(true) { onOpenHistory() },
                )
            }

            // Device mode (phone vs TV), asked once at first launch.
            SettingsCard(title = stringResource(R.string.settings_device_mode_label)) {
                val modeStore = dev.android.anotheriptvplayer.ui.LocalDeviceModeStore.current
                val isTv = dev.android.anotheriptvplayer.ui.LocalDeviceMode.current ==
                    dev.android.anotheriptvplayer.data.DeviceMode.Tv
                ListItem(
                    headlineContent = {
                        Text(
                            stringResource(
                                if (isTv) R.string.settings_device_mode_tv
                                else R.string.settings_device_mode_phone,
                            ),
                        )
                    },
                    colors = clickableListItemColors(),
                    modifier = Modifier.clickableEnabled(true) {
                        modeStore.set(
                            if (isTv) dev.android.anotheriptvplayer.data.DeviceMode.Mobile
                            else dev.android.anotheriptvplayer.data.DeviceMode.Tv,
                        )
                    },
                )
            }

            // Playlist management: switch, edit, or remove.
            SettingsCard(title = stringResource(R.string.screen_playlists)) {
                if (!isMerged) {
                    ListItem(
                        headlineContent = { Text("Switch playlist") },
                        supportingContent = {
                            Text(
                                "Choose or add another Xtream or M3U playlist.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                        trailingContent = {
                            Icon(Icons.AutoMirrored.Filled.PlaylistPlay, contentDescription = null)
                        },
                        colors = clickableListItemColors(),
                        modifier = Modifier.clickableEnabled(true) { onSwitchPlaylist() },
                    )
                    Divider()
                    ListItem(
                        headlineContent = { Text("Edit playlist") },
                        supportingContent = {
                            Text(
                                "Update playlist name, server URL, or credentials.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                        trailingContent = {
                            Icon(Icons.Default.Edit, contentDescription = null)
                        },
                        colors = clickableListItemColors(),
                        modifier = Modifier.clickableEnabled(true) { onEditPlaylist() },
                    )
                    Divider()
                }
                ListItem(
                    headlineContent = {
                        Text(
                            if (isMerged) "Remove all playlists" else "Remove playlist",
                            color = MaterialTheme.colorScheme.error,
                        )
                    },
                    trailingContent = {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                        )
                    },
                    colors = clickableListItemColors(),
                    modifier = Modifier.clickableEnabled(true) { showSignOutConfirm = true },
                )
            }

            // About.
            SettingsCard(title = stringResource(R.string.settings_card_about)) {
                InfoRow(label = stringResource(R.string.settings_version), value = appVersion)
                Divider()
                ListItem(
                    headlineContent = { Text(stringResource(R.string.settings_github_label)) },
                    supportingContent = {
                        Text(
                            stringResource(R.string.settings_github_subtitle),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    trailingContent = {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null)
                    },
                    colors = clickableListItemColors(),
                    modifier = Modifier.clickableEnabled(true) {
                        runCatching {
                            context.startActivity(
                                Intent(
                                    Intent.ACTION_VIEW,
                                    Uri.parse("https://github.com/bsogulcan/another-iptv-player"),
                                ),
                            )
                        }
                    },
                )
            }

        Spacer(Modifier.height(24.dp))
    }

    if (showSignOutConfirm) {
        AlertDialog(
            onDismissRequest = { showSignOutConfirm = false },
            title = { Text(if (isMerged) "Remove all playlists?" else "Remove playlist?") },
            text = {
                Text(
                    if (isMerged) "All ${allPlaylists.size} playlists will be removed from this device."
                    else "\"${playlist?.name ?: ""}\" will be removed from this device.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showSignOutConfirm = false
                        onSignOut()
                    },
                    modifier = Modifier.tvFocusBorder(RoundedCornerShape(20.dp), width = 2.dp),
                ) { Text("Remove", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(
                    onClick = { showSignOutConfirm = false },
                    modifier = Modifier.tvFocusBorder(RoundedCornerShape(20.dp), width = 2.dp),
                ) { Text("Cancel") }
            },
        )
    }
}

/** Calculates remaining-days text from a UNIX-seconds string. iOS parity. */
private fun remainingDaysText(context: android.content.Context, expDateRaw: String?): String {
    val ts = expDateRaw?.toLongOrNull()
        ?: return context.getString(R.string.settings_unlimited_or_unknown)
    if (ts == 0L) return context.getString(R.string.settings_unlimited)
    val expiry = Instant.ofEpochSecond(ts).atZone(ZoneId.systemDefault()).toLocalDate()
    val today = LocalDate.now()
    val days = ChronoUnit.DAYS.between(today, expiry).toInt()
    return when {
        days < 0 -> context.getString(R.string.settings_expired)
        days == 0 -> context.getString(R.string.settings_expires_today)
        else -> context.getString(R.string.settings_days_left, days)
    }
}

// ---- Small layout helpers ----

@Composable
private fun SettingsCard(
    title: String? = null,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (title != null) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp),
            )
        }
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
            ),
        ) {
            Column { content() }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 12.dp),
        )
    }
}

@Composable
private fun Divider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 16.dp),
        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.18f),
    )
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = {
            Text(
                text = subtitle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        trailingContent = {
            Switch(checked = checked, onCheckedChange = onChange)
        },
        modifier = Modifier
            .fillMaxWidth()
            .tvFocusBorder(RoundedCornerShape(12.dp), width = 2.dp)
            .clickable { onChange(!checked) },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
    )
}

@Composable
private fun CenteredHint(text: String, color: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = color,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
    )
}

@Composable
private fun clickableListItemColors() = ListItemDefaults.colors(
    containerColor = MaterialTheme.colorScheme.surface,
)

private fun Modifier.clickableEnabled(enabled: Boolean, onClick: () -> Unit): Modifier =
    if (enabled) {
        this
            .tvFocusBorder(RoundedCornerShape(12.dp), width = 2.dp)
            .clickable(onClick = onClick)
    } else {
        this
    }
