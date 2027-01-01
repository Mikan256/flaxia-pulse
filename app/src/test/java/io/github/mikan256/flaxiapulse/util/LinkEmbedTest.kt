package io.github.mikan256.flaxiapulse.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkEmbedTest {
    private val videoId = "dQw4w9WgXcQ"

    @Test
    fun extractsIdFromWatchUrls() {
        assertEquals(
            videoId,
            LinkEmbed.extractYouTubeId("https://www.youtube.com/watch?v=$videoId"),
        )
        assertEquals(
            videoId,
            LinkEmbed.extractYouTubeId("https://youtube.com/watch?v=$videoId&feature=shared"),
        )
        assertEquals(
            videoId,
            LinkEmbed.extractYouTubeId("https://www.youtube.com/watch?feature=shared&v=$videoId&t=10"),
        )
        assertEquals(
            videoId,
            LinkEmbed.extractYouTubeId("http://m.youtube.com/watch?v=$videoId"),
        )
    }

    @Test
    fun extractsIdFromShortShortsAndEmbedUrls() {
        assertEquals(videoId, LinkEmbed.extractYouTubeId("https://youtu.be/$videoId"))
        assertEquals(videoId, LinkEmbed.extractYouTubeId("https://youtu.be/$videoId?t=42"))
        assertEquals(videoId, LinkEmbed.extractYouTubeId("https://www.youtube.com/shorts/$videoId"))
        assertEquals(videoId, LinkEmbed.extractYouTubeId("https://youtube.com/shorts/$videoId?feature=share"))
        assertEquals(videoId, LinkEmbed.extractYouTubeId("https://www.youtube.com/embed/$videoId"))
        assertEquals(videoId, LinkEmbed.extractYouTubeId("https://www.youtube-nocookie.com/embed/$videoId"))
        assertEquals(videoId, LinkEmbed.extractYouTubeId("https://www.youtube.com/v/$videoId?version=3"))
    }

    @Test
    fun extractReturnsNullForMissingOrShortIds() {
        assertNull(LinkEmbed.extractYouTubeId(null))
        assertNull(LinkEmbed.extractYouTubeId(""))
        assertNull(LinkEmbed.extractYouTubeId("   "))
        assertNull(LinkEmbed.extractYouTubeId("https://www.youtube.com/watch?v=short"))
        assertNull(LinkEmbed.extractYouTubeId("https://youtu.be/abc"))
        assertNull(LinkEmbed.extractYouTubeId("https://example.com/page"))
    }

    @Test
    fun extractFollowsUpstreamPermissivePatternOffYouTubeHosts() {
        // Upstream getYouTubeId is host-agnostic; the high-level parse() adds
        // host validation so unrelated pages never become embeds.
        assertEquals(
            videoId,
            LinkEmbed.extractYouTubeId("https://example.com/watch?v=$videoId"),
        )
    }

    @Test
    fun parseBuildsYouTubeRefForWatchUrl() {
        val ref = LinkEmbed.parse("https://www.youtube.com/watch?v=$videoId")
        requireNotNull(ref)
        assertEquals(LinkEmbedProvider.YOUTUBE, ref.provider)
        assertEquals(videoId, ref.videoId)
        assertNull(ref.startSeconds)
        assertEquals(
            "https://www.youtube-nocookie.com/embed/$videoId?autoplay=1&mute=1",
            ref.embedUrl,
        )
        assertEquals(
            "https://img.youtube.com/vi/$videoId/hqdefault.jpg",
            ref.thumbnailUrl,
        )
        assertEquals(
            "https://www.youtube.com/watch?v=$videoId",
            ref.canonicalUrl,
        )
    }

    @Test
    fun parseAcceptsAllYouTubeForms() {
        val urls = listOf(
            "https://www.youtube.com/watch?v=$videoId",
            "https://youtu.be/$videoId",
            "https://www.youtube.com/shorts/$videoId",
            "https://www.youtube.com/embed/$videoId",
            "https://www.youtube-nocookie.com/embed/$videoId",
            "https://m.youtube.com/watch?v=$videoId",
        )
        for (url in urls) {
            val ref = LinkEmbed.parse(url)
            assertEquals("expected embed for $url", videoId, ref?.videoId)
            assertEquals(
                "https://www.youtube-nocookie.com/embed/$videoId?autoplay=1&mute=1",
                ref?.embedUrl,
            )
        }
    }

    @Test
    fun parseRejectsUnsupportedAndNonVideoUrls() {
        assertNull(LinkEmbed.parse(null))
        assertNull(LinkEmbed.parse(""))
        assertNull(LinkEmbed.parse("not a url"))
        assertNull(LinkEmbed.parse("https://vimeo.com/123456789"))
        assertNull(LinkEmbed.parse("https://www.dailymotion.com/video/x123"))
        assertNull(LinkEmbed.parse("https://example.com/watch?v=$videoId"))
        assertNull(LinkEmbed.parse("https://www.youtube.com/"))
        assertNull(LinkEmbed.parse("https://www.youtube.com/feed/trending"))
        assertNull(LinkEmbed.parse("https://youtu.be/abc"))
    }

    @Test
    fun parseRequiresHttpScheme() {
        assertNull(LinkEmbed.parse("javascript:alert(1)"))
        assertNull(LinkEmbed.parse("ftp://youtube.com/watch?v=$videoId"))
    }

    @Test
    fun parsesStartSecondsFromQueryAndFragment() {
        assertEquals(90, LinkEmbed.parseStartSeconds("https://youtu.be/$videoId?t=90"))
        assertEquals(90, LinkEmbed.parseStartSeconds("https://youtu.be/$videoId?t=90s"))
        assertEquals(90, LinkEmbed.parseStartSeconds("https://youtu.be/$videoId?t=1m30s"))
        assertEquals(3723, LinkEmbed.parseStartSeconds("https://www.youtube.com/watch?v=$videoId&t=1h2m3s"))
        assertEquals(42, LinkEmbed.parseStartSeconds("https://www.youtube.com/embed/$videoId?start=42"))
        assertEquals(75, LinkEmbed.parseStartSeconds("https://www.youtube.com/watch?v=$videoId#t=1m15s"))
        assertNull(LinkEmbed.parseStartSeconds("https://www.youtube.com/watch?v=$videoId"))
        assertNull(LinkEmbed.parseStartSeconds(""))
    }

    @Test
    fun parseCarriesStartIntoEmbedAndCanonicalUrls() {
        val ref = LinkEmbed.parse("https://youtu.be/$videoId?t=1m30s")
        requireNotNull(ref)
        assertEquals(90, ref.startSeconds)
        assertEquals(
            "https://www.youtube-nocookie.com/embed/$videoId?autoplay=1&mute=1&start=90",
            ref.embedUrl,
        )
        assertEquals(
            "https://www.youtube.com/watch?v=$videoId&t=90",
            ref.canonicalUrl,
        )
    }

    @Test
    fun buildEmbedUrlAppendsStartOnlyWhenPositive() {
        assertEquals(
            "https://www.youtube-nocookie.com/embed/$videoId?autoplay=1&mute=1",
            LinkEmbed.buildEmbedUrl(LinkEmbedProvider.YOUTUBE, videoId, null),
        )
        assertEquals(
            "https://www.youtube-nocookie.com/embed/$videoId?autoplay=1&mute=1",
            LinkEmbed.buildEmbedUrl(LinkEmbedProvider.YOUTUBE, videoId, 0),
        )
        assertEquals(
            "https://www.youtube-nocookie.com/embed/$videoId?autoplay=1&mute=1&start=12",
            LinkEmbed.buildEmbedUrl(LinkEmbedProvider.YOUTUBE, videoId, 12),
        )
    }

    @Test
    fun canonicalWatchUrlDetection() {
        assertTrue(LinkEmbed.isCanonicalWatchUrl("https://www.youtube.com/watch?v=$videoId"))
        assertTrue(LinkEmbed.isCanonicalWatchUrl("https://youtube.com/watch?v=$videoId"))
        assertTrue(LinkEmbed.isCanonicalWatchUrl("https://m.youtube.com/watch?v=$videoId"))
        assertFalse(LinkEmbed.isCanonicalWatchUrl("https://youtu.be/$videoId"))
        assertFalse(LinkEmbed.isCanonicalWatchUrl("https://www.youtube.com/shorts/$videoId"))
        assertFalse(LinkEmbed.isCanonicalWatchUrl("https://www.youtube.com/embed/$videoId"))
        assertFalse(LinkEmbed.isCanonicalWatchUrl("https://example.com/watch?v=$videoId"))
        assertFalse(LinkEmbed.isCanonicalWatchUrl(null))
    }

    @Test
    fun canonicalWatchUrlBuilder() {
        assertEquals(
            "https://www.youtube.com/watch?v=$videoId",
            LinkEmbed.canonicalWatchUrl(videoId),
        )
        assertEquals(
            "https://www.youtube.com/watch?v=$videoId&t=30",
            LinkEmbed.canonicalWatchUrl(videoId, 30),
        )
    }
}
