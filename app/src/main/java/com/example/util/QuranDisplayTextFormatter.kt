package com.example.util

import com.example.model.DhikrFontChoice

/**
 * Display-only normalizer for Quranic text.
 *
 * Keeps `assets/data/quran.json` (and its SHA-256 integrity manifest) untouched while:
 * 1. Fixing Surah Al-Baqarah 2:72 (`فَٱدَّـٰرَ\u2009ٰٔتُمۡ`), where combining marks on a thin space
 *    (`U+2009 U+0670 U+0654`) break shaping on Android/Amiri Quran, replacing them with clean
 *    hamza sakinah on the line (`ءۡ`, matching existing Uthmani words like `رُءۡيَاكَ` in 12:5).
 * 2. When the user selects [DhikrFontChoice.CAIRO], mapping the most common Uthmani-only
 *    diacritics missing from `cairo.ttf` to their standard Arabic equivalents so Cairo renders
 *    consistently without mixed-font fallback glitches.
 */
object QuranDisplayTextFormatter {

  // Unique glitch in bundled data/quran.json at Surah 2 Ayah 72: رَ + THIN SPACE + ٰ + ٔ + ت
  private const val BROKEN_BAQARAH_72_SEQ = "\u0631\u064E\u2009\u0670\u0654\u062A"
  private const val FIXED_BAQARAH_72_SEQ = "\u0631\u064E\u0621\u06E1\u062A"

  fun formatForQuranDisplay(
    rawText: String,
    fontChoice: DhikrFontChoice,
  ): String {
    if (rawText.isEmpty()) return rawText
    val glitchFixed = if (rawText.contains('\u2009')) {
      rawText
        .replace(BROKEN_BAQARAH_72_SEQ, FIXED_BAQARAH_72_SEQ)
        .replace("\u2009", "")
    } else {
      rawText
    }
    if (fontChoice != DhikrFontChoice.CAIRO) return glitchFixed

    val sb = StringBuilder(glitchFixed.length)
    for (ch in glitchFixed) {
      when (ch) {
        '\u06E1' -> sb.append('\u0652') // Uthmani sukun -> standard sukun
        '\u0657' -> sb.append('\u064B') // Uthmani open fathatan -> standard fathatan
        '\u065E' -> sb.append('\u064C') // Uthmani open dammatan -> standard dammatan
        else -> sb.append(ch)
      }
    }
    return sb.toString()
  }
}
