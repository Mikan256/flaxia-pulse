package io.github.mikan256.flaxiapulse.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PostTextTest {
    @Test
    fun validationBoundaries() {
        assertFalse(PostText.isValid(""))
        assertFalse(PostText.isValid("   \n\t "))
        assertTrue(PostText.isValid("a"))
        assertTrue(PostText.isValid("a".repeat(200)))
        assertFalse(PostText.isValid("a".repeat(201)))
        assertEquals(0, PostText.charCount(""))
        assertEquals(200, PostText.charCount("a".repeat(200)))
        assertEquals(201, PostText.charCount("a".repeat(201)))
    }

    @Test
    fun surrogatePairsCountAsUtf16Units() {
        val emoji = "😀"
        assertEquals(2, PostText.charCount(emoji))
        val text = emoji.repeat(100)
        assertEquals(200, PostText.charCount(text))
        assertTrue(PostText.isValid(text))
        assertFalse(PostText.isValid(emoji.repeat(101)))
    }

    @Test
    fun hashtagExtraction() {
        val text = "#flaxia #日本語 #テスト_1 #dup #dup #" + "a".repeat(21) + " #ok"
        val tags = PostText.extractHashtags(text)
        assertTrue(tags.contains("flaxia"))
        assertTrue(tags.contains("日本語"))
        assertTrue(tags.contains("テスト_1"))
        assertTrue(tags.contains("ok"))
        assertFalse(tags.contains("dup".repeat(2)))
        assertEquals(1, tags.count { it == "dup" })
        assertFalse(tags.any { it.length > 20 })
        assertEquals(5, tags.size)
    }

    @Test
    fun hashtagExtractionLimit() {
        val text = (1..8).joinToString(" ") { "#tag$it" }
        val tags = PostText.extractHashtags(text)
        assertEquals(listOf("tag1", "tag2", "tag3", "tag4", "tag5"), tags)
    }
}
