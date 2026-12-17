package com.expensetracker.app.ui.state

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.expensetracker.app.data.LocalConfigStore
import com.expensetracker.core.analytics.AnalyticsCalculator
import com.expensetracker.core.analytics.BudgetAlertEvaluator
import com.expensetracker.core.analytics.PeriodRangeCalculator
import com.expensetracker.core.data.ExpenseRepository
import com.expensetracker.core.model.Account
import com.expensetracker.core.model.BudgetAlert
import com.expensetracker.core.model.CreditCardReminder
import com.expensetracker.core.model.DateFilterPreset
import com.expensetracker.core.model.DebtDirection
import com.expensetracker.core.model.LocalDatabaseInfo
import com.expensetracker.core.model.RecurrenceInterval
import com.expensetracker.core.model.RecurringTransaction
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
import java.time.ZoneId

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

    private val _recurringReminders = MutableSharedFlow<List<RecurringTransaction>>(extraBufferCapacity = 8)
    val recurringReminders: SharedFlow<List<RecurringTransaction>> = _recurringReminders.asSharedFlow()

    private val _creditCardReminders = MutableSharedFlow<List<CreditCardReminder>>(extraBufferCapacity = 8)
    val creditCardReminders: SharedFlow<List<CreditCardReminder>> = _creditCardReminders.asSharedFlow()

    private var historyLoadJob: Job? = null
    private var analyticsLoadJob: Job? = null

    init {
        if (autoLoadOnStart) {
            refreshFromDatabase()
        }
    }

    private fun buildInitialState(): MainUiState {
        val cachedProfile = configStore.loadCachedUserSettings()
        val pinEnabled = configStore.isPinSet()
        val bioEnabled = pinEnabled && configStore.isBiometricEnabled()
        if (!pinEnabled && configStore.isBiometricEnabled()) {
            configStore.setBiometricEnabled(false)
        }
        configStore.setLastActiveTimestampMs(System.currentTimeMillis())
        return MainUiState(
            userSettings = cachedProfile,
            nameDraft = cachedProfile.userName,
            phoneDraft = cachedProfile.phoneNumber,
            currencyDraft = cachedProfile.currencySymbol,
            profileImageDraft = cachedProfile.profileImagePath,
            isPinEnabled = pinEnabled,
            isBiometricEnabled = bioEnabled,
            isAppLocked = pinEnabled || bioEnabled,
            showDetailsView = false
        )
    }

    fun setShowDetailsView(show: Boolean) {
        _uiState.update { it.copy(showDetailsView = show) }
    }

    fun toggleShowDetailsView() {
        _uiState.update { it.copy(showDetailsView = !it.showDetailsView) }
    }

    fun selectQuickAccount(accountId: Long) {
        if (_uiState.value.activeRegularAccounts.any { it.id == accountId }) {
            _uiState.update { it.copy(selectedQuickAccountId = accountId) }
        }
    }

    fun cycleQuickAccount(step: Int) {
        val state = _uiState.value
        val list = state.activeRegularAccounts
        if (list.size <= 1) return
        val currentIdx = list.indexOfFirst { it.id == state.activeAccount.id }.let {
            if (it < 0) 0 else it
        }
        val nextIdx = (currentIdx + step).mod(list.size)
        _uiState.update { it.copy(selectedQuickAccountId = list[nextIdx].id) }
    }

    fun openProfileSubPage(subPage: ProfileSubPage) {
        _uiState.update {
            it.copy(
                profileSubPage = subPage,
                categoryError = null,
                budgetError = null,
                recurringError = null,
                accountError = null,
                debtError = null,
                profileError = null
            )
        }
        when (subPage) {
            ProfileSubPage.BUDGETS -> refreshBudgetsAndProgress()
            ProfileSubPage.RECURRING -> refreshRecurringTransactions()
            ProfileSubPage.ACCOUNTS -> refreshAccounts()
            ProfileSubPage.DEBT -> {
                refreshDebtBorrowings()
                refreshAccounts()
            }
            else -> Unit
        }
    }

    fun openDebtManagement() {
        _uiState.update {
            it.copy(
                showDetailsView = true,
                selectedDetailsTab = DetailsTab.PROFILE,
                profileSubPage = ProfileSubPage.DEBT,
                categoryError = null,
                budgetError = null,
                recurringError = null,
                accountError = null,
                debtError = null,
                profileError = null
            )
        }
        refreshDebtBorrowings()
        refreshAccounts()
    }

    fun selectDetailsTab(tab: DetailsTab) {
        _uiState.update {
            it.copy(
                selectedDetailsTab = tab,
                profileSubPage = if (tab == DetailsTab.PROFILE) it.profileSubPage else ProfileSubPage.MENU
            )
        }
    }

    fun openBudgetManagement() {
        _uiState.update {
            it.copy(
                selectedDetailsTab = DetailsTab.PROFILE,
                profileSubPage = ProfileSubPage.BUDGETS,
                categoryError = null,
                budgetError = null,
                recurringError = null,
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
        val formatted = InputValidator.formatCategoryLiveInput(value)
        _uiState.update { it.copy(expenseTagInput = formatted, expenseError = null) }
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
        val targetAccountId = state.activeAccount.id

        viewModelScope.launch {
            _uiState.update { it.copy(isSubmittingExpense = true, expenseError = null) }
            repository.addExpense(
                amount = amount,
                tag = tag,
                note = null,
                accountId = targetAccountId
            ).fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            expenseAmountInput = "",
                            expenseTagInput = "",
                            isSubmittingExpense = false
                        )
                    }
                    refreshAccounts()
                    refreshCategories()
                    loadFirstTransactionsPage()
                    loadPeriodAnalytics()
                    evaluateAndDispatchBudgetAlerts(affectedCategory = tag)
                    if (state.activeAccount.isCreditCard) {
                        processCreditCardRemindersInternal(LocalDate.now())
                    }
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

    // --- Add Income / Money to Wallet & Wallet Transfers (View 2) ---

    fun onIncomeAmountChanged(value: String) {
        val filtered = filterDecimalInput(value)
        _uiState.update { it.copy(incomeAmountInput = filtered, incomeError = null) }
    }

    fun onIncomeSourceChanged(value: String) {
        val formatted = InputValidator.formatCategoryLiveInput(value)
        _uiState.update { it.copy(incomeSourceInput = formatted, incomeError = null) }
    }

    fun clearIncomeForm() {
        _uiState.update { it.copy(incomeAmountInput = "", incomeSourceInput = "", incomeError = null) }
    }

    fun submitIncome(accountId: Long = _uiState.value.activeAccount.id, onSuccess: (() -> Unit)? = null) {
        val state = _uiState.value
        if (state.isSubmittingIncome) return

        val amountResult = InputValidator.validateAmount(state.incomeAmountInput)
        if (amountResult is ValidationResult.Invalid) {
            _uiState.update { it.copy(incomeError = amountResult.errorMessage) }
            return
        }
        val sourceResult = InputValidator.normalizeOptionalTag(state.incomeSourceInput)
        if (sourceResult is ValidationResult.Invalid) {
            _uiState.update { it.copy(incomeError = sourceResult.errorMessage) }
            return
        }

        val amount = (amountResult as ValidationResult.Valid).value
        val source = (sourceResult as ValidationResult.Valid).value

        viewModelScope.launch {
            _uiState.update { it.copy(isSubmittingIncome = true, incomeError = null) }
            repository.addIncome(
                amount = amount,
                source = source,
                note = null,
                accountId = accountId
            ).fold(
                onSuccess = { created ->
                    _uiState.update {
                        it.copy(
                            incomeAmountInput = "",
                            incomeSourceInput = "",
                            isSubmittingIncome = false
                        )
                    }
                    refreshAccounts()
                    refreshCategories()
                    loadFirstTransactionsPage()
                    loadPeriodAnalytics()
                    val catSuffix = source?.let { " ($it)" }.orEmpty()
                    _messages.tryEmit("Added to ${created.accountName}$catSuffix")
                    onSuccess?.invoke()
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isSubmittingIncome = false,
                            incomeError = error.message ?: "Failed to add money"
                        )
                    }
                }
            )
        }
    }

    fun transferBetweenWallets(
        fromAccountId: Long,
        toAccountId: Long,
        rawAmount: String,
        rawNote: String? = null,
        onSuccess: (() -> Unit)? = null
    ) {
        if (fromAccountId == toAccountId) {
            _uiState.update { it.copy(moneyError = "Choose two different wallets") }
            return
        }
        val amountResult = InputValidator.validateAmount(rawAmount)
        if (amountResult is ValidationResult.Invalid) {
            _uiState.update { it.copy(moneyError = amountResult.errorMessage) }
            return
        }
        val noteResult = InputValidator.normalizeOptionalNote(rawNote)
        if (noteResult is ValidationResult.Invalid) {
            _uiState.update { it.copy(moneyError = noteResult.errorMessage) }
            return
        }
        val amount = (amountResult as ValidationResult.Valid).value
        val note = (noteResult as ValidationResult.Valid).value

        viewModelScope.launch {
            _uiState.update { it.copy(moneyError = null) }
            repository.addTransfer(
                fromAccountId = fromAccountId,
                toAccountId = toAccountId,
                amount = amount,
                note = note
            ).fold(
                onSuccess = { tx ->
                    refreshAccounts()
                    loadFirstTransactionsPage()
                    loadPeriodAnalytics()
                    _messages.tryEmit("Transferred ${tx.tagOrSource ?: ""}".trim())
                    onSuccess?.invoke()
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(moneyError = err.message ?: "Transfer failed")
                    }
                }
            )
        }
    }

    fun clearMoneyError() {
        _uiState.update { it.copy(moneyError = null) }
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
                endExclusive = endBound,
                typesFilter = state.transactionFilter.types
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
                endExclusive = endBound,
                typesFilter = state.transactionFilter.types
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
                    refreshAccounts()
                    refreshDebtBorrowings()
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

    fun updateCurrencySymbol(symbol: String) {
        val cleanCurrency = symbol.trim().ifBlank { "₹" }
        val updatedSettings = _uiState.value.userSettings.copy(currencySymbol = cleanCurrency)
        configStore.saveCachedUserSettings(updatedSettings)
        _uiState.update {
            it.copy(
                userSettings = updatedSettings,
                currencyDraft = cleanCurrency,
                profileError = null
            )
        }
        viewModelScope.launch {
            repository.saveUserSettings(updatedSettings).onSuccess { saved ->
                configStore.saveCachedUserSettings(saved)
                _uiState.update {
                    it.copy(userSettings = saved, currencyDraft = saved.currencySymbol)
                }
            }
            _messages.tryEmit("Currency updated to $cleanCurrency")
        }
    }

    fun saveUserName(rawName: String) {
        val trimmedName = rawName.trim()
        if (trimmedName.length > 100) {
            _uiState.update { it.copy(profileError = "Name must be 100 characters or fewer") }
            return
        }
        val updatedSettings = _uiState.value.userSettings.copy(userName = trimmedName)
        configStore.saveCachedUserSettings(updatedSettings)
        _uiState.update {
            it.copy(
                userSettings = updatedSettings,
                nameDraft = trimmedName,
                profileError = null
            )
        }
        viewModelScope.launch {
            repository.saveUserSettings(updatedSettings).fold(
                onSuccess = { saved ->
                    configStore.saveCachedUserSettings(saved)
                    _uiState.update {
                        it.copy(
                            userSettings = saved,
                            nameDraft = saved.userName
                        )
                    }
                    _messages.tryEmit("Name updated")
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(profileError = error.message ?: "Failed to save name")
                    }
                }
            )
        }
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

    // --- Accounts / Wallets Management ---

    fun addAccount(rawName: String, rawShortName: String) {
        val nameResult = InputValidator.validateAccountName(rawName)
        if (nameResult is ValidationResult.Invalid) {
            _uiState.update { it.copy(accountError = nameResult.errorMessage) }
            return
        }
        val validName = (nameResult as ValidationResult.Valid).value
        val shortResult = InputValidator.normalizeAccountShortName(rawShortName, validName)
        if (shortResult is ValidationResult.Invalid) {
            _uiState.update { it.copy(accountError = shortResult.errorMessage) }
            return
        }
        val validShort = (shortResult as ValidationResult.Valid).value

        viewModelScope.launch {
            repository.addAccount(validName, validShort).fold(
                onSuccess = { created ->
                    _uiState.update { it.copy(accountError = null) }
                    refreshAccounts()
                    _messages.tryEmit("Wallet #${created.serialNumber} ${created.name} added")
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(accountError = err.message ?: "Could not add wallet (name may already exist)")
                    }
                }
            )
        }
    }

    fun updateAccount(accountId: Long, rawName: String, rawShortName: String) {
        val nameResult = InputValidator.validateAccountName(rawName)
        if (nameResult is ValidationResult.Invalid) {
            _uiState.update { it.copy(accountError = nameResult.errorMessage) }
            return
        }
        val validName = (nameResult as ValidationResult.Valid).value
        val shortResult = InputValidator.normalizeAccountShortName(rawShortName, validName)
        if (shortResult is ValidationResult.Invalid) {
            _uiState.update { it.copy(accountError = shortResult.errorMessage) }
            return
        }
        val validShort = (shortResult as ValidationResult.Valid).value

        viewModelScope.launch {
            repository.updateAccount(accountId, validName, validShort).fold(
                onSuccess = {
                    _uiState.update { it.copy(accountError = null) }
                    refreshAccounts()
                    loadFirstTransactionsPage()
                    refreshRecurringTransactions()
                    _messages.tryEmit("Wallet updated")
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(accountError = err.message ?: "Failed to update wallet")
                    }
                }
            )
        }
    }

    fun addCreditCardAccount(
        rawName: String,
        rawShortName: String,
        rawCreditLimit: String,
        rawBillingDay: String,
        rawSettlementDay: String,
        plannedSettlementAccountId: Long? = null
    ) {
        val nameResult = InputValidator.validateAccountName(rawName)
        if (nameResult is ValidationResult.Invalid) {
            _uiState.update { it.copy(accountError = nameResult.errorMessage) }
            return
        }
        val validName = (nameResult as ValidationResult.Valid).value
        val shortResult = InputValidator.normalizeAccountShortName(rawShortName, validName)
        if (shortResult is ValidationResult.Invalid) {
            _uiState.update { it.copy(accountError = shortResult.errorMessage) }
            return
        }
        val validShort = (shortResult as ValidationResult.Valid).value
        val limitResult = InputValidator.validateAmount(rawCreditLimit)
        if (limitResult is ValidationResult.Invalid) {
            _uiState.update { it.copy(accountError = limitResult.errorMessage.replace("Amount", "Credit limit")) }
            return
        }
        val billingResult = InputValidator.validateDayOfMonth(rawBillingDay, "Billing date")
        if (billingResult is ValidationResult.Invalid) {
            _uiState.update { it.copy(accountError = billingResult.errorMessage) }
            return
        }
        val settlementResult = InputValidator.validateDayOfMonth(rawSettlementDay, "Last settlement date")
        if (settlementResult is ValidationResult.Invalid) {
            _uiState.update { it.copy(accountError = settlementResult.errorMessage) }
            return
        }

        viewModelScope.launch {
            repository.addCreditCardAccount(
                name = validName,
                shortName = validShort,
                creditLimit = (limitResult as ValidationResult.Valid).value,
                billingDay = (billingResult as ValidationResult.Valid).value,
                settlementDay = (settlementResult as ValidationResult.Valid).value,
                plannedSettlementAccountId = plannedSettlementAccountId
            ).fold(
                onSuccess = { created ->
                    _uiState.update { it.copy(accountError = null) }
                    refreshAccounts()
                    _messages.tryEmit("Credit card #${created.serialNumber} ${created.name} added")
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(accountError = err.message ?: "Could not add credit card")
                    }
                }
            )
        }
    }

    fun updateCreditCardAccount(
        accountId: Long,
        rawName: String,
        rawShortName: String,
        rawCreditLimit: String,
        rawBillingDay: String,
        rawSettlementDay: String,
        plannedSettlementAccountId: Long? = null
    ) {
        val nameResult = InputValidator.validateAccountName(rawName)
        if (nameResult is ValidationResult.Invalid) {
            _uiState.update { it.copy(accountError = nameResult.errorMessage) }
            return
        }
        val validName = (nameResult as ValidationResult.Valid).value
        val shortResult = InputValidator.normalizeAccountShortName(rawShortName, validName)
        if (shortResult is ValidationResult.Invalid) {
            _uiState.update { it.copy(accountError = shortResult.errorMessage) }
            return
        }
        val validShort = (shortResult as ValidationResult.Valid).value
        val limitResult = InputValidator.validateAmount(rawCreditLimit)
        if (limitResult is ValidationResult.Invalid) {
            _uiState.update { it.copy(accountError = limitResult.errorMessage.replace("Amount", "Credit limit")) }
            return
        }
        val billingResult = InputValidator.validateDayOfMonth(rawBillingDay, "Billing date")
        if (billingResult is ValidationResult.Invalid) {
            _uiState.update { it.copy(accountError = billingResult.errorMessage) }
            return
        }
        val settlementResult = InputValidator.validateDayOfMonth(rawSettlementDay, "Last settlement date")
        if (settlementResult is ValidationResult.Invalid) {
            _uiState.update { it.copy(accountError = settlementResult.errorMessage) }
            return
        }

        viewModelScope.launch {
            repository.updateCreditCardAccount(
                id = accountId,
                name = validName,
                shortName = validShort,
                creditLimit = (limitResult as ValidationResult.Valid).value,
                billingDay = (billingResult as ValidationResult.Valid).value,
                settlementDay = (settlementResult as ValidationResult.Valid).value,
                plannedSettlementAccountId = plannedSettlementAccountId
            ).fold(
                onSuccess = {
                    _uiState.update { it.copy(accountError = null) }
                    refreshAccounts()
                    loadFirstTransactionsPage()
                    refreshRecurringTransactions()
                    processCreditCardRemindersInternal(LocalDate.now())
                    _messages.tryEmit("Credit card updated")
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(accountError = err.message ?: "Failed to update credit card")
                    }
                }
            )
        }
    }

    fun setCreditCardPlannedAccount(cardAccountId: Long, plannedAccountId: Long?) {
        viewModelScope.launch {
            repository.setCreditCardPlannedAccount(cardAccountId, plannedAccountId).fold(
                onSuccess = {
                    _uiState.update { it.copy(accountError = null) }
                    refreshAccounts()
                    _messages.tryEmit("Settlement plan updated")
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(accountError = err.message ?: "Failed to update settlement plan")
                    }
                }
            )
        }
    }

    fun settleCreditCard(
        cardAccountId: Long,
        fromAccountId: Long,
        rawAmount: String,
        rawNote: String = ""
    ) {
        val amountResult = InputValidator.validateAmount(rawAmount)
        if (amountResult is ValidationResult.Invalid) {
            _uiState.update { it.copy(accountError = amountResult.errorMessage) }
            return
        }
        val noteResult = InputValidator.normalizeOptionalNote(rawNote)
        if (noteResult is ValidationResult.Invalid) {
            _uiState.update { it.copy(accountError = noteResult.errorMessage) }
            return
        }
        val amount = (amountResult as ValidationResult.Valid).value
        val note = (noteResult as ValidationResult.Valid).value

        viewModelScope.launch {
            repository.settleCreditCard(
                cardAccountId = cardAccountId,
                fromAccountId = fromAccountId,
                amount = amount,
                note = note
            ).fold(
                onSuccess = {
                    _uiState.update { it.copy(accountError = null) }
                    refreshAccounts()
                    loadFirstTransactionsPage()
                    loadPeriodAnalytics()
                    _messages.tryEmit("Credit card payment recorded")
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(accountError = err.message ?: "Failed to settle credit card")
                    }
                }
            )
        }
    }

    fun setDefaultAccount(accountId: Long) {
        viewModelScope.launch {
            repository.setDefaultAccount(accountId).fold(
                onSuccess = {
                    _uiState.update { it.copy(accountError = null, selectedQuickAccountId = null) }
                    refreshAccounts()
                    _messages.tryEmit("Default wallet updated")
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(accountError = err.message ?: "Failed to set default wallet")
                    }
                }
            )
        }
    }

    fun moveAccount(accountId: Long, delta: Int) {
        val current = _uiState.value.accounts
        val idx = current.indexOfFirst { it.id == accountId }
        if (idx < 0 || delta == 0) return
        val step = if (delta > 0) 1 else -1
        var targetIdx = idx + step
        while (targetIdx in current.indices && current[targetIdx].isActive != current[idx].isActive) {
            targetIdx += step
        }
        if (targetIdx !in current.indices) return

        val reordered = current.toMutableList()
        val temp = reordered[idx]
        reordered[idx] = reordered[targetIdx]
        reordered[targetIdx] = temp
        val orderedIds = reordered.map { it.id }

        viewModelScope.launch {
            repository.reorderAccounts(orderedIds).fold(
                onSuccess = {
                    _uiState.update { it.copy(accountError = null) }
                    refreshAccounts()
                    loadFirstTransactionsPage()
                    refreshRecurringTransactions()
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(accountError = err.message ?: "Failed to reorder wallets")
                    }
                }
            )
        }
    }

    fun deleteAccount(accountId: Long) {
        viewModelScope.launch {
            repository.deleteAccount(accountId).fold(
                onSuccess = {
                    _uiState.update { it.copy(accountError = null) }
                    refreshAccounts()
                    refreshRecurringTransactions()
                    _messages.tryEmit("Wallet deleted")
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(accountError = err.message ?: "Could not delete wallet")
                    }
                }
            )
        }
    }

    fun setAccountActive(accountId: Long, isActive: Boolean) {
        viewModelScope.launch {
            repository.setAccountActive(accountId, isActive).fold(
                onSuccess = { updated ->
                    _uiState.update { current ->
                        val nextSelectedId = if (!isActive && current.selectedQuickAccountId == accountId) {
                            null
                        } else {
                            current.selectedQuickAccountId
                        }
                        val nextDetailsTarget = if (current.accountDetailsTarget?.id == accountId) {
                            updated
                        } else {
                            current.accountDetailsTarget
                        }
                        current.copy(
                            accountError = null,
                            selectedQuickAccountId = nextSelectedId,
                            accountDetailsTarget = nextDetailsTarget
                        )
                    }
                    refreshAccounts()
                    refreshRecurringTransactions()
                    _messages.tryEmit(
                        if (isActive) "${updated.name} reactivated" else "${updated.name} deactivated"
                    )
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(accountError = err.message ?: "Failed to update account status")
                    }
                }
            )
        }
    }

    fun loadAccountDetails(account: Account) {
        _uiState.update {
            it.copy(
                accountDetailsTarget = account,
                accountDetailsTransactions = emptyList(),
                isLoadingAccountDetails = true
            )
        }
        viewModelScope.launch {
            repository.getTransactionsForAccount(account.id).fold(
                onSuccess = { txs ->
                    _uiState.update {
                        it.copy(
                            accountDetailsTransactions = txs,
                            isLoadingAccountDetails = false
                        )
                    }
                },
                onFailure = {
                    _uiState.update { it.copy(isLoadingAccountDetails = false) }
                }
            )
        }
    }

    fun clearAccountDetails() {
        _uiState.update {
            it.copy(
                accountDetailsTarget = null,
                accountDetailsTransactions = emptyList(),
                isLoadingAccountDetails = false
            )
        }
    }

    private fun refreshAccounts() {
        viewModelScope.launch {
            val allAccounts = repository.getAccounts().getOrNull() ?: return@launch
            applyAccountsToState(allAccounts)
        }
    }

    private fun applyAccountsToState(allAccounts: List<Account>) {
        val regularAccounts = allAccounts.filter { !it.isDebt }
        val builtInDebt = allAccounts.firstOrNull { it.isDebt }
        _uiState.update { state ->
            val validQuickId = state.selectedQuickAccountId?.takeIf { qid ->
                regularAccounts.any { it.id == qid && it.isActive }
            }
            state.copy(
                accounts = regularAccounts,
                debtAccount = builtInDebt ?: state.debtAccount,
                selectedQuickAccountId = validQuickId
            )
        }
    }

    // --- Debt Account Management (Borrowings & Repayments) ---

    fun clearDebtError() {
        _uiState.update { it.copy(debtError = null) }
    }

    fun addDebtBorrowing(
        rawSourceName: String,
        rawAmount: String,
        borrowDate: LocalDate,
        dueDate: LocalDate?,
        rawNote: String?,
        direction: DebtDirection = DebtDirection.BORROWED,
        accountId: Long? = null,
        onSuccess: (() -> Unit)? = null
    ) {
        val state = _uiState.value
        if (state.isSubmittingDebt) return

        val sourceValidation = InputValidator.validateDebtSource(rawSourceName)
        if (sourceValidation is ValidationResult.Invalid) {
            _uiState.update { it.copy(debtError = sourceValidation.errorMessage) }
            return
        }
        val amountValidation = InputValidator.validateAmount(rawAmount)
        if (amountValidation is ValidationResult.Invalid) {
            _uiState.update { it.copy(debtError = amountValidation.errorMessage) }
            return
        }
        val noteValidation = InputValidator.normalizeOptionalNote(rawNote)
        if (noteValidation is ValidationResult.Invalid) {
            _uiState.update { it.copy(debtError = noteValidation.errorMessage) }
            return
        }
        if (dueDate != null && dueDate.isBefore(borrowDate)) {
            _uiState.update { it.copy(debtError = "Repayment date cannot be before borrowing date") }
            return
        }
        val targetDebitAccount = accountId?.let { id ->
            state.activeFundingAccounts.firstOrNull { it.id == id }
        }
        if (targetDebitAccount == null) {
            _uiState.update {
                it.copy(
                    debtError = if (state.activeFundingAccounts.isEmpty()) {
                        "No active debit wallet available"
                    } else {
                        "Select an active debit wallet"
                    }
                )
            }
            return
        }

        val source = (sourceValidation as ValidationResult.Valid).value
        val amount = (amountValidation as ValidationResult.Valid).value
        val note = (noteValidation as ValidationResult.Valid).value

        viewModelScope.launch {
            _uiState.update { it.copy(isSubmittingDebt = true, debtError = null) }
            repository.addDebtBorrowing(
                sourceName = source,
                amount = amount,
                borrowDate = borrowDate,
                dueDate = dueDate,
                note = note,
                direction = direction,
                accountId = targetDebitAccount.id
            ).fold(
                onSuccess = {
                    _uiState.update { it.copy(isSubmittingDebt = false, debtError = null) }
                    refreshDebtBorrowings()
                    refreshAccounts()
                    loadFirstTransactionsPage()
                    loadPeriodAnalytics()
                    _messages.tryEmit(
                        if (direction == DebtDirection.LENT) {
                            "Lent to $source recorded"
                        } else {
                            "Borrowing from $source added to ${targetDebitAccount.name}"
                        }
                    )
                    onSuccess?.invoke()
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isSubmittingDebt = false,
                            debtError = err.message ?: "Failed to record debt entry"
                        )
                    }
                }
            )
        }
    }

    fun recordDebtRepayment(
        borrowingId: Long,
        accountId: Long,
        rawAmount: String,
        repaymentDate: LocalDate,
        rawNote: String?,
        onSuccess: (() -> Unit)? = null
    ) {
        val state = _uiState.value
        if (state.isSubmittingDebt) return

        val amountValidation = InputValidator.validateAmount(rawAmount)
        if (amountValidation is ValidationResult.Invalid) {
            _uiState.update { it.copy(debtError = amountValidation.errorMessage) }
            return
        }
        val noteValidation = InputValidator.normalizeOptionalNote(rawNote)
        if (noteValidation is ValidationResult.Invalid) {
            _uiState.update { it.copy(debtError = noteValidation.errorMessage) }
            return
        }
        val amount = (amountValidation as ValidationResult.Valid).value
        val note = (noteValidation as ValidationResult.Valid).value

        viewModelScope.launch {
            _uiState.update { it.copy(isSubmittingDebt = true, debtError = null) }
            repository.recordDebtRepayment(
                borrowingId = borrowingId,
                accountId = accountId,
                amount = amount,
                repaymentDate = repaymentDate,
                note = note
            ).fold(
                onSuccess = { rep ->
                    _uiState.update { it.copy(isSubmittingDebt = false, debtError = null) }
                    refreshDebtBorrowings()
                    refreshAccounts()
                    loadFirstTransactionsPage()
                    loadPeriodAnalytics()
                    val isLent = state.debtBorrowings.firstOrNull { it.id == borrowingId }?.direction == DebtDirection.LENT
                    _messages.tryEmit(
                        if (isLent) {
                            "Received from ${rep.sourceName} into ${rep.accountName}"
                        } else {
                            "Repaid ${rep.sourceName} from ${rep.accountName}"
                        }
                    )
                    onSuccess?.invoke()
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isSubmittingDebt = false,
                            debtError = err.message ?: "Failed to record repayment"
                        )
                    }
                }
            )
        }
    }

    fun deleteDebtBorrowing(borrowingId: Long) {
        viewModelScope.launch {
            repository.deleteDebtBorrowing(borrowingId).fold(
                onSuccess = {
                    _uiState.update { it.copy(debtError = null) }
                    refreshDebtBorrowings()
                    refreshAccounts()
                    loadFirstTransactionsPage()
                    loadPeriodAnalytics()
                    _messages.tryEmit("Borrowing deleted")
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(debtError = err.message ?: "Failed to delete borrowing")
                    }
                }
            )
        }
    }

    private fun refreshDebtBorrowings() {
        viewModelScope.launch {
            val borrowings = repository.getDebtBorrowings().getOrNull() ?: return@launch
            _uiState.update { it.copy(debtBorrowings = borrowings) }
        }
    }

    // --- Security (PIN, Fingerprint, 10-min Inactivity Lock, Full App Reset) ---

    fun recordUserActivity(nowMs: Long = System.currentTimeMillis()) {
        if (!_uiState.value.isAppLocked) {
            configStore.setLastActiveTimestampMs(nowMs)
        }
    }

    fun checkInactivityAndLock(nowMs: Long = System.currentTimeMillis()) {
        val lastActive = configStore.getLastActiveTimestampMs()
        if (lastActive > 0L && (nowMs - lastActive) >= INACTIVITY_TIMEOUT_MS) {
            resetToHomeOnTimeout(nowMs)
        }
    }

    fun resetToHomeOnTimeout(nowMs: Long = System.currentTimeMillis()) {
        val shouldLock = configStore.isPinSet() || configStore.isBiometricEnabled()
        _uiState.update {
            it.copy(
                showDetailsView = false,
                selectedDetailsTab = DetailsTab.MONEY,
                profileSubPage = ProfileSubPage.MENU,
                selectedQuickAccountId = null,
                isAppLocked = shouldLock,
                lockError = null
            )
        }
        if (!shouldLock) {
            configStore.setLastActiveTimestampMs(nowMs)
        }
    }

    fun unlockWithPin(pin: String, nowMs: Long = System.currentTimeMillis()) {
        if (configStore.verifyPin(pin)) {
            configStore.setLastActiveTimestampMs(nowMs)
            _uiState.update { it.copy(isAppLocked = false, lockError = null) }
        } else {
            _uiState.update { it.copy(lockError = "Incorrect PIN") }
        }
    }

    fun clearLockError() {
        _uiState.update { it.copy(lockError = null) }
    }

    fun unlockWithBiometric(nowMs: Long = System.currentTimeMillis()) {
        configStore.setLastActiveTimestampMs(nowMs)
        _uiState.update { it.copy(isAppLocked = false, lockError = null) }
    }

    fun verifyCurrentPin(pin: String): Boolean = configStore.verifyPin(pin)

    fun setSecurityPin(pin: String) {
        if (pin.length != 4 || !pin.all { it.isDigit() }) {
            _messages.tryEmit("PIN must be 4 digits")
            return
        }
        configStore.setPin(pin)
        _uiState.update { it.copy(isPinEnabled = true) }
        _messages.tryEmit("PIN lock enabled")
    }

    fun removeSecurityPin() {
        configStore.clearPin()
        val hadBiometric = configStore.isBiometricEnabled()
        if (hadBiometric) {
            configStore.setBiometricEnabled(false)
        }
        _uiState.update { it.copy(isPinEnabled = false, isBiometricEnabled = false) }
        _messages.tryEmit(
            if (hadBiometric) "PIN lock and fingerprint unlock removed" else "PIN lock removed"
        )
    }

    fun setBiometricEnabled(enabled: Boolean) {
        if (enabled && !configStore.isPinSet()) {
            configStore.setBiometricEnabled(false)
            _uiState.update { it.copy(isBiometricEnabled = false) }
            _messages.tryEmit("Set a 4-digit PIN first to enable fingerprint unlock")
            return
        }
        configStore.setBiometricEnabled(enabled)
        _uiState.update { it.copy(isBiometricEnabled = enabled) }
        _messages.tryEmit(if (enabled) "Fingerprint unlock enabled" else "Fingerprint unlock disabled")
    }

    fun deleteAllAppData(onBeforeReset: (() -> Unit)? = null) {
        viewModelScope.launch {
            onBeforeReset?.invoke()
            repository.deleteAllData().fold(
                onSuccess = {
                    configStore.clearAllPreferences()
                    _uiState.update {
                        MainUiState(
                            selectedDetailsTab = DetailsTab.PROFILE,
                            profileSubPage = ProfileSubPage.MENU
                        )
                    }
                    refreshFromDatabase()
                    _messages.tryEmit("All app data deleted")
                },
                onFailure = { err ->
                    _messages.tryEmit(err.message ?: "Failed to delete app data")
                }
            )
        }
    }

    // --- Recurring Transactions ---

    fun addRecurringTransaction(
        title: String,
        type: TransactionType,
        rawAmount: String,
        interval: RecurrenceInterval,
        intervalCount: Int,
        startDate: LocalDate,
        accountId: Long = _uiState.value.activeAccount.id,
        today: LocalDate = LocalDate.now()
    ) {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) {
            _uiState.update { it.copy(recurringError = "Title is required") }
            return
        }
        if (cleanTitle.length > 60) {
            _uiState.update { it.copy(recurringError = "Title must be 60 characters or fewer") }
            return
        }
        val amountValidation = InputValidator.validateAmount(rawAmount)
        if (amountValidation is ValidationResult.Invalid) {
            _uiState.update { it.copy(recurringError = amountValidation.errorMessage) }
            return
        }
        val amount = (amountValidation as ValidationResult.Valid).value

        viewModelScope.launch {
            repository.addRecurringTransaction(
                title = cleanTitle,
                type = type,
                amount = amount,
                interval = interval,
                intervalCount = intervalCount.coerceAtLeast(1),
                startDate = startDate,
                accountId = accountId
            ).fold(
                onSuccess = {
                    _uiState.update { it.copy(recurringError = null) }
                    processRecurringInternal(today)
                    _messages.tryEmit("Recurring transaction added")
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(recurringError = err.message ?: "Failed to add recurring transaction")
                    }
                }
            )
        }
    }

    fun deleteRecurringTransaction(id: Long) {
        viewModelScope.launch {
            repository.deleteRecurringTransaction(id).fold(
                onSuccess = {
                    _uiState.update { it.copy(recurringError = null) }
                    refreshRecurringTransactions()
                    _messages.tryEmit("Recurring transaction deleted")
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(recurringError = err.message ?: "Failed to delete recurring transaction")
                    }
                }
            )
        }
    }

    fun processDueRecurring(today: LocalDate = LocalDate.now()) {
        viewModelScope.launch {
            processRecurringInternal(today)
        }
    }

    private fun refreshRecurringTransactions() {
        viewModelScope.launch {
            val rules = repository.getRecurringTransactions().getOrNull() ?: return@launch
            _uiState.update { it.copy(recurringTransactions = rules) }
        }
    }

    private suspend fun processRecurringInternal(today: LocalDate = LocalDate.now()) {
        val result = repository.processDueRecurringTransactions(
            today = today,
            zoneId = ZoneId.systemDefault()
        ).getOrNull()
        val updatedRules = repository.getRecurringTransactions().getOrNull().orEmpty()
        _uiState.update { it.copy(recurringTransactions = updatedRules) }

        if (result != null) {
            if (result.createdTransactions.isNotEmpty()) {
                refreshAccounts()
                refreshCategories()
                loadFirstTransactionsPage()
                loadPeriodAnalytics()
                val hasExpense = result.createdTransactions.any { it.type == TransactionType.EXPENSE }
                if (hasExpense) {
                    evaluateAndDispatchBudgetAlerts(affectedCategory = null)
                } else {
                    refreshBudgetsAndProgress()
                }
            }
            if (result.dayBeforeReminders.isNotEmpty()) {
                _recurringReminders.tryEmit(result.dayBeforeReminders)
            }
        }
    }

    private suspend fun processCreditCardRemindersInternal(today: LocalDate = LocalDate.now()) {
        val reminders = repository.processDueCreditCardReminders(today).getOrNull().orEmpty()
        if (reminders.isNotEmpty()) {
            _creditCardReminders.tryEmit(reminders)
        }
    }

    fun processDueCreditCardReminders(today: LocalDate = LocalDate.now()) {
        viewModelScope.launch {
            processCreditCardRemindersInternal(today)
        }
    }

    fun refreshFromDatabase() {
        viewModelScope.launch {
            val dbInfo = repository.initialize().getOrElse {
                LocalDatabaseInfo(isReady = false)
            }
            processRecurringInternal(LocalDate.now())
            processCreditCardRemindersInternal(LocalDate.now())
            val allAccounts = repository.getAccounts().getOrElse { emptyList() }
            val regularAccounts = allAccounts.filter { !it.isDebt }
            val builtInDebt = allAccounts.firstOrNull { it.isDebt }
            val debtBorrowings = repository.getDebtBorrowings().getOrElse { emptyList() }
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
                    accounts = regularAccounts,
                    debtAccount = builtInDebt ?: it.debtAccount,
                    debtBorrowings = debtBorrowings,
                    expenseCategories = allCategories.filter { c -> c.type == TransactionType.EXPENSE },
                    incomeCategories = allCategories.filter { c -> c.type == TransactionType.INCOME },
                    userSettings = loadedSettings,
                    nameDraft = loadedSettings.userName,
                    phoneDraft = loadedSettings.phoneNumber,
                    currencyDraft = loadedSettings.currencySymbol,
                    profileImageDraft = loadedSettings.profileImagePath,
                    isPinEnabled = configStore.isPinSet(),
                    isBiometricEnabled = configStore.isPinSet() && configStore.isBiometricEnabled()
                )
            }
            loadFirstTransactionsPage()
            loadPeriodAnalytics()
            refreshBudgetsAndProgress()
        }
    }

    companion object {
        const val INACTIVITY_TIMEOUT_MS = 10L * 60L * 1000L

        fun filterDecimalInput(raw: String): String = InputValidator.filterDecimalInput(raw)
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
