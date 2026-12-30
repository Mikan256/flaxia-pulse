package io.github.mikan256.flaxiapulse.data.api

import kotlinx.serialization.encodeToString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PostExpansionModelsTest {
    @Test
    fun parsesPostWithReactionsAndPoll() {
        val post = FlaxiaJson.decodeFromString<Post>(POST_WITH_REACTIONS_AND_POLL_JSON)
        assertEquals("p1", post.id)
        assertEquals(2, post.reactions.size)
        assertEquals("❤️", post.reactions[0].emoji)
        assertEquals(2, post.reactions[0].count)
        assertTrue(post.reactions[0].reacted)
        assertEquals("https://flaxia.app/api/images/stamps/heart.png", post.reactions[0].stampUrl)
        assertEquals("🔥", post.reactions[1].emoji)
        assertEquals(1, post.reactions[1].count)
        assertFalse(post.reactions[1].reacted)
        assertNull(post.reactions[1].stampUrl)

        val poll = post.poll!!
        assertEquals("poll1", poll.id)
        assertEquals("Which?", poll.question)
        assertTrue(poll.multipleChoice)
        assertEquals("2026-12-31T00:00:00Z", poll.endsAt)
        assertEquals("poll/img.png", poll.imageKey)
        assertEquals("opt1", poll.userVote)
        assertFalse(poll.expired)
        assertEquals(2, poll.options.size)
        val option = poll.options[0]
        assertEquals("opt1", option.id)
        assertEquals("poll1", option.pollId)
        assertEquals("Yes", option.label)
        assertEquals(3, option.votesCount)
    }

    @Test
    fun parsesPostWithoutPollUsesDefaults() {
        val post = FlaxiaJson.decodeFromString<Post>("""{"id":"p2","text":"hi"}""")
        assertTrue(post.reactions.isEmpty())
        assertNull(post.poll)
    }

    @Test
    fun parsesSavedPostsPage() {
        val page = FlaxiaJson.decodeFromString<SavedPostsPage>(
            """{"posts":[{"id":"p1","text":"a"},{"id":"p2","text":"b"}],"nextCursor":"2026-01-01T00:01:00Z"}""",
        )
        assertEquals(2, page.posts.size)
        assertEquals("p2", page.posts[1].id)
        assertEquals("2026-01-01T00:01:00Z", page.nextCursor)
    }

    @Test
    fun parsesReactionToggleResponse() {
        val response = FlaxiaJson.decodeFromString<ReactionToggleResponse>(
            """{"emoji":"❤️","reacted":true,"reactions":[{"emoji":"❤️","count":2,"reacted":true,"stamp_url":null}]}""",
        )
        assertEquals("❤️", response.emoji)
        assertTrue(response.reacted)
        assertEquals(1, response.reactions.size)
        assertEquals(2, response.reactions[0].count)
    }

    @Test
    fun parsesPollVoteResponse() {
        val response = FlaxiaJson.decodeFromString<PollVoteResponse>(
            """{"options":[{"id":"opt1","poll_id":"poll1","label":"Yes","votes_count":4}],"userVote":"opt1"}""",
        )
        assertEquals("opt1", response.userVote)
        assertEquals(1, response.options.size)
        assertEquals("poll1", response.options[0].pollId)
        assertEquals(4, response.options[0].votesCount)
    }

    @Test
    fun parsesPreparePostResponse() {
        val response = FlaxiaJson.decodeFromString<PreparePostResponse>(
            """{"postId":"new-1","uploads":[{"key":"img/a.png","uploadUrl":"https://flaxia.app/api/upload/img/a.png","kind":"image"}]}""",
        )
        assertEquals("new-1", response.postId)
        assertEquals(1, response.uploads.size)
        val upload = response.uploads[0]
        assertEquals("img/a.png", upload.key)
        assertEquals("https://flaxia.app/api/upload/img/a.png", upload.uploadUrl)
        assertEquals("image", upload.kind)
    }

    @Test
    fun parsesPrepareReplyResponse() {
        val response = FlaxiaJson.decodeFromString<PrepareReplyResponse>(
            """{"replyId":"r-1","gifUploadUrl":"/api/upload/gifs/r.gif","gifKey":"gifs/r.gif"}""",
        )
        assertEquals("r-1", response.replyId)
        assertEquals("/api/upload/gifs/r.gif", response.gifUploadUrl)
        assertEquals("gifs/r.gif", response.gifKey)
    }

    @Test
    fun serializesReplyCommitRequestWithGifKey() {
        val withGif = FlaxiaJson.encodeToString(
            ReplyCommitRequest(
                replyId = "uuid-1",
                text = "hi",
                hashtags = listOf("tag"),
                gifKey = "gifs/a.gif",
            ),
        )
        assertTrue(withGif.contains("\"replyId\":\"uuid-1\""))
        assertTrue(withGif.contains("\"gifKey\":\"gifs/a.gif\""))

        val withoutGif = FlaxiaJson.encodeToString(
            ReplyCommitRequest(replyId = "uuid-1", text = "hi", hashtags = listOf("tag")),
        )
        assertFalse(withoutGif.contains("gifKey"))
    }

    companion object {
        val POST_WITH_REACTIONS_AND_POLL_JSON = """
            {
              "id": "p1",
              "username": "alice",
              "text": "Poll post",
              "hashtags": "[]",
              "created_at": "2026-01-01T00:00:00Z",
              "reactions": [
                {"emoji": "❤️", "count": 2, "reacted": true, "stamp_url": "https://flaxia.app/api/images/stamps/heart.png"},
                {"emoji": "🔥", "count": 1, "reacted": false}
              ],
              "poll": {
                "id": "poll1",
                "question": "Which?",
                "multipleChoice": true,
                "endsAt": "2026-12-31T00:00:00Z",
                "imageKey": "poll/img.png",
                "options": [
                  {"id": "opt1", "poll_id": "poll1", "label": "Yes", "votes_count": 3},
                  {"id": "opt2", "poll_id": "poll1", "label": "No", "votes_count": 1}
                ],
                "userVote": "opt1",
                "expired": false
              }
            }
        """.trimIndent()
    }
}
