package com.expensetracker.app.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * Local SQLite database helper writing directly to `expense_tracker.db` on device storage.
 * Requires no external or local server.
 */
class ExpenseDatabaseHelper(context: Context) : SQLiteOpenHelper(
    context,
    DATABASE_NAME,
    null,
    DATABASE_VERSION
) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_TRANSACTIONS (
                $COL_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_TYPE TEXT NOT NULL CHECK($COL_TYPE IN ('EXPENSE', 'INCOME')),
                $COL_AMOUNT TEXT NOT NULL,
                $COL_TAG_OR_SOURCE TEXT NULL,
                $COL_NOTE TEXT NULL,
                $COL_CREATED_AT INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE INDEX IF NOT EXISTS idx_transactions_created_at
            ON $TABLE_TRANSACTIONS ($COL_CREATED_AT DESC)
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE INDEX IF NOT EXISTS idx_transactions_type_tag
            ON $TABLE_TRANSACTIONS ($COL_TYPE, $COL_TAG_OR_SOURCE)
            """.trimIndent()
        )
        createTagsTable(db)
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_USER_SETTINGS (
                $COL_ID INTEGER PRIMARY KEY CHECK($COL_ID = 1),
                $COL_USER_NAME TEXT NOT NULL DEFAULT '',
                $COL_CURRENCY_SYMBOL TEXT NOT NULL DEFAULT '₹',
                $COL_UPDATED_AT INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            INSERT OR IGNORE INTO $TABLE_USER_SETTINGS ($COL_ID, $COL_USER_NAME, $COL_CURRENCY_SYMBOL, $COL_UPDATED_AT)
            VALUES (1, '', '₹', 0)
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            createTagsTable(db)
            // Backfill any distinct expense tags recorded in version 1
            db.execSQL(
                """
                INSERT OR IGNORE INTO $TABLE_TAGS ($COL_TAG_NAME, $COL_USAGE_COUNT, $COL_LAST_USED_AT)
                SELECT TRIM($COL_TAG_OR_SOURCE), COUNT(*), MAX($COL_CREATED_AT)
                FROM $TABLE_TRANSACTIONS
                WHERE $COL_TYPE = 'EXPENSE'
                  AND $COL_TAG_OR_SOURCE IS NOT NULL
                  AND TRIM($COL_TAG_OR_SOURCE) != ''
                GROUP BY LOWER(TRIM($COL_TAG_OR_SOURCE))
                """.trimIndent()
            )
        }
    }

    private fun createTagsTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_TAGS (
                $COL_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_TAG_NAME TEXT NOT NULL COLLATE NOCASE UNIQUE,
                $COL_USAGE_COUNT INTEGER NOT NULL DEFAULT 1,
                $COL_LAST_USED_AT INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE INDEX IF NOT EXISTS idx_tags_usage
            ON $TABLE_TAGS ($COL_USAGE_COUNT DESC, $COL_LAST_USED_AT DESC)
            """.trimIndent()
        )
    }

    companion object {
        const val DATABASE_NAME = "expense_tracker.db"
        const val DATABASE_VERSION = 2

        const val TABLE_TRANSACTIONS = "transactions"
        const val COL_ID = "id"
        const val COL_TYPE = "type"
        const val COL_AMOUNT = "amount"
        const val COL_TAG_OR_SOURCE = "tag_or_source"
        const val COL_NOTE = "note"
        const val COL_CREATED_AT = "created_at"

        const val TABLE_TAGS = "tags"
        const val COL_TAG_NAME = "name"
        const val COL_USAGE_COUNT = "usage_count"
        const val COL_LAST_USED_AT = "last_used_at"

        const val TABLE_USER_SETTINGS = "user_settings"
        const val COL_USER_NAME = "user_name"
        const val COL_CURRENCY_SYMBOL = "currency_symbol"
        const val COL_UPDATED_AT = "updated_at"
    }
}
