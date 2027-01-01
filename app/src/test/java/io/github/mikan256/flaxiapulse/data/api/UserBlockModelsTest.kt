package io.github.mikan256.flaxiapulse.data.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UserBlockModelsTest {
    @Test
    fun parsesBlockedUsersResponseWithUserFields() {
        val response = FlaxiaJson.decodeFromString<BlockedUsersResponse>(
            """
            {
              "users": [
                {
                  "id": "u1",
                  "username": "alice",
                  "display_name": "Alice",
                  "avatar_key": "avatars/a.png",
                  "badge_type": "flaxia_plus",
                  "name_color": "#22c55e",
                  "title_name": "Pioneer",
                  "title_name_ja": "パイオニア",
                  "is_following": true,
                  "unknown_field": "ignored"
                }
              ],
              "extra": 1
            }
            """.trimIndent(),
        )

        val user = response.users.single()
        assertEquals("u1", user.id)
        assertEquals("alice", user.username)
        assertEquals("Alice", user.displayName)
        assertEquals("avatars/a.png", user.avatarKey)
        assertEquals("flaxia_plus", user.badgeType)
        assertEquals("#22c55e", user.nameColor)
        assertEquals("Pioneer", user.titleName)
        assertEquals("パイオニア", user.titleNameJa)
        assertEquals(true, user.isFollowing)
    }

    @Test
    fun blockedUsersResponseDefaultsWhenMissing() {
        assertTrue(FlaxiaJson.decodeFromString<BlockedUsersResponse>("{}").users.isEmpty())
    }

    @Test
    fun parsesBlockUserResponse() {
        assertTrue(FlaxiaJson.decodeFromString<BlockUserResponse>("""{"blocking":true}""").blocking)
        assertFalse(FlaxiaJson.decodeFromString<BlockUserResponse>("""{"blocking":false}""").blocking)
        assertFalse(FlaxiaJson.decodeFromString<BlockUserResponse>("{}").blocking)
    }

    @Test
    fun passesUnknownFieldsInBlockUserResponse() {
        assertTrue(
            FlaxiaJson.decodeFromString<BlockUserResponse>(
                """{"blocking":true,"unknown":"value"}""",
            ).blocking,
        )
    }

    @Test
    fun parsesUserIsBlockedField() {
        val blocked = FlaxiaJson.decodeFromString<User>("""{"username":"bob","is_blocked":true}""")
        assertEquals("bob", blocked.username)
        assertEquals(true, blocked.isBlocked)

        val unblocked = FlaxiaJson.decodeFromString<User>("""{"username":"bob","is_blocked":false}""")
        assertEquals(false, unblocked.isBlocked)

        val missing = FlaxiaJson.decodeFromString<User>("""{"username":"bob"}""")
        assertNull(missing.isBlocked)
    }
}
