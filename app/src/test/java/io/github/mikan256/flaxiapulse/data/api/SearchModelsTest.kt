package io.github.mikan256.flaxiapulse.data.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SearchModelsTest {
    @Test
    fun parsesSearchPostsTab() {
        val response = FlaxiaJson.decodeFromString<SearchResponse>(SEARCH_POSTS_JSON)
        assertEquals("Flaxia", response.query)
        assertEquals("posts", response.tab)
        assertEquals(1313L, response.tookMs)
        assertEquals(1, response.posts.size)
        val post = response.posts[0]
        assertEquals("p1", post.id)
        assertEquals("alice", post.username)
        assertEquals("Search hit #Flaxia", post.text)
        assertEquals(listOf("Flaxia"), post.hashtags)
        assertEquals(3, post.freshCount)
        assertEquals("img/1.png", post.attachments[0].r2Key)
        assertEquals(true, post.isBookmarked)
        assertEquals(0, response.users.size)
        assertEquals(0, response.games.size)
    }

    @Test
    fun parsesSearchUsersTab() {
        val json = """
            {
              "query": "Flaxia",
              "tab": "users",
              "posts": [],
              "users": [
                {
                  "id": "u1",
                  "username": "alice",
                  "display_name": "Alice",
                  "bio": "hi",
                  "avatar_key": "av/1.png",
                  "badge_type": "flaxia_plus",
                  "name_color": "#22c55e",
                  "created_at": "2025-01-01T00:00:00Z",
                  "rank": 1
                },
                {
                  "id": "u2",
                  "username": "bob"
                }
              ],
              "games": [],
              "web": [],
              "took_ms": 20
            }
        """.trimIndent()
        val response = FlaxiaJson.decodeFromString<SearchResponse>(json)
        assertEquals("users", response.tab)
        assertEquals(20L, response.tookMs)
        assertEquals(2, response.users.size)
        val alice = response.users[0]
        assertEquals("u1", alice.id)
        assertEquals("alice", alice.username)
        assertEquals("Alice", alice.displayName)
        assertEquals("av/1.png", alice.avatarKey)
        assertEquals(0, alice.followersCount)
        assertNull(alice.isFollowing)
        val bob = response.users[1]
        assertEquals("bob", bob.username)
        assertNull(bob.displayName)
        assertEquals(0, bob.followersCount)
        assertEquals(0, bob.followingCount)
    }

    @Test
    fun parsesSearchGamesTab() {
        val json = """
            {
              "query": "Flaxia",
              "tab": "games",
              "posts": [],
              "users": [],
              "games": [
                {
                  "id": "g1",
                  "user_id": "u1",
                  "username": "alice",
                  "display_name": "Alice",
                  "text": "Game post",
                  "hashtags": "[]",
                  "payload_key": "game/1.swf",
                  "thumbnail_key": "game/1.png",
                  "created_at": "2026-01-01T00:00:00Z"
                }
              ],
              "web": [],
              "took_ms": 50
            }
        """.trimIndent()
        val response = FlaxiaJson.decodeFromString<SearchResponse>(json)
        assertEquals("games", response.tab)
        assertEquals(1, response.games.size)
        val game = response.games[0]
        assertEquals("g1", game.id)
        assertEquals("game/1.swf", game.payloadKey)
        assertEquals("game/1.png", game.thumbnailKey)
        assertEquals("Game post", game.text)
    }

    @Test
    fun parsesTagPostsPageWithCamelCaseCursor() {
        val json = """
            {
              "tag": "FlaxiaClicker",
              "posts": [
                {
                  "id": "p1",
                  "username": "alice",
                  "text": "Hello #FlaxiaClicker",
                  "hashtags": "[\"FlaxiaClicker\"]",
                  "created_at": "2026-01-01T00:00:00Z"
                }
              ],
              "nextCursor": "2026-01-01T00:00:00Z"
            }
        """.trimIndent()
        val page = FlaxiaJson.decodeFromString<TagPostsPage>(json)
        assertEquals("FlaxiaClicker", page.tag)
        assertEquals("2026-01-01T00:00:00Z", page.nextCursor)
        assertEquals(1, page.posts.size)
        assertEquals("p1", page.posts[0].id)
        assertEquals(listOf("FlaxiaClicker"), page.posts[0].hashtags)
    }

    @Test
    fun parsesEmptyTagPostsPage() {
        val page = FlaxiaJson.decodeFromString<TagPostsPage>(
            """{"tag":"FlaxiaClicker","posts":[],"nextCursor":null}""",
        )
        assertEquals("FlaxiaClicker", page.tag)
        assertEquals(0, page.posts.size)
        assertNull(page.nextCursor)
    }

    companion object {
        private val SEARCH_POSTS_JSON = """
            {
              "query": "Flaxia",
              "tab": "posts",
              "posts": [
                {
                  "id": "p1",
                  "user_id": "u1",
                  "username": "alice",
                  "display_name": "Alice",
                  "avatar_key": null,
                  "text": "Search hit #Flaxia",
                  "hashtags": "[\"Flaxia\"]",
                  "mentions": "[]",
                  "fresh_count": 3,
                  "reload_count": 1,
                  "bookmark_count": 2,
                  "reply_count": 4,
                  "created_at": "2026-01-01T00:00:00.000Z",
                  "attachments": [{"r2_key": "img/1.png", "kind": "image", "position": 0}],
                  "reactions": [],
                  "is_freshed": false,
                  "is_reloaded": false,
                  "is_bookmarked": true
                }
              ],
              "users": [],
              "games": [],
              "web": [],
              "took_ms": 1313
            }
        """.trimIndent()
    }
}
