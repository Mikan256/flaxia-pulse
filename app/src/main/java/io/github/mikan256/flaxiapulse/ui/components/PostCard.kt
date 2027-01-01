package io.github.mikan256.flaxiapulse.ui.components

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import io.github.mikan256.flaxiapulse.data.api.User
import io.github.mikan256.flaxiapulse.data.api.toUserMessage
import io.github.mikan256.flaxiapulse.data.auth.AuthState
import io.github.mikan256.flaxiapulse.ui.theme.FreshActiveDark
import io.github.mikan256.flaxiapulse.ui.theme.FreshActiveLight
import io.github.mikan256.flaxiapulse.util.LinkText
import io.github.mikan256.flaxiapulse.util.MediaAnchorFormat
import io.github.mikan256.flaxiapulse.util.MediaUrls
import io.github.mikan256.flaxiapulse.util.PostText
import io.github.mikan256.flaxiapulse.util.ReactionPresets
import io.github.mikan256.flaxiapulse.util.TimeFormat
import io.github.mikan256.flaxiapulse.util.extensionOf
import io.github.mikan256.flaxiapulse.util.filenameForKey
import io.github.mikan256.flaxiapulse.util.formatCount
import io.github.mikan256.flaxiapulse.util.generateShareText
import io.github.mikan256.flaxiapulse.util.postUrl
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private val AUDIO_KEY_EXTENSIONS = setOf("mp3", "wav", "ogg", "m4a", "aac", "flac")
private val IMAGE_KEY_EXTENSIONS = setOf("png", "jpg", "jpeg", "gif", "webp")

private enum class ReactionPickerTab { EMOJI, CUSTOM }

private fun attachmentKind(attachment: Attachment): String {
    val declared = attachment.kind.lowercase()
    if (declared == "image" || declared == "video" || declared == "audio" || declared == "document") {
        return declared
    }
    val key = attachment.r2Key
    return when {
        MediaAnchorFormat.isVideoAttachmentKey(key) -> "video"
        key.startsWith("audio/") || extensionOf(key) in AUDIO_KEY_EXTENSIONS -> "audio"
        extensionOf(key) in IMAGE_KEY_EXTENSIONS -> "image"
        else -> "document"
    }
}

private fun resolvedAttachmentUrl(attachment: Attachment, kind: String): String? =
    MediaUrls.attachmentUrl(attachment)
        ?: MediaUrls.attachmentUrl(kind, attachment.r2Key)

private fun legacyMediaKind(gifKey: String): String = when {
    gifKey.startsWith("audio/") || extensionOf(gifKey) in AUDIO_KEY_EXTENSIONS -> "audio"
    gifKey.startsWith("video/") || MediaAnchorFormat.isVideoAttachmentKey(gifKey) -> "video"
    else -> "image"
}

private fun legacyMediaUrl(gifKey: String, kind: String): String? = when (kind) {
    "video" -> MediaUrls.attachmentUrl("video", gifKey)
    "audio" -> MediaUrls.attachmentUrl("audio", gifKey)
    else -> MediaUrls.legacyGifUrl(gifKey)
}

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
    onQuotePosted: (() -> Unit)? = null,
) {
    val imageAttachments = remember(post.attachments) {
        post.attachments
            .filter { attachmentKind(it) == "image" && it.r2Key.isNotBlank() }
            .sortedBy { it.position }
    }
    val videoAttachments = remember(post.attachments) {
        post.attachments
            .filter { attachmentKind(it) == "video" && it.r2Key.isNotBlank() }
            .sortedBy { it.position }
    }
    val audioAttachments = remember(post.attachments) {
        post.attachments
            .filter { attachmentKind(it) == "audio" && it.r2Key.isNotBlank() }
            .sortedBy { it.position }
    }
    val documentAttachments = remember(post.attachments) {
        post.attachments
            .filter { attachmentKind(it) == "document" && it.r2Key.isNotBlank() }
            .sortedBy { it.position }
    }
    val imageUrls = remember(imageAttachments) {
        imageAttachments.mapNotNull { MediaUrls.attachmentUrl("image", it.r2Key) }
    }
    val legacyGifKey = remember(post.gifKey) {
        post.gifKey?.takeIf { it.isNotBlank() }
    }
    val legacyKind = remember(legacyGifKey) {
        legacyGifKey?.let { legacyMediaKind(it) }
    }
    val legacyUrl = remember(legacyGifKey, legacyKind) {
        if (legacyGifKey != null && legacyKind != null) {
            legacyMediaUrl(legacyGifKey, legacyKind)
        } else {
            null
        }
    }
    val legacyImageUrl = remember(imageAttachments, legacyKind, legacyUrl) {
        if (imageAttachments.isEmpty() && legacyKind == "image") legacyUrl else null
    }
    val viewerUrls = remember(imageUrls, legacyImageUrl) {
        if (imageUrls.isNotEmpty()) imageUrls else listOfNotNull(legacyImageUrl)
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
    val currentUser = (authState as? AuthState.LoggedIn)?.user
    val myUsername = currentUser?.username
    val isOwnPost = myUsername != null && post.username.equals(myUsername, ignoreCase = true)
    val canReport = myUsername != null && !isOwnPost
    val canBlock = myUsername != null && !isOwnPost
    val scope = rememberCoroutineScope()
    val previewUrl = remember(post.text) { LinkText.extractFirstUrl(post.text) }
    val singleImageDescription = stringResource(R.string.content_image)
    val audioDefaultTitle = stringResource(R.string.audio_attachment_default_title)
    val quoteLoginRequiredMessage = stringResource(R.string.quote_dialog_login_required)
    val quotePostedMessage = stringResource(R.string.quote_posted)
    val blockSuccessMessage = stringResource(R.string.block_user_success)
    val blockFailedMessage = stringResource(R.string.block_user_failed)
    var showReportDialog by remember { mutableStateOf(false) }
    var showShareDialog by remember { mutableStateOf(false) }
    var showQuoteDialog by remember { mutableStateOf(false) }
    var showReloadMenu by remember { mutableStateOf(false) }
    var showBlockDialog by remember { mutableStateOf(false) }
    var blockPending by remember { mutableStateOf(false) }
    var viewerIndex by remember(post.id) { mutableStateOf<Int?>(null) }
    val requestQuote: () -> Unit = {
        if (myUsername == null) {
            Toast.makeText(context, quoteLoginRequiredMessage, Toast.LENGTH_SHORT).show()
        } else {
            showQuoteDialog = true
        }
    }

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
                    badgeType = post.badgeType,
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
                if (onEdit != null || onDelete != null || canReport || canBlock) {
                    PostOverflowMenu(
                        onEdit = onEdit,
                        onDelete = onDelete,
                        onReport = if (canReport) {
                            { showReportDialog = true }
                        } else {
                            null
                        },
                        onBlock = if (canBlock) {
                            { showBlockDialog = true }
                        } else {
                            null
                        },
                        blockLabel = if (canBlock) {
                            stringResource(R.string.block_user_menu_item, post.username)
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
                Spacer(Modifier.height(if (compact) 10.dp else 12.dp))
                AttachmentImages(
                    attachments = imageAttachments,
                    onImageClick = { index -> viewerIndex = index },
                )
            } else if (legacyKind != null && legacyUrl != null) {
                Spacer(Modifier.height(if (compact) 10.dp else 12.dp))
                when (legacyKind) {
                    "video" -> VideoEmbed(
                        postId = post.id,
                        attachmentKey = legacyGifKey.orEmpty(),
                        videoUrl = legacyUrl,
                    )
                    "audio" -> AudioEmbed(
                        audioUrl = legacyUrl,
                        title = filenameForKey(legacyGifKey.orEmpty())
                            .takeUnless { it == "attachment" }
                            ?: audioDefaultTitle,
                    )
                    else -> Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .clip(FlaxiaInputShape)
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .clickable(role = Role.Button) { viewerIndex = 0 }
                            .semantics { contentDescription = singleImageDescription },
                    ) {
                        AsyncImage(
                            model = legacyUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.matchParentSize(),
                        )
                    }
                }
            }

            if (isGame) {
                if (thumbnailUrl != null && imageAttachments.isEmpty() && legacyKind == null) {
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

            for (attachment in videoAttachments) {
                val url = resolvedAttachmentUrl(attachment, "video") ?: continue
                Spacer(Modifier.height(if (compact) 10.dp else 12.dp))
                VideoEmbed(
                    postId = post.id,
                    attachmentKey = attachment.r2Key,
                    videoUrl = url,
                )
            }

            for (attachment in audioAttachments) {
                val url = resolvedAttachmentUrl(attachment, "audio") ?: continue
                val title = filenameForKey(attachment.r2Key)
                    .takeUnless { it == "attachment" }
                    ?: audioDefaultTitle
                Spacer(Modifier.height(if (compact) 10.dp else 12.dp))
                AudioEmbed(
                    audioUrl = url,
                    title = title,
                )
            }

            if (documentAttachments.isNotEmpty()) {
                Spacer(Modifier.height(if (compact) 10.dp else 12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (attachment in documentAttachments) {
                        val attachmentClick = onAttachmentClick
                        DocumentAttachmentCard(
                            attachment = attachment,
                            onClick = if (attachmentClick != null) {
                                { attachmentClick(attachment) }
                            } else {
                                null
                            },
                        )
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

            Spacer(Modifier.height(if (compact) 6.dp else 8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PostAction(
                    iconRes = R.drawable.ic_reply,
                    contentDescription = stringResource(R.string.action_reply),
                    count = post.replyCount,
                    active = false,
                    onClick = onReplyClick,
                    modifier = Modifier.weight(1f),
                )
                PostAction(
                    iconRes = if (post.isFreshed) R.drawable.ic_favorite_filled else R.drawable.ic_favorite,
                    contentDescription = stringResource(R.string.action_fresh),
                    count = post.freshCount,
                    active = post.isFreshed,
                    onClick = onFreshClick,
                    activeColor = if (isSystemInDarkTheme()) FreshActiveDark else FreshActiveLight,
                    modifier = Modifier.weight(1f),
                )
                Box(modifier = Modifier.weight(1f)) {
                    PostAction(
                        iconRes = R.drawable.ic_repeat,
                        contentDescription = stringResource(R.string.action_reload_menu),
                        count = post.reloadCount,
                        active = post.isReloaded,
                        onClick = { showReloadMenu = true },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    DropdownMenu(
                        expanded = showReloadMenu,
                        onDismissRequest = { showReloadMenu = false },
                        shape = FlaxiaCardShape,
                        containerColor = MaterialTheme.colorScheme.surface,
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_reload)) },
                            leadingIcon = {
                                Icon(
                                    painter = painterResource(R.drawable.ic_repeat),
                                    contentDescription = null,
                                )
                            },
                            onClick = {
                                showReloadMenu = false
                                onReloadClick()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_quote)) },
                            leadingIcon = {
                                Icon(
                                    painter = painterResource(R.drawable.ic_quote),
                                    contentDescription = null,
                                )
                            },
                            onClick = {
                                showReloadMenu = false
                                requestQuote()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_share)) },
                            leadingIcon = {
                                Icon(
                                    painter = painterResource(R.drawable.ic_share),
                                    contentDescription = null,
                                )
                            },
                            onClick = {
                                showReloadMenu = false
                                showShareDialog = true
                            },
                        )
                    }
                }
                PostAction(
                    iconRes = if (post.isBookmarked) R.drawable.ic_bookmark_filled else R.drawable.ic_bookmark,
                    contentDescription = stringResource(R.string.action_bookmark),
                    count = post.bookmarkCount,
                    active = post.isBookmarked,
                    onClick = onBookmarkClick,
                    modifier = Modifier.weight(1f),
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
    if (showShareDialog) {
        SharePostDialog(
            post = post,
            onDismiss = { showShareDialog = false },
            onQuote = {
                showShareDialog = false
                requestQuote()
            },
        )
    }
    if (showQuoteDialog) {
        QuotePostComposer(
            post = post,
            currentUser = currentUser,
            onDismiss = { showQuoteDialog = false },
            onPosted = {
                showQuoteDialog = false
                Toast.makeText(context, quotePostedMessage, Toast.LENGTH_SHORT).show()
                onQuotePosted?.invoke()
            },
        )
    }
    if (showBlockDialog) {
        BlockUserDialog(
            username = post.username,
            pending = blockPending,
            onDismiss = { if (!blockPending) showBlockDialog = false },
            onConfirm = {
                if (!blockPending) {
                    blockPending = true
                    scope.launch {
                        try {
                            container.userRepository.blockUser(post.username)
                            blockPending = false
                            showBlockDialog = false
                            Toast.makeText(context, blockSuccessMessage, Toast.LENGTH_SHORT).show()
                        } catch (e: CancellationException) {
                            blockPending = false
                            throw e
                        } catch (e: Exception) {
                            blockPending = false
                            val message = e.toUserMessage().ifBlank { blockFailedMessage }
                            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                        }
                    }
                }
            },
        )
    }
    val imageViewerIndex = viewerIndex
    if (imageViewerIndex != null && viewerUrls.isNotEmpty()) {
        MediaViewer(
            images = viewerUrls,
            initialIndex = imageViewerIndex.coerceIn(0, viewerUrls.lastIndex),
            onDismiss = { viewerIndex = null },
        )
    }
}

@Composable
private fun SharePostDialog(
    post: Post,
    onDismiss: () -> Unit,
    onQuote: () -> Unit,
) {
    val context = LocalContext.current
    val shareUrl = remember(post.id) { postUrl(post.id) }
    val shareText = remember(post.text) { generateShareText(post.text) }
    val title = stringResource(R.string.share_dialog_title)
    val shareSheetLabel = stringResource(R.string.share_dialog_share_sheet)
    val copyLinkLabel = stringResource(R.string.share_dialog_copy_link)
    val copiedMessage = stringResource(R.string.share_dialog_link_copied)
    val copyFailedMessage = stringResource(R.string.share_dialog_copy_failed)
    val shareFailedMessage = stringResource(R.string.share_dialog_share_failed)
    val quoteLabel = stringResource(R.string.share_dialog_quote)
    val shareImageLabel = stringResource(R.string.share_img_action)
    val shareImageGeneratingLabel = stringResource(R.string.share_img_generating)
    val shareImageSuccessMessage = stringResource(R.string.share_img_success)
    val shareImageNoAppMessage = stringResource(R.string.share_img_no_app)
    val shareImageFailedMessage = stringResource(R.string.share_img_error)
    var feedback by remember { mutableStateOf<String?>(null) }
    var feedbackIsError by remember { mutableStateOf(false) }
    var shareImageBusy by remember { mutableStateOf(false) }
    val showFeedback: (String?, Boolean) -> Unit = { message, isError ->
        feedback = message
        feedbackIsError = isError
    }
    val share = {
        val launched = sharePostExternally(context, shareText, shareUrl)
        showFeedback(if (launched) null else shareFailedMessage, !launched)
    }
    val copy = {
        val copied = copyToClipboard(context, title, shareUrl)
        showFeedback(if (copied) copiedMessage else copyFailedMessage, !copied)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = shareText.ifBlank { post.text.trim() },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = FlaxiaInputShape,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Text(
                        text = shareUrl,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    )
                }
                Button(
                    onClick = share,
                    shape = FlaxiaPillShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_share),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(shareSheetLabel)
                }
                OutlinedButton(
                    onClick = {
                        shareImageBusy = true
                        showFeedback(null, false)
                    },
                    enabled = !shareImageBusy,
                    shape = FlaxiaPillShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp),
                ) {
                    if (shareImageBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(
                            painter = painterResource(R.drawable.ic_share),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(if (shareImageBusy) shareImageGeneratingLabel else shareImageLabel)
                }
                OutlinedButton(
                    onClick = copy,
                    shape = FlaxiaPillShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp),
                ) {
                    Text(copyLinkLabel)
                }
                TextButton(
                    onClick = onQuote,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(quoteLabel)
                }
                feedback?.let { message ->
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (feedbackIsError) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_close))
            }
        },
        shape = FlaxiaDialogShape,
        containerColor = MaterialTheme.colorScheme.surface,
    )
    if (shareImageBusy) {
        SharePostImageCaptureDialog(
            post = post,
            onResult = { result ->
                shareImageBusy = false
                when (result) {
                    SharePostImageResult.SHARED -> {
                        showFeedback(shareImageSuccessMessage, false)
                    }
                    SharePostImageResult.NO_APP -> {
                        showFeedback(shareImageNoAppMessage, true)
                    }
                    SharePostImageResult.FAILED -> {
                        showFeedback(shareImageFailedMessage, true)
                    }
                }
            },
        )
    }
}

@Composable
private fun QuotePostComposer(
    post: Post,
    currentUser: User?,
    onDismiss: () -> Unit,
    onPosted: () -> Unit,
) {
    val context = LocalContext.current
    val container = remember(context) {
        (context.applicationContext as FlaxiaPulseApp).container
    }
    val scope = rememberCoroutineScope()
    val fallbackError = stringResource(R.string.quote_failed_fallback)
    var fieldValue by remember { mutableStateOf(TextFieldValue("")) }
    var submitting by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val text = fieldValue.text
    val canSubmit = PostText.isValid(text) && !submitting

    val submit: () -> Unit = {
        if (canSubmit) {
            submitting = true
            errorMessage = null
            scope.launch {
                try {
                    container.postRepository.createPost(text.trim(), quotedPostId = post.id)
                    onPosted()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    errorMessage = e.toUserMessage().ifBlank { fallbackError }
                } finally {
                    submitting = false
                }
            }
        }
    }

    PostComposerModal(
        onDismiss = { if (!submitting) onDismiss() },
        title = stringResource(R.string.quote_dialog_title),
        closeContentDescription = stringResource(R.string.action_close),
        user = currentUser,
        fieldValue = fieldValue,
        onFieldValueChange = { updated ->
            if (!submitting) {
                fieldValue = updated
                errorMessage = null
            }
        },
        textLength = text.length,
        busy = submitting,
        submitPending = submitting,
        submitEnabled = canSubmit,
        submitLabel = stringResource(R.string.quote_dialog_submit),
        cancelLabel = stringResource(R.string.action_cancel),
        placeholder = stringResource(R.string.quote_dialog_placeholder),
        onSubmit = submit,
        quotePreview = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(R.string.quote_dialog_source_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    letterSpacing = 0.6.sp,
                )
                Spacer(Modifier.height(6.dp))
                QuotedPostCard(post = post)
            }
        },
    ) {
        errorMessage?.let { message ->
            Spacer(Modifier.height(8.dp))
            InlineError(message = message)
        }
    }
}

@Composable
private fun BlockUserDialog(
    username: String,
    pending: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.block_user_menu_item, username),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Text(
                text = stringResource(R.string.block_user_confirm_message),
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                enabled = !pending,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
            ) {
                if (pending) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onError,
                    )
                } else {
                    Text(stringResource(R.string.block_user_confirm))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !pending) {
                Text(stringResource(R.string.action_cancel))
            }
        },
        shape = FlaxiaDialogShape,
        containerColor = MaterialTheme.colorScheme.surface,
    )
}

@Composable
private fun DocumentAttachmentCard(
    attachment: Attachment,
    onClick: (() -> Unit)?,
) {
    val context = LocalContext.current
    val kind = remember(attachment) { attachmentKind(attachment) }
    val url = remember(attachment) { resolvedAttachmentUrl(attachment, kind) }
    val filename = remember(attachment.r2Key) { filenameForKey(attachment.r2Key) }
    val fallbackType = stringResource(R.string.attachment_type_unknown)
    val typeLabel = remember(kind, fallbackType) {
        MediaUrls.attachmentLabel(kind).takeIf { it.isNotBlank() } ?: fallbackType
    }
    val description = stringResource(R.string.content_attachment, filename)
    val openAction: (() -> Unit)? = when {
        onClick != null -> onClick
        url != null -> { { openExternalUrl(context, url) } }
        else -> null
    }
    val content: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(38.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(R.drawable.ic_document),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = filename,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = typeLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
    val baseModifier = Modifier
        .fillMaxWidth()
        .semantics { contentDescription = description }
    if (openAction != null) {
        Surface(
            onClick = openAction,
            modifier = baseModifier,
            shape = FlaxiaInputShape,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            content = content,
        )
    } else {
        Surface(
            modifier = baseModifier,
            shape = FlaxiaInputShape,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            content = content,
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
    onBlock: (() -> Unit)? = null,
    blockLabel: String? = null,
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
            if (onBlock != null) {
                DropdownMenuItem(
                    text = {
                        Text(
                            text = blockLabel ?: stringResource(R.string.block_user_confirm),
                            color = MaterialTheme.colorScheme.error,
                        )
                    },
                    onClick = {
                        expanded = false
                        onBlock()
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
                                            text = stringResource(
                                                R.string.poll_option_votes,
                                                percent,
                                                formatCount(option.votesCount),
                                            ),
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
                    text = stringResource(R.string.poll_total_votes, formatCount(totalVotes)),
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
    Spacer(Modifier.height(8.dp))
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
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
                modifier = Modifier.size(36.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = stringResource(R.string.reaction_picker_title),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
    if (showPicker && onReactionToggle != null) {
        var pickerTab by remember { mutableStateOf(ReactionPickerTab.EMOJI) }
        AlertDialog(
            onDismissRequest = { showPicker = false },
            title = {
                Text(
                    text = stringResource(R.string.reaction_picker_title),
                    style = MaterialTheme.typography.titleLarge,
                )
            },
            text = {
                val emojiTabLabel = stringResource(R.string.reaction_picker_tab_emoji)
                val customTabLabel = stringResource(R.string.reaction_picker_tab_custom)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 440.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    PillTabRow(
                        labels = listOf(emojiTabLabel, customTabLabel),
                        selectedIndex = pickerTab.ordinal,
                        onSelect = { index ->
                            pickerTab = ReactionPickerTab.entries[index]
                        },
                    )
                    when (pickerTab) {
                        ReactionPickerTab.EMOJI -> {
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(8),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(340.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                contentPadding = PaddingValues(2.dp),
                            ) {
                                items(ReactionPresets.EMOJIS) { emoji ->
                                    val emojiDescription = stringResource(
                                        R.string.reaction_picker_emoji_option,
                                        emoji,
                                    )
                                    Surface(
                                        onClick = {
                                            showPicker = false
                                            onReactionToggle(emoji)
                                        },
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                        border = BorderStroke(
                                            1.dp,
                                            MaterialTheme.colorScheme.outlineVariant,
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(1f)
                                            .semantics {
                                                contentDescription = emojiDescription
                                            },
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = emoji,
                                                fontSize = 20.sp,
                                                lineHeight = 24.sp,
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        ReactionPickerTab.CUSTOM -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 320.dp)
                                    .verticalScroll(rememberScrollState()),
                            ) {
                                StampPickerContent(
                                    stamps = stamps,
                                    failed = stampsFailed,
                                    onPick = { stamp ->
                                        showPicker = false
                                        onReactionToggle(stampReactionKey(stamp.name))
                                    },
                                )
                            }
                        }
                    }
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
            modifier = Modifier
                .heightIn(min = 36.dp)
                .padding(horizontal = 9.dp, vertical = 4.dp),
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
                        .size(16.dp)
                        .clip(RoundedCornerShape(4.dp)),
                )
            } else {
                Text(
                    text = reaction.emoji,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            Spacer(Modifier.width(4.dp))
            Text(
                text = formatCount(reaction.count),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = contentColor,
                maxLines = 1,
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
private fun AttachmentImages(
    attachments: List<Attachment>,
    onImageClick: (Int) -> Unit,
) {
    if (attachments.isEmpty()) return
    if (attachments.size == 1) {
        val url = MediaUrls.attachmentUrl("image", attachments.first().r2Key) ?: return
        val description = stringResource(R.string.content_image)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(FlaxiaInputShape)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .clickable(role = Role.Button) { onImageClick(0) }
                .semantics { contentDescription = description },
        ) {
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
        }
    } else {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val cardWidth = (maxWidth * 0.8f).coerceIn(200.dp, 300.dp)
            val cardHeight = (cardWidth * 0.72f).coerceIn(150.dp, 216.dp)
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(cardHeight),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(end = 4.dp),
            ) {
                itemsIndexed(
                    items = attachments,
                    key = { index, attachment ->
                        "${attachment.r2Key}#${attachment.position}#$index"
                    },
                ) { index, attachment ->
                    val url = MediaUrls.attachmentUrl("image", attachment.r2Key)
                        ?: return@itemsIndexed
                    val description = stringResource(
                        R.string.content_image_with_position,
                        index + 1,
                        attachments.size,
                    )
                    Box(
                        modifier = Modifier
                            .width(cardWidth)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .clickable(role = Role.Button) { onImageClick(index) }
                            .semantics { contentDescription = description },
                    ) {
                        AsyncImage(
                            model = url,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.matchParentSize(),
                        )
                        Surface(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(8.dp),
                            shape = FlaxiaPillShape,
                            color = Color.Black.copy(alpha = 0.55f),
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.counter_format,
                                    index + 1,
                                    attachments.size,
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuotedPostCard(post: Post) {
    val imageUrl = remember(post.attachments, post.gifKey, post.thumbnailKey) {
        val firstImage = post.attachments
            .filter { attachmentKind(it) == "image" && it.r2Key.isNotBlank() }
            .sortedBy { it.position }
            .firstOrNull()
            ?.let { MediaUrls.attachmentUrl("image", it.r2Key) }
        val legacyImage = post.gifKey
            ?.takeIf { it.isNotBlank() && legacyMediaKind(it) == "image" }
            ?.let { MediaUrls.legacyGifUrl(it) }
        firstImage ?: legacyImage ?: post.thumbnailKey?.let { MediaUrls.thumbnailUrl(it) }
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
                    badgeType = post.badgeType,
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
    count: Int?,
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
            .heightIn(min = 44.dp)
            .padding(horizontal = 2.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(17.dp),
        )
        if (count != null) {
            Spacer(Modifier.width(4.dp))
            Text(
                text = formatCount(count),
                style = MaterialTheme.typography.labelSmall,
                color = tint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
