package io.github.mikan256.flaxiapulse.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Bip39Test {
    private val zeroEntropy12Words =
        "abandon abandon abandon abandon abandon abandon abandon abandon abandon abandon abandon about"

    @Test
    fun officialZeroEntropyVectorFor12Words() {
        val phrase = Bip39.generateMnemonic(12, ByteArray(16))
        assertEquals(zeroEntropy12Words, phrase)
        assertTrue(Bip39.isValidMnemonic(phrase))
    }

    @Test
    fun generatedMnemonicsValidateForAllWordCounts() {
        for (wordCount in listOf(12, 15, 18, 21, 24)) {
            val phrase = Bip39.generateMnemonic(wordCount)
            assertEquals(wordCount, phrase.split(' ').size)
            assertTrue("words=$wordCount phrase=$phrase", Bip39.isValidMnemonic(phrase))
        }
        val defaultPhrase = Bip39.generateMnemonic()
        assertEquals(24, defaultPhrase.split(' ').size)
        assertTrue(Bip39.isValidMnemonic(defaultPhrase))
        assertNotEquals(defaultPhrase, Bip39.generateMnemonic())
    }

    @Test
    fun customEntropyIsDeterministicAndValidated() {
        val entropy = ByteArray(32) { (it * 7 + 3).toByte() }
        val first = Bip39.generateMnemonic(24, entropy)
        val second = Bip39.generateMnemonic(24, entropy)
        assertEquals(first, second)
        assertTrue(Bip39.isValidMnemonic(first))

        val firstZeroEntropy = Bip39.generateMnemonic(12, ByteArray(16))
        assertEquals(zeroEntropy12Words, firstZeroEntropy)

        for (wordCount in listOf(12, 15, 18, 21, 24)) {
            val expectedBytes = wordCount * 32 / 3 / 8
            expectIllegalArgument {
                Bip39.generateMnemonic(wordCount, ByteArray(expectedBytes - 1))
            }
            expectIllegalArgument {
                Bip39.generateMnemonic(wordCount, ByteArray(expectedBytes + 1))
            }
            val phrase = Bip39.generateMnemonic(wordCount, ByteArray(expectedBytes) { it.toByte() })
            assertTrue(Bip39.isValidMnemonic(phrase))
        }
        for (badCount in listOf(0, 3, 11, 13, 23, 25)) {
            expectIllegalArgument { Bip39.generateMnemonic(badCount) }
        }
    }

    @Test
    fun rejectsInvalidWordsChecksumsAndLengths() {
        assertTrue(Bip39.isValidMnemonic(zeroEntropy12Words))
        // Same length and valid wordlist words, but wrong checksum (12x abandon = all-zero bits).
        val badChecksum = List(12) { "abandon" }.joinToString(" ")
        assertFalse(Bip39.isValidMnemonic(badChecksum))
        // Unknown word with the right count.
        val unknownWord = zeroEntropy12Words.replace("about", "notaword")
        assertFalse(Bip39.isValidMnemonic(unknownWord))
        // Correct word count boundaries only.
        assertFalse(Bip39.isValidMnemonic(""))
        assertFalse(Bip39.isValidMnemonic("   \t\n "))
        assertFalse(Bip39.isValidMnemonic(List(11) { "abandon" }.joinToString(" ")))
        assertFalse(Bip39.isValidMnemonic(List(13) { "abandon" }.joinToString(" ")))
        assertFalse(Bip39.isValidMnemonic(List(23) { "abandon" }.joinToString(" ")))
        assertFalse(Bip39.isValidMnemonic(List(25) { "abandon" }.joinToString(" ")))
        // 15/18/21/24 generated phrases are accepted, and an unknown word is rejected.
        for (wordCount in listOf(15, 18, 21, 24)) {
            val phrase = Bip39.generateMnemonic(wordCount)
            assertTrue(Bip39.isValidMnemonic(phrase))
            val tampered = phrase.split(' ').toMutableList()
            tampered[tampered.lastIndex] = "notaword"
            assertFalse(Bip39.isValidMnemonic(tampered.joinToString(" ")))
        }
    }

    @Test
    fun normalizesWhitespaceAndNfkd() {
        assertEquals("one two three", Bip39.normalizeMnemonic("  one\t two\n  three  "))
        assertEquals("", Bip39.normalizeMnemonic(" \t\n "))
        assertEquals(
            Bip39.normalizeMnemonic("caf\u00e9 foo"),
            Bip39.normalizeMnemonic("cafe\u0301 foo"),
        )
        val noisy = "  " + zeroEntropy12Words.split(' ').joinToString("\t\n  ") + " \n"
        assertTrue(Bip39.isValidMnemonic(noisy))
        assertEquals(zeroEntropy12Words, Bip39.normalizeMnemonic(noisy))
        val generated = Bip39.generateMnemonic(24)
        assertTrue(Bip39.isValidMnemonic("  " + generated.split(' ').joinToString("\n\t") + "  "))
    }

    private fun expectIllegalArgument(block: () -> Unit) {
        var thrown = false
        try {
            block()
        } catch (_: IllegalArgumentException) {
            thrown = true
        }
        assertTrue("Expected IllegalArgumentException", thrown)
    }
}
