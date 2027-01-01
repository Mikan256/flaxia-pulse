package io.github.mikan256.flaxiapulse.ui.profile

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import io.github.mikan256.flaxiapulse.R
import io.github.mikan256.flaxiapulse.data.api.Post
import io.github.mikan256.flaxiapulse.data.api.User
import io.github.mikan256.flaxiapulse.ui.components.CounterText
import io.github.mikan256.flaxiapulse.ui.components.EndOfListText
import io.github.mikan256.flaxiapulse.ui.components.ErrorState
import io.github.mikan256.flaxiapulse.ui.components.FlaxiaCardShape
import io.github.mikan256.flaxiapulse.ui.components.FlaxiaDialogShape
import io.github.mikan256.flaxiapulse.ui.components.FlaxiaInputShape
import io.github.mikan256.flaxiapulse.ui.components.FlaxiaPillShape
import io.github.mikan256.flaxiapulse.ui.components.InlineError
import io.github.mikan256.flaxiapulse.ui.components.LoadingState
import io.github.mikan256.flaxiapulse.ui.components.PostCard
import io.github.mikan256.flaxiapulse.ui.components.UserAvatar
import io.github.mikan256.flaxiapulse.ui.components.UserIdentityRow
import io.github.mikan256.flaxiapulse.util.MediaUrls
import io.github.mikan256.flaxiapulse.util.PostText
import io.github.mikan256.flaxiapulse.util.formatCount

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    viewModel: ProfileViewModel,
    onBack: () -> Unit,
    onOpenThread: (String) -> Unit,
    onOpenGame: (String) -> Unit = {},
    onOpenProfile: (String) -> Unit = {},
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val user = uiState.user

    LaunchedEffect(uiState.message) {
        val message = uiState.message ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.consumeMessage()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = user?.username?.takeIf { it.isNotBlank() }?.let { "@$it" }
                            ?: stringResource(R.string.profile_title),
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
        Box(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            when {
                uiState.isLoading && user == null -> LoadingState()
                uiState.error != null && user == null -> ErrorState(
                    message = uiState.error.orEmpty(),
                    onRetry = viewModel::load,
                )
                user != null -> PullToRefreshBox(
                    isRefreshing = uiState.isRefreshing,
                    onRefresh = viewModel::refresh,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    ProfileContent(
                        user = user,
                        uiState = uiState,
                        viewModel = viewModel,
                        onOpenThread = onOpenThread,
                        onOpenGame = onOpenGame,
                        onOpenProfile = onOpenProfile,
                    )
                }
            }
        }
    }

    val followListKind = uiState.followListKind
    if (followListKind != null) {
        ProfileFollowListSheet(
            kind = followListKind,
            users = uiState.followListUsers,
            isLoading = uiState.followListLoading,
            error = uiState.followListError,
            actionError = uiState.followListActionError,
            hasMore = uiState.followListHasMore,
            isLoadingMore = uiState.followListLoadingMore,
            loadMoreError = uiState.followListLoadMoreError,
            pendingUsernames = uiState.followListPendingUsernames,
            currentUsername = uiState.currentUsername,
            onSelectKind = viewModel::openFollowList,
            onRetry = viewModel::refreshFollowList,
            onLoadMore = viewModel::loadMoreFollowList,
            onToggleFollow = viewModel::toggleFollowInList,
            onDismiss = viewModel::closeFollowList,
            onOpenProfile = { targetUsername ->
                viewModel.closeFollowList()
                if (!targetUsername.equals(user?.username, ignoreCase = true)) {
                    onOpenProfile(targetUsername)
                }
            },
        )
    }
}

@Composable
private fun ProfileContent(
    user: User,
    uiState: ProfileUiState,
    viewModel: ProfileViewModel,
    onOpenThread: (String) -> Unit,
    onOpenGame: (String) -> Unit,
    onOpenProfile: (String) -> Unit,
) {
    val context = LocalContext.current
    val currentUsername = uiState.currentUsername
    var editTarget by remember { mutableStateOf<Post?>(null) }
    var deleteTarget by remember { mutableStateOf<Post?>(null) }
    var blockConfirmVisible by remember(user.username) { mutableStateOf(false) }
    val isBlocked = user.isBlocked == true
    val listState = rememberLazyListState()
    val shouldLoadMore by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val total = info.totalItemsCount
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            total > 0 && lastVisible >= total - 4
        }
    }
    LaunchedEffect(shouldLoadMore, uiState.posts.size, uiState.nextCursor, isBlocked) {
        if (shouldLoadMore && !isBlocked) viewModel.loadMore()
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        item(key = "header") {
            Column {
                ProfileHeader(
                    user = user,
                    uiState = uiState,
                    onToggleFollow = viewModel::toggleFollow,
                    onOpenFollowList = viewModel::openFollowList,
                    onBlockClick = {
                        if (uiState.isLoggedIn) {
                            blockConfirmVisible = true
                        } else {
                            viewModel.toggleBlock()
                        }
                    },
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
        if (isBlocked) {
            item(key = "blocked_posts") {
                Text(
                    text = stringResource(R.string.profile_blocked_posts_hidden),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 40.dp),
                )
            }
        } else if (uiState.isPostsLoading && uiState.posts.isEmpty()) {
            item(key = "posts_loading") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(28.dp),
                        strokeWidth = 3.dp,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        } else if (uiState.postsError != null && uiState.posts.isEmpty()) {
            item(key = "posts_error") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    InlineError(uiState.postsError)
                    TextButton(onClick = viewModel::retryPosts) {
                        Text(stringResource(R.string.action_retry))
                    }
                }
            }
        } else if (uiState.posts.isEmpty() && !uiState.isPostsLoading) {
            item(key = "posts_empty") {
                Text(
                    text = stringResource(R.string.profile_posts_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 40.dp),
                )
            }
        } else {
            items(uiState.posts, key = { it.id }) { post ->
                val isOwnPost = currentUsername != null &&
                    currentUsername.equals(post.username, ignoreCase = true)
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
                            { editTarget = post }
                        } else {
                            null
                        },
                        onDelete = if (isOwnPost) {
                            { deleteTarget = post }
                        } else {
                            null
                        },
                        onAttachmentClick = { attachment ->
                            MediaUrls.attachmentUrl(attachment)?.let { url ->
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                }
                            }
                        },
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
                            color = MaterialTheme.colorScheme.primary,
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
                        TextButton(onClick = viewModel::retryPosts) {
                            Text(stringResource(R.string.action_retry))
                        }
                    }
                }
            } else if (uiState.endReached && uiState.posts.isNotEmpty()) {
                item(key = "end") {
                    EndOfListText()
                }
            }
        }
    }

    editTarget?.let { post ->
        EditPostDialog(
            post = post,
            onDismiss = { editTarget = null },
            onSave = { text ->
                editTarget = null
                viewModel.updatePost(post.id, text)
            },
        )
    }
    deleteTarget?.let { post ->
        DeletePostDialog(
            onDismiss = { deleteTarget = null },
            onConfirm = {
                deleteTarget = null
                viewModel.deletePost(post.id)
            },
        )
    }
    if (blockConfirmVisible && !isBlocked && user.username.isNotBlank()) {
        AlertDialog(
            onDismissRequest = {
                if (!uiState.isBlockPending) blockConfirmVisible = false
            },
            title = {
                Text(
                    text = stringResource(
                        R.string.profile_block_confirm_title,
                        "@${user.username}",
                    ),
                    style = MaterialTheme.typography.titleLarge,
                )
            },
            text = {
                Text(stringResource(R.string.profile_block_confirm_message))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        blockConfirmVisible = false
                        viewModel.blockUser()
                    },
                    enabled = !uiState.isBlockPending,
                ) {
                    Text(
                        text = stringResource(R.string.profile_block),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { blockConfirmVisible = false },
                    enabled = !uiState.isBlockPending,
                ) {
                    Text(stringResource(R.string.profile_cancel))
                }
            },
            shape = FlaxiaDialogShape,
            containerColor = MaterialTheme.colorScheme.surface,
        )
    } else if (blockConfirmVisible && isBlocked && user.username.isNotBlank()) {
        AlertDialog(
            onDismissRequest = {
                if (!uiState.isBlockPending) blockConfirmVisible = false
            },
            title = {
                Text(
                    text = stringResource(
                        R.string.profile_unblock_confirm_title,
                        "@${user.username}",
                    ),
                    style = MaterialTheme.typography.titleLarge,
                )
            },
            text = {
                Text(stringResource(R.string.profile_unblock_confirm_message))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        blockConfirmVisible = false
                        viewModel.unblockUser()
                    },
                    enabled = !uiState.isBlockPending,
                ) {
                    Text(stringResource(R.string.profile_unblock))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { blockConfirmVisible = false },
                    enabled = !uiState.isBlockPending,
                ) {
                    Text(stringResource(R.string.profile_cancel))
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 120.dp),
                    shape = FlaxiaInputShape,
                    isError = text.length > PostText.MAX_LENGTH,
                    maxLines = 8,
                )
                Spacer(Modifier.height(6.dp))
                CounterText(count = text.length, max = PostText.MAX_LENGTH)
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(text) },
                enabled = PostText.isValid(text),
                shape = FlaxiaPillShape,
            ) {
                Text(stringResource(R.string.profile_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.profile_cancel))
            }
        },
        shape = FlaxiaDialogShape,
        containerColor = MaterialTheme.colorScheme.surface,
    )
}

@Composable
private fun DeletePostDialog(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.profile_delete_title),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = { Text(stringResource(R.string.profile_delete_message)) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    text = stringResource(R.string.profile_confirm_delete),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.profile_cancel))
            }
        },
        shape = FlaxiaDialogShape,
        containerColor = MaterialTheme.colorScheme.surface,
    )
}

private val PROFILE_COVER_HEIGHT = 160.dp
private val PROFILE_AVATAR_OUTER_SIZE = 102.dp
private val PROFILE_AVATAR_SIZE = 96.dp
private val PROFILE_AVATAR_OVERLAP = 51.dp

@Composable
private fun ProfileHeader(
    user: User,
    uiState: ProfileUiState,
    onToggleFollow: () -> Unit,
    onOpenFollowList: (ProfileFollowListKind) -> Unit,
    onBlockClick: () -> Unit,
) {
    val headerImageUrl = remember(user.headerKey) {
        user.headerKey?.takeIf { it.isNotBlank() }?.let { MediaUrls.headerUrl(it) }
    }
    val frozenNoticeLabel = stringResource(R.string.profile_frozen_notice)
    val frozenNotice = remember(frozenNoticeLabel, user.frozen, user.frozenReason) {
        if (user.frozen == true) {
            buildString {
                append(frozenNoticeLabel)
                val reason = user.frozenReason
                if (!reason.isNullOrBlank()) {
                    append(": ")
                    append(reason)
                }
            }
        } else {
            null
        }
    }
    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(PROFILE_COVER_HEIGHT + PROFILE_AVATAR_OVERLAP),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(PROFILE_COVER_HEIGHT),
            ) {
                if (headerImageUrl != null) {
                    AsyncImage(
                        model = headerImageUrl,
                        contentDescription = stringResource(R.string.profile_header_content_description),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.primaryContainer,
                                        MaterialTheme.colorScheme.secondaryContainer,
                                    ),
                                ),
                            ),
                    )
                }
                HorizontalDivider(
                    modifier = Modifier.align(Alignment.BottomCenter),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 20.dp)
                    .size(PROFILE_AVATAR_OUTER_SIZE)
                    .shadow(3.dp, CircleShape, clip = false)
                    .background(MaterialTheme.colorScheme.surface, CircleShape)
                    .padding(3.dp),
            ) {
                UserAvatar(
                    avatarKey = user.avatarKey,
                    username = user.username,
                    displayName = user.displayName,
                    size = PROFILE_AVATAR_SIZE,
                    badgeType = user.badgeType,
                )
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
        ) {
            Spacer(Modifier.height(10.dp))
            UserIdentityRow(
                displayName = user.displayName,
                username = user.username,
                nameColor = user.nameColor,
                badgeType = user.badgeType,
                titleName = user.titleName,
                titleNameJa = user.titleNameJa,
                nameStyle = MaterialTheme.typography.titleLarge,
            )
            Spacer(Modifier.size(3.dp))
            Text(
                text = "@${user.username}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!user.bio.isNullOrBlank()) {
                Spacer(Modifier.size(12.dp))
                Text(
                    text = user.bio,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            if (frozenNotice != null) {
                Spacer(Modifier.size(8.dp))
                Text(
                    text = frozenNotice,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Spacer(Modifier.size(16.dp))
            ProfileStatsRow(user = user, onOpenFollowList = onOpenFollowList)
            val isSelf = uiState.currentUsername != null &&
                uiState.currentUsername.equals(user.username, ignoreCase = true)
            if (!isSelf && user.username.isNotBlank()) {
                Spacer(Modifier.size(14.dp))
                val isBlocked = user.isBlocked == true
                if (isBlocked) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = FlaxiaCardShape,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = stringResource(R.string.profile_blocked_notice),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.size(10.dp))
                            OutlinedButton(
                                onClick = onBlockClick,
                                enabled = !uiState.isBlockPending,
                                shape = FlaxiaPillShape,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 44.dp),
                            ) {
                                if (uiState.isBlockPending) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                } else {
                                    Text(
                                        text = stringResource(R.string.profile_unblock),
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (uiState.isFollowing) {
                            OutlinedButton(
                                onClick = onToggleFollow,
                                enabled = !uiState.followSubmitting && !uiState.isBlockPending,
                                shape = FlaxiaPillShape,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 44.dp),
                            ) {
                                if (uiState.followSubmitting) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                } else {
                                    Text(
                                        text = stringResource(R.string.action_following),
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                            }
                        } else {
                            Button(
                                onClick = onToggleFollow,
                                enabled = !uiState.followSubmitting && !uiState.isBlockPending,
                                shape = FlaxiaPillShape,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 44.dp),
                            ) {
                                if (uiState.followSubmitting) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                    )
                                } else {
                                    Text(stringResource(R.string.action_follow))
                                }
                            }
                        }
                        OutlinedButton(
                            onClick = onBlockClick,
                            enabled = !uiState.isBlockPending && !uiState.followSubmitting,
                            shape = FlaxiaPillShape,
                            border = BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.error.copy(alpha = 0.55f),
                            ),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error,
                                disabledContentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
                            ),
                            modifier = Modifier
                                .weight(0.8f)
                                .heightIn(min = 44.dp),
                        ) {
                            if (uiState.isBlockPending) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            } else {
                                Text(
                                    text = stringResource(R.string.profile_block),
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                    }
                }
                if (uiState.blockError != null) {
                    Spacer(Modifier.size(8.dp))
                    InlineError(uiState.blockError)
                }
            }
            Spacer(Modifier.size(18.dp))
        }
    }
}

@Composable
private fun ProfileStatsRow(
    user: User,
    onOpenFollowList: (ProfileFollowListKind) -> Unit,
) {
    val followingText = remember(user.followingCount) { formatCount(user.followingCount) }
    val followersText = remember(user.followersCount) { formatCount(user.followersCount) }
    val postsText = remember(user.postsCount) { formatCount(user.postsCount) }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = FlaxiaCardShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ProfileStatItem(
                value = followingText,
                label = stringResource(R.string.profile_stat_following),
                modifier = Modifier.weight(1f),
                onClick = { onOpenFollowList(ProfileFollowListKind.FOLLOWING) },
                statContentDescription = stringResource(
                    R.string.profile_following_stat_content_description,
                    followingText,
                ),
            )
            VerticalDivider(
                modifier = Modifier.height(28.dp),
                color = MaterialTheme.colorScheme.outlineVariant,
            )
            ProfileStatItem(
                value = followersText,
                label = stringResource(R.string.profile_stat_followers),
                modifier = Modifier.weight(1f),
                onClick = { onOpenFollowList(ProfileFollowListKind.FOLLOWERS) },
                statContentDescription = stringResource(
                    R.string.profile_followers_stat_content_description,
                    followersText,
                ),
            )
            VerticalDivider(
                modifier = Modifier.height(28.dp),
                color = MaterialTheme.colorScheme.outlineVariant,
            )
            ProfileStatItem(
                value = postsText,
                label = stringResource(R.string.profile_stat_posts),
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun ProfileStatItem(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    statContentDescription: String? = null,
) {
    val clickModifier = if (onClick != null) {
        Modifier.clickable(role = Role.Button, onClick = onClick)
    } else {
        Modifier
    }
    val descriptionModifier = if (statContentDescription != null) {
        Modifier.semantics { contentDescription = statContentDescription }
    } else {
        Modifier
    }
    Column(
        modifier = modifier
            .then(clickModifier)
            .then(descriptionModifier)
            .padding(horizontal = 4.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
        Spacer(Modifier.size(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}
