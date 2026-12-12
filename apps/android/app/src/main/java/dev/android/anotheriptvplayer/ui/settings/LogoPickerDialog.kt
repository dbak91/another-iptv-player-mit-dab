package dev.android.anotheriptvplayer.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.android.anotheriptvplayer.R
import dev.android.anotheriptvplayer.data.LogoPreset
import dev.android.anotheriptvplayer.data.LogoSource
import dev.android.anotheriptvplayer.ui.components.AppLogoImage
import dev.android.anotheriptvplayer.ui.components.tvClickable
import dev.android.anotheriptvplayer.ui.components.tvFocusBorder

/** Picker dialog for Settings > Appearance > Logo setting. */
@Composable
fun LogoPickerDialog(
    currentSource: LogoSource,
    presetCount: Int,
    autoCutOutWhite: Boolean,
    uploadError: Boolean,
    onToggleAutoCutOutWhite: (Boolean) -> Unit,
    onFromPresets: () -> Unit,
    onFromFiles: () -> Unit,
    onDefault: () -> Unit,
    onDismiss: () -> Unit,
) {
    val buttonModifier = Modifier
        .fillMaxWidth()
        .tvFocusBorder(RoundedCornerShape(20.dp), width = 2.dp)
    val currentLabel = logoSourceLabel(currentSource)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_logo_title)) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    // Dark subtle preview backing makes transparent cut-outs obvious.
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.Black.copy(alpha = 0.28f))
                            .padding(4.dp),
                    ) {
                        AppLogoImage(
                            model = currentSource.toDisplayModel(),
                            modifier = Modifier.size(48.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_logo_current, currentLabel),
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = stringResource(R.string.settings_logo_splash_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.settings_logo_upload_tip),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .tvFocusBorder(RoundedCornerShape(12.dp), width = 2.dp)
                        .clickable { onToggleAutoCutOutWhite(!autoCutOutWhite) }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_logo_cutout_toggle),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            text = stringResource(R.string.settings_logo_cutout_toggle_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Switch(
                        checked = autoCutOutWhite,
                        onCheckedChange = onToggleAutoCutOutWhite,
                    )
                }
                if (uploadError) {
                    Text(
                        text = stringResource(R.string.settings_logo_upload_error),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Column {
                    TextButton(onClick = onFromPresets, modifier = buttonModifier) {
                        Text(
                            if (presetCount > 0) {
                                stringResource(R.string.settings_logo_choose_builtin_count, presetCount)
                            } else {
                                stringResource(R.string.settings_logo_choose_builtin)
                            },
                        )
                    }
                    TextButton(onClick = onFromFiles, modifier = buttonModifier) {
                        Text(stringResource(R.string.settings_logo_upload))
                    }
                    TextButton(onClick = onDefault, modifier = buttonModifier) {
                        Text(stringResource(R.string.settings_logo_use_default))
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.tvFocusBorder(RoundedCornerShape(20.dp), width = 2.dp),
            ) { Text(stringResource(R.string.common_ok)) }
        },
    )
}

/** Grid of the bundled default logo + any club emblems placed in `assets/logos/`. */
@Composable
fun LogoPresetDialog(
    presets: List<LogoPreset>,
    currentSource: LogoSource,
    onSelectDefault: () -> Unit,
    onSelectPreset: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_logo_preset_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(104.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.heightIn(max = 340.dp),
                ) {
                    item(key = "default_badge") {
                        LogoPresetTile(
                            model = R.drawable.badge,
                            label = stringResource(R.string.settings_logo_default_name),
                            selected = currentSource is LogoSource.Default,
                            onClick = onSelectDefault,
                        )
                    }
                    items(presets, key = { it.uri }) { preset ->
                        LogoPresetTile(
                            model = preset.uri,
                            label = preset.label,
                            selected = (currentSource as? LogoSource.Preset)?.uri == preset.uri,
                            onClick = { onSelectPreset(preset.uri) },
                        )
                    }
                }
                if (presets.isEmpty()) {
                    Text(
                        text = stringResource(R.string.settings_logo_no_presets),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.tvFocusBorder(RoundedCornerShape(20.dp), width = 2.dp),
            ) { Text(stringResource(R.string.common_back)) }
        },
    )
}

@Composable
private fun LogoPresetTile(
    model: Any,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(10.dp)
    val borderColor = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .border(width = if (selected) 2.dp else 1.dp, color = borderColor, shape = shape)
            .tvClickable(shape, onClick)
            .padding(8.dp),
    ) {
        AppLogoImage(
            model = model,
            modifier = Modifier
                .fillMaxWidth(0.75f)
                .aspectRatio(1f),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun logoSourceLabel(source: LogoSource): String = when (source) {
    LogoSource.Default -> stringResource(R.string.settings_logo_default_name)
    is LogoSource.Preset -> source.label
    is LogoSource.LocalFile -> stringResource(R.string.settings_logo_custom_name)
}
