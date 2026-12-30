package io.github.mikan256.flaxiapulse.ui.timeline

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.mikan256.flaxiapulse.data.api.Post
import io.github.mikan256.flaxiapulse.data.api.PostPage
import io.github.mikan256.flaxiapulse.data.api.toUserMessage
import io.github.mikan256.flaxiapulse.data.auth.AuthState
import io.github.mikan256.flaxiapulse.data.repository.AuthRepository
import io.github.mikan256.flaxiapulse.data.repository.PostRepository
import io.github.mikan256.flaxiapulse.util.PostText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class TimelineTab { GLOBAL, FOLLOWING }

data class FeedPageState(
    val posts: List<Post> = emptyList(),
    val nextCursor: String? = null,
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val error: String? = null,
    val loadMoreError: String? = null,
    val endReached: Boolean = false,
    val loaded: Boolean = false,
)

data class TimelineUiState(
    val selectedTab: TimelineTab = TimelineTab.GLOBAL,
    val global: FeedPageState = FeedPageState(),
    val following: FeedPageState = FeedPageState(),
    val isLoggedIn: Boolean = false,
    val message: String? = null,
    val navigateToAccount: Boolean = false,
    val composerOpen: Boolean = false,
    val composerText: String = "",
    val composerSubmitting: Boolean = false,
    val composerError: String? = null,
)

class TimelineViewModel(
    private val postRepository: PostRepository,
    private val authRepository: AuthRepository,
) : ViewModel() {
    private val _ui = MutableStateFlow(TimelineUiState())
    val uiState: StateFlow<TimelineUiState> = _ui.asStateFlow()

    private val pendingActions: MutableSet<String> = mutableSetOf()

    init {
        viewModelScope.launch {
            authRepository.authState.collect { auth ->
                val loggedIn = auth is AuthState.LoggedIn
                val wasLoggedIn = _ui.value.isLoggedIn
                _ui.update { it.copy(isLoggedIn = loggedIn) }
                if (loggedIn && !wasLoggedIn) {
                    _ui.update { it.copy(following = FeedPageState()) }
                    if (_ui.value.selectedTab == TimelineTab.FOLLOWING) {
                        loadFollowing()
                    }
                } else if (!loggedIn && wasLoggedIn) {
                    _ui.update { it.copy(following = FeedPageState()) }
                }
            }
        }
        loadGlobal()
    }

    fun selectTab(tab: TimelineTab) {
        _ui.update { it.copy(selectedTab = tab) }
        if (tab == TimelineTab.FOLLOWING && _ui.value.isLoggedIn) {
            val following = _ui.value.following
            if (!following.loaded && !following.isLoading && !following.isRefreshing) {
                loadFollowing()
            }
        }
    }

    fun refresh() {
        when (_ui.value.selectedTab) {
            TimelineTab.GLOBAL -> loadGlobal()
            TimelineTab.FOLLOWING -> {
                if (_ui.value.isLoggedIn) {
                    loadFollowing()
                } else {
                    _ui.update { it.copy(message = "フォロー中のタイムラインを見るにはログインが必要です") }
                }
            }
        }
    }

    private fun loadGlobal() {
        val current = _ui.value.global
        if (current.isLoading || current.isRefreshing) return
        val hasPosts = current.posts.isNotEmpty()
        _ui.update { state ->
            state.copy(
                global = state.global.copy(
                    isLoading = !hasPosts,
                    isRefreshing = hasPosts,
                    error = null,
                    loadMoreError = null,
                ),
            )
        }
        viewModelScope.launch {
            try {
                val page = postRepository.getPosts(limit = PAGE_SIZE, cursor = null, following = false)
                _ui.update { state ->
                    state.copy(global = state.global.applyPage(page, reset = true))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val message = e.toUserMessage()
                _ui.update { state ->
                    val keepPosts = state.global.posts.isNotEmpty()
                    state.copy(
                        global = state.global.copy(
                            isLoading = false,
                            isRefreshing = false,
                            error = if (keepPosts) null else message,
                        ),
                        message = if (keepPosts) message else state.message,
                    )
                }
            }
        }
    }

    private fun loadFollowing() {
        val current = _ui.value.following
        if (current.isLoading || current.isRefreshing) return
        val hasPosts = current.posts.isNotEmpty()
        _ui.update { state ->
            state.copy(
                following = state.following.copy(
                    isLoading = !hasPosts,
                    isRefreshing = hasPosts,
                    error = null,
                    loadMoreError = null,
                ),
            )
        }
        viewModelScope.launch {
            try {
                val page = postRepository.getPosts(limit = PAGE_SIZE, cursor = null, following = true)
                _ui.update { state ->
                    state.copy(following = state.following.applyPage(page, reset = true))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val message = e.toUserMessage()
                _ui.update { state ->
                    val keepPosts = state.following.posts.isNotEmpty()
                    state.copy(
                        following = state.following.copy(
                            isLoading = false,
                            isRefreshing = false,
                            error = if (keepPosts) null else message,
                        ),
                        message = if (keepPosts) message else state.message,
                    )
                }
            }
        }
    }

    fun loadMore() {
        val tab = _ui.value.selectedTab
        if (tab == TimelineTab.FOLLOWING && !_ui.value.isLoggedIn) return
        val feed = if (tab == TimelineTab.GLOBAL) _ui.value.global else _ui.value.following
        val cursor = feed.nextCursor ?: return
        if (feed.isLoading || feed.isRefreshing || feed.isLoadingMore || feed.endReached) return

        _ui.update { state ->
            state.updateFeed(tab) { it.copy(isLoadingMore = true, loadMoreError = null) }
        }
        viewModelScope.launch {
            try {
                val page = postRepository.getPosts(
                    limit = PAGE_SIZE,
                    cursor = cursor,
                    following = tab == TimelineTab.FOLLOWING,
                )
                _ui.update { state ->
                    state.updateFeed(tab) { it.applyPage(page, reset = false) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val message = e.toUserMessage()
                _ui.update { state ->
                    state.updateFeed(tab) { it.copy(isLoadingMore = false, loadMoreError = message) }
                }
            }
        }
    }

    fun toggleFresh(postId: String) {
        if (!requireLogin()) return
        val key = "fresh:$postId"
        if (!pendingActions.add(key)) return
        viewModelScope.launch {
            try {
                val response = postRepository.toggleFresh(postId)
                updatePost(postId) {
                    it.copy(isFreshed = response.isFreshed, freshCount = response.freshCount)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _ui.update { it.copy(message = e.toUserMessage()) }
            } finally {
                pendingActions.remove(key)
            }
        }
    }

    fun toggleReload(postId: String) {
        if (!requireLogin()) return
        val key = "reload:$postId"
        if (!pendingActions.add(key)) return
        viewModelScope.launch {
            try {
                val response = postRepository.toggleReload(postId)
                updatePost(postId) {
                    it.copy(isReloaded = response.isReloaded, reloadCount = response.reloadCount)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _ui.update { it.copy(message = e.toUserMessage()) }
            } finally {
                pendingActions.remove(key)
            }
        }
    }

    fun toggleBookmark(postId: String) {
        if (!requireLogin()) return
        val key = "bookmark:$postId"
        if (!pendingActions.add(key)) return
        viewModelScope.launch {
            try {
                val response = postRepository.toggleBookmark(postId)
                updatePost(postId) {
                    it.copy(isBookmarked = response.isBookmarked, bookmarkCount = response.bookmarkCount)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _ui.update { it.copy(message = e.toUserMessage()) }
            } finally {
                pendingActions.remove(key)
            }
        }
    }

    private fun requireLogin(): Boolean {
        if (_ui.value.isLoggedIn) return true
        _ui.update { it.copy(message = "操作するにはログインが必要です") }
        return false
    }

    private fun updatePost(postId: String, transform: (Post) -> Post) {
        _ui.update { state ->
            state.copy(
                global = state.global.copy(posts = state.global.posts.map { if (it.id == postId) transform(it) else it }),
                following = state.following.copy(posts = state.following.posts.map { if (it.id == postId) transform(it) else it }),
            )
        }
    }

    fun onComposeClicked() {
        if (!_ui.value.isLoggedIn) {
            _ui.update { it.copy(message = "投稿するにはログインが必要です", navigateToAccount = true) }
        } else {
            _ui.update { it.copy(composerOpen = true, composerText = "", composerError = null) }
        }
    }

    fun closeComposer() {
        if (!_ui.value.composerSubmitting) {
            _ui.update { it.copy(composerOpen = false, composerError = null) }
        }
    }

    fun onComposerTextChange(text: String) {
        _ui.update { it.copy(composerText = text, composerError = null) }
    }

    fun submitPost() {
        val text = _ui.value.composerText
        val error = PostText.validationError(text)
        if (error != null) {
            _ui.update { it.copy(composerError = error) }
            return
        }
        if (_ui.value.composerSubmitting) return
        _ui.update { it.copy(composerSubmitting = true, composerError = null) }
        viewModelScope.launch {
            try {
                postRepository.createPost(text)
                _ui.update {
                    it.copy(
                        composerOpen = false,
                        composerText = "",
                        composerSubmitting = false,
                        composerError = null,
                        message = "投稿しました",
                    )
                }
                when (_ui.value.selectedTab) {
                    TimelineTab.GLOBAL -> loadGlobal()
                    TimelineTab.FOLLOWING -> loadFollowing()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _ui.update { it.copy(composerSubmitting = false, composerError = e.toUserMessage()) }
            }
        }
    }

    fun consumeMessage() {
        _ui.update { it.copy(message = null) }
    }

    fun consumeNavigateToAccount() {
        _ui.update { it.copy(navigateToAccount = false) }
    }

    companion object {
        private const val PAGE_SIZE = 20

        fun factory(
            postRepository: PostRepository,
            authRepository: AuthRepository,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { TimelineViewModel(postRepository, authRepository) }
        }
    }
}

private fun FeedPageState.applyPage(page: PostPage, reset: Boolean): FeedPageState {
    val cursor = page.nextCursor?.takeIf { it.isNotBlank() }
    val next = if (reset) page.posts else (posts + page.posts)
    val merged = next.distinctBy { it.id }
    return copy(
        posts = merged,
        nextCursor = cursor,
        endReached = cursor == null,
        isLoading = false,
        isRefreshing = false,
        isLoadingMore = false,
        error = null,
        loadMoreError = null,
        loaded = true,
    )
}

private fun TimelineUiState.updateFeed(
    tab: TimelineTab,
    transform: (FeedPageState) -> FeedPageState,
): TimelineUiState = when (tab) {
    TimelineTab.GLOBAL -> copy(global = transform(global))
    TimelineTab.FOLLOWING -> copy(following = transform(following))
}
