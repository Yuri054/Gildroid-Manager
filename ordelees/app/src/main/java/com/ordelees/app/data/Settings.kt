package com.ordelees.app.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode(val label: String) { SYSTEM("System default"), LIGHT("Light"), DARK("Dark") }

/** The user's goals, worked out or set by hand. */
data class GoalSettings(
    val profile: Profile = Profile(),
    val goalKg: Double? = null,
    /** kg a week; negative loses. */
    val rate: Double = -0.5,
    /** A calorie goal set by hand, instead of the one worked out. */
    val manualKcal: Int? = null,
    val macros: MacroSplit = MacroSplit.presets.first().second,
    val exerciseCredit: ExerciseCredit = ExerciseCredit.HALF,
    /** False until the user has filled in their profile once. */
    val set: Boolean = false,
)

/** Strava app credentials (the user's own API app) and the tokens it gave us. */
data class StravaAccount(
    val clientId: String = "",
    val clientSecret: String = "",
    val accessToken: String = "",
    val refreshToken: String = "",
    val expiresAt: Long = 0,
    val athlete: String = "",
    val lastSync: Long = 0,
) {
    val configured get() = clientId.isNotBlank() && clientSecret.isNotBlank()
    val connected get() = refreshToken.isNotBlank()
}

/** The user's own Gemini API key and the model to ask. */
data class GeminiAccount(val apiKey: String = "", val model: String = Gemini.DEFAULT_MODEL) {
    val configured get() = apiKey.isNotBlank()
}

/** User preferences, kept in SharedPreferences and exposed as StateFlows. */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private val _themeMode = MutableStateFlow(enumOr(prefs.getString("theme_mode", null), ThemeMode.SYSTEM))
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _dynamicColor = MutableStateFlow(prefs.getBoolean("dynamic_color", false))
    val dynamicColor: StateFlow<Boolean> = _dynamicColor.asStateFlow()

    private val _weightUnit = MutableStateFlow(enumOr(prefs.getString("weight_unit", null), defaultWeightUnit()))
    val weightUnit: StateFlow<WeightUnit> = _weightUnit.asStateFlow()

    private val _heightUnit = MutableStateFlow(
        enumOr(prefs.getString("height_unit", null), if (defaultWeightUnit() == WeightUnit.KG) HeightUnit.CM else HeightUnit.FT_IN),
    )
    val heightUnit: StateFlow<HeightUnit> = _heightUnit.asStateFlow()

    private val _goals = MutableStateFlow(readGoals())
    val goals: StateFlow<GoalSettings> = _goals.asStateFlow()

    private val _strava = MutableStateFlow(readStrava())
    val strava: StateFlow<StravaAccount> = _strava.asStateFlow()

    /** Online product search and barcode lookups (Open Food Facts). */
    private val _online = MutableStateFlow(prefs.getBoolean("online", true))
    val online: StateFlow<Boolean> = _online.asStateFlow()

    private val _gemini = MutableStateFlow(
        GeminiAccount(
            apiKey = prefs.getString("gemini_key", "") ?: "",
            model = prefs.getString("gemini_model", null)?.takeIf { it.isNotBlank() } ?: Gemini.DEFAULT_MODEL,
        ),
    )
    val gemini: StateFlow<GeminiAccount> = _gemini.asStateFlow()

    fun setGemini(g: GeminiAccount) = put(_gemini, g) {
        putString("gemini_key", g.apiKey)
        putString("gemini_model", g.model)
    }

    fun setThemeMode(mode: ThemeMode) = put(_themeMode, mode) { putString("theme_mode", mode.name) }
    fun setDynamicColor(on: Boolean) = put(_dynamicColor, on) { putBoolean("dynamic_color", on) }
    fun setWeightUnit(unit: WeightUnit) = put(_weightUnit, unit) { putString("weight_unit", unit.name) }
    fun setHeightUnit(unit: HeightUnit) = put(_heightUnit, unit) { putString("height_unit", unit.name) }
    fun setOnline(on: Boolean) = put(_online, on) { putBoolean("online", on) }

    fun setGoals(g: GoalSettings) = put(_goals, g) {
        putString("sex", g.profile.sex.name)
        putInt("birth_year", g.profile.birthYear)
        putFloat("height_cm", g.profile.heightCm.toFloat())
        putString("activity", g.profile.activity.name)
        if (g.goalKg != null) putFloat("goal_kg", g.goalKg.toFloat()) else remove("goal_kg")
        putFloat("rate", g.rate.toFloat())
        if (g.manualKcal != null) putInt("manual_kcal", g.manualKcal) else remove("manual_kcal")
        putString("macros", "${g.macros.protein},${g.macros.carbs},${g.macros.fat}")
        putString("exercise_credit", g.exerciseCredit.name)
        putBoolean("goals_set", g.set)
    }

    fun setStrava(s: StravaAccount) = put(_strava, s) {
        putString("strava_client_id", s.clientId)
        putString("strava_client_secret", s.clientSecret)
        putString("strava_access", s.accessToken)
        putString("strava_refresh", s.refreshToken)
        putLong("strava_expires", s.expiresAt)
        putString("strava_athlete", s.athlete)
        putLong("strava_last_sync", s.lastSync)
    }

    private fun readGoals(): GoalSettings {
        val m = prefs.getString("macros", null)?.split(',')?.mapNotNull { it.toIntOrNull() }
        return GoalSettings(
            profile = Profile(
                sex = enumOr(prefs.getString("sex", null), Sex.FEMALE),
                birthYear = prefs.getInt("birth_year", 1990),
                heightCm = prefs.getFloat("height_cm", 170f).toDouble(),
                activity = enumOr(prefs.getString("activity", null), Activity.LIGHT),
            ),
            goalKg = if (prefs.contains("goal_kg")) prefs.getFloat("goal_kg", 0f).toDouble() else null,
            rate = prefs.getFloat("rate", -0.5f).toDouble(),
            manualKcal = if (prefs.contains("manual_kcal")) prefs.getInt("manual_kcal", 2000) else null,
            macros = m?.takeIf { it.size == 3 }?.let { MacroSplit(it[0], it[1], it[2]) }?.takeIf { it.valid }
                ?: MacroSplit.presets.first().second,
            exerciseCredit = enumOr(prefs.getString("exercise_credit", null), ExerciseCredit.HALF),
            set = prefs.getBoolean("goals_set", false),
        )
    }

    private fun readStrava() = StravaAccount(
        clientId = prefs.getString("strava_client_id", "") ?: "",
        clientSecret = prefs.getString("strava_client_secret", "") ?: "",
        accessToken = prefs.getString("strava_access", "") ?: "",
        refreshToken = prefs.getString("strava_refresh", "") ?: "",
        expiresAt = prefs.getLong("strava_expires", 0),
        athlete = prefs.getString("strava_athlete", "") ?: "",
        lastSync = prefs.getLong("strava_last_sync", 0),
    )

    private inline fun <T> put(flow: MutableStateFlow<T>, value: T, edit: SharedPreferences.Editor.() -> Unit) {
        flow.value = value
        prefs.edit().apply(edit).apply()
    }

    private companion object {
        inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E =
            runCatching { enumValueOf<E>(name ?: "") }.getOrDefault(default)

        /** Pounds in the US, Liberia and Myanmar; kilograms everywhere else. */
        fun defaultWeightUnit(): WeightUnit =
            if (java.util.Locale.getDefault().country in setOf("US", "LR", "MM")) WeightUnit.LB else WeightUnit.KG
    }
}
