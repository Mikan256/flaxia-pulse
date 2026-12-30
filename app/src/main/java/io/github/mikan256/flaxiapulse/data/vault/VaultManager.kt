package io.github.mikan256.flaxiapulse.data.vault

import io.github.mikan256.flaxiapulse.data.api.ApiException
import io.github.mikan256.flaxiapulse.data.api.FlaxiaJson
import io.github.mikan256.flaxiapulse.data.api.ProfileSourcesResponse
import io.github.mikan256.flaxiapulse.data.api.RecommendationProfile
import io.github.mikan256.flaxiapulse.data.api.SaveVaultItemRequest
import io.github.mikan256.flaxiapulse.data.api.VaultItemsResponse
import io.github.mikan256.flaxiapulse.data.api.VaultKeysResponse
import io.github.mikan256.flaxiapulse.data.api.toUserMessage
import io.github.mikan256.flaxiapulse.data.repository.RecommendationRepository
import io.github.mikan256.flaxiapulse.data.repository.VaultRepository
import io.github.mikan256.flaxiapulse.util.RECOMMENDATION_PROFILE_TTL_MS
import io.github.mikan256.flaxiapulse.util.RECOMMENDATION_VECTOR_DIM
import io.github.mikan256.flaxiapulse.util.buildRecommendationProfile
import io.github.mikan256.flaxiapulse.util.isValidRecommendationProfile
import java.io.IOException
import java.time.Instant
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString

@Serializable
data class VaultDraft(
    val id: String,
    val text: String,
    val savedAt: Long,
    val visibility: String = "public",
)

@Serializable
internal data class StoredVaultDraftEnvelope(
    val format: Int = 1,
    val kind: String = "post_draft",
    val value: VaultDraft,
)

@Serializable
internal data class StoredRecommendationEnvelope(
    val format: Int = 1,
    val kind: String = "recommendation_profile",
    val value: RecommendationProfile,
)

sealed interface VaultState {
    data object Unknown : VaultState
    data object Disabled : VaultState
    data object Locked : VaultState
    data class Unlocked(val vkVersion: Int) : VaultState
}

enum class VaultErrorKind {
    WRONG_PASSWORD,
    WRONG_RECOVERY_PHRASE,
    INVALID_RECOVERY_PHRASE,
    MALFORMED_ENVELOPE,
    VAULT_DISABLED,
    LOCKED,
    KEY_CHANGED,
    NOT_FOUND,
    NETWORK,
    GENERIC,
}

class VaultException(
    val kind: VaultErrorKind,
    override val message: String,
    cause: Throwable? = null,
) : Exception(message, cause)

private const val KIND_POST_DRAFT = "post_draft"
private const val KIND_RECOMMENDATION_PROFILE = "recommendation_profile"
private const val RECOMMENDATION_PROFILE_ITEM_ID = "reco-profile-v1"
private val VALID_DRAFT_VISIBILITIES = setOf("public", "unlisted", "private", "direct")

private const val MESSAGE_LOCKED = "Vault をロック解除してください"
private const val MESSAGE_KEY_CHANGED = "Vault の鍵が更新されました。ロック解除し直してください"
private const val MESSAGE_MALFORMED_ENVELOPE = "Vault 情報が不正です"
private const val MESSAGE_WRONG_PASSWORD = "パスワードが正しくありません"
private const val MESSAGE_WRONG_RECOVERY_PHRASE = "リカバリーフレーズが正しくありません"
private const val MESSAGE_INVALID_RECOVERY_PHRASE = "リカバリーフレーズは12〜24語で入力してください"
private const val MESSAGE_VAULT_DISABLED = "Vault が有効になっていません"
private const val MESSAGE_DRAFT_ID_INVALID = "下書き ID が不正です"
private const val MESSAGE_DRAFT_ENCRYPT_FAILED = "下書きを暗号化できませんでした"
private const val MESSAGE_NETWORK = "ネットワークエラーが発生しました。接続を確認してください"
private const val MESSAGE_NOT_FOUND = "Vault のデータが見つかりません"
private const val MESSAGE_GENERIC = "Vault の処理に失敗しました"
private const val MESSAGE_UNLOCK_INTERRUPTED = "Vault のロック解除が中断されました"

/** Validates draft visibility: absent/null restores as `public`, unknown values fail closed to `private`. */
internal fun normalizeDraftVisibility(value: String?): String = when {
    value == null -> "public"
    value in VALID_DRAFT_VISIBILITIES -> value
    else -> "private"
}

/**
 * In-memory Vault session + encrypted `post_draft` storage.
 *
 * The unlocked Vault Key (VK) lives only in memory and is zeroized on [lock]. Nothing here logs
 * key material, passwords, recovery phrases, or draft plaintext.
 */
class VaultManager(
    private val fetchKeys: suspend () -> VaultKeysResponse,
    private val fetchItems: suspend (String) -> VaultItemsResponse,
    private val putItem: suspend (String, SaveVaultItemRequest) -> Unit,
    private val deleteItem: suspend (String, Int) -> Unit,
    private val deleteItemsByKind: suspend (String, Int) -> Unit,
    private val fetchProfileSources: suspend () -> ProfileSourcesResponse? = { null },
) {
    constructor(repository: VaultRepository) : this(
        fetchKeys = { repository.getKeys() },
        fetchItems = { kind -> repository.getItems(kind) },
        putItem = { itemId, request -> repository.putItem(itemId, request) },
        deleteItem = { itemId, vkVersion -> repository.deleteItem(itemId, vkVersion) },
        deleteItemsByKind = { kind, vkVersion -> repository.deleteItemsByKind(kind, vkVersion) },
        fetchProfileSources = { null },
    )

    constructor(
        repository: VaultRepository,
        recommendationRepository: RecommendationRepository,
    ) : this(
        fetchKeys = { repository.getKeys() },
        fetchItems = { kind -> repository.getItems(kind) },
        putItem = { itemId, request -> repository.putItem(itemId, request) },
        deleteItem = { itemId, vkVersion -> repository.deleteItem(itemId, vkVersion) },
        deleteItemsByKind = { kind, vkVersion -> repository.deleteItemsByKind(kind, vkVersion) },
        fetchProfileSources = { recommendationRepository.getProfileSources() },
    )

    private val _state = MutableStateFlow<VaultState>(VaultState.Unknown)
    val state: StateFlow<VaultState> = _state.asStateFlow()

    // All key/cache/state transitions are serialized by keyLock. Key material is read into
    // copies under the lock so a concurrent lock() cannot zeroize a buffer another thread is using.
    private val keyLock = Any()
    private val keyGeneration = AtomicLong(0L)
    private var vk: ByteArray? = null
    private var vkVersion: Int? = null
    private var vaultEnabled: Boolean? = null
    private var cachedProfile: RecommendationProfile? = null
    private var cachedProfileAt: Long = 0L

    suspend fun refreshStatus() {
        val keys = runRemote { fetchKeys() }
        synchronized(keyLock) {
            if (!keys.enabled) {
                vaultEnabled = false
                keyGeneration.incrementAndGet()
                clearKeyLocked()
                _state.value = VaultState.Disabled
                return
            }
            vaultEnabled = true
            val currentKey = vk
            val currentVersion = vkVersion
            val latestVersion = keys.vkVersion
            if (
                currentKey != null &&
                currentVersion != null &&
                latestVersion != null &&
                currentVersion == latestVersion
            ) {
                _state.value = VaultState.Unlocked(currentVersion)
            } else {
                if (currentKey != null || vkVersion != null) {
                    keyGeneration.incrementAndGet()
                    clearKeyLocked()
                }
                _state.value = VaultState.Locked
            }
        }
    }

    suspend fun unlockWithPassword(password: String) {
        if (password.isEmpty()) {
            throw VaultException(VaultErrorKind.WRONG_PASSWORD, MESSAGE_WRONG_PASSWORD)
        }
        val startGeneration = keyGeneration.get()
        val keys = loadEnabledKeysForUnlock()
        val salt = keys.salt
        val kdfParams = keys.kdfParams
        val wrappedVk = keys.wrappedVk
        val version = keys.vkVersion
        if (
            salt.isNullOrEmpty() ||
            kdfParams == null ||
            wrappedVk.isNullOrEmpty() ||
            version == null ||
            version < 1
        ) {
            throw VaultException(VaultErrorKind.MALFORMED_ENVELOPE, MESSAGE_MALFORMED_ENVELOPE)
        }
        val unlockedKey = try {
            withContext(Dispatchers.Default) {
                VaultCrypto.unwrapVaultKeyWithPassword(
                    password = password,
                    saltB64 = salt,
                    iterations = kdfParams.iterations,
                    wrappedVk = wrappedVk,
                    alg = kdfParams.alg,
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: MalformedVaultDataException) {
            throw VaultException(VaultErrorKind.MALFORMED_ENVELOPE, MESSAGE_MALFORMED_ENVELOPE, e)
        } catch (e: WrongVaultSecretException) {
            throw VaultException(VaultErrorKind.WRONG_PASSWORD, MESSAGE_WRONG_PASSWORD, e)
        } catch (e: VaultCryptoException) {
            throw VaultException(VaultErrorKind.GENERIC, MESSAGE_GENERIC, e)
        }
        storeKey(unlockedKey, version, startGeneration)
    }

    suspend fun unlockWithRecoveryPhrase(phrase: String) {
        if (!VaultCrypto.isValidRecoveryPhrase(phrase)) {
            throw VaultException(VaultErrorKind.INVALID_RECOVERY_PHRASE, MESSAGE_INVALID_RECOVERY_PHRASE)
        }
        val startGeneration = keyGeneration.get()
        val keys = loadEnabledKeysForUnlock()
        val recoverySalt = keys.recoverySalt
        val kdfParams = keys.kdfParams
        val recoveryBlob = keys.recoveryBlob
        val version = keys.vkVersion
        if (
            recoverySalt.isNullOrEmpty() ||
            kdfParams == null ||
            recoveryBlob.isNullOrEmpty() ||
            version == null ||
            version < 1
        ) {
            throw VaultException(VaultErrorKind.MALFORMED_ENVELOPE, MESSAGE_MALFORMED_ENVELOPE)
        }
        val unlockedKey = try {
            withContext(Dispatchers.Default) {
                VaultCrypto.unwrapVaultKeyWithRecovery(
                    recoveryPhrase = phrase,
                    recoverySaltB64 = recoverySalt,
                    iterations = kdfParams.iterations,
                    recoveryBlob = recoveryBlob,
                    alg = kdfParams.alg,
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: MalformedVaultDataException) {
            throw VaultException(VaultErrorKind.MALFORMED_ENVELOPE, MESSAGE_MALFORMED_ENVELOPE, e)
        } catch (e: WrongVaultSecretException) {
            throw VaultException(VaultErrorKind.WRONG_RECOVERY_PHRASE, MESSAGE_WRONG_RECOVERY_PHRASE, e)
        } catch (e: VaultCryptoException) {
            throw VaultException(VaultErrorKind.GENERIC, MESSAGE_GENERIC, e)
        }
        storeKey(unlockedKey, version, startGeneration)
    }

    fun lock() {
        synchronized(keyLock) {
            keyGeneration.incrementAndGet()
            clearKeyLocked()
            _state.value = if (vaultEnabled == false) VaultState.Disabled else VaultState.Locked
        }
    }

    fun isUnlocked(): Boolean = synchronized(keyLock) { vk != null && vkVersion != null }

    suspend fun listDrafts(): List<VaultDraft> {
        val (keyCopy, version) = requireUnlocked()
        try {
            val response = runRemote { fetchItems(KIND_POST_DRAFT) }
            return withContext(Dispatchers.Default) {
                val drafts = ArrayList<VaultDraft>()
                for (item in response.items) {
                    if (item.kind != KIND_POST_DRAFT) continue
                    if (item.vkVersion != version) {
                        throw VaultException(VaultErrorKind.KEY_CHANGED, MESSAGE_KEY_CHANGED)
                    }
                    if (!VaultCrypto.isValidVaultItemId(item.id)) continue
                    val plaintext = try {
                        VaultCrypto.decryptItem(keyCopy, item.id, item.itemKeyWrapped, item.payload)
                    } catch (_: VaultCryptoException) {
                        continue
                    }
                    try {
                        val decoded = try {
                            FlaxiaJson.decodeFromString<StoredVaultDraftEnvelope>(
                                String(plaintext, Charsets.UTF_8),
                            )
                        } catch (_: SerializationException) {
                            continue
                        } catch (_: IllegalArgumentException) {
                            continue
                        }
                        if (decoded.format != 1 || decoded.kind != KIND_POST_DRAFT) continue
                        val value = decoded.value
                        if (value.id.isBlank()) continue
                        drafts += value.copy(visibility = normalizeDraftVisibility(value.visibility))
                    } finally {
                        plaintext.fill(0)
                    }
                }
                drafts.sortedByDescending { it.savedAt }
            }
        } finally {
            keyCopy.fill(0)
        }
    }

    suspend fun saveDraft(draft: VaultDraft): VaultDraft {
        val (keyCopy, version) = requireUnlocked()
        try {
            val id = if (draft.id.isBlank()) VaultCrypto.newItemId() else draft.id
            if (!VaultCrypto.isValidVaultItemId(id)) {
                throw VaultException(VaultErrorKind.GENERIC, MESSAGE_DRAFT_ID_INVALID)
            }
            val normalized = draft.copy(
                id = id,
                visibility = normalizeDraftVisibility(draft.visibility),
            )
            val encrypted = try {
                withContext(Dispatchers.Default) {
                    val envelope = StoredVaultDraftEnvelope(
                        format = 1,
                        kind = KIND_POST_DRAFT,
                        value = normalized,
                    )
                    val plaintext = FlaxiaJson
                        .encodeToString<StoredVaultDraftEnvelope>(envelope)
                        .toByteArray(Charsets.UTF_8)
                    try {
                        VaultCrypto.encryptItem(keyCopy, id, plaintext)
                    } finally {
                        plaintext.fill(0)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: VaultCryptoException) {
                throw VaultException(VaultErrorKind.GENERIC, MESSAGE_DRAFT_ENCRYPT_FAILED, e)
            }
            val request = SaveVaultItemRequest(
                itemKeyWrapped = encrypted.itemKeyWrapped,
                payload = encrypted.payload,
                kind = KIND_POST_DRAFT,
                vkVersion = version,
            )
            if (!isUnlockedWithVersion(version)) {
                throw VaultException(VaultErrorKind.LOCKED, MESSAGE_LOCKED)
            }
            runMutation { putItem(id, request) }
            return normalized
        } finally {
            keyCopy.fill(0)
        }
    }

    suspend fun deleteDraft(id: String) {
        val version = requireUnlockedVersion()
        runMutation { deleteItem(id, version) }
    }

    suspend fun deleteAllDrafts() {
        val version = requireUnlockedVersion()
        runMutation { deleteItemsByKind(KIND_POST_DRAFT, version) }
    }

    fun newDraftId(): String = VaultCrypto.newItemId()

    /**
     * Returns the decrypted personal recommendation profile, rebuilding it from interaction
     * signals when missing, stale (15 min TTL), or [force]d. A locked vault or missing signal
     * history yields null so callers fall back to the server-ranked feed. Nothing here logs
     * profile contents or vectors.
     */
    suspend fun getRecommendationProfile(force: Boolean = false): RecommendationProfile? {
        val now = System.currentTimeMillis()
        val cached = synchronized(keyLock) {
            if (vk == null || vkVersion == null) return null
            val profile = cachedProfile
            if (!force && profile != null && now - cachedProfileAt < RECOMMENDATION_PROFILE_TTL_MS) {
                profile
            } else {
                null
            }
        }
        if (cached != null) return cached
        val snapshot = snapshotUnlocked()
        val keyCopy = snapshot.keyCopy
        val version = snapshot.version
        val generation = snapshot.generation
        try {
            val stored = readStoredProfile(keyCopy, version)?.takeIf { it.dim == RECOMMENDATION_VECTOR_DIM }
            if (!isUnlockedWithGeneration(version, generation)) return null
            if (stored != null && !force) {
                val builtAtMs = runCatching { Instant.parse(stored.builtAt).toEpochMilli() }.getOrNull()
                if (builtAtMs != null && now - builtAtMs < RECOMMENDATION_PROFILE_TTL_MS) {
                    if (!cacheProfile(stored, version, generation)) return null
                    return stored
                }
            }
            val rebuilt = rebuildProfile(keyCopy, version, generation)
            if (!isUnlockedWithGeneration(version, generation)) return null
            if (rebuilt != null) {
                if (!cacheProfile(rebuilt, version, generation)) return null
                return rebuilt
            }
            if (stored != null) {
                if (!cacheProfile(stored, version, generation)) return null
                return stored
            }
            return null
        } finally {
            keyCopy.fill(0)
        }
    }

    // ─── Internals ───────────────────────────────────────────────────────────

    private data class UnlockedSnapshot(
        val keyCopy: ByteArray,
        val version: Int,
        val generation: Long,
    )

    private fun snapshotUnlocked(): UnlockedSnapshot {
        synchronized(keyLock) {
            val key = vk
            val version = vkVersion
            if (key == null || version == null) {
                throw VaultException(VaultErrorKind.LOCKED, MESSAGE_LOCKED)
            }
            return UnlockedSnapshot(
                keyCopy = key.copyOf(),
                version = version,
                generation = keyGeneration.get(),
            )
        }
    }

    private fun isUnlockedWithVersion(version: Int): Boolean = synchronized(keyLock) {
        vk != null && vkVersion == version
    }

    private fun isUnlockedWithGeneration(version: Int, generation: Long): Boolean = synchronized(keyLock) {
        vk != null && vkVersion == version && keyGeneration.get() == generation
    }

    private fun cacheProfile(profile: RecommendationProfile, version: Int, generation: Long): Boolean =
        synchronized(keyLock) {
            if (vk == null || vkVersion != version || keyGeneration.get() != generation) {
                false
            } else {
                cachedProfile = profile
                cachedProfileAt = System.currentTimeMillis()
                true
            }
        }

    private suspend fun readStoredProfile(keyCopy: ByteArray, version: Int): RecommendationProfile? {
        try {
            val response = fetchItems(KIND_RECOMMENDATION_PROFILE)
            val item = response.items.firstOrNull { it.id == RECOMMENDATION_PROFILE_ITEM_ID } ?: return null
            if (item.kind != KIND_RECOMMENDATION_PROFILE || item.vkVersion != version) return null
            val plaintext = withContext(Dispatchers.Default) {
                VaultCrypto.decryptItem(keyCopy, item.id, item.itemKeyWrapped, item.payload)
            }
            try {
                val decoded = FlaxiaJson.decodeFromString<StoredRecommendationEnvelope>(
                    String(plaintext, Charsets.UTF_8),
                )
                if (decoded.format != 1 || decoded.kind != KIND_RECOMMENDATION_PROFILE) return null
                val profile = decoded.value
                if (!isValidRecommendationProfile(profile)) return null
                if (profile.dim != RECOMMENDATION_VECTOR_DIM) return null
                return profile
            } finally {
                plaintext.fill(0)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return null
        }
    }

    private suspend fun rebuildProfile(
        keyCopy: ByteArray,
        version: Int,
        generation: Long,
    ): RecommendationProfile? {
        val response = try {
            fetchProfileSources()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        } ?: return null
        val profile = buildRecommendationProfile(response)
            ?.takeIf { it.dim == RECOMMENDATION_VECTOR_DIM }
            ?: return null
        if (!isUnlockedWithGeneration(version, generation)) return null
        saveProfile(keyCopy, version, profile, generation)
        return profile
    }

    private suspend fun saveProfile(
        keyCopy: ByteArray,
        version: Int,
        profile: RecommendationProfile,
        generation: Long,
    ) {
        try {
            val encrypted = withContext(Dispatchers.Default) {
                val envelope = StoredRecommendationEnvelope(
                    format = 1,
                    kind = KIND_RECOMMENDATION_PROFILE,
                    value = profile,
                )
                val plaintext = FlaxiaJson
                    .encodeToString<StoredRecommendationEnvelope>(envelope)
                    .toByteArray(Charsets.UTF_8)
                try {
                    VaultCrypto.encryptItem(keyCopy, RECOMMENDATION_PROFILE_ITEM_ID, plaintext)
                } finally {
                    plaintext.fill(0)
                }
            }
            if (!isUnlockedWithGeneration(version, generation)) return
            val request = SaveVaultItemRequest(
                itemKeyWrapped = encrypted.itemKeyWrapped,
                payload = encrypted.payload,
                kind = KIND_RECOMMENDATION_PROFILE,
                vkVersion = version,
            )
            putItem(RECOMMENDATION_PROFILE_ITEM_ID, request)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // A save failure (including a 409 envelope conflict) must not fail the feed: the
            // in-memory vector stays valid for this session and is rebuilt/saved on next unlock.
        }
    }

    private suspend fun loadEnabledKeysForUnlock(): VaultKeysResponse {
        val keys = runRemote { fetchKeys() }
        synchronized(keyLock) {
            if (!keys.enabled) {
                vaultEnabled = false
                keyGeneration.incrementAndGet()
                clearKeyLocked()
                _state.value = VaultState.Disabled
            } else {
                vaultEnabled = true
                if (_state.value !is VaultState.Unlocked) {
                    _state.value = VaultState.Locked
                }
            }
        }
        if (!keys.enabled) {
            throw VaultException(VaultErrorKind.VAULT_DISABLED, MESSAGE_VAULT_DISABLED)
        }
        return keys
    }

    private fun requireUnlocked(): Pair<ByteArray, Int> {
        val snapshot = snapshotUnlocked()
        return snapshot.keyCopy to snapshot.version
    }

    private fun requireUnlockedVersion(): Int = synchronized(keyLock) {
        if (vk == null || vkVersion == null) {
            throw VaultException(VaultErrorKind.LOCKED, MESSAGE_LOCKED)
        }
        vkVersion!!
    }

    private fun storeKey(newKey: ByteArray, version: Int, expectedGeneration: Long) {
        val stored = synchronized(keyLock) {
            if (keyGeneration.get() != expectedGeneration) {
                newKey.fill(0)
                false
            } else {
                vk?.fill(0)
                vk = newKey
                vkVersion = version
                cachedProfile = null
                cachedProfileAt = 0L
                _state.value = VaultState.Unlocked(version)
                true
            }
        }
        if (!stored) {
            throw VaultException(VaultErrorKind.LOCKED, MESSAGE_UNLOCK_INTERRUPTED)
        }
    }

    private fun clearKeyLocked() {
        vk?.fill(0)
        vk = null
        vkVersion = null
        cachedProfile = null
        cachedProfileAt = 0L
    }

    private suspend fun <T> runRemote(block: suspend () -> T): T {
        try {
            return block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiException) {
            when (e.status) {
                401 -> throw e
                404 -> throw VaultException(VaultErrorKind.NOT_FOUND, MESSAGE_NOT_FOUND, e)
                else -> throw VaultException(VaultErrorKind.GENERIC, e.toUserMessage(), e)
            }
        } catch (e: IOException) {
            throw VaultException(VaultErrorKind.NETWORK, MESSAGE_NETWORK, e)
        }
    }

    private suspend fun <T> runMutation(block: suspend () -> T): T {
        try {
            return block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiException) {
            when (e.status) {
                401 -> throw e
                404 -> throw VaultException(VaultErrorKind.NOT_FOUND, MESSAGE_NOT_FOUND, e)
                409 -> {
                    lock()
                    throw VaultException(VaultErrorKind.KEY_CHANGED, MESSAGE_KEY_CHANGED, e)
                }
                else -> throw VaultException(VaultErrorKind.GENERIC, e.toUserMessage(), e)
            }
        } catch (e: IOException) {
            throw VaultException(VaultErrorKind.NETWORK, MESSAGE_NETWORK, e)
        }
    }
}
