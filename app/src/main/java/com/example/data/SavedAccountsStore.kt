package com.example.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

private const val ACCOUNTS_PREFS_NAME = "mera_sukoon_saved_accounts"
private const val KEY_SAVED_ACCOUNTS_JSON = "saved_accounts_json"
private const val KEY_ACTIVE_USER_ID = "active_user_id"
private const val KEY_ACTIVE_USERNAME = "active_username"
private const val KEY_ACTIVE_EMAIL = "active_email"
private const val KEY_LOGGED_OUT_EXPLICITLY = "logged_out_explicitly"
private const val KEY_REGISTRATION_PENDING = "registration_pending"
private const val KEY_SAVED_USERNAMES_SET = "saved_usernames_set"
private const val KEY_LAST_ACTIVE_USERNAME = "last_active_username"

class SavedAccountsStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(ACCOUNTS_PREFS_NAME, Context.MODE_PRIVATE)

    private val _savedAccounts = MutableStateFlow(readAccounts())
    val savedAccounts: StateFlow<List<SavedAccount>> = _savedAccounts.asStateFlow()

    private val _activeUserId = MutableStateFlow(prefs.getString(KEY_ACTIVE_USER_ID, "").orEmpty())
    val activeUserId: StateFlow<String> = _activeUserId.asStateFlow()

    private val _loggedOutExplicitly = MutableStateFlow(prefs.getBoolean(KEY_LOGGED_OUT_EXPLICITLY, false))
    val loggedOutExplicitly: StateFlow<Boolean> = _loggedOutExplicitly.asStateFlow()

    fun getAccounts(): List<SavedAccount> = _savedAccounts.value

    fun getActiveUserId(): String = prefs.getString(KEY_ACTIVE_USER_ID, "").orEmpty()

    fun getActiveUsername(): String = prefs.getString(KEY_ACTIVE_USERNAME, "").orEmpty()

    fun getActiveEmail(): String = prefs.getString(KEY_ACTIVE_EMAIL, "").orEmpty()

    fun isLoggedOutExplicitly(): Boolean = prefs.getBoolean(KEY_LOGGED_OUT_EXPLICITLY, false)

    fun isRegistrationPending(): Boolean = prefs.getBoolean(KEY_REGISTRATION_PENDING, false)

    fun setRegistrationPending(pending: Boolean) {
        prefs.edit().putBoolean(KEY_REGISTRATION_PENDING, pending).apply()
    }

    fun recordActiveUsername(rawUsername: String) {
        val clean = rawUsername.trim()
        if (clean.isBlank()) return
        val formatted = if (clean.startsWith("@")) clean else "@$clean"
        val existing = prefs.getStringSet(KEY_SAVED_USERNAMES_SET, emptySet())?.toMutableSet() ?: mutableSetOf()
        existing.add(formatted)
        prefs.edit()
            .putStringSet(KEY_SAVED_USERNAMES_SET, existing)
            .putString(KEY_LAST_ACTIVE_USERNAME, formatted)
            .apply()
    }

    fun getLastActiveUsername(): String {
        val last = prefs.getString(KEY_LAST_ACTIVE_USERNAME, "").orEmpty()
        if (last.isNotBlank()) return last
        val activeU = prefs.getString(KEY_ACTIVE_USERNAME, "").orEmpty()
        if (activeU.isNotBlank()) {
            return if (activeU.startsWith("@")) activeU else "@$activeU"
        }
        val set = prefs.getStringSet(KEY_SAVED_USERNAMES_SET, emptySet()) ?: emptySet()
        return set.firstOrNull().orEmpty()
    }

    fun getSavedUsernames(): List<String> {
        val set = prefs.getStringSet(KEY_SAVED_USERNAMES_SET, emptySet())?.toMutableSet() ?: mutableSetOf()
        val last = getLastActiveUsername()
        if (last.isNotBlank()) {
            set.add(last)
        }
        readAccounts().forEach { acc ->
            val u = acc.uniqueId.trim()
            if (u.isNotBlank() && (u.startsWith("@") || !u.startsWith("#"))) {
                val formatted = if (u.startsWith("@")) u else "@$u"
                set.add(formatted)
            }
        }
        return set.toList().sortedWith(
            compareByDescending<String> { it.equals(last, ignoreCase = true) }
                .thenBy { it.lowercase() }
        )
    }

    fun saveActiveSession(
        userId: String,
        username: String = "",
        email: String = ""
    ) {
        if (userId.isBlank()) return
        val editor = prefs.edit()
            .putString(KEY_ACTIVE_USER_ID, userId)
            .putBoolean(KEY_LOGGED_OUT_EXPLICITLY, false)
            .putBoolean(KEY_REGISTRATION_PENDING, false)
        if (username.isNotBlank()) {
            val formatted = if (username.startsWith("@")) username else "@$username"
            editor.putString(KEY_ACTIVE_USERNAME, formatted)
            editor.putString(KEY_LAST_ACTIVE_USERNAME, formatted)
            val currentSet = prefs.getStringSet(KEY_SAVED_USERNAMES_SET, emptySet())?.toMutableSet() ?: mutableSetOf()
            currentSet.add(formatted)
            editor.putStringSet(KEY_SAVED_USERNAMES_SET, currentSet)
        }
        if (email.isNotBlank()) {
            editor.putString(KEY_ACTIVE_EMAIL, email.trim())
        }
        editor.apply()
        _activeUserId.value = userId
        _loggedOutExplicitly.value = false
    }

    fun clearExplicitLogoutFlag() {
        prefs.edit().putBoolean(KEY_LOGGED_OUT_EXPLICITLY, false).apply()
        _loggedOutExplicitly.value = false
    }

    fun markExplicitLogout() {
        prefs.edit()
            .remove(KEY_ACTIVE_USER_ID)
            .remove(KEY_ACTIVE_USERNAME)
            .remove(KEY_ACTIVE_EMAIL)
            .putBoolean(KEY_LOGGED_OUT_EXPLICITLY, true)
            .putBoolean(KEY_REGISTRATION_PENDING, false)
            .apply()
        _activeUserId.value = ""
        _loggedOutExplicitly.value = true
    }

    fun upsertAccount(account: SavedAccount) {
        if (account.uid.isBlank() || account.isGuest) return
        val existing = readAccounts()
        val prev = existing.firstOrNull { it.uid == account.uid }
        val merged = account.copy(
            isGuest = false,
            ownerUid = account.ownerUid.ifBlank { prev?.ownerUid.orEmpty() },
            email = account.email.ifBlank { prev?.email.orEmpty() },
            avatarBase64 = account.avatarBase64 ?: prev?.avatarBase64,
            lastUsedAt = System.currentTimeMillis()
        )
        val current = existing.filterNot { it.uid == account.uid }.toMutableList()
        current.add(0, merged)
        val trimmed = current.take(20)
        writeAccounts(trimmed)
        _savedAccounts.value = trimmed
    }

    fun mergeRemoteAccounts(
        remoteProfiles: List<UserPublicProfile>,
        fallbackEmail: String = "",
        fallbackOwnerUid: String = ""
    ): List<SavedAccount> {
        val current = readAccounts().associateBy { it.uid }.toMutableMap()
        val now = System.currentTimeMillis()
        remoteProfiles.forEachIndexed { idx, profile ->
            val uid = profile.userId.ifBlank { profile.id }
            if (uid.isBlank()) return@forEachIndexed
            val prev = current[uid]
            current[uid] = SavedAccount(
                uid = uid,
                isGuest = false,
                nickname = profile.nickname.ifBlank { prev?.nickname ?: "Dost" },
                uniqueId = profile.uniqueId.ifBlank { prev?.uniqueId ?: "@user" },
                avatarIndex = profile.avatarIndex,
                avatarBase64 = profile.avatarBase64 ?: prev?.avatarBase64,
                email = profile.email.ifBlank { prev?.email ?: fallbackEmail.trim() },
                ownerUid = profile.ownerUid.ifBlank { prev?.ownerUid ?: fallbackOwnerUid },
                lastUsedAt = prev?.lastUsedAt ?: (now - idx)
            )
        }
        val mergedList = current.values.sortedByDescending { it.lastUsedAt }.take(20)
        writeAccounts(mergedList)
        _savedAccounts.value = mergedList
        return mergedList
    }

    fun removeAccount(uid: String) {
        val updated = readAccounts().filterNot { it.uid == uid }
        writeAccounts(updated)
        _savedAccounts.value = updated
        if (getActiveUserId() == uid) {
            prefs.edit()
                .remove(KEY_ACTIVE_USER_ID)
                .remove(KEY_ACTIVE_USERNAME)
                .apply()
            _activeUserId.value = ""
        }
    }

    private fun readAccounts(): List<SavedAccount> {
        val raw = prefs.getString(KEY_SAVED_ACCOUNTS_JSON, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            val list = ArrayList<SavedAccount>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val uid = obj.optString("uid")
                val isGuest = obj.optBoolean("isGuest", false)
                if (uid.isBlank() || isGuest || uid.startsWith("guest_")) continue
                list.add(
                    SavedAccount(
                        uid = uid,
                        isGuest = false,
                        nickname = obj.optString("nickname", "Dost"),
                        uniqueId = obj.optString("uniqueId", "#SUK0000"),
                        avatarIndex = obj.optLong("avatarIndex", 0L),
                        avatarBase64 = obj.optString("avatarBase64").ifBlank { null },
                        email = obj.optString("email", ""),
                        ownerUid = obj.optString("ownerUid", ""),
                        lastUsedAt = obj.optLong("lastUsedAt", 0L)
                    )
                )
            }
            list.sortedByDescending { it.lastUsedAt }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun writeAccounts(accounts: List<SavedAccount>) {
        val arr = JSONArray()
        accounts.filter { !it.isGuest && !it.uid.startsWith("guest_") }.forEach { acc ->
            arr.put(
                JSONObject().apply {
                    put("uid", acc.uid)
                    put("isGuest", false)
                    put("nickname", acc.nickname)
                    put("uniqueId", acc.uniqueId)
                    put("avatarIndex", acc.avatarIndex)
                    put("avatarBase64", acc.avatarBase64 ?: "")
                    put("email", acc.email)
                    put("ownerUid", acc.ownerUid)
                    put("lastUsedAt", acc.lastUsedAt)
                }
            )
        }
        prefs.edit().putString(KEY_SAVED_ACCOUNTS_JSON, arr.toString()).apply()
    }
}
