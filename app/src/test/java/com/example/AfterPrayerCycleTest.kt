package com.example

import com.example.model.AfterPrayerCycleProgress
import com.example.model.DailyAdhkarProgress
import com.example.model.DhikrItem
import com.example.model.PrayerCalculationMethod
import com.example.model.PrayerCountry
import com.example.model.PrayerId
import com.example.model.PrayerSettings
import com.example.util.AFTER_PRAYER_CATEGORY_ID
import com.example.util.AdhanCalculator
import com.example.util.AfterPrayerCycleHelper
import java.util.Calendar
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AfterPrayerCycleTest {

  private val cairoTz = TimeZone.getTimeZone("Africa/Cairo")
  private val cairoSettings = PrayerSettings(
    selectedCountry = PrayerCountry.EGYPT,
    calculationMethod = PrayerCalculationMethod.EGYPTIAN,
    selectedCityId = "cairo",
    useGpsLocation = false,
  )

  @Test
  fun preFajrStaysOnYesterdaysIshaWithoutFlippingDate() {
    // 2026-12-11 is Friday, 02:15 Cairo time (after midnight, before Fajr).
    // Active cycle MUST remain yesterday's (Thursday 2026-12-10) Isha!
    val cal = Calendar.getInstance(cairoTz).apply {
      clear()
      set(2026, Calendar.DECEMBER, 11, 2, 15, 0)
    }

    val cycle = AfterPrayerCycleHelper.resolveCurrentCycle(
      prayerSettings = cairoSettings,
      nowMillis = cal.timeInMillis,
      timeZone = cairoTz,
    )

    assertEquals("2026-12-10:isha", cycle.cycleKey)
    assertEquals("2026-12-10", cycle.cycleDateKey)
    assertEquals(PrayerId.ISHA, cycle.prayerId)
    assertFalse(cycle.isFriday)
    assertEquals("العشاء", cycle.displayPrayerNameAr)
    assertEquals("أذكار بعد صلاة العشاء", cycle.headerTitle)
  }

  @Test
  fun transitionsAcrossAllFivePrayersIncludingFridayJumuahTitle() {
    // Friday 2026-12-11 in Cairo
    val noonFriday = Calendar.getInstance(cairoTz).apply {
      clear()
      set(2026, Calendar.DECEMBER, 11, 12, 0, 0)
    }
    val fridaySchedule = AdhanCalculator.calculateSchedule(
      settings = cairoSettings,
      nowMillis = noonFriday.timeInMillis,
      timeZone = cairoTz,
    )
    val byId = fridaySchedule.entries.associateBy { it.prayerId }

    // 1 minute before Fajr -> still Thursday Isha
    val beforeFajr = AfterPrayerCycleHelper.resolveCurrentCycle(
      cairoSettings,
      byId.getValue(PrayerId.FAJR).timeMillis - 60_000L,
      cairoTz,
    )
    assertEquals("2026-12-10:isha", beforeFajr.cycleKey)

    // At Fajr -> Friday Fajr
    val atFajr = AfterPrayerCycleHelper.resolveCurrentCycle(
      cairoSettings,
      byId.getValue(PrayerId.FAJR).timeMillis,
      cairoTz,
    )
    assertEquals("2026-12-11:fajr", atFajr.cycleKey)
    assertEquals("أذكار بعد صلاة الفجر", atFajr.headerTitle)

    // After Sunrise (before Dhuhr) -> remains Friday Fajr
    val afterSunrise = AfterPrayerCycleHelper.resolveCurrentCycle(
      cairoSettings,
      byId.getValue(PrayerId.SUNRISE).timeMillis + 30 * 60_000L,
      cairoTz,
    )
    assertEquals("2026-12-11:fajr", afterSunrise.cycleKey)

    // At Dhuhr on Friday -> key stays dhuhr, title displays الجمعة
    val atFridayDhuhr = AfterPrayerCycleHelper.resolveCurrentCycle(
      cairoSettings,
      byId.getValue(PrayerId.DHUHR).timeMillis,
      cairoTz,
    )
    assertEquals("2026-12-11:dhuhr", atFridayDhuhr.cycleKey)
    assertEquals(PrayerId.DHUHR, atFridayDhuhr.prayerId)
    assertTrue(atFridayDhuhr.isFriday)
    assertEquals("الجمعة", atFridayDhuhr.displayPrayerNameAr)
    assertEquals("أذكار بعد صلاة الجمعة", atFridayDhuhr.headerTitle)

    // Compare with Thursday Dhuhr -> displays الظهر
    val noonThursday = Calendar.getInstance(cairoTz).apply {
      clear()
      set(2026, Calendar.DECEMBER, 10, 12, 30, 0)
    }
    val thursdayDhuhr = AfterPrayerCycleHelper.resolveCurrentCycle(
      cairoSettings,
      noonThursday.timeInMillis,
      cairoTz,
    )
    assertEquals("2026-12-10:dhuhr", thursdayDhuhr.cycleKey)
    assertFalse(thursdayDhuhr.isFriday)
    assertEquals("أذكار بعد صلاة الظهر", thursdayDhuhr.headerTitle)

    // Asr -> Maghrib -> Isha on Friday
    val atAsr = AfterPrayerCycleHelper.resolveCurrentCycle(
      cairoSettings,
      byId.getValue(PrayerId.ASR).timeMillis,
      cairoTz,
    )
    assertEquals("2026-12-11:asr", atAsr.cycleKey)
    assertEquals("أذكار بعد صلاة العصر", atAsr.headerTitle)

    val atMaghrib = AfterPrayerCycleHelper.resolveCurrentCycle(
      cairoSettings,
      byId.getValue(PrayerId.MAGHRIB).timeMillis,
      cairoTz,
    )
    assertEquals("2026-12-11:maghrib", atMaghrib.cycleKey)
    assertEquals("أذكار بعد صلاة المغرب", atMaghrib.headerTitle)

    val atIsha = AfterPrayerCycleHelper.resolveCurrentCycle(
      cairoSettings,
      byId.getValue(PrayerId.ISHA).timeMillis,
      cairoTz,
    )
    assertEquals("2026-12-11:isha", atIsha.cycleKey)
    assertEquals("أذكار بعد صلاة العشاء", atIsha.headerTitle)
  }

  @Test
  fun parseCycleKeyHandlesNotificationsAndRejectsInvalidOrSunriseKeys() {
    val fridayDhuhr = AfterPrayerCycleHelper.parseCycleKey("2026-12-11:dhuhr", cairoTz)
    assertNotNull(fridayDhuhr)
    assertEquals("2026-12-11:dhuhr", fridayDhuhr!!.cycleKey)
    assertEquals(PrayerId.DHUHR, fridayDhuhr.prayerId)
    assertTrue(fridayDhuhr.isFriday)
    assertEquals("أذكار بعد صلاة الجمعة", fridayDhuhr.headerTitle)

    val thursdayDhuhr = AfterPrayerCycleHelper.parseCycleKey("2026-12-10:dhuhr", cairoTz)
    assertNotNull(thursdayDhuhr)
    assertFalse(thursdayDhuhr!!.isFriday)
    assertEquals("أذكار بعد صلاة الظهر", thursdayDhuhr.headerTitle)

    assertNull(AfterPrayerCycleHelper.parseCycleKey(null, cairoTz))
    assertNull(AfterPrayerCycleHelper.parseCycleKey("", cairoTz))
    assertNull(AfterPrayerCycleHelper.parseCycleKey("2026-12-11:sunrise", cairoTz))
    assertNull(AfterPrayerCycleHelper.parseCycleKey("bad-format", cairoTz))
  }

  @Test
  fun cyclesAreIsolatedAndIgnoreLegacyDailyAfterPrayerKeys() {
    val tasbeeh = DhikrItem(id = "p_1", text = "أستغفر الله", count = 3)
    val ikhlas = DhikrItem(id = "p_10", text = "قل هو الله أحد", count = 1)
    val morningItem = DhikrItem(id = "m_1", text = "أصبحنا", count = 1)
    val afterItems = listOf(tasbeeh, ikhlas)

    val fajrCycle = AfterPrayerCycleHelper.parseCycleKey("2026-12-11:fajr", cairoTz)!!
    val dhuhrCycle = AfterPrayerCycleHelper.parseCycleKey("2026-12-11:dhuhr", cairoTz)!!

    // Legacy p_* entries in DailyAdhkarProgress must NOT mark after_prayer completed
    val legacyDaily = DailyAdhkarProgress(
      date = "2026-12-11",
      remainingByItem = mapOf("p_1" to 0, "p_10" to 0, "m_1" to 0),
    )
    // User completed Fajr cycle only
    val cycleProgress = AfterPrayerCycleProgress(
      cyclesByKey = mapOf("2026-12-11:fajr" to mapOf("p_1" to 0, "p_10" to 0)),
    )

    assertEquals(
      2,
      AfterPrayerCycleHelper.completedCountForCategory(
        AFTER_PRAYER_CATEGORY_ID,
        afterItems,
        legacyDaily,
        cycleProgress,
        fajrCycle,
      ),
    )
    // Switching to Dhuhr resets progress to 0 completed, with Qul count = 1 for Dhuhr
    assertEquals(
      0,
      AfterPrayerCycleHelper.completedCountForCategory(
        AFTER_PRAYER_CATEGORY_ID,
        afterItems,
        legacyDaily,
        cycleProgress,
        dhuhrCycle,
      ),
    )
    assertEquals(
      1,
      AfterPrayerCycleHelper.remainingForItem(
        AFTER_PRAYER_CATEGORY_ID,
        ikhlas,
        legacyDaily,
        cycleProgress,
        dhuhrCycle,
      ),
    )
    // Non-after-prayer category keeps daily progress untouched
    assertEquals(
      1,
      AfterPrayerCycleHelper.completedCountForCategory(
        "morning",
        listOf(morningItem),
        legacyDaily,
        cycleProgress,
        dhuhrCycle,
      ),
    )
  }

  @Test
  fun dstSpringForwardPreFajrResolvesYesterdayIshaCleanly() {
    // Egypt DST transition morning (e.g. April 24, 2026 01:30 Cairo time)
    val dstMorning = Calendar.getInstance(cairoTz).apply {
      clear()
      set(2026, Calendar.APRIL, 24, 1, 30, 0)
    }
    val cycle = AfterPrayerCycleHelper.resolveCurrentCycle(
      prayerSettings = cairoSettings,
      nowMillis = dstMorning.timeInMillis,
      timeZone = cairoTz,
    )
    assertEquals("2026-04-23:isha", cycle.cycleKey)
    assertEquals(PrayerId.ISHA, cycle.prayerId)
  }
}
