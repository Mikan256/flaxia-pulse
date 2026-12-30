package io.github.mikan256.flaxiapulse.ui.notifications

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import io.github.mikan256.flaxiapulse.R
import io.github.mikan256.flaxiapulse.data.api.Notification
import io.github.mikan256.flaxiapulse.data.api.NotificationActor
import io.github.mikan256.flaxiapulse.ui.components.EmptyState
import io.github.mikan256.flaxiapulse.ui.components.ErrorState
import io.github.mikan256.flaxiapulse.ui.components.LoadingState
import io.github.mikan256.flaxiapulse.ui.components.LoginPrompt
import io.github.mikan256.flaxiapulse.ui.components.UserAvatar
import io.github.mikan256.flaxiapulse.ui.components.parseNameColor
import io.github.mikan256.flaxiapulse.util.TimeFormat
import io.github.mikan256.flaxiapulse.work.NotificationPollScheduler
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsScreen(
    viewModel: NotificationsViewModel,
    onOpenThread: (String) -> Unit,
    onOpenAccount: () -> Unit,
    bottomBar: @Composable () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner) {
        viewModel.refreshOnEnter()
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                delay(60_000L)
                viewModel.poll()
            }
        }
    }
    LaunchedEffect(uiState.message) {
        val message = uiState.message ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.consumeMessage()
    }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val bgEnabledMessage = stringResource(R.string.bg_notifications_enabled_message)
    val bgDisabledMessage = stringResource(R.string.bg_notifications_disabled_message)
    val permissionRequiredMessage = stringResource(R.string.bg_notifications_permission_required)
    var backgroundEnabled by remember { mutableStateOf(NotificationPollScheduler.isEnabled(context)) }
    var notificationPermissionGranted by remember {
        mutableStateOf(hasPostNotificationPermission(context))
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                backgroundEnabled = NotificationPollScheduler.isEnabled(context)
                notificationPermissionGranted = hasPostNotificationPermission(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        notificationPermissionGranted = granted
        if (granted) {
            NotificationPollScheduler.setEnabled(context, true)
            backgroundEnabled = true
            scope.launch { snackbarHostState.showSnackbar(bgEnabledMessage) }
        } else {
            backgroundEnabled = false
            scope.launch { snackbarHostState.showSnackbar(permissionRequiredMessage) }
        }
    }

    val onToggleBackgroundNotifications: (Boolean) -> Unit = { checked ->
        when {
            !checked -> {
                NotificationPollScheduler.setEnabled(context, false)
                backgroundEnabled = false
                scope.launch { snackbarHostState.showSnackbar(bgDisabledMessage) }
            }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notificationPermissionGranted -> {
                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            else -> {
                NotificationPollScheduler.setEnabled(context, true)
                backgroundEnabled = true
                scope.launch { snackbarHostState.showSnackbar(bgEnabledMessage) }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (uiState.unreadCount > 0) {
                            stringResource(R.string.unread_count_title, uiState.unreadCount)
                        } else {
                            stringResource(R.string.notifications_title)
                        },
                    )
                },
                actions = {
                    TextButton(
                        onClick = viewModel::markAllRead,
                        enabled = uiState.isLoggedIn && uiState.unreadCount > 0 && !uiState.isMarkingRead,
                    ) {
                        Text(stringResource(R.string.action_mark_all_read))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = bottomBar,
    ) { padding ->
        Box(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            when {
                uiState.isAuthLoading -> LoadingState()
                !uiState.isLoggedIn -> LoginPrompt(
                    message = stringResource(R.string.notifications_login_required),
                    onLogin = onOpenAccount,
                )
                uiState.isLoading && uiState.notifications.isEmpty() -> LoadingState()
                uiState.error != null && uiState.notifications.isEmpty() -> ErrorState(
                    message = uiState.error.orEmpty(),
                    onRetry = viewModel::refresh,
                )
                else -> PullToRefreshBox(
                    isRefreshing = uiState.isRefreshing,
                    onRefresh = viewModel::refresh,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        if (uiState.isLoggedIn) {
                            item(key = "background_notifications") {
                                BackgroundNotificationsCard(
                                    enabled = backgroundEnabled,
                                    permissionGranted = notificationPermissionGranted,
                                    onToggle = onToggleBackgroundNotifications,
                                )
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                        }
                        if (uiState.notifications.isEmpty()) {
                            item(key = "empty") {
                                Box(modifier = Modifier.fillParentMaxSize()) {
                                    EmptyState(stringResource(R.string.notifications_empty))
                                }
                            }
                        }
                        items(uiState.notifications, key = { it.id }) { notification ->
                            Column {
                                NotificationRow(
                                    notification = notification,
                                    onClick = { postId -> onOpenThread(postId) },
                                )
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BackgroundNotificationsCard(
    enabled: Boolean,
    permissionGranted: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.bg_notifications_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.size(4.dp))
                Text(
                    text = stringResource(R.string.bg_notifications_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (!permissionGranted) {
                    Spacer(Modifier.size(4.dp))
                    Text(
                        text = stringResource(R.string.bg_notifications_permission_required),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Switch(
                checked = enabled,
                onCheckedChange = onToggle,
            )
        }
    }
}

private fun hasPostNotificationPermission(context: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED

@Composable
private fun NotificationRow(
    notification: Notification,
    onClick: (String) -> Unit,
) {
    val actors = if (notification.actors.isNotEmpty()) {
        notification.actors.filterNotNull()
    } else {
        listOfNotNull(notification.actor)
    }
    val primary: NotificationActor? = actors.firstOrNull() ?: notification.actor
    val extraCount = if (
        (notification.type.equals("fresh", ignoreCase = true) ||
            notification.type.equals("reload", ignoreCase = true)) &&
        actors.size > 1
    ) {
        actors.size - 1
    } else {
        0
    }
    val actionText = when (notification.type.lowercase()) {
        "reply" -> "が返信しました"
        "fresh" -> "がFreshしました"
        "reload" -> "がReloadしました"
        "mention" -> "がメンションしました"
        "quote" -> "が引用しました"
        "follow" -> "がフォローしました"
        else -> "が反応しました"
    }
    val displayName = primary?.displayName?.takeIf { it.isNotBlank() }
        ?: primary?.username?.takeIf { it.isNotBlank() }
        ?: "ユーザー"
    val username = primary?.username.orEmpty()
    val actorNameColor = parseNameColor(primary?.nameColor)
    val surfaceColor = MaterialTheme.colorScheme.onSurface
    val mutedColor = MaterialTheme.colorScheme.onSurfaceVariant
    val unreadDescription = stringResource(R.string.content_unread)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (!notification.read) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
                } else {
                    Color.Transparent
                },
            )
            .clickable(enabled = notification.postId != null) {
                notification.postId?.let(onClick)
            }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        UserAvatar(
            avatarKey = primary?.avatarKey,
            username = username,
            displayName = displayName,
            size = 40.dp,
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = buildAnnotatedString {
                    withStyle(
                        SpanStyle(
                            fontWeight = FontWeight.SemiBold,
                            color = actorNameColor ?: surfaceColor,
                        ),
                    ) {
                        append(displayName)
                    }
                    if (username.isNotBlank()) {
                        append(" ")
                        withStyle(SpanStyle(color = mutedColor)) {
                            append("@$username")
                        }
                    }
                    append(actionText)
                    if (extraCount > 0) {
                        append(" ほか${extraCount}人")
                    }
                },
                style = MaterialTheme.typography.bodyMedium,
                color = surfaceColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val preview = notification.postTextPreview
            if (!preview.isNullOrBlank()) {
                Spacer(Modifier.size(2.dp))
                Text(
                    text = preview,
                    style = MaterialTheme.typography.bodySmall,
                    color = mutedColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.size(2.dp))
            Text(
                text = TimeFormat.relative(notification.createdAt),
                style = MaterialTheme.typography.labelSmall,
                color = mutedColor,
            )
        }
        if (!notification.read) {
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .padding(top = 6.dp)
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
                    .semantics { contentDescription = unreadDescription },
            )
        }
    }
}
