package com.example

import com.example.model.NotificationSettings
import com.example.model.NotificationType
import com.example.model.PrayerCalculationMethod
import com.example.model.PrayerCountry
import com.example.model.PrayerId
import com.example.model.PrayerSettings
import com.example.util.AdhanCalculator
import com.example.util.NotificationPlanner
import com.example.util.UmmAlQuraCalendarHelper
import java.util.Calendar
import java.util.TimeZone
import com.example.notifications.NotificationScheduler
import com.example.viewmodel.selectCityForPrayerSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationPlannerTest {

  private val cairoTz = TimeZone.getTimeZone("Africa/Cairo")
  private val defaultPrayerSettings = PrayerSettings(
    selectedCountry = PrayerCountry.EGYPT,
    calculationMethod = PrayerCalculationMethod.EGYPTIAN,
    selectedCityId = "cairo",
    useGpsLocation = false,
  )

  @Test
  fun schedulesAllSevenDaysAndEightTypesWithExactOffsets() {
    // 2026-12-10 00:05 Cairo time (Thursday) -> captures full 7 days Thu..Wed (includes Fri, Sun, Wed)
    val startCal = Calendar.getInstance(cairoTz).apply {
      clear()
      set(2026, Calendar.DECEMBER, 10, 0, 5, 0)
    }
    val specs = NotificationPlanner.build7DaySchedule(
      prayerSettings = defaultPrayerSettings,
      notificationSettings = NotificationSettings(),
      nowMillis = startCal.timeInMillis,
      timeZone = cairoTz,
    )

    assertTrue(specs.isNotEmpty())
    val firstDay = AdhanCalculator.calculateSchedule(defaultPrayerSettings, startCal.timeInMillis, cairoTz)
    val dhuhrTime = firstDay.entries.first { it.prayerId == PrayerId.DHUHR }.timeMillis
    val fajrTime = firstDay.entries.first { it.prayerId == PrayerId.FAJR }.timeMillis
    val sunriseTime = firstDay.entries.first { it.prayerId == PrayerId.SUNRISE }.timeMillis
    val asrTime = firstDay.entries.first { it.prayerId == PrayerId.ASR }.timeMillis
    val ishaTime = firstDay.entries.first { it.prayerId == PrayerId.ISHA }.timeMillis

    // Pre-prayer (-10m), Adhan (exact), After-prayer (+10m) only for the 5 daily prayers (7 * 5 = 35 each)
    assertEquals(35, specs.count { it.type == NotificationType.PRE_PRAYER })
    assertEquals(35, specs.count { it.type == NotificationType.ADHAN })
    assertEquals(35, specs.count { it.type == NotificationType.AFTER_PRAYER })

    // Never schedule Sunrise as a prayer alert
    assertFalse(specs.any { it.body.contains("الشروق") })

    // Verify exact timing and Arabic text on Dhuhr
    val preDhuhr = specs.first { it.type == NotificationType.PRE_PRAYER && it.triggerAtMillis == dhuhrTime - 10 * 60_000L }
    assertTrue(preDhuhr.body.contains("الظهر"))
    assertTrue(preDhuhr.body.contains("10"))

    val adhanDhuhr = specs.first { it.type == NotificationType.ADHAN && it.triggerAtMillis == dhuhrTime }
    assertTrue(adhanDhuhr.body.contains("الظهر"))

    val afterDhuhr = specs.first { it.type == NotificationType.AFTER_PRAYER && it.triggerAtMillis == dhuhrTime + 10 * 60_000L }
    assertEquals("after_prayer", afterDhuhr.targetCategoryId)

    // Morning adhkar = Fajr + 30m and strictly before Sunrise
    val morning = specs.first { it.type == NotificationType.MORNING_ADHKAR }
    assertEquals(fajrTime + 30 * 60_000L, morning.triggerAtMillis)
    assertTrue(morning.triggerAtMillis < sunriseTime)
    assertEquals("morning", morning.targetCategoryId)

    // Evening adhkar = Asr + 45m -> opens evening
    val evening = specs.first { it.type == NotificationType.EVENING_ADHKAR }
    assertEquals(asrTime + 45 * 60_000L, evening.triggerAtMillis)
    assertEquals("evening", evening.targetCategoryId)

    // Sleep adhkar = Isha + 45m -> opens sleep
    val sleep = specs.first { it.type == NotificationType.SLEEP_ADHKAR }
    assertEquals(ishaTime + 45 * 60_000L, sleep.triggerAtMillis)
    assertEquals("sleep", sleep.targetCategoryId)

    // Friday Kahf scheduled once in a 7-day window
    val friday = specs.filter { it.type == NotificationType.FRIDAY_KAHF }
    assertEquals(1, friday.size)
    assertTrue(friday.first().body.contains("الكهف"))

    // Fasting reminders present (Sunday & Wednesday + any White Days eve in window)
    val fasting = specs.filter { it.type == NotificationType.FASTING }
    assertTrue(fasting.size >= 2)
    assertEquals("hajj_fasting", fasting.first().targetCategoryId)
  }

  @Test
  fun skipsMorningAdhkarWhenFajrPlus30MinutesReachesOrPassesSunrise() {
    // High-latitude summer where Fajr..Sunrise can be short
    val stockholmTz = TimeZone.getTimeZone("Europe/Stockholm")
    val juneCal = Calendar.getInstance(stockholmTz).apply {
      clear()
      set(2026, Calendar.JUNE, 21, 0, 5, 0)
    }
    val highLatSettings = PrayerSettings(
      selectedCountry = PrayerCountry.EGYPT,
      calculationMethod = PrayerCalculationMethod.MUSLIM_WORLD_LEAGUE,
      selectedCityId = "cairo",
      useGpsLocation = true,
      hasGpsCoordinates = true,
      gpsLatitude = 59.33,
      gpsLongitude = 18.06,
    )
    val schedule = AdhanCalculator.calculateSchedule(highLatSettings, juneCal.timeInMillis, stockholmTz)
    val fajr = schedule.entries.first { it.prayerId == PrayerId.FAJR }.timeMillis
    val sunrise = schedule.entries.first { it.prayerId == PrayerId.SUNRISE }.timeMillis

    val specs = NotificationPlanner.build7DaySchedule(
      prayerSettings = highLatSettings,
      notificationSettings = NotificationSettings(
        prePrayerEnabled = false,
        adhanEnabled = false,
        afterPrayerEnabled = false,
        morningAdhkarEnabled = true,
        eveningAdhkarEnabled = false,
        sleepAdhkarEnabled = false,
        fridayKahfEnabled = false,
        fastingEnabled = false,
      ),
      nowMillis = juneCal.timeInMillis,
      timeZone = stockholmTz,
    )

    // Every scheduled morning adhkar must satisfy trigger < day's sunrise
    if (fajr + 30 * 60_000L >= sunrise) {
      assertFalse(specs.any { it.triggerAtMillis == fajr + 30 * 60_000L })
    }
    for (spec in specs) {
      val daySchedule = AdhanCalculator.calculateSchedule(highLatSettings, spec.triggerAtMillis, stockholmTz)
      val daySunrise = daySchedule.entries.first { it.prayerId == PrayerId.SUNRISE }.timeMillis
      assertTrue(spec.triggerAtMillis < daySunrise)
    }
  }

  @Test
  fun fastingCoversHijri12To14EveningsViaUmmAlQura() {
    // Verify UmmAlQuraCalendarHelper finds valid Hijri days 12, 13, 14 in a 35-day span and planner triggers them
    val startCal = Calendar.getInstance(cairoTz).apply {
      clear()
      set(2026, Calendar.DECEMBER, 10, 0, 5, 0)
    }
    var found12 = false
    var found13 = false
    var found14 = false
    var sample13TimeMillis = 0L

    for (day in 0 until 35) {
      val c = (startCal.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, day) }
      val hijri = UmmAlQuraCalendarHelper.getHijriDate(c.timeInMillis, cairoTz)
      when (hijri.day) {
        12 -> found12 = true
        13 -> {
          found13 = true
          sample13TimeMillis = c.timeInMillis
        }
        14 -> found14 = true
      }
    }
    assertTrue(found12 && found13 && found14)

    val specs = NotificationPlanner.build7DaySchedule(
      prayerSettings = defaultPrayerSettings,
      notificationSettings = NotificationSettings(
        prePrayerEnabled = false,
        adhanEnabled = false,
        afterPrayerEnabled = false,
        morningAdhkarEnabled = false,
        eveningAdhkarEnabled = false,
        sleepAdhkarEnabled = false,
        fridayKahfEnabled = false,
        fastingEnabled = true,
      ),
      nowMillis = sample13TimeMillis,
      timeZone = cairoTz,
    )
    assertTrue(specs.any { it.body.contains("الأيام البيض") })
  }

  @Test
  fun disablingAnyNotificationTypeExcludesItFromSchedule() {
    val startCal = Calendar.getInstance(cairoTz).apply {
      clear()
      set(2026, Calendar.DECEMBER, 10, 0, 5, 0)
    }
    val specs = NotificationPlanner.build7DaySchedule(
      prayerSettings = defaultPrayerSettings,
      notificationSettings = NotificationSettings(
        prePrayerEnabled = false,
        adhanEnabled = true,
        afterPrayerEnabled = false,
        morningAdhkarEnabled = false,
        eveningAdhkarEnabled = true,
        sleepAdhkarEnabled = false,
        fridayKahfEnabled = false,
        fastingEnabled = false,
      ),
      nowMillis = startCal.timeInMillis,
      timeZone = cairoTz,
    )

    assertTrue(specs.all { it.type == NotificationType.ADHAN || it.type == NotificationType.EVENING_ADHKAR })
    assertEquals(35, specs.count { it.type == NotificationType.ADHAN })
    assertEquals(7, specs.count { it.type == NotificationType.EVENING_ADHKAR })
  }

  @Test
  fun schedulingUsesExactWhenPermittedAndFallsBackWithoutCrashWhenUnavailable() {
    val targetMillis = 1_800_000_000_000L

    // Case 1: exact alarm permitted -> calls scheduleExact only
    var exactCalled = 0
    var fallbackCalled = 0
    val exactResult = NotificationScheduler.scheduleAlarmWithExactCheck(
      triggerAtMillis = targetMillis,
      canScheduleExact = { true },
      scheduleExact = { exactCalled++ },
      scheduleFallback = { fallbackCalled++ },
    )
    assertTrue(exactResult)
    assertEquals(1, exactCalled)
    assertEquals(0, fallbackCalled)

    // Case 2: exact alarm unavailable -> calls scheduleFallback without exception
    exactCalled = 0
    fallbackCalled = 0
    val fallbackResult = NotificationScheduler.scheduleAlarmWithExactCheck(
      triggerAtMillis = targetMillis,
      canScheduleExact = { false },
      scheduleExact = { exactCalled++ },
      scheduleFallback = { fallbackCalled++ },
    )
    assertFalse(fallbackResult)
    assertEquals(0, exactCalled)
    assertEquals(1, fallbackCalled)

    // Case 3: SecurityException thrown on exact attempt -> falls back cleanly without crash
    fallbackCalled = 0
    val securityFallbackResult = NotificationScheduler.scheduleAlarmWithExactCheck(
      triggerAtMillis = targetMillis,
      canScheduleExact = { true },
      scheduleExact = { throw SecurityException("Exact alarm revoked") },
      scheduleFallback = { fallbackCalled++ },
    )
    assertFalse(securityFallbackResult)
    assertEquals(1, fallbackCalled)
  }

  @Test
  fun test5_manualCitySelectionGeneratesSevenDayNotificationSchedule() {
    val updatedSettings = selectCityForPrayerSettings(
      current = PrayerSettings(useGpsLocation = true, selectedCityId = "cairo"),
      cityId = "sa_riyadh",
    )
    assertFalse(updatedSettings.useGpsLocation)
    assertEquals("sa_riyadh", updatedSettings.selectedCityId)
    assertEquals(PrayerCountry.SAUDI_ARABIA, updatedSettings.selectedCountry)
    assertTrue(updatedSettings.hasPromptedLocationPermission)

    val riyadhTz = updatedSettings.resolvedTimeZone()
    val startCal = Calendar.getInstance(riyadhTz).apply {
      clear()
      set(2026, Calendar.DECEMBER, 10, 0, 5, 0)
    }
    val specs = NotificationPlanner.build7DaySchedule(
      prayerSettings = updatedSettings,
      notificationSettings = NotificationSettings(),
      nowMillis = startCal.timeInMillis,
      timeZone = riyadhTz,
    )

    assertEquals(35, specs.count { it.type == NotificationType.PRE_PRAYER })
    assertEquals(35, specs.count { it.type == NotificationType.ADHAN })
    assertEquals(35, specs.count { it.type == NotificationType.AFTER_PRAYER })
    assertEquals(7, specs.count { it.type == NotificationType.MORNING_ADHKAR })
    assertEquals(7, specs.count { it.type == NotificationType.EVENING_ADHKAR })
    assertEquals(7, specs.count { it.type == NotificationType.SLEEP_ADHKAR })
    assertEquals(1, specs.count { it.type == NotificationType.FRIDAY_KAHF })
    assertTrue(specs.count { it.type == NotificationType.FASTING } >= 2)
  }

  @Test
  fun afterPrayerSpecsIncludeTargetCycleKeyAndFridayJumuahTitle() {
    // 2026-12-10 00:05 Thu -> covers Friday 2026-12-11
    val startCal = Calendar.getInstance(cairoTz).apply {
      clear()
      set(2026, Calendar.DECEMBER, 10, 0, 5, 0)
    }
    val specs = NotificationPlanner.build7DaySchedule(
      prayerSettings = defaultPrayerSettings,
      notificationSettings = NotificationSettings(),
      nowMillis = startCal.timeInMillis,
      timeZone = cairoTz,
    )

    val afterPrayerSpecs = specs.filter { it.type == NotificationType.AFTER_PRAYER }
    assertEquals(35, afterPrayerSpecs.size)
    assertTrue(afterPrayerSpecs.all { !it.targetCycleKey.isNullOrBlank() })

    val fridayAfterDhuhr = afterPrayerSpecs.first { it.targetCycleKey == "2026-12-11:dhuhr" }
    assertEquals("أذكار بعد صلاة الجمعة", fridayAfterDhuhr.title)
    assertEquals("after_prayer", fridayAfterDhuhr.targetCategoryId)

    val thursdayAfterDhuhr = afterPrayerSpecs.first { it.targetCycleKey == "2026-12-10:dhuhr" }
    assertEquals("أذكار بعد صلاة الظهر", thursdayAfterDhuhr.title)
  }
}
