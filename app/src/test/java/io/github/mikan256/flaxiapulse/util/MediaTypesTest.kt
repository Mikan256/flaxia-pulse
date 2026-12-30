package io.github.mikan256.flaxiapulse.util

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

class MediaTypesTest {
    @Test
    fun mapsKnownExtensionsToContentTypes() {
        val expected = mapOf(
            "a/b/photo.png" to "image/png",
            "photo.JPG" to "image/jpeg",
            "photo.jpeg" to "image/jpeg",
            "anim.gif" to "image/gif",
            "pic.webp" to "image/webp",
            "song.mp3" to "audio/mpeg",
            "song.wav" to "audio/wav",
            "song.ogg" to "audio/ogg",
            "song.m4a" to "audio/mp4",
            "song.aac" to "audio/aac",
            "song.flac" to "audio/flac",
            "clip.mp4" to "video/mp4",
            "clip.webm" to "video/webm",
            "clip.mov" to "video/quicktime",
            "doc.pdf" to "application/pdf",
        )
        expected.forEach { (key, type) ->
            assertEquals("content type for $key", type, contentTypeForKey(key))
        }
    }

    @Test
    fun fallsBackForUnknownMissingOrBlankExtensions() {
        assertEquals("application/octet-stream", contentTypeForKey("file.md"))
        assertEquals("application/octet-stream", contentTypeForKey("noextension"))
        assertEquals("application/octet-stream", contentTypeForKey("trailing."))
        assertEquals("application/octet-stream", contentTypeForKey(""))
        assertEquals("application/octet-stream", contentTypeForKey(".png"))
    }

    @Test
    fun ignoresQueryAndFragmentWhenDerivingExtension() {
        assertEquals("image/png", contentTypeForKey("media/a/b.png?width=100#top"))
        assertEquals("png", extensionOf("media/a/b.PNG?width=100"))
        assertEquals("", extensionOf("noext"))
        assertEquals("", extensionOf("../.png"))
    }

    @Test
    fun filenameForKeyReturnsLastPathSegment() {
        assertEquals("photo.png", filenameForKey("uploads/2026/photo.png"))
        assertEquals("photo.png", filenameForKey("uploads/photo.png?x=1#frag"))
        assertEquals("doc.pdf", filenameForKey("doc.pdf"))
    }

    @Test
    fun filenameForKeyUrlDecodesAndSanitizes() {
        assertEquals("画像.png", filenameForKey("media/%E7%94%BB%E5%83%8F.png"))
        assertEquals("secret.png", filenameForKey("media/..%2F..%2Fsecret.png"))
        assertEquals("win.png", filenameForKey("media%5Cwin.png"))
        assertEquals("attachment", filenameForKey(""))
        assertEquals("attachment", filenameForKey("media/"))
        assertEquals("attachment", filenameForKey("media/.."))
        assertEquals("attachment", filenameForKey("media/%2e%2e"))
        assertEquals("attachment", filenameForKey("media/%2e"))
    }

    @Test
    fun sniffsKnownContentTypesFromMagicBytes() {
        assertEquals("image/png", sniff(0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))
        assertEquals("image/jpeg", sniff(0xFF, 0xD8, 0xFF, 0xE0))
        assertEquals("image/gif", sniff(0x47, 0x49, 0x46, 0x38, 0x39, 0x61))
        assertEquals(
            "image/webp",
            sniff(0x52, 0x49, 0x46, 0x46, 0x00, 0x00, 0x00, 0x00, 0x57, 0x45, 0x42, 0x50),
        )
        assertEquals("application/pdf", sniff(0x25, 0x50, 0x44, 0x46, 0x2D))
        assertEquals("audio/mpeg", sniff(0x49, 0x44, 0x33, 0x03))
        assertEquals("audio/mpeg", sniff(0xFF, 0xFB, 0x90, 0x64))
        assertEquals("audio/mpeg", sniff(0xFF, 0xF3, 0x90, 0x64))
        assertEquals(
            "audio/wav",
            sniff(0x52, 0x49, 0x46, 0x46, 0x00, 0x00, 0x00, 0x00, 0x57, 0x41, 0x56, 0x45),
        )
        assertEquals("audio/ogg", sniff(0x4F, 0x67, 0x67, 0x53))
        assertEquals("audio/flac", sniff(0x66, 0x4C, 0x61, 0x43))
        assertEquals(
            "video/mp4",
            sniff(0x00, 0x00, 0x00, 0x18, 0x66, 0x74, 0x79, 0x70, 0x69, 0x73, 0x6F, 0x6D),
        )
        assertEquals("video/webm", sniff(0x1A, 0x45, 0xDF, 0xA3))
    }

    @Test
    fun sniffReturnsNullForUnknownEmptyAndMissingFiles() {
        assertEquals(null, sniff(0x00, 0x01, 0x02, 0x03))
        assertEquals(null, sniff())
        val missing = File(System.getProperty("java.io.tmpdir"), "flaxia-missing-${System.nanoTime()}.bin")
        assertEquals(null, sniffContentType(missing))
    }

    private fun sniff(vararg bytes: Int): String? {
        val file = File.createTempFile("flaxia-sniff", ".bin")
        return try {
            file.writeBytes(ByteArray(bytes.size) { index -> bytes[index].toByte() })
            sniffContentType(file)
        } finally {
            file.delete()
        }
    }
}
