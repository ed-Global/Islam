package com.example

import com.example.model.WhatsNewReleases
import com.example.security.IntentSecurityHelper
import com.example.update.ReleaseInfo
import com.example.update.UpdateCheckResult
import com.example.update.UpdateConfig
import com.example.update.UpdateLogic
import java.util.Calendar
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DailyAutoUpdateCheckTest {

  private fun sampleRelease(
    version: String = "2.17.0",
    notes: String = "تحسينات عامة",
    url: String = "https://github.com/ed-Global/Islam/releases/tag/v$version",
  ): ReleaseInfo = ReleaseInfo(
    versionName = version,
    rawTagName = "v$version",
    title = "الإصدار $version",
    releaseNotesPlain = notes,
    downloadUrl = url,
    isApkAsset = false,
    htmlUrl = url,
  )

  @Test
  fun dailyCheckOffsetIsDeterministicAndWithin10To20Window() {
    val seeds = listOf(0L, 1L, 42L, -987654321L, Long.MIN_VALUE, Long.MAX_VALUE, 1234567890123L)
    for (seed in seeds) {
      val first = UpdateLogic.pickDailyCheckOffsetMinutes(seed)
      val second = UpdateLogic.pickDailyCheckOffsetMinutes(seed)
      assertEquals(first, second)
      assertTrue("Offset $first out of range 0..600", first in 0..UpdateConfig.DAILY_WINDOW_RANGE_MINUTES)
      val hour = UpdateConfig.DAILY_WINDOW_START_HOUR + (first / 60)
      val minute = first % 60
      assertTrue(hour in 10..20)
      if (hour == 20) assertEquals(0, minute)
    }
  }

  @Test
  fun nextDailyCheckSchedulesInWindowAndApproximately24HoursLaterAfterRun() {
    val tz = TimeZone.getTimeZone("Africa/Cairo")
    val cal = Calendar.getInstance(tz).apply {
      set(2026, Calendar.MAY, 10, 14, 30, 0)
      set(Calendar.MILLISECOND, 0)
    }
    val nowMs = cal.timeInMillis
    val offset = 270 // 14:30 local
    val nextAfterRun = UpdateLogic.computeNextDailyCheckTriggerMillis(
      nowMillis = nowMs,
      offsetMinutes = offset,
      timeZone = tz,
      forceNextDay = true,
    )
    val deltaMs = nextAfterRun - nowMs
    assertTrue("Expected ~24h delta, got $deltaMs", deltaMs in (23L * 3_600_000L)..(25L * 3_600_000L))
    val nextCal = Calendar.getInstance(tz).apply { timeInMillis = nextAfterRun }
    assertEquals(14, nextCal.get(Calendar.HOUR_OF_DAY))
    assertEquals(30, nextCal.get(Calendar.MINUTE))

    // When current time is before today's slot, initial scheduling picks today's slot
    val morningCal = Calendar.getInstance(tz).apply {
      set(2026, Calendar.MAY, 10, 8, 0, 0)
      set(Calendar.MILLISECOND, 0)
    }
    val sameDay = UpdateLogic.computeNextDailyCheckTriggerMillis(
      nowMillis = morningCal.timeInMillis,
      offsetMinutes = 120, // 12:00 local
      timeZone = tz,
      forceNextDay = false,
    )
    val sameDayCal = Calendar.getInstance(tz).apply { timeInMillis = sameDay }
    assertEquals(10, sameDayCal.get(Calendar.DAY_OF_MONTH))
    assertEquals(12, sameDayCal.get(Calendar.HOUR_OF_DAY))
    assertEquals(0, sameDayCal.get(Calendar.MINUTE))
  }

  @Test
  fun shouldRunDailyBackgroundCheckBlocksOfflineModeAutoOffDisabledFeatureAndNoNetwork() {
    val dayMs = UpdateConfig.CHECK_INTERVAL_MS
    val t0 = 1_700_000_000_000L

    assertTrue(
      UpdateLogic.shouldRunDailyBackgroundCheck(
        featureEnabled = true,
        autoCheckEnabled = true,
        isOfflineMode = false,
        isNetworkAvailable = true,
        lastSuccessCheckAtMs = 0L,
        nowMs = t0,
      ),
    )
    // Offline mode ON must block daily background checks
    assertFalse(
      UpdateLogic.shouldRunDailyBackgroundCheck(
        featureEnabled = true,
        autoCheckEnabled = true,
        isOfflineMode = true,
        isNetworkAvailable = true,
        lastSuccessCheckAtMs = 0L,
        nowMs = t0,
      ),
    )
    assertFalse(
      UpdateLogic.shouldRunDailyBackgroundCheck(
        featureEnabled = true,
        autoCheckEnabled = false,
        isOfflineMode = false,
        isNetworkAvailable = true,
        lastSuccessCheckAtMs = 0L,
        nowMs = t0,
      ),
    )
    assertFalse(
      UpdateLogic.shouldRunDailyBackgroundCheck(
        featureEnabled = false,
        autoCheckEnabled = true,
        isOfflineMode = false,
        isNetworkAvailable = true,
        lastSuccessCheckAtMs = 0L,
        nowMs = t0,
      ),
    )
    assertFalse(
      UpdateLogic.shouldRunDailyBackgroundCheck(
        featureEnabled = true,
        autoCheckEnabled = true,
        isOfflineMode = false,
        isNetworkAvailable = false,
        lastSuccessCheckAtMs = 0L,
        nowMs = t0,
      ),
    )
    assertFalse(
      UpdateLogic.shouldRunDailyBackgroundCheck(
        featureEnabled = true,
        autoCheckEnabled = true,
        isOfflineMode = false,
        isNetworkAvailable = true,
        lastSuccessCheckAtMs = t0,
        nowMs = t0 + dayMs - 1L,
      ),
    )
    assertTrue(
      UpdateLogic.shouldRunDailyBackgroundCheck(
        featureEnabled = true,
        autoCheckEnabled = true,
        isOfflineMode = false,
        isNetworkAvailable = true,
        lastSuccessCheckAtMs = t0,
        nowMs = t0 + dayMs,
      ),
    )
  }

  @Test
  fun updateNotificationRuleSendsOncePerVersionAndBlocksSkippedOrNoPermission() {
    val r217 = sampleRelease("2.17.0")
    val r218 = sampleRelease("2.18.0")

    assertTrue(
      UpdateLogic.shouldSendUpdateNotification(
        release = r217,
        currentVersion = "2.16.2",
        notifyEnabled = true,
        hasNotificationPermission = true,
        skippedVersion = "",
        lastNotifiedVersion = "",
      ),
    )
    // Same version already notified
    assertFalse(
      UpdateLogic.shouldSendUpdateNotification(
        release = r217,
        currentVersion = "2.16.2",
        notifyEnabled = true,
        hasNotificationPermission = true,
        skippedVersion = "",
        lastNotifiedVersion = "2.17.0",
      ),
    )
    // Newer version notifies again
    assertTrue(
      UpdateLogic.shouldSendUpdateNotification(
        release = r218,
        currentVersion = "2.16.2",
        notifyEnabled = true,
        hasNotificationPermission = true,
        skippedVersion = "",
        lastNotifiedVersion = "2.17.0",
      ),
    )
    // Skipped version never notifies
    assertFalse(
      UpdateLogic.shouldSendUpdateNotification(
        release = r217,
        currentVersion = "2.16.2",
        notifyEnabled = true,
        hasNotificationPermission = true,
        skippedVersion = "2.17.0",
        lastNotifiedVersion = "",
      ),
    )
    // Missing permission or disabled toggle blocks notification
    assertFalse(
      UpdateLogic.shouldSendUpdateNotification(
        release = r217,
        currentVersion = "2.16.2",
        notifyEnabled = true,
        hasNotificationPermission = false,
        skippedVersion = "",
        lastNotifiedVersion = "",
      ),
    )
    assertFalse(
      UpdateLogic.shouldSendUpdateNotification(
        release = r217,
        currentVersion = "2.16.2",
        notifyEnabled = false,
        hasNotificationPermission = true,
        skippedVersion = "",
        lastNotifiedVersion = "",
      ),
    )
    // Installed >= remote blocks notification
    assertFalse(
      UpdateLogic.shouldSendUpdateNotification(
        release = sampleRelease("2.16.2"),
        currentVersion = "2.16.2",
        notifyEnabled = true,
        hasNotificationPermission = true,
        skippedVersion = "",
        lastNotifiedVersion = "",
      ),
    )
  }

  @Test
  fun updateDialogRuleRespectsLaterSnoozeSkipOncePerSessionAndEligibleScreenState() {
    val t0 = 1_700_000_000_000L
    val dayMs = UpdateConfig.CHECK_INTERVAL_MS
    val r217 = sampleRelease("2.17.0")

    assertTrue(
      UpdateLogic.shouldShowUpdateDialog(
        release = r217,
        currentVersion = "2.16.2",
        skippedVersion = "",
        lastLaterAtMs = 0L,
        snoozedUntilMs = 0L,
        nowMs = t0,
        shownThisSession = false,
        isEligibleScreenState = true,
      ),
    )
    // Blocked while listening fullscreen / onboarding / other dialog
    assertFalse(
      UpdateLogic.shouldShowUpdateDialog(
        release = r217,
        currentVersion = "2.16.2",
        skippedVersion = "",
        lastLaterAtMs = 0L,
        snoozedUntilMs = 0L,
        nowMs = t0,
        shownThisSession = false,
        isEligibleScreenState = false,
      ),
    )
    // Once per session
    assertFalse(
      UpdateLogic.shouldShowUpdateDialog(
        release = r217,
        currentVersion = "2.16.2",
        skippedVersion = "",
        lastLaterAtMs = 0L,
        snoozedUntilMs = 0L,
        nowMs = t0,
        shownThisSession = true,
        isEligibleScreenState = true,
      ),
    )
    // "لاحقًا" hides for 24h
    assertFalse(
      UpdateLogic.shouldShowUpdateDialog(
        release = r217,
        currentVersion = "2.16.2",
        skippedVersion = "",
        lastLaterAtMs = t0,
        snoozedUntilMs = 0L,
        nowMs = t0 + dayMs - 1L,
        shownThisSession = false,
        isEligibleScreenState = true,
      ),
    )
    assertTrue(
      UpdateLogic.shouldShowUpdateDialog(
        release = r217,
        currentVersion = "2.16.2",
        skippedVersion = "",
        lastLaterAtMs = t0,
        snoozedUntilMs = 0L,
        nowMs = t0 + dayMs,
        shownThisSession = false,
        isEligibleScreenState = true,
      ),
    )
    // "تخطي هذا الإصدار" hides permanently for that version
    assertFalse(
      UpdateLogic.shouldShowUpdateDialog(
        release = r217,
        currentVersion = "2.16.2",
        skippedVersion = "2.17.0",
        lastLaterAtMs = 0L,
        snoozedUntilMs = 0L,
        nowMs = t0,
        shownThisSession = false,
        isEligibleScreenState = true,
      ),
    )
  }

  @Test
  fun updateNotificationAutoCancelsWhenInstalledVersionReachesTarget() {
    val cached217 = sampleRelease("2.17.0")
    assertFalse(UpdateLogic.shouldCancelUpdateNotification("2.16.2", "2.17.0", cached217))
    assertTrue(UpdateLogic.shouldCancelUpdateNotification("2.17.0", "2.17.0", cached217))
    assertTrue(UpdateLogic.shouldCancelUpdateNotification("2.18.0", "2.17.0", null))
    assertTrue(UpdateLogic.shouldCancelUpdateNotification("2.17.0", "", cached217))
    assertFalse(UpdateLogic.shouldCancelUpdateNotification("2.16.2", "", null))
  }

  @Test
  fun simulatedReleaseIsLocalValidGitHubUrlAndMalformedErrorsReturnSafely() {
    val simulated = UpdateLogic.buildSimulatedRelease()
    assertEquals(UpdateConfig.SIMULATED_UPDATE_VERSION, simulated.versionName)
    assertTrue(UpdateLogic.isRemoteVersionNewer(simulated.versionName, BuildConfig.VERSION_NAME))
    assertTrue(UpdateLogic.isAllowedGitHubHttpsUrl(simulated.downloadUrl))
    assertTrue(simulated.releaseNotesPlain.isNotBlank())
    assertTrue(simulated.releaseNotesPlain.length <= UpdateConfig.MAX_RELEASE_NOTES_CHARS)

    // Simulated HTTP 403 / empty / malformed JSON handled gracefully as Error without throwing
    assertTrue(UpdateLogic.parseLatestReleaseJson("", BuildConfig.VERSION_NAME) is UpdateCheckResult.Error)
    assertTrue(UpdateLogic.parseLatestReleaseJson("{\"message\":\"API rate limit exceeded\"}", BuildConfig.VERSION_NAME) is UpdateCheckResult.Error)
    assertTrue(UpdateLogic.parseLatestReleaseJson("{broken", BuildConfig.VERSION_NAME) is UpdateCheckResult.Error)
  }

  @Test
  fun updateDialogIntentVerificationAcceptsSignedAndRejectsTamperedOrWrongVersion() {
    val secret = IntentSecurityHelper.generateSecretToken()
    val tag = IntentSecurityHelper.signUpdateDialogPayload(secret, "HOME", "2.17.0")
    assertTrue(IntentSecurityHelper.verifyUpdateDialogPayload(secret, tag, "HOME", "2.17.0"))
    assertFalse(IntentSecurityHelper.verifyUpdateDialogPayload(secret, tag, "HOME", "2.18.0"))
    assertFalse(IntentSecurityHelper.verifyUpdateDialogPayload(secret, tag, "SETTINGS", "2.17.0"))
    assertFalse(IntentSecurityHelper.verifyUpdateDialogPayload(secret, "tampered", "HOME", "2.17.0"))
  }

  @Test
  fun whatsNewForBuildConfigVersionReturnsNew2162Entry() {
    val current = BuildConfig.VERSION_NAME
    assertEquals("2.16.2", current)
    val first = WhatsNewReleases.releases.first()
    assertEquals(current, first.versionName)
    val resolved = WhatsNewReleases.forVersion(current)
    assertEquals(current, resolved.versionName)
    assertTrue(resolved.features.size in 2..3)
  }
}
