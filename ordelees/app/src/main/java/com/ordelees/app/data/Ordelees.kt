package com.ordelees.app.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.time.LocalDate
import java.util.zip.GZIPInputStream

/** One day of the diary. */
data class Day(val day: Long, val entries: List<Entry>, val exercise: List<Exercise>) {
    val eaten: Nutrients get() = entries.fold(Nutrients.ZERO) { a, e -> a + e.nutrients }
    val burned: Double get() = exercise.sumOf { it.kcal }
    fun meal(m: Meal) = entries.filter { it.meal == m }
}

/** Food search results, in groups. */
data class Results(val mine: List<Food>, val common: List<Food>)

/** The diary, foods, weights and exercise. All suspend functions run off the main thread. */
class Ordelees(private val context: Context, val settings: Settings) {
    private val helper = OrdeleesDb(context)
    private val db: SQLiteDatabase by lazy { helper.writableDatabase }

    private val _version = MutableStateFlow(0)
    /** Goes up whenever something changes, so screens know to reload. */
    val version: StateFlow<Int> = _version.asStateFlow()
    private fun changed() { _version.value++ }

    private suspend fun <T> io(block: () -> T): T = withContext(Dispatchers.IO) { block() }

    // ---- The bundled USDA list -------------------------------------------------

    private val usdaLock = Mutex()
    @Volatile private var usdaReady = false

    /** Copies the bundled food list into the database, once per version of it. */
    suspend fun ensureUsda() {
        if (usdaReady) return
        usdaLock.withLock {
            if (usdaReady) return
            io {
                val prefs = context.getSharedPreferences("data", Context.MODE_PRIVATE)
                if (prefs.getInt("usda", 0) != USDA_VERSION || count("usda") == 0L) {
                    db.beginTransaction()
                    try {
                        db.delete("usda", null, null)
                        val stmt = db.compileStatement("INSERT INTO usda (id, search, line) VALUES (?, ?, ?)")
                        openFoodList().bufferedReader().useLines { lines ->
                            lines.forEachIndexed { i, line ->
                                val name = line.split('\t').getOrNull(1) ?: return@forEachIndexed
                                stmt.bindLong(1, i + 1L)
                                stmt.bindString(2, Search.normalize(name))
                                stmt.bindString(3, line)
                                stmt.executeInsert()
                            }
                        }
                        db.setTransactionSuccessful()
                    } finally {
                        db.endTransaction()
                    }
                    prefs.edit().putInt("usda", USDA_VERSION).apply()
                }
            }
            usdaReady = true
        }
    }

    /**
     * The bundled list. The build unpacks gzipped assets, so in the APK it's foods.tsv;
     * foods.tsv.gz is what's in the source.
     */
    private fun openFoodList(): java.io.InputStream =
        runCatching { context.assets.open("foods.tsv") }.getOrNull()
            ?: GZIPInputStream(context.assets.open("foods.tsv.gz"))

    private fun count(table: String): Long =
        db.rawQuery("SELECT COUNT(*) FROM $table", null).use { if (it.moveToFirst()) it.getLong(0) else 0 }

    // ---- Search -----------------------------------------------------------------

    /** Your foods and the USDA list, best matches first. */
    suspend fun search(query: String, limit: Int = 40): Results {
        runCatching { ensureUsda() }
        return io {
            val tokens = Search.tokens(query)
            if (tokens.isEmpty()) return@io Results(emptyList(), emptyList())
            val where = tokens.joinToString(" AND ") { "search LIKE ?" }
            val args = tokens.map { "%$it%" }.toTypedArray()
            val mine = db.rawQuery("SELECT id, json FROM foods WHERE $where LIMIT 200", args).use { c ->
                buildList { while (c.moveToNext()) add(localFood(c.getLong(0), c.getString(1))) }
            }.map { it to Search.score(it.name + " " + (it.brand ?: ""), tokens) }
                .filter { it.second >= 0 }.sortedByDescending { it.second }.map { it.first }.take(10)
            val common = db.rawQuery("SELECT id, line FROM usda WHERE $where LIMIT 600", args).use { c ->
                buildList { while (c.moveToNext()) Food.fromUsdaLine(c.getLong(0), c.getString(1))?.let(::add) }
            }.map { it to Search.score(it.name, tokens) }
                .filter { it.second >= 0 }.sortedByDescending { it.second }.map { it.first }.take(limit)
            Results(mine, common)
        }
    }

    /** A product from Open Food Facts, or a food of yours, by barcode. */
    suspend fun byBarcode(code: String): Food? {
        val local = io {
            db.rawQuery("SELECT id, json FROM foods WHERE barcode = ? ORDER BY updated DESC LIMIT 1", arrayOf(code)).use { c ->
                if (c.moveToFirst()) localFood(c.getLong(0), c.getString(1)) else null
            }
        }
        if (local != null) return local
        if (!settings.online.value) return null
        return io { OpenFoodFacts.product(code) }
    }

    // ---- Your foods ------------------------------------------------------------------

    private fun localFood(id: Long, json: String) = Food.fromJson(JSONObject(json)).copy(localId = id)

    /** Foods you made, newest first. */
    suspend fun myFoods(): List<Food> = io {
        db.rawQuery("SELECT id, json FROM foods WHERE key LIKE 'CUSTOM:%' ORDER BY updated DESC", null).use { c ->
            buildList { while (c.moveToNext()) add(localFood(c.getLong(0), c.getString(1))) }
        }
    }

    /** Saves a food you made (or changed); returns it with its id. */
    suspend fun saveFood(food: Food): Food = io {
        val ref = if (food.source == Source.CUSTOM && food.ref.isNotEmpty()) food.ref else System.currentTimeMillis().toString()
        val f = food.copy(source = Source.CUSTOM, ref = ref)
        val values = ContentValues().apply {
            put("key", f.key)
            put("search", Search.normalize(f.name + " " + (f.brand ?: "")))
            put("barcode", f.barcode)
            put("json", f.copy(localId = 0).toJson().toString())
            put("updated", System.currentTimeMillis())
        }
        val id = if (f.localId != 0L) {
            db.update("foods", values, "id = ?", arrayOf(f.localId.toString()))
            f.localId
        } else {
            db.insertWithOnConflict("foods", null, values, SQLiteDatabase.CONFLICT_REPLACE)
        }
        changed()
        f.copy(localId = id)
    }

    suspend fun deleteFood(food: Food) = io {
        db.delete("foods", "id = ?", arrayOf(food.localId.toString()))
        changed()
    }

    // ---- The diary ---------------------------------------------------------------------

    suspend fun day(day: Long): Day = io {
        val entries = db.rawQuery("SELECT id, meal, food, amount, unit, n FROM entries WHERE day = ? ORDER BY id", arrayOf(day.toString())).use { c ->
            buildList {
                while (c.moveToNext()) {
                    val food = runCatching { Food.fromJson(JSONObject(c.getString(2))) }.getOrNull() ?: continue
                    add(
                        Entry(
                            id = c.getLong(0), day = day, meal = Meal.entries.getOrElse(c.getInt(1)) { Meal.SNACKS },
                            food = food, amount = c.getDouble(3), unit = c.getString(4),
                            nutrients = Nutrients.fromJson(JSONObject(c.getString(5))),
                        ),
                    )
                }
            }
        }
        Day(day, entries, exercise(day))
    }

    /** Every day with food logged, for the streak. */
    suspend fun loggedDays(): Set<Long> = io {
        db.rawQuery("SELECT DISTINCT day FROM entries", null).use { c -> buildSet { while (c.moveToNext()) add(c.getLong(0)) } }
    }

    /** Calories eaten on each day from [from] to [to], for the week chart. */
    suspend fun kcalByDay(from: Long, to: Long): Map<Long, Double> = io {
        db.rawQuery("SELECT day, SUM(kcal) FROM entries WHERE day BETWEEN ? AND ? GROUP BY day", arrayOf(from.toString(), to.toString())).use { c ->
            buildMap { while (c.moveToNext()) put(c.getLong(0), c.getDouble(1)) }
        }
    }

    /** Adds [amount] of [measure] of [food], or changes entry [id]. */
    suspend fun log(day: Long, meal: Meal, food: Food, amount: Double, measure: Measure, id: Long = 0) = io {
        val values = ContentValues().apply {
            put("day", day)
            put("meal", meal.ordinal)
            put("food_key", food.key)
            put("food", food.toJson().toString())
            put("amount", amount)
            put("unit", measure.label)
            val n = food.nutrients * (amount * measure.factor)
            put("n", n.toJson().toString())
            put("kcal", n.kcal)
        }
        if (id != 0L) db.update("entries", values, "id = ?", arrayOf(id.toString())) else db.insert("entries", null, values)
        changed()
    }

    suspend fun deleteEntry(id: Long) = io {
        db.delete("entries", "id = ?", arrayOf(id.toString()))
        changed()
    }

    /** Puts an entry back after an undo. */
    suspend fun restore(e: Entry) = log(e.day, e.meal, e.food, e.amount, e.food.measures().firstOrNull { it.label == e.unit } ?: Measure(e.unit, 1.0))

    /** Copies a meal from one day to another. Returns how many foods were copied. */
    suspend fun copyMeal(from: Long, to: Long, meal: Meal): Int = io {
        db.execSQL(
            "INSERT INTO entries (day, meal, food_key, food, amount, unit, n, kcal) " +
                "SELECT ?, meal, food_key, food, amount, unit, n, kcal FROM entries WHERE day = ? AND meal = ? ORDER BY id",
            arrayOf<Any>(to, from, meal.ordinal),
        )
        changed()
        db.rawQuery("SELECT changes()", null).use { if (it.moveToFirst()) it.getInt(0) else 0 }
    }

    /** Foods logged lately, most recent first, each once, with the amount used last time. */
    suspend fun recent(limit: Int = 30): List<Entry> = io {
        db.rawQuery(
            "SELECT e.id, e.day, e.meal, e.food, e.amount, e.unit, e.n FROM entries e " +
                "JOIN (SELECT food_key, MAX(id) AS id FROM entries GROUP BY food_key) last ON e.id = last.id " +
                "ORDER BY e.id DESC LIMIT ?",
            arrayOf(limit.toString()),
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    val food = runCatching { Food.fromJson(JSONObject(c.getString(3))) }.getOrNull() ?: continue
                    add(Entry(c.getLong(0), c.getLong(1), Meal.entries.getOrElse(c.getInt(2)) { Meal.SNACKS }, food, c.getDouble(4), c.getString(5), Nutrients.fromJson(JSONObject(c.getString(6)))))
                }
            }
        }
    }

    // ---- Exercise --------------------------------------------------------------------------

    private fun exercise(day: Long): List<Exercise> =
        db.rawQuery("SELECT id, name, kcal, minutes, strava_id FROM exercise WHERE day = ? ORDER BY id", arrayOf(day.toString())).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(Exercise(c.getLong(0), day, c.getString(1), c.getDouble(2), if (c.isNull(3)) null else c.getInt(3), if (c.isNull(4)) null else c.getLong(4)))
                }
            }
        }

    suspend fun saveExercise(e: Exercise) = io {
        val values = ContentValues().apply {
            put("day", e.day)
            put("name", e.name)
            put("kcal", e.kcal)
            put("minutes", e.minutes)
            put("strava_id", e.stravaId)
        }
        if (e.id != 0L) db.update("exercise", values, "id = ?", arrayOf(e.id.toString())) else db.insert("exercise", null, values)
        changed()
    }

    suspend fun deleteExercise(id: Long) = io {
        db.delete("exercise", "id = ?", arrayOf(id.toString()))
        changed()
    }

    /** Strava activity ids already in the diary (deleted ones stay out). */
    private fun stravaIds(): Set<Long> {
        val prefs = context.getSharedPreferences("data", Context.MODE_PRIVATE)
        val dismissed = prefs.getStringSet("strava_dismissed", emptySet())!!.mapNotNull { it.toLongOrNull() }
        return db.rawQuery("SELECT strava_id FROM exercise WHERE strava_id IS NOT NULL", null).use { c ->
            buildSet { while (c.moveToNext()) add(c.getLong(0)) }
        } + dismissed
    }

    /** Remembers a deleted Strava activity, so the next sync doesn't bring it back. */
    suspend fun dismissStrava(id: Long) = io {
        val prefs = context.getSharedPreferences("data", Context.MODE_PRIVATE)
        val set = prefs.getStringSet("strava_dismissed", emptySet())!! + id.toString()
        prefs.edit().putStringSet("strava_dismissed", set).apply()
    }

    private val syncLock = Mutex()

    /**
     * Pulls new Strava activities from the last two weeks into the diary.
     * Returns how many were added. Throws on network or auth errors.
     */
    suspend fun syncStrava(): Int = syncLock.withLock {
        io {
            val account = Strava.fresh(settings.strava.value)
            if (account != settings.strava.value) settings.setStrava(account)
            val after = LocalDate.now().minusDays(14).atStartOfDay(java.time.ZoneId.systemDefault()).toEpochSecond()
            val kg = latestWeight()?.kg ?: 70.0
            val new = Strava.activities(account, after, stravaIds(), kg)
            db.beginTransaction()
            try {
                new.forEach { a ->
                    db.insertWithOnConflict(
                        "exercise", null,
                        ContentValues().apply {
                            put("day", a.day); put("name", a.name); put("kcal", a.kcal); put("minutes", a.minutes); put("strava_id", a.id)
                        },
                        SQLiteDatabase.CONFLICT_IGNORE,
                    )
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            settings.setStrava(settings.strava.value.copy(lastSync = System.currentTimeMillis()))
            if (new.isNotEmpty()) changed()
            new.size
        }
    }

    // ---- Weight -------------------------------------------------------------------------------

    suspend fun weights(): List<Weight> = io {
        db.rawQuery("SELECT day, kg FROM weights ORDER BY day", null).use { c ->
            buildList { while (c.moveToNext()) add(Weight(c.getLong(0), c.getDouble(1))) }
        }
    }

    private fun latestWeight(): Weight? =
        db.rawQuery("SELECT day, kg FROM weights ORDER BY day DESC LIMIT 1", null).use { c ->
            if (c.moveToFirst()) Weight(c.getLong(0), c.getDouble(1)) else null
        }

    suspend fun latest(): Weight? = io { latestWeight() }

    suspend fun logWeight(w: Weight) = io {
        db.insertWithOnConflict("weights", null, ContentValues().apply { put("day", w.day); put("kg", w.kg) }, SQLiteDatabase.CONFLICT_REPLACE)
        changed()
    }

    suspend fun deleteWeight(day: Long) = io {
        db.delete("weights", "day = ?", arrayOf(day.toString()))
        changed()
    }

    // ---- Export ---------------------------------------------------------------------------------

    /** The whole diary as CSV. */
    suspend fun exportCsv(): String = io {
        val sb = StringBuilder("date,meal,food,brand,amount,unit,kcal,protein_g,carbs_g,fat_g\n")
        db.rawQuery("SELECT day, meal, food, amount, unit, n FROM entries ORDER BY day, meal, id", null).use { c ->
            while (c.moveToNext()) {
                val f = runCatching { Food.fromJson(JSONObject(c.getString(2))) }.getOrNull() ?: continue
                val n = Nutrients.fromJson(JSONObject(c.getString(5)))
                sb.append(LocalDate.ofEpochDay(c.getLong(0))).append(',')
                    .append(Meal.entries.getOrElse(c.getInt(1)) { Meal.SNACKS }.label).append(',')
                    .append(csv(f.name)).append(',').append(csv(f.brand ?: "")).append(',')
                    .append(fmt(c.getDouble(3))).append(',').append(csv(c.getString(4))).append(',')
                    .append(n.kcal.toInt()).append(',').append(n.protein?.let(::fmt) ?: "").append(',')
                    .append(n.carbs?.let(::fmt) ?: "").append(',').append(n.fat?.let(::fmt) ?: "").append('\n')
            }
        }
        sb.append("\ndate,weight_kg\n")
        db.rawQuery("SELECT day, kg FROM weights ORDER BY day", null).use { c ->
            while (c.moveToNext()) sb.append(LocalDate.ofEpochDay(c.getLong(0))).append(',').append("%.2f".format(c.getDouble(1))).append('\n')
        }
        sb.toString()
    }

    // ---- Backup ---------------------------------------------------------------

    /** Writes the diary, foods, weights, exercise and settings (not API keys) as JSON. */
    suspend fun writeBackup(out: java.io.OutputStream) = io {
        val backup = BackupFile(
            format = BACKUP_FORMAT,
            schema = db.version,
            created = System.currentTimeMillis(),
            tables = BACKUP_TABLES.associateWith { BackupFile.dumpTable(db, it) },
            prefs = mapOf(
                "settings" to BackupFile.dumpPrefs(context.getSharedPreferences("settings", Context.MODE_PRIVATE), { keepSetting(it) }),
                "data" to BackupFile.dumpPrefs(context.getSharedPreferences("data", Context.MODE_PRIVATE), { keepData(it) }),
            ),
        )
        out.bufferedWriter().use { it.write(backup.toJson()) }
    }

    /**
     * Replaces everything with a backup from [writeBackup]. Throws IllegalArgumentException
     * for other files. The app needs restarting afterwards, so settings are read again.
     */
    suspend fun restoreBackup(input: java.io.InputStream) = io {
        val backup = BackupFile.parse(input.bufferedReader().use { it.readText() }, BACKUP_FORMAT, "This file isn't an Ordelees backup.")
        require(backup.schema <= db.version) { "This backup is from a newer Ordelees. Update the app first." }
        BackupFile.restoreTables(db, BACKUP_TABLES, backup)
        BackupFile.restorePrefs(context.getSharedPreferences("settings", Context.MODE_PRIVATE), backup.prefs["settings"], { keepSetting(it) })
        BackupFile.restorePrefs(context.getSharedPreferences("data", Context.MODE_PRIVATE), backup.prefs["data"], { keepData(it) })
        changed()
    }

    private fun csv(s: String) = if (s.any { it == ',' || it == '"' || it == '\n' }) "\"" + s.replace("\"", "\"\"") + "\"" else s

    companion object {
        /** Bump when assets/foods.tsv.gz changes, so it's copied in again. */
        const val USDA_VERSION = 1

        const val BACKUP_FORMAT = "ordelees-backup"
        /** The usda table isn't backed up: it comes with the app. */
        val BACKUP_TABLES = listOf("foods", "entries", "weights", "exercise")

        /** API keys and Strava sign-in stay on the phone they were added on. */
        fun keepSetting(key: String) = key != "gemini_key" && !key.startsWith("strava_")
        fun keepData(key: String) = key == "strava_dismissed"
    }
}
