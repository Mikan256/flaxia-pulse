package io.github.mikan256.flaxiapulse.util

import java.net.URI

object LinkText {
    private val URL_START = Regex("https?://", RegexOption.IGNORE_CASE)
    private const val HARD_STOP = "、。，．！？「」『』【】〈〉《》（）：；\"'<>"
    private val HOST_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://(?:[^@/?#]+@)?(\\[[^\\]]+]|[^:/?#\\s]+)")

    /**
     * Extracts the first http(s) URL from [text]. Stops at whitespace, Japanese
     * punctuation, quotes and brackets, while keeping balanced ASCII parentheses.
     */
    fun extractFirstUrl(text: String): String? {
        var offset = 0
        while (offset < text.length) {
            val match = URL_START.find(text, offset) ?: return null
            val start = match.range.first
            val end = findUrlEnd(text, match.range.last + 1)
            val trimmed = text.substring(start, end).trimEnd('.', ',', ';', ':', '!', '?')
            if (trimmed.length > match.value.length) {
                return trimmed
            }
            offset = start + 1
        }
        return null
    }

    /** Returns the URL host without a leading `www.`, or null if it cannot be parsed. */
    fun hostLabel(url: String): String? {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return null
        val host = runCatching { URI(trimmed).host }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?: HOST_REGEX.find(trimmed)?.groupValues?.get(1)?.takeIf { it.isNotBlank() }
            ?: return null
        return if (host.startsWith("www.", ignoreCase = true)) host.drop(4) else host
    }

    private fun findUrlEnd(text: String, fromIndex: Int): Int {
        var depth = 0
        var index = fromIndex
        while (index < text.length) {
            val c = text[index]
            if (c.isWhitespace() || c in HARD_STOP || c == ']' || c == '}') break
            when (c) {
                '(' -> depth++
                ')' -> {
                    if (depth == 0) break
                    depth--
                }
            }
            index++
        }
        return index
    }
}
