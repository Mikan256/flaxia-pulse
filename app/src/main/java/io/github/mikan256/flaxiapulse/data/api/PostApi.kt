package io.github.mikan256.flaxiapulse.data.api

import io.github.mikan256.flaxiapulse.BuildConfig
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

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

suspend fun FlaxiaApi.getMediaComments(
    postId: String,
    key: String,
    after: String? = null,
    limit: Int = 500,
): MediaCommentsResponse {
    val builder = urlBuilder("api", "posts", postId, "media-comments").apply {
        addQueryParameter("key", key)
        if (!after.isNullOrBlank()) addQueryParameter("after", after)
        addQueryParameter("limit", limit.coerceIn(500, 1000).toString())
    }
    return decode(MediaCommentsResponse.serializer(), get(builder.build()))
}

suspend fun FlaxiaApi.getPostVersions(postId: String): List<GameVersion> =
    decode(
        GameVersionsResponse.serializer(),
        get(urlBuilder("api", "posts", postId, "versions").build()),
    ).versions

suspend fun FlaxiaApi.createPost(text: String, quotedPostId: String? = null): CreatePostResponse =
    decode(
        CreatePostResponse.serializer(),
        postJson(
            urlBuilder("api", "posts").build(),
            json.encodeToString(CreatePostRequest(text, quotedPostId)),
        ),
    )

suspend fun FlaxiaApi.createReply(
    postId: String,
    replyId: String,
    text: String,
    hashtags: List<String>,
    gifKey: String? = null,
    media: MediaAnchor? = null,
): ReplyCommitResponse =
    decode(
        ReplyCommitResponse.serializer(),
        postJson(
            urlBuilder("api", "posts", postId, "replies", "commit").build(),
            json.encodeToString(
                ReplyCommitRequest(
                    replyId = replyId,
                    text = text,
                    hashtags = hashtags,
                    gifKey = gifKey,
                    media = media,
                ),
            ),
        ),
    )

suspend fun FlaxiaApi.toggleFresh(id: String): FreshResponse =
    decode(FreshResponse.serializer(), postEmpty(urlBuilder("api", "posts", id, "fresh").build()))

suspend fun FlaxiaApi.toggleReload(id: String): ReloadResponse =
    decode(ReloadResponse.serializer(), postEmpty(urlBuilder("api", "posts", id, "reload").build()))

suspend fun FlaxiaApi.toggleBookmark(id: String): BookmarkResponse =
    decode(BookmarkResponse.serializer(), postEmpty(urlBuilder("api", "posts", id, "bookmark").build()))

suspend fun FlaxiaApi.preparePostUpload(files: List<UploadFileSpec>): PreparePostResponse =
    decode(
        PreparePostResponse.serializer(),
        postJson(
            urlBuilder("api", "posts", "prepare").build(),
            json.encodeToString(PreparePostRequest(files = files)),
        ),
    )

suspend fun FlaxiaApi.uploadBinary(uploadUrl: String, bytes: ByteArray, contentType: String) {
    val resolvedUrl = FlaxiaApi.BASE_URL.toHttpUrl().resolve(uploadUrl)
        ?: throw IllegalArgumentException("Invalid upload URL")
    val request = Request.Builder()
        .url(resolvedUrl)
        .header("User-Agent", "FlaxiaPulse/${BuildConfig.VERSION_NAME}")
        .header("Accept", "application/json")
        .put(bytes.toRequestBody(contentType.toMediaType()))
        .build()
    execute(request)
}

private fun resolveUploadUrl(uploadUrl: String, vararg query: Pair<String, String>): HttpUrl {
    val resolved = FlaxiaApi.BASE_URL.toHttpUrl().resolve(uploadUrl)
        ?: throw IllegalArgumentException("Invalid upload URL")
    return resolved.newBuilder().apply {
        query.forEach { (name, value) -> addQueryParameter(name, value) }
    }.build()
}

suspend fun FlaxiaApi.uploadPart(
    uploadUrl: String,
    uploadId: String,
    part: Int,
    parts: Int,
    bytes: ByteArray,
    contentType: String,
) {
    val url = resolveUploadUrl(
        uploadUrl,
        "uploadId" to uploadId,
        "part" to part.toString(),
        "parts" to parts.toString(),
    )
    val request = Request.Builder()
        .url(url)
        .header("User-Agent", "FlaxiaPulse/${BuildConfig.VERSION_NAME}")
        .header("Accept", "application/json")
        .put(bytes.toRequestBody(contentType.toMediaType()))
        .build()
    execute(request)
}

suspend fun FlaxiaApi.finalizeChunkedUpload(uploadUrl: String, uploadId: String, parts: Int) {
    val url = resolveUploadUrl(
        uploadUrl,
        "uploadId" to uploadId,
        "parts" to parts.toString(),
        "finalize" to "1",
    )
    val request = Request.Builder()
        .url(url)
        .header("User-Agent", "FlaxiaPulse/${BuildConfig.VERSION_NAME}")
        .header("Accept", "application/json")
        .put(ByteArray(0).toRequestBody(null))
        .build()
    execute(request)
}

suspend fun FlaxiaApi.commitPost(request: CommitPostRequest): PostResponse =
    decode(
        PostResponse.serializer(),
        postJson(
            urlBuilder("api", "posts", "commit").build(),
            json.encodeToString(request),
        ),
    )

suspend fun FlaxiaApi.commitScheduledPost(request: CommitPostRequest): PostResponse =
    commitPost(request)

suspend fun FlaxiaApi.getScheduledPosts(): ScheduledPostsResponse =
    decode(
        ScheduledPostsResponse.serializer(),
        get(urlBuilder("api", "posts", "scheduled").build()),
    )

suspend fun FlaxiaApi.publishPostNow(postId: String): PostResponse =
    decode(
        PostResponse.serializer(),
        postEmpty(urlBuilder("api", "posts", postId, "publish-now").build()),
    )

suspend fun FlaxiaApi.prepareReplyUpload(
    postId: String,
    filename: String,
    contentType: String?,
): PrepareReplyResponse =
    decode(
        PrepareReplyResponse.serializer(),
        postJson(
            urlBuilder("api", "posts", postId, "replies", "prepare").build(),
            json.encodeToString(PrepareReplyRequest(filename = filename, contentType = contentType)),
        ),
    )

suspend fun FlaxiaApi.updatePost(postId: String, text: String): PostResponse {
    val payload = json.encodeToString(
        JsonObject.serializer(),
        buildJsonObject { put("text", text) },
    )
    val url = urlBuilder("api", "posts", postId).build()
    val request = Request.Builder()
        .url(url)
        .header("User-Agent", "FlaxiaPulse/${BuildConfig.VERSION_NAME}")
        .header("Accept", "application/json")
        .put(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
        .build()
    return decode(PostResponse.serializer(), execute(request))
}

suspend fun FlaxiaApi.deletePost(postId: String) {
    delete(urlBuilder("api", "posts", postId).build())
}

suspend fun FlaxiaApi.getBookmarks(cursor: String? = null, limit: Int = 20): SavedPostsPage {
    val builder = urlBuilder("api", "bookmarks").apply {
        addQueryParameter("limit", limit.toString())
        if (!cursor.isNullOrBlank()) addQueryParameter("cursor", cursor)
    }
    return decode(SavedPostsPage.serializer(), get(builder.build()))
}

suspend fun FlaxiaApi.getFreshs(cursor: String? = null, limit: Int = 20): SavedPostsPage {
    val builder = urlBuilder("api", "freshs").apply {
        addQueryParameter("limit", limit.toString())
        if (!cursor.isNullOrBlank()) addQueryParameter("cursor", cursor)
    }
    return decode(SavedPostsPage.serializer(), get(builder.build()))
}

suspend fun FlaxiaApi.toggleReaction(postId: String, emoji: String): ReactionToggleResponse {
    val payload = json.encodeToString(
        JsonObject.serializer(),
        buildJsonObject { put("emoji", emoji) },
    )
    return decode(
        ReactionToggleResponse.serializer(),
        postJson(urlBuilder("api", "posts", postId, "reactions").build(), payload),
    )
}

suspend fun FlaxiaApi.votePoll(pollId: String, optionId: String): PollVoteResponse {
    val payload = json.encodeToString(
        JsonObject.serializer(),
        buildJsonObject { put("optionId", optionId) },
    )
    return decode(
        PollVoteResponse.serializer(),
        postJson(urlBuilder("api", "polls", pollId, "vote").build(), payload),
    )
}
