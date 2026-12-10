package com.expensetracker.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.expensetracker.app.ui.components.formatCurrency
import com.expensetracker.app.ui.components.formatExpandedDate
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
import com.expensetracker.core.model.Account
import com.expensetracker.core.model.DateFilterPreset
import com.expensetracker.core.model.Transaction
import com.expensetracker.core.model.TransactionType
import kotlinx.coroutines.flow.distinctUntilChanged
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private val SHORT_DATE_FMT = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoneyPage(
    state: MainUiState,
    // Add money to wallet callbacks
    onIncomeAmountChanged: (String) -> Unit,
    onIncomeSourceChanged: (String) -> Unit,
    onClearIncomeForm: () -> Unit,
    onSubmitIncomeToAccount: (Long, () -> Unit) -> Unit,
    // Wallet transfer callbacks
    onTransferBetweenWallets: (Long, Long, String, String?, () -> Unit) -> Unit,
    onClearMoneyError: () -> Unit,
    onOpenDebtManagement: () -> Unit,
    onShowMessage: (String) -> Unit,
    // History callbacks
    onFilterSelected: (TransactionFilter) -> Unit,
    onSearchQueryChanged: (String) -> Unit,
    onDateFilterPresetSelected: (DateFilterPreset) -> Unit,
    onCustomDateRangeSelected: (LocalDate, LocalDate) -> Unit,
    onDeleteTransaction: (Transaction) -> Unit,
    onLoadMore: () -> Unit,
    modifier: Modifier = Modifier
) {
    val currency = state.userSettings.currencySymbol
    val accounts = state.activeRegularAccounts.ifEmpty { listOf(state.activeAccount) }
    var showAllWallets by remember { mutableStateOf(false) }
    val visibleAccounts = if (showAllWallets || accounts.size <= 3) {
        accounts
    } else {
        accounts.take(3)
    }
    var selectedWalletForIncome by remember { mutableStateOf<Account?>(null) }
    var showTransferDialog by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<Transaction?>(null) }
    var showCustomDatePicker by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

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
        verticalArrangement = Arrangement.spacedBy(16.dp)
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
                        onClick = { showAllWallets = !showAllWallets },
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
                                color = TextWhite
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
                        Text(
                            text = "Search by name, wallet, or category",
                            style = MaterialTheme.typography.bodyLarge
                        )
                    },
                    leadingIcon = {
                        Icon(Icons.Rounded.Search, contentDescription = null)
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
            items(txItems, key = { it.id }) { tx ->
                TransactionTableRow(
                    transaction = tx,
                    currencySymbol = currency,
                    onDeleteClick = { pendingDelete = tx }
                )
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

    pendingDelete?.let { tx ->
        val label = when (tx.type) {
            TransactionType.TRANSFER -> "Transfer (${tx.tagOrSource.orEmpty()})"
            TransactionType.DEBT_REPAYMENT,
            TransactionType.DEBT_LENDING,
            TransactionType.DEBT_COLLECTION -> tx.tagOrSource?.takeIf { it.isNotBlank() } ?: "Debt Entry"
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
                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = account.name,
                            style = MaterialTheme.typography.bodyLarge,
                            color = TextWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = account.shortName,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextMuted
                        )
                    }
                    Text(
                        text = "Tap to add money",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextMuted
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Text(
                text = formatCurrency(account.balance, currencySymbol),
                style = MaterialTheme.typography.labelLarge,
                color = TextWhite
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
                    text = "#${wallet.serialNumber} ${wallet.name} (${wallet.shortName})",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextMuted
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = TextFieldValue(
                        text = state.incomeAmountInput,
                        selection = amountSelection
                    ),
                    onValueChange = { newValue ->
                        val wasEmpty = state.incomeAmountInput.isEmpty()
                        val filtered = MainViewModel.filterDecimalInput(newValue.text)
                        amountSelection = if (wasEmpty && newValue.text.startsWith(".")) {
                            TextRange(filtered.length)
                        } else if (filtered != newValue.text) {
                            TextRange(filtered.length)
                        } else {
                            TextRange(
                                newValue.selection.start.coerceIn(0, filtered.length),
                                newValue.selection.end.coerceIn(0, filtered.length)
                            )
                        }
                        onAmountChanged(filtered)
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

                OutlinedTextField(
                    value = TextFieldValue(
                        text = state.incomeSourceInput,
                        selection = sourceSelection
                    ),
                    onValueChange = { newValue ->
                        val formatted = com.expensetracker.core.validation.InputValidator
                            .formatCategoryLiveInput(newValue.text)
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
                                Text("#${acc.serialNumber} ${acc.shortName}", style = MaterialTheme.typography.bodyMedium)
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
                                Text("#${acc.serialNumber} ${acc.shortName}", style = MaterialTheme.typography.bodyMedium)
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AccentBlueSoft,
                                selectedLabelColor = TextWhite
                            )
                        )
                    }
                }

                OutlinedTextField(
                    value = amountInput,
                    onValueChange = { amountInput = MainViewModel.filterDecimalInput(it) },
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
private fun TransactionTableRow(
    transaction: Transaction,
    currencySymbol: String,
    onDeleteClick: () -> Unit
) {
    val isTransfer = transaction.type == TransactionType.TRANSFER
    val isDebtFlow = transaction.type == TransactionType.DEBT_REPAYMENT ||
        transaction.type == TransactionType.DEBT_LENDING ||
        transaction.type == TransactionType.DEBT_COLLECTION

    val serialLabel = if (isTransfer) {
        "${transaction.accountSerialNumber}→${transaction.targetAccountSerialNumber ?: "?"}"
    } else {
        transaction.accountSerialNumber.toString()
    }

    val primaryLabel = when (transaction.type) {
        TransactionType.TRANSFER -> {
            val route = "${transaction.accountShortName} → ${transaction.targetAccountShortName ?: "?"}"
            "Transfer · $route"
        }
        TransactionType.DEBT_REPAYMENT,
        TransactionType.DEBT_LENDING,
        TransactionType.DEBT_COLLECTION -> {
            transaction.tagOrSource?.takeIf { it.isNotBlank() } ?: "Debt"
        }
        else -> {
            transaction.tagOrSource?.takeIf { it.isNotBlank() } ?: "Unknown"
        }
    }

    val subtitleDate = if ((isTransfer || isDebtFlow) && !transaction.note.isNullOrBlank()) {
        "${formatExpandedDate(transaction.createdAt)} · ${transaction.note}"
    } else {
        formatExpandedDate(transaction.createdAt)
    }

    val formattedAmount = when (transaction.type) {
        TransactionType.INCOME -> "+${formatCurrency(transaction.amount, currencySymbol)}"
        TransactionType.EXPENSE -> formatCurrency(transaction.amount, currencySymbol)
        TransactionType.TRANSFER -> "⇄ ${formatCurrency(transaction.amount, currencySymbol)}"
        TransactionType.DEBT_REPAYMENT, TransactionType.DEBT_LENDING ->
            "-${formatCurrency(transaction.amount, currencySymbol)}"
        TransactionType.DEBT_COLLECTION ->
            "+${formatCurrency(transaction.amount, currencySymbol)}"
    }

    val amountColor = when (transaction.type) {
        TransactionType.INCOME -> IncomeGreen
        TransactionType.EXPENSE -> TextWhite
        TransactionType.TRANSFER,
        TransactionType.DEBT_REPAYMENT,
        TransactionType.DEBT_LENDING,
        TransactionType.DEBT_COLLECTION -> AccentBlueText
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Profile serial number (sl.no) icon
        Box(
            modifier = Modifier
                .defaultMinSize(minWidth = 32.dp, minHeight = 32.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (isTransfer) AccentBlueSoft else DarkCardSurface)
                .border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
                .padding(horizontal = 6.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = serialLabel,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = if (isTransfer) AccentBlueText else TextMuted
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
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitleDate,
                style = MaterialTheme.typography.bodyMedium,
                color = TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Text(
            text = formattedAmount,
            style = MaterialTheme.typography.labelLarge,
            color = amountColor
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
