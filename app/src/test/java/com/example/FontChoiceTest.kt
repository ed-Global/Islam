package com.example

import androidx.compose.ui.text.font.FontListFontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.ResourceFont
import com.example.model.DhikrFontChoice
import com.example.model.WhatsNewReleases
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.CairoFontFamily
import com.example.ui.theme.fontFamilyForDhikrChoice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class FontChoiceTest {

  @Test
  fun cairoChoice_returnsCairoFontFamilyWithNormalAndBoldWeights() {
    val selected = fontFamilyForDhikrChoice(DhikrFontChoice.CAIRO)
    assertSame(CairoFontFamily, selected)

    val fontListFamily = selected as? FontListFontFamily
    assertNotNull("Expected CairoFontFamily to be a FontListFontFamily", fontListFamily)

    val resourceFonts = fontListFamily!!.fonts.filterIsInstance<ResourceFont>()
    val normalFont = resourceFonts.firstOrNull { it.weight == FontWeight.Normal }
    val boldFont = resourceFonts.firstOrNull { it.weight == FontWeight.Bold }

    assertNotNull("Expected CairoFontFamily to include FontWeight.Normal", normalFont)
    assertNotNull("Expected CairoFontFamily to include FontWeight.Bold", boldFont)
    assertEquals(R.font.cairo, normalFont!!.resId)
    assertEquals(R.font.cairo_bold, boldFont!!.resId)
  }

  @Test
  fun amiriChoice_remainsDefaultAndReturnsAmiriFontFamily() {
    assertEquals(DhikrFontChoice.AMIRI, DhikrFontChoice.fromId("unknown"))
    assertSame(AmiriFontFamily, fontFamilyForDhikrChoice(DhikrFontChoice.AMIRI))
    assertEquals(BuildConfig.VERSION_NAME, WhatsNewReleases.releases.first().versionName)
  }
}
