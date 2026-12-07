package com.expensetracker.app

import com.expensetracker.app.data.LocalConfigStore
import com.expensetracker.app.ui.state.AnalyticsViewMode
import com.expensetracker.app.ui.state.DetailsTab
import com.expensetracker.app.ui.state.MainViewModel
import com.expensetracker.app.ui.state.SettingsSubPage
import com.expensetracker.app.ui.state.TransactionFilter
import com.expensetracker.core.analytics.BudgetAlertEvaluator
import com.expensetracker.core.data.ExpenseRepository
import com.expensetracker.core.model.Budget
import com.expensetracker.core.model.BudgetAlert
import com.expensetracker.core.model.Category
import com.expensetracker.core.model.DateFilterPreset
import com.expensetracker.core.model.LocalDatabaseInfo
import com.expensetracker.core.model.StatsPeriod
import com.expensetracker.core.model.Transaction
import com.expensetracker.core.model.TransactionPage
import com.expensetracker.core.model.TransactionType
import com.expensetracker.core.model.UserSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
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
import java.time.LocalDate
import java.time.ZoneOffset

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
    fun `default second view tab order, settings menu, and analytics defaults match requirements`() {
        assertEquals(
            listOf(DetailsTab.TRANSACTIONS, DetailsTab.ADD_INCOME, DetailsTab.ANALYTICS, DetailsTab.SETTINGS),
            DetailsTab.entries
        )
        val vm = MainViewModel(FakeExpenseRepository(), FakeConfigStore(), autoLoadOnStart = false)
        assertEquals(DetailsTab.TRANSACTIONS, vm.uiState.value.selectedDetailsTab)
        assertEquals(SettingsSubPage.MENU, vm.uiState.value.settingsSubPage)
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
    fun `category management separates expense and income categories and powers autocomplete`() = runTest {
        val repo = FakeExpenseRepository()
        val store = FakeConfigStore()
        val vm = MainViewModel(repo, store, autoLoadOnStart = false)

        vm.addCategory("Groceries", TransactionType.EXPENSE)
        vm.addCategory("Salary", TransactionType.INCOME)
        advanceUntilIdle()

        assertEquals(listOf("Groceries"), vm.uiState.value.expenseCategories.map { it.name })
        assertEquals(listOf("Salary"), vm.uiState.value.incomeCategories.map { it.name })

        vm.onExpenseTagChanged("gro")
        assertEquals(listOf("Groceries"), vm.uiState.value.tagSuggestions)

        vm.onIncomeSourceChanged("sal")
        assertEquals(listOf("Salary"), vm.uiState.value.incomeSourceSuggestions)

        // Edit and delete category
        val groceryId = vm.uiState.value.expenseCategories.first().id
        vm.updateCategory(groceryId, "Supermarket")
        advanceUntilIdle()
        assertEquals(listOf("Supermarket"), vm.uiState.value.expenseCategories.map { it.name })

        vm.deleteCategory(groceryId)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.expenseCategories.isEmpty())
    }

    @Test
    fun `budget management emits alerts and hides category alerts when overall budget is crossed`() = runTest {
        val repo = FakeExpenseRepository()
        val store = FakeConfigStore()
        val vm = MainViewModel(repo, store, autoLoadOnStart = false)

        val emittedAlerts = mutableListOf<List<BudgetAlert>>()
        val collectorJob = launch {
            vm.budgetAlerts.collect { emittedAlerts.add(it) }
        }

        vm.saveMonthlyBudget(null, "500")
        vm.saveMonthlyBudget("Food", "200")
        advanceUntilIdle()

        // Cross Food 50% (100/200) while Overall is 20% (100/500)
        vm.onExpenseAmountChanged("100")
        vm.onExpenseTagChanged("Food")
        vm.submitExpense()
        advanceUntilIdle()

        assertEquals(1, emittedAlerts.size)
        assertFalse(emittedAlerts[0].first().isOverall)
        assertEquals(50, emittedAlerts[0].first().thresholdPercent)

        // Add 500 Food -> crosses Overall 600/500 (120%) AND Food 600/200 (300%); only Overall warning must emit
        vm.onExpenseAmountChanged("500")
        vm.onExpenseTagChanged("Food")
        vm.submitExpense()
        advanceUntilIdle()

        assertEquals(2, emittedAlerts.size)
        assertEquals(1, emittedAlerts[1].size)
        assertTrue(emittedAlerts[1].first().isOverall)
        assertTrue(emittedAlerts[1].first().isExceeded)

        collectorJob.cancel()
    }

    @Test
    fun `history date filters filter transactions by custom date range`() = runTest {
        val repo = FakeExpenseRepository()
        val store = FakeConfigStore()
        repo.insertDatedExpense(BigDecimal("10.00"), "Old", LocalDate.of(2026, 11, 10))
        repo.insertDatedExpense(BigDecimal("20.00"), "Target", LocalDate.of(2026, 12, 2))

        val vm = MainViewModel(repo, store, autoLoadOnStart = false)
        vm.loadFirstTransactionsPage()
        advanceUntilIdle()
        assertEquals(2, vm.uiState.value.transactions.size)

        vm.onCustomDateRangeSelected(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 3))
        advanceUntilIdle()
        assertEquals(DateFilterPreset.CUSTOM, vm.uiState.value.dateFilterPreset)
        assertEquals(1, vm.uiState.value.transactions.size)
        assertEquals("Target", vm.uiState.value.transactions.first().tagOrSource)
    }

    @Test
    fun `saveUserProfile saves name, phone number, currency, and profile image`() = runTest {
        val repo = FakeExpenseRepository()
        val store = FakeConfigStore()
        val vm = MainViewModel(repo, store, autoLoadOnStart = false)

        vm.selectDetailsTab(DetailsTab.SETTINGS)
        vm.openSettingsSubPage(SettingsSubPage.PROFILE)
        vm.onProfileImageUpdated("/tmp/profile_avatar_123.jpg")
        advanceUntilIdle()
        assertEquals("/tmp/profile_avatar_123.jpg", vm.uiState.value.profileImageDraft)
        assertEquals("/tmp/profile_avatar_123.jpg", store.loadCachedUserSettings().profileImagePath)

        vm.onNameDraftChanged("Nadeem")
        vm.onPhoneDraftChanged("+91 9876543210")
        vm.onCurrencyDraftChanged("₹")
        vm.saveUserProfile()
        advanceUntilIdle()

        assertEquals("Nadeem", vm.uiState.value.userSettings.userName)
        assertEquals("+91 9876543210", vm.uiState.value.userSettings.phoneNumber)
        assertEquals("/tmp/profile_avatar_123.jpg", vm.uiState.value.userSettings.profileImagePath)
        assertEquals("₹", store.loadCachedUserSettings().currencySymbol)
        assertEquals("+91 9876543210", store.loadCachedUserSettings().phoneNumber)
        assertEquals("/tmp/profile_avatar_123.jpg", store.loadCachedUserSettings().profileImagePath)
    }

    @Test
    fun `openBudgetManagement navigates directly from analytics to budget settings`() = runTest {
        val repo = FakeExpenseRepository()
        val store = FakeConfigStore()
        val vm = MainViewModel(repo, store, autoLoadOnStart = false)

        vm.selectDetailsTab(DetailsTab.ANALYTICS)
        vm.openBudgetManagement()
        advanceUntilIdle()

        assertEquals(DetailsTab.SETTINGS, vm.uiState.value.selectedDetailsTab)
        assertEquals(SettingsSubPage.BUDGETS, vm.uiState.value.settingsSubPage)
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
        private var nextCategoryId = 1L
        private var nextBudgetId = 1L
        private val items = mutableListOf<Transaction>()
        private val categories = mutableListOf<Category>()
        private val budgets = mutableListOf<Budget>()
        private val notifiedByMonth = mutableMapOf<String, MutableSet<String>>()
        private var settings = UserSettings()

        fun insertDatedExpense(amount: BigDecimal, tag: String, date: LocalDate) {
            items.add(
                0,
                Transaction(
                    id = nextId++,
                    type = TransactionType.EXPENSE,
                    amount = amount,
                    tagOrSource = tag,
                    createdAt = date.atTime(12, 0).toInstant(ZoneOffset.UTC)
                )
            )
        }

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
            if (cleanTag != null && categories.none { it.type == TransactionType.EXPENSE && it.name.equals(cleanTag, ignoreCase = true) }) {
                categories.add(Category(nextCategoryId++, cleanTag, TransactionType.EXPENSE))
            }
            return Result.success(tx)
        }

        override suspend fun addIncome(amount: BigDecimal, source: String, note: String?): Result<Transaction> {
            val clean = source.trim()
            val tx = Transaction(
                id = nextId++,
                type = TransactionType.INCOME,
                amount = amount,
                tagOrSource = clean,
                note = note,
                createdAt = Instant.now()
            )
            items.add(0, tx)
            if (categories.none { it.type == TransactionType.INCOME && it.name.equals(clean, ignoreCase = true) }) {
                categories.add(Category(nextCategoryId++, clean, TransactionType.INCOME))
            }
            return Result.success(tx)
        }

        override suspend fun getTransactionsPage(
            page: Int,
            pageSize: Int,
            typeFilter: TransactionType?,
            searchQuery: String?,
            startInclusive: Instant?,
            endExclusive: Instant?
        ): Result<TransactionPage> {
            val query = searchQuery?.trim()?.lowercase().orEmpty()
            val filtered = items.filter { tx ->
                val matchesType = typeFilter == null || tx.type == typeFilter
                val matchesStart = startInclusive == null || !tx.createdAt.isBefore(startInclusive)
                val matchesEnd = endExclusive == null || tx.createdAt.isBefore(endExclusive)
                val matchesQuery = query.isEmpty() ||
                    (tx.tagOrSource?.lowercase()?.contains(query) == true) ||
                    (tx.note?.lowercase()?.contains(query) == true) ||
                    tx.amount.toPlainString().contains(query)
                matchesType && matchesStart && matchesEnd && matchesQuery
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

        override suspend fun deleteTransaction(id: Long): Result<Unit> {
            items.removeAll { it.id == id }
            return Result.success(Unit)
        }

        override suspend fun getCategories(type: TransactionType?): Result<List<Category>> {
            val list = if (type == null) categories.toList() else categories.filter { it.type == type }
            return Result.success(list)
        }

        override suspend fun addCategory(name: String, type: TransactionType): Result<Category> {
            val cat = Category(nextCategoryId++, name.trim(), type)
            categories.add(cat)
            return Result.success(cat)
        }

        override suspend fun updateCategory(id: Long, newName: String): Result<Category> {
            val idx = categories.indexOfFirst { it.id == id }
            val updated = categories[idx].copy(name = newName.trim())
            categories[idx] = updated
            return Result.success(updated)
        }

        override suspend fun deleteCategory(id: Long): Result<Unit> {
            categories.removeAll { it.id == id }
            return Result.success(Unit)
        }

        override suspend fun getBudgets(): Result<List<Budget>> = Result.success(budgets.toList())

        override suspend fun upsertBudget(categoryName: String?, monthlyLimit: BigDecimal): Result<Budget> {
            val key = BudgetAlertEvaluator.budgetKey(categoryName)
            budgets.removeAll { BudgetAlertEvaluator.budgetKey(it.categoryName) == key }
            val budget = Budget(nextBudgetId++, categoryName, monthlyLimit)
            budgets.add(budget)
            return Result.success(budget)
        }

        override suspend fun deleteBudget(id: Long): Result<Unit> {
            budgets.removeAll { it.id == id }
            return Result.success(Unit)
        }

        override suspend fun getNotifiedThresholds(monthKey: String): Result<Set<String>> {
            return Result.success(notifiedByMonth[monthKey]?.toSet() ?: emptySet())
        }

        override suspend fun markThresholdsNotified(monthKey: String, keys: List<String>): Result<Unit> {
            notifiedByMonth.getOrPut(monthKey) { mutableSetOf() }.addAll(keys)
            return Result.success(Unit)
        }

        override suspend fun getUserSettings() = Result.success(settings)

        override suspend fun saveUserSettings(settings: UserSettings): Result<UserSettings> {
            this.settings = settings
            return Result.success(settings)
        }
    }
}
