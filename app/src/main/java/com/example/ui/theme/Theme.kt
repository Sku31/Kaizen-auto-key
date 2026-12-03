package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.domain.model.ThemeMode

private val KaizenDarkColorScheme = darkColorScheme(
  primary = ElectricBlue,
  onPrimary = SnowWhite,
  primaryContainer = ElectricBlueContainerDark,
  onPrimaryContainer = ElectricBlueBright,
  secondary = SkyCyan,
  onSecondary = KaizenObsidian,
  secondaryContainer = KaizenMidnightHighest,
  onSecondaryContainer = SnowWhite,
  tertiary = SecurityEmerald,
  onTertiary = KaizenObsidian,
  tertiaryContainer = SecurityEmeraldBgDark,
  onTertiaryContainer = SecurityEmerald,
  background = KaizenObsidian,
  onBackground = SnowWhite,
  surface = KaizenObsidian,
  onSurface = SnowWhite,
  surfaceVariant = KaizenMidnight,
  onSurfaceVariant = CoolSlate,
  surfaceContainerLowest = KaizenObsidian,
  surfaceContainerLow = KaizenMidnight,
  surfaceContainer = KaizenMidnightElevated,
  surfaceContainerHigh = KaizenMidnightHighest,
  surfaceContainerHighest = Color(0xFF243456),
  outline = KaizenBorderDark,
  outlineVariant = Color(0xFF19243B),
  error = DangerCoral,
  onError = SnowWhite,
  errorContainer = DangerContainerDark,
  onErrorContainer = Color(0xFFFCA5A5),
)

private val KaizenLightColorScheme = lightColorScheme(
  primary = ElectricBlueDeep,
  onPrimary = PureCard,
  primaryContainer = SoftBlueContainer,
  onPrimaryContainer = ElectricBlueDeep,
  secondary = ElectricBlue,
  onSecondary = PureCard,
  secondaryContainer = SoftBlueTint,
  onSecondaryContainer = InkMidnight,
  tertiary = SecurityEmerald,
  onTertiary = PureCard,
  tertiaryContainer = SecurityEmeraldBgLight,
  onTertiaryContainer = Color(0xFF065F46),
  background = IceCanvas,
  onBackground = InkMidnight,
  surface = IceCanvas,
  onSurface = InkMidnight,
  surfaceVariant = PureCard,
  onSurfaceVariant = InkSlate,
  surfaceContainerLowest = PureCard,
  surfaceContainerLow = PureCard,
  surfaceContainer = SoftBlueTint,
  surfaceContainerHigh = Color(0xFFE0E9F7),
  surfaceContainerHighest = Color(0xFFD5E1F4),
  outline = LightBorder,
  outlineVariant = Color(0xFFE2E8F0),
  error = DangerCoral,
  onError = PureCard,
  errorContainer = DangerContainerLight,
  onErrorContainer = Color(0xFF991B1B),
)

val KaizenShapes = Shapes(
  extraSmall = RoundedCornerShape(8.dp),
  small = RoundedCornerShape(12.dp),
  medium = RoundedCornerShape(18.dp),
  large = RoundedCornerShape(24.dp),
  extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun KaizenAuthenticatorTheme(
  themeMode: ThemeMode = ThemeMode.DARK,
  content: @Composable () -> Unit,
) {
  val darkTheme = when (themeMode) {
    ThemeMode.DARK -> true
    ThemeMode.LIGHT -> false
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
  }

  val colorScheme = if (darkTheme) KaizenDarkColorScheme else KaizenLightColorScheme
  val view = LocalView.current
  if (!view.isInEditMode) {
    SideEffect {
      val window = (view.context as? Activity)?.window
      if (window != null) {
        WindowCompat.getInsetsController(window, view).apply {
          isAppearanceLightStatusBars = !darkTheme
          isAppearanceLightNavigationBars = !darkTheme
        }
      }
    }
  }

  MaterialTheme(
    colorScheme = colorScheme,
    typography = KaizenTypography,
    shapes = KaizenShapes,
    content = content,
  )
}
