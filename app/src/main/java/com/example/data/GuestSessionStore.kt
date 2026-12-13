package com.example.data

import android.content.Context
import com.google.firebase.Timestamp
import org.json.JSONArray
import org.json.JSONObject
import java.util.Date
import java.util.UUID
import kotlin.random.Random

private const val PREFS_NAME = "mera_sukoon_guest_session"
private const val KEY_GUEST_ID = "guest_id"
private const val KEY_GUEST_UNIQUE_ID = "guest_unique_id"
private const val KEY_GUEST_NICKNAME = "guest_nickname"
private const val KEY_GUEST_AVATAR_INDEX = "guest_avatar_index"
private const val KEY_GUEST_AVATAR_BASE64 = "guest_avatar_base64"
private const val KEY_GUEST_PROFILE_COMPLETED = "guest_profile_completed"
private const val KEY_GUEST_CUSTOM_PROFILE = "guest_custom_profile"
private const val KEY_IS_GUEST_ACTIVE = "is_guest_active"
private const val KEY_PENDING_MIGRATION_GUEST_ID = "pending_migration_guest_id"
private const val KEY_MIGRATED_GUEST_IDS = "migrated_guest_ids"
private const val KEY_CACHED_HOST_MESSAGES = "cached_host_messages"
private const val KEY_GUEST_SNAPSHOTS = "guest_snapshots_json"
private const val KEY_GUEST_VIP_UNTIL_MS = "guest_vip_until_ms"
private const val KEY_GUEST_POST_DATE = "guest_post_date"
private const val KEY_GUEST_POST_COUNT = "guest_post_count"
private const val KEY_GUEST_EXTRA_POST_BONUS = "guest_extra_post_bonus"

class GuestSessionStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getOrCreateGuestId(): String {
        val existing = prefs.getString(KEY_GUEST_ID, null)
        if (!existing.isNullOrBlank() && existing.startsWith("guest_")) {
            return existing
        }
        val created = "guest_" + UUID.randomUUID().toString().replace("-", "")
        prefs.edit().putString(KEY_GUEST_ID, created).apply()
        saveCurrentSnapshot()
        return created
    }

    fun getOrCreateUniqueId(): String {
        val existing = prefs.getString(KEY_GUEST_UNIQUE_ID, null)
        if (!existing.isNullOrBlank()) return existing
        val created = "#SUK${Random.nextInt(1000, 9999)}"
        prefs.edit().putString(KEY_GUEST_UNIQUE_ID, created).apply()
        saveCurrentSnapshot()
        return created
    }

    fun getOrCreateNickname(): String {
        val existing = prefs.getString(KEY_GUEST_NICKNAME, null)
        if (!existing.isNullOrBlank()) return existing
        val created = "Dost_${Random.nextInt(100, 999)}"
        prefs.edit().putString(KEY_GUEST_NICKNAME, created).apply()
        saveCurrentSnapshot()
        return created
    }

    fun getAvatarIndex(): Long = prefs.getLong(KEY_GUEST_AVATAR_INDEX, 0L)

    fun getAvatarBase64(): String? = prefs.getString(KEY_GUEST_AVATAR_BASE64, null)

    fun isGuestActive(): Boolean = prefs.getBoolean(KEY_IS_GUEST_ACTIVE, false)

    fun setGuestActive(active: Boolean) {
        val gid = getOrCreateGuestId()
        prefs.edit().apply {
            putBoolean(KEY_IS_GUEST_ACTIVE, active)
            if (active && getPendingMigrationGuestId().isNullOrBlank()) {
                putString(KEY_PENDING_MIGRATION_GUEST_ID, gid)
            }
        }.apply()
    }

    fun isProfileCompleted(): Boolean = prefs.getBoolean(KEY_GUEST_PROFILE_COMPLETED, false)

    fun setProfileCompleted(completed: Boolean) {
        prefs.edit().putBoolean(KEY_GUEST_PROFILE_COMPLETED, completed).apply()
        saveCurrentSnapshot()
    }

    fun hasCustomProfile(): Boolean = prefs.getBoolean(KEY_GUEST_CUSTOM_PROFILE, false)

    fun getVipFrameUntilMs(): Long = prefs.getLong(KEY_GUEST_VIP_UNTIL_MS, 0L)

    fun setVipFrameUntilMs(untilMs: Long) {
        prefs.edit().putLong(KEY_GUEST_VIP_UNTIL_MS, untilMs).apply()
        saveCurrentSnapshot()
    }

    fun getDailyStoryPostDate(): String = prefs.getString(KEY_GUEST_POST_DATE, "") ?: ""

    fun getDailyPostCount(): Long = prefs.getLong(KEY_GUEST_POST_COUNT, 0L)

    fun getExtraPostBonus(): Long = prefs.getLong(KEY_GUEST_EXTRA_POST_BONUS, 0L)

    fun saveDailyPostQuota(date: String, count: Long, bonus: Long) {
        prefs.edit().apply {
            putString(KEY_GUEST_POST_DATE, date)
            putLong(KEY_GUEST_POST_COUNT, count)
            putLong(KEY_GUEST_EXTRA_POST_BONUS, bonus)
        }.apply()
        saveCurrentSnapshot()
    }

    fun loadGuestPublicProfile(): UserPublicProfile {
        val gid = getOrCreateGuestId()
        return UserPublicProfile(
            id = gid,
            userId = gid,
            nickname = getOrCreateNickname(),
            uniqueId = getOrCreateUniqueId(),
            avatarIndex = getAvatarIndex(),
            avatarBase64 = getAvatarBase64(),
            online = true,
            vipFrameUntilMs = getVipFrameUntilMs(),
            lastSeenAt = Timestamp.now(),
            createdAt = Timestamp.now(),
            updatedAt = Timestamp.now()
        )
    }

    fun saveGuestProfile(
        nickname: String,
        avatarIndex: Long,
        avatarBase64: String?,
        removeCustomPhoto: Boolean,
        markCustom: Boolean = true,
        uniqueId: String? = null
    ) {
        prefs.edit().apply {
            putString(KEY_GUEST_NICKNAME, nickname)
            if (!uniqueId.isNullOrBlank()) {
                putString(KEY_GUEST_UNIQUE_ID, uniqueId)
            }
            putLong(KEY_GUEST_AVATAR_INDEX, avatarIndex)
            if (removeCustomPhoto) {
                remove(KEY_GUEST_AVATAR_BASE64)
            } else if (!avatarBase64.isNullOrBlank()) {
                putString(KEY_GUEST_AVATAR_BASE64, avatarBase64)
            }
            putBoolean(KEY_GUEST_PROFILE_COMPLETED, true)
            if (markCustom) {
                putBoolean(KEY_GUEST_CUSTOM_PROFILE, true)
            }
        }.apply()
        saveCurrentSnapshot()
    }

    fun createNewGuestSession(): String {
        saveCurrentSnapshot()
        val newGuestId = "guest_" + UUID.randomUUID().toString().replace("-", "")
        val newUniqueId = "#SUK${Random.nextInt(1000, 9999)}"
        val newNickname = "Dost_${Random.nextInt(100, 999)}"
        prefs.edit().apply {
            putString(KEY_GUEST_ID, newGuestId)
            putString(KEY_GUEST_UNIQUE_ID, newUniqueId)
            putString(KEY_GUEST_NICKNAME, newNickname)
            putLong(KEY_GUEST_AVATAR_INDEX, 0L)
            remove(KEY_GUEST_AVATAR_BASE64)
            putLong(KEY_GUEST_VIP_UNTIL_MS, 0L)
            remove(KEY_GUEST_POST_DATE)
            putLong(KEY_GUEST_POST_COUNT, 0L)
            putLong(KEY_GUEST_EXTRA_POST_BONUS, 0L)
            putBoolean(KEY_GUEST_PROFILE_COMPLETED, false)
            putBoolean(KEY_GUEST_CUSTOM_PROFILE, false)
            putBoolean(KEY_IS_GUEST_ACTIVE, true)
            putString(KEY_PENDING_MIGRATION_GUEST_ID, newGuestId)
            remove(KEY_CACHED_HOST_MESSAGES)
        }.apply()
        saveCurrentSnapshot()
        return newGuestId
    }

    fun switchToGuestId(targetGuestId: String): Boolean {
        if (!targetGuestId.startsWith("guest_")) return false
        saveCurrentSnapshot()
        val snapshots = readSnapshotsJson()
        val obj = snapshots.optJSONObject(targetGuestId)
        if (obj == null) {
            prefs.edit().apply {
                putString(KEY_GUEST_ID, targetGuestId)
                putString(KEY_GUEST_UNIQUE_ID, "#SUK${Random.nextInt(1000, 9999)}")
                putString(KEY_GUEST_NICKNAME, "Dost_${Random.nextInt(100, 999)}")
                putLong(KEY_GUEST_AVATAR_INDEX, 0L)
                remove(KEY_GUEST_AVATAR_BASE64)
                putLong(KEY_GUEST_VIP_UNTIL_MS, 0L)
                remove(KEY_GUEST_POST_DATE)
                putLong(KEY_GUEST_POST_COUNT, 0L)
                putLong(KEY_GUEST_EXTRA_POST_BONUS, 0L)
                putBoolean(KEY_GUEST_PROFILE_COMPLETED, true)
                putBoolean(KEY_GUEST_CUSTOM_PROFILE, false)
                putBoolean(KEY_IS_GUEST_ACTIVE, true)
                putString(KEY_PENDING_MIGRATION_GUEST_ID, targetGuestId)
                remove(KEY_CACHED_HOST_MESSAGES)
            }.apply()
            saveCurrentSnapshot()
            return true
        }
        prefs.edit().apply {
            putString(KEY_GUEST_ID, targetGuestId)
            putString(KEY_GUEST_UNIQUE_ID, obj.optString("uniqueId", "#SUK${Random.nextInt(1000, 9999)}"))
            putString(KEY_GUEST_NICKNAME, obj.optString("nickname", "Dost_${Random.nextInt(100, 999)}"))
            putLong(KEY_GUEST_AVATAR_INDEX, obj.optLong("avatarIndex", 0L))
            val b64 = obj.optString("avatarBase64")
            if (b64.isNotBlank()) putString(KEY_GUEST_AVATAR_BASE64, b64) else remove(KEY_GUEST_AVATAR_BASE64)
            putLong(KEY_GUEST_VIP_UNTIL_MS, obj.optLong("vipFrameUntilMs", 0L))
            putString(KEY_GUEST_POST_DATE, obj.optString("dailyStoryPostDate", ""))
            putLong(KEY_GUEST_POST_COUNT, obj.optLong("dailyPostCount", 0L))
            putLong(KEY_GUEST_EXTRA_POST_BONUS, obj.optLong("extraPostBonus", 0L))
            putBoolean(KEY_GUEST_PROFILE_COMPLETED, obj.optBoolean("profileCompleted", true))
            putBoolean(KEY_GUEST_CUSTOM_PROFILE, obj.optBoolean("customProfile", false))
            putBoolean(KEY_IS_GUEST_ACTIVE, true)
            putString(KEY_PENDING_MIGRATION_GUEST_ID, targetGuestId)
            val msgs = obj.optString("cachedHostMessages")
            if (msgs.isNotBlank()) putString(KEY_CACHED_HOST_MESSAGES, msgs) else remove(KEY_CACHED_HOST_MESSAGES)
        }.apply()
        return true
    }

    fun removeGuestSnapshot(targetGuestId: String) {
        val snapshots = readSnapshotsJson()
        if (snapshots.has(targetGuestId)) {
            snapshots.remove(targetGuestId)
            prefs.edit().putString(KEY_GUEST_SNAPSHOTS, snapshots.toString()).apply()
        }
        if (prefs.getString(KEY_GUEST_ID, null) == targetGuestId) {
            prefs.edit().apply {
                remove(KEY_GUEST_ID)
                remove(KEY_GUEST_UNIQUE_ID)
                remove(KEY_GUEST_NICKNAME)
                remove(KEY_GUEST_AVATAR_INDEX)
                remove(KEY_GUEST_AVATAR_BASE64)
                remove(KEY_GUEST_VIP_UNTIL_MS)
                remove(KEY_GUEST_POST_DATE)
                remove(KEY_GUEST_POST_COUNT)
                remove(KEY_GUEST_EXTRA_POST_BONUS)
                remove(KEY_GUEST_PROFILE_COMPLETED)
                remove(KEY_GUEST_CUSTOM_PROFILE)
                remove(KEY_CACHED_HOST_MESSAGES)
                remove(KEY_PENDING_MIGRATION_GUEST_ID)
                putBoolean(KEY_IS_GUEST_ACTIVE, false)
            }.apply()
        }
    }

    private fun readSnapshotsJson(): JSONObject {
        val raw = prefs.getString(KEY_GUEST_SNAPSHOTS, null) ?: return JSONObject()
        return runCatching { JSONObject(raw) }.getOrElse { JSONObject() }
    }

    private fun saveCurrentSnapshot() {
        val gid = prefs.getString(KEY_GUEST_ID, null) ?: return
        if (!gid.startsWith("guest_")) return
        val snapshots = readSnapshotsJson()
        val entry = JSONObject().apply {
            put("guestId", gid)
            put("uniqueId", prefs.getString(KEY_GUEST_UNIQUE_ID, "") ?: "")
            put("nickname", prefs.getString(KEY_GUEST_NICKNAME, "") ?: "")
            put("avatarIndex", prefs.getLong(KEY_GUEST_AVATAR_INDEX, 0L))
            put("avatarBase64", prefs.getString(KEY_GUEST_AVATAR_BASE64, "") ?: "")
            put("vipFrameUntilMs", prefs.getLong(KEY_GUEST_VIP_UNTIL_MS, 0L))
            put("dailyStoryPostDate", prefs.getString(KEY_GUEST_POST_DATE, "") ?: "")
            put("dailyPostCount", prefs.getLong(KEY_GUEST_POST_COUNT, 0L))
            put("extraPostBonus", prefs.getLong(KEY_GUEST_EXTRA_POST_BONUS, 0L))
            put("profileCompleted", prefs.getBoolean(KEY_GUEST_PROFILE_COMPLETED, false))
            put("customProfile", prefs.getBoolean(KEY_GUEST_CUSTOM_PROFILE, false))
            put("cachedHostMessages", prefs.getString(KEY_CACHED_HOST_MESSAGES, "") ?: "")
        }
        snapshots.put(gid, entry)
        prefs.edit().putString(KEY_GUEST_SNAPSHOTS, snapshots.toString()).apply()
    }

    fun markPendingMigration() {
        val gid = getOrCreateGuestId()
        prefs.edit().putString(KEY_PENDING_MIGRATION_GUEST_ID, gid).apply()
    }

    fun getPendingMigrationGuestId(): String? =
        prefs.getString(KEY_PENDING_MIGRATION_GUEST_ID, null)?.takeIf { it.isNotBlank() }

    fun markMigrationCompleted(guestId: String) {
        val existingSet = getMigratedGuestIds().toMutableSet()
        existingSet.add(guestId)
        prefs.edit().apply {
            remove(KEY_PENDING_MIGRATION_GUEST_ID)
            remove(KEY_CACHED_HOST_MESSAGES)
            putBoolean(KEY_IS_GUEST_ACTIVE, false)
            putStringSet(KEY_MIGRATED_GUEST_IDS, existingSet)
        }.apply()
    }

    fun getMigratedGuestIds(): Set<String> =
        prefs.getStringSet(KEY_MIGRATED_GUEST_IDS, emptySet()).orEmpty()

    fun saveCachedHostMessages(messages: List<HostChatMessage>) {
        val arr = JSONArray()
        messages.takeLast(120).forEach { msg ->
            arr.put(
                JSONObject().apply {
                    put("id", msg.id)
                    put("userId", msg.userId)
                    put("senderId", msg.senderId)
                    put("senderName", msg.senderName)
                    put("senderRole", msg.senderRole)
                    put("style", msg.style ?: "")
                    put("text", msg.text)
                    put("audioBase64", msg.audioBase64 ?: "")
                    put("durationSec", msg.durationSec)
                    put("createdAtMs", msg.createdAt?.toDate()?.time ?: System.currentTimeMillis())
                }
            )
        }
        prefs.edit().putString(KEY_CACHED_HOST_MESSAGES, arr.toString()).apply()
        saveCurrentSnapshot()
    }

    fun loadCachedHostMessages(): List<HostChatMessage> {
        val raw = prefs.getString(KEY_CACHED_HOST_MESSAGES, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            val list = ArrayList<HostChatMessage>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val ms = obj.optLong("createdAtMs", System.currentTimeMillis())
                list.add(
                    HostChatMessage(
                        id = obj.optString("id"),
                        userId = obj.optString("userId"),
                        senderId = obj.optString("senderId"),
                        senderName = obj.optString("senderName"),
                        senderRole = obj.optString("senderRole", "USER"),
                        style = obj.optString("style").ifBlank { null },
                        text = obj.optString("text"),
                        audioBase64 = obj.optString("audioBase64").ifBlank { null },
                        durationSec = obj.optLong("durationSec", 0L),
                        createdAt = Timestamp(Date(ms))
                    )
                )
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun clearAllGuestData() {
        val currentId = prefs.getString(KEY_GUEST_ID, null)
        if (!currentId.isNullOrBlank()) {
            removeGuestSnapshot(currentId)
        } else {
            prefs.edit().apply {
                remove(KEY_GUEST_UNIQUE_ID)
                remove(KEY_GUEST_NICKNAME)
                remove(KEY_GUEST_AVATAR_INDEX)
                remove(KEY_GUEST_AVATAR_BASE64)
                remove(KEY_GUEST_VIP_UNTIL_MS)
                remove(KEY_GUEST_POST_DATE)
                remove(KEY_GUEST_POST_COUNT)
                remove(KEY_GUEST_EXTRA_POST_BONUS)
                remove(KEY_GUEST_PROFILE_COMPLETED)
                remove(KEY_GUEST_CUSTOM_PROFILE)
                remove(KEY_CACHED_HOST_MESSAGES)
                remove(KEY_PENDING_MIGRATION_GUEST_ID)
                putBoolean(KEY_IS_GUEST_ACTIVE, false)
            }.apply()
        }
    }
}
