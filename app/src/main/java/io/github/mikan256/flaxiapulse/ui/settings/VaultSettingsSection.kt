package io.github.mikan256.flaxiapulse.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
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

private enum class VaultProvisionAction { ENABLE, ROTATE }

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
    val enableSuccessMessage = stringResource(R.string.vault_enable_success_message)
    val rotateSuccessMessage = stringResource(R.string.vault_rotate_success_message)

    var refreshKey by remember { mutableIntStateOf(0) }
    var isRefreshing by remember { mutableStateOf(false) }
    var statusError by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var unlockMode by remember { mutableStateOf<VaultUnlockMode?>(null) }
    var isUnlocking by remember { mutableStateOf(false) }
    var dialogError by remember { mutableStateOf<String?>(null) }
    var provisioningAction by remember { mutableStateOf<VaultProvisionAction?>(null) }
    var isProvisioning by remember { mutableStateOf(false) }
    var provisioningError by remember { mutableStateOf<String?>(null) }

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
            provisioningAction = null
            provisioningError = null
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
        provisioningAction = null
        provisioningError = null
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

    val startProvision: (VaultProvisionAction) -> Unit = { action ->
        provisioningError = null
        message = null
        unlockMode = null
        dialogError = null
        provisioningAction = action
    }
    val dismissProvision: () -> Unit = {
        if (!isProvisioning) {
            provisioningAction = null
            provisioningError = null
        }
    }
    val submitProvision: (VaultProvisionAction, String, String) -> Unit = { action, password, phrase ->
        if (provisioningAction == action && !isProvisioning) {
            isProvisioning = true
            provisioningError = null
            message = null
            scope.launch {
                try {
                    when (action) {
                        VaultProvisionAction.ENABLE -> vaultManager.enableVault(password, phrase)
                        VaultProvisionAction.ROTATE -> vaultManager.rotateVaultEnvelope(password, phrase)
                    }
                    provisioningAction = null
                    provisioningError = null
                    message = if (action == VaultProvisionAction.ENABLE) {
                        enableSuccessMessage
                    } else {
                        rotateSuccessMessage
                    }
                } catch (e: VaultException) {
                    provisioningError = e.message
                } catch (e: ApiException) {
                    provisioningError = e.toUserMessage()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: IOException) {
                    provisioningError = networkError
                } catch (e: Exception) {
                    provisioningError = genericError
                } finally {
                    isProvisioning = false
                }
            }
        }
    }

    SettingsSection(
        title = stringResource(R.string.vault_section_title),
        description = stringResource(R.string.vault_section_description),
        modifier = modifier,
    ) {
        if (!loggedIn) {
            SettingsHintRow(
                text = stringResource(R.string.vault_login_required),
                icon = Icons.Default.Lock,
            )
        } else {
            Column(modifier = Modifier.fillMaxWidth()) {
                when (val state = vaultState) {
                    VaultState.Unknown -> {
                        if (isRefreshing || statusError == null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 18.dp),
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
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 16.dp),
                            ) {
                                if (currentError != null) {
                                    InlineError(currentError)
                                    Spacer(Modifier.height(10.dp))
                                }
                                OutlinedButton(
                                    onClick = { refreshKey++ },
                                    shape = FlaxiaPillShape,
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) {
                                    Text(stringResource(R.string.action_retry))
                                }
                            }
                        }
                    }

                    VaultState.Disabled -> {
                        VaultPanel(
                            statusText = stringResource(R.string.vault_status_disabled),
                            tone = SettingsStatusTone.NEUTRAL,
                            title = stringResource(R.string.vault_disabled_title),
                            description = stringResource(R.string.vault_disabled_desc),
                        )
                        SettingsDivider()
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 16.dp),
                        ) {
                            Button(
                                onClick = { startProvision(VaultProvisionAction.ENABLE) },
                                shape = FlaxiaPillShape,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp),
                            ) {
                                Text(stringResource(R.string.vault_enable_button))
                            }
                        }
                    }

                    VaultState.Locked -> {
                        VaultPanel(
                            statusText = stringResource(R.string.vault_status_locked),
                            tone = SettingsStatusTone.NEUTRAL,
                            title = stringResource(R.string.vault_locked_title),
                            description = stringResource(R.string.vault_locked_desc),
                        )
                        SettingsDivider()
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 16.dp),
                        ) {
                            Button(
                                onClick = { startUnlock(VaultUnlockMode.PASSWORD) },
                                shape = FlaxiaPillShape,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp),
                            ) {
                                Text(stringResource(R.string.vault_unlock_password))
                            }
                            Spacer(Modifier.height(10.dp))
                            OutlinedButton(
                                onClick = { startUnlock(VaultUnlockMode.RECOVERY) },
                                shape = FlaxiaPillShape,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp),
                            ) {
                                Text(stringResource(R.string.vault_unlock_recovery))
                            }
                        }
                    }

                    is VaultState.Unlocked -> {
                        VaultPanel(
                            statusText = stringResource(R.string.vault_status_unlocked),
                            tone = SettingsStatusTone.POSITIVE,
                            title = stringResource(R.string.vault_unlocked_title),
                            description = stringResource(R.string.vault_unlocked_desc),
                        )
                        SettingsDivider()
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 16.dp),
                        ) {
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
                                    .heightIn(min = 48.dp),
                            ) {
                                Text(stringResource(R.string.vault_lock))
                            }
                            Spacer(Modifier.height(10.dp))
                            OutlinedButton(
                                onClick = { startProvision(VaultProvisionAction.ROTATE) },
                                shape = FlaxiaPillShape,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.vault_rotate_button),
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                }

                val currentMessage = message
                if (currentMessage != null) {
                    SettingsDivider()
                    SettingsStatusLine(
                        text = currentMessage,
                        tone = SettingsStatusTone.POSITIVE,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    )
                }

                if (vaultState !is VaultState.Unknown) {
                    val currentStatusError = statusError
                    if (currentStatusError != null) {
                        SettingsDivider()
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                        ) {
                            InlineError(currentStatusError)
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = { refreshKey++ },
                                shape = FlaxiaPillShape,
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text(stringResource(R.string.action_retry))
                            }
                        }
                    }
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

    val currentProvisionAction = provisioningAction
    if (currentProvisionAction != null && loggedIn) {
        VaultProvisionDialog(
            action = currentProvisionAction,
            isBusy = isProvisioning,
            error = provisioningError,
            generatePhrase = { vaultManager.generateRecoveryPhrase() },
            onDismiss = dismissProvision,
            onSubmit = { password, phrase ->
                submitProvision(currentProvisionAction, password, phrase)
            },
        )
    }
}

@Composable
private fun VaultPanel(
    statusText: String,
    tone: SettingsStatusTone,
    title: String,
    description: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalAlignment = Alignment.Top,
    ) {
        SettingsIconBadge(icon = Icons.Default.Lock)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            SettingsStatusPill(text = statusText, tone = tone)
            Spacer(Modifier.height(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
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

@Composable
private fun VaultProvisionDialog(
    action: VaultProvisionAction,
    isBusy: Boolean,
    error: String?,
    generatePhrase: () -> String,
    onDismiss: () -> Unit,
    onSubmit: (password: String, phrase: String) -> Unit,
) {
    val context = LocalContext.current
    val isEnable = action == VaultProvisionAction.ENABLE
    val clipboardLabel = stringResource(R.string.vault_recovery_phrase_clip_label)
    var phrase by remember(action) { mutableStateOf(generatePhrase()) }
    var password by remember(action) { mutableStateOf("") }
    var savedPhrase by remember(action) { mutableStateOf(false) }
    var copied by remember(action) { mutableStateOf(false) }
    var showPassword by remember(action) { mutableStateOf(false) }

    val clearCopiedClipboard: () -> Unit = {
        if (copied) {
            try {
                val clipboard = context.getSystemService(ClipboardManager::class.java)
                if (clipboard != null) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        clipboard.clearPrimaryClip()
                    } else {
                        clipboard.setPrimaryClip(ClipData.newPlainText("", ""))
                    }
                }
            } catch (_: Exception) {
                // Best effort clipboard scrub; never log the secret.
            }
            copied = false
        }
    }

    DisposableEffect(action) {
        onDispose {
            if (copied) {
                try {
                    val clipboard = context.getSystemService(ClipboardManager::class.java)
                    if (clipboard != null) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                            clipboard.clearPrimaryClip()
                        } else {
                            clipboard.setPrimaryClip(ClipData.newPlainText("", ""))
                        }
                    }
                } catch (_: Exception) {
                    // Best effort clipboard scrub; never log the secret.
                }
            }
        }
    }

    val title = stringResource(
        if (isEnable) R.string.vault_enable_dialog_title else R.string.vault_rotate_dialog_title,
    )
    val explanation = stringResource(
        if (isEnable) R.string.vault_enable_explanation else R.string.vault_rotate_explanation,
    )
    val actionLabel = stringResource(
        if (isEnable) R.string.vault_enable_action else R.string.vault_rotate_action,
    )
    val busyLabel = stringResource(
        if (isEnable) R.string.vault_enable_busy else R.string.vault_rotate_busy,
    )
    val words = remember(phrase) {
        phrase.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    }

    val clearAndDismiss: () -> Unit = {
        if (!isBusy) {
            clearCopiedClipboard()
            password = ""
            phrase = ""
            savedPhrase = false
            copied = false
            showPassword = false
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
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text = explanation,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.vault_recovery_phrase_section_label),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(6.dp))
                Surface(
                    shape = FlaxiaInputShape,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        words.chunked(2).forEachIndexed { rowIndex, rowWords ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                rowWords.forEachIndexed { columnIndex, word ->
                                    val number = rowIndex * 2 + columnIndex + 1
                                    Text(
                                        text = stringResource(
                                            R.string.vault_recovery_phrase_word_format,
                                            number,
                                            word,
                                        ),
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = FontFamily.Monospace,
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                if (rowWords.size == 1) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        clearCopiedClipboard()
                        phrase = generatePhrase()
                        savedPhrase = false
                        copied = false
                    },
                    enabled = !isBusy,
                    shape = FlaxiaPillShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.vault_recovery_phrase_regenerate))
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        val copiedOk = try {
                            val clipboard = context.getSystemService(ClipboardManager::class.java)
                            if (clipboard == null) {
                                false
                            } else {
                                clipboard.setPrimaryClip(ClipData.newPlainText(clipboardLabel, phrase))
                                true
                            }
                        } catch (_: Exception) {
                            false
                        }
                        if (copiedOk) {
                            copied = true
                        }
                    },
                    enabled = !isBusy,
                    shape = FlaxiaPillShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.vault_recovery_phrase_copy))
                }
                if (copied) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.vault_recovery_phrase_copied),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.vault_recovery_phrase_warning),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !isBusy) { savedPhrase = !savedPhrase }
                        .heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = savedPhrase,
                        onCheckedChange = { savedPhrase = it },
                        enabled = !isBusy,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.vault_recovery_phrase_saved_checkbox),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    modifier = Modifier.fillMaxWidth(),
                    shape = FlaxiaInputShape,
                    label = { Text(stringResource(R.string.vault_password_label)) },
                    placeholder = { Text(stringResource(R.string.vault_password_hint)) },
                    singleLine = true,
                    enabled = !isBusy,
                    visualTransformation = if (showPassword) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        TextButton(
                            onClick = { showPassword = !showPassword },
                            enabled = !isBusy,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = stringResource(
                                    if (showPassword) {
                                        R.string.vault_password_hide
                                    } else {
                                        R.string.vault_password_show
                                    },
                                ),
                            )
                        }
                    },
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.vault_provision_password_explanation),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val currentError = error
                if (currentError != null) {
                    Spacer(Modifier.height(8.dp))
                    InlineError(currentError)
                }
                if (isBusy) {
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = busyLabel,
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
                    clearCopiedClipboard()
                    val submitted = password
                    password = ""
                    onSubmit(submitted, phrase)
                },
                enabled = password.isNotBlank() && savedPhrase && !isBusy,
                shape = FlaxiaPillShape,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                if (isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    Text(actionLabel)
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = clearAndDismiss,
                enabled = !isBusy,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.action_cancel))
            }
        },
        shape = FlaxiaDialogShape,
        containerColor = MaterialTheme.colorScheme.surface,
    )
}
