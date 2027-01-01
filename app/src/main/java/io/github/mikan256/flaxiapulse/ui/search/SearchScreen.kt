package io.github.mikan256.flaxiapulse.ui.search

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.mikan256.flaxiapulse.R
import io.github.mikan256.flaxiapulse.data.api.Attachment
import io.github.mikan256.flaxiapulse.data.api.Post
import io.github.mikan256.flaxiapulse.data.api.SuggestedTag
import io.github.mikan256.flaxiapulse.data.api.TrendingTag
import io.github.mikan256.flaxiapulse.data.api.User
import io.github.mikan256.flaxiapulse.data.auth.AuthState
import io.github.mikan256.flaxiapulse.ui.components.CounterText
import io.github.mikan256.flaxiapulse.ui.components.EmptyState
import io.github.mikan256.flaxiapulse.ui.components.EndOfListText
import io.github.mikan256.flaxiapulse.ui.components.ErrorState
import io.github.mikan256.flaxiapulse.ui.components.FlaxiaCardShape
import io.github.mikan256.flaxiapulse.ui.components.FlaxiaDialogShape
import io.github.mikan256.flaxiapulse.ui.components.FlaxiaInputShape
import io.github.mikan256.flaxiapulse.ui.components.FlaxiaPillShape
import io.github.mikan256.flaxiapulse.ui.components.LoadingState
import io.github.mikan256.flaxiapulse.ui.components.PillTabRow
import io.github.mikan256.flaxiapulse.ui.components.PostCard
import io.github.mikan256.flaxiapulse.ui.components.UserAvatar
import io.github.mikan256.flaxiapulse.ui.components.UserIdentityRow
import io.github.mikan256.flaxiapulse.util.MediaUrls
import io.github.mikan256.flaxiapulse.util.PostText
import io.github.mikan256.flaxiapulse.util.formatCount
import java.util.Locale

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
    val focusManager = LocalFocusManager.current
    val searchFocusRequester = remember { FocusRequester() }
    var searchAreaFocused by remember { mutableStateOf(false) }
    val currentUsername = (authState as? AuthState.LoggedIn)?.user?.username

    var editingPostId by remember { mutableStateOf<String?>(null) }
    var editingText by remember { mutableStateOf("") }
    var deletingPostId by remember { mutableStateOf<String?>(null) }

    var fieldValue by remember {
        mutableStateOf(TextFieldValue(uiState.query, TextRange(uiState.query.length)))
    }
    LaunchedEffect(uiState.query) {
        if (fieldValue.text != uiState.query) {
            fieldValue = TextFieldValue(uiState.query, TextRange(uiState.query.length))
        }
    }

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
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.search_title),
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
                .fillMaxSize(),
        ) {
            // Tracks focus across the field, suggestion chips and history panel so tapping a
            // history/suggestion row keeps the area focused long enough for its click to fire.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { searchAreaFocused = it.hasFocus },
            ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = fieldValue,
                    onValueChange = { updated ->
                        fieldValue = updated
                        viewModel.onQueryChange(updated.text, updated.selection.end)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(searchFocusRequester),
                    shape = FlaxiaPillShape,
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.search_placeholder)) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    trailingIcon = {
                        if (uiState.query.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    fieldValue = TextFieldValue("", TextRange(0))
                                    viewModel.onQueryChange("")
                                    searchFocusRequester.requestFocus()
                                },
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = stringResource(R.string.search_clear),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = {
                            viewModel.search()
                            keyboardController?.hide()
                            focusManager.clearFocus()
                        },
                    ),
                )
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        viewModel.search()
                        keyboardController?.hide()
                        focusManager.clearFocus()
                    },
                    shape = FlaxiaPillShape,
                    modifier = Modifier.height(52.dp),
                ) {
                    Text(stringResource(R.string.search_action))
                }
            }
            if (uiState.suggestedUsers.isNotEmpty() || uiState.suggestedTags.isNotEmpty()) {
                SuggestionDropdown(
                    users = uiState.suggestedUsers,
                    tags = uiState.suggestedTags,
                    onUserClick = { user ->
                        keyboardController?.hide()
                        viewModel.onUserSuggestionSelected(user)
                    },
                    onTagClick = { tag ->
                        keyboardController?.hide()
                        viewModel.onTagSelected(tag.tag)
                    },
                )
            }
            if (
                searchAreaFocused &&
                uiState.query.isBlank() &&
                uiState.recentSearches.isNotEmpty()
            ) {
                RecentSearchesPanel(
                    entries = uiState.recentSearches,
                    onSelect = { entry ->
                        keyboardController?.hide()
                        viewModel.onHistorySelected(entry)
                        focusManager.clearFocus()
                    },
                    onRemove = viewModel::removeRecentSearch,
                    onClearAll = viewModel::clearRecentSearches,
                )
            }
            }
            PillTabRow(
                labels = SearchTab.entries.map { stringResource(it.labelRes()) },
                selectedIndex = uiState.selectedTab.ordinal,
                onSelect = { index ->
                    focusManager.clearFocus()
                    viewModel.selectTab(SearchTab.entries[index])
                },
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
            )
            PullToRefreshBox(
                isRefreshing = uiState.isRefreshing,
                onRefresh = viewModel::refresh,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize(),
                ) {
                    val error = uiState.error
                    when {
                        uiState.isLoading -> LoadingState()
                        error != null -> ErrorState(
                            message = error,
                            onRetry = {
                                if (uiState.query.isBlank()) {
                                    viewModel.loadTrendingTags(force = true)
                                } else {
                                    viewModel.search()
                                }
                            },
                        )
                        uiState.selectedTab == SearchTab.POSTS &&
                            !uiState.hasSearched &&
                            uiState.query.isBlank() -> TrendingRecommendedPanel(
                                uiState = uiState,
                                currentUsername = currentUsername,
                                viewModel = viewModel,
                                onTagClick = { tag ->
                                    focusManager.clearFocus()
                                    keyboardController?.hide()
                                    viewModel.onTagSelected(tag)
                                },
                                onRetryTrending = { viewModel.loadTrendingTags(force = true) },
                                onRetryRecommended = { viewModel.loadRecommended(force = true) },
                                onOpenThread = onOpenThread,
                                onOpenProfile = onOpenProfile,
                                onOpenGame = onOpenGame,
                                onEdit = openEdit,
                                onDelete = openDelete,
                            )
                        !uiState.hasSearched -> SearchHint(tab = uiState.selectedTab)
                        else -> when (uiState.selectedTab) {
                            SearchTab.POSTS -> if (uiState.tag != null) {
                                TagPostsTab(
                                    uiState = uiState,
                                    currentUsername = currentUsername,
                                    viewModel = viewModel,
                                    onOpenThread = onOpenThread,
                                    onOpenProfile = onOpenProfile,
                                    onOpenGame = onOpenGame,
                                    onEdit = openEdit,
                                    onDelete = openDelete,
                                )
                            } else {
                                PostsTab(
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
                            }

                            SearchTab.USERS -> UsersTab(
                                users = uiState.users,
                                onOpenProfile = onOpenProfile,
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
    }

    val editId = editingPostId
    if (editId != null) {
        AlertDialog(
            onDismissRequest = { editingPostId = null },
            title = {
                Text(
                    text = stringResource(R.string.search_edit_title),
                    style = MaterialTheme.typography.titleLarge,
                )
            },
            text = {
                Column {
                    OutlinedTextField(
                        value = editingText,
                        onValueChange = { editingText = it },
                        modifier = Modifier.fillMaxWidth(),
                        shape = FlaxiaInputShape,
                        isError = editingText.length > PostText.MAX_LENGTH,
                        maxLines = 6,
                    )
                    Spacer(Modifier.height(6.dp))
                    CounterText(count = editingText.length, max = PostText.MAX_LENGTH)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        editingPostId = null
                        viewModel.updatePost(editId, editingText)
                    },
                    enabled = PostText.isValid(editingText),
                    shape = FlaxiaPillShape,
                ) {
                    Text(stringResource(R.string.search_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { editingPostId = null }) {
                    Text(stringResource(R.string.search_cancel))
                }
            },
            shape = FlaxiaDialogShape,
            containerColor = MaterialTheme.colorScheme.surface,
        )
    }

    val deleteId = deletingPostId
    if (deleteId != null) {
        AlertDialog(
            onDismissRequest = { deletingPostId = null },
            title = {
                Text(
                    text = stringResource(R.string.search_delete_title),
                    style = MaterialTheme.typography.titleLarge,
                )
            },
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
            shape = FlaxiaDialogShape,
            containerColor = MaterialTheme.colorScheme.surface,
        )
    }
}

private fun SearchTab.labelRes(): Int = when (this) {
    SearchTab.POSTS -> R.string.search_tab_posts
    SearchTab.USERS -> R.string.search_tab_users
    SearchTab.GAMES -> R.string.search_tab_games
}

@Composable
private fun SearchHint(tab: SearchTab) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp),
                )
            }
            Spacer(Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.search_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (tab == SearchTab.POSTS) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.search_tag_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
            if (tab == SearchTab.POSTS || tab == SearchTab.USERS) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.search_mention_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun SuggestionDropdown(
    users: List<User>,
    tags: List<SuggestedTag>,
    onUserClick: (User) -> Unit,
    onTagClick: (SuggestedTag) -> Unit,
) {
    val description = stringResource(R.string.search_suggestions_desc)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, bottom = 8.dp)
            .semantics { contentDescription = description },
        shape = FlaxiaCardShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 240.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            if (users.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.search_suggest_users_title),
                    modifier = Modifier.padding(start = 12.dp, top = 8.dp, end = 12.dp, bottom = 2.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                users.forEach { user ->
                    SuggestionUserRow(user = user, onClick = { onUserClick(user) })
                }
            } else {
                Text(
                    text = stringResource(R.string.search_suggest_tags_title),
                    modifier = Modifier.padding(start = 12.dp, top = 8.dp, end = 12.dp, bottom = 2.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                tags.forEach { tag ->
                    SuggestionTagRow(tag = tag, onClick = { onTagClick(tag) })
                }
            }
        }
    }
}

@Composable
private fun SuggestionUserRow(
    user: User,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick, role = Role.Button)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        UserAvatar(
            avatarKey = user.avatarKey,
            username = user.username,
            displayName = user.displayName,
            size = 32.dp,
            badgeType = user.badgeType,
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = user.displayName?.takeIf { it.isNotBlank() } ?: user.username,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "@${user.username}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SuggestionTagRow(
    tag: SuggestedTag,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick, role = Role.Button)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "#${tag.tag}",
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (tag.count > 0) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = formatCount(tag.count),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun RecentSearchesPanel(
    entries: List<String>,
    onSelect: (String) -> Unit,
    onRemove: (String) -> Unit,
    onClearAll: () -> Unit,
) {
    var confirmClear by remember { mutableStateOf(false) }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
        shape = FlaxiaCardShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.search_recent_title),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                TextButton(
                    onClick = { confirmClear = true },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                ) {
                    Text(stringResource(R.string.search_recent_clear))
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 160.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                entries.forEach { entry ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = { onSelect(entry) }, role = Role.Button)
                            .padding(start = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = entry,
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        IconButton(onClick = { onRemove(entry) }) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.search_recent_remove),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = {
                Text(
                    text = stringResource(R.string.search_recent_clear_title),
                    style = MaterialTheme.typography.titleLarge,
                )
            },
            text = { Text(stringResource(R.string.search_recent_clear_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmClear = false
                        onClearAll()
                    },
                ) {
                    Text(
                        text = stringResource(R.string.search_recent_clear_confirm),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) {
                    Text(stringResource(R.string.search_cancel))
                }
            },
            shape = FlaxiaDialogShape,
            containerColor = MaterialTheme.colorScheme.surface,
        )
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
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        if (posts.isEmpty()) {
            item(key = "empty") {
                Box(modifier = Modifier.fillParentMaxSize()) {
                    EmptyState(text = emptyText)
                }
            }
        } else {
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
}

@Composable
private fun UsersTab(
    users: List<User>,
    onOpenProfile: (String) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        if (users.isEmpty()) {
            item(key = "empty") {
                Box(modifier = Modifier.fillParentMaxSize()) {
                    EmptyState(text = stringResource(R.string.search_no_users))
                }
            }
        } else {
            items(users, key = { it.id.ifBlank { it.username } }) { user ->
                UserRow(user = user, onClick = { onOpenProfile(user.username) })
            }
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
                .clickable(onClick = onClick, role = Role.Button)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            UserAvatar(
                avatarKey = user.avatarKey,
                username = user.username,
                displayName = user.displayName,
                size = 44.dp,
                badgeType = user.badgeType,
            )
            Spacer(Modifier.width(14.dp))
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
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun TrendingRecommendedPanel(
    uiState: SearchUiState,
    currentUsername: String?,
    viewModel: SearchViewModel,
    onTagClick: (String) -> Unit,
    onRetryTrending: () -> Unit,
    onRetryRecommended: () -> Unit,
    onOpenThread: (String) -> Unit,
    onOpenProfile: (String) -> Unit,
    onOpenGame: (String) -> Unit,
    onEdit: (Post) -> Unit,
    onDelete: (Post) -> Unit,
) {
    val listState = rememberLazyListState()
    val shouldLoadMore by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val total = info.totalItemsCount
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            total > 0 && lastVisible >= total - 3
        }
    }
    LaunchedEffect(
        shouldLoadMore,
        uiState.recommendedPosts.size,
        uiState.recommendedEndReached,
        uiState.isLoadingRecommended,
    ) {
        if (shouldLoadMore) viewModel.loadMoreRecommended()
    }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        item(key = "trending_header") {
            Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp)) {
                Text(
                    text = stringResource(R.string.search_trending_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(8.dp))
            }
        }

        when {
            uiState.isLoadingTrending && uiState.trendingTags.isEmpty() -> {
                item(key = "trending_loading") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
            uiState.trendingError != null && uiState.trendingTags.isEmpty() -> {
                item(key = "trending_error") {
                    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                        Text(
                            text = stringResource(R.string.search_trending_error),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                        Spacer(Modifier.height(4.dp))
                        TextButton(onClick = onRetryTrending) {
                            Text(stringResource(R.string.action_retry))
                        }
                    }
                }
            }
            uiState.trendingTags.isEmpty() -> {
                item(key = "trending_empty") {
                    Text(
                        text = stringResource(R.string.search_trending_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
            }
            else -> {
                if (uiState.trendingError != null) {
                    item(key = "trending_error_inline") {
                        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                            Text(
                                text = stringResource(R.string.search_trending_error),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                            Spacer(Modifier.height(4.dp))
                        }
                    }
                }
                items(uiState.trendingTags, key = { "tag-row:${it.tag}" }) { tag ->
                    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                        TagTrendingRow(tag = tag, onClick = { onTagClick(tag.tag) })
                    }
                }
            }
        }

        item(key = "recommended_header") {
            Text(
                text = stringResource(R.string.search_recommended_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 4.dp),
            )
        }

        when {
            uiState.isLoadingRecommended && uiState.recommendedPosts.isEmpty() -> {
                item(key = "recommended_loading") {
                    val loadingDescription = stringResource(R.string.search_recommended_loading)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp)
                            .semantics { contentDescription = loadingDescription },
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
            uiState.recommendedError != null && uiState.recommendedPosts.isEmpty() -> {
                item(key = "recommended_error") {
                    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                        Text(
                            text = stringResource(R.string.search_recommended_error),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                        Spacer(Modifier.height(4.dp))
                        TextButton(onClick = onRetryRecommended) {
                            Text(stringResource(R.string.action_retry))
                        }
                    }
                }
            }
            uiState.recommendedPosts.isNotEmpty() -> {
                items(uiState.recommendedPosts, key = { "post-row:${it.id}" }) { post ->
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
            else -> {
                // Idle/empty state: keep the recommended header without a body.
            }
        }

        if (uiState.recommendedPosts.isNotEmpty()) {
            item(key = "recommended_footer") {
                when {
                    uiState.isLoadingMoreRecommended -> {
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
                    uiState.recommendedEndReached -> EndOfListText()
                }
            }
        }
    }
}

@Composable
private fun TagTrendingRow(
    tag: TrendingTag,
    onClick: () -> Unit,
) {
    val percentage = remember(tag.percentage) {
        String.format(Locale.getDefault(), "%.1f%%", tag.percentage)
    }
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick, role = Role.Button)
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "#${tag.tag}",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.search_tag_trending_meta, tag.count, percentage),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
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
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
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
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        } else if (uiState.tagNextCursor == null && uiState.tagPosts.isNotEmpty()) {
            item(key = "tag_end") {
                EndOfListText()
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
