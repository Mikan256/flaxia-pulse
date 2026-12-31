package io.github.mikan256.flaxiapulse.ui.settings

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import io.github.mikan256.flaxiapulse.FlaxiaPulseApp
import io.github.mikan256.flaxiapulse.R
import io.github.mikan256.flaxiapulse.data.api.ApiException
import io.github.mikan256.flaxiapulse.data.api.Stamp
import io.github.mikan256.flaxiapulse.data.api.toUserMessage
import io.github.mikan256.flaxiapulse.data.auth.AuthState
import io.github.mikan256.flaxiapulse.data.repository.ExtrasRepository
import io.github.mikan256.flaxiapulse.ui.components.FlaxiaDialogShape
import io.github.mikan256.flaxiapulse.ui.components.FlaxiaInputShape
import io.github.mikan256.flaxiapulse.ui.components.FlaxiaPillShape
import io.github.mikan256.flaxiapulse.ui.components.InlineError
import io.github.mikan256.flaxiapulse.util.BoundedReadResult
import io.github.mikan256.flaxiapulse.util.MediaUrls
import io.github.mikan256.flaxiapulse.util.readBytesBounded
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val FREE_STAMP_LIMIT = 5
private const val PLUS_STAMP_LIMIT = 1000
private const val MAX_STAMP_NAME_LENGTH = 30
private const val MAX_STAMP_IMAGE_BYTES = 5 * 1024 * 1024

@Composable
fun StampSettingsSection(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val container = (context.applicationContext as FlaxiaPulseApp).container
    val extrasRepository = container.extrasRepository
    val stampDeletedMessage = stringResource(R.string.stamp_deleted_message)
    val stampCreatedMessage = stringResource(R.string.stamp_created_message)
    val authState by container.authRepository.authState.collectAsStateWithLifecycle()
    val isLoggedIn = authState is AuthState.LoggedIn
    val user = (authState as? AuthState.LoggedIn)?.user
    val isPlus = user?.badgeType == "flaxia_plus"
    val limit = if (isPlus) PLUS_STAMP_LIMIT else FREE_STAMP_LIMIT

    val scope = rememberCoroutineScope()
    var stamps by remember { mutableStateOf<List<Stamp>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var refreshKey by remember { mutableIntStateOf(0) }
    var message by remember { mutableStateOf<String?>(null) }
    var actionError by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<Stamp?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }

    LaunchedEffect(isLoggedIn, refreshKey) {
        if (!isLoggedIn) {
            stamps = emptyList()
            isLoading = false
            loadError = null
            return@LaunchedEffect
        }
        isLoading = true
        loadError = null
        try {
            stamps = extrasRepository.getMyStamps().stamps
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            loadError = e.toUserMessage()
        } finally {
            isLoading = false
        }
    }

    val performDelete: (Stamp) -> Unit = { stamp ->
        if (!busy) {
            pendingDelete = null
            busy = true
            message = null
            actionError = null
            scope.launch {
                try {
                    extrasRepository.deleteStamp(stamp.id)
                    message = stampDeletedMessage
                    refreshKey++
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    actionError = stampDeleteErrorMessage(context, e)
                } finally {
                    busy = false
                }
            }
        }
    }

    SettingsSection(
        title = stringResource(R.string.settings_section_stamps),
        description = stringResource(R.string.settings_section_stamps_desc),
        modifier = modifier,
    ) {
        if (!isLoggedIn) {
            SettingsHintRow(
                text = stringResource(R.string.stamp_login_required),
                icon = Icons.Default.Star,
            )
        } else {
            Column(modifier = Modifier.fillMaxWidth()) {
                val currentLoadError = loadError
                val currentMessage = message
                val currentActionError = actionError
                if (isLoading && stamps.isEmpty()) {
                    SettingsLoadingRow(text = stringResource(R.string.stamp_loading))
                } else if (currentLoadError != null && stamps.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 16.dp),
                    ) {
                        InlineError(currentLoadError)
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = { refreshKey++ },
                            shape = FlaxiaPillShape,
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text(stringResource(R.string.action_retry))
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SettingsIconBadge(icon = Icons.Default.Star)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.stamp_list_title),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.stamp_count_format, stamps.size, limit),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (stamps.isEmpty()) {
                        SettingsDivider()
                        Text(
                            text = stringResource(R.string.stamp_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        )
                    } else {
                        SettingsDivider()
                        stamps.forEachIndexed { index, stamp ->
                            if (index > 0) {
                                SettingsDivider()
                            }
                            StampRow(
                                stamp = stamp,
                                busy = busy,
                                onDelete = { pendingDelete = stamp },
                            )
                        }
                    }
                    if (currentLoadError != null) {
                        SettingsDivider()
                        InlineError(
                            message = currentLoadError,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        )
                    }
                    SettingsDivider()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 16.dp),
                    ) {
                        if (currentMessage != null) {
                            SettingsStatusLine(
                                text = currentMessage,
                                tone = SettingsStatusTone.POSITIVE,
                            )
                            Spacer(Modifier.height(10.dp))
                        }
                        if (currentActionError != null) {
                            InlineError(currentActionError)
                            Spacer(Modifier.height(10.dp))
                        }
                        Button(
                            onClick = {
                                actionError = null
                                message = null
                                showCreateDialog = true
                            },
                            enabled = stamps.size < limit && !busy,
                            shape = FlaxiaPillShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp),
                        ) {
                            Text(stringResource(R.string.stamp_add))
                        }
                        if (stamps.size >= limit) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = stringResource(
                                    if (isPlus) R.string.stamp_limit_plus else R.string.stamp_limit_free,
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }

    val deleteTarget = pendingDelete
    if (deleteTarget != null) {
        AlertDialog(
            onDismissRequest = { if (!busy) pendingDelete = null },
            title = { Text(stringResource(R.string.stamp_delete_confirm_title)) },
            confirmButton = {
                TextButton(
                    onClick = { performDelete(deleteTarget) },
                    enabled = !busy,
                ) {
                    Text(
                        text = stringResource(R.string.action_delete),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { if (!busy) pendingDelete = null },
                    enabled = !busy,
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
            shape = FlaxiaDialogShape,
            containerColor = MaterialTheme.colorScheme.surface,
        )
    }

    if (showCreateDialog && isLoggedIn) {
        CreateStampDialog(
            isPlus = isPlus,
            limit = limit,
            extrasRepository = extrasRepository,
            onDismiss = { showCreateDialog = false },
            onCreated = {
                showCreateDialog = false
                actionError = null
                message = stampCreatedMessage
                refreshKey++
            },
        )
    }
}

@Composable
private fun StampRow(
    stamp: Stamp,
    busy: Boolean,
    onDelete: () -> Unit,
) {
    val imageUrl = remember(stamp.url) { MediaUrls.resolveUrl(stamp.url) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.size(46.dp),
        ) {
            AsyncImage(
                model = imageUrl,
                contentDescription = null,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(4.dp)
                    .clip(RoundedCornerShape(10.dp)),
                contentScale = ContentScale.Crop,
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stamp.name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(1.dp))
            Text(
                text = stringResource(R.string.stamp_token_format, stamp.name),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(
            onClick = onDelete,
            enabled = !busy,
        ) {
            Icon(
                imageVector = Icons.Default.Delete,
                contentDescription = stringResource(R.string.stamp_delete_content_description),
                tint = if (busy) {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
    }
}

@Composable
private fun CreateStampDialog(
    isPlus: Boolean,
    limit: Int,
    extrasRepository: ExtrasRepository,
    onDismiss: () -> Unit,
    onCreated: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val imageErrorText = stringResource(R.string.stamp_image_error)
    var name by remember { mutableStateOf("") }
    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var imageBytes by remember { mutableStateOf<ByteArray?>(null) }
    var imageFilename by remember { mutableStateOf("stamp.png") }
    var imageContentType by remember { mutableStateOf("image/png") }
    var imageError by remember { mutableStateOf<String?>(null) }
    var submitError by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var readingImage by remember { mutableStateOf(false) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            readingImage = true
            imageError = null
            submitError = null
            try {
                val filename = withContext(Dispatchers.IO) {
                    stampDisplayName(context.contentResolver, uri)
                }
                val contentType = stampImageMimeType(context.contentResolver, uri, filename)
                if (contentType == null) {
                    imageError = imageErrorText
                    return@launch
                }
                val readResult = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.use {
                            it.readBytesBounded(MAX_STAMP_IMAGE_BYTES)
                        }
                    }.getOrNull()
                }
                val bytes = (readResult as? BoundedReadResult.Success)?.bytes
                if (bytes == null || bytes.isEmpty()) {
                    imageError = imageErrorText
                    return@launch
                }
                selectedUri = uri
                imageBytes = bytes
                imageFilename = filename?.takeIf { it.isNotBlank() } ?: "stamp.png"
                imageContentType = contentType
            } finally {
                readingImage = false
            }
        }
    }

    val nameValid = name.length in 1..MAX_STAMP_NAME_LENGTH
    val canSubmit = imageBytes != null && nameValid && !busy && !readingImage

    val onSubmit: () -> Unit = {
        val bytes = imageBytes
        if (bytes != null && nameValid && !busy && !readingImage) {
            busy = true
            submitError = null
            scope.launch {
                try {
                    extrasRepository.createStamp(bytes, imageFilename, imageContentType, name)
                    onCreated()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: ApiException) {
                    submitError = stampCreateErrorMessage(context, e, isPlus)
                } catch (e: Exception) {
                    submitError = e.toUserMessage()
                } finally {
                    busy = false
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = {
            Text(
                text = stringResource(R.string.stamp_create_title),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
            ) {
                val previewUri = selectedUri
                if (previewUri != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.size(72.dp),
                        ) {
                            AsyncImage(
                                model = previewUri,
                                contentDescription = stringResource(R.string.stamp_image_content_description),
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop,
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        OutlinedButton(
                            onClick = { imagePicker.launch("image/*") },
                            enabled = !busy && !readingImage,
                            shape = FlaxiaPillShape,
                        ) {
                            Text(
                                stringResource(
                                    if (readingImage) R.string.stamp_image_loading else R.string.stamp_image_change,
                                ),
                            )
                        }
                    }
                } else {
                    OutlinedButton(
                        onClick = { imagePicker.launch("image/*") },
                        enabled = !busy && !readingImage,
                        shape = FlaxiaPillShape,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            stringResource(
                                if (readingImage) R.string.stamp_image_loading else R.string.stamp_image_select,
                            ),
                        )
                    }
                }
                val currentImageError = imageError
                if (currentImageError != null) {
                    Spacer(Modifier.height(6.dp))
                    InlineError(currentImageError)
                }
                Spacer(Modifier.height(14.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { raw ->
                        name = raw
                            .filter { ch ->
                                ch in 'A'..'Z' || ch in 'a'..'z' || ch in '0'..'9' || ch == '_'
                            }
                            .take(MAX_STAMP_NAME_LENGTH)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = FlaxiaInputShape,
                    label = { Text(stringResource(R.string.stamp_name_label)) },
                    placeholder = { Text(stringResource(R.string.stamp_name_placeholder)) },
                    singleLine = true,
                    enabled = !busy,
                    supportingText = {
                        Text(
                            text = stringResource(R.string.stamp_name_helper),
                            style = MaterialTheme.typography.labelSmall,
                        )
                    },
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.stamp_name_preview_format, name),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.stamp_notes),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val currentSubmitError = submitError
                if (currentSubmitError != null) {
                    Spacer(Modifier.height(8.dp))
                    InlineError(currentSubmitError)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onSubmit,
                enabled = canSubmit,
                shape = FlaxiaPillShape,
            ) {
                if (busy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    Text(stringResource(R.string.stamp_create_submit))
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !busy,
            ) {
                Text(stringResource(R.string.action_cancel))
            }
        },
        shape = FlaxiaDialogShape,
        containerColor = MaterialTheme.colorScheme.surface,
    )
}

private fun stampDisplayName(resolver: ContentResolver, uri: Uri): String? =
    runCatching {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0 && !cursor.isNull(index)) cursor.getString(index) else null
            } else {
                null
            }
        }
    }.getOrNull()

private fun stampImageMimeType(
    resolver: ContentResolver,
    uri: Uri,
    filename: String?,
): String? {
    val declared = runCatching { resolver.getType(uri) }.getOrNull()?.lowercase()
    val normalized = when (declared) {
        "image/jpeg", "image/jpg" -> "image/jpeg"
        "image/png" -> "image/png"
        "image/gif" -> "image/gif"
        "image/webp" -> "image/webp"
        else -> null
    }
    if (normalized != null) return normalized
    if (!declared.isNullOrBlank() && declared != "application/octet-stream" && declared != "*/*") {
        return null
    }
    return when (filename?.substringAfterLast('.', "")?.lowercase().orEmpty()) {
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "gif" -> "image/gif"
        "webp" -> "image/webp"
        else -> null
    }
}

private fun stampCreateErrorMessage(
    context: Context,
    e: ApiException,
    isPlus: Boolean,
): String = when {
    e.status == 429 -> context.getString(R.string.stamp_error_rate_limited)
    e.status == 409 -> context.getString(R.string.stamp_error_duplicate)
    e.status == 403 -> context.getString(
        if (isPlus) R.string.stamp_limit_plus else R.string.stamp_limit_free,
    )
    e.status == 413 -> context.getString(R.string.stamp_error_too_large)
    e.status == 400 -> {
        val code = e.errorCode.orEmpty()
        when {
            code.contains("too large", ignoreCase = true) ->
                context.getString(R.string.stamp_error_too_large)
            code.contains("already exists", ignoreCase = true) ->
                context.getString(R.string.stamp_error_duplicate)
            else -> context.getString(R.string.stamp_error_invalid)
        }
    }
    else -> e.toUserMessage()
}

private fun stampDeleteErrorMessage(context: Context, e: Exception): String = when {
    e is ApiException && e.status == 404 -> context.getString(R.string.stamp_error_not_found)
    e is ApiException && e.status == 429 -> context.getString(R.string.stamp_error_rate_limited)
    else -> e.toUserMessage()
}
