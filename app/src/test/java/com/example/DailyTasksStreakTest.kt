package com.example

import com.example.model.DailyTasksLogic
import com.example.model.DailyTasksPersistedState
import com.example.model.PrayerId
import com.example.model.PrayerSchedule
import com.example.model.PrayerTimeEntry
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DailyTasksStreakTest {

  private val utc = TimeZone.getTimeZone("UTC")

  @Test
  fun testStreakCalculationConsecutiveAndMidDaySafety() {
    val days = setOf("2026-12-18", "2026-12-19", "2026-12-20")
    assertEquals(3, DailyTasksLogic.computeStreakCount(days, "2026-12-20", utc))

    // Today not completed yet -> yesterday's streak still preserved
    val withoutToday = setOf("2026-12-18", "2026-12-19")
    assertEquals(2, DailyTasksLogic.computeStreakCount(withoutToday, "2026-12-20", utc))

    // Gap breaks streak
    val gapped = setOf("2026-12-15", "2026-12-18", "2026-12-20")
    assertEquals(1, DailyTasksLogic.computeStreakCount(gapped, "2026-12-20", utc))
    assertEquals(0, DailyTasksLogic.computeStreakCount(emptySet(), "2026-12-20", utc))
  }

  @Test
  fun testLast7DaysStripStructure() {
    val strip = DailyTasksLogic.buildLast7DaysStrip(
      completedDayKeys = setOf("2026-12-14", "2026-12-19", "2026-12-20"),
      activeDayKey = "2026-12-20",
      timeZone = utc,
    )
    assertEquals(7, strip.size)
    assertEquals("2026-12-14", strip.first().dayKey)
    assertTrue(strip.first().isCompleted)
    assertEquals("2026-12-20", strip.last().dayKey)
    assertTrue(strip.last().isToday)
    assertTrue(strip.last().isCompleted)
    assertFalse(strip[2].isCompleted)
  }

  @Test
  fun testPreTimePrayerLabelAndAlertDotLogic() {
    val base = 1_700_000_000_000L
    val schedule = PrayerSchedule(
      dateKey = "2026-12-20",
      entries = listOf(
        PrayerTimeEntry(PrayerId.FAJR, base - 3_600_000L, "٠٥:٠٠"),
        PrayerTimeEntry(PrayerId.DHUHR, base + 3_600_000L, "١٢:٠٥"),
      ),
      tomorrowFajrMillis = base + 80_000_000L,
      tomorrowFajrFormatted = "٠٥:٠١",
    )
    val summaryUnchecked = DailyTasksLogic.buildSummary(
      persisted = DailyTasksPersistedState(dayKey = "2026-12-20", manualCompletedIds = emptySet()),
      prayerSchedule = schedule,
      nowMillis = base,
      completedAdhkarCategoryIds = emptySet(),
      timeZone = utc,
      useKhatmahSource = true,
      khatmahSummary = null,
    )
    val dhuhr = summaryUnchecked.items.first { it.id == DailyTasksLogic.TASK_DHUHR }
    assertFalse(dhuhr.isEnabled)
    assertEquals("يبدأ وقتها ١٢:٠٥", dhuhr.subtitleAr)
    assertTrue(summaryUnchecked.hasUncheckedEnteredPrayer)

    // Hidden optional tasks excluded & wird hidden without active Khatmah
    assertEquals(7, summaryUnchecked.totalCount)
    assertFalse(summaryUnchecked.items.any { it.id == DailyTasksLogic.TASK_DAILY_WIRD })

    // Checking Fajr clears the alert dot when no other entered prayer is unchecked
    val fajrDayKey = summaryUnchecked.dayKey
    val summaryFajrDone = DailyTasksLogic.buildSummary(
      persisted = DailyTasksPersistedState(
        dayKey = fajrDayKey,
        manualCompletedIds = setOf(DailyTasksLogic.TASK_FAJR),
      ),
      prayerSchedule = schedule,
      nowMillis = base,
      completedAdhkarCategoryIds = emptySet(),
      timeZone = utc,
      useKhatmahSource = true,
      khatmahSummary = null,
    )
    assertFalse(summaryFajrDone.hasUncheckedEnteredPrayer)
  }
}
