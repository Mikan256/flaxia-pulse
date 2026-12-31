package io.github.mikan256.flaxiapulse.ui.components

import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.widget.VideoView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.mikan256.flaxiapulse.FlaxiaPulseApp
import io.github.mikan256.flaxiapulse.R
import io.github.mikan256.flaxiapulse.data.api.MediaComment
import io.github.mikan256.flaxiapulse.util.MediaAnchorFormat
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

private const val VIDEO_COMMENT_WINDOW_MS = 2_000L
private const val MEDIA_POLL_INTERVAL_MS = 250L

/**
 * Inline video player backed by the platform [VideoView] (no extra dependencies).
 * Starts paused with a play overlay, polls playback position to show timed comments
 * fetched from the public media-comments API, and releases the player on dispose.
 */
@Composable
internal fun VideoEmbed(
    postId: String,
    attachmentKey: String,
    videoUrl: String,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val container = remember(context) {
        (context.applicationContext as FlaxiaPulseApp).container
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    var comments by remember(postId, attachmentKey) {
        mutableStateOf<List<MediaComment>>(emptyList())
    }
    LaunchedEffect(postId, attachmentKey) {
        if (postId.isBlank() || attachmentKey.isBlank()) return@LaunchedEffect
        try {
            comments = container.postRepository
                .getMediaComments(postId, attachmentKey)
                .comments
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            comments = emptyList()
        }
    }

    var videoView by remember { mutableStateOf<VideoView?>(null) }
    var isPrepared by remember(videoUrl) { mutableStateOf(false) }
    var isPlaying by remember(videoUrl) { mutableStateOf(false) }
    var isError by remember(videoUrl) { mutableStateOf(false) }
    var startWhenReady by remember(videoUrl) { mutableStateOf(false) }
    var positionMs by remember(videoUrl) { mutableStateOf(0L) }
    var durationMs by remember(videoUrl) { mutableStateOf(0L) }

    val playLabel = stringResource(R.string.video_play)
    val pauseLabel = stringResource(R.string.video_pause)
    val errorLabel = stringResource(R.string.video_play_error)
    val playbackLabel = when {
        isError -> errorLabel
        isPlaying -> pauseLabel
        else -> playLabel
    }

    val togglePlayback = toggle@{
        if (isError) return@toggle
        val view = videoView
        if (view == null || !isPrepared) {
            startWhenReady = true
            return@toggle
        }
        if (isPlaying) {
            runCatching { view.pause() }
            isPlaying = false
            return@toggle
        }
        val started = runCatching {
            if (durationMs > 0L && positionMs >= durationMs) {
                view.seekTo(0)
                positionMs = 0L
            }
            view.start()
        }.isSuccess
        if (started) {
            isPlaying = true
        } else {
            isError = true
        }
    }

    DisposableEffect(lifecycleOwner, videoUrl) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                videoView?.let { view ->
                    if (isPlaying) runCatching { view.pause() }
                }
                isPlaying = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            runCatching { videoView?.stopPlayback() }
            videoView = null
            isPlaying = false
        }
    }

    LaunchedEffect(isPlaying) {
        if (!isPlaying) return@LaunchedEffect
        while (isPlaying) {
            val view = videoView
            if (view != null) {
                positionMs = runCatching { view.currentPosition.toLong() }
                    .getOrDefault(positionMs)
                    .coerceAtLeast(0L)
                val duration = runCatching { view.duration.toLong() }
                    .getOrDefault(durationMs)
                if (duration > 0L) durationMs = duration
            }
            delay(MEDIA_POLL_INTERVAL_MS)
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(FlaxiaInputShape)
            .background(Color.Black),
    ) {
        if (!isError) {
            key(videoUrl) {
                AndroidView(
                    factory = { ctx ->
                        VideoView(ctx).apply {
                            val view = this
                            setOnPreparedListener { mp ->
                                isPrepared = true
                                isError = false
                                durationMs = mp.duration.coerceAtLeast(0).toLong()
                                if (startWhenReady) {
                                    startWhenReady = false
                                    val started = runCatching { view.start() }.isSuccess
                                    if (started) {
                                        isPlaying = true
                                    } else {
                                        isError = true
                                    }
                                }
                            }
                            setOnCompletionListener {
                                isPlaying = false
                                positionMs = durationMs
                            }
                            setOnErrorListener { _, _, _ ->
                                isError = true
                                isPlaying = false
                                true
                            }
                            setVideoURI(Uri.parse(videoUrl))
                            videoView = view
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                    update = { view -> videoView = view },
                    onRelease = { view ->
                        runCatching { view.stopPlayback() }
                        if (videoView === view) videoView = null
                    },
                )
            }
        }
        if (!isError) {
            VideoCommentsOverlay(
                comments = comments,
                positionMs = positionMs,
                visible = isPlaying,
                modifier = Modifier.matchParentSize(),
            )
            val progress = if (durationMs > 0L) {
                (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(3.dp),
                color = Color.White,
                trackColor = Color.White.copy(alpha = 0.25f),
            )
        }
        Box(
            modifier = Modifier
                .matchParentSize()
                .clickable(role = Role.Button, onClick = togglePlayback)
                .then(
                    if (isError) {
                        Modifier
                    } else {
                        Modifier.semantics { contentDescription = playbackLabel }
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            when {
                isError -> {
                    Surface(
                        shape = FlaxiaPillShape,
                        color = Color.Black.copy(alpha = 0.65f),
                    ) {
                        Text(
                            text = errorLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
                !isPrepared -> {
                    CircularProgressIndicator(
                        modifier = Modifier.size(28.dp),
                        strokeWidth = 2.5.dp,
                        color = Color.White,
                    )
                }
                !isPlaying -> {
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.55f),
                        modifier = Modifier.size(54.dp),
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
        }
    }
}

@Composable
private fun VideoCommentsOverlay(
    comments: List<MediaComment>,
    positionMs: Long,
    visible: Boolean,
    modifier: Modifier = Modifier,
) {
    if (!visible || comments.isEmpty()) return
    val active = remember(comments, positionMs) {
        comments
            .filter { comment ->
                comment.text.isNotBlank() &&
                    abs(comment.timeMs - positionMs) <= VIDEO_COMMENT_WINDOW_MS
            }
            .sortedBy { it.timeMs }
    }
    if (active.isEmpty()) return
    val top = active
        .filter { it.position.equals(MediaAnchorFormat.POSITION_TOP, ignoreCase = true) }
        .take(2)
    val bottom = active
        .filter { it.position.equals(MediaAnchorFormat.POSITION_BOTTOM, ignoreCase = true) }
        .take(2)
    val danmaku = active
        .filter {
            !it.position.equals(MediaAnchorFormat.POSITION_TOP, ignoreCase = true) &&
                !it.position.equals(MediaAnchorFormat.POSITION_BOTTOM, ignoreCase = true)
        }
        .take(3)
    Box(modifier = modifier) {
        if (top.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 8.dp, start = 10.dp, end = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                for (comment in top) VideoCommentChip(comment)
            }
        }
        if (danmaku.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 10.dp, end = 56.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                for (comment in danmaku) VideoCommentChip(comment)
            }
        }
        if (bottom.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 12.dp, start = 10.dp, end = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                for (comment in bottom) VideoCommentChip(comment)
            }
        }
    }
}

@Composable
private fun VideoCommentChip(comment: MediaComment) {
    val textColor = mediaAnchorColor(comment.color) ?: Color.White
    Surface(
        shape = FlaxiaPillShape,
        color = Color.Black.copy(alpha = 0.58f),
    ) {
        Text(
            text = comment.text,
            style = MaterialTheme.typography.labelSmall,
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

/**
 * Compact inline audio player backed by [MediaPlayer]. Never autoplays, and
 * releases the player when the composable leaves composition.
 */
@Composable
internal fun AudioEmbed(
    audioUrl: String,
    title: String,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var player by remember(audioUrl) { mutableStateOf<MediaPlayer?>(null) }
    var isPrepared by remember(audioUrl) { mutableStateOf(false) }
    var isPlaying by remember(audioUrl) { mutableStateOf(false) }
    var isError by remember(audioUrl) { mutableStateOf(false) }
    var startWhenReady by remember(audioUrl) { mutableStateOf(false) }
    var positionMs by remember(audioUrl) { mutableStateOf(0L) }
    var durationMs by remember(audioUrl) { mutableStateOf(0L) }

    val playLabel = stringResource(R.string.audio_play)
    val pauseLabel = stringResource(R.string.audio_pause)
    val errorLabel = stringResource(R.string.audio_play_error)
    val playbackLabel = when {
        isError -> errorLabel
        isPlaying -> pauseLabel
        else -> playLabel
    }
    val timeText = stringResource(
        R.string.media_time_progress,
        MediaAnchorFormat.formatMediaTime(positionMs),
        MediaAnchorFormat.formatMediaTime(durationMs),
    )

    DisposableEffect(audioUrl) {
        val mediaPlayer = MediaPlayer()
        player = mediaPlayer
        try {
            mediaPlayer.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            mediaPlayer.setDataSource(context, Uri.parse(audioUrl))
            mediaPlayer.setOnPreparedListener { mp ->
                isPrepared = true
                isError = false
                durationMs = mp.duration.coerceAtLeast(0).toLong()
                if (startWhenReady) {
                    startWhenReady = false
                    val started = runCatching { mp.start() }.isSuccess
                    if (started) {
                        isPlaying = true
                    } else {
                        isError = true
                    }
                }
            }
            mediaPlayer.setOnCompletionListener {
                isPlaying = false
                positionMs = durationMs
            }
            mediaPlayer.setOnErrorListener { _, _, _ ->
                isError = true
                isPlaying = false
                true
            }
            mediaPlayer.prepareAsync()
        } catch (_: Exception) {
            isError = true
        }
        onDispose {
            runCatching { mediaPlayer.stop() }
            runCatching { mediaPlayer.reset() }
            runCatching { mediaPlayer.release() }
        }
    }

    DisposableEffect(lifecycleOwner, audioUrl) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE && isPlaying) {
                runCatching { player?.pause() }
                isPlaying = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(isPlaying) {
        if (!isPlaying) return@LaunchedEffect
        while (isPlaying) {
            val mp = player
            if (mp != null) {
                positionMs = runCatching { mp.currentPosition.toLong() }
                    .getOrDefault(positionMs)
                    .coerceAtLeast(0L)
                val duration = runCatching { mp.duration.toLong() }
                    .getOrDefault(durationMs)
                if (duration > 0L) durationMs = duration
            }
            delay(MEDIA_POLL_INTERVAL_MS)
        }
    }

    val togglePlayback = toggle@{
        if (isError) return@toggle
        val mp = player
        if (mp == null || !isPrepared) {
            startWhenReady = true
            return@toggle
        }
        if (isPlaying) {
            runCatching { mp.pause() }
            isPlaying = false
            return@toggle
        }
        val replay = durationMs > 0L && positionMs >= durationMs
        if (replay) {
            runCatching { mp.seekTo(0) }
            positionMs = 0L
        }
        val started = runCatching { mp.start() }.isSuccess
        if (started) {
            isPlaying = true
        } else {
            isError = true
        }
    }

    val progress = if (durationMs > 0L) {
        (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val buttonTint = if (isError) {
        MaterialTheme.colorScheme.onSurfaceVariant
    } else {
        MaterialTheme.colorScheme.onPrimaryContainer
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = FlaxiaInputShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    onClick = togglePlayback,
                    enabled = !isError,
                    shape = CircleShape,
                    color = if (isError) {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    },
                    modifier = Modifier.size(38.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        when {
                            !isPrepared && !isError -> CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            else -> Icon(
                                painter = painterResource(
                                    if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play,
                                ),
                                contentDescription = playbackLabel,
                                tint = buttonTint,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = timeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            if (isError) {
                Text(
                    text = errorLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            } else {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(FlaxiaPillShape),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                )
            }
        }
    }
}
