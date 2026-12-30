package io.github.mikan256.flaxiapulse.data.repository

import io.github.mikan256.flaxiapulse.data.api.ApiException
import io.github.mikan256.flaxiapulse.data.api.FlaxiaApi
import io.github.mikan256.flaxiapulse.data.api.SaveVaultItemRequest
import io.github.mikan256.flaxiapulse.data.api.VaultItemsResponse
import io.github.mikan256.flaxiapulse.data.api.VaultKeysResponse
import io.github.mikan256.flaxiapulse.data.api.deleteVaultItem
import io.github.mikan256.flaxiapulse.data.api.deleteVaultItemsByKind
import io.github.mikan256.flaxiapulse.data.api.getVaultItems
import io.github.mikan256.flaxiapulse.data.api.getVaultKeys
import io.github.mikan256.flaxiapulse.data.api.putVaultItem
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
}
