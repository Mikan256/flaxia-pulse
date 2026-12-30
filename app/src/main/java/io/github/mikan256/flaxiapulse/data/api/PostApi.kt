package io.github.mikan256.flaxiapulse.data.api

import kotlinx.serialization.encodeToString

suspend fun FlaxiaApi.getPosts(
    limit: Int = 20,
    cursor: String? = null,
    following: Boolean = false,
    username: String? = null,
): PostPage {
    val builder = urlBuilder("api", "posts").apply {
        addQueryParameter("limit", limit.toString())
        if (!cursor.isNullOrBlank()) addQueryParameter("cursor", cursor)
        if (following) {
            addQueryParameter("following", "true")
        } else if (!username.isNullOrBlank()) {
            addQueryParameter("username", username)
        }
    }
    return decode(PostPage.serializer(), get(builder.build()))
}

suspend fun FlaxiaApi.getPost(id: String): Post =
    decode(Post.serializer(), get(urlBuilder("api", "posts", id).build()))

suspend fun FlaxiaApi.getThread(id: String): ThreadResponse =
    decode(ThreadResponse.serializer(), get(urlBuilder("api", "posts", id, "thread").build()))

suspend fun FlaxiaApi.createPost(text: String): CreatePostResponse =
    decode(
        CreatePostResponse.serializer(),
        postJson(
            urlBuilder("api", "posts").build(),
            json.encodeToString(CreatePostRequest(text)),
        ),
    )

suspend fun FlaxiaApi.createReply(
    postId: String,
    replyId: String,
    text: String,
    hashtags: List<String>,
): ReplyCommitResponse =
    decode(
        ReplyCommitResponse.serializer(),
        postJson(
            urlBuilder("api", "posts", postId, "replies", "commit").build(),
            json.encodeToString(ReplyCommitRequest(replyId = replyId, text = text, hashtags = hashtags)),
        ),
    )

suspend fun FlaxiaApi.toggleFresh(id: String): FreshResponse =
    decode(FreshResponse.serializer(), postEmpty(urlBuilder("api", "posts", id, "fresh").build()))

suspend fun FlaxiaApi.toggleReload(id: String): ReloadResponse =
    decode(ReloadResponse.serializer(), postEmpty(urlBuilder("api", "posts", id, "reload").build()))

suspend fun FlaxiaApi.toggleBookmark(id: String): BookmarkResponse =
    decode(BookmarkResponse.serializer(), postEmpty(urlBuilder("api", "posts", id, "bookmark").build()))
