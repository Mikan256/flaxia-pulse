package io.github.mikan256.flaxiapulse.data.api

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScheduledPostModelsTest {
    @Test
    fun parsesScheduledPostFields() {
        val post = FlaxiaJson.decodeFromString<Post>(
            """{"id":"p1","username":"alice","text":"later","status":"scheduled","scheduled_at":"2026-12-31T00:00:00.000Z","created_at":"2026-12-30T00:00:00Z"}""",
        )
        assertEquals("p1", post.id)
        assertEquals("scheduled", post.status)
        assertEquals("2026-12-31T00:00:00.000Z", post.scheduledAt)
        assertTrue(post.scheduledAt != null)
    }

    @Test
    fun parsesPostWithoutScheduledFieldsUsesDefaults() {
        val post = FlaxiaJson.decodeFromString<Post>("""{"id":"p2","text":"now"}""")
        assertNull(post.status)
        assertNull(post.scheduledAt)
    }

    @Test
    fun parsesScheduledPostsResponse() {
        val response = FlaxiaJson.decodeFromString<ScheduledPostsResponse>(
            """{"posts":[{"id":"p1","status":"scheduled","scheduled_at":"2026-12-31T00:00:00.000Z"},{"id":"p2","status":"scheduled","scheduled_at":"2027-01-02T03:04:05.000Z"}]}""",
        )
        assertEquals(2, response.posts.size)
        assertEquals("p1", response.posts[0].id)
        assertEquals("2027-01-02T03:04:05.000Z", response.posts[1].scheduledAt)
    }

    @Test
    fun parsesEmptyScheduledPostsResponse() {
        val response = FlaxiaJson.decodeFromString<ScheduledPostsResponse>("{}")
        assertTrue(response.posts.isEmpty())
    }

    @Test
    fun serializesScheduledPostWithoutPostIdOrAttachments() {
        val payload = FlaxiaJson.encodeToString(
            CommitPostRequest(
                postId = null,
                text = "later",
                scheduledAt = "2026-12-31T00:00:00.000Z",
            ),
        )
        val obj = FlaxiaJson.parseToJsonElement(payload) as JsonObject
        assertEquals("later", obj["text"]?.jsonPrimitive?.content)
        assertEquals("2026-12-31T00:00:00.000Z", obj["scheduledAt"]?.jsonPrimitive?.content)
        assertFalse(obj.containsKey("postId"))
        assertFalse(obj.containsKey("attachments"))
    }

    @Test
    fun serializesScheduledPostWithAttachments() {
        val payload = FlaxiaJson.encodeToString(
            CommitPostRequest(
                postId = "prep-1",
                text = "later",
                attachments = listOf(AttachmentInput(key = "img/a.png", kind = "image")),
                scheduledAt = "2026-12-31T00:00:00.000Z",
            ),
        )
        val obj = FlaxiaJson.parseToJsonElement(payload) as JsonObject
        assertEquals("prep-1", obj["postId"]?.jsonPrimitive?.content)
        assertEquals("2026-12-31T00:00:00.000Z", obj["scheduledAt"]?.jsonPrimitive?.content)
        val attachments = obj["attachments"] as kotlinx.serialization.json.JsonArray
        assertEquals(1, attachments.size)
        val attachment = attachments[0] as JsonObject
        assertEquals("img/a.png", attachment["key"]?.jsonPrimitive?.content)
        assertEquals("image", attachment["kind"]?.jsonPrimitive?.content)
    }

    @Test
    fun serializesScheduledPostWithoutAttachmentsOmitsNullFields() {
        val payload = FlaxiaJson.encodeToString(
            CommitPostRequest(
                postId = "prep-1",
                text = "later",
                attachments = null,
                scheduledAt = null,
            ),
        )
        val obj = FlaxiaJson.parseToJsonElement(payload) as JsonObject
        assertEquals("prep-1", obj["postId"]?.jsonPrimitive?.content)
        assertFalse(obj.containsKey("attachments"))
        assertFalse(obj.containsKey("scheduledAt"))
    }

    @Test
    fun parsesPostResponseFromCommitAndPublishNow() {
        val response = FlaxiaJson.decodeFromString<PostResponse>(
            """{"post":{"id":"p1","username":"alice","text":"published","status":"published","scheduled_at":null,"created_at":"2026-12-31T00:00:00.000Z"}}""",
        )
        assertEquals("p1", response.post.id)
        assertEquals("published", response.post.status)
        assertNull(response.post.scheduledAt)

        val scheduled = FlaxiaJson.decodeFromString<PostResponse>(
            """{"post":{"id":"p2","text":"later","status":"scheduled","scheduled_at":"2026-12-31T00:00:00.000Z"}}""",
        )
        assertEquals("scheduled", scheduled.post.status)
        assertEquals("2026-12-31T00:00:00.000Z", scheduled.post.scheduledAt)
    }
}
