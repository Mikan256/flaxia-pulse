package io.github.mikan256.flaxiapulse.ui.crowd

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.mikan256.flaxiapulse.R
import io.github.mikan256.flaxiapulse.crowd.CrowdBackgroundController
import io.github.mikan256.flaxiapulse.data.auth.AuthState
import io.github.mikan256.flaxiapulse.data.auth.CookieStore
import io.github.mikan256.flaxiapulse.data.repository.AuthRepository
import io.github.mikan256.flaxiapulse.ui.components.FlaxiaPillShape
import io.github.mikan256.flaxiapulse.ui.settings.SettingsDivider
import io.github.mikan256.flaxiapulse.ui.settings.SettingsIconBadge
import io.github.mikan256.flaxiapulse.ui.settings.SettingsSection
import io.github.mikan256.flaxiapulse.ui.settings.SettingsStatusLine
import io.github.mikan256.flaxiapulse.ui.settings.SettingsStatusTone
import io.github.mikan256.flaxiapulse.ui.settings.SettingsToggleRow
import java.util.Locale
import kotlin.coroutines.resume
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine

private const val CROWD_SETTINGS_URL = "https://flaxia.app/settings?category=crowd"
private const val ALLOWED_HOST_ROOT = "flaxia.app"
private const val ALLOWED_HOST_SUFFIX = ".flaxia.app"

private const val CROWD_CONSENT_PROBE_JS =
    "(function(){try{var n=document.querySelectorAll('.settings-switch'),e=null,i,x,t;" +
        "for(i=0;i<n.length;i++){x=n[i];if(x.type!=='checkbox')continue;" +
        "t=x.closest('label')||x.parentElement;" +
        "if(t&&/crowd/i.test(t.textContent||'')){e=x;break;}}" +
        "if(!e){for(i=0;i<n.length;i++){x=n[i];if(x.type!=='checkbox')continue;" +
        "var r=x.getBoundingClientRect();" +
        "if(x.offsetParent!==null&&r.width>0&&r.height>0){e=x;break;}}}" +
        "return e?(e.checked?'granted':'ready'):'none';}catch(_){return 'none';}})()"

@Composable
fun CrowdSettingsSection(
    authRepository: AuthRepository,
    cookieStore: CookieStore,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val authState by authRepository.authState.collectAsStateWithLifecycle()
    val isLoggedIn = authState is AuthState.LoggedIn

    var backgroundEnabled by remember {
        mutableStateOf(CrowdBackgroundController.isEnabled(context))
    }
    var consentConfirmed by remember {
        mutableStateOf(CrowdBackgroundController.isConsentConfirmed(context))
    }
    var showConsentSheet by remember { mutableStateOf(false) }
    var pendingEnable by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                backgroundEnabled = CrowdBackgroundController.isEnabled(context)
                consentConfirmed = CrowdBackgroundController.isConsentConfirmed(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val enabledMessage = stringResource(R.string.crowd_enabled_message)
    val disabledMessage = stringResource(R.string.crowd_disabled_message)
    val enableFailedMessage = stringResource(R.string.crowd_enable_failed)
    val backgroundTitle = stringResource(R.string.crowd_background_title)

    val onToggle: (Boolean) -> Unit = { checked ->
        if (!isLoggedIn) {
            // Switch is disabled while logged out; ignore stray callbacks.
        } else if (checked) {
            if (!CrowdBackgroundController.isConsentConfirmed(context)) {
                pendingEnable = true
                showConsentSheet = true
            } else {
                val success = CrowdBackgroundController.setEnabled(context, true)
                backgroundEnabled = success
                message = if (success) enabledMessage else enableFailedMessage
            }
        } else {
            CrowdBackgroundController.setEnabled(context, false)
            backgroundEnabled = false
            message = disabledMessage
        }
    }

    Box(modifier = modifier.fillMaxWidth()) {
        SettingsSection(
            title = stringResource(R.string.crowd_section_title),
            description = stringResource(R.string.crowd_section_description),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SettingsIconBadge(icon = Icons.Default.Share)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.crowd_join_title),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.size(4.dp))
                        Text(
                            text = stringResource(R.string.crowd_join_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                SettingsDivider()
                SettingsToggleRow(
                    title = backgroundTitle,
                    checked = backgroundEnabled,
                    onCheckedChange = onToggle,
                    enabled = isLoggedIn,
                    leadingIcon = Icons.Default.PlayArrow,
                    supportingContent = {
                        if (!isLoggedIn) {
                            Spacer(Modifier.size(4.dp))
                            Text(
                                text = stringResource(R.string.crowd_login_required),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else if (backgroundEnabled) {
                            Spacer(Modifier.size(6.dp))
                            SettingsStatusLine(
                                text = stringResource(R.string.crowd_status_running),
                                tone = SettingsStatusTone.POSITIVE,
                            )
                        } else if (consentConfirmed) {
                            Spacer(Modifier.size(4.dp))
                            Text(
                                text = stringResource(R.string.crowd_review_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            TextButton(
                                onClick = {
                                    pendingEnable = false
                                    showConsentSheet = true
                                },
                                contentPadding = PaddingValues(horizontal = 0.dp, vertical = 0.dp),
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text(stringResource(R.string.crowd_review_settings))
                            }
                        }
                        message?.let { text ->
                            Spacer(Modifier.size(4.dp))
                            Text(
                                text = text,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                )
            }
        }

        if (showConsentSheet) {
            CrowdConsentSheet(
                cookieStore = cookieStore,
                pendingEnable = pendingEnable,
                onDismiss = {
                    showConsentSheet = false
                    pendingEnable = false
                },
                onConsentChanged = { confirmed ->
                    consentConfirmed = confirmed
                },
                onEnableAfterConsent = {
                    pendingEnable = false
                    showConsentSheet = false
                    val success = CrowdBackgroundController.setEnabled(context, true)
                    backgroundEnabled = success
                    message = if (success) enabledMessage else enableFailedMessage
                },
            )
        }
    }
}

@Composable
private fun CrowdConsentSheet(
    cookieStore: CookieStore,
    pendingEnable: Boolean,
    onDismiss: () -> Unit,
    onConsentChanged: (Boolean) -> Unit,
    onEnableAfterConsent: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        CrowdConsentSheetContent(
            cookieStore = cookieStore,
            pendingEnable = pendingEnable,
            onDismiss = onDismiss,
            onConsentChanged = onConsentChanged,
            onEnableAfterConsent = onEnableAfterConsent,
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun CrowdConsentSheetContent(
    cookieStore: CookieStore,
    pendingEnable: Boolean,
    onDismiss: () -> Unit,
    onConsentChanged: (Boolean) -> Unit,
    onEnableAfterConsent: () -> Unit,
) {
    val context = LocalContext.current
    val rootView = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var progress by remember { mutableStateOf(0) }
    var pageLoaded by remember { mutableStateOf(false) }
    var webError by remember { mutableStateOf<String?>(null) }
    var currentUrl by remember { mutableStateOf(CROWD_SETTINGS_URL) }
    var consentGranted by remember { mutableStateOf(false) }

    val loadErrorMessage = stringResource(R.string.crowd_load_error)
    val httpErrorFormat = stringResource(R.string.crowd_http_error)

    DisposableEffect(rootView) {
        val previousKeepScreenOn = rootView.keepScreenOn
        rootView.keepScreenOn = true
        onDispose { rootView.keepScreenOn = previousKeepScreenOn }
    }

    val webView = remember {
        WebView(context).apply {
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
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: WebView,
                    request: WebResourceRequest,
                ): Boolean {
                    val url = request.url
                    val scheme = url.scheme?.lowercase()
                    if (scheme != "http" && scheme != "https") return true
                    val host = url.host?.lowercase() ?: return true
                    if (isAllowedFlaxiaHost(host)) return false
                    openInSystemBrowser(context, url.toString())
                    return true
                }

                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    super.onPageStarted(view, url, favicon)
                    progress = 0
                    pageLoaded = false
                    webError = null
                    if (!url.isNullOrBlank()) currentUrl = url
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    progress = 100
                    pageLoaded = true
                    if (!url.isNullOrBlank()) currentUrl = url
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
                        webError = loadErrorMessage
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
                        webError = String.format(Locale.ROOT, httpErrorFormat, statusCode)
                    }
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    super.onProgressChanged(view, newProgress)
                    progress = newProgress.coerceIn(0, 100)
                }
            }
            // Sync the app session cookie into the WebView before loading the
            // login-protected official Crowd settings page. Never log the value.
            val cookieManager = CookieManager.getInstance()
            cookieManager.setAcceptCookie(true)
            cookieStore.sessionCookieValue()?.let { sessionValue ->
                cookieManager.setCookie(
                    "https://flaxia.app",
                    "session=$sessionValue; Path=/; Domain=flaxia.app; Secure; HttpOnly",
                )
            }
            cookieManager.flush()
            loadUrl(CROWD_SETTINGS_URL)
        }
    }

    val reloadPage: () -> Unit = {
        webError = null
        progress = 0
        pageLoaded = false
        webView.loadUrl(CROWD_SETTINGS_URL)
    }

    LaunchedEffect(pageLoaded, webView) {
        if (!pageLoaded) return@LaunchedEffect
        while (true) {
            val state = probeConsentState(webView)
            when (state) {
                "granted" -> {
                    if (!consentGranted) {
                        consentGranted = true
                        CrowdBackgroundController.setConsentConfirmed(context, true)
                        onConsentChanged(true)
                    }
                    if (pendingEnable) {
                        onEnableAfterConsent()
                        return@LaunchedEffect
                    }
                }
                "ready" -> {
                    if (consentGranted || CrowdBackgroundController.isConsentConfirmed(context)) {
                        consentGranted = false
                        CrowdBackgroundController.setConsentConfirmed(context, false)
                        onConsentChanged(false)
                    }
                }
                else -> Unit
            }
            delay(1000L)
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
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    DisposableEffect(webView) {
        onDispose {
            webView.stopLoading()
            webView.webViewClient = WebViewClient()
            webView.webChromeClient = WebChromeClient()
            webView.loadUrl("about:blank")
            webView.destroy()
            // Remove the app session cookie from the shared WebView cookie jar
            // so it is not left behind after the consent flow finishes.
            val cookieManager = CookieManager.getInstance()
            cookieManager.setCookie(
                "https://flaxia.app",
                "session=; Max-Age=0; Path=/; Domain=flaxia.app; Secure; HttpOnly",
            )
            cookieManager.flush()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.4f)),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 16.dp),
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 8.dp, top = 10.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.crowd_consent_sheet_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.crowd_close),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = stringResource(R.string.crowd_consent_disclosure),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.size(8.dp))
                        Text(
                            text = stringResource(R.string.crowd_consent_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (consentGranted) {
                    Text(
                        text = stringResource(R.string.crowd_consent_granted),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        AndroidView(
                            factory = { webView },
                            update = {},
                            modifier = Modifier.fillMaxSize(),
                        )
                        if (!pageLoaded && webError == null) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(MaterialTheme.colorScheme.surface),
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
                                    text = stringResource(R.string.crowd_loading),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        if (webError != null) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(MaterialTheme.colorScheme.surface)
                                    .padding(32.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Text(
                                    text = webError ?: loadErrorMessage,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.error,
                                    textAlign = TextAlign.Center,
                                )
                                Spacer(Modifier.height(20.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Button(
                                        onClick = reloadPage,
                                        shape = FlaxiaPillShape,
                                    ) {
                                        Text(stringResource(R.string.action_retry))
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            openInSystemBrowser(
                                                context,
                                                currentUrl.ifBlank { CROWD_SETTINGS_URL },
                                            )
                                        },
                                        shape = FlaxiaPillShape,
                                    ) {
                                        Text(stringResource(R.string.crowd_open_browser))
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
            }
        }
    }
}

private suspend fun probeConsentState(webView: WebView): String? =
    suspendCancellableCoroutine { continuation ->
        try {
            webView.evaluateJavascript(CROWD_CONSENT_PROBE_JS) { raw ->
                if (continuation.isActive) {
                    val state = raw?.trim()?.trim('"')
                    continuation.resume(state)
                }
            }
        } catch (_: Exception) {
            if (continuation.isActive) {
                continuation.resume(null)
            }
        }
    }

private fun isAllowedFlaxiaHost(host: String): Boolean =
    host == ALLOWED_HOST_ROOT || host.endsWith(ALLOWED_HOST_SUFFIX)

private fun openInSystemBrowser(context: Context, url: String) {
    val uri = Uri.parse(url)
    val scheme = uri.scheme?.lowercase()
    if (scheme != "http" && scheme != "https") return
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, uri))
    }
}
