package com.scribidib.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalTime

enum class ThemeMode(val label: String) { SYSTEM("System default"), LIGHT("Light"), DARK("Dark") }

/** User preferences, kept in SharedPreferences and exposed as StateFlows. */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private fun <T> flow(value: T) = MutableStateFlow(value)

    private val _themeMode = flow(
        runCatching { ThemeMode.valueOf(prefs.getString("theme_mode", null) ?: "") }.getOrDefault(ThemeMode.SYSTEM),
    )
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _dynamicColor = flow(prefs.getBoolean("dynamic_color", true))
    val dynamicColor: StateFlow<Boolean> = _dynamicColor.asStateFlow()

    private val _reminder = flow(prefs.getBoolean("reminder", false))
    val reminder: StateFlow<Boolean> = _reminder.asStateFlow()

    private val _reminderTime = flow(LocalTime.ofSecondOfDay(prefs.getInt("reminder_time", 20 * 3600).toLong()))
    val reminderTime: StateFlow<LocalTime> = _reminderTime.asStateFlow()

    private val _appLock = flow(prefs.getBoolean("app_lock", false))
    val appLock: StateFlow<Boolean> = _appLock.asStateFlow()

    private val _showPrompts = flow(prefs.getBoolean("show_prompts", true))
    val showPrompts: StateFlow<Boolean> = _showPrompts.asStateFlow()

    private val _suggestWords = flow(prefs.getBoolean("suggest_words", true))
    /** Suggest a word from Word Nerd to use in each entry. */
    val suggestWords: StateFlow<Boolean> = _suggestWords.asStateFlow()

    fun setSuggestWords(enabled: Boolean) {
        _suggestWords.value = enabled
        prefs.edit().putBoolean("suggest_words", enabled).apply()
    }

    fun setThemeMode(mode: ThemeMode) {
        _themeMode.value = mode
        prefs.edit().putString("theme_mode", mode.name).apply()
    }

    fun setDynamicColor(enabled: Boolean) {
        _dynamicColor.value = enabled
        prefs.edit().putBoolean("dynamic_color", enabled).apply()
    }

    fun setReminder(enabled: Boolean) {
        _reminder.value = enabled
        prefs.edit().putBoolean("reminder", enabled).apply()
    }

    fun setReminderTime(time: LocalTime) {
        _reminderTime.value = time
        prefs.edit().putInt("reminder_time", time.toSecondOfDay()).apply()
    }

    fun setAppLock(enabled: Boolean) {
        _appLock.value = enabled
        prefs.edit().putBoolean("app_lock", enabled).apply()
    }

    fun setShowPrompts(enabled: Boolean) {
        _showPrompts.value = enabled
        prefs.edit().putBoolean("show_prompts", enabled).apply()
    }
}
