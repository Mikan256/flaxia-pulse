package io.github.mikan256.flaxiapulse.ui.components.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VideoTimelineMathTest {
    @Test
    fun markerFractionsAreClampedSortedAndDistinct() {
        val fractions = VideoTimelineMath.markerFractions(
            timesMs = listOf(30_000L, 0L, 60_000L, 30_000L, 90_000L),
            durationMs = 120_000L,
        )

        assertEquals(listOf(0f, 0.25f, 0.5f, 0.75f), fractions)
    }

    @Test
    fun markerFractionsRequireKnownDuration() {
        assertNull(VideoTimelineMath.markerFraction(1_000L, 0L))
        assertEquals(
            emptyList<Float>(),
            VideoTimelineMath.markerFractions(listOf(1_000L), durationMs = -1L),
        )
    }

    @Test
    fun tapFractionMapsToSeekTime() {
        assertEquals(
            30_000L,
            VideoTimelineMath.seekTimeAtFraction(0.25f, 120_000L),
        )
        assertEquals(
            120_000L,
            VideoTimelineMath.seekTimeAtFraction(2f, 120_000L),
        )
        assertNull(VideoTimelineMath.seekTimeAtFraction(0.5f, 0L))
    }

    @Test
    fun clampSeekTimeUsesDurationWhenKnown() {
        assertEquals(
            120_000L,
            VideoTimelineMath.clampSeekTime(999_999L, 120_000L),
        )
        assertEquals(
            0L,
            VideoTimelineMath.clampSeekTime(-5_000L, 120_000L),
        )
        assertEquals(
            10_800_000L,
            VideoTimelineMath.clampSeekTime(10_800_000L, 0L),
        )
    }

    @Test
    fun nearestMarkerWinsOnlyInsideTouchSlop() {
        val markers = listOf(
            0.1f to 10_000L,
            0.5f to 50_000L,
            0.9f to 90_000L,
        )

        assertEquals(
            50_000L,
            VideoTimelineMath.nearestMarkerTime(
                xPx = 510f,
                widthPx = 1_000f,
                markers = markers,
                touchSlopPx = 24f,
            ),
        )
        assertNull(
            VideoTimelineMath.nearestMarkerTime(
                xPx = 300f,
                widthPx = 1_000f,
                markers = markers,
                touchSlopPx = 24f,
            ),
        )
    }
}
