package io.github.mikan256.flaxiapulse.data.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ExchangeResponse(
    val success: Boolean = false,
)

@Serializable
data class ExchangeRequest(
    val code: String,
    val verifier: String,
)

@Serializable
data class ReauthStartResponse(
    @SerialName("challenge_id") val challengeId: String = "",
    val salt: String = "",
    @SerialName("B") val serverB: String = "",
    @SerialName("srp_kdf") val srpKdf: String? = null,
)

@Serializable
data class SrpProof(
    @SerialName("challenge_id") val challengeId: String,
    @SerialName("A") val a: String,
    @SerialName("M1") val m1: String,
)
