package io.github.mikan256.flaxiapulse.ui.timeline

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.mikan256.flaxiapulse.R
import io.github.mikan256.flaxiapulse.data.api.Attachment
import io.github.mikan256.flaxiapulse.data.api.Post
import io.github.mikan256.flaxiapulse.data.auth.AuthState
import io.github.mikan256.flaxiapulse.ui.components.CounterText
import io.github.mikan256.flaxiapulse.ui.components.EmptyState
import io.github.mikan256.flaxiapulse.ui.components.EndOfListText
import io.github.mikan256.flaxiapulse.ui.components.ErrorState
import io.github.mikan256.flaxiapulse.ui.components.InlineError
import io.github.mikan256.flaxiapulse.ui.components.LoadingState
import io.github.mikan256.flaxiapulse.ui.components.LoginPrompt
import io.github.mikan256.flaxiapulse.ui.components.PostCard
import io.github.mikan256.flaxiapulse.util.MediaUrls
import io.github.mikan256.flaxiapulse.util.PostText
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimelineScreen(
    viewModel: TimelineViewModel,
    onOpenThread: (String) -> Unit,
    onOpenProfile: (String) -> Unit,
    onOpenAccount: () -> Unit,
    bottomBar: @Composable () -> Unit,
    onOpenSearch: () -> Unit = {},
    onOpenGame: (String) -> Unit = {},
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val authState by viewModel.authState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var editTarget by remember { mutableStateOf<Post?>(null) }
    var deleteTarget by remember { mutableStateOf<Post?>(null) }

    val attachmentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.addComposerFiles(uris)
        }
    }

    val myUsername = (authState as? AuthState.LoggedIn)?.user?.username
    val attachmentOpenError = stringResource(R.string.timeline_attachment_open_error)
    val openAttachment: (Attachment) -> Unit = { attachment ->
        val url = MediaUrls.attachmentUrl(attachment)
        if (url != null) {
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            }.onFailure {
                scope.launch { snackbarHostState.showSnackbar(attachmentOpenError) }
            }
        }
    }
    val onReactionToggle: (Post, String) -> Unit = { post, emoji ->
        viewModel.toggleReaction(post, emoji)
    }
    val onPollVote: (Post, String, String) -> Unit = { post, pollId, optionId ->
        viewModel.votePoll(post.id, pollId, optionId)
    }
    val onEditPost: (Post) -> Unit = { editTarget = it }
    val onDeletePost: (Post) -> Unit = { deleteTarget = it }

    LaunchedEffect(uiState.message) {
        val message = uiState.message ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.consumeMessage()
    }
    LaunchedEffect(uiState.navigateToAccount) {
        if (uiState.navigateToAccount) {
            viewModel.consumeNavigateToAccount()
            viewModel.consumeMessage()
            onOpenAccount()
        }
    }

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = { Text(stringResource(R.string.title_timeline)) },
                    actions = {
                        IconButton(onClick = onOpenSearch) {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = stringResource(R.string.timeline_search),
                            )
                        }
                        IconButton(onClick = viewModel::refresh) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = stringResource(R.string.action_refresh),
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        scrolledContainerColor = MaterialTheme.colorScheme.background,
                    ),
                )
                PrimaryTabRow(
                    selectedTabIndex = uiState.selectedTab.ordinal,
                    containerColor = MaterialTheme.colorScheme.background,
                    divider = { HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant) },
                ) {
                    TimelineTab.entries.forEach { tab ->
                        Tab(
                            selected = uiState.selectedTab == tab,
                            onClick = { viewModel.selectTab(tab) },
                            text = {
                                Text(
                                    stringResource(
                                        if (tab == TimelineTab.GLOBAL) R.string.tab_global else R.string.tab_following,
                                    ),
                                )
                            },
                            selectedContentColor = MaterialTheme.colorScheme.primary,
                            unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = viewModel::onComposeClicked,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = stringResource(R.string.action_compose),
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = bottomBar,
    ) { padding ->
        Box(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            when (uiState.selectedTab) {
                TimelineTab.GLOBAL -> {
                    FeedContent(
                        feed = uiState.global,
                        onRefresh = viewModel::refresh,
                        onLoadMore = viewModel::loadMore,
                        onOpenThread = onOpenThread,
                        onOpenProfile = onOpenProfile,
                        onFresh = viewModel::toggleFresh,
                        onReload = viewModel::toggleReload,
                        onBookmark = viewModel::toggleBookmark,
                        myUsername = myUsername,
                        onReactionToggle = onReactionToggle,
                        onPollVote = onPollVote,
                        onEditPost = onEditPost,
                        onDeletePost = onDeletePost,
                        onPlayGame = onOpenGame,
                        onOpenAttachment = openAttachment,
                    )
                }
                TimelineTab.FOLLOWING -> {
                    if (!uiState.isLoggedIn) {
                        LoginPrompt(
                            message = stringResource(R.string.following_login_required),
                            onLogin = onOpenAccount,
                        )
                    } else {
                        FeedContent(
                            feed = uiState.following,
                            onRefresh = viewModel::refresh,
                            onLoadMore = viewModel::loadMore,
                            onOpenThread = onOpenThread,
                            onOpenProfile = onOpenProfile,
                            onFresh = viewModel::toggleFresh,
                            onReload = viewModel::toggleReload,
                            onBookmark = viewModel::toggleBookmark,
                            myUsername = myUsername,
                            onReactionToggle = onReactionToggle,
                            onPollVote = onPollVote,
                            onEditPost = onEditPost,
                            onDeletePost = onDeletePost,
                            onPlayGame = onOpenGame,
                            onOpenAttachment = openAttachment,
                        )
                    }
                }
            }
        }
    }

    if (uiState.composerOpen) {
        ComposerSheet(
            text = uiState.composerText,
            attachments = uiState.composerAttachments,
            submitting = uiState.isPosting,
            error = uiState.composerError,
            onTextChange = viewModel::onComposerTextChange,
            onRemoveAttachment = viewModel::removeComposerFile,
            onPickFiles = {
                attachmentPicker.launch(
                    arrayOf("image/*", "audio/*", "video/*", "application/pdf"),
                )
            },
            onSubmit = viewModel::submitPost,
            onDismiss = viewModel::closeComposer,
        )
    }

    val editing = editTarget
    if (editing != null) {
        EditPostDialog(
            post = editing,
            onConfirm = { text ->
                viewModel.updatePost(editing.id, text)
                editTarget = null
            },
            onDismiss = { editTarget = null },
        )
    }

    val deleting = deleteTarget
    if (deleting != null) {
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(stringResource(R.string.timeline_delete_title)) },
            text = { Text(stringResource(R.string.timeline_delete_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deletePost(deleting.id)
                        deleteTarget = null
                    },
                ) {
                    Text(
                        text = stringResource(R.string.timeline_confirm_delete),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text(stringResource(R.string.timeline_cancel))
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FeedContent(
    feed: FeedPageState,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onOpenThread: (String) -> Unit,
    onOpenProfile: (String) -> Unit,
    onFresh: (String) -> Unit,
    onReload: (String) -> Unit,
    onBookmark: (String) -> Unit,
    myUsername: String?,
    onReactionToggle: (Post, String) -> Unit,
    onPollVote: (Post, String, String) -> Unit,
    onEditPost: (Post) -> Unit,
    onDeletePost: (Post) -> Unit,
    onPlayGame: (String) -> Unit,
    onOpenAttachment: (Attachment) -> Unit,
) {
    PullToRefreshBox(
        isRefreshing = feed.isRefreshing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize(),
    ) {
        when {
            feed.isLoading && feed.posts.isEmpty() -> LoadingState()
            feed.error != null && feed.posts.isEmpty() -> ErrorState(message = feed.error, onRetry = onRefresh)
            else -> {
                val listState = rememberLazyListState()
                val shouldLoadMore by remember {
                    derivedStateOf {
                        val info = listState.layoutInfo
                        val total = info.totalItemsCount
                        val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
                        total > 0 && lastVisible >= total - 4
                    }
                }
                LaunchedEffect(shouldLoadMore, feed.posts.size, feed.nextCursor) {
                    if (shouldLoadMore) onLoadMore()
                }
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 88.dp),
                ) {
                    if (feed.posts.isEmpty() && feed.loaded) {
                        item(key = "empty") {
                            Box(modifier = Modifier.fillParentMaxSize()) {
                                EmptyState(stringResource(R.string.timeline_empty))
                            }
                        }
                    }
                    items(feed.posts, key = { it.id }) { post ->
                        val isOwn = myUsername?.equals(post.username, ignoreCase = true) == true
                        Column {
                            PostCard(
                                post = post,
                                onClick = { onOpenThread(post.id) },
                                onProfileClick = onOpenProfile,
                                onReplyClick = { onOpenThread(post.id) },
                                onFreshClick = { onFresh(post.id) },
                                onReloadClick = { onReload(post.id) },
                                onBookmarkClick = { onBookmark(post.id) },
                                onReactionToggle = { emoji -> onReactionToggle(post, emoji) },
                                onPollVote = { pollId, optionId -> onPollVote(post, pollId, optionId) },
                                onPlayGame = if (post.payloadKey != null || post.swfKey != null) {
                                    { onPlayGame(post.id) }
                                } else {
                                    null
                                },
                                onEdit = if (isOwn) {
                                    { onEditPost(post) }
                                } else {
                                    null
                                },
                                onDelete = if (isOwn) {
                                    { onDeletePost(post) }
                                } else {
                                    null
                                },
                                onAttachmentClick = onOpenAttachment,
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                    if (feed.isLoadingMore) {
                        item(key = "loading_more") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                            }
                        }
                    } else if (feed.loadMoreError != null) {
                        item(key = "load_more_error") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                InlineError(feed.loadMoreError)
                                TextButton(onClick = onLoadMore) {
                                    Text(stringResource(R.string.action_retry))
                                }
                            }
                        }
                    } else if (feed.endReached && feed.posts.isNotEmpty()) {
                        item(key = "end") {
                            EndOfListText(modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EditPostDialog(
    post: Post,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by remember(post.id) { mutableStateOf(post.text) }
    val canSave = PostText.isValid(text) && text != post.text
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.action_edit)) },
        text = {
            Column {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier.fillMaxWidth(),
                    isError = text.length > PostText.MAX_LENGTH,
                    maxLines = 8,
                )
                Spacer(Modifier.size(4.dp))
                CounterText(count = text.length, max = PostText.MAX_LENGTH)
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(text) },
                enabled = canSave,
            ) {
                Text(stringResource(R.string.timeline_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.timeline_cancel))
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ComposerSheet(
    text: String,
    attachments: List<PendingAttachment>,
    submitting: Boolean,
    error: String?,
    onTextChange: (String) -> Unit,
    onRemoveAttachment: (String) -> Unit,
    onPickFiles: () -> Unit,
    onSubmit: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
                .imePadding(),
        ) {
            Text(
                text = stringResource(R.string.compose_title),
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.size(8.dp))
            OutlinedTextField(
                value = text,
                onValueChange = onTextChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 120.dp),
                placeholder = { Text(stringResource(R.string.compose_placeholder)) },
                enabled = !submitting,
                isError = text.length > PostText.MAX_LENGTH,
                maxLines = 8,
            )
            Spacer(Modifier.size(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onPickFiles,
                    enabled = !submitting,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_attach),
                        contentDescription = stringResource(R.string.timeline_attach),
                    )
                }
                Spacer(Modifier.weight(1f))
                if (submitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.timeline_uploading),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (attachments.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (attachment in attachments) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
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
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            IconButton(
                                onClick = { onRemoveAttachment(attachment.uri) },
                                enabled = !submitting,
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = stringResource(R.string.timeline_remove_attachment),
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.size(4.dp))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CounterText(count = text.length, max = PostText.MAX_LENGTH)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onDismiss, enabled = !submitting) {
                    Text(stringResource(R.string.action_cancel))
                }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = onSubmit,
                    enabled = PostText.isValid(text) && !submitting,
                ) {
                    if (submitting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    } else {
                        Text(stringResource(R.string.action_compose))
                    }
                }
            }
            if (error != null) {
                Spacer(Modifier.size(4.dp))
                InlineError(error)
            }
        }
    }
}
