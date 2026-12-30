package io.github.mikan256.flaxiapulse.data.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
data class NotificationActor(
    val username: String = "",
    @SerialName("display_name") val displayName: String? = null,
    @SerialName("avatar_key") val avatarKey: String? = null,
    @SerialName("badge_type") val badgeType: String? = null,
    @SerialName("name_color") val nameColor: String? = null,
    @SerialName("title_name") val titleName: String? = null,
    @SerialName("title_name_ja") val titleNameJa: String? = null,
    @SerialName("title_icon") val titleIcon: String? = null,
)

@Serializable
data class Notification(
    val id: String = "",
    val type: String = "",
    @SerialName("post_id") val postId: String? = null,
    @SerialName("post_text_preview") val postTextPreview: String? = null,
    val read: Boolean = false,
    @SerialName("created_at") val createdAt: String = "",
    val actor: NotificationActor? = null,
    val actors: List<NotificationActor?> = emptyList(),
    @SerialName("actor_id") val actorId: String? = null,
    @SerialName("actor_data") val actorData: JsonElement? = null,
)

@Serializable
data class NotificationList(
    val notifications: List<Notification> = emptyList(),
    @SerialName("unread_count") val unreadCount: Int = 0,
)
