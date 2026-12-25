package com.expensetracker.app

import com.expensetracker.app.data.LocalConfigStore
import com.expensetracker.app.ui.state.AnalyticsViewMode
import com.expensetracker.app.ui.state.AutoLockOptions
import com.expensetracker.app.ui.state.DetailsTab
import com.expensetracker.app.ui.state.MainViewModel
import com.expensetracker.app.ui.state.ProfileSubPage
import com.expensetracker.app.ui.state.TransactionFilter
import com.expensetracker.core.analytics.BudgetAlertEvaluator
import com.expensetracker.core.analytics.CreditCardScheduleEvaluator
import com.expensetracker.core.analytics.RecurringScheduleEvaluator
import com.expensetracker.core.data.ExpenseRepository
import com.expensetracker.core.model.Account
import com.expensetracker.core.model.Budget
import com.expensetracker.core.model.BudgetAlert
import com.expensetracker.core.model.Category
import com.expensetracker.core.model.CreditCardReminder
import com.expensetracker.core.model.DateFilterPreset
import com.expensetracker.core.model.DebtBorrowing
import com.expensetracker.core.model.DebtDirection
import com.expensetracker.core.model.DebtRepayment
import com.expensetracker.core.model.LocalDatabaseInfo
import com.expensetracker.core.model.RecurrenceInterval
import com.expensetracker.core.model.RecurringProcessResult
import com.expensetracker.core.model.RecurringTransaction
import com.expensetracker.core.model.StatsPeriod
import com.expensetracker.core.model.Transaction
import com.expensetracker.core.model.TransactionCursor
import com.expensetracker.core.model.TransactionPage
import com.expensetracker.core.model.TransactionType
import com.expensetracker.core.model.UserSettings
import com.expensetracker.core.validation.InputValidator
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

        vm.addCategory(" - Fast Food - ", TransactionType.EXPENSE)
        vm.addCategory("Side Hustle", TransactionType.INCOME)
        advanceUntilIdle()

        assertEquals(listOf("fast-food"), vm.uiState.value.expenseCategories.map { it.name })
        assertEquals(listOf("side-hustle"), vm.uiState.value.incomeCategories.map { it.name })

        vm.onExpenseTagChanged("Fast ")
        assertEquals("fast-", vm.uiState.value.expenseTagInput)
        assertEquals(listOf("fast-food"), vm.uiState.value.tagSuggestions)

        vm.onIncomeSourceChanged("Side ")
        assertEquals("side-", vm.uiState.value.incomeSourceInput)
        assertEquals(listOf("side-hustle"), vm.uiState.value.incomeSourceSuggestions)

        // Edit and delete category
        val groceryId = vm.uiState.value.expenseCategories.first().id
        vm.updateCategory(groceryId, "Super Market ")
        advanceUntilIdle()
        assertEquals(listOf("super-market"), vm.uiState.value.expenseCategories.map { it.name })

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
        assertEquals("lunch", vm.uiState.value.transactions.first().tagOrSource)

        vm.onTransactionFilterSelected(TransactionFilter.INCOME)
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.transactions.size)
        assertEquals("freelance", vm.uiState.value.transactions.first().tagOrSource)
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

        // Switch to Details view + enable PIN, simulate minimizing/screen-locking and verify timeout locks + returns home
        vm.setSecurityPin("1234")
        vm.setShowDetailsView(true)
        assertTrue(vm.uiState.value.showDetailsView)

        val timeoutMs = vm.uiState.value.autoLockTimeoutMs
        val t0 = 1_000_000L
        vm.onAppBackgrounded(t0)
        vm.checkInactivityAndLock(t0 + timeoutMs - 1_000L)
        assertFalse(vm.uiState.value.isAppLocked)
        assertTrue(vm.uiState.value.showDetailsView)

        vm.onAppBackgrounded(t0)
        vm.checkInactivityAndLock(t0 + timeoutMs)
        assertTrue(vm.uiState.value.isAppLocked)
        assertFalse(vm.uiState.value.showDetailsView)
        assertNull(vm.uiState.value.selectedQuickAccountId)
    }

    @Test
    fun `debt account tracks multiple borrowings, partial repayments, settlements, wallet deductions, and excludes repayments from expenses`() = runTest {
        val repo = FakeExpenseRepository()
        val store = FakeConfigStore()
        val vm = MainViewModel(repo, store, autoLoadOnStart = false)
        vm.refreshFromDatabase()
        advanceUntilIdle()

        // Debt Account is built-in & permanently active, never included in home activeRegularAccounts
        assertTrue(vm.uiState.value.debtAccount.isDebt)
        assertTrue(vm.uiState.value.debtAccount.isActive)
        assertTrue(vm.uiState.value.activeRegularAccounts.none { it.isDebt })

        // Fund wallets
        vm.addAccount("Savings Bank", "SB")
        advanceUntilIdle()
        val mainWallet = vm.uiState.value.accounts[0]
        val savingsWallet = vm.uiState.value.accounts[1]
        vm.onIncomeAmountChanged("2000")
        vm.submitIncome(accountId = mainWallet.id)
        vm.onIncomeAmountChanged("1500")
        vm.submitIncome(accountId = savingsWallet.id)
        advanceUntilIdle()

        // Add two separate borrowings from the same source "Alex", depositing into debit wallets
        val borrowDate1 = LocalDate.of(2026, 12, 1)
        val dueDate1 = LocalDate.of(2026, 12, 20)
        val borrowDate2 = LocalDate.of(2026, 12, 5)
        vm.addDebtBorrowing("Alex", "1000", borrowDate1, dueDate1, "Rent split", accountId = mainWallet.id)
        advanceUntilIdle()
        vm.addDebtBorrowing("Alex", "500", borrowDate2, null, "Dinner", accountId = savingsWallet.id)
        advanceUntilIdle()

        assertEquals(2, vm.uiState.value.debtBorrowings.size)
        assertEquals(BigDecimal("1500.00"), vm.uiState.value.debtAccount.balance)
        // Debit wallets received the borrowed funds without inflating income analytics
        assertEquals(BigDecimal("3000.00"), vm.uiState.value.accounts.first { it.id == mainWallet.id }.balance)
        assertEquals(BigDecimal("2000.00"), vm.uiState.value.accounts.first { it.id == savingsWallet.id }.balance)
        assertEquals(BigDecimal("3500.00"), vm.uiState.value.analytics.totalIncome)

        val firstBorrowing = vm.uiState.value.debtBorrowings.first { it.amount == BigDecimal("1000.00") }
        val secondBorrowing = vm.uiState.value.debtBorrowings.first { it.amount == BigDecimal("500.00") }
        assertEquals(mainWallet.id, firstBorrowing.accountId)
        assertEquals(savingsWallet.id, secondBorrowing.accountId)

        // Partial repayment of 400 from Main wallet against first borrowing
        vm.recordDebtRepayment(
            borrowingId = firstBorrowing.id,
            accountId = mainWallet.id,
            rawAmount = "400",
            repaymentDate = LocalDate.of(2026, 12, 8),
            rawNote = "First installment"
        )
        advanceUntilIdle()

        val afterPartial = vm.uiState.value.debtBorrowings.first { it.id == firstBorrowing.id }
        assertFalse(afterPartial.isSettled)
        assertEquals(BigDecimal("400.00"), afterPartial.repaidAmount)
        assertEquals(BigDecimal("600.00"), afterPartial.remainingAmount)
        assertEquals(1, afterPartial.repayments.size)
        assertEquals(BigDecimal("1100.00"), vm.uiState.value.debtAccount.balance)
        assertEquals(BigDecimal("2600.00"), vm.uiState.value.accounts.first { it.id == mainWallet.id }.balance)

        // Full settlement of remaining 600 on first borrowing from Savings Bank
        vm.recordDebtRepayment(
            borrowingId = firstBorrowing.id,
            accountId = savingsWallet.id,
            rawAmount = "600",
            repaymentDate = LocalDate.of(2026, 12, 10),
            rawNote = "Settled in full"
        )
        advanceUntilIdle()

        val afterSettle = vm.uiState.value.debtBorrowings.first { it.id == firstBorrowing.id }
        assertTrue(afterSettle.isSettled)
        assertEquals(BigDecimal("0.00"), afterSettle.remainingAmount)
        assertEquals(2, afterSettle.repayments.size)
        assertFalse(vm.uiState.value.debtBorrowings.first { it.id == secondBorrowing.id }.isSettled)
        assertEquals(BigDecimal("500.00"), vm.uiState.value.debtAccount.balance)
        assertEquals(BigDecimal("1400.00"), vm.uiState.value.accounts.first { it.id == savingsWallet.id }.balance)

        // Debt repayments MUST NOT count as ordinary expenses
        assertEquals(BigDecimal("0.00"), vm.uiState.value.analytics.totalExpenses)
        assertEquals(BigDecimal("1000.00"), vm.uiState.value.analytics.totalDebtRepayments)
        assertEquals(2, vm.uiState.value.analytics.debtRepaymentCount)
        assertEquals(2, vm.uiState.value.allDebtRepayments.size)

        // Lend money to Alex -> grouped under the same source "Alex" alongside borrowings!
        vm.addDebtBorrowing(
            rawSourceName = "Alex",
            rawAmount = "300",
            borrowDate = LocalDate.of(2026, 12, 10),
            dueDate = LocalDate.of(2026, 12, 25),
            rawNote = "Cab fare",
            direction = DebtDirection.LENT,
            accountId = mainWallet.id
        )
        advanceUntilIdle()

        assertEquals(BigDecimal("2300.00"), vm.uiState.value.accounts.first { it.id == mainWallet.id }.balance)
        assertEquals(BigDecimal("500.00"), vm.uiState.value.totalBorrowedOutstanding)
        assertEquals(BigDecimal("300.00"), vm.uiState.value.totalLentOutstanding)

        val groups = vm.uiState.value.groupedDebtEntries(vm.uiState.value.debtBorrowings)
        assertEquals(1, groups.size)
        assertEquals("Alex", groups.first().sourceName)
        assertEquals(2, groups.first().borrowedCount)
        assertEquals(1, groups.first().lentCount)

        // Receive collection from Alex into Savings Bank
        val lentEntry = vm.uiState.value.debtBorrowings.first { it.direction == DebtDirection.LENT }
        vm.recordDebtRepayment(
            borrowingId = lentEntry.id,
            accountId = savingsWallet.id,
            rawAmount = "300",
            repaymentDate = LocalDate.of(2026, 12, 10),
            rawNote = "Paid back"
        )
        advanceUntilIdle()

        assertTrue(vm.uiState.value.debtBorrowings.first { it.id == lentEntry.id }.isSettled)
        assertEquals(BigDecimal("1700.00"), vm.uiState.value.accounts.first { it.id == savingsWallet.id }.balance)
        assertEquals(BigDecimal("0.00"), vm.uiState.value.totalLentOutstanding)
        assertEquals(BigDecimal("0.00"), vm.uiState.value.analytics.totalExpenses)

        // Inline Profile Name save & Security currency save work independently
        vm.saveUserName("Nadeem")
        vm.updateCurrencySymbol("$")
        advanceUntilIdle()
        assertEquals("Nadeem", vm.uiState.value.userSettings.userName)
        assertEquals("$", vm.uiState.value.userSettings.currencySymbol)
    }

    @Test
    fun `account deactivation preserves balance and history, hides from active flows, pauses recurring, and reactivates cleanly`() = runTest {
        val repo = FakeExpenseRepository()
        val store = FakeConfigStore()
        val vm = MainViewModel(repo, store, autoLoadOnStart = false)
        vm.refreshFromDatabase()
        advanceUntilIdle()

        vm.addAccount("Travel Wallet", "TRV")
        advanceUntilIdle()
        val mainWallet = vm.uiState.value.accounts[0]
        val travelWallet = vm.uiState.value.accounts[1]

        // Fund Travel Wallet and add an expense + recurring transaction on it
        vm.onIncomeAmountChanged("800")
        vm.submitIncome(accountId = travelWallet.id)
        vm.selectQuickAccount(travelWallet.id)
        vm.onExpenseAmountChanged("125")
        vm.onExpenseTagChanged("Train")
        vm.submitExpense()
        advanceUntilIdle()

        val today = LocalDate.of(2026, 12, 10)
        vm.addRecurringTransaction(
            title = "Metro Pass",
            type = TransactionType.EXPENSE,
            rawAmount = "50",
            interval = RecurrenceInterval.MONTHLY,
            intervalCount = 1,
            startDate = today.plusDays(1),
            accountId = travelWallet.id,
            today = today
        )
        advanceUntilIdle()

        assertEquals(BigDecimal("675.00"), vm.uiState.value.accounts.first { it.id == travelWallet.id }.balance)
        assertTrue(vm.uiState.value.recurringTransactions.first().isActive)

        // Built-in Debt Account cannot be deactivated
        vm.setAccountActive(vm.uiState.value.debtAccount.id, false)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.debtAccount.isActive)
        assertTrue(vm.uiState.value.accountError != null)

        // Deactivate Travel Wallet
        vm.setAccountActive(travelWallet.id, false)
        advanceUntilIdle()

        // Balance preserved, moved to Inactive section, removed from activeRegularAccounts & quick selector
        assertTrue(vm.uiState.value.activeRegularAccounts.none { it.id == travelWallet.id })
        val inactiveTravel = vm.uiState.value.inactiveRegularAccounts.first { it.id == travelWallet.id }
        assertEquals(BigDecimal("675.00"), inactiveTravel.balance)
        assertEquals(mainWallet.id, vm.uiState.value.activeAccount.id)

        // Associated recurring transaction is paused & will NOT execute when due date arrives
        assertFalse(vm.uiState.value.recurringTransactions.first().isActive)
        vm.processDueRecurring(today = today.plusDays(1))
        advanceUntilIdle()
        assertEquals(BigDecimal("675.00"), vm.uiState.value.inactiveRegularAccounts.first { it.id == travelWallet.id }.balance)

        // Cannot deactivate last remaining active regular wallet (Main)
        vm.setAccountActive(mainWallet.id, false)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.activeRegularAccounts.any { it.id == mainWallet.id })

        // Account details still loads historical transactions for deactivated account
        vm.loadAccountDetails(inactiveTravel)
        advanceUntilIdle()
        assertEquals(2, vm.uiState.value.accountDetailsTransactions.size)

        // Reactivate Travel Wallet -> back in active list and recurring rule resumed
        vm.setAccountActive(travelWallet.id, true)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.activeRegularAccounts.any { it.id == travelWallet.id })
        assertTrue(vm.uiState.value.inactiveRegularAccounts.none { it.id == travelWallet.id })
        assertTrue(vm.uiState.value.recurringTransactions.first().isActive)
        assertEquals(BigDecimal("675.00"), vm.uiState.value.activeRegularAccounts.first { it.id == travelWallet.id }.balance)
    }

    @Test
    fun `credit card spend, limit enforcement, settlement plan, and settlement flow avoid expense double-counting`() = runTest {
        val repo = FakeExpenseRepository()
        val vm = MainViewModel(repo, FakeConfigStore(), autoLoadOnStart = false)
        vm.refreshFromDatabase()
        advanceUntilIdle()

        val mainWallet = vm.uiState.value.activeFundingAccounts.first()
        vm.onIncomeAmountChanged("1500")
        vm.onIncomeSourceChanged("salary")
        vm.submitIncome(mainWallet.id)
        advanceUntilIdle()

        // Create a credit card with Main as planned settlement account
        vm.addCreditCardAccount(
            rawName = "HDFC Millennia",
            rawShortName = "MILL",
            rawCreditLimit = "1000",
            rawBillingDay = "5",
            rawSettlementDay = "20",
            plannedSettlementAccountId = mainWallet.id
        )
        advanceUntilIdle()

        val card = vm.uiState.value.activeCreditCards.first()
        assertEquals("MILL", card.shortName)
        assertEquals(BigDecimal("1000.00"), card.creditLimit)
        assertEquals(BigDecimal("1000.00"), card.availableCredit)
        assertEquals(mainWallet.id, card.plannedSettlementAccountId)

        // Select credit card on Home and spend 600 on flights
        vm.selectQuickAccount(card.id)
        vm.onExpenseAmountChanged("600")
        vm.onExpenseTagChanged("flights")
        vm.submitExpense()
        advanceUntilIdle()

        val cardAfterSpend = vm.uiState.value.activeCreditCards.first()
        assertEquals(BigDecimal("600.00"), cardAfterSpend.balance)
        assertEquals(BigDecimal("400.00"), cardAfterSpend.availableCredit)
        assertEquals(BigDecimal("600.00"), vm.uiState.value.analytics.totalExpenses)

        // Attempt to spend above remaining available credit (400) -> fails with error
        vm.onExpenseAmountChanged("500")
        vm.onExpenseTagChanged("shopping")
        vm.submitExpense()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.expenseError?.contains("limit", ignoreCase = true) == true)
        assertEquals(BigDecimal("600.00"), vm.uiState.value.activeCreditCards.first().balance)

        // Partial settlement of 250 from Main wallet
        vm.settleCreditCard(
            cardAccountId = card.id,
            fromAccountId = mainWallet.id,
            rawAmount = "250",
            rawNote = "Partial bill"
        )
        advanceUntilIdle()

        val updatedMain = vm.uiState.value.activeFundingAccounts.first { it.id == mainWallet.id }
        val updatedCard = vm.uiState.value.activeCreditCards.first { it.id == card.id }
        assertEquals(BigDecimal("1250.00"), updatedMain.balance)
        assertEquals(BigDecimal("350.00"), updatedCard.balance)
        assertEquals(BigDecimal("650.00"), updatedCard.availableCredit)
        // Total Expenses in Analytics stays 600.00 (settlement is NOT double-counted as an expense)
        assertEquals(BigDecimal("600.00"), vm.uiState.value.analytics.totalExpenses)
        assertEquals(BigDecimal("250.00"), vm.uiState.value.analytics.totalCreditCardSettlements)
        assertEquals(1, vm.uiState.value.analytics.creditCardSettlementCount)
    }

    @Test
    fun `credit card reminders fire at 3, 2, and 1 day prior and stop once settled`() = runTest {
        val repo = FakeExpenseRepository()
        val vm = MainViewModel(repo, FakeConfigStore(), autoLoadOnStart = false)
        vm.refreshFromDatabase()
        advanceUntilIdle()

        val emitted = mutableListOf<List<CreditCardReminder>>()
        val job = launch {
            vm.creditCardReminders.collect { emitted.add(it) }
        }

        val mainWallet = vm.uiState.value.activeFundingAccounts.first()
        vm.onIncomeAmountChanged("5000")
        vm.onIncomeSourceChanged("salary")
        vm.submitIncome(mainWallet.id)
        advanceUntilIdle()

        vm.addCreditCardAccount(
            rawName = "Axis Ace",
            rawShortName = "ACE",
            rawCreditLimit = "10000",
            rawBillingDay = "5",
            rawSettlementDay = "20",
            plannedSettlementAccountId = mainWallet.id
        )
        advanceUntilIdle()
        val card = vm.uiState.value.activeCreditCards.first()

        vm.selectQuickAccount(card.id)
        vm.onExpenseAmountChanged("400")
        vm.onExpenseTagChanged("dining")
        vm.submitExpense()
        advanceUntilIdle()

        // Find next settlement date and test 3 days prior & 2 days prior
        val nextDue = CreditCardScheduleEvaluator.resolveCycleDates(5, 20, LocalDate.now()).settlementDate
        vm.processDueCreditCardReminders(today = nextDue.minusDays(3))
        advanceUntilIdle()
        assertEquals(1, emitted.size)
        assertEquals(3, emitted.first().first().daysRemaining)

        // Same day again -> deduplicated
        vm.processDueCreditCardReminders(today = nextDue.minusDays(3))
        advanceUntilIdle()
        assertEquals(1, emitted.size)

        // 2 days prior -> fires
        vm.processDueCreditCardReminders(today = nextDue.minusDays(2))
        advanceUntilIdle()
        assertEquals(2, emitted.size)
        assertEquals(2, emitted[1].first().daysRemaining)

        // Settle in full, then check 1 day prior -> no reminder
        vm.settleCreditCard(card.id, mainWallet.id, "400", "Full settlement")
        advanceUntilIdle()

        vm.processDueCreditCardReminders(today = nextDue.minusDays(1))
        advanceUntilIdle()
        assertEquals(2, emitted.size)
        job.cancel()
    }

    @Test
    fun `fingerprint unlock requires PIN to be set and disables when PIN is removed`() = runTest {
        val repo = FakeExpenseRepository()
        val vm = MainViewModel(repo, FakeConfigStore(), autoLoadOnStart = false)
        vm.refreshFromDatabase()
        advanceUntilIdle()

        assertFalse(vm.uiState.value.isPinEnabled)
        assertFalse(vm.uiState.value.isBiometricEnabled)

        // Attempt to enable fingerprint without PIN -> stays disabled
        vm.setBiometricEnabled(true)
        assertFalse(vm.uiState.value.isBiometricEnabled)

        // Set PIN, then fingerprint can be enabled
        vm.setSecurityPin("1234")
        assertTrue(vm.uiState.value.isPinEnabled)
        vm.setBiometricEnabled(true)
        assertTrue(vm.uiState.value.isBiometricEnabled)

        // Removing PIN automatically disables fingerprint unlock
        vm.removeSecurityPin()
        assertFalse(vm.uiState.value.isPinEnabled)
        assertFalse(vm.uiState.value.isBiometricEnabled)
    }

    @Test
    fun `debt borrowing rejects credit card, inactive wallet, and invalid due date, and reverses wallet balance on delete`() = runTest {
        val repo = FakeExpenseRepository()
        val vm = MainViewModel(repo, FakeConfigStore(), autoLoadOnStart = false)
        vm.refreshFromDatabase()
        advanceUntilIdle()

        vm.addAccount("Inactive Wallet", "INW")
        vm.addCreditCardAccount("HDFC", "HDFC", "10000", "5", "20", plannedSettlementAccountId = 1L)
        advanceUntilIdle()

        val mainWallet = vm.uiState.value.activeFundingAccounts.first()
        val inactiveWallet = vm.uiState.value.activeFundingAccounts.first { it.name == "Inactive Wallet" }
        val card = vm.uiState.value.activeCreditCards.first()
        vm.setAccountActive(inactiveWallet.id, false)
        advanceUntilIdle()

        val borrowDate = LocalDate.of(2026, 12, 15)

        // Reject credit card
        vm.addDebtBorrowing("Sam", "500", borrowDate, null, null, DebtDirection.BORROWED, card.id)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.debtBorrowings.isEmpty())
        assertTrue(vm.uiState.value.debtError?.contains("debit", ignoreCase = true) == true)

        // Reject inactive wallet
        vm.addDebtBorrowing("Sam", "500", borrowDate, null, null, DebtDirection.BORROWED, inactiveWallet.id)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.debtBorrowings.isEmpty())

        // Reject repayment date earlier than borrow date
        vm.addDebtBorrowing("Sam", "500", borrowDate, borrowDate.minusDays(1), null, DebtDirection.BORROWED, mainWallet.id)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.debtBorrowings.isEmpty())
        assertTrue(vm.uiState.value.debtError?.contains("before", ignoreCase = true) == true)

        // Valid borrowing into Main debit wallet
        vm.addDebtBorrowing("Sam", "750", borrowDate, borrowDate.plusDays(10), "Short loan", DebtDirection.BORROWED, mainWallet.id)
        advanceUntilIdle()
        assertEquals(BigDecimal("750.00"), vm.uiState.value.accounts.first { it.id == mainWallet.id }.balance)
        assertEquals(BigDecimal("750.00"), vm.uiState.value.debtAccount.balance)
        assertEquals(BigDecimal("0.00"), vm.uiState.value.analytics.totalIncome)

        val depositTx = vm.uiState.value.transactions.first()
        assertEquals(TransactionType.DEBT_BORROWING, depositTx.type)

        // Deleting the transaction reverses both debit wallet deposit and Debt Account balance
        vm.deleteTransaction(depositTx)
        advanceUntilIdle()
        assertEquals(BigDecimal("0.00"), vm.uiState.value.accounts.first { it.id == mainWallet.id }.balance)
        assertEquals(BigDecimal("0.00"), vm.uiState.value.debtAccount.balance)
        assertTrue(vm.uiState.value.debtBorrowings.isEmpty())
    }

    @Test
    fun `cursor pagination loads 50 entries initially and advances cleanly when new entries arrive`() = runTest {
        assertEquals(50, ExpenseRepository.DEFAULT_PAGE_SIZE)
        val repo = FakeExpenseRepository()
        val store = FakeConfigStore()
        // Seed 65 dated expenses across two days
        repeat(65) { idx ->
            val date = LocalDate.of(2026, 12, 1).plusDays((idx / 5).toLong())
            repo.insertDatedExpense(BigDecimal("10.00"), "tag-$idx", date)
        }

        val vm = MainViewModel(repo, store, autoLoadOnStart = false)
        vm.loadFirstTransactionsPage()
        advanceUntilIdle()

        assertEquals(50, vm.uiState.value.transactions.size)
        assertEquals(65, vm.uiState.value.totalTransactionCount)
        assertTrue(vm.uiState.value.hasMoreTransactions)

        // Insert a brand-new expense before loading page 2 — cursor must NOT shift or duplicate item #50
        repo.addExpense(BigDecimal("99.00"), "newest", null, 1L)
        vm.loadNextTransactionsPage()
        advanceUntilIdle()

        val loaded = vm.uiState.value.transactions
        assertEquals(65, loaded.size)
        assertEquals(65, loaded.map { it.id }.distinct().size)
        assertFalse(vm.uiState.value.hasMoreTransactions)
    }

    @Test
    fun `updateTransaction edits amount, wallet, category, note, and date cleanly and enforces card limits`() = runTest {
        val repo = FakeExpenseRepository()
        val store = FakeConfigStore()
        val vm = MainViewModel(repo, store, autoLoadOnStart = false)
        vm.refreshFromDatabase()
        advanceUntilIdle()

        vm.addAccount("Cash", "CASH")
        vm.addCreditCardAccount("Card", "CC", "500", "5", "20", 1L)
        advanceUntilIdle()

        val mainWallet = vm.uiState.value.activeFundingAccounts.first { it.name == "Main" }
        val cashWallet = vm.uiState.value.activeFundingAccounts.first { it.name == "Cash" }
        val creditCard = vm.uiState.value.activeCreditCards.first()

        val alerts = mutableListOf<List<BudgetAlert>>()
        val collectorJob = launch {
            vm.budgetAlerts.collect { alerts.add(it) }
        }

        vm.saveMonthlyBudget("transport", "100")
        vm.onExpenseAmountChanged("90")
        vm.submitExpense()
        advanceUntilIdle()

        val untaggedExpense = vm.uiState.value.transactions.first()
        val yesterday = LocalDate.now().minusDays(1)

        // Edit tag, amount (via expression), wallet, note, and backdate to yesterday
        vm.updateTransaction(
            transaction = untaggedExpense,
            rawAmount = "45+45",
            accountId = cashWallet.id,
            rawTagOrSource = "  Transport Cab  ",
            rawNote = "Airport cab",
            newDate = yesterday
        )
        advanceUntilIdle()

        val edited = vm.uiState.value.transactions.first { it.id == untaggedExpense.id }
        assertEquals(BigDecimal("90.00"), edited.amount)
        assertEquals(cashWallet.id, edited.accountId)
        assertEquals("transport-cab", edited.tagOrSource)
        assertEquals("Airport cab", edited.note)
        assertEquals(yesterday, edited.createdAt.atZone(java.time.ZoneId.systemDefault()).toLocalDate())
        assertEquals(BigDecimal("0.00"), vm.uiState.value.accounts.first { it.id == mainWallet.id }.balance)
        assertEquals(BigDecimal("-90.00"), vm.uiState.value.accounts.first { it.id == cashWallet.id }.balance)

        // Switching tag to budgeted category triggers 80% alert
        vm.updateTransaction(
            transaction = edited,
            rawAmount = "90",
            accountId = cashWallet.id,
            rawTagOrSource = "transport",
            rawNote = "Airport cab",
            newDate = LocalDate.now()
        )
        advanceUntilIdle()
        assertEquals(1, alerts.size)
        assertEquals(80, alerts.first().first().thresholdPercent)

        // Moving expense onto credit card above credit limit fails without corrupting state
        var rejectedMessage: String? = null
        vm.updateTransaction(
            transaction = vm.uiState.value.transactions.first { it.id == untaggedExpense.id },
            rawAmount = "600",
            accountId = creditCard.id,
            rawTagOrSource = "transport",
            rawNote = "Too large",
            newDate = LocalDate.now(),
            onError = { rejectedMessage = it }
        )
        advanceUntilIdle()
        assertTrue(rejectedMessage?.contains("limit", ignoreCase = true) == true)
        assertEquals(cashWallet.id, vm.uiState.value.transactions.first { it.id == untaggedExpense.id }.accountId)

        // Clearing tag on income works too
        vm.onIncomeAmountChanged("500")
        vm.onIncomeSourceChanged("bonus")
        vm.submitIncome(mainWallet.id)
        advanceUntilIdle()
        val incomeTx = vm.uiState.value.transactions.first { it.type == TransactionType.INCOME }
        vm.updateTransaction(
            transaction = incomeTx,
            rawAmount = "500",
            accountId = cashWallet.id,
            rawTagOrSource = "Side Hustle",
            rawNote = "Design gig",
            newDate = yesterday
        )
        advanceUntilIdle()
        val editedIncome = vm.uiState.value.transactions.first { it.id == incomeTx.id }
        assertEquals("side-hustle", editedIncome.tagOrSource)
        assertEquals("Design gig", editedIncome.note)
        assertEquals(cashWallet.id, editedIncome.accountId)

        collectorJob.cancel()
    }

    @Test
    fun `inline math expressions auto-calculate and quick notes save on expense and income`() = runTest {
        val repo = FakeExpenseRepository()
        val store = FakeConfigStore()
        val vm = MainViewModel(repo, store, autoLoadOnStart = false)
        vm.refreshFromDatabase()
        advanceUntilIdle()

        // Inline math with operators & tax percentage in quick expense entry + note
        vm.onExpenseAmountChanged("250+60")
        vm.evaluateExpenseAmountExpression()
        assertEquals("310", vm.uiState.value.expenseAmountInput)

        // Submitting directly from raw expression auto-evaluates cleanly without pressing '='
        vm.onExpenseAmountChanged("100+18%")
        vm.onExpenseTagChanged("dining")
        vm.onExpenseNoteChanged("lunch with team")
        vm.submitExpense()
        advanceUntilIdle()

        val expense = vm.uiState.value.transactions.first()
        assertEquals(BigDecimal("118.00"), expense.amount)
        assertEquals("dining", expense.tagOrSource)
        assertEquals("lunch with team", expense.note)
        assertEquals("", vm.uiState.value.expenseNoteInput)

        // Add income with inline math expression and note
        vm.onIncomeAmountChanged("200*3")
        vm.onIncomeSourceChanged("freelance")
        vm.onIncomeNoteChanged("March milestone")
        vm.submitIncome(1L)
        advanceUntilIdle()

        val income = vm.uiState.value.transactions.first { it.type == TransactionType.INCOME }
        assertEquals(BigDecimal("600.00"), income.amount)
        assertEquals("March milestone", income.note)
        assertEquals("", vm.uiState.value.incomeNoteInput)
    }

    @Test
    fun `database backup import only runs when db is empty`() = runTest {
        val repo = FakeExpenseRepository()
        val store = FakeConfigStore()
        val vm = MainViewModel(repo, store, autoLoadOnStart = false)
        vm.refreshFromDatabase()
        advanceUntilIdle()

        assertTrue(vm.uiState.value.isDatabaseEmpty)

        // Importing on empty database succeeds and loads restored data
        repo.stagedBackupTransactions.add(
            Transaction(
                id = 101L,
                type = TransactionType.EXPENSE,
                amount = BigDecimal("275.00"),
                tagOrSource = "groceries",
                note = "weekly stock",
                accountId = 1L,
                accountSerialNumber = 1,
                accountName = "Main",
                accountShortName = "MN",
                createdAt = Instant.now()
            )
        )
        var pickerOpened = false
        vm.requestBackupImport { pickerOpened = true }
        advanceUntilIdle()
        assertTrue(pickerOpened)

        vm.importBackupFromFile("/tmp/fake-backup.db")
        advanceUntilIdle()

        assertFalse(vm.uiState.value.isDatabaseEmpty)
        assertEquals(1, vm.uiState.value.transactions.size)
        assertEquals("groceries", vm.uiState.value.transactions.first().tagOrSource)

        // Once database has data, import request is blocked cleanly
        var pickerOpenedWhenNonEmpty = false
        vm.requestBackupImport { pickerOpenedWhenNonEmpty = true }
        advanceUntilIdle()
        assertFalse(pickerOpenedWhenNonEmpty)

        vm.importBackupFromFile("/tmp/fake-backup.db")
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.transactions.size)
    }

    @Test
    fun `auto lock timer runs only when minimized or screen locked, not while app is open`() = runTest {
        val repo = FakeExpenseRepository()
        val store = FakeConfigStore()
        val vm = MainViewModel(repo, store, autoLoadOnStart = false)
        vm.setSecurityPin("4321")
        vm.unlockWithPin("4321", nowMs = 1_000L)
        assertFalse(vm.uiState.value.isAppLocked)

        // Flexible custom duration formatting
        assertEquals("45 seconds", AutoLockOptions.formatDuration(45_000L))
        assertEquals("3 minutes", AutoLockOptions.formatDuration(180_000L))

        // While app stays open (even after 10 minutes), timer does NOT run or lock
        vm.setAutoLockTimeoutMs(60_000L)
        vm.recordUserActivity(nowMs = 10_000L)
        vm.checkInactivityAndLock(nowMs = 10_000L + 600_000L)
        assertFalse(vm.uiState.value.isAppLocked)

        // Once minimized/screen-locked via onAppBackgrounded, 59s keeps unlocked; >= 60s locks
        vm.onAppBackgrounded(nowMs = 20_000L)
        vm.checkInactivityAndLock(nowMs = 79_000L)
        assertFalse(vm.uiState.value.isAppLocked)

        vm.onAppBackgrounded(nowMs = 80_000L)
        vm.checkInactivityAndLock(nowMs = 140_000L)
        assertTrue(vm.uiState.value.isAppLocked)

        // Custom 3-minute timeout
        vm.unlockWithPin("4321", nowMs = 200_000L)
        vm.setAutoLockTimeoutMs(180_000L)
        vm.onAppBackgrounded(nowMs = 200_000L)
        vm.checkInactivityAndLock(nowMs = 379_000L)
        assertFalse(vm.uiState.value.isAppLocked)
        vm.onAppBackgrounded(nowMs = 380_000L)
        vm.checkInactivityAndLock(nowMs = 560_000L)
        assertTrue(vm.uiState.value.isAppLocked)

        // Immediate timeout (0ms): foreground stays unlocked, backgrounding locks right away
        vm.unlockWithPin("4321", nowMs = 600_000L)
        vm.setAutoLockTimeoutMs(0L)
        vm.checkInactivityAndLock(nowMs = 900_000L)
        assertFalse(vm.uiState.value.isAppLocked)
        vm.onAppBackgrounded(nowMs = 910_000L)
        assertTrue(vm.uiState.value.isAppLocked)
    }

    @Test
    fun `monthly backup reminder flags non-empty db after 30 days and clears after export`() = runTest {
        val repo = FakeExpenseRepository()
        val store = FakeConfigStore()
        val thirtyOneDaysAgo = System.currentTimeMillis() - (31L * 24L * 60L * 60L * 1000L)
        store.setLastBackupExportTimestampMs(thirtyOneDaysAgo)

        val vm = MainViewModel(repo, store, autoLoadOnStart = false)
        vm.refreshFromDatabase()
        advanceUntilIdle()

        // Empty DB should not nag even if old timestamp is stored
        assertFalse(vm.uiState.value.isBackupOverdue)

        // Once DB has data and last export is > 30 days old, reminder activates
        repo.addExpense(amount = BigDecimal("100.00"), tag = "food")
        vm.refreshFromDatabase()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.isBackupOverdue)

        // Exporting backup clears the 30-day reminder immediately
        vm.markBackupExported()
        assertFalse(vm.uiState.value.isBackupOverdue)
    }

    @Test
    fun `reorderAccounts persists dragged wallet sequence`() = runTest {
        val repo = FakeExpenseRepository()
        val store = FakeConfigStore()
        val vm = MainViewModel(repo, store, autoLoadOnStart = false)
        vm.refreshFromDatabase()
        advanceUntilIdle()

        vm.addAccount("Savings", "SV")
        vm.addAccount("Travel", "TR")
        advanceUntilIdle()

        val initial = vm.uiState.value.activeRegularAccounts
        assertEquals(listOf("Main", "Savings", "Travel"), initial.map { it.name })

        vm.reorderAccounts(listOf(initial[2].id, initial[0].id, initial[1].id))
        advanceUntilIdle()

        val updated = vm.uiState.value.activeRegularAccounts
        assertEquals(listOf("Travel", "Main", "Savings"), updated.map { it.name })
        assertEquals(listOf(1, 2, 3), updated.map { it.serialNumber })
    }

    @Test
    fun `account details popup loads 50 entries initially and 10 per next cursor`() = runTest {
        val repo = FakeExpenseRepository()
        val mainWallet = repo.getAccounts().getOrThrow().first { !it.isDebt }
        val baseTime = Instant.parse("2026-06-01T10:00:00Z")
        repeat(65) { idx ->
            repo.addExpense(
                amount = BigDecimal("10.00"),
                tag = "item-$idx",
                note = "note $idx",
                accountId = mainWallet.id,
                createdAt = baseTime.plusSeconds(idx.toLong())
            )
        }

        val vm = MainViewModel(repo, FakeConfigStore(), autoLoadOnStart = false)
        vm.refreshFromDatabase()
        advanceUntilIdle()

        vm.loadAccountDetails(mainWallet)
        advanceUntilIdle()
        assertEquals(50, vm.uiState.value.accountDetailsTransactions.size)
        assertEquals(65, vm.uiState.value.accountDetailsTotalCount)
        assertTrue(vm.uiState.value.hasMoreAccountDetails)

        vm.loadMoreAccountDetails()
        advanceUntilIdle()
        assertEquals(60, vm.uiState.value.accountDetailsTransactions.size)
        assertTrue(vm.uiState.value.hasMoreAccountDetails)

        vm.loadMoreAccountDetails()
        advanceUntilIdle()
        assertEquals(65, vm.uiState.value.accountDetailsTransactions.size)
        assertFalse(vm.uiState.value.hasMoreAccountDetails)
    }

    @Test
    fun `requestDeleteAccount reports transaction count and allows deleting zero-transaction account`() = runTest {
        val repo = FakeExpenseRepository()
        val vm = MainViewModel(repo, FakeConfigStore(), autoLoadOnStart = false)
        vm.refreshFromDatabase()
        advanceUntilIdle()

        vm.addAccount("Spare", "SP")
        advanceUntilIdle()
        val spare = vm.uiState.value.activeRegularAccounts.first { it.name == "Spare" }

        // Add one expense -> pendingDeleteAccountTxCount should be 1 and deletion rejected
        vm.selectQuickAccount(spare.id)
        vm.onExpenseAmountChanged("25")
        vm.onExpenseTagChanged("snack")
        vm.submitExpense()
        advanceUntilIdle()

        vm.requestDeleteAccount(spare)
        advanceUntilIdle()
        assertEquals(spare.id, vm.uiState.value.pendingDeleteAccount?.id)
        assertEquals(1, vm.uiState.value.pendingDeleteAccountTxCount)
        vm.deleteAccount(spare.id)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.activeRegularAccounts.any { it.id == spare.id })

        // Delete the transaction -> count drops to 0 and account can be deleted
        val tx = vm.uiState.value.transactions.first { it.accountId == spare.id }
        vm.deleteTransaction(tx)
        advanceUntilIdle()

        vm.requestDeleteAccount(spare)
        advanceUntilIdle()
        assertEquals(0, vm.uiState.value.pendingDeleteAccountTxCount)

        vm.deleteAccount(spare.id)
        advanceUntilIdle()
        assertNull(vm.uiState.value.pendingDeleteAccount)
        assertTrue(vm.uiState.value.activeRegularAccounts.none { it.id == spare.id })
    }

    @Test
    fun `back from budget or debt management returns to originating tab`() = runTest {
        val repo = FakeExpenseRepository()
        val vm = MainViewModel(repo, FakeConfigStore(), autoLoadOnStart = false)
        vm.refreshFromDatabase()
        advanceUntilIdle()

        // Open Budget Management from Analytics -> back returns to Analytics
        vm.setShowDetailsView(true)
        vm.selectDetailsTab(DetailsTab.ANALYTICS)
        vm.openBudgetManagement()
        assertEquals(DetailsTab.PROFILE, vm.uiState.value.selectedDetailsTab)
        assertEquals(ProfileSubPage.BUDGETS, vm.uiState.value.profileSubPage)

        vm.navigateBackFromProfileSubPage()
        assertEquals(DetailsTab.ANALYTICS, vm.uiState.value.selectedDetailsTab)
        assertEquals(ProfileSubPage.MENU, vm.uiState.value.profileSubPage)

        // Open Debt Management from Money -> back returns to Money
        vm.selectDetailsTab(DetailsTab.MONEY)
        vm.openDebtManagement()
        assertEquals(DetailsTab.PROFILE, vm.uiState.value.selectedDetailsTab)
        assertEquals(ProfileSubPage.DEBT, vm.uiState.value.profileSubPage)

        vm.navigateBackFromProfileSubPage()
        assertEquals(DetailsTab.MONEY, vm.uiState.value.selectedDetailsTab)
        assertEquals(ProfileSubPage.MENU, vm.uiState.value.profileSubPage)

        // Open sub-page directly from Profile -> back returns to Profile menu
        vm.selectDetailsTab(DetailsTab.PROFILE)
        vm.openProfileSubPage(ProfileSubPage.BUDGETS)
        vm.navigateBackFromProfileSubPage()
        assertEquals(DetailsTab.PROFILE, vm.uiState.value.selectedDetailsTab)
        assertEquals(ProfileSubPage.MENU, vm.uiState.value.profileSubPage)
    }

    private class FakeConfigStore : LocalConfigStore {
        private var settings = UserSettings()
        private var pin: String? = null
        private var biometricEnabled = false
        private var lastActiveMs = 0L
        private var lastBackgroundMs = 0L
        private var autoLockTimeoutMs = 60_000L
        private var lastBackupExportMs = 0L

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
        override fun getLastBackgroundTimestampMs() = lastBackgroundMs
        override fun setLastBackgroundTimestampMs(timestampMs: Long) {
            lastBackgroundMs = timestampMs
        }
        override fun getAutoLockTimeoutMs() = autoLockTimeoutMs
        override fun setAutoLockTimeoutMs(timeoutMs: Long) {
            autoLockTimeoutMs = timeoutMs
        }
        override fun getLastBackupExportTimestampMs() = lastBackupExportMs
        override fun setLastBackupExportTimestampMs(timestampMs: Long) {
            lastBackupExportMs = timestampMs
        }
        override fun clearAllPreferences() {
            settings = UserSettings()
            pin = null
            biometricEnabled = false
            lastActiveMs = 0L
            lastBackgroundMs = 0L
            autoLockTimeoutMs = 60_000L
            lastBackupExportMs = 0L
        }
    }

    private class FakeExpenseRepository : ExpenseRepository {
        private var nextId = 1L
        private var nextCategoryId = 1L
        private var nextBudgetId = 1L
        private var nextRecurringId = 1L
        private var nextAccountId = 2L
        private var nextAccountSerial = 2
        private var nextBorrowingId = 1L
        private var nextRepaymentId = 1L
        val stagedBackupTransactions = mutableListOf<Transaction>()
        private val items = mutableListOf<Transaction>()
        private val categories = mutableListOf<Category>()
        private val budgets = mutableListOf<Budget>()
        private val recurringRules = mutableListOf<RecurringTransaction>()
        private val debtBorrowings = mutableListOf<DebtBorrowing>()
        private val debtRepayments = mutableListOf<DebtRepayment>()
        private val debtAccountId = 999L
        private val accounts = mutableListOf(
            Account(id = 1L, serialNumber = 1, name = "Main", shortName = "MN", isDefault = true),
            Account(id = 999L, serialNumber = 0, name = "Debt Account", shortName = "DEBT", isDefault = false, isActive = true, isDebt = true)
        )
        private val notifiedByMonth = mutableMapOf<String, MutableSet<String>>()
        private val creditCardRemindersSent = mutableSetOf<String>()
        private var settings = UserSettings()

        fun insertDatedExpense(amount: BigDecimal, tag: String, date: LocalDate) {
            val acc = accounts.first { !it.isDebt }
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
            val cleanTag = InputValidator.normalizeCategoryName(tag).ifEmpty { null }
            val acc = getAccounts().getOrNull()?.firstOrNull { it.id == accountId } ?: accounts.first()
            if (acc.isCreditCard) {
                if (amount > acc.availableCredit) {
                    return Result.failure(IllegalArgumentException("Exceeds available credit limit (${acc.availableCredit})"))
                }
            }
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
            val clean = InputValidator.normalizeCategoryName(source).ifEmpty { null }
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
            cursor: TransactionCursor?,
            pageSize: Int,
            typeFilter: TransactionType?,
            searchQuery: String?,
            startInclusive: Instant?,
            endExclusive: Instant?,
            typesFilter: Collection<TransactionType>?
        ): Result<TransactionPage> {
            val query = searchQuery?.trim()?.lowercase().orEmpty()
            val sortedFiltered = items
                .filter { tx ->
                    val matchesType = when {
                        !typesFilter.isNullOrEmpty() -> tx.type in typesFilter
                        typeFilter != null -> tx.type == typeFilter
                        else -> true
                    }
                    val matchesStart = startInclusive == null || !tx.createdAt.isBefore(startInclusive)
                    val matchesEnd = endExclusive == null || tx.createdAt.isBefore(endExclusive)
                    val matchesQuery = query.isEmpty() ||
                        (tx.tagOrSource?.lowercase()?.contains(query) == true) ||
                        (tx.note?.lowercase()?.contains(query) == true) ||
                        tx.amount.toPlainString().contains(query)
                    matchesType && matchesStart && matchesEnd && matchesQuery
                }
                .sortedWith(
                    compareByDescending<Transaction> { it.createdAt.toEpochMilli() }
                        .thenByDescending { it.id }
                )

            val afterCursor = if (cursor == null) {
                sortedFiltered
            } else {
                sortedFiltered.filter { tx ->
                    val ts = tx.createdAt.toEpochMilli()
                    ts < cursor.createdAtEpochMs || (ts == cursor.createdAtEpochMs && tx.id < cursor.id)
                }
            }
            val pageItems = afterCursor.take(pageSize)
            val hasMore = afterCursor.size > pageSize
            val nextCursor = if (hasMore) {
                pageItems.lastOrNull()?.let { TransactionCursor(it.createdAt.toEpochMilli(), it.id) }
            } else {
                null
            }
            return Result.success(
                TransactionPage(
                    items = pageItems,
                    nextCursor = nextCursor,
                    pageSize = pageSize,
                    hasMore = hasMore,
                    totalCount = sortedFiltered.size
                )
            )
        }

        override suspend fun updateTransaction(
            id: Long,
            amount: BigDecimal,
            accountId: Long,
            targetAccountId: Long?,
            tagOrSource: String?,
            note: String?,
            createdAt: Instant
        ): Result<Transaction> {
            val idx = items.indexOfFirst { it.id == id }
            if (idx < 0) return Result.failure(IllegalArgumentException("Transaction not found"))
            val existing = items[idx]
            val acc = getAccounts().getOrThrow().first { it.id == accountId }
            if (existing.type == TransactionType.EXPENSE && acc.isCreditCard && acc.creditLimit != null) {
                val otherUsed = if (existing.accountId == acc.id) {
                    acc.balance.subtract(existing.amount).max(BigDecimal.ZERO)
                } else {
                    acc.balance
                }
                if (otherUsed.add(amount) > acc.creditLimit!!) {
                    return Result.failure(IllegalArgumentException("Exceeds credit limit"))
                }
            }
            val cleanTag = if (existing.type == TransactionType.EXPENSE || existing.type == TransactionType.INCOME) {
                InputValidator.normalizeCategoryName(tagOrSource).ifEmpty { null }
            } else {
                existing.tagOrSource
            }
            val targetAcc = targetAccountId?.let { tid -> accounts.firstOrNull { it.id == tid } }
            val updated = existing.copy(
                amount = amount.setScale(2),
                accountId = acc.id,
                accountSerialNumber = acc.serialNumber,
                accountName = acc.name,
                accountShortName = acc.shortName,
                targetAccountId = targetAcc?.id,
                targetAccountSerialNumber = targetAcc?.serialNumber,
                targetAccountName = targetAcc?.name,
                targetAccountShortName = targetAcc?.shortName,
                tagOrSource = cleanTag,
                note = note?.trim()?.takeIf { it.isNotEmpty() },
                createdAt = createdAt
            )
            items[idx] = updated
            if (cleanTag != null && (existing.type == TransactionType.EXPENSE || existing.type == TransactionType.INCOME)) {
                if (categories.none { it.type == existing.type && it.name.equals(cleanTag, ignoreCase = true) }) {
                    categories.add(Category(nextCategoryId++, cleanTag, existing.type))
                }
            }
            return Result.success(updated)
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
            debtRepayments.firstOrNull { it.transactionId == id }?.let { rep ->
                debtRepayments.removeAll { it.id == rep.id }
            }
            val linkedIds = debtBorrowings.filter { it.lendingTransactionId == id }.map { it.id }
            for (bId in linkedIds) {
                deleteDebtBorrowing(bId)
            }
            items.removeAll { it.id == id }
            return Result.success(Unit)
        }

        override suspend fun getCategories(type: TransactionType?): Result<List<Category>> {
            val list = if (type == null) categories.toList() else categories.filter { it.type == type }
            return Result.success(list)
        }

        override suspend fun addCategory(name: String, type: TransactionType): Result<Category> {
            val cat = Category(nextCategoryId++, InputValidator.normalizeCategoryName(name), type)
            categories.add(cat)
            return Result.success(cat)
        }

        override suspend fun updateCategory(id: Long, newName: String): Result<Category> {
            val idx = categories.indexOfFirst { it.id == id }
            val updated = categories[idx].copy(name = InputValidator.normalizeCategoryName(newName))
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
            val totalDebt = debtBorrowings
                .filter { it.direction == DebtDirection.BORROWED }
                .fold(BigDecimal.ZERO) { acc, b ->
                    val repaid = debtRepayments.filter { it.borrowingId == b.id }
                        .fold(BigDecimal.ZERO) { rAcc, r -> rAcc.add(r.amount) }
                    acc.add(b.amount.subtract(repaid).max(BigDecimal.ZERO))
                }.setScale(2)
            val mapped = accounts.map { acc ->
                when {
                    acc.isDebt -> acc.copy(balance = totalDebt)
                    acc.isCreditCard -> {
                        var used = BigDecimal.ZERO
                        items.forEach { tx ->
                            when (tx.type) {
                                TransactionType.EXPENSE ->
                                    if (tx.accountId == acc.id) used = used.add(tx.amount)
                                TransactionType.CREDIT_CARD_SETTLEMENT ->
                                    if (tx.targetAccountId == acc.id) used = used.subtract(tx.amount)
                                else -> Unit
                            }
                        }
                        acc.copy(balance = used.max(BigDecimal.ZERO).setScale(2))
                    }
                    else -> {
                        var bal = BigDecimal.ZERO
                        items.forEach { tx ->
                            when (tx.type) {
                                TransactionType.INCOME,
                                TransactionType.DEBT_COLLECTION,
                                TransactionType.DEBT_BORROWING ->
                                    if (tx.accountId == acc.id) bal = bal.add(tx.amount)
                                TransactionType.EXPENSE,
                                TransactionType.DEBT_REPAYMENT,
                                TransactionType.DEBT_LENDING,
                                TransactionType.CREDIT_CARD_SETTLEMENT ->
                                    if (tx.accountId == acc.id) bal = bal.subtract(tx.amount)
                                TransactionType.TRANSFER -> {
                                    if (tx.accountId == acc.id) bal = bal.subtract(tx.amount)
                                    if (tx.targetAccountId == acc.id) bal = bal.add(tx.amount)
                                }
                            }
                        }
                        acc.copy(balance = bal.setScale(2))
                    }
                }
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

        override suspend fun addCreditCardAccount(
            name: String,
            shortName: String,
            creditLimit: BigDecimal,
            billingDay: Int,
            settlementDay: Int,
            plannedSettlementAccountId: Long?
        ): Result<Account> {
            val card = Account(
                id = nextAccountId++,
                serialNumber = nextAccountSerial++,
                name = name.trim(),
                shortName = shortName.trim().uppercase(),
                isDefault = false,
                isCreditCard = true,
                creditLimit = creditLimit.setScale(2),
                billingDay = billingDay,
                settlementDay = settlementDay,
                plannedSettlementAccountId = plannedSettlementAccountId
            )
            accounts.add(card)
            return Result.success(card)
        }

        override suspend fun updateCreditCardAccount(
            id: Long,
            name: String,
            shortName: String,
            creditLimit: BigDecimal,
            billingDay: Int,
            settlementDay: Int,
            plannedSettlementAccountId: Long?
        ): Result<Account> {
            val idx = accounts.indexOfFirst { it.id == id }
            val updated = accounts[idx].copy(
                name = name.trim(),
                shortName = shortName.trim().uppercase(),
                creditLimit = creditLimit.setScale(2),
                billingDay = billingDay,
                settlementDay = settlementDay,
                plannedSettlementAccountId = plannedSettlementAccountId
            )
            accounts[idx] = updated
            return Result.success(updated)
        }

        override suspend fun setCreditCardPlannedAccount(
            cardAccountId: Long,
            plannedAccountId: Long?
        ): Result<Unit> {
            val idx = accounts.indexOfFirst { it.id == cardAccountId }
            accounts[idx] = accounts[idx].copy(plannedSettlementAccountId = plannedAccountId)
            return Result.success(Unit)
        }

        override suspend fun settleCreditCard(
            cardAccountId: Long,
            fromAccountId: Long,
            amount: BigDecimal,
            note: String?,
            createdAt: Instant
        ): Result<Transaction> {
            val card = accounts.first { it.id == cardAccountId && it.isCreditCard }
            val fromAcc = accounts.first { it.id == fromAccountId && !it.isCreditCard && !it.isDebt }
            val tx = Transaction(
                id = nextId++,
                type = TransactionType.CREDIT_CARD_SETTLEMENT,
                amount = amount.setScale(2),
                tagOrSource = "${fromAcc.shortName} -> ${card.shortName}",
                note = note?.trim()?.takeIf { it.isNotEmpty() },
                accountId = fromAcc.id,
                accountSerialNumber = fromAcc.serialNumber,
                accountName = fromAcc.name,
                accountShortName = fromAcc.shortName,
                targetAccountId = card.id,
                targetAccountSerialNumber = card.serialNumber,
                targetAccountName = card.name,
                targetAccountShortName = card.shortName,
                createdAt = createdAt
            )
            items.add(0, tx)
            return Result.success(tx)
        }

        override suspend fun processDueCreditCardReminders(today: LocalDate): Result<List<CreditCardReminder>> {
            val currentAccounts = getAccounts().getOrThrow()
            val reminders = CreditCardScheduleEvaluator.evaluateReminders(
                accounts = currentAccounts,
                alreadySentKeys = creditCardRemindersSent,
                today = today
            )
            creditCardRemindersSent.addAll(reminders.map { it.key })
            return Result.success(reminders)
        }

        override suspend fun setDefaultAccount(id: Long): Result<Unit> {
            val target = accounts.first { it.id == id }
            if (target.isDebt || !target.isActive) {
                return Result.failure(IllegalArgumentException("Only active regular accounts can be set as default"))
            }
            for (i in accounts.indices) {
                accounts[i] = accounts[i].copy(isDefault = accounts[i].id == id)
            }
            return Result.success(Unit)
        }

        override suspend fun setAccountActive(id: Long, isActive: Boolean): Result<Account> {
            val idx = accounts.indexOfFirst { it.id == id }
            if (idx < 0) return Result.failure(IllegalArgumentException("Account not found"))
            val target = accounts[idx]
            if (target.isDebt) {
                return Result.failure(IllegalArgumentException("Built-in Debt Account remains permanently active"))
            }
            if (!isActive) {
                val otherActive = accounts.filter { !it.isDebt && it.isActive && it.id != id }
                if (otherActive.isEmpty()) {
                    return Result.failure(IllegalArgumentException("At least one regular account must remain active"))
                }
                accounts[idx] = target.copy(isActive = false, isDefault = false)
                if (target.isDefault) {
                    val promoteIdx = accounts.indexOfFirst { it.id == otherActive.first().id }
                    accounts[promoteIdx] = accounts[promoteIdx].copy(isDefault = true)
                }
                for (rIdx in recurringRules.indices) {
                    if (recurringRules[rIdx].accountId == id) {
                        recurringRules[rIdx] = recurringRules[rIdx].copy(isActive = false)
                    }
                }
            } else {
                accounts[idx] = target.copy(isActive = true)
                for (rIdx in recurringRules.indices) {
                    if (recurringRules[rIdx].accountId == id) {
                        recurringRules[rIdx] = recurringRules[rIdx].copy(isActive = true)
                    }
                }
            }
            return Result.success(accounts[idx])
        }

        override suspend fun reorderAccounts(orderedIds: List<Long>): Result<Unit> {
            val regular = accounts.filter { !it.isDebt }
            val debt = accounts.filter { it.isDebt }
            val byId = regular.associateBy { it.id }
            val reordered = orderedIds.mapNotNull { byId[it] } + regular.filterNot { it.id in orderedIds }
            accounts.clear()
            reordered.forEachIndexed { idx, acc ->
                accounts.add(acc.copy(serialNumber = idx + 1))
            }
            accounts.addAll(debt)
            return Result.success(Unit)
        }

        override suspend fun deleteAccount(id: Long): Result<Unit> {
            val target = accounts.firstOrNull { it.id == id } ?: return Result.success(Unit)
            if (target.isDebt) return Result.failure(IllegalArgumentException("Built-in Debt Account cannot be deleted"))
            val txCount = items.count { it.accountId == id || it.targetAccountId == id }
            if (txCount > 0) return Result.failure(IllegalArgumentException("Remove transactions in this wallet before deleting it"))
            accounts.removeAll { it.id == id }
            return Result.success(Unit)
        }

        override suspend fun getTransactionsForAccount(accountId: Long, limit: Int): Result<List<Transaction>> {
            return getTransactionsForAccountPage(accountId, cursor = null, pageSize = limit).map { it.items }
        }

        override suspend fun getTransactionsForAccountPage(
            accountId: Long,
            cursor: TransactionCursor?,
            pageSize: Int
        ): Result<TransactionPage> {
            val matched = items
                .filter { it.accountId == accountId || it.targetAccountId == accountId }
                .sortedWith(compareByDescending<Transaction> { it.createdAt.toEpochMilli() }.thenByDescending { it.id })
            val afterCursor = if (cursor == null) {
                matched
            } else {
                matched.filter { tx ->
                    val ts = tx.createdAt.toEpochMilli()
                    ts < cursor.createdAtEpochMs || (ts == cursor.createdAtEpochMs && tx.id < cursor.id)
                }
            }
            val safeSize = pageSize.coerceIn(1, 500)
            val pageItems = afterCursor.take(safeSize)
            val hasMore = afterCursor.size > safeSize
            val nextCursor = if (hasMore) {
                pageItems.lastOrNull()?.let { TransactionCursor(it.createdAt.toEpochMilli(), it.id) }
            } else {
                null
            }
            return Result.success(
                TransactionPage(
                    items = pageItems,
                    nextCursor = nextCursor,
                    pageSize = safeSize,
                    hasMore = hasMore,
                    totalCount = matched.size
                )
            )
        }

        override suspend fun getDebtBorrowings(): Result<List<DebtBorrowing>> {
            val mapped = debtBorrowings.map { b ->
                val reps = debtRepayments.filter { it.borrowingId == b.id }
                    .sortedWith(compareByDescending<DebtRepayment> { it.repaymentDate }.thenByDescending { it.id })
                val repaid = reps.fold(BigDecimal.ZERO) { acc, r -> acc.add(r.amount) }.setScale(2)
                val remaining = b.amount.subtract(repaid).max(BigDecimal.ZERO).setScale(2)
                b.copy(
                    repaidAmount = repaid,
                    remainingAmount = remaining,
                    isSettled = remaining.compareTo(BigDecimal.ZERO) <= 0,
                    repayments = reps
                )
            }
            return Result.success(mapped)
        }

        override suspend fun addDebtBorrowing(
            sourceName: String,
            amount: BigDecimal,
            borrowDate: LocalDate,
            dueDate: LocalDate?,
            note: String?,
            direction: DebtDirection,
            accountId: Long?
        ): Result<DebtBorrowing> {
            val debtAcc = accounts.first { it.isDebt }
            val acc = accounts.first { it.id == accountId && !it.isDebt && !it.isCreditCard && it.isActive }
            val txType = if (direction == DebtDirection.LENT) {
                TransactionType.DEBT_LENDING
            } else {
                TransactionType.DEBT_BORROWING
            }
            val txTag = if (direction == DebtDirection.LENT) {
                "Lent · ${sourceName.trim()}"
            } else {
                "Borrowed · ${sourceName.trim()}"
            }
            val tx = Transaction(
                id = nextId++,
                type = txType,
                amount = amount.setScale(2),
                tagOrSource = txTag,
                note = note?.trim()?.takeIf { it.isNotEmpty() },
                accountId = acc.id,
                accountSerialNumber = acc.serialNumber,
                accountName = acc.name,
                accountShortName = acc.shortName,
                targetAccountId = debtAcc.id,
                targetAccountSerialNumber = debtAcc.serialNumber,
                targetAccountName = debtAcc.name,
                targetAccountShortName = debtAcc.shortName,
                createdAt = borrowDate.atTime(12, 0).toInstant(ZoneOffset.UTC)
            )
            items.add(0, tx)
            val b = DebtBorrowing(
                id = nextBorrowingId++,
                direction = direction,
                sourceName = sourceName.trim(),
                amount = amount.setScale(2),
                borrowDate = borrowDate,
                dueDate = dueDate,
                note = note?.trim()?.takeIf { it.isNotEmpty() },
                accountId = acc.id,
                accountSerialNumber = acc.serialNumber,
                accountName = acc.name,
                accountShortName = acc.shortName,
                lendingTransactionId = tx.id
            )
            debtBorrowings.add(0, b)
            return Result.success(b)
        }

        override suspend fun recordDebtRepayment(
            borrowingId: Long,
            accountId: Long,
            amount: BigDecimal,
            repaymentDate: LocalDate,
            note: String?
        ): Result<DebtRepayment> {
            val bIdx = debtBorrowings.indexOfFirst { it.id == borrowingId }
            val b = debtBorrowings[bIdx]
            val acc = accounts.first { it.id == accountId && !it.isDebt && it.isActive }
            val debtAcc = accounts.first { it.isDebt }
            val txType = if (b.direction == DebtDirection.LENT) {
                TransactionType.DEBT_COLLECTION
            } else {
                TransactionType.DEBT_REPAYMENT
            }
            val tx = Transaction(
                id = nextId++,
                type = txType,
                amount = amount.setScale(2),
                tagOrSource = if (b.direction == DebtDirection.LENT) "Collected · ${b.sourceName}" else "Debt · ${b.sourceName}",
                note = note?.trim()?.takeIf { it.isNotEmpty() },
                accountId = acc.id,
                accountSerialNumber = acc.serialNumber,
                accountName = acc.name,
                accountShortName = acc.shortName,
                targetAccountId = debtAcc.id,
                targetAccountSerialNumber = debtAcc.serialNumber,
                targetAccountName = debtAcc.name,
                targetAccountShortName = debtAcc.shortName,
                createdAt = repaymentDate.atTime(12, 0).toInstant(ZoneOffset.UTC)
            )
            items.add(0, tx)
            val rep = DebtRepayment(
                id = nextRepaymentId++,
                borrowingId = b.id,
                sourceName = b.sourceName,
                accountId = acc.id,
                accountSerialNumber = acc.serialNumber,
                accountName = acc.name,
                accountShortName = acc.shortName,
                amount = amount.setScale(2),
                repaymentDate = repaymentDate,
                note = note?.trim()?.takeIf { it.isNotEmpty() },
                transactionId = tx.id
            )
            debtRepayments.add(0, rep)
            return Result.success(rep)
        }

        override suspend fun deleteDebtBorrowing(borrowingId: Long): Result<Unit> {
            val linkedTxIds = debtRepayments.filter { it.borrowingId == borrowingId }.mapNotNull { it.transactionId }.toSet()
            items.removeAll { it.id in linkedTxIds }
            debtRepayments.removeAll { it.borrowingId == borrowingId }
            debtBorrowings.removeAll { it.id == borrowingId }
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
                if (!rule.isActive) continue
                val (dueDates, nextFuture) = RecurringScheduleEvaluator.collectDueDates(
                    rule.nextDueDate,
                    rule.interval,
                    rule.intervalCount,
                    today
                )
                val acc = accounts.firstOrNull { it.id == rule.accountId } ?: accounts.first()
                for (d in dueDates) {
                    val instant = d.atTime(9, 0).atZone(zoneId).toInstant()
                    val tx = Transaction(
                        id = nextId++,
                        type = rule.type,
                        amount = rule.amount,
                        tagOrSource = rule.title,
                        note = "Recurring · ${rule.patternLabel}",
                        accountId = acc.id,
                        accountSerialNumber = acc.serialNumber,
                        accountName = acc.name,
                        accountShortName = acc.shortName,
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

        override suspend fun isDatabaseEmpty(): Result<Boolean> {
            val regularCount = accounts.count { !it.isDebt }
            val hasCreditCard = accounts.any { !it.isDebt && it.isCreditCard }
            val empty = items.isEmpty() &&
                categories.isEmpty() &&
                budgets.isEmpty() &&
                recurringRules.isEmpty() &&
                debtBorrowings.isEmpty() &&
                debtRepayments.isEmpty() &&
                regularCount <= 1 &&
                !hasCreditCard
            return Result.success(empty)
        }

        override suspend fun importDatabaseFromFile(sourcePath: String): Result<Unit> {
            if (!isDatabaseEmpty().getOrDefault(false)) {
                return Result.failure(IllegalStateException("Import is only allowed when the database is empty"))
            }
            items.clear()
            items.addAll(stagedBackupTransactions)
            return Result.success(Unit)
        }

        override suspend fun deleteAllData(): Result<Unit> {
            items.clear()
            categories.clear()
            budgets.clear()
            recurringRules.clear()
            debtRepayments.clear()
            debtBorrowings.clear()
            notifiedByMonth.clear()
            creditCardRemindersSent.clear()
            accounts.clear()
            accounts.add(Account(id = 1L, serialNumber = 1, name = "Main", shortName = "MN", isDefault = true))
            accounts.add(Account(id = debtAccountId, serialNumber = 0, name = "Debt Account", shortName = "DEBT", isDefault = false, isActive = true, isDebt = true))
            settings = UserSettings()
            return Result.success(Unit)
        }
    }
}
