package io.github.mikan256.flaxiapulse.data.repository

import io.github.mikan256.flaxiapulse.data.api.Post
import io.github.mikan256.flaxiapulse.data.auth.AuthState
import io.github.mikan256.flaxiapulse.data.vault.VaultManager
import io.github.mikan256.flaxiapulse.util.RECOMMENDATION_VECTOR_DIM
import io.github.mikan256.flaxiapulse.util.decodeEncodedVector
import io.github.mikan256.flaxiapulse.util.rankCandidates
import kotlinx.coroutines.CancellationException

/**
 * Shared recommended-feed loading, client-side ranking and server-order fallback.
 *
 * Extracted from [io.github.mikan256.flaxiapulse.ui.timeline.TimelineViewModel] so the Search
 * screen's recommended section uses the exact same behavior as Timeline's おすすめ tab:
 *
 * - Logged in + unlocked Vault + a usable recommendation profile: fetch candidate batches with
 *   `client_rank=1`, rank them on-device (cosine + base score + MMR + per-author cap) and page
 *   through an in-memory queue.
 * - Logged out / Vault locked / profile missing or ranking unavailable: plain server-order feed.
 *
 * The loader owns the continuation state (ranked queue, cursor, seen ids, profile vector). Each
 * screen/ViewModel should own its own instance; the class is not an AppContainer singleton because
 * the continuation is screen-scoped. Generation/staleness guards stay in the ViewModel and are
 * supplied through [isCurrent].
 */
class RecommendedFeedLoader(
    private val recommendationRepository: RecommendationRepository,
    private val authRepository: AuthRepository,
    private val vaultManager: VaultManager,
) {
    // Client-ranking pagination state. Only committed by the latest generation so a stale
    // initial load never overwrites the continuation of a newer one.
    private val queue: ArrayDeque<Post> = ArrayDeque()
    private var cursor: String? = null
    private val seenIds: MutableSet<String> = mutableSetOf()
    private var profileVector: DoubleArray? = null
    private var inFlightUsesProfile = false

    /** Result of a full initial load. [Stale] means the generation went stale mid-load. */
    sealed interface InitialResult {
        data class Success(
            val posts: List<Post>,
            val cursor: String?,
            val queueNonEmpty: Boolean,
            val clientRanked: Boolean,
        ) : InitialResult

        data object Stale : InitialResult
    }

    /** A page of additional posts for the server-order continuation. */
    data class ServerMore(
        val posts: List<Post>,
        val cursor: String?,
    )

    /** True while a personalized (client-ranked) continuation is active. */
    fun isClientRankedActive(): Boolean = profileVector != null

    /** True when there is a ranked queue or a server cursor to continue from. */
    fun hasContinuation(): Boolean = queue.isNotEmpty() || cursor != null

    /** True when the ranked queue still holds posts not yet emitted. */
    fun hasQueuedPosts(): Boolean = queue.isNotEmpty()

    /** Raw continuation cursor (server cursor or the cursor used to fetch more batches). */
    val continuationCursor: String?
        get() = cursor

    /**
     * Mirrors the Timeline guard: a personalized session exists but auth/Vault dropped, so the
     * caller must discard client state and reload in server order.
     */
    fun isPersonalizedSessionBlocked(): Boolean =
        (profileVector != null || queue.isNotEmpty()) && !canUsePersonalization()

    fun canUsePersonalization(): Boolean =
        authRepository.authState.value is AuthState.LoggedIn && vaultManager.isUnlocked()

    fun hasClientState(): Boolean =
        profileVector != null ||
            queue.isNotEmpty() ||
            seenIds.isNotEmpty() ||
            cursor != null ||
            inFlightUsesProfile

    /** Zeroes the profile vector and drops all continuation state (logout / Vault lock). */
    fun resetClientState() {
        profileVector?.fill(0.0)
        profileVector = null
        queue.clear()
        seenIds.clear()
        cursor = null
        inFlightUsesProfile = false
    }

    /** Mirrors the old `recommendedInFlightUsesProfile = false` reset in the ViewModel finally. */
    fun finishInitial() {
        inFlightUsesProfile = false
    }

    private suspend fun fetchProfileVector(): DoubleArray? {
        if (!canUsePersonalization()) return null
        return runCatchingNonCancellation { vaultManager.getRecommendationProfile() }
            .getOrNull()
            ?.vector
            ?.takeIf { it.isNotEmpty() }
            ?.toDoubleArray()
    }

    /**
     * Loads the first page of the recommended feed, trying on-device ranking first and falling
     * back to server order. Does not touch UI state; the caller maps [InitialResult.Success].
     */
    suspend fun loadInitial(isCurrent: () -> Boolean): InitialResult {
        inFlightUsesProfile = false
        val profileVector = fetchProfileVector()
        if (!isCurrent()) return InitialResult.Stale

        if (profileVector != null) {
            inFlightUsesProfile = true
            val client = loadClientRankedInitial(profileVector, isCurrent)
            if (!isCurrent() || client is ClientInitial.Stale) return InitialResult.Stale
            if (client is ClientInitial.Committed) {
                inFlightUsesProfile = false
                return InitialResult.Success(
                    posts = client.page,
                    cursor = cursor,
                    queueNonEmpty = queue.isNotEmpty(),
                    clientRanked = true,
                )
            }
            // Client ranking unavailable / empty: fall through to the server feed.
            inFlightUsesProfile = false
        }

        val response = recommendationRepository.getRecommendedPosts(
            limit = PAGE_SIZE,
            cursor = null,
            clientRank = false,
        )
        if (!isCurrent()) return InitialResult.Stale

        val posts = response.posts
        queue.clear()
        this.profileVector?.fill(0.0)
        this.profileVector = null
        seenIds.clear()
        posts.forEach { seenIds.add(it.id) }
        cursor = response.nextCursor?.takeIf { it.isNotBlank() }
        return InitialResult.Success(
            posts = posts,
            cursor = cursor,
            queueNonEmpty = false,
            clientRanked = false,
        )
    }

    private sealed interface ClientInitial {
        data class Committed(val page: List<Post>) : ClientInitial
        data object Fallback : ClientInitial
        data object Stale : ClientInitial
    }

    // Returns Committed when the personalized first page was built and continuation state
    // committed, Fallback when the caller should use the server feed, Stale when the generation
    // changed mid-load.
    private suspend fun loadClientRankedInitial(
        profileVector: DoubleArray,
        isCurrent: () -> Boolean,
    ): ClientInitial {
        val seen = mutableSetOf<String>()
        val localQueue = ArrayDeque<Post>()
        var localCursor: String? = null
        var attempts = 0
        var hadSuccessfulBatch = false
        while (attempts < FOR_YOU_MAX_ATTEMPTS) {
            val previousCursor = localCursor
            val batch = fetchClientRankedBatch(profileVector, previousCursor, seen)
            if (!isCurrent()) return ClientInitial.Stale
            if (batch == null) break
            hadSuccessfulBatch = true
            attempts++
            localQueue.addAll(batch.queue)
            val next = batch.nextCursor?.takeIf { it.isNotBlank() }
            localCursor = if (next != null && next == previousCursor) null else next
            if (localQueue.size >= PAGE_SIZE || localCursor == null) break
        }
        if (!isCurrent()) return ClientInitial.Stale
        if (!hadSuccessfulBatch || (localQueue.isEmpty() && localCursor == null)) {
            return ClientInitial.Fallback
        }
        val page = takeRecommendedPage(localQueue, seen)
        seenIds.clear()
        seenIds.addAll(seen)
        queue.clear()
        queue.addAll(localQueue)
        cursor = localCursor
        this.profileVector?.fill(0.0)
        this.profileVector = profileVector
        return ClientInitial.Committed(page)
    }

    private data class ClientRankedBatch(
        val queue: List<Post>,
        val nextCursor: String?,
    )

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

    /**
     * Produces the next client-ranked page, fetching more batches when the in-memory queue runs
     * dry. Returns null when the generation went stale; an empty list means the current page is
     * empty but the feed should keep its existing posts.
     */
    suspend fun loadMoreClientRanked(isCurrent: () -> Boolean): List<Post>? {
        val profile = profileVector ?: return null
        var page = takeRecommendedPage(queue, seenIds)
        var attempts = 0
        while (page.isEmpty() && cursor != null && attempts < FOR_YOU_MAX_ATTEMPTS) {
            val previousCursor = cursor
            val batch = fetchClientRankedBatch(profile, previousCursor, seenIds)
            if (!isCurrent()) return null
            if (batch == null) break
            attempts++
            queue.addAll(batch.queue)
            val next = batch.nextCursor?.takeIf { it.isNotBlank() }
            if (batch.queue.isEmpty() && (next == null || next == previousCursor)) {
                cursor = null
                page = takeRecommendedPage(queue, seenIds)
                break
            }
            cursor = next
            page = takeRecommendedPage(queue, seenIds)
        }
        if (!isCurrent()) return null
        return page
    }

    /** Fetches the next server-order page. Returns null when stale or when no cursor exists. */
    suspend fun loadMoreServer(isCurrent: () -> Boolean): ServerMore? {
        val currentCursor = cursor ?: return null
        val response = recommendationRepository.getRecommendedPosts(
            limit = PAGE_SIZE,
            cursor = currentCursor,
            clientRank = false,
        )
        if (!isCurrent()) return null
        val newPosts = response.posts.filter { it.id !in seenIds }
        newPosts.forEach { seenIds.add(it.id) }
        cursor = response.nextCursor?.takeIf { it.isNotBlank() }
        return ServerMore(posts = newPosts, cursor = cursor)
    }

    companion object {
        const val PAGE_SIZE = 20
        private const val FOR_YOU_BATCH_SIZE = 40
        private const val FOR_YOU_MAX_ATTEMPTS = 4
        private const val RECOMMENDED_PERSONAL_WEIGHT = 0.45
        private const val RECOMMENDED_MMR_LAMBDA = 0.75
        private const val RECOMMENDED_MAX_PER_AUTHOR = 2
    }
}

private suspend fun <T> runCatchingNonCancellation(block: suspend () -> T): Result<T> =
    try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
