package com.example.model

import androidx.compose.runtime.Immutable
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

enum class DailyTaskKind {
  PRAYER,
  ADHKAR,
  DAILY_WIRD,
}

@Immutable
data class DailyTaskDefinition(
  val id: String,
  val titleAr: String,
  val kind: DailyTaskKind,
  val isOptional: Boolean = false,
  val prayerId: PrayerId? = null,
  val adhkarCategoryId: String? = null,
)

@Immutable
data class DailyTaskUiItem(
  val id: String,
  val titleAr: String,
  val kind: DailyTaskKind,
  val isCompleted: Boolean,
  val isCompletedAutomatically: Boolean,
  val isEnabled: Boolean,
  val subtitleAr: String? = null,
  val prayerId: PrayerId? = null,
  val adhkarCategoryId: String? = null,
  val isPrayerTimeEntered: Boolean = false,
  val targetPage: Int? = null,
)

@Immutable
data class DailyTasksPersistedState(
  val dayKey: String = "",
  val manualCompletedIds: Set<String> = emptySet(),
  val enabledOptionalIds: Set<String> = emptySet(),
  val dailyWirdPages: Int = 2,
)

@Immutable
data class DailyTasksStreakState(
  val completedDayKeys: Set<String> = emptySet(),
)

@Immutable
data class DailyTaskStreakDayItem(
  val dayKey: String,
  val shortLabelAr: String,
  val isCompleted: Boolean,
  val isToday: Boolean,
)

@Immutable
data class DailyTasksSummary(
  val dayKey: String,
  val items: List<DailyTaskUiItem>,
  val completedCount: Int,
  val totalCount: Int,
  val enabledOptionalIds: Set<String>,
  val dailyWirdPages: Int,
  val hasUncheckedEnteredPrayer: Boolean = false,
  val isKhatmahWirdActive: Boolean = false,
  val khatmahWirdFirstUnreadPage: Int? = null,
) {
  val progressFraction: Float
    get() = if (totalCount > 0) (completedCount.toFloat() / totalCount.toFloat()).coerceIn(0f, 1f) else 0f

  val isAllCompleted: Boolean
    get() = totalCount > 0 && completedCount >= totalCount
}

object DailyTasksLogic {
  const val TASK_FAJR = "prayer_fajr"
  const val TASK_DHUHR = "prayer_dhuhr"
  const val TASK_ASR = "prayer_asr"
  const val TASK_MAGHRIB = "prayer_maghrib"
  const val TASK_ISHA = "prayer_isha"
  const val TASK_ADHKAR_MORNING = "adhkar_morning"
  const val TASK_ADHKAR_EVENING = "adhkar_evening"
  const val TASK_ADHKAR_SLEEP = "adhkar_sleep"
  const val TASK_ADHKAR_AFTER_PRAYER = "adhkar_after_prayer"
  const val TASK_DAILY_WIRD = "daily_wird"

  const val MIN_WIRD_PAGES = 1
  const val MAX_WIRD_PAGES = 60

  val defaultTasks: List<DailyTaskDefinition> = listOf(
    DailyTaskDefinition(TASK_FAJR, "صلاة الفجر", DailyTaskKind.PRAYER, prayerId = PrayerId.FAJR),
    DailyTaskDefinition(TASK_DHUHR, "صلاة الظهر", DailyTaskKind.PRAYER, prayerId = PrayerId.DHUHR),
    DailyTaskDefinition(TASK_ASR, "صلاة العصر", DailyTaskKind.PRAYER, prayerId = PrayerId.ASR),
    DailyTaskDefinition(TASK_MAGHRIB, "صلاة المغرب", DailyTaskKind.PRAYER, prayerId = PrayerId.MAGHRIB),
    DailyTaskDefinition(TASK_ISHA, "صلاة العشاء", DailyTaskKind.PRAYER, prayerId = PrayerId.ISHA),
    DailyTaskDefinition(TASK_ADHKAR_MORNING, "أذكار الصباح", DailyTaskKind.ADHKAR, adhkarCategoryId = "morning"),
    DailyTaskDefinition(TASK_ADHKAR_EVENING, "أذكار المساء", DailyTaskKind.ADHKAR, adhkarCategoryId = "evening"),
  )

  val optionalTasks: List<DailyTaskDefinition> = listOf(
    DailyTaskDefinition(
      id = TASK_ADHKAR_SLEEP,
      titleAr = "أذكار النوم",
      kind = DailyTaskKind.ADHKAR,
      isOptional = true,
      adhkarCategoryId = "sleep",
    ),
    DailyTaskDefinition(
      id = TASK_ADHKAR_AFTER_PRAYER,
      titleAr = "أذكار بعد الصلاة",
      kind = DailyTaskKind.ADHKAR,
      isOptional = true,
      adhkarCategoryId = "after_prayer",
    ),
    DailyTaskDefinition(
      id = TASK_DAILY_WIRD,
      titleAr = "الورد اليومي",
      kind = DailyTaskKind.DAILY_WIRD,
      isOptional = true,
    ),
  )

  private val allOptionalIds: Set<String> = optionalTasks.mapTo(mutableSetOf()) { it.id }

  /**
   * Computes the task day key anchored to Fajr:
   * - Before today's Fajr adhan (e.g. 00:30 AM checking Isha): returns previous calendar day's key.
   * - At or after today's Fajr adhan: returns today's calendar day key.
   */
  fun resolveFajrDayKey(
    nowMillis: Long,
    todayFajrMillis: Long,
    timeZone: TimeZone = TimeZone.getDefault(),
  ): String {
    val cal = Calendar.getInstance(timeZone).apply {
      timeInMillis = nowMillis
      if (todayFajrMillis > 0L && nowMillis < todayFajrMillis) {
        add(Calendar.DAY_OF_MONTH, -1)
      }
    }
    return String.format(
      Locale.US,
      "%04d-%02d-%02d",
      cal.get(Calendar.YEAR),
      cal.get(Calendar.MONTH) + 1,
      cal.get(Calendar.DAY_OF_MONTH),
    )
  }

  /**
   * Returns whether a prayer task checkbox should be interactive.
   * Before today's Fajr (in the previous Fajr-day window), all 5 prayers of that day already occurred
   * and are unlocked so the user can still check off Isha (or missed prayers) after midnight.
   * On the active Fajr day, a prayer unlocks once its adhan time is reached.
   */
  fun isPrayerTaskEnabled(
    prayerTimeMillis: Long,
    todayFajrMillis: Long,
    nowMillis: Long,
  ): Boolean {
    if (todayFajrMillis > 0L && nowMillis < todayFajrMillis) {
      return true
    }
    return prayerTimeMillis <= 0L || nowMillis >= prayerTimeMillis
  }

  fun sanitizeOptionalIds(rawIds: Set<String>): Set<String> =
    rawIds.filterTo(mutableSetOf()) { it in allOptionalIds }

  fun clampWirdPages(pages: Int): Int = pages.coerceIn(MIN_WIRD_PAGES, MAX_WIRD_PAGES)

  /**
   * Computes consecutive completed Fajr-days streak ending at [activeDayKey]
   * (or ending yesterday if today is not yet completed so the streak does not flicker to 0 mid-day).
   */
  fun computeStreakCount(
    completedDayKeys: Set<String>,
    activeDayKey: String,
    timeZone: TimeZone = TimeZone.getDefault(),
  ): Int {
    if (completedDayKeys.isEmpty()) return 0
    val startKey = if (activeDayKey in completedDayKeys) {
      activeDayKey
    } else {
      shiftDayKey(activeDayKey, -1, timeZone) ?: return 0
    }
    var count = 0
    var cursor: String? = startKey
    while (cursor != null && cursor in completedDayKeys && count < 3650) {
      count++
      cursor = shiftDayKey(cursor, -1, timeZone)
    }
    return count
  }

  fun buildLast7DaysStrip(
    completedDayKeys: Set<String>,
    activeDayKey: String,
    timeZone: TimeZone = TimeZone.getDefault(),
  ): List<DailyTaskStreakDayItem> {
    val result = ArrayList<DailyTaskStreakDayItem>(7)
    for (offset in -6..0) {
      val key = shiftDayKey(activeDayKey, offset, timeZone) ?: continue
      result.add(
        DailyTaskStreakDayItem(
          dayKey = key,
          shortLabelAr = dayShortLabelAr(key, timeZone),
          isCompleted = key in completedDayKeys,
          isToday = offset == 0,
        ),
      )
    }
    return result
  }

  fun shiftDayKey(
    dayKey: String,
    deltaDays: Int,
    timeZone: TimeZone = TimeZone.getDefault(),
  ): String? {
    val parts = dayKey.trim().split('-')
    if (parts.size != 3) return null
    val y = parts[0].toIntOrNull() ?: return null
    val m = parts[1].toIntOrNull() ?: return null
    val d = parts[2].toIntOrNull() ?: return null
    val cal = Calendar.getInstance(timeZone).apply {
      clear()
      set(Calendar.YEAR, y)
      set(Calendar.MONTH, m - 1)
      set(Calendar.DAY_OF_MONTH, d)
      set(Calendar.HOUR_OF_DAY, 12)
      add(Calendar.DAY_OF_MONTH, deltaDays)
    }
    return String.format(
      Locale.US,
      "%04d-%02d-%02d",
      cal.get(Calendar.YEAR),
      cal.get(Calendar.MONTH) + 1,
      cal.get(Calendar.DAY_OF_MONTH),
    )
  }

  private fun dayShortLabelAr(dayKey: String, timeZone: TimeZone): String {
    val parts = dayKey.trim().split('-')
    if (parts.size != 3) return ""
    val y = parts[0].toIntOrNull() ?: return ""
    val m = parts[1].toIntOrNull() ?: return ""
    val d = parts[2].toIntOrNull() ?: return ""
    val cal = Calendar.getInstance(timeZone).apply {
      clear()
      set(Calendar.YEAR, y)
      set(Calendar.MONTH, m - 1)
      set(Calendar.DAY_OF_MONTH, d)
      set(Calendar.HOUR_OF_DAY, 12)
    }
    return when (cal.get(Calendar.DAY_OF_WEEK)) {
      Calendar.SATURDAY -> "س"
      Calendar.SUNDAY -> "ح"
      Calendar.MONDAY -> "ن"
      Calendar.TUESDAY -> "ث"
      Calendar.WEDNESDAY -> "ر"
      Calendar.THURSDAY -> "خ"
      Calendar.FRIDAY -> "ج"
      else -> ""
    }
  }

  fun buildSummary(
    persisted: DailyTasksPersistedState,
    prayerSchedule: PrayerSchedule,
    nowMillis: Long,
    completedAdhkarCategoryIds: Set<String>,
    timeZone: TimeZone = TimeZone.getDefault(),
    tahfeezDailyPages: Int? = null,
    isTahfeezTodayDone: Boolean = false,
    useKhatmahSource: Boolean = false,
    khatmahSummary: KhatmahTodaySummary? = null,
    khatmahRangeLabelAr: String? = null,
  ): DailyTasksSummary {
    val todayFajrMillis = prayerSchedule.entries
      .firstOrNull { it.prayerId == PrayerId.FAJR }
      ?.timeMillis
      ?: 0L

    val activeDayKey = resolveFajrDayKey(
      nowMillis = nowMillis,
      todayFajrMillis = todayFajrMillis,
      timeZone = timeZone,
    )

    val effectiveManualCompleted = if (persisted.dayKey == activeDayKey) {
      persisted.manualCompletedIds
    } else {
      emptySet()
    }

    val enabledOptional = sanitizeOptionalIds(persisted.enabledOptionalIds)
    val effectiveWirdPages = when {
      useKhatmahSource && khatmahSummary?.isActive == true -> khatmahSummary.targetPagesToday
      tahfeezDailyPages != null && tahfeezDailyPages > 0 -> clampWirdPages(tahfeezDailyPages)
      else -> clampWirdPages(persisted.dailyWirdPages)
    }

    val showWirdTask = if (useKhatmahSource) {
      khatmahSummary?.isActive == true
    } else {
      TASK_DAILY_WIRD in enabledOptional
    }

    val optionalVisible = optionalTasks.filter { def ->
      if (def.id == TASK_DAILY_WIRD) showWirdTask else def.id in enabledOptional
    }
    val visibleDefs = defaultTasks + optionalVisible

    val items = visibleDefs.map { def ->
      when (def.kind) {
        DailyTaskKind.PRAYER -> {
          val entry = prayerSchedule.entries.firstOrNull { it.prayerId == def.prayerId }
          val isEnabled = isPrayerTaskEnabled(
            prayerTimeMillis = entry?.timeMillis ?: 0L,
            todayFajrMillis = todayFajrMillis,
            nowMillis = nowMillis,
          )
          val checked = def.id in effectiveManualCompleted
          val sub = when {
            !isEnabled && entry != null -> "يبدأ وقتها ${entry.formattedTime}"
            entry != null -> entry.formattedTime
            else -> null
          }
          DailyTaskUiItem(
            id = def.id,
            titleAr = def.titleAr,
            kind = def.kind,
            isCompleted = checked,
            isCompletedAutomatically = false,
            isEnabled = isEnabled,
            subtitleAr = sub,
            prayerId = def.prayerId,
            isPrayerTimeEntered = isEnabled && entry != null,
          )
        }
        DailyTaskKind.ADHKAR -> {
          val catId = def.adhkarCategoryId.orEmpty()
          val autoDone = catId in completedAdhkarCategoryIds
          val manualDone = def.id in effectiveManualCompleted
          DailyTaskUiItem(
            id = def.id,
            titleAr = def.titleAr,
            kind = def.kind,
            isCompleted = autoDone || manualDone,
            isCompletedAutomatically = autoDone,
            isEnabled = true,
            subtitleAr = if (autoDone) "مكتمل من الأذكار" else "اضغط للاطلاع",
            adhkarCategoryId = catId,
          )
        }
        DailyTaskKind.DAILY_WIRD -> {
          if (useKhatmahSource && khatmahSummary != null) {
            val title = "الورد اليومي (${toArabicIndicDigits(khatmahSummary.targetPagesToday)} صفحة)"
            val subtitle = khatmahRangeLabelAr?.takeIf { it.isNotBlank() }
              ?: "اضغط لفتح المصحف من ص ${toArabicIndicDigits(khatmahSummary.firstUnreadPage)}"
            DailyTaskUiItem(
              id = def.id,
              titleAr = title,
              kind = def.kind,
              isCompleted = khatmahSummary.isTodayCompleted,
              isCompletedAutomatically = false,
              isEnabled = true,
              subtitleAr = subtitle,
              targetPage = khatmahSummary.firstUnreadPage,
            )
          } else {
            val autoDone = isTahfeezTodayDone
            val manualDone = def.id in effectiveManualCompleted
            val title = "الورد اليومي (${toArabicIndicDigits(effectiveWirdPages)} صفحة)"
            DailyTaskUiItem(
              id = def.id,
              titleAr = title,
              kind = def.kind,
              isCompleted = autoDone || manualDone,
              isCompletedAutomatically = autoDone,
              isEnabled = true,
              subtitleAr = if (autoDone) "مكتمل" else "اضغط لفتح المصحف",
            )
          }
        }
      }
    }

    val doneCount = items.count { it.isCompleted }
    val hasAlert = items.any { it.kind == DailyTaskKind.PRAYER && it.isPrayerTimeEntered && !it.isCompleted }
    return DailyTasksSummary(
      dayKey = activeDayKey,
      items = items,
      completedCount = doneCount,
      totalCount = items.size,
      enabledOptionalIds = enabledOptional,
      dailyWirdPages = effectiveWirdPages,
      hasUncheckedEnteredPrayer = hasAlert,
      isKhatmahWirdActive = useKhatmahSource && khatmahSummary?.isActive == true,
      khatmahWirdFirstUnreadPage = khatmahSummary?.firstUnreadPage,
    )
  }
}
