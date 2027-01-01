package io.github.mikan256.flaxiapulse.ui.components.video

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

/** A seek request consumed by the single [VideoEmbed] bound to this controller. */
internal data class VideoSeekRequest(
    val timeMs: Long,
    val autoplay: Boolean,
    val attachmentKey: String?,
    val sequence: Long,
)

/**
 * Small UI-state holder that lets a media-comment row in the thread panel seek the
 * video player even though the row and player are separate composables.
 */
internal class VideoSeekController {
    var seekRequest: VideoSeekRequest? by mutableStateOf(null)
        private set

    /** Last polled playback position, used by the composer's "use current time" action. */
    var positionMs: Long by mutableStateOf(0L)
        internal set

    private var nextSequence: Long = 0L

    fun seekTo(
        timeMs: Long,
        autoplay: Boolean = true,
        attachmentKey: String? = null,
    ) {
        seekRequest = VideoSeekRequest(
            timeMs = timeMs.coerceAtLeast(0L),
            autoplay = autoplay,
            attachmentKey = attachmentKey,
            sequence = ++nextSequence,
        )
    }
}

@Composable
internal fun rememberVideoSeekController(): VideoSeekController =
    remember { VideoSeekController() }
