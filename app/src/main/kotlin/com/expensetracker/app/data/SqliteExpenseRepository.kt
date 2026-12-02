package com.expensetracker.app.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import com.expensetracker.core.data.ExpenseRepository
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
 * Persists transactions, tags, and settings into `expense_tracker.db` on device storage
 * and retrieves records using paginated SQL queries.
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

                // Add new expense tags to the tags table if not already present
                if (type == TransactionType.EXPENSE && tagOrSource != null) {
                    upsertTag(db, tagOrSource, epochMs)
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

    override suspend fun getTransactionsPage(
        page: Int,
        pageSize: Int,
        typeFilter: TransactionType?,
        searchQuery: String?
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

            val trimmedSearch = searchQuery?.trim().orEmpty()
            if (trimmedSearch.isNotEmpty()) {
                val pattern = "%${trimmedSearch.lowercase()}%"
                clauses.add(
                    "(LOWER(COALESCE(${ExpenseDatabaseHelper.COL_TAG_OR_SOURCE}, '')) LIKE ? OR ${ExpenseDatabaseHelper.COL_AMOUNT} LIKE ?)"
                )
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

            // Fetch one extra row to determine hasMore cleanly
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

    override suspend fun getAllTags(): Result<List<String>> = withContext(ioDispatcher) {
        runCatching {
            val tags = mutableListOf<String>()
            val sql = """
                SELECT ${ExpenseDatabaseHelper.COL_TAG_NAME}
                FROM ${ExpenseDatabaseHelper.TABLE_TAGS}
                ORDER BY ${ExpenseDatabaseHelper.COL_USAGE_COUNT} DESC,
                         ${ExpenseDatabaseHelper.COL_LAST_USED_AT} DESC,
                         ${ExpenseDatabaseHelper.COL_TAG_NAME} ASC
            """.trimIndent()

            dbHelper.readableDatabase.rawQuery(sql, null).use { cursor ->
                while (cursor.moveToNext()) {
                    val name = cursor.getString(0)?.trim()
                    if (!name.isNullOrEmpty()) {
                        tags.add(name)
                    }
                }
            }
            tags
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

    override suspend fun getUserSettings(): Result<UserSettings> = withContext(ioDispatcher) {
        runCatching {
            val sql = """
                SELECT ${ExpenseDatabaseHelper.COL_USER_NAME},
                       ${ExpenseDatabaseHelper.COL_CURRENCY_SYMBOL}
                FROM ${ExpenseDatabaseHelper.TABLE_USER_SETTINGS}
                WHERE ${ExpenseDatabaseHelper.COL_ID} = 1
            """.trimIndent()

            dbHelper.readableDatabase.rawQuery(sql, null).use { cursor ->
                if (cursor.moveToFirst()) {
                    UserSettings(
                        userName = cursor.getString(0).orEmpty(),
                        currencySymbol = cursor.getString(1).orEmpty().ifBlank { "₹" }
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
                currencySymbol = settings.currencySymbol.trim().ifBlank { "₹" }
            )
            val values = ContentValues().apply {
                put(ExpenseDatabaseHelper.COL_ID, 1)
                put(ExpenseDatabaseHelper.COL_USER_NAME, sanitized.userName)
                put(ExpenseDatabaseHelper.COL_CURRENCY_SYMBOL, sanitized.currencySymbol)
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
