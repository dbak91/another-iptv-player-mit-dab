package dev.android.anotheriptvplayer.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import dev.android.anotheriptvplayer.R

/**
 * Renders either the bundled default badge (`R.drawable.badge`) or a user-chosen
 * preset/uploaded emblem using [ContentScale.Fit] so club crests aren't cropped.
 */
@Composable
fun AppLogoImage(
    model: Any,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    if (model == R.drawable.badge) {
        Image(
            painter = painterResource(R.drawable.badge),
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            modifier = modifier,
        )
    } else {
        AsyncImage(
            model = model,
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            modifier = modifier,
        )
    }
}

/**
 * In-app startup splash overlay shown on cold start when the user has picked a
 * custom or built-in logo. Android's OS-level pre-launch splash resources are
 * compiled into the APK and cannot be swapped at runtime, so this hands off
 * from the system splash and fades out once displayed.
 */
@Composable
fun LaunchLogoSplash(
    logoModel: Any,
    visible: Boolean,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        enter = EnterTransition.None,
        exit = fadeOut(animationSpec = tween(durationMillis = 280)),
        modifier = modifier,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.White),
            contentAlignment = Alignment.Center,
        ) {
            AppLogoImage(
                model = logoModel,
                modifier = Modifier.size(180.dp),
            )
        }
    }
}
