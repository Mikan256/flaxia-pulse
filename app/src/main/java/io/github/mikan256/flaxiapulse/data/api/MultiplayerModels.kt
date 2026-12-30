package io.github.mikan256.flaxiapulse.data.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

@Serializable
data class CreateRoomRequest(
    val gameId: String,
    val maxPlayers: Int? = null,
    val isPublic: Boolean? = null,
    val metadata: JsonObject? = null,
)

@Serializable
data class RoomCreateResponse(
    val roomId: String = "",
    val gameId: String = "",
    val hostId: String = "",
    val maxPlayers: Int = 8,
    val isPublic: Boolean = true,
    val createdAt: String = "",
)

@Serializable
data class RoomJoinResponse(
    val success: Boolean = false,
    val roomId: String = "",
    val userId: String = "",
    val wsUrl: String = "",
)

@Serializable
data class LeaveRoomResponse(
    val success: Boolean = false,
)

@Serializable
data class SocketTicketResponse(
    val ticket: String = "",
)

@Serializable
data class SubmitScoreRequest(
    val gameId: String,
    val score: Double,
    val label: String? = null,
    val metadata: JsonObject? = null,
)

@Serializable
data class SubmitScoreResponse(
    val id: String = "",
    val score: Double = 0.0,
    val label: String? = null,
)

@Serializable
data class ScoreEntry(
    val id: String = "",
    @SerialName("game_id") val gameId: String = "",
    @SerialName("user_id") val userId: String = "",
    val score: Double = 0.0,
    val label: String? = null,
    val metadata: JsonElement? = null,
    @SerialName("created_at") val createdAt: String? = null,
    val username: String = "",
    @SerialName("display_name") val displayName: String? = null,
    @SerialName("avatar_key") val avatarKey: String? = null,
    @SerialName("badge_type") val badgeType: String? = null,
    @SerialName("name_color") val nameColor: String? = null,
)

@Serializable
data class ScoresResponse(
    val scores: List<ScoreEntry> = emptyList(),
)
