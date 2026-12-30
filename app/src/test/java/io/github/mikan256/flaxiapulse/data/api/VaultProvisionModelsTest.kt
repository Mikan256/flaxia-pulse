package io.github.mikan256.flaxiapulse.data.api

import kotlinx.serialization.encodeToString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VaultProvisionModelsTest {
    private val proof = SrpProof(
        challengeId = "cid",
        a = "A-val",
        m1 = "M1-val",
    )

    @Test
    fun enableRequestSerializesSnakeCaseEnvelopeAndProof() {
        val request = VaultEnableRequest(
            currentSrp = proof,
            salt = "c2FsdA==",
            recoverySalt = "cmVj",
            kdfParams = VaultKdfParams(alg = "PBKDF2-SHA256", iterations = 600_000),
            wrappedVk = "iv.ct",
            recoveryBlob = "iv2.ct2",
        )
        val encoded = FlaxiaJson.encodeToString(request)
        assertEquals(
            """{"current_srp":{"challenge_id":"cid","A":"A-val","M1":"M1-val"},"salt":"c2FsdA==","recovery_salt":"cmVj","kdf_params":{"alg":"PBKDF2-SHA256","iterations":600000},"wrapped_vk":"iv.ct","recovery_blob":"iv2.ct2"}""",
            encoded,
        )
        assertEquals(request, FlaxiaJson.decodeFromString<VaultEnableRequest>(encoded))
        val unknown = FlaxiaJson.decodeFromString<VaultEnableRequest>(
            """{"current_srp":{"challenge_id":"x","A":"a","M1":"m","extra":1},"salt":"s","recovery_salt":"r","kdf_params":{"alg":"PBKDF2-SHA256","iterations":600000},"wrapped_vk":"w","recovery_blob":"b","device_id":"ignored"}""",
        )
        assertEquals("x", unknown.currentSrp.challengeId)
        assertEquals("s", unknown.salt)
    }

    @Test
    fun updateKeysRequestSerializesVersionAndTheiaInventory() {
        val request = VaultUpdateKeysRequest(
            currentSrp = proof,
            vkVersion = 3,
            salt = "s",
            recoverySalt = "rs",
            kdfParams = VaultKdfParams(alg = "PBKDF2-SHA256", iterations = 100_000),
            wrappedVk = "wv",
            recoveryBlob = "rb",
            theiaSessionKeys = listOf(
                TheiaSessionKeyInventoryEntry(
                    id = "session-1",
                    itemKeyWrapped = "k1",
                    itemKeyWrappedBefore = "k1",
                ),
            ),
        )
        val encoded = FlaxiaJson.encodeToString(request)
        assertEquals(
            """{"current_srp":{"challenge_id":"cid","A":"A-val","M1":"M1-val"},"vk_version":3,"salt":"s","recovery_salt":"rs","kdf_params":{"alg":"PBKDF2-SHA256","iterations":100000},"wrapped_vk":"wv","recovery_blob":"rb","theia_session_keys":[{"id":"session-1","item_key_wrapped":"k1","item_key_wrapped_before":"k1"}]}""",
            encoded,
        )
        assertEquals(request, FlaxiaJson.decodeFromString<VaultUpdateKeysRequest>(encoded))
    }

    @Test
    fun parsesResponsesAndTheiaSessions() {
        val enable = FlaxiaJson.decodeFromString<VaultEnableResponse>(
            """{"enabled":true,"vk_version":1,"device_id":null}""",
        )
        assertEquals(true, enable.enabled)
        assertEquals(1, enable.vkVersion)
        assertNull(enable.deviceId)

        val update = FlaxiaJson.decodeFromString<VaultKeyUpdateResponse>(
            """{"enabled":true,"vk_version":4}""",
        )
        assertEquals(true, update.enabled)
        assertEquals(4, update.vkVersion)
        assertEquals(VaultKeyUpdateResponse(), FlaxiaJson.decodeFromString<VaultKeyUpdateResponse>("{}"))

        val sessions = FlaxiaJson.decodeFromString<TheiaSessionsResponse>(
            """{"sessions":[{"id":"s1","item_key_wrapped":"k1","vk_version":2,"payload":"ignored"},{"id":"s2","item_key_wrapped":"k2","vk_version":2}]}""",
        )
        assertEquals(2, sessions.sessions.size)
        assertEquals("s1", sessions.sessions[0].id)
        assertEquals("k1", sessions.sessions[0].itemKeyWrapped)
        assertEquals(2, sessions.sessions[0].vkVersion)
        assertEquals(TheiaSessionsResponse(), FlaxiaJson.decodeFromString<TheiaSessionsResponse>("{}"))
    }

    @Test
    fun parsesReauthChallengeAndProofShape() {
        val full = FlaxiaJson.decodeFromString<ReauthStartResponse>(
            """{"challenge_id":"c1","salt":"c2FsdA==","B":"QkI=","srp_kdf":"sha256-v1","extra":1}""",
        )
        assertEquals("c1", full.challengeId)
        assertEquals("c2FsdA==", full.salt)
        assertEquals("QkI=", full.serverB)
        assertEquals("sha256-v1", full.srpKdf)

        val legacy = FlaxiaJson.decodeFromString<ReauthStartResponse>(
            """{"challenge_id":"c2","salt":"s","B":"b"}""",
        )
        assertEquals("c2", legacy.challengeId)
        assertNull(legacy.srpKdf)

        val proofEncoded = FlaxiaJson.encodeToString(proof)
        assertEquals("""{"challenge_id":"cid","A":"A-val","M1":"M1-val"}""", proofEncoded)
        assertEquals(proof, FlaxiaJson.decodeFromString<SrpProof>(proofEncoded))
    }
}
