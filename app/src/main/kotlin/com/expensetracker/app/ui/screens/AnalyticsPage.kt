package com.expensetracker.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.expensetracker.app.ui.components.BreakdownDonutChart
import com.expensetracker.app.ui.components.CategoryBreakdownRow
import com.expensetracker.app.ui.components.formatCurrency
import com.expensetracker.app.ui.state.AnalyticsViewMode
import com.expensetracker.app.ui.state.MainUiState
import com.expensetracker.app.ui.theme.AccentBlue
import com.expensetracker.app.ui.theme.AccentBlueSoft
import com.expensetracker.app.ui.theme.AccentBlueText
import com.expensetracker.app.ui.theme.BorderSubtle
import com.expensetracker.app.ui.theme.DarkCardSurface
import com.expensetracker.app.ui.theme.MonochromeAccentPalette
import com.expensetracker.app.ui.theme.TextMuted
import com.expensetracker.app.ui.theme.TextWhite
import com.expensetracker.core.model.StatsPeriod

@Composable
fun AnalyticsPage(
    state: MainUiState,
    scrollState: ScrollState = rememberScrollState(),
    onSelectPeriod: (StatsPeriod) -> Unit,
    onStepPeriod: (Int) -> Unit,
    onSelectViewMode: (AnalyticsViewMode) -> Unit,
    onOpenBudgetManagement: () -> Unit,
    modifier: Modifier = Modifier
) {
    val analytics = state.analytics
    val currency = state.userSettings.currencySymbol

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (state.isLoadingAnalytics) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = AccentBlue
            )
        }

        // Daily / Weekly / Monthly (default) / Yearly Selector (min 44dp touch height)
        PeriodSelectorBar(
            selected = state.analyticsPeriod,
            onSelect = onSelectPeriod
        )

        // Period Navigation (< December 2026 >)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = DarkCardSurface,
            border = BorderStroke(1.dp, BorderSubtle)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = { onStepPeriod(-1) },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        contentDescription = "Previous period",
                        tint = TextWhite
                    )
                }
                Text(
                    text = state.analyticsPeriodLabel,
                    style = MaterialTheme.typography.bodyLarge,
                    color = TextWhite,
                    textAlign = TextAlign.Center
                )
                IconButton(
                    onClick = { onStepPeriod(1) },
                    enabled = state.analyticsPeriodOffset < 0,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = "Next period",
                        tint = if (state.analyticsPeriodOffset < 0) {
                            TextWhite
                        } else {
                            TextMuted.copy(alpha = 0.35f)
                        }
                    )
                }
            }
        }

        // Expense / Income Toggle (single accent color, min 44dp touch height)
        ViewModeSegmentedToggle(
            selectedMode = state.analyticsViewMode,
            onSelect = onSelectViewMode
        )

        // Minimal Period Summary Card (1px border, zero shadow)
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
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    SummaryStatCell("Income", formatCurrency(analytics.totalIncome, currency))
                    SummaryStatCell("Expenses", formatCurrency(analytics.totalExpenses, currency))
                    SummaryStatCell("Balance", formatCurrency(analytics.netBalance, currency))
                }
                if (analytics.transferCount > 0) {
                    Text(
                        text = "Internal Transfers: ${formatCurrency(analytics.totalTransfers, currency)} (${analytics.transferCount})",
                        style = MaterialTheme.typography.bodyMedium,
                        color = AccentBlueText
                    )
                }
                if (analytics.debtRepaymentCount > 0) {
                    Text(
                        text = "Debt Repayments: ${formatCurrency(analytics.totalDebtRepayments, currency)} (${analytics.debtRepaymentCount}) · not counted as expenses",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextMuted
                    )
                }
                if (analytics.creditCardSettlementCount > 0) {
                    Text(
                        text = "Card Settlements: ${formatCurrency(analytics.totalCreditCardSettlements, currency)} (${analytics.creditCardSettlementCount}) · not counted as expenses",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextMuted
                    )
                }
            }
        }

        // Direct link to Budget Management
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 52.dp)
                .clip(RoundedCornerShape(16.dp))
                .clickable(onClick = onOpenBudgetManagement),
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
                Text(
                    text = "Budget Management",
                    style = MaterialTheme.typography.labelLarge,
                    color = AccentBlueText
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (state.budgets.isNotEmpty()) {
                        Text(
                            text = "${state.budgets.size} active",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextMuted
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = "Open Budget Management",
                        tint = AccentBlueText
                    )
                }
            }
        }

        val categories = when (state.analyticsViewMode) {
            AnalyticsViewMode.EXPENSE -> analytics.spendingByTag
            AnalyticsViewMode.INCOME -> analytics.incomeBySource
            AnalyticsViewMode.TRANSFERS -> analytics.transfersByRoute
        }
        val topItem = when (state.analyticsViewMode) {
            AnalyticsViewMode.EXPENSE -> analytics.topSpendingCategory
            AnalyticsViewMode.INCOME -> analytics.topIncomeSource
            AnalyticsViewMode.TRANSFERS -> analytics.topTransferRoute
        }
        val totalForMode = when (state.analyticsViewMode) {
            AnalyticsViewMode.EXPENSE -> analytics.totalExpenses
            AnalyticsViewMode.INCOME -> analytics.totalIncome
            AnalyticsViewMode.TRANSFERS -> analytics.totalTransfers
        }

        if (categories.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 48.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (state.analyticsViewMode == AnalyticsViewMode.TRANSFERS) {
                        "No transfers yet"
                    } else {
                        "No transactions yet"
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = TextMuted
                )
            }
        } else {
            // Spotlight Card (1px border, strict two-size typography)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = DarkCardSurface),
                border = BorderStroke(1.dp, BorderSubtle),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = when (state.analyticsViewMode) {
                            AnalyticsViewMode.EXPENSE -> "Most Spent On (${state.analyticsPeriod.label})"
                            AnalyticsViewMode.INCOME -> "Top Income Source (${state.analyticsPeriod.label})"
                            AnalyticsViewMode.TRANSFERS -> "Top Transfer Route (${state.analyticsPeriod.label})"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextMuted
                    )

                    topItem?.let { top ->
                        Text(
                            text = top.label,
                            style = MaterialTheme.typography.titleLarge,
                            color = TextWhite
                        )
                        Text(
                            text = "${formatCurrency(top.totalAmount, currency)} · ${String.format("%.1f", top.percentageOfTotal)}% (${top.transactionCount})",
                            style = MaterialTheme.typography.bodyLarge,
                            color = TextMuted
                        )
                    }
                }
            }

            // Monochromatic Breakdown Card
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
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        text = when (state.analyticsViewMode) {
                            AnalyticsViewMode.EXPENSE -> "Expense Breakdown"
                            AnalyticsViewMode.INCOME -> "Income Breakdown"
                            AnalyticsViewMode.TRANSFERS -> "Transfer Breakdown"
                        },
                        style = MaterialTheme.typography.titleLarge,
                        color = TextWhite
                    )

                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        BreakdownDonutChart(
                            categories = categories,
                            totalAmount = totalForMode,
                            centerLabel = when (state.analyticsViewMode) {
                                AnalyticsViewMode.EXPENSE -> "Spent"
                                AnalyticsViewMode.INCOME -> "Income"
                                AnalyticsViewMode.TRANSFERS -> "Moved"
                            },
                            currencySymbol = currency,
                            palette = MonochromeAccentPalette
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        categories.forEachIndexed { index, item ->
                            CategoryBreakdownRow(
                                item = item,
                                colorIndex = index,
                                currencySymbol = currency,
                                palette = MonochromeAccentPalette
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryStatCell(
    label: String,
    value: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = TextMuted
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            color = TextWhite
        )
    }
}

@Composable
private fun PeriodSelectorBar(
    selected: StatsPeriod,
    onSelect: (StatsPeriod) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = DarkCardSurface,
        border = BorderStroke(1.dp, BorderSubtle)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            StatsPeriod.entries.forEach { period ->
                val isSelected = selected == period
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isSelected) AccentBlue else Color.Transparent)
                        .clickable { onSelect(period) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = period.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isSelected) TextWhite else TextMuted
                    )
                }
            }
        }
    }
}

@Composable
private fun ViewModeSegmentedToggle(
    selectedMode: AnalyticsViewMode,
    onSelect: (AnalyticsViewMode) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = DarkCardSurface,
        border = BorderStroke(1.dp, BorderSubtle)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            AnalyticsViewMode.entries.forEach { mode ->
                val isSelected = selectedMode == mode
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isSelected) AccentBlueSoft else Color.Transparent)
                        .clickable { onSelect(mode) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = mode.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isSelected) TextWhite else TextMuted
                    )
                }
            }
        }
    }
}
