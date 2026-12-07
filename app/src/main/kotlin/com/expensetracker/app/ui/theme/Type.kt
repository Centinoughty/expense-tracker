package com.expensetracker.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Strict two-size sans-serif hierarchy: Headings (20.sp) vs. Body (14.sp)
private val HeadingTextStyle = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = FontWeight.SemiBold,
    fontSize = 20.sp,
    lineHeight = 26.sp,
    letterSpacing = (-0.3).sp
)

private val BodyTextStyle = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = FontWeight.Normal,
    fontSize = 14.sp,
    lineHeight = 20.sp,
    letterSpacing = 0.sp
)

private val BodyStrongTextStyle = BodyTextStyle.copy(
    fontWeight = FontWeight.Medium
)

val AppTypography = Typography(
    displaySmall = HeadingTextStyle,
    headlineMedium = HeadingTextStyle,
    titleLarge = HeadingTextStyle,
    titleMedium = HeadingTextStyle,
    bodyLarge = BodyTextStyle,
    bodyMedium = BodyTextStyle,
    labelLarge = BodyStrongTextStyle,
    labelMedium = BodyTextStyle
)
