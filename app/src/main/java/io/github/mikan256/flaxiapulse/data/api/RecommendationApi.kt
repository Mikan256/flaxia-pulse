package io.github.mikan256.flaxiapulse.data.api

suspend fun FlaxiaApi.getRecommendedPosts(
    limit: Int = 20,
    cursor: String? = null,
    clientRank: Boolean = false,
): RecommendedPostsResponse {
    val builder = urlBuilder("api", "posts", "recommended").apply {
        addQueryParameter("limit", limit.toString())
        if (!cursor.isNullOrBlank()) addQueryParameter("cursor", cursor)
        if (clientRank) {
            addQueryParameter("client_rank", "1")
            addQueryParameter("include_vectors", "1")
        }
    }
    return decode(RecommendedPostsResponse.serializer(), get(builder.build()))
}

suspend fun FlaxiaApi.getRecommendationProfileSources(): ProfileSourcesResponse =
    decode(
        ProfileSourcesResponse.serializer(),
        get(urlBuilder("api", "recommendations", "profile-sources").build()),
    )
