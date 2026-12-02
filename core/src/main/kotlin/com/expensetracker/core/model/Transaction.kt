package com.expensetracker.core.model

import java.math.BigDecimal
import java.time.Instant

enum class TransactionType {
    EXPENSE,
    INCOME
}

enum class StatsPeriod(val label: String) {
    DAILY("Daily"),
    WEEKLY("Weekly"),
    MONTHLY("Monthly"),
    YEARLY("Yearly")
}

data class PeriodRange(
    val period: StatsPeriod,
    val offset: Int,
    val startInclusive: Instant,
    val endExclusive: Instant,
    val displayLabel: String
)

/**
 * Represents a single financial entry stored in the local database file.
 * For EXPENSE, [tagOrSource] is an optional spending tag (null/blank means untagged).
 * For INCOME, [tagOrSource] is the income source (e.g. "Salary", "Freelance").
 */
data class Transaction(
    val id: Long = 0L,
    val type: TransactionType,
    val amount: BigDecimal,
    val tagOrSource: String? = null,
    val note: String? = null,
    val createdAt: Instant = Instant.now()
)

data class TransactionPage(
    val items: List<Transaction>,
    val page: Int,
    val pageSize: Int,
    val hasMore: Boolean,
    val totalCount: Int
)

data class TagAnalytics(
    val label: String,
    val totalAmount: BigDecimal,
    val percentageOfTotal: Float,
    val transactionCount: Int
)

data class AnalyticsSummary(
    val totalIncome: BigDecimal = BigDecimal.ZERO,
    val totalExpenses: BigDecimal = BigDecimal.ZERO,
    val netBalance: BigDecimal = BigDecimal.ZERO,
    val topSpendingCategory: TagAnalytics? = null,
    val spendingByTag: List<TagAnalytics> = emptyList(),
    val topIncomeSource: TagAnalytics? = null,
    val incomeBySource: List<TagAnalytics> = emptyList(),
    val expenseCount: Int = 0,
    val incomeCount: Int = 0
)

data class UserSettings(
    val userName: String = "",
    val currencySymbol: String = "₹"
)

data class LocalDatabaseInfo(
    val fileName: String = "expense_tracker.db",
    val filePath: String = "",
    val isReady: Boolean = false
)
