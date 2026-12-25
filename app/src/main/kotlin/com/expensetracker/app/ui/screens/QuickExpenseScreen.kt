package com.expensetracker.app.ui.screens

import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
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
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.expensetracker.app.ui.components.AmountExpressionPreview
import com.expensetracker.app.ui.components.filterAmountFieldValue
import com.expensetracker.app.ui.state.MainUiState
import com.expensetracker.core.model.Account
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
    onEvaluateAmount: () -> Unit,
    onTagChanged: (String) -> Unit,
    onNoteChanged: (String) -> Unit,
    onSubmitExpense: () -> Unit,
    onSelectAccount: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current
    val accounts = state.activeRegularAccounts.ifEmpty { listOf(state.activeAccount) }

    var amountSelection by remember { mutableStateOf(TextRange.Zero) }
    var tagSelection by remember { mutableStateOf(TextRange.Zero) }
    var noteSelection by remember { mutableStateOf(TextRange.Zero) }
    var walletMenuExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(state.expenseAmountInput) {
        amountSelection = if (state.expenseAmountInput.isEmpty()) {
            TextRange.Zero
        } else {
            val pos = state.expenseAmountInput.length
            TextRange(
                amountSelection.start.coerceIn(0, pos),
                amountSelection.end.coerceIn(0, pos)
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

    LaunchedEffect(state.expenseNoteInput) {
        noteSelection = if (state.expenseNoteInput.isEmpty()) {
            TextRange.Zero
        } else {
            TextRange(
                noteSelection.start.coerceIn(0, state.expenseNoteInput.length),
                noteSelection.end.coerceIn(0, state.expenseNoteInput.length)
            )
        }
    }

    val amountFontSize = when {
        state.expenseAmountInput.length <= 6 -> 48.sp
        state.expenseAmountInput.length <= 10 -> 36.sp
        else -> 26.sp
    }

    val amountTextStyle = TextStyle(
        fontFamily = PoppinsFontFamily,
        color = TextWhite,
        fontSize = amountFontSize,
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
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (state.activeAccount.isCreditCard) {
                        Surface(
                            color = AccentBlue.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "Card",
                                style = MaterialTheme.typography.labelSmall,
                                color = AccentBlueText,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    if (accounts.size > 1) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Select wallet",
                            tint = TextMuted,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                OriginAwareWalletMenu(
                    expanded = walletMenuExpanded,
                    accounts = accounts,
                    selectedAccountId = state.activeAccount.id,
                    onSelectAccount = { id ->
                        onSelectAccount(id)
                        walletMenuExpanded = false
                    },
                    onDismissRequest = { walletMenuExpanded = false }
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Borderless centered static amount input (adaptive sizing prevents horizontal scroll)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = state.userSettings.currencySymbol,
                    style = amountTextStyle
                )
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier.widthIn(min = 34.dp),
                    contentAlignment = Alignment.CenterStart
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
                            val updated = filterAmountFieldValue(newValue, state.expenseAmountInput)
                            amountSelection = updated.selection
                            onAmountChanged(updated.text)
                        },
                        modifier = Modifier
                            .matchParentSize()
                            .semantics { contentDescription = "Expense amount" },
                        textStyle = amountTextStyle,
                        singleLine = false,
                        maxLines = 1,
                        cursorBrush = SolidColor(AccentBlue),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Decimal,
                            imeAction = ImeAction.Next
                        ),
                        keyboardActions = KeyboardActions(
                            onNext = {
                                onEvaluateAmount()
                                focusManager.moveFocus(FocusDirection.Down)
                            }
                        )
                    )
                }
            }

            AmountExpressionPreview(
                rawInput = state.expenseAmountInput,
                currencySymbol = state.userSettings.currencySymbol,
                onApplyEvaluated = { evaluatedText ->
                    amountSelection = TextRange(evaluatedText.length)
                    onAmountChanged(evaluatedText)
                },
                modifier = Modifier.padding(top = 4.dp)
            )

            Spacer(modifier = Modifier.height(14.dp))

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
                        imeAction = ImeAction.Next
                    ),
                    keyboardActions = KeyboardActions(
                        onNext = { focusManager.moveFocus(FocusDirection.Down) }
                    )
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Centered optional note field for searchable transaction notes
            Box(
                modifier = Modifier
                    .widthIn(min = 140.dp, max = 260.dp)
                    .defaultMinSize(minHeight = 40.dp),
                contentAlignment = Alignment.Center
            ) {
                if (state.expenseNoteInput.isEmpty()) {
                    Text(
                        text = "add note (optional)",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = TextMuted.copy(alpha = 0.78f),
                            textAlign = TextAlign.Center
                        ),
                        maxLines = 1
                    )
                }
                BasicTextField(
                    value = TextFieldValue(
                        text = state.expenseNoteInput,
                        selection = noteSelection
                    ),
                    onValueChange = { newValue ->
                        val cleaned = newValue.text.replace("\n", " ").take(255)
                        noteSelection = TextRange(
                            newValue.selection.start.coerceIn(0, cleaned.length),
                            newValue.selection.end.coerceIn(0, cleaned.length)
                        )
                        onNoteChanged(cleaned)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { contentDescription = "Expense note" },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        color = TextWhite,
                        textAlign = TextAlign.Center
                    ),
                    singleLine = true,
                    cursorBrush = SolidColor(AccentBlue),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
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

@Composable
private fun OriginAwareWalletMenu(
    expanded: Boolean,
    accounts: List<Account>,
    selectedAccountId: Long,
    onSelectAccount: (Long) -> Unit,
    onDismissRequest: () -> Unit
) {
    val transitionState = remember { MutableTransitionState(false) }
    transitionState.targetState = expanded
    if (!transitionState.currentState && !transitionState.targetState) return

    val density = LocalDensity.current
    val gapPx = remember(density) { with(density) { 6.dp.roundToPx() } }
    val marginPx = remember(density) { with(density) { 16.dp.roundToPx() } }
    var resolvedOrigin by remember { mutableStateOf(TransformOrigin(0.5f, 0f)) }

    val positionProvider = remember(gapPx, marginPx) {
        object : PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: IntRect,
                windowSize: IntSize,
                layoutDirection: LayoutDirection,
                popupContentSize: IntSize
            ): IntOffset {
                val anchorCenterX = anchorBounds.left + anchorBounds.width / 2
                val maxX = (windowSize.width - popupContentSize.width - marginPx).coerceAtLeast(marginPx)
                val x = (anchorCenterX - popupContentSize.width / 2).coerceIn(marginPx, maxX)

                val spaceBelow = windowSize.height - anchorBounds.bottom - marginPx
                val spaceAbove = anchorBounds.top - marginPx
                val opensBelow = spaceBelow >= popupContentSize.height + gapPx || spaceBelow >= spaceAbove

                val y = if (opensBelow) {
                    (anchorBounds.bottom + gapPx)
                        .coerceAtMost((windowSize.height - popupContentSize.height - marginPx).coerceAtLeast(marginPx))
                } else {
                    (anchorBounds.top - popupContentSize.height - gapPx).coerceAtLeast(marginPx)
                }

                val pivotX = ((anchorCenterX - x).toFloat() / popupContentSize.width.coerceAtLeast(1))
                    .coerceIn(0.05f, 0.95f)
                val pivotY = if (opensBelow) 0f else 1f
                resolvedOrigin = TransformOrigin(pivotX, pivotY)

                return IntOffset(x, y)
            }
        }
    }

    val transition = rememberTransition(transitionState, label = "originWalletMenu")
    val scale by transition.animateFloat(
        transitionSpec = { tween(durationMillis = 160) },
        label = "menuScale"
    ) { isOpen ->
        if (isOpen) 1f else 0.84f
    }
    val alpha by transition.animateFloat(
        transitionSpec = { tween(durationMillis = 130) },
        label = "menuAlpha"
    ) { isOpen ->
        if (isOpen) 1f else 0f
    }

    Popup(
        popupPositionProvider = positionProvider,
        onDismissRequest = onDismissRequest,
        properties = PopupProperties(focusable = true)
    ) {
        Surface(
            modifier = Modifier
                .widthIn(min = 210.dp, max = 300.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    this.alpha = alpha
                    transformOrigin = resolvedOrigin
                },
            shape = RoundedCornerShape(14.dp),
            color = DarkCardSurface,
            border = BorderStroke(1.dp, BorderSubtle),
            shadowElevation = 8.dp
        ) {
            Column(modifier = Modifier.padding(vertical = 6.dp)) {
                accounts.forEach { acc ->
                    val isSelected = acc.id == selectedAccountId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 46.dp)
                            .clickable { onSelectAccount(acc.id) }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "${acc.name} (${acc.shortName})",
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (isSelected) AccentBlueText else TextWhite,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (acc.isCreditCard) {
                                Surface(
                                    color = AccentBlue.copy(alpha = 0.18f),
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = "Card",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = AccentBlueText,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        if (isSelected) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = AccentBlueText,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
