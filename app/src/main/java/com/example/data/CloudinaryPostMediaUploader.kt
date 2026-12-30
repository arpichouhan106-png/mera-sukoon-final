package com.example.data

import android.content.Context
import android.net.Uri
import android.util.Log
import android.webkit.MimeTypeMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Dedicated unsigned multipart uploader for Public/Private Posts & Stories via Cloudinary.
 * Uses exact HttpURLConnection multipart pattern and cloud name (`vfonhssm`) matching Reels uploader.
 */
object CloudinaryPostMediaUploader {

    private const val TAG = "CloudinaryPostUpload"
    private const val CLOUD_NAME = "vfonhssm"
    private const val UPLOAD_PRESET = "merasukoon_reels"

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
                src.copyTo(dst, bufferSize = 64 * 1024)
            }
        }
        if (!tempFile.exists() || tempFile.length() <= 0L) {
            runCatching { tempFile.delete() }
            throw IOException("Selected media file is empty.")
        }
        tempFile
    }

    /**
     * Uploads [file] using exact HttpURLConnection multipart body to image/upload or video/upload
     * with cloud name `vfonhssm` and preset `merasukoon_reels`. Zero API keys or authorization headers.
     */
    suspend fun uploadMediaFile(
        file: File,
        isVideo: Boolean
    ): Result<String> = withContext(Dispatchers.IO) {
        val uploadUrl = if (isVideo) {
            "https://api.cloudinary.com/v1_1/$CLOUD_NAME/video/upload"
        } else {
            "https://api.cloudinary.com/v1_1/$CLOUD_NAME/image/upload"
        }
        var conn: HttpURLConnection? = null
        try {
            if (!file.exists() || file.length() <= 0L) {
                return@withContext Result.failure(IOException("Upload file is missing or empty."))
            }

            val boundary = "----MeraSukoonPostBoundary${System.currentTimeMillis()}"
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
                writeUtf8(UPLOAD_PRESET)
                writeUtf8(lineEnd)

                // Part 2: name="file"; filename=..., Content-Type: video/mp4 or image/jpeg
                val filename = if (isVideo) "reel.mp4" else "photo.jpg"
                val contentType = if (isVideo) "video/mp4" else "image/jpeg"
                writeUtf8("$twoHyphens$boundary$lineEnd")
                writeUtf8("Content-Disposition: form-data; name=\"file\"; filename=\"$filename\"$lineEnd")
                writeUtf8("Content-Type: $contentType$lineEnd")
                writeUtf8(lineEnd)

                file.inputStream().use { fileIn ->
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
                val detail = runCatching {
                    JSONObject(rawBody).optJSONObject("error")?.optString("message").orEmpty()
                }.getOrDefault("")
                val msg = buildString {
                    append("Upload failed (HTTP $statusCode)")
                    if (detail.isNotBlank()) append(": $detail")
                    if (cldErrorHeader.isNotBlank()) append(" | X-Cld-Error=$cldErrorHeader")
                    append(" | url=$uploadUrl | body=$rawBody")
                }
                Log.e(TAG, msg)
                return@withContext Result.failure(IOException(msg))
            }

            val json = JSONObject(rawBody)
            val secureUrl = json.optString("secure_url").trim()
            if (!secureUrl.startsWith("https://", ignoreCase = true)) {
                return@withContext Result.failure(IOException("Upload succeeded without secure_url."))
            }
            Result.success(secureUrl)
        } catch (e: Exception) {
            Log.e(TAG, "Cloudinary upload exception for $uploadUrl", e)
            Result.failure(e)
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    /**
     * Copies [uri] to cacheDir, uploads to Cloudinary (image/upload or video/upload), and deletes temp file in `finally`.
     */
    suspend fun uploadMediaUri(
        context: Context,
        uri: Uri,
        isVideo: Boolean
    ): Result<String> = withContext(Dispatchers.IO) {
        var tempFile: File? = null
        try {
            tempFile = copyUriToTempFile(context, uri, isVideo)
            uploadMediaFile(tempFile, isVideo)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            runCatching { tempFile?.delete() }
        }
    }
}
