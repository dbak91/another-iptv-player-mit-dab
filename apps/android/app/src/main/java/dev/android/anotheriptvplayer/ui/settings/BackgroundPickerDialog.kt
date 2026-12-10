package dev.android.anotheriptvplayer.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import dev.android.anotheriptvplayer.R
import dev.android.anotheriptvplayer.ui.components.tvClickable
import dev.android.anotheriptvplayer.ui.components.tvFocusBorder

/** First step: choose where the background comes from (single static image or 2–4 image rotation). */
@Composable
fun BackgroundPickerDialog(
    isRotationActive: Boolean,
    onFromFiles: () -> Unit,
    onFromPresets: () -> Unit,
    onRotation: () -> Unit,
    onDefault: () -> Unit,
    onAdjustCrop: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val buttonModifier = Modifier
        .fillMaxWidth()
        .tvFocusBorder(RoundedCornerShape(20.dp), width = 2.dp)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Background image") },
        text = {
            Column {
                TextButton(onClick = onFromFiles, modifier = buttonModifier) {
                    Text("Choose from files")
                }
                TextButton(onClick = onFromPresets, modifier = buttonModifier) {
                    Text("Choose from presets")
                }
                TextButton(onClick = onRotation, modifier = buttonModifier) {
                    Text(
                        if (isRotationActive) {
                            "Rotating background (2–4 images) • Active"
                        } else {
                            "Rotating background (2–4 images)"
                        },
                    )
                }
                if (onAdjustCrop != null) {
                    TextButton(onClick = onAdjustCrop, modifier = buttonModifier) {
                        Text("Adjust current image")
                    }
                }
                TextButton(onClick = onDefault, modifier = buttonModifier) {
                    Text("Use static default image")
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.tvFocusBorder(RoundedCornerShape(20.dp), width = 2.dp),
            ) { Text("Cancel") }
        },
    )
}

/** Grid of the bundled presets; picking one moves on to arranging it. */
@Composable
fun BackgroundPresetDialog(
    presets: List<String>,
    onPreset: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose a preset") },
        text = {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(140.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.heightIn(max = 360.dp),
            ) {
                items(presets) { uri ->
                    AsyncImage(
                        model = uri,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .tvClickable(RoundedCornerShape(8.dp)) { onPreset(uri) },
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.tvFocusBorder(RoundedCornerShape(20.dp), width = 2.dp),
            ) { Text("Back") }
        },
    )
}
