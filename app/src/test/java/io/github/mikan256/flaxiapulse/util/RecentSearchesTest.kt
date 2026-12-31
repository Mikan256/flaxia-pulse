package io.github.mikan256.flaxiapulse.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecentSearchesTest {
    @Test
    fun encodeAndDecodeRoundTrip() {
        val entries = listOf("flaxia", "日本語 検索", "a\"b")
        val raw = RecentSearchesStore.encodeHistory(entries)
        assertEquals(entries, RecentSearchesStore.decodeHistory(raw))
        assertEquals(raw, RecentSearchesStore.encodeHistory(RecentSearchesStore.decodeHistory(raw)))
    }

    @Test
    fun decodeInvalidOrEmptyReturnsEmptyList() {
        assertTrue(RecentSearchesStore.decodeHistory(null).isEmpty())
        assertTrue(RecentSearchesStore.decodeHistory("").isEmpty())
        assertTrue(RecentSearchesStore.decodeHistory("not json").isEmpty())
        assertTrue(RecentSearchesStore.decodeHistory("{\"a\":1}").isEmpty())
    }

    @Test
    fun updateHistoryTrimsIgnoresBlankAndMovesDuplicatesToFront() {
        val updated = RecentSearchesStore.updateHistory(listOf("one", "two"), "  one  ")
        assertEquals(listOf("one", "two"), updated)

        val appended = RecentSearchesStore.updateHistory(listOf("one", "two"), "three")
        assertEquals(listOf("three", "one", "two"), appended)

        assertEquals(listOf("one"), RecentSearchesStore.updateHistory(listOf("one"), "   "))
    }

    @Test
    fun updateHistoryIsCaseSensitiveAndCapsAtTen() {
        val caseSensitive = RecentSearchesStore.updateHistory(listOf("Flaxia"), "flaxia")
        assertEquals(listOf("flaxia", "Flaxia"), caseSensitive)

        val many = (1..12).map { "q$it" }
        val capped = RecentSearchesStore.updateHistory(many, "new")
        assertEquals(RecentSearchesStore.MAX_ENTRIES, capped.size)
        assertEquals("new", capped.first())
        assertEquals("q9", capped.last())
    }
}
