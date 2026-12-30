package io.github.mikan256.flaxiapulse.ui.notifications

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.mikan256.flaxiapulse.data.api.Notification
import io.github.mikan256.flaxiapulse.data.api.toUserMessage
import io.github.mikan256.flaxiapulse.data.auth.AuthState
import io.github.mikan256.flaxiapulse.data.repository.AuthRepository
import io.github.mikan256.flaxiapulse.data.repository.NotificationRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class NotificationsUiState(
    val isAuthLoading: Boolean = true,
    val isLoggedIn: Boolean = false,
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val notifications: List<Notification> = emptyList(),
    val unreadCount: Int = 0,
    val error: String? = null,
    val isMarkingRead: Boolean = false,
    val message: String? = null,
    val loaded: Boolean = false,
)

class NotificationsViewModel(
    private val notificationRepository: NotificationRepository,
    private val authRepository: AuthRepository,
) : ViewModel() {
    private val _ui = MutableStateFlow(NotificationsUiState())
    val uiState: StateFlow<NotificationsUiState> = _ui.asStateFlow()

    private var requestInFlight = false

    init {
        viewModelScope.launch {
            authRepository.authState.collect { auth ->
                val loggedIn = auth is AuthState.LoggedIn
                val wasLoggedIn = _ui.value.isLoggedIn
                _ui.update {
                    it.copy(
                        isAuthLoading = auth is AuthState.Loading,
                        isLoggedIn = loggedIn,
                    )
                }
                when {
                    loggedIn && !wasLoggedIn -> load(silent = false)
                    !loggedIn && wasLoggedIn -> _ui.update {
                        it.copy(
                            notifications = emptyList(),
                            unreadCount = 0,
                            error = null,
                            isLoading = false,
                            isRefreshing = false,
                            loaded = false,
                        )
                    }
                    !loggedIn && auth !is AuthState.Loading -> _ui.update {
                        it.copy(isLoading = false)
                    }
                }
            }
        }
    }

    fun refreshOnEnter() {
        if (!_ui.value.isLoggedIn) return
        load(silent = _ui.value.loaded)
    }

    fun refresh() {
        load(silent = false)
    }

    fun poll() {
        if (!_ui.value.isLoggedIn) return
        load(silent = true)
    }

    private fun load(silent: Boolean) {
        if (!_ui.value.isLoggedIn || requestInFlight) return
        requestInFlight = true
        if (!silent) {
            _ui.update { state ->
                val hasItems = state.notifications.isNotEmpty()
                state.copy(
                    isLoading = !state.loaded && !hasItems,
                    isRefreshing = state.loaded || hasItems,
                    error = null,
                )
            }
        }
        viewModelScope.launch {
            try {
                val response = notificationRepository.getNotifications()
                _ui.update {
                    it.copy(
                        notifications = response.notifications,
                        unreadCount = response.unreadCount,
                        isLoading = false,
                        isRefreshing = false,
                        error = null,
                        loaded = true,
                        isAuthLoading = false,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!silent) {
                    _ui.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            error = e.toUserMessage(),
                        )
                    }
                }
            } finally {
                requestInFlight = false
            }
        }
    }

    fun markAllRead() {
        val state = _ui.value
        if (!state.isLoggedIn || state.unreadCount <= 0 || state.isMarkingRead) return
        _ui.update { it.copy(isMarkingRead = true) }
        viewModelScope.launch {
            try {
                notificationRepository.markAllNotificationsRead()
                _ui.update { current ->
                    current.copy(
                        notifications = current.notifications.map { it.copy(read = true) },
                        unreadCount = 0,
                        isMarkingRead = false,
                        message = "すべて既読にしました",
                    )
                }
                load(silent = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _ui.update { it.copy(isMarkingRead = false, message = e.toUserMessage()) }
            }
        }
    }

    fun consumeMessage() {
        _ui.update { it.copy(message = null) }
    }

    companion object {
        fun factory(
            notificationRepository: NotificationRepository,
            authRepository: AuthRepository,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { NotificationsViewModel(notificationRepository, authRepository) }
        }
    }
}
