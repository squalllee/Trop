package com.trop.android.data

import android.content.Context
import android.content.SharedPreferences

class SettingsStore(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("trop_settings", Context.MODE_PRIVATE)

    var sponsorBlockEnabled: Boolean
        get() = prefs.getBoolean(KEY_SPONSOR_BLOCK, true)
        set(value) = prefs.edit().putBoolean(KEY_SPONSOR_BLOCK, value).apply()

    var equalizerEnabled: Boolean
        get() = prefs.getBoolean(KEY_EQ_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_EQ_ENABLED, value).apply()

    var equalizerPresetId: String
        get() = prefs.getString(KEY_EQ_PRESET, "flat") ?: "flat"
        set(value) = prefs.edit().putString(KEY_EQ_PRESET, value).apply()

    var themeMode: String
        get() = prefs.getString(KEY_THEME, THEME_DARK) ?: THEME_DARK
        set(value) = prefs.edit().putString(KEY_THEME, value).apply()

    var preferredLyricsProvider: String
        get() = prefs.getString(KEY_LYRICS_PROVIDER, PROVIDER_AUTO) ?: PROVIDER_AUTO
        set(value) = prefs.edit().putString(KEY_LYRICS_PROVIDER, value).apply()

    fun getCustomEqBands(): IntArray? {
        val raw = prefs.getString(KEY_EQ_CUSTOM_BANDS, null) ?: return null
        return raw.split(",").mapNotNull { it.trim().toIntOrNull() }.toIntArray()
            .takeIf { it.isNotEmpty() }
    }

    fun setCustomEqBands(millibels: IntArray) {
        prefs.edit().putString(KEY_EQ_CUSTOM_BANDS, millibels.joinToString(",")).apply()
    }

    companion object {
        const val THEME_DARK = "dark"
        const val THEME_LIGHT = "light"

        const val PROVIDER_AUTO = "auto"
        const val PROVIDER_LRCLIB = "lrclib"
        const val PROVIDER_NETEASE = "netease"

        private const val KEY_SPONSOR_BLOCK = "sponsorBlockEnabled"
        private const val KEY_EQ_ENABLED = "equalizerEnabled"
        private const val KEY_EQ_PRESET = "equalizerPreset"
        private const val KEY_EQ_CUSTOM_BANDS = "equalizerCustomBands"
        private const val KEY_THEME = "themeMode"
        private const val KEY_LYRICS_PROVIDER = "preferredLyricsProvider"
    }
}
