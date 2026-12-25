package com.expensetracker.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.expensetracker.app.ui.theme.AccentBlue
import com.expensetracker.app.ui.theme.AccentBlueText
import com.expensetracker.app.ui.theme.TextMuted
import com.expensetracker.core.validation.AmountExpressionEvaluator
import com.expensetracker.core.validation.InputValidator
import java.math.BigDecimal
import java.text.DecimalFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val AMOUNT_FORMATTER = DecimalFormat("#,##0.00")
private val DATE_FORMATTER = DateTimeFormatter.ofPattern("MMM d, h:mm a", Locale.ENGLISH)
private val EXPANDED_DATE_FORMATTER = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH)

fun formatCurrency(amount: BigDecimal, symbol: String): String {
    val absFormatted = AMOUNT_FORMATTER.format(amount.abs())
    return if (amount < BigDecimal.ZERO) "-$symbol$absFormatted" else "$symbol$absFormatted"
}

fun formatTimestamp(instant: Instant): String {
    return DATE_FORMATTER.format(instant.atZone(ZoneId.systemDefault()))
}

fun formatExpandedDate(instant: Instant): String {
    return EXPANDED_DATE_FORMATTER.format(instant.atZone(ZoneId.systemDefault()))
}

fun formatExpandedLocalDate(date: LocalDate): String {
    return EXPANDED_DATE_FORMATTER.format(date)
}

/** Filters live decimal/math expression input and computes the updated cursor range. */
fun filterAmountFieldValue(newValue: TextFieldValue, previousText: String): TextFieldValue {
    val wasEmpty = previousText.isEmpty()
    val filtered = InputValidator.filterDecimalInput(newValue.text)
    val selection = if (wasEmpty && newValue.text.startsWith(".")) {
        TextRange(filtered.length)
    } else if (filtered != newValue.text) {
        TextRange(filtered.length)
    } else {
        TextRange(
            newValue.selection.start.coerceIn(0, filtered.length),
            newValue.selection.end.coerceIn(0, filtered.length)
        )
    }
    return TextFieldValue(text = filtered, selection = selection)
}

/**
 * Displays the live evaluated amount for inline math expressions.
 * Tapping a valid positive suggestion invokes [onApplyEvaluated] to replace the equation.
 */
@Composable
fun AmountExpressionPreview(
    rawInput: String,
    currencySymbol: String,
    onApplyEvaluated: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (!AmountExpressionEvaluator.containsOperator(rawInput)) return
    val evaluated = AmountExpressionEvaluator.evaluateOrNull(rawInput)
    val replacementText = evaluated
        ?.takeIf { it > BigDecimal.ZERO && it <= InputValidator.MAX_AMOUNT }
        ?.let { AmountExpressionEvaluator.formatPlainAmount(it) }

    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 44.dp)
            .clip(RoundedCornerShape(10.dp))
            .then(
                if (replacementText != null) {
                    Modifier.clickable(
                        role = Role.Button,
                        onClickLabel = "Apply $replacementText"
                    ) {
                        onApplyEvaluated(replacementText)
                    }
                } else {
                    Modifier
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = if (replacementText != null) AccentBlue.copy(alpha = 0.14f) else Color.Transparent,
            shape = RoundedCornerShape(8.dp),
            border = if (replacementText != null) {
                BorderStroke(1.dp, AccentBlue.copy(alpha = 0.35f))
            } else {
                null
            }
        ) {
            Text(
                text = if (evaluated != null) {
                    "= ${formatCurrency(evaluated, currencySymbol)}"
                } else {
                    "= ..."
                },
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = if (replacementText != null) AccentBlueText else TextMuted,
                modifier = Modifier.padding(
                    horizontal = if (replacementText != null) 12.dp else 4.dp,
                    vertical = 6.dp
                )
            )
        }
    }
}
