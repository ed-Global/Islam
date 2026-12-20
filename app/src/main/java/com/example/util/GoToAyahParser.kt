package com.example.util

import com.example.model.SurahSummary
import com.example.model.getStandardSurahVerseCount

data class GoToAyahTarget(
  val surahId: Int,
  val ayahId: Int,
)

object GoToAyahParser {

  /**
   * Converts Arabic-Indic and Eastern Arabic digits to ASCII digits.
   */
  fun normalizeDigits(raw: String): String {
    return raw.map { ch ->
      when (ch) {
        in '٠'..'٩' -> '0' + (ch - '٠')
        in '۰'..'۹' -> '0' + (ch - '۰')
        '：' -> ':'
        else -> ch
      }
    }.joinToString("")
  }

  /**
   * Resolves a user entry into a validated `(surahId, ayahId)` pair.
   * Supports:
   * - `"2:255"` or `"٢:٢٥٥"` (surah:ayah format, overrides [selectedSurahId])
   * - `"255"` or `"٢٥٥"` (ayah number inside [selectedSurahId])
   * Returns null if out of bounds, blank, zero, negative, or malformed.
   */
  fun parse(
    rawInput: String,
    selectedSurahId: Int,
    surahSummaries: List<SurahSummary> = emptyList(),
  ): GoToAyahTarget? {
    val cleaned = normalizeDigits(rawInput).trim().replace(" ", "")
    if (cleaned.isEmpty()) return null

    if (cleaned.contains(':')) {
      val parts = cleaned.split(':')
      if (parts.size != 2) return null
      val surahId = parts[0].toIntOrNull() ?: return null
      val ayahId = parts[1].toIntOrNull() ?: return null
      if (surahId !in 1..114) return null
      val maxVerses = verseCountFor(surahId, surahSummaries)
      if (ayahId !in 1..maxVerses) return null
      return GoToAyahTarget(surahId = surahId, ayahId = ayahId)
    }

    if (selectedSurahId !in 1..114) return null
    val ayahId = cleaned.toIntOrNull() ?: return null
    val maxVerses = verseCountFor(selectedSurahId, surahSummaries)
    if (ayahId !in 1..maxVerses) return null
    return GoToAyahTarget(surahId = selectedSurahId, ayahId = ayahId)
  }

  fun verseCountFor(surahId: Int, surahSummaries: List<SurahSummary> = emptyList()): Int {
    val fromList = surahSummaries.firstOrNull { it.id == surahId }?.totalVerses ?: 0
    return if (fromList > 0) fromList else getStandardSurahVerseCount(surahId).coerceAtLeast(1)
  }
}
