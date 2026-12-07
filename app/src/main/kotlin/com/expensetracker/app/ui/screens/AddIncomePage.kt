package com.expensetracker.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.expensetracker.app.ui.state.MainUiState
import com.expensetracker.app.ui.state.MainViewModel
import com.expensetracker.app.ui.theme.AccentBlue
import com.expensetracker.app.ui.theme.AccentBlueSoft
import com.expensetracker.app.ui.theme.AccentBlueText
import com.expensetracker.app.ui.theme.BorderSubtle
import com.expensetracker.app.ui.theme.DarkCardSurface
import com.expensetracker.app.ui.theme.DarkSurfaceElevated
import com.expensetracker.app.ui.theme.TextMuted
import com.expensetracker.app.ui.theme.TextWhite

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

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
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
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = "Record Income",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextWhite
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
                    label = { Text("Amount", style = MaterialTheme.typography.bodyMedium) },
                    placeholder = { Text("0.00", style = MaterialTheme.typography.titleLarge) },
                    prefix = {
                        Text(
                            text = "$currency ",
                            style = MaterialTheme.typography.titleLarge,
                            color = TextWhite
                        )
                    },
                    textStyle = MaterialTheme.typography.titleLarge.copy(color = TextWhite),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Next
                    ),
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AccentBlue,
                        focusedLabelColor = AccentBlueText,
                        unfocusedBorderColor = BorderSubtle
                    )
                )

                OutlinedTextField(
                    value = TextFieldValue(
                        text = state.incomeSourceInput,
                        selection = sourceSelection
                    ),
                    onValueChange = { newValue ->
                        sourceSelection = newValue.selection
                        onSourceChanged(newValue.text)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Category", style = MaterialTheme.typography.bodyMedium) },
                    placeholder = { Text("Salary, Freelance", style = MaterialTheme.typography.bodyLarge) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.AccountBalanceWallet,
                            contentDescription = null,
                            tint = TextMuted
                        )
                    },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = TextWhite),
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
                        focusedBorderColor = AccentBlue,
                        focusedLabelColor = AccentBlueText,
                        unfocusedBorderColor = BorderSubtle
                    )
                )

                // As-you-type autocomplete pills from Income categories (min 44dp touch target)
                AnimatedVisibility(
                    visible = state.incomeSourceSuggestions.isNotEmpty(),
                    enter = fadeIn(animationSpec = tween(140)),
                    exit = fadeOut(animationSpec = tween(120))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        state.incomeSourceSuggestions.forEach { suggestion ->
                            Surface(
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 44.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        sourceSelection = TextRange(suggestion.length)
                                        onSourceChanged(suggestion)
                                    },
                                shape = RoundedCornerShape(12.dp),
                                color = AccentBlueSoft,
                                border = BorderStroke(1.dp, AccentBlue)
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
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

                if (state.incomeCategories.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        state.incomeCategories.forEach { category ->
                            val isSelected = state.incomeSourceInput.equals(category.name, ignoreCase = true)
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    val next = if (isSelected) "" else category.name
                                    sourceSelection = TextRange(next.length)
                                    onSourceChanged(next)
                                },
                                modifier = Modifier.defaultMinSize(minHeight = 44.dp),
                                shape = RoundedCornerShape(12.dp),
                                label = {
                                    Text(
                                        text = category.name,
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

                Box(modifier = Modifier.fillMaxWidth()) {
                    androidx.compose.animation.AnimatedVisibility(visible = state.incomeError != null) {
                        Text(
                            text = state.incomeError.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = AccentBlueText
                        )
                    }
                }

                // Single primary action
                Button(
                    onClick = {
                        focusManager.clearFocus()
                        onSubmitIncome()
                    },
                    enabled = !state.isSubmittingIncome,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AccentBlue,
                        contentColor = Color.White,
                        disabledContainerColor = DarkSurfaceElevated
                    )
                ) {
                    if (state.isSubmittingIncome) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = Color.White,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Text(
                            text = "Add Income",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }
    }
}
