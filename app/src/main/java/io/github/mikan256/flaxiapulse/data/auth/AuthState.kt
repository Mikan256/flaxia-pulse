package io.github.mikan256.flaxiapulse.data.auth

import io.github.mikan256.flaxiapulse.data.api.User

sealed interface AuthState {
    data object Loading : AuthState
    data object LoggedOut : AuthState
    data class LoggedIn(val user: User) : AuthState
}
