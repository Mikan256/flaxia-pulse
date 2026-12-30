package io.github.mikan256.flaxiapulse.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LinkTextTest {
    @Test
    fun extractsPlainUrl() {
        assertEquals(
            "https://example.com/page",
            LinkText.extractFirstUrl("Check https://example.com/page now"),
        )
        assertEquals(
            "https://example.com",
            LinkText.extractFirstUrl("https://example.com"),
        )
    }

    @Test
    fun stopsAtJapanesePunctuation() {
        assertEquals(
            "https://example.com/a",
            LinkText.extractFirstUrl("記事 https://example.com/a。次の文"),
        )
        assertEquals(
            "https://example.com/a",
            LinkText.extractFirstUrl("https://example.com/a、続き"),
        )
        assertEquals(
            "https://example.com/a",
            LinkText.extractFirstUrl("（https://example.com/a）"),
        )
        assertEquals(
            "https://example.com/a",
            LinkText.extractFirstUrl("https://example.com/a！？"),
        )
    }

    @Test
    fun trimsTrailingAsciiPunctuation() {
        assertEquals("https://example.com/path", LinkText.extractFirstUrl("See https://example.com/path."))
        assertEquals("https://example.com/path", LinkText.extractFirstUrl("See https://example.com/path,"))
        assertEquals("https://example.com/path", LinkText.extractFirstUrl("https://example.com/path;"))
        assertEquals("https://example.com/path", LinkText.extractFirstUrl("https://example.com/path:"))
        assertEquals("https://example.com/path", LinkText.extractFirstUrl("https://example.com/path!?"))
        assertEquals("https://example.com/path", LinkText.extractFirstUrl("\"https://example.com/path\""))
    }

    @Test
    fun returnsFirstOfMultipleUrls() {
        assertEquals(
            "http://first.example/a",
            LinkText.extractFirstUrl("http://first.example/a https://second.example/b?x=1"),
        )
    }

    @Test
    fun keepsQueryStringsAndPaths() {
        assertEquals(
            "https://example.com/search?q=hello&lang=ja",
            LinkText.extractFirstUrl("https://example.com/search?q=hello&lang=ja"),
        )
        assertEquals(
            "https://example.com/a/b_(c)?x=1",
            LinkText.extractFirstUrl("https://example.com/a/b_(c)?x=1"),
        )
    }

    @Test
    fun balancesAsciiParentheses() {
        assertEquals(
            "https://en.wikipedia.org/wiki/Foo_(bar)",
            LinkText.extractFirstUrl("https://en.wikipedia.org/wiki/Foo_(bar)"),
        )
        assertEquals(
            "https://example.com/foo",
            LinkText.extractFirstUrl("(https://example.com/foo)"),
        )
        assertEquals(
            "https://example.com/foo",
            LinkText.extractFirstUrl("https://example.com/foo)next"),
        )
    }

    @Test
    fun returnsNullWhenNoUrl() {
        assertNull(LinkText.extractFirstUrl(""))
        assertNull(LinkText.extractFirstUrl("no links here"))
        assertNull(LinkText.extractFirstUrl("ftp://example.com/a"))
        assertNull(LinkText.extractFirstUrl("https://"))
    }

    @Test
    fun hostLabelRemovesWwwAndPort() {
        assertEquals("example.com", LinkText.hostLabel("https://www.example.com/path?x=1"))
        assertEquals("sub.example.com", LinkText.hostLabel("https://sub.example.com:8080/x"))
        assertEquals("flaxia.app", LinkText.hostLabel("http://flaxia.app"))
        assertEquals("example.com", LinkText.hostLabel("https://www.example.com path"))
        assertEquals("example.com", LinkText.hostLabel("https://example.com/日本語"))
    }

    @Test
    fun hostLabelReturnsNullForInvalidInput() {
        assertNull(LinkText.hostLabel(""))
        assertNull(LinkText.hostLabel("   "))
        assertNull(LinkText.hostLabel("not a url"))
        assertNull(LinkText.hostLabel("https://"))
    }
}
