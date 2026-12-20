package com.example

import com.example.model.DailyTasksLogic
import com.example.model.DailyTasksPersistedState
import com.example.model.KhatmahPersistedState
import com.example.model.KhatmahStartType
import com.example.model.KhatmahStatus
import com.example.model.KhatmahType
import com.example.model.PrayerSchedule
import com.example.util.KhatmahPlanner
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KhatmahPlannerTest {

  private val emptySchedule = PrayerSchedule(
    dateKey = "2026-12-20",
    entries = emptyList(),
    tomorrowFajrMillis = 0L,
    tomorrowFajrFormatted = "",
  )

  @Test
  fun testFixedDurationFairRemainderDistributionAndSum() {
    val dist = KhatmahPlanner.distributeRemainingPages(remainingPages = 604, remainingDays = 30)
    assertEquals(30, dist.size)
    assertEquals(604, dist.sum())
    assertEquals(21, dist.first())
    assertEquals(20, dist.last())
    assertTrue(dist.max() - dist.min() <= 1)

    val distSmall = KhatmahPlanner.distributeRemainingPages(remainingPages = 10, remainingDays = 3)
    assertEquals(listOf(4, 3, 3), distSmall)
  }

  @Test
  fun testChangeFixedDurationMidKhatmahKeepsProgress() {
    val start = KhatmahPlanner.createNewKhatmah(
      existing = KhatmahPersistedState(),
      id = "k1",
      type = KhatmahType.FIXED_DURATION,
      startType = KhatmahStartType.AL_FATIHAH,
      startSurahId = 1,
      startPage = 1,
      totalDays = 30,
      openPagesPerDay = 2,
      todayDateKey = "2026-12-01",
    )
    // User read 104 pages so 500 remain
    val progressed = KhatmahPlanner.setReachedPage(start, reachedPage = 104, todayDateKey = "2026-12-05")
    assertEquals(104, progressed.pagesCompleted)
    assertEquals(500, progressed.remainingPages)

    // Switch remaining plan to 10 days -> target = 50/day without losing 104 pages
    val adjusted = KhatmahPlanner.changeFixedDuration(progressed, newTotalDays = 10, todayDateKey = "2026-12-06")
    assertEquals(104, adjusted.pagesCompleted)
    assertEquals(500, adjusted.remainingPages)
    val summary = KhatmahPlanner.computeTodaySummary(adjusted, "2026-12-06")
    assertEquals(50, summary.targetPagesToday)
    assertEquals(10, summary.remainingDays)
  }

  @Test
  fun testMissedDaysOnFixedDurationDistributesRemaining() {
    val start = KhatmahPlanner.createNewKhatmah(
      existing = KhatmahPersistedState(),
      id = "k_miss",
      type = KhatmahType.FIXED_DURATION,
      startType = KhatmahStartType.AL_FATIHAH,
      startSurahId = 1,
      startPage = 1,
      totalDays = 10,
      openPagesPerDay = 2,
      todayDateKey = "2026-12-01",
    )
    // 5 days later with 0 pages read -> remainingDays = 5, 604/5 = 121 today
    val summary = KhatmahPlanner.computeTodaySummary(start, "2026-12-06")
    assertEquals(5, summary.remainingDays)
    assertEquals(121, summary.targetPagesToday)

    // Past the deadline -> clamps remainingDays to 1, never divides by zero or negative
    val overdue = KhatmahPlanner.computeTodaySummary(start, "2026-12-25")
    assertEquals(1, overdue.remainingDays)
    assertEquals(604, overdue.targetPagesToday)
  }

  @Test
  fun testOpenKhatmahRateChangeAndNonBindingEstimate() {
    val open = KhatmahPlanner.createNewKhatmah(
      existing = KhatmahPersistedState(),
      id = "k_open",
      type = KhatmahType.OPEN,
      startType = KhatmahStartType.PAGE,
      startSurahId = 1,
      startPage = 505, // 100 pages remaining (505..604)
      totalDays = 30,
      openPagesPerDay = 4,
      todayDateKey = "2026-12-01",
    )
    assertEquals(100, open.remainingPages)
    val s1 = KhatmahPlanner.computeTodaySummary(open, "2026-12-20") // 19 days later, still NO overdue
    assertEquals(4, s1.targetPagesToday)
    assertEquals(25, s1.estimatedDaysOpen)
    assertNull(s1.remainingDays)
    assertTrue(s1.openEstimateLabelAr!!.contains("تنتهي خلال حوالي"))

    val changed = KhatmahPlanner.changeOpenPagesPerDay(open, 10)
    val s2 = KhatmahPlanner.computeTodaySummary(changed, "2026-12-20")
    assertEquals(10, s2.targetPagesToday)
    assertEquals(10, s2.estimatedDaysOpen)
  }

  @Test
  fun testOneTimeMigrationFromSimpleWird() {
    val migrated = KhatmahPlanner.migrateFromSimpleWirdIfNeeded(
      existing = KhatmahPersistedState(),
      alreadyMigrated = false,
      legacyWirdEnabled = true,
      legacyWirdPages = 5,
      lastReadingPage = 42,
      todayDateKey = "2026-12-20",
    )
    assertNotNull(migrated)
    assertEquals(KhatmahStatus.ACTIVE, migrated!!.status)
    assertEquals(KhatmahType.OPEN, migrated.type)
    assertEquals(5, migrated.openPagesPerDay)
    assertEquals(42, migrated.startPage)
    assertTrue(migrated.migratedFromSimpleWird)

    // Running migration a second time returns null
    assertNull(
      KhatmahPlanner.migrateFromSimpleWirdIfNeeded(
        existing = migrated,
        alreadyMigrated = true,
        legacyWirdEnabled = true,
        legacyWirdPages = 5,
        lastReadingPage = 42,
        todayDateKey = "2026-12-20",
      ),
    )

    // If legacy wird was disabled, returns null
    assertNull(
      KhatmahPlanner.migrateFromSimpleWirdIfNeeded(
        existing = KhatmahPersistedState(),
        alreadyMigrated = false,
        legacyWirdEnabled = false,
        legacyWirdPages = 5,
        lastReadingPage = 1,
        todayDateKey = "2026-12-20",
      ),
    )
  }

  @Test
  fun testDailyTasksWirdHiddenWhenKhatmahNotActive() {
    val noneSummary = DailyTasksLogic.buildSummary(
      persisted = DailyTasksPersistedState(enabledOptionalIds = setOf(DailyTasksLogic.TASK_DAILY_WIRD)),
      prayerSchedule = emptySchedule,
      nowMillis = 1_700_000_000_000L,
      completedAdhkarCategoryIds = emptySet(),
      timeZone = TimeZone.getTimeZone("UTC"),
      useKhatmahSource = true,
      khatmahSummary = KhatmahPlanner.computeTodaySummary(KhatmahPersistedState(), "2026-12-20"),
    )
    assertFalse(noneSummary.items.any { it.id == DailyTasksLogic.TASK_DAILY_WIRD })
    assertEquals(7, noneSummary.totalCount)

    val activeKhatmah = KhatmahPlanner.createNewKhatmah(
      existing = KhatmahPersistedState(),
      id = "k_active",
      type = KhatmahType.OPEN,
      startType = KhatmahStartType.AL_FATIHAH,
      startSurahId = 1,
      startPage = 1,
      totalDays = 30,
      openPagesPerDay = 3,
      todayDateKey = "2026-12-20",
    )
    val kToday = KhatmahPlanner.computeTodaySummary(activeKhatmah, "2026-12-20")
    val activeSummary = DailyTasksLogic.buildSummary(
      persisted = DailyTasksPersistedState(),
      prayerSchedule = emptySchedule,
      nowMillis = 1_700_000_000_000L,
      completedAdhkarCategoryIds = emptySet(),
      timeZone = TimeZone.getTimeZone("UTC"),
      useKhatmahSource = true,
      khatmahSummary = kToday,
      khatmahRangeLabelAr = KhatmahPlanner.formatWirdRangeAr(1, 3) { "الفاتحة" },
    )
    assertEquals(8, activeSummary.totalCount)
    val wird = activeSummary.items.firstOrNull { it.id == DailyTasksLogic.TASK_DAILY_WIRD }
    assertNotNull(wird)
    assertEquals(1, wird!!.targetPage)
    assertTrue(wird.subtitleAr!!.contains("من سورة الفاتحة"))

    // Pausing hides the wird again and excludes it from total
    val paused = KhatmahPlanner.setPaused(activeKhatmah, true)
    val pausedSummary = DailyTasksLogic.buildSummary(
      persisted = DailyTasksPersistedState(),
      prayerSchedule = emptySchedule,
      nowMillis = 1_700_000_000_000L,
      completedAdhkarCategoryIds = emptySet(),
      timeZone = TimeZone.getTimeZone("UTC"),
      useKhatmahSource = true,
      khatmahSummary = KhatmahPlanner.computeTodaySummary(paused, "2026-12-20"),
    )
    assertEquals(7, pausedSummary.totalCount)
    assertFalse(pausedSummary.items.any { it.id == DailyTasksLogic.TASK_DAILY_WIRD })
  }

  @Test
  fun testUndoDoubleTapAndCompletionAt604Idempotency() {
    val start = KhatmahPlanner.createNewKhatmah(
      existing = KhatmahPersistedState(),
      id = "k_undo",
      type = KhatmahType.OPEN,
      startType = KhatmahStartType.PAGE,
      startSurahId = 112,
      startPage = 602, // 3 pages: 602, 603, 604
      totalDays = 1,
      openPagesPerDay = 3,
      todayDateKey = "2026-12-20",
    )

    // Double-tap check -> advances only once and completes at 604
    val checked1 = KhatmahPlanner.toggleTodayWird(start, "2026-12-20", true)
    assertEquals(KhatmahStatus.COMPLETED, checked1.status)
    assertEquals(3, checked1.pagesCompleted)
    assertEquals(1, checked1.history.size)

    val checked2 = KhatmahPlanner.toggleTodayWird(checked1, "2026-12-20", true)
    assertEquals(KhatmahStatus.COMPLETED, checked2.status)
    assertEquals(1, checked2.history.size)

    // Uncheck reverts cleanly back to ACTIVE and removes uncompleted history entry
    val unchecked = KhatmahPlanner.toggleTodayWird(checked2, "2026-12-20", false)
    assertEquals(KhatmahStatus.ACTIVE, unchecked.status)
    assertEquals(0, unchecked.pagesCompleted)
    assertEquals(0, unchecked.history.size)

    // Manual reached page 604 completes exactly once
    val manual = KhatmahPlanner.setReachedPage(unchecked, 604, "2026-12-20")
    val manualAgain = KhatmahPlanner.setReachedPage(manual, 604, "2026-12-20")
    assertEquals(KhatmahStatus.COMPLETED, manualAgain.status)
    assertEquals(1, manualAgain.history.size)
  }

  @Test
  fun testStrictInputValidationAndSerializationRoundTrip() {
    assertNull(KhatmahPlanner.parseStrictIntInRange("", 1, 604))
    assertNull(KhatmahPlanner.parseStrictIntInRange("0", 1, 604))
    assertNull(KhatmahPlanner.parseStrictIntInRange("-5", 1, 604))
    assertNull(KhatmahPlanner.parseStrictIntInRange("9999", 1, 604))
    assertEquals(255, KhatmahPlanner.parseStrictIntInRange("٢٥٥", 1, 604))
    assertEquals(604, KhatmahPlanner.parseStrictIntInRange("604", 1, 604))

    val original = KhatmahPlanner.setReachedPage(
      KhatmahPlanner.createNewKhatmah(
        existing = KhatmahPersistedState(),
        id = "roundtrip",
        type = KhatmahType.FIXED_DURATION,
        startType = KhatmahStartType.PAGE,
        startSurahId = 2,
        startPage = 10,
        totalDays = 20,
        openPagesPerDay = 4,
        todayDateKey = "2026-12-01",
        migratedFromSimpleWird = true,
      ),
      reachedPage = 25,
      todayDateKey = "2026-12-02",
    )
    val encoded = KhatmahPlanner.encodeState(original)
    val decoded = KhatmahPlanner.decodeState(encoded)
    assertEquals(original, decoded)

    // Corrupt payload falls back safely
    assertEquals(KhatmahPersistedState(), KhatmahPlanner.decodeState("corrupted|junk"))
  }
}
