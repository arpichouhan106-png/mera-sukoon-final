package com.example.ui.stories

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.util.Base64
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import com.example.data.StoryItem
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import kotlin.coroutines.resume
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

const val MAX_STORY_VIDEO_DURATION_MS = 30_000L
const val VIDEO_CHUNK_BASE64_SIZE = 480_000
const val INLINE_VIDEO_MAX_BASE64 = 580_000

data class VideoMetaInfo(
    val durationMs: Long,
    val width: Int,
    val height: Int
)

private fun readPhotoExifDegrees(context: Context, uri: Uri): Int {
    return try {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            val exif = ExifInterface(stream)
            when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90
                ExifInterface.ORIENTATION_ROTATE_180 -> 180
                ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0
            }
        } ?: 0
    } catch (_: Exception) {
        0
    }
}

suspend fun loadFullHdStoryBitmap(context: Context, uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
    try {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        }
        val maxDim = max(boundsOpts.outWidth, boundsOpts.outHeight).coerceAtLeast(1)
        var sampleSize = 1
        while (maxDim / sampleSize > 2160) {
            sampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val raw = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: return@withContext null

        val deg = readPhotoExifDegrees(context, uri)
        val oriented = if (deg != 0) {
            val matrix = Matrix().apply { postRotate(deg.toFloat()) }
            Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true).also {
                if (it != raw) raw.recycle()
            }
        } else {
            raw
        }

        // Fit smoothly within Full HD 1080p bounds while keeping crystal clarity
        val w = oriented.width
        val h = oriented.height
        val targetMaxShort = 1080
        val shortSide = min(w, h)
        if (shortSide > targetMaxShort || max(w, h) > 1920) {
            val scale = min(
                1080f / shortSide.toFloat(),
                1920f / max(w, h).toFloat()
            ).coerceAtMost(1f)
            val newW = (w * scale).roundToInt().coerceAtLeast(1)
            val newH = (h * scale).roundToInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(oriented, newW, newH, true).also {
                if (it != oriented) oriented.recycle()
            }
        } else {
            oriented
        }
    } catch (_: Exception) {
        null
    }
}

suspend fun compressFullHdStoryPhotoToBase64(
    context: Context,
    uri: Uri,
    photoScale: Float = 1f,
    photoPanX: Float = 0f,
    photoPanY: Float = 0f,
    viewportWidthPx: Float = 0f,
    viewportHeightPx: Float = 0f
): String? = withContext(Dispatchers.IO) {
    val bmp = loadFullHdStoryBitmap(context, uri) ?: return@withContext null
    var working = bmp
    try {
        val hasTransform = (photoScale > 1.02f || kotlin.math.abs(photoPanX) > 2f || kotlin.math.abs(photoPanY) > 2f) &&
            viewportWidthPx > 10f && viewportHeightPx > 10f
        if (hasTransform) {
            val outW = 1080
            val outH = (outW * (viewportHeightPx / viewportWidthPx)).roundToInt().coerceIn(720, 1920)
            val canvasBmp = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(canvasBmp)
            canvas.drawColor(android.graphics.Color.parseColor("#0A0E12"))

            val fitScale = min(viewportWidthPx / bmp.width.toFloat(), viewportHeightPx / bmp.height.toFloat())
            val outRatio = outW.toFloat() / viewportWidthPx
            val totalScale = fitScale * photoScale * outRatio

            val matrix = Matrix().apply {
                postTranslate(-bmp.width / 2f, -bmp.height / 2f)
                postScale(totalScale, totalScale)
                postTranslate(
                    outW / 2f + photoPanX * outRatio,
                    outH / 2f + photoPanY * (outH.toFloat() / viewportHeightPx)
                )
            }
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(bmp, matrix, paint)
            bmp.recycle()
            working = canvasBmp
        }

        val baos = ByteArrayOutputStream()
        val webpFormat = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            @Suppress("DEPRECATION")
            Bitmap.CompressFormat.WEBP
        }

        var quality = 86
        working.compress(webpFormat, quality, baos)
        while (baos.size() > 380_000 && quality > 62) {
            baos.reset()
            quality -= 6
            working.compress(webpFormat, quality, baos)
        }
        // Secondary step-down only if image has extreme high-frequency noise
        if (baos.size() > 500_000) {
            val scaledW = (working.width * 0.85f).roundToInt().coerceAtLeast(720)
            val scaledH = (working.height * 0.85f).roundToInt().coerceAtLeast(720)
            val smaller = Bitmap.createScaledBitmap(working, scaledW, scaledH, true)
            if (smaller != working) working.recycle()
            working = smaller
            baos.reset()
            working.compress(Bitmap.CompressFormat.JPEG, 82, baos)
        }
        working.recycle()
        val encoded = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
        if (encoded.length <= 740_000) encoded else null
    } catch (_: Exception) {
        runCatching { working.recycle() }
        null
    }
}

suspend fun inspectVideoMetadata(context: Context, uri: Uri): VideoMetaInfo = withContext(Dispatchers.IO) {
    val retriever = MediaMetadataRetriever()
    try {
        retriever.setDataSource(context, uri)
        val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            ?.toLongOrNull()?.coerceAtLeast(1_000L) ?: 10_000L
        val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 720
        val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 1280
        VideoMetaInfo(durationMs, width, height)
    } catch (_: Exception) {
        VideoMetaInfo(durationMs = 10_000L, width = 720, height = 1280)
    } finally {
        runCatching { retriever.release() }
    }
}

data class CompressedStoryVideoResult(
    val inlineBase64: String?,
    val chunks: List<String>,
    val durationMs: Long,
    val approxSizeKb: Int
)

@OptIn(UnstableApi::class)
suspend fun trimAndCompressStoryVideo(
    context: Context,
    sourceUri: Uri,
    startMs: Long,
    endMs: Long,
    muteOriginalAudio: Boolean = false
): CompressedStoryVideoResult? = withContext(Dispatchers.IO) {
    val safeStartMs = startMs.coerceAtLeast(0L)
    val safeEndMs = endMs.coerceAtMost(safeStartMs + MAX_STORY_VIDEO_DURATION_MS)
        .coerceAtLeast(safeStartMs + 1_000L)
    val clippedDurationMs = (safeEndMs - safeStartMs).coerceIn(1_000L, MAX_STORY_VIDEO_DURATION_MS)

    val outDir = File(context.cacheDir, "story_video_exports").apply { mkdirs() }
    val outFile = File(outDir, "story_vid_${System.currentTimeMillis()}.mp4")

    // 1. Try Media3 Transformer with 480p / low-bitrate H.264 compression + exact ClippingConfiguration
    val transformedOk = runMedia3Transformer(
        context = context,
        sourceUri = sourceUri,
        outFile = outFile,
        startMs = safeStartMs,
        endMs = safeEndMs,
        muteAudio = muteOriginalAudio
    )

    // 2. Fallback to MediaExtractor + MediaMuxer fast trim if device encoder rejects Transformer config
    val finalOk = if (transformedOk && outFile.exists() && outFile.length() > 1024L) {
        true
    } else {
        runCatching { outFile.delete() }
        muxTrimVideoFallback(
            context = context,
            sourceUri = sourceUri,
            outFile = outFile,
            startMs = safeStartMs,
            endMs = safeEndMs
        )
    }

    if (!finalOk || !outFile.exists() || outFile.length() <= 0L) {
        return@withContext null
    }

    return@withContext try {
        val bytes = outFile.readBytes()
        // Hard cap ~9 MB compressed video (30 chunks * 480k base64 ~ 10.5 MB)
        if (bytes.size > 9_500_000) {
            return@withContext null
        }
        val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
        val kb = bytes.size / 1024
        if (b64.length <= INLINE_VIDEO_MAX_BASE64) {
            CompressedStoryVideoResult(
                inlineBase64 = b64,
                chunks = emptyList(),
                durationMs = clippedDurationMs,
                approxSizeKb = kb
            )
        } else {
            val chunkList = b64.chunked(VIDEO_CHUNK_BASE64_SIZE)
            if (chunkList.size > 30) return@withContext null
            CompressedStoryVideoResult(
                inlineBase64 = null,
                chunks = chunkList,
                durationMs = clippedDurationMs,
                approxSizeKb = kb
            )
        }
    } catch (_: Exception) {
        null
    } finally {
        runCatching { outFile.delete() }
    }
}

@OptIn(UnstableApi::class)
private suspend fun runMedia3Transformer(
    context: Context,
    sourceUri: Uri,
    outFile: File,
    startMs: Long,
    endMs: Long,
    muteAudio: Boolean
): Boolean = withContext(Dispatchers.Main) {
    suspendCancellableCoroutine { cont ->
        try {
            val clipConfig = MediaItem.ClippingConfiguration.Builder()
                .setStartPositionMs(startMs)
                .setEndPositionMs(endMs)
                .build()
            val mediaItem = MediaItem.Builder()
                .setUri(sourceUri)
                .setClippingConfiguration(clipConfig)
                .build()

            val videoEffects = listOf(Presentation.createForHeight(480))
            val editedBuilder = EditedMediaItem.Builder(mediaItem)
                .setEffects(Effects(emptyList(), videoEffects))
            if (muteAudio) {
                editedBuilder.setRemoveAudio(true)
            }
            val editedMediaItem = editedBuilder.build()

            val encoderFactory = DefaultEncoderFactory.Builder(context)
                .setRequestedVideoEncoderSettings(
                    VideoEncoderSettings.Builder()
                        .setBitrate(720_000)
                        .build()
                )
                .build()

            val transformerBuilder = Transformer.Builder(context)
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .setEncoderFactory(encoderFactory)
            if (!muteAudio) {
                transformerBuilder.setAudioMimeType(MimeTypes.AUDIO_AAC)
            }
            val transformer = transformerBuilder
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        if (cont.isActive) cont.resume(true)
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException
                    ) {
                        if (cont.isActive) cont.resume(false)
                    }
                })
                .build()

            cont.invokeOnCancellation {
                runCatching { transformer.cancel() }
            }
            transformer.start(editedMediaItem, outFile.absolutePath)
        } catch (_: Exception) {
            if (cont.isActive) cont.resume(false)
        }
    }
}

private fun muxTrimVideoFallback(
    context: Context,
    sourceUri: Uri,
    outFile: File,
    startMs: Long,
    endMs: Long,
    muteAudio: Boolean = false
): Boolean {
    val extractor = MediaExtractor()
    var muxer: MediaMuxer? = null
    val retriever = MediaMetadataRetriever()
    return try {
        val rotationDeg = runCatching {
            retriever.setDataSource(context, sourceUri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
        }.getOrDefault(0)
        runCatching { retriever.release() }

        extractor.setDataSource(context, sourceUri, null)
        muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        if (rotationDeg == 90 || rotationDeg == 180 || rotationDeg == 270) {
            muxer.setOrientationHint(rotationDeg)
        }

        val indexMap = HashMap<Int, Int>()
        val lastPtsPerTrack = HashMap<Int, Long>()
        var maxBufferSize = 512 * 1024
        for (i in 0 until extractor.trackCount) {
            val format = extractor.getTrackFormat(i)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
            val isVideo = mime.startsWith("video/")
            val isAudio = mime.startsWith("audio/")
            if (isVideo || (isAudio && !muteAudio)) {
                extractor.selectTrack(i)
                val dstIdx = muxer.addTrack(format)
                indexMap[i] = dstIdx
                lastPtsPerTrack[dstIdx] = -1L
                if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                    maxBufferSize = max(maxBufferSize, format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE))
                }
            }
        }
        if (indexMap.isEmpty()) return false

        muxer.start()
        val startUs = startMs.coerceAtLeast(0L) * 1000L
        val endUs = endMs.coerceAtLeast(startMs + 1000L) * 1000L
        if (startUs > 0L) {
            extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
        }

        val buffer = ByteBuffer.allocate(maxBufferSize)
        val info = MediaCodec.BufferInfo()
        var firstPtsUs = -1L

        while (true) {
            val trackIdx = extractor.sampleTrackIndex
            if (trackIdx < 0) break
            val size = extractor.readSampleData(buffer, 0)
            if (size < 0) break
            val pts = extractor.sampleTime
            if (pts > endUs) break

            if (startUs == 0L || pts >= (startUs - 500_000L)) {
                if (firstPtsUs < 0L) firstPtsUs = pts
                val dst = indexMap[trackIdx]
                if (dst != null) {
                    val prevPts = lastPtsPerTrack[dst] ?: -1L
                    var normPts = (pts - firstPtsUs).coerceAtLeast(0L)
                    if (normPts <= prevPts) {
                        normPts = prevPts + 1L
                    }
                    lastPtsPerTrack[dst] = normPts
                    info.offset = 0
                    info.size = size
                    info.presentationTimeUs = normPts
                    info.flags = extractor.sampleFlags
                    muxer.writeSampleData(dst, buffer, info)
                }
            }
            extractor.advance()
        }
        muxer.stop()
        true
    } catch (_: Exception) {
        false
    } finally {
        runCatching { retriever.release() }
        runCatching { extractor.release() }
        runCatching { muxer?.release() }
    }
}

suspend fun resolveVideoFileForPlayback(
    context: Context,
    story: StoryItem,
    db: FirebaseFirestore?
): File? = withContext(Dispatchers.IO) {
    try {
        val dir = File(context.cacheDir, "story_video_cache").apply { mkdirs() }
        val cachedFile = File(dir, "${story.id}.mp4")
        if (cachedFile.exists() && cachedFile.length() > 512L) {
            return@withContext cachedFile
        }

        val base64Joined = if (!story.videoBase64.isNullOrBlank()) {
            story.videoBase64
        } else if (story.videoChunkCount > 0L && db != null) {
            val expected = story.videoChunkCount.toInt()
            var snap = db.collection("stories").document(story.id)
                .collection("video_chunks")
                .orderBy("chunkIndex")
                .get()
                .await()
            if (snap.size() < expected) {
                kotlinx.coroutines.delay(900L)
                snap = db.collection("stories").document(story.id)
                    .collection("video_chunks")
                    .orderBy("chunkIndex")
                    .get()
                    .await()
            }
            snap.documents
                .sortedBy { it.getLong("chunkIndex") ?: 0L }
                .joinToString(separator = "") { it.getString("data").orEmpty() }
        } else {
            ""
        }

        if (base64Joined.isBlank()) return@withContext null
        val bytes = Base64.decode(base64Joined, Base64.DEFAULT)
        if (bytes.isEmpty()) return@withContext null
        FileOutputStream(cachedFile).use { it.write(bytes) }
        cachedFile
    } catch (_: Exception) {
        null
    }
}
