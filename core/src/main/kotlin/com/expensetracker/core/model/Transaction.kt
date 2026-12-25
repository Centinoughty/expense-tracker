package com.expensetracker.core.model

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate

enum class TransactionType {
    EXPENSE,
    INCOME,
    TRANSFER,
    DEBT_REPAYMENT,
    DEBT_LENDING,
    DEBT_COLLECTION,
    DEBT_BORROWING,
    CREDIT_CARD_SETTLEMENT
}

enum class DebtDirection {
    BORROWED,
    LENT
}

enum class RecurrenceInterval(
    val label: String,
    val unitSingular: String,
    val unitPlural: String
) {
    DAILY("Daily", "day", "days"),
    WEEKLY("Weekly", "week", "weeks"),
    MONTHLY("Monthly", "month", "months"),
    YEARLY("Yearly", "year", "years")
}

enum class StatsPeriod(val label: String) {
    DAILY("Daily"),
    WEEKLY("Weekly"),
    MONTHLY("Monthly"),
    YEARLY("Yearly")
}

enum class DateFilterPreset(val label: String) {
    ALL("All Dates"),
    TODAY("Today"),
    THIS_WEEK("This Week"),
    THIS_MONTH("This Month"),
    CUSTOM("Custom")
}

data class PeriodRange(
    val period: StatsPeriod,
    val offset: Int,
    val startInclusive: Instant,
    val endExclusive: Instant,
    val displayLabel: String
)

data class Account(
    val id: Long = 0L,
    val serialNumber: Int,
    val name: String,
    val shortName: String,
    val isDefault: Boolean = false,
    val isActive: Boolean = true,
    val isDebt: Boolean = false,
    val isCreditCard: Boolean = false,
    val creditLimit: BigDecimal? = null,
    val billingDay: Int? = null,
    val settlementDay: Int? = null,
    val plannedSettlementAccountId: Long? = null,
    val balance: BigDecimal = BigDecimal.ZERO,
    val createdAt: Instant = Instant.now()
) {
    val availableCredit: BigDecimal?
        get() = if (isCreditCard && creditLimit != null) {
            creditLimit.subtract(balance).setScale(2, RoundingMode.HALF_UP)
        } else {
            null
        }
}

data class CreditCardCycleDates(
    val billingDate: LocalDate,
    val settlementDate: LocalDate
)

data class CreditCardReminder(
    val key: String,
    val accountId: Long,
    val accountName: String,
    val accountShortName: String,
    val amountDue: BigDecimal,
    val settlementDate: LocalDate,
    val daysRemaining: Int,
    val plannedSettlementAccountName: String? = null
)

data class DebtRepayment(
    val id: Long = 0L,
    val borrowingId: Long,
    val sourceName: String,
    val accountId: Long,
    val accountSerialNumber: Int,
    val accountName: String,
    val accountShortName: String,
    val amount: BigDecimal,
    val repaymentDate: LocalDate,
    val note: String? = null,
    val transactionId: Long? = null,
    val createdAt: Instant = Instant.now()
)

data class DebtBorrowing(
    val id: Long = 0L,
    val direction: DebtDirection = DebtDirection.BORROWED,
    val sourceName: String,
    val amount: BigDecimal,
    val repaidAmount: BigDecimal = BigDecimal.ZERO,
    val remainingAmount: BigDecimal = amount,
    val borrowDate: LocalDate,
    val dueDate: LocalDate? = null,
    val note: String? = null,
    val accountId: Long? = null,
    val accountSerialNumber: Int? = null,
    val accountName: String? = null,
    val accountShortName: String? = null,
    val lendingTransactionId: Long? = null,
    val isSettled: Boolean = false,
    val settledAt: Instant? = null,
    val createdAt: Instant = Instant.now(),
    val repayments: List<DebtRepayment> = emptyList()
)

/**
 * Represents a single financial entry stored in the local database file.
 * For EXPENSE, [tagOrSource] is an optional spending tag/category (null/blank means untagged).
 * For INCOME, [tagOrSource] is the income source/category (e.g. "Salary", "Freelance").
 * For TRANSFER, money moves from [accountId] to [targetAccountId].
 */
data class Transaction(
    val id: Long = 0L,
    val type: TransactionType,
    val amount: BigDecimal,
    val tagOrSource: String? = null,
    val note: String? = null,
    val accountId: Long = 1L,
    val accountSerialNumber: Int = 1,
    val accountName: String = "Main",
    val accountShortName: String = "MN",
    val targetAccountId: Long? = null,
    val targetAccountSerialNumber: Int? = null,
    val targetAccountName: String? = null,
    val targetAccountShortName: String? = null,
    val createdAt: Instant = Instant.now()
)

data class TransactionCursor(
    val createdAtEpochMs: Long,
    val id: Long
)

data class TransactionPage(
    val items: List<Transaction>,
    val nextCursor: TransactionCursor?,
    val pageSize: Int,
    val hasMore: Boolean,
    val totalCount: Int
)

data class Category(
    val id: Long = 0L,
    val name: String,
    val type: TransactionType
)

/**
 * Monthly budget limit. When [categoryName] is null, represents the overall monthly budget.
 */
data class Budget(
    val id: Long = 0L,
    val categoryName: String? = null,
    val monthlyLimit: BigDecimal
) {
    val isOverall: Boolean get() = categoryName == null
}

data class BudgetProgress(
    val budget: Budget,
    val spentAmount: BigDecimal,
    val percentageUsed: Float
)

data class BudgetAlert(
    val key: String,
    val categoryName: String?,
    val thresholdPercent: Int,
    val spentAmount: BigDecimal,
    val limitAmount: BigDecimal,
    val isOverall: Boolean,
    val isExceeded: Boolean
) {
    val title: String
        get() = if (isOverall) {
            if (isExceeded) "Monthly Budget Crossed" else "Monthly Budget ($thresholdPercent%)"
        } else {
            val label = categoryName.orEmpty()
            if (isExceeded) "$label Budget Crossed" else "$label Budget ($thresholdPercent%)"
        }

    fun formatMessage(currencySymbol: String): String {
        val spentStr = "$currencySymbol${spentAmount.toPlainString()}"
        val limitStr = "$currencySymbol${limitAmount.toPlainString()}"
        return if (isExceeded) {
            "Spent $spentStr, crossing your $limitStr monthly limit."
        } else {
            "Reached $thresholdPercent% of your monthly limit ($spentStr / $limitStr)."
        }
    }
}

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
    val totalTransfers: BigDecimal = BigDecimal.ZERO,
    val totalDebtRepayments: BigDecimal = BigDecimal.ZERO,
    val totalCreditCardSettlements: BigDecimal = BigDecimal.ZERO,
    val topSpendingCategory: TagAnalytics? = null,
    val spendingByTag: List<TagAnalytics> = emptyList(),
    val topIncomeSource: TagAnalytics? = null,
    val incomeBySource: List<TagAnalytics> = emptyList(),
    val topTransferRoute: TagAnalytics? = null,
    val transfersByRoute: List<TagAnalytics> = emptyList(),
    val expenseCount: Int = 0,
    val incomeCount: Int = 0,
    val transferCount: Int = 0,
    val debtRepaymentCount: Int = 0,
    val creditCardSettlementCount: Int = 0
)

data class UserSettings(
    val userName: String = "",
    val phoneNumber: String = "",
    val currencySymbol: String = "₹",
    val profileImagePath: String = ""
)

data class LocalDatabaseInfo(
    val fileName: String = "expense_tracker.db",
    val filePath: String = "",
    val isReady: Boolean = false
)

data class RecurringTransaction(
    val id: Long = 0L,
    val title: String,
    val type: TransactionType,
    val amount: BigDecimal,
    val interval: RecurrenceInterval,
    val intervalCount: Int = 1,
    val nextDueDate: LocalDate,
    val lastRemindedDate: LocalDate? = null,
    val accountId: Long = 1L,
    val accountSerialNumber: Int = 1,
    val accountName: String = "Main",
    val accountShortName: String = "MN",
    val isActive: Boolean = true,
    val createdAt: Instant = Instant.now()
) {
    val patternLabel: String
        get() = if (intervalCount <= 1) {
            interval.label
        } else {
            "Every $intervalCount ${interval.unitPlural}"
        }
}

data class RecurringProcessResult(
    val createdTransactions: List<Transaction> = emptyList(),
    val dayBeforeReminders: List<RecurringTransaction> = emptyList()
)
