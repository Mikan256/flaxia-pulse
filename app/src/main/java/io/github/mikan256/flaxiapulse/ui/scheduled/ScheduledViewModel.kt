package io.github.mikan256.flaxiapulse.ui.scheduled

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.mikan256.flaxiapulse.data.api.ApiException
import io.github.mikan256.flaxiapulse.data.api.Post
import io.github.mikan256.flaxiapulse.data.api.toUserMessage
import io.github.mikan256.flaxiapulse.data.auth.AuthState
import io.github.mikan256.flaxiapulse.data.repository.AuthRepository
import io.github.mikan256.flaxiapulse.data.repository.PostRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ScheduledUiState(
    val posts: List<Post> = emptyList(),
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val error: String? = null,
    val message: String? = null,
    val isLoggedIn: Boolean = false,
    val loaded: Boolean = false,
    val pendingPublishIds: Set<String> = emptySet(),
    val pendingDeleteIds: Set<String> = emptySet(),
) {
    val pendingIds: Set<String>
        get() = pendingPublishIds + pendingDeleteIds
}

class ScheduledViewModel(
    private val postRepository: PostRepository,
    private val authRepository: AuthRepository,
) : ViewModel() {
    val authState: StateFlow<AuthState> = authRepository.authState

    private val _ui = MutableStateFlow(ScheduledUiState())
    val uiState: StateFlow<ScheduledUiState> = _ui.asStateFlow()

    // Incremented on auth/account transitions and after successful mutations so stale fetches
    // cannot resurrect deleted/published posts or leak another account's data.
    private var fetchGeneration = 0
    private var trackedUsername: String? = null

    init {
        viewModelScope.launch {
            authRepository.authState.collect { auth ->
                val loggedIn = auth is AuthState.LoggedIn
                val username = (auth as? AuthState.LoggedIn)?.user?.username
                val wasLoggedIn = _ui.value.isLoggedIn
                val previousUsername = trackedUsername
                _ui.update { it.copy(isLoggedIn = loggedIn) }
                when {
                    loggedIn && (!wasLoggedIn || username != previousUsername) -> {
                        trackedUsername = username
                        fetchGeneration++
                        if (wasLoggedIn) {
                            _ui.update {
                                it.copy(
                                    posts = emptyList(),
                                    isLoading = false,
                                    isRefreshing = false,
                                    error = null,
                                    message = null,
                                    loaded = false,
                                    pendingPublishIds = emptySet(),
                                    pendingDeleteIds = emptySet(),
                                )
                            }
                        }
                        load()
                    }
                    !loggedIn && wasLoggedIn -> {
                        trackedUsername = null
                        fetchGeneration++
                        _ui.update {
                            it.copy(
                                posts = emptyList(),
                                isLoading = false,
                                isRefreshing = false,
                                error = null,
                                loaded = false,
                                pendingPublishIds = emptySet(),
                                pendingDeleteIds = emptySet(),
                            )
                        }
                    }
                    else -> {
                        trackedUsername = username
                    }
                }
            }
        }
    }

    fun load() {
        fetchScheduled()
    }

    fun refresh() {
        fetchScheduled()
    }

    private fun activeUsername(): String? =
        (authRepository.authState.value as? AuthState.LoggedIn)?.user?.username

    private fun isCurrentAccount(username: String?): Boolean =
        authRepository.authState.value is AuthState.LoggedIn && activeUsername() == username

    private fun fetchScheduled() {
        val state = _ui.value
        if (!state.isLoggedIn) return
        if (authRepository.authState.value !is AuthState.LoggedIn) return
        if (state.isLoading || state.isRefreshing) return
        val username = activeUsername() ?: return
        val generation = fetchGeneration
        val hasPosts = state.posts.isNotEmpty()
        _ui.update {
            it.copy(
                isLoading = !hasPosts,
                isRefreshing = hasPosts,
                error = null,
            )
        }
        viewModelScope.launch {
            try {
                val response = postRepository.getScheduledPosts()
                _ui.update { current ->
                    if (generation != fetchGeneration || !isCurrentAccount(username)) {
                        return@update current
                    }
                    current.copy(
                        posts = response.posts,
                        isLoading = false,
                        isRefreshing = false,
                        error = null,
                        loaded = true,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val message = e.toUserMessage()
                _ui.update { current ->
                    if (generation != fetchGeneration || !isCurrentAccount(username)) {
                        return@update current
                    }
                    val keepPosts = current.posts.isNotEmpty()
                    current.copy(
                        isLoading = false,
                        isRefreshing = false,
                        error = if (keepPosts) null else message,
                        message = if (keepPosts) message else current.message,
                    )
                }
            }
        }
    }

    fun publishNow(postId: String) {
        if (!requireLogin()) return
        if (postId in _ui.value.pendingIds) return
        val username = activeUsername()
        _ui.update { it.copy(pendingPublishIds = it.pendingPublishIds + postId) }
        viewModelScope.launch {
            try {
                postRepository.publishScheduledNow(postId)
                fetchGeneration++
                _ui.update { current ->
                    if (!isCurrentAccount(username)) return@update current
                    current.copy(
                        posts = current.posts.filterNot { it.id == postId },
                        isLoading = false,
                        isRefreshing = false,
                        message = "予約投稿を公開しました",
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (isCurrentAccount(username)) {
                    _ui.update { it.copy(message = scheduledErrorMessage(e)) }
                }
            } finally {
                _ui.update { it.copy(pendingPublishIds = it.pendingPublishIds - postId) }
            }
        }
    }

    fun deletePost(postId: String) {
        if (!requireLogin()) return
        if (postId in _ui.value.pendingIds) return
        val username = activeUsername()
        _ui.update { it.copy(pendingDeleteIds = it.pendingDeleteIds + postId) }
        viewModelScope.launch {
            try {
                postRepository.deletePost(postId)
                fetchGeneration++
                _ui.update { current ->
                    if (!isCurrentAccount(username)) return@update current
                    current.copy(
                        posts = current.posts.filterNot { it.id == postId },
                        isLoading = false,
                        isRefreshing = false,
                        message = "予約投稿を削除しました",
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (isCurrentAccount(username)) {
                    _ui.update { it.copy(message = scheduledErrorMessage(e)) }
                }
            } finally {
                _ui.update { it.copy(pendingDeleteIds = it.pendingDeleteIds - postId) }
            }
        }
    }

    fun consumeMessage() {
        _ui.update { it.copy(message = null) }
    }

    private fun requireLogin(): Boolean {
        if (_ui.value.isLoggedIn) return true
        _ui.update { it.copy(message = "操作するにはログインが必要です") }
        return false
    }

    private fun scheduledErrorMessage(e: Exception): String = when (e) {
        is ApiException -> when (e.status) {
            400 -> e.message
                ?.takeIf { it.isNotBlank() && !it.startsWith("エラーが発生しました") }
                ?: "予約投稿を操作できませんでした"
            404 -> "予約投稿が見つかりませんでした"
            409 -> "この投稿はすでに公開されています"
            else -> e.toUserMessage()
        }
        else -> e.toUserMessage()
    }

    companion object {
        fun factory(
            postRepository: PostRepository,
            authRepository: AuthRepository,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { ScheduledViewModel(postRepository, authRepository) }
        }
    }
}
