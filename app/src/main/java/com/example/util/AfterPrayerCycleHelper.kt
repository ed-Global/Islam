package com.example.util

import androidx.compose.runtime.Immutable
import com.example.model.AfterPrayerCycleProgress
import com.example.model.DailyAdhkarProgress
import com.example.model.DhikrItem
import com.example.model.PrayerId
import com.example.model.PrayerSettings
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

const val AFTER_PRAYER_CATEGORY_ID = "after_prayer"

private val AFTER_PRAYER_SURAH_IDS = setOf("p_10", "p_11", "p_12")

@Immutable
data class AfterPrayerCycle(
  val cycleKey: String,
  val cycleDateKey: String,
  val prayerId: PrayerId,
  val isFriday: Boolean,
) {
  val displayPrayerNameAr: String
    get() = if (prayerId == PrayerId.DHUHR && isFriday) "الجمعة" else prayerId.labelAr

  val headerTitle: String
    get() = "أذكار بعد صلاة $displayPrayerNameAr"
}

object AfterPrayerCycleHelper {

  fun buildCycleKey(cycleDateKey: String, prayerId: PrayerId): String =
    "$cycleDateKey:${prayerId.id}"

  fun isFridayDateKey(dateKey: String, timeZone: TimeZone): Boolean {
    return try {
      val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
        this.timeZone = timeZone
        isLenient = false
      }
      val parsed = sdf.parse(dateKey) ?: return false
      val cal = Calendar.getInstance(timeZone).apply {
        time = parsed
        set(Calendar.HOUR_OF_DAY, 12)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
      }
      cal.get(Calendar.DAY_OF_WEEK) == Calendar.FRIDAY
    } catch (_: Exception) {
      false
    }
  }

  fun resolveCurrentCycle(
    prayerSettings: PrayerSettings,
    nowMillis: Long = System.currentTimeMillis(),
    timeZone: TimeZone = prayerSettings.resolvedTimeZone(),
  ): AfterPrayerCycle {
    val todaySchedule = AdhanCalculator.calculateSchedule(
      settings = prayerSettings,
      nowMillis = nowMillis,
      timeZone = timeZone,
    )
    val obligatoryEntries = todaySchedule.entries.filter { it.prayerId != PrayerId.SUNRISE }
    val enteredToday = obligatoryEntries.lastOrNull { it.timeMillis <= nowMillis }

    if (enteredToday != null) {
      val isFriday = isFridayDateKey(todaySchedule.dateKey, timeZone)
      return AfterPrayerCycle(
        cycleKey = buildCycleKey(todaySchedule.dateKey, enteredToday.prayerId),
        cycleDateKey = todaySchedule.dateKey,
        prayerId = enteredToday.prayerId,
        isFriday = isFriday,
      )
    }

    // After midnight and before today's Fajr: active cycle stays yesterday's Isha with yesterday's dateKey
    val yesterdayNoon = Calendar.getInstance(timeZone).apply {
      timeInMillis = nowMillis
      set(Calendar.HOUR_OF_DAY, 12)
      set(Calendar.MINUTE, 0)
      set(Calendar.SECOND, 0)
      set(Calendar.MILLISECOND, 0)
      add(Calendar.DAY_OF_MONTH, -1)
    }
    val yesterdaySchedule = AdhanCalculator.calculateSchedule(
      settings = prayerSettings,
      nowMillis = yesterdayNoon.timeInMillis,
      timeZone = timeZone,
    )
    val isFriday = isFridayDateKey(yesterdaySchedule.dateKey, timeZone)
    return AfterPrayerCycle(
      cycleKey = buildCycleKey(yesterdaySchedule.dateKey, PrayerId.ISHA),
      cycleDateKey = yesterdaySchedule.dateKey,
      prayerId = PrayerId.ISHA,
      isFriday = isFriday,
    )
  }

  fun parseCycleKey(
    cycleKey: String?,
    timeZone: TimeZone,
  ): AfterPrayerCycle? {
    if (cycleKey.isNullOrBlank()) return null
    val sep = cycleKey.indexOf(':')
    if (sep <= 0 || sep >= cycleKey.lastIndex) return null
    val dateKey = cycleKey.substring(0, sep)
    val prayerRaw = cycleKey.substring(sep + 1)
    val prayerId = PrayerId.entries.firstOrNull {
      it != PrayerId.SUNRISE && it.id == prayerRaw
    } ?: return null
    if (!Regex("\\d{4}-\\d{2}-\\d{2}").matches(dateKey)) return null
    val isFriday = isFridayDateKey(dateKey, timeZone)
    return AfterPrayerCycle(
      cycleKey = buildCycleKey(dateKey, prayerId),
      cycleDateKey = dateKey,
      prayerId = prayerId,
      isFriday = isFriday,
    )
  }

  fun effectiveItemCount(
    categoryId: String,
    item: DhikrItem,
    prayerId: PrayerId?,
  ): Int {
    if (categoryId != AFTER_PRAYER_CATEGORY_ID || prayerId == null) {
      return item.count
    }
    if (item.id in AFTER_PRAYER_SURAH_IDS) {
      return when (prayerId) {
        PrayerId.FAJR, PrayerId.MAGHRIB -> 3
        PrayerId.DHUHR, PrayerId.ASR, PrayerId.ISHA -> 1
        PrayerId.SUNRISE -> item.count
      }
    }
    return item.count
  }

  fun remainingForItem(
    categoryId: String,
    item: DhikrItem,
    dailyProgress: DailyAdhkarProgress,
    afterPrayerProgress: AfterPrayerCycleProgress,
    afterPrayerCycle: AfterPrayerCycle,
  ): Int {
    val effCount = effectiveItemCount(categoryId, item, afterPrayerCycle.prayerId)
    if (categoryId == AFTER_PRAYER_CATEGORY_ID) {
      val cycleMap = afterPrayerProgress.cyclesByKey[afterPrayerCycle.cycleKey].orEmpty()
      return cycleMap[item.id]?.coerceIn(0, effCount) ?: effCount
    }
    return dailyProgress.remainingByItem[item.id]?.coerceIn(0, effCount) ?: effCount
  }

  fun completedCountForCategory(
    categoryId: String,
    items: List<DhikrItem>,
    dailyProgress: DailyAdhkarProgress,
    afterPrayerProgress: AfterPrayerCycleProgress,
    afterPrayerCycle: AfterPrayerCycle,
  ): Int {
    return items.count { item ->
      remainingForItem(
        categoryId = categoryId,
        item = item,
        dailyProgress = dailyProgress,
        afterPrayerProgress = afterPrayerProgress,
        afterPrayerCycle = afterPrayerCycle,
      ) <= 0
    }
  }

  /**
   * Determines whether an after-prayer cycle entry should survive "reset today's adhkar".
   * Clears both the calendar-day key and the active Fajr-day key so resetting between
   * 00:00 and Fajr removes all obligatory prayer cycles from the active Fajr day.
   */
  fun shouldKeepCycleOnDailyReset(
    cycleKey: String,
    activeCycleKey: String?,
    todayDateKey: String,
    activeCycleDateKey: String? = null,
  ): Boolean {
    if (activeCycleKey != null && cycleKey == activeCycleKey) return false
    if (todayDateKey.isNotBlank() && cycleKey.startsWith("$todayDateKey:")) return false
    if (!activeCycleDateKey.isNullOrBlank() && cycleKey.startsWith("$activeCycleDateKey:")) return false
    return true
  }
}
