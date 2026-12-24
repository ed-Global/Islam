package com.example

import com.example.model.AppLinks
import com.example.model.AppSettings
import com.example.model.OnboardingFlags
import com.example.model.PrayerSettings
import com.example.model.ThemeMode
import com.example.model.WhatsNewReleases
import com.example.security.IntentSecurityHelper
import com.example.ui.screens.greetingForHour
import com.example.viewmodel.WelcomeStep
import com.example.viewmodel.isLocationConfigured
import com.example.viewmodel.resolveInitialWelcomeStep
import com.example.viewmodel.shouldShowWelcomeOnboarding
import com.example.viewmodel.shouldShowWhatsNewForVersion
import com.example.viewmodel.welcomeStepAfterLocationPermissionResult
import com.example.viewmodel.welcomeStepAfterLocationResolved
import com.example.viewmodel.welcomeStepAfterNotificationsResolved
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseNotesTest {

  @Test
  fun appLinksContainExpectedConstantsAndShareMessage() {
    assertEquals("https://t.me/desha_software", AppLinks.DEVELOPER_TELEGRAM_URL)
    assertEquals("https://github.com/ed-Global/Islam/releases/latest", AppLinks.SHARE_URL)
    val shareText = AppLinks.buildShareAppText()
    assertTrue(shareText.contains("تطبيق أذكاري"))
    assertTrue(shareText.contains(AppLinks.SHARE_URL))
  }

  @Test
  fun whatsNewReleasesContainVersion240AndTriggerOncePerVersion() {
    val release270 = WhatsNewReleases.forVersion("2.7.0")
    assertEquals("2.7.0", release270.versionName)
    assertTrue(release270.features.size >= 3)

    val release260 = WhatsNewReleases.forVersion("2.6.0")
    assertEquals("2.6.0", release260.versionName)
    assertTrue(release260.features.size >= 3)

    val release250 = WhatsNewReleases.forVersion("2.5.0")
    assertEquals("2.5.0", release250.versionName)
    assertTrue(release250.features.size >= 3)

    val release241 = WhatsNewReleases.forVersion("2.4.1")
    assertEquals("2.4.1", release241.versionName)
    assertTrue(release241.features.size >= 3)

    val release240 = WhatsNewReleases.forVersion("2.4.0")
    assertEquals("2.4.0", release240.versionName)
    assertTrue(release240.features.size >= 3)

    val release230 = WhatsNewReleases.forVersion("2.3.0")
    assertEquals("2.3.0", release230.versionName)
    assertTrue(release230.features.size >= 2)

    val release220 = WhatsNewReleases.forVersion("2.2.0")
    assertEquals("2.2.0", release220.versionName)
    assertTrue(release220.features.size >= 3)

    val release219 = WhatsNewReleases.forVersion("2.1.9")
    assertEquals("2.1.9", release219.versionName)
    assertTrue(release219.features.size >= 3)

    val release218 = WhatsNewReleases.forVersion("2.1.8")
    assertEquals("2.1.8", release218.versionName)
    assertTrue(release218.features.isNotEmpty())

    val release217 = WhatsNewReleases.forVersion("2.1.7")
    assertEquals("2.1.7", release217.versionName)
    assertTrue(release217.features.size >= 3)

    val release216 = WhatsNewReleases.forVersion("2.1.6")
    assertEquals("2.1.6", release216.versionName)
    assertTrue(release216.features.size >= 2)

    val release215 = WhatsNewReleases.forVersion("2.1.5")
    assertEquals("2.1.5", release215.versionName)
    assertTrue(release215.features.size >= 3)

    val release214 = WhatsNewReleases.forVersion("2.1.4")
    assertEquals("2.1.4", release214.versionName)
    assertTrue(release214.features.size >= 4)

    val fallbackRelease = WhatsNewReleases.forVersion("9.9.9")
    assertEquals(WhatsNewReleases.releases.first().versionName, fallbackRelease.versionName)

    val release = WhatsNewReleases.forVersion("2.1.2")
    assertEquals("2.1.2", release.versionName)
    assertTrue(release.features.size >= 5)

    assertTrue(shouldShowWhatsNewForVersion(lastSeenVersion = null, currentVersion = "2.4.1"))
    assertTrue(shouldShowWhatsNewForVersion(lastSeenVersion = "2.4.0", currentVersion = "2.4.1"))
    assertFalse(shouldShowWhatsNewForVersion(lastSeenVersion = "2.4.1", currentVersion = "2.4.1"))
    assertTrue(shouldShowWhatsNewForVersion(lastSeenVersion = "2.3.0", currentVersion = "2.4.1"))
  }

  @Test
  fun visualRedesignDefaultsRoutesAndGreetingMatchContract() {
    assertEquals(ThemeMode.DARK, AppSettings().themeMode)

    val expectedTabs = setOf("HOME", "MUSHAF", "ADHKAR", "PRAYER_TIMES", "TASBEEH", "TAHFEEZ", "SETTINGS")
    assertTrue(IntentSecurityHelper.ALLOWED_NOTIFICATION_TABS.containsAll(expectedTabs))

    assertEquals("صباح الخير" to true, greetingForHour(0))
    assertEquals("صباح الخير" to true, greetingForHour(11))
    assertEquals("مساء الخير" to false, greetingForHour(12))
    assertEquals("مساء الخير" to false, greetingForHour(23))
  }

  @Test
  fun test1_freshInstallShowsWelcomeScreen() {
    val flags = OnboardingFlags()
    val defaultPrayer = PrayerSettings()
    val show = shouldShowWelcomeOnboarding(
      hasShownWelcome = flags.hasShownWelcome,
      storedInstallTimeMillis = flags.welcomeInstallTimeMillis,
      currentInstallTimeMillis = 1_700_000_000_000L,
      hasNotificationPermission = false,
      hasLocationPermission = false,
      isLocationConfigured = isLocationConfigured(defaultPrayer, hasLocationPermission = false),
    )
    assertTrue(show)
    assertEquals(
      WelcomeStep.LOCATION_CHOICE,
      resolveInitialWelcomeStep(
        hasLocationPermission = false,
        sdkInt = 34,
        hasNotificationPermission = false,
      ),
    )
  }

  @Test
  fun test2_restoredFlagWithDifferentFirstInstallTimeShowsWelcomeScreen() {
    val restoredBackupFlags = OnboardingFlags(
      hasShownWelcome = true,
      welcomeInstallTimeMillis = 1_650_000_000_000L,
    )
    val newInstallTime = 1_700_000_000_000L
    val restoredManualCitySettings = PrayerSettings(useGpsLocation = false, selectedCityId = "cairo")

    // Reinstalled app: OS wiped permissions even if backup restored flag + city
    val showOnApi34 = shouldShowWelcomeOnboarding(
      hasShownWelcome = restoredBackupFlags.hasShownWelcome,
      storedInstallTimeMillis = restoredBackupFlags.welcomeInstallTimeMillis,
      currentInstallTimeMillis = newInstallTime,
      hasNotificationPermission = false,
      hasLocationPermission = false,
      isLocationConfigured = isLocationConfigured(restoredManualCitySettings, hasLocationPermission = false),
    )
    assertTrue(showOnApi34)

    val showOnApi31 = shouldShowWelcomeOnboarding(
      hasShownWelcome = restoredBackupFlags.hasShownWelcome,
      storedInstallTimeMillis = restoredBackupFlags.welcomeInstallTimeMillis,
      currentInstallTimeMillis = newInstallTime,
      hasNotificationPermission = true,
      hasLocationPermission = false,
      isLocationConfigured = isLocationConfigured(restoredManualCitySettings, hasLocationPermission = false),
    )
    assertTrue(showOnApi31)

    // Matching firstInstallTime on same installation -> must not show again even if user skipped perms
    val sameInstallFlags = OnboardingFlags(
      hasShownWelcome = true,
      welcomeInstallTimeMillis = newInstallTime,
    )
    assertFalse(
      shouldShowWelcomeOnboarding(
        hasShownWelcome = sameInstallFlags.hasShownWelcome,
        storedInstallTimeMillis = sameInstallFlags.welcomeInstallTimeMillis,
        currentInstallTimeMillis = newInstallTime,
        hasNotificationPermission = false,
        hasLocationPermission = false,
        isLocationConfigured = false,
      ),
    )
  }

  @Test
  fun test3_allPermissionsGrantedAndLocationConfiguredSkipsWelcomeScreen() {
    val configuredGps = PrayerSettings(useGpsLocation = true, hasGpsCoordinates = true)
    assertFalse(
      shouldShowWelcomeOnboarding(
        hasShownWelcome = false,
        storedInstallTimeMillis = 0L,
        currentInstallTimeMillis = 1_700_000_000_000L,
        hasNotificationPermission = true,
        hasLocationPermission = true,
        isLocationConfigured = isLocationConfigured(configuredGps, hasLocationPermission = true),
      ),
    )

    val configuredManual = PrayerSettings(useGpsLocation = false, selectedCityId = "sa_riyadh")
    assertFalse(
      shouldShowWelcomeOnboarding(
        hasShownWelcome = false,
        storedInstallTimeMillis = 0L,
        currentInstallTimeMillis = 1_700_000_000_000L,
        hasNotificationPermission = true,
        hasLocationPermission = true,
        isLocationConfigured = isLocationConfigured(configuredManual, hasLocationPermission = true),
      ),
    )
  }

  @Test
  fun test4_denyingLocationPermissionRoutesDirectlyToManualCityPicker() {
    assertEquals(
      WelcomeStep.CITY_PICKER,
      welcomeStepAfterLocationPermissionResult(
        granted = false,
        sdkInt = 34,
        hasNotificationPermission = false,
      ),
    )
    assertEquals(
      WelcomeStep.CITY_PICKER,
      welcomeStepAfterLocationPermissionResult(
        granted = false,
        sdkInt = 31,
        hasNotificationPermission = true,
      ),
    )

    // When location IS granted, Android 13+ without notif permission goes to NOTIFICATIONS,
    // while Android 12 and below skips directly to NONE (auto-enabled without prompt).
    assertEquals(
      WelcomeStep.NOTIFICATIONS,
      welcomeStepAfterLocationResolved(sdkInt = 33, hasNotificationPermission = false),
    )
    assertEquals(
      WelcomeStep.NONE,
      welcomeStepAfterLocationResolved(sdkInt = 32, hasNotificationPermission = true),
    )
    assertEquals(
      WelcomeStep.NONE,
      welcomeStepAfterLocationResolved(sdkInt = 33, hasNotificationPermission = true),
    )
  }

  @Test
  fun test5_batteryUnrestrictedStepShownOnFirstLaunchWhenRestricted() {
    val configuredManual = PrayerSettings(useGpsLocation = false, selectedCityId = "cairo")
    val installTime = 1_700_000_000_000L

    // Fresh install with location & notifications granted, but battery still restricted -> must show onboarding
    assertTrue(
      shouldShowWelcomeOnboarding(
        hasShownWelcome = false,
        storedInstallTimeMillis = 0L,
        currentInstallTimeMillis = installTime,
        hasNotificationPermission = true,
        hasLocationPermission = true,
        isLocationConfigured = isLocationConfigured(configuredManual, hasLocationPermission = true),
        isBatteryUnrestricted = false,
      ),
    )

    // Initial step routes straight to BATTERY_UNRESTRICTED when location & notifications are ready
    assertEquals(
      WelcomeStep.BATTERY_UNRESTRICTED,
      resolveInitialWelcomeStep(
        hasLocationPermission = true,
        sdkInt = 34,
        hasNotificationPermission = true,
        isBatteryUnrestricted = false,
      ),
    )

    // Android 12 and below skips NOTIFICATIONS and routes directly to BATTERY_UNRESTRICTED
    assertEquals(
      WelcomeStep.BATTERY_UNRESTRICTED,
      welcomeStepAfterLocationResolved(
        sdkInt = 32,
        hasNotificationPermission = true,
        isBatteryUnrestricted = false,
      ),
    )

    // Android 13+ without notification permission asks NOTIFICATIONS first, then BATTERY_UNRESTRICTED
    assertEquals(
      WelcomeStep.NOTIFICATIONS,
      welcomeStepAfterLocationResolved(
        sdkInt = 33,
        hasNotificationPermission = false,
        isBatteryUnrestricted = false,
      ),
    )
    assertEquals(
      WelcomeStep.BATTERY_UNRESTRICTED,
      welcomeStepAfterNotificationsResolved(isBatteryUnrestricted = false),
    )
    assertEquals(
      WelcomeStep.NONE,
      welcomeStepAfterNotificationsResolved(isBatteryUnrestricted = true),
    )

    // Once completed/skipped for the current install, do not nag again even if still restricted
    assertFalse(
      shouldShowWelcomeOnboarding(
        hasShownWelcome = true,
        storedInstallTimeMillis = installTime,
        currentInstallTimeMillis = installTime,
        hasNotificationPermission = true,
        hasLocationPermission = true,
        isLocationConfigured = true,
        isBatteryUnrestricted = false,
      ),
    )
  }
}
