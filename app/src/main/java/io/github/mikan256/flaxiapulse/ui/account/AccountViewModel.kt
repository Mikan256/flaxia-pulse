package io.github.mikan256.flaxiapulse.ui.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.mikan256.flaxiapulse.data.auth.AuthState
import io.github.mikan256.flaxiapulse.data.repository.AuthRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AccountActionState(
    val isLoggingOut: Boolean = false,
    val message: String? = null,
)

class AccountViewModel(private val authRepository: AuthRepository) : ViewModel() {
    val authState: StateFlow<AuthState> = authRepository.authState
    val lastAuthError: StateFlow<String?> = authRepository.lastAuthError

    private val _actionState = MutableStateFlow(AccountActionState())
    val actionState: StateFlow<AccountActionState> = _actionState.asStateFlow()

    fun createLoginUrl(register: Boolean, darkTheme: Boolean): String =
        authRepository.createLoginUrl(register, darkTheme)

    fun logout() {
        if (_actionState.value.isLoggingOut) return
        _actionState.update { it.copy(isLoggingOut = true) }
        viewModelScope.launch {
            try {
                authRepository.logout()
                _actionState.update { it.copy(isLoggingOut = false, message = "ログアウトしました") }
            } finally {
                _actionState.update { it.copy(isLoggingOut = false) }
            }
        }
    }

    fun onBrowserOpenFailed() {
        _actionState.update { it.copy(message = "ブラウザを開けませんでした") }
    }

    fun consumeMessage() {
        _actionState.update { it.copy(message = null) }
    }

    companion object {
        fun factory(authRepository: AuthRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer { AccountViewModel(authRepository) }
        }
    }
}
