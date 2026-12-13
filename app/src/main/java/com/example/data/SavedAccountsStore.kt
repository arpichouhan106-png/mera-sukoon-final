package com.example.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

private const val ACCOUNTS_PREFS_NAME = "mera_sukoon_saved_accounts"
private const val KEY_SAVED_ACCOUNTS_JSON = "saved_accounts_json"

class SavedAccountsStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(ACCOUNTS_PREFS_NAME, Context.MODE_PRIVATE)

    private val _savedAccounts = MutableStateFlow(readAccounts())
    val savedAccounts: StateFlow<List<SavedAccount>> = _savedAccounts.asStateFlow()

    fun getAccounts(): List<SavedAccount> = _savedAccounts.value

    fun upsertAccount(account: SavedAccount) {
        if (account.uid.isBlank()) return
        val current = readAccounts().filterNot { it.uid == account.uid }.toMutableList()
        current.add(0, account.copy(lastUsedAt = System.currentTimeMillis()))
        val trimmed = current.take(12)
        writeAccounts(trimmed)
        _savedAccounts.value = trimmed
    }

    fun removeAccount(uid: String) {
        val updated = readAccounts().filterNot { it.uid == uid }
        writeAccounts(updated)
        _savedAccounts.value = updated
    }

    private fun readAccounts(): List<SavedAccount> {
        val raw = prefs.getString(KEY_SAVED_ACCOUNTS_JSON, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            val list = ArrayList<SavedAccount>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val uid = obj.optString("uid")
                if (uid.isBlank()) continue
                list.add(
                    SavedAccount(
                        uid = uid,
                        isGuest = obj.optBoolean("isGuest", false),
                        nickname = obj.optString("nickname", "Dost"),
                        uniqueId = obj.optString("uniqueId", "#SUK0000"),
                        avatarIndex = obj.optLong("avatarIndex", 0L),
                        avatarBase64 = obj.optString("avatarBase64").ifBlank { null },
                        email = obj.optString("email", ""),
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
        accounts.forEach { acc ->
            arr.put(
                JSONObject().apply {
                    put("uid", acc.uid)
                    put("isGuest", acc.isGuest)
                    put("nickname", acc.nickname)
                    put("uniqueId", acc.uniqueId)
                    put("avatarIndex", acc.avatarIndex)
                    put("avatarBase64", acc.avatarBase64 ?: "")
                    put("email", acc.email)
                    put("lastUsedAt", acc.lastUsedAt)
                }
            )
        }
        prefs.edit().putString(KEY_SAVED_ACCOUNTS_JSON, arr.toString()).apply()
    }
}
