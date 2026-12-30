package io.github.mikan256.flaxiapulse

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import io.github.mikan256.flaxiapulse.crowd.CrowdBackgroundController
import io.github.mikan256.flaxiapulse.data.preferences.ThemeMode
import io.github.mikan256.flaxiapulse.ui.navigation.FlaxiaPulseRoot
import io.github.mikan256.flaxiapulse.ui.theme.FlaxiaPulseTheme
import io.github.mikan256.flaxiapulse.work.NotificationPollScheduler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val openNotificationsSignal = MutableStateFlow(0)
    private val openNotificationsState: StateFlow<Int> = openNotificationsSignal.asStateFlow()
    private val openSettingsSignal = MutableStateFlow(0)
    private val openSettingsState: StateFlow<Int> = openSettingsSignal.asStateFlow()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) {
            handleAuthIntent(intent)
        }
        handleNotificationIntent(intent)
        handleSettingsIntent(intent)
        setContent {
            val container = (application as FlaxiaPulseApp).container
            val themeMode by container.appPreferences.themeMode.collectAsStateWithLifecycle()
            val darkTheme = when (themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            FlaxiaPulseTheme(darkTheme = darkTheme) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    FlaxiaPulseRoot(
                        authRepository = container.authRepository,
                        postRepository = container.postRepository,
                        userRepository = container.userRepository,
                        notificationRepository = container.notificationRepository,
                        gameRepository = container.gameRepository,
                        searchRepository = container.searchRepository,
                        cookieStore = container.cookieStore,
                        appPreferences = container.appPreferences,
                        openNotificationsSignal = openNotificationsState,
                        openSettingsSignal = openSettingsState,
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleAuthIntent(intent)
        handleNotificationIntent(intent)
        handleSettingsIntent(intent)
    }

    private fun handleNotificationIntent(intent: Intent?) {
        if (intent == null) return
        if (!intent.getBooleanExtra(NotificationPollScheduler.EXTRA_OPEN_NOTIFICATIONS, false)) return
        intent.removeExtra(NotificationPollScheduler.EXTRA_OPEN_NOTIFICATIONS)
        setIntent(intent)
        openNotificationsSignal.update { it + 1 }
    }

    private fun handleSettingsIntent(intent: Intent?) {
        if (intent == null) return
        if (!intent.getBooleanExtra(CrowdBackgroundController.EXTRA_OPEN_SETTINGS, false)) return
        intent.removeExtra(CrowdBackgroundController.EXTRA_OPEN_SETTINGS)
        setIntent(intent)
        openSettingsSignal.update { it + 1 }
    }

    private fun handleAuthIntent(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme != "flaxia") return
        val rawUrl = data.toString()
        val authRepository = (application as FlaxiaPulseApp).container.authRepository
        lifecycleScope.launch {
            authRepository.handleAuthCallback(rawUrl)
        }
    }
}
