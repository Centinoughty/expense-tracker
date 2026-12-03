package com.expensetracker.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.expensetracker.app.ui.components.formatCurrency
import com.expensetracker.app.ui.components.formatTimestamp
import com.expensetracker.app.ui.state.MainUiState
import com.expensetracker.app.ui.state.TransactionFilter
import com.expensetracker.app.ui.theme.ActionBlueBright
import com.expensetracker.app.ui.theme.DarkCardSurface
import com.expensetracker.app.ui.theme.DarkOutline
import com.expensetracker.app.ui.theme.ExpenseCoral
import com.expensetracker.app.ui.theme.ExpenseCoralSoft
import com.expensetracker.app.ui.theme.IncomeEmerald
import com.expensetracker.app.ui.theme.IncomeEmeraldSoft
import com.expensetracker.core.analytics.AnalyticsCalculator
import com.expensetracker.core.model.DateFilterPreset
import com.expensetracker.core.model.Transaction
import com.expensetracker.core.model.TransactionType
import kotlinx.coroutines.flow.distinctUntilChanged
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

private val SHORT_DATE_FMT = DateTimeFormatter.ofPattern("MMM d")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionsPage(
    state: MainUiState,
    onFilterSelected: (TransactionFilter) -> Unit,
    onSearchQueryChanged: (String) -> Unit,
    onDateFilterPresetSelected: (DateFilterPreset) -> Unit,
    onCustomDateRangeSelected: (LocalDate, LocalDate) -> Unit,
    onDeleteTransaction: (Transaction) -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    modifier: Modifier = Modifier
) {
    val currency = state.userSettings.currencySymbol
    var pendingDelete by remember { mutableStateOf<Transaction?>(null) }
    var showCustomDatePicker by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    // Trigger next DB page load when scrolling near the bottom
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

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        if (state.isLoadingTransactions) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                color = ActionBlueBright
            )
        }

        // Search (by name, category, amount) & refresh row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = state.transactionSearchQuery,
                onValueChange = onSearchQueryChanged,
                modifier = Modifier.weight(1f),
                placeholder = { Text("Search by name or category") },
                leadingIcon = {
                    Icon(Icons.Rounded.Search, contentDescription = null)
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedBorderColor = DarkOutline,
                    focusedBorderColor = ActionBlueBright
                )
            )
            Spacer(modifier = Modifier.width(8.dp))
            IconButton(onClick = onRefresh) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Refresh transactions"
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Type filter chips + paginated count
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TransactionFilter.entries.forEach { filter ->
                    FilterChip(
                        selected = state.transactionFilter == filter,
                        onClick = { onFilterSelected(filter) },
                        label = { Text(filter.label) }
                    )
                }
            }
            if (state.totalTransactionCount > 0) {
                Text(
                    text = "${state.transactions.size}/${state.totalTransactionCount}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Date filter chips (All Dates, Today, This Week, This Month, Custom)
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
                    state.dateFilterPreset == DateFilterPreset.CUSTOM &&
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
                    label = { Text(label) }
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        val items = state.transactions
        if (items.isEmpty() && !state.isLoadingTransactions) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No transactions yet",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(items, key = { it.id }) { tx ->
                    TransactionRowCard(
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
                                color = ActionBlueBright,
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
                            TextButton(onClick = onLoadMore) {
                                Text("Load more", color = ActionBlueBright)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCustomDatePicker) {
        val dateRangePickerState = rememberDateRangePickerState()
        DatePickerDialog(
            onDismissRequest = { showCustomDatePicker = false },
            confirmButton = {
                TextButton(
                    enabled = dateRangePickerState.selectedStartDateMillis != null,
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
                    Text("Apply", color = ActionBlueBright)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCustomDatePicker = false }) {
                    Text("Cancel")
                }
            }
        ) {
            DateRangePicker(
                state = dateRangePickerState,
                title = {
                    Text(
                        text = "Select Date Range",
                        modifier = Modifier.padding(start = 24.dp, top = 16.dp)
                    )
                },
                modifier = Modifier.height(460.dp)
            )
        }
    }

    pendingDelete?.let { tx ->
        val label = tx.tagOrSource?.takeIf { it.isNotBlank() }
            ?: if (tx.type == TransactionType.EXPENSE) AnalyticsCalculator.UNTAGGED_LABEL else "Income"
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = DarkCardSurface,
            title = { Text("Delete transaction?", color = Color.White) },
            text = {
                Text(
                    "Remove $label (${formatCurrency(tx.amount, currency)})?",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteTransaction(tx)
                        pendingDelete = null
                    }
                ) {
                    Text("Delete", color = ExpenseCoral)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun TransactionRowCard(
    transaction: Transaction,
    currencySymbol: String,
    onDeleteClick: () -> Unit
) {
    val isIncome = transaction.type == TransactionType.INCOME
    val badgeBg = if (isIncome) IncomeEmeraldSoft else ExpenseCoralSoft
    val badgeTint = if (isIncome) IncomeEmerald else ExpenseCoral
    val primaryLabel = transaction.tagOrSource?.takeIf { it.isNotBlank() }
        ?: if (isIncome) "Income" else AnalyticsCalculator.UNTAGGED_LABEL
    val formattedAmount = if (isIncome) {
        "+${formatCurrency(transaction.amount, currencySymbol)}"
    } else {
        "-${formatCurrency(transaction.amount, currencySymbol)}"
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = DarkCardSurface),
        border = BorderStroke(1.dp, DarkOutline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(badgeBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isIncome) Icons.Rounded.ArrowDownward else Icons.Rounded.ArrowUpward,
                    contentDescription = null,
                    tint = badgeTint,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = primaryLabel,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!transaction.note.isNullOrBlank()) {
                    Text(
                        text = transaction.note.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = formatTimestamp(transaction.createdAt),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Text(
                text = formattedAmount,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = badgeTint
            )

            IconButton(onClick = onDeleteClick) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Delete transaction",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
