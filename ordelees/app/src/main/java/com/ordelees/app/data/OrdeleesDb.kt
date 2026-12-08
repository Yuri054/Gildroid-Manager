package com.ordelees.app.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * Everything the app keeps:
 * - usda: the bundled USDA food list, copied in from assets on first use
 * - foods: foods the user made, and products they saved
 * - entries: what was eaten, with a copy of the food as it was then
 * - weights: one weight per day
 * - exercise: activities typed in or synced from Strava
 */
class OrdeleesDb(context: Context) : SQLiteOpenHelper(context, "ordelees.db", null, 1) {
    override fun onConfigure(db: SQLiteDatabase) {
        db.enableWriteAheadLogging()
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE usda (id INTEGER PRIMARY KEY, search TEXT NOT NULL, line TEXT NOT NULL)")
        db.execSQL(
            """CREATE TABLE foods (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                key TEXT NOT NULL UNIQUE,
                search TEXT NOT NULL,
                barcode TEXT,
                json TEXT NOT NULL,
                updated INTEGER NOT NULL)""",
        )
        db.execSQL("CREATE INDEX foods_barcode ON foods(barcode)")
        db.execSQL(
            """CREATE TABLE entries (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                day INTEGER NOT NULL,
                meal INTEGER NOT NULL,
                food_key TEXT NOT NULL,
                food TEXT NOT NULL,
                amount REAL NOT NULL,
                unit TEXT NOT NULL,
                n TEXT NOT NULL,
                kcal REAL NOT NULL)""",
        )
        db.execSQL("CREATE INDEX entries_day ON entries(day)")
        db.execSQL("CREATE INDEX entries_food ON entries(food_key, id)")
        db.execSQL("CREATE TABLE weights (day INTEGER PRIMARY KEY, kg REAL NOT NULL)")
        db.execSQL(
            """CREATE TABLE exercise (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                day INTEGER NOT NULL,
                name TEXT NOT NULL,
                kcal REAL NOT NULL,
                minutes INTEGER,
                strava_id INTEGER UNIQUE)""",
        )
        db.execSQL("CREATE INDEX exercise_day ON exercise(day)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
}
