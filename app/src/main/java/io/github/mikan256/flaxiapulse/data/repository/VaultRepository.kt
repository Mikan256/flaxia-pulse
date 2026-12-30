package io.github.mikan256.flaxiapulse.data.repository

import io.github.mikan256.flaxiapulse.data.api.ApiException
import io.github.mikan256.flaxiapulse.data.api.FlaxiaApi
import io.github.mikan256.flaxiapulse.data.api.SaveVaultItemRequest
import io.github.mikan256.flaxiapulse.data.api.TheiaSessionsResponse
import io.github.mikan256.flaxiapulse.data.api.VaultEnableRequest
import io.github.mikan256.flaxiapulse.data.api.VaultEnableResponse
import io.github.mikan256.flaxiapulse.data.api.VaultItemsResponse
import io.github.mikan256.flaxiapulse.data.api.VaultKeyUpdateResponse
import io.github.mikan256.flaxiapulse.data.api.VaultKeysResponse
import io.github.mikan256.flaxiapulse.data.api.VaultUpdateKeysRequest
import io.github.mikan256.flaxiapulse.data.api.deleteVaultItem
import io.github.mikan256.flaxiapulse.data.api.deleteVaultItemsByKind
import io.github.mikan256.flaxiapulse.data.api.enableVault
import io.github.mikan256.flaxiapulse.data.api.getTheiaSessionKeys
import io.github.mikan256.flaxiapulse.data.api.getVaultItems
import io.github.mikan256.flaxiapulse.data.api.getVaultKeys
import io.github.mikan256.flaxiapulse.data.api.putVaultItem
import io.github.mikan256.flaxiapulse.data.api.updateVaultKeys
import io.github.mikan256.flaxiapulse.data.auth.AuthManager
import kotlinx.coroutines.CancellationException

class VaultRepository(
    private val api: FlaxiaApi,
    private val authManager: AuthManager,
) {
    suspend fun getKeys(): VaultKeysResponse = authedCall(authManager) { api.getVaultKeys() }

    suspend fun getItems(kind: String): VaultItemsResponse =
        authedCall(authManager) { api.getVaultItems(kind) }

    suspend fun putItem(itemId: String, request: SaveVaultItemRequest) {
        authedCall(authManager) { api.putVaultItem(itemId, request) }
    }

    suspend fun deleteItem(itemId: String, vkVersion: Int) {
        try {
            authedCall(authManager) { api.deleteVaultItem(itemId, vkVersion) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiException) {
            if (e.status != 404) throw e
        }
    }

    suspend fun deleteItemsByKind(kind: String, vkVersion: Int) {
        try {
            authedCall(authManager) { api.deleteVaultItemsByKind(kind, vkVersion) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiException) {
            if (e.status != 404) throw e
        }
    }

    suspend fun getTheiaSessionKeys(): TheiaSessionsResponse =
        authedCall(authManager) { api.getTheiaSessionKeys() }

    /**
     * Deliberately NOT wrapped in authedCall: a 401 here means the current-password SRP proof was
     * wrong, not that the app session expired. Clearing cookies would log the user out on a typo.
     */
    suspend fun enableVault(request: VaultEnableRequest): VaultEnableResponse =
        api.enableVault(request)

    /** Deliberately NOT wrapped in authedCall for the same wrong-password 401 reason as above. */
    suspend fun updateVaultKeys(request: VaultUpdateKeysRequest): VaultKeyUpdateResponse =
        api.updateVaultKeys(request)
}
