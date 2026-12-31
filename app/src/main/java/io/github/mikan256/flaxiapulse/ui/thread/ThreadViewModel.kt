package io.github.mikan256.flaxiapulse.ui.thread

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.mikan256.flaxiapulse.data.api.ApiException
import io.github.mikan256.flaxiapulse.data.api.MediaAnchor
import io.github.mikan256.flaxiapulse.data.api.MediaComment
import io.github.mikan256.flaxiapulse.data.api.Post
import io.github.mikan256.flaxiapulse.data.api.toUserMessage
import io.github.mikan256.flaxiapulse.data.auth.AuthState
import io.github.mikan256.flaxiapulse.data.repository.AuthRepository
import io.github.mikan256.flaxiapulse.data.repository.MediaUploader
import io.github.mikan256.flaxiapulse.data.repository.PostRepository
import io.github.mikan256.flaxiapulse.data.repository.UploadReadException
import io.github.mikan256.flaxiapulse.data.repository.UploadTooLargeException
import io.github.mikan256.flaxiapulse.util.MediaAnchorFormat
import io.github.mikan256.flaxiapulse.util.PostText
import io.github.mikan256.flaxiapulse.util.UploadLimits
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

data class PendingAttachment(
    val uri: String,
    val filename: String,
    val contentType: String,
    val kind: String,
    val sizeBytes: Long? = null,
)

data class VideoCommentsUiState(
    val isOpen: Boolean = false,
    val selectedKey: String? = null,
    val comments: List<MediaComment> = emptyList(),
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val loadError: String? = null,
    val text: String = "",
    val timeInput: String = "",
    val position: String = MediaAnchorFormat.POSITION_DANMAKU,
    val color: String? = null,
    val timeError: String? = null,
    val composeError: String? = null,
    val isSending: Boolean = false,
)

data class ThreadUiState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val root: Post? = null,
    val replies: List<Post> = emptyList(),
    val error: String? = null,
    val isLoggedIn: Boolean = false,
    val replyText: String = "",
    val replyAttachment: PendingAttachment? = null,
    val isSending: Boolean = false,
    val replyError: String? = null,
    val message: String? = null,
    val deletedPostId: String? = null,
    val videoComments: VideoCommentsUiState = VideoCommentsUiState(),
)

class ThreadViewModel(
    private val postRepository: PostRepository,
    private val authRepository: AuthRepository,
    private val postId: String,
    private val contentResolver: ContentResolver? = null,
) : ViewModel() {
    private val _ui = MutableStateFlow(ThreadUiState())
    val uiState: StateFlow<ThreadUiState> = _ui.asStateFlow()
    val authState: StateFlow<AuthState> = authRepository.authState

    private val pendingActions: MutableSet<String> = mutableSetOf()
    private var videoCommentsGeneration: Long = 0L
    private var loadInFlight: Boolean = false

    init {
        viewModelScope.launch {
            authRepository.authState.collect { auth ->
                _ui.update { it.copy(isLoggedIn = auth is AuthState.LoggedIn) }
            }
        }
        load()
    }

    fun load() {
        if (loadInFlight) return
        loadInFlight = true
        _ui.update { it.copy(isLoading = true, isRefreshing = false, error = null) }
        fetchThread()
    }

    fun refresh() {
        val state = _ui.value
        if (state.root == null) {
            load()
            return
        }
        if (loadInFlight) return
        loadInFlight = true
        _ui.update { it.copy(isRefreshing = true, error = null) }
        fetchThread()
    }

    private fun fetchThread() {
        viewModelScope.launch {
            try {
                val response = postRepository.getThread(postId)
                _ui.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        root = response.root,
                        replies = response.replies.distinctBy { reply -> reply.id },
                        error = null,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val message = e.toUserMessage()
                _ui.update { current ->
                    if (current.root == null) {
                        current.copy(isLoading = false, isRefreshing = false, error = message)
                    } else {
                        current.copy(isLoading = false, isRefreshing = false, message = message)
                    }
                }
            } finally {
                loadInFlight = false
            }
        }
    }

    fun onReplyTextChange(text: String) {
        _ui.update { it.copy(replyText = text, replyError = null) }
    }

    fun addReplyAttachment(uri: Uri) {
        val resolver = contentResolver
        if (resolver == null) {
            _ui.update { it.copy(message = MESSAGE_ATTACHMENT_READ_FAILED) }
            return
        }
        viewModelScope.launch {
            try {
                val attachment = withContext(Dispatchers.IO) { readAttachment(resolver, uri) }
                if (attachment == null) {
                    _ui.update { it.copy(message = MESSAGE_ATTACHMENT_INVALID_KIND) }
                    return@launch
                }
                if (attachment.sizeBytes != null) {
                    val limits = uploadLimits()
                    if (attachment.sizeBytes > limits.maxFileBytes) {
                        _ui.update { it.copy(message = tooLargeMessage(limits.maxFileBytes)) }
                        return@launch
                    }
                }
                _ui.update { it.copy(replyAttachment = attachment) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _ui.update { it.copy(message = e.toUserMessage()) }
            }
        }
    }

    fun removeReplyAttachment() {
        if (_ui.value.isSending) return
        _ui.update { it.copy(replyAttachment = null) }
    }

    fun sendReply() {
        val state = _ui.value
        val text = state.replyText
        val validation = PostText.validationError(text)
        if (validation != null) {
            _ui.update { it.copy(replyError = validation) }
            return
        }
        if (state.isSending) return
        if (!state.isLoggedIn) {
            _ui.update { it.copy(message = "返信するにはログインが必要です") }
            return
        }
        val attachment = state.replyAttachment
        _ui.update { it.copy(isSending = true, replyError = null) }
        viewModelScope.launch {
            try {
                val response = if (attachment == null) {
                    postRepository.createReply(
                        postId = postId,
                        replyId = UUID.randomUUID().toString(),
                        text = text,
                        hashtags = PostText.extractHashtags(text),
                    )
                } else {
                    val limits = uploadLimits()
                    val sizeBytes = attachment.sizeBytes
                    if (sizeBytes != null && sizeBytes > limits.maxFileBytes) {
                        _ui.update { it.copy(replyError = tooLargeMessage(limits.maxFileBytes)) }
                        return@launch
                    }
                    val resolver = contentResolver
                    if (resolver == null) {
                        _ui.update { it.copy(replyError = MESSAGE_ATTACHMENT_READ_FAILED) }
                        return@launch
                    }
                    val prepare = postRepository.prepareReplyUpload(
                        postId = postId,
                        filename = attachment.filename,
                        contentType = attachment.contentType,
                    )
                    MediaUploader(postRepository).upload(
                        uploadUrl = prepare.gifUploadUrl,
                        contentType = attachment.contentType,
                        declaredSize = sizeBytes,
                        maxFileBytes = limits.maxFileBytes,
                    ) {
                        resolver.openInputStream(Uri.parse(attachment.uri))
                    }
                    postRepository.createReply(
                        postId = postId,
                        replyId = prepare.replyId,
                        text = text,
                        hashtags = PostText.extractHashtags(text),
                        gifKey = prepare.gifKey,
                    )
                }
                val reply = response.reply
                val added = reply.id.isNotBlank()
                _ui.update { current ->
                    current.copy(
                        root = if (added) {
                            current.root?.let { it.copy(replyCount = it.replyCount + 1) }
                        } else {
                            current.root
                        },
                        replies = if (added) {
                            (current.replies + reply).distinctBy { it.id }
                        } else {
                            current.replies
                        },
                        replyText = "",
                        replyAttachment = null,
                        replyError = null,
                        message = "返信しました",
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: UploadTooLargeException) {
                _ui.update { it.copy(replyError = tooLargeMessage(e.maxBytes)) }
            } catch (e: UploadReadException) {
                _ui.update { it.copy(replyError = MESSAGE_ATTACHMENT_READ_FAILED) }
            } catch (e: IOException) {
                _ui.update { it.copy(replyError = MESSAGE_ATTACHMENT_READ_FAILED) }
            } catch (e: ApiException) {
                _ui.update { it.copy(replyError = e.toUserMessage()) }
            } catch (e: Exception) {
                _ui.update { it.copy(replyError = e.toUserMessage()) }
            } finally {
                _ui.update { it.copy(isSending = false) }
            }
        }
    }

    fun openVideoComments() {
        val keys = videoAttachmentKeys(_ui.value.root)
        if (keys.isEmpty()) return
        val selectedKey = keys.first()
        videoCommentsGeneration++
        val generation = videoCommentsGeneration
        _ui.update { state ->
            state.copy(
                videoComments = VideoCommentsUiState(
                    isOpen = true,
                    selectedKey = selectedKey,
                    isLoading = true,
                ),
            )
        }
        fetchVideoComments(selectedKey, generation)
    }

    fun closeVideoComments() {
        videoCommentsGeneration++
        _ui.update { state ->
            state.copy(videoComments = VideoCommentsUiState())
        }
    }

    fun selectVideoAttachment(key: String) {
        val state = _ui.value
        if (!state.videoComments.isOpen) return
        val keys = videoAttachmentKeys(state.root)
        if (key !in keys) return
        if (state.videoComments.selectedKey == key) return
        videoCommentsGeneration++
        val generation = videoCommentsGeneration
        _ui.update { current ->
            current.copy(
                videoComments = current.videoComments.copy(
                    selectedKey = key,
                    comments = emptyList(),
                    isLoading = true,
                    isRefreshing = false,
                    loadError = null,
                ),
            )
        }
        fetchVideoComments(key, generation)
    }

    fun refreshVideoComments() {
        val state = _ui.value
        val vc = state.videoComments
        if (!vc.isOpen) return
        val keys = videoAttachmentKeys(state.root)
        val key = vc.selectedKey?.takeIf { it in keys } ?: keys.firstOrNull() ?: return
        val hasComments = vc.comments.isNotEmpty()
        videoCommentsGeneration++
        val generation = videoCommentsGeneration
        _ui.update { current ->
            current.copy(
                videoComments = current.videoComments.copy(
                    selectedKey = key,
                    isLoading = !hasComments,
                    isRefreshing = hasComments,
                    loadError = null,
                ),
            )
        }
        fetchVideoComments(key, generation)
    }

    fun onVideoCommentTextChange(text: String) {
        _ui.update { state ->
            state.copy(
                videoComments = state.videoComments.copy(
                    text = text,
                    composeError = null,
                ),
            )
        }
    }

    fun onVideoCommentTimeChange(input: String) {
        _ui.update { state ->
            state.copy(
                videoComments = state.videoComments.copy(
                    timeInput = input,
                    timeError = null,
                    composeError = null,
                ),
            )
        }
    }

    fun onVideoCommentPositionChange(position: String) {
        if (position !in MediaAnchorFormat.POSITIONS) return
        _ui.update { state ->
            state.copy(videoComments = state.videoComments.copy(position = position))
        }
    }

    fun onVideoCommentColorChange(color: String?) {
        val normalized = color?.takeIf { it in MediaAnchorFormat.COLORS }
        _ui.update { state ->
            state.copy(videoComments = state.videoComments.copy(color = normalized))
        }
    }

    fun sendVideoComment() {
        val state = _ui.value
        val vc = state.videoComments
        if (!vc.isOpen || vc.isSending) return
        val selectedKey = vc.selectedKey?.takeIf { key ->
            key.isNotBlank() && key in videoAttachmentKeys(state.root)
        }
        if (selectedKey == null) {
            _ui.update { current ->
                current.copy(
                    videoComments = current.videoComments.copy(
                        composeError = MESSAGE_VIDEO_COMMENT_NO_VIDEO,
                    ),
                )
            }
            return
        }
        val text = vc.text
        if (text.isBlank()) {
            _ui.update { current ->
                current.copy(
                    videoComments = current.videoComments.copy(
                        composeError = MESSAGE_VIDEO_COMMENT_TEXT_EMPTY,
                    ),
                )
            }
            return
        }
        if (text.length > MediaAnchorFormat.MAX_COMMENT_LENGTH) {
            _ui.update { current ->
                current.copy(
                    videoComments = current.videoComments.copy(
                        composeError = MESSAGE_VIDEO_COMMENT_TOO_LONG,
                    ),
                )
            }
            return
        }
        val timeMs = MediaAnchorFormat.parseMediaTime(vc.timeInput)
        if (timeMs == null) {
            _ui.update { current ->
                current.copy(
                    videoComments = current.videoComments.copy(
                        timeError = MESSAGE_VIDEO_COMMENT_TIME_INVALID,
                    ),
                )
            }
            return
        }
        if (!state.isLoggedIn) {
            _ui.update { current ->
                current.copy(
                    videoComments = current.videoComments.copy(
                        composeError = MESSAGE_VIDEO_COMMENT_LOGIN_REQUIRED,
                    ),
                )
            }
            return
        }
        val anchor = MediaAnchor(
            attachmentKey = selectedKey,
            timeMs = timeMs,
            position = vc.position.takeIf { it in MediaAnchorFormat.POSITIONS }
                ?: MediaAnchorFormat.POSITION_DANMAKU,
            color = vc.color?.takeIf { it in MediaAnchorFormat.COLORS },
        )
        _ui.update { current ->
            current.copy(
                videoComments = current.videoComments.copy(
                    isSending = true,
                    composeError = null,
                    timeError = null,
                ),
            )
        }
        viewModelScope.launch {
            try {
                val response = postRepository.createReply(
                    postId = postId,
                    replyId = UUID.randomUUID().toString(),
                    text = text,
                    hashtags = PostText.extractHashtags(text),
                    gifKey = null,
                    media = anchor,
                )
                val reply = response.reply
                val added = reply.id.isNotBlank()
                videoCommentsGeneration++
                val generation = videoCommentsGeneration
                _ui.update { current ->
                    val currentVc = current.videoComments
                    current.copy(
                        root = if (added) {
                            current.root?.let { it.copy(replyCount = it.replyCount + 1) }
                        } else {
                            current.root
                        },
                        replies = if (added) {
                            (current.replies + reply).distinctBy { it.id }
                        } else {
                            current.replies
                        },
                        videoComments = currentVc.copy(
                            text = "",
                            timeInput = "",
                            composeError = null,
                            timeError = null,
                            isLoading = currentVc.comments.isEmpty(),
                            isRefreshing = currentVc.comments.isNotEmpty(),
                            loadError = null,
                        ),
                        message = MESSAGE_VIDEO_COMMENT_POSTED,
                    )
                }
                if (_ui.value.videoComments.isOpen && _ui.value.videoComments.selectedKey == selectedKey) {
                    fetchVideoComments(selectedKey, generation)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _ui.update { current ->
                    current.copy(
                        videoComments = current.videoComments.copy(
                            composeError = e.toUserMessage(),
                        ),
                    )
                }
            } finally {
                _ui.update { current ->
                    if (current.videoComments.isSending) {
                        current.copy(
                            videoComments = current.videoComments.copy(isSending = false),
                        )
                    } else {
                        current
                    }
                }
            }
        }
    }

    private fun fetchVideoComments(key: String, generation: Long) {
        viewModelScope.launch {
            try {
                val response = postRepository.getMediaComments(
                    postId = postId,
                    attachmentKey = key,
                    limit = VIDEO_COMMENTS_LIMIT,
                )
                if (generation != videoCommentsGeneration) return@launch
                _ui.update { current ->
                    val vc = current.videoComments
                    if (!vc.isOpen || vc.selectedKey != key) {
                        current
                    } else {
                        current.copy(
                            videoComments = vc.copy(
                                comments = response.comments.distinctBy { it.id },
                                isLoading = false,
                                isRefreshing = false,
                                loadError = null,
                            ),
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (generation != videoCommentsGeneration) return@launch
                _ui.update { current ->
                    val vc = current.videoComments
                    if (!vc.isOpen || vc.selectedKey != key) {
                        current
                    } else {
                        current.copy(
                            videoComments = vc.copy(
                                isLoading = false,
                                isRefreshing = false,
                                loadError = e.toUserMessage(),
                            ),
                        )
                    }
                }
            }
        }
    }

    private fun videoAttachmentKeys(post: Post?): List<String> {
        if (post == null) return emptyList()
        val keys = mutableListOf<String>()
        post.attachments
            .sortedBy { it.position }
            .forEach { attachment ->
                if (attachment.kind.equals("video", ignoreCase = true) && attachment.r2Key.isNotBlank()) {
                    keys += attachment.r2Key
                }
            }
        val legacy = post.gifKey?.takeIf { key ->
            key.isNotBlank() && MediaAnchorFormat.isVideoAttachmentKey(key)
        }
        if (legacy != null) keys += legacy
        return keys.distinct()
    }

    fun toggleReaction(post: Post, emoji: String) {
        if (!_ui.value.isLoggedIn) {
            _ui.update { it.copy(message = "リアクションするにはログインが必要です") }
            return
        }
        val key = "reaction:${post.id}"
        if (!pendingActions.add(key)) return
        viewModelScope.launch {
            try {
                val response = postRepository.toggleReaction(post.id, emoji)
                updatePost(post.id) { current ->
                    current.copy(reactions = response.reactions)
                }
                _ui.update {
                    it.copy(
                        message = if (response.reacted) {
                            "リアクションしました"
                        } else {
                            "リアクションを取り消しました"
                        },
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

    fun votePoll(postId: String, pollId: String, optionId: String) {
        if (!_ui.value.isLoggedIn) {
            _ui.update { it.copy(message = "投票するにはログインが必要です") }
            return
        }
        val key = "poll:$pollId"
        if (!pendingActions.add(key)) return
        viewModelScope.launch {
            try {
                val response = postRepository.votePoll(pollId, optionId)
                updatePost(postId) { current ->
                    val poll = current.poll
                    if (poll != null) {
                        current.copy(
                            poll = poll.copy(
                                options = response.options,
                                userVote = response.userVote,
                            ),
                        )
                    } else {
                        current
                    }
                }
                _ui.update { it.copy(message = "投票しました") }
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
        val validation = PostText.validationError(text)
        if (validation != null) {
            _ui.update { it.copy(message = validation) }
            return
        }
        if (!requireLogin()) return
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
        if (!requireLogin()) return
        val key = "delete:$postId"
        if (!pendingActions.add(key)) return
        viewModelScope.launch {
            try {
                postRepository.deletePost(postId)
                val isRoot = _ui.value.root?.id == postId
                if (isRoot) {
                    _ui.update {
                        it.copy(
                            deletedPostId = postId,
                            message = "投稿を削除しました",
                        )
                    }
                } else {
                    _ui.update { state ->
                        val remaining = state.replies.filterNot { it.id == postId }
                        val removed = remaining.size != state.replies.size
                        state.copy(
                            replies = remaining,
                            root = if (removed) {
                                state.root?.let { root ->
                                    if (root.replyCount > 0) {
                                        root.copy(replyCount = root.replyCount - 1)
                                    } else {
                                        root
                                    }
                                }
                            } else {
                                state.root
                            },
                            message = if (removed) "返信を削除しました" else "投稿を削除しました",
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
                root = state.root?.let { if (it.id == postId) transform(it) else it },
                replies = state.replies.map { if (it.id == postId) transform(it) else it },
            )
        }
    }

    private fun uploadLimits(): UploadLimits {
        val user = (authRepository.authState.value as? AuthState.LoggedIn)?.user
        return UploadLimits.forUser(user)
    }

    private fun tooLargeMessage(maxFileBytes: Long): String =
        "ファイルサイズが大きすぎます（最大${maxFileBytes / MB}MB）"

    private fun readAttachment(resolver: ContentResolver, uri: Uri): PendingAttachment? {
        val filename = queryDisplayName(resolver, uri)
            ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: "attachment"
        val sizeBytes = queryOpenableSize(resolver, uri)
        val reportedMime = runCatching { resolver.getType(uri) }.getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?.lowercase()
        val mimeType = reportedMime?.takeIf { kindForMimeType(it) != null }
            ?: guessMimeType(filename)
            ?: return null
        val kind = kindForMimeType(mimeType) ?: return null
        return PendingAttachment(
            uri = uri.toString(),
            filename = filename,
            contentType = mimeType,
            kind = kind,
            sizeBytes = sizeBytes,
        )
    }

    private fun queryDisplayName(resolver: ContentResolver, uri: Uri): String? =
        runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (index >= 0 && !cursor.isNull(index)) cursor.getString(index) else null
                } else {
                    null
                }
            }
        }.getOrNull()?.takeIf { it.isNotBlank() }

    private fun queryOpenableSize(resolver: ContentResolver, uri: Uri): Long? =
        runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (index >= 0 && !cursor.isNull(index)) cursor.getLong(index) else null
                } else {
                    null
                }
            }
        }.getOrNull()

    private fun kindForMimeType(mimeType: String): String? = when {
        mimeType.startsWith("image/") -> "image"
        mimeType.startsWith("audio/") -> "audio"
        mimeType.startsWith("video/") -> "video"
        mimeType == "application/pdf" -> "document"
        else -> null
    }

    private fun guessMimeType(filename: String): String? =
        when (filename.substringAfterLast('.', "").lowercase()) {
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "gif" -> "image/gif"
            "webp" -> "image/webp"
            "heic", "heif" -> "image/heic"
            "mp3" -> "audio/mpeg"
            "m4a" -> "audio/mp4"
            "wav" -> "audio/wav"
            "ogg", "oga" -> "audio/ogg"
            "aac" -> "audio/aac"
            "flac" -> "audio/flac"
            "mp4" -> "video/mp4"
            "mov" -> "video/quicktime"
            "webm" -> "video/webm"
            "mkv" -> "video/x-matroska"
            "pdf" -> "application/pdf"
            else -> null
        }

    fun consumeMessage() {
        _ui.update { it.copy(message = null) }
    }

    fun consumeDeletedPost() {
        _ui.update { it.copy(deletedPostId = null) }
    }

    companion object {
        private const val MB = 1024L * 1024L
        private const val VIDEO_COMMENTS_LIMIT = 500
        private const val MESSAGE_ATTACHMENT_INVALID_KIND = "画像・音声・動画・PDF のみ添付できます"
        private const val MESSAGE_ATTACHMENT_READ_FAILED = "ファイルを読み込めませんでした"
        private const val MESSAGE_VIDEO_COMMENT_NO_VIDEO = "動画が見つかりません"
        private const val MESSAGE_VIDEO_COMMENT_TEXT_EMPTY = "コメントを入力してください"
        private const val MESSAGE_VIDEO_COMMENT_TOO_LONG = "100文字以内で入力してください"
        private const val MESSAGE_VIDEO_COMMENT_TIME_INVALID = "再生位置を正しく入力してください（例: 1:23、最大 3:00:00）"
        private const val MESSAGE_VIDEO_COMMENT_LOGIN_REQUIRED = "コメントするにはログインが必要です"
        private const val MESSAGE_VIDEO_COMMENT_POSTED = "コメントしました"

        fun factory(
            postRepository: PostRepository,
            authRepository: AuthRepository,
            postId: String,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val contentResolver = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]?.contentResolver
                ThreadViewModel(postRepository, authRepository, postId, contentResolver)
            }
        }
    }
}
