package io.github.mikan256.flaxiapulse.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import io.github.mikan256.flaxiapulse.FlaxiaPulseApp
import io.github.mikan256.flaxiapulse.R
import io.github.mikan256.flaxiapulse.data.api.Attachment
import io.github.mikan256.flaxiapulse.data.api.MediaAnchor
import io.github.mikan256.flaxiapulse.data.api.Poll
import io.github.mikan256.flaxiapulse.data.api.Post
import io.github.mikan256.flaxiapulse.data.api.ReactionSummary
import io.github.mikan256.flaxiapulse.data.api.Stamp
import io.github.mikan256.flaxiapulse.data.auth.AuthState
import io.github.mikan256.flaxiapulse.ui.theme.FreshActiveDark
import io.github.mikan256.flaxiapulse.ui.theme.FreshActiveLight
import io.github.mikan256.flaxiapulse.util.LinkText
import io.github.mikan256.flaxiapulse.util.MediaAnchorFormat
import io.github.mikan256.flaxiapulse.util.MediaUrls
import io.github.mikan256.flaxiapulse.util.TimeFormat
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException

private val PresetReactions = listOf(
    "👍", "❤️", "😂", "🎉", "🔥", "👀", "😮", "😢",
    "🙏", "✨", "💯", "🍀", "👏", "🤔", "😊", "🥰",
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PostCard(
    post: Post,
    onClick: () -> Unit,
    onProfileClick: (String) -> Unit,
    onReplyClick: () -> Unit,
    onFreshClick: () -> Unit,
    onReloadClick: () -> Unit,
    onBookmarkClick: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    onReactionToggle: ((emoji: String) -> Unit)? = null,
    onPollVote: ((pollId: String, optionId: String) -> Unit)? = null,
    onPlayGame: (() -> Unit)? = null,
    onEdit: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    onAttachmentClick: ((Attachment) -> Unit)? = null,
) {
    val imageAttachments = remember(post.attachments) {
        post.attachments
            .filter { it.kind.equals("image", ignoreCase = true) && it.r2Key.isNotBlank() }
            .sortedBy { it.position }
    }
    val otherAttachments = remember(post.attachments) {
        post.attachments.filter { !it.kind.equals("image", ignoreCase = true) && it.r2Key.isNotBlank() }
    }
    val legacyGifUrl = remember(post.gifKey) {
        post.gifKey?.takeIf { it.isNotBlank() }?.let { MediaUrls.legacyGifUrl(it) }
    }
    val thumbnailUrl = remember(post.thumbnailKey) {
        MediaUrls.thumbnailUrl(post.thumbnailKey)
    }
    val playGame = onPlayGame
    val isGame = playGame != null &&
        (post.payloadKey?.isNotBlank() == true || post.swfKey?.isNotBlank() == true)
    val context = LocalContext.current
    val container = remember(context) {
        (context.applicationContext as FlaxiaPulseApp).container
    }
    val authState by container.authRepository.authState.collectAsStateWithLifecycle()
    val myUsername = (authState as? AuthState.LoggedIn)?.user?.username
    val isOwnPost = myUsername != null && post.username.equals(myUsername, ignoreCase = true)
    val canReport = myUsername != null && !isOwnPost
    val previewUrl = remember(post.text) { LinkText.extractFirstUrl(post.text) }
    var showReportDialog by remember { mutableStateOf(false) }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier.padding(
                horizontal = 16.dp,
                vertical = if (compact) 12.dp else 14.dp,
            ),
        ) {
            Row(verticalAlignment = Alignment.Top) {
                UserAvatar(
                    avatarKey = post.avatarKey,
                    username = post.username,
                    displayName = post.displayName,
                    size = if (compact) 32.dp else 40.dp,
                    onClick = if (post.username.isNotBlank()) {
                        { onProfileClick(post.username) }
                    } else {
                        null
                    },
                )
                Spacer(Modifier.width(if (compact) 10.dp else 12.dp))
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .then(
                            if (post.username.isNotBlank()) {
                                Modifier.clickable(role = Role.Button) { onProfileClick(post.username) }
                            } else {
                                Modifier
                            },
                        ),
                ) {
                    UserIdentityRow(
                        displayName = post.displayName,
                        username = post.username,
                        nameColor = post.nameColor,
                        badgeType = post.badgeType,
                        titleName = post.titleName,
                        titleNameJa = post.titleNameJa,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "@${post.username} · ${TimeFormat.relative(post.createdAt)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (onEdit != null || onDelete != null || canReport) {
                    PostOverflowMenu(
                        onEdit = onEdit,
                        onDelete = onDelete,
                        onReport = if (canReport) {
                            { showReportDialog = true }
                        } else {
                            null
                        },
                    )
                }
            }

            if (post.text.isNotBlank()) {
                Spacer(Modifier.height(if (compact) 8.dp else 10.dp))
                Text(
                    text = hashtagAnnotatedString(post.text),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            post.mediaAnchor?.let { anchor ->
                Spacer(Modifier.height(if (compact) 6.dp else 8.dp))
                MediaAnchorBadge(anchor = anchor)
            }

            if (imageAttachments.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                AttachmentImages(imageAttachments)
            } else if (legacyGifUrl != null) {
                Spacer(Modifier.height(12.dp))
                AsyncImage(
                    model = legacyGifUrl,
                    contentDescription = stringResource(R.string.content_image),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(FlaxiaInputShape)
                        .background(MaterialTheme.colorScheme.surfaceContainer),
                )
            }

            if (isGame) {
                if (thumbnailUrl != null && imageAttachments.isEmpty() && legacyGifUrl == null) {
                    Spacer(Modifier.height(12.dp))
                    AsyncImage(
                        model = thumbnailUrl,
                        contentDescription = stringResource(R.string.content_game_thumbnail),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .clip(FlaxiaInputShape)
                            .background(MaterialTheme.colorScheme.surfaceContainer),
                    )
                }
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = playGame,
                    shape = FlaxiaPillShape,
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_arcade),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.game_play))
                }
            }

            if (otherAttachments.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    for (attachment in otherAttachments.take(3)) {
                        val label = MediaUrls.attachmentLabel(attachment.kind)
                        val attachmentClick = onAttachmentClick
                        if (attachmentClick != null) {
                            Surface(
                                onClick = { attachmentClick(attachment) },
                                shape = FlaxiaPillShape,
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_attach),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        } else {
                            Surface(
                                shape = FlaxiaPillShape,
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                }
            }

            PostLinkPreview(
                url = previewUrl,
                enabled = !compact && myUsername != null,
            )

            post.poll?.let { poll ->
                Spacer(Modifier.height(12.dp))
                PollCard(poll = poll, onPollVote = onPollVote)
            }

            ReactionSection(
                reactions = post.reactions,
                onReactionToggle = onReactionToggle,
            )

            post.quotedPost?.let { quoted ->
                Spacer(Modifier.height(12.dp))
                QuotedPostCard(quoted)
            }

            Spacer(Modifier.height(if (compact) 8.dp else 12.dp))
            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PostAction(
                    iconRes = R.drawable.ic_reply,
                    contentDescription = stringResource(R.string.action_reply),
                    count = post.replyCount,
                    active = false,
                    onClick = onReplyClick,
                )
                PostAction(
                    iconRes = if (post.isFreshed) R.drawable.ic_favorite_filled else R.drawable.ic_favorite,
                    contentDescription = stringResource(R.string.action_fresh),
                    count = post.freshCount,
                    active = post.isFreshed,
                    onClick = onFreshClick,
                    activeColor = if (isSystemInDarkTheme()) FreshActiveDark else FreshActiveLight,
                )
                PostAction(
                    iconRes = R.drawable.ic_repeat,
                    contentDescription = stringResource(R.string.action_reload),
                    count = post.reloadCount,
                    active = post.isReloaded,
                    onClick = onReloadClick,
                )
                PostAction(
                    iconRes = if (post.isBookmarked) R.drawable.ic_bookmark_filled else R.drawable.ic_bookmark,
                    contentDescription = stringResource(R.string.action_bookmark),
                    count = post.bookmarkCount,
                    active = post.isBookmarked,
                    onClick = onBookmarkClick,
                )
            }
        }
    }
    if (showReportDialog && canReport) {
        ReportPostDialog(
            postId = post.id,
            onDismiss = { showReportDialog = false },
        )
    }
}

internal fun mediaAnchorColor(color: String?): Color? = when (color?.lowercase()) {
    "white" -> Color(0xFFF8FAFC)
    "red" -> Color(0xFFEF4444)
    "orange" -> Color(0xFFF97316)
    "yellow" -> Color(0xFFEAB308)
    "green" -> Color(0xFF22C55E)
    "blue" -> Color(0xFF3B82F6)
    "purple" -> Color(0xFF8B5CF6)
    "pink" -> Color(0xFFEC4899)
    "gray" -> Color(0xFF6B7280)
    else -> null
}

@Composable
internal fun MediaAnchorBadge(anchor: MediaAnchor, modifier: Modifier = Modifier) {
    MediaTimeBadge(
        timeMs = anchor.timeMs,
        position = anchor.position,
        color = anchor.color,
        modifier = modifier,
    )
}

@Composable
internal fun MediaTimeBadge(
    timeMs: Long,
    position: String,
    color: String?,
    modifier: Modifier = Modifier,
) {
    val timeText = remember(timeMs) { MediaAnchorFormat.formatMediaTime(timeMs) }
    val positionLabel = when (position.lowercase()) {
        "top" -> stringResource(R.string.media_anchor_position_top)
        "bottom" -> stringResource(R.string.media_anchor_position_bottom)
        else -> null
    }
    val description = if (positionLabel != null) {
        stringResource(R.string.content_media_anchor_with_position, timeText, positionLabel)
    } else {
        stringResource(R.string.content_media_anchor, timeText)
    }
    val dotColor = mediaAnchorColor(color)
    Surface(
        modifier = modifier.semantics { contentDescription = description },
        shape = FlaxiaPillShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "▶",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = timeText,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (positionLabel != null) {
                Spacer(Modifier.width(4.dp))
                Text(
                    text = positionLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (dotColor != null) {
                Spacer(Modifier.width(5.dp))
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
                )
            }
        }
    }
}

@Composable
private fun PostOverflowMenu(
    onEdit: (() -> Unit)?,
    onDelete: (() -> Unit)?,
    onReport: (() -> Unit)? = null,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(
                imageVector = Icons.Default.MoreVert,
                contentDescription = stringResource(R.string.action_more),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            shape = FlaxiaCardShape,
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            if (onEdit != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_edit)) },
                    onClick = {
                        expanded = false
                        onEdit()
                    },
                )
            }
            if (onDelete != null) {
                DropdownMenuItem(
                    text = {
                        Text(
                            text = stringResource(R.string.action_delete),
                            color = MaterialTheme.colorScheme.error,
                        )
                    },
                    onClick = {
                        expanded = false
                        onDelete()
                    },
                )
            }
            if (onReport != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.report_action)) },
                    onClick = {
                        expanded = false
                        onReport()
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PollCard(
    poll: Poll,
    onPollVote: ((pollId: String, optionId: String) -> Unit)?,
) {
    val totalVotes = remember(poll.options) { poll.options.sumOf { it.votesCount } }
    val showResults = poll.userVote != null || poll.expired
    val canVote = onPollVote != null && !poll.expired
    val imageUrl = remember(poll.imageKey) { MediaUrls.imageUrl(poll.imageKey) }
    val voteHandler = onPollVote
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = FlaxiaInputShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            if (poll.question.isNotBlank()) {
                Text(
                    text = poll.question,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            if (imageUrl != null) {
                Spacer(Modifier.height(10.dp))
                AsyncImage(
                    model = imageUrl,
                    contentDescription = stringResource(R.string.content_image),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 180.dp)
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer),
                )
            }
            if (poll.options.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (option in poll.options) {
                        val selected = poll.userVote == option.id
                        val fraction = if (totalVotes > 0) {
                            option.votesCount.toFloat() / totalVotes
                        } else {
                            0f
                        }
                        val percent = if (totalVotes > 0) {
                            (option.votesCount * 100f / totalVotes).roundToInt()
                        } else {
                            0
                        }
                        val optionDescription = stringResource(R.string.content_poll_option, option.label)
                        val optionShape = RoundedCornerShape(12.dp)
                        val optionColor = if (selected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surface
                        }
                        val optionBorder = BorderStroke(
                            1.dp,
                            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        )
                        val optionContent: @Composable () -> Unit = {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = option.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (showResults) {
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = stringResource(R.string.poll_option_votes, percent, option.votesCount),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (selected) {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                        )
                                    }
                                }
                                if (showResults) {
                                    Spacer(Modifier.height(6.dp))
                                    LinearProgressIndicator(
                                        progress = { fraction },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(5.dp)
                                            .clip(FlaxiaPillShape),
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                                        },
                                        trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    )
                                }
                            }
                        }
                        if (canVote) {
                            Surface(
                                onClick = { voteHandler(poll.id, option.id) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .semantics { contentDescription = optionDescription },
                                shape = optionShape,
                                color = optionColor,
                                border = optionBorder,
                                content = optionContent,
                            )
                        } else {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .semantics { contentDescription = optionDescription },
                                shape = optionShape,
                                color = optionColor,
                                border = optionBorder,
                                content = optionContent,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                PollBadgeText(
                    text = stringResource(R.string.poll_total_votes, totalVotes),
                    highlighted = false,
                )
                if (poll.expired) {
                    PollBadgeText(
                        text = stringResource(R.string.poll_ended),
                        highlighted = false,
                    )
                } else if (poll.userVote != null) {
                    PollBadgeText(
                        text = stringResource(R.string.poll_voted),
                        highlighted = true,
                    )
                }
            }
            if (canVote && poll.userVote != null && !poll.expired) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.poll_change_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun PollBadgeText(
    text: String,
    highlighted: Boolean,
) {
    if (highlighted) {
        Surface(
            shape = FlaxiaPillShape,
            color = MaterialTheme.colorScheme.primaryContainer,
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
            )
        }
    } else {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 3.dp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReactionSection(
    reactions: List<ReactionSummary>,
    onReactionToggle: ((String) -> Unit)?,
) {
    if (reactions.isEmpty() && onReactionToggle == null) return
    var showPicker by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val container = remember(context) {
        (context.applicationContext as FlaxiaPulseApp).container
    }
    var stamps by remember { mutableStateOf<List<Stamp>?>(null) }
    var stampsFailed by remember { mutableStateOf(false) }
    LaunchedEffect(showPicker) {
        if (!showPicker) return@LaunchedEffect
        val cached = StampCache.get()
        if (cached != null) {
            stamps = cached
            stampsFailed = false
            return@LaunchedEffect
        }
        stamps = null
        stampsFailed = false
        try {
            val fetched = container.extrasRepository.getAllStamps().stamps
            StampCache.put(fetched)
            stamps = fetched
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            stampsFailed = true
        }
    }
    Spacer(Modifier.height(10.dp))
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (reaction in reactions) {
            ReactionChip(reaction = reaction, onReactionToggle = onReactionToggle)
        }
        if (onReactionToggle != null) {
            Surface(
                onClick = { showPicker = true },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Row(
                    modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = stringResource(R.string.reaction_picker_title),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
    if (showPicker && onReactionToggle != null) {
        AlertDialog(
            onDismissRequest = { showPicker = false },
            title = {
                Text(
                    text = stringResource(R.string.reaction_picker_title),
                    style = MaterialTheme.typography.titleLarge,
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 440.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        for (emoji in PresetReactions) {
                            Surface(
                                onClick = {
                                    showPicker = false
                                    onReactionToggle(emoji)
                                },
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.size(48.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = emoji,
                                        style = MaterialTheme.typography.titleMedium,
                                    )
                                }
                            }
                        }
                    }
                    StampPickerContent(
                        stamps = stamps,
                        failed = stampsFailed,
                        onPick = { stamp ->
                            showPicker = false
                            onReactionToggle(stampReactionKey(stamp.name))
                        },
                    )
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showPicker = false }) {
                    Text(stringResource(R.string.action_close))
                }
            },
            shape = FlaxiaDialogShape,
            containerColor = MaterialTheme.colorScheme.surface,
        )
    }
}

@Composable
private fun ReactionChip(
    reaction: ReactionSummary,
    onReactionToggle: ((String) -> Unit)?,
) {
    val active = reaction.reacted
    val containerColor = if (active) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val contentColor = if (active) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val border = BorderStroke(
        1.dp,
        if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
    )
    val defaultReactionDescription = stringResource(R.string.content_reaction)
    val reactionDescription = reaction.emoji.ifBlank { defaultReactionDescription }
    val chipContent: @Composable () -> Unit = {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val stampUrl = remember(reaction.stampUrl) {
                MediaUrls.resolveUrl(reaction.stampUrl)?.takeIf { isHttpUrl(it) }
            }
            if (stampUrl != null) {
                AsyncImage(
                    model = stampUrl,
                    contentDescription = reactionDescription,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(20.dp)
                        .clip(RoundedCornerShape(5.dp)),
                )
            } else {
                Text(
                    text = reaction.emoji,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Spacer(Modifier.width(5.dp))
            Text(
                text = reaction.count.toString(),
                style = MaterialTheme.typography.labelMedium,
                color = contentColor,
            )
        }
    }
    if (onReactionToggle != null) {
        Surface(
            onClick = { onReactionToggle(reaction.emoji) },
            shape = FlaxiaPillShape,
            color = containerColor,
            border = border,
            content = chipContent,
        )
    } else {
        Surface(
            shape = FlaxiaPillShape,
            color = containerColor,
            border = border,
            content = chipContent,
        )
    }
}

@Composable
private fun AttachmentImages(attachments: List<Attachment>) {
    if (attachments.size == 1) {
        val url = MediaUrls.attachmentUrl(attachments.first()) ?: return
        AsyncImage(
            model = url,
            contentDescription = stringResource(R.string.content_image),
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(FlaxiaInputShape)
                .background(MaterialTheme.colorScheme.surfaceContainer),
        )
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (rowItems in attachments.chunked(2)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    for (attachment in rowItems) {
                        val url = MediaUrls.attachmentUrl(attachment)
                        if (url != null) {
                            AsyncImage(
                                model = url,
                                contentDescription = stringResource(R.string.content_image),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainer),
                            )
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                    if (rowItems.size == 1) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun QuotedPostCard(post: Post) {
    val imageUrl = remember(post.attachments, post.gifKey) {
        post.attachments
            .filter { it.kind.equals("image", ignoreCase = true) && it.r2Key.isNotBlank() }
            .sortedBy { it.position }
            .firstOrNull()
            ?.let { MediaUrls.attachmentUrl(it) }
            ?: post.gifKey?.takeIf { it.isNotBlank() }?.let { MediaUrls.legacyGifUrl(it) }
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = FlaxiaInputShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                UserAvatar(
                    avatarKey = post.avatarKey,
                    username = post.username,
                    displayName = post.displayName,
                    size = 22.dp,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = post.displayName?.takeIf { it.isNotBlank() } ?: post.username,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "@${post.username}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (post.text.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = hashtagAnnotatedString(post.text),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 6,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (imageUrl != null) {
                Spacer(Modifier.height(8.dp))
                AsyncImage(
                    model = imageUrl,
                    contentDescription = stringResource(R.string.content_image),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 180.dp)
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer),
                )
            }
        }
    }
}

@Composable
private fun PostAction(
    iconRes: Int,
    contentDescription: String,
    count: Int,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    activeColor: Color? = null,
) {
    val tint = if (active) {
        activeColor ?: MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        modifier = modifier
            .clip(FlaxiaPillShape)
            .clickable(onClick = onClick, role = Role.Button)
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.labelMedium,
            color = tint,
        )
    }
}
