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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.model.AppSettings
import com.example.model.AppThemeId
import com.example.model.ThemeMode

object AzkarDimens {
  val ScreenHorizontal = 16.dp
  val CardPadding = 16.dp
  val CardCorner = 24.dp
  val ControlCorner = 16.dp
  val HeaderBottomCorner = 28.dp
  val BorderWidth = 1.dp
  val SectionSpacing = 16.dp
  val ItemSpacing = 12.dp
  val TileCorner = 22.dp
}

@Immutable
data class AzkarExtendedColors(
  val primaryDark: Color,
  val accent: Color,
  val gold: Color,
  val goldContainer: Color,
  val mutedText: Color,
  val cardBorder: Color,
  val softPrimaryContainer: Color,
  val headerGradientStart: Color,
  val headerGradientEnd: Color,
  val navBarSurface: Color,
  val ctaPrimary: Color,
  val onCtaPrimary: Color,
  val isDark: Boolean,
)

val LocalAzkarColors = staticCompositionLocalOf {
  AzkarExtendedColors(
    primaryDark = Color(0xFF074D35),
    accent = GoldAccent,
    gold = GoldAccent,
    goldContainer = GoldContainerDark,
    mutedText = DarkTextMuted,
    cardBorder = DarkDivider,
    softPrimaryContainer = Color(0xFF153B29),
    headerGradientStart = DefaultHeaderGradientStart,
    headerGradientEnd = DefaultHeaderGradientEnd,
    navBarSurface = DarkNavBarSurface,
    ctaPrimary = BrightEmeraldCta,
    onCtaPrimary = OnBrightEmeraldCta,
    isDark = true,
  )
}

private val AppShapes = Shapes(
  small = RoundedCornerShape(12.dp),
  medium = RoundedCornerShape(18.dp),
  large = RoundedCornerShape(AzkarDimens.CardCorner),
  extraLarge = RoundedCornerShape(AzkarDimens.HeaderBottomCorner),
)

@Composable
fun AzkariTheme(
  settings: AppSettings,
  content: @Composable () -> Unit,
) {
  val systemDark = isSystemInDarkTheme()
  val isAmoled = settings.themeId == AppThemeId.AMOLED_DARK
  val isElegantDark = settings.themeId == AppThemeId.ELEGANT_DARK
  val useDark = when {
    isAmoled || isElegantDark -> true
    settings.themeMode == ThemeMode.DARK -> true
    settings.themeMode == ThemeMode.LIGHT -> false
    else -> systemDark
  }

  val basePrimary = Color(settings.themeId.primaryHex)
  val basePrimaryDark = Color(settings.themeId.primaryDarkHex)
  val baseAccent = Color(settings.themeId.accentHex)

  val isGreenFamily =
    settings.themeId == AppThemeId.ISLAMIC_GREEN ||
      settings.themeId == AppThemeId.EMERALD ||
      settings.themeId == AppThemeId.AMOLED_DARK

  val resolvedPrimary = when {
    isElegantDark -> ElegantDarkAccent
    useDark && isGreenFamily -> BrightEmeraldCta
    useDark && settings.themeId == AppThemeId.ROYAL_BLUE -> Color(0xFF60A5FA)
    useDark && settings.themeId == AppThemeId.PURPLE -> Color(0xFFA78BFA)
    useDark && settings.themeId == AppThemeId.GOLD -> Color(0xFFFBBF24)
    useDark && settings.themeId == AppThemeId.ROSE -> Color(0xFFF472B6)
    useDark && settings.themeId == AppThemeId.BROWN -> Color(0xFFD7A88C)
    else -> basePrimary
  }

  val resolvedOnPrimary = when {
    isElegantDark -> ElegantDarkOnAccent
    resolvedPrimary.luminance() > 0.36f -> OnBrightEmeraldCta
    else -> Color.White
  }

  val resolvedGold = when {
    isElegantDark -> ElegantDarkAccent
    useDark -> GoldAccent
    else -> GoldAccentLight
  }
  val resolvedGoldContainer = when {
    isElegantDark -> ElegantDarkAccent.copy(alpha = 0.16f)
    useDark -> GoldContainerDark
    else -> GoldContainerLight
  }

  val headerStart = when {
    isElegantDark -> ElegantDarkHeaderStart
    useDark && isGreenFamily -> DefaultHeaderGradientStart
    useDark -> basePrimaryDark
    else -> basePrimaryDark
  }
  val headerEnd = when {
    isElegantDark -> ElegantDarkHeaderEnd
    useDark && isGreenFamily -> if (isAmoled) Color(0xFF04120B) else DefaultHeaderGradientEnd
    useDark -> if (isAmoled) Color(0xFF060B10) else basePrimaryDark.copy(alpha = 0.72f)
    else -> basePrimary
  }

  val navSurface = when {
    isElegantDark -> ElegantDarkNavBarSurface
    isAmoled -> AmoledNavBarSurface
    useDark -> DarkNavBarSurface
    else -> LightNavBarSurface
  }

  val colorScheme = if (useDark) {
    val bg = when {
      isElegantDark -> ElegantDarkBackground
      isAmoled -> AmoledBackground
      else -> DarkPageBackground
    }
    val card = when {
      isElegantDark -> ElegantDarkCardSurface
      isAmoled -> AmoledCardSurface
      else -> DarkCardSurface
    }
    val cardVar = when {
      isElegantDark -> ElegantDarkSurfaceVariant
      isAmoled -> AmoledSurfaceVariant
      else -> DarkSurfaceVariant
    }
    val divider = when {
      isElegantDark -> ElegantDarkDivider
      isAmoled -> AmoledDivider
      else -> DarkDivider
    }
    val onText = if (isElegantDark) ElegantDarkTextPrimary else DarkTextPrimary
    val mutedText = if (isElegantDark) ElegantDarkTextMuted else DarkTextMuted
    darkColorScheme(
      primary = resolvedPrimary,
      onPrimary = resolvedOnPrimary,
      primaryContainer = resolvedPrimary.copy(alpha = 0.18f),
      onPrimaryContainer = resolvedPrimary,
      secondary = if (isElegantDark) ElegantDarkAccent else baseAccent,
      onSecondary = if (isElegantDark) ElegantDarkOnAccent else Color(0xFF1A1400),
      secondaryContainer = resolvedGoldContainer,
      onSecondaryContainer = if (isElegantDark) ElegantDarkTextPrimary else GoldAccent,
      background = bg,
      onBackground = onText,
      surface = card,
      onSurface = onText,
      surfaceVariant = cardVar,
      onSurfaceVariant = mutedText,
      outline = divider,
      outlineVariant = divider.copy(alpha = 0.6f),
    )
  } else {
    lightColorScheme(
      primary = basePrimary,
      onPrimary = Color.White,
      primaryContainer = basePrimary.copy(alpha = 0.12f),
      onPrimaryContainer = basePrimaryDark,
      secondary = baseAccent,
      onSecondary = Color(0xFF1A1400),
      secondaryContainer = GoldContainerLight,
      onSecondaryContainer = Color(0xFF5A4200),
      background = LightPageBackground,
      onBackground = LightTextPrimary,
      surface = LightCardSurface,
      onSurface = LightTextPrimary,
      surfaceVariant = LightSurfaceVariant,
      onSurfaceVariant = LightTextMuted,
      outline = LightDivider,
      outlineVariant = LightDivider.copy(alpha = 0.7f),
    )
  }

  val extendedColors = AzkarExtendedColors(
    primaryDark = if (isElegantDark) ElegantDarkHeaderStart else basePrimaryDark,
    accent = resolvedGold,
    gold = resolvedGold,
    goldContainer = resolvedGoldContainer,
    mutedText = when {
      isElegantDark -> ElegantDarkTextMuted
      useDark -> DarkTextMuted
      else -> LightTextMuted
    },
    cardBorder = when {
      isElegantDark -> ElegantDarkDivider
      useDark && isAmoled -> AmoledDivider
      useDark -> DarkDivider
      else -> LightDivider
    },
    softPrimaryContainer = resolvedPrimary.copy(alpha = if (useDark) 0.15f else 0.11f),
    headerGradientStart = headerStart,
    headerGradientEnd = headerEnd,
    navBarSurface = navSurface,
    ctaPrimary = resolvedPrimary,
    onCtaPrimary = resolvedOnPrimary,
    isDark = useDark,
  )

  val view = LocalView.current
  if (!view.isInEditMode) {
    LaunchedEffect(view, useDark) {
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
