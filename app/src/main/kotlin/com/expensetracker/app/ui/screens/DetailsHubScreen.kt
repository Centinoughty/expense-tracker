package com.expensetracker.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.expensetracker.app.ui.state.AnalyticsViewMode
import com.expensetracker.app.ui.state.DetailsTab
import com.expensetracker.app.ui.state.MainUiState
import com.expensetracker.app.ui.state.ProfileSubPage
import com.expensetracker.app.ui.state.TransactionFilter
import com.expensetracker.app.ui.theme.AccentBlue
import com.expensetracker.app.ui.theme.AccentBlueSoft
import com.expensetracker.app.ui.theme.BlackCanvas
import com.expensetracker.app.ui.theme.BorderSubtle
import com.expensetracker.app.ui.theme.TextMuted
import com.expensetracker.app.ui.theme.TextWhite
import com.expensetracker.core.model.Account
import com.expensetracker.core.model.DateFilterPreset
import com.expensetracker.core.model.DebtDirection
import com.expensetracker.core.model.RecurrenceInterval
import com.expensetracker.core.model.StatsPeriod
import com.expensetracker.core.model.Transaction
import com.expensetracker.core.model.TransactionType
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailsHubScreen(
    state: MainUiState,
    hasNotificationPermission: Boolean,
    isBiometricAvailable: Boolean,
    onRequestNotificationPermission: () -> Unit,
    onSelectTab: (DetailsTab) -> Unit,
    // Transactions callbacks
    onTransactionFilterSelected: (TransactionFilter) -> Unit,
    onTransactionSearchQueryChanged: (String) -> Unit,
    onDateFilterPresetSelected: (DateFilterPreset) -> Unit,
    onCustomDateRangeSelected: (LocalDate, LocalDate) -> Unit,
    onUpdateTransaction: (Transaction, String, Long, Long?, String, String, LocalDate, (String) -> Unit, () -> Unit) -> Unit,
    onDeleteTransaction: (Transaction) -> Unit,
    onLoadMoreTransactions: () -> Unit,
    // Wallets / Money & Transfer callbacks
    onIncomeAmountChanged: (String) -> Unit,
    onIncomeSourceChanged: (String) -> Unit,
    onIncomeNoteChanged: (String) -> Unit,
    onClearIncomeForm: () -> Unit,
    onSubmitIncomeToAccount: (Long, () -> Unit) -> Unit,
    onTransferBetweenWallets: (Long, Long, String, String?, () -> Unit) -> Unit,
    onSetCreditCardPlannedAccount: (Long, Long?) -> Unit,
    onSettleCreditCard: (Long, Long, String, String) -> Unit,
    onClearMoneyError: () -> Unit,
    onOpenDebtManagement: () -> Unit,
    onShowMessage: (String) -> Unit,
    // Analytics callbacks
    onSelectAnalyticsPeriod: (StatsPeriod) -> Unit,
    onStepAnalyticsPeriod: (Int) -> Unit,
    onSelectAnalyticsViewMode: (AnalyticsViewMode) -> Unit,
    onOpenBudgetManagement: () -> Unit,
    // Profile & management callbacks
    onOpenProfileSubPage: (ProfileSubPage) -> Unit,
    onNavigateBackFromProfileSubPage: () -> Unit,
    onSaveUserName: (String) -> Unit,
    onCurrencyChanged: (String) -> Unit,
    onPickProfileImage: () -> Unit,
    onRemoveProfileImage: () -> Unit,
    onAddAccount: (String, String) -> Unit,
    onEditAccount: (Long, String, String) -> Unit,
    onAddCreditCardAccount: (String, String, String, String, String, Long?) -> Unit,
    onEditCreditCardAccount: (Long, String, String, String, String, String, Long?) -> Unit,
    onSetDefaultAccount: (Long) -> Unit,
    onSetAccountActive: (Long, Boolean) -> Unit,
    onMoveAccount: (Long, Int) -> Unit,
    onReorderAccounts: (List<Long>) -> Unit,
    onDeleteAccount: (Long) -> Unit,
    onRequestDeleteAccount: (Account) -> Unit,
    onDismissDeleteAccount: () -> Unit,
    onViewAccountDetails: (Account) -> Unit,
    onLoadMoreAccountDetails: () -> Unit,
    onDismissAccountDetails: () -> Unit,
    onAddDebtBorrowing: (String, String, LocalDate, LocalDate?, String?, DebtDirection, Long?, () -> Unit) -> Unit,
    onRecordDebtRepayment: (Long, Long, String, LocalDate, String?, () -> Unit) -> Unit,
    onDeleteDebtBorrowing: (Long) -> Unit,
    onClearDebtError: () -> Unit,
    onAddRecurring: (String, TransactionType, String, RecurrenceInterval, Int, LocalDate, Long) -> Unit,
    onDeleteRecurring: (Long) -> Unit,
    onSelectCategoryTab: (TransactionType) -> Unit,
    onAddCategory: (String, TransactionType) -> Unit,
    onEditCategory: (Long, String) -> Unit,
    onDeleteCategory: (Long) -> Unit,
    onSaveMonthlyBudget: (String?, String) -> Unit,
    onDeleteBudget: (Long) -> Unit,
    onVerifyCurrentPin: (String) -> Boolean,
    onSetSecurityPin: (String) -> Unit,
    onRemoveSecurityPin: () -> Unit,
    onRequestBiometricToggle: (Boolean) -> Unit,
    onSetAutoLockTimeoutMs: (Long) -> Unit,
    onDeleteAllAppData: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isInProfileSubPage = state.selectedDetailsTab == DetailsTab.PROFILE &&
        state.profileSubPage != ProfileSubPage.MENU
    val topBarTitle = if (isInProfileSubPage) {
        state.profileSubPage.title
    } else {
        state.selectedDetailsTab.title
    }
    val moneyListState = rememberLazyListState()
    var showAllMoneyWallets by remember { mutableStateOf(false) }
    val analyticsScrollState = rememberScrollState()
    val profileMenuScrollState = rememberScrollState()

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .background(BlackCanvas)
            .statusBarsPadding()
            .navigationBarsPadding(),
        containerColor = BlackCanvas,
        topBar = {
            Column {
                TopAppBar(
                    navigationIcon = {
                        if (isInProfileSubPage) {
                            IconButton(
                                onClick = onNavigateBackFromProfileSubPage,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "Back",
                                    tint = TextWhite
                                )
                            }
                        }
                    },
                    title = {
                        Text(
                            text = topBarTitle,
                            style = MaterialTheme.typography.titleLarge,
                            color = TextWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    actions = {
                        // Reserve exact space for the pinned flip button rendered in ExpenseTrackerRoot
                        Spacer(modifier = Modifier.width(64.dp))
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = BlackCanvas
                    )
                )
                HorizontalDivider(color = BorderSubtle, thickness = 1.dp)
            }
        },
        bottomBar = {
            Column {
                HorizontalDivider(color = BorderSubtle, thickness = 1.dp)
                NavigationBar(containerColor = BlackCanvas) {
                    DetailsTab.entries.forEach { tab ->
                        val selected = state.selectedDetailsTab == tab
                        NavigationBarItem(
                            selected = selected,
                            onClick = { onSelectTab(tab) },
                            icon = {
                                Icon(
                                    imageVector = tabIcon(tab),
                                    contentDescription = tab.title
                                )
                            },
                            label = {
                                Text(
                                    text = tab.navLabel,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = AccentBlue,
                                selectedTextColor = TextWhite,
                                unselectedIconColor = TextMuted,
                                unselectedTextColor = TextMuted,
                                indicatorColor = AccentBlueSoft
                            )
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(BlackCanvas)
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding()
        ) {
            when (state.selectedDetailsTab) {
                DetailsTab.MONEY -> MoneyPage(
                    state = state,
                    listState = moneyListState,
                    showAllWallets = showAllMoneyWallets,
                    onToggleShowAllWallets = { showAllMoneyWallets = !showAllMoneyWallets },
                    onIncomeAmountChanged = onIncomeAmountChanged,
                    onIncomeSourceChanged = onIncomeSourceChanged,
                    onIncomeNoteChanged = onIncomeNoteChanged,
                    onClearIncomeForm = onClearIncomeForm,
                    onSubmitIncomeToAccount = onSubmitIncomeToAccount,
                    onTransferBetweenWallets = onTransferBetweenWallets,
                    onSetCreditCardPlannedAccount = onSetCreditCardPlannedAccount,
                    onSettleCreditCard = onSettleCreditCard,
                    onClearMoneyError = onClearMoneyError,
                    onOpenDebtManagement = onOpenDebtManagement,
                    onShowMessage = onShowMessage,
                    onFilterSelected = onTransactionFilterSelected,
                    onSearchQueryChanged = onTransactionSearchQueryChanged,
                    onDateFilterPresetSelected = onDateFilterPresetSelected,
                    onCustomDateRangeSelected = onCustomDateRangeSelected,
                    onUpdateTransaction = onUpdateTransaction,
                    onDeleteTransaction = onDeleteTransaction,
                    onLoadMore = onLoadMoreTransactions
                )

                DetailsTab.ANALYTICS -> AnalyticsPage(
                    state = state,
                    scrollState = analyticsScrollState,
                    onSelectPeriod = onSelectAnalyticsPeriod,
                    onStepPeriod = onStepAnalyticsPeriod,
                    onSelectViewMode = onSelectAnalyticsViewMode,
                    onOpenBudgetManagement = onOpenBudgetManagement
                )

                DetailsTab.PROFILE -> ProfilePage(
                    state = state,
                    menuScrollState = profileMenuScrollState,
                    hasNotificationPermission = hasNotificationPermission,
                    isBiometricAvailable = isBiometricAvailable,
                    onRequestNotificationPermission = onRequestNotificationPermission,
                    onOpenSubPage = onOpenProfileSubPage,
                    onSaveUserName = onSaveUserName,
                    onCurrencyChanged = onCurrencyChanged,
                    onPickProfileImage = onPickProfileImage,
                    onRemoveProfileImage = onRemoveProfileImage,
                    onAddAccount = onAddAccount,
                    onEditAccount = onEditAccount,
                    onAddCreditCardAccount = onAddCreditCardAccount,
                    onEditCreditCardAccount = onEditCreditCardAccount,
                    onSetDefaultAccount = onSetDefaultAccount,
                    onSetAccountActive = onSetAccountActive,
                    onMoveAccount = onMoveAccount,
                    onReorderAccounts = onReorderAccounts,
                    onDeleteAccount = onDeleteAccount,
                    onRequestDeleteAccount = onRequestDeleteAccount,
                    onDismissDeleteAccount = onDismissDeleteAccount,
                    onViewAccountDetails = onViewAccountDetails,
                    onLoadMoreAccountDetails = onLoadMoreAccountDetails,
                    onDismissAccountDetails = onDismissAccountDetails,
                    onAddDebtBorrowing = onAddDebtBorrowing,
                    onRecordDebtRepayment = onRecordDebtRepayment,
                    onDeleteDebtBorrowing = onDeleteDebtBorrowing,
                    onClearDebtError = onClearDebtError,
                    onAddRecurring = onAddRecurring,
                    onDeleteRecurring = onDeleteRecurring,
                    onSelectCategoryTab = onSelectCategoryTab,
                    onAddCategory = onAddCategory,
                    onEditCategory = onEditCategory,
                    onDeleteCategory = onDeleteCategory,
                    onSaveMonthlyBudget = onSaveMonthlyBudget,
                    onDeleteBudget = onDeleteBudget,
                    onVerifyCurrentPin = onVerifyCurrentPin,
                    onSetSecurityPin = onSetSecurityPin,
                    onRemoveSecurityPin = onRemoveSecurityPin,
                    onRequestBiometricToggle = onRequestBiometricToggle,
                    onSetAutoLockTimeoutMs = onSetAutoLockTimeoutMs,
                    onDeleteAllAppData = onDeleteAllAppData,
                    onExportBackup = onExportBackup,
                    onImportBackup = onImportBackup
                )
            }
        }
    }
}

private fun tabIcon(tab: DetailsTab): ImageVector = when (tab) {
    DetailsTab.MONEY -> Icons.Rounded.AccountBalanceWallet
    DetailsTab.ANALYTICS -> Icons.Rounded.BarChart
    DetailsTab.PROFILE -> Icons.Rounded.Person
}
