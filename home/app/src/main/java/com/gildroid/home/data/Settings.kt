package com.gildroid.home.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode(val label: String) { SYSTEM("System default"), LIGHT("Light"), DARK("Dark") }

/** User preferences, kept in SharedPreferences and exposed as StateFlows. */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private val _themeMode = MutableStateFlow(
        runCatching { ThemeMode.valueOf(prefs.getString("theme_mode", null) ?: "") }.getOrDefault(ThemeMode.SYSTEM),
    )
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _dynamicColor = MutableStateFlow(prefs.getBoolean("dynamic_color", true))
    val dynamicColor: StateFlow<Boolean> = _dynamicColor.asStateFlow()

    private val _showWord = MutableStateFlow(prefs.getBoolean("show_word", true))
    /** Word Nerd's word of the day on the home screen. */
    val showWord: StateFlow<Boolean> = _showWord.asStateFlow()

    private val _showFamily = MutableStateFlow(prefs.getBoolean("show_family", true))
    /** The Gildroid apps card on the home screen. */
    val showFamily: StateFlow<Boolean> = _showFamily.asStateFlow()

    private val _dockLabels = MutableStateFlow(prefs.getBoolean("dock_labels", false))
    val dockLabels: StateFlow<Boolean> = _dockLabels.asStateFlow()

    private val _columns = MutableStateFlow(prefs.getInt("columns", 4).coerceIn(MIN_COLUMNS, MAX_COLUMNS))
    /** Columns in the app drawer. */
    val columns: StateFlow<Int> = _columns.asStateFlow()

    private val _searchKeyboard = MutableStateFlow(prefs.getBoolean("search_keyboard", false))
    /** Open the keyboard whenever the app drawer opens, ready to search. */
    val searchKeyboard: StateFlow<Boolean> = _searchKeyboard.asStateFlow()

    private val _dock = MutableStateFlow(prefs.getString("dock", null)?.split('\n')?.filter { it.isNotEmpty() })
    /** Keys of the apps in the dock, left to right. Null until it's first set up. */
    val dock: StateFlow<List<String>?> = _dock.asStateFlow()

    private val _hidden = MutableStateFlow(prefs.getStringSet("hidden", emptySet())!!.toSet())
    /** Keys of apps left out of the drawer. */
    val hidden: StateFlow<Set<String>> = _hidden.asStateFlow()

    fun setThemeMode(mode: ThemeMode) {
        _themeMode.value = mode
        prefs.edit().putString("theme_mode", mode.name).apply()
    }

    fun setDynamicColor(enabled: Boolean) {
        _dynamicColor.value = enabled
        prefs.edit().putBoolean("dynamic_color", enabled).apply()
    }

    fun setShowWord(enabled: Boolean) {
        _showWord.value = enabled
        prefs.edit().putBoolean("show_word", enabled).apply()
    }

    fun setShowFamily(enabled: Boolean) {
        _showFamily.value = enabled
        prefs.edit().putBoolean("show_family", enabled).apply()
    }

    fun setDockLabels(enabled: Boolean) {
        _dockLabels.value = enabled
        prefs.edit().putBoolean("dock_labels", enabled).apply()
    }

    fun setColumns(columns: Int) {
        _columns.value = columns.coerceIn(MIN_COLUMNS, MAX_COLUMNS)
        prefs.edit().putInt("columns", _columns.value).apply()
    }

    fun setSearchKeyboard(enabled: Boolean) {
        _searchKeyboard.value = enabled
        prefs.edit().putBoolean("search_keyboard", enabled).apply()
    }

    fun setDock(keys: List<String>) {
        val value = keys.distinct().take(MAX_DOCK)
        _dock.value = value
        prefs.edit().putString("dock", value.joinToString("\n")).apply()
    }

    fun addToDock(key: String) {
        val now = _dock.value.orEmpty()
        if (key !in now && now.size < MAX_DOCK) setDock(now + key)
    }

    fun removeFromDock(key: String) = setDock(_dock.value.orEmpty() - key)

    /** Moves a dock app one place left (-1) or right (+1). */
    fun moveInDock(key: String, by: Int) {
        val list = _dock.value.orEmpty().toMutableList()
        val from = list.indexOf(key)
        val to = from + by
        if (from < 0 || to !in list.indices) return
        list.add(to, list.removeAt(from))
        setDock(list)
    }

    fun setHidden(key: String, hidden: Boolean) {
        _hidden.value = if (hidden) _hidden.value + key else _hidden.value - key
        prefs.edit().putStringSet("hidden", _hidden.value).apply()
    }

    companion object {
        const val MAX_DOCK = 5
        const val MIN_COLUMNS = 3
        const val MAX_COLUMNS = 6
    }
}
