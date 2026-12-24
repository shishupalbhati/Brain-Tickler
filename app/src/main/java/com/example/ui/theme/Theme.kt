package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val DarkColorScheme = darkColorScheme(
  primary = AccentOrange,
  onPrimary = OnAccentOrange,
  primaryContainer = AccentContainerDark,
  onPrimaryContainer = OnAccentContainerDark,
  secondary = AccentOrange,
  onSecondary = OnAccentOrange,
  secondaryContainer = CardDark,
  onSecondaryContainer = PrimaryTextDark,
  background = BackgroundDark,
  onBackground = PrimaryTextDark,
  surface = CardDark,
  onSurface = PrimaryTextDark,
  surfaceVariant = SwitchTrackOffDark,
  onSurfaceVariant = SecondaryTextDark,
  surfaceContainerLowest = BackgroundDark,
  surfaceContainerLow = CardDark,
  surfaceContainer = CardDark,
  surfaceContainerHigh = CardDark,
  surfaceContainerHighest = SubtleBorderDark,
  outline = SecondaryTextDark,
  outlineVariant = SubtleBorderDark,
  error = ErrorDark,
  onError = OnErrorDark,
)

private val LightColorScheme = lightColorScheme(
  primary = AccentOrange,
  onPrimary = OnAccentOrange,
  primaryContainer = AccentContainerLight,
  onPrimaryContainer = OnAccentContainerLight,
  secondary = AccentOrange,
  onSecondary = OnAccentOrange,
  secondaryContainer = CardLight,
  onSecondaryContainer = PrimaryTextLight,
  background = BackgroundLight,
  onBackground = PrimaryTextLight,
  surface = CardLight,
  onSurface = PrimaryTextLight,
  surfaceVariant = SwitchTrackOffLight,
  onSurfaceVariant = SecondaryTextLight,
  surfaceContainerLowest = CardLight,
  surfaceContainerLow = BackgroundLight,
  surfaceContainer = CardLight,
  surfaceContainerHigh = CardLight,
  surfaceContainerHighest = SubtleBorderLight,
  outline = SecondaryTextLight,
  outlineVariant = SubtleBorderLight,
  error = ErrorLight,
  onError = OnErrorLight,
)

// Dynamic color intentionally disabled so wallpaper never overrides the warm palette.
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
