package com.example.util

import com.example.model.QuranJuzData
import com.example.model.SurahSummary
import com.example.model.TahfeezBreakMode
import com.example.model.TahfeezDayEntry
import com.example.model.TahfeezPersistedState
import com.example.model.TahfeezPlanConfig
import com.example.model.TahfeezPlanMode
import com.example.model.TahfeezPlanSummary
import com.example.model.TahfeezStartType
import com.example.model.toArabicIndicDigits
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToInt

object TahfeezPlanner {

  const val MAX_MONTHS = 120
  const val DAYS_PER_MONTH = 30
  private const val MAX_COMPLETED_ENTRIES = 5000

  fun parsePositiveIntInput(raw: String, min: Int, max: Int): Int? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    val normalized = buildString(trimmed.length) {
      for (ch in trimmed) {
        when (ch) {
          in '0'..'9' -> append(ch)
          in '٠'..'٩' -> append(('0'.code + (ch - '٠')).toChar())
          in '۰'..'۹' -> append(('0'.code + (ch - '۰')).toChar())
          else -> return null
        }
      }
    }
    val value = normalized.toIntOrNull() ?: return null
    return value.takeIf { it in min..max }
  }

  fun sanitizeBreakWeekdays(days: Set<Int>): Set<Int> {
    val valid = days.filter { it in Calendar.SUNDAY..Calendar.SATURDAY }.toSet()
    // Ensure at least one memorization day remains per week
    return if (valid.size >= 7) valid.take(6).toSet() else valid
  }

  fun resolveStartPageForConfig(
    config: TahfeezPlanConfig,
    lastMemorizedPage: Int,
    fallbackReadingPage: Int = 0,
    useFrozenOverrideIfSaved: Boolean = false,
  ): Int {
    val safeTotal = config.totalMushafPages.coerceIn(
      QuranJuzData.MIN_TOTAL_PAGES,
      QuranJuzData.MAX_TOTAL_PAGES,
    )
    if (useFrozenOverrideIfSaved && config.startPageOverride in 1..safeTotal) {
      return config.startPageOverride
    }
    return when (config.startType) {
      TahfeezStartType.FROM_FATIHAH -> 1
      TahfeezStartType.FROM_JUZ ->
        QuranJuzData.startPageForJuz(config.startJuz.coerceIn(1, 30), safeTotal)
      TahfeezStartType.FROM_LAST_MEMORIZED -> {
        when {
          lastMemorizedPage in 1 until safeTotal -> lastMemorizedPage + 1
          lastMemorizedPage >= safeTotal -> 1
          fallbackReadingPage in 1..safeTotal -> fallbackReadingPage
          else -> 1
        }
      }
    }
  }

  fun buildPlan(
    config: TahfeezPlanConfig,
    lastMemorizedPage: Int = 0,
    fallbackReadingPage: Int = 0,
    useFrozenOverride: Boolean = false,
  ): TahfeezPlanSummary {
    val safeTotal = config.totalMushafPages.coerceIn(
      QuranJuzData.MIN_TOTAL_PAGES,
      QuranJuzData.MAX_TOTAL_PAGES,
    )
    val startPage = resolveStartPageForConfig(
      config = config,
      lastMemorizedPage = lastMemorizedPage,
      fallbackReadingPage = fallbackReadingPage,
      useFrozenOverrideIfSaved = useFrozenOverride,
    ).coerceIn(1, safeTotal)

    val pagesToMemorize = (safeTotal - startPage + 1).coerceAtLeast(1)
    val safeBreakDays = sanitizeBreakWeekdays(config.breakWeekdays)
    val startWeekday = if (config.startWeekday in Calendar.SUNDAY..Calendar.SATURDAY) {
      config.startWeekday
    } else {
      Calendar.SATURDAY
    }

    val days = when (config.mode) {
      TahfeezPlanMode.BY_MONTHS -> buildByMonthsSchedule(
        startPage = startPage,
        totalPages = safeTotal,
        targetMonths = config.targetMonths.coerceIn(1, MAX_MONTHS),
        startWeekday = startWeekday,
        breakWeekdays = safeBreakDays,
        breakMode = config.breakMode,
      )

      TahfeezPlanMode.BY_DAILY_PAGES -> buildByDailyPagesSchedule(
        startPage = startPage,
        totalPages = safeTotal,
        dailyPages = config.dailyPagesTarget.coerceIn(1, pagesToMemorize),
        startWeekday = startWeekday,
        breakWeekdays = safeBreakDays,
        breakMode = config.breakMode,
      )
    }

    val memDays = days.filter { !it.isBreakDay }
    val memCount = memDays.size.coerceAtLeast(1)
    val breakCount = days.count { it.isBreakDay }
    val minDaily = memDays.minOfOrNull { it.pageCount } ?: 0
    val maxDaily = memDays.maxOfOrNull { it.pageCount } ?: 0
    val avgDaily = pagesToMemorize.toDouble() / memCount.toDouble()
    val approxJuz = avgDaily * 30.0 / safeTotal.toDouble()
    val approxRub = avgDaily * 240.0 / safeTotal.toDouble()
    val totalDays = days.size
    val estimatedMonths = totalDays.toDouble() / DAYS_PER_MONTH.toDouble()

    return TahfeezPlanSummary(
      effectiveStartPage = startPage,
      totalMushafPages = safeTotal,
      pagesToMemorize = pagesToMemorize,
      averageDailyPages = avgDaily,
      minDailyPages = minDaily,
      maxDailyPages = maxDaily,
      approximateJuzPerDay = approxJuz,
      approximateRubPerDay = approxRub,
      memorizationDaysCount = memCount,
      breakDaysCount = breakCount,
      totalScheduleDays = totalDays,
      estimatedMonths = estimatedMonths,
      days = days,
    )
  }

  private fun buildByMonthsSchedule(
    startPage: Int,
    totalPages: Int,
    targetMonths: Int,
    startWeekday: Int,
    breakWeekdays: Set<Int>,
    breakMode: TahfeezBreakMode,
  ): List<TahfeezDayEntry> {
    val pagesToMemorize = (totalPages - startPage + 1).coerceAtLeast(1)
    val calendarBudget = (targetMonths * DAYS_PER_MONTH).coerceAtLeast(1)

    // Count how many memorization slots fall inside the requested month budget
    var availableMemSlots = 0
    for (offset in 0 until calendarBudget) {
      val weekday = weekdayAtOffset(startWeekday, offset)
      if (weekday !in breakWeekdays) {
        availableMemSlots++
      }
    }
    val effectiveMemDays = availableMemSlots.coerceIn(1, pagesToMemorize)
    val basePages = pagesToMemorize / effectiveMemDays
    val remainder = pagesToMemorize % effectiveMemDays

    val entries = ArrayList<TahfeezDayEntry>(effectiveMemDays + (effectiveMemDays / 5) + 4)
    var nextPage = startPage
    var memDayCounter = 0
    var dayOffset = 0

    while (nextPage <= totalPages) {
      val weekday = weekdayAtOffset(startWeekday, dayOffset)
      val dayNumber = dayOffset + 1
      if (weekday in breakWeekdays) {
        // Avoid leading break day before any memorization has started unless start day itself is break day?
        // Only emit break day once memorization has started (or keep weekly cadence cleanly if not day 1)
        val hasStarted = nextPage > startPage
        if (hasStarted) {
          entries.add(
            TahfeezDayEntry(
              dayIndex = dayNumber,
              weekdayCalendar = weekday,
              isBreakDay = true,
              breakMode = breakMode,
              startPage = 0,
              endPage = 0,
              pageCount = 0,
              reviewFromPage = startPage,
              reviewToPage = nextPage - 1,
            ),
          )
          dayOffset++
          continue
        }
      }

      val todayPages = basePages + if (memDayCounter < remainder) 1 else 0
      val safeCount = todayPages.coerceAtLeast(1)
      val endPage = (nextPage + safeCount - 1).coerceAtMost(totalPages)
      val actualCount = (endPage - nextPage + 1).coerceAtLeast(1)
      entries.add(
        TahfeezDayEntry(
          dayIndex = dayNumber,
          weekdayCalendar = weekday,
          isBreakDay = false,
          breakMode = null,
          startPage = nextPage,
          endPage = endPage,
          pageCount = actualCount,
        ),
      )
      nextPage = endPage + 1
      memDayCounter++
      dayOffset++
    }

    // Re-number sequentially 1..N so skipped initial break days don't create gaps
    return entries.mapIndexed { idx, entry -> entry.copy(dayIndex = idx + 1) }
  }

  private fun buildByDailyPagesSchedule(
    startPage: Int,
    totalPages: Int,
    dailyPages: Int,
    startWeekday: Int,
    breakWeekdays: Set<Int>,
    breakMode: TahfeezBreakMode,
  ): List<TahfeezDayEntry> {
    val safeDaily = dailyPages.coerceAtLeast(1)
    val estCount = ((totalPages - startPage + 1) / safeDaily) + 32
    val entries = ArrayList<TahfeezDayEntry>(estCount.coerceAtMost(1500))
    var nextPage = startPage
    var dayOffset = 0

    while (nextPage <= totalPages) {
      val weekday = weekdayAtOffset(startWeekday, dayOffset)
      val hasStarted = nextPage > startPage
      if (weekday in breakWeekdays && hasStarted) {
        entries.add(
          TahfeezDayEntry(
            dayIndex = entries.size + 1,
            weekdayCalendar = weekday,
            isBreakDay = true,
            breakMode = breakMode,
            startPage = 0,
            endPage = 0,
            pageCount = 0,
            reviewFromPage = startPage,
            reviewToPage = nextPage - 1,
          ),
        )
        dayOffset++
        continue
      }

      val endPage = (nextPage + safeDaily - 1).coerceAtMost(totalPages)
      val actualCount = (endPage - nextPage + 1).coerceAtLeast(1)
      entries.add(
        TahfeezDayEntry(
          dayIndex = entries.size + 1,
          weekdayCalendar = weekday,
          isBreakDay = false,
          breakMode = null,
          startPage = nextPage,
          endPage = endPage,
          pageCount = actualCount,
        ),
      )
      nextPage = endPage + 1
      dayOffset++
    }
    return entries
  }

  private fun weekdayAtOffset(startWeekday: Int, offset: Int): Int {
    // Calendar.SUNDAY == 1 .. Calendar.SATURDAY == 7
    return ((startWeekday - 1 + offset) % 7) + 1
  }

  fun findSurahNameForPage(
    surahs: List<SurahSummary>,
    pageNumber: Int,
    totalMushafPages: Int = QuranJuzData.DEFAULT_TOTAL_PAGES,
  ): String? {
    if (surahs.isEmpty() || pageNumber <= 0) return null
    val mappedPage = if (totalMushafPages == QuranJuzData.DEFAULT_TOTAL_PAGES) {
      pageNumber
    } else {
      val ratio = (pageNumber - 1).toDouble() / (totalMushafPages - 1).coerceAtLeast(1).toDouble()
      (ratio * 603.0).roundToInt() + 1
    }.coerceIn(1, QuranJuzData.DEFAULT_TOTAL_PAGES)

    return surahs.firstOrNull { s ->
      s.startPage > 0 && mappedPage in s.startPage..s.endPage
    }?.nameAr ?: surahs.lastOrNull { s ->
      s.startPage in 1..mappedPage
    }?.nameAr
  }

  fun formatDailyPagesSummary(summary: TahfeezPlanSummary): String {
    val pagePart = if (summary.minDailyPages == summary.maxDailyPages) {
      formatArabicPageCount(summary.minDailyPages)
    } else {
      "من ${toArabicIndicDigits(summary.minDailyPages)} إلى ${toArabicIndicDigits(summary.maxDailyPages)} صفحات"
    }
    return "$pagePart يوميًا"
  }

  fun formatApproxJuzAndRub(summary: TahfeezPlanSummary): String {
    val juz = summary.approximateJuzPerDay
    val rub = summary.approximateRubPerDay
    val rubText = if (rub < 1.0) {
      val tenth = ((rub * 10.0).roundToInt() / 10.0)
      String.format(Locale.US, "%.1f ربع حزب", tenth)
    } else {
      val roundedRub = ((rub * 2.0).roundToInt() / 2.0)
      val formatted = if (roundedRub % 1.0 == 0.0) {
        toArabicIndicDigits(roundedRub.toInt())
      } else {
        String.format(Locale.US, "%.1f", roundedRub)
      }
      "$formatted ربع"
    }
    val juzFormatted = if (juz >= 1.0) {
      String.format(Locale.US, "نحو %.1f جزء (%s)", juz, rubText)
    } else {
      val fractionPct = (juz * 100.0).roundToInt()
      "نحو $rubText (≈ $fractionPct٪ من الجزء)"
    }
    return juzFormatted
  }

  fun formatEstimatedMonths(months: Double): String {
    if (months < 1.0) {
      val days = (months * DAYS_PER_MONTH).roundToInt().coerceAtLeast(1)
      return "أقل من شهر ($days يوم)"
    }
    val whole = months.toInt()
    val remDays = ((months - whole) * DAYS_PER_MONTH).roundToInt()
    val monthLabel = when {
      whole == 1 -> "شهر واحد"
      whole == 2 -> "شهران"
      whole in 3..10 -> "${toArabicIndicDigits(whole)} أشهر"
      else -> "${toArabicIndicDigits(whole)} شهرًا"
    }
    return if (remDays >= 2) {
      "$monthLabel و${toArabicIndicDigits(remDays)} يومًا"
    } else {
      monthLabel
    }
  }

  fun formatArabicPageCount(count: Int): String = when (count) {
    1 -> "صفحة واحدة"
    2 -> "صفحتان"
    in 3..10 -> "${toArabicIndicDigits(count)} صفحات"
    else -> "${toArabicIndicDigits(count)} صفحة"
  }

  fun computeCompletedPages(
    summary: TahfeezPlanSummary,
    completedDayIndices: Set<Int>,
  ): Int {
    return summary.days
      .asSequence()
      .filter { !it.isBreakDay && it.dayIndex in completedDayIndices }
      .sumOf { it.pageCount }
      .coerceAtMost(summary.pagesToMemorize)
  }

  fun computeHighestMemorizedEndPage(
    summary: TahfeezPlanSummary,
    completedDayIndices: Set<Int>,
  ): Int {
    return summary.days
      .asSequence()
      .filter { !it.isBreakDay && it.dayIndex in completedDayIndices }
      .maxOfOrNull { it.endPage }
      ?: 0
  }

  fun encodePersistedState(state: TahfeezPersistedState): String {
    val cfg = state.config
    val sanitizedBreaks = sanitizeBreakWeekdays(cfg.breakWeekdays).sorted()
    val sanitizedCompleted = state.completedDayIndices
      .asSequence()
      .filter { it >= 1 }
      .sorted()
      .take(MAX_COMPLETED_ENTRIES)
      .toList()
    val safeTotal = cfg.totalMushafPages.coerceIn(
      QuranJuzData.MIN_TOTAL_PAGES,
      QuranJuzData.MAX_TOTAL_PAGES,
    )
    return buildString {
      append('{')
      append("\"hasSavedPlan\":").append(state.hasSavedPlan).append(',')
      append("\"lastMemorizedPage\":").append(state.lastMemorizedPage.coerceIn(0, QuranJuzData.MAX_TOTAL_PAGES)).append(',')
      append("\"mode\":\"").append(cfg.mode.id).append("\",")
      append("\"targetMonths\":").append(cfg.targetMonths.coerceIn(1, MAX_MONTHS)).append(',')
      append("\"dailyPagesTarget\":").append(cfg.dailyPagesTarget.coerceIn(1, QuranJuzData.MAX_TOTAL_PAGES)).append(',')
      append("\"totalMushafPages\":").append(safeTotal).append(',')
      append("\"startType\":\"").append(cfg.startType.id).append("\",")
      append("\"startJuz\":").append(cfg.startJuz.coerceIn(1, 30)).append(',')
      append("\"startPageOverride\":").append(cfg.startPageOverride.coerceIn(1, QuranJuzData.MAX_TOTAL_PAGES)).append(',')
      append("\"breakMode\":\"").append(cfg.breakMode.id).append("\",")
      append("\"startWeekday\":").append(cfg.startWeekday).append(',')
      append("\"createdAtMillis\":").append(cfg.createdAtMillis.coerceAtLeast(0L)).append(',')
      append("\"breakWeekdays\":[").append(sanitizedBreaks.joinToString(",")).append("],")
      append("\"completedDayIndices\":[").append(sanitizedCompleted.joinToString(",")).append(']')
      append('}')
    }
  }

  fun decodePersistedState(rawJson: String?): TahfeezPersistedState {
    if (rawJson.isNullOrBlank()) return TahfeezPersistedState()
    return try {
      val trimmed = rawJson.trim()
      if (!trimmed.startsWith('{') || !trimmed.endsWith('}')) return TahfeezPersistedState()

      fun extractBoolean(key: String, default: Boolean): Boolean {
        val m = Regex("\"$key\"\\s*:\\s*(true|false)").find(trimmed) ?: return default
        return m.groupValues[1] == "true"
      }

      fun extractLong(key: String, default: Long): Long {
        val m = Regex("\"$key\"\\s*:\\s*(-?\\d+)").find(trimmed) ?: return default
        return m.groupValues[1].toLongOrNull() ?: default
      }

      fun extractInt(key: String, default: Int): Int {
        val m = Regex("\"$key\"\\s*:\\s*(-?\\d+)").find(trimmed) ?: return default
        return m.groupValues[1].toIntOrNull() ?: default
      }

      fun extractString(key: String, default: String): String {
        val m = Regex("\"$key\"\\s*:\\s*\"([^\"]*)\"").find(trimmed) ?: return default
        return m.groupValues[1]
      }

      fun extractIntArray(key: String, maxCount: Int): List<Int> {
        val m = Regex("\"$key\"\\s*:\\s*\\[([^\\]]*)\\]").find(trimmed) ?: return emptyList()
        val inner = m.groupValues[1].trim()
        if (inner.isEmpty()) return emptyList()
        return inner.split(',')
          .asSequence()
          .take(maxCount)
          .mapNotNull { it.trim().toIntOrNull() }
          .toList()
      }

      val totalPages = extractInt("totalMushafPages", QuranJuzData.DEFAULT_TOTAL_PAGES)
        .coerceIn(QuranJuzData.MIN_TOTAL_PAGES, QuranJuzData.MAX_TOTAL_PAGES)
      val breakSet = extractIntArray("breakWeekdays", 7)
        .filter { it in Calendar.SUNDAY..Calendar.SATURDAY }
        .toSet()
      val completedSet = extractIntArray("completedDayIndices", MAX_COMPLETED_ENTRIES)
        .filter { it >= 1 }
        .toSet()
      val startWd = extractInt("startWeekday", Calendar.SATURDAY)
        .takeIf { it in Calendar.SUNDAY..Calendar.SATURDAY }
        ?: Calendar.SATURDAY
      val config = TahfeezPlanConfig(
        mode = TahfeezPlanMode.fromId(extractString("mode", "")),
        targetMonths = extractInt("targetMonths", 6).coerceIn(1, MAX_MONTHS),
        dailyPagesTarget = extractInt("dailyPagesTarget", 2).coerceIn(1, totalPages),
        totalMushafPages = totalPages,
        startType = TahfeezStartType.fromId(extractString("startType", "")),
        startJuz = extractInt("startJuz", 1).coerceIn(1, 30),
        startPageOverride = extractInt("startPageOverride", 1).coerceIn(1, totalPages),
        breakWeekdays = sanitizeBreakWeekdays(breakSet),
        breakMode = TahfeezBreakMode.fromId(extractString("breakMode", "")),
        startWeekday = startWd,
        createdAtMillis = extractLong("createdAtMillis", 0L).coerceAtLeast(0L),
      )
      TahfeezPersistedState(
        hasSavedPlan = extractBoolean("hasSavedPlan", false),
        config = config,
        completedDayIndices = completedSet,
        lastMemorizedPage = extractInt("lastMemorizedPage", 0).coerceIn(0, totalPages),
      )
    } catch (_: Exception) {
      TahfeezPersistedState()
    }
  }
}
