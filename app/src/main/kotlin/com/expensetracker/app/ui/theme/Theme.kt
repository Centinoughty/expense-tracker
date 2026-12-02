package com.expensetracker.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val PureBlackColors = darkColorScheme(
    primary = ActionBlueBright,
    onPrimary = TextWhite,
    primaryContainer = ActionBlueContainer,
    onPrimaryContainer = ActionBlueOnContainer,
    secondary = IncomeEmerald,
    onSecondary = BlackCanvas,
    secondaryContainer = IncomeEmeraldSoft,
    onSecondaryContainer = IncomeEmerald,
    error = ExpenseCoral,
    errorContainer = ExpenseCoralSoft,
    background = BlackCanvas,
    onBackground = TextWhite,
    surface = DarkCardSurface,
    onSurface = TextWhite,
    surfaceVariant = DarkSurfaceElevated,
    onSurfaceVariant = TextMuted,
    outline = DarkOutline
)

@Composable
fun ExpenseTrackerTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = PureBlackColors,
        typography = AppTypography,
        content = content
    )
}
