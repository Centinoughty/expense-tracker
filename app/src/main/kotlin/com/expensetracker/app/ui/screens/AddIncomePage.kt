package com.expensetracker.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.expensetracker.app.ui.components.formatCurrency
import com.expensetracker.app.ui.state.MainUiState
import com.expensetracker.app.ui.state.MainViewModel
import com.expensetracker.app.ui.theme.BlackCanvas
import com.expensetracker.app.ui.theme.DarkCardSurface
import com.expensetracker.app.ui.theme.DarkOutline
import com.expensetracker.app.ui.theme.ExpenseCoral
import com.expensetracker.app.ui.theme.IncomeEmerald
import com.expensetracker.app.ui.theme.IncomeEmeraldSoft

private val DEFAULT_INCOME_SOURCES = listOf(
    "Salary",
    "Freelance",
    "Business",
    "Bonus",
    "Investments",
    "Gift"
)

@Composable
fun AddIncomePage(
    state: MainUiState,
    onAmountChanged: (String) -> Unit,
    onSourceChanged: (String) -> Unit,
    onSubmitIncome: () -> Unit,
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current
    val currency = state.userSettings.currencySymbol

    var amountSelection by remember { mutableStateOf(TextRange.Zero) }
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

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Total income summary card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = IncomeEmeraldSoft),
            border = BorderStroke(1.dp, IncomeEmerald.copy(alpha = 0.25f))
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Text(
                    text = "Total Recorded Income",
                    style = MaterialTheme.typography.labelLarge,
                    color = IncomeEmerald
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = formatCurrency(state.analytics.totalIncome, currency),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Text(
                    text = "${state.analytics.incomeCount} income entries",
                    style = MaterialTheme.typography.bodyMedium,
                    color = IncomeEmerald.copy(alpha = 0.85f)
                )
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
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
                    text = "Record Income",
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White
                )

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
                    label = { Text("Income Amount") },
                    placeholder = { Text("0.00") },
                    prefix = {
                        Text(
                            text = "$currency ",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    },
                    textStyle = MaterialTheme.typography.headlineMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    ),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Next
                    ),
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = IncomeEmerald,
                        focusedLabelColor = IncomeEmerald,
                        unfocusedBorderColor = DarkOutline
                    )
                )

                OutlinedTextField(
                    value = state.incomeSourceInput,
                    onValueChange = onSourceChanged,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Income Source") },
                    placeholder = { Text("e.g., Salary, Freelance, Dividend") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.AccountBalanceWallet,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            focusManager.clearFocus()
                            onSubmitIncome()
                        }
                    ),
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = IncomeEmerald,
                        focusedLabelColor = IncomeEmerald,
                        unfocusedBorderColor = DarkOutline
                    )
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DEFAULT_INCOME_SOURCES.forEach { source ->
                        val isSelected = state.incomeSourceInput.equals(source, ignoreCase = true)
                        FilterChip(
                            selected = isSelected,
                            onClick = { onSourceChanged(if (isSelected) "" else source) },
                            label = { Text(source) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = IncomeEmeraldSoft,
                                selectedLabelColor = IncomeEmerald
                            )
                        )
                    }
                }

                AnimatedVisibility(visible = state.incomeError != null) {
                    Text(
                        text = state.incomeError.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = ExpenseCoral
                    )
                }

                Button(
                    onClick = {
                        focusManager.clearFocus()
                        onSubmitIncome()
                    },
                    enabled = !state.isSubmittingIncome,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = IncomeEmerald,
                        contentColor = BlackCanvas
                    )
                ) {
                    if (state.isSubmittingIncome) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = BlackCanvas,
                            strokeWidth = 2.5.dp
                        )
                    } else {
                        Text(
                            text = "Add Income",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
