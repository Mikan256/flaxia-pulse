package io.github.mikan256.flaxiapulse.util

fun postUrl(postId: String): String = "https://flaxia.app/thread/$postId"

fun arcadeUrl(postId: String): String = "https://flaxia.app/arcade/$postId"

fun generateShareText(text: String, maxLength: Int = 280): String {
    if (maxLength <= 0) return ""
    val cleaned = text.replace(Regex("[\\r\\n]+"), " ").trim()
    if (cleaned.length <= maxLength) return cleaned
    if (maxLength == 1) return "…"
    return cleaned.take(maxLength - 1).trimEnd() + "…"
}
