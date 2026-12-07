package com.expensetracker.app.ui.state

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.expensetracker.app.data.LocalConfigStore
import com.expensetracker.core.analytics.AnalyticsCalculator
import com.expensetracker.core.analytics.BudgetAlertEvaluator
import com.expensetracker.core.analytics.PeriodRangeCalculator
import com.expensetracker.core.data.ExpenseRepository
import com.expensetracker.core.model.BudgetAlert
import com.expensetracker.core.model.DateFilterPreset
import com.expensetracker.core.model.LocalDatabaseInfo
import com.expensetracker.core.model.StatsPeriod
import com.expensetracker.core.model.Transaction
import com.expensetracker.core.model.TransactionType
import com.expensetracker.core.model.UserSettings
import com.expensetracker.core.validation.InputValidator
import com.expensetracker.core.validation.ValidationResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

class MainViewModel(
    private val repository: ExpenseRepository,
    private val configStore: LocalConfigStore,
    autoLoadOnStart: Boolean = true,
    private val pageSize: Int = ExpenseRepository.DEFAULT_PAGE_SIZE
) : ViewModel() {

    private val _uiState = MutableStateFlow(buildInitialState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private val _budgetAlerts = MutableSharedFlow<List<BudgetAlert>>(extraBufferCapacity = 8)
    val budgetAlerts: SharedFlow<List<BudgetAlert>> = _budgetAlerts.asSharedFlow()

    private var historyLoadJob: Job? = null
    private var analyticsLoadJob: Job? = null

    init {
        if (autoLoadOnStart) {
            refreshFromDatabase()
        }
    }

    private fun buildInitialState(): MainUiState {
        val cachedProfile = configStore.loadCachedUserSettings()
        return MainUiState(
            userSettings = cachedProfile,
            nameDraft = cachedProfile.userName,
            phoneDraft = cachedProfile.phoneNumber,
            currencyDraft = cachedProfile.currencySymbol,
            profileImageDraft = cachedProfile.profileImagePath
        )
    }

    fun selectDetailsTab(tab: DetailsTab) {
        _uiState.update {
            it.copy(
                selectedDetailsTab = tab,
                settingsSubPage = if (tab == DetailsTab.SETTINGS) it.settingsSubPage else SettingsSubPage.MENU
            )
        }
    }

    fun openSettingsSubPage(subPage: SettingsSubPage) {
        _uiState.update {
            it.copy(
                settingsSubPage = subPage,
                categoryError = null,
                budgetError = null,
                profileError = null
            )
        }
        if (subPage == SettingsSubPage.BUDGETS) {
            refreshBudgetsAndProgress()
        }
    }

    fun openBudgetManagement() {
        _uiState.update {
            it.copy(
                selectedDetailsTab = DetailsTab.SETTINGS,
                settingsSubPage = SettingsSubPage.BUDGETS,
                categoryError = null,
                budgetError = null,
                profileError = null
            )
        }
        refreshBudgetsAndProgress()
    }

    // --- Quick Expense Entry (View 1) ---

    fun onExpenseAmountChanged(value: String) {
        val filtered = filterDecimalInput(value)
        _uiState.update { it.copy(expenseAmountInput = filtered, expenseError = null) }
    }

    fun onExpenseTagChanged(value: String) {
        _uiState.update { it.copy(expenseTagInput = value, expenseError = null) }
    }

    fun submitExpense() {
        val state = _uiState.value
        if (state.isSubmittingExpense) return

        val amountResult = InputValidator.validateAmount(state.expenseAmountInput)
        if (amountResult is ValidationResult.Invalid) {
            _uiState.update { it.copy(expenseError = amountResult.errorMessage) }
            return
        }
        val tagResult = InputValidator.normalizeOptionalTag(state.expenseTagInput)
        if (tagResult is ValidationResult.Invalid) {
            _uiState.update { it.copy(expenseError = tagResult.errorMessage) }
            return
        }

        val amount = (amountResult as ValidationResult.Valid).value
        val tag = (tagResult as ValidationResult.Valid).value

        viewModelScope.launch {
            _uiState.update { it.copy(isSubmittingExpense = true, expenseError = null) }
            repository.addExpense(amount = amount, tag = tag, note = null).fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            expenseAmountInput = "",
                            expenseTagInput = "",
                            isSubmittingExpense = false
                        )
                    }
                    refreshCategories()
                    loadFirstTransactionsPage()
                    loadPeriodAnalytics()
                    evaluateAndDispatchBudgetAlerts(affectedCategory = tag)
                    val label = tag?.let { " ($it)" }.orEmpty()
                    _messages.tryEmit("Expense added$label")
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isSubmittingExpense = false,
                            expenseError = error.message ?: "Failed to save expense"
                        )
                    }
                }
            )
        }
    }

    // --- Add Income & Source (View 2) ---

    fun onIncomeAmountChanged(value: String) {
        val filtered = filterDecimalInput(value)
        _uiState.update { it.copy(incomeAmountInput = filtered, incomeError = null) }
    }

    fun onIncomeSourceChanged(value: String) {
        _uiState.update { it.copy(incomeSourceInput = value, incomeError = null) }
    }

    fun submitIncome() {
        val state = _uiState.value
        if (state.isSubmittingIncome) return

        val amountResult = InputValidator.validateAmount(state.incomeAmountInput)
        if (amountResult is ValidationResult.Invalid) {
            _uiState.update { it.copy(incomeError = amountResult.errorMessage) }
            return
        }
        val sourceResult = InputValidator.validateIncomeSource(state.incomeSourceInput)
        if (sourceResult is ValidationResult.Invalid) {
            _uiState.update { it.copy(incomeError = sourceResult.errorMessage) }
            return
        }

        val amount = (amountResult as ValidationResult.Valid).value
        val source = (sourceResult as ValidationResult.Valid).value

        viewModelScope.launch {
            _uiState.update { it.copy(isSubmittingIncome = true, incomeError = null) }
            repository.addIncome(amount = amount, source = source, note = null).fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            incomeAmountInput = "",
                            incomeSourceInput = "",
                            isSubmittingIncome = false
                        )
                    }
                    refreshCategories()
                    loadFirstTransactionsPage()
                    loadPeriodAnalytics()
                    _messages.tryEmit("Income added from $source")
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isSubmittingIncome = false,
                            incomeError = error.message ?: "Failed to save income"
                        )
                    }
                }
            )
        }
    }

    // --- Paginated History with Search & Date Filters ---

    fun onTransactionFilterSelected(filter: TransactionFilter) {
        if (_uiState.value.transactionFilter == filter) return
        _uiState.update { it.copy(transactionFilter = filter) }
        loadFirstTransactionsPage()
    }

    fun onTransactionSearchQueryChanged(query: String) {
        _uiState.update { it.copy(transactionSearchQuery = query) }
        loadFirstTransactionsPage()
    }

    fun onDateFilterPresetSelected(preset: DateFilterPreset) {
        if (preset == DateFilterPreset.CUSTOM) return
        _uiState.update {
            it.copy(
                dateFilterPreset = preset,
                customStartDate = null,
                customEndDate = null
            )
        }
        loadFirstTransactionsPage()
    }

    fun onCustomDateRangeSelected(startDate: LocalDate, endDate: LocalDate) {
        val orderedStart = if (startDate.isAfter(endDate)) endDate else startDate
        val orderedEnd = if (startDate.isAfter(endDate)) startDate else endDate
        _uiState.update {
            it.copy(
                dateFilterPreset = DateFilterPreset.CUSTOM,
                customStartDate = orderedStart,
                customEndDate = orderedEnd
            )
        }
        loadFirstTransactionsPage()
    }

    fun loadFirstTransactionsPage() {
        historyLoadJob?.cancel()
        historyLoadJob = viewModelScope.launch {
            val state = _uiState.value
            val (startBound, endBound) = PeriodRangeCalculator.computeDateFilterBounds(
                preset = state.dateFilterPreset,
                customStartDate = state.customStartDate,
                customEndDate = state.customEndDate
            )
            _uiState.update {
                it.copy(
                    isLoadingTransactions = true,
                    isLoadingMoreTransactions = false
                )
            }
            repository.getTransactionsPage(
                page = 0,
                pageSize = pageSize,
                typeFilter = state.transactionFilter.type,
                searchQuery = state.transactionSearchQuery,
                startInclusive = startBound,
                endExclusive = endBound
            ).onSuccess { resultPage ->
                _uiState.update {
                    it.copy(
                        transactions = resultPage.items,
                        currentTransactionsPage = resultPage.page,
                        hasMoreTransactions = resultPage.hasMore,
                        totalTransactionCount = resultPage.totalCount,
                        isLoadingTransactions = false
                    )
                }
            }.onFailure {
                _uiState.update { it.copy(isLoadingTransactions = false) }
            }
        }
    }

    fun loadNextTransactionsPage() {
        val state = _uiState.value
        if (state.isLoadingTransactions || state.isLoadingMoreTransactions || !state.hasMoreTransactions) {
            return
        }
        val nextPage = state.currentTransactionsPage + 1
        val (startBound, endBound) = PeriodRangeCalculator.computeDateFilterBounds(
            preset = state.dateFilterPreset,
            customStartDate = state.customStartDate,
            customEndDate = state.customEndDate
        )
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMoreTransactions = true) }
            repository.getTransactionsPage(
                page = nextPage,
                pageSize = pageSize,
                typeFilter = state.transactionFilter.type,
                searchQuery = state.transactionSearchQuery,
                startInclusive = startBound,
                endExclusive = endBound
            ).onSuccess { resultPage ->
                _uiState.update { current ->
                    val existingIds = current.transactions.asSequence().map { it.id }.toHashSet()
                    val merged = current.transactions + resultPage.items.filterNot { it.id in existingIds }
                    current.copy(
                        transactions = merged,
                        currentTransactionsPage = resultPage.page,
                        hasMoreTransactions = resultPage.hasMore,
                        totalTransactionCount = resultPage.totalCount,
                        isLoadingMoreTransactions = false
                    )
                }
            }.onFailure {
                _uiState.update { it.copy(isLoadingMoreTransactions = false) }
            }
        }
    }

    fun deleteTransaction(transaction: Transaction) {
        viewModelScope.launch {
            repository.deleteTransaction(transaction.id).fold(
                onSuccess = {
                    loadFirstTransactionsPage()
                    loadPeriodAnalytics()
                    refreshBudgetsAndProgress()
                    _messages.tryEmit("Transaction deleted")
                },
                onFailure = { error ->
                    _messages.tryEmit(error.message ?: "Failed to delete transaction")
                }
            )
        }
    }

    // --- Analytics: Daily / Weekly / Monthly / Yearly + Expense / Income ---

    fun selectAnalyticsPeriod(period: StatsPeriod) {
        if (_uiState.value.analyticsPeriod == period && _uiState.value.analyticsPeriodOffset == 0) {
            return
        }
        val range = PeriodRangeCalculator.computeRange(period, 0)
        _uiState.update {
            it.copy(
                analyticsPeriod = period,
                analyticsPeriodOffset = 0,
                analyticsPeriodLabel = range.displayLabel
            )
        }
        loadPeriodAnalytics()
    }

    fun stepAnalyticsPeriod(delta: Int) {
        val current = _uiState.value
        val nextOffset = (current.analyticsPeriodOffset + delta).coerceAtMost(0)
        if (nextOffset == current.analyticsPeriodOffset) return
        val range = PeriodRangeCalculator.computeRange(current.analyticsPeriod, nextOffset)
        _uiState.update {
            it.copy(
                analyticsPeriodOffset = nextOffset,
                analyticsPeriodLabel = range.displayLabel
            )
        }
        loadPeriodAnalytics()
    }

    fun selectAnalyticsViewMode(mode: AnalyticsViewMode) {
        _uiState.update { it.copy(analyticsViewMode = mode) }
    }

    fun loadPeriodAnalytics() {
        analyticsLoadJob?.cancel()
        analyticsLoadJob = viewModelScope.launch {
            val state = _uiState.value
            val range = PeriodRangeCalculator.computeRange(
                period = state.analyticsPeriod,
                offset = state.analyticsPeriodOffset
            )
            _uiState.update {
                it.copy(
                    isLoadingAnalytics = true,
                    analyticsPeriodLabel = range.displayLabel
                )
            }
            repository.getTransactionsInRange(
                startInclusive = range.startInclusive,
                endExclusive = range.endExclusive
            ).onSuccess { items ->
                _uiState.update {
                    it.copy(
                        analytics = AnalyticsCalculator.compute(items),
                        isLoadingAnalytics = false
                    )
                }
            }.onFailure {
                _uiState.update { it.copy(isLoadingAnalytics = false) }
            }
        }
    }

    // --- Settings: Category Management ---

    fun selectCategoryManagementTab(type: TransactionType) {
        _uiState.update { it.copy(categoryManagementTab = type, categoryError = null) }
    }

    fun addCategory(name: String, type: TransactionType) {
        val validation = InputValidator.validateCategoryName(name)
        if (validation is ValidationResult.Invalid) {
            _uiState.update { it.copy(categoryError = validation.errorMessage) }
            return
        }
        val cleanName = (validation as ValidationResult.Valid).value
        viewModelScope.launch {
            repository.addCategory(cleanName, type).fold(
                onSuccess = {
                    _uiState.update { it.copy(categoryError = null) }
                    refreshCategories()
                    _messages.tryEmit("Category \"$cleanName\" added")
                },
                onFailure = { error ->
                    _uiState.update { it.copy(categoryError = error.message ?: "Failed to add category") }
                }
            )
        }
    }

    fun updateCategory(categoryId: Long, newName: String) {
        val validation = InputValidator.validateCategoryName(newName)
        if (validation is ValidationResult.Invalid) {
            _uiState.update { it.copy(categoryError = validation.errorMessage) }
            return
        }
        val cleanName = (validation as ValidationResult.Valid).value
        viewModelScope.launch {
            repository.updateCategory(categoryId, cleanName).fold(
                onSuccess = {
                    _uiState.update { it.copy(categoryError = null) }
                    refreshCategories()
                    loadFirstTransactionsPage()
                    loadPeriodAnalytics()
                    refreshBudgetsAndProgress()
                    _messages.tryEmit("Category updated")
                },
                onFailure = { error ->
                    _uiState.update { it.copy(categoryError = error.message ?: "Failed to update category") }
                }
            )
        }
    }

    fun deleteCategory(categoryId: Long) {
        viewModelScope.launch {
            repository.deleteCategory(categoryId).fold(
                onSuccess = {
                    _uiState.update { it.copy(categoryError = null) }
                    refreshCategories()
                    refreshBudgetsAndProgress()
                    _messages.tryEmit("Category deleted")
                },
                onFailure = { error ->
                    _uiState.update { it.copy(categoryError = error.message ?: "Failed to delete category") }
                }
            )
        }
    }

    private suspend fun refreshCategories() {
        val allCategories = repository.getCategories().getOrNull() ?: return
        _uiState.update { state ->
            state.copy(
                expenseCategories = allCategories.filter { it.type == TransactionType.EXPENSE },
                incomeCategories = allCategories.filter { it.type == TransactionType.INCOME }
            )
        }
    }

    // --- Settings: Budget Management & Alerts ---

    fun saveMonthlyBudget(categoryName: String?, rawLimit: String) {
        val validation = InputValidator.validateAmount(rawLimit)
        if (validation is ValidationResult.Invalid) {
            _uiState.update { it.copy(budgetError = validation.errorMessage) }
            return
        }
        val limit = (validation as ValidationResult.Valid).value
        viewModelScope.launch {
            repository.upsertBudget(categoryName, limit).fold(
                onSuccess = {
                    _uiState.update { it.copy(budgetError = null) }
                    refreshBudgetsAndProgress()
                    val label = categoryName ?: "Overall monthly"
                    _messages.tryEmit("$label budget saved")
                },
                onFailure = { error ->
                    _uiState.update { it.copy(budgetError = error.message ?: "Failed to save budget") }
                }
            )
        }
    }

    fun deleteBudget(budgetId: Long) {
        viewModelScope.launch {
            repository.deleteBudget(budgetId).fold(
                onSuccess = {
                    _uiState.update { it.copy(budgetError = null) }
                    refreshBudgetsAndProgress()
                    _messages.tryEmit("Budget removed")
                },
                onFailure = { error ->
                    _uiState.update { it.copy(budgetError = error.message ?: "Failed to delete budget") }
                }
            )
        }
    }

    private fun refreshBudgetsAndProgress() {
        viewModelScope.launch {
            val budgets = repository.getBudgets().getOrElse { return@launch }
            val monthRange = PeriodRangeCalculator.computeRange(StatsPeriod.MONTHLY, 0)
            val monthTx = repository.getTransactionsInRange(
                startInclusive = monthRange.startInclusive,
                endExclusive = monthRange.endExclusive
            ).getOrElse { emptyList() }
            val progress = BudgetAlertEvaluator.computeProgress(monthTx, budgets)
            _uiState.update {
                it.copy(
                    budgets = budgets,
                    budgetProgressList = progress
                )
            }
        }
    }

    private suspend fun evaluateAndDispatchBudgetAlerts(affectedCategory: String?) {
        val budgets = repository.getBudgets().getOrNull().orEmpty()
        if (budgets.isEmpty()) return

        val monthRange = PeriodRangeCalculator.computeRange(StatsPeriod.MONTHLY, 0)
        val monthTx = repository.getTransactionsInRange(
            startInclusive = monthRange.startInclusive,
            endExclusive = monthRange.endExclusive
        ).getOrElse { return }

        val monthKey = PeriodRangeCalculator.currentMonthKey()
        val alreadyNotified = repository.getNotifiedThresholds(monthKey).getOrElse { emptySet() }

        val alerts = BudgetAlertEvaluator.evaluateAlerts(
            monthTransactions = monthTx,
            budgets = budgets,
            alreadyNotifiedKeys = alreadyNotified,
            affectedCategory = affectedCategory
        )

        val progress = BudgetAlertEvaluator.computeProgress(monthTx, budgets)
        _uiState.update { it.copy(budgets = budgets, budgetProgressList = progress) }

        if (alerts.isNotEmpty()) {
            val keysToMark = alerts.flatMap { BudgetAlertEvaluator.keysToMarkNotified(it) }
            repository.markThresholdsNotified(monthKey, keysToMark)
            _budgetAlerts.tryEmit(alerts)
        }
    }

    // --- Settings: Profile (Name, Phone, Currency) & Backup ---

    fun onNameDraftChanged(value: String) {
        _uiState.update { it.copy(nameDraft = value, profileError = null) }
    }

    fun onPhoneDraftChanged(value: String) {
        _uiState.update { it.copy(phoneDraft = value, profileError = null) }
    }

    fun onCurrencyDraftChanged(value: String) {
        _uiState.update { it.copy(currencyDraft = value, profileError = null) }
    }

    fun onProfileImageUpdated(imagePath: String, feedbackMessage: String? = null) {
        val current = _uiState.value
        val updatedSettings = current.userSettings.copy(profileImagePath = imagePath.trim())
        configStore.saveCachedUserSettings(updatedSettings)
        _uiState.update {
            it.copy(
                userSettings = updatedSettings,
                profileImageDraft = updatedSettings.profileImagePath,
                profileError = null
            )
        }
        viewModelScope.launch {
            repository.saveUserSettings(updatedSettings).onSuccess { saved ->
                configStore.saveCachedUserSettings(saved)
                _uiState.update {
                    it.copy(
                        userSettings = saved,
                        profileImageDraft = saved.profileImagePath
                    )
                }
            }
            feedbackMessage?.let { _messages.tryEmit(it) }
        }
    }

    fun saveUserProfile() {
        val state = _uiState.value
        val trimmedName = state.nameDraft.trim()
        if (trimmedName.length > 100) {
            _uiState.update { it.copy(profileError = "Name must be 100 characters or fewer") }
            return
        }
        val phoneResult = InputValidator.validatePhoneNumber(state.phoneDraft)
        if (phoneResult is ValidationResult.Invalid) {
            _uiState.update { it.copy(profileError = phoneResult.errorMessage) }
            return
        }
        val validPhone = (phoneResult as ValidationResult.Valid).value

        val newSettings = UserSettings(
            userName = trimmedName,
            phoneNumber = validPhone,
            currencySymbol = state.currencyDraft.trim().ifBlank { "₹" },
            profileImagePath = state.profileImageDraft.trim()
        )

        configStore.saveCachedUserSettings(newSettings)
        _uiState.update { it.copy(userSettings = newSettings, isSavingProfile = true, profileError = null) }

        viewModelScope.launch {
            repository.saveUserSettings(newSettings).fold(
                onSuccess = { saved ->
                    configStore.saveCachedUserSettings(saved)
                    _uiState.update {
                        it.copy(
                            userSettings = saved,
                            nameDraft = saved.userName,
                            phoneDraft = saved.phoneNumber,
                            currencyDraft = saved.currencySymbol,
                            profileImageDraft = saved.profileImagePath,
                            isSavingProfile = false
                        )
                    }
                    _messages.tryEmit("Profile saved")
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isSavingProfile = false,
                            profileError = error.message ?: "Failed to save profile"
                        )
                    }
                }
            )
        }
    }

    fun setExportingBackup(exporting: Boolean) {
        _uiState.update { it.copy(isExportingBackup = exporting) }
    }

    fun notifyMessage(message: String) {
        _messages.tryEmit(message)
    }

    fun refreshFromDatabase() {
        viewModelScope.launch {
            val dbInfo = repository.initialize().getOrElse {
                LocalDatabaseInfo(isReady = false)
            }
            val allCategories = repository.getCategories().getOrElse { emptyList() }
            val loadedSettings = repository.getUserSettings().getOrNull()?.let { dbSettings ->
                val merged = if (dbSettings.userName.isBlank() &&
                    dbSettings.phoneNumber.isBlank() &&
                    dbSettings.profileImagePath.isBlank() &&
                    (_uiState.value.userSettings.userName.isNotBlank() ||
                        _uiState.value.userSettings.phoneNumber.isNotBlank() ||
                        _uiState.value.userSettings.profileImagePath.isNotBlank())
                ) {
                    _uiState.value.userSettings
                } else {
                    dbSettings
                }
                configStore.saveCachedUserSettings(merged)
                merged
            } ?: _uiState.value.userSettings

            _uiState.update {
                it.copy(
                    databaseInfo = dbInfo,
                    expenseCategories = allCategories.filter { c -> c.type == TransactionType.EXPENSE },
                    incomeCategories = allCategories.filter { c -> c.type == TransactionType.INCOME },
                    userSettings = loadedSettings,
                    nameDraft = loadedSettings.userName,
                    phoneDraft = loadedSettings.phoneNumber,
                    currencyDraft = loadedSettings.currencySymbol,
                    profileImageDraft = loadedSettings.profileImagePath
                )
            }
        }
        loadFirstTransactionsPage()
        loadPeriodAnalytics()
        refreshBudgetsAndProgress()
    }

    companion object {
        fun filterDecimalInput(raw: String): String {
            val result = StringBuilder()
            var hasDot = false
            for (ch in raw) {
                when {
                    ch.isDigit() -> result.append(ch)
                    ch == '.' && !hasDot -> {
                        if (result.isEmpty()) result.append('0')
                        result.append('.')
                        hasDot = true
                    }
                }
            }
            return result.toString()
        }
    }

    class Factory(
        private val repository: ExpenseRepository,
        private val configStore: LocalConfigStore
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(repository, configStore) as T
        }
    }
}
