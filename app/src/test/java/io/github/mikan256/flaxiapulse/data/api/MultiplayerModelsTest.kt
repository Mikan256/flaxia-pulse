package io.github.mikan256.flaxiapulse.data.api

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MultiplayerModelsTest {
    @Test
    fun serializesCreateRoomRequestOmittingNullOptionals() {
        val minimal = FlaxiaJson.encodeToString(CreateRoomRequest(gameId = "game1"))
        val minimalObj = FlaxiaJson.parseToJsonElement(minimal) as JsonObject
        assertEquals("game1", minimalObj["gameId"]?.jsonPrimitive?.content)
        assertFalse(minimalObj.containsKey("maxPlayers"))
        assertFalse(minimalObj.containsKey("isPublic"))
        assertFalse(minimalObj.containsKey("metadata"))

        val metadata = buildJsonObject { put("mode", JsonPrimitive("duel")) }
        val full = FlaxiaJson.encodeToString(
            CreateRoomRequest(
                gameId = "game1",
                maxPlayers = 4,
                isPublic = false,
                metadata = metadata,
            ),
        )
        val fullObj = FlaxiaJson.parseToJsonElement(full) as JsonObject
        assertEquals("game1", fullObj["gameId"]?.jsonPrimitive?.content)
        assertEquals("4", fullObj["maxPlayers"]?.jsonPrimitive?.content)
        assertEquals("false", fullObj["isPublic"]?.jsonPrimitive?.content)
        assertEquals(metadata, fullObj["metadata"] as JsonObject)
    }

    @Test
    fun parsesRoomCreateAndJoinResponses() {
        val created = FlaxiaJson.decodeFromString<RoomCreateResponse>(
            """{"roomId":"r1","gameId":"g1","hostId":"u1","maxPlayers":8,"isPublic":true,"createdAt":"2026-12-30T00:00:00.000Z","ignored":"x"}""",
        )
        assertEquals("r1", created.roomId)
        assertEquals("g1", created.gameId)
        assertEquals("u1", created.hostId)
        assertEquals(8, created.maxPlayers)
        assertTrue(created.isPublic)
        assertEquals("2026-12-30T00:00:00.000Z", created.createdAt)

        val join = FlaxiaJson.decodeFromString<RoomJoinResponse>(
            """{"success":true,"roomId":"r1","userId":"u1","wsUrl":"/api/ws/multiplayer?roomId=r1&gameId=g1"}""",
        )
        assertTrue(join.success)
        assertEquals("r1", join.roomId)
        assertEquals("u1", join.userId)
        assertEquals("/api/ws/multiplayer?roomId=r1&gameId=g1", join.wsUrl)

        val defaults = FlaxiaJson.decodeFromString<RoomJoinResponse>("{}")
        assertFalse(defaults.success)
        assertEquals("", defaults.roomId)
        assertEquals("", defaults.userId)
        assertEquals("", defaults.wsUrl)
    }

    @Test
    fun parsesLeaveAndSocketTicketResponses() {
        val leave = FlaxiaJson.decodeFromString<LeaveRoomResponse>("""{"success":true}""")
        assertTrue(leave.success)
        assertFalse(FlaxiaJson.decodeFromString<LeaveRoomResponse>("{}").success)

        val ticket = FlaxiaJson.decodeFromString<SocketTicketResponse>("""{"ticket":"opaque"}""")
        assertEquals("opaque", ticket.ticket)
        assertEquals("", FlaxiaJson.decodeFromString<SocketTicketResponse>("{}").ticket)
    }

    @Test
    fun serializesScoreRequestAndParsesScoreResponses() {
        val minimal = FlaxiaJson.encodeToString(SubmitScoreRequest(gameId = "g1", score = 1234.5))
        val minimalObj = FlaxiaJson.parseToJsonElement(minimal) as JsonObject
        assertEquals("g1", minimalObj["gameId"]?.jsonPrimitive?.content)
        assertEquals("1234.5", minimalObj["score"]?.jsonPrimitive?.content)
        assertFalse(minimalObj.containsKey("label"))
        assertFalse(minimalObj.containsKey("metadata"))

        val metadata = buildJsonObject { put("level", JsonPrimitive(3)) }
        val full = FlaxiaJson.encodeToString(
            SubmitScoreRequest(gameId = "g1", score = 10.0, label = "best", metadata = metadata),
        )
        val fullObj = FlaxiaJson.parseToJsonElement(full) as JsonObject
        assertEquals("best", fullObj["label"]?.jsonPrimitive?.content)
        assertEquals(metadata, fullObj["metadata"] as JsonObject)

        val submitted = FlaxiaJson.decodeFromString<SubmitScoreResponse>(
            """{"id":"s1","score":100.5,"label":null}""",
        )
        assertEquals("s1", submitted.id)
        assertEquals(100.5, submitted.score, 0.0)
        assertNull(submitted.label)

        val defaultSubmitted = FlaxiaJson.decodeFromString<SubmitScoreResponse>("{}")
        assertEquals("", defaultSubmitted.id)
        assertEquals(0.0, defaultSubmitted.score, 0.0)
        assertNull(defaultSubmitted.label)

        val leaderboard = FlaxiaJson.decodeFromString<ScoresResponse>(
            """{"scores":[{"id":"s1","game_id":"g1","user_id":"u1","score":42,"label":"hi","metadata":"{\"level\":2}","created_at":"2026-12-30T00:00:00Z","username":"alice","display_name":"Alice","avatar_key":"a.png","badge_type":"flaxia_plus","name_color":"#ef4444"}]}""",
        )
        assertEquals(1, leaderboard.scores.size)
        val entry = leaderboard.scores[0]
        assertEquals("s1", entry.id)
        assertEquals("g1", entry.gameId)
        assertEquals("u1", entry.userId)
        assertEquals(42.0, entry.score, 0.0)
        assertEquals("hi", entry.label)
        assertEquals("""{"level":2}""", (entry.metadata as JsonPrimitive).content)
        assertEquals("2026-12-30T00:00:00Z", entry.createdAt)
        assertEquals("alice", entry.username)
        assertEquals("Alice", entry.displayName)
        assertEquals("a.png", entry.avatarKey)
        assertEquals("flaxia_plus", entry.badgeType)
        assertEquals("#ef4444", entry.nameColor)

        assertTrue(FlaxiaJson.decodeFromString<ScoresResponse>("{}").scores.isEmpty())
    }
}
