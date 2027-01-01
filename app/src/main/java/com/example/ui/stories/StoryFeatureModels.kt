package com.example.ui.stories

import android.content.Context
import androidx.compose.runtime.Immutable
import com.example.data.StoryItem
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * All Story camera capture modes shown as pills in STORY mode.
 */
enum class StoryCaptureMode(val label: String) {
    NORMAL("Normal"),
    CREATE("Create"),
    BOOMERANG("Boomerang"),
    LAYOUT("Layout"),
    HANDS_FREE("Hands-free"),
    DUAL("Dual")
}

/**
 * Freehand drawing brush tools inside Story editor.
 */
enum class StoryDrawTool(val label: String) {
    PEN("Pen"),
    MARKER("Marker"),
    NEON("Neon"),
    ERASER("Eraser")
}

/**
 * Text alignment options for Story text overlay.
 */
enum class StoryTextAlign(val label: String) {
    LEFT("Left"),
    CENTER("Center"),
    RIGHT("Right")
}

@Immutable
data class StoryDrawPoint(
    val x: Float,
    val y: Float
)

@Immutable
data class StoryDrawStroke(
    val tool: String = StoryDrawTool.PEN.name,
    val colorArgb: Long = 0xFFFFFFFFL,
    val strokeWidth: Float = 8f,
    val points: List<StoryDrawPoint> = emptyList()
)

/**
 * All 14 interactive Story stickers supported across Editor & Viewer.
 */
enum class StoryStickerType(val label: String, val badge: String) {
    LOCATION("Location", "Location"),
    MENTION("@Mention", "@"),
    HASHTAG("#Hashtag", "#"),
    MUSIC("Music", "Music"),
    POLL("Poll", "Poll"),
    QUESTION("Question", "Q&A"),
    QUIZ("Quiz", "Quiz"),
    EMOJI_SLIDER("Emoji Slider", "Slider"),
    COUNTDOWN("Countdown", "Timer"),
    LINK("Link", "Link"),
    ADD_YOURS("Add Yours", "Yours"),
    CUTOUT("Cutout", "Cutout"),
    REVEAL("Reveal", "Reveal"),
    FRAME_POLAROID("Frames", "Frame")
}

@Immutable
data class StoryInteractiveSticker(
    val id: String = UUID.randomUUID().toString(),
    val type: String = StoryStickerType.LOCATION.name,
    val title: String = "",
    val subtitle: String = "",
    val optionA: String = "Yes",
    val optionB: String = "No",
    val options: List<String> = emptyList(),
    val correctIndex: Int = 0,
    val emoji: String = "❤️",
    val targetMs: Long = 0L,
    val url: String = "",
    val imageBase64: String? = null,
    val xNorm: Float = 0.5f,
    val yNorm: Float = 0.45f,
    val scale: Float = 1f,
    val rotationDeg: Float = 0f
)

@Immutable
data class StoryPrivacySettings(
    val saveToArchive: Boolean = true,
    val audience: String = "YOUR_STORY", // "YOUR_STORY", "CLOSE_FRIENDS", "EVERYONE"
    val closeFriendsIds: List<String> = emptyList(),
    val hideStoryFromIds: List<String> = emptyList(),
    val allowReplies: String = "EVERYONE", // "EVERYONE", "FOLLOWING_BACK", "OFF"
    val allowShareToStory: Boolean = true,
    val allowShareAsMessage: Boolean = true
)

@Immutable
data class StoryHighlight(
    val id: String = UUID.randomUUID().toString(),
    val ownerUid: String = "",
    val title: String = "Highlights",
    val coverEmoji: String = "✨",
    val coverBase64: String? = null,
    val storyIds: List<String> = emptyList(),
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis()
)

const val STORY_EDIT_WINDOW_MS = 15L * 60L * 1000L

fun StoryItem.canEditOverlaysNow(nowMs: Long = System.currentTimeMillis()): Boolean {
    return createdAtMs > 0L && (nowMs - createdAtMs) <= STORY_EDIT_WINDOW_MS
}

fun StoryItem.remainingEditMinutes(nowMs: Long = System.currentTimeMillis()): Int {
    val leftMs = (STORY_EDIT_WINDOW_MS - (nowMs - createdAtMs)).coerceAtLeast(0L)
    return ((leftMs + 59_999L) / 60_000L).toInt()
}

// --- JSON Serialization Helpers (zero reflection, ProGuard-safe) ---

fun encodeStoryDrawStrokesJson(strokes: List<StoryDrawStroke>): String {
    if (strokes.isEmpty()) return ""
    return runCatching {
        val arr = JSONArray()
        strokes.take(80).forEach { stroke ->
            if (stroke.points.isEmpty()) return@forEach
            val ptsArr = JSONArray()
            stroke.points.take(180).forEach { pt ->
                ptsArr.put(JSONArray().put(pt.x.toDouble()).put(pt.y.toDouble()))
            }
            arr.put(
                JSONObject().apply {
                    put("t", stroke.tool)
                    put("c", stroke.colorArgb)
                    put("w", stroke.strokeWidth.toDouble())
                    put("p", ptsArr)
                }
            )
        }
        arr.toString()
    }.getOrDefault("")
}

fun decodeStoryDrawStrokesJson(raw: String?): List<StoryDrawStroke> {
    if (raw.isNullOrBlank()) return emptyList()
    return runCatching {
        val arr = JSONArray(raw)
        val out = ArrayList<StoryDrawStroke>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val ptsArr = obj.optJSONArray("p") ?: continue
            val pts = ArrayList<StoryDrawPoint>(ptsArr.length())
            for (j in 0 until ptsArr.length()) {
                val p = ptsArr.optJSONArray(j) ?: continue
                if (p.length() >= 2) {
                    pts.add(StoryDrawPoint(p.optDouble(0, 0.0).toFloat(), p.optDouble(1, 0.0).toFloat()))
                }
            }
            if (pts.isNotEmpty()) {
                out.add(
                    StoryDrawStroke(
                        tool = obj.optString("t", StoryDrawTool.PEN.name),
                        colorArgb = obj.optLong("c", 0xFFFFFFFFL),
                        strokeWidth = obj.optDouble("w", 8.0).toFloat(),
                        points = pts
                    )
                )
            }
        }
        out
    }.getOrDefault(emptyList())
}

fun encodeStoryStickersJson(stickers: List<StoryInteractiveSticker>): String {
    if (stickers.isEmpty()) return ""
    return runCatching {
        val arr = JSONArray()
        stickers.take(24).forEach { s ->
            val optsArr = JSONArray()
            s.options.forEach { optsArr.put(it) }
            arr.put(
                JSONObject().apply {
                    put("id", s.id)
                    put("ty", s.type)
                    put("ti", s.title)
                    put("su", s.subtitle)
                    put("oa", s.optionA)
                    put("ob", s.optionB)
                    put("op", optsArr)
                    put("ci", s.correctIndex)
                    put("em", s.emoji)
                    put("tm", s.targetMs)
                    put("ul", s.url)
                    if (!s.imageBase64.isNullOrBlank() && s.imageBase64.length <= 120_000) {
                        put("im", s.imageBase64)
                    }
                    put("x", s.xNorm.toDouble())
                    put("y", s.yNorm.toDouble())
                    put("sc", s.scale.toDouble())
                    put("rt", s.rotationDeg.toDouble())
                }
            )
        }
        arr.toString()
    }.getOrDefault("")
}

fun decodeStoryStickersJson(raw: String?): List<StoryInteractiveSticker> {
    if (raw.isNullOrBlank()) return emptyList()
    return runCatching {
        val arr = JSONArray(raw)
        val out = ArrayList<StoryInteractiveSticker>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val optsArr = obj.optJSONArray("op")
            val opts = mutableListOf<String>()
            if (optsArr != null) {
                for (j in 0 until optsArr.length()) {
                    val v = optsArr.optString(j)
                    if (v.isNotBlank()) opts.add(v)
                }
            }
            out.add(
                StoryInteractiveSticker(
                    id = obj.optString("id", UUID.randomUUID().toString()),
                    type = obj.optString("ty", StoryStickerType.LOCATION.name),
                    title = obj.optString("ti", ""),
                    subtitle = obj.optString("su", ""),
                    optionA = obj.optString("oa", "Yes"),
                    optionB = obj.optString("ob", "No"),
                    options = opts,
                    correctIndex = obj.optInt("ci", 0),
                    emoji = obj.optString("em", "❤️"),
                    targetMs = obj.optLong("tm", 0L),
                    url = obj.optString("ul", ""),
                    imageBase64 = obj.optString("im", "").takeIf { it.isNotBlank() },
                    xNorm = obj.optDouble("x", 0.5).toFloat(),
                    yNorm = obj.optDouble("y", 0.45).toFloat(),
                    scale = obj.optDouble("sc", 1.0).toFloat(),
                    rotationDeg = obj.optDouble("rt", 0.0).toFloat()
                )
            )
        }
        out
    }.getOrDefault(emptyList())
}

// --- Per-User Persisted Story Privacy Settings ---

object StoryPrivacyStore {
    private const val PREFS_NAME = "merasukoon_story_privacy_v1"

    private fun safeKey(uid: String) = "uid_${uid.ifBlank { "guest" }.replace(Regex("[^A-Za-z0-9_]"), "_")}"

    fun load(context: Context, uid: String): StoryPrivacySettings {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(safeKey(uid), null)
            ?: return StoryPrivacySettings()
        return runCatching {
            val obj = JSONObject(raw)
            val cfArr = obj.optJSONArray("cf")
            val hideArr = obj.optJSONArray("hf")
            val cf = buildList {
                if (cfArr != null) for (i in 0 until cfArr.length()) cfArr.optString(i).takeIf(String::isNotBlank)?.let(::add)
            }
            val hf = buildList {
                if (hideArr != null) for (i in 0 until hideArr.length()) hideArr.optString(i).takeIf(String::isNotBlank)?.let(::add)
            }
            StoryPrivacySettings(
                saveToArchive = obj.optBoolean("arc", true),
                audience = obj.optString("aud", "YOUR_STORY"),
                closeFriendsIds = cf,
                hideStoryFromIds = hf,
                allowReplies = obj.optString("rep", "EVERYONE"),
                allowShareToStory = obj.optBoolean("sts", true),
                allowShareAsMessage = obj.optBoolean("stm", true)
            )
        }.getOrDefault(StoryPrivacySettings())
    }

    fun save(
        context: Context,
        uid: String,
        settings: StoryPrivacySettings,
        firestore: FirebaseFirestore? = null
    ) {
        val json = JSONObject().apply {
            put("arc", settings.saveToArchive)
            put("aud", settings.audience)
            put("cf", JSONArray(settings.closeFriendsIds.distinct()))
            put("hf", JSONArray(settings.hideStoryFromIds.distinct()))
            put("rep", settings.allowReplies)
            put("sts", settings.allowShareToStory)
            put("stm", settings.allowShareAsMessage)
        }
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(safeKey(uid), json.toString())
            .apply()

        if (firestore != null && uid.isNotBlank()) {
            runCatching {
                firestore.collection("users").document(uid)
                    .collection("story_settings").document("prefs")
                    .set(
                        mapOf(
                            "saveToArchive" to settings.saveToArchive,
                            "audience" to settings.audience,
                            "closeFriendsIds" to settings.closeFriendsIds.distinct(),
                            "hideStoryFromIds" to settings.hideStoryFromIds.distinct(),
                            "allowReplies" to settings.allowReplies,
                            "allowShareToStory" to settings.allowShareToStory,
                            "allowShareAsMessage" to settings.allowShareAsMessage,
                            "updatedAtMs" to System.currentTimeMillis()
                        ),
                        SetOptions.merge()
                    )
            }
        }
    }
}

// --- Per-User Story Archive & Profile Highlights Store ---

object StoryArchiveHighlightsStore {
    private const val PREFS_NAME = "merasukoon_story_archive_hl_v1"
    private val _version = MutableStateFlow(0L)
    val version: StateFlow<Long> = _version.asStateFlow()

    private fun safeUid(uid: String) = uid.ifBlank { "guest" }.replace(Regex("[^A-Za-z0-9_]"), "_")
    private fun archiveKey(uid: String) = "arc_${safeUid(uid)}"
    private fun highlightsKey(uid: String) = "hl_${safeUid(uid)}"

    fun archiveStory(
        context: Context,
        uid: String,
        story: StoryItem,
        firestore: FirebaseFirestore? = null
    ) {
        if (!story.saveToArchive || uid.isBlank()) return
        val current = loadArchivedStories(context, uid).filterNot { it.id == story.id }.toMutableList()
        current.add(0, story)
        val trimmed = current.take(40)
        saveArchivedList(context, uid, trimmed)
        if (firestore != null) {
            runCatching {
                firestore.collection("users").document(uid)
                    .collection("story_archive").document(story.id)
                    .set(encodeStoryArchiveItem(story).toMap(), SetOptions.merge())
            }
        }
    }

    fun removeArchivedStory(
        context: Context,
        uid: String,
        storyId: String,
        firestore: FirebaseFirestore? = null
    ) {
        val next = loadArchivedStories(context, uid).filterNot { it.id == storyId }
        saveArchivedList(context, uid, next)
        // Remove deleted story id from any highlight referencing it
        val nextHighlights = loadHighlights(context, uid).mapNotNull { hl ->
            val updatedIds = hl.storyIds.filterNot { it == storyId }
            if (updatedIds.isEmpty()) null else hl.copy(storyIds = updatedIds, updatedAtMs = System.currentTimeMillis())
        }
        saveHighlightsList(context, uid, nextHighlights)
        if (firestore != null && uid.isNotBlank()) {
            runCatching {
                firestore.collection("users").document(uid)
                    .collection("story_archive").document(storyId).delete()
            }
        }
    }

    fun loadArchivedStories(context: Context, uid: String): List<StoryItem> {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(archiveKey(uid), null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val out = ArrayList<StoryItem>(arr.length())
            for (i in 0 until arr.length()) {
                decodeStoryArchiveItem(arr.optJSONObject(i) ?: continue)?.let(out::add)
            }
            out.sortedByDescending { it.createdAtMs }
        }.getOrDefault(emptyList())
    }

    fun saveHighlight(
        context: Context,
        uid: String,
        highlight: StoryHighlight,
        firestore: FirebaseFirestore? = null
    ) {
        val existing = loadHighlights(context, uid).filterNot { it.id == highlight.id }.toMutableList()
        existing.add(0, highlight.copy(ownerUid = uid, updatedAtMs = System.currentTimeMillis()))
        saveHighlightsList(context, uid, existing.take(24))
        if (firestore != null && uid.isNotBlank()) {
            runCatching {
                firestore.collection("users").document(uid)
                    .collection("story_highlights").document(highlight.id)
                    .set(
                        mapOf(
                            "id" to highlight.id,
                            "ownerUid" to uid,
                            "title" to highlight.title,
                            "coverEmoji" to highlight.coverEmoji,
                            "coverBase64" to (highlight.coverBase64?.take(120_000) ?: ""),
                            "storyIds" to highlight.storyIds.distinct(),
                            "createdAtMs" to highlight.createdAtMs,
                            "updatedAtMs" to System.currentTimeMillis()
                        ),
                        SetOptions.merge()
                    )
            }
        }
    }

    fun deleteHighlight(
        context: Context,
        uid: String,
        highlightId: String,
        firestore: FirebaseFirestore? = null
    ) {
        val next = loadHighlights(context, uid).filterNot { it.id == highlightId }
        saveHighlightsList(context, uid, next)
        if (firestore != null && uid.isNotBlank()) {
            runCatching {
                firestore.collection("users").document(uid)
                    .collection("story_highlights").document(highlightId).delete()
            }
        }
    }

    fun loadHighlights(context: Context, uid: String): List<StoryHighlight> {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(highlightsKey(uid), null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val out = ArrayList<StoryHighlight>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val idsArr = obj.optJSONArray("sids")
                val ids = buildList {
                    if (idsArr != null) for (j in 0 until idsArr.length()) idsArr.optString(j).takeIf(String::isNotBlank)?.let(::add)
                }
                out.add(
                    StoryHighlight(
                        id = obj.optString("id", UUID.randomUUID().toString()),
                        ownerUid = obj.optString("ow", uid),
                        title = obj.optString("ti", "Highlight"),
                        coverEmoji = obj.optString("em", "✨"),
                        coverBase64 = obj.optString("cb", "").takeIf { it.isNotBlank() },
                        storyIds = ids,
                        createdAtMs = obj.optLong("ca", 0L),
                        updatedAtMs = obj.optLong("ua", 0L)
                    )
                )
            }
            out.sortedByDescending { it.updatedAtMs }
        }.getOrDefault(emptyList())
    }

    private fun saveArchivedList(context: Context, uid: String, items: List<StoryItem>) {
        val arr = JSONArray()
        items.forEach { arr.put(encodeStoryArchiveItem(it)) }
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(archiveKey(uid), arr.toString())
            .apply()
        _version.value += 1L
    }

    private fun saveHighlightsList(context: Context, uid: String, items: List<StoryHighlight>) {
        val arr = JSONArray()
        items.forEach { hl ->
            arr.put(
                JSONObject().apply {
                    put("id", hl.id)
                    put("ow", hl.ownerUid)
                    put("ti", hl.title)
                    put("em", hl.coverEmoji)
                    if (!hl.coverBase64.isNullOrBlank()) put("cb", hl.coverBase64.take(120_000))
                    put("sids", JSONArray(hl.storyIds))
                    put("ca", hl.createdAtMs)
                    put("ua", hl.updatedAtMs)
                }
            )
        }
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(highlightsKey(uid), arr.toString())
            .apply()
        _version.value += 1L
    }

    private fun encodeStoryArchiveItem(s: StoryItem): JSONObject = JSONObject().apply {
        put("id", s.id)
        put("authorId", s.authorId)
        put("authorName", s.authorName)
        put("authorUniqueId", s.authorUniqueId)
        put("authorAvatarIndex", s.authorAvatarIndex)
        put("storyType", s.storyType)
        if (!s.imageBase64.isNullOrBlank() && s.imageBase64.length <= 160_000) put("imageBase64", s.imageBase64)
        put("caption", s.caption)
        put("bgStyleIndex", s.bgStyleIndex)
        put("overlayText", s.overlayText ?: "")
        put("overlayTextColor", s.overlayTextColor)
        put("overlayTextFont", s.overlayTextFont)
        put("overlayTextX", s.overlayTextX)
        put("overlayTextY", s.overlayTextY)
        put("overlayStickersJson", s.overlayStickersJson)
        put("drawStrokesJson", s.drawStrokesJson)
        put("saveToArchive", s.saveToArchive)
        put("createdAtMs", s.createdAtMs)
        put("expiresAtMs", s.expiresAtMs)
        put("likesCount", s.likes.size)
        put("viewsCount", s.viewerIds.size)
    }

    private fun decodeStoryArchiveItem(o: JSONObject): StoryItem? = runCatching {
        StoryItem(
            id = o.optString("id"),
            authorId = o.optString("authorId"),
            authorName = o.optString("authorName"),
            authorUniqueId = o.optString("authorUniqueId"),
            authorAvatarIndex = o.optLong("authorAvatarIndex", 0L),
            storyType = o.optString("storyType", "TEXT"),
            imageBase64 = o.optString("imageBase64").takeIf { it.isNotBlank() },
            caption = o.optString("caption"),
            bgStyleIndex = o.optLong("bgStyleIndex", 0L),
            overlayText = o.optString("overlayText").takeIf { it.isNotBlank() },
            overlayTextColor = o.optLong("overlayTextColor", 0xFFFFFFFFL),
            overlayTextFont = o.optString("overlayTextFont", "CLASSIC_SANS"),
            overlayTextX = o.optDouble("overlayTextX", 0.5),
            overlayTextY = o.optDouble("overlayTextY", 0.5),
            overlayStickersJson = o.optString("overlayStickersJson"),
            drawStrokesJson = o.optString("drawStrokesJson"),
            saveToArchive = o.optBoolean("saveToArchive", true),
            createdAtMs = o.optLong("createdAtMs", 0L),
            expiresAtMs = o.optLong("expiresAtMs", 0L)
        )
    }.getOrNull()

    private fun JSONObject.toMap(): Map<String, Any> {
        val map = LinkedHashMap<String, Any>()
        val iter = keys()
        while (iter.hasNext()) {
            val k = iter.next()
            map[k] = opt(k) ?: continue
        }
        return map
    }
}

// --- Per-User Interactive Sticker Responses Store (Poll / Quiz / Slider / Reveal / Countdown) ---

object StoryInteractionsStore {
    private const val PREFS_NAME = "merasukoon_story_interactions_v1"
    private val _version = MutableStateFlow(0L)
    val version: StateFlow<Long> = _version.asStateFlow()

    private fun key(storyId: String, stickerId: String, uid: String) =
        "${storyId}_${stickerId}_${uid.ifBlank { "guest" }}"

    fun getSelection(context: Context, storyId: String, stickerId: String, uid: String): String? =
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(key(storyId, stickerId, uid), null)

    fun saveSelection(
        context: Context,
        storyId: String,
        stickerId: String,
        uid: String,
        value: String,
        firestore: FirebaseFirestore? = null
    ) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(key(storyId, stickerId, uid), value)
            .apply()
        _version.value += 1L
        if (firestore != null && storyId.isNotBlank() && uid.isNotBlank()) {
            runCatching {
                firestore.collection("stories").document(storyId)
                    .collection("interactions").document("${stickerId}_$uid")
                    .set(
                        mapOf(
                            "stickerId" to stickerId,
                            "userId" to uid,
                            "value" to value,
                            "createdAtMs" to System.currentTimeMillis()
                        ),
                        SetOptions.merge()
                    )
            }
        }
    }
}
