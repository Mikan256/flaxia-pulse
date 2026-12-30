package io.github.mikan256.flaxiapulse.data.repository

import io.github.mikan256.flaxiapulse.BuildConfig
import io.github.mikan256.flaxiapulse.data.api.CreateRoomRequest
import io.github.mikan256.flaxiapulse.data.api.FlaxiaApi
import io.github.mikan256.flaxiapulse.data.api.LeaveRoomResponse
import io.github.mikan256.flaxiapulse.data.api.RoomCreateResponse
import io.github.mikan256.flaxiapulse.data.api.RoomJoinResponse
import io.github.mikan256.flaxiapulse.data.api.ScoresResponse
import io.github.mikan256.flaxiapulse.data.api.SubmitScoreRequest
import io.github.mikan256.flaxiapulse.data.api.SubmitScoreResponse
import io.github.mikan256.flaxiapulse.data.api.createMultiplayerSocketTicket
import io.github.mikan256.flaxiapulse.data.api.createRoom
import io.github.mikan256.flaxiapulse.data.api.getMultiplayerScores
import io.github.mikan256.flaxiapulse.data.api.joinRoom
import io.github.mikan256.flaxiapulse.data.api.leaveRoom
import io.github.mikan256.flaxiapulse.data.api.submitMultiplayerScore
import io.github.mikan256.flaxiapulse.data.auth.AuthManager
import java.util.concurrent.TimeUnit
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.WebSocket
import okhttp3.WebSocketListener

class MultiplayerRepository(
    private val api: FlaxiaApi,
    private val authManager: AuthManager,
) {
    suspend fun createRoom(request: CreateRoomRequest): RoomCreateResponse =
        authedCall(authManager) { api.createRoom(request) }

    suspend fun joinRoom(roomId: String): RoomJoinResponse =
        authedCall(authManager) { api.joinRoom(roomId) }

    suspend fun leaveRoom(roomId: String): LeaveRoomResponse =
        authedCall(authManager) { api.leaveRoom(roomId) }

    suspend fun createSocketTicket(roomId: String): String =
        authedCall(authManager) { api.createMultiplayerSocketTicket(roomId).ticket }

    suspend fun submitScore(request: SubmitScoreRequest): SubmitScoreResponse =
        authedCall(authManager) { api.submitMultiplayerScore(request) }

    // The leaderboard endpoint is public and must not trigger session expiry handling.
    suspend fun getScores(
        gameId: String,
        limit: Int = 50,
        userId: String? = null,
    ): ScoresResponse = api.getMultiplayerScores(gameId = gameId, limit = limit, userId = userId)

    /**
     * Opens a native multiplayer WebSocket. Authentication uses the short-lived room ticket rather
     * than cookies; neither the URL nor the ticket is logged.
     */
    fun openMultiplayerSocket(
        wsUrl: String,
        ticket: String,
        listener: WebSocketListener,
    ): WebSocket {
        val url = buildMultiplayerSocketUrl(wsUrl, ticket)
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "FlaxiaPulse/${BuildConfig.VERSION_NAME}")
            .build()
        return socketClient.newWebSocket(request, listener)
    }

    fun cancelSocket(socket: WebSocket?) {
        runCatching { socket?.cancel() }
    }

    companion object {
        private val socketClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(0, TimeUnit.MILLISECONDS)
                .pingInterval(20, TimeUnit.SECONDS)
                .retryOnConnectionFailure(true)
                .build()
        }
    }
}

internal fun buildMultiplayerSocketUrl(wsUrl: String, ticket: String): HttpUrl {
    val trimmed = wsUrl.trim()
    if (trimmed.isEmpty()) throw IllegalArgumentException("Invalid multiplayer WebSocket URL")
    val lower = trimmed.lowercase()
    val httpUrl = when {
        lower.startsWith("wss://") -> {
            val parsed = try {
                ("https://" + trimmed.substring("wss://".length)).toHttpUrl()
            } catch (_: IllegalArgumentException) {
                throw IllegalArgumentException("Invalid multiplayer WebSocket URL")
            }
            if (!isAllowedMultiplayerSocketHost(parsed.host)) {
                throw IllegalArgumentException("Invalid multiplayer WebSocket URL")
            }
            parsed
        }
        lower.startsWith("ws://") ||
            lower.startsWith("http://") ||
            lower.startsWith("https://") ||
            trimmed.contains("://") -> throw IllegalArgumentException("Invalid multiplayer WebSocket URL")
        else -> {
            val parsed = try {
                (FlaxiaApi.BASE_URL.trimEnd('/') + "/" + trimmed.trimStart('/')).toHttpUrl()
            } catch (_: IllegalArgumentException) {
                throw IllegalArgumentException("Invalid multiplayer WebSocket URL")
            }
            if (!isAllowedMultiplayerSocketHost(parsed.host)) {
                throw IllegalArgumentException("Invalid multiplayer WebSocket URL")
            }
            parsed
        }
    }
    return httpUrl.newBuilder()
        .removeAllQueryParameters("token")
        .setQueryParameter("ticket", ticket)
        .build()
}

private fun isAllowedMultiplayerSocketHost(host: String): Boolean {
    val normalized = host.lowercase()
    return normalized == "flaxia.app" || normalized.endsWith(".flaxia.app")
}
