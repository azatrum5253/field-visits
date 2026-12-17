package com.example.fieldvisits

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Small SQLite store: visits are committed locally before any sync is attempted. */
class VisitDatabase(context: Context) : SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {

    override fun onCreate(database: SQLiteDatabase) {
        database.execSQL(
            """CREATE TABLE $TABLE_VISITS (
                $COLUMN_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COLUMN_SHOP TEXT NOT NULL,
                $COLUMN_OUTCOME TEXT NOT NULL,
                $COLUMN_NOTE TEXT NOT NULL DEFAULT '',
                $COLUMN_CREATED_AT INTEGER NOT NULL,
                $COLUMN_SYNCED INTEGER NOT NULL DEFAULT 0,
                $COLUMN_ATTEMPTS INTEGER NOT NULL DEFAULT 0
            )""".trimIndent()
        )
    }

    override fun onUpgrade(database: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // No released schema migration is needed for this take-home app.
    }

    /** Inserts and returns the new visit ID. The row starts pending sync. */
    fun insertVisit(shopName: String, outcome: String, note: String, createdAt: Long): Long {
        val values = ContentValues().apply {
            put(COLUMN_SHOP, shopName)
            put(COLUMN_OUTCOME, outcome)
            put(COLUMN_NOTE, note)
            put(COLUMN_CREATED_AT, createdAt)
            put(COLUMN_SYNCED, 0)
            put(COLUMN_ATTEMPTS, 0)
        }
        return writableDatabase.insertOrThrow(TABLE_VISITS, null, values)
    }

    /** Returns today's visits newest first, using the device's local calendar date. */
    fun getTodayVisits(): List<Visit> {
        val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val today = dateFormat.format(Date())
        val start = dateFormat.parse(today)?.time ?: return emptyList()
        val endCalendar = Calendar.getInstance().apply { timeInMillis = start; add(Calendar.DAY_OF_YEAR, 1) }
        val end = endCalendar.timeInMillis
        return readableDatabase.query(
            TABLE_VISITS, null, "$COLUMN_CREATED_AT >= ? AND $COLUMN_CREATED_AT < ?",
            arrayOf(start.toString(), end.toString()), null, null, "$COLUMN_CREATED_AT DESC"
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(cursor.toVisit())
            }
        }
    }

    /** Returns all visits waiting to sync, oldest first. */
    fun getPendingVisits(): List<Visit> = readableDatabase.query(
        TABLE_VISITS, null, "$COLUMN_SYNCED = 0", null, null, null, "$COLUMN_CREATED_AT ASC"
    ).use { cursor ->
        buildList {
            while (cursor.moveToNext()) add(cursor.toVisit())
        }
    }

    /** Records an attempt and marks the row synced if the stub accepted it. */
    fun recordSyncAttempt(visitId: Long, succeeded: Boolean) {
        writableDatabase.execSQL(
            "UPDATE $TABLE_VISITS SET $COLUMN_ATTEMPTS = $COLUMN_ATTEMPTS + 1, " +
                "$COLUMN_SYNCED = ? WHERE $COLUMN_ID = ?",
            arrayOf(if (succeeded) 1 else 0, visitId)
        )
    }

    private fun android.database.Cursor.toVisit(): Visit = Visit(
        id = getLong(getColumnIndexOrThrow(COLUMN_ID)),
        shopName = getString(getColumnIndexOrThrow(COLUMN_SHOP)) ?: "",
        outcome = getString(getColumnIndexOrThrow(COLUMN_OUTCOME)) ?: "",
        note = getString(getColumnIndexOrThrow(COLUMN_NOTE)) ?: "",
        createdAt = getLong(getColumnIndexOrThrow(COLUMN_CREATED_AT)),
        synced = getInt(getColumnIndexOrThrow(COLUMN_SYNCED)) == 1,
        attempts = getInt(getColumnIndexOrThrow(COLUMN_ATTEMPTS))
    )

    companion object {
        private const val DATABASE_NAME = "field_visits.db"
        private const val DATABASE_VERSION = 1
        private const val TABLE_VISITS = "visits"
        private const val COLUMN_ID = "id"
        private const val COLUMN_SHOP = "shop_name"
        private const val COLUMN_OUTCOME = "outcome"
        private const val COLUMN_NOTE = "note"
        private const val COLUMN_CREATED_AT = "created_at"
        private const val COLUMN_SYNCED = "synced"
        private const val COLUMN_ATTEMPTS = "attempts"
    }
}
