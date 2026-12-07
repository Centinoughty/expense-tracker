package com.expensetracker.app

import com.expensetracker.app.data.LocalConfigStore
import com.expensetracker.app.ui.state.AnalyticsViewMode
import com.expensetracker.app.ui.state.DetailsTab
import com.expensetracker.app.ui.state.MainViewModel
import com.expensetracker.app.ui.state.ProfileSubPage
import com.expensetracker.app.ui.state.TransactionFilter
import com.expensetracker.core.analytics.BudgetAlertEvaluator
import com.expensetracker.core.analytics.RecurringScheduleEvaluator
import com.expensetracker.core.data.ExpenseRepository
import com.expensetracker.core.model.Account
import com.expensetracker.core.model.Budget
import com.expensetracker.core.model.BudgetAlert
import com.expensetracker.core.model.Category
import com.expensetracker.core.model.DateFilterPreset
import com.expensetracker.core.model.LocalDatabaseInfo
import com.expensetracker.core.model.RecurrenceInterval
import com.expensetracker.core.model.RecurringProcessResult
import com.expensetracker.core.model.RecurringTransaction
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
import java.time.ZoneId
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
    fun `default second view tab order, profile sub-pages, and analytics defaults match requirements`() {
        assertEquals(
            listOf(DetailsTab.MONEY, DetailsTab.ANALYTICS, DetailsTab.PROFILE),
            DetailsTab.entries
        )
        val vm = MainViewModel(FakeExpenseRepository(), FakeConfigStore(), autoLoadOnStart = false)
        assertEquals(DetailsTab.MONEY, vm.uiState.value.selectedDetailsTab)
        assertEquals(ProfileSubPage.MENU, vm.uiState.value.profileSubPage)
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

        // Cross Food 80% (160/200) while Overall is 32% (160/500)
        vm.onExpenseAmountChanged("160")
        vm.onExpenseTagChanged("Food")
        vm.submitExpense()
        advanceUntilIdle()

        assertEquals(1, emittedAlerts.size)
        assertFalse(emittedAlerts[0].first().isOverall)
        assertEquals(80, emittedAlerts[0].first().thresholdPercent)

        // Add 440 Food -> crosses Overall 600/500 (120%) AND Food 600/200 (300%); only Overall warning must emit
        vm.onExpenseAmountChanged("440")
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

        vm.selectDetailsTab(DetailsTab.PROFILE)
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

        assertEquals(DetailsTab.PROFILE, vm.uiState.value.selectedDetailsTab)
        assertEquals(ProfileSubPage.BUDGETS, vm.uiState.value.profileSubPage)
    }

    @Test
    fun `recurring transaction creates due entry and emits day-before reminder`() = runTest {
        val repo = FakeExpenseRepository()
        val store = FakeConfigStore()
        val vm = MainViewModel(repo, store, autoLoadOnStart = false)

        val reminders = mutableListOf<List<RecurringTransaction>>()
        val job = launch {
            vm.recurringReminders.collect { reminders.add(it) }
        }

        val today = LocalDate.of(2026, 12, 7)

        // Rule starting today runs immediately on today's date
        vm.addRecurringTransaction(
            title = "Rent",
            type = TransactionType.EXPENSE,
            rawAmount = "1200",
            interval = RecurrenceInterval.MONTHLY,
            intervalCount = 1,
            startDate = today,
            today = today
        )
        advanceUntilIdle()

        assertEquals(1, vm.uiState.value.transactions.size)
        assertEquals("Rent", vm.uiState.value.transactions.first().tagOrSource)
        assertEquals(LocalDate.of(2027, 1, 7), vm.uiState.value.recurringTransactions.first().nextDueDate)

        // Rule starting tomorrow triggers day-before reminder today
        vm.addRecurringTransaction(
            title = "Salary",
            type = TransactionType.INCOME,
            rawAmount = "5000",
            interval = RecurrenceInterval.MONTHLY,
            intervalCount = 1,
            startDate = today.plusDays(1),
            today = today
        )
        advanceUntilIdle()

        assertEquals(1, reminders.size)
        assertEquals("Salary", reminders.first().first().title)
        job.cancel()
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

    @Test
    fun `multiple wallets, default profile, transfers, and balances stay accurate`() = runTest {
        val repo = FakeExpenseRepository()
        val store = FakeConfigStore()
        val vm = MainViewModel(repo, store, autoLoadOnStart = false)
        vm.refreshFromDatabase()
        advanceUntilIdle()

        // Add second wallet
        vm.addAccount("Savings Bank", "SB")
        advanceUntilIdle()
        assertEquals(2, vm.uiState.value.accounts.size)
        val mainWallet = vm.uiState.value.accounts[0]
        val savingsWallet = vm.uiState.value.accounts[1]
        assertEquals(1, mainWallet.serialNumber)
        assertEquals(2, savingsWallet.serialNumber)

        // Add money to Main (#1)
        vm.onIncomeAmountChanged("1000")
        vm.onIncomeSourceChanged("Salary")
        vm.submitIncome(accountId = mainWallet.id)
        advanceUntilIdle()

        // Transfer 400 from Main (#1) to Savings (#2)
        vm.transferBetweenWallets(mainWallet.id, savingsWallet.id, "400", "Save")
        advanceUntilIdle()

        // Set Savings (#2) as default profile and submit Quick Expense 50
        vm.setDefaultAccount(savingsWallet.id)
        advanceUntilIdle()
        assertEquals(savingsWallet.id, vm.uiState.value.activeAccount.id)

        vm.onExpenseAmountChanged("50")
        vm.onExpenseTagChanged("Coffee")
        vm.submitExpense()
        advanceUntilIdle()

        // Check balances: Main = 1000 - 400 = 600, Savings = 400 - 50 = 350
        val updatedMain = vm.uiState.value.accounts.first { it.id == mainWallet.id }
        val updatedSavings = vm.uiState.value.accounts.first { it.id == savingsWallet.id }
        assertEquals(BigDecimal("600.00"), updatedMain.balance)
        assertEquals(BigDecimal("350.00"), updatedSavings.balance)

        // Check Analytics isolates Transfers from Expense & Income
        assertEquals(BigDecimal("1000.00"), vm.uiState.value.analytics.totalIncome)
        assertEquals(BigDecimal("50.00"), vm.uiState.value.analytics.totalExpenses)
        assertEquals(BigDecimal("400.00"), vm.uiState.value.analytics.totalTransfers)
        assertEquals(1, vm.uiState.value.analytics.transferCount)
        assertEquals("MN → SB", vm.uiState.value.analytics.topTransferRoute?.label)

        // Filter History by TRANSFER
        vm.onTransactionFilterSelected(TransactionFilter.TRANSFER)
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.transactions.size)
        assertEquals(1, vm.uiState.value.transactions.first().accountSerialNumber)
        assertEquals(2, vm.uiState.value.transactions.first().targetAccountSerialNumber)
    }

    @Test
    fun `security pin lock, biometric flag, and delete all app data work end-to-end`() = runTest {
        val repo = FakeExpenseRepository()
        val store = FakeConfigStore()
        val vm = MainViewModel(repo, store, autoLoadOnStart = false)

        vm.setSecurityPin("1234")
        assertTrue(vm.uiState.value.isPinEnabled)
        assertTrue(store.verifyPin("1234"))

        // Re-create VM as if app restarted -> starts locked
        val lockedVm = MainViewModel(repo, store, autoLoadOnStart = false)
        assertTrue(lockedVm.uiState.value.isAppLocked)

        lockedVm.unlockWithPin("0000")
        assertTrue(lockedVm.uiState.value.isAppLocked)
        assertEquals("Incorrect PIN", lockedVm.uiState.value.lockError)

        lockedVm.unlockWithPin("1234")
        assertFalse(lockedVm.uiState.value.isAppLocked)
        assertNull(lockedVm.uiState.value.lockError)

        // Add data, then delete all app data
        lockedVm.onExpenseAmountChanged("25")
        lockedVm.submitExpense()
        advanceUntilIdle()

        lockedVm.deleteAllAppData()
        advanceUntilIdle()

        assertFalse(lockedVm.uiState.value.isPinEnabled)
        assertFalse(lockedVm.uiState.value.isBiometricEnabled)
        assertTrue(lockedVm.uiState.value.transactions.isEmpty())
        assertEquals(1, lockedVm.uiState.value.accounts.size)
    }

    @Test
    fun `home quick account swipe, dropdown selection, reordering, and 10 minute inactivity lock work cleanly`() = runTest {
        val repo = FakeExpenseRepository()
        val store = FakeConfigStore()
        val vm = MainViewModel(repo, store, autoLoadOnStart = false)
        vm.refreshFromDatabase()
        advanceUntilIdle()

        vm.addAccount("Cash", "CSH")
        vm.addAccount("Bank", "BNK")
        advanceUntilIdle()

        val initialAccs = vm.uiState.value.accounts
        assertEquals(listOf("Main", "Cash", "Bank"), initialAccs.map { it.name })
        assertEquals("Main", vm.uiState.value.activeAccount.name)

        // Swipe right-to-left (+1) and left-to-right (-1)
        vm.cycleQuickAccount(1)
        assertEquals("Cash", vm.uiState.value.activeAccount.name)
        vm.cycleQuickAccount(1)
        assertEquals("Bank", vm.uiState.value.activeAccount.name)
        vm.cycleQuickAccount(-1)
        assertEquals("Cash", vm.uiState.value.activeAccount.name)

        // Dropdown select directly
        vm.selectQuickAccount(initialAccs[2].id)
        assertEquals("Bank", vm.uiState.value.activeAccount.name)

        // Adding money without specifying a category works seamlessly
        vm.onIncomeAmountChanged("250")
        vm.submitIncome(accountId = initialAccs[2].id)
        advanceUntilIdle()
        assertEquals(BigDecimal("250.00"), vm.uiState.value.accounts.first { it.id == initialAccs[2].id }.balance)
        assertNull(vm.uiState.value.transactions.first().tagOrSource)

        // Reorder Bank up above Cash -> [Main, Bank, Cash] with serial numbers 1, 2, 3
        vm.moveAccount(initialAccs[2].id, -1)
        advanceUntilIdle()
        assertEquals(listOf("Main", "Bank", "Cash"), vm.uiState.value.accounts.map { it.name })
        assertEquals(listOf(1, 2, 3), vm.uiState.value.accounts.map { it.serialNumber })

        // Switch to Details view + enable PIN, verify < 10 min keeps session open and >= 10 min locks + returns home
        vm.setSecurityPin("1234")
        vm.setShowDetailsView(true)
        assertTrue(vm.uiState.value.showDetailsView)

        val t0 = 1_000_000L
        vm.recordUserActivity(t0)
        vm.checkInactivityAndLock(t0 + MainViewModel.INACTIVITY_TIMEOUT_MS - 1_000L)
        assertFalse(vm.uiState.value.isAppLocked)
        assertTrue(vm.uiState.value.showDetailsView)

        vm.checkInactivityAndLock(t0 + MainViewModel.INACTIVITY_TIMEOUT_MS)
        assertTrue(vm.uiState.value.isAppLocked)
        assertFalse(vm.uiState.value.showDetailsView)
        assertNull(vm.uiState.value.selectedQuickAccountId)
    }

    private class FakeConfigStore : LocalConfigStore {
        private var settings = UserSettings()
        private var pin: String? = null
        private var biometricEnabled = false
        private var lastActiveMs = 0L

        override fun loadCachedUserSettings() = settings
        override fun saveCachedUserSettings(settings: UserSettings) {
            this.settings = settings
        }
        override fun isPinSet() = pin != null
        override fun setPin(pin: String) {
            this.pin = pin
        }
        override fun verifyPin(pin: String) = this.pin == pin
        override fun clearPin() {
            this.pin = null
        }
        override fun isBiometricEnabled() = biometricEnabled
        override fun setBiometricEnabled(enabled: Boolean) {
            biometricEnabled = enabled
        }
        override fun getLastActiveTimestampMs() = lastActiveMs
        override fun setLastActiveTimestampMs(timestampMs: Long) {
            lastActiveMs = timestampMs
        }
        override fun clearAllPreferences() {
            settings = UserSettings()
            pin = null
            biometricEnabled = false
            lastActiveMs = 0L
        }
    }

    private class FakeExpenseRepository : ExpenseRepository {
        private var nextId = 1L
        private var nextCategoryId = 1L
        private var nextBudgetId = 1L
        private var nextRecurringId = 1L
        private var nextAccountId = 2L
        private var nextAccountSerial = 2
        private val items = mutableListOf<Transaction>()
        private val categories = mutableListOf<Category>()
        private val budgets = mutableListOf<Budget>()
        private val recurringRules = mutableListOf<RecurringTransaction>()
        private val accounts = mutableListOf(
            Account(id = 1L, serialNumber = 1, name = "Main", shortName = "MN", isDefault = true)
        )
        private val notifiedByMonth = mutableMapOf<String, MutableSet<String>>()
        private var settings = UserSettings()

        fun insertDatedExpense(amount: BigDecimal, tag: String, date: LocalDate) {
            val acc = accounts.first()
            items.add(
                0,
                Transaction(
                    id = nextId++,
                    type = TransactionType.EXPENSE,
                    amount = amount,
                    tagOrSource = tag,
                    accountId = acc.id,
                    accountSerialNumber = acc.serialNumber,
                    accountName = acc.name,
                    accountShortName = acc.shortName,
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

        override suspend fun addExpense(
            amount: BigDecimal,
            tag: String?,
            note: String?,
            accountId: Long,
            createdAt: Instant
        ): Result<Transaction> {
            val cleanTag = tag?.trim()?.takeIf { it.isNotEmpty() }
            val acc = accounts.firstOrNull { it.id == accountId } ?: accounts.first()
            val tx = Transaction(
                id = nextId++,
                type = TransactionType.EXPENSE,
                amount = amount,
                tagOrSource = cleanTag,
                note = note,
                accountId = acc.id,
                accountSerialNumber = acc.serialNumber,
                accountName = acc.name,
                accountShortName = acc.shortName,
                createdAt = createdAt
            )
            items.add(0, tx)
            if (cleanTag != null && categories.none { it.type == TransactionType.EXPENSE && it.name.equals(cleanTag, ignoreCase = true) }) {
                categories.add(Category(nextCategoryId++, cleanTag, TransactionType.EXPENSE))
            }
            return Result.success(tx)
        }

        override suspend fun addIncome(
            amount: BigDecimal,
            source: String?,
            note: String?,
            accountId: Long,
            createdAt: Instant
        ): Result<Transaction> {
            val clean = source?.trim()?.takeIf { it.isNotEmpty() }
            val acc = accounts.firstOrNull { it.id == accountId } ?: accounts.first()
            val tx = Transaction(
                id = nextId++,
                type = TransactionType.INCOME,
                amount = amount,
                tagOrSource = clean,
                note = note,
                accountId = acc.id,
                accountSerialNumber = acc.serialNumber,
                accountName = acc.name,
                accountShortName = acc.shortName,
                createdAt = createdAt
            )
            items.add(0, tx)
            if (clean != null && categories.none { it.type == TransactionType.INCOME && it.name.equals(clean, ignoreCase = true) }) {
                categories.add(Category(nextCategoryId++, clean, TransactionType.INCOME))
            }
            return Result.success(tx)
        }

        override suspend fun addTransfer(
            fromAccountId: Long,
            toAccountId: Long,
            amount: BigDecimal,
            note: String?,
            createdAt: Instant
        ): Result<Transaction> {
            val fromAcc = accounts.first { it.id == fromAccountId }
            val toAcc = accounts.first { it.id == toAccountId }
            val tx = Transaction(
                id = nextId++,
                type = TransactionType.TRANSFER,
                amount = amount,
                tagOrSource = "${fromAcc.shortName} → ${toAcc.shortName}",
                note = note,
                accountId = fromAcc.id,
                accountSerialNumber = fromAcc.serialNumber,
                accountName = fromAcc.name,
                accountShortName = fromAcc.shortName,
                targetAccountId = toAcc.id,
                targetAccountSerialNumber = toAcc.serialNumber,
                targetAccountName = toAcc.name,
                targetAccountShortName = toAcc.shortName,
                createdAt = createdAt
            )
            items.add(0, tx)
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

        override suspend fun getAccounts(): Result<List<Account>> {
            val mapped = accounts.map { acc ->
                var bal = BigDecimal.ZERO
                items.forEach { tx ->
                    when (tx.type) {
                        TransactionType.INCOME -> if (tx.accountId == acc.id) bal = bal.add(tx.amount)
                        TransactionType.EXPENSE -> if (tx.accountId == acc.id) bal = bal.subtract(tx.amount)
                        TransactionType.TRANSFER -> {
                            if (tx.accountId == acc.id) bal = bal.subtract(tx.amount)
                            if (tx.targetAccountId == acc.id) bal = bal.add(tx.amount)
                        }
                    }
                }
                acc.copy(balance = bal)
            }
            return Result.success(mapped)
        }

        override suspend fun addAccount(name: String, shortName: String): Result<Account> {
            val acc = Account(
                id = nextAccountId++,
                serialNumber = nextAccountSerial++,
                name = name.trim(),
                shortName = shortName.trim().uppercase(),
                isDefault = false
            )
            accounts.add(acc)
            return Result.success(acc)
        }

        override suspend fun updateAccount(id: Long, name: String, shortName: String): Result<Account> {
            val idx = accounts.indexOfFirst { it.id == id }
            val updated = accounts[idx].copy(name = name.trim(), shortName = shortName.trim().uppercase())
            accounts[idx] = updated
            return Result.success(updated)
        }

        override suspend fun setDefaultAccount(id: Long): Result<Unit> {
            for (i in accounts.indices) {
                accounts[i] = accounts[i].copy(isDefault = accounts[i].id == id)
            }
            return Result.success(Unit)
        }

        override suspend fun reorderAccounts(orderedIds: List<Long>): Result<Unit> {
            val byId = accounts.associateBy { it.id }
            val reordered = orderedIds.mapNotNull { byId[it] } + accounts.filterNot { it.id in orderedIds }
            accounts.clear()
            reordered.forEachIndexed { idx, acc ->
                accounts.add(acc.copy(serialNumber = idx + 1))
            }
            return Result.success(Unit)
        }

        override suspend fun deleteAccount(id: Long): Result<Unit> {
            accounts.removeAll { it.id == id }
            return Result.success(Unit)
        }

        override suspend fun getRecurringTransactions(): Result<List<RecurringTransaction>> =
            Result.success(recurringRules.toList())

        override suspend fun addRecurringTransaction(
            title: String,
            type: TransactionType,
            amount: BigDecimal,
            interval: RecurrenceInterval,
            intervalCount: Int,
            startDate: LocalDate,
            accountId: Long
        ): Result<RecurringTransaction> {
            val acc = accounts.firstOrNull { it.id == accountId } ?: accounts.first()
            val rule = RecurringTransaction(
                id = nextRecurringId++,
                title = title.trim(),
                type = type,
                amount = amount,
                interval = interval,
                intervalCount = intervalCount.coerceAtLeast(1),
                nextDueDate = startDate,
                accountId = acc.id,
                accountSerialNumber = acc.serialNumber,
                accountName = acc.name,
                accountShortName = acc.shortName
            )
            recurringRules.add(rule)
            return Result.success(rule)
        }

        override suspend fun deleteRecurringTransaction(id: Long): Result<Unit> {
            recurringRules.removeAll { it.id == id }
            return Result.success(Unit)
        }

        override suspend fun processDueRecurringTransactions(
            today: LocalDate,
            zoneId: ZoneId
        ): Result<RecurringProcessResult> {
            val created = mutableListOf<Transaction>()
            val reminders = mutableListOf<RecurringTransaction>()
            for (idx in recurringRules.indices) {
                var rule = recurringRules[idx]
                val (dueDates, nextFuture) = RecurringScheduleEvaluator.collectDueDates(
                    rule.nextDueDate,
                    rule.interval,
                    rule.intervalCount,
                    today
                )
                for (d in dueDates) {
                    val instant = d.atTime(9, 0).atZone(zoneId).toInstant()
                    val tx = Transaction(
                        id = nextId++,
                        type = rule.type,
                        amount = rule.amount,
                        tagOrSource = rule.title,
                        note = "Recurring · ${rule.patternLabel}",
                        createdAt = instant
                    )
                    items.add(0, tx)
                    created.add(tx)
                }
                if (dueDates.isNotEmpty()) {
                    rule = rule.copy(nextDueDate = nextFuture)
                }
                if (RecurringScheduleEvaluator.shouldSendDayBeforeReminder(rule, today)) {
                    rule = rule.copy(lastRemindedDate = rule.nextDueDate)
                    reminders.add(rule)
                }
                recurringRules[idx] = rule
            }
            return Result.success(RecurringProcessResult(created, reminders))
        }

        override suspend fun getUserSettings() = Result.success(settings)

        override suspend fun saveUserSettings(settings: UserSettings): Result<UserSettings> {
            this.settings = settings
            return Result.success(settings)
        }

        override suspend fun deleteAllData(): Result<Unit> {
            items.clear()
            categories.clear()
            budgets.clear()
            recurringRules.clear()
            notifiedByMonth.clear()
            accounts.clear()
            accounts.add(Account(id = 1L, serialNumber = 1, name = "Main", shortName = "MN", isDefault = true))
            settings = UserSettings()
            return Result.success(Unit)
        }
    }
}
