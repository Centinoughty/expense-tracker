package com.expensetracker.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.sp
import com.expensetracker.app.R

val PoppinsFontFamily = FontFamily(
    Font(R.font.poppins_regular, FontWeight.Normal),
    Font(R.font.poppins_medium, FontWeight.Medium),
    Font(R.font.poppins_semibold, FontWeight.SemiBold),
    Font(R.font.poppins_bold, FontWeight.Bold)
)

// Strict two-size Poppins hierarchy: Headings (20.sp) vs. Body (14.sp)
private val HeadingTextStyle = TextStyle(
    fontFamily = PoppinsFontFamily,
    fontWeight = FontWeight.SemiBold,
    fontSize = 20.sp,
    lineHeight = 26.sp,
    letterSpacing = (-0.2).sp,
    lineBreak = LineBreak.Simple
)

private val BodyTextStyle = TextStyle(
    fontFamily = PoppinsFontFamily,
    fontWeight = FontWeight.Normal,
    fontSize = 14.sp,
    lineHeight = 20.sp,
    letterSpacing = 0.sp,
    lineBreak = LineBreak.Simple
)

private val BodyStrongTextStyle = BodyTextStyle.copy(
    fontWeight = FontWeight.Medium
)

val AppTypography = Typography(
    displayLarge = HeadingTextStyle,
    displayMedium = HeadingTextStyle,
    displaySmall = HeadingTextStyle,
    headlineLarge = HeadingTextStyle,
    headlineMedium = HeadingTextStyle,
    headlineSmall = HeadingTextStyle,
    titleLarge = HeadingTextStyle,
    titleMedium = HeadingTextStyle,
    titleSmall = BodyStrongTextStyle,
    bodyLarge = BodyTextStyle,
    bodyMedium = BodyTextStyle,
    bodySmall = BodyTextStyle,
    labelLarge = BodyStrongTextStyle,
    labelMedium = BodyTextStyle,
    labelSmall = BodyTextStyle
)
