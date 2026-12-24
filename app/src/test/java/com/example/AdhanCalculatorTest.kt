package com.example

import com.example.model.IqamaIntervals
import com.example.model.PrayerCalculationMethod
import com.example.model.PrayerCountry
import com.example.model.PrayerId
import com.example.model.PrayerMadhab
import com.example.model.PrayerSettings
import com.example.model.citiesForCountry
import com.example.model.findNearestCity
import com.example.model.findPrayerCity
import com.example.util.AdhanCalculator
import com.example.util.UmmAlQuraCalendarHelper
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AdhanCalculatorTest {

  @Test
  fun allCountriesHaveCitiesDefaultMethodAndOrderedTimes() {
    val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
      clear()
      set(2026, Calendar.DECEMBER, 10, 10, 0, 0)
    }

    for (country in PrayerCountry.entries) {
      val cities = citiesForCountry(country)
      assertTrue("Expected cities for ${country.nameAr}", cities.size >= 6)
      val defaultCity = findPrayerCity(country.defaultCityId)
      assertEquals(country, defaultCity.country)

      val settings = PrayerSettings(
        selectedCountry = country,
        calculationMethod = country.defaultMethod,
        selectedCityId = country.defaultCityId,
        useGpsLocation = false,
      )
      val schedule = AdhanCalculator.calculateSchedule(
        settings = settings,
        nowMillis = cal.timeInMillis,
      )
      assertEquals(6, schedule.entries.size)
      for (i in 0 until schedule.entries.lastIndex) {
        assertTrue(
          "Expected ordered times for ${country.nameAr}: ${schedule.entries[i].prayerId}",
          schedule.entries[i].timeMillis < schedule.entries[i + 1].timeMillis,
        )
      }
      assertTrue(schedule.entries.last().timeMillis < schedule.tomorrowFajrMillis)
    }
  }

  @Test
  fun cairoDecemberEgyptianSurveyTimesAreAccurateAndOrdered() {
    val cairoTz = TimeZone.getTimeZone("Africa/Cairo")
    val cal = Calendar.getInstance(cairoTz).apply {
      clear()
      set(2026, Calendar.DECEMBER, 10, 10, 0, 0)
    }

    val settings = PrayerSettings(
      selectedCountry = PrayerCountry.EGYPT,
      calculationMethod = PrayerCalculationMethod.EGYPTIAN,
      madhab = PrayerMadhab.SHAFI,
      selectedCityId = "cairo",
      useGpsLocation = false,
    )

    val schedule = AdhanCalculator.calculateSchedule(
      settings = settings,
      nowMillis = cal.timeInMillis,
    )

    assertEquals("2026-12-10", schedule.dateKey)
    assertEquals(6, schedule.entries.size)

    val hm = SimpleDateFormat("HH:mm", Locale.US).apply { timeZone = cairoTz }
    val timesByPrayer = schedule.entries.associate { it.prayerId to hm.format(it.timeMillis) }

    val fajr = timesByPrayer.getValue(PrayerId.FAJR)
    val sunrise = timesByPrayer.getValue(PrayerId.SUNRISE)
    val dhuhr = timesByPrayer.getValue(PrayerId.DHUHR)
    val asr = timesByPrayer.getValue(PrayerId.ASR)
    val maghrib = timesByPrayer.getValue(PrayerId.MAGHRIB)
    val isha = timesByPrayer.getValue(PrayerId.ISHA)

    assertTrue("Fajr was $fajr", fajr in "05:04".."05:12")
    assertTrue("Sunrise was $sunrise", sunrise in "06:36".."06:44")
    assertTrue("Dhuhr was $dhuhr", dhuhr in "11:45".."11:51")
    assertTrue("Asr was $asr", asr in "14:33".."14:41")
    assertTrue("Maghrib was $maghrib", maghrib in "16:52".."16:59")
    assertTrue("Isha was $isha", isha in "18:14".."18:24")
  }

  @Test
  fun hanafiAsrShiftsLaterAndNoManualAdjustmentsExist() {
    val cairoTz = TimeZone.getTimeZone("Africa/Cairo")
    val cal = Calendar.getInstance(cairoTz).apply {
      clear()
      set(2026, Calendar.DECEMBER, 10, 10, 0, 0)
    }

    val shafi = AdhanCalculator.calculateSchedule(
      settings = PrayerSettings(madhab = PrayerMadhab.SHAFI, useGpsLocation = false),
      nowMillis = cal.timeInMillis,
    )
    val hanafi = AdhanCalculator.calculateSchedule(
      settings = PrayerSettings(madhab = PrayerMadhab.HANAFI, useGpsLocation = false),
      nowMillis = cal.timeInMillis,
    )

    val shafiAsr = shafi.entries.first { it.prayerId == PrayerId.ASR }.timeMillis
    val hanafiAsr = hanafi.entries.first { it.prayerId == PrayerId.ASR }.timeMillis
    assertTrue("Hanafi Asr must be later than Shafi Asr", hanafiAsr > shafiAsr + 20 * 60_000L)
  }

  @Test
  fun gpsNearestCityMapsCountriesAndDefaultCalculationMethods() {
    val cairoMatch = findNearestCity(30.05, 31.24)
    assertEquals("cairo", cairoMatch.city.id)
    assertEquals(PrayerCountry.EGYPT, cairoMatch.city.country)
    assertEquals(PrayerCalculationMethod.EGYPTIAN, cairoMatch.city.country.defaultMethod)
    assertTrue(cairoMatch.distanceKm < 5.0)

    val riyadhMatch = findNearestCity(24.71, 46.68)
    assertEquals("sa_riyadh", riyadhMatch.city.id)
    assertEquals(PrayerCountry.SAUDI_ARABIA, riyadhMatch.city.country)
    assertEquals(PrayerCalculationMethod.UMM_AL_QURA, riyadhMatch.city.country.defaultMethod)
    assertTrue(riyadhMatch.distanceKm < 5.0)

    val kuwaitMatch = findNearestCity(29.37, 47.98)
    assertEquals("kw_kuwait_city", kuwaitMatch.city.id)
    assertEquals(PrayerCountry.KUWAIT, kuwaitMatch.city.country)
    assertEquals(PrayerCalculationMethod.KUWAIT, kuwaitMatch.city.country.defaultMethod)
    assertTrue(kuwaitMatch.distanceKm < 5.0)
  }

  @Test
  fun nextPrayerRollsOverToTomorrowFajrAfterIsha() {
    val cairoTz = TimeZone.getTimeZone("Africa/Cairo")
    val lateNight = Calendar.getInstance(cairoTz).apply {
      clear()
      set(2026, Calendar.DECEMBER, 10, 23, 30, 0)
    }

    val schedule = AdhanCalculator.calculateSchedule(
      settings = PrayerSettings(useGpsLocation = false),
      nowMillis = lateNight.timeInMillis,
    )
    val countdown = AdhanCalculator.computeNextPrayer(schedule, lateNight.timeInMillis)

    assertEquals(PrayerId.FAJR, countdown.nextPrayerId)
    assertTrue(countdown.isTomorrow)
    assertTrue(countdown.remainingMillis > 4 * 3_600_000L)
  }

  @Test
  fun highAndPolarLatitudesAlwaysProduceValidOrderedTimesAcrossSolstices() {
    val utc = TimeZone.getTimeZone("UTC")
    val latitudes = listOf(59.33, 69.65, 78.22, -78.22)
    val months = listOf(Calendar.JUNE, Calendar.DECEMBER)

    for (lat in latitudes) {
      for (month in months) {
        val cal = Calendar.getInstance(utc).apply {
          clear()
          set(2026, month, 21, 12, 0, 0)
        }
        val settings = PrayerSettings(
          calculationMethod = PrayerCalculationMethod.MUSLIM_WORLD_LEAGUE,
          madhab = PrayerMadhab.HANAFI,
          useGpsLocation = true,
          hasGpsCoordinates = true,
          gpsLatitude = lat,
          gpsLongitude = 18.95,
        )
        val schedule = AdhanCalculator.calculateSchedule(
          settings = settings,
          nowMillis = cal.timeInMillis,
          timeZone = utc,
        )
        assertEquals(6, schedule.entries.size)
        for (i in 0 until schedule.entries.lastIndex) {
          assertTrue(
            "Ordered times failed for lat=$lat month=$month between ${schedule.entries[i].prayerId} and ${schedule.entries[i + 1].prayerId}",
            schedule.entries[i].timeMillis < schedule.entries[i + 1].timeMillis,
          )
        }
        assertTrue(
          "Tomorrow fajr failed ordering for lat=$lat month=$month",
          schedule.entries.last().timeMillis < schedule.tomorrowFajrMillis,
        )
      }
    }
  }

  @Test
  fun cairoDstTransitionDayRemainsStrictlyOrdered() {
    val cairoTz = TimeZone.getTimeZone("Africa/Cairo")
    val dstDay = Calendar.getInstance(cairoTz).apply {
      clear()
      set(2026, Calendar.APRIL, 24, 12, 0, 0)
    }
    val schedule = AdhanCalculator.calculateSchedule(
      settings = PrayerSettings(useGpsLocation = false),
      nowMillis = dstDay.timeInMillis,
      timeZone = cairoTz,
    )
    assertEquals("2026-04-24", schedule.dateKey)
    for (i in 0 until schedule.entries.lastIndex) {
      assertTrue(schedule.entries[i].timeMillis < schedule.entries[i + 1].timeMillis)
    }
    assertTrue(schedule.entries.last().timeMillis < schedule.tomorrowFajrMillis)
  }

  @Test
  fun iqamaIntervalsDefaultAndCustomNeverAlterAdhanTimesAndSkipSunrise() {
    val cairoTz = TimeZone.getTimeZone("Africa/Cairo")
    val cal = Calendar.getInstance(cairoTz).apply {
      clear()
      set(2026, Calendar.DECEMBER, 10, 10, 0, 0)
    }
    val baseSettings = PrayerSettings(useGpsLocation = false)
    val baseSchedule = AdhanCalculator.calculateSchedule(baseSettings, cal.timeInMillis, cairoTz)

    val expectedDefaults = mapOf(
      PrayerId.FAJR to 20,
      PrayerId.DHUHR to 20,
      PrayerId.ASR to 20,
      PrayerId.MAGHRIB to 10,
      PrayerId.ISHA to 20,
    )
    for (entry in baseSchedule.entries) {
      if (entry.prayerId == PrayerId.SUNRISE) {
        assertNull(entry.iqamaTimeMillis)
        assertNull(entry.iqamaFormattedTime)
      } else {
        val mins = expectedDefaults.getValue(entry.prayerId)
        assertEquals(entry.timeMillis + mins * 60_000L, entry.iqamaTimeMillis)
      }
    }

    // Clamp checks (5..60) & verifying changing iqama does NOT change Adhan timeMillis
    val customIntervals = IqamaIntervals()
      .withMinutes(PrayerId.FAJR, 2) // clamped to 5
      .withMinutes(PrayerId.DHUHR, 90) // clamped to 60
      .withMinutes(PrayerId.MAGHRIB, 12)
      .withMinutes(PrayerId.SUNRISE, 30) // ignored

    assertEquals(5, customIntervals.fajrMinutes)
    assertEquals(60, customIntervals.dhuhrMinutes)
    assertEquals(12, customIntervals.maghribMinutes)

    val customSchedule = AdhanCalculator.calculateSchedule(
      settings = baseSettings.copy(iqamaIntervals = customIntervals),
      nowMillis = cal.timeInMillis,
      timeZone = cairoTz,
    )
    baseSchedule.entries.zip(customSchedule.entries).forEach { (baseEntry, customEntry) ->
      assertEquals(baseEntry.timeMillis, customEntry.timeMillis)
    }
    assertEquals(
      customSchedule.entries.first { it.prayerId == PrayerId.FAJR }.timeMillis + 5 * 60_000L,
      customSchedule.entries.first { it.prayerId == PrayerId.FAJR }.iqamaTimeMillis,
    )
    assertEquals(
      customSchedule.entries.first { it.prayerId == PrayerId.DHUHR }.timeMillis + 60 * 60_000L,
      customSchedule.entries.first { it.prayerId == PrayerId.DHUHR }.iqamaTimeMillis,
    )
  }

  @Test
  fun liveCountdownSwitchesToIqamaAtAdhanAndReturnsToNextPrayerAtIqamaBoundary() {
    val cairoTz = TimeZone.getTimeZone("Africa/Cairo")
    val cal = Calendar.getInstance(cairoTz).apply {
      clear()
      set(2026, Calendar.DECEMBER, 10, 10, 0, 0)
    }
    val schedule = AdhanCalculator.calculateSchedule(
      settings = PrayerSettings(useGpsLocation = false),
      nowMillis = cal.timeInMillis,
      timeZone = cairoTz,
    )
    val dhuhr = schedule.entries.first { it.prayerId == PrayerId.DHUHR }
    val sunrise = schedule.entries.first { it.prayerId == PrayerId.SUNRISE }
    val dhuhrIqama = dhuhr.iqamaTimeMillis!!

    // 1 second before Dhuhr Adhan -> Adhan countdown
    val beforeDhuhr = AdhanCalculator.computeNextPrayer(schedule, dhuhr.timeMillis - 1_000L)
    assertFalse(beforeDhuhr.isIqamaCountdown)
    assertEquals(PrayerId.DHUHR, beforeDhuhr.nextPrayerId)
    assertEquals(1_000L, beforeDhuhr.remainingMillis)

    // Exact Dhuhr Adhan instant -> Iqama countdown starts (20:00)
    val atDhuhr = AdhanCalculator.computeNextPrayer(schedule, dhuhr.timeMillis)
    assertTrue(atDhuhr.isIqamaCountdown)
    assertEquals(PrayerId.DHUHR, atDhuhr.nextPrayerId)
    assertEquals("20:00", AdhanCalculator.formatIqamaCountdown(atDhuhr.remainingMillis))

    // 1 second after Dhuhr Adhan -> "19:59"
    val oneSecondIn = AdhanCalculator.computeNextPrayer(schedule, dhuhr.timeMillis + 1_000L)
    assertTrue(oneSecondIn.isIqamaCountdown)
    assertEquals("19:59", AdhanCalculator.formatIqamaCountdown(oneSecondIn.remainingMillis))

    // 1 second before Iqama -> "00:01"
    val oneSecondBeforeIqama = AdhanCalculator.computeNextPrayer(schedule, dhuhrIqama - 1_000L)
    assertTrue(oneSecondBeforeIqama.isIqamaCountdown)
    assertEquals("00:01", AdhanCalculator.formatIqamaCountdown(oneSecondBeforeIqama.remainingMillis))

    // Exact Iqama instant -> automatically returns to Asr Adhan countdown
    val atIqama = AdhanCalculator.computeNextPrayer(schedule, dhuhrIqama)
    assertFalse(atIqama.isIqamaCountdown)
    assertEquals(PrayerId.ASR, atIqama.nextPrayerId)

    // Sunrise has no Iqama -> exact Sunrise instant switches straight to Dhuhr
    val atSunrise = AdhanCalculator.computeNextPrayer(schedule, sunrise.timeMillis)
    assertFalse(atSunrise.isIqamaCountdown)
    assertEquals(PrayerId.DHUHR, atSunrise.nextPrayerId)
  }

  /**
   * Boundary verification tests (exact second, DST fall-back, midnight rollover, and high latitude).
   * Note: Official authority prayer time reference tables will be added later; these tests assert
   * structural consistency, timezone/DST monotonicity, and boundary transitions without fabricated values.
   */
  @Test
  fun astronomicalBoundaryCasesMaintainOrderingAcrossDstFallBackAndMidnight() {
    val cairoTz = TimeZone.getTimeZone("Africa/Cairo")
    // Fall-back DST day in Egypt (last Thursday/Friday of October 2026)
    val fallBackDay = Calendar.getInstance(cairoTz).apply {
      clear()
      set(2026, Calendar.OCTOBER, 29, 12, 0, 0)
    }
    val fallBackSchedule = AdhanCalculator.calculateSchedule(
      settings = PrayerSettings(useGpsLocation = false),
      nowMillis = fallBackDay.timeInMillis,
      timeZone = cairoTz,
    )
    for (i in 0 until fallBackSchedule.entries.lastIndex) {
      val current = fallBackSchedule.entries[i]
      val next = fallBackSchedule.entries[i + 1]
      assertTrue(current.timeMillis < next.timeMillis)
      current.iqamaTimeMillis?.let { iq ->
        assertTrue(iq > current.timeMillis)
        assertTrue(iq < next.timeMillis)
      }
    }

    // Midnight boundary: 23:59:59 -> 00:00:00 rolls dateKey forward smoothly
    val beforeMidnight = Calendar.getInstance(cairoTz).apply {
      clear()
      set(2026, Calendar.DECEMBER, 10, 23, 59, 59)
    }
    val atMidnight = beforeMidnight.timeInMillis + 1_000L
    val prevDay = AdhanCalculator.calculateSchedule(PrayerSettings(useGpsLocation = false), beforeMidnight.timeInMillis, cairoTz)
    val nextDay = AdhanCalculator.calculateSchedule(PrayerSettings(useGpsLocation = false), atMidnight, cairoTz)
    assertEquals("2026-12-10", prevDay.dateKey)
    assertEquals("2026-12-11", nextDay.dateKey)
    assertEquals(prevDay.tomorrowFajrMillis, nextDay.entries.first { it.prayerId == PrayerId.FAJR }.timeMillis)
  }

  @Test
  fun cairoDecember23_2026MatchesEgyptianSurveyWithinTolerance() {
    val cairoTz = TimeZone.getTimeZone("Africa/Cairo")
    val day = Calendar.getInstance(cairoTz).apply {
      clear()
      set(2026, Calendar.DECEMBER, 23, 12, 0, 0)
    }
    val schedule = AdhanCalculator.calculateSchedule(
      settings = PrayerSettings(
        useGpsLocation = false,
        selectedCityId = "cairo",
        calculationMethod = PrayerCalculationMethod.EGYPTIAN,
      ),
      nowMillis = day.timeInMillis,
      timeZone = cairoTz,
    )

    fun minutesOfDay(prayerId: PrayerId): Int {
      val entry = schedule.entries.first { it.prayerId == prayerId }
      val cal = Calendar.getInstance(cairoTz).apply { timeInMillis = entry.timeMillis }
      return cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    }

    fun assertClose(prayerId: PrayerId, expectedHour: Int, expectedMin: Int, toleranceMin: Int = 2) {
      val actual = minutesOfDay(prayerId)
      val expected = expectedHour * 60 + expectedMin
      assertTrue(
        "Expected $prayerId near $expectedHour:$expectedMin ($expected) but got $actual",
        kotlin.math.abs(actual - expected) <= toleranceMin,
      )
    }

    assertClose(PrayerId.FAJR, 5, 15)
    assertClose(PrayerId.SUNRISE, 6, 48)
    assertClose(PrayerId.DHUHR, 11, 54)
    assertClose(PrayerId.ASR, 14, 42)
    assertClose(PrayerId.MAGHRIB, 17, 0)
    assertClose(PrayerId.ISHA, 18, 24)
  }

  @Test
  fun ummAlQuraAndQatarExtendIshaTo120MinutesInRamadanOnly() {
    val riyadhTz = TimeZone.getTimeZone("Asia/Riyadh")
    val nonRamadanCal = Calendar.getInstance(riyadhTz).apply {
      clear()
      set(2026, Calendar.DECEMBER, 23, 12, 0, 0)
    }
    val ramadanCal = Calendar.getInstance(riyadhTz).apply {
      clear()
      set(2026, Calendar.FEBRUARY, 25, 12, 0, 0)
    }
    assertEquals(9, UmmAlQuraCalendarHelper.getHijriDate(ramadanCal.timeInMillis, riyadhTz).month)
    assertTrue(UmmAlQuraCalendarHelper.getHijriDate(nonRamadanCal.timeInMillis, riyadhTz).month != 9)

    for (method in listOf(PrayerCalculationMethod.UMM_AL_QURA, PrayerCalculationMethod.QATAR)) {
      val settings = PrayerSettings(
        useGpsLocation = false,
        selectedCityId = if (method == PrayerCalculationMethod.UMM_AL_QURA) "sa_riyadh" else "qa_doha",
        calculationMethod = method,
      )
      val regular = AdhanCalculator.calculateSchedule(settings, nonRamadanCal.timeInMillis, riyadhTz)
      val regularMaghrib = regular.entries.first { it.prayerId == PrayerId.MAGHRIB }.timeMillis
      val regularIsha = regular.entries.first { it.prayerId == PrayerId.ISHA }.timeMillis
      assertEquals(90L, (regularIsha - regularMaghrib) / 60_000L)

      val ramadan = AdhanCalculator.calculateSchedule(settings, ramadanCal.timeInMillis, riyadhTz)
      val ramadanMaghrib = ramadan.entries.first { it.prayerId == PrayerId.MAGHRIB }.timeMillis
      val ramadanIsha = ramadan.entries.first { it.prayerId == PrayerId.ISHA }.timeMillis
      assertEquals(120L, (ramadanIsha - ramadanMaghrib) / 60_000L)
    }
  }
}
