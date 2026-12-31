package io.github.mikan256.flaxiapulse.util

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebViewDatabase

private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

/**
 * Best-effort cleanup of WebView-held data (cookies, DOM storage / IndexedDB, form data)
 * used on logout and account switch. Only call this when the account scoped WebView state
 * is no longer valid; ordinary refreshes must not clear it.
 *
 * WebView APIs expect the main thread, so background callers are posted to the main looper.
 * Failures are swallowed so logout/account switching is never blocked by WebView state.
 */
fun clearWebViewStorage(context: Context) {
    val appContext = context.applicationContext
    val clear = Runnable { clearWebViewStorageOnMain(appContext) }
    if (Looper.myLooper() == Looper.getMainLooper()) {
        clear.run()
    } else {
        mainHandler.post(clear)
    }
}

private fun clearWebViewStorageOnMain(appContext: Context) {
    runCatching {
        val cookieManager = CookieManager.getInstance()
        cookieManager.removeAllCookies { _ ->
            runCatching { cookieManager.flush() }
        }
        cookieManager.flush()
    }
    runCatching { WebStorage.getInstance().deleteAllData() }
    @Suppress("DEPRECATION")
    runCatching { WebViewDatabase.getInstance(appContext).clearFormData() }
}
