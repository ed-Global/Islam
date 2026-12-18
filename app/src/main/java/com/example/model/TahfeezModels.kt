package com.example.model

import androidx.compose.runtime.Immutable
import java.util.Calendar

enum class TahfeezPlanMode(val id: String, val labelAr: String) {
  BY_MONTHS("by_months", "تحديد المدة بالأشهر"),
  BY_DAILY_PAGES("by_daily_pages", "تحديد الورد اليومي بالصفحات");

  companion object {
    fun fromId(id: String): TahfeezPlanMode =
      entries.firstOrNull { it.id == id } ?: BY_MONTHS
  }
}

enum class TahfeezStartType(val id: String, val labelAr: String) {
  FROM_FATIHAH("from_fatihah", "من الفاتحة"),
  FROM_JUZ("from_juz", "من جزء معين"),
  FROM_LAST_MEMORIZED("from_last_memorized", "من آخر محفوظ");

  companion object {
    fun fromId(id: String): TahfeezStartType =
      entries.firstOrNull { it.id == id } ?: FROM_FATIHAH
  }
}

enum class TahfeezBreakMode(val id: String, val labelAr: String) {
  REVIEW("review", "مراجعة أسبوعية"),
  REST("rest", "يوم راحة");

  companion object {
    fun fromId(id: String): TahfeezBreakMode =
      entries.firstOrNull { it.id == id } ?: REVIEW
  }
}

enum class TahfeezWeekday(
  val calendarValue: Int,
  val labelAr: String,
  val shortLabelAr: String,
) {
  SATURDAY(Calendar.SATURDAY, "السبت", "سبت"),
  SUNDAY(Calendar.SUNDAY, "الأحد", "أحد"),
  MONDAY(Calendar.MONDAY, "الاثنين", "اثنين"),
  TUESDAY(Calendar.TUESDAY, "الثلاثاء", "ثلاثاء"),
  WEDNESDAY(Calendar.WEDNESDAY, "الأربعاء", "أربعاء"),
  THURSDAY(Calendar.THURSDAY, "الخميس", "خميس"),
  FRIDAY(Calendar.FRIDAY, "الجمعة", "جمعة");

  companion object {
    fun labelFor(calendarValue: Int): String =
      entries.firstOrNull { it.calendarValue == calendarValue }?.labelAr ?: "اليوم"
  }
}

@Immutable
data class JuzInfo(
  val number: Int,
  val nameAr: String,
  val standardStartPage: Int,
)

object QuranJuzData {
  const val DEFAULT_TOTAL_PAGES = 604
  const val MIN_TOTAL_PAGES = 100
  const val MAX_TOTAL_PAGES = 1200

  val entries: List<JuzInfo> = listOf(
    JuzInfo(1, "الجزء الأول — الفاتحة", 1),
    JuzInfo(2, "الجزء الثاني — سيقول", 22),
    JuzInfo(3, "الجزء الثالث — تلك الرسل", 42),
    JuzInfo(4, "الجزء الرابع — لن تنالوا", 62),
    JuzInfo(5, "الجزء الخامس — والمحصنات", 82),
    JuzInfo(6, "الجزء السادس — لا يحب الله", 102),
    JuzInfo(7, "الجزء السابع — وإذا سمعوا", 121),
    JuzInfo(8, "الجزء الثامن — ولو أننا", 142),
    JuzInfo(9, "الجزء التاسع — قال الملأ", 162),
    JuzInfo(10, "الجزء العاشر — واعلموا", 182),
    JuzInfo(11, "الجزء الحادي عشر — يعتذرون", 201),
    JuzInfo(12, "الجزء الثاني عشر — وما من دابة", 222),
    JuzInfo(13, "الجزء الثالث عشر — وما أبرئ", 242),
    JuzInfo(14, "الجزء الرابع عشر — ربما", 262),
    JuzInfo(15, "الجزء الخامس عشر — سبحان الذي", 282),
    JuzInfo(16, "الجزء السادس عشر — قال ألم", 302),
    JuzInfo(17, "الجزء السابع عشر — اقترب", 322),
    JuzInfo(18, "الجزء الثامن عشر — قد أفلح", 342),
    JuzInfo(19, "الجزء التاسع عشر — وقال الذين", 362),
    JuzInfo(20, "الجزء العشرون — أمن خلق", 382),
    JuzInfo(21, "الجزء الحادي والعشرون — اتل ما أوحي", 402),
    JuzInfo(22, "الجزء الثاني والعشرون — ومن يقنت", 422),
    JuzInfo(23, "الجزء الثالث والعشرون — وما لي", 442),
    JuzInfo(24, "الجزء الرابع والعشرون — فمن أظلم", 462),
    JuzInfo(25, "الجزء الخامس والعشرون — إليه يرد", 482),
    JuzInfo(26, "الجزء السادس والعشرون — حم", 502),
    JuzInfo(27, "الجزء السابع والعشرون — قال فما خطبكم", 522),
    JuzInfo(28, "الجزء الثامن والعشرون — قد سمع الله", 542),
    JuzInfo(29, "الجزء التاسع والعشرون — تبارك", 562),
    JuzInfo(30, "الجزء الثلاثون — عمّ", 582),
  )

  fun startPageForJuz(juzNumber: Int, totalMushafPages: Int = DEFAULT_TOTAL_PAGES): Int {
    val safeTotal = totalMushafPages.coerceIn(MIN_TOTAL_PAGES, MAX_TOTAL_PAGES)
    val info = entries.firstOrNull { it.number == juzNumber } ?: entries.first()
    if (safeTotal == DEFAULT_TOTAL_PAGES) {
      return info.standardStartPage
    }
    val scaled = (((info.standardStartPage - 1).toDouble() * (safeTotal - 1).toDouble()) / 603.0)
      .let { kotlin.math.round(it).toInt() + 1 }
    return scaled.coerceIn(1, safeTotal)
  }
}

@Immutable
data class TahfeezPlanConfig(
  val mode: TahfeezPlanMode = TahfeezPlanMode.BY_MONTHS,
  val targetMonths: Int = 6,
  val dailyPagesTarget: Int = 2,
  val totalMushafPages: Int = QuranJuzData.DEFAULT_TOTAL_PAGES,
  val startType: TahfeezStartType = TahfeezStartType.FROM_FATIHAH,
  val startJuz: Int = 1,
  val startPageOverride: Int = 1,
  val breakWeekdays: Set<Int> = emptySet(),
  val breakMode: TahfeezBreakMode = TahfeezBreakMode.REVIEW,
  val startWeekday: Int = Calendar.SATURDAY,
  val createdAtMillis: Long = 0L,
)

@Immutable
data class TahfeezDayEntry(
  val dayIndex: Int,
  val weekdayCalendar: Int,
  val isBreakDay: Boolean,
  val breakMode: TahfeezBreakMode?,
  val startPage: Int,
  val endPage: Int,
  val pageCount: Int,
  val reviewFromPage: Int = 0,
  val reviewToPage: Int = 0,
)

@Immutable
data class TahfeezPlanSummary(
  val effectiveStartPage: Int,
  val totalMushafPages: Int,
  val pagesToMemorize: Int,
  val averageDailyPages: Double,
  val minDailyPages: Int,
  val maxDailyPages: Int,
  val approximateJuzPerDay: Double,
  val approximateRubPerDay: Double,
  val memorizationDaysCount: Int,
  val breakDaysCount: Int,
  val totalScheduleDays: Int,
  val estimatedMonths: Double,
  val days: List<TahfeezDayEntry>,
)

@Immutable
data class TahfeezPersistedState(
  val hasSavedPlan: Boolean = false,
  val config: TahfeezPlanConfig = TahfeezPlanConfig(),
  val completedDayIndices: Set<Int> = emptySet(),
  val lastMemorizedPage: Int = 0,
)
