package com.example.ui.reels

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.example.data.ReelItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.util.Locale

data class ReelVideoInspection(
    val durationSeconds: Long,
    val durationMs: Long,
    val sizeBytes: Long,
    val fileHash: String
)

suspend fun inspectReelVideoFromUri(
    context: Context,
    uri: Uri
): Result<ReelVideoInspection> = withContext(Dispatchers.IO) {
    val retriever = MediaMetadataRetriever()
    try {
        retriever.setDataSource(context, uri)
        val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            ?.toLongOrNull() ?: 0L
        if (durationMs <= 0L) {
            return@withContext Result.failure(IllegalArgumentException("Video duration read nahi ho saki. Kripya valid MP4 video chunein."))
        }
        val durationSec = Math.round(durationMs / 1000.0)
        val sha256Hash = computeSha256FromUri(context, uri)
            ?: return@withContext Result.failure(IllegalStateException("Video ka SHA-256 hash nahi ban saka."))

        val sizeBytes = runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: 0L
        }.getOrDefault(0L)

        Result.success(
            ReelVideoInspection(
                durationSeconds = durationSec,
                durationMs = durationMs,
                sizeBytes = sizeBytes,
                fileHash = sha256Hash
            )
        )
    } catch (e: Exception) {
        Result.failure(e)
    } finally {
        runCatching { retriever.release() }
    }
}

suspend fun computeSha256FromUri(
    context: Context,
    uri: Uri
): String? = withContext(Dispatchers.IO) {
    runCatching {
        val digest = MessageDigest.getInstance("SHA-256")
        val input = context.contentResolver.openInputStream(uri) ?: return@runCatching null
        input.use { stream ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = stream.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        digest.digest().joinToString("") { byte -> String.format(Locale.US, "%02x", byte) }
    }.getOrNull()
}

fun computeSha256FromText(raw: String): String {
    val digest = MessageDigest.getInstance("SHA-256")
    val bytes = digest.digest(raw.trim().lowercase(Locale.US).toByteArray(Charsets.UTF_8))
    return bytes.joinToString("") { byte -> String.format(Locale.US, "%02x", byte) }
}

fun isValidExternalHttpsUrl(rawUrl: String): Boolean {
    val trimmed = rawUrl.trim()
    if (!trimmed.startsWith("https://", ignoreCase = true)) return false
    if (trimmed.contains("base64", ignoreCase = true)) return false
    if (trimmed.length < 12 || trimmed.length > 1000) return false
    return !trimmed.contains(" ")
}

fun formatReelDuration(durationSeconds: Long): String {
    val safe = durationSeconds.coerceAtLeast(0L)
    val mins = safe / 60L
    val secs = safe % 60L
    return "$mins:${secs.toString().padStart(2, '0')}"
}

fun formatCompactReelCount(count: Long): String {
    val safe = count.coerceAtLeast(0L)
    return when {
        safe >= 1_000_000L -> String.format(Locale.US, "%.1fM", safe / 1_000_000.0).replace(".0M", "M")
        safe >= 1_000L -> String.format(Locale.US, "%.1fK", safe / 1_000.0).replace(".0K", "K")
        else -> "$safe"
    }
}

fun buildReelShareText(reel: ReelItem): String {
    val creatorLabel = if (reel.hideId) "Ajnabi Sathi" else reel.creatorName.ifBlank { "Creator" }
    val handle = if (reel.hideId) "" else reel.creatorUniqueId.trim()
    val captionPart = reel.caption.trim().take(180)
    val aiNote = if (reel.isAiGenerated) "\n[AI-Generated Content]" else ""
    return buildString {
        append("🎬 Watch this Reel on Mera Sukoon by $creatorLabel")
        if (handle.isNotBlank()) append(" ($handle)")
        if (captionPart.isNotBlank()) append(":\n\"$captionPart\"")
        append(aiNote)
        append("\n\nVideo Link: ${reel.videoUrl}")
        append("\n\nDownload Mera Sukoon:\nhttps://github.com/arpichouhan106-png/mera-sukoon-final/releases/latest/download/Mera-Sukoon.apk")
    }
}
