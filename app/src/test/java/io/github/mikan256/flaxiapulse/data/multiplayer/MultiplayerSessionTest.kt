package io.github.mikan256.flaxiapulse.data.multiplayer

import io.github.mikan256.flaxiapulse.data.api.ApiException
import io.github.mikan256.flaxiapulse.data.api.FlaxiaJson
import io.github.mikan256.flaxiapulse.data.api.RoomCreateResponse
import io.github.mikan256.flaxiapulse.data.api.RoomJoinResponse
import io.github.mikan256.flaxiapulse.data.repository.buildMultiplayerSocketUrl
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MultiplayerSessionTest {
    private class FakeSocket : MultiplayerSocket {
        val sent = mutableListOf<String>()
        var closeCalls = 0
        var closedCode: Int? = null
        var closedReason: String? = null

        override fun send(text: String): Boolean {
            sent.add(text)
            return true
        }

        override fun close(code: Int, reason: String?) {
            closeCalls += 1
            closedCode = code
            closedReason = reason
        }
    }

    private class SocketRecord(
        val wsUrl: String,
        val ticket: String,
        val onOpen: () -> Unit,
        val onMessage: (String) -> Unit,
        val onClosed: () -> Unit,
        val onFailure: (Throwable) -> Unit,
        val socket: FakeSocket = FakeSocket(),
    ) {
        fun open() = onOpen()

        fun message(text: String) = onMessage(text)

        fun close() = onClosed()

        fun fail(error: Throwable = IOException("boom")) = onFailure(error)
    }

    private class SocketHarness {
        val records = mutableListOf<SocketRecord>()

        fun openSocket(
            wsUrl: String,
            ticket: String,
            onOpen: () -> Unit,
            onMessage: (String) -> Unit,
            onClosed: () -> Unit,
            onFailure: (Throwable) -> Unit,
        ): MultiplayerSocket {
            val record = SocketRecord(
                wsUrl = wsUrl,
                ticket = ticket,
                onOpen = onOpen,
                onMessage = onMessage,
                onClosed = onClosed,
                onFailure = onFailure,
            )
            records.add(record)
            return record.socket
        }
    }

    private fun json(raw: String): JsonObject =
        FlaxiaJson.parseToJsonElement(raw) as JsonObject

    private fun roomStateJson(
        roomId: String,
        hostId: String,
        playerIds: List<String>,
    ): String {
        val players = playerIds.joinToString(",") { userId ->
            """{"userId":"$userId","username":"$userId","displayName":null,"avatarKey":null,"isReady":false,"isHost":${userId == hostId}}"""
        }
        return """{"type":"room_state","room":{"roomId":"$roomId","gameId":"g1","hostId":"$hostId","status":"lobby","maxPlayers":8,"isPublic":true,"createdAt":1000},"players":[$players]}"""
    }

    @Test
    fun connectWithoutRoomIdCreatesJoinsTicketsAndOpensSocket() = runTest {
        val harness = SocketHarness()
        val parentMessages = mutableListOf<String>()
        val joined = mutableListOf<String>()
        val ticketRooms = mutableListOf<String>()
        var createdGameId: String? = null
        var createCalls = 0
        val session = MultiplayerSession(
            createRoom = { gameId ->
                createCalls += 1
                createdGameId = gameId
                RoomCreateResponse(
                    roomId = "room-created",
                    gameId = gameId,
                    hostId = "u1",
                    maxPlayers = 8,
                    isPublic = true,
                    createdAt = "2026-12-30T00:00:00.000Z",
                )
            },
            joinRoom = { roomId ->
                joined.add(roomId)
                RoomJoinResponse(
                    success = true,
                    roomId = roomId,
                    userId = "u1",
                    wsUrl = "/api/ws/multiplayer?roomId=$roomId&gameId=g1",
                )
            },
            leaveRoom = { },
            createTicket = { roomId ->
                ticketRooms.add(roomId)
                "ticket-1"
            },
            openSocket = { wsUrl, ticket, onOpen, onMessage, onClosed, onFailure ->
                harness.openSocket(wsUrl, ticket, onOpen, onMessage, onClosed, onFailure)
            },
            onParentMessage = { parentMessages.add(it) },
            nowMillis = { 1000L },
            scope = backgroundScope,
            heartbeatIntervalMillis = 0L,
        )

        session.connect("g1", null)

        assertEquals(1, createCalls)
        assertEquals("g1", createdGameId)
        assertEquals(listOf("room-created"), joined)
        assertEquals(listOf("room-created"), ticketRooms)
        assertEquals(1, harness.records.size)
        val record = harness.records[0]
        assertEquals("/api/ws/multiplayer?roomId=room-created&gameId=g1", record.wsUrl)
        assertEquals("ticket-1", record.ticket)
        assertEquals(MultiplayerConnectionState.Connecting, session.state.value)
        assertTrue(parentMessages.isEmpty())

        record.open()

        assertEquals(
            MultiplayerConnectionState.Connected(roomId = "room-created", userId = "u1", isHost = true),
            session.state.value,
        )
        assertEquals(
            listOf("""{"type":"MULTIPLAYER_P2P_STATE","state":"disconnected"}"""),
            parentMessages,
        )
    }

    @Test
    fun connectWithRoomIdJoinsDirectlyUpdatesHostAndGatesPeerDataByMembers() = runTest {
        val harness = SocketHarness()
        val parentMessages = mutableListOf<String>()
        val joined = mutableListOf<String>()
        val session = MultiplayerSession(
            createRoom = { error("createRoom should not be called when roomId is provided") },
            joinRoom = { roomId ->
                joined.add(roomId)
                RoomJoinResponse(
                    success = true,
                    roomId = roomId,
                    userId = "u1",
                    wsUrl = "/api/ws/multiplayer?roomId=$roomId&gameId=g1",
                )
            },
            leaveRoom = { },
            createTicket = { "ticket-1" },
            openSocket = { wsUrl, ticket, onOpen, onMessage, onClosed, onFailure ->
                harness.openSocket(wsUrl, ticket, onOpen, onMessage, onClosed, onFailure)
            },
            onParentMessage = { parentMessages.add(it) },
            nowMillis = { 1000L },
            scope = backgroundScope,
            heartbeatIntervalMillis = 0L,
        )

        session.connect("g1", "room1")
        assertEquals(listOf("room1"), joined)
        val record = harness.records[0]
        record.open()
        assertEquals(
            MultiplayerConnectionState.Connected(roomId = "room1", userId = "u1", isHost = false),
            session.state.value,
        )
        parentMessages.clear()

        record.message(roomStateJson("room1", "u1", listOf("u1", "u2")))
        assertEquals(1, parentMessages.size)
        assertEquals("MULTIPLAYER_ROOM_STATE", json(parentMessages[0])["type"]?.jsonPrimitive?.content)
        assertEquals(
            MultiplayerConnectionState.Connected(roomId = "room1", userId = "u1", isHost = true),
            session.state.value,
        )

        parentMessages.clear()
        record.message("""{"type":"peer_data","userId":"u2","data":{"score":10}}""")
        assertEquals(1, parentMessages.size)
        val peer = json(parentMessages[0])
        assertEquals("MULTIPLAYER_PEER_DATA", peer["type"]?.jsonPrimitive?.content)
        assertEquals("10", (peer["data"] as JsonObject)["score"]?.jsonPrimitive?.content)

        // Non-member peer data is dropped like upstream MultiplayerManager.
        record.message("""{"type":"peer_data","userId":"stranger","data":{"score":99}}""")
        assertEquals(1, parentMessages.size)

        // Envelope unwrap + duplicate id dedup.
        val envelope = """{"type":"peer_data","userId":"u2","data":{"v":1,"id":"u2:s:1","data":{"move":"rock"}}}"""
        record.message(envelope)
        record.message(envelope)
        assertEquals(2, parentMessages.size)
        val unwrapped = json(parentMessages[1])
        assertEquals("MULTIPLAYER_PEER_DATA", unwrapped["type"]?.jsonPrimitive?.content)
        assertEquals("rock", (unwrapped["data"] as JsonObject)["move"]?.jsonPrimitive?.content)

        record.message("""{"type":"player_left","userId":"u2"}""")
        assertEquals(3, parentMessages.size)
        record.message("""{"type":"peer_data","userId":"u2","data":{"score":1}}""")
        assertEquals(3, parentMessages.size)

        // Signal frames never reach the game; server errors are relayed.
        record.message("""{"type":"signal","userId":"u2","signal":{"type":"offer","payload":{}}}""")
        assertEquals(3, parentMessages.size)
        record.message("""{"type":"error","code":"ROOM_CLOSED","message":"Room closed by host"}""")
        assertEquals(4, parentMessages.size)
        assertEquals("ROOM_CLOSED", json(parentMessages[3])["code"]?.jsonPrimitive?.content)
    }

    @Test
    fun gameMessagesForwardToActiveSocketAsExactWsJson() = runTest {
        val harness = SocketHarness()
        val parentMessages = mutableListOf<String>()
        val session = MultiplayerSession(
            createRoom = { error("unused") },
            joinRoom = { roomId ->
                RoomJoinResponse(
                    success = true,
                    roomId = roomId,
                    userId = "u1",
                    wsUrl = "/api/ws/multiplayer?roomId=$roomId&gameId=g1",
                )
            },
            leaveRoom = { },
            createTicket = { "t1" },
            openSocket = { wsUrl, ticket, onOpen, onMessage, onClosed, onFailure ->
                harness.openSocket(wsUrl, ticket, onOpen, onMessage, onClosed, onFailure)
            },
            onParentMessage = { parentMessages.add(it) },
            nowMillis = { 4242L },
            scope = backgroundScope,
            heartbeatIntervalMillis = 0L,
        )

        // Ignored before a socket is connected.
        session.handleGameMessage("""{"type":"MULTIPLAYER_SET_READY","ready":true}""")
        assertTrue(harness.records.isEmpty())

        session.connect("g1", "room1")
        val record = harness.records[0]
        record.open()
        record.socket.sent.clear()

        session.handleGameMessage("""{"type":"MULTIPLAYER_SET_READY","ready":true}""")
        session.handleGameMessage("""{"type":"MULTIPLAYER_INPUT","input":{"key":"ArrowLeft"},"timestamp":1}""")
        session.handleGameMessage("""{"type":"MULTIPLAYER_START_GAME"}""")
        session.handleGameMessage("""{"type":"MULTIPLAYER_CHAT","message":"hello"}""")
        session.handleGameMessage("""{"type":"MULTIPLAYER_REQUEST_STATE"}""")
        session.handleGameMessage("""{"type":"MULTIPLAYER_SEND_PEER_DATA","data":{"move":"rock"}}""")

        assertEquals(6, record.socket.sent.size)
        assertEquals("ready", json(record.socket.sent[0])["type"]?.jsonPrimitive?.content)
        assertEquals("true", json(record.socket.sent[0])["ready"]?.jsonPrimitive?.content)

        val input = json(record.socket.sent[1])
        assertEquals("input", input["type"]?.jsonPrimitive?.content)
        assertEquals("ArrowLeft", (input["input"] as JsonObject)["key"]?.jsonPrimitive?.content)
        assertEquals("4242", input["timestamp"]?.jsonPrimitive?.content)

        assertEquals("start_game", json(record.socket.sent[2])["type"]?.jsonPrimitive?.content)
        val chat = json(record.socket.sent[3])
        assertEquals("chat", chat["type"]?.jsonPrimitive?.content)
        assertEquals("hello", chat["message"]?.jsonPrimitive?.content)
        assertEquals("request_state", json(record.socket.sent[4])["type"]?.jsonPrimitive?.content)

        val peerWs = json(record.socket.sent[5])
        assertEquals("peer_data", peerWs["type"]?.jsonPrimitive?.content)
        val envelope = peerWs["data"] as JsonObject
        assertEquals("1", envelope["v"]?.jsonPrimitive?.content)
        assertTrue(envelope["id"]?.jsonPrimitive?.content?.startsWith("u1:") == true)
        assertEquals("rock", (envelope["data"] as JsonObject)["move"]?.jsonPrimitive?.content)

        // Invalid / oversized payloads are dropped.
        session.handleGameMessage("""{"type":"MULTIPLAYER_SET_READY","ready":"yes"}""")
        session.handleGameMessage("""{"type":"MULTIPLAYER_CHAT","message":"${"x".repeat(MAX_MULTIPLAYER_CHAT_LENGTH + 1)}"}""")
        assertEquals(6, record.socket.sent.size)
    }

    @Test
    fun disconnectClosesSocketLeavesRoomAndIgnoresStaleEvents() = runTest {
        val harness = SocketHarness()
        val parentMessages = mutableListOf<String>()
        val leaveRooms = mutableListOf<String>()
        val session = MultiplayerSession(
            createRoom = { error("unused") },
            joinRoom = { roomId ->
                RoomJoinResponse(
                    success = true,
                    roomId = roomId,
                    userId = "u1",
                    wsUrl = "/api/ws/multiplayer?roomId=$roomId&gameId=g1",
                )
            },
            leaveRoom = { leaveRooms.add(it) },
            createTicket = { "t1" },
            openSocket = { wsUrl, ticket, onOpen, onMessage, onClosed, onFailure ->
                harness.openSocket(wsUrl, ticket, onOpen, onMessage, onClosed, onFailure)
            },
            onParentMessage = { parentMessages.add(it) },
            scope = backgroundScope,
            heartbeatIntervalMillis = 0L,
        )

        session.connect("g1", "room1")
        val record = harness.records[0]
        record.open()
        parentMessages.clear()
        val socket = record.socket

        session.disconnect()

        assertEquals(1, socket.closeCalls)
        assertEquals(1000, socket.closedCode)
        assertEquals("Game disconnected", socket.closedReason)
        assertEquals(listOf("room1"), leaveRooms)
        assertEquals(MultiplayerConnectionState.Disconnected, session.state.value)
        assertTrue(parentMessages.isEmpty())

        val sentBefore = socket.sent.size
        record.message(roomStateJson("room1", "u1", listOf("u1")))
        record.close()
        record.fail(IOException("stale"))
        session.handleGameMessage("""{"type":"MULTIPLAYER_SET_READY","ready":true}""")
        advanceUntilIdle()

        assertTrue(parentMessages.isEmpty())
        assertEquals(sentBefore, socket.sent.size)
        assertEquals(listOf("room1"), leaveRooms)
    }

    @Test
    fun disconnectSwallowsLeaveFailure() = runTest {
        val harness = SocketHarness()
        val session = MultiplayerSession(
            createRoom = { error("unused") },
            joinRoom = { roomId ->
                RoomJoinResponse(
                    success = true,
                    roomId = roomId,
                    userId = "u1",
                    wsUrl = "/api/ws/multiplayer?roomId=$roomId&gameId=g1",
                )
            },
            leaveRoom = { throw IOException("offline") },
            createTicket = { "t1" },
            openSocket = { wsUrl, ticket, onOpen, onMessage, onClosed, onFailure ->
                harness.openSocket(wsUrl, ticket, onOpen, onMessage, onClosed, onFailure)
            },
            onParentMessage = { },
            scope = backgroundScope,
            heartbeatIntervalMillis = 0L,
        )

        session.connect("g1", "room1")
        harness.records[0].open()
        session.disconnect()

        assertEquals(MultiplayerConnectionState.Disconnected, session.state.value)
        assertEquals(1, harness.records[0].socket.closeCalls)
    }

    @Test
    fun disconnectDuringPendingTicketStaleConnectNeverOpensSocketOrEmitsError() = runTest {
        val harness = SocketHarness()
        val parentMessages = mutableListOf<String>()
        val leaveRooms = mutableListOf<String>()
        val joined = mutableListOf<String>()
        val ticketGate = CompletableDeferred<String>()
        val session = MultiplayerSession(
            createRoom = { error("unused") },
            joinRoom = { roomId ->
                joined.add(roomId)
                RoomJoinResponse(
                    success = true,
                    roomId = roomId,
                    userId = "u1",
                    wsUrl = "/api/ws/multiplayer?roomId=$roomId&gameId=g1",
                )
            },
            leaveRoom = { leaveRooms.add(it) },
            createTicket = { ticketGate.await() },
            openSocket = { wsUrl, ticket, onOpen, onMessage, onClosed, onFailure ->
                harness.openSocket(wsUrl, ticket, onOpen, onMessage, onClosed, onFailure)
            },
            onParentMessage = { parentMessages.add(it) },
            scope = backgroundScope,
            heartbeatIntervalMillis = 0L,
        )

        session.handleGameMessage("""{"type":"MULTIPLAYER_CONNECT","gameId":"g1","roomId":"room1"}""")
        runCurrent()
        assertEquals(listOf("room1"), joined)

        session.handleGameMessage("""{"type":"MULTIPLAYER_DISCONNECT"}""")
        runCurrent()
        assertEquals(MultiplayerConnectionState.Disconnected, session.state.value)
        assertEquals(listOf("room1"), leaveRooms)

        ticketGate.complete("late-ticket")
        runCurrent()

        assertTrue(harness.records.isEmpty())
        assertTrue(parentMessages.none { it.contains("MULTIPLAYER_ERROR") })
        assertEquals(listOf("room1"), leaveRooms)
    }

    @Test
    fun connectFailureMapsApiAndNetworkErrors() = runTest {
        val cases = listOf<Pair<Throwable, String>>(
            ApiException(401, null, "Unauthorized") to "UNAUTHENTICATED",
            ApiException(403, null, "Forbidden") to "FORBIDDEN",
            ApiException(429, null, "Rate limit exceeded") to "RATE_LIMITED",
            IOException("offline") to "NETWORK",
            ApiException(500, null, "Failed to join room") to "ROOM_JOIN_FAILED",
        )

        for ((failure, expectedCode) in cases) {
            val harness = SocketHarness()
            val parentMessages = mutableListOf<String>()
            val leaveRooms = mutableListOf<String>()
            val session = MultiplayerSession(
                createRoom = { error("createRoom should not be called with roomId") },
                joinRoom = { _ -> throw failure },
                leaveRoom = { leaveRooms.add(it) },
                createTicket = { "t1" },
                openSocket = { wsUrl, ticket, onOpen, onMessage, onClosed, onFailure ->
                    harness.openSocket(wsUrl, ticket, onOpen, onMessage, onClosed, onFailure)
                },
                onParentMessage = { parentMessages.add(it) },
                scope = backgroundScope,
                heartbeatIntervalMillis = 0L,
            )

            session.connect("g1", "room1")

            assertEquals(MultiplayerConnectionState.Disconnected, session.state.value)
            assertTrue(harness.records.isEmpty())
            assertTrue(leaveRooms.isEmpty())
            assertEquals(1, parentMessages.size)
            val error = json(parentMessages[0])
            assertEquals("MULTIPLAYER_ERROR", error["type"]?.jsonPrimitive?.content)
            assertEquals(expectedCode, error["code"]?.jsonPrimitive?.content)
            assertFalse(error["message"]?.jsonPrimitive?.content.isNullOrBlank())
        }
    }

    @Test
    fun ticketFailureEmitsConnectionErrorAndLeavesJoinedRoom() = runTest {
        val harness = SocketHarness()
        val parentMessages = mutableListOf<String>()
        val leaveRooms = mutableListOf<String>()
        val session = MultiplayerSession(
            createRoom = { error("unused") },
            joinRoom = { roomId ->
                RoomJoinResponse(
                    success = true,
                    roomId = roomId,
                    userId = "u1",
                    wsUrl = "/api/ws/multiplayer?roomId=$roomId&gameId=g1",
                )
            },
            leaveRoom = { leaveRooms.add(it) },
            createTicket = { throw ApiException(500, null, "Failed") },
            openSocket = { wsUrl, ticket, onOpen, onMessage, onClosed, onFailure ->
                harness.openSocket(wsUrl, ticket, onOpen, onMessage, onClosed, onFailure)
            },
            onParentMessage = { parentMessages.add(it) },
            scope = backgroundScope,
            heartbeatIntervalMillis = 0L,
        )

        session.connect("g1", "room1")

        assertEquals(MultiplayerConnectionState.Disconnected, session.state.value)
        assertEquals(listOf("room1"), leaveRooms)
        assertTrue(harness.records.isEmpty())
        val error = json(parentMessages.single())
        assertEquals("CONNECTION_ERROR", error["code"]?.jsonPrimitive?.content)
    }

    @Test
    fun unexpectedCloseAndFailureEmitSingleErrorAndLeave() = runTest {
        val harness = SocketHarness()
        val parentMessages = mutableListOf<String>()
        val leaveRooms = mutableListOf<String>()
        val session = MultiplayerSession(
            createRoom = { error("unused") },
            joinRoom = { roomId ->
                RoomJoinResponse(
                    success = true,
                    roomId = roomId,
                    userId = "u1",
                    wsUrl = "/api/ws/multiplayer?roomId=$roomId&gameId=g1",
                )
            },
            leaveRoom = { leaveRooms.add(it) },
            createTicket = { "t1" },
            openSocket = { wsUrl, ticket, onOpen, onMessage, onClosed, onFailure ->
                harness.openSocket(wsUrl, ticket, onOpen, onMessage, onClosed, onFailure)
            },
            onParentMessage = { parentMessages.add(it) },
            scope = backgroundScope,
            heartbeatIntervalMillis = 0L,
        )

        session.connect("g1", "room1")
        val record = harness.records[0]
        record.open()
        parentMessages.clear()

        record.close()
        runCurrent()

        assertEquals(1, parentMessages.size)
        assertEquals("DISCONNECTED", json(parentMessages[0])["code"]?.jsonPrimitive?.content)
        assertEquals(MultiplayerConnectionState.Disconnected, session.state.value)
        assertEquals(listOf("room1"), leaveRooms)

        record.close()
        record.fail()
        runCurrent()
        assertEquals(1, parentMessages.size)
        assertEquals(1, leaveRooms.size)

        val harness2 = SocketHarness()
        val parentMessages2 = mutableListOf<String>()
        val leaveRooms2 = mutableListOf<String>()
        val session2 = MultiplayerSession(
            createRoom = { error("unused") },
            joinRoom = { roomId ->
                RoomJoinResponse(
                    success = true,
                    roomId = roomId,
                    userId = "u1",
                    wsUrl = "/api/ws/multiplayer?roomId=$roomId&gameId=g1",
                )
            },
            leaveRoom = { leaveRooms2.add(it) },
            createTicket = { "t1" },
            openSocket = { wsUrl, ticket, onOpen, onMessage, onClosed, onFailure ->
                harness2.openSocket(wsUrl, ticket, onOpen, onMessage, onClosed, onFailure)
            },
            onParentMessage = { parentMessages2.add(it) },
            scope = backgroundScope,
            heartbeatIntervalMillis = 0L,
        )
        session2.connect("g1", "room1")
        val record2 = harness2.records[0]
        record2.open()
        parentMessages2.clear()
        record2.fail(IOException("connection reset"))

        assertEquals(1, parentMessages2.size)
        assertEquals("CONNECTION_ERROR", json(parentMessages2[0])["code"]?.jsonPrimitive?.content)
        assertEquals(MultiplayerConnectionState.Disconnected, session2.state.value)
        runCurrent()
        assertEquals(listOf("room1"), leaveRooms2)
    }

    @Test
    fun invalidConfigAndReconnectIgnoreOldGenerationCallbacks() = runTest {
        val harness = SocketHarness()
        val parentMessages = mutableListOf<String>()
        val leaveRooms = mutableListOf<String>()
        val joined = mutableListOf<String>()
        val session = MultiplayerSession(
            createRoom = { error("unused") },
            joinRoom = { roomId ->
                joined.add(roomId)
                RoomJoinResponse(
                    success = true,
                    roomId = roomId,
                    userId = "u1",
                    wsUrl = "/api/ws/multiplayer?roomId=$roomId&gameId=g1",
                )
            },
            leaveRoom = { leaveRooms.add(it) },
            createTicket = { "ticket-${joined.size}" },
            openSocket = { wsUrl, ticket, onOpen, onMessage, onClosed, onFailure ->
                harness.openSocket(wsUrl, ticket, onOpen, onMessage, onClosed, onFailure)
            },
            onParentMessage = { parentMessages.add(it) },
            scope = backgroundScope,
            heartbeatIntervalMillis = 0L,
        )

        session.handleGameMessage("""{"type":"MULTIPLAYER_CONNECT","gameId":""}""")
        advanceUntilIdle()
        assertEquals(1, parentMessages.size)
        assertEquals("INVALID_CONFIG", json(parentMessages[0])["code"]?.jsonPrimitive?.content)
        assertTrue(harness.records.isEmpty())

        parentMessages.clear()
        session.connect("g1", "room1")
        val first = harness.records[0]
        first.open()
        parentMessages.clear()

        session.connect("g1", "room2")

        assertEquals(1, first.socket.closeCalls)
        assertEquals(listOf("room1"), leaveRooms)
        assertEquals(2, harness.records.size)
        val second = harness.records[1]
        second.open()
        assertEquals(
            MultiplayerConnectionState.Connected(roomId = "room2", userId = "u1", isHost = false),
            session.state.value,
        )
        parentMessages.clear()

        first.message(roomStateJson("room1", "u1", listOf("u1")))
        first.close()
        first.fail(IOException("stale"))
        advanceUntilIdle()

        assertTrue(parentMessages.none { it.contains("MULTIPLAYER_ERROR") })
        assertTrue(parentMessages.none { it.contains("MULTIPLAYER_ROOM_STATE") })
        assertEquals(listOf("room1"), leaveRooms)

        second.message(roomStateJson("room2", "u1", listOf("u1")))
        assertEquals(1, parentMessages.size)
        assertEquals("MULTIPLAYER_ROOM_STATE", json(parentMessages[0])["type"]?.jsonPrimitive?.content)
    }

    @Test
    fun duplicateConnectForActivePendingTargetIsIgnoredAndRetryAllowedAfterDisconnectOrFailure() = runTest {
        val harness = SocketHarness()
        val parentMessages = mutableListOf<String>()
        val joined = mutableListOf<String>()
        val leaveRooms = mutableListOf<String>()
        val ticketRooms = mutableListOf<String>()
        val session = MultiplayerSession(
            createRoom = { error("unused") },
            joinRoom = { roomId ->
                joined.add(roomId)
                RoomJoinResponse(
                    success = true,
                    roomId = roomId,
                    userId = "u1",
                    wsUrl = "/api/ws/multiplayer?roomId=$roomId&gameId=g1",
                )
            },
            leaveRoom = { leaveRooms.add(it) },
            createTicket = { roomId ->
                ticketRooms.add(roomId)
                "ticket-${ticketRooms.size}"
            },
            openSocket = { wsUrl, ticket, onOpen, onMessage, onClosed, onFailure ->
                harness.openSocket(wsUrl, ticket, onOpen, onMessage, onClosed, onFailure)
            },
            onParentMessage = { parentMessages.add(it) },
            nowMillis = { 1000L },
            scope = backgroundScope,
            heartbeatIntervalMillis = 0L,
        )

        val connectMessage = """{"type":"MULTIPLAYER_CONNECT","gameId":"g1","roomId":"room1"}"""
        session.handleGameMessage(connectMessage)
        runCurrent()
        assertEquals(listOf("room1"), joined)
        assertEquals(listOf("room1"), ticketRooms)
        assertEquals(1, harness.records.size)

        // Duplicate while connecting is ignored (no second join/ticket/socket).
        session.handleGameMessage(connectMessage)
        runCurrent()
        assertEquals(1, joined.size)
        assertEquals(1, ticketRooms.size)
        assertEquals(1, harness.records.size)

        harness.records[0].open()
        assertEquals(
            MultiplayerConnectionState.Connected(roomId = "room1", userId = "u1", isHost = false),
            session.state.value,
        )

        // Duplicate while connected is also ignored.
        session.handleGameMessage(connectMessage)
        runCurrent()
        assertEquals(1, joined.size)
        assertEquals(1, ticketRooms.size)
        assertEquals(1, harness.records.size)

        session.handleGameMessage("""{"type":"MULTIPLAYER_DISCONNECT"}""")
        runCurrent()
        assertEquals(MultiplayerConnectionState.Disconnected, session.state.value)
        assertEquals(listOf("room1"), leaveRooms)

        // Retry after disconnect is allowed.
        session.handleGameMessage(connectMessage)
        runCurrent()
        assertEquals(2, joined.size)
        assertEquals(2, ticketRooms.size)
        assertEquals(2, harness.records.size)
        val second = harness.records[1]
        second.open()
        second.fail(IOException("connection reset"))
        runCurrent()
        assertEquals(MultiplayerConnectionState.Disconnected, session.state.value)

        // Retry after failure is allowed too.
        session.handleGameMessage(connectMessage)
        runCurrent()
        assertEquals(3, joined.size)
        assertEquals(3, ticketRooms.size)
        assertEquals(3, harness.records.size)
        assertTrue(parentMessages.none { it.contains("MULTIPLAYER_CONNECT") })
    }

    @Test
    fun invalidSocketUrlEmitsConnectionErrorAndLeavesRoom() = runTest {
        val parentMessages = mutableListOf<String>()
        val leaveRooms = mutableListOf<String>()
        val session = MultiplayerSession(
            createRoom = { error("unused") },
            joinRoom = { roomId ->
                RoomJoinResponse(
                    success = true,
                    roomId = roomId,
                    userId = "u1",
                    wsUrl = "/api/ws/multiplayer?roomId=$roomId&gameId=g1",
                )
            },
            leaveRoom = { leaveRooms.add(it) },
            createTicket = { "t1" },
            openSocket = { _, _, _, _, _, _ ->
                throw IllegalArgumentException("Invalid multiplayer WebSocket URL")
            },
            onParentMessage = { parentMessages.add(it) },
            nowMillis = { 1000L },
            scope = backgroundScope,
            heartbeatIntervalMillis = 0L,
        )

        session.connect("g1", "room1")

        assertEquals(MultiplayerConnectionState.Disconnected, session.state.value)
        assertEquals(listOf("room1"), leaveRooms)
        val error = json(parentMessages.single())
        assertEquals("MULTIPLAYER_ERROR", error["type"]?.jsonPrimitive?.content)
        assertEquals("CONNECTION_ERROR", error["code"]?.jsonPrimitive?.content)
    }

    @Test
    fun disposeCancelsPendingConnectWithoutCancellingParentScope() = runTest {
        val harness = SocketHarness()
        val ticketGate = CompletableDeferred<String>()
        val leaveRooms = mutableListOf<String>()
        val parentJob = backgroundScope.coroutineContext[Job]!!
        val session = MultiplayerSession(
            createRoom = { error("unused") },
            joinRoom = { roomId ->
                RoomJoinResponse(
                    success = true,
                    roomId = roomId,
                    userId = "u1",
                    wsUrl = "/api/ws/multiplayer?roomId=$roomId&gameId=g1",
                )
            },
            leaveRoom = { leaveRooms.add(it) },
            createTicket = { ticketGate.await() },
            openSocket = { wsUrl, ticket, onOpen, onMessage, onClosed, onFailure ->
                harness.openSocket(wsUrl, ticket, onOpen, onMessage, onClosed, onFailure)
            },
            onParentMessage = { },
            scope = backgroundScope,
            heartbeatIntervalMillis = 0L,
        )

        session.handleGameMessage("""{"type":"MULTIPLAYER_CONNECT","gameId":"g1","roomId":"room1"}""")
        runCurrent()
        session.dispose()
        assertTrue(parentJob.isActive)
        assertEquals(MultiplayerConnectionState.Disconnected, session.state.value)

        ticketGate.complete("late-ticket")
        runCurrent()
        assertTrue(harness.records.isEmpty())
        assertEquals(MultiplayerConnectionState.Disconnected, session.state.value)
        assertEquals(listOf("room1"), leaveRooms)
    }

    @Test
    fun repositorySocketUrlAcceptsRelativeAndWssFlaxiaHostsOnly() {
        val relative = buildMultiplayerSocketUrl(
            "/api/ws/multiplayer?roomId=r1&gameId=g1&token=stale",
            "ticket-1",
        )
        assertEquals("https", relative.scheme)
        assertEquals("flaxia.app", relative.host)
        assertEquals("/api/ws/multiplayer", relative.encodedPath)
        assertEquals("r1", relative.queryParameter("roomId"))
        assertEquals("g1", relative.queryParameter("gameId"))
        assertEquals("ticket-1", relative.queryParameter("ticket"))
        assertNull(relative.queryParameter("token"))

        val wss = buildMultiplayerSocketUrl(
            "wss://flaxia.app/api/ws/multiplayer?roomId=r1&gameId=g1",
            "ticket-2",
        )
        assertEquals("https", wss.scheme)
        assertEquals("flaxia.app", wss.host)
        assertEquals("ticket-2", wss.queryParameter("ticket"))

        val subdomain = buildMultiplayerSocketUrl(
            "wss://edge.flaxia.app/api/ws/multiplayer",
            "ticket-3",
        )
        assertEquals("https", subdomain.scheme)
        assertEquals("edge.flaxia.app", subdomain.host)
        assertEquals("ticket-3", subdomain.queryParameter("ticket"))

        val invalid = listOf(
            "",
            "ws://flaxia.app/api/ws/multiplayer",
            "ws://localhost:8787/api/ws/multiplayer",
            "http://flaxia.app/api/ws/multiplayer",
            "https://flaxia.app/api/ws/multiplayer",
            "wss://evil.example/api/ws/multiplayer",
            "wss://flaxia.app.evil.example/api/ws/multiplayer",
            "wss://evilflaxia.app/api/ws/multiplayer",
        )
        invalid.forEach { url ->
            try {
                buildMultiplayerSocketUrl(url, "ticket")
                throw AssertionError("Expected invalid URL rejection for $url")
            } catch (e: IllegalArgumentException) {
                assertEquals("Invalid multiplayer WebSocket URL", e.message)
            }
        }
    }
}
