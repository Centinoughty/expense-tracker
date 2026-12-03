package com.expensetracker.core.data

import com.expensetracker.core.model.Budget
import com.expensetracker.core.model.Category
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
        searchQuery: String? = null,
        startInclusive: Instant? = null,
        endExclusive: Instant? = null
    ): Result<TransactionPage>

    suspend fun getTransactionsInRange(
        startInclusive: Instant,
        endExclusive: Instant,
        pageSize: Int = ANALYTICS_FETCH_PAGE_SIZE
    ): Result<List<Transaction>>

    suspend fun deleteTransaction(id: Long): Result<Unit>

    // Categories (separate for Expense & Income)
    suspend fun getCategories(type: TransactionType? = null): Result<List<Category>>
    suspend fun addCategory(name: String, type: TransactionType): Result<Category>
    suspend fun updateCategory(id: Long, newName: String): Result<Category>
    suspend fun deleteCategory(id: Long): Result<Unit>

    // Monthly Budgets (overall & category-wise) + alert deduplication
    suspend fun getBudgets(): Result<List<Budget>>
    suspend fun upsertBudget(categoryName: String?, monthlyLimit: BigDecimal): Result<Budget>
    suspend fun deleteBudget(id: Long): Result<Unit>
    suspend fun getNotifiedThresholds(monthKey: String): Result<Set<String>>
    suspend fun markThresholdsNotified(monthKey: String, keys: List<String>): Result<Unit>

    // User profile settings
    suspend fun getUserSettings(): Result<UserSettings>
    suspend fun saveUserSettings(settings: UserSettings): Result<UserSettings>

    companion object {
        const val DEFAULT_PAGE_SIZE = 20
        const val ANALYTICS_FETCH_PAGE_SIZE = 200
    }
}
