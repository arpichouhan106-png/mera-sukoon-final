package com.example.ai

import android.util.Base64
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.TextPart
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.coroutineContext

private const val TAG = "AiChatHelper"
private const val GEMINI_MODEL = "gemini-3.5-flash-lite"
private const val GEMINI_BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"

/**
 * ============================================================================
 * GEMINI API KEY CONFIGURATION (Google AI Studio: aistudio.google.com/apikey)
 * ============================================================================
 * AI Studio ke Secrets panel / `.env` me `GEMINI_API_KEY` set karein.
 * Agar API key set nahi hogi, to app automatically Firebase AI Logic (`Firebase.ai`)
 * ke zariye `gemini-3.5-flash-lite` se reply lane ki koshish karega.
 */
private const val MANUAL_GEMINI_API_KEY = ""

enum class SaathiStyle(val label: String, val subtitle: String, val badgeEmoji: String) {
    SUKOON("Dil Se Sukoon", "Emotional, warm & dil ko chhoone wala saathi", "🌙"),
    FRIENDLY("Friendly Saathi", "Warm, caring & casual best friend (Dost)", "💛");

    companion object {
        fun fromLabel(label: String): SaathiStyle = when (label) {
            "Friendly Saathi", "Dost" -> FRIENDLY
            "Dil Se / Sukoon Mode", "Dil Se Sukoon" -> SUKOON
            else -> SUKOON
        }
    }
}

class AiChatHelper {

    fun resolveApiKey(): String {
        if (MANUAL_GEMINI_API_KEY.isNotBlank() && !MANUAL_GEMINI_API_KEY.startsWith("YOUR_")) {
            return MANUAL_GEMINI_API_KEY.trim()
        }
        val buildConfigKey = runCatching { BuildConfig.GEMINI_API_KEY }.getOrDefault("")
        if (buildConfigKey.isNotBlank() && !buildConfigKey.startsWith("YOUR_")) {
            return buildConfigKey.trim()
        }
        return ""
    }

    private fun systemPromptFor(style: SaathiStyle): String = when (style) {
        SaathiStyle.SUKOON -> """
            You are 'Dil Se Sukoon', an empathetic, emotionally intelligent, and deeply warm Indian companion inside the Mera Sukoon app.
            Reply in short, warm, soulful Hindi/Hinglish (strictly 2 to 3 short lines max, under 35 words) tailored directly to what the user asked or felt, like a caring best friend whose words bring instant peace to the heart.
            NEVER write long paragraphs, bullet points, or lectures. Every reply must feel deeply personal, comforting, and fresh.
        """.trimIndent()

        SaathiStyle.FRIENDLY -> """
            You are 'Friendly Saathi' (Dost) inside 'Dil Se Sukoon' in the Mera Sukoon app.
            Reply in short, warm, soulful Hindi/Hinglish (strictly 2 to 3 short lines max, under 35 words) tailored directly to what the user asked or felt, like a caring best friend whose words bring instant peace to the heart.
            NEVER write long paragraphs or generic templates. Keep it natural, affectionate, and comforting.
        """.trimIndent()
    }

    suspend fun streamReply(
        styleLabel: String,
        userMessage: String,
        historyPairs: List<Pair<String, String>>,
        audioBase64: String? = null,
        onChunk: (String) -> Unit
    ): String {
        val style = SaathiStyle.fromLabel(styleLabel)
        val apiKey = resolveApiKey()

        if (apiKey.isBlank()) {
            // Try keyless Firebase AI Logic (gemini-3.5-flash-lite) when no REST API key is provided
            return streamViaFirebaseAi(style, userMessage, historyPairs, audioBase64, onChunk)
        }

        val payload = buildRequestPayload(style, userMessage, historyPairs, audioBase64)

        return withContext(Dispatchers.IO) {
            try {
                val streamed = executeStreamingRequest(apiKey, payload, onChunk)
                if (streamed.isNotBlank()) {
                    return@withContext streamed
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Streaming request failed, trying standard generateContent: ${e.message}")
                if (e is GeminiApiException && e.httpCode in listOf(400, 401, 403)) {
                    throw e
                }
            }

            try {
                val standard = executeStandardRequest(apiKey, payload)
                if (standard.isNotBlank()) {
                    onChunk(standard)
                    return@withContext standard
                }
            } catch (e: CancellationException) {
                throw e
            } catch (restError: Exception) {
                Log.w(TAG, "REST generateContent failed, trying Firebase AI fallback: ${restError.message}")
                return@withContext runCatching {
                    streamViaFirebaseAi(style, userMessage, historyPairs, audioBase64, onChunk)
                }.getOrElse {
                    throw restError
                }
            }

            throw IllegalStateException("Gemini AI ne khali jawaab bheja. Kripya dubara koshish karein.")
        }
    }

    private suspend fun streamViaFirebaseAi(
        style: SaathiStyle,
        userMessage: String,
        historyPairs: List<Pair<String, String>>,
        audioBase64: String?,
        onChunk: (String) -> Unit
    ): String {
        val model = Firebase.ai.generativeModel(
            modelName = GEMINI_MODEL,
            generationConfig = generationConfig {
                temperature = 0.85f
                topP = 0.95f
                maxOutputTokens = 600
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            },
            systemInstruction = content { text(systemPromptFor(style)) }
        )

        val historyContents = historyPairs.takeLast(12).mapNotNull { (role, text) ->
            val trimmed = text.trim()
            if (trimmed.isEmpty()) null
            else content(if (role == "USER") "user" else "model") { text(trimmed) }
        }

        val cleanMsg = userMessage.trim()
        val chatHistory = if (historyContents.isNotEmpty() &&
            historyPairs.lastOrNull()?.first == "USER" &&
            historyPairs.lastOrNull()?.second?.trim() == cleanMsg
        ) {
            historyContents.dropLast(1)
        } else {
            historyContents
        }

        val chat = model.startChat(history = chatHistory)
        val buffer = StringBuilder()
        val flow = if (!audioBase64.isNullOrBlank()) {
            val audioBytes = Base64.decode(audioBase64, Base64.DEFAULT)
            val multimodalContent = Content(
                role = "user",
                parts = listOf(
                    InlineDataPart(audioBytes, "audio/mp4"),
                    TextPart(
                        "The user sent a voice message ($cleanMsg). Listen carefully to their spoken words, emotions, and tone, and reply warmly in character (strictly 2 to 3 short lines max, under 35 words)."
                    )
                )
            )
            chat.sendMessageStream(multimodalContent)
        } else {
            chat.sendMessageStream(cleanMsg)
        }
        flow.collect { chunk ->
            coroutineContext.ensureActive()
            val delta = chunk.text
            if (!delta.isNullOrEmpty()) {
                buffer.append(delta)
                onChunk(buffer.toString())
            }
        }
        val finalText = buffer.toString().trim()
        if (finalText.isBlank()) {
            throw IllegalStateException("Gemini AI se jawaab nahi mil saka. Kripya dubara try karein.")
        }
        return finalText
    }

    private fun buildRequestPayload(
        style: SaathiStyle,
        userMessage: String,
        historyPairs: List<Pair<String, String>>,
        audioBase64: String?
    ): JSONObject {
        val cleanMsg = userMessage.trim()
        val hasAudio = !audioBase64.isNullOrBlank()
        val trimmedHistory = if (historyPairs.isNotEmpty() &&
            historyPairs.lastOrNull()?.first == "USER" &&
            historyPairs.lastOrNull()?.second?.trim() == cleanMsg
        ) {
            historyPairs.dropLast(1)
        } else {
            historyPairs
        }

        val contentsArray = JSONArray()
        trimmedHistory.takeLast(12).forEach { (role, text) ->
            val trimmed = text.trim()
            if (trimmed.isNotEmpty()) {
                val geminiRole = if (role == "USER") "user" else "model"
                contentsArray.put(
                    JSONObject().apply {
                        put("role", geminiRole)
                        put("parts", JSONArray().put(JSONObject().put("text", trimmed)))
                    }
                )
            }
        }
        val userParts = JSONArray()
        if (hasAudio) {
            userParts.put(
                JSONObject().put(
                    "inlineData",
                    JSONObject().apply {
                        put("mimeType", "audio/mp4")
                        put("data", audioBase64)
                    }
                )
            )
            userParts.put(
                JSONObject().put(
                    "text",
                    "The user sent a voice message ($cleanMsg). Listen carefully to their spoken words, emotions, and tone, and reply warmly in character (strictly 2 to 3 short lines max, under 35 words)."
                )
            )
        } else {
            userParts.put(JSONObject().put("text", cleanMsg))
        }
        contentsArray.put(
            JSONObject().apply {
                put("role", "user")
                put("parts", userParts)
            }
        )

        return JSONObject().apply {
            put(
                "systemInstruction",
                JSONObject().put(
                    "parts",
                    JSONArray().put(JSONObject().put("text", systemPromptFor(style)))
                )
            )
            put("contents", contentsArray)
            put(
                "generationConfig",
                JSONObject().apply {
                    put("temperature", 0.85)
                    put("topP", 0.95)
                    put("maxOutputTokens", 600)
                }
            )
        }
    }

    private suspend fun executeStreamingRequest(
        apiKey: String,
        payload: JSONObject,
        onChunk: (String) -> Unit
    ): String {
        val url = URL("$GEMINI_BASE_URL/$GEMINI_MODEL:streamGenerateContent?alt=sse&key=$apiKey")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 35_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("Accept", "text/event-stream")
        }

        return try {
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(payload.toString())
                writer.flush()
            }

            val code = conn.responseCode
            if (code !in 200..299) {
                val errBody = conn.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                throw GeminiApiException(code, parseGeminiError(code, errBody))
            }

            val buffer = StringBuilder()
            BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { reader ->
                var line: String?
                while (reader.readLine().also { line = it } != null) {
                    coroutineContext.ensureActive()
                    val raw = line?.trim().orEmpty()
                    if (raw.startsWith("data:")) {
                        val jsonStr = raw.removePrefix("data:").trim()
                        if (jsonStr.isNotEmpty() && jsonStr != "[DONE]") {
                            val delta = extractTextFromResponseJson(jsonStr)
                            if (delta.isNotEmpty()) {
                                buffer.append(delta)
                                onChunk(buffer.toString())
                            }
                        }
                    }
                }
            }
            buffer.toString().trim()
        } finally {
            conn.disconnect()
        }
    }

    private fun executeStandardRequest(apiKey: String, payload: JSONObject): String {
        val url = URL("$GEMINI_BASE_URL/$GEMINI_MODEL:generateContent?key=$apiKey")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 35_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
        }

        return try {
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(payload.toString())
                writer.flush()
            }

            val code = conn.responseCode
            if (code !in 200..299) {
                val errBody = conn.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                throw GeminiApiException(code, parseGeminiError(code, errBody))
            }

            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            extractTextFromResponseJson(body).trim()
        } finally {
            conn.disconnect()
        }
    }

    private fun extractTextFromResponseJson(jsonStr: String): String {
        return try {
            val root = JSONObject(jsonStr)
            val candidates = root.optJSONArray("candidates") ?: return ""
            if (candidates.length() == 0) return ""
            val content = candidates.optJSONObject(0)?.optJSONObject("content") ?: return ""
            val parts = content.optJSONArray("parts") ?: return ""
            val sb = StringBuilder()
            for (i in 0 until parts.length()) {
                val partText = parts.optJSONObject(i)?.optString("text").orEmpty()
                sb.append(partText)
            }
            sb.toString()
        } catch (_: Exception) {
            ""
        }
    }

    private fun parseGeminiError(code: Int, errBody: String): String {
        val apiMsg = try {
            JSONObject(errBody).optJSONObject("error")?.optString("message").orEmpty()
        } catch (_: Exception) {
            ""
        }
        return when (code) {
            400, 401, 403 -> "Gemini API Key invalid ya unauthorized hai ($code). ${apiMsg.take(120)}"
            429 -> "Gemini API rate limit / quota poora ho gaya (429). Thodi der baad try karein."
            else -> apiMsg.ifBlank { "Gemini API error ($code). Internet connection check karein." }
        }
    }
}

private class GeminiApiException(val httpCode: Int, message: String) : Exception(message)
