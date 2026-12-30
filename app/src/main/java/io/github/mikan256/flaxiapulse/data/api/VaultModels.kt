package io.github.mikan256.flaxiapulse.data.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class VaultKdfParams(
    val alg: String = "PBKDF2-SHA256",
    val iterations: Int = 600_000,
)

@Serializable
data class VaultDevice(
    val id: String = "",
    val label: String = "",
    val state: String = "",
    @SerialName("created_at") val createdAt: String? = null,
)

@Serializable
data class VaultKeysResponse(
    val enabled: Boolean = false,
    val salt: String? = null,
    @SerialName("recovery_salt") val recoverySalt: String? = null,
    @SerialName("kdf_params") val kdfParams: VaultKdfParams? = null,
    @SerialName("wrapped_vk") val wrappedVk: String? = null,
    @SerialName("recovery_blob") val recoveryBlob: String? = null,
    @SerialName("vk_version") val vkVersion: Int? = null,
    val devices: List<VaultDevice> = emptyList(),
)

@Serializable
data class VaultItem(
    val id: String = "",
    @SerialName("item_key_wrapped") val itemKeyWrapped: String = "",
    val payload: String = "",
    val kind: String = "",
    @SerialName("vk_version") val vkVersion: Int = 0,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
)

@Serializable
data class VaultItemsResponse(
    val items: List<VaultItem> = emptyList(),
)

@Serializable
data class SaveVaultItemRequest(
    @SerialName("item_key_wrapped") val itemKeyWrapped: String,
    val payload: String,
    val kind: String,
    @SerialName("vk_version") val vkVersion: Int,
)

data class VaultItemCiphertext(
    val itemId: String,
    val itemKeyWrapped: String,
    val payload: String,
)

@Serializable
data class TheiaSessionKey(
    val id: String = "",
    @SerialName("item_key_wrapped") val itemKeyWrapped: String = "",
    @SerialName("vk_version") val vkVersion: Int = 0,
)

@Serializable
data class TheiaSessionsResponse(
    val sessions: List<TheiaSessionKey> = emptyList(),
)

@Serializable
data class VaultEnableRequest(
    @SerialName("current_srp") val currentSrp: SrpProof,
    val salt: String,
    @SerialName("recovery_salt") val recoverySalt: String,
    @SerialName("kdf_params") val kdfParams: VaultKdfParams,
    @SerialName("wrapped_vk") val wrappedVk: String,
    @SerialName("recovery_blob") val recoveryBlob: String,
)

@Serializable
data class VaultEnableResponse(
    val enabled: Boolean = false,
    @SerialName("vk_version") val vkVersion: Int = 1,
    @SerialName("device_id") val deviceId: String? = null,
)

@Serializable
data class TheiaSessionKeyInventoryEntry(
    val id: String,
    @SerialName("item_key_wrapped") val itemKeyWrapped: String,
    @SerialName("item_key_wrapped_before") val itemKeyWrappedBefore: String,
)

@Serializable
data class VaultUpdateKeysRequest(
    @SerialName("current_srp") val currentSrp: SrpProof,
    @SerialName("vk_version") val vkVersion: Int,
    val salt: String,
    @SerialName("recovery_salt") val recoverySalt: String,
    @SerialName("kdf_params") val kdfParams: VaultKdfParams,
    @SerialName("wrapped_vk") val wrappedVk: String,
    @SerialName("recovery_blob") val recoveryBlob: String,
    @SerialName("theia_session_keys") val theiaSessionKeys: List<TheiaSessionKeyInventoryEntry>,
)

@Serializable
data class VaultKeyUpdateResponse(
    val enabled: Boolean = false,
    @SerialName("vk_version") val vkVersion: Int = 0,
)
