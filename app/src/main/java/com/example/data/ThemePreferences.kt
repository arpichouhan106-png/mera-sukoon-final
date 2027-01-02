package com.example.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val THEME_PREFS_NAME = "mera_sukoon_settings_prefs"
private const val DEVICE_PREFS_NAME = "mera_sukoon_device_prefs"
private const val KEY_HAS_SELECTED_LANGUAGE = "hasSelectedLanguage"
private const val KEY_SELECTED_LANGUAGE = "selectedLanguage"
private const val KEY_HAS_PROMPTED_NOTIFICATIONS = "hasPromptedNotifications"
private const val KEY_DARK_MODE_SET = "dark_mode_is_set"
private const val KEY_DARK_MODE_ENABLED = "dark_mode_enabled"
private const val KEY_APP_LANGUAGE = "app_language"
private const val KEY_PREFERRED_APP_LANGUAGE = "preferred_app_language"
private const val KEY_LANGUAGE_SETUP_DONE_PREFIX = "language_setup_done_"
private const val KEY_NOTIFICATIONS_ENABLED = "notifications_enabled"
private const val KEY_NOTIF_PERMISSION_PROMPTED = "notification_permission_prompted"
private const val KEY_ONLINE_VISIBILITY_ENABLED = "online_visibility_enabled"
private const val KEY_SUKOON_HIDE_MY_ID = "sukoon_hide_my_id"
private const val KEY_PRIVATE_ACCOUNT_PREFIX = "is_private_account_"

class ThemePreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(THEME_PREFS_NAME, Context.MODE_PRIVATE)
    private val devicePrefs = context.applicationContext.getSharedPreferences(DEVICE_PREFS_NAME, Context.MODE_PRIVATE)

    private fun readDarkMode(): Boolean? {
        return if (prefs.getBoolean(KEY_DARK_MODE_SET, false)) {
            prefs.getBoolean(KEY_DARK_MODE_ENABLED, false)
        } else {
            null
        }
    }

    private fun readLanguage(): String {
        val raw = prefs.getString(KEY_APP_LANGUAGE, "Hinglish") ?: "Hinglish"
        return normalizeLanguageCode(raw)
    }

    private val _isDarkMode = MutableStateFlow(readDarkMode())
    val isDarkMode: StateFlow<Boolean?> = _isDarkMode.asStateFlow()

    private val _appLanguage = MutableStateFlow(readLanguage())
    val appLanguage: StateFlow<String> = _appLanguage.asStateFlow()

    private val _preferredAppLanguage = MutableStateFlow(
        prefs.getString(KEY_PREFERRED_APP_LANGUAGE, "").orEmpty().ifBlank { "Hindi" }
    )
    val preferredAppLanguage: StateFlow<String> = _preferredAppLanguage.asStateFlow()

    private val _notificationsEnabled = MutableStateFlow(prefs.getBoolean(KEY_NOTIFICATIONS_ENABLED, true))
    val notificationsEnabled: StateFlow<Boolean> = _notificationsEnabled.asStateFlow()

    private val _onlineVisibilityEnabled = MutableStateFlow(prefs.getBoolean(KEY_ONLINE_VISIBILITY_ENABLED, true))
    val onlineVisibilityEnabled: StateFlow<Boolean> = _onlineVisibilityEnabled.asStateFlow()

    private val _sukoonHideMyId = MutableStateFlow(prefs.getBoolean(KEY_SUKOON_HIDE_MY_ID, false))
    val sukoonHideMyId: StateFlow<Boolean> = _sukoonHideMyId.asStateFlow()

    fun setDarkMode(enabled: Boolean) {
        prefs.edit()
            .putBoolean(KEY_DARK_MODE_SET, true)
            .putBoolean(KEY_DARK_MODE_ENABLED, enabled)
            .apply()
        _isDarkMode.value = enabled
    }

    fun setAppLanguage(language: String) {
        val normalized = normalizeLanguageCode(language)
        prefs.edit()
            .putString(KEY_APP_LANGUAGE, normalized)
            .apply()
        _appLanguage.value = normalized
    }

    fun getPreferredAppLanguage(): String =
        prefs.getString(KEY_PREFERRED_APP_LANGUAGE, "").orEmpty().ifBlank { "Hindi" }

    fun setPreferredAppLanguage(languageCode: String) {
        val clean = languageCode.trim().take(40).ifBlank { "Hindi" }
        prefs.edit()
            .putString(KEY_PREFERRED_APP_LANGUAGE, clean)
            .apply()
        _preferredAppLanguage.value = clean
        setAppLanguage(clean)
    }

    fun hasSelectedLanguage(): Boolean {
        return devicePrefs.getBoolean(KEY_HAS_SELECTED_LANGUAGE, false)
    }

    fun getDeviceSelectedLanguage(): String {
        return devicePrefs.getString(KEY_SELECTED_LANGUAGE, "").orEmpty()
    }

    fun hasCompletedLanguageSelection(uid: String): Boolean {
        if (hasSelectedLanguage()) return true
        if (uid.isNotBlank() && prefs.getBoolean("$KEY_LANGUAGE_SETUP_DONE_PREFIX$uid", false)) {
            // Promote existing per-user completion flag into device-level prefs so it never repeats on account switch
            devicePrefs.edit().putBoolean(KEY_HAS_SELECTED_LANGUAGE, true).apply()
            return true
        }
        return false
    }

    fun markLanguageSelectionCompleted(uid: String = "", selectedLanguage: String = "") {
        val deviceEditor = devicePrefs.edit().putBoolean(KEY_HAS_SELECTED_LANGUAGE, true)
        val cleanLang = selectedLanguage.trim().take(40)
        if (cleanLang.isNotBlank()) {
            deviceEditor.putString(KEY_SELECTED_LANGUAGE, cleanLang)
        }
        deviceEditor.apply()
        if (uid.isNotBlank()) {
            prefs.edit().putBoolean("$KEY_LANGUAGE_SETUP_DONE_PREFIX$uid", true).apply()
        }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        prefs.edit()
            .putBoolean(KEY_NOTIFICATIONS_ENABLED, enabled)
            .apply()
        _notificationsEnabled.value = enabled
    }

    fun isNotificationsEnabledNow(): Boolean = prefs.getBoolean(KEY_NOTIFICATIONS_ENABLED, true)

    fun hasPromptedNotifications(): Boolean {
        if (devicePrefs.getBoolean(KEY_HAS_PROMPTED_NOTIFICATIONS, false)) return true
        if (prefs.getBoolean(KEY_NOTIF_PERMISSION_PROMPTED, false)) {
            devicePrefs.edit().putBoolean(KEY_HAS_PROMPTED_NOTIFICATIONS, true).apply()
            return true
        }
        return false
    }

    fun markPromptedNotifications() {
        devicePrefs.edit().putBoolean(KEY_HAS_PROMPTED_NOTIFICATIONS, true).apply()
        prefs.edit().putBoolean(KEY_NOTIF_PERMISSION_PROMPTED, true).apply()
    }

    fun hasAskedNotificationPermission(): Boolean = hasPromptedNotifications()

    fun markAskedNotificationPermission() = markPromptedNotifications()

    fun isOnlineVisibilityEnabledNow(): Boolean = prefs.getBoolean(KEY_ONLINE_VISIBILITY_ENABLED, true)

    fun setOnlineVisibilityEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ONLINE_VISIBILITY_ENABLED, enabled).apply()
        _onlineVisibilityEnabled.value = enabled
    }

    fun isSukoonHideMyIdNow(): Boolean = prefs.getBoolean(KEY_SUKOON_HIDE_MY_ID, false)

    fun setSukoonHideMyId(hidden: Boolean) {
        prefs.edit().putBoolean(KEY_SUKOON_HIDE_MY_ID, hidden).apply()
        _sukoonHideMyId.value = hidden
    }

    fun isPrivateAccountNow(uid: String): Boolean {
        if (uid.isBlank()) return false
        return prefs.getBoolean("$KEY_PRIVATE_ACCOUNT_PREFIX$uid", false)
    }

    fun setPrivateAccount(uid: String, isPrivate: Boolean) {
        if (uid.isBlank()) return
        prefs.edit().putBoolean("$KEY_PRIVATE_ACCOUNT_PREFIX$uid", isPrivate).apply()
    }

    fun getAlertedNotificationIds(uid: String): Set<String> {
        val raw = prefs.getString("alerted_notif_ids_$uid", "").orEmpty()
        if (raw.isBlank()) return emptySet()
        return raw.split(",").filter { it.isNotBlank() }.toSet()
    }

    fun markNotificationAlerted(uid: String, notifId: String) {
        if (uid.isBlank() || notifId.isBlank()) return
        val existing = getAlertedNotificationIds(uid).toMutableList()
        if (notifId in existing) return
        existing.add(notifId)
        val trimmed = if (existing.size > 200) existing.takeLast(200) else existing
        prefs.edit().putString("alerted_notif_ids_$uid", trimmed.joinToString(",")).apply()
    }

    fun getChatWallpaper(chatId: String): ChatWallpaperTheme {
        val saved = prefs.getString("chat_wallpaper_$chatId", null)
            ?: prefs.getString("chat_wallpaper_default", ChatWallpaperTheme.SUKOON_MINT.name)
        return ChatWallpaperTheme.fromName(saved)
    }

    fun setChatWallpaper(chatId: String, theme: ChatWallpaperTheme) {
        prefs.edit()
            .putString("chat_wallpaper_$chatId", theme.name)
            .putString("chat_wallpaper_default", theme.name)
            .apply()
    }

    private fun readChatTimestampsMap(uid: String): Map<String, Long> {
        if (uid.isBlank()) return emptyMap()
        val raw = prefs.getString("chat_read_ts_map_$uid", "").orEmpty()
        if (raw.isBlank()) return emptyMap()
        val result = LinkedHashMap<String, Long>()
        raw.split(";").forEach { entry ->
            val idx = entry.indexOf('=')
            if (idx > 0 && idx < entry.length - 1) {
                val cid = entry.substring(0, idx)
                val ms = entry.substring(idx + 1).toLongOrNull()
                if (cid.isNotBlank() && ms != null) {
                    result[cid] = ms
                }
            }
        }
        return result
    }

    private val _chatReadTimestamps = MutableStateFlow<Map<String, Long>>(emptyMap())
    val chatReadTimestamps: StateFlow<Map<String, Long>> = _chatReadTimestamps.asStateFlow()

    fun loadChatReadTimestamps(uid: String): Map<String, Long> {
        val loaded = readChatTimestampsMap(uid)
        _chatReadTimestamps.value = loaded
        return loaded
    }

    fun markChatRead(uid: String, chatId: String, timestampMs: Long = System.currentTimeMillis()) {
        if (uid.isBlank() || chatId.isBlank()) return
        val current = readChatTimestampsMap(uid).toMutableMap()
        val prev = current[chatId] ?: 0L
        val next = maxOf(prev, timestampMs)
        current[chatId] = next
        val serialized = current.entries.toList().takeLast(250).joinToString(";") { "${it.key}=${it.value}" }
        prefs.edit().putString("chat_read_ts_map_$uid", serialized).apply()
        _chatReadTimestamps.value = current
    }

    fun getUnfollowedPairIds(uid: String): Set<String> {
        if (uid.isBlank()) return emptySet()
        val raw = prefs.getString("unfollowed_pairs_$uid", "").orEmpty()
        if (raw.isBlank()) return emptySet()
        return raw.split(",").filter { it.isNotBlank() }.toSet()
    }

    fun markPairUnfollowed(uid: String, pairId: String) {
        if (uid.isBlank() || pairId.isBlank()) return
        val updated = (getUnfollowedPairIds(uid) + pairId).toList().takeLast(300)
        prefs.edit().putString("unfollowed_pairs_$uid", updated.joinToString(",")).apply()
    }

    fun clearPairUnfollowed(uid: String, pairId: String) {
        if (uid.isBlank() || pairId.isBlank()) return
        val updated = getUnfollowedPairIds(uid).filterNot { it == pairId }
        prefs.edit().putString("unfollowed_pairs_$uid", updated.joinToString(",")).apply()
    }
}

