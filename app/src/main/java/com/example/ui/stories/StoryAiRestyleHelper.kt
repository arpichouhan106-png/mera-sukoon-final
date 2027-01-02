package com.example.ui.stories

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

private const val TAG_AI_RESTYLE = "StoryAiRestyle"
private const val GEMINI_RESTYLE_PRIMARY_MODEL = "gemini-2.5-flash-image"
private const val GEMINI_RESTYLE_FALLBACK_MODEL = "gemini-2.0-flash-exp-image-generation"
private const val GEMINI_RESTYLE_BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"

enum class StoryAiRestyle(
    val id: String,
    val label: String,
    val emoji: String,
    val prompt: String
) {
    ORIGINAL(
        id = "original",
        label = "Original",
        emoji = "↺",
        prompt = ""
    ),
    CARTOON_3D(
        id = "3d_cartoon",
        label = "3D Cartoon",
        emoji = "🧸",
        prompt = "Transform this photo into a charming 3D animated movie-style cartoon portrait. Preserve the person's exact likeness, expression, pose, clothing colors, and background scene cleanly. No text or watermarks."
    ),
    ANIME(
        id = "anime",
        label = "Anime",
        emoji = "🌸",
        prompt = "Transform this photo into a vibrant, high-quality modern Japanese anime illustration with clean expressive line art and soft cinematic lighting. Preserve the person's identity, pose, outfit colors, and scene composition. No text or watermarks."
    ),
    PENCIL_SKETCH(
        id = "pencil_sketch",
        label = "Pencil Sketch",
        emoji = "✏️",
        prompt = "Transform this photo into a detailed realistic graphite pencil sketch on clean textured off-white sketchbook paper with fine shading and cross-hatching. Preserve the subject's likeness and composition. No text or watermarks."
    ),
    OIL_PAINTING(
        id = "oil_painting",
        label = "Oil Painting",
        emoji = "🎨",
        prompt = "Transform this photo into a rich classic fine-art oil painting on canvas with visible expressive brush strokes, warm gallery lighting, and deep harmonious colors. Preserve the subject's likeness and composition. No text or watermarks."
    ),
    ROYAL_PORTRAIT(
        id = "royal_portrait",
        label = "Royal AI Portrait",
        emoji = "👑",
        prompt = "Transform this photo into a regal, photorealistic royal heritage portrait featuring ornate velvet and gold-embroidered traditional attire, warm palace lighting, and a softly blurred majestic background while preserving the person's exact face and expression. No text or watermarks."
    ),
    OLD_AGE(
        id = "old_age",
        label = "Old Age",
        emoji = "🧓",
        prompt = "Age the person in this photo naturally into their graceful late 70s with realistic gentle wrinkles, silver-gray hair, and warm lifelike skin texture. Keep their exact facial identity, expression, clothing, glasses if any, and background identical. No text or watermarks."
    ),
    BEARD(
        id = "beard",
        label = "Beard",
        emoji = "🧔",
        prompt = "Add a realistic, well-groomed natural full beard and mustache matching the person's hair color, jawline, and photo lighting. Keep the rest of the face, clothing, and background completely unchanged. No text or watermarks."
    )
}

/**
 * Local per-user, per-calendar-date quota store for free Story AI photo transforms.
 */
object AiRestyleQuotaStore {
    private const val PREFS_NAME = "mera_sukoon_ai_restyle_prefs"
    const val MAX_DAILY_AI_RESTYLES = 3

    private fun todayKey(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private fun countKeyFor(userId: String): String {
        val safeUid = userId.trim().ifBlank { "guest" }
        return "ai_restyle_count_${safeUid}_${todayKey()}"
    }

    fun usedToday(context: Context, userId: String): Int {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getInt(countKeyFor(userId), 0).coerceIn(0, MAX_DAILY_AI_RESTYLES)
    }

    fun remainingToday(context: Context, userId: String): Int =
        (MAX_DAILY_AI_RESTYLES - usedToday(context, userId)).coerceIn(0, MAX_DAILY_AI_RESTYLES)

    fun consumeOne(context: Context, userId: String): Int {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val key = countKeyFor(userId)
        val nextUsed = (prefs.getInt(key, 0) + 1).coerceAtMost(MAX_DAILY_AI_RESTYLES)
        prefs.edit().putInt(key, nextUsed).apply()
        return (MAX_DAILY_AI_RESTYLES - nextUsed).coerceIn(0, MAX_DAILY_AI_RESTYLES)
    }
}

private fun scaleBitmapForAiInput(source: Bitmap, maxSidePx: Int = 1024): Bitmap {
    val w = source.width.coerceAtLeast(1)
    val h = source.height.coerceAtLeast(1)
    val longest = max(w, h)
    if (longest <= maxSidePx) return source
    val scale = maxSidePx.toFloat() / longest.toFloat()
    val newW = (w * scale).roundToInt().coerceAtLeast(1)
    val newH = (h * scale).roundToInt().coerceAtLeast(1)
    return Bitmap.createScaledBitmap(source, newW, newH, true)
}

/**
 * Transforms [source] into [style] off the main thread (`Dispatchers.IO`) using the project's
 * configured `GEMINI_API_KEY`.
 */
suspend fun restyleStoryPhotoWithGemini(
    source: Bitmap,
    style: StoryAiRestyle,
    apiKey: String
): Result<Bitmap> = withContext(Dispatchers.IO) {
    if (style == StoryAiRestyle.ORIGINAL) {
        return@withContext Result.success(source)
    }
    val cleanKey = apiKey.trim()
    if (cleanKey.isBlank()) {
        return@withContext Result.failure(
            IllegalStateException("AI Restyle ke liye GEMINI_API_KEY configured nahi hai.")
        )
    }

    var scaledInput: Bitmap? = null
    try {
        scaledInput = scaleBitmapForAiInput(source, 1024)
        val baos = ByteArrayOutputStream()
        scaledInput.compress(Bitmap.CompressFormat.JPEG, 82, baos)
        val base64Input = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)

        val payload = JSONObject().apply {
            put(
                "contents",
                JSONArray().put(
                    JSONObject().apply {
                        put(
                            "parts",
                            JSONArray()
                                .put(JSONObject().put("text", style.prompt))
                                .put(
                                    JSONObject().put(
                                        "inline_data",
                                        JSONObject().apply {
                                            put("mime_type", "image/jpeg")
                                            put("data", base64Input)
                                        }
                                    )
                                )
                        )
                    }
                )
            )
            put(
                "generationConfig",
                JSONObject().put("responseModalities", JSONArray().put("IMAGE"))
            )
        }

        val firstAttempt = executeGeminiImageRequest(
            model = GEMINI_RESTYLE_PRIMARY_MODEL,
            apiKey = cleanKey,
            payload = payload
        )
        if (firstAttempt.isSuccess) return@withContext firstAttempt

        val firstErr = firstAttempt.exceptionOrNull()
        if (firstErr is RestyleHttpException && firstErr.httpCode == 404) {
            return@withContext executeGeminiImageRequest(
                model = GEMINI_RESTYLE_FALLBACK_MODEL,
                apiKey = cleanKey,
                payload = payload
            )
        }
        firstAttempt
    } catch (e: CancellationException) {
        throw e
    } catch (_: SocketTimeoutException) {
        Result.failure(
            IllegalStateException("AI filter request timed out. Internet check karke dubara try karein.")
        )
    } catch (e: Exception) {
        Log.w(TAG_AI_RESTYLE, "AI restyle failed for ${style.id}: ${e.message}")
        Result.failure(
            IllegalStateException("AI filter abhi apply nahi ho saka. Network check karke dubara try karein.")
        )
    } finally {
        if (scaledInput != null && scaledInput !== source) {
            runCatching { scaledInput.recycle() }
        }
    }
}

private fun executeGeminiImageRequest(
    model: String,
    apiKey: String,
    payload: JSONObject
): Result<Bitmap> {
    val url = URL("$GEMINI_RESTYLE_BASE_URL/$model:generateContent")
    val conn = (url.openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        doOutput = true
        connectTimeout = 20_000
        readTimeout = 60_000
        setRequestProperty("Content-Type", "application/json; charset=UTF-8")
        setRequestProperty("x-goog-api-key", apiKey)
    }
    return try {
        conn.outputStream.bufferedWriter(Charsets.UTF_8).use { writer ->
            writer.write(payload.toString())
            writer.flush()
        }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else (conn.errorStream ?: conn.inputStream)
        val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()

        if (code !in 200..299) {
            val apiMsg = runCatching {
                JSONObject(body).optJSONObject("error")?.optString("message").orEmpty()
            }.getOrDefault("")
            val userMsg = when (code) {
                400, 401, 403 -> "AI filter key unauthorized ya invalid hai ($code)."
                429 -> "Aaj ka AI quota busy/limit par hai. Thodi der baad try karein."
                404 -> "Selected AI image model available nahi hai ($code)."
                else -> apiMsg.take(100).ifBlank { "AI filter error ($code). Dubara try karein." }
            }
            Log.w(TAG_AI_RESTYLE, "Gemini HTTP $code ($model): $apiMsg")
            return Result.failure(RestyleHttpException(code, userMsg))
        }

        val bitmap = decodeImageBitmapFromGeminiJson(body)
            ?: return Result.failure(
                IllegalStateException("AI se image return nahi hui. Dubara try karein ya doosra style chunein.")
            )
        Result.success(bitmap)
    } finally {
        runCatching { conn.disconnect() }
    }
}

private fun decodeImageBitmapFromGeminiJson(rawJson: String): Bitmap? {
    return try {
        val root = JSONObject(rawJson)
        val candidates = root.optJSONArray("candidates") ?: return null
        for (cIdx in 0 until candidates.length()) {
            val parts = candidates.optJSONObject(cIdx)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?: continue
            for (pIdx in 0 until parts.length()) {
                val part = parts.optJSONObject(pIdx) ?: continue
                val inlineObj = part.optJSONObject("inlineData") ?: part.optJSONObject("inline_data")
                val dataB64 = inlineObj?.optString("data").orEmpty()
                if (dataB64.isNotBlank()) {
                    val bytes = Base64.decode(dataB64, Base64.DEFAULT)
                    val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    if (decoded != null) return decoded
                }
            }
        }
        null
    } catch (e: Exception) {
        Log.w(TAG_AI_RESTYLE, "Failed decoding Gemini image response: ${e.message}")
        null
    }
}

suspend fun writeStoryBitmapToTempJpeg(context: Context, bitmap: Bitmap, quality: Int = 88): File? =
    withContext(Dispatchers.IO) {
        val tempFile = File(context.cacheDir, "ai_story_${System.currentTimeMillis()}.jpg")
        try {
            FileOutputStream(tempFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(60, 95), out)
            }
            tempFile.takeIf { it.exists() && it.length() > 0L }
        } catch (_: Exception) {
            runCatching { tempFile.delete() }
            null
        }
    }

private class RestyleHttpException(val httpCode: Int, message: String) : Exception(message)
