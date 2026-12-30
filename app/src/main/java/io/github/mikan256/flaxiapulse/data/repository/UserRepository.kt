package io.github.mikan256.flaxiapulse.data.repository

import io.github.mikan256.flaxiapulse.data.api.AvatarUploadResponse
import io.github.mikan256.flaxiapulse.data.api.FlaxiaApi
import io.github.mikan256.flaxiapulse.data.api.FollowResponse
import io.github.mikan256.flaxiapulse.data.api.UserResponse
import io.github.mikan256.flaxiapulse.data.api.follow
import io.github.mikan256.flaxiapulse.data.api.getUser
import io.github.mikan256.flaxiapulse.data.api.unfollow
import io.github.mikan256.flaxiapulse.data.api.updateProfile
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
}
