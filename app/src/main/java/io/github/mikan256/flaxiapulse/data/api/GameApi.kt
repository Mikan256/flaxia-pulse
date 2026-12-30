package io.github.mikan256.flaxiapulse.data.api

suspend fun FlaxiaApi.getGames(
    shuffle: Boolean = true,
    limit: Int = 20,
    offset: Int? = null,
    token: String? = null,
    cursor: String? = null,
): ArcadeGamePage {
    val builder = urlBuilder("api", "games").apply {
        if (shuffle) addQueryParameter("shuffle", "true")
        addQueryParameter("limit", limit.toString())
        if (offset != null && offset > 0) addQueryParameter("offset", offset.toString())
        if (!token.isNullOrBlank()) addQueryParameter("token", token)
        if (!cursor.isNullOrBlank()) addQueryParameter("cursor", cursor)
    }
    return decode(ArcadeGamePage.serializer(), get(builder.build()))
}
