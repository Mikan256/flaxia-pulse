package io.github.mikan256.flaxiapulse.ui.timeline

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.mikan256.flaxiapulse.FlaxiaPulseApp
import io.github.mikan256.flaxiapulse.R
import io.github.mikan256.flaxiapulse.data.api.Attachment
import io.github.mikan256.flaxiapulse.data.api.Post
import io.github.mikan256.flaxiapulse.data.api.SuggestedTag
import io.github.mikan256.flaxiapulse.data.api.User
import io.github.mikan256.flaxiapulse.data.auth.AuthState
import io.github.mikan256.flaxiapulse.data.vault.VaultState
import io.github.mikan256.flaxiapulse.ui.components.CounterText
import io.github.mikan256.flaxiapulse.ui.components.EmptyState
import io.github.mikan256.flaxiapulse.ui.components.EndOfListText
import io.github.mikan256.flaxiapulse.ui.components.ErrorState
import io.github.mikan256.flaxiapulse.ui.components.FlaxiaDialogShape
import io.github.mikan256.flaxiapulse.ui.components.FlaxiaInputShape
import io.github.mikan256.flaxiapulse.ui.components.FlaxiaPillShape
import io.github.mikan256.flaxiapulse.ui.components.InlineError
import io.github.mikan256.flaxiapulse.ui.components.LoadingState
import io.github.mikan256.flaxiapulse.ui.components.LoginPrompt
import io.github.mikan256.flaxiapulse.ui.components.PillTabRow
import io.github.mikan256.flaxiapulse.ui.components.PostCard
import io.github.mikan256.flaxiapulse.ui.components.UserAvatar
import io.github.mikan256.flaxiapulse.util.MediaUrls
import io.github.mikan256.flaxiapulse.util.PostText
import io.github.mikan256.flaxiapulse.util.activeCompletionToken
import io.github.mikan256.flaxiapulse.util.applyCompletion
import io.github.mikan256.flaxiapulse.util.formatCount
import io.github.mikan256.flaxiapulse.util.formatScheduledDateTime
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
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
    onOpenScheduled: () -> Unit = {},
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val authState by viewModel.authState.collectAsStateWithLifecycle()
    val vaultState by viewModel.vaultState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var editTarget by remember { mutableStateOf<Post?>(null) }
    var deleteTarget by remember { mutableStateOf<Post?>(null) }
    var draftsPanelOpen by remember { mutableStateOf(false) }
    val recommendedListState = rememberLazyListState()
    val followingListState = rememberLazyListState()
    val globalListState = rememberLazyListState()
    val activeListState = when (uiState.selectedTab) {
        TimelineTab.RECOMMENDED -> recommendedListState
        TimelineTab.FOLLOWING -> followingListState
        TimelineTab.GLOBAL -> globalListState
    }
    val feedScrolled by remember(activeListState) {
        derivedStateOf {
            activeListState.firstVisibleItemIndex > 0 || activeListState.firstVisibleItemScrollOffset > 0
        }
    }
    val showComposeFab = if (uiState.selectedTab == TimelineTab.FOLLOWING && !uiState.isLoggedIn) {
        true
    } else {
        feedScrolled
    }

    val attachmentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.addComposerFiles(uris)
        }
    }

    val myUsername = (authState as? AuthState.LoggedIn)?.user?.username
    val currentUser = (authState as? AuthState.LoggedIn)?.user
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
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Text(
                            text = stringResource(R.string.title_timeline),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.4).sp,
                        )
                    },
                    actions = {
                        IconButton(onClick = onOpenSearch) {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = stringResource(R.string.timeline_search),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (authState is AuthState.LoggedIn) {
                            IconButton(onClick = onOpenScheduled) {
                                Icon(
                                    imageVector = Icons.Default.DateRange,
                                    contentDescription = stringResource(R.string.timeline_schedule_toggle),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        scrolledContainerColor = MaterialTheme.colorScheme.background,
                    ),
                )
                val tabLabels = listOf(
                    stringResource(R.string.timeline_tab_recommended),
                    stringResource(R.string.timeline_tab_following),
                    stringResource(R.string.timeline_tab_global),
                )
                PillTabRow(
                    labels = tabLabels,
                    selectedIndex = uiState.selectedTab.ordinal,
                    onSelect = { index -> viewModel.selectTab(TimelineTab.entries[index]) },
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
                )
            }
        },
        floatingActionButton = {
            if (showComposeFab) {
                FloatingActionButton(
                    onClick = viewModel::onComposeClicked,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shape = RoundedCornerShape(18.dp),
                    elevation = FloatingActionButtonDefaults.elevation(
                        defaultElevation = 2.dp,
                        pressedElevation = 4.dp,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = stringResource(R.string.action_compose),
                    )
                }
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
                TimelineTab.RECOMMENDED -> {
                    FeedContent(
                        feed = uiState.recommended,
                        listState = recommendedListState,
                        currentUser = currentUser,
                        onComposeClick = viewModel::onComposeClicked,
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
                            listState = followingListState,
                            currentUser = currentUser,
                            onComposeClick = viewModel::onComposeClicked,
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
                TimelineTab.GLOBAL -> {
                    FeedContent(
                        feed = uiState.global,
                        listState = globalListState,
                        currentUser = currentUser,
                        onComposeClick = viewModel::onComposeClicked,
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

    if (uiState.composerOpen) {
        ComposerSheet(
            text = uiState.composerText,
            currentUser = currentUser,
            attachments = uiState.composerAttachments,
            submitting = uiState.isPosting,
            error = uiState.composerError,
            scheduledAt = uiState.scheduledAt,
            vaultUnlocked = vaultState is VaultState.Unlocked,
            draftsCount = uiState.drafts.size,
            isSavingDraft = uiState.isSavingDraft,
            draftError = uiState.draftError,
            draftMessage = uiState.draftMessage,
            onTextChange = viewModel::onComposerTextChange,
            onRemoveAttachment = viewModel::removeComposerFile,
            onPickFiles = {
                attachmentPicker.launch(
                    arrayOf("image/*", "audio/*", "video/*", "application/pdf"),
                )
            },
            onScheduledAtChange = viewModel::updateScheduledAt,
            onClearScheduledAt = viewModel::clearScheduledAt,
            onOpenDrafts = {
                draftsPanelOpen = true
                viewModel.refreshDrafts()
            },
            onSaveDraft = { viewModel.saveCurrentAsDraft() },
            onSubmit = viewModel::submitPost,
            onDismiss = viewModel::closeComposer,
        )
    }

    if (draftsPanelOpen) {
        TimelineDraftsPanel(
            vaultState = vaultState,
            drafts = uiState.drafts,
            isLoading = uiState.isLoadingDrafts,
            draftsLoaded = uiState.draftsLoaded,
            error = uiState.draftError,
            message = uiState.draftMessage,
            onLoadDraft = { draft ->
                viewModel.loadDraft(draft)
                draftsPanelOpen = false
            },
            onDeleteDraft = { id -> viewModel.deleteDraft(id) },
            onDeleteAll = { viewModel.deleteAllDrafts() },
            onRefresh = viewModel::refreshDrafts,
            onOpenSettings = {
                draftsPanelOpen = false
                viewModel.clearDraftError()
                onOpenAccount()
            },
            onDismiss = {
                draftsPanelOpen = false
                viewModel.clearDraftError()
                viewModel.consumeDraftMessage()
            },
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
            title = {
                Text(
                    text = stringResource(R.string.timeline_delete_title),
                    style = MaterialTheme.typography.titleLarge,
                )
            },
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
            shape = FlaxiaDialogShape,
            containerColor = MaterialTheme.colorScheme.surface,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FeedContent(
    feed: FeedPageState,
    listState: LazyListState,
    currentUser: User?,
    onComposeClick: () -> Unit,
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
    val refreshing = feed.isRefreshing || (feed.isLoading && feed.loaded)
    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize(),
    ) {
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
            contentPadding = PaddingValues(bottom = 96.dp),
        ) {
            item(key = "composer_prompt") {
                TimelineComposerPromptBar(user = currentUser, onClick = onComposeClick)
            }
            when {
                feed.isLoading && feed.posts.isEmpty() && !feed.loaded -> {
                    item(key = "loading") {
                        Box(modifier = Modifier.fillParentMaxSize()) {
                            LoadingState()
                        }
                    }
                }
                feed.error != null && feed.posts.isEmpty() -> {
                    item(key = "error") {
                        Box(modifier = Modifier.fillParentMaxSize()) {
                            ErrorState(message = feed.error, onRetry = onRefresh)
                        }
                    }
                }
                feed.posts.isEmpty() && feed.loaded -> {
                    item(key = "empty") {
                        Box(modifier = Modifier.fillParentMaxSize()) {
                            EmptyState(stringResource(R.string.timeline_empty))
                        }
                    }
                }
                else -> {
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
                                CircularProgressIndicator(
                                    modifier = Modifier.size(24.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.primary,
                                )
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
                            EndOfListText()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TimelineComposerPromptBar(
    user: User?,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        UserAvatar(
            avatarKey = user?.avatarKey,
            username = user?.username.orEmpty(),
            displayName = user?.displayName,
            size = 40.dp,
        )
        Spacer(Modifier.width(10.dp))
        Surface(
            modifier = Modifier
                .weight(1f)
                .clickable(onClick = onClick, role = Role.Button),
            shape = FlaxiaPillShape,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Text(
                text = stringResource(R.string.compose_placeholder),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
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
                    maxLines = 8,
                )
                Spacer(Modifier.height(6.dp))
                CounterText(count = text.length, max = PostText.MAX_LENGTH)
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(text) },
                enabled = canSave,
                shape = FlaxiaPillShape,
            ) {
                Text(stringResource(R.string.timeline_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.timeline_cancel))
            }
        },
        shape = FlaxiaDialogShape,
        containerColor = MaterialTheme.colorScheme.surface,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ComposerSheet(
    text: String,
    currentUser: User?,
    attachments: List<PendingAttachment>,
    submitting: Boolean,
    error: String?,
    scheduledAt: String?,
    vaultUnlocked: Boolean,
    draftsCount: Int,
    isSavingDraft: Boolean,
    draftError: String?,
    draftMessage: String?,
    onTextChange: (String) -> Unit,
    onRemoveAttachment: (String) -> Unit,
    onPickFiles: () -> Unit,
    onScheduledAtChange: (LocalDateTime) -> Unit,
    onClearScheduledAt: () -> Unit,
    onOpenDrafts: () -> Unit,
    onSaveDraft: () -> Unit,
    onSubmit: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scrollState = rememberScrollState()
    val busy = submitting || isSavingDraft
    val existingLocal = remember(scheduledAt) {
        scheduledAt?.let { iso ->
            runCatching { Instant.parse(iso).atZone(ZoneId.systemDefault()).toLocalDateTime() }.getOrNull()
        }
    }
    val formattedScheduledAt = remember(scheduledAt) {
        scheduledAt?.let { formatScheduledDateTime(it) }
    }
    val defaultLocal = remember { LocalDateTime.now().plusHours(1) }
    val baseLocal = existingLocal ?: defaultLocal
    var showDatePicker by remember { mutableStateOf(false) }
    var pendingDate by remember { mutableStateOf<LocalDate?>(null) }

    val context = LocalContext.current
    val container = remember(context) {
        (context.applicationContext as? FlaxiaPulseApp)?.container
    }
    var fieldValue by remember {
        mutableStateOf(TextFieldValue(text = text, selection = TextRange(text.length)))
    }
    LaunchedEffect(text) {
        if (fieldValue.text != text) {
            fieldValue = TextFieldValue(text = text, selection = TextRange(text.length))
        }
    }
    val cursor = fieldValue.selection.end
    val activeToken = remember(fieldValue.text, fieldValue.selection) {
        if (fieldValue.selection.collapsed) {
            activeCompletionToken(fieldValue.text, cursor)
        } else {
            null
        }
    }
    val currentToken by rememberUpdatedState(activeToken)
    var userSuggestions by remember { mutableStateOf<List<User>>(emptyList()) }
    var tagSuggestions by remember { mutableStateOf<List<SuggestedTag>>(emptyList()) }

    LaunchedEffect(activeToken?.kind, activeToken?.query, busy) {
        val token = activeToken
        if (token == null || token.query.isEmpty() || busy) {
            userSuggestions = emptyList()
            tagSuggestions = emptyList()
            return@LaunchedEffect
        }
        delay(COMPOSER_SUGGEST_DEBOUNCE_MS)
        try {
            if (token.kind == '@') {
                val users = container?.userRepository
                    ?.getUserSuggestions(token.query, limit = COMPOSER_SUGGEST_LIMIT)
                    .orEmpty()
                if (currentToken?.kind == token.kind && currentToken?.query == token.query) {
                    userSuggestions = users
                    tagSuggestions = emptyList()
                }
            } else {
                val tags = container?.searchRepository
                    ?.suggestTags(token.query, limit = COMPOSER_SUGGEST_LIMIT)
                    .orEmpty()
                if (currentToken?.kind == token.kind && currentToken?.query == token.query) {
                    tagSuggestions = tags
                    userSuggestions = emptyList()
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            if (currentToken?.kind == token.kind && currentToken?.query == token.query) {
                userSuggestions = emptyList()
                tagSuggestions = emptyList()
            }
        }
    }

    val applySuggestion: (String) -> Unit = { replacement ->
        val token = activeToken
        if (token != null && !busy) {
            val edit = applyCompletion(fieldValue.text, cursor, token, replacement)
            fieldValue = TextFieldValue(text = edit.text, selection = TextRange(edit.cursor))
            onTextChange(edit.text)
        }
        userSuggestions = emptyList()
        tagSuggestions = emptyList()
    }

    val showUserSuggestions = !busy && activeToken?.kind == '@' && userSuggestions.isNotEmpty()
    val showTagSuggestions = !busy && activeToken?.kind == '#' && tagSuggestions.isNotEmpty()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.compose_title),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                IconButton(onClick = onDismiss, enabled = !busy) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.timeline_compose_close),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (currentUser != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    UserAvatar(
                        avatarKey = currentUser.avatarKey,
                        username = currentUser.username,
                        displayName = currentUser.displayName,
                        size = 36.dp,
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = currentUser.displayName?.takeIf { it.isNotBlank() }
                                ?: currentUser.username,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (currentUser.username.isNotBlank()) {
                            Text(
                                text = "@${currentUser.username}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
            OutlinedTextField(
                value = fieldValue,
                onValueChange = { updated ->
                    fieldValue = updated
                    if (updated.text != text) onTextChange(updated.text)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 128.dp),
                shape = FlaxiaInputShape,
                placeholder = { Text(stringResource(R.string.compose_placeholder)) },
                enabled = !busy,
                isError = text.length > PostText.MAX_LENGTH,
                maxLines = 8,
            )
            Spacer(Modifier.size(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (submitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.timeline_uploading),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.weight(1f))
                CounterText(count = text.length, max = PostText.MAX_LENGTH)
            }
            if (showUserSuggestions || showTagSuggestions) {
                Spacer(Modifier.size(8.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = FlaxiaInputShape,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 208.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        if (showUserSuggestions) {
                            Text(
                                text = stringResource(R.string.timeline_compose_suggestions_user),
                                modifier = Modifier.padding(start = 12.dp, top = 8.dp, end = 12.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            userSuggestions.forEach { user ->
                                ComposerUserSuggestionRow(
                                    user = user,
                                    onClick = { applySuggestion(user.username) },
                                )
                            }
                        } else {
                            Text(
                                text = stringResource(R.string.timeline_compose_suggestions_tag),
                                modifier = Modifier.padding(start = 12.dp, top = 8.dp, end = 12.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            tagSuggestions.forEach { tag ->
                                ComposerTagSuggestionRow(
                                    tag = tag,
                                    onClick = { applySuggestion(tag.tag) },
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.size(10.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(Modifier.size(8.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = FlaxiaInputShape,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = onPickFiles,
                        enabled = !busy,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_attach),
                            contentDescription = stringResource(R.string.timeline_attach),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                    FilterChip(
                        selected = scheduledAt != null,
                        onClick = { showDatePicker = true },
                        enabled = !busy,
                        shape = FlaxiaPillShape,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.DateRange,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                        label = { Text(stringResource(R.string.timeline_schedule_toggle)) },
                    )
                    Spacer(Modifier.weight(1f))
                    if (scheduledAt != null) {
                        TextButton(
                            onClick = { showDatePicker = true },
                            enabled = !busy,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.timeline_schedule_change),
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                }
            }
            if (scheduledAt != null) {
                Spacer(Modifier.size(8.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = FlaxiaInputShape,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Row(
                        modifier = Modifier.padding(start = 12.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Default.DateRange,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(
                                R.string.timeline_scheduled_label,
                                formattedScheduledAt.orEmpty(),
                            ),
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        IconButton(
                            onClick = onClearScheduledAt,
                            enabled = !busy,
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.timeline_schedule_clear),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            if (attachments.isNotEmpty()) {
                Spacer(Modifier.size(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (attachment in attachments) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = FlaxiaInputShape,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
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
                                    modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                IconButton(
                                    onClick = { onRemoveAttachment(attachment.uri) },
                                    enabled = !busy,
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = stringResource(R.string.timeline_remove_attachment),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.size(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = onOpenDrafts,
                    enabled = !busy,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = if (draftsCount > 0) {
                            stringResource(R.string.timeline_drafts_open_with_count, draftsCount)
                        } else {
                            stringResource(R.string.timeline_drafts_open)
                        },
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                Spacer(Modifier.weight(1f))
                OutlinedButton(
                    onClick = onSaveDraft,
                    enabled = text.isNotBlank() && vaultUnlocked && !busy,
                    shape = FlaxiaPillShape,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                ) {
                    if (isSavingDraft) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.timeline_drafts_saving),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.timeline_drafts_save),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            }
            if (!vaultUnlocked && text.isNotBlank()) {
                Text(
                    text = stringResource(R.string.timeline_drafts_need_unlock),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.size(4.dp))
            }
            if (attachments.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.timeline_drafts_attachment_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.size(4.dp))
            }
            if (error != null) {
                Spacer(Modifier.height(4.dp))
                InlineError(error)
                Spacer(Modifier.height(4.dp))
            }
            if (draftError != null) {
                Spacer(Modifier.height(4.dp))
                InlineError(draftError)
                Spacer(Modifier.height(4.dp))
            }
            if (draftMessage != null) {
                Text(
                    text = draftMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(4.dp))
            }
            Spacer(Modifier.size(8.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(Modifier.size(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onDismiss, enabled = !busy) {
                    Text(stringResource(R.string.action_cancel))
                }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = onSubmit,
                    enabled = PostText.isValid(text) && !submitting && !isSavingDraft,
                    shape = FlaxiaPillShape,
                ) {
                    if (submitting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    } else {
                        Text(
                            stringResource(
                                if (scheduledAt != null) {
                                    R.string.timeline_schedule_toggle
                                } else {
                                    R.string.action_compose
                                },
                            ),
                        )
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        ScheduleDatePickerDialog(
            initialLocal = baseLocal,
            onDismiss = { showDatePicker = false },
            onDateSelected = { date ->
                showDatePicker = false
                pendingDate = date
            },
        )
    }
    val selectedDate = pendingDate
    if (selectedDate != null) {
        ScheduleTimePickerDialog(
            date = selectedDate,
            initialHour = baseLocal.hour,
            initialMinute = baseLocal.minute,
            onDismiss = { pendingDate = null },
            onConfirm = { localDateTime ->
                pendingDate = null
                onScheduledAtChange(localDateTime)
            },
        )
    }
}

@Composable
private fun ComposerUserSuggestionRow(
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
private fun ComposerTagSuggestionRow(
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

private const val COMPOSER_SUGGEST_DEBOUNCE_MS = 250L
private const val COMPOSER_SUGGEST_LIMIT = 8

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScheduleDatePickerDialog(
    initialLocal: LocalDateTime,
    onDismiss: () -> Unit,
    onDateSelected: (LocalDate) -> Unit,
) {
    val initialDate = remember(initialLocal) { initialLocal.toLocalDate() }
    val datePickerState = rememberDatePickerState(
        initialSelectedDateMillis = initialDate
            .atStartOfDay(ZoneOffset.UTC)
            .toInstant()
            .toEpochMilli(),
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val millis = datePickerState.selectedDateMillis ?: return@TextButton
                    val picked = Instant.ofEpochMilli(millis)
                        .atZone(ZoneOffset.UTC)
                        .toLocalDate()
                    onDateSelected(picked)
                },
                enabled = datePickerState.selectedDateMillis != null,
            ) {
                Text(stringResource(R.string.timeline_schedule_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.timeline_cancel))
            }
        },
    ) {
        Column {
            Text(
                text = stringResource(R.string.timeline_schedule_date_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp),
            )
            DatePicker(state = datePickerState)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScheduleTimePickerDialog(
    date: LocalDate,
    initialHour: Int,
    initialMinute: Int,
    onDismiss: () -> Unit,
    onConfirm: (LocalDateTime) -> Unit,
) {
    val timePickerState = rememberTimePickerState(
        initialHour = initialHour,
        initialMinute = initialMinute,
        is24Hour = true,
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.timeline_schedule_dialog_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = stringResource(R.string.timeline_schedule_time_title),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                TimePicker(state = timePickerState)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        LocalDateTime.of(
                            date,
                            LocalTime.of(timePickerState.hour, timePickerState.minute),
                        ),
                    )
                },
                shape = FlaxiaPillShape,
            ) {
                Text(stringResource(R.string.timeline_schedule_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.timeline_cancel))
            }
        },
        shape = FlaxiaDialogShape,
        containerColor = MaterialTheme.colorScheme.surface,
    )
}
