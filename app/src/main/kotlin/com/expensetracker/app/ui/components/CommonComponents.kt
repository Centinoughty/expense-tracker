package com.expensetracker.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.expensetracker.app.ui.theme.IncomeEmerald
import com.expensetracker.core.model.LocalDatabaseInfo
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

@Composable
fun LocalDatabaseBadge(
    databaseInfo: LocalDatabaseInfo,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val dotColor = if (databaseInfo.isReady) IncomeEmerald else Color(0xFFF59E0B)
    val label = if (databaseInfo.isReady) "Local DB" else "Initializing..."

    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Medium
            )
        }
    }
}
