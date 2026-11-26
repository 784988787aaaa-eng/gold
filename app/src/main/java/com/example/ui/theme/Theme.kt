package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

@Immutable
data class GoldSemanticColors(
  val hairlineBorder: Color,
  val mutedText: Color,
  val profitText: Color,
  val profitContainer: Color,
  val lossText: Color,
  val lossContainer: Color,
)

val LocalGoldSemanticColors = staticCompositionLocalOf {
  GoldSemanticColors(
    hairlineBorder = LightBorder,
    mutedText = LightOnSurfaceMuted,
    profitText = LightProfitGreen,
    profitContainer = LightProfitContainer,
    lossText = LightLossRed,
    lossContainer = LightLossContainer,
  )
}

private val LightColorScheme =
  lightColorScheme(
    primary = LightPrimaryGold,
    onPrimary = LightOnPrimaryGold,
    primaryContainer = LightGoldContainer,
    onPrimaryContainer = LightOnGoldContainer,
    secondary = LightSecondarySlate,
    onSecondary = Color.White,
    background = LightBackground,
    onBackground = LightOnBackground,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceMuted,
    outline = LightBorder,
  )

private val DarkColorScheme =
  darkColorScheme(
    primary = DarkPrimaryGold,
    onPrimary = DarkOnPrimaryGold,
    primaryContainer = DarkGoldContainer,
    onPrimaryContainer = DarkOnGoldContainer,
    secondary = DarkSecondarySlate,
    onSecondary = DarkBackground,
    background = DarkBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceMuted,
    outline = DarkBorder,
  )

private val GoldShapes =
  Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp),
  )

@Composable
fun GoldCalculatorTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  content: @Composable () -> Unit,
) {
  val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
  val semanticColors =
    if (darkTheme) {
      GoldSemanticColors(
        hairlineBorder = DarkBorder,
        mutedText = DarkOnSurfaceMuted,
        profitText = DarkProfitGreen,
        profitContainer = DarkProfitContainer,
        lossText = DarkLossRed,
        lossContainer = DarkLossContainer,
      )
    } else {
      GoldSemanticColors(
        hairlineBorder = LightBorder,
        mutedText = LightOnSurfaceMuted,
        profitText = LightProfitGreen,
        profitContainer = LightProfitContainer,
        lossText = LightLossRed,
        lossContainer = LightLossContainer,
      )
    }

  CompositionLocalProvider(
    LocalLayoutDirection provides LayoutDirection.Rtl,
    LocalGoldSemanticColors provides semanticColors,
  ) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = GoldTypography,
      shapes = GoldShapes,
      content = content,
    )
  }
}
