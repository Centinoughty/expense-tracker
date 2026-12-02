package com.expensetracker.app

import com.expensetracker.app.data.LocalConfigStore
import com.expensetracker.app.ui.state.AnalyticsViewMode
import com.expensetracker.app.ui.state.DetailsTab
import com.expensetracker.app.ui.state.MainViewModel
import com.expensetracker.app.ui.state.TransactionFilter
import com.expensetracker.core.data.ExpenseRepository
import com.expensetracker.core.model.LocalDatabaseInfo
import com.expensetracker.core.model.StatsPeriod
import com.expensetracker.core.model.Transaction
import com.expensetracker.core.model.TransactionPage
import com.expensetracker.core.model.TransactionType
import com.expensetracker.core.model.UserSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @BeforeEach
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @AfterEach
    fun teardown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `default second view tab order and analytics defaults match requirements`() {
        assertEquals(
            listOf(DetailsTab.TRANSACTIONS, DetailsTab.ADD_INCOME, DetailsTab.ANALYTICS, DetailsTab.SETTINGS),
            DetailsTab.entries
        )
        val vm = MainViewModel(FakeExpenseRepository(), FakeConfigStore(), autoLoadOnStart = false)
        assertEquals(DetailsTab.TRANSACTIONS, vm.uiState.value.selectedDetailsTab)
        assertEquals(StatsPeriod.MONTHLY, vm.uiState.value.analyticsPeriod)
        assertEquals(AnalyticsViewMode.EXPENSE, vm.uiState.value.analyticsViewMode)
    }

    @Test
    fun `submitExpense adds expense without tag and clears form`() = runTest {
        val repo = FakeExpenseRepository()
        val store = FakeConfigStore()
        val vm = MainViewModel(repo, store, autoLoadOnStart = false)

        vm.onExpenseAmountChanged("18.75")
        vm.submitExpense()
        advanceUntilIdle()

        val state = vm.uiState.value
        assertEquals("", state.expenseAmountInput)
        assertEquals("", state.expenseTagInput)
        assertNull(state.expenseError)
        assertEquals(1, state.transactions.size)
        assertEquals(TransactionType.EXPENSE, state.transactions.first().type)
        assertNull(state.transactions.first().tagOrSource)
        assertEquals(BigDecimal("18.75"), state.analytics.totalExpenses)
    }

    @Test
    fun `new expense tags are saved to repository and suggested while typing`() = runTest {
        val repo = FakeExpenseRepository()
        val store = FakeConfigStore()
        val vm = MainViewModel(repo, store, autoLoadOnStart = false)

        vm.onExpenseAmountChanged("120")
        vm.onExpenseTagChanged("Metro")
        vm.submitExpense()
        advanceUntilIdle()

        assertTrue(vm.uiState.value.availableTags.contains("Metro"))
        assertEquals(emptyList<String>(), vm.uiState.value.tagSuggestions)

        vm.onExpenseTagChanged("me")
        assertEquals(listOf("Metro"), vm.uiState.value.tagSuggestions)
    }

    @Test
    fun `filterDecimalInput prepends zero when leading decimal is typed`() {
        assertEquals("0.", MainViewModel.filterDecimalInput("."))
        assertEquals("0.5", MainViewModel.filterDecimalInput(".5"))
        assertEquals("12.34", MainViewModel.filterDecimalInput("12.3.4"))
    }

    @Test
    fun `pagination loads pages incrementally from repository`() = runTest {
        val repo = FakeExpenseRepository()
        val store = FakeConfigStore()
        val vm = MainViewModel(repo, store, autoLoadOnStart = false, pageSize = 2)

        repeat(5) { idx ->
            repo.addExpense(BigDecimal("${idx + 1}0.00"), "Tag$idx")
        }

        vm.loadFirstTransactionsPage()
        advanceUntilIdle()

        assertEquals(2, vm.uiState.value.transactions.size)
        assertTrue(vm.uiState.value.hasMoreTransactions)
        assertEquals(5, vm.uiState.value.totalTransactionCount)

        vm.loadNextTransactionsPage()
        advanceUntilIdle()
        assertEquals(4, vm.uiState.value.transactions.size)
        assertTrue(vm.uiState.value.hasMoreTransactions)

        vm.loadNextTransactionsPage()
        advanceUntilIdle()
        assertEquals(5, vm.uiState.value.transactions.size)
        assertFalse(vm.uiState.value.hasMoreTransactions)
    }

    @Test
    fun `analytics supports expense and income views across periods`() = runTest {
        val repo = FakeExpenseRepository()
        val store = FakeConfigStore()
        val vm = MainViewModel(repo, store, autoLoadOnStart = false)

        vm.onIncomeAmountChanged("1000")
        vm.onIncomeSourceChanged("Salary")
        vm.submitIncome()

        vm.onExpenseAmountChanged("120")
        vm.onExpenseTagChanged("Food")
        vm.submitExpense()

        vm.onExpenseAmountChanged("40")
        vm.onExpenseTagChanged("Coffee")
        vm.submitExpense()
        advanceUntilIdle()

        val state = vm.uiState.value
        assertEquals(BigDecimal("1000.00"), state.analytics.totalIncome)
        assertEquals(BigDecimal("160.00"), state.analytics.totalExpenses)
        assertEquals(BigDecimal("840.00"), state.analytics.netBalance)
        assertEquals("Food", state.analytics.topSpendingCategory?.label)
        assertEquals("Salary", state.analytics.topIncomeSource?.label)

        vm.selectAnalyticsViewMode(AnalyticsViewMode.INCOME)
        assertEquals(AnalyticsViewMode.INCOME, vm.uiState.value.analyticsViewMode)

        vm.selectAnalyticsPeriod(StatsPeriod.WEEKLY)
        advanceUntilIdle()
        assertEquals(StatsPeriod.WEEKLY, vm.uiState.value.analyticsPeriod)
    }

    @Test
    fun `saveUserProfile updates display name and local cache`() = runTest {
        val repo = FakeExpenseRepository()
        val store = FakeConfigStore()
        val vm = MainViewModel(repo, store, autoLoadOnStart = false)

        vm.selectDetailsTab(DetailsTab.SETTINGS)
        vm.onNameDraftChanged("Nadeem")
        vm.onCurrencyDraftChanged("₹")
        vm.saveUserProfile()
        advanceUntilIdle()

        assertEquals("Nadeem", vm.uiState.value.userSettings.userName)
        assertEquals("₹", store.loadCachedUserSettings().currencySymbol)
    }

    @Test
    fun `transaction filter queries repository by type`() = runTest {
        val repo = FakeExpenseRepository()
        val store = FakeConfigStore()
        val vm = MainViewModel(repo, store, autoLoadOnStart = false)
        vm.refreshFromDatabase()

        vm.onIncomeAmountChanged("500")
        vm.onIncomeSourceChanged("Freelance")
        vm.submitIncome()

        vm.onExpenseAmountChanged("25")
        vm.onExpenseTagChanged("Lunch")
        vm.submitExpense()
        advanceUntilIdle()

        vm.onTransactionFilterSelected(TransactionFilter.EXPENSE)
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.transactions.size)
        assertEquals("Lunch", vm.uiState.value.transactions.first().tagOrSource)

        vm.onTransactionFilterSelected(TransactionFilter.INCOME)
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.transactions.size)
        assertEquals("Freelance", vm.uiState.value.transactions.first().tagOrSource)
        assertTrue(vm.uiState.value.databaseInfo.isReady)
    }

    private class FakeConfigStore : LocalConfigStore {
        private var settings = UserSettings()
        override fun loadCachedUserSettings() = settings
        override fun saveCachedUserSettings(settings: UserSettings) {
            this.settings = settings
        }
    }

    private class FakeExpenseRepository : ExpenseRepository {
        private var nextId = 1L
        private val items = mutableListOf<Transaction>()
        private val tags = mutableListOf<String>()
        private var settings = UserSettings()

        override suspend fun initialize() = Result.success(
            LocalDatabaseInfo(
                fileName = "expense_tracker.db",
                filePath = "/data/user/0/com.expensetracker.app/databases/expense_tracker.db",
                isReady = true
            )
        )

        override suspend fun addExpense(amount: BigDecimal, tag: String?, note: String?): Result<Transaction> {
            val cleanTag = tag?.trim()?.takeIf { it.isNotEmpty() }
            val tx = Transaction(
                id = nextId++,
                type = TransactionType.EXPENSE,
                amount = amount,
                tagOrSource = cleanTag,
                note = note,
                createdAt = Instant.now()
            )
            items.add(0, tx)
            if (cleanTag != null && tags.none { it.equals(cleanTag, ignoreCase = true) }) {
                tags.add(0, cleanTag)
            }
            return Result.success(tx)
        }

        override suspend fun addIncome(amount: BigDecimal, source: String, note: String?): Result<Transaction> {
            val tx = Transaction(
                id = nextId++,
                type = TransactionType.INCOME,
                amount = amount,
                tagOrSource = source,
                note = note,
                createdAt = Instant.now()
            )
            items.add(0, tx)
            return Result.success(tx)
        }

        override suspend fun getTransactionsPage(
            page: Int,
            pageSize: Int,
            typeFilter: TransactionType?,
            searchQuery: String?
        ): Result<TransactionPage> {
            val query = searchQuery?.trim()?.lowercase().orEmpty()
            val filtered = items.filter { tx ->
                val matchesType = typeFilter == null || tx.type == typeFilter
                val matchesQuery = query.isEmpty() ||
                    (tx.tagOrSource?.lowercase()?.contains(query) == true) ||
                    tx.amount.toPlainString().contains(query)
                matchesType && matchesQuery
            }
            val start = (page * pageSize).coerceAtMost(filtered.size)
            val end = (start + pageSize).coerceAtMost(filtered.size)
            return Result.success(
                TransactionPage(
                    items = filtered.subList(start, end),
                    page = page,
                    pageSize = pageSize,
                    hasMore = end < filtered.size,
                    totalCount = filtered.size
                )
            )
        }

        override suspend fun getTransactionsInRange(
            startInclusive: Instant,
            endExclusive: Instant,
            pageSize: Int
        ): Result<List<Transaction>> {
            return Result.success(
                items.filter { !it.createdAt.isBefore(startInclusive) && it.createdAt.isBefore(endExclusive) }
            )
        }

        override suspend fun getAllTags() = Result.success(tags.toList())

        override suspend fun deleteTransaction(id: Long): Result<Unit> {
            items.removeAll { it.id == id }
            return Result.success(Unit)
        }

        override suspend fun getUserSettings() = Result.success(settings)

        override suspend fun saveUserSettings(settings: UserSettings): Result<UserSettings> {
            this.settings = settings
            return Result.success(settings)
        }
    }
}
