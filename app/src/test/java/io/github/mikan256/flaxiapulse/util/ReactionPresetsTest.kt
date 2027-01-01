package io.github.mikan256.flaxiapulse.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReactionPresetsTest {
    @Test
    fun matchesUpstreamEmojiDataOrder() {
        val emojis = ReactionPresets.EMOJIS

        assertEquals(1923, emojis.size)
        assertEquals(
            listOf("😀", "😃", "😄", "😁", "😆", "😅", "🤣", "😂", "🙂", "🙃"),
            emojis.take(10),
        )
        assertEquals(emojis.size, emojis.distinct().size)
    }

    @Test
    fun includesTheReactionsUsedByTheAndroidPicker() {
        val upstreamForms = listOf(
            "👍️",
            "❤️",
            "😂",
            "🎉",
            "🔥",
            "👀",
            "😮",
            "😢",
            "🙏",
            "✨️",
            "💯",
            "🍀",
            "👏",
            "🤔",
            "😊",
            "🥰",
        )

        assertTrue(ReactionPresets.EMOJIS.containsAll(upstreamForms))
    }
}
