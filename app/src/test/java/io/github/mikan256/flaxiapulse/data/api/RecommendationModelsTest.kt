package io.github.mikan256.flaxiapulse.data.api

import kotlinx.serialization.encodeToString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecommendationModelsTest {
    @Test
    fun parsesClientRankedRecommendedPostsResponse() {
        val response = FlaxiaJson.decodeFromString<RecommendedPostsResponse>(
            """
            {
              "posts": [
                {"id": "p1", "user_id": "u1", "username": "alice", "text": "hello", "created_at": "2026-01-01T00:00:00Z", "fresh_count": 2, "is_freshed": true},
                {"id": "p2", "user_id": "u2", "username": "bob", "text": "world"}
              ],
              "next_cursor": "0.5,2026-01-01T00:00:00Z,p2,1700000000000,p1:p2",
              "vectors": {
                "p1": {"scale": 0.007874015748031496, "data": "f00B"},
                "p2": {"scale": 0, "data": "AAAA"}
              },
              "vector_meta": {"dim": 768, "encoding": "int8"},
              "base_scores": {"p1": 0.9, "p2": 1}
            }
            """.trimIndent(),
        )
        assertEquals(2, response.posts.size)
        assertEquals("p1", response.posts[0].id)
        assertEquals("u1", response.posts[0].userId)
        assertEquals(2, response.posts[0].freshCount)
        assertTrue(response.posts[0].isFreshed)
        assertEquals("p2", response.posts[1].id)
        assertEquals("0.5,2026-01-01T00:00:00Z,p2,1700000000000,p1:p2", response.nextCursor)
        assertEquals(2, response.vectors.size)
        assertEquals(0.007874015748031496, response.vectors.getValue("p1").scale, 0.0)
        assertEquals("f00B", response.vectors.getValue("p1").data)
        assertEquals(0.0, response.vectors.getValue("p2").scale, 0.0)
        assertEquals("AAAA", response.vectors.getValue("p2").data)
        assertNotNull(response.vectorMeta)
        assertEquals(768, response.vectorMeta?.dim)
        assertEquals("int8", response.vectorMeta?.encoding)
        assertEquals(0.9, response.baseScores.getValue("p1"), 0.0)
        assertEquals(1.0, response.baseScores.getValue("p2"), 0.0)
    }

    @Test
    fun parsesNonClientRecommendedPostsResponseWithDefaults() {
        val response = FlaxiaJson.decodeFromString<RecommendedPostsResponse>(
            """{"posts":[{"id":"p1","username":"alice"}],"next_cursor":null}""",
        )
        assertEquals(1, response.posts.size)
        assertEquals("p1", response.posts[0].id)
        assertNull(response.nextCursor)
        assertTrue(response.vectors.isEmpty())
        assertNull(response.vectorMeta)
        assertTrue(response.baseScores.isEmpty())

        val empty = FlaxiaJson.decodeFromString<RecommendedPostsResponse>("{}")
        assertTrue(empty.posts.isEmpty())
        assertNull(empty.nextCursor)
        assertTrue(empty.vectors.isEmpty())
        assertNull(empty.vectorMeta)
        assertTrue(empty.baseScores.isEmpty())
    }

    @Test
    fun parsesProfileSourcesResponse() {
        val response = FlaxiaJson.decodeFromString<ProfileSourcesResponse>(
            """
            {
              "v": 1,
              "dim": 768,
              "encoding": "int8",
              "sources": [
                {
                  "post_id": "p1",
                  "kind": "fresh",
                  "weight": 1.2,
                  "created_at": "2026-01-01T00:00:00Z",
                  "vector": {"scale": 0.5, "data": "AQI="}
                },
                {"post_id": "p2", "kind": "view", "weight": 0.6}
              ],
              "source_version": "2026-01-01T00:00:00Z|2"
            }
            """.trimIndent(),
        )
        assertEquals(1, response.v)
        assertEquals(768, response.dim)
        assertEquals("int8", response.encoding)
        assertEquals(2, response.sources.size)
        val first = response.sources[0]
        assertEquals("p1", first.postId)
        assertEquals("fresh", first.kind)
        assertEquals(1.2, first.weight, 0.0)
        assertEquals("2026-01-01T00:00:00Z", first.createdAt)
        assertEquals(0.5, first.vector?.scale ?: 0.0, 0.0)
        assertEquals("AQI=", first.vector?.data)
        val second = response.sources[1]
        assertEquals("p2", second.postId)
        assertEquals("view", second.kind)
        assertEquals(0.6, second.weight, 0.0)
        assertNull(second.createdAt)
        assertNull(second.vector)
        assertEquals("2026-01-01T00:00:00Z|2", response.sourceVersion)

        val defaults = FlaxiaJson.decodeFromString<ProfileSourcesResponse>("{}")
        assertEquals(1, defaults.v)
        assertEquals(0, defaults.dim)
        assertNull(defaults.encoding)
        assertTrue(defaults.sources.isEmpty())
        assertEquals("", defaults.sourceVersion)
    }

    @Test
    fun parsesAndSerializesRecommendationProfileCamelCase() {
        val profile = FlaxiaJson.decodeFromString<RecommendationProfile>(
            """
            {
              "v": 1,
              "dim": 2,
              "vector": [0.6, 0.8],
              "sourceCount": 3,
              "sourceVersion": "sv-1",
              "builtAt": "2026-01-01T00:00:00Z",
              "model": "weighted-mean-v1"
            }
            """.trimIndent(),
        )
        assertEquals(1, profile.v)
        assertEquals(2, profile.dim)
        assertEquals(listOf(0.6, 0.8), profile.vector)
        assertEquals(3, profile.sourceCount)
        assertEquals("sv-1", profile.sourceVersion)
        assertEquals("2026-01-01T00:00:00Z", profile.builtAt)
        assertEquals("weighted-mean-v1", profile.model)

        val encoded = FlaxiaJson.encodeToString(profile)
        assertTrue(encoded.contains("\"sourceCount\":3"))
        assertTrue(encoded.contains("\"sourceVersion\":\"sv-1\""))
        assertTrue(encoded.contains("\"builtAt\":\"2026-01-01T00:00:00Z\""))
        assertTrue(encoded.contains("\"model\":\"weighted-mean-v1\""))

        val defaults = FlaxiaJson.decodeFromString<RecommendationProfile>("{}")
        assertEquals(1, defaults.v)
        assertEquals(0, defaults.dim)
        assertTrue(defaults.vector.isEmpty())
        assertEquals(0, defaults.sourceCount)
        assertEquals("", defaults.sourceVersion)
        assertEquals("", defaults.builtAt)
        assertEquals("weighted-mean-v1", defaults.model)
    }
}
