package io.github.mikan256.flaxiapulse.data.multiplayer

import io.github.mikan256.flaxiapulse.data.api.FlaxiaJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MultiplayerProtocolTest {
    private fun assertJsonEquals(expected: String, actual: String) {
        assertEquals(
            FlaxiaJson.parseToJsonElement(expected),
            FlaxiaJson.parseToJsonElement(actual),
        )
    }

    private fun single(serverJson: String, gameId: String = "game1"): String {
        val messages = serverMessageToParentMessages(serverJson, gameId)
        assertEquals(1, messages.size)
        return messages[0]
    }

    @Test
    fun mapsRoomStateAndPlayerEvents() {
        assertJsonEquals(
            """{"type":"MULTIPLAYER_ROOM_STATE","room":{"roomId":"r1","gameId":"g1","hostId":"u1","status":"lobby","maxPlayers":8,"isPublic":true,"createdAt":1700000000000},"players":[{"userId":"u1","username":"alice","displayName":"Alice","avatarKey":null,"isReady":false,"isHost":true}]}""",
            single(
                """{"type":"room_state","room":{"roomId":"r1","gameId":"g1","hostId":"u1","status":"lobby","maxPlayers":8,"isPublic":true,"createdAt":1700000000000},"players":[{"userId":"u1","username":"alice","displayName":"Alice","avatarKey":null,"isReady":false,"isHost":true}]}""",
            ),
        )
        assertJsonEquals(
            """{"type":"MULTIPLAYER_PLAYER_JOINED","player":{"userId":"u2","username":"bob","displayName":null,"avatarKey":null,"isReady":false,"isHost":false}}""",
            single(
                """{"type":"player_joined","player":{"userId":"u2","username":"bob","displayName":null,"avatarKey":null,"isReady":false,"isHost":false}}""",
            ),
        )
        assertJsonEquals(
            """{"type":"MULTIPLAYER_PLAYER_LEFT","userId":"u2"}""",
            single("""{"type":"player_left","userId":"u2"}"""),
        )
        assertJsonEquals(
            """{"type":"MULTIPLAYER_PLAYER_READY","userId":"u1","ready":true}""",
            single("""{"type":"player_ready","userId":"u1","ready":true}"""),
        )
        assertJsonEquals(
            """{"type":"MULTIPLAYER_GAME_START"}""",
            single("""{"type":"game_start"}"""),
        )
    }

    @Test
    fun mapsStateInputGameOverHostChatAndError() {
        assertJsonEquals(
            """{"type":"MULTIPLAYER_STATE","gameId":"game1","state":{"score":100},"timestamp":500}""",
            single("""{"type":"game_state","state":{"score":100},"timestamp":500}""", gameId = "game1"),
        )
        assertJsonEquals(
            """{"type":"MULTIPLAYER_PLAYER_INPUT","userId":"u2","input":{"key":"a"}}""",
            single("""{"type":"player_input","userId":"u2","input":{"key":"a"}}"""),
        )
        assertJsonEquals(
            """{"type":"MULTIPLAYER_GAME_OVER","winner":"u1","scores":{"u1":100,"u2":50}}""",
            single("""{"type":"game_over","winner":"u1","scores":{"u1":100,"u2":50}}"""),
        )
        assertJsonEquals(
            """{"type":"MULTIPLAYER_GAME_OVER","winner":"u1"}""",
            single("""{"type":"game_over","winner":"u1"}"""),
        )
        assertJsonEquals(
            """{"type":"MULTIPLAYER_HOST_CHANGED","newHostId":"u2"}""",
            single("""{"type":"host_changed","newHostId":"u2"}"""),
        )
        assertJsonEquals(
            """{"type":"MULTIPLAYER_CHAT","userId":"u2","username":"bob","message":"hi"}""",
            single("""{"type":"chat","userId":"u2","username":"bob","message":"hi"}"""),
        )
        assertJsonEquals(
            """{"type":"MULTIPLAYER_ERROR","code":"ROOM_CLOSED","message":"Room closed by host"}""",
            single("""{"type":"error","code":"ROOM_CLOSED","message":"Room closed by host"}"""),
        )
    }

    @Test
    fun ignoresSignalsUnknownMalformedAndIncompleteServerFrames() {
        assertTrue(serverMessageToParentMessages("""{"type":"signal","userId":"u2","signal":{"type":"offer","payload":{}}}""", "g1").isEmpty())
        assertTrue(serverMessageToParentMessages("""{"type":"unknown","x":1}""", "g1").isEmpty())
        assertTrue(serverMessageToParentMessages("not json", "g1").isEmpty())
        assertTrue(serverMessageToParentMessages("""{"roomId":"r1"}""", "g1").isEmpty())
        assertTrue(serverMessageToParentMessages("""{"type":"room_state","players":[]}""", "g1").isEmpty())
        assertTrue(serverMessageToParentMessages("""{"type":"player_joined"}""", "g1").isEmpty())
        assertTrue(
            serverMessageToParentMessages(
                """{"type":"chat","userId":"u1","username":"alice","message":"${"x".repeat(MAX_MULTIPLAYER_CHAT_LENGTH + 1)}"}""",
                "g1",
            ).isEmpty(),
        )
        assertTrue(
            serverMessageToParentMessages(
                """{"type":"player_input","userId":"u2","input":{"blob":"${"x".repeat(MAX_MULTIPLAYER_PEER_DATA_BYTES + 10)}"}}""",
                "g1",
            ).isEmpty(),
        )
    }

    @Test
    fun gatesPeerDataByMembershipUnwrapsEnvelopeAndDeduplicates() {
        val members = setOf("u1", "u2")
        val seen = mutableSetOf<String>()

        val raw = serverMessageToParentMessages(
            """{"type":"peer_data","userId":"u2","data":{"score":100}}""",
            "g1",
            memberIds = members,
            seenPeerEnvelopeIds = seen,
        )
        assertEquals(1, raw.size)
        assertJsonEquals("""{"type":"MULTIPLAYER_PEER_DATA","data":{"score":100}}""", raw[0])

        assertTrue(
            serverMessageToParentMessages(
                """{"type":"peer_data","userId":"stranger","data":{"score":100}}""",
                "g1",
                memberIds = members,
                seenPeerEnvelopeIds = seen,
            ).isEmpty(),
        )

        val envelope = """{"type":"peer_data","userId":"u2","data":{"v":1,"id":"u2:s:1","data":{"move":"rock"}}}"""
        val first = serverMessageToParentMessages(envelope, "g1", members, seen)
        assertEquals(1, first.size)
        assertJsonEquals("""{"type":"MULTIPLAYER_PEER_DATA","data":{"move":"rock"}}""", first[0])
        assertTrue(serverMessageToParentMessages(envelope, "g1", members, seen).isEmpty())

        val legacyRaw = serverMessageToParentMessages(
            """{"type":"peer_data","userId":"u2","data":{"legacy":true}}""",
            "g1",
            members,
            seen,
        )
        assertEquals(1, legacyRaw.size)
        assertJsonEquals("""{"type":"MULTIPLAYER_PEER_DATA","data":{"legacy":true}}""", legacyRaw[0])

        assertTrue(
            serverMessageToParentMessages(
                """{"type":"peer_data","userId":"u1","data":{"blob":"${"x".repeat(MAX_MULTIPLAYER_PEER_DATA_BYTES + 10)}"}}""",
                "g1",
                members,
                seen,
            ).isEmpty(),
        )
    }

    @Test
    fun mapsGameBridgeMessagesToWsFrames() {
        fun ws(game: String, now: Long = 4242L, envelopeId: String? = "u1:session:1"): List<String> =
            gameMessageToWsMessages(game, nowMillis = now, peerEnvelopeId = envelopeId)

        val ready = ws("""{"type":"MULTIPLAYER_SET_READY","ready":true}""")
        assertEquals(1, ready.size)
        assertJsonEquals("""{"type":"ready","ready":true}""", ready[0])

        val notReady = ws("""{"type":"MULTIPLAYER_SET_READY","ready":false}""")
        assertJsonEquals("""{"type":"ready","ready":false}""", notReady[0])
        assertTrue(ws("""{"type":"MULTIPLAYER_SET_READY","ready":"true"}""").isEmpty())

        assertJsonEquals(
            """{"type":"start_game"}""",
            ws("""{"type":"MULTIPLAYER_START_GAME"}""")[0],
        )
        assertJsonEquals(
            """{"type":"request_state"}""",
            ws("""{"type":"MULTIPLAYER_REQUEST_STATE"}""")[0],
        )

        val input = ws("""{"type":"MULTIPLAYER_INPUT","input":{"key":"a"},"timestamp":123}""", now = 999L)
        assertJsonEquals(
            """{"type":"input","input":{"key":"a"},"timestamp":999}""",
            input[0],
        )
        val missingInput = ws("""{"type":"MULTIPLAYER_INPUT"}""", now = 999L)
        assertJsonEquals("""{"type":"input","timestamp":999}""", missingInput[0])
        assertTrue(
            ws("""{"type":"MULTIPLAYER_INPUT","input":{"blob":"${"x".repeat(MAX_MULTIPLAYER_PEER_DATA_BYTES + 10)}"}}""").isEmpty(),
        )

        val chat = ws("""{"type":"MULTIPLAYER_CHAT","message":"hello"}""")
        assertJsonEquals("""{"type":"chat","message":"hello"}""", chat[0])
        assertJsonEquals("""{"type":"chat","message":""}""", ws("""{"type":"MULTIPLAYER_CHAT"}""")[0])
        assertTrue(ws("""{"type":"MULTIPLAYER_CHAT","message":123}""").isEmpty())
        assertTrue(
            ws("""{"type":"MULTIPLAYER_CHAT","message":"${"x".repeat(MAX_MULTIPLAYER_CHAT_LENGTH + 1)}"}""").isEmpty(),
        )

        val peer = ws(
            """{"type":"MULTIPLAYER_SEND_PEER_DATA","data":{"hello":"world"}}""",
            envelopeId = "u1:session:7",
        )
        assertEquals(1, peer.size)
        assertJsonEquals(
            """{"type":"peer_data","data":{"v":1,"id":"u1:session:7","data":{"hello":"world"}}}""",
            peer[0],
        )
        assertTrue(
            ws("""{"type":"MULTIPLAYER_SEND_PEER_DATA","data":{"blob":"${"x".repeat(MAX_MULTIPLAYER_PEER_DATA_BYTES + 10)}"}}""").isEmpty(),
        )

        assertTrue(ws("""{"type":"MULTIPLAYER_CONNECT","gameId":"g1"}""").isEmpty())
        assertTrue(ws("""{"type":"MULTIPLAYER_DISCONNECT"}""").isEmpty())
        assertTrue(ws("""{"type":"UNKNOWN"}""").isEmpty())
        assertTrue(ws("not json").isEmpty())
    }

    @Test
    fun parsesBridgeMessagesAndBuildsRelayHelpers() {
        val connect = parseGameBridgeMessage(
            """{"type":"MULTIPLAYER_CONNECT","gameId":"g1","roomId":"r1","ignored":true}""",
        )
        assertNotNull(connect)
        assertEquals("MULTIPLAYER_CONNECT", connect?.type)
        assertEquals("g1", connect?.stringField("gameId"))
        assertEquals("r1", connect?.stringField("roomId"))
        assertNull(connect?.stringField("missing"))

        val ready = parseGameBridgeMessage("""{"type":"MULTIPLAYER_SET_READY","ready":true}""")
        assertEquals(true, ready?.booleanField("ready"))
        assertNull(ready?.booleanField("missing"))

        assertNull(parseGameBridgeMessage("""{"type":"MULTIPLAYER_DISCONNECT"}""")?.stringField("gameId"))
        assertNull(parseGameBridgeMessage("not json"))
        assertNull(parseGameBridgeMessage("""{"type":123}"""))
        assertEquals("player_ready", extractType("""{"type":"player_ready","userId":"u1","ready":true}"""))
        assertNull(extractType("[]"))

        val p2p = p2pRelayMessages()
        assertEquals(1, p2p.size)
        assertJsonEquals("""{"type":"MULTIPLAYER_P2P_STATE","state":"disconnected"}""", p2p[0])

        assertJsonEquals(
            """{"type":"MULTIPLAYER_ERROR","code":"ROOM_CLOSED","message":"Room closed by host"}""",
            multiplayerErrorMessage("ROOM_CLOSED", "Room closed by host"),
        )
    }
}
