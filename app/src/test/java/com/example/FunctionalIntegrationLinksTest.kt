package com.example

import com.example.audio.QuranAudioLogic
import com.example.audio.QuranQueueManager
import com.example.audio.QuranQueueMode
import com.example.audio.QuranQueueState
import com.example.model.DefaultObligatoryPrayerIds
import com.example.model.IqamaIntervals
import com.example.model.KhatmahPersistedState
import com.example.model.KhatmahStartType
import com.example.model.KhatmahStatus
import com.example.model.KhatmahType
import com.example.model.NotificationSettings
import com.example.model.NotificationType
import com.example.model.PrayerCalculationMethod
import com.example.model.PrayerCountry
import com.example.model.PrayerId
import com.example.model.PrayerMadhab
import com.example.model.PrayerSettings
import com.example.model.WhatsNewReleases
import com.example.security.IntentSecurityHelper
import com.example.model.DailyTasksLogic
import com.example.util.AdhanCalculator
import com.example.util.AfterPrayerCycleHelper
import com.example.util.KhatmahPlanner
import com.example.util.NotificationPlanner
import java.io.File
import java.util.Calendar
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FunctionalIntegrationLinksTest {

  private fun cairoSettings(
    country: PrayerCountry = PrayerCountry.EGYPT,
    method: PrayerCalculationMethod = country.defaultMethod,
    madhab: PrayerMadhab = PrayerMadhab.SHAFI,
    cityId: String = country.defaultCityId,
    iqamaIntervals: IqamaIntervals = IqamaIntervals(),
  ) = PrayerSettings(
    selectedCountry = country,
    calculationMethod = method,
    isMethodManuallyOverridden = method != country.defaultMethod,
    madhab = madhab,
    selectedCityId = cityId,
    useGpsLocation = false,
    hasGpsCoordinates = false,
    iqamaIntervals = iqamaIntervals,
  )

  private fun epochInTz(tzId: String, year: Int, month1: Int, day: Int, hour: Int, minute: Int): Long {
    val tz = TimeZone.getTimeZone(tzId)
    return Calendar.getInstance(tz).apply {
      clear()
      set(Calendar.YEAR, year)
      set(Calendar.MONTH, month1 - 1)
      set(Calendar.DAY_OF_MONTH, day)
      set(Calendar.HOUR_OF_DAY, hour)
      set(Calendar.MINUTE, minute)
      set(Calendar.SECOND, 0)
      set(Calendar.MILLISECOND, 0)
    }.timeInMillis
  }

  private fun allDisabledNotifications() = NotificationSettings(
    prePrayerEnabled = false,
    adhanEnabled = false,
    iqamaEnabled = false,
    adhanPrayers = emptySet(),
    iqamaPrayers = emptySet(),
    afterPrayerEnabled = false,
    morningAdhkarEnabled = false,
    eveningAdhkarEnabled = false,
    sleepAdhkarEnabled = false,
    fridayKahfEnabled = false,
    fastingEnabled = false,
  )

  @Test
  fun everyNotificationTypeSchedulesWhenEnabledCancelsWhenDisabledAndUsesValidDestination() {
    val settings = cairoSettings()
    val now = epochInTz("Africa/Cairo", 2026, 12, 10, 0, 10)
    val allOff = allDisabledNotifications()
    assertTrue(NotificationPlanner.build7DaySchedule(settings, allOff, nowMillis = now).isEmpty())

    val fullOn = allOff.copy(
      prePrayerEnabled = true,
      adhanEnabled = true,
      iqamaEnabled = true,
      adhanPrayers = DefaultObligatoryPrayerIds,
      iqamaPrayers = DefaultObligatoryPrayerIds,
      afterPrayerEnabled = true,
      morningAdhkarEnabled = true,
      eveningAdhkarEnabled = true,
      sleepAdhkarEnabled = true,
      fridayKahfEnabled = true,
      fastingEnabled = true,
    )
    val fullSchedule = NotificationPlanner.build7DaySchedule(settings, fullOn, nowMillis = now)
    val scheduledTypes = fullSchedule.map { it.type }.toSet()
    assertEquals(NotificationType.entries.toSet(), scheduledTypes)

    val adhkarCategoryIds = loadAdhkarCategoryIdsIfAvailable()
    fullSchedule.forEach { spec ->
      assertTrue(
        "Unexpected tab '${spec.targetTab}' for ${spec.type}",
        spec.targetTab in IntentSecurityHelper.ALLOWED_NOTIFICATION_TABS,
      )
      if (!spec.targetCategoryId.isNullOrBlank() && adhkarCategoryIds.isNotEmpty()) {
        assertTrue(
          "Unknown adhkar category '${spec.targetCategoryId}' for ${spec.type}",
          spec.targetCategoryId in adhkarCategoryIds,
        )
      }
      if (spec.type == NotificationType.AFTER_PRAYER) {
        assertNotNull(spec.targetCycleKey)
        assertNotNull(AfterPrayerCycleHelper.parseCycleKey(spec.targetCycleKey, settings.resolvedTimeZone()))
      }
    }

    // Disabling each individual notification setting removes only that type from the schedule
    for (type in NotificationType.entries) {
      val singleOff = when (type) {
        NotificationType.PRE_PRAYER -> fullOn.copy(prePrayerEnabled = false)
        NotificationType.ADHAN -> fullOn.copy(adhanEnabled = false)
        NotificationType.IQAMA -> fullOn.copy(iqamaEnabled = false)
        NotificationType.AFTER_PRAYER -> fullOn.copy(afterPrayerEnabled = false)
        NotificationType.MORNING_ADHKAR -> fullOn.copy(morningAdhkarEnabled = false)
        NotificationType.EVENING_ADHKAR -> fullOn.copy(eveningAdhkarEnabled = false)
        NotificationType.SLEEP_ADHKAR -> fullOn.copy(sleepAdhkarEnabled = false)
        NotificationType.FRIDAY_KAHF -> fullOn.copy(fridayKahfEnabled = false)
        NotificationType.FASTING -> fullOn.copy(fastingEnabled = false)
      }
      val reduced = NotificationPlanner.build7DaySchedule(settings, singleOff, nowMillis = now)
      assertFalse("Type $type should be removed when disabled", reduced.any { it.type == type })
      assertTrue(reduced.isNotEmpty())
    }
  }

  @Test
  fun prayerLocationMethodMadhabAndIqamaChangesUpdateScheduledTriggerTimes() {
    val now = epochInTz("Africa/Cairo", 2026, 12, 10, 0, 10)
    val notifs = allDisabledNotifications().copy(
      adhanEnabled = true,
      iqamaEnabled = true,
      adhanPrayers = DefaultObligatoryPrayerIds,
      iqamaPrayers = DefaultObligatoryPrayerIds,
    )

    val cairoBase = cairoSettings(country = PrayerCountry.EGYPT, cityId = "cairo")
    val aswan = cairoSettings(country = PrayerCountry.EGYPT, cityId = "aswan")
    val mwl = cairoSettings(method = PrayerCalculationMethod.MUSLIM_WORLD_LEAGUE)
    val hanafi = cairoSettings(madhab = PrayerMadhab.HANAFI)
    val customIqama = cairoSettings(iqamaIntervals = IqamaIntervals(fajrMinutes = 30))

    val baseSchedule = NotificationPlanner.build7DaySchedule(cairoBase, notifs, nowMillis = now)
    val aswanSchedule = NotificationPlanner.build7DaySchedule(aswan, notifs, nowMillis = now)
    val mwlSchedule = NotificationPlanner.build7DaySchedule(mwl, notifs, nowMillis = now)
    val hanafiSchedule = NotificationPlanner.build7DaySchedule(hanafi, notifs, nowMillis = now)
    val iqamaSchedule = NotificationPlanner.build7DaySchedule(customIqama, notifs, nowMillis = now)

    val baseFajrAdhan = baseSchedule.first { it.type == NotificationType.ADHAN && it.targetPrayerId == PrayerId.FAJR }.triggerAtMillis
    val aswanFajrAdhan = aswanSchedule.first { it.type == NotificationType.ADHAN && it.targetPrayerId == PrayerId.FAJR }.triggerAtMillis
    val mwlFajrAdhan = mwlSchedule.first { it.type == NotificationType.ADHAN && it.targetPrayerId == PrayerId.FAJR }.triggerAtMillis
    assertNotEquals(baseFajrAdhan, aswanFajrAdhan)
    assertNotEquals(baseFajrAdhan, mwlFajrAdhan)

    val baseAsrAdhan = baseSchedule.first { it.type == NotificationType.ADHAN && it.targetPrayerId == PrayerId.ASR }.triggerAtMillis
    val hanafiAsrAdhan = hanafiSchedule.first { it.type == NotificationType.ADHAN && it.targetPrayerId == PrayerId.ASR }.triggerAtMillis
    assertTrue("Hanafi Asr must be later than Shafi Asr", hanafiAsrAdhan > baseAsrAdhan)

    val baseFajrIqama = baseSchedule.first { it.type == NotificationType.IQAMA && it.targetPrayerId == PrayerId.FAJR }.triggerAtMillis
    val customFajrIqama = iqamaSchedule.first { it.type == NotificationType.IQAMA && it.targetPrayerId == PrayerId.FAJR }.triggerAtMillis
    assertEquals(30 * 60_000L, customFajrIqama - baseFajrAdhan)
    assertNotEquals(baseFajrIqama, customFajrIqama)
  }

  @Test
  fun dailyTasksAndAfterPrayerShareFajrDayBoundaryAndResetClearsActiveFajrDay() {
    val settings = cairoSettings()
    val tz = settings.resolvedTimeZone()
    val preFajr = epochInTz("Africa/Cairo", 2026, 12, 11, 2, 15)
    val prayerSchedule = AdhanCalculator.calculateSchedule(settings, nowMillis = preFajr, timeZone = tz)
    val todayFajrMillis = prayerSchedule.entries.first { it.prayerId == PrayerId.FAJR }.timeMillis

    val tasksDayKey = DailyTasksLogic.resolveFajrDayKey(preFajr, todayFajrMillis, tz)
    val cycle = AfterPrayerCycleHelper.resolveCurrentCycle(settings, nowMillis = preFajr, timeZone = tz)

    assertEquals("2026-12-10", tasksDayKey)
    assertEquals(tasksDayKey, cycle.cycleDateKey)
    assertEquals(PrayerId.ISHA, cycle.prayerId)

    // Regression: resetting today's adhkar between 00:00 and Fajr must clear ALL cycles of the
    // active Fajr-day (2026-12-10:fajr..isha) as well as any calendar-day key (2026-12-11:*),
    // while keeping older history (2026-12-09:*).
    val afterMidnightCalendarDay = "2026-12-11"
    assertFalse(
      AfterPrayerCycleHelper.shouldKeepCycleOnDailyReset(
        cycleKey = "2026-12-10:isha",
        activeCycleKey = cycle.cycleKey,
        todayDateKey = afterMidnightCalendarDay,
        activeCycleDateKey = cycle.cycleDateKey,
      ),
    )
    assertFalse(
      AfterPrayerCycleHelper.shouldKeepCycleOnDailyReset(
        cycleKey = "2026-12-10:fajr",
        activeCycleKey = cycle.cycleKey,
        todayDateKey = afterMidnightCalendarDay,
        activeCycleDateKey = cycle.cycleDateKey,
      ),
    )
    assertFalse(
      AfterPrayerCycleHelper.shouldKeepCycleOnDailyReset(
        cycleKey = "2026-12-11:fajr",
        activeCycleKey = cycle.cycleKey,
        todayDateKey = afterMidnightCalendarDay,
        activeCycleDateKey = cycle.cycleDateKey,
      ),
    )
    assertTrue(
      AfterPrayerCycleHelper.shouldKeepCycleOnDailyReset(
        cycleKey = "2026-12-09:isha",
        activeCycleKey = cycle.cycleKey,
        todayDateKey = afterMidnightCalendarDay,
        activeCycleDateKey = cycle.cycleDateKey,
      ),
    )
  }

  @Test
  fun khatmahWirdCheckIsIdempotentUndoRestoresPauseHidesEditUpdatesAnd604Completes() {
    val start = KhatmahPlanner.createNewKhatmah(
      existing = KhatmahPersistedState(),
      id = "k_test",
      type = KhatmahType.FIXED_DURATION,
      startType = KhatmahStartType.AL_FATIHAH,
      startSurahId = 1,
      startPage = 1,
      totalDays = 30,
      openPagesPerDay = 20,
      todayDateKey = "2026-12-10",
    )
    val initialSummary = KhatmahPlanner.computeTodaySummary(start, "2026-12-10")
    assertTrue(initialSummary.isActive)
    assertEquals(21, initialSummary.targetPagesToday) // ceil(604 / 30) = 21

    // Check advances position; double check is idempotent
    val checkedOnce = KhatmahPlanner.toggleTodayWird(start, "2026-12-10", checked = true)
    assertEquals(21, checkedOnce.pagesCompleted)
    val checkedTwice = KhatmahPlanner.toggleTodayWird(checkedOnce, "2026-12-10", checked = true)
    assertEquals(21, checkedTwice.pagesCompleted)

    // Undo restores exact prior snapshot
    val undone = KhatmahPlanner.toggleTodayWird(checkedTwice, "2026-12-10", checked = false)
    assertEquals(0, undone.pagesCompleted)
    assertNull(undone.todayCheckSnapshot)

    // Edit updates target immediately
    val edited = KhatmahPlanner.changeOpenPagesPerDay(undone, newPagesPerDay = 10)
    assertEquals(10, KhatmahPlanner.computeTodaySummary(edited, "2026-12-10").targetPagesToday)

    // Pause hides active wird summary and blocks check
    val paused = KhatmahPlanner.setPaused(edited, paused = true)
    assertFalse(KhatmahPlanner.computeTodaySummary(paused, "2026-12-10").isActive)
    assertEquals(0, KhatmahPlanner.toggleTodayWird(paused, "2026-12-10", checked = true).pagesCompleted)

    // Reaching page 604 marks Khatmah COMPLETED
    val completed = KhatmahPlanner.setReachedPage(edited, reachedPage = 604, todayDateKey = "2026-12-10")
    assertEquals(KhatmahStatus.COMPLETED, completed.status)
    assertEquals(604, completed.pagesCompleted)
  }

  @Test
  fun queueModesPrevNextAutoAdvanceRepeatSleepAndOfflineFilteringWorkTogether() {
    val customState = QuranQueueState(
      mode = QuranQueueMode.CUSTOM,
      customOrder = listOf(18, 36, 55, 67) + (1..114).filter { it !in setOf(18, 36, 55, 67) },
      excludedSurahs = setOf(55),
    )
    assertEquals(18, customState.effectiveOrder()[0])
    assertEquals(36, customState.effectiveOrder()[1])
    assertEquals(67, customState.effectiveOrder()[2])

    // Auto-advance moves to next non-excluded surah
    val next = QuranQueueManager.resolveNext(
      state = customState,
      currentSurahId = 36,
      manual = false,
      autoAdvanceEnabled = true,
      repeatAll = false,
      repeatSingleSurah = false,
      sleepTimerUntilSurahEnd = false,
    )
    assertEquals(67, next.nextSurahId)

    // Previous returns to previous non-excluded surah
    assertEquals(36, QuranQueueManager.resolvePrevious(customState, currentSurahId = 67, repeatAll = false))

    // Repeat single surah replays current surah on auto-advance
    assertEquals(
      36,
      QuranQueueManager.resolveNext(
        state = customState,
        currentSurahId = 36,
        manual = false,
        autoAdvanceEnabled = true,
        repeatAll = false,
        repeatSingleSurah = true,
        sleepTimerUntilSurahEnd = false,
      ).nextSurahId,
    )

    // Sleep timer until surah end halts auto-advance
    assertNull(
      QuranQueueManager.resolveNext(
        state = customState,
        currentSurahId = 36,
        manual = false,
        autoAdvanceEnabled = true,
        repeatAll = true,
        repeatSingleSurah = true,
        sleepTimerUntilSurahEnd = true,
      ).nextSurahId,
    )

    // Offline mode restricts next/prev strictly to downloaded surahs
    val offline = QuranQueueManager.resolveNext(
      state = customState,
      currentSurahId = 18,
      manual = false,
      autoAdvanceEnabled = true,
      repeatAll = false,
      repeatSingleSurah = false,
      sleepTimerUntilSurahEnd = false,
      allowedOfflineSurahs = setOf(18, 67),
    )
    assertEquals(67, offline.nextSurahId)
  }

  @Test
  fun offlineModeStrictlyBlocksMemorizationOnlineStreamingEvenWhenConnected() {
    assertFalse(
      QuranAudioLogic.canStreamMemorizationOnline(
        offlineModeEnabled = true,
        isNetworkAvailable = true,
      ),
    )
    assertFalse(
      QuranAudioLogic.canStreamMemorizationOnline(
        offlineModeEnabled = true,
        isNetworkAvailable = false,
      ),
    )
    assertFalse(
      QuranAudioLogic.canStreamMemorizationOnline(
        offlineModeEnabled = false,
        isNetworkAvailable = false,
      ),
    )
    assertTrue(
      QuranAudioLogic.canStreamMemorizationOnline(
        offlineModeEnabled = false,
        isNetworkAvailable = true,
      ),
    )
  }

  @Test
  fun whatsNewForBuildConfigVersionReturnsNew2161EntryFirst() {
    val version = BuildConfig.VERSION_NAME
    assertEquals("2.16.3", version)
    assertEquals(version, WhatsNewReleases.releases.first().versionName)
    val resolved = WhatsNewReleases.forVersion(version)
    assertEquals(version, resolved.versionName)
    assertTrue(resolved.features.size in 2..3)
  }

  private fun loadAdhkarCategoryIdsIfAvailable(): Set<String> {
    val candidates = listOf(
      File("app/src/main/assets/adhkar.json"),
      File("src/main/assets/adhkar.json"),
    )
    val file = candidates.firstOrNull { it.exists() } ?: return emptySet()
    val raw = file.readText()
    val regex = Regex("\"id\"\\s*:\\s*\"([a-z0-9_]+)\"")
    return regex.findAll(raw).map { it.groupValues[1] }.toSet()
  }
}
