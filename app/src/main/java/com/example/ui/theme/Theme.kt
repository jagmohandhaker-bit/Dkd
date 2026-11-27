package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.example.domain.models.ThemeMode

@Immutable
data class DkdSemanticColors(
  val success: Color,
  val successContainer: Color,
  val warning: Color,
  val warningContainer: Color,
  val secondaryText: Color,
  val cardBorder: Color,
)

val LocalDkdSemanticColors = staticCompositionLocalOf {
  DkdSemanticColors(
    success = AppColors.Success,
    successContainer = AppColors.SuccessSoftLight,
    warning = AppColors.Warning,
    warningContainer = AppColors.WarningSoftLight,
    secondaryText = AppColors.SecondaryText,
    cardBorder = AppColors.LightOutline,
  )
}

private val LightColorScheme =
  lightColorScheme(
    primary = AppColors.Primary,
    onPrimary = AppColors.White,
    primaryContainer = AppColors.PrimarySoftLight,
    onPrimaryContainer = AppColors.PrimaryDark,
    secondary = AppColors.Secondary,
    onSecondary = AppColors.White,
    secondaryContainer = AppColors.LightSurfaceVariant,
    onSecondaryContainer = AppColors.PrimaryText,
    background = AppColors.LightBackground,
    onBackground = AppColors.PrimaryText,
    surface = AppColors.LightSurface,
    onSurface = AppColors.PrimaryText,
    surfaceVariant = AppColors.LightSurfaceVariant,
    onSurfaceVariant = AppColors.SecondaryText,
    outline = AppColors.LightOutline,
    error = AppColors.Error,
    onError = AppColors.White,
    errorContainer = AppColors.ErrorSoftLight,
    onErrorContainer = AppColors.Error,
  )

private val DarkColorScheme =
  darkColorScheme(
    primary = AppColors.Primary,
    onPrimary = AppColors.White,
    primaryContainer = AppColors.PrimarySoftDark,
    onPrimaryContainer = AppColors.Primary,
    secondary = AppColors.White,
    onSecondary = AppColors.Secondary,
    secondaryContainer = AppColors.DarkSurfaceVariant,
    onSecondaryContainer = AppColors.DarkPrimaryText,
    background = AppColors.DarkBackground,
    onBackground = AppColors.DarkPrimaryText,
    surface = AppColors.DarkSurface,
    onSurface = AppColors.DarkPrimaryText,
    surfaceVariant = AppColors.DarkSurfaceVariant,
    onSurfaceVariant = AppColors.DarkSecondaryText,
    outline = AppColors.DarkOutline,
    error = AppColors.Error,
    onError = AppColors.White,
    errorContainer = AppColors.ErrorSoftDark,
    onErrorContainer = AppColors.Error,
  )

@Composable
fun DkdBillingTheme(
  themeMode: ThemeMode = ThemeMode.SYSTEM,
  content: @Composable () -> Unit,
) {
  val useDarkTheme =
    when (themeMode) {
      ThemeMode.SYSTEM -> isSystemInDarkTheme()
      ThemeMode.LIGHT -> false
      ThemeMode.DARK -> true
    }

  val colorScheme = if (useDarkTheme) DarkColorScheme else LightColorScheme
  val semanticColors =
    if (useDarkTheme) {
      DkdSemanticColors(
        success = AppColors.Success,
        successContainer = AppColors.SuccessSoftDark,
        warning = AppColors.Warning,
        warningContainer = AppColors.WarningSoftDark,
        secondaryText = AppColors.DarkSecondaryText,
        cardBorder = AppColors.DarkOutline,
      )
    } else {
      DkdSemanticColors(
        success = AppColors.Success,
        successContainer = AppColors.SuccessSoftLight,
        warning = AppColors.Warning,
        warningContainer = AppColors.WarningSoftLight,
        secondaryText = AppColors.SecondaryText,
        cardBorder = AppColors.LightOutline,
      )
    }

  CompositionLocalProvider(LocalDkdSemanticColors provides semanticColors) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = DkdTypography,
      shapes = DkdShapes,
      content = content,
    )
  }
}
