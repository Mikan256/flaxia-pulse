package io.github.mikan256.flaxiapulse.util

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class TimeFormatTest {
    private val now: Instant = Instant.parse("2026-06-15T12:00:00Z")
    private val zone = ZoneId.of("UTC")

    private fun format(iso: String): String = TimeFormat.relative(iso, now = now, zone = zone)

    @Test
    fun secondsAndMinutes() {
        assertEquals("たった今", format("2026-06-15T11:59:30Z"))
        assertEquals("たった今", format("2026-06-15T11:59:01Z"))
        assertEquals("1分前", format("2026-06-15T11:59:00Z"))
        assertEquals("1分前", format("2026-06-15T11:58:59Z"))
        assertEquals("5分前", format("2026-06-15T11:55:00Z"))
        assertEquals("59分前", format("2026-06-15T11:00:01Z"))
    }

    @Test
    fun hoursAndDays() {
        assertEquals("1時間前", format("2026-06-15T11:00:00Z"))
        assertEquals("3時間前", format("2026-06-15T09:00:00Z"))
        assertEquals("23時間前", format("2026-06-14T12:00:01Z"))
        assertEquals("1日前", format("2026-06-14T12:00:00Z"))
        assertEquals("6日前", format("2026-06-09T12:00:00Z"))
    }

    @Test
    fun monthDaySameYearAndDifferentYear() {
        assertEquals("6月8日", format("2026-06-08T12:00:00Z"))
        assertEquals("6月5日", format("2026-06-05T00:00:00Z"))
        assertEquals("2025年6月15日", format("2025-06-15T12:00:00Z"))
    }

    @Test
    fun invalidInputReturnsEmpty() {
        assertEquals("", format(""))
        assertEquals("", format("not-a-date"))
        assertEquals("", format("2026-06-15"))
    }
}
