package io.github.mikan256.flaxiapulse.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.mikan256.flaxiapulse.data.api.Post
import io.github.mikan256.flaxiapulse.data.api.User
import io.github.mikan256.flaxiapulse.data.api.toUserMessage
import io.github.mikan256.flaxiapulse.data.auth.AuthState
import io.github.mikan256.flaxiapulse.data.repository.AuthRepository
import io.github.mikan256.flaxiapulse.data.repository.PostRepository
import io.github.mikan256.flaxiapulse.data.repository.UserRepository
import io.github.mikan256.flaxiapulse.util.PostText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ProfileUiState(
    val isLoading: Boolean = true,
    val user: User? = null,
    val error: String? = null,
    val isPostsLoading: Boolean = true,
    val posts: List<Post> = emptyList(),
    val nextCursor: String? = null,
    val endReached: Boolean = false,
    val isLoadingMore: Boolean = false,
    val loadMoreError: String? = null,
    val postsError: String? = null,
    val isFollowing: Boolean = false,
    val followSubmitting: Boolean = false,
    val isLoggedIn: Boolean = false,
    val currentUsername: String? = null,
    val message: String? = null,
)

class ProfileViewModel(
    private val userRepository: UserRepository,
    private val postRepository: PostRepository,
    private val authRepository: AuthRepository,
    private val username: String,
) : ViewModel() {
    private val _ui = MutableStateFlow(ProfileUiState())
    val uiState: StateFlow<ProfileUiState> = _ui.asStateFlow()

    private val pendingActions: MutableSet<String> = mutableSetOf()

    init {
        viewModelScope.launch {
            authRepository.authState.collect { auth ->
                val loggedIn = auth is AuthState.LoggedIn
                val currentUsername = (auth as? AuthState.LoggedIn)?.user?.username
                val wasLoggedIn = _ui.value.isLoggedIn
                _ui.update { it.copy(isLoggedIn = loggedIn, currentUsername = currentUsername) }
                if (loggedIn != wasLoggedIn && !_ui.value.isLoading && _ui.value.user != null) {
                    reloadUser()
                }
            }
        }
        load()
    }

    fun load() {
        if (_ui.value.isLoading && _ui.value.user != null) return
        _ui.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            try {
                val user = userRepository.getUser(username).user
                _ui.update {
                    it.copy(
                        isLoading = false,
                        user = user,
                        isFollowing = user.isFollowing == true,
                        error = null,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _ui.update { it.copy(isLoading = false, error = e.toUserMessage()) }
                return@launch
            }
            loadPosts(reset = true)
        }
    }

    private fun reloadUser() {
        viewModelScope.launch {
            try {
                val user = userRepository.getUser(username).user
                _ui.update { it.copy(user = user, isFollowing = user.isFollowing == true) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Keep the currently displayed profile data.
            }
        }
    }

    private fun loadPosts(reset: Boolean) {
        if (reset) {
            _ui.update { it.copy(isPostsLoading = true, postsError = null) }
        } else {
            val state = _ui.value
            if (state.isPostsLoading || state.isLoadingMore || state.endReached || state.nextCursor == null) return
        }
        val requestCursor = if (reset) null else _ui.value.nextCursor
        viewModelScope.launch {
            try {
                val page = postRepository.getPosts(limit = PAGE_SIZE, cursor = requestCursor, username = username)
                _ui.update { state ->
                    val merged = if (reset) {
                        page.posts.distinctBy { it.id }
                    } else {
                        (state.posts + page.posts).distinctBy { it.id }
                    }
                    val cursor = page.nextCursor?.takeIf { it.isNotBlank() }
                    state.copy(
                        posts = merged,
                        nextCursor = cursor,
                        endReached = cursor == null,
                        isPostsLoading = false,
                        isLoadingMore = false,
                        postsError = null,
                        loadMoreError = null,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val message = e.toUserMessage()
                _ui.update { state ->
                    if (reset && state.posts.isEmpty()) {
                        state.copy(isPostsLoading = false, postsError = message)
                    } else {
                        state.copy(isPostsLoading = false, isLoadingMore = false, loadMoreError = message)
                    }
                }
            }
        }
    }

    fun loadMore() {
        val state = _ui.value
        if (state.isLoading || state.isPostsLoading || state.isLoadingMore || state.endReached) return
        if (state.nextCursor == null || state.posts.isEmpty()) return
        _ui.update { it.copy(isLoadingMore = true, loadMoreError = null) }
        loadPosts(reset = false)
    }

    fun retryPosts() {
        if (_ui.value.posts.isEmpty()) {
            loadPosts(reset = true)
        } else {
            loadMore()
        }
    }

    fun toggleFollow() {
        if (!_ui.value.isLoggedIn) {
            _ui.update { it.copy(message = "フォローするにはログインが必要です") }
            return
        }
        val user = _ui.value.user ?: return
        if (_ui.value.followSubmitting) return
        val targetUsername = user.username.ifBlank { username }
        val currentlyFollowing = _ui.value.isFollowing
        _ui.update { it.copy(followSubmitting = true) }
        viewModelScope.launch {
            try {
                val response = if (currentlyFollowing) {
                    userRepository.unfollow(targetUsername)
                } else {
                    userRepository.follow(targetUsername)
                }
                _ui.update { state ->
                    state.copy(
                        isFollowing = response.following,
                        followSubmitting = false,
                        user = state.user?.copy(
                            isFollowing = response.following,
                            followersCount = response.followersCount,
                            followingCount = response.followingCount,
                        ),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _ui.update { it.copy(followSubmitting = false, message = e.toUserMessage()) }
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
                updatePostItem(postId) {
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
                updatePostItem(postId) {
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
                updatePostItem(postId) {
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
                updatePostItem(post.id) { it.copy(reactions = response.reactions) }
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
        val key = "poll:$postId"
        if (!pendingActions.add(key)) return
        viewModelScope.launch {
            try {
                val response = postRepository.votePoll(pollId, optionId)
                updatePostItem(postId) { post ->
                    post.copy(
                        poll = post.poll?.copy(
                            options = response.options,
                            userVote = response.userVote,
                        ),
                    )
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
        val validationError = PostText.validationError(text)
        if (validationError != null) {
            _ui.update { it.copy(message = validationError) }
            return
        }
        val key = "edit:$postId"
        if (!pendingActions.add(key)) return
        viewModelScope.launch {
            try {
                val response = postRepository.updatePostText(postId, text)
                updatePostItem(postId) { response.post }
                _ui.update { it.copy(message = "投稿を更新しました") }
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
        val key = "delete:$postId"
        if (!pendingActions.add(key)) return
        viewModelScope.launch {
            try {
                postRepository.deletePost(postId)
                _ui.update { state ->
                    state.copy(
                        posts = state.posts.filterNot { it.id == postId },
                        message = "投稿を削除しました",
                    )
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

    private fun updatePostItem(postId: String, transform: (Post) -> Post) {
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
            userRepository: UserRepository,
            postRepository: PostRepository,
            authRepository: AuthRepository,
            username: String,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { ProfileViewModel(userRepository, postRepository, authRepository, username) }
        }
    }
}
