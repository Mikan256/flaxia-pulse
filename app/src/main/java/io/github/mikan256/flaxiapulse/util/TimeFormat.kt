package io.github.mikan256.flaxiapulse.util

import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object TimeFormat {
    private val SAME_YEAR_FORMAT = DateTimeFormatter.ofPattern("M月d日")
    private val OTHER_YEAR_FORMAT = DateTimeFormatter.ofPattern("yyyy年M月d日")

    fun relative(
        iso: String,
        now: Instant = Instant.now(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): String {
        val instant = try {
            Instant.parse(iso)
        } catch (_: Exception) {
            return ""
        }
        val seconds = Duration.between(instant, now).seconds
        return when {
            seconds < 60 -> "たった今"
            seconds < 3_600 -> "${seconds / 60}分前"
            seconds < 86_400 -> "${seconds / 3_600}時間前"
            seconds < 7 * 86_400 -> "${seconds / 86_400}日前"
            else -> {
                val date = instant.atZone(zone)
                val currentYear = now.atZone(zone).year
                val formatter = if (date.year == currentYear) SAME_YEAR_FORMAT else OTHER_YEAR_FORMAT
                formatter.format(date)
            }
        }
    }
}
