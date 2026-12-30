package io.github.mikan256.flaxiapulse.util

import io.github.mikan256.flaxiapulse.data.api.Attachment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MediaUrlsTest {
    @Test
    fun avatarUrls() {
        assertEquals("https://flaxia.app/api/images/avatar/1.png", MediaUrls.avatarUrl("avatar/1.png"))
        assertEquals("https://flaxia.app/api/images/default-avatar", MediaUrls.avatarUrl(null))
        assertEquals("https://flaxia.app/api/images/default-avatar", MediaUrls.avatarUrl(""))
        assertEquals("https://flaxia.app/api/images/default-avatar", MediaUrls.avatarUrl("   "))
    }

    @Test
    fun attachmentKinds() {
        assertEquals(
            "https://flaxia.app/api/images/img/1.png",
            MediaUrls.attachmentUrl(Attachment(r2Key = "img/1.png", kind = "image")),
        )
        assertEquals(
            "https://flaxia.app/api/audio/aud/1.mp3",
            MediaUrls.attachmentUrl(Attachment(r2Key = "aud/1.mp3", kind = "audio")),
        )
        assertEquals(
            "https://flaxia.app/api/video/vid/1.mp4",
            MediaUrls.attachmentUrl(Attachment(r2Key = "vid/1.mp4", kind = "video")),
        )
        assertEquals(
            "https://flaxia.app/api/documents/doc/1.pdf",
            MediaUrls.attachmentUrl(Attachment(r2Key = "doc/1.pdf", kind = "document")),
        )
        assertNull(MediaUrls.attachmentUrl(Attachment(r2Key = "", kind = "image")))
        assertNull(MediaUrls.attachmentUrl(Attachment(r2Key = "x", kind = "unknown")))
    }

    @Test
    fun legacyGifAndHeader() {
        assertEquals("https://flaxia.app/api/images/legacy/1.gif", MediaUrls.legacyGifUrl("legacy/1.gif"))
        assertNull(MediaUrls.legacyGifUrl(""))
        assertEquals("https://flaxia.app/api/images/header/1.png", MediaUrls.headerUrl("header/1.png"))
        assertNull(MediaUrls.headerUrl(null))
    }
}
