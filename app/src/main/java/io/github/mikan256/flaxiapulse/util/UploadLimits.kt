package io.github.mikan256.flaxiapulse.util

import io.github.mikan256.flaxiapulse.data.api.User

data class UploadLimits(
    val maxAttachments: Int,
    val maxFileBytes: Long,
    val maxTotalBytes: Long,
) {
    fun requiresChunkedUpload(sizeBytes: Long): Boolean = sizeBytes > CHUNK_THRESHOLD_BYTES

    fun chunkCount(sizeBytes: Long): Int {
        if (sizeBytes <= 0L) return 0
        val count = (sizeBytes + CHUNK_BYTES - 1L) / CHUNK_BYTES
        return if (count > Int.MAX_VALUE) Int.MAX_VALUE else count.toInt()
    }

    companion object {
        const val CHUNK_THRESHOLD_BYTES = 25L * 1024 * 1024
        const val CHUNK_BYTES = 16L * 1024 * 1024
        const val MAX_CHUNKS = 8
        private const val MB = 1024L * 1024L
        val FREE = UploadLimits(maxAttachments = 4, maxFileBytes = 25 * MB, maxTotalBytes = 50 * MB)
        val PLUS = UploadLimits(maxAttachments = 32, maxFileBytes = 128 * MB, maxTotalBytes = 256 * MB)

        fun forUser(user: User?): UploadLimits =
            if (user?.badgeType == "flaxia_plus") PLUS else FREE
    }
}
