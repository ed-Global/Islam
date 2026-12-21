package com.example.util

/**
 * Pure-JVM normalizer for comparing Quranic verse text inside `adhkar.json`
 * against the authentic Uthmani text in `assets/data/quran.json`.
 *
 * Rules applied:
 * - Strip tatweel (`U+0640`), diacritics/harakat, stop signs, and small Quranic marks.
 * - Convert alef wasla (`ٱ`, `U+0671`) to bare alef (`ا`).
 * - Convert `U+0654` (hamza above) on waw/yeh/alef to `ؤ` / `ئ` / `أ`, and `U+0655` on alef to `إ`.
 * - Handle dagger alef (`U+0670`) by expanding it to `ا` so words like `السَّمَٰوَٰتِ` match `السماوات`.
 * - Intentionally does NOT normalize `ى`/`ي` or `ة`/`ه`.
 */
object QuranVerseNormalizer {

  private val PUNCTUATION_AND_DIGITS = Regex("[﴿﴾۝()\\[\\]{}.,،؛:؟!\\-—\"'«»0-9٠-٩\\n\\r\\t]")
  private val MULTI_SPACE = Regex("\\s+")

  fun normalize(input: String): String {
    if (input.isEmpty()) return ""
    // Remove tatweel first so U+0654 written over tatweel sits next to its carrier.
    val noTatweel = input.replace("\u0640", "").replace('\u0671', '\u0627')

    val filtered = StringBuilder(noTatweel.length)
    for (ch in noTatweel) {
      val code = ch.code
      when {
        code == 0x0654 || code == 0x0655 || code == 0x0670 -> filtered.append(ch)
        code in 0x0610..0x061A || code in 0x064B..0x065F || code in 0x06D6..0x06ED -> Unit
        PUNCTUATION_AND_DIGITS.matches(ch.toString()) -> filtered.append(' ')
        else -> filtered.append(ch)
      }
    }

    val composed = filtered.toString()
      .replace("\u0648\u0654", "\u0624") // ؤ -> ؤ
      .replace("\u064A\u0654", "\u0626") // ئ -> ئ
      .replace("\u0649\u0654", "\u0626") // ىٔ -> ئ
      .replace("\u0627\u0654", "\u0623") // أ -> أ
      .replace("\u0627\u0655", "\u0625") // إ -> إ
      .replace("\u0654", "")
      .replace("\u0655", "")
      .replace("\u0670", "\u0627") // dagger alef -> ا

    return MULTI_SPACE.replace(composed, " ").trim()
  }

  /**
   * Returns true if two normalized Arabic words are identical OR match only by
   * well-known Uthmani rasm vs standard imla'i orthographic encoding
   * (without ever equating `ى/ي` or `ة/ه` indiscriminately).
   */
  fun areWordsRasmEquivalent(adhkarWord: String, mushafWord: String): Boolean {
    if (adhkarWord == mushafWord) return true
    if ((adhkarWord to mushafWord) in KNOWN_UTHMANI_PAIRS ||
      (mushafWord to adhkarWord) in KNOWN_UTHMANI_PAIRS
    ) {
      return true
    }
    // Dagger alef expanded after alif maqsura (`علىا` vs `على`, `الحسنىا` vs `الحسنى`)
    if (mushafWord.replace("\u0649\u0627", "\u0649") == adhkarWord) return true
    if (mushafWord.replace("\u0649\u0627", "\u0627") == adhkarWord) return true
    // Dagger alef expanded after waw (`الصلواة` vs `الصلاة`)
    if (mushafWord.replace("\u0648\u0627", "\u0627") == adhkarWord) return true
    // Dagger alef expanded inside common words (`إلاه` vs `إله`, `الرحمان` vs `الرحمن`, `هاذا` vs `هذا`)
    if (mushafWord.replace("\u0627", "") == adhkarWord.replace("\u0627", "") &&
      isOnlyDefectiveAlefDiff(adhkarWord, mushafWord)
    ) {
      return true
    }
    // Hamza madda encoding (`آ` vs `ءا` / `أا`)
    if (adhkarWord.replace("آ", "ءا") == mushafWord) return true
    if (adhkarWord.replace("آ", "ا") == mushafWord.replace("ءا", "ا")) {
      if (adhkarWord.contains('آ') && (mushafWord.contains("ءا") || mushafWord.contains('أ'))) return true
    }
    return false
  }

  private fun isOnlyDefectiveAlefDiff(a: String, b: String): Boolean {
    var i = 0
    var j = 0
    while (i < a.length && j < b.length) {
      if (a[i] == b[j]) {
        i++
        j++
      } else if (a[i] == '\u0627') {
        i++
      } else if (b[j] == '\u0627') {
        j++
      } else {
        return false
      }
    }
    while (i < a.length && a[i] == '\u0627') i++
    while (j < b.length && b[j] == '\u0627') j++
    return i == a.length && j == b.length
  }

  private val KNOWN_UTHMANI_PAIRS: Set<Pair<String, String>> = setOf(
    "السماوات" to "السموات",
    "يؤوده" to "ئوده",
    "آمن" to "ءامن",
    "آمنا" to "ءامنا",
    "آتنا" to "ءاتنا",
    "وملآئكته" to "وملائكته",
    "مولانا" to "مولىانا",
    "مولانا" to "مولىنا",
    "لآيات" to "لأيات",
    "الليل" to "اليل",
    "والليل" to "واليل",
    "الصلاة" to "الصلواة",
    "الصلاة" to "الصلوة",
    "شعآئر" to "شعائر",
    "ترضاه" to "ترضىاه",
    "ترضاه" to "ترضىه",
    "سيئاتنا" to "سئاتنا",
    "سيئاتنا" to "سياتنا",
    "أزواجنا" to "أزوجنا",
    "وذرياتنا" to "وذريتنا",
    "الشياطين" to "الشيطين",
    "همزات" to "همزت",
    "ولوالدي" to "ولولدي",
    "لإبراهيم" to "لإبرهيم",
    "يأيها" to "ياأيها",
    "يا أيها" to "ياأيها",
  )

  /**
   * Finds the exact character span of an excerpt inside raw Mushaf verse text,
   * using word-level normalized matching. Returns null if not found.
   */
  fun findExcerptSpanInMushaf(rawMushaf: String, rawExcerpt: String): IntRange? {
    val mushafWordRanges = mutableListOf<IntRange>()
    var start = -1
    for (idx in rawMushaf.indices) {
      val ch = rawMushaf[idx]
      val isSep = ch.isWhitespace() || ch == '۝' || ch == '﴿' || ch == '﴾'
      if (!isSep && start == -1) {
        start = idx
      } else if (isSep && start != -1) {
        mushafWordRanges.add(start until idx)
        start = -1
      }
    }
    if (start != -1) mushafWordRanges.add(start until rawMushaf.length)

    val normMushafWords = mushafWordRanges.map { normalize(rawMushaf.substring(it)) }
      .mapIndexedNotNull { idx, w -> if (w.isNotEmpty()) idx to w else null }

    val excerptWords = normalize(rawExcerpt).split(' ').filter { it.isNotEmpty() }
    if (excerptWords.isEmpty() || normMushafWords.isEmpty()) return null

    // Handle fused Uthmani `ياأيها` / split `يا أيها` seamlessly during matching.
    val compactExcerpt = collapseVocativeYa(excerptWords)
    val compactMushaf = collapseVocativeYaPairs(normMushafWords)

    var searchFrom = 0
    while (searchFrom + compactExcerpt.size <= compactMushaf.size) {
      var allMatch = true
      var eIdx = 0
      var mIdx = searchFrom
      var matchedEndPairIdx = searchFrom
      while (eIdx < compactExcerpt.size && mIdx < compactMushaf.size) {
        val ew = compactExcerpt[eIdx]
        val mw = compactMushaf[mIdx].second
        if (areWordsRasmEquivalent(ew, mw)) {
          matchedEndPairIdx = mIdx
          eIdx++
          mIdx++
        } else if (ew == "قال" || mw == "قال") {
          // Only allow skipping introductory verb `قال` inside multi-ayah prophetic dua excerpts (e.g. 20:25).
          if (eIdx == 0 && mw == "قال") {
            mIdx++
          } else if (mw == "قال" && eIdx > 0) {
            mIdx++
          } else {
            allMatch = false
            break
          }
        } else {
          allMatch = false
          break
        }
      }
      if (allMatch && eIdx == compactExcerpt.size) {
        val firstOrigIdx = compactMushaf[searchFrom].first
        val lastOrigIdx = compactMushaf[matchedEndPairIdx].third
        return mushafWordRanges[firstOrigIdx].first..mushafWordRanges[lastOrigIdx].last
      }
      searchFrom++
    }
    return null
  }

  private fun collapseVocativeYa(words: List<String>): List<String> {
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

  private fun collapseVocativeYaPairs(
    words: List<Pair<Int, String>>,
  ): List<Triple<Int, String, Int>> {
    val out = mutableListOf<Triple<Int, String, Int>>()
    var i = 0
    while (i < words.size) {
      if (words[i].second == "يا" && i + 1 < words.size && words[i + 1].second == "أيها") {
        out.add(Triple(words[i].first, "ياأيها", words[i + 1].first))
        i += 2
      } else {
        out.add(Triple(words[i].first, words[i].second, words[i].first))
        i++
      }
    }
    return out
  }
}
