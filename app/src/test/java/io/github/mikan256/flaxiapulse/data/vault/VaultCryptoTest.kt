package io.github.mikan256.flaxiapulse.data.vault

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VaultCryptoTest {
    @Test
    fun pbkdf2HmacSha256MatchesKnownVectors() {
        val salt = "salt".toByteArray(Charsets.UTF_8)
        assertEquals(
            "120fb6cffcf8b32c43e7225256c4f837a86548c92ccc35480805987cb70be17b",
            hex(VaultCrypto.deriveKek("password", salt, 1)),
        )
        assertEquals(
            "ae4d0c95af6b46d32d0adff928f06dd02a303f8ef3c251dfd6e2d85a95474c43",
            hex(VaultCrypto.deriveKek("password", salt, 2)),
        )
        assertEquals(
            "c5e478d59288c841aa530db6845c4c8d962893a001ce4e11a4963873aa98134a",
            hex(VaultCrypto.deriveKek("password", salt, 4096)),
        )
    }

    @Test
    fun deriveKekRejectsOutOfRangeIterations() {
        val salt = "salt".toByteArray(Charsets.UTF_8)
        for (bad in listOf(0, -1, VAULT_KDF_MAX_ITERATIONS + 1, Int.MIN_VALUE)) {
            expectIllegalArgument { VaultCrypto.deriveKek("password", salt, bad) }
        }
        expectIllegalArgument { VaultCrypto.deriveKek("", salt, 1) }
    }

    @Test
    fun wrapsAndUnwrapsWithContextBinding() {
        val key = ByteArray(VAULT_KEY_BYTES) { (it + 1).toByte() }
        val plaintext = "hello vault".toByteArray(Charsets.UTF_8)
        val wrapped = VaultCrypto.wrapWithKey(key, plaintext, CONTEXT_VK_PASSWORD)

        assertEquals(1, wrapped.count { it == '.' })
        val parsed = VaultCrypto.decodeWrapped(wrapped)
        assertNotNull(parsed)
        val decoded = parsed ?: throw AssertionError("wrapped value should decode")
        assertEquals(VAULT_IV_BYTES, decoded.iv.size)
        assertEquals(plaintext.size + 16, decoded.ciphertext.size)
        assertArrayEquals(plaintext, VaultCrypto.unwrapWithKey(key, wrapped, CONTEXT_VK_PASSWORD))

        expectWrongSecret { VaultCrypto.unwrapWithKey(key, wrapped, CONTEXT_VK_RECOVERY) }
        val wrongKey = ByteArray(VAULT_KEY_BYTES) { (it + 2).toByte() }
        expectWrongSecret { VaultCrypto.unwrapWithKey(wrongKey, wrapped, CONTEXT_VK_PASSWORD) }

        val tamperedCiphertext = decoded.ciphertext.copyOf()
        tamperedCiphertext[0] = (tamperedCiphertext[0].toInt() xor 0x01).toByte()
        val tampered = VaultCrypto.encodeWrapped(decoded.iv, tamperedCiphertext)
        expectWrongSecret { VaultCrypto.unwrapWithKey(key, tampered, CONTEXT_VK_PASSWORD) }
    }

    @Test
    fun rejectsMalformedWrappedWireValues() {
        val key = ByteArray(VAULT_KEY_BYTES) { 1 }
        val validIv = ByteArray(VAULT_IV_BYTES) { 3 }
        val validCiphertext = ByteArray(32) { 2 }
        val valid = VaultCrypto.encodeWrapped(validIv, validCiphertext)
        assertNotNull(VaultCrypto.decodeWrapped(valid))
        assertTrue(VaultCrypto.isValidWrappedKey(valid))

        val malformed = listOf(
            "",
            "no-dot",
            "a.b.c",
            ".${VaultCrypto.encodeB64(validCiphertext)}",
            "${VaultCrypto.encodeB64(validIv)}.",
            "!!!.${VaultCrypto.encodeB64(validCiphertext)}",
            "${VaultCrypto.encodeB64(validIv)}.${VaultCrypto.encodeB64(ByteArray(15) { 1 })}",
            VaultCrypto.encodeWrapped(ByteArray(11) { 1 }, validCiphertext),
        )
        assertFalse(VaultCrypto.isValidWrappedKey("bad"))
        assertFalse(VaultCrypto.isValidB64("not base64!!!"))
        assertTrue(VaultCrypto.isValidB64(VaultCrypto.encodeB64(ByteArray(16)), 16))
        assertFalse(VaultCrypto.isValidB64(VaultCrypto.encodeB64(ByteArray(15)), 16))
        for (value in malformed) {
            assertNull(value, VaultCrypto.decodeWrapped(value))
            expectMalformed { VaultCrypto.unwrapWithKey(key, value, CONTEXT_PAYLOAD) }
        }
    }

    @Test
    fun itemEncryptionRoundTripBindsItemIdAndPayload() {
        val vk = ByteArray(VAULT_KEY_BYTES) { (it * 7 + 3).toByte() }
        val itemId = VaultCrypto.newItemId()
        val plaintext = """{"format":1,"kind":"post_draft","value":{"id":"$itemId"}}"""
            .toByteArray(Charsets.UTF_8)
        val encrypted = VaultCrypto.encryptItem(vk, itemId, plaintext)

        assertEquals(itemId, encrypted.itemId)
        assertTrue(VaultCrypto.isValidWrappedKey(encrypted.itemKeyWrapped))
        assertTrue(VaultCrypto.isValidWrappedKey(encrypted.payload))
        assertFalse(encrypted.payload.contains("post_draft"))
        assertArrayEquals(
            plaintext,
            VaultCrypto.decryptItem(vk, itemId, encrypted.itemKeyWrapped, encrypted.payload),
        )

        val otherId = VaultCrypto.newItemId()
        expectWrongSecret {
            VaultCrypto.decryptItem(vk, otherId, encrypted.itemKeyWrapped, encrypted.payload)
        }

        val parsedPayload = VaultCrypto.decodeWrapped(encrypted.payload)!!
        val tamperedCiphertext = parsedPayload.ciphertext.copyOf()
        tamperedCiphertext[0] = (tamperedCiphertext[0].toInt() xor 0x01).toByte()
        val tamperedPayload = VaultCrypto.encodeWrapped(parsedPayload.iv, tamperedCiphertext)
        expectWrongSecret {
            VaultCrypto.decryptItem(vk, itemId, encrypted.itemKeyWrapped, tamperedPayload)
        }

        val wrongVk = ByteArray(VAULT_KEY_BYTES) { (it + 99).toByte() }
        expectWrongSecret {
            VaultCrypto.decryptItem(wrongVk, itemId, encrypted.itemKeyWrapped, encrypted.payload)
        }

        expectMalformed {
            VaultCrypto.decryptItem(vk, itemId, "bad", encrypted.payload)
        }
    }

    @Test
    fun newItemIdMatchesPatternAndIsUnique() {
        val pattern = Regex("^[A-Za-z0-9_-]{22}$")
        val ids = (1..200).map { VaultCrypto.newItemId() }
        for (id in ids) {
            assertTrue(id, pattern.matches(id))
            assertTrue(VaultCrypto.isValidVaultItemId(id))
        }
        assertEquals(ids.size, ids.toSet().size)

        assertFalse(VaultCrypto.isValidVaultItemId("short"))
        assertFalse(VaultCrypto.isValidVaultItemId("has space000000"))
        assertFalse(VaultCrypto.isValidVaultItemId("a".repeat(41)))
        assertTrue(VaultCrypto.isValidVaultItemId("A".repeat(10)))
        assertTrue(VaultCrypto.isValidVaultItemId("a".repeat(40)))
    }

    @Test
    fun normalizesRecoveryPhraseAndValidatesWordCounts() {
        assertEquals("one two three", VaultCrypto.normalizeRecoveryPhrase("  one\t two\n  three  "))
        assertEquals("cafe\u0301 foo", VaultCrypto.normalizeRecoveryPhrase("caf\u00e9   foo"))
        assertEquals("", VaultCrypto.normalizeRecoveryPhrase(" \t\n "))
        assertEquals(
            VaultCrypto.normalizeRecoveryPhrase("caf\u00e9 foo"),
            VaultCrypto.normalizeRecoveryPhrase("cafe\u0301 foo"),
        )
        assertEquals(3, VaultCrypto.recoveryPhraseWordCount(" one \n two\t three "))

        assertTrue(VaultCrypto.isValidRecoveryPhrase("  " + words(12) + " "))
        assertTrue(VaultCrypto.isValidRecoveryPhrase(words(15)))
        assertTrue(VaultCrypto.isValidRecoveryPhrase(words(18)))
        assertTrue(VaultCrypto.isValidRecoveryPhrase(words(21)))
        assertTrue(
            VaultCrypto.isValidRecoveryPhrase(
                (1..24).joinToString("\n") { "word$it" },
            ),
        )
        assertFalse(VaultCrypto.isValidRecoveryPhrase(""))
        assertFalse(VaultCrypto.isValidRecoveryPhrase(words(11)))
        assertFalse(VaultCrypto.isValidRecoveryPhrase(words(13)))
        assertFalse(VaultCrypto.isValidRecoveryPhrase(words(23)))
    }

    @Test
    fun unlocksVaultKeyWithPasswordRoundTrip() {
        val salt = ByteArray(VAULT_SALT_BYTES) { (it + 1).toByte() }
        val vk = ByteArray(VAULT_KEY_BYTES) { (it * 5 + 7).toByte() }
        val password = "correct horse battery staple"
        val kek = VaultCrypto.deriveKek(password, salt, VAULT_KDF_MIN_ITERATIONS)
        val wrappedVk = VaultCrypto.wrapWithKey(kek, vk, CONTEXT_VK_PASSWORD)
        kek.fill(0)

        val unwrapped = VaultCrypto.unwrapVaultKeyWithPassword(
            password = password,
            saltB64 = VaultCrypto.encodeB64(salt),
            iterations = VAULT_KDF_MIN_ITERATIONS,
            wrappedVk = wrappedVk,
        )
        assertArrayEquals(vk, unwrapped)

        expectWrongSecret {
            VaultCrypto.unwrapVaultKeyWithPassword(
                password = "wrong password",
                saltB64 = VaultCrypto.encodeB64(salt),
                iterations = VAULT_KDF_MIN_ITERATIONS,
                wrappedVk = wrappedVk,
            )
        }
    }

    @Test
    fun unlocksVaultKeyWithRecoveryRoundTrip() {
        val recoverySalt = ByteArray(VAULT_SALT_BYTES) { (it + 31).toByte() }
        val vk = ByteArray(VAULT_KEY_BYTES) { (it * 11 + 1).toByte() }
        val normalizedPhrase = words(12)
        val rek = VaultCrypto.deriveKek(normalizedPhrase, recoverySalt, VAULT_KDF_MIN_ITERATIONS)
        val recoveryBlob = VaultCrypto.wrapWithKey(rek, vk, CONTEXT_VK_RECOVERY)
        rek.fill(0)

        val noisyPhrase = "  " + (1..12).joinToString("\t\n") { "word$it" } + "  "
        val unwrapped = VaultCrypto.unwrapVaultKeyWithRecovery(
            recoveryPhrase = noisyPhrase,
            recoverySaltB64 = VaultCrypto.encodeB64(recoverySalt),
            iterations = VAULT_KDF_MIN_ITERATIONS,
            recoveryBlob = recoveryBlob,
        )
        assertArrayEquals(vk, unwrapped)
    }

    @Test
    fun envelopeShapeErrorsAreRejectedBeforeKdf() {
        val validSalt = VaultCrypto.encodeB64(ByteArray(VAULT_SALT_BYTES) { 1 })
        val shortSalt = VaultCrypto.encodeB64(ByteArray(VAULT_SALT_BYTES - 1) { 1 })
        val badSalt = "not base64!!!"
        val validWrapped = VaultCrypto.wrapWithKey(
            ByteArray(VAULT_KEY_BYTES) { 2 },
            ByteArray(VAULT_KEY_BYTES) { 3 },
            CONTEXT_VK_PASSWORD,
        )
        val password = "pw"
        val phrase = words(12)

        assertTrue(VaultCrypto.isValidVaultKdfParams("PBKDF2-SHA256", VAULT_KDF_MIN_ITERATIONS))
        assertFalse(VaultCrypto.isValidVaultKdfParams("PBKDF2-SHA1", VAULT_KDF_MIN_ITERATIONS))
        assertFalse(VaultCrypto.isValidVaultKdfParams("PBKDF2-SHA256", VAULT_KDF_MIN_ITERATIONS - 1))
        assertFalse(VaultCrypto.isValidVaultKdfParams("PBKDF2-SHA256", VAULT_KDF_MAX_ITERATIONS + 1))

        expectMalformed { VaultCrypto.unwrapVaultKeyWithPassword(password, badSalt, 100_000, validWrapped) }
        expectMalformed { VaultCrypto.unwrapVaultKeyWithPassword(password, shortSalt, 100_000, validWrapped) }
        expectMalformed { VaultCrypto.unwrapVaultKeyWithPassword(password, validSalt, 0, validWrapped) }
        expectMalformed { VaultCrypto.unwrapVaultKeyWithPassword(password, validSalt, 99_999, validWrapped) }
        expectMalformed { VaultCrypto.unwrapVaultKeyWithPassword(password, validSalt, 10_000_001, validWrapped) }
        expectMalformed {
            VaultCrypto.unwrapVaultKeyWithPassword(password, validSalt, 100_000, validWrapped, alg = "PBKDF2-SHA1")
        }
        expectMalformed { VaultCrypto.unwrapVaultKeyWithPassword(password, validSalt, 100_000, "bad") }

        expectMalformed { VaultCrypto.unwrapVaultKeyWithRecovery(phrase, badSalt, 100_000, validWrapped) }
        expectMalformed { VaultCrypto.unwrapVaultKeyWithRecovery(phrase, shortSalt, 100_000, validWrapped) }
        expectMalformed { VaultCrypto.unwrapVaultKeyWithRecovery(phrase, validSalt, 0, validWrapped) }
        expectMalformed { VaultCrypto.unwrapVaultKeyWithRecovery(phrase, validSalt, 99_999, validWrapped) }
        expectMalformed { VaultCrypto.unwrapVaultKeyWithRecovery(phrase, validSalt, 10_000_001, validWrapped) }
        expectMalformed {
            VaultCrypto.unwrapVaultKeyWithRecovery(phrase, validSalt, 100_000, validWrapped, alg = "PBKDF2-SHA1")
        }
        expectMalformed { VaultCrypto.unwrapVaultKeyWithRecovery(phrase, validSalt, 100_000, "bad") }
    }

    private fun words(count: Int): String = (1..count).joinToString(" ") { "word$it" }

    private fun hex(bytes: ByteArray): String =
        bytes.joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }

    private fun expectIllegalArgument(block: () -> Unit) {
        var thrown = false
        try {
            block()
        } catch (_: IllegalArgumentException) {
            thrown = true
        }
        assertTrue("Expected IllegalArgumentException", thrown)
    }

    private fun expectMalformed(block: () -> Unit): MalformedVaultDataException {
        try {
            block()
        } catch (e: MalformedVaultDataException) {
            return e
        } catch (e: Throwable) {
            throw AssertionError("Expected MalformedVaultDataException, got ${e::class.java.name}", e)
        }
        throw AssertionError("Expected MalformedVaultDataException")
    }

    private fun expectWrongSecret(block: () -> Unit): WrongVaultSecretException {
        try {
            block()
        } catch (e: WrongVaultSecretException) {
            return e
        } catch (e: Throwable) {
            throw AssertionError("Expected WrongVaultSecretException, got ${e::class.java.name}", e)
        }
        throw AssertionError("Expected WrongVaultSecretException")
    }
}
