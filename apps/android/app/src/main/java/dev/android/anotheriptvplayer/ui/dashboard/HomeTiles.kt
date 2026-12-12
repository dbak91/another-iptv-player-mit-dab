package dev.android.anotheriptvplayer.ui.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.android.anotheriptvplayer.R
import dev.android.anotheriptvplayer.ui.components.AppLogoImage
import dev.android.anotheriptvplayer.ui.theme.SmartersAccentSoft

/**
 * Landscape home screen: a large Live TV tile on the left, Movies and Series
 * stacked beside it, and a column with the badge plus four shortcuts on the
 * right. Tiles are translucent so the app background shows through, and they
 * highlight on D-pad focus for Fire TV.
 */
@Composable
fun HomeTiles(
    onLive: () -> Unit,
    onMovies: () -> Unit,
    onSeries: () -> Unit,
    onDownloads: () -> Unit,
    onHistory: () -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
    logoModel: Any = R.drawable.badge,
) {
    val liveFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { liveFocus.requestFocus() } }
    Row(
        modifier = modifier
            .fillMaxSize()
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        HomeTile(
            label = "Live TV",
            icon = Icons.Default.LiveTv,
            onClick = onLive,
            iconSize = 64.dp,
            modifier = Modifier
                .weight(1.3f)
                .fillMaxHeight()
                .focusRequester(liveFocus),
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            HomeTile(
                label = "Movies",
                icon = Icons.Default.Movie,
                onClick = onMovies,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            )
            HomeTile(
                label = "Series",
                icon = Icons.Default.Tv,
                onClick = onSeries,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val logoShape = if (logoModel == R.drawable.badge) CircleShape else RoundedCornerShape(12.dp)
            AppLogoImage(
                model = logoModel,
                modifier = Modifier
                    .size(56.dp)
                    .clip(logoShape),
            )
            val small = Modifier
                .weight(1f)
                .fillMaxHeight()
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                HomeTile("Downloads", Icons.Default.Download, onDownloads, small, iconSize = 28.dp)
                HomeTile("History", Icons.Default.History, onHistory, small, iconSize = 28.dp)
            }
            HomeTile(
                label = "Settings",
                icon = Icons.Default.Settings,
                onClick = onSettings,
                iconSize = 28.dp,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun HomeTile(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconSize: Dp = 40.dp,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(Color.White.copy(alpha = if (focused) 0.22f else 0.10f))
            .border(
                width = if (focused) 3.dp else 1.dp,
                color = if (focused) SmartersAccentSoft else Color.White.copy(alpha = 0.18f),
                shape = shape,
            )
            // Must sit before `clickable` so it observes the focus that
            // `clickable` makes possible (D-pad / remote on Fire TV).
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(iconSize),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
        )
    }
}
