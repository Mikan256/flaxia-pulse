package io.github.mikan256.flaxiapulse.ui.scheduled

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImagePainter
import coil3.compose.SubcomposeAsyncImage
import coil3.compose.SubcomposeAsyncImageContent
import io.github.mikan256.flaxiapulse.R
import io.github.mikan256.flaxiapulse.data.api.Post
import io.github.mikan256.flaxiapulse.data.auth.AuthState
import io.github.mikan256.flaxiapulse.ui.components.CounterText
import io.github.mikan256.flaxiapulse.ui.components.ErrorState
import io.github.mikan256.flaxiapulse.ui.components.FlaxiaCardShape
import io.github.mikan256.flaxiapulse.ui.components.FlaxiaDialogShape
import io.github.mikan256.flaxiapulse.ui.components.FlaxiaInputShape
import io.github.mikan256.flaxiapulse.ui.components.FlaxiaPillShape
import io.github.mikan256.flaxiapulse.ui.components.InlineError
import io.github.mikan256.flaxiapulse.ui.components.LoadingState
import io.github.mikan256.flaxiapulse.ui.components.LoginPrompt
import io.github.mikan256.flaxiapulse.ui.components.UserAvatar
import io.github.mikan256.flaxiapulse.ui.components.UserIdentityRow
import io.github.mikan256.flaxiapulse.ui.components.hashtagAnnotatedString
import io.github.mikan256.flaxiapulse.util.MediaUrls
import io.github.mikan256.flaxiapulse.util.PostText
import io.github.mikan256.flaxiapulse.util.formatLocalDateTimeForSchedule
import io.github.mikan256.flaxiapulse.util.formatScheduledDateTime
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduledScreen(
    viewModel: ScheduledViewModel,
    onBack: () -> Unit,
    onOpenAccount: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val authState by viewModel.authState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var deleteTarget by remember { mutableStateOf<Post?>(null) }
    var editTarget by remember { mutableStateOf<Post?>(null) }
    val currentUsername = (authState as? AuthState.LoggedIn)?.user?.username

    LaunchedEffect(uiState.message) {
        val message = uiState.message ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.consumeMessage()
    }

    LaunchedEffect(currentUsername) {
        if (editTarget != null) {
            viewModel.clearRescheduleError()
            viewModel.consumeRescheduledPostId()
            editTarget = null
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.scheduled_title),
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
                actions = {
                    if (uiState.isLoggedIn) {
                        IconButton(onClick = viewModel::refresh) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = stringResource(R.string.action_refresh),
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
                    message = stringResource(R.string.scheduled_login_required),
                    onLogin = onOpenAccount,
                )
                else -> PullToRefreshBox(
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
                        else -> LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            if (uiState.posts.isEmpty() && uiState.loaded) {
                                item(key = "empty") {
                                    Box(modifier = Modifier.fillParentMaxSize()) {
                                        ScheduledEmptyState()
                                    }
                                }
                            }
                            items(uiState.posts, key = { it.id }) { post ->
                                ScheduledPostCard(
                                    post = post,
                                    publishing = post.id in uiState.pendingPublishIds,
                                    deleting = post.id in uiState.pendingDeleteIds,
                                    editing = post.id in uiState.pendingEditIds,
                                    onPublishNow = { viewModel.publishNow(post.id) },
                                    onEdit = { editTarget = post },
                                    onDelete = { deleteTarget = post },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val deleting = deleteTarget
    if (deleting != null) {
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = {
                Text(
                    text = stringResource(R.string.scheduled_delete_title),
                    style = MaterialTheme.typography.titleLarge,
                )
            },
            text = { Text(stringResource(R.string.scheduled_delete_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deletePost(deleting.id)
                        deleteTarget = null
                    },
                ) {
                    Text(
                        text = stringResource(R.string.scheduled_delete_confirm),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text(stringResource(R.string.scheduled_cancel))
                }
            },
            shape = FlaxiaDialogShape,
            containerColor = MaterialTheme.colorScheme.surface,
        )
    }

    val editing = editTarget
    if (editing != null) {
        EditScheduledDialog(
            post = editing,
            viewModel = viewModel,
            onDismiss = {
                viewModel.clearRescheduleError()
                editTarget = null
            },
        )
    }
}

@Composable
private fun ScheduledEmptyState() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .width(36.dp)
                    .height(3.dp)
                    .clip(FlaxiaPillShape)
                    .background(MaterialTheme.colorScheme.primary),
            )
            Spacer(Modifier.height(14.dp))
            Text(
                text = stringResource(R.string.scheduled_empty),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.scheduled_empty_support),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun ScheduledImagePlaceholder() {
    Box(
        modifier = Modifier
            .size(88.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(R.string.scheduled_attachment_preview_unavailable),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(6.dp),
        )
    }
}

@Composable
private fun ScheduledPostCard(
    post: Post,
    publishing: Boolean,
    deleting: Boolean,
    editing: Boolean,
    onPublishNow: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val busy = publishing || deleting || editing
    val imageAttachments = remember(post.attachments) {
        post.attachments.filter {
            it.kind.equals("image", ignoreCase = true) && it.r2Key.isNotBlank()
        }
    }
    val otherAttachments = remember(post.attachments) {
        post.attachments.filter {
            !it.kind.equals("image", ignoreCase = true) && it.r2Key.isNotBlank()
        }
    }
    val scheduledLabel = remember(post.scheduledAt) {
        formatScheduledDateTime(post.scheduledAt.orEmpty())
    }
    val otherAttachmentLabels = remember(otherAttachments) {
        otherAttachments.joinToString(" · ") { MediaUrls.attachmentLabel(it.kind) }
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = FlaxiaCardShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(
                        R.string.scheduled_time_label,
                        scheduledLabel,
                    ),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.width(8.dp))
                Surface(
                    shape = FlaxiaPillShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Text(
                        text = stringResource(R.string.scheduled_status),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
            Spacer(Modifier.size(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                UserAvatar(
                    avatarKey = post.avatarKey,
                    username = post.username,
                    displayName = post.displayName,
                    size = 36.dp,
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    UserIdentityRow(
                        displayName = post.displayName,
                        username = post.username,
                        nameColor = post.nameColor,
                        badgeType = post.badgeType,
                        titleName = post.titleName,
                        titleNameJa = post.titleNameJa,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (post.username.isNotBlank()) {
                        Text(
                            text = "@${post.username}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            if (post.text.isNotBlank()) {
                Spacer(Modifier.size(10.dp))
                Text(
                    text = hashtagAnnotatedString(post.text),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            if (imageAttachments.isNotEmpty()) {
                Spacer(Modifier.size(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    imageAttachments.take(3).forEach { attachment ->
                        val url = MediaUrls.attachmentUrl(attachment)
                        if (url != null) {
                            SubcomposeAsyncImage(
                                model = url,
                                contentDescription = stringResource(R.string.content_image),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(88.dp)
                                    .clip(RoundedCornerShape(10.dp)),
                            ) {
                                val state by painter.state.collectAsState()
                                if (state is AsyncImagePainter.State.Success) {
                                    SubcomposeAsyncImageContent()
                                } else {
                                    ScheduledImagePlaceholder()
                                }
                            }
                        }
                    }
                }
            }
            if (otherAttachments.isNotEmpty()) {
                Spacer(Modifier.size(8.dp))
                Text(
                    text = otherAttachmentLabels,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.size(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onPublishNow,
                    enabled = !busy,
                    shape = FlaxiaPillShape,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    if (publishing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = LocalContentColor.current,
                        )
                    } else {
                        Text(stringResource(R.string.scheduled_publish_now))
                    }
                }
                OutlinedButton(
                    onClick = onEdit,
                    enabled = !busy,
                    shape = FlaxiaPillShape,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = stringResource(R.string.scheduled_edit_content_desc),
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.scheduled_edit))
                }
                OutlinedButton(
                    onClick = onDelete,
                    enabled = !busy,
                    shape = FlaxiaPillShape,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                ) {
                    if (deleting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.error,
                        )
                    } else {
                        Text(stringResource(R.string.scheduled_delete))
                    }
                }
            }
        }
    }
}

@Composable
private fun EditScheduledDialog(
    post: Post,
    viewModel: ScheduledViewModel,
    onDismiss: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val pending = post.id in uiState.pendingEditIds
    var text by remember(post.id) { mutableStateOf(post.text) }
    val initialLocal = remember(post.id, post.scheduledAt) {
        post.scheduledAt
            ?.takeIf { it.isNotBlank() }
            ?.let { iso ->
                val instant = runCatching { Instant.parse(iso) }.getOrNull()
                    ?: runCatching { OffsetDateTime.parse(iso).toInstant() }.getOrNull()
                instant?.atZone(ZoneId.systemDefault())?.toLocalDateTime()
            }
            ?: LocalDateTime.now().plusHours(1).withSecond(0).withNano(0)
    }
    var selectedDateTime by remember(post.id) { mutableStateOf(initialLocal) }
    var showDatePicker by remember { mutableStateOf(false) }
    var pendingDate by remember { mutableStateOf<LocalDate?>(null) }

    LaunchedEffect(uiState.rescheduledPostId) {
        if (uiState.rescheduledPostId == post.id) {
            viewModel.consumeRescheduledPostId()
            onDismiss()
        }
    }

    val textError = PostText.validationError(text)
    val selectedFormatted = remember(selectedDateTime) {
        formatScheduledDateTime(formatLocalDateTimeForSchedule(selectedDateTime))
    }
    val originalScheduledLabel = remember(post.scheduledAt) {
        formatScheduledDateTime(post.scheduledAt.orEmpty())
    }

    AlertDialog(
        onDismissRequest = { if (!pending) onDismiss() },
        title = {
            Text(
                text = stringResource(R.string.scheduled_edit_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text = stringResource(R.string.scheduled_edit_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !pending,
                    shape = FlaxiaInputShape,
                    label = { Text(stringResource(R.string.scheduled_edit_text_label)) },
                    isError = textError != null,
                    maxLines = 8,
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (textError != null) {
                        InlineError(
                            message = stringResource(R.string.scheduled_edit_text_error),
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                    CounterText(count = text.length, max = PostText.MAX_LENGTH)
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.scheduled_edit_date_label),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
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
                                R.string.scheduled_time_label,
                                originalScheduledLabel,
                            ),
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Surface(
                    shape = FlaxiaPillShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Text(
                        text = stringResource(
                            R.string.scheduled_edit_selected_datetime,
                            selectedFormatted,
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { showDatePicker = true },
                    enabled = !pending,
                    shape = FlaxiaPillShape,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.DateRange,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.scheduled_edit_change_datetime))
                }
                val rescheduleError = uiState.rescheduleError
                if (rescheduleError != null) {
                    Spacer(Modifier.height(8.dp))
                    InlineError(rescheduleError)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { viewModel.reschedulePost(post, text, selectedDateTime) },
                enabled = textError == null && !pending,
                shape = FlaxiaPillShape,
            ) {
                if (pending) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = LocalContentColor.current,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.scheduled_edit_updating))
                } else {
                    Text(stringResource(R.string.scheduled_edit_confirm))
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !pending,
            ) {
                Text(stringResource(R.string.scheduled_edit_cancel))
            }
        },
        shape = FlaxiaDialogShape,
        containerColor = MaterialTheme.colorScheme.surface,
    )

    if (showDatePicker) {
        ScheduledEditDatePickerDialog(
            initialLocal = selectedDateTime,
            onDismiss = { showDatePicker = false },
            onDateSelected = { date ->
                showDatePicker = false
                pendingDate = date
            },
        )
    }
    val selectedDate = pendingDate
    if (selectedDate != null) {
        ScheduledEditTimePickerDialog(
            date = selectedDate,
            initialHour = selectedDateTime.hour,
            initialMinute = selectedDateTime.minute,
            onDismiss = { pendingDate = null },
            onConfirm = { localDateTime ->
                pendingDate = null
                selectedDateTime = localDateTime
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScheduledEditDatePickerDialog(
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
                Text(stringResource(R.string.scheduled_edit_picker_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.scheduled_edit_cancel))
            }
        },
    ) {
        Column {
            Text(
                text = stringResource(R.string.scheduled_edit_date_picker_title),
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
private fun ScheduledEditTimePickerDialog(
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
                text = stringResource(R.string.scheduled_edit_time_picker_title),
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
                Text(stringResource(R.string.scheduled_edit_picker_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.scheduled_edit_cancel))
            }
        },
        shape = FlaxiaDialogShape,
        containerColor = MaterialTheme.colorScheme.surface,
    )
}
