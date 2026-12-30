package io.github.mikan256.flaxiapulse.data.multiplayer

import io.github.mikan256.flaxiapulse.data.api.ApiException
import io.github.mikan256.flaxiapulse.data.api.CreateRoomRequest
import io.github.mikan256.flaxiapulse.data.api.RoomCreateResponse
import io.github.mikan256.flaxiapulse.data.api.RoomJoinResponse
import io.github.mikan256.flaxiapulse.data.repository.MultiplayerRepository
import java.io.IOException
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener

private const val MESSAGE_INVALID_CONFIG = "gameId is required"
private const val MESSAGE_UNAUTHENTICATED = "ログインが必要です"
private const val MESSAGE_FORBIDDEN = "このルームにアクセスする権限がありません"
private const val MESSAGE_RATE_LIMITED = "リクエストが多すぎます。しばらく待ってからお試しください"
private const val MESSAGE_JOIN_FAILED = "ルームへの参加に失敗しました"
private const val MESSAGE_NETWORK = "ネットワークエラーが発生しました。接続を確認してください"
private const val MESSAGE_SOCKET_AUTH_FAILED = "ソケット認証に失敗しました"
private const val MESSAGE_SOCKET_CONNECT_FAILED = "ソケット接続に失敗しました"
private const val MESSAGE_DISCONNECTED = "Connection closed"
private const val MESSAGE_CONNECTION_ERROR = "WebSocket connection error"
private const val WS_CLOSE_REASON = "Game disconnected"
private const val WS_REQUEST_STATE = """{"type":"request_state"}"""
private const val MAX_SEEN_PEER_ENVELOPES = 256
private const val DEFAULT_HEARTBEAT_INTERVAL_MS = 120_000L

sealed interface MultiplayerConnectionState {
    data object Disconnected : MultiplayerConnectionState
    data object Connecting : MultiplayerConnectionState
    data class Connected(
        val roomId: String,
        val userId: String,
        val isHost: Boolean,
    ) : MultiplayerConnectionState
}

interface MultiplayerSocket {
    fun send(text: String): Boolean

    fun close(code: Int = 1000, reason: String? = null)
}

private enum class ConnectStage {
    ROOM,
    TICKET,
    SOCKET,
}

/**
 * Native relay-only multiplayer session for sandbox games.
 *
 * Emulates the upstream parent MultiplayerManager ↔ game SDK postMessage protocol over the
 * Durable Object WebSocket relay. No WebRTC / P2P links are created; `signal` frames are ignored and
 * peer data uses the `peer_data` relay envelope (deduplicated by envelope id).
 *
 * Never logs tickets, WebSocket URLs, or session cookies.
 */
class MultiplayerSession(
    private val createRoom: suspend (gameId: String) -> RoomCreateResponse,
    private val joinRoom: suspend (roomId: String) -> RoomJoinResponse,
    private val leaveRoom: suspend (roomId: String) -> Unit,
    private val createTicket: suspend (roomId: String) -> String,
    private val openSocket: (
        wsUrl: String,
        ticket: String,
        onOpen: () -> Unit,
        onMessage: (String) -> Unit,
        onClosed: () -> Unit,
        onFailure: (Throwable) -> Unit,
    ) -> MultiplayerSocket,
    private val onParentMessage: (String) -> Unit,
    private val nowMillis: () -> Long = { System.currentTimeMillis() },
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val heartbeatIntervalMillis: Long = DEFAULT_HEARTBEAT_INTERVAL_MS,
) {
    constructor(
        repository: MultiplayerRepository,
        onParentMessage: (String) -> Unit,
    ) : this(
        createRoom = { gameId ->
            repository.createRoom(
                CreateRoomRequest(gameId = gameId, maxPlayers = 8, isPublic = true),
            )
        },
        joinRoom = { roomId -> repository.joinRoom(roomId) },
        leaveRoom = { roomId ->
            repository.leaveRoom(roomId)
            Unit
        },
        createTicket = { roomId -> repository.createSocketTicket(roomId) },
        openSocket = { wsUrl, ticket, onOpen, onMessage, onClosed, onFailure ->
            val listener = object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    onOpen()
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    onMessage(text)
                }

                override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                    webSocket.close(code, null)
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    onClosed()
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    onFailure(t)
                }
            }
            val webSocket = repository.openMultiplayerSocket(wsUrl, ticket, listener)
            object : MultiplayerSocket {
                override fun send(text: String): Boolean = webSocket.send(text)

                override fun close(code: Int, reason: String?) {
                    webSocket.close(code, reason)
                }
            }
        },
        onParentMessage = onParentMessage,
    )

    private val sessionJob = SupervisorJob(scope.coroutineContext[Job])
    private val workScope = CoroutineScope(scope.coroutineContext + sessionJob)

    private class ActiveConnection(
        val generation: Long,
        val gameId: String,
        val roomId: String,
        val userId: String,
        val sessionId: String,
        val targetKey: String,
        isHost: Boolean,
    ) {
        @Volatile
        var isHost: Boolean = isHost

        @Volatile
        var socket: MultiplayerSocket? = null

        @Volatile
        var heartbeatJob: Job? = null

        // The fields below are only accessed while holding stateLock.
        var p2pStateSent: Boolean = false
        val members: MutableSet<String> = LinkedHashSet()
        val seenPeerEnvelopes: MutableSet<String> = LinkedHashSet()
        var envelopeSequence: Long = 0L
    }

    private val generation = AtomicLong(0)
    private val stateLock = Any()
    private val _state = MutableStateFlow<MultiplayerConnectionState>(
        MultiplayerConnectionState.Disconnected,
    )
    val state: StateFlow<MultiplayerConnectionState> = _state.asStateFlow()

    // Guarded by stateLock.
    private var activeConnection: ActiveConnection? = null
    private var pendingRoomId: String? = null
    private var pendingRoomGeneration: Long = 0L
    private var pendingTargetKey: String? = null

    /**
     * Handles one game→parent bridge message (the JSON posted by the sandbox game iframe).
     * Connect/disconnect are handled here; other frames are forwarded to the active WebSocket.
     */
    fun handleGameMessage(json: String) {
        val message = parseGameBridgeMessage(json) ?: return
        when (message.type) {
            "MULTIPLAYER_CONNECT" -> {
                val gameId = message.stringField("gameId") ?: ""
                if (gameId.isBlank()) {
                    emitParent(multiplayerErrorMessage("INVALID_CONFIG", MESSAGE_INVALID_CONFIG))
                    return
                }
                if (gameId.length > MAX_MULTIPLAYER_ID_LENGTH) return
                val roomId = message.stringField("roomId")?.takeIf { it.isNotBlank() }
                if (roomId != null && roomId.length > MAX_MULTIPLAYER_ID_LENGTH) return
                workScope.launch { connect(gameId, roomId) }
            }

            "MULTIPLAYER_DISCONNECT" -> {
                workScope.launch { disconnect() }
            }

            else -> sendGameMessageToActiveSocket(json)
        }
    }

    /**
     * Joins (or creates and joins) a room, obtains a native socket ticket, and opens the relay
     * WebSocket. Failures are reported as parent MULTIPLAYER_ERROR messages; stale attempts from
     * older generations never emit or open a socket.
     */
    suspend fun connect(gameId: String, roomId: String?) {
        if (gameId.isBlank()) {
            emitParent(multiplayerErrorMessage("INVALID_CONFIG", MESSAGE_INVALID_CONFIG))
            return
        }
        if (gameId.length > MAX_MULTIPLAYER_ID_LENGTH) return
        val requestedRoomId = roomId?.takeIf { it.isNotBlank() }
        if (requestedRoomId != null && requestedRoomId.length > MAX_MULTIPLAYER_ID_LENGTH) return
        val targetKey = connectionTargetKey(gameId, requestedRoomId)
        val gen: Long
        var oldConnection: ActiveConnection? = null
        var oldPendingRoom: String? = null
        synchronized(stateLock) {
            val currentActive = activeConnection
            val currentState = _state.value
            if (pendingTargetKey == targetKey) return
            if (currentActive != null &&
                currentActive.targetKey == targetKey &&
                (currentState is MultiplayerConnectionState.Connecting ||
                    currentState is MultiplayerConnectionState.Connected)
            ) {
                return
            }
            gen = generation.incrementAndGet()
            if (currentActive != null && currentActive.generation < gen) {
                oldConnection = currentActive
                activeConnection = null
                currentActive.heartbeatJob?.cancel()
                currentActive.heartbeatJob = null
            }
            if (pendingRoomId != null && pendingRoomGeneration < gen) {
                oldPendingRoom = pendingRoomId
                pendingRoomId = null
                pendingRoomGeneration = 0L
            }
            pendingTargetKey = targetKey
            _state.value = MultiplayerConnectionState.Connecting
        }
        closeSocketQuietly(oldConnection?.socket)
        val oldRoomToLeave = oldConnection?.roomId ?: oldPendingRoom
        if (oldRoomToLeave != null) bestEffortLeave(oldRoomToLeave)
        if (!isCurrentGeneration(gen)) return

        var stage = ConnectStage.ROOM
        var joinedRoomId: String? = null
        try {
            var createdHostId: String? = null
            val join: RoomJoinResponse
            if (requestedRoomId != null) {
                join = joinRoom(requestedRoomId)
            } else {
                val created = createRoom(gameId)
                if (!isCurrentGeneration(gen)) {
                    if (created.roomId.isNotBlank()) bestEffortLeave(created.roomId)
                    return
                }
                if (created.roomId.isBlank()) {
                    failConnect(gen, null, "ROOM_JOIN_FAILED", MESSAGE_JOIN_FAILED)
                    return
                }
                createdHostId = created.hostId
                join = joinRoom(created.roomId)
            }
            if (!isCurrentGeneration(gen)) {
                if (join.success && join.roomId.isNotBlank()) bestEffortLeave(join.roomId)
                return
            }
            if (!join.success || join.roomId.isBlank() || join.wsUrl.isBlank() || join.userId.isBlank()) {
                val roomToLeave = join.roomId.takeIf { it.isNotBlank() } ?: requestedRoomId
                failConnect(gen, roomToLeave, "ROOM_JOIN_FAILED", MESSAGE_JOIN_FAILED)
                return
            }
            joinedRoomId = join.roomId
            synchronized(stateLock) {
                if (generation.get() == gen) {
                    pendingRoomId = join.roomId
                    pendingRoomGeneration = gen
                }
            }

            stage = ConnectStage.TICKET
            val ticket = createTicket(join.roomId)
            if (!isCurrentGeneration(gen)) {
                leaveIfStillPending(join.roomId, gen)
                return
            }
            if (ticket.isBlank()) {
                failConnect(gen, join.roomId, "CONNECTION_ERROR", MESSAGE_SOCKET_AUTH_FAILED)
                return
            }

            stage = ConnectStage.SOCKET
            val connection = ActiveConnection(
                generation = gen,
                gameId = gameId,
                roomId = join.roomId,
                userId = join.userId,
                sessionId = UUID.randomUUID().toString().take(8),
                targetKey = targetKey,
                isHost = createdHostId != null && createdHostId == join.userId,
            )
            var installed = false
            synchronized(stateLock) {
                if (generation.get() == gen) {
                    activeConnection = connection
                    pendingRoomId = null
                    pendingRoomGeneration = 0L
                    pendingTargetKey = null
                    installed = true
                }
            }
            if (!installed) {
                leaveIfStillPending(join.roomId, gen)
                return
            }

            val socket = openSocket(
                join.wsUrl,
                ticket,
                { handleSocketOpen(connection) },
                { text -> handleSocketMessage(connection, text) },
                { handleSocketClosed(connection) },
                { _ -> handleSocketFailure(connection) },
            )
            var closeImmediately = false
            synchronized(stateLock) {
                if (generation.get() != gen || activeConnection !== connection) {
                    closeImmediately = true
                } else {
                    connection.socket = socket
                }
            }
            if (closeImmediately) closeSocketQuietly(socket)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isCurrentGeneration(gen)) {
                leaveIfStillPending(joinedRoomId, gen)
                return
            }
            val (code, message) = failureFor(stage, e)
            failConnect(gen, joinedRoomId, code, message)
        }
    }

    /**
     * Closes the active socket, bumps the generation so pending/stale callbacks are ignored, and
     * best-effort leaves the room (mirrors upstream manager.disconnect()). Never emits an error.
     */
    suspend fun disconnect() {
        val myGeneration = generation.incrementAndGet()
        var oldConnection: ActiveConnection? = null
        var oldPendingRoom: String? = null
        synchronized(stateLock) {
            val current = activeConnection
            if (current != null && current.generation < myGeneration) {
                oldConnection = current
                activeConnection = null
                current.heartbeatJob?.cancel()
                current.heartbeatJob = null
            }
            if (pendingRoomId != null && pendingRoomGeneration < myGeneration) {
                oldPendingRoom = pendingRoomId
                pendingRoomId = null
                pendingRoomGeneration = 0L
            }
            pendingTargetKey = null
            if (generation.get() == myGeneration) {
                _state.value = MultiplayerConnectionState.Disconnected
            }
        }
        closeSocketQuietly(oldConnection?.socket)
        val roomToLeave = oldConnection?.roomId ?: oldPendingRoom
        if (roomToLeave != null) bestEffortLeave(roomToLeave)
    }

    /** Releases resources synchronously on screen/WebView teardown; never throws or blocks. */
    fun dispose() {
        val myGeneration = generation.incrementAndGet()
        var oldConnection: ActiveConnection? = null
        var oldPendingRoom: String? = null
        synchronized(stateLock) {
            val current = activeConnection
            if (current != null && current.generation < myGeneration) {
                oldConnection = current
                activeConnection = null
                current.heartbeatJob?.cancel()
                current.heartbeatJob = null
            }
            if (pendingRoomId != null && pendingRoomGeneration < myGeneration) {
                oldPendingRoom = pendingRoomId
                pendingRoomId = null
                pendingRoomGeneration = 0L
            }
            pendingTargetKey = null
            if (generation.get() == myGeneration) {
                _state.value = MultiplayerConnectionState.Disconnected
            }
        }
        closeSocketQuietly(oldConnection?.socket)
        sessionJob.cancel()
        val roomToLeave = oldConnection?.roomId ?: oldPendingRoom
        if (roomToLeave != null) {
            // Best-effort teardown leave stays on the provided parent scope so cancelling the
            // session job does not cancel the parent/test scope or drop this cleanup request.
            scope.launch {
                try {
                    bestEffortLeave(roomToLeave)
                } catch (_: CancellationException) {
                    // Best effort during scope teardown.
                }
            }
        }
    }

    private fun sendGameMessageToActiveSocket(json: String) {
        var socket: MultiplayerSocket? = null
        var envelopeId = ""
        synchronized(stateLock) {
            val current = activeConnection ?: return
            if (generation.get() != current.generation) return
            if (_state.value !is MultiplayerConnectionState.Connected) return
            val currentSocket = current.socket ?: return
            current.envelopeSequence += 1
            socket = currentSocket
            envelopeId = "${current.userId}:${current.sessionId}:${current.envelopeSequence}"
        }
        val activeSocket = socket ?: return
        val wsMessages = gameMessageToWsMessages(json, nowMillis(), envelopeId)
        for (message in wsMessages) {
            activeSocket.send(message)
        }
    }

    private fun handleSocketOpen(connection: ActiveConnection) {
        val parentMessages = mutableListOf<String>()
        var startHeartbeat = false
        synchronized(stateLock) {
            if (generation.get() != connection.generation || activeConnection !== connection) return
            _state.value = MultiplayerConnectionState.Connected(
                roomId = connection.roomId,
                userId = connection.userId,
                isHost = connection.isHost,
            )
            if (!connection.p2pStateSent) {
                connection.p2pStateSent = true
                parentMessages.addAll(p2pRelayMessages())
            }
            if (heartbeatIntervalMillis > 0L && connection.heartbeatJob == null) {
                startHeartbeat = true
            }
        }
        for (message in parentMessages) emitParent(message)
        if (!startHeartbeat) return

        val job = workScope.launch { heartbeatLoop(connection) }
        var cancelJob = false
        synchronized(stateLock) {
            if (generation.get() == connection.generation &&
                activeConnection === connection &&
                connection.heartbeatJob == null
            ) {
                connection.heartbeatJob = job
            } else {
                cancelJob = true
            }
        }
        if (cancelJob) job.cancel()
    }

    private suspend fun heartbeatLoop(connection: ActiveConnection) {
        while (true) {
            delay(heartbeatIntervalMillis)
            var socket: MultiplayerSocket? = null
            synchronized(stateLock) {
                if (generation.get() != connection.generation || activeConnection !== connection) return
                if (_state.value !is MultiplayerConnectionState.Connected) return
                val currentSocket = connection.socket ?: return
                socket = currentSocket
            }
            socket?.send(WS_REQUEST_STATE)
        }
    }

    private fun handleSocketMessage(connection: ActiveConnection, text: String) {
        var parentMessages: List<String> = emptyList()
        synchronized(stateLock) {
            if (generation.get() != connection.generation || activeConnection !== connection) return
            val serverData = parseMultiplayerJsonObject(text)
            if (serverData != null) {
                updateConnectionFromServerMessage(connection, serverData)
            }
            parentMessages = serverMessageToParentMessages(
                serverJson = text,
                gameId = connection.gameId,
                memberIds = connection.members.toSet(),
                seenPeerEnvelopeIds = connection.seenPeerEnvelopes,
            )
            trimSeenEnvelopes(connection.seenPeerEnvelopes)
        }
        for (message in parentMessages) emitParent(message)
    }

    private fun updateConnectionFromServerMessage(
        connection: ActiveConnection,
        data: JsonObject,
    ) {
        when (data.stringField("type")) {
            "room_state" -> {
                val players = data["players"] as? JsonArray
                if (players != null) {
                    connection.members.clear()
                    for (element in players) {
                        val player = element as? JsonObject ?: continue
                        val userId = player.stringField("userId") ?: continue
                        if (userId.isNotEmpty()) connection.members.add(userId)
                    }
                }
                val room = data["room"] as? JsonObject
                val hostId = room?.stringField("hostId")
                if (hostId != null) updateHostState(connection, hostId == connection.userId)
            }

            "player_joined" -> {
                val player = data["player"] as? JsonObject ?: return
                val userId = player.stringField("userId")
                if (userId != null && userId.isNotEmpty()) connection.members.add(userId)
                if (userId == connection.userId && player.booleanField("isHost") == true) {
                    updateHostState(connection, true)
                }
            }

            "player_left" -> {
                val userId = data.stringField("userId")
                if (userId != null) connection.members.remove(userId)
            }

            "host_changed" -> {
                val newHostId = data.stringField("newHostId")
                if (newHostId != null) updateHostState(connection, newHostId == connection.userId)
            }
        }
    }

    private fun updateHostState(connection: ActiveConnection, isHost: Boolean) {
        if (connection.isHost == isHost) return
        connection.isHost = isHost
        val currentState = _state.value
        if (currentState is MultiplayerConnectionState.Connected) {
            _state.value = currentState.copy(isHost = isHost)
        }
    }

    private fun handleSocketClosed(connection: ActiveConnection) {
        val detached = detachForCallback(connection) ?: return
        emitParent(multiplayerErrorMessage("DISCONNECTED", MESSAGE_DISCONNECTED))
        requestLeaveAfterUnexpectedClose(detached.roomId)
    }

    private fun handleSocketFailure(connection: ActiveConnection) {
        val detached = detachForCallback(connection) ?: return
        emitParent(multiplayerErrorMessage("CONNECTION_ERROR", MESSAGE_CONNECTION_ERROR))
        requestLeaveAfterUnexpectedClose(detached.roomId)
    }

    private fun detachForCallback(connection: ActiveConnection): ActiveConnection? {
        synchronized(stateLock) {
            if (generation.get() != connection.generation || activeConnection !== connection) return null
            activeConnection = null
            connection.heartbeatJob?.cancel()
            connection.heartbeatJob = null
            _state.value = MultiplayerConnectionState.Disconnected
            return connection
        }
    }

    private fun requestLeaveAfterUnexpectedClose(roomId: String) {
        workScope.launch {
            try {
                bestEffortLeave(roomId)
            } catch (_: CancellationException) {
                // Best effort only.
            }
        }
    }

    private suspend fun failConnect(
        expectedGeneration: Long,
        leaveRoomId: String?,
        code: String,
        message: String,
    ) {
        var oldConnection: ActiveConnection? = null
        var oldPendingRoom: String? = null
        synchronized(stateLock) {
            if (generation.get() != expectedGeneration) return
            oldConnection = activeConnection
            activeConnection = null
            oldPendingRoom = pendingRoomId
            pendingRoomId = null
            pendingRoomGeneration = 0L
            pendingTargetKey = null
            oldConnection?.heartbeatJob?.cancel()
            oldConnection?.heartbeatJob = null
            _state.value = MultiplayerConnectionState.Disconnected
        }
        closeSocketQuietly(oldConnection?.socket)
        val roomToLeave = oldConnection?.roomId ?: oldPendingRoom ?: leaveRoomId
        if (roomToLeave != null) bestEffortLeave(roomToLeave)
        if (isCurrentGeneration(expectedGeneration)) {
            emitParent(multiplayerErrorMessage(code, message))
        }
    }

    private suspend fun leaveIfStillPending(roomId: String?, expectedGeneration: Long) {
        if (roomId == null) return
        val shouldLeave = synchronized(stateLock) {
            if (pendingRoomId == roomId && pendingRoomGeneration == expectedGeneration) {
                pendingRoomId = null
                pendingRoomGeneration = 0L
                true
            } else {
                false
            }
        }
        if (shouldLeave) bestEffortLeave(roomId)
    }

    private suspend fun bestEffortLeave(roomId: String) {
        try {
            leaveRoom(roomId)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // The DO drops the live participant on socket close; REST leave is best effort.
        }
    }

    private fun closeSocketQuietly(socket: MultiplayerSocket?) {
        if (socket == null) return
        try {
            socket.close(1000, WS_CLOSE_REASON)
        } catch (_: Exception) {
            // Closing is best effort.
        }
    }

    private fun trimSeenEnvelopes(seen: MutableSet<String>) {
        while (seen.size > MAX_SEEN_PEER_ENVELOPES) {
            val iterator = seen.iterator()
            if (!iterator.hasNext()) break
            iterator.next()
            iterator.remove()
        }
    }

    private fun failureFor(stage: ConnectStage, error: Throwable): Pair<String, String> {
        if (error is ApiException) {
            when (error.status) {
                401 -> return "UNAUTHENTICATED" to MESSAGE_UNAUTHENTICATED
                403 -> return "FORBIDDEN" to MESSAGE_FORBIDDEN
                429 -> return "RATE_LIMITED" to MESSAGE_RATE_LIMITED
            }
        }
        if (error is IOException) return "NETWORK" to MESSAGE_NETWORK
        return when (stage) {
            ConnectStage.ROOM -> "ROOM_JOIN_FAILED" to MESSAGE_JOIN_FAILED
            ConnectStage.TICKET -> "CONNECTION_ERROR" to MESSAGE_SOCKET_AUTH_FAILED
            ConnectStage.SOCKET -> "CONNECTION_ERROR" to MESSAGE_SOCKET_CONNECT_FAILED
        }
    }

    private fun isCurrentGeneration(expected: Long): Boolean = generation.get() == expected

    private fun connectionTargetKey(gameId: String, roomId: String?): String =
        gameId + (roomId ?: "")

    private fun emitParent(message: String) {
        try {
            onParentMessage(message)
        } catch (_: Exception) {
            // The game iframe / WebView may already be gone.
        }
    }
}
