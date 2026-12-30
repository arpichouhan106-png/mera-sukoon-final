package com.example.data

import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Dedicated unsigned multipart uploader for Public/Private Posts via Cloudinary `auto/upload`.
 * Intentionally separate from Reels' [CloudinaryVideoUploader] so Reel upload config is untouched.
 */
object CloudinaryPostMediaUploader {

    private const val UPLOAD_URL = "https://api.cloudinary.com/v1_1/vrfonhssm/auto/upload"
    private const val UPLOAD_PRESET = "merasukoon_reels"

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    /**
     * Copies a content/file [Uri] into a real temporary file inside [Context.getCacheDir].
     */
    suspend fun copyUriToTempFile(
        context: Context,
        uri: Uri,
        isVideo: Boolean
    ): File = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val detectedMime = resolver.getType(uri).orEmpty()
        val extFromMime = MimeTypeMap.getSingleton()
            .getExtensionFromMimeType(detectedMime)
            ?.takeIf { it.isNotBlank() }
        val extension = extFromMime ?: if (isVideo) "mp4" else "jpg"
        val tempFile = File(context.cacheDir, "post_upload_${System.currentTimeMillis()}.$extension")

        val input = resolver.openInputStream(uri)
            ?: throw IOException("Selected media could not be opened.")
        input.use { src ->
            FileOutputStream(tempFile).use { dst ->
                src.copyTo(dst)
            }
        }
        if (!tempFile.exists() || tempFile.length() <= 0L) {
            runCatching { tempFile.delete() }
            throw IOException("Selected media file is empty.")
        }
        tempFile
    }

    /**
     * Uploads [file] using ONLY `upload_preset = "merasukoon_reels"` and `file`.
     * Sends zero api_key, api_secret, timestamp, signature, or Authorization headers.
     */
    suspend fun uploadMediaFile(
        file: File,
        mimeType: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            if (!file.exists() || file.length() <= 0L) {
                throw IOException("Upload file is missing or empty.")
            }
            val safeMime = mimeType.ifBlank {
                if (file.extension.equals("mp4", ignoreCase = true) ||
                    file.extension.equals("mov", ignoreCase = true) ||
                    file.extension.equals("webm", ignoreCase = true)
                ) {
                    "video/mp4"
                } else {
                    "image/jpeg"
                }
            }
            val fileBody = file.asRequestBody(safeMime.toMediaType())
            val multipartBody = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("upload_preset", UPLOAD_PRESET)
                .addFormDataPart("file", file.name, fileBody)
                .build()

            val request = Request.Builder()
                .url(UPLOAD_URL)
                .post(multipartBody)
                .build()

            client.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val detail = runCatching {
                        JSONObject(rawBody).optJSONObject("error")?.optString("message").orEmpty()
                    }.getOrDefault("")
                    val message = if (detail.isNotBlank()) {
                        "Upload failed (${response.code}): $detail"
                    } else {
                        "Upload failed (${response.code})"
                    }
                    throw IOException(message)
                }
                val secureUrl = JSONObject(rawBody).optString("secure_url").trim()
                if (secureUrl.isBlank()) {
                    throw IOException("Upload succeeded without secure_url.")
                }
                secureUrl
            }
        }
    }

    /**
     * Copies [uri] to cacheDir, uploads to Cloudinary, and always deletes the temp file in `finally`.
     */
    suspend fun uploadMediaUri(
        context: Context,
        uri: Uri,
        isVideo: Boolean
    ): Result<String> = withContext(Dispatchers.IO) {
        var tempFile: File? = null
        try {
            tempFile = copyUriToTempFile(context, uri, isVideo)
            val mime = context.contentResolver.getType(uri)
                ?.takeIf { it.isNotBlank() }
                ?: if (isVideo) "video/mp4" else "image/jpeg"
            uploadMediaFile(tempFile, mime)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            runCatching { tempFile?.delete() }
        }
    }
}
