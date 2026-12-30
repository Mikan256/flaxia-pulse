package io.github.mikan256.flaxiapulse.data.api

import io.github.mikan256.flaxiapulse.BuildConfig
import kotlinx.serialization.encodeToString
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

suspend fun FlaxiaApi.getVaultKeys(): VaultKeysResponse =
    decode(VaultKeysResponse.serializer(), get(urlBuilder("api", "vault", "keys").build()))

suspend fun FlaxiaApi.getVaultItems(kind: String): VaultItemsResponse {
    val url = urlBuilder("api", "vault", "items")
        .addQueryParameter("kind", kind)
        .build()
    return decode(VaultItemsResponse.serializer(), get(url))
}

suspend fun FlaxiaApi.putVaultItem(itemId: String, request: SaveVaultItemRequest) {
    val payload = json.encodeToString(request)
    val httpRequest = Request.Builder()
        .url(urlBuilder("api", "vault", "items", itemId).build())
        .header("User-Agent", "FlaxiaPulse/${BuildConfig.VERSION_NAME}")
        .header("Accept", "application/json")
        .put(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
        .build()
    execute(httpRequest)
}

suspend fun FlaxiaApi.deleteVaultItem(itemId: String, vkVersion: Int) {
    val url = urlBuilder("api", "vault", "items", itemId)
        .addQueryParameter("vk_version", vkVersion.toString())
        .build()
    delete(url)
}

suspend fun FlaxiaApi.deleteVaultItemsByKind(kind: String, vkVersion: Int) {
    val url = urlBuilder("api", "vault", "items")
        .addQueryParameter("kind", kind)
        .addQueryParameter("vk_version", vkVersion.toString())
        .build()
    delete(url)
}

suspend fun FlaxiaApi.getTheiaSessionKeys(): TheiaSessionsResponse {
    val url = urlBuilder("api", "theia", "sessions")
        .addQueryParameter("keys", "1")
        .build()
    return decode(TheiaSessionsResponse.serializer(), get(url))
}

suspend fun FlaxiaApi.enableVault(request: VaultEnableRequest): VaultEnableResponse {
    val payload = json.encodeToString(request)
    return decode(
        VaultEnableResponse.serializer(),
        postJson(urlBuilder("api", "vault", "keys").build(), payload),
    )
}

suspend fun FlaxiaApi.updateVaultKeys(request: VaultUpdateKeysRequest): VaultKeyUpdateResponse {
    val payload = json.encodeToString(request)
    val httpRequest = Request.Builder()
        .url(urlBuilder("api", "vault", "keys").build())
        .header("User-Agent", "FlaxiaPulse/${BuildConfig.VERSION_NAME}")
        .header("Accept", "application/json")
        .put(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
        .build()
    return decode(VaultKeyUpdateResponse.serializer(), execute(httpRequest))
}
