package com.lingwah.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate
import java.time.LocalTime

enum class ThemeMode(val label: String) { SYSTEM("System default"), LIGHT("Light"), DARK("Dark") }

/** Options for one course. */
data class CourseOptions(
    /** New words to start each day. */
    val newPerDay: Int = 20,
    val reviewsPerDay: Int = 200,
    /** Also practise from English to the language, as separate cards. */
    val both: Boolean = false,
)

/** User preferences, kept in SharedPreferences and exposed as StateFlows. */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private val _themeMode = MutableStateFlow(
        runCatching { ThemeMode.valueOf(prefs.getString("theme_mode", null) ?: "") }.getOrDefault(ThemeMode.SYSTEM),
    )
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    // Off by default: Lingwah's own bright colours are part of how it feels.
    private val _dynamicColor = MutableStateFlow(prefs.getBoolean("dynamic_color", false))
    val dynamicColor: StateFlow<Boolean> = _dynamicColor.asStateFlow()

    private val _dailyGoal = MutableStateFlow(prefs.getInt("daily_goal", 20))
    /** XP to earn each day. */
    val dailyGoal: StateFlow<Int> = _dailyGoal.asStateFlow()

    private val _course = MutableStateFlow(prefs.getString("course", null)?.takeIf { Courses.byCode(it) != null } ?: Courses.all.first().code)
    /** The course on the path screen. */
    val course: StateFlow<String> = _course.asStateFlow()

    fun setDailyGoal(xp: Int) {
        _dailyGoal.value = xp
        prefs.edit().putInt("daily_goal", xp).apply()
    }

    fun setCourse(code: String) {
        _course.value = code
        prefs.edit().putString("course", code).apply()
    }

    private val _autoplay = MutableStateFlow(prefs.getBoolean("autoplay", true))
    /** Say the word aloud when it's shown (or revealed, for English-first cards). */
    val autoplay: StateFlow<Boolean> = _autoplay.asStateFlow()

    private val _reminder = MutableStateFlow(prefs.getBoolean("reminder", false))
    val reminder: StateFlow<Boolean> = _reminder.asStateFlow()

    private val _reminderTime = MutableStateFlow(LocalTime.ofSecondOfDay(prefs.getInt("reminder_time", 19 * 3600).toLong()))
    val reminderTime: StateFlow<LocalTime> = _reminderTime.asStateFlow()

    private val _options = MutableStateFlow(Courses.all.associate { it.code to readOptions(it.code) })
    val options: StateFlow<Map<String, CourseOptions>> = _options.asStateFlow()

    private fun readOptions(code: String) = CourseOptions(
        newPerDay = prefs.getInt("new_per_day_$code", 20),
        reviewsPerDay = prefs.getInt("reviews_per_day_$code", 200),
        both = prefs.getBoolean("both_$code", false),
    )

    fun options(code: String): CourseOptions = _options.value[code] ?: CourseOptions()

    fun setOptions(code: String, options: CourseOptions) {
        _options.value = _options.value + (code to options)
        prefs.edit()
            .putInt("new_per_day_$code", options.newPerDay)
            .putInt("reviews_per_day_$code", options.reviewsPerDay)
            .putBoolean("both_$code", options.both)
            .apply()
    }

    /** Extra new cards allowed today, from "learn more" after finishing. */
    fun extraNew(code: String, today: LocalDate): Int =
        if (prefs.getString("extra_day_$code", null) == today.toString()) prefs.getInt("extra_new_$code", 0) else 0

    fun addExtraNew(code: String, today: LocalDate, count: Int) {
        prefs.edit()
            .putString("extra_day_$code", today.toString())
            .putInt("extra_new_$code", extraNew(code, today) + count)
            .apply()
    }

    fun setThemeMode(mode: ThemeMode) {
        _themeMode.value = mode
        prefs.edit().putString("theme_mode", mode.name).apply()
    }

    fun setDynamicColor(enabled: Boolean) {
        _dynamicColor.value = enabled
        prefs.edit().putBoolean("dynamic_color", enabled).apply()
    }

    fun setAutoplay(enabled: Boolean) {
        _autoplay.value = enabled
        prefs.edit().putBoolean("autoplay", enabled).apply()
    }

    fun setReminder(enabled: Boolean) {
        _reminder.value = enabled
        prefs.edit().putBoolean("reminder", enabled).apply()
    }

    fun setReminderTime(time: LocalTime) {
        _reminderTime.value = time
        prefs.edit().putInt("reminder_time", time.toSecondOfDay()).apply()
    }
}
