package dev.android.anotheriptvplayer.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import coil.imageLoader
import coil.request.ImageRequest
import dev.android.anotheriptvplayer.R
import dev.android.anotheriptvplayer.data.BackgroundMode
import dev.android.anotheriptvplayer.data.BackgroundSlot
import dev.android.anotheriptvplayer.data.BackgroundSource
import dev.android.anotheriptvplayer.data.BackgroundStore
import kotlinx.coroutines.delay

private const val CROSSFADE_DURATION_MS = 1000

private data class IndexedBackgroundSlide(
    val index: Int,
    val slot: BackgroundSlot,
)

/**
 * Full-screen backdrop shown behind every screen: either the user's single
 * static image (default, preset, or picked file) or a timed crossfading
 * rotation across 2–4 selected panels. A dark scrim keeps text readable.
 */
@Composable
fun AppBackground(store: BackgroundStore, modifier: Modifier = Modifier) {
    val mode by store.mode.collectAsStateWithLifecycle()
    val background by store.background.collectAsStateWithLifecycle()
    val focus by store.focus.collectAsStateWithLifecycle()
    val zoom by store.zoom.collectAsStateWithLifecycle()
    val rotationSlots by store.rotationSlots.collectAsStateWithLifecycle()
    val intervalSeconds by store.rotationIntervalSeconds.collectAsStateWithLifecycle()

    Box(modifier = modifier.fillMaxSize().background(Color.Black)) {
        if (mode == BackgroundMode.ROTATION) {
            RotatingBackgroundLayer(
                slots = rotationSlots.filterNotNull(),
                intervalSeconds = intervalSeconds,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            StaticBackgroundLayer(
                background = background,
                focusX = focus.first,
                focusY = focus.second,
                zoom = zoom,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Box(modifier = Modifier.fillMaxSize().background(Color(0xAA000000)))
    }
}

@Composable
private fun StaticBackgroundLayer(
    background: Any?,
    focusX: Float,
    focusY: Float,
    zoom: Float,
    modifier: Modifier = Modifier,
) {
    if (background == null) {
        Image(
            painter = painterResource(R.drawable.default_background),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier,
        )
    } else {
        CroppedImage(
            model = background,
            focusX = focusX,
            focusY = focusY,
            zoom = zoom,
            modifier = modifier,
        )
    }
}

@Composable
private fun RotatingBackgroundLayer(
    slots: List<BackgroundSlot>,
    intervalSeconds: Int,
    modifier: Modifier = Modifier,
) {
    if (slots.isEmpty()) {
        StaticBackgroundLayer(
            background = null,
            focusX = 0.5f,
            focusY = 0.5f,
            zoom = 1f,
            modifier = modifier,
        )
        return
    }

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var currentIndex by remember(slots) { mutableIntStateOf(0) }

    // Preload all active slides into Coil's cache so crossfades never flash blank.
    LaunchedEffect(slots, context) {
        val loader = context.imageLoader
        slots.forEach { slot ->
            loader.enqueue(
                ImageRequest.Builder(context)
                    .data(slot.toDisplayModel())
                    .build(),
            )
        }
    }

    LaunchedEffect(slots, intervalSeconds, lifecycleOwner) {
        if (slots.size < 2) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                delay(intervalSeconds * 1000L)
                currentIndex = (currentIndex + 1) % slots.size
            }
        }
    }

    val safeIndex = currentIndex.coerceIn(0, slots.lastIndex)
    Crossfade(
        targetState = IndexedBackgroundSlide(safeIndex, slots[safeIndex]),
        animationSpec = tween(durationMillis = CROSSFADE_DURATION_MS),
        label = "backgroundRotation",
        modifier = modifier,
    ) { slide ->
        BackgroundSlotImage(
            slot = slide.slot,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/** Renders a [BackgroundSlot] using its saved pan/zoom crop. */
@Composable
fun BackgroundSlotImage(
    slot: BackgroundSlot,
    modifier: Modifier = Modifier,
) {
    if (slot.source == BackgroundSource.Default &&
        slot.focusX == 0.5f &&
        slot.focusY == 0.5f &&
        slot.zoom == 1f
    ) {
        Image(
            painter = painterResource(R.drawable.default_background),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier,
        )
    } else {
        CroppedImage(
            model = slot.toDisplayModel(),
            focusX = slot.focusX,
            focusY = slot.focusY,
            zoom = slot.zoom,
            modifier = modifier,
        )
    }
}

/** Fills its bounds with [model], positioned at the focus point and magnified by [zoom] about it. */
@Composable
fun CroppedImage(
    model: Any,
    focusX: Float,
    focusY: Float,
    zoom: Float,
    modifier: Modifier = Modifier,
    onSuccess: ((AsyncImagePainter.State.Success) -> Unit)? = null,
) {
    AsyncImage(
        model = model,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        alignment = BiasAlignment(focusX * 2f - 1f, focusY * 2f - 1f),
        onSuccess = onSuccess,
        modifier = modifier.graphicsLayer {
            scaleX = zoom
            scaleY = zoom
            transformOrigin = TransformOrigin(focusX, focusY)
        },
    )
}
