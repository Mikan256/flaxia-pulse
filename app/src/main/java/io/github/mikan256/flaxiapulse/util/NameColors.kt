package io.github.mikan256.flaxiapulse.util

val NAME_COLOR_PALETTE: List<String> = listOf(
    "#ef4444",
    "#f97316",
    "#f59e0b",
    "#84cc16",
    "#22c55e",
    "#10b981",
    "#14b8a6",
    "#06b6d4",
    "#3b82f6",
    "#6366f1",
    "#8b5cf6",
    "#ec4899",
)

fun normalizeNameColor(value: String?): String? {
    val normalized = value?.trim()?.lowercase() ?: return null
    return normalized.takeIf { it in NAME_COLOR_PALETTE }
}
