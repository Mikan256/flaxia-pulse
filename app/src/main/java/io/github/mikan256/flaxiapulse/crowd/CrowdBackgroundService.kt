package io.github.mikan256.flaxiapulse.crowd

import android.annotation.SuppressLint
import android.app.Notification
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.core.app.NotificationCompat
import io.github.mikan256.flaxiapulse.R
import java.io.ByteArrayInputStream

/**
 * Keeps an offscreen WebView alive while the user has opted in to running the
 * Flaxia Crowd compute node. The official site's bootstrap starts the node
 * when consent is stored in the shared WebView localStorage for https://flaxia.app.
 */
class CrowdBackgroundService : Service() {
    private var webView: WebView? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private val minimalBootstrapHtml: String by lazy { buildCrowdMinimalBootstrapHtml() }

    override fun onCreate() {
        super.onCreate()
        CrowdBackgroundController.ensureChannel(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == CrowdBackgroundController.ACTION_STOP) {
            cleanupWebView()
            releaseWakeLock()
            stopForeground(Service.STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        ensureForeground()
        acquireWakeLock()
        ensureWebView()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        cleanupWebView()
        releaseWakeLock()
        stopForeground(Service.STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun ensureForeground() {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                CrowdBackgroundController.NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } else {
            startForeground(CrowdBackgroundController.NOTIFICATION_ID, notification)
        }
    }

    private fun buildNotification(): Notification =
        NotificationCompat.Builder(this, CrowdBackgroundController.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_notification)
            .setContentTitle(getString(R.string.crowd_notification_title))
            .setContentText(getString(R.string.crowd_notification_text))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(CrowdBackgroundController.contentPendingIntent(this))
            .addAction(0, getString(R.string.crowd_stop), CrowdBackgroundController.stopPendingIntent(this))
            .build()

    @SuppressLint("WakelockTimeout")
    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val powerManager = getSystemService(PowerManager::class.java) ?: return
        wakeLock = powerManager.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "FlaxiaPulse:Crowd",
        ).apply {
            setReferenceCounted(false)
            acquire()
        }
    }

    private fun releaseWakeLock() {
        val lock = wakeLock
        wakeLock = null
        if (lock != null && lock.isHeld) {
            runCatching { lock.release() }
        }
    }

    private fun ensureWebView() {
        val existing = webView
        if (existing != null) {
            if (existing.url.isNullOrBlank()) {
                existing.loadUrl(CROWD_MINIMAL_TARGET_URL)
            }
            return
        }
        val created = createOffscreenWebView()
        webView = created
        created.loadUrl(CROWD_MINIMAL_TARGET_URL)
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createOffscreenWebView(): WebView {
        val view = WebView(applicationContext)
        view.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            // Background node has no visible media UI; require a gesture for playback.
            mediaPlaybackRequiresUserGesture = true
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            allowFileAccess = false
            allowContentAccess = false
            cacheMode = WebSettings.LOAD_DEFAULT
            setSupportZoom(false)
            builtInZoomControls = false
            displayZoomControls = false
            setSupportMultipleWindows(false)
            javaScriptCanOpenWindowsAutomatically = false
        }
        view.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
        view.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?,
            ): WebResourceResponse? {
                if (request == null) return null
                val url = request.url ?: return null
                val host = url.host?.lowercase()
                val scheme = url.scheme
                val port = url.port
                val path = url.encodedPath
                val query = url.encodedQuery
                // Serve the pinned minimal bootstrap only for the exact main-frame URL so the
                // offscreen WebView never has to start the full SPA (fallback handles failures).
                if (
                    request.isForMainFrame &&
                    isCrowdMinimalBootstrapRequest(
                        request.method,
                        scheme,
                        host,
                        port,
                        path,
                        query,
                    )
                ) {
                    return WebResourceResponse(
                        "text/html",
                        "utf-8",
                        200,
                        "OK",
                        crowdMinimalResponseHeaders(),
                        ByteArrayInputStream(minimalBootstrapHtml.toByteArray(Charsets.UTF_8)),
                    )
                }
                // Drop nonessential image/font/media assets on Flaxia hosts to save background
                // bandwidth; external hosts (orchestrator, Hugging Face, CDNs) pass through.
                if (host != null && isAllowedFlaxiaHost(host)) {
                    val pathAndQuery = buildString {
                        append(path.orEmpty())
                        if (query != null) {
                            append('?')
                            append(query)
                        }
                    }
                    if (shouldBlockCrowdBackgroundResource(pathAndQuery)) {
                        return WebResourceResponse(
                            "text/plain",
                            "utf-8",
                            204,
                            "No Content",
                            mapOf(
                                "Cache-Control" to "no-store",
                                "X-Content-Type-Options" to "nosniff",
                            ),
                            ByteArrayInputStream(ByteArray(0)),
                        )
                    }
                }
                return null
            }

            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?,
            ): Boolean {
                val url = request?.url ?: return true
                val scheme = url.scheme?.lowercase()
                if (scheme != "http" && scheme != "https") return true
                val host = url.host?.lowercase() ?: return true
                return !isAllowedFlaxiaHost(host)
            }

            override fun onRenderProcessGone(
                view: WebView?,
                detail: RenderProcessGoneDetail?,
            ): Boolean {
                // Disable the pref directly (without restarting/stopping the service again)
                // so the toggle reflects that the node is no longer running.
                getSharedPreferences(CrowdBackgroundController.PREFS_NAME, MODE_PRIVATE)
                    .edit()
                    .putBoolean(CrowdBackgroundController.KEY_BACKGROUND_ENABLED, false)
                    .apply()
                if (webView === view) {
                    webView = null
                }
                if (view != null) {
                    runCatching {
                        view.stopLoading()
                        view.destroy()
                    }
                }
                releaseWakeLock()
                stopForeground(Service.STOP_FOREGROUND_REMOVE)
                stopSelf()
                return true
            }
        }
        view.webChromeClient = WebChromeClient()
        return view
    }

    private fun cleanupWebView() {
        val current = webView ?: return
        webView = null
        runCatching {
            current.stopLoading()
            current.loadUrl("about:blank")
            current.destroy()
        }
    }

    private fun isAllowedFlaxiaHost(host: String): Boolean =
        host == ALLOWED_HOST_ROOT || host.endsWith(ALLOWED_HOST_SUFFIX)

    companion object {
        private const val ALLOWED_HOST_ROOT = "flaxia.app"
        private const val ALLOWED_HOST_SUFFIX = ".flaxia.app"
    }
}
