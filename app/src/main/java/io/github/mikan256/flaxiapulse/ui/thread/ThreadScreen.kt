package io.github.mikan256.flaxiapulse.ui.thread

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.mikan256.flaxiapulse.R
import io.github.mikan256.flaxiapulse.ui.components.CounterText
import io.github.mikan256.flaxiapulse.ui.components.ErrorState
import io.github.mikan256.flaxiapulse.ui.components.InlineError
import io.github.mikan256.flaxiapulse.ui.components.LoadingState
import io.github.mikan256.flaxiapulse.ui.components.PostCard
import io.github.mikan256.flaxiapulse.util.PostText

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThreadScreen(
    viewModel: ThreadViewModel,
    onBack: () -> Unit,
    onOpenProfile: (String) -> Unit,
    onOpenAccount: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.message) {
        val message = uiState.message ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.consumeMessage()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.thread_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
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
                        contentPadding = PaddingValues(bottom = 8.dp),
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
                                )
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                        }
                        item(key = "replies_header") {
                            Text(
                                text = "返信 (${uiState.replies.size})",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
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
                            Column(
                                modifier = Modifier.padding(
                                    start = (reply.depth.coerceIn(0, 3) * 10).dp,
                                ),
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
                        onTextChange = viewModel::onReplyTextChange,
                        onSend = viewModel::sendReply,
                        onLogin = onOpenAccount,
                    )
                }
            }
        }
    }
}

@Composable
private fun ReplyBar(
    isLoggedIn: Boolean,
    text: String,
    isSending: Boolean,
    error: String?,
    onTextChange: (String) -> Unit,
    onSend: () -> Unit,
    onLogin: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                if (!isLoggedIn) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stringResource(R.string.reply_login_required),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        Button(onClick = onLogin) {
                            Text(stringResource(R.string.action_login))
                        }
                    }
                } else {
                    Row(verticalAlignment = Alignment.Bottom) {
                        OutlinedTextField(
                            value = text,
                            onValueChange = onTextChange,
                            modifier = Modifier.weight(1f),
                            placeholder = { Text(stringResource(R.string.reply_placeholder)) },
                            enabled = !isSending,
                            isError = text.length > PostText.MAX_LENGTH,
                            maxLines = 4,
                        )
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = onSend,
                            enabled = PostText.isValid(text) && !isSending,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            if (isSending) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                            } else {
                                Text(stringResource(R.string.action_send))
                            }
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp),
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
