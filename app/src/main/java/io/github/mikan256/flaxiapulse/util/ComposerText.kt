package io.github.mikan256.flaxiapulse.util

/**
 * An active `@mention` or `#hashtag` completion token ending at the cursor.
 * [start] is the index of the marker character and [end] is the cursor position
 * (the exclusive end of [query]).
 */
data class CompletionToken(
    val kind: Char,
    val query: String,
    val start: Int,
    val end: Int,
)

data class CompletionEdit(
    val text: String,
    val cursor: Int,
)

/**
 * Returns the completion token active at [cursor], or null when the cursor is
 * not inside a mention/hashtag token. Token markers must start the text or be
 * preceded by whitespace so email addresses and URL fragments do not trigger
 * completion.
 */
fun activeCompletionToken(text: String, cursor: Int): CompletionToken? {
    val end = cursor.coerceIn(0, text.length)
    var index = end
    while (index > 0 && isCompletionQueryChar(text[index - 1])) {
        index--
    }
    if (index == 0) return null
    val marker = text[index - 1]
    if (marker != '@' && marker != '#') return null
    val start = index - 1
    if (start > 0 && !text[start - 1].isWhitespace()) return null
    val query = text.substring(index, end)
    val validQuery = when (marker) {
        '@' -> query.all(::isMentionQueryChar)
        else -> query.all(::isTagQueryChar)
    }
    if (!validQuery) return null
    return CompletionToken(kind = marker, query = query, start = start, end = end)
}

/**
 * Replaces the span of [token] with [replacement] prefixed by the token marker
 * (unless [replacement] already includes `@` or `#`) and ensures a trailing
 * space when the following text does not already begin with whitespace.
 * Text before [CompletionToken.start] and after [CompletionToken.end] is kept.
 */
fun applyCompletion(
    text: String,
    cursor: Int,
    token: CompletionToken,
    replacement: String,
): CompletionEdit {
    val start = token.start.coerceIn(0, text.length)
    val end = token.end.coerceIn(start, text.length)
    val prefix = text.substring(0, start)
    val suffix = text.substring(end)
    val trimmedReplacement = replacement.trim()
    val completed = if (trimmedReplacement.startsWith("@") || trimmedReplacement.startsWith("#")) {
        trimmedReplacement
    } else {
        "${token.kind}$trimmedReplacement"
    }
    val needsSpace = suffix.isEmpty() || !suffix.first().isWhitespace()
    val insert = if (needsSpace) "$completed " else completed
    val newText = prefix + insert + suffix
    val newCursor = (prefix.length + insert.length).coerceIn(0, newText.length)
    return CompletionEdit(text = newText, cursor = newCursor)
}

private fun isCompletionQueryChar(char: Char): Boolean =
    isTagQueryChar(char) || isMentionQueryChar(char)

private fun isMentionQueryChar(char: Char): Boolean =
    char in 'A'..'Z' || char in 'a'..'z' || char in '0'..'9' || char == '_'

private fun isTagQueryChar(char: Char): Boolean =
    char.isLetterOrDigit() || char == '_' || char == '-'
