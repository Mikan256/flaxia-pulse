package io.github.mikan256.flaxiapulse.ui.arcade

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.mikan256.flaxiapulse.data.api.ArcadeGame
import io.github.mikan256.flaxiapulse.data.api.toUserMessage
import io.github.mikan256.flaxiapulse.data.repository.GameRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ArcadeUiState(
    val games: List<ArcadeGame> = emptyList(),
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val error: String? = null,
    val hasMore: Boolean = false,
    val nextOffset: Int? = null,
    val nextToken: String? = null,
)

class ArcadeViewModel(
    private val gameRepository: GameRepository,
) : ViewModel() {
    private val _ui = MutableStateFlow(ArcadeUiState())
    val uiState: StateFlow<ArcadeUiState> = _ui.asStateFlow()

    // Incremented on every top-level fetch so in-flight load-more responses from
    // an older list snapshot are ignored after a refresh.
    private var requestGeneration = 0

    init {
        load()
    }

    fun load() {
        fetchGames(refreshing = false)
    }

    fun refresh() {
        fetchGames(refreshing = true)
    }

    private fun fetchGames(refreshing: Boolean) {
        val current = _ui.value
        if (current.isLoading || current.isRefreshing) return
        val generation = ++requestGeneration
        _ui.update { state ->
            state.copy(
                isLoading = !refreshing,
                isRefreshing = refreshing,
                isLoadingMore = false,
                error = null,
            )
        }
        viewModelScope.launch {
            try {
                val page = gameRepository.getGames(
                    shuffle = true,
                    limit = PAGE_SIZE,
                    offset = null,
                    token = null,
                )
                if (generation != requestGeneration) return@launch
                _ui.update { state ->
                    state.copy(
                        games = page.games,
                        hasMore = page.hasMore,
                        nextOffset = page.offset,
                        nextToken = page.token,
                        isLoading = false,
                        isRefreshing = false,
                        isLoadingMore = false,
                        error = null,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (generation != requestGeneration) return@launch
                val message = e.toUserMessage()
                _ui.update { state ->
                    state.copy(
                        isLoading = false,
                        isRefreshing = false,
                        error = message,
                    )
                }
            }
        }
    }

    fun loadMore() {
        val current = _ui.value
        if (!current.hasMore || current.isLoadingMore || current.isLoading || current.isRefreshing) return
        val offset = current.nextOffset ?: return
        val generation = requestGeneration
        _ui.update { it.copy(isLoadingMore = true) }
        viewModelScope.launch {
            try {
                val page = gameRepository.getGames(
                    shuffle = true,
                    limit = PAGE_SIZE,
                    offset = offset,
                    token = current.nextToken,
                )
                if (generation != requestGeneration) return@launch
                _ui.update { state ->
                    val merged = (state.games + page.games).distinctBy { gameKey(it) }
                    state.copy(
                        games = merged,
                        hasMore = page.hasMore,
                        nextOffset = page.offset,
                        nextToken = page.token,
                        isLoadingMore = false,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (generation != requestGeneration) return@launch
                _ui.update { it.copy(error = e.toUserMessage()) }
            } finally {
                if (generation == requestGeneration) {
                    _ui.update { it.copy(isLoadingMore = false) }
                }
            }
        }
    }

    companion object {
        private const val PAGE_SIZE = 20

        fun factory(gameRepository: GameRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer { ArcadeViewModel(gameRepository) }
        }

        private fun gameKey(game: ArcadeGame): String =
            game.postId.ifBlank { game.id }
    }
}
