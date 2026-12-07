package com.expensetracker.app.ui.components

import java.math.BigDecimal
import java.text.DecimalFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val AMOUNT_FORMATTER = DecimalFormat("#,##0.00")
private val DATE_FORMATTER = DateTimeFormatter.ofPattern("MMM d, h:mm a")

fun formatCurrency(amount: BigDecimal, symbol: String): String {
    val absFormatted = AMOUNT_FORMATTER.format(amount.abs())
    return if (amount < BigDecimal.ZERO) "-$symbol$absFormatted" else "$symbol$absFormatted"
}

fun formatTimestamp(instant: Instant): String {
    return DATE_FORMATTER.format(instant.atZone(ZoneId.systemDefault()))
}
