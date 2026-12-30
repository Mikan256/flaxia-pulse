package io.github.mikan256.flaxiapulse.data.auth

import android.content.Context
import android.content.SharedPreferences
import io.github.mikan256.flaxiapulse.data.api.ApiException
import io.github.mikan256.flaxiapulse.data.api.FlaxiaApi
import io.github.mikan256.flaxiapulse.data.api.User
import io.github.mikan256.flaxiapulse.data.api.exchange
import io.github.mikan256.flaxiapulse.data.api.logout
import io.github.mikan256.flaxiapulse.data.api.me
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException

class AuthManager(
    private val api: FlaxiaApi,
    private val cookieStore: CookieStore,
    context: Context,
) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _authState = MutableStateFlow<AuthState>(AuthState.Loading)
    val authState: StateFlow<AuthState> = _authState.asStateFlow()

    private val _lastAuthError = MutableStateFlow<String?>(null)
    val lastAuthError: StateFlow<String?> = _lastAuthError.asStateFlow()

    private val mutex = Mutex()
    private var sessionVersion = 0

    fun createLoginUrl(register: Boolean, darkTheme: Boolean): String {
        val verifier = Pkce.generateVerifier()
        val state = Pkce.generateState()
        // Persist the pending PKCE parameters before the browser opens.
        prefs.edit()
            .putString(KEY_VERIFIER, verifier)
            .putString(KEY_STATE, state)
            .commit()
        _lastAuthError.value = null
        return Pkce.buildLoginUrl(
            challenge = Pkce.challengeFor(verifier),
            state = state,
            register = register,
            darkTheme = darkTheme,
        )
    }

    suspend fun handleCallback(rawUrl: String): Boolean = mutex.withLock {
        val callback = Pkce.parseAuthCallback(rawUrl)
        if (callback == null) {
            _lastAuthError.value = "認証コールバックが不正です。もう一度ログインしてください"
            if (_authState.value is AuthState.Loading) {
                _authState.value = AuthState.LoggedOut
            }
            return false
        }

        val verifier = prefs.getString(KEY_VERIFIER, null)
        val expectedState = prefs.getString(KEY_STATE, null)
        if (verifier.isNullOrBlank() || expectedState.isNullOrBlank() || callback.state != expectedState) {
            clearPending()
            _lastAuthError.value = "認証状態が一致しません。もう一度ログインしてください"
            if (_authState.value is AuthState.Loading) {
                _authState.value = AuthState.LoggedOut
            }
            return false
        }

        val wasLoggedIn = _authState.value is AuthState.LoggedIn
        if (!wasLoggedIn) {
            _authState.value = AuthState.Loading
        }

        try {
            api.exchange(callback.code, verifier)
            clearPending()
            val user = api.me().user
            sessionVersion++
            _authState.value = AuthState.LoggedIn(user)
            _lastAuthError.value = null
            return true
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            _lastAuthError.value = NETWORK_ERROR_MESSAGE
            if (!wasLoggedIn) {
                _authState.value = AuthState.LoggedOut
            }
            return false
        } catch (e: ApiException) {
            _lastAuthError.value = when {
                e.status == 429 -> "リクエストが多すぎます。しばらく待ってからお試しください"
                e.status == 410 || e.errorCode == "authentication_moved" ->
                    "認証方式が変更されました。ログインボタンからログインしてください"
                e.status == 401 || e.status == 400 || e.status == 403 ->
                    "ログインに失敗しました。もう一度お試しください"
                else -> e.message
            }
            if (!wasLoggedIn) {
                _authState.value = AuthState.LoggedOut
            }
            return false
        } catch (e: Exception) {
            _lastAuthError.value = NETWORK_ERROR_MESSAGE
            if (!wasLoggedIn) {
                _authState.value = AuthState.LoggedOut
            }
            return false
        } finally {
            clearPending()
        }
    }

    suspend fun refreshCurrentUser(): User = mutex.withLock {
        try {
            val user = api.me().user
            _authState.value = AuthState.LoggedIn(user)
            user
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiException) {
            if (e.status == 401) {
                cookieStore.clear()
                _authState.value = AuthState.LoggedOut
            }
            throw e
        }
    }

    suspend fun refreshSession() = mutex.withLock {
        if (_authState.value is AuthState.LoggedIn) return@withLock
        if (!cookieStore.hasSession()) {
            _authState.value = AuthState.LoggedOut
            return@withLock
        }
        try {
            val user = api.me().user
            sessionVersion++
            _authState.value = AuthState.LoggedIn(user)
            _lastAuthError.value = null
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiException) {
            if (e.status == 401) {
                cookieStore.clear()
            }
            _authState.value = AuthState.LoggedOut
        } catch (e: IOException) {
            // Keep the stored cookies; the session might still be valid.
            _authState.value = AuthState.LoggedOut
        } catch (e: Exception) {
            _authState.value = AuthState.LoggedOut
        }
    }

    suspend fun logout() = mutex.withLock {
        try {
            api.logout()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Local logout must succeed even if the server cannot be reached.
        } finally {
            cookieStore.clear()
            sessionVersion++
            _authState.value = AuthState.LoggedOut
            _lastAuthError.value = null
        }
    }

    suspend fun currentSessionVersion(): Int = mutex.withLock { sessionVersion }

    suspend fun handleUnauthorized(expectedSessionVersion: Int) {
        mutex.withLock {
            // A late 401 from an older request must not wipe a newer session.
            if (expectedSessionVersion != sessionVersion) return@withLock
            cookieStore.clear()
            if (_authState.value !is AuthState.LoggedOut) {
                _authState.value = AuthState.LoggedOut
            }
        }
    }

    fun clearAuthError() {
        _lastAuthError.value = null
    }

    private fun clearPending() {
        prefs.edit()
            .remove(KEY_VERIFIER)
            .remove(KEY_STATE)
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "flaxia_auth"
        private const val KEY_VERIFIER = "pending_verifier"
        private const val KEY_STATE = "pending_state"
        private const val NETWORK_ERROR_MESSAGE = "通信エラーが発生しました。もう一度お試しください"
    }
}
