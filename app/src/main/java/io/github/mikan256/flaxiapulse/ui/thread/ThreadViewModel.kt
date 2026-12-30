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
import io.github.mikan256.flaxiapulse.data.api.Post
import io.github.mikan256.flaxiapulse.data.api.toUserMessage
import io.github.mikan256.flaxiapulse.data.auth.AuthState
import io.github.mikan256.flaxiapulse.data.repository.AuthRepository
import io.github.mikan256.flaxiapulse.data.repository.MediaUploader
import io.github.mikan256.flaxiapulse.data.repository.PostRepository
import io.github.mikan256.flaxiapulse.data.repository.UploadReadException
import io.github.mikan256.flaxiapulse.data.repository.UploadTooLargeException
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

data class ThreadUiState(
    val isLoading: Boolean = true,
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

    init {
        viewModelScope.launch {
            authRepository.authState.collect { auth ->
                _ui.update { it.copy(isLoggedIn = auth is AuthState.LoggedIn) }
            }
        }
        load()
    }

    fun load() {
        if (_ui.value.isLoading && _ui.value.root != null) return
        _ui.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            try {
                val response = postRepository.getThread(postId)
                _ui.update {
                    it.copy(
                        isLoading = false,
                        root = response.root,
                        replies = response.replies.distinctBy { reply -> reply.id },
                        error = null,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _ui.update { it.copy(isLoading = false, error = e.toUserMessage()) }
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
        private const val MESSAGE_ATTACHMENT_INVALID_KIND = "画像・音声・動画・PDF のみ添付できます"
        private const val MESSAGE_ATTACHMENT_READ_FAILED = "ファイルを読み込めませんでした"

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
