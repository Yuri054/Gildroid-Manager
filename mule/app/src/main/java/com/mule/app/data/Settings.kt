package com.mule.app.data

import android.content.Context
import com.mule.app.audio.Metronome
import com.mule.app.audio.Tuning
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

enum class ThemeMode(val label: String) { SYSTEM("System default"), LIGHT("Light"), DARK("Dark") }

/** User preferences, kept in SharedPreferences and exposed as StateFlows. */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private inline fun <reified E : Enum<E>> enum(key: String, default: E): E =
        runCatching { enumValueOf<E>(prefs.getString(key, null) ?: "") }.getOrDefault(default)

    private val _themeMode = MutableStateFlow(enum("theme_mode", ThemeMode.SYSTEM))
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _dynamicColor = MutableStateFlow(prefs.getBoolean("dynamic_color", true))
    val dynamicColor: StateFlow<Boolean> = _dynamicColor.asStateFlow()

    private val _a4 = MutableStateFlow(prefs.getInt("a4", 440))
    /** The tuner's reference pitch for A4, in Hz. */
    val a4: StateFlow<Int> = _a4.asStateFlow()

    private val _tuning = MutableStateFlow(enum("tuning", Tuning.STANDARD))
    val tuning: StateFlow<Tuning> = _tuning.asStateFlow()

    private val _bpm = MutableStateFlow(prefs.getInt("bpm", 100))
    val bpm: StateFlow<Int> = _bpm.asStateFlow()

    private val _beatsPerBar = MutableStateFlow(prefs.getInt("beats_per_bar", 4))
    val beatsPerBar: StateFlow<Int> = _beatsPerBar.asStateFlow()

    private val _sort = MutableStateFlow(enum("sort", RiffSort.NEWEST))
    val sort: StateFlow<RiffSort> = _sort.asStateFlow()

    fun setThemeMode(mode: ThemeMode) {
        _themeMode.value = mode
        prefs.edit().putString("theme_mode", mode.name).apply()
    }

    fun setDynamicColor(enabled: Boolean) {
        _dynamicColor.value = enabled
        prefs.edit().putBoolean("dynamic_color", enabled).apply()
    }

    fun setA4(hz: Int) {
        val v = hz.coerceIn(MIN_A4, MAX_A4)
        _a4.value = v
        prefs.edit().putInt("a4", v).apply()
    }

    fun setTuning(tuning: Tuning) {
        _tuning.value = tuning
        prefs.edit().putString("tuning", tuning.name).apply()
    }

    fun setBpm(bpm: Int) {
        val v = bpm.coerceIn(Metronome.MIN_BPM, Metronome.MAX_BPM)
        _bpm.value = v
        prefs.edit().putInt("bpm", v).apply()
    }

    fun setBeatsPerBar(beats: Int) {
        val v = beats.coerceIn(1, 12)
        _beatsPerBar.value = v
        prefs.edit().putInt("beats_per_bar", v).apply()
    }

    fun setSort(sort: RiffSort) {
        _sort.value = sort
        prefs.edit().putString("sort", sort.name).apply()
    }

    /** Every setting, for a backup. */
    fun toJson(): JSONObject = JSONObject().apply {
        prefs.all.forEach { (k, v) ->
            when (v) {
                is Boolean, is Int, is Long, is String -> put(k, JSONObject().put("type", v.javaClass.simpleName).put("value", v))
                is Float -> put(k, JSONObject().put("type", "Float").put("value", v.toDouble()))
            }
        }
    }

    /** Writes the settings from a backup; they take effect when the app restarts. */
    fun restore(json: JSONObject) {
        val edit = prefs.edit().clear()
        json.keys().forEach { k ->
            val o = json.optJSONObject(k) ?: return@forEach
            when (o.optString("type")) {
                "Boolean" -> edit.putBoolean(k, o.optBoolean("value"))
                "Integer" -> edit.putInt(k, o.optInt("value"))
                "Long" -> edit.putLong(k, o.optLong("value"))
                "Float" -> edit.putFloat(k, o.optDouble("value").toFloat())
                "String" -> edit.putString(k, o.optString("value"))
            }
        }
        edit.commit()
    }

    companion object {
        const val MIN_A4 = 415
        const val MAX_A4 = 466
    }
}
