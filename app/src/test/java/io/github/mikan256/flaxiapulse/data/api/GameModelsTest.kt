package io.github.mikan256.flaxiapulse.data.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GameModelsTest {
    @Test
    fun parsesArcadeGamePageWithCamelCaseKeys() {
        val page = FlaxiaJson.decodeFromString<ArcadeGamePage>(GAMES_JSON)
        assertTrue(page.hasMore)
        assertEquals("357b4375-token", page.token)
        assertEquals(2, page.offset)
        assertEquals(1, page.games.size)

        val game = page.games[0]
        assertEquals("g1", game.id)
        assertEquals("p1", game.postId)
        assertEquals("バイオレンス・ジャック", game.title)
        assertEquals("Biwako", game.username)
        assertEquals("Biwako", game.displayName)
        assertEquals("avatar/u1.png", game.avatarKey)
        assertEquals("flaxia_plus", game.badgeType)
        assertEquals("zip", game.type)
        assertEquals("zip/p1.zip", game.payloadKey)
        assertEquals("payload/p1-thumb.jpg", game.thumbnailKey)
        assertEquals(4, game.freshCount)
        assertEquals(1, game.replyCount)
        assertEquals(1, game.bookmarkCount)
        assertEquals(492, game.impressions)
        assertFalse(game.isFreshed)
        assertFalse(game.isBookmarked)
        assertEquals("2026-07-11T10:01:33.239Z", game.createdAt)
    }

    @Test
    fun defaultsForMissingFieldsAndNullableThumbnail() {
        val game = FlaxiaJson.decodeFromString<ArcadeGame>("""{"id":"g2","postId":"p2","title":"Minimal","username":"bob"}""")
        assertEquals("g2", game.id)
        assertEquals("p2", game.postId)
        assertNull(game.displayName)
        assertNull(game.avatarKey)
        assertNull(game.badgeType)
        assertNull(game.type)
        assertNull(game.payloadKey)
        assertNull(game.thumbnailKey)
        assertEquals(0, game.freshCount)
        assertEquals(0, game.replyCount)
        assertEquals(0, game.bookmarkCount)
        assertEquals(0, game.impressions)
        assertFalse(game.isFreshed)
        assertFalse(game.isBookmarked)
        assertEquals("", game.createdAt)

        val page = FlaxiaJson.decodeFromString<ArcadeGamePage>("""{}""")
        assertTrue(page.games.isEmpty())
        assertFalse(page.hasMore)
        assertNull(page.token)
        assertEquals(0, page.offset)

        val jsonNulls = FlaxiaJson.decodeFromString<ArcadeGame>(
            """{"id":"g3","title":"Nulls","displayName":null,"type":null,"thumbnailKey":null,"freshCount":null}""",
        )
        assertNull(jsonNulls.type)
        assertNull(jsonNulls.thumbnailKey)
        assertEquals(0, jsonNulls.freshCount)
    }

    companion object {
        val GAMES_JSON = """
            {
              "games": [
                {
                  "id": "g1",
                  "postId": "p1",
                  "title": "バイオレンス・ジャック",
                  "username": "Biwako",
                  "displayName": "Biwako",
                  "avatarKey": "avatar/u1.png",
                  "badgeType": "flaxia_plus",
                  "type": "zip",
                  "payloadKey": "zip/p1.zip",
                  "thumbnailKey": "payload/p1-thumb.jpg",
                  "freshCount": 4,
                  "replyCount": 1,
                  "bookmarkCount": 1,
                  "impressions": 492,
                  "isFreshed": false,
                  "isBookmarked": false,
                  "createdAt": "2026-07-11T10:01:33.239Z"
                }
              ],
              "hasMore": true,
              "token": "357b4375-token",
              "offset": 2
            }
        """.trimIndent()
    }
}
