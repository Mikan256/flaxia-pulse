package io.github.mikan256.flaxiapulse.data.api

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GameTitleModelsTest {
    @Test
    fun serializesGameTitleRequestOmittingNullOptionals() {
        val request = GameTitleRequest(postId = "p1", titleId = "runner.first", name = "First Runner")
        val obj = FlaxiaJson.parseToJsonElement(FlaxiaJson.encodeToString(request)) as JsonObject
        assertEquals("p1", obj["postId"]?.jsonPrimitive?.content)
        assertEquals("runner.first", obj["titleId"]?.jsonPrimitive?.content)
        assertEquals("First Runner", obj["name"]?.jsonPrimitive?.content)
        assertFalse(obj.containsKey("nameJa"))
        assertFalse(obj.containsKey("description"))
        assertFalse(obj.containsKey("descriptionJa"))
        assertFalse(obj.containsKey("icon"))
    }

    @Test
    fun serializesGameTitleRequestWithOptionals() {
        val request = GameTitleRequest(
            postId = "p1",
            titleId = "runner.first",
            name = "First Runner",
            nameJa = "初回ランナー",
            description = "Clear stage 1",
            descriptionJa = "ステージ1クリア",
            icon = "icons/runner.png",
        )
        val obj = FlaxiaJson.parseToJsonElement(FlaxiaJson.encodeToString(request)) as JsonObject
        assertEquals("初回ランナー", obj["nameJa"]?.jsonPrimitive?.content)
        assertEquals("Clear stage 1", obj["description"]?.jsonPrimitive?.content)
        assertEquals("ステージ1クリア", obj["descriptionJa"]?.jsonPrimitive?.content)
        assertEquals("icons/runner.png", obj["icon"]?.jsonPrimitive?.content)
    }

    @Test
    fun parsesGameTitleCreateResponseWithTitle() {
        val response = FlaxiaJson.decodeFromString<GameTitleCreateResponse>(CREATE_WITH_TITLE_JSON)
        assertTrue(response.created)
        val title = response.title!!
        assertEquals("runner.first", title.id)
        assertEquals("icons/runner.png", title.icon)
        assertEquals("First Runner", title.name)
        assertEquals("初回ランナー", title.nameJa)
        assertEquals("Clear stage 1", title.description)
        assertEquals("ステージ1クリア", title.descriptionJa)
        assertEquals(3, title.sortOrder)
    }

    @Test
    fun parsesGameTitleCreateResponseWhenAlreadyExistsOrEmpty() {
        val notCreated = FlaxiaJson.decodeFromString<GameTitleCreateResponse>(CREATE_NOT_CREATED_JSON)
        assertFalse(notCreated.created)
        assertEquals("runner.first", notCreated.title?.id)
        assertEquals("First Runner", notCreated.title?.name)

        val empty = FlaxiaJson.decodeFromString<GameTitleCreateResponse>("{}")
        assertFalse(empty.created)
        assertNull(empty.title)
    }

    @Test
    fun parsesGameTitleAwardResponse() {
        val awarded = FlaxiaJson.decodeFromString<GameTitleAwardResponse>(
            """{"title_id":"runner.first","awarded":true}""",
        )
        assertEquals("runner.first", awarded.titleId)
        assertTrue(awarded.awarded)

        val defaults = FlaxiaJson.decodeFromString<GameTitleAwardResponse>("{}")
        assertEquals("", defaults.titleId)
        assertFalse(defaults.awarded)
    }

    companion object {
        private val CREATE_WITH_TITLE_JSON = """
            {
              "title": {
                "id": "runner.first",
                "icon": "icons/runner.png",
                "name": "First Runner",
                "name_ja": "初回ランナー",
                "description": "Clear stage 1",
                "description_ja": "ステージ1クリア",
                "sort_order": 3
              },
              "created": true
            }
        """.trimIndent()

        private val CREATE_NOT_CREATED_JSON = """
            {
              "title": {
                "id": "runner.first",
                "name": "First Runner",
                "description": "Clear stage 1"
              },
              "created": false
            }
        """.trimIndent()
    }
}
