package io.github.mikan256.flaxiapulse.util

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream

class BoundedReadTest {
    @Test
    fun readsWithinLimit() {
        val bytes = byteArrayOf(1, 2, 3, 4)
        val result = ByteArrayInputStream(bytes).readBytesBounded(4)
        assertTrue(result is BoundedReadResult.Success)
        assertArrayEquals(bytes, (result as BoundedReadResult.Success).bytes)
    }

    @Test
    fun readsEmptyStream() {
        val result = ByteArrayInputStream(ByteArray(0)).readBytesBounded(4)
        assertTrue(result is BoundedReadResult.Success)
        assertTrue((result as BoundedReadResult.Success).bytes.isEmpty())
    }

    @Test
    fun rejectsStreamLargerThanLimit() {
        val result = ByteArrayInputStream(ByteArray(6) { 1 }).readBytesBounded(4)
        assertSame(BoundedReadResult.TooLarge, result)
    }

    @Test
    fun readsAtMostOneBytePastLimit() {
        var requested = 0
        val stream = object : InputStream() {
            private var remaining = 100
            override fun read(): Int = if (remaining-- > 0) 1 else -1
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                requested += len
                if (remaining <= 0) return -1
                val count = minOf(len, remaining)
                for (i in 0 until count) b[off + i] = 1
                remaining -= count
                return count
            }
        }
        val result = stream.readBytesBounded(4)
        assertSame(BoundedReadResult.TooLarge, result)
        assertTrue(requested <= 4 + 1)
    }

    @Test
    fun propagatesStreamErrors() {
        val stream = object : InputStream() {
            override fun read(): Int = throw IOException("boom")
        }
        try {
            stream.readBytesBounded(4)
            fail("expected IOException")
        } catch (_: IOException) {
            // expected
        }
    }
}
