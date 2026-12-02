package com.expensetracker.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.expensetracker.core.model.Transaction
import com.expensetracker.core.model.TransactionType
import kotlinx.coroutines.flow.distinctUntilChanged

@Composable
fun TransactionsPage(
    state: MainUiState,
    onFilterSelected: (TransactionFilter) -> Unit,
    onSearchQueryChanged: (String) -> Unit,
    onDeleteTransaction: (Transaction) -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    modifier: Modifier = Modifier
) {
    val currency = state.userSettings.currencySymbol
    var pendingDelete by remember { mutableStateOf<Transaction?>(null) }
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

        // Search & refresh row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = state.transactionSearchQuery,
                onValueChange = onSearchQueryChanged,
                modifier = Modifier.weight(1f),
                placeholder = { Text("Search tag, source, or amount") },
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

        // Filter chips + paginated count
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

        Spacer(modifier = Modifier.height(8.dp))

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
