package com.example

import com.example.model.AdhanMuezzinCatalog
import com.example.model.AdhanPlaybackMode
import com.example.model.KhatmahPersistedState
import com.example.model.KhatmahStartType
import com.example.model.KhatmahType
import com.example.model.NotificationSettings
import com.example.model.PrayerCountry
import com.example.model.PrayerId
import com.example.model.PrayerSettings
import com.example.model.TahfeezPlanConfig
import com.example.model.TahfeezPlanMode
import com.example.notifications.AdhanAudioManager
import com.example.util.AdhanCalculator
import com.example.util.KhatmahPlanner
import com.example.util.TahfeezPlanner
import java.util.Calendar
import java.util.TimeZone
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
    assertFalse(AdhanAudioManager.isAllowedDownloadUrl("https://raw.githubusercontent.com/Kiwifu/adhan-mp3/main/../secret/a.mp3"))
    assertFalse(AdhanAudioManager.isAllowedDownloadUrl("https://raw.githubusercontent.com/Kiwifu/adhan-mp3/main/a.mp3?x=1"))
    assertFalse(AdhanAudioManager.isAllowedDownloadUrl("https://raw.githubusercontent.com/Kiwifu/adhan-mp3/main/a.mp3#frag"))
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

  @Test
  fun prayerTimesMatchOfficialAuthoritiesForEgyptAndSupportedCountriesDec26_2026() {
    data class Case(
      val country: PrayerCountry,
      val cityId: String,
      val expectedMinutes: List<Int>, // Fajr, Sunrise, Dhuhr, Asr, Maghrib, Isha
      val toleranceMin: Int = 2,
    )

    fun hm(h: Int, m: Int): Int = h * 60 + m

    val cases = listOf(
      Case(PrayerCountry.EGYPT, "cairo", listOf(hm(5, 16), hm(6, 49), hm(11, 56), hm(14, 43), hm(17, 2), hm(18, 25))),
      Case(PrayerCountry.EGYPT, "alexandria", listOf(hm(5, 23), hm(6, 57), hm(12, 1), hm(14, 46), hm(17, 5), hm(18, 29))),
      Case(PrayerCountry.EGYPT, "aswan", listOf(hm(5, 1), hm(6, 29), hm(11, 49), hm(14, 48), hm(17, 9), hm(18, 27))),
      Case(PrayerCountry.KUWAIT, "kw_kuwait_city", listOf(hm(5, 16), hm(6, 40), hm(11, 49), hm(14, 38), hm(16, 57), hm(18, 19))),
      Case(PrayerCountry.SAUDI_ARABIA, "sa_riyadh", listOf(hm(5, 12), hm(6, 35), hm(11, 54), hm(14, 52), hm(17, 12), hm(18, 42))),
      Case(PrayerCountry.SAUDI_ARABIA, "sa_makkah", listOf(hm(5, 34), hm(6, 56), hm(12, 21), hm(15, 25), hm(17, 46), hm(19, 16))),
      Case(PrayerCountry.UAE, "ae_dubai", listOf(hm(5, 39), hm(6, 59), hm(12, 22), hm(15, 20), hm(17, 40), hm(18, 59))),
      Case(PrayerCountry.QATAR, "qa_doha", listOf(hm(4, 55), hm(6, 17), hm(11, 34), hm(14, 32), hm(16, 52), hm(18, 22))),
      Case(PrayerCountry.BAHRAIN, "bh_manama", listOf(hm(4, 58), hm(6, 23), hm(11, 38), hm(14, 34), hm(16, 53), hm(18, 23))),
      // Official Oman Ministry of Endowments (mara.gov.om) for Muscat on 2026-12-26
      Case(PrayerCountry.OMAN, "om_muscat", listOf(hm(5, 26), hm(6, 47), hm(12, 12), hm(15, 13), hm(17, 33), hm(18, 48))),
      Case(PrayerCountry.JORDAN, "jo_amman", listOf(hm(6, 7), hm(7, 35), hm(12, 37), hm(15, 20), hm(17, 44), hm(19, 6))),
    )

    val utcNoon = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
      clear()
      set(2026, Calendar.DECEMBER, 26, 10, 0, 0)
    }.timeInMillis

    for (c in cases) {
      val tz = TimeZone.getTimeZone(c.country.timeZoneId)
      val settings = PrayerSettings(
        selectedCountry = c.country,
        calculationMethod = c.country.defaultMethod,
        selectedCityId = c.cityId,
        useGpsLocation = false,
      )
      val schedule = AdhanCalculator.calculateSchedule(settings, utcNoon, tz)
      val actual = schedule.entries.map { entry ->
        val cal = Calendar.getInstance(tz).apply { timeInMillis = entry.timeMillis }
        cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
      }
      assertEquals(6, actual.size)
      for (i in 0 until 6) {
        val diff = kotlin.math.abs(actual[i] - c.expectedMinutes[i])
        assertTrue(
          "${c.cityId} prayer index $i mismatch: expected ${c.expectedMinutes[i]}, got ${actual[i]} (diff=$diff)",
          diff <= c.toleranceMin,
        )
      }
    }
  }

  @Test
  fun egyptAndJordanSummerDstTimesMatchReferenceJune21_2026() {
    val utcNoon = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
      clear()
      set(2026, Calendar.JUNE, 21, 10, 0, 0)
    }.timeInMillis
    fun hm(h: Int, m: Int): Int = h * 60 + m

    val cairoTz = TimeZone.getTimeZone("Africa/Cairo")
    val cairo = AdhanCalculator.calculateSchedule(
      PrayerSettings(
        selectedCountry = PrayerCountry.EGYPT,
        calculationMethod = PrayerCountry.EGYPT.defaultMethod,
        selectedCityId = "cairo",
        useGpsLocation = false,
      ),
      utcNoon,
      cairoTz,
    )
    val cairoExpected = listOf(hm(4, 8), hm(5, 54), hm(12, 57), hm(16, 32), hm(19, 59), hm(21, 33))
    cairo.entries.forEachIndexed { idx, entry ->
      val cal = Calendar.getInstance(cairoTz).apply { timeInMillis = entry.timeMillis }
      val actual = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
      assertTrue("Cairo summer idx $idx: expected ${cairoExpected[idx]} got $actual", kotlin.math.abs(actual - cairoExpected[idx]) <= 2)
    }

    val ammanTz = TimeZone.getTimeZone("Asia/Amman")
    val amman = AdhanCalculator.calculateSchedule(
      PrayerSettings(
        selectedCountry = PrayerCountry.JORDAN,
        calculationMethod = PrayerCountry.JORDAN.defaultMethod,
        selectedCityId = "jo_amman",
        useGpsLocation = false,
      ),
      utcNoon,
      ammanTz,
    )
    val ammanExpected = listOf(hm(3, 51), hm(5, 31), hm(12, 38), hm(16, 18), hm(19, 50), hm(21, 26))
    amman.entries.forEachIndexed { idx, entry ->
      val cal = Calendar.getInstance(ammanTz).apply { timeInMillis = entry.timeMillis }
      val actual = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
      assertTrue("Amman summer idx $idx: expected ${ammanExpected[idx]} got $actual", kotlin.math.abs(actual - ammanExpected[idx]) <= 2)
    }
  }
}
