package com.expensetracker.app.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.expensetracker.core.validation.InputValidator

/**
 * Local SQLite database helper writing directly to `expense_tracker.db` on device storage.
 * Requires no external or local server.
 */
class ExpenseDatabaseHelper(
    context: Context,
    databaseName: String = DATABASE_NAME
) : SQLiteOpenHelper(
    context,
    databaseName,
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
        createDebtTables(db)
        createCreditCardRemindersTable(db)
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
                $COL_IS_ACTIVE INTEGER NOT NULL DEFAULT 1,
                $COL_IS_DEBT INTEGER NOT NULL DEFAULT 0,
                $COL_IS_CREDIT_CARD INTEGER NOT NULL DEFAULT 0,
                $COL_CREDIT_LIMIT TEXT NULL,
                $COL_BILLING_DAY INTEGER NULL,
                $COL_SETTLEMENT_DAY INTEGER NULL,
                $COL_PLANNED_SETTLEMENT_ACCOUNT_ID INTEGER NULL,
                $COL_CREATED_AT INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            INSERT OR IGNORE INTO $TABLE_ACCOUNTS (
                $COL_ID, $COL_SERIAL_NUMBER, $COL_NAME, $COL_SHORT_NAME, $COL_IS_DEFAULT, $COL_IS_ACTIVE, $COL_IS_DEBT, $COL_IS_CREDIT_CARD, $COL_CREATED_AT
            ) VALUES (1, 1, 'Main', 'MN', 1, 1, 0, 0, 0)
            """.trimIndent()
        )
        ensureBuiltInDebtAccount(db)
    }

    private fun ensureBuiltInDebtAccount(db: SQLiteDatabase) {
        val hasDebt = db.rawQuery(
            "SELECT COUNT(*) FROM $TABLE_ACCOUNTS WHERE $COL_IS_DEBT = 1",
            null
        ).use { c -> if (c.moveToFirst()) c.getInt(0) > 0 else false }
        if (!hasDebt) {
            val debtNameExists = db.rawQuery(
                "SELECT COUNT(*) FROM $TABLE_ACCOUNTS WHERE LOWER($COL_NAME) = 'debt account'",
                null
            ).use { c -> if (c.moveToFirst()) c.getInt(0) > 0 else false }
            val resolvedName = if (debtNameExists) "Built-in Debt Account" else "Debt Account"
            db.execSQL(
                """
                INSERT OR IGNORE INTO $TABLE_ACCOUNTS (
                    $COL_SERIAL_NUMBER, $COL_NAME, $COL_SHORT_NAME, $COL_IS_DEFAULT, $COL_IS_ACTIVE, $COL_IS_DEBT, $COL_CREATED_AT
                ) VALUES (0, ?, 'DEBT', 0, 1, 1, 0)
                """.trimIndent(),
                arrayOf(resolvedName)
            )
        }
    }

    private fun createTransactionsTable(db: SQLiteDatabase, tableName: String = TABLE_TRANSACTIONS) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $tableName (
                $COL_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_TYPE TEXT NOT NULL CHECK($COL_TYPE IN ('EXPENSE', 'INCOME', 'TRANSFER', 'DEBT_REPAYMENT', 'DEBT_LENDING', 'DEBT_COLLECTION', 'DEBT_BORROWING', 'CREDIT_CARD_SETTLEMENT')),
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
            CREATE INDEX IF NOT EXISTS idx_transactions_created_id
            ON $TABLE_TRANSACTIONS ($COL_CREATED_AT DESC, $COL_ID DESC)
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
            // Recreate transactions table to expand CHECK(type IN ('EXPENSE', 'INCOME', 'TRANSFER', 'DEBT_REPAYMENT'))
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
        if (oldVersion < 7) {
            ensureColumnExists(
                db = db,
                tableName = TABLE_ACCOUNTS,
                columnName = COL_IS_ACTIVE,
                columnDefinition = "INTEGER NOT NULL DEFAULT 1"
            )
            ensureColumnExists(
                db = db,
                tableName = TABLE_ACCOUNTS,
                columnName = COL_IS_DEBT,
                columnDefinition = "INTEGER NOT NULL DEFAULT 0"
            )
            ensureBuiltInDebtAccount(db)
            createDebtTables(db)

            if (oldVersion in 6 until 8) {
                // v8 handles the full transactions table CHECK expansion below
            }
        }
        if (oldVersion < 8) {
            ensureColumnExists(
                db = db,
                tableName = TABLE_DEBT_BORROWINGS,
                columnName = COL_DIRECTION,
                columnDefinition = "TEXT NOT NULL DEFAULT 'BORROWED'"
            )
            ensureColumnExists(
                db = db,
                tableName = TABLE_DEBT_BORROWINGS,
                columnName = COL_ACCOUNT_ID,
                columnDefinition = "INTEGER NULL"
            )
            ensureColumnExists(
                db = db,
                tableName = TABLE_DEBT_BORROWINGS,
                columnName = COL_LENDING_TRANSACTION_ID,
                columnDefinition = "INTEGER NULL"
            )
            normalizeStoredCategoriesAndTags(db)
        }
        if (oldVersion < 9) {
            ensureColumnExists(
                db = db,
                tableName = TABLE_ACCOUNTS,
                columnName = COL_IS_CREDIT_CARD,
                columnDefinition = "INTEGER NOT NULL DEFAULT 0"
            )
            ensureColumnExists(
                db = db,
                tableName = TABLE_ACCOUNTS,
                columnName = COL_CREDIT_LIMIT,
                columnDefinition = "TEXT NULL"
            )
            ensureColumnExists(
                db = db,
                tableName = TABLE_ACCOUNTS,
                columnName = COL_BILLING_DAY,
                columnDefinition = "INTEGER NULL"
            )
            ensureColumnExists(
                db = db,
                tableName = TABLE_ACCOUNTS,
                columnName = COL_SETTLEMENT_DAY,
                columnDefinition = "INTEGER NULL"
            )
            ensureColumnExists(
                db = db,
                tableName = TABLE_ACCOUNTS,
                columnName = COL_PLANNED_SETTLEMENT_ACCOUNT_ID,
                columnDefinition = "INTEGER NULL"
            )
            createCreditCardRemindersTable(db)
        }
        if (oldVersion < 10) {
            recreateTransactionsTable(db, "v10")
        }
        if (oldVersion < 11) {
            db.execSQL(
                """
                CREATE INDEX IF NOT EXISTS idx_transactions_created_id
                ON $TABLE_TRANSACTIONS ($COL_CREATED_AT DESC, $COL_ID DESC)
                """.trimIndent()
            )
        }
    }

    private fun recreateTransactionsTable(db: SQLiteDatabase, versionSuffix: String) {
        val migrationTable = "${TABLE_TRANSACTIONS}_$versionSuffix"
        db.execSQL("DROP TABLE IF EXISTS $migrationTable")
        createTransactionsTable(db, migrationTable)
        db.execSQL(
            """
            INSERT INTO $migrationTable (
                $COL_ID, $COL_TYPE, $COL_AMOUNT, $COL_TAG_OR_SOURCE, $COL_NOTE, $COL_ACCOUNT_ID, $COL_TARGET_ACCOUNT_ID, $COL_CREATED_AT
            )
            SELECT $COL_ID, $COL_TYPE, $COL_AMOUNT, $COL_TAG_OR_SOURCE, $COL_NOTE, $COL_ACCOUNT_ID, $COL_TARGET_ACCOUNT_ID, $COL_CREATED_AT
            FROM $TABLE_TRANSACTIONS
            """.trimIndent()
        )
        db.execSQL("DROP TABLE $TABLE_TRANSACTIONS")
        db.execSQL("ALTER TABLE $migrationTable RENAME TO $TABLE_TRANSACTIONS")
        createTransactionIndexes(db)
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

    private fun normalizeStoredCategoriesAndTags(db: SQLiteDatabase) {
        data class RawCat(val id: Long, val name: String, val type: String, val createdAt: Long)
        val cats = mutableListOf<RawCat>()
        db.rawQuery(
            "SELECT $COL_ID, $COL_CATEGORY_NAME, $COL_TYPE, $COL_CREATED_AT FROM $TABLE_CATEGORIES",
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                cats.add(RawCat(cursor.getLong(0), cursor.getString(1), cursor.getString(2), cursor.getLong(3)))
            }
        }
        val seenCats = HashSet<String>()
        for (c in cats) {
            val norm = InputValidator.normalizeCategoryName(c.name)
            val key = "${c.type}:$norm"
            if (norm.isEmpty() || !seenCats.add(key)) {
                db.delete(TABLE_CATEGORIES, "$COL_ID = ?", arrayOf(c.id.toString()))
            } else if (norm != c.name) {
                val values = ContentValues().apply { put(COL_CATEGORY_NAME, norm) }
                db.update(TABLE_CATEGORIES, values, "$COL_ID = ?", arrayOf(c.id.toString()))
            }
        }

        data class RawTag(val id: Long, val name: String)
        val tags = mutableListOf<RawTag>()
        db.rawQuery("SELECT $COL_ID, $COL_TAG_NAME FROM $TABLE_TAGS", null).use { cursor ->
            while (cursor.moveToNext()) {
                tags.add(RawTag(cursor.getLong(0), cursor.getString(1)))
            }
        }
        val seenTags = HashSet<String>()
        for (t in tags) {
            val norm = InputValidator.normalizeCategoryName(t.name)
            if (norm.isEmpty() || !seenTags.add(norm)) {
                db.delete(TABLE_TAGS, "$COL_ID = ?", arrayOf(t.id.toString()))
            } else if (norm != t.name) {
                val values = ContentValues().apply { put(COL_TAG_NAME, norm) }
                db.update(TABLE_TAGS, values, "$COL_ID = ?", arrayOf(t.id.toString()))
            }
        }

        // Normalize EXPENSE / INCOME transaction tags cleanly
        val txToNorm = mutableListOf<Pair<Long, String>>()
        db.rawQuery(
            "SELECT $COL_ID, $COL_TAG_OR_SOURCE FROM $TABLE_TRANSACTIONS WHERE $COL_TYPE IN ('EXPENSE', 'INCOME') AND $COL_TAG_OR_SOURCE IS NOT NULL",
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                txToNorm.add(cursor.getLong(0) to cursor.getString(1))
            }
        }
        for ((txId, rawTag) in txToNorm) {
            val norm = InputValidator.normalizeCategoryName(rawTag)
            if (norm != rawTag) {
                val values = ContentValues().apply {
                    if (norm.isEmpty()) putNull(COL_TAG_OR_SOURCE) else put(COL_TAG_OR_SOURCE, norm)
                }
                db.update(TABLE_TRANSACTIONS, values, "$COL_ID = ?", arrayOf(txId.toString()))
            }
        }
    }

    private fun createDebtTables(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_DEBT_BORROWINGS (
                $COL_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_DIRECTION TEXT NOT NULL DEFAULT 'BORROWED' CHECK($COL_DIRECTION IN ('BORROWED', 'LENT')),
                $COL_SOURCE_NAME TEXT NOT NULL,
                $COL_AMOUNT TEXT NOT NULL,
                $COL_BORROW_DATE TEXT NOT NULL,
                $COL_DUE_DATE TEXT NULL,
                $COL_NOTE TEXT NULL,
                $COL_ACCOUNT_ID INTEGER NULL,
                $COL_LENDING_TRANSACTION_ID INTEGER NULL,
                $COL_IS_SETTLED INTEGER NOT NULL DEFAULT 0,
                $COL_SETTLED_AT INTEGER NULL,
                $COL_CREATED_AT INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_DEBT_REPAYMENTS (
                $COL_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_BORROWING_ID INTEGER NOT NULL,
                $COL_ACCOUNT_ID INTEGER NOT NULL,
                $COL_AMOUNT TEXT NOT NULL,
                $COL_REPAYMENT_DATE TEXT NOT NULL,
                $COL_NOTE TEXT NULL,
                $COL_TRANSACTION_ID INTEGER NULL,
                $COL_CREATED_AT INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    private fun createCreditCardRemindersTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_CREDIT_CARD_REMINDERS (
                $COL_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_ACCOUNT_ID INTEGER NOT NULL,
                $COL_SETTLEMENT_DATE TEXT NOT NULL,
                $COL_DAYS_BEFORE INTEGER NOT NULL,
                $COL_CREATED_AT INTEGER NOT NULL,
                UNIQUE($COL_ACCOUNT_ID, $COL_SETTLEMENT_DATE, $COL_DAYS_BEFORE)
            )
            """.trimIndent()
        )
    }

    companion object {
        const val DATABASE_NAME = "expense_tracker.db"
        const val DATABASE_VERSION = 11

        const val TABLE_ACCOUNTS = "accounts"
        const val COL_SERIAL_NUMBER = "serial_number"
        const val COL_NAME = "name"
        const val COL_SHORT_NAME = "short_name"
        const val COL_IS_DEFAULT = "is_default"
        const val COL_IS_DEBT = "is_debt"
        const val COL_IS_CREDIT_CARD = "is_credit_card"
        const val COL_CREDIT_LIMIT = "credit_limit"
        const val COL_BILLING_DAY = "billing_day"
        const val COL_SETTLEMENT_DAY = "settlement_day"
        const val COL_PLANNED_SETTLEMENT_ACCOUNT_ID = "planned_settlement_account_id"

        const val TABLE_CREDIT_CARD_REMINDERS = "credit_card_reminders_sent"
        const val COL_SETTLEMENT_DATE = "settlement_date"
        const val COL_DAYS_BEFORE = "days_before"

        const val TABLE_DEBT_BORROWINGS = "debt_borrowings"
        const val COL_DIRECTION = "direction"
        const val COL_SOURCE_NAME = "source_name"
        const val COL_BORROW_DATE = "borrow_date"
        const val COL_DUE_DATE = "due_date"
        const val COL_LENDING_TRANSACTION_ID = "lending_transaction_id"
        const val COL_IS_SETTLED = "is_settled"
        const val COL_SETTLED_AT = "settled_at"

        const val TABLE_DEBT_REPAYMENTS = "debt_repayments"
        const val COL_BORROWING_ID = "borrowing_id"
        const val COL_REPAYMENT_DATE = "repayment_date"
        const val COL_TRANSACTION_ID = "transaction_id"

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
