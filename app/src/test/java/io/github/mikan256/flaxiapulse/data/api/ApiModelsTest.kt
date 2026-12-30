package io.github.mikan256.flaxiapulse.data.api

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ApiModelsTest {
    @Test
    fun parsesPostPageWithRealShape() {
        val page = FlaxiaJson.decodeFromString<PostPage>(POST_PAGE_JSON)
        assertEquals("2026-01-01T00:01:00.000Z", page.nextCursor)
        assertEquals(42, page.count)
        assertEquals(2, page.posts.size)

        val first = page.posts[0]
        assertEquals("p1", first.id)
        assertEquals("u1", first.userId)
        assertEquals("alice", first.username)
        assertEquals("Alice", first.displayName)
        assertEquals("flaxia_plus", first.badgeType)
        assertEquals("#22c55e", first.nameColor)
        assertEquals("パイオニア", first.titleNameJa)
        assertEquals("Pioneer", first.titleName)
        assertEquals("Hello #flaxia", first.text)
        assertEquals(listOf("flaxia"), first.hashtags)
        assertEquals(3, first.freshCount)
        assertEquals(1, first.reloadCount)
        assertEquals(2, first.bookmarkCount)
        assertEquals(4, first.replyCount)
        assertEquals("published", first.status)
        assertTrue(first.isFreshed)
        assertFalse(first.isReloaded)
        assertTrue(first.isBookmarked)
        assertEquals(2, first.attachments.size)
        assertEquals("img/1.png", first.attachments[0].r2Key)
        assertEquals("image", first.attachments[0].kind)
        assertEquals("audio/1.mp3", first.attachments[1].r2Key)

        val quoted = first.quotedPost
        assertNotNull(quoted)
        assertEquals("q1", quoted!!.id)
        assertEquals("bob", quoted.username)
        assertNull(quoted.displayName)
        assertEquals("Quoted", quoted.text)
        assertEquals(1, quoted.attachments.size)
        assertFalse(quoted.isFreshed)

        val second = page.posts[1]
        assertEquals("p2", second.id)
        assertEquals(0, second.freshCount)
        assertEquals(0, second.replyCount)
        assertTrue(second.attachments.isEmpty())
        assertNull(second.quotedPost)
        assertFalse(second.isBookmarked)
    }

    @Test
    fun postPageWithoutNextCursorAndArrayHashtags() {
        val json = """{"posts":[{"id":"p3","username":"dave","text":"hi","hashtags":["one","two"],"created_at":"2026-01-02T00:00:00Z"}]}"""
        val page = FlaxiaJson.decodeFromString<PostPage>(json)
        assertNull(page.nextCursor)
        assertNull(page.count)
        assertEquals(listOf("one", "two"), page.posts[0].hashtags)
    }

    @Test
    fun parsesThread() {
        val thread = FlaxiaJson.decodeFromString<ThreadResponse>(THREAD_JSON)
        assertEquals("root1", thread.root.id)
        assertEquals(2, thread.root.replyCount)
        assertEquals(2, thread.replies.size)
        assertEquals("r1", thread.replies[0].id)
        assertEquals("root1", thread.replies[0].rootId)
        assertEquals(1, thread.replies[0].depth)
        assertEquals("r2", thread.replies[1].id)
        assertEquals("r1", thread.replies[1].parentId)
    }

    @Test
    fun parsesProfileAndMe() {
        val profile = FlaxiaJson.decodeFromString<UserResponse>(PROFILE_JSON)
        val user = profile.user
        assertEquals("u1", user.id)
        assertEquals("alice", user.username)
        assertEquals("Alice", user.displayName)
        assertEquals("hi", user.bio)
        assertEquals("av/1.png", user.avatarKey)
        assertEquals("h.png", user.headerKey)
        assertEquals("flaxia_plus", user.badgeType)
        assertEquals("称号", user.titleNameJa)
        assertEquals("説明", user.titleDescriptionJa)
        assertEquals(10, user.followersCount)
        assertEquals(5, user.followingCount)
        assertEquals(7, user.postsCount)
        assertEquals(true, user.isFollowing)
        assertEquals(false, user.isBlocked)
        assertFalse(user.frozen == true)

        val me = FlaxiaJson.decodeFromString<UserResponse>(ME_JSON)
        assertEquals("alice", me.user.username)
        assertNull(me.user.displayName)
        assertEquals(0, me.user.followersCount)
        assertNull(me.user.isFollowing)
    }

    @Test
    fun parsesNotifications() {
        val list = FlaxiaJson.decodeFromString<NotificationList>(NOTIFICATIONS_JSON)
        assertEquals(3, list.unreadCount)
        assertEquals(3, list.notifications.size)

        val reply = list.notifications[0]
        assertEquals("n1", reply.id)
        assertEquals("reply", reply.type)
        assertEquals("p1", reply.postId)
        assertEquals("Hello #flaxia", reply.postTextPreview)
        assertFalse(reply.read)
        assertEquals("2026-01-01T00:00:00.000Z", reply.createdAt)
        assertEquals("bob", reply.actor?.username)
        assertEquals("Bob", reply.actor?.displayName)
        assertEquals("av/bob.png", reply.actor?.avatarKey)
        assertEquals("flaxia_plus", reply.actor?.badgeType)
        assertTrue(reply.actors.isEmpty())

        val fresh = list.notifications[1]
        assertEquals("fresh", fresh.type)
        assertEquals(2, fresh.actors.size)
        assertEquals("bob", fresh.actors[0]?.username)
        assertEquals("carol", fresh.actors[1]?.username)
        assertEquals("[\"u2\",\"u3\"]", (fresh.actorData as? JsonPrimitive)?.contentOrNull)
        assertTrue(fresh.read)

        val unknown = list.notifications[2]
        assertEquals("follow", unknown.type)
        assertNull(unknown.actor)
        assertNull(unknown.postId)
        assertNull(unknown.postTextPreview)
    }

    @Test
    fun parsesToggleAndActionResponses() {
        val fresh = FlaxiaJson.decodeFromString<FreshResponse>("""{"freshed":true,"is_freshed":true,"fresh_count":5}""")
        assertTrue(fresh.freshed)
        assertTrue(fresh.isFreshed)
        assertEquals(5, fresh.freshCount)

        val reload = FlaxiaJson.decodeFromString<ReloadResponse>("""{"reloaded":false,"is_reloaded":false,"reload_count":0}""")
        assertFalse(reload.reloaded)
        assertFalse(reload.isReloaded)
        assertEquals(0, reload.reloadCount)

        val bookmark = FlaxiaJson.decodeFromString<BookmarkResponse>("""{"bookmarked":true,"is_bookmarked":true,"bookmark_count":9}""")
        assertTrue(bookmark.bookmarked)
        assertTrue(bookmark.isBookmarked)
        assertEquals(9, bookmark.bookmarkCount)

        val follow = FlaxiaJson.decodeFromString<FollowResponse>("""{"following":true,"followers_count":11,"following_count":3}""")
        assertTrue(follow.following)
        assertEquals(11, follow.followersCount)
        assertEquals(3, follow.followingCount)

        val exchange = FlaxiaJson.decodeFromString<ExchangeResponse>("""{"success":true}""")
        assertTrue(exchange.success)

        val created = FlaxiaJson.decodeFromString<CreatePostResponse>("""{"id":"new-post"}""")
        assertEquals("new-post", created.id)

        val reply = FlaxiaJson.decodeFromString<ReplyCommitResponse>(
            """{"reply":{"id":"r9","username":"alice","text":"reply text","hashtags":"[]","created_at":"2026-01-02T00:00:00Z","parent_id":"p1","root_id":"p1","depth":1}}""",
        )
        assertEquals("r9", reply.reply.id)
        assertEquals("reply text", reply.reply.text)
        assertEquals("p1", reply.reply.parentId)
    }

    @Test
    fun serializesReplyCommitRequest() {
        val json = FlaxiaJson.encodeToString(ReplyCommitRequest(replyId = "uuid-1", text = "hi #tag", hashtags = listOf("tag")))
        assertTrue(json.contains("\"replyId\":\"uuid-1\""))
        assertTrue(json.contains("\"text\":\"hi #tag\""))
        assertTrue(json.contains("\"hashtags\":[\"tag\"]"))
    }

    companion object {
        val POST_PAGE_JSON = """
            {
              "posts": [
                {
                  "id": "p1",
                  "user_id": "u1",
                  "username": "alice",
                  "display_name": "Alice",
                  "avatar_key": null,
                  "badge_type": "flaxia_plus",
                  "name_color": "#22c55e",
                  "equipped_title_id": "t1",
                  "title_name": "Pioneer",
                  "title_name_ja": "パイオニア",
                  "title_icon": null,
                  "author_language": "ja",
                  "text": "Hello #flaxia",
                  "hashtags": "[\"flaxia\"]",
                  "mentions": "[]",
                  "gif_key": null,
                  "payload_key": null,
                  "swf_key": null,
                  "thumbnail_key": null,
                  "fresh_count": 3,
                  "reload_count": 1,
                  "bookmark_count": 2,
                  "reply_count": 4,
                  "impressions": 100,
                  "parent_id": null,
                  "root_id": null,
                  "depth": 0,
                  "status": "published",
                  "created_at": "2026-01-01T00:00:00.000Z",
                  "quoted_post_id": "q1",
                  "quoted_post": {
                    "id": "q1",
                    "user_id": "u2",
                    "username": "bob",
                    "display_name": null,
                    "text": "Quoted",
                    "hashtags": "[]",
                    "created_at": "2025-12-31T00:00:00.000Z",
                    "attachments": [{"r2_key": "img/q.png", "kind": "image", "position": 0}]
                  },
                  "attachments": [
                    {"r2_key": "img/1.png", "kind": "image", "position": 0},
                    {"r2_key": "audio/1.mp3", "kind": "audio", "position": 1}
                  ],
                  "reactions": [],
                  "is_freshed": true,
                  "is_reloaded": false,
                  "is_bookmarked": true,
                  "ai_indexed": true,
                  "unknown_future_field": "ignored"
                },
                {
                  "id": "p2",
                  "username": "carol",
                  "text": "Minimal",
                  "hashtags": "[]",
                  "created_at": "2026-01-01T00:01:00.000Z"
                }
              ],
              "next_cursor": "2026-01-01T00:01:00.000Z",
              "count": 42
            }
        """.trimIndent()

        val THREAD_JSON = """
            {
              "root": {
                "id": "root1", "user_id": "u1", "username": "alice", "display_name": "Alice",
                "text": "Root", "hashtags": "[]", "reply_count": 2, "created_at": "2026-01-01T00:00:00Z",
                "is_freshed": false, "is_reloaded": false, "is_bookmarked": false
              },
              "replies": [
                {"id": "r1", "username": "bob", "text": "First", "hashtags": "[]", "parent_id": "root1", "root_id": "root1", "depth": 1, "created_at": "2026-01-01T00:01:00Z"},
                {"id": "r2", "username": "carol", "text": "Second", "hashtags": "[]", "parent_id": "r1", "root_id": "root1", "depth": 2, "created_at": "2026-01-01T00:02:00Z"}
              ]
            }
        """.trimIndent()

        val PROFILE_JSON = """
            {
              "user": {
                "id": "u1", "username": "alice", "display_name": "Alice", "bio": "hi",
                "avatar_key": "av/1.png", "header_key": "h.png", "badge_type": "flaxia_plus",
                "name_color": "#fff", "equipped_title_id": "t1",
                "title_name": "Title", "title_name_ja": "称号",
                "title_description": "desc", "title_description_ja": "説明", "title_icon": "icon",
                "followers_count": 10, "following_count": 5, "posts_count": 7,
                "is_following": true, "is_blocked": false, "created_at": "2025-01-01T00:00:00Z",
                "frozen": false, "frozen_reason": null, "extra_field": {"a": 1}
              }
            }
        """.trimIndent()

        val ME_JSON = """
            {
              "user": {
                "id": "u1", "username": "alice", "display_name": null, "avatar_key": null,
                "badge_type": null, "name_color": null, "equipped_title_id": null,
                "title_name": null, "title_name_ja": null, "title_icon": null, "ng_words": []
              }
            }
        """.trimIndent()

        val NOTIFICATIONS_JSON = """
            {
              "notifications": [
                {
                  "id": "n1", "type": "reply", "post_id": "p1", "post_text_preview": "Hello #flaxia",
                  "read": false, "created_at": "2026-01-01T00:00:00.000Z",
                  "actor": {"username": "bob", "display_name": "Bob", "avatar_key": "av/bob.png", "badge_type": "flaxia_plus", "name_color": null, "title_name": "T", "title_name_ja": "称号", "title_icon": null},
                  "actor_id": "u2", "actor_data": null
                },
                {
                  "id": "n2", "type": "fresh", "post_id": "p1", "post_text_preview": "Hello",
                  "read": true, "created_at": "2026-01-01T00:01:00.000Z",
                  "actor": {"username": "bob", "display_name": "Bob", "avatar_key": "av/bob.png", "badge_type": null, "title_name": null, "title_name_ja": null, "title_icon": null},
                  "actors": [
                    {"username": "bob", "display_name": "Bob", "avatar_key": "av/bob.png", "badge_type": null, "title_name": null, "title_name_ja": null, "title_icon": null},
                    {"username": "carol", "display_name": "Carol", "avatar_key": null, "badge_type": null, "title_name": null, "title_name_ja": null, "title_icon": null}
                  ],
                  "actor_id": "u2", "actor_data": "[\"u2\",\"u3\"]"
                },
                {
                  "id": "n3", "type": "follow", "post_id": null, "post_text_preview": null,
                  "read": false, "created_at": "2026-01-01T00:02:00.000Z",
                  "actor": null, "actor_id": null, "actor_data": null
                }
              ],
              "unread_count": 3
            }
        """.trimIndent()
    }
}
