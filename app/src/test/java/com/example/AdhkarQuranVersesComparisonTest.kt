package com.example

import com.example.util.QuranVerseNormalizer
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure-JVM unit test verifying every Quranic verse/excerpt segment linked inside
 * `src/main/assets/adhkar.json` against the authentic Mushaf in `src/main/assets/data/quran.json`.
 *
 * Uses the existing [PureJsonParser] (so it runs cleanly on pure JVM without Robolectric) and
 * [QuranVerseNormalizer] (strips diacritics/stop signs/small symbols/tatweel, maps ٱ→ا,
 * maps U+0654 on waw/yeh/alef→ؤ/ئ/أ, expands dagger alef, keeps ى/ي and ة/ه distinct).
 * Fails immediately on any real word discrepancy.
 */
class AdhkarQuranVersesComparisonTest {

  private fun resolveAssetFile(relative: String): File {
    val candidates = listOf(
      File("src/main/assets/$relative"),
      File("app/src/main/assets/$relative"),
    )
    return candidates.firstOrNull { it.isFile }
      ?: error("Asset file not found: $relative (checked ${candidates.map { it.absolutePath }})")
  }

  @Suppress("UNCHECKED_CAST")
  private fun parseAdhkar(): List<Map<String, Any?>> =
    AdhkarDataTest.PureJsonParser(resolveAssetFile("adhkar.json").readText(Charsets.UTF_8)).parseValue() as List<Map<String, Any?>>

  @Suppress("UNCHECKED_CAST")
  private fun parseQuranMap(): Map<Int, Map<Int, String>> {
    val list = AdhkarDataTest.PureJsonParser(resolveAssetFile("data/quran.json").readText(Charsets.UTF_8)).parseValue() as List<Map<String, Any?>>
    return list.associate { sObj ->
      val sid = (sObj["id"] as Number).toInt()
      val verses = (sObj["verses"] as List<Map<String, Any?>>).associate { vObj ->
        (vObj["id"] as Number).toInt() to (vObj["text"] as String).trim()
      }
      sid to verses
    }
  }

  @Suppress("UNCHECKED_CAST")
  @Test
  fun sleepTasbihIsSplitIntoThreeSeparateItems() {
    val adhkar = parseAdhkar()
    val sleepCat = adhkar.first { it["id"] == "sleep" }
    val items = sleepCat["items"] as List<Map<String, Any?>>

    val s8 = items.firstOrNull { it["id"] == "s_8" }
    val s8_2 = items.firstOrNull { it["id"] == "s_8_2" }
    val s8_3 = items.firstOrNull { it["id"] == "s_8_3" }

    assertEquals(33, (s8?.get("count") as? Number)?.toInt())
    assertEquals("سُبْحَانَ اللَّهِ.", s8?.get("text"))
    assertEquals("خير لكما من خادم — متفق عليه", s8?.get("note"))
    assertEquals(33, (s8_2?.get("count") as? Number)?.toInt())
    assertEquals("الْحَمْدُ لِلَّهِ.", s8_2?.get("text"))
    assertEquals(34, (s8_3?.get("count") as? Number)?.toInt())
    assertEquals("اللَّهُ أَكْبَرُ.", s8_3?.get("text"))
  }

  @Suppress("UNCHECKED_CAST")
  @Test
  fun allLinkedQuranSegmentsMatchMushafWithoutRealDifferences() {
    val quranMap = parseQuranMap()
    assertEquals("Expected all 114 surahs in quran.json", 114, quranMap.size)

    val adhkar = parseAdhkar()
    val realDifferences = mutableListOf<String>()
    var checkedSegments = 0

    for (cat in adhkar) {
      val catId = cat["id"] as String
      val items = cat["items"] as List<Map<String, Any?>>
      for (item in items) {
        val itemId = item["id"] as String
        val segments = item["segments"] as? List<Map<String, Any?>> ?: continue

        for (seg in segments) {
          if (seg["type"] != "quran") continue
          checkedSegments++

          val surahId = (seg["surahId"] as Number).toInt()
          val fromAyah = (seg["fromAyah"] as Number).toInt()
          val toAyah = (seg["toAyah"] as Number).toInt()
          val fullRange = seg["fullRange"] as? Boolean ?: false
          val adhkarText = seg["text"] as String

          val surahVerses = quranMap[surahId]
          if (surahVerses == null) {
            realDifferences.add("$catId/$itemId: missing surah $surahId")
            continue
          }
          val mushafJoined = (fromAyah..toAyah).mapNotNull { surahVerses[it] }.joinToString(" ۝ ")
          if (mushafJoined.isBlank()) {
            realDifferences.add("$catId/$itemId: missing ayat $surahId:$fromAyah-$toAyah")
            continue
          }

          if (fullRange) {
            val aWords = collapseVocative(QuranVerseNormalizer.normalize(adhkarText).split(' ').filter { it.isNotEmpty() })
            val mWords = collapseVocative(QuranVerseNormalizer.normalize(mushafJoined).split(' ').filter { it.isNotEmpty() })
            if (aWords.size != mWords.size) {
              realDifferences.add("$catId/$itemId ($surahId:$fromAyah-$toAyah): word count ${aWords.size} != ${mWords.size}")
            } else {
              for (wIdx in aWords.indices) {
                if (!QuranVerseNormalizer.areWordsRasmEquivalent(aWords[wIdx], mWords[wIdx])) {
                  realDifferences.add(
                    "$catId/$itemId ($surahId:$fromAyah-$toAyah) word#$wIdx: adhkar='${aWords[wIdx]}' vs mushaf='${mWords[wIdx]}'",
                  )
                }
              }
            }
          } else {
            val span = QuranVerseNormalizer.findExcerptSpanInMushaf(mushafJoined, adhkarText)
            if (span == null) {
              realDifferences.add(
                "$catId/$itemId ($surahId:$fromAyah-$toAyah): excerpt not found in Mushaf: '$adhkarText'",
              )
            }
          }
        }
      }
    }

    assertTrue("Expected at least 55 linked Quran segments, found $checkedSegments", checkedSegments >= 55)
    assertTrue(
      "Real differences between adhkar.json and quran.json:\n${realDifferences.joinToString("\n")}",
      realDifferences.isEmpty(),
    )
  }

  private fun collapseVocative(words: List<String>): List<String> {
    val out = mutableListOf<String>()
    var i = 0
    while (i < words.size) {
      if (words[i] == "يا" && i + 1 < words.size && words[i + 1] == "أيها") {
        out.add("ياأيها")
        i += 2
      } else {
        out.add(words[i])
        i++
      }
    }
    return out
  }
}
