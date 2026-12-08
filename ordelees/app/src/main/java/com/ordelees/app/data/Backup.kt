package com.ordelees.app.data

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import org.json.JSONArray
import org.json.JSONObject

/**
 * A whole-app backup as one JSON file: database tables row by row, and settings.
 * [schema] is the database version it was made from; a backup from a newer version is refused.
 * JSON writes a whole Double like 70.0 as 70, so it reads back as a Long; SQLite's REAL
 * columns turn it back into 70.0 when it's restored.
 */
class BackupFile(
    val format: String,
    val schema: Int,
    val created: Long,
    /** Table name → rows, each a column → Long, Double, String or null. */
    val tables: Map<String, List<Map<String, Any?>>>,
    /** Preferences file name → key → Boolean, Int, Long, Float, String or Set<String>. */
    val prefs: Map<String, Map<String, Any?>>,
) {
    fun toJson(): String {
        val t = JSONObject()
        for ((name, rows) in tables) {
            t.put(
                name,
                JSONArray().apply {
                    for (row in rows) {
                        put(JSONObject().apply { for ((k, v) in row) put(k, jsonValue(v)) })
                    }
                },
            )
        }
        val p = JSONObject()
        for ((file, values) in prefs) {
            p.put(
                file,
                JSONObject().apply {
                    for ((k, v) in values) {
                        val (type, value) = when (v) {
                            is Boolean -> "bool" to v
                            is Int -> "int" to v
                            is Long -> "long" to v
                            is Float -> "float" to v.toDouble()
                            is String -> "string" to v
                            is Set<*> -> "set" to JSONArray(v.map { it.toString() })
                            else -> continue
                        }
                        put(k, JSONObject().put("type", type).put("value", value))
                    }
                },
            )
        }
        return JSONObject()
            .put("format", format)
            .put("schema", schema)
            .put("created", created)
            .put("tables", t)
            .put("prefs", p)
            .toString()
    }

    companion object {
        private fun jsonValue(v: Any?): Any = when (v) {
            null -> JSONObject.NULL
            is Double -> if (v.isFinite()) v else JSONObject.NULL
            is Float -> if (v.isFinite()) v.toDouble() else JSONObject.NULL
            else -> v
        }

        /** Throws IllegalArgumentException if [text] isn't a backup in [format]. */
        fun parse(text: String, format: String, notOurs: String): BackupFile {
            val root = runCatching { JSONObject(text) }.getOrNull()
            require(root != null && root.optString("format") == format) { notOurs }
            val tables = LinkedHashMap<String, List<Map<String, Any?>>>()
            root.optJSONObject("tables")?.let { t ->
                for (name in t.keys()) {
                    val array = t.optJSONArray(name) ?: continue
                    tables[name] = List(array.length()) { i ->
                        val o = array.optJSONObject(i) ?: JSONObject()
                        buildMap { for (k in o.keys()) put(k, rowValue(o.opt(k))) }
                    }
                }
            }
            val prefs = LinkedHashMap<String, Map<String, Any?>>()
            root.optJSONObject("prefs")?.let { p ->
                for (file in p.keys()) {
                    val o = p.optJSONObject(file) ?: continue
                    prefs[file] = buildMap {
                        for (k in o.keys()) {
                            val e = o.optJSONObject(k) ?: continue
                            val value: Any = when (e.optString("type")) {
                                "bool" -> e.optBoolean("value")
                                "int" -> e.optInt("value")
                                "long" -> e.optLong("value")
                                "float" -> e.optDouble("value").toFloat()
                                "string" -> e.optString("value")
                                "set" -> e.optJSONArray("value").let { a -> List(a?.length() ?: 0) { a!!.optString(it) }.toSet() }
                                else -> continue
                            }
                            put(k, value)
                        }
                    }
                }
            }
            return BackupFile(format, root.optInt("schema", 1), root.optLong("created"), tables, prefs)
        }

        private fun rowValue(v: Any?): Any? = when (v) {
            null, JSONObject.NULL -> null
            is Int -> v.toLong()
            is Long -> v
            is java.math.BigInteger -> v.toLong()
            is Number -> v.toDouble()
            is Boolean -> if (v) 1L else 0L
            else -> v.toString()
        }

        // ---- Android side ------------------------------------------------------------

        fun dumpTable(db: SQLiteDatabase, table: String): List<Map<String, Any?>> =
            db.rawQuery("SELECT * FROM $table", null).use { c ->
                buildList {
                    while (c.moveToNext()) {
                        add(
                            buildMap {
                                for (i in 0 until c.columnCount) {
                                    when (c.getType(i)) {
                                        Cursor.FIELD_TYPE_INTEGER -> put(c.getColumnName(i), c.getLong(i))
                                        Cursor.FIELD_TYPE_FLOAT -> put(c.getColumnName(i), c.getDouble(i))
                                        Cursor.FIELD_TYPE_STRING -> put(c.getColumnName(i), c.getString(i))
                                        Cursor.FIELD_TYPE_NULL -> put(c.getColumnName(i), null)
                                        else -> Unit // No blobs are kept.
                                    }
                                }
                            },
                        )
                    }
                }
            }

        /**
         * Replaces every row of [tables] with what [backup] holds, in one transaction.
         * Columns this version doesn't have are left out; missing ones take their defaults.
         */
        fun restoreTables(db: SQLiteDatabase, tables: List<String>, backup: BackupFile) {
            db.beginTransaction()
            try {
                for (table in tables) {
                    val columns = db.rawQuery("PRAGMA table_info($table)", null).use { c ->
                        buildSet { while (c.moveToNext()) add(c.getString(c.getColumnIndexOrThrow("name"))) }
                    }
                    db.delete(table, null, null)
                    for (row in backup.tables[table].orEmpty()) {
                        val values = android.content.ContentValues()
                        for ((k, v) in row) {
                            if (k !in columns) continue
                            when (v) {
                                null -> values.putNull(k)
                                is Long -> values.put(k, v)
                                is Double -> values.put(k, v)
                                else -> values.put(k, v.toString())
                            }
                        }
                        if (values.size() > 0) db.insertWithOnConflict(table, null, values, SQLiteDatabase.CONFLICT_REPLACE)
                    }
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }

        fun dumpPrefs(prefs: SharedPreferences, keep: (String) -> Boolean): Map<String, Any?> =
            prefs.all.filterKeys(keep)

        /** Swaps the kept keys for the backup's; others (like API keys) stay as they are on this phone. */
        fun restorePrefs(prefs: SharedPreferences, values: Map<String, Any?>?, keep: (String) -> Boolean) {
            val edit = prefs.edit()
            prefs.all.keys.filter(keep).forEach(edit::remove)
            for ((k, v) in values.orEmpty()) {
                if (!keep(k)) continue
                when (v) {
                    is Boolean -> edit.putBoolean(k, v)
                    is Int -> edit.putInt(k, v)
                    is Long -> edit.putLong(k, v)
                    is Float -> edit.putFloat(k, v)
                    is String -> edit.putString(k, v)
                    is Set<*> -> edit.putStringSet(k, v.map { it.toString() }.toSet())
                }
            }
            edit.commit()
        }

        /** Starts the app afresh, so everything reads the restored data. */
        fun restart(context: Context) {
            val launch = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return
            context.startActivity(Intent.makeRestartActivityTask(launch.component))
            Runtime.getRuntime().exit(0)
        }
    }
}
