package io.github.mikan256.flaxiapulse.util

import io.github.mikan256.flaxiapulse.data.api.User
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UploadLimitsTest {
    @Test
    fun plusLimitsAreSelectedForFlaxiaPlusBadge() {
        assertEquals(UploadLimits.PLUS, UploadLimits.forUser(User(badgeType = "flaxia_plus")))
    }

    @Test
    fun freeLimitsAreSelectedForOtherAndMissingUsers() {
        assertEquals(UploadLimits.FREE, UploadLimits.forUser(User(badgeType = "other")))
        assertEquals(UploadLimits.FREE, UploadLimits.forUser(User(badgeType = null)))
        assertEquals(UploadLimits.FREE, UploadLimits.forUser(null))
    }

    @Test
    fun planConstantsMatchServerAuthority() {
        assertEquals(4, UploadLimits.FREE.maxAttachments)
        assertEquals(25L * 1024 * 1024, UploadLimits.FREE.maxFileBytes)
        assertEquals(50L * 1024 * 1024, UploadLimits.FREE.maxTotalBytes)
        assertEquals(32, UploadLimits.PLUS.maxAttachments)
        assertEquals(128L * 1024 * 1024, UploadLimits.PLUS.maxFileBytes)
        assertEquals(256L * 1024 * 1024, UploadLimits.PLUS.maxTotalBytes)
        assertEquals(25L * 1024 * 1024, UploadLimits.CHUNK_THRESHOLD_BYTES)
        assertEquals(16L * 1024 * 1024, UploadLimits.CHUNK_BYTES)
        assertEquals(8, UploadLimits.MAX_CHUNKS)
    }

    @Test
    fun requiresChunkedUploadBoundaries() {
        val mb = 1024L * 1024L
        assertFalse(UploadLimits.FREE.requiresChunkedUpload(25 * mb))
        assertTrue(UploadLimits.FREE.requiresChunkedUpload(25 * mb + 1))
        assertFalse(UploadLimits.PLUS.requiresChunkedUpload(25 * mb))
        assertTrue(UploadLimits.PLUS.requiresChunkedUpload(25 * mb + 1))
    }

    @Test
    fun chunkCountRoundsUpByChunkSize() {
        val mb = 1024L * 1024L
        assertEquals(0, UploadLimits.PLUS.chunkCount(0))
        assertEquals(1, UploadLimits.PLUS.chunkCount(1))
        assertEquals(1, UploadLimits.PLUS.chunkCount(16 * mb))
        assertEquals(2, UploadLimits.PLUS.chunkCount(16 * mb + 1))
        assertEquals(2, UploadLimits.PLUS.chunkCount(25 * mb + 1))
        assertEquals(UploadLimits.MAX_CHUNKS, UploadLimits.PLUS.chunkCount(128 * mb))
        assertEquals(0, UploadLimits.FREE.chunkCount(0))
    }
}
