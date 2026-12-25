package com.expensetracker.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.expensetracker.app.ui.components.formatCurrency
import com.expensetracker.app.ui.components.formatExpandedLocalDate
import com.expensetracker.app.ui.state.DebtSourceGroup
import com.expensetracker.app.ui.state.MainUiState
import com.expensetracker.app.ui.state.MainViewModel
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
import com.expensetracker.core.model.DebtBorrowing
import com.expensetracker.core.model.DebtDirection
import com.expensetracker.core.model.DebtRepayment
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

private enum class DebtTab(val label: String) {
    ACTIVE("Active"),
    SETTLED("Settled"),
    REPAYMENTS("History")
}

@Composable
fun DebtManagementScreen(
    state: MainUiState,
    onAddDebtEntry: (String, String, LocalDate, LocalDate?, String?, DebtDirection, Long?, () -> Unit) -> Unit,
    onRecordRepayment: (Long, Long, String, LocalDate, String?, () -> Unit) -> Unit,
    onDeleteBorrowing: (Long) -> Unit,
    onClearDebtError: () -> Unit,
    modifier: Modifier = Modifier
) {
    val currency = state.userSettings.currencySymbol
    val activeEntries = state.debtBorrowings.filter { !it.isSettled }
    val settledEntries = state.debtBorrowings.filter { it.isSettled }
    val activeGrouped = state.groupedDebtEntries(activeEntries)
    val settledGrouped = state.groupedDebtEntries(settledEntries)
    val allRepayments = state.allDebtRepayments
    val activeWallets = state.activeFundingAccounts

    var selectedTab by remember { mutableStateOf(DebtTab.ACTIVE) }
    var showAddDebtDialog by remember { mutableStateOf(false) }
    var repaymentTarget by remember { mutableStateOf<DebtBorrowing?>(null) }
    var pendingDelete by remember { mutableStateOf<DebtBorrowing?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Debt Account Summary Card (without "Built-in · Permanently Active" text)
        Card(
            modifier = Modifier.fillMaxWidth(),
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
                Text(
                    text = state.debtAccount.name,
                    style = MaterialTheme.typography.titleLarge,
                    color = TextWhite
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "You Owe (Borrowed)",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextMuted
                        )
                        Text(
                            text = formatCurrency(state.totalBorrowedOutstanding, currency),
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = if (state.totalBorrowedOutstanding > BigDecimal.ZERO) AccentBlueText else TextWhite
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "Owed to You (Lent)",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextMuted
                        )
                        Text(
                            text = formatCurrency(state.totalLentOutstanding, currency),
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = if (state.totalLentOutstanding > BigDecimal.ZERO) IncomeGreen else TextWhite
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${activeEntries.size} active",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextMuted
                    )
                    Text(
                        text = "${settledEntries.size} settled",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextMuted
                    )
                    Text(
                        text = "${allRepayments.size} settlements",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextMuted
                    )
                }

                Button(
                    onClick = {
                        onClearDebtError()
                        showAddDebtDialog = true
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AccentBlue,
                        contentColor = Color.White
                    )
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Record Borrow / Lend", style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        // Section Tabs: Active | Settled | History
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = DarkSurfaceElevated,
            border = BorderStroke(1.dp, BorderSubtle)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                DebtTab.entries.forEach { tab ->
                    val isSelected = selectedTab == tab
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 44.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isSelected) AccentBlueSoft else Color.Transparent)
                            .clickable { selectedTab = tab },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isSelected) TextWhite else TextMuted
                        )
                    }
                }
            }
        }

        when (selectedTab) {
            DebtTab.ACTIVE -> {
                if (activeGrouped.isEmpty()) {
                    DebtEmptyState("No active borrowings or lendings")
                } else {
                    activeGrouped.forEach { group ->
                        DebtSourceGroupCard(
                            group = group,
                            currency = currency,
                            onRepayClick = { entry ->
                                if (activeWallets.isEmpty()) return@DebtSourceGroupCard
                                onClearDebtError()
                                repaymentTarget = entry
                            },
                            onDeleteClick = { entry -> pendingDelete = entry }
                        )
                    }
                }
            }

            DebtTab.SETTLED -> {
                if (settledGrouped.isEmpty()) {
                    DebtEmptyState("No settled debt records yet")
                } else {
                    settledGrouped.forEach { group ->
                        DebtSourceGroupCard(
                            group = group,
                            currency = currency,
                            onRepayClick = {},
                            onDeleteClick = { entry -> pendingDelete = entry }
                        )
                    }
                }
            }

            DebtTab.REPAYMENTS -> {
                if (allRepayments.isEmpty()) {
                    DebtEmptyState("No repayments or collections recorded yet")
                } else {
                    val directionByBorrowingId = state.debtBorrowings.associate { it.id to it.direction }
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        allRepayments.forEach { repayment ->
                            val dir = directionByBorrowingId[repayment.borrowingId] ?: DebtDirection.BORROWED
                            RepaymentHistoryRow(
                                repayment = repayment,
                                direction = dir,
                                currency = currency
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddDebtDialog) {
        RecordDebtDialog(
            currency = currency,
            activeWallets = activeWallets,
            suggestions = state.debtSourceSuggestions,
            errorMessage = state.debtError,
            isSubmitting = state.isSubmittingDebt,
            onDismiss = {
                onClearDebtError()
                showAddDebtDialog = false
            },
            onConfirm = { source, rawAmount, borrowDate, dueDate, note, direction, accountId ->
                onAddDebtEntry(source, rawAmount, borrowDate, dueDate, note, direction, accountId) {
                    showAddDebtDialog = false
                }
            }
        )
    }

    repaymentTarget?.let { target ->
        RecordRepaymentDialog(
            borrowing = target,
            activeWallets = activeWallets,
            currency = currency,
            errorMessage = state.debtError,
            isSubmitting = state.isSubmittingDebt,
            onDismiss = {
                onClearDebtError()
                repaymentTarget = null
            },
            onConfirm = { accountId, rawAmount, repaymentDate, note ->
                onRecordRepayment(target.id, accountId, rawAmount, repaymentDate, note) {
                    repaymentTarget = null
                }
            }
        )
    }

    pendingDelete?.let { borrowing ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = DarkCardSurface,
            title = {
                Text(
                    text = if (borrowing.direction == DebtDirection.LENT) "Delete Lending?" else "Delete Borrowing?",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextWhite
                )
            },
            text = {
                Text(
                    text = "Remove ${borrowing.sourceName} (${formatCurrency(borrowing.amount, currency)}) and its ${borrowing.repayments.size} settlement entries? Any linked wallet transactions will be reverted.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextMuted
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteBorrowing(borrowing.id)
                        pendingDelete = null
                    },
                    modifier = Modifier.defaultMinSize(minHeight = 44.dp)
                ) {
                    Text("Delete", style = MaterialTheme.typography.labelLarge, color = AccentBlueText)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingDelete = null },
                    modifier = Modifier.defaultMinSize(minHeight = 44.dp)
                ) {
                    Text("Cancel", style = MaterialTheme.typography.labelLarge, color = TextMuted)
                }
            }
        )
    }
}

@Composable
private fun DebtEmptyState(message: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 36.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyLarge,
            color = TextMuted
        )
    }
}

@Composable
private fun DebtSourceGroupCard(
    group: DebtSourceGroup,
    currency: String,
    onRepayClick: (DebtBorrowing) -> Unit,
    onDeleteClick: (DebtBorrowing) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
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
            // Source Group Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = group.sourceName,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Medium),
                        color = TextWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val summaryParts = buildList {
                        if (group.borrowedCount > 0) add("${group.borrowedCount} borrowed")
                        if (group.lentCount > 0) add("${group.lentCount} lent")
                    }
                    Text(
                        text = summaryParts.joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextMuted
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    if (group.borrowedRemaining > BigDecimal.ZERO) {
                        Text(
                            text = "Owe ${formatCurrency(group.borrowedRemaining, currency)}",
                            style = MaterialTheme.typography.labelLarge,
                            color = AccentBlueText
                        )
                    }
                    if (group.lentRemaining > BigDecimal.ZERO) {
                        Text(
                            text = "Owed ${formatCurrency(group.lentRemaining, currency)}",
                            style = MaterialTheme.typography.labelLarge,
                            color = IncomeGreen
                        )
                    }
                }
            }

            group.entries.forEachIndexed { index, entry ->
                if (index > 0 || group.entries.isNotEmpty()) {
                    HorizontalDivider(color = BorderSubtle)
                }
                DebtEntryItem(
                    entry = entry,
                    currency = currency,
                    onRepayClick = { onRepayClick(entry) },
                    onDeleteClick = { onDeleteClick(entry) }
                )
            }
        }
    }
}

@Composable
private fun DebtEntryItem(
    entry: DebtBorrowing,
    currency: String,
    onRepayClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val isLent = entry.direction == DebtDirection.LENT
    val paidRatio = if (entry.amount > BigDecimal.ZERO) {
        entry.repaidAmount.divide(entry.amount, 4, RoundingMode.HALF_UP)
            .toFloat()
            .coerceIn(0f, 1f)
    } else {
        1f
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(
                                if (isLent) IncomeGreen.copy(alpha = 0.16f) else AccentBlueSoft
                            )
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = if (isLent) "Lent" else "Borrowed",
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (isLent) IncomeGreen else AccentBlueText
                        )
                    }
                    if (entry.isSettled) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(IncomeGreen.copy(alpha = 0.16f))
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "Settled",
                                style = MaterialTheme.typography.bodyMedium,
                                color = IncomeGreen
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = buildString {
                        append(formatExpandedLocalDate(entry.borrowDate))
                        if (entry.accountShortName != null) {
                            val prefix = if (isLent) "From" else "To"
                            append(" · $prefix ${entry.accountSerialNumber}. ${entry.accountShortName}")
                        }
                        entry.dueDate?.let { append(" · Due ${formatExpandedLocalDate(it)}") }
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextMuted
                )
            }

            IconButton(
                onClick = onDeleteClick,
                modifier = Modifier.size(44.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Delete debt entry",
                    tint = TextMuted
                )
            }
        }

        if (!entry.note.isNullOrBlank()) {
            Text(
                text = entry.note!!,
                style = MaterialTheme.typography.bodyMedium,
                color = TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        LinearProgressIndicator(
            progress = { paidRatio },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp)),
            color = if (entry.isSettled || isLent) IncomeGreen else AccentBlue,
            trackColor = DarkSurfaceElevated
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${if (isLent) "Received" else "Paid"} ${formatCurrency(entry.repaidAmount, currency)} / ${formatCurrency(entry.amount, currency)}",
                style = MaterialTheme.typography.bodyMedium,
                color = TextMuted
            )
            Text(
                text = if (entry.isSettled) {
                    "Balance ${formatCurrency(BigDecimal.ZERO, currency)}"
                } else {
                    "Due ${formatCurrency(entry.remainingAmount, currency)}"
                },
                style = MaterialTheme.typography.labelLarge,
                color = if (entry.isSettled) IncomeGreen else if (isLent) IncomeGreen else AccentBlueText
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            TextButton(
                onClick = { expanded = !expanded },
                modifier = Modifier.defaultMinSize(minHeight = 44.dp)
            ) {
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = TextMuted,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "History (${entry.repayments.size})",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextMuted
                )
            }

            if (!entry.isSettled) {
                Button(
                    onClick = onRepayClick,
                    modifier = Modifier.defaultMinSize(minHeight = 44.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AccentBlue,
                        contentColor = Color.White
                    )
                ) {
                    Text(
                        text = if (isLent) "Receive" else "Repay",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }

        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (entry.repayments.isEmpty()) {
                    Text(
                        text = "No settlements recorded for this entry",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextMuted
                    )
                } else {
                    entry.repayments.forEach { rep ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${formatExpandedLocalDate(rep.repaymentDate)} · ${rep.accountSerialNumber}. ${rep.accountName} (${rep.accountShortName})",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextWhite,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (!rep.note.isNullOrBlank()) {
                                    Text(
                                        text = rep.note!!,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = formatCurrency(rep.amount, currency),
                                style = MaterialTheme.typography.labelLarge,
                                color = IncomeGreen,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RepaymentHistoryRow(
    repayment: DebtRepayment,
    direction: DebtDirection,
    currency: String
) {
    val actionPrefix = if (direction == DebtDirection.LENT) "Received into" else "Paid from"
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = DarkCardSurface),
        border = BorderStroke(1.dp, BorderSubtle),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${repayment.sourceName} · ${if (direction == DebtDirection.LENT) "Lent Collection" else "Repayment"}",
                    style = MaterialTheme.typography.bodyLarge,
                    color = TextWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${formatExpandedLocalDate(repayment.repaymentDate)} · $actionPrefix ${repayment.accountSerialNumber}. ${repayment.accountName} (${repayment.accountShortName})",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!repayment.note.isNullOrBlank()) {
                    Text(
                        text = repayment.note!!,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = formatCurrency(repayment.amount, currency),
                style = MaterialTheme.typography.labelLarge,
                color = IncomeGreen,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RecordDebtDialog(
    currency: String,
    activeWallets: List<Account>,
    suggestions: List<String>,
    errorMessage: String?,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String, String, LocalDate, LocalDate?, String?, DebtDirection, Long?) -> Unit
) {
    val focusManager = LocalFocusManager.current
    var direction by remember { mutableStateOf(DebtDirection.BORROWED) }
    var sourceName by remember { mutableStateOf("") }
    var amountInput by remember { mutableStateOf("") }
    var selectedAccountId by remember(activeWallets) {
        mutableLongStateOf(
            activeWallets.firstOrNull { it.isDefault }?.id ?: activeWallets.firstOrNull()?.id ?: 0L
        )
    }
    var borrowDate by remember { mutableStateOf(LocalDate.now()) }
    var dueDate by remember { mutableStateOf<LocalDate?>(null) }
    var noteInput by remember { mutableStateOf("") }

    var showBorrowDatePicker by remember { mutableStateOf(false) }
    var showDueDatePicker by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DarkCardSurface,
        title = {
            Text(
                text = if (direction == DebtDirection.LENT) "Lend Money" else "Record Borrowing",
                style = MaterialTheme.typography.titleLarge,
                color = TextWhite
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Borrowed / Lent Switch
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = DarkSurfaceElevated,
                    border = BorderStroke(1.dp, BorderSubtle)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(
                            DebtDirection.BORROWED to "Borrowed",
                            DebtDirection.LENT to "Lent"
                        ).forEach { (dir, label) ->
                            val isSelected = direction == dir
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 44.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isSelected) AccentBlueSoft else Color.Transparent)
                                    .clickable { direction = dir },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (isSelected) TextWhite else TextMuted
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = sourceName,
                    onValueChange = { sourceName = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = {
                        Text(
                            text = if (direction == DebtDirection.LENT) "Person / Borrower Name" else "Source / Lender Name",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    },
                    placeholder = { Text("e.g. Rahul, Alex", style = MaterialTheme.typography.bodyLarge) },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = TextWhite),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Next
                    ),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AccentBlue,
                        unfocusedBorderColor = BorderSubtle
                    )
                )

                if (suggestions.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        suggestions.forEach { existingSource ->
                            val isSelected = sourceName.trim().equals(existingSource, ignoreCase = true)
                            FilterChip(
                                selected = isSelected,
                                onClick = { sourceName = existingSource },
                                modifier = Modifier.defaultMinSize(minHeight = 40.dp),
                                shape = RoundedCornerShape(10.dp),
                                label = { Text(existingSource, style = MaterialTheme.typography.bodyMedium) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = AccentBlueSoft,
                                    selectedLabelColor = TextWhite
                                )
                            )
                        }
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

                if (activeWallets.isEmpty()) {
                    Text(
                        text = "No active debit wallet available. Add or reactivate a debit wallet under Profile -> Manage Accounts.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                } else {
                    Text(
                        text = if (direction == DebtDirection.LENT) {
                            "Lend From Debit Wallet"
                        } else {
                            "Add Borrowed Amount To Debit Wallet"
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
                        activeWallets.forEach { acc ->
                            val isSelected = acc.id == selectedAccountId
                            FilterChip(
                                selected = isSelected,
                                onClick = { selectedAccountId = acc.id },
                                modifier = Modifier.defaultMinSize(minHeight = 44.dp),
                                shape = RoundedCornerShape(10.dp),
                                label = {
                                    Text(
                                        text = "${acc.serialNumber}. ${acc.shortName} (${formatCurrency(acc.balance, currency)})",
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

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { showBorrowDatePicker = true },
                    shape = RoundedCornerShape(12.dp),
                    color = DarkSurfaceElevated,
                    border = BorderStroke(1.dp, BorderSubtle)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = if (direction == DebtDirection.LENT) "Lending Date" else "Borrowing Date",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextMuted
                            )
                            Text(
                                text = formatExpandedLocalDate(borrowDate),
                                style = MaterialTheme.typography.bodyLarge,
                                color = TextWhite
                            )
                        }
                        Icon(Icons.Rounded.CalendarMonth, contentDescription = null, tint = AccentBlueText)
                    }
                }

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { showDueDatePicker = true },
                    shape = RoundedCornerShape(12.dp),
                    color = DarkSurfaceElevated,
                    border = BorderStroke(1.dp, BorderSubtle)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Repayment Date (optional)", style = MaterialTheme.typography.bodyMedium, color = TextMuted)
                            Text(
                                text = dueDate?.let { formatExpandedLocalDate(it) } ?: "Not set",
                                style = MaterialTheme.typography.bodyLarge,
                                color = TextWhite
                            )
                        }
                        if (dueDate != null) {
                            IconButton(
                                onClick = { dueDate = null },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear date", tint = TextMuted)
                            }
                        } else {
                            Icon(Icons.Rounded.CalendarMonth, contentDescription = null, tint = TextMuted)
                        }
                    }
                }

                OutlinedTextField(
                    value = noteInput,
                    onValueChange = { noteInput = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Notes (optional)", style = MaterialTheme.typography.bodyMedium) },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = TextWhite),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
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
                    val validWalletId = selectedAccountId.takeIf { id -> activeWallets.any { it.id == id } }
                    onConfirm(
                        sourceName,
                        amountInput,
                        borrowDate,
                        dueDate,
                        noteInput,
                        direction,
                        validWalletId
                    )
                },
                enabled = !isSubmitting && activeWallets.isNotEmpty(),
                modifier = Modifier.defaultMinSize(minHeight = 44.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = AccentBlue)
            ) {
                Text("Save", style = MaterialTheme.typography.labelLarge, color = Color.White)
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

    if (showBorrowDatePicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = borrowDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { showBorrowDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                            borrowDate = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                        }
                        showBorrowDatePicker = false
                    }
                ) {
                    Text("OK", style = MaterialTheme.typography.labelLarge, color = AccentBlueText)
                }
            },
            dismissButton = {
                TextButton(onClick = { showBorrowDatePicker = false }) {
                    Text("Cancel", style = MaterialTheme.typography.labelLarge, color = TextMuted)
                }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }

    if (showDueDatePicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = (dueDate ?: borrowDate).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { showDueDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                            dueDate = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                        }
                        showDueDatePicker = false
                    }
                ) {
                    Text("OK", style = MaterialTheme.typography.labelLarge, color = AccentBlueText)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDueDatePicker = false }) {
                    Text("Cancel", style = MaterialTheme.typography.labelLarge, color = TextMuted)
                }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RecordRepaymentDialog(
    borrowing: DebtBorrowing,
    activeWallets: List<Account>,
    currency: String,
    errorMessage: String?,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (Long, String, LocalDate, String?) -> Unit
) {
    val focusManager = LocalFocusManager.current
    val isLent = borrowing.direction == DebtDirection.LENT
    var selectedAccountId by remember {
        mutableLongStateOf(activeWallets.firstOrNull { it.isDefault }?.id ?: activeWallets.first().id)
    }
    var amountInput by remember { mutableStateOf("") }
    var repaymentDate by remember { mutableStateOf(LocalDate.now()) }
    var noteInput by remember { mutableStateOf("") }
    var showDatePicker by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DarkCardSurface,
        title = {
            Column {
                Text(
                    text = if (isLent) "Record Collection" else "Record Repayment",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextWhite
                )
                Text(
                    text = "${borrowing.sourceName} · Remaining ${formatCurrency(borrowing.remainingAmount, currency)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextMuted
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (isLent) "Deposit Into Wallet / Bank Account" else "Pay From Wallet / Bank Account",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextMuted
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    activeWallets.forEach { acc ->
                        val isSelected = acc.id == selectedAccountId
                        FilterChip(
                            selected = isSelected,
                            onClick = { selectedAccountId = acc.id },
                            modifier = Modifier.defaultMinSize(minHeight = 44.dp),
                            shape = RoundedCornerShape(10.dp),
                            label = {
                                Text(
                                    text = "${acc.serialNumber}. ${acc.shortName} (${formatCurrency(acc.balance, currency)})",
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

                OutlinedTextField(
                    value = amountInput,
                    onValueChange = { amountInput = MainViewModel.filterDecimalInput(it) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Amount ($currency)", style = MaterialTheme.typography.bodyMedium) },
                    placeholder = { Text(borrowing.remainingAmount.toPlainString(), style = MaterialTheme.typography.bodyLarge) },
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

                TextButton(
                    onClick = { amountInput = borrowing.remainingAmount.toPlainString() },
                    modifier = Modifier.defaultMinSize(minHeight = 40.dp)
                ) {
                    Text(
                        text = "Settle Full (${formatCurrency(borrowing.remainingAmount, currency)})",
                        style = MaterialTheme.typography.labelLarge,
                        color = AccentBlueText
                    )
                }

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
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("Date", style = MaterialTheme.typography.bodyMedium, color = TextMuted)
                            Text(
                                text = formatExpandedLocalDate(repaymentDate),
                                style = MaterialTheme.typography.bodyLarge,
                                color = TextWhite
                            )
                        }
                        Icon(Icons.Rounded.CalendarMonth, contentDescription = null, tint = AccentBlueText)
                    }
                }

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
                    keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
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
                    onConfirm(selectedAccountId, amountInput, repaymentDate, noteInput)
                },
                enabled = !isSubmitting,
                modifier = Modifier.defaultMinSize(minHeight = 44.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = AccentBlue)
            ) {
                Text(
                    text = if (isLent) "Receive" else "Pay",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White
                )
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
            initialSelectedDateMillis = repaymentDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                            repaymentDate = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                        }
                        showDatePicker = false
                    }
                ) {
                    Text("OK", style = MaterialTheme.typography.labelLarge, color = AccentBlueText)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancel", style = MaterialTheme.typography.labelLarge, color = TextMuted)
                }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }
}
