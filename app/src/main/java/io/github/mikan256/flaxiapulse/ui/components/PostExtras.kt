package io.github.mikan256.flaxiapulse.ui.components

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import io.github.mikan256.flaxiapulse.FlaxiaPulseApp
import io.github.mikan256.flaxiapulse.R
import io.github.mikan256.flaxiapulse.data.api.ApiException
import io.github.mikan256.flaxiapulse.data.api.DmcaInfo
import io.github.mikan256.flaxiapulse.data.api.LinkPreview
import io.github.mikan256.flaxiapulse.data.api.ReportCategories
import io.github.mikan256.flaxiapulse.data.api.ReportRequest
import io.github.mikan256.flaxiapulse.data.api.Stamp
import io.github.mikan256.flaxiapulse.data.api.toUserMessage
import io.github.mikan256.flaxiapulse.util.LinkEmbed
import io.github.mikan256.flaxiapulse.util.LinkText
import io.github.mikan256.flaxiapulse.util.MediaUrls
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private const val LINK_PREVIEW_CACHE_MAX = 100
private const val STAMP_CACHE_TTL_MS = 5 * 60 * 1000L
private const val MAX_DMCA_DESCRIPTION_LENGTH = 2000
private val EMAIL_REGEX = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")

private val LinkPreviewCardShape = RoundedCornerShape(12.dp)
private val LinkPreviewMediaTopShape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)
private const val LINK_PREVIEW_IMAGE_RATIO = 1.914f
private const val LINK_PREVIEW_FALLBACK_RATIO = 4f

private object LinkPreviewCache {
    private val entries = LinkedHashMap<String, LinkPreview>()

    fun get(url: String): LinkPreview? = entries[url]

    fun put(url: String, preview: LinkPreview) {
        if (entries.size >= LINK_PREVIEW_CACHE_MAX) {
            entries.clear()
        }
        entries[url] = preview
    }
}

internal object StampCache {
    private var stamps: List<Stamp>? = null
    private var fetchedAt: Long = 0L

    fun get(): List<Stamp>? {
        val cached = stamps ?: return null
        if (System.currentTimeMillis() - fetchedAt > STAMP_CACHE_TTL_MS) {
            stamps = null
            return null
        }
        return cached
    }

    fun put(list: List<Stamp>) {
        stamps = list
        fetchedAt = System.currentTimeMillis()
    }
}

/** Server reaction keys for custom stamps are `:name:` strings. */
internal fun stampReactionKey(name: String): String {
    val trimmed = name.trim()
    return if (trimmed.length >= 2 && trimmed.startsWith(":") && trimmed.endsWith(":")) {
        trimmed
    } else {
        ":$trimmed:"
    }
}

internal fun isHttpUrl(value: String?): Boolean {
    val trimmed = value?.trim().orEmpty()
    return trimmed.startsWith("http://") || trimmed.startsWith("https://")
}

internal fun openExternalUrl(context: Context, url: String) {
    val target = url.trim()
    if (!isHttpUrl(target)) return
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(target)).apply {
            if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}

internal fun copyToClipboard(context: Context, label: String, text: String): Boolean {
    val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return false
    return runCatching {
        clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
        true
    }.getOrDefault(false)
}

internal fun sharePostExternally(context: Context, text: String, url: String): Boolean {
    val trimmedUrl = url.trim()
    val body = listOf(text.trim(), trimmedUrl)
        .filter { it.isNotEmpty() }
        .joinToString("\n")
    if (body.isEmpty()) return false
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, body)
        putExtra(Intent.EXTRA_SUBJECT, text.trim().takeIf { it.isNotEmpty() } ?: trimmedUrl)
    }
    val chooser = Intent.createChooser(send, context.getString(R.string.share_dialog_title)).apply {
        if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    return runCatching { context.startActivity(chooser) }.isSuccess
}

@Composable
internal fun PostLinkPreview(
    url: String?,
    enabled: Boolean,
) {
    if (!enabled || url.isNullOrBlank()) return
    val context = LocalContext.current
    val container = remember(context) {
        (context.applicationContext as FlaxiaPulseApp).container
    }
    var preview by remember(url) { mutableStateOf(LinkPreviewCache.get(url)) }
    LaunchedEffect(url, enabled) {
        val cached = LinkPreviewCache.get(url)
        if (cached != null) {
            preview = cached
            return@LaunchedEffect
        }
        preview = try {
            container.extrasRepository.getLinkPreview(url).also {
                LinkPreviewCache.put(url, it)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }
    val current = preview ?: return
    val targetUrl = current.url.trim().ifBlank { url }
    val embed = remember(targetUrl, url) {
        LinkEmbed.parse(targetUrl) ?: LinkEmbed.parse(url)
    }
    val previewImage = current.image.trim().takeIf { isHttpUrl(it) }
    val artworkUrl = previewImage ?: embed?.thumbnailUrl
    val siteLabel = current.siteName.trim().ifBlank { LinkText.hostLabel(url).orEmpty() }
    val title = current.title.trim()
    val description = current.description.trim()
    val previewImageDescription = stringResource(R.string.post_link_preview_image)

    Spacer(Modifier.height(12.dp))
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = LinkPreviewCardShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.clip(LinkPreviewCardShape)) {
            if (embed != null) {
                LinkEmbedPlayer(
                    embed = embed,
                    thumbnailUrl = artworkUrl,
                    shape = LinkPreviewMediaTopShape,
                )
            } else {
                LinkPreviewBanner(
                    imageUrl = artworkUrl,
                    imageDescription = previewImageDescription,
                    onClick = { openExternalUrl(context, targetUrl) },
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant),
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { openExternalUrl(context, targetUrl) }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (siteLabel.isNotBlank()) {
                    Text(
                        text = siteLabel.lowercase(),
                        style = MaterialTheme.typography.labelMedium
                            .copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (title.isNotBlank()) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontSize = 15.sp,
                            lineHeight = 20.sp,
                        ),
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (description.isNotBlank()) {
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun LinkPreviewBanner(
    imageUrl: String?,
    imageDescription: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        if (imageUrl != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(LINK_PREVIEW_IMAGE_RATIO),
            ) {
                LinkPreviewFallbackArtwork(modifier = Modifier.matchParentSize())
                AsyncImage(
                    model = imageUrl,
                    contentDescription = imageDescription,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize(),
                )
            }
        } else {
            LinkPreviewFallbackArtwork(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(LINK_PREVIEW_FALLBACK_RATIO),
            )
        }
    }
}

@Composable
internal fun ReportPostDialog(
    postId: String,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val container = remember(context) {
        (context.applicationContext as FlaxiaPulseApp).container
    }
    val scope = rememberCoroutineScope()
    val genericErrorText = stringResource(R.string.report_error_generic)
    var category by remember { mutableStateOf<String?>(null) }
    var workDescription by remember { mutableStateOf("") }
    var reporterEmail by remember { mutableStateOf("") }
    var sworn by remember { mutableStateOf(false) }
    var submitting by remember { mutableStateOf(false) }
    var submitted by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val isCopyright = category == ReportCategories.COPYRIGHT
    val copyrightValid = !isCopyright || (
        workDescription.trim().isNotEmpty() &&
            workDescription.trim().length <= MAX_DMCA_DESCRIPTION_LENGTH &&
            reporterEmail.trim().isNotEmpty() &&
            EMAIL_REGEX.matches(reporterEmail.trim()) &&
            sworn
        )
    val canSubmit = category != null && copyrightValid && !submitting

    val submit = {
        val selected = category
        if (selected != null && canSubmit) {
            submitting = true
            errorMessage = null
            scope.launch {
                try {
                    val dmca = if (selected == ReportCategories.COPYRIGHT) {
                        DmcaInfo(
                            workDescription = workDescription.trim(),
                            reporterEmail = reporterEmail.trim(),
                            sworn = sworn,
                        )
                    } else {
                        null
                    }
                    val response = container.extrasRepository.reportPost(
                        ReportRequest(
                            postId = postId,
                            category = selected,
                            dmca = dmca,
                        ),
                    )
                    if (response.success) {
                        submitted = true
                    } else {
                        errorMessage = genericErrorText
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    errorMessage = e.toReportMessage(context)
                } finally {
                    submitting = false
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = {
            if (!submitting) onDismiss()
        },
        title = {
            Text(
                text = stringResource(R.string.report_dialog_title),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            if (submitted) {
                Text(
                    text = stringResource(R.string.report_success),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            } else {
                Column(
                    modifier = Modifier
                        .heightIn(max = 480.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = stringResource(R.string.report_category_section),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        letterSpacing = 0.8.sp,
                    )
                    for (item in ReportCategories.ALL) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(enabled = !submitting) { category = item }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = category == item,
                                onClick = { category = item },
                                enabled = !submitting,
                            )
                            Text(
                                text = reportCategoryLabel(item),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                    if (isCopyright) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.report_dmca_section),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            letterSpacing = 0.8.sp,
                        )
                        OutlinedTextField(
                            value = workDescription,
                            onValueChange = { workDescription = it },
                            label = { Text(stringResource(R.string.report_dmca_work_description)) },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !submitting,
                            shape = FlaxiaInputShape,
                            minLines = 3,
                            maxLines = 6,
                        )
                        OutlinedTextField(
                            value = reporterEmail,
                            onValueChange = { reporterEmail = it },
                            label = { Text(stringResource(R.string.report_dmca_email)) },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !submitting,
                            shape = FlaxiaInputShape,
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(enabled = !submitting) { sworn = !sworn }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = sworn,
                                onCheckedChange = { sworn = it },
                                enabled = !submitting,
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.report_dmca_sworn),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                    errorMessage?.let { message ->
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (submitted) {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.action_close))
                }
            } else {
                Button(
                    onClick = submit,
                    enabled = canSubmit,
                    shape = FlaxiaPillShape,
                ) {
                    if (submitting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    } else {
                        Text(stringResource(R.string.report_submit))
                    }
                }
            }
        },
        dismissButton = {
            if (!submitted) {
                TextButton(
                    onClick = onDismiss,
                    enabled = !submitting,
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        },
        shape = FlaxiaDialogShape,
        containerColor = MaterialTheme.colorScheme.surface,
    )
}

@Composable
private fun reportCategoryLabel(category: String): String = when (category) {
    ReportCategories.SPAM -> stringResource(R.string.report_category_spam)
    ReportCategories.HARASSMENT -> stringResource(R.string.report_category_harassment)
    ReportCategories.INAPPROPRIATE -> stringResource(R.string.report_category_inappropriate)
    ReportCategories.MISINFORMATION -> stringResource(R.string.report_category_misinformation)
    ReportCategories.OTHER -> stringResource(R.string.report_category_other)
    ReportCategories.HATE_SPEECH -> stringResource(R.string.report_category_hate_speech)
    ReportCategories.COPYRIGHT -> stringResource(R.string.report_category_copyright)
    ReportCategories.CSAM -> stringResource(R.string.report_category_csam)
    ReportCategories.MALWARE -> stringResource(R.string.report_category_malware)
    ReportCategories.PRIVACY -> stringResource(R.string.report_category_privacy)
    ReportCategories.NSFW_UNTAGGED -> stringResource(R.string.report_category_nsfw_untagged)
    else -> category
}

private fun Throwable.toReportMessage(context: Context): String = when (this) {
    is ApiException -> when (status) {
        401 -> context.getString(R.string.report_error_login)
        404 -> context.getString(R.string.report_error_not_found)
        429 -> context.getString(R.string.report_error_rate_limited)
        else -> toUserMessage()
    }
    is IOException -> context.getString(R.string.report_error_network)
    else -> context.getString(R.string.report_error_generic)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StampPickerContent(
    stamps: List<Stamp>?,
    failed: Boolean,
    onPick: (Stamp) -> Unit,
) {
    if (failed) return
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.post_stamp_section),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            letterSpacing = 0.8.sp,
        )
        if (stamps == null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                )
            }
        } else if (stamps.isEmpty()) {
            Text(
                text = stringResource(R.string.post_stamps_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                for (stamp in stamps) {
                    val name = stamp.name.trim()
                    val imageUrl = MediaUrls.resolveUrl(stamp.url)
                        ?.takeIf { isHttpUrl(it) }
                    if (name.isBlank() || imageUrl == null) continue
                    Column(
                        modifier = Modifier
                            .width(60.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(role = Role.Button) { onPick(stamp) }
                            .padding(vertical = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.size(48.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                AsyncImage(
                                    model = imageUrl,
                                    contentDescription = null,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(8.dp)),
                                )
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = name,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}
