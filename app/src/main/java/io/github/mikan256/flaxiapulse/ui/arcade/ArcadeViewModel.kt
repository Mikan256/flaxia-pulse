package io.github.mikan256.flaxiapulse.ui.arcade

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.mikan256.flaxiapulse.data.api.ArcadeGame
import io.github.mikan256.flaxiapulse.data.api.toUserMessage
import io.github.mikan256.flaxiapulse.data.auth.AuthState
import io.github.mikan256.flaxiapulse.data.repository.AuthRepository
import io.github.mikan256.flaxiapulse.data.repository.GameRepository
import io.github.mikan256.flaxiapulse.data.repository.PostRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ArcadeUiState(
    val games: List<ArcadeGame> = emptyList(),
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val error: String? = null,
    val hasMore: Boolean = false,
    val nextOffset: Int? = null,
    val nextToken: String? = null,
    val isRecommended: Boolean = false,
    val message: String? = null,
)

class ArcadeViewModel(
    private val gameRepository: GameRepository,
    private val postRepository: PostRepository,
    private val authRepository: AuthRepository,
) : ViewModel() {
    private val _ui = MutableStateFlow(ArcadeUiState())
    val uiState: StateFlow<ArcadeUiState> = _ui.asStateFlow()

    val authState: StateFlow<AuthState> = authRepository.authState

    // Incremented on every top-level fetch so in-flight load-more responses from
    // an older list snapshot are ignored after a refresh.
    private var requestGeneration = 0
    private var feedRecommended: Boolean = authRepository.authState.value is AuthState.LoggedIn
    private val pendingActions: MutableSet<String> = mutableSetOf()

    init {
        load()
        viewModelScope.launch {
            authRepository.authState.collect { auth ->
                val loggedIn = auth is AuthState.LoggedIn
                if (loggedIn != feedRecommended) {
                    feedRecommended = loggedIn
                    fetchGames(refreshing = _ui.value.games.isNotEmpty(), force = true)
                }
            }
        }
    }

    fun load() {
        fetchGames(refreshing = false)
    }

    fun refresh() {
        fetchGames(refreshing = true)
    }

    private fun fetchGames(refreshing: Boolean, force: Boolean = false) {
        val current = _ui.value
        if (!force && (current.isLoading || current.isRefreshing)) return
        val recommended = authRepository.authState.value is AuthState.LoggedIn
        val generation = ++requestGeneration
        _ui.update { state ->
            state.copy(
                isLoading = !refreshing,
                isRefreshing = refreshing,
                isLoadingMore = false,
                error = null,
                isRecommended = recommended,
            )
        }
        viewModelScope.launch {
            try {
                val page = gameRepository.getGames(
                    shuffle = !recommended,
                    limit = PAGE_SIZE,
                    offset = null,
                    token = null,
                    recommended = recommended,
                )
                if (generation != requestGeneration) return@launch
                val deduped = page.games
                    .filter { gameKey(it).isNotBlank() }
                    .distinctBy { gameKey(it) }
                _ui.update { state ->
                    state.copy(
                        games = deduped,
                        hasMore = page.hasMore,
                        nextOffset = page.offset,
                        nextToken = page.token,
                        isLoading = false,
                        isRefreshing = false,
                        isLoadingMore = false,
                        error = null,
                        isRecommended = recommended,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (generation != requestGeneration) return@launch
                val message = e.toUserMessage()
                _ui.update { state ->
                    state.copy(
                        isLoading = false,
                        isRefreshing = false,
                        error = message,
                        message = if (state.games.isNotEmpty()) message else state.message,
                    )
                }
            }
        }
    }

    fun loadMore() {
        val current = _ui.value
        if (!current.hasMore || current.isLoadingMore || current.isLoading || current.isRefreshing) return
        if (current.error != null) return
        val offset = current.nextOffset ?: return
        val recommended = current.isRecommended
        val token = if (recommended) null else current.nextToken
        val generation = requestGeneration
        _ui.update { it.copy(isLoadingMore = true) }
        viewModelScope.launch {
            try {
                val page = gameRepository.getGames(
                    shuffle = !recommended,
                    limit = PAGE_SIZE,
                    offset = offset,
                    token = token,
                    recommended = recommended,
                )
                if (generation != requestGeneration) return@launch
                _ui.update { state ->
                    val merged = (state.games + page.games.filter { gameKey(it).isNotBlank() })
                        .distinctBy { gameKey(it) }
                    state.copy(
                        games = merged,
                        hasMore = page.hasMore,
                        nextOffset = page.offset,
                        nextToken = page.token,
                        isLoadingMore = false,
                        isRecommended = recommended,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (generation != requestGeneration) return@launch
                val message = e.toUserMessage()
                _ui.update { it.copy(error = message, message = message) }
            } finally {
                if (generation == requestGeneration) {
                    _ui.update { it.copy(isLoadingMore = false) }
                }
            }
        }
    }

    fun toggleFresh(game: ArcadeGame) {
        val postId = gameKey(game)
        if (postId.isBlank()) return
        if (authRepository.authState.value !is AuthState.LoggedIn) {
            _ui.update { it.copy(message = LOGIN_REQUIRED_FRESH) }
            return
        }
        val pendingKey = "fresh:$postId"
        if (!pendingActions.add(pendingKey)) return
        viewModelScope.launch {
            try {
                val response = postRepository.toggleFresh(postId)
                _ui.update { state ->
                    state.copy(
                        games = state.games.map { item ->
                            if (gameKey(item) == postId) {
                                item.copy(
                                    isFreshed = response.isFreshed,
                                    freshCount = response.freshCount,
                                )
                            } else {
                                item
                            }
                        },
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _ui.update { it.copy(message = e.toUserMessage()) }
            } finally {
                pendingActions.remove(pendingKey)
            }
        }
    }

    fun toggleBookmark(game: ArcadeGame) {
        val postId = gameKey(game)
        if (postId.isBlank()) return
        if (authRepository.authState.value !is AuthState.LoggedIn) {
            _ui.update { it.copy(message = LOGIN_REQUIRED_BOOKMARK) }
            return
        }
        val pendingKey = "bookmark:$postId"
        if (!pendingActions.add(pendingKey)) return
        viewModelScope.launch {
            try {
                val response = postRepository.toggleBookmark(postId)
                _ui.update { state ->
                    state.copy(
                        games = state.games.map { item ->
                            if (gameKey(item) == postId) {
                                item.copy(
                                    isBookmarked = response.isBookmarked,
                                    bookmarkCount = response.bookmarkCount,
                                )
                            } else {
                                item
                            }
                        },
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _ui.update { it.copy(message = e.toUserMessage()) }
            } finally {
                pendingActions.remove(pendingKey)
            }
        }
    }

    fun consumeMessage() {
        _ui.update { it.copy(message = null) }
    }

    companion object {
        private const val PAGE_SIZE = 20
        private const val LOGIN_REQUIRED_FRESH = "Fresh するにはログインが必要です"
        private const val LOGIN_REQUIRED_BOOKMARK = "ブックマークするにはログインが必要です"

        fun factory(
            gameRepository: GameRepository,
            postRepository: PostRepository,
            authRepository: AuthRepository,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { ArcadeViewModel(gameRepository, postRepository, authRepository) }
        }

        private fun gameKey(game: ArcadeGame): String =
            game.postId.ifBlank { game.id }
    }
}
