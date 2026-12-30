package io.github.mikan256.flaxiapulse.data.repository

import io.github.mikan256.flaxiapulse.data.api.User
import io.github.mikan256.flaxiapulse.data.auth.AuthManager
import io.github.mikan256.flaxiapulse.data.auth.AuthState
import kotlinx.coroutines.flow.StateFlow

class AuthRepository(
    private val authManager: AuthManager,
) {
    val authState: StateFlow<AuthState> = authManager.authState
    val lastAuthError: StateFlow<String?> = authManager.lastAuthError

    fun createLoginUrl(register: Boolean, darkTheme: Boolean): String =
        authManager.createLoginUrl(register, darkTheme)

    suspend fun handleAuthCallback(rawUrl: String) {
        authManager.handleCallback(rawUrl)
    }

    suspend fun refreshSession() {
        authManager.refreshSession()
    }

    suspend fun refreshCurrentUser(): User = authManager.refreshCurrentUser()

    suspend fun logout() {
        authManager.logout()
    }

    fun clearAuthError() {
        authManager.clearAuthError()
    }
}
