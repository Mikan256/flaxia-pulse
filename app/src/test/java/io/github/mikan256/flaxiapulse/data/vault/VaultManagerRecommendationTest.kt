package io.github.mikan256.flaxiapulse.data.vault

import io.github.mikan256.flaxiapulse.data.api.ApiException
import io.github.mikan256.flaxiapulse.data.api.EncodedVector
import io.github.mikan256.flaxiapulse.data.api.FlaxiaJson
import io.github.mikan256.flaxiapulse.data.api.ProfileSource
import io.github.mikan256.flaxiapulse.data.api.ProfileSourcesResponse
import io.github.mikan256.flaxiapulse.data.api.RecommendationProfile
import io.github.mikan256.flaxiapulse.data.api.VaultItem
import io.github.mikan256.flaxiapulse.data.api.VaultItemsResponse
import io.github.mikan256.flaxiapulse.data.api.VaultKdfParams
import io.github.mikan256.flaxiapulse.data.api.VaultKeysResponse
import io.github.mikan256.flaxiapulse.util.RECOMMENDATION_VECTOR_DIM
import java.io.IOException
import java.time.Instant
import java.util.Base64
import kotlin.math.sqrt
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val TEST_PROFILE_ITEM_ID = "reco-profile-v1"
private const val TEST_PROFILE_KIND = "recommendation_profile"

private object RecommendationVaultFixture {
    const val PASSWORD = "correct horse battery staple"
    val salt = ByteArray(VAULT_SALT_BYTES) { (it + 1).toByte() }
    val vk = ByteArray(VAULT_KEY_BYTES) { (it * 3 + 5).toByte() }
    val wrappedVk: String by lazy {
        val kek = VaultCrypto.deriveKek(PASSWORD, salt, VAULT_KDF_MIN_ITERATIONS)
        try {
            VaultCrypto.wrapWithKey(kek, vk, CONTEXT_VK_PASSWORD)
        } finally {
            kek.fill(0)
        }
    }

    fun keys(version: Int): VaultKeysResponse = VaultKeysResponse(
        enabled = true,
        salt = VaultCrypto.encodeB64(salt),
        kdfParams = VaultKdfParams(alg = "PBKDF2-SHA256", iterations = VAULT_KDF_MIN_ITERATIONS),
        wrappedVk = wrappedVk,
        vkVersion = version,
    )
}

private class FakeVaultEnvironment {
    val keysResponse = RecommendationVaultFixture.keys(3)
    val stored = mutableListOf<VaultItem>()
    var fetchItemsCalls = 0
    var putCalls = 0
    var putFailure: Exception? = null
    var profileSources: suspend () -> ProfileSourcesResponse? = { null }

    val manager = VaultManager(
        fetchKeys = { keysResponse },
        fetchItems = { kind ->
            fetchItemsCalls++
            VaultItemsResponse(items = stored.filter { it.kind == kind })
        },
        putItem = { itemId, request ->
            putCalls++
            putFailure?.let { throw it }
            stored.removeAll { it.id == itemId }
            stored += VaultItem(
                id = itemId,
                itemKeyWrapped = request.itemKeyWrapped,
                payload = request.payload,
                kind = request.kind,
                vkVersion = request.vkVersion,
            )
        },
        deleteItem = { itemId, version -> stored.removeAll { it.id == itemId && it.vkVersion == version } },
        deleteItemsByKind = { kind, version -> stored.removeAll { it.kind == kind && it.vkVersion == version } },
        fetchProfileSources = { profileSources() },
    )

    fun seedProfile(profile: RecommendationProfile, vkVersion: Int = 3) {
        val envelope = StoredRecommendationEnvelope(
            format = 1,
            kind = TEST_PROFILE_KIND,
            value = profile,
        )
        val plaintext = FlaxiaJson
            .encodeToString<StoredRecommendationEnvelope>(envelope)
            .toByteArray(Charsets.UTF_8)
        val encrypted = try {
            VaultCrypto.encryptItem(RecommendationVaultFixture.vk, TEST_PROFILE_ITEM_ID, plaintext)
        } finally {
            plaintext.fill(0)
        }
        stored.removeAll { it.id == TEST_PROFILE_ITEM_ID }
        stored += VaultItem(
            id = TEST_PROFILE_ITEM_ID,
            itemKeyWrapped = encrypted.itemKeyWrapped,
            payload = encrypted.payload,
            kind = TEST_PROFILE_KIND,
            vkVersion = vkVersion,
        )
    }

    fun decodeStoredProfile(): RecommendationProfile {
        val item = stored.first { it.id == TEST_PROFILE_ITEM_ID }
        val plaintext = VaultCrypto.decryptItem(
            RecommendationVaultFixture.vk,
            item.id,
            item.itemKeyWrapped,
            item.payload,
        )
        try {
            return FlaxiaJson.decodeFromString<StoredRecommendationEnvelope>(
                String(plaintext, Charsets.UTF_8),
            ).value
        } finally {
            plaintext.fill(0)
        }
    }
}

class VaultManagerRecommendationTest {
    @Test
    fun storedEnvelopeMatchesExpectedJsonShape() {
        val profile = RecommendationProfile(
            v = 1,
            dim = 2,
            vector = listOf(0.6, 0.8),
            sourceCount = 1,
            sourceVersion = "sv",
            builtAt = "2026-01-01T00:00:00Z",
            model = "weighted-mean-v1",
        )
        val encoded = FlaxiaJson.encodeToString<StoredRecommendationEnvelope>(
            StoredRecommendationEnvelope(format = 1, kind = "recommendation_profile", value = profile),
        )
        assertEquals(
            """{"format":1,"kind":"recommendation_profile","value":{"v":1,"dim":2,"vector":[0.6,0.8],"sourceCount":1,"sourceVersion":"sv","builtAt":"2026-01-01T00:00:00Z","model":"weighted-mean-v1"}}""",
            encoded,
        )
        val decoded = FlaxiaJson.decodeFromString<StoredRecommendationEnvelope>(encoded)
        assertEquals(profile, decoded.value)
    }

    @Test
    fun lockedVaultReturnsNullAndLockClearsCachedProfile() = runTest {
        val env = FakeVaultEnvironment()
        assertNull(env.manager.getRecommendationProfile())
        assertFalse(env.manager.isUnlocked())

        val seeded = unitProfile(0, "seed", Instant.now().toString(), sourceCount = 4)
        env.seedProfile(seeded)
        env.manager.unlockWithPassword(RecommendationVaultFixture.PASSWORD)
        assertTrue(env.manager.isUnlocked())

        env.profileSources = { throw AssertionError("fresh stored profile must not fetch sources") }
        assertEquals(seeded, env.manager.getRecommendationProfile())
        val callsAfterRead = env.fetchItemsCalls
        assertEquals(seeded, env.manager.getRecommendationProfile())
        assertEquals(callsAfterRead, env.fetchItemsCalls)
        assertEquals(0, env.putCalls)

        env.manager.lock()
        assertNull(env.manager.getRecommendationProfile())
        assertNull(env.manager.getRecommendationProfile(force = true))

        env.manager.unlockWithPassword(RecommendationVaultFixture.PASSWORD)
        assertEquals(seeded, env.manager.getRecommendationProfile())
        assertTrue(env.fetchItemsCalls > callsAfterRead)
        assertEquals(0, env.putCalls)
    }

    @Test
    fun staleStoredProfileRebuildsSavesAndUsesFreshStoredProfileAfterUnlock() = runTest {
        val env = FakeVaultEnvironment()
        val old = unitProfile(0, "old", Instant.now().minusSeconds(20 * 60).toString(), sourceCount = 1)
        env.seedProfile(old)
        var sourceCalls = 0
        env.profileSources = {
            sourceCalls++
            weightedSourcesResponse("sv-new")
        }
        env.manager.unlockWithPassword(RecommendationVaultFixture.PASSWORD)

        val rebuilt = env.manager.getRecommendationProfile()
        assertNotNull(rebuilt)
        val profile = rebuilt ?: return@runTest
        assertWeightedProfile(profile, "sv-new")
        val builtAtAgeMs = Instant.parse(profile.builtAt).toEpochMilli() - System.currentTimeMillis()
        assertTrue(builtAtAgeMs in -60_000L..60_000L)
        assertEquals(1, sourceCalls)
        assertEquals(1, env.putCalls)
        assertEquals(1, env.stored.size)
        val storedItem = env.stored[0]
        assertEquals(TEST_PROFILE_ITEM_ID, storedItem.id)
        assertEquals(TEST_PROFILE_KIND, storedItem.kind)
        assertEquals(3, storedItem.vkVersion)
        assertFalse(storedItem.payload.contains("weighted-mean-v1"))
        assertEquals(profile, env.decodeStoredProfile())

        env.manager.lock()
        env.profileSources = {
            sourceCalls++
            null
        }
        env.manager.unlockWithPassword(RecommendationVaultFixture.PASSWORD)
        val fromStored = env.manager.getRecommendationProfile()
        assertEquals(profile, fromStored)
        assertEquals(1, sourceCalls)
        assertEquals(1, env.putCalls)
    }

    @Test
    fun missingStoredProfileReturnsNullWhenSourcesMissingAndBuildsWhenAvailable() = runTest {
        val env = FakeVaultEnvironment()
        env.manager.unlockWithPassword(RecommendationVaultFixture.PASSWORD)

        env.profileSources = { null }
        assertNull(env.manager.getRecommendationProfile())
        assertEquals(0, env.putCalls)

        env.profileSources = {
            ProfileSourcesResponse(
                v = 1,
                dim = RECOMMENDATION_VECTOR_DIM,
                encoding = "int8",
                sources = emptyList(),
                sourceVersion = "",
            )
        }
        assertNull(env.manager.getRecommendationProfile())
        assertEquals(0, env.putCalls)

        var sourceCalls = 0
        env.profileSources = {
            sourceCalls++
            weightedSourcesResponse("sv-built")
        }
        val built = env.manager.getRecommendationProfile()
        assertNotNull(built)
        assertWeightedProfile(built ?: return@runTest, "sv-built")
        assertEquals(1, sourceCalls)
        assertEquals(1, env.putCalls)
        assertEquals(built, env.decodeStoredProfile())

        // Cached in memory within the TTL after building.
        assertEquals(built, env.manager.getRecommendationProfile())
        assertEquals(1, sourceCalls)
    }

    @Test
    fun forceRebuildBypassesCacheAndFallsBackToStoredOnSourceFailure() = runTest {
        val env = FakeVaultEnvironment()
        val seeded = unitProfile(1, "stored", Instant.now().toString(), sourceCount = 2)
        env.seedProfile(seeded)
        var sourceCalls = 0
        env.profileSources = {
            sourceCalls++
            weightedSourcesResponse("forced")
        }
        env.manager.unlockWithPassword(RecommendationVaultFixture.PASSWORD)

        assertEquals(seeded, env.manager.getRecommendationProfile())
        assertEquals(0, sourceCalls)

        val forced = env.manager.getRecommendationProfile(force = true)
        assertNotNull(forced)
        assertWeightedProfile(forced ?: return@runTest, "forced")
        assertEquals(1, sourceCalls)
        assertEquals(1, env.putCalls)
        assertEquals(forced, env.decodeStoredProfile())

        env.profileSources = {
            sourceCalls++
            throw IOException("offline")
        }
        val fallback = env.manager.getRecommendationProfile(force = true)
        assertEquals(forced, fallback)
        assertEquals(2, sourceCalls)
        assertEquals(1, env.putCalls)
    }

    @Test
    fun sourceFailureFallsBackToStaleStoredProfile() = runTest {
        val env = FakeVaultEnvironment()
        val old = unitProfile(0, "old", Instant.now().minusSeconds(20 * 60).toString())
        env.seedProfile(old)
        env.profileSources = { throw IOException("offline") }
        env.manager.unlockWithPassword(RecommendationVaultFixture.PASSWORD)

        assertEquals(old, env.manager.getRecommendationProfile())
        assertEquals(0, env.putCalls)
    }

    @Test
    fun saveConflictStillReturnsBuiltProfileAndKeepsVaultUnlocked() = runTest {
        val env = FakeVaultEnvironment()
        env.manager.unlockWithPassword(RecommendationVaultFixture.PASSWORD)
        env.profileSources = { weightedSourcesResponse("conflict") }
        env.putFailure = ApiException(409, "Vault key version conflict", "Vault key version conflict")

        val built = env.manager.getRecommendationProfile()
        assertNotNull(built)
        assertWeightedProfile(built ?: return@runTest, "conflict")
        assertEquals(1, env.putCalls)
        assertTrue(env.manager.isUnlocked())
        assertEquals(VaultState.Unlocked(3), env.manager.state.value)
        assertEquals(built, env.manager.getRecommendationProfile())
        assertEquals(1, env.putCalls)
    }

    @Test
    fun unparseableBuiltAtTreatsStoredProfileAsStale() = runTest {
        val env = FakeVaultEnvironment()
        env.seedProfile(unitProfile(0, "bad-time", "not-an-instant"))
        var sourceCalls = 0
        env.profileSources = {
            sourceCalls++
            weightedSourcesResponse("rebuilt")
        }
        env.manager.unlockWithPassword(RecommendationVaultFixture.PASSWORD)

        val profile = env.manager.getRecommendationProfile()
        assertNotNull(profile)
        assertWeightedProfile(profile ?: return@runTest, "rebuilt")
        assertEquals(1, sourceCalls)
        assertEquals(1, env.putCalls)
    }

    @Test
    fun discardsStoredProfileWithWrongDimensionOrVaultVersion() = runTest {
        val env = FakeVaultEnvironment()
        val wrongDim = RecommendationProfile(
            v = 1,
            dim = 2,
            vector = listOf(1.0, 0.0),
            sourceCount = 1,
            sourceVersion = "x",
            builtAt = Instant.now().toString(),
        )
        env.seedProfile(wrongDim)
        env.manager.unlockWithPassword(RecommendationVaultFixture.PASSWORD)
        env.profileSources = { null }
        assertNull(env.manager.getRecommendationProfile())
        assertEquals(0, env.putCalls)

        env.manager.lock()
        val fresh = unitProfile(0, "fresh", Instant.now().toString())
        env.seedProfile(fresh, vkVersion = 2)
        env.manager.unlockWithPassword(RecommendationVaultFixture.PASSWORD)
        assertNull(env.manager.getRecommendationProfile())
        assertEquals(0, env.putCalls)
    }

    @Test
    fun rebuiltProfileWithWrongDimensionIsDiscarded() = runTest {
        val env = FakeVaultEnvironment()
        env.profileSources = {
            ProfileSourcesResponse(
                v = 1,
                dim = 2,
                encoding = "int8",
                sources = listOf(
                    ProfileSource(
                        postId = "p1",
                        kind = "fresh",
                        weight = 1.0,
                        vector = int8Vector(2, 1.0 / 127.0, 0 to 127),
                    ),
                ),
                sourceVersion = "sv-dim2",
            )
        }
        env.manager.unlockWithPassword(RecommendationVaultFixture.PASSWORD)
        assertNull(env.manager.getRecommendationProfile())
        assertEquals(0, env.putCalls)
        assertTrue(env.stored.isEmpty())

        env.manager.lock()
        val stored = unitProfile(0, "stored", Instant.now().minusSeconds(20 * 60).toString())
        env.seedProfile(stored)
        env.manager.unlockWithPassword(RecommendationVaultFixture.PASSWORD)
        assertEquals(stored, env.manager.getRecommendationProfile())
        assertEquals(0, env.putCalls)
    }

    private fun int8Vector(dim: Int, scale: Double, vararg entries: Pair<Int, Int>): EncodedVector {
        val bytes = ByteArray(dim)
        for ((index, value) in entries) bytes[index] = value.toByte()
        return EncodedVector(scale = scale, data = Base64.getEncoder().encodeToString(bytes))
    }

    private fun unitProfile(
        index: Int,
        sourceVersion: String,
        builtAt: String,
        sourceCount: Int = 1,
    ): RecommendationProfile = RecommendationProfile(
        v = 1,
        dim = RECOMMENDATION_VECTOR_DIM,
        vector = List(RECOMMENDATION_VECTOR_DIM) { if (it == index) 1.0 else 0.0 },
        sourceCount = sourceCount,
        sourceVersion = sourceVersion,
        builtAt = builtAt,
        model = "weighted-mean-v1",
    )

    private fun weightedSourcesResponse(sourceVersion: String): ProfileSourcesResponse {
        val scale = 1.0 / 127.0
        return ProfileSourcesResponse(
            v = 1,
            dim = RECOMMENDATION_VECTOR_DIM,
            encoding = "int8",
            sources = listOf(
                ProfileSource(
                    postId = "p1",
                    kind = "fresh",
                    weight = 3.0,
                    createdAt = "2026-01-01T00:00:00Z",
                    vector = int8Vector(RECOMMENDATION_VECTOR_DIM, scale, 0 to 127),
                ),
                ProfileSource(
                    postId = "p2",
                    kind = "bookmark",
                    weight = 1.0,
                    vector = int8Vector(RECOMMENDATION_VECTOR_DIM, scale, 1 to 127),
                ),
                ProfileSource(
                    postId = "p3",
                    kind = "view",
                    weight = 0.0,
                    vector = int8Vector(RECOMMENDATION_VECTOR_DIM, scale, 0 to 127),
                ),
                ProfileSource(postId = "p4", kind = "view", weight = 1.0, vector = null),
            ),
            sourceVersion = sourceVersion,
        )
    }

    private fun assertWeightedProfile(profile: RecommendationProfile, expectedSourceVersion: String) {
        assertEquals(1, profile.v)
        assertEquals(RECOMMENDATION_VECTOR_DIM, profile.dim)
        assertEquals(2, profile.sourceCount)
        assertEquals(expectedSourceVersion, profile.sourceVersion)
        assertEquals("weighted-mean-v1", profile.model)
        assertEquals(RECOMMENDATION_VECTOR_DIM, profile.vector.size)
        assertEquals(0.75 / sqrt(0.625), profile.vector[0], 1e-9)
        assertEquals(0.25 / sqrt(0.625), profile.vector[1], 1e-9)
        for (i in 2 until RECOMMENDATION_VECTOR_DIM) {
            assertEquals(0.0, profile.vector[i], 0.0)
        }
    }
}
