package io.github.mikan256.flaxiapulse.ui.arcade

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.Window
import androidx.core.content.FileProvider
import io.github.mikan256.flaxiapulse.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.resume
import kotlin.math.min

/**
 * Captures the live Arcade game (the WebView is composited by the system, so a normal
 * [android.view.View.draw] into a software canvas can come back blank) via [PixelCopy], then
 * composes a branded score/share card mirroring the official web `arcade/share.ts` +
 * `capture-client.ts` flow (header title, game frame, @author footer) and shares it through the
 * already-configured FileProvider.
 */
internal object ArcadeShareCapture {

    private const val CARD_WIDTH = 1080
    private const val PAD = 36
    private const val HEADER_HEIGHT = 118
    private const val FOOTER_HEIGHT = 120
    private const val MAX_FRAME_HEIGHT = 1480

    suspend fun captureAndBuildCard(
        context: Context,
        window: Window,
        sourceRect: Rect,
        title: String,
        username: String,
        gameId: String,
    ): File? {
        if (sourceRect.width() <= 0 || sourceRect.height() <= 0) return null
        val frame = captureWindowRect(window, sourceRect) ?: return null
        return withContext(Dispatchers.IO) {
            try {
                val card = composeCard(frame, title, username)
                val dir = File(context.cacheDir, "share_images").apply { mkdirs() }
                val safeId = gameId.ifBlank { "game" }.replace(Regex("[^A-Za-z0-9_-]"), "_")
                val file = File(dir, "flaxia-arcade-$safeId-${System.currentTimeMillis()}.png")
                FileOutputStream(file).use { out ->
                    card.compress(Bitmap.CompressFormat.PNG, 92, out)
                }
                frame.recycle()
                card.recycle()
                file
            } catch (_: Exception) {
                runCatching { frame.recycle() }
                null
            }
        }
    }

    fun shareImage(context: Context, file: File, text: String): Boolean {
        return try {
            val uri = FileProvider.getUriForFile(
                context,
                context.packageName + ".fileprovider",
                file,
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, text)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(intent, context.getString(R.string.share_dialog_title)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        } catch (_: Exception) {
            false
        }
    }

    private suspend fun captureWindowRect(window: Window, rect: Rect): Bitmap? =
        suspendCancellableCoroutine { continuation ->
            val bitmap = try {
                Bitmap.createBitmap(rect.width(), rect.height(), Bitmap.Config.ARGB_8888)
            } catch (_: Exception) {
                continuation.resume(null)
                return@suspendCancellableCoroutine
            }
            try {
                PixelCopy.request(
                    window,
                    rect,
                    bitmap,
                    { result ->
                        if (result == PixelCopy.SUCCESS) {
                            continuation.resume(bitmap)
                        } else {
                            continuation.resume(null)
                        }
                    },
                    Handler(Looper.getMainLooper()),
                )
            } catch (_: Exception) {
                continuation.resume(null)
            }
        }

    private fun composeCard(frame: Bitmap, rawTitle: String, rawUsername: String): Bitmap {
        val title = rawTitle.trim().ifBlank { "Flaxia Arcade" }
        val username = rawUsername.trim().removePrefix("@").ifBlank { "flaxia" }

        val contentWidth = CARD_WIDTH - PAD * 2
        val scale = min(
            contentWidth.toFloat() / frame.width.toFloat(),
            MAX_FRAME_HEIGHT.toFloat() / frame.height.toFloat(),
        )
        val frameWidth = (frame.width * scale).toInt().coerceAtLeast(1)
        val frameHeight = (frame.height * scale).toInt().coerceAtLeast(1)

        val headerBottom = HEADER_HEIGHT + PAD / 2
        val frameTop = headerBottom + 18
        val footerTop = frameTop + frameHeight + 26
        val cardHeight = footerTop + FOOTER_HEIGHT + PAD

        val card = Bitmap.createBitmap(CARD_WIDTH, cardHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(card)
        canvas.drawColor(Color.parseColor("#0B0F14"))

        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#141A21") }
        canvas.drawRect(0f, 0f, CARD_WIDTH.toFloat(), headerBottom.toFloat(), headerPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 44f
            isFakeBoldText = true
        }
        val titleBaseline = headerBottom / 2f - (titlePaint.descent() + titlePaint.ascent()) / 2f
        canvas.drawText(clipText(titlePaint, title, contentWidth - 150f), PAD.toFloat(), titleBaseline, titlePaint)

        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#22C55E")
            textSize = 34f
            isFakeBoldText = true
        }
        canvas.drawText("FLAXIA", CARD_WIDTH - PAD - brandPaint.measureText("FLAXIA"), titleBaseline, brandPaint)

        val frameLeft = ((CARD_WIDTH - frameWidth) / 2).toFloat()
        val frameRect = RectF(
            frameLeft,
            frameTop.toFloat(),
            frameLeft + frameWidth,
            (frameTop + frameHeight).toFloat(),
        )
        val clip = Path().apply {
            addRoundRect(frameRect, 28f, 28f, Path.Direction.CW)
        }
        canvas.save()
        canvas.clipPath(clip)
        canvas.drawBitmap(frame, null, frameRect, null)
        canvas.restore()

        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#22C55E")
            textSize = 44f
            isFakeBoldText = true
        }
        val footerBaseline = footerTop + FOOTER_HEIGHT / 2f -
            (footerPaint.descent() + footerPaint.ascent()) / 2f
        val handle = "@$username"
        canvas.drawText(clipText(footerPaint, handle, contentWidth * 0.62f), PAD.toFloat(), footerBaseline, footerPaint)

        val urlPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#9AA4B2")
            textSize = 34f
        }
        val url = "flaxia.app/arcade"
        canvas.drawText(
            url,
            CARD_WIDTH - PAD - urlPaint.measureText(url),
            footerBaseline,
            urlPaint,
        )
        return card
    }

    private fun clipText(paint: Paint, text: String, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        val ellipsis = "…"
        var end = text.length
        while (end > 0 && paint.measureText(text.substring(0, end) + ellipsis) > maxWidth) {
            end--
        }
        return text.substring(0, end).trimEnd() + ellipsis
    }
}

internal tailrec fun Context.findArcadeActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findArcadeActivity()
    else -> null
}
