package com.ducknet53.liquidglasskeyboard

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

class KeyboardPreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var language: String
        get() = prefs.getString(KEY_LANGUAGE, LANG_TR) ?: LANG_TR
        set(value) = prefs.edit { putString(KEY_LANGUAGE, value) }

    /** "system", "dark" or "light" */
    var theme: String
        get() = prefs.getString(KEY_THEME, THEME_SYSTEM) ?: THEME_SYSTEM
        set(value) = prefs.edit { putString(KEY_THEME, value) }

    /** Total keyboard height in dp, 200..360 (default 260: taller keys, easier to hit) */
    var heightDp: Int
        get() = prefs.getInt(KEY_HEIGHT_DP, 260).coerceIn(200, 360)
        set(value) = prefs.edit { putInt(KEY_HEIGHT_DP, value.coerceIn(200, 360)) }

    var vibrationEnabled: Boolean
        get() = prefs.getBoolean(KEY_VIBRATION, true)
        set(value) = prefs.edit { putBoolean(KEY_VIBRATION, value) }

    /** Clipboard history, newest first, max 10. Stored locally, private to the app.
     *  Items are joined with U+0001, which cannot appear in pasted text here. */
    fun getClipboardHistory(): List<String> {
        val raw = prefs.getString(KEY_CLIPBOARD_HISTORY, "") ?: ""
        if (raw.isEmpty()) return emptyList()
        return raw.split('\u0001').filter { it.isNotEmpty() }.take(MAX_CLIPBOARD_ITEMS)
    }

    fun addClipboardItem(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val updated = (listOf(clean) + getClipboardHistory().filter { it != clean })
            .take(MAX_CLIPBOARD_ITEMS)
        prefs.edit { putString(KEY_CLIPBOARD_HISTORY, updated.joinToString("\u0001")) }
    }

    fun clearClipboardHistory() {
        prefs.edit { remove(KEY_CLIPBOARD_HISTORY) }
    }

    companion object {
        const val PREFS_NAME = "liquid_glass_keyboard"
        const val KEY_LANGUAGE = "language"
        const val KEY_THEME = "theme"
        const val KEY_HEIGHT_DP = "height_dp"
        const val KEY_VIBRATION = "vibration"
        const val KEY_CLIPBOARD_HISTORY = "clipboard_history"
        const val MAX_CLIPBOARD_ITEMS = 10
        const val LANG_TR = "tr"
        const val LANG_EN = "en"
        const val THEME_SYSTEM = "system"
        const val THEME_DARK = "dark"
        const val THEME_LIGHT = "light"
    }
}
