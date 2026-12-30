package io.github.mikan256.flaxiapulse.ui.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.mikan256.flaxiapulse.data.api.toUserMessage
import io.github.mikan256.flaxiapulse.data.auth.AuthState
import io.github.mikan256.flaxiapulse.data.repository.AuthRepository
import io.github.mikan256.flaxiapulse.data.repository.UserRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ProfileEditUiState(
    val displayName: String = "",
    val bio: String = "",
    val isSaving: Boolean = false,
    val isUploadingAvatar: Boolean = false,
    val message: String? = null,
    val error: String? = null,
    val initialized: Boolean = false,
)

class ProfileEditViewModel(
    private val userRepository: UserRepository,
    private val authRepository: AuthRepository,
) : ViewModel() {
    val authState: StateFlow<AuthState> = authRepository.authState

    private val _uiState = MutableStateFlow(ProfileEditUiState())
    val uiState: StateFlow<ProfileEditUiState> = _uiState.asStateFlow()

    init {
        (authRepository.authState.value as? AuthState.LoggedIn)?.let(::seedFromUser)
        viewModelScope.launch {
            authRepository.authState.collect { state ->
                if (state is AuthState.LoggedIn && !_uiState.value.initialized) {
                    seedFromUser(state)
                }
            }
        }
    }

    private fun seedFromUser(loggedIn: AuthState.LoggedIn) {
        _uiState.update { state ->
            if (state.initialized) {
                state
            } else {
                state.copy(
                    displayName = loggedIn.user.displayName.orEmpty(),
                    bio = loggedIn.user.bio.orEmpty(),
                    initialized = true,
                )
            }
        }
    }

    fun onDisplayNameChange(value: String) {
        _uiState.update { it.copy(displayName = value, error = null) }
    }

    fun onBioChange(value: String) {
        _uiState.update { it.copy(bio = value, error = null) }
    }

    fun save() {
        if (_uiState.value.isSaving) return
        val state = _uiState.value
        val trimmedDisplayName = state.displayName.trim()
        val validationError = when {
            trimmedDisplayName.isEmpty() -> "表示名を入力してください"
            trimmedDisplayName.length > MAX_DISPLAY_NAME_LENGTH ->
                "表示名は${MAX_DISPLAY_NAME_LENGTH}文字以内で入力してください"
            state.bio.length > MAX_BIO_LENGTH ->
                "自己紹介は${MAX_BIO_LENGTH}文字以内で入力してください"
            else -> null
        }
        if (validationError != null) {
            _uiState.update { it.copy(error = validationError) }
            return
        }
        if (authRepository.authState.value !is AuthState.LoggedIn) {
            _uiState.update { it.copy(error = "ログインが必要です") }
            return
        }
        _uiState.update { it.copy(isSaving = true, error = null) }
        viewModelScope.launch {
            try {
                userRepository.updateProfile(trimmedDisplayName, state.bio)
                val user = authRepository.refreshCurrentUser()
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        displayName = user.displayName.orEmpty(),
                        bio = user.bio.orEmpty(),
                        error = null,
                        message = "プロフィールを更新しました",
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(isSaving = false, error = e.toUserMessage()) }
            }
        }
    }

    fun uploadAvatar(bytes: ByteArray, contentType: String) {
        if (_uiState.value.isUploadingAvatar) return
        val normalizedType = contentType.trim().lowercase()
        if (bytes.isEmpty() || bytes.size > MAX_AVATAR_BYTES || normalizedType !in ALLOWED_AVATAR_TYPES) {
            _uiState.update {
                it.copy(
                    isUploadingAvatar = false,
                    error = "5MB 以下の JPEG / PNG / GIF / WebP 画像を選択してください",
                )
            }
            return
        }
        if (authRepository.authState.value !is AuthState.LoggedIn) {
            _uiState.update { it.copy(error = "ログインが必要です") }
            return
        }
        _uiState.update { it.copy(isUploadingAvatar = true, error = null) }
        viewModelScope.launch {
            try {
                userRepository.uploadAvatar(bytes, normalizedType)
                authRepository.refreshCurrentUser()
                _uiState.update {
                    it.copy(
                        isUploadingAvatar = false,
                        error = null,
                        message = "アバターを更新しました",
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(isUploadingAvatar = false, error = e.toUserMessage()) }
            }
        }
    }

    fun onAvatarSelectionError() {
        _uiState.update {
            it.copy(error = "5MB 以下の JPEG / PNG / GIF / WebP 画像を選択してください")
        }
    }

    fun consumeMessage() {
        _uiState.update { it.copy(message = null) }
    }

    fun clearError() {
        _uiState.update { it.copy(error = null) }
    }

    companion object {
        const val MAX_DISPLAY_NAME_LENGTH = 50
        const val MAX_BIO_LENGTH = 200
        const val MAX_AVATAR_BYTES = 5 * 1024 * 1024

        private val ALLOWED_AVATAR_TYPES = setOf(
            "image/jpeg",
            "image/png",
            "image/gif",
            "image/webp",
        )

        fun factory(
            userRepository: UserRepository,
            authRepository: AuthRepository,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { ProfileEditViewModel(userRepository, authRepository) }
        }
    }
}
