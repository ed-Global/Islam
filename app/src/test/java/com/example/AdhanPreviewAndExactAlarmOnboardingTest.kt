package com.example

import com.example.model.AdhanMuezzinCatalog
import com.example.model.NotificationSoundOption
import com.example.notifications.AdhanPreviewLogic
import com.example.notifications.AdhanPreviewState
import com.example.notifications.AzkarNotificationManager
import com.example.notifications.MuezzinFilter
import com.example.model.NotificationType
import com.example.viewmodel.WelcomeStep
import com.example.viewmodel.resolveInitialWelcomeStep
import com.example.viewmodel.shouldShowAdhanFeaturePrompt
import com.example.viewmodel.shouldShowWelcomeOnboarding
import com.example.viewmodel.welcomeStepAfterBatteryResolved
import com.example.viewmodel.welcomeStepAfterLocationResolved
import com.example.viewmodel.welcomeStepAfterNotificationsResolved
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AdhanPreviewAndExactAlarmOnboardingTest {

  @Test
  fun filterMuezzinsFiltersCorrectlyAcrossAllTabs() {
    val all = AdhanMuezzinCatalog.muezzins
    val downloaded = setOf("ali_mulla", "abdulbasit")

    assertEquals(all.size, AdhanPreviewLogic.filterMuezzins(all, MuezzinFilter.ALL, downloaded).size)

    val onlyDownloaded = AdhanPreviewLogic.filterMuezzins(all, MuezzinFilter.DOWNLOADED, downloaded)
    assertEquals(listOf("ali_mulla", "abdulbasit"), onlyDownloaded.map { it.id })

    val haramain = AdhanPreviewLogic.filterMuezzins(all, MuezzinFilter.HARAMAIN, downloaded)
    assertTrue(haramain.isNotEmpty())
    assertTrue(haramain.all { it.locationAr.contains("الحرم") || it.locationAr.contains("المدينة") })

    val egypt = AdhanPreviewLogic.filterMuezzins(all, MuezzinFilter.EGYPT, downloaded)
    assertTrue(egypt.isNotEmpty())
    assertTrue(egypt.all { it.locationAr.contains("مصر") || it.locationAr.contains("القاهرة") })
  }

  @Test
  fun formatPlaybackTimeAndProgressHandleEdgeCases() {
    assertEquals("0:00", AdhanPreviewLogic.formatPlaybackTime(-500L))
    assertEquals("0:00", AdhanPreviewLogic.formatPlaybackTime(0L))
    assertEquals("0:03", AdhanPreviewLogic.formatPlaybackTime(3_200L))
    assertEquals("2:25", AdhanPreviewLogic.formatPlaybackTime(145_000L))

    assertEquals(0f, AdhanPreviewState(positionMs = 5_000L, durationMs = 0L).progressFraction, 0.0001f)
    assertEquals(0.5f, AdhanPreviewState(positionMs = 15_000L, durationMs = 30_000L).progressFraction, 0.0001f)
    assertEquals(1f, AdhanPreviewState(positionMs = 45_000L, durationMs = 30_000L).progressFraction, 0.0001f)
  }

  @Test
  fun bundledDurationHintCoversEveryOption() {
    assertEquals("النظام", AdhanPreviewLogic.bundledDurationHint(NotificationSoundOption.DEFAULT))
    assertEquals("~15 ث", AdhanPreviewLogic.bundledDurationHint(NotificationSoundOption.TAKBEER))
    assertEquals("~19 ث", AdhanPreviewLogic.bundledDurationHint(NotificationSoundOption.ADHAN_SHORT))
    assertEquals("~21 ث", AdhanPreviewLogic.bundledDurationHint(NotificationSoundOption.ABDULBASIT))
    assertEquals("~14 ث", AdhanPreviewLogic.bundledDurationHint(NotificationSoundOption.DEGHREERI))
  }

  @Test
  fun famousShortAdhanOptionsUseDistinctV2ChannelsAndValidRawResources() {
    val nonDefault = listOf(
      NotificationSoundOption.TAKBEER,
      NotificationSoundOption.ADHAN_SHORT,
      NotificationSoundOption.ABDULBASIT,
      NotificationSoundOption.DEGHREERI,
    )
    val channels = nonDefault.map {
      AzkarNotificationManager.channelIdFor(NotificationType.ADHAN, it)
    }
    assertEquals(nonDefault.size, channels.toSet().size)
    channels.forEach { ch ->
      assertTrue("Expected _v3 channel suffix for $ch", ch.endsWith("_v3"))
      assertNotEquals(NotificationType.ADHAN.channelId, ch)
    }
    nonDefault.forEach { opt ->
      assertNotNull(AzkarNotificationManager.rawResIdFor(opt))
      assertEquals(opt, NotificationSoundOption.fromId(opt.id))
    }
  }

  @Test
  fun adhanFeaturePromptShowsOnceAfterWelcomeForCurrentInstall() {
    val installTime = 1_735_000_000_000L
    assertTrue(
      shouldShowAdhanFeaturePrompt(
        hasShownAdhanFeaturePrompt = false,
        hasShownWelcome = true,
        storedInstallTimeMillis = installTime,
        currentInstallTimeMillis = installTime,
        isWelcomeDialogActive = false,
      ),
    )
    assertFalse(
      shouldShowAdhanFeaturePrompt(
        hasShownAdhanFeaturePrompt = true,
        hasShownWelcome = true,
        storedInstallTimeMillis = installTime,
        currentInstallTimeMillis = installTime,
        isWelcomeDialogActive = false,
      ),
    )
    assertFalse(
      shouldShowAdhanFeaturePrompt(
        hasShownAdhanFeaturePrompt = false,
        hasShownWelcome = true,
        storedInstallTimeMillis = installTime,
        currentInstallTimeMillis = installTime,
        isWelcomeDialogActive = true,
      ),
    )
    assertFalse(
      shouldShowAdhanFeaturePrompt(
        hasShownAdhanFeaturePrompt = false,
        hasShownWelcome = false,
        storedInstallTimeMillis = 0L,
        currentInstallTimeMillis = installTime,
        isWelcomeDialogActive = false,
      ),
    )
  }

  @Test
  fun exactAlarmStepAppearsOnFirstInstallOnAndroid12PlusAndNotAfterShown() {
    val installTime = 1_735_000_000_000L

    // Fresh install with everything granted EXCEPT exact alarm must show onboarding
    assertTrue(
      shouldShowWelcomeOnboarding(
        hasShownWelcome = false,
        storedInstallTimeMillis = 0L,
        currentInstallTimeMillis = installTime,
        hasNotificationPermission = true,
        hasLocationPermission = true,
        isLocationConfigured = true,
        isBatteryUnrestricted = true,
        canScheduleExactAlarms = false,
      ),
    )

    // Resolves directly to EXACT_ALARM when location, notif, and battery are already ready
    assertEquals(
      WelcomeStep.EXACT_ALARM,
      resolveInitialWelcomeStep(
        hasLocationPermission = true,
        sdkInt = 34,
        hasNotificationPermission = true,
        isBatteryUnrestricted = true,
        canScheduleExactAlarms = false,
      ),
    )

    // Order: BATTERY_UNRESTRICTED first, then EXACT_ALARM on API 31+
    assertEquals(
      WelcomeStep.BATTERY_UNRESTRICTED,
      welcomeStepAfterNotificationsResolved(
        isBatteryUnrestricted = false,
        sdkInt = 34,
        canScheduleExactAlarms = false,
      ),
    )
    assertEquals(
      WelcomeStep.EXACT_ALARM,
      welcomeStepAfterBatteryResolved(
        sdkInt = 31,
        canScheduleExactAlarms = false,
      ),
    )
    assertEquals(
      WelcomeStep.NONE,
      welcomeStepAfterBatteryResolved(
        sdkInt = 31,
        canScheduleExactAlarms = true,
      ),
    )

    // Android 11 (API 30) and lower do not require the exact alarm permission prompt
    assertEquals(
      WelcomeStep.NONE,
      welcomeStepAfterBatteryResolved(
        sdkInt = 30,
        canScheduleExactAlarms = false,
      ),
    )
    assertEquals(
      WelcomeStep.EXACT_ALARM,
      welcomeStepAfterLocationResolved(
        sdkInt = 32,
        hasNotificationPermission = true,
        isBatteryUnrestricted = true,
        canScheduleExactAlarms = false,
      ),
    )

    // Once shown for this install, do not nag again even if skipped
    assertFalse(
      shouldShowWelcomeOnboarding(
        hasShownWelcome = true,
        storedInstallTimeMillis = installTime,
        currentInstallTimeMillis = installTime,
        hasNotificationPermission = true,
        hasLocationPermission = true,
        isLocationConfigured = true,
        isBatteryUnrestricted = true,
        canScheduleExactAlarms = false,
      ),
    )
  }
}
