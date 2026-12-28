package com.example.update

import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.BuildConfig
import com.example.notifications.AzkarNotificationManager
import java.net.HttpURLConnection
import java.net.URL
import java.security.SecureRandom
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private val Context.appUpdateDataStore: DataStore<Preferences> by preferencesDataStore(
  name = "app_update_prefs",
)

data class AppUpdatePrefs(
  val autoCheckEnabled: Boolean = true,
  val lastCheckAtMs: Long = 0L,
  val snoozedUntilMs: Long = 0L,
  val skippedVersion: String = "",
  val cachedRelease: ReleaseInfo? = null,
  val lastCheckStatus: String = "",
  val notifyEnabled: Boolean = true,
  val lastSuccessCheckAtMs: Long = 0L,
  val lastNotifiedVersion: String = "",
  val lastLaterAtMs: Long = 0L,
  val dailyScheduleOffsetMin: Int = -1,
  val isSimulated: Boolean = false,
  val lastKnownVersion: String = "",
  val lastDownloadUrl: String = "",
  val lastReleaseNotes: String = "",
)

data class AppUpdateUiState(
  val autoCheckEnabled: Boolean = true,
  val isCheckingManually: Boolean = false,
  val bannerRelease: ReleaseInfo? = null,
  val latestKnownRelease: ReleaseInfo? = null,
  val manualCheckMessage: String? = null,
  val manualCheckFoundUpdate: Boolean = false,
  val manualCheckIsError: Boolean = false,
  val lastCheckAtMs: Long = 0L,
  val notifyEnabled: Boolean = true,
  val isSimulated: Boolean = false,
  val lastSuccessCheckAtMs: Long = 0L,
  val lastLaterAtMs: Long = 0L,
  val snoozedUntilMs: Long = 0L,
  val skippedVersion: String = "",
  val lastNotifiedVersion: String = "",
)

/**
 * Manages persisted update preferences (in dedicated `app_update_prefs` DataStore so existing
 * app storage keys remain untouched), background GitHub Releases HTTP checks via HttpURLConnection,
 * and safe browser opening for verified GitHub HTTPS links.
 */
class AppUpdateManager(
  private val context: Context,
  private val currentVersionProvider: () -> String = { BuildConfig.VERSION_NAME },
  private val clockMs: () -> Long = { System.currentTimeMillis() },
) {

  private object Keys {
    val AUTO_CHECK_ENABLED = booleanPreferencesKey("update_auto_check_enabled")
    val LAST_CHECK_AT_MS = longPreferencesKey("update_last_check_at_ms")
    val SNOOZED_UNTIL_MS = longPreferencesKey("update_snoozed_until_ms")
    val SKIPPED_VERSION = stringPreferencesKey("update_skipped_version")
    val CACHED_RELEASE_JSON = stringPreferencesKey("update_cached_release_json")
    val LAST_CHECK_STATUS = stringPreferencesKey("update_last_check_status")
    // Additive keys for daily background checks, notifications, and simulation
    val NOTIFY_ENABLED = booleanPreferencesKey("update_notify_enabled")
    val LAST_SUCCESS_CHECK_AT_MS = longPreferencesKey("update_last_success_check_at_ms")
    val LAST_NOTIFIED_VERSION = stringPreferencesKey("update_last_notified_version")
    val LAST_LATER_AT_MS = longPreferencesKey("update_last_later_at_ms")
    val DAILY_SCHEDULE_OFFSET_MIN = intPreferencesKey("update_daily_schedule_offset_min")
    val IS_SIMULATED = booleanPreferencesKey("update_is_simulated")
    val LAST_KNOWN_VERSION = stringPreferencesKey("update_last_known_version")
    val LAST_DOWNLOAD_URL = stringPreferencesKey("update_last_download_url")
    val LAST_RELEASE_NOTES = stringPreferencesKey("update_last_release_notes")
  }

  private val _uiState = MutableStateFlow(AppUpdateUiState())
  val uiState: StateFlow<AppUpdateUiState> = _uiState.asStateFlow()

  val prefsFlow: Flow<AppUpdatePrefs> = context.appUpdateDataStore.data.map { prefs ->
    AppUpdatePrefs(
      autoCheckEnabled = prefs[Keys.AUTO_CHECK_ENABLED] ?: true,
      lastCheckAtMs = prefs[Keys.LAST_CHECK_AT_MS] ?: 0L,
      snoozedUntilMs = prefs[Keys.SNOOZED_UNTIL_MS] ?: 0L,
      skippedVersion = prefs[Keys.SKIPPED_VERSION].orEmpty(),
      cachedRelease = UpdateLogic.decodeCachedRelease(prefs[Keys.CACHED_RELEASE_JSON]),
      lastCheckStatus = prefs[Keys.LAST_CHECK_STATUS].orEmpty(),
      notifyEnabled = prefs[Keys.NOTIFY_ENABLED] ?: true,
      lastSuccessCheckAtMs = prefs[Keys.LAST_SUCCESS_CHECK_AT_MS] ?: 0L,
      lastNotifiedVersion = prefs[Keys.LAST_NOTIFIED_VERSION].orEmpty(),
      lastLaterAtMs = prefs[Keys.LAST_LATER_AT_MS] ?: 0L,
      dailyScheduleOffsetMin = prefs[Keys.DAILY_SCHEDULE_OFFSET_MIN] ?: -1,
      isSimulated = prefs[Keys.IS_SIMULATED] ?: false,
      lastKnownVersion = prefs[Keys.LAST_KNOWN_VERSION].orEmpty(),
      lastDownloadUrl = prefs[Keys.LAST_DOWNLOAD_URL].orEmpty(),
      lastReleaseNotes = prefs[Keys.LAST_RELEASE_NOTES].orEmpty(),
    )
  }

  suspend fun syncStateFromStore() {
    val prefs = prefsFlow.first()
    applyPrefsToUiState(prefs)
  }

  private fun applyPrefsToUiState(prefs: AppUpdatePrefs) {
    val currentVersion = currentVersionProvider()
    val nowMs = clockMs()
    val showBanner = UpdateConfig.UPDATE_CHECK_ENABLED && UpdateLogic.shouldShowUpdateBanner(
      release = prefs.cachedRelease,
      currentVersion = currentVersion,
      skippedVersion = prefs.skippedVersion,
      snoozedUntilMs = prefs.snoozedUntilMs,
      nowMs = nowMs,
    )
    _uiState.update { cur ->
      cur.copy(
        autoCheckEnabled = prefs.autoCheckEnabled,
        lastCheckAtMs = prefs.lastCheckAtMs,
        latestKnownRelease = prefs.cachedRelease?.takeIf {
          UpdateLogic.isRemoteVersionNewer(it.versionName, currentVersion)
        },
        bannerRelease = if (showBanner) prefs.cachedRelease else null,
        notifyEnabled = prefs.notifyEnabled,
        isSimulated = prefs.isSimulated,
        lastSuccessCheckAtMs = prefs.lastSuccessCheckAtMs,
        lastLaterAtMs = prefs.lastLaterAtMs,
        snoozedUntilMs = prefs.snoozedUntilMs,
        skippedVersion = prefs.skippedVersion,
        lastNotifiedVersion = prefs.lastNotifiedVersion,
      )
    }
  }

  suspend fun setAutoCheckEnabled(enabled: Boolean) {
    context.appUpdateDataStore.edit { prefs ->
      prefs[Keys.AUTO_CHECK_ENABLED] = enabled
    }
    _uiState.update { it.copy(autoCheckEnabled = enabled) }
  }

  suspend fun setNotifyEnabled(enabled: Boolean) {
    context.appUpdateDataStore.edit { prefs ->
      prefs[Keys.NOTIFY_ENABLED] = enabled
    }
    _uiState.update { it.copy(notifyEnabled = enabled) }
  }

  suspend fun getOrCreateDailyOffsetMinutes(): Int {
    val existing = prefsFlow.first().dailyScheduleOffsetMin
    if (existing in 0..UpdateConfig.DAILY_WINDOW_RANGE_MINUTES) {
      return existing
    }
    val generated = UpdateLogic.pickDailyCheckOffsetMinutes(SecureRandom().nextLong())
    context.appUpdateDataStore.edit { prefs ->
      val current = prefs[Keys.DAILY_SCHEDULE_OFFSET_MIN] ?: -1
      if (current !in 0..UpdateConfig.DAILY_WINDOW_RANGE_MINUTES) {
        prefs[Keys.DAILY_SCHEDULE_OFFSET_MIN] = generated
      }
    }
    return prefsFlow.first().dailyScheduleOffsetMin.coerceIn(0, UpdateConfig.DAILY_WINDOW_RANGE_MINUTES)
  }

  suspend fun snoozeAvailableUpdate() {
    val nowMs = clockMs()
    context.appUpdateDataStore.edit { prefs ->
      prefs[Keys.SNOOZED_UNTIL_MS] = nowMs + UpdateConfig.CHECK_INTERVAL_MS
      prefs[Keys.LAST_LATER_AT_MS] = nowMs
    }
    applyPrefsToUiState(prefsFlow.first())
  }

  suspend fun skipVersion(versionName: String) {
    val clean = UpdateLogic.stripVersionPrefix(versionName)
    if (clean.isEmpty()) return
    context.appUpdateDataStore.edit { prefs ->
      prefs[Keys.SKIPPED_VERSION] = clean
    }
    val prefs = prefsFlow.first()
    if (UpdateLogic.isVersionSkipped(prefs.lastNotifiedVersion, clean)) {
      UpdateNotificationAndScheduler.cancelUpdateNotification(context)
    }
    applyPrefsToUiState(prefs)
  }

  suspend fun markVersionNotified(versionName: String) {
    val clean = UpdateLogic.stripVersionPrefix(versionName)
    if (clean.isEmpty()) return
    context.appUpdateDataStore.edit { prefs ->
      prefs[Keys.LAST_NOTIFIED_VERSION] = clean
    }
    _uiState.update { it.copy(lastNotifiedVersion = clean) }
  }

  suspend fun cancelStaleNotificationIfUpdated(): Boolean {
    val prefs = prefsFlow.first()
    val currentVersion = currentVersionProvider()
    val shouldCancel = UpdateLogic.shouldCancelUpdateNotification(
      currentVersion = currentVersion,
      lastNotifiedVersion = prefs.lastNotifiedVersion,
      cachedRelease = prefs.cachedRelease,
    )
    if (shouldCancel) {
      UpdateNotificationAndScheduler.cancelUpdateNotification(context)
      if (prefs.lastNotifiedVersion.isNotBlank()) {
        context.appUpdateDataStore.edit { edit ->
          edit[Keys.LAST_NOTIFIED_VERSION] = ""
        }
        _uiState.update { it.copy(lastNotifiedVersion = "") }
      }
      return true
    }
    return false
  }

  suspend fun maybeShowUpdateNotification(release: ReleaseInfo?): Boolean {
    val prefs = prefsFlow.first()
    val hasPerm = AzkarNotificationManager.hasNotificationPermission(context)
    val allowed = UpdateLogic.shouldSendUpdateNotification(
      release = release,
      currentVersion = currentVersionProvider(),
      notifyEnabled = prefs.notifyEnabled,
      hasNotificationPermission = hasPerm,
      skippedVersion = prefs.skippedVersion,
      lastNotifiedVersion = prefs.lastNotifiedVersion,
    )
    if (!allowed || release == null) return false
    val sent = UpdateNotificationAndScheduler.showUpdateNotification(context, release)
    if (sent) {
      markVersionNotified(release.versionName)
    }
    return sent
  }

  suspend fun simulateUpdateAvailable(): ReleaseInfo {
    val release = UpdateLogic.buildSimulatedRelease()
    context.appUpdateDataStore.edit { prefs ->
      prefs[Keys.CACHED_RELEASE_JSON] = UpdateLogic.encodeCachedRelease(release)
      prefs[Keys.LAST_KNOWN_VERSION] = release.versionName
      prefs[Keys.LAST_DOWNLOAD_URL] = release.downloadUrl
      prefs[Keys.LAST_RELEASE_NOTES] = release.releaseNotesPlain
      prefs[Keys.SNOOZED_UNTIL_MS] = 0L
      prefs[Keys.LAST_LATER_AT_MS] = 0L
      prefs[Keys.LAST_NOTIFIED_VERSION] = ""
      if (UpdateLogic.isVersionSkipped(release.versionName, prefs[Keys.SKIPPED_VERSION])) {
        prefs[Keys.SKIPPED_VERSION] = ""
      }
      prefs[Keys.IS_SIMULATED] = true
      prefs[Keys.LAST_CHECK_STATUS] = "simulated:${release.versionName}"
    }
    applyPrefsToUiState(prefsFlow.first())
    return release
  }

  suspend fun clearSimulatedUpdate() {
    context.appUpdateDataStore.edit { prefs ->
      val cached = UpdateLogic.decodeCachedRelease(prefs[Keys.CACHED_RELEASE_JSON])
      if (prefs[Keys.IS_SIMULATED] == true || cached?.versionName == UpdateConfig.SIMULATED_UPDATE_VERSION) {
        prefs[Keys.CACHED_RELEASE_JSON] = ""
        prefs[Keys.LAST_KNOWN_VERSION] = ""
        prefs[Keys.LAST_DOWNLOAD_URL] = ""
        prefs[Keys.LAST_RELEASE_NOTES] = ""
        prefs[Keys.LAST_NOTIFIED_VERSION] = ""
        prefs[Keys.SNOOZED_UNTIL_MS] = 0L
        prefs[Keys.LAST_LATER_AT_MS] = 0L
        if (UpdateLogic.isVersionSkipped(UpdateConfig.SIMULATED_UPDATE_VERSION, prefs[Keys.SKIPPED_VERSION])) {
          prefs[Keys.SKIPPED_VERSION] = ""
        }
        prefs[Keys.LAST_CHECK_STATUS] = ""
      }
      prefs[Keys.IS_SIMULATED] = false
    }
    UpdateNotificationAndScheduler.cancelUpdateNotification(context)
    applyPrefsToUiState(prefsFlow.first())
  }

  fun clearManualMessage() {
    _uiState.update {
      it.copy(
        manualCheckMessage = null,
        manualCheckFoundUpdate = false,
        manualCheckIsError = false,
      )
    }
  }

  /**
   * Runs a silent app-open check at most once per 24 hours after the last successful check,
   * strictly skipped when offline mode is ON, auto-check is OFF, or no network exists.
   * Returns an available newer [ReleaseInfo] if notification evaluation should follow.
   */
  suspend fun checkAutomaticallyIfNeeded(
    isOfflineMode: Boolean,
    isNetworkAvailable: Boolean,
  ): ReleaseInfo? {
    cancelStaleNotificationIfUpdated()
    val prefs = prefsFlow.first()
    applyPrefsToUiState(prefs)
    if (prefs.isSimulated) {
      return prefs.cachedRelease
    }

    val nowMs = clockMs()
    val baselineMs = prefs.lastSuccessCheckAtMs
    if (!UpdateLogic.shouldRunDailyBackgroundCheck(
        featureEnabled = UpdateConfig.UPDATE_CHECK_ENABLED,
        autoCheckEnabled = prefs.autoCheckEnabled,
        isOfflineMode = isOfflineMode,
        isNetworkAvailable = isNetworkAvailable,
        lastSuccessCheckAtMs = baselineMs,
        nowMs = nowMs,
      )
    ) {
      return prefs.cachedRelease?.takeIf {
        UpdateLogic.isRemoteVersionNewer(it.versionName, currentVersionProvider())
      }
    }

    val result = fetchLatestRelease(currentVersionProvider())
    persistCheckResult(result, nowMs = nowMs, clearSnoozeOnUpdate = false, clearSimulated = false)
    val updatedPrefs = prefsFlow.first()
    applyPrefsToUiState(updatedPrefs)
    return when (result) {
      is UpdateCheckResult.UpdateAvailable -> result.release
      else -> null
    }
  }

  /**
   * Runs inside the daily inexact AlarmManager receiver with an 8-second total timeout cap.
   * Silently ignores network failures, HTTP 403 rate limits, or unexpected payloads without retrying.
   */
  suspend fun checkFromDailyAlarm(
    isOfflineMode: Boolean,
    isNetworkAvailable: Boolean,
    totalTimeoutMs: Long = UpdateConfig.DAILY_ALARM_TOTAL_TIMEOUT_MS,
  ): ReleaseInfo? {
    cancelStaleNotificationIfUpdated()
    val prefs = prefsFlow.first()
    if (prefs.isSimulated) {
      return prefs.cachedRelease
    }
    val nowMs = clockMs()
    if (!UpdateLogic.shouldRunDailyBackgroundCheck(
        featureEnabled = UpdateConfig.UPDATE_CHECK_ENABLED,
        autoCheckEnabled = prefs.autoCheckEnabled,
        isOfflineMode = isOfflineMode,
        isNetworkAvailable = isNetworkAvailable,
        lastSuccessCheckAtMs = prefs.lastSuccessCheckAtMs,
        nowMs = nowMs,
      )
    ) {
      return null
    }

    val result = withTimeoutOrNull(totalTimeoutMs) {
      fetchLatestRelease(
        currentVersion = currentVersionProvider(),
        connectTimeoutMs = UpdateConfig.DAILY_ALARM_CONNECT_TIMEOUT_MS,
        readTimeoutMs = UpdateConfig.DAILY_ALARM_READ_TIMEOUT_MS,
      )
    } ?: return null

    if (result !is UpdateCheckResult.Error) {
      persistCheckResult(result, nowMs = nowMs, clearSnoozeOnUpdate = false, clearSimulated = false)
    }
    return (result as? UpdateCheckResult.UpdateAvailable)?.release
  }

  /**
   * Runs an explicit user-triggered check regardless of the auto-check toggle, offline mode, or
   * 24-hour window, and exposes a clear Arabic status message for the Settings UI.
   */
  suspend fun checkManually(
    isOfflineMode: Boolean,
    isNetworkAvailable: Boolean,
  ): UpdateCheckResult {
    if (!UpdateConfig.UPDATE_CHECK_ENABLED) {
      val msg = "فحص التحديثات غير مفعّل في هذه النسخة."
      _uiState.update {
        it.copy(
          isCheckingManually = false,
          manualCheckMessage = msg,
          manualCheckFoundUpdate = false,
          manualCheckIsError = false,
        )
      }
      return UpdateCheckResult.Skipped
    }
    if (!isNetworkAvailable) {
      val msg = "لا يوجد اتصال بالإنترنت. تحقق من الشبكة ثم حاول مجددًا."
      _uiState.update {
        it.copy(
          isCheckingManually = false,
          manualCheckMessage = msg,
          manualCheckFoundUpdate = false,
          manualCheckIsError = true,
        )
      }
      return UpdateCheckResult.Error(msg)
    }

    _uiState.update {
      it.copy(
        isCheckingManually = true,
        manualCheckMessage = "جارٍ التحقق من التحديثات…",
        manualCheckFoundUpdate = false,
        manualCheckIsError = false,
      )
    }

    val nowMs = clockMs()
    val result = fetchLatestRelease(currentVersionProvider())
    persistCheckResult(result, nowMs = nowMs, clearSnoozeOnUpdate = true, clearSimulated = true)
    applyPrefsToUiState(prefsFlow.first())

    when (result) {
      is UpdateCheckResult.UpdateAvailable -> {
        _uiState.update {
          it.copy(
            isCheckingManually = false,
            latestKnownRelease = result.release,
            manualCheckMessage = "تحديث جديد ${result.release.versionName} متاح.",
            manualCheckFoundUpdate = true,
            manualCheckIsError = false,
          )
        }
      }
      UpdateCheckResult.UpToDate, UpdateCheckResult.Skipped -> {
        _uiState.update {
          it.copy(
            isCheckingManually = false,
            manualCheckMessage = "أنت على آخر إصدار (${currentVersionProvider()}).",
            manualCheckFoundUpdate = false,
            manualCheckIsError = false,
          )
        }
      }
      is UpdateCheckResult.Error -> {
        _uiState.update {
          it.copy(
            isCheckingManually = false,
            manualCheckMessage = result.messageAr,
            manualCheckFoundUpdate = false,
            manualCheckIsError = true,
          )
        }
      }
    }
    return result
  }

  private suspend fun persistCheckResult(
    result: UpdateCheckResult,
    nowMs: Long,
    clearSnoozeOnUpdate: Boolean,
    clearSimulated: Boolean,
  ) {
    context.appUpdateDataStore.edit { prefs ->
      prefs[Keys.LAST_CHECK_AT_MS] = nowMs
      if (clearSimulated) {
        prefs[Keys.IS_SIMULATED] = false
      }
      when (result) {
        is UpdateCheckResult.UpdateAvailable -> {
          prefs[Keys.LAST_SUCCESS_CHECK_AT_MS] = nowMs
          prefs[Keys.CACHED_RELEASE_JSON] = UpdateLogic.encodeCachedRelease(result.release)
          prefs[Keys.LAST_KNOWN_VERSION] = result.release.versionName
          prefs[Keys.LAST_DOWNLOAD_URL] = result.release.downloadUrl
          prefs[Keys.LAST_RELEASE_NOTES] = result.release.releaseNotesPlain
          prefs[Keys.LAST_CHECK_STATUS] = "available:${result.release.versionName}"
          if (clearSnoozeOnUpdate) {
            prefs[Keys.SNOOZED_UNTIL_MS] = 0L
            prefs[Keys.LAST_LATER_AT_MS] = 0L
          }
        }
        UpdateCheckResult.UpToDate, UpdateCheckResult.Skipped -> {
          prefs[Keys.LAST_SUCCESS_CHECK_AT_MS] = nowMs
          prefs[Keys.CACHED_RELEASE_JSON] = ""
          prefs[Keys.LAST_KNOWN_VERSION] = ""
          prefs[Keys.LAST_DOWNLOAD_URL] = ""
          prefs[Keys.LAST_RELEASE_NOTES] = ""
          prefs[Keys.LAST_CHECK_STATUS] = "up_to_date"
        }
        is UpdateCheckResult.Error -> {
          prefs[Keys.LAST_CHECK_STATUS] = "error"
        }
      }
    }
  }

  private suspend fun fetchLatestRelease(
    currentVersion: String,
    connectTimeoutMs: Int = UpdateConfig.CONNECT_TIMEOUT_MS,
    readTimeoutMs: Int = UpdateConfig.READ_TIMEOUT_MS,
  ): UpdateCheckResult =
    withContext(Dispatchers.IO) {
      var connection: HttpURLConnection? = null
      try {
        val url = URL(UpdateConfig.latestReleaseApiUrl())
        connection = (url.openConnection() as HttpURLConnection).apply {
          requestMethod = "GET"
          connectTimeout = connectTimeoutMs
          readTimeout = readTimeoutMs
          setRequestProperty("Accept", "application/vnd.github+json")
          setRequestProperty("User-Agent", UpdateConfig.userAgent(currentVersion))
        }
        val code = connection.responseCode
        when (code) {
          HttpURLConnection.HTTP_OK -> {
            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            UpdateLogic.parseLatestReleaseJson(body, currentVersion)
          }
          HttpURLConnection.HTTP_FORBIDDEN -> {
            UpdateCheckResult.Error("تعذر التحقق الآن بسبب حد الطلبات المؤقت من GitHub.")
          }
          HttpURLConnection.HTTP_NOT_FOUND -> {
            UpdateCheckResult.Error("تعذر العثور على إصدارات منشورة حاليًا.")
          }
          else -> {
            UpdateCheckResult.Error("تعذر التحقق من التحديثات (رمز $code).")
          }
        }
      } catch (_: Exception) {
        UpdateCheckResult.Error("تعذر الاتصال بـ GitHub. تحقق من الإنترنت وحاول مجددًا.")
      } finally {
        connection?.disconnect()
      }
    }

  companion object {
    /**
     * Opens a verified GitHub HTTPS URL in the external browser via ACTION_VIEW.
     * Never opens non-HTTPS or non-GitHub URLs.
     */
    fun openDownloadUrlSafely(context: Context, url: String): Boolean {
      if (!UpdateLogic.isAllowedGitHubHttpsUrl(url)) return false
      return try {
        val intent = Intent(Intent.ACTION_VIEW, url.toUri()).apply {
          addCategory(Intent.CATEGORY_BROWSABLE)
          if (context !is android.app.Activity) {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
          }
        }
        context.startActivity(intent)
        true
      } catch (_: Exception) {
        false
      }
    }
  }
}
