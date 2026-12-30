package io.github.mikan256.flaxiapulse.data.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class SearchResponse(
    val query: String = "",
    val tab: String = "",
    val posts: List<Post> = emptyList(),
    val users: List<User> = emptyList(),
    val games: List<Post> = emptyList(),
    @SerialName("took_ms") val tookMs: Long? = null,
)

@Serializable
data class TagPostsPage(
    val tag: String = "",
    val posts: List<Post> = emptyList(),
    val nextCursor: String? = null,
)
