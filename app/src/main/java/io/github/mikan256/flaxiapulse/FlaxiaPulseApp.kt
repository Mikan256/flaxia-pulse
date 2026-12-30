package io.github.mikan256.flaxiapulse

import android.app.Application
import io.github.mikan256.flaxiapulse.data.api.FlaxiaApi
import io.github.mikan256.flaxiapulse.data.api.FlaxiaJson
import io.github.mikan256.flaxiapulse.data.auth.AuthManager
import io.github.mikan256.flaxiapulse.data.auth.AuthState
import io.github.mikan256.flaxiapulse.data.auth.CookieStore
import io.github.mikan256.flaxiapulse.data.preferences.AppPreferences
import io.github.mikan256.flaxiapulse.data.repository.AuthRepository
import io.github.mikan256.flaxiapulse.data.repository.ExtrasRepository
import io.github.mikan256.flaxiapulse.data.repository.GameRepository
import io.github.mikan256.flaxiapulse.data.repository.MultiplayerRepository
import io.github.mikan256.flaxiapulse.data.repository.NotificationRepository
import io.github.mikan256.flaxiapulse.data.repository.PostRepository
import io.github.mikan256.flaxiapulse.data.repository.RecommendationRepository
import io.github.mikan256.flaxiapulse.data.repository.SearchRepository
import io.github.mikan256.flaxiapulse.data.repository.UserRepository
import io.github.mikan256.flaxiapulse.data.repository.VaultRepository
import io.github.mikan256.flaxiapulse.data.vault.VaultManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class AppContainer(context: Application) {
    val json: Json = FlaxiaJson
    val cookieStore: CookieStore = CookieStore(context)
    val appPreferences: AppPreferences = AppPreferences(context)

    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .cookieJar(cookieStore)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .callTimeout(45, TimeUnit.SECONDS)
        .build()

    val api: FlaxiaApi = FlaxiaApi(okHttpClient, json)
    private val authManager: AuthManager = AuthManager(api, cookieStore, context)
    val authRepository: AuthRepository = AuthRepository(authManager, api)
    val postRepository: PostRepository = PostRepository(api, authManager)
    val userRepository: UserRepository = UserRepository(api, authManager)
    val notificationRepository: NotificationRepository = NotificationRepository(api, authManager)
    val gameRepository: GameRepository = GameRepository(api)
    val searchRepository: SearchRepository = SearchRepository(api)
    val extrasRepository: ExtrasRepository = ExtrasRepository(api, authManager)
    val vaultRepository: VaultRepository = VaultRepository(api, authManager)
    val recommendationRepository: RecommendationRepository = RecommendationRepository(api, authManager)
    val multiplayerRepository: MultiplayerRepository = MultiplayerRepository(api, authManager)
    val vaultManager: VaultManager = VaultManager(vaultRepository, recommendationRepository, authRepository)

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    init {
        appScope.launch {
            var lastUsername: String? = null
            authRepository.authState.collect { state ->
                when (state) {
                    is AuthState.Loading -> Unit
                    is AuthState.LoggedIn -> {
                        val username = state.user.username
                        if (lastUsername != null && lastUsername != username) {
                            vaultManager.lock()
                        }
                        lastUsername = username
                    }
                    is AuthState.LoggedOut -> {
                        vaultManager.lock()
                        lastUsername = null
                    }
                }
            }
        }
    }
}

class FlaxiaPulseApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
