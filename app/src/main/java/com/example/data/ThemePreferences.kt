package com.example.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val THEME_PREFS_NAME = "mera_sukoon_settings_prefs"
private const val KEY_DARK_MODE_SET = "dark_mode_is_set"
private const val KEY_DARK_MODE_ENABLED = "dark_mode_enabled"
private const val KEY_APP_LANGUAGE = "app_language"

class ThemePreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(THEME_PREFS_NAME, Context.MODE_PRIVATE)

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
}
