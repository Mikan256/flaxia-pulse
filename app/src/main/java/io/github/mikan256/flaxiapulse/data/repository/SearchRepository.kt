package io.github.mikan256.flaxiapulse.data.repository

import io.github.mikan256.flaxiapulse.data.api.FlaxiaApi
import io.github.mikan256.flaxiapulse.data.api.SearchResponse
import io.github.mikan256.flaxiapulse.data.api.SuggestedTag
import io.github.mikan256.flaxiapulse.data.api.TagPostsPage
import io.github.mikan256.flaxiapulse.data.api.TrendingTag
import io.github.mikan256.flaxiapulse.data.api.User
import io.github.mikan256.flaxiapulse.data.api.getTagPosts
import io.github.mikan256.flaxiapulse.data.api.getTagSuggestions
import io.github.mikan256.flaxiapulse.data.api.getTrendingTags
import io.github.mikan256.flaxiapulse.data.api.getUserSuggestions
import io.github.mikan256.flaxiapulse.data.api.searchV2

class SearchRepository(private val api: FlaxiaApi) {
    suspend fun search(
        query: String,
        tab: String = "posts",
        limit: Int = 20,
    ): SearchResponse = api.searchV2(query, tab, limit)

    suspend fun getTagPosts(
        tag: String,
        cursor: String? = null,
        limit: Int = 20,
    ): TagPostsPage = api.getTagPosts(tag, cursor, limit)

    suspend fun trendingTags(recentCount: Int = 100): List<TrendingTag> =
        api.getTrendingTags(recentCount).tags

    suspend fun suggestTags(query: String, limit: Int = 10): List<SuggestedTag> {
        val prefix = query.trim().removePrefix("#").trim()
        if (prefix.isEmpty()) return emptyList()
        return api.getTagSuggestions(prefix, limit).tags
    }

    suspend fun suggestUsers(query: String, limit: Int = 10): List<User> {
        val prefix = query.trim().removePrefix("@").trim()
        if (prefix.isEmpty()) return emptyList()
        return api.getUserSuggestions(prefix, limit).users
    }
}
