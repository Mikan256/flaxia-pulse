package io.github.mikan256.flaxiapulse.ui.search

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.mikan256.flaxiapulse.R
import io.github.mikan256.flaxiapulse.data.api.Attachment
import io.github.mikan256.flaxiapulse.data.api.Post
import io.github.mikan256.flaxiapulse.data.api.User
import io.github.mikan256.flaxiapulse.data.auth.AuthState
import io.github.mikan256.flaxiapulse.ui.components.CounterText
import io.github.mikan256.flaxiapulse.ui.components.EmptyState
import io.github.mikan256.flaxiapulse.ui.components.EndOfListText
import io.github.mikan256.flaxiapulse.ui.components.ErrorState
import io.github.mikan256.flaxiapulse.ui.components.LoadingState
import io.github.mikan256.flaxiapulse.ui.components.PostCard
import io.github.mikan256.flaxiapulse.ui.components.UserAvatar
import io.github.mikan256.flaxiapulse.ui.components.UserIdentityRow
import io.github.mikan256.flaxiapulse.util.MediaUrls
import io.github.mikan256.flaxiapulse.util.PostText

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    viewModel: SearchViewModel,
    onBack: () -> Unit,
    onOpenThread: (String) -> Unit,
    onOpenProfile: (String) -> Unit,
    onOpenGame: (String) -> Unit,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val authState by viewModel.authState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val currentUsername = (authState as? AuthState.LoggedIn)?.user?.username

    var editingPostId by remember { mutableStateOf<String?>(null) }
    var editingText by remember { mutableStateOf("") }
    var deletingPostId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(uiState.message) {
        val message = uiState.message ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.consumeMessage()
    }

    val openEdit: (Post) -> Unit = { post ->
        editingPostId = post.id
        editingText = post.text
    }
    val openDelete: (Post) -> Unit = { post ->
        deletingPostId = post.id
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.search_title)) },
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
                .fillMaxSize(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = uiState.query,
                    onValueChange = viewModel::onQueryChange,
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.search_placeholder)) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                        )
                    },
                    trailingIcon = {
                        if (uiState.query.isNotEmpty()) {
                            IconButton(onClick = { viewModel.onQueryChange("") }) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = stringResource(R.string.search_clear),
                                )
                            }
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = {
                            viewModel.search()
                            keyboardController?.hide()
                        },
                    ),
                )
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        viewModel.search()
                        keyboardController?.hide()
                    },
                ) {
                    Text(stringResource(R.string.search_action))
                }
            }
            PrimaryTabRow(
                selectedTabIndex = uiState.selectedTab.ordinal,
                containerColor = MaterialTheme.colorScheme.background,
                divider = { HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant) },
            ) {
                SearchTab.entries.forEach { tab ->
                    Tab(
                        selected = uiState.selectedTab == tab,
                        onClick = { viewModel.selectTab(tab) },
                        text = { Text(stringResource(tab.labelRes())) },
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
                val error = uiState.error
                when {
                    uiState.isLoading -> LoadingState()
                    error != null -> ErrorState(
                        message = error,
                        onRetry = viewModel::search,
                    )
                    !uiState.hasSearched -> SearchHint(tab = uiState.selectedTab)
                    else -> when (uiState.selectedTab) {
                        SearchTab.POSTS -> PostsTab(
                            posts = uiState.posts,
                            emptyText = stringResource(R.string.search_empty),
                            currentUsername = currentUsername,
                            viewModel = viewModel,
                            onOpenThread = onOpenThread,
                            onOpenProfile = onOpenProfile,
                            onOpenGame = onOpenGame,
                            onEdit = openEdit,
                            onDelete = openDelete,
                        )

                        SearchTab.USERS -> UsersTab(
                            users = uiState.users,
                            onOpenProfile = onOpenProfile,
                        )

                        SearchTab.TAGS -> TagPostsTab(
                            uiState = uiState,
                            currentUsername = currentUsername,
                            viewModel = viewModel,
                            onOpenThread = onOpenThread,
                            onOpenProfile = onOpenProfile,
                            onOpenGame = onOpenGame,
                            onEdit = openEdit,
                            onDelete = openDelete,
                        )

                        SearchTab.GAMES -> PostsTab(
                            posts = uiState.games,
                            emptyText = stringResource(R.string.search_no_games),
                            currentUsername = currentUsername,
                            viewModel = viewModel,
                            onOpenThread = onOpenThread,
                            onOpenProfile = onOpenProfile,
                            onOpenGame = onOpenGame,
                            onEdit = openEdit,
                            onDelete = openDelete,
                        )
                    }
                }
            }
        }
    }

    val editId = editingPostId
    if (editId != null) {
        AlertDialog(
            onDismissRequest = { editingPostId = null },
            title = { Text(stringResource(R.string.search_edit_title)) },
            text = {
                Column {
                    OutlinedTextField(
                        value = editingText,
                        onValueChange = { editingText = it },
                        modifier = Modifier.fillMaxWidth(),
                        isError = editingText.length > PostText.MAX_LENGTH,
                        maxLines = 6,
                    )
                    Spacer(Modifier.size(4.dp))
                    CounterText(count = editingText.length, max = PostText.MAX_LENGTH)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        editingPostId = null
                        viewModel.updatePost(editId, editingText)
                    },
                    enabled = PostText.isValid(editingText),
                ) {
                    Text(stringResource(R.string.search_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { editingPostId = null }) {
                    Text(stringResource(R.string.search_cancel))
                }
            },
        )
    }

    val deleteId = deletingPostId
    if (deleteId != null) {
        AlertDialog(
            onDismissRequest = { deletingPostId = null },
            title = { Text(stringResource(R.string.search_delete_title)) },
            text = { Text(stringResource(R.string.search_delete_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        deletingPostId = null
                        viewModel.deletePost(deleteId)
                    },
                ) {
                    Text(
                        text = stringResource(R.string.search_confirm_delete),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingPostId = null }) {
                    Text(stringResource(R.string.search_cancel))
                }
            },
        )
    }
}

private fun SearchTab.labelRes(): Int = when (this) {
    SearchTab.POSTS -> R.string.search_tab_posts
    SearchTab.USERS -> R.string.search_tab_users
    SearchTab.TAGS -> R.string.search_tab_tags
    SearchTab.GAMES -> R.string.search_tab_games
}

@Composable
private fun SearchHint(tab: SearchTab) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = stringResource(R.string.search_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (tab == SearchTab.TAGS) {
                Spacer(Modifier.size(8.dp))
                Text(
                    text = stringResource(R.string.search_tag_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun PostsTab(
    posts: List<Post>,
    emptyText: String,
    currentUsername: String?,
    viewModel: SearchViewModel,
    onOpenThread: (String) -> Unit,
    onOpenProfile: (String) -> Unit,
    onOpenGame: (String) -> Unit,
    onEdit: (Post) -> Unit,
    onDelete: (Post) -> Unit,
) {
    if (posts.isEmpty()) {
        EmptyState(text = emptyText)
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        items(posts, key = { it.id }) { post ->
            Column {
                SearchPostCard(
                    post = post,
                    currentUsername = currentUsername,
                    viewModel = viewModel,
                    onOpenThread = onOpenThread,
                    onOpenProfile = onOpenProfile,
                    onOpenGame = onOpenGame,
                    onEdit = onEdit,
                    onDelete = onDelete,
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
    }
}

@Composable
private fun UsersTab(
    users: List<User>,
    onOpenProfile: (String) -> Unit,
) {
    if (users.isEmpty()) {
        EmptyState(text = stringResource(R.string.search_no_users))
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        items(users, key = { it.id.ifBlank { it.username } }) { user ->
            UserRow(user = user, onClick = { onOpenProfile(user.username) })
        }
    }
}

@Composable
private fun UserRow(
    user: User,
    onClick: () -> Unit,
) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            UserAvatar(
                avatarKey = user.avatarKey,
                username = user.username,
                displayName = user.displayName,
                size = 44.dp,
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                UserIdentityRow(
                    displayName = user.displayName,
                    username = user.username,
                    nameColor = user.nameColor,
                    badgeType = user.badgeType,
                    titleName = user.titleName,
                    titleNameJa = user.titleNameJa,
                    nameStyle = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.size(2.dp))
                Text(
                    text = "@${user.username}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!user.bio.isNullOrBlank()) {
                    Spacer(Modifier.size(4.dp))
                    Text(
                        text = user.bio,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun TagPostsTab(
    uiState: SearchUiState,
    currentUsername: String?,
    viewModel: SearchViewModel,
    onOpenThread: (String) -> Unit,
    onOpenProfile: (String) -> Unit,
    onOpenGame: (String) -> Unit,
    onEdit: (Post) -> Unit,
    onDelete: (Post) -> Unit,
) {
    val tag = uiState.tag
    if (tag == null) {
        EmptyState(text = stringResource(R.string.search_no_tag_posts))
        return
    }
    val listState = rememberLazyListState()
    val shouldLoadMore by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val total = info.totalItemsCount
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            total > 0 && lastVisible >= total - 4
        }
    }
    LaunchedEffect(shouldLoadMore, uiState.tagPosts.size, uiState.tagNextCursor) {
        if (shouldLoadMore) viewModel.loadMoreTagPosts()
    }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        item(key = "tag_header") {
            Text(
                text = stringResource(R.string.search_tag_header, tag),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            )
        }
        if (uiState.tagPosts.isEmpty()) {
            item(key = "tag_empty") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.search_no_tag_posts),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            items(uiState.tagPosts, key = { it.id }) { post ->
                Column {
                    SearchPostCard(
                        post = post,
                        currentUsername = currentUsername,
                        viewModel = viewModel,
                        onOpenThread = onOpenThread,
                        onOpenProfile = onOpenProfile,
                        onOpenGame = onOpenGame,
                        onEdit = onEdit,
                        onDelete = onDelete,
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
        if (uiState.isLoadingMoreTag) {
            item(key = "tag_loading_more") {
                val loadingDescription = stringResource(R.string.search_loading_more)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .size(24.dp)
                            .semantics { contentDescription = loadingDescription },
                        strokeWidth = 2.dp,
                    )
                }
            }
        } else if (uiState.tagNextCursor == null && uiState.tagPosts.isNotEmpty()) {
            item(key = "tag_end") {
                EndOfListText(modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun SearchPostCard(
    post: Post,
    currentUsername: String?,
    viewModel: SearchViewModel,
    onOpenThread: (String) -> Unit,
    onOpenProfile: (String) -> Unit,
    onOpenGame: (String) -> Unit,
    onEdit: (Post) -> Unit,
    onDelete: (Post) -> Unit,
) {
    val context = LocalContext.current
    val isOwn = !currentUsername.isNullOrBlank() &&
        currentUsername.equals(post.username, ignoreCase = true)
    val openAttachment: (Attachment) -> Unit = { attachment ->
        val url = MediaUrls.attachmentUrl(attachment)
        if (url != null) {
            try {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            } catch (_: Exception) {
                // Ignore failures to open a browser.
            }
        }
    }
    val playGame: (() -> Unit)? = if (
        post.payloadKey?.isNotBlank() == true || post.swfKey?.isNotBlank() == true
    ) {
        { onOpenGame(post.id) }
    } else {
        null
    }
    val editAction: (() -> Unit)? = if (isOwn) {
        { onEdit(post) }
    } else {
        null
    }
    val deleteAction: (() -> Unit)? = if (isOwn) {
        { onDelete(post) }
    } else {
        null
    }
    PostCard(
        post = post,
        onClick = { onOpenThread(post.id) },
        onProfileClick = onOpenProfile,
        onReplyClick = { onOpenThread(post.id) },
        onFreshClick = { viewModel.toggleFresh(post.id) },
        onReloadClick = { viewModel.toggleReload(post.id) },
        onBookmarkClick = { viewModel.toggleBookmark(post.id) },
        onReactionToggle = { emoji -> viewModel.toggleReaction(post, emoji) },
        onPollVote = { pollId, optionId -> viewModel.votePoll(post.id, pollId, optionId) },
        onPlayGame = playGame,
        onEdit = editAction,
        onDelete = deleteAction,
        onAttachmentClick = openAttachment,
    )
}
