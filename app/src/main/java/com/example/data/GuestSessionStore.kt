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

class GuestSessionStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getOrCreateGuestId(): String {
        val existing = prefs.getString(KEY_GUEST_ID, null)
        if (!existing.isNullOrBlank() && existing.startsWith("guest_")) {
            return existing
        }
        val created = "guest_" + UUID.randomUUID().toString().replace("-", "")
        prefs.edit().putString(KEY_GUEST_ID, created).apply()
        return created
    }

    fun getOrCreateUniqueId(): String {
        val existing = prefs.getString(KEY_GUEST_UNIQUE_ID, null)
        if (!existing.isNullOrBlank()) return existing
        val created = "#SUK${Random.nextInt(1000, 9999)}"
        prefs.edit().putString(KEY_GUEST_UNIQUE_ID, created).apply()
        return created
    }

    fun getOrCreateNickname(): String {
        val existing = prefs.getString(KEY_GUEST_NICKNAME, null)
        if (!existing.isNullOrBlank()) return existing
        val created = "Dost_${Random.nextInt(100, 999)}"
        prefs.edit().putString(KEY_GUEST_NICKNAME, created).apply()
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
    }

    fun hasCustomProfile(): Boolean = prefs.getBoolean(KEY_GUEST_CUSTOM_PROFILE, false)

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
                    put("createdAtMs", msg.createdAt?.toDate()?.time ?: System.currentTimeMillis())
                }
            )
        }
        prefs.edit().putString(KEY_CACHED_HOST_MESSAGES, arr.toString()).apply()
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
        prefs.edit().clear().apply()
    }
}
