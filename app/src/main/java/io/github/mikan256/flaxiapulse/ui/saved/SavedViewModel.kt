package io.github.mikan256.flaxiapulse.ui.saved

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.mikan256.flaxiapulse.data.api.Post
import io.github.mikan256.flaxiapulse.data.api.SavedPostsPage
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

enum class SavedTab { BOOKMARKS, FRESH }

data class SavedUiState(
    val selectedTab: SavedTab = SavedTab.BOOKMARKS,
    val posts: List<Post> = emptyList(),
    val nextCursor: String? = null,
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val error: String? = null,
    val loadMoreError: String? = null,
    val endReached: Boolean = false,
    val loaded: Boolean = false,
    val message: String? = null,
    val isLoggedIn: Boolean = false,
)

class SavedViewModel(
    private val postRepository: PostRepository,
    private val authRepository: AuthRepository,
) : ViewModel() {
    val authState: StateFlow<AuthState> = authRepository.authState
    private val _ui = MutableStateFlow(SavedUiState())
    val uiState: StateFlow<SavedUiState> = _ui.asStateFlow()

    private val pendingActions: MutableSet<String> = mutableSetOf()

    init {
        viewModelScope.launch {
            authRepository.authState.collect { auth ->
                val loggedIn = auth is AuthState.LoggedIn
                val wasLoggedIn = _ui.value.isLoggedIn
                _ui.update { it.copy(isLoggedIn = loggedIn) }
                when {
                    loggedIn && !wasLoggedIn -> {
                        if (_ui.value.posts.isEmpty()) {
                            load()
                        }
                    }
                    !loggedIn && wasLoggedIn -> {
                        _ui.update {
                            it.copy(
                                posts = emptyList(),
                                nextCursor = null,
                                isLoading = false,
                                isRefreshing = false,
                                isLoadingMore = false,
                                error = null,
                                loadMoreError = null,
                                endReached = false,
                                loaded = false,
                            )
                        }
                    }
                }
            }
        }
    }

    fun selectTab(tab: SavedTab) {
        if (_ui.value.selectedTab == tab) return
        _ui.update {
            it.copy(
                selectedTab = tab,
                posts = emptyList(),
                nextCursor = null,
                isLoading = false,
                isRefreshing = false,
                isLoadingMore = false,
                error = null,
                loadMoreError = null,
                endReached = false,
                loaded = false,
            )
        }
        load()
    }

    fun load() {
        fetchPage(reset = true)
    }

    fun refresh() {
        fetchPage(reset = true)
    }

    fun loadMore() {
        fetchPage(reset = false)
    }

    private fun fetchPage(reset: Boolean) {
        val state = _ui.value
        if (!state.isLoggedIn) {
            _ui.update { it.copy(isLoggedIn = false) }
            return
        }
        if (reset) {
            if (state.isLoading || state.isRefreshing) return
        } else {
            if (state.nextCursor == null || state.endReached) return
            if (state.isLoading || state.isRefreshing || state.isLoadingMore) return
        }
        val tab = state.selectedTab
        val cursor = if (reset) null else state.nextCursor
        val hasPosts = state.posts.isNotEmpty()
        val showRefresh = state.loaded || hasPosts
        _ui.update {
            if (reset) {
                it.copy(
                    isLoading = !showRefresh,
                    isRefreshing = showRefresh,
                    error = null,
                    loadMoreError = null,
                )
            } else {
                it.copy(isLoadingMore = true, loadMoreError = null)
            }
        }
        viewModelScope.launch {
            try {
                val page: SavedPostsPage = when (tab) {
                    SavedTab.BOOKMARKS -> postRepository.getBookmarks(cursor = cursor, limit = PAGE_SIZE)
                    SavedTab.FRESH -> postRepository.getFreshs(cursor = cursor, limit = PAGE_SIZE)
                }
                _ui.update { current ->
                    if (!current.isLoggedIn || current.selectedTab != tab) return@update current
                    val nextCursor = page.nextCursor?.takeIf { it.isNotBlank() }
                    val nextPosts = if (reset) page.posts else current.posts + page.posts
                    current.copy(
                        posts = nextPosts.distinctBy { it.id },
                        nextCursor = nextCursor,
                        endReached = nextCursor == null,
                        isLoading = false,
                        isRefreshing = false,
                        isLoadingMore = false,
                        error = null,
                        loadMoreError = null,
                        loaded = true,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val message = e.toUserMessage()
                _ui.update { current ->
                    if (!current.isLoggedIn || current.selectedTab != tab) return@update current
                    when {
                        !reset -> current.copy(isLoadingMore = false, loadMoreError = message)
                        current.posts.isEmpty() -> current.copy(
                            isLoading = false,
                            isRefreshing = false,
                            error = message,
                        )
                        else -> current.copy(
                            isLoading = false,
                            isRefreshing = false,
                            error = null,
                            message = message,
                        )
                    }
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
                transformPost(postId) {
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
                transformPost(postId) {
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
                transformPost(postId) {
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

    fun toggleReaction(post: Post, emoji: String) {
        if (!requireLogin("リアクションするにはログインが必要です")) return
        val key = "reaction:${post.id}"
        if (!pendingActions.add(key)) return
        viewModelScope.launch {
            try {
                val response = postRepository.toggleReaction(post.id, emoji)
                transformPost(post.id) {
                    it.copy(reactions = response.reactions)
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

    fun votePoll(postId: String, pollId: String, optionId: String) {
        if (!requireLogin("投票するにはログインが必要です")) return
        val key = "poll:$pollId"
        if (!pendingActions.add(key)) return
        viewModelScope.launch {
            try {
                val response = postRepository.votePoll(pollId, optionId)
                transformPost(postId) { post ->
                    val poll = post.poll
                    if (poll == null || (poll.id.isNotBlank() && poll.id != pollId)) {
                        post
                    } else {
                        post.copy(
                            poll = poll.copy(
                                options = response.options,
                                userVote = response.userVote,
                            ),
                        )
                    }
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

    fun updatePost(postId: String, text: String) {
        if (!requireLogin("編集するにはログインが必要です")) return
        val validation = PostText.validationError(text)
        if (validation != null) {
            _ui.update { it.copy(message = validation) }
            return
        }
        val key = "edit:$postId"
        if (!pendingActions.add(key)) return
        viewModelScope.launch {
            try {
                val response = postRepository.updatePostText(postId, text)
                transformPost(postId) { _ -> response.post }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _ui.update { it.copy(message = e.toUserMessage()) }
            } finally {
                pendingActions.remove(key)
            }
        }
    }

    fun deletePost(postId: String) {
        if (!requireLogin("削除するにはログインが必要です")) return
        val key = "delete:$postId"
        if (!pendingActions.add(key)) return
        viewModelScope.launch {
            try {
                postRepository.deletePost(postId)
                _ui.update { state ->
                    state.copy(posts = state.posts.filterNot { it.id == postId })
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

    private fun requireLogin(message: String = "操作するにはログインが必要です"): Boolean {
        if (_ui.value.isLoggedIn) return true
        _ui.update { it.copy(message = message) }
        return false
    }

    private fun transformPost(postId: String, transform: (Post) -> Post) {
        _ui.update { state ->
            state.copy(posts = state.posts.map { if (it.id == postId) transform(it) else it })
        }
    }

    fun consumeMessage() {
        _ui.update { it.copy(message = null) }
    }

    companion object {
        private const val PAGE_SIZE = 20

        fun factory(
            postRepository: PostRepository,
            authRepository: AuthRepository,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { SavedViewModel(postRepository, authRepository) }
        }
    }
}
