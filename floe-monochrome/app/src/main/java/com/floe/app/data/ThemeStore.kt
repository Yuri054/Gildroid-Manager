package com.floe.app.data

import android.content.Context
import com.floe.app.ui.theme.ThemeSpec
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

/**
 * The themes to choose from: the built-in ones (theme files in the app's assets) and any
 * you've imported (kept in the app's files), and which one is in use.
 */
class ThemeStore(private val context: Context) {
    private val dir = File(context.filesDir, "themes")
    private val prefs = context.getSharedPreferences("floe", Context.MODE_PRIVATE)

    val builtIn: List<ThemeSpec> = BUILT_IN.mapNotNull { name ->
        runCatching { context.assets.open("themes/$name.json").use { ThemeSpec.parse(it.readBytes().toString(Charsets.UTF_8)) } }.getOrNull()
    }

    private val _imported = MutableStateFlow(readImported())
    val imported: StateFlow<List<ThemeSpec>> = _imported.asStateFlow()

    private val _current = MutableStateFlow(find(prefs.getString(KEY, null)) ?: default)
    /** The theme in use. */
    val current: StateFlow<ThemeSpec> = _current.asStateFlow()

    private val default: ThemeSpec get() = builtIn.firstOrNull() ?: FALLBACK

    val all: List<ThemeSpec> get() = builtIn + _imported.value

    fun isBuiltIn(id: String) = builtIn.any { it.id == id }

    private fun find(id: String?): ThemeSpec? = id?.let { i -> all.firstOrNull { it.id == i } }

    fun select(id: String) {
        val t = find(id) ?: return
        prefs.edit().putString(KEY, t.id).apply()
        _current.value = t
    }

    /** Adds the theme in [text] (replacing an imported one with the same id) and uses it. */
    fun import(text: String): ThemeSpec {
        val t = add(text)
        select(t.id)
        return t
    }

    /** Adds the theme in [text], or puts it in place of the imported one with its id. */
    fun add(text: String): ThemeSpec {
        var t = ThemeSpec.parse(text)
        // A built-in theme can't be replaced; an edited copy of one keeps its own id.
        if (isBuiltIn(t.id)) t = t.copy(id = t.id + "-custom")
        dir.mkdirs()
        File(dir, "${t.id}.json").writeText(ThemeSpec.write(t))
        _imported.value = (_imported.value.filter { it.id != t.id } + t).sortedBy { it.name.lowercase() }
        // The one in use changes at once.
        if (_current.value.id == t.id) _current.value = t
        return t
    }

    fun delete(id: String) {
        if (isBuiltIn(id)) return
        File(dir, "$id.json").delete()
        _imported.value = _imported.value.filter { it.id != id }
        if (_current.value.id == id) select(default.id)
    }

    private fun readImported(): List<ThemeSpec> =
        (dir.listFiles { f -> f.extension == "json" } ?: emptyArray())
            .mapNotNull { f -> runCatching { ThemeSpec.parse(f.readText()) }.getOrNull() }
            .sortedBy { it.name.lowercase() }

    companion object {
        private const val KEY = "theme_id"

        /** [t] as a theme file. */
        fun text(t: ThemeSpec): String = ThemeSpec.write(t)

        /** In the order they're offered; the first is the default. */
        val BUILT_IN = listOf("floe-classic", "nightglow", "wavelength", "encore")

        /** Only if the built-in files can't be read: Material's own colours. */
        val FALLBACK = ThemeSpec("floe-classic", "Floe Classic", dark = emptyMap(), light = emptyMap(), dynamicColor = true)
    }
}
