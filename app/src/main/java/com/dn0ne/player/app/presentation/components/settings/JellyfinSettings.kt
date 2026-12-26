package com.dn0ne.player.app.presentation.components.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.ArrowBackIosNew
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import com.dn0ne.player.R
import com.dn0ne.player.app.data.remote.jellyfin.JellyfinError
import com.dn0ne.player.app.data.remote.jellyfin.JellyfinRepository
import com.dn0ne.player.app.data.remote.jellyfin.JellyfinSession
import com.dn0ne.player.app.data.remote.jellyfin.StreamQuality
import com.dn0ne.player.app.presentation.components.topbar.ColumnWithCollapsibleTopBar
import kotlinx.coroutines.launch

@Composable
fun JellyfinSettings(
    repository: JellyfinRepository,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var collapseFraction by remember {
        mutableFloatStateOf(0f)
    }

    ColumnWithCollapsibleTopBar(
        topBarContent = {
            IconButton(
                onClick = onBackClick,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ArrowBackIosNew,
                    contentDescription = context.resources.getString(R.string.back)
                )
            }

            Text(
                text = context.resources.getString(R.string.jellyfin),
                fontSize = lerp(
                    MaterialTheme.typography.titleLarge.fontSize,
                    MaterialTheme.typography.displaySmall.fontSize,
                    collapseFraction
                ),
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 16.dp)
            )
        },
        collapseFraction = {
            collapseFraction = it
        },
        contentPadding = PaddingValues(horizontal = 24.dp),
        contentHorizontalAlignment = Alignment.CenterHorizontally,
        contentVerticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = modifier
            .fillMaxSize()
            .safeDrawingPadding()
    ) {
        val session by repository.session.collectAsState()
        val currentSession = session
        if (currentSession == null) {
            JellyfinSignIn(repository = repository)
        } else {
            JellyfinAccount(repository = repository, session = currentSession)
        }
    }
}

@Composable
private fun JellyfinSignIn(
    repository: JellyfinRepository,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var address by rememberSaveable { mutableStateOf("") }
    var userName by rememberSaveable { mutableStateOf("") }
    // Not saveable: the password must not end up in the saved instance state.
    var password by remember { mutableStateOf("") }
    var isSigningIn by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<JellyfinError?>(null) }

    val canSignIn = !isSigningIn && address.isNotBlank() && userName.isNotBlank()
    val signIn = {
        if (canSignIn) {
            isSigningIn = true
            error = null
            coroutineScope.launch {
                error = repository.signIn(address, userName.trim(), password)
                isSigningIn = false
            }
        }
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        OutlinedTextField(
            value = address,
            onValueChange = {
                address = it
                error = null
            },
            enabled = !isSigningIn,
            singleLine = true,
            label = {
                Text(text = context.resources.getString(R.string.jellyfin_server_address))
            },
            placeholder = {
                Text(text = "192.168.1.10:8096")
            },
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Uri,
                imeAction = ImeAction.Next
            ),
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = userName,
            onValueChange = {
                userName = it
                error = null
            },
            enabled = !isSigningIn,
            singleLine = true,
            label = {
                Text(text = context.resources.getString(R.string.jellyfin_username))
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = password,
            onValueChange = {
                password = it
                error = null
            },
            enabled = !isSigningIn,
            singleLine = true,
            label = {
                Text(text = context.resources.getString(R.string.jellyfin_password))
            },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Done
            ),
            keyboardActions = KeyboardActions(onDone = { signIn() }),
            modifier = Modifier.fillMaxWidth()
        )

        error?.let {
            Text(
                text = context.resources.getString(it.message),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error
            )
        }

        Button(
            onClick = { signIn() },
            enabled = canSignIn,
            modifier = Modifier.align(Alignment.End)
        ) {
            if (isSigningIn) {
                CircularProgressIndicator(
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(20.dp)
                )
            } else {
                Text(text = context.resources.getString(R.string.jellyfin_sign_in))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun JellyfinAccount(
    repository: JellyfinRepository,
    session: JellyfinSession,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val syncState by repository.syncState.collectAsState()
    val tracks by repository.tracks.collectAsState()
    val quality by repository.quality.collectAsState()

    Column(
        verticalArrangement = Arrangement.spacedBy(20.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column {
            Text(
                text = context.resources.getString(
                    R.string.jellyfin_signed_in_as,
                    session.userName
                ),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = session.serverUrl,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            syncState.error?.let {
                Text(
                    text = context.resources.getString(it.message),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }

        Column {
            Text(
                text = context.resources.getString(R.string.jellyfin_quality),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = context.resources.getString(R.string.jellyfin_quality_explain),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StreamQuality.entries.forEach { option ->
                    FilterChip(
                        selected = option == quality,
                        onClick = { repository.updateQuality(option) },
                        label = {
                            Text(
                                text = option.bitrate?.let {
                                    context.resources.getString(
                                        R.string.jellyfin_quality_kbps,
                                        it / 1000
                                    )
                                } ?: context.resources.getString(R.string.jellyfin_quality_original)
                            )
                        }
                    )
                }
            }
        }

        SettingsGroup(
            items = listOf(
                SettingsItem(
                    title = context.resources.getString(R.string.jellyfin_sync),
                    supportingText = if (syncState.isSyncing) {
                        context.resources.getString(R.string.jellyfin_syncing)
                    } else {
                        context.resources.getString(R.string.jellyfin_track_count, tracks.size)
                    },
                    icon = Icons.Rounded.Sync,
                    onClick = { repository.sync() }
                ),
                SettingsItem(
                    title = context.resources.getString(R.string.jellyfin_sign_out),
                    supportingText = context.resources.getString(R.string.jellyfin_sign_out_explain),
                    icon = Icons.AutoMirrored.Rounded.Logout,
                    onClick = { repository.signOut() }
                )
            )
        )
    }
}

private val JellyfinError.message: Int
    get() = when (this) {
        JellyfinError.InvalidAddress -> R.string.jellyfin_error_address
        JellyfinError.Unreachable -> R.string.jellyfin_error_unreachable
        JellyfinError.InsecureConnection -> R.string.jellyfin_error_insecure
        JellyfinError.NotJellyfin -> R.string.jellyfin_error_not_jellyfin
        JellyfinError.WrongCredentials -> R.string.jellyfin_error_credentials
        JellyfinError.SessionExpired -> R.string.jellyfin_error_session
        JellyfinError.Server -> R.string.jellyfin_error_server
    }
