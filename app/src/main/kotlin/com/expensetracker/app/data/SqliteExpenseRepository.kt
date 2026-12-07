package com.expensetracker.app.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import com.expensetracker.core.analytics.BudgetAlertEvaluator
import com.expensetracker.core.analytics.RecurringScheduleEvaluator
import com.expensetracker.core.data.ExpenseRepository
import com.expensetracker.core.model.Account
import com.expensetracker.core.model.Budget
import com.expensetracker.core.model.Category
import com.expensetracker.core.model.LocalDatabaseInfo
import com.expensetracker.core.model.RecurrenceInterval
import com.expensetracker.core.model.RecurringProcessResult
import com.expensetracker.core.model.RecurringTransaction
import com.expensetracker.core.model.Transaction
import com.expensetracker.core.model.TransactionPage
import com.expensetracker.core.model.TransactionType
import com.expensetracker.core.model.UserSettings
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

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
        note: String?,
        accountId: Long,
        createdAt: Instant
    ): Result<Transaction> = insertTransaction(
        type = TransactionType.EXPENSE,
        amount = amount,
        tagOrSource = tag?.trim()?.takeIf { it.isNotEmpty() },
        note = note?.trim()?.takeIf { it.isNotEmpty() },
        accountId = accountId,
        targetAccountId = null,
        createdAt = createdAt
    )

    override suspend fun addIncome(
        amount: BigDecimal,
        source: String?,
        note: String?,
        accountId: Long,
        createdAt: Instant
    ): Result<Transaction> = insertTransaction(
        type = TransactionType.INCOME,
        amount = amount,
        tagOrSource = source?.trim()?.takeIf { it.isNotEmpty() },
        note = note?.trim()?.takeIf { it.isNotEmpty() },
        accountId = accountId,
        targetAccountId = null,
        createdAt = createdAt
    )

    override suspend fun addTransfer(
        fromAccountId: Long,
        toAccountId: Long,
        amount: BigDecimal,
        note: String?,
        createdAt: Instant
    ): Result<Transaction> = withContext(ioDispatcher) {
        runCatching {
            require(fromAccountId != toAccountId) { "Source and destination wallets must be different" }
            val db = dbHelper.writableDatabase
            db.beginTransaction()
            try {
                val fromAcc = queryAccountById(db, fromAccountId)
                    ?: error("Source wallet not found")
                val toAcc = queryAccountById(db, toAccountId)
                    ?: error("Destination wallet not found")
                val routeLabel = "${fromAcc.shortName} → ${toAcc.shortName}"
                val tx = insertTransactionInDb(
                    db = db,
                    type = TransactionType.TRANSFER,
                    amount = amount,
                    tagOrSource = routeLabel,
                    note = note?.trim()?.takeIf { it.isNotEmpty() },
                    accountId = fromAccountId,
                    targetAccountId = toAccountId,
                    createdAt = createdAt
                )
                db.setTransactionSuccessful()
                tx
            } finally {
                db.endTransaction()
            }
        }
    }

    private suspend fun insertTransaction(
        type: TransactionType,
        amount: BigDecimal,
        tagOrSource: String?,
        note: String?,
        accountId: Long,
        targetAccountId: Long?,
        createdAt: Instant
    ): Result<Transaction> = withContext(ioDispatcher) {
        runCatching {
            val db = dbHelper.writableDatabase
            db.beginTransaction()
            try {
                val created = insertTransactionInDb(
                    db = db,
                    type = type,
                    amount = amount,
                    tagOrSource = tagOrSource,
                    note = note,
                    accountId = accountId,
                    targetAccountId = targetAccountId,
                    createdAt = createdAt
                )
                db.setTransactionSuccessful()
                created
            } finally {
                db.endTransaction()
            }
        }
    }

    private fun insertTransactionInDb(
        db: SQLiteDatabase,
        type: TransactionType,
        amount: BigDecimal,
        tagOrSource: String?,
        note: String?,
        accountId: Long,
        targetAccountId: Long?,
        createdAt: Instant
    ): Transaction {
        val epochMs = createdAt.toEpochMilli()
        val resolvedAccount = queryAccountById(db, accountId) ?: ensureDefaultAccount(db)
        val resolvedTarget = targetAccountId?.let { queryAccountById(db, it) }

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
            put(ExpenseDatabaseHelper.COL_ACCOUNT_ID, resolvedAccount.id)
            if (resolvedTarget != null) {
                put(ExpenseDatabaseHelper.COL_TARGET_ACCOUNT_ID, resolvedTarget.id)
            } else {
                putNull(ExpenseDatabaseHelper.COL_TARGET_ACCOUNT_ID)
            }
            put(ExpenseDatabaseHelper.COL_CREATED_AT, epochMs)
        }

        val id = db.insertOrThrow(
            ExpenseDatabaseHelper.TABLE_TRANSACTIONS,
            null,
            values
        )

        if (tagOrSource != null && type != TransactionType.TRANSFER) {
            if (type == TransactionType.EXPENSE) {
                upsertTag(db, tagOrSource, epochMs)
            }
            ensureCategoryExists(db, tagOrSource, type, epochMs)
        }

        return Transaction(
            id = id,
            type = type,
            amount = amount,
            tagOrSource = tagOrSource,
            note = note,
            accountId = resolvedAccount.id,
            accountSerialNumber = resolvedAccount.serialNumber,
            accountName = resolvedAccount.name,
            accountShortName = resolvedAccount.shortName,
            targetAccountId = resolvedTarget?.id,
            targetAccountSerialNumber = resolvedTarget?.serialNumber,
            targetAccountName = resolvedTarget?.name,
            targetAccountShortName = resolvedTarget?.shortName,
            createdAt = createdAt
        )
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
                clauses.add("t.${ExpenseDatabaseHelper.COL_TYPE} = ?")
                args.add(typeFilter.name)
            }

            if (startInclusive != null) {
                clauses.add("t.${ExpenseDatabaseHelper.COL_CREATED_AT} >= ?")
                args.add(startInclusive.toEpochMilli().toString())
            }

            if (endExclusive != null) {
                clauses.add("t.${ExpenseDatabaseHelper.COL_CREATED_AT} < ?")
                args.add(endExclusive.toEpochMilli().toString())
            }

            val trimmedSearch = searchQuery?.trim().orEmpty()
            if (trimmedSearch.isNotEmpty()) {
                val pattern = "%${trimmedSearch.lowercase()}%"
                clauses.add(
                    "(LOWER(COALESCE(t.${ExpenseDatabaseHelper.COL_TAG_OR_SOURCE}, '')) LIKE ? " +
                        "OR LOWER(COALESCE(t.${ExpenseDatabaseHelper.COL_NOTE}, '')) LIKE ? " +
                        "OR LOWER(COALESCE(a.${ExpenseDatabaseHelper.COL_NAME}, '')) LIKE ? " +
                        "OR LOWER(COALESCE(a.${ExpenseDatabaseHelper.COL_SHORT_NAME}, '')) LIKE ? " +
                        "OR LOWER(COALESCE(ta.${ExpenseDatabaseHelper.COL_NAME}, '')) LIKE ? " +
                        "OR LOWER(COALESCE(ta.${ExpenseDatabaseHelper.COL_SHORT_NAME}, '')) LIKE ? " +
                        "OR t.${ExpenseDatabaseHelper.COL_AMOUNT} LIKE ?)"
                )
                repeat(7) { args.add(pattern) }
            }

            val fromJoin = """
                FROM ${ExpenseDatabaseHelper.TABLE_TRANSACTIONS} t
                LEFT JOIN ${ExpenseDatabaseHelper.TABLE_ACCOUNTS} a
                    ON t.${ExpenseDatabaseHelper.COL_ACCOUNT_ID} = a.${ExpenseDatabaseHelper.COL_ID}
                LEFT JOIN ${ExpenseDatabaseHelper.TABLE_ACCOUNTS} ta
                    ON t.${ExpenseDatabaseHelper.COL_TARGET_ACCOUNT_ID} = ta.${ExpenseDatabaseHelper.COL_ID}
            """.trimIndent()

            val whereSql = if (clauses.isEmpty()) "" else "WHERE ${clauses.joinToString(" AND ")}"
            val db = dbHelper.readableDatabase

            val totalCount = db.rawQuery(
                "SELECT COUNT(*) $fromJoin $whereSql",
                args.toTypedArray()
            ).use { cursor ->
                if (cursor.moveToFirst()) cursor.getInt(0) else 0
            }

            val queryArgs = args + listOf((safePageSize + 1).toString(), offset.toString())
            val pageSql = """
                SELECT ${TRANSACTION_JOIN_PROJECTION}
                $fromJoin
                $whereSql
                ORDER BY t.${ExpenseDatabaseHelper.COL_CREATED_AT} DESC, t.${ExpenseDatabaseHelper.COL_ID} DESC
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
                SELECT ${TRANSACTION_JOIN_PROJECTION}
                FROM ${ExpenseDatabaseHelper.TABLE_TRANSACTIONS} t
                LEFT JOIN ${ExpenseDatabaseHelper.TABLE_ACCOUNTS} a
                    ON t.${ExpenseDatabaseHelper.COL_ACCOUNT_ID} = a.${ExpenseDatabaseHelper.COL_ID}
                LEFT JOIN ${ExpenseDatabaseHelper.TABLE_ACCOUNTS} ta
                    ON t.${ExpenseDatabaseHelper.COL_TARGET_ACCOUNT_ID} = ta.${ExpenseDatabaseHelper.COL_ID}
                WHERE t.${ExpenseDatabaseHelper.COL_CREATED_AT} >= ?
                  AND t.${ExpenseDatabaseHelper.COL_CREATED_AT} < ?
                ORDER BY t.${ExpenseDatabaseHelper.COL_CREATED_AT} DESC, t.${ExpenseDatabaseHelper.COL_ID} DESC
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

    // --- Accounts / Wallets ---

    override suspend fun getAccounts(): Result<List<Account>> = withContext(ioDispatcher) {
        runCatching {
            val db = dbHelper.readableDatabase
            val rawAccounts = queryRawAccounts(db)
            val balances = HashMap<Long, BigDecimal>()
            val txSql = """
                SELECT ${ExpenseDatabaseHelper.COL_TYPE},
                       ${ExpenseDatabaseHelper.COL_AMOUNT},
                       ${ExpenseDatabaseHelper.COL_ACCOUNT_ID},
                       ${ExpenseDatabaseHelper.COL_TARGET_ACCOUNT_ID}
                FROM ${ExpenseDatabaseHelper.TABLE_TRANSACTIONS}
            """.trimIndent()
            db.rawQuery(txSql, null).use { cursor ->
                while (cursor.moveToNext()) {
                    val type = TransactionType.valueOf(cursor.getString(0))
                    val amount = cursor.getString(1).toBigDecimalOrNull() ?: BigDecimal.ZERO
                    val accId = cursor.getLong(2)
                    val targetId = if (cursor.isNull(3)) null else cursor.getLong(3)
                    when (type) {
                        TransactionType.INCOME -> {
                            balances[accId] = (balances[accId] ?: BigDecimal.ZERO).add(amount)
                        }
                        TransactionType.EXPENSE -> {
                            balances[accId] = (balances[accId] ?: BigDecimal.ZERO).subtract(amount)
                        }
                        TransactionType.TRANSFER -> {
                            balances[accId] = (balances[accId] ?: BigDecimal.ZERO).subtract(amount)
                            if (targetId != null) {
                                balances[targetId] = (balances[targetId] ?: BigDecimal.ZERO).add(amount)
                            }
                        }
                    }
                }
            }
            rawAccounts.map { account ->
                account.copy(balance = balances[account.id] ?: BigDecimal.ZERO)
            }
        }
    }

    override suspend fun addAccount(name: String, shortName: String): Result<Account> =
        withContext(ioDispatcher) {
            runCatching {
                val cleanName = name.trim()
                val cleanShort = shortName.trim().uppercase()
                val db = dbHelper.writableDatabase
                db.beginTransaction()
                try {
                    val nextSerial = db.rawQuery(
                        "SELECT COALESCE(MAX(${ExpenseDatabaseHelper.COL_SERIAL_NUMBER}), 0) + 1 FROM ${ExpenseDatabaseHelper.TABLE_ACCOUNTS}",
                        null
                    ).use { c -> if (c.moveToFirst()) c.getInt(0) else 1 }

                    val hasDefault = db.rawQuery(
                        "SELECT COUNT(*) FROM ${ExpenseDatabaseHelper.TABLE_ACCOUNTS} WHERE ${ExpenseDatabaseHelper.COL_IS_DEFAULT} = 1",
                        null
                    ).use { c -> if (c.moveToFirst()) c.getInt(0) > 0 else false }

                    val now = Instant.now()
                    val isDefault = !hasDefault
                    val values = ContentValues().apply {
                        put(ExpenseDatabaseHelper.COL_SERIAL_NUMBER, nextSerial)
                        put(ExpenseDatabaseHelper.COL_NAME, cleanName)
                        put(ExpenseDatabaseHelper.COL_SHORT_NAME, cleanShort)
                        put(ExpenseDatabaseHelper.COL_IS_DEFAULT, if (isDefault) 1 else 0)
                        put(ExpenseDatabaseHelper.COL_CREATED_AT, now.toEpochMilli())
                    }
                    val id = db.insertOrThrow(ExpenseDatabaseHelper.TABLE_ACCOUNTS, null, values)
                    db.setTransactionSuccessful()
                    Account(
                        id = id,
                        serialNumber = nextSerial,
                        name = cleanName,
                        shortName = cleanShort,
                        isDefault = isDefault,
                        balance = BigDecimal.ZERO,
                        createdAt = now
                    )
                } finally {
                    db.endTransaction()
                }
            }
        }

    override suspend fun updateAccount(id: Long, name: String, shortName: String): Result<Account> =
        withContext(ioDispatcher) {
            runCatching {
                val cleanName = name.trim()
                val cleanShort = shortName.trim().uppercase()
                val db = dbHelper.writableDatabase
                val values = ContentValues().apply {
                    put(ExpenseDatabaseHelper.COL_NAME, cleanName)
                    put(ExpenseDatabaseHelper.COL_SHORT_NAME, cleanShort)
                }
                val updated = db.update(
                    ExpenseDatabaseHelper.TABLE_ACCOUNTS,
                    values,
                    "${ExpenseDatabaseHelper.COL_ID} = ?",
                    arrayOf(id.toString())
                )
                require(updated > 0) { "Account not found" }
                queryAccountById(db, id) ?: error("Account not found")
            }
        }

    override suspend fun setDefaultAccount(id: Long): Result<Unit> = withContext(ioDispatcher) {
        runCatching {
            val db = dbHelper.writableDatabase
            db.beginTransaction()
            try {
                val exists = queryAccountById(db, id) != null
                require(exists) { "Account not found" }
                db.execSQL("UPDATE ${ExpenseDatabaseHelper.TABLE_ACCOUNTS} SET ${ExpenseDatabaseHelper.COL_IS_DEFAULT} = 0")
                db.execSQL(
                    "UPDATE ${ExpenseDatabaseHelper.TABLE_ACCOUNTS} SET ${ExpenseDatabaseHelper.COL_IS_DEFAULT} = 1 WHERE ${ExpenseDatabaseHelper.COL_ID} = ?",
                    arrayOf(id)
                )
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
    }

    override suspend fun reorderAccounts(orderedIds: List<Long>): Result<Unit> =
        withContext(ioDispatcher) {
            runCatching {
                val db = dbHelper.writableDatabase
                db.beginTransaction()
                try {
                    val existing = queryRawAccounts(db)
                    val existingIds = existing.map { it.id }
                    val finalOrder = orderedIds.filter { it in existingIds } +
                        existingIds.filterNot { it in orderedIds }

                    // Two-pass update avoids UNIQUE(serial_number) conflicts
                    finalOrder.forEachIndexed { idx, accId ->
                        db.execSQL(
                            "UPDATE ${ExpenseDatabaseHelper.TABLE_ACCOUNTS} SET ${ExpenseDatabaseHelper.COL_SERIAL_NUMBER} = ? WHERE ${ExpenseDatabaseHelper.COL_ID} = ?",
                            arrayOf(-(idx + 1), accId)
                        )
                    }
                    finalOrder.forEachIndexed { idx, accId ->
                        db.execSQL(
                            "UPDATE ${ExpenseDatabaseHelper.TABLE_ACCOUNTS} SET ${ExpenseDatabaseHelper.COL_SERIAL_NUMBER} = ? WHERE ${ExpenseDatabaseHelper.COL_ID} = ?",
                            arrayOf(idx + 1, accId)
                        )
                    }
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                }
            }
        }

    override suspend fun deleteAccount(id: Long): Result<Unit> = withContext(ioDispatcher) {
        runCatching {
            val db = dbHelper.writableDatabase
            db.beginTransaction()
            try {
                val allAccounts = queryRawAccounts(db)
                require(allAccounts.size > 1) { "At least one wallet must remain" }

                val txCount = db.rawQuery(
                    """
                    SELECT COUNT(*) FROM ${ExpenseDatabaseHelper.TABLE_TRANSACTIONS}
                    WHERE ${ExpenseDatabaseHelper.COL_ACCOUNT_ID} = ? OR ${ExpenseDatabaseHelper.COL_TARGET_ACCOUNT_ID} = ?
                    """.trimIndent(),
                    arrayOf(id.toString(), id.toString())
                ).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }

                require(txCount == 0) { "Remove transactions in this wallet before deleting it" }

                val wasDefault = allAccounts.firstOrNull { it.id == id }?.isDefault == true
                db.delete(
                    ExpenseDatabaseHelper.TABLE_RECURRING_TRANSACTIONS,
                    "${ExpenseDatabaseHelper.COL_ACCOUNT_ID} = ?",
                    arrayOf(id.toString())
                )
                db.delete(
                    ExpenseDatabaseHelper.TABLE_ACCOUNTS,
                    "${ExpenseDatabaseHelper.COL_ID} = ?",
                    arrayOf(id.toString())
                )
                if (wasDefault) {
                    val fallback = allAccounts.firstOrNull { it.id != id }
                    if (fallback != null) {
                        db.execSQL(
                            "UPDATE ${ExpenseDatabaseHelper.TABLE_ACCOUNTS} SET ${ExpenseDatabaseHelper.COL_IS_DEFAULT} = 1 WHERE ${ExpenseDatabaseHelper.COL_ID} = ?",
                            arrayOf(fallback.id)
                        )
                    }
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
    }

    private fun queryRawAccounts(db: SQLiteDatabase): List<Account> {
        val sql = """
            SELECT ${ExpenseDatabaseHelper.COL_ID},
                   ${ExpenseDatabaseHelper.COL_SERIAL_NUMBER},
                   ${ExpenseDatabaseHelper.COL_NAME},
                   ${ExpenseDatabaseHelper.COL_SHORT_NAME},
                   ${ExpenseDatabaseHelper.COL_IS_DEFAULT},
                   ${ExpenseDatabaseHelper.COL_CREATED_AT}
            FROM ${ExpenseDatabaseHelper.TABLE_ACCOUNTS}
            ORDER BY ${ExpenseDatabaseHelper.COL_SERIAL_NUMBER} ASC, ${ExpenseDatabaseHelper.COL_ID} ASC
        """.trimIndent()
        return db.rawQuery(sql, null).use { cursor ->
            val list = ArrayList<Account>(cursor.count)
            while (cursor.moveToNext()) {
                list.add(
                    Account(
                        id = cursor.getLong(0),
                        serialNumber = cursor.getInt(1),
                        name = cursor.getString(2),
                        shortName = cursor.getString(3),
                        isDefault = cursor.getInt(4) == 1,
                        createdAt = Instant.ofEpochMilli(cursor.getLong(5))
                    )
                )
            }
            list
        }
    }

    private fun queryAccountById(db: SQLiteDatabase, id: Long): Account? {
        val sql = """
            SELECT ${ExpenseDatabaseHelper.COL_ID},
                   ${ExpenseDatabaseHelper.COL_SERIAL_NUMBER},
                   ${ExpenseDatabaseHelper.COL_NAME},
                   ${ExpenseDatabaseHelper.COL_SHORT_NAME},
                   ${ExpenseDatabaseHelper.COL_IS_DEFAULT},
                   ${ExpenseDatabaseHelper.COL_CREATED_AT}
            FROM ${ExpenseDatabaseHelper.TABLE_ACCOUNTS}
            WHERE ${ExpenseDatabaseHelper.COL_ID} = ?
        """.trimIndent()
        return db.rawQuery(sql, arrayOf(id.toString())).use { cursor ->
            if (cursor.moveToFirst()) {
                Account(
                    id = cursor.getLong(0),
                    serialNumber = cursor.getInt(1),
                    name = cursor.getString(2),
                    shortName = cursor.getString(3),
                    isDefault = cursor.getInt(4) == 1,
                    createdAt = Instant.ofEpochMilli(cursor.getLong(5))
                )
            } else {
                null
            }
        }
    }

    private fun ensureDefaultAccount(db: SQLiteDatabase): Account {
        val existing = queryRawAccounts(db)
        if (existing.isNotEmpty()) {
            return existing.firstOrNull { it.isDefault } ?: existing.first()
        }
        db.execSQL(
            """
            INSERT OR IGNORE INTO ${ExpenseDatabaseHelper.TABLE_ACCOUNTS} (
                ${ExpenseDatabaseHelper.COL_ID},
                ${ExpenseDatabaseHelper.COL_SERIAL_NUMBER},
                ${ExpenseDatabaseHelper.COL_NAME},
                ${ExpenseDatabaseHelper.COL_SHORT_NAME},
                ${ExpenseDatabaseHelper.COL_IS_DEFAULT},
                ${ExpenseDatabaseHelper.COL_CREATED_AT}
            ) VALUES (1, 1, 'Main', 'MN', 1, 0)
            """.trimIndent()
        )
        return queryRawAccounts(db).first()
    }

    override suspend fun deleteAllData(): Result<Unit> = withContext(ioDispatcher) {
        runCatching {
            val db = dbHelper.writableDatabase
            db.beginTransaction()
            try {
                db.delete(ExpenseDatabaseHelper.TABLE_TRANSACTIONS, null, null)
                db.delete(ExpenseDatabaseHelper.TABLE_TAGS, null, null)
                db.delete(ExpenseDatabaseHelper.TABLE_CATEGORIES, null, null)
                db.delete(ExpenseDatabaseHelper.TABLE_BUDGETS, null, null)
                db.delete(ExpenseDatabaseHelper.TABLE_BUDGET_ALERTS, null, null)
                db.delete(ExpenseDatabaseHelper.TABLE_RECURRING_TRANSACTIONS, null, null)
                db.delete(ExpenseDatabaseHelper.TABLE_ACCOUNTS, null, null)
                db.delete(ExpenseDatabaseHelper.TABLE_USER_SETTINGS, null, null)

                db.execSQL("DELETE FROM sqlite_sequence")
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO ${ExpenseDatabaseHelper.TABLE_USER_SETTINGS} (
                        ${ExpenseDatabaseHelper.COL_ID},
                        ${ExpenseDatabaseHelper.COL_USER_NAME},
                        ${ExpenseDatabaseHelper.COL_PHONE_NUMBER},
                        ${ExpenseDatabaseHelper.COL_CURRENCY_SYMBOL},
                        ${ExpenseDatabaseHelper.COL_PROFILE_IMAGE_PATH},
                        ${ExpenseDatabaseHelper.COL_UPDATED_AT}
                    ) VALUES (1, '', '', '₹', '', 0)
                    """.trimIndent()
                )
                ensureDefaultAccount(db)
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
    }

    // --- Recurring Transactions ---

    override suspend fun getRecurringTransactions(): Result<List<RecurringTransaction>> =
        withContext(ioDispatcher) {
            runCatching { queryRecurringTransactions(dbHelper.readableDatabase) }
        }

    override suspend fun addRecurringTransaction(
        title: String,
        type: TransactionType,
        amount: BigDecimal,
        interval: RecurrenceInterval,
        intervalCount: Int,
        startDate: LocalDate,
        accountId: Long
    ): Result<RecurringTransaction> = withContext(ioDispatcher) {
        runCatching {
            val cleanTitle = title.trim()
            require(cleanTitle.isNotEmpty()) { "Title cannot be empty" }
            val safeCount = intervalCount.coerceAtLeast(1)
            val now = Instant.now()
            val db = dbHelper.writableDatabase
            val account = queryAccountById(db, accountId) ?: ensureDefaultAccount(db)

            val values = ContentValues().apply {
                put(ExpenseDatabaseHelper.COL_TITLE, cleanTitle)
                put(ExpenseDatabaseHelper.COL_TYPE, type.name)
                put(ExpenseDatabaseHelper.COL_AMOUNT, amount.toPlainString())
                put(ExpenseDatabaseHelper.COL_INTERVAL_UNIT, interval.name)
                put(ExpenseDatabaseHelper.COL_INTERVAL_COUNT, safeCount)
                put(ExpenseDatabaseHelper.COL_NEXT_DUE_DATE, startDate.toString())
                putNull(ExpenseDatabaseHelper.COL_LAST_REMINDED_DATE)
                put(ExpenseDatabaseHelper.COL_ACCOUNT_ID, account.id)
                put(ExpenseDatabaseHelper.COL_IS_ACTIVE, 1)
                put(ExpenseDatabaseHelper.COL_CREATED_AT, now.toEpochMilli())
            }
            val id = db.insertOrThrow(
                ExpenseDatabaseHelper.TABLE_RECURRING_TRANSACTIONS,
                null,
                values
            )
            RecurringTransaction(
                id = id,
                title = cleanTitle,
                type = type,
                amount = amount,
                interval = interval,
                intervalCount = safeCount,
                nextDueDate = startDate,
                lastRemindedDate = null,
                accountId = account.id,
                accountSerialNumber = account.serialNumber,
                accountName = account.name,
                accountShortName = account.shortName,
                isActive = true,
                createdAt = now
            )
        }
    }

    override suspend fun deleteRecurringTransaction(id: Long): Result<Unit> =
        withContext(ioDispatcher) {
            runCatching {
                dbHelper.writableDatabase.delete(
                    ExpenseDatabaseHelper.TABLE_RECURRING_TRANSACTIONS,
                    "${ExpenseDatabaseHelper.COL_ID} = ?",
                    arrayOf(id.toString())
                )
                Unit
            }
        }

    override suspend fun processDueRecurringTransactions(
        today: LocalDate,
        zoneId: ZoneId
    ): Result<RecurringProcessResult> = withContext(ioDispatcher) {
        runCatching {
            val db = dbHelper.writableDatabase
            val createdTransactions = mutableListOf<Transaction>()
            val remindersToSend = mutableListOf<RecurringTransaction>()

            db.beginTransaction()
            try {
                val rules = queryRecurringTransactions(db)
                for (rule in rules) {
                    if (!rule.isActive) continue

                    val (dueDates, nextFutureDate) = RecurringScheduleEvaluator.collectDueDates(
                        nextDueDate = rule.nextDueDate,
                        interval = rule.interval,
                        intervalCount = rule.intervalCount,
                        today = today
                    )

                    var updatedRule = rule
                    if (dueDates.isNotEmpty()) {
                        for (dueDate in dueDates) {
                            val scheduledInstant = dueDate.atTime(9, 0).atZone(zoneId).toInstant()
                            val tx = insertTransactionInDb(
                                db = db,
                                type = rule.type,
                                amount = rule.amount,
                                tagOrSource = rule.title,
                                note = "Recurring · ${rule.patternLabel}",
                                accountId = rule.accountId,
                                targetAccountId = null,
                                createdAt = scheduledInstant
                            )
                            createdTransactions.add(tx)
                        }

                        val updateDateValues = ContentValues().apply {
                            put(ExpenseDatabaseHelper.COL_NEXT_DUE_DATE, nextFutureDate.toString())
                        }
                        db.update(
                            ExpenseDatabaseHelper.TABLE_RECURRING_TRANSACTIONS,
                            updateDateValues,
                            "${ExpenseDatabaseHelper.COL_ID} = ?",
                            arrayOf(rule.id.toString())
                        )
                        updatedRule = updatedRule.copy(nextDueDate = nextFutureDate)
                    }

                    if (RecurringScheduleEvaluator.shouldSendDayBeforeReminder(updatedRule, today)) {
                        val markReminderValues = ContentValues().apply {
                            put(
                                ExpenseDatabaseHelper.COL_LAST_REMINDED_DATE,
                                updatedRule.nextDueDate.toString()
                            )
                        }
                        db.update(
                            ExpenseDatabaseHelper.TABLE_RECURRING_TRANSACTIONS,
                            markReminderValues,
                            "${ExpenseDatabaseHelper.COL_ID} = ?",
                            arrayOf(rule.id.toString())
                        )
                        remindersToSend.add(
                            updatedRule.copy(lastRemindedDate = updatedRule.nextDueDate)
                        )
                    }
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }

            RecurringProcessResult(
                createdTransactions = createdTransactions,
                dayBeforeReminders = remindersToSend
            )
        }
    }

    private fun queryRecurringTransactions(db: SQLiteDatabase): List<RecurringTransaction> {
        val sql = """
            SELECT r.${ExpenseDatabaseHelper.COL_ID},
                   r.${ExpenseDatabaseHelper.COL_TITLE},
                   r.${ExpenseDatabaseHelper.COL_TYPE},
                   r.${ExpenseDatabaseHelper.COL_AMOUNT},
                   r.${ExpenseDatabaseHelper.COL_INTERVAL_UNIT},
                   r.${ExpenseDatabaseHelper.COL_INTERVAL_COUNT},
                   r.${ExpenseDatabaseHelper.COL_NEXT_DUE_DATE},
                   r.${ExpenseDatabaseHelper.COL_LAST_REMINDED_DATE},
                   r.${ExpenseDatabaseHelper.COL_IS_ACTIVE},
                   r.${ExpenseDatabaseHelper.COL_CREATED_AT},
                   r.${ExpenseDatabaseHelper.COL_ACCOUNT_ID},
                   COALESCE(a.${ExpenseDatabaseHelper.COL_SERIAL_NUMBER}, 1),
                   COALESCE(a.${ExpenseDatabaseHelper.COL_NAME}, 'Main'),
                   COALESCE(a.${ExpenseDatabaseHelper.COL_SHORT_NAME}, 'MN')
            FROM ${ExpenseDatabaseHelper.TABLE_RECURRING_TRANSACTIONS} r
            LEFT JOIN ${ExpenseDatabaseHelper.TABLE_ACCOUNTS} a
                ON r.${ExpenseDatabaseHelper.COL_ACCOUNT_ID} = a.${ExpenseDatabaseHelper.COL_ID}
            ORDER BY r.${ExpenseDatabaseHelper.COL_NEXT_DUE_DATE} ASC, r.${ExpenseDatabaseHelper.COL_ID} DESC
        """.trimIndent()

        return db.rawQuery(sql, null).use { cursor ->
            val list = ArrayList<RecurringTransaction>(cursor.count)
            while (cursor.moveToNext()) {
                val id = cursor.getLong(0)
                val title = cursor.getString(1)
                val type = TransactionType.valueOf(cursor.getString(2))
                val amount = cursor.getString(3).toBigDecimalOrNull() ?: BigDecimal.ZERO
                val interval = RecurrenceInterval.valueOf(cursor.getString(4))
                val count = cursor.getInt(5).coerceAtLeast(1)
                val nextDueDate = LocalDate.parse(cursor.getString(6))
                val lastReminded = if (cursor.isNull(7)) null else LocalDate.parse(cursor.getString(7))
                val isActive = cursor.getInt(8) == 1
                val createdAt = Instant.ofEpochMilli(cursor.getLong(9))
                val accountId = cursor.getLong(10)
                val serial = cursor.getInt(11)
                val accName = cursor.getString(12)
                val accShort = cursor.getString(13)
                list.add(
                    RecurringTransaction(
                        id = id,
                        title = title,
                        type = type,
                        amount = amount,
                        interval = interval,
                        intervalCount = count,
                        nextDueDate = nextDueDate,
                        lastRemindedDate = lastReminded,
                        accountId = accountId,
                        accountSerialNumber = serial,
                        accountName = accName,
                        accountShortName = accShort,
                        isActive = isActive,
                        createdAt = createdAt
                    )
                )
            }
            list
        }
    }

    private fun Cursor.toTransaction(): Transaction {
        val id = getLong(0)
        val rawType = getString(1)
        val rawAmount = getString(2)
        val tag = if (isNull(3)) null else getString(3)
        val note = if (isNull(4)) null else getString(4)
        val createdAtMs = getLong(5)
        val accountId = getLong(6)
        val accountSerial = getInt(7)
        val accountName = getString(8)
        val accountShort = getString(9)
        val targetAccId = if (isNull(10)) null else getLong(10)
        val targetSerial = if (isNull(11)) null else getInt(11)
        val targetName = if (isNull(12)) null else getString(12)
        val targetShort = if (isNull(13)) null else getString(13)

        return Transaction(
            id = id,
            type = TransactionType.valueOf(rawType),
            amount = rawAmount.toBigDecimalOrNull() ?: BigDecimal.ZERO,
            tagOrSource = tag,
            note = note,
            accountId = accountId,
            accountSerialNumber = accountSerial,
            accountName = accountName,
            accountShortName = accountShort,
            targetAccountId = targetAccId,
            targetAccountSerialNumber = targetSerial,
            targetAccountName = targetName,
            targetAccountShortName = targetShort,
            createdAt = Instant.ofEpochMilli(createdAtMs)
        )
    }

    companion object {
        private val TRANSACTION_JOIN_PROJECTION = """
            t.${ExpenseDatabaseHelper.COL_ID},
            t.${ExpenseDatabaseHelper.COL_TYPE},
            t.${ExpenseDatabaseHelper.COL_AMOUNT},
            t.${ExpenseDatabaseHelper.COL_TAG_OR_SOURCE},
            t.${ExpenseDatabaseHelper.COL_NOTE},
            t.${ExpenseDatabaseHelper.COL_CREATED_AT},
            t.${ExpenseDatabaseHelper.COL_ACCOUNT_ID},
            COALESCE(a.${ExpenseDatabaseHelper.COL_SERIAL_NUMBER}, 1),
            COALESCE(a.${ExpenseDatabaseHelper.COL_NAME}, 'Main'),
            COALESCE(a.${ExpenseDatabaseHelper.COL_SHORT_NAME}, 'MN'),
            t.${ExpenseDatabaseHelper.COL_TARGET_ACCOUNT_ID},
            ta.${ExpenseDatabaseHelper.COL_SERIAL_NUMBER},
            ta.${ExpenseDatabaseHelper.COL_NAME},
            ta.${ExpenseDatabaseHelper.COL_SHORT_NAME}
        """.trimIndent()
    }
}
