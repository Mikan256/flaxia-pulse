package io.github.mikan256.flaxiapulse.data.api

import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonEncoder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

private val StringListSerializer = ListSerializer(String.serializer())

val FlaxiaJson: Json = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    encodeDefaults = true
    isLenient = true
    coerceInputValues = true
}

/**
 * The API stores post hashtags / mentions as a JSON-encoded string (e.g. "[]"),
 * while some newer endpoints may return a real array. Accept both.
 */
object HashtagsSerializer : KSerializer<List<String>> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("HashtagsStringList", PrimitiveKind.STRING)

    override fun deserialize(decoder: Decoder): List<String> {
        val jsonDecoder = decoder as? JsonDecoder ?: return emptyList()
        return when (val element = jsonDecoder.decodeJsonElement()) {
            is JsonPrimitive -> {
                val raw = element.contentOrNull ?: return emptyList()
                if (raw.isBlank()) return emptyList()
                val trimmed = raw.trim()
                if (trimmed.startsWith("[")) {
                    runCatching { FlaxiaJson.decodeFromString(StringListSerializer, trimmed) }
                        .getOrDefault(emptyList())
                } else {
                    emptyList()
                }
            }
            is JsonArray -> element.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.filter { it.isNotBlank() }
            else -> emptyList()
        }
    }

    override fun serialize(encoder: Encoder, value: List<String>) {
        val jsonEncoder = encoder as? JsonEncoder
        if (jsonEncoder != null) {
            jsonEncoder.encodeJsonElement(JsonArray(value.map { JsonPrimitive(it) }))
        } else {
            encoder.encodeString(FlaxiaJson.encodeToString(StringListSerializer, value))
        }
    }
}
