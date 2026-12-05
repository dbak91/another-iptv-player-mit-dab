package dev.android.anotheriptvplayer.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.focusable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.android.anotheriptvplayer.data.BackgroundStore
import dev.android.anotheriptvplayer.ui.components.CroppedImage
import androidx.compose.runtime.LaunchedEffect

private const val KEY_STEP = 0.05f

/**
 * Lets the user choose which part of [model] stays visible. The preview has
 * the same aspect ratio as the screen, so it shows exactly which part of the
 * image the background keeps (the app dims it further with a scrim). Drag (or use the D-pad) to reposition.
 */
@Composable
fun BackgroundCropDialog(
    model: Any,
    initialX: Float,
    initialY: Float,
    initialZoom: Float,
    onSave: (x: Float, y: Float, zoom: Float) -> Unit,
    onDismiss: () -> Unit,
) {
    val config = LocalConfiguration.current
    val screenAspect = config.screenWidthDp.toFloat() / config.screenHeightDp.toFloat()
    var focusX by remember { mutableFloatStateOf(initialX) }
    var focusY by remember { mutableFloatStateOf(initialY) }
    var zoom by remember { mutableFloatStateOf(initialZoom) }
    var imageAspect by remember { mutableFloatStateOf(0f) }
    var boxW by remember { mutableFloatStateOf(0f) }
    var boxH by remember { mutableFloatStateOf(0f) }
    val requester = remember { FocusRequester() }
    LaunchedEffect(Unit) { requester.requestFocus() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "Drag and zoom to fit the image",
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
            )
            BoxWithConstraints(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                val fitsWidth = maxWidth / maxHeight < screenAspect
                val frame = if (fitsWidth) {
                    Modifier.fillMaxWidth().aspectRatio(screenAspect)
                } else {
                    Modifier.size(maxHeight * screenAspect, maxHeight)
                }
                Box(
                    modifier = frame
                        .clip(MaterialTheme.shapes.medium)
                        .border(1.dp, Color.White.copy(alpha = 0.6f), MaterialTheme.shapes.medium)
                        .focusRequester(requester)
                        .focusable()
                        .onKeyEvent { event ->
                            if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                            when (event.key) {
                                Key.DirectionLeft -> focusX = (focusX - KEY_STEP).coerceIn(0f, 1f)
                                Key.DirectionRight -> focusX = (focusX + KEY_STEP).coerceIn(0f, 1f)
                                Key.DirectionUp -> focusY = (focusY - KEY_STEP).coerceIn(0f, 1f)
                                Key.DirectionDown -> focusY = (focusY + KEY_STEP).coerceIn(0f, 1f)
                                else -> return@onKeyEvent false
                            }
                            true
                        }
                        .pointerInput(imageAspect, zoom) {
                            detectDragGestures { change, drag ->
                                change.consume()
                                if (imageAspect <= 0f || boxW <= 0f || boxH <= 0f) return@detectDragGestures
                                // Crop scales the image to cover the frame; only the overflow can pan.
                                val drawnW = if (boxW / boxH > imageAspect) boxW else boxH * imageAspect
                                val drawnH = if (boxW / boxH > imageAspect) boxW / imageAspect else boxH
                                val overflowX = drawnW * zoom - boxW
                                val overflowY = drawnH * zoom - boxH
                                if (overflowX > 1f) {
                                    focusX = (focusX - drag.x / overflowX).coerceIn(0f, 1f)
                                }
                                if (overflowY > 1f) {
                                    focusY = (focusY - drag.y / overflowY).coerceIn(0f, 1f)
                                }
                            }
                        },
                ) {
                    CroppedImage(
                        model = model,
                        focusX = focusX,
                        focusY = focusY,
                        zoom = zoom,
                        onSuccess = { state ->
                            val size = state.painter.intrinsicSize
                            if (size.height > 0f) imageAspect = size.width / size.height
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .onSizeChanged { boxW = it.width.toFloat(); boxH = it.height.toFloat() },
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(0.6f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Zoom", color = Color.White)
                Slider(
                    value = zoom,
                    onValueChange = { zoom = it },
                    valueRange = 1f..BackgroundStore.MAX_ZOOM,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { focusX = 0.5f; focusY = 0.5f; zoom = 1f }) { Text("Reset") }
                TextButton(onClick = onDismiss) { Text("Cancel") }
                TextButton(onClick = { onSave(focusX, focusY, zoom) }) { Text("Save") }
            }
        }
    }
}
