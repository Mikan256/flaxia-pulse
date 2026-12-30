package io.github.mikan256.flaxiapulse.data.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UserTitlesModelsTest {
    @Test
    fun parsesMyTitlesResponse() {
        val response = FlaxiaJson.decodeFromString<MyTitlesResponse>(MY_TITLES_JSON)
        assertEquals("t1", response.equippedTitleId)
        assertEquals(2, response.titles.size)

        val first = response.titles[0]
        assertEquals("t1", first.id)
        assertEquals("icons/t1.png", first.icon)
        assertEquals("Pioneer", first.name)
        assertEquals("パイオニア", first.nameJa)
        assertEquals("Early adopter", first.description)
        assertEquals("初期ユーザー", first.descriptionJa)
        assertEquals(1, first.sortOrder)
        assertEquals("2025-01-01T00:00:00.000Z", first.awardedAt)
        assertTrue(first.equipped)

        val second = response.titles[1]
        assertEquals("t2", second.id)
        assertNull(second.icon)
        assertEquals("Helper", second.name)
        assertNull(second.nameJa)
        assertNull(second.sortOrder)
        assertNull(second.awardedAt)
        assertFalse(second.equipped)
    }

    @Test
    fun parsesMyTitlesResponseDefaults() {
        val response = FlaxiaJson.decodeFromString<MyTitlesResponse>("""{"titles":[]}""")
        assertTrue(response.titles.isEmpty())
        assertNull(response.equippedTitleId)
    }

    @Test
    fun parsesEquippedTitleResponseWithIdAndNull() {
        val equipped = FlaxiaJson.decodeFromString<EquippedTitleResponse>(
            """{"equipped_title_id":"t1"}""",
        )
        assertEquals("t1", equipped.equippedTitleId)

        val cleared = FlaxiaJson.decodeFromString<EquippedTitleResponse>(
            """{"equipped_title_id":null}""",
        )
        assertNull(cleared.equippedTitleId)
    }

    @Test
    fun parsesUserResponseWithTitlesAndNameColor() {
        val response = FlaxiaJson.decodeFromString<UserResponse>(USER_JSON)
        val user = response.user
        assertEquals("u1", user.id)
        assertEquals("alice", user.username)
        assertEquals("header/u1.png", user.headerKey)
        assertEquals("#8b5cf6", user.nameColor)
        assertEquals("t1", user.equippedTitleId)
        assertEquals("Pioneer", user.titleName)
        assertEquals("パイオニア", user.titleNameJa)
        assertEquals("Early adopter", user.titleDescription)
        assertEquals("初期ユーザー", user.titleDescriptionJa)
        assertEquals("icons/t1.png", user.titleIcon)
        assertEquals("ja", user.language)
        assertEquals(listOf("badword", "spam"), user.ngWords)
    }

    @Test
    fun buildsEquipTitleJsonWithExplicitNullAndId() {
        assertEquals("""{"titleId":null}""", buildEquipTitleJson(null))
        assertEquals("""{"titleId":"t1"}""", buildEquipTitleJson("t1"))
    }

    @Test
    fun profileUpdateRequestAndUploadableFileHoldValues() {
        val request = ProfileUpdateRequest(
            displayName = "Alice",
            bio = "hi",
            nameColor = "",
            equippedTitleId = "",
            removeHeader = true,
        )
        assertEquals("Alice", request.displayName)
        assertEquals("hi", request.bio)
        assertEquals("", request.nameColor)
        assertEquals("", request.equippedTitleId)
        assertTrue(request.removeHeader)

        val file = UploadableFile(bytes = byteArrayOf(1, 2, 3), filename = "h.png", contentType = "image/png")
        assertEquals(3, file.bytes.size)
        assertEquals("h.png", file.filename)
        assertEquals("image/png", file.contentType)
    }

    companion object {
        private val MY_TITLES_JSON = """
            {
              "titles": [
                {
                  "id": "t1",
                  "icon": "icons/t1.png",
                  "name": "Pioneer",
                  "name_ja": "パイオニア",
                  "description": "Early adopter",
                  "description_ja": "初期ユーザー",
                  "sort_order": 1,
                  "awarded_at": "2025-01-01T00:00:00.000Z",
                  "equipped": true
                },
                {
                  "id": "t2",
                  "icon": null,
                  "name": "Helper",
                  "name_ja": null,
                  "description": "Helps others",
                  "description_ja": null,
                  "awarded_at": null,
                  "equipped": false
                }
              ],
              "equipped_title_id": "t1"
            }
        """.trimIndent()

        private val USER_JSON = """
            {
              "user": {
                "id": "u1",
                "username": "alice",
                "display_name": "Alice",
                "bio": "hi",
                "avatar_key": "av/u1.png",
                "header_key": "header/u1.png",
                "badge_type": "flaxia_plus",
                "name_color": "#8b5cf6",
                "equipped_title_id": "t1",
                "title_name": "Pioneer",
                "title_name_ja": "パイオニア",
                "title_description": "Early adopter",
                "title_description_ja": "初期ユーザー",
                "title_icon": "icons/t1.png",
                "language": "ja",
                "ng_words": ["badword", "spam"]
              }
            }
        """.trimIndent()
    }
}
