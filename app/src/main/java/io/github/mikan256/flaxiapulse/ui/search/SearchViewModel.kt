package io.github.mikan256.flaxiapulse.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.mikan256.flaxiapulse.data.api.Post
import io.github.mikan256.flaxiapulse.data.api.SuggestedTag
import io.github.mikan256.flaxiapulse.data.api.TrendingTag
import io.github.mikan256.flaxiapulse.data.api.User
import io.github.mikan256.flaxiapulse.data.api.toUserMessage
import io.github.mikan256.flaxiapulse.data.auth.AuthState
import io.github.mikan256.flaxiapulse.data.repository.AuthRepository
import io.github.mikan256.flaxiapulse.data.repository.PostRepository
import io.github.mikan256.flaxiapulse.data.repository.SearchRepository
import io.github.mikan256.flaxiapulse.util.PostText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class SearchTab(val apiTab: String) {
    POSTS("posts"),
    USERS("users"),
    TAGS(""),
    GAMES("games"),
}

data class SearchUiState(
    val query: String = "",
    val selectedTab: SearchTab = SearchTab.POSTS,
    val isLoading: Boolean = false,
    val error: String? = null,
    val posts: List<Post> = emptyList(),
    val users: List<User> = emptyList(),
    val games: List<Post> = emptyList(),
    val tag: String? = null,
    val tagPosts: List<Post> = emptyList(),
    val tagNextCursor: String? = null,
    val isLoadingMoreTag: Boolean = false,
    val trendingTags: List<TrendingTag> = emptyList(),
    val isLoadingTrending: Boolean = false,
    val trendingError: String? = null,
    val suggestedTags: List<SuggestedTag> = emptyList(),
    val isLoadingSuggestions: Boolean = false,
    val message: String? = null,
    val hasSearched: Boolean = false,
)

class SearchViewModel(
    private val searchRepository: SearchRepository,
    private val postRepository: PostRepository,
    private val authRepository: AuthRepository,
) : ViewModel() {
    private val _ui = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _ui.asStateFlow()

    val authState: StateFlow<AuthState> = authRepository.authState

    private val pendingActions: MutableSet<String> = mutableSetOf()
    private var suggestJob: Job? = null
    private var trendingJob: Job? = null

    fun onQueryChange(query: String) {
        val selectedTab = _ui.value.selectedTab
        _ui.update { state ->
            if (query.isBlank()) {
                state.copy(
                    query = query,
                    error = null,
                    isLoading = false,
                    hasSearched = false,
                    isLoadingMoreTag = false,
                    suggestedTags = emptyList(),
                    isLoadingSuggestions = false,
                )
            } else {
                state.copy(query = query, error = null)
            }
        }
        if (selectedTab == SearchTab.TAGS) {
            if (query.isBlank()) {
                suggestJob?.cancel()
                loadTrendingTags()
            } else {
                scheduleTagSuggestions(query)
            }
        }
    }

    fun selectTab(tab: SearchTab) {
        if (tab != SearchTab.TAGS) {
            suggestJob?.cancel()
            _ui.update {
                it.copy(
                    selectedTab = tab,
                    suggestedTags = emptyList(),
                    isLoadingSuggestions = false,
                )
            }
        } else {
            _ui.update { it.copy(selectedTab = tab) }
        }
        val query = _ui.value.query
        if (query.isNotBlank()) {
            search()
        } else if (tab == SearchTab.TAGS) {
            loadTrendingTags()
        }
    }

    fun onTagSelected(tag: String) {
        val normalized = tag.trim().removePrefix("#").trim()
        if (normalized.isEmpty()) return
        suggestJob?.cancel()
        _ui.update {
            it.copy(
                query = "#$normalized",
                error = null,
                suggestedTags = emptyList(),
                isLoadingSuggestions = false,
            )
        }
        if (_ui.value.selectedTab == SearchTab.TAGS) {
            searchTag(normalized)
        } else {
            search()
        }
    }

    fun loadTrendingTags(force: Boolean = false) {
        val state = _ui.value
        if (state.isLoadingTrending) return
        if (!force && state.trendingTags.isNotEmpty()) return
        trendingJob?.cancel()
        _ui.update { it.copy(isLoadingTrending = true, trendingError = null) }
        trendingJob = viewModelScope.launch {
            try {
                val tags = searchRepository.trendingTags()
                _ui.update {
                    it.copy(
                        trendingTags = tags,
                        isLoadingTrending = false,
                        trendingError = null,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _ui.update {
                    it.copy(
                        isLoadingTrending = false,
                        trendingError = e.toUserMessage(),
                    )
                }
            }
        }
    }

    private fun scheduleTagSuggestions(query: String) {
        val prefix = query.trim().removePrefix("#").trim()
        suggestJob?.cancel()
        if (prefix.isEmpty()) {
            _ui.update { it.copy(suggestedTags = emptyList(), isLoadingSuggestions = false) }
            return
        }
        _ui.update { it.copy(isLoadingSuggestions = true, suggestedTags = emptyList()) }
        suggestJob = viewModelScope.launch {
            try {
                delay(SUGGEST_DEBOUNCE_MS)
                val tags = searchRepository.suggestTags(prefix, limit = SUGGEST_LIMIT)
                _ui.update { current ->
                    val currentPrefix = current.query.trim().removePrefix("#").trim()
                    if (current.selectedTab != SearchTab.TAGS || currentPrefix != prefix) {
                        current
                    } else {
                        current.copy(suggestedTags = tags, isLoadingSuggestions = false)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _ui.update { current ->
                    val currentPrefix = current.query.trim().removePrefix("#").trim()
                    if (current.selectedTab != SearchTab.TAGS || currentPrefix != prefix) {
                        current
                    } else {
                        current.copy(suggestedTags = emptyList(), isLoadingSuggestions = false)
                    }
                }
            }
        }
    }

    fun search() {
        val state = _ui.value
        val trimmed = state.query.trim()
        val tab = state.selectedTab
        if (tab == SearchTab.TAGS) {
            suggestJob?.cancel()
            _ui.update { it.copy(suggestedTags = emptyList(), isLoadingSuggestions = false) }
        }
        if (trimmed.isEmpty()) {
            _ui.update {
                it.copy(
                    isLoading = false,
                    isLoadingMoreTag = false,
                    error = null,
                    hasSearched = false,
                )
            }
            return
        }
        if (tab == SearchTab.TAGS) {
            val tag = trimmed.removePrefix("#").trim()
            if (tag.isEmpty()) {
                _ui.update {
                    it.copy(
                        isLoading = false,
                        isLoadingMoreTag = false,
                        error = "タグ名を入力してください",
                        hasSearched = false,
                    )
                }
                return
            }
            searchTag(tag)
            return
        }
        _ui.update {
            it.copy(
                isLoading = true,
                isLoadingMoreTag = false,
                error = null,
                hasSearched = true,
            )
        }
        viewModelScope.launch {
            try {
                val response = searchRepository.search(trimmed, tab.apiTab, PAGE_SIZE)
                _ui.update { current ->
                    if (current.selectedTab != tab || current.query.trim() != trimmed) {
                        current
                    } else {
                        current.copy(
                            isLoading = false,
                            error = null,
                            posts = response.posts,
                            users = response.users,
                            games = response.games,
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val message = e.toUserMessage()
                _ui.update { current ->
                    if (current.selectedTab != tab || current.query.trim() != trimmed) {
                        current
                    } else {
                        current.copy(isLoading = false, error = message)
                    }
                }
            }
        }
    }

    private fun searchTag(tag: String) {
        _ui.update {
            it.copy(
                isLoading = true,
                error = null,
                hasSearched = true,
                tag = tag,
                tagPosts = emptyList(),
                tagNextCursor = null,
                isLoadingMoreTag = false,
            )
        }
        viewModelScope.launch {
            try {
                val page = searchRepository.getTagPosts(tag, cursor = null, limit = PAGE_SIZE)
                _ui.update { current ->
                    if (current.selectedTab != SearchTab.TAGS || current.tag != tag) {
                        current
                    } else {
                        current.copy(
                            isLoading = false,
                            error = null,
                            tag = page.tag.ifBlank { tag },
                            tagPosts = page.posts.distinctBy { it.id },
                            tagNextCursor = page.nextCursor?.takeIf { it.isNotBlank() },
                            isLoadingMoreTag = false,
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val message = e.toUserMessage()
                _ui.update { current ->
                    if (current.selectedTab != SearchTab.TAGS || current.tag != tag) {
                        current
                    } else {
                        current.copy(isLoading = false, error = message)
                    }
                }
            }
        }
    }

    fun loadMoreTagPosts() {
        val state = _ui.value
        if (state.selectedTab != SearchTab.TAGS) return
        val tag = state.tag ?: return
        val cursor = state.tagNextCursor ?: return
        if (state.isLoading || state.isLoadingMoreTag) return
        _ui.update { it.copy(isLoadingMoreTag = true) }
        viewModelScope.launch {
            try {
                val page = searchRepository.getTagPosts(tag, cursor = cursor, limit = PAGE_SIZE)
                _ui.update { current ->
                    if (current.selectedTab != SearchTab.TAGS || current.tag != tag) {
                        current
                    } else {
                        current.copy(
                            tagPosts = (current.tagPosts + page.posts).distinctBy { it.id },
                            tagNextCursor = page.nextCursor?.takeIf { it.isNotBlank() },
                            isLoadingMoreTag = false,
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val message = e.toUserMessage()
                _ui.update { current ->
                    if (current.selectedTab != SearchTab.TAGS || current.tag != tag) {
                        current
                    } else {
                        current.copy(isLoadingMoreTag = false, message = message)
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
                mapPost(postId) {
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
                mapPost(postId) {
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
                mapPost(postId) {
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
                mapPost(post.id) {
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
                mapPost(postId) { post ->
                    val poll = post.poll
                    if (poll == null) {
                        post
                    } else {
                        post.copy(
                            poll = poll.copy(
                                options = response.options.ifEmpty { poll.options },
                                userVote = response.userVote ?: optionId,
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
        val validation = PostText.validationError(text)
        if (validation != null) {
            _ui.update { it.copy(message = validation) }
            return
        }
        if (!requireLogin("編集するにはログインが必要です")) return
        val key = "edit:$postId"
        if (!pendingActions.add(key)) return
        viewModelScope.launch {
            try {
                val response = postRepository.updatePostText(postId, text)
                val updated = response.post
                mapPost(postId) { current ->
                    if (updated.id.isNotBlank()) {
                        current.copy(
                            text = updated.text,
                            hashtags = updated.hashtags,
                            mentions = updated.mentions,
                        )
                    } else {
                        current.copy(text = text)
                    }
                }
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
        if (!requireLogin("削除するにはログインが必要です")) return
        val key = "delete:$postId"
        if (!pendingActions.add(key)) return
        viewModelScope.launch {
            try {
                postRepository.deletePost(postId)
                _ui.update { state ->
                    state.copy(
                        posts = state.posts.filterNot { it.id == postId },
                        games = state.games.filterNot { it.id == postId },
                        tagPosts = state.tagPosts.filterNot { it.id == postId },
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
        if (authState.value is AuthState.LoggedIn) return true
        _ui.update { it.copy(message = message) }
        return false
    }

    private fun mapPost(postId: String, transform: (Post) -> Post) {
        _ui.update { state ->
            state.copy(
                posts = state.posts.map { if (it.id == postId) transform(it) else it },
                games = state.games.map { if (it.id == postId) transform(it) else it },
                tagPosts = state.tagPosts.map { if (it.id == postId) transform(it) else it },
            )
        }
    }

    fun consumeMessage() {
        _ui.update { it.copy(message = null) }
    }

    companion object {
        private const val PAGE_SIZE = 20
        private const val SUGGEST_LIMIT = 10
        private const val SUGGEST_DEBOUNCE_MS = 280L

        fun factory(
            searchRepository: SearchRepository,
            postRepository: PostRepository,
            authRepository: AuthRepository,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { SearchViewModel(searchRepository, postRepository, authRepository) }
        }
    }
}
