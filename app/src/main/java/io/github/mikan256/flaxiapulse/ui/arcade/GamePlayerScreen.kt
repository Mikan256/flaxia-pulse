package io.github.mikan256.flaxiapulse.ui.arcade

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.view.View
import android.view.ViewGroup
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import io.github.mikan256.flaxiapulse.R

private const val PLAYER_BASE_URL = "https://sandbox.flaxia.app/game-loader/player"

// Chromium in this WebView reports a zero-height CSS viewport, which makes the
// loader's `#game { height: 65vh }` collapse to 0px and hides the game iframe.
// Fall back to the visualViewport height only when the computed height is 0.
private const val PLAYER_VIEWPORT_FIX_JS = """
(function () {
  function apply() {
    var game = document.getElementById('game');
    if (!game) return;
    var raw = (window.visualViewport && window.visualViewport.height) || window.innerHeight || 0;
    var target = Math.round(raw * 0.65);
    if (target <= 0) return;
    var fixed = game.dataset.flaxiaHeightFix === '1';
    if (fixed || game.getBoundingClientRect().height < 2) {
      game.dataset.flaxiaHeightFix = '1';
      game.style.height = target + 'px';
    }
  }
  apply();
  if (!window.__flaxiaHeightFixBound) {
    window.__flaxiaHeightFixBound = true;
    window.addEventListener('resize', apply);
    var timer = setInterval(apply, 250);
    setTimeout(function () { clearInterval(timer); }, 10000);
  }
})();
"""

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GamePlayerScreen(
    postId: String,
    onBack: () -> Unit,
    onOpenThread: (String) -> Unit,
) {
    val context = LocalContext.current
    val openFailedMessage = stringResource(R.string.arcade_open_failed)
    val gameErrorMessage = stringResource(R.string.arcade_game_error)
    var loading by remember(postId) { mutableStateOf(true) }
    var errorMessage by remember(postId) { mutableStateOf<String?>(null) }
    var canGoBack by remember(postId) { mutableStateOf(false) }
    var customView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember {
        mutableStateOf<WebChromeClient.CustomViewCallback?>(null)
    }

    val hideCustomView: () -> Unit = {
        val callback = customViewCallback
        customView = null
        customViewCallback = null
        callback?.onCustomViewHidden()
    }

    val playerUrl = remember(postId) {
        "$PLAYER_BASE_URL?post=${Uri.encode(postId)}"
    }

    val webView = remember(postId) {
        WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.databaseEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            settings.builtInZoomControls = false
            settings.displayZoomControls = false
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: WebView,
                    request: WebResourceRequest,
                ): Boolean {
                    val url = request.url
                    val host = url.host ?: return true
                    if (host == "sandbox.flaxia.app" ||
                        host == "flaxia.app" ||
                        host.endsWith(".flaxia.app")
                    ) {
                        return false
                    }
                    return try {
                        view.context.startActivity(Intent(Intent.ACTION_VIEW, url))
                        true
                    } catch (_: ActivityNotFoundException) {
                        errorMessage = openFailedMessage
                        true
                    }
                }

                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    super.onPageStarted(view, url, favicon)
                    loading = true
                    errorMessage = null
                    canGoBack = view?.canGoBack() == true
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    loading = false
                    canGoBack = view?.canGoBack() == true
                    view?.evaluateJavascript(PLAYER_VIEWPORT_FIX_JS, null)
                }

                override fun doUpdateVisitedHistory(
                    view: WebView?,
                    url: String?,
                    isReload: Boolean,
                ) {
                    super.doUpdateVisitedHistory(view, url, isReload)
                    canGoBack = view?.canGoBack() == true
                }

                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: WebResourceError?,
                ) {
                    super.onReceivedError(view, request, error)
                    if (request?.isForMainFrame == true) {
                        loading = false
                        errorMessage = gameErrorMessage
                    }
                }

                override fun onReceivedHttpError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    errorResponse: WebResourceResponse?,
                ) {
                    super.onReceivedHttpError(view, request, errorResponse)
                    if (request?.isForMainFrame == true &&
                        (errorResponse?.statusCode ?: 0) >= 400
                    ) {
                        loading = false
                        errorMessage = gameErrorMessage
                    }
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onShowCustomView(
                    view: View?,
                    callback: WebChromeClient.CustomViewCallback?,
                ) {
                    if (view == null || callback == null) return
                    if (customView != null) {
                        callback.onCustomViewHidden()
                        return
                    }
                    (view.parent as? ViewGroup)?.removeView(view)
                    customView = view
                    customViewCallback = callback
                }

                override fun onHideCustomView() {
                    hideCustomView()
                }
            }
            loadUrl(playerUrl)
        }
    }

    DisposableEffect(postId) {
        onDispose {
            webView.stopLoading()
            webView.loadUrl("about:blank")
            webView.destroy()
        }
    }

    BackHandler(enabled = canGoBack) {
        webView.goBack()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.arcade_game_title)) },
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
                            errorMessage = null
                            loading = true
                            webView.reload()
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
                key(postId) {
                    AndroidView(
                        factory = { webView },
                        update = {},
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                if (loading && errorMessage == null) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        CircularProgressIndicator()
                        Spacer(Modifier.size(12.dp))
                        Text(
                            text = stringResource(R.string.arcade_loading_game),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (errorMessage != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = errorMessage ?: stringResource(R.string.arcade_game_error),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                        Spacer(Modifier.size(12.dp))
                        Button(onClick = {
                            errorMessage = null
                            loading = true
                            webView.reload()
                        }) {
                            Text(stringResource(R.string.action_retry))
                        }
                    }
                }
            }
        }

        customView?.let { view ->
            BackHandler { hideCustomView() }
            key(view) {
                AndroidView(
                    factory = { view },
                    update = {},
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black),
                )
            }
        }
    }
}
