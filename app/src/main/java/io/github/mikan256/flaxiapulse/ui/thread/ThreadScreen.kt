package io.github.mikan256.flaxiapulse.ui.thread

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.mikan256.flaxiapulse.R
import io.github.mikan256.flaxiapulse.data.api.Attachment
import io.github.mikan256.flaxiapulse.data.api.MediaComment
import io.github.mikan256.flaxiapulse.data.api.Post
import io.github.mikan256.flaxiapulse.data.auth.AuthState
import io.github.mikan256.flaxiapulse.ui.components.CounterText
import io.github.mikan256.flaxiapulse.ui.components.EmptyState
import io.github.mikan256.flaxiapulse.ui.components.ErrorState
import io.github.mikan256.flaxiapulse.ui.components.FlaxiaDialogShape
import io.github.mikan256.flaxiapulse.ui.components.FlaxiaInputShape
import io.github.mikan256.flaxiapulse.ui.components.FlaxiaPillShape
import io.github.mikan256.flaxiapulse.ui.components.InlineError
import io.github.mikan256.flaxiapulse.ui.components.LoadingState
import io.github.mikan256.flaxiapulse.ui.components.MediaTimeBadge
import io.github.mikan256.flaxiapulse.ui.components.PillTabRow
import io.github.mikan256.flaxiapulse.ui.components.PostCard
import io.github.mikan256.flaxiapulse.ui.components.mediaAnchorColor
import io.github.mikan256.flaxiapulse.util.MediaAnchorFormat
import io.github.mikan256.flaxiapulse.util.MediaUrls
import io.github.mikan256.flaxiapulse.util.PostText
import io.github.mikan256.flaxiapulse.util.TimeFormat
import io.github.mikan256.flaxiapulse.util.formatCount

private val AttachmentMimeTypes = arrayOf(
    "image/*",
    "audio/*",
    "video/*",
    "application/pdf",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThreadScreen(
    viewModel: ThreadViewModel,
    onBack: () -> Unit,
    onOpenProfile: (String) -> Unit,
    onOpenAccount: () -> Unit,
    onOpenGame: (String) -> Unit = {},
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val authState by viewModel.authState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val currentUsername = (authState as? AuthState.LoggedIn)?.user?.username
    val isOwnPost: (Post) -> Boolean = { post ->
        !currentUsername.isNullOrBlank() &&
            currentUsername.equals(post.username, ignoreCase = true)
    }
    val rootPost = uiState.root
    val videoKeys = remember(rootPost?.attachments, rootPost?.gifKey) {
        videoKeysOf(rootPost)
    }
    val isVideoCommentsOpen = uiState.videoComments.isOpen
    BackHandler(enabled = isVideoCommentsOpen) {
        viewModel.closeVideoComments()
    }
    var editTarget by remember { mutableStateOf<Post?>(null) }
    var deleteTarget by remember { mutableStateOf<Post?>(null) }

    LaunchedEffect(uiState.message) {
        val message = uiState.message ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.consumeMessage()
    }

    LaunchedEffect(uiState.deletedPostId) {
        if (uiState.deletedPostId != null) {
            viewModel.consumeDeletedPost()
            onBack()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(
                            if (isVideoCommentsOpen) {
                                R.string.thread_video_comments_title
                            } else {
                                R.string.thread_title
                            },
                        ),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            if (uiState.videoComments.isOpen) {
                                viewModel.closeVideoComments()
                            } else {
                                onBack()
                            }
                        },
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(
                                if (isVideoCommentsOpen) R.string.action_close else R.string.action_back,
                            ),
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .imePadding(),
        ) {
            val root = uiState.root
            if (uiState.videoComments.isOpen) {
                VideoCommentsPanel(
                    state = uiState.videoComments,
                    videoKeys = videoKeys,
                    isLoggedIn = uiState.isLoggedIn,
                    onRefresh = viewModel::refreshVideoComments,
                    onSelectVideo = viewModel::selectVideoAttachment,
                    onTextChange = viewModel::onVideoCommentTextChange,
                    onTimeChange = viewModel::onVideoCommentTimeChange,
                    onPositionChange = viewModel::onVideoCommentPositionChange,
                    onColorChange = viewModel::onVideoCommentColorChange,
                    onSend = viewModel::sendVideoComment,
                    onLogin = {
                        viewModel.closeVideoComments()
                        onOpenAccount()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                )
            } else {
                PullToRefreshBox(
                    isRefreshing = uiState.isRefreshing,
                    onRefresh = viewModel::refresh,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    when {
                        uiState.isLoading && root == null -> {
                            LoadingState(modifier = Modifier.fillMaxSize())
                        }
                        uiState.error != null && root == null -> {
                            LazyColumn(modifier = Modifier.fillMaxSize()) {
                                item(key = "thread_error") {
                                    Box(modifier = Modifier.fillParentMaxSize()) {
                                        ErrorState(
                                            message = uiState.error.orEmpty(),
                                            onRetry = viewModel::load,
                                        )
                                    }
                                }
                            }
                        }
                        root != null -> {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(bottom = 12.dp),
                            ) {
                                item(key = "root_${root.id}") {
                                    Column {
                                        PostCard(
                                            post = root,
                                            onClick = {},
                                            onProfileClick = onOpenProfile,
                                            onReplyClick = {},
                                            onFreshClick = { viewModel.toggleFresh(root.id) },
                                            onReloadClick = { viewModel.toggleReload(root.id) },
                                            onBookmarkClick = { viewModel.toggleBookmark(root.id) },
                                            onReactionToggle = { emoji ->
                                                viewModel.toggleReaction(root, emoji)
                                            },
                                            onPollVote = { pollId, optionId ->
                                                viewModel.votePoll(root.id, pollId, optionId)
                                            },
                                            onPlayGame = if (root.payloadKey != null || root.swfKey != null) {
                                                { onOpenGame(root.id) }
                                            } else {
                                                null
                                            },
                                            onEdit = if (isOwnPost(root)) {
                                                { editTarget = root }
                                            } else {
                                                null
                                            },
                                            onDelete = if (isOwnPost(root)) {
                                                { deleteTarget = root }
                                            } else {
                                                null
                                            },
                                            onAttachmentClick = { attachment ->
                                                openAttachment(context, attachment)
                                            },
                                        )
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    }
                                }
                                if (videoKeys.isNotEmpty()) {
                                    item(key = "video_comments_entry") {
                                        Surface(
                                            onClick = { viewModel.openVideoComments() },
                                            color = MaterialTheme.colorScheme.surface,
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Text(
                                                    text = "▶",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = MaterialTheme.colorScheme.primary,
                                                )
                                                Spacer(Modifier.width(10.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = stringResource(R.string.thread_video_comments),
                                                        style = MaterialTheme.typography.titleSmall,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                    )
                                                    Text(
                                                        text = stringResource(R.string.thread_video_comments_subtitle),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                }
                                                Text(
                                                    text = "›",
                                                    style = MaterialTheme.typography.titleMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    }
                                }
                                item(key = "replies_header") {
                                    Text(
                                        text = stringResource(
                                            R.string.thread_replies_header,
                                            formatCount(uiState.replies.size),
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        letterSpacing = 0.8.sp,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                    )
                                }
                                if (uiState.replies.isEmpty()) {
                                    item(key = "no_replies") {
                                        Text(
                                            text = stringResource(R.string.replies_empty),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 20.dp),
                                        )
                                    }
                                }
                                items(uiState.replies, key = { it.id }) { reply ->
                                    val depth = reply.depth.coerceIn(0, 3)
                                    val connectorColor = MaterialTheme.colorScheme.outlineVariant
                                    Column(
                                        modifier = Modifier
                                            .drawBehind {
                                                if (depth > 0) {
                                                    val x = 5.dp.toPx()
                                                    drawLine(
                                                        color = connectorColor,
                                                        start = Offset(x, 0f),
                                                        end = Offset(x, size.height),
                                                        strokeWidth = 2.dp.toPx(),
                                                    )
                                                }
                                            }
                                            .padding(start = (depth * 14).dp),
                                    ) {
                                        PostCard(
                                            post = reply,
                                            compact = true,
                                            onClick = {},
                                            onProfileClick = onOpenProfile,
                                            onReplyClick = {},
                                            onFreshClick = { viewModel.toggleFresh(reply.id) },
                                            onReloadClick = { viewModel.toggleReload(reply.id) },
                                            onBookmarkClick = { viewModel.toggleBookmark(reply.id) },
                                            onReactionToggle = { emoji ->
                                                viewModel.toggleReaction(reply, emoji)
                                            },
                                            onPollVote = { pollId, optionId ->
                                                viewModel.votePoll(reply.id, pollId, optionId)
                                            },
                                            onPlayGame = if (reply.payloadKey != null || reply.swfKey != null) {
                                                { onOpenGame(reply.id) }
                                            } else {
                                                null
                                            },
                                            onEdit = if (isOwnPost(reply)) {
                                                { editTarget = reply }
                                            } else {
                                                null
                                            },
                                            onDelete = if (isOwnPost(reply)) {
                                                { deleteTarget = reply }
                                            } else {
                                                null
                                            },
                                            onAttachmentClick = { attachment ->
                                                openAttachment(context, attachment)
                                            },
                                        )
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    }
                                }
                            }
                        }
                    }
                }
                if (root != null) {
                    ReplyBar(
                        isLoggedIn = uiState.isLoggedIn,
                        text = uiState.replyText,
                        isSending = uiState.isSending,
                        error = uiState.replyError,
                        attachment = uiState.replyAttachment,
                        onTextChange = viewModel::onReplyTextChange,
                        onSend = viewModel::sendReply,
                        onLogin = onOpenAccount,
                        onAttachmentPicked = viewModel::addReplyAttachment,
                        onRemoveAttachment = viewModel::removeReplyAttachment,
                    )
                }
            }
        }
    }

    val editing = editTarget
    if (editing != null) {
        EditPostDialog(
            post = editing,
            onDismiss = { editTarget = null },
            onSave = { text ->
                editTarget = null
                viewModel.updatePost(editing.id, text)
            },
        )
    }

    val deleting = deleteTarget
    if (deleting != null) {
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = {
                Text(
                    text = stringResource(R.string.thread_delete_title),
                    style = MaterialTheme.typography.titleLarge,
                )
            },
            text = { Text(stringResource(R.string.thread_delete_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleteTarget = null
                        viewModel.deletePost(deleting.id)
                    },
                ) {
                    Text(
                        text = stringResource(R.string.thread_confirm_delete),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text(stringResource(R.string.thread_cancel))
                }
            },
            shape = FlaxiaDialogShape,
            containerColor = MaterialTheme.colorScheme.surface,
        )
    }
}

@Composable
private fun EditPostDialog(
    post: Post,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var text by remember(post.id) { mutableStateOf(post.text) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.action_edit),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier.fillMaxWidth(),
                    shape = FlaxiaInputShape,
                    isError = text.length > PostText.MAX_LENGTH,
                    maxLines = 6,
                )
                Spacer(Modifier.size(6.dp))
                CounterText(count = text.length, max = PostText.MAX_LENGTH)
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(text) },
                enabled = PostText.isValid(text),
                shape = FlaxiaPillShape,
            ) {
                Text(stringResource(R.string.thread_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.thread_cancel))
            }
        },
        shape = FlaxiaDialogShape,
        containerColor = MaterialTheme.colorScheme.surface,
    )
}

private fun openAttachment(context: Context, attachment: Attachment) {
    val url = MediaUrls.attachmentUrl(attachment) ?: return
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        context.startActivity(intent)
    }
}

private fun videoKeysOf(post: Post?): List<String> {
    if (post == null) return emptyList()
    val keys = mutableListOf<String>()
    post.attachments
        .sortedBy { it.position }
        .forEach { attachment ->
            if (attachment.kind.equals("video", ignoreCase = true) && attachment.r2Key.isNotBlank()) {
                keys += attachment.r2Key
            }
        }
    val legacy = post.gifKey?.takeIf { key ->
        key.isNotBlank() && MediaAnchorFormat.isVideoAttachmentKey(key)
    }
    if (legacy != null) keys += legacy
    return keys.distinct()
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VideoCommentsPanel(
    state: VideoCommentsUiState,
    videoKeys: List<String>,
    isLoggedIn: Boolean,
    onRefresh: () -> Unit,
    onSelectVideo: (String) -> Unit,
    onTextChange: (String) -> Unit,
    onTimeChange: (String) -> Unit,
    onPositionChange: (String) -> Unit,
    onColorChange: (String?) -> Unit,
    onSend: () -> Unit,
    onLogin: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        if (videoKeys.size > 1) {
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                videoKeys.forEachIndexed { index, key ->
                    val selected = state.selectedKey == key
                    Surface(
                        onClick = { onSelectVideo(key) },
                        shape = FlaxiaPillShape,
                        color = if (selected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        border = BorderStroke(
                            1.dp,
                            if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            },
                        ),
                    ) {
                        Text(
                            text = stringResource(
                                R.string.thread_video_comments_video_label,
                                index + 1,
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }
        if (state.isLoading && state.comments.isNotEmpty()) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            )
        }
        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            val loadError = state.loadError
            when {
                state.isLoading && state.comments.isEmpty() -> {
                    LoadingState(modifier = Modifier.fillMaxSize())
                }
                loadError != null && state.comments.isEmpty() -> {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        item(key = "video_comments_initial_error") {
                            Box(modifier = Modifier.fillParentMaxSize()) {
                                ErrorState(
                                    message = loadError,
                                    onRetry = onRefresh,
                                )
                            }
                        }
                    }
                }
                state.comments.isEmpty() -> {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        item(key = "video_comments_empty") {
                            Box(modifier = Modifier.fillParentMaxSize()) {
                                EmptyState(
                                    text = stringResource(R.string.thread_video_comments_empty),
                                )
                            }
                        }
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(vertical = 4.dp),
                    ) {
                        if (loadError != null) {
                            item(key = "video_comments_error") {
                                InlineError(
                                    message = loadError,
                                    modifier = Modifier.padding(
                                        horizontal = 16.dp,
                                        vertical = 8.dp,
                                    ),
                                )
                            }
                        }
                        items(state.comments, key = { it.id }) { comment ->
                            VideoCommentRow(comment)
                        }
                    }
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        VideoCommentComposer(
            state = state,
            isLoggedIn = isLoggedIn,
            onTextChange = onTextChange,
            onTimeChange = onTimeChange,
            onPositionChange = onPositionChange,
            onColorChange = onColorChange,
            onSend = onSend,
            onLogin = onLogin,
        )
    }
}

@Composable
private fun VideoCommentRow(comment: MediaComment) {
    val displayName = comment.displayName?.takeIf { it.isNotBlank() } ?: comment.username
    val relativeTime = remember(comment.createdAt) { TimeFormat.relative(comment.createdAt) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MediaTimeBadge(
                timeMs = comment.timeMs,
                position = comment.position,
                color = comment.color,
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 8.dp),
            ) {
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
                            shape = FlaxiaPillShape,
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
                Text(
                    text = "@${comment.username}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (relativeTime.isNotBlank()) {
                Spacer(Modifier.width(6.dp))
                Text(
                    text = relativeTime,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(5.dp))
        Text(
            text = comment.text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(8.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VideoCommentComposer(
    state: VideoCommentsUiState,
    isLoggedIn: Boolean,
    onTextChange: (String) -> Unit,
    onTimeChange: (String) -> Unit,
    onPositionChange: (String) -> Unit,
    onColorChange: (String?) -> Unit,
    onSend: () -> Unit,
    onLogin: () -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.surface) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (!isLoggedIn) {
                Row(
                    modifier = Modifier.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.thread_video_comments_login_required),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(12.dp))
                    Button(
                        onClick = onLogin,
                        shape = FlaxiaPillShape,
                    ) {
                        Text(stringResource(R.string.action_login))
                    }
                }
            } else {
                Row(verticalAlignment = Alignment.Bottom) {
                    OutlinedTextField(
                        value = state.text,
                        onValueChange = onTextChange,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(20.dp),
                        placeholder = {
                            Text(stringResource(R.string.thread_video_comments_placeholder))
                        },
                        enabled = !state.isSending,
                        isError = state.composeError != null,
                        maxLines = 3,
                    )
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = onSend,
                        enabled = state.text.isNotBlank() &&
                            state.text.length <= MediaAnchorFormat.MAX_COMMENT_LENGTH &&
                            !state.isSending,
                        shape = FlaxiaPillShape,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    ) {
                        if (state.isSending) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.thread_sending))
                            }
                        } else {
                            Text(stringResource(R.string.thread_video_comments_send))
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CounterText(
                        count = state.text.length,
                        max = MediaAnchorFormat.MAX_COMMENT_LENGTH,
                    )
                    if (state.composeError != null) {
                        Spacer(Modifier.width(8.dp))
                        InlineError(state.composeError)
                    }
                }
                OutlinedTextField(
                    value = state.timeInput,
                    onValueChange = onTimeChange,
                    modifier = Modifier.fillMaxWidth(),
                    shape = FlaxiaInputShape,
                    label = {
                        Text(stringResource(R.string.thread_video_comments_time_label))
                    },
                    enabled = !state.isSending,
                    isError = state.timeError != null,
                    singleLine = true,
                    supportingText = {
                        val timeError = state.timeError
                        if (timeError != null) {
                            InlineError(timeError)
                        } else {
                            Text(stringResource(R.string.thread_video_comments_time_hint))
                        }
                    },
                )
                Text(
                    text = stringResource(R.string.thread_video_comments_position_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    letterSpacing = 0.8.sp,
                )
                PillTabRow(
                    labels = listOf(
                        stringResource(R.string.thread_video_comments_position_danmaku),
                        stringResource(R.string.thread_video_comments_position_top),
                        stringResource(R.string.thread_video_comments_position_bottom),
                    ),
                    selectedIndex = MediaAnchorFormat.POSITIONS
                        .indexOf(state.position)
                        .coerceAtLeast(0),
                    onSelect = { index ->
                        MediaAnchorFormat.POSITIONS.getOrNull(index)?.let(onPositionChange)
                    },
                )
                Text(
                    text = stringResource(R.string.thread_video_comments_color_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    letterSpacing = 0.8.sp,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val defaultSelected = state.color == null
                    Surface(
                        onClick = { onColorChange(null) },
                        shape = FlaxiaPillShape,
                        color = if (defaultSelected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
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
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                    for (color in MediaAnchorFormat.COLORS) {
                        val selected = state.color == color
                        val label = colorDisplayName(color)
                        Surface(
                            onClick = { onColorChange(color) },
                            shape = CircleShape,
                            color = mediaAnchorColor(color) ?: Color.Gray,
                            border = BorderStroke(
                                if (selected) 3.dp else 1.dp,
                                if (selected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                },
                            ),
                            modifier = Modifier
                                .size(34.dp)
                                .semantics { contentDescription = label },
                        ) {}
                    }
                }
            }
        }
    }
}

@Composable
private fun colorDisplayName(color: String): String = when (color) {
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

@Composable
private fun ReplyBar(
    isLoggedIn: Boolean,
    text: String,
    isSending: Boolean,
    error: String?,
    attachment: PendingAttachment?,
    onTextChange: (String) -> Unit,
    onSend: () -> Unit,
    onLogin: () -> Unit,
    onAttachmentPicked: (Uri) -> Unit,
    onRemoveAttachment: () -> Unit,
) {
    val attachmentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) onAttachmentPicked(uri)
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                if (!isLoggedIn) {
                    Row(
                        modifier = Modifier.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.reply_login_required),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(12.dp))
                        Button(
                            onClick = onLogin,
                            shape = FlaxiaPillShape,
                        ) {
                            Text(stringResource(R.string.action_login))
                        }
                    }
                } else {
                    if (attachment != null) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp),
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 12.dp, end = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_attach),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = attachment.filename,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                IconButton(
                                    onClick = onRemoveAttachment,
                                    enabled = !isSending,
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = stringResource(
                                            R.string.thread_remove_attachment,
                                        ),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.Bottom) {
                        IconButton(
                            onClick = { attachmentPicker.launch(AttachmentMimeTypes) },
                            enabled = !isSending,
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_attach),
                                contentDescription = stringResource(R.string.thread_attach),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        OutlinedTextField(
                            value = text,
                            onValueChange = onTextChange,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(20.dp),
                            placeholder = { Text(stringResource(R.string.reply_placeholder)) },
                            enabled = !isSending,
                            isError = text.length > PostText.MAX_LENGTH,
                            maxLines = 4,
                        )
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = onSend,
                            enabled = PostText.isValid(text) && !isSending,
                            shape = FlaxiaPillShape,
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        ) {
                            if (isSending) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(R.string.thread_sending))
                                }
                            } else {
                                Text(stringResource(R.string.action_send))
                            }
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CounterText(count = text.length, max = PostText.MAX_LENGTH)
                        if (error != null) {
                            Spacer(Modifier.width(8.dp))
                            InlineError(error)
                        }
                    }
                }
            }
        }
    }
}
