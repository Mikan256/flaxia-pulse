package io.github.mikan256.flaxiapulse.data.api

suspend fun FlaxiaApi.getNotifications(): NotificationList =
    decode(NotificationList.serializer(), get(urlBuilder("api", "notifications").build()))

suspend fun FlaxiaApi.markAllNotificationsRead() {
    postEmpty(urlBuilder("api", "notifications", "read-all").build())
}
