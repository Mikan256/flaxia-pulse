package io.github.mikan256.flaxiapulse.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.mikan256.flaxiapulse.data.api.toUserMessage
import io.github.mikan256.flaxiapulse.data.auth.AuthState
import io.github.mikan256.flaxiapulse.data.preferences.AppPreferences
import io.github.mikan256.flaxiapulse.data.preferences.ThemeMode
import io.github.mikan256.flaxiapulse.data.repository.AuthRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsUiState(
    val isLoggingOut: Boolean = false,
    val message: String? = null,
)

class SettingsViewModel(
    private val authRepository: AuthRepository,
    private val appPreferences: AppPreferences,
) : ViewModel() {
    val authState: StateFlow<AuthState> = authRepository.authState
    val lastAuthError: StateFlow<String?> = authRepository.lastAuthError
    val themeMode: StateFlow<ThemeMode> = appPreferences.themeMode

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    fun createLoginUrl(register: Boolean, darkTheme: Boolean): String? {
        authRepository.clearAuthError()
        return runCatching { authRepository.createLoginUrl(register, darkTheme) }.getOrNull()
    }

    fun clearAuthError() {
        authRepository.clearAuthError()
    }

    fun logout() {
        if (_uiState.value.isLoggingOut) return
        _uiState.update { it.copy(isLoggingOut = true) }
        viewModelScope.launch {
            try {
                authRepository.logout()
                _uiState.update { it.copy(message = "ログアウトしました") }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(message = e.toUserMessage()) }
            } finally {
                _uiState.update { it.copy(isLoggingOut = false) }
            }
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        appPreferences.setThemeMode(mode)
    }

    fun onBrowserOpenFailed() {
        _uiState.update { it.copy(message = "ブラウザを開けませんでした") }
    }

    fun consumeMessage() {
        _uiState.update { it.copy(message = null) }
    }

    companion object {
        fun factory(
            authRepository: AuthRepository,
            appPreferences: AppPreferences,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { SettingsViewModel(authRepository, appPreferences) }
        }
    }
}
