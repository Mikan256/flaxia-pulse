package io.github.mikan256.flaxiapulse.util

import io.github.mikan256.flaxiapulse.data.api.ReauthStartResponse
import io.github.mikan256.flaxiapulse.data.api.SrpProof
import io.github.mikan256.flaxiapulse.data.vault.VaultCrypto
import java.math.BigInteger
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

data class SrpStart(
    val A: ByteArray,
    val a: BigInteger,
)

/**
 * Pure JVM/JCA SRP-6a client matching upstream shared/srp.ts (2048-bit group, SHA-256, RFC 5054 style).
 *
 * The password never leaves the device in plaintext during re-authentication; only the ephemeral
 * A and proof M1 are sent. No secrets are logged.
 */
object Srp {
    const val SRP_KDF_V1 = "sha256-v1"
    const val SRP_KDF_V2 = "pbkdf2-600k-v2"
    const val DEFAULT_SRP_KDF = SRP_KDF_V2

    private const val SRP_KDF_V2_ITERATIONS = 600_000
    private const val N_BYTES = 256
    private const val RANDOM_SCALAR_BYTES = 32

    private val N = BigInteger(
        "AC6BDB41324A9A9BF166DE5E1389582FAF72B6651987EE07FC319294" +
            "3DB56050A37329CBB4A099ED8193E0757767A13DD52312AB4B03310D" +
            "CD7F48A9DA04FD50E8083969EDB767B0CF6095179A163AB3661A05FB" +
            "D5FAAAE82918A9962F0B93B855F97993EC975EEAA80D740ADBF4FF74" +
            "7359D041D5C33EA71D281E446B14773BCA97B43A23FB801676BD207A" +
            "436C6481F1D2B9078717461A5B9D32E688F87748544523B524B0D57D" +
            "5EA77A2775D2ECFA032CFBDBF52FB3786160279004E57AE6AF874E73" +
            "03CE53299CCC041C7BC308D82A5698F3A8D0C38271AE35F8E9DBFBB6" +
            "94B5C803D89F7AE435DE236D525F54759B65E372FCD68EF20FA7111F" +
            "9E4AFF73",
        16,
    )
    private val G = BigInteger.valueOf(2)
    private val K_MULT = BigInteger("5b9e8ef059c6b32ea59fc1d322d37f04aa30bae5aa9003b8321e21ddb04e300", 16)
    private val N_MINUS_TWO = N.subtract(BigInteger.valueOf(2))
    private val secureRandom = SecureRandom()

    fun b64(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)

    /**
     * Mints the ephemeral client public A = g^a mod N. [scalarOverride] (32 bytes) is only for
     * deterministic tests; production callers leave it null and a SecureRandom scalar is used.
     */
    fun clientStep1(
        password: String,
        salt: ByteArray,
        scalarOverride: ByteArray? = null,
    ): SrpStart {
        val scalar = if (scalarOverride != null) {
            if (scalarOverride.size != RANDOM_SCALAR_BYTES) {
                throw IllegalArgumentException("SRP scalar override must be $RANDOM_SCALAR_BYTES bytes")
            }
            bytesToBigInt(scalarOverride).mod(N_MINUS_TWO).add(BigInteger.ONE)
        } else {
            val random = ByteArray(RANDOM_SCALAR_BYTES)
            secureRandom.nextBytes(random)
            bytesToBigInt(random).mod(N_MINUS_TWO).add(BigInteger.ONE)
        }
        val publicA = G.modPow(scalar, N)
        return SrpStart(A = bigIntToBytes(publicA, N_BYTES), a = scalar)
    }

    /**
     * Computes the client proof M1 for the server challenge B. Returns the 32-byte M1.
     * Throws [IllegalArgumentException] for an invalid server public (B % N == 0) or unknown KDF id.
     */
    fun clientStep2(
        password: String,
        salt: ByteArray,
        a: BigInteger,
        B: ByteArray,
        kdf: String?,
    ): ByteArray {
        val resolvedKdf = resolveKdf(kdf)
        val serverPublic = bytesToBigInt(B)
        if (serverPublic.mod(N) == BigInteger.ZERO) {
            throw IllegalArgumentException("SRP: invalid server public")
        }
        val publicA = G.modPow(a, N)
        val u = bytesToBigInt(sha256(pad(publicA), pad(serverPublic)))
        val x = bytesToBigInt(deriveX(password, salt, resolvedKdf))
        val base = serverPublic.subtract(K_MULT.multiply(G.modPow(x, N))).mod(N)
        val exponent = a.add(u.multiply(x)).mod(N)
        val s = base.modPow(exponent, N)
        val k = sha256(bigIntToBytes(s, N_BYTES))
        return sha256(pad(publicA), B, k)
    }

    /** Starts reauth with [password] and builds the single-use proof body for vault endpoints. */
    fun srpProofFromChallenge(password: String, challenge: ReauthStartResponse): SrpProof {
        val salt = Base64.getDecoder().decode(challenge.salt)
        val serverB = Base64.getDecoder().decode(challenge.serverB)
        val start = clientStep1(password, salt)
        val m1 = clientStep2(password, salt, start.a, serverB, challenge.srpKdf)
        return SrpProof(
            challengeId = challenge.challengeId,
            a = b64(start.A),
            m1 = b64(m1),
        )
    }

    private fun resolveKdf(kdf: String?): String = when (kdf) {
        null, SRP_KDF_V2 -> SRP_KDF_V2
        SRP_KDF_V1 -> SRP_KDF_V1
        else -> throw IllegalArgumentException("unsupported SRP KDF: $kdf")
    }

    private fun deriveX(password: String, salt: ByteArray, kdf: String): ByteArray = when (kdf) {
        SRP_KDF_V1 -> {
            val passwordBytes = password.toByteArray(Charsets.UTF_8)
            try {
                sha256(salt, passwordBytes)
            } finally {
                passwordBytes.fill(0)
            }
        }
        SRP_KDF_V2 -> VaultCrypto.deriveKek(password, salt, SRP_KDF_V2_ITERATIONS)
        else -> throw IllegalArgumentException("unsupported SRP KDF: $kdf")
    }

    private fun sha256(vararg parts: ByteArray): ByteArray {
        val digest = MessageDigest.getInstance("SHA-256")
        for (part in parts) {
            digest.update(part)
        }
        return digest.digest()
    }

    private fun bytesToBigInt(bytes: ByteArray): BigInteger =
        if (bytes.isEmpty()) BigInteger.ZERO else BigInteger(1, bytes)

    private fun bigIntToBytes(value: BigInteger, length: Int): ByteArray {
        val raw = value.toByteArray()
        val out = ByteArray(length)
        val sourceOffset = if (raw.size > length) raw.size - length else 0
        val copyLength = raw.size - sourceOffset
        System.arraycopy(raw, sourceOffset, out, length - copyLength, copyLength)
        return out
    }

    private fun pad(value: BigInteger): ByteArray = bigIntToBytes(value, N_BYTES)
}
