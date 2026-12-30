package io.github.mikan256.flaxiapulse.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MediaUrlsResolveTest {
    @Test
    fun resolvesRelativeAndAbsoluteUrls() {
        assertEquals(
            "https://flaxia.app/api/images/stamp/u1/x.png",
            MediaUrls.resolveUrl("/api/images/stamp/u1/x.png"),
        )
        assertEquals(
            "https://flaxia.app/api/images/stamp/u1/x.png",
            MediaUrls.resolveUrl("api/images/stamp/u1/x.png"),
        )
        assertEquals(
            "https://flaxia.app/api/images/stamp/u1/x.png",
            MediaUrls.resolveUrl(" /api/images/stamp/u1/x.png "),
        )
        assertEquals("https://cdn.example/a.png", MediaUrls.resolveUrl("https://cdn.example/a.png"))
        assertEquals("http://cdn.example/a.png", MediaUrls.resolveUrl("http://cdn.example/a.png"))
        assertEquals("https://cdn.example/a.png", MediaUrls.resolveUrl("//cdn.example/a.png"))
    }

    @Test
    fun blankInputsResolveToNull() {
        assertNull(MediaUrls.resolveUrl(null))
        assertNull(MediaUrls.resolveUrl(""))
        assertNull(MediaUrls.resolveUrl("   "))
    }
}
