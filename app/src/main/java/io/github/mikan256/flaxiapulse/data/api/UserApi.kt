package io.github.mikan256.flaxiapulse.data.api

import io.github.mikan256.flaxiapulse.BuildConfig
import kotlinx.serialization.encodeToString
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

suspend fun FlaxiaApi.getUser(username: String): UserResponse =
    decode(UserResponse.serializer(), get(urlBuilder("api", "users", username).build()))

suspend fun FlaxiaApi.follow(username: String): FollowResponse =
    decode(FollowResponse.serializer(), postEmpty(urlBuilder("api", "users", username, "follow").build()))

suspend fun FlaxiaApi.unfollow(username: String): FollowResponse =
    decode(FollowResponse.serializer(), delete(urlBuilder("api", "users", username, "follow").build()))

suspend fun FlaxiaApi.updateProfile(displayName: String, bio: String): UserResponse {
    val payload = json.encodeToString(UpdateProfileRequest(displayName = displayName, bio = bio))
    val request = Request.Builder()
        .url(urlBuilder("api", "users", "me").build())
        .header("User-Agent", "FlaxiaPulse/${BuildConfig.VERSION_NAME}")
        .header("Accept", "application/json")
        .patch(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
        .build()
    return decode(UserResponse.serializer(), execute(request))
}

suspend fun FlaxiaApi.uploadAvatar(bytes: ByteArray, contentType: String): AvatarUploadResponse {
    val request = Request.Builder()
        .url(urlBuilder("api", "users", "me", "avatar").build())
        .header("User-Agent", "FlaxiaPulse/${BuildConfig.VERSION_NAME}")
        .header("Accept", "application/json")
        .post(bytes.toRequestBody(contentType.toMediaType()))
        .build()
    return decode(AvatarUploadResponse.serializer(), execute(request))
}
