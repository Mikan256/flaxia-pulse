package io.github.mikan256.flaxiapulse.ui.timeline

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.mikan256.flaxiapulse.data.api.AttachmentInput
import io.github.mikan256.flaxiapulse.data.api.Post
import io.github.mikan256.flaxiapulse.data.api.PostPage
import io.github.mikan256.flaxiapulse.data.api.UploadFileSpec
import io.github.mikan256.flaxiapulse.data.api.toUserMessage
import io.github.mikan256.flaxiapulse.data.auth.AuthState
import io.github.mikan256.flaxiapulse.data.repository.AuthRepository
import io.github.mikan256.flaxiapulse.data.repository.PostRepository
import io.github.mikan256.flaxiapulse.util.BoundedReadResult
import io.github.mikan256.flaxiapulse.util.PostText
import io.github.mikan256.flaxiapulse.util.readBytesBounded
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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

data class PendingAttachment(
    val uri: String,
    val filename: String,
    val contentType: String,
    val kind: String,
    val sizeBytes: Long? = null,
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
    val composerAttachments: List<PendingAttachment> = emptyList(),
) {
    val isPosting: Boolean
        get() = composerSubmitting
}

class TimelineViewModel(
    private val postRepository: PostRepository,
    private val authRepository: AuthRepository,
    private val contentResolver: ContentResolver? = null,
) : ViewModel() {
    val authState: StateFlow<AuthState> = authRepository.authState

    private val _ui = MutableStateFlow(TimelineUiState())
    val uiState: StateFlow<TimelineUiState> = _ui.asStateFlow()

    private val pendingActions: MutableSet<String> = mutableSetOf()

    // Bumped whenever a feed refresh starts or its tab is left/reset so stale
    // responses (load-more or old tab) are ignored instead of overwriting state.
    private var globalGeneration = 0
    private var followingGeneration = 0

    private fun generationFor(tab: TimelineTab): Int = when (tab) {
        TimelineTab.GLOBAL -> globalGeneration
        TimelineTab.FOLLOWING -> followingGeneration
    }

    init {
        viewModelScope.launch {
            authRepository.authState.collect { auth ->
                val loggedIn = auth is AuthState.LoggedIn
                val wasLoggedIn = _ui.value.isLoggedIn
                _ui.update { it.copy(isLoggedIn = loggedIn) }
                if (loggedIn && !wasLoggedIn) {
                    followingGeneration++
                    _ui.update { it.copy(following = FeedPageState()) }
                    if (_ui.value.selectedTab == TimelineTab.FOLLOWING) {
                        loadFollowing()
                    }
                } else if (!loggedIn && wasLoggedIn) {
                    followingGeneration++
                    _ui.update { it.copy(following = FeedPageState()) }
                }
            }
        }
        loadGlobal()
    }

    fun selectTab(tab: TimelineTab) {
        val previousTab = _ui.value.selectedTab
        if (previousTab != tab) {
            // Invalidate in-flight requests for the tab being left and reset its
            // loading flags so a stale response cannot land after the switch.
            when (previousTab) {
                TimelineTab.GLOBAL -> globalGeneration++
                TimelineTab.FOLLOWING -> followingGeneration++
            }
            _ui.update { state ->
                state.copy(
                    selectedTab = tab,
                    global = if (previousTab == TimelineTab.GLOBAL) {
                        state.global.copy(isLoading = false, isRefreshing = false, isLoadingMore = false)
                    } else {
                        state.global
                    },
                    following = if (previousTab == TimelineTab.FOLLOWING) {
                        state.following.copy(isLoading = false, isRefreshing = false, isLoadingMore = false)
                    } else {
                        state.following
                    },
                )
            }
        }
        when (tab) {
            TimelineTab.FOLLOWING -> {
                if (_ui.value.isLoggedIn) {
                    val following = _ui.value.following
                    if (!following.loaded && !following.isLoading && !following.isRefreshing) {
                        loadFollowing()
                    }
                }
            }
            TimelineTab.GLOBAL -> {
                val global = _ui.value.global
                if (!global.loaded && !global.isLoading && !global.isRefreshing) {
                    loadGlobal()
                }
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
        val generation = ++globalGeneration
        val hasPosts = current.posts.isNotEmpty()
        _ui.update { state ->
            state.copy(
                global = state.global.copy(
                    isLoading = !hasPosts,
                    isRefreshing = hasPosts,
                    isLoadingMore = false,
                    error = null,
                    loadMoreError = null,
                ),
            )
        }
        viewModelScope.launch {
            try {
                val page = postRepository.getPosts(limit = PAGE_SIZE, cursor = null, following = false)
                if (generation != globalGeneration) return@launch
                _ui.update { state ->
                    state.copy(global = state.global.applyPage(page, reset = true))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (generation != globalGeneration) return@launch
                val message = e.toUserMessage()
                _ui.update { state ->
                    val keepPosts = state.global.posts.isNotEmpty()
                    state.copy(
                        global = state.global.copy(
                            isLoading = false,
                            isRefreshing = false,
                            isLoadingMore = false,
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
        val generation = ++followingGeneration
        val hasPosts = current.posts.isNotEmpty()
        _ui.update { state ->
            state.copy(
                following = state.following.copy(
                    isLoading = !hasPosts,
                    isRefreshing = hasPosts,
                    isLoadingMore = false,
                    error = null,
                    loadMoreError = null,
                ),
            )
        }
        viewModelScope.launch {
            try {
                val page = postRepository.getPosts(limit = PAGE_SIZE, cursor = null, following = true)
                if (generation != followingGeneration) return@launch
                _ui.update { state ->
                    state.copy(following = state.following.applyPage(page, reset = true))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (generation != followingGeneration) return@launch
                val message = e.toUserMessage()
                _ui.update { state ->
                    val keepPosts = state.following.posts.isNotEmpty()
                    state.copy(
                        following = state.following.copy(
                            isLoading = false,
                            isRefreshing = false,
                            isLoadingMore = false,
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
        val generation = generationFor(tab)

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
                if (generation != generationFor(tab)) return@launch
                _ui.update { state ->
                    state.updateFeed(tab) { it.applyPage(page, reset = false) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (generation != generationFor(tab)) return@launch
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

    fun toggleReaction(post: Post, emoji: String) {
        if (!requireLogin("リアクションするにはログインが必要です")) return
        val key = "reaction:${post.id}"
        if (!pendingActions.add(key)) return
        viewModelScope.launch {
            try {
                val response = postRepository.toggleReaction(post.id, emoji)
                updatePost(post.id) {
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
        val key = "poll:$postId"
        if (!pendingActions.add(key)) return
        viewModelScope.launch {
            try {
                val response = postRepository.votePoll(pollId, optionId)
                updatePost(postId) { post ->
                    val poll = post.poll
                    if (poll == null) {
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
                updatePost(postId) { response.post }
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
                removePost(postId)
                _ui.update { it.copy(message = "投稿を削除しました") }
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

    private fun updatePost(postId: String, transform: (Post) -> Post) {
        _ui.update { state ->
            state.copy(
                global = state.global.copy(posts = state.global.posts.map { if (it.id == postId) transform(it) else it }),
                following = state.following.copy(posts = state.following.posts.map { if (it.id == postId) transform(it) else it }),
            )
        }
    }

    private fun removePost(postId: String) {
        _ui.update { state ->
            state.copy(
                global = state.global.copy(posts = state.global.posts.filterNot { it.id == postId }),
                following = state.following.copy(posts = state.following.posts.filterNot { it.id == postId }),
            )
        }
    }

    fun onComposeClicked() {
        if (!_ui.value.isLoggedIn) {
            _ui.update { it.copy(message = "投稿するにはログインが必要です", navigateToAccount = true) }
        } else {
            _ui.update {
                it.copy(
                    composerOpen = true,
                    composerText = "",
                    composerAttachments = emptyList(),
                    composerError = null,
                )
            }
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

    fun addComposerFiles(uris: List<Uri>) {
        if (uris.isEmpty() || _ui.value.composerSubmitting) return
        val resolver = contentResolver
        if (resolver == null) {
            val error = "ファイルを読み込めませんでした"
            _ui.update { it.copy(composerError = error, message = error) }
            return
        }
        val updated = _ui.value.composerAttachments.toMutableList()
        var errorMessage: String? = null
        for (uri in uris) {
            val uriString = uri.toString()
            if (updated.any { it.uri == uriString }) continue
            if (updated.size >= MAX_ATTACHMENTS) {
                errorMessage = "添付は最大4件までです"
                break
            }
            val meta = queryOpenableMeta(resolver, uri)
            val mime = runCatching { resolver.getType(uri) }
                .getOrNull()
                ?.substringBefore(';')
                ?.trim()
                ?.lowercase()
                ?.takeIf { it.isNotEmpty() }
            val filename = meta.filename
            val kind = when {
                mime?.startsWith("image/") == true -> "image"
                mime?.startsWith("audio/") == true -> "audio"
                mime?.startsWith("video/") == true -> "video"
                mime == "application/pdf" || filename.endsWith(".pdf", ignoreCase = true) -> "document"
                else -> null
            }
            if (kind == null) {
                errorMessage = "画像・音声・動画・PDF のみ添付できます"
                continue
            }
            val size = meta.sizeBytes
            if (size != null && size > MAX_ATTACHMENT_BYTES) {
                errorMessage = "ファイルサイズが大きすぎます（最大25MB）"
                continue
            }
            val contentType = when {
                kind == "document" -> "application/pdf"
                mime != null -> mime
                else -> "application/octet-stream"
            }
            updated.add(
                PendingAttachment(
                    uri = uriString,
                    filename = filename,
                    contentType = contentType,
                    kind = kind,
                    sizeBytes = size,
                ),
            )
        }
        _ui.update { state ->
            state.copy(
                composerAttachments = updated,
                composerError = errorMessage,
                message = if (errorMessage != null) errorMessage else state.message,
            )
        }
    }

    fun removeComposerFile(uri: String) {
        _ui.update { state ->
            state.copy(
                composerAttachments = state.composerAttachments.filterNot { it.uri == uri },
                composerError = null,
            )
        }
    }

    fun submitPost() {
        val text = _ui.value.composerText
        val error = PostText.validationError(text)
        if (error != null) {
            _ui.update { it.copy(composerError = error) }
            return
        }
        if (_ui.value.composerSubmitting) return
        val files = _ui.value.composerAttachments
        _ui.update { it.copy(composerSubmitting = true, composerError = null) }
        viewModelScope.launch {
            try {
                if (files.isEmpty()) {
                    postRepository.createPost(text)
                } else {
                    val resolver = contentResolver ?: throw AttachmentReadException()
                    val prepared = postRepository.preparePostUpload(
                        files.map { UploadFileSpec(filename = it.filename, contentType = it.contentType) },
                    )
                    prepared.uploads.forEachIndexed { index, upload ->
                        val file = files.getOrNull(index) ?: throw AttachmentReadException()
                        // Read one attachment at a time, bounded to the size limit, then upload it.
                        val bytes = readBoundedAttachment(resolver, file)
                        postRepository.uploadBinary(upload.uploadUrl, bytes, file.contentType)
                    }
                    postRepository.commitPost(
                        postId = prepared.postId,
                        text = text,
                        attachments = prepared.uploads.map {
                            AttachmentInput(key = it.key, kind = it.kind)
                        },
                    )
                }
                _ui.update {
                    it.copy(
                        composerOpen = false,
                        composerText = "",
                        composerAttachments = emptyList(),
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
            } catch (e: AttachmentTooLargeException) {
                _ui.update { it.copy(composerError = "ファイルサイズが大きすぎます（最大25MB）") }
            } catch (e: AttachmentReadException) {
                _ui.update { it.copy(composerError = "ファイルを読み込めませんでした") }
            } catch (e: Exception) {
                _ui.update { it.copy(composerError = e.toUserMessage()) }
            } finally {
                _ui.update { state ->
                    if (state.composerSubmitting) state.copy(composerSubmitting = false) else state
                }
            }
        }
    }

    private suspend fun readBoundedAttachment(
        resolver: ContentResolver,
        file: PendingAttachment,
    ): ByteArray = withContext(Dispatchers.IO) {
        val result = runCatching {
            resolver.openInputStream(Uri.parse(file.uri))?.use {
                it.readBytesBounded(MAX_ATTACHMENT_BYTES.toInt())
            }
        }.getOrNull() ?: throw AttachmentReadException()
        when (result) {
            is BoundedReadResult.Success -> result.bytes
            BoundedReadResult.TooLarge -> throw AttachmentTooLargeException()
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
        const val MAX_ATTACHMENTS = 4
        const val MAX_ATTACHMENT_BYTES = 25L * 1024 * 1024

        fun factory(
            postRepository: PostRepository,
            authRepository: AuthRepository,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val application = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]
                TimelineViewModel(postRepository, authRepository, application?.contentResolver)
            }
        }
    }
}

private class AttachmentTooLargeException : Exception()

private class AttachmentReadException : Exception()

private data class OpenableMeta(
    val filename: String,
    val sizeBytes: Long?,
)

private fun queryOpenableMeta(resolver: ContentResolver, uri: Uri): OpenableMeta {
    var filename: String? = null
    var size: Long? = null
    runCatching {
        resolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
            null,
            null,
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIndex >= 0 && !cursor.isNull(nameIndex)) {
                    filename = cursor.getString(nameIndex)
                }
                val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) {
                    size = cursor.getLong(sizeIndex)
                }
            }
        }
    }
    return OpenableMeta(
        filename = filename?.takeIf { it.isNotBlank() } ?: "file",
        sizeBytes = size,
    )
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
