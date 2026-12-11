package com.example

import com.example.model.AppLinks
import com.example.model.OnboardingFlags
import com.example.model.WhatsNewReleases
import com.example.viewmodel.shouldShowWelcomeOnboarding
import com.example.viewmodel.shouldShowWhatsNewForVersion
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
  fun whatsNewReleasesContainVersion212HighlightsAndTriggerOncePerVersion() {
    val release = WhatsNewReleases.forVersion("2.1.2")
    assertEquals("2.1.2", release.versionName)
    assertTrue(release.features.size >= 5)

    assertTrue(shouldShowWhatsNewForVersion(lastSeenVersion = null, currentVersion = "2.1.2"))
    assertTrue(shouldShowWhatsNewForVersion(lastSeenVersion = "2.1.1", currentVersion = "2.1.2"))
    assertFalse(shouldShowWhatsNewForVersion(lastSeenVersion = "2.1.2", currentVersion = "2.1.2"))
    assertTrue(shouldShowWhatsNewForVersion(lastSeenVersion = "2.1.2", currentVersion = "2.2.0"))
  }

  @Test
  fun welcomeOnboardingShowsOnlyOnceEverEvenWhenPermissionsDenied() {
    val firstLaunchFlags = OnboardingFlags()
    assertFalse(firstLaunchFlags.hasShownWelcome)
    assertTrue(shouldShowWelcomeOnboarding(firstLaunchFlags.hasShownWelcome))

    val afterWelcomeDismissedOrDenied = firstLaunchFlags.copy(
      hasShownWelcome = true,
      askedOsNotifPerm = false,
      askedOsLocationPerm = false,
    )
    assertFalse(shouldShowWelcomeOnboarding(afterWelcomeDismissedOrDenied.hasShownWelcome))

    val afterWelcomeAccepted = firstLaunchFlags.copy(
      hasShownWelcome = true,
      askedOsNotifPerm = true,
      askedOsLocationPerm = true,
    )
    assertFalse(shouldShowWelcomeOnboarding(afterWelcomeAccepted.hasShownWelcome))
  }
}
