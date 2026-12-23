package com.example.analytics

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import org.json.JSONObject

/**
 * Pure, testable logic for anonymous daily pings using built-in `org.json` (no reflection or
 * serialization keep rules required).
 */
object AnonymousAnalyticsLogic {

  fun currentUtcDayKey(nowMs: Long): String {
    val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    sdf.timeZone = TimeZone.getTimeZone("UTC")
    return sdf.format(Date(nowMs))
  }

  fun formatDeviceModel(manufacturer: String?, model: String?): String =
    "${manufacturer.orEmpty()} ${model.orEmpty()}".trim().take(80)

  /**
   * Builds the strict JSON payload containing ONLY `install_id`, `app_version`, and `device_model`.
   */
  fun buildPingPayloadJson(
    installId: String,
    appVersion: String,
    deviceModel: String = "",
  ): String = JSONObject()
    .put("install_id", installId)
    .put("app_version", appVersion)
    .put("device_model", deviceModel.trim().take(80))
    .toString()

  fun buildPingHeaders(anonKey: String): Map<String, String> = mapOf(
    "apikey" to anonKey,
    "Content-Type" to "application/json",
    "Prefer" to "return=minimal",
  )

  /**
   * HTTP 201 (Created) and HTTP 409 (Conflict — duplicate entry for the same day) both count as
   * success.
   */
  fun isSuccessStatusCode(code: Int): Boolean = code == 201 || code == 409

  fun shouldSendPing(
    featureEnabled: Boolean,
    userEnabled: Boolean = true,
    isOfflineMode: Boolean = false,
    isNetworkAvailable: Boolean,
    lastSentDayKey: String,
    todayDayKey: String,
    baseUrl: String = AnalyticsConfig.SUPABASE_URL,
    anonKey: String = AnalyticsConfig.SUPABASE_ANON_KEY,
  ): Boolean {
    // Always active when feature flag is on, including in offline mode (requires actual network).
    if (!featureEnabled || !isNetworkAvailable) {
      return false
    }
    if (!AnalyticsConfig.isConfigured(baseUrl = baseUrl, anonKey = anonKey)) {
      return false
    }
    if (todayDayKey.isBlank()) return false
    return lastSentDayKey != todayDayKey
  }

  /**
   * Executes [sendOnce] up to [maxAttempts] times with a short delay between failures.
   * Returns `true` if a response code accepted by [isSuccessStatusCode] is received, otherwise
   * fails silently with `false`.
   */
  suspend fun executePingWithRetry(
    maxAttempts: Int = AnalyticsConfig.MAX_ATTEMPTS,
    retryDelayMs: Long = AnalyticsConfig.RETRY_DELAY_MS,
    delayFn: suspend (Long) -> Unit = { delay(it) },
    sendOnce: suspend () -> Int?,
  ): Boolean {
    val safeAttempts = maxAttempts.coerceAtLeast(1)
    for (attempt in 1..safeAttempts) {
      val code = try {
        sendOnce()
      } catch (ce: CancellationException) {
        throw ce
      } catch (_: Exception) {
        null
      }
      if (code != null && isSuccessStatusCode(code)) {
        return true
      }
      if (attempt < safeAttempts && retryDelayMs > 0L) {
        delayFn(retryDelayMs)
      }
    }
    return false
  }
}
