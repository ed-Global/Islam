package com.example

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.example.analytics.AnalyticsConfig
import com.example.analytics.AnonymousAnalyticsLogic
import com.example.analytics.AnonymousAnalyticsManager
import com.example.model.WhatsNewReleases
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AnonymousAnalyticsTest {

  private val testUrl = "https://example-project.supabase.co"
  private val testAnonKey = "test-public-anon-key"

  @Test
  fun payload_containsInstallIdAppVersionAndDeviceModel_andHeadersOmitAuthorization() {
    val sampleUuid = UUID.randomUUID().toString()
    val formattedModel = AnonymousAnalyticsLogic.formatDeviceModel("Samsung", "SM-S928B")
    assertEquals("Samsung SM-S928B", formattedModel)
    assertEquals("", AnonymousAnalyticsLogic.formatDeviceModel(null, null))
    assertEquals("Pixel", AnonymousAnalyticsLogic.formatDeviceModel(null, "Pixel"))
    val longModel = AnonymousAnalyticsLogic.formatDeviceModel("M".repeat(50), "X".repeat(50))
    assertEquals(80, longModel.length)

    val raw = AnonymousAnalyticsLogic.buildPingPayloadJson(
      installId = sampleUuid,
      appVersion = "2.15.5",
      deviceModel = formattedModel,
    )
    val json = JSONObject(raw)
    val keys = buildSet {
      val iter = json.keys()
      while (iter.hasNext()) {
        add(iter.next())
      }
    }
    assertEquals(setOf("install_id", "app_version", "device_model"), keys)
    assertEquals(sampleUuid, json.getString("install_id"))
    assertEquals("2.15.5", json.getString("app_version"))
    assertEquals("Samsung SM-S928B", json.getString("device_model"))

    val headers = AnonymousAnalyticsLogic.buildPingHeaders(testAnonKey)
    assertEquals(testAnonKey, headers["apikey"])
    assertFalse(headers.containsKey("Authorization"))
    assertEquals("application/json", headers["Content-Type"])
    assertEquals("return=minimal", headers["Prefer"])
    assertEquals(
      "https://example-project.supabase.co/rest/v1/app_pings",
      AnalyticsConfig.pingEndpointUrl(testUrl),
    )
  }

  @Test
  fun isConfigured_acceptsRealConfigAndRejectsPlaceholdersAndNonHttps() {
    assertTrue(AnalyticsConfig.ANALYTICS_ENABLED)
    assertTrue(AnalyticsConfig.isConfigured())
    assertEquals("https://wnohzmqwuchfvbzbeqvb.supabase.co", AnalyticsConfig.SUPABASE_URL)
    assertTrue(AnalyticsConfig.SUPABASE_ANON_KEY.startsWith("sb_publishable_"))
    assertFalse(AnalyticsConfig.isConfigured("https://YOUR_PROJECT_REF.supabase.co", testAnonKey))
    assertFalse(AnalyticsConfig.isConfigured(testUrl, "YOUR_SUPABASE_ANON_KEY"))
    assertFalse(AnalyticsConfig.isConfigured("http://example-project.supabase.co", testAnonKey))
    assertFalse(AnalyticsConfig.isConfigured(testUrl, ""))
    assertTrue(AnalyticsConfig.isConfigured(testUrl, testAnonKey))
  }

  @Test
  fun shouldSendPing_respectsDailyLimitToggleOfflineAndNetwork() {
    val day1 = "2026-12-23"
    val day2 = "2026-12-24"

    assertTrue(
      AnonymousAnalyticsLogic.shouldSendPing(
        featureEnabled = true,
        userEnabled = true,
        isOfflineMode = false,
        isNetworkAvailable = true,
        lastSentDayKey = "",
        todayDayKey = day1,
        baseUrl = testUrl,
        anonKey = testAnonKey,
      ),
    )
    // Same day must skip
    assertFalse(
      AnonymousAnalyticsLogic.shouldSendPing(
        featureEnabled = true,
        userEnabled = true,
        isOfflineMode = false,
        isNetworkAvailable = true,
        lastSentDayKey = day1,
        todayDayKey = day1,
        baseUrl = testUrl,
        anonKey = testAnonKey,
      ),
    )
    // Next day sends again
    assertTrue(
      AnonymousAnalyticsLogic.shouldSendPing(
        featureEnabled = true,
        userEnabled = true,
        isOfflineMode = false,
        isNetworkAvailable = true,
        lastSentDayKey = day1,
        todayDayKey = day2,
        baseUrl = testUrl,
        anonKey = testAnonKey,
      ),
    )
    // User toggle cannot disable always-on analytics
    assertTrue(
      AnonymousAnalyticsLogic.shouldSendPing(
        featureEnabled = true,
        userEnabled = false,
        isOfflineMode = false,
        isNetworkAvailable = true,
        lastSentDayKey = "",
        todayDayKey = day1,
        baseUrl = testUrl,
        anonKey = testAnonKey,
      ),
    )
    // Feature flag disabled skips
    assertFalse(
      AnonymousAnalyticsLogic.shouldSendPing(
        featureEnabled = false,
        userEnabled = true,
        isOfflineMode = false,
        isNetworkAvailable = true,
        lastSentDayKey = "",
        todayDayKey = day1,
        baseUrl = testUrl,
        anonKey = testAnonKey,
      ),
    )
    // Offline mode enabled still sends when network is available
    assertTrue(
      AnonymousAnalyticsLogic.shouldSendPing(
        featureEnabled = true,
        userEnabled = true,
        isOfflineMode = true,
        isNetworkAvailable = true,
        lastSentDayKey = "",
        todayDayKey = day1,
        baseUrl = testUrl,
        anonKey = testAnonKey,
      ),
    )
    // No network skips
    assertFalse(
      AnonymousAnalyticsLogic.shouldSendPing(
        featureEnabled = true,
        userEnabled = true,
        isOfflineMode = false,
        isNetworkAvailable = false,
        lastSentDayKey = "",
        todayDayKey = day1,
        baseUrl = testUrl,
        anonKey = testAnonKey,
      ),
    )
  }

  @Test
  fun executePingWithRetry_treats201And409AsSuccess_andCapsAt3Attempts() = runBlocking {
    assertTrue(AnonymousAnalyticsLogic.isSuccessStatusCode(201))
    assertTrue(AnonymousAnalyticsLogic.isSuccessStatusCode(409))
    assertFalse(AnonymousAnalyticsLogic.isSuccessStatusCode(200))
    assertFalse(AnonymousAnalyticsLogic.isSuccessStatusCode(500))

    // 409 counts as success immediately without retry
    var conflictAttempts = 0
    val conflictOk = AnonymousAnalyticsLogic.executePingWithRetry(
      maxAttempts = 3,
      retryDelayMs = 10L,
      delayFn = {},
    ) {
      conflictAttempts++
      409
    }
    assertTrue(conflictOk)
    assertEquals(1, conflictAttempts)

    // 500 twice then 201 succeeds on 3rd attempt
    var transientAttempts = 0
    val delays = mutableListOf<Long>()
    val transientOk = AnonymousAnalyticsLogic.executePingWithRetry(
      maxAttempts = 3,
      retryDelayMs = 250L,
      delayFn = { delays.add(it) },
    ) {
      transientAttempts++
      if (transientAttempts < 3) 500 else 201
    }
    assertTrue(transientOk)
    assertEquals(3, transientAttempts)
    assertEquals(listOf(250L, 250L), delays)

    // Always failing stops silently after 3 attempts
    var failingAttempts = 0
    val failResult = AnonymousAnalyticsLogic.executePingWithRetry(
      maxAttempts = 3,
      retryDelayMs = 100L,
      delayFn = {},
    ) {
      failingAttempts++
      if (failingAttempts == 2) throw RuntimeException("network down")
      503
    }
    assertFalse(failResult)
    assertEquals(3, failingAttempts)
  }

  @Test
  fun manager_persistsUuid_sendsOncePerDay_skipsWhenDisabledOrOffline_andHandles409() = runBlocking {
    val app = ApplicationProvider.getApplicationContext<Application>()
    var nowMs = 1_798_000_000_000L // UTC day 1
    var responseCode = 409
    var sendCount = 0
    var lastUrl = ""
    var lastBody = ""
    var lastHeaders: Map<String, String> = emptyMap()

    val manager = AnonymousAnalyticsManager(
      context = app,
      appVersionProvider = { BuildConfig.VERSION_NAME },
      deviceModelProvider = { AnonymousAnalyticsLogic.formatDeviceModel("Google", "Pixel 9") },
      clockMs = { nowMs },
      baseUrlProvider = { testUrl },
      anonKeyProvider = { testAnonKey },
      featureEnabledProvider = { true },
      retryDelayMs = 0L,
      delayFn = {},
      httpSender = { url, headers, body ->
        sendCount++
        lastUrl = url
        lastHeaders = headers
        lastBody = body
        responseCode
      },
    )

    // UUID generated once and stays identical
    val firstId = manager.getOrCreateInstallId()
    val secondId = manager.getOrCreateInstallId()
    assertEquals(firstId, secondId)
    assertEquals(firstId, UUID.fromString(firstId).toString())

    // No real network skips
    assertFalse(manager.sendDailyPingIfNeeded(isOfflineMode = false, isNetworkAvailable = false))
    assertEquals(0, sendCount)

    // Calling setEnabled(false) keeps analytics always active
    manager.setEnabled(false)
    assertTrue(manager.uiState.value.enabled)

    // Sends once on day 1 even when offline mode is enabled (with real network); 409 counts as success
    assertTrue(manager.sendDailyPingIfNeeded(isOfflineMode = true, isNetworkAvailable = true))
    assertEquals(1, sendCount)
    assertEquals("https://example-project.supabase.co/rest/v1/app_pings", lastUrl)
    assertEquals(testAnonKey, lastHeaders["apikey"])
    assertFalse(lastHeaders.containsKey("Authorization"))
    assertEquals("application/json", lastHeaders["Content-Type"])
    assertEquals("return=minimal", lastHeaders["Prefer"])

    val json = JSONObject(lastBody)
    val keys = buildSet {
      val iter = json.keys()
      while (iter.hasNext()) {
        add(iter.next())
      }
    }
    assertEquals(setOf("install_id", "app_version", "device_model"), keys)
    assertEquals(firstId, json.getString("install_id"))
    assertEquals(BuildConfig.VERSION_NAME, json.getString("app_version"))
    assertEquals("Google Pixel 9", json.getString("device_model"))

    // Second open same day must skip
    assertFalse(manager.sendDailyPingIfNeeded(isOfflineMode = false, isNetworkAvailable = true))
    assertEquals(1, sendCount)

    // Next UTC day sends again with 201
    nowMs += 24L * 60L * 60L * 1000L
    responseCode = 201
    assertTrue(manager.sendDailyPingIfNeeded(isOfflineMode = false, isNetworkAvailable = true))
    assertEquals(2, sendCount)

    // WhatsNew matches BuildConfig.VERSION_NAME
    assertEquals(BuildConfig.VERSION_NAME, WhatsNewReleases.releases.first().versionName)
  }
}
