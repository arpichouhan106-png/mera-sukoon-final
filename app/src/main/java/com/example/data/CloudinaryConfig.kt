package com.example.data

import android.content.Context
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

/**
 * Cloudinary unsigned upload configuration for Mera Sukoon Reels.
 * Apna Cloudinary Dashboard > Settings > Upload > Upload Presets (Unsigned) se
 * Cloud Name aur Unsigned Upload Preset yahan set karein.
 */
object CloudinaryConfig {
    const val CLOUD_NAME: String = "vrfonhssm"
    const val UNSIGNED_UPLOAD_PRESET: String = "merasukoon_reels"
    const val VIDEO_UPLOAD_URL: String = "https://api.cloudinary.com/v1_1/vrfonhssm/video/upload"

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

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(180, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .build()
    }

    suspend fun uploadReelVideo(
        context: Context,
        videoUri: Uri,
        @Suppress("UNUSED_PARAMETER") highQualityUpload: Boolean = false
    ): Result<CloudinaryUploadResult> = withContext(Dispatchers.IO) {
        val uploadUrl = "https://api.cloudinary.com/v1_1/vrfonhssm/video/upload"
        val tempFile = File(context.cacheDir, "reel_${System.currentTimeMillis()}.mp4")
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

            val multipartBody = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("upload_preset", "merasukoon_reels")
                .addFormDataPart("unsigned", "true")
                .addFormDataPart(
                    "file",
                    "reel.mp4",
                    tempFile.asRequestBody("video/mp4".toMediaType())
                )
                .build()

            val request = Request.Builder()
                .url(uploadUrl)
                .post(multipartBody)
                .build()

            client.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val cldErrorHeader = response.header("X-Cld-Error").orEmpty().trim()
                    val cloudErr = runCatching {
                        JSONObject(rawBody).optJSONObject("error")?.optString("message").orEmpty()
                    }.getOrDefault("")
                    val detail = buildString {
                        append(cloudErr.ifBlank { response.message.ifBlank { "Cloudinary upload failed" } })
                        if (cldErrorHeader.isNotBlank()) {
                            append(" | X-Cld-Error: ")
                            append(cldErrorHeader)
                        }
                        if (rawBody.isNotBlank()) {
                            append(" | Body: ")
                            append(rawBody)
                        }
                    }
                    val partNames = listOf("upload_preset", "unsigned", "file").joinToString(", ")
                    val msg = "HTTP ${response.code}: $detail (URL: $uploadUrl, parts: [$partNames])"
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
            }
        } catch (e: Exception) {
            Log.e(TAG, "Cloudinary upload exception for $uploadUrl", e)
            Result.failure(e)
        } finally {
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
