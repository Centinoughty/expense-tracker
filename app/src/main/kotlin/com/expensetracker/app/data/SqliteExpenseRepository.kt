package com.expensetracker.app.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import com.expensetracker.core.analytics.BudgetAlertEvaluator
import com.expensetracker.core.data.ExpenseRepository
import com.expensetracker.core.model.Budget
import com.expensetracker.core.model.Category
import com.expensetracker.core.model.LocalDatabaseInfo
import com.expensetracker.core.model.Transaction
import com.expensetracker.core.model.TransactionPage
import com.expensetracker.core.model.TransactionType
import com.expensetracker.core.model.UserSettings
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.time.Instant

/**
 * Local file-backed SQLite implementation of [ExpenseRepository].
 * Persists transactions, categories, budgets, and settings into `expense_tracker.db`.
 */
class SqliteExpenseRepository(
    private val context: Context,
    private val dbHelper: ExpenseDatabaseHelper = ExpenseDatabaseHelper(context),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : ExpenseRepository {

    override suspend fun initialize(): Result<LocalDatabaseInfo> = withContext(ioDispatcher) {
        runCatching {
            val db = dbHelper.writableDatabase
            val path = db.path ?: context.getDatabasePath(ExpenseDatabaseHelper.DATABASE_NAME).absolutePath
            LocalDatabaseInfo(
                fileName = ExpenseDatabaseHelper.DATABASE_NAME,
                filePath = path,
                isReady = true
            )
        }
    }

    override suspend fun addExpense(
        amount: BigDecimal,
        tag: String?,
        note: String?
    ): Result<Transaction> = insertTransaction(
        type = TransactionType.EXPENSE,
        amount = amount,
        tagOrSource = tag?.trim()?.takeIf { it.isNotEmpty() },
        note = note?.trim()?.takeIf { it.isNotEmpty() }
    )

    override suspend fun addIncome(
        amount: BigDecimal,
        source: String,
        note: String?
    ): Result<Transaction> = insertTransaction(
        type = TransactionType.INCOME,
        amount = amount,
        tagOrSource = source.trim(),
        note = note?.trim()?.takeIf { it.isNotEmpty() }
    )

    private suspend fun insertTransaction(
        type: TransactionType,
        amount: BigDecimal,
        tagOrSource: String?,
        note: String?
    ): Result<Transaction> = withContext(ioDispatcher) {
        runCatching {
            val now = Instant.now()
            val epochMs = now.toEpochMilli()
            val db = dbHelper.writableDatabase

            db.beginTransaction()
            try {
                val values = ContentValues().apply {
                    put(ExpenseDatabaseHelper.COL_TYPE, type.name)
                    put(ExpenseDatabaseHelper.COL_AMOUNT, amount.toPlainString())
                    if (tagOrSource != null) {
                        put(ExpenseDatabaseHelper.COL_TAG_OR_SOURCE, tagOrSource)
                    } else {
                        putNull(ExpenseDatabaseHelper.COL_TAG_OR_SOURCE)
                    }
                    if (note != null) {
                        put(ExpenseDatabaseHelper.COL_NOTE, note)
                    } else {
                        putNull(ExpenseDatabaseHelper.COL_NOTE)
                    }
                    put(ExpenseDatabaseHelper.COL_CREATED_AT, epochMs)
                }

                val id = db.insertOrThrow(
                    ExpenseDatabaseHelper.TABLE_TRANSACTIONS,
                    null,
                    values
                )

                if (tagOrSource != null) {
                    if (type == TransactionType.EXPENSE) {
                        upsertTag(db, tagOrSource, epochMs)
                    }
                    ensureCategoryExists(db, tagOrSource, type, epochMs)
                }

                db.setTransactionSuccessful()

                Transaction(
                    id = id,
                    type = type,
                    amount = amount,
                    tagOrSource = tagOrSource,
                    note = note,
                    createdAt = now
                )
            } finally {
                db.endTransaction()
            }
        }
    }

    private fun upsertTag(db: SQLiteDatabase, tagName: String, timestampMs: Long) {
        db.execSQL(
            """
            INSERT INTO ${ExpenseDatabaseHelper.TABLE_TAGS} (
                ${ExpenseDatabaseHelper.COL_TAG_NAME},
                ${ExpenseDatabaseHelper.COL_USAGE_COUNT},
                ${ExpenseDatabaseHelper.COL_LAST_USED_AT}
            ) VALUES (?, 1, ?)
            ON CONFLICT(${ExpenseDatabaseHelper.COL_TAG_NAME}) DO UPDATE SET
                ${ExpenseDatabaseHelper.COL_USAGE_COUNT} = ${ExpenseDatabaseHelper.COL_USAGE_COUNT} + 1,
                ${ExpenseDatabaseHelper.COL_LAST_USED_AT} = excluded.${ExpenseDatabaseHelper.COL_LAST_USED_AT}
            """.trimIndent(),
            arrayOf(tagName, timestampMs)
        )
    }

    private fun ensureCategoryExists(
        db: SQLiteDatabase,
        name: String,
        type: TransactionType,
        timestampMs: Long
    ) {
        db.execSQL(
            """
            INSERT OR IGNORE INTO ${ExpenseDatabaseHelper.TABLE_CATEGORIES} (
                ${ExpenseDatabaseHelper.COL_CATEGORY_NAME},
                ${ExpenseDatabaseHelper.COL_TYPE},
                ${ExpenseDatabaseHelper.COL_CREATED_AT}
            ) VALUES (?, ?, ?)
            """.trimIndent(),
            arrayOf(name, type.name, timestampMs)
        )
    }

    override suspend fun getTransactionsPage(
        page: Int,
        pageSize: Int,
        typeFilter: TransactionType?,
        searchQuery: String?,
        startInclusive: Instant?,
        endExclusive: Instant?
    ): Result<TransactionPage> = withContext(ioDispatcher) {
        runCatching {
            val safePage = page.coerceAtLeast(0)
            val safePageSize = pageSize.coerceIn(1, 200)
            val offset = safePage * safePageSize

            val clauses = mutableListOf<String>()
            val args = mutableListOf<String>()

            if (typeFilter != null) {
                clauses.add("${ExpenseDatabaseHelper.COL_TYPE} = ?")
                args.add(typeFilter.name)
            }

            if (startInclusive != null) {
                clauses.add("${ExpenseDatabaseHelper.COL_CREATED_AT} >= ?")
                args.add(startInclusive.toEpochMilli().toString())
            }

            if (endExclusive != null) {
                clauses.add("${ExpenseDatabaseHelper.COL_CREATED_AT} < ?")
                args.add(endExclusive.toEpochMilli().toString())
            }

            val trimmedSearch = searchQuery?.trim().orEmpty()
            if (trimmedSearch.isNotEmpty()) {
                val pattern = "%${trimmedSearch.lowercase()}%"
                clauses.add(
                    "(LOWER(COALESCE(${ExpenseDatabaseHelper.COL_TAG_OR_SOURCE}, '')) LIKE ? OR LOWER(COALESCE(${ExpenseDatabaseHelper.COL_NOTE}, '')) LIKE ? OR ${ExpenseDatabaseHelper.COL_AMOUNT} LIKE ?)"
                )
                args.add(pattern)
                args.add(pattern)
                args.add(pattern)
            }

            val whereSql = if (clauses.isEmpty()) "" else "WHERE ${clauses.joinToString(" AND ")}"
            val db = dbHelper.readableDatabase

            val totalCount = db.rawQuery(
                "SELECT COUNT(*) FROM ${ExpenseDatabaseHelper.TABLE_TRANSACTIONS} $whereSql",
                args.toTypedArray()
            ).use { cursor ->
                if (cursor.moveToFirst()) cursor.getInt(0) else 0
            }

            val queryArgs = args + listOf((safePageSize + 1).toString(), offset.toString())
            val pageSql = """
                SELECT ${ExpenseDatabaseHelper.COL_ID},
                       ${ExpenseDatabaseHelper.COL_TYPE},
                       ${ExpenseDatabaseHelper.COL_AMOUNT},
                       ${ExpenseDatabaseHelper.COL_TAG_OR_SOURCE},
                       ${ExpenseDatabaseHelper.COL_NOTE},
                       ${ExpenseDatabaseHelper.COL_CREATED_AT}
                FROM ${ExpenseDatabaseHelper.TABLE_TRANSACTIONS}
                $whereSql
                ORDER BY ${ExpenseDatabaseHelper.COL_CREATED_AT} DESC, ${ExpenseDatabaseHelper.COL_ID} DESC
                LIMIT ? OFFSET ?
            """.trimIndent()

            val rows = mutableListOf<Transaction>()
            db.rawQuery(pageSql, queryArgs.toTypedArray()).use { cursor ->
                while (cursor.moveToNext()) {
                    rows.add(cursor.toTransaction())
                }
            }

            val hasMore = rows.size > safePageSize
            val items = if (hasMore) rows.take(safePageSize) else rows

            TransactionPage(
                items = items,
                page = safePage,
                pageSize = safePageSize,
                hasMore = hasMore,
                totalCount = totalCount
            )
        }
    }

    override suspend fun getTransactionsInRange(
        startInclusive: Instant,
        endExclusive: Instant,
        pageSize: Int
    ): Result<List<Transaction>> = withContext(ioDispatcher) {
        runCatching {
            val safePageSize = pageSize.coerceIn(1, 500)
            val startMs = startInclusive.toEpochMilli().toString()
            val endMs = endExclusive.toEpochMilli().toString()
            val db = dbHelper.readableDatabase

            val sql = """
                SELECT ${ExpenseDatabaseHelper.COL_ID},
                       ${ExpenseDatabaseHelper.COL_TYPE},
                       ${ExpenseDatabaseHelper.COL_AMOUNT},
                       ${ExpenseDatabaseHelper.COL_TAG_OR_SOURCE},
                       ${ExpenseDatabaseHelper.COL_NOTE},
                       ${ExpenseDatabaseHelper.COL_CREATED_AT}
                FROM ${ExpenseDatabaseHelper.TABLE_TRANSACTIONS}
                WHERE ${ExpenseDatabaseHelper.COL_CREATED_AT} >= ?
                  AND ${ExpenseDatabaseHelper.COL_CREATED_AT} < ?
                ORDER BY ${ExpenseDatabaseHelper.COL_CREATED_AT} DESC, ${ExpenseDatabaseHelper.COL_ID} DESC
                LIMIT ? OFFSET ?
            """.trimIndent()

            val collected = mutableListOf<Transaction>()
            var offset = 0
            while (true) {
                var batchCount = 0
                db.rawQuery(
                    sql,
                    arrayOf(startMs, endMs, safePageSize.toString(), offset.toString())
                ).use { cursor ->
                    while (cursor.moveToNext()) {
                        collected.add(cursor.toTransaction())
                        batchCount++
                    }
                }
                if (batchCount < safePageSize) break
                offset += safePageSize
            }
            collected
        }
    }

    override suspend fun deleteTransaction(id: Long): Result<Unit> = withContext(ioDispatcher) {
        runCatching {
            dbHelper.writableDatabase.delete(
                ExpenseDatabaseHelper.TABLE_TRANSACTIONS,
                "${ExpenseDatabaseHelper.COL_ID} = ?",
                arrayOf(id.toString())
            )
            Unit
        }
    }

    // --- Categories ---

    override suspend fun getCategories(type: TransactionType?): Result<List<Category>> = withContext(ioDispatcher) {
        runCatching {
            val categories = mutableListOf<Category>()
            val whereSql = if (type != null) "WHERE ${ExpenseDatabaseHelper.COL_TYPE} = ?" else ""
            val args = if (type != null) arrayOf(type.name) else null
            val sql = """
                SELECT ${ExpenseDatabaseHelper.COL_ID},
                       ${ExpenseDatabaseHelper.COL_CATEGORY_NAME},
                       ${ExpenseDatabaseHelper.COL_TYPE}
                FROM ${ExpenseDatabaseHelper.TABLE_CATEGORIES}
                $whereSql
                ORDER BY ${ExpenseDatabaseHelper.COL_CATEGORY_NAME} COLLATE NOCASE ASC
            """.trimIndent()

            dbHelper.readableDatabase.rawQuery(sql, args).use { cursor ->
                while (cursor.moveToNext()) {
                    categories.add(
                        Category(
                            id = cursor.getLong(0),
                            name = cursor.getString(1),
                            type = TransactionType.valueOf(cursor.getString(2))
                        )
                    )
                }
            }
            categories
        }
    }

    override suspend fun addCategory(name: String, type: TransactionType): Result<Category> = withContext(ioDispatcher) {
        runCatching {
            val clean = name.trim()
            val db = dbHelper.writableDatabase
            val existingSql = """
                SELECT ${ExpenseDatabaseHelper.COL_ID}, ${ExpenseDatabaseHelper.COL_CATEGORY_NAME}
                FROM ${ExpenseDatabaseHelper.TABLE_CATEGORIES}
                WHERE LOWER(${ExpenseDatabaseHelper.COL_CATEGORY_NAME}) = LOWER(?)
                  AND ${ExpenseDatabaseHelper.COL_TYPE} = ?
            """.trimIndent()
            db.rawQuery(existingSql, arrayOf(clean, type.name)).use { c ->
                if (c.moveToFirst()) {
                    error("Category \"$clean\" already exists")
                }
            }

            val values = ContentValues().apply {
                put(ExpenseDatabaseHelper.COL_CATEGORY_NAME, clean)
                put(ExpenseDatabaseHelper.COL_TYPE, type.name)
                put(ExpenseDatabaseHelper.COL_CREATED_AT, System.currentTimeMillis())
            }
            val id = db.insertOrThrow(ExpenseDatabaseHelper.TABLE_CATEGORIES, null, values)
            Category(id = id, name = clean, type = type)
        }
    }

    override suspend fun updateCategory(id: Long, newName: String): Result<Category> = withContext(ioDispatcher) {
        runCatching {
            val clean = newName.trim()
            val db = dbHelper.writableDatabase
            db.beginTransaction()
            try {
                var oldName: String? = null
                var type: TransactionType? = null
                db.rawQuery(
                    """
                    SELECT ${ExpenseDatabaseHelper.COL_CATEGORY_NAME}, ${ExpenseDatabaseHelper.COL_TYPE}
                    FROM ${ExpenseDatabaseHelper.TABLE_CATEGORIES}
                    WHERE ${ExpenseDatabaseHelper.COL_ID} = ?
                    """.trimIndent(),
                    arrayOf(id.toString())
                ).use { c ->
                    if (c.moveToFirst()) {
                        oldName = c.getString(0)
                        type = TransactionType.valueOf(c.getString(1))
                    }
                }
                val resolvedOldName = oldName ?: error("Category not found")
                val resolvedType = type ?: error("Category not found")

                // Prevent collision with a different category of same type
                db.rawQuery(
                    """
                    SELECT ${ExpenseDatabaseHelper.COL_ID}
                    FROM ${ExpenseDatabaseHelper.TABLE_CATEGORIES}
                    WHERE LOWER(${ExpenseDatabaseHelper.COL_CATEGORY_NAME}) = LOWER(?)
                      AND ${ExpenseDatabaseHelper.COL_TYPE} = ?
                      AND ${ExpenseDatabaseHelper.COL_ID} != ?
                    """.trimIndent(),
                    arrayOf(clean, resolvedType.name, id.toString())
                ).use { c ->
                    if (c.moveToFirst()) {
                        error("Category \"$clean\" already exists")
                    }
                }

                val values = ContentValues().apply {
                    put(ExpenseDatabaseHelper.COL_CATEGORY_NAME, clean)
                }
                db.update(
                    ExpenseDatabaseHelper.TABLE_CATEGORIES,
                    values,
                    "${ExpenseDatabaseHelper.COL_ID} = ?",
                    arrayOf(id.toString())
                )

                // Keep existing transactions and budgets aligned when a category is renamed
                db.execSQL(
                    """
                    UPDATE ${ExpenseDatabaseHelper.TABLE_TRANSACTIONS}
                    SET ${ExpenseDatabaseHelper.COL_TAG_OR_SOURCE} = ?
                    WHERE ${ExpenseDatabaseHelper.COL_TYPE} = ?
                      AND LOWER(COALESCE(${ExpenseDatabaseHelper.COL_TAG_OR_SOURCE}, '')) = LOWER(?)
                    """.trimIndent(),
                    arrayOf(clean, resolvedType.name, resolvedOldName)
                )
                if (resolvedType == TransactionType.EXPENSE) {
                    val oldBudgetKey = BudgetAlertEvaluator.budgetKey(resolvedOldName)
                    val newBudgetKey = BudgetAlertEvaluator.budgetKey(clean)
                    db.execSQL(
                        """
                        UPDATE ${ExpenseDatabaseHelper.TABLE_BUDGETS}
                        SET ${ExpenseDatabaseHelper.COL_BUDGET_KEY} = ?,
                            ${ExpenseDatabaseHelper.COL_CATEGORY_NAME} = ?
                        WHERE ${ExpenseDatabaseHelper.COL_BUDGET_KEY} = ?
                        """.trimIndent(),
                        arrayOf(newBudgetKey, clean, oldBudgetKey)
                    )
                }

                db.setTransactionSuccessful()
                Category(id = id, name = clean, type = resolvedType)
            } finally {
                db.endTransaction()
            }
        }
    }

    override suspend fun deleteCategory(id: Long): Result<Unit> = withContext(ioDispatcher) {
        runCatching {
            val db = dbHelper.writableDatabase
            db.beginTransaction()
            try {
                var catName: String? = null
                var catType: TransactionType? = null
                db.rawQuery(
                    """
                    SELECT ${ExpenseDatabaseHelper.COL_CATEGORY_NAME}, ${ExpenseDatabaseHelper.COL_TYPE}
                    FROM ${ExpenseDatabaseHelper.TABLE_CATEGORIES}
                    WHERE ${ExpenseDatabaseHelper.COL_ID} = ?
                    """.trimIndent(),
                    arrayOf(id.toString())
                ).use { c ->
                    if (c.moveToFirst()) {
                        catName = c.getString(0)
                        catType = TransactionType.valueOf(c.getString(1))
                    }
                }

                db.delete(
                    ExpenseDatabaseHelper.TABLE_CATEGORIES,
                    "${ExpenseDatabaseHelper.COL_ID} = ?",
                    arrayOf(id.toString())
                )

                if (catName != null && catType == TransactionType.EXPENSE) {
                    val budgetKey = BudgetAlertEvaluator.budgetKey(catName)
                    db.delete(
                        ExpenseDatabaseHelper.TABLE_BUDGETS,
                        "${ExpenseDatabaseHelper.COL_BUDGET_KEY} = ?",
                        arrayOf(budgetKey)
                    )
                }

                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            Unit
        }
    }

    // --- Budgets & Alerts ---

    override suspend fun getBudgets(): Result<List<Budget>> = withContext(ioDispatcher) {
        runCatching {
            val budgets = mutableListOf<Budget>()
            val sql = """
                SELECT ${ExpenseDatabaseHelper.COL_ID},
                       ${ExpenseDatabaseHelper.COL_CATEGORY_NAME},
                       ${ExpenseDatabaseHelper.COL_MONTHLY_LIMIT}
                FROM ${ExpenseDatabaseHelper.TABLE_BUDGETS}
                ORDER BY (${ExpenseDatabaseHelper.COL_CATEGORY_NAME} IS NOT NULL) ASC,
                         ${ExpenseDatabaseHelper.COL_CATEGORY_NAME} COLLATE NOCASE ASC
            """.trimIndent()
            dbHelper.readableDatabase.rawQuery(sql, null).use { c ->
                while (c.moveToNext()) {
                    budgets.add(
                        Budget(
                            id = c.getLong(0),
                            categoryName = if (c.isNull(1)) null else c.getString(1),
                            monthlyLimit = c.getString(2).toBigDecimalOrNull() ?: BigDecimal.ZERO
                        )
                    )
                }
            }
            budgets
        }
    }

    override suspend fun upsertBudget(
        categoryName: String?,
        monthlyLimit: BigDecimal
    ): Result<Budget> = withContext(ioDispatcher) {
        runCatching {
            val cleanCategory = categoryName?.trim()?.takeIf { it.isNotEmpty() }
            val key = BudgetAlertEvaluator.budgetKey(cleanCategory)
            val now = System.currentTimeMillis()
            val db = dbHelper.writableDatabase

            db.execSQL(
                """
                INSERT INTO ${ExpenseDatabaseHelper.TABLE_BUDGETS} (
                    ${ExpenseDatabaseHelper.COL_BUDGET_KEY},
                    ${ExpenseDatabaseHelper.COL_CATEGORY_NAME},
                    ${ExpenseDatabaseHelper.COL_MONTHLY_LIMIT},
                    ${ExpenseDatabaseHelper.COL_UPDATED_AT}
                ) VALUES (?, ?, ?, ?)
                ON CONFLICT(${ExpenseDatabaseHelper.COL_BUDGET_KEY}) DO UPDATE SET
                    ${ExpenseDatabaseHelper.COL_CATEGORY_NAME} = excluded.${ExpenseDatabaseHelper.COL_CATEGORY_NAME},
                    ${ExpenseDatabaseHelper.COL_MONTHLY_LIMIT} = excluded.${ExpenseDatabaseHelper.COL_MONTHLY_LIMIT},
                    ${ExpenseDatabaseHelper.COL_UPDATED_AT} = excluded.${ExpenseDatabaseHelper.COL_UPDATED_AT}
                """.trimIndent(),
                arrayOf(key, cleanCategory, monthlyLimit.toPlainString(), now)
            )

            // Clear previously sent alert markers for this budget key when limit changes so new thresholds trigger cleanly
            db.delete(
                ExpenseDatabaseHelper.TABLE_BUDGET_ALERTS,
                "${ExpenseDatabaseHelper.COL_ALERT_KEY} LIKE ?",
                arrayOf("$key:%")
            )

            db.rawQuery(
                """
                SELECT ${ExpenseDatabaseHelper.COL_ID}
                FROM ${ExpenseDatabaseHelper.TABLE_BUDGETS}
                WHERE ${ExpenseDatabaseHelper.COL_BUDGET_KEY} = ?
                """.trimIndent(),
                arrayOf(key)
            ).use { c ->
                val id = if (c.moveToFirst()) c.getLong(0) else 0L
                Budget(id = id, categoryName = cleanCategory, monthlyLimit = monthlyLimit)
            }
        }
    }

    override suspend fun deleteBudget(id: Long): Result<Unit> = withContext(ioDispatcher) {
        runCatching {
            val db = dbHelper.writableDatabase
            var key: String? = null
            db.rawQuery(
                "SELECT ${ExpenseDatabaseHelper.COL_BUDGET_KEY} FROM ${ExpenseDatabaseHelper.TABLE_BUDGETS} WHERE ${ExpenseDatabaseHelper.COL_ID} = ?",
                arrayOf(id.toString())
            ).use { c ->
                if (c.moveToFirst()) key = c.getString(0)
            }
            db.delete(
                ExpenseDatabaseHelper.TABLE_BUDGETS,
                "${ExpenseDatabaseHelper.COL_ID} = ?",
                arrayOf(id.toString())
            )
            key?.let {
                db.delete(
                    ExpenseDatabaseHelper.TABLE_BUDGET_ALERTS,
                    "${ExpenseDatabaseHelper.COL_ALERT_KEY} LIKE ?",
                    arrayOf("$it:%")
                )
            }
            Unit
        }
    }

    override suspend fun getNotifiedThresholds(monthKey: String): Result<Set<String>> = withContext(ioDispatcher) {
        runCatching {
            val keys = HashSet<String>()
            dbHelper.readableDatabase.rawQuery(
                """
                SELECT ${ExpenseDatabaseHelper.COL_ALERT_KEY}
                FROM ${ExpenseDatabaseHelper.TABLE_BUDGET_ALERTS}
                WHERE ${ExpenseDatabaseHelper.COL_MONTH_KEY} = ?
                """.trimIndent(),
                arrayOf(monthKey)
            ).use { c ->
                while (c.moveToNext()) {
                    keys.add(c.getString(0))
                }
            }
            keys
        }
    }

    override suspend fun markThresholdsNotified(
        monthKey: String,
        keys: List<String>
    ): Result<Unit> = withContext(ioDispatcher) {
        runCatching {
            if (keys.isEmpty()) return@runCatching
            val now = System.currentTimeMillis()
            val db = dbHelper.writableDatabase
            db.beginTransaction()
            try {
                for (alertKey in keys) {
                    db.execSQL(
                        """
                        INSERT OR IGNORE INTO ${ExpenseDatabaseHelper.TABLE_BUDGET_ALERTS} (
                            ${ExpenseDatabaseHelper.COL_MONTH_KEY},
                            ${ExpenseDatabaseHelper.COL_ALERT_KEY},
                            ${ExpenseDatabaseHelper.COL_CREATED_AT}
                        ) VALUES (?, ?, ?)
                        """.trimIndent(),
                        arrayOf(monthKey, alertKey, now)
                    )
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
    }

    // --- User Settings ---

    override suspend fun getUserSettings(): Result<UserSettings> = withContext(ioDispatcher) {
        runCatching {
            val sql = """
                SELECT ${ExpenseDatabaseHelper.COL_USER_NAME},
                       ${ExpenseDatabaseHelper.COL_PHONE_NUMBER},
                       ${ExpenseDatabaseHelper.COL_CURRENCY_SYMBOL},
                       ${ExpenseDatabaseHelper.COL_PROFILE_IMAGE_PATH}
                FROM ${ExpenseDatabaseHelper.TABLE_USER_SETTINGS}
                WHERE ${ExpenseDatabaseHelper.COL_ID} = 1
            """.trimIndent()

            dbHelper.readableDatabase.rawQuery(sql, null).use { cursor ->
                if (cursor.moveToFirst()) {
                    UserSettings(
                        userName = cursor.getString(0).orEmpty(),
                        phoneNumber = cursor.getString(1).orEmpty(),
                        currencySymbol = cursor.getString(2).orEmpty().ifBlank { "₹" },
                        profileImagePath = cursor.getString(3).orEmpty()
                    )
                } else {
                    UserSettings()
                }
            }
        }
    }

    override suspend fun saveUserSettings(settings: UserSettings): Result<UserSettings> = withContext(ioDispatcher) {
        runCatching {
            val sanitized = settings.copy(
                userName = settings.userName.trim(),
                phoneNumber = settings.phoneNumber.trim(),
                currencySymbol = settings.currencySymbol.trim().ifBlank { "₹" },
                profileImagePath = settings.profileImagePath.trim()
            )
            val values = ContentValues().apply {
                put(ExpenseDatabaseHelper.COL_ID, 1)
                put(ExpenseDatabaseHelper.COL_USER_NAME, sanitized.userName)
                put(ExpenseDatabaseHelper.COL_PHONE_NUMBER, sanitized.phoneNumber)
                put(ExpenseDatabaseHelper.COL_CURRENCY_SYMBOL, sanitized.currencySymbol)
                put(ExpenseDatabaseHelper.COL_PROFILE_IMAGE_PATH, sanitized.profileImagePath)
                put(ExpenseDatabaseHelper.COL_UPDATED_AT, System.currentTimeMillis())
            }
            dbHelper.writableDatabase.insertWithOnConflict(
                ExpenseDatabaseHelper.TABLE_USER_SETTINGS,
                null,
                values,
                SQLiteDatabase.CONFLICT_REPLACE
            )
            sanitized
        }
    }

    private fun Cursor.toTransaction(): Transaction {
        val id = getLong(getColumnIndexOrThrow(ExpenseDatabaseHelper.COL_ID))
        val rawType = getString(getColumnIndexOrThrow(ExpenseDatabaseHelper.COL_TYPE))
        val rawAmount = getString(getColumnIndexOrThrow(ExpenseDatabaseHelper.COL_AMOUNT))
        val tagIdx = getColumnIndexOrThrow(ExpenseDatabaseHelper.COL_TAG_OR_SOURCE)
        val noteIdx = getColumnIndexOrThrow(ExpenseDatabaseHelper.COL_NOTE)
        val createdAtMs = getLong(getColumnIndexOrThrow(ExpenseDatabaseHelper.COL_CREATED_AT))

        return Transaction(
            id = id,
            type = TransactionType.valueOf(rawType),
            amount = rawAmount.toBigDecimalOrNull() ?: BigDecimal.ZERO,
            tagOrSource = if (isNull(tagIdx)) null else getString(tagIdx),
            note = if (isNull(noteIdx)) null else getString(noteIdx),
            createdAt = Instant.ofEpochMilli(createdAtMs)
        )
    }
}
