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
        createAccountsTable(db)
        createTransactionsTable(db)
        createTagsTable(db)
        createCategoriesTable(db)
        createBudgetsTables(db)
        createRecurringTransactionsTable(db)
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

    private fun createAccountsTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_ACCOUNTS (
                $COL_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_SERIAL_NUMBER INTEGER NOT NULL UNIQUE,
                $COL_NAME TEXT NOT NULL COLLATE NOCASE UNIQUE,
                $COL_SHORT_NAME TEXT NOT NULL,
                $COL_IS_DEFAULT INTEGER NOT NULL DEFAULT 0,
                $COL_CREATED_AT INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            INSERT OR IGNORE INTO $TABLE_ACCOUNTS (
                $COL_ID, $COL_SERIAL_NUMBER, $COL_NAME, $COL_SHORT_NAME, $COL_IS_DEFAULT, $COL_CREATED_AT
            ) VALUES (1, 1, 'Main', 'MN', 1, 0)
            """.trimIndent()
        )
    }

    private fun createTransactionsTable(db: SQLiteDatabase, tableName: String = TABLE_TRANSACTIONS) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $tableName (
                $COL_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_TYPE TEXT NOT NULL CHECK($COL_TYPE IN ('EXPENSE', 'INCOME', 'TRANSFER')),
                $COL_AMOUNT TEXT NOT NULL,
                $COL_TAG_OR_SOURCE TEXT NULL,
                $COL_NOTE TEXT NULL,
                $COL_ACCOUNT_ID INTEGER NOT NULL DEFAULT 1,
                $COL_TARGET_ACCOUNT_ID INTEGER NULL,
                $COL_CREATED_AT INTEGER NOT NULL
            )
            """.trimIndent()
        )
        if (tableName == TABLE_TRANSACTIONS) {
            createTransactionIndexes(db)
        }
    }

    private fun createTransactionIndexes(db: SQLiteDatabase) {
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
        db.execSQL(
            """
            CREATE INDEX IF NOT EXISTS idx_transactions_account
            ON $TABLE_TRANSACTIONS ($COL_ACCOUNT_ID, $COL_TARGET_ACCOUNT_ID)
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
        if (oldVersion < 5) {
            createRecurringTransactionsTable(db)
        }
        if (oldVersion < 6) {
            createAccountsTable(db)
            ensureColumnExists(
                db = db,
                tableName = TABLE_RECURRING_TRANSACTIONS,
                columnName = COL_ACCOUNT_ID,
                columnDefinition = "INTEGER NOT NULL DEFAULT 1"
            )
            // Recreate transactions table to expand CHECK(type IN ('EXPENSE', 'INCOME', 'TRANSFER'))
            // and add account_id / target_account_id cleanly.
            val migrationTable = "${TABLE_TRANSACTIONS}_v6"
            db.execSQL("DROP TABLE IF EXISTS $migrationTable")
            createTransactionsTable(db, migrationTable)
            db.execSQL(
                """
                INSERT INTO $migrationTable (
                    $COL_ID, $COL_TYPE, $COL_AMOUNT, $COL_TAG_OR_SOURCE, $COL_NOTE, $COL_ACCOUNT_ID, $COL_TARGET_ACCOUNT_ID, $COL_CREATED_AT
                )
                SELECT $COL_ID, $COL_TYPE, $COL_AMOUNT, $COL_TAG_OR_SOURCE, $COL_NOTE, 1, NULL, $COL_CREATED_AT
                FROM $TABLE_TRANSACTIONS
                """.trimIndent()
            )
            db.execSQL("DROP TABLE $TABLE_TRANSACTIONS")
            db.execSQL("ALTER TABLE $migrationTable RENAME TO $TABLE_TRANSACTIONS")
            createTransactionIndexes(db)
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

    private fun createRecurringTransactionsTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_RECURRING_TRANSACTIONS (
                $COL_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_TITLE TEXT NOT NULL,
                $COL_TYPE TEXT NOT NULL CHECK($COL_TYPE IN ('EXPENSE', 'INCOME')),
                $COL_AMOUNT TEXT NOT NULL,
                $COL_INTERVAL_UNIT TEXT NOT NULL CHECK($COL_INTERVAL_UNIT IN ('DAILY', 'WEEKLY', 'MONTHLY', 'YEARLY')),
                $COL_INTERVAL_COUNT INTEGER NOT NULL DEFAULT 1,
                $COL_NEXT_DUE_DATE TEXT NOT NULL,
                $COL_LAST_REMINDED_DATE TEXT NULL,
                $COL_ACCOUNT_ID INTEGER NOT NULL DEFAULT 1,
                $COL_IS_ACTIVE INTEGER NOT NULL DEFAULT 1,
                $COL_CREATED_AT INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    companion object {
        const val DATABASE_NAME = "expense_tracker.db"
        const val DATABASE_VERSION = 6

        const val TABLE_ACCOUNTS = "accounts"
        const val COL_SERIAL_NUMBER = "serial_number"
        const val COL_NAME = "name"
        const val COL_SHORT_NAME = "short_name"
        const val COL_IS_DEFAULT = "is_default"

        const val TABLE_TRANSACTIONS = "transactions"
        const val COL_ID = "id"
        const val COL_TYPE = "type"
        const val COL_AMOUNT = "amount"
        const val COL_TAG_OR_SOURCE = "tag_or_source"
        const val COL_NOTE = "note"
        const val COL_ACCOUNT_ID = "account_id"
        const val COL_TARGET_ACCOUNT_ID = "target_account_id"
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

        const val TABLE_RECURRING_TRANSACTIONS = "recurring_transactions"
        const val COL_TITLE = "title"
        const val COL_INTERVAL_UNIT = "interval_unit"
        const val COL_INTERVAL_COUNT = "interval_count"
        const val COL_NEXT_DUE_DATE = "next_due_date"
        const val COL_LAST_REMINDED_DATE = "last_reminded_date"
        const val COL_IS_ACTIVE = "is_active"
    }
}
