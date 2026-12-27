package com.example

import com.example.model.AdhanMuezzinCatalog
import com.example.model.AdhanPlaybackMode
import com.example.model.KhatmahPersistedState
import com.example.model.KhatmahStartType
import com.example.model.KhatmahType
import com.example.model.NotificationSettings
import com.example.model.TahfeezPlanConfig
import com.example.model.TahfeezPlanMode
import com.example.notifications.AdhanAudioManager
import com.example.util.KhatmahPlanner
import com.example.util.TahfeezPlanner
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AdhanAndAuditFixesTest {

  @Test
  fun adhanPlaybackModeFromIdHandlesValidAndUnknownValues() {
    assertEquals(AdhanPlaybackMode.NOTIFICATION_ONLY, AdhanPlaybackMode.fromId(null))
    assertEquals(AdhanPlaybackMode.NOTIFICATION_ONLY, AdhanPlaybackMode.fromId("unknown"))
    assertEquals(AdhanPlaybackMode.NOTIFICATION_ONLY, AdhanPlaybackMode.fromId("notification"))
    assertEquals(AdhanPlaybackMode.FULL_ADHAN_AUDIO, AdhanPlaybackMode.fromId("full_audio"))
  }

  @Test
  fun notificationSettingsDefaultsKeepExistingBehavior() {
    val settings = NotificationSettings()
    assertEquals(AdhanPlaybackMode.NOTIFICATION_ONLY, settings.adhanPlaybackMode)
    assertEquals(AdhanMuezzinCatalog.DEFAULT_ID, settings.selectedMuezzinId)
  }

  @Test
  fun adhanMuezzinCatalogHas14UniqueEntriesWithAllowlistedHttpsUrls() {
    val list = AdhanMuezzinCatalog.muezzins
    assertEquals(14, list.size)
    assertEquals(list.size, list.map { it.id }.toSet().size)
    assertTrue(list.any { it.id == AdhanMuezzinCatalog.DEFAULT_ID })
    list.forEach { muezzin ->
      assertTrue(muezzin.nameAr.isNotBlank())
      assertTrue(muezzin.locationAr.isNotBlank())
      assertTrue(muezzin.approxBytes > 32L * 1024L)
      assertTrue(
        "URL rejected by allowlist for ${muezzin.id}: ${muezzin.downloadUrl}",
        AdhanAudioManager.isAllowedDownloadUrl(muezzin.downloadUrl),
      )
    }
    assertEquals(AdhanMuezzinCatalog.DEFAULT_ID, AdhanMuezzinCatalog.fromId("missing_id").id)
    assertEquals(AdhanMuezzinCatalog.DEFAULT_ID, AdhanMuezzinCatalog.fromId(null).id)
  }

  @Test
  fun adhanAudioManagerAllowlistRejectsUntrustedUrls() {
    assertFalse(AdhanAudioManager.isAllowedDownloadUrl("http://raw.githubusercontent.com/Kiwifu/adhan-mp3/main/a.mp3"))
    assertFalse(AdhanAudioManager.isAllowedDownloadUrl("https://evil.example.com/a.mp3"))
    assertFalse(AdhanAudioManager.isAllowedDownloadUrl("https://raw.githubusercontent.com/Kiwifu/adhan-mp3/main/a.exe"))
    assertEquals("481 ك.ب", AdhanAudioManager.formatSizeLabelAr(492_824L))
    assertEquals("1.4 م.ب", AdhanAudioManager.formatSizeLabelAr(1_462_921L))
  }

  @Test
  fun khatmahSetReachedPagePartialProgressDoesNotCompleteTodayWird() {
    val created = KhatmahPlanner.createNewKhatmah(
      existing = KhatmahPersistedState(),
      id = "partial_test",
      type = KhatmahType.FIXED_DURATION,
      startType = KhatmahStartType.AL_FATIHAH,
      startSurahId = 1,
      startPage = 1,
      totalDays = 30,
      openPagesPerDay = 20,
      todayDateKey = "2026-12-01",
      migratedFromSimpleWird = false,
    )
    val initialSummary = KhatmahPlanner.computeTodaySummary(created, "2026-12-01")
    assertEquals(21, initialSummary.targetPagesToday)

    // Partial progress (5 of 21 pages)
    val partial = KhatmahPlanner.setReachedPage(created, reachedPage = 5, todayDateKey = "2026-12-01")
    assertNull(partial.todayCheckSnapshot)
    val partialSummary = KhatmahPlanner.computeTodaySummary(partial, "2026-12-01")
    assertFalse(partialSummary.isTodayCompleted)
    assertEquals(5, partialSummary.pagesReadToday)

    // User can still complete today's wird after partial progress
    val checkedAfterPartial = KhatmahPlanner.toggleTodayWird(partial, checked = true, todayDateKey = "2026-12-01")
    assertTrue(KhatmahPlanner.computeTodaySummary(checkedAfterPartial, "2026-12-01").isTodayCompleted)

    // Full progress via setReachedPage marks today's wird completed
    val fullReached = KhatmahPlanner.setReachedPage(created, reachedPage = 21, todayDateKey = "2026-12-01")
    assertNotNull(fullReached.todayCheckSnapshot)
    assertTrue(KhatmahPlanner.computeTodaySummary(fullReached, "2026-12-01").isTodayCompleted)
  }

  @Test
  fun tasbeehCustomTargetParsingAcceptsArabicIndicAndRejectsInvalid() {
    assertEquals(100, KhatmahPlanner.parseStrictIntInRange("١٠٠", 1, 99_999))
    assertEquals(33, KhatmahPlanner.parseStrictIntInRange("33", 1, 99_999))
    assertNull(KhatmahPlanner.parseStrictIntInRange("٠", 1, 99_999))
    assertNull(KhatmahPlanner.parseStrictIntInRange("", 1, 99_999))
    assertNull(KhatmahPlanner.parseStrictIntInRange("100000", 1, 99_999))
  }

  @Test
  fun tahfeezByMonthsStartingOnBreakDayMatchesSlotCountAndCoversAllPages() {
    val config = TahfeezPlanConfig(
      mode = TahfeezPlanMode.BY_MONTHS,
      targetMonths = 1,
      startWeekday = Calendar.FRIDAY,
      breakWeekdays = setOf(Calendar.FRIDAY),
    )
    val summary = TahfeezPlanner.buildPlan(config)
    assertTrue(summary.days.isNotEmpty())
    assertFalse("Day 1 should remain a memorization day", summary.days.first().isBreakDay)
    assertEquals(summary.pagesToMemorize, summary.days.filter { !it.isBreakDay }.sumOf { it.pageCount })
    // Calendar budget is 30 days with 4 Fridays on offsets 7, 14, 21, 28 (offset 0 is included as Day 1) -> 26 mem slots
    assertEquals(26, summary.memorizationDaysCount)
  }
}
