package io.github.mikan256.flaxiapulse.data.api

import kotlinx.serialization.Serializable

@Serializable
data class ArcadeGame(
    val id: String = "",
    val postId: String = "",
    val title: String = "",
    val username: String = "",
    val displayName: String? = null,
    val avatarKey: String? = null,
    val badgeType: String? = null,
    val type: String? = null,
    val payloadKey: String? = null,
    val thumbnailKey: String? = null,
    val freshCount: Int = 0,
    val replyCount: Int = 0,
    val bookmarkCount: Int = 0,
    val impressions: Int = 0,
    val isFreshed: Boolean = false,
    val isBookmarked: Boolean = false,
    val createdAt: String = "",
)

@Serializable
data class ArcadeGamePage(
    val games: List<ArcadeGame> = emptyList(),
    val hasMore: Boolean = false,
    val token: String? = null,
    val offset: Int = 0,
)
