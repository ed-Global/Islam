package com.example

import com.example.model.DhikrFontChoice
import com.example.model.WhatsNewReleases
import com.example.ui.theme.AmiriQuranFontFamily
import com.example.ui.theme.CairoFontFamily
import com.example.ui.theme.fontFamilyForQuranChoice
import com.example.util.QuranDisplayTextFormatter
import java.io.File
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class QuranFontAndAyahFixTest {

  private fun loadBaqarah72(): String {
    val candidates = listOf(
      File("src/main/assets/data/quran.json"),
      File("app/src/main/assets/data/quran.json"),
    )
    val quranFile = candidates.first { it.isFile }
    val surahs = JSONArray(quranFile.readText(Charsets.UTF_8))
    val baqarah = surahs.getJSONObject(1)
    val verses = baqarah.getJSONArray("verses")
    return verses.getJSONObject(71).getString("text")
  }

  @Test
  fun baqarah72_removesThinSpaceGlitchAndPreservesWordCountInBothFonts() {
    val raw = loadBaqarah72()
    assertTrue("Expected bundled 2:72 to contain thin space before display fix", raw.contains('\u2009'))

    val uthmani = QuranDisplayTextFormatter.formatForQuranDisplay(raw, DhikrFontChoice.AMIRI)
    val cairo = QuranDisplayTextFormatter.formatForQuranDisplay(raw, DhikrFontChoice.CAIRO)

    assertFalse(uthmani.contains('\u2009'))
    assertFalse(cairo.contains('\u2009'))
    assertEquals(raw.split(' ').size, uthmani.split(' ').size)
    assertEquals(raw.split(' ').size, cairo.split(' ').size)
    assertTrue("Uthmani display should contain clean رَءۡت", uthmani.contains("\u0631\u064E\u0621\u06E1\u062A"))
    assertTrue("Cairo display should contain clean رَءْت", cairo.contains("\u0631\u064E\u0621\u0652\u062A"))
    assertTrue("Uthmani keeps Uthmani sukun", uthmani.contains('\u06E1'))
    assertTrue("Uthmani keeps open fathatan", uthmani.contains('\u0657'))
    assertTrue("Uthmani keeps open dammatan", uthmani.contains('\u065E'))
    assertFalse("Cairo maps Uthmani sukun to standard sukun", cairo.contains('\u06E1'))
    assertFalse("Cairo maps open fathatan to standard fathatan", cairo.contains('\u0657'))
    assertFalse("Cairo maps open dammatan to standard dammatan", cairo.contains('\u065E'))
    assertTrue(cairo.contains('\u0652'))
    assertTrue(cairo.contains('\u064B'))
    assertTrue(cairo.contains('\u064C'))
  }

  @Test
  fun quranFontChoice_mapsToUthmaniAndCairoAndKeepsStorageIdCompatible() {
    assertEquals("amiri", DhikrFontChoice.AMIRI.id)
    assertEquals("cairo", DhikrFontChoice.CAIRO.id)
    assertEquals("الرسم العثماني", DhikrFontChoice.AMIRI.labelAr)
    assertEquals(DhikrFontChoice.AMIRI, DhikrFontChoice.fromId("unknown"))

    assertSame(AmiriQuranFontFamily, fontFamilyForQuranChoice(DhikrFontChoice.AMIRI))
    assertSame(CairoFontFamily, fontFamilyForQuranChoice(DhikrFontChoice.CAIRO))
    assertEquals(BuildConfig.VERSION_NAME, WhatsNewReleases.releases.first().versionName)
  }
}
