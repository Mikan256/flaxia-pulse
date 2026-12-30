package io.github.mikan256.flaxiapulse.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.mikan256.flaxiapulse.FlaxiaPulseApp
import io.github.mikan256.flaxiapulse.R
import io.github.mikan256.flaxiapulse.data.api.ApiException
import io.github.mikan256.flaxiapulse.data.api.toUserMessage
import io.github.mikan256.flaxiapulse.data.auth.AuthState
import io.github.mikan256.flaxiapulse.data.vault.VaultException
import io.github.mikan256.flaxiapulse.data.vault.VaultState
import io.github.mikan256.flaxiapulse.ui.components.FlaxiaDialogShape
import io.github.mikan256.flaxiapulse.ui.components.FlaxiaInputShape
import io.github.mikan256.flaxiapulse.ui.components.FlaxiaPillShape
import io.github.mikan256.flaxiapulse.ui.components.InlineError
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private enum class VaultUnlockMode { PASSWORD, RECOVERY }

@Composable
fun VaultSettingsSection(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val container = (context.applicationContext as FlaxiaPulseApp).container
    val vaultManager = container.vaultManager
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    val authState by container.authRepository.authState.collectAsStateWithLifecycle()
    val vaultState by vaultManager.state.collectAsStateWithLifecycle()
    val loggedIn = authState is AuthState.LoggedIn
    val username = (authState as? AuthState.LoggedIn)?.user?.username

    val networkError = stringResource(R.string.vault_error_network)
    val genericError = stringResource(R.string.vault_error_generic)
    val unlockedMessage = stringResource(R.string.vault_unlocked_message)
    val lockedMessage = stringResource(R.string.vault_locked_message)

    var refreshKey by remember { mutableIntStateOf(0) }
    var isRefreshing by remember { mutableStateOf(false) }
    var statusError by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var unlockMode by remember { mutableStateOf<VaultUnlockMode?>(null) }
    var isUnlocking by remember { mutableStateOf(false) }
    var dialogError by remember { mutableStateOf<String?>(null) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshKey++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(loggedIn, username, refreshKey) {
        if (!loggedIn) {
            statusError = null
            isRefreshing = false
            message = null
            unlockMode = null
            dialogError = null
            return@LaunchedEffect
        }
        isRefreshing = true
        statusError = null
        try {
            vaultManager.refreshStatus()
        } catch (e: VaultException) {
            statusError = e.message
        } catch (e: ApiException) {
            statusError = e.toUserMessage()
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            statusError = networkError
        } catch (e: Exception) {
            statusError = genericError
        } finally {
            isRefreshing = false
        }
    }

    val startUnlock: (VaultUnlockMode) -> Unit = { mode ->
        dialogError = null
        message = null
        unlockMode = mode
    }
    val dismissUnlock: () -> Unit = {
        if (!isUnlocking) {
            unlockMode = null
            dialogError = null
        }
    }
    val submitUnlock: (String) -> Unit = { secret ->
        val mode = unlockMode
        if (mode != null && !isUnlocking) {
            isUnlocking = true
            dialogError = null
            scope.launch {
                try {
                    if (mode == VaultUnlockMode.PASSWORD) {
                        vaultManager.unlockWithPassword(secret)
                    } else {
                        vaultManager.unlockWithRecoveryPhrase(secret)
                    }
                    unlockMode = null
                    dialogError = null
                    message = unlockedMessage
                } catch (e: VaultException) {
                    dialogError = e.message
                } catch (e: ApiException) {
                    dialogError = e.toUserMessage()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: IOException) {
                    dialogError = networkError
                } catch (e: Exception) {
                    dialogError = genericError
                } finally {
                    isUnlocking = false
                }
            }
        }
    }

    SettingsSection(
        title = stringResource(R.string.vault_section_title),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
        ) {
            if (!loggedIn) {
                Text(
                    text = stringResource(R.string.vault_login_required),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                when (val state = vaultState) {
                    VaultState.Unknown -> {
                        if (isRefreshing || statusError == null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    text = stringResource(R.string.vault_loading),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        } else {
                            val currentError = statusError
                            if (currentError != null) {
                                InlineError(currentError)
                                Spacer(Modifier.height(10.dp))
                            }
                            OutlinedButton(
                                onClick = { refreshKey++ },
                                shape = FlaxiaPillShape,
                            ) {
                                Text(stringResource(R.string.action_retry))
                            }
                        }
                    }

                    VaultState.Disabled -> {
                        VaultPanel(
                            title = stringResource(R.string.vault_disabled_title),
                            description = stringResource(R.string.vault_disabled_desc),
                        )
                    }

                    VaultState.Locked -> {
                        VaultPanel(
                            title = stringResource(R.string.vault_locked_title),
                            description = stringResource(R.string.vault_locked_desc),
                        )
                        Spacer(Modifier.height(16.dp))
                        Button(
                            onClick = { startUnlock(VaultUnlockMode.PASSWORD) },
                            shape = FlaxiaPillShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 46.dp),
                        ) {
                            Text(stringResource(R.string.vault_unlock_password))
                        }
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = { startUnlock(VaultUnlockMode.RECOVERY) },
                            shape = FlaxiaPillShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 46.dp),
                        ) {
                            Text(stringResource(R.string.vault_unlock_recovery))
                        }
                    }

                    is VaultState.Unlocked -> {
                        VaultPanel(
                            title = stringResource(R.string.vault_unlocked_title),
                            description = stringResource(R.string.vault_unlocked_desc),
                        )
                        Spacer(Modifier.height(16.dp))
                        OutlinedButton(
                            onClick = {
                                vaultManager.lock()
                                message = lockedMessage
                                dialogError = null
                                unlockMode = null
                            },
                            shape = FlaxiaPillShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 46.dp),
                        ) {
                            Text(stringResource(R.string.vault_lock))
                        }
                    }
                }

                if (vaultState !is VaultState.Unknown) {
                    val currentStatusError = statusError
                    if (currentStatusError != null) {
                        Spacer(Modifier.height(10.dp))
                        InlineError(currentStatusError)
                        Spacer(Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = { refreshKey++ },
                            shape = FlaxiaPillShape,
                        ) {
                            Text(stringResource(R.string.action_retry))
                        }
                    }
                }

                val currentMessage = message
                if (currentMessage != null) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = currentMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }

    val currentMode = unlockMode
    if (currentMode != null && loggedIn) {
        VaultUnlockDialog(
            mode = currentMode,
            isUnlocking = isUnlocking,
            error = dialogError,
            onDismiss = dismissUnlock,
            onSubmit = submitUnlock,
        )
    }
}

@Composable
private fun VaultPanel(
    title: String,
    description: String,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun VaultUnlockDialog(
    mode: VaultUnlockMode,
    isUnlocking: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onSubmit: (String) -> Unit,
) {
    var secret by remember(mode) { mutableStateOf("") }
    val isPassword = mode == VaultUnlockMode.PASSWORD
    val title = stringResource(
        if (isPassword) R.string.vault_unlock_dialog_title else R.string.vault_recovery_dialog_title,
    )
    val explanation = stringResource(
        if (isPassword) R.string.vault_password_explanation else R.string.vault_recovery_explanation,
    )
    val label = stringResource(
        if (isPassword) R.string.vault_password_label else R.string.vault_recovery_label,
    )
    val placeholder = stringResource(
        if (isPassword) R.string.vault_password_hint else R.string.vault_recovery_hint,
    )
    val canSubmit = secret.isNotBlank() && !isUnlocking

    val clearAndDismiss: () -> Unit = {
        if (!isUnlocking) {
            secret = ""
            onDismiss()
        }
    }

    AlertDialog(
        onDismissRequest = clearAndDismiss,
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = explanation,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = secret,
                    onValueChange = { secret = it },
                    modifier = Modifier.fillMaxWidth(),
                    shape = FlaxiaInputShape,
                    label = { Text(label) },
                    placeholder = { Text(placeholder) },
                    singleLine = isPassword,
                    minLines = if (isPassword) 1 else 3,
                    maxLines = if (isPassword) 1 else 5,
                    enabled = !isUnlocking,
                    visualTransformation = if (isPassword) {
                        PasswordVisualTransformation()
                    } else {
                        VisualTransformation.None
                    },
                )
                val currentError = error
                if (currentError != null) {
                    Spacer(Modifier.height(8.dp))
                    InlineError(currentError)
                }
                if (isUnlocking) {
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.vault_unlocking),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val submitted = secret
                    secret = ""
                    onSubmit(submitted)
                },
                enabled = canSubmit,
                shape = FlaxiaPillShape,
            ) {
                if (isUnlocking) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    Text(stringResource(R.string.vault_unlock_action))
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = clearAndDismiss,
                enabled = !isUnlocking,
            ) {
                Text(stringResource(R.string.action_cancel))
            }
        },
        shape = FlaxiaDialogShape,
        containerColor = MaterialTheme.colorScheme.surface,
    )
}
