package com.expensetracker.app.ui.state

import com.expensetracker.core.analytics.AnalyticsCalculator
import com.expensetracker.core.analytics.PeriodRangeCalculator
import com.expensetracker.core.model.AnalyticsSummary
import com.expensetracker.core.model.LocalDatabaseInfo
import com.expensetracker.core.model.StatsPeriod
import com.expensetracker.core.model.Transaction
import com.expensetracker.core.model.TransactionType
import com.expensetracker.core.model.UserSettings

enum class DetailsTab(val title: String, val navLabel: String) {
    TRANSACTIONS("History", "History"),
    ADD_INCOME("Add Income", "Income"),
    ANALYTICS("Analytics", "Analytics"),
    SETTINGS("Settings", "Settings")
}

enum class TransactionFilter(val label: String, val type: TransactionType?) {
    ALL("All", null),
    EXPENSE("Expenses", TransactionType.EXPENSE),
    INCOME("Income", TransactionType.INCOME)
}

enum class AnalyticsViewMode(val label: String) {
    EXPENSE("Expense"),
    INCOME("Income")
}

data class MainUiState(
    // Quick expense entry (View 1)
    val expenseAmountInput: String = "",
    val expenseTagInput: String = "",
    val isSubmittingExpense: Boolean = false,
    val expenseError: String? = null,
    val availableTags: List<String> = emptyList(),

    // History — paginated from DB (View 2 - Tab 1)
    val transactions: List<Transaction> = emptyList(),
    val transactionFilter: TransactionFilter = TransactionFilter.ALL,
    val transactionSearchQuery: String = "",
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

    // Profile & local DB info (View 2 - Tab 4)
    val userSettings: UserSettings = UserSettings(),
    val nameDraft: String = "",
    val currencyDraft: String = "₹",
    val isSavingProfile: Boolean = false,
    val profileError: String? = null,
    val databaseInfo: LocalDatabaseInfo = LocalDatabaseInfo(),
    val isExportingBackup: Boolean = false,

    // Navigation inside View 2 (default History)
    val selectedDetailsTab: DetailsTab = DetailsTab.TRANSACTIONS
) {
    val tagSuggestions: List<String>
        get() = AnalyticsCalculator.filterTagSuggestions(availableTags, expenseTagInput)
}
