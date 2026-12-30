package io.github.mikan256.flaxiapulse.util

import java.io.File
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

private const val DEFAULT_FILENAME = "attachment"
private const val DEFAULT_CONTENT_TYPE = "application/octet-stream"
private const val SNIFF_BYTES = 16

fun extensionOf(r2Key: String): String {
    val name = filenameForKey(r2Key)
    val dot = name.lastIndexOf('.')
    if (dot <= 0 || dot == name.length - 1) return ""
    return name.substring(dot + 1).lowercase()
}

fun contentTypeForKey(r2Key: String): String = when (extensionOf(r2Key)) {
    "png" -> "image/png"
    "jpg", "jpeg" -> "image/jpeg"
    "gif" -> "image/gif"
    "webp" -> "image/webp"
    "mp3" -> "audio/mpeg"
    "wav" -> "audio/wav"
    "ogg" -> "audio/ogg"
    "m4a" -> "audio/mp4"
    "aac" -> "audio/aac"
    "flac" -> "audio/flac"
    "mp4" -> "video/mp4"
    "webm" -> "video/webm"
    "mov" -> "video/quicktime"
    "pdf" -> "application/pdf"
    else -> DEFAULT_CONTENT_TYPE
}

fun sniffContentType(file: File): String? {
    val bytes = try {
        file.inputStream().use { input ->
            val buffer = ByteArray(SNIFF_BYTES)
            var total = 0
            while (total < buffer.size) {
                val read = input.read(buffer, total, buffer.size - total)
                if (read < 0) break
                total += read
            }
            if (total == 0) ByteArray(0) else buffer.copyOf(total)
        }
    } catch (_: Exception) {
        return null
    }
    return when {
        bytes.startsWithBytes(0x89, 0x50, 0x4E, 0x47) -> "image/png"
        bytes.startsWithBytes(0xFF, 0xD8, 0xFF) -> "image/jpeg"
        bytes.startsWithBytes(0x47, 0x49, 0x46, 0x38) -> "image/gif"
        bytes.startsWithBytes(0x52, 0x49, 0x46, 0x46) && bytes.size >= 12 -> when {
            bytes.matchesAt(8, 0x57, 0x45, 0x42, 0x50) -> "image/webp"
            bytes.matchesAt(8, 0x57, 0x41, 0x56, 0x45) -> "audio/wav"
            else -> null
        }
        bytes.startsWithBytes(0x25, 0x50, 0x44, 0x46) -> "application/pdf"
        bytes.startsWithBytes(0x49, 0x44, 0x33) ||
            (bytes.size >= 2 && (bytes[0].toInt() and 0xFF) == 0xFF &&
                (bytes[1].toInt() and 0xFF) in setOf(0xFB, 0xF3, 0xF2, 0xFE, 0xE3)) -> "audio/mpeg"
        bytes.matchesAt(4, 0x66, 0x74, 0x79, 0x70) -> "video/mp4"
        bytes.startsWithBytes(0x4F, 0x67, 0x67, 0x53) -> "audio/ogg"
        bytes.startsWithBytes(0x66, 0x4C, 0x61, 0x43) -> "audio/flac"
        bytes.startsWithBytes(0x1A, 0x45, 0xDF, 0xA3) -> "video/webm"
        else -> null
    }
}

private fun ByteArray.startsWithBytes(vararg prefix: Int): Boolean = matchesAt(0, *prefix)

private fun ByteArray.matchesAt(offset: Int, vararg expected: Int): Boolean {
    if (offset < 0 || size < offset + expected.size) return false
    for (index in expected.indices) {
        if ((this[offset + index].toInt() and 0xFF) != expected[index]) return false
    }
    return true
}

fun filenameForKey(r2Key: String): String {
    val withoutQuery = r2Key.trim().substringBefore('?').substringBefore('#')
    val rawSegment = withoutQuery.substringAfterLast('/')
    val decoded = runCatching {
        URLDecoder.decode(rawSegment, StandardCharsets.UTF_8.name())
    }.getOrElse { rawSegment }
    val safe = decoded
        .substringAfterLast('/')
        .substringAfterLast('\\')
        .trim()
        .takeIf { it.isNotEmpty() && it != "." && it != ".." }
    return safe ?: DEFAULT_FILENAME
}
