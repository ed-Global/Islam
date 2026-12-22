package com.example

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.example.model.WhatsNewReleases
import com.example.update.AppUpdateManager
import com.example.update.ReleaseInfo
import com.example.update.UpdateCheckResult
import com.example.update.UpdateConfig
import com.example.update.UpdateLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class UpdateNotificationTest {

  @Test
  fun compareVersions_handlesStandardMultiDigitPrefixesAndMalformedInputs() {
    assertTrue(UpdateLogic.isRemoteVersionNewer("2.16.0", "2.15.1"))
    assertTrue(UpdateLogic.compareVersions("2.15.1", "2.16.0")!! < 0)
    assertEquals(0, UpdateLogic.compareVersions("2.16.0", "2.16.0"))
    assertFalse(UpdateLogic.isRemoteVersionNewer("2.16.0", "2.16.0"))
    assertTrue(UpdateLogic.isRemoteVersionNewer("2.10.0", "2.9.0"))
    assertTrue(UpdateLogic.compareVersions("2.9.0", "2.10.0")!! < 0)
    assertTrue(UpdateLogic.isRemoteVersionNewer("v2.16.0", "2.15.2"))
    assertTrue(UpdateLogic.isRemoteVersionNewer("V3.0.0", "2.99.99"))
    assertEquals(0, UpdateLogic.compareVersions("v2.16", "2.16.0"))

    // Malformed / unexpected formats must not crash and must not claim an update is available
    assertNull(UpdateLogic.compareVersions("", "2.15.2"))
    assertNull(UpdateLogic.compareVersions("latest", "2.15.2"))
    assertNull(UpdateLogic.compareVersions("v..", "2.15.2"))
    assertNull(UpdateLogic.compareVersions("2.15.abc", "2.15.2"))
    assertNull(UpdateLogic.compareVersions("-1.0.0", "2.15.2"))
    assertFalse(UpdateLogic.isRemoteVersionNewer("latest", "2.15.2"))
    assertFalse(UpdateLogic.isRemoteVersionNewer("v..", "2.15.2"))
  }

  @Test
  fun parseLatestReleaseJson_prefersReleaseApkAndStripsMarkdownTo400Chars() {
    val longBody = buildString {
      append("## تحسينات مهمة\n")
      append("**ملاحظة:** راجع [التفاصيل](https://github.com/ed-Global/Islam) و`الكود`\n")
      repeat(20) { idx -> append("- بند رقم $idx مع نص توضيحي إضافي لقراءة ملاحظات الإصدار\n") }
    }
    val json = """
      {
        "tag_name": "v2.16.0",
        "name": "الإصدار 2.16.0",
        "draft": false,
        "prerelease": false,
        "html_url": "https://github.com/ed-Global/Islam/releases/tag/v2.16.0",
        "body": ${org.json.JSONObject.quote(longBody)},
        "assets": [
          {
            "name": "app-debug.apk",
            "browser_download_url": "https://github.com/ed-Global/Islam/releases/download/v2.16.0/app-debug.apk"
          },
          {
            "name": "azkari-release.apk",
            "browser_download_url": "https://github.com/ed-Global/Islam/releases/download/v2.16.0/azkari-release.apk"
          }
        ]
      }
    """.trimIndent()

    val result = UpdateLogic.parseLatestReleaseJson(json, "2.15.2")
    assertTrue(result is UpdateCheckResult.UpdateAvailable)
    val release = (result as UpdateCheckResult.UpdateAvailable).release
    assertEquals("2.16.0", release.versionName)
    assertTrue(release.isApkAsset)
    assertEquals(
      "https://github.com/ed-Global/Islam/releases/download/v2.16.0/azkari-release.apk",
      release.downloadUrl,
    )
    assertTrue(release.releaseNotesPlain.length <= UpdateConfig.MAX_RELEASE_NOTES_CHARS)
    assertFalse(release.releaseNotesPlain.contains("##"))
    assertFalse(release.releaseNotesPlain.contains("**"))
    assertFalse(release.releaseNotesPlain.contains("]("))
  }

  @Test
  fun parseLatestReleaseJson_fallsBackToHtmlUrlWhenNoApkAssetAndHandlesEmptyBody() {
    val json = """
      {
        "tag_name": "v2.16.1",
        "name": "تحديث",
        "draft": false,
        "prerelease": false,
        "html_url": "https://github.com/ed-Global/Islam/releases/tag/v2.16.1",
        "body": null,
        "assets": [
          {
            "name": "checksums.txt",
            "browser_download_url": "https://github.com/ed-Global/Islam/releases/download/v2.16.1/checksums.txt"
          },
          {
            "name": "evil-release.apk",
            "browser_download_url": "https://evil.example.com/evil-release.apk"
          }
        ]
      }
    """.trimIndent()

    val result = UpdateLogic.parseLatestReleaseJson(json, "2.15.2")
    assertTrue(result is UpdateCheckResult.UpdateAvailable)
    val release = (result as UpdateCheckResult.UpdateAvailable).release
    assertFalse(release.isApkAsset)
    assertEquals("https://github.com/ed-Global/Islam/releases/tag/v2.16.1", release.downloadUrl)
    assertEquals("", release.releaseNotesPlain)
  }

  @Test
  fun parseLatestReleaseJson_ignoresDraftAndPrereleaseAndMalformedJson() {
    val draftJson = """{"tag_name":"v9.0.0","draft":true,"prerelease":false,"html_url":"https://github.com/ed-Global/Islam/releases/tag/v9.0.0"}"""
    val preJson = """{"tag_name":"v9.0.0","draft":false,"prerelease":true,"html_url":"https://github.com/ed-Global/Islam/releases/tag/v9.0.0"}"""
    assertEquals(UpdateCheckResult.Skipped, UpdateLogic.parseLatestReleaseJson(draftJson, "2.15.2"))
    assertEquals(UpdateCheckResult.Skipped, UpdateLogic.parseLatestReleaseJson(preJson, "2.15.2"))
    assertTrue(UpdateLogic.parseLatestReleaseJson("not-json", "2.15.2") is UpdateCheckResult.Error)
  }

  @Test
  fun shouldRunAutomaticCheck_respects24HoursOfflineNetworkAndToggles() {
    val dayMs = UpdateConfig.CHECK_INTERVAL_MS
    val t0 = 1_700_000_000_000L

    assertTrue(UpdateLogic.shouldRunAutomaticCheck(true, true, false, true, 0L, t0))
    assertFalse(UpdateLogic.shouldRunAutomaticCheck(true, true, false, true, t0, t0 + dayMs - 1L))
    assertTrue(UpdateLogic.shouldRunAutomaticCheck(true, true, false, true, t0, t0 + dayMs))
    assertFalse(UpdateLogic.shouldRunAutomaticCheck(true, true, isOfflineMode = true, isNetworkAvailable = true, 0L, t0))
    assertFalse(UpdateLogic.shouldRunAutomaticCheck(true, true, isOfflineMode = false, isNetworkAvailable = false, 0L, t0))
    assertFalse(UpdateLogic.shouldRunAutomaticCheck(true, autoCheckEnabled = false, false, true, 0L, t0))
    assertFalse(UpdateLogic.shouldRunAutomaticCheck(featureEnabled = false, true, false, true, 0L, t0))
  }

  @Test
  fun shouldShowUpdateBanner_handlesLaterSnoozeAndSkipPerVersion() {
    val t0 = 1_700_000_000_000L
    val release216 = ReleaseInfo(
      versionName = "2.16.0",
      rawTagName = "v2.16.0",
      title = "2.16.0",
      releaseNotesPlain = "",
      downloadUrl = "https://github.com/ed-Global/Islam/releases/tag/v2.16.0",
      isApkAsset = false,
      htmlUrl = "https://github.com/ed-Global/Islam/releases/tag/v2.16.0",
    )
    val release217 = release216.copy(versionName = "2.17.0", rawTagName = "v2.17.0")

    // Snoozed ("لاحقًا") hides until 24h expires
    assertFalse(UpdateLogic.shouldShowUpdateBanner(release216, "2.15.2", "", t0 + 10_000L, t0))
    assertTrue(UpdateLogic.shouldShowUpdateBanner(release216, "2.15.2", "", t0 - 1L, t0))

    // Skipped ("تخطي هذا الإصدار") hides 2.16.0 only; 2.17.0 appears again
    assertFalse(UpdateLogic.shouldShowUpdateBanner(release216, "2.15.2", "2.16.0", 0L, t0))
    assertTrue(UpdateLogic.shouldShowUpdateBanner(release217, "2.15.2", "2.16.0", 0L, t0))
  }

  @Test
  fun isAllowedGitHubHttpsUrl_andOpenDownloadUrlSafely_blockNonGitHubUrls() {
    assertTrue(UpdateLogic.isAllowedGitHubHttpsUrl("https://github.com/ed-Global/Islam/releases/latest"))
    assertTrue(UpdateLogic.isAllowedGitHubHttpsUrl("https://objects.githubusercontent.com/file.apk"))
    assertTrue(UpdateLogic.isAllowedGitHubHttpsUrl("https://api.github.com/repos/ed-Global/Islam"))

    assertFalse(UpdateLogic.isAllowedGitHubHttpsUrl("http://github.com/ed-Global/Islam"))
    assertFalse(UpdateLogic.isAllowedGitHubHttpsUrl("https://evilgithub.com/app.apk"))
    assertFalse(UpdateLogic.isAllowedGitHubHttpsUrl("https://github.com.evil.com/app.apk"))
    assertFalse(UpdateLogic.isAllowedGitHubHttpsUrl("https://user@github.com/ed-Global/Islam"))
    assertFalse(UpdateLogic.isAllowedGitHubHttpsUrl("https://example.com/azkari.apk"))
    assertFalse(UpdateLogic.isAllowedGitHubHttpsUrl("javascript:alert(1)"))

    val app = ApplicationProvider.getApplicationContext<Application>()
    assertFalse(AppUpdateManager.openDownloadUrlSafely(app, "https://example.com/azkari.apk"))
    assertFalse(AppUpdateManager.openDownloadUrlSafely(app, "http://github.com/ed-Global/Islam"))
  }

  @Test
  fun cachedReleaseRoundTrip_andLatestApiUrlAndWhatsNewVersionMatch() {
    assertEquals(
      "https://api.github.com/repos/ed-Global/Islam/releases/latest",
      UpdateConfig.latestReleaseApiUrl(),
    )
    val release = ReleaseInfo(
      versionName = "2.16.0",
      rawTagName = "v2.16.0",
      title = "الإصدار 2.16.0",
      releaseNotesPlain = "تحسينات عامة",
      downloadUrl = "https://github.com/ed-Global/Islam/releases/download/v2.16.0/azkari-release.apk",
      isApkAsset = true,
      htmlUrl = "https://github.com/ed-Global/Islam/releases/tag/v2.16.0",
    )
    val decoded = UpdateLogic.decodeCachedRelease(UpdateLogic.encodeCachedRelease(release))
    assertNotNull(decoded)
    assertEquals(release, decoded)

    val firstWhatsNew = WhatsNewReleases.releases.first()
    assertEquals(BuildConfig.VERSION_NAME, firstWhatsNew.versionName)
    assertEquals(firstWhatsNew.versionName, WhatsNewReleases.forVersion(BuildConfig.VERSION_NAME).versionName)
  }

  @Test
  fun parseLatestReleaseJson_extractsVersionFromApkOrTitleWhenTagIsNonNumeric() {
    val nonNumericTagWithApk = """
      {
        "tag_name": "Latest_versions",
        "name": "Azkari",
        "draft": false,
        "prerelease": false,
        "html_url": "https://github.com/ed-Global/Islam/releases/tag/Latest_versions",
        "body": "أذكاري",
        "assets": [
          {
            "name": "azkariv2.15.3.apk",
            "browser_download_url": "https://github.com/ed-Global/Islam/releases/download/Latest_versions/azkariv2.15.3.apk"
          }
        ]
      }
    """.trimIndent()

    // Older app detects update 2.15.3 from APK filename
    val available = UpdateLogic.parseLatestReleaseJson(nonNumericTagWithApk, "2.15.2")
    assertTrue(available is UpdateCheckResult.UpdateAvailable)
    val release = (available as UpdateCheckResult.UpdateAvailable).release
    assertEquals("2.15.3", release.versionName)
    assertEquals("Latest_versions", release.rawTagName)
    assertTrue(release.isApkAsset)
    assertEquals(
      "https://github.com/ed-Global/Islam/releases/download/Latest_versions/azkariv2.15.3.apk",
      release.downloadUrl,
    )

    // Same version reports up to date instead of invalid response error
    assertEquals(
      UpdateCheckResult.UpToDate,
      UpdateLogic.parseLatestReleaseJson(nonNumericTagWithApk, "2.15.3"),
    )

    // Title fallback when tag and asset names have no version
    val titleFallbackJson = """
      {
        "tag_name": "Latest_versions",
        "name": "Azkari v2.16.0",
        "draft": false,
        "prerelease": false,
        "html_url": "https://github.com/ed-Global/Islam/releases/tag/Latest_versions",
        "assets": [
          {
            "name": "app-release.apk",
            "browser_download_url": "https://github.com/ed-Global/Islam/releases/download/Latest_versions/app-release.apk"
          }
        ]
      }
    """.trimIndent()
    val fromTitle = UpdateLogic.parseLatestReleaseJson(titleFallbackJson, "2.15.3")
    assertTrue(fromTitle is UpdateCheckResult.UpdateAvailable)
    assertEquals("2.16.0", (fromTitle as UpdateCheckResult.UpdateAvailable).release.versionName)

    // No valid version anywhere still returns an error safely
    val noVersionAnywhere = """
      {
        "tag_name": "Latest_versions",
        "name": "Azkari",
        "draft": false,
        "prerelease": false,
        "html_url": "https://github.com/ed-Global/Islam/releases/tag/Latest_versions",
        "assets": []
      }
    """.trimIndent()
    assertTrue(UpdateLogic.parseLatestReleaseJson(noVersionAnywhere, "2.15.3") is UpdateCheckResult.Error)
  }
}
