package io.github.mikan256.flaxiapulse.data.repository

import io.github.mikan256.flaxiapulse.data.api.ApiException
import io.github.mikan256.flaxiapulse.util.UploadLimits
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaUploaderTest {
    private data class SingleCall(val url: String, val bytes: ByteArray, val contentType: String)
    private data class PartCall(
        val url: String,
        val uploadId: String,
        val part: Int,
        val parts: Int,
        val size: Int,
        val contentType: String,
    )

    private data class FinalizeCall(val url: String, val uploadId: String, val parts: Int)

    private class RepeatingInputStream(
        private var remaining: Long,
        private val value: Byte = 7,
    ) : InputStream() {
        override fun read(): Int {
            if (remaining <= 0L) return -1
            remaining--
            return value.toInt() and 0xFF
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (remaining <= 0L) return -1
            if (len == 0) return 0
            val count = minOf(len.toLong(), remaining).toInt()
            b.fill(value, off, off + count)
            remaining -= count
            return count
        }
    }

    private class RecordingUploader {
        val singles = mutableListOf<SingleCall>()
        val parts = mutableListOf<PartCall>()
        val finalizes = mutableListOf<FinalizeCall>()

        val uploader = MediaUploader(
            uploadSingle = { url, bytes, contentType ->
                singles += SingleCall(url, bytes, contentType)
            },
            uploadPart = { url, uploadId, part, parts, bytes, contentType ->
                this.parts += PartCall(url, uploadId, part, parts, bytes.size, contentType)
            },
            finalizeUpload = { url, uploadId, parts ->
                finalizes += FinalizeCall(url, uploadId, parts)
            },
        )
    }

    @Test
    fun smallDeclaredUploadUsesSinglePut() = runTest {
        val bytes = ByteArray(1024) { it.toByte() }
        val recorder = RecordingUploader()
        recorder.uploader.upload(
            uploadUrl = "https://flaxia.app/api/upload/key",
            contentType = "image/png",
            declaredSize = bytes.size.toLong(),
            maxFileBytes = UploadLimits.FREE.maxFileBytes,
            openInput = { ByteArrayInputStream(bytes) },
        )
        assertEquals(1, recorder.singles.size)
        val call = recorder.singles.single()
        assertEquals("https://flaxia.app/api/upload/key", call.url)
        assertEquals("image/png", call.contentType)
        assertArrayEquals(bytes, call.bytes)
        assertTrue(recorder.parts.isEmpty())
        assertTrue(recorder.finalizes.isEmpty())
    }

    @Test
    fun undeclaredSmallUploadUsesSinglePut() = runTest {
        val bytes = ByteArray(64) { it.toByte() }
        val recorder = RecordingUploader()
        recorder.uploader.upload(
            uploadUrl = "https://flaxia.app/api/upload/key",
            contentType = "application/pdf",
            declaredSize = null,
            maxFileBytes = UploadLimits.FREE.maxFileBytes,
            openInput = { ByteArrayInputStream(bytes) },
        )
        assertEquals(1, recorder.singles.size)
        assertArrayEquals(bytes, recorder.singles.single().bytes)
        assertEquals("application/pdf", recorder.singles.single().contentType)
        assertTrue(recorder.parts.isEmpty())
        assertTrue(recorder.finalizes.isEmpty())
    }

    @Test
    fun singleUploadRetriesOnIoFailureThenSucceeds() = runTest {
        val bytes = byteArrayOf(1, 2, 3)
        var attempts = 0
        var finalizes = 0
        val uploader = MediaUploader(
            uploadSingle = { _, _, _ ->
                attempts++
                if (attempts == 1) throw IOException("flaky")
            },
            uploadPart = { _, _, _, _, _, _ -> throw AssertionError("unexpected part") },
            finalizeUpload = { _, _, _ -> finalizes++ },
        )
        uploader.upload(
            uploadUrl = "https://flaxia.app/api/upload/key",
            contentType = "image/jpeg",
            declaredSize = bytes.size.toLong(),
            maxFileBytes = UploadLimits.FREE.maxFileBytes,
            openInput = { ByteArrayInputStream(bytes) },
        )
        assertEquals(2, attempts)
        assertEquals(0, finalizes)
    }

    @Test
    fun declaredOverThresholdForPlusUsesChunkedUpload() = runTest {
        val size = UploadLimits.CHUNK_THRESHOLD_BYTES + 1L
        val recorder = RecordingUploader()
        recorder.uploader.upload(
            uploadUrl = "https://flaxia.app/api/upload/key?sig=abc",
            contentType = "video/mp4",
            declaredSize = size,
            maxFileBytes = UploadLimits.PLUS.maxFileBytes,
            openInput = { RepeatingInputStream(size, 5) },
        )
        assertTrue(recorder.singles.isEmpty())
        assertEquals(2, recorder.parts.size)
        assertEquals(listOf(1, 2), recorder.parts.map { it.part })
        assertEquals(listOf(2, 2), recorder.parts.map { it.parts })
        assertEquals(
            listOf(16 * 1024 * 1024, 9 * 1024 * 1024 + 1),
            recorder.parts.map { it.size },
        )
        assertEquals("https://flaxia.app/api/upload/key?sig=abc", recorder.parts[0].url)
        assertEquals("video/mp4", recorder.parts[0].contentType)
        assertTrue(recorder.parts[0].uploadId.isNotBlank())
        assertEquals(recorder.parts[0].uploadId, recorder.parts[1].uploadId)
        assertEquals(1, recorder.finalizes.size)
        val finalized = recorder.finalizes.single()
        assertEquals("https://flaxia.app/api/upload/key?sig=abc", finalized.url)
        assertEquals(recorder.parts[0].uploadId, finalized.uploadId)
        assertEquals(2, finalized.parts)
    }

    @Test
    fun declaredSizeOverPlanLimitThrowsWithoutOpeningOrUploading() = runTest {
        var opened = false
        var singleCalls = 0
        var partCalls = 0
        val uploader = MediaUploader(
            uploadSingle = { _, _, _ -> singleCalls++ },
            uploadPart = { _, _, _, _, _, _ -> partCalls++ },
            finalizeUpload = { _, _, _ -> throw AssertionError("unexpected finalize") },
        )
        val error = runCatching {
            uploader.upload(
                uploadUrl = "https://flaxia.app/api/upload/key",
                contentType = "image/jpeg",
                declaredSize = UploadLimits.FREE.maxFileBytes + 1,
                maxFileBytes = UploadLimits.FREE.maxFileBytes,
                openInput = {
                    opened = true
                    null
                },
            )
        }.exceptionOrNull()
        assertTrue(error is UploadTooLargeException)
        assertEquals(UploadLimits.FREE.maxFileBytes, (error as UploadTooLargeException).maxBytes)
        assertFalse(opened)
        assertEquals(0, singleCalls)
        assertEquals(0, partCalls)
    }

    @Test
    fun chunkPartRetriesOnServerErrorThenSucceeds() = runTest {
        val size = UploadLimits.CHUNK_THRESHOLD_BYTES + 1L
        val partAttempts = mutableListOf<Int>()
        var finalizes = 0
        val uploader = MediaUploader(
            uploadSingle = { _, _, _ -> throw AssertionError("unexpected single") },
            uploadPart = { _, _, part, _, _, _ ->
                partAttempts += part
                if (partAttempts.count { it == part } == 1) {
                    throw ApiException(503, "unavailable")
                }
            },
            finalizeUpload = { _, _, _ -> finalizes++ },
        )
        uploader.upload(
            uploadUrl = "https://flaxia.app/api/upload/key",
            contentType = "video/mp4",
            declaredSize = size,
            maxFileBytes = UploadLimits.PLUS.maxFileBytes,
            openInput = { RepeatingInputStream(size) },
        )
        assertEquals(listOf(1, 1, 2, 2), partAttempts)
        assertEquals(1, finalizes)
    }

    @Test
    fun chunkPartClientErrorPropagatesWithoutRetry() = runTest {
        val size = UploadLimits.CHUNK_THRESHOLD_BYTES + 1L
        var partAttempts = 0
        var finalizes = 0
        val uploader = MediaUploader(
            uploadSingle = { _, _, _ -> throw AssertionError("unexpected single") },
            uploadPart = { _, _, _, _, _, _ ->
                partAttempts++
                throw ApiException(413, "payload_too_large")
            },
            finalizeUpload = { _, _, _ -> finalizes++ },
        )
        val error = runCatching {
            uploader.upload(
                uploadUrl = "https://flaxia.app/api/upload/key",
                contentType = "video/mp4",
                declaredSize = size,
                maxFileBytes = UploadLimits.PLUS.maxFileBytes,
                openInput = { RepeatingInputStream(size) },
            )
        }.exceptionOrNull()
        assertTrue(error is ApiException)
        assertEquals(413, (error as ApiException).status)
        assertEquals(1, partAttempts)
        assertEquals(0, finalizes)
    }

    @Test
    fun missingStreamThrowsUploadReadException() = runTest {
        val recorder = RecordingUploader()
        val error = runCatching {
            recorder.uploader.upload(
                uploadUrl = "https://flaxia.app/api/upload/key",
                contentType = "image/png",
                declaredSize = 10,
                maxFileBytes = UploadLimits.FREE.maxFileBytes,
                openInput = { null },
            )
        }.exceptionOrNull()
        assertTrue(error is UploadReadException)
        assertTrue(recorder.singles.isEmpty())
        assertTrue(recorder.parts.isEmpty())
    }

    @Test
    fun readErrorThrowsUploadReadException() = runTest {
        val recorder = RecordingUploader()
        val error = runCatching {
            recorder.uploader.upload(
                uploadUrl = "https://flaxia.app/api/upload/key",
                contentType = "image/png",
                declaredSize = null,
                maxFileBytes = UploadLimits.FREE.maxFileBytes,
                openInput = {
                    object : InputStream() {
                        override fun read(): Int = throw IOException("boom")
                    }
                },
            )
        }.exceptionOrNull()
        assertTrue(error is UploadReadException)
        assertTrue(recorder.singles.isEmpty())
    }

    @Test
    fun chunkedEarlyEofThrowsUploadReadException() = runTest {
        val size = UploadLimits.CHUNK_THRESHOLD_BYTES + 1L
        val recorder = RecordingUploader()
        val error = runCatching {
            recorder.uploader.upload(
                uploadUrl = "https://flaxia.app/api/upload/key",
                contentType = "video/mp4",
                declaredSize = size,
                maxFileBytes = UploadLimits.PLUS.maxFileBytes,
                openInput = { RepeatingInputStream(1024) },
            )
        }.exceptionOrNull()
        assertTrue(error is UploadReadException)
        assertTrue(recorder.parts.isEmpty())
        assertTrue(recorder.finalizes.isEmpty())
    }

    @Test
    fun oversizedUndeclaredUploadForFreeUserThrowsUploadTooLarge() = runTest {
        val size = UploadLimits.CHUNK_THRESHOLD_BYTES + 1L
        val recorder = RecordingUploader()
        val error = runCatching {
            recorder.uploader.upload(
                uploadUrl = "https://flaxia.app/api/upload/key",
                contentType = "image/png",
                declaredSize = null,
                maxFileBytes = UploadLimits.FREE.maxFileBytes,
                openInput = { RepeatingInputStream(size) },
            )
        }.exceptionOrNull()
        assertTrue(error is UploadTooLargeException)
        assertEquals(UploadLimits.FREE.maxFileBytes, (error as UploadTooLargeException).maxBytes)
        assertTrue(recorder.singles.isEmpty())
        assertTrue(recorder.parts.isEmpty())
    }

    @Test
    fun undeclaredOversizedUploadForPlusUserCountsAndUsesChunks() = runTest {
        val size = UploadLimits.CHUNK_THRESHOLD_BYTES + 1L
        val recorder = RecordingUploader()
        var openCount = 0
        recorder.uploader.upload(
            uploadUrl = "https://flaxia.app/api/upload/key",
            contentType = "video/mp4",
            declaredSize = null,
            maxFileBytes = UploadLimits.PLUS.maxFileBytes,
            openInput = {
                openCount++
                RepeatingInputStream(size)
            },
        )
        assertTrue(recorder.singles.isEmpty())
        assertEquals(2, recorder.parts.size)
        assertEquals(listOf(1, 2), recorder.parts.map { it.part })
        assertEquals(1, recorder.finalizes.size)
        assertEquals(3, openCount)
    }
}
