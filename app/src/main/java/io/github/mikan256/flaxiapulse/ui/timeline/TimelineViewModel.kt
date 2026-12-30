package io.github.mikan256.flaxiapulse.ui.timeline

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.mikan256.flaxiapulse.FlaxiaPulseApp
import io.github.mikan256.flaxiapulse.data.api.ApiException
import io.github.mikan256.flaxiapulse.data.api.AttachmentInput
import io.github.mikan256.flaxiapulse.data.api.Post
import io.github.mikan256.flaxiapulse.data.api.PostPage
import io.github.mikan256.flaxiapulse.data.api.UploadFileSpec
import io.github.mikan256.flaxiapulse.data.api.toUserMessage
import io.github.mikan256.flaxiapulse.data.auth.AuthState
import io.github.mikan256.flaxiapulse.data.repository.AuthRepository
import io.github.mikan256.flaxiapulse.data.repository.MediaUploader
import io.github.mikan256.flaxiapulse.data.repository.PostRepository
import io.github.mikan256.flaxiapulse.data.repository.RecommendationRepository
import io.github.mikan256.flaxiapulse.data.repository.UploadReadException
import io.github.mikan256.flaxiapulse.data.repository.UploadTooLargeException
import io.github.mikan256.flaxiapulse.data.vault.VaultDraft
import io.github.mikan256.flaxiapulse.data.vault.VaultErrorKind
import io.github.mikan256.flaxiapulse.data.vault.VaultException
import io.github.mikan256.flaxiapulse.data.vault.VaultManager
import io.github.mikan256.flaxiapulse.data.vault.VaultState
import io.github.mikan256.flaxiapulse.util.PostText
import io.github.mikan256.flaxiapulse.util.RECOMMENDATION_VECTOR_DIM
import io.github.mikan256.flaxiapulse.util.ScheduledTimeResult
import io.github.mikan256.flaxiapulse.util.UploadLimits
import io.github.mikan256.flaxiapulse.util.decodeEncodedVector
import io.github.mikan256.flaxiapulse.util.formatLocalDateTimeForSchedule
import io.github.mikan256.flaxiapulse.util.rankCandidates
import io.github.mikan256.flaxiapulse.util.validateScheduledAt
import java.io.IOException
import java.time.LocalDateTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class TimelineTab { RECOMMENDED, FOLLOWING, GLOBAL }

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
    val selectedTab: TimelineTab = TimelineTab.RECOMMENDED,
    val recommended: FeedPageState = FeedPageState(),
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
    val scheduledAt: String? = null,
    val drafts: List<VaultDraft> = emptyList(),
    val isLoadingDrafts: Boolean = false,
    val isSavingDraft: Boolean = false,
    val draftsLoaded: Boolean = false,
    val draftError: String? = null,
    val draftMessage: String? = null,
) {
    val isPosting: Boolean
        get() = composerSubmitting
}

class TimelineViewModel(
    private val postRepository: PostRepository,
    private val authRepository: AuthRepository,
    private val vaultManager: VaultManager,
    private val contentResolver: ContentResolver? = null,
    private val recommendationRepository: RecommendationRepository,
) : ViewModel() {
    val authState: StateFlow<AuthState> = authRepository.authState
    val vaultState: StateFlow<VaultState> = vaultManager.state

    private val _ui = MutableStateFlow(TimelineUiState())
    val uiState: StateFlow<TimelineUiState> = _ui.asStateFlow()

    private val pendingActions: MutableSet<String> = mutableSetOf()

    private fun uploadLimits(): UploadLimits =
        UploadLimits.forUser((authRepository.authState.value as? AuthState.LoggedIn)?.user)

    // Bumped whenever a feed refresh starts or its tab is left/reset so stale
    // responses (load-more or old tab) are ignored instead of overwriting state.
    private var recommendedGeneration = 0
    private var globalGeneration = 0
    private var followingGeneration = 0

    // Client-side ranking state for the recommended feed (logged in + unlocked Vault).
    private var recommendedQueue: ArrayDeque<Post> = ArrayDeque()
    private var recommendedCursor: String? = null
    private var recommendedSeenIds: MutableSet<String> = mutableSetOf()
    private var recommendedProfileVector: DoubleArray? = null
    private var recommendedInFlightUsesProfile = false

    private fun generationFor(tab: TimelineTab): Int = when (tab) {
        TimelineTab.RECOMMENDED -> recommendedGeneration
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
                    when (_ui.value.selectedTab) {
                        TimelineTab.FOLLOWING -> loadFollowing()
                        TimelineTab.RECOMMENDED -> maybeRefreshRecommended()
                        TimelineTab.GLOBAL -> Unit
                    }
                } else if (!loggedIn && wasLoggedIn) {
                    followingGeneration++
                    handleRecommendedProfileUnavailable()
                    _ui.update {
                        it.copy(
                            following = FeedPageState(),
                            drafts = emptyList(),
                            draftsLoaded = false,
                            isLoadingDrafts = false,
                            draftError = null,
                            draftMessage = null,
                        )
                    }
                    if (_ui.value.selectedTab == TimelineTab.RECOMMENDED) {
                        maybeRefreshRecommended()
                    }
                }
            }
        }
        viewModelScope.launch {
            vaultManager.state.collect { vault ->
                if (vault !is VaultState.Unlocked) {
                    handleRecommendedProfileUnavailable()
                    _ui.update { state ->
                        if (state.drafts.isEmpty() && !state.draftsLoaded && !state.isLoadingDrafts) {
                            state
                        } else {
                            state.copy(
                                drafts = emptyList(),
                                draftsLoaded = false,
                                isLoadingDrafts = false,
                            )
                        }
                    }
                } else if (_ui.value.selectedTab == TimelineTab.RECOMMENDED) {
                    maybeRefreshRecommended()
                }
            }
        }
        loadRecommended()
    }

    private fun maybeRefreshRecommended() {
        val feed = _ui.value.recommended
        if (feed.loaded && !feed.isLoading && !feed.isRefreshing) {
            loadRecommended()
        }
    }

    private fun hasRecommendedClientState(): Boolean =
        recommendedProfileVector != null ||
            recommendedQueue.isNotEmpty() ||
            recommendedSeenIds.isNotEmpty() ||
            recommendedCursor != null ||
            recommendedInFlightUsesProfile

    private fun clearRecommendedClientState() {
        recommendedProfileVector?.fill(0.0)
        recommendedProfileVector = null
        recommendedQueue.clear()
        recommendedSeenIds.clear()
        recommendedCursor = null
        recommendedInFlightUsesProfile = false
    }

    /**
     * Drops the in-memory recommendation profile and client-rank pagination state when the Vault
     * locks or the user logs out. If the recommended tab is visible the feed reloads in server
     * order so retained vectors are never reused while locked.
     */
    private fun handleRecommendedProfileUnavailable() {
        val hadClientState = hasRecommendedClientState()
        clearRecommendedClientState()
        if (!hadClientState) return
        val state = _ui.value
        val feed = state.recommended
        if (state.selectedTab == TimelineTab.RECOMMENDED && (feed.loaded || feed.isLoading || feed.isRefreshing)) {
            recommendedGeneration++
            _ui.update { current ->
                current.copy(
                    recommended = current.recommended.copy(
                        isLoading = false,
                        isRefreshing = false,
                        isLoadingMore = false,
                    ),
                )
            }
            loadRecommended()
        } else if (feed.loaded || feed.isLoading || feed.isRefreshing) {
            recommendedGeneration++
            _ui.update { current -> current.copy(recommended = FeedPageState()) }
        }
    }

    fun selectTab(tab: TimelineTab) {
        val previousTab = _ui.value.selectedTab
        if (previousTab != tab) {
            // Invalidate in-flight requests for the tab being left and reset its
            // loading flags so a stale response cannot land after the switch.
            when (previousTab) {
                TimelineTab.RECOMMENDED -> recommendedGeneration++
                TimelineTab.GLOBAL -> globalGeneration++
                TimelineTab.FOLLOWING -> followingGeneration++
            }
            _ui.update { state ->
                state.copy(
                    selectedTab = tab,
                    recommended = if (previousTab == TimelineTab.RECOMMENDED) {
                        state.recommended.copy(isLoading = false, isRefreshing = false, isLoadingMore = false)
                    } else {
                        state.recommended
                    },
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
            TimelineTab.RECOMMENDED -> {
                val recommended = _ui.value.recommended
                if (!recommended.loaded && !recommended.isLoading && !recommended.isRefreshing) {
                    loadRecommended()
                }
            }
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
            TimelineTab.RECOMMENDED -> loadRecommended()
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

    private fun loadRecommended() {
        val current = _ui.value.recommended
        if (current.isLoading || current.isRefreshing) return
        val generation = ++recommendedGeneration
        recommendedInFlightUsesProfile = false
        val hasPosts = current.posts.isNotEmpty()
        _ui.update { state ->
            state.copy(
                recommended = state.recommended.copy(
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
                val profileVector = if (authState.value is AuthState.LoggedIn && vaultManager.isUnlocked()) {
                    runCatchingNonCancellation { vaultManager.getRecommendationProfile() }
                        .getOrNull()
                        ?.vector
                        ?.takeIf { it.isNotEmpty() }
                        ?.toDoubleArray()
                } else {
                    null
                }
                if (generation != recommendedGeneration) return@launch
                if (profileVector != null) {
                    recommendedInFlightUsesProfile = true
                    val loadedClientRanked = loadClientRankedInitial(profileVector, generation)
                    if (generation != recommendedGeneration) return@launch
                    if (loadedClientRanked) return@launch
                    recommendedInFlightUsesProfile = false
                }
                val response = recommendationRepository.getRecommendedPosts(
                    limit = PAGE_SIZE,
                    cursor = null,
                    clientRank = false,
                )
                if (generation != recommendedGeneration) return@launch
                val posts = response.posts
                recommendedQueue.clear()
                recommendedProfileVector?.fill(0.0)
                recommendedProfileVector = null
                recommendedSeenIds.clear()
                posts.forEach { recommendedSeenIds.add(it.id) }
                recommendedCursor = response.nextCursor?.takeIf { it.isNotBlank() }
                _ui.update { state ->
                    state.copy(
                        recommended = state.recommended.applyRecommended(
                            posts = posts,
                            cursor = recommendedCursor,
                            queueNonEmpty = false,
                            reset = true,
                        ),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (generation != recommendedGeneration) return@launch
                val message = e.toUserMessage()
                _ui.update { state ->
                    val keepPosts = state.recommended.posts.isNotEmpty()
                    state.copy(
                        recommended = state.recommended.copy(
                            isLoading = false,
                            isRefreshing = false,
                            isLoadingMore = false,
                            error = if (keepPosts) null else message,
                        ),
                        message = if (keepPosts) message else state.message,
                    )
                }
            } finally {
                if (generation == recommendedGeneration) {
                    recommendedInFlightUsesProfile = false
                }
            }
        }
    }

    // Returns true when the personalized feed was committed (or the generation
    // went stale), false when the caller should fall back to the server feed.
    private suspend fun loadClientRankedInitial(
        profileVector: DoubleArray,
        generation: Int,
    ): Boolean {
        val seen = mutableSetOf<String>()
        val queue = ArrayDeque<Post>()
        var cursor: String? = null
        var attempts = 0
        var hadSuccessfulBatch = false
        while (attempts < FOR_YOU_MAX_ATTEMPTS) {
            val previousCursor = cursor
            val batch = fetchClientRankedBatch(profileVector, previousCursor, seen)
            if (generation != recommendedGeneration) return true
            if (batch == null) break
            hadSuccessfulBatch = true
            attempts++
            queue.addAll(batch.queue)
            val next = batch.nextCursor?.takeIf { it.isNotBlank() }
            cursor = if (next != null && next == previousCursor) null else next
            if (queue.size >= PAGE_SIZE || cursor == null) break
        }
        if (generation != recommendedGeneration) return true
        if (!hadSuccessfulBatch || (queue.isEmpty() && cursor == null)) return false
        val page = takeRecommendedPage(queue, seen)
        recommendedSeenIds = seen
        recommendedQueue = queue
        recommendedCursor = cursor
        recommendedProfileVector = profileVector
        _ui.update { state ->
            state.copy(
                recommended = state.recommended.applyRecommended(
                    posts = page,
                    cursor = recommendedCursor,
                    queueNonEmpty = recommendedQueue.isNotEmpty(),
                    reset = true,
                ),
            )
        }
        return true
    }

    private suspend fun fetchClientRankedBatch(
        profileVector: DoubleArray,
        cursor: String?,
        seen: Set<String>,
    ): ClientRankedBatch? {
        val response = try {
            recommendationRepository.getRecommendedPosts(
                limit = FOR_YOU_BATCH_SIZE,
                cursor = cursor,
                clientRank = true,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return null
        }
        val posts = response.posts.filter { it.id !in seen }
        val nextCursor = response.nextCursor?.takeIf { it.isNotBlank() }
        if (posts.isEmpty()) return ClientRankedBatch(emptyList(), nextCursor)
        val dim = response.vectorMeta?.dim ?: RECOMMENDATION_VECTOR_DIM
        val vectors = response.vectors.mapNotNull { (id, encoded) ->
            decodeEncodedVector(encoded, dim)?.let { id to it }
        }.toMap()
        val ranked = rankCandidates(
            items = posts,
            profile = profileVector,
            getVector = { vectors[it.id] },
            getBaseScore = { response.baseScores[it.id] ?: 0.0 },
            limit = posts.size,
            personalWeight = RECOMMENDED_PERSONAL_WEIGHT,
            mmrLambda = RECOMMENDED_MMR_LAMBDA,
            maxPerAuthor = RECOMMENDED_MAX_PER_AUTHOR,
        )
        return ClientRankedBatch(ranked, nextCursor)
    }

    private fun takeRecommendedPage(queue: ArrayDeque<Post>, seen: MutableSet<String>): List<Post> {
        val page = ArrayList<Post>(PAGE_SIZE)
        while (page.size < PAGE_SIZE && queue.isNotEmpty()) {
            val post = queue.removeFirst()
            if (!seen.add(post.id)) continue
            page.add(post)
        }
        return page
    }

    private fun loadMoreRecommended() {
        if (
            (recommendedProfileVector != null || recommendedQueue.isNotEmpty()) &&
            (!vaultManager.isUnlocked() || authState.value !is AuthState.LoggedIn)
        ) {
            handleRecommendedProfileUnavailable()
            return
        }
        val feed = _ui.value.recommended
        if (feed.isLoading || feed.isRefreshing || feed.isLoadingMore || feed.endReached) return
        if (recommendedQueue.isEmpty() && recommendedCursor == null) return
        val generation = recommendedGeneration
        _ui.update { state ->
            state.copy(recommended = state.recommended.copy(isLoadingMore = true, loadMoreError = null))
        }
        viewModelScope.launch {
            try {
                if (generation != recommendedGeneration) return@launch
                val profileVector = recommendedProfileVector
                if (profileVector != null) {
                    var page = takeRecommendedPage(recommendedQueue, recommendedSeenIds)
                    var attempts = 0
                    while (page.isEmpty() && recommendedCursor != null && attempts < FOR_YOU_MAX_ATTEMPTS) {
                        val previousCursor = recommendedCursor
                        val batch = fetchClientRankedBatch(profileVector, previousCursor, recommendedSeenIds)
                        if (generation != recommendedGeneration) return@launch
                        if (batch == null) break
                        attempts++
                        recommendedQueue.addAll(batch.queue)
                        val next = batch.nextCursor?.takeIf { it.isNotBlank() }
                        if (batch.queue.isEmpty() && (next == null || next == previousCursor)) {
                            recommendedCursor = null
                            page = takeRecommendedPage(recommendedQueue, recommendedSeenIds)
                            break
                        }
                        recommendedCursor = next
                        page = takeRecommendedPage(recommendedQueue, recommendedSeenIds)
                    }
                    if (generation != recommendedGeneration) return@launch
                    _ui.update { state ->
                        val current = state.recommended
                        val nextCursor = recommendNextCursor()
                        val merged = if (page.isEmpty()) {
                            current.posts
                        } else {
                            (current.posts + page).distinctBy { it.id }
                        }
                        state.copy(
                            recommended = current.copy(
                                posts = merged,
                                nextCursor = nextCursor,
                                endReached = nextCursor == null,
                                isLoadingMore = false,
                                loadMoreError = null,
                            ),
                        )
                    }
                    return@launch
                }
                val cursor = recommendedCursor ?: run {
                    _ui.update { state ->
                        state.copy(recommended = state.recommended.copy(isLoadingMore = false))
                    }
                    return@launch
                }
                val response = recommendationRepository.getRecommendedPosts(
                    limit = PAGE_SIZE,
                    cursor = cursor,
                    clientRank = false,
                )
                if (generation != recommendedGeneration) return@launch
                val newPosts = response.posts.filter { it.id !in recommendedSeenIds }
                newPosts.forEach { recommendedSeenIds.add(it.id) }
                recommendedCursor = response.nextCursor?.takeIf { it.isNotBlank() }
                _ui.update { state ->
                    state.copy(
                        recommended = state.recommended.applyRecommended(
                            posts = newPosts,
                            cursor = recommendedCursor,
                            queueNonEmpty = false,
                            reset = false,
                        ),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (generation != recommendedGeneration) return@launch
                val message = e.toUserMessage()
                if (recommendedProfileVector != null) {
                    // Client-ranked load-more keeps the existing feed silently.
                    _ui.update { state ->
                        state.copy(recommended = state.recommended.copy(isLoadingMore = false))
                    }
                } else {
                    _ui.update { state ->
                        state.copy(
                            recommended = state.recommended.copy(
                                isLoadingMore = false,
                                loadMoreError = message,
                            ),
                        )
                    }
                }
            }
        }
    }

    private fun recommendNextCursor(): String? =
        recommendedCursor ?: if (recommendedQueue.isNotEmpty()) QUEUE_CURSOR_SENTINEL else null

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
        if (tab == TimelineTab.RECOMMENDED) {
            loadMoreRecommended()
            return
        }
        if (tab == TimelineTab.FOLLOWING && !_ui.value.isLoggedIn) return
        val feed = when (tab) {
            TimelineTab.GLOBAL -> _ui.value.global
            TimelineTab.FOLLOWING -> _ui.value.following
            TimelineTab.RECOMMENDED -> return
        }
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
                recommended = state.recommended.copy(posts = state.recommended.posts.map { if (it.id == postId) transform(it) else it }),
                global = state.global.copy(posts = state.global.posts.map { if (it.id == postId) transform(it) else it }),
                following = state.following.copy(posts = state.following.posts.map { if (it.id == postId) transform(it) else it }),
            )
        }
        recommendedQueue = ArrayDeque(recommendedQueue.map { if (it.id == postId) transform(it) else it })
    }

    private fun removePost(postId: String) {
        _ui.update { state ->
            state.copy(
                recommended = state.recommended.copy(posts = state.recommended.posts.filterNot { it.id == postId }),
                global = state.global.copy(posts = state.global.posts.filterNot { it.id == postId }),
                following = state.following.copy(posts = state.following.posts.filterNot { it.id == postId }),
            )
        }
        recommendedQueue = ArrayDeque(recommendedQueue.filterNot { it.id == postId })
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
                    scheduledAt = null,
                    draftError = null,
                    draftMessage = null,
                )
            }
        }
    }

    fun closeComposer() {
        if (!_ui.value.composerSubmitting && !_ui.value.isSavingDraft) {
            _ui.update {
                it.copy(
                    composerOpen = false,
                    composerError = null,
                    draftError = null,
                    draftMessage = null,
                )
            }
        }
    }

    fun onComposerTextChange(text: String) {
        if (_ui.value.isSavingDraft) return
        _ui.update {
            it.copy(
                composerText = text,
                composerError = null,
                draftError = null,
                draftMessage = null,
            )
        }
    }

    fun addComposerFiles(uris: List<Uri>) {
        if (uris.isEmpty() || _ui.value.composerSubmitting || _ui.value.isSavingDraft) return
        val resolver = contentResolver
        if (resolver == null) {
            val error = "ファイルを読み込めませんでした"
            _ui.update { it.copy(composerError = error, message = error) }
            return
        }
        val limits = uploadLimits()
        val maxFileMb = limits.maxFileBytes / MB
        val maxTotalMb = limits.maxTotalBytes / MB
        val updated = _ui.value.composerAttachments.toMutableList()
        var totalBytes = updated.sumOf { it.sizeBytes ?: 0L }
        var errorMessage: String? = null
        for (uri in uris) {
            val uriString = uri.toString()
            if (updated.any { it.uri == uriString }) continue
            if (updated.size >= limits.maxAttachments) {
                errorMessage = "添付は最大${limits.maxAttachments}件までです"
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
            if (size != null && size > limits.maxFileBytes) {
                errorMessage = "ファイルサイズが大きすぎます（最大${maxFileMb}MB）"
                continue
            }
            if (size != null && totalBytes + size > limits.maxTotalBytes) {
                errorMessage = "添付の合計サイズが大きすぎます（最大${maxTotalMb}MB）"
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
            if (size != null) totalBytes += size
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
        if (_ui.value.isSavingDraft) return
        _ui.update { state ->
            state.copy(
                composerAttachments = state.composerAttachments.filterNot { it.uri == uri },
                composerError = null,
            )
        }
    }

    fun updateScheduledAt(dateTime: LocalDateTime?) {
        if (_ui.value.composerSubmitting || _ui.value.isSavingDraft) return
        if (dateTime == null) {
            _ui.update { it.copy(scheduledAt = null, composerError = null) }
            return
        }
        val formatted = formatLocalDateTimeForSchedule(dateTime)
        when (val result = validateScheduledAt(formatted)) {
            is ScheduledTimeResult.Valid -> {
                _ui.update { it.copy(scheduledAt = result.isoUtc, composerError = null) }
            }
            is ScheduledTimeResult.Invalid -> {
                _ui.update { it.copy(scheduledAt = null, composerError = result.message) }
            }
        }
    }

    fun clearScheduledAt() {
        updateScheduledAt(null)
    }

    fun submitPost() {
        val text = _ui.value.composerText
        val error = PostText.validationError(text)
        if (error != null) {
            _ui.update { it.copy(composerError = error) }
            return
        }
        if (_ui.value.composerSubmitting || _ui.value.isSavingDraft) return
        val files = _ui.value.composerAttachments
        val limits = uploadLimits()
        val maxFileMb = limits.maxFileBytes / MB
        val maxTotalMb = limits.maxTotalBytes / MB
        if (files.any { (it.sizeBytes ?: 0L) > limits.maxFileBytes }) {
            _ui.update { it.copy(composerError = "ファイルサイズが大きすぎます（最大${maxFileMb}MB）") }
            return
        }
        val knownTotalBytes = files.sumOf { it.sizeBytes ?: 0L }
        if (knownTotalBytes > limits.maxTotalBytes) {
            _ui.update { it.copy(composerError = "添付の合計サイズが大きすぎます（最大${maxTotalMb}MB）") }
            return
        }
        val rawScheduledAt = _ui.value.scheduledAt
        val scheduledAt: String? = if (rawScheduledAt != null) {
            when (val result = validateScheduledAt(rawScheduledAt)) {
                is ScheduledTimeResult.Valid -> result.isoUtc
                is ScheduledTimeResult.Invalid -> {
                    _ui.update { it.copy(composerError = result.message) }
                    return
                }
            }
        } else {
            null
        }
        val isScheduled = scheduledAt != null
        _ui.update { it.copy(composerSubmitting = true, composerError = null) }
        viewModelScope.launch {
            try {
                if (files.isEmpty()) {
                    if (scheduledAt != null) {
                        postRepository.createScheduledPost(text, scheduledAt)
                    } else {
                        postRepository.createPost(text)
                    }
                } else {
                    val resolver = contentResolver ?: throw UploadReadException("No content resolver")
                    val prepared = postRepository.preparePostUpload(
                        files.map { UploadFileSpec(filename = it.filename, contentType = it.contentType) },
                    )
                    val uploader = MediaUploader(postRepository)
                    withContext(Dispatchers.IO) {
                        prepared.uploads.forEachIndexed { index, upload ->
                            val file = files.getOrNull(index) ?: throw UploadReadException("Missing attachment")
                            uploader.upload(
                                uploadUrl = upload.uploadUrl,
                                contentType = file.contentType,
                                declaredSize = file.sizeBytes,
                                maxFileBytes = limits.maxFileBytes,
                            ) { resolver.openInputStream(Uri.parse(file.uri)) }
                        }
                    }
                    postRepository.commitPost(
                        postId = prepared.postId,
                        text = text,
                        attachments = prepared.uploads.map {
                            AttachmentInput(key = it.key, kind = it.kind)
                        },
                        scheduledAt = scheduledAt,
                    )
                }
                _ui.update {
                    it.copy(
                        composerOpen = false,
                        composerText = "",
                        composerAttachments = emptyList(),
                        scheduledAt = null,
                        composerSubmitting = false,
                        composerError = null,
                        message = if (isScheduled) "予約投稿しました" else "投稿しました",
                    )
                }
                if (!isScheduled) {
                    when (_ui.value.selectedTab) {
                        TimelineTab.RECOMMENDED -> loadRecommended()
                        TimelineTab.GLOBAL -> loadGlobal()
                        TimelineTab.FOLLOWING -> loadFollowing()
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: UploadTooLargeException) {
                _ui.update { it.copy(composerError = "ファイルサイズが大きすぎます（最大${maxFileMb}MB）") }
            } catch (e: UploadReadException) {
                _ui.update { it.copy(composerError = "ファイルを読み込めませんでした") }
            } catch (e: IOException) {
                _ui.update { it.copy(composerError = e.toUserMessage()) }
            } catch (e: Exception) {
                _ui.update { it.copy(composerError = e.toUserMessage()) }
            } finally {
                _ui.update { state ->
                    if (state.composerSubmitting) state.copy(composerSubmitting = false) else state
                }
            }
        }
    }

    // ─── Drafts (Vault) ─────────────────────────────────────────────────────

    fun refreshDrafts() {
        if (_ui.value.isLoadingDrafts || _ui.value.isSavingDraft) return
        if (!_ui.value.isLoggedIn) {
            _ui.update {
                it.copy(
                    drafts = emptyList(),
                    draftsLoaded = true,
                    isLoadingDrafts = false,
                    draftError = DRAFT_LOGIN_REQUIRED,
                    draftMessage = null,
                )
            }
            return
        }
        if (!vaultManager.isUnlocked()) {
            _ui.update {
                it.copy(
                    drafts = emptyList(),
                    draftsLoaded = true,
                    isLoadingDrafts = false,
                    draftError = DRAFT_NEED_UNLOCK,
                    draftMessage = null,
                )
            }
            return
        }
        _ui.update {
            it.copy(
                isLoadingDrafts = true,
                draftError = null,
                draftMessage = null,
            )
        }
        viewModelScope.launch {
            try {
                val drafts = vaultManager.listDrafts()
                _ui.update {
                    it.copy(
                        drafts = drafts,
                        draftsLoaded = true,
                        draftError = null,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: VaultException) {
                if (e.kind == VaultErrorKind.KEY_CHANGED) {
                    vaultManager.lock()
                }
                _ui.update { state ->
                    state.copy(
                        drafts = if (isVaultLockingError(e.kind)) emptyList() else state.drafts,
                        draftsLoaded = true,
                        draftError = e.message,
                        draftMessage = null,
                    )
                }
            } catch (e: ApiException) {
                _ui.update {
                    it.copy(
                        draftsLoaded = true,
                        draftError = e.toUserMessage(),
                        draftMessage = null,
                    )
                }
            } catch (e: IOException) {
                _ui.update {
                    it.copy(
                        draftsLoaded = true,
                        draftError = DRAFT_NETWORK_ERROR,
                        draftMessage = null,
                    )
                }
            } catch (e: Exception) {
                _ui.update {
                    it.copy(
                        draftsLoaded = true,
                        draftError = DRAFT_LOAD_ERROR,
                        draftMessage = null,
                    )
                }
            } finally {
                _ui.update { state ->
                    if (state.isLoadingDrafts) state.copy(isLoadingDrafts = false) else state
                }
            }
        }
    }

    fun saveCurrentAsDraft(visibility: String = "public") {
        val current = _ui.value
        if (current.isSavingDraft || current.composerSubmitting) return
        if (current.composerText.isBlank()) {
            _ui.update { it.copy(draftError = DRAFT_BLANK, draftMessage = null) }
            return
        }
        if (!current.isLoggedIn) {
            _ui.update { it.copy(draftError = DRAFT_LOGIN_REQUIRED, draftMessage = null) }
            return
        }
        if (!vaultManager.isUnlocked()) {
            _ui.update { it.copy(draftError = DRAFT_NEED_UNLOCK, draftMessage = null) }
            return
        }
        val text = current.composerText
        val hadAttachments = current.composerAttachments.isNotEmpty()
        _ui.update {
            it.copy(
                isSavingDraft = true,
                draftError = null,
                draftMessage = null,
            )
        }
        viewModelScope.launch {
            try {
                val existingDrafts = if (current.draftsLoaded) {
                    current.drafts
                } else {
                    vaultManager.listDrafts()
                }
                if (existingDrafts.size >= MAX_DRAFTS) {
                    _ui.update {
                        it.copy(
                            drafts = existingDrafts,
                            draftsLoaded = true,
                            draftError = DRAFT_LIMIT,
                        )
                    }
                    return@launch
                }
                val draft = VaultDraft(
                    id = vaultManager.newDraftId(),
                    text = text,
                    savedAt = System.currentTimeMillis(),
                    visibility = visibility,
                )
                val saved = vaultManager.saveDraft(draft)
                val refreshedDrafts = try {
                    vaultManager.listDrafts()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
                val updatedDrafts = refreshedDrafts ?: (
                    listOf(saved) + existingDrafts.filterNot { it.id == saved.id }
                    ).sortedByDescending { it.savedAt }.take(MAX_DRAFTS)
                val savedNotice = if (hadAttachments) DRAFT_SAVED_WITH_NOTE else DRAFT_SAVED
                _ui.update {
                    it.copy(
                        drafts = updatedDrafts,
                        draftsLoaded = true,
                        composerOpen = false,
                        composerText = "",
                        composerAttachments = emptyList(),
                        scheduledAt = null,
                        composerError = null,
                        draftError = null,
                        draftMessage = savedNotice,
                        message = savedNotice,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: VaultException) {
                if (e.kind == VaultErrorKind.KEY_CHANGED) {
                    vaultManager.lock()
                }
                _ui.update { state ->
                    state.copy(
                        drafts = if (isVaultLockingError(e.kind)) emptyList() else state.drafts,
                        draftError = e.message,
                        draftMessage = null,
                    )
                }
            } catch (e: ApiException) {
                _ui.update { it.copy(draftError = e.toUserMessage(), draftMessage = null) }
            } catch (e: IOException) {
                _ui.update { it.copy(draftError = DRAFT_NETWORK_ERROR, draftMessage = null) }
            } catch (e: Exception) {
                _ui.update { it.copy(draftError = DRAFT_SAVE_ERROR, draftMessage = null) }
            } finally {
                _ui.update { state ->
                    if (state.isSavingDraft) state.copy(isSavingDraft = false) else state
                }
            }
        }
    }

    fun loadDraft(draft: VaultDraft) {
        val current = _ui.value
        if (current.composerSubmitting || current.isSavingDraft) return
        val visibility = draft.visibility.trim().lowercase()
        if (visibility != "public") {
            _ui.update {
                it.copy(
                    draftError = DRAFT_VISIBILITY_BLOCKED.format(draftVisibilityLabel(visibility)),
                    draftMessage = null,
                )
            }
            return
        }
        _ui.update {
            it.copy(
                composerOpen = true,
                composerText = draft.text,
                composerAttachments = emptyList(),
                scheduledAt = null,
                composerError = null,
                draftError = null,
                draftMessage = DRAFT_LOADED,
            )
        }
    }

    private fun draftVisibilityLabel(visibility: String): String = when (visibility) {
        "unlisted" -> "限定公開"
        "direct" -> "ダイレクト"
        else -> "非公開"
    }

    fun deleteDraft(id: String) {
        val key = "draft:delete:$id"
        if (!pendingActions.add(key)) return
        if (!vaultManager.isUnlocked()) {
            pendingActions.remove(key)
            _ui.update { it.copy(draftError = DRAFT_NEED_UNLOCK, draftMessage = null) }
            return
        }
        _ui.update { it.copy(draftError = null, draftMessage = null) }
        viewModelScope.launch {
            try {
                vaultManager.deleteDraft(id)
                _ui.update { state ->
                    state.copy(
                        drafts = state.drafts.filterNot { it.id == id },
                        draftsLoaded = true,
                        draftError = null,
                        draftMessage = DRAFT_DELETED,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: VaultException) {
                if (e.kind == VaultErrorKind.KEY_CHANGED) {
                    vaultManager.lock()
                }
                _ui.update { state ->
                    state.copy(
                        drafts = if (isVaultLockingError(e.kind)) emptyList() else state.drafts,
                        draftError = e.message,
                        draftMessage = null,
                    )
                }
            } catch (e: ApiException) {
                _ui.update { it.copy(draftError = e.toUserMessage(), draftMessage = null) }
            } catch (e: IOException) {
                _ui.update { it.copy(draftError = DRAFT_NETWORK_ERROR, draftMessage = null) }
            } catch (e: Exception) {
                _ui.update { it.copy(draftError = DRAFT_DELETE_ERROR, draftMessage = null) }
            } finally {
                pendingActions.remove(key)
            }
        }
    }

    fun deleteAllDrafts() {
        val key = "draft:delete-all"
        if (!pendingActions.add(key)) return
        if (!vaultManager.isUnlocked()) {
            pendingActions.remove(key)
            _ui.update { it.copy(draftError = DRAFT_NEED_UNLOCK, draftMessage = null) }
            return
        }
        _ui.update { it.copy(draftError = null, draftMessage = null) }
        viewModelScope.launch {
            try {
                vaultManager.deleteAllDrafts()
                _ui.update {
                    it.copy(
                        drafts = emptyList(),
                        draftsLoaded = true,
                        draftError = null,
                        draftMessage = DRAFT_DELETED_ALL,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: VaultException) {
                if (e.kind == VaultErrorKind.KEY_CHANGED) {
                    vaultManager.lock()
                }
                _ui.update { state ->
                    state.copy(
                        drafts = if (isVaultLockingError(e.kind)) emptyList() else state.drafts,
                        draftError = e.message,
                        draftMessage = null,
                    )
                }
            } catch (e: ApiException) {
                _ui.update { it.copy(draftError = e.toUserMessage(), draftMessage = null) }
            } catch (e: IOException) {
                _ui.update { it.copy(draftError = DRAFT_NETWORK_ERROR, draftMessage = null) }
            } catch (e: Exception) {
                _ui.update { it.copy(draftError = DRAFT_DELETE_ERROR, draftMessage = null) }
            } finally {
                pendingActions.remove(key)
            }
        }
    }

    fun clearDraftError() {
        _ui.update { state ->
            if (state.draftError == null) state else state.copy(draftError = null)
        }
    }

    fun consumeDraftMessage() {
        _ui.update { state ->
            if (state.draftMessage == null) state else state.copy(draftMessage = null)
        }
    }

    private fun isVaultLockingError(kind: VaultErrorKind): Boolean =
        kind == VaultErrorKind.KEY_CHANGED || kind == VaultErrorKind.LOCKED

    fun consumeMessage() {
        _ui.update { it.copy(message = null) }
    }

    fun consumeNavigateToAccount() {
        _ui.update { it.copy(navigateToAccount = false) }
    }

    companion object {
        private const val PAGE_SIZE = 20
        private const val FOR_YOU_BATCH_SIZE = 40
        private const val FOR_YOU_MAX_ATTEMPTS = 4
        private const val RECOMMENDED_PERSONAL_WEIGHT = 0.45
        private const val RECOMMENDED_MMR_LAMBDA = 0.75
        private const val RECOMMENDED_MAX_PER_AUTHOR = 2
        private const val MB = 1024L * 1024L
        private const val MAX_DRAFTS = 20

        private const val DRAFT_NEED_UNLOCK = "下書きの保存・読み込みには Vault のロック解除が必要です"
        private const val DRAFT_BLANK = "下書きする内容を入力してください"
        private const val DRAFT_LIMIT = "下書きは最大20件までです"
        private const val DRAFT_LOGIN_REQUIRED = "下書きを利用するにはログインが必要です"
        private const val DRAFT_SAVED = "下書きを保存しました"
        private const val DRAFT_SAVED_WITH_NOTE = "下書きを保存しました。添付ファイルは下書きに保存されません"
        private const val DRAFT_LOADED = "下書きを読み込みました"
        private const val DRAFT_DELETED = "下書きを削除しました"
        private const val DRAFT_DELETED_ALL = "下書きをすべて削除しました"
        private const val DRAFT_LOAD_ERROR = "下書きの読み込みに失敗しました"
        private const val DRAFT_SAVE_ERROR = "下書きの保存に失敗しました"
        private const val DRAFT_DELETE_ERROR = "下書きの削除に失敗しました"
        private const val DRAFT_NETWORK_ERROR = "ネットワークエラーが発生しました。接続を確認してください"
        private const val DRAFT_VISIBILITY_BLOCKED =
            "公開範囲が「%s」の下書きはこのアプリでは読み込めません（Web版で編集してください）"

        fun factory(
            postRepository: PostRepository,
            authRepository: AuthRepository,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val application = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]
                val app = application as? FlaxiaPulseApp
                    ?: error("TimelineViewModel requires FlaxiaPulseApp")
                TimelineViewModel(
                    postRepository = postRepository,
                    authRepository = authRepository,
                    vaultManager = app.container.vaultManager,
                    contentResolver = app.contentResolver,
                    recommendationRepository = app.container.recommendationRepository,
                )
            }
        }
    }
}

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

private fun FeedPageState.applyRecommended(
    posts: List<Post>,
    cursor: String?,
    queueNonEmpty: Boolean,
    reset: Boolean,
): FeedPageState {
    val nextCursor = cursor?.takeIf { it.isNotBlank() }
        ?: if (queueNonEmpty) QUEUE_CURSOR_SENTINEL else null
    val next = if (reset) posts else (this.posts + posts)
    val merged = next.distinctBy { it.id }
    return copy(
        posts = merged,
        nextCursor = nextCursor,
        endReached = nextCursor == null,
        isLoading = false,
        isRefreshing = false,
        isLoadingMore = false,
        error = null,
        loadMoreError = null,
        loaded = true,
    )
}

private const val QUEUE_CURSOR_SENTINEL = "__recommended_queue__"

private data class ClientRankedBatch(
    val queue: List<Post>,
    val nextCursor: String?,
)

private suspend fun <T> runCatchingNonCancellation(block: suspend () -> T): Result<T> =
    try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

private fun TimelineUiState.updateFeed(
    tab: TimelineTab,
    transform: (FeedPageState) -> FeedPageState,
): TimelineUiState = when (tab) {
    TimelineTab.RECOMMENDED -> copy(recommended = transform(recommended))
    TimelineTab.GLOBAL -> copy(global = transform(global))
    TimelineTab.FOLLOWING -> copy(following = transform(following))
}
