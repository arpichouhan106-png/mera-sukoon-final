package com.example.ui.stories

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Aspect ratio cutout modes shared across Post, Story, and Reel preview screens.
 */
enum class PreviewCropAspect(val label: String, val ratio: Float?) {
    ORIGINAL("Original", null),
    SQUARE("1:1", 1f),
    PORTRAIT_4_5("4:5", 4f / 5f),
    FULL_9_16("9:16", 9f / 16f);

    fun next(): PreviewCropAspect {
        val values = entries
        return values[(ordinal + 1) % values.size]
    }
}

/**
 * Renders a filtered, stickered, cropped, zoomed, and panned bitmap matching what the user
 * framed on the preview screen. Reuses [loadFullHdStoryBitmap] and [applyFilterAndStickersToBitmap]
 * so existing camera filters remain untouched.
 */
suspend fun renderFramedFilteredBitmap(
    context: Context,
    uri: Uri,
    filter: CameraLensFilter,
    stickers: List<CameraStickerOverlay>,
    aspect: PreviewCropAspect,
    scale: Float,
    offsetX: Float,
    offsetY: Float,
    frameWidthPx: Float,
    frameHeightPx: Float,
    maxOutputDim: Int = 1280,
    sourceBitmapOverride: Bitmap? = null
): Bitmap? = withContext(Dispatchers.IO) {
    val ownsSource = sourceBitmapOverride == null
    val rawSrc = sourceBitmapOverride ?: loadFullHdStoryBitmap(context, uri) ?: return@withContext null
    val filteredSrc = applyFilterAndStickersToBitmap(
        source = rawSrc,
        filter = filter,
        stickers = emptyList(),
        recycleSource = ownsSource
    )

    val safeScale = scale.coerceIn(0.5f, 3.5f)
    val targetAspect = when {
        aspect.ratio != null -> aspect.ratio
        frameWidthPx > 1f && frameHeightPx > 1f -> frameWidthPx / frameHeightPx
        else -> filteredSrc.width.toFloat() / filteredSrc.height.toFloat().coerceAtLeast(1f)
    }.coerceIn(0.4f, 2.5f)

    val outW: Int
    val outH: Int
    if (targetAspect >= 1f) {
        outW = maxOutputDim
        outH = (maxOutputDim / targetAspect).roundToInt().coerceAtLeast(240)
    } else {
        outH = maxOutputDim
        outW = (maxOutputDim * targetAspect).roundToInt().coerceAtLeast(240)
    }

    val framed = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(framed)
    canvas.drawColor(Color.BLACK)

    val srcW = filteredSrc.width.toFloat().coerceAtLeast(1f)
    val srcH = filteredSrc.height.toFloat().coerceAtLeast(1f)
    // Matches ContentScale.Crop inside the preview frame, followed by user pinch-zoom + pan.
    val baseScale = max(outW.toFloat() / srcW, outH.toFloat() / srcH)
    val finalScale = baseScale * safeScale

    val tx = if (frameWidthPx > 1f) offsetX * (outW.toFloat() / frameWidthPx) else 0f
    val ty = if (frameHeightPx > 1f) offsetY * (outH.toFloat() / frameHeightPx) else 0f

    val matrix = Matrix().apply {
        postTranslate(-srcW / 2f, -srcH / 2f)
        postScale(finalScale, finalScale)
        postTranslate(outW / 2f + tx, outH / 2f + ty)
    }
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    canvas.drawBitmap(filteredSrc, matrix, paint)
    runCatching { filteredSrc.recycle() }

    if (stickers.isNotEmpty()) {
        applyFilterAndStickersToBitmap(
            source = framed,
            filter = CameraLensFilter.ORIGINAL,
            stickers = stickers,
            recycleSource = true
        )
    } else {
        framed
    }
}

/**
 * Renders the framed bitmap and writes a compressed JPEG temp file to [Context.getCacheDir].
 */
suspend fun renderFramedImageToTempFile(
    context: Context,
    uri: Uri,
    filter: CameraLensFilter,
    stickers: List<CameraStickerOverlay>,
    aspect: PreviewCropAspect,
    scale: Float,
    offsetX: Float,
    offsetY: Float,
    frameWidthPx: Float,
    frameHeightPx: Float
): File? = withContext(Dispatchers.IO) {
    val bmp = renderFramedFilteredBitmap(
        context = context,
        uri = uri,
        filter = filter,
        stickers = stickers,
        aspect = aspect,
        scale = scale,
        offsetX = offsetX,
        offsetY = offsetY,
        frameWidthPx = frameWidthPx,
        frameHeightPx = frameHeightPx
    ) ?: return@withContext null

    val tempFile = File(context.cacheDir, "framed_post_${System.currentTimeMillis()}.jpg")
    try {
        FileOutputStream(tempFile).use { out ->
            bmp.compress(Bitmap.CompressFormat.JPEG, 90, out)
        }
        tempFile.takeIf { it.exists() && it.length() > 0L }
    } catch (_: Exception) {
        runCatching { tempFile.delete() }
        null
    } finally {
        runCatching { bmp.recycle() }
    }
}
