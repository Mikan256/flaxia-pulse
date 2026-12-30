package io.github.mikan256.flaxiapulse.data.repository

import io.github.mikan256.flaxiapulse.data.api.ApiException
import io.github.mikan256.flaxiapulse.data.auth.AuthManager
import kotlinx.coroutines.CancellationException

internal suspend fun <T> authedCall(authManager: AuthManager, block: suspend () -> T): T {
    val sessionVersion = authManager.currentSessionVersion()
    return try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: ApiException) {
        if (e.status == 401) {
            authManager.handleUnauthorized(sessionVersion)
        }
        throw e
    }
}
