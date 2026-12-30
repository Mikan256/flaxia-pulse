package io.github.mikan256.flaxiapulse.ui.settings

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import io.github.mikan256.flaxiapulse.BuildConfig
import io.github.mikan256.flaxiapulse.FlaxiaPulseApp
import io.github.mikan256.flaxiapulse.R
import io.github.mikan256.flaxiapulse.data.api.ApiException
import io.github.mikan256.flaxiapulse.data.api.BugReportInput
import io.github.mikan256.flaxiapulse.data.api.BugReportResponse
import io.github.mikan256.flaxiapulse.data.api.toUserMessage
import io.github.mikan256.flaxiapulse.ui.components.CounterText
import io.github.mikan256.flaxiapulse.ui.components.FlaxiaInputShape
import io.github.mikan256.flaxiapulse.ui.components.FlaxiaPillShape
import io.github.mikan256.flaxiapulse.ui.components.InlineError
import io.github.mikan256.flaxiapulse.util.BoundedReadResult
import io.github.mikan256.flaxiapulse.util.readBytesBounded
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

private const val MAX_BUG_REPORT_SCREENSHOT_BYTES = 5 * 1024 * 1024
private const val MAX_BUG_REPORT_SUMMARY_LENGTH = 100
private const val MAX_BUG_REPORT_DETAILS_LENGTH = 5000
private const val MAX_BUG_REPORT_REPRODUCTION_LENGTH = 2000

private data class BugReportFeatureOption(
    val value: String,
    val labelRes: Int,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BugReportDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val container = (context.applicationContext as FlaxiaPulseApp).container
    val extrasRepository = container.extrasRepository
    val scope = rememberCoroutineScope()
    val screenshotErrorText = stringResource(R.string.bug_report_screenshot_error)
    val openIssueFailedText = stringResource(R.string.bug_report_open_issue_failed)

    var feature by remember { mutableStateOf("") }
    var featureExpanded by remember { mutableStateOf(false) }
    var summary by remember { mutableStateOf("") }
    var details by remember { mutableStateOf("") }
    var reproduction by remember { mutableStateOf("") }
    var screenshotUri by remember { mutableStateOf<Uri?>(null) }
    var screenshotBytes by remember { mutableStateOf<ByteArray?>(null) }
    var screenshotFilename by remember { mutableStateOf("screenshot.png") }
    var screenshotContentType by remember { mutableStateOf("image/png") }
    var screenshotConsent by remember { mutableStateOf(false) }
    var screenshotError by remember { mutableStateOf<String?>(null) }
    var readingScreenshot by remember { mutableStateOf(false) }
    var includeDiagnostics by remember { mutableStateOf(false) }
    var publicConfirmed by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var submitError by remember { mutableStateOf<String?>(null) }
    var openError by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<BugReportResponse?>(null) }

    val featureOptions = listOf(
        BugReportFeatureOption("", R.string.bug_report_feature_none),
        BugReportFeatureOption("timeline", R.string.bug_report_feature_timeline),
        BugReportFeatureOption("arcade", R.string.bug_report_feature_arcade),
        BugReportFeatureOption("chat", R.string.bug_report_feature_chat),
        BugReportFeatureOption("crowd", R.string.bug_report_feature_crowd),
        BugReportFeatureOption("account", R.string.bug_report_feature_account),
        BugReportFeatureOption("other", R.string.bug_report_feature_other),
    )
    val selectedFeatureLabel = stringResource(
        featureOptions.firstOrNull { it.value == feature }?.labelRes
            ?: R.string.bug_report_feature_none,
    )

    val screenshotPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            readingScreenshot = true
            screenshotError = null
            try {
                val filename = withContext(Dispatchers.IO) {
                    bugReportDisplayName(context.contentResolver, uri)
                }
                val contentType = bugReportImageMimeType(context.contentResolver, uri, filename)
                if (contentType == null) {
                    screenshotError = screenshotErrorText
                    return@launch
                }
                val readResult = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.use {
                            it.readBytesBounded(MAX_BUG_REPORT_SCREENSHOT_BYTES)
                        }
                    }.getOrNull()
                }
                val bytes = (readResult as? BoundedReadResult.Success)?.bytes
                if (bytes == null || bytes.isEmpty()) {
                    screenshotError = screenshotErrorText
                    return@launch
                }
                screenshotUri = uri
                screenshotBytes = bytes
                screenshotFilename = filename?.takeIf { it.isNotBlank() } ?: "screenshot.png"
                screenshotContentType = contentType
                screenshotConsent = false
            } finally {
                readingScreenshot = false
            }
        }
    }

    val summaryValid = summary.trim().isNotEmpty() &&
        summary.length <= MAX_BUG_REPORT_SUMMARY_LENGTH
    val detailsValid = details.trim().isNotEmpty() &&
        details.length <= MAX_BUG_REPORT_DETAILS_LENGTH
    val reproductionValid = reproduction.length <= MAX_BUG_REPORT_REPRODUCTION_LENGTH
    val hasScreenshot = screenshotBytes != null
    val canSubmit = summaryValid &&
        detailsValid &&
        reproductionValid &&
        publicConfirmed &&
        (!hasScreenshot || screenshotConsent) &&
        !busy &&
        !readingScreenshot &&
        result == null

    val onSubmit: () -> Unit = {
        if (summaryValid &&
            detailsValid &&
            reproductionValid &&
            publicConfirmed &&
            (!hasScreenshot || screenshotConsent) &&
            !busy &&
            !readingScreenshot &&
            result == null
        ) {
            busy = true
            submitError = null
            scope.launch {
                try {
                    val diagnosticsJson = if (includeDiagnostics) {
                        buildBugReportDiagnosticsJson()
                    } else {
                        null
                    }
                    val response = extrasRepository.submitBugReport(
                        BugReportInput(
                            feature = feature,
                            summary = summary.trim(),
                            details = details.trim(),
                            reproduction = reproduction.trim(),
                            language = "ja",
                            publicConfirmation = publicConfirmed,
                            screenshot = screenshotBytes,
                            screenshotFilename = if (screenshotBytes != null) screenshotFilename else null,
                            screenshotContentType = if (screenshotBytes != null) screenshotContentType else null,
                            screenshotConsent = screenshotConsent && screenshotBytes != null,
                            diagnosticsConsent = includeDiagnostics,
                            diagnostics = diagnosticsJson,
                        ),
                    )
                    result = response
                } catch (e: CancellationException) {
                    throw e
                } catch (e: ApiException) {
                    submitError = bugReportErrorMessage(context, e)
                } catch (e: Exception) {
                    submitError = e.toUserMessage()
                } finally {
                    busy = false
                }
            }
        }
    }

    val openIssue: (String) -> Unit = { url ->
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }.onFailure {
            openError = openIssueFailedText
        }
    }

    Dialog(
        onDismissRequest = { if (!busy) onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.4f)),
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 16.dp),
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                color = MaterialTheme.colorScheme.surface,
            ) {
                val currentResult = result
                if (currentResult != null) {
                    BugReportSuccessView(
                        result = currentResult,
                        openError = openError,
                        onOpenIssue = openIssue,
                        onClose = onDismiss,
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .windowInsetsPadding(WindowInsets.safeDrawing)
                            .imePadding(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 20.dp, end = 8.dp, top = 10.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.bug_report_title),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(
                                onClick = { if (!busy) onDismiss() },
                                enabled = !busy,
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = stringResource(R.string.action_close),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.bug_report_limits_note),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(14.dp))
                            ExposedDropdownMenuBox(
                                expanded = featureExpanded,
                                onExpandedChange = { if (!busy) featureExpanded = it },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                OutlinedTextField(
                                    value = selectedFeatureLabel,
                                    onValueChange = {},
                                    readOnly = true,
                                    shape = FlaxiaInputShape,
                                    enabled = !busy,
                                    label = { Text(stringResource(R.string.bug_report_feature_label)) },
                                    trailingIcon = {
                                        ExposedDropdownMenuDefaults.TrailingIcon(
                                            expanded = featureExpanded,
                                        )
                                    },
                                    modifier = Modifier
                                        .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                                        .fillMaxWidth(),
                                )
                            ExposedDropdownMenu(
                                expanded = featureExpanded,
                                onDismissRequest = { featureExpanded = false },
                            ) {
                                featureOptions.forEach { option ->
                                    DropdownMenuItem(
                                        text = { Text(stringResource(option.labelRes)) },
                                        onClick = {
                                            feature = option.value
                                            featureExpanded = false
                                        },
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        OutlinedTextField(
                            value = summary,
                            onValueChange = {
                                summary = it.take(MAX_BUG_REPORT_SUMMARY_LENGTH)
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = FlaxiaInputShape,
                            label = { Text(stringResource(R.string.bug_report_summary_label)) },
                            singleLine = true,
                            enabled = !busy,
                            isError = summary.isNotEmpty() && summary.trim().isEmpty(),
                            supportingText = {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = stringResource(R.string.bug_report_summary_helper),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    CounterText(
                                        count = summary.length,
                                        max = MAX_BUG_REPORT_SUMMARY_LENGTH,
                                    )
                                }
                            },
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = details,
                            onValueChange = {
                                details = it.take(MAX_BUG_REPORT_DETAILS_LENGTH)
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = FlaxiaInputShape,
                            label = { Text(stringResource(R.string.bug_report_details_label)) },
                            enabled = !busy,
                            minLines = 4,
                            maxLines = 8,
                            isError = details.length > MAX_BUG_REPORT_DETAILS_LENGTH ||
                                (details.isNotEmpty() && details.trim().isEmpty()),
                            supportingText = {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = stringResource(R.string.bug_report_details_helper),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    CounterText(
                                        count = details.length,
                                        max = MAX_BUG_REPORT_DETAILS_LENGTH,
                                    )
                                }
                            },
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = reproduction,
                            onValueChange = {
                                reproduction = it.take(MAX_BUG_REPORT_REPRODUCTION_LENGTH)
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = FlaxiaInputShape,
                            label = { Text(stringResource(R.string.bug_report_reproduction_label)) },
                            enabled = !busy,
                            minLines = 3,
                            maxLines = 6,
                            isError = reproduction.length > MAX_BUG_REPORT_REPRODUCTION_LENGTH,
                            supportingText = {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = stringResource(R.string.bug_report_reproduction_helper),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    CounterText(
                                        count = reproduction.length,
                                        max = MAX_BUG_REPORT_REPRODUCTION_LENGTH,
                                    )
                                }
                            },
                        )
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = stringResource(R.string.bug_report_screenshot_label),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.height(8.dp))
                        val previewUri = screenshotUri
                        if (previewUri != null) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                AsyncImage(
                                    model = previewUri,
                                    contentDescription = stringResource(
                                        R.string.bug_report_screenshot_content_description,
                                    ),
                                    modifier = Modifier
                                        .size(80.dp)
                                        .clip(RoundedCornerShape(14.dp)),
                                    contentScale = ContentScale.Crop,
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = screenshotFilename,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        OutlinedButton(
                                            onClick = { screenshotPicker.launch("image/*") },
                                            enabled = !busy && !readingScreenshot,
                                            shape = FlaxiaPillShape,
                                        ) {
                                            Text(
                                                stringResource(
                                                    if (readingScreenshot) {
                                                        R.string.bug_report_screenshot_loading
                                                    } else {
                                                        R.string.bug_report_screenshot_change
                                                    },
                                                ),
                                            )
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        TextButton(
                                            onClick = {
                                                screenshotUri = null
                                                screenshotBytes = null
                                                screenshotFilename = "screenshot.png"
                                                screenshotContentType = "image/png"
                                                screenshotConsent = false
                                                screenshotError = null
                                            },
                                            enabled = !busy && !readingScreenshot,
                                        ) {
                                            Text(stringResource(R.string.bug_report_screenshot_remove))
                                        }
                                    }
                                }
                            }
                        } else {
                            OutlinedButton(
                                onClick = { screenshotPicker.launch("image/*") },
                                enabled = !busy && !readingScreenshot,
                                shape = FlaxiaPillShape,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    stringResource(
                                        if (readingScreenshot) {
                                            R.string.bug_report_screenshot_loading
                                        } else {
                                            R.string.bug_report_screenshot_select
                                        },
                                    ),
                                )
                            }
                        }
                        val currentScreenshotError = screenshotError
                        if (currentScreenshotError != null) {
                            Spacer(Modifier.height(4.dp))
                            InlineError(currentScreenshotError)
                        }
                        if (screenshotBytes != null) {
                            Spacer(Modifier.height(8.dp))
                            ConsentCheckboxRow(
                                checked = screenshotConsent,
                                onCheckedChange = { screenshotConsent = it },
                                enabled = !busy,
                                text = stringResource(R.string.bug_report_screenshot_consent),
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        ConsentCheckboxRow(
                            checked = includeDiagnostics,
                            onCheckedChange = { includeDiagnostics = it },
                            enabled = !busy,
                            text = stringResource(R.string.bug_report_diagnostics_checkbox),
                        )
                        Spacer(Modifier.height(4.dp))
                        ConsentCheckboxRow(
                            checked = publicConfirmed,
                            onCheckedChange = { publicConfirmed = it },
                            enabled = !busy,
                            text = stringResource(R.string.bug_report_public_consent),
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        val currentSubmitError = submitError
                        if (currentSubmitError != null) {
                            InlineError(currentSubmitError)
                            Spacer(Modifier.height(8.dp))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TextButton(
                                onClick = onDismiss,
                                enabled = !busy,
                            ) {
                                Text(stringResource(R.string.action_cancel))
                            }
                            Spacer(Modifier.weight(1f))
                            Button(
                                onClick = onSubmit,
                                enabled = canSubmit,
                                shape = FlaxiaPillShape,
                            ) {
                                if (busy) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.onPrimary,
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(stringResource(R.string.bug_report_sending))
                                    }
                                } else {
                                    Text(stringResource(R.string.bug_report_submit))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
}

@Composable
private fun BugReportSuccessView(
    result: BugReportResponse,
    openError: String?,
    onOpenIssue: (String) -> Unit,
    onClose: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = stringResource(R.string.bug_report_success_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(14.dp))
        val issueNumber = result.issueNumber
        val issueUrl = result.issueUrl
        if (result.duplicate) {
            Text(
                text = if (issueNumber != null) {
                    stringResource(R.string.bug_report_duplicate_format, issueNumber)
                } else {
                    stringResource(R.string.bug_report_duplicate_without_number)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        } else if (issueNumber != null) {
            Text(
                text = stringResource(R.string.bug_report_issue_number_format, issueNumber),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
        }
        if (!issueUrl.isNullOrBlank()) {
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = { onOpenIssue(issueUrl) },
                shape = FlaxiaPillShape,
            ) {
                Text(stringResource(R.string.bug_report_open_issue))
            }
        }
        val currentOpenError = openError
        if (currentOpenError != null) {
            Spacer(Modifier.height(8.dp))
            InlineError(currentOpenError)
        }
        Spacer(Modifier.height(24.dp))
        TextButton(onClick = onClose) {
            Text(stringResource(R.string.action_close))
        }
    }
}

@Composable
private fun ConsentCheckboxRow(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean,
    text: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

private fun buildBugReportDiagnosticsJson(): String = buildJsonObject {
    put("appVersion", JsonPrimitive(BuildConfig.VERSION_NAME))
    put("commit", JsonPrimitive("unknown"))
    put("os", JsonPrimitive("Android ${Build.VERSION.RELEASE}"))
    put("browser", JsonPrimitive("Flaxia Pulse ${BuildConfig.VERSION_NAME}"))
    put("occurredAt", JsonPrimitive(Instant.now().toString()))
}.toString()

private fun bugReportDisplayName(resolver: ContentResolver, uri: Uri): String? =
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

private fun bugReportImageMimeType(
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

private fun bugReportErrorMessage(context: Context, e: ApiException): String = when {
    e.status == 401 -> context.getString(R.string.bug_report_error_login)
    e.status == 429 || e.errorCode == "rate_limited" ->
        context.getString(R.string.bug_report_error_rate_limited)
    e.errorCode == "public_confirmation_required" ->
        context.getString(R.string.bug_report_error_public_confirmation)
    e.errorCode == "invalid_screenshot" ->
        context.getString(R.string.bug_report_error_screenshot_invalid)
    e.errorCode == "screenshot_consent_required" ->
        context.getString(R.string.bug_report_error_screenshot_consent)
    e.errorCode == "screenshot_too_large" ||
        e.errorCode == "request_too_large" ||
        e.status == 413 ->
        context.getString(R.string.bug_report_error_screenshot_too_large)
    e.errorCode == "invalid_summary" ->
        context.getString(R.string.bug_report_error_invalid_summary)
    e.errorCode == "invalid_details" ->
        context.getString(R.string.bug_report_error_invalid_details)
    e.errorCode == "invalid_reproduction" ->
        context.getString(R.string.bug_report_error_invalid_reproduction)
    e.errorCode == "invalid_feature" ->
        context.getString(R.string.bug_report_error_invalid_feature)
    e.errorCode == "diagnostics_required" || e.errorCode == "invalid_diagnostics" ->
        context.getString(R.string.bug_report_error_diagnostics)
    e.errorCode == "submission_in_progress" || e.status == 409 ->
        context.getString(R.string.bug_report_error_in_progress)
    e.errorCode == "github_unavailable" ||
        e.errorCode == "upload_failed" ||
        e.status == 502 ->
        context.getString(R.string.bug_report_error_github_unavailable)
    e.status == 503 ->
        context.getString(R.string.bug_report_error_unavailable)
    else -> context.getString(R.string.bug_report_error_generic)
}
