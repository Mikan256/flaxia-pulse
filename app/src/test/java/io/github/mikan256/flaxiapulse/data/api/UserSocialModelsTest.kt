package io.github.mikan256.flaxiapulse.data.api

import kotlinx.serialization.encodeToString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UserSocialModelsTest {
    @Test
    fun parsesUserListPageWithSnakeCaseFields() {
        val page = FlaxiaJson.decodeFromString<UserListPage>(
            """
            {
              "users": [
                {
                  "id": "u1",
                  "username": "alice",
                  "display_name": "Alice",
                  "avatar_key": "avatars/u1.png",
                  "badge_type": "flaxia_plus",
                  "name_color": "#3b82f6",
                  "equipped_title_id": "t1",
                  "title_name": "Pioneer",
                  "followers_count": 12,
                  "following_count": 3,
                  "is_following": true
                },
                {"id": "u2", "username": "bob"}
              ],
              "next_cursor": "bob",
              "has_more": true
            }
            """.trimIndent(),
        )
        assertEquals(2, page.users.size)
        assertEquals("alice", page.users[0].username)
        assertEquals("Alice", page.users[0].displayName)
        assertEquals("Pioneer", page.users[0].titleName)
        assertEquals(12, page.users[0].followersCount)
        assertEquals(3, page.users[0].followingCount)
        assertEquals(true, page.users[0].isFollowing)
        assertEquals("bob", page.users[1].username)
        assertEquals("bob", page.nextCursor)
        assertTrue(page.hasMore)
    }

    @Test
    fun userListPageDefaultsWhenMissing() {
        val page = FlaxiaJson.decodeFromString<UserListPage>("{}")
        assertTrue(page.users.isEmpty())
        assertNull(page.nextCursor)
        assertFalse(page.hasMore)
    }

    @Test
    fun parsesUserSuggestionsResponse() {
        val response = FlaxiaJson.decodeFromString<UserSuggestionsResponse>(
            """
            {
              "users": [
                {
                  "id": "u1",
                  "username": "alice",
                  "display_name": "Alice",
                  "avatar_key": "avatars/u1.png",
                  "badge_type": "flaxia_plus",
                  "name_color": "#ec4899",
                  "equipped_title_id": "t1",
                  "title_name": "Pioneer",
                  "title_name_ja": "パイオニア",
                  "title_icon": "icon.png"
                }
              ]
            }
            """.trimIndent(),
        )
        val user = response.users.single()
        assertEquals("u1", user.id)
        assertEquals("alice", user.username)
        assertEquals("Alice", user.displayName)
        assertEquals("#ec4899", user.nameColor)
        assertEquals("t1", user.equippedTitleId)
        assertEquals("パイオニア", user.titleNameJa)
        assertEquals("icon.png", user.titleIcon)

        assertTrue(FlaxiaJson.decodeFromString<UserSuggestionsResponse>("{}").users.isEmpty())
    }

    @Test
    fun serializesQuoteRequestsAndOmitsNullQuote() {
        val plainPost = FlaxiaJson.encodeToString(CreatePostRequest(text = "hello"))
        assertTrue(plainPost.contains("\"text\":\"hello\""))
        assertFalse(plainPost.contains("quotedPostId"))

        val quotedPost = FlaxiaJson.encodeToString(CreatePostRequest(text = "hello", quotedPostId = "p1"))
        assertTrue(quotedPost.contains("\"quotedPostId\":\"p1\""))

        val plainCommit = FlaxiaJson.encodeToString(
            CommitPostRequest(
                postId = "prep-1",
                text = "later",
                scheduledAt = "2027-01-01T00:00:00.000Z",
            ),
        )
        assertTrue(plainCommit.contains("\"scheduledAt\":\"2027-01-01T00:00:00.000Z\""))
        assertFalse(plainCommit.contains("quotedPostId"))

        val quotedCommit = FlaxiaJson.encodeToString(
            CommitPostRequest(
                postId = "prep-1",
                text = "later",
                quotedPostId = "p1",
            ),
        )
        assertTrue(quotedCommit.contains("\"quotedPostId\":\"p1\""))
    }
}
