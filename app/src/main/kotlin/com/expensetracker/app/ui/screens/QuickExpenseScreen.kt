package com.expensetracker.app.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.expensetracker.app.ui.state.MainUiState
import com.expensetracker.app.ui.state.MainViewModel
import com.expensetracker.app.ui.theme.AccentBlue
import com.expensetracker.app.ui.theme.AccentBlueText
import com.expensetracker.app.ui.theme.BlackCanvas
import com.expensetracker.app.ui.theme.BorderSubtle
import com.expensetracker.app.ui.theme.DarkCardSurface
import com.expensetracker.app.ui.theme.PoppinsFontFamily
import com.expensetracker.app.ui.theme.TextMuted
import com.expensetracker.app.ui.theme.TextWhite

@Composable
fun QuickExpenseScreen(
    state: MainUiState,
    onAmountChanged: (String) -> Unit,
    onTagChanged: (String) -> Unit,
    onSubmitExpense: () -> Unit,
    onSelectAccount: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current
    val accounts = state.activeRegularAccounts.ifEmpty { listOf(state.activeAccount) }

    var amountSelection by remember { mutableStateOf(TextRange.Zero) }
    var tagSelection by remember { mutableStateOf(TextRange.Zero) }
    var walletMenuExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(state.expenseAmountInput) {
        amountSelection = if (state.expenseAmountInput.isEmpty()) {
            TextRange.Zero
        } else {
            TextRange(
                amountSelection.start.coerceIn(0, state.expenseAmountInput.length),
                amountSelection.end.coerceIn(0, state.expenseAmountInput.length)
            )
        }
    }

    LaunchedEffect(state.expenseTagInput) {
        tagSelection = if (state.expenseTagInput.isEmpty()) {
            TextRange.Zero
        } else {
            TextRange(
                tagSelection.start.coerceIn(0, state.expenseTagInput.length),
                tagSelection.end.coerceIn(0, state.expenseTagInput.length)
            )
        }
    }

    val amountTextStyle = TextStyle(
        fontFamily = PoppinsFontFamily,
        color = TextWhite,
        fontSize = 48.sp,
        fontWeight = FontWeight.Bold
    )

    val tagTextStyle = MaterialTheme.typography.bodyLarge.copy(
        color = TextWhite,
        textAlign = TextAlign.Center
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(BlackCanvas)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(16.dp)
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Subtle clickable wallet dropdown (no swipe gesture, no "Recording in #N")
            Box {
                Row(
                    modifier = Modifier
                        .defaultMinSize(minHeight = 44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { walletMenuExpanded = true }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "${state.activeAccount.name} (${state.activeAccount.shortName})",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (accounts.size > 1) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Select wallet",
                            tint = TextMuted,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                DropdownMenu(
                    expanded = walletMenuExpanded,
                    onDismissRequest = { walletMenuExpanded = false },
                    containerColor = DarkCardSurface
                ) {
                    accounts.forEach { acc ->
                        val isSelected = acc.id == state.activeAccount.id
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "${acc.name} (${acc.shortName})",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = if (isSelected) AccentBlueText else TextWhite
                                )
                            },
                            trailingIcon = if (isSelected) {
                                {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = AccentBlueText,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            } else {
                                null
                            },
                            onClick = {
                                onSelectAccount(acc.id)
                                walletMenuExpanded = false
                            }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Borderless centered Rupees amount input
            Row(
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = state.userSettings.currencySymbol,
                    style = amountTextStyle
                )
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .widthIn(min = 34.dp, max = 260.dp)
                        .clipToBounds(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = state.expenseAmountInput.ifEmpty { "0" },
                        style = amountTextStyle,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.alpha(0f)
                    )
                    if (state.expenseAmountInput.isEmpty()) {
                        Text(
                            text = "0",
                            style = amountTextStyle.copy(
                                color = TextWhite.copy(alpha = 0.35f)
                            ),
                            maxLines = 1
                        )
                    }
                    BasicTextField(
                        value = TextFieldValue(
                            text = state.expenseAmountInput,
                            selection = amountSelection
                        ),
                        onValueChange = { newValue ->
                            val wasEmpty = state.expenseAmountInput.isEmpty()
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
                        modifier = Modifier
                            .matchParentSize()
                            .semantics { contentDescription = "Expense amount" },
                        textStyle = amountTextStyle,
                        singleLine = true,
                        cursorBrush = SolidColor(AccentBlue),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Decimal,
                            imeAction = ImeAction.Next
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Centered small borderless tag input (>= 44dp touch height)
            Box(
                modifier = Modifier
                    .widthIn(min = 140.dp, max = 240.dp)
                    .defaultMinSize(minHeight = 44.dp),
                contentAlignment = Alignment.Center
            ) {
                if (state.expenseTagInput.isEmpty()) {
                    Text(
                        text = "category",
                        style = tagTextStyle.copy(color = TextMuted),
                        maxLines = 1
                    )
                }
                BasicTextField(
                    value = TextFieldValue(
                        text = state.expenseTagInput,
                        selection = tagSelection
                    ),
                    onValueChange = { newValue ->
                        val formatted = com.expensetracker.core.validation.InputValidator
                            .formatCategoryLiveInput(newValue.text)
                        val cursor = if (formatted != newValue.text) {
                            formatted.length
                        } else {
                            newValue.selection.start.coerceIn(0, formatted.length)
                        }
                        tagSelection = TextRange(cursor)
                        onTagChanged(newValue.text)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { contentDescription = "Expense tag" },
                    textStyle = tagTextStyle,
                    singleLine = true,
                    cursorBrush = SolidColor(AccentBlue),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            focusManager.clearFocus()
                            onSubmitExpense()
                        }
                    )
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Fixed-height slot for inline tag suggestions (zero layout shift, >= 44dp touch target)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                contentAlignment = Alignment.Center
            ) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = state.tagSuggestions.isNotEmpty(),
                    enter = fadeIn(animationSpec = tween(140)),
                    exit = fadeOut(animationSpec = tween(120))
                ) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        state.tagSuggestions.forEach { suggestion ->
                            Surface(
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 44.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        tagSelection = TextRange(suggestion.length)
                                        onTagChanged(suggestion)
                                    },
                                shape = RoundedCornerShape(12.dp),
                                color = DarkCardSurface,
                                border = BorderStroke(1.dp, BorderSubtle)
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
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Single primary action: clean solid-accent right-arrow button (68x48dp)
            val hasInput = state.expenseAmountInput.isNotEmpty()
            MinimalSubmitButton(
                isSubmitting = state.isSubmittingExpense,
                isReady = hasInput,
                onClick = {
                    focusManager.clearFocus()
                    onSubmitExpense()
                }
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Fixed-height slot for errors (zero layout shift)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(24.dp),
                contentAlignment = Alignment.Center
            ) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = state.expenseError != null,
                    enter = fadeIn(animationSpec = tween(140)),
                    exit = fadeOut(animationSpec = tween(120))
                ) {
                    Text(
                        text = state.expenseError.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = AccentBlueText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun MinimalSubmitButton(
    isSubmitting: Boolean,
    isReady: Boolean,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.95f else 1f,
        animationSpec = tween(durationMillis = 100),
        label = "submitButtonScale"
    )

    val containerColor = if (isReady) AccentBlue else AccentBlue.copy(alpha = 0.45f)

    Box(
        modifier = Modifier
            .scale(scale)
            .width(72.dp)
            .height(48.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(color = containerColor)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = !isSubmitting,
                role = Role.Button,
                onClick = onClick
            )
            .semantics { contentDescription = "Enter expense" },
        contentAlignment = Alignment.Center
    ) {
        if (isSubmitting) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                color = Color.White,
                strokeWidth = 2.dp
            )
        } else {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = "Enter",
                modifier = Modifier.size(22.dp),
                tint = Color.White
            )
        }
    }
}
