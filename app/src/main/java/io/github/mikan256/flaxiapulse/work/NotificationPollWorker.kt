package io.github.mikan256.flaxiapulse.work

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import io.github.mikan256.flaxiapulse.FlaxiaPulseApp
import io.github.mikan256.flaxiapulse.MainActivity
import io.github.mikan256.flaxiapulse.R
import io.github.mikan256.flaxiapulse.data.api.ApiException
import io.github.mikan256.flaxiapulse.data.api.Notification
import kotlinx.coroutines.CancellationException
import java.io.IOException
import java.time.Instant
import java.time.OffsetDateTime

class NotificationPollWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val appContext = applicationContext
        if (!NotificationPollScheduler.isEnabled(appContext)) return Result.success()

        val container = (appContext as? FlaxiaPulseApp)?.container ?: return Result.success()
        if (!container.cookieStore.hasSession()) return Result.success()

        val response = try {
            container.notificationRepository.getNotifications()
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiException) {
            return if (e.status in 500..599) Result.retry() else Result.success()
        } catch (e: IOException) {
            return Result.retry()
        } catch (e: Exception) {
            return Result.success()
        }

        val notifications = response.notifications
        val newest = notifications.mapNotNull { parseIsoMillis(it.createdAt) }.maxOrNull() ?: 0L
        val prefs = NotificationPollScheduler.prefs(appContext)

        if (!prefs.contains(NotificationPollScheduler.KEY_LAST_SEEN)) {
            val initial = if (newest > 0L) newest else System.currentTimeMillis()
            prefs.edit().putLong(NotificationPollScheduler.KEY_LAST_SEEN, initial).apply()
            return Result.success()
        }

        val lastSeen = prefs.getLong(NotificationPollScheduler.KEY_LAST_SEEN, -1L)
        val newUnread = notifications.filter { item ->
            !item.read && (parseIsoMillis(item.createdAt) ?: Long.MIN_VALUE) > lastSeen
        }
        if (newUnread.isNotEmpty()) {
            postSummaryNotification(appContext, newUnread)
        }

        if (newest > 0L) {
            val updated = maxOf(newest, lastSeen)
            if (updated != lastSeen) {
                prefs.edit().putLong(NotificationPollScheduler.KEY_LAST_SEEN, updated).apply()
            }
        }
        return Result.success()
    }

    @SuppressLint("MissingPermission")
    private fun postSummaryNotification(context: Context, items: List<Notification>) {
        if (!canPostNotifications(context)) return
        NotificationPollScheduler.ensureChannel(context)

        val title = context.getString(R.string.notifications_title)
        val text = buildNotificationText(context, items)
        val intent = Intent(context, MainActivity::class.java).apply {
            putExtra(NotificationPollScheduler.EXTRA_OPEN_NOTIFICATIONS, true)
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, NotificationPollScheduler.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // Permission may be revoked between the check and notify.
        }
    }

    private fun buildNotificationText(context: Context, items: List<Notification>): String {
        if (items.size != 1) {
            return context.getString(R.string.notification_summary_text, items.size)
        }
        val item = items.first()
        val actor = item.actor ?: item.actors.firstOrNull { it != null }
        val name = actor?.displayName?.takeIf { it.isNotBlank() }
            ?: actor?.username?.takeIf { it.isNotBlank() }
            ?: context.getString(R.string.notification_actor_unknown)
        val action = actionText(context, item.type)
        val base = context.getString(R.string.notification_single_text, name, action)
        val preview = item.postTextPreview?.takeIf { it.isNotBlank() }
        return if (preview != null) "$base\n$preview" else base
    }

    private fun actionText(context: Context, type: String): String = when (type.lowercase()) {
        "reply" -> context.getString(R.string.notification_action_reply)
        "fresh" -> context.getString(R.string.notification_action_fresh)
        "reload" -> context.getString(R.string.notification_action_reload)
        "mention" -> context.getString(R.string.notification_action_mention)
        "quote" -> context.getString(R.string.notification_action_quote)
        "follow" -> context.getString(R.string.notification_action_follow)
        "poll_ended" -> context.getString(R.string.notification_action_poll_ended)
        else -> context.getString(R.string.notification_action_default)
    }

    private fun canPostNotifications(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    private fun parseIsoMillis(raw: String): Long? {
        if (raw.isBlank()) return null
        return runCatching { Instant.parse(raw).toEpochMilli() }
            .recoverCatching { OffsetDateTime.parse(raw).toInstant().toEpochMilli() }
            .getOrNull()
    }

    companion object {
        private const val NOTIFICATION_ID = 1001
    }
}
