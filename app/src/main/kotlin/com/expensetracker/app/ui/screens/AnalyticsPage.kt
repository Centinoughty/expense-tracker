package com.expensetracker.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.expensetracker.app.ui.components.BreakdownDonutChart
import com.expensetracker.app.ui.components.CategoryBreakdownRow
import com.expensetracker.app.ui.components.formatCurrency
import com.expensetracker.app.ui.state.AnalyticsViewMode
import com.expensetracker.app.ui.state.MainUiState
import com.expensetracker.app.ui.theme.ActionBlueBright
import com.expensetracker.app.ui.theme.ActionBlueContainer
import com.expensetracker.app.ui.theme.ActionBlueOnContainer
import com.expensetracker.app.ui.theme.ChartPalette
import com.expensetracker.app.ui.theme.DarkCardSurface
import com.expensetracker.app.ui.theme.DarkOutline
import com.expensetracker.app.ui.theme.DarkSurfaceElevated
import com.expensetracker.app.ui.theme.ExpenseCoral
import com.expensetracker.app.ui.theme.IncomeEmerald
import com.expensetracker.app.ui.theme.IncomeEmeraldSoft
import com.expensetracker.core.model.StatsPeriod

private val INCOME_PALETTE = listOf(
    Color(0xFF34D399),
    Color(0xFF22D3EE),
    Color(0xFF3B82F6),
    Color(0xFFA78BFA),
    Color(0xFFFBBF24),
    Color(0xFF94A3B8)
)

@Composable
fun AnalyticsPage(
    state: MainUiState,
    onSelectPeriod: (StatsPeriod) -> Unit,
    onStepPeriod: (Int) -> Unit,
    onSelectViewMode: (AnalyticsViewMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val analytics = state.analytics
    val currency = state.userSettings.currencySymbol

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (state.isLoadingAnalytics) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = ActionBlueBright
            )
        }

        // Daily / Weekly / Monthly (default) / Yearly Selector
        PeriodSelectorBar(
            selected = state.analyticsPeriod,
            onSelect = onSelectPeriod
        )

        // Period Navigation (< December 2026 >)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = DarkCardSurface,
            border = BorderStroke(1.dp, DarkOutline)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = { onStepPeriod(-1) }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        contentDescription = "Previous period",
                        tint = Color.White
                    )
                }
                Text(
                    text = state.analyticsPeriodLabel,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
                IconButton(
                    onClick = { onStepPeriod(1) },
                    enabled = state.analyticsPeriodOffset < 0
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = "Next period",
                        tint = if (state.analyticsPeriodOffset < 0) {
                            Color.White
                        } else {
                            Color.White.copy(alpha = 0.25f)
                        }
                    )
                }
            }
        }

        // Two Views Toggle: Expense vs Income
        ViewModeSegmentedToggle(
            selectedMode = state.analyticsViewMode,
            onSelect = onSelectViewMode
        )

        // Period Cash Flow Overview Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = DarkCardSurface),
            border = BorderStroke(1.dp, DarkOutline)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "Income",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = formatCurrency(analytics.totalIncome, currency),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = IncomeEmerald
                    )
                }
                Column {
                    Text(
                        text = "Expenses",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = formatCurrency(analytics.totalExpenses, currency),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = ExpenseCoral
                    )
                }
                Column {
                    Text(
                        text = "Balance",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = formatCurrency(analytics.netBalance, currency),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (analytics.netBalance.signum() >= 0) IncomeEmerald else ExpenseCoral
                    )
                }
            }
        }

        val isExpenseMode = state.analyticsViewMode == AnalyticsViewMode.EXPENSE
        val categories = if (isExpenseMode) analytics.spendingByTag else analytics.incomeBySource
        val topItem = if (isExpenseMode) analytics.topSpendingCategory else analytics.topIncomeSource
        val totalForMode = if (isExpenseMode) analytics.totalExpenses else analytics.totalIncome
        val palette = if (isExpenseMode) ChartPalette else INCOME_PALETTE

        if (categories.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 48.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No transactions yet",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            // Spotlight Card
            val cardBg = if (isExpenseMode) ActionBlueContainer else IncomeEmeraldSoft
            val accentColor = if (isExpenseMode) ActionBlueOnContainer else IncomeEmerald
            val borderColor = if (isExpenseMode) ActionBlueBright.copy(alpha = 0.3f) else IncomeEmerald.copy(alpha = 0.3f)
            val spotlightTitle = if (isExpenseMode) {
                "Most Spent On (${state.analyticsPeriod.label})"
            } else {
                "Top Income Source (${state.analyticsPeriod.label})"
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = cardBg),
                border = BorderStroke(1.dp, borderColor)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.TrendingUp,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = spotlightTitle,
                            style = MaterialTheme.typography.labelLarge,
                            color = accentColor
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    topItem?.let { top ->
                        Text(
                            text = top.label,
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "${formatCurrency(top.totalAmount, currency)} (${String.format("%.1f", top.percentageOfTotal)}% · ${top.transactionCount} entries)",
                            style = MaterialTheme.typography.bodyLarge,
                            color = accentColor.copy(alpha = 0.9f)
                        )
                    }
                }
            }

            // Donut Chart & Ranked Breakdown
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = DarkCardSurface),
                border = BorderStroke(1.dp, DarkOutline)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        text = if (isExpenseMode) "Where Expenses Go" else "Income by Source",
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White
                    )

                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        BreakdownDonutChart(
                            categories = categories,
                            totalAmount = totalForMode,
                            centerLabel = if (isExpenseMode) "Total Spent" else "Total Income",
                            currencySymbol = currency,
                            palette = palette
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        categories.forEachIndexed { index, item ->
                            CategoryBreakdownRow(
                                item = item,
                                colorIndex = index,
                                currencySymbol = currency,
                                palette = palette
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PeriodSelectorBar(
    selected: StatsPeriod,
    onSelect: (StatsPeriod) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = DarkCardSurface,
        border = BorderStroke(1.dp, DarkOutline)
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
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isSelected) ActionBlueBright else Color.Transparent)
                        .clickable { onSelect(period) }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = period.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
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
        shape = RoundedCornerShape(14.dp),
        color = DarkSurfaceElevated
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            AnalyticsViewMode.entries.forEach { mode ->
                val isSelected = selectedMode == mode
                val activeColor = if (mode == AnalyticsViewMode.EXPENSE) ExpenseCoral else IncomeEmerald
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isSelected) activeColor.copy(alpha = 0.18f) else Color.Transparent)
                        .clickable { onSelect(mode) }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = mode.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isSelected) activeColor else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }
    }
}
