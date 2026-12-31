package io.github.mikan256.flaxiapulse.ui.navigation

import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import io.github.mikan256.flaxiapulse.R
import io.github.mikan256.flaxiapulse.data.auth.CookieStore
import io.github.mikan256.flaxiapulse.data.preferences.AppPreferences
import io.github.mikan256.flaxiapulse.data.repository.AuthRepository
import io.github.mikan256.flaxiapulse.data.repository.GameRepository
import io.github.mikan256.flaxiapulse.data.repository.NotificationRepository
import io.github.mikan256.flaxiapulse.data.repository.PostRepository
import io.github.mikan256.flaxiapulse.data.repository.SearchRepository
import io.github.mikan256.flaxiapulse.data.repository.UserRepository
import io.github.mikan256.flaxiapulse.ui.account.ProfileEditScreen
import io.github.mikan256.flaxiapulse.ui.account.ProfileEditViewModel
import io.github.mikan256.flaxiapulse.ui.arcade.ArcadeRoutes
import io.github.mikan256.flaxiapulse.ui.arcade.ArcadeScreen
import io.github.mikan256.flaxiapulse.ui.arcade.ArcadeViewModel
import io.github.mikan256.flaxiapulse.ui.arcade.GamePlayerScreen
import io.github.mikan256.flaxiapulse.ui.notifications.NotificationsRoutes
import io.github.mikan256.flaxiapulse.ui.notifications.NotificationsScreen
import io.github.mikan256.flaxiapulse.ui.notifications.NotificationsViewModel
import io.github.mikan256.flaxiapulse.ui.profile.ProfileRoutes
import io.github.mikan256.flaxiapulse.ui.profile.ProfileScreen
import io.github.mikan256.flaxiapulse.ui.profile.ProfileViewModel
import io.github.mikan256.flaxiapulse.ui.saved.SavedRoutes
import io.github.mikan256.flaxiapulse.ui.saved.SavedScreen
import io.github.mikan256.flaxiapulse.ui.saved.SavedViewModel
import io.github.mikan256.flaxiapulse.ui.scheduled.ScheduledRoutes
import io.github.mikan256.flaxiapulse.ui.scheduled.ScheduledScreen
import io.github.mikan256.flaxiapulse.ui.scheduled.ScheduledViewModel
import io.github.mikan256.flaxiapulse.ui.search.SearchRoutes
import io.github.mikan256.flaxiapulse.ui.search.SearchScreen
import io.github.mikan256.flaxiapulse.ui.search.SearchViewModel
import io.github.mikan256.flaxiapulse.ui.settings.SettingsRoutes
import io.github.mikan256.flaxiapulse.ui.settings.SettingsScreen
import io.github.mikan256.flaxiapulse.ui.settings.SettingsViewModel
import io.github.mikan256.flaxiapulse.ui.thread.ThreadRoutes
import io.github.mikan256.flaxiapulse.ui.thread.ThreadScreen
import io.github.mikan256.flaxiapulse.ui.thread.ThreadViewModel
import io.github.mikan256.flaxiapulse.ui.timeline.TimelineRoutes
import io.github.mikan256.flaxiapulse.ui.timeline.TimelineScreen
import io.github.mikan256.flaxiapulse.ui.timeline.TimelineViewModel
import kotlinx.coroutines.flow.StateFlow

@Composable
fun FlaxiaPulseRoot(
    authRepository: AuthRepository,
    postRepository: PostRepository,
    userRepository: UserRepository,
    notificationRepository: NotificationRepository,
    gameRepository: GameRepository,
    searchRepository: SearchRepository,
    cookieStore: CookieStore,
    appPreferences: AppPreferences,
    openNotificationsSignal: StateFlow<Int>,
    openSettingsSignal: StateFlow<Int>,
) {
    LaunchedEffect(Unit) {
        authRepository.refreshSession()
    }

    val navController = rememberNavController()
    val openNotifications by openNotificationsSignal.collectAsStateWithLifecycle()
    LaunchedEffect(openNotifications) {
        if (openNotifications > 0) {
            navController.navigate(NotificationsRoutes.ROUTE) {
                launchSingleTop = true
            }
        }
    }
    val openSettings by openSettingsSignal.collectAsStateWithLifecycle()
    LaunchedEffect(openSettings) {
        if (openSettings > 0) {
            navController.navigate(SettingsRoutes.ROUTE) {
                launchSingleTop = true
            }
        }
    }

    val openThread: (String) -> Unit = { postId ->
        navController.navigate(ThreadRoutes.route(postId))
    }
    val openProfile: (String) -> Unit = { username ->
        navController.navigate(ProfileRoutes.route(username))
    }
    val openGame: (String) -> Unit = { postId ->
        navController.navigate(ArcadeRoutes.game(postId))
    }
    val openSettingsRoute: () -> Unit = {
        navController.navigate(SettingsRoutes.ROUTE) {
            launchSingleTop = true
        }
    }
    val navigateTopLevel: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    NavHost(
        navController = navController,
        startDestination = TimelineRoutes.ROUTE,
    ) {
        composable(TimelineRoutes.ROUTE) {
            val vm: TimelineViewModel = viewModel(
                factory = TimelineViewModel.factory(postRepository, authRepository),
            )
            TimelineScreen(
                viewModel = vm,
                onOpenThread = openThread,
                onOpenProfile = openProfile,
                onOpenAccount = openSettingsRoute,
                bottomBar = { AppBottomBar(currentRoute = TimelineRoutes.ROUTE, onSelect = navigateTopLevel) },
                onOpenSearch = { navController.navigate(SearchRoutes.ROUTE) },
                onOpenGame = openGame,
                onOpenScheduled = { navController.navigate(ScheduledRoutes.ROUTE) },
            )
        }
        composable(ArcadeRoutes.ROUTE) {
            val vm: ArcadeViewModel = viewModel(
                factory = ArcadeViewModel.factory(gameRepository, postRepository, authRepository),
            )
            ArcadeScreen(
                viewModel = vm,
                onOpenGame = openGame,
                onOpenThread = openThread,
                onOpenProfile = openProfile,
                bottomBar = { AppBottomBar(currentRoute = ArcadeRoutes.ROUTE, onSelect = navigateTopLevel) },
            )
        }
        composable(NotificationsRoutes.ROUTE) {
            val vm: NotificationsViewModel = viewModel(
                factory = NotificationsViewModel.factory(notificationRepository, authRepository),
            )
            NotificationsScreen(
                viewModel = vm,
                onOpenThread = openThread,
                onOpenAccount = openSettingsRoute,
                bottomBar = {
                    AppBottomBar(currentRoute = NotificationsRoutes.ROUTE, onSelect = navigateTopLevel)
                },
            )
        }
        composable(SettingsRoutes.ROUTE) {
            val vm: SettingsViewModel = viewModel(
                factory = SettingsViewModel.factory(authRepository, appPreferences),
            )
            SettingsScreen(
                viewModel = vm,
                authRepository = authRepository,
                cookieStore = cookieStore,
                onOpenProfile = openProfile,
                onOpenProfileEdit = { navController.navigate(SettingsRoutes.PROFILE_EDIT_ROUTE) },
                onOpenSaved = { navController.navigate(SavedRoutes.ROUTE) },
                bottomBar = { AppBottomBar(currentRoute = SettingsRoutes.ROUTE, onSelect = navigateTopLevel) },
                onOpenScheduled = { navController.navigate(ScheduledRoutes.ROUTE) },
            )
        }
        composable(ScheduledRoutes.ROUTE) {
            val vm: ScheduledViewModel = viewModel(
                factory = ScheduledViewModel.factory(postRepository, authRepository),
            )
            ScheduledScreen(
                viewModel = vm,
                onBack = { navController.popBackStack() },
                onOpenAccount = { navController.navigate(SettingsRoutes.ROUTE) },
            )
        }
        composable(SettingsRoutes.PROFILE_EDIT_ROUTE) {
            val vm: ProfileEditViewModel = viewModel(
                factory = ProfileEditViewModel.factory(userRepository, authRepository),
            )
            ProfileEditScreen(
                viewModel = vm,
                onBack = { navController.popBackStack() },
                onLoggedOut = openSettingsRoute,
            )
        }
        composable(
            route = ArcadeRoutes.GAME_ROUTE,
            arguments = listOf(navArgument(ArcadeRoutes.ARG_POST_ID) { type = NavType.StringType }),
        ) { entry ->
            val postId = entry.arguments?.getString(ArcadeRoutes.ARG_POST_ID).orEmpty()
            GamePlayerScreen(
                postId = postId,
                postRepository = postRepository,
                onBack = { navController.popBackStack() },
                onOpenThread = openThread,
            )
        }
        composable(SavedRoutes.ROUTE) {
            val vm: SavedViewModel = viewModel(
                factory = SavedViewModel.factory(postRepository, authRepository),
            )
            SavedScreen(
                viewModel = vm,
                onBack = { navController.popBackStack() },
                onOpenThread = openThread,
                onOpenProfile = openProfile,
                onOpenGame = openGame,
                onOpenAccount = openSettingsRoute,
            )
        }
        composable(SearchRoutes.ROUTE) {
            val vm: SearchViewModel = viewModel(
                factory = SearchViewModel.factory(searchRepository, postRepository, authRepository),
            )
            SearchScreen(
                viewModel = vm,
                onBack = { navController.popBackStack() },
                onOpenThread = openThread,
                onOpenProfile = openProfile,
                onOpenGame = openGame,
            )
        }
        composable(
            route = ThreadRoutes.ROUTE,
            arguments = listOf(navArgument(ThreadRoutes.ARG_POST_ID) { type = NavType.StringType }),
        ) { entry ->
            val postId = entry.arguments?.getString(ThreadRoutes.ARG_POST_ID).orEmpty()
            val vm: ThreadViewModel = viewModel(
                factory = ThreadViewModel.factory(postRepository, authRepository, postId),
            )
            ThreadScreen(
                viewModel = vm,
                onBack = { navController.popBackStack() },
                onOpenProfile = openProfile,
                onOpenAccount = openSettingsRoute,
                onOpenGame = openGame,
            )
        }
        composable(
            route = ProfileRoutes.ROUTE,
            arguments = listOf(navArgument(ProfileRoutes.ARG_USERNAME) { type = NavType.StringType }),
        ) { entry ->
            val username = entry.arguments?.getString(ProfileRoutes.ARG_USERNAME).orEmpty()
            val vm: ProfileViewModel = viewModel(
                factory = ProfileViewModel.factory(userRepository, postRepository, authRepository, username),
            )
            ProfileScreen(
                viewModel = vm,
                onBack = { navController.popBackStack() },
                onOpenThread = openThread,
                onOpenGame = openGame,
                onOpenProfile = openProfile,
            )
        }
    }
}

private sealed interface BottomBarIcon {
    data class Vector(val imageVector: ImageVector) : BottomBarIcon
    data class Painter(val resId: Int) : BottomBarIcon
}

private data class BottomBarItem(
    val route: String,
    val labelRes: Int,
    val icon: BottomBarIcon,
)

@Composable
private fun AppBottomBar(
    currentRoute: String,
    onSelect: (String) -> Unit,
) {
    val itemColors = NavigationBarItemDefaults.colors(
        selectedIconColor = MaterialTheme.colorScheme.primary,
        selectedTextColor = MaterialTheme.colorScheme.primary,
        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    val items = listOf(
        BottomBarItem(
            route = TimelineRoutes.ROUTE,
            labelRes = R.string.nav_home,
            icon = BottomBarIcon.Vector(Icons.Default.Home),
        ),
        BottomBarItem(
            route = ArcadeRoutes.ROUTE,
            labelRes = R.string.nav_arcade,
            icon = BottomBarIcon.Painter(R.drawable.ic_arcade),
        ),
        BottomBarItem(
            route = NotificationsRoutes.ROUTE,
            labelRes = R.string.nav_notifications,
            icon = BottomBarIcon.Vector(Icons.Default.Notifications),
        ),
        BottomBarItem(
            route = SettingsRoutes.ROUTE,
            labelRes = R.string.nav_settings,
            icon = BottomBarIcon.Vector(Icons.Default.Settings),
        ),
    )
    Column {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        NavigationBar(
            containerColor = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
        ) {
            items.forEach { item ->
                val label = stringResource(item.labelRes)
                NavigationBarItem(
                    selected = currentRoute == item.route,
                    onClick = { onSelect(item.route) },
                    icon = {
                        val tint = LocalContentColor.current
                        when (val icon = item.icon) {
                            is BottomBarIcon.Vector -> Icon(
                                imageVector = icon.imageVector,
                                contentDescription = label,
                                tint = tint,
                            )
                            is BottomBarIcon.Painter -> Icon(
                                painter = painterResource(icon.resId),
                                contentDescription = label,
                                tint = tint,
                            )
                        }
                    },
                    label = { Text(label) },
                    colors = itemColors,
                )
            }
        }
    }
}
