package com.expensetracker.app.ui.state

import com.expensetracker.core.analytics.AnalyticsCalculator
import com.expensetracker.core.analytics.PeriodRangeCalculator
import com.expensetracker.core.model.AnalyticsSummary
import com.expensetracker.core.model.Budget
import com.expensetracker.core.model.BudgetProgress
import com.expensetracker.core.model.Category
import com.expensetracker.core.model.DateFilterPreset
import com.expensetracker.core.model.LocalDatabaseInfo
import com.expensetracker.core.model.StatsPeriod
import com.expensetracker.core.model.Transaction
import com.expensetracker.core.model.TransactionType
import com.expensetracker.core.model.UserSettings
import java.time.LocalDate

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

enum class SettingsSubPage(val title: String) {
    MENU("Settings"),
    PROFILE("Profile"),
    CATEGORIES("Categories"),
    BUDGETS("Budgets"),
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

    // Profile & local DB info (View 2 - Tab 4)
    val settingsSubPage: SettingsSubPage = SettingsSubPage.MENU,
    val userSettings: UserSettings = UserSettings(),
    val nameDraft: String = "",
    val phoneDraft: String = "",
    val currencyDraft: String = "₹",
    val profileImageDraft: String = "",
    val isSavingProfile: Boolean = false,
    val profileError: String? = null,
    val databaseInfo: LocalDatabaseInfo = LocalDatabaseInfo(),
    val isExportingBackup: Boolean = false,

    // Navigation inside View 2 (default History)
    val selectedDetailsTab: DetailsTab = DetailsTab.TRANSACTIONS
) {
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
