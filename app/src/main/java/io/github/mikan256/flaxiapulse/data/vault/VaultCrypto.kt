package io.github.mikan256.flaxiapulse.data.vault

import io.github.mikan256.flaxiapulse.data.api.VaultItemCiphertext
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.text.Normalizer
import java.util.Base64
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

const val VAULT_FORMAT_VERSION = 1
const val VAULT_KEY_BYTES = 32
const val VAULT_SALT_BYTES = 16
const val VAULT_IV_BYTES = 12
const val VAULT_KDF_ALG = "PBKDF2-SHA256"
const val VAULT_KDF_MIN_ITERATIONS = 100_000
const val VAULT_KDF_MAX_ITERATIONS = 10_000_000
const val DEFAULT_KDF_ITERATIONS = 600_000

const val CONTEXT_VK_PASSWORD = "flaxia.vault.vk.v1"
const val CONTEXT_VK_RECOVERY = "flaxia.vault.vk.recovery.v1"
const val CONTEXT_VK_DEVICE = "flaxia.vault.vk.device.v1"
const val CONTEXT_ITEM_KEY = "flaxia.vault.itemkey.v1"
const val CONTEXT_PAYLOAD = "flaxia.vault.payload.v1"

open class VaultCryptoException(message: String, cause: Throwable? = null) : Exception(message, cause)

class MalformedVaultDataException(message: String, cause: Throwable? = null) : VaultCryptoException(message, cause)

class WrongVaultSecretException(message: String, cause: Throwable? = null) : VaultCryptoException(message, cause)

class WrappedBytes(
    val iv: ByteArray,
    val ciphertext: ByteArray,
)

/**
 * Web-compatible Vault cryptography primitives (see upstream shared/vault/primitives.ts).
 *
 * Pure JVM/JCA only so it can be exercised by local unit tests. Keys are never logged.
 */
object VaultCrypto {
    const val VAULT_FORMAT_VERSION = 1
    const val VAULT_KEY_BYTES = 32
    const val VAULT_SALT_BYTES = 16
    const val VAULT_IV_BYTES = 12
    const val VAULT_KDF_ALG = "PBKDF2-SHA256"

    const val VAULT_KDF_MIN_ITERATIONS = 100_000
    const val VAULT_KDF_MAX_ITERATIONS = 10_000_000
    const val DEFAULT_KDF_ITERATIONS = 600_000

    const val CONTEXT_VK_PASSWORD = "flaxia.vault.vk.v1"
    const val CONTEXT_VK_RECOVERY = "flaxia.vault.vk.recovery.v1"
    const val CONTEXT_VK_DEVICE = "flaxia.vault.vk.device.v1"
    const val CONTEXT_ITEM_KEY = "flaxia.vault.itemkey.v1"
    const val CONTEXT_PAYLOAD = "flaxia.vault.payload.v1"

    private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128
    private const val HMAC_SHA256 = "HmacSHA256"
    private val ITEM_ID_PATTERN = Regex("^[A-Za-z0-9_-]{10,40}$")

    private val secureRandom = SecureRandom()

    fun itemContext(base: String, itemId: String): String = "$base:$itemId"

    fun encodeB64(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)

    /** Throws [IllegalArgumentException] for invalid standard base64 input. */
    fun decodeB64(value: String): ByteArray = Base64.getDecoder().decode(value)

    // Canonical wire form of a wrapped value: `base64(iv).base64(ciphertext)`.
    fun encodeWrapped(iv: ByteArray, ciphertext: ByteArray): String =
        "${encodeB64(iv)}.${encodeB64(ciphertext)}"

    fun decodeWrapped(value: String): WrappedBytes? {
        if (value.isEmpty()) return null
        val parts = value.split('.')
        if (parts.size != 2) return null
        if (parts[0].isEmpty() || parts[1].isEmpty()) return null
        val iv = try {
            decodeB64(parts[0])
        } catch (_: IllegalArgumentException) {
            return null
        }
        val ciphertext = try {
            decodeB64(parts[1])
        } catch (_: IllegalArgumentException) {
            return null
        }
        // GCM tag is 16 bytes, so a ciphertext shorter than that cannot be valid.
        if (iv.size != VAULT_IV_BYTES || ciphertext.size < 16) return null
        return WrappedBytes(iv = iv, ciphertext = ciphertext)
    }

    fun isValidB64(value: String?, expectedBytes: Int? = null): Boolean {
        if (value == null || value.isEmpty()) return false
        val decoded = try {
            decodeB64(value)
        } catch (_: IllegalArgumentException) {
            return false
        }
        if (decoded.isEmpty()) return false
        return expectedBytes == null || decoded.size == expectedBytes
    }

    fun isValidWrappedKey(value: String?): Boolean = value != null && decodeWrapped(value) != null

    fun isValidVaultKdfParams(alg: String, iterations: Int): Boolean =
        alg == VAULT_KDF_ALG &&
            iterations in VAULT_KDF_MIN_ITERATIONS..VAULT_KDF_MAX_ITERATIONS

    fun isValidVaultItemId(value: String?): Boolean = value != null && ITEM_ID_PATTERN.matches(value)

    /**
     * Raw PBKDF2-HMAC-SHA256 output (32 bytes) implemented manually over Mac so it matches
     * WebCrypto for UTF-8 secrets without relying on platform PBEKeySpec password encodings.
     *
     * Derivation accepts iterations in 1..10,000,000 (for known-answer vectors with c = 1/2/4096).
     * Envelope helpers additionally enforce the on-wire 100,000..10,000,000 window.
     */
    fun deriveKek(secret: String, salt: ByteArray, iterations: Int): ByteArray {
        if (iterations < 1 || iterations > VAULT_KDF_MAX_ITERATIONS) {
            throw IllegalArgumentException("vault KDF iterations must be an integer in 1..$VAULT_KDF_MAX_ITERATIONS")
        }
        val passwordBytes = secret.toByteArray(Charsets.UTF_8)
        if (passwordBytes.isEmpty()) {
            throw IllegalArgumentException("vault KDF secret must not be empty")
        }
        val mac = Mac.getInstance(HMAC_SHA256)
        mac.init(SecretKeySpec(passwordBytes, HMAC_SHA256))

        // dkLen = 32 bytes = one SHA-256 output block, so only block index 1 is needed.
        val saltAndIndex = ByteArray(salt.size + 4)
        System.arraycopy(salt, 0, saltAndIndex, 0, salt.size)
        saltAndIndex[salt.size + 3] = 1

        var u = mac.doFinal(saltAndIndex)
        val output = u.copyOf()
        var iteration = 2
        while (iteration <= iterations) {
            u = mac.doFinal(u)
            for (i in output.indices) {
                output[i] = (output[i].toInt() xor u[i].toInt()).toByte()
            }
            iteration++
        }
        passwordBytes.fill(0)
        saltAndIndex.fill(0)
        return output
    }

    fun wrapWithKey(key: ByteArray, plaintext: ByteArray, context: String): String {
        requireAesKey(key)
        val iv = ByteArray(VAULT_IV_BYTES)
        secureRandom.nextBytes(iv)
        val ciphertext = try {
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            cipher.init(
                Cipher.ENCRYPT_MODE,
                SecretKeySpec(key, "AES"),
                GCMParameterSpec(GCM_TAG_BITS, iv),
            )
            cipher.updateAAD(context.toByteArray(Charsets.UTF_8))
            cipher.doFinal(plaintext)
        } catch (e: GeneralSecurityException) {
            throw VaultCryptoException("unable to encrypt vault value", e)
        }
        return encodeWrapped(iv, ciphertext)
    }

    fun unwrapWithKey(key: ByteArray, encoded: String, context: String): ByteArray {
        val parsed = decodeWrapped(encoded)
            ?: throw MalformedVaultDataException("malformed wrapped value")
        requireAesKey(key)
        val cipher = try {
            Cipher.getInstance(AES_GCM_TRANSFORMATION).also {
                it.init(
                    Cipher.DECRYPT_MODE,
                    SecretKeySpec(key, "AES"),
                    GCMParameterSpec(GCM_TAG_BITS, parsed.iv),
                )
                it.updateAAD(context.toByteArray(Charsets.UTF_8))
            }
        } catch (e: GeneralSecurityException) {
            throw VaultCryptoException("unable to initialize vault cipher", e)
        }
        return try {
            cipher.doFinal(parsed.ciphertext)
        } catch (e: AEADBadTagException) {
            throw WrongVaultSecretException("unable to decrypt vault value", e)
        } catch (e: GeneralSecurityException) {
            throw WrongVaultSecretException("unable to decrypt vault value", e)
        }
    }

    /**
     * Shape-checks the password envelope BEFORE any PBKDF2 run, then derives and unwraps VK.
     * Shape errors throw [MalformedVaultDataException]; wrong password throws [WrongVaultSecretException].
     */
    fun unwrapVaultKeyWithPassword(
        password: String,
        saltB64: String,
        iterations: Int,
        wrappedVk: String,
        alg: String = VAULT_KDF_ALG,
    ): ByteArray {
        if (!isValidB64(saltB64, VAULT_SALT_BYTES)) {
            throw MalformedVaultDataException("malformed vault envelope: salt")
        }
        if (!isValidVaultKdfParams(alg, iterations)) {
            throw MalformedVaultDataException("malformed vault envelope: unsupported KDF parameters")
        }
        if (!isValidWrappedKey(wrappedVk)) {
            throw MalformedVaultDataException("malformed vault envelope: wrapped_vk")
        }
        if (password.isEmpty()) {
            throw WrongVaultSecretException("unable to decrypt vault value")
        }
        val salt = decodeB64(saltB64)
        val kek = deriveKek(password, salt, iterations)
        try {
            val vk = unwrapWithKey(kek, wrappedVk, CONTEXT_VK_PASSWORD)
            return assertVaultKeyBytes(vk)
        } finally {
            kek.fill(0)
        }
    }

    /**
     * Shape-checks the recovery envelope BEFORE any PBKDF2 run, then derives and unwraps VK.
     * Shape errors throw [MalformedVaultDataException]; wrong phrase throws [WrongVaultSecretException].
     */
    fun unwrapVaultKeyWithRecovery(
        recoveryPhrase: String,
        recoverySaltB64: String,
        iterations: Int,
        recoveryBlob: String,
        alg: String = VAULT_KDF_ALG,
    ): ByteArray {
        if (!isValidB64(recoverySaltB64, VAULT_SALT_BYTES)) {
            throw MalformedVaultDataException("malformed vault envelope: recovery_salt")
        }
        if (!isValidVaultKdfParams(alg, iterations)) {
            throw MalformedVaultDataException("malformed vault envelope: unsupported KDF parameters")
        }
        if (!isValidWrappedKey(recoveryBlob)) {
            throw MalformedVaultDataException("malformed vault envelope: recovery_blob")
        }
        val normalizedPhrase = normalizeRecoveryPhrase(recoveryPhrase)
        if (normalizedPhrase.isEmpty()) {
            throw WrongVaultSecretException("unable to decrypt vault value")
        }
        val recoverySalt = decodeB64(recoverySaltB64)
        val rek = deriveKek(normalizedPhrase, recoverySalt, iterations)
        try {
            val vk = unwrapWithKey(rek, recoveryBlob, CONTEXT_VK_RECOVERY)
            return assertVaultKeyBytes(vk)
        } finally {
            rek.fill(0)
        }
    }

    fun encryptItem(vk: ByteArray, itemId: String, plaintext: ByteArray): VaultItemCiphertext {
        requireAesKey(vk)
        val itemKey = ByteArray(VAULT_KEY_BYTES)
        secureRandom.nextBytes(itemKey)
        try {
            val itemKeyWrapped = wrapWithKey(vk, itemKey, itemContext(CONTEXT_ITEM_KEY, itemId))
            val payload = wrapWithKey(itemKey, plaintext, itemContext(CONTEXT_PAYLOAD, itemId))
            return VaultItemCiphertext(
                itemId = itemId,
                itemKeyWrapped = itemKeyWrapped,
                payload = payload,
            )
        } finally {
            itemKey.fill(0)
        }
    }

    fun decryptItem(
        vk: ByteArray,
        itemId: String,
        itemKeyWrapped: String,
        payload: String,
    ): ByteArray {
        requireAesKey(vk)
        val itemKey = unwrapWithKey(vk, itemKeyWrapped, itemContext(CONTEXT_ITEM_KEY, itemId))
        if (itemKey.size != VAULT_KEY_BYTES) {
            itemKey.fill(0)
            throw MalformedVaultDataException("malformed vault item key")
        }
        try {
            return unwrapWithKey(itemKey, payload, itemContext(CONTEXT_PAYLOAD, itemId))
        } finally {
            itemKey.fill(0)
        }
    }

    /** base64url (no padding) of 16 random bytes; 22 chars, matching `^[A-Za-z0-9_-]{10,40}$`. */
    fun newItemId(): String {
        val bytes = ByteArray(16)
        secureRandom.nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    /** 32 random bytes for a fresh Vault Key (VK). Caller owns zeroization. */
    fun generateVaultKey(): ByteArray = ByteArray(VAULT_KEY_BYTES).also { secureRandom.nextBytes(it) }

    /** 16 random bytes for a Vault envelope salt (password or recovery). */
    fun generateVaultSalt(): ByteArray = ByteArray(VAULT_SALT_BYTES).also { secureRandom.nextBytes(it) }

    // ─── Recovery phrase ─────────────────────────────────────────────────────

    /** BIP-39-style NFKD normalization + trim + whitespace collapse (matches upstream). */
    fun normalizeRecoveryPhrase(phrase: String): String {
        val normalized = Normalizer.normalize(phrase, Normalizer.Form.NFKD).trim()
        if (normalized.isEmpty()) return ""
        val out = StringBuilder(normalized.length)
        var pendingSpace = false
        for (ch in normalized) {
            if (ch.isWhitespace()) {
                pendingSpace = out.isNotEmpty()
            } else {
                if (pendingSpace) {
                    out.append(' ')
                    pendingSpace = false
                }
                out.append(ch)
            }
        }
        return out.toString()
    }

    fun recoveryPhraseWordCount(phrase: String): Int {
        val normalized = normalizeRecoveryPhrase(phrase)
        if (normalized.isEmpty()) return 0
        return normalized.count { it == ' ' } + 1
    }

    /**
     * 12/15/18/21/24 words. Note: this checks word count only; BIP-39 wordlist/checksum
     * validation is intentionally omitted (no wordlist bundled), so a word typo with the right
     * count fails later as a wrong recovery phrase.
     */
    fun isValidRecoveryPhrase(phrase: String): Boolean = when (recoveryPhraseWordCount(phrase)) {
        12, 15, 18, 21, 24 -> true
        else -> false
    }

    // ─── Internals ───────────────────────────────────────────────────────────

    private fun requireAesKey(key: ByteArray) {
        if (key.size != VAULT_KEY_BYTES) {
            throw VaultCryptoException("vault key must be 32 bytes")
        }
    }

    private fun assertVaultKeyBytes(vk: ByteArray): ByteArray {
        if (vk.size != VAULT_KEY_BYTES) {
            vk.fill(0)
            throw MalformedVaultDataException("malformed vault envelope: vault key is not 32 bytes")
        }
        return vk
    }
}
