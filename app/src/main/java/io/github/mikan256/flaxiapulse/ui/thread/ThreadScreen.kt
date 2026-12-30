package io.github.mikan256.flaxiapulse.ui.thread

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.mikan256.flaxiapulse.R
import io.github.mikan256.flaxiapulse.data.api.Attachment
import io.github.mikan256.flaxiapulse.data.api.Post
import io.github.mikan256.flaxiapulse.data.auth.AuthState
import io.github.mikan256.flaxiapulse.ui.components.CounterText
import io.github.mikan256.flaxiapulse.ui.components.ErrorState
import io.github.mikan256.flaxiapulse.ui.components.FlaxiaDialogShape
import io.github.mikan256.flaxiapulse.ui.components.FlaxiaInputShape
import io.github.mikan256.flaxiapulse.ui.components.FlaxiaPillShape
import io.github.mikan256.flaxiapulse.ui.components.InlineError
import io.github.mikan256.flaxiapulse.ui.components.LoadingState
import io.github.mikan256.flaxiapulse.ui.components.PostCard
import io.github.mikan256.flaxiapulse.util.MediaUrls
import io.github.mikan256.flaxiapulse.util.PostText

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
                        text = stringResource(R.string.thread_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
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
            when {
                uiState.isLoading && root == null -> {
                    LoadingState(modifier = Modifier.weight(1f))
                }
                uiState.error != null && root == null -> {
                    ErrorState(
                        message = uiState.error.orEmpty(),
                        onRetry = viewModel::load,
                        modifier = Modifier.weight(1f),
                    )
                }
                root != null -> {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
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
                        item(key = "replies_header") {
                            Text(
                                text = stringResource(R.string.thread_replies_header, uiState.replies.size),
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
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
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
