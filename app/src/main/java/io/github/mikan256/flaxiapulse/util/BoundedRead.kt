package io.github.mikan256.flaxiapulse.util

import java.io.ByteArrayOutputStream
import java.io.InputStream

sealed interface BoundedReadResult {
    class Success(val bytes: ByteArray) : BoundedReadResult
    object TooLarge : BoundedReadResult
}

/**
 * Reads [this] stream up to [maxBytes] bytes without closing it.
 * Reads at most one byte beyond [maxBytes] to detect oversized streams.
 * Throws any underlying IO exception from the stream.
 */
fun InputStream.readBytesBounded(maxBytes: Int): BoundedReadResult {
    require(maxBytes >= 0) { "maxBytes must be non-negative" }
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    var total = 0
    while (true) {
        val remaining = maxBytes - total
        val toRead = minOf(buffer.size, remaining + 1)
        val read = read(buffer, 0, toRead)
        if (read < 0) break
        if (read == 0) continue
        total += read
        if (total > maxBytes) return BoundedReadResult.TooLarge
        out.write(buffer, 0, read)
    }
    return BoundedReadResult.Success(out.toByteArray())
}
