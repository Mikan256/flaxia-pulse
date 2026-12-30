package io.github.mikan256.flaxiapulse.data.api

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
