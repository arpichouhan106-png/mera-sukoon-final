package com.example.ui.stories

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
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
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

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

data class StoryRestyleResult(
    val bitmap: Bitmap,
    val usedOnDeviceTransform: Boolean
)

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

private fun scaleBitmapForAiInput(source: Bitmap, maxSidePx: Int = 960): Bitmap {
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
 * First attempts the remote Gemini image transform on `Dispatchers.IO` ONLY when [apiKey] is non-blank.
 * If the API key is blank or the remote API returns any error, empty image, timeout, or rate limit,
 * immediately applies a real on-device `Bitmap` / `ColorMatrix` + edge/posterize transformation for that
 * exact [style] on `Dispatchers.IO` so the Story preview transforms every single time without false quota errors.
 */
suspend fun restyleStoryPhotoWithGemini(
    source: Bitmap,
    style: StoryAiRestyle,
    apiKey: String
): Result<StoryRestyleResult> = withContext(Dispatchers.IO) {
    if (style == StoryAiRestyle.ORIGINAL) {
        return@withContext Result.success(StoryRestyleResult(source, usedOnDeviceTransform = false))
    }

    val cleanKey = apiKey.trim()
    if (cleanKey.isNotBlank()) {
        var scaledInput: Bitmap? = null
        try {
            scaledInput = scaleBitmapForAiInput(source, 960)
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
            if (firstAttempt.isSuccess) {
                return@withContext Result.success(
                    StoryRestyleResult(firstAttempt.getOrThrow(), usedOnDeviceTransform = false)
                )
            }

            val firstErr = firstAttempt.exceptionOrNull()
            if (firstErr is RestyleHttpException && firstErr.httpCode == 404) {
                val secondAttempt = executeGeminiImageRequest(
                    model = GEMINI_RESTYLE_FALLBACK_MODEL,
                    apiKey = cleanKey,
                    payload = payload
                )
                if (secondAttempt.isSuccess) {
                    return@withContext Result.success(
                        StoryRestyleResult(secondAttempt.getOrThrow(), usedOnDeviceTransform = false)
                    )
                }
            }
            Log.i(
                TAG_AI_RESTYLE,
                "Remote Gemini transform unavailable for ${style.id}; applying on-device transform: ${firstErr?.message}"
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.i(
                TAG_AI_RESTYLE,
                "Remote Gemini call threw for ${style.id}; applying on-device transform: ${e.message}"
            )
        } finally {
            if (scaledInput != null && scaledInput !== source) {
                runCatching { scaledInput.recycle() }
            }
        }
    }

    // Immediate real on-device transformation fallback on Dispatchers.IO
    return@withContext try {
        val localBmp = applyOnDeviceStoryStyle(source, style)
        Result.success(StoryRestyleResult(localBmp, usedOnDeviceTransform = true))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG_AI_RESTYLE, "On-device transform failed for ${style.id}", e)
        Result.failure(
            IllegalStateException("Style transform abhi nahi ho saka. Dusri photo try karein.")
        )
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
        connectTimeout = 8_000
        readTimeout = 18_000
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
            return Result.failure(RestyleHttpException(code, "HTTP $code"))
        }

        val bitmap = decodeImageBitmapFromGeminiJson(body)
            ?: return Result.failure(IllegalStateException("Empty image output"))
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

// --- Real On-Device Bitmap / ColorMatrix + Edge / Posterize Transformations ---

private fun applyOnDeviceStoryStyle(source: Bitmap, style: StoryAiRestyle): Bitmap {
    val scaled = scaleBitmapForAiInput(source, 900)
    val shouldRecycleScaled = scaled !== source
    return try {
        when (style) {
            StoryAiRestyle.ORIGINAL -> source.copy(Bitmap.Config.ARGB_8888, false)
            StoryAiRestyle.CARTOON_3D -> renderCartoon3D(scaled)
            StoryAiRestyle.ANIME -> renderAnime(scaled)
            StoryAiRestyle.PENCIL_SKETCH -> renderPencilSketch(scaled)
            StoryAiRestyle.OIL_PAINTING -> renderOilPainting(scaled)
            StoryAiRestyle.ROYAL_PORTRAIT -> renderRoyalPortrait(scaled)
            StoryAiRestyle.OLD_AGE -> renderOldAge(scaled)
            StoryAiRestyle.BEARD -> renderBeardStyle(scaled)
        }
    } finally {
        if (shouldRecycleScaled) runCatching { scaled.recycle() }
    }
}

private fun applyColorMatrixCopy(src: Bitmap, matrix: ColorMatrix): Bitmap {
    val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        colorFilter = ColorMatrixColorFilter(matrix)
    }
    canvas.drawBitmap(src, 0f, 0f, paint)
    return out
}

private fun buildStyleColorMatrix(
    saturation: Float = 1f,
    contrast: Float = 1f,
    brightness: Float = 0f,
    rScale: Float = 1f,
    gScale: Float = 1f,
    bScale: Float = 1f
): ColorMatrix {
    val sat = ColorMatrix().apply { setSaturation(saturation) }
    val translate = (-0.5f * contrast + 0.5f) * 255f + brightness
    val cb = ColorMatrix(
        floatArrayOf(
            contrast * rScale, 0f, 0f, 0f, translate,
            0f, contrast * gScale, 0f, 0f, translate,
            0f, 0f, contrast * bScale, 0f, translate,
            0f, 0f, 0f, 1f, 0f
        )
    )
    sat.postConcat(cb)
    return sat
}

private fun boxBlurArgb(pixels: IntArray, width: Int, height: Int, radius: Int): IntArray {
    if (radius <= 0) return pixels.clone()
    val tmp = IntArray(pixels.size)
    val out = IntArray(pixels.size)
    val window = radius * 2 + 1

    // Horizontal pass
    for (y in 0 until height) {
        val rowOffset = y * width
        var rSum = 0
        var gSum = 0
        var bSum = 0
        for (i in -radius..radius) {
            val px = pixels[rowOffset + i.coerceIn(0, width - 1)]
            rSum += (px shr 16) and 0xFF
            gSum += (px shr 8) and 0xFF
            bSum += px and 0xFF
        }
        for (x in 0 until width) {
            tmp[rowOffset + x] = (0xFF shl 24) or ((rSum / window) shl 16) or ((gSum / window) shl 8) or (bSum / window)
            val removeIdx = (x - radius).coerceIn(0, width - 1)
            val addIdx = (x + radius + 1).coerceIn(0, width - 1)
            val pxOut = pixels[rowOffset + removeIdx]
            val pxIn = pixels[rowOffset + addIdx]
            rSum += ((pxIn shr 16) and 0xFF) - ((pxOut shr 16) and 0xFF)
            gSum += ((pxIn shr 8) and 0xFF) - ((pxOut shr 8) and 0xFF)
            bSum += (pxIn and 0xFF) - (pxOut and 0xFF)
        }
    }

    // Vertical pass
    for (x in 0 until width) {
        var rSum = 0
        var gSum = 0
        var bSum = 0
        for (i in -radius..radius) {
            val px = tmp[i.coerceIn(0, height - 1) * width + x]
            rSum += (px shr 16) and 0xFF
            gSum += (px shr 8) and 0xFF
            bSum += px and 0xFF
        }
        for (y in 0 until height) {
            out[y * width + x] = (0xFF shl 24) or ((rSum / window) shl 16) or ((gSum / window) shl 8) or (bSum / window)
            val removeIdx = (y - radius).coerceIn(0, height - 1)
            val addIdx = (y + radius + 1).coerceIn(0, height - 1)
            val pxOut = tmp[removeIdx * width + x]
            val pxIn = tmp[addIdx * width + x]
            rSum += ((pxIn shr 16) and 0xFF) - ((pxOut shr 16) and 0xFF)
            gSum += ((pxIn shr 8) and 0xFF) - ((pxOut shr 8) and 0xFF)
            bSum += (pxIn and 0xFF) - (pxOut and 0xFF)
        }
    }
    return out
}

private fun boxBlurGray(gray: IntArray, width: Int, height: Int, radius: Int): IntArray {
    if (radius <= 0) return gray.clone()
    val tmp = IntArray(gray.size)
    val out = IntArray(gray.size)
    val window = radius * 2 + 1

    for (y in 0 until height) {
        val row = y * width
        var sum = 0
        for (i in -radius..radius) sum += gray[row + i.coerceIn(0, width - 1)]
        for (x in 0 until width) {
            tmp[row + x] = sum / window
            sum += gray[row + (x + radius + 1).coerceIn(0, width - 1)] - gray[row + (x - radius).coerceIn(0, width - 1)]
        }
    }
    for (x in 0 until width) {
        var sum = 0
        for (i in -radius..radius) sum += tmp[i.coerceIn(0, height - 1) * width + x]
        for (y in 0 until height) {
            out[y * width + x] = sum / window
            sum += tmp[(y + radius + 1).coerceIn(0, height - 1) * width + x] - tmp[(y - radius).coerceIn(0, height - 1) * width + x]
        }
    }
    return out
}

private fun computeGrayscale(pixels: IntArray): IntArray {
    val gray = IntArray(pixels.size)
    for (i in pixels.indices) {
        val px = pixels[i]
        val r = (px shr 16) and 0xFF
        val g = (px shr 8) and 0xFF
        val b = px and 0xFF
        gray[i] = (r * 77 + g * 150 + b * 29) shr 8
    }
    return gray
}

private fun computeSobelEdges(gray: IntArray, width: Int, height: Int): IntArray {
    val edges = IntArray(gray.size)
    for (y in 1 until height - 1) {
        val row = y * width
        val rowUp = (y - 1) * width
        val rowDn = (y + 1) * width
        for (x in 1 until width - 1) {
            val tl = gray[rowUp + x - 1]
            val tc = gray[rowUp + x]
            val tr = gray[rowUp + x + 1]
            val ml = gray[row + x - 1]
            val mr = gray[row + x + 1]
            val bl = gray[rowDn + x - 1]
            val bc = gray[rowDn + x]
            val br = gray[rowDn + x + 1]
            val gx = -tl + tr - 2 * ml + 2 * mr - bl + br
            val gy = -tl - 2 * tc - tr + bl + 2 * bc + br
            edges[row + x] = (abs(gx) + abs(gy)).coerceIn(0, 255)
        }
    }
    return edges
}

private fun quantizeChannel(value: Int, levels: Int): Int {
    val step = 255f / (levels - 1).coerceAtLeast(1)
    return (((value / step).roundToInt()) * step).roundToInt().coerceIn(0, 255)
}

private fun renderCartoon3D(src: Bitmap): Bitmap {
    val graded = applyColorMatrixCopy(
        src,
        buildStyleColorMatrix(saturation = 1.52f, contrast = 1.18f, brightness = 8f, rScale = 1.04f, gScale = 1.01f, bScale = 1.03f)
    )
    val w = graded.width
    val h = graded.height
    val pixels = IntArray(w * h)
    graded.getPixels(pixels, 0, w, 0, 0, w, h)
    val smooth = boxBlurArgb(pixels, w, h, radius = 3)
    val gray = computeGrayscale(smooth)
    val edges = computeSobelEdges(gray, w, h)

    for (i in pixels.indices) {
        val px = smooth[i]
        var r = quantizeChannel((px shr 16) and 0xFF, 7)
        var g = quantizeChannel((px shr 8) and 0xFF, 7)
        var b = quantizeChannel(px and 0xFF, 7)
        val e = edges[i]
        if (e > 58) {
            val edgeFactor = (1f - ((e - 58) / 140f).coerceIn(0f, 0.72f))
            r = (r * edgeFactor).roundToInt()
            g = (g * edgeFactor).roundToInt()
            b = (b * edgeFactor).roundToInt()
        }
        pixels[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }
    graded.setPixels(pixels, 0, w, 0, 0, w, h)
    // Soft glossy 3D highlight
    val canvas = Canvas(graded)
    val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
            w * 0.5f, h * 0.30f, max(w, h) * 0.65f,
            intArrayOf(Color.argb(42, 255, 245, 225), Color.TRANSPARENT),
            null,
            Shader.TileMode.CLAMP
        )
    }
    canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), glowPaint)
    return graded
}

private fun renderAnime(src: Bitmap): Bitmap {
    val graded = applyColorMatrixCopy(
        src,
        buildStyleColorMatrix(saturation = 1.65f, contrast = 1.24f, brightness = 12f, rScale = 1.05f, gScale = 0.99f, bScale = 1.12f)
    )
    val w = graded.width
    val h = graded.height
    val pixels = IntArray(w * h)
    graded.getPixels(pixels, 0, w, 0, 0, w, h)
    val smooth = boxBlurArgb(pixels, w, h, radius = 2)
    val gray = computeGrayscale(smooth)
    val edges = computeSobelEdges(gray, w, h)

    for (i in pixels.indices) {
        val px = smooth[i]
        var r = quantizeChannel((px shr 16) and 0xFF, 5)
        var g = quantizeChannel((px shr 8) and 0xFF, 5)
        var b = quantizeChannel(px and 0xFF, 5)
        val e = edges[i]
        if (e > 44) {
            r = (r * 0.14f).roundToInt()
            g = (g * 0.12f).roundToInt()
            b = (b * 0.24f).roundToInt()
        } else if (r + g + b > 520) {
            // Soft luminous pastel anime bloom
            r = (r + 18).coerceAtMost(255)
            g = (g + 10).coerceAtMost(255)
            b = (b + 22).coerceAtMost(255)
        }
        pixels[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }
    graded.setPixels(pixels, 0, w, 0, 0, w, h)
    return graded
}

private fun renderPencilSketch(src: Bitmap): Bitmap {
    val w = src.width
    val h = src.height
    val pixels = IntArray(w * h)
    src.getPixels(pixels, 0, w, 0, 0, w, h)
    val gray = computeGrayscale(pixels)
    val inverted = IntArray(gray.size) { 255 - gray[it] }
    val blurredInv = boxBlurGray(gray = inverted, width = w, height = h, radius = 7)
    val edges = computeSobelEdges(gray, w, h)

    for (y in 0 until h) {
        val row = y * w
        for (x in 0 until w) {
            val i = row + x
            val denom = (256 - blurredInv[i]).coerceAtLeast(1)
            val dodged = min(255, (gray[i] shl 8) / denom)
            val hatch = if (((x + y) % 6 == 0) && gray[i] < 120) 24 else 0
            val edgeInk = (edges[i] * 0.35f).roundToInt()
            val v = (dodged - edgeInk - hatch).coerceIn(18, 252)
            // Warm off-white sketchbook paper tint
            val r = (v * 0.99f).roundToInt().coerceIn(0, 255)
            val g = (v * 0.97f).roundToInt().coerceIn(0, 255)
            val b = (v * 0.92f).roundToInt().coerceIn(0, 255)
            pixels[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
    }
    val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    out.setPixels(pixels, 0, w, 0, 0, w, h)
    return out
}

private fun renderOilPainting(src: Bitmap): Bitmap {
    val graded = applyColorMatrixCopy(
        src,
        buildStyleColorMatrix(saturation = 1.42f, contrast = 1.22f, brightness = 4f, rScale = 1.09f, gScale = 1.02f, bScale = 0.88f)
    )
    val w = graded.width
    val h = graded.height
    val pixels = IntArray(w * h)
    graded.getPixels(pixels, 0, w, 0, 0, w, h)
    val pass1 = boxBlurArgb(pixels, w, h, radius = 4)
    val smooth = boxBlurArgb(pass1, w, h, radius = 3)

    for (y in 0 until h) {
        val row = y * w
        for (x in 0 until w) {
            val i = row + x
            val px = smooth[i]
            val weave = if (((x + y) % 5 == 0) || ((x - y) and 7 == 0)) -6 else 4
            val r = (quantizeChannel((px shr 16) and 0xFF, 8) + weave).coerceIn(0, 255)
            val g = (quantizeChannel((px shr 8) and 0xFF, 8) + weave).coerceIn(0, 255)
            val b = (quantizeChannel(px and 0xFF, 8) + weave).coerceIn(0, 255)
            pixels[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
    }
    graded.setPixels(pixels, 0, w, 0, 0, w, h)
    return graded
}

private fun renderRoyalPortrait(src: Bitmap): Bitmap {
    val out = applyColorMatrixCopy(
        src,
        buildStyleColorMatrix(saturation = 1.28f, contrast = 1.26f, brightness = -6f, rScale = 1.14f, gScale = 1.02f, bScale = 0.80f)
    )
    val w = out.width.toFloat()
    val h = out.height.toFloat()
    val canvas = Canvas(out)
    // Regal palace candlelight vignette
    val vignette = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
            w * 0.5f, h * 0.42f, max(w, h) * 0.68f,
            intArrayOf(Color.argb(28, 255, 215, 110), Color.argb(40, 48, 12, 32), Color.argb(170, 24, 10, 22)),
            floatArrayOf(0f, 0.58f, 1f),
            Shader.TileMode.CLAMP
        )
    }
    canvas.drawRect(0f, 0f, w, h, vignette)
    // Ornate antique gold double hairline border
    val pad = min(w, h) * 0.032f
    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = max(2f, min(w, h) * 0.006f)
        color = Color.argb(210, 232, 193, 94)
    }
    canvas.drawRect(pad, pad, w - pad, h - pad, borderPaint)
    val innerPad = pad + borderPaint.strokeWidth * 2.2f
    borderPaint.strokeWidth = max(1.2f, borderPaint.strokeWidth * 0.5f)
    borderPaint.alpha = 150
    canvas.drawRect(innerPad, innerPad, w - innerPad, h - innerPad, borderPaint)
    return out
}

private fun renderOldAge(src: Bitmap): Bitmap {
    val graded = applyColorMatrixCopy(
        src,
        buildStyleColorMatrix(saturation = 0.34f, contrast = 1.08f, brightness = 6f, rScale = 1.08f, gScale = 1.02f, bScale = 0.90f)
    )
    val w = graded.width
    val h = graded.height
    val pixels = IntArray(w * h)
    graded.getPixels(pixels, 0, w, 0, 0, w, h)
    val gray = computeGrayscale(pixels)
    val edges = computeSobelEdges(gray, w, h)

    for (i in pixels.indices) {
        val px = pixels[i]
        var r = (px shr 16) and 0xFF
        var g = (px shr 8) and 0xFF
        var b = px and 0xFF
        // Subtle aged silver-hair & fine texture emphasis
        val microGrain = ((i * 37) % 13) - 6
        val crease = (edges[i] * 0.16f).roundToInt()
        r = (r + microGrain - crease + 12).coerceIn(18, 245)
        g = (g + microGrain - crease + 10).coerceIn(18, 242)
        b = (b + microGrain - crease + 8).coerceIn(18, 238)
        pixels[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }
    graded.setPixels(pixels, 0, w, 0, 0, w, h)
    val canvas = Canvas(graded)
    val vignette = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
            w * 0.5f, h * 0.45f, max(w, h) * 0.72f,
            intArrayOf(Color.TRANSPARENT, Color.argb(120, 42, 34, 28)),
            floatArrayOf(0.45f, 1f),
            Shader.TileMode.CLAMP
        )
    }
    canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), vignette)
    return graded
}

private fun renderBeardStyle(src: Bitmap): Bitmap {
    // Rugged warm cinematic masculine look with soft sculpted lower-face shading & crisp contrast
    val out = applyColorMatrixCopy(
        src,
        buildStyleColorMatrix(saturation = 0.88f, contrast = 1.24f, brightness = -4f, rScale = 1.07f, gScale = 0.99f, bScale = 0.91f)
    )
    val w = out.width
    val h = out.height
    val pixels = IntArray(w * h)
    out.getPixels(pixels, 0, w, 0, 0, w, h)
    val gray = computeGrayscale(pixels)
    val edges = computeSobelEdges(gray, w, h)

    val cx = w * 0.5f
    val cy = h * 0.63f
    val rx = w * 0.24f
    val ry = h * 0.16f

    for (y in 0 until h) {
        val dy = (y - cy) / ry
        val row = y * w
        for (x in 0 until w) {
            val i = row + x
            val px = pixels[i]
            var r = (px shr 16) and 0xFF
            var g = (px shr 8) and 0xFF
            var b = px and 0xFF
            val dx = (x - cx) / rx
            val distSq = dx * dx + dy * dy
            if (distSq < 1.0f && y > h * 0.52f) {
                val mask = (1f - sqrt(distSq)).coerceIn(0f, 1f) * 0.58f
                val whisker = (((x * 17 + y * 31) % 19) - 9) * mask
                val darken = 1f - mask * 0.55f
                r = (r * darken + whisker).roundToInt().coerceIn(0, 255)
                g = (g * darken + whisker).roundToInt().coerceIn(0, 255)
                b = (b * darken + whisker).roundToInt().coerceIn(0, 255)
            }
            val crisp = (edges[i] * 0.08f).roundToInt()
            r = (r - crisp).coerceIn(0, 255)
            g = (g - crisp).coerceIn(0, 255)
            b = (b - crisp).coerceIn(0, 255)
            pixels[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
    }
    out.setPixels(pixels, 0, w, 0, 0, w, h)
    val canvas = Canvas(out)
    val vignette = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
            w * 0.5f, h * 0.44f, max(w, h) * 0.72f,
            intArrayOf(Color.TRANSPARENT, Color.argb(95, 18, 15, 12)),
            floatArrayOf(0.5f, 1f),
            Shader.TileMode.CLAMP
        )
    }
    canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), vignette)
    return out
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
