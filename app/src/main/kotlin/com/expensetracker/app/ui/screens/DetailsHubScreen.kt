package com.expensetracker.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.expensetracker.app.ui.state.AnalyticsViewMode
import com.expensetracker.app.ui.state.DetailsTab
import com.expensetracker.app.ui.state.MainUiState
import com.expensetracker.app.ui.state.SettingsSubPage
import com.expensetracker.app.ui.state.TransactionFilter
import com.expensetracker.app.ui.theme.ActionBlueBright
import com.expensetracker.app.ui.theme.ActionBlueContainer
import com.expensetracker.app.ui.theme.DarkOutline
import com.expensetracker.core.model.DateFilterPreset
import com.expensetracker.core.model.StatsPeriod
import com.expensetracker.core.model.Transaction
import com.expensetracker.core.model.TransactionType
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailsHubScreen(
    state: MainUiState,
    hasNotificationPermission: Boolean,
    onRequestNotificationPermission: () -> Unit,
    onSelectTab: (DetailsTab) -> Unit,
    onFlipToQuickAdd: () -> Unit,
    // Transactions callbacks
    onTransactionFilterSelected: (TransactionFilter) -> Unit,
    onTransactionSearchQueryChanged: (String) -> Unit,
    onDateFilterPresetSelected: (DateFilterPreset) -> Unit,
    onCustomDateRangeSelected: (LocalDate, LocalDate) -> Unit,
    onDeleteTransaction: (Transaction) -> Unit,
    onRefreshTransactions: () -> Unit,
    onLoadMoreTransactions: () -> Unit,
    // Add income callbacks
    onIncomeAmountChanged: (String) -> Unit,
    onIncomeSourceChanged: (String) -> Unit,
    onSubmitIncome: () -> Unit,
    // Analytics callbacks
    onSelectAnalyticsPeriod: (StatsPeriod) -> Unit,
    onStepAnalyticsPeriod: (Int) -> Unit,
    onSelectAnalyticsViewMode: (AnalyticsViewMode) -> Unit,
    // Settings callbacks
    onOpenSettingsSubPage: (SettingsSubPage) -> Unit,
    onNameChanged: (String) -> Unit,
    onPhoneChanged: (String) -> Unit,
    onCurrencyChanged: (String) -> Unit,
    onSaveProfile: () -> Unit,
    onSelectCategoryTab: (TransactionType) -> Unit,
    onAddCategory: (String, TransactionType) -> Unit,
    onEditCategory: (Long, String) -> Unit,
    onDeleteCategory: (Long) -> Unit,
    onSaveMonthlyBudget: (String?, String) -> Unit,
    onDeleteBudget: (Long) -> Unit,
    onExportBackup: () -> Unit,
    modifier: Modifier = Modifier
) {
    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .statusBarsPadding()
            .navigationBarsPadding(),
        containerColor = Color.Black,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = state.selectedDetailsTab.title,
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White
                        )
                        if (state.userSettings.userName.isNotBlank()) {
                            Text(
                                text = state.userSettings.userName,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = onFlipToQuickAdd,
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .size(40.dp)
                            .semantics { contentDescription = "Switch to quick expense view" },
                        colors = IconButtonDefaults.iconButtonColors(
                            containerColor = Color(0xFF141418),
                            contentColor = Color.White.copy(alpha = 0.85f)
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SwapHoriz,
                            contentDescription = "Flip view",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Black
                )
            )
        },
        bottomBar = {
            Column {
                HorizontalDivider(color = DarkOutline, thickness = 0.75.dp)
                NavigationBar(containerColor = Color(0xFF0A0A0C)) {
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
                            label = { Text(tab.navLabel) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = ActionBlueBright,
                                selectedTextColor = Color.White,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                indicatorColor = ActionBlueContainer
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
                .background(Color.Black)
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding()
        ) {
            when (state.selectedDetailsTab) {
                DetailsTab.TRANSACTIONS -> TransactionsPage(
                    state = state,
                    onFilterSelected = onTransactionFilterSelected,
                    onSearchQueryChanged = onTransactionSearchQueryChanged,
                    onDateFilterPresetSelected = onDateFilterPresetSelected,
                    onCustomDateRangeSelected = onCustomDateRangeSelected,
                    onDeleteTransaction = onDeleteTransaction,
                    onRefresh = onRefreshTransactions,
                    onLoadMore = onLoadMoreTransactions
                )

                DetailsTab.ADD_INCOME -> AddIncomePage(
                    state = state,
                    onAmountChanged = onIncomeAmountChanged,
                    onSourceChanged = onIncomeSourceChanged,
                    onSubmitIncome = onSubmitIncome
                )

                DetailsTab.ANALYTICS -> AnalyticsPage(
                    state = state,
                    onSelectPeriod = onSelectAnalyticsPeriod,
                    onStepPeriod = onStepAnalyticsPeriod,
                    onSelectViewMode = onSelectAnalyticsViewMode
                )

                DetailsTab.SETTINGS -> SettingsPage(
                    state = state,
                    hasNotificationPermission = hasNotificationPermission,
                    onRequestNotificationPermission = onRequestNotificationPermission,
                    onOpenSubPage = onOpenSettingsSubPage,
                    onNameChanged = onNameChanged,
                    onPhoneChanged = onPhoneChanged,
                    onCurrencyChanged = onCurrencyChanged,
                    onSaveProfile = onSaveProfile,
                    onSelectCategoryTab = onSelectCategoryTab,
                    onAddCategory = onAddCategory,
                    onEditCategory = onEditCategory,
                    onDeleteCategory = onDeleteCategory,
                    onSaveMonthlyBudget = onSaveMonthlyBudget,
                    onDeleteBudget = onDeleteBudget,
                    onExportBackup = onExportBackup
                )
            }
        }
    }
}

private fun tabIcon(tab: DetailsTab): ImageVector = when (tab) {
    DetailsTab.TRANSACTIONS -> Icons.AutoMirrored.Rounded.ReceiptLong
    DetailsTab.ADD_INCOME -> Icons.Rounded.AccountBalanceWallet
    DetailsTab.ANALYTICS -> Icons.Rounded.BarChart
    DetailsTab.SETTINGS -> Icons.Rounded.Settings
}
