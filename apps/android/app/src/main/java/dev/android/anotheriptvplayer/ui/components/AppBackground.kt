package dev.android.anotheriptvplayer.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import dev.android.anotheriptvplayer.R
import dev.android.anotheriptvplayer.data.BackgroundStore

/**
 * Full-screen backdrop shown behind every screen: the user's custom image
 * (a picked file or a preset) when one is set, otherwise the bundled default image. A dark scrim keeps
 * text readable on bright images.
 */
@Composable
fun AppBackground(store: BackgroundStore, modifier: Modifier = Modifier) {
    val background by store.background.collectAsStateWithLifecycle()
    val focus by store.focus.collectAsStateWithLifecycle()
    val zoom by store.zoom.collectAsStateWithLifecycle()
    Box(modifier = modifier.fillMaxSize()) {
        val custom = background
        if (custom == null) {
            Image(
                painter = painterResource(R.drawable.default_background),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            CroppedImage(
                model = custom,
                focusX = focus.first,
                focusY = focus.second,
                zoom = zoom,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Box(modifier = Modifier.fillMaxSize().background(Color(0xAA000000)))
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
