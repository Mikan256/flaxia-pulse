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
import io.github.mikan256.flaxiapulse.data.repository.UploadReadException
import io.github.mikan256.flaxiapulse.data.repository.UploadTooLargeException
import io.github.mikan256.flaxiapulse.util.PostText
import io.github.mikan256.flaxiapulse.util.ScheduledTimeResult
import io.github.mikan256.flaxiapulse.util.UploadLimits
import io.github.mikan256.flaxiapulse.util.formatLocalDateTimeForSchedule
import io.github.mikan256.flaxiapulse.util.validateScheduledAt
import java.io.File
import java.io.IOException
import java.time.LocalDateTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal fun sortScheduledPosts(posts: List<Post>): List<Post> =
    posts.sortedWith(
        compareBy<Post> { it.scheduledAt.isNullOrBlank() }
            .thenBy { it.scheduledAt.orEmpty() },
    )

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
    val pendingEditIds: Set<String> = emptySet(),
    val rescheduleError: String? = null,
    val rescheduledPostId: String? = null,
) {
    val pendingIds: Set<String>
        get() = pendingPublishIds + pendingDeleteIds + pendingEditIds
}

class ScheduledViewModel(
    private val postRepository: PostRepository,
    private val authRepository: AuthRepository,
    private val cacheDir: File? = null,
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
                                    pendingEditIds = emptySet(),
                                    rescheduleError = null,
                                    rescheduledPostId = null,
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
                                pendingEditIds = emptySet(),
                                rescheduleError = null,
                                rescheduledPostId = null,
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
        val showRefresh = state.loaded || hasPosts
        _ui.update {
            it.copy(
                isLoading = !showRefresh,
                isRefreshing = showRefresh,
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
                        posts = sortScheduledPosts(response.posts),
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

    /**
     * Edits a scheduled post by creating a new scheduled post with the updated text/datetime
     * (re-uploading any attachments) and deleting the old one, since the server has no
     * edit/reschedule endpoint for scheduled posts.
     */
    fun reschedulePost(post: Post, newText: String, newLocalDateTime: LocalDateTime) {
        if (post.id in _ui.value.pendingIds) return
        val user = (authRepository.authState.value as? AuthState.LoggedIn)?.user
        if (user == null || !_ui.value.isLoggedIn) {
            _ui.update { it.copy(rescheduleError = RESCHEDULE_LOGIN_REQUIRED) }
            return
        }
        if (post.status != null && !post.status.equals("scheduled", ignoreCase = true)) {
            _ui.update { it.copy(rescheduleError = RESCHEDULE_NOT_SCHEDULED) }
            return
        }
        val textError = PostText.validationError(newText)
        if (textError != null) {
            _ui.update { it.copy(rescheduleError = textError) }
            return
        }
        val formatted = formatLocalDateTimeForSchedule(newLocalDateTime)
        val normalizedScheduledAt = when (val result = validateScheduledAt(formatted)) {
            is ScheduledTimeResult.Valid -> result.isoUtc
            is ScheduledTimeResult.Invalid -> {
                _ui.update { it.copy(rescheduleError = result.message) }
                return
            }
        }
        val username = user.username
        val limits = UploadLimits.forUser(user)
        val rootDir = cacheDir
        if (rootDir == null) {
            _ui.update { it.copy(rescheduleError = RESCHEDULE_GENERIC_ERROR) }
            return
        }
        val safeId = post.id.replace(Regex("[^A-Za-z0-9_-]"), "_").take(64)
        val tempDir = File(rootDir, "reschedule_${safeId}_${System.currentTimeMillis()}")
        if (post.attachments.isNotEmpty() && !tempDir.exists() && !tempDir.mkdirs() && !tempDir.exists()) {
            _ui.update { it.copy(rescheduleError = RESCHEDULE_GENERIC_ERROR) }
            return
        }
        _ui.update {
            it.copy(
                pendingEditIds = it.pendingEditIds + post.id,
                rescheduleError = null,
                rescheduledPostId = null,
            )
        }
        val generation = fetchGeneration
        val maxFileMb = limits.maxFileBytes / MB
        viewModelScope.launch {
            var resyncNeeded = false
            var resyncAfterSuccess = false
            try {
                val response = postRepository.rescheduleScheduledPost(
                    oldPost = post,
                    newText = newText,
                    newScheduledAt = normalizedScheduledAt,
                    workDir = tempDir,
                    maxFileBytes = limits.maxFileBytes,
                )
                if (isCurrentAccount(username)) {
                    val sameGeneration = generation == fetchGeneration
                    fetchGeneration++
                    val newPost = response.post
                    _ui.update { current ->
                        if (!isCurrentAccount(username)) return@update current
                        val updatedPosts = if (sameGeneration) {
                            val hasOld = current.posts.any { it.id == post.id }
                            if (hasOld) {
                                current.posts.map { existing ->
                                    if (existing.id == post.id) newPost else existing
                                }
                            } else {
                                current.posts + newPost
                            }
                        } else {
                            current.posts
                        }
                        current.copy(
                            posts = sortScheduledPosts(updatedPosts),
                            isLoading = false,
                            isRefreshing = false,
                            rescheduleError = null,
                            rescheduledPostId = post.id,
                            message = "予約投稿を更新しました",
                        )
                    }
                    resyncAfterSuccess = !sameGeneration
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: UploadTooLargeException) {
                resyncNeeded = true
                if (isCurrentAccount(username)) {
                    _ui.update {
                        it.copy(rescheduleError = "ファイルサイズが大きすぎます（最大${maxFileMb}MB）")
                    }
                }
            } catch (e: UploadReadException) {
                resyncNeeded = true
                if (isCurrentAccount(username)) {
                    _ui.update { it.copy(rescheduleError = RESCHEDULE_READ_ERROR) }
                }
            } catch (e: ApiException) {
                resyncNeeded = true
                if (isCurrentAccount(username)) {
                    _ui.update { it.copy(rescheduleError = rescheduleErrorMessage(e)) }
                }
            } catch (e: IOException) {
                resyncNeeded = true
                if (isCurrentAccount(username)) {
                    _ui.update { it.copy(rescheduleError = RESCHEDULE_NETWORK_ERROR) }
                }
            } catch (e: Exception) {
                resyncNeeded = true
                if (isCurrentAccount(username)) {
                    _ui.update { it.copy(rescheduleError = RESCHEDULE_GENERIC_ERROR) }
                }
            } finally {
                _ui.update { it.copy(pendingEditIds = it.pendingEditIds - post.id) }
            }
            if ((resyncAfterSuccess || resyncNeeded) && isCurrentAccount(username)) {
                fetchScheduled()
            }
        }
    }

    fun clearRescheduleError() {
        _ui.update { it.copy(rescheduleError = null) }
    }

    fun consumeRescheduledPostId() {
        _ui.update { it.copy(rescheduledPostId = null) }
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

    private fun rescheduleErrorMessage(e: ApiException): String {
        if (e.errorCode == "old_not_scheduled") return RESCHEDULE_OLD_NOT_SCHEDULED
        return when (e.status) {
            400 -> e.message
                ?.takeIf { it.isNotBlank() && !it.startsWith("エラーが発生しました") }
                ?: RESCHEDULE_GENERIC_ERROR
            401 -> RESCHEDULE_LOGIN_REQUIRED
            403 -> "この操作を行う権限がありません"
            404 -> "予約投稿が見つかりませんでした"
            409 -> "この投稿はすでに公開されています"
            429 -> "リクエストが多すぎます。しばらく待ってからお試しください"
            else -> e.toUserMessage()
        }
    }

    companion object {
        private const val MB = 1024L * 1024L
        private const val RESCHEDULE_LOGIN_REQUIRED = "ログインが必要です"
        private const val RESCHEDULE_NOT_SCHEDULED = "この投稿は予約投稿ではないため編集できません"
        private const val RESCHEDULE_OLD_NOT_SCHEDULED = "予約投稿は既に公開または削除されています"
        private const val RESCHEDULE_GENERIC_ERROR = "予約投稿を更新できませんでした"
        private const val RESCHEDULE_NETWORK_ERROR =
            "ネットワークエラーが発生しました。接続を確認してください"
        private const val RESCHEDULE_READ_ERROR = "添付ファイルを読み込めませんでした"

        fun factory(
            postRepository: PostRepository,
            authRepository: AuthRepository,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val application = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]
                ScheduledViewModel(postRepository, authRepository, application?.cacheDir)
            }
        }
    }
}
