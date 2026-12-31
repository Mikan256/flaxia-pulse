package io.github.mikan256.flaxiapulse.data.api

import kotlinx.serialization.encodeToString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpstreamAlignmentModelsTest {
    @Test
    fun parsesGameVersionsResponse() {
        val versions = FlaxiaJson.decodeFromString<GameVersionsResponse>(GAME_VERSIONS_JSON).versions
        assertEquals(2, versions.size)

        val first = versions[0]
        assertEquals("v1", first.id)
        assertEquals(3, first.versionNumber)
        assertEquals("fix crash", first.changelog)
        assertNull(first.thumbnailKey)
        assertEquals("2026-01-02T03:04:05Z", first.createdAt)

        val second = versions[1]
        assertEquals("v2", second.id)
        assertEquals(2, second.versionNumber)
        assertNull(second.changelog)
        assertEquals("thumb/v2.png", second.thumbnailKey)
        assertEquals("2026-01-01T00:00:00Z", second.createdAt)
    }

    @Test
    fun gameVersionsResponseDefaultsOnEmptyAndMissingFields() {
        val empty = FlaxiaJson.decodeFromString<GameVersionsResponse>("{}")
        assertTrue(empty.versions.isEmpty())

        val minimal = FlaxiaJson.decodeFromString<GameVersionsResponse>(
            """{"versions":[{"id":"v3"}]}""",
        )
        assertEquals(1, minimal.versions.size)
        val version = minimal.versions[0]
        assertEquals("v3", version.id)
        assertEquals(0, version.versionNumber)
        assertNull(version.changelog)
        assertNull(version.thumbnailKey)
        assertEquals("", version.createdAt)

        val defaults = GameVersion()
        assertEquals("", defaults.id)
        assertEquals(0, defaults.versionNumber)
        assertNull(defaults.changelog)
        assertNull(defaults.thumbnailKey)
        assertEquals("", defaults.createdAt)
    }

    @Test
    fun parsesTrendingTagsResponse() {
        val response = FlaxiaJson.decodeFromString<TrendingTagsResponse>(TRENDING_TAGS_JSON)
        assertEquals(2, response.tags.size)

        val first = response.tags[0]
        assertEquals("foo", first.tag)
        assertEquals(12, first.count)
        assertEquals(33.3, first.percentage, 0.0001)

        val second = response.tags[1]
        assertEquals("bar", second.tag)
        assertEquals(1, second.count)
        assertEquals(0.0, second.percentage, 0.0001)
    }

    @Test
    fun trendingAndSuggestedTagsDefaultToEmptyLists() {
        val emptyTrending = FlaxiaJson.decodeFromString<TrendingTagsResponse>("{}")
        assertTrue(emptyTrending.tags.isEmpty())

        val suggestions = FlaxiaJson.decodeFromString<TagSuggestionsResponse>(TAG_SUGGESTIONS_JSON)
        assertEquals(2, suggestions.tags.size)
        assertEquals("foo", suggestions.tags[0].tag)
        assertEquals(2, suggestions.tags[0].count)
        assertEquals("foobar", suggestions.tags[1].tag)
        assertEquals(0, suggestions.tags[1].count)

        val emptySuggestions = FlaxiaJson.decodeFromString<TagSuggestionsResponse>("{}")
        assertTrue(emptySuggestions.tags.isEmpty())
        assertTrue(TagSuggestionsResponse().tags.isEmpty())
    }

    @Test
    fun parsesPostWithMediaAnchor() {
        val post = FlaxiaJson.decodeFromString<Post>(POST_WITH_MEDIA_ANCHOR_JSON)
        assertEquals("p1", post.id)
        assertEquals("Hello", post.text)

        val anchor = post.mediaAnchor!!
        assertEquals("video/p/1.mp4", anchor.attachmentKey)
        assertEquals(12345L, anchor.timeMs)
        assertEquals("top", anchor.position)
        assertEquals("red", anchor.color)
    }

    @Test
    fun postMediaAnchorIsNullableAndDefaultsWhenMissing() {
        val minimal = FlaxiaJson.decodeFromString<Post>("""{"id":"p2"}""")
        assertEquals("p2", minimal.id)
        assertNull(minimal.mediaAnchor)
        assertEquals("", minimal.text)
        assertTrue(minimal.attachments.isEmpty())

        val explicitNull = FlaxiaJson.decodeFromString<Post>(
            """{"id":"p3","media_anchor":null,"unknown_future_field":true}""",
        )
        assertNull(explicitNull.mediaAnchor)

        val anchorDefaults = FlaxiaJson.decodeFromString<MediaAnchor>("{}")
        assertEquals("", anchorDefaults.attachmentKey)
        assertEquals(0L, anchorDefaults.timeMs)
        assertEquals("danmaku", anchorDefaults.position)
        assertNull(anchorDefaults.color)
    }

    @Test
    fun parsesMediaCommentsResponse() {
        val response = FlaxiaJson.decodeFromString<MediaCommentsResponse>(MEDIA_COMMENTS_JSON)
        assertEquals("2026-01-01T00:01:00Z|c2", response.cursor)
        assertEquals(2, response.comments.size)

        val first = response.comments[0]
        assertEquals("c1", first.id)
        assertEquals(12345L, first.timeMs)
        assertEquals("Nice shot", first.text)
        assertEquals("top", first.position)
        assertEquals("red", first.color)
        assertEquals("alice", first.username)
        assertEquals("Alice", first.displayName)
        assertTrue(first.mine)
        assertEquals("2026-01-01T00:00:00Z", first.createdAt)

        val second = response.comments[1]
        assertEquals("c2", second.id)
        assertEquals(0L, second.timeMs)
        assertEquals("danmaku", second.position)
        assertNull(second.color)
        assertEquals("bob", second.username)
        assertNull(second.displayName)
        assertFalse(second.mine)
    }

    @Test
    fun mediaCommentsResponseDefaults() {
        val empty = FlaxiaJson.decodeFromString<MediaCommentsResponse>("{}")
        assertTrue(empty.comments.isEmpty())
        assertNull(empty.cursor)

        val minimal = FlaxiaJson.decodeFromString<MediaCommentsResponse>(
            """{"comments":[{"id":"c3"}],"cursor":null}""",
        )
        assertNull(minimal.cursor)
        val comment = minimal.comments[0]
        assertEquals("c3", comment.id)
        assertEquals(0L, comment.timeMs)
        assertEquals("", comment.text)
        assertEquals("danmaku", comment.position)
        assertNull(comment.color)
        assertEquals("", comment.username)
        assertNull(comment.displayName)
        assertFalse(comment.mine)
        assertEquals("", comment.createdAt)
    }

    @Test
    fun serializesReplyCommitRequestWithoutMediaOmitsMediaField() {
        val json = FlaxiaJson.encodeToString(
            ReplyCommitRequest(replyId = "uuid-1", text = "hi", hashtags = listOf("tag")),
        )
        assertTrue(json.contains("\"replyId\":\"uuid-1\""))
        assertTrue(json.contains("\"text\":\"hi\""))
        assertTrue(json.contains("\"hashtags\":[\"tag\"]"))
        assertFalse(json.contains("\"media\""))
        assertFalse(json.contains("\"gifKey\""))
    }

    @Test
    fun serializesReplyCommitRequestWithMediaAnchor() {
        val json = FlaxiaJson.encodeToString(
            ReplyCommitRequest(
                replyId = "uuid-2",
                text = "at 0:12",
                hashtags = emptyList(),
                media = MediaAnchor(
                    attachmentKey = "video/p/1.mp4",
                    timeMs = 12345L,
                    position = "danmaku",
                    color = "red",
                ),
            ),
        )
        assertTrue(json.contains("\"media\":{"))
        assertTrue(json.contains("\"attachmentKey\":\"video/p/1.mp4\""))
        assertTrue(json.contains("\"timeMs\":12345"))
        assertTrue(json.contains("\"position\":\"danmaku\""))
        assertTrue(json.contains("\"color\":\"red\""))
    }

    @Test
    fun serializesReplyCommitRequestWithNullMediaColorOmitsColor() {
        val json = FlaxiaJson.encodeToString(
            ReplyCommitRequest(
                replyId = "uuid-3",
                text = "at start",
                hashtags = emptyList(),
                media = MediaAnchor(
                    attachmentKey = "video/p/1.mp4",
                    timeMs = 0L,
                ),
            ),
        )
        assertTrue(json.contains("\"media\":{"))
        assertTrue(json.contains("\"attachmentKey\":\"video/p/1.mp4\""))
        assertTrue(json.contains("\"timeMs\":0"))
        assertTrue(json.contains("\"position\":\"danmaku\""))
        assertFalse(json.contains("\"color\""))
    }

    companion object {
        private val GAME_VERSIONS_JSON = """
            {
              "versions": [
                {
                  "id": "v1",
                  "versionNumber": 3,
                  "changelog": "fix crash",
                  "thumbnailKey": null,
                  "createdAt": "2026-01-02T03:04:05Z"
                },
                {
                  "id": "v2",
                  "versionNumber": 2,
                  "changelog": null,
                  "thumbnailKey": "thumb/v2.png",
                  "createdAt": "2026-01-01T00:00:00Z"
                }
              ]
            }
        """.trimIndent()

        private val TRENDING_TAGS_JSON = """
            {
              "tags": [
                {"tag": "foo", "count": 12, "percentage": 33.3},
                {"tag": "bar", "count": 1}
              ]
            }
        """.trimIndent()

        private val TAG_SUGGESTIONS_JSON = """
            {
              "tags": [
                {"tag": "foo", "count": 2},
                {"tag": "foobar"}
              ]
            }
        """.trimIndent()

        private val POST_WITH_MEDIA_ANCHOR_JSON = """
            {
              "id": "p1",
              "text": "Hello",
              "hashtags": "[]",
              "created_at": "2026-01-01T00:00:00Z",
              "media_anchor": {
                "attachmentKey": "video/p/1.mp4",
                "timeMs": 12345,
                "position": "top",
                "color": "red"
              }
            }
        """.trimIndent()

        private val MEDIA_COMMENTS_JSON = """
            {
              "comments": [
                {
                  "id": "c1",
                  "timeMs": 12345,
                  "text": "Nice shot",
                  "position": "top",
                  "color": "red",
                  "username": "alice",
                  "displayName": "Alice",
                  "mine": true,
                  "createdAt": "2026-01-01T00:00:00Z"
                },
                {
                  "id": "c2",
                  "timeMs": 0,
                  "text": "Hi",
                  "position": "danmaku",
                  "color": null,
                  "username": "bob",
                  "displayName": null,
                  "mine": false,
                  "createdAt": "2026-01-01T00:01:00Z"
                }
              ],
              "cursor": "2026-01-01T00:01:00Z|c2"
            }
        """.trimIndent()
    }
}
