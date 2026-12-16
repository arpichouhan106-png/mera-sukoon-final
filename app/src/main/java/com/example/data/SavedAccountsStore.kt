package com.example.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private const val ACCOUNTS_PREFS_NAME = "mera_sukoon_saved_accounts"
private const val KEY_SAVED_ACCOUNTS_JSON = "saved_accounts_json"
private const val KEY_SAVED_ACCOUNTS_LIST = "saved_accounts_list"
private const val KEY_REAUTH_MAP_JSON = "saved_accounts_reauth_map"
private const val KEY_ACTIVE_USER_ID = "active_user_id"
private const val KEY_ACTIVE_USERNAME = "active_username"
private const val KEY_ACTIVE_EMAIL = "active_email"
private const val KEY_LOGGED_OUT_EXPLICITLY = "logged_out_explicitly"
private const val KEY_REGISTRATION_PENDING = "registration_pending"
private const val KEY_SAVED_USERNAMES_SET = "saved_usernames_set"
private const val KEY_LAST_ACTIVE_USERNAME = "last_active_username"
private const val KEYSTORE_ALIAS = "mera_sukoon_switch_reauth_aes"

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

    fun saveReauthCredential(uid: String, email: String, password: String) {
        val cleanUid = uid.trim()
        val cleanEmail = email.trim().lowercase()
        if (password.isEmpty() || (cleanUid.isBlank() && cleanEmail.isBlank())) return
        val encrypted = encryptToken(password) ?: return
        val map = readReauthMap().toMutableMap()
        if (cleanUid.isNotBlank()) {
            map[cleanUid] = encrypted
        }
        if (cleanEmail.isNotBlank()) {
            map["email:$cleanEmail"] = encrypted
        }
        writeReauthMap(map)
        // Also refresh saved_accounts_list so inline reauthToken field is synced
        writeAccounts(readAccounts(), map)
    }

    fun getDecryptedReauthPassword(uid: String, email: String): String? {
        val map = readReauthMap()
        val cleanUid = uid.trim()
        val cleanEmail = email.trim().lowercase()
        val cipherText = (if (cleanUid.isNotBlank()) map[cleanUid] else null)
            ?: (if (cleanEmail.isNotBlank()) map["email:$cleanEmail"] else null)
            ?: return null
        return decryptToken(cipherText)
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
            editor.putString(KEY_ACTIVE_EMAIL, email.trim().lowercase())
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
            email = account.email.ifBlank { prev?.email.orEmpty() }.lowercase(),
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
                email = profile.email.ifBlank { prev?.email ?: fallbackEmail.trim() }.lowercase(),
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
        val target = readAccounts().firstOrNull { it.uid == uid }
        val updated = readAccounts().filterNot { it.uid == uid }
        val map = readReauthMap().toMutableMap()
        map.remove(uid)
        target?.email?.trim()?.lowercase()?.takeIf { it.isNotBlank() }?.let { em ->
            if (updated.none { it.email.equals(em, ignoreCase = true) }) {
                map.remove("email:$em")
            }
        }
        writeReauthMap(map)
        writeAccounts(updated, map)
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
        val raw = prefs.getString(KEY_SAVED_ACCOUNTS_LIST, null)
            ?: prefs.getString(KEY_SAVED_ACCOUNTS_JSON, null)
            ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            val list = ArrayList<SavedAccount>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val uid = obj.optString("uid")
                val isGuest = obj.optBoolean("isGuest", false)
                if (uid.isBlank() || isGuest || uid.startsWith("guest_")) continue
                val name = obj.optString("name").ifBlank { obj.optString("nickname", "Dost") }
                val username = obj.optString("username").ifBlank { obj.optString("uniqueId", "#SUK0000") }
                list.add(
                    SavedAccount(
                        uid = uid,
                        isGuest = false,
                        nickname = name,
                        uniqueId = username,
                        avatarIndex = obj.optLong("avatarIndex", 0L),
                        avatarBase64 = obj.optString("avatarBase64").ifBlank { null },
                        email = obj.optString("email", "").lowercase(),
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

    private fun writeAccounts(
        accounts: List<SavedAccount>,
        reauthMap: Map<String, String> = readReauthMap()
    ) {
        val arr = JSONArray()
        accounts.filter { !it.isGuest && !it.uid.startsWith("guest_") }.forEach { acc ->
            val token = reauthMap[acc.uid]
                ?: reauthMap["email:${acc.email.trim().lowercase()}"]
                ?: ""
            arr.put(
                JSONObject().apply {
                    put("uid", acc.uid)
                    put("isGuest", false)
                    put("name", acc.nickname)
                    put("nickname", acc.nickname)
                    put("username", acc.uniqueId)
                    put("uniqueId", acc.uniqueId)
                    put("avatarIndex", acc.avatarIndex)
                    put("avatarBase64", acc.avatarBase64 ?: "")
                    put("email", acc.email.trim().lowercase())
                    put("ownerUid", acc.ownerUid)
                    put("lastUsedAt", acc.lastUsedAt)
                    if (token.isNotBlank()) {
                        put("reauthToken", token)
                    }
                }
            )
        }
        val json = arr.toString()
        prefs.edit()
            .putString(KEY_SAVED_ACCOUNTS_LIST, json)
            .putString(KEY_SAVED_ACCOUNTS_JSON, json)
            .apply()
    }

    private fun readReauthMap(): Map<String, String> {
        val raw = prefs.getString(KEY_REAUTH_MAP_JSON, null) ?: return emptyMap()
        return try {
            val obj = JSONObject(raw)
            val result = mutableMapOf<String, String>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = obj.optString(k)
                if (k.isNotBlank() && v.isNotBlank()) {
                    result[k] = v
                }
            }
            result
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private fun writeReauthMap(map: Map<String, String>) {
        val obj = JSONObject()
        map.forEach { (k, v) ->
            obj.put(k, v)
        }
        prefs.edit().putString(KEY_REAUTH_MAP_JSON, obj.toString()).apply()
    }

    private fun getOrCreateAesKey(): SecretKey? {
        return try {
            val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            val existing = (keyStore.getEntry(KEYSTORE_ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey
            if (existing != null) return existing
            val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            val spec = KeyGenParameterSpec.Builder(
                KEYSTORE_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
            keyGenerator.init(spec)
            keyGenerator.generateKey()
        } catch (_: Exception) {
            null
        }
    }

    private fun encryptToken(plainText: String): String? {
        return try {
            val key = getOrCreateAesKey() ?: return null
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
            val encrypted = Base64.encodeToString(cipher.doFinal(plainText.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
            "$iv:$encrypted"
        } catch (_: Exception) {
            null
        }
    }

    private fun decryptToken(payload: String): String? {
        return try {
            val parts = payload.split(":")
            if (parts.size != 2) return null
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val encrypted = Base64.decode(parts[1], Base64.NO_WRAP)
            val key = getOrCreateAesKey() ?: return null
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            String(cipher.doFinal(encrypted), Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }
}
