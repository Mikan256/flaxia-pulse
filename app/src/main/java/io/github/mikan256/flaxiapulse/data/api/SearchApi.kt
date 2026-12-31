package io.github.mikan256.flaxiapulse.data.api

suspend fun FlaxiaApi.searchV2(
    query: String,
    tab: String = "posts",
    limit: Int = 20,
): SearchResponse {
    val builder = urlBuilder("api", "search", "v2").apply {
        addQueryParameter("q", query)
        addQueryParameter("tab", tab)
        addQueryParameter("limit", limit.toString())
    }
    return decode(SearchResponse.serializer(), get(builder.build()))
}

suspend fun FlaxiaApi.getTagPosts(
    tag: String,
    cursor: String? = null,
    limit: Int = 20,
): TagPostsPage {
    val normalizedTag = tag.trim().removePrefix("#")
    val builder = urlBuilder("api", "tags", normalizedTag, "posts").apply {
        addQueryParameter("limit", limit.toString())
        if (!cursor.isNullOrBlank()) addQueryParameter("cursor", cursor)
    }
    return decode(TagPostsPage.serializer(), get(builder.build()))
}

suspend fun FlaxiaApi.getTrendingTags(recentCount: Int = 100): TrendingTagsResponse {
    val safeRecentCount = recentCount.coerceIn(10, 1000)
    val builder = urlBuilder("api", "tags", "trending").apply {
        addQueryParameter("recent_count", safeRecentCount.toString())
    }
    return decode(TrendingTagsResponse.serializer(), get(builder.build()))
}

suspend fun FlaxiaApi.getTagSuggestions(query: String, limit: Int = 10): TagSuggestionsResponse {
    val prefix = query.trim().removePrefix("#").trim()
    if (prefix.isEmpty()) return TagSuggestionsResponse()
    val safeLimit = limit.coerceIn(1, 20)
    val builder = urlBuilder("api", "tags", "suggest").apply {
        addQueryParameter("q", prefix)
        addQueryParameter("limit", safeLimit.toString())
    }
    return decode(TagSuggestionsResponse.serializer(), get(builder.build()))
}
