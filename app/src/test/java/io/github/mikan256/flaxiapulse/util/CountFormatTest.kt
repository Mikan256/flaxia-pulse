package io.github.mikan256.flaxiapulse.util

import org.junit.Assert.assertEquals
import org.junit.Test

class CountFormatTest {
    @Test
    fun formatsSmallCountsRaw() {
        assertEquals("0", formatCount(0))
        assertEquals("1", formatCount(1))
        assertEquals("999", formatCount(999))
        assertEquals("999", formatCount(999L))
    }

    @Test
    fun formatsThousands() {
        assertEquals("1.0k", formatCount(1_000))
        assertEquals("1.2k", formatCount(1_234))
        assertEquals("1.3k", formatCount(1_250))
        assertEquals("1.3k", formatCount(1_250L))
        assertEquals("999.5k", formatCount(999_499))
    }

    @Test
    fun formatsMillionsAndBillions() {
        assertEquals("1.0M", formatCount(1_000_000))
        assertEquals("1.2M", formatCount(1_234_567))
        assertEquals("1.3M", formatCount(1_250_000))
        assertEquals("999.5M", formatCount(999_499_000))
        assertEquals("1.0B", formatCount(1_000_000_000))
        assertEquals("1.2B", formatCount(1_234_567_890L))
    }

    @Test
    fun clampsNegativeAndHandlesLongMax() {
        assertEquals("0", formatCount(-1))
        assertEquals("0", formatCount(-1_000L))
        assertEquals("9223372036.9B", formatCount(Long.MAX_VALUE))
    }
}
