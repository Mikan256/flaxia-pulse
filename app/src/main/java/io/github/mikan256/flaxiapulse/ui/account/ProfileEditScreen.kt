package io.github.mikan256.flaxiapulse.ui.account

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.mikan256.flaxiapulse.R
import io.github.mikan256.flaxiapulse.data.api.User
import io.github.mikan256.flaxiapulse.data.auth.AuthState
import io.github.mikan256.flaxiapulse.ui.components.UserAvatar
import io.github.mikan256.flaxiapulse.util.BoundedReadResult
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

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.profile_edit_title)) },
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
                        onPickAvatar = { avatarPicker.launch("image/*") },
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

@Composable
private fun ProfileEditContent(
    user: User,
    uiState: ProfileEditUiState,
    viewModel: ProfileEditViewModel,
    onPickAvatar: () -> Unit,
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
            .padding(horizontal = 24.dp, vertical = 16.dp),
    ) {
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
            Spacer(Modifier.height(12.dp))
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
                ) {
                    Text(stringResource(R.string.profile_edit_change_avatar))
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        OutlinedTextField(
            value = uiState.displayName,
            onValueChange = viewModel::onDisplayNameChange,
            modifier = Modifier.fillMaxWidth(),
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
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = uiState.bio,
            onValueChange = viewModel::onBioChange,
            modifier = Modifier.fillMaxWidth(),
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
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = viewModel::save,
            enabled = canSave,
            modifier = Modifier.fillMaxWidth(),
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

@Composable
private fun LoggedOutContent(onBack: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = stringResource(R.string.profile_edit_login_required),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(16.dp))
        OutlinedButton(onClick = onBack) {
            Text(stringResource(R.string.action_back))
        }
    }
}
