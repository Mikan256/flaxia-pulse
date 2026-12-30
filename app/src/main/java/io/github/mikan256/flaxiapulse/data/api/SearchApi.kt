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
