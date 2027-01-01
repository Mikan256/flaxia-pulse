package io.github.mikan256.flaxiapulse.ui.components.video

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.mikan256.flaxiapulse.R
import kotlin.math.abs

internal data class VideoTimelineMarker(
    val timeMs: Long,
    val color: Color? = null,
)

/**
 * Video progress bar with comment-marker dots. The visual track is 4dp while the
 * touch target is 30dp; taps near a marker select the marker's exact time.
 */
@Composable
internal fun VideoTimelineBar(
    progress: Float,
    durationMs: Long,
    markers: List<VideoTimelineMarker>,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val density = LocalDensity.current
    val markerTouchSlopPx = remember(density) { with(density) { 18.dp.toPx() } }
    val currentOnSeek = rememberUpdatedState(onSeek)
    val timelineDescription = stringResource(R.string.video_timeline_seek_hint)

    val layoutMarkers = remember(markers, durationMs) {
        markers.mapNotNull { marker ->
            val fraction = VideoTimelineMath.markerFraction(marker.timeMs, durationMs)
                ?: return@mapNotNull null
            TimelineMarkerLayout(
                fraction = fraction,
                timeMs = marker.timeMs,
                color = marker.color,
            )
        }
            .distinctBy { it.timeMs }
            .sortedBy { it.fraction }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(30.dp)
            .semantics {
                contentDescription = timelineDescription
                progressBarRangeInfo = ProgressBarRangeInfo(
                    current = progress.coerceIn(0f, 1f),
                    range = 0f..1f,
                )
            }
            .pointerInput(enabled, durationMs, layoutMarkers, markerTouchSlopPx) {
                if (!enabled || durationMs <= 0L) return@pointerInput
                detectTapGestures(
                    onTap = { offset ->
                        val width = size.width.toFloat().coerceAtLeast(1f)
                        val x = offset.x.coerceIn(0f, width)
                        val nearest = layoutMarkers.minByOrNull { marker ->
                            abs(marker.fraction * width - x)
                        }
                        val targetTime = if (
                            nearest != null &&
                            abs(nearest.fraction * width - x) <= markerTouchSlopPx
                        ) {
                            nearest.timeMs
                        } else {
                            VideoTimelineMath.seekTimeAtFraction(x / width, durationMs)
                        }
                        if (targetTime != null) currentOnSeek.value(targetTime)
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(16.dp),
        ) {
            val width = size.width
            val centerY = size.height / 2f
            val trackHeight = 4.dp.toPx()
            val trackTop = centerY - trackHeight / 2f
            val safeProgress = progress.coerceIn(0f, 1f)
            val progressWidth = width * safeProgress
            val cornerRadius = CornerRadius(trackHeight / 2f, trackHeight / 2f)

            drawRoundRect(
                color = Color.White.copy(alpha = 0.25f),
                topLeft = Offset(0f, trackTop),
                size = Size(width, trackHeight),
                cornerRadius = cornerRadius,
            )
            if (progressWidth > 0f) {
                drawRoundRect(
                    color = Color.White,
                    topLeft = Offset(0f, trackTop),
                    size = Size(progressWidth, trackHeight),
                    cornerRadius = cornerRadius,
                )
            }

            val haloRadius = 5.dp.toPx()
            val dotRadius = 2.6.dp.toPx()
            layoutMarkers.forEach { marker ->
                val x = marker.fraction * width
                drawCircle(
                    color = Color.Black.copy(alpha = 0.55f),
                    radius = haloRadius,
                    center = Offset(x, centerY),
                )
                drawCircle(
                    color = marker.color ?: Color.White.copy(alpha = 0.92f),
                    radius = dotRadius,
                    center = Offset(x, centerY),
                )
            }

            val thumbRadius = 5.5.dp.toPx()
            drawCircle(
                color = Color.Black.copy(alpha = 0.35f),
                radius = thumbRadius + 1.5.dp.toPx(),
                center = Offset(progressWidth, centerY),
            )
            drawCircle(
                color = Color.White,
                radius = thumbRadius,
                center = Offset(progressWidth, centerY),
            )
        }
    }
}

private data class TimelineMarkerLayout(
    val fraction: Float,
    val timeMs: Long,
    val color: Color?,
)
