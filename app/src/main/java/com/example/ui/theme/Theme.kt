package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val DarkColorScheme = darkColorScheme(
  primary = AccentDark,
  onPrimary = OnAccentDark,
  primaryContainer = AccentContainerDark,
  onPrimaryContainer = OnAccentContainerDark,
  secondary = AccentDark,
  onSecondary = OnAccentDark,
  secondaryContainer = AccentContainerDark,
  onSecondaryContainer = OnAccentContainerDark,
  background = BackgroundDark,
  onBackground = OnSurfaceDark,
  surface = SurfaceDark,
  onSurface = OnSurfaceDark,
  surfaceVariant = SurfaceVariantDark,
  onSurfaceVariant = OnSurfaceVariantDark,
  surfaceContainerLowest = BackgroundDark,
  surfaceContainerLow = SurfaceDark,
  surfaceContainer = SurfaceVariantDark,
  surfaceContainerHigh = SurfaceVariantDark,
  surfaceContainerHighest = OutlineVariantDark,
  outline = OutlineDark,
  outlineVariant = OutlineVariantDark,
  error = ErrorDark,
  onError = OnErrorDark,
)

private val LightColorScheme = lightColorScheme(
  primary = AccentLight,
  onPrimary = OnAccentLight,
  primaryContainer = AccentContainerLight,
  onPrimaryContainer = OnAccentContainerLight,
  secondary = AccentLight,
  onSecondary = OnAccentLight,
  secondaryContainer = AccentContainerLight,
  onSecondaryContainer = OnAccentContainerLight,
  background = BackgroundLight,
  onBackground = OnSurfaceLight,
  surface = SurfaceLight,
  onSurface = OnSurfaceLight,
  surfaceVariant = SurfaceVariantLight,
  onSurfaceVariant = OnSurfaceVariantLight,
  surfaceContainerLowest = SurfaceLight,
  surfaceContainerLow = BackgroundLight,
  surfaceContainer = SurfaceVariantLight,
  surfaceContainerHigh = SurfaceVariantLight,
  surfaceContainerHighest = OutlineVariantLight,
  outline = OutlineLight,
  outlineVariant = OutlineVariantLight,
  error = ErrorLight,
  onError = OnErrorLight,
)

@Composable
fun NudgeTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  content: @Composable () -> Unit,
) {
  val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

  MaterialTheme(
    colorScheme = colorScheme,
    typography = Typography,
    content = content,
  )
}
