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
    val language: String? = null,
    @SerialName("ng_words") val ngWords: List<String>? = null,
)

@Serializable
data class UserListPage(
    val users: List<User> = emptyList(),
    @SerialName("next_cursor") val nextCursor: String? = null,
    @SerialName("has_more") val hasMore: Boolean = false,
)

@Serializable
data class UserSuggestionsResponse(
    val users: List<User> = emptyList(),
)

@Serializable
data class BlockedUsersResponse(
    val users: List<User> = emptyList(),
)

@Serializable
data class BlockUserResponse(
    val blocking: Boolean = false,
)

@Serializable
data class UpdateProfileRequest(
    @SerialName("display_name") val displayName: String,
    val bio: String = "",
)

data class ProfileUpdateRequest(
    val displayName: String,
    val bio: String,
    val nameColor: String? = null,
    val equippedTitleId: String? = null,
    val removeHeader: Boolean = false,
)

data class UploadableFile(
    val bytes: ByteArray,
    val filename: String,
    val contentType: String,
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

@Serializable
data class Title(
    val id: String = "",
    val icon: String? = null,
    val name: String = "",
    @SerialName("name_ja") val nameJa: String? = null,
    val description: String = "",
    @SerialName("description_ja") val descriptionJa: String? = null,
    @SerialName("sort_order") val sortOrder: Int? = null,
    @SerialName("awarded_at") val awardedAt: String? = null,
    val equipped: Boolean = false,
)

@Serializable
data class MyTitlesResponse(
    val titles: List<Title> = emptyList(),
    @SerialName("equipped_title_id") val equippedTitleId: String? = null,
)

@Serializable
data class EquippedTitleResponse(
    @SerialName("equipped_title_id") val equippedTitleId: String? = null,
)

@Serializable
data class GameTitleRequest(
    @SerialName("postId") val postId: String,
    @SerialName("titleId") val titleId: String,
    val name: String,
    val nameJa: String? = null,
    val description: String? = null,
    val descriptionJa: String? = null,
    val icon: String? = null,
)

@Serializable
data class GameTitleCreateResponse(
    val title: Title? = null,
    val created: Boolean = false,
)

@Serializable
data class GameTitleAwardResponse(
    @SerialName("title_id") val titleId: String = "",
    val awarded: Boolean = false,
)
