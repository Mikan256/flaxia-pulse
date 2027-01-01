package io.github.mikan256.flaxiapulse.ui.arcade

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.mikan256.flaxiapulse.data.api.Post
import io.github.mikan256.flaxiapulse.data.api.toUserMessage
import io.github.mikan256.flaxiapulse.data.repository.PostRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class GamePlayerUiState(
    val post: Post? = null,
    val isLoading: Boolean = true,
    val error: String? = null,
    // Identifies the post the current [post]/[isLoading] snapshot belongs to. The embedded
    // Arcade feed shares one ViewModel across page switches, so this prevents a stale post
    // from briefly mounting the wrong player URL.
    val loadedPostId: String? = null,
)

class GamePlayerViewModel(
    private val postRepository: PostRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(GamePlayerUiState())
    val uiState: StateFlow<GamePlayerUiState> = _uiState.asStateFlow()

    private var requestGeneration = 0

    fun load(postId: String) {
        val generation = ++requestGeneration
        _uiState.update {
            it.copy(
                post = null,
                isLoading = true,
                error = null,
                loadedPostId = null,
            )
        }
        viewModelScope.launch {
            try {
                val post = postRepository.getPost(postId)
                if (generation != requestGeneration) return@launch
                _uiState.update {
                    it.copy(
                        post = post,
                        isLoading = false,
                        error = null,
                        loadedPostId = postId,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (generation != requestGeneration) return@launch
                _uiState.update {
                    it.copy(
                        post = null,
                        isLoading = false,
                        error = e.toUserMessage(),
                        loadedPostId = null,
                    )
                }
            }
        }
    }

    companion object {
        fun factory(postRepository: PostRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer { GamePlayerViewModel(postRepository) }
        }
    }
}
