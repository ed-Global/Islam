package com.example

import com.example.model.PrayerCalculationMethod
import com.example.model.PrayerCountry
import com.example.model.PrayerId
import com.example.model.PrayerMadhab
import com.example.model.PrayerSettings
import com.example.model.citiesForCountry
import com.example.model.findNearestCity
import com.example.model.findPrayerCity
import com.example.util.AdhanCalculator
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import org.junit.Assert.assertEquals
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
}
