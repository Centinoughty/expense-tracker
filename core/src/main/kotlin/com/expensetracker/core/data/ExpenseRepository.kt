package com.expensetracker.core.data

import com.expensetracker.core.model.LocalDatabaseInfo
import com.expensetracker.core.model.Transaction
import com.expensetracker.core.model.TransactionPage
import com.expensetracker.core.model.TransactionType
import com.expensetracker.core.model.UserSettings
import java.math.BigDecimal
import java.time.Instant

interface ExpenseRepository {
    suspend fun initialize(): Result<LocalDatabaseInfo>

    suspend fun addExpense(
        amount: BigDecimal,
        tag: String?,
        note: String? = null
    ): Result<Transaction>

    suspend fun addIncome(
        amount: BigDecimal,
        source: String,
        note: String? = null
    ): Result<Transaction>

    suspend fun getTransactionsPage(
        page: Int,
        pageSize: Int = DEFAULT_PAGE_SIZE,
        typeFilter: TransactionType? = null,
        searchQuery: String? = null
    ): Result<TransactionPage>

    suspend fun getTransactionsInRange(
        startInclusive: Instant,
        endExclusive: Instant,
        pageSize: Int = ANALYTICS_FETCH_PAGE_SIZE
    ): Result<List<Transaction>>

    suspend fun getAllTags(): Result<List<String>>
    suspend fun deleteTransaction(id: Long): Result<Unit>

    suspend fun getUserSettings(): Result<UserSettings>
    suspend fun saveUserSettings(settings: UserSettings): Result<UserSettings>

    companion object {
        const val DEFAULT_PAGE_SIZE = 20
        const val ANALYTICS_FETCH_PAGE_SIZE = 200
    }
}
