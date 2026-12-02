package com.expensetracker.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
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
import androidx.compose.ui.graphics.Brush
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
import com.expensetracker.app.ui.theme.ActionBlueBright
import com.expensetracker.app.ui.theme.ActionBlueDeep
import com.expensetracker.app.ui.theme.ExpenseCoral

@Composable
fun QuickExpenseScreen(
    state: MainUiState,
    onAmountChanged: (String) -> Unit,
    onTagChanged: (String) -> Unit,
    onSubmitExpense: () -> Unit,
    onFlipToDetails: () -> Unit,
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current

    var amountSelection by remember { mutableStateOf(TextRange.Zero) }
    var tagSelection by remember { mutableStateOf(TextRange.Zero) }

    LaunchedEffect(state.expenseAmountInput) {
        if (state.expenseAmountInput.isEmpty()) {
            amountSelection = TextRange.Zero
        } else {
            amountSelection = TextRange(
                amountSelection.start.coerceIn(0, state.expenseAmountInput.length),
                amountSelection.end.coerceIn(0, state.expenseAmountInput.length)
            )
        }
    }

    LaunchedEffect(state.expenseTagInput) {
        if (state.expenseTagInput.isEmpty()) {
            tagSelection = TextRange.Zero
        } else {
            tagSelection = TextRange(
                tagSelection.start.coerceIn(0, state.expenseTagInput.length),
                tagSelection.end.coerceIn(0, state.expenseTagInput.length)
            )
        }
    }

    val amountTextStyle = TextStyle(
        color = Color.White,
        fontSize = 52.sp,
        fontWeight = FontWeight.Bold
    )

    val tagTextStyle = TextStyle(
        color = Color.White.copy(alpha = 0.92f),
        fontSize = 16.sp,
        fontWeight = FontWeight.Normal,
        textAlign = TextAlign.Center
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 24.dp)
    ) {
        // Top flip button to switch to Details view
        IconButton(
            onClick = {
                focusManager.clearFocus()
                onFlipToDetails()
            },
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 8.dp)
                .size(40.dp)
                .semantics { contentDescription = "Switch to details view" },
            colors = IconButtonDefaults.iconButtonColors(
                containerColor = Color(0xFF141418),
                contentColor = Color.White.copy(alpha = 0.85f)
            )
        ) {
            Icon(
                imageVector = Icons.Rounded.SwapHoriz,
                contentDescription = "Flip view",
                modifier = Modifier.size(20.dp)
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Borderless large centered Rupees input with light-white "0" placeholder
            Row(
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "₹",
                    color = Color.White,
                    fontSize = 52.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.width(6.dp))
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
                                color = Color.White.copy(alpha = 0.45f)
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
                        cursorBrush = SolidColor(Color.White),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Decimal,
                            imeAction = ImeAction.Next
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Centered small borderless tag input directly below the amount input
            Box(
                modifier = Modifier.widthIn(min = 120.dp, max = 240.dp),
                contentAlignment = Alignment.Center
            ) {
                if (state.expenseTagInput.isEmpty()) {
                    Text(
                        text = "tag",
                        style = tagTextStyle.copy(
                            color = Color.White.copy(alpha = 0.35f)
                        ),
                        maxLines = 1
                    )
                }
                BasicTextField(
                    value = TextFieldValue(
                        text = state.expenseTagInput,
                        selection = tagSelection
                    ),
                    onValueChange = { newValue ->
                        tagSelection = newValue.selection
                        onTagChanged(newValue.text)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { contentDescription = "Expense tag" },
                    textStyle = tagTextStyle,
                    singleLine = true,
                    cursorBrush = SolidColor(Color.White),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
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

            Spacer(modifier = Modifier.height(10.dp))

            // Fixed-height slot for inline tag suggestions (zero UI shift)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp),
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
                                    .clip(RoundedCornerShape(50))
                                    .clickable {
                                        tagSelection = TextRange(suggestion.length)
                                        onTagChanged(suggestion)
                                    },
                                shape = RoundedCornerShape(50),
                                color = Color(0xFF1A1A1E)
                            ) {
                                Text(
                                    text = suggestion,
                                    color = Color.White.copy(alpha = 0.88f),
                                    fontSize = 13.sp,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Clean pill-shaped blue right-arrow enter button
            val hasInput = state.expenseAmountInput.isNotEmpty()
            CleanBlueSubmitButton(
                isSubmitting = state.isSubmittingExpense,
                isReady = hasInput,
                onClick = {
                    focusManager.clearFocus()
                    onSubmitExpense()
                }
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Fixed-height slot for errors/warnings (zero UI shift)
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
                        color = ExpenseCoral,
                        fontSize = 12.sp,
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
private fun CleanBlueSubmitButton(
    isSubmitting: Boolean,
    isReady: Boolean,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.93f else 1f,
        animationSpec = tween(durationMillis = 100),
        label = "submitButtonScale"
    )

    val buttonBrush = if (isReady) {
        Brush.horizontalGradient(listOf(ActionBlueBright, ActionBlueDeep))
    } else {
        Brush.horizontalGradient(
            listOf(
                ActionBlueBright.copy(alpha = 0.55f),
                ActionBlueDeep.copy(alpha = 0.55f)
            )
        )
    }

    Box(
        modifier = Modifier
            .scale(scale)
            .width(64.dp)
            .height(44.dp)
            .clip(RoundedCornerShape(50))
            .background(brush = buttonBrush)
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
