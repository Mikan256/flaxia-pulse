package io.github.mikan256.flaxiapulse.data.api

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class ScheduledRescheduleModelsTest {
    @Test
    fun parsesScheduledPostAttachmentsWithPosition() {
        val response = FlaxiaJson.decodeFromString<ScheduledPostsResponse>(
            """
            {
              "posts": [
                {
                  "id": "p1",
                  "status": "scheduled",
                  "scheduled_at": "2026-12-31T00:00:00.000Z",
                  "attachments": [
                    {"r2_key": "media/a.png", "kind": "image", "position": 1},
                    {"r2_key": "media/b.pdf", "kind": "document", "position": 0}
                  ]
                }
              ]
            }
            """.trimIndent(),
        )
        val post = response.posts.single()
        assertEquals("p1", post.id)
        assertEquals(2, post.attachments.size)
        assertEquals("media/a.png", post.attachments[0].r2Key)
        assertEquals("image", post.attachments[0].kind)
        assertEquals(1, post.attachments[0].position)
        assertEquals("media/b.pdf", post.attachments[1].r2Key)
        assertEquals("document", post.attachments[1].kind)
        assertEquals(0, post.attachments[1].position)
    }

    @Test
    fun serializesRescheduleCommitWithAttachmentsAndSchedule() {
        val payload = FlaxiaJson.encodeToString(
            CommitPostRequest(
                postId = "prep-2",
                text = "moved",
                attachments = listOf(
                    AttachmentInput(key = "img/a.png", kind = "image"),
                    AttachmentInput(key = "doc/b.pdf", kind = "document"),
                ),
                scheduledAt = "2027-01-01T00:00:00.000Z",
            ),
        )
        val obj = FlaxiaJson.parseToJsonElement(payload) as JsonObject
        assertEquals("prep-2", obj["postId"]?.jsonPrimitive?.content)
        assertEquals("moved", obj["text"]?.jsonPrimitive?.content)
        assertEquals("2027-01-01T00:00:00.000Z", obj["scheduledAt"]?.jsonPrimitive?.content)
        val attachments = obj["attachments"] as JsonArray
        assertEquals(2, attachments.size)
        val first = attachments[0] as JsonObject
        val second = attachments[1] as JsonObject
        assertEquals("img/a.png", first["key"]?.jsonPrimitive?.content)
        assertEquals("image", first["kind"]?.jsonPrimitive?.content)
        assertEquals("doc/b.pdf", second["key"]?.jsonPrimitive?.content)
        assertEquals("document", second["kind"]?.jsonPrimitive?.content)
        assertFalse(obj.containsKey("gifKey"))
    }
}
