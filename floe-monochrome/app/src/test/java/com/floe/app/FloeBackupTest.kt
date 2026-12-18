package com.floe.app

import android.content.SharedPreferences
import com.floe.app.data.FloeBackup
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FloeBackupTest {
    /** Settings in memory, enough for a restore. */
    private class Prefs(initial: Map<String, Any?> = emptyMap()) : SharedPreferences {
        val values = HashMap<String, Any?>(initial)
        override fun getAll(): Map<String, *> = HashMap(values)
        override fun getString(key: String, defValue: String?) = values[key] as? String ?: defValue
        @Suppress("UNCHECKED_CAST")
        override fun getStringSet(key: String, defValues: Set<String>?) = values[key] as? Set<String> ?: defValues
        override fun getInt(key: String, defValue: Int) = values[key] as? Int ?: defValue
        override fun getLong(key: String, defValue: Long) = values[key] as? Long ?: defValue
        override fun getFloat(key: String, defValue: Float) = values[key] as? Float ?: defValue
        override fun getBoolean(key: String, defValue: Boolean) = values[key] as? Boolean ?: defValue
        override fun contains(key: String) = key in values
        override fun registerOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
        override fun unregisterOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
        override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
            val puts = HashMap<String, Any?>()
            val removes = HashSet<String>()
            var cleared = false
            override fun putString(k: String, v: String?): SharedPreferences.Editor { puts[k] = v; return this }
            override fun putStringSet(k: String, v: Set<String>?): SharedPreferences.Editor { puts[k] = v; return this }
            override fun putInt(k: String, v: Int): SharedPreferences.Editor { puts[k] = v; return this }
            override fun putLong(k: String, v: Long): SharedPreferences.Editor { puts[k] = v; return this }
            override fun putFloat(k: String, v: Float): SharedPreferences.Editor { puts[k] = v; return this }
            override fun putBoolean(k: String, v: Boolean): SharedPreferences.Editor { puts[k] = v; return this }
            override fun remove(k: String): SharedPreferences.Editor { removes += k; return this }
            override fun clear(): SharedPreferences.Editor { cleared = true; return this }
            override fun commit(): Boolean {
                if (cleared) values.clear()
                removes.forEach { values.remove(it) }
                values.putAll(puts)
                return true
            }
            override fun apply() { commit() }
        }
    }

    @Test fun everyKindOfValueComesBack() {
        val from = mapOf("s" to "hi", "b" to true, "i" to 3, "l" to (1L shl 40), "f" to 0.25f, "ss" to setOf("a", "b"))
        val json = JSONObject(FloeBackup.prefsToJson(from).toString())
        val to = Prefs(mapOf("old" to "gone"))
        FloeBackup.restorePrefs(to, "player", json)
        assertEquals(from, to.values)
    }

    @Test fun keepsThisInstallsIdentityAndDownloads() {
        val backup = FloeBackup.prefsToJson(mapOf("id" to "theirs", "other" to 1))
        val connect = Prefs(mapOf("id" to "mine"))
        FloeBackup.restorePrefs(connect, "connect", backup)
        assertEquals("mine", connect.values["id"])
        assertEquals(1, connect.values["other"])

        val downloads = Prefs(mapOf("songs" to "{\"a\":320}", "lists" to "{}"))
        FloeBackup.restorePrefs(downloads, "downloads", FloeBackup.prefsToJson(mapOf("songs" to "{\"b\":320}", "lists" to "{\"liked\":[\"b\"]}")))
        assertEquals("{\"a\":320}", downloads.values["songs"])
        assertEquals("{\"liked\":[\"b\"]}", downloads.values["lists"])
    }

    @Test fun aBackupFromFloeLeavesMonochromeOn() {
        val here = Prefs(mapOf("monochrome" to true, "developer" to true, "theme" to "dark", "stale" to 1))
        FloeBackup.restorePrefs(here, "floe", FloeBackup.prefsToJson(mapOf("theme" to "light")))
        assertTrue(here.values["monochrome"] as Boolean)
        assertEquals("light", here.values["theme"])
        assertFalse("stale" in here.values)
    }

    @Test fun aBackupThatSaysSoTurnsMonochromeOff() {
        val here = Prefs(mapOf("monochrome" to true))
        FloeBackup.restorePrefs(here, "floe", FloeBackup.prefsToJson(mapOf("monochrome" to false)))
        assertFalse(here.values["monochrome"] as Boolean)
    }
}
