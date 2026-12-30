package io.github.mikan256.flaxiapulse.ui.thread

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.mikan256.flaxiapulse.data.api.Post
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
import java.util.UUID

data class ThreadUiState(
    val isLoading: Boolean = true,
    val root: Post? = null,
    val replies: List<Post> = emptyList(),
    val error: String? = null,
    val isLoggedIn: Boolean = false,
    val replyText: String = "",
    val isSending: Boolean = false,
    val replyError: String? = null,
    val message: String? = null,
)

class ThreadViewModel(
    private val postRepository: PostRepository,
    private val authRepository: AuthRepository,
    private val postId: String,
) : ViewModel() {
    private val _ui = MutableStateFlow(ThreadUiState())
    val uiState: StateFlow<ThreadUiState> = _ui.asStateFlow()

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

    fun sendReply() {
        val text = _ui.value.replyText
        val validation = PostText.validationError(text)
        if (validation != null) {
            _ui.update { it.copy(replyError = validation) }
            return
        }
        if (_ui.value.isSending) return
        if (!_ui.value.isLoggedIn) {
            _ui.update { it.copy(message = "返信するにはログインが必要です") }
            return
        }
        _ui.update { it.copy(isSending = true, replyError = null) }
        viewModelScope.launch {
            try {
                val response = postRepository.createReply(
                    postId = postId,
                    replyId = UUID.randomUUID().toString(),
                    text = text,
                    hashtags = PostText.extractHashtags(text),
                )
                val reply = response.reply
                val added = reply.id.isNotBlank()
                _ui.update { state ->
                    state.copy(
                        root = if (added) {
                            state.root?.let { it.copy(replyCount = it.replyCount + 1) }
                        } else {
                            state.root
                        },
                        replies = if (added) {
                            (state.replies + reply).distinctBy { it.id }
                        } else {
                            state.replies
                        },
                        replyText = "",
                        isSending = false,
                        replyError = null,
                        message = "返信しました",
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _ui.update { it.copy(isSending = false, replyError = e.toUserMessage()) }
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

    fun consumeMessage() {
        _ui.update { it.copy(message = null) }
    }

    companion object {
        fun factory(
            postRepository: PostRepository,
            authRepository: AuthRepository,
            postId: String,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { ThreadViewModel(postRepository, authRepository, postId) }
        }
    }
}
