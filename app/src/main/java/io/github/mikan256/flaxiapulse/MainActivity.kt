package io.github.mikan256.flaxiapulse

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) {
            handleAuthIntent(intent)
        }
        handleNotificationIntent(intent)
        setContent {
            FlaxiaPulseTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    val container = (application as FlaxiaPulseApp).container
                    FlaxiaPulseRoot(
                        authRepository = container.authRepository,
                        postRepository = container.postRepository,
                        userRepository = container.userRepository,
                        notificationRepository = container.notificationRepository,
                        gameRepository = container.gameRepository,
                        searchRepository = container.searchRepository,
                        openNotificationsSignal = openNotificationsState,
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
    }

    private fun handleNotificationIntent(intent: Intent?) {
        if (intent == null) return
        if (!intent.getBooleanExtra(NotificationPollScheduler.EXTRA_OPEN_NOTIFICATIONS, false)) return
        intent.removeExtra(NotificationPollScheduler.EXTRA_OPEN_NOTIFICATIONS)
        setIntent(intent)
        openNotificationsSignal.update { it + 1 }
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
