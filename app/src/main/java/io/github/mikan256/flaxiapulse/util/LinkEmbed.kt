package io.github.mikan256.flaxiapulse.util

import java.net.URI

/**
 * Video providers that render an inline player inside a link-preview card.
 * Upstream `src/lib/link-preview.ts` only special-cases YouTube; the enum is
 * the extension point for further providers without adding ones upstream
 * does not support.
 */
enum class LinkEmbedProvider(val providerName: String) {
    YOUTUBE("YouTube"),
}

/**
 * A recognized embeddable video link.
 *
 * [embedUrl] is the provider iframe URL loaded by the Android WebView,
 * [canonicalUrl] is the ordinary watch page used for external links and
 * [startSeconds] is an optional playback start position (`t=` / `start=`).
 */
data class LinkEmbedRef(
    val provider: LinkEmbedProvider,
    val videoId: String,
    val startSeconds: Int? = null,
    val embedUrl: String,
    val thumbnailUrl: String,
    val canonicalUrl: String,
)

/**
 * Pure URL/provider parsing for inline link embeds. No Android dependencies so
 * the transforms can be covered by JVM unit tests.
 */
object LinkEmbed {
    const val YOUTUBE_WATCH_BASE = "https://www.youtube.com/watch"
    const val YOUTUBE_EMBED_BASE = "https://www.youtube-nocookie.com/embed"
    const val YOUTUBE_THUMBNAIL_BASE = "https://img.youtube.com/vi"

    // Verbatim port of the upstream getYouTubeId pattern
    // (src/lib/link-preview.ts): the captured group must be at least 11 chars.
    private val YOUTUBE_ID_PATTERN = Regex(
        """^.*(youtu.be/|v/|u/\w/|embed/|shorts/|watch\?v=|&v=)([^#&?]*).*""",
        RegexOption.IGNORE_CASE,
    )
    private val YOUTUBE_ID_TOKEN = Regex("""^[A-Za-z0-9_-]{11}""")
    private val TIMECODE_PART = Regex("""(\d+)\s*([hms])""", RegexOption.IGNORE_CASE)

    /**
     * Parses [url] into an embeddable [LinkEmbedRef], or returns null when the
     * URL is not a supported provider link. Unlike [extractYouTubeId], this
     * validates the host so unrelated pages containing `watch?v=` are not
     * turned into YouTube players.
     */
    fun parse(url: String?): LinkEmbedRef? {
        val value = url?.trim().orEmpty()
        if (value.isEmpty() || !isHttpUrl(value) || !isYouTubeHost(value)) return null
        val videoId = extractYouTubeId(value) ?: return null
        val startSeconds = parseStartSeconds(value)
        return LinkEmbedRef(
            provider = LinkEmbedProvider.YOUTUBE,
            videoId = videoId,
            startSeconds = startSeconds,
            embedUrl = buildEmbedUrl(LinkEmbedProvider.YOUTUBE, videoId, startSeconds),
            thumbnailUrl = youtubeThumbnailUrl(videoId),
            canonicalUrl = canonicalWatchUrl(videoId, startSeconds),
        )
    }

    /**
     * Extracts a YouTube video id with the same permissive pattern as upstream
     * `getYouTubeId`. This does not validate the host; use [parse] for the
     * actual embed decision.
     */
    fun extractYouTubeId(url: String?): String? {
        val value = url?.trim().orEmpty()
        if (value.isEmpty()) return null
        val captured = YOUTUBE_ID_PATTERN.find(value)?.groupValues?.getOrNull(2) ?: return null
        if (captured.length < 11) return null
        return YOUTUBE_ID_TOKEN.find(captured)?.value
    }

    /** True for YouTube / youtu.be / youtube-nocookie hosts (including m./music.). */
    fun isYouTubeUrl(url: String?): Boolean {
        val value = url?.trim().orEmpty()
        return value.isNotEmpty() && isHttpUrl(value) && isYouTubeHost(value)
    }

    /**
     * True for the canonical `youtube.com/watch?v=<id>` form. Short links,
     * Shorts and `/embed/` URLs return false even though they are embeddable.
     */
    fun isCanonicalWatchUrl(url: String?): Boolean {
        val value = url?.trim().orEmpty()
        if (value.isEmpty() || !isHttpUrl(value) || !isYouTubeHost(value)) return false
        val uri = runCatching { URI(value) }.getOrNull() ?: return false
        val path = uri.path?.trimEnd('/')?.lowercase() ?: return false
        if (path != "/watch") return false
        val videoId = parseQueryParams(uri.rawQuery)["v"] ?: return false
        return videoId.length >= 11
    }

    /** Builds the canonical watch page URL, optionally with a start position. */
    fun canonicalWatchUrl(videoId: String, startSeconds: Int? = null): String = buildString {
        append(YOUTUBE_WATCH_BASE)
        append("?v=")
        append(videoId)
        if (startSeconds != null && startSeconds > 0) {
            append("&t=")
            append(startSeconds)
        }
    }

    /**
     * Builds the provider iframe URL. YouTube embeds use the privacy-enhanced
     * `youtube-nocookie.com` host and keep the upstream `autoplay=1&mute=1`
     * parameters; [startSeconds] is appended as `start=`.
     */
    fun buildEmbedUrl(
        provider: LinkEmbedProvider,
        videoId: String,
        startSeconds: Int? = null,
    ): String = when (provider) {
        LinkEmbedProvider.YOUTUBE -> buildString {
            append(YOUTUBE_EMBED_BASE)
            append('/')
            append(videoId)
            append("?autoplay=1&mute=1")
            if (startSeconds != null && startSeconds > 0) {
                append("&start=")
                append(startSeconds)
            }
        }
    }

    /** Upstream fallback thumbnail (`hqdefault.jpg`) used when OG image is absent. */
    fun youtubeThumbnailUrl(videoId: String): String =
        "$YOUTUBE_THUMBNAIL_BASE/$videoId/hqdefault.jpg"

    /**
     * Reads a start position from `start=` (embed convention) or `t=`
     * (watch convention, accepting seconds, `90s` and `1h2m3s`), in either the
     * query string or the URL fragment.
     */
    fun parseStartSeconds(url: String?): Int? {
        val value = url?.trim().orEmpty()
        if (value.isEmpty()) return null
        val uri = runCatching { URI(value) }.getOrNull()
        val query = uri?.rawQuery
            ?: value.substringAfter('?', "").substringBefore('#')
        parseQueryParams(query)["start"]
            ?.toIntOrNull()
            ?.takeIf { it >= 0 }
            ?.let { return it }
        parseTimecode(parseQueryParams(query)["t"])?.let { return it }

        val fragment = uri?.rawFragment ?: value.substringAfter('#', "")
        if (fragment.isNotBlank()) {
            val fragmentParams = parseQueryParams(fragment)
            fragmentParams["start"]
                ?.toIntOrNull()
                ?.takeIf { it >= 0 }
                ?.let { return it }
            parseTimecode(fragmentParams["t"])?.let { return it }
            parseTimecode(fragment)?.let { return it }
        }
        return null
    }

    private fun isYouTubeHost(value: String): Boolean {
        val host = LinkText.hostLabel(value)?.lowercase() ?: return false
        return host == "youtu.be" ||
            host == "youtube.com" ||
            host.endsWith(".youtube.com") ||
            host == "youtube-nocookie.com" ||
            host.endsWith(".youtube-nocookie.com")
    }

    private fun isHttpUrl(value: String): Boolean =
        value.startsWith("http://", ignoreCase = true) ||
            value.startsWith("https://", ignoreCase = true)

    private fun parseQueryParams(query: String?): Map<String, String> {
        if (query.isNullOrBlank()) return emptyMap()
        return query.split('&').mapNotNull { pair ->
            if (pair.isEmpty()) return@mapNotNull null
            val key = pair.substringBefore('=').trim()
            if (key.isEmpty()) return@mapNotNull null
            key to pair.substringAfter('=', "")
        }.toMap()
    }

    private fun parseTimecode(raw: String?): Int? {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty()) return null
        value.toIntOrNull()?.let { return it }
        var total = 0
        var matched = false
        for (match in TIMECODE_PART.findAll(value.lowercase())) {
            val amount = match.groupValues[1].toIntOrNull() ?: continue
            matched = true
            total += when (match.groupValues[2]) {
                "h" -> amount * 3600
                "m" -> amount * 60
                else -> amount
            }
        }
        return if (matched) total else null
    }
}
