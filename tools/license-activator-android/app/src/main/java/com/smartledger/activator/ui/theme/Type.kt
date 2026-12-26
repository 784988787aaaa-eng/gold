package com.smartledger.activator.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.sp
import com.smartledger.activator.R

val CairoFontFamily = FontFamily(
    Font(R.font.cairo, FontWeight.Normal),
    Font(R.font.cairo_medium, FontWeight.Medium),
    Font(R.font.cairo_semibold, FontWeight.SemiBold),
    Font(R.font.cairo_bold, FontWeight.Bold),
    Font(R.font.cairo_bold, FontWeight.ExtraBold)
)

private val ArabicPlatform = PlatformTextStyle(includeFontPadding = false)
private val ArabicLineHeight = LineHeightStyle(
    alignment = LineHeightStyle.Alignment.Center,
    trim = LineHeightStyle.Trim.None
)

private fun cairoStyle(size: Float, line: Float, weight: FontWeight) = TextStyle(
    fontFamily = CairoFontFamily,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = 0.sp,
    platformStyle = ArabicPlatform,
    lineHeightStyle = ArabicLineHeight
)

val ActivatorTypography = Typography(
    headlineLarge = cairoStyle(22f, 30f, FontWeight.Bold),
    headlineMedium = cairoStyle(19f, 27f, FontWeight.Bold),
    titleLarge = cairoStyle(17f, 25f, FontWeight.Bold),
    titleMedium = cairoStyle(15f, 22f, FontWeight.SemiBold),
    titleSmall = cairoStyle(13.5f, 20f, FontWeight.SemiBold),
    bodyLarge = cairoStyle(14.5f, 22f, FontWeight.Normal),
    bodyMedium = cairoStyle(13f, 20f, FontWeight.Normal),
    bodySmall = cairoStyle(11.5f, 17f, FontWeight.Normal),
    labelLarge = cairoStyle(13.5f, 20f, FontWeight.Bold),
    labelMedium = cairoStyle(12f, 18f, FontWeight.Medium),
    labelSmall = cairoStyle(10.5f, 15f, FontWeight.Medium)
)
