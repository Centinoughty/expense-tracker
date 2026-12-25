package com.expensetracker.app.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import com.expensetracker.core.analytics.BudgetAlertEvaluator
import com.expensetracker.core.analytics.CreditCardScheduleEvaluator
import com.expensetracker.core.analytics.RecurringScheduleEvaluator
import com.expensetracker.core.data.ExpenseRepository
import com.expensetracker.core.model.Account
import com.expensetracker.core.model.Budget
import com.expensetracker.core.model.Category
import com.expensetracker.core.model.CreditCardReminder
import com.expensetracker.core.model.DebtBorrowing
import com.expensetracker.core.model.DebtDirection
import com.expensetracker.core.model.DebtRepayment
import com.expensetracker.core.model.LocalDatabaseInfo
import com.expensetracker.core.model.RecurrenceInterval
import com.expensetracker.core.model.RecurringProcessResult
import com.expensetracker.core.model.RecurringTransaction
import com.expensetracker.core.model.Transaction
import com.expensetracker.core.model.TransactionCursor
import com.expensetracker.core.model.TransactionPage
import com.expensetracker.core.model.TransactionType
import com.expensetracker.core.model.UserSettings
import com.expensetracker.core.validation.InputValidator
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.math.BigDecimal
import java.math.RoundingMode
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

    private val dbSwapLock = Any()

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
        tagOrSource = InputValidator.normalizeCategoryName(tag).ifEmpty { null },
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
        tagOrSource = InputValidator.normalizeCategoryName(source).ifEmpty { null },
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
                require(fromAcc.isActive && !fromAcc.isDebt && !fromAcc.isCreditCard) {
                    "Source wallet must be an active regular funding account"
                }
                require(toAcc.isActive && !toAcc.isDebt && !toAcc.isCreditCard) {
                    "Destination wallet must be an active regular funding account"
                }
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
        if (type == TransactionType.EXPENSE || type == TransactionType.INCOME) {
            require(resolvedAccount.isActive && !resolvedAccount.isDebt) {
                "Selected wallet is inactive or cannot be used for this transaction"
            }
            if (type == TransactionType.INCOME) {
                require(!resolvedAccount.isCreditCard) {
                    "Income cannot be added directly to a credit card account"
                }
            }
            if (type == TransactionType.EXPENSE && resolvedAccount.isCreditCard) {
                val limit = resolvedAccount.creditLimit
                if (limit != null) {
                    val currentUsed = queryCreditCardUsedBalance(db, resolvedAccount.id)
                    val available = limit.subtract(currentUsed).max(BigDecimal.ZERO)
                        .setScale(2, RoundingMode.HALF_UP)
                    require(currentUsed.add(amount) <= limit) {
                        "Exceeds credit limit (${available.toPlainString()} available)"
                    }
                }
            }
        }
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

        if (tagOrSource != null &&
            (type == TransactionType.EXPENSE || type == TransactionType.INCOME)
        ) {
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
        val clean = InputValidator.normalizeCategoryName(tagName)
        if (clean.isEmpty()) return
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
            arrayOf(clean, timestampMs)
        )
    }

    private fun ensureCategoryExists(
        db: SQLiteDatabase,
        name: String,
        type: TransactionType,
        timestampMs: Long
    ) {
        val clean = InputValidator.normalizeCategoryName(name)
        if (clean.isEmpty()) return
        db.execSQL(
            """
            INSERT OR IGNORE INTO ${ExpenseDatabaseHelper.TABLE_CATEGORIES} (
                ${ExpenseDatabaseHelper.COL_CATEGORY_NAME},
                ${ExpenseDatabaseHelper.COL_TYPE},
                ${ExpenseDatabaseHelper.COL_CREATED_AT}
            ) VALUES (?, ?, ?)
            """.trimIndent(),
            arrayOf(clean, type.name, timestampMs)
        )
    }

    override suspend fun getTransactionsPage(
        cursor: TransactionCursor?,
        pageSize: Int,
        typeFilter: TransactionType?,
        searchQuery: String?,
        startInclusive: Instant?,
        endExclusive: Instant?,
        typesFilter: Collection<TransactionType>?
    ): Result<TransactionPage> = withContext(ioDispatcher) {
        runCatching {
            val safePageSize = pageSize.coerceIn(1, 200)

            val filterClauses = mutableListOf<String>()
            val filterArgs = mutableListOf<String>()

            if (!typesFilter.isNullOrEmpty()) {
                val placeholders = typesFilter.joinToString(",") { "?" }
                filterClauses.add("t.${ExpenseDatabaseHelper.COL_TYPE} IN ($placeholders)")
                typesFilter.forEach { filterArgs.add(it.name) }
            } else if (typeFilter != null) {
                filterClauses.add("t.${ExpenseDatabaseHelper.COL_TYPE} = ?")
                filterArgs.add(typeFilter.name)
            }

            if (startInclusive != null) {
                filterClauses.add("t.${ExpenseDatabaseHelper.COL_CREATED_AT} >= ?")
                filterArgs.add(startInclusive.toEpochMilli().toString())
            }

            if (endExclusive != null) {
                filterClauses.add("t.${ExpenseDatabaseHelper.COL_CREATED_AT} < ?")
                filterArgs.add(endExclusive.toEpochMilli().toString())
            }

            val trimmedSearch = searchQuery?.trim().orEmpty()
            if (trimmedSearch.isNotEmpty()) {
                val pattern = "%${trimmedSearch.lowercase()}%"
                filterClauses.add(
                    "(LOWER(COALESCE(t.${ExpenseDatabaseHelper.COL_TAG_OR_SOURCE}, '')) LIKE ? " +
                        "OR LOWER(COALESCE(t.${ExpenseDatabaseHelper.COL_NOTE}, '')) LIKE ? " +
                        "OR LOWER(COALESCE(a.${ExpenseDatabaseHelper.COL_NAME}, '')) LIKE ? " +
                        "OR LOWER(COALESCE(a.${ExpenseDatabaseHelper.COL_SHORT_NAME}, '')) LIKE ? " +
                        "OR LOWER(COALESCE(ta.${ExpenseDatabaseHelper.COL_NAME}, '')) LIKE ? " +
                        "OR LOWER(COALESCE(ta.${ExpenseDatabaseHelper.COL_SHORT_NAME}, '')) LIKE ? " +
                        "OR t.${ExpenseDatabaseHelper.COL_AMOUNT} LIKE ?)"
                )
                repeat(7) { filterArgs.add(pattern) }
            }

            queryTransactionsPage(
                filterClauses = filterClauses,
                filterArgs = filterArgs,
                cursor = cursor,
                pageSize = pageSize
            )
        }
    }

    private fun queryTransactionsPage(
        filterClauses: List<String>,
        filterArgs: List<String>,
        cursor: TransactionCursor?,
        pageSize: Int
    ): TransactionPage {
        val safePageSize = pageSize.coerceIn(1, 500)
        val fromJoin = """
            FROM ${ExpenseDatabaseHelper.TABLE_TRANSACTIONS} t
            LEFT JOIN ${ExpenseDatabaseHelper.TABLE_ACCOUNTS} a
                ON t.${ExpenseDatabaseHelper.COL_ACCOUNT_ID} = a.${ExpenseDatabaseHelper.COL_ID}
            LEFT JOIN ${ExpenseDatabaseHelper.TABLE_ACCOUNTS} ta
                ON t.${ExpenseDatabaseHelper.COL_TARGET_ACCOUNT_ID} = ta.${ExpenseDatabaseHelper.COL_ID}
        """.trimIndent()

        val filterWhereSql = if (filterClauses.isEmpty()) "" else "WHERE ${filterClauses.joinToString(" AND ")}"
        val db = dbHelper.readableDatabase

        val totalCount = db.rawQuery(
            "SELECT COUNT(*) $fromJoin $filterWhereSql",
            filterArgs.toTypedArray()
        ).use { countCursor ->
            if (countCursor.moveToFirst()) countCursor.getInt(0) else 0
        }

        val pageClauses = filterClauses.toMutableList()
        val pageArgs = filterArgs.toMutableList()
        if (cursor != null) {
            pageClauses.add(
                "(t.${ExpenseDatabaseHelper.COL_CREATED_AT} < ? " +
                    "OR (t.${ExpenseDatabaseHelper.COL_CREATED_AT} = ? AND t.${ExpenseDatabaseHelper.COL_ID} < ?))"
            )
            val ts = cursor.createdAtEpochMs.toString()
            pageArgs.add(ts)
            pageArgs.add(ts)
            pageArgs.add(cursor.id.toString())
        }
        val pageWhereSql = if (pageClauses.isEmpty()) "" else "WHERE ${pageClauses.joinToString(" AND ")}"
        val queryArgs = pageArgs + listOf((safePageSize + 1).toString())

        val pageSql = """
            SELECT ${TRANSACTION_JOIN_PROJECTION}
            $fromJoin
            $pageWhereSql
            ORDER BY t.${ExpenseDatabaseHelper.COL_CREATED_AT} DESC, t.${ExpenseDatabaseHelper.COL_ID} DESC
            LIMIT ?
        """.trimIndent()

        val rows = mutableListOf<Transaction>()
        db.rawQuery(pageSql, queryArgs.toTypedArray()).use { rowCursor ->
            while (rowCursor.moveToNext()) {
                rows.add(rowCursor.toTransaction())
            }
        }

        val hasMore = rows.size > safePageSize
        val items = if (hasMore) rows.take(safePageSize) else rows
        val nextCursor = if (hasMore) {
            items.lastOrNull()?.let { TransactionCursor(it.createdAt.toEpochMilli(), it.id) }
        } else {
            null
        }

        return TransactionPage(
            items = items,
            nextCursor = nextCursor,
            pageSize = safePageSize,
            hasMore = hasMore,
            totalCount = totalCount
        )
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

    override suspend fun updateTransaction(
        id: Long,
        amount: BigDecimal,
        accountId: Long,
        targetAccountId: Long?,
        tagOrSource: String?,
        note: String?,
        createdAt: Instant
    ): Result<Transaction> = withContext(ioDispatcher) {
        runCatching {
            val scaledAmount = amount.setScale(2, RoundingMode.HALF_UP)
            require(scaledAmount > BigDecimal.ZERO) { "Amount must be greater than zero" }
            require(scaledAmount <= InputValidator.MAX_AMOUNT) { "Amount cannot exceed 9999999.99" }
            val cleanNote = note?.trim()?.takeIf { it.isNotEmpty() }

            val db = dbHelper.writableDatabase
            db.beginTransaction()
            try {
                val querySql = """
                    SELECT $TRANSACTION_JOIN_PROJECTION
                    FROM ${ExpenseDatabaseHelper.TABLE_TRANSACTIONS} t
                    LEFT JOIN ${ExpenseDatabaseHelper.TABLE_ACCOUNTS} a
                        ON t.${ExpenseDatabaseHelper.COL_ACCOUNT_ID} = a.${ExpenseDatabaseHelper.COL_ID}
                    LEFT JOIN ${ExpenseDatabaseHelper.TABLE_ACCOUNTS} ta
                        ON t.${ExpenseDatabaseHelper.COL_TARGET_ACCOUNT_ID} = ta.${ExpenseDatabaseHelper.COL_ID}
                    WHERE t.${ExpenseDatabaseHelper.COL_ID} = ?
                """.trimIndent()

                val existing = db.rawQuery(querySql, arrayOf(id.toString())).use { cursor ->
                    if (cursor.moveToFirst()) cursor.toTransaction() else null
                } ?: error("Transaction not found")

                var resolvedTagOrSource = existing.tagOrSource
                var resolvedAccountId = existing.accountId
                var resolvedTargetId: Long? = existing.targetAccountId

                when (existing.type) {
                    TransactionType.EXPENSE -> {
                        val wallet = queryAccountById(db, accountId) ?: error("Wallet not found")
                        require(wallet.isActive && !wallet.isDebt) {
                            "Select an active regular wallet or credit card"
                        }
                        if (wallet.isCreditCard) {
                            val limit = wallet.creditLimit
                            if (limit != null) {
                                val currentUsed = queryCreditCardUsedBalance(db, wallet.id)
                                val priorCardExpense = if (existing.accountId == wallet.id) existing.amount else BigDecimal.ZERO
                                val otherUsed = currentUsed.subtract(priorCardExpense).max(BigDecimal.ZERO)
                                val available = limit.subtract(otherUsed).max(BigDecimal.ZERO)
                                    .setScale(2, RoundingMode.HALF_UP)
                                require(otherUsed.add(scaledAmount) <= limit) {
                                    "Exceeds credit limit (${available.toPlainString()} available)"
                                }
                            }
                        }
                        resolvedAccountId = wallet.id
                        resolvedTargetId = null
                        resolvedTagOrSource = InputValidator.normalizeCategoryName(tagOrSource).ifEmpty { null }
                    }

                    TransactionType.INCOME -> {
                        val wallet = queryAccountById(db, accountId) ?: error("Wallet not found")
                        require(wallet.isActive && !wallet.isDebt && !wallet.isCreditCard) {
                            "Income can only be stored in an active debit wallet"
                        }
                        resolvedAccountId = wallet.id
                        resolvedTargetId = null
                        resolvedTagOrSource = InputValidator.normalizeCategoryName(tagOrSource).ifEmpty { null }
                    }

                    TransactionType.TRANSFER -> {
                        val fromAcc = queryAccountById(db, accountId) ?: error("Source wallet not found")
                        val targetId = targetAccountId ?: error("Destination wallet is required")
                        val toAcc = queryAccountById(db, targetId) ?: error("Destination wallet not found")
                        require(fromAcc.id != toAcc.id) { "Source and destination wallets must differ" }
                        require(fromAcc.isActive && !fromAcc.isDebt && !fromAcc.isCreditCard &&
                            toAcc.isActive && !toAcc.isDebt && !toAcc.isCreditCard) {
                            "Transfers require active regular debit wallets"
                        }
                        resolvedAccountId = fromAcc.id
                        resolvedTargetId = toAcc.id
                        resolvedTagOrSource = "${fromAcc.shortName} → ${toAcc.shortName}"
                    }

                    TransactionType.CREDIT_CARD_SETTLEMENT -> {
                        val fromAcc = queryAccountById(db, accountId) ?: error("Funding wallet not found")
                        val cardId = targetAccountId ?: error("Credit card is required")
                        val cardAcc = queryAccountById(db, cardId) ?: error("Credit card not found")
                        require(fromAcc.isActive && !fromAcc.isDebt && !fromAcc.isCreditCard) {
                            "Select an active regular debit wallet to pay from"
                        }
                        require(cardAcc.isActive && !cardAcc.isDebt && cardAcc.isCreditCard) {
                            "Target account must be an active credit card"
                        }
                        val currentUsed = queryCreditCardUsedBalance(db, cardAcc.id)
                        val priorSettlement = if (existing.targetAccountId == cardAcc.id) existing.amount else BigDecimal.ZERO
                        val maxSettleable = currentUsed.add(priorSettlement).setScale(2, RoundingMode.HALF_UP)
                        require(scaledAmount <= maxSettleable) {
                            "Settlement exceeds card unsettled balance (${maxSettleable.toPlainString()})"
                        }
                        resolvedAccountId = fromAcc.id
                        resolvedTargetId = cardAcc.id
                        resolvedTagOrSource = "${fromAcc.shortName} -> ${cardAcc.shortName}"
                    }

                    TransactionType.DEBT_REPAYMENT,
                    TransactionType.DEBT_LENDING,
                    TransactionType.DEBT_COLLECTION,
                    TransactionType.DEBT_BORROWING -> {
                        error("Debt entries are managed inside Debt Management")
                    }
                }

                val values = ContentValues().apply {
                    put(ExpenseDatabaseHelper.COL_AMOUNT, scaledAmount.toPlainString())
                    put(ExpenseDatabaseHelper.COL_ACCOUNT_ID, resolvedAccountId)
                    if (resolvedTargetId != null) {
                        put(ExpenseDatabaseHelper.COL_TARGET_ACCOUNT_ID, resolvedTargetId)
                    } else {
                        putNull(ExpenseDatabaseHelper.COL_TARGET_ACCOUNT_ID)
                    }
                    if (resolvedTagOrSource != null) {
                        put(ExpenseDatabaseHelper.COL_TAG_OR_SOURCE, resolvedTagOrSource)
                    } else {
                        putNull(ExpenseDatabaseHelper.COL_TAG_OR_SOURCE)
                    }
                    if (cleanNote != null) {
                        put(ExpenseDatabaseHelper.COL_NOTE, cleanNote)
                    } else {
                        putNull(ExpenseDatabaseHelper.COL_NOTE)
                    }
                    put(ExpenseDatabaseHelper.COL_CREATED_AT, createdAt.toEpochMilli())
                }
                db.update(
                    ExpenseDatabaseHelper.TABLE_TRANSACTIONS,
                    values,
                    "${ExpenseDatabaseHelper.COL_ID} = ?",
                    arrayOf(id.toString())
                )

                if (resolvedTagOrSource != null &&
                    (existing.type == TransactionType.EXPENSE || existing.type == TransactionType.INCOME)
                ) {
                    val nowMs = System.currentTimeMillis()
                    if (existing.type == TransactionType.EXPENSE) {
                        upsertTag(db, resolvedTagOrSource, nowMs)
                    }
                    ensureCategoryExists(db, resolvedTagOrSource, existing.type, nowMs)
                }

                val updated = db.rawQuery(querySql, arrayOf(id.toString())).use { cursor ->
                    if (cursor.moveToFirst()) cursor.toTransaction() else null
                } ?: error("Transaction not found")

                db.setTransactionSuccessful()
                updated
            } finally {
                db.endTransaction()
            }
        }
    }

    override suspend fun deleteTransaction(id: Long): Result<Unit> = withContext(ioDispatcher) {
        runCatching {
            val db = dbHelper.writableDatabase
            db.beginTransaction()
            try {
                // If this transaction came from a debt repayment, sync borrowing state cleanly
                val linkedBorrowingId = db.rawQuery(
                    """
                    SELECT ${ExpenseDatabaseHelper.COL_BORROWING_ID}
                    FROM ${ExpenseDatabaseHelper.TABLE_DEBT_REPAYMENTS}
                    WHERE ${ExpenseDatabaseHelper.COL_TRANSACTION_ID} = ?
                    """.trimIndent(),
                    arrayOf(id.toString())
                ).use { cursor ->
                    if (cursor.moveToFirst()) cursor.getLong(0) else null
                }

                if (linkedBorrowingId != null) {
                    db.delete(
                        ExpenseDatabaseHelper.TABLE_DEBT_REPAYMENTS,
                        "${ExpenseDatabaseHelper.COL_TRANSACTION_ID} = ?",
                        arrayOf(id.toString())
                    )
                    recalculateBorrowingSettledState(db, linkedBorrowingId)
                }

                // If this transaction was an initial lending payout, remove the lending record & its repayments cleanly
                val linkedLendingIds = mutableListOf<Long>()
                db.rawQuery(
                    """
                    SELECT ${ExpenseDatabaseHelper.COL_ID}
                    FROM ${ExpenseDatabaseHelper.TABLE_DEBT_BORROWINGS}
                    WHERE ${ExpenseDatabaseHelper.COL_LENDING_TRANSACTION_ID} = ?
                    """.trimIndent(),
                    arrayOf(id.toString())
                ).use { cursor ->
                    while (cursor.moveToNext()) {
                        linkedLendingIds.add(cursor.getLong(0))
                    }
                }
                for (lendingId in linkedLendingIds) {
                    deleteDebtBorrowingInDb(db, lendingId)
                }

                db.delete(
                    ExpenseDatabaseHelper.TABLE_TRANSACTIONS,
                    "${ExpenseDatabaseHelper.COL_ID} = ?",
                    arrayOf(id.toString())
                )
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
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
            val clean = InputValidator.normalizeCategoryName(name)
            require(clean.isNotEmpty()) { "Category name cannot be empty" }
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
            val clean = InputValidator.normalizeCategoryName(newName)
            require(clean.isNotEmpty()) { "Category name cannot be empty" }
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
            val db = dbHelper.writableDatabase
            ensureDefaultAccount(db)
            ensureBuiltInDebtAccountInDb(db)
            queryAccountsWithBalances(db)
        }
    }

    private fun queryCreditCardUsedBalance(db: SQLiteDatabase, cardAccountId: Long): BigDecimal {
        var used = BigDecimal.ZERO
        val sql = """
            SELECT ${ExpenseDatabaseHelper.COL_TYPE},
                   ${ExpenseDatabaseHelper.COL_AMOUNT},
                   ${ExpenseDatabaseHelper.COL_ACCOUNT_ID},
                   ${ExpenseDatabaseHelper.COL_TARGET_ACCOUNT_ID}
            FROM ${ExpenseDatabaseHelper.TABLE_TRANSACTIONS}
            WHERE ${ExpenseDatabaseHelper.COL_ACCOUNT_ID} = ?
               OR ${ExpenseDatabaseHelper.COL_TARGET_ACCOUNT_ID} = ?
        """.trimIndent()
        db.rawQuery(sql, arrayOf(cardAccountId.toString(), cardAccountId.toString())).use { cursor ->
            while (cursor.moveToNext()) {
                val txType = TransactionType.valueOf(cursor.getString(0))
                val amt = cursor.getString(1).toBigDecimalOrNull() ?: BigDecimal.ZERO
                val accId = cursor.getLong(2)
                val targetId = if (cursor.isNull(3)) null else cursor.getLong(3)
                when (txType) {
                    TransactionType.EXPENSE -> if (accId == cardAccountId) used = used.add(amt)
                    TransactionType.CREDIT_CARD_SETTLEMENT -> if (targetId == cardAccountId) used = used.subtract(amt)
                    TransactionType.INCOME, TransactionType.DEBT_COLLECTION, TransactionType.DEBT_BORROWING ->
                        if (accId == cardAccountId) used = used.subtract(amt)
                    TransactionType.DEBT_REPAYMENT, TransactionType.DEBT_LENDING ->
                        if (accId == cardAccountId) used = used.add(amt)
                    TransactionType.TRANSFER -> {
                        if (accId == cardAccountId) used = used.add(amt)
                        if (targetId == cardAccountId) used = used.subtract(amt)
                    }
                }
            }
        }
        return used.max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP)
    }

    private fun queryAccountsWithBalances(db: SQLiteDatabase): List<Account> {
        val rawAccounts = queryRawAccounts(db)
        val regularBalances = HashMap<Long, BigDecimal>()
        val cardUsedBalances = HashMap<Long, BigDecimal>()
        val cardIds = rawAccounts.filter { it.isCreditCard }.map { it.id }.toHashSet()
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
                    TransactionType.INCOME, TransactionType.DEBT_COLLECTION, TransactionType.DEBT_BORROWING -> {
                        if (accId in cardIds) {
                            cardUsedBalances[accId] = (cardUsedBalances[accId] ?: BigDecimal.ZERO).subtract(amount)
                        } else {
                            regularBalances[accId] = (regularBalances[accId] ?: BigDecimal.ZERO).add(amount)
                        }
                    }
                    TransactionType.EXPENSE, TransactionType.DEBT_REPAYMENT, TransactionType.DEBT_LENDING -> {
                        if (accId in cardIds) {
                            cardUsedBalances[accId] = (cardUsedBalances[accId] ?: BigDecimal.ZERO).add(amount)
                        } else {
                            regularBalances[accId] = (regularBalances[accId] ?: BigDecimal.ZERO).subtract(amount)
                        }
                    }
                    TransactionType.TRANSFER -> {
                        regularBalances[accId] = (regularBalances[accId] ?: BigDecimal.ZERO).subtract(amount)
                        if (targetId != null) {
                            regularBalances[targetId] = (regularBalances[targetId] ?: BigDecimal.ZERO).add(amount)
                        }
                    }
                    TransactionType.CREDIT_CARD_SETTLEMENT -> {
                        regularBalances[accId] = (regularBalances[accId] ?: BigDecimal.ZERO).subtract(amount)
                        if (targetId != null && targetId in cardIds) {
                            cardUsedBalances[targetId] = (cardUsedBalances[targetId] ?: BigDecimal.ZERO).subtract(amount)
                        }
                    }
                }
            }
        }
        val outstandingDebt = queryTotalOutstandingDebt(db)
        return rawAccounts.map { account ->
            val resolvedBalance = when {
                account.isDebt -> outstandingDebt
                account.isCreditCard -> (cardUsedBalances[account.id] ?: BigDecimal.ZERO)
                    .max(BigDecimal.ZERO)
                    .setScale(2, RoundingMode.HALF_UP)
                else -> (regularBalances[account.id] ?: BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP)
            }
            account.copy(balance = resolvedBalance)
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
                    val nextSerial = nextRegularAccountSerial(db)
                    val hasActiveDefault = hasActiveDefaultRegularAccount(db)

                    val now = Instant.now()
                    val isDefault = !hasActiveDefault
                    val values = ContentValues().apply {
                        put(ExpenseDatabaseHelper.COL_SERIAL_NUMBER, nextSerial)
                        put(ExpenseDatabaseHelper.COL_NAME, cleanName)
                        put(ExpenseDatabaseHelper.COL_SHORT_NAME, cleanShort)
                        put(ExpenseDatabaseHelper.COL_IS_DEFAULT, if (isDefault) 1 else 0)
                        put(ExpenseDatabaseHelper.COL_IS_ACTIVE, 1)
                        put(ExpenseDatabaseHelper.COL_IS_DEBT, 0)
                        put(ExpenseDatabaseHelper.COL_IS_CREDIT_CARD, 0)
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
                        isActive = true,
                        isDebt = false,
                        isCreditCard = false,
                        balance = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                        createdAt = now
                    )
                } finally {
                    db.endTransaction()
                }
            }
        }

    override suspend fun addCreditCardAccount(
        name: String,
        shortName: String,
        creditLimit: BigDecimal,
        billingDay: Int,
        settlementDay: Int,
        plannedSettlementAccountId: Long?
    ): Result<Account> = withContext(ioDispatcher) {
        runCatching {
            val cleanName = name.trim()
            val cleanShort = shortName.trim().uppercase()
            val scaledLimit = creditLimit.setScale(2, RoundingMode.HALF_UP)
            require(scaledLimit > BigDecimal.ZERO) { "Credit limit must be greater than zero" }
            val safeBilling = billingDay.coerceIn(1, 31)
            val safeSettlement = settlementDay.coerceIn(1, 31)

            val db = dbHelper.writableDatabase
            db.beginTransaction()
            try {
                val resolvedPlannedId = plannedSettlementAccountId?.let { pid ->
                    val planAcc = queryAccountById(db, pid)
                    require(planAcc != null && planAcc.isActive && !planAcc.isDebt && !planAcc.isCreditCard) {
                        "Planned settlement account must be an active regular account"
                    }
                    planAcc.id
                }
                val nextSerial = nextRegularAccountSerial(db)
                val now = Instant.now()
                val values = ContentValues().apply {
                    put(ExpenseDatabaseHelper.COL_SERIAL_NUMBER, nextSerial)
                    put(ExpenseDatabaseHelper.COL_NAME, cleanName)
                    put(ExpenseDatabaseHelper.COL_SHORT_NAME, cleanShort)
                    put(ExpenseDatabaseHelper.COL_IS_DEFAULT, 0)
                    put(ExpenseDatabaseHelper.COL_IS_ACTIVE, 1)
                    put(ExpenseDatabaseHelper.COL_IS_DEBT, 0)
                    put(ExpenseDatabaseHelper.COL_IS_CREDIT_CARD, 1)
                    put(ExpenseDatabaseHelper.COL_CREDIT_LIMIT, scaledLimit.toPlainString())
                    put(ExpenseDatabaseHelper.COL_BILLING_DAY, safeBilling)
                    put(ExpenseDatabaseHelper.COL_SETTLEMENT_DAY, safeSettlement)
                    if (resolvedPlannedId != null) {
                        put(ExpenseDatabaseHelper.COL_PLANNED_SETTLEMENT_ACCOUNT_ID, resolvedPlannedId)
                    } else {
                        putNull(ExpenseDatabaseHelper.COL_PLANNED_SETTLEMENT_ACCOUNT_ID)
                    }
                    put(ExpenseDatabaseHelper.COL_CREATED_AT, now.toEpochMilli())
                }
                val id = db.insertOrThrow(ExpenseDatabaseHelper.TABLE_ACCOUNTS, null, values)
                db.setTransactionSuccessful()
                Account(
                    id = id,
                    serialNumber = nextSerial,
                    name = cleanName,
                    shortName = cleanShort,
                    isDefault = false,
                    isActive = true,
                    isDebt = false,
                    isCreditCard = true,
                    creditLimit = scaledLimit,
                    billingDay = safeBilling,
                    settlementDay = safeSettlement,
                    plannedSettlementAccountId = resolvedPlannedId,
                    balance = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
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
                val existing = queryAccountById(db, id) ?: error("Account not found")
                require(!existing.isDebt) { "Built-in Debt Account cannot be renamed" }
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
                queryAccountsWithBalances(db).firstOrNull { it.id == id } ?: error("Account not found")
            }
        }

    override suspend fun updateCreditCardAccount(
        id: Long,
        name: String,
        shortName: String,
        creditLimit: BigDecimal,
        billingDay: Int,
        settlementDay: Int,
        plannedSettlementAccountId: Long?
    ): Result<Account> = withContext(ioDispatcher) {
        runCatching {
            val cleanName = name.trim()
            val cleanShort = shortName.trim().uppercase()
            val scaledLimit = creditLimit.setScale(2, RoundingMode.HALF_UP)
            require(scaledLimit > BigDecimal.ZERO) { "Credit limit must be greater than zero" }
            val safeBilling = billingDay.coerceIn(1, 31)
            val safeSettlement = settlementDay.coerceIn(1, 31)

            val db = dbHelper.writableDatabase
            val existing = queryAccountById(db, id) ?: error("Credit card not found")
            require(existing.isCreditCard && !existing.isDebt) { "Account is not a credit card" }
            val resolvedPlannedId = plannedSettlementAccountId?.let { pid ->
                val planAcc = queryAccountById(db, pid)
                require(planAcc != null && planAcc.isActive && !planAcc.isDebt && !planAcc.isCreditCard) {
                    "Planned settlement account must be an active regular account"
                }
                planAcc.id
            }

            val values = ContentValues().apply {
                put(ExpenseDatabaseHelper.COL_NAME, cleanName)
                put(ExpenseDatabaseHelper.COL_SHORT_NAME, cleanShort)
                put(ExpenseDatabaseHelper.COL_CREDIT_LIMIT, scaledLimit.toPlainString())
                put(ExpenseDatabaseHelper.COL_BILLING_DAY, safeBilling)
                put(ExpenseDatabaseHelper.COL_SETTLEMENT_DAY, safeSettlement)
                if (resolvedPlannedId != null) {
                    put(ExpenseDatabaseHelper.COL_PLANNED_SETTLEMENT_ACCOUNT_ID, resolvedPlannedId)
                } else {
                    putNull(ExpenseDatabaseHelper.COL_PLANNED_SETTLEMENT_ACCOUNT_ID)
                }
            }
            db.update(
                ExpenseDatabaseHelper.TABLE_ACCOUNTS,
                values,
                "${ExpenseDatabaseHelper.COL_ID} = ?",
                arrayOf(id.toString())
            )
            queryAccountsWithBalances(db).firstOrNull { it.id == id } ?: error("Credit card not found")
        }
    }

    override suspend fun setCreditCardPlannedAccount(
        cardAccountId: Long,
        plannedAccountId: Long?
    ): Result<Unit> = withContext(ioDispatcher) {
        runCatching {
            val db = dbHelper.writableDatabase
            val card = queryAccountById(db, cardAccountId) ?: error("Credit card not found")
            require(card.isCreditCard && !card.isDebt) { "Account is not a credit card" }
            val resolvedPlannedId = plannedAccountId?.let { pid ->
                val planAcc = queryAccountById(db, pid)
                require(planAcc != null && planAcc.isActive && !planAcc.isDebt && !planAcc.isCreditCard) {
                    "Planned settlement account must be an active regular account"
                }
                planAcc.id
            }
            val values = ContentValues().apply {
                if (resolvedPlannedId != null) {
                    put(ExpenseDatabaseHelper.COL_PLANNED_SETTLEMENT_ACCOUNT_ID, resolvedPlannedId)
                } else {
                    putNull(ExpenseDatabaseHelper.COL_PLANNED_SETTLEMENT_ACCOUNT_ID)
                }
            }
            db.update(
                ExpenseDatabaseHelper.TABLE_ACCOUNTS,
                values,
                "${ExpenseDatabaseHelper.COL_ID} = ?",
                arrayOf(cardAccountId.toString())
            )
            Unit
        }
    }

    override suspend fun settleCreditCard(
        cardAccountId: Long,
        fromAccountId: Long,
        amount: BigDecimal,
        note: String?,
        createdAt: Instant
    ): Result<Transaction> = withContext(ioDispatcher) {
        runCatching {
            val scaledAmount = amount.setScale(2, RoundingMode.HALF_UP)
            require(scaledAmount > BigDecimal.ZERO) { "Settlement amount must be greater than zero" }
            require(cardAccountId != fromAccountId) { "Select a different account to settle from" }

            val db = dbHelper.writableDatabase
            db.beginTransaction()
            try {
                val card = queryAccountById(db, cardAccountId) ?: error("Credit card not found")
                require(card.isCreditCard && card.isActive && !card.isDebt) {
                    "Select an active credit card to settle"
                }
                val funding = queryAccountById(db, fromAccountId) ?: error("Funding account not found")
                require(!funding.isDebt && !funding.isCreditCard && funding.isActive) {
                    "Select an active regular wallet or bank account to pay from"
                }

                val cardDue = queryCreditCardUsedBalance(db, card.id)
                require(cardDue > BigDecimal.ZERO) { "This credit card has no unsettled amount" }
                require(scaledAmount <= cardDue) {
                    "Settlement exceeds unsettled card balance (${cardDue.toPlainString()})"
                }

                val tx = insertTransactionInDb(
                    db = db,
                    type = TransactionType.CREDIT_CARD_SETTLEMENT,
                    amount = scaledAmount,
                    tagOrSource = "Card Bill · ${card.name}",
                    note = note?.trim()?.takeIf { it.isNotEmpty() },
                    accountId = funding.id,
                    targetAccountId = card.id,
                    createdAt = createdAt
                )
                db.setTransactionSuccessful()
                tx
            } finally {
                db.endTransaction()
            }
        }
    }

    override suspend fun processDueCreditCardReminders(today: LocalDate): Result<List<CreditCardReminder>> =
        withContext(ioDispatcher) {
            runCatching {
                val db = dbHelper.writableDatabase
                val accounts = queryAccountsWithBalances(db)
                val alreadySent = HashSet<String>()
                db.rawQuery(
                    """
                    SELECT ${ExpenseDatabaseHelper.COL_ACCOUNT_ID},
                           ${ExpenseDatabaseHelper.COL_SETTLEMENT_DATE},
                           ${ExpenseDatabaseHelper.COL_DAYS_BEFORE}
                    FROM ${ExpenseDatabaseHelper.TABLE_CREDIT_CARD_REMINDERS}
                    """.trimIndent(),
                    null
                ).use { cursor ->
                    while (cursor.moveToNext()) {
                        val accId = cursor.getLong(0)
                        val date = LocalDate.parse(cursor.getString(1))
                        val days = cursor.getInt(2)
                        alreadySent.add(CreditCardScheduleEvaluator.reminderStorageKey(accId, date, days))
                    }
                }

                val dueReminders = CreditCardScheduleEvaluator.evaluateReminders(
                    accounts = accounts,
                    alreadySentKeys = alreadySent,
                    today = today
                )

                if (dueReminders.isNotEmpty()) {
                    val nowMs = System.currentTimeMillis()
                    db.beginTransaction()
                    try {
                        for (rem in dueReminders) {
                            val values = ContentValues().apply {
                                put(ExpenseDatabaseHelper.COL_ACCOUNT_ID, rem.accountId)
                                put(ExpenseDatabaseHelper.COL_SETTLEMENT_DATE, rem.settlementDate.toString())
                                put(ExpenseDatabaseHelper.COL_DAYS_BEFORE, rem.daysRemaining)
                                put(ExpenseDatabaseHelper.COL_CREATED_AT, nowMs)
                            }
                            db.insertWithOnConflict(
                                ExpenseDatabaseHelper.TABLE_CREDIT_CARD_REMINDERS,
                                null,
                                values,
                                SQLiteDatabase.CONFLICT_IGNORE
                            )
                        }
                        db.setTransactionSuccessful()
                    } finally {
                        db.endTransaction()
                    }
                }
                dueReminders
            }
        }

    private fun nextRegularAccountSerial(db: SQLiteDatabase): Int {
        return db.rawQuery(
            """
            SELECT COALESCE(MAX(${ExpenseDatabaseHelper.COL_SERIAL_NUMBER}), 0) + 1
            FROM ${ExpenseDatabaseHelper.TABLE_ACCOUNTS}
            WHERE ${ExpenseDatabaseHelper.COL_IS_DEBT} = 0
            """.trimIndent(),
            null
        ).use { c -> if (c.moveToFirst()) c.getInt(0).coerceAtLeast(1) else 1 }
    }

    private fun hasActiveDefaultRegularAccount(db: SQLiteDatabase): Boolean {
        return db.rawQuery(
            """
            SELECT COUNT(*) FROM ${ExpenseDatabaseHelper.TABLE_ACCOUNTS}
            WHERE ${ExpenseDatabaseHelper.COL_IS_DEFAULT} = 1
              AND ${ExpenseDatabaseHelper.COL_IS_ACTIVE} = 1
              AND ${ExpenseDatabaseHelper.COL_IS_DEBT} = 0
            """.trimIndent(),
            null
        ).use { c -> if (c.moveToFirst()) c.getInt(0) > 0 else false }
    }

    override suspend fun setDefaultAccount(id: Long): Result<Unit> = withContext(ioDispatcher) {
        runCatching {
            val db = dbHelper.writableDatabase
            db.beginTransaction()
            try {
                val target = queryAccountById(db, id) ?: error("Account not found")
                require(!target.isDebt && target.isActive) {
                    "Only active regular accounts can be set as default"
                }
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

    override suspend fun setAccountActive(id: Long, isActive: Boolean): Result<Account> =
        withContext(ioDispatcher) {
            runCatching {
                val db = dbHelper.writableDatabase
                db.beginTransaction()
                try {
                    val target = queryAccountById(db, id) ?: error("Account not found")
                    require(!target.isDebt) { "Built-in Debt Account remains permanently active" }

                    if (!isActive) {
                        val allRegular = queryRawAccounts(db)
                            .filter { !it.isDebt && it.isActive && it.id != id }
                        require(allRegular.isNotEmpty()) {
                            "At least one regular account must remain active"
                        }
                        if (!target.isCreditCard) {
                            val otherActiveFunding = allRegular.filter { !it.isCreditCard }
                            require(otherActiveFunding.isNotEmpty()) {
                                "At least one regular non-card wallet must remain active"
                            }
                        }

                        db.execSQL(
                            "UPDATE ${ExpenseDatabaseHelper.TABLE_ACCOUNTS} SET ${ExpenseDatabaseHelper.COL_IS_ACTIVE} = 0 WHERE ${ExpenseDatabaseHelper.COL_ID} = ?",
                            arrayOf(id)
                        )
                        // Clear any planned settlement link pointing to this deactivated account
                        db.execSQL(
                            "UPDATE ${ExpenseDatabaseHelper.TABLE_ACCOUNTS} SET ${ExpenseDatabaseHelper.COL_PLANNED_SETTLEMENT_ACCOUNT_ID} = NULL WHERE ${ExpenseDatabaseHelper.COL_PLANNED_SETTLEMENT_ACCOUNT_ID} = ?",
                            arrayOf(id)
                        )
                        // Pause any recurring transactions linked to the deactivated account
                        db.execSQL(
                            "UPDATE ${ExpenseDatabaseHelper.TABLE_RECURRING_TRANSACTIONS} SET ${ExpenseDatabaseHelper.COL_IS_ACTIVE} = 0 WHERE ${ExpenseDatabaseHelper.COL_ACCOUNT_ID} = ?",
                            arrayOf(id)
                        )
                        if (target.isDefault) {
                            db.execSQL("UPDATE ${ExpenseDatabaseHelper.TABLE_ACCOUNTS} SET ${ExpenseDatabaseHelper.COL_IS_DEFAULT} = 0")
                            val fallbackDefault = allRegular.firstOrNull { !it.isCreditCard } ?: allRegular.first()
                            db.execSQL(
                                "UPDATE ${ExpenseDatabaseHelper.TABLE_ACCOUNTS} SET ${ExpenseDatabaseHelper.COL_IS_DEFAULT} = 1 WHERE ${ExpenseDatabaseHelper.COL_ID} = ?",
                                arrayOf(fallbackDefault.id)
                            )
                        }
                    } else {
                        db.execSQL(
                            "UPDATE ${ExpenseDatabaseHelper.TABLE_ACCOUNTS} SET ${ExpenseDatabaseHelper.COL_IS_ACTIVE} = 1 WHERE ${ExpenseDatabaseHelper.COL_ID} = ?",
                            arrayOf(id)
                        )
                        db.execSQL(
                            "UPDATE ${ExpenseDatabaseHelper.TABLE_RECURRING_TRANSACTIONS} SET ${ExpenseDatabaseHelper.COL_IS_ACTIVE} = 1 WHERE ${ExpenseDatabaseHelper.COL_ACCOUNT_ID} = ?",
                            arrayOf(id)
                        )
                    }
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                }
                queryAccountsWithBalances(db).firstOrNull { it.id == id } ?: error("Account not found")
            }
        }

    override suspend fun reorderAccounts(orderedIds: List<Long>): Result<Unit> =
        withContext(ioDispatcher) {
            runCatching {
                val db = dbHelper.writableDatabase
                db.beginTransaction()
                try {
                    val regularAccounts = queryRawAccounts(db).filter { !it.isDebt }
                    val existingIds = regularAccounts.map { it.id }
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
                val target = queryAccountById(db, id) ?: error("Account not found")
                require(!target.isDebt) { "Built-in Debt Account cannot be deleted" }

                val regularAccounts = queryRawAccounts(db).filter { !it.isDebt }
                require(regularAccounts.size > 1) { "At least one wallet must remain" }
                if (target.isActive) {
                    val remainingActive = regularAccounts.filter { it.isActive && it.id != id }
                    require(remainingActive.isNotEmpty()) {
                        "At least one active wallet must remain"
                    }
                    if (!target.isCreditCard) {
                        require(remainingActive.any { !it.isCreditCard }) {
                            "At least one active regular funding wallet must remain"
                        }
                    }
                }

                val txCount = db.rawQuery(
                    """
                    SELECT COUNT(*) FROM ${ExpenseDatabaseHelper.TABLE_TRANSACTIONS}
                    WHERE ${ExpenseDatabaseHelper.COL_ACCOUNT_ID} = ? OR ${ExpenseDatabaseHelper.COL_TARGET_ACCOUNT_ID} = ?
                    """.trimIndent(),
                    arrayOf(id.toString(), id.toString())
                ).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }

                require(txCount == 0) { "Remove transactions in this wallet before deleting it" }

                val wasDefault = target.isDefault
                db.execSQL(
                    "UPDATE ${ExpenseDatabaseHelper.TABLE_ACCOUNTS} SET ${ExpenseDatabaseHelper.COL_PLANNED_SETTLEMENT_ACCOUNT_ID} = NULL WHERE ${ExpenseDatabaseHelper.COL_PLANNED_SETTLEMENT_ACCOUNT_ID} = ?",
                    arrayOf(id)
                )
                db.delete(
                    ExpenseDatabaseHelper.TABLE_CREDIT_CARD_REMINDERS,
                    "${ExpenseDatabaseHelper.COL_ACCOUNT_ID} = ?",
                    arrayOf(id.toString())
                )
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
                    val fallback = regularAccounts.firstOrNull { it.isActive && !it.isCreditCard && it.id != id }
                        ?: regularAccounts.firstOrNull { it.isActive && it.id != id }
                        ?: regularAccounts.firstOrNull { it.id != id }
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

    override suspend fun getTransactionsForAccount(
        accountId: Long,
        limit: Int
    ): Result<List<Transaction>> = getTransactionsForAccountPage(
        accountId = accountId,
        cursor = null,
        pageSize = limit
    ).map { it.items }

    override suspend fun getTransactionsForAccountPage(
        accountId: Long,
        cursor: TransactionCursor?,
        pageSize: Int
    ): Result<TransactionPage> = withContext(ioDispatcher) {
        runCatching {
            queryTransactionsPage(
                filterClauses = listOf(
                    "(t.${ExpenseDatabaseHelper.COL_ACCOUNT_ID} = ? OR t.${ExpenseDatabaseHelper.COL_TARGET_ACCOUNT_ID} = ?)"
                ),
                filterArgs = listOf(accountId.toString(), accountId.toString()),
                cursor = cursor,
                pageSize = pageSize
            )
        }
    }

    private fun Cursor.toRawAccount(): Account = Account(
        id = getLong(0),
        serialNumber = getInt(1),
        name = getString(2),
        shortName = getString(3),
        isDefault = getInt(4) == 1,
        isActive = getInt(5) == 1,
        isDebt = getInt(6) == 1,
        isCreditCard = getInt(7) == 1,
        creditLimit = if (isNull(8)) null else getString(8).toBigDecimalOrNull()?.setScale(2, RoundingMode.HALF_UP),
        billingDay = if (isNull(9)) null else getInt(9),
        settlementDay = if (isNull(10)) null else getInt(10),
        plannedSettlementAccountId = if (isNull(11)) null else getLong(11),
        createdAt = Instant.ofEpochMilli(getLong(12))
    )

    private fun queryRawAccounts(db: SQLiteDatabase): List<Account> {
        val sql = """
            SELECT ${ExpenseDatabaseHelper.COL_ID},
                   ${ExpenseDatabaseHelper.COL_SERIAL_NUMBER},
                   ${ExpenseDatabaseHelper.COL_NAME},
                   ${ExpenseDatabaseHelper.COL_SHORT_NAME},
                   ${ExpenseDatabaseHelper.COL_IS_DEFAULT},
                   ${ExpenseDatabaseHelper.COL_IS_ACTIVE},
                   ${ExpenseDatabaseHelper.COL_IS_DEBT},
                   ${ExpenseDatabaseHelper.COL_IS_CREDIT_CARD},
                   ${ExpenseDatabaseHelper.COL_CREDIT_LIMIT},
                   ${ExpenseDatabaseHelper.COL_BILLING_DAY},
                   ${ExpenseDatabaseHelper.COL_SETTLEMENT_DAY},
                   ${ExpenseDatabaseHelper.COL_PLANNED_SETTLEMENT_ACCOUNT_ID},
                   ${ExpenseDatabaseHelper.COL_CREATED_AT}
            FROM ${ExpenseDatabaseHelper.TABLE_ACCOUNTS}
            ORDER BY ${ExpenseDatabaseHelper.COL_IS_DEBT} ASC,
                     ${ExpenseDatabaseHelper.COL_SERIAL_NUMBER} ASC,
                     ${ExpenseDatabaseHelper.COL_ID} ASC
        """.trimIndent()
        return db.rawQuery(sql, null).use { cursor ->
            val list = ArrayList<Account>(cursor.count)
            while (cursor.moveToNext()) {
                list.add(cursor.toRawAccount())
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
                   ${ExpenseDatabaseHelper.COL_IS_ACTIVE},
                   ${ExpenseDatabaseHelper.COL_IS_DEBT},
                   ${ExpenseDatabaseHelper.COL_IS_CREDIT_CARD},
                   ${ExpenseDatabaseHelper.COL_CREDIT_LIMIT},
                   ${ExpenseDatabaseHelper.COL_BILLING_DAY},
                   ${ExpenseDatabaseHelper.COL_SETTLEMENT_DAY},
                   ${ExpenseDatabaseHelper.COL_PLANNED_SETTLEMENT_ACCOUNT_ID},
                   ${ExpenseDatabaseHelper.COL_CREATED_AT}
            FROM ${ExpenseDatabaseHelper.TABLE_ACCOUNTS}
            WHERE ${ExpenseDatabaseHelper.COL_ID} = ?
        """.trimIndent()
        return db.rawQuery(sql, arrayOf(id.toString())).use { cursor ->
            if (cursor.moveToFirst()) cursor.toRawAccount() else null
        }
    }

    private fun ensureDefaultAccount(db: SQLiteDatabase): Account {
        val regular = queryRawAccounts(db).filter { !it.isDebt }
        if (regular.isNotEmpty()) {
            return regular.firstOrNull { it.isActive && !it.isCreditCard && it.isDefault }
                ?: regular.firstOrNull { it.isActive && !it.isCreditCard }
                ?: regular.firstOrNull { it.isActive }
                ?: regular.first()
        }
        db.execSQL(
            """
            INSERT OR IGNORE INTO ${ExpenseDatabaseHelper.TABLE_ACCOUNTS} (
                ${ExpenseDatabaseHelper.COL_ID},
                ${ExpenseDatabaseHelper.COL_SERIAL_NUMBER},
                ${ExpenseDatabaseHelper.COL_NAME},
                ${ExpenseDatabaseHelper.COL_SHORT_NAME},
                ${ExpenseDatabaseHelper.COL_IS_DEFAULT},
                ${ExpenseDatabaseHelper.COL_IS_ACTIVE},
                ${ExpenseDatabaseHelper.COL_IS_DEBT},
                ${ExpenseDatabaseHelper.COL_CREATED_AT}
            ) VALUES (1, 1, 'Main', 'MN', 1, 1, 0, 0)
            """.trimIndent()
        )
        return queryRawAccounts(db).first { !it.isDebt }
    }

    private fun ensureBuiltInDebtAccountInDb(db: SQLiteDatabase): Account {
        val existingDebt = queryRawAccounts(db).firstOrNull { it.isDebt }
        if (existingDebt != null) {
            if (!existingDebt.isActive) {
                db.execSQL(
                    "UPDATE ${ExpenseDatabaseHelper.TABLE_ACCOUNTS} SET ${ExpenseDatabaseHelper.COL_IS_ACTIVE} = 1 WHERE ${ExpenseDatabaseHelper.COL_ID} = ?",
                    arrayOf(existingDebt.id)
                )
                return existingDebt.copy(isActive = true)
            }
            return existingDebt
        }
        val debtNameExists = db.rawQuery(
            "SELECT COUNT(*) FROM ${ExpenseDatabaseHelper.TABLE_ACCOUNTS} WHERE LOWER(${ExpenseDatabaseHelper.COL_NAME}) = 'debt account'",
            null
        ).use { c -> if (c.moveToFirst()) c.getInt(0) > 0 else false }
        val resolvedName = if (debtNameExists) "Built-in Debt Account" else "Debt Account"
        db.execSQL(
            """
            INSERT OR IGNORE INTO ${ExpenseDatabaseHelper.TABLE_ACCOUNTS} (
                ${ExpenseDatabaseHelper.COL_SERIAL_NUMBER},
                ${ExpenseDatabaseHelper.COL_NAME},
                ${ExpenseDatabaseHelper.COL_SHORT_NAME},
                ${ExpenseDatabaseHelper.COL_IS_DEFAULT},
                ${ExpenseDatabaseHelper.COL_IS_ACTIVE},
                ${ExpenseDatabaseHelper.COL_IS_DEBT},
                ${ExpenseDatabaseHelper.COL_CREATED_AT}
            ) VALUES (0, ?, 'DEBT', 0, 1, 1, 0)
            """.trimIndent(),
            arrayOf(resolvedName)
        )
        return queryRawAccounts(db).first { it.isDebt }
    }

    // --- Built-in Debt Account (Borrowings & Repayments) ---

    private fun queryTotalOutstandingDebt(db: SQLiteDatabase): BigDecimal {
        val borrowedTotal = db.rawQuery(
            """
            SELECT ${ExpenseDatabaseHelper.COL_AMOUNT}
            FROM ${ExpenseDatabaseHelper.TABLE_DEBT_BORROWINGS}
            WHERE ${ExpenseDatabaseHelper.COL_DIRECTION} = 'BORROWED'
            """.trimIndent(),
            null
        ).use { cursor ->
            var sum = BigDecimal.ZERO
            while (cursor.moveToNext()) {
                sum = sum.add(cursor.getString(0).toBigDecimalOrNull() ?: BigDecimal.ZERO)
            }
            sum
        }
        val repaidTotal = db.rawQuery(
            """
            SELECT r.${ExpenseDatabaseHelper.COL_AMOUNT}
            FROM ${ExpenseDatabaseHelper.TABLE_DEBT_REPAYMENTS} r
            INNER JOIN ${ExpenseDatabaseHelper.TABLE_DEBT_BORROWINGS} b
                ON r.${ExpenseDatabaseHelper.COL_BORROWING_ID} = b.${ExpenseDatabaseHelper.COL_ID}
            WHERE b.${ExpenseDatabaseHelper.COL_DIRECTION} = 'BORROWED'
            """.trimIndent(),
            null
        ).use { cursor ->
            var sum = BigDecimal.ZERO
            while (cursor.moveToNext()) {
                sum = sum.add(cursor.getString(0).toBigDecimalOrNull() ?: BigDecimal.ZERO)
            }
            sum
        }
        return borrowedTotal.subtract(repaidTotal).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP)
    }

    private fun recalculateBorrowingSettledState(db: SQLiteDatabase, borrowingId: Long) {
        val principal = db.rawQuery(
            "SELECT ${ExpenseDatabaseHelper.COL_AMOUNT} FROM ${ExpenseDatabaseHelper.TABLE_DEBT_BORROWINGS} WHERE ${ExpenseDatabaseHelper.COL_ID} = ?",
            arrayOf(borrowingId.toString())
        ).use { c -> if (c.moveToFirst()) c.getString(0).toBigDecimalOrNull() ?: BigDecimal.ZERO else return }

        val repaid = queryRepaidAmountForBorrowing(db, borrowingId)
        val remaining = principal.subtract(repaid)
        val isSettled = remaining.compareTo(BigDecimal.ZERO) <= 0
        val values = ContentValues().apply {
            put(ExpenseDatabaseHelper.COL_IS_SETTLED, if (isSettled) 1 else 0)
            if (isSettled) {
                put(ExpenseDatabaseHelper.COL_SETTLED_AT, System.currentTimeMillis())
            } else {
                putNull(ExpenseDatabaseHelper.COL_SETTLED_AT)
            }
        }
        db.update(
            ExpenseDatabaseHelper.TABLE_DEBT_BORROWINGS,
            values,
            "${ExpenseDatabaseHelper.COL_ID} = ?",
            arrayOf(borrowingId.toString())
        )
    }

    private fun queryRepaidAmountForBorrowing(db: SQLiteDatabase, borrowingId: Long): BigDecimal {
        return db.rawQuery(
            """
            SELECT ${ExpenseDatabaseHelper.COL_AMOUNT}
            FROM ${ExpenseDatabaseHelper.TABLE_DEBT_REPAYMENTS}
            WHERE ${ExpenseDatabaseHelper.COL_BORROWING_ID} = ?
            """.trimIndent(),
            arrayOf(borrowingId.toString())
        ).use { cursor ->
            var sum = BigDecimal.ZERO
            while (cursor.moveToNext()) {
                sum = sum.add(cursor.getString(0).toBigDecimalOrNull() ?: BigDecimal.ZERO)
            }
            sum.setScale(2, RoundingMode.HALF_UP)
        }
    }

    override suspend fun getDebtBorrowings(): Result<List<DebtBorrowing>> = withContext(ioDispatcher) {
        runCatching {
            val db = dbHelper.readableDatabase
            val repaymentsByBorrowing = HashMap<Long, MutableList<DebtRepayment>>()
            val repaymentSql = """
                SELECT r.${ExpenseDatabaseHelper.COL_ID},
                       r.${ExpenseDatabaseHelper.COL_BORROWING_ID},
                       b.${ExpenseDatabaseHelper.COL_SOURCE_NAME},
                       r.${ExpenseDatabaseHelper.COL_ACCOUNT_ID},
                       COALESCE(a.${ExpenseDatabaseHelper.COL_SERIAL_NUMBER}, 1),
                       COALESCE(a.${ExpenseDatabaseHelper.COL_NAME}, 'Main'),
                       COALESCE(a.${ExpenseDatabaseHelper.COL_SHORT_NAME}, 'MN'),
                       r.${ExpenseDatabaseHelper.COL_AMOUNT},
                       r.${ExpenseDatabaseHelper.COL_REPAYMENT_DATE},
                       r.${ExpenseDatabaseHelper.COL_NOTE},
                       r.${ExpenseDatabaseHelper.COL_TRANSACTION_ID},
                       r.${ExpenseDatabaseHelper.COL_CREATED_AT}
                FROM ${ExpenseDatabaseHelper.TABLE_DEBT_REPAYMENTS} r
                INNER JOIN ${ExpenseDatabaseHelper.TABLE_DEBT_BORROWINGS} b
                    ON r.${ExpenseDatabaseHelper.COL_BORROWING_ID} = b.${ExpenseDatabaseHelper.COL_ID}
                LEFT JOIN ${ExpenseDatabaseHelper.TABLE_ACCOUNTS} a
                    ON r.${ExpenseDatabaseHelper.COL_ACCOUNT_ID} = a.${ExpenseDatabaseHelper.COL_ID}
                ORDER BY r.${ExpenseDatabaseHelper.COL_REPAYMENT_DATE} DESC, r.${ExpenseDatabaseHelper.COL_ID} DESC
            """.trimIndent()
            db.rawQuery(repaymentSql, null).use { cursor ->
                while (cursor.moveToNext()) {
                    val bId = cursor.getLong(1)
                    val rep = DebtRepayment(
                        id = cursor.getLong(0),
                        borrowingId = bId,
                        sourceName = cursor.getString(2),
                        accountId = cursor.getLong(3),
                        accountSerialNumber = cursor.getInt(4),
                        accountName = cursor.getString(5),
                        accountShortName = cursor.getString(6),
                        amount = (cursor.getString(7).toBigDecimalOrNull() ?: BigDecimal.ZERO)
                            .setScale(2, RoundingMode.HALF_UP),
                        repaymentDate = LocalDate.parse(cursor.getString(8)),
                        note = if (cursor.isNull(9)) null else cursor.getString(9),
                        transactionId = if (cursor.isNull(10)) null else cursor.getLong(10),
                        createdAt = Instant.ofEpochMilli(cursor.getLong(11))
                    )
                    repaymentsByBorrowing.getOrPut(bId) { mutableListOf() }.add(rep)
                }
            }

            val borrowingSql = """
                SELECT b.${ExpenseDatabaseHelper.COL_ID},
                       b.${ExpenseDatabaseHelper.COL_DIRECTION},
                       b.${ExpenseDatabaseHelper.COL_SOURCE_NAME},
                       b.${ExpenseDatabaseHelper.COL_AMOUNT},
                       b.${ExpenseDatabaseHelper.COL_BORROW_DATE},
                       b.${ExpenseDatabaseHelper.COL_DUE_DATE},
                       b.${ExpenseDatabaseHelper.COL_NOTE},
                       b.${ExpenseDatabaseHelper.COL_ACCOUNT_ID},
                       a.${ExpenseDatabaseHelper.COL_SERIAL_NUMBER},
                       a.${ExpenseDatabaseHelper.COL_NAME},
                       a.${ExpenseDatabaseHelper.COL_SHORT_NAME},
                       b.${ExpenseDatabaseHelper.COL_LENDING_TRANSACTION_ID},
                       b.${ExpenseDatabaseHelper.COL_IS_SETTLED},
                       b.${ExpenseDatabaseHelper.COL_SETTLED_AT},
                       b.${ExpenseDatabaseHelper.COL_CREATED_AT}
                FROM ${ExpenseDatabaseHelper.TABLE_DEBT_BORROWINGS} b
                LEFT JOIN ${ExpenseDatabaseHelper.TABLE_ACCOUNTS} a
                    ON b.${ExpenseDatabaseHelper.COL_ACCOUNT_ID} = a.${ExpenseDatabaseHelper.COL_ID}
                ORDER BY b.${ExpenseDatabaseHelper.COL_IS_SETTLED} ASC,
                         b.${ExpenseDatabaseHelper.COL_BORROW_DATE} DESC,
                         b.${ExpenseDatabaseHelper.COL_ID} DESC
            """.trimIndent()
            db.rawQuery(borrowingSql, null).use { cursor ->
                val list = ArrayList<DebtBorrowing>(cursor.count)
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(0)
                    val direction = runCatching {
                        DebtDirection.valueOf(cursor.getString(1))
                    }.getOrDefault(DebtDirection.BORROWED)
                    val principal = (cursor.getString(3).toBigDecimalOrNull() ?: BigDecimal.ZERO)
                        .setScale(2, RoundingMode.HALF_UP)
                    val repayments = repaymentsByBorrowing[id].orEmpty()
                    val repaid = repayments.fold(BigDecimal.ZERO) { acc, item -> acc.add(item.amount) }
                        .setScale(2, RoundingMode.HALF_UP)
                    val remaining = principal.subtract(repaid).max(BigDecimal.ZERO)
                        .setScale(2, RoundingMode.HALF_UP)
                    val isSettled = cursor.getInt(12) == 1 || remaining.compareTo(BigDecimal.ZERO) <= 0
                    list.add(
                        DebtBorrowing(
                            id = id,
                            direction = direction,
                            sourceName = cursor.getString(2),
                            amount = principal,
                            repaidAmount = repaid,
                            remainingAmount = remaining,
                            borrowDate = LocalDate.parse(cursor.getString(4)),
                            dueDate = if (cursor.isNull(5)) null else LocalDate.parse(cursor.getString(5)),
                            note = if (cursor.isNull(6)) null else cursor.getString(6),
                            accountId = if (cursor.isNull(7)) null else cursor.getLong(7),
                            accountSerialNumber = if (cursor.isNull(8)) null else cursor.getInt(8),
                            accountName = if (cursor.isNull(9)) null else cursor.getString(9),
                            accountShortName = if (cursor.isNull(10)) null else cursor.getString(10),
                            lendingTransactionId = if (cursor.isNull(11)) null else cursor.getLong(11),
                            isSettled = isSettled,
                            settledAt = if (cursor.isNull(13)) null else Instant.ofEpochMilli(cursor.getLong(13)),
                            createdAt = Instant.ofEpochMilli(cursor.getLong(14)),
                            repayments = repayments
                        )
                    )
                }
                list
            }
        }
    }

    override suspend fun addDebtBorrowing(
        sourceName: String,
        amount: BigDecimal,
        borrowDate: LocalDate,
        dueDate: LocalDate?,
        note: String?,
        direction: DebtDirection,
        accountId: Long?
    ): Result<DebtBorrowing> = withContext(ioDispatcher) {
        runCatching {
            val cleanSource = sourceName.trim()
            require(cleanSource.isNotEmpty()) { "Source / person name is required" }
            val scaledAmount = amount.setScale(2, RoundingMode.HALF_UP)
            require(scaledAmount > BigDecimal.ZERO) { "Amount must be greater than zero" }
            val cleanNote = note?.trim()?.takeIf { it.isNotEmpty() }
            val now = Instant.now()
            val db = dbHelper.writableDatabase
            db.beginTransaction()
            try {
                val debtAccount = ensureBuiltInDebtAccountInDb(db)
                val resolvedAccId = accountId ?: error(
                    if (direction == DebtDirection.LENT) {
                        "Select a debit wallet or bank account to lend from"
                    } else {
                        "Select a debit wallet or bank account to add the borrowed amount into"
                    }
                )
                val targetAccount = queryAccountById(db, resolvedAccId) ?: error("Wallet not found")
                require(!targetAccount.isDebt && !targetAccount.isCreditCard && targetAccount.isActive) {
                    "Select an active debit wallet or bank account"
                }

                val txCreatedAt = if (borrowDate == LocalDate.now()) {
                    now
                } else {
                    borrowDate.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant()
                }
                val (txType, txTag) = if (direction == DebtDirection.LENT) {
                    TransactionType.DEBT_LENDING to "Lent · $cleanSource"
                } else {
                    TransactionType.DEBT_BORROWING to "Borrowed · $cleanSource"
                }
                val tx = insertTransactionInDb(
                    db = db,
                    type = txType,
                    amount = scaledAmount,
                    tagOrSource = txTag,
                    note = cleanNote,
                    accountId = targetAccount.id,
                    targetAccountId = debtAccount.id,
                    createdAt = txCreatedAt
                )
                val initialTxId = tx.id

                val values = ContentValues().apply {
                    put(ExpenseDatabaseHelper.COL_DIRECTION, direction.name)
                    put(ExpenseDatabaseHelper.COL_SOURCE_NAME, cleanSource)
                    put(ExpenseDatabaseHelper.COL_AMOUNT, scaledAmount.toPlainString())
                    put(ExpenseDatabaseHelper.COL_BORROW_DATE, borrowDate.toString())
                    if (dueDate != null) {
                        put(ExpenseDatabaseHelper.COL_DUE_DATE, dueDate.toString())
                    } else {
                        putNull(ExpenseDatabaseHelper.COL_DUE_DATE)
                    }
                    if (cleanNote != null) {
                        put(ExpenseDatabaseHelper.COL_NOTE, cleanNote)
                    } else {
                        putNull(ExpenseDatabaseHelper.COL_NOTE)
                    }
                    put(ExpenseDatabaseHelper.COL_ACCOUNT_ID, targetAccount.id)
                    put(ExpenseDatabaseHelper.COL_LENDING_TRANSACTION_ID, initialTxId)
                    put(ExpenseDatabaseHelper.COL_IS_SETTLED, 0)
                    putNull(ExpenseDatabaseHelper.COL_SETTLED_AT)
                    put(ExpenseDatabaseHelper.COL_CREATED_AT, now.toEpochMilli())
                }
                val id = db.insertOrThrow(ExpenseDatabaseHelper.TABLE_DEBT_BORROWINGS, null, values)
                db.setTransactionSuccessful()
                DebtBorrowing(
                    id = id,
                    direction = direction,
                    sourceName = cleanSource,
                    amount = scaledAmount,
                    repaidAmount = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                    remainingAmount = scaledAmount,
                    borrowDate = borrowDate,
                    dueDate = dueDate,
                    note = cleanNote,
                    accountId = targetAccount.id,
                    accountSerialNumber = targetAccount.serialNumber,
                    accountName = targetAccount.name,
                    accountShortName = targetAccount.shortName,
                    lendingTransactionId = initialTxId,
                    isSettled = false,
                    settledAt = null,
                    createdAt = now,
                    repayments = emptyList()
                )
            } finally {
                db.endTransaction()
            }
        }
    }

    override suspend fun recordDebtRepayment(
        borrowingId: Long,
        accountId: Long,
        amount: BigDecimal,
        repaymentDate: LocalDate,
        note: String?
    ): Result<DebtRepayment> = withContext(ioDispatcher) {
        runCatching {
            val scaledAmount = amount.setScale(2, RoundingMode.HALF_UP)
            require(scaledAmount > BigDecimal.ZERO) { "Repayment amount must be greater than zero" }
            val cleanNote = note?.trim()?.takeIf { it.isNotEmpty() }

            val db = dbHelper.writableDatabase
            db.beginTransaction()
            try {
                var sourceName: String? = null
                var principal = BigDecimal.ZERO
                var alreadySettled = false
                var direction = DebtDirection.BORROWED
                db.rawQuery(
                    """
                    SELECT ${ExpenseDatabaseHelper.COL_SOURCE_NAME},
                           ${ExpenseDatabaseHelper.COL_AMOUNT},
                           ${ExpenseDatabaseHelper.COL_IS_SETTLED},
                           ${ExpenseDatabaseHelper.COL_DIRECTION}
                    FROM ${ExpenseDatabaseHelper.TABLE_DEBT_BORROWINGS}
                    WHERE ${ExpenseDatabaseHelper.COL_ID} = ?
                    """.trimIndent(),
                    arrayOf(borrowingId.toString())
                ).use { cursor ->
                    if (cursor.moveToFirst()) {
                        sourceName = cursor.getString(0)
                        principal = cursor.getString(1).toBigDecimalOrNull() ?: BigDecimal.ZERO
                        alreadySettled = cursor.getInt(2) == 1
                        direction = runCatching {
                            DebtDirection.valueOf(cursor.getString(3))
                        }.getOrDefault(DebtDirection.BORROWED)
                    }
                }
                val resolvedSource = sourceName ?: error("Debt record not found")
                val alreadyRepaid = queryRepaidAmountForBorrowing(db, borrowingId)
                val remaining = principal.subtract(alreadyRepaid).max(BigDecimal.ZERO)
                    .setScale(2, RoundingMode.HALF_UP)
                require(!alreadySettled && remaining > BigDecimal.ZERO) {
                    "This debt record is already settled"
                }
                require(scaledAmount <= remaining) {
                    "Amount exceeds remaining balance (${remaining.toPlainString()})"
                }

                val targetWallet = queryAccountById(db, accountId) ?: error("Account not found")
                require(!targetWallet.isDebt && !targetWallet.isCreditCard && targetWallet.isActive) {
                    "Select an active regular wallet or bank account"
                }

                val debtAccount = ensureBuiltInDebtAccountInDb(db)
                val now = Instant.now()
                val txCreatedAt = if (repaymentDate == LocalDate.now()) {
                    now
                } else {
                    repaymentDate.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant()
                }
                val txType = if (direction == DebtDirection.LENT) {
                    TransactionType.DEBT_COLLECTION
                } else {
                    TransactionType.DEBT_REPAYMENT
                }
                val txTag = if (direction == DebtDirection.LENT) {
                    "Collected · $resolvedSource"
                } else {
                    "Debt · $resolvedSource"
                }
                val createdTx = insertTransactionInDb(
                    db = db,
                    type = txType,
                    amount = scaledAmount,
                    tagOrSource = txTag,
                    note = cleanNote,
                    accountId = targetWallet.id,
                    targetAccountId = debtAccount.id,
                    createdAt = txCreatedAt
                )

                val repValues = ContentValues().apply {
                    put(ExpenseDatabaseHelper.COL_BORROWING_ID, borrowingId)
                    put(ExpenseDatabaseHelper.COL_ACCOUNT_ID, targetWallet.id)
                    put(ExpenseDatabaseHelper.COL_AMOUNT, scaledAmount.toPlainString())
                    put(ExpenseDatabaseHelper.COL_REPAYMENT_DATE, repaymentDate.toString())
                    if (cleanNote != null) {
                        put(ExpenseDatabaseHelper.COL_NOTE, cleanNote)
                    } else {
                        putNull(ExpenseDatabaseHelper.COL_NOTE)
                    }
                    put(ExpenseDatabaseHelper.COL_TRANSACTION_ID, createdTx.id)
                    put(ExpenseDatabaseHelper.COL_CREATED_AT, now.toEpochMilli())
                }
                val repaymentId = db.insertOrThrow(
                    ExpenseDatabaseHelper.TABLE_DEBT_REPAYMENTS,
                    null,
                    repValues
                )

                val newRemaining = remaining.subtract(scaledAmount)
                if (newRemaining.compareTo(BigDecimal.ZERO) <= 0) {
                    val settleValues = ContentValues().apply {
                        put(ExpenseDatabaseHelper.COL_IS_SETTLED, 1)
                        put(ExpenseDatabaseHelper.COL_SETTLED_AT, now.toEpochMilli())
                    }
                    db.update(
                        ExpenseDatabaseHelper.TABLE_DEBT_BORROWINGS,
                        settleValues,
                        "${ExpenseDatabaseHelper.COL_ID} = ?",
                        arrayOf(borrowingId.toString())
                    )
                }

                db.setTransactionSuccessful()
                DebtRepayment(
                    id = repaymentId,
                    borrowingId = borrowingId,
                    sourceName = resolvedSource,
                    accountId = targetWallet.id,
                    accountSerialNumber = targetWallet.serialNumber,
                    accountName = targetWallet.name,
                    accountShortName = targetWallet.shortName,
                    amount = scaledAmount,
                    repaymentDate = repaymentDate,
                    note = cleanNote,
                    transactionId = createdTx.id,
                    createdAt = now
                )
            } finally {
                db.endTransaction()
            }
        }
    }

    override suspend fun deleteDebtBorrowing(borrowingId: Long): Result<Unit> = withContext(ioDispatcher) {
        runCatching {
            val db = dbHelper.writableDatabase
            db.beginTransaction()
            try {
                deleteDebtBorrowingInDb(db, borrowingId)
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            Unit
        }
    }

    private fun deleteDebtBorrowingInDb(db: SQLiteDatabase, borrowingId: Long) {
        val txIds = mutableListOf<Long>()
        db.rawQuery(
            """
            SELECT ${ExpenseDatabaseHelper.COL_LENDING_TRANSACTION_ID}
            FROM ${ExpenseDatabaseHelper.TABLE_DEBT_BORROWINGS}
            WHERE ${ExpenseDatabaseHelper.COL_ID} = ?
              AND ${ExpenseDatabaseHelper.COL_LENDING_TRANSACTION_ID} IS NOT NULL
            """.trimIndent(),
            arrayOf(borrowingId.toString())
        ).use { cursor ->
            while (cursor.moveToNext()) {
                txIds.add(cursor.getLong(0))
            }
        }
        db.rawQuery(
            """
            SELECT ${ExpenseDatabaseHelper.COL_TRANSACTION_ID}
            FROM ${ExpenseDatabaseHelper.TABLE_DEBT_REPAYMENTS}
            WHERE ${ExpenseDatabaseHelper.COL_BORROWING_ID} = ?
              AND ${ExpenseDatabaseHelper.COL_TRANSACTION_ID} IS NOT NULL
            """.trimIndent(),
            arrayOf(borrowingId.toString())
        ).use { cursor ->
            while (cursor.moveToNext()) {
                txIds.add(cursor.getLong(0))
            }
        }
        for (txId in txIds) {
            db.delete(
                ExpenseDatabaseHelper.TABLE_TRANSACTIONS,
                "${ExpenseDatabaseHelper.COL_ID} = ?",
                arrayOf(txId.toString())
            )
        }
        db.delete(
            ExpenseDatabaseHelper.TABLE_DEBT_REPAYMENTS,
            "${ExpenseDatabaseHelper.COL_BORROWING_ID} = ?",
            arrayOf(borrowingId.toString())
        )
        db.delete(
            ExpenseDatabaseHelper.TABLE_DEBT_BORROWINGS,
            "${ExpenseDatabaseHelper.COL_ID} = ?",
            arrayOf(borrowingId.toString())
        )
    }

    override suspend fun isDatabaseEmpty(): Result<Boolean> = withContext(ioDispatcher) {
        runCatching {
            synchronized(dbSwapLock) {
                isDatabaseEmptyInternal(dbHelper.readableDatabase)
            }
        }
    }

    override suspend fun importDatabaseFromFile(sourcePath: String): Result<Unit> = withContext(ioDispatcher) {
        runCatching {
            val sourceFile = File(sourcePath)
            if (!sourceFile.exists() || !sourceFile.isFile || sourceFile.length() < 100L) {
                error("Selected backup file is missing or incomplete")
            }
            if (!hasSqliteHeader(sourceFile)) {
                error("Selected file is not a valid SQLite backup")
            }

            synchronized(dbSwapLock) {
                check(isDatabaseEmptyInternal(dbHelper.readableDatabase)) {
                    "Import is only allowed when the database is empty"
                }

                val upgradeStaging = File(context.cacheDir, "import_upgrade_${System.nanoTime()}.db")
                var rollbackFile: File? = null
                try {
                    deleteSqliteSidecarFiles(upgradeStaging)
                    sourceFile.copyTo(upgradeStaging, overwrite = true)

                    validateBackupSchema(upgradeStaging)
                    upgradeAndVerifyBackup(upgradeStaging)

                    check(isDatabaseEmptyInternal(dbHelper.readableDatabase)) {
                        "Import is only allowed when the database is empty"
                    }

                    val liveDbFile = context.getDatabasePath(ExpenseDatabaseHelper.DATABASE_NAME)
                    liveDbFile.parentFile?.mkdirs()
                    if (liveDbFile.exists()) {
                        rollbackFile = File(context.cacheDir, "import_rollback_${System.nanoTime()}.db").also { rb ->
                            dbHelper.close()
                            deleteSqliteSidecarFiles(liveDbFile)
                            liveDbFile.copyTo(rb, overwrite = true)
                        }
                    } else {
                        dbHelper.close()
                        deleteSqliteSidecarFiles(liveDbFile)
                    }

                    try {
                        val tempTarget = File(liveDbFile.parentFile, "${liveDbFile.name}.import.tmp")
                        upgradeStaging.copyTo(tempTarget, overwrite = true)
                        if (!tempTarget.renameTo(liveDbFile)) {
                            tempTarget.copyTo(liveDbFile, overwrite = true)
                            tempTarget.delete()
                        }
                        deleteSqliteSidecarFiles(liveDbFile)

                        val reopened = dbHelper.writableDatabase
                        reopened.rawQuery("SELECT COUNT(*) FROM ${ExpenseDatabaseHelper.TABLE_TRANSACTIONS}", null)
                            .use { it.moveToFirst() }
                    } catch (swapError: Throwable) {
                        dbHelper.close()
                        deleteSqliteSidecarFiles(liveDbFile)
                        rollbackFile?.let { rb ->
                            if (rb.exists()) {
                                rb.copyTo(liveDbFile, overwrite = true)
                            }
                        }
                        runCatching { dbHelper.writableDatabase }
                        throw swapError
                    }
                } finally {
                    deleteSqliteSidecarFiles(upgradeStaging)
                    upgradeStaging.delete()
                    rollbackFile?.delete()
                }
                Unit
            }
        }
    }

    private fun isDatabaseEmptyInternal(db: SQLiteDatabase): Boolean {
        val zeroCountTables = listOf(
            ExpenseDatabaseHelper.TABLE_TRANSACTIONS,
            ExpenseDatabaseHelper.TABLE_DEBT_BORROWINGS,
            ExpenseDatabaseHelper.TABLE_DEBT_REPAYMENTS,
            ExpenseDatabaseHelper.TABLE_BUDGETS,
            ExpenseDatabaseHelper.TABLE_RECURRING_TRANSACTIONS,
            ExpenseDatabaseHelper.TABLE_CATEGORIES,
            ExpenseDatabaseHelper.TABLE_TAGS,
            ExpenseDatabaseHelper.TABLE_CREDIT_CARD_REMINDERS
        )
        for (table in zeroCountTables) {
            val count = querySingleLong(db, "SELECT COUNT(*) FROM $table")
            if (count > 0L) return false
        }
        val regularAccounts = querySingleLong(
            db,
            "SELECT COUNT(*) FROM ${ExpenseDatabaseHelper.TABLE_ACCOUNTS} WHERE ${ExpenseDatabaseHelper.COL_IS_DEBT} = 0"
        )
        if (regularAccounts > 1L) return false
        val creditCards = querySingleLong(
            db,
            "SELECT COUNT(*) FROM ${ExpenseDatabaseHelper.TABLE_ACCOUNTS} WHERE ${ExpenseDatabaseHelper.COL_IS_DEBT} = 0 AND ${ExpenseDatabaseHelper.COL_IS_CREDIT_CARD} = 1"
        )
        return creditCards == 0L
    }

    private fun querySingleLong(db: SQLiteDatabase, sql: String): Long {
        return db.rawQuery(sql, null).use { cursor ->
            if (cursor.moveToFirst()) cursor.getLong(0) else 0L
        }
    }

    private fun hasSqliteHeader(file: File): Boolean {
        val expected = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)
        val buffer = ByteArray(expected.size)
        val read = file.inputStream().use { it.read(buffer) }
        return read == expected.size && buffer.contentEquals(expected)
    }

    private fun validateBackupSchema(dbFile: File) {
        SQLiteDatabase.openDatabase(
            dbFile.absolutePath,
            null,
            SQLiteDatabase.OPEN_READONLY
        ).use { roDb ->
            val quickCheck = roDb.rawQuery("PRAGMA quick_check", null).use { c ->
                if (c.moveToFirst()) c.getString(0).orEmpty() else ""
            }
            if (!quickCheck.equals("ok", ignoreCase = true)) {
                error("Selected backup file appears corrupted")
            }

            val version = roDb.rawQuery("PRAGMA user_version", null).use { c ->
                if (c.moveToFirst()) c.getInt(0) else 0
            }
            if (version <= 0) {
                error("Selected file is not an Expense Tracker backup")
            }
            if (version > ExpenseDatabaseHelper.DATABASE_VERSION) {
                error("Backup was created by a newer version of the app")
            }

            val tableNames = mutableSetOf<String>()
            roDb.rawQuery(
                "SELECT name FROM sqlite_master WHERE type = 'table'",
                null
            ).use { c ->
                while (c.moveToNext()) {
                    tableNames.add(c.getString(0).orEmpty())
                }
            }
            if (ExpenseDatabaseHelper.TABLE_TRANSACTIONS !in tableNames ||
                ExpenseDatabaseHelper.TABLE_USER_SETTINGS !in tableNames
            ) {
                error("Selected file does not contain Expense Tracker tables")
            }

            val txCols = mutableSetOf<String>()
            roDb.rawQuery("PRAGMA table_info(${ExpenseDatabaseHelper.TABLE_TRANSACTIONS})", null).use { c ->
                val nameIdx = c.getColumnIndex("name")
                while (c.moveToNext()) {
                    if (nameIdx >= 0) txCols.add(c.getString(nameIdx).orEmpty())
                }
            }
            if (ExpenseDatabaseHelper.COL_TYPE !in txCols ||
                ExpenseDatabaseHelper.COL_AMOUNT !in txCols ||
                ExpenseDatabaseHelper.COL_CREATED_AT !in txCols
            ) {
                error("Selected file has an incompatible transaction schema")
            }
        }
    }

    private fun upgradeAndVerifyBackup(dbFile: File) {
        ExpenseDatabaseHelper(context, dbFile.absolutePath).use { stagingHelper ->
            val upgradedDb = stagingHelper.writableDatabase
            upgradedDb.rawQuery("PRAGMA wal_checkpoint(FULL)", null).use { it.moveToFirst() }
            upgradedDb.rawQuery("SELECT COUNT(*) FROM ${ExpenseDatabaseHelper.TABLE_ACCOUNTS}", null)
                .use { it.moveToFirst() }
            upgradedDb.rawQuery("SELECT COUNT(*) FROM ${ExpenseDatabaseHelper.TABLE_TRANSACTIONS}", null)
                .use { it.moveToFirst() }
            upgradedDb.rawQuery("SELECT COUNT(*) FROM ${ExpenseDatabaseHelper.TABLE_USER_SETTINGS}", null)
                .use { it.moveToFirst() }
        }
    }

    private fun deleteSqliteSidecarFiles(dbFile: File) {
        listOf("-wal", "-shm", "-journal").forEach { suffix ->
            File("${dbFile.path}$suffix").delete()
        }
    }

    override suspend fun deleteAllData(): Result<Unit> = withContext(ioDispatcher) {
        runCatching {
            val db = dbHelper.writableDatabase
            db.beginTransaction()
            try {
                db.delete(ExpenseDatabaseHelper.TABLE_CREDIT_CARD_REMINDERS, null, null)
                db.delete(ExpenseDatabaseHelper.TABLE_DEBT_REPAYMENTS, null, null)
                db.delete(ExpenseDatabaseHelper.TABLE_DEBT_BORROWINGS, null, null)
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
                ensureBuiltInDebtAccountInDb(db)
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
            require(account.isActive && !account.isDebt) {
                "Recurring transactions can only be added to active regular accounts"
            }
            if (type == TransactionType.INCOME) {
                require(!account.isCreditCard) {
                    "Recurring income cannot target a credit card account"
                }
            }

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
                    val targetAccount = queryAccountById(db, rule.accountId)
                    if (targetAccount == null || !targetAccount.isActive || targetAccount.isDebt) continue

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
