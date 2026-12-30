package io.github.mikan256.flaxiapulse.data.api

import kotlinx.serialization.encodeToString

suspend fun FlaxiaApi.createRoom(request: CreateRoomRequest): RoomCreateResponse =
    decode(
        RoomCreateResponse.serializer(),
        postJson(
            urlBuilder("api", "multiplayer", "rooms").build(),
            json.encodeToString(request),
        ),
    )

suspend fun FlaxiaApi.joinRoom(roomId: String): RoomJoinResponse =
    decode(
        RoomJoinResponse.serializer(),
        postEmpty(urlBuilder("api", "multiplayer", "rooms", roomId, "join").build()),
    )

suspend fun FlaxiaApi.leaveRoom(roomId: String): LeaveRoomResponse =
    decode(
        LeaveRoomResponse.serializer(),
        postEmpty(urlBuilder("api", "multiplayer", "rooms", roomId, "leave").build()),
    )

suspend fun FlaxiaApi.createMultiplayerSocketTicket(roomId: String): SocketTicketResponse =
    decode(
        SocketTicketResponse.serializer(),
        postEmpty(urlBuilder("api", "multiplayer", "rooms", roomId, "socket-ticket").build()),
    )

suspend fun FlaxiaApi.submitMultiplayerScore(request: SubmitScoreRequest): SubmitScoreResponse =
    decode(
        SubmitScoreResponse.serializer(),
        postJson(
            urlBuilder("api", "multiplayer", "scores").build(),
            json.encodeToString(request),
        ),
    )

suspend fun FlaxiaApi.getMultiplayerScores(
    gameId: String,
    limit: Int = 50,
    userId: String? = null,
): ScoresResponse {
    val url = urlBuilder("api", "multiplayer", "scores", gameId).apply {
        addQueryParameter("limit", limit.coerceIn(1, 100).toString())
        if (!userId.isNullOrBlank()) addQueryParameter("userId", userId)
    }.build()
    return decode(ScoresResponse.serializer(), get(url))
}
