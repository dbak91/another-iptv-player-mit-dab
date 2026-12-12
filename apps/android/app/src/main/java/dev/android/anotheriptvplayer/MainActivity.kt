package dev.android.anotheriptvplayer

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import dev.android.anotheriptvplayer.player.LocalPlayerActivityState
import dev.android.anotheriptvplayer.player.PlayerActivityState
import dev.android.anotheriptvplayer.ui.AppNavigation
import dev.android.anotheriptvplayer.data.DeviceMode
import dev.android.anotheriptvplayer.ui.components.AppBackground
import dev.android.anotheriptvplayer.ui.components.LaunchLogoSplash
import dev.android.anotheriptvplayer.ui.LocalDeviceMode
import dev.android.anotheriptvplayer.ui.LocalDeviceModeStore
import dev.android.anotheriptvplayer.ui.onboarding.DeviceModeScreen
import dev.android.anotheriptvplayer.ui.LocalFavoriteRepository
import dev.android.anotheriptvplayer.ui.LocalHiddenCategoryStore
import dev.android.anotheriptvplayer.ui.LocalLastPlaylistStore
import dev.android.anotheriptvplayer.ui.LocalLogoStore
import dev.android.anotheriptvplayer.ui.LocalPlayerPreferences
import dev.android.anotheriptvplayer.ui.LocalPlaylistContentStore
import dev.android.anotheriptvplayer.ui.LocalPlaylistModeStore
import dev.android.anotheriptvplayer.ui.LocalPlaylistRepository
import dev.android.anotheriptvplayer.ui.LocalSeriesRepository
import dev.android.anotheriptvplayer.ui.LocalVodRepository
import dev.android.anotheriptvplayer.ui.theme.AnotherIptvPlayerTheme
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {

    /** Shared between Activity lifecycle hooks and PlayerScreen. */
    private val playerState = PlayerActivityState()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as AnotherIptvPlayerApp
        val showCustomSplashOnLaunch = savedInstanceState == null && app.logoStore.hasCustomLogo
        if (showCustomSplashOnLaunch && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // Dismiss the OS pre-launch icon immediately so our chosen logo
            // splash takes over cleanly on restart.
            splashScreen.setOnExitAnimationListener { splashView -> splashView.remove() }
        }
        setContent {
            AnotherIptvPlayerTheme {
                // Push brightness-override changes onto the window. Setting
                // `screenBrightness = -1f` restores the system value (iOS
                // `UIScreen.main.brightness` doesn't need this gymnastics).
                LaunchedEffect(Unit) {
                    snapshotFlow { playerState.brightnessOverride.value }
                        .collect { override ->
                            val lp = window.attributes
                            lp.screenBrightness = override ?: -1f
                            window.attributes = lp
                        }
                }
                val deviceMode by app.deviceModeStore.mode.collectAsState()
                val logoModel by app.logoStore.displayModel.collectAsState()
                var showLaunchSplash by rememberSaveable { mutableStateOf(showCustomSplashOnLaunch) }
                LaunchedEffect(showLaunchSplash) {
                    if (showLaunchSplash) {
                        delay(900L)
                        showLaunchSplash = false
                    }
                }
                CompositionLocalProvider(
                    LocalDeviceMode provides (deviceMode ?: DeviceMode.Mobile),
                    LocalDeviceModeStore provides app.deviceModeStore,
                    LocalPlaylistModeStore provides app.playlistModeStore,
                    LocalPlaylistRepository provides app.playlistRepository,
                    LocalPlaylistContentStore provides app.playlistContentStore,
                    LocalVodRepository provides app.vodRepository,
                    LocalSeriesRepository provides app.seriesRepository,
                    LocalFavoriteRepository provides app.favoriteRepository,
                    LocalHiddenCategoryStore provides app.hiddenCategoryStore,
                    LocalLastPlaylistStore provides app.lastPlaylistStore,
                    LocalPlayerActivityState provides playerState,
                    LocalPlayerPreferences provides app.playerPreferences,
                    LocalLogoStore provides app.logoStore,
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        AppBackground(store = app.backgroundStore)
                        // Transparent so screens that don't paint their own
                        // background (e.g. the home dashboard) show the image.
                        Surface(
                            modifier = Modifier.fillMaxSize(),
                            color = Color.Transparent,
                        ) {
                            if (deviceMode == null) {
                                DeviceModeScreen(
                                    suggested = app.deviceModeStore.suggested(),
                                    onSelect = app.deviceModeStore::set,
                                )
                            } else {
                                AppNavigation()
                            }
                        }
                        LaunchLogoSplash(
                            logoModel = logoModel,
                            visible = showLaunchSplash,
                        )
                    }
                }
            }
        }
    }

    /**
     * `onUserLeaveHint` is the Android equivalent of the iOS
     * `willResignActive` notification — fires when the user hits home /
     * recents but NOT when an incoming activity covers us (call, dialog).
     * That's exactly the moment we want to auto-enter PiP for active playback.
     */
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        // Bump the trigger; PlayerScreen observes via snapshotFlow and calls
        // `enterPip(aspect)` once it's confirmed playback is established.
        playerState.pipTrigger.value++
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration,
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        playerState.isInPip.value = isInPictureInPictureMode
    }
}
