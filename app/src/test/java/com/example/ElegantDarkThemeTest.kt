package com.example

import com.example.model.AppThemeId
import kotlin.math.pow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ElegantDarkThemeTest {

  private fun relativeLuminance(argb: Long): Double {
    fun channel(c: Long): Double {
      val srgb = (c and 0xFF) / 255.0
      return if (srgb <= 0.03928) srgb / 12.92 else ((srgb + 0.055) / 1.055).pow(2.4)
    }
    val r = channel(argb shr 16)
    val g = channel(argb shr 8)
    val b = channel(argb)
    return 0.2126 * r + 0.7152 * g + 0.0722 * b
  }

  private fun contrastRatio(fg: Long, bg: Long): Double {
    val l1 = relativeLuminance(fg)
    val l2 = relativeLuminance(bg)
    val lighter = maxOf(l1, l2)
    val darker = minOf(l1, l2)
    return (lighter + 0.05) / (darker + 0.05)
  }

  @Test
  fun elegantDarkExistsAndDefaultRemainsIslamicGreen() {
    assertEquals(AppThemeId.ISLAMIC_GREEN, AppThemeId.fromId("unknown"))
    assertEquals(AppThemeId.ELEGANT_DARK, AppThemeId.fromId("elegant_dark"))
    assertEquals("داكن أنيق", AppThemeId.ELEGANT_DARK.labelAr)
    assertTrue(AppThemeId.ELEGANT_DARK.isAlwaysDark)
  }

  @Test
  fun elegantDarkMeetsWcagAaContrastRatios() {
    val bg = 0xFF121316L
    val card = 0xFF1B1D22L
    val textPrimary = 0xFFF0ECE4L
    val textMuted = 0xFFB0B5C0L
    val accent = 0xFF7FB69EL
    val onAccent = 0xFF101714L

    assertTrue(contrastRatio(textPrimary, bg) >= 4.5)
    assertTrue(contrastRatio(textPrimary, card) >= 4.5)
    assertTrue(contrastRatio(textMuted, bg) >= 4.5)
    assertTrue(contrastRatio(textMuted, card) >= 4.5)
    assertTrue(contrastRatio(accent, bg) >= 4.5)
    assertTrue(contrastRatio(accent, card) >= 4.5)
    assertTrue(contrastRatio(onAccent, accent) >= 4.5)
  }
}
