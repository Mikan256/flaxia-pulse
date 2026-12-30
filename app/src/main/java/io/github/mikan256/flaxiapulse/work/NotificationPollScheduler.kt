package io.github.mikan256.flaxiapulse.work

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.SharedPreferences
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import io.github.mikan256.flaxiapulse.R
import java.util.concurrent.TimeUnit

/**
 * Schedules the periodic background notification poll and owns the
 * SharedPreferences that back the user opt-in and the last-seen marker.
 */
object NotificationPollScheduler {
    const val UNIQUE_WORK_NAME = "flaxia_notification_poll"
    const val CHANNEL_ID = "flaxia_notifications"
    const val EXTRA_OPEN_NOTIFICATIONS = "open_notifications"

    const val PREFS_NAME = "flaxia_push_prefs"
    const val KEY_ENABLED = "enabled"
    const val KEY_LAST_SEEN = "last_seen_created_at"

    private const val POLL_INTERVAL_MINUTES = 15L

    fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_ENABLED, false)

    fun setEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply()
        if (enabled) {
            ensureChannel(context)
            schedule(context)
        } else {
            cancel(context)
        }
    }

    fun lastSeenCreatedAt(context: Context): Long? {
        val preferences = prefs(context)
        return if (preferences.contains(KEY_LAST_SEEN)) {
            preferences.getLong(KEY_LAST_SEEN, -1L)
        } else {
            null
        }
    }

    fun setLastSeenCreatedAt(context: Context, millis: Long) {
        prefs(context).edit().putLong(KEY_LAST_SEEN, millis).apply()
    }

    fun schedule(context: Context) {
        val request = PeriodicWorkRequestBuilder<NotificationPollWorker>(
            POLL_INTERVAL_MINUTES,
            TimeUnit.MINUTES,
        )
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build(),
            )
            .build()
        WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
            UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context.applicationContext).cancelUniqueWork(UNIQUE_WORK_NAME)
    }

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = context.getString(R.string.notification_channel_description)
        }
        manager.createNotificationChannel(channel)
    }
}
