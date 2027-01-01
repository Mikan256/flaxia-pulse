package io.github.mikan256.flaxiapulse.ui.components

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import io.github.mikan256.flaxiapulse.R
import io.github.mikan256.flaxiapulse.data.api.Post
import io.github.mikan256.flaxiapulse.util.TimeFormat
import io.github.mikan256.flaxiapulse.util.postUrl
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

internal enum class SharePostImageResult {
    SHARED,
    NO_APP,
    FAILED,
}

private val ShareCardShape = RoundedCornerShape(28.dp)
private val ShareCardBackground = Color(0xFFFFFFFF)
private val ShareCardOutline = Color(0xFFDCE5DD)
private val ShareCardInk = Color(0xFF14201A)
private val ShareCardMuted = Color(0xFF607067)
private val ShareCardGreen = Color(0xFF16A34A)
private val ShareCardGreenDark = Color(0xFF14532D)
private val ShareCardGreenSoft = Color(0xFFE8F5EC)
private const val CAPTURE_TIMEOUT_MS = 15_000L

/**
 * Self-contained light card used for the post-image share. The fixed palette keeps exported PNGs
 * consistent regardless of the app theme.
 */
@Composable
internal fun SharePostCard(
    post: Post,
    modifier: Modifier = Modifier,
) {
    val displayName = post.displayName?.takeIf { it.isNotBlank() } ?: post.username.ifBlank { "Flaxia" }
    val username = post.username.ifBlank { "flaxia" }
    val initial = remember(displayName) {
        displayName.trim().firstOrNull()?.uppercase() ?: "F"
    }
    val timestamp = remember(post.createdAt) {
        TimeFormat.relative(post.createdAt).takeIf { it.isNotBlank() }
    }
    val postLink = remember(post.id) { postUrl(post.id) }
    val avatarDescription = stringResource(R.string.share_img_avatar_description, displayName)
    val emptyText = stringResource(R.string.share_img_empty_text)
    val postLabel = stringResource(R.string.share_img_post_label)
    val brandSubtitle = stringResource(R.string.share_img_brand_subtitle)

    Column(
        modifier = modifier
            .clip(ShareCardShape)
            .background(ShareCardBackground)
            .border(1.dp, ShareCardOutline, ShareCardShape)
            .padding(24.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(ShareCardGreen),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "F",
                    color = Color.White,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Flaxia",
                    color = ShareCardInk,
                    fontSize = 20.sp,
                    lineHeight = 24.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                )
                Text(
                    text = brandSubtitle,
                    color = ShareCardMuted,
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(ShareCardGreenSoft)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            ) {
                Text(
                    text = postLabel,
                    color = ShareCardGreenDark,
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            }
        }

        Spacer(Modifier.height(18.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(ShareCardGreenSoft)
                    .semantics(mergeDescendants = true) {
                        contentDescription = avatarDescription
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = initial,
                    color = ShareCardGreenDark,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = displayName,
                    color = ShareCardInk,
                    fontSize = 17.sp,
                    lineHeight = 21.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val handleText = if (timestamp != null) {
                    "@$username · $timestamp"
                } else {
                    "@$username"
                }
                Text(
                    text = handleText,
                    color = ShareCardMuted,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        if (post.text.isNotBlank()) {
            Text(
                text = hashtagAnnotatedString(post.text),
                color = ShareCardInk,
                fontSize = 15.sp,
                lineHeight = 23.sp,
                fontWeight = FontWeight.Normal,
                maxLines = 14,
                overflow = TextOverflow.Ellipsis,
            )
        } else {
            Text(
                text = emptyText,
                color = ShareCardMuted,
                fontSize = 15.sp,
                lineHeight = 23.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(Modifier.height(18.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(ShareCardOutline),
        )
        Spacer(Modifier.height(12.dp))
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "flaxia.app",
                color = ShareCardGreenDark,
                fontSize = 13.sp,
                lineHeight = 17.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            Text(
                text = postLink,
                color = ShareCardMuted,
                fontSize = 11.sp,
                lineHeight = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Shows the card while Compose records it into a [GraphicsLayer], then writes and shares the PNG.
 * The dialog is intentionally non-cancellable during the short capture to avoid a disposed layer.
 */
@Composable
internal fun SharePostImageCaptureDialog(
    post: Post,
    onResult: (SharePostImageResult) -> Unit,
) {
    val context = LocalContext.current
    val graphicsLayer = rememberGraphicsLayer()
    val generatingLabel = stringResource(R.string.share_img_generating)
    val progressDescription = stringResource(R.string.share_img_progress_description)

    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 24.dp),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { contentDescription = progressDescription },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = generatingLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                SharePostCard(
                    post = post,
                    modifier = Modifier
                        .fillMaxWidth()
                        .drawWithContent {
                            graphicsLayer.record {
                                this@drawWithContent.drawContent()
                            }
                            drawLayer(graphicsLayer)
                        },
                )
            }
        }
    }

    LaunchedEffect(post.id) {
        val result = withTimeoutOrNull(CAPTURE_TIMEOUT_MS) {
            try {
                awaitFirstRecording(graphicsLayer)
                val bitmap = graphicsLayer.toImageBitmap().asAndroidBitmap()
                val file = withContext(Dispatchers.IO) {
                    saveSharePostBitmap(context, post, bitmap)
                }
                if (sharePostImageFile(context, file)) {
                    SharePostImageResult.SHARED
                } else {
                    SharePostImageResult.NO_APP
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                SharePostImageResult.FAILED
            }
        } ?: SharePostImageResult.FAILED
        onResult(result)
    }
}

private suspend fun awaitFirstRecording(layer: GraphicsLayer) {
    withTimeoutOrNull(2_000) {
        while (layer.size == IntSize.Zero) {
            withFrameNanos { }
        }
    }
    // Let the first recorded frame rasterize before requesting the bitmap.
    repeat(2) { withFrameNanos { } }
}

internal fun saveSharePostBitmap(
    context: Context,
    post: Post,
    bitmap: Bitmap,
): File {
    val directory = File(context.cacheDir, "share_images")
    if (!directory.exists() && !directory.mkdirs()) {
        throw IllegalStateException("Could not create share_images cache directory")
    }
    val safeId = post.id
        .map { character ->
            if (character.isLetterOrDigit() || character == '-' || character == '_') {
                character
            } else {
                '_'
            }
        }
        .joinToString("")
        .ifBlank { "post" }
    val file = File(directory, "flaxia-post-$safeId-${System.currentTimeMillis()}.png")
    FileOutputStream(file).use { output ->
        if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) {
            throw IllegalStateException("PNG compression failed")
        }
        output.flush()
    }
    return file
}

internal fun sharePostImageFile(context: Context, file: File): Boolean {
    val authority = context.packageName + ".fileprovider"
    val uri = FileProvider.getUriForFile(context, authority, file)
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newUri(context.contentResolver, "Flaxia post image", uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val chooser = Intent.createChooser(
        sendIntent,
        context.getString(R.string.share_img_chooser_title),
    ).apply {
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        if (context !is Activity) {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
    return runCatching {
        context.startActivity(chooser)
    }.isSuccess
}
