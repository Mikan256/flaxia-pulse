package io.github.mikan256.flaxiapulse.util

import io.github.mikan256.flaxiapulse.data.api.ReauthStartResponse
import io.github.mikan256.flaxiapulse.data.vault.VaultCrypto
import java.math.BigInteger
import java.security.MessageDigest
import java.util.Base64
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SrpTest {
    private val password = "correct horse battery staple"
    private val salt = ByteArray(16) { (it + 1).toByte() }
    private val scalarOverride = ByteArray(32) { (it + 1).toByte() }
    private val serverScalar = ByteArray(32) { (it * 2 + 1).toByte() }

    // Independent Python-computed vector for sha256-v1 with the fixed inputs above.
    private val expectedAHexSha256V1 =
        "19a9c0bd881bee29c0ed75635c6b841054abb00138d6ec6ccbeca660afa5da12" +
            "46f061273e89c2c0ebfd3aecba39207a35503d7a285e2d68b285276b644c5f44" +
            "108317c2baa4590eaa8e3f8561f838bfe4a0b4dd1f79f3540d983b9ec46c7ce2" +
            "69f0ae41ebd03e4476a9e704eefe6bde4c3515f14681944f403338f9078a925f" +
            "d3a81e65bd4391931dd0b25733dc237cf05a31dc5c288feff536476b26bd07e4" +
            "22baa37e1f3d477eb2f8a20cf91eed41b85968dfac0c582ddb8e72afa0460e71" +
            "4804d815c095ad7132ca0390c4a69cc4aeeab195992df30424e84ed70afcdf2e" +
            "c4c1ec5a1f9e68bfc68f8339b301bee22f4728e2db94d6486a72ad4b96eefe33"
    private val expectedM1HexSha256V1 =
        "19756cf3e58de4a1665f48751a2fab1b41a43f4e3fd3dc4ef1d380f9aa55b929"

    @Test
    fun clientStep1WithScalarOverrideProducesExpectedPublicAndScalar() {
        val start = Srp.clientStep1(password, salt, scalarOverride)
        val expectedScalar = bytesToBigInt(scalarOverride).mod(N.subtract(BigInteger.valueOf(2))).add(BigInteger.ONE)
        assertEquals(expectedScalar, start.a)
        assertEquals(256, start.A.size)
        val expectedA = bigIntToBytes(G.modPow(expectedScalar, N), 256)
        assertArrayEquals(expectedA, start.A)
        assertEquals(expectedAHexSha256V1, hex(start.A))

        // Random ephemeral scalar path also yields a 256-byte public value.
        val randomStart = Srp.clientStep1(password, salt)
        assertEquals(256, randomStart.A.size)
        assertTrue(randomStart.a > BigInteger.ZERO && randomStart.a < N.subtract(BigInteger.ONE))
        assertFalse(randomStart.A.all { it == 0.toByte() })

        expectIllegalArgument { Srp.clientStep1(password, salt, ByteArray(31)) }
        expectIllegalArgument { Srp.clientStep1(password, salt, ByteArray(33)) }
    }

    @Test
    fun clientStep2MatchesServerForSha256V1() {
        val verifier = computeVerifier(password, salt, Srp.SRP_KDF_V1)
        val B = computeServerPublic(verifier, serverScalar)
        val start = Srp.clientStep1(password, salt, scalarOverride)
        val m1 = Srp.clientStep2(password, salt, start.a, B, Srp.SRP_KDF_V1)
        assertEquals(expectedM1HexSha256V1, hex(m1))
        assertEquals(32, m1.size)
        val serverResult = serverStep2(start.A, B, bytesToBigInt(serverScalar), verifier, m1)
        assertNotNull(serverResult)
        assertEquals(32, serverResult!!.size)
    }

    @Test
    fun clientStep2MatchesServerForPbkdf2600kV2() {
        val verifier = computeVerifier(password, salt, Srp.SRP_KDF_V2)
        val B = computeServerPublic(verifier, serverScalar)
        val start = Srp.clientStep1(password, salt, scalarOverride)
        val m1 = Srp.clientStep2(password, salt, start.a, B, Srp.SRP_KDF_V2)
        assertEquals(32, m1.size)
        val serverResult = serverStep2(start.A, B, bytesToBigInt(serverScalar), verifier, m1)
        assertNotNull(serverResult)
    }

    @Test
    fun rejectsInvalidServerPublicAndUnknownKdf() {
        val zeroB = ByteArray(256)
        val start = Srp.clientStep1(password, salt, scalarOverride)
        expectIllegalArgument { Srp.clientStep2(password, salt, start.a, zeroB, Srp.SRP_KDF_V1) }
        val nBytes = bigIntToBytes(N, 256)
        expectIllegalArgument { Srp.clientStep2(password, salt, start.a, nBytes, Srp.SRP_KDF_V1) }

        val validB = computeServerPublic(
            computeVerifier(password, salt, Srp.SRP_KDF_V1),
            serverScalar,
        )
        expectIllegalArgument { Srp.clientStep2(password, salt, start.a, validB, "scrypt-v9") }
        expectIllegalArgument { Srp.clientStep2(password, salt, start.a, validB, "") }
    }

    @Test
    fun srpProofFromChallengeProducesStandardBase64ProofVerifiableByServer() {
        val verifier = computeVerifier(password, salt, Srp.SRP_KDF_V1)
        val B = computeServerPublic(verifier, serverScalar)
        val challenge = ReauthStartResponse(
            challengeId = "challenge-123",
            salt = Srp.b64(salt),
            serverB = Srp.b64(B),
            srpKdf = Srp.SRP_KDF_V1,
        )
        val proof = Srp.srpProofFromChallenge(password, challenge)
        assertEquals("challenge-123", proof.challengeId)
        val aBytes = Base64.getDecoder().decode(proof.a)
        val m1Bytes = Base64.getDecoder().decode(proof.m1)
        assertEquals(256, aBytes.size)
        assertEquals(32, m1Bytes.size)
        val serverResult = serverStep2(aBytes, B, bytesToBigInt(serverScalar), verifier, m1Bytes)
        assertNotNull(serverResult)

        val tricky = byteArrayOf(0xFB.toByte(), 0xFF.toByte(), 0xBF.toByte())
        val encoded = Srp.b64(tricky)
        assertEquals(Base64.getEncoder().encodeToString(tricky), encoded)
        assertTrue(encoded.contains('+') || encoded.contains('/'))

        val badChallenge = challenge.copy(srpKdf = "argon2id")
        expectIllegalArgument { Srp.srpProofFromChallenge(password, badChallenge) }
    }

    @Test
    fun serverStep2RejectsWrongProof() {
        val verifier = computeVerifier(password, salt, Srp.SRP_KDF_V1)
        val B = computeServerPublic(verifier, serverScalar)
        val start = Srp.clientStep1(password, salt, scalarOverride)
        val wrongM1 = Srp.clientStep2(
            "wrong password",
            salt,
            start.a,
            B,
            Srp.SRP_KDF_V1,
        )
        assertNull(serverStep2(start.A, B, bytesToBigInt(serverScalar), verifier, wrongM1))
    }

    private fun computeVerifier(userPassword: String, userSalt: ByteArray, kdf: String): ByteArray {
        val x = bytesToBigInt(deriveX(userPassword, userSalt, kdf))
        return bigIntToBytes(G.modPow(x, N), 256)
    }

    private fun computeServerPublic(verifier: ByteArray, bScalar: ByteArray): ByteArray {
        val v = bytesToBigInt(verifier)
        val b = bytesToBigInt(bScalar)
        val B = K_MULT.multiply(v).add(G.modPow(b, N)).mod(N)
        return bigIntToBytes(B, 256)
    }

    private fun deriveX(userPassword: String, userSalt: ByteArray, kdf: String): ByteArray = when (kdf) {
        Srp.SRP_KDF_V1 -> sha256(userSalt, userPassword.toByteArray(Charsets.UTF_8))
        Srp.SRP_KDF_V2 -> VaultCrypto.deriveKek(userPassword, userSalt, 600_000)
        else -> throw IllegalArgumentException("unsupported test KDF $kdf")
    }

    /** Port of serverStep2 from upstream shared/srp.ts. */
    private fun serverStep2(
        A: ByteArray,
        B: ByteArray,
        b: BigInteger,
        v: ByteArray,
        M1: ByteArray,
    ): ByteArray? {
        val aBi = bytesToBigInt(A)
        if (aBi.mod(N) == BigInteger.ZERO) return null
        val bBi = bytesToBigInt(B)
        val vBi = bytesToBigInt(v)
        val u = bytesToBigInt(sha256(pad(aBi), pad(bBi)))
        val s = aBi.multiply(vBi.modPow(u, N)).mod(N).modPow(b, N)
        val k = sha256(bigIntToBytes(s, 256))
        val expectedM1 = sha256(A, bigIntToBytes(bBi, 256), k)
        if (!expectedM1.contentEquals(M1)) return null
        return sha256(A, M1, k)
    }

    private fun pad(value: BigInteger): ByteArray = bigIntToBytes(value, 256)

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

    private fun sha256(vararg parts: ByteArray): ByteArray {
        val digest = MessageDigest.getInstance("SHA-256")
        for (part in parts) digest.update(part)
        return digest.digest()
    }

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

    private companion object {
        val N = BigInteger(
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
        val G = BigInteger.valueOf(2)
        val K_MULT = BigInteger("5b9e8ef059c6b32ea59fc1d322d37f04aa30bae5aa9003b8321e21ddb04e300", 16)
    }
}
