package io.github.mikan256.flaxiapulse.data.repository

import io.github.mikan256.flaxiapulse.data.api.AvatarUploadResponse
import io.github.mikan256.flaxiapulse.data.api.EquippedTitleResponse
import io.github.mikan256.flaxiapulse.data.api.FlaxiaApi
import io.github.mikan256.flaxiapulse.data.api.FollowResponse
import io.github.mikan256.flaxiapulse.data.api.GameTitleAwardResponse
import io.github.mikan256.flaxiapulse.data.api.GameTitleCreateResponse
import io.github.mikan256.flaxiapulse.data.api.GameTitleRequest
import io.github.mikan256.flaxiapulse.data.api.MyTitlesResponse
import io.github.mikan256.flaxiapulse.data.api.ProfileUpdateRequest
import io.github.mikan256.flaxiapulse.data.api.UploadableFile
import io.github.mikan256.flaxiapulse.data.api.UserResponse
import io.github.mikan256.flaxiapulse.data.api.awardGameTitle
import io.github.mikan256.flaxiapulse.data.api.createGameTitle
import io.github.mikan256.flaxiapulse.data.api.equipTitle
import io.github.mikan256.flaxiapulse.data.api.follow
import io.github.mikan256.flaxiapulse.data.api.getMyTitles
import io.github.mikan256.flaxiapulse.data.api.getUser
import io.github.mikan256.flaxiapulse.data.api.unfollow
import io.github.mikan256.flaxiapulse.data.api.updateProfile
import io.github.mikan256.flaxiapulse.data.api.updateProfileMultipart
import io.github.mikan256.flaxiapulse.data.api.uploadAvatar
import io.github.mikan256.flaxiapulse.data.auth.AuthManager

class UserRepository(
    private val api: FlaxiaApi,
    private val authManager: AuthManager,
) {
    suspend fun getUser(username: String): UserResponse = api.getUser(username)

    suspend fun follow(username: String): FollowResponse =
        authedCall(authManager) { api.follow(username) }

    suspend fun unfollow(username: String): FollowResponse =
        authedCall(authManager) { api.unfollow(username) }

    suspend fun updateProfile(displayName: String, bio: String): UserResponse =
        authedCall(authManager) { api.updateProfile(displayName, bio) }

    suspend fun uploadAvatar(bytes: ByteArray, contentType: String): AvatarUploadResponse =
        authedCall(authManager) { api.uploadAvatar(bytes, contentType) }

    suspend fun getMyTitles(): MyTitlesResponse =
        authedCall(authManager) { api.getMyTitles() }

    suspend fun createGameTitle(request: GameTitleRequest): GameTitleCreateResponse =
        authedCall(authManager) { api.createGameTitle(request) }

    suspend fun awardGameTitle(request: GameTitleRequest): GameTitleAwardResponse =
        authedCall(authManager) { api.awardGameTitle(request) }

    suspend fun equipTitle(titleId: String?): EquippedTitleResponse =
        authedCall(authManager) { api.equipTitle(titleId) }

    suspend fun updateProfile(request: ProfileUpdateRequest, header: UploadableFile? = null): UserResponse =
        authedCall(authManager) {
            val updated = api.updateProfileMultipart(request, header)
            // Upstream multipart PATCH treats an empty `bio` part as "leave unchanged",
            // so clearing the bio requires the JSON PATCH branch which persists `bio: ""`.
            if (request.bio.isEmpty()) {
                api.updateProfile(request.displayName, "")
            } else {
                updated
            }
        }
}
