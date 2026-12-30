package io.github.mikan256.flaxiapulse.data.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class User(
    val id: String = "",
    val username: String = "",
    @SerialName("display_name") val displayName: String? = null,
    val bio: String? = null,
    @SerialName("avatar_key") val avatarKey: String? = null,
    @SerialName("header_key") val headerKey: String? = null,
    @SerialName("badge_type") val badgeType: String? = null,
    @SerialName("name_color") val nameColor: String? = null,
    @SerialName("equipped_title_id") val equippedTitleId: String? = null,
    @SerialName("title_name") val titleName: String? = null,
    @SerialName("title_name_ja") val titleNameJa: String? = null,
    @SerialName("title_description") val titleDescription: String? = null,
    @SerialName("title_description_ja") val titleDescriptionJa: String? = null,
    @SerialName("title_icon") val titleIcon: String? = null,
    @SerialName("followers_count") val followersCount: Int = 0,
    @SerialName("following_count") val followingCount: Int = 0,
    @SerialName("posts_count") val postsCount: Int = 0,
    @SerialName("is_following") val isFollowing: Boolean? = null,
    @SerialName("is_blocked") val isBlocked: Boolean? = null,
    @SerialName("created_at") val createdAt: String? = null,
    val frozen: Boolean? = null,
    @SerialName("frozen_reason") val frozenReason: String? = null,
)

@Serializable
data class UpdateProfileRequest(
    @SerialName("display_name") val displayName: String,
    val bio: String = "",
)

@Serializable
data class AvatarUploadResponse(
    val success: Boolean = false,
    @SerialName("avatar_key") val avatarKey: String? = null,
)

@Serializable
data class UserResponse(
    val user: User = User(),
)

@Serializable
data class FollowResponse(
    val following: Boolean = false,
    @SerialName("followers_count") val followersCount: Int = 0,
    @SerialName("following_count") val followingCount: Int = 0,
)
