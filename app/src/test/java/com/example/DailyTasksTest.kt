package com.example

import com.example.model.DailyTasksLogic
import com.example.model.DailyTasksPersistedState
import com.example.model.PrayerId
import com.example.model.PrayerSchedule
import com.example.model.PrayerTimeEntry
import java.util.Calendar
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DailyTasksTest {

  private val utc = TimeZone.getTimeZone("UTC")

  private fun epoch(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long {
    return Calendar.getInstance(utc).apply {
      clear()
      set(year, month - 1, day, hour, minute, 0)
    }.timeInMillis
  }

  private fun sampleSchedule(year: Int, month: Int, day: Int): PrayerSchedule {
    val entries = listOf(
      PrayerTimeEntry(PrayerId.FAJR, epoch(year, month, day, 5, 0), "05:00"),
      PrayerTimeEntry(PrayerId.SUNRISE, epoch(year, month, day, 6, 30), "06:30"),
      PrayerTimeEntry(PrayerId.DHUHR, epoch(year, month, day, 12, 0), "12:00"),
      PrayerTimeEntry(PrayerId.ASR, epoch(year, month, day, 15, 30), "15:30"),
      PrayerTimeEntry(PrayerId.MAGHRIB, epoch(year, month, day, 18, 0), "18:00"),
      PrayerTimeEntry(PrayerId.ISHA, epoch(year, month, day, 19, 30), "19:30"),
    )
    return PrayerSchedule(
      dateKey = "%04d-%02d-%02d".format(year, month, day),
      entries = entries,
      tomorrowFajrMillis = epoch(year, month, day + 1, 5, 0),
      tomorrowFajrFormatted = "05:00",
    )
  }

  @Test
  fun dayBoundaryAnchoredToFajr_afterMidnightStillBelongsToPreviousDay() {
    val fajrToday = epoch(2026, 12, 19, 5, 0)
    val afterMidnight = epoch(2026, 12, 19, 1, 15)
    val atFajr = epoch(2026, 12, 19, 5, 0)
    val afternoon = epoch(2026, 12, 19, 14, 0)

    assertEquals("2026-12-18", DailyTasksLogic.resolveFajrDayKey(afterMidnight, fajrToday, utc))
    assertEquals("2026-12-19", DailyTasksLogic.resolveFajrDayKey(atFajr, fajrToday, utc))
    assertEquals("2026-12-19", DailyTasksLogic.resolveFajrDayKey(afternoon, fajrToday, utc))
  }

  @Test
  fun prayerCheckboxEnabledOnlyAfterAdhan_andAllUnlockedBeforeFajrForPreviousDay() {
    val schedule = sampleSchedule(2026, 12, 19)
    val beforeDhuhr = epoch(2026, 12, 19, 11, 0)
    val summaryMidMorning = DailyTasksLogic.buildSummary(
      persisted = DailyTasksPersistedState(dayKey = "2026-12-19"),
      prayerSchedule = schedule,
      nowMillis = beforeDhuhr,
      completedAdhkarCategoryIds = emptySet(),
      timeZone = utc,
    )
    assertTrue(summaryMidMorning.items.first { it.id == DailyTasksLogic.TASK_FAJR }.isEnabled)
    assertFalse(summaryMidMorning.items.first { it.id == DailyTasksLogic.TASK_DHUHR }.isEnabled)
    assertFalse(summaryMidMorning.items.first { it.id == DailyTasksLogic.TASK_ISHA }.isEnabled)

    // After midnight, before today's Fajr -> belongs to 2026-12-18 so Isha can still be checked
    val afterMidnight = epoch(2026, 12, 19, 0, 45)
    val summaryAfterMidnight = DailyTasksLogic.buildSummary(
      persisted = DailyTasksPersistedState(dayKey = "2026-12-18"),
      prayerSchedule = schedule,
      nowMillis = afterMidnight,
      completedAdhkarCategoryIds = emptySet(),
      timeZone = utc,
    )
    assertTrue(summaryAfterMidnight.items.first { it.id == DailyTasksLogic.TASK_ISHA }.isEnabled)
  }

  @Test
  fun adhkarTaskAutoCompletesFromExistingProgress() {
    val schedule = sampleSchedule(2026, 12, 19)
    val now = epoch(2026, 12, 19, 13, 0)
    val summary = DailyTasksLogic.buildSummary(
      persisted = DailyTasksPersistedState(
        dayKey = "2026-12-19",
        manualCompletedIds = setOf(DailyTasksLogic.TASK_FAJR),
      ),
      prayerSchedule = schedule,
      nowMillis = now,
      completedAdhkarCategoryIds = setOf("morning"),
      timeZone = utc,
    )
    val morning = summary.items.first { it.id == DailyTasksLogic.TASK_ADHKAR_MORNING }
    assertTrue(morning.isCompleted)
    assertTrue(morning.isCompletedAutomatically)
    assertEquals(2, summary.completedCount)
    assertEquals(7, summary.totalCount)
  }

  @Test
  fun dailyWirdAppearsAndCountsOnlyWhenEnabled() {
    val schedule = sampleSchedule(2026, 12, 19)
    val now = epoch(2026, 12, 19, 13, 0)

    val disabledSummary = DailyTasksLogic.buildSummary(
      persisted = DailyTasksPersistedState(dayKey = "2026-12-19"),
      prayerSchedule = schedule,
      nowMillis = now,
      completedAdhkarCategoryIds = emptySet(),
      timeZone = utc,
    )
    assertFalse(disabledSummary.items.any { it.id == DailyTasksLogic.TASK_DAILY_WIRD })
    assertEquals(7, disabledSummary.totalCount)

    val enabledSummary = DailyTasksLogic.buildSummary(
      persisted = DailyTasksPersistedState(
        dayKey = "2026-12-19",
        enabledOptionalIds = setOf(DailyTasksLogic.TASK_DAILY_WIRD),
        dailyWirdPages = 4,
      ),
      prayerSchedule = schedule,
      nowMillis = now,
      completedAdhkarCategoryIds = emptySet(),
      timeZone = utc,
    )
    val wird = enabledSummary.items.firstOrNull { it.id == DailyTasksLogic.TASK_DAILY_WIRD }
    assertTrue(wird != null)
    assertTrue(wird!!.titleAr.contains("٤"))
    assertEquals(8, enabledSummary.totalCount)
  }

  @Test
  fun tasksResetWhenNewFajrDayStarts() {
    val schedule = sampleSchedule(2026, 12, 19)
    val afterFajr = epoch(2026, 12, 19, 5, 10)
    val summary = DailyTasksLogic.buildSummary(
      persisted = DailyTasksPersistedState(
        dayKey = "2026-12-18",
        manualCompletedIds = setOf(DailyTasksLogic.TASK_FAJR, DailyTasksLogic.TASK_ISHA),
      ),
      prayerSchedule = schedule,
      nowMillis = afterFajr,
      completedAdhkarCategoryIds = emptySet(),
      timeZone = utc,
    )
    assertEquals("2026-12-19", summary.dayKey)
    assertEquals(0, summary.completedCount)
  }
}
