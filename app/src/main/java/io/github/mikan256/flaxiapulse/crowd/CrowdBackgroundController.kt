package io.github.mikan256.flaxiapulse.crowd

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import androidx.core.content.ContextCompat
import io.github.mikan256.flaxiapulse.MainActivity
import io.github.mikan256.flaxiapulse.R

/**
 * Owns the opt-in preferences and foreground-service lifecycle for the
 * voluntary Flaxia Crowd compute node.
 */
object CrowdBackgroundController {
    const val EXTRA_OPEN_SETTINGS = "open_settings"
    const val CHANNEL_ID = "flaxia_crowd"
    const val NOTIFICATION_ID = 2001
    const val ACTION_START = "io.github.mikan256.flaxiapulse.crowd.action.START"
    const val ACTION_STOP = "io.github.mikan256.flaxiapulse.crowd.action.STOP"

    const val PREFS_NAME = "flaxia_crowd_prefs"
    const val KEY_BACKGROUND_ENABLED = "background_enabled"
    const val KEY_CONSENT_CONFIRMED = "consent_confirmed"

    private const val STOP_PENDING_INTENT_REQUEST_CODE = 2002

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_BACKGROUND_ENABLED, false)

    fun isConsentConfirmed(context: Context): Boolean =
        prefs(context).getBoolean(KEY_CONSENT_CONFIRMED, false)

    fun setConsentConfirmed(context: Context, confirmed: Boolean) {
        prefs(context).edit().putBoolean(KEY_CONSENT_CONFIRMED, confirmed).apply()
    }

    /**
     * Persists the requested state and starts/stops the foreground service.
     * Returns false when the service could not be started (for example when
     * foreground-service start is not allowed at the moment).
     */
    fun setEnabled(context: Context, enabled: Boolean): Boolean {
        if (!enabled) {
            prefs(context).edit().putBoolean(KEY_BACKGROUND_ENABLED, false).apply()
            stop(context)
            return true
        }
        prefs(context).edit().putBoolean(KEY_BACKGROUND_ENABLED, true).apply()
        return try {
            start(context)
            true
        } catch (_: RuntimeException) {
            prefs(context).edit().putBoolean(KEY_BACKGROUND_ENABLED, false).apply()
            false
        }
    }

    fun start(context: Context) {
        val intent = Intent(context.applicationContext, CrowdBackgroundService::class.java)
            .setAction(ACTION_START)
        ContextCompat.startForegroundService(context.applicationContext, intent)
    }

    fun stop(context: Context) {
        val intent = Intent(context.applicationContext, CrowdBackgroundService::class.java)
        context.applicationContext.stopService(intent)
    }

    /**
     * Stops the background node and clears the opt-in state on logout or account switch.
     * Callers also clear the shared WebView storage, so consent must be re-confirmed before
     * the next opt-in. Safe when the service is not running or prefs are absent.
     */
    fun stopForAccountChange(context: Context) {
        val appContext = context.applicationContext
        runCatching {
            prefs(appContext).edit()
                .putBoolean(KEY_BACKGROUND_ENABLED, false)
                .putBoolean(KEY_CONSENT_CONFIRMED, false)
                .apply()
        }
        runCatching { stop(appContext) }
        runCatching {
            val manager = appContext.getSystemService(NotificationManager::class.java)
            manager?.cancel(NOTIFICATION_ID)
        }
    }

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.crowd_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    fun contentPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context.applicationContext, MainActivity::class.java).apply {
            putExtra(EXTRA_OPEN_SETTINGS, true)
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context.applicationContext,
            NOTIFICATION_ID,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    fun stopPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context.applicationContext, CrowdBackgroundService::class.java)
            .setAction(ACTION_STOP)
        return PendingIntent.getService(
            context.applicationContext,
            STOP_PENDING_INTENT_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
