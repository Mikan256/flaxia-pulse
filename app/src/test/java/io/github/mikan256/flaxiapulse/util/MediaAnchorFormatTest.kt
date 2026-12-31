package io.github.mikan256.flaxiapulse.util

import io.github.mikan256.flaxiapulse.util.MediaAnchorFormat.COLORS
import io.github.mikan256.flaxiapulse.util.MediaAnchorFormat.COLOR_BLUE
import io.github.mikan256.flaxiapulse.util.MediaAnchorFormat.COLOR_GRAY
import io.github.mikan256.flaxiapulse.util.MediaAnchorFormat.COLOR_GREEN
import io.github.mikan256.flaxiapulse.util.MediaAnchorFormat.COLOR_ORANGE
import io.github.mikan256.flaxiapulse.util.MediaAnchorFormat.COLOR_PINK
import io.github.mikan256.flaxiapulse.util.MediaAnchorFormat.COLOR_PURPLE
import io.github.mikan256.flaxiapulse.util.MediaAnchorFormat.COLOR_RED
import io.github.mikan256.flaxiapulse.util.MediaAnchorFormat.COLOR_WHITE
import io.github.mikan256.flaxiapulse.util.MediaAnchorFormat.COLOR_YELLOW
import io.github.mikan256.flaxiapulse.util.MediaAnchorFormat.MAX_COMMENT_LENGTH
import io.github.mikan256.flaxiapulse.util.MediaAnchorFormat.MAX_TIME_MS
import io.github.mikan256.flaxiapulse.util.MediaAnchorFormat.POSITIONS
import io.github.mikan256.flaxiapulse.util.MediaAnchorFormat.POSITION_BOTTOM
import io.github.mikan256.flaxiapulse.util.MediaAnchorFormat.POSITION_DANMAKU
import io.github.mikan256.flaxiapulse.util.MediaAnchorFormat.POSITION_TOP
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaAnchorFormatTest {
    @Test
    fun formatsMediaTime() {
        assertEquals("0:00", MediaAnchorFormat.formatMediaTime(0L))
        assertEquals("0:00", MediaAnchorFormat.formatMediaTime(999L))
        assertEquals("0:01", MediaAnchorFormat.formatMediaTime(1000L))
        assertEquals("0:12", MediaAnchorFormat.formatMediaTime(12_000L))
        assertEquals("0:59", MediaAnchorFormat.formatMediaTime(59_999L))
        assertEquals("1:00", MediaAnchorFormat.formatMediaTime(60_000L))
        assertEquals("1:03", MediaAnchorFormat.formatMediaTime(63_000L))
        assertEquals("59:59", MediaAnchorFormat.formatMediaTime(3_599_999L))
        assertEquals("1:00:00", MediaAnchorFormat.formatMediaTime(3_600_000L))
        assertEquals("3:00:00", MediaAnchorFormat.formatMediaTime(10_800_000L))
        assertEquals("0:00", MediaAnchorFormat.formatMediaTime(-1L))
        assertEquals("0:00", MediaAnchorFormat.formatMediaTime(-63_000L))
    }

    @Test
    fun parsesValidMediaTime() {
        assertEquals(0L, MediaAnchorFormat.parseMediaTime("0"))
        assertEquals(90_000L, MediaAnchorFormat.parseMediaTime("90"))
        assertEquals(83_000L, MediaAnchorFormat.parseMediaTime("1:23"))
        assertEquals(83_000L, MediaAnchorFormat.parseMediaTime("  1:23  "))
        assertEquals(3_723_000L, MediaAnchorFormat.parseMediaTime("1:02:03"))
        assertEquals(59_000L, MediaAnchorFormat.parseMediaTime("0:59"))
        assertEquals(3_600_000L, MediaAnchorFormat.parseMediaTime("60:00"))
        assertEquals(10_799_000L, MediaAnchorFormat.parseMediaTime("2:59:59"))
    }

    @Test
    fun parsesBoundaryMediaTime() {
        assertEquals(MAX_TIME_MS, MediaAnchorFormat.parseMediaTime("10800"))
        assertEquals(MAX_TIME_MS, MediaAnchorFormat.parseMediaTime("180:00"))
        assertEquals(MAX_TIME_MS, MediaAnchorFormat.parseMediaTime("3:00:00"))
        assertNull(MediaAnchorFormat.parseMediaTime("10801"))
        assertNull(MediaAnchorFormat.parseMediaTime("180:01"))
        assertNull(MediaAnchorFormat.parseMediaTime("3:00:01"))
    }

    @Test
    fun rejectsInvalidMediaTime() {
        val invalid = listOf(
            "",
            "   ",
            "abc",
            "1:60",
            "0:60",
            "1:2:3:4",
            "1:00:00:00",
            "-1",
            "-1:00",
            "1.5",
            "::",
            "1::2",
            ":30",
            "30:",
            "23:59:59",
            " 1 : 2 ",
        )
        invalid.forEach { input ->
            assertNull("expected invalid media time: '$input'", MediaAnchorFormat.parseMediaTime(input))
        }
    }

    @Test
    fun detectsVideoAttachmentKeys() {
        assertTrue(MediaAnchorFormat.isVideoAttachmentKey("video/foo.mp4"))
        assertTrue(MediaAnchorFormat.isVideoAttachmentKey("video/foo.bin"))
        assertTrue(MediaAnchorFormat.isVideoAttachmentKey("video/"))
        assertTrue(MediaAnchorFormat.isVideoAttachmentKey("foo.mp4"))
        assertTrue(MediaAnchorFormat.isVideoAttachmentKey("foo.WEBM"))
        assertTrue(MediaAnchorFormat.isVideoAttachmentKey("clips/foo.mov"))
        assertTrue(MediaAnchorFormat.isVideoAttachmentKey("foo.m4v"))

        assertFalse(MediaAnchorFormat.isVideoAttachmentKey("image/foo.png"))
        assertFalse(MediaAnchorFormat.isVideoAttachmentKey("foo.png"))
        assertFalse(MediaAnchorFormat.isVideoAttachmentKey("foo.mp4?x=1"))
        assertFalse(MediaAnchorFormat.isVideoAttachmentKey("foo.mp4 "))
        assertFalse(MediaAnchorFormat.isVideoAttachmentKey("image/foo.mp4.jpg"))
        assertFalse(MediaAnchorFormat.isVideoAttachmentKey(""))
    }

    @Test
    fun exposesUpstreamConstants() {
        assertEquals(10_800_000L, MAX_TIME_MS)
        assertEquals(100, MAX_COMMENT_LENGTH)
        assertEquals(
            listOf(POSITION_DANMAKU, POSITION_TOP, POSITION_BOTTOM),
            POSITIONS,
        )
        assertEquals(listOf("danmaku", "top", "bottom"), POSITIONS)
        assertEquals(
            listOf(
                COLOR_WHITE,
                COLOR_RED,
                COLOR_ORANGE,
                COLOR_YELLOW,
                COLOR_GREEN,
                COLOR_BLUE,
                COLOR_PURPLE,
                COLOR_PINK,
                COLOR_GRAY,
            ),
            COLORS,
        )
        assertEquals(
            listOf("white", "red", "orange", "yellow", "green", "blue", "purple", "pink", "gray"),
            COLORS,
        )
    }
}
