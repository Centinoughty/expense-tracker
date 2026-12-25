package com.expensetracker.app.ui.state

import com.expensetracker.core.analytics.AnalyticsCalculator
import com.expensetracker.core.analytics.PeriodRangeCalculator
import com.expensetracker.core.model.Account
import com.expensetracker.core.model.AnalyticsSummary
import com.expensetracker.core.model.Budget
import com.expensetracker.core.model.BudgetProgress
import com.expensetracker.core.model.Category
import com.expensetracker.core.model.DateFilterPreset
import com.expensetracker.core.model.DebtBorrowing
import com.expensetracker.core.model.DebtDirection
import com.expensetracker.core.model.DebtRepayment
import com.expensetracker.core.model.LocalDatabaseInfo
import com.expensetracker.core.model.RecurringTransaction
import com.expensetracker.core.model.StatsPeriod
import com.expensetracker.core.model.Transaction
import com.expensetracker.core.model.TransactionCursor
import com.expensetracker.core.model.TransactionType
import com.expensetracker.core.model.UserSettings
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate

data class DebtSourceGroup(
    val sourceName: String,
    val entries: List<DebtBorrowing>,
    val borrowedRemaining: BigDecimal,
    val lentRemaining: BigDecimal,
    val borrowedCount: Int,
    val lentCount: Int
)

enum class DetailsTab(val title: String, val navLabel: String) {
    MONEY("Money", "Money"),
    ANALYTICS("Analytics", "Analytics"),
    PROFILE("Profile", "Profile")
}

enum class TransactionFilter(
    val label: String,
    val type: TransactionType?,
    val types: Set<TransactionType>? = type?.let { setOf(it) }
) {
    ALL("All", null, null),
    EXPENSE("Expenses", TransactionType.EXPENSE),
    INCOME("Income", TransactionType.INCOME),
    TRANSFER("Transfers", TransactionType.TRANSFER),
    DEBT_REPAYMENT(
        "Debt",
        TransactionType.DEBT_REPAYMENT,
        setOf(
            TransactionType.DEBT_REPAYMENT,
            TransactionType.DEBT_LENDING,
            TransactionType.DEBT_COLLECTION,
            TransactionType.DEBT_BORROWING
        )
    ),
    CREDIT_CARD("Card Bills", TransactionType.CREDIT_CARD_SETTLEMENT)
}

enum class AnalyticsViewMode(val label: String) {
    EXPENSE("Expense"),
    INCOME("Income"),
    TRANSFERS("Transfers")
}

data class AutoLockOption(val timeoutMs: Long, val label: String)

object AutoLockOptions {
    val PRESETS: List<AutoLockOption> = listOf(
        AutoLockOption(0L, "Immediately"),
        AutoLockOption(15_000L, "15 seconds"),
        AutoLockOption(30_000L, "30 seconds"),
        AutoLockOption(60_000L, "1 minute"),
        AutoLockOption(2L * 60_000L, "2 minutes"),
        AutoLockOption(5L * 60_000L, "5 minutes"),
        AutoLockOption(10L * 60_000L, "10 minutes"),
        AutoLockOption(15L * 60_000L, "15 minutes"),
        AutoLockOption(30L * 60_000L, "30 minutes")
    )

    fun formatDuration(timeoutMs: Long): String {
        if (timeoutMs <= 0L) return "Immediately"
        val preset = PRESETS.firstOrNull { it.timeoutMs == timeoutMs }
        if (preset != null) return preset.label
        val totalSeconds = (timeoutMs / 1000L).coerceAtLeast(1L)
        return if (totalSeconds % 60L == 0L) {
            val mins = totalSeconds / 60L
            if (mins == 1L) "1 minute" else "$mins minutes"
        } else {
            if (totalSeconds == 1L) "1 second" else "$totalSeconds seconds"
        }
    }
}

enum class ProfileSubPage(val title: String) {
    MENU("Profile"),
    ACCOUNTS("Manage Accounts"),
    DEBT("Debt Management"),
    RECURRING("Recurring"),
    CATEGORIES("Categories"),
    BUDGETS("Budgets"),
    SECURITY("Security"),
    DATABASE("Database")
}

data class MainUiState(
    // Quick expense entry (View 1)
    val expenseAmountInput: String = "",
    val expenseTagInput: String = "",
    val expenseNoteInput: String = "",
    val isSubmittingExpense: Boolean = false,
    val expenseError: String? = null,

    // Categories (separate for Expense & Income)
    val expenseCategories: List<Category> = emptyList(),
    val incomeCategories: List<Category> = emptyList(),
    val categoryManagementTab: TransactionType = TransactionType.EXPENSE,
    val categoryError: String? = null,

    // History — paginated from DB with search + type + date filters (View 2 - Tab 1)
    val transactions: List<Transaction> = emptyList(),
    val transactionFilter: TransactionFilter = TransactionFilter.ALL,
    val transactionSearchQuery: String = "",
    val dateFilterPreset: DateFilterPreset = DateFilterPreset.ALL,
    val customStartDate: LocalDate? = null,
    val customEndDate: LocalDate? = null,
    val isLoadingTransactions: Boolean = false,
    val isLoadingMoreTransactions: Boolean = false,
    val nextTransactionsCursor: TransactionCursor? = null,
    val hasMoreTransactions: Boolean = false,
    val totalTransactionCount: Int = 0,

    // Add income form (View 2 - Tab 2)
    val incomeAmountInput: String = "",
    val incomeSourceInput: String = "",
    val incomeNoteInput: String = "",
    val isSubmittingIncome: Boolean = false,
    val incomeError: String? = null,

    // Analytics — Daily / Weekly / Monthly (default) / Yearly & Expense/Income views (View 2 - Tab 3)
    val analyticsPeriod: StatsPeriod = StatsPeriod.MONTHLY,
    val analyticsPeriodOffset: Int = 0,
    val analyticsPeriodLabel: String = PeriodRangeCalculator.computeRange(StatsPeriod.MONTHLY, 0).displayLabel,
    val analyticsViewMode: AnalyticsViewMode = AnalyticsViewMode.EXPENSE,
    val analytics: AnalyticsSummary = AnalyticsSummary(),
    val isLoadingAnalytics: Boolean = false,

    // Budgets (overall monthly + category-wise)
    val budgets: List<Budget> = emptyList(),
    val budgetProgressList: List<BudgetProgress> = emptyList(),
    val budgetError: String? = null,

    // Wallets / Accounts
    val accounts: List<Account> = emptyList(),
    val debtAccount: Account = Account(
        id = 0L,
        serialNumber = 0,
        name = "Debt Account",
        shortName = "DEBT",
        isDefault = false,
        isActive = true,
        isDebt = true
    ),
    val selectedQuickAccountId: Long? = null,
    val accountError: String? = null,
    val moneyError: String? = null,
    val accountDetailsTarget: Account? = null,
    val accountDetailsTransactions: List<Transaction> = emptyList(),
    val isLoadingAccountDetails: Boolean = false,
    val accountDetailsNextCursor: TransactionCursor? = null,
    val hasMoreAccountDetails: Boolean = false,
    val isLoadingMoreAccountDetails: Boolean = false,
    val accountDetailsTotalCount: Int = 0,
    val pendingDeleteAccount: Account? = null,
    val pendingDeleteAccountTxCount: Int? = null,
    val isCheckingDeleteAccount: Boolean = false,

    // Built-in Debt Account borrowings & repayments
    val debtBorrowings: List<DebtBorrowing> = emptyList(),
    val debtError: String? = null,
    val isSubmittingDebt: Boolean = false,

    // Recurring transactions
    val recurringTransactions: List<RecurringTransaction> = emptyList(),
    val recurringError: String? = null,

    // Security & App Lock
    val isPinEnabled: Boolean = false,
    val isBiometricEnabled: Boolean = false,
    val isAppLocked: Boolean = false,
    val lockError: String? = null,
    val autoLockTimeoutMs: Long = 60_000L,

    // Profile & local DB info (View 2 - Tab 3)
    val profileSubPage: ProfileSubPage = ProfileSubPage.MENU,
    val subPageReturnTab: DetailsTab = DetailsTab.PROFILE,
    val userSettings: UserSettings = UserSettings(),
    val nameDraft: String = "",
    val phoneDraft: String = "",
    val currencyDraft: String = "₹",
    val profileImageDraft: String = "",
    val isSavingProfile: Boolean = false,
    val profileError: String? = null,
    val databaseInfo: LocalDatabaseInfo = LocalDatabaseInfo(),
    val isExportingBackup: Boolean = false,
    val isImportingBackup: Boolean = false,
    val isDatabaseEmpty: Boolean = true,
    val lastBackupExportTimestampMs: Long = 0L,
    val isBackupOverdue: Boolean = false,

    // Navigation between Quick Expense (View 1) and Details (View 2, default Money)
    val showDetailsView: Boolean = false,
    val selectedDetailsTab: DetailsTab = DetailsTab.MONEY
) {
    val activeRegularAccounts: List<Account>
        get() = accounts.filter { it.isActive && !it.isDebt }

    val activeFundingAccounts: List<Account>
        get() = accounts.filter { it.isActive && !it.isDebt && !it.isCreditCard }

    val activeCreditCards: List<Account>
        get() = accounts.filter { it.isActive && !it.isDebt && it.isCreditCard }

    val inactiveRegularAccounts: List<Account>
        get() = accounts.filter { !it.isActive && !it.isDebt }

    val activeAccount: Account
        get() = selectedQuickAccountId?.let { id ->
            activeRegularAccounts.firstOrNull { it.id == id }
        }
            ?: activeRegularAccounts.firstOrNull { it.isDefault }
            ?: activeRegularAccounts.firstOrNull()
            ?: accounts.firstOrNull { !it.isDebt }
            ?: Account(id = 1L, serialNumber = 1, name = "Main", shortName = "MN", isDefault = true)

    val allDebtRepayments: List<DebtRepayment>
        get() = debtBorrowings
            .flatMap { it.repayments }
            .sortedWith(compareByDescending<DebtRepayment> { it.repaymentDate }.thenByDescending { it.id })

    val totalBorrowedOutstanding: BigDecimal
        get() = debtBorrowings
            .filter { !it.isSettled && it.direction == DebtDirection.BORROWED }
            .fold(BigDecimal.ZERO) { acc, item -> acc.add(item.remainingAmount) }
            .setScale(2, RoundingMode.HALF_UP)

    val totalLentOutstanding: BigDecimal
        get() = debtBorrowings
            .filter { !it.isSettled && it.direction == DebtDirection.LENT }
            .fold(BigDecimal.ZERO) { acc, item -> acc.add(item.remainingAmount) }
            .setScale(2, RoundingMode.HALF_UP)

    val debtSourceSuggestions: List<String>
        get() = debtBorrowings.map { it.sourceName }.distinctBy { it.lowercase() }

    fun groupedDebtEntries(entries: List<DebtBorrowing>): List<DebtSourceGroup> {
        val grouped = LinkedHashMap<String, MutableList<DebtBorrowing>>()
        for (entry in entries) {
            val key = entry.sourceName.trim().lowercase()
            grouped.getOrPut(key) { mutableListOf() }.add(entry)
        }
        return grouped.values.map { list ->
            val borrowed = list.filter { it.direction == DebtDirection.BORROWED }
            val lent = list.filter { it.direction == DebtDirection.LENT }
            DebtSourceGroup(
                sourceName = list.first().sourceName,
                entries = list,
                borrowedRemaining = borrowed.fold(BigDecimal.ZERO) { acc, b -> acc.add(b.remainingAmount) },
                lentRemaining = lent.fold(BigDecimal.ZERO) { acc, l -> acc.add(l.remainingAmount) },
                borrowedCount = borrowed.size,
                lentCount = lent.size
            )
        }
    }

    val tagSuggestions: List<String>
        get() = AnalyticsCalculator.filterTagSuggestions(
            availableTags = expenseCategories.map { it.name },
            query = expenseTagInput
        )

    val incomeSourceSuggestions: List<String>
        get() = AnalyticsCalculator.filterTagSuggestions(
            availableTags = incomeCategories.map { it.name },
            query = incomeSourceInput
        )
}
