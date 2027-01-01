package io.github.mikan256.flaxiapulse.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.mikan256.flaxiapulse.FlaxiaPulseApp
import io.github.mikan256.flaxiapulse.data.api.Post
import io.github.mikan256.flaxiapulse.data.api.SuggestedTag
import io.github.mikan256.flaxiapulse.data.api.TrendingTag
import io.github.mikan256.flaxiapulse.data.api.User
import io.github.mikan256.flaxiapulse.data.api.toUserMessage
import io.github.mikan256.flaxiapulse.data.auth.AuthState
import io.github.mikan256.flaxiapulse.data.repository.AuthRepository
import io.github.mikan256.flaxiapulse.data.repository.PostRepository
import io.github.mikan256.flaxiapulse.data.repository.RecommendedFeedLoader
import io.github.mikan256.flaxiapulse.data.repository.SearchRepository
import io.github.mikan256.flaxiapulse.util.CompletionToken
import io.github.mikan256.flaxiapulse.util.PostText
import io.github.mikan256.flaxiapulse.util.RecentSearchesStore
import io.github.mikan256.flaxiapulse.util.activeCompletionToken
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
    GAMES("games"),
}

data class SearchUiState(
    val query: String = "",
    val selectedTab: SearchTab = SearchTab.POSTS,
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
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
    val recommendedPosts: List<Post> = emptyList(),
    val isLoadingRecommended: Boolean = false,
    val isLoadingMoreRecommended: Boolean = false,
    val recommendedError: String? = null,
    val recommendedEndReached: Boolean = false,
    val suggestedUsers: List<User> = emptyList(),
    val suggestedTags: List<SuggestedTag> = emptyList(),
    val isLoadingSuggestions: Boolean = false,
    val recentSearches: List<String> = emptyList(),
    val message: String? = null,
    val hasSearched: Boolean = false,
)

class SearchViewModel(
    private val searchRepository: SearchRepository,
    private val postRepository: PostRepository,
    private val authRepository: AuthRepository,
    private val recentSearchesStore: RecentSearchesStore? = null,
    private val recommendedFeedLoader: RecommendedFeedLoader? = null,
) : ViewModel() {
    private val _ui = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _ui.asStateFlow()

    val authState: StateFlow<AuthState> = authRepository.authState

    private val pendingActions: MutableSet<String> = mutableSetOf()
    private var suggestJob: Job? = null
    private var trendingJob: Job? = null
    private var searchGeneration = 0
    private var recommendedGeneration = 0
    private var queryCursor = 0

    init {
        _ui.update { it.copy(recentSearches = recentSearchesStore?.load().orEmpty()) }
        loadTrendingTags()
        loadRecommended()
    }

    fun onQueryChange(query: String, cursor: Int = query.length) {
        val token = activeCompletionToken(query, cursor)
        queryCursor = cursor.coerceIn(0, query.length)
        suggestJob?.cancel()
        _ui.update { state ->
            if (query.isBlank()) {
                state.copy(
                    query = query,
                    error = null,
                    isLoading = false,
                    isRefreshing = false,
                    hasSearched = false,
                    isLoadingMoreTag = false,
                    tag = null,
                    tagPosts = emptyList(),
                    tagNextCursor = null,
                    posts = emptyList(),
                    users = emptyList(),
                    games = emptyList(),
                    suggestedTags = emptyList(),
                    suggestedUsers = emptyList(),
                    isLoadingSuggestions = false,
                )
            } else {
                state.copy(
                    query = query,
                    error = null,
                    suggestedTags = emptyList(),
                    suggestedUsers = emptyList(),
                    isLoadingSuggestions = false,
                )
            }
        }
        if (query.isBlank()) {
            if (_ui.value.selectedTab == SearchTab.POSTS) {
                loadTrendingTags()
                loadRecommended()
            }
            return
        }
        if (token != null && token.query.isNotBlank()) {
            scheduleSuggestions(token)
        }
    }

    private fun scheduleSuggestions(token: CompletionToken) {
        val kind = token.kind
        val querySnapshot = token.query
        _ui.update {
            it.copy(
                isLoadingSuggestions = true,
                suggestedUsers = emptyList(),
                suggestedTags = emptyList(),
            )
        }
        suggestJob = viewModelScope.launch {
            try {
                delay(SUGGEST_DEBOUNCE_MS)
                if (kind == '@') {
                    val users = searchRepository.suggestUsers(querySnapshot, limit = SUGGEST_LIMIT)
                    _ui.update { current ->
                        val currentToken = activeCompletionToken(current.query, queryCursor)
                        if (currentToken?.kind != kind || currentToken.query != querySnapshot) {
                            current
                        } else {
                            current.copy(
                                suggestedUsers = users,
                                suggestedTags = emptyList(),
                                isLoadingSuggestions = false,
                            )
                        }
                    }
                } else {
                    val tags = searchRepository.suggestTags(querySnapshot, limit = SUGGEST_LIMIT)
                    _ui.update { current ->
                        val currentToken = activeCompletionToken(current.query, queryCursor)
                        if (currentToken?.kind != kind || currentToken.query != querySnapshot) {
                            current
                        } else {
                            current.copy(
                                suggestedTags = tags,
                                suggestedUsers = emptyList(),
                                isLoadingSuggestions = false,
                            )
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _ui.update { current ->
                    val currentToken = activeCompletionToken(current.query, queryCursor)
                    if (currentToken?.kind != kind || currentToken.query != querySnapshot) {
                        current
                    } else {
                        current.copy(
                            suggestedUsers = emptyList(),
                            suggestedTags = emptyList(),
                            isLoadingSuggestions = false,
                        )
                    }
                }
            }
        }
    }

    fun selectTab(tab: SearchTab) {
        suggestJob?.cancel()
        queryCursor = _ui.value.query.length
        _ui.update {
            it.copy(
                selectedTab = tab,
                suggestedTags = emptyList(),
                suggestedUsers = emptyList(),
                isLoadingSuggestions = false,
                error = null,
            )
        }
        val query = _ui.value.query
        if (query.isNotBlank()) {
            executeSearchQuery(query.trim(), tab, refreshing = false, autoRoute = false)
        } else if (tab == SearchTab.POSTS) {
            loadTrendingTags()
            loadRecommended()
        }
    }

    fun onTagSelected(tag: String) {
        val normalized = tag.trim().removePrefix("#").trim()
        if (normalized.isEmpty()) return
        suggestJob?.cancel()
        val newQuery = "#$normalized"
        queryCursor = newQuery.length
        _ui.update {
            it.copy(
                query = newQuery,
                selectedTab = SearchTab.POSTS,
                error = null,
                suggestedTags = emptyList(),
                suggestedUsers = emptyList(),
                isLoadingSuggestions = false,
            )
        }
        search()
    }

    fun onHistorySelected(entry: String) {
        val trimmed = entry.trim()
        if (trimmed.isEmpty()) return
        suggestJob?.cancel()
        queryCursor = trimmed.length
        val tab = when {
            trimmed.startsWith("#") -> SearchTab.POSTS
            trimmed.startsWith("@") -> SearchTab.USERS
            else -> _ui.value.selectedTab
        }
        _ui.update {
            it.copy(
                query = trimmed,
                selectedTab = tab,
                error = null,
                suggestedTags = emptyList(),
                suggestedUsers = emptyList(),
                isLoadingSuggestions = false,
            )
        }
        search()
    }

    fun onUserSuggestionSelected(user: User) {
        val username = user.username.trim()
        if (username.isEmpty()) return
        suggestJob?.cancel()
        queryCursor = username.length
        _ui.update {
            it.copy(
                query = username,
                selectedTab = SearchTab.USERS,
                error = null,
                suggestedUsers = emptyList(),
                suggestedTags = emptyList(),
                isLoadingSuggestions = false,
            )
        }
        search()
    }

    fun removeRecentSearch(query: String) {
        val target = query.trim()
        if (target.isEmpty()) return
        recentSearchesStore?.remove(target)
        val next = recentSearchesStore?.load()
            ?: _ui.value.recentSearches.filterNot { it == target }
        _ui.update { it.copy(recentSearches = next) }
    }

    fun clearRecentSearches() {
        recentSearchesStore?.clear()
        _ui.update { it.copy(recentSearches = emptyList()) }
    }

    private fun recordSearch(query: String) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        val next = if (recentSearchesStore != null) {
            recentSearchesStore.add(trimmed)
            recentSearchesStore.load()
        } else {
            RecentSearchesStore.updateHistory(_ui.value.recentSearches, trimmed)
        }
        _ui.update { it.copy(recentSearches = next) }
    }

    fun loadTrendingTags(force: Boolean = false) {
        val state = _ui.value
        if (state.isLoadingTrending) return
        if (!force && state.trendingTags.isNotEmpty()) {
            if (state.isRefreshing) _ui.update { it.copy(isRefreshing = false) }
            return
        }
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
                        isRefreshing = false,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _ui.update {
                    it.copy(
                        isLoadingTrending = false,
                        trendingError = e.toUserMessage(),
                        isRefreshing = false,
                    )
                }
            }
        }
    }

    /**
     * Loads the blank-Posts recommended section through the shared [RecommendedFeedLoader],
     * which mirrors Timeline's おすすめ tab: on-device ranking when the Vault profile is
     * available, otherwise plain server order. The loader is screen-scoped; [force] reloads
     * for pull-to-refresh. Continuation/paging is intentionally not used by Search.
     */
    fun loadRecommended(force: Boolean = false) {
        val loader = recommendedFeedLoader ?: return
        val state = _ui.value
        if (state.isLoadingRecommended) return
        if (!force && state.recommendedPosts.isNotEmpty()) return
        val generation = ++recommendedGeneration
        _ui.update {
            it.copy(
                isLoadingRecommended = true,
                isLoadingMoreRecommended = false,
                recommendedError = null,
                recommendedEndReached = false,
            )
        }
        viewModelScope.launch {
            try {
                val result = loader.loadInitial { generation == recommendedGeneration }
                if (
                    generation != recommendedGeneration ||
                    result is RecommendedFeedLoader.InitialResult.Stale
                ) {
                    return@launch
                }
                val success = result as RecommendedFeedLoader.InitialResult.Success
                if (generation != recommendedGeneration) return@launch
                _ui.update {
                    it.copy(
                        isLoadingRecommended = false,
                        recommendedPosts = success.posts,
                        recommendedError = null,
                        recommendedEndReached = !loader.hasContinuation(),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (generation != recommendedGeneration) return@launch
                _ui.update {
                    it.copy(
                        isLoadingRecommended = false,
                        recommendedError = e.toUserMessage(),
                    )
                }
            }
        }
    }

    /**
     * Pages the blank-Posts recommended section through the same [RecommendedFeedLoader]
     * continuation used by the initial load (client-ranked queue or server cursor).
     */
    fun loadMoreRecommended() {
        val loader = recommendedFeedLoader ?: return
        val state = _ui.value
        if (
            state.isLoadingRecommended ||
            state.isLoadingMoreRecommended ||
            state.recommendedEndReached
        ) {
            return
        }
        if (!loader.hasContinuation()) {
            _ui.update { it.copy(recommendedEndReached = true) }
            return
        }
        val generation = recommendedGeneration
        _ui.update { it.copy(isLoadingMoreRecommended = true) }
        viewModelScope.launch {
            try {
                val isCurrent = { generation == recommendedGeneration }
                val more: List<Post>? = if (loader.isClientRankedActive()) {
                    loader.loadMoreClientRanked(isCurrent)
                } else {
                    loader.loadMoreServer(isCurrent)?.posts
                }
                if (generation != recommendedGeneration) return@launch
                if (more == null) {
                    _ui.update {
                        it.copy(
                            isLoadingMoreRecommended = false,
                            recommendedEndReached = !loader.hasContinuation(),
                        )
                    }
                    return@launch
                }
                _ui.update { current ->
                    val merged = (current.recommendedPosts + more).distinctBy { it.id }
                    current.copy(
                        recommendedPosts = merged,
                        isLoadingMoreRecommended = false,
                        recommendedEndReached = !loader.hasContinuation(),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (generation != recommendedGeneration) return@launch
                _ui.update { it.copy(isLoadingMoreRecommended = false) }
            }
        }
    }

    fun search() {
        val state = _ui.value
        val trimmed = state.query.trim()
        suggestJob?.cancel()
        _ui.update {
            it.copy(
                suggestedTags = emptyList(),
                suggestedUsers = emptyList(),
                isLoadingSuggestions = false,
            )
        }
        if (trimmed.isEmpty()) {
            searchGeneration++
            _ui.update {
                it.copy(
                    isLoading = false,
                    isRefreshing = false,
                    isLoadingMoreTag = false,
                    error = null,
                    hasSearched = false,
                    tag = null,
                    tagPosts = emptyList(),
                    tagNextCursor = null,
                    posts = emptyList(),
                    users = emptyList(),
                    games = emptyList(),
                )
            }
            if (state.selectedTab == SearchTab.POSTS) {
                loadTrendingTags()
                loadRecommended()
            }
            return
        }
        recordSearch(trimmed)
        applySearch(trimmed, state.selectedTab, refreshing = false, autoRoute = true)
    }

    fun refresh() {
        val state = _ui.value
        val trimmed = state.query.trim()
        suggestJob?.cancel()
        _ui.update {
            it.copy(
                suggestedTags = emptyList(),
                suggestedUsers = emptyList(),
                isLoadingSuggestions = false,
            )
        }
        if (trimmed.isEmpty()) {
            if (state.selectedTab == SearchTab.POSTS) {
                if (!state.isLoadingTrending) {
                    _ui.update { it.copy(isRefreshing = true) }
                    loadTrendingTags(force = true)
                }
                loadRecommended(force = true)
            }
            return
        }
        applySearch(trimmed, state.selectedTab, refreshing = true, autoRoute = false)
    }

    private fun executeSearchQuery(
        trimmed: String,
        tab: SearchTab,
        refreshing: Boolean,
        autoRoute: Boolean,
    ) {
        _ui.update {
            it.copy(
                suggestedTags = emptyList(),
                suggestedUsers = emptyList(),
                isLoadingSuggestions = false,
            )
        }
        applySearch(trimmed, tab, refreshing = refreshing, autoRoute = autoRoute)
    }

    private fun applySearch(
        trimmed: String,
        requestedTab: SearchTab,
        refreshing: Boolean,
        autoRoute: Boolean,
    ) {
        var tab = requestedTab
        var apiQuery = trimmed
        if (trimmed.startsWith("@")) {
            val body = trimmed.removePrefix("@").trim()
            if (body.isEmpty() && (autoRoute || tab == SearchTab.USERS)) {
                searchGeneration++
                _ui.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        isLoadingMoreTag = false,
                        error = "ユーザー名を入力してください",
                        hasSearched = true,
                        tag = null,
                        tagPosts = emptyList(),
                        tagNextCursor = null,
                    )
                }
                return
            }
            if (body.isNotEmpty() && !body.any { it.isWhitespace() }) {
                if (autoRoute || tab == SearchTab.USERS) {
                    if (tab != SearchTab.USERS) {
                        tab = SearchTab.USERS
                        _ui.update { it.copy(selectedTab = SearchTab.USERS) }
                    }
                    apiQuery = body
                }
            }
        }
        if (tab == SearchTab.POSTS && trimmed.startsWith("#")) {
            val body = trimmed.removePrefix("#").trim()
            if (body.isEmpty()) {
                searchGeneration++
                _ui.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        isLoadingMoreTag = false,
                        error = "タグ名を入力してください",
                        hasSearched = true,
                        tag = null,
                        tagPosts = emptyList(),
                        tagNextCursor = null,
                    )
                }
                return
            }
            if (!body.any { it.isWhitespace() }) {
                searchTag(tag = body, query = trimmed, refreshing = refreshing)
                return
            }
        }
        runV2Search(trimmed = trimmed, tab = tab, apiQuery = apiQuery, refreshing = refreshing)
    }

    private fun runV2Search(
        trimmed: String,
        tab: SearchTab,
        apiQuery: String,
        refreshing: Boolean,
    ) {
        val generation = ++searchGeneration
        _ui.update {
            it.copy(
                isLoading = !refreshing,
                isRefreshing = refreshing,
                isLoadingMoreTag = false,
                error = null,
                hasSearched = true,
                tag = null,
                tagPosts = emptyList(),
                tagNextCursor = null,
            )
        }
        viewModelScope.launch {
            try {
                val response = searchRepository.search(apiQuery, tab.apiTab, PAGE_SIZE)
                _ui.update { current ->
                    if (
                        generation != searchGeneration ||
                        current.selectedTab != tab ||
                        current.query.trim() != trimmed
                    ) {
                        current
                    } else {
                        current.copy(
                            isLoading = false,
                            isRefreshing = false,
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
                    if (
                        generation != searchGeneration ||
                        current.selectedTab != tab ||
                        current.query.trim() != trimmed
                    ) {
                        current
                    } else {
                        current.copy(isLoading = false, isRefreshing = false, error = message)
                    }
                }
            }
        }
    }

    private fun searchTag(tag: String, query: String, refreshing: Boolean) {
        val generation = ++searchGeneration
        _ui.update {
            it.copy(
                isLoading = !refreshing,
                isRefreshing = refreshing,
                error = null,
                hasSearched = true,
                tag = tag,
                tagPosts = if (refreshing) it.tagPosts else emptyList(),
                tagNextCursor = if (refreshing) it.tagNextCursor else null,
                isLoadingMoreTag = false,
            )
        }
        viewModelScope.launch {
            try {
                val page = searchRepository.getTagPosts(tag, cursor = null, limit = PAGE_SIZE)
                _ui.update { current ->
                    if (
                        generation != searchGeneration ||
                        current.selectedTab != SearchTab.POSTS ||
                        current.tag != tag ||
                        current.query.trim() != query
                    ) {
                        current
                    } else {
                        current.copy(
                            isLoading = false,
                            isRefreshing = false,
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
                    if (
                        generation != searchGeneration ||
                        current.selectedTab != SearchTab.POSTS ||
                        current.tag != tag ||
                        current.query.trim() != query
                    ) {
                        current
                    } else {
                        current.copy(isLoading = false, isRefreshing = false, error = message)
                    }
                }
            }
        }
    }

    fun loadMoreTagPosts() {
        val state = _ui.value
        if (state.selectedTab != SearchTab.POSTS) return
        val tag = state.tag ?: return
        val cursor = state.tagNextCursor ?: return
        val query = state.query.trim()
        if (state.isLoading || state.isRefreshing || state.isLoadingMoreTag) return
        val generation = searchGeneration
        _ui.update { it.copy(isLoadingMoreTag = true) }
        viewModelScope.launch {
            try {
                val page = searchRepository.getTagPosts(tag, cursor = cursor, limit = PAGE_SIZE)
                _ui.update { current ->
                    if (
                        generation != searchGeneration ||
                        current.selectedTab != SearchTab.POSTS ||
                        current.tag != tag ||
                        current.query.trim() != query
                    ) {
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
                    if (
                        generation != searchGeneration ||
                        current.selectedTab != SearchTab.POSTS ||
                        current.tag != tag ||
                        current.query.trim() != query
                    ) {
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
                        recommendedPosts = state.recommendedPosts.filterNot { it.id == postId },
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
                recommendedPosts = state.recommendedPosts.map {
                    if (it.id == postId) transform(it) else it
                },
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
            initializer {
                val application = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]
                val recentSearchesStore = application?.let { RecentSearchesStore(it) }
                val app = application as? FlaxiaPulseApp
                val recommendedFeedLoader = app?.let {
                    RecommendedFeedLoader(
                        recommendationRepository = it.container.recommendationRepository,
                        authRepository = authRepository,
                        vaultManager = it.container.vaultManager,
                    )
                }
                SearchViewModel(
                    searchRepository = searchRepository,
                    postRepository = postRepository,
                    authRepository = authRepository,
                    recentSearchesStore = recentSearchesStore,
                    recommendedFeedLoader = recommendedFeedLoader,
                )
            }
        }
    }
}
