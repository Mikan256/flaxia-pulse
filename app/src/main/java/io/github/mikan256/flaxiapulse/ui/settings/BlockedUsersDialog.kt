package io.github.mikan256.flaxiapulse.ui.settings

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.mikan256.flaxiapulse.FlaxiaPulseApp
import io.github.mikan256.flaxiapulse.R
import io.github.mikan256.flaxiapulse.data.api.User
import io.github.mikan256.flaxiapulse.data.api.toUserMessage
import io.github.mikan256.flaxiapulse.data.auth.AuthState
import io.github.mikan256.flaxiapulse.ui.components.EmptyState
import io.github.mikan256.flaxiapulse.ui.components.ErrorState
import io.github.mikan256.flaxiapulse.ui.components.FlaxiaDialogShape
import io.github.mikan256.flaxiapulse.ui.components.FlaxiaPillShape
import io.github.mikan256.flaxiapulse.ui.components.InlineError
import io.github.mikan256.flaxiapulse.ui.components.UserAvatar
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BlockedUsersSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val container = (context.applicationContext as FlaxiaPulseApp).container
    val userRepository = container.userRepository
    val authState by container.authRepository.authState.collectAsStateWithLifecycle()
    val isLoggedIn = authState is AuthState.LoggedIn

    val loadErrorFallback = stringResource(R.string.settings_blocked_load_error)
    val unblockedMessageFormat = stringResource(R.string.settings_blocked_unblocked_format)
    val unblockFailedMessage = stringResource(R.string.settings_blocked_unblock_failed)

    val scope = rememberCoroutineScope()
    var users by remember { mutableStateOf<List<User>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var actionError by remember { mutableStateOf<String?>(null) }
    var refreshKey by remember { mutableIntStateOf(0) }
    var unblockingUsername by remember { mutableStateOf<String?>(null) }
    var confirmTarget by remember { mutableStateOf<User?>(null) }

    LaunchedEffect(isLoggedIn, refreshKey) {
        if (!isLoggedIn) {
            isLoading = false
            loadError = null
            return@LaunchedEffect
        }
        isLoading = true
        loadError = null
        try {
            users = userRepository.getBlockedUsers()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            loadError = e.toUserMessage().ifBlank { loadErrorFallback }
        } finally {
            isLoading = false
        }
    }

    fun performUnblock(user: User) {
        if (unblockingUsername != null) return
        val username = user.username
        scope.launch {
            unblockingUsername = username
            actionError = null
            try {
                userRepository.unblockUser(username)
                users = users.filterNot { it.username.equals(username, ignoreCase = true) }
                confirmTarget = null
                Toast.makeText(
                    context,
                    String.format(unblockedMessageFormat, "@$username"),
                    Toast.LENGTH_SHORT,
                ).show()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                actionError = e.toUserMessage().ifBlank { unblockFailedMessage }
            } finally {
                unblockingUsername = null
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.82f)
                .padding(bottom = 16.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 8.dp, top = 2.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.settings_blocked_users_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.action_close),
                    )
                }
            }
            if (actionError != null) {
                InlineError(
                    message = actionError.orEmpty(),
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
                Spacer(Modifier.height(8.dp))
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                when {
                    !isLoggedIn -> BlockedLoginRequired(onClose = onDismiss)
                    isLoading && users.isEmpty() -> BlockedLoadingState()
                    loadError != null && users.isEmpty() -> ErrorState(
                        message = loadError.orEmpty(),
                        onRetry = { refreshKey += 1 },
                    )
                    users.isEmpty() -> EmptyState(
                        text = stringResource(R.string.settings_blocked_empty),
                    )
                    else -> LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(vertical = 8.dp),
                    ) {
                        items(users, key = { it.id.ifBlank { it.username } }) { user ->
                            val isPending = unblockingUsername
                                ?.equals(user.username, ignoreCase = true) == true
                            BlockedUserRow(
                                user = user,
                                isPending = isPending,
                                actionsEnabled = unblockingUsername == null,
                                onUnblock = { confirmTarget = user },
                            )
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant,
                                modifier = Modifier.padding(start = 76.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    confirmTarget?.let { target ->
        val isUnblocking = unblockingUsername != null
        AlertDialog(
            onDismissRequest = {
                if (!isUnblocking) confirmTarget = null
            },
            title = {
                Text(
                    text = stringResource(R.string.settings_blocked_confirm_title),
                    style = MaterialTheme.typography.titleLarge,
                )
            },
            text = {
                Text(
                    text = stringResource(
                        R.string.settings_blocked_confirm_message_format,
                        "@${target.username}",
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = { performUnblock(target) },
                    enabled = !isUnblocking,
                ) {
                    if (isUnblocking) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(stringResource(R.string.settings_blocked_confirm_action))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { confirmTarget = null },
                    enabled = !isUnblocking,
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
            shape = FlaxiaDialogShape,
            containerColor = MaterialTheme.colorScheme.surface,
        )
    }
}

@Composable
private fun BlockedLoadingState() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(32.dp),
            strokeWidth = 3.dp,
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.height(14.dp))
        Text(
            text = stringResource(R.string.settings_blocked_loading),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun BlockedLoginRequired(onClose: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = stringResource(R.string.settings_blocked_login_required),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(16.dp))
        OutlinedButton(
            onClick = onClose,
            shape = FlaxiaPillShape,
        ) {
            Text(stringResource(R.string.action_close))
        }
    }
}

@Composable
private fun BlockedUserRow(
    user: User,
    isPending: Boolean,
    actionsEnabled: Boolean,
    onUnblock: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        UserAvatar(
            avatarKey = user.avatarKey,
            username = user.username,
            displayName = user.displayName,
            size = 44.dp,
            badgeType = user.badgeType,
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = user.displayName?.takeIf { it.isNotBlank() } ?: user.username,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "@${user.username}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(10.dp))
        OutlinedButton(
            onClick = onUnblock,
            enabled = actionsEnabled,
            shape = FlaxiaPillShape,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
            modifier = Modifier.heightIn(min = 36.dp),
        ) {
            if (isPending) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.settings_blocked_unblocking),
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                )
            } else {
                Text(
                    text = stringResource(R.string.settings_blocked_unblock),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                )
            }
        }
    }
}
