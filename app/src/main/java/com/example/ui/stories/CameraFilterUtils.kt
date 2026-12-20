package com.example.ui.stories

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import androidx.compose.ui.graphics.ColorMatrix as ComposeColorMatrix
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class CameraLensFilter(
    val id: String,
    val badgeEmoji: String,
    val label: String,
    val fullTitle: String,
    val previewOverlayColor: Long,
    val previewOverlayAlpha: Float
) {
    IPHONE_TRUE_TONE(
        id = "true_tone",
        badgeEmoji = "🍎",
        label = "True-Tone",
        fullTitle = "🍎 iPhone True-Tone HD",
        previewOverlayColor = 0xFFFFF4E6L,
        previewOverlayAlpha = 0.04f
    ),
    NATURAL_GLOW(
        id = "natural_glow",
        badgeEmoji = "✨",
        label = "Glow",
        fullTitle = "✨ Natural Glow",
        previewOverlayColor = 0xFFFFE8F0L,
        previewOverlayAlpha = 0.08f
    ),
    GOLDEN_HOUR(
        id = "golden_hour",
        badgeEmoji = "🌅",
        label = "Golden",
        fullTitle = "🌅 Golden Hour",
        previewOverlayColor = 0xFFFFA726L,
        previewOverlayAlpha = 0.14f
    ),
    RETRO(
        id = "retro",
        badgeEmoji = "🎞️",
        label = "Retro",
        fullTitle = "🎞️ Retro",
        previewOverlayColor = 0xFFD7CCC8L,
        previewOverlayAlpha = 0.13f
    ),
    CLASSIC_BW(
        id = "classic_bw",
        badgeEmoji = "🖤",
        label = "B&W",
        fullTitle = "🖤 Classic B&W",
        previewOverlayColor = 0xFF000000L,
        previewOverlayAlpha = 0.05f
    )
}

enum class ArStickerPreset(
    val id: String,
    val emoji: String,
    val label: String,
    val defaultX: Float,
    val defaultY: Float
) {
    CROWN("ar_crown", "👑", "Crown", 0.5f, 0.25f),
    HEART_EYES("ar_heart_eyes", "😍", "Heart Eyes", 0.5f, 0.37f),
    COOL_GLASSES("ar_glasses", "🕶️", "Cool Glasses", 0.5f, 0.38f)
}

val SUKOON_MOOD_STICKERS = listOf(
    "✨ Sukoon Mood",
    "🌙 Peaceful Night",
    "☕ Chai & Sukoon",
    "💖 Dil Khush",
    "🎧 Music Mode"
)

data class CameraStickerOverlay(
    val id: String,
    val emoji: String,
    val text: String,
    val isArFace: Boolean,
    val isPill: Boolean,
    val xNorm: Float,
    val yNorm: Float
)

fun currentFormattedClockSticker(): String {
    return SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date())
}

fun buildAndroidColorMatrix(filter: CameraLensFilter): ColorMatrix {
    val matrix = ColorMatrix()
    when (filter) {
        CameraLensFilter.IPHONE_TRUE_TONE -> {
            // Crisp natural reality: subtle warm skin balance + clean HDR contrast + clarity
            val sat = ColorMatrix().apply { setSaturation(1.08f) }
            val contrast = 1.07f
            val shift = -8f
            val tone = ColorMatrix(
                floatArrayOf(
                    contrast, 0f, 0f, 0f, shift + 4.5f,
                    0f, contrast, 0f, 0f, shift + 1.5f,
                    0f, 0f, contrast * 0.985f, 0f, shift - 3.5f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            matrix.postConcat(sat)
            matrix.postConcat(tone)
        }

        CameraLensFilter.NATURAL_GLOW -> {
            // Soft luminous skin glow with balanced warmth
            val sat = ColorMatrix().apply { setSaturation(1.10f) }
            val contrast = 0.98f
            val bright = 12f
            val glow = ColorMatrix(
                floatArrayOf(
                    contrast * 1.02f, 0f, 0f, 0f, bright + 6f,
                    0f, contrast * 1.01f, 0f, 0f, bright + 3f,
                    0f, 0f, contrast, 0f, bright - 1f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            matrix.postConcat(sat)
            matrix.postConcat(glow)
        }

        CameraLensFilter.GOLDEN_HOUR -> {
            // Warm sunset amber tint
            val sat = ColorMatrix().apply { setSaturation(1.16f) }
            val golden = ColorMatrix(
                floatArrayOf(
                    1.12f, 0.03f, 0f, 0f, 12f,
                    0.02f, 1.02f, 0f, 0f, 4f,
                    0f, 0f, 0.84f, 0f, -6f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            matrix.postConcat(sat)
            matrix.postConcat(golden)
        }

        CameraLensFilter.RETRO -> {
            // Classic analog film fade
            val sat = ColorMatrix().apply { setSaturation(0.76f) }
            val retro = ColorMatrix(
                floatArrayOf(
                    0.95f, 0.06f, 0.02f, 0f, 14f,
                    0.02f, 0.93f, 0.03f, 0f, 11f,
                    0f, 0.04f, 0.84f, 0f, 16f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            matrix.postConcat(sat)
            matrix.postConcat(retro)
        }

        CameraLensFilter.CLASSIC_BW -> {
            // Sharp high-clarity monochrome
            val sat = ColorMatrix().apply { setSaturation(0f) }
            val c = 1.18f
            val t = -18f
            val bw = ColorMatrix(
                floatArrayOf(
                    c, 0f, 0f, 0f, t,
                    0f, c, 0f, 0f, t,
                    0f, 0f, c, 0f, t,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            matrix.postConcat(sat)
            matrix.postConcat(bw)
        }
    }
    return matrix
}

fun buildComposeColorMatrix(filter: CameraLensFilter): ComposeColorMatrix {
    return ComposeColorMatrix(buildAndroidColorMatrix(filter).array)
}

suspend fun renderFilteredSnapBitmap(
    context: Context,
    uri: Uri,
    filter: CameraLensFilter,
    stickers: List<CameraStickerOverlay>
): Bitmap? = withContext(Dispatchers.IO) {
    val src = loadFullHdStoryBitmap(context, uri) ?: return@withContext null
    return@withContext applyFilterAndStickersToBitmap(src, filter, stickers)
}

fun applyFilterAndStickersToBitmap(
    source: Bitmap,
    filter: CameraLensFilter,
    stickers: List<CameraStickerOverlay>,
    recycleSource: Boolean = true
): Bitmap {
    val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        colorFilter = ColorMatrixColorFilter(buildAndroidColorMatrix(filter))
    }
    canvas.drawBitmap(source, 0f, 0f, paint)
    if (recycleSource && source != out) {
        runCatching { source.recycle() }
    }

    if (stickers.isNotEmpty()) {
        drawStickersOnCanvas(canvas, out.width.toFloat(), out.height.toFloat(), stickers)
    }
    return out
}

private fun drawStickersOnCanvas(
    canvas: Canvas,
    width: Float,
    height: Float,
    stickers: List<CameraStickerOverlay>
) {
    val shortSide = min(width, height).coerceAtLeast(320f)
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        setShadowLayer(8f, 0f, 3f, Color.argb(170, 0, 0, 0))
    }
    val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(175, 16, 24, 32)
    }
    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = (shortSide * 0.003f).coerceAtLeast(2f)
        color = Color.argb(150, 255, 255, 255)
    }

    stickers.forEach { sticker ->
        val cx = (sticker.xNorm.coerceIn(0.08f, 0.92f)) * width
        val cy = (sticker.yNorm.coerceIn(0.08f, 0.92f)) * height
        if (sticker.isArFace || !sticker.isPill) {
            textPaint.textSize = shortSide * 0.145f
            val yOffset = (textPaint.descent() + textPaint.ascent()) / 2f
            canvas.drawText(sticker.emoji, cx, cy - yOffset, textPaint)
        } else {
            val label = sticker.text.ifBlank { sticker.emoji }
            textPaint.textSize = shortSide * 0.042f
            val textWidth = textPaint.measureText(label)
            val padH = shortSide * 0.036f
            val padV = shortSide * 0.022f
            val boxW = textWidth + padH * 2f
            val fm = textPaint.fontMetrics
            val boxH = (fm.descent - fm.ascent) + padV * 2f
            val rect = RectF(cx - boxW / 2f, cy - boxH / 2f, cx + boxW / 2f, cy + boxH / 2f)
            val radius = boxH / 2f
            canvas.drawRoundRect(rect, radius, radius, pillPaint)
            canvas.drawRoundRect(rect, radius, radius, borderPaint)
            val baseline = rect.centerY() - (fm.ascent + fm.descent) / 2f
            canvas.drawText(label, cx, baseline, textPaint)
        }
    }
}

suspend fun encodeBitmapForStoryBase64(bitmap: Bitmap): String? = withContext(Dispatchers.IO) {
    try {
        val baos = ByteArrayOutputStream()
        val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            @Suppress("DEPRECATION")
            Bitmap.CompressFormat.WEBP
        }
        var quality = 88
        bitmap.compress(format, quality, baos)
        while (baos.size() > 390_000 && quality > 64) {
            baos.reset()
            quality -= 6
            bitmap.compress(format, quality, baos)
        }
        var working = bitmap
        if (baos.size() > 520_000) {
            val w = (working.width * 0.85f).roundToInt().coerceAtLeast(720)
            val h = (working.height * 0.85f).roundToInt().coerceAtLeast(720)
            working = Bitmap.createScaledBitmap(working, w, h, true)
            baos.reset()
            working.compress(Bitmap.CompressFormat.JPEG, 82, baos)
            if (working != bitmap) runCatching { working.recycle() }
        }
        val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
        b64.takeIf { it.length <= 740_000 }
    } catch (_: Exception) {
        null
    }
}

suspend fun encodeBitmapForChatThumbBase64(bitmap: Bitmap): String? = withContext(Dispatchers.IO) {
    try {
        val maxDim = 640
        val scale = min(
            maxDim.toFloat() / max(bitmap.width, 1),
            maxDim.toFloat() / max(bitmap.height, 1)
        ).coerceAtMost(1f)
        var working = if (scale < 0.99f) {
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * scale).roundToInt().coerceAtLeast(160),
                (bitmap.height * scale).roundToInt().coerceAtLeast(160),
                true
            )
        } else {
            bitmap
        }
        val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            @Suppress("DEPRECATION")
            Bitmap.CompressFormat.WEBP
        }
        val baos = ByteArrayOutputStream()
        var quality = 82
        working.compress(format, quality, baos)
        while (baos.size() > 105_000 && quality > 42) {
            baos.reset()
            quality -= 8
            working.compress(format, quality, baos)
        }
        var b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
        if (b64.length > 152_000) {
            val smaller = Bitmap.createScaledBitmap(
                working,
                (working.width * 0.72f).roundToInt().coerceAtLeast(160),
                (working.height * 0.72f).roundToInt().coerceAtLeast(160),
                true
            )
            if (working != bitmap) runCatching { working.recycle() }
            working = smaller
            baos.reset()
            working.compress(Bitmap.CompressFormat.JPEG, 70, baos)
            b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
        }
        if (working != bitmap) runCatching { working.recycle() }
        b64.takeIf { it.length <= 156_000 }
    } catch (_: Exception) {
        null
    }
}

suspend fun extractFilteredVideoThumbBase64(
    context: Context,
    videoUri: Uri,
    filter: CameraLensFilter,
    stickers: List<CameraStickerOverlay>
): String? = withContext(Dispatchers.IO) {
    val retriever = MediaMetadataRetriever()
    try {
        retriever.setDataSource(context, videoUri)
        val rawFrame = retriever.getFrameAtTime(500_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            ?: retriever.frameAtTime
            ?: return@withContext null
        val filtered = applyFilterAndStickersToBitmap(rawFrame, filter, stickers, recycleSource = true)
        val b64 = encodeBitmapForChatThumbBase64(filtered)
        runCatching { filtered.recycle() }
        b64
    } catch (_: Exception) {
        null
    } finally {
        runCatching { retriever.release() }
    }
}

suspend fun savePhotoToDeviceGallery(
    context: Context,
    bitmap: Bitmap
): Result<String> = withContext(Dispatchers.IO) {
    try {
        val fileName = "MeraSukoon_${System.currentTimeMillis()}.jpg"
        val resolver = context.contentResolver
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Mera Sukoon")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return@withContext Result.failure(IllegalStateException("Gallery mein save nahi ho saka."))
            resolver.openOutputStream(uri)?.use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)
            } ?: return@withContext Result.failure(IllegalStateException("Output stream unavailable."))
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            Result.success("Photo Gallery mein save ho gayi! 🖼️")
        } else {
            @Suppress("DEPRECATION")
            val savedUrl = MediaStore.Images.Media.insertImage(
                resolver,
                bitmap,
                fileName,
                "Mera Sukoon Snap"
            )
            if (savedUrl != null) {
                Result.success("Photo Gallery mein save ho gayi! 🖼️")
            } else {
                Result.failure(IllegalStateException("Gallery permission ya storage unavailable hai."))
            }
        }
    } catch (e: Exception) {
        Result.failure(e)
    }
}

suspend fun saveVideoToDeviceGallery(
    context: Context,
    sourceUri: Uri
): Result<String> = withContext(Dispatchers.IO) {
    try {
        val fileName = "MeraSukoon_Vid_${System.currentTimeMillis()}.mp4"
        val resolver = context.contentResolver
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/Mera Sukoon")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val destUri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: return@withContext Result.failure(IllegalStateException("Video Gallery mein save nahi ho saki."))
            resolver.openInputStream(sourceUri)?.use { input ->
                resolver.openOutputStream(destUri)?.use { output ->
                    input.copyTo(output)
                } ?: return@withContext Result.failure(IllegalStateException("Output stream unavailable."))
            } ?: return@withContext Result.failure(IllegalStateException("Video source unavailable."))
            values.clear()
            values.put(MediaStore.Video.Media.IS_PENDING, 0)
            resolver.update(destUri, values, null, null)
            Result.success("Video Gallery mein save ho gayi! 🎥")
        } else {
            Result.failure(IllegalStateException("Android 10+ par direct gallery save supported hai."))
        }
    } catch (e: Exception) {
        Result.failure(e)
    }
}
