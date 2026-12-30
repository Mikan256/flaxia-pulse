package io.github.mikan256.flaxiapulse.ui.account

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import io.github.mikan256.flaxiapulse.R
import io.github.mikan256.flaxiapulse.data.api.User
import io.github.mikan256.flaxiapulse.data.auth.AuthState
import io.github.mikan256.flaxiapulse.ui.components.FlaxiaInputShape
import io.github.mikan256.flaxiapulse.ui.components.FlaxiaPillShape
import io.github.mikan256.flaxiapulse.ui.components.InlineError
import io.github.mikan256.flaxiapulse.ui.components.UserAvatar
import io.github.mikan256.flaxiapulse.util.BoundedReadResult
import io.github.mikan256.flaxiapulse.util.MediaUrls
import io.github.mikan256.flaxiapulse.util.NAME_COLOR_PALETTE
import io.github.mikan256.flaxiapulse.util.readBytesBounded
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileEditScreen(
    viewModel: ProfileEditViewModel,
    onBack: () -> Unit,
    @Suppress("UNUSED_PARAMETER") onLoggedOut: () -> Unit = {},
) {
    val authState by viewModel.authState.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var headerPreviewUri by remember { mutableStateOf<Uri?>(null) }

    LaunchedEffect(uiState.message) {
        val message = uiState.message ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.consumeMessage()
    }

    LaunchedEffect(uiState.error) {
        val error = uiState.error ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(error)
        viewModel.clearError()
    }

    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val resolver = context.contentResolver
            val mimeType = resolver.getType(uri)
            if (mimeType != null && !mimeType.startsWith("image/")) {
                viewModel.onAvatarSelectionError()
                return@launch
            }
            val result = withContext(Dispatchers.IO) {
                val knownSize = queryOpenableSize(resolver, uri)
                if (knownSize != null && knownSize > ProfileEditViewModel.MAX_AVATAR_BYTES) {
                    null
                } else {
                    runCatching {
                        resolver.openInputStream(uri)?.use {
                            it.readBytesBounded(ProfileEditViewModel.MAX_AVATAR_BYTES)
                        }
                    }.getOrNull()
                }
            }
            // Only accept a bounded success; oversized, empty, or failed reads share the
            // same user-facing validation error.
            val bytes = (result as? BoundedReadResult.Success)?.bytes
            if (bytes == null || bytes.isEmpty()) {
                viewModel.onAvatarSelectionError()
                return@launch
            }
            viewModel.uploadAvatar(
                bytes = bytes,
                contentType = mimeType?.takeIf { it.isNotBlank() } ?: "image/jpeg",
            )
        }
    }

    val headerPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val resolver = context.contentResolver
            val mimeType = resolver.getType(uri)
            if (mimeType != null && !mimeType.startsWith("image/")) {
                viewModel.onHeaderSelectionError()
                return@launch
            }
            val contentType = mimeType?.trim()?.lowercase()?.takeIf { it.isNotBlank() } ?: "image/jpeg"
            if (contentType !in ProfileEditViewModel.ALLOWED_IMAGE_TYPES) {
                viewModel.onHeaderSelectionError()
                return@launch
            }
            val filename = withContext(Dispatchers.IO) {
                queryOpenableDisplayName(resolver, uri)
            }.orEmpty().ifBlank { "header.jpg" }
            val result = withContext(Dispatchers.IO) {
                val knownSize = queryOpenableSize(resolver, uri)
                if (knownSize != null && knownSize > ProfileEditViewModel.MAX_HEADER_BYTES) {
                    null
                } else {
                    runCatching {
                        resolver.openInputStream(uri)?.use {
                            it.readBytesBounded(ProfileEditViewModel.MAX_HEADER_BYTES)
                        }
                    }.getOrNull()
                }
            }
            val bytes = (result as? BoundedReadResult.Success)?.bytes
            if (bytes == null || bytes.isEmpty()) {
                viewModel.onHeaderSelectionError()
                return@launch
            }
            headerPreviewUri = uri
            viewModel.onHeaderSelected(bytes, filename, contentType)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.profile_edit_title),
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
            when (val state = authState) {
                AuthState.Loading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                }
                AuthState.LoggedOut -> {
                    LoggedOutContent(onBack = onBack)
                }
                is AuthState.LoggedIn -> {
                    ProfileEditContent(
                        user = state.user,
                        uiState = uiState,
                        viewModel = viewModel,
                        headerPreviewUri = headerPreviewUri,
                        onPickHeader = { headerPicker.launch("image/*") },
                        onPickAvatar = { avatarPicker.launch("image/*") },
                        onRemoveHeader = {
                            headerPreviewUri = null
                            viewModel.onRemoveHeader()
                        },
                    )
                }
            }
        }
    }
}

private fun queryOpenableSize(resolver: ContentResolver, uri: Uri): Long? =
    runCatching {
        resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (index >= 0 && !cursor.isNull(index)) cursor.getLong(index) else null
            } else {
                null
            }
        }
    }.getOrNull()

private fun queryOpenableDisplayName(resolver: ContentResolver, uri: Uri): String? =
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

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun ProfileEditContent(
    user: User,
    uiState: ProfileEditUiState,
    viewModel: ProfileEditViewModel,
    headerPreviewUri: Uri?,
    onPickHeader: () -> Unit,
    onPickAvatar: () -> Unit,
    onRemoveHeader: () -> Unit,
) {
    val trimmedDisplayName = uiState.displayName.trim()
    val displayNameInvalid =
        trimmedDisplayName.isEmpty() ||
            trimmedDisplayName.length > ProfileEditViewModel.MAX_DISPLAY_NAME_LENGTH
    val displayNameCounterOver =
        uiState.displayName.length > ProfileEditViewModel.MAX_DISPLAY_NAME_LENGTH
    val bioInvalid = uiState.bio.length > ProfileEditViewModel.MAX_BIO_LENGTH
    val canSave =
        !uiState.isSaving && !uiState.isUploadingAvatar && !displayNameInvalid && !bioInvalid

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        FormSectionLabel(stringResource(R.string.profile_edit_header_title))
        val headerImageModel: Any? = when {
            headerPreviewUri != null -> headerPreviewUri
            uiState.removeHeader || uiState.pendingHeader != null -> null
            else -> MediaUrls.headerUrl(uiState.headerKey)
        }
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(160.dp),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                if (headerImageModel != null) {
                    AsyncImage(
                        model = headerImageModel,
                        contentDescription = stringResource(R.string.profile_edit_header_content_description),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize(),
                    )
                } else {
                    Text(
                        text = when {
                            uiState.pendingHeader != null -> uiState.pendingHeader.filename
                            else -> stringResource(R.string.profile_edit_header_none)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        }
        uiState.pendingHeader?.let { pending ->
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.profile_edit_header_selected_format, pending.filename),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (uiState.removeHeader) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.profile_edit_header_removed_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(10.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = onPickHeader,
                enabled = !uiState.isSaving,
                shape = FlaxiaPillShape,
            ) {
                Text(stringResource(R.string.profile_edit_header_change))
            }
            if (!uiState.removeHeader &&
                (!uiState.headerKey.isNullOrBlank() || uiState.pendingHeader != null)
            ) {
                OutlinedButton(
                    onClick = onRemoveHeader,
                    enabled = !uiState.isSaving,
                    shape = FlaxiaPillShape,
                ) {
                    Text(stringResource(R.string.profile_edit_header_remove))
                }
            }
        }
        Spacer(Modifier.height(24.dp))

        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            UserAvatar(
                avatarKey = user.avatarKey,
                username = user.username,
                displayName = user.displayName,
                size = 88.dp,
            )
            Spacer(Modifier.height(14.dp))
            if (uiState.isUploadingAvatar) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.profile_edit_avatar_uploading),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                OutlinedButton(
                    onClick = onPickAvatar,
                    enabled = !uiState.isSaving,
                    shape = FlaxiaPillShape,
                ) {
                    Text(stringResource(R.string.profile_edit_change_avatar))
                }
            }
        }
        Spacer(Modifier.height(24.dp))
        OutlinedTextField(
            value = uiState.displayName,
            onValueChange = viewModel::onDisplayNameChange,
            modifier = Modifier.fillMaxWidth(),
            shape = FlaxiaInputShape,
            label = { Text(stringResource(R.string.profile_edit_display_name)) },
            singleLine = true,
            enabled = !uiState.isSaving,
            isError = displayNameInvalid,
            supportingText = {
                Text(
                    text = stringResource(
                        R.string.counter_format,
                        uiState.displayName.length,
                        ProfileEditViewModel.MAX_DISPLAY_NAME_LENGTH,
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (displayNameInvalid || displayNameCounterOver) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            },
        )
        Spacer(Modifier.height(20.dp))
        NameColorSection(
            previewName = uiState.displayName.trim().ifEmpty {
                user.displayName.orEmpty().ifBlank { user.username }
            },
            nameColor = uiState.nameColor,
            isPlus = uiState.isPlus,
            enabled = !uiState.isSaving,
            onSelectNameColor = viewModel::onSelectNameColor,
        )
        Spacer(Modifier.height(20.dp))
        OutlinedTextField(
            value = uiState.bio,
            onValueChange = viewModel::onBioChange,
            modifier = Modifier.fillMaxWidth(),
            shape = FlaxiaInputShape,
            label = { Text(stringResource(R.string.profile_edit_bio)) },
            enabled = !uiState.isSaving,
            isError = bioInvalid,
            minLines = 4,
            maxLines = 8,
            supportingText = {
                Text(
                    text = stringResource(
                        R.string.counter_format,
                        uiState.bio.length,
                        ProfileEditViewModel.MAX_BIO_LENGTH,
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (bioInvalid) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            },
        )
        Spacer(Modifier.height(20.dp))
        TitlesSection(
            uiState = uiState,
            viewModel = viewModel,
        )
        Spacer(Modifier.height(24.dp))
        Button(
            onClick = viewModel::save,
            enabled = canSave,
            shape = FlaxiaPillShape,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
        ) {
            if (uiState.isSaving) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            } else {
                Text(stringResource(R.string.profile_edit_save))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun NameColorSection(
    previewName: String,
    nameColor: String?,
    isPlus: Boolean,
    enabled: Boolean,
    onSelectNameColor: (String?) -> Unit,
) {
    val normalizedSelected = if (isPlus) nameColor?.trim()?.lowercase() else null
    val selectedColor = parseHexColor(normalizedSelected)
    Column(modifier = Modifier.fillMaxWidth()) {
        FormSectionLabel(stringResource(R.string.profile_edit_name_color_title))
        if (!isPlus) {
            Text(
                text = stringResource(R.string.profile_edit_name_color_plus_required),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
        }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Text(
                text = previewName,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = selectedColor ?: MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            )
        }
        Spacer(Modifier.height(14.dp))
        val swatchAlpha = if (isPlus) 1f else 0.35f
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            NAME_COLOR_PALETTE.forEach { hex ->
                val selected = isPlus && normalizedSelected == hex.lowercase()
                val color = parseHexColor(hex) ?: return@forEach
                val swatchDescription = stringResource(
                    R.string.profile_edit_name_color_swatch_content_description,
                    hex,
                )
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .border(
                            width = if (selected) 2.dp else 1.dp,
                            color = if (selected) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            },
                            shape = CircleShape,
                        )
                        .padding(4.dp)
                        .clip(CircleShape)
                        .background(color.copy(alpha = swatchAlpha))
                        .then(
                            if (isPlus && enabled) {
                                Modifier
                                    .clickable { onSelectNameColor(hex) }
                                    .semantics { contentDescription = swatchDescription }
                            } else {
                                Modifier.semantics { contentDescription = swatchDescription }
                            },
                        ),
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        FilterChip(
            selected = normalizedSelected == null,
            onClick = { onSelectNameColor(null) },
            enabled = isPlus && enabled,
            shape = FlaxiaPillShape,
            label = { Text(stringResource(R.string.profile_edit_name_color_default)) },
        )
    }
}

private fun parseHexColor(hex: String?): Color? {
    val raw = hex?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return runCatching { Color(android.graphics.Color.parseColor(raw)) }.getOrNull()
}

@Composable
private fun TitlesSection(
    uiState: ProfileEditUiState,
    viewModel: ProfileEditViewModel,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        FormSectionLabel(stringResource(R.string.profile_edit_titles_title))
        when {
            uiState.isLoadingTitles -> {
                Row(
                    modifier = Modifier.padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.profile_edit_titles_loading),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            uiState.titlesError != null -> {
                InlineError(uiState.titlesError)
                TextButton(
                    onClick = viewModel::loadTitles,
                    enabled = !uiState.isSaving,
                ) {
                    Text(stringResource(R.string.action_retry))
                }
            }
            else -> {
                if (uiState.titles.isEmpty()) {
                    Text(
                        text = stringResource(R.string.profile_edit_titles_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                } else {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            TitleOptionRow(
                                selected = uiState.selectedTitleId == null,
                                onClick = { viewModel.onSelectTitle(null) },
                                enabled = !uiState.isSaving,
                                label = stringResource(R.string.profile_edit_titles_none),
                                description = null,
                                iconContent = null,
                            )
                            uiState.titles.forEach { title ->
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 12.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant,
                                )
                                val name = title.nameJa?.takeIf { it.isNotBlank() } ?: title.name
                                val description =
                                    (title.descriptionJa?.takeIf { it.isNotBlank() } ?: title.description)
                                        .takeIf { it.isNotBlank() }
                                TitleOptionRow(
                                    selected = uiState.selectedTitleId == title.id,
                                    onClick = { viewModel.onSelectTitle(title.id) },
                                    enabled = !uiState.isSaving,
                                    label = name,
                                    description = description,
                                    iconContent = { TitleIcon(title.icon, name) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TitleOptionRow(
    selected: Boolean,
    onClick: () -> Unit,
    enabled: Boolean,
    label: String,
    description: String?,
    iconContent: (@Composable () -> Unit)?,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (selected) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                } else {
                    Color.Transparent
                },
            )
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(
            selected = selected,
            onClick = onClick,
            enabled = enabled,
        )
        if (iconContent != null) {
            Box(
                modifier = Modifier.size(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                iconContent()
            }
            Spacer(Modifier.width(8.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (!description.isNullOrBlank()) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun TitleIcon(icon: String?, contentDescription: String) {
    val value = icon?.trim().orEmpty()
    if (value.isEmpty()) return
    if (value.startsWith("http://") || value.startsWith("https://") || value.startsWith("/")) {
        AsyncImage(
            model = MediaUrls.resolveUrl(value),
            contentDescription = contentDescription,
            modifier = Modifier.size(24.dp),
            contentScale = ContentScale.Fit,
        )
    } else {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
        )
    }
}

@Composable
private fun FormSectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        letterSpacing = 0.9.sp,
        modifier = modifier.padding(start = 2.dp, bottom = 8.dp),
    )
}

@Composable
private fun LoggedOutContent(onBack: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .width(36.dp)
                .height(3.dp)
                .clip(FlaxiaPillShape)
                .background(MaterialTheme.colorScheme.primary),
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.profile_edit_login_required),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(20.dp))
        OutlinedButton(
            onClick = onBack,
            shape = FlaxiaPillShape,
        ) {
            Text(stringResource(R.string.action_back))
        }
    }
}
