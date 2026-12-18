package com.example

import com.example.data.MushafDataParser
import com.example.model.AyahRef
import com.example.model.SurahRevelationType
import com.example.model.TafsirSources
import com.example.model.computeNextAyahRef
import com.example.model.computePreviousAyahRef
import com.example.model.toArabicIndicDigits
import com.example.ui.screens.HomeQuickAccessSurahs
import com.example.ui.screens.parseMushafPageInput
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MushafDataTest {

  private fun resolveAssetsDir(): File {
    val candidates = listOf(
      File("app/src/main/assets/data"),
      File("src/main/assets/data"),
    )
    return candidates.firstOrNull { it.exists() }
      ?: error("Could not locate assets/data directory from ${File(".").absolutePath}")
  }

  @Test
  fun bundledQuranAndTafsirAssetsMatchAll114SurahsAnd6236Verses() {
    val dataDir = resolveAssetsDir()
    val quranFile = File(dataDir, "quran.json")
    assertTrue("quran.json must exist", quranFile.exists())

    val catalog = MushafDataParser.parseQuranJson(quranFile.readText(Charsets.UTF_8))
    assertEquals(114, catalog.summaries.size)
    assertTrue(catalog.basmalahText.isNotBlank())

    val fatihah = catalog.summaries.first()
    assertEquals(1, fatihah.id)
    assertEquals("الفاتحة", fatihah.nameAr)
    assertEquals(SurahRevelationType.MECCAN, fatihah.type)
    assertEquals(7, fatihah.totalVerses)
    assertEquals(catalog.basmalahText, catalog.versesBySurahId[1]?.firstOrNull()?.text)

    val baqarah = catalog.summaries[1]
    assertEquals(2, baqarah.id)
    assertEquals(SurahRevelationType.MEDINAN, baqarah.type)
    assertEquals(286, baqarah.totalVerses)

    var totalVerses = 0
    val defaultSlug = TafsirSources.defaultSource.slug
    assertEquals("ar-tafsir-muyassar", defaultSlug)

    for (surah in catalog.summaries) {
      val verses = catalog.versesBySurahId[surah.id] ?: emptyList()
      assertEquals("Surah ${surah.id} verse count", surah.totalVerses, verses.size)
      totalVerses += verses.size

      val tafsirFile = File(dataDir, "tafsir/$defaultSlug/${surah.id}.json")
      assertTrue("Missing tafsir file for surah ${surah.id}", tafsirFile.exists())
      val tafsirMap = MushafDataParser.parseSurahTafsirJson(tafsirFile.readText(Charsets.UTF_8))
      assertEquals("Tafsir verse count mismatch for surah ${surah.id}", surah.totalVerses, tafsirMap.size)
      for (verse in verses) {
        val text = tafsirMap[verse.id]
        assertFalse("Missing tafsir text for ${surah.id}:${verse.id}", text.isNullOrBlank())
      }
    }

    assertEquals(6236, totalVerses)
  }

  @Test
  fun bundledPagesJsonMapsAll6236VersesAcross604MadinahPagesMonotonically() {
    val dataDir = resolveAssetsDir()
    val quranFile = File(dataDir, "quran.json")
    val pagesFile = File(dataDir, "pages.json")
    assertTrue("pages.json must exist", pagesFile.exists())

    val rawCatalog = MushafDataParser.parseQuranJson(quranFile.readText(Charsets.UTF_8))
    val pagesMap = MushafDataParser.parsePagesJson(pagesFile.readText(Charsets.UTF_8))
    assertEquals(6236, pagesMap.size)

    // Spot checks against standard Madinah Mushaf (604 pages)
    assertEquals(1, pagesMap["1:1"])
    assertEquals(2, pagesMap["2:1"])
    assertEquals(42, pagesMap["2:255"])
    assertEquals(293, pagesMap["18:1"])
    assertEquals(440, pagesMap["36:1"])
    assertEquals(562, pagesMap["67:1"])
    assertEquals(604, pagesMap["114:6"])

    var prevPage = 1
    val seenPages = HashSet<Int>(604)
    for (surah in rawCatalog.summaries) {
      val verses = rawCatalog.versesBySurahId[surah.id].orEmpty()
      for (verse in verses) {
        val key = "${surah.id}:${verse.id}"
        val page = pagesMap[key] ?: error("Missing page mapping for $key")
        assertTrue("Page out of range for $key: $page", page in 1..604)
        assertTrue("Non-monotonic page at $key: $page < $prevPage", page >= prevPage)
        prevPage = page
        seenPages.add(page)
      }
    }
    assertEquals(604, seenPages.size)

    val enriched = MushafDataParser.attachPages(rawCatalog, pagesMap)
    assertEquals(1, enriched.summaries.first().startPage)
    assertEquals(2, enriched.summaries[1].startPage)
    assertEquals(49, enriched.summaries[1].endPage)
    assertEquals(604, enriched.firstVerseByPage.size)
    assertEquals(1, enriched.firstVerseByPage[1]?.surahId)
    assertEquals(2, enriched.firstVerseByPage[2]?.surahId)
    assertEquals(42, enriched.versesBySurahId[2]?.first { it.id == 255 }?.page)
  }

  @Test
  fun mergedBlankTafsirFallsBackToPreviousAyahAndPageInputParsesIndicAndAsciiDigits() {
    val synthetic = """
      [
        {"surah": 1, "ayah": 1, "text": "تفسير الآيتين معاً"},
        {"surah": 1, "ayah": 2, "text": ""}
      ]
    """.trimIndent()
    val parsed = MushafDataParser.parseSurahTafsirJson(synthetic)
    assertEquals("تفسير الآيتين معاً", parsed[1])
    assertTrue(parsed[2]?.contains("تفسير مدمج مع الآية 1") == true)
    assertTrue(parsed[2]?.contains("تفسير الآيتين معاً") == true)

    assertEquals("١", toArabicIndicDigits(1))
    assertEquals("٢٨٦", toArabicIndicDigits(286))
    assertEquals(1, parseMushafPageInput("1"))
    assertEquals(293, parseMushafPageInput("٢٩٣"))
    assertEquals(604, parseMushafPageInput(" ٦٠٤ "))
    assertNull(parseMushafPageInput("0"))
    assertNull(parseMushafPageInput("605"))
    assertNull(parseMushafPageInput("abc"))
  }

  @Test
  fun crossSurahAyahNavigationStepsAcrossBoundariesCorrectly() {
    val dataDir = resolveAssetsDir()
    val catalog = MushafDataParser.parseQuranJson(File(dataDir, "quran.json").readText(Charsets.UTF_8))
    val summaries = catalog.summaries

    assertNull(computePreviousAyahRef(summaries, 1, 1))
    assertEquals(AyahRef(1, 2), computeNextAyahRef(summaries, 1, 1))
    assertEquals(AyahRef(2, 1), computeNextAyahRef(summaries, 1, 7))
    assertEquals(AyahRef(1, 7), computePreviousAyahRef(summaries, 2, 1))
    assertEquals(AyahRef(2, 286), computePreviousAyahRef(summaries, 3, 1))
    assertEquals(AyahRef(3, 1), computeNextAyahRef(summaries, 2, 286))
    assertNull(computeNextAyahRef(summaries, 114, 6))
    assertEquals(AyahRef(114, 5), computePreviousAyahRef(summaries, 114, 6))
  }

  @Test
  fun versesAreNumberedMonotonicallyAndEmptyNumbersThrowCleanly() {
    val dataDir = resolveAssetsDir()
    val catalog = MushafDataParser.parseQuranJson(File(dataDir, "quran.json").readText(Charsets.UTF_8))
    for (surah in catalog.summaries) {
      val verses = catalog.versesBySurahId.getValue(surah.id)
      verses.forEachIndexed { idx, verse ->
        assertEquals("Surah ${surah.id} verse numbering mismatch", idx + 1, verse.id)
        assertTrue("Blank verse ${surah.id}:${verse.id}", verse.text.isNotBlank())
      }
    }

    var threwCleanly = false
    try {
      MushafDataParser.parsePagesJson("""{"1:1": }""")
    } catch (_: IllegalArgumentException) {
      threwCleanly = true
    }
    assertTrue("Expected IllegalArgumentException for empty JSON number", threwCleanly)
  }

  @Test
  fun adhkarHeaderAyahAndQuickAccessSurahsExistInBundledQuran() {
    val dataDir = resolveAssetsDir()
    val catalog = MushafDataParser.parseQuranJson(File(dataDir, "quran.json").readText(Charsets.UTF_8))

    val ahzab41 = catalog.versesBySurahId[33]?.firstOrNull { it.id == 41 }?.text
    assertFalse("Surah 33 Ayah 41 must exist in bundled quran.json", ahzab41.isNullOrBlank())

    val quickSurahs = listOf(
      HomeQuickAccessSurahs.SURAH_AL_BAQARAH_ID,
      HomeQuickAccessSurahs.SURAH_AL_KAHF_ID,
      HomeQuickAccessSurahs.SURAH_AL_MULK_ID,
    )
    assertEquals(listOf(2, 18, 67), quickSurahs)
    for (surahId in quickSurahs) {
      assertTrue("Missing quick access surah $surahId", catalog.summaries.any { it.id == surahId })
    }
  }
}
