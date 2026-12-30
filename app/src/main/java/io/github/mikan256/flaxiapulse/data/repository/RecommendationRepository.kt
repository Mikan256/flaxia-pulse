package io.github.mikan256.flaxiapulse.data.repository

import io.github.mikan256.flaxiapulse.data.api.FlaxiaApi
import io.github.mikan256.flaxiapulse.data.api.ProfileSourcesResponse
import io.github.mikan256.flaxiapulse.data.api.RecommendedPostsResponse
import io.github.mikan256.flaxiapulse.data.api.getRecommendationProfileSources
import io.github.mikan256.flaxiapulse.data.api.getRecommendedPosts
import io.github.mikan256.flaxiapulse.data.auth.AuthManager

class RecommendationRepository(
    private val api: FlaxiaApi,
    private val authManager: AuthManager,
) {
    // The endpoint supports optional auth (cookies are attached by the cookie jar), so anonymous
    // recommended feeds keep working without clearing the session on a 401.
    suspend fun getRecommendedPosts(
        limit: Int = 20,
        cursor: String? = null,
        clientRank: Boolean = false,
    ): RecommendedPostsResponse = api.getRecommendedPosts(limit = limit, cursor = cursor, clientRank = clientRank)

    suspend fun getProfileSources(): ProfileSourcesResponse =
        authedCall(authManager) { api.getRecommendationProfileSources() }
}
