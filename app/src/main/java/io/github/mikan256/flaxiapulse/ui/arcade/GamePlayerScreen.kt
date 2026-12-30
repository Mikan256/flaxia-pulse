package io.github.mikan256.flaxiapulse.ui.arcade

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import io.github.mikan256.flaxiapulse.data.auth.AuthState
import io.github.mikan256.flaxiapulse.data.auth.CookieStore
import io.github.mikan256.flaxiapulse.data.repository.PostRepository
import io.github.mikan256.flaxiapulse.ui.components.FlaxiaPillShape
import java.io.ByteArrayInputStream
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import okhttp3.OkHttpClient
import okhttp3.Request

private const val SANDBOX_PLAYER_BASE_URL = "https://sandbox.flaxia.app/game-loader/player"
private const val SWF_PLAYER_BASE_URL = "https://flaxia.app/api/ogp-player/"
private const val THREAD_BASE_URL = "https://flaxia.app/thread/"
private const val WEB_ARCADE_BASE_URL = "https://flaxia.app/arcade/"
private const val WEBVIEW_ORIGIN_URL = "https://flaxia.app"
private const val MULTIPLAYER_BRIDGE_NAME = "FlaxiaAndroidMultiplayer"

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

// Sandbox games can request the official Flaxia multiplayer flow from inside their iframe
// with window.parent.postMessage({ type: 'MULTIPLAYER_CONNECT', gameId, roomId? }, '*'). Bridge
// that message to the Android side so the player can hand off to the official web Arcade page.
private const val MULTIPLAYER_BRIDGE_JS = """
(function () {
  if (window.__flaxiaAndroidMultiplayerBound) return;
  window.__flaxiaAndroidMultiplayerBound = true;
  window.addEventListener('message', function (ev) {
    try {
      var d = ev.data;
      if (d && typeof d === 'object' && d.type === 'MULTIPLAYER_CONNECT') {
        if (window.FlaxiaAndroidMultiplayer && window.FlaxiaAndroidMultiplayer.connect) {
          window.FlaxiaAndroidMultiplayer.connect(
            String(d.gameId || ''),
            d.roomId ? String(d.roomId) : ''
          );
        }
      }
    } catch (e) {}
  });
})();
"""

private class MultiplayerBridge(
    private val postToMain: (() -> Unit) -> Unit,
    private val onConnect: () -> Unit,
) {
    private val handled = AtomicBoolean(false)

    fun reset() {
        handled.set(false)
    }

    @JavascriptInterface
    fun connect(gameId: String?, roomId: String?) {
        if (!handled.compareAndSet(false, true)) return
        postToMain(onConnect)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GamePlayerScreen(
    postId: String,
    postRepository: PostRepository,
    onBack: () -> Unit,
    onOpenThread: (String) -> Unit,
) {
    val viewModel: GamePlayerViewModel = viewModel(
        factory = GamePlayerViewModel.factory(postRepository),
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val rootView = LocalView.current
    val container = (context.applicationContext as FlaxiaPulseApp).container
    val cookieStore = container.cookieStore
    val authState by container.authRepository.authState.collectAsStateWithLifecycle()
    val currentAuthState by rememberUpdatedState(authState)
    val threadUrl = remember(postId) { "$THREAD_BASE_URL${Uri.encode(postId)}" }

    var reloadSignal by remember(postId) { mutableStateOf(0) }
    var customView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember {
        mutableStateOf<WebChromeClient.CustomViewCallback?>(null)
    }
    var postBrowserOpenFailed by remember(postId) { mutableStateOf(false) }
    var webModeUrl by remember(postId) { mutableStateOf<String?>(null) }
    var showMultiplayerLoginDialog by remember(postId) { mutableStateOf(false) }
    var bridgeResetSignal by remember(postId) { mutableStateOf(0) }

    LaunchedEffect(postId) {
        viewModel.load(postId)
    }

    DisposableEffect(rootView) {
        val previousKeepScreenOn = rootView.keepScreenOn
        rootView.keepScreenOn = true
        onDispose {
            rootView.keepScreenOn = previousKeepScreenOn
        }
    }

    val post = uiState.post
    val isSwf = post?.swfKey?.trim()?.startsWith("swf/") == true
    val playerUrl = remember(postId, isSwf) {
        if (isSwf) {
            "$SWF_PLAYER_BASE_URL${Uri.encode(postId)}"
        } else {
            "$SANDBOX_PLAYER_BASE_URL?post=${Uri.encode(postId)}"
        }
    }

    val handleMultiplayerRequest: () -> Unit = {
        if (webModeUrl == null && !showMultiplayerLoginDialog) {
            val sessionReady = currentAuthState is AuthState.LoggedIn &&
                !cookieStore.sessionCookieValue().isNullOrBlank()
            if (sessionReady) {
                webModeUrl = "$WEB_ARCADE_BASE_URL${Uri.encode(postId)}"
            } else {
                showMultiplayerLoginDialog = true
            }
        }
    }

    val hideCustomView: () -> Unit = {
        val callback = customViewCallback
        customView = null
        customViewCallback = null
        callback?.onCustomViewHidden()
    }

    val showCustomView: (View, WebChromeClient.CustomViewCallback) -> Unit = { view, callback ->
        if (customView != null) {
            callback.onCustomViewHidden()
        } else {
            (view.parent as? ViewGroup)?.removeView(view)
            customView = view
            customViewCallback = callback
        }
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
                        IconButton(onClick = { onOpenThread(postId) }) {
                            Icon(
                                painter = painterResource(R.drawable.ic_reply),
                                contentDescription = stringResource(R.string.arcade_comments),
                            )
                        }
                        IconButton(onClick = {
                            if (post != null) {
                                reloadSignal++
                            } else if (!uiState.isLoading) {
                                postBrowserOpenFailed = false
                                viewModel.load(postId)
                            }
                        }) {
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
                when {
                    uiState.isLoading && post == null -> {
                        PostLoadingState()
                    }
                    post != null -> {
                        key(postId, playerUrl, webModeUrl) {
                            PlayerViewport(
                                playerUrl = webModeUrl ?: playerUrl,
                                isSwf = webModeUrl == null && isSwf,
                                isWebMode = webModeUrl != null,
                                cookieStore = cookieStore,
                                reloadSignal = reloadSignal,
                                bridgeResetSignal = bridgeResetSignal,
                                onMultiplayerRequested = handleMultiplayerRequest,
                                onShowCustomView = showCustomView,
                                onHideCustomView = hideCustomView,
                            )
                        }
                    }
                    else -> {
                        PostLoadErrorState(
                            detail = uiState.error,
                            browserOpenFailed = postBrowserOpenFailed,
                            onRetry = {
                                postBrowserOpenFailed = false
                                viewModel.load(postId)
                            },
                            onOpenBrowser = {
                                postBrowserOpenFailed = !openInSystemBrowser(context, threadUrl)
                            },
                        )
                    }
                }
                if (webModeUrl != null) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 10.dp),
                        shape = FlaxiaPillShape,
                        color = Color.Black.copy(alpha = 0.65f),
                        contentColor = Color.White,
                    ) {
                        Text(
                            text = stringResource(R.string.arcade_multiplayer_web_banner),
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }

        customView?.let { view ->
            BackHandler { hideCustomView() }
            key(view) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black),
                ) {
                    AndroidView(
                        factory = { view },
                        update = {},
                        modifier = Modifier.fillMaxSize(),
                    )
                    IconButton(
                        onClick = hideCustomView,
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

        if (showMultiplayerLoginDialog) {
            val dismissLoginDialog: () -> Unit = {
                showMultiplayerLoginDialog = false
                // Allow the sandbox bridge to request the handoff again after login/retry.
                bridgeResetSignal++
            }
            AlertDialog(
                onDismissRequest = dismissLoginDialog,
                title = { Text(stringResource(R.string.arcade_multiplayer_title)) },
                text = { Text(stringResource(R.string.arcade_multiplayer_login_required)) },
                confirmButton = {
                    TextButton(onClick = dismissLoginDialog) {
                        Text(stringResource(R.string.arcade_multiplayer_close))
                    }
                },
            )
        }
    }
}

// Lint's JavascriptInterface check cannot resolve the remembered local bridge instance here;
// MultiplayerBridge.connect is annotated with @JavascriptInterface.
@SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
@Composable
private fun PlayerViewport(
    playerUrl: String,
    isSwf: Boolean,
    isWebMode: Boolean,
    cookieStore: CookieStore,
    reloadSignal: Int,
    bridgeResetSignal: Int,
    onMultiplayerRequested: () -> Unit,
    onShowCustomView: (View, WebChromeClient.CustomViewCallback) -> Unit,
    onHideCustomView: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val backgroundColorArgb = MaterialTheme.colorScheme.background.toArgb()
    val openFailedMessage = stringResource(R.string.arcade_open_failed)
    val gameErrorMessage = stringResource(R.string.arcade_game_error)
    val httpErrorFormat = stringResource(R.string.arcade_http_error)

    var progress by remember(playerUrl) { mutableStateOf(0) }
    var pageLoaded by remember(playerUrl) { mutableStateOf(false) }
    var webError by remember(playerUrl) { mutableStateOf<String?>(null) }
    var canGoBack by remember(playerUrl) { mutableStateOf(false) }
    var currentUrl by remember(playerUrl) { mutableStateOf(playerUrl) }

    val currentOnMultiplayerRequested by rememberUpdatedState(onMultiplayerRequested)
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val multiplayerBridge: MultiplayerBridge = remember(playerUrl) {
        MultiplayerBridge(
            postToMain = { action -> mainHandler.post(Runnable { action() }) },
            onConnect = { currentOnMultiplayerRequested() },
        )
    }

    val openExternalUrl: (String) -> Unit = { url ->
        if (!openInSystemBrowser(context, url)) {
            webError = openFailedMessage
        }
    }

    val webView = remember(playerUrl) {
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
            if (!isSwf && !isWebMode) {
                addJavascriptInterface(multiplayerBridge, MULTIPLAYER_BRIDGE_NAME)
            }
            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(
                    view: WebView?,
                    request: WebResourceRequest?,
                ): WebResourceResponse? {
                    if (!isSwf || request == null || !request.isForMainFrame) return null
                    val url = request.url?.toString() ?: return null
                    if (!url.startsWith(SWF_PLAYER_BASE_URL)) return null
                    return fetchSwfPlayerPage(url)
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
                    // A new page load (including reload/refresh after login) is a fresh handoff
                    // opportunity; the JS bridge stays one-shot per page.
                    if (!isSwf && !isWebMode) multiplayerBridge.reset()
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    progress = 100
                    pageLoaded = true
                    if (!url.isNullOrBlank()) currentUrl = url
                    canGoBack = view?.canGoBack() == true
                    if (webError == null) {
                        when {
                            isWebMode -> Unit
                            isSwf -> view?.evaluateJavascript(SWF_VIEWPORT_FIX_JS, null)
                            else -> {
                                view?.evaluateJavascript(SANDBOX_FOCUS_JS, null)
                                view?.evaluateJavascript(MULTIPLAYER_BRIDGE_JS, null)
                            }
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
            if (isWebMode) {
                // Sync the app session cookie into the WebView before loading the official
                // Flaxia web Arcade page, which attaches the official MultiplayerManager.
                // Never log the cookie value.
                val cookieManager = CookieManager.getInstance()
                cookieManager.setAcceptCookie(true)
                cookieStore.sessionCookieValue()?.let { sessionValue ->
                    cookieManager.setCookie(
                        WEBVIEW_ORIGIN_URL,
                        "session=$sessionValue; Path=/; Domain=flaxia.app; Secure; HttpOnly",
                    )
                }
                cookieManager.flush()
            } else {
                // A previous web-mode handoff may have left the app session cookie in the shared
                // WebView cookie jar (e.g., process killed before dispose). Never let sandbox/SWF
                // pages receive it; clear it proactively before loading. Never log the value.
                val cookieManager = CookieManager.getInstance()
                cookieManager.setCookie(
                    WEBVIEW_ORIGIN_URL,
                    "session=; Max-Age=0; Path=/; Domain=flaxia.app; Secure; HttpOnly",
                )
                cookieManager.flush()
            }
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

    LaunchedEffect(bridgeResetSignal) {
        if (bridgeResetSignal > 0 && !isSwf && !isWebMode) {
            multiplayerBridge.reset()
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
            webView.setOnLongClickListener(null)
            webView.removeJavascriptInterface(MULTIPLAYER_BRIDGE_NAME)
            webView.stopLoading()
            webView.webViewClient = WebViewClient()
            webView.webChromeClient = WebChromeClient()
            webView.loadUrl("about:blank")
            webView.destroy()
            if (isWebMode) {
                // Remove the synced app session cookie from the shared WebView cookie jar
                // after the official multiplayer page closes.
                val cookieManager = CookieManager.getInstance()
                cookieManager.setCookie(
                    WEBVIEW_ORIGIN_URL,
                    "session=; Max-Age=0; Path=/; Domain=flaxia.app; Secure; HttpOnly",
                )
                cookieManager.flush()
            }
        }
    }

    BackHandler(enabled = canGoBack) {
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
    }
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
