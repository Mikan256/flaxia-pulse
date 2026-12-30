package io.github.mikan256.flaxiapulse.data.vault

import io.github.mikan256.flaxiapulse.data.api.ApiException
import io.github.mikan256.flaxiapulse.data.api.SrpProof
import io.github.mikan256.flaxiapulse.data.api.TheiaSessionKey
import io.github.mikan256.flaxiapulse.data.api.VaultEnableRequest
import io.github.mikan256.flaxiapulse.data.api.VaultEnableResponse
import io.github.mikan256.flaxiapulse.data.api.VaultItem
import io.github.mikan256.flaxiapulse.data.api.VaultItemsResponse
import io.github.mikan256.flaxiapulse.data.api.VaultKdfParams
import io.github.mikan256.flaxiapulse.data.api.VaultKeyUpdateResponse
import io.github.mikan256.flaxiapulse.data.api.VaultKeysResponse
import io.github.mikan256.flaxiapulse.data.api.VaultUpdateKeysRequest
import io.github.mikan256.flaxiapulse.util.Bip39
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

private object OldVaultEnvelope {
    const val PASSWORD = "correct horse battery staple"
    const val OLD_PHRASE =
        "abandon abandon abandon abandon abandon abandon abandon abandon abandon abandon abandon about"
    val vk = ByteArray(VAULT_KEY_BYTES) { (it * 5 + 7).toByte() }
    val oldSalt = ByteArray(VAULT_SALT_BYTES) { (it + 1).toByte() }
    val oldRecoverySalt = ByteArray(VAULT_SALT_BYTES) { (it + 21).toByte() }
    val kdfParams = VaultKdfParams(alg = VAULT_KDF_ALG, iterations = VAULT_KDF_MIN_ITERATIONS)
    val wrappedVk: String by lazy {
        val kek = VaultCrypto.deriveKek(PASSWORD, oldSalt, kdfParams.iterations)
        try {
            VaultCrypto.wrapWithKey(kek, vk, CONTEXT_VK_PASSWORD)
        } finally {
            kek.fill(0)
        }
    }
    val recoveryBlob: String by lazy {
        val rek = VaultCrypto.deriveKek(OLD_PHRASE, oldRecoverySalt, kdfParams.iterations)
        try {
            VaultCrypto.wrapWithKey(rek, vk, CONTEXT_VK_RECOVERY)
        } finally {
            rek.fill(0)
        }
    }
}

private class ProvisionFixture(
    initiallyEnabled: Boolean = false,
    version: Int = 3,
) {
    val password = OldVaultEnvelope.PASSWORD
    val oldPhrase = OldVaultEnvelope.OLD_PHRASE
    val vk = OldVaultEnvelope.vk
    val oldSalt = OldVaultEnvelope.oldSalt
    val oldRecoverySalt = OldVaultEnvelope.oldRecoverySalt

    var keysResponse: VaultKeysResponse = VaultKeysResponse(enabled = false)
    val stored = mutableListOf<VaultItem>()
    var proofCalls = 0
    var lastProofPassword: String? = null
    var proofToReturn: SrpProof? = SrpProof("challenge-1", "A1", "M1")
    var proofFailure: Exception? = null
    var enableCalls = 0
    var lastEnableRequest: VaultEnableRequest? = null
    var enableFailure: Exception? = null
    var enableResponse: VaultEnableResponse? = VaultEnableResponse(enabled = true, vkVersion = 1)
    var theiaCalls = 0
    var theiaFailure: Exception? = null
    var theiaSessions: List<TheiaSessionKey>? = emptyList()
    var updateCalls = 0
    var lastUpdateRequest: VaultUpdateKeysRequest? = null
    var updateFailure: Exception? = null
    var updateResponse: VaultKeyUpdateResponse? = VaultKeyUpdateResponse(enabled = true, vkVersion = version + 1)
    var updateGate: CompletableDeferred<Unit>? = null
    var updateStarted: CompletableDeferred<Unit>? = null
    var simulateServer = true
    val manager: VaultManager

    init {
        if (initiallyEnabled) {
            val kdfParams = OldVaultEnvelope.kdfParams
            keysResponse = VaultKeysResponse(
                enabled = true,
                salt = VaultCrypto.encodeB64(oldSalt),
                recoverySalt = VaultCrypto.encodeB64(oldRecoverySalt),
                kdfParams = kdfParams,
                wrappedVk = OldVaultEnvelope.wrappedVk,
                recoveryBlob = OldVaultEnvelope.recoveryBlob,
                vkVersion = version,
            )
        }
        manager = VaultManager(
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
            deleteItem = { itemId, itemVersion ->
                stored.removeAll { it.id == itemId && it.vkVersion == itemVersion }
            },
            deleteItemsByKind = { kind, itemVersion ->
                stored.removeAll { it.kind == kind && it.vkVersion == itemVersion }
            },
            fetchProfileSources = { null },
            createSrpProof = { pwd ->
                proofCalls++
                lastProofPassword = pwd
                proofFailure?.let { throw it }
                proofToReturn
            },
            fetchTheiaSessionKeys = {
                theiaCalls++
                theiaFailure?.let { throw it }
                theiaSessions
            },
            enableVaultRequest = { request ->
                enableCalls++
                lastEnableRequest = request
                enableFailure?.let { throw it }
                val response = enableResponse
                if (response != null && simulateServer) {
                    keysResponse = VaultKeysResponse(
                        enabled = true,
                        salt = request.salt,
                        recoverySalt = request.recoverySalt,
                        kdfParams = request.kdfParams,
                        wrappedVk = request.wrappedVk,
                        recoveryBlob = request.recoveryBlob,
                        vkVersion = response.vkVersion,
                    )
                }
                response
            },
            updateVaultKeysRequest = { request ->
                updateCalls++
                lastUpdateRequest = request
                updateStarted?.complete(Unit)
                val gate = updateGate
                if (gate != null) gate.await()
                updateFailure?.let { throw it }
                val response = updateResponse
                if (response != null && simulateServer) {
                    val nextVersion = response.vkVersion
                    keysResponse = keysResponse.copy(
                        enabled = true,
                        salt = request.salt,
                        recoverySalt = request.recoverySalt,
                        kdfParams = request.kdfParams,
                        wrappedVk = request.wrappedVk,
                        recoveryBlob = request.recoveryBlob,
                        vkVersion = nextVersion,
                    )
                    for (index in stored.indices) {
                        stored[index] = stored[index].copy(vkVersion = nextVersion)
                    }
                    theiaSessions = theiaSessions?.map { it.copy(vkVersion = nextVersion) }
                }
                response
            },
        )
    }
}

class VaultManagerProvisionTest {
    @Test
    fun generateRecoveryPhraseIsValid24WordBip39() {
        val fixture = ProvisionFixture(initiallyEnabled = false)
        val phrase = fixture.manager.generateRecoveryPhrase()
        assertEquals(24, phrase.split(' ').size)
        assertTrue(Bip39.isValidMnemonic(phrase))
        assertNotEquals(phrase, fixture.manager.generateRecoveryPhrase())
    }

    @Test
    fun enableVaultCreatesEnvelopeUnlocksAndBothSecretsDecryptSameVaultKey() = runTest {
        val fixture = ProvisionFixture(initiallyEnabled = false)
        val manager = fixture.manager
        manager.refreshStatus()
        assertEquals(VaultState.Disabled, manager.state.value)

        val password = "correct horse battery staple"
        val phrase = Bip39.generateMnemonic(24)
        manager.enableVault(password, "  $phrase \n")

        assertEquals(1, fixture.proofCalls)
        assertEquals(password, fixture.lastProofPassword)
        assertEquals(1, fixture.enableCalls)
        assertEquals(VaultState.Unlocked(1), manager.state.value)
        assertTrue(manager.isUnlocked())

        val request = fixture.lastEnableRequest ?: throw AssertionError("missing enable request")
        assertEquals("challenge-1", request.currentSrp.challengeId)
        assertEquals("A1", request.currentSrp.a)
        assertEquals("M1", request.currentSrp.m1)
        assertTrue(VaultCrypto.isValidB64(request.salt, VAULT_SALT_BYTES))
        assertTrue(VaultCrypto.isValidB64(request.recoverySalt, VAULT_SALT_BYTES))
        assertEquals(VaultKdfParams(alg = VAULT_KDF_ALG, iterations = DEFAULT_KDF_ITERATIONS), request.kdfParams)
        assertTrue(VaultCrypto.isValidWrappedKey(request.wrappedVk))
        assertTrue(VaultCrypto.isValidWrappedKey(request.recoveryBlob))

        // Password unlock succeeds against the uploaded envelope and decrypts an item.
        manager.lock()
        assertEquals(VaultState.Locked, manager.state.value)
        manager.unlockWithPassword(password)
        assertEquals(VaultState.Unlocked(1), manager.state.value)
        val draft = VaultDraft(
            id = manager.newDraftId(),
            text = "vault secret draft",
            savedAt = 1234L,
        )
        manager.saveDraft(draft)
        assertEquals(1, fixture.stored.size)
        assertEquals(1, fixture.stored[0].vkVersion)

        // Recovery unlock derives the same VK from recovery_blob and decrypts that item.
        manager.lock()
        manager.unlockWithRecoveryPhrase(phrase)
        assertEquals(VaultState.Unlocked(1), manager.state.value)
        assertEquals(listOf(draft), manager.listDrafts())
    }

    @Test
    fun enableVaultRejectsBadInputAndAlreadyEnabledBeforeApiCalls() = runTest {
        val disabled = ProvisionFixture(initiallyEnabled = false)
        disabled.manager.refreshStatus()
        val validPhrase = Bip39.generateMnemonic(24)

        expectVaultError(VaultErrorKind.WRONG_PASSWORD) {
            disabled.manager.enableVault("   ", validPhrase)
        }
        expectVaultError(VaultErrorKind.INVALID_RECOVERY_PHRASE) {
            disabled.manager.enableVault("pw", "abandon ".repeat(11) + "abandon")
        }
        expectVaultError(VaultErrorKind.INVALID_RECOVERY_PHRASE) {
            disabled.manager.enableVault("pw", List(12) { "word$it" }.joinToString(" "))
        }
        assertEquals(0, disabled.proofCalls)
        assertEquals(0, disabled.enableCalls)
        assertFalse(disabled.manager.isUnlocked())
        assertEquals(VaultState.Disabled, disabled.manager.state.value)

        val enabled = ProvisionFixture(initiallyEnabled = true)
        val error = expectVaultError(VaultErrorKind.GENERIC) {
            enabled.manager.enableVault("pw", validPhrase)
        }
        assertEquals("Vault は既に有効になっています", error.message)
        assertEquals(0, enabled.proofCalls)
        assertEquals(0, enabled.enableCalls)
    }

    @Test
    fun enableVaultMapsWrongPassword401WithoutUnlockingOrClearingState() = runTest {
        val fixture = ProvisionFixture(initiallyEnabled = false)
        fixture.manager.refreshStatus()
        assertEquals(VaultState.Disabled, fixture.manager.state.value)
        fixture.enableFailure = ApiException(
            401,
            "Current password is incorrect",
            "Current password is incorrect",
        )
        val phrase = Bip39.generateMnemonic(24)
        val error = expectVaultError(VaultErrorKind.WRONG_PASSWORD) {
            fixture.manager.enableVault("wrong-password", phrase)
        }
        assertEquals("パスワードが正しくありません", error.message)
        assertEquals(1, fixture.enableCalls)
        assertEquals(1, fixture.proofCalls)
        assertFalse(fixture.manager.isUnlocked())
        assertEquals(VaultState.Disabled, fixture.manager.state.value)
    }

    @Test
    fun rotateVaultEnvelopeRewrapsSameKeyAdvancesVersionAndKeepsItemReadable() = runTest {
        val fixture = ProvisionFixture(initiallyEnabled = true, version = 3)
        val manager = fixture.manager
        manager.unlockWithPassword(fixture.password)
        assertEquals(VaultState.Unlocked(3), manager.state.value)

        val draft = VaultDraft(
            id = manager.newDraftId(),
            text = "still readable after rotation",
            savedAt = 555L,
        )
        manager.saveDraft(draft)
        assertEquals(1, fixture.stored.size)
        assertEquals(3, fixture.stored[0].vkVersion)

        val theiaWrapped = VaultCrypto.wrapWithKey(
            fixture.vk,
            ByteArray(VAULT_KEY_BYTES) { (it + 9).toByte() },
            VaultCrypto.itemContext(CONTEXT_ITEM_KEY, "session-1"),
        )
        val session = TheiaSessionKey(
            id = "session-1",
            itemKeyWrapped = theiaWrapped,
            vkVersion = 3,
        )
        fixture.theiaSessions = listOf(session)
        val newPhrase = Bip39.generateMnemonic(24)

        manager.rotateVaultEnvelope(fixture.password, "  $newPhrase \n")

        assertEquals(1, fixture.theiaCalls)
        assertEquals(1, fixture.proofCalls)
        assertEquals(fixture.password, fixture.lastProofPassword)
        assertEquals(1, fixture.updateCalls)
        assertEquals(VaultState.Unlocked(4), manager.state.value)
        assertTrue(manager.isUnlocked())

        val request = fixture.lastUpdateRequest ?: throw AssertionError("missing update request")
        assertEquals(3, request.vkVersion)
        assertEquals("challenge-1", request.currentSrp.challengeId)
        assertTrue(VaultCrypto.isValidB64(request.salt, VAULT_SALT_BYTES))
        assertTrue(VaultCrypto.isValidB64(request.recoverySalt, VAULT_SALT_BYTES))
        assertNotEquals(VaultCrypto.encodeB64(fixture.oldSalt), request.salt)
        assertNotEquals(VaultCrypto.encodeB64(fixture.oldRecoverySalt), request.recoverySalt)
        assertEquals(VAULT_KDF_ALG, request.kdfParams.alg)
        assertEquals(VAULT_KDF_MIN_ITERATIONS, request.kdfParams.iterations)
        assertTrue(VaultCrypto.isValidWrappedKey(request.wrappedVk))
        assertTrue(VaultCrypto.isValidWrappedKey(request.recoveryBlob))
        assertEquals(1, request.theiaSessionKeys.size)
        val entry = request.theiaSessionKeys[0]
        assertEquals("session-1", entry.id)
        assertEquals(theiaWrapped, entry.itemKeyWrapped)
        assertEquals(theiaWrapped, entry.itemKeyWrappedBefore)

        // Same VK kept: the item bumped to vk_version 4 still decrypts immediately.
        assertEquals(listOf(draft), manager.listDrafts())

        // New envelope opens with the password (new salt) and the new recovery phrase only.
        manager.lock()
        manager.unlockWithPassword(fixture.password)
        assertEquals(VaultState.Unlocked(4), manager.state.value)
        manager.lock()
        manager.unlockWithRecoveryPhrase(newPhrase)
        assertEquals(VaultState.Unlocked(4), manager.state.value)
        manager.lock()
        expectVaultError(VaultErrorKind.WRONG_RECOVERY_PHRASE) {
            manager.unlockWithRecoveryPhrase(fixture.oldPhrase)
        }
    }

    @Test
    fun rotateVaultEnvelopeRejectsLockedBlankPasswordAndInvalidPhrase() = runTest {
        val locked = ProvisionFixture(initiallyEnabled = false)
        expectVaultError(VaultErrorKind.LOCKED) {
            locked.manager.rotateVaultEnvelope("pw", Bip39.generateMnemonic(24))
        }

        val fixture = ProvisionFixture(initiallyEnabled = true, version = 3)
        val manager = fixture.manager
        manager.unlockWithPassword(fixture.password)
        val validPhrase = Bip39.generateMnemonic(24)

        expectVaultError(VaultErrorKind.WRONG_PASSWORD) {
            manager.rotateVaultEnvelope("   ", validPhrase)
        }
        val invalid = expectVaultError(VaultErrorKind.INVALID_RECOVERY_PHRASE) {
            manager.rotateVaultEnvelope(fixture.password, "abandon ".repeat(11) + "abandon")
        }
        assertEquals("リカバリーフレーズが正しくありません", invalid.message)
        assertEquals(0, fixture.theiaCalls)
        assertEquals(0, fixture.proofCalls)
        assertEquals(0, fixture.updateCalls)
        assertEquals(VaultState.Unlocked(3), manager.state.value)
    }

    @Test
    fun rotateVaultEnvelopeVersionAndTheiaMismatchesLock() = runTest {
        val validPhrase = Bip39.generateMnemonic(24)

        val versionFixture = ProvisionFixture(initiallyEnabled = true, version = 3)
        versionFixture.manager.unlockWithPassword(versionFixture.password)
        versionFixture.keysResponse = versionFixture.keysResponse.copy(vkVersion = 2)
        expectVaultError(VaultErrorKind.KEY_CHANGED) {
            versionFixture.manager.rotateVaultEnvelope(versionFixture.password, validPhrase)
        }
        assertEquals(0, versionFixture.updateCalls)
        assertEquals(0, versionFixture.proofCalls)
        assertFalse(versionFixture.manager.isUnlocked())
        assertEquals(VaultState.Locked, versionFixture.manager.state.value)

        val theiaFixture = ProvisionFixture(initiallyEnabled = true, version = 3)
        theiaFixture.manager.unlockWithPassword(theiaFixture.password)
        theiaFixture.theiaSessions = listOf(
            TheiaSessionKey(id = "stale-session", itemKeyWrapped = "a.b", vkVersion = 2),
        )
        expectVaultError(VaultErrorKind.KEY_CHANGED) {
            theiaFixture.manager.rotateVaultEnvelope(theiaFixture.password, validPhrase)
        }
        assertEquals(1, theiaFixture.theiaCalls)
        assertEquals(0, theiaFixture.updateCalls)
        assertEquals(0, theiaFixture.proofCalls)
        assertFalse(theiaFixture.manager.isUnlocked())
        assertEquals(VaultState.Locked, theiaFixture.manager.state.value)

        val missingFixture = ProvisionFixture(initiallyEnabled = true, version = 3)
        missingFixture.manager.unlockWithPassword(missingFixture.password)
        missingFixture.theiaSessions = null
        val error = expectVaultError(VaultErrorKind.GENERIC) {
            missingFixture.manager.rotateVaultEnvelope(missingFixture.password, validPhrase)
        }
        assertEquals("Theia セッション情報を取得できませんでした", error.message)
        assertEquals(0, missingFixture.updateCalls)
        assertEquals(VaultState.Unlocked(3), missingFixture.manager.state.value)
    }

    @Test
    fun rotateVaultEnvelopeMapsUpdateErrors() = runTest {
        val validPhrase = Bip39.generateMnemonic(24)

        val fixture401 = ProvisionFixture(initiallyEnabled = true, version = 3)
        fixture401.manager.unlockWithPassword(fixture401.password)
        fixture401.updateFailure = ApiException(
            401,
            "Current password is incorrect",
            "Current password is incorrect",
        )
        val wrongPassword = expectVaultError(VaultErrorKind.WRONG_PASSWORD) {
            fixture401.manager.rotateVaultEnvelope(fixture401.password, validPhrase)
        }
        assertEquals("パスワードが正しくありません", wrongPassword.message)
        assertEquals(1, fixture401.updateCalls)
        assertTrue(fixture401.manager.isUnlocked())
        assertEquals(VaultState.Unlocked(3), fixture401.manager.state.value)

        val fixture409 = ProvisionFixture(initiallyEnabled = true, version = 3)
        fixture409.manager.unlockWithPassword(fixture409.password)
        fixture409.updateFailure = ApiException(409, "Vault key version conflict", "Vault key version conflict")
        val conflict = expectVaultError(VaultErrorKind.KEY_CHANGED) {
            fixture409.manager.rotateVaultEnvelope(fixture409.password, validPhrase)
        }
        assertEquals("Vault の鍵バージョンが競合しました。もう一度ロック解除してください", conflict.message)
        assertEquals(1, fixture409.updateCalls)
        assertFalse(fixture409.manager.isUnlocked())
        assertEquals(VaultState.Locked, fixture409.manager.state.value)

        val fixture404 = ProvisionFixture(initiallyEnabled = true, version = 3)
        fixture404.manager.unlockWithPassword(fixture404.password)
        fixture404.updateFailure = ApiException(404, "Vault not enabled", "Vault not enabled")
        val disabled = expectVaultError(VaultErrorKind.VAULT_DISABLED) {
            fixture404.manager.rotateVaultEnvelope(fixture404.password, validPhrase)
        }
        assertEquals("Vault が有効になっていません", disabled.message)
        assertFalse(fixture404.manager.isUnlocked())
        assertEquals(VaultState.Locked, fixture404.manager.state.value)

        val fixtureNetwork = ProvisionFixture(initiallyEnabled = true, version = 3)
        fixtureNetwork.manager.unlockWithPassword(fixtureNetwork.password)
        fixtureNetwork.updateFailure = IOException("offline")
        val network = expectVaultError(VaultErrorKind.NETWORK) {
            fixtureNetwork.manager.rotateVaultEnvelope(fixtureNetwork.password, validPhrase)
        }
        assertEquals("ネットワークエラーが発生しました。接続を確認してください", network.message)
        assertTrue(fixtureNetwork.manager.isUnlocked())
        assertEquals(VaultState.Unlocked(3), fixtureNetwork.manager.state.value)

        val fixtureProof = ProvisionFixture(initiallyEnabled = true, version = 3)
        fixtureProof.manager.unlockWithPassword(fixtureProof.password)
        fixtureProof.proofToReturn = null
        val proofError = expectVaultError(VaultErrorKind.GENERIC) {
            fixtureProof.manager.rotateVaultEnvelope(fixtureProof.password, validPhrase)
        }
        assertEquals("再認証に失敗しました", proofError.message)
        assertEquals(1, fixtureProof.proofCalls)
        assertEquals(0, fixtureProof.updateCalls)
        assertEquals(VaultState.Unlocked(3), fixtureProof.manager.state.value)
    }

    @Test
    fun lockDuringRotateAbortsAndDoesNotResurrectUnlockedState() = runTest {
        val fixture = ProvisionFixture(initiallyEnabled = true, version = 3)
        val manager = fixture.manager
        manager.unlockWithPassword(fixture.password)
        val started = CompletableDeferred<Unit>()
        val gate = CompletableDeferred<Unit>()
        fixture.updateStarted = started
        fixture.updateGate = gate
        val newPhrase = Bip39.generateMnemonic(24)

        val job = async {
            runCatching {
                manager.rotateVaultEnvelope(fixture.password, newPhrase)
            }
        }
        started.await()
        manager.lock()
        assertEquals(VaultState.Locked, manager.state.value)
        gate.complete(Unit)

        val error = job.await().exceptionOrNull()
        assertTrue(error is VaultException)
        assertEquals(VaultErrorKind.LOCKED, (error as VaultException).kind)
        assertEquals(
            "サーバー側で Vault が更新されました。もう一度ロック解除してください",
            error.message,
        )
        assertFalse(manager.isUnlocked())
        assertEquals(VaultState.Locked, manager.state.value)
    }

    @Test
    fun rotateHandlesTheiaFetchFailure() = runTest {
        val fixture = ProvisionFixture(initiallyEnabled = true, version = 3)
        fixture.manager.unlockWithPassword(fixture.password)
        fixture.theiaFailure = IOException("offline")
        val error = expectVaultError(VaultErrorKind.NETWORK) {
            fixture.manager.rotateVaultEnvelope(fixture.password, Bip39.generateMnemonic(24))
        }
        assertNotNull(error)
        assertEquals(VaultState.Unlocked(3), fixture.manager.state.value)
        assertEquals(0, fixture.proofCalls)
        assertEquals(0, fixture.updateCalls)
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
