package com.example.model

import androidx.compose.runtime.Immutable

@Immutable
data class TafsirSource(
  val slug: String,
  val nameAr: String,
  val descriptionAr: String,
)

object TafsirSources {
  val entries: List<TafsirSource> = listOf(
    TafsirSource(
      slug = "ar-tafsir-muyassar",
      nameAr = "التفسير الميسر",
      descriptionAr = "مجمع الملك فهد لطباعة المصحف الشريف عبر مشروع tafsir_api",
    ),
  )

  val defaultSource: TafsirSource
    get() = entries.first()
}

enum class SurahRevelationType(val id: String, val labelAr: String) {
  MECCAN("meccan", "مكية"),
  MEDINAN("medinan", "مدنية");

  companion object {
    fun fromId(id: String): SurahRevelationType =
      entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: MECCAN
  }
}

@Immutable
data class SurahSummary(
  val id: Int,
  val nameAr: String,
  val transliteration: String,
  val type: SurahRevelationType,
  val totalVerses: Int,
  val startPage: Int = 0,
  val endPage: Int = 0,
)

@Immutable
data class QuranVerse(
  val id: Int,
  val text: String,
  val page: Int = 0,
)

@Immutable
data class MushafPageTarget(
  val surahId: Int,
  val surahNameAr: String,
  val ayahId: Int,
  val pageNumber: Int,
)

@Immutable
data class SurahContent(
  val summary: SurahSummary,
  val verses: List<QuranVerse>,
  val basmalahText: String?,
)

@Immutable
data class TafsirEntry(
  val ayah: Int,
  val surah: Int,
  val text: String,
)

@Immutable
data class MushafBookmark(
  val surahId: Int,
  val surahNameAr: String,
  val ayahId: Int,
  val versePreview: String,
  val savedAtMillis: Long,
)

@Immutable
data class MushafReadingPosition(
  val surahId: Int,
  val surahNameAr: String,
  val ayahId: Int,
  val pageNumber: Int = 0,
  val updatedAtMillis: Long,
)

@Immutable
data class AyahRef(
  val surahId: Int,
  val ayahId: Int,
)

fun computePreviousAyahRef(
  summaries: List<SurahSummary>,
  surahId: Int,
  ayahId: Int,
): AyahRef? {
  if (ayahId > 1) return AyahRef(surahId, ayahId - 1)
  if (surahId <= 1) return null
  val prevSurah = summaries.firstOrNull { it.id == surahId - 1 } ?: return null
  return AyahRef(prevSurah.id, prevSurah.totalVerses.coerceAtLeast(1))
}

fun computeNextAyahRef(
  summaries: List<SurahSummary>,
  surahId: Int,
  ayahId: Int,
): AyahRef? {
  val currentSurah = summaries.firstOrNull { it.id == surahId } ?: return null
  if (ayahId < currentSurah.totalVerses) return AyahRef(surahId, ayahId + 1)
  if (surahId >= 114) return null
  val nextSurah = summaries.firstOrNull { it.id == surahId + 1 } ?: return null
  return AyahRef(nextSurah.id, 1)
}

fun toArabicIndicDigits(number: Int): String {
  val raw = number.toString()
  val sb = StringBuilder(raw.length)
  for (ch in raw) {
    if (ch in '0'..'9') {
      sb.append(('٠'.code + (ch - '0')).toChar())
    } else {
      sb.append(ch)
    }
  }
  return sb.toString()
}
