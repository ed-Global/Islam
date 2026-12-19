package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Light mode tokens
val LightPageBackground = Color(0xFFF3F7F4)
val LightCardSurface = Color(0xFFFFFFFF)
val LightSurfaceVariant = Color(0xFFE7F0EA)
val LightNavBarSurface = Color(0xFFFFFFFF)
val LightTextPrimary = Color(0xFF102018)
val LightTextMuted = Color(0xFF53695D)
val LightDivider = Color(0xFFD5E3DA)

// Default Dark Emerald & Gold tokens
val DarkPageBackground = Color(0xFF071A11)
val DarkNavBarSurface = Color(0xFF0B2217)
val DarkCardSurface = Color(0xFF10291D)
val DarkSurfaceVariant = Color(0xFF163526)
val DarkTextPrimary = Color(0xFFF2F7F4)
val DarkTextMuted = Color(0xFF9FB8AA)
val DarkDivider = Color(0xFF244634)

// AMOLED Dark tokens
val AmoledBackground = Color(0xFF000000)
val AmoledNavBarSurface = Color(0xFF070D0A)
val AmoledCardSurface = Color(0xFF0B1410)
val AmoledSurfaceVariant = Color(0xFF13221A)
val AmoledDivider = Color(0xFF1E3227)

// Elegant Dark ("داكن أنيق" - warm off-white on charcoal) tokens
val ElegantDarkBackground = Color(0xFF121316)
val ElegantDarkNavBarSurface = Color(0xFF16181C)
val ElegantDarkCardSurface = Color(0xFF1B1D22)
val ElegantDarkSurfaceVariant = Color(0xFF24272E)
val ElegantDarkDivider = Color(0xFF2C303A)
val ElegantDarkTextPrimary = Color(0xFFF0ECE4)
val ElegantDarkTextMuted = Color(0xFFB0B5C0)
val ElegantDarkAccent = Color(0xFF7FB69E)
val ElegantDarkOnAccent = Color(0xFF101714)
val ElegantDarkHeaderStart = Color(0xFF1E2128)
val ElegantDarkHeaderEnd = Color(0xFF121316)

// Signature accent & CTA tokens
val GoldAccent = Color(0xFFD4AF37)
val GoldAccentLight = Color(0xFFB88918)
val GoldContainerDark = Color(0xFF2C2612)
val GoldContainerLight = Color(0xFFFBF3DB)

val BrightEmeraldCta = Color(0xFF34D399)
val OnBrightEmeraldCta = Color(0xFF052214)

val DefaultHeaderGradientStart = Color(0xFF17553A)
val DefaultHeaderGradientEnd = Color(0xFF082015)

// Cohesive Adhkar tile palette (dark card bg, border/icon accent, light mode card tint)
data class AdhkarTilePalette(
  val containerDark: Color,
  val containerLight: Color,
  val contentAccentDark: Color,
  val contentAccentLight: Color,
)

val AdhkarTilePalettes: List<AdhkarTilePalette> = listOf(
  // Warm amber/gold (Morning)
  AdhkarTilePalette(
    containerDark = Color(0xFF3A280A),
    containerLight = Color(0xFFFFF3DF),
    contentAccentDark = Color(0xFFFBBF24),
    contentAccentLight = Color(0xFFB45309),
  ),
  // Deep violet (Evening)
  AdhkarTilePalette(
    containerDark = Color(0xFF291A45),
    containerLight = Color(0xFFF2ECFF),
    contentAccentDark = Color(0xFFC084FC),
    contentAccentLight = Color(0xFF6D28D9),
  ),
  // Rich crimson/rose (After Prayer)
  AdhkarTilePalette(
    containerDark = Color(0xFF421629),
    containerLight = Color(0xFFFFEBF2),
    contentAccentDark = Color(0xFFF472B6),
    contentAccentLight = Color(0xFFBE185D),
  ),
  // Deep sapphire blue (Sleep)
  AdhkarTilePalette(
    containerDark = Color(0xFF11264D),
    containerLight = Color(0xFFE9F0FF),
    contentAccentDark = Color(0xFF60A5FA),
    contentAccentLight = Color(0xFF1D4ED8),
  ),
  // Warm terracotta (Wake up)
  AdhkarTilePalette(
    containerDark = Color(0xFF3F2010),
    containerLight = Color(0xFFFFEDE4),
    contentAccentDark = Color(0xFFFB923C),
    contentAccentLight = Color(0xFFC2410C),
  ),
  // Emerald teal (Istighfar)
  AdhkarTilePalette(
    containerDark = Color(0xFF0E3829),
    containerLight = Color(0xFFE6F7F0),
    contentAccentDark = Color(0xFF34D399),
    contentAccentLight = Color(0xFF047857),
  ),
  // Antique gold-olive (Sunnah / Virtues)
  AdhkarTilePalette(
    containerDark = Color(0xFF322D12),
    containerLight = Color(0xFFFAF6DF),
    contentAccentDark = Color(0xFFEAB308),
    contentAccentLight = Color(0xFFA16207),
  ),
  // Cyan mist (Travel / Nature / Daily)
  AdhkarTilePalette(
    containerDark = Color(0xFF0F323E),
    containerLight = Color(0xFFE6F6FA),
    contentAccentDark = Color(0xFF22D3EE),
    contentAccentLight = Color(0xFF0E7490),
  ),
)
