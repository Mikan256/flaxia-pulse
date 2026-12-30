package io.github.mikan256.flaxiapulse.data.repository

import io.github.mikan256.flaxiapulse.data.api.FlaxiaApi
import io.github.mikan256.flaxiapulse.data.api.SearchResponse
import io.github.mikan256.flaxiapulse.data.api.TagPostsPage
import io.github.mikan256.flaxiapulse.data.api.getTagPosts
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
}
