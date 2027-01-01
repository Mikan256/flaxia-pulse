package io.github.mikan256.flaxiapulse.ui.components.video

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.mikan256.flaxiapulse.R
import io.github.mikan256.flaxiapulse.util.MediaAnchorFormat

/**
 * Upstream-style `▶ m:ss` anchor chip. Unlike the read-only card badge, this chip
 * is a button and is reused by video overlays and the media-comment list.
 */
@Composable
internal fun VideoTimestampChip(
    timeMs: Long,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    positionLabel: String? = null,
    color: String? = null,
    inverted: Boolean = false,
    compact: Boolean = false,
) {
    val timeText = remember(timeMs) { MediaAnchorFormat.formatMediaTime(timeMs) }
    val jumpLabel = stringResource(R.string.video_comment_jump_to_time, timeText)
    val accentColor = videoAnchorColor(color)
    val containerColor = if (inverted) {
        Color.Black.copy(alpha = 0.62f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val contentColor = if (inverted) Color.White else MaterialTheme.colorScheme.onSurface
    val secondaryColor = if (inverted) {
        Color.White.copy(alpha = 0.78f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val borderColor = if (inverted) {
        Color.White.copy(alpha = 0.24f)
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (compact) 6.dp else 8.dp,
                vertical = if (compact) 2.dp else 3.dp,
            ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "▶",
                style = MaterialTheme.typography.labelSmall,
                color = if (inverted) Color.White else MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = timeText,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                color = contentColor,
                modifier = Modifier.semantics { contentDescription = jumpLabel },
            )
            if (!positionLabel.isNullOrBlank()) {
                Spacer(Modifier.width(4.dp))
                Text(
                    text = positionLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = secondaryColor,
                    maxLines = 1,
                )
            }
            if (accentColor != null) {
                Spacer(Modifier.width(5.dp))
                androidx.compose.foundation.layout.Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(accentColor)
                        .border(
                            width = 1.dp,
                            color = borderColor,
                            shape = CircleShape,
                        ),
                )
            }
        }
    }
}
