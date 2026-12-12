package dev.android.anotheriptvplayer.ui.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import dev.android.anotheriptvplayer.R
import dev.android.anotheriptvplayer.data.DefaultXtreamConfig
import dev.android.anotheriptvplayer.model.Playlist
import dev.android.anotheriptvplayer.model.PlaylistKind
import dev.android.anotheriptvplayer.networking.XtreamApiClient
import dev.android.anotheriptvplayer.ui.LocalLogoStore
import dev.android.anotheriptvplayer.ui.LocalPlaylistContentStore
import dev.android.anotheriptvplayer.ui.LocalPlaylistRepository
import dev.android.anotheriptvplayer.ui.components.AppLogoImage
import dev.android.anotheriptvplayer.ui.components.SavingOverlay
import kotlinx.coroutines.launch

/**
 * Credentials-only sign in. The server and playlist name come from
 * [DefaultXtreamConfig] and are never shown, and failures use a fixed message
 * so no server details leak into the UI.
 */
@Composable
fun LoginScreen(onSignedIn: (playlistId: String) -> Unit) {
    val repository = LocalPlaylistRepository.current
    val contentStore = LocalPlaylistContentStore.current
    val logoModel by LocalLogoStore.current.displayModel.collectAsState()
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()

    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var progressMessage by remember { mutableStateOf<String?>(null) }
    var showError by remember { mutableStateOf(false) }
    val isSaving = progressMessage != null

    val isValid = username.isNotBlank() && password.isNotBlank()

    fun signIn() {
        if (!isValid || isSaving) return
        focusManager.clearFocus()
        progressMessage = "Signing in…"
        scope.launch {
            val playlist = Playlist.create(
                name = DefaultXtreamConfig.NAME,
                serverUrl = DefaultXtreamConfig.SERVER_URL,
                username = username.trim(),
                password = password.trim(),
                kind = PlaylistKind.XTREAM,
            )
            var added = false
            try {
                val response = XtreamApiClient(playlist).verify()
                if (response.userInfo?.auth != 1) {
                    showError = true
                    progressMessage = null
                    return@launch
                }
                repository.add(playlist)
                added = true
                contentStore.syncFromNetworkReplacingLocal(playlist) { msg ->
                    progressMessage = msg
                }
                progressMessage = null
                onSignedIn(playlist.id)
            } catch (e: Throwable) {
                // A half-synced account would be stranded now that there is
                // no playlist list to recover it from, so start clean.
                if (added) runCatching { repository.remove(playlist.id) }
                showError = true
                progressMessage = null
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                modifier = Modifier.widthIn(max = 420.dp),
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    AppLogoImage(
                        model = logoModel,
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(12.dp)),
                    )
                    Text(
                        text = "Sign in",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { Text("Username") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        keyboardActions = KeyboardActions(
                            onNext = { focusManager.moveFocus(FocusDirection.Down) },
                        ),
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Password") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        visualTransformation = if (passwordVisible) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(onDone = { signIn() }),
                        trailingIcon = {
                            IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                Icon(
                                    imageVector = if (passwordVisible) {
                                        Icons.Default.VisibilityOff
                                    } else {
                                        Icons.Default.Visibility
                                    },
                                    contentDescription = if (passwordVisible) {
                                        "Hide password"
                                    } else {
                                        "Show password"
                                    },
                                )
                            }
                        },
                    )
                    Button(
                        onClick = ::signIn,
                        enabled = isValid && !isSaving,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Sign in")
                    }
                }
            }
        }

        progressMessage?.let { SavingOverlay(it) }

        if (showError) {
            AlertDialog(
                onDismissRequest = { showError = false },
                title = { Text("Couldn't sign in") },
                text = { Text("Check your username, password and connection, then try again.") },
                confirmButton = {
                    TextButton(onClick = { showError = false }) { Text("OK") }
                },
            )
        }
    }
}
