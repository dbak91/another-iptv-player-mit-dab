package dev.android.anotheriptvplayer.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Smarters look is always dark, so the palette is fixed rather than dynamic.
private val SmartersColorScheme = darkColorScheme(
    primary = SmartersAccent,
    onPrimary = SmartersOnSurface,
    primaryContainer = SmartersSurfaceVariant,
    onPrimaryContainer = SmartersAccentSoft,
    secondary = SmartersAccentSoft,
    tertiary = SmartersAccentSoft,
    // Transparent so the app-wide background image shows behind every screen.
    background = Color.Transparent,
    onBackground = SmartersOnSurface,
    surface = SmartersSurface,
    onSurface = SmartersOnSurface,
    surfaceVariant = SmartersSurfaceVariant,
    onSurfaceVariant = SmartersMuted,
)

@Composable
fun AnotherIptvPlayerTheme(
    content: @Composable () -> Unit,
) {
    val colorScheme = SmartersColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content,
    )
}
