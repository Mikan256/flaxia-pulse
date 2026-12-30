package io.github.mikan256.flaxiapulse.util

object PostText {
    const val MAX_LENGTH = 200
    const val MAX_HASHTAGS = 5
    const val MAX_HASHTAG_LENGTH = 20

    val HASHTAG_REGEX = Regex("#([A-Za-z0-9_\\p{Script=Hiragana}\\p{Script=Katakana}\\p{Script=Han}ー]+)")

    fun charCount(text: String): Int = text.length

    fun isValid(text: String): Boolean = text.isNotBlank() && text.length <= MAX_LENGTH

    fun validationError(text: String): String? = when {
        text.isBlank() -> "テキストを入力してください"
        text.length > MAX_LENGTH -> "${MAX_LENGTH}文字以内で入力してください"
        else -> null
    }

    fun extractHashtags(text: String): List<String> =
        HASHTAG_REGEX.findAll(text)
            .map { it.groupValues[1] }
            .filter { it.length <= MAX_HASHTAG_LENGTH }
            .distinct()
            .take(MAX_HASHTAGS)
            .toList()
}
