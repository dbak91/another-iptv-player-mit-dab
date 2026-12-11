package dev.android.anotheriptvplayer.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MergeType
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.android.anotheriptvplayer.R
import dev.android.anotheriptvplayer.data.PlaylistModeStore
import dev.android.anotheriptvplayer.model.Playlist
import dev.android.anotheriptvplayer.model.PlaylistKind
import dev.android.anotheriptvplayer.ui.theme.SmartersAccent
import dev.android.anotheriptvplayer.ui.theme.SmartersAccentSoft

/**
 * Top-right playlist switcher shown when Multi-Playlist mode is active (or >1
 * playlists exist). Lets the user switch manually between Playlist 1–3, toggle
 * Merged mode (when 2+ playlists are configured), or open the Multi-Playlist
 * manager.
 */
@Composable
fun PlaylistSwitcherButton(
    playlists: List<Playlist>,
    activePlaylistId: String,
    isMerged: Boolean,
    onSelectPlaylist: (String) -> Unit,
    onSelectMerged: () -> Unit,
    onManagePlaylists: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (playlists.isEmpty()) return

    var expanded by remember { mutableStateOf(false) }
    val activeLabel = if (isMerged) {
        stringResource(R.string.switcher_merged_label, playlists.size)
    } else {
        playlists.firstOrNull { it.id == activePlaylistId }?.name
            ?: playlists.first().name
    }
    val shape = RoundedCornerShape(10.dp)

    Box(modifier = modifier.padding(end = 4.dp)) {
        Row(
            modifier = Modifier
                .clip(shape)
                .background(SmartersAccent.copy(alpha = 0.30f))
                .tvFocusBorder(shape, width = 2.dp)
                .clickable { expanded = true }
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = if (isMerged) Icons.AutoMirrored.Filled.MergeType else Icons.Default.SwapHoriz,
                contentDescription = null,
                tint = SmartersAccentSoft,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = activeLabel,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 140.dp),
            )
            Icon(
                imageVector = Icons.Default.ArrowDropDown,
                contentDescription = "Switch playlist",
                tint = Color.White.copy(alpha = 0.85f),
                modifier = Modifier.size(18.dp),
            )
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            playlists.forEachIndexed { index, playlist ->
                val selected = !isMerged && playlist.id == activePlaylistId
                DropdownMenuItem(
                    text = {
                        Text(
                            text = "${index + 1}. ${playlist.name}",
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = when {
                                selected -> Icons.Default.Check
                                playlist.kind == PlaylistKind.M3U -> Icons.AutoMirrored.Filled.PlaylistPlay
                                else -> Icons.Default.Dns
                            },
                            contentDescription = null,
                            tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    onClick = {
                        expanded = false
                        onSelectPlaylist(playlist.id)
                    },
                )
            }

            if (playlists.size >= 2) {
                HorizontalDivider()
                DropdownMenuItem(
                    text = {
                        Text(
                            text = stringResource(R.string.switcher_merged_label, playlists.size),
                            fontWeight = if (isMerged) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = if (isMerged) Icons.Default.Check else Icons.AutoMirrored.Filled.MergeType,
                            contentDescription = null,
                            tint = if (isMerged) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    onClick = {
                        expanded = false
                        onSelectMerged()
                    },
                )
            }

            HorizontalDivider()
            DropdownMenuItem(
                text = {
                    Text(
                        stringResource(
                            R.string.switcher_manage_playlists,
                            playlists.size,
                            PlaylistModeStore.MAX_MULTI_PLAYLISTS,
                        ),
                    )
                },
                leadingIcon = {
                    Icon(Icons.Default.Tune, contentDescription = null)
                },
                onClick = {
                    expanded = false
                    onManagePlaylists()
                },
            )
        }
    }
}

/**
 * Compact `#1` / `#2` / `#3` (or `#1 #2`) pill shown on categories and items
 * in Merged mode so the user always knows which playlist each entry came from.
 */
@Composable
fun PlaylistSourceTag(
    tag: String?,
    modifier: Modifier = Modifier,
) {
    if (tag.isNullOrBlank()) return
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(Color(0xCC0B1220))
            .padding(horizontal = 5.dp, vertical = 1.dp),
    ) {
        Text(
            text = tag,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = SmartersAccentSoft,
            maxLines = 1,
        )
    }
}
