package com.example.data

import android.content.Context
import android.net.Uri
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
    const val CLOUD_NAME: String = "your_cloud_name"
    const val UNSIGNED_UPLOAD_PRESET: String = "your_unsigned_preset"
    const val REELS_FOLDER: String = "mera_sukoon_reels"

    private const val PREFS_NAME = "mera_sukoon_cloudinary_prefs"
    private const val KEY_CLOUD_NAME = "cloud_name_override"
    private const val KEY_UPLOAD_PRESET = "upload_preset_override"

    fun resolveCloudName(context: Context): String {
        val override = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_CLOUD_NAME, null)
            ?.trim()
            .orEmpty()
        return if (override.isNotBlank()) override else CLOUD_NAME.trim()
    }

    fun resolveUploadPreset(context: Context): String {
        val override = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_UPLOAD_PRESET, null)
            ?.trim()
            .orEmpty()
        return if (override.isNotBlank()) override else UNSIGNED_UPLOAD_PRESET.trim()
    }

    fun isConfigured(context: Context): Boolean {
        val name = resolveCloudName(context)
        val preset = resolveUploadPreset(context)
        return name.isNotBlank() &&
            !name.startsWith("your_", ignoreCase = true) &&
            preset.isNotBlank() &&
            !preset.startsWith("your_", ignoreCase = true)
    }

    fun saveRuntimeOverride(context: Context, cloudName: String, uploadPreset: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_CLOUD_NAME, cloudName.trim())
            .putString(KEY_UPLOAD_PRESET, uploadPreset.trim())
            .apply()
    }
}

data class CloudinaryUploadResult(
    val videoUrl: String,
    val thumbnailUrl: String
)

object CloudinaryVideoUploader {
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
        highQualityUpload: Boolean = false
    ): Result<CloudinaryUploadResult> = withContext(Dispatchers.IO) {
        val cloudName = CloudinaryConfig.resolveCloudName(context)
        val uploadPreset = CloudinaryConfig.resolveUploadPreset(context)
        if (cloudName.isBlank() || cloudName.startsWith("your_", ignoreCase = true) ||
            uploadPreset.isBlank() || uploadPreset.startsWith("your_", ignoreCase = true)
        ) {
            return@withContext Result.failure(
                IllegalStateException(
                    "Cloudinary configure nahi hai. Kripya CloudinaryConfig mein Cloud Name aur Unsigned Upload Preset set karein."
                )
            )
        }

        val tempDir = File(context.cacheDir, "cloudinary_uploads").apply { mkdirs() }
        val tempFile = File(tempDir, "reel_${System.currentTimeMillis()}.mp4")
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

            val mediaType = (context.contentResolver.getType(videoUri) ?: "video/mp4").toMediaType()
            val bodyBuilder = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("upload_preset", uploadPreset)
                .addFormDataPart("folder", CloudinaryConfig.REELS_FOLDER)
                .addFormDataPart(
                    "tags",
                    if (highQualityUpload) "mera_sukoon,reel,hd" else "mera_sukoon,reel"
                )
                .addFormDataPart("file", tempFile.name, tempFile.asRequestBody(mediaType))

            val request = Request.Builder()
                .url("https://api.cloudinary.com/v1_1/$cloudName/video/upload")
                .post(bodyBuilder.build())
                .build()

            client.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val cloudErr = runCatching {
                        JSONObject(rawBody).optJSONObject("error")?.optString("message").orEmpty()
                    }.getOrDefault("")
                    val msg = cloudErr.ifBlank { "Cloudinary upload failed (HTTP ${response.code})." }
                    return@withContext Result.failure(IllegalStateException(msg))
                }
                val json = JSONObject(rawBody)
                val secureUrl = json.optString("secure_url").trim()
                if (!secureUrl.startsWith("https://", ignoreCase = true)) {
                    return@withContext Result.failure(IllegalStateException("Cloudinary se valid HTTPS video URL nahi mila."))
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
