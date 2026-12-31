package io.github.mikan256.flaxiapulse.util

/**
 * Pure formatting/parsing helpers for timed video comment anchors.
 * Mirrors upstream `shared/media-anchors.ts`.
 */
object MediaAnchorFormat {
    const val MAX_TIME_MS: Long = 3 * 60 * 60 * 1000L
    const val MAX_COMMENT_LENGTH: Int = 100

    const val POSITION_DANMAKU: String = "danmaku"
    const val POSITION_TOP: String = "top"
    const val POSITION_BOTTOM: String = "bottom"

    val POSITIONS: List<String> = listOf(
        POSITION_DANMAKU,
        POSITION_TOP,
        POSITION_BOTTOM,
    )

    const val COLOR_WHITE: String = "white"
    const val COLOR_RED: String = "red"
    const val COLOR_ORANGE: String = "orange"
    const val COLOR_YELLOW: String = "yellow"
    const val COLOR_GREEN: String = "green"
    const val COLOR_BLUE: String = "blue"
    const val COLOR_PURPLE: String = "purple"
    const val COLOR_PINK: String = "pink"
    const val COLOR_GRAY: String = "gray"

    val COLORS: List<String> = listOf(
        COLOR_WHITE,
        COLOR_RED,
        COLOR_ORANGE,
        COLOR_YELLOW,
        COLOR_GREEN,
        COLOR_BLUE,
        COLOR_PURPLE,
        COLOR_PINK,
        COLOR_GRAY,
    )

    private const val SECONDS_PER_MINUTE = 60L
    private const val SECONDS_PER_HOUR = 3600L

    /** `1:03` / `1:02:03`; negative or invalid values render as `0:00`. */
    fun formatMediaTime(timeMs: Long): String {
        if (timeMs < 0L) return "0:00"
        val totalSeconds = timeMs / 1000L
        val seconds = totalSeconds % SECONDS_PER_MINUTE
        val minutes = (totalSeconds / SECONDS_PER_MINUTE) % SECONDS_PER_MINUTE
        val hours = totalSeconds / SECONDS_PER_HOUR
        return if (hours > 0) {
            "$hours:${twoDigits(minutes)}:${twoDigits(seconds)}"
        } else {
            "$minutes:${twoDigits(seconds)}"
        }
    }

    /**
     * Parses `ss`, `m:ss`, or `h:mm:ss` into milliseconds.
     * Rejects malformed, negative, non-integer, or out-of-range (> 3h) input.
     */
    fun parseMediaTime(input: String): Long? {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return null
        val parts = trimmed.split(':')
        if (parts.size !in 1..3) return null
        if (parts.any { part -> part.isEmpty() || part.any { !it.isDigit() } }) return null

        val totalSeconds = when (parts.size) {
            1 -> parts[0].toLongOrNull() ?: return null
            2 -> {
                val minutes = parts[0].toLongOrNull() ?: return null
                val seconds = parts[1].toLongOrNull() ?: return null
                if (seconds !in 0..59L) return null
                if (minutes > MAX_TIME_MS / 60000L) return null
                minutes * SECONDS_PER_MINUTE + seconds
            }
            else -> {
                val hours = parts[0].toLongOrNull() ?: return null
                val minutes = parts[1].toLongOrNull() ?: return null
                val seconds = parts[2].toLongOrNull() ?: return null
                if (minutes !in 0..59L || seconds !in 0..59L) return null
                if (hours > MAX_TIME_MS / 3_600_000L) return null
                hours * SECONDS_PER_HOUR + minutes * SECONDS_PER_MINUTE + seconds
            }
        }
        if (totalSeconds < 0L || totalSeconds > MAX_TIME_MS / 1000L) return null
        return totalSeconds * 1000L
    }

    /** True when a stored media key looks like a video (legacy single-media posts). */
    fun isVideoAttachmentKey(key: String): Boolean {
        if (key.startsWith("video/")) return true
        return VIDEO_EXTENSION_REGEX.containsMatchIn(key)
    }

    private fun twoDigits(value: Long): String = if (value < 10L) "0$value" else value.toString()

    private val VIDEO_EXTENSION_REGEX = Regex("\\.(mp4|webm|mov|m4v)$", RegexOption.IGNORE_CASE)
}
