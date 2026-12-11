package com.paperpig.maimaidata.widgets

import android.content.Context
import android.content.SharedPreferences
import androidx.preference.PreferenceManager


object Settings {
    private lateinit var settingsPre: SharedPreferences

    fun init(context: Context) {
        if (!::settingsPre.isInitialized) {
            settingsPre = PreferenceManager.getDefaultSharedPreferences(context.applicationContext)
        }
    }

    // 配置项键值对
    private const val KEY_ALIAS_SEARCH = "enable_alias_search"
    private const val DEFAULT_ALIAS_SEARCH = true

    private const val KEY_CHARTER_SEARCH = "enable_charter_search"
    private const val DEFAULT_CHARTER_SEARCH = false

    private const val KEY_SHOW_ALIAS = "enable_show_alias"
    private const val DEFAULT_SHOW_ALIAS = true

    private const val KEY_USE_DIVING_FISH_NICKNAME = "enable_diving_fish_nickname"
    private const val DEFAULT_USE_DIVING_FISH_NICKNAME = true

    private const val KEY_NICKNAME = "nickname"
    private const val DEFAULT_NICKNAME = ""

    private const val KEY_SELECT_DIFFICULTIES = "select_difficulties"
    private val DEFAULT_SELECT = setOf("2", "3", "4")

    const val KEY_THEME_MODE = "theme_mode"
    private const val DEFAULT_THEME_MODE = "system"

    const val KEY_DYNAMIC_COLOR = "enable_dynamic_color"
    private const val DEFAULT_DYNAMIC_COLOR = true

    const val KEY_THEME_COLOR = "theme_color_scheme"

    const val KEY_IGNORE_MISMATCH_DATA = "ignore_mismatch_data"
    private const val DEFAULT_IGNORE_MISMATCH_DATA = false

    const val KEY_AUTO_CHECK_UPDATE = "auto_check_update"
    private const val DEFAULT_AUTO_CHECK_UPDATE = true


    fun getEnableAliasSearch() =
        settingsPre.getBoolean(KEY_ALIAS_SEARCH, DEFAULT_ALIAS_SEARCH)

    fun getEnableCharterSearch() =
        settingsPre.getBoolean(KEY_CHARTER_SEARCH, DEFAULT_CHARTER_SEARCH)

    fun getEnableShowAlias() =
        settingsPre.getBoolean(KEY_SHOW_ALIAS, DEFAULT_SHOW_ALIAS)

    fun getEnableDivingFishNickname() =
        settingsPre.getBoolean(KEY_USE_DIVING_FISH_NICKNAME, DEFAULT_USE_DIVING_FISH_NICKNAME)

    fun getNickname(): String =
        settingsPre.getString(KEY_NICKNAME, DEFAULT_NICKNAME) ?: DEFAULT_NICKNAME

    fun getThemeMode(): String =
        settingsPre.getString(KEY_THEME_MODE, DEFAULT_THEME_MODE) ?: DEFAULT_THEME_MODE

    fun getEnableDynamicColor(): Boolean =
        settingsPre.getBoolean(KEY_DYNAMIC_COLOR, DEFAULT_DYNAMIC_COLOR)

    fun getThemeColorScheme(): String {
        val saved = settingsPre.getString(KEY_THEME_COLOR, null)
        if (!saved.isNullOrBlank()) return saved
        return if (getEnableDynamicColor()) "dynamic" else "maimai_blue"
    }

    fun setThemeColorScheme(schemeKey: String) {
        settingsPre.edit()
            .putString(KEY_THEME_COLOR, schemeKey)
            .putBoolean(KEY_DYNAMIC_COLOR, schemeKey == "dynamic")
            .apply()
    }

    fun getIgnoreMismatchData(): Boolean =
        settingsPre.getBoolean(KEY_IGNORE_MISMATCH_DATA, DEFAULT_IGNORE_MISMATCH_DATA)

    fun getAutoCheckUpdate(): Boolean =
        settingsPre.getBoolean(KEY_AUTO_CHECK_UPDATE, DEFAULT_AUTO_CHECK_UPDATE)

    fun getUpdateDifficulty(): Set<Int> {
        val selectedSet =
            settingsPre.getStringSet(KEY_SELECT_DIFFICULTIES, DEFAULT_SELECT) ?: DEFAULT_SELECT
        return selectedSet.mapNotNull { it.toIntOrNull() }.toSet()

    }
}