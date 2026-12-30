package io.github.mikan256.flaxiapulse.data.api

suspend fun FlaxiaApi.getUser(username: String): UserResponse =
    decode(UserResponse.serializer(), get(urlBuilder("api", "users", username).build()))

suspend fun FlaxiaApi.follow(username: String): FollowResponse =
    decode(FollowResponse.serializer(), postEmpty(urlBuilder("api", "users", username, "follow").build()))

suspend fun FlaxiaApi.unfollow(username: String): FollowResponse =
    decode(FollowResponse.serializer(), delete(urlBuilder("api", "users", username, "follow").build()))
