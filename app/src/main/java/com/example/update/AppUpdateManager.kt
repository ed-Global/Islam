package com.example.update

import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.BuildConfig
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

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
      )
    }
  }

  suspend fun setAutoCheckEnabled(enabled: Boolean) {
    context.appUpdateDataStore.edit { prefs ->
      prefs[Keys.AUTO_CHECK_ENABLED] = enabled
    }
    _uiState.update { it.copy(autoCheckEnabled = enabled) }
  }

  suspend fun snoozeAvailableUpdate() {
    val nowMs = clockMs()
    context.appUpdateDataStore.edit { prefs ->
      prefs[Keys.SNOOZED_UNTIL_MS] = nowMs + UpdateConfig.CHECK_INTERVAL_MS
    }
    _uiState.update { it.copy(bannerRelease = null) }
  }

  suspend fun skipVersion(versionName: String) {
    val clean = UpdateLogic.stripVersionPrefix(versionName)
    if (clean.isEmpty()) return
    context.appUpdateDataStore.edit { prefs ->
      prefs[Keys.SKIPPED_VERSION] = clean
    }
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
   * Runs a silent background check at most once per 24 hours when enabled, online, and not in
   * offline mode. All errors (network, HTTP 403 rate limit, malformed JSON) are silently ignored.
   */
  suspend fun checkAutomaticallyIfNeeded(
    isOfflineMode: Boolean,
    isNetworkAvailable: Boolean,
  ) {
    val prefs = prefsFlow.first()
    applyPrefsToUiState(prefs)

    val nowMs = clockMs()
    if (!UpdateLogic.shouldRunAutomaticCheck(
        featureEnabled = UpdateConfig.UPDATE_CHECK_ENABLED,
        autoCheckEnabled = prefs.autoCheckEnabled,
        isOfflineMode = isOfflineMode,
        isNetworkAvailable = isNetworkAvailable,
        lastCheckedAtMs = prefs.lastCheckAtMs,
        nowMs = nowMs,
      )
    ) {
      return
    }

    val result = fetchLatestRelease(currentVersionProvider())
    persistCheckResult(result, nowMs = nowMs, clearSnoozeOnUpdate = false)
    applyPrefsToUiState(prefsFlow.first())
  }

  /**
   * Runs an explicit user-triggered check regardless of the auto-check toggle or 24-hour window,
   * and exposes a clear Arabic status message for the Settings UI.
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
    if (isOfflineMode) {
      val msg = "وضع عدم الاتصال مفعّل. أوقفه أولًا للتحقق من التحديثات."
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
    persistCheckResult(result, nowMs = nowMs, clearSnoozeOnUpdate = true)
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
  ) {
    context.appUpdateDataStore.edit { prefs ->
      prefs[Keys.LAST_CHECK_AT_MS] = nowMs
      when (result) {
        is UpdateCheckResult.UpdateAvailable -> {
          prefs[Keys.CACHED_RELEASE_JSON] = UpdateLogic.encodeCachedRelease(result.release)
          prefs[Keys.LAST_CHECK_STATUS] = "available:${result.release.versionName}"
          if (clearSnoozeOnUpdate) {
            prefs[Keys.SNOOZED_UNTIL_MS] = 0L
          }
        }
        UpdateCheckResult.UpToDate, UpdateCheckResult.Skipped -> {
          prefs[Keys.CACHED_RELEASE_JSON] = ""
          prefs[Keys.LAST_CHECK_STATUS] = "up_to_date"
        }
        is UpdateCheckResult.Error -> {
          prefs[Keys.LAST_CHECK_STATUS] = "error"
        }
      }
    }
  }

  private suspend fun fetchLatestRelease(currentVersion: String): UpdateCheckResult =
    withContext(Dispatchers.IO) {
      var connection: HttpURLConnection? = null
      try {
        val url = URL(UpdateConfig.latestReleaseApiUrl())
        connection = (url.openConnection() as HttpURLConnection).apply {
          requestMethod = "GET"
          connectTimeout = UpdateConfig.CONNECT_TIMEOUT_MS
          readTimeout = UpdateConfig.READ_TIMEOUT_MS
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
