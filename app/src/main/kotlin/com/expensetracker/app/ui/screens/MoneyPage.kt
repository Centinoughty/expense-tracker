package com.expensetracker.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.expensetracker.app.ui.components.AmountExpressionPreview
import com.expensetracker.app.ui.components.filterAmountFieldValue
import com.expensetracker.app.ui.components.formatCurrency
import com.expensetracker.app.ui.components.formatExpandedLocalDate
import com.expensetracker.app.ui.state.MainUiState
import com.expensetracker.app.ui.state.MainViewModel
import com.expensetracker.app.ui.state.TransactionFilter
import com.expensetracker.app.ui.theme.AccentBlue
import com.expensetracker.app.ui.theme.AccentBlueSoft
import com.expensetracker.app.ui.theme.AccentBlueText
import com.expensetracker.app.ui.theme.BorderSubtle
import com.expensetracker.app.ui.theme.DarkCardSurface
import com.expensetracker.app.ui.theme.DarkSurfaceElevated
import com.expensetracker.app.ui.theme.IncomeGreen
import com.expensetracker.app.ui.theme.TextMuted
import com.expensetracker.app.ui.theme.TextWhite
import com.expensetracker.core.analytics.AnalyticsCalculator
import com.expensetracker.core.analytics.CreditCardScheduleEvaluator
import com.expensetracker.core.model.Account
import com.expensetracker.core.model.DateFilterPreset
import com.expensetracker.core.model.Transaction
import com.expensetracker.core.model.TransactionType
import com.expensetracker.core.validation.AmountExpressionEvaluator
import com.expensetracker.core.validation.InputValidator
import com.expensetracker.core.validation.ValidationResult
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

private val SHORT_DATE_FMT = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH)
private val SEARCH_HINT_TERMS = listOf("name", "wallet", "category")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoneyPage(
    state: MainUiState,
    listState: LazyListState = rememberLazyListState(),
    showAllWallets: Boolean = false,
    onToggleShowAllWallets: () -> Unit = {},
    // Add money to wallet callbacks
    onIncomeAmountChanged: (String) -> Unit,
    onIncomeSourceChanged: (String) -> Unit,
    onIncomeNoteChanged: (String) -> Unit,
    onClearIncomeForm: () -> Unit,
    onSubmitIncomeToAccount: (Long, () -> Unit) -> Unit,
    // Wallet transfer callbacks
    onTransferBetweenWallets: (Long, Long, String, String?, () -> Unit) -> Unit,
    onSetCreditCardPlannedAccount: (Long, Long?) -> Unit,
    onSettleCreditCard: (Long, Long, String, String) -> Unit,
    onClearMoneyError: () -> Unit,
    onOpenDebtManagement: () -> Unit,
    onShowMessage: (String) -> Unit,
    // History callbacks
    onFilterSelected: (TransactionFilter) -> Unit,
    onSearchQueryChanged: (String) -> Unit,
    onDateFilterPresetSelected: (DateFilterPreset) -> Unit,
    onCustomDateRangeSelected: (LocalDate, LocalDate) -> Unit,
    onUpdateTransaction: (Transaction, String, Long, Long?, String, String, LocalDate, (String) -> Unit, () -> Unit) -> Unit,
    onDeleteTransaction: (Transaction) -> Unit,
    onLoadMore: () -> Unit,
    modifier: Modifier = Modifier
) {
    val currency = state.userSettings.currencySymbol
    val accounts = state.activeFundingAccounts
    val creditCards = state.activeCreditCards
    val visibleAccounts = if (showAllWallets || accounts.size <= 3) {
        accounts
    } else {
        accounts.take(3)
    }
    var selectedWalletForIncome by remember { mutableStateOf<Account?>(null) }
    var showTransferDialog by remember { mutableStateOf(false) }
    var selectedCardForPlan by remember { mutableStateOf<Account?>(null) }
    var selectedCardForSettle by remember { mutableStateOf<Account?>(null) }
    var editingTransactionTarget by remember { mutableStateOf<Transaction?>(null) }
    var pendingDelete by remember { mutableStateOf<Transaction?>(null) }
    var showCustomDatePicker by remember { mutableStateOf(false) }

    LaunchedEffect(listState, state.hasMoreTransactions, state.transactions.size) {
        snapshotFlow {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            val total = listState.layoutInfo.totalItemsCount
            total > 0 && lastVisible >= total - 3
        }
            .distinctUntilChanged()
            .collect { nearEnd ->
                if (nearEnd && state.hasMoreTransactions) {
                    onLoadMore()
                }
            }
    }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        // 1. Wallets / Profiles list (click any profile/wallet to add money; Transfer button top-right)
        item(key = "wallets_section") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Wallets",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextWhite
                    )
                    TextButton(
                        onClick = {
                            if (accounts.size < 2) {
                                onShowMessage("Create another wallet under Profile -> Manage Accounts to transfer")
                            } else {
                                onClearMoneyError()
                                showTransferDialog = true
                            }
                        },
                        modifier = Modifier.defaultMinSize(minHeight = 44.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SwapHoriz,
                            contentDescription = null,
                            tint = AccentBlueText,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Transfer",
                            style = MaterialTheme.typography.labelLarge,
                            color = AccentBlueText
                        )
                    }
                }

                if (visibleAccounts.isEmpty()) {
                    Text(
                        text = "No active regular wallets. Reactivate or add one in Profile -> Manage Accounts.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextMuted
                    )
                }

                visibleAccounts.forEach { account ->
                    WalletProfileCard(
                        account = account,
                        currencySymbol = currency,
                        onClick = {
                            onClearIncomeForm()
                            selectedWalletForIncome = account
                        }
                    )
                }

                if (accounts.size > 3) {
                    TextButton(
                        onClick = onToggleShowAllWallets,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 44.dp)
                    ) {
                        Text(
                            text = if (showAllWallets) "Show Less" else "See All (${accounts.size})",
                            style = MaterialTheme.typography.labelLarge,
                            color = AccentBlueText
                        )
                    }
                }

                // Credit Cards section (Limit, billing/settlement cycle, readiness plan, settle)
                if (creditCards.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Credit Cards",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextWhite
                    )
                    val totalWalletBalance = accounts.fold(BigDecimal.ZERO) { acc, wallet ->
                        acc.add(wallet.balance)
                    }
                    val today = remember { LocalDate.now() }
                    creditCards.forEach { card ->
                        CreditCardSummaryCard(
                            card = card,
                            fundingAccounts = accounts,
                            totalWalletBalance = totalWalletBalance,
                            currencySymbol = currency,
                            today = today,
                            onPlanClick = { selectedCardForPlan = card },
                            onSettleClick = {
                                if (accounts.isEmpty()) {
                                    onShowMessage("Add or activate a regular wallet to settle this card")
                                } else {
                                    selectedCardForSettle = card
                                }
                            }
                        )
                    }
                }

                // Debt Account link card -> dedicated Debt Management section
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(onClick = onOpenDebtManagement),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = DarkCardSurface),
                    border = BorderStroke(1.dp, BorderSubtle),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Debt Management",
                                style = MaterialTheme.typography.labelLarge,
                                color = AccentBlueText
                            )
                            Text(
                                text = "Record borrowings, lendings & repayments",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = formatCurrency(state.debtAccount.balance, currency),
                                style = MaterialTheme.typography.labelLarge,
                                color = TextWhite,
                                maxLines = 1,
                                softWrap = false
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = "Open Debt Management",
                                tint = AccentBlueText
                            )
                        }
                    }
                }
            }
        }

        // 2. Transaction history controls section
        item(key = "history_controls_section") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = "Transaction History",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Medium),
                    color = TextWhite
                )

                if (state.isLoadingTransactions) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = AccentBlue
                    )
                }

                OutlinedTextField(
                    value = state.transactionSearchQuery,
                    onValueChange = onSearchQueryChanged,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 52.dp),
                    placeholder = {
                        AnimatedSearchPlaceholder()
                    },
                    leadingIcon = {
                        Icon(Icons.Rounded.Search, contentDescription = null)
                    },
                    trailingIcon = {
                        if (state.transactionSearchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchQueryChanged("") }) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Clear search",
                                    tint = TextMuted
                                )
                            }
                        }
                    },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = TextWhite),
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedBorderColor = BorderSubtle,
                        focusedBorderColor = AccentBlue,
                        unfocusedContainerColor = DarkCardSurface,
                        focusedContainerColor = DarkCardSurface
                    )
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TransactionFilter.entries.forEach { filter ->
                        FilterChip(
                            selected = state.transactionFilter == filter,
                            onClick = { onFilterSelected(filter) },
                            modifier = Modifier.defaultMinSize(minHeight = 44.dp),
                            shape = RoundedCornerShape(12.dp),
                            label = {
                                Text(
                                    text = filter.label,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AccentBlueSoft,
                                selectedLabelColor = TextWhite
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = state.transactionFilter == filter,
                                borderColor = BorderSubtle,
                                selectedBorderColor = AccentBlue
                            )
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DateFilterPreset.entries.forEach { preset ->
                        val isSelected = state.dateFilterPreset == preset
                        val label = if (preset == DateFilterPreset.CUSTOM &&
                            isSelected &&
                            state.customStartDate != null &&
                            state.customEndDate != null
                        ) {
                            "${SHORT_DATE_FMT.format(state.customStartDate)} – ${SHORT_DATE_FMT.format(state.customEndDate)}"
                        } else {
                            preset.label
                        }
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                if (preset == DateFilterPreset.CUSTOM) {
                                    showCustomDatePicker = true
                                } else {
                                    onDateFilterPresetSelected(preset)
                                }
                            },
                            modifier = Modifier.defaultMinSize(minHeight = 44.dp),
                            shape = RoundedCornerShape(12.dp),
                            leadingIcon = if (preset == DateFilterPreset.CUSTOM) {
                                {
                                    Icon(
                                        imageVector = Icons.Rounded.CalendarMonth,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            } else {
                                null
                            },
                            label = {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AccentBlueSoft,
                                selectedLabelColor = TextWhite
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = isSelected,
                                borderColor = BorderSubtle,
                                selectedBorderColor = AccentBlue
                            )
                        )
                    }
                }
            }
        }

        val txItems = state.transactions
        if (txItems.isEmpty() && !state.isLoadingTransactions) {
            item(key = "empty_history") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 40.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No transactions yet",
                        style = MaterialTheme.typography.bodyLarge,
                        color = TextMuted
                    )
                }
            }
        } else {
            val zoneId = ZoneId.systemDefault()
            val groupedByDate = LinkedHashMap<LocalDate, MutableList<Transaction>>()
            for (tx in txItems) {
                val day = tx.createdAt.atZone(zoneId).toLocalDate()
                groupedByDate.getOrPut(day) { mutableListOf() }.add(tx)
            }
            groupedByDate.forEach { (date, dayTransactions) ->
                item(key = "date_header_$date") {
                    TransactionDateHeader(date = date)
                }
                items(dayTransactions, key = { it.id }) { tx ->
                    TransactionTableRow(
                        transaction = tx,
                        currencySymbol = currency,
                        onEditClick = { editingTransactionTarget = tx },
                        onDeleteClick = { pendingDelete = tx }
                    )
                }
            }

            if (state.isLoadingMoreTransactions) {
                item(key = "loading_more") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = AccentBlue,
                            strokeWidth = 2.dp
                        )
                    }
                }
            } else if (state.hasMoreTransactions) {
                item(key = "load_more_btn") {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        TextButton(
                            onClick = onLoadMore,
                            modifier = Modifier.defaultMinSize(minHeight = 44.dp)
                        ) {
                            Text(
                                text = "Load more",
                                style = MaterialTheme.typography.labelLarge,
                                color = AccentBlueText
                            )
                        }
                    }
                }
            }
        }
    }

    selectedWalletForIncome?.let { targetWallet ->
        AddMoneyToWalletDialog(
            wallet = targetWallet,
            currency = currency,
            state = state,
            onAmountChanged = onIncomeAmountChanged,
            onSourceChanged = onIncomeSourceChanged,
            onNoteChanged = onIncomeNoteChanged,
            onDismiss = { selectedWalletForIncome = null },
            onSubmit = {
                onSubmitIncomeToAccount(targetWallet.id) {
                    selectedWalletForIncome = null
                }
            }
        )
    }

    if (showTransferDialog && accounts.size >= 2) {
        TransferBetweenWalletsDialog(
            accounts = accounts,
            currency = currency,
            errorMessage = state.moneyError,
            onDismiss = {
                onClearMoneyError()
                showTransferDialog = false
            },
            onConfirmTransfer = { fromId, toId, rawAmount, rawNote ->
                onTransferBetweenWallets(fromId, toId, rawAmount, rawNote) {
                    showTransferDialog = false
                }
            }
        )
    }

    if (showCustomDatePicker) {
        val dateRangePickerState = rememberDateRangePickerState()
        DatePickerDialog(
            onDismissRequest = { showCustomDatePicker = false },
            confirmButton = {
                TextButton(
                    enabled = dateRangePickerState.selectedStartDateMillis != null,
                    modifier = Modifier.defaultMinSize(minHeight = 44.dp),
                    onClick = {
                        val startMs = dateRangePickerState.selectedStartDateMillis
                        val endMs = dateRangePickerState.selectedEndDateMillis ?: startMs
                        if (startMs != null && endMs != null) {
                            val startDate = Instant.ofEpochMilli(startMs)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                            val endDate = Instant.ofEpochMilli(endMs)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                            onCustomDateRangeSelected(startDate, endDate)
                        }
                        showCustomDatePicker = false
                    }
                ) {
                    Text("Apply", style = MaterialTheme.typography.labelLarge, color = AccentBlueText)
                }
            },
            dismissButton = {
                TextButton(
                    modifier = Modifier.defaultMinSize(minHeight = 44.dp),
                    onClick = { showCustomDatePicker = false }
                ) {
                    Text("Cancel", style = MaterialTheme.typography.labelLarge, color = TextMuted)
                }
            }
        ) {
            DateRangePicker(
                state = dateRangePickerState,
                title = {
                    Text(
                        text = "Select Date Range",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.padding(start = 24.dp, top = 16.dp)
                    )
                },
                modifier = Modifier.height(460.dp)
            )
        }
    }

    selectedCardForPlan?.let { cardRef ->
        val latestCard = creditCards.firstOrNull { it.id == cardRef.id } ?: cardRef
        CreditCardSettlementPlanDialog(
            card = latestCard,
            fundingAccounts = accounts,
            currency = currency,
            onSelectPlannedAccount = { plannedId ->
                onSetCreditCardPlannedAccount(latestCard.id, plannedId)
            },
            onOpenSettle = {
                selectedCardForPlan = null
                if (accounts.isEmpty()) {
                    onShowMessage("Add or activate a regular wallet to settle this card")
                } else {
                    selectedCardForSettle = latestCard
                }
            },
            onDismiss = { selectedCardForPlan = null }
        )
    }

    selectedCardForSettle?.let { cardRef ->
        val latestCard = creditCards.firstOrNull { it.id == cardRef.id } ?: cardRef
        SettleCreditCardDialog(
            card = latestCard,
            fundingAccounts = accounts,
            currency = currency,
            onDismiss = { selectedCardForSettle = null },
            onConfirm = { fromAccountId, rawAmount, rawNote ->
                onSettleCreditCard(latestCard.id, fromAccountId, rawAmount, rawNote)
                selectedCardForSettle = null
            }
        )
    }

    editingTransactionTarget?.let { targetTx ->
        val isDebtEntry = targetTx.type == TransactionType.DEBT_REPAYMENT ||
            targetTx.type == TransactionType.DEBT_LENDING ||
            targetTx.type == TransactionType.DEBT_COLLECTION ||
            targetTx.type == TransactionType.DEBT_BORROWING

        if (isDebtEntry) {
            AlertDialog(
                onDismissRequest = { editingTransactionTarget = null },
                containerColor = DarkCardSurface,
                title = {
                    Text("Managed in Debt", style = MaterialTheme.typography.titleLarge, color = TextWhite)
                },
                text = {
                    Text(
                        text = "Debt borrowings, lendings, and repayments are tracked inside Debt Management so balances stay in sync.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextMuted
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            editingTransactionTarget = null
                            onOpenDebtManagement()
                        },
                        modifier = Modifier.defaultMinSize(minHeight = 44.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AccentBlue)
                    ) {
                        Text("Open Debt", style = MaterialTheme.typography.labelLarge, color = Color.White)
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { editingTransactionTarget = null },
                        modifier = Modifier.defaultMinSize(minHeight = 44.dp)
                    ) {
                        Text("Close", style = MaterialTheme.typography.labelLarge, color = TextMuted)
                    }
                }
            )
        } else {
            EditTransactionDialog(
                transaction = targetTx,
                state = state,
                currency = currency,
                onDismiss = { editingTransactionTarget = null },
                onSave = { rawAmount, accId, targetAccId, rawTag, rawNote, newDate, onError ->
                    onUpdateTransaction(
                        targetTx,
                        rawAmount,
                        accId,
                        targetAccId,
                        rawTag,
                        rawNote,
                        newDate,
                        onError
                    ) {
                        editingTransactionTarget = null
                    }
                }
            )
        }
    }

    pendingDelete?.let { tx ->
        val label = when (tx.type) {
            TransactionType.TRANSFER -> "Transfer (${tx.tagOrSource.orEmpty()})"
            TransactionType.CREDIT_CARD_SETTLEMENT -> "Card Bill (${tx.accountShortName} -> ${tx.targetAccountShortName ?: "?"})"
            TransactionType.DEBT_REPAYMENT,
            TransactionType.DEBT_LENDING,
            TransactionType.DEBT_COLLECTION,
            TransactionType.DEBT_BORROWING -> tx.tagOrSource?.takeIf { it.isNotBlank() } ?: "Debt Entry"
            else -> tx.tagOrSource?.takeIf { it.isNotBlank() } ?: "Unknown"
        }
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = DarkCardSurface,
            title = {
                Text("Delete transaction?", style = MaterialTheme.typography.titleLarge, color = TextWhite)
            },
            text = {
                Text(
                    text = "Remove $label (${formatCurrency(tx.amount, currency)})?",
                    style = MaterialTheme.typography.bodyLarge,
                    color = TextMuted
                )
            },
            confirmButton = {
                TextButton(
                    modifier = Modifier.defaultMinSize(minHeight = 44.dp),
                    onClick = {
                        onDeleteTransaction(tx)
                        pendingDelete = null
                    }
                ) {
                    Text("Delete", style = MaterialTheme.typography.labelLarge, color = AccentBlueText)
                }
            },
            dismissButton = {
                TextButton(
                    modifier = Modifier.defaultMinSize(minHeight = 44.dp),
                    onClick = { pendingDelete = null }
                ) {
                    Text("Cancel", style = MaterialTheme.typography.labelLarge, color = TextMuted)
                }
            }
        )
    }
}

@Composable
private fun WalletProfileCard(
    account: Account,
    currencySymbol: String,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = DarkCardSurface),
        border = BorderStroke(1.dp, BorderSubtle),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(DarkSurfaceElevated)
                        .border(1.dp, BorderSubtle, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = account.serialNumber.toString(),
                        style = MaterialTheme.typography.labelLarge,
                        color = TextWhite
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = account.name,
                            style = MaterialTheme.typography.bodyLarge,
                            color = TextWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Text(
                            text = account.shortName,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextMuted,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Text(
                        text = "Tap to add money",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Text(
                text = formatCurrency(account.balance, currencySymbol),
                style = MaterialTheme.typography.labelLarge,
                color = TextWhite,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun AddMoneyToWalletDialog(
    wallet: Account,
    currency: String,
    state: MainUiState,
    onAmountChanged: (String) -> Unit,
    onSourceChanged: (String) -> Unit,
    onNoteChanged: (String) -> Unit,
    onDismiss: () -> Unit,
    onSubmit: () -> Unit
) {
    val focusManager = LocalFocusManager.current
    var amountSelection by remember { mutableStateOf(TextRange.Zero) }
    var sourceSelection by remember { mutableStateOf(TextRange.Zero) }

    LaunchedEffect(state.incomeAmountInput) {
        amountSelection = if (state.incomeAmountInput.isEmpty()) {
            TextRange.Zero
        } else {
            TextRange(
                amountSelection.start.coerceIn(0, state.incomeAmountInput.length),
                amountSelection.end.coerceIn(0, state.incomeAmountInput.length)
            )
        }
    }

    LaunchedEffect(state.incomeSourceInput) {
        sourceSelection = if (state.incomeSourceInput.isEmpty()) {
            TextRange.Zero
        } else {
            TextRange(
                sourceSelection.start.coerceIn(0, state.incomeSourceInput.length),
                sourceSelection.end.coerceIn(0, state.incomeSourceInput.length)
            )
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DarkCardSurface,
        title = {
            Column {
                Text(
                    text = "Add Money",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextWhite
                )
                Text(
                    text = "${wallet.serialNumber}. ${wallet.name} (${wallet.shortName})",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = TextFieldValue(
                        text = state.incomeAmountInput,
                        selection = amountSelection
                    ),
                    onValueChange = { newValue ->
                        val updated = filterAmountFieldValue(newValue, state.incomeAmountInput)
                        amountSelection = updated.selection
                        onAmountChanged(updated.text)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Amount ($currency)", style = MaterialTheme.typography.bodyMedium) },
                    placeholder = { Text("0.00", style = MaterialTheme.typography.bodyLarge) },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = TextWhite),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Next
                    ),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AccentBlue,
                        unfocusedBorderColor = BorderSubtle
                    )
                )

                AmountExpressionPreview(
                    rawInput = state.incomeAmountInput,
                    currencySymbol = currency,
                    onApplyEvaluated = { evaluatedText ->
                        amountSelection = TextRange(evaluatedText.length)
                        onAmountChanged(evaluatedText)
                    }
                )

                OutlinedTextField(
                    value = TextFieldValue(
                        text = state.incomeSourceInput,
                        selection = sourceSelection
                    ),
                    onValueChange = { newValue ->
                        val formatted = InputValidator.formatCategoryLiveInput(newValue.text)
                        val cursor = if (formatted != newValue.text) {
                            formatted.length
                        } else {
                            newValue.selection.start.coerceIn(0, formatted.length)
                        }
                        sourceSelection = TextRange(cursor)
                        onSourceChanged(newValue.text)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Category (optional)", style = MaterialTheme.typography.bodyMedium) },
                    placeholder = { Text("salary, top-up", style = MaterialTheme.typography.bodyLarge) },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = TextWhite),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        imeAction = ImeAction.Next
                    ),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AccentBlue,
                        unfocusedBorderColor = BorderSubtle
                    )
                )

                val trimmedCategory = state.incomeSourceInput.trim()
                val matchedCategory = state.incomeCategories.firstOrNull {
                    it.name.equals(trimmedCategory, ignoreCase = true)
                }
                val inlineSuggestions = when {
                    trimmedCategory.isEmpty() -> state.incomeCategories.map { it.name }
                    matchedCategory != null -> listOf(matchedCategory.name)
                    else -> state.incomeSourceSuggestions
                }

                if (inlineSuggestions.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        inlineSuggestions.forEach { suggestion ->
                            val isSelected = trimmedCategory.equals(suggestion, ignoreCase = true)
                            Surface(
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 44.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        val next = if (isSelected) "" else suggestion
                                        sourceSelection = TextRange(next.length)
                                        onSourceChanged(next)
                                    },
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected || trimmedCategory.isNotEmpty()) {
                                    AccentBlueSoft
                                } else {
                                    Color.Transparent
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelected || trimmedCategory.isNotEmpty()) AccentBlue else BorderSubtle
                                )
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = suggestion,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextWhite
                                    )
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = state.incomeNoteInput,
                    onValueChange = onNoteChanged,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Note (optional)", style = MaterialTheme.typography.bodyMedium) },
                    placeholder = { Text("e.g. client bonus, refund", style = MaterialTheme.typography.bodyLarge) },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = TextWhite),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            focusManager.clearFocus()
                            onSubmit()
                        }
                    ),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AccentBlue,
                        unfocusedBorderColor = BorderSubtle
                    )
                )

                AnimatedVisibility(visible = state.incomeError != null) {
                    Text(
                        text = state.incomeError.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = AccentBlueText
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    focusManager.clearFocus()
                    onSubmit()
                },
                enabled = !state.isSubmittingIncome,
                modifier = Modifier.defaultMinSize(minHeight = 44.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = AccentBlue)
            ) {
                Text("Add Money", style = MaterialTheme.typography.labelLarge, color = Color.White)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.defaultMinSize(minHeight = 44.dp)
            ) {
                Text("Cancel", style = MaterialTheme.typography.labelLarge, color = TextMuted)
            }
        }
    )
}

@Composable
private fun TransferBetweenWalletsDialog(
    accounts: List<Account>,
    currency: String,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onConfirmTransfer: (Long, Long, String, String?) -> Unit
) {
    val focusManager = LocalFocusManager.current
    var fromId by remember { mutableLongStateOf(accounts.first().id) }
    var toId by remember {
        mutableLongStateOf(accounts.firstOrNull { it.id != accounts.first().id }?.id ?: accounts.first().id)
    }
    var amountInput by remember { mutableStateOf("") }
    var amountSelection by remember { mutableStateOf(TextRange.Zero) }
    var noteInput by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DarkCardSurface,
        title = {
            Text("Transfer Money", style = MaterialTheme.typography.titleLarge, color = TextWhite)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("From Wallet", style = MaterialTheme.typography.bodyMedium, color = TextMuted)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    accounts.forEach { acc ->
                        val selected = acc.id == fromId
                        FilterChip(
                            selected = selected,
                            onClick = {
                                val previousFrom = fromId
                                fromId = acc.id
                                if (toId == acc.id) {
                                    toId = previousFrom
                                }
                            },
                            modifier = Modifier.defaultMinSize(minHeight = 44.dp),
                            shape = RoundedCornerShape(10.dp),
                            label = {
                                Text("${acc.serialNumber}. ${acc.shortName}", style = MaterialTheme.typography.bodyMedium, maxLines = 1, softWrap = false)
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AccentBlueSoft,
                                selectedLabelColor = TextWhite
                            )
                        )
                    }
                }

                Text("To Wallet", style = MaterialTheme.typography.bodyMedium, color = TextMuted)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    accounts.forEach { acc ->
                        val selected = acc.id == toId
                        FilterChip(
                            selected = selected,
                            onClick = {
                                val previousTo = toId
                                toId = acc.id
                                if (fromId == acc.id) {
                                    fromId = previousTo
                                }
                            },
                            modifier = Modifier.defaultMinSize(minHeight = 44.dp),
                            shape = RoundedCornerShape(10.dp),
                            label = {
                                Text("${acc.serialNumber}. ${acc.shortName}", style = MaterialTheme.typography.bodyMedium, maxLines = 1, softWrap = false)
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AccentBlueSoft,
                                selectedLabelColor = TextWhite
                            )
                        )
                    }
                }

                OutlinedTextField(
                    value = TextFieldValue(
                        text = amountInput,
                        selection = amountSelection
                    ),
                    onValueChange = { newValue ->
                        val updated = filterAmountFieldValue(newValue, amountInput)
                        amountInput = updated.text
                        amountSelection = updated.selection
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Amount ($currency)", style = MaterialTheme.typography.bodyMedium) },
                    placeholder = { Text("0.00", style = MaterialTheme.typography.bodyLarge) },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = TextWhite),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Next
                    ),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AccentBlue,
                        unfocusedBorderColor = BorderSubtle
                    )
                )

                AmountExpressionPreview(
                    rawInput = amountInput,
                    currencySymbol = currency,
                    onApplyEvaluated = { evaluatedText ->
                        amountInput = evaluatedText
                        amountSelection = TextRange(evaluatedText.length)
                    }
                )

                OutlinedTextField(
                    value = noteInput,
                    onValueChange = { noteInput = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Note (optional)", style = MaterialTheme.typography.bodyMedium) },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = TextWhite),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Done
                    ),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AccentBlue,
                        unfocusedBorderColor = BorderSubtle
                    )
                )

                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = AccentBlueText
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    focusManager.clearFocus()
                    onConfirmTransfer(fromId, toId, amountInput, noteInput)
                },
                modifier = Modifier.defaultMinSize(minHeight = 44.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = AccentBlue)
            ) {
                Text("Transfer", style = MaterialTheme.typography.labelLarge, color = Color.White)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.defaultMinSize(minHeight = 44.dp)
            ) {
                Text("Cancel", style = MaterialTheme.typography.labelLarge, color = TextMuted)
            }
        }
    )
}

@Composable
private fun AnimatedSearchPlaceholder() {
    var step by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1500L)
            step += 1
        }
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = "Search by ",
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1,
            softWrap = false
        )
        AnimatedContent(
            targetState = step,
            modifier = Modifier
                .weight(1f)
                .clipToBounds(),
            contentAlignment = Alignment.CenterStart,
            transitionSpec = {
                (slideInVertically(
                    animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
                ) { height -> height } + fadeIn(
                    animationSpec = tween(durationMillis = 180)
                )).togetherWith(
                    slideOutVertically(
                        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
                    ) { height -> -height } + fadeOut(
                        animationSpec = tween(durationMillis = 180)
                    )
                ).using(SizeTransform(clip = true))
            },
            label = "searchHintCycle"
        ) { currentStep ->
            Text(
                text = SEARCH_HINT_TERMS[currentStep % SEARCH_HINT_TERMS.size],
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun TransactionDateHeader(date: LocalDate) {
    Text(
        text = formatExpandedLocalDate(date),
        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
        color = TextMuted,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp, bottom = 2.dp)
    )
}

@Composable
private fun TransactionTableRow(
    transaction: Transaction,
    currencySymbol: String,
    onEditClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val isTransfer = transaction.type == TransactionType.TRANSFER
    val isCardSettlement = transaction.type == TransactionType.CREDIT_CARD_SETTLEMENT

    val serialLabel = if (isTransfer || isCardSettlement) {
        "${transaction.accountSerialNumber}→${transaction.targetAccountSerialNumber ?: "?"}"
    } else {
        transaction.accountSerialNumber.toString()
    }

    val primaryLabel = when (transaction.type) {
        TransactionType.TRANSFER -> {
            val route = "${transaction.accountShortName} → ${transaction.targetAccountShortName ?: "?"}"
            "Transfer · $route"
        }
        TransactionType.CREDIT_CARD_SETTLEMENT -> {
            val route = "${transaction.accountShortName} → ${transaction.targetAccountShortName ?: "?"}"
            "Card Bill · $route"
        }
        TransactionType.DEBT_REPAYMENT,
        TransactionType.DEBT_LENDING,
        TransactionType.DEBT_COLLECTION,
        TransactionType.DEBT_BORROWING -> {
            transaction.tagOrSource?.takeIf { it.isNotBlank() } ?: "Debt"
        }
        else -> {
            transaction.tagOrSource?.takeIf { it.isNotBlank() } ?: "Unknown"
        }
    }

    val subtitleNote = transaction.note?.takeIf { it.isNotBlank() }

    val formattedAmount = when (transaction.type) {
        TransactionType.INCOME -> "+${formatCurrency(transaction.amount, currencySymbol)}"
        TransactionType.EXPENSE -> formatCurrency(transaction.amount, currencySymbol)
        TransactionType.TRANSFER -> "⇄ ${formatCurrency(transaction.amount, currencySymbol)}"
        TransactionType.CREDIT_CARD_SETTLEMENT,
        TransactionType.DEBT_REPAYMENT,
        TransactionType.DEBT_LENDING ->
            "-${formatCurrency(transaction.amount, currencySymbol)}"
        TransactionType.DEBT_COLLECTION,
        TransactionType.DEBT_BORROWING ->
            "+${formatCurrency(transaction.amount, currencySymbol)}"
    }

    val amountColor = when (transaction.type) {
        TransactionType.INCOME -> IncomeGreen
        TransactionType.EXPENSE -> TextWhite
        TransactionType.TRANSFER,
        TransactionType.CREDIT_CARD_SETTLEMENT,
        TransactionType.DEBT_REPAYMENT,
        TransactionType.DEBT_LENDING,
        TransactionType.DEBT_COLLECTION,
        TransactionType.DEBT_BORROWING -> AccentBlueText
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 44.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onEditClick)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Profile serial number (sl.no) icon
        Box(
            modifier = Modifier
                .defaultMinSize(minWidth = 32.dp, minHeight = 32.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (isTransfer || isCardSettlement) AccentBlueSoft else DarkCardSurface)
                .border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
                .padding(horizontal = 6.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = serialLabel,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = if (isTransfer || isCardSettlement) AccentBlueText else TextMuted,
                maxLines = 1,
                softWrap = false
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = primaryLabel,
                style = MaterialTheme.typography.bodyLarge,
                color = TextWhite,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitleNote != null) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitleNote,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Text(
            text = formattedAmount,
            style = MaterialTheme.typography.labelLarge,
            color = amountColor,
            maxLines = 1,
            softWrap = false
        )

        IconButton(
            onClick = onDeleteClick,
            modifier = Modifier.size(44.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.DeleteOutline,
                contentDescription = "Delete transaction",
                tint = TextMuted
            )
        }
    }
}

@Composable
private fun CreditCardSummaryCard(
    card: Account,
    fundingAccounts: List<Account>,
    totalWalletBalance: BigDecimal,
    currencySymbol: String,
    today: LocalDate,
    onPlanClick: () -> Unit,
    onSettleClick: () -> Unit
) {
    val limit = card.creditLimit ?: BigDecimal.ZERO
    val used = card.balance.coerceAtLeast(BigDecimal.ZERO)
    val available = card.availableCredit ?: BigDecimal.ZERO
    val utilization = if (limit > BigDecimal.ZERO) {
        used.divide(limit, 4, RoundingMode.HALF_UP).toFloat().coerceIn(0f, 1f)
    } else {
        0f
    }
    val billingDay = card.billingDay ?: 1
    val settlementDay = card.settlementDay ?: 1
    val cycleDates = remember(billingDay, settlementDay, today) {
        CreditCardScheduleEvaluator.resolveCycleDates(billingDay, settlementDay, today)
    }
    val daysUntilDue = ChronoUnit.DAYS.between(today, cycleDates.settlementDate).toInt()
    val plannedAccount = card.plannedSettlementAccountId?.let { id ->
        fundingAccounts.firstOrNull { it.id == id }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onPlanClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = DarkCardSurface),
        border = BorderStroke(1.dp, BorderSubtle),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header row: Serial # badge, Name + ShortName, Used / Limit
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(AccentBlueSoft)
                            .border(1.dp, BorderSubtle, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = card.serialNumber.toString(),
                            style = MaterialTheme.typography.labelLarge,
                            color = AccentBlueText
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = card.name,
                                style = MaterialTheme.typography.bodyLarge,
                                color = TextWhite,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Text(
                                text = card.shortName,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextMuted,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        Text(
                            text = "Avl ${formatCurrency(available, currencySymbol)} of ${formatCurrency(limit, currencySymbol)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = formatCurrency(used, currencySymbol),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (used > BigDecimal.ZERO) TextWhite else IncomeGreen,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = "Used",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextMuted,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            // Credit utilization bar
            LinearProgressIndicator(
                progress = { utilization },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = if (utilization >= 0.85f) MaterialTheme.colorScheme.error else AccentBlue,
                trackColor = DarkSurfaceElevated
            )

            // Billing & Settlement date + 3/2/1 day urgency badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Bill ${cycleDates.billingDate.format(SHORT_DATE_FMT)} · Due ${cycleDates.settlementDate.format(SHORT_DATE_FMT)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextMuted
                )
                if (used > BigDecimal.ZERO && daysUntilDue in 0..3) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (daysUntilDue <= 1) {
                            MaterialTheme.colorScheme.error.copy(alpha = 0.16f)
                        } else {
                            AccentBlueSoft
                        }
                    ) {
                        val badgeLabel = when (daysUntilDue) {
                            0 -> "Due today"
                            1 -> "Due tomorrow"
                            else -> "Due in $daysUntilDue days"
                        }
                        Text(
                            text = badgeLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (daysUntilDue <= 1) MaterialTheme.colorScheme.error else AccentBlueText,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Settlement plan readiness summary
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = DarkSurfaceElevated,
                border = BorderStroke(1.dp, BorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                val (planText, planColor) = when {
                    used <= BigDecimal.ZERO && plannedAccount != null ->
                        "Plan: ${plannedAccount.name} · No balance due" to IncomeGreen
                    used <= BigDecimal.ZERO ->
                        "No unsettled balance · Tap Plan to link wallet" to TextMuted
                    plannedAccount != null -> {
                        val diff = plannedAccount.balance.subtract(used)
                        if (diff >= BigDecimal.ZERO) {
                            "Plan (${plannedAccount.shortName}): Ready · ${formatCurrency(plannedAccount.balance, currencySymbol)} avail" to IncomeGreen
                        } else {
                            val shortfall = diff.abs()
                            "Plan (${plannedAccount.shortName}): Short by ${formatCurrency(shortfall, currencySymbol)}" to MaterialTheme.colorScheme.error
                        }
                    }
                    else -> {
                        if (totalWalletBalance >= used) {
                            "Plan unassigned · Wallets hold ${formatCurrency(totalWalletBalance, currencySymbol)}" to AccentBlueText
                        } else {
                            val shortfall = used.subtract(totalWalletBalance)
                            "Plan unassigned · Short ${formatCurrency(shortfall, currencySymbol)} across wallets" to MaterialTheme.colorScheme.error
                        }
                    }
                }
                Text(
                    text = planText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = planColor,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                )
            }

            // Actions: Settlement Plan & Settle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TextButton(
                    onClick = onPlanClick,
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 44.dp)
                ) {
                    Text("Settlement Plan", style = MaterialTheme.typography.labelLarge, color = AccentBlueText)
                }
                Button(
                    onClick = onSettleClick,
                    enabled = used > BigDecimal.ZERO,
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 44.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AccentBlue,
                        contentColor = TextWhite,
                        disabledContainerColor = DarkSurfaceElevated,
                        disabledContentColor = TextMuted
                    )
                ) {
                    Text(
                        text = if (used > BigDecimal.ZERO) "Settle" else "Settled",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

@Composable
private fun CreditCardSettlementPlanDialog(
    card: Account,
    fundingAccounts: List<Account>,
    currency: String,
    onSelectPlannedAccount: (Long?) -> Unit,
    onOpenSettle: () -> Unit,
    onDismiss: () -> Unit
) {
    val used = card.balance.coerceAtLeast(BigDecimal.ZERO)
    val limit = card.creditLimit ?: BigDecimal.ZERO
    val today = remember { LocalDate.now() }
    val cycleDates = remember(card.billingDay, card.settlementDay, today) {
        CreditCardScheduleEvaluator.resolveCycleDates(
            billingDay = card.billingDay ?: 1,
            settlementDay = card.settlementDay ?: 1,
            today = today
        )
    }
    val totalFundingBalance = fundingAccounts.fold(BigDecimal.ZERO) { acc, wallet ->
        acc.add(wallet.balance)
    }
    val plannedAccount = card.plannedSettlementAccountId?.let { id ->
        fundingAccounts.firstOrNull { it.id == id }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DarkCardSurface,
        title = {
            Text("${card.name} · Settlement Plan", style = MaterialTheme.typography.titleLarge, color = TextWhite)
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = DarkSurfaceElevated,
                    border = BorderStroke(1.dp, BorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Unsettled: ${formatCurrency(used, currency)} of ${formatCurrency(limit, currency)}",
                            style = MaterialTheme.typography.bodyLarge,
                            color = TextWhite
                        )
                        Text(
                            text = "Available Credit: ${formatCurrency(card.availableCredit ?: BigDecimal.ZERO, currency)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextMuted
                        )
                        Text(
                            text = "Billing: ${cycleDates.billingDate.format(SHORT_DATE_FMT)} · Settlement Due: ${cycleDates.settlementDate.format(SHORT_DATE_FMT)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = AccentBlueText
                        )
                    }
                }

                Text(
                    text = "Planned Settlement Account",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextWhite
                )

                if (fundingAccounts.isEmpty()) {
                    Text(
                        text = "No active regular wallets available. Create or reactivate one in Profile -> Manage Accounts.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextMuted
                    )
                } else {
                    fundingAccounts.forEach { wallet ->
                        val isPlanned = wallet.id == card.plannedSettlementAccountId
                        val canCover = wallet.balance >= used
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    onSelectPlannedAccount(if (isPlanned) null else wallet.id)
                                },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isPlanned) AccentBlueSoft else DarkSurfaceElevated,
                            border = BorderStroke(1.dp, if (isPlanned) AccentBlue else BorderSubtle)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${wallet.serialNumber}. ${wallet.name}",
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = TextWhite,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val coverageText = when {
                                        used <= BigDecimal.ZERO -> "Balance ${formatCurrency(wallet.balance, currency)}"
                                        canCover -> "Covers 100% (leftover ${formatCurrency(wallet.balance.subtract(used), currency)})"
                                        else -> "Short by ${formatCurrency(used.subtract(wallet.balance), currency)}"
                                    }
                                    Text(
                                        text = coverageText,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = when {
                                            used <= BigDecimal.ZERO -> TextMuted
                                            canCover -> IncomeGreen
                                            else -> TextMuted
                                        }
                                    )
                                }
                                Text(
                                    text = if (isPlanned) "Planned" else formatCurrency(wallet.balance, currency),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (isPlanned) AccentBlueText else TextWhite
                                )
                            }
                        }
                    }

                    if (used > BigDecimal.ZERO) {
                        val combinedDiff = totalFundingBalance.subtract(used)
                        Text(
                            text = if (plannedAccount != null && plannedAccount.balance >= used) {
                                "Ready: ${plannedAccount.name} can fully settle this bill."
                            } else if (combinedDiff >= BigDecimal.ZERO) {
                                "Combined wallets hold ${formatCurrency(totalFundingBalance, currency)} — enough to settle in full."
                            } else {
                                "Total wallets hold ${formatCurrency(totalFundingBalance, currency)} (overall shortfall ${formatCurrency(combinedDiff.abs(), currency)})."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (combinedDiff >= BigDecimal.ZERO) IncomeGreen else MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onOpenSettle,
                enabled = used > BigDecimal.ZERO && fundingAccounts.isNotEmpty(),
                modifier = Modifier.defaultMinSize(minHeight = 44.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AccentBlue,
                    contentColor = TextWhite
                )
            ) {
                Text("Settle Now", style = MaterialTheme.typography.labelLarge)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.defaultMinSize(minHeight = 44.dp)
            ) {
                Text("Close", style = MaterialTheme.typography.labelLarge, color = TextMuted)
            }
        }
    )
}

@Composable
private fun SettleCreditCardDialog(
    card: Account,
    fundingAccounts: List<Account>,
    currency: String,
    onDismiss: () -> Unit,
    onConfirm: (fromAccountId: Long, rawAmount: String, rawNote: String) -> Unit
) {
    val used = card.balance.coerceAtLeast(BigDecimal.ZERO)
    val initialWalletId = card.plannedSettlementAccountId
        ?.takeIf { id -> fundingAccounts.any { it.id == id } }
        ?: fundingAccounts.firstOrNull()?.id
        ?: 0L
    var selectedFromId by remember(card.id) { mutableLongStateOf(initialWalletId) }
    val initialSettlementAmount = remember(card.id) { MainViewModel.formatCalculatedInput(used) }
    var amountInput by remember(card.id) { mutableStateOf(initialSettlementAmount) }
    var amountSelection by remember(card.id) { mutableStateOf(TextRange(initialSettlementAmount.length)) }
    var noteInput by remember(card.id) { mutableStateOf("") }
    var localError by remember(card.id) { mutableStateOf<String?>(null) }

    val selectedWallet = fundingAccounts.firstOrNull { it.id == selectedFromId }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DarkCardSurface,
        title = {
            Text("Settle ${card.name}", style = MaterialTheme.typography.titleLarge, color = TextWhite)
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Outstanding balance: ${formatCurrency(used, currency)}",
                    style = MaterialTheme.typography.bodyLarge,
                    color = AccentBlueText
                )

                Text(
                    text = "Pay From Wallet",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextMuted
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    fundingAccounts.forEach { wallet ->
                        val isSelected = wallet.id == selectedFromId
                        Surface(
                            modifier = Modifier
                                .defaultMinSize(minHeight = 44.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    selectedFromId = wallet.id
                                    localError = null
                                },
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSelected) AccentBlueSoft else Color.Transparent,
                            border = BorderStroke(1.dp, if (isSelected) AccentBlue else BorderSubtle)
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                Text(
                                    text = "${wallet.serialNumber}. ${wallet.shortName}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (isSelected) AccentBlueText else TextWhite,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(
                                    text = formatCurrency(wallet.balance, currency),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextMuted
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = TextFieldValue(
                        text = amountInput,
                        selection = amountSelection
                    ),
                    onValueChange = { newValue ->
                        val updated = filterAmountFieldValue(newValue, amountInput)
                        amountInput = updated.text
                        amountSelection = updated.selection
                        localError = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Settlement Amount ($currency)", style = MaterialTheme.typography.bodyMedium) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Next
                    ),
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = TextWhite),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AccentBlue,
                        unfocusedBorderColor = BorderSubtle
                    )
                )

                AmountExpressionPreview(
                    rawInput = amountInput,
                    currencySymbol = currency,
                    onApplyEvaluated = { evaluatedText ->
                        amountInput = evaluatedText
                        amountSelection = TextRange(evaluatedText.length)
                        localError = null
                    }
                )

                if (used > BigDecimal.ZERO) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val half = used.divide(BigDecimal("2"), 2, RoundingMode.HALF_UP)
                        listOf("Full" to used, "50%" to half).forEach { (label, presetAmt) ->
                            FilterChip(
                                selected = false,
                                onClick = {
                                    val presetText = MainViewModel.formatCalculatedInput(presetAmt)
                                    amountInput = presetText
                                    amountSelection = TextRange(presetText.length)
                                    localError = null
                                },
                                label = { Text(label, style = MaterialTheme.typography.labelLarge) },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = DarkSurfaceElevated,
                                    labelColor = AccentBlueText
                                ),
                                border = BorderStroke(1.dp, BorderSubtle)
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = noteInput,
                    onValueChange = { noteInput = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Note (optional)", style = MaterialTheme.typography.bodyMedium) },
                    placeholder = { Text("Monthly statement bill", style = MaterialTheme.typography.bodyLarge) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = TextWhite),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AccentBlue,
                        unfocusedBorderColor = BorderSubtle
                    )
                )

                if (selectedWallet != null) {
                    val parsed = AmountExpressionEvaluator.evaluateOrNull(amountInput)
                    if (parsed != null && parsed > BigDecimal.ZERO) {
                        val afterPay = selectedWallet.balance.subtract(parsed)
                        Text(
                            text = "${selectedWallet.name} after bill: ${formatCurrency(afterPay, currency)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (afterPay < BigDecimal.ZERO) MaterialTheme.colorScheme.error else TextMuted
                        )
                    }
                }

                localError?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amountValidation = InputValidator.validateAmount(amountInput)
                    if (amountValidation is ValidationResult.Invalid) {
                        localError = amountValidation.errorMessage
                        return@Button
                    }
                    val amount = (amountValidation as ValidationResult.Valid).value
                    if (amount > used) {
                        localError = "Amount exceeds unsettled balance (${formatCurrency(used, currency)})"
                        return@Button
                    }
                    val wallet = selectedWallet
                    if (wallet == null) {
                        localError = "Select a wallet to pay from"
                        return@Button
                    }
                    onConfirm(wallet.id, amountInput, noteInput)
                },
                modifier = Modifier.defaultMinSize(minHeight = 44.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AccentBlue,
                    contentColor = TextWhite
                )
            ) {
                Text("Pay Bill", style = MaterialTheme.typography.labelLarge)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.defaultMinSize(minHeight = 44.dp)
            ) {
                Text("Cancel", style = MaterialTheme.typography.labelLarge, color = TextMuted)
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditTransactionDialog(
    transaction: Transaction,
    state: MainUiState,
    currency: String,
    onDismiss: () -> Unit,
    onSave: (
        rawAmount: String,
        accountId: Long,
        targetAccountId: Long?,
        rawTag: String,
        rawNote: String,
        newDate: LocalDate,
        onError: (String) -> Unit
    ) -> Unit
) {
    val focusManager = LocalFocusManager.current
    val initialAmount = remember(transaction.id) { MainViewModel.formatCalculatedInput(transaction.amount) }
    var amountInput by remember(transaction.id) { mutableStateOf(initialAmount) }
    var amountSelection by remember(transaction.id) { mutableStateOf(TextRange(initialAmount.length)) }

    var selectedAccountId by remember(transaction.id) { mutableLongStateOf(transaction.accountId) }
    var selectedTargetAccountId by remember(transaction.id) {
        mutableStateOf(transaction.targetAccountId)
    }

    val initialTag = if (transaction.type == TransactionType.EXPENSE || transaction.type == TransactionType.INCOME) {
        transaction.tagOrSource.orEmpty()
    } else {
        ""
    }
    var tagInput by remember(transaction.id) { mutableStateOf(initialTag) }
    var tagSelection by remember(transaction.id) { mutableStateOf(TextRange(initialTag.length)) }

    var noteInput by remember(transaction.id) { mutableStateOf(transaction.note.orEmpty()) }
    val zoneId = remember { ZoneId.systemDefault() }
    var selectedDate by remember(transaction.id) {
        mutableStateOf(transaction.createdAt.atZone(zoneId).toLocalDate())
    }
    var showDatePicker by remember { mutableStateOf(false) }
    var errorMessage by remember(transaction.id) { mutableStateOf<String?>(null) }

    val sourceWallets = when (transaction.type) {
        TransactionType.EXPENSE -> state.activeRegularAccounts
        else -> state.activeFundingAccounts
    }
    val targetWallets = when (transaction.type) {
        TransactionType.TRANSFER -> state.activeFundingAccounts
        TransactionType.CREDIT_CARD_SETTLEMENT -> state.activeCreditCards
        else -> emptyList()
    }

    val showCategoryFields = transaction.type == TransactionType.EXPENSE || transaction.type == TransactionType.INCOME
    val availableCategories = remember(transaction.type, state.expenseCategories, state.incomeCategories) {
        val list = if (transaction.type == TransactionType.INCOME) {
            state.incomeCategories
        } else {
            state.expenseCategories
        }
        list.map { it.name }
    }
    val inlineSuggestions = remember(availableCategories, tagInput) {
        val trimmed = tagInput.trim()
        if (trimmed.isEmpty()) {
            availableCategories
        } else {
            AnalyticsCalculator.filterTagSuggestions(availableCategories, trimmed)
        }
    }

    val titleText = when (transaction.type) {
        TransactionType.INCOME -> "Edit Income"
        TransactionType.TRANSFER -> "Edit Transfer"
        TransactionType.CREDIT_CARD_SETTLEMENT -> "Edit Card Bill"
        else -> "Edit Expense"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DarkCardSurface,
        title = {
            Text(titleText, style = MaterialTheme.typography.titleLarge, color = TextWhite)
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = TextFieldValue(
                        text = amountInput,
                        selection = amountSelection
                    ),
                    onValueChange = { newValue ->
                        val updated = filterAmountFieldValue(newValue, amountInput)
                        amountInput = updated.text
                        amountSelection = updated.selection
                        errorMessage = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Amount ($currency)", style = MaterialTheme.typography.bodyMedium) },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = TextWhite),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Next
                    ),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AccentBlue,
                        unfocusedBorderColor = BorderSubtle
                    )
                )

                AmountExpressionPreview(
                    rawInput = amountInput,
                    currencySymbol = currency,
                    onApplyEvaluated = { evaluatedText ->
                        amountInput = evaluatedText
                        amountSelection = TextRange(evaluatedText.length)
                        errorMessage = null
                    }
                )

                // Wallet picker (or From Wallet for Transfer / Card Bill)
                if (sourceWallets.isNotEmpty()) {
                    Text(
                        text = when (transaction.type) {
                            TransactionType.TRANSFER -> "From Wallet"
                            TransactionType.CREDIT_CARD_SETTLEMENT -> "Pay From Wallet"
                            else -> "Wallet"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextMuted
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        sourceWallets.forEach { acc ->
                            val selected = acc.id == selectedAccountId
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    selectedAccountId = acc.id
                                    errorMessage = null
                                },
                                modifier = Modifier.defaultMinSize(minHeight = 44.dp),
                                shape = RoundedCornerShape(10.dp),
                                label = {
                                    Text(
                                        text = "${acc.serialNumber}. ${acc.shortName}" + if (acc.isCreditCard) " · Card" else "",
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = AccentBlueSoft,
                                    selectedLabelColor = TextWhite
                                )
                            )
                        }
                    }
                }

                // Target Wallet / Credit Card picker for Transfers & Settlements
                if (targetWallets.isNotEmpty()) {
                    Text(
                        text = if (transaction.type == TransactionType.CREDIT_CARD_SETTLEMENT) "To Credit Card" else "To Wallet",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextMuted
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        targetWallets.forEach { acc ->
                            val selected = acc.id == selectedTargetAccountId
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    selectedTargetAccountId = acc.id
                                    errorMessage = null
                                },
                                modifier = Modifier.defaultMinSize(minHeight = 44.dp),
                                shape = RoundedCornerShape(10.dp),
                                label = {
                                    Text(
                                        text = "${acc.serialNumber}. ${acc.shortName}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = AccentBlueSoft,
                                    selectedLabelColor = TextWhite
                                )
                            )
                        }
                    }
                }

                // Category / Tag selector for Expenses & Income
                if (showCategoryFields) {
                    OutlinedTextField(
                        value = TextFieldValue(
                            text = tagInput,
                            selection = tagSelection
                        ),
                        onValueChange = { newValue ->
                            val formatted = InputValidator.formatCategoryLiveInput(newValue.text)
                            val cursor = if (formatted != newValue.text) {
                                formatted.length
                            } else {
                                newValue.selection.start.coerceIn(0, formatted.length)
                            }
                            tagInput = formatted
                            tagSelection = TextRange(cursor)
                            errorMessage = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Category / Tag (optional)", style = MaterialTheme.typography.bodyMedium) },
                        placeholder = {
                            Text(
                                text = if (transaction.type == TransactionType.INCOME) "salary, top-up" else "food, transport",
                                style = MaterialTheme.typography.bodyLarge
                            )
                        },
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = TextWhite),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.None,
                            imeAction = ImeAction.Next
                        ),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = AccentBlue,
                            unfocusedBorderColor = BorderSubtle
                        )
                    )

                    if (inlineSuggestions.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            inlineSuggestions.forEach { suggestion ->
                                val isSelected = tagInput.trim().equals(suggestion, ignoreCase = true)
                                Surface(
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 44.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            val next = if (isSelected) "" else suggestion
                                            tagInput = next
                                            tagSelection = TextRange(next.length)
                                        },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isSelected) AccentBlueSoft else Color.Transparent,
                                    border = BorderStroke(1.dp, if (isSelected) AccentBlue else BorderSubtle)
                                ) {
                                    Box(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = suggestion,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = if (isSelected) AccentBlueText else TextWhite
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (tagInput.isNotBlank()) {
                        TextButton(
                            onClick = {
                                tagInput = ""
                                tagSelection = TextRange.Zero
                            },
                            modifier = Modifier.defaultMinSize(minHeight = 44.dp)
                        ) {
                            Text("Clear Tag", style = MaterialTheme.typography.labelLarge, color = TextMuted)
                        }
                    }
                }

                // Backdate / Date selector
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { showDatePicker = true },
                    shape = RoundedCornerShape(12.dp),
                    color = DarkSurfaceElevated,
                    border = BorderStroke(1.dp, BorderSubtle)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("Date", style = MaterialTheme.typography.bodyMedium, color = TextMuted)
                            Text(
                                text = formatExpandedLocalDate(selectedDate),
                                style = MaterialTheme.typography.bodyLarge,
                                color = TextWhite
                            )
                        }
                        Icon(Icons.Rounded.CalendarMonth, contentDescription = null, tint = AccentBlueText)
                    }
                }

                // Note field
                OutlinedTextField(
                    value = noteInput,
                    onValueChange = { noteInput = it.replace("\n", " ").take(255) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Note (optional)", style = MaterialTheme.typography.bodyMedium) },
                    placeholder = { Text("e.g. lunch with team", style = MaterialTheme.typography.bodyLarge) },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = TextWhite),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = { focusManager.clearFocus() }
                    ),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AccentBlue,
                        unfocusedBorderColor = BorderSubtle
                    )
                )

                errorMessage?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    focusManager.clearFocus()
                    onSave(
                        amountInput,
                        selectedAccountId,
                        selectedTargetAccountId,
                        tagInput,
                        noteInput,
                        selectedDate
                    ) { msg ->
                        errorMessage = msg
                    }
                },
                modifier = Modifier.defaultMinSize(minHeight = 44.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AccentBlue,
                    contentColor = TextWhite
                )
            ) {
                Text("Save", style = MaterialTheme.typography.labelLarge)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.defaultMinSize(minHeight = 44.dp)
            ) {
                Text("Cancel", style = MaterialTheme.typography.labelLarge, color = TextMuted)
            }
        }
    )

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = selectedDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                            selectedDate = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                        }
                        showDatePicker = false
                    },
                    modifier = Modifier.defaultMinSize(minHeight = 44.dp)
                ) {
                    Text("OK", style = MaterialTheme.typography.labelLarge, color = AccentBlueText)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDatePicker = false },
                    modifier = Modifier.defaultMinSize(minHeight = 44.dp)
                ) {
                    Text("Cancel", style = MaterialTheme.typography.labelLarge, color = TextMuted)
                }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }
}
