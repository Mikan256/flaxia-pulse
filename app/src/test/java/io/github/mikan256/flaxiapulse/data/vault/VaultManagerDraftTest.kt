package io.github.mikan256.flaxiapulse.data.vault

import io.github.mikan256.flaxiapulse.data.api.ApiException
import io.github.mikan256.flaxiapulse.data.api.FlaxiaJson
import io.github.mikan256.flaxiapulse.data.api.VaultItem
import io.github.mikan256.flaxiapulse.data.api.VaultItemsResponse
import io.github.mikan256.flaxiapulse.data.api.VaultKdfParams
import io.github.mikan256.flaxiapulse.data.api.VaultKeysResponse
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VaultManagerDraftTest {
    @Test
    fun draftEnvelopeMatchesWebJsonShapeAndVisibilityNormalization() {
        val draft = VaultDraft(
            id = "abcdefghijklmnopqrstuv",
            text = "hello",
            savedAt = 1700000000000L,
            visibility = "unlisted",
        )
        val encoded = FlaxiaJson.encodeToString<StoredVaultDraftEnvelope>(
            StoredVaultDraftEnvelope(format = 1, kind = "post_draft", value = draft),
        )
        assertEquals(
            """{"format":1,"kind":"post_draft","value":{"id":"abcdefghijklmnopqrstuv","text":"hello","savedAt":1700000000000,"visibility":"unlisted"}}""",
            encoded,
        )

        val decoded = FlaxiaJson.decodeFromString<StoredVaultDraftEnvelope>(
            """{"format":1,"kind":"post_draft","value":{"id":"abcdefghijklmnopqrstuv","text":"hello","savedAt":1700000000000,"visibility":"unlisted"},"extra":true}""",
        )
        assertEquals(draft, decoded.value)

        val legacy = FlaxiaJson.decodeFromString<StoredVaultDraftEnvelope>(
            """{"format":1,"kind":"post_draft","value":{"id":"abcdefghijklmnopqrstuv","text":"legacy","savedAt":1}}""",
        )
        assertEquals("public", legacy.value.visibility)

        assertEquals("public", normalizeDraftVisibility("public"))
        assertEquals("unlisted", normalizeDraftVisibility("unlisted"))
        assertEquals("private", normalizeDraftVisibility("private"))
        assertEquals("direct", normalizeDraftVisibility("direct"))
        assertEquals("private", normalizeDraftVisibility("friends"))
        assertEquals("public", normalizeDraftVisibility(null))
        assertEquals("private", normalizeDraftVisibility(""))
    }

    @Test
    fun lockedDisabledAndInvalidInputsAreRejected() = runTest {
        var keysResponse = VaultKeysResponse(enabled = false)
        val manager = VaultManager(
            fetchKeys = { keysResponse },
            fetchItems = { VaultItemsResponse() },
            putItem = { _, _ -> },
            deleteItem = { _, _ -> },
            deleteItemsByKind = { _, _ -> },
        )

        assertEquals(VaultState.Unknown, manager.state.value)
        assertFalse(manager.isUnlocked())

        expectVaultError(VaultErrorKind.LOCKED) { manager.listDrafts() }
        expectVaultError(VaultErrorKind.LOCKED) {
            manager.saveDraft(VaultDraft(id = "abcdefghij", text = "x", savedAt = 1L))
        }
        expectVaultError(VaultErrorKind.LOCKED) { manager.deleteDraft("abcdefghij") }
        expectVaultError(VaultErrorKind.LOCKED) { manager.deleteAllDrafts() }

        manager.refreshStatus()
        assertEquals(VaultState.Disabled, manager.state.value)
        manager.lock()
        assertEquals(VaultState.Disabled, manager.state.value)

        expectVaultError(VaultErrorKind.VAULT_DISABLED) { manager.unlockWithPassword("pw") }
        assertEquals(VaultState.Disabled, manager.state.value)

        expectVaultError(VaultErrorKind.WRONG_PASSWORD) { manager.unlockWithPassword("") }
        expectVaultError(VaultErrorKind.INVALID_RECOVERY_PHRASE) {
            manager.unlockWithRecoveryPhrase("one two three")
        }

        keysResponse = VaultKeysResponse(
            enabled = true,
            salt = VaultCrypto.encodeB64(ByteArray(VAULT_SALT_BYTES) { 1 }),
            kdfParams = VaultKdfParams(iterations = 0),
            wrappedVk = VaultCrypto.wrapWithKey(
                ByteArray(VAULT_KEY_BYTES) { 2 },
                ByteArray(VAULT_KEY_BYTES) { 3 },
                CONTEXT_VK_PASSWORD,
            ),
            vkVersion = 1,
        )
        expectVaultError(VaultErrorKind.MALFORMED_ENVELOPE) { manager.unlockWithPassword("pw") }
        assertEquals(VaultState.Locked, manager.state.value)

        // Valid recovery word count but missing recovery envelope fields -> malformed, no KDF.
        val validWords = (1..12).joinToString(" ") { "word$it" }
        expectVaultError(VaultErrorKind.MALFORMED_ENVELOPE) {
            manager.unlockWithRecoveryPhrase(validWords)
        }
    }

    @Test
    fun unlockSaveListDeleteAndKeyChangeRoundTrip() = runTest {
        val password = "correct horse battery staple"
        val salt = ByteArray(VAULT_SALT_BYTES) { (it + 1).toByte() }
        val vk = ByteArray(VAULT_KEY_BYTES) { (it * 3 + 5).toByte() }
        val kek = VaultCrypto.deriveKek(password, salt, VAULT_KDF_MIN_ITERATIONS)
        val wrappedVk = VaultCrypto.wrapWithKey(kek, vk, CONTEXT_VK_PASSWORD)
        kek.fill(0)

        val keysResponse = VaultKeysResponse(
            enabled = true,
            salt = VaultCrypto.encodeB64(salt),
            kdfParams = VaultKdfParams(alg = "PBKDF2-SHA256", iterations = VAULT_KDF_MIN_ITERATIONS),
            wrappedVk = wrappedVk,
            vkVersion = 3,
        )
        val stored = mutableListOf<VaultItem>()
        var putConflict = false
        val manager = VaultManager(
            fetchKeys = { keysResponse },
            fetchItems = { kind -> VaultItemsResponse(items = stored.filter { it.kind == kind }) },
            putItem = { itemId, request ->
                if (putConflict) {
                    throw ApiException(409, "Vault key version conflict", "Vault key version conflict")
                }
                stored.removeAll { it.id == itemId }
                stored += VaultItem(
                    id = itemId,
                    itemKeyWrapped = request.itemKeyWrapped,
                    payload = request.payload,
                    kind = request.kind,
                    vkVersion = request.vkVersion,
                )
            },
            deleteItem = { itemId, version ->
                stored.removeAll { it.id == itemId && it.vkVersion == version }
            },
            deleteItemsByKind = { kind, version ->
                stored.removeAll { it.kind == kind && it.vkVersion == version }
            },
        )

        manager.refreshStatus()
        assertEquals(VaultState.Locked, manager.state.value)
        manager.unlockWithPassword(password)
        assertEquals(VaultState.Unlocked(3), manager.state.value)
        assertTrue(manager.isUnlocked())

        val first = VaultDraft(
            id = manager.newDraftId(),
            text = "secret one",
            savedAt = 100L,
            visibility = "direct",
        )
        assertEquals(first, manager.saveDraft(first))
        assertEquals(1, stored.size)
        assertEquals("post_draft", stored[0].kind)
        assertEquals(3, stored[0].vkVersion)
        assertFalse(stored[0].payload.contains("secret one"))
        assertFalse(stored[0].itemKeyWrapped.contains("secret one"))

        val second = VaultDraft(
            id = manager.newDraftId(),
            text = "secret two",
            savedAt = 200L,
            visibility = "friends",
        )
        val savedSecond = manager.saveDraft(second)
        assertEquals("private", savedSecond.visibility)
        assertEquals(2, stored.size)

        val generated = manager.saveDraft(
            VaultDraft(id = "", text = "secret three", savedAt = 50L, visibility = "public"),
        )
        assertTrue(VaultCrypto.isValidVaultItemId(generated.id))
        assertEquals("public", generated.visibility)
        assertEquals(3, stored.size)

        val drafts = manager.listDrafts()
        assertEquals(3, drafts.size)
        assertEquals(200L, drafts[0].savedAt)
        assertEquals("secret two", drafts[0].text)
        assertEquals("private", drafts[0].visibility)
        assertEquals(100L, drafts[1].savedAt)
        assertEquals("direct", drafts[1].visibility)
        assertEquals(50L, drafts[2].savedAt)

        // A returned row with a newer vk_version fails as KEY_CHANGED.
        val staleItemId = manager.newDraftId()
        stored += VaultItem(
            id = staleItemId,
            itemKeyWrapped = "bad.wrapped",
            payload = "bad.payload",
            kind = "post_draft",
            vkVersion = 2,
        )
        expectVaultError(VaultErrorKind.KEY_CHANGED) { manager.listDrafts() }
        stored.removeAll { it.id == staleItemId }
        assertTrue(manager.isUnlocked())

        manager.deleteDraft(first.id)
        assertEquals(2, stored.size)
        assertTrue(stored.none { it.id == first.id })
        manager.deleteAllDrafts()
        assertTrue(stored.isEmpty())
        assertTrue(manager.listDrafts().isEmpty())

        putConflict = true
        expectVaultError(VaultErrorKind.KEY_CHANGED) {
            manager.saveDraft(
                VaultDraft(id = manager.newDraftId(), text = "conflict", savedAt = 300L),
            )
        }
        assertEquals(VaultState.Locked, manager.state.value)
        assertFalse(manager.isUnlocked())
        expectVaultError(VaultErrorKind.LOCKED) { manager.listDrafts() }
    }

    @Test
    fun listDraftsSkipsMalformedItemsAndReturnsAllDraftsSorted() = runTest {
        val password = "correct horse battery staple"
        val salt = ByteArray(VAULT_SALT_BYTES) { (it + 1).toByte() }
        val vk = ByteArray(VAULT_KEY_BYTES) { (it * 3 + 5).toByte() }
        val kek = VaultCrypto.deriveKek(password, salt, VAULT_KDF_MIN_ITERATIONS)
        val wrappedVk = VaultCrypto.wrapWithKey(kek, vk, CONTEXT_VK_PASSWORD)
        kek.fill(0)
        val keysResponse = VaultKeysResponse(
            enabled = true,
            salt = VaultCrypto.encodeB64(salt),
            kdfParams = VaultKdfParams(alg = "PBKDF2-SHA256", iterations = VAULT_KDF_MIN_ITERATIONS),
            wrappedVk = wrappedVk,
            vkVersion = 1,
        )
        val stored = mutableListOf<VaultItem>()
        val manager = VaultManager(
            fetchKeys = { keysResponse },
            fetchItems = { kind -> VaultItemsResponse(items = stored.filter { it.kind == kind }) },
            putItem = { itemId, request ->
                stored.removeAll { it.id == itemId }
                stored += VaultItem(
                    id = itemId,
                    itemKeyWrapped = request.itemKeyWrapped,
                    payload = request.payload,
                    kind = request.kind,
                    vkVersion = request.vkVersion,
                )
            },
            deleteItem = { _, _ -> },
            deleteItemsByKind = { _, _ -> },
        )
        manager.refreshStatus()
        manager.unlockWithPassword(password)

        val saved = (1..22).map { index ->
            manager.saveDraft(
                VaultDraft(
                    id = manager.newDraftId(),
                    text = "draft-$index",
                    savedAt = index.toLong(),
                ),
            )
        }

        stored += VaultItem(
            id = VaultCrypto.newItemId(),
            itemKeyWrapped = "not-a-wrapped-key",
            payload = "not-a-wrapped-payload",
            kind = "post_draft",
            vkVersion = 1,
        )
        val malformedJsonId = VaultCrypto.newItemId()
        val garbageCipher = VaultCrypto.encryptItem(
            vk,
            malformedJsonId,
            "not json".toByteArray(Charsets.UTF_8),
        )
        stored += VaultItem(
            id = malformedJsonId,
            itemKeyWrapped = garbageCipher.itemKeyWrapped,
            payload = garbageCipher.payload,
            kind = "post_draft",
            vkVersion = 1,
        )
        stored += VaultItem(
            id = "short",
            itemKeyWrapped = "bad.wrapped",
            payload = "bad.payload",
            kind = "post_draft",
            vkVersion = 1,
        )
        stored += VaultItem(
            id = VaultCrypto.newItemId(),
            itemKeyWrapped = "bad.wrapped",
            payload = "bad.payload",
            kind = "other_kind",
            vkVersion = 1,
        )

        val drafts = manager.listDrafts()
        assertEquals(22, drafts.size)
        assertEquals((22 downTo 1).map { "draft-$it" }, drafts.map { it.text })
        assertEquals(saved.reversed().map { it.id }, drafts.map { it.id })
    }

    @Test
    fun lockDuringUnlockAbortsDerivedKeyAndStaysLocked() = runTest {
        val password = "correct horse battery staple"
        val salt = ByteArray(VAULT_SALT_BYTES) { (it + 1).toByte() }
        val vk = ByteArray(VAULT_KEY_BYTES) { (it * 3 + 5).toByte() }
        val kek = VaultCrypto.deriveKek(password, salt, VAULT_KDF_MIN_ITERATIONS)
        val wrappedVk = VaultCrypto.wrapWithKey(kek, vk, CONTEXT_VK_PASSWORD)
        kek.fill(0)
        val keysResponse = VaultKeysResponse(
            enabled = true,
            salt = VaultCrypto.encodeB64(salt),
            kdfParams = VaultKdfParams(alg = "PBKDF2-SHA256", iterations = VAULT_KDF_MIN_ITERATIONS),
            wrappedVk = wrappedVk,
            vkVersion = 1,
        )
        val started = CompletableDeferred<Unit>()
        val gate = CompletableDeferred<Unit>()
        var gated = true
        val manager = VaultManager(
            fetchKeys = {
                if (gated) {
                    gated = false
                    started.complete(Unit)
                    gate.await()
                }
                keysResponse
            },
            fetchItems = { VaultItemsResponse() },
            putItem = { _, _ -> },
            deleteItem = { _, _ -> },
            deleteItemsByKind = { _, _ -> },
        )

        val unlockJob = async { runCatching { manager.unlockWithPassword(password) } }
        started.await()
        manager.lock()
        assertEquals(VaultState.Locked, manager.state.value)
        gate.complete(Unit)

        val outcome = unlockJob.await()
        val error = outcome.exceptionOrNull()
        assertTrue(error is VaultException)
        assertEquals(VaultErrorKind.LOCKED, (error as VaultException).kind)
        assertFalse(manager.isUnlocked())
        assertEquals(VaultState.Locked, manager.state.value)
    }

    private suspend fun expectVaultError(
        expectedKind: VaultErrorKind,
        block: suspend () -> Unit,
    ): VaultException {
        try {
            block()
        } catch (e: VaultException) {
            assertEquals(expectedKind, e.kind)
            return e
        }
        throw AssertionError("Expected VaultException($expectedKind)")
    }
}
