package com.example.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.audio.QuranAudioPlayerController
import com.example.data.AdhkarRepository
import com.example.data.AmbientBackgroundRepository
import com.example.data.DailyTasksRepository
import com.example.data.KhatmahRepository
import com.example.data.MushafRepository
import com.example.data.QuranAudioRepository
import com.example.analytics.AnonymousAnalyticsManager
import com.example.update.AppUpdateManager
import com.example.update.AppUpdateUiState
import com.example.model.AdhkarCategory
import com.example.model.NotificationSoundOption
import com.example.widgets.PrayerWidgetUpdater
import com.example.model.AfterPrayerCycleProgress
import com.example.model.AmbientBackgroundState
import com.example.model.AppSettings
import com.example.model.DailyTasksLogic
import com.example.model.DailyTasksPersistedState
import com.example.model.DailyTasksStreakState
import com.example.model.KhatmahPersistedState
import com.example.model.KhatmahStartType
import com.example.model.KhatmahStatus
import com.example.model.KhatmahType
import com.example.model.AppTab
import com.example.model.AppThemeId
import com.example.model.AudioPlaybackMode
import com.example.model.AudioPlayerUiState
import com.example.model.AudioQualityTier
import com.example.model.DownloadedSurahAudio
import com.example.model.QuranJuzData
import com.example.model.QuranReciterMoshaf
import com.example.model.SurahDownloadProgress
import com.example.model.DailyAdhkarProgress
import com.example.model.DefaultObligatoryPrayerIds
import com.example.model.DefaultTasbeehPresets
import com.example.model.DhikrFontChoice
import com.example.model.DhikrInfo
import com.example.model.DhikrItem
import com.example.model.GpsUiStatus
import com.example.model.HapticStrength
import com.example.model.HomeSubScreen
import com.example.model.IqamaIntervals
import com.example.model.AdhanMuezzin
import com.example.model.AdhanMuezzinCatalog
import com.example.model.AdhanPlaybackMode
import com.example.model.MushafBookmark
import com.example.model.MushafReadingPosition
import com.example.model.NotificationSettings
import com.example.model.NotificationType
import com.example.model.OnboardingFlags
import com.example.model.PrayerCalculationMethod
import com.example.model.PrayerCountry
import com.example.model.PrayerId
import com.example.model.PrayerMadhab
import com.example.model.PrayerSchedule
import com.example.model.PrayerSettings
import com.example.model.QuranVerse
import com.example.model.SurahContent
import com.example.model.SurahSummary
import com.example.model.TafsirSources
import com.example.model.TahfeezPersistedState
import com.example.model.TahfeezPlanConfig
import com.example.model.TahfeezPlanSummary
import com.example.model.TasbeehState
import com.example.model.ThemeMode
import com.example.model.computeNextAyahRef
import com.example.model.computePreviousAyahRef
import com.example.model.findNearestCity
import com.example.model.findPrayerCity
import com.example.audio.QuranPlaybackService
import com.example.notifications.AdhanAudioManager
import com.example.notifications.AdhanPreviewPlayer
import com.example.notifications.AdhanPreviewState
import com.example.notifications.AzkarNotificationManager
import com.example.notifications.NotificationScheduler
import com.example.security.AppIntegrityGuard
import com.example.security.BackupIntegrityHelper
import com.example.security.IntentSecurityHelper
import com.example.util.AFTER_PRAYER_CATEGORY_ID
import com.example.util.AdhanCalculator
import com.example.util.AfterPrayerCycle
import com.example.util.AfterPrayerCycleHelper
import com.example.util.FeedbackHelper
import com.example.util.GpsFetchResult
import com.example.util.LocationHelper
import com.example.util.KhatmahPlanner
import com.example.util.TahfeezPlanner
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Immutable
data class SearchableDhikr(
  val categoryId: String,
  val categoryTitle: String,
  val itemIndex: Int,
  val item: DhikrItem,
  val normalizedText: String,
)

private val ArabicDiacriticsRegex = Regex("[\\u064B-\\u065F\\u0670\\u06D6-\\u06ED\\u0640]")

fun normalizeArabicForSearch(input: String): String {
  if (input.isEmpty()) return ""
  return ArabicDiacriticsRegex.replace(input, "")
    .replace('أ', 'ا')
    .replace('إ', 'ا')
    .replace('آ', 'ا')
    .replace('ة', 'ه')
    .replace('ى', 'ي')
    .lowercase(Locale.ROOT)
    .trim()
}

enum class WelcomeStep {
  NONE,
  LOCATION_CHOICE,
  CITY_PICKER,
  NOTIFICATIONS,
  BATTERY_UNRESTRICTED,
  EXACT_ALARM,
}

fun shouldShowWhatsNewForVersion(lastSeenVersion: String?, currentVersion: String): Boolean {
  return currentVersion.isNotBlank() && lastSeenVersion != currentVersion
}

fun isLocationConfigured(
  prayerSettings: PrayerSettings,
  hasLocationPermission: Boolean,
): Boolean {
  val gpsReady = prayerSettings.useGpsLocation &&
    (prayerSettings.hasGpsCoordinates || hasLocationPermission)
  val manualReady = !prayerSettings.useGpsLocation &&
    prayerSettings.selectedCityId.isNotBlank()
  return gpsReady || manualReady
}

fun shouldShowWelcomeOnboarding(
  hasShownWelcome: Boolean,
  storedInstallTimeMillis: Long,
  currentInstallTimeMillis: Long,
  hasNotificationPermission: Boolean,
  hasLocationPermission: Boolean,
  isLocationConfigured: Boolean,
  isBatteryUnrestricted: Boolean = true,
  canScheduleExactAlarms: Boolean = true,
): Boolean {
  val shownForCurrentInstall =
    hasShownWelcome &&
      storedInstallTimeMillis > 0L &&
      storedInstallTimeMillis == currentInstallTimeMillis
  if (shownForCurrentInstall) return false

  val allGrantedAndLocationReady =
    hasNotificationPermission &&
      hasLocationPermission &&
      isLocationConfigured &&
      isBatteryUnrestricted &&
      canScheduleExactAlarms
  return !allGrantedAndLocationReady
}

fun resolveInitialWelcomeStep(
  hasLocationPermission: Boolean,
  sdkInt: Int,
  hasNotificationPermission: Boolean,
  isBatteryUnrestricted: Boolean = true,
  canScheduleExactAlarms: Boolean = true,
): WelcomeStep {
  if (!hasLocationPermission) {
    return WelcomeStep.LOCATION_CHOICE
  }
  return welcomeStepAfterLocationResolved(
    sdkInt = sdkInt,
    hasNotificationPermission = hasNotificationPermission,
    isBatteryUnrestricted = isBatteryUnrestricted,
    canScheduleExactAlarms = canScheduleExactAlarms,
  )
}

fun welcomeStepAfterLocationPermissionResult(
  granted: Boolean,
  sdkInt: Int,
  hasNotificationPermission: Boolean,
  isBatteryUnrestricted: Boolean = true,
  canScheduleExactAlarms: Boolean = true,
): WelcomeStep {
  if (!granted) return WelcomeStep.CITY_PICKER
  return welcomeStepAfterLocationResolved(
    sdkInt = sdkInt,
    hasNotificationPermission = hasNotificationPermission,
    isBatteryUnrestricted = isBatteryUnrestricted,
    canScheduleExactAlarms = canScheduleExactAlarms,
  )
}

fun welcomeStepAfterLocationResolved(
  sdkInt: Int,
  hasNotificationPermission: Boolean,
  isBatteryUnrestricted: Boolean = true,
  canScheduleExactAlarms: Boolean = true,
): WelcomeStep {
  val needsNotifPrompt = sdkInt >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission
  if (needsNotifPrompt) return WelcomeStep.NOTIFICATIONS
  return welcomeStepAfterNotificationsResolved(
    isBatteryUnrestricted = isBatteryUnrestricted,
    sdkInt = sdkInt,
    canScheduleExactAlarms = canScheduleExactAlarms,
  )
}

fun welcomeStepAfterNotificationsResolved(
  isBatteryUnrestricted: Boolean,
  sdkInt: Int = 0,
  canScheduleExactAlarms: Boolean = true,
): WelcomeStep {
  if (!isBatteryUnrestricted) return WelcomeStep.BATTERY_UNRESTRICTED
  return welcomeStepAfterBatteryResolved(
    sdkInt = sdkInt,
    canScheduleExactAlarms = canScheduleExactAlarms,
  )
}

fun welcomeStepAfterBatteryResolved(
  sdkInt: Int,
  canScheduleExactAlarms: Boolean,
): WelcomeStep {
  val needsExactAlarm = sdkInt >= Build.VERSION_CODES.S && !canScheduleExactAlarms
  return if (needsExactAlarm) WelcomeStep.EXACT_ALARM else WelcomeStep.NONE
}

fun shouldShowAdhanFeaturePrompt(
  hasShownAdhanFeaturePrompt: Boolean,
  hasShownWelcome: Boolean,
  storedInstallTimeMillis: Long,
  currentInstallTimeMillis: Long,
  isWelcomeDialogActive: Boolean,
): Boolean {
  if (hasShownAdhanFeaturePrompt || isWelcomeDialogActive) return false
  return hasShownWelcome &&
    storedInstallTimeMillis > 0L &&
    storedInstallTimeMillis == currentInstallTimeMillis
}

fun selectCityForPrayerSettings(
  current: PrayerSettings,
  cityId: String,
): PrayerSettings {
  val city = findPrayerCity(cityId)
  val countryChanged = city.country != current.selectedCountry
  return current.copy(
    selectedCountry = city.country,
    selectedCityId = city.id,
    calculationMethod = if (countryChanged || !current.isMethodManuallyOverridden) {
      city.country.defaultMethod
    } else {
      current.calculationMethod
    },
    isMethodManuallyOverridden = if (countryChanged) false else current.isMethodManuallyOverridden,
    useGpsLocation = false,
    hasPromptedLocationPermission = true,
  )
}

data class ExactAlarmSyncOutcome(
  val updatedSettings: NotificationSettings,
  val settingsChanged: Boolean,
  val shouldReschedule: Boolean,
  val feedbackMessage: String?,
  val clearPendingRequest: Boolean,
)

fun resolveExactAlarmStateOnSync(
  current: NotificationSettings,
  sdkInt: Int,
  canScheduleExactNow: Boolean,
  prevCanScheduleExact: Boolean,
  awaitingPermissionGrant: Boolean,
): ExactAlarmSyncOutcome {
  if (awaitingPermissionGrant) {
    return if (canScheduleExactNow) {
      val updated = current.copy(
        exactAlarmEnabled = true,
        exactAlarmUserDisabled = false,
      )
      ExactAlarmSyncOutcome(
        updatedSettings = updated,
        settingsChanged = updated != current,
        shouldReschedule = true,
        feedbackMessage = null,
        clearPendingRequest = true,
      )
    } else {
      val updated = current.copy(
        exactAlarmEnabled = false,
      )
      ExactAlarmSyncOutcome(
        updatedSettings = updated,
        settingsChanged = updated != current,
        shouldReschedule = prevCanScheduleExact != canScheduleExactNow || current.exactAlarmEnabled,
        feedbackMessage = "لم يُمنح الإذن",
        clearPendingRequest = true,
      )
    }
  }

  if (!canScheduleExactNow && current.exactAlarmEnabled) {
    val updated = current.copy(exactAlarmEnabled = false)
    return ExactAlarmSyncOutcome(
      updatedSettings = updated,
      settingsChanged = true,
      shouldReschedule = true,
      feedbackMessage = null,
      clearPendingRequest = false,
    )
  }

  val osNewlyGranted = !prevCanScheduleExact && canScheduleExactNow
  val autoEnableWhenPermitted = canScheduleExactNow
  if (
    (osNewlyGranted || autoEnableWhenPermitted) &&
    !current.exactAlarmEnabled &&
    !current.exactAlarmUserDisabled
  ) {
    val updated = current.copy(exactAlarmEnabled = true)
    return ExactAlarmSyncOutcome(
      updatedSettings = updated,
      settingsChanged = true,
      shouldReschedule = true,
      feedbackMessage = null,
      clearPendingRequest = false,
    )
  }

  return ExactAlarmSyncOutcome(
    updatedSettings = current,
    settingsChanged = false,
    shouldReschedule = prevCanScheduleExact != canScheduleExactNow,
    feedbackMessage = null,
    clearPendingRequest = false,
  )
}

class AdhkarViewModel(application: Application) : AndroidViewModel(application) {

  private val repository = AdhkarRepository(application)
  private val mushafRepository = MushafRepository(application)
  private val ambientBackgroundRepository = AmbientBackgroundRepository(application)
  private val dailyTasksRepository = DailyTasksRepository(application)
  private val khatmahRepository = KhatmahRepository(application)
  private val feedback = FeedbackHelper(application)
  val currentInstallTimeMillis: Long = repository.getPackageFirstInstallTimeMillis()

  private val _dailyTasksState = MutableStateFlow(DailyTasksPersistedState())
  val dailyTasksState: StateFlow<DailyTasksPersistedState> = _dailyTasksState.asStateFlow()

  private val _dailyTasksStreakState = MutableStateFlow(DailyTasksStreakState())
  val dailyTasksStreakState: StateFlow<DailyTasksStreakState> = _dailyTasksStreakState.asStateFlow()

  private val _khatmahState = MutableStateFlow(KhatmahPersistedState())
  val khatmahState: StateFlow<KhatmahPersistedState> = _khatmahState.asStateFlow()

  private val _khatmahOpenWizardFlag = MutableStateFlow(false)
  val khatmahOpenWizardFlag: StateFlow<Boolean> = _khatmahOpenWizardFlag.asStateFlow()

  private val _pageToSurahNameMap = MutableStateFlow<Map<Int, String>>(emptyMap())
  val pageToSurahNameMap: StateFlow<Map<Int, String>> = _pageToSurahNameMap.asStateFlow()

  private val _ambientBackgroundState = MutableStateFlow(AmbientBackgroundState())
  val ambientBackgroundState: StateFlow<AmbientBackgroundState> =
    _ambientBackgroundState.asStateFlow()

  private val _isAmbientModeOpen = MutableStateFlow(false)
  val isAmbientModeOpen: StateFlow<Boolean> = _isAmbientModeOpen.asStateFlow()

  private val _activeAmbientAyahText = MutableStateFlow<String?>(null)
  val activeAmbientAyahText: StateFlow<String?> = _activeAmbientAyahText.asStateFlow()

  private val _ambientSyncedPrefs = MutableStateFlow(com.example.data.PersistedAmbientBackgroundPrefs())
  val ambientSyncedPrefs: StateFlow<com.example.data.PersistedAmbientBackgroundPrefs> =
    _ambientSyncedPrefs.asStateFlow()

  private val _activeAmbientSurahContent = MutableStateFlow<SurahContent?>(null)
  val activeAmbientSurahContent: StateFlow<SurahContent?> = _activeAmbientSurahContent.asStateFlow()

  private val _activeAmbientTafsirMap = MutableStateFlow<Map<Int, String>>(emptyMap())
  val activeAmbientTafsirMap: StateFlow<Map<Int, String>> = _activeAmbientTafsirMap.asStateFlow()

  private val _surahSummaries = MutableStateFlow<List<SurahSummary>>(emptyList())
  val surahSummaries: StateFlow<List<SurahSummary>> = _surahSummaries.asStateFlow()

  private val audioController = com.example.audio.QuranAudioControllerHolder.getOrCreate(
    application = application,
    surahSummariesProvider = { _surahSummaries.value },
  )
  val audioUiState: StateFlow<AudioPlayerUiState> = audioController.uiState
  val downloadedAudios: StateFlow<List<DownloadedSurahAudio>> = audioController.downloadedAudios
  val downloadProgressMap: StateFlow<Map<String, SurahDownloadProgress>> =
    audioController.downloadProgressMap
  val downloadQueueState: StateFlow<com.example.model.FullDownloadQueueState> =
    audioController.downloadQueueState

  val timingsBackfillState: StateFlow<com.example.audio.TimingsBackfillState> =
    audioController.timingsBackfillState

  val timingsReadyCountByReciter: StateFlow<Map<String, Int>> =
    audioController.timingsReadyCountByReciter

  fun startTimingsBackfillNow() = audioController.startTimingsBackfillNow()

  fun refreshTimingsReadiness() = audioController.refreshTimingsReadiness()

  fun isAudioNetworkAvailable(): Boolean = audioController.isAudioNetworkAvailable()

  private val updateManager = AppUpdateManager(application)
  val updateUiState: StateFlow<AppUpdateUiState> = updateManager.uiState

  private val _updateDialogShownThisSession = MutableStateFlow(false)
  val updateDialogShownThisSession: StateFlow<Boolean> = _updateDialogShownThisSession.asStateFlow()

  private val _pendingOpenUpdateDialog = MutableStateFlow(false)
  val pendingOpenUpdateDialog: StateFlow<Boolean> = _pendingOpenUpdateDialog.asStateFlow()

  private val _updateSimFeedback = MutableStateFlow<String?>(null)
  val updateSimFeedback: StateFlow<String?> = _updateSimFeedback.asStateFlow()

  private val analyticsManager = AnonymousAnalyticsManager(application)

  fun setAutoUpdateCheckEnabled(enabled: Boolean) {
    viewModelScope.launch(Dispatchers.IO + NonCancellable) {
      updateManager.setAutoCheckEnabled(enabled)
      if (enabled) {
        runCatching {
          com.example.update.UpdateNotificationAndScheduler.ensureDailyUpdateCheckScheduled(getApplication())
        }
      }
    }
  }

  fun setUpdateNotifyEnabled(enabled: Boolean) {
    viewModelScope.launch(Dispatchers.IO + NonCancellable) {
      updateManager.setNotifyEnabled(enabled)
      if (!enabled) {
        com.example.update.UpdateNotificationAndScheduler.cancelUpdateNotification(getApplication())
      }
    }
  }

  fun markUpdateDialogShownThisSession() {
    _updateDialogShownThisSession.value = true
  }

  fun requestOpenUpdateDialogFromNotification() {
    _pendingOpenUpdateDialog.value = true
  }

  fun consumePendingOpenUpdateDialog() {
    _pendingOpenUpdateDialog.value = false
  }

  fun simulateUpdateForTesting() {
    viewModelScope.launch(Dispatchers.IO + NonCancellable) {
      if (IntentSecurityHelper.getCachedInstallSecret() == null) {
        repository.ensureInternalIntentSecret()
      }
      val release = updateManager.simulateUpdateAvailable()
      _updateDialogShownThisSession.value = false
      val notified = updateManager.maybeShowUpdateNotification(release)
      _pendingOpenUpdateDialog.value = true
      _updateSimFeedback.value = if (notified) {
        "تم تفعيل المحاكاة (${release.versionName}) وإرسال الإشعار."
      } else {
        "تم تفعيل المحاكاة (${release.versionName})؛ تعذر إرسال الإشعار (تحقق من إذن الإشعارات أو تفعيل إشعار التحديث)."
      }
    }
  }

  fun clearSimulatedUpdate() {
    viewModelScope.launch(Dispatchers.IO + NonCancellable) {
      updateManager.clearSimulatedUpdate()
      _pendingOpenUpdateDialog.value = false
      _updateDialogShownThisSession.value = false
      _updateSimFeedback.value = "تم مسح المحاكاة وإلغاء الإشعار."
    }
  }

  fun checkForUpdatesManually() {
    viewModelScope.launch {
      updateManager.checkManually(
        isOfflineMode = audioUiState.value.offlineModeEnabled,
        isNetworkAvailable = isAudioNetworkAvailable(),
      )
    }
  }

  fun snoozeAvailableUpdate() {
    viewModelScope.launch(Dispatchers.IO + NonCancellable) {
      updateManager.snoozeAvailableUpdate()
    }
  }

  fun skipAvailableUpdate(versionName: String) {
    viewModelScope.launch(Dispatchers.IO + NonCancellable) {
      updateManager.skipVersion(versionName)
    }
  }

  fun clearManualUpdateMessage() = updateManager.clearManualMessage()

  fun openUpdateDownloadUrl(context: android.content.Context, url: String): Boolean =
    AppUpdateManager.openDownloadUrlSafely(context, url)

  val perAyahReadyByReciter: StateFlow<Map<String, Set<Int>>> =
    audioController.perAyahReadyByReciter

  val perAyahDownloadState: StateFlow<com.example.model.PerAyahDownloadState> =
    audioController.perAyahDownloadState

  val syncReport: StateFlow<com.example.audio.SyncAccuracyReport?> =
    audioController.syncReport

  val isRunningSyncDiagnostic: StateFlow<Boolean> =
    audioController.isRunningSyncDiagnostic

  val syncDiagnosticProgress: StateFlow<String?> =
    audioController.syncDiagnosticProgress

  fun runSyncAccuracyDiagnostic(reciterKey: String, surahId: Int, surahNameAr: String) =
    audioController.runSyncAccuracyDiagnostic(reciterKey, surahId, surahNameAr)

  fun estimatePerAyahRedownloadSize(reciterKey: String, onResult: (Long) -> Unit) =
    audioController.estimatePerAyahRedownloadSize(reciterKey, onResult)

  fun startPerAyahRedownloadForReciter(reciterKey: String) =
    audioController.startPerAyahRedownloadForReciter(reciterKey)

  fun cancelPerAyahRedownload() =
    audioController.cancelPerAyahRedownload()
  val fullDownloadEstimate: StateFlow<com.example.model.FullDownloadEstimate?> =
    audioController.fullDownloadEstimate
  val isEstimatingDownloadSize: StateFlow<Boolean> =
    audioController.isEstimatingDownloadSize
  val showFullDownloadReciterPicker: StateFlow<Boolean> =
    audioController.showFullDownloadReciterPicker
  val selectedFullDownloadReciter: StateFlow<QuranReciterMoshaf?> =
    audioController.selectedFullDownloadReciter
  val selectedFullDownloadQuality: StateFlow<AudioQualityTier?> =
    audioController.selectedFullDownloadQuality

  private var defaultCategories: List<AdhkarCategory> = emptyList()
  private val _customAdhkarOrder = MutableStateFlow<Map<String, List<String>>>(emptyMap())
  val customAdhkarOrder: StateFlow<Map<String, List<String>>> = _customAdhkarOrder.asStateFlow()

  private val _categories = MutableStateFlow<List<AdhkarCategory>>(emptyList())
  val categories: StateFlow<List<AdhkarCategory>> = _categories.asStateFlow()

  private val _dhikrInfoMap = MutableStateFlow<Map<String, DhikrInfo>>(emptyMap())
  val dhikrInfoMap: StateFlow<Map<String, DhikrInfo>> = _dhikrInfoMap.asStateFlow()

  private val _searchIndex = MutableStateFlow<List<SearchableDhikr>>(emptyList())
  val searchIndex: StateFlow<List<SearchableDhikr>> = _searchIndex.asStateFlow()

  private val _settings = MutableStateFlow(AppSettings())
  val settings: StateFlow<AppSettings> = _settings.asStateFlow()

  private val _dailyProgress = MutableStateFlow(
    DailyAdhkarProgress(date = repository.currentDateKey()),
  )
  val dailyProgress: StateFlow<DailyAdhkarProgress> = _dailyProgress.asStateFlow()

  private val _afterPrayerProgress = MutableStateFlow(AfterPrayerCycleProgress())
  val afterPrayerProgress: StateFlow<AfterPrayerCycleProgress> = _afterPrayerProgress.asStateFlow()

  private val _tasbeehState = MutableStateFlow(
    TasbeehState(lastDate = repository.currentDateKey()),
  )
  val tasbeehState: StateFlow<TasbeehState> = _tasbeehState.asStateFlow()

  private val _prayerSettings = MutableStateFlow(PrayerSettings())
  val prayerSettings: StateFlow<PrayerSettings> = _prayerSettings.asStateFlow()

  private val _prayerSchedule = MutableStateFlow(
    AdhanCalculator.calculateSchedule(PrayerSettings()),
  )
  val prayerSchedule: StateFlow<PrayerSchedule> = _prayerSchedule.asStateFlow()

  private val _currentAfterPrayerCycle = MutableStateFlow(
    AfterPrayerCycleHelper.resolveCurrentCycle(PrayerSettings()),
  )
  val currentAfterPrayerCycle: StateFlow<AfterPrayerCycle> =
    _currentAfterPrayerCycle.asStateFlow()

  private val _openedAfterPrayerCycle = MutableStateFlow<AfterPrayerCycle?>(null)
  val openedAfterPrayerCycle: StateFlow<AfterPrayerCycle?> =
    _openedAfterPrayerCycle.asStateFlow()

  private val _gpsStatus = MutableStateFlow(GpsUiStatus.IDLE)
  val gpsStatus: StateFlow<GpsUiStatus> = _gpsStatus.asStateFlow()

  private val _prayerSettingsLoaded = MutableStateFlow(false)
  val prayerSettingsLoaded: StateFlow<Boolean> = _prayerSettingsLoaded.asStateFlow()

  private val _notificationSettings = MutableStateFlow(NotificationSettings())
  val notificationSettings: StateFlow<NotificationSettings> = _notificationSettings.asStateFlow()

  private val _notificationSettingsLoaded = MutableStateFlow(false)
  val notificationSettingsLoaded: StateFlow<Boolean> = _notificationSettingsLoaded.asStateFlow()

  private val _exactAlarmFeedback = MutableStateFlow<String?>(null)
  val exactAlarmFeedback: StateFlow<String?> = _exactAlarmFeedback.asStateFlow()

  private val _downloadedMuezzinIds = MutableStateFlow<Set<String>>(emptySet())
  val downloadedMuezzinIds: StateFlow<Set<String>> = _downloadedMuezzinIds.asStateFlow()

  private val _downloadingMuezzinId = MutableStateFlow<String?>(null)
  val downloadingMuezzinId: StateFlow<String?> = _downloadingMuezzinId.asStateFlow()

  private val _adhanDownloadMessage = MutableStateFlow<Pair<String, Boolean>?>(null)
  val adhanDownloadMessage: StateFlow<Pair<String, Boolean>?> = _adhanDownloadMessage.asStateFlow()

  private val adhanPreviewPlayer = AdhanPreviewPlayer(getApplication(), viewModelScope)
  val adhanPreviewState: StateFlow<AdhanPreviewState> = adhanPreviewPlayer.state

  val isFullAdhanPlaying: StateFlow<Boolean> = QuranPlaybackService.isAdhanPlaying

  private val _currentTab = MutableStateFlow(AppTab.HOME)
  val currentTab: StateFlow<AppTab> = _currentTab.asStateFlow()

  private val _homeSubScreen = MutableStateFlow(HomeSubScreen.NONE)
  val homeSubScreen: StateFlow<HomeSubScreen> = _homeSubScreen.asStateFlow()

  private val _isQuranListenOpen = MutableStateFlow(false)
  val isQuranListenOpen: StateFlow<Boolean> = _isQuranListenOpen.asStateFlow()

  private val _isRecitersScreenOpen = MutableStateFlow(false)
  val isRecitersScreenOpen: StateFlow<Boolean> = _isRecitersScreenOpen.asStateFlow()

  private val _dhikrHeaderAyahText = MutableStateFlow("")
  val dhikrHeaderAyahText: StateFlow<String> = _dhikrHeaderAyahText.asStateFlow()

  private val _activeCategoryId = MutableStateFlow<String?>(null)
  val activeCategoryId: StateFlow<String?> = _activeCategoryId.asStateFlow()

  private val _currentDhikrIndex = MutableStateFlow(0)
  val currentDhikrIndex: StateFlow<Int> = _currentDhikrIndex.asStateFlow()

  private val _showCategoryCompleted = MutableStateFlow(false)
  val showCategoryCompleted: StateFlow<Boolean> = _showCategoryCompleted.asStateFlow()

  // Mushaf states

  private val _activeSurahContent = MutableStateFlow<SurahContent?>(null)
  val activeSurahContent: StateFlow<SurahContent?> = _activeSurahContent.asStateFlow()

  private val _activeTafsirMap = MutableStateFlow<Map<Int, String>>(emptyMap())
  val activeTafsirMap: StateFlow<Map<Int, String>> = _activeTafsirMap.asStateFlow()

  private val _activeTafsirSlug = MutableStateFlow(TafsirSources.defaultSource.slug)
  val activeTafsirSlug: StateFlow<String> = _activeTafsirSlug.asStateFlow()

  private val _isSurahLoading = MutableStateFlow(false)
  val isSurahLoading: StateFlow<Boolean> = _isSurahLoading.asStateFlow()

  private val _isTafsirLoading = MutableStateFlow(false)
  val isTafsirLoading: StateFlow<Boolean> = _isTafsirLoading.asStateFlow()

  private val _selectedAyahId = MutableStateFlow<Int?>(null)
  val selectedAyahId: StateFlow<Int?> = _selectedAyahId.asStateFlow()

  private val _pendingScrollToAyahId = MutableStateFlow<Int?>(null)
  val pendingScrollToAyahId: StateFlow<Int?> = _pendingScrollToAyahId.asStateFlow()

  val listUiMemory = ListUiStateMemory()

  private val _pendingMushafScrollToSurahId = MutableStateFlow<Int?>(null)
  val pendingMushafScrollToSurahId: StateFlow<Int?> = _pendingMushafScrollToSurahId.asStateFlow()

  private val _mushafReadingPosition = MutableStateFlow<MushafReadingPosition?>(null)
  val mushafReadingPosition: StateFlow<MushafReadingPosition?> = _mushafReadingPosition.asStateFlow()

  private val _mushafBookmarks = MutableStateFlow<List<MushafBookmark>>(emptyList())
  val mushafBookmarks: StateFlow<List<MushafBookmark>> = _mushafBookmarks.asStateFlow()

  private val _tahfeezState = MutableStateFlow(TahfeezPersistedState())
  val tahfeezState: StateFlow<TahfeezPersistedState> = _tahfeezState.asStateFlow()

  private val _showWhatsNew = MutableStateFlow(false)
  val showWhatsNew: StateFlow<Boolean> = _showWhatsNew.asStateFlow()

  private val _hasSeenDhikrInfoHint = MutableStateFlow(true)
  val hasSeenDhikrInfoHint: StateFlow<Boolean> = _hasSeenDhikrInfoHint.asStateFlow()

  private val _onboardingFlags = MutableStateFlow(OnboardingFlags())
  val onboardingFlags: StateFlow<OnboardingFlags> = _onboardingFlags.asStateFlow()

  private val _onboardingFlagsLoaded = MutableStateFlow(false)
  val onboardingFlagsLoaded: StateFlow<Boolean> = _onboardingFlagsLoaded.asStateFlow()

  private val _integrityWarning = MutableStateFlow<String?>(null)
  val integrityWarning: StateFlow<String?> = _integrityWarning.asStateFlow()

  private var autoAdvanceJob: Job? = null
  private var saveSettingsJob: Job? = null
  private var saveProgressJob: Job? = null
  private var saveAfterPrayerProgressJob: Job? = null
  private var saveTasbeehJob: Job? = null
  private var savePrayerSettingsJob: Job? = null
  private var saveNotificationSettingsJob: Job? = null
  private var saveReadingPosJob: Job? = null
  private var openSurahJob: Job? = null
  private var openPageJob: Job? = null
  private var tafsirLoadJob: Job? = null
  private var rescheduleJob: Job? = null
  private var gpsRefreshJob: Job? = null

  private var lastKnownTimeZoneId: String = TimeZone.getDefault().id
  private var hasDirtySettings = false
  private var hasDirtyProgress = false
  private var hasDirtyAfterPrayerProgress = false
  private var hasDirtyTasbeeh = false
  private var hasDirtyPrayerSettings = false
  private var hasDirtyNotificationSettings = false
  private var hasDirtyReadingPosition = false
  private var awaitingExactAlarmPermissionGrant = false

  init {
    viewModelScope.launch(Dispatchers.IO) {
      val offlineEnabled = runCatching {
        QuranAudioRepository(getApplication()).preferencesFlow.first().offlineModeEnabled
      }.getOrDefault(false)
      val networkAvailable = isAudioNetworkAvailable()
      launch {
        runCatching {
          com.example.update.UpdateNotificationAndScheduler.createUpdateChannel(getApplication())
          com.example.update.UpdateNotificationAndScheduler.ensureDailyUpdateCheckScheduled(getApplication())
        }
        if (IntentSecurityHelper.getCachedInstallSecret() == null) {
          runCatching { repository.ensureInternalIntentSecret() }
        }
        val availableRelease = updateManager.checkAutomaticallyIfNeeded(
          isOfflineMode = offlineEnabled,
          isNetworkAvailable = networkAvailable,
        )
        runCatching {
          updateManager.maybeShowUpdateNotification(availableRelease)
        }
      }
      launch {
        analyticsManager.sendDailyPingIfNeeded(
          isOfflineMode = offlineEnabled,
          isNetworkAvailable = networkAvailable,
        )
      }
    }

    viewModelScope.launch {
      dailyTasksRepository.stateFlow.collect { state ->
        _dailyTasksState.value = state
      }
    }

    viewModelScope.launch {
      dailyTasksRepository.streakStateFlow.collect { state ->
        _dailyTasksStreakState.value = state
      }
    }

    viewModelScope.launch {
      khatmahRepository.stateFlow.collect { state ->
        _khatmahState.value = state
      }
    }

    viewModelScope.launch {
      ambientBackgroundRepository.prefsFlow.collect { prefs ->
        _ambientSyncedPrefs.value = prefs
        _ambientBackgroundState.value = _ambientBackgroundState.value.copy(
          activeId = prefs.activeId,
          customBackgrounds = prefs.customBackgrounds,
        )
      }
    }

    viewModelScope.launch {
      var lastLookupKey: Pair<Int, Int>? = null
      var lastLoadedSurahId: Int? = null
      audioUiState.collect { state ->
        val surahId = state.activeSurahId
        val ayahId = state.activeAyahId
        if (surahId != lastLoadedSurahId) {
          lastLoadedSurahId = surahId
          _activeAmbientTafsirMap.value = emptyMap()
          _activeAmbientSurahContent.value = if (surahId != null && surahId in 1..114) {
            mushafRepository.loadSurahContent(surahId)
          } else {
            null
          }
        }
        val key = if (surahId != null && ayahId != null && ayahId > 0) {
          surahId to ayahId
        } else {
          null
        }
        if (key == lastLookupKey) return@collect
        lastLookupKey = key
        if (key == null) {
          _activeAmbientAyahText.value = null
        } else {
          _activeAmbientAyahText.value = mushafRepository.getSurahAyahText(key.first, key.second)
        }
      }
    }

    viewModelScope.launch {
      val loadedCategories = repository.loadCategoriesAsync()
      defaultCategories = loadedCategories
      applyCustomOrderAndPublish(loadedCategories, _customAdhkarOrder.value)

      launch {
        repository.customAdhkarOrderFlow.collect { orderMap ->
          _customAdhkarOrder.value = orderMap
          if (defaultCategories.isNotEmpty()) {
            applyCustomOrderAndPublish(defaultCategories, orderMap)
          }
        }
      }

      launch(Dispatchers.Default) {
        val indexed = loadedCategories.flatMap { cat ->
          cat.items.mapIndexed { idx, item ->
            SearchableDhikr(
              categoryId = cat.id,
              categoryTitle = cat.title,
              itemIndex = idx,
              item = item,
              normalizedText = normalizeArabicForSearch("${cat.title} ${item.text} ${item.note.orEmpty()}"),
            )
          }
        }
        _searchIndex.value = indexed
      }
      val loadedInfo = repository.loadDhikrInfoMapAsync()
      _dhikrInfoMap.value = loadedInfo
    }

    viewModelScope.launch(Dispatchers.IO) {
      repository.ensureInternalIntentSecret()
      val integrityReport = AppIntegrityGuard.verifyAppIntegrity(getApplication())
      _integrityWarning.value = integrityReport.warningMessageAr

      val initialSettings = repository.settingsFlow.first()
      val initialProgress = repository.progressFlow.first()
      val initialAfterPrayer = repository.afterPrayerProgressFlow.first()
      val initialTasbeeh = repository.tasbeehFlow.first()
      val initialPrayerSettings = repository.prayerSettingsFlow.first()
      val initialNotifSettings = repository.notificationSettingsFlow.first()
      val lastSeenVersion = repository.lastSeenVersionNameFlow.first()
      val hasSeenInfoHint = repository.hasSeenDhikrInfoHintFlow.first()
      val initialOnboarding = repository.onboardingFlagsFlow.first()
      if (!hasDirtySettings) _settings.value = initialSettings
      if (!hasDirtyProgress) _dailyProgress.value = initialProgress
      if (!hasDirtyAfterPrayerProgress) _afterPrayerProgress.value = initialAfterPrayer
      if (!hasDirtyTasbeeh) _tasbeehState.value = initialTasbeeh
      if (!hasDirtyPrayerSettings) {
        _prayerSettings.value = initialPrayerSettings
        val now = System.currentTimeMillis()
        _prayerSchedule.value = AdhanCalculator.calculateSchedule(initialPrayerSettings, now)
        _currentAfterPrayerCycle.value =
          AfterPrayerCycleHelper.resolveCurrentCycle(initialPrayerSettings, now)
      }
      if (!hasDirtyNotificationSettings) {
        _notificationSettings.value = initialNotifSettings
      }
      _onboardingFlags.value = initialOnboarding
      _hasSeenDhikrInfoHint.value = hasSeenInfoHint
      if (shouldShowWhatsNewForVersion(lastSeenVersion, BuildConfig.VERSION_NAME)) {
        _showWhatsNew.value = true
      }
      _onboardingFlagsLoaded.value = true
      _prayerSettingsLoaded.value = true
      _notificationSettingsLoaded.value = true
      _downloadedMuezzinIds.value = AdhanAudioManager.downloadedIds(getApplication())
      rescheduleNotifications()
    }

    viewModelScope.launch(Dispatchers.IO) {
      val initialReadingPos = mushafRepository.readingPositionFlow.first()
      val initialBookmarks = mushafRepository.bookmarksFlow.first()
      val initialTahfeez = mushafRepository.tahfeezStateFlow.first()
      val surahs = mushafRepository.loadSurahSummaries()
      val pageMap = mushafRepository.buildPageToSurahNameMap()
      val headerAyah = mushafRepository.getSurahAyahText(33, 41).orEmpty()
      if (!hasDirtyReadingPosition) {
        _mushafReadingPosition.value = initialReadingPos
      }
      _mushafBookmarks.value = initialBookmarks
      _tahfeezState.value = initialTahfeez
      _surahSummaries.value = surahs
      _pageToSurahNameMap.value = pageMap
      _dhikrHeaderAyahText.value = headerAyah

      // One-time safe migration from legacy simple "الورد اليومي" to OPEN Khatmah
      val alreadyMigrated = khatmahRepository.hasMigratedFromSimpleWird()
      if (!alreadyMigrated) {
        val currentKhatmah = khatmahRepository.stateFlow.first()
        val legacyDaily = dailyTasksRepository.stateFlow.first()
        val legacyWirdEnabled = DailyTasksLogic.TASK_DAILY_WIRD in legacyDaily.enabledOptionalIds
        val todayKey = resolveCurrentFajrDayKey()
        val migrated = KhatmahPlanner.migrateFromSimpleWirdIfNeeded(
          existing = currentKhatmah,
          alreadyMigrated = false,
          legacyWirdEnabled = legacyWirdEnabled,
          legacyWirdPages = legacyDaily.dailyWirdPages,
          lastReadingPage = initialReadingPos?.pageNumber ?: 0,
          todayDateKey = todayKey,
        )
        khatmahRepository.markMigrationChecked(migrated)
        if (migrated != null) {
          _khatmahState.value = migrated
        }
      }
    }
  }

  private fun currentPrayerDateKey(): String {
    val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
      timeZone = _prayerSettings.value.resolvedTimeZone()
    }
    return fmt.format(Date())
  }

  fun refreshDateIfNeeded() {
    val now = System.currentTimeMillis()
    val latest = repository.currentDateKey()
    val currentTzId = TimeZone.getDefault().id
    val tzChanged = currentTzId != lastKnownTimeZoneId
    if (tzChanged) {
      lastKnownTimeZoneId = currentTzId
    }
    var shouldReschedule = false
    if (_dailyProgress.value.date != latest) {
      _dailyProgress.value = DailyAdhkarProgress(date = latest)
      scheduleSaveProgress()
      shouldReschedule = true
    }
    val curTasbeeh = _tasbeehState.value
    if (curTasbeeh.lastDate != latest) {
      _tasbeehState.value = curTasbeeh.copy(todayTotal = 0, lastDate = latest)
      scheduleSaveTasbeeh()
      shouldReschedule = true
    }
    if (tzChanged || _prayerSchedule.value.dateKey != currentPrayerDateKey()) {
      recalculatePrayerSchedule()
      shouldReschedule = true
    }
    val resolvedCycle = AfterPrayerCycleHelper.resolveCurrentCycle(_prayerSettings.value, now)
    if (_currentAfterPrayerCycle.value != resolvedCycle) {
      _currentAfterPrayerCycle.value = resolvedCycle
    }
    if (shouldReschedule && _prayerSettingsLoaded.value && _notificationSettingsLoaded.value) {
      rescheduleNotifications()
    }
  }

  fun recalculatePrayerScheduleIfDateChanged() {
    val now = System.currentTimeMillis()
    val resolvedCycle = AfterPrayerCycleHelper.resolveCurrentCycle(_prayerSettings.value, now)
    if (_currentAfterPrayerCycle.value != resolvedCycle) {
      _currentAfterPrayerCycle.value = resolvedCycle
    }
    if (_prayerSchedule.value.dateKey != currentPrayerDateKey()) {
      refreshDateIfNeeded()
    }
  }

  private fun recalculatePrayerSchedule(nowMillis: Long = System.currentTimeMillis()) {
    val snapshot = _prayerSettings.value
    _prayerSchedule.value = AdhanCalculator.calculateSchedule(snapshot, nowMillis)
    _currentAfterPrayerCycle.value = AfterPrayerCycleHelper.resolveCurrentCycle(snapshot, nowMillis)
    viewModelScope.launch(Dispatchers.IO) {
      try {
        PrayerWidgetUpdater.updateAllWidgets(getApplication(), snapshot, nowMillis)
      } catch (_: Exception) {
        // Widget update must never interrupt UI state updates
      }
    }
  }

  fun flushPendingWrites() {
    val flushSettings = hasDirtySettings
    val flushProgress = hasDirtyProgress
    val flushAfterPrayer = hasDirtyAfterPrayerProgress
    val flushTasbeeh = hasDirtyTasbeeh
    val flushPrayer = hasDirtyPrayerSettings
    val flushNotif = hasDirtyNotificationSettings
    val flushReadingPos = hasDirtyReadingPosition
    if (
      !flushSettings &&
      !flushProgress &&
      !flushAfterPrayer &&
      !flushTasbeeh &&
      !flushPrayer &&
      !flushNotif &&
      !flushReadingPos
    ) {
      return
    }

    saveSettingsJob?.cancel()
    saveProgressJob?.cancel()
    saveAfterPrayerProgressJob?.cancel()
    saveTasbeehJob?.cancel()
    savePrayerSettingsJob?.cancel()
    saveNotificationSettingsJob?.cancel()
    saveReadingPosJob?.cancel()

    val settingsSnapshot = _settings.value
    val progressSnapshot = _dailyProgress.value
    val afterPrayerSnapshot = _afterPrayerProgress.value
    val tasbeehSnapshot = _tasbeehState.value
    val prayerSnapshot = _prayerSettings.value
    val notifSnapshot = _notificationSettings.value
    val readingPosSnapshot = _mushafReadingPosition.value

    hasDirtySettings = false
    hasDirtyProgress = false
    hasDirtyAfterPrayerProgress = false
    hasDirtyTasbeeh = false
    hasDirtyPrayerSettings = false
    hasDirtyNotificationSettings = false
    hasDirtyReadingPosition = false

    viewModelScope.launch(Dispatchers.IO + NonCancellable) {
      if (flushSettings) repository.saveSettings(settingsSnapshot)
      if (flushProgress) repository.saveProgress(progressSnapshot)
      if (flushAfterPrayer) repository.saveAfterPrayerProgress(afterPrayerSnapshot)
      if (flushTasbeeh) repository.saveTasbeehState(tasbeehSnapshot)
      if (flushPrayer) repository.savePrayerSettings(prayerSnapshot)
      if (flushNotif) repository.saveNotificationSettings(notifSnapshot)
      if (flushReadingPos && readingPosSnapshot != null) {
        mushafRepository.saveReadingPosition(readingPosSnapshot)
      }
    }
  }

  override fun onCleared() {
    super.onCleared()
    adhanPreviewPlayer.stop()
    if (
      com.example.audio.QuranAudioLogic.shouldReleaseControllerOnViewModelClear(
        keepAliveInBackground = audioController.shouldKeepAliveInBackground(),
      )
    ) {
      audioController.release()
    }
    feedback.release()
  }

  private fun scheduleSaveSettings() {
    hasDirtySettings = true
    saveSettingsJob?.cancel()
    saveSettingsJob = viewModelScope.launch(Dispatchers.IO) {
      delay(220L)
      val snapshot = _settings.value
      hasDirtySettings = false
      repository.saveSettings(snapshot)
    }
  }

  private fun scheduleSaveProgress() {
    hasDirtyProgress = true
    saveProgressJob?.cancel()
    saveProgressJob = viewModelScope.launch(Dispatchers.IO) {
      delay(250L)
      val snapshot = _dailyProgress.value
      hasDirtyProgress = false
      repository.saveProgress(snapshot)
    }
  }

  private fun scheduleSaveAfterPrayerProgress() {
    hasDirtyAfterPrayerProgress = true
    saveAfterPrayerProgressJob?.cancel()
    saveAfterPrayerProgressJob = viewModelScope.launch(Dispatchers.IO) {
      delay(250L)
      val snapshot = _afterPrayerProgress.value
      hasDirtyAfterPrayerProgress = false
      repository.saveAfterPrayerProgress(snapshot)
    }
  }

  private fun scheduleSaveTasbeeh() {
    hasDirtyTasbeeh = true
    saveTasbeehJob?.cancel()
    saveTasbeehJob = viewModelScope.launch(Dispatchers.IO) {
      delay(250L)
      val snapshot = _tasbeehState.value
      hasDirtyTasbeeh = false
      repository.saveTasbeehState(snapshot)
    }
  }

  private fun scheduleSavePrayerSettings() {
    hasDirtyPrayerSettings = true
    savePrayerSettingsJob?.cancel()
    savePrayerSettingsJob = viewModelScope.launch(Dispatchers.IO) {
      delay(220L)
      val snapshot = _prayerSettings.value
      hasDirtyPrayerSettings = false
      repository.savePrayerSettings(snapshot)
    }
  }

  private fun scheduleSaveNotificationSettings() {
    hasDirtyNotificationSettings = true
    saveNotificationSettingsJob?.cancel()
    saveNotificationSettingsJob = viewModelScope.launch(Dispatchers.IO) {
      delay(180L)
      val snapshot = _notificationSettings.value
      hasDirtyNotificationSettings = false
      repository.saveNotificationSettings(snapshot)
    }
  }

  fun rescheduleNotifications() {
    if (!_prayerSettingsLoaded.value || !_notificationSettingsLoaded.value) return
    val prayerSnapshot = _prayerSettings.value
    val notifSnapshot = _notificationSettings.value
    rescheduleJob?.cancel()
    rescheduleJob = viewModelScope.launch(Dispatchers.Default) {
      val now = System.currentTimeMillis()
      NotificationScheduler.rescheduleAll(
        context = getApplication(),
        prayerSettings = prayerSnapshot,
        notificationSettings = notifSnapshot,
        nowMillis = now,
      )
      repository.markScheduledState(now, currentInstallTimeMillis)
      runCatching {
        com.example.update.UpdateNotificationAndScheduler.ensureDailyUpdateCheckScheduled(getApplication())
      }
    }
  }

  fun toggleNotificationType(type: NotificationType, enabled: Boolean) {
    _notificationSettings.value = _notificationSettings.value.withEnabled(type, enabled)
    scheduleSaveNotificationSettings()
    rescheduleNotifications()
  }

  fun togglePrayerNotification(type: NotificationType, prayerId: PrayerId, enabled: Boolean) {
    _notificationSettings.value = _notificationSettings.value.withPrayerEnabled(type, prayerId, enabled)
    scheduleSaveNotificationSettings()
    rescheduleNotifications()
  }

  fun selectAdhanSound(sound: NotificationSoundOption) {
    if (_notificationSettings.value.adhanSound == sound) return
    _notificationSettings.value = _notificationSettings.value.copy(adhanSound = sound)
    scheduleSaveNotificationSettings()
    viewModelScope.launch(Dispatchers.IO) {
      AzkarNotificationManager.createChannels(getApplication(), sound)
    }
    rescheduleNotifications()
  }

  fun selectAdhanPlaybackMode(mode: AdhanPlaybackMode) {
    if (_notificationSettings.value.adhanPlaybackMode == mode) return
    _notificationSettings.value = _notificationSettings.value.copy(adhanPlaybackMode = mode)
    scheduleSaveNotificationSettings()
    if (mode == AdhanPlaybackMode.FULL_ADHAN_AUDIO) {
      refreshDownloadedMuezzins()
    }
  }

  fun selectAdhanMuezzin(muezzinId: String) {
    val safeId = AdhanMuezzinCatalog.fromId(muezzinId).id
    if (_notificationSettings.value.selectedMuezzinId == safeId) return
    _notificationSettings.value = _notificationSettings.value.copy(selectedMuezzinId = safeId)
    scheduleSaveNotificationSettings()
  }

  fun refreshDownloadedMuezzins() {
    viewModelScope.launch(Dispatchers.IO) {
      _downloadedMuezzinIds.value = AdhanAudioManager.downloadedIds(getApplication())
    }
  }

  fun downloadMuezzin(muezzin: AdhanMuezzin) {
    if (_downloadingMuezzinId.value != null) return
    _downloadingMuezzinId.value = muezzin.id
    _adhanDownloadMessage.value = null
    viewModelScope.launch(Dispatchers.IO) {
      val result = AdhanAudioManager.downloadMuezzin(getApplication(), muezzin)
      val refreshedIds = if (result.isSuccess) AdhanAudioManager.downloadedIds(getApplication()) else null
      kotlinx.coroutines.withContext(Dispatchers.Main.immediate) {
        _downloadingMuezzinId.value = null
        if (result.isSuccess && refreshedIds != null) {
          _downloadedMuezzinIds.value = refreshedIds
          _notificationSettings.value = _notificationSettings.value.copy(
            selectedMuezzinId = muezzin.id,
          )
          scheduleSaveNotificationSettings()
          _adhanDownloadMessage.value = "تم تحميل أذان ${muezzin.nameAr} واختياره بنجاح" to false
        } else {
          _adhanDownloadMessage.value = "تعذّر تحميل أذان ${muezzin.nameAr} — تحقّق من الاتصال بالإنترنت وحاول مرة أخرى" to true
        }
      }
    }
  }

  fun deleteMuezzin(muezzinId: String) {
    viewModelScope.launch(Dispatchers.IO) {
      val safeMuezzin = AdhanMuezzinCatalog.fromId(muezzinId)
      val deleted = AdhanAudioManager.deleteMuezzin(getApplication(), safeMuezzin.id)
      val refreshedIds = AdhanAudioManager.downloadedIds(getApplication())
      kotlinx.coroutines.withContext(Dispatchers.Main.immediate) {
        _downloadedMuezzinIds.value = refreshedIds
        if (deleted) {
          _adhanDownloadMessage.value = "تم حذف ملف أذان ${safeMuezzin.nameAr} من الجهاز" to false
        }
      }
    }
  }

  fun clearAdhanDownloadMessage() {
    _adhanDownloadMessage.value = null
  }

  fun previewNotificationSound(option: NotificationSoundOption) {
    QuranPlaybackService.stopFullAdhan(getApplication())
    adhanPreviewPlayer.toggleBundledSound(option)
  }

  fun previewMuezzin(muezzin: AdhanMuezzin) {
    QuranPlaybackService.stopFullAdhan(getApplication())
    adhanPreviewPlayer.toggleMuezzinPreview(muezzin)
  }

  fun stopAdhanPreview() {
    adhanPreviewPlayer.stop()
  }

  fun clearAdhanPreviewError() {
    adhanPreviewPlayer.clearError()
  }

  fun testFullAdhanPlayback(): Boolean {
    QuranPlaybackService.stopFullAdhan(getApplication())
    val muezzinId = _notificationSettings.value.selectedMuezzinId
    val muezzin = AdhanMuezzinCatalog.fromId(muezzinId)
    return adhanPreviewPlayer.testFullAdhan(muezzin)
  }

  fun stopFullAdhanPlayback() {
    adhanPreviewPlayer.stop()
    QuranPlaybackService.stopFullAdhan(getApplication())
  }

  fun enableAllDefaultNotifications() {
    val allEnabled = _notificationSettings.value.copy(
      prePrayerEnabled = true,
      adhanEnabled = true,
      adhanPrayers = DefaultObligatoryPrayerIds,
      iqamaEnabled = false,
      iqamaPrayers = emptySet(),
      afterPrayerEnabled = true,
      morningAdhkarEnabled = true,
      eveningAdhkarEnabled = true,
      sleepAdhkarEnabled = true,
      fridayKahfEnabled = true,
      fastingEnabled = true,
      hasPromptedNotificationPermissions = true,
    )
    _notificationSettings.value = allEnabled
    saveNotificationSettingsJob?.cancel()
    hasDirtyNotificationSettings = false
    viewModelScope.launch(Dispatchers.IO + NonCancellable) {
      repository.saveNotificationSettings(allEnabled)
    }
    rescheduleNotifications()
  }

  fun markNotificationPermissionsPrompted() {
    if (_notificationSettings.value.hasPromptedNotificationPermissions) return
    _notificationSettings.value = _notificationSettings.value.copy(
      hasPromptedNotificationPermissions = true,
    )
    scheduleSaveNotificationSettings()
  }

  fun onExactAlarmSwitchChanged(
    enabled: Boolean,
    canScheduleExactNow: Boolean,
    onNeedSystemPermission: () -> Unit,
  ) {
    if (!enabled) {
      awaitingExactAlarmPermissionGrant = false
      _exactAlarmFeedback.value = null
      _notificationSettings.value = _notificationSettings.value.copy(
        exactAlarmEnabled = false,
        exactAlarmUserDisabled = true,
      )
      scheduleSaveNotificationSettings()
      rescheduleNotifications()
      return
    }

    if (canScheduleExactNow) {
      awaitingExactAlarmPermissionGrant = false
      _exactAlarmFeedback.value = null
      _notificationSettings.value = _notificationSettings.value.copy(
        exactAlarmEnabled = true,
        exactAlarmUserDisabled = false,
      )
      scheduleSaveNotificationSettings()
      rescheduleNotifications()
    } else {
      awaitingExactAlarmPermissionGrant = true
      _exactAlarmFeedback.value = null
      onNeedSystemPermission()
    }
  }

  fun syncExactAlarmPermission(
    sdkInt: Int,
    canScheduleExactNow: Boolean,
    prevCanScheduleExact: Boolean,
  ) {
    if (!_notificationSettingsLoaded.value) return
    val outcome = resolveExactAlarmStateOnSync(
      current = _notificationSettings.value,
      sdkInt = sdkInt,
      canScheduleExactNow = canScheduleExactNow,
      prevCanScheduleExact = prevCanScheduleExact,
      awaitingPermissionGrant = awaitingExactAlarmPermissionGrant,
    )
    if (outcome.clearPendingRequest) {
      awaitingExactAlarmPermissionGrant = false
      _exactAlarmFeedback.value = outcome.feedbackMessage
    } else if (outcome.updatedSettings.exactAlarmEnabled) {
      _exactAlarmFeedback.value = null
    }
    if (outcome.settingsChanged) {
      _notificationSettings.value = outcome.updatedSettings
      scheduleSaveNotificationSettings()
    }
    if (outcome.shouldReschedule) {
      rescheduleNotifications()
    }
  }

  fun clearExactAlarmFeedback() {
    _exactAlarmFeedback.value = null
  }

  fun sendTestNotification(): Boolean {
    return AzkarNotificationManager.sendTestNotification(
      context = getApplication(),
      adhanSound = _notificationSettings.value.adhanSound,
    )
  }

  fun openWhatsNew() {
    _showWhatsNew.value = true
  }

  fun dismissWhatsNew() {
    _showWhatsNew.value = false
    val currentVersion = BuildConfig.VERSION_NAME
    viewModelScope.launch(Dispatchers.IO + NonCancellable) {
      repository.saveLastSeenVersionName(currentVersion)
    }
  }

  fun markAdhanFeaturePromptShown(alsoMarkWhatsNewSeen: Boolean = false) {
    if (_onboardingFlags.value.hasShownAdhanFeaturePromptV216) return
    _onboardingFlags.value = _onboardingFlags.value.copy(hasShownAdhanFeaturePromptV216 = true)
    if (alsoMarkWhatsNewSeen) {
      _showWhatsNew.value = false
    }
    val currentVersion = BuildConfig.VERSION_NAME
    viewModelScope.launch(Dispatchers.IO + NonCancellable) {
      repository.markAdhanFeaturePromptV216Shown()
      if (alsoMarkWhatsNewSeen) {
        repository.saveLastSeenVersionName(currentVersion)
      }
    }
  }

  fun markDhikrInfoHintSeen() {
    if (_hasSeenDhikrInfoHint.value) return
    _hasSeenDhikrInfoHint.value = true
    viewModelScope.launch(Dispatchers.IO + NonCancellable) {
      repository.markDhikrInfoHintSeen()
    }
  }

  fun triggerDhikrInfoLongPressHaptic() {
    feedback.vibrateSubtle(_settings.value.hapticEnabled)
  }

  fun markWelcomeOnboardingShown() {
    val alreadyRecorded =
      _onboardingFlags.value.hasShownWelcome &&
        _onboardingFlags.value.welcomeInstallTimeMillis == currentInstallTimeMillis &&
        currentInstallTimeMillis > 0L
    if (alreadyRecorded) return
    _onboardingFlags.value = _onboardingFlags.value.copy(
      hasShownWelcome = true,
      welcomeInstallTimeMillis = currentInstallTimeMillis,
    )
    if (!_prayerSettings.value.hasPromptedLocationPermission) {
      _prayerSettings.value = _prayerSettings.value.copy(hasPromptedLocationPermission = true)
    }
    if (!_notificationSettings.value.hasPromptedNotificationPermissions) {
      _notificationSettings.value = _notificationSettings.value.copy(
        hasPromptedNotificationPermissions = true,
      )
    }
    viewModelScope.launch(Dispatchers.IO + NonCancellable) {
      repository.markWelcomeOnboardingShown(currentInstallTimeMillis)
    }
  }

  fun markAskedOsNotifPerm() {
    if (_onboardingFlags.value.askedOsNotifPerm) return
    _onboardingFlags.value = _onboardingFlags.value.copy(askedOsNotifPerm = true)
    viewModelScope.launch(Dispatchers.IO + NonCancellable) {
      repository.markAskedOsNotifPerm()
    }
  }

  fun markAskedOsLocationPerm() {
    if (_onboardingFlags.value.askedOsLocationPerm) return
    _onboardingFlags.value = _onboardingFlags.value.copy(askedOsLocationPerm = true)
    viewModelScope.launch(Dispatchers.IO + NonCancellable) {
      repository.markAskedOsLocationPerm()
    }
  }

  fun selectTab(tab: AppTab) {
    autoAdvanceJob?.cancel()
    _openedAfterPrayerCycle.value = null
    _activeCategoryId.value = null
    _showCategoryCompleted.value = false
    _homeSubScreen.value = HomeSubScreen.NONE
    _isQuranListenOpen.value = false
    _isRecitersScreenOpen.value = false
    closeSurah()
    _currentTab.value = tab
  }

  fun openQuranListen() {
    _isQuranListenOpen.value = true
  }

  fun closeQuranListen() {
    _isQuranListenOpen.value = false
  }

  fun openRecitersScreen() {
    _isRecitersScreenOpen.value = true
  }

  fun closeRecitersScreen() {
    _isRecitersScreenOpen.value = false
  }

  fun openPrayerTimes() {
    selectTab(AppTab.HOME)
    _homeSubScreen.value = HomeSubScreen.PRAYER_TIMES
  }

  fun openTasbeeh() {
    selectTab(AppTab.HOME)
    _homeSubScreen.value = HomeSubScreen.TASBEEH
  }

  fun openTahfeez() {
    selectTab(AppTab.HOME)
    _homeSubScreen.value = HomeSubScreen.TAHFEEZ
  }

  fun openKhatmah(startWizard: Boolean = false) {
    _khatmahOpenWizardFlag.value = startWizard
    selectTab(AppTab.HOME)
    _homeSubScreen.value = HomeSubScreen.KHATMAH
  }

  fun consumeKhatmahOpenWizardFlag() {
    _khatmahOpenWizardFlag.value = false
  }

  fun openMushafAtPage(pageNumber: Int) {
    val safePage = pageNumber.coerceIn(1, 604)
    selectTab(AppTab.MUSHAF)
    openPage(safePage)
  }

  fun closeHomeSubScreen() {
    _homeSubScreen.value = HomeSubScreen.NONE
  }

  fun saveTahfeezPlan(config: TahfeezPlanConfig) {
    val currentState = _tahfeezState.value
    val fallbackReadingPage = _mushafReadingPosition.value?.pageNumber ?: 0
    val normalizedConfig = config.copy(totalMushafPages = QuranJuzData.DEFAULT_TOTAL_PAGES)
    val resolvedStartPage = TahfeezPlanner.resolveStartPageForConfig(
      config = normalizedConfig,
      lastMemorizedPage = currentState.lastMemorizedPage,
      fallbackReadingPage = fallbackReadingPage,
      useFrozenOverrideIfSaved = false,
    )
    val frozenConfig = normalizedConfig.copy(
      startPageOverride = resolvedStartPage,
      breakWeekdays = TahfeezPlanner.sanitizeBreakWeekdays(normalizedConfig.breakWeekdays),
      createdAtMillis = System.currentTimeMillis(),
    )
    val updated = currentState.copy(
      hasSavedPlan = true,
      config = frozenConfig,
      completedDayIndices = emptySet(),
    )
    _tahfeezState.value = updated
    viewModelScope.launch(Dispatchers.IO + NonCancellable) {
      mushafRepository.saveTahfeezState(updated)
    }
  }

  // Quran audio playback, quality, downloads, and memorization controls
  fun refreshAudioRecitersCatalog() = audioController.loadRecitersCatalog(forceRefresh = true)

  fun selectAudioReciter(reciterKey: String) = audioController.selectReciter(reciterKey)

  fun selectAudioQualityTier(tier: AudioQualityTier) = audioController.selectQualityTier(tier)

  fun selectAudioPlaybackMode(mode: AudioPlaybackMode) = audioController.selectPlaybackMode(mode)

  fun setAudioPlaybackSpeed(speed: Float) = audioController.setPlaybackSpeed(speed)

  fun playOrToggleNormalSurahAudio(surahId: Int, surahNameAr: String) =
    audioController.playOrToggleNormalSurah(surahId, surahNameAr)

  fun dismissMissingAyahTimingPrompt() =
    audioController.dismissMissingAyahTimingPrompt()

  fun confirmPlayFromSurahStartForPrompt() =
    audioController.confirmPlayFromSurahStartForPrompt()

  fun startAudioMemorizationSession(
    surahId: Int,
    surahNameAr: String,
    startAyah: Int,
    endAyah: Int,
    readSeconds: Int,
    repeats: Int,
    totalSurahVerses: Int,
  ) = audioController.startMemorizationSession(
    surahId = surahId,
    surahNameAr = surahNameAr,
    startAyah = startAyah,
    endAyah = endAyah,
    readSeconds = readSeconds,
    repeats = repeats,
    totalSurahVerses = totalSurahVerses,
  )

  fun skipAudioMemorizationReadWait() = audioController.skipMemorizationReadWait()

  fun pauseAudioPlayback() = audioController.pausePlayback()

  fun resumeAudioPlayback() = audioController.resumePlayback()

  fun toggleAudioPlayPause(fallbackSurahId: Int? = null, fallbackSurahNameAr: String = "") =
    audioController.togglePlayPause(fallbackSurahId, fallbackSurahNameAr)

  fun seekAudioPlayback(positionMs: Long) = audioController.seekTo(positionMs)

  fun stopAudioPlayback() = audioController.stopPlayback()

  fun downloadSurahAudio(surahId: Int, surahNameAr: String) =
    audioController.downloadSurahForCurrentReciter(surahId, surahNameAr)

  fun cancelSurahAudioDownload(reciterKey: String, surahId: Int) =
    audioController.cancelDownload(reciterKey, surahId)

  fun dismissSurahDownloadError(reciterKey: String, surahId: Int) =
    audioController.dismissDownloadError(reciterKey, surahId)

  fun playDownloadedSurahAudio(item: DownloadedSurahAudio) =
    audioController.playDownloadedItem(item)

  fun deleteDownloadedSurahAudio(downloadId: String) =
    audioController.deleteDownloadedAudio(downloadId)

  fun deleteDownloadedSurahForReciter(reciterKey: String, surahId: Int) =
    audioController.deleteDownloadedSurahForReciter(reciterKey, surahId)

  fun deleteAllDownloadsForReciter(reciterKey: String) =
    audioController.deleteAllDownloadsForReciter(reciterKey)

  fun clearAllDownloadedSurahAudio() = audioController.clearAllDownloadedAudio()

  fun setAudioOfflineModeEnabled(enabled: Boolean) =
    audioController.setOfflineModeEnabled(enabled)

  fun setFullDownloadWifiOnly(wifiOnly: Boolean) =
    audioController.setFullDownloadWifiOnly(wifiOnly)

  fun showOfflineNotDownloadedMessage() =
    audioController.showOfflineNotDownloadedMessage()

  fun openFullQuranDownloadReciterPicker() =
    audioController.openFullQuranDownloadReciterPicker()

  fun closeFullQuranDownloadReciterPicker() =
    audioController.closeFullQuranDownloadReciterPicker()

  fun selectReciterForFullQuranDownload(reciter: QuranReciterMoshaf) =
    audioController.selectReciterForFullQuranDownload(reciter)

  fun backToFullQuranDownloadReciterPicker() =
    audioController.backToFullQuranDownloadReciterPicker()

  fun selectQualityForFullQuranDownload(qualityTier: AudioQualityTier) =
    audioController.selectQualityForFullQuranDownload(qualityTier)

  fun prepareFullQuranDownloadEstimate() =
    audioController.prepareFullQuranDownloadEstimate()

  fun clearFullQuranDownloadEstimate() =
    audioController.clearFullQuranDownloadEstimate()

  fun confirmStartFullQuranDownload(wifiOnly: Boolean) =
    audioController.confirmStartFullQuranDownload(wifiOnly)

  fun pauseFullQuranDownload() = audioController.pauseFullQuranDownload()

  fun resumeFullQuranDownload() = audioController.resumeFullQuranDownload()

  fun cancelFullQuranDownload() = audioController.cancelFullQuranDownload()

  fun retryFailedFullQuranDownloads() = audioController.retryFailedFullQuranDownloads()

  fun dismissFullQuranDownloadSummary() = audioController.dismissFullQuranDownloadSummary()

  fun clearAudioErrorAndNotice() = audioController.clearErrorAndNotice()

  fun playFromAyahAudio(
    surahId: Int,
    surahNameAr: String,
    startAyah: Int,
    endAyah: Int? = null,
    singleAyahOnly: Boolean = false,
    repeatCount: Int = 1,
  ) = audioController.playFromAyah(
    surahId = surahId,
    surahNameAr = surahNameAr,
    startAyah = startAyah,
    endAyah = endAyah,
    singleAyahOnly = singleAyahOnly,
    repeatCount = repeatCount,
  )

  fun playSurahAudioFromPosition(surahId: Int, surahNameAr: String, startPositionMs: Long = 0L) =
    audioController.playSurahFromPosition(surahId, surahNameAr, startPositionMs)

  fun resumeLastListenAudio() = audioController.resumeFromLastListen()

  fun playNextSurahAudio() = audioController.playNextSurah(manual = true)

  fun playPreviousSurahAudio() = audioController.playPreviousSurah()

  fun seekAudioRelative(deltaMs: Long) = audioController.seekRelative(deltaMs)

  fun setAudioAutoAdvanceEnabled(enabled: Boolean) = audioController.setAutoAdvanceEnabled(enabled)

  fun cycleAudioRepeatMode() = audioController.cycleRepeatMode()

  fun setAudioQueueMode(mode: com.example.audio.QuranQueueMode) = audioController.setQueueMode(mode)

  fun toggleAudioShuffleMode() = audioController.toggleShuffleMode()

  fun reshuffleAudioQueue() = audioController.reshuffleQueue()

  fun moveActiveQueueItem(fromIndex: Int, toIndex: Int) =
    audioController.moveActiveQueueItem(fromIndex, toIndex)

  fun moveActiveQueueItemToFirst(fromIndex: Int) =
    audioController.moveActiveQueueItemToFirst(fromIndex)

  fun moveActiveQueueItemToLast(fromIndex: Int) =
    audioController.moveActiveQueueItemToLast(fromIndex)

  fun removeSurahFromActiveQueue(surahId: Int) =
    audioController.removeSurahFromActiveQueue(surahId)

  fun resetAudioQueueToOriginal() = audioController.resetQueueToOriginal()

  fun moveCustomQueueItem(fromIndex: Int, toIndex: Int) =
    audioController.moveCustomQueueItem(fromIndex, toIndex)

  private fun applyCustomOrderAndPublish(
    base: List<AdhkarCategory>,
    orderMap: Map<String, List<String>>,
  ) {
    val activeCatId = _activeCategoryId.value
    val activeItemId = activeCatId?.let { id ->
      _categories.value.firstOrNull { it.id == id }?.items?.getOrNull(_currentDhikrIndex.value)?.id
    }
    val updated = base.map { cat ->
      val savedIds = orderMap[cat.id]
      if (savedIds.isNullOrEmpty()) {
        cat
      } else {
        val byId = cat.items.associateBy { it.id }
        val ordered = buildList {
          savedIds.forEach { id -> byId[id]?.let { add(it) } }
          cat.items.forEach { item -> if (item.id !in savedIds) add(item) }
        }
        cat.copy(items = ordered)
      }
    }
    _categories.value = updated
    if (activeCatId != null && activeItemId != null) {
      val newIdx = updated.firstOrNull { it.id == activeCatId }
        ?.items?.indexOfFirst { it.id == activeItemId }
      if (newIdx != null && newIdx >= 0 && newIdx != _currentDhikrIndex.value) {
        _currentDhikrIndex.value = newIdx
      }
    }
  }

  fun moveDhikrItemInCategory(categoryId: String, fromIndex: Int, toIndex: Int) {
    val cat = _categories.value.firstOrNull { it.id == categoryId } ?: return
    val ids = cat.items.map { it.id }.toMutableList()
    if (fromIndex !in ids.indices || toIndex !in ids.indices || fromIndex == toIndex) return
    val moved = ids.removeAt(fromIndex)
    ids.add(toIndex, moved)
    val newMap = _customAdhkarOrder.value.toMutableMap().apply { put(categoryId, ids) }
    _customAdhkarOrder.value = newMap
    applyCustomOrderAndPublish(defaultCategories, newMap)
    viewModelScope.launch(Dispatchers.IO) {
      repository.saveCustomOrderForCategory(categoryId, ids)
    }
  }

  fun moveDhikrItemToFirst(categoryId: String, fromIndex: Int) {
    if (fromIndex <= 0) return
    moveDhikrItemInCategory(categoryId, fromIndex, 0)
  }

  fun moveDhikrItemToLast(categoryId: String, fromIndex: Int) {
    val cat = _categories.value.firstOrNull { it.id == categoryId } ?: return
    if (cat.items.size <= 1 || fromIndex >= cat.items.lastIndex) return
    moveDhikrItemInCategory(categoryId, fromIndex, cat.items.lastIndex)
  }

  fun resetDhikrCategoryOrder(categoryId: String) {
    val newMap = _customAdhkarOrder.value.toMutableMap().apply { remove(categoryId) }
    _customAdhkarOrder.value = newMap
    if (defaultCategories.isNotEmpty()) {
      applyCustomOrderAndPublish(defaultCategories, newMap)
    }
    viewModelScope.launch(Dispatchers.IO) {
      repository.resetCustomOrderForCategory(categoryId)
    }
  }

  fun toggleCustomSurahExcluded(surahId: Int) = audioController.toggleCustomSurahExcluded(surahId)

  fun resetCustomQueueToMushaf() = audioController.resetCustomQueueToMushaf()

  fun reverseCustomQueueOrder() = audioController.reverseCustomQueueOrder()

  fun retryLastAudioPlayback() = audioController.retryLastPlayback()

  fun startSleepTimerMinutes(minutes: Int) = audioController.startSleepTimerMinutes(minutes)

  fun startSleepTimerUntilSurahEnd() = audioController.startSleepTimerUntilSurahEnd()

  fun addSleepTimerMinutes(extraMinutes: Int = 5) = audioController.addSleepTimerMinutes(extraMinutes)

  fun cancelSleepTimer() = audioController.cancelSleepTimer()

  fun toggleTahfeezDayCompleted(dayIndex: Int, planSummary: TahfeezPlanSummary) {
    val currentState = _tahfeezState.value
    if (!currentState.hasSavedPlan || dayIndex < 1) return
    val updatedCompleted = if (dayIndex in currentState.completedDayIndices) {
      currentState.completedDayIndices - dayIndex
    } else {
      currentState.completedDayIndices + dayIndex
    }
    val highestEndPage = TahfeezPlanner.computeHighestMemorizedEndPage(planSummary, updatedCompleted)
    val updatedLastMemorized = if (updatedCompleted.isEmpty()) {
      currentState.lastMemorizedPage
    } else {
      maxOf(currentState.lastMemorizedPage, highestEndPage)
    }
    val updated = currentState.copy(
      completedDayIndices = updatedCompleted,
      lastMemorizedPage = updatedLastMemorized,
    )
    _tahfeezState.value = updated
    viewModelScope.launch(Dispatchers.IO + NonCancellable) {
      mushafRepository.saveTahfeezState(updated)
    }
  }

  fun resetTahfeezPlan(clearLastMemorized: Boolean = false) {
    val currentState = _tahfeezState.value
    val updated = currentState.copy(
      hasSavedPlan = false,
      completedDayIndices = emptySet(),
      lastMemorizedPage = if (clearLastMemorized) 0 else currentState.lastMemorizedPage,
    )
    _tahfeezState.value = updated
    viewModelScope.launch(Dispatchers.IO + NonCancellable) {
      mushafRepository.saveTahfeezState(updated)
    }
  }

  // In-memory list scroll/filter preservation (NOT persisted to disk/DataStore)
  fun getListScroll(key: String): ListScrollPosition = listUiMemory.getScroll(key)

  fun saveListScroll(key: String, firstVisibleItemIndex: Int, firstVisibleItemScrollOffset: Int) {
    listUiMemory.saveScroll(key, firstVisibleItemIndex, firstVisibleItemScrollOffset)
  }

  fun getListFilter(key: String): ListFilterState = listUiMemory.getFilter(key)

  fun saveListSearch(key: String, query: String) {
    listUiMemory.saveSearchQuery(key, query)
  }

  fun saveListSubTab(key: String, tabIndex: Int) {
    listUiMemory.saveSelectedSubTab(key, tabIndex)
  }

  fun consumePendingMushafScrollToSurah() {
    _pendingMushafScrollToSurahId.value = null
  }

  fun openResumeReading() {
    val pos = _mushafReadingPosition.value
    if (pos != null) {
      openSurah(pos.surahId, pos.ayahId)
    } else {
      openSurah(1, null)
    }
  }

  // Mushaf actions
  fun openSurah(
    surahId: Int,
    initialAyahId: Int? = null,
    fromSurahList: Boolean = false,
    fromReaderNavigation: Boolean = false,
  ) {
    when {
      fromSurahList -> listUiMemory.recordOpenedSurahFromList(surahId)
      fromReaderNavigation -> listUiMemory.recordReaderSurahChanged(surahId)
      else -> listUiMemory.clearSurahListOrigin()
    }

    val existing = _activeSurahContent.value
    if (existing != null && existing.summary.id == surahId && !_isSurahLoading.value) {
      val targetAyah = (initialAyahId ?: 1).coerceIn(1, existing.summary.totalVerses)
      val targetPage = existing.verses.firstOrNull { it.id == targetAyah }?.page ?: 0
      _selectedAyahId.value = null
      _pendingScrollToAyahId.value = targetAyah
      updateMushafReadingPosition(
        surahId = existing.summary.id,
        surahNameAr = existing.summary.nameAr,
        ayahId = targetAyah,
        pageNumber = targetPage,
      )
      return
    }

    openSurahJob?.cancel()
    tafsirLoadJob?.cancel()
    _isSurahLoading.value = true
    _isTafsirLoading.value = true
    _selectedAyahId.value = null
    _pendingScrollToAyahId.value = initialAyahId
    val slug = _activeTafsirSlug.value

    openSurahJob = viewModelScope.launch {
      val content = mushafRepository.loadSurahContent(surahId)
      _activeSurahContent.value = content
      _isSurahLoading.value = false

      if (content != null) {
        val targetAyah = (initialAyahId ?: 1).coerceIn(1, content.summary.totalVerses)
        val targetPage = content.verses.firstOrNull { it.id == targetAyah }?.page ?: 0
        updateMushafReadingPosition(
          surahId = content.summary.id,
          surahNameAr = content.summary.nameAr,
          ayahId = targetAyah,
          pageNumber = targetPage,
        )
        val tafsir = try {
          mushafRepository.loadSurahTafsir(slug, surahId)
        } catch (_: Exception) {
          emptyMap()
        }
        if (_activeSurahContent.value?.summary?.id == surahId && _activeTafsirSlug.value == slug) {
          _activeTafsirMap.value = tafsir
        }
      } else {
        _activeTafsirMap.value = emptyMap()
      }
      _isTafsirLoading.value = false
    }
  }

  fun openPage(pageNumber: Int, fromReaderNavigation: Boolean = false) {
    val clamped = pageNumber.coerceIn(1, 604)
    openPageJob?.cancel()
    openPageJob = viewModelScope.launch {
      val target = mushafRepository.findPageTarget(clamped)
      if (target != null) {
        openSurah(
          surahId = target.surahId,
          initialAyahId = target.ayahId,
          fromSurahList = false,
          fromReaderNavigation = fromReaderNavigation,
        )
      }
    }
  }

  fun closeSurah() {
    val pendingTarget = listUiMemory.consumePendingMushafTargetSurahId()
    if (pendingTarget != null) {
      _pendingMushafScrollToSurahId.value = pendingTarget
    }
    openPageJob?.cancel()
    openSurahJob?.cancel()
    tafsirLoadJob?.cancel()
    _isSurahLoading.value = false
    _isTafsirLoading.value = false
    _selectedAyahId.value = null
    _pendingScrollToAyahId.value = null
    _activeSurahContent.value = null
    _activeTafsirMap.value = emptyMap()
  }

  fun selectAyahForTafsir(ayahId: Int) {
    _selectedAyahId.value = ayahId
    val content = _activeSurahContent.value ?: return
    val page = content.verses.firstOrNull { it.id == ayahId }?.page ?: 0
    updateMushafReadingPosition(content.summary.id, content.summary.nameAr, ayahId, page)
  }

  fun navigateTafsirPrevious() {
    navigateTafsirStep(isNext = false)
  }

  fun navigateTafsirNext() {
    navigateTafsirStep(isNext = true)
  }

  private fun navigateTafsirStep(isNext: Boolean) {
    val content = _activeSurahContent.value ?: return
    val currentAyahId = _selectedAyahId.value ?: return
    val target = if (isNext) {
      computeNextAyahRef(_surahSummaries.value, content.summary.id, currentAyahId)
    } else {
      computePreviousAyahRef(_surahSummaries.value, content.summary.id, currentAyahId)
    } ?: return

    if (target.surahId == content.summary.id) {
      _selectedAyahId.value = target.ayahId
      _pendingScrollToAyahId.value = target.ayahId
      val page = content.verses.firstOrNull { it.id == target.ayahId }?.page ?: 0
      updateMushafReadingPosition(content.summary.id, content.summary.nameAr, target.ayahId, page)
      return
    }

    openSurahJob?.cancel()
    tafsirLoadJob?.cancel()
    _isTafsirLoading.value = true
    val slug = _activeTafsirSlug.value
    openSurahJob = viewModelScope.launch {
      val nextContent = mushafRepository.loadSurahContent(target.surahId)
      if (nextContent != null) {
        val nextTafsir = try {
          mushafRepository.loadSurahTafsir(slug, target.surahId)
        } catch (_: Exception) {
          emptyMap()
        }
        val targetAyah = target.ayahId.coerceIn(1, nextContent.summary.totalVerses)
        val targetPage = nextContent.verses.firstOrNull { it.id == targetAyah }?.page ?: 0
        _activeSurahContent.value = nextContent
        if (_activeTafsirSlug.value == slug) {
          _activeTafsirMap.value = nextTafsir
        }
        _pendingScrollToAyahId.value = targetAyah
        _selectedAyahId.value = targetAyah
        updateMushafReadingPosition(
          surahId = nextContent.summary.id,
          surahNameAr = nextContent.summary.nameAr,
          ayahId = targetAyah,
          pageNumber = targetPage,
        )
      }
      _isTafsirLoading.value = false
    }
  }

  fun dismissAyahTafsir() {
    _selectedAyahId.value = null
  }

  fun clearPendingScrollToAyah() {
    _pendingScrollToAyahId.value = null
  }

  fun selectTafsirSource(slug: String) {
    if (TafsirSources.entries.none { it.slug == slug }) return
    if (_activeTafsirSlug.value == slug) return
    _activeTafsirSlug.value = slug
    val surahId = _activeSurahContent.value?.summary?.id ?: return
    tafsirLoadJob?.cancel()
    _isTafsirLoading.value = true
    tafsirLoadJob = viewModelScope.launch {
      val tafsir = try {
        mushafRepository.loadSurahTafsir(slug, surahId)
      } catch (_: Exception) {
        emptyMap()
      }
      if (_activeSurahContent.value?.summary?.id == surahId && _activeTafsirSlug.value == slug) {
        _activeTafsirMap.value = tafsir
        _isTafsirLoading.value = false
      }
    }
  }

  fun updateMushafReadingPosition(
    surahId: Int,
    surahNameAr: String,
    ayahId: Int,
    pageNumber: Int = 0,
  ) {
    val resolvedPage = if (pageNumber > 0) {
      pageNumber
    } else {
      _activeSurahContent.value
        ?.takeIf { it.summary.id == surahId }
        ?.verses
        ?.firstOrNull { it.id == ayahId }
        ?.page
        ?: 0
    }
    val updated = MushafReadingPosition(
      surahId = surahId,
      surahNameAr = surahNameAr,
      ayahId = ayahId.coerceAtLeast(1),
      pageNumber = resolvedPage,
      updatedAtMillis = System.currentTimeMillis(),
    )
    _mushafReadingPosition.value = updated
    hasDirtyReadingPosition = true
    saveReadingPosJob?.cancel()
    saveReadingPosJob = viewModelScope.launch(Dispatchers.IO) {
      delay(300L)
      hasDirtyReadingPosition = false
      mushafRepository.saveReadingPosition(updated)
    }
  }

  fun toggleMushafBookmark(summary: SurahSummary, verse: QuranVerse) {
    val current = _mushafBookmarks.value
    val exists = current.any { it.surahId == summary.id && it.ayahId == verse.id }
    val updated = if (exists) {
      current.filterNot { it.surahId == summary.id && it.ayahId == verse.id }
    } else {
      val newEntry = MushafBookmark(
        surahId = summary.id,
        surahNameAr = summary.nameAr,
        ayahId = verse.id,
        versePreview = verse.text,
        savedAtMillis = System.currentTimeMillis(),
      )
      listOf(newEntry) + current
    }
    _mushafBookmarks.value = updated
    viewModelScope.launch(Dispatchers.IO) {
      mushafRepository.saveBookmarks(updated)
    }
  }

  fun removeMushafBookmark(surahId: Int, ayahId: Int) {
    val updated = _mushafBookmarks.value.filterNot { it.surahId == surahId && it.ayahId == ayahId }
    _mushafBookmarks.value = updated
    viewModelScope.launch(Dispatchers.IO) {
      mushafRepository.saveBookmarks(updated)
    }
  }

  private fun resolveActiveAfterPrayerCycle(): AfterPrayerCycle {
    return _openedAfterPrayerCycle.value ?: _currentAfterPrayerCycle.value
  }

  fun openCategory(categoryId: String, targetAfterPrayerCycleKey: String? = null) {
    autoAdvanceJob?.cancel()
    val category = _categories.value.firstOrNull { it.id == categoryId } ?: return
    val latestCycle = AfterPrayerCycleHelper.resolveCurrentCycle(_prayerSettings.value)
    _currentAfterPrayerCycle.value = latestCycle

    val effectiveCycle = if (categoryId == AFTER_PRAYER_CATEGORY_ID) {
      val overrideCycle = AfterPrayerCycleHelper.parseCycleKey(
        cycleKey = targetAfterPrayerCycleKey,
        timeZone = _prayerSettings.value.resolvedTimeZone(),
      )
      _openedAfterPrayerCycle.value = overrideCycle
      overrideCycle ?: latestCycle
    } else {
      _openedAfterPrayerCycle.value = null
      latestCycle
    }

    val firstIncomplete = category.items.indexOfFirst { item ->
      AfterPrayerCycleHelper.remainingForItem(
        categoryId = categoryId,
        item = item,
        dailyProgress = _dailyProgress.value,
        afterPrayerProgress = _afterPrayerProgress.value,
        afterPrayerCycle = effectiveCycle,
      ) > 0
    }
    _activeCategoryId.value = categoryId
    if (firstIncomplete == -1 && category.items.isNotEmpty()) {
      _currentDhikrIndex.value = category.items.lastIndex
      _showCategoryCompleted.value = true
    } else {
      _currentDhikrIndex.value = firstIncomplete.coerceAtLeast(0)
      _showCategoryCompleted.value = false
    }
  }

  fun openCategoryAtItem(categoryId: String, itemIndex: Int) {
    autoAdvanceJob?.cancel()
    val category = _categories.value.firstOrNull { it.id == categoryId } ?: return
    if (category.items.isEmpty()) return
    if (categoryId == AFTER_PRAYER_CATEGORY_ID) {
      _currentAfterPrayerCycle.value = AfterPrayerCycleHelper.resolveCurrentCycle(_prayerSettings.value)
    }
    _openedAfterPrayerCycle.value = null
    _activeCategoryId.value = categoryId
    _currentDhikrIndex.value = itemIndex.coerceIn(0, category.items.lastIndex)
    _showCategoryCompleted.value = false
  }

  fun closeCategory() {
    autoAdvanceJob?.cancel()
    _openedAfterPrayerCycle.value = null
    _activeCategoryId.value = null
    _showCategoryCompleted.value = false
  }

  fun tapCurrentDhikr() {
    val catId = _activeCategoryId.value ?: return
    val category = _categories.value.firstOrNull { it.id == catId } ?: return
    val idx = _currentDhikrIndex.value
    val item = category.items.getOrNull(idx) ?: return

    val nextRemaining: Int
    val allDoneAfterThis: Boolean

    if (catId == AFTER_PRAYER_CATEGORY_ID) {
      val cycle = resolveActiveAfterPrayerCycle()
      val effCount = AfterPrayerCycleHelper.effectiveItemCount(catId, item, cycle.prayerId)
      val currentCycleMap = _afterPrayerProgress.value.cyclesByKey[cycle.cycleKey].orEmpty()
      val currentRemaining = currentCycleMap[item.id]?.coerceIn(0, effCount) ?: effCount
      if (currentRemaining <= 0) return

      nextRemaining = (currentRemaining - 1).coerceAtLeast(0)
      val updatedCycleMap = currentCycleMap.toMutableMap().apply {
        put(item.id, nextRemaining)
      }
      val updatedAllCycles = _afterPrayerProgress.value.cyclesByKey.toMutableMap().apply {
        put(cycle.cycleKey, updatedCycleMap)
      }
      _afterPrayerProgress.value = AfterPrayerCycleProgress(cyclesByKey = updatedAllCycles)
      scheduleSaveAfterPrayerProgress()

      allDoneAfterThis = category.items.all { other ->
        val otherEff = AfterPrayerCycleHelper.effectiveItemCount(catId, other, cycle.prayerId)
        (updatedCycleMap[other.id]?.coerceIn(0, otherEff) ?: otherEff) <= 0
      }
    } else {
      val today = repository.currentDateKey()
      val currentProgress = if (_dailyProgress.value.date == today) {
        _dailyProgress.value
      } else {
        DailyAdhkarProgress(date = today)
      }
      val currentRemaining = currentProgress.remainingByItem[item.id]?.coerceIn(0, item.count) ?: item.count
      if (currentRemaining <= 0) return

      nextRemaining = (currentRemaining - 1).coerceAtLeast(0)
      val updatedMap = currentProgress.remainingByItem.toMutableMap().apply {
        put(item.id, nextRemaining)
      }
      _dailyProgress.value = currentProgress.copy(remainingByItem = updatedMap)
      scheduleSaveProgress()

      allDoneAfterThis = category.items.all { other ->
        (updatedMap[other.id]?.coerceIn(0, other.count) ?: other.count) <= 0
      }
    }

    val currentSettings = _settings.value
    if (nextRemaining == 0) {
      feedback.vibrateComplete(currentSettings.hapticEnabled, currentSettings.hapticStrength)
      feedback.playBeep(currentSettings.soundEnabled, isCompletion = true)

      if (currentSettings.autoAdvance) {
        autoAdvanceJob?.cancel()
        autoAdvanceJob = viewModelScope.launch {
          delay(400L)
          if (allDoneAfterThis) {
            _showCategoryCompleted.value = true
          } else if (idx < category.items.lastIndex) {
            _currentDhikrIndex.value = idx + 1
          }
        }
      } else if (allDoneAfterThis) {
        _showCategoryCompleted.value = true
      }
    } else {
      feedback.vibrateTap(currentSettings.hapticEnabled, currentSettings.hapticStrength)
      feedback.playBeep(currentSettings.soundEnabled, isCompletion = false)
    }
  }

  fun previousDhikr() {
    autoAdvanceJob?.cancel()
    _showCategoryCompleted.value = false
    if (_currentDhikrIndex.value > 0) {
      _currentDhikrIndex.value -= 1
    }
  }

  fun nextDhikr() {
    autoAdvanceJob?.cancel()
    val catId = _activeCategoryId.value ?: return
    val category = _categories.value.firstOrNull { it.id == catId } ?: return
    if (_currentDhikrIndex.value < category.items.lastIndex) {
      _currentDhikrIndex.value += 1
    } else {
      _showCategoryCompleted.value = true
    }
  }

  fun jumpToDhikr(index: Int) {
    autoAdvanceJob?.cancel()
    val catId = _activeCategoryId.value ?: return
    val category = _categories.value.firstOrNull { it.id == catId } ?: return
    if (category.items.isNotEmpty()) {
      _showCategoryCompleted.value = false
      _currentDhikrIndex.value = index.coerceIn(0, category.items.lastIndex)
    }
  }

  fun resetCurrentDhikr() {
    autoAdvanceJob?.cancel()
    val catId = _activeCategoryId.value ?: return
    val category = _categories.value.firstOrNull { it.id == catId } ?: return
    val item = category.items.getOrNull(_currentDhikrIndex.value) ?: return
    _showCategoryCompleted.value = false

    if (catId == AFTER_PRAYER_CATEGORY_ID) {
      val cycle = resolveActiveAfterPrayerCycle()
      val effCount = AfterPrayerCycleHelper.effectiveItemCount(catId, item, cycle.prayerId)
      val currentCycleMap = _afterPrayerProgress.value.cyclesByKey[cycle.cycleKey].orEmpty()
      val updatedCycleMap = currentCycleMap.toMutableMap().apply {
        put(item.id, effCount)
      }
      val updatedAllCycles = _afterPrayerProgress.value.cyclesByKey.toMutableMap().apply {
        put(cycle.cycleKey, updatedCycleMap)
      }
      _afterPrayerProgress.value = AfterPrayerCycleProgress(cyclesByKey = updatedAllCycles)
      scheduleSaveAfterPrayerProgress()
    } else {
      val today = repository.currentDateKey()
      val cur = if (_dailyProgress.value.date == today) _dailyProgress.value else DailyAdhkarProgress(date = today)
      val updatedMap = cur.remainingByItem.toMutableMap().apply {
        put(item.id, item.count)
      }
      _dailyProgress.value = cur.copy(remainingByItem = updatedMap)
      scheduleSaveProgress()
    }
  }

  fun restartCategoryFromBeginning() {
    autoAdvanceJob?.cancel()
    val catId = _activeCategoryId.value ?: return
    val category = _categories.value.firstOrNull { it.id == catId } ?: return
    _showCategoryCompleted.value = false
    _currentDhikrIndex.value = 0

    if (catId == AFTER_PRAYER_CATEGORY_ID) {
      val cycle = resolveActiveAfterPrayerCycle()
      val resetMap = category.items.associate { item ->
        item.id to AfterPrayerCycleHelper.effectiveItemCount(catId, item, cycle.prayerId)
      }
      val updatedAllCycles = _afterPrayerProgress.value.cyclesByKey.toMutableMap().apply {
        put(cycle.cycleKey, resetMap)
      }
      _afterPrayerProgress.value = AfterPrayerCycleProgress(cyclesByKey = updatedAllCycles)
      scheduleSaveAfterPrayerProgress()
    } else {
      val today = repository.currentDateKey()
      val cur = if (_dailyProgress.value.date == today) _dailyProgress.value else DailyAdhkarProgress(date = today)
      val updatedMap = cur.remainingByItem.toMutableMap()
      category.items.forEach { item -> updatedMap[item.id] = item.count }
      _dailyProgress.value = cur.copy(remainingByItem = updatedMap)
      scheduleSaveProgress()
    }
  }

  // Tasbeeh actions
  fun tapTasbeeh() {
    val currentSettings = _settings.value
    val today = repository.currentDateKey()
    val prev = _tasbeehState.value
    val baseToday = if (prev.lastDate == today) prev.todayTotal else 0
    val nextSession = prev.sessionCount + 1
    val target = prev.target
    val hitTarget = target > 0 && nextSession == target

    _tasbeehState.value = prev.copy(
      sessionCount = nextSession,
      todayTotal = baseToday + 1,
      lifetimeTotal = prev.lifetimeTotal + 1L,
      lastDate = today,
    )
    scheduleSaveTasbeeh()

    if (hitTarget) {
      feedback.vibrateComplete(currentSettings.hapticEnabled, currentSettings.hapticStrength)
      feedback.playBeep(currentSettings.soundEnabled, isCompletion = true)
    } else {
      feedback.vibrateTap(currentSettings.hapticEnabled, currentSettings.hapticStrength)
      feedback.playBeep(currentSettings.soundEnabled, isCompletion = false)
    }
  }

  fun selectTasbeehPreset(presetId: String) {
    _tasbeehState.value = _tasbeehState.value.copy(selectedPresetId = presetId, sessionCount = 0)
    scheduleSaveTasbeeh()
  }

  fun updateTasbeehCustomText(text: String) {
    val sanitized = BackupIntegrityHelper.sanitizeSingleLineText(text)
    _tasbeehState.value = _tasbeehState.value.copy(customText = sanitized)
    scheduleSaveTasbeeh()
  }

  fun selectTasbeehTarget(target: Int) {
    _tasbeehState.value = _tasbeehState.value.copy(target = target.coerceAtLeast(0))
    scheduleSaveTasbeeh()
  }

  fun resetTasbeehSession() {
    _tasbeehState.value = _tasbeehState.value.copy(sessionCount = 0)
    scheduleSaveTasbeeh()
  }

  fun getActiveTasbeehLabel(state: TasbeehState): String {
    val preset = DefaultTasbeehPresets.firstOrNull { it.id == state.selectedPresetId }
    return if (preset?.isCustom == true) {
      state.customText.ifBlank { "ذكر مخصص" }
    } else {
      preset?.text ?: DefaultTasbeehPresets.first().text
    }
  }

  // Settings actions
  private inline fun updateSettingsState(transform: (AppSettings) -> AppSettings) {
    _settings.value = transform(_settings.value)
    scheduleSaveSettings()
  }

  fun setThemeId(themeId: AppThemeId) = updateSettingsState { it.copy(themeId = themeId) }

  fun setThemeMode(mode: ThemeMode) = updateSettingsState { it.copy(themeMode = mode) }

  fun setFontSize(sizeSp: Float) =
    updateSettingsState { it.copy(dhikrFontSizeSp = sizeSp.coerceIn(20f, 48f)) }

  fun setFontChoice(choice: DhikrFontChoice) = updateSettingsState { it.copy(dhikrFontChoice = choice) }

  fun setHapticEnabled(enabled: Boolean) = updateSettingsState { it.copy(hapticEnabled = enabled) }

  fun setHapticStrength(strength: HapticStrength) {
    updateSettingsState { it.copy(hapticStrength = strength) }
    feedback.vibrateTap(true, strength)
  }

  fun setSoundEnabled(enabled: Boolean) {
    updateSettingsState { it.copy(soundEnabled = enabled) }
    if (enabled) feedback.playBeep(true, isCompletion = false)
  }

  fun setAutoAdvance(enabled: Boolean) = updateSettingsState { it.copy(autoAdvance = enabled) }

  fun setShowNote(enabled: Boolean) = updateSettingsState { it.copy(showNote = enabled) }

  fun setShowHijriDate(enabled: Boolean) = updateSettingsState { it.copy(showHijriDate = enabled) }

  // Prayer settings actions
  private inline fun updatePrayerState(transform: (PrayerSettings) -> PrayerSettings) {
    val updated = transform(_prayerSettings.value)
    _prayerSettings.value = updated
    _currentAfterPrayerCycle.value = AfterPrayerCycleHelper.resolveCurrentCycle(updated)
    recalculatePrayerSchedule()
    scheduleSavePrayerSettings()
    rescheduleNotifications()
  }

  fun setPrayerCalculationMethod(method: PrayerCalculationMethod) =
    updatePrayerState {
      it.copy(
        calculationMethod = method,
        isMethodManuallyOverridden = true,
      )
    }

  fun setPrayerMadhab(madhab: PrayerMadhab) =
    updatePrayerState { it.copy(madhab = madhab) }

  fun selectPrayerCountry(country: PrayerCountry) =
    updatePrayerState { current ->
      val keepCity = current.resolvedCity().takeIf { it.country == country }?.id
      current.copy(
        selectedCountry = country,
        selectedCityId = keepCity ?: country.defaultCityId,
        calculationMethod = country.defaultMethod,
        isMethodManuallyOverridden = false,
        useGpsLocation = false,
      )
    }

  fun selectPrayerCity(cityId: String) =
    updatePrayerState { current -> selectCityForPrayerSettings(current, cityId) }

  fun adjustIqamaInterval(prayerId: PrayerId, deltaMinutes: Int) =
    updatePrayerState { current ->
      val existing = current.iqamaIntervals.minutesFor(prayerId) ?: return@updatePrayerState current
      current.copy(iqamaIntervals = current.iqamaIntervals.withMinutes(prayerId, existing + deltaMinutes))
    }

  fun restoreDefaultIqamaIntervals() =
    updatePrayerState { current ->
      current.copy(iqamaIntervals = IqamaIntervals())
    }

  fun markLocationPermissionPrompted() {
    if (_prayerSettings.value.hasPromptedLocationPermission) return
    updatePrayerState { it.copy(hasPromptedLocationPermission = true) }
  }

  fun onLocationPermissionDenied() {
    _gpsStatus.value = GpsUiStatus.PERMISSION_DENIED
    if (!_prayerSettings.value.hasPromptedLocationPermission) {
      updatePrayerState { it.copy(hasPromptedLocationPermission = true) }
    }
  }

  fun enableGpsAndRefresh() {
    updatePrayerState {
      it.copy(
        useGpsLocation = true,
        isMethodManuallyOverridden = false,
        hasPromptedLocationPermission = true,
      )
    }
    refreshGpsLocation()
  }

  fun refreshGpsIfEnabled() {
    if (!_prayerSettings.value.useGpsLocation) return
    if (!LocationHelper.hasLocationPermission(getApplication())) {
      if (_prayerSettings.value.hasPromptedLocationPermission) {
        _gpsStatus.value = GpsUiStatus.PERMISSION_DENIED
      }
      return
    }
    refreshGpsLocation()
  }

  fun refreshGpsLocation() {
    gpsRefreshJob?.cancel()
    _gpsStatus.value = GpsUiStatus.LOADING
    gpsRefreshJob = viewModelScope.launch {
      when (val result = LocationHelper.fetchCurrentOrLastKnown(getApplication())) {
        is GpsFetchResult.Success -> {
          val lat = result.latitude.coerceIn(-89.9, 89.9)
          val lon = result.longitude.coerceIn(-180.0, 180.0)
          val nearest = findNearestCity(lat, lon)
          val now = System.currentTimeMillis()
          updatePrayerState { current ->
            if (nearest.distanceKm <= 250.0) {
              val detectedCountry = nearest.city.country
              val method = if (current.isMethodManuallyOverridden) {
                current.calculationMethod
              } else {
                detectedCountry.defaultMethod
              }
              current.copy(
                selectedCountry = detectedCountry,
                selectedCityId = nearest.city.id,
                calculationMethod = method,
                useGpsLocation = true,
                hasGpsCoordinates = true,
                gpsLatitude = lat,
                gpsLongitude = lon,
                gpsUpdatedAtMillis = now,
                hasPromptedLocationPermission = true,
              )
            } else {
              val fallbackMethod = if (current.isMethodManuallyOverridden) {
                current.calculationMethod
              } else if (lon < -30.0) {
                PrayerCalculationMethod.NORTH_AMERICA
              } else {
                PrayerCalculationMethod.MUSLIM_WORLD_LEAGUE
              }
              current.copy(
                calculationMethod = fallbackMethod,
                useGpsLocation = true,
                hasGpsCoordinates = true,
                gpsLatitude = lat,
                gpsLongitude = lon,
                gpsUpdatedAtMillis = now,
                hasPromptedLocationPermission = true,
              )
            }
          }
          _gpsStatus.value = GpsUiStatus.READY
        }

        GpsFetchResult.PermissionDenied -> {
          _gpsStatus.value = GpsUiStatus.PERMISSION_DENIED
        }

        GpsFetchResult.GpsDisabled -> {
          _gpsStatus.value = GpsUiStatus.GPS_DISABLED
        }

        GpsFetchResult.Unavailable -> {
          _gpsStatus.value = GpsUiStatus.UNAVAILABLE
        }
      }
    }
  }

  fun resetTodayAdhkarProgress(onDone: () -> Unit) {
    saveProgressJob?.cancel()
    saveAfterPrayerProgressJob?.cancel()
    hasDirtyProgress = false
    hasDirtyAfterPrayerProgress = false
    val today = repository.currentDateKey()
    val activeCycle = _currentAfterPrayerCycle.value
    val activeCycleKey = activeCycle.cycleKey
    val activeCycleDateKey = activeCycle.cycleDateKey
    _dailyProgress.value = DailyAdhkarProgress(date = today)
    _afterPrayerProgress.value = AfterPrayerCycleProgress(
      cyclesByKey = _afterPrayerProgress.value.cyclesByKey.filterKeys { cycleKey ->
        AfterPrayerCycleHelper.shouldKeepCycleOnDailyReset(
          cycleKey = cycleKey,
          activeCycleKey = activeCycleKey,
          todayDateKey = today,
          activeCycleDateKey = activeCycleDateKey,
        )
      },
    )
    viewModelScope.launch {
      withContext(Dispatchers.IO) {
        repository.resetTodayProgress(
          activeCycleKey = activeCycleKey,
          activeCycleDateKey = activeCycleDateKey,
        )
      }
      onDone()
    }
  }

  fun resetLifetimeTasbeeh(onDone: () -> Unit) {
    saveTasbeehJob?.cancel()
    hasDirtyTasbeeh = false
    val today = repository.currentDateKey()
    _tasbeehState.value = _tasbeehState.value.copy(
      sessionCount = 0,
      todayTotal = 0,
      lifetimeTotal = 0L,
      lastDate = today,
    )
    viewModelScope.launch {
      withContext(Dispatchers.IO) {
        repository.resetLifetimeTasbeeh()
      }
      onDone()
    }
  }

  suspend fun isVerifiedNotificationIntent(
    targetTab: String?,
    targetCategoryId: String?,
    targetCycleKey: String?,
    suppliedAuthTag: String?,
  ): Boolean {
    val secret = withContext(Dispatchers.IO) { repository.ensureInternalIntentSecret() }
    return IntentSecurityHelper.verifyNavigationPayload(
      secretToken = secret,
      suppliedTag = suppliedAuthTag,
      targetTab = targetTab,
      targetCategoryId = targetCategoryId,
      targetCycleKey = targetCycleKey,
    )
  }

  suspend fun isVerifiedUpdateDialogIntent(
    targetTab: String?,
    versionName: String?,
    suppliedAuthTag: String?,
  ): Boolean {
    val secret = withContext(Dispatchers.IO) { repository.ensureInternalIntentSecret() }
    return IntentSecurityHelper.verifyUpdateDialogPayload(
      secretToken = secret,
      suppliedTag = suppliedAuthTag,
      targetTab = targetTab,
      versionName = versionName,
    )
  }

  fun refreshIntegrityStatus() {
    viewModelScope.launch(Dispatchers.IO) {
      val report = AppIntegrityGuard.verifyAppIntegrity(getApplication())
      _integrityWarning.value = report.warningMessageAr
    }
  }

  fun exportBackupJson(onResult: (Result<String>) -> Unit) {
    viewModelScope.launch {
      val result = withContext(Dispatchers.IO) {
        val integrity = AppIntegrityGuard.verifyAppIntegrity(getApplication())
        if (!integrity.isTrusted) {
          _integrityWarning.value = integrity.warningMessageAr
          return@withContext Result.failure(
            SecurityException("تعذر التصدير: تم رصد تعديل غير مصرح به في ملفات التطبيق"),
          )
        }
        if (hasDirtySettings) {
          hasDirtySettings = false
          repository.saveSettings(_settings.value)
        }
        if (hasDirtyProgress) {
          hasDirtyProgress = false
          repository.saveProgress(_dailyProgress.value)
        }
        if (hasDirtyAfterPrayerProgress) {
          hasDirtyAfterPrayerProgress = false
          repository.saveAfterPrayerProgress(_afterPrayerProgress.value)
        }
        if (hasDirtyTasbeeh) {
          hasDirtyTasbeeh = false
          repository.saveTasbeehState(_tasbeehState.value)
        }
        if (hasDirtyPrayerSettings) {
          hasDirtyPrayerSettings = false
          repository.savePrayerSettings(_prayerSettings.value)
        }
        if (hasDirtyNotificationSettings) {
          hasDirtyNotificationSettings = false
          repository.saveNotificationSettings(_notificationSettings.value)
        }
        Result.success(repository.exportBackupJson())
      }
      onResult(result)
    }
  }

  fun importBackupJson(rawJson: String, onResult: (Result<Unit>) -> Unit) {
    viewModelScope.launch {
      val res = withContext(Dispatchers.IO) {
        repository.importBackupJson(rawJson)
      }
      if (res.isSuccess) {
        saveSettingsJob?.cancel()
        saveProgressJob?.cancel()
        saveAfterPrayerProgressJob?.cancel()
        saveTasbeehJob?.cancel()
        savePrayerSettingsJob?.cancel()
        saveNotificationSettingsJob?.cancel()
        hasDirtySettings = false
        hasDirtyProgress = false
        hasDirtyAfterPrayerProgress = false
        hasDirtyTasbeeh = false
        hasDirtyPrayerSettings = false
        hasDirtyNotificationSettings = false
        withContext(Dispatchers.IO) {
          _settings.value = repository.settingsFlow.first()
          _dailyProgress.value = repository.progressFlow.first()
          _afterPrayerProgress.value = repository.afterPrayerProgressFlow.first()
          _tasbeehState.value = repository.tasbeehFlow.first()
          val loadedPrayer = repository.prayerSettingsFlow.first()
          val now = System.currentTimeMillis()
          _prayerSettings.value = loadedPrayer
          _prayerSchedule.value = AdhanCalculator.calculateSchedule(loadedPrayer, now)
          _currentAfterPrayerCycle.value =
            AfterPrayerCycleHelper.resolveCurrentCycle(loadedPrayer, now)
          _notificationSettings.value = repository.notificationSettingsFlow.first()
        }
        rescheduleNotifications()
      }
      onResult(res)
    }
  }

  fun openAmbientMode() {
    _isAmbientModeOpen.value = true
  }

  fun closeAmbientMode() {
    _isAmbientModeOpen.value = false
  }

  fun selectAmbientBackground(id: String) {
    viewModelScope.launch {
      ambientBackgroundRepository.selectBackground(id)
    }
  }

  fun addCustomAmbientBackground(uri: Uri) {
    viewModelScope.launch {
      _ambientBackgroundState.value = _ambientBackgroundState.value.copy(
        isSavingImage = true,
        errorMessage = null,
      )
      val result = ambientBackgroundRepository.addCustomImageFromUri(uri)
      _ambientBackgroundState.value = _ambientBackgroundState.value.copy(
        isSavingImage = false,
        errorMessage = result.exceptionOrNull()?.message,
      )
    }
  }

  fun deleteCustomAmbientBackground(id: String) {
    viewModelScope.launch {
      ambientBackgroundRepository.deleteCustomImage(id)
    }
  }

  fun clearAmbientBackgroundError() {
    _ambientBackgroundState.value = _ambientBackgroundState.value.copy(errorMessage = null)
  }

  suspend fun loadCustomAmbientBitmap(fileName: String): Bitmap? {
    return ambientBackgroundRepository.loadCustomBitmap(fileName)
  }

  fun refreshAudioPlaybackPositionNow() {
    audioController.refreshPlaybackPositionNow()
  }

  fun loadAmbientTafsirForSurah(surahId: Int) {
    if (surahId !in 1..114) return
    viewModelScope.launch {
      val map = runCatching {
        mushafRepository.loadSurahTafsir(_activeTafsirSlug.value, surahId)
      }.getOrDefault(emptyMap())
      if (_activeAmbientSurahContent.value?.summary?.id == surahId) {
        _activeAmbientTafsirMap.value = map
      }
    }
  }

  fun setSyncedAyahDisplayMode(mode: com.example.model.SyncedAyahDisplayMode) {
    viewModelScope.launch { ambientBackgroundRepository.setSyncedDisplayMode(mode) }
  }

  fun setSyncedAyahFontSizeSp(sizeSp: Float) {
    viewModelScope.launch { ambientBackgroundRepository.setSyncedFontSizeSp(sizeSp) }
  }

  fun setSyncedAyahShowTafsir(show: Boolean) {
    viewModelScope.launch { ambientBackgroundRepository.setSyncedShowTafsir(show) }
  }

  fun setSyncedAyahShowPageNumber(show: Boolean) {
    viewModelScope.launch { ambientBackgroundRepository.setSyncedShowPageNumber(show) }
  }

  fun setSyncedAyahKeepScreenOn(keepOn: Boolean) {
    viewModelScope.launch { ambientBackgroundRepository.setSyncedKeepScreenOn(keepOn) }
  }

  fun setSyncedAyahWordHighlight(enabled: Boolean) {
    viewModelScope.launch { ambientBackgroundRepository.setSyncedWordHighlight(enabled) }
  }

  fun resolveCurrentFajrDayKey(): String {
    val now = System.currentTimeMillis()
    val tz = _prayerSettings.value.resolvedTimeZone()
    val todayFajr = _prayerSchedule.value.entries
      .firstOrNull { it.prayerId == PrayerId.FAJR }
      ?.timeMillis ?: 0L
    return DailyTasksLogic.resolveFajrDayKey(
      nowMillis = now,
      todayFajrMillis = todayFajr,
      timeZone = tz,
    )
  }

  fun setDailyTaskCompleted(dayKey: String, taskId: String, completed: Boolean) {
    if (taskId == DailyTasksLogic.TASK_DAILY_WIRD && _khatmahState.value.status != KhatmahStatus.NONE) {
      toggleKhatmahTodayWird(completed, dayKey)
      return
    }
    viewModelScope.launch {
      dailyTasksRepository.setTaskCompleted(dayKey, taskId, completed)
    }
  }

  fun setDailyTaskStreakDayCompleted(dayKey: String, completed: Boolean) {
    viewModelScope.launch {
      dailyTasksRepository.setStreakDayCompleted(dayKey, completed)
    }
  }

  fun setDailyOptionalTaskEnabled(taskId: String, enabled: Boolean) {
    viewModelScope.launch {
      dailyTasksRepository.setOptionalTaskEnabled(taskId, enabled)
    }
  }

  fun setDailyWirdPages(pages: Int) {
    viewModelScope.launch {
      dailyTasksRepository.setDailyWirdPages(pages)
    }
  }

  fun startNewKhatmah(
    type: KhatmahType,
    startType: KhatmahStartType,
    startSurahId: Int,
    startPage: Int,
    totalDays: Int,
    openPagesPerDay: Int,
  ) {
    viewModelScope.launch {
      val resolvedStartPage = if (startType == KhatmahStartType.SURAH) {
        mushafRepository.findStartPageForSurah(startSurahId.coerceIn(1, 114))
      } else if (startType == KhatmahStartType.AL_FATIHAH) {
        1
      } else {
        KhatmahPlanner.clampPage(startPage)
      }
      val todayKey = resolveCurrentFajrDayKey()
      val updated = KhatmahPlanner.createNewKhatmah(
        existing = _khatmahState.value,
        id = "khatmah_${System.currentTimeMillis()}",
        type = type,
        startType = startType,
        startSurahId = startSurahId,
        startPage = resolvedStartPage,
        totalDays = totalDays,
        openPagesPerDay = openPagesPerDay,
        todayDateKey = todayKey,
      )
      _khatmahState.value = updated
      khatmahRepository.saveState(updated)
    }
  }

  fun changeKhatmahFixedDays(newDays: Int) {
    viewModelScope.launch {
      val todayKey = resolveCurrentFajrDayKey()
      val updated = KhatmahPlanner.changeFixedDuration(_khatmahState.value, newDays, todayKey)
      _khatmahState.value = updated
      khatmahRepository.saveState(updated)
    }
  }

  fun changeKhatmahOpenPagesPerDay(newPages: Int) {
    viewModelScope.launch {
      val updated = KhatmahPlanner.changeOpenPagesPerDay(_khatmahState.value, newPages)
      _khatmahState.value = updated
      khatmahRepository.saveState(updated)
    }
  }

  fun setKhatmahPaused(paused: Boolean) {
    viewModelScope.launch {
      val updated = KhatmahPlanner.setPaused(_khatmahState.value, paused)
      _khatmahState.value = updated
      khatmahRepository.saveState(updated)
    }
  }

  fun finishKhatmah(recordInHistory: Boolean = true) {
    viewModelScope.launch {
      val todayKey = resolveCurrentFajrDayKey()
      val updated = KhatmahPlanner.finishKhatmah(_khatmahState.value, todayKey, recordInHistory)
      _khatmahState.value = updated
      khatmahRepository.saveState(updated)
    }
  }

  fun setKhatmahReachedPage(reachedPage: Int) {
    viewModelScope.launch {
      val todayKey = resolveCurrentFajrDayKey()
      val updated = KhatmahPlanner.setReachedPage(_khatmahState.value, reachedPage, todayKey)
      _khatmahState.value = updated
      khatmahRepository.saveState(updated)
    }
  }

  fun toggleKhatmahTodayWird(checked: Boolean, dayKey: String = resolveCurrentFajrDayKey()) {
    viewModelScope.launch {
      val updated = KhatmahPlanner.toggleTodayWird(_khatmahState.value, dayKey, checked)
      _khatmahState.value = updated
      khatmahRepository.saveState(updated)
    }
  }
}
