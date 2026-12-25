package com.expensetracker.core.data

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
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

interface ExpenseRepository {
    suspend fun initialize(): Result<LocalDatabaseInfo>

    suspend fun addExpense(
        amount: BigDecimal,
        tag: String?,
        note: String? = null,
        accountId: Long = 1L,
        createdAt: Instant = Instant.now()
    ): Result<Transaction>

    suspend fun addIncome(
        amount: BigDecimal,
        source: String?,
        note: String? = null,
        accountId: Long = 1L,
        createdAt: Instant = Instant.now()
    ): Result<Transaction>

    suspend fun addTransfer(
        fromAccountId: Long,
        toAccountId: Long,
        amount: BigDecimal,
        note: String? = null,
        createdAt: Instant = Instant.now()
    ): Result<Transaction>

    suspend fun getTransactionsPage(
        cursor: TransactionCursor? = null,
        pageSize: Int = DEFAULT_PAGE_SIZE,
        typeFilter: TransactionType? = null,
        searchQuery: String? = null,
        startInclusive: Instant? = null,
        endExclusive: Instant? = null,
        typesFilter: Collection<TransactionType>? = null
    ): Result<TransactionPage>

    suspend fun getTransactionsInRange(
        startInclusive: Instant,
        endExclusive: Instant,
        pageSize: Int = ANALYTICS_FETCH_PAGE_SIZE
    ): Result<List<Transaction>>

    suspend fun updateTransaction(
        id: Long,
        amount: BigDecimal,
        accountId: Long,
        targetAccountId: Long? = null,
        tagOrSource: String? = null,
        note: String? = null,
        createdAt: Instant
    ): Result<Transaction>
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

    // Wallets / Accounts & Credit Cards
    suspend fun getAccounts(): Result<List<Account>>
    suspend fun addAccount(name: String, shortName: String): Result<Account>
    suspend fun addCreditCardAccount(
        name: String,
        shortName: String,
        creditLimit: BigDecimal,
        billingDay: Int,
        settlementDay: Int,
        plannedSettlementAccountId: Long? = null
    ): Result<Account>
    suspend fun updateAccount(id: Long, name: String, shortName: String): Result<Account>
    suspend fun updateCreditCardAccount(
        id: Long,
        name: String,
        shortName: String,
        creditLimit: BigDecimal,
        billingDay: Int,
        settlementDay: Int,
        plannedSettlementAccountId: Long? = null
    ): Result<Account>
    suspend fun setCreditCardPlannedAccount(cardAccountId: Long, plannedAccountId: Long?): Result<Unit>
    suspend fun settleCreditCard(
        cardAccountId: Long,
        fromAccountId: Long,
        amount: BigDecimal,
        note: String? = null,
        createdAt: Instant = Instant.now()
    ): Result<Transaction>
    suspend fun processDueCreditCardReminders(today: LocalDate = LocalDate.now()): Result<List<CreditCardReminder>>
    suspend fun setDefaultAccount(id: Long): Result<Unit>
    suspend fun setAccountActive(id: Long, isActive: Boolean): Result<Account>
    suspend fun reorderAccounts(orderedIds: List<Long>): Result<Unit>
    suspend fun deleteAccount(id: Long): Result<Unit>
    suspend fun getTransactionsForAccount(accountId: Long, limit: Int = ANALYTICS_FETCH_PAGE_SIZE): Result<List<Transaction>>
    suspend fun getTransactionsForAccountPage(
        accountId: Long,
        cursor: TransactionCursor? = null,
        pageSize: Int = ACCOUNT_HISTORY_INITIAL_PAGE_SIZE
    ): Result<TransactionPage>

    // Built-in Debt Account borrowings, lendings, and repayments
    suspend fun getDebtBorrowings(): Result<List<DebtBorrowing>>
    suspend fun addDebtBorrowing(
        sourceName: String,
        amount: BigDecimal,
        borrowDate: LocalDate,
        dueDate: LocalDate?,
        note: String?,
        direction: DebtDirection = DebtDirection.BORROWED,
        accountId: Long? = null
    ): Result<DebtBorrowing>
    suspend fun recordDebtRepayment(
        borrowingId: Long,
        accountId: Long,
        amount: BigDecimal,
        repaymentDate: LocalDate,
        note: String?
    ): Result<DebtRepayment>
    suspend fun deleteDebtBorrowing(borrowingId: Long): Result<Unit>

    // Recurring transactions (expense or income on configured interval + day-before reminders)
    suspend fun getRecurringTransactions(): Result<List<RecurringTransaction>>
    suspend fun addRecurringTransaction(
        title: String,
        type: TransactionType,
        amount: BigDecimal,
        interval: RecurrenceInterval,
        intervalCount: Int,
        startDate: LocalDate,
        accountId: Long = 1L
    ): Result<RecurringTransaction>
    suspend fun deleteRecurringTransaction(id: Long): Result<Unit>
    suspend fun processDueRecurringTransactions(
        today: LocalDate = LocalDate.now(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Result<RecurringProcessResult>

    // User profile settings & backup/reset
    suspend fun getUserSettings(): Result<UserSettings>
    suspend fun saveUserSettings(settings: UserSettings): Result<UserSettings>
    suspend fun isDatabaseEmpty(): Result<Boolean>
    suspend fun importDatabaseFromFile(sourcePath: String): Result<Unit>
    suspend fun deleteAllData(): Result<Unit>

    companion object {
        const val DEFAULT_PAGE_SIZE = 50
        const val ACCOUNT_HISTORY_INITIAL_PAGE_SIZE = 50
        const val ACCOUNT_HISTORY_NEXT_PAGE_SIZE = 10
        const val ANALYTICS_FETCH_PAGE_SIZE = 200
    }
}
