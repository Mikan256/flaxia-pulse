package io.github.mikan256.flaxiapulse.ui.settings

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.mikan256.flaxiapulse.BuildConfig
import io.github.mikan256.flaxiapulse.R
import io.github.mikan256.flaxiapulse.data.api.User
import io.github.mikan256.flaxiapulse.data.auth.AuthState
import io.github.mikan256.flaxiapulse.data.auth.CookieStore
import io.github.mikan256.flaxiapulse.data.preferences.ThemeMode
import io.github.mikan256.flaxiapulse.data.repository.AuthRepository
import io.github.mikan256.flaxiapulse.ui.components.FlaxiaDialogShape
import io.github.mikan256.flaxiapulse.ui.components.FlaxiaPillShape
import io.github.mikan256.flaxiapulse.ui.components.InlineError
import io.github.mikan256.flaxiapulse.ui.components.UserAvatar
import io.github.mikan256.flaxiapulse.ui.components.UserIdentityRow
import io.github.mikan256.flaxiapulse.ui.crowd.CrowdSettingsSection
import io.github.mikan256.flaxiapulse.work.NotificationPollScheduler
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    authRepository: AuthRepository,
    cookieStore: CookieStore,
    onOpenProfile: (String) -> Unit,
    onOpenProfileEdit: () -> Unit,
    onOpenSaved: () -> Unit,
    bottomBar: @Composable () -> Unit,
    onOpenScheduled: () -> Unit = {},
) {
    val authState by viewModel.authState.collectAsStateWithLifecycle()
    val lastAuthError by viewModel.lastAuthError.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showBugReport by remember { mutableStateOf(false) }
    var showBlockedUsers by remember { mutableStateOf(false) }
    var showLogoutConfirm by remember { mutableStateOf(false) }
    val lifecycleOwner = LocalLifecycleOwner.current
    val browserErrorMessage = stringResource(R.string.account_loading_failed_browser)
    val systemDark = isSystemInDarkTheme()
    val loginDarkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    LaunchedEffect(uiState.message) {
        val message = uiState.message ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.consumeMessage()
    }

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

    val launchLogin: (Boolean) -> Unit = { register ->
        val url = viewModel.createLoginUrl(register, loginDarkTheme)
        if (url == null) {
            viewModel.onBrowserOpenFailed()
        } else {
            try {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            } catch (_: ActivityNotFoundException) {
                viewModel.onBrowserOpenFailed()
            } catch (_: Exception) {
                viewModel.onBrowserOpenFailed()
            }
        }
    }

    val openExternalUrl: (String) -> Unit = { url ->
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }.onFailure {
            scope.launch { snackbarHostState.showSnackbar(browserErrorMessage) }
        }
    }

    val logoutTrailing: (@Composable () -> Unit)? = if (uiState.isLoggingOut) {
        {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.error,
            )
        }
    } else {
        null
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.settings_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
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
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            item(key = "account") {
                SettingsSection(
                    title = stringResource(R.string.settings_section_account),
                    description = stringResource(R.string.settings_section_account_desc),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        val loggedInUser = authState as? AuthState.LoggedIn
                        when (val state = authState) {
                            AuthState.Loading -> AccountLoadingRow()
                            AuthState.LoggedOut -> LoggedOutPanel(
                                error = lastAuthError,
                                onLogin = { launchLogin(false) },
                                onRegister = { launchLogin(true) },
                            )
                            is AuthState.LoggedIn -> LoggedInPanel(
                                user = state.user,
                                isLoggingOut = uiState.isLoggingOut,
                                onOpenProfile = { onOpenProfile(state.user.username) },
                                onOpenProfileEdit = onOpenProfileEdit,
                                onOpenSaved = onOpenSaved,
                                onOpenScheduled = onOpenScheduled,
                            )
                        }
                        SettingsDivider()
                        SettingsActionRow(
                            title = stringResource(R.string.settings_billing_plan_title),
                            subtitle = stringResource(R.string.settings_billing_plan_subtitle),
                            leadingIcon = Icons.Default.ShoppingCart,
                            onClick = { openExternalUrl(BILLING_SETTINGS_URL) },
                        )
                        if (loggedInUser != null) {
                            SettingsDivider()
                            SettingsActionRow(
                                title = stringResource(R.string.settings_blocked_users_title),
                                subtitle = stringResource(R.string.settings_blocked_users_subtitle),
                                leadingIcon = Icons.Default.Lock,
                                enabled = !uiState.isLoggingOut,
                                onClick = { showBlockedUsers = true },
                            )
                            SettingsDivider()
                            SettingsActionRow(
                                title = stringResource(R.string.action_logout),
                                leadingIcon = Icons.AutoMirrored.Filled.ExitToApp,
                                onClick = { showLogoutConfirm = true },
                                enabled = !uiState.isLoggingOut,
                                destructive = true,
                                trailing = logoutTrailing,
                            )
                        }
                    }
                }
            }
            item(key = "appearance") {
                SettingsSection(
                    title = stringResource(R.string.settings_section_appearance),
                    description = stringResource(R.string.settings_section_appearance_desc),
                ) {
                    ThemePanel(
                        themeMode = themeMode,
                        onSelect = viewModel::setThemeMode,
                    )
                }
            }
            item(key = "notifications") {
                SettingsSection(
                    title = stringResource(R.string.settings_section_notifications),
                    description = stringResource(R.string.settings_section_notifications_desc),
                ) {
                    BackgroundNotificationsPanel(
                        enabled = backgroundEnabled,
                        permissionGranted = notificationPermissionGranted,
                        loggedIn = authState is AuthState.LoggedIn,
                        onToggle = onToggleBackgroundNotifications,
                    )
                }
            }
            item(key = "vault") {
                VaultSettingsSection()
            }
            item(key = "stamps") {
                StampSettingsSection()
            }
            item(key = "crowd") {
                CrowdSettingsSection(
                    authRepository = authRepository,
                    cookieStore = cookieStore,
                )
            }
            item(key = "support") {
                SettingsSection(
                    title = stringResource(R.string.settings_section_support),
                    description = stringResource(R.string.settings_section_support_desc),
                ) {
                    SettingsActionRow(
                        title = stringResource(R.string.settings_action_bug_report),
                        subtitle = stringResource(R.string.settings_action_bug_report_subtitle),
                        leadingIcon = Icons.AutoMirrored.Filled.Send,
                        enabled = authState is AuthState.LoggedIn,
                        onClick = { showBugReport = true },
                    )
                }
            }
            item(key = "app_info") {
                SettingsSection(
                    title = stringResource(R.string.settings_section_app_info),
                    description = stringResource(R.string.settings_section_app_info_desc),
                ) {
                    AppInfoPanel(onOpenUrl = openExternalUrl)
                }
            }
        }
    }

    if (showBugReport && authState is AuthState.LoggedIn) {
        BugReportDialog(onDismiss = { showBugReport = false })
    }

    if (showBlockedUsers && authState is AuthState.LoggedIn) {
        BlockedUsersSheet(onDismiss = { showBlockedUsers = false })
    }

    if (showLogoutConfirm) {
        LogoutConfirmDialog(
            onDismiss = { showLogoutConfirm = false },
            onConfirm = {
                showLogoutConfirm = false
                viewModel.logout()
            },
        )
    }
}

@Composable
private fun LogoutConfirmDialog(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.settings_logout_confirm_title),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = { Text(stringResource(R.string.settings_logout_confirm_message)) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    text = stringResource(R.string.action_logout),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
        shape = FlaxiaDialogShape,
        containerColor = MaterialTheme.colorScheme.surface,
    )
}

@Composable
private fun AccountLoadingRow() {
    SettingsLoadingRow(text = stringResource(R.string.account_checking))
}

@Composable
private fun LoggedOutPanel(
    error: String?,
    onLogin: () -> Unit,
    onRegister: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                        MaterialTheme.colorScheme.surface,
                    ),
                ),
            )
            .padding(horizontal = 20.dp, vertical = 20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SettingsIconBadge(icon = Icons.Default.AccountCircle)
            Spacer(Modifier.width(12.dp))
            Text(
                text = stringResource(R.string.account_login_heading),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.account_login_description),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (!error.isNullOrBlank()) {
            Spacer(Modifier.height(12.dp))
            InlineError(error)
        }
        Spacer(Modifier.height(18.dp))
        Button(
            onClick = onLogin,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
            shape = FlaxiaPillShape,
        ) {
            Text(stringResource(R.string.action_login))
        }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(
            onClick = onRegister,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
            shape = FlaxiaPillShape,
        ) {
            Text(stringResource(R.string.action_register))
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.account_login_hint),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun LoggedInPanel(
    user: User,
    isLoggingOut: Boolean,
    onOpenProfile: () -> Unit,
    onOpenProfileEdit: () -> Unit,
    onOpenSaved: () -> Unit,
    onOpenScheduled: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                            MaterialTheme.colorScheme.surface,
                        ),
                    ),
                )
                .padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            UserAvatar(
                avatarKey = user.avatarKey,
                username = user.username,
                displayName = user.displayName,
                size = 60.dp,
                badgeType = user.badgeType,
            )
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                UserIdentityRow(
                    displayName = user.displayName,
                    username = user.username,
                    nameColor = user.nameColor,
                    badgeType = user.badgeType,
                    titleName = user.titleName,
                    titleNameJa = user.titleNameJa,
                    nameStyle = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = "@${user.username}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        SettingsDivider()
        SettingsActionRow(
            title = stringResource(R.string.action_view_profile),
            leadingIcon = Icons.Default.Person,
            onClick = onOpenProfile,
            enabled = user.username.isNotBlank() && !isLoggingOut,
        )
        SettingsDivider()
        SettingsActionRow(
            title = stringResource(R.string.account_action_edit_profile),
            leadingIcon = Icons.Default.Edit,
            onClick = onOpenProfileEdit,
            enabled = !isLoggingOut,
        )
        SettingsDivider()
        SettingsActionRow(
            title = stringResource(R.string.account_action_saved_list),
            leadingIcon = Icons.Default.Favorite,
            onClick = onOpenSaved,
            enabled = !isLoggingOut,
        )
        SettingsDivider()
        SettingsActionRow(
            title = stringResource(R.string.settings_scheduled_title),
            subtitle = stringResource(R.string.settings_scheduled_desc),
            leadingIcon = Icons.Default.DateRange,
            onClick = onOpenScheduled,
            enabled = !isLoggingOut,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ThemePanel(
    themeMode: ThemeMode,
    onSelect: (ThemeMode) -> Unit,
) {
    val options = listOf(
        ThemeMode.SYSTEM to R.string.settings_theme_system,
        ThemeMode.LIGHT to R.string.settings_theme_light,
        ThemeMode.DARK to R.string.settings_theme_dark,
    )
    val colors = SegmentedButtonDefaults.colors(
        activeContainerColor = MaterialTheme.colorScheme.primaryContainer,
        activeContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        activeBorderColor = MaterialTheme.colorScheme.primary,
        inactiveContainerColor = MaterialTheme.colorScheme.surface,
        inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        inactiveBorderColor = MaterialTheme.colorScheme.outlineVariant,
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SettingsIconBadge(icon = Icons.Default.Settings)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.settings_theme_title),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.settings_theme_description),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            options.forEachIndexed { index, (mode, labelRes) ->
                SegmentedButton(
                    selected = themeMode == mode,
                    onClick = { onSelect(mode) },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                    colors = colors,
                    modifier = Modifier.heightIn(min = 48.dp),
                    label = {
                        Text(
                            text = stringResource(labelRes),
                            maxLines = 1,
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun BackgroundNotificationsPanel(
    enabled: Boolean,
    permissionGranted: Boolean,
    loggedIn: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    SettingsToggleRow(
        title = stringResource(R.string.bg_notifications_title),
        subtitle = stringResource(R.string.bg_notifications_desc),
        checked = enabled,
        onCheckedChange = onToggle,
        leadingIcon = Icons.Default.Notifications,
        supportingContent = {
            if (!loggedIn) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.settings_notifications_login_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else if (!permissionGranted) {
                Spacer(Modifier.height(6.dp))
                SettingsStatusLine(
                    text = stringResource(R.string.bg_notifications_permission_required),
                    tone = SettingsStatusTone.NEGATIVE,
                )
            }
        },
    )
}

@Composable
private fun AppInfoPanel(onOpenUrl: (String) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SettingsIconBadge(icon = Icons.Default.Info)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        shape = FlaxiaPillShape,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Text(
                            text = stringResource(R.string.settings_version_format, BuildConfig.VERSION_NAME),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.account_disclaimer),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.settings_license_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        SettingsDivider()
        SettingsActionRow(
            title = stringResource(R.string.settings_action_open_flaxia),
            subtitle = "https://flaxia.app/",
            leadingIcon = Icons.Default.Home,
            onClick = { onOpenUrl("https://flaxia.app/") },
        )
        SettingsDivider()
        SettingsActionRow(
            title = stringResource(R.string.settings_action_open_github),
            subtitle = "https://github.com/Mikan256/flaxia-pulse",
            leadingIcon = Icons.AutoMirrored.Filled.List,
            onClick = { onOpenUrl("https://github.com/Mikan256/flaxia-pulse") },
        )
    }
}

private const val BILLING_SETTINGS_URL = "https://flaxia.app/settings?category=billing"

private fun hasPostNotificationPermission(context: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
