package io.github.mikan256.flaxiapulse.data.api

import io.github.mikan256.flaxiapulse.BuildConfig
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

suspend fun FlaxiaApi.getUser(username: String): UserResponse =
    decode(UserResponse.serializer(), get(urlBuilder("api", "users", username).build()))

suspend fun FlaxiaApi.getFollowers(
    username: String,
    cursor: String? = null,
    limit: Int = 20,
): UserListPage {
    val builder = urlBuilder("api", "users", username, "followers").apply {
        addQueryParameter("limit", limit.coerceIn(1, 50).toString())
        if (!cursor.isNullOrBlank()) addQueryParameter("cursor", cursor)
    }
    return decode(UserListPage.serializer(), get(builder.build()))
}

suspend fun FlaxiaApi.getFollowing(
    username: String,
    cursor: String? = null,
    limit: Int = 20,
): UserListPage {
    val builder = urlBuilder("api", "users", username, "following").apply {
        addQueryParameter("limit", limit.coerceIn(1, 50).toString())
        if (!cursor.isNullOrBlank()) addQueryParameter("cursor", cursor)
    }
    return decode(UserListPage.serializer(), get(builder.build()))
}

suspend fun FlaxiaApi.getUserSuggestions(
    query: String,
    limit: Int = 10,
): UserSuggestionsResponse {
    val builder = urlBuilder("api", "users", "suggest").apply {
        addQueryParameter("q", query)
        addQueryParameter("limit", limit.coerceIn(1, 20).toString())
    }
    return decode(UserSuggestionsResponse.serializer(), get(builder.build()))
}

suspend fun FlaxiaApi.follow(username: String): FollowResponse =
    decode(FollowResponse.serializer(), postEmpty(urlBuilder("api", "users", username, "follow").build()))

suspend fun FlaxiaApi.unfollow(username: String): FollowResponse =
    decode(FollowResponse.serializer(), delete(urlBuilder("api", "users", username, "follow").build()))

suspend fun FlaxiaApi.blockUser(username: String): BlockUserResponse =
    decode(BlockUserResponse.serializer(), postEmpty(urlBuilder("api", "users", username, "block").build()))

suspend fun FlaxiaApi.unblockUser(username: String): BlockUserResponse =
    decode(BlockUserResponse.serializer(), delete(urlBuilder("api", "users", username, "block").build()))

suspend fun FlaxiaApi.getBlockedUsers(): BlockedUsersResponse =
    decode(BlockedUsersResponse.serializer(), get(urlBuilder("api", "users", "me", "blocked").build()))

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

suspend fun FlaxiaApi.getMyTitles(): MyTitlesResponse =
    decode(MyTitlesResponse.serializer(), get(urlBuilder("api", "titles", "me").build()))

fun buildEquipTitleJson(titleId: String?): String =
    FlaxiaJson.encodeToString(
        JsonObject.serializer(),
        buildJsonObject {
            put("titleId", titleId?.let { JsonPrimitive(it) } ?: JsonNull)
        },
    )

suspend fun FlaxiaApi.equipTitle(titleId: String?): EquippedTitleResponse {
    val payload = buildEquipTitleJson(titleId)
    val request = Request.Builder()
        .url(urlBuilder("api", "titles", "me", "equipped").build())
        .header("User-Agent", "FlaxiaPulse/${BuildConfig.VERSION_NAME}")
        .header("Accept", "application/json")
        .put(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
        .build()
    return decode(EquippedTitleResponse.serializer(), execute(request))
}

suspend fun FlaxiaApi.createGameTitle(request: GameTitleRequest): GameTitleCreateResponse =
    decode(
        GameTitleCreateResponse.serializer(),
        postJson(
            urlBuilder("api", "titles", "game").build(),
            json.encodeToString(request),
        ),
    )

suspend fun FlaxiaApi.awardGameTitle(request: GameTitleRequest): GameTitleAwardResponse =
    decode(
        GameTitleAwardResponse.serializer(),
        postJson(
            urlBuilder("api", "titles", "game", "award").build(),
            json.encodeToString(request),
        ),
    )

suspend fun FlaxiaApi.updateProfileMultipart(
    request: ProfileUpdateRequest,
    header: UploadableFile? = null,
): UserResponse {
    val body = MultipartBody.Builder()
        .setType(MultipartBody.FORM)
        .addFormDataPart("display_name", request.displayName)
        .addFormDataPart("bio", request.bio)
        .apply {
            if (request.nameColor != null) {
                addFormDataPart("name_color", request.nameColor)
            }
            if (request.equippedTitleId != null) {
                addFormDataPart("equipped_title_id", request.equippedTitleId)
            }
            if (request.removeHeader) {
                addFormDataPart("remove_header", "true")
            }
            if (header != null) {
                addFormDataPart(
                    "header",
                    header.filename,
                    header.bytes.toRequestBody(header.contentType.toMediaType()),
                )
            }
        }
        .build()
    val httpRequest = Request.Builder()
        .url(urlBuilder("api", "users", "me").build())
        .header("User-Agent", "FlaxiaPulse/${BuildConfig.VERSION_NAME}")
        .header("Accept", "application/json")
        .patch(body)
        .build()
    return decode(UserResponse.serializer(), execute(httpRequest))
}
