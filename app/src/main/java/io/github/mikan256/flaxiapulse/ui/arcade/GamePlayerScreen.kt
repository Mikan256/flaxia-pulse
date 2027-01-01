package io.github.mikan256.flaxiapulse.ui.arcade

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.ServiceWorkerClient
import android.webkit.ServiceWorkerController
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.mikan256.flaxiapulse.BuildConfig
import io.github.mikan256.flaxiapulse.FlaxiaPulseApp
import io.github.mikan256.flaxiapulse.R
import io.github.mikan256.flaxiapulse.crowd.CrowdBackgroundController
import io.github.mikan256.flaxiapulse.data.api.ApiException
import io.github.mikan256.flaxiapulse.data.api.GameTitleRequest
import io.github.mikan256.flaxiapulse.data.api.GameVersion
import io.github.mikan256.flaxiapulse.data.api.Post
import io.github.mikan256.flaxiapulse.data.api.SubmitScoreRequest
import io.github.mikan256.flaxiapulse.data.api.getPostVersions
import io.github.mikan256.flaxiapulse.data.api.User
import io.github.mikan256.flaxiapulse.data.api.toUserMessage
import io.github.mikan256.flaxiapulse.data.auth.AuthState
import io.github.mikan256.flaxiapulse.data.multiplayer.MultiplayerSession
import io.github.mikan256.flaxiapulse.data.multiplayer.parseGameBridgeMessage
import io.github.mikan256.flaxiapulse.data.repository.PostRepository
import io.github.mikan256.flaxiapulse.ui.components.CounterText
import io.github.mikan256.flaxiapulse.ui.components.FlaxiaDialogShape
import io.github.mikan256.flaxiapulse.ui.components.FlaxiaInputShape
import io.github.mikan256.flaxiapulse.ui.components.FlaxiaPillShape
import io.github.mikan256.flaxiapulse.ui.components.InlineError
import io.github.mikan256.flaxiapulse.util.BoundedReadResult
import io.github.mikan256.flaxiapulse.util.PostText
import io.github.mikan256.flaxiapulse.util.TimeFormat
import io.github.mikan256.flaxiapulse.util.GAME_LOADER_CACHE_MAX_ENTRIES
import io.github.mikan256.flaxiapulse.util.GAME_LOADER_CACHE_MAX_TOTAL_BYTES
import io.github.mikan256.flaxiapulse.util.GAME_LOADER_MAX_RESPONSE_BYTES
import io.github.mikan256.flaxiapulse.util.gameLoaderAllowsStaleFallback
import io.github.mikan256.flaxiapulse.util.gameLoaderCacheTtlMs
import io.github.mikan256.flaxiapulse.util.gameLoaderContentType
import io.github.mikan256.flaxiapulse.util.gameLoaderProxyResponseHeaders
import io.github.mikan256.flaxiapulse.util.isGameLoaderContentLengthAllowed
import io.github.mikan256.flaxiapulse.util.isGameLoaderProxyRequest
import io.github.mikan256.flaxiapulse.util.readBytesBounded
import io.github.mikan256.flaxiapulse.util.upstreamGameLoaderUrl
import java.io.ByteArrayInputStream
import java.io.IOException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import okhttp3.Request

private const val SANDBOX_PLAYER_BASE_URL = "https://flaxia.app/game-loader/player"
private const val SWF_PLAYER_BASE_URL = "https://flaxia.app/api/ogp-player/"
private const val THREAD_BASE_URL = "https://flaxia.app/thread/"
private const val WEBVIEW_ORIGIN_URL = "https://flaxia.app"
private const val GAME_BRIDGE_NAME = "FlaxiaAndroidGame"
private const val MAX_SCORE = 1_000_000_000.0
private const val MAX_SCORE_LABEL_LENGTH = 64
private const val MAX_TITLE_ID_LENGTH = 128
private const val MAX_TITLE_NAME_LENGTH = 64
private const val MAX_TITLE_DESCRIPTION_LENGTH = 200
private const val MAX_TITLE_ICON_LENGTH = 512
private const val MAX_TITLE_ERROR_CODE_LENGTH = 64
private const val MAX_TITLE_ERROR_MESSAGE_LENGTH = 500
private const val MAX_GAME_BRIDGE_MESSAGE_CHARS = 256_000
private const val GAME_BRIDGE_TOKEN_PLACEHOLDER = "__FLX_BRIDGE_TOKEN__"
private val GAME_TITLE_ID_REGEX = Regex("^[A-Za-z0-9._:-]+$")
private val SERVER_ERROR_CODE_REGEX = Regex("^[A-Za-z][A-Za-z0-9_]{0,63}$")
private val bridgeTokenRandom = SecureRandom()

private fun newBridgeToken(): String {
    val bytes = ByteArray(16)
    bridgeTokenRandom.nextBytes(bytes)
    val hex = "0123456789abcdef"
    return buildString(bytes.size * 2) {
        for (byte in bytes) {
            val value = byte.toInt() and 0xFF
            append(hex[value ushr 4])
            append(hex[value and 0x0F])
        }
    }
}

private fun bridgeTokensMatch(expected: String?, actual: String?): Boolean {
    if (expected.isNullOrEmpty() || actual == null) return false
    return MessageDigest.isEqual(
        expected.toByteArray(Charsets.UTF_8),
        actual.toByteArray(Charsets.UTF_8),
    )
}

private const val ALLOWED_HOST_ROOT = "flaxia.app"
private const val ALLOWED_HOST_SANDBOX = "sandbox.flaxia.app"
private const val ALLOWED_HOST_SUFFIX = ".flaxia.app"

// The upstream SWF player page sends `Content-Security-Policy: default-src 'none'` without
// connect-src/script wasm allowances, which blocks Ruffle from fetching its WASM and the
// SWF from same-origin storage. Fetch the page ourselves and drop only the CSP headers
// for the main-frame response so the upstream Ruffle player can actually run.
private val swfPlayerClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()
}

private val SWF_SCRIPT_TAG_REGEX =
    Regex("""<script[^>]*src=["']https://unpkg\.com/@ruffle-rs/ruffle["'][^>]*>\s*</script>""")

// Force Ruffle onto the vanilla WebGL backend. The default wgpu-webgl backend generates a
// shader with more vertex uniforms than mobile/software GL exposes (GL_MAX_VERTEX_UNIFORM_VECTORS
// 256 on SwiftShader), which panics the player on some devices.
private const val SWF_PLAYER_CONFIG_SCRIPT =
    "<script>window.RufflePlayer = window.RufflePlayer || {}; " +
        "window.RufflePlayer.config = Object.assign({}, window.RufflePlayer.config || {}, " +
        "{ preferredRenderer: 'webgl' });</script>"

private fun injectSwfPlayerConfig(html: String): String =
    if (SWF_SCRIPT_TAG_REGEX.containsMatchIn(html)) {
        SWF_SCRIPT_TAG_REGEX.replace(html) { match -> match.value + SWF_PLAYER_CONFIG_SCRIPT }
    } else {
        html.replace("</head>", SWF_PLAYER_CONFIG_SCRIPT + "</head>")
    }

private val SWF_PAGE_DROPPED_RESPONSE_HEADERS = setOf(
    "content-security-policy",
    "content-security-policy-report-only",
    "content-encoding",
    "content-length",
    "content-type",
    "transfer-encoding",
    "connection",
)

private fun fetchSwfPlayerPage(url: String): WebResourceResponse? {
    return try {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "FlaxiaPulse/${BuildConfig.VERSION_NAME}")
            .header("Accept", "text/html,application/xhtml+xml")
            .build()
        swfPlayerClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val body = injectSwfPlayerConfig(response.body.string()).toByteArray(Charsets.UTF_8)
            val contentType = response.header("Content-Type") ?: "text/html; charset=utf-8"
            val mimeType = contentType.substringBefore(';').trim().ifEmpty { "text/html" }
            val encoding = contentType
                .substringAfter("charset=", "utf-8")
                .substringBefore(';')
                .trim()
                .ifEmpty { "utf-8" }
            val headers = buildMap {
                response.headers.names().forEach { name ->
                    if (name.lowercase() !in SWF_PAGE_DROPPED_RESPONSE_HEADERS) {
                        put(name, response.headers.values(name).joinToString(", "))
                    }
                }
            }
            WebResourceResponse(
                mimeType,
                encoding,
                response.code,
                response.message.ifBlank { "OK" },
                headers,
                ByteArrayInputStream(body),
            )
        }
    } catch (_: Exception) {
        null
    }
}

// Sandbox games load the loader HTML, assets and SDK scripts under https://flaxia.app, which
// are proxied (cookie-less) to the upstream https://sandbox.flaxia.app origin in
// shouldInterceptRequest. The SDK keeps its hard-coded https://flaxia.app parent origin and is
// served unmodified so postMessage frames match the loader's origin. This client has no
// CookieJar and no session cookie is attached.
private val sdkFetchClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .callTimeout(10, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()
}

private data class CachedGameLoaderResponse(
    val body: ByteArray,
    val fetchedAtMs: Long,
)

private val gameLoaderCache = ConcurrentHashMap<String, CachedGameLoaderResponse>()

private const val GAME_LOADER_ERROR_STATUS = 502

private fun buildGameLoaderErrorResponse(): WebResourceResponse =
    WebResourceResponse(
        "text/plain",
        "utf-8",
        GAME_LOADER_ERROR_STATUS,
        "Bad Gateway",
        mapOf(
            "Content-Type" to "text/plain; charset=utf-8",
            "Cache-Control" to "no-store",
            "X-Content-Type-Options" to "nosniff",
        ),
        ByteArrayInputStream(ByteArray(0)),
    )

private fun fetchUpstreamGameLoader(pathAndQuery: String): ByteArray? {
    val upstreamUrl = upstreamGameLoaderUrl(pathAndQuery) ?: return null
    return try {
        val request = Request.Builder()
            .url(upstreamUrl)
            .header("User-Agent", "FlaxiaPulse/${BuildConfig.VERSION_NAME}")
            .header("Accept", "*/*")
            .build()
        sdkFetchClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val contentLength = response.body.contentLength()
            if (!isGameLoaderContentLengthAllowed(contentLength)) return null
            when (val result = response.body.byteStream().readBytesBounded(GAME_LOADER_MAX_RESPONSE_BYTES)) {
                is BoundedReadResult.Success -> result.bytes
                BoundedReadResult.TooLarge -> null
            }
        }
    } catch (_: Exception) {
        null
    }
}

private fun buildGameLoaderResponse(pathAndQuery: String, body: ByteArray): WebResourceResponse {
    val contentType = gameLoaderContentType(pathAndQuery)
    val mimeType = contentType.substringBefore(';').trim().ifEmpty { "application/octet-stream" }
    val charset = contentType
        .substringAfter("charset=", "")
        .substringBefore(';')
        .trim()
        .ifEmpty { "utf-8" }
    return WebResourceResponse(
        mimeType,
        charset,
        200,
        "OK",
        gameLoaderProxyResponseHeaders(pathAndQuery),
        ByteArrayInputStream(body),
    )
}

private fun interceptGameLoaderRequest(request: WebResourceRequest?): WebResourceResponse? {
    if (request == null) return null
    val uri = request.url ?: return null
    val host = uri.host?.lowercase() ?: return null
    val path = uri.encodedPath ?: return null
    val query = uri.encodedQuery
    val pathAndQuery = if (query.isNullOrEmpty()) path else "$path?$query"
    if (!isGameLoaderProxyRequest(request.method, uri.scheme, host, uri.port, pathAndQuery)) return null
    return fetchGameLoaderResponse(pathAndQuery)
}

// Service worker script fetches do not go through WebViewClient.shouldInterceptRequest on all
// WebView versions, so route them through the same allowlisted, cookie-less proxy via a
// process-wide ServiceWorkerClient. Reference-count the active sandbox player WebViews and
// unregister the client (null) when the last one is disposed.
private val gameLoaderServiceWorkerLock = Any()
private var gameLoaderServiceWorkerClientUsers = 0

private fun acquireGameLoaderServiceWorkerClient(): Boolean {
    synchronized(gameLoaderServiceWorkerLock) {
        if (gameLoaderServiceWorkerClientUsers == 0) {
            try {
                ServiceWorkerController.getInstance().setServiceWorkerClient(
                    object : ServiceWorkerClient() {
                        override fun shouldInterceptRequest(request: WebResourceRequest?): WebResourceResponse? =
                            interceptGameLoaderRequest(request)
                    },
                )
            } catch (_: Exception) {
                return false
            }
        }
        gameLoaderServiceWorkerClientUsers++
        return true
    }
}

private fun releaseGameLoaderServiceWorkerClient() {
    synchronized(gameLoaderServiceWorkerLock) {
        if (gameLoaderServiceWorkerClientUsers <= 0) return
        gameLoaderServiceWorkerClientUsers--
        if (gameLoaderServiceWorkerClientUsers == 0) {
            try {
                // Passing null unregisters the client; if the platform rejects it, the
                // stateless allowlisted GET-only proxy remains installed harmlessly.
                ServiceWorkerController.getInstance().setServiceWorkerClient(null)
            } catch (_: Exception) {
                // Keep the proxy installed rather than crash on dispose.
            }
        }
    }
}

private fun fetchGameLoaderResponse(pathAndQuery: String): WebResourceResponse {
    val now = System.currentTimeMillis()
    val ttl = gameLoaderCacheTtlMs(pathAndQuery)
    val cached = gameLoaderCache[pathAndQuery]
    if (cached != null && (now - cached.fetchedAtMs) in 0 until ttl) {
        return buildGameLoaderResponse(pathAndQuery, cached.body)
    }
    val fetched = fetchUpstreamGameLoader(pathAndQuery)
    if (fetched != null) {
        val entry = CachedGameLoaderResponse(body = fetched, fetchedAtMs = now)
        synchronized(gameLoaderCache) {
            gameLoaderCache.remove(pathAndQuery)
            var totalBytes = gameLoaderCache.values.sumOf { it.body.size.toLong() }
            while (gameLoaderCache.isNotEmpty() &&
                (gameLoaderCache.size >= GAME_LOADER_CACHE_MAX_ENTRIES ||
                    totalBytes + fetched.size > GAME_LOADER_CACHE_MAX_TOTAL_BYTES)
            ) {
                val oldestKey = gameLoaderCache.entries
                    .minByOrNull { it.value.fetchedAtMs }
                    ?.key
                    ?: break
                val removed = gameLoaderCache.remove(oldestKey)
                if (removed != null) totalBytes -= removed.body.size
            }
            if (fetched.size <= GAME_LOADER_CACHE_MAX_TOTAL_BYTES) {
                gameLoaderCache[pathAndQuery] = entry
            }
        }
        return buildGameLoaderResponse(pathAndQuery, fetched)
    }
    // Static assets and SDK scripts may be served from a stale cached copy if the upstream
    // refresh failed; loader HTML never falls back to stale content.
    if (gameLoaderAllowsStaleFallback(pathAndQuery) && cached != null) {
        return buildGameLoaderResponse(pathAndQuery, cached.body)
    }
    // Never return null for a matched proxy target: returning null makes the WebView fall back
    // to the real https://flaxia.app network (with any cookie jar state). A synthetic error
    // response keeps all matched requests inside the cookie-less proxy path.
    return buildGameLoaderErrorResponse()
}

// Sandbox loader page (zip/html/wvfs) ships an experimental harness UI: a header with
// title, explanation, file input, buttons, status and metrics, plus #game container.
// The page is served with a strict CSP (style-src 'self'), so an injected <style> element
// is blocked; mutate element style properties directly instead. Hide the harness chrome,
// promote the status element to a small pill for loading/error only, and pin #game and
// its iframe to the full WebView viewport. The WebView also reports a zero-height CSS
// viewport in some cases, so explicit pixel dimensions are derived from
// visualViewport/window and refreshed on resize and DOM mutations.
private const val SANDBOX_FOCUS_JS = """
(function () {
  function setStyle(el, prop, value) {
    if (el && el.style) el.style.setProperty(prop, value, 'important');
  }
  function hide(el) {
    setStyle(el, 'display', 'none');
  }
  function viewportSize() {
    var vv = window.visualViewport;
    var w = (vv && vv.width) || window.innerWidth || document.documentElement.clientWidth || 0;
    var h = (vv && vv.height) || window.innerHeight || document.documentElement.clientHeight || 0;
    return { w: Math.round(w), h: Math.round(h) };
  }
  function apply() {
    var root = document.documentElement;
    var body = document.body;
    setStyle(root, 'margin', '0');
    setStyle(root, 'padding', '0');
    setStyle(root, 'height', '100%');
    setStyle(root, 'overflow', 'hidden');
    setStyle(root, 'background', '#000');
    if (body) {
      setStyle(body, 'margin', '0');
      setStyle(body, 'padding', '0');
      setStyle(body, 'height', '100%');
      setStyle(body, 'overflow', 'hidden');
      setStyle(body, 'background', '#000');
    }
    var status = document.getElementById('status');
    if (status && status.parentElement !== body && body) {
      body.appendChild(status);
    }
    var headers = document.querySelectorAll('header');
    for (var i = 0; i < headers.length; i++) hide(headers[i]);
    var metrics = document.getElementById('metrics');
    hide(metrics);
    var outputs = document.querySelectorAll('output');
    for (var j = 0; j < outputs.length; j++) hide(outputs[j]);
    var size = viewportSize();
    var game = document.getElementById('game');
    if (game) {
      setStyle(game, 'position', 'fixed');
      setStyle(game, 'left', '0');
      setStyle(game, 'top', '0');
      setStyle(game, 'right', '0');
      setStyle(game, 'bottom', '0');
      if (size.w > 0) setStyle(game, 'width', size.w + 'px');
      if (size.h > 0) setStyle(game, 'height', size.h + 'px');
      setStyle(game, 'margin', '0');
      setStyle(game, 'padding', '0');
      setStyle(game, 'overflow', 'hidden');
      setStyle(game, 'background', '#000');
      var frame = game.querySelector('iframe');
      if (frame) {
        setStyle(frame, 'display', 'block');
        setStyle(frame, 'position', 'absolute');
        setStyle(frame, 'left', '0');
        setStyle(frame, 'top', '0');
        setStyle(frame, 'width', '100%');
        setStyle(frame, 'height', '100%');
        setStyle(frame, 'border', '0');
        setStyle(frame, 'background', '#000');
      }
    }
    if (status) {
      var state = status.dataset ? status.dataset.state : '';
      if (state === 'error' || state === 'loading') {
        setStyle(status, 'display', 'block');
        setStyle(status, 'position', 'fixed');
        setStyle(status, 'left', '12px');
        setStyle(status, 'bottom', '12px');
        setStyle(status, 'z-index', '2147483647');
        setStyle(status, 'max-width', 'calc(100vw - 24px)');
        setStyle(status, 'margin', '0');
        setStyle(status, 'padding', '6px 10px');
        setStyle(status, 'border-radius', '999px');
        setStyle(status, 'background', 'rgba(0, 0, 0, 0.72)');
        setStyle(status, 'color', '#fff');
        setStyle(status, 'font', '500 12px/1.35 system-ui, -apple-system, sans-serif');
        setStyle(status, 'pointer-events', 'none');
        setStyle(status, 'white-space', 'nowrap');
        setStyle(status, 'overflow', 'hidden');
        setStyle(status, 'text-overflow', 'ellipsis');
      } else {
        hide(status);
      }
    }
  }
  apply();
  if (!window.__flaxiaFocusBound) {
    window.__flaxiaFocusBound = true;
    window.addEventListener('resize', apply);
    window.addEventListener('orientationchange', apply);
    if (window.visualViewport) {
      window.visualViewport.addEventListener('resize', apply);
    }
    var timer = setInterval(apply, 500);
    setTimeout(function () { clearInterval(timer); }, 30000);
    if (document.body && window.MutationObserver) {
      var observer = new MutationObserver(function () { apply(); });
      observer.observe(document.body, {
        childList: true,
        subtree: true,
        attributes: true,
        attributeFilter: ['data-state'],
      });
    }
  }
})();
"""

// Legacy SWF posts load the upstream Ruffle player page (/api/ogp-player/<postId>). Keep
// its layout sizing but pin html/body to the WebView viewport with a black background
// so Ruffle fills the available area even when the CSS viewport height is unreliable.
// Mutate styles directly rather than injecting a <style> element (CSP-safe).
private const val SWF_VIEWPORT_FIX_JS = """
(function () {
  function setStyle(el, prop, value) {
    if (el && el.style) el.style.setProperty(prop, value, 'important');
  }
  function apply() {
    var vv = window.visualViewport;
    var w = vv && vv.width ? vv.width : (window.innerWidth || document.documentElement.clientWidth || 0);
    var h = vv && vv.height ? vv.height : (window.innerHeight || document.documentElement.clientHeight || 0);
    w = Math.round(w);
    h = Math.round(h);
    var root = document.documentElement;
    var body = document.body;
    setStyle(root, 'margin', '0');
    setStyle(root, 'padding', '0');
    setStyle(root, 'overflow', 'hidden');
    setStyle(root, 'background', '#000');
    if (body) {
      setStyle(body, 'margin', '0');
      setStyle(body, 'padding', '0');
      setStyle(body, 'overflow', 'hidden');
      setStyle(body, 'background', '#000');
    }
    if (w > 0) {
      setStyle(root, 'width', w + 'px');
      if (body) setStyle(body, 'width', w + 'px');
    }
    if (h > 0) {
      setStyle(root, 'height', h + 'px');
      if (body) setStyle(body, 'height', h + 'px');
    }
    var players = document.querySelectorAll('embed, object, ruffle-object, ruffle-embed, ruffle-player');
    for (var i = 0; i < players.length; i++) {
      var el = players[i];
      setStyle(el, 'display', 'block');
      if (w > 0) setStyle(el, 'width', w + 'px');
      if (h > 0) setStyle(el, 'height', h + 'px');
      setStyle(el, 'background', '#000');
    }
  }
  apply();
  if (!window.__flaxiaSwfBound) {
    window.__flaxiaSwfBound = true;
    window.addEventListener('resize', apply);
    window.addEventListener('orientationchange', apply);
    if (window.visualViewport) {
      window.visualViewport.addEventListener('resize', apply);
    }
    var timer = setInterval(apply, 500);
    setTimeout(function () { clearInterval(timer); }, 30000);
    if (document.body && window.MutationObserver) {
      var observer = new MutationObserver(function () { apply(); });
      observer.observe(document.body, { childList: true, subtree: true });
    }
  }
})();
"""

// Sandboxed game iframe sends protocol frames with window.parent.postMessage(...) from an
// opaque origin (`event.origin === 'null'`). Only accept frames whose source is the game iframe
// window, then forward the raw JSON into the native GameBridge. Parent→game replies are posted
// back to the game iframe(s) via window.__flaxiaDispatchToGame.
private const val GAME_BRIDGE_JS = """
(function (token) {
  if (window.__flaxiaBridgeInstalled) return;
  window.__flaxiaBridgeInstalled = true;
  function gameFrames() {
    var list = [];
    var nodes = document.querySelectorAll('#game iframe, main iframe');
    if (!nodes || nodes.length === 0) nodes = document.querySelectorAll('iframe');
    for (var i = 0; i < nodes.length; i++) {
      var frame = nodes[i];
      if (list.indexOf(frame) === -1) list.push(frame);
    }
    return list;
  }
  window.__flaxiaDispatchToGame = function (msg) {
    try {
      var obj = typeof msg === 'string' ? JSON.parse(msg) : msg;
      if (!obj || typeof obj !== 'object') return;
      var frames = gameFrames();
      for (var i = 0; i < frames.length; i++) {
        var w = frames[i].contentWindow;
        if (w) {
          try {
            w.postMessage(obj, '*');
          } catch (e) {}
        }
      }
    } catch (e) {}
  };
  window.addEventListener('message', function (ev) {
    try {
      if (ev.origin !== 'null') return;
      var frames = gameFrames();
      var matched = false;
      for (var i = 0; i < frames.length; i++) {
        if (frames[i].contentWindow === ev.source) {
          matched = true;
          break;
        }
      }
      if (!matched) return;
      var d = ev.data;
      if (!d || typeof d !== 'object' || typeof d.type !== 'string') return;
      var t = d.type;
      var allowed = t.indexOf('MULTIPLAYER_') === 0 ||
        t === 'CREATE_TITLE' ||
        t === 'AWARD_TITLE' ||
        t === 'POST_SCORE' ||
        t === 'REQUEST_IDENTITY' ||
        t === 'REQUEST_FULLSCREEN' ||
        t === 'REQUEST_FRESH' ||
        t === 'REQUEST_COMPOSE';
      if (!allowed) return;
      if (window.FlaxiaAndroidGame && typeof window.FlaxiaAndroidGame.send === 'function') {
        window.FlaxiaAndroidGame.send(token, JSON.stringify(d));
      }
    } catch (e) {}
  });
})("__FLX_BRIDGE_TOKEN__");
"""

private fun buildGameBridgeJs(token: String): String =
    GAME_BRIDGE_JS.replace(GAME_BRIDGE_TOKEN_PLACEHOLDER, token)

private class GameBridge(
    private val currentToken: () -> String?,
    private val onMessage: (String) -> Unit,
) {
    @JavascriptInterface
    fun send(token: String?, json: String?) {
        if (!bridgeTokensMatch(currentToken(), token)) return
        if (json == null || json.isBlank() || json.length > MAX_GAME_BRIDGE_MESSAGE_CHARS) return
        onMessage(json)
    }
}

private fun buildPlayerIdentityMessage(authState: AuthState): String =
    buildJsonObject {
        put("type", "PLAYER_IDENTITY")
        put("identity", buildPlayerIdentity(authState))
    }.toString()

private fun fullscreenResponseMessage(granted: Boolean): String =
    buildJsonObject {
        put("type", if (granted) "FULLSCREEN_GRANTED" else "FULLSCREEN_DENIED")
    }.toString()

private fun freshResponseMessage(granted: Boolean): String =
    buildJsonObject {
        put("type", if (granted) "FRESH_GRANTED" else "FRESH_DENIED")
    }.toString()

private fun buildPlayerIdentity(authState: AuthState): JsonElement {
    val user = (authState as? AuthState.LoggedIn)?.user
    if (user == null) {
        return buildJsonObject {
            put("userId", JsonNull)
            put("username", JsonNull)
            put("displayName", JsonNull)
            put("avatarKey", JsonNull)
            put("equippedTitle", JsonNull)
        }
    }
    return buildJsonObject {
        put("userId", JsonPrimitive(user.id))
        put("username", JsonPrimitive(user.username))
        put("displayName", user.displayName?.let { JsonPrimitive(it) } ?: JsonNull)
        put("avatarKey", user.avatarKey?.let { JsonPrimitive(it) } ?: JsonNull)
        put("equippedTitle", buildEquippedTitle(user))
    }
}

private fun buildEquippedTitle(user: User): JsonElement {
    val titleId = user.equippedTitleId ?: return JsonNull
    return buildJsonObject {
        put("id", JsonPrimitive(titleId))
        put("name", JsonPrimitive(user.titleName ?: ""))
        put("nameJa", JsonPrimitive(user.titleNameJa ?: ""))
        put("description", JsonPrimitive(user.titleDescription ?: ""))
        put("descriptionJa", JsonPrimitive(user.titleDescriptionJa ?: ""))
        put("icon", JsonPrimitive(user.titleIcon ?: ""))
    }
}

private fun titleErrorMessage(code: String, message: String, titleId: String?): String =
    buildJsonObject {
        put("type", "TITLE_ERROR")
        put("code", code.take(MAX_TITLE_ERROR_CODE_LENGTH))
        put("message", message.take(MAX_TITLE_ERROR_MESSAGE_LENGTH))
        if (titleId != null) {
            put("titleId", titleId.take(MAX_TITLE_ID_LENGTH))
        }
    }.toString()

private fun titleErrorCode(exception: ApiException): String {
    val serverCode = exception.errorCode?.trim()
    if (serverCode != null && serverCode.isNotEmpty() && SERVER_ERROR_CODE_REGEX.matches(serverCode)) {
        return serverCode.take(MAX_TITLE_ERROR_CODE_LENGTH)
    }
    return when (exception.status) {
        400 -> "INVALID_TITLE"
        401 -> "UNAUTHENTICATED"
        403 -> "FORBIDDEN"
        404 -> "POST_NOT_FOUND"
        409 -> "TITLE_CONFLICT"
        429 -> "RATE_LIMITED"
        else -> "INTERNAL"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GamePlayerScreen(
    postId: String,
    postRepository: PostRepository,
    onBack: () -> Unit,
    onOpenThread: (String) -> Unit,
    embedded: Boolean = false,
) {
    val state = rememberGamePlayerState(postId, postRepository)
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    if (embedded) {
        Box(modifier = Modifier.fillMaxSize()) {
            GamePlayerWebContent(
                state = state,
                modifier = Modifier.fillMaxSize(),
            )
            GamePlayerCustomViewOverlay(state = state)
        }
        return
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = stringResource(R.string.arcade_game_title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.action_back),
                            )
                        }
                    },
                    actions = {
                        if (state.post != null && !state.isSwf && state.versions.isNotEmpty()) {
                            if (isLandscape) {
                                IconButton(onClick = state::openVersions) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.List,
                                        contentDescription = stringResource(R.string.arcade_versions),
                                    )
                                }
                            } else {
                                TextButton(onClick = state::openVersions) {
                                    Text(
                                        text = stringResource(R.string.arcade_versions),
                                        style = MaterialTheme.typography.labelLarge,
                                    )
                                }
                            }
                        }
                        IconButton(onClick = { onOpenThread(state.postId) }) {
                            Icon(
                                painter = painterResource(R.drawable.ic_reply),
                                contentDescription = stringResource(R.string.arcade_comments),
                            )
                        }
                        IconButton(onClick = state::requestReload) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = stringResource(R.string.arcade_refresh),
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        scrolledContainerColor = MaterialTheme.colorScheme.background,
                    ),
                )
            },
        ) { padding ->
            Box(
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize(),
            ) {
                GamePlayerWebContent(
                    state = state,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        GamePlayerCustomViewOverlay(state = state)
    }
}

/**
 * State holder for a single game player surface. The standalone route owns one via its
 * NavBackStackEntry; the inline Arcade feed owns one for the active page and reuses it while
 * the WebView itself is keyed by post/version inside [GamePlayerStage].
 */
internal class GamePlayerState(
    val postId: String,
    val postRepository: PostRepository,
    private val viewModel: GamePlayerViewModel,
    uiStateState: State<GamePlayerUiState>,
    reloadSignalState: MutableState<Int>,
    versionsState: MutableState<List<GameVersion>>,
    showVersionsDialogState: MutableState<Boolean>,
    selectedVersionIdState: MutableState<String?>,
    customViewState: MutableState<View?>,
    customViewCallbackState: MutableState<WebChromeClient.CustomViewCallback?>,
    postBrowserOpenFailedState: MutableState<Boolean>,
) {
    val uiState: GamePlayerUiState by uiStateState
    var reloadSignal: Int by reloadSignalState
    var versions: List<GameVersion> by versionsState
    var showVersionsDialog: Boolean by showVersionsDialogState
    var selectedVersionId: String? by selectedVersionIdState
    var customView: View? by customViewState
    var customViewCallback: WebChromeClient.CustomViewCallback? by customViewCallbackState
    var postBrowserOpenFailed: Boolean by postBrowserOpenFailedState

    val post: Post? get() = uiState.post
    val isSwf: Boolean get() = post?.swfKey?.trim()?.startsWith("swf/") == true

    val playerUrl: String
        get() = if (isSwf) {
            "$SWF_PLAYER_BASE_URL${Uri.encode(postId)}"
        } else {
            buildString {
                append(SANDBOX_PLAYER_BASE_URL)
                append("?post=").append(Uri.encode(postId))
                val versionId = selectedVersionId
                if (!versionId.isNullOrBlank()) {
                    append("&v=").append(Uri.encode(versionId))
                }
            }
        }

    val threadUrl: String get() = "$THREAD_BASE_URL${Uri.encode(postId)}"

    fun requestReload() {
        if (post != null) {
            reloadSignal++
        } else if (!uiState.isLoading) {
            postBrowserOpenFailed = false
            viewModel.load(postId)
        }
    }

    fun retryLoad() {
        postBrowserOpenFailed = false
        viewModel.load(postId)
    }

    fun openInBrowser(context: Context) {
        postBrowserOpenFailed = !openInSystemBrowser(context, threadUrl)
    }

    fun openVersions() {
        if (post != null && !isSwf && versions.isNotEmpty()) {
            showVersionsDialog = true
        }
    }

    fun dismissVersions() {
        showVersionsDialog = false
    }

    fun selectLatestVersion() {
        selectedVersionId = null
        showVersionsDialog = false
    }

    fun selectVersion(version: GameVersion) {
        selectedVersionId = version.id
        showVersionsDialog = false
    }

    fun showCustomView(view: View, callback: WebChromeClient.CustomViewCallback) {
        if (customView != null) {
            callback.onCustomViewHidden()
        } else {
            (view.parent as? ViewGroup)?.removeView(view)
            customView = view
            customViewCallback = callback
        }
    }

    fun hideCustomView() {
        val callback = customViewCallback
        customView = null
        customViewCallback = null
        callback?.onCustomViewHidden()
    }
}

@Composable
internal fun rememberGamePlayerState(
    postId: String,
    postRepository: PostRepository,
): GamePlayerState {
    val viewModel: GamePlayerViewModel = viewModel(
        factory = GamePlayerViewModel.factory(postRepository),
    )
    val uiStateState = viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val container = remember(context) {
        (context.applicationContext as FlaxiaPulseApp).container
    }

    val reloadSignalState = remember(postId) { mutableStateOf(0) }
    val versionsState = remember(postId) { mutableStateOf<List<GameVersion>>(emptyList()) }
    val showVersionsDialogState = remember(postId) { mutableStateOf(false) }
    val selectedVersionIdState = remember(postId) { mutableStateOf<String?>(null) }
    val customViewState = remember(postId) { mutableStateOf<View?>(null) }
    val customViewCallbackState = remember(postId) {
        mutableStateOf<WebChromeClient.CustomViewCallback?>(null)
    }
    val postBrowserOpenFailedState = remember(postId) { mutableStateOf(false) }

    LaunchedEffect(postId) {
        if (postId.isNotBlank()) {
            viewModel.load(postId)
        }
    }

    val currentPost = uiStateState.value.post
    val currentIsSwf = currentPost?.swfKey?.trim()?.startsWith("swf/") == true
    LaunchedEffect(postId, currentPost?.id, currentIsSwf) {
        if (postId.isBlank() || currentPost == null || currentIsSwf) {
            versionsState.value = emptyList()
            selectedVersionIdState.value = null
            showVersionsDialogState.value = false
            return@LaunchedEffect
        }
        val fetched = try {
            container.api.getPostVersions(postId)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
        versionsState.value = fetched
        val selected = selectedVersionIdState.value
        if (selected != null && fetched.none { it.id == selected }) {
            selectedVersionIdState.value = null
        }
    }

    return remember(postId) {
        GamePlayerState(
            postId = postId,
            postRepository = postRepository,
            viewModel = viewModel,
            uiStateState = uiStateState,
            reloadSignalState = reloadSignalState,
            versionsState = versionsState,
            showVersionsDialogState = showVersionsDialogState,
            selectedVersionIdState = selectedVersionIdState,
            customViewState = customViewState,
            customViewCallbackState = customViewCallbackState,
            postBrowserOpenFailedState = postBrowserOpenFailedState,
        )
    }
}

/**
 * Chrome-less player surface reused by both the standalone [GamePlayerScreen] route and the
 * inline Arcade feed. The WebView bridge, SDK proxy, multiplayer and cookie lifecycle all
 * live inside [PlayerViewport] and are preserved here.
 */
@Composable
internal fun GamePlayerWebContent(
    state: GamePlayerState,
    modifier: Modifier = Modifier,
    webBackEnabled: Boolean = true,
) {
    val rootView = LocalView.current
    DisposableEffect(rootView) {
        val previousKeepScreenOn = rootView.keepScreenOn
        rootView.keepScreenOn = true
        onDispose {
            rootView.keepScreenOn = previousKeepScreenOn
        }
    }

    Box(modifier = modifier) {
        GamePlayerStage(
            state = state,
            modifier = Modifier.fillMaxSize(),
            webBackEnabled = webBackEnabled,
        )
        GamePlayerVersionDialog(state = state)
    }
}

@Composable
internal fun GamePlayerStage(
    state: GamePlayerState,
    modifier: Modifier = Modifier,
    webBackEnabled: Boolean = true,
) {
    val context = LocalContext.current
    val uiState = state.uiState
    val post = uiState.post
    Box(modifier = modifier) {
        when {
            uiState.isLoading && post == null -> {
                PostLoadingState()
            }
            post != null && uiState.loadedPostId == state.postId -> {
                key(state.postId, state.playerUrl) {
                    PlayerViewport(
                        postId = state.postId,
                        postRepository = state.postRepository,
                        playerUrl = state.playerUrl,
                        isSwf = state.isSwf,
                        reloadSignal = state.reloadSignal,
                        webBackEnabled = webBackEnabled,
                        onShowCustomView = state::showCustomView,
                        onHideCustomView = state::hideCustomView,
                    )
                }
            }
            post != null -> {
                // Stale post snapshot from the previous game while the requested one loads.
                PostLoadingState()
            }
            else -> {
                PostLoadErrorState(
                    detail = uiState.error,
                    browserOpenFailed = state.postBrowserOpenFailed,
                    onRetry = state::retryLoad,
                    onOpenBrowser = { state.openInBrowser(context) },
                )
            }
        }
    }
}

@Composable
internal fun GamePlayerVersionDialog(state: GamePlayerState) {
    if (state.showVersionsDialog && !state.isSwf && state.versions.isNotEmpty()) {
        VersionHistoryDialog(
            versions = state.versions,
            selectedVersionId = state.selectedVersionId,
            onSelectLatest = state::selectLatestVersion,
            onSelectVersion = state::selectVersion,
            onDismiss = state::dismissVersions,
        )
    }
}

@Composable
internal fun GamePlayerCustomViewOverlay(state: GamePlayerState) {
    val customView = state.customView ?: return
    BackHandler { state.hideCustomView() }
    key(customView) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            AndroidView(
                factory = { customView },
                update = {},
                modifier = Modifier.fillMaxSize(),
            )
            IconButton(
                onClick = state::hideCustomView,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = 8.dp, end = 12.dp)
                    .background(Color.Black.copy(alpha = 0.5f), CircleShape),
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(R.string.action_close),
                    tint = Color.White,
                )
            }
        }
    }
}

// Lint's JavascriptInterface check cannot resolve the remembered local bridge instance here;
// GameBridge.send is annotated with @JavascriptInterface.
@SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
@Composable
private fun PlayerViewport(
    postId: String,
    postRepository: PostRepository,
    playerUrl: String,
    isSwf: Boolean,
    reloadSignal: Int,
    webBackEnabled: Boolean = true,
    onShowCustomView: (View, WebChromeClient.CustomViewCallback) -> Unit,
    onHideCustomView: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val container = remember(context) {
        (context.applicationContext as FlaxiaPulseApp).container
    }
    val backgroundColorArgb = MaterialTheme.colorScheme.background.toArgb()
    val openFailedMessage = stringResource(R.string.arcade_open_failed)
    val gameErrorMessage = stringResource(R.string.arcade_game_error)
    val httpErrorFormat = stringResource(R.string.arcade_http_error)
    val titleCreatedMessage = stringResource(R.string.arcade_title_created)
    val titleAwardedMessage = stringResource(R.string.arcade_title_awarded)
    val titleInvalidMessage = stringResource(R.string.arcade_title_invalid)
    val titleNetworkErrorMessage = stringResource(R.string.arcade_title_network_error)
    val titleInternalErrorMessage = stringResource(R.string.arcade_title_internal_error)
    val scoreFailedMessage = stringResource(R.string.arcade_score_failed)
    val composePostedMessage = stringResource(R.string.arcade_compose_posted)
    val composeFailedMessage = stringResource(R.string.arcade_compose_failed)
    val composeLoginRequiredMessage = stringResource(R.string.arcade_compose_login_required)
    val freshFailedMessage = stringResource(R.string.arcade_fresh_failed)
    val freshLoginRequiredMessage = stringResource(R.string.arcade_fresh_login_required)

    var progress by remember(playerUrl) { mutableStateOf(0) }
    var composeText by remember { mutableStateOf<String?>(null) }
    var composeSubmitting by remember { mutableStateOf(false) }
    var composeError by remember { mutableStateOf<String?>(null) }
    var pageLoaded by remember(playerUrl) { mutableStateOf(false) }
    var webError by remember(playerUrl) { mutableStateOf<String?>(null) }
    var canGoBack by remember(playerUrl) { mutableStateOf(false) }
    var currentUrl by remember(playerUrl) { mutableStateOf(playerUrl) }

    val scope = rememberCoroutineScope()
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val disposed = remember { AtomicBoolean(false) }
    val webViewRef = remember { AtomicReference<WebView?>(null) }
    val bridgeToken = remember { AtomicReference<String?>(null) }

    val dispatchToGame: (String) -> Unit = { parentJson ->
        if (!disposed.get()) {
            val view = webViewRef.get()
            if (view != null) {
                val quoted = JsonPrimitive(parentJson).toString()
                view.evaluateJavascript(
                    "window.__flaxiaDispatchToGame && window.__flaxiaDispatchToGame($quoted)",
                    null,
                )
            }
        }
    }

    val session: MultiplayerSession = remember {
        MultiplayerSession(container.multiplayerRepository) { parentJson ->
            mainHandler.post {
                if (!disposed.get()) dispatchToGame(parentJson)
            }
        }
    }

    fun handleGameBridgeMessage(json: String) {
        val message = parseGameBridgeMessage(json) ?: return
        when (message.type) {
            "REQUEST_FULLSCREEN" -> {
                // The player is already a dedicated full-screen route on Android (its WebView
                // fills the content viewport), so report the request as granted. HTML5 media
                // fullscreen continues to be handled through the WebChromeClient custom view.
                dispatchToGame(fullscreenResponseMessage(granted = true))
            }

            "REQUEST_FRESH" -> {
                if (container.authRepository.authState.value !is AuthState.LoggedIn) {
                    dispatchToGame(freshResponseMessage(granted = false))
                    Toast.makeText(context, freshLoginRequiredMessage, Toast.LENGTH_SHORT).show()
                    return
                }
                scope.launch {
                    try {
                        postRepository.toggleFresh(postId)
                        if (!disposed.get()) {
                            dispatchToGame(freshResponseMessage(granted = true))
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: ApiException) {
                        if (!disposed.get()) {
                            dispatchToGame(freshResponseMessage(granted = false))
                            Toast.makeText(
                                context,
                                if (e.status == 401) freshLoginRequiredMessage else freshFailedMessage,
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    } catch (_: IOException) {
                        if (!disposed.get()) {
                            dispatchToGame(freshResponseMessage(granted = false))
                            Toast.makeText(context, freshFailedMessage, Toast.LENGTH_SHORT).show()
                        }
                    } catch (_: Exception) {
                        if (!disposed.get()) {
                            dispatchToGame(freshResponseMessage(granted = false))
                            Toast.makeText(context, freshFailedMessage, Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }

            "REQUEST_COMPOSE" -> {
                if (composeText != null || composeSubmitting) return
                if (container.authRepository.authState.value !is AuthState.LoggedIn) {
                    Toast.makeText(context, composeLoginRequiredMessage, Toast.LENGTH_SHORT).show()
                    return
                }
                val rawText = message.stringField("text")
                composeError = null
                composeSubmitting = false
                composeText = rawText?.take(PostText.MAX_LENGTH) ?: ""
            }

            "REQUEST_IDENTITY" -> {
                dispatchToGame(buildPlayerIdentityMessage(container.authRepository.authState.value))
            }

            "CREATE_TITLE", "AWARD_TITLE" -> {
                val create = message.type == "CREATE_TITLE"
                val rawTitleId = message.stringField("titleId")
                val name = message.stringField("name")
                if (rawTitleId == null || rawTitleId.isBlank() || name == null || name.isBlank()) {
                    dispatchToGame(
                        titleErrorMessage(
                            code = "INVALID_TITLE",
                            message = titleInvalidMessage,
                            titleId = rawTitleId?.takeIf { it.isNotBlank() },
                        ),
                    )
                    return
                }
                if (rawTitleId.length > MAX_TITLE_ID_LENGTH ||
                    name.length > MAX_TITLE_NAME_LENGTH ||
                    !GAME_TITLE_ID_REGEX.matches(rawTitleId)
                ) {
                    dispatchToGame(
                        titleErrorMessage(
                            code = "INVALID_TITLE",
                            message = titleInvalidMessage,
                            titleId = rawTitleId,
                        ),
                    )
                    return
                }
                val nameJa = message.stringField("nameJa")
                val description = message.stringField("description")
                val descriptionJa = message.stringField("descriptionJa")
                val icon = message.stringField("icon")
                if ((nameJa != null && nameJa.length > MAX_TITLE_NAME_LENGTH) ||
                    (description != null && description.length > MAX_TITLE_DESCRIPTION_LENGTH) ||
                    (descriptionJa != null && descriptionJa.length > MAX_TITLE_DESCRIPTION_LENGTH) ||
                    (icon != null && icon.length > MAX_TITLE_ICON_LENGTH)
                ) {
                    dispatchToGame(
                        titleErrorMessage(
                            code = "INVALID_TITLE",
                            message = titleInvalidMessage,
                            titleId = rawTitleId,
                        ),
                    )
                    return
                }
                val titleId = rawTitleId
                val request = GameTitleRequest(
                    postId = postId,
                    titleId = titleId,
                    name = name,
                    nameJa = nameJa,
                    description = description,
                    descriptionJa = descriptionJa,
                    icon = icon,
                )
                scope.launch {
                    try {
                        if (create) {
                            container.userRepository.createGameTitle(request)
                        } else {
                            container.userRepository.awardGameTitle(request)
                        }
                        if (!disposed.get()) {
                            dispatchToGame(
                                buildJsonObject {
                                    put("type", if (create) "TITLE_CREATED" else "TITLE_AWARDED")
                                    put("titleId", titleId)
                                }.toString(),
                            )
                            Toast.makeText(
                                context,
                                if (create) titleCreatedMessage else titleAwardedMessage,
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: ApiException) {
                        if (!disposed.get()) {
                            dispatchToGame(
                                titleErrorMessage(
                                    code = titleErrorCode(e),
                                    message = e.toUserMessage(),
                                    titleId = titleId,
                                ),
                            )
                        }
                    } catch (_: IOException) {
                        if (!disposed.get()) {
                            dispatchToGame(
                                titleErrorMessage(
                                    code = "NETWORK",
                                    message = titleNetworkErrorMessage,
                                    titleId = titleId,
                                ),
                            )
                        }
                    } catch (_: Exception) {
                        if (!disposed.get()) {
                            dispatchToGame(
                                titleErrorMessage(
                                    code = "INTERNAL",
                                    message = titleInternalErrorMessage,
                                    titleId = titleId,
                                ),
                            )
                        }
                    }
                }
            }

            "POST_SCORE" -> {
                val scoreElement = message.payload["score"]
                val score = if (scoreElement is JsonPrimitive && !scoreElement.isString) {
                    scoreElement.doubleOrNull
                } else {
                    null
                }
                val labelElement = message.payload["label"]
                val label = when {
                    labelElement == null || labelElement is JsonNull -> ""
                    labelElement is JsonPrimitive && labelElement.isString -> labelElement.content
                    else -> null
                }
                if (score == null || !score.isFinite() || score < 0.0 || score > MAX_SCORE ||
                    label == null || label.length > MAX_SCORE_LABEL_LENGTH
                ) {
                    return
                }
                val requestedScore = score
                val requestedLabel = label
                scope.launch {
                    try {
                        val response = container.multiplayerRepository.submitScore(
                            SubmitScoreRequest(
                                gameId = postId,
                                score = requestedScore,
                                label = requestedLabel,
                            ),
                        )
                        if (!disposed.get()) {
                            val responseScore = response.score
                            val submittedScore = if (!responseScore.isFinite() ||
                                responseScore < 0.0 || responseScore > MAX_SCORE ||
                                (responseScore == 0.0 && requestedScore != 0.0)
                            ) {
                                requestedScore
                            } else {
                                responseScore
                            }
                            val submittedLabel = response.label ?: requestedLabel
                            dispatchToGame(
                                buildJsonObject {
                                    put("type", "SCORE_SUBMITTED")
                                    put("score", JsonPrimitive(submittedScore))
                                    put("label", submittedLabel)
                                }.toString(),
                            )
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        if (!disposed.get()) {
                            Toast.makeText(context, scoreFailedMessage, Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }

            else -> session.handleGameMessage(json)
        }
    }

    fun submitComposePost() {
        val text = composeText ?: return
        val validationError = PostText.validationError(text)
        if (validationError != null) {
            composeError = validationError
            return
        }
        if (composeSubmitting) return
        if (container.authRepository.authState.value !is AuthState.LoggedIn) {
            composeError = composeLoginRequiredMessage
            return
        }
        composeSubmitting = true
        composeError = null
        scope.launch {
            try {
                postRepository.createPost(text)
                if (!disposed.get()) {
                    composeText = null
                    composeError = null
                    composeSubmitting = false
                    Toast.makeText(context, composePostedMessage, Toast.LENGTH_SHORT).show()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                if (!disposed.get()) {
                    composeSubmitting = false
                    composeError = if (e.status == 401) composeLoginRequiredMessage else e.toUserMessage()
                }
            } catch (_: IOException) {
                if (!disposed.get()) {
                    composeSubmitting = false
                    composeError = composeFailedMessage
                }
            } catch (_: Exception) {
                if (!disposed.get()) {
                    composeSubmitting = false
                    composeError = composeFailedMessage
                }
            }
        }
    }

    val openExternalUrl: (String) -> Unit = { url ->
        if (!openInSystemBrowser(context, url)) {
            webError = openFailedMessage
        }
    }

    val cookiesAcceptanceOverridden = remember(playerUrl) { AtomicBoolean(false) }
    val previousAcceptCookie = remember(playerUrl) { AtomicBoolean(true) }
    val serviceWorkerClientAcquired = remember(playerUrl) { AtomicBoolean(false) }

    val webView = remember(playerUrl) {
        val cookieManager = CookieManager.getInstance()
        previousAcceptCookie.set(cookieManager.acceptCookie())
        val crowdBackgroundEnabled = CrowdBackgroundController.isEnabled(context.applicationContext)
        WebView(context).apply {
            setBackgroundColor(backgroundColorArgb)
            overScrollMode = View.OVER_SCROLL_NEVER
            isScrollbarFadingEnabled = true
            isVerticalScrollBarEnabled = false
            isHorizontalScrollBarEnabled = false
            isLongClickable = false
            setOnLongClickListener { true }
            isHapticFeedbackEnabled = true
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = true
                mediaPlaybackRequiresUserGesture = false
                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                builtInZoomControls = false
                displayZoomControls = false
                setSupportZoom(false)
                allowFileAccess = false
                allowContentAccess = false
                loadsImagesAutomatically = true
                cacheMode = WebSettings.LOAD_DEFAULT
                setSupportMultipleWindows(false)
                javaScriptCanOpenWindowsAutomatically = false
            }
            if (!isSwf) {
                if (acquireGameLoaderServiceWorkerClient()) serviceWorkerClientAcquired.set(true)
                addJavascriptInterface(
                    GameBridge(
                        currentToken = { bridgeToken.get() },
                        onMessage = { json ->
                            mainHandler.post {
                                if (!disposed.get()) handleGameBridgeMessage(json)
                            }
                        },
                    ),
                    GAME_BRIDGE_NAME,
                )
            }
            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(
                    view: WebView?,
                    request: WebResourceRequest?,
                ): WebResourceResponse? {
                    if (request == null) return null
                    val uri = request.url ?: return null
                    if (isSwf) {
                        if (!request.isForMainFrame || request.method != "GET") return null
                        if (uri.scheme?.lowercase() != "https") return null
                        if (uri.host?.lowercase() != "flaxia.app") return null
                        if (uri.port != -1 && uri.port != 443) return null
                        val url = uri.toString()
                        if (!url.startsWith(SWF_PLAYER_BASE_URL)) return null
                        return fetchSwfPlayerPage(url) ?: buildGameLoaderErrorResponse()
                    }
                    return interceptGameLoaderRequest(request)
                }

                override fun shouldOverrideUrlLoading(
                    view: WebView,
                    request: WebResourceRequest,
                ): Boolean {
                    val url = request.url
                    val scheme = url.scheme?.lowercase()
                    if (scheme != "http" && scheme != "https") return true
                    val host = url.host?.lowercase() ?: return true
                    if (isAllowedFlaxiaHost(host)) return false
                    openExternalUrl(url.toString())
                    return true
                }

                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    super.onPageStarted(view, url, favicon)
                    progress = 0
                    pageLoaded = false
                    webError = null
                    if (!url.isNullOrBlank()) currentUrl = url
                    canGoBack = view?.canGoBack() == true
                    // Rotate the native bridge token per page load so leaked/stale page tokens
                    // cannot invoke the bridge after navigation.
                    bridgeToken.set(newBridgeToken())
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    progress = 100
                    pageLoaded = true
                    if (!url.isNullOrBlank()) currentUrl = url
                    canGoBack = view?.canGoBack() == true
                    if (webError == null) {
                        if (isSwf) {
                            view?.evaluateJavascript(SWF_VIEWPORT_FIX_JS, null)
                        } else {
                            view?.evaluateJavascript(SANDBOX_FOCUS_JS, null)
                            val token = bridgeToken.get() ?: newBridgeToken().also { bridgeToken.set(it) }
                            view?.evaluateJavascript(buildGameBridgeJs(token), null)
                        }
                    }
                }

                override fun doUpdateVisitedHistory(
                    view: WebView?,
                    url: String?,
                    isReload: Boolean,
                ) {
                    super.doUpdateVisitedHistory(view, url, isReload)
                    if (!url.isNullOrBlank()) currentUrl = url
                    canGoBack = view?.canGoBack() == true
                }

                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: WebResourceError?,
                ) {
                    super.onReceivedError(view, request, error)
                    if (request?.isForMainFrame == true) {
                        progress = 100
                        pageLoaded = false
                        webError = gameErrorMessage
                    }
                }

                override fun onReceivedHttpError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    errorResponse: WebResourceResponse?,
                ) {
                    super.onReceivedHttpError(view, request, errorResponse)
                    val statusCode = errorResponse?.statusCode ?: 0
                    if (request?.isForMainFrame == true && statusCode >= 400) {
                        progress = 100
                        pageLoaded = false
                        webError = String.format(java.util.Locale.ROOT, httpErrorFormat, statusCode)
                    }
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    super.onProgressChanged(view, newProgress)
                    progress = newProgress.coerceIn(0, 100)
                }

                override fun onShowCustomView(
                    view: View?,
                    callback: WebChromeClient.CustomViewCallback?,
                ) {
                    if (view == null || callback == null) return
                    onShowCustomView(view, callback)
                }

                override fun onHideCustomView() {
                    onHideCustomView()
                }
            }
            // Sandbox/SWF pages never use app cookies. Clear the shared WebView cookie jar
            // before loading and stop accepting cookies while the player is active unless the
            // Crowd background service is relying on the process-wide cookie jar. Never log
            // cookie values.
            clearWebViewCookieJarAndSession()
            if (!crowdBackgroundEnabled) {
                cookieManager.setAcceptCookie(false)
                cookiesAcceptanceOverridden.set(true)
            }
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)
            webViewRef.set(this)
            loadUrl(playerUrl)
        }
    }

    val reloadPlayer: () -> Unit = {
        webError = null
        progress = 0
        pageLoaded = false
        webView.reload()
    }

    LaunchedEffect(reloadSignal) {
        if (reloadSignal > 0) {
            reloadPlayer()
        }
    }

    DisposableEffect(lifecycleOwner, webView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> webView.onPause()
                Lifecycle.Event.ON_RESUME, Lifecycle.Event.ON_START -> webView.onResume()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    DisposableEffect(webView) {
        onDispose {
            disposed.set(true)
            bridgeToken.set(null)
            session.dispose()
            webViewRef.set(null)
            webView.setOnLongClickListener(null)
            webView.removeJavascriptInterface(GAME_BRIDGE_NAME)
            webView.stopLoading()
            webView.webViewClient = WebViewClient()
            webView.webChromeClient = WebChromeClient()
            webView.loadUrl("about:blank")
            webView.destroy()
            clearWebViewCookieJarAndSession()
            if (cookiesAcceptanceOverridden.compareAndSet(true, false)) {
                CookieManager.getInstance().setAcceptCookie(previousAcceptCookie.get())
            }
            if (serviceWorkerClientAcquired.compareAndSet(true, false)) {
                releaseGameLoaderServiceWorkerClient()
            }
        }
    }

    BackHandler(enabled = webBackEnabled && canGoBack) {
        webView.goBack()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        key(webView) {
            AndroidView(
                factory = { webView },
                update = { view ->
                    view.setBackgroundColor(backgroundColorArgb)
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (!pageLoaded && webError == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(32.dp),
                    strokeWidth = 3.dp,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.size(14.dp))
                Text(
                    text = stringResource(R.string.arcade_loading_game),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (webError != null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = webError ?: gameErrorMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(20.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(
                        onClick = reloadPlayer,
                        shape = FlaxiaPillShape,
                    ) {
                        Text(stringResource(R.string.action_retry))
                    }
                    OutlinedButton(
                        onClick = { openExternalUrl(currentUrl.ifBlank { playerUrl }) },
                        shape = FlaxiaPillShape,
                    ) {
                        Text(stringResource(R.string.arcade_open_browser))
                    }
                }
            }
        }
        if (progress in 0 until 100 && webError == null) {
            LinearProgressIndicator(
                progress = { progress / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .align(Alignment.TopCenter),
                color = MaterialTheme.colorScheme.primary,
                trackColor = Color.Transparent,
            )
        }
        val currentComposeText = composeText
        if (currentComposeText != null) {
            ComposePostDialog(
                text = currentComposeText,
                submitting = composeSubmitting,
                error = composeError,
                onTextChange = {
                    composeText = it
                    composeError = null
                },
                onSubmit = { submitComposePost() },
                onDismiss = {
                    if (!composeSubmitting) {
                        composeText = null
                        composeError = null
                    }
                },
            )
        }
    }
}

@Composable
private fun VersionHistoryDialog(
    versions: List<GameVersion>,
    selectedVersionId: String?,
    onSelectLatest: () -> Unit,
    onSelectVersion: (GameVersion) -> Unit,
    onDismiss: () -> Unit,
) {
    val dialogConfiguration = LocalConfiguration.current
    val dialogTextMaxHeight = dialogConfiguration.screenHeightDp.dp *
        if (dialogConfiguration.orientation == Configuration.ORIENTATION_LANDSCAPE) 0.52f else 0.68f

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.widthIn(max = 560.dp),
        title = {
            Text(
                text = stringResource(R.string.arcade_versions_title),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = dialogTextMaxHeight)
                    .verticalScroll(rememberScrollState()),
            ) {
                VersionRow(
                    title = stringResource(R.string.arcade_versions_latest),
                    changelog = null,
                    createdAt = null,
                    selected = selectedVersionId == null,
                    onClick = onSelectLatest,
                )
                versions.forEach { version ->
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    val createdAt = remember(version.createdAt) {
                        TimeFormat.relative(version.createdAt).takeIf { it.isNotBlank() }
                    }
                    VersionRow(
                        title = stringResource(R.string.arcade_version_number, version.versionNumber),
                        changelog = version.changelog?.trim()?.takeIf { it.isNotEmpty() },
                        createdAt = createdAt,
                        selected = selectedVersionId == version.id,
                        onClick = { onSelectVersion(version) },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.arcade_versions_close))
            }
        },
        shape = FlaxiaDialogShape,
        containerColor = MaterialTheme.colorScheme.surface,
    )
}

@Composable
private fun VersionRow(
    title: String,
    changelog: String?,
    createdAt: String?,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                shape = FlaxiaInputShape,
            )
            .clickable(onClick = onClick, role = Role.Button)
            .padding(horizontal = 8.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier.weight(1f),
            )
            if (selected) {
                Text(
                    text = stringResource(R.string.arcade_versions_current),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
        if (!changelog.isNullOrBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = changelog,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (!createdAt.isNullOrBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = createdAt,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ComposePostDialog(
    text: String,
    submitting: Boolean,
    error: String?,
    onTextChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onDismiss: () -> Unit,
) {
    val canSubmit = PostText.isValid(text) && !submitting
    val dialogConfiguration = LocalConfiguration.current
    val dialogTextMaxHeight = dialogConfiguration.screenHeightDp.dp *
        if (dialogConfiguration.orientation == Configuration.ORIENTATION_LANDSCAPE) 0.52f else 0.68f

    AlertDialog(
        onDismissRequest = { if (!submitting) onDismiss() },
        modifier = Modifier.widthIn(max = 560.dp),
        title = {
            Text(
                text = stringResource(R.string.arcade_compose_title),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = dialogTextMaxHeight)
                    .verticalScroll(rememberScrollState()),
            ) {
                OutlinedTextField(
                    value = text,
                    onValueChange = onTextChange,
                    modifier = Modifier.fillMaxWidth(),
                    shape = FlaxiaInputShape,
                    placeholder = { Text(stringResource(R.string.arcade_compose_hint)) },
                    isError = text.length > PostText.MAX_LENGTH,
                    maxLines = 8,
                    enabled = !submitting,
                )
                Spacer(Modifier.height(6.dp))
                CounterText(count = text.length, max = PostText.MAX_LENGTH)
                if (error != null) {
                    Spacer(Modifier.height(6.dp))
                    InlineError(message = error)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onSubmit,
                enabled = canSubmit,
                shape = FlaxiaPillShape,
            ) {
                if (submitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    Text(stringResource(R.string.arcade_compose_submit))
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !submitting,
            ) {
                Text(stringResource(R.string.arcade_compose_cancel))
            }
        },
        shape = FlaxiaDialogShape,
        containerColor = MaterialTheme.colorScheme.surface,
    )
}

@Composable
private fun PostLoadingState() {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(32.dp),
            strokeWidth = 3.dp,
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.size(14.dp))
        Text(
            text = stringResource(R.string.arcade_loading_post),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun PostLoadErrorState(
    detail: String?,
    browserOpenFailed: Boolean,
    onRetry: () -> Unit,
    onOpenBrowser: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = stringResource(R.string.arcade_post_load_error),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.error,
            textAlign = TextAlign.Center,
        )
        if (!detail.isNullOrBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = detail,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(
                onClick = onRetry,
                shape = FlaxiaPillShape,
            ) {
                Text(stringResource(R.string.action_retry))
            }
            OutlinedButton(
                onClick = onOpenBrowser,
                shape = FlaxiaPillShape,
            ) {
                Text(stringResource(R.string.arcade_open_browser))
            }
        }
        if (browserOpenFailed) {
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.arcade_open_failed),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
            )
        }
    }
}

private fun clearWebViewCookieJarAndSession() {
    // Never log cookie values. Sandbox/SWF pages must never see app or Crowd cookies. The
    // WebView cookie jar is process-wide and shared with the Crowd consent sheet and background
    // WebView, so expire session for both proxied origins and remove all cookies on load/dispose.
    val cookieManager = CookieManager.getInstance()
    val sandboxOrigin = "https://sandbox.flaxia.app/"
    cookieManager.setCookie(
        WEBVIEW_ORIGIN_URL,
        "session=; Max-Age=0; Path=/; Secure; HttpOnly",
    )
    cookieManager.setCookie(
        WEBVIEW_ORIGIN_URL,
        "session=; Max-Age=0; Path=/; Domain=flaxia.app; Secure; HttpOnly",
    )
    cookieManager.setCookie(
        sandboxOrigin,
        "session=; Max-Age=0; Path=/; Secure; HttpOnly",
    )
    cookieManager.setCookie(
        sandboxOrigin,
        "session=; Max-Age=0; Path=/; Domain=flaxia.app; Secure; HttpOnly",
    )
    cookieManager.removeAllCookies { _ -> cookieManager.flush() }
    cookieManager.flush()
}

private fun isAllowedFlaxiaHost(host: String): Boolean =
    host == ALLOWED_HOST_ROOT ||
        host == ALLOWED_HOST_SANDBOX ||
        host.endsWith(ALLOWED_HOST_SUFFIX)

private fun openInSystemBrowser(context: Context, url: String): Boolean {
    val uri = Uri.parse(url)
    val scheme = uri.scheme?.lowercase()
    if (scheme != "http" && scheme != "https") return false
    return try {
        context.startActivity(Intent(Intent.ACTION_VIEW, uri))
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: Exception) {
        false
    }
}
