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

enum class ProfileFollowListKind {
    FOLLOWING,
    FOLLOWERS,
}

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
    val isRefreshing: Boolean = false,
    val followListKind: ProfileFollowListKind? = null,
    val followListUsers: List<User> = emptyList(),
    val followListLoading: Boolean = false,
    val followListError: String? = null,
    val followListLoadingMore: Boolean = false,
    val followListLoadMoreError: String? = null,
    val followListHasMore: Boolean = false,
    val followListCursor: String? = null,
    val followListPendingUsernames: Set<String> = emptySet(),
    val followListActionError: String? = null,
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
    private var followListGeneration: Int = 0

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
            val user = try {
                userRepository.getUser(username).user
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _ui.update { it.copy(isLoading = false, isRefreshing = false, error = e.toUserMessage()) }
                return@launch
            }
            _ui.update {
                it.copy(
                    isLoading = false,
                    user = user,
                    isFollowing = user.isFollowing == true,
                    error = null,
                )
            }
            loadPosts(reset = true)
        }
    }

    fun refresh() {
        val state = _ui.value
        if (state.isRefreshing || state.isLoadingMore) return
        if (state.isLoading && state.user == null) return
        _ui.update { it.copy(isRefreshing = true, error = null) }
        viewModelScope.launch {
            try {
                val user = userRepository.getUser(username).user
                _ui.update {
                    it.copy(
                        user = user,
                        isFollowing = user.isFollowing == true,
                        error = null,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _ui.update { it.copy(isRefreshing = false, message = e.toUserMessage()) }
                return@launch
            }
            loadPosts(reset = true, clearRefreshing = true)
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

    private fun loadPosts(reset: Boolean, clearRefreshing: Boolean = false) {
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
                        isRefreshing = if (clearRefreshing) false else state.isRefreshing,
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
                        state.copy(
                            isPostsLoading = false,
                            isRefreshing = if (clearRefreshing) false else state.isRefreshing,
                            postsError = message,
                        )
                    } else {
                        state.copy(
                            isPostsLoading = false,
                            isLoadingMore = false,
                            isRefreshing = if (clearRefreshing) false else state.isRefreshing,
                            loadMoreError = message,
                        )
                    }
                }
            }
        }
    }

    fun loadMore() {
        val state = _ui.value
        if (state.isLoading || state.isPostsLoading || state.isLoadingMore || state.isRefreshing || state.endReached) return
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

    fun openFollowList(kind: ProfileFollowListKind) {
        startFollowList(kind)
    }

    fun refreshFollowList() {
        val kind = _ui.value.followListKind ?: return
        startFollowList(kind)
    }

    fun closeFollowList() {
        followListGeneration++
        _ui.update {
            it.copy(
                followListKind = null,
                followListUsers = emptyList(),
                followListLoading = false,
                followListError = null,
                followListLoadingMore = false,
                followListLoadMoreError = null,
                followListHasMore = false,
                followListCursor = null,
                followListPendingUsernames = emptySet(),
                followListActionError = null,
            )
        }
    }

    private fun startFollowList(kind: ProfileFollowListKind) {
        val targetUsername = _ui.value.user?.username?.takeIf { it.isNotBlank() } ?: username
        if (targetUsername.isBlank()) return
        followListGeneration++
        val generation = followListGeneration
        _ui.update {
            it.copy(
                followListKind = kind,
                followListUsers = emptyList(),
                followListLoading = true,
                followListError = null,
                followListLoadingMore = false,
                followListLoadMoreError = null,
                followListHasMore = false,
                followListCursor = null,
                followListPendingUsernames = emptySet(),
                followListActionError = null,
            )
        }
        viewModelScope.launch {
            fetchFollowListPage(
                targetUsername = targetUsername,
                kind = kind,
                cursor = null,
                reset = true,
                generation = generation,
            )
        }
    }

    private suspend fun fetchFollowListPage(
        targetUsername: String,
        kind: ProfileFollowListKind,
        cursor: String?,
        reset: Boolean,
        generation: Int,
    ) {
        try {
            val page = if (kind == ProfileFollowListKind.FOLLOWING) {
                userRepository.getFollowing(targetUsername, cursor = cursor, limit = FOLLOW_LIST_PAGE_SIZE)
            } else {
                userRepository.getFollowers(targetUsername, cursor = cursor, limit = FOLLOW_LIST_PAGE_SIZE)
            }
            if (followListGeneration != generation || _ui.value.followListKind != kind) return
            _ui.update { state ->
                val merged = if (reset) {
                    page.users.distinctBy { it.id.ifBlank { it.username } }
                } else {
                    (state.followListUsers + page.users).distinctBy { it.id.ifBlank { it.username } }
                }
                val nextCursor = page.nextCursor?.takeIf { it.isNotBlank() }
                state.copy(
                    followListUsers = merged,
                    followListCursor = nextCursor,
                    followListHasMore = page.hasMore && nextCursor != null,
                    followListLoading = false,
                    followListLoadingMore = false,
                    followListError = null,
                    followListLoadMoreError = null,
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (followListGeneration != generation || _ui.value.followListKind != kind) return
            val message = e.toUserMessage()
            _ui.update { state ->
                if (reset) {
                    state.copy(
                        followListLoading = false,
                        followListError = message,
                    )
                } else {
                    state.copy(
                        followListLoadingMore = false,
                        followListLoadMoreError = message,
                    )
                }
            }
        }
    }

    fun loadMoreFollowList() {
        val state = _ui.value
        val kind = state.followListKind ?: return
        if (state.followListLoading || state.followListLoadingMore || !state.followListHasMore) return
        val cursor = state.followListCursor?.takeIf { it.isNotBlank() } ?: return
        val targetUsername = state.user?.username?.takeIf { it.isNotBlank() } ?: username
        if (targetUsername.isBlank()) return
        val generation = followListGeneration
        _ui.update { it.copy(followListLoadingMore = true, followListLoadMoreError = null) }
        viewModelScope.launch {
            fetchFollowListPage(
                targetUsername = targetUsername,
                kind = kind,
                cursor = cursor,
                reset = false,
                generation = generation,
            )
        }
    }

    fun toggleFollowInList(targetUsername: String) {
        if (targetUsername.isBlank()) return
        val state = _ui.value
        if (state.currentUsername?.equals(targetUsername, ignoreCase = true) == true) return
        if (!state.isLoggedIn) {
            val loginMessage = "フォローするにはログインが必要です"
            _ui.update { it.copy(message = loginMessage, followListActionError = loginMessage) }
            return
        }
        if (state.followListPendingUsernames.contains(targetUsername)) return
        val item = state.followListUsers.firstOrNull { it.username.equals(targetUsername, ignoreCase = true) }
            ?: return
        val currentlyFollowing = item.isFollowing == true
        val generation = followListGeneration
        _ui.update {
            it.copy(
                followListPendingUsernames = it.followListPendingUsernames + targetUsername,
                followListActionError = null,
            )
        }
        viewModelScope.launch {
            try {
                val response = if (currentlyFollowing) {
                    userRepository.unfollow(targetUsername)
                } else {
                    userRepository.follow(targetUsername)
                }
                _ui.update { current ->
                    if (followListGeneration != generation) {
                        current
                    } else {
                        val viewingSelf = current.user != null &&
                            current.currentUsername?.equals(current.user.username, ignoreCase = true) == true
                        val updatedUser = when {
                            current.user == null -> null
                            current.user.username.equals(targetUsername, ignoreCase = true) -> current.user.copy(
                                isFollowing = response.following,
                                followersCount = response.followersCount,
                            )
                            viewingSelf && response.following != currentlyFollowing -> current.user.copy(
                                followingCount = (current.user.followingCount + if (response.following) 1 else -1)
                                    .coerceAtLeast(0),
                            )
                            else -> current.user
                        }
                        val targetIsProfile = updatedUser != null &&
                            updatedUser.username.equals(targetUsername, ignoreCase = true)
                        current.copy(
                            followListUsers = current.followListUsers.map { user ->
                                if (user.username.equals(targetUsername, ignoreCase = true)) {
                                    user.copy(
                                        isFollowing = response.following,
                                        followersCount = response.followersCount,
                                    )
                                } else {
                                    user
                                }
                            },
                            followListPendingUsernames = current.followListPendingUsernames - targetUsername,
                            followListActionError = null,
                            user = updatedUser,
                            isFollowing = if (targetIsProfile) response.following else current.isFollowing,
                            message = if (response.following) "フォローしました" else "フォローを解除しました",
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val errorMessage = e.toUserMessage()
                _ui.update { current ->
                    if (followListGeneration != generation) {
                        current
                    } else {
                        current.copy(
                            followListPendingUsernames = current.followListPendingUsernames - targetUsername,
                            followListActionError = errorMessage,
                            message = errorMessage,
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
        private const val FOLLOW_LIST_PAGE_SIZE = 20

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
