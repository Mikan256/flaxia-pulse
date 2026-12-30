package io.github.mikan256.flaxiapulse.data.api

import kotlinx.serialization.encodeToString

suspend fun FlaxiaApi.exchange(code: String, verifier: String): ExchangeResponse =
    decode(
        ExchangeResponse.serializer(),
        postJson(
            urlBuilder("api", "auth", "flaxia", "exchange").build(),
            json.encodeToString(ExchangeRequest(code, verifier)),
        ),
    )

suspend fun FlaxiaApi.me(): UserResponse =
    decode(UserResponse.serializer(), get(urlBuilder("api", "me").build()))

suspend fun FlaxiaApi.logout() {
    postEmpty(urlBuilder("api", "auth", "logout").build())
}

suspend fun FlaxiaApi.startReauth(): ReauthStartResponse =
    decode(
        ReauthStartResponse.serializer(),
        postEmpty(urlBuilder("api", "auth", "reauth", "start").build()),
    )
