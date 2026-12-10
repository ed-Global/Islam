package com.example

import com.example.data.MushafDataParser
import com.example.model.SurahRevelationType
import com.example.model.TafsirSources
import com.example.model.toArabicIndicDigits
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
  fun mergedBlankTafsirFallsBackToPreviousAyahAndIndicDigitsWork() {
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
  }
}
