package io.github.mikan256.flaxiapulse.ui.components

import android.view.View
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil3.compose.AsyncImage
import io.github.mikan256.flaxiapulse.R
import io.github.mikan256.flaxiapulse.util.LinkEmbedRef

private val LinkEmbedCardShape = RoundedCornerShape(12.dp)
private val YouTubeRed = Color(0xFFEF4444)
private val LinkPreviewFallbackGradient = Brush.linearGradient(
    colors = listOf(
        Color(0x266366F1),
        Color(0x26A855F7),
        Color(0x26EC4899),
    ),
)

/**
 * 16:9 inline embed card. Shows the provider thumbnail with a play affordance
 * first and only mounts the provider WebView after activation, so embeds do
 * not consume resources or autoplay while scrolling the feed.
 */
@Composable
internal fun LinkEmbedPlayer(
    embed: LinkEmbedRef,
    modifier: Modifier = Modifier,
    thumbnailUrl: String? = null,
    shape: Shape = LinkEmbedCardShape,
) {
    var activated by remember(embed.embedUrl) { mutableStateOf(false) }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(shape)
            .background(Color.Black),
    ) {
        if (activated) {
            LinkEmbedWebView(
                embed = embed,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            LinkEmbedGate(
                thumbnailUrl = thumbnailUrl,
                providerName = embed.provider.providerName,
                onActivate = { activated = true },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun LinkEmbedGate(
    thumbnailUrl: String?,
    providerName: String,
    onActivate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val thumbnailDescription = stringResource(R.string.link_embed_thumbnail, providerName)
    val playLabel = stringResource(R.string.link_embed_play, providerName)
    Box(
        modifier = modifier.clickable(
            role = Role.Button,
            onClickLabel = playLabel,
            onClick = onActivate,
        ),
    ) {
        LinkPreviewFallbackArtwork(modifier = Modifier.matchParentSize())
        if (!thumbnailUrl.isNullOrBlank()) {
            AsyncImage(
                model = thumbnailUrl,
                contentDescription = thumbnailDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
        }
        Surface(
            shape = CircleShape,
            color = YouTubeRed.copy(alpha = 0.92f),
            shadowElevation = 12.dp,
            modifier = Modifier
                .align(Alignment.Center)
                .size(56.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painter = painterResource(R.drawable.ic_play),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(28.dp),
                )
            }
        }
    }
}

/**
 * Gradient + globe placeholder matching the upstream link-preview image
 * fallback (ratio-4 banner). Decorative: callers provide the textual label.
 */
@Composable
internal fun LinkPreviewFallbackArtwork(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clearAndSetSemantics { }
            .background(MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(LinkPreviewFallbackGradient),
        )
        Text(
            text = "\uD83C\uDF10",
            fontSize = 32.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.align(Alignment.Center),
        )
    }
}

@Composable
private fun LinkEmbedWebView(
    embed: LinkEmbedRef,
    modifier: Modifier = Modifier,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    var webView by remember { mutableStateOf<WebView?>(null) }
    var loading by remember(embed.embedUrl) { mutableStateOf(true) }
    var failed by remember(embed.embedUrl) { mutableStateOf(false) }
    val errorLabel = stringResource(R.string.link_embed_error)
    val retryLabel = stringResource(R.string.link_embed_retry)

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            val view = webView ?: return@LifecycleEventObserver
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> view.onPause()
                Lifecycle.Event.ON_RESUME, Lifecycle.Event.ON_START -> view.onResume()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Box(modifier = modifier) {
        AndroidView(
            factory = { context ->
                WebView(context).apply {
                    setBackgroundColor(android.graphics.Color.BLACK)
                    overScrollMode = View.OVER_SCROLL_NEVER
                    isVerticalScrollBarEnabled = false
                    isHorizontalScrollBarEnabled = false
                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        mediaPlaybackRequiresUserGesture = true
                        allowFileAccess = false
                        allowContentAccess = false
                        setSupportMultipleWindows(false)
                        javaScriptCanOpenWindowsAutomatically = false
                    }
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView?, url: String?) {
                            loading = false
                        }

                        override fun onReceivedError(
                            view: WebView?,
                            request: WebResourceRequest?,
                            error: WebResourceError?,
                        ) {
                            if (request?.isForMainFrame == true) {
                                failed = true
                                loading = false
                            }
                        }
                    }
                    loadUrl(embed.embedUrl)
                }.also { webView = it }
            },
            modifier = Modifier.fillMaxSize(),
        )

        if (loading && !failed) {
            CircularProgressIndicator(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(30.dp),
                strokeWidth = 2.5.dp,
                color = Color.White,
            )
        }

        if (failed) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = errorLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                )
                Surface(
                    onClick = {
                        failed = false
                        loading = true
                        webView?.loadUrl(embed.embedUrl)
                    },
                    shape = FlaxiaPillShape,
                    color = Color.White.copy(alpha = 0.18f),
                ) {
                    Text(
                        text = retryLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    )
                }
            }
        }
    }

    DisposableEffect(embed.embedUrl) {
        onDispose {
            webView?.let { view ->
                runCatching { view.stopLoading() }
                runCatching { view.loadUrl("about:blank") }
                runCatching { view.removeAllViews() }
                runCatching { view.destroy() }
            }
            webView = null
        }
    }
}
