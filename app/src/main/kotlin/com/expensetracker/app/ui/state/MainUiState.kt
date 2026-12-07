package com.expensetracker.app.ui.state

import com.expensetracker.core.analytics.AnalyticsCalculator
import com.expensetracker.core.analytics.PeriodRangeCalculator
import com.expensetracker.core.model.Account
import com.expensetracker.core.model.AnalyticsSummary
import com.expensetracker.core.model.Budget
import com.expensetracker.core.model.BudgetProgress
import com.expensetracker.core.model.Category
import com.expensetracker.core.model.DateFilterPreset
import com.expensetracker.core.model.LocalDatabaseInfo
import com.expensetracker.core.model.RecurringTransaction
import com.expensetracker.core.model.StatsPeriod
import com.expensetracker.core.model.Transaction
import com.expensetracker.core.model.TransactionType
import com.expensetracker.core.model.UserSettings
import java.time.LocalDate

enum class DetailsTab(val title: String, val navLabel: String) {
    MONEY("Money", "Money"),
    ANALYTICS("Analytics", "Analytics"),
    PROFILE("Profile", "Profile")
}

enum class TransactionFilter(val label: String, val type: TransactionType?) {
    ALL("All", null),
    EXPENSE("Expenses", TransactionType.EXPENSE),
    INCOME("Income", TransactionType.INCOME),
    TRANSFER("Transfers", TransactionType.TRANSFER)
}

enum class AnalyticsViewMode(val label: String) {
    EXPENSE("Expense"),
    INCOME("Income"),
    TRANSFERS("Transfers")
}

enum class ProfileSubPage(val title: String) {
    MENU("Profile"),
    ACCOUNTS("Manage Accounts"),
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
    val currentTransactionsPage: Int = 0,
    val hasMoreTransactions: Boolean = false,
    val totalTransactionCount: Int = 0,

    // Add income form (View 2 - Tab 2)
    val incomeAmountInput: String = "",
    val incomeSourceInput: String = "",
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
    val selectedQuickAccountId: Long? = null,
    val accountError: String? = null,
    val moneyError: String? = null,

    // Recurring transactions
    val recurringTransactions: List<RecurringTransaction> = emptyList(),
    val recurringError: String? = null,

    // Security & App Lock
    val isPinEnabled: Boolean = false,
    val isBiometricEnabled: Boolean = false,
    val isAppLocked: Boolean = false,
    val lockError: String? = null,

    // Profile & local DB info (View 2 - Tab 3)
    val profileSubPage: ProfileSubPage = ProfileSubPage.MENU,
    val userSettings: UserSettings = UserSettings(),
    val nameDraft: String = "",
    val phoneDraft: String = "",
    val currencyDraft: String = "₹",
    val profileImageDraft: String = "",
    val isSavingProfile: Boolean = false,
    val profileError: String? = null,
    val databaseInfo: LocalDatabaseInfo = LocalDatabaseInfo(),
    val isExportingBackup: Boolean = false,

    // Navigation between Quick Expense (View 1) and Details (View 2, default Money)
    val showDetailsView: Boolean = false,
    val selectedDetailsTab: DetailsTab = DetailsTab.MONEY
) {
    val activeAccount: Account
        get() = selectedQuickAccountId?.let { id -> accounts.firstOrNull { it.id == id } }
            ?: accounts.firstOrNull { it.isDefault }
            ?: accounts.firstOrNull()
            ?: Account(id = 1L, serialNumber = 1, name = "Main", shortName = "MN", isDefault = true)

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
