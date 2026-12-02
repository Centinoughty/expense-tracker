package com.expensetracker.app.ui.state

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.expensetracker.app.data.LocalConfigStore
import com.expensetracker.core.analytics.AnalyticsCalculator
import com.expensetracker.core.analytics.PeriodRangeCalculator
import com.expensetracker.core.data.ExpenseRepository
import com.expensetracker.core.model.LocalDatabaseInfo
import com.expensetracker.core.model.StatsPeriod
import com.expensetracker.core.model.Transaction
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
            currencyDraft = cachedProfile.currencySymbol
        )
    }

    fun selectDetailsTab(tab: DetailsTab) {
        _uiState.update { it.copy(selectedDetailsTab = tab) }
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
                    val currentTags = _uiState.value.availableTags
                    val refreshedTags = repository.getAllTags().getOrElse {
                        if (tag != null && currentTags.none { existing -> existing.equals(tag, ignoreCase = true) }) {
                            listOf(tag) + currentTags
                        } else {
                            currentTags
                        }
                    }
                    _uiState.update {
                        it.copy(
                            expenseAmountInput = "",
                            expenseTagInput = "",
                            isSubmittingExpense = false,
                            availableTags = refreshedTags
                        )
                    }
                    loadFirstTransactionsPage()
                    loadPeriodAnalytics()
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

    // --- Paginated History ---

    fun onTransactionFilterSelected(filter: TransactionFilter) {
        if (_uiState.value.transactionFilter == filter) return
        _uiState.update { it.copy(transactionFilter = filter) }
        loadFirstTransactionsPage()
    }

    fun onTransactionSearchQueryChanged(query: String) {
        _uiState.update { it.copy(transactionSearchQuery = query) }
        loadFirstTransactionsPage()
    }

    fun loadFirstTransactionsPage() {
        historyLoadJob?.cancel()
        historyLoadJob = viewModelScope.launch {
            val state = _uiState.value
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
                searchQuery = state.transactionSearchQuery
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
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMoreTransactions = true) }
            repository.getTransactionsPage(
                page = nextPage,
                pageSize = pageSize,
                typeFilter = state.transactionFilter.type,
                searchQuery = state.transactionSearchQuery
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

    // --- Settings: Name, Currency, Backup ---

    fun onNameDraftChanged(value: String) {
        _uiState.update { it.copy(nameDraft = value, profileError = null) }
    }

    fun onCurrencyDraftChanged(value: String) {
        _uiState.update { it.copy(currencyDraft = value, profileError = null) }
    }

    fun saveUserProfile() {
        val state = _uiState.value
        val trimmedName = state.nameDraft.trim()
        if (trimmedName.length > 100) {
            _uiState.update { it.copy(profileError = "Name must be 100 characters or fewer") }
            return
        }
        val newSettings = UserSettings(
            userName = trimmedName,
            currencySymbol = state.currencyDraft.trim().ifBlank { "₹" }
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
                            currencyDraft = saved.currencySymbol,
                            isSavingProfile = false
                        )
                    }
                    _messages.tryEmit("Settings saved")
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isSavingProfile = false,
                            profileError = error.message ?: "Failed to save settings"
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
            val loadedTags = repository.getAllTags().getOrElse { _uiState.value.availableTags }
            val loadedSettings = repository.getUserSettings().getOrNull()?.let { dbSettings ->
                val merged = if (dbSettings.userName.isBlank() && _uiState.value.userSettings.userName.isNotBlank()) {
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
                    availableTags = loadedTags,
                    userSettings = loadedSettings,
                    nameDraft = loadedSettings.userName,
                    currencyDraft = loadedSettings.currencySymbol
                )
            }
        }
        loadFirstTransactionsPage()
        loadPeriodAnalytics()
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
