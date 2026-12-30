package io.github.mikan256.flaxiapulse.data.repository

import io.github.mikan256.flaxiapulse.data.api.FlaxiaApi
import io.github.mikan256.flaxiapulse.data.api.SrpProof
import io.github.mikan256.flaxiapulse.data.api.User
import io.github.mikan256.flaxiapulse.data.api.startReauth
import io.github.mikan256.flaxiapulse.data.auth.AuthManager
import io.github.mikan256.flaxiapulse.data.auth.AuthState
import io.github.mikan256.flaxiapulse.util.Srp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext

class AuthRepository(
    private val authManager: AuthManager,
    private val api: FlaxiaApi? = null,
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

    /**
     * Starts SRP re-authentication for the current account and returns a single-use proof body.
     * The PBKDF2/SRP math runs off the main dispatcher. 401 from reauth/start means the session
     * itself expired, so authedCall clears it as usual; wrong-password 401s only happen later on
     * vault endpoints that must not clear the session.
     */
    suspend fun createSrpProof(password: String): SrpProof {
        val client = api ?: throw IllegalStateException("FlaxiaApi is not configured for AuthRepository")
        val challenge = authedCall(authManager) { client.startReauth() }
        try {
            return withContext(Dispatchers.Default) {
                Srp.srpProofFromChallenge(password, challenge)
            }
        } catch (e: CancellationException) {
            throw e
        }
    }

    fun clearAuthError() {
        authManager.clearAuthError()
    }
}
