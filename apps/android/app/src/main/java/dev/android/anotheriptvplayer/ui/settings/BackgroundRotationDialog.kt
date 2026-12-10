package dev.android.anotheriptvplayer.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.android.anotheriptvplayer.data.BackgroundSlot
import dev.android.anotheriptvplayer.data.BackgroundSource
import dev.android.anotheriptvplayer.data.BackgroundStore
import dev.android.anotheriptvplayer.ui.components.BackgroundSlotImage
import dev.android.anotheriptvplayer.ui.components.tvFocusBorder
import dev.android.anotheriptvplayer.ui.theme.SmartersAccent
import dev.android.anotheriptvplayer.ui.theme.SmartersAccentSoft
import dev.android.anotheriptvplayer.ui.theme.SmartersSurface

/**
 * Four-panel picker for configuring a 2–4 image rotating background.
 *
 * Shows the 4 panels in a 2×2 grid alongside the rotation interval selector.
 * Tapping any panel opens an action dialog to assign an image from files,
 * presets, or the bundled default, adjust its crop, or clear it (down to a
 * minimum of 2 active panels).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BackgroundRotationDialog(
    slots: List<BackgroundSlot?>,
    intervalSeconds: Int,
    isRotationActive: Boolean,
    onIntervalChange: (Int) -> Unit,
    onPickFileForSlot: (Int) -> Unit,
    onPickPresetForSlot: (Int) -> Unit,
    onUseDefaultForSlot: (Int) -> Unit,
    onCropSlot: (Int) -> Unit,
    onClearSlot: (Int) -> Unit,
    onResetDefaults: () -> Unit,
    onConfirmRotation: () -> Unit,
    onDismiss: () -> Unit,
) {
    var actionSlotIndex by remember { mutableStateOf<Int?>(null) }
    val activeCount = slots.count { it != null }
    val buttonShape = RoundedCornerShape(8.dp)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = SmartersSurface,
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 680.dp),
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Rotating background",
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                    )
                    Text(
                        text = "Select 2 to 4 images to rotate between ($activeCount/4 selected). Tap a panel to change or crop it.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                // 2×2 grid of the 4 panels. Two explicit Rows keep D-pad focus predictable
                // and avoid nested-scrolling measurement issues inside a scrollable dialog.
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (row in 0..1) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            for (col in 0..1) {
                                val index = row * 2 + col
                                RotationPanelTile(
                                    index = index,
                                    slot = slots.getOrNull(index),
                                    onClick = { actionSlotIndex = index },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Switch every",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        BackgroundStore.ROTATION_INTERVAL_OPTIONS_SEC.forEach { seconds ->
                            val selected = intervalSeconds == seconds
                            IntervalOptionChip(
                                label = formatInterval(seconds),
                                selected = selected,
                                onClick = { onIntervalChange(seconds) },
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TextButton(
                        onClick = onResetDefaults,
                        modifier = Modifier.tvFocusBorder(buttonShape),
                    ) {
                        Text("Reset defaults")
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.tvFocusBorder(buttonShape),
                    ) {
                        Text(if (isRotationActive) "Close" else "Back")
                    }
                    Button(
                        onClick = onConfirmRotation,
                        enabled = activeCount >= BackgroundStore.MIN_ROTATION_SLOTS,
                        modifier = Modifier.tvFocusBorder(buttonShape),
                    ) {
                        Text(if (isRotationActive) "Done" else "Use rotation")
                    }
                }
            }
        }
    }

    actionSlotIndex?.let { index ->
        val slot = slots.getOrNull(index)
        RotationPanelActionDialog(
            index = index,
            slot = slot,
            canRemove = slot != null && activeCount > BackgroundStore.MIN_ROTATION_SLOTS,
            onFromFiles = {
                actionSlotIndex = null
                onPickFileForSlot(index)
            },
            onFromPresets = {
                actionSlotIndex = null
                onPickPresetForSlot(index)
            },
            onDefault = {
                actionSlotIndex = null
                onUseDefaultForSlot(index)
            },
            onAdjustCrop = {
                actionSlotIndex = null
                onCropSlot(index)
            },
            onRemove = {
                actionSlotIndex = null
                onClearSlot(index)
            },
            onDismiss = { actionSlotIndex = null },
        )
    }
}

@Composable
private fun RotationPanelTile(
    index: Int,
    slot: BackgroundSlot?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = modifier
            .aspectRatio(16f / 9f)
            .tvFocusBorder(shape)
            .clip(shape)
            .background(Color.White.copy(alpha = 0.06f))
            .border(
                width = 1.dp,
                color = if (slot != null) {
                    Color.White.copy(alpha = 0.28f)
                } else {
                    Color.White.copy(alpha = 0.16f)
                },
                shape = shape,
            )
            .clickable(onClick = onClick),
    ) {
        if (slot != null) {
            BackgroundSlotImage(
                slot = slot,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.45f),
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.55f),
                            ),
                        ),
                    ),
            )
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
                    .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 7.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = "${index + 1}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
                Text(
                    text = slotLabel(slot.source),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.85f),
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .size(26.dp)
                    .background(Color.Black.copy(alpha = 0.6f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = "Edit panel ${index + 1}",
                    tint = Color.White,
                    modifier = Modifier.size(14.dp),
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(8.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "Add image to panel ${index + 1}",
                    tint = Color.White.copy(alpha = 0.7f),
                    modifier = Modifier.size(24.dp),
                )
                Text(
                    text = "Panel ${index + 1}",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.85f),
                )
                Text(
                    text = "Tap to add",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun IntervalOptionChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier = Modifier
            .tvFocusBorder(shape)
            .clip(shape)
            .background(
                if (selected) SmartersAccent.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.08f),
            )
            .border(
                width = 1.dp,
                color = if (selected) SmartersAccentSoft else Color.White.copy(alpha = 0.2f),
                shape = shape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}

@Composable
private fun RotationPanelActionDialog(
    index: Int,
    slot: BackgroundSlot?,
    canRemove: Boolean,
    onFromFiles: () -> Unit,
    onFromPresets: () -> Unit,
    onDefault: () -> Unit,
    onAdjustCrop: () -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    val rowShape = RoundedCornerShape(8.dp)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Panel ${index + 1}") },
        text = {
            Column {
                TextButton(
                    onClick = onFromFiles,
                    modifier = Modifier.fillMaxWidth().tvFocusBorder(rowShape),
                ) {
                    Text("Choose from files")
                }
                TextButton(
                    onClick = onFromPresets,
                    modifier = Modifier.fillMaxWidth().tvFocusBorder(rowShape),
                ) {
                    Text("Choose from presets")
                }
                TextButton(
                    onClick = onDefault,
                    modifier = Modifier.fillMaxWidth().tvFocusBorder(rowShape),
                ) {
                    Text("Use default image")
                }
                if (slot != null) {
                    TextButton(
                        onClick = onAdjustCrop,
                        modifier = Modifier.fillMaxWidth().tvFocusBorder(rowShape),
                    ) {
                        Text("Adjust crop")
                    }
                    TextButton(
                        onClick = onRemove,
                        enabled = canRemove,
                        modifier = Modifier.fillMaxWidth().tvFocusBorder(rowShape),
                    ) {
                        Text(
                            if (canRemove) {
                                "Remove from rotation"
                            } else {
                                "Remove (min 2 images required)"
                            },
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.tvFocusBorder(rowShape),
            ) {
                Text("Cancel")
            }
        },
    )
}

private fun slotLabel(source: BackgroundSource): String = when (source) {
    BackgroundSource.Default -> "Default"
    is BackgroundSource.Preset -> "Preset"
    is BackgroundSource.LocalFile -> "Custom"
}

private fun formatInterval(seconds: Int): String = when {
    seconds >= 60 && seconds % 60 == 0 -> "${seconds / 60}m"
    else -> "${seconds}s"
}
