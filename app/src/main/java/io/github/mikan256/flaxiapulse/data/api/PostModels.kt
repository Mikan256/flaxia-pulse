package io.github.mikan256.flaxiapulse.data.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
data class Attachment(
    @SerialName("r2_key") val r2Key: String = "",
    val kind: String = "",
    val position: Int = 0,
)

@Serializable
data class Post(
    val id: String = "",
    @SerialName("user_id") val userId: String? = null,
    val username: String = "",
    @SerialName("display_name") val displayName: String? = null,
    @SerialName("avatar_key") val avatarKey: String? = null,
    @SerialName("badge_type") val badgeType: String? = null,
    @SerialName("name_color") val nameColor: String? = null,
    @SerialName("equipped_title_id") val equippedTitleId: String? = null,
    @SerialName("title_name") val titleName: String? = null,
    @SerialName("title_name_ja") val titleNameJa: String? = null,
    @SerialName("title_icon") val titleIcon: String? = null,
    @SerialName("author_language") val authorLanguage: String? = null,
    val text: String = "",
    @Serializable(with = HashtagsSerializer::class) val hashtags: List<String> = emptyList(),
    val mentions: JsonElement? = null,
    @SerialName("gif_key") val gifKey: String? = null,
    @SerialName("payload_key") val payloadKey: String? = null,
    @SerialName("swf_key") val swfKey: String? = null,
    @SerialName("thumbnail_key") val thumbnailKey: String? = null,
    @SerialName("fresh_count") val freshCount: Int = 0,
    @SerialName("reload_count") val reloadCount: Int = 0,
    @SerialName("bookmark_count") val bookmarkCount: Int = 0,
    @SerialName("reply_count") val replyCount: Int = 0,
    val impressions: Int = 0,
    @SerialName("parent_id") val parentId: String? = null,
    @SerialName("root_id") val rootId: String? = null,
    val depth: Int = 0,
    val status: String? = null,
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("quoted_post_id") val quotedPostId: String? = null,
    @SerialName("quoted_post") val quotedPost: Post? = null,
    val attachments: List<Attachment> = emptyList(),
    val reactions: JsonElement? = null,
    @SerialName("is_freshed") val isFreshed: Boolean = false,
    @SerialName("is_reloaded") val isReloaded: Boolean = false,
    @SerialName("is_bookmarked") val isBookmarked: Boolean = false,
    @SerialName("ai_indexed") val aiIndexed: Boolean? = null,
)

@Serializable
data class PostPage(
    val posts: List<Post> = emptyList(),
    @SerialName("next_cursor") val nextCursor: String? = null,
    val count: Int? = null,
)

@Serializable
data class ThreadResponse(
    val root: Post = Post(),
    val replies: List<Post> = emptyList(),
)

@Serializable
data class CreatePostResponse(
    val id: String = "",
)

@Serializable
data class ReplyCommitResponse(
    val reply: Post = Post(),
)

@Serializable
data class FreshResponse(
    val freshed: Boolean = false,
    @SerialName("is_freshed") val isFreshed: Boolean = false,
    @SerialName("fresh_count") val freshCount: Int = 0,
)

@Serializable
data class ReloadResponse(
    val reloaded: Boolean = false,
    @SerialName("is_reloaded") val isReloaded: Boolean = false,
    @SerialName("reload_count") val reloadCount: Int = 0,
)

@Serializable
data class BookmarkResponse(
    val bookmarked: Boolean = false,
    @SerialName("is_bookmarked") val isBookmarked: Boolean = false,
    @SerialName("bookmark_count") val bookmarkCount: Int = 0,
)

@Serializable
data class CreatePostRequest(
    val text: String,
)

@Serializable
data class ReplyCommitRequest(
    @SerialName("replyId") val replyId: String,
    val text: String,
    @Serializable(with = HashtagsSerializer::class) val hashtags: List<String>,
)
