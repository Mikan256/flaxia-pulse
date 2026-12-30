package io.github.mikan256.flaxiapulse.ui.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.mikan256.flaxiapulse.data.api.ApiException
import io.github.mikan256.flaxiapulse.data.api.ProfileUpdateRequest
import io.github.mikan256.flaxiapulse.data.api.Title
import io.github.mikan256.flaxiapulse.data.api.UploadableFile
import io.github.mikan256.flaxiapulse.data.api.toUserMessage
import io.github.mikan256.flaxiapulse.data.auth.AuthState
import io.github.mikan256.flaxiapulse.data.repository.AuthRepository
import io.github.mikan256.flaxiapulse.data.repository.UserRepository
import io.github.mikan256.flaxiapulse.util.normalizeNameColor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PendingHeader(
    val bytes: ByteArray,
    val filename: String,
    val contentType: String,
)

data class ProfileEditUiState(
    val displayName: String = "",
    val bio: String = "",
    val isSaving: Boolean = false,
    val isUploadingAvatar: Boolean = false,
    val message: String? = null,
    val error: String? = null,
    val initialized: Boolean = false,
    val headerKey: String? = null,
    val pendingHeader: PendingHeader? = null,
    val removeHeader: Boolean = false,
    val nameColor: String? = null,
    val isPlus: Boolean = false,
    val titles: List<Title> = emptyList(),
    val equippedTitleId: String? = null,
    val selectedTitleId: String? = null,
    val isLoadingTitles: Boolean = false,
    val titlesError: String? = null,
)

class ProfileEditViewModel(
    private val userRepository: UserRepository,
    private val authRepository: AuthRepository,
) : ViewModel() {
    val authState: StateFlow<AuthState> = authRepository.authState

    private val _uiState = MutableStateFlow(ProfileEditUiState())
    val uiState: StateFlow<ProfileEditUiState> = _uiState.asStateFlow()

    private var titlesJob: Job? = null

    init {
        val loggedIn = authRepository.authState.value as? AuthState.LoggedIn
        if (loggedIn != null) {
            seedFromUser(loggedIn)
            loadTitles()
        }
        viewModelScope.launch {
            authRepository.authState.collect { state ->
                if (state is AuthState.LoggedIn && !_uiState.value.initialized) {
                    seedFromUser(state)
                    loadTitles()
                }
            }
        }
    }

    private fun seedFromUser(loggedIn: AuthState.LoggedIn) {
        val user = loggedIn.user
        val isPlus = user.badgeType == "flaxia_plus"
        _uiState.update { state ->
            if (state.initialized) {
                state
            } else {
                state.copy(
                    displayName = user.displayName.orEmpty(),
                    bio = user.bio.orEmpty(),
                    initialized = true,
                    headerKey = user.headerKey,
                    pendingHeader = null,
                    removeHeader = false,
                    nameColor = if (isPlus) normalizeNameColor(user.nameColor) else null,
                    isPlus = isPlus,
                    equippedTitleId = user.equippedTitleId,
                    selectedTitleId = user.equippedTitleId,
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

    fun onHeaderSelected(bytes: ByteArray, filename: String, contentType: String) {
        val normalizedType = contentType.trim().lowercase()
        if (bytes.isEmpty() || bytes.size > MAX_HEADER_BYTES || normalizedType !in ALLOWED_IMAGE_TYPES) {
            _uiState.update { it.copy(error = INVALID_IMAGE_MESSAGE) }
            return
        }
        if (authRepository.authState.value !is AuthState.LoggedIn) {
            _uiState.update { it.copy(error = LOGIN_REQUIRED_MESSAGE) }
            return
        }
        _uiState.update {
            it.copy(
                pendingHeader = PendingHeader(
                    bytes = bytes,
                    filename = filename.trim().ifEmpty { "header.jpg" },
                    contentType = normalizedType,
                ),
                removeHeader = false,
                error = null,
            )
        }
    }

    fun onRemoveHeader() {
        _uiState.update {
            it.copy(
                pendingHeader = null,
                removeHeader = true,
                error = null,
            )
        }
    }

    fun onHeaderSelectionError() {
        _uiState.update { it.copy(error = INVALID_IMAGE_MESSAGE) }
    }

    fun onSelectNameColor(color: String?) {
        val state = _uiState.value
        if (!state.isPlus) {
            _uiState.update { it.copy(error = PLUS_COLOR_MESSAGE) }
            return
        }
        val normalized = normalizeNameColor(color)
        if (color != null && normalized == null) return
        _uiState.update { it.copy(nameColor = normalized, error = null) }
    }

    fun loadTitles() {
        if (authRepository.authState.value !is AuthState.LoggedIn) {
            _uiState.update { it.copy(isLoadingTitles = false) }
            return
        }
        titlesJob?.cancel()
        _uiState.update { it.copy(isLoadingTitles = true, titlesError = null) }
        titlesJob = viewModelScope.launch {
            try {
                val response = userRepository.getMyTitles()
                val currentUser = (authRepository.authState.value as? AuthState.LoggedIn)?.user
                val equipped = response.equippedTitleId ?: currentUser?.equippedTitleId
                _uiState.update { state ->
                    state.copy(
                        titles = response.titles,
                        equippedTitleId = equipped,
                        selectedTitleId = equipped,
                        isLoadingTitles = false,
                        titlesError = null,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoadingTitles = false,
                        titlesError = e.toUserMessage(),
                    )
                }
            }
        }
    }

    fun onSelectTitle(titleId: String?) {
        if (titleId != null && _uiState.value.titles.none { it.id == titleId }) return
        _uiState.update { it.copy(selectedTitleId = titleId, error = null) }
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
            _uiState.update { it.copy(error = LOGIN_REQUIRED_MESSAGE) }
            return
        }
        val request = ProfileUpdateRequest(
            displayName = trimmedDisplayName,
            bio = state.bio,
            nameColor = if (state.isPlus) (state.nameColor ?: "") else null,
            equippedTitleId = state.selectedTitleId ?: "",
            removeHeader = state.removeHeader,
        )
        val headerFile = state.pendingHeader?.let {
            UploadableFile(
                bytes = it.bytes,
                filename = it.filename,
                contentType = it.contentType,
            )
        }
        _uiState.update { it.copy(isSaving = true, error = null) }
        viewModelScope.launch {
            try {
                userRepository.updateProfile(request, headerFile)
                val user = authRepository.refreshCurrentUser()
                val isPlus = user.badgeType == "flaxia_plus"
                _uiState.update {
                    it.copy(
                        displayName = user.displayName.orEmpty(),
                        bio = user.bio.orEmpty(),
                        headerKey = user.headerKey,
                        pendingHeader = null,
                        removeHeader = false,
                        isPlus = isPlus,
                        nameColor = if (isPlus) normalizeNameColor(user.nameColor) else null,
                        equippedTitleId = user.equippedTitleId,
                        selectedTitleId = user.equippedTitleId,
                        titles = it.titles.map { title ->
                            title.copy(equipped = title.id == user.equippedTitleId)
                        },
                        error = null,
                        message = "プロフィールを更新しました",
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(error = e.saveErrorMessage()) }
            } finally {
                _uiState.update { if (it.isSaving) it.copy(isSaving = false) else it }
            }
        }
    }

    fun uploadAvatar(bytes: ByteArray, contentType: String) {
        if (_uiState.value.isUploadingAvatar) return
        val normalizedType = contentType.trim().lowercase()
        if (bytes.isEmpty() || bytes.size > MAX_AVATAR_BYTES || normalizedType !in ALLOWED_IMAGE_TYPES) {
            _uiState.update {
                it.copy(
                    isUploadingAvatar = false,
                    error = INVALID_IMAGE_MESSAGE,
                )
            }
            return
        }
        if (authRepository.authState.value !is AuthState.LoggedIn) {
            _uiState.update { it.copy(error = LOGIN_REQUIRED_MESSAGE) }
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
            it.copy(error = INVALID_IMAGE_MESSAGE)
        }
    }

    fun consumeMessage() {
        _uiState.update { it.copy(message = null) }
    }

    fun clearError() {
        _uiState.update { it.copy(error = null) }
    }

    private fun Exception.saveErrorMessage(): String = when (this) {
        is ApiException -> when {
            status == 403 && (
                errorCode == "plus_required" ||
                    errorCode.equals("flaxia_plus_required", ignoreCase = true) ||
                    message?.contains("Flaxia+", ignoreCase = true) == true ||
                    message?.contains("subscription required", ignoreCase = true) == true
                ) -> PLUS_REQUIRED_ERROR_MESSAGE
            status == 403 && (
                errorCode.equals("title_not_owned", ignoreCase = true) ||
                    errorCode.equals("Title not owned", ignoreCase = true) ||
                    message?.contains("Title not owned", ignoreCase = true) == true
                ) -> TITLE_NOT_OWNED_MESSAGE
            else -> toUserMessage()
        }
        else -> toUserMessage()
    }

    companion object {
        const val MAX_DISPLAY_NAME_LENGTH = 50
        const val MAX_BIO_LENGTH = 200
        const val MAX_AVATAR_BYTES = 5 * 1024 * 1024
        const val MAX_HEADER_BYTES = 5 * 1024 * 1024

        private const val INVALID_IMAGE_MESSAGE = "5MB 以下の JPEG / PNG / GIF / WebP 画像を選択してください"
        private const val LOGIN_REQUIRED_MESSAGE = "ログインが必要です"
        private const val PLUS_COLOR_MESSAGE = "表示名の色は Flaxia+ 限定です"
        private const val PLUS_REQUIRED_ERROR_MESSAGE = "Flaxia+ 限定の機能です"
        private const val TITLE_NOT_OWNED_MESSAGE = "選択した称号を装備できません"

        val ALLOWED_IMAGE_TYPES: Set<String> = setOf(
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
