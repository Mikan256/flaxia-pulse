package io.github.mikan256.flaxiapulse.ui.components.video

import kotlin.math.abs

/**
 * Pure mapping helpers for the custom video timeline and its comment markers.
 * Keeping these framework-free makes tap/seek and marker placement unit-testable.
 */
object VideoTimelineMath {
    /** Returns the clamped 0..1 position of [timeMs], or null when duration is unknown. */
    fun markerFraction(timeMs: Long, durationMs: Long): Float? {
        if (timeMs < 0L || durationMs <= 0L) return null
        return (timeMs.toDouble() / durationMs.toDouble())
            .toFloat()
            .coerceIn(0f, 1f)
    }

    /** Distinct, sorted 0..1 marker positions for the supplied comment times. */
    fun markerFractions(timesMs: Collection<Long>, durationMs: Long): List<Float> =
        timesMs.mapNotNull { markerFraction(it, durationMs) }
            .distinct()
            .sorted()

    /** Clamps a seek target to the known media duration. */
    fun clampSeekTime(timeMs: Long, durationMs: Long): Long {
        val safeTime = timeMs.coerceAtLeast(0L)
        return if (durationMs > 0L) safeTime.coerceAtMost(durationMs) else safeTime
    }

    /** Maps a horizontal tap fraction to an absolute media time. */
    fun seekTimeAtFraction(fraction: Float, durationMs: Long): Long? {
        if (durationMs <= 0L || !fraction.isFinite()) return null
        val clamped = fraction.coerceIn(0f, 1f)
        return (clamped * durationMs.toFloat())
            .toLong()
            .coerceIn(0L, durationMs)
    }

    /**
     * Finds a marker close to a tap. Marker pairs are `(fraction, timeMs)` so the
     * caller can retain the original comment time even when fractions are rounded.
     */
    fun nearestMarkerTime(
        xPx: Float,
        widthPx: Float,
        markers: List<Pair<Float, Long>>,
        touchSlopPx: Float,
    ): Long? {
        if (widthPx <= 0f || markers.isEmpty()) return null
        val safeX = xPx.coerceIn(0f, widthPx)
        return markers
            .map { marker ->
                val markerX = marker.first * widthPx
                marker to abs(markerX - safeX)
            }
            .filter { (_, distance) -> distance <= touchSlopPx }
            .minByOrNull { (_, distance) -> distance }
            ?.first
            ?.second
    }
}
