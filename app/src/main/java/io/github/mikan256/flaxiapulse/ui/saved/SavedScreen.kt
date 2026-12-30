package io.github.mikan256.flaxiapulse.ui.saved

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavedScreen(
    viewModel: SavedViewModel,
    onBack: () -> Unit,
    onOpenThread: (String) -> Unit,
    onOpenProfile: (String) -> Unit,
    onOpenGame: (String) -> Unit,
    onOpenAccount: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val authState by viewModel.authState.collectAsStateWithLifecycle()
    val currentUsername = (authState as? AuthState.LoggedIn)?.user?.username
    val snackbarHostState = remember { SnackbarHostState() }
    var editingPost by remember { mutableStateOf<Post?>(null) }
    var deletingPost by remember { mutableStateOf<Post?>(null) }

    LaunchedEffect(uiState.message) {
        val message = uiState.message ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.consumeMessage()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.saved_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
                actions = {
                    if (uiState.isLoggedIn) {
                        IconButton(onClick = viewModel::refresh) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = stringResource(R.string.action_refresh),
                            )
                        }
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
        Box(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            when {
                authState is AuthState.Loading -> LoadingState()
                !uiState.isLoggedIn -> LoginPrompt(
                    message = stringResource(R.string.saved_login_required),
                    onLogin = onOpenAccount,
                )
                else -> Column(modifier = Modifier.fillMaxSize()) {
                    PrimaryTabRow(
                        selectedTabIndex = uiState.selectedTab.ordinal,
                        containerColor = MaterialTheme.colorScheme.background,
                        divider = { HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant) },
                    ) {
                        SavedTab.entries.forEach { tab ->
                            Tab(
                                selected = uiState.selectedTab == tab,
                                onClick = { viewModel.selectTab(tab) },
                                text = {
                                    Text(
                                        stringResource(
                                            if (tab == SavedTab.BOOKMARKS) {
                                                R.string.saved_tab_bookmarks
                                            } else {
                                                R.string.saved_tab_fresh
                                            },
                                        ),
                                    )
                                },
                                selectedContentColor = MaterialTheme.colorScheme.primary,
                                unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    ) {
                        SavedContent(
                            uiState = uiState,
                            currentUsername = currentUsername,
                            viewModel = viewModel,
                            onOpenThread = onOpenThread,
                            onOpenProfile = onOpenProfile,
                            onOpenGame = onOpenGame,
                            onEditPost = { editingPost = it },
                            onDeletePost = { deletingPost = it },
                        )
                    }
                }
            }
        }
    }

    editingPost?.let { post ->
        EditPostDialog(
            post = post,
            onDismiss = { editingPost = null },
            onSave = { text ->
                viewModel.updatePost(post.id, text)
                editingPost = null
            },
        )
    }
    deletingPost?.let { post ->
        AlertDialog(
            onDismissRequest = { deletingPost = null },
            title = { Text(stringResource(R.string.saved_delete_title)) },
            text = { Text(stringResource(R.string.saved_delete_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deletePost(post.id)
                        deletingPost = null
                    },
                ) {
                    Text(
                        text = stringResource(R.string.saved_confirm_delete),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingPost = null }) {
                    Text(stringResource(R.string.saved_cancel))
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SavedContent(
    uiState: SavedUiState,
    currentUsername: String?,
    viewModel: SavedViewModel,
    onOpenThread: (String) -> Unit,
    onOpenProfile: (String) -> Unit,
    onOpenGame: (String) -> Unit,
    onEditPost: (Post) -> Unit,
    onDeletePost: (Post) -> Unit,
) {
    val context = LocalContext.current
    val openAttachment: (Attachment) -> Unit = { attachment ->
        MediaUrls.attachmentUrl(attachment)?.let { url ->
            runCatching {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                context.startActivity(intent)
            }
        }
    }

    PullToRefreshBox(
        isRefreshing = uiState.isRefreshing,
        onRefresh = viewModel::refresh,
        modifier = Modifier.fillMaxSize(),
    ) {
        when {
            uiState.isLoading && uiState.posts.isEmpty() -> LoadingState()
            uiState.error != null && uiState.posts.isEmpty() -> ErrorState(
                message = uiState.error.orEmpty(),
                onRetry = viewModel::load,
            )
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
                LaunchedEffect(shouldLoadMore, uiState.posts.size, uiState.nextCursor) {
                    if (shouldLoadMore) viewModel.loadMore()
                }
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 24.dp),
                ) {
                    if (uiState.posts.isEmpty() && uiState.loaded) {
                        item(key = "empty") {
                            Box(modifier = Modifier.fillParentMaxSize()) {
                                EmptyState(
                                    stringResource(
                                        if (uiState.selectedTab == SavedTab.BOOKMARKS) {
                                            R.string.saved_empty_bookmarks
                                        } else {
                                            R.string.saved_empty_fresh
                                        },
                                    ),
                                )
                            }
                        }
                    }
                    items(uiState.posts, key = { it.id }) { post ->
                        val isOwnPost = !currentUsername.isNullOrBlank() &&
                            post.username.equals(currentUsername, ignoreCase = true)
                        Column {
                            PostCard(
                                post = post,
                                onClick = { onOpenThread(post.id) },
                                onProfileClick = onOpenProfile,
                                onReplyClick = { onOpenThread(post.id) },
                                onFreshClick = { viewModel.toggleFresh(post.id) },
                                onReloadClick = { viewModel.toggleReload(post.id) },
                                onBookmarkClick = { viewModel.toggleBookmark(post.id) },
                                onReactionToggle = { emoji -> viewModel.toggleReaction(post, emoji) },
                                onPollVote = { pollId, optionId ->
                                    viewModel.votePoll(post.id, pollId, optionId)
                                },
                                onPlayGame = if (post.payloadKey != null || post.swfKey != null) {
                                    { onOpenGame(post.id) }
                                } else {
                                    null
                                },
                                onEdit = if (isOwnPost) {
                                    { onEditPost(post) }
                                } else {
                                    null
                                },
                                onDelete = if (isOwnPost) {
                                    { onDeletePost(post) }
                                } else {
                                    null
                                },
                                onAttachmentClick = openAttachment,
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                    if (uiState.isLoadingMore) {
                        item(key = "loading_more") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(24.dp),
                                    strokeWidth = 2.dp,
                                )
                            }
                        }
                    } else if (uiState.loadMoreError != null) {
                        item(key = "load_more_error") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                InlineError(uiState.loadMoreError)
                                TextButton(onClick = viewModel::loadMore) {
                                    Text(stringResource(R.string.action_retry))
                                }
                            }
                        }
                    } else if (uiState.endReached && uiState.posts.isNotEmpty()) {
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
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var text by remember(post.id) { mutableStateOf(post.text) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.saved_edit_title)) },
        text = {
            Column {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 120.dp),
                    isError = text.length > PostText.MAX_LENGTH,
                    maxLines = 8,
                )
                Spacer(Modifier.size(4.dp))
                CounterText(count = text.length, max = PostText.MAX_LENGTH)
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(text) },
                enabled = PostText.isValid(text),
            ) {
                Text(stringResource(R.string.saved_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.saved_cancel))
            }
        },
    )
}
