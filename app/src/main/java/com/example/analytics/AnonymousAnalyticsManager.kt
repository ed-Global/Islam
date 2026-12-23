package com.example.analytics

import android.content.Context
import android.os.Build
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.BuildConfig
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private val Context.appAnalyticsDataStore: DataStore<Preferences> by preferencesDataStore(
  name = "app_analytics_prefs",
)

data class AnonymousAnalyticsUiState(
  val enabled: Boolean = true,
)

/**
 * Manages the anonymous random install UUID, opt-out toggle (default ON), and silent daily ping
 * using a dedicated DataStore (`app_analytics_prefs`) so existing storage keys stay untouched.
 */
class AnonymousAnalyticsManager(
  private val context: Context,
  private val appVersionProvider: () -> String = { BuildConfig.VERSION_NAME },
  private val deviceModelProvider: () -> String = {
    runCatching {
      AnonymousAnalyticsLogic.formatDeviceModel(Build.MANUFACTURER, Build.MODEL)
    }.getOrDefault("")
  },
  private val clockMs: () -> Long = { System.currentTimeMillis() },
  private val baseUrlProvider: () -> String = { AnalyticsConfig.SUPABASE_URL },
  private val anonKeyProvider: () -> String = { AnalyticsConfig.SUPABASE_ANON_KEY },
  private val featureEnabledProvider: () -> Boolean = { AnalyticsConfig.ANALYTICS_ENABLED },
  private val retryDelayMs: Long = AnalyticsConfig.RETRY_DELAY_MS,
  private val delayFn: suspend (Long) -> Unit = { kotlinx.coroutines.delay(it) },
  private val httpSender: (suspend (url: String, headers: Map<String, String>, jsonBody: String) -> Int?)? = null,
) {

  private object Keys {
    val ANALYTICS_ENABLED = booleanPreferencesKey("analytics_enabled")
    val INSTALL_ID = stringPreferencesKey("analytics_install_id")
    val LAST_SENT_DAY = stringPreferencesKey("analytics_last_sent_day")
  }

  private val mutex = Mutex()
  private val _uiState = MutableStateFlow(AnonymousAnalyticsUiState())
  val uiState: StateFlow<AnonymousAnalyticsUiState> = _uiState.asStateFlow()

  val enabledFlow: Flow<Boolean> = context.appAnalyticsDataStore.data.map { prefs ->
    prefs[Keys.ANALYTICS_ENABLED] ?: true
  }

  suspend fun syncStateFromStore() {
    val enabled = enabledFlow.first()
    _uiState.update { it.copy(enabled = enabled) }
  }

  suspend fun setEnabled(enabled: Boolean) {
    context.appAnalyticsDataStore.edit { prefs ->
      prefs[Keys.ANALYTICS_ENABLED] = enabled
    }
    _uiState.update { it.copy(enabled = enabled) }
  }

  suspend fun getOrCreateInstallId(): String {
    val existing = context.appAnalyticsDataStore.data.first()[Keys.INSTALL_ID].orEmpty()
    if (existing.isNotBlank()) return existing
    var created = ""
    context.appAnalyticsDataStore.edit { prefs ->
      val current = prefs[Keys.INSTALL_ID].orEmpty()
      if (current.isNotBlank()) {
        created = current
      } else {
        created = UUID.randomUUID().toString()
        prefs[Keys.INSTALL_ID] = created
      }
    }
    return created
  }

  suspend fun getLastSentDayKey(): String =
    context.appAnalyticsDataStore.data.first()[Keys.LAST_SENT_DAY].orEmpty()

  /**
   * Generates/persists the anonymous UUID on first open, then sends at most one silent POST ping
   * per UTC day when enabled, online, and not in offline mode. Never throws or surfaces errors.
   */
  suspend fun sendDailyPingIfNeeded(
    isOfflineMode: Boolean,
    isNetworkAvailable: Boolean,
  ): Boolean = withContext(Dispatchers.IO) {
    mutex.withLock {
      try {
        val prefs = context.appAnalyticsDataStore.data.first()
        val userEnabled = prefs[Keys.ANALYTICS_ENABLED] ?: true
        _uiState.update { it.copy(enabled = userEnabled) }

        val installId = getOrCreateInstallId()
        val lastSentDay = prefs[Keys.LAST_SENT_DAY].orEmpty()
        val todayDay = AnonymousAnalyticsLogic.currentUtcDayKey(clockMs())
        val baseUrl = baseUrlProvider()
        val anonKey = anonKeyProvider()

        val shouldSend = AnonymousAnalyticsLogic.shouldSendPing(
          featureEnabled = featureEnabledProvider(),
          userEnabled = userEnabled,
          isOfflineMode = isOfflineMode,
          isNetworkAvailable = isNetworkAvailable,
          lastSentDayKey = lastSentDay,
          todayDayKey = todayDay,
          baseUrl = baseUrl,
          anonKey = anonKey,
        )
        if (!shouldSend) return@withLock false

        val endpointUrl = AnalyticsConfig.pingEndpointUrl(baseUrl)
        val headers = AnonymousAnalyticsLogic.buildPingHeaders(anonKey)
        val body = AnonymousAnalyticsLogic.buildPingPayloadJson(
          installId = installId,
          appVersion = appVersionProvider(),
          deviceModel = deviceModelProvider(),
        )

        val succeeded = AnonymousAnalyticsLogic.executePingWithRetry(
          maxAttempts = AnalyticsConfig.MAX_ATTEMPTS,
          retryDelayMs = retryDelayMs,
          delayFn = delayFn,
        ) {
          if (httpSender != null) {
            httpSender.invoke(endpointUrl, headers, body)
          } else {
            postJson(endpointUrl, headers, body)
          }
        }

        if (succeeded) {
          context.appAnalyticsDataStore.edit { editable ->
            editable[Keys.LAST_SENT_DAY] = todayDay
          }
        }
        succeeded
      } catch (ce: CancellationException) {
        throw ce
      } catch (_: Exception) {
        false
      }
    }
  }

  private fun postJson(
    endpointUrl: String,
    headers: Map<String, String>,
    jsonBody: String,
  ): Int? {
    var connection: HttpURLConnection? = null
    return try {
      val url = URL(endpointUrl)
      connection = (url.openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        connectTimeout = AnalyticsConfig.CONNECT_TIMEOUT_MS
        readTimeout = AnalyticsConfig.READ_TIMEOUT_MS
        doOutput = true
        headers.forEach { (key, value) ->
          setRequestProperty(key, value)
        }
      }
      val bytes = jsonBody.toByteArray(Charsets.UTF_8)
      connection.outputStream.use { out ->
        out.write(bytes)
        out.flush()
      }
      connection.responseCode
    } catch (_: Exception) {
      null
    } finally {
      connection?.disconnect()
    }
  }
}
