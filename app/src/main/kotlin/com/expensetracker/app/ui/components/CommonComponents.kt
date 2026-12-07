package com.expensetracker.app.ui.components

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
