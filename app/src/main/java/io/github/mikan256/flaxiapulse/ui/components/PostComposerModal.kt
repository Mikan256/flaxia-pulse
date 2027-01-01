package io.github.mikan256.flaxiapulse.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import io.github.mikan256.flaxiapulse.data.api.User
import io.github.mikan256.flaxiapulse.util.PostText

/**
 * Shared presentational composer bottom sheet used by the Timeline composer and the
 * quote-post composer. All state and callbacks stay with the caller; this composable only
 * renders the common shell (header, author row, text field + counter, optional suggestion /
 * quote / extras slots, cancel/submit footer).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PostComposerModal(
    onDismiss: () -> Unit,
    title: String,
    closeContentDescription: String,
    user: User?,
    fieldValue: TextFieldValue,
    onFieldValueChange: (TextFieldValue) -> Unit,
    textLength: Int,
    busy: Boolean,
    submitPending: Boolean,
    submitEnabled: Boolean,
    submitLabel: String,
    cancelLabel: String,
    placeholder: String,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
    statusLeading: @Composable (() -> Unit)? = null,
    suggestions: @Composable (() -> Unit)? = null,
    quotePreview: @Composable (() -> Unit)? = null,
    extras: @Composable ColumnScope.() -> Unit = {},
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scrollState = rememberScrollState()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        modifier = modifier,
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
                    text = title,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                IconButton(onClick = onDismiss, enabled = !busy) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = closeContentDescription,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (user != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    UserAvatar(
                        avatarKey = user.avatarKey,
                        username = user.username,
                        displayName = user.displayName,
                        size = 36.dp,
                        badgeType = user.badgeType,
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = user.displayName?.takeIf { it.isNotBlank() }
                                ?: user.username,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                        if (user.username.isNotBlank()) {
                            Text(
                                text = "@${user.username}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = fieldValue,
                onValueChange = onFieldValueChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 128.dp),
                shape = FlaxiaInputShape,
                placeholder = { Text(placeholder) },
                enabled = !busy,
                isError = textLength > PostText.MAX_LENGTH,
                maxLines = 8,
            )

            Spacer(Modifier.size(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                statusLeading?.invoke()
                Spacer(Modifier.weight(1f))
                CounterText(count = textLength, max = PostText.MAX_LENGTH)
            }

            suggestions?.invoke()
            quotePreview?.invoke()
            extras()

            Spacer(Modifier.size(8.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(Modifier.size(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onDismiss, enabled = !busy) {
                    Text(cancelLabel)
                }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = onSubmit,
                    enabled = submitEnabled,
                    shape = FlaxiaPillShape,
                ) {
                    if (submitPending) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    } else {
                        Text(submitLabel)
                    }
                }
            }
        }
    }
}
