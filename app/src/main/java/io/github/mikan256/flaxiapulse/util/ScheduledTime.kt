package io.github.mikan256.flaxiapulse.util

import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

const val MAX_SCHEDULE_AHEAD_DAYS = 365L

private const val MAX_SCHEDULE_AHEAD_MS = MAX_SCHEDULE_AHEAD_DAYS * 24L * 60L * 60L * 1000L

private val ISO_DATETIME_RE = Regex(
    """^(\d{4})-(\d{2})-(\d{2})T(\d{2}):(\d{2})(?::(\d{2})(?:\.(\d{1,3}))?)?(Z|([+-])(\d{2}):(\d{2}))$""",
)

private val UTC_MILLIS_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'")
    .withZone(ZoneOffset.UTC)

private val DISPLAY_FORMAT = DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm")

sealed interface ScheduledTimeResult {
    data class Valid(val isoUtc: String) : ScheduledTimeResult
    data class Invalid(val message: String) : ScheduledTimeResult
}

/**
 * Validates an optional scheduled publication instant using the same rules as
 * the Flaxia server: strict ISO 8601 datetime with an explicit timezone offset,
 * valid calendar fields, strictly in the future, and at most 365 days ahead.
 */
fun validateScheduledAt(input: String?, now: Instant = Instant.now()): ScheduledTimeResult {
    if (input.isNullOrBlank()) {
        return ScheduledTimeResult.Invalid("予約日時を指定してください")
    }
    val match = ISO_DATETIME_RE.matchEntire(input)
        ?: return ScheduledTimeResult.Invalid(
            "予約日時の形式が正しくありません（タイムゾーンを含む ISO 8601 形式で入力してください）",
        )

    val year = match.groupValues[1].toInt()
    val month = match.groupValues[2].toInt()
    val day = match.groupValues[3].toInt()
    val hour = match.groupValues[4].toInt()
    val minute = match.groupValues[5].toInt()
    val second = match.groupValues[6].takeIf { it.isNotEmpty() }?.toInt() ?: 0
    val millis = match.groupValues[7].takeIf { it.isNotEmpty() }?.padEnd(3, '0')?.toInt() ?: 0
    val zone = match.groupValues[8]
    val sign = match.groupValues[9]
    val offsetHour = match.groupValues[10].takeIf { it.isNotEmpty() }?.toInt() ?: 0
    val offsetMinute = match.groupValues[11].takeIf { it.isNotEmpty() }?.toInt() ?: 0

    if (
        month < 1 || month > 12 ||
        day < 1 || day > daysInMonth(year, month) ||
        hour > 23 || minute > 59 || second > 59 ||
        offsetHour > 23 || offsetMinute > 59
    ) {
        return ScheduledTimeResult.Invalid("予約日時が正しい日時ではありません")
    }

    val offsetSeconds = if (zone == "Z") {
        0L
    } else {
        val magnitude = offsetHour * 3600L + offsetMinute * 60L
        if (sign == "-") -magnitude else magnitude
    }
    val instant = LocalDateTime.of(year, month, day, hour, minute, second, 0)
        .toInstant(ZoneOffset.UTC)
        .plusMillis(millis.toLong())
        .minusSeconds(offsetSeconds)

    val nowMs = now.toEpochMilli()
    val targetMs = instant.toEpochMilli()
    if (targetMs <= nowMs) {
        return ScheduledTimeResult.Invalid("予約日時は未来の日時を指定してください")
    }
    if (targetMs > nowMs + MAX_SCHEDULE_AHEAD_MS) {
        return ScheduledTimeResult.Invalid("予約日時は1年以内に指定してください")
    }
    return ScheduledTimeResult.Valid(UTC_MILLIS_FORMAT.format(instant))
}

/**
 * Formats a local date/time picked in the composer as an offset ISO 8601
 * string accepted by [validateScheduledAt] and the Flaxia server.
 */
fun formatLocalDateTimeForSchedule(
    dateTime: LocalDateTime,
    zone: ZoneId = ZoneId.systemDefault(),
): String = dateTime.atZone(zone)
    .toOffsetDateTime()
    .format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)

/**
 * Formats a scheduled instant for display in the device timezone.
 * Returns the trimmed input unchanged when it cannot be parsed.
 */
fun formatScheduledDateTime(
    iso: String,
    zone: ZoneId = ZoneId.systemDefault(),
): String {
    val instant = parseInstantOrOffset(iso.trim()) ?: return iso.trim()
    return DISPLAY_FORMAT.format(instant.atZone(zone))
}

private fun parseInstantOrOffset(value: String): Instant? {
    if (value.isEmpty()) return null
    return runCatching { Instant.parse(value) }.getOrNull()
        ?: runCatching { OffsetDateTime.parse(value).toInstant() }.getOrNull()
}

private fun daysInMonth(year: Int, month: Int): Int {
    if (month == 2) {
        val leap = (year % 4 == 0 && year % 100 != 0) || year % 400 == 0
        return if (leap) 29 else 28
    }
    return if (month == 4 || month == 6 || month == 9 || month == 11) 30 else 31
}
