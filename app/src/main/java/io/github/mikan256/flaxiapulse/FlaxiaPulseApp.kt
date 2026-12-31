package io.github.mikan256.flaxiapulse

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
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
import io.github.mikan256.flaxiapulse.crowd.CrowdBackgroundController
import io.github.mikan256.flaxiapulse.data.vault.VaultManager
import io.github.mikan256.flaxiapulse.util.clearWebViewStorage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okio.Path.Companion.toOkioPath
import java.util.concurrent.TimeUnit

class AppContainer(context: Application) {
    private val appContext: Application = context
    val json: Json = FlaxiaJson
    val cookieStore: CookieStore = CookieStore(context)
    val appPreferences: AppPreferences = AppPreferences(context)

    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .cookieJar(cookieStore)
        .connectionPool(ConnectionPool(8, 5, TimeUnit.MINUTES))
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .callTimeout(45, TimeUnit.SECONDS)
        .build()

    val api: FlaxiaApi = FlaxiaApi(httpClient, json)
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
                            clearAccountScopedState()
                        }
                        lastUsername = username
                    }
                    is AuthState.LoggedOut -> {
                        clearAccountScopedState()
                        lastUsername = null
                    }
                }
            }
        }
    }

    private fun clearAccountScopedState() {
        runCatching { vaultManager.lock() }
        runCatching { CrowdBackgroundController.stopForAccountChange(appContext) }
        runCatching { clearWebViewStorage(appContext) }
        clearImageCaches()
    }

    private fun clearImageCaches() {
        appScope.launch(Dispatchers.IO) {
            runCatching {
                val imageLoader = SingletonImageLoader.get(appContext)
                imageLoader.memoryCache?.clear()
                imageLoader.diskCache?.clear()
            }
        }
    }
}

class FlaxiaPulseApp : Application(), SingletonImageLoader.Factory {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        val client = if (::container.isInitialized) {
            container.httpClient
        } else {
            OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
                .build()
        }
        return ImageLoader.Builder(context)
            .memoryCache(
                MemoryCache.Builder()
                    .maxSizePercent(context, 0.20)
                    .build()
            )
            .diskCache(
                DiskCache.Builder()
                    .directory(context.cacheDir.resolve("image_cache").toOkioPath())
                    .maxSizeBytes(100L * 1024 * 1024)
                    .build()
            )
            .components {
                add(OkHttpNetworkFetcherFactory(callFactory = { client }))
            }
            .build()
    }
}
