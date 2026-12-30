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
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) {
            handleAuthIntent(intent)
        }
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
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleAuthIntent(intent)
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
