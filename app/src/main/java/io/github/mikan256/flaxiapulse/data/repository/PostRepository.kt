package io.github.mikan256.flaxiapulse.data.repository

import io.github.mikan256.flaxiapulse.data.api.BookmarkResponse
import io.github.mikan256.flaxiapulse.data.api.CreatePostResponse
import io.github.mikan256.flaxiapulse.data.api.FlaxiaApi
import io.github.mikan256.flaxiapulse.data.api.FreshResponse
import io.github.mikan256.flaxiapulse.data.api.Post
import io.github.mikan256.flaxiapulse.data.api.PostPage
import io.github.mikan256.flaxiapulse.data.api.ReloadResponse
import io.github.mikan256.flaxiapulse.data.api.ReplyCommitResponse
import io.github.mikan256.flaxiapulse.data.api.ThreadResponse
import io.github.mikan256.flaxiapulse.data.api.createPost
import io.github.mikan256.flaxiapulse.data.api.createReply
import io.github.mikan256.flaxiapulse.data.api.getPost
import io.github.mikan256.flaxiapulse.data.api.getPosts
import io.github.mikan256.flaxiapulse.data.api.getThread
import io.github.mikan256.flaxiapulse.data.api.toggleBookmark
import io.github.mikan256.flaxiapulse.data.api.toggleFresh
import io.github.mikan256.flaxiapulse.data.api.toggleReload
import io.github.mikan256.flaxiapulse.data.auth.AuthManager

class PostRepository(
    private val api: FlaxiaApi,
    private val authManager: AuthManager,
) {
    suspend fun getPosts(
        limit: Int = 20,
        cursor: String? = null,
        following: Boolean = false,
        username: String? = null,
    ): PostPage {
        if (following) {
            return authedCall(authManager) {
                api.getPosts(limit = limit, cursor = cursor, following = true, username = username)
            }
        }
        return api.getPosts(limit = limit, cursor = cursor, following = false, username = username)
    }

    suspend fun getPost(id: String): Post = api.getPost(id)

    suspend fun getThread(id: String): ThreadResponse = api.getThread(id)

    suspend fun createPost(text: String): CreatePostResponse =
        authedCall(authManager) { api.createPost(text) }

    suspend fun createReply(
        postId: String,
        replyId: String,
        text: String,
        hashtags: List<String>,
    ): ReplyCommitResponse = authedCall(authManager) { api.createReply(postId, replyId, text, hashtags) }

    suspend fun toggleFresh(id: String): FreshResponse =
        authedCall(authManager) { api.toggleFresh(id) }

    suspend fun toggleReload(id: String): ReloadResponse =
        authedCall(authManager) { api.toggleReload(id) }

    suspend fun toggleBookmark(id: String): BookmarkResponse =
        authedCall(authManager) { api.toggleBookmark(id) }
}
