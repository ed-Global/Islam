package com.example.util

import org.json.JSONArray

/**
 * Loads verse text from `assets/data/quran.json` and resolves linked Quran segments
 * in `adhkar.json` with safe fallback to embedded segment text if lookup fails.
 */
object QuranTextResolver {

  /**
   * Parses `quran.json` into `Map<surahId, Map<ayahId, verseText>>`.
   */
  fun parseQuranJson(jsonText: String): Map<Int, Map<Int, String>> {
    return try {
      val root = JSONArray(jsonText)
      buildMap {
        for (i in 0 until root.length()) {
          val surahObj = root.optJSONObject(i) ?: continue
          val surahId = surahObj.optInt("id", -1)
          if (surahId !in 1..114) continue
          val versesArr = surahObj.optJSONArray("verses") ?: continue
          val verseMap = buildMap {
            for (j in 0 until versesArr.length()) {
              val vObj = versesArr.optJSONObject(j) ?: continue
              val ayahId = vObj.optInt("id", -1)
              val text = vObj.optString("text", "")
              if (ayahId > 0 && text.isNotBlank()) {
                put(ayahId, text.trim())
              }
            }
          }
          if (verseMap.isNotEmpty()) put(surahId, verseMap)
        }
      }
    } catch (_: Exception) {
      emptyMap()
    }
  }

  /**
   * Resolves authentic Mushaf text for a `(surahId, fromAyah..toAyah)` reference.
   * For multi-ayah full ranges, joins verses with ` ۝ `.
   * For partial excerpts, locates the exact matching Mushaf span using [QuranVerseNormalizer].
   */
  fun resolveSegmentText(
    quranMap: Map<Int, Map<Int, String>>,
    surahId: Int,
    fromAyah: Int,
    toAyah: Int,
    fullRange: Boolean,
    fallbackText: String,
  ): String {
    val surahVerses = quranMap[surahId] ?: return fallbackText
    if (fromAyah <= 0 || toAyah < fromAyah) return fallbackText
    val verses = (fromAyah..toAyah).mapNotNull { surahVerses[it] }
    if (verses.size != (toAyah - fromAyah + 1)) return fallbackText

    val joined = verses.joinToString(" ۝ ")
    if (fullRange) {
      return joined
    }

    val span = QuranVerseNormalizer.findExcerptSpanInMushaf(joined, fallbackText)
    return if (span != null) {
      joined.substring(span).trim()
    } else {
      // Safe fallback: preserve exact readability if an excerpt spans omitted clauses (e.g. "قال")
      fallbackText
    }
  }
}
