package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.model.AppSettings
import com.example.model.AppThemeId
import com.example.model.ThemeMode

@Immutable
data class AzkarExtendedColors(
  val primaryDark: Color,
  val accent: Color,
  val mutedText: Color,
  val cardBorder: Color,
  val softPrimaryContainer: Color,
)

val LocalAzkarColors = staticCompositionLocalOf {
  AzkarExtendedColors(
    primaryDark = Color(0xFF074D35),
    accent = Color(0xFFD4AF37),
    mutedText = LightTextMuted,
    cardBorder = LightDivider,
    softPrimaryContainer = Color(0xFFE6F3EE),
  )
}

private val AppShapes = Shapes(
  small = RoundedCornerShape(12.dp),
  medium = RoundedCornerShape(18.dp),
  large = RoundedCornerShape(24.dp),
  extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun AzkariTheme(
  settings: AppSettings,
  content: @Composable () -> Unit,
) {
  val systemDark = isSystemInDarkTheme()
  val isAmoled = settings.themeId == AppThemeId.AMOLED_DARK
  val useDark = when {
    isAmoled -> true
    settings.themeMode == ThemeMode.DARK -> true
    settings.themeMode == ThemeMode.LIGHT -> false
    else -> systemDark
  }

  val primary = Color(settings.themeId.primaryHex)
  val primaryDark = Color(settings.themeId.primaryDarkHex)
  val accent = Color(settings.themeId.accentHex)

  val colorScheme = if (useDark) {
    val bg = if (isAmoled) AmoledBackground else DarkPageBackground
    val card = if (isAmoled) AmoledCardSurface else DarkCardSurface
    darkColorScheme(
      primary = primary,
      onPrimary = Color.White,
      primaryContainer = primaryDark.copy(alpha = 0.45f),
      onPrimaryContainer = Color.White,
      secondary = accent,
      onSecondary = Color(0xFF1A1400),
      background = bg,
      onBackground = DarkTextPrimary,
      surface = card,
      onSurface = DarkTextPrimary,
      surfaceVariant = if (isAmoled) Color(0xFF141D18) else Color(0xFF202B25),
      onSurfaceVariant = DarkTextMuted,
      outline = if (isAmoled) AmoledDivider else DarkDivider,
    )
  } else {
    lightColorScheme(
      primary = primary,
      onPrimary = Color.White,
      primaryContainer = primary.copy(alpha = 0.12f),
      onPrimaryContainer = primaryDark,
      secondary = accent,
      onSecondary = Color(0xFF1A1400),
      background = LightPageBackground,
      onBackground = LightTextPrimary,
      surface = LightCardSurface,
      onSurface = LightTextPrimary,
      surfaceVariant = Color(0xFFEEF3F0),
      onSurfaceVariant = LightTextMuted,
      outline = LightDivider,
    )
  }

  val extendedColors = AzkarExtendedColors(
    primaryDark = primaryDark,
    accent = accent,
    mutedText = if (useDark) DarkTextMuted else LightTextMuted,
    cardBorder = if (useDark) (if (isAmoled) AmoledDivider else DarkDivider) else LightDivider,
    softPrimaryContainer = primary.copy(alpha = if (useDark) 0.18f else 0.11f),
  )

  val view = LocalView.current
  if (!view.isInEditMode) {
    SideEffect {
      val window = (view.context as? Activity)?.window
      if (window != null) {
        val controller = WindowCompat.getInsetsController(window, view)
        controller.isAppearanceLightStatusBars = false
        controller.isAppearanceLightNavigationBars = !useDark
      }
    }
  }

  CompositionLocalProvider(
    LocalAzkarColors provides extendedColors,
    LocalLayoutDirection provides LayoutDirection.Rtl,
  ) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = AppTypography,
      shapes = AppShapes,
      content = content,
    )
  }
}
