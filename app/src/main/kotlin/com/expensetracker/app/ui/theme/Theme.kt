package com.expensetracker.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val MinimalBlackColors = darkColorScheme(
    primary = AccentBlue,
    onPrimary = TextWhite,
    primaryContainer = AccentBlueSoft,
    onPrimaryContainer = TextWhite,
    secondary = AccentBlue,
    onSecondary = TextWhite,
    secondaryContainer = AccentBlueSoft,
    onSecondaryContainer = TextWhite,
    error = AccentBlueText,
    errorContainer = DarkSurfaceElevated,
    background = BlackCanvas,
    onBackground = TextWhite,
    surface = DarkCardSurface,
    onSurface = TextWhite,
    surfaceVariant = DarkSurfaceElevated,
    onSurfaceVariant = TextMuted,
    outline = BorderSubtle
)

@Composable
fun ExpenseTrackerTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = MinimalBlackColors,
        typography = AppTypography,
        content = content
    )
}
