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

/**
 * Playback anchor for a reply that doubles as a timed video comment.
 * Field names are camelCase to match the upstream JSON (`media`, `media_anchor`).
 */
@Serializable
data class MediaAnchor(
    val attachmentKey: String = "",
    val timeMs: Long = 0L,
    val position: String = "danmaku",
    val color: String? = null,
)

@Serializable
data class MediaComment(
    val id: String = "",
    val timeMs: Long = 0L,
    val text: String = "",
    val position: String = "danmaku",
    val color: String? = null,
    val username: String = "",
    val displayName: String? = null,
    val mine: Boolean = false,
    val createdAt: String = "",
)

@Serializable
data class MediaCommentsResponse(
    val comments: List<MediaComment> = emptyList(),
    val cursor: String? = null,
)

@Serializable
data class ReactionSummary(
    val emoji: String = "",
    val count: Int = 0,
    val reacted: Boolean = false,
    @SerialName("stamp_url") val stampUrl: String? = null,
)

@Serializable
data class PollOption(
    val id: String = "",
    @SerialName("poll_id") val pollId: String? = null,
    val label: String = "",
    @SerialName("votes_count") val votesCount: Int = 0,
)

@Serializable
data class Poll(
    val id: String = "",
    val question: String = "",
    val multipleChoice: Boolean = false,
    val endsAt: String? = null,
    val imageKey: String? = null,
    val options: List<PollOption> = emptyList(),
    val userVote: String? = null,
    val expired: Boolean = false,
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
    @SerialName("scheduled_at") val scheduledAt: String? = null,
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("quoted_post_id") val quotedPostId: String? = null,
    @SerialName("quoted_post") val quotedPost: Post? = null,
    val attachments: List<Attachment> = emptyList(),
    val reactions: List<ReactionSummary> = emptyList(),
    val poll: Poll? = null,
    @SerialName("is_freshed") val isFreshed: Boolean = false,
    @SerialName("is_reloaded") val isReloaded: Boolean = false,
    @SerialName("is_bookmarked") val isBookmarked: Boolean = false,
    @SerialName("ai_indexed") val aiIndexed: Boolean? = null,
    @SerialName("media_anchor") val mediaAnchor: MediaAnchor? = null,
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
    @SerialName("quotedPostId") val quotedPostId: String? = null,
)

@Serializable
data class ReplyCommitRequest(
    @SerialName("replyId") val replyId: String,
    val text: String,
    @Serializable(with = HashtagsSerializer::class) val hashtags: List<String>,
    val gifKey: String? = null,
    val media: MediaAnchor? = null,
)

@Serializable
data class ReactionToggleResponse(
    val emoji: String = "",
    val reacted: Boolean = false,
    val reactions: List<ReactionSummary> = emptyList(),
)

@Serializable
data class PollVoteResponse(
    val options: List<PollOption> = emptyList(),
    val userVote: String? = null,
)

@Serializable
data class UploadFileSpec(
    val filename: String,
    val contentType: String? = null,
)

@Serializable
data class PreparePostRequest(
    val files: List<UploadFileSpec>,
)

@Serializable
data class PreparedUpload(
    val key: String = "",
    val uploadUrl: String = "",
    val kind: String = "",
)

@Serializable
data class PreparePostResponse(
    val postId: String = "",
    val uploads: List<PreparedUpload> = emptyList(),
)

@Serializable
data class AttachmentInput(
    val key: String,
    val kind: String? = null,
)

@Serializable
data class CommitPostRequest(
    val postId: String? = null,
    val text: String,
    val attachments: List<AttachmentInput>? = null,
    @SerialName("scheduledAt") val scheduledAt: String? = null,
    @SerialName("quotedPostId") val quotedPostId: String? = null,
)

@Serializable
data class PostResponse(
    val post: Post,
)

@Serializable
data class PrepareReplyRequest(
    val filename: String,
    val contentType: String? = null,
)

@Serializable
data class PrepareReplyResponse(
    val replyId: String = "",
    val gifUploadUrl: String = "",
    val gifKey: String = "",
)

@Serializable
data class SavedPostsPage(
    val posts: List<Post> = emptyList(),
    val nextCursor: String? = null,
)

@Serializable
data class ScheduledPostsResponse(
    val posts: List<Post> = emptyList(),
)

@Serializable
data class GameVersion(
    val id: String = "",
    val versionNumber: Int = 0,
    val changelog: String? = null,
    val thumbnailKey: String? = null,
    val createdAt: String = "",
)

@Serializable
data class GameVersionsResponse(
    val versions: List<GameVersion> = emptyList(),
)
