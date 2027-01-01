package io.github.mikan256.flaxiapulse.ui.thread

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.mikan256.flaxiapulse.R
import io.github.mikan256.flaxiapulse.data.api.MediaComment
import io.github.mikan256.flaxiapulse.ui.components.video.VideoTimestampChip
import io.github.mikan256.flaxiapulse.ui.components.video.videoAnchorColor
import io.github.mikan256.flaxiapulse.util.MediaAnchorFormat
import io.github.mikan256.flaxiapulse.util.TimeFormat

/**
 * Media-comment row for the thread panel. The timestamp is the primary seek
 * control; color/position remain visible as compact anchor metadata.
 */
@Composable
internal fun VideoCommentRowCard(
    comment: MediaComment,
    highlighted: Boolean,
    onSeekTime: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val displayName = comment.displayName?.takeIf { it.isNotBlank() } ?: comment.username
    val relativeTime = remember(comment.createdAt) { TimeFormat.relative(comment.createdAt) }
    val positionLabel = when (comment.position.lowercase()) {
        MediaAnchorFormat.POSITION_TOP -> stringResource(R.string.thread_video_comments_position_top)
        MediaAnchorFormat.POSITION_BOTTOM -> stringResource(R.string.thread_video_comments_position_bottom)
        else -> stringResource(R.string.thread_video_comments_position_danmaku)
    }
    val accentColor = videoAnchorColor(comment.color) ?: MaterialTheme.colorScheme.outlineVariant
    val highlightColor by animateColorAsState(
        targetValue = if (highlighted) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
        } else {
            Color.Transparent
        },
        label = "videoCommentHighlight",
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(highlightColor)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            VideoTimestampChip(
                timeMs = comment.timeMs,
                onClick = { onSeekTime(comment.timeMs) },
                positionLabel = positionLabel,
                color = comment.color,
            )
            Spacer(Modifier.weight(1f))
            if (relativeTime.isNotBlank()) {
                Text(
                    text = relativeTime,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
        Spacer(Modifier.height(7.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(2.dp))
                    .background(accentColor),
            )
            Spacer(Modifier.width(9.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = displayName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (comment.mine) {
                        Spacer(Modifier.width(6.dp))
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.primaryContainer,
                        ) {
                            Text(
                                text = stringResource(R.string.thread_video_comments_mine),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                if (comment.username.isNotBlank()) {
                    Text(
                        text = "@${comment.username}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = comment.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/** Upstream-inspired compact position segmented control and color swatch row. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun VideoAnchorOptions(
    position: String,
    color: String?,
    enabled: Boolean,
    onPositionChange: (String) -> Unit,
    onColorChange: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.thread_video_comments_position_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    MediaAnchorFormat.POSITIONS.forEach { option ->
                        val selected = position == option
                        val label = when (option) {
                            MediaAnchorFormat.POSITION_TOP ->
                                stringResource(R.string.thread_video_comments_position_top)
                            MediaAnchorFormat.POSITION_BOTTOM ->
                                stringResource(R.string.thread_video_comments_position_bottom)
                            else ->
                                stringResource(R.string.thread_video_comments_position_danmaku)
                        }
                        Surface(
                            onClick = { onPositionChange(option) },
                            enabled = enabled,
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surface
                            },
                            border = BorderStroke(
                                1.dp,
                                if (selected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                },
                            ),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 7.dp),
                            )
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.thread_video_comments_color_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val defaultSelected = color == null
                    Surface(
                        onClick = { onColorChange(null) },
                        enabled = enabled,
                        shape = RoundedCornerShape(50),
                        color = if (defaultSelected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                        border = BorderStroke(
                            1.dp,
                            if (defaultSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            },
                        ),
                    ) {
                        Text(
                            text = stringResource(R.string.thread_video_comments_color_default),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (defaultSelected) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                    MediaAnchorFormat.COLORS.forEach { option ->
                        val selected = color == option
                        val label = videoColorDisplayName(option)
                        val swatchColor = videoAnchorColor(option) ?: Color.Gray
                        Surface(
                            onClick = { onColorChange(option) },
                            enabled = enabled,
                            shape = CircleShape,
                            color = swatchColor,
                            border = BorderStroke(
                                width = if (selected) 3.dp else 1.dp,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                },
                            ),
                            modifier = Modifier
                                .size(30.dp)
                                .semantics { contentDescription = label },
                        ) {}
                    }
                }
            }
        }
    }
}

@Composable
internal fun videoColorDisplayName(color: String): String = when (color) {
    MediaAnchorFormat.COLOR_WHITE -> stringResource(R.string.thread_video_comments_color_white)
    MediaAnchorFormat.COLOR_RED -> stringResource(R.string.thread_video_comments_color_red)
    MediaAnchorFormat.COLOR_ORANGE -> stringResource(R.string.thread_video_comments_color_orange)
    MediaAnchorFormat.COLOR_YELLOW -> stringResource(R.string.thread_video_comments_color_yellow)
    MediaAnchorFormat.COLOR_GREEN -> stringResource(R.string.thread_video_comments_color_green)
    MediaAnchorFormat.COLOR_BLUE -> stringResource(R.string.thread_video_comments_color_blue)
    MediaAnchorFormat.COLOR_PURPLE -> stringResource(R.string.thread_video_comments_color_purple)
    MediaAnchorFormat.COLOR_PINK -> stringResource(R.string.thread_video_comments_color_pink)
    MediaAnchorFormat.COLOR_GRAY -> stringResource(R.string.thread_video_comments_color_gray)
    else -> color
}
