package com.example.data

import android.content.Context
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

/**
 * Lightweight, privacy-safe preview cache for Connected Friends (`My Chats`).
 * Stores ONLY app-saved `@username`, compressed DP, online state, and VIP badge fields.
 * Never stores or returns Google/Firebase Auth displayName or Gmail names.
 */
data class CachedFriendPreview(
    val uid: String,
    val username: String = "",
    val avatarIndex: Long = 0L,
    val avatarBase64: String? = null,
    val isFoundingVip: Boolean = false,
    val vipNumber: Long = 0L,
    val isSundayVipWinner: Boolean = false,
    val vipFrameUntilMs: Long = 0L,
    val showOnlineStatus: Boolean = false,
    val isCurrentlyOnline: Boolean = false,
    val hideIdInSukoon: Boolean = false,
    val updatedAtMs: Long = 0L
) {
    fun toUserPublicProfile(): UserPublicProfile {
        val handle = formatFriendUsernameHandle(username)
        return UserPublicProfile(
            id = uid,
            userId = uid,
            username = handle.removePrefix("@"),
            uniqueId = handle,
            avatarIndex = avatarIndex,
            avatarBase64 = avatarBase64,
            isFoundingVip = isFoundingVip,
            vipNumber = vipNumber,
            isSundayVipWinner = isSundayVipWinner,
            vipFrameUntilMs = vipFrameUntilMs,
            showOnlineStatus = showOnlineStatus,
            isCurrentlyOnline = isCurrentlyOnline,
            hideIdInSukoon = hideIdInSukoon
        )
    }
}

/**
 * Normalizes an app-saved username/handle strictly with a leading `@`.
 * Rejects blank strings and non-username auto codes (like `#SUK0000`) so unrelated labels never flash.
 */
fun formatFriendUsernameHandle(raw: String?): String {
    val trimmed = raw?.trim().orEmpty()
    if (trimmed.isBlank()) return ""
    if (trimmed == ANONYMOUS_SESSION_HANDLE) return ANONYMOUS_SESSION_HANDLE
    if (trimmed.startsWith("#")) return ""
    val stripped = trimmed.removePrefix("@").trim()
    if (stripped.isBlank() || stripped.contains(" ")) return ""
    return "@$stripped"
}

/**
 * Extracts strictly the app-saved `@username` from a [UserPublicProfile].
 * Never falls back to `nickname`, `name`, `email`, or Google Auth `displayName`.
 */
fun UserPublicProfile.strictUsernameHandle(): String {
    val fromUsername = formatFriendUsernameHandle(username)
    if (fromUsername.isNotBlank()) return fromUsername
    return formatFriendUsernameHandle(uniqueId)
}

object FriendProfileCache {
    private const val PREFS_NAME = "merasukoon_friend_preview_cache"
    private const val MAX_PERSISTED_DP_BASE64_LEN = 120_000
    private val memoryCache = ConcurrentHashMap<String, CachedFriendPreview>()
    private val loadLock = Any()

    @Volatile
    private var loadedFromPrefs = false

    fun ensureLoaded(context: Context) {
        if (loadedFromPrefs) return
        synchronized(loadLock) {
            if (loadedFromPrefs) return
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.all.forEach { (uid, value) ->
                val rawJson = value as? String ?: return@forEach
                val parsed = parseEntry(uid, rawJson) ?: return@forEach
                memoryCache[uid] = parsed
            }
            loadedFromPrefs = true
        }
    }

    fun get(context: Context, uid: String): CachedFriendPreview? {
        if (uid.isBlank()) return null
        ensureLoaded(context)
        return memoryCache[uid]
    }

    fun getAllProfiles(context: Context): Map<String, UserPublicProfile> {
        ensureLoaded(context)
        if (memoryCache.isEmpty()) return emptyMap()
        val out = HashMap<String, UserPublicProfile>(memoryCache.size)
        memoryCache.forEach { (uid, entry) ->
            out[uid] = entry.toUserPublicProfile()
        }
        return out
    }

    fun putFromProfile(context: Context, uid: String, profile: UserPublicProfile) {
        if (uid.isBlank()) return
        ensureLoaded(context)
        val existing = memoryCache[uid]
        val resolvedHandle = profile.strictUsernameHandle()
            .ifBlank { existing?.username.orEmpty() }
        val resolvedDp = profile.avatarBase64?.takeIf { it.isNotBlank() }
        val entry = CachedFriendPreview(
            uid = uid,
            username = resolvedHandle.removePrefix("@"),
            avatarIndex = profile.avatarIndex,
            avatarBase64 = resolvedDp,
            isFoundingVip = profile.isFoundingVip,
            vipNumber = profile.vipNumber,
            isSundayVipWinner = profile.isSundayVipWinner,
            vipFrameUntilMs = profile.vipFrameUntilMs,
            showOnlineStatus = profile.showOnlineStatus,
            isCurrentlyOnline = profile.isCurrentlyOnline,
            hideIdInSukoon = profile.hideIdInSukoon,
            updatedAtMs = System.currentTimeMillis()
        )
        memoryCache[uid] = entry

        val persistedDp = resolvedDp?.takeIf { it.length <= MAX_PERSISTED_DP_BASE64_LEN }
        val json = JSONObject().apply {
            put("u", entry.username)
            put("ai", entry.avatarIndex)
            if (persistedDp != null) put("dp", persistedDp)
            put("fv", entry.isFoundingVip)
            put("vn", entry.vipNumber)
            put("sv", entry.isSundayVipWinner)
            put("vu", entry.vipFrameUntilMs)
            put("so", entry.showOnlineStatus)
            put("on", entry.isCurrentlyOnline)
            put("hi", entry.hideIdInSukoon)
            put("ts", entry.updatedAtMs)
        }.toString()

        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(uid, json)
            .apply()
    }

    fun clear(context: Context) {
        memoryCache.clear()
        loadedFromPrefs = true
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .apply()
    }

    private fun parseEntry(uid: String, rawJson: String): CachedFriendPreview? = runCatching {
        val obj = JSONObject(rawJson)
        CachedFriendPreview(
            uid = uid,
            username = obj.optString("u", ""),
            avatarIndex = obj.optLong("ai", 0L),
            avatarBase64 = obj.optString("dp", "").takeIf { it.isNotBlank() },
            isFoundingVip = obj.optBoolean("fv", false),
            vipNumber = obj.optLong("vn", 0L),
            isSundayVipWinner = obj.optBoolean("sv", false),
            vipFrameUntilMs = obj.optLong("vu", 0L),
            showOnlineStatus = obj.optBoolean("so", false),
            isCurrentlyOnline = obj.optBoolean("on", false),
            hideIdInSukoon = obj.optBoolean("hi", false),
            updatedAtMs = obj.optLong("ts", 0L)
        )
    }.getOrNull()
}
