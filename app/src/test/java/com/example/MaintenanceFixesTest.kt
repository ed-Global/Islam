package com.example

import com.example.audio.QuranDownloadLogic
import com.example.model.WhatsNewReleases
import com.example.widgets.PrayerWidgetUpdater
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MaintenanceFixesTest {

  @Test
  fun prayerWidgetBoundaryTriggerRefreshesPromptlyAfterAdhan() {
    val now = 1_000_000L
    // When next prayer is 20s away, trigger must be Adhan + 2s (not delayed to +60s)
    assertEquals(now + 22_000L, PrayerWidgetUpdater.computeBoundaryTriggerAt(now + 20_000L, now))
    // When next prayer is 1 hour away, trigger is Adhan + 2s
    assertEquals(now + 3_602_000L, PrayerWidgetUpdater.computeBoundaryTriggerAt(now + 3_600_000L, now))
  }

  @Test
  fun prayerWidgetBoundaryTriggerGuardsAgainstImminentOrPastAdhan() {
    val now = 1_000_000L
    // When next prayer is in the past or < 3s away, clamp to now + 5s to avoid tight loops
    assertEquals(now + 5_000L, PrayerWidgetUpdater.computeBoundaryTriggerAt(now - 10_000L, now))
    assertEquals(now + 5_000L, PrayerWidgetUpdater.computeBoundaryTriggerAt(now, now))
    assertEquals(now + 5_000L, PrayerWidgetUpdater.computeBoundaryTriggerAt(now + 2_000L, now))
  }

  @Test
  fun perAyahEstimatedBytesFormatsSafelyForPositiveValues() {
    val formatted = QuranDownloadLogic.formatMegabytesAr(50L * 1024L * 1024L)
    assertTrue(formatted.isNotBlank())
  }

  @Test
  fun whatsNewTopEntryMatchesBuildConfigVersion2158() {
    val currentVersion = BuildConfig.VERSION_NAME
    assertEquals("2.16.3", currentVersion)
    assertEquals(currentVersion, WhatsNewReleases.releases.first().versionName)
    val resolved = WhatsNewReleases.forVersion(currentVersion)
    assertEquals(currentVersion, resolved.versionName)
    assertEquals(3, resolved.features.size)
  }
}
