package io.github.mikan256.flaxiapulse.data.repository

import io.github.mikan256.flaxiapulse.data.api.FlaxiaApi
import io.github.mikan256.flaxiapulse.data.api.NotificationList
import io.github.mikan256.flaxiapulse.data.api.getNotifications
import io.github.mikan256.flaxiapulse.data.api.markAllNotificationsRead
import io.github.mikan256.flaxiapulse.data.auth.AuthManager

class NotificationRepository(
    private val api: FlaxiaApi,
    private val authManager: AuthManager,
) {
    suspend fun getNotifications(): NotificationList =
        authedCall(authManager) { api.getNotifications() }

    suspend fun markAllNotificationsRead() {
        authedCall(authManager) { api.markAllNotificationsRead() }
    }
}
