package io.github.mikan256.flaxiapulse.ui.navigation

import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import io.github.mikan256.flaxiapulse.R
import io.github.mikan256.flaxiapulse.data.repository.AuthRepository
import io.github.mikan256.flaxiapulse.data.repository.NotificationRepository
import io.github.mikan256.flaxiapulse.data.repository.PostRepository
import io.github.mikan256.flaxiapulse.data.repository.UserRepository
import io.github.mikan256.flaxiapulse.ui.account.AccountRoutes
import io.github.mikan256.flaxiapulse.ui.account.AccountScreen
import io.github.mikan256.flaxiapulse.ui.account.AccountViewModel
import io.github.mikan256.flaxiapulse.ui.notifications.NotificationsRoutes
import io.github.mikan256.flaxiapulse.ui.notifications.NotificationsScreen
import io.github.mikan256.flaxiapulse.ui.notifications.NotificationsViewModel
import io.github.mikan256.flaxiapulse.ui.profile.ProfileRoutes
import io.github.mikan256.flaxiapulse.ui.profile.ProfileScreen
import io.github.mikan256.flaxiapulse.ui.profile.ProfileViewModel
import io.github.mikan256.flaxiapulse.ui.thread.ThreadRoutes
import io.github.mikan256.flaxiapulse.ui.thread.ThreadScreen
import io.github.mikan256.flaxiapulse.ui.thread.ThreadViewModel
import io.github.mikan256.flaxiapulse.ui.timeline.TimelineRoutes
import io.github.mikan256.flaxiapulse.ui.timeline.TimelineScreen
import io.github.mikan256.flaxiapulse.ui.timeline.TimelineViewModel

@Composable
fun FlaxiaPulseRoot(
    authRepository: AuthRepository,
    postRepository: PostRepository,
    userRepository: UserRepository,
    notificationRepository: NotificationRepository,
) {
    LaunchedEffect(Unit) {
        authRepository.refreshSession()
    }

    val navController = rememberNavController()

    val openThread: (String) -> Unit = { postId ->
        navController.navigate(ThreadRoutes.route(postId))
    }
    val openProfile: (String) -> Unit = { username ->
        navController.navigate(ProfileRoutes.route(username))
    }
    val openAccount: () -> Unit = {
        navController.navigate(AccountRoutes.ROUTE) {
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
                onOpenAccount = openAccount,
                bottomBar = { AppBottomBar(currentRoute = TimelineRoutes.ROUTE, onSelect = navigateTopLevel) },
            )
        }
        composable(NotificationsRoutes.ROUTE) {
            val vm: NotificationsViewModel = viewModel(
                factory = NotificationsViewModel.factory(notificationRepository, authRepository),
            )
            NotificationsScreen(
                viewModel = vm,
                onOpenThread = openThread,
                onOpenAccount = openAccount,
                bottomBar = {
                    AppBottomBar(currentRoute = NotificationsRoutes.ROUTE, onSelect = navigateTopLevel)
                },
            )
        }
        composable(AccountRoutes.ROUTE) {
            val vm: AccountViewModel = viewModel(factory = AccountViewModel.factory(authRepository))
            AccountScreen(
                viewModel = vm,
                onOpenProfile = openProfile,
                bottomBar = { AppBottomBar(currentRoute = AccountRoutes.ROUTE, onSelect = navigateTopLevel) },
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
                onOpenAccount = openAccount,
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
            )
        }
    }
}

@Composable
private fun AppBottomBar(
    currentRoute: String,
    onSelect: (String) -> Unit,
) {
    val itemColors = NavigationBarItemDefaults.colors(
        selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
        selectedTextColor = MaterialTheme.colorScheme.tertiary,
        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Column {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        NavigationBar(
            containerColor = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
        ) {
            NavigationBarItem(
                selected = currentRoute == TimelineRoutes.ROUTE,
                onClick = { onSelect(TimelineRoutes.ROUTE) },
                icon = { Icon(imageVector = Icons.Default.Home, contentDescription = null) },
                label = { Text(stringResource(R.string.nav_home)) },
                colors = itemColors,
            )
            NavigationBarItem(
                selected = currentRoute == NotificationsRoutes.ROUTE,
                onClick = { onSelect(NotificationsRoutes.ROUTE) },
                icon = { Icon(imageVector = Icons.Default.Notifications, contentDescription = null) },
                label = { Text(stringResource(R.string.nav_notifications)) },
                colors = itemColors,
            )
            NavigationBarItem(
                selected = currentRoute == AccountRoutes.ROUTE,
                onClick = { onSelect(AccountRoutes.ROUTE) },
                icon = { Icon(imageVector = Icons.Default.Person, contentDescription = null) },
                label = { Text(stringResource(R.string.nav_account)) },
                colors = itemColors,
            )
        }
    }
}
