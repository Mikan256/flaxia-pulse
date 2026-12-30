package io.github.mikan256.flaxiapulse.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

class ScheduledTimeTest {
    private val now: Instant = Instant.parse("2026-12-30T00:00:00Z")

    @Test
    fun acceptsFutureOffsetAndUtcDatetimesAndNormalizesToUtcMillis() {
        assertEquals(
            ScheduledTimeResult.Valid("2026-12-31T00:00:00.000Z"),
            validateScheduledAt("2026-12-31T09:00:00+09:00", now),
        )
        assertEquals(
            ScheduledTimeResult.Valid("2026-12-31T00:00:00.000Z"),
            validateScheduledAt("2026-12-31T00:00:00Z", now),
        )
        assertEquals(
            ScheduledTimeResult.Valid("2026-12-31T00:00:00.000Z"),
            validateScheduledAt("2026-12-31T09:00+09:00", now),
        )
        assertEquals(
            ScheduledTimeResult.Valid("2026-12-31T00:00:00.123Z"),
            validateScheduledAt("2026-12-31T09:00:00.123+09:00", now),
        )
    }

    @Test
    fun rejectsMissingBlankAndMalformedInputs() {
        listOf(
            null,
            "",
            "   ",
            "not-a-date",
            "2026-12-31",
            "2026-12-31T09:00:00",
            "2026-12-31T09:00:00+09",
            "2026-12-31T09:00:00+24:00",
            "2027-02-30T12:00:00Z",
            "2026-13-01T12:00:00Z",
        ).forEach { input ->
            assertTrue(
                "expected invalid for ${input ?: "<null>"}",
                validateScheduledAt(input, now) is ScheduledTimeResult.Invalid,
            )
        }
    }

    @Test
    fun rejectsPastAndEqualNow() {
        assertTrue(validateScheduledAt("2026-12-29T12:00:00Z", now) is ScheduledTimeResult.Invalid)
        assertTrue(validateScheduledAt("2026-12-30T00:00:00Z", now) is ScheduledTimeResult.Invalid)
        assertTrue(validateScheduledAt("2026-12-30T08:59:59+09:00", now) is ScheduledTimeResult.Invalid)
    }

    @Test
    fun allowsUpTo365DaysAhead() {
        assertEquals(
            ScheduledTimeResult.Valid("2027-12-30T00:00:00.000Z"),
            validateScheduledAt("2027-12-30T00:00:00Z", now),
        )
        assertTrue(
            validateScheduledAt("2027-12-30T00:00:01Z", now) is ScheduledTimeResult.Invalid,
        )
    }

    @Test
    fun formatsPickerLocalDateTimeAsOffsetIsoAcceptedByValidator() {
        val iso = formatLocalDateTimeForSchedule(
            LocalDateTime.of(2026, 12, 31, 10, 0),
            ZoneId.of("Asia/Tokyo"),
        )
        assertTrue(iso.startsWith("2026-12-31T10:00"))
        assertTrue(iso.endsWith("+09:00"))
        assertEquals(
            ScheduledTimeResult.Valid("2026-12-31T01:00:00.000Z"),
            validateScheduledAt(iso, now),
        )
    }

    @Test
    fun formatsScheduledTimeInGivenZone() {
        val tokyo = ZoneId.of("Asia/Tokyo")
        assertEquals(
            "2026/12/31 09:00",
            formatScheduledDateTime("2026-12-31T00:00:00.000Z", tokyo),
        )
        assertEquals(
            "2026/12/31 09:00",
            formatScheduledDateTime("2026-12-31T09:00:00+09:00", tokyo),
        )
        assertEquals(
            "not-a-date",
            formatScheduledDateTime("  not-a-date  ", tokyo),
        )
        assertEquals("", formatScheduledDateTime("", tokyo))
    }
}
