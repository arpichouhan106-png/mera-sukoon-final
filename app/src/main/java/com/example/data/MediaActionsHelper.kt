package com.example.data

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object MediaActionsHelper {
    private const val CLOUDINARY_IMAGE_MARKER = "/image/upload/"
    private const val CLOUDINARY_VIDEO_MARKER = "/video/upload/"
    private const val POST_IMAGE_TRANSFORM_1080 = "f_auto,q_auto:eco,w_1080"
    private const val VIDEO_POSTER_TRANSFORM_720 = "so_0,w_720,f_jpg,q_70"
    private val VIDEO_EXT_REGEX = Regex("""\.(mp4|mov|webm|m3u8)$""", RegexOption.IGNORE_CASE)
    private val IMAGE_EXT_REGEX = Regex("""\.(jpg|jpeg|png|webp|gif)$""", RegexOption.IGNORE_CASE)
    private val VERSION_OR_TRANSFORM_REGEX = Regex("""^(v\d+|[^/]*,[^/]*|[a-z]{1,3}_[^/]+)$""", RegexOption.IGNORE_CASE)

    /**
     * Strict privacy check: treats an item as private if isPrivate == true
     * or visibility/audience equals "private" (ignoreCase).
     */
    fun isMediaItemPrivate(
        visibility: String = "",
        isPrivate: Boolean = false,
        audience: String = ""
    ): Boolean {
        return isPrivate ||
            visibility.equals("private", ignoreCase = true) ||
            audience.equals("private", ignoreCase = true)
    }

    /**
     * Rewrites `res.cloudinary.com/.../image/upload/...` to
     * `.../image/upload/f_auto,q_auto:eco,w_1080/...`
     */
    fun optimizePostImageUrl1080(rawUrl: String?): String {
        val url = rawUrl?.trim().orEmpty()
        if (url.isBlank()) return ""
        if (!url.contains("res.cloudinary.com", ignoreCase = true)) return url
        val idx = url.indexOf(CLOUDINARY_IMAGE_MARKER, ignoreCase = true)
        if (idx < 0) return url
        val prefix = url.substring(0, idx + CLOUDINARY_IMAGE_MARKER.length)
        val remainder = url.substring(idx + CLOUDINARY_IMAGE_MARKER.length)
        if (remainder.startsWith("$POST_IMAGE_TRANSFORM_1080/", ignoreCase = true)) return url
        val segments = remainder.split('/').filter { it.isNotBlank() }.toMutableList()
        while (segments.size > 1 && segments.first().contains(',') && !segments.first().startsWith("v", ignoreCase = true)) {
            segments.removeAt(0)
        }
        return "$prefix$POST_IMAGE_TRANSFORM_1080/${segments.joinToString("/")}"
    }

    /**
     * Derives an instant JPG poster (`so_0,w_720,f_jpg,q_70/<public_id>.jpg`)
     * for video playback behind `PlayerView`.
     */
    fun deriveVideoPosterUrl720(rawUrl: String?): String {
        val raw = rawUrl?.trim().orEmpty()
        if (raw.isBlank()) return ""
        val cleanNoQuery = raw.substringBefore('?').substringBefore('#')
        val idx = cleanNoQuery.indexOf(CLOUDINARY_VIDEO_MARKER, ignoreCase = true)
        if (idx >= 0) {
            val prefix = cleanNoQuery.substring(0, idx + CLOUDINARY_VIDEO_MARKER.length)
            val remainder = cleanNoQuery.substring(idx + CLOUDINARY_VIDEO_MARKER.length)
            val segments = remainder.split('/').filter { it.isNotBlank() }.toMutableList()
            while (segments.size > 1 && VERSION_OR_TRANSFORM_REGEX.matches(segments.first())) {
                segments.removeAt(0)
            }
            if (segments.isEmpty()) return ""
            val joined = segments.joinToString("/")
            val withJpg = when {
                VIDEO_EXT_REGEX.containsMatchIn(joined) -> VIDEO_EXT_REGEX.replace(joined, ".jpg")
                IMAGE_EXT_REGEX.containsMatchIn(joined) -> joined
                else -> "$joined.jpg"
            }
            return "$prefix$VIDEO_POSTER_TRANSFORM_720/$withJpg"
        }
        return if (IMAGE_EXT_REGEX.containsMatchIn(cleanNoQuery)) optimizePostImageUrl1080(raw) else ""
    }

    fun formatRelativeTimestamp(createdAtMs: Long): String {
        if (createdAtMs <= 0L) return "Recently"
        val now = System.currentTimeMillis()
        val diffMs = (now - createdAtMs).coerceAtLeast(0L)
        val seconds = diffMs / 1000L
        val minutes = seconds / 60L
        val hours = minutes / 60L
        val days = hours / 24L
        val weeks = days / 7L
        return when {
            seconds < 60L -> "Just now"
            minutes < 60L -> "${minutes}m ago"
            hours < 24L -> "${hours}h ago"
            days < 7L -> "${days}d ago"
            weeks < 5L -> "${weeks}w ago"
            else -> SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(createdAtMs))
        }
    }

    fun shareMediaText(
        context: Context,
        chooserTitle: String,
        caption: String,
        mediaUrl: String
    ) {
        val body = buildString {
            if (caption.isNotBlank()) append(caption.trim())
            if (mediaUrl.isNotBlank()) {
                if (isNotEmpty()) append("\n\n")
                append(mediaUrl.trim())
            }
            if (isEmpty()) append("Check this out on Mera Sukoon!")
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, body)
        }
        context.startActivity(Intent.createChooser(intent, chooserTitle))
    }

    /**
     * Downloads a PUBLIC image or video to the device Gallery via `MediaStore` on `Dispatchers.IO`.
     * Strictly refuses private/follower-only media.
     */
    suspend fun downloadPublicMediaToGallery(
        context: Context,
        mediaUrl: String?,
        imageBase64: String? = null,
        isVideo: Boolean,
        isPrivate: Boolean,
        filePrefix: String = "MeraSukoon"
    ): Result<String> = withContext(Dispatchers.IO) {
        if (isPrivate) {
            return@withContext Result.failure(SecurityException("Private media cannot be downloaded."))
        }
        val cleanUrl = mediaUrl?.trim().orEmpty()
        val cleanBase64 = imageBase64?.trim().orEmpty()
        if (cleanUrl.isBlank() && cleanBase64.isBlank()) {
            return@withContext Result.failure(IOException("Media source unavailable."))
        }

        val timestamp = System.currentTimeMillis()
        val ext = if (isVideo) "mp4" else "jpg"
        val mimeType = if (isVideo) "video/mp4" else "image/jpeg"
        val displayName = "${filePrefix}_$timestamp.$ext"
        val relDir = if (isVideo) "${Environment.DIRECTORY_MOVIES}/Mera Sukoon" else "${Environment.DIRECTORY_PICTURES}/Mera Sukoon"
        val collectionUri = if (isVideo) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI

        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.MediaColumns.RELATIVE_PATH, relDir)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
        }

        val destUri = resolver.insert(collectionUri, values)
            ?: return@withContext Result.failure(IOException("Could not create gallery entry."))

        var conn: HttpURLConnection? = null
        try {
            resolver.openOutputStream(destUri)?.use { out ->
                if (cleanUrl.isNotBlank() && (cleanUrl.startsWith("http://", true) || cleanUrl.startsWith("https://", true))) {
                    conn = (URL(cleanUrl).openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        instanceFollowRedirects = true
                        connectTimeout = 20_000
                        readTimeout = 90_000
                    }
                    val status = conn!!.responseCode
                    if (status !in 200..299) {
                        throw IOException("Download failed (HTTP $status)")
                    }
                    conn!!.inputStream.use { input ->
                        input.copyTo(out, bufferSize = 32 * 1024)
                    }
                } else if (cleanBase64.isNotBlank()) {
                    val payload = if (cleanBase64.contains(",")) cleanBase64.substringAfter(",") else cleanBase64
                    val bytes = Base64.decode(payload, Base64.DEFAULT)
                    if (bytes.isEmpty()) throw IOException("Empty image data.")
                    out.write(bytes)
                } else {
                    throw IOException("Unsupported media URL.")
                }
                out.flush()
            } ?: throw IOException("Could not open gallery output stream.")

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(destUri, values, null, null)
            }
            Result.success(displayName)
        } catch (e: Exception) {
            runCatching { resolver.delete(destUri, null, null) }
            Result.failure(e)
        } finally {
            runCatching { conn?.disconnect() }
        }
    }
}

/**
 * Per-user persisted bookmark/save toggle backed by SharedPreferences for instant display
 * and silently mirrored to Firestore `users/{uid}/saved_items/{safeId}`.
 */
object SavedBookmarksStore {
    private const val PREFS_PREFIX = "merasukoon_saved_bookmarks_"
    private const val KEY_IDS = "saved_item_ids"

    private val _version = MutableStateFlow(0L)
    val version: StateFlow<Long> = _version.asStateFlow()

    private fun safeUid(uid: String): String =
        uid.trim().ifBlank { "guest" }.replace(Regex("[^a-zA-Z0-9_-]"), "_")

    private fun prefs(context: Context, uid: String) =
        context.applicationContext.getSharedPreferences("$PREFS_PREFIX${safeUid(uid)}", Context.MODE_PRIVATE)

    fun getSavedIds(context: Context, uid: String): Set<String> {
        return prefs(context, uid).getStringSet(KEY_IDS, emptySet())?.toSet().orEmpty()
    }

    fun isSaved(context: Context, uid: String, itemId: String): Boolean {
        if (itemId.isBlank()) return false
        return itemId in getSavedIds(context, uid)
    }

    fun toggleSaved(
        context: Context,
        uid: String,
        itemId: String,
        itemType: String,
        mediaUrl: String = "",
        caption: String = ""
    ): Boolean {
        if (itemId.isBlank()) return false
        val sp = prefs(context, uid)
        val current = sp.getStringSet(KEY_IDS, emptySet())?.toMutableSet() ?: mutableSetOf()
        val nowSaved = if (itemId in current) {
            current.remove(itemId)
            false
        } else {
            current.add(itemId)
            true
        }
        sp.edit().putStringSet(KEY_IDS, current).apply()
        _version.value = _version.value + 1L

        val cleanUid = uid.trim()
        if (cleanUid.isNotBlank() && cleanUid != "guest") {
            val safeDocId = "${itemType}_${itemId}".replace(Regex("[^a-zA-Z0-9_-]"), "_").take(120)
            runCatching {
                val docRef = FirebaseFirestore.getInstance()
                    .collection("users")
                    .document(cleanUid)
                    .collection("saved_items")
                    .document(safeDocId)
                if (nowSaved) {
                    docRef.set(
                        mapOf(
                            "itemId" to itemId,
                            "itemType" to itemType,
                            "mediaUrl" to mediaUrl,
                            "caption" to caption.take(200),
                            "savedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    docRef.delete()
                }
            }
        }
        return nowSaved
    }
}
