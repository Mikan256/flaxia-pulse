package io.github.mikan256.flaxiapulse.data.repository

import io.github.mikan256.flaxiapulse.data.api.ApiException
import io.github.mikan256.flaxiapulse.util.BoundedReadResult
import io.github.mikan256.flaxiapulse.util.UploadLimits
import io.github.mikan256.flaxiapulse.util.readBytesBounded
import java.io.IOException
import java.io.InputStream
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

class UploadTooLargeException(val maxBytes: Long) : Exception("Upload exceeds plan limit")
class UploadReadException(message: String? = null, cause: Throwable? = null) : Exception(message, cause)

class MediaUploader(
    private val uploadSingle: suspend (uploadUrl: String, bytes: ByteArray, contentType: String) -> Unit,
    private val uploadPart: suspend (uploadUrl: String, uploadId: String, part: Int, parts: Int, bytes: ByteArray, contentType: String) -> Unit,
    private val finalizeUpload: suspend (uploadUrl: String, uploadId: String, parts: Int) -> Unit,
) {
    constructor(postRepository: PostRepository) : this(
        uploadSingle = { url, bytes, type -> postRepository.uploadBinary(url, bytes, type) },
        uploadPart = { url, id, part, parts, bytes, type ->
            postRepository.uploadPart(url, id, part, parts, bytes, type)
        },
        finalizeUpload = { url, id, parts -> postRepository.finalizeChunkedUpload(url, id, parts) },
    )

    suspend fun upload(
        uploadUrl: String,
        contentType: String,
        declaredSize: Long?,
        maxFileBytes: Long,
        openInput: () -> InputStream?,
    ) {
        if (declaredSize != null && declaredSize > maxFileBytes) {
            throw UploadTooLargeException(maxFileBytes)
        }
        if (declaredSize != null && declaredSize > UploadLimits.CHUNK_THRESHOLD_BYTES) {
            uploadChunked(uploadUrl, contentType, declaredSize, maxFileBytes, openInput)
            return
        }

        val stream = openStream(openInput)
        val result = try {
            stream.use { it.readBytesBounded(UploadLimits.CHUNK_THRESHOLD_BYTES.toInt()) }
        } catch (e: IOException) {
            throw UploadReadException("Failed to read upload stream", e)
        }
        when (result) {
            is BoundedReadResult.Success -> {
                val bytes = result.bytes
                if (bytes.size.toLong() > maxFileBytes) {
                    throw UploadTooLargeException(maxFileBytes)
                }
                retryUpload { uploadSingle(uploadUrl, bytes, contentType) }
            }

            BoundedReadResult.TooLarge -> {
                if (maxFileBytes <= UploadLimits.CHUNK_THRESHOLD_BYTES) {
                    throw UploadTooLargeException(maxFileBytes)
                }
                val totalSize = countBytes(openInput, maxFileBytes)
                uploadChunked(uploadUrl, contentType, totalSize, maxFileBytes, openInput)
            }
        }
    }

    private suspend fun uploadChunked(
        uploadUrl: String,
        contentType: String,
        sizeBytes: Long,
        maxFileBytes: Long,
        openInput: () -> InputStream?,
    ) {
        if (sizeBytes > maxFileBytes) {
            throw UploadTooLargeException(maxFileBytes)
        }
        val parts = chunkCount(sizeBytes)
        if (parts <= 0) {
            throw UploadReadException("Upload stream is empty")
        }
        if (parts > UploadLimits.MAX_CHUNKS) {
            throw UploadTooLargeException(maxFileBytes)
        }
        val uploadId = UUID.randomUUID().toString()

        val stream = openStream(openInput)
        stream.use { input ->
            var remaining = sizeBytes
            for (part in 1..parts) {
                val partSize = minOf(UploadLimits.CHUNK_BYTES, remaining).toInt()
                val chunk = ByteArray(partSize)
                readFully(input, chunk)
                remaining -= partSize
                retryUpload {
                    uploadPart(uploadUrl, uploadId, part, parts, chunk, contentType)
                }
            }
            val extra = try {
                input.read()
            } catch (e: IOException) {
                throw UploadReadException("Failed to read upload stream", e)
            }
            if (extra >= 0) {
                throw UploadReadException("Upload stream exceeds declared size")
            }
        }
        retryUpload { finalizeUpload(uploadUrl, uploadId, parts) }
    }

    private fun countBytes(openInput: () -> InputStream?, maxBytes: Long): Long {
        val stream = openStream(openInput)
        return stream.use { input ->
            val buffer = ByteArray(COUNT_BUFFER_BYTES)
            var total = 0L
            try {
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    if (read == 0) continue
                    total += read
                    if (total > maxBytes) {
                        throw UploadTooLargeException(maxBytes)
                    }
                }
            } catch (e: IOException) {
                throw UploadReadException("Failed to read upload stream", e)
            }
            total
        }
    }

    private fun openStream(openInput: () -> InputStream?): InputStream {
        val stream = try {
            openInput()
        } catch (e: IOException) {
            throw UploadReadException("Failed to open upload stream", e)
        }
        return stream ?: throw UploadReadException("Upload stream is unavailable")
    }

    private fun readFully(input: InputStream, buffer: ByteArray) {
        var offset = 0
        try {
            while (offset < buffer.size) {
                val read = input.read(buffer, offset, buffer.size - offset)
                if (read < 0) {
                    throw UploadReadException("Unexpected end of upload stream")
                }
                if (read == 0) continue
                offset += read
            }
        } catch (e: UploadReadException) {
            throw e
        } catch (e: IOException) {
            throw UploadReadException("Failed to read upload stream", e)
        }
    }

    private suspend fun retryUpload(block: suspend () -> Unit) {
        var attempt = 1
        while (true) {
            try {
                block()
                return
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                if (attempt >= MAX_UPLOAD_ATTEMPTS) throw e
                delay(RETRY_DELAY_MS * attempt)
                attempt++
            } catch (e: ApiException) {
                if (e.status < 500 || attempt >= MAX_UPLOAD_ATTEMPTS) throw e
                delay(RETRY_DELAY_MS * attempt)
                attempt++
            }
        }
    }

    private fun chunkCount(sizeBytes: Long): Int {
        if (sizeBytes <= 0L) return 0
        val count = (sizeBytes + UploadLimits.CHUNK_BYTES - 1L) / UploadLimits.CHUNK_BYTES
        return if (count > Int.MAX_VALUE) Int.MAX_VALUE else count.toInt()
    }

    companion object {
        private const val MAX_UPLOAD_ATTEMPTS = 3
        private const val RETRY_DELAY_MS = 300L
        private const val COUNT_BUFFER_BYTES = 64 * 1024
    }
}
