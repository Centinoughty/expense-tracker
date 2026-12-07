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
        createCategoriesTable(db)
        createBudgetsTables(db)
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_USER_SETTINGS (
                $COL_ID INTEGER PRIMARY KEY CHECK($COL_ID = 1),
                $COL_USER_NAME TEXT NOT NULL DEFAULT '',
                $COL_PHONE_NUMBER TEXT NOT NULL DEFAULT '',
                $COL_CURRENCY_SYMBOL TEXT NOT NULL DEFAULT '₹',
                $COL_PROFILE_IMAGE_PATH TEXT NOT NULL DEFAULT '',
                $COL_UPDATED_AT INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            INSERT OR IGNORE INTO $TABLE_USER_SETTINGS (
                $COL_ID, $COL_USER_NAME, $COL_PHONE_NUMBER, $COL_CURRENCY_SYMBOL, $COL_PROFILE_IMAGE_PATH, $COL_UPDATED_AT
            ) VALUES (1, '', '', '₹', '', 0)
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            createTagsTable(db)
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
        if (oldVersion < 3) {
            createCategoriesTable(db)
            createBudgetsTables(db)
            ensureColumnExists(
                db = db,
                tableName = TABLE_USER_SETTINGS,
                columnName = COL_PHONE_NUMBER,
                columnDefinition = "TEXT NOT NULL DEFAULT ''"
            )

            // Migrate existing expense tags and income sources into separate categories
            db.execSQL(
                """
                INSERT OR IGNORE INTO $TABLE_CATEGORIES ($COL_CATEGORY_NAME, $COL_TYPE, $COL_CREATED_AT)
                SELECT TRIM($COL_TAG_NAME), 'EXPENSE', $COL_LAST_USED_AT
                FROM $TABLE_TAGS
                WHERE TRIM($COL_TAG_NAME) != ''
                """.trimIndent()
            )
            db.execSQL(
                """
                INSERT OR IGNORE INTO $TABLE_CATEGORIES ($COL_CATEGORY_NAME, $COL_TYPE, $COL_CREATED_AT)
                SELECT TRIM($COL_TAG_OR_SOURCE), $COL_TYPE, MAX($COL_CREATED_AT)
                FROM $TABLE_TRANSACTIONS
                WHERE $COL_TAG_OR_SOURCE IS NOT NULL
                  AND TRIM($COL_TAG_OR_SOURCE) != ''
                GROUP BY $COL_TYPE, LOWER(TRIM($COL_TAG_OR_SOURCE))
                """.trimIndent()
            )
        }
        if (oldVersion < 4) {
            ensureColumnExists(
                db = db,
                tableName = TABLE_USER_SETTINGS,
                columnName = COL_PROFILE_IMAGE_PATH,
                columnDefinition = "TEXT NOT NULL DEFAULT ''"
            )
        }
    }

    private fun ensureColumnExists(
        db: SQLiteDatabase,
        tableName: String,
        columnName: String,
        columnDefinition: String
    ) {
        val exists = db.rawQuery("PRAGMA table_info($tableName)", null).use { cursor ->
            val nameIdx = cursor.getColumnIndex("name")
            var found = false
            while (cursor.moveToNext()) {
                if (nameIdx >= 0 && cursor.getString(nameIdx) == columnName) {
                    found = true
                    break
                }
            }
            found
        }
        if (!exists) {
            db.execSQL("ALTER TABLE $tableName ADD COLUMN $columnName $columnDefinition")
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

    private fun createCategoriesTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_CATEGORIES (
                $COL_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_CATEGORY_NAME TEXT NOT NULL COLLATE NOCASE,
                $COL_TYPE TEXT NOT NULL CHECK($COL_TYPE IN ('EXPENSE', 'INCOME')),
                $COL_CREATED_AT INTEGER NOT NULL,
                UNIQUE($COL_CATEGORY_NAME, $COL_TYPE)
            )
            """.trimIndent()
        )
    }

    private fun createBudgetsTables(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_BUDGETS (
                $COL_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_BUDGET_KEY TEXT NOT NULL UNIQUE,
                $COL_CATEGORY_NAME TEXT NULL,
                $COL_MONTHLY_LIMIT TEXT NOT NULL,
                $COL_UPDATED_AT INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_BUDGET_ALERTS (
                $COL_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_MONTH_KEY TEXT NOT NULL,
                $COL_ALERT_KEY TEXT NOT NULL,
                $COL_CREATED_AT INTEGER NOT NULL,
                UNIQUE($COL_MONTH_KEY, $COL_ALERT_KEY)
            )
            """.trimIndent()
        )
    }

    companion object {
        const val DATABASE_NAME = "expense_tracker.db"
        const val DATABASE_VERSION = 4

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

        const val TABLE_CATEGORIES = "categories"
        const val COL_CATEGORY_NAME = "name"

        const val TABLE_BUDGETS = "budgets"
        const val COL_BUDGET_KEY = "budget_key"
        const val COL_MONTHLY_LIMIT = "monthly_limit"

        const val TABLE_BUDGET_ALERTS = "budget_alerts_sent"
        const val COL_MONTH_KEY = "month_key"
        const val COL_ALERT_KEY = "alert_key"

        const val TABLE_USER_SETTINGS = "user_settings"
        const val COL_USER_NAME = "user_name"
        const val COL_PHONE_NUMBER = "phone_number"
        const val COL_CURRENCY_SYMBOL = "currency_symbol"
        const val COL_PROFILE_IMAGE_PATH = "profile_image_path"
        const val COL_UPDATED_AT = "updated_at"
    }
}
