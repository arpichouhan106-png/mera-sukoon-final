package com.example.data

import android.content.Context
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Cloudinary unsigned upload configuration for Mera Sukoon Reels.
 */
object CloudinaryConfig {
    const val CLOUD_NAME: String = "vfonhssm"
    const val UNSIGNED_UPLOAD_PRESET: String = "merasukoon_reels"
    const val VIDEO_UPLOAD_URL: String = "https://api.cloudinary.com/v1_1/vfonhssm/video/upload"

    fun resolveCloudName(@Suppress("UNUSED_PARAMETER") context: Context): String = CLOUD_NAME

    fun resolveUploadPreset(@Suppress("UNUSED_PARAMETER") context: Context): String = UNSIGNED_UPLOAD_PRESET

    fun isConfigured(@Suppress("UNUSED_PARAMETER") context: Context): Boolean = true
}

data class CloudinaryUploadResult(
    val videoUrl: String,
    val thumbnailUrl: String
)

object CloudinaryVideoUploader {
    private const val TAG = "CloudinaryUpload"

    suspend fun uploadReelVideo(
        context: Context,
        videoUri: Uri,
        @Suppress("UNUSED_PARAMETER") highQualityUpload: Boolean = false
    ): Result<CloudinaryUploadResult> = withContext(Dispatchers.IO) {
        val uploadUrl = "https://api.cloudinary.com/v1_1/vfonhssm/video/upload"
        val presetValue = "merasukoon_reels"
        val tempFile = File(context.cacheDir, "reel_${System.currentTimeMillis()}.mp4")
        var conn: HttpURLConnection? = null
        try {
            val copied = context.contentResolver.openInputStream(videoUri)?.use { input ->
                FileOutputStream(tempFile).use { output ->
                    input.copyTo(output, bufferSize = 64 * 1024)
                }
                true
            } ?: false

            if (!copied || !tempFile.exists() || tempFile.length() <= 0L) {
                return@withContext Result.failure(IllegalStateException("Video file read nahi ho saki."))
            }

            val boundary = "----MeraSukoonBoundary${System.currentTimeMillis()}"
            val lineEnd = "\r\n"
            val twoHyphens = "--"

            conn = (URL(uploadUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doInput = true
                doOutput = true
                useCaches = false
                connectTimeout = 30_000
                readTimeout = 180_000
                setChunkedStreamingMode(64 * 1024)
                setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
                setRequestProperty("Accept", "application/json")
            }

            BufferedOutputStream(conn.outputStream).use { out ->
                fun writeUtf8(text: String) {
                    out.write(text.toByteArray(Charsets.UTF_8))
                }

                // Part 1: name="upload_preset", raw value: merasukoon_reels
                writeUtf8("$twoHyphens$boundary$lineEnd")
                writeUtf8("Content-Disposition: form-data; name=\"upload_preset\"$lineEnd")
                writeUtf8(lineEnd)
                writeUtf8(presetValue)
                writeUtf8(lineEnd)

                // Part 2: name="file"; filename="reel.mp4", Content-Type: video/mp4
                writeUtf8("$twoHyphens$boundary$lineEnd")
                writeUtf8("Content-Disposition: form-data; name=\"file\"; filename=\"reel.mp4\"$lineEnd")
                writeUtf8("Content-Type: video/mp4$lineEnd")
                writeUtf8(lineEnd)

                tempFile.inputStream().use { fileIn ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = fileIn.read(buffer)
                        if (read <= 0) break
                        out.write(buffer, 0, read)
                    }
                }
                writeUtf8(lineEnd)

                // Closing multipart boundary
                writeUtf8("$twoHyphens$boundary$twoHyphens$lineEnd")
                out.flush()
            }

            val statusCode = conn.responseCode
            val responseStream = if (statusCode in 200..299) {
                conn.inputStream
            } else {
                conn.errorStream ?: conn.inputStream
            }
            val rawBody = responseStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            val cldErrorHeader = conn.getHeaderField("X-Cld-Error").orEmpty().trim()

            if (statusCode !in 200..299) {
                val msg = buildString {
                    append("HTTP $statusCode")
                    append(" | preset=$presetValue (len=${presetValue.length})")
                    append(" | url=$uploadUrl")
                    if (cldErrorHeader.isNotBlank()) {
                        append(" | X-Cld-Error=$cldErrorHeader")
                    }
                    append(" | body=${rawBody.ifBlank { conn.responseMessage.orEmpty() }}")
                }
                Log.e(TAG, msg)
                return@withContext Result.failure(IllegalStateException(msg))
            }

            val json = JSONObject(rawBody)
            val secureUrl = json.optString("secure_url").trim()
            if (!secureUrl.startsWith("https://", ignoreCase = true)) {
                return@withContext Result.failure(IllegalStateException("Cloudinary se valid HTTPS secure_url nahi mila."))
            }
            val explicitThumb = json.optString("thumbnail_url").trim()
            val derivedThumb = if (explicitThumb.startsWith("https://", ignoreCase = true)) {
                explicitThumb
            } else {
                val dotIdx = secureUrl.lastIndexOf('.')
                if (dotIdx > 0) secureUrl.substring(0, dotIdx) + ".jpg" else ""
            }
            Result.success(
                CloudinaryUploadResult(
                    videoUrl = secureUrl,
                    thumbnailUrl = derivedThumb
                )
            )
        } catch (e: Exception) {
            Log.e(TAG, "Cloudinary upload exception for $uploadUrl", e)
            Result.failure(e)
        } finally {
            runCatching { conn?.disconnect() }
            runCatching { tempFile.delete() }
        }
    }
}

data class SavedReelDraft(
    val id: String,
    val mediaUriString: String,
    val caption: String,
    val category: String,
    val audience: String,
    val isAiGenerated: Boolean,
    val alsoShareToStory: Boolean,
    val highQualityUpload: Boolean,
    val hideLikeShareCounts: Boolean,
    val durationSeconds: Long,
    val savedAtMs: Long
)

object ReelDraftsStore {
    private const val PREFS_NAME = "mera_sukoon_reel_drafts"
    private const val KEY_DRAFTS_JSON = "drafts_json"

    fun saveDraft(context: Context, draft: SavedReelDraft) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val existing = loadDrafts(context).filterNot { it.id == draft.id }
        val updated = (listOf(draft) + existing).take(15)
        val array = JSONArray()
        updated.forEach { d ->
            array.put(
                JSONObject().apply {
                    put("id", d.id)
                    put("mediaUriString", d.mediaUriString)
                    put("caption", d.caption)
                    put("category", d.category)
                    put("audience", d.audience)
                    put("isAiGenerated", d.isAiGenerated)
                    put("alsoShareToStory", d.alsoShareToStory)
                    put("highQualityUpload", d.highQualityUpload)
                    put("hideLikeShareCounts", d.hideLikeShareCounts)
                    put("durationSeconds", d.durationSeconds)
                    put("savedAtMs", d.savedAtMs)
                }
            )
        }
        prefs.edit().putString(KEY_DRAFTS_JSON, array.toString()).apply()
    }

    fun loadDrafts(context: Context): List<SavedReelDraft> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_DRAFTS_JSON, null)
            ?.takeIf { it.isNotBlank() } ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { idx ->
                val obj = arr.optJSONObject(idx) ?: return@mapNotNull null
                SavedReelDraft(
                    id = obj.optString("id"),
                    mediaUriString = obj.optString("mediaUriString"),
                    caption = obj.optString("caption"),
                    category = obj.optString("category", "Sukoon"),
                    audience = obj.optString("audience", "Sabhi ke liye"),
                    isAiGenerated = obj.optBoolean("isAiGenerated", false),
                    alsoShareToStory = obj.optBoolean("alsoShareToStory", false),
                    highQualityUpload = obj.optBoolean("highQualityUpload", false),
                    hideLikeShareCounts = obj.optBoolean("hideLikeShareCounts", false),
                    durationSeconds = obj.optLong("durationSeconds", 0L),
                    savedAtMs = obj.optLong("savedAtMs", 0L)
                )
            }
        }.getOrDefault(emptyList())
    }
}
