package io.github.mikan256.flaxiapulse.data.multiplayer

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put

internal val MultiplayerProtocolJson: Json = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    encodeDefaults = true
}

const val MAX_MULTIPLAYER_ID_LENGTH = 128
const val MAX_MULTIPLAYER_CHAT_LENGTH = 500
const val MAX_MULTIPLAYER_PEER_DATA_BYTES = 65_536
const val MAX_MULTIPLAYER_WS_FRAME_BYTES = 131_072

private const val PEER_ENVELOPE_VERSION = 1

data class GameBridgeMessage(
    val type: String,
    val payload: JsonObject,
) {
    fun stringField(key: String): String? = payload.stringField(key)

    fun booleanField(key: String): Boolean? = payload.booleanField(key)
}

internal fun JsonObject.stringField(key: String): String? {
    val value = this[key] as? JsonPrimitive ?: return null
    if (value is JsonNull || !value.isString) return null
    return value.contentOrNull
}

internal fun JsonObject.booleanField(key: String): Boolean? {
    val value = this[key] as? JsonPrimitive ?: return null
    if (value is JsonNull || value.isString) return null
    return value.booleanOrNull
}

internal fun parseMultiplayerJsonObject(json: String): JsonObject? =
    runCatching { MultiplayerProtocolJson.parseToJsonElement(json) as? JsonObject }.getOrNull()

fun parseGameBridgeMessage(gameJson: String): GameBridgeMessage? {
    val payload = parseMultiplayerJsonObject(gameJson) ?: return null
    val type = payload.stringField("type") ?: return null
    if (type.isEmpty()) return null
    return GameBridgeMessage(type = type, payload = payload)
}

fun extractType(json: String): String? = parseMultiplayerJsonObject(json)?.stringField("type")

fun multiplayerErrorMessage(code: String, message: String): String = buildJsonObject {
    put("type", "MULTIPLAYER_ERROR")
    put("code", code)
    put("message", message)
}.toString()

/**
 * Relay-only sessions advertise P2P as disconnected so games can show relay status and keep using
 * MULTIPLAYER_SEND_PEER_DATA / MULTIPLAYER_PEER_DATA. Upstream P2POverlay only reports
 * 'connected' | 'disconnected' (never 'failed').
 */
fun p2pRelayMessages(): List<String> = listOf(
    buildJsonObject {
        put("type", "MULTIPLAYER_P2P_STATE")
        put("state", "disconnected")
    }.toString(),
)

/**
 * Maps one server WebSocket JSON frame to the parent→game postMessage frame(s) used by the
 * upstream MultiplayerManager.relayToGame(). `signal` frames are ignored (relay-only, no WebRTC).
 *
 * @param gameId value injected into MULTIPLAYER_STATE, mirroring the upstream manager config.
 * @param memberIds current room member user IDs used to gate `peer_data`; null skips membership
 * filtering (tests / callers without roster tracking).
 * @param seenPeerEnvelopeIds optional dedup set for peer-data envelopes (upstream dedups by id).
 */
fun serverMessageToParentMessages(
    serverJson: String,
    gameId: String,
    memberIds: Set<String>? = null,
    seenPeerEnvelopeIds: MutableSet<String>? = null,
): List<String> {
    val data = parseMultiplayerJsonObject(serverJson) ?: return emptyList()
    val type = data.stringField("type") ?: return emptyList()

    val parent: JsonObject = when (type) {
        "room_state" -> {
            val room = data["room"] as? JsonObject ?: return emptyList()
            val players = data["players"] as? JsonArray ?: JsonArray(emptyList<JsonElement>())
            buildJsonObject {
                put("type", "MULTIPLAYER_ROOM_STATE")
                put("room", room)
                put("players", players)
            }
        }

        "player_joined" -> {
            val player = data["player"] as? JsonObject ?: return emptyList()
            buildJsonObject {
                put("type", "MULTIPLAYER_PLAYER_JOINED")
                put("player", player)
            }
        }

        "player_left" -> buildJsonObject {
            put("type", "MULTIPLAYER_PLAYER_LEFT")
            putIfPresent("userId", data["userId"])
        }

        "player_ready" -> buildJsonObject {
            put("type", "MULTIPLAYER_PLAYER_READY")
            putIfPresent("userId", data["userId"])
            putIfPresent("ready", data["ready"])
        }

        "game_start" -> buildJsonObject {
            put("type", "MULTIPLAYER_GAME_START")
        }

        "game_state" -> buildJsonObject {
            put("type", "MULTIPLAYER_STATE")
            put("gameId", gameId)
            putIfPresent("state", data["state"])
            putIfPresent("timestamp", data["timestamp"])
        }

        "player_input" -> {
            val input = data["input"]
            if (input != null && jsonElementLength(input) > MAX_MULTIPLAYER_PEER_DATA_BYTES) {
                return emptyList()
            }
            buildJsonObject {
                put("type", "MULTIPLAYER_PLAYER_INPUT")
                putIfPresent("userId", data["userId"])
                putIfPresent("input", input)
            }
        }

        "game_over" -> buildJsonObject {
            put("type", "MULTIPLAYER_GAME_OVER")
            putIfPresent("winner", data["winner"])
            putIfPresent("scores", data["scores"])
        }

        "host_changed" -> buildJsonObject {
            put("type", "MULTIPLAYER_HOST_CHANGED")
            putIfPresent("newHostId", data["newHostId"])
        }

        "chat" -> {
            val rawMessage = data["message"]
            if (rawMessage != null) {
                val primitive = rawMessage as? JsonPrimitive
                if (primitive == null || primitive is JsonNull || !primitive.isString) return emptyList()
                val text = primitive.contentOrNull ?: ""
                if (text.length > MAX_MULTIPLAYER_CHAT_LENGTH) return emptyList()
            }
            buildJsonObject {
                put("type", "MULTIPLAYER_CHAT")
                putIfPresent("userId", data["userId"])
                putIfPresent("username", data["username"])
                putIfPresent("message", rawMessage)
            }
        }

        "error" -> buildJsonObject {
            put("type", "MULTIPLAYER_ERROR")
            putIfPresent("code", data["code"])
            putIfPresent("message", data["message"])
        }

        "signal" -> return emptyList()

        "peer_data" -> mapPeerData(data, memberIds, seenPeerEnvelopeIds) ?: return emptyList()

        else -> return emptyList()
    }

    return listOf(parent.toString())
}

/**
 * Maps one game→parent bridge message to the server WebSocket frame(s) to send.
 *
 * Mirrors MultiplayerManager.handleGameMessage():
 * - input `timestamp` is always the current client time (a timestamp sent by the game is ignored).
 * - peer data is wrapped in the v1 relay envelope `{v:1,id,data}` (the upstream relay always
 *   carries the dedup envelope even when P2P is unavailable); oversized payloads are dropped.
 */
fun gameMessageToWsMessages(
    gameJson: String,
    nowMillis: Long = System.currentTimeMillis(),
    peerEnvelopeId: String? = null,
): List<String> {
    val message = parseGameBridgeMessage(gameJson) ?: return emptyList()
    val payload = message.payload

    val wsMessage: JsonObject = when (message.type) {
        "MULTIPLAYER_SET_READY" -> {
            val readyValue = payload.booleanField("ready") ?: return emptyList()
            buildJsonObject {
                put("type", "ready")
                put("ready", JsonPrimitive(readyValue))
            }
        }

        "MULTIPLAYER_START_GAME" -> buildJsonObject {
            put("type", "start_game")
        }

        "MULTIPLAYER_INPUT" -> {
            val input = payload["input"]
            if (input != null && jsonElementLength(input) > MAX_MULTIPLAYER_PEER_DATA_BYTES) {
                return emptyList()
            }
            buildJsonObject {
                put("type", "input")
                putIfPresent("input", input)
                put("timestamp", JsonPrimitive(nowMillis))
            }
        }

        "MULTIPLAYER_CHAT" -> {
            val raw = payload["message"]
            val text: String = when {
                raw == null || raw is JsonNull -> ""
                raw is JsonPrimitive && raw.isString -> raw.contentOrNull ?: ""
                else -> return emptyList()
            }
            if (text.length > MAX_MULTIPLAYER_CHAT_LENGTH) return emptyList()
            buildJsonObject {
                put("type", "chat")
                put("message", text)
            }
        }

        "MULTIPLAYER_REQUEST_STATE" -> buildJsonObject {
            put("type", "request_state")
        }

        "MULTIPLAYER_SEND_PEER_DATA" -> {
            val data = payload["data"] ?: JsonNull
            if (jsonElementLength(data) > MAX_MULTIPLAYER_PEER_DATA_BYTES) return emptyList()
            val envelope = buildJsonObject {
                put("v", JsonPrimitive(PEER_ENVELOPE_VERSION))
                put("id", peerEnvelopeId ?: "pulse:$nowMillis")
                put("data", data)
            }
            buildJsonObject {
                put("type", "peer_data")
                put("data", envelope)
            }
        }

        // Session lifecycle messages, unknown types, and anything else are handled by the session.
        else -> return emptyList()
    }

    return listOf(wsMessage.toString())
}

private fun mapPeerData(
    source: JsonObject,
    memberIds: Set<String>?,
    seenPeerEnvelopeIds: MutableSet<String>?,
): JsonObject? {
    if (memberIds != null) {
        val userId = source.stringField("userId") ?: return null
        if (userId !in memberIds) return null
    }
    if (!source.containsKey("data")) return null
    var payload: JsonElement = source["data"] ?: JsonNull

    val envelope = payload as? JsonObject
    if (envelope != null && isPeerEnvelope(envelope)) {
        val id = envelope.stringField("id")
        if (id != null && seenPeerEnvelopeIds != null) {
            if (!seenPeerEnvelopeIds.add(id)) return null
        }
        payload = envelope["data"] ?: JsonNull
    }

    if (jsonElementLength(payload) > MAX_MULTIPLAYER_PEER_DATA_BYTES) return null

    return buildJsonObject {
        put("type", "MULTIPLAYER_PEER_DATA")
        put("data", payload)
    }
}

private fun isPeerEnvelope(obj: JsonObject): Boolean {
    val version = (obj["v"] as? JsonPrimitive)?.intOrNull
    val id = obj.stringField("id")
    return version == PEER_ENVELOPE_VERSION && !id.isNullOrEmpty() && obj.containsKey("data")
}

private fun JsonObjectBuilder.putIfPresent(key: String, value: JsonElement?) {
    if (value != null) {
        put(key, value)
    }
}

private fun jsonElementLength(element: JsonElement): Int = element.toString().length
