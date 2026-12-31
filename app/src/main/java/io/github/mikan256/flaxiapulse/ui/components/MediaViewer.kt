package io.github.mikan256.flaxiapulse.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import io.github.mikan256.flaxiapulse.R
import kotlin.math.abs

private const val MIN_MEDIA_SCALE = 1f
private const val MAX_MEDIA_SCALE = 4f
private const val DOUBLE_TAP_SCALE = 2.5f

/**
 * Full-screen image viewer with horizontal paging and pinch/double-tap zoom.
 * Opened from [PostCard] when an image attachment is tapped.
 */
@Composable
internal fun MediaViewer(
    images: List<String>,
    initialIndex: Int,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (images.isEmpty()) return
    val pagerState = rememberPagerState(
        initialPage = initialIndex.coerceIn(0, images.lastIndex),
        pageCount = { images.size },
    )
    val closeLabel = stringResource(R.string.media_viewer_close)
    val pageCounter = stringResource(
        R.string.counter_format,
        pagerState.currentPage + 1,
        images.size,
    )
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
        ),
    ) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
                beyondViewportPageCount = 1,
            ) { page ->
                val url = images.getOrNull(page) ?: return@HorizontalPager
                ZoomableImage(
                    url = url,
                    contentDescription = stringResource(
                        R.string.content_image_with_position,
                        page + 1,
                        images.size,
                    ),
                    modifier = Modifier.fillMaxSize(),
                )
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(12.dp)
                    .background(Color.Black.copy(alpha = 0.5f), CircleShape),
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = closeLabel,
                    tint = Color.White,
                    modifier = Modifier.size(26.dp),
                )
            }
            if (images.size > 1) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 20.dp),
                    shape = FlaxiaPillShape,
                    color = Color.Black.copy(alpha = 0.6f),
                ) {
                    Text(
                        text = pageCounter,
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ZoomableImage(
    url: String,
    contentDescription: String,
    modifier: Modifier = Modifier,
) {
    var scale by remember(url) { mutableStateOf(MIN_MEDIA_SCALE) }
    var offset by remember(url) { mutableStateOf(Offset.Zero) }
    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(url) {
                detectTapGestures(
                    onDoubleTap = {
                        if (scale > 1.01f) {
                            scale = MIN_MEDIA_SCALE
                            offset = Offset.Zero
                        } else {
                            scale = DOUBLE_TAP_SCALE
                            offset = Offset.Zero
                        }
                    },
                )
            }
            .pointerInput(url) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var transforming = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val pressedCount = event.changes.count { it.pressed }
                        if (pressedCount == 0) break
                        val zoomChange = event.calculateZoom()
                        val panChange = event.calculatePan()
                        if (pressedCount > 1 || abs(zoomChange - 1f) > 0.001f) {
                            transforming = true
                        }
                        // At 1x a single-finger drag must stay unconsumed so the pager can swipe.
                        if (transforming || scale > 1.01f) {
                            val newScale = (scale * zoomChange).coerceIn(
                                MIN_MEDIA_SCALE,
                                MAX_MEDIA_SCALE,
                            )
                            val maxX = (size.width * (newScale - 1f) / 2f).coerceAtLeast(0f)
                            val maxY = (size.height * (newScale - 1f) / 2f).coerceAtLeast(0f)
                            val nextOffset = if (newScale <= 1.001f) {
                                Offset.Zero
                            } else {
                                val candidate = Offset(
                                    x = offset.x + panChange.x,
                                    y = offset.y + panChange.y,
                                )
                                Offset(
                                    x = candidate.x.coerceIn(-maxX, maxX),
                                    y = candidate.y.coerceIn(-maxY, maxY),
                                )
                            }
                            scale = newScale
                            offset = nextOffset
                            event.changes.forEach { it.consume() }
                        }
                    }
                    if (scale <= 1.01f) {
                        scale = MIN_MEDIA_SCALE
                        offset = Offset.Zero
                    }
                }
            }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = offset.x
                translationY = offset.y
            },
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(
            model = url,
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
        )
    }
}
