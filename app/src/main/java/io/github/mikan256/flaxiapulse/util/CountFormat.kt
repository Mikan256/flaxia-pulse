package io.github.mikan256.flaxiapulse.util

import java.math.BigDecimal
import java.math.RoundingMode

fun formatCount(count: Long): String {
    if (count < 0L) return "0"
    return when {
        count < 1_000L -> count.toString()
        count < 1_000_000L -> formatScaled(count, 1_000L, "k")
        count < 1_000_000_000L -> formatScaled(count, 1_000_000L, "M")
        else -> formatScaled(count, 1_000_000_000L, "B")
    }
}

fun formatCount(count: Int): String = formatCount(count.toLong())

private fun formatScaled(count: Long, divisor: Long, suffix: String): String =
    BigDecimal.valueOf(count)
        .divide(BigDecimal.valueOf(divisor), 1, RoundingMode.HALF_UP)
        .toPlainString() + suffix
