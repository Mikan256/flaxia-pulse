package io.github.mikan256.flaxiapulse.data.repository

import io.github.mikan256.flaxiapulse.data.api.ApiException
import io.github.mikan256.flaxiapulse.data.api.Attachment
import io.github.mikan256.flaxiapulse.data.api.AttachmentInput
import io.github.mikan256.flaxiapulse.data.api.BookmarkResponse
import io.github.mikan256.flaxiapulse.data.api.CommitPostRequest
import io.github.mikan256.flaxiapulse.data.api.CreatePostResponse
import io.github.mikan256.flaxiapulse.data.api.FlaxiaApi
import io.github.mikan256.flaxiapulse.data.api.FreshResponse
import io.github.mikan256.flaxiapulse.data.api.MediaAnchor
import io.github.mikan256.flaxiapulse.data.api.MediaCommentsResponse
import io.github.mikan256.flaxiapulse.data.api.PollVoteResponse
import io.github.mikan256.flaxiapulse.data.api.Post
import io.github.mikan256.flaxiapulse.data.api.PostPage
import io.github.mikan256.flaxiapulse.data.api.PostResponse
import io.github.mikan256.flaxiapulse.data.api.PreparePostResponse
import io.github.mikan256.flaxiapulse.data.api.PrepareReplyResponse
import io.github.mikan256.flaxiapulse.data.api.ReactionToggleResponse
import io.github.mikan256.flaxiapulse.data.api.ReloadResponse
import io.github.mikan256.flaxiapulse.data.api.ReplyCommitResponse
import io.github.mikan256.flaxiapulse.data.api.SavedPostsPage
import io.github.mikan256.flaxiapulse.data.api.ScheduledPostsResponse
import io.github.mikan256.flaxiapulse.data.api.ThreadResponse
import io.github.mikan256.flaxiapulse.data.api.UploadFileSpec
import io.github.mikan256.flaxiapulse.data.api.commitPost
import io.github.mikan256.flaxiapulse.data.api.commitScheduledPost
import io.github.mikan256.flaxiapulse.data.api.createPost
import io.github.mikan256.flaxiapulse.data.api.createReply
import io.github.mikan256.flaxiapulse.data.api.deletePost
import io.github.mikan256.flaxiapulse.data.api.finalizeChunkedUpload
import io.github.mikan256.flaxiapulse.data.api.getBookmarks
import io.github.mikan256.flaxiapulse.data.api.getFreshs
import io.github.mikan256.flaxiapulse.data.api.getMediaComments
import io.github.mikan256.flaxiapulse.data.api.getPost
import io.github.mikan256.flaxiapulse.data.api.getPosts
import io.github.mikan256.flaxiapulse.data.api.getScheduledPosts
import io.github.mikan256.flaxiapulse.data.api.getThread
import io.github.mikan256.flaxiapulse.data.api.preparePostUpload
import io.github.mikan256.flaxiapulse.data.api.prepareReplyUpload
import io.github.mikan256.flaxiapulse.data.api.publishPostNow
import io.github.mikan256.flaxiapulse.data.api.toggleBookmark
import io.github.mikan256.flaxiapulse.data.api.toggleFresh
import io.github.mikan256.flaxiapulse.data.api.toggleReaction
import io.github.mikan256.flaxiapulse.data.api.toggleReload
import io.github.mikan256.flaxiapulse.data.api.updatePost
import io.github.mikan256.flaxiapulse.data.api.uploadBinary
import io.github.mikan256.flaxiapulse.data.api.uploadPart
import io.github.mikan256.flaxiapulse.data.api.votePoll
import io.github.mikan256.flaxiapulse.data.auth.AuthManager
import io.github.mikan256.flaxiapulse.util.MediaUrls
import io.github.mikan256.flaxiapulse.util.contentTypeForKey
import io.github.mikan256.flaxiapulse.util.filenameForKey
import io.github.mikan256.flaxiapulse.util.sniffContentType
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException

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

    /** Public optional-auth feed of anchored replies for one video attachment. */
    suspend fun getMediaComments(
        postId: String,
        attachmentKey: String,
        after: String? = null,
        limit: Int = 500,
    ): MediaCommentsResponse = api.getMediaComments(
        postId = postId,
        key = attachmentKey,
        after = after,
        limit = limit,
    )

    suspend fun createPost(text: String, quotedPostId: String? = null): CreatePostResponse {
        val quoteId = quotedPostId?.takeIf { it.isNotBlank() }
        if (quoteId == null) {
            return authedCall(authManager) { api.createPost(text, null) }
        }
        // The one-step POST /api/posts endpoint only stores text/media and silently
        // ignores quotedPostId. Quote posts must be committed through /api/posts/commit,
        // the same endpoint the official web client uses, so the quote relationship persists.
        val created = authedCall(authManager) {
            api.commitPost(
                CommitPostRequest(
                    postId = java.util.UUID.randomUUID().toString(),
                    text = text,
                    attachments = null,
                    scheduledAt = null,
                    quotedPostId = quoteId,
                ),
            )
        }
        return CreatePostResponse(id = created.post.id)
    }

    suspend fun createReply(
        postId: String,
        replyId: String,
        text: String,
        hashtags: List<String>,
        gifKey: String? = null,
        media: MediaAnchor? = null,
    ): ReplyCommitResponse = authedCall(authManager) {
        api.createReply(postId, replyId, text, hashtags, gifKey, media)
    }

    suspend fun toggleFresh(id: String): FreshResponse =
        authedCall(authManager) { api.toggleFresh(id) }

    suspend fun toggleReload(id: String): ReloadResponse =
        authedCall(authManager) { api.toggleReload(id) }

    suspend fun toggleBookmark(id: String): BookmarkResponse =
        authedCall(authManager) { api.toggleBookmark(id) }

    suspend fun preparePostUpload(files: List<UploadFileSpec>): PreparePostResponse =
        authedCall(authManager) { api.preparePostUpload(files) }

    suspend fun uploadBinary(uploadUrl: String, bytes: ByteArray, contentType: String) {
        // The upload target is a presigned storage URL; a 401 there must not clear
        // the app session (only prepare/commit authenticate against Flaxia).
        api.uploadBinary(uploadUrl, bytes, contentType)
    }

    suspend fun uploadPart(
        uploadUrl: String,
        uploadId: String,
        part: Int,
        parts: Int,
        bytes: ByteArray,
        contentType: String,
    ) {
        api.uploadPart(uploadUrl, uploadId, part, parts, bytes, contentType)
    }

    suspend fun finalizeChunkedUpload(uploadUrl: String, uploadId: String, parts: Int) {
        api.finalizeChunkedUpload(uploadUrl, uploadId, parts)
    }

    suspend fun commitPost(
        postId: String,
        text: String,
        attachments: List<AttachmentInput>,
        scheduledAt: String? = null,
        quotedPostId: String? = null,
    ): PostResponse = authedCall(authManager) {
        api.commitPost(
            CommitPostRequest(
                postId = postId,
                text = text,
                attachments = attachments,
                scheduledAt = scheduledAt,
                quotedPostId = quotedPostId,
            ),
        )
    }

    suspend fun createScheduledPost(
        text: String,
        scheduledAt: String,
        quotedPostId: String? = null,
    ): PostResponse =
        authedCall(authManager) {
            api.commitScheduledPost(
                CommitPostRequest(
                    postId = null,
                    text = text,
                    attachments = null,
                    scheduledAt = scheduledAt,
                    quotedPostId = quotedPostId,
                ),
            )
        }

    suspend fun getScheduledPosts(): ScheduledPostsResponse =
        authedCall(authManager) { api.getScheduledPosts() }

    suspend fun publishScheduledNow(postId: String): PostResponse =
        authedCall(authManager) { api.publishPostNow(postId) }

    suspend fun downloadAttachment(attachment: Attachment, destination: File, maxBytes: Long) {
        val url = MediaUrls.attachmentUrl(attachment)
            ?: throw ApiException(404, "attachment_not_found", "添付ファイルを取得できませんでした")
        authedCall(authManager) { api.downloadToFile(url, destination, maxBytes) }
    }

    private suspend fun isStillScheduled(oldId: String): Boolean =
        getScheduledPosts().posts.any { post ->
            post.id == oldId && post.status.equals("scheduled", ignoreCase = true)
        }

    private fun oldNotScheduledException(): ApiException =
        ApiException(409, "old_not_scheduled", "予約投稿は既に公開または削除されています")

    private suspend fun rollbackCreatedPost(postId: String) {
        try {
            deletePost(postId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiException) {
            if (e.status != 404) {
                // Best-effort rollback; the original race error must win.
            }
        } catch (_: Exception) {
            // Best-effort rollback; the original race error must win.
        }
    }

    private suspend fun deleteOldScheduledPost(oldId: String) {
        try {
            deletePost(oldId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiException) {
            if (e.status != 404) throw e
        }
    }

    suspend fun rescheduleScheduledPost(
        oldPost: Post,
        newText: String,
        newScheduledAt: String,
        workDir: File,
        maxFileBytes: Long,
    ): PostResponse {
        if (!isStillScheduled(oldPost.id)) {
            throw oldNotScheduledException()
        }
        val attachments = oldPost.attachments.sortedBy { it.position }
        if (attachments.isEmpty()) {
            val created = createScheduledPost(newText, newScheduledAt, oldPost.quotedPostId)
            if (!isStillScheduled(oldPost.id)) {
                rollbackCreatedPost(created.post.id)
                throw oldNotScheduledException()
            }
            deleteOldScheduledPost(oldPost.id)
            return created
        }
        val createdWorkDir = !workDir.exists()
        if (createdWorkDir && !workDir.mkdirs() && !workDir.exists()) {
            throw IOException("Failed to create work directory")
        }
        val tempFiles = mutableListOf<File>()
        try {
            val preparedFiles = mutableListOf<Pair<String, File>>()
            val contentTypes = mutableListOf<String>()
            for (index in attachments.indices) {
                val attachment = attachments[index]
                val filename = filenameForKey(attachment.r2Key)
                val tempFile = File(workDir, "att_${index}_${filename}")
                tempFiles += tempFile
                downloadAttachment(attachment, tempFile, maxFileBytes)
                preparedFiles += filename to tempFile
                contentTypes += sniffContentType(tempFile) ?: contentTypeForKey(attachment.r2Key)
            }
            if (!isStillScheduled(oldPost.id)) {
                throw oldNotScheduledException()
            }
            val prepared = preparePostUpload(
                preparedFiles.mapIndexed { index, (filename, _) ->
                    UploadFileSpec(
                        filename = filename,
                        contentType = contentTypes[index],
                    )
                },
            )
            if (prepared.uploads.size < attachments.size) {
                throw ApiException(0, null, "アップロードの準備に失敗しました")
            }
            val uploader = MediaUploader(this)
            for (index in attachments.indices) {
                val upload = prepared.uploads[index]
                val tempFile = preparedFiles[index].second
                val contentType = contentTypes[index]
                uploader.upload(
                    uploadUrl = upload.uploadUrl,
                    contentType = contentType,
                    declaredSize = tempFile.length(),
                    maxFileBytes = maxFileBytes,
                    openInput = { tempFile.inputStream() },
                )
                tempFile.delete()
            }
            if (!isStillScheduled(oldPost.id)) {
                throw oldNotScheduledException()
            }
            val created = commitPost(
                postId = prepared.postId,
                text = newText,
                attachments = prepared.uploads.take(attachments.size).map {
                    AttachmentInput(key = it.key, kind = it.kind)
                },
                scheduledAt = newScheduledAt,
                quotedPostId = oldPost.quotedPostId,
            )
            if (!isStillScheduled(oldPost.id)) {
                rollbackCreatedPost(created.post.id)
                throw oldNotScheduledException()
            }
            deleteOldScheduledPost(oldPost.id)
            return created
        } catch (e: CancellationException) {
            throw e
        } finally {
            tempFiles.forEach { runCatching { it.delete() } }
            if (createdWorkDir) {
                runCatching { workDir.deleteRecursively() }
            } else {
                runCatching { workDir.delete() }
            }
        }
    }

    suspend fun prepareReplyUpload(
        postId: String,
        filename: String,
        contentType: String?,
    ): PrepareReplyResponse = authedCall(authManager) { api.prepareReplyUpload(postId, filename, contentType) }

    suspend fun updatePostText(postId: String, text: String): PostResponse =
        authedCall(authManager) { api.updatePost(postId, text) }

    suspend fun deletePost(postId: String) {
        authedCall(authManager) { api.deletePost(postId) }
    }

    suspend fun getBookmarks(cursor: String? = null, limit: Int = 20): SavedPostsPage =
        authedCall(authManager) { api.getBookmarks(cursor = cursor, limit = limit) }

    suspend fun getFreshs(cursor: String? = null, limit: Int = 20): SavedPostsPage =
        authedCall(authManager) { api.getFreshs(cursor = cursor, limit = limit) }

    suspend fun toggleReaction(postId: String, emoji: String): ReactionToggleResponse =
        authedCall(authManager) { api.toggleReaction(postId, emoji) }

    suspend fun votePoll(pollId: String, optionId: String): PollVoteResponse =
        authedCall(authManager) { api.votePoll(pollId, optionId) }
}
