package io.github.mikan256.flaxiapulse.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.mikan256.flaxiapulse.R
import io.github.mikan256.flaxiapulse.data.api.User
import io.github.mikan256.flaxiapulse.ui.components.EndOfListText
import io.github.mikan256.flaxiapulse.ui.components.ErrorState
import io.github.mikan256.flaxiapulse.ui.components.InlineError
import io.github.mikan256.flaxiapulse.ui.components.LoadingState
import io.github.mikan256.flaxiapulse.ui.components.PostCard
import io.github.mikan256.flaxiapulse.ui.components.UserAvatar
import io.github.mikan256.flaxiapulse.ui.components.UserIdentityRow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    viewModel: ProfileViewModel,
    onBack: () -> Unit,
    onOpenThread: (String) -> Unit,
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
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = user?.username?.takeIf { it.isNotBlank() }?.let { "@$it" }
                            ?: stringResource(R.string.profile_title),
                    )
                },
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
                user != null -> ProfileContent(
                    user = user,
                    uiState = uiState,
                    viewModel = viewModel,
                    onOpenThread = onOpenThread,
                )
            }
        }
    }
}

@Composable
private fun ProfileContent(
    user: User,
    uiState: ProfileUiState,
    viewModel: ProfileViewModel,
    onOpenThread: (String) -> Unit,
) {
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
        item(key = "header") {
            Column {
                ProfileHeader(
                    user = user,
                    uiState = uiState,
                    onToggleFollow = viewModel::toggleFollow,
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
        if (uiState.isPostsLoading && uiState.posts.isEmpty()) {
            item(key = "posts_loading") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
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
                    modifier = Modifier.padding(24.dp),
                )
            }
        } else {
            items(uiState.posts, key = { it.id }) { post ->
                Column {
                    PostCard(
                        post = post,
                        onClick = { onOpenThread(post.id) },
                        onProfileClick = {},
                        onReplyClick = { onOpenThread(post.id) },
                        onFreshClick = { viewModel.toggleFresh(post.id) },
                        onReloadClick = { viewModel.toggleReload(post.id) },
                        onBookmarkClick = { viewModel.toggleBookmark(post.id) },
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
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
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
                    EndOfListText(modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun ProfileHeader(
    user: User,
    uiState: ProfileUiState,
    onToggleFollow: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            UserAvatar(
                avatarKey = user.avatarKey,
                username = user.username,
                displayName = user.displayName,
                size = 72.dp,
            )
            Spacer(Modifier.size(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                UserIdentityRow(
                    displayName = user.displayName,
                    username = user.username,
                    nameColor = user.nameColor,
                    badgeType = user.badgeType,
                    titleName = user.titleName,
                    titleNameJa = user.titleNameJa,
                    nameStyle = MaterialTheme.typography.titleMedium,
                )
                Spacer(Modifier.size(2.dp))
                Text(
                    text = "@${user.username}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (!user.bio.isNullOrBlank()) {
            Spacer(Modifier.size(10.dp))
            Text(
                text = user.bio,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        if (user.frozen == true) {
            Spacer(Modifier.size(8.dp))
            Text(
                text = buildString {
                    append("このアカウントは凍結されています")
                    val reason = user.frozenReason
                    if (!reason.isNullOrBlank()) {
                        append(": ")
                        append(reason)
                    }
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        Spacer(Modifier.size(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(
                text = stringResource(R.string.following_count_format, user.followingCount),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(R.string.followers_count_format, user.followersCount),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(R.string.posts_count_format, user.postsCount),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val isSelf = uiState.currentUsername != null &&
            uiState.currentUsername.equals(user.username, ignoreCase = true)
        if (!isSelf && user.username.isNotBlank()) {
            Spacer(Modifier.size(12.dp))
            if (uiState.isFollowing) {
                OutlinedButton(
                    onClick = onToggleFollow,
                    enabled = !uiState.followSubmitting,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (uiState.followSubmitting) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Text(stringResource(R.string.action_following), fontWeight = FontWeight.Medium)
                    }
                }
            } else {
                Button(
                    onClick = onToggleFollow,
                    enabled = !uiState.followSubmitting,
                    modifier = Modifier.fillMaxWidth(),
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
        }
    }
}
