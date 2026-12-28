package com.example

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.app.ActivityCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.model.AppTab
import com.example.model.HomeSubScreen
import com.example.notifications.AzkarNotificationManager
import com.example.security.IntentSecurityHelper
import com.example.ui.screens.AdhkarScreen
import com.example.ui.screens.BatteryGuideScreen
import com.example.ui.screens.CountryCityPickerSection
import com.example.ui.screens.DhikrScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.MushafScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.PrayerTimesScreen
import com.example.ui.screens.QuranListenScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SurahReaderScreen
import com.example.ui.screens.KhatmahScreen
import com.example.ui.screens.TahfeezScreen
import com.example.ui.screens.TasbeehScreen
import com.example.ui.screens.WhatsNewDialog
import com.example.ui.theme.AzkariTheme
import com.example.ui.theme.LocalAzkarColors
import com.example.util.AfterPrayerCycleHelper
import com.example.util.LocationHelper
import com.example.viewmodel.AdhkarViewModel
import com.example.viewmodel.WelcomeStep
import com.example.viewmodel.isLocationConfigured
import com.example.viewmodel.resolveInitialWelcomeStep
import com.example.viewmodel.shouldShowAdhanFeaturePrompt
import com.example.viewmodel.shouldShowWelcomeOnboarding
import com.example.viewmodel.welcomeStepAfterBatteryResolved
import com.example.viewmodel.welcomeStepAfterLocationPermissionResult
import com.example.viewmodel.welcomeStepAfterLocationResolved
import com.example.viewmodel.welcomeStepAfterNotificationsResolved
import java.util.Calendar
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class SettingsSubScreen {
  MAIN,
  NOTIFICATIONS,
  BATTERY_GUIDE,
  SYNC_DIAGNOSTICS,
}

private data class NavDestination(
  val tab: AppTab,
  val label: String,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
)

private val NavDestinations = listOf(
  NavDestination(AppTab.HOME, "الرئيسية", Icons.Rounded.Home, Icons.Outlined.Home),
  NavDestination(
    AppTab.MUSHAF,
    "القرآن",
    Icons.AutoMirrored.Rounded.MenuBook,
    Icons.AutoMirrored.Outlined.MenuBook,
  ),
  NavDestination(AppTab.ADHKAR, "الأذكار", Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome),
  NavDestination(AppTab.SETTINGS, "الملف", Icons.Rounded.Person, Icons.Outlined.Person),
)

class MainActivity : ComponentActivity() {

  private var pendingLaunchIntent by mutableStateOf<Intent?>(null)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    AzkarNotificationManager.createChannels(this)
    pendingLaunchIntent = intent

    setContent {
      val viewModel: AdhkarViewModel = viewModel()
      val categories by viewModel.categories.collectAsStateWithLifecycle()
      val customAdhkarOrder by viewModel.customAdhkarOrder.collectAsStateWithLifecycle()
      val searchIndex by viewModel.searchIndex.collectAsStateWithLifecycle()
      val settings by viewModel.settings.collectAsStateWithLifecycle()
      val dailyProgress by viewModel.dailyProgress.collectAsStateWithLifecycle()
      val afterPrayerProgress by viewModel.afterPrayerProgress.collectAsStateWithLifecycle()
      val tasbeehState by viewModel.tasbeehState.collectAsStateWithLifecycle()
      val tahfeezState by viewModel.tahfeezState.collectAsStateWithLifecycle()
      val khatmahState by viewModel.khatmahState.collectAsStateWithLifecycle()
      val khatmahOpenWizardFlag by viewModel.khatmahOpenWizardFlag.collectAsStateWithLifecycle()
      val pageToSurahNameMap by viewModel.pageToSurahNameMap.collectAsStateWithLifecycle()
      val dailyTasksStreakState by viewModel.dailyTasksStreakState.collectAsStateWithLifecycle()
      val prayerSettings by viewModel.prayerSettings.collectAsStateWithLifecycle()
      val prayerSchedule by viewModel.prayerSchedule.collectAsStateWithLifecycle()
      val currentAfterPrayerCycle by viewModel.currentAfterPrayerCycle.collectAsStateWithLifecycle()
      val openedAfterPrayerCycle by viewModel.openedAfterPrayerCycle.collectAsStateWithLifecycle()
      val gpsStatus by viewModel.gpsStatus.collectAsStateWithLifecycle()
      val prayerSettingsLoaded by viewModel.prayerSettingsLoaded.collectAsStateWithLifecycle()
      val notificationSettings by viewModel.notificationSettings.collectAsStateWithLifecycle()
      val notificationSettingsLoaded by viewModel.notificationSettingsLoaded.collectAsStateWithLifecycle()
      val exactAlarmFeedback by viewModel.exactAlarmFeedback.collectAsStateWithLifecycle()
      val downloadedMuezzinIds by viewModel.downloadedMuezzinIds.collectAsStateWithLifecycle()
      val downloadingMuezzinId by viewModel.downloadingMuezzinId.collectAsStateWithLifecycle()
      val adhanDownloadMessage by viewModel.adhanDownloadMessage.collectAsStateWithLifecycle()
      val adhanPreviewState by viewModel.adhanPreviewState.collectAsStateWithLifecycle()
      val isFullAdhanPlaying by viewModel.isFullAdhanPlaying.collectAsStateWithLifecycle()
      val currentTab by viewModel.currentTab.collectAsStateWithLifecycle()
      val homeSubScreen by viewModel.homeSubScreen.collectAsStateWithLifecycle()
      val dhikrHeaderAyahText by viewModel.dhikrHeaderAyahText.collectAsStateWithLifecycle()
      val activeCategoryId by viewModel.activeCategoryId.collectAsStateWithLifecycle()
      val currentDhikrIndex by viewModel.currentDhikrIndex.collectAsStateWithLifecycle()
      val showCompleted by viewModel.showCategoryCompleted.collectAsStateWithLifecycle()
      val surahSummaries by viewModel.surahSummaries.collectAsStateWithLifecycle()
      val activeSurahContent by viewModel.activeSurahContent.collectAsStateWithLifecycle()
      val activeTafsirMap by viewModel.activeTafsirMap.collectAsStateWithLifecycle()
      val activeTafsirSlug by viewModel.activeTafsirSlug.collectAsStateWithLifecycle()
      val isSurahLoading by viewModel.isSurahLoading.collectAsStateWithLifecycle()
      val isTafsirLoading by viewModel.isTafsirLoading.collectAsStateWithLifecycle()
      val selectedAyahId by viewModel.selectedAyahId.collectAsStateWithLifecycle()
      val pendingScrollToAyahId by viewModel.pendingScrollToAyahId.collectAsStateWithLifecycle()
      val pendingMushafScrollToSurahId by viewModel.pendingMushafScrollToSurahId.collectAsStateWithLifecycle()
      val mushafReadingPosition by viewModel.mushafReadingPosition.collectAsStateWithLifecycle()
      val mushafBookmarks by viewModel.mushafBookmarks.collectAsStateWithLifecycle()
      val showWhatsNew by viewModel.showWhatsNew.collectAsStateWithLifecycle()
      val onboardingFlags by viewModel.onboardingFlags.collectAsStateWithLifecycle()
      val onboardingFlagsLoaded by viewModel.onboardingFlagsLoaded.collectAsStateWithLifecycle()
      val dhikrInfoMap by viewModel.dhikrInfoMap.collectAsStateWithLifecycle()
      val hasSeenDhikrInfoHint by viewModel.hasSeenDhikrInfoHint.collectAsStateWithLifecycle()
      val integrityWarning by viewModel.integrityWarning.collectAsStateWithLifecycle()
      val audioUiState by viewModel.audioUiState.collectAsStateWithLifecycle()
      val downloadedAudios by viewModel.downloadedAudios.collectAsStateWithLifecycle()
      val isQuranListenOpen by viewModel.isQuranListenOpen.collectAsStateWithLifecycle()
      val isRecitersScreenOpen by viewModel.isRecitersScreenOpen.collectAsStateWithLifecycle()
      val downloadProgressMap by viewModel.downloadProgressMap.collectAsStateWithLifecycle()
      val downloadQueueState by viewModel.downloadQueueState.collectAsStateWithLifecycle()
      val timingsBackfillState by viewModel.timingsBackfillState.collectAsStateWithLifecycle()
      val timingsReadyCountByReciter by viewModel.timingsReadyCountByReciter.collectAsStateWithLifecycle()
      val perAyahReadyByReciter by viewModel.perAyahReadyByReciter.collectAsStateWithLifecycle()
      val perAyahDownloadState by viewModel.perAyahDownloadState.collectAsStateWithLifecycle()
      val syncReport by viewModel.syncReport.collectAsStateWithLifecycle()
      val isRunningSyncDiagnostic by viewModel.isRunningSyncDiagnostic.collectAsStateWithLifecycle()
      val syncDiagnosticProgress by viewModel.syncDiagnosticProgress.collectAsStateWithLifecycle()
      val fullDownloadEstimate by viewModel.fullDownloadEstimate.collectAsStateWithLifecycle()
      val isEstimatingDownloadSize by viewModel.isEstimatingDownloadSize.collectAsStateWithLifecycle()
      val showFullDownloadReciterPicker by viewModel.showFullDownloadReciterPicker.collectAsStateWithLifecycle()
      val selectedFullDownloadReciter by viewModel.selectedFullDownloadReciter.collectAsStateWithLifecycle()
      val selectedFullDownloadQuality by viewModel.selectedFullDownloadQuality.collectAsStateWithLifecycle()
      val ambientBackgroundState by viewModel.ambientBackgroundState.collectAsStateWithLifecycle()
      val isAmbientModeOpen by viewModel.isAmbientModeOpen.collectAsStateWithLifecycle()
      val activeAmbientAyahText by viewModel.activeAmbientAyahText.collectAsStateWithLifecycle()
      val ambientSyncedPrefs by viewModel.ambientSyncedPrefs.collectAsStateWithLifecycle()
      val activeAmbientSurahContent by viewModel.activeAmbientSurahContent.collectAsStateWithLifecycle()
      val activeAmbientTafsirMap by viewModel.activeAmbientTafsirMap.collectAsStateWithLifecycle()
      val dailyTasksState by viewModel.dailyTasksState.collectAsStateWithLifecycle()
      val updateUiState by viewModel.updateUiState.collectAsStateWithLifecycle()
      val updateDialogShownThisSession by viewModel.updateDialogShownThisSession.collectAsStateWithLifecycle()
      val pendingOpenUpdateDialog by viewModel.pendingOpenUpdateDialog.collectAsStateWithLifecycle()
      val updateSimFeedback by viewModel.updateSimFeedback.collectAsStateWithLifecycle()
      var showUpdateDialog by rememberSaveable { mutableStateOf(false) }

      val snackbarHostState = remember { SnackbarHostState() }
      val scope = rememberCoroutineScope()
      val context = LocalContext.current
      var lastBackPressAt by remember { mutableLongStateOf(0L) }
      var settingsSubScreen by rememberSaveable { mutableStateOf(SettingsSubScreen.MAIN) }

      var hasNotifPermission by remember {
        mutableStateOf(AzkarNotificationManager.hasNotificationPermission(context))
      }
      var hasLocationPermission by remember {
        mutableStateOf(LocationHelper.hasLocationPermission(context))
      }
      var canExactAlarms by remember {
        mutableStateOf(AzkarNotificationManager.canScheduleExactAlarms(context))
      }
      var isBatteryUnrestricted by remember {
        mutableStateOf(AzkarNotificationManager.isIgnoringBatteryOptimizations(context))
      }
      var activeWelcomeStep by rememberSaveable { mutableStateOf(WelcomeStep.NONE) }
      var welcomeStartedThisSession by rememberSaveable { mutableStateOf(false) }
      var awaitingBatteryOptimizationReturn by rememberSaveable { mutableStateOf(false) }
      var batteryStepHint by rememberSaveable { mutableStateOf<String?>(null) }
      var awaitingExactAlarmReturn by rememberSaveable { mutableStateOf(false) }
      var exactAlarmStepHint by rememberSaveable { mutableStateOf<String?>(null) }
      var scrollNotificationsToAdhanCard by rememberSaveable { mutableStateOf(false) }

      val openAppDetailsSettings: () -> Unit = {
        try {
          startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
              data = Uri.fromParts("package", context.packageName, null)
            },
          )
        } catch (_: Exception) {
        }
      }

      val openBatteryUnrestrictedSettings: () -> Unit = {
        val appDetailsIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
          data = Uri.fromParts("package", context.packageName, null)
        }
        try {
          startActivity(appDetailsIntent)
        } catch (_: Exception) {
          try {
            startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
          } catch (_: Exception) {
            // Safe fallback when OEM removes battery settings intents
          }
        }
      }

      val openExactAlarmSettings: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
          val alarmIntent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
            data = Uri.fromParts("package", context.packageName, null)
          }
          try {
            startActivity(alarmIntent)
          } catch (_: Exception) {
            openAppDetailsSettings()
          }
        }
      }

      val openAppNotificationSettings: () -> Unit = {
        val sysNotifIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
          Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
          }
        } else {
          Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
          }
        }
        try {
          startActivity(sysNotifIntent)
        } catch (_: Exception) {
        }
      }

      val finishWelcomeOnboarding: () -> Unit = {
        awaitingBatteryOptimizationReturn = false
        batteryStepHint = null
        awaitingExactAlarmReturn = false
        exactAlarmStepHint = null
        viewModel.markWelcomeOnboardingShown()
        activeWelcomeStep = WelcomeStep.NONE
      }

      val finishWelcomeAtOrAfterBatteryStep: () -> Unit = {
        val exactNow = AzkarNotificationManager.canScheduleExactAlarms(context)
        canExactAlarms = exactNow
        val nextStep = welcomeStepAfterBatteryResolved(
          sdkInt = Build.VERSION.SDK_INT,
          canScheduleExactAlarms = exactNow,
        )
        if (nextStep == WelcomeStep.NONE) {
          finishWelcomeOnboarding()
        } else {
          exactAlarmStepHint = null
          activeWelcomeStep = nextStep
        }
      }

      val finishWelcomeAtOrAfterNotifStep: (Boolean) -> Unit = { sendConfirmationNotification ->
        if (sendConfirmationNotification && AzkarNotificationManager.hasNotificationPermission(context)) {
          viewModel.sendTestNotification()
        }
        val batteryNow = AzkarNotificationManager.isIgnoringBatteryOptimizations(context)
        isBatteryUnrestricted = batteryNow
        val exactNow = AzkarNotificationManager.canScheduleExactAlarms(context)
        canExactAlarms = exactNow
        val nextStep = welcomeStepAfterNotificationsResolved(
          isBatteryUnrestricted = batteryNow,
          sdkInt = Build.VERSION.SDK_INT,
          canScheduleExactAlarms = exactNow,
        )
        if (nextStep == WelcomeStep.NONE) {
          finishWelcomeOnboarding()
        } else {
          batteryStepHint = null
          exactAlarmStepHint = null
          activeWelcomeStep = nextStep
        }
      }

      val completeWelcomeAfterLocation: () -> Unit = {
        val notifGrantedNow = AzkarNotificationManager.hasNotificationPermission(context)
        hasNotifPermission = notifGrantedNow
        val batteryNow = AzkarNotificationManager.isIgnoringBatteryOptimizations(context)
        isBatteryUnrestricted = batteryNow
        val exactNow = AzkarNotificationManager.canScheduleExactAlarms(context)
        canExactAlarms = exactNow
        val nextStep = welcomeStepAfterLocationResolved(
          sdkInt = Build.VERSION.SDK_INT,
          hasNotificationPermission = notifGrantedNow,
          isBatteryUnrestricted = batteryNow,
          canScheduleExactAlarms = exactNow,
        )
        if (
          nextStep == WelcomeStep.NONE ||
          nextStep == WelcomeStep.BATTERY_UNRESTRICTED ||
          nextStep == WelcomeStep.EXACT_ALARM
        ) {
          if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            // Android 12 and below: activate default notifications directly without asking OS permission
            viewModel.enableAllDefaultNotifications()
            finishWelcomeAtOrAfterNotifStep(notifGrantedNow)
          } else {
            viewModel.rescheduleNotifications()
            finishWelcomeAtOrAfterNotifStep(false)
          }
        } else {
          activeWelcomeStep = nextStep
        }
      }

      val welcomeNotificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
      ) { granted ->
        hasNotifPermission = granted || AzkarNotificationManager.hasNotificationPermission(context)
        if (hasNotifPermission) {
          viewModel.enableAllDefaultNotifications()
        }
        finishWelcomeAtOrAfterNotifStep(hasNotifPermission)
      }

      val welcomeLocationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
      ) { granted ->
        val locGrantedNow = granted || LocationHelper.hasLocationPermission(context)
        hasLocationPermission = locGrantedNow
        val notifGrantedNow = AzkarNotificationManager.hasNotificationPermission(context)
        hasNotifPermission = notifGrantedNow
        val batteryNow = AzkarNotificationManager.isIgnoringBatteryOptimizations(context)
        isBatteryUnrestricted = batteryNow
        val exactNow = AzkarNotificationManager.canScheduleExactAlarms(context)
        canExactAlarms = exactNow
        if (locGrantedNow) {
          viewModel.enableGpsAndRefresh()
          completeWelcomeAfterLocation()
        } else {
          viewModel.onLocationPermissionDenied()
          activeWelcomeStep = welcomeStepAfterLocationPermissionResult(
            granted = false,
            sdkInt = Build.VERSION.SDK_INT,
            hasNotificationPermission = notifGrantedNow,
            isBatteryUnrestricted = batteryNow,
            canScheduleExactAlarms = exactNow,
          )
        }
      }

      val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
      ) { granted ->
        hasNotifPermission = granted || AzkarNotificationManager.hasNotificationPermission(context)
        if (hasNotifPermission) {
          viewModel.rescheduleNotifications()
        }
      }

      val requestNotificationPermissionOrOpenSettings: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          val canShowRationale = ActivityCompat.shouldShowRequestPermissionRationale(
            this@MainActivity,
            Manifest.permission.POST_NOTIFICATIONS,
          )
          if (onboardingFlags.askedOsNotifPerm && !canShowRationale) {
            openAppNotificationSettings()
          } else {
            viewModel.markAskedOsNotifPerm()
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
          }
        } else {
          openAppNotificationSettings()
        }
      }

      val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
      ) { granted ->
        hasLocationPermission = granted || LocationHelper.hasLocationPermission(context)
        if (hasLocationPermission) {
          viewModel.refreshGpsLocation()
        } else {
          viewModel.onLocationPermissionDenied()
        }
      }

      val requestGpsWithPermission: (Boolean) -> Unit = { forceEnableGps ->
        if (LocationHelper.hasLocationPermission(context)) {
          hasLocationPermission = true
          if (forceEnableGps) {
            viewModel.enableGpsAndRefresh()
          } else {
            viewModel.refreshGpsLocation()
          }
        } else {
          val canShowRationale = ActivityCompat.shouldShowRequestPermissionRationale(
            this@MainActivity,
            Manifest.permission.ACCESS_COARSE_LOCATION,
          )
          if (onboardingFlags.askedOsLocationPerm && !canShowRationale) {
            openAppDetailsSettings()
          } else {
            viewModel.markLocationPermissionPrompted()
            viewModel.markAskedOsLocationPerm()
            locationPermissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
          }
        }
      }

      LaunchedEffect(pendingLaunchIntent, categories) {
        val launchIntent = pendingLaunchIntent ?: return@LaunchedEffect
        val targetCatId = launchIntent.getStringExtra(AzkarNotificationManager.EXTRA_TARGET_CATEGORY_ID)
        val targetCycleKey = launchIntent.getStringExtra(AzkarNotificationManager.EXTRA_TARGET_CYCLE_KEY)
        val targetTab = launchIntent.getStringExtra(AzkarNotificationManager.EXTRA_TARGET_TAB)
        val authTag = launchIntent.getStringExtra(IntentSecurityHelper.EXTRA_INTENT_AUTH_TAG)
        val openUpdateDialog = launchIntent.getBooleanExtra(com.example.update.UpdateConfig.EXTRA_OPEN_UPDATE_DIALOG, false)
        val updateVersion = launchIntent.getStringExtra(com.example.update.UpdateConfig.EXTRA_UPDATE_VERSION)

        fun clearLaunchExtras() {
          launchIntent.removeExtra(AzkarNotificationManager.EXTRA_TARGET_CATEGORY_ID)
          launchIntent.removeExtra(AzkarNotificationManager.EXTRA_TARGET_CYCLE_KEY)
          launchIntent.removeExtra(AzkarNotificationManager.EXTRA_TARGET_TAB)
          launchIntent.removeExtra(IntentSecurityHelper.EXTRA_INTENT_AUTH_TAG)
          launchIntent.removeExtra(com.example.update.UpdateConfig.EXTRA_OPEN_UPDATE_DIALOG)
          launchIntent.removeExtra(com.example.update.UpdateConfig.EXTRA_UPDATE_VERSION)
          pendingLaunchIntent = null
        }

        if (launchIntent.action == com.example.audio.QuranPlaybackService.ACTION_OPEN_AUDIO_PLAYER) {
          if (!isAmbientModeOpen && !isQuranListenOpen && activeSurahContent == null) {
            viewModel.openQuranListen()
          }
          launchIntent.action = null
          clearLaunchExtras()
          return@LaunchedEffect
        }

        if (launchIntent.action != IntentSecurityHelper.ACTION_OPEN_NOTIFICATION) {
          clearLaunchExtras()
          return@LaunchedEffect
        }

        if (openUpdateDialog) {
          val isAuthenticUpdate = viewModel.isVerifiedUpdateDialogIntent(
            targetTab = targetTab,
            versionName = updateVersion,
            suppliedAuthTag = authTag,
          )
          clearLaunchExtras()
          if (isAuthenticUpdate) {
            viewModel.selectTab(AppTab.HOME)
            viewModel.requestOpenUpdateDialogFromNotification()
          }
          return@LaunchedEffect
        }

        if (!targetCatId.isNullOrBlank() && categories.isEmpty()) {
          return@LaunchedEffect
        }

        val isAuthentic = viewModel.isVerifiedNotificationIntent(
          targetTab = targetTab,
          targetCategoryId = targetCatId,
          targetCycleKey = targetCycleKey,
          suppliedAuthTag = authTag,
        )
        clearLaunchExtras()
        if (!isAuthentic) {
          return@LaunchedEffect
        }

        val validatedCatId = targetCatId?.takeIf { id -> categories.any { it.id == id } }
        val validatedCycleKey = targetCycleKey?.takeIf { key ->
          AfterPrayerCycleHelper.parseCycleKey(key, prayerSettings.resolvedTimeZone()) != null
        }

        if (!validatedCatId.isNullOrBlank()) {
          viewModel.selectTab(AppTab.ADHKAR)
          viewModel.openCategory(validatedCatId, validatedCycleKey)
        } else if (!targetTab.isNullOrBlank()) {
          when (targetTab) {
            "PRAYER_TIMES" -> viewModel.openPrayerTimes()
            "TASBEEH" -> viewModel.openTasbeeh()
            "TAHFEEZ" -> viewModel.openTahfeez()
            "ADHKAR" -> viewModel.selectTab(AppTab.ADHKAR)
            "MUSHAF" -> viewModel.selectTab(AppTab.MUSHAF)
            "SETTINGS" -> viewModel.selectTab(AppTab.SETTINGS)
            else -> viewModel.selectTab(AppTab.HOME)
          }
        }
      }

      // Auto-refresh when a new prayer enters or midnight crosses while app stays open in foreground
      LaunchedEffect(prayerSchedule, currentAfterPrayerCycle, prayerSettingsLoaded) {
        if (!prayerSettingsLoaded) return@LaunchedEffect
        val now = System.currentTimeMillis()
        val nextMidnight = Calendar.getInstance().apply {
          timeInMillis = now
          set(Calendar.HOUR_OF_DAY, 0)
          set(Calendar.MINUTE, 0)
          set(Calendar.SECOND, 0)
          set(Calendar.MILLISECOND, 0)
          add(Calendar.DAY_OF_MONTH, 1)
        }.timeInMillis
        val nextPrayerEntryMillis = prayerSchedule.entries
          .firstOrNull { it.timeMillis > now }
          ?.timeMillis
          ?: prayerSchedule.tomorrowFajrMillis
        val nextBoundary = minOf(nextMidnight, nextPrayerEntryMillis) + 250L
        val waitMillis = (nextBoundary - now).coerceIn(1_000L, 86_400_000L)
        delay(waitMillis)
        viewModel.refreshDateIfNeeded()
      }

      LaunchedEffect(currentTab) {
        if (currentTab != AppTab.SETTINGS) {
          viewModel.clearExactAlarmFeedback()
          settingsSubScreen = SettingsSubScreen.MAIN
        }
      }

      LaunchedEffect(currentTab, activeCategoryId, homeSubScreen) {
        lastBackPressAt = 0L
      }

      LaunchedEffect(prayerSettingsLoaded, notificationSettingsLoaded) {
        if (prayerSettingsLoaded) {
          viewModel.refreshGpsIfEnabled()
        }
        if (prayerSettingsLoaded && notificationSettingsLoaded) {
          val nowCanExact = AzkarNotificationManager.canScheduleExactAlarms(context)
          canExactAlarms = nowCanExact
          viewModel.syncExactAlarmPermission(
            sdkInt = Build.VERSION.SDK_INT,
            canScheduleExactNow = nowCanExact,
            prevCanScheduleExact = nowCanExact,
          )
          viewModel.rescheduleNotifications()
        }
      }

      LaunchedEffect(onboardingFlagsLoaded, prayerSettingsLoaded, notificationSettingsLoaded) {
        if (
          onboardingFlagsLoaded &&
          prayerSettingsLoaded &&
          notificationSettingsLoaded &&
          !welcomeStartedThisSession
        ) {
          welcomeStartedThisSession = true
          val notifPermNow = AzkarNotificationManager.hasNotificationPermission(context)
          val locPermNow = LocationHelper.hasLocationPermission(context)
          val batteryNow = AzkarNotificationManager.isIgnoringBatteryOptimizations(context)
          val exactNow = AzkarNotificationManager.canScheduleExactAlarms(context)
          hasNotifPermission = notifPermNow
          hasLocationPermission = locPermNow
          isBatteryUnrestricted = batteryNow
          canExactAlarms = exactNow
          val locationConfigured = isLocationConfigured(prayerSettings, locPermNow)

          if (
            shouldShowWelcomeOnboarding(
              hasShownWelcome = onboardingFlags.hasShownWelcome,
              storedInstallTimeMillis = onboardingFlags.welcomeInstallTimeMillis,
              currentInstallTimeMillis = viewModel.currentInstallTimeMillis,
              hasNotificationPermission = notifPermNow,
              hasLocationPermission = locPermNow,
              isLocationConfigured = locationConfigured,
              isBatteryUnrestricted = batteryNow,
              canScheduleExactAlarms = exactNow,
            )
          ) {
            val initialStep = resolveInitialWelcomeStep(
              hasLocationPermission = locPermNow,
              sdkInt = Build.VERSION.SDK_INT,
              hasNotificationPermission = notifPermNow,
              isBatteryUnrestricted = batteryNow,
              canScheduleExactAlarms = exactNow,
            )
            if (initialStep == WelcomeStep.NONE) {
              completeWelcomeAfterLocation()
            } else {
              activeWelcomeStep = initialStep
            }
          } else {
            finishWelcomeOnboarding()
          }
        }
      }

      LifecycleEventEffect(Lifecycle.Event.ON_START) {
        if (prayerSettingsLoaded) {
          viewModel.refreshGpsIfEnabled()
        }
        if (prayerSettingsLoaded && notificationSettingsLoaded) {
          viewModel.rescheduleNotifications()
        }
      }

      LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        hasNotifPermission = AzkarNotificationManager.hasNotificationPermission(context)
        hasLocationPermission = LocationHelper.hasLocationPermission(context)
        val prevCanExact = canExactAlarms
        val nowCanExact = AzkarNotificationManager.canScheduleExactAlarms(context)
        canExactAlarms = nowCanExact
        if (notificationSettingsLoaded) {
          viewModel.syncExactAlarmPermission(
            sdkInt = Build.VERSION.SDK_INT,
            canScheduleExactNow = nowCanExact,
            prevCanScheduleExact = prevCanExact,
          )
        }
        val batteryNow = AzkarNotificationManager.isIgnoringBatteryOptimizations(context)
        isBatteryUnrestricted = batteryNow
        if (awaitingBatteryOptimizationReturn && activeWelcomeStep == WelcomeStep.BATTERY_UNRESTRICTED) {
          awaitingBatteryOptimizationReturn = false
          if (batteryNow) {
            finishWelcomeAtOrAfterBatteryStep()
          } else {
            batteryStepHint = "لم يتم تفعيل «غير مقيّد» بعد. اضغط الزر مجددًا واختر البطارية ← غير مقيّد، أو اختر «ليس الآن»."
          }
        }
        if (awaitingExactAlarmReturn && activeWelcomeStep == WelcomeStep.EXACT_ALARM) {
          awaitingExactAlarmReturn = false
          if (nowCanExact) {
            finishWelcomeOnboarding()
          } else {
            exactAlarmStepHint = "لم يتم تفعيل «التنبيه الدقيق» بعد. اضغط الزر مجددًا وفعّل الخيار، أو اختر «ليس الآن»."
          }
        }
        viewModel.refreshDateIfNeeded()
        viewModel.refreshIntegrityStatus()
      }

      LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
        viewModel.flushPendingWrites()
      }

      AzkariTheme(settings = settings) {
        if (showFullDownloadReciterPicker) {
          com.example.ui.components.FullDownloadReciterPickerDialog(
            reciters = audioUiState.reciters,
            downloadedAudios = downloadedAudios,
            activeReciterKey = audioUiState.selectedReciterKey,
            isCatalogLoading = audioUiState.isCatalogLoading,
            onDismiss = viewModel::closeFullQuranDownloadReciterPicker,
            onRefreshCatalog = viewModel::refreshAudioRecitersCatalog,
            onSelectReciter = viewModel::selectReciterForFullQuranDownload,
          )
        }

        fullDownloadEstimate?.let { estimate ->
          val chosenReciter = selectedFullDownloadReciter ?: audioUiState.selectedReciter()
          val chosenQuality = selectedFullDownloadQuality ?: audioUiState.selectedQualityTier
          com.example.ui.components.FullQuranDownloadConfirmDialog(
            reciter = chosenReciter,
            reciterName = chosenReciter?.reciterName.orEmpty(),
            selectedQualityTier = chosenQuality,
            estimate = estimate,
            isEstimating = isEstimatingDownloadSize,
            defaultWifiOnly = audioUiState.fullDownloadWifiOnly,
            onSelectQuality = viewModel::selectQualityForFullQuranDownload,
            onChangeReciter = viewModel::backToFullQuranDownloadReciterPicker,
            onDismiss = viewModel::clearFullQuranDownloadEstimate,
            onConfirmStart = { wifiOnly -> viewModel.confirmStartFullQuranDownload(wifiOnly) },
          )
        }

        when (activeWelcomeStep) {
          WelcomeStep.LOCATION_CHOICE -> {
            AlertDialog(
              onDismissRequest = {},
              properties = DialogProperties(
                dismissOnBackPress = false,
                dismissOnClickOutside = false,
              ),
              title = { Text("تحديد الموقع لمواقيت الصلاة") },
              text = { Text("لحساب مواقيت الصلاة بدقة حسب مكانك، ولا يغادر موقعك جهازك") },
              confirmButton = {
                Column(
                  modifier = Modifier.fillMaxWidth(),
                  verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Button(
                    onClick = {
                      viewModel.markLocationPermissionPrompted()
                      viewModel.markAskedOsLocationPerm()
                      welcomeLocationPermLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                    },
                    modifier = Modifier
                      .fillMaxWidth()
                      .testTag("allow_location_dialog_button"),
                  ) {
                    Text("السماح بالموقع")
                  }
                  OutlinedButton(
                    onClick = { activeWelcomeStep = WelcomeStep.CITY_PICKER },
                    modifier = Modifier
                      .fillMaxWidth()
                      .testTag("manual_city_dialog_button"),
                  ) {
                    Text("اختيار المدينة يدويًا")
                  }
                }
              },
            )
          }

          WelcomeStep.CITY_PICKER -> {
            Dialog(
              onDismissRequest = {},
              properties = DialogProperties(
                usePlatformDefaultWidth = false,
                dismissOnBackPress = false,
                dismissOnClickOutside = false,
              ),
            ) {
              Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp,
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 16.dp, vertical = 24.dp)
                  .widthIn(max = 540.dp),
              ) {
                Column(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                ) {
                  Text(
                    text = "اختيار المدينة",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                  Spacer(modifier = Modifier.height(4.dp))
                  Text(
                    text = "اختر الدولة ثم المدينة لحساب مواقيت الصلاة وجدولة التنبيهات",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  Spacer(modifier = Modifier.height(12.dp))
                  CountryCityPickerSection(
                    initialCountry = prayerSettings.selectedCountry,
                    selectedCityId = null,
                    onSelectCountry = viewModel::selectPrayerCountry,
                    onSelectCity = { cityId ->
                      viewModel.selectPrayerCity(cityId)
                      completeWelcomeAfterLocation()
                    },
                    listModifier = Modifier
                      .fillMaxWidth()
                      .heightIn(max = 320.dp),
                  )
                }
              }
            }
          }

          WelcomeStep.NOTIFICATIONS -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
              AlertDialog(
                onDismissRequest = {},
                properties = DialogProperties(
                  dismissOnBackPress = false,
                  dismissOnClickOutside = false,
                ),
                title = { Text("تنبيهات الصلاة والأذكار") },
                text = { Text("لتصلك أذكار الصباح والمساء وتنبيهات الصلاة في مواعيدها") },
                confirmButton = {
                  Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                  ) {
                    Button(
                      onClick = {
                        viewModel.markAskedOsNotifPerm()
                        welcomeNotificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                      },
                      modifier = Modifier
                        .fillMaxWidth()
                        .testTag("allow_notifications_dialog_button"),
                    ) {
                      Text("تفعيل التنبيهات")
                    }
                    TextButton(
                      onClick = { finishWelcomeAtOrAfterNotifStep(false) },
                      modifier = Modifier.testTag("skip_notifications_dialog_button"),
                    ) {
                      Text(
                        text = "ليس الآن",
                        style = MaterialTheme.typography.labelMedium,
                      )
                    }
                  }
                },
              )
            }
          }

          WelcomeStep.BATTERY_UNRESTRICTED -> {
            AlertDialog(
              onDismissRequest = {},
              properties = DialogProperties(
                dismissOnBackPress = false,
                dismissOnClickOutside = false,
              ),
              title = { Text("تفعيل البطارية غير المقيّدة") },
              text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                  Text(
                    text = "حتى تصلك إشعارات الأذان والأذكار في مواعيدها دون تأخير أو إيقاف من النظام، يُنصح بتفعيل خيار «غير مقيّد» للبطارية.\n\nبعد فتح الصفحة: البطارية ← غير مقيّد",
                  )
                  val hint = batteryStepHint
                  if (!hint.isNullOrBlank()) {
                    Text(
                      text = hint,
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.error,
                    )
                  }
                }
              },
              confirmButton = {
                Column(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  Button(
                    onClick = {
                      batteryStepHint = null
                      awaitingBatteryOptimizationReturn = true
                      openBatteryUnrestrictedSettings()
                    },
                    modifier = Modifier
                      .fillMaxWidth()
                      .testTag("allow_battery_unrestricted_dialog_button"),
                  ) {
                    Text("فتح إعدادات البطارية")
                  }
                  TextButton(
                    onClick = { finishWelcomeAtOrAfterBatteryStep() },
                    modifier = Modifier.testTag("skip_battery_unrestricted_dialog_button"),
                  ) {
                    Text(
                      text = "ليس الآن",
                      style = MaterialTheme.typography.labelMedium,
                    )
                  }
                }
              },
            )
          }

          WelcomeStep.EXACT_ALARM -> {
            AlertDialog(
              onDismissRequest = {},
              properties = DialogProperties(
                dismissOnBackPress = false,
                dismissOnClickOutside = false,
              ),
              title = { Text("تفعيل التنبيه الدقيق") },
              text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                  Text(
                    text = "لضمان وصول تنبيهات الأذان والإقامة والأذكار في وقتها بالضبط دون تأخير من النظام، يُنصح بتفعيل إذن «المنبّهات والتذكيرات / التنبيه الدقيق».",
                  )
                  val hint = exactAlarmStepHint
                  if (!hint.isNullOrBlank()) {
                    Text(
                      text = hint,
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.error,
                    )
                  }
                }
              },
              confirmButton = {
                Column(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  Button(
                    onClick = {
                      exactAlarmStepHint = null
                      awaitingExactAlarmReturn = true
                      openExactAlarmSettings()
                    },
                    modifier = Modifier
                      .fillMaxWidth()
                      .testTag("allow_exact_alarm_dialog_button"),
                  ) {
                    Text("فتح إعدادات التنبيه الدقيق")
                  }
                  TextButton(
                    onClick = { finishWelcomeOnboarding() },
                    modifier = Modifier.testTag("skip_exact_alarm_dialog_button"),
                  ) {
                    Text(
                      text = "ليس الآن",
                      style = MaterialTheme.typography.labelMedium,
                    )
                  }
                }
              },
            )
          }

          WelcomeStep.NONE -> Unit
        }

        val displayAdhanFeaturePrompt = onboardingFlagsLoaded &&
          shouldShowAdhanFeaturePrompt(
            hasShownAdhanFeaturePrompt = onboardingFlags.hasShownAdhanFeaturePromptV216,
            hasShownWelcome = onboardingFlags.hasShownWelcome,
            storedInstallTimeMillis = onboardingFlags.welcomeInstallTimeMillis,
            currentInstallTimeMillis = viewModel.currentInstallTimeMillis,
            isWelcomeDialogActive = activeWelcomeStep != WelcomeStep.NONE,
          )

        if (displayAdhanFeaturePrompt) {
          AlertDialog(
            onDismissRequest = { viewModel.markAdhanFeaturePromptShown(alsoMarkWhatsNewSeen = true) },
            title = {
              Text(
                text = "جديد: أصوات الأذان والمؤذنين",
                fontWeight = FontWeight.Bold,
              )
            },
            text = {
              Text(
                text = "أضفنا 4 أصوات قصيرة مشهورة بجودة عالية (علي بن أحمد ملا، مشاري العفاسي، عبد الباسط عبد الصمد، حمد الدغريري)، بالإضافة للأذان الكامل بـ 14 مؤذناً مع إمكانية المعاينة قبل الاختيار والعمل بدون إنترنت.\n\nهل ترغب في فتح القائمة وتجربة الصوت المناسب لك الآن؟",
              )
            },
            confirmButton = {
              Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Button(
                  onClick = {
                    viewModel.markAdhanFeaturePromptShown(alsoMarkWhatsNewSeen = true)
                    scrollNotificationsToAdhanCard = true
                    settingsSubScreen = SettingsSubScreen.NOTIFICATIONS
                    viewModel.selectTab(AppTab.SETTINGS)
                  },
                  modifier = Modifier
                    .fillMaxWidth()
                    .testTag("open_adhan_feature_prompt_button"),
                ) {
                  Text("استكشاف واختيار صوت الأذان")
                }
                TextButton(
                  onClick = { viewModel.markAdhanFeaturePromptShown(alsoMarkWhatsNewSeen = true) },
                  modifier = Modifier.testTag("skip_adhan_feature_prompt_button"),
                ) {
                  Text(
                    text = "ليس الآن",
                    style = MaterialTheme.typography.labelMedium,
                  )
                }
              }
            },
          )
        }

        if (
          showWhatsNew &&
          onboardingFlagsLoaded &&
          !displayAdhanFeaturePrompt &&
          activeWelcomeStep == WelcomeStep.NONE &&
          onboardingFlags.hasShownWelcome &&
          onboardingFlags.welcomeInstallTimeMillis == viewModel.currentInstallTimeMillis
        ) {
          WhatsNewDialog(onDismiss = viewModel::dismissWhatsNew)
        }

        val activeUpdateRelease = updateUiState.bannerRelease ?: updateUiState.latestKnownRelease
        val isEligibleForAutoUpdateDialog = onboardingFlagsLoaded &&
          !displayAdhanFeaturePrompt &&
          !showWhatsNew &&
          activeWelcomeStep == WelcomeStep.NONE &&
          currentTab == AppTab.HOME &&
          homeSubScreen == HomeSubScreen.NONE &&
          activeCategoryId == null &&
          activeSurahContent == null &&
          !isAmbientModeOpen &&
          !isQuranListenOpen &&
          !isRecitersScreenOpen &&
          !showFullDownloadReciterPicker

        LaunchedEffect(
          pendingOpenUpdateDialog,
          activeUpdateRelease,
          displayAdhanFeaturePrompt,
          showWhatsNew,
          activeWelcomeStep,
        ) {
          if (
            pendingOpenUpdateDialog &&
            activeUpdateRelease != null &&
            !displayAdhanFeaturePrompt &&
            !showWhatsNew &&
            activeWelcomeStep == WelcomeStep.NONE
          ) {
            viewModel.consumePendingOpenUpdateDialog()
            viewModel.markUpdateDialogShownThisSession()
            showUpdateDialog = true
          }
        }

        LaunchedEffect(
          activeUpdateRelease,
          updateUiState.skippedVersion,
          updateUiState.lastLaterAtMs,
          updateUiState.snoozedUntilMs,
          updateDialogShownThisSession,
          isEligibleForAutoUpdateDialog,
          showUpdateDialog,
        ) {
          if (
            !showUpdateDialog &&
            com.example.update.UpdateLogic.shouldShowUpdateDialog(
              release = activeUpdateRelease,
              currentVersion = BuildConfig.VERSION_NAME,
              skippedVersion = updateUiState.skippedVersion,
              lastLaterAtMs = updateUiState.lastLaterAtMs,
              snoozedUntilMs = updateUiState.snoozedUntilMs,
              nowMs = System.currentTimeMillis(),
              shownThisSession = updateDialogShownThisSession,
              isEligibleScreenState = isEligibleForAutoUpdateDialog,
            )
          ) {
            viewModel.markUpdateDialogShownThisSession()
            showUpdateDialog = true
          }
        }

        if (showUpdateDialog && activeUpdateRelease != null) {
          com.example.ui.components.UpdateDetailsDialog(
            release = activeUpdateRelease,
            currentVersion = BuildConfig.VERSION_NAME,
            onDownload = {
              val opened = viewModel.openUpdateDownloadUrl(context, activeUpdateRelease.downloadUrl)
              showUpdateDialog = false
              if (!opened) {
                scope.launch {
                  snackbarHostState.currentSnackbarData?.dismiss()
                  snackbarHostState.showSnackbar(
                    message = "تعذر فتح رابط التحديث. تحقق من الرابط أو وجود متصفح على الجهاز.",
                    duration = SnackbarDuration.Short,
                  )
                }
              }
            },
            onLater = {
              showUpdateDialog = false
              viewModel.snoozeAvailableUpdate()
            },
            onSkipVersion = {
              showUpdateDialog = false
              viewModel.skipAvailableUpdate(activeUpdateRelease.versionName)
            },
            onDismiss = { showUpdateDialog = false },
          )
        }

        val activeCategory = activeCategoryId?.let { id ->
          categories.firstOrNull { it.id == id }
        }

        if (activeCategory != null) {
          val activeAfterPrayerCycle = openedAfterPrayerCycle ?: currentAfterPrayerCycle
          DhikrScreen(
            category = activeCategory,
            currentIndex = currentDhikrIndex,
            showCompletedView = showCompleted,
            dailyProgress = dailyProgress,
            afterPrayerProgress = afterPrayerProgress,
            afterPrayerCycle = activeAfterPrayerCycle,
            dhikrInfoMap = dhikrInfoMap,
            hasSeenDhikrInfoHint = hasSeenDhikrInfoHint,
            settings = settings,
            onTapCount = viewModel::tapCurrentDhikr,
            onDhikrInfoHintShown = viewModel::markDhikrInfoHintSeen,
            onDhikrLongPressHaptic = viewModel::triggerDhikrInfoLongPressHaptic,
            onPrevious = viewModel::previousDhikr,
            onNext = viewModel::nextDhikr,
            onJumpToDhikr = viewModel::jumpToDhikr,
            onResetDhikr = viewModel::resetCurrentDhikr,
            onRestartCategory = viewModel::restartCategoryFromBeginning,
            onBack = viewModel::closeCategory,
            isCustomOrderActive = !customAdhkarOrder[activeCategory.id].isNullOrEmpty(),
            onMoveDhikrItem = { from, to -> viewModel.moveDhikrItemInCategory(activeCategory.id, from, to) },
            onMoveDhikrItemToFirst = { from -> viewModel.moveDhikrItemToFirst(activeCategory.id, from) },
            onMoveDhikrItemToLast = { from -> viewModel.moveDhikrItemToLast(activeCategory.id, from) },
            onResetCategoryOrder = { viewModel.resetDhikrCategoryOrder(activeCategory.id) },
          )
        } else if (activeSurahContent != null || isSurahLoading) {
          SurahReaderScreen(
            surahContent = activeSurahContent,
            surahs = surahSummaries,
            isSurahLoading = isSurahLoading,
            tafsirMap = activeTafsirMap,
            activeTafsirSlug = activeTafsirSlug,
            isTafsirLoading = isTafsirLoading,
            selectedAyahId = selectedAyahId,
            pendingScrollToAyahId = pendingScrollToAyahId,
            bookmarks = mushafBookmarks,
            settings = settings,
            onSelectAyah = viewModel::selectAyahForTafsir,
            onNavigatePrevAyah = viewModel::navigateTafsirPrevious,
            onNavigateNextAyah = viewModel::navigateTafsirNext,
            onDismissTafsir = viewModel::dismissAyahTafsir,
            onSelectTafsirSource = viewModel::selectTafsirSource,
            onToggleBookmark = { verse ->
              activeSurahContent?.summary?.let { summary ->
                viewModel.toggleMushafBookmark(summary, verse)
              }
            },
            onUpdateReadingPosition = { surahId, surahNameAr, ayahId ->
              viewModel.updateMushafReadingPosition(surahId, surahNameAr, ayahId)
            },
            onClearPendingScroll = viewModel::clearPendingScrollToAyah,
            onOpenSurah = { surahId -> viewModel.openSurah(surahId, null, fromReaderNavigation = true) },
            onOpenSurahAtAyah = { surahId, ayahId -> viewModel.openSurah(surahId, ayahId, fromReaderNavigation = true) },
            onOpenPage = { page -> viewModel.openPage(page, fromReaderNavigation = true) },
            onBack = viewModel::closeSurah,
            audioUiState = audioUiState,
            downloadedAudios = downloadedAudios,
            downloadProgressMap = downloadProgressMap,
            onRefreshAudioReciters = viewModel::refreshAudioRecitersCatalog,
            onSelectAudioReciter = viewModel::selectAudioReciter,
            onSelectAudioQualityTier = viewModel::selectAudioQualityTier,
            onSelectAudioPlaybackMode = viewModel::selectAudioPlaybackMode,
            onSetAudioSpeed = viewModel::setAudioPlaybackSpeed,
            onPlayOrToggleNormalSurah = viewModel::playOrToggleNormalSurahAudio,
            onSeekAudio = viewModel::seekAudioPlayback,
            onStopAudio = viewModel::stopAudioPlayback,
            onStartMemorization = viewModel::startAudioMemorizationSession,
            onSkipMemorizationRead = viewModel::skipAudioMemorizationReadWait,
            onDownloadSurahAudio = viewModel::downloadSurahAudio,
            onCancelSurahDownload = viewModel::cancelSurahAudioDownload,
            onPlayDownloadedAudio = viewModel::playDownloadedSurahAudio,
            onDeleteDownloadedAudio = viewModel::deleteDownloadedSurahAudio,
            onClearAllDownloads = viewModel::clearAllDownloadedSurahAudio,
            onClearAudioMessages = viewModel::clearAudioErrorAndNotice,
            onPlayFromAyah = viewModel::playFromAyahAudio,
            onDismissMissingAyahTimingPrompt = viewModel::dismissMissingAyahTimingPrompt,
            onConfirmPlayFromSurahStartForPrompt = viewModel::confirmPlayFromSurahStartForPrompt,
            onRetryAudio = viewModel::retryLastAudioPlayback,
            onAyahLongPressHaptic = viewModel::triggerDhikrInfoLongPressHaptic,
            onStartSleepTimerMinutes = viewModel::startSleepTimerMinutes,
            onStartSleepTimerUntilSurahEnd = viewModel::startSleepTimerUntilSurahEnd,
            onAddSleepTimerFiveMin = { viewModel.addSleepTimerMinutes(5) },
            onCancelSleepTimer = viewModel::cancelSleepTimer,
            onOpenAmbientMode = viewModel::openAmbientMode,
          )
        } else if (isRecitersScreenOpen) {
          com.example.ui.screens.RecitersScreen(
            audioState = audioUiState,
            downloadedAudios = downloadedAudios,
            onSelectReciter = viewModel::selectAudioReciter,
            onRefreshReciters = viewModel::refreshAudioRecitersCatalog,
            onPlayDownloadedAudio = viewModel::playDownloadedSurahAudio,
            onPauseAudio = viewModel::pauseAudioPlayback,
            onDeleteSingleDownload = viewModel::deleteDownloadedSurahAudio,
            onDeleteAllForReciter = viewModel::deleteAllDownloadsForReciter,
            onStartFullQuranDownloadForReciter = viewModel::selectReciterForFullQuranDownload,
            onBack = viewModel::closeRecitersScreen,
          )
        } else if (isQuranListenOpen) {
          QuranListenScreen(
            surahs = surahSummaries,
            audioState = audioUiState,
            downloadedAudios = downloadedAudios,
            onPlaySurah = { surahId, surahNameAr ->
              viewModel.playSurahAudioFromPosition(surahId, surahNameAr, 0L)
            },
            onResumeLastListen = viewModel::resumeLastListenAudio,
            onPause = viewModel::pauseAudioPlayback,
            onResume = viewModel::resumeAudioPlayback,
            onPlayPauseToggle = {
              val first = surahSummaries.firstOrNull()
              viewModel.toggleAudioPlayPause(
                fallbackSurahId = first?.id,
                fallbackSurahNameAr = first?.nameAr.orEmpty(),
              )
            },
            onSeekTo = viewModel::seekAudioPlayback,
            onSeekRelative = viewModel::seekAudioRelative,
            onPlayPrevSurah = viewModel::playPreviousSurahAudio,
            onPlayNextSurah = viewModel::playNextSurahAudio,
            onSetSpeed = viewModel::setAudioPlaybackSpeed,
            onToggleAutoAdvance = viewModel::setAudioAutoAdvanceEnabled,
            onCycleRepeatMode = viewModel::cycleAudioRepeatMode,
            onSelectReciter = viewModel::selectAudioReciter,
            onRefreshReciters = viewModel::refreshAudioRecitersCatalog,
            onStartSleepTimerMinutes = viewModel::startSleepTimerMinutes,
            onStartSleepTimerUntilSurahEnd = viewModel::startSleepTimerUntilSurahEnd,
            onAddSleepTimerFiveMin = { viewModel.addSleepTimerMinutes(5) },
            onCancelSleepTimer = viewModel::cancelSleepTimer,
            onRetryLastPlayback = viewModel::retryLastAudioPlayback,
            onClearMessages = viewModel::clearAudioErrorAndNotice,
            onBack = viewModel::closeQuranListen,
            initialScroll = viewModel.getListScroll(com.example.viewmodel.ListUiStateMemory.KEY_QURAN_LISTEN),
            initialSearchQuery = viewModel.getListFilter(com.example.viewmodel.ListUiStateMemory.KEY_QURAN_LISTEN).searchQuery,
            onSaveScroll = { idx, off ->
              viewModel.saveListScroll(com.example.viewmodel.ListUiStateMemory.KEY_QURAN_LISTEN, idx, off)
            },
            onSaveSearchQuery = { q ->
              viewModel.saveListSearch(com.example.viewmodel.ListUiStateMemory.KEY_QURAN_LISTEN, q)
            },
            downloadProgressMap = downloadProgressMap,
            downloadQueueState = downloadQueueState,
            onToggleOfflineMode = viewModel::setAudioOfflineModeEnabled,
            onTapOfflineNotDownloaded = viewModel::showOfflineNotDownloadedMessage,
            onStartFullQuranDownload = viewModel::openFullQuranDownloadReciterPicker,
            onPauseFullQuranDownload = viewModel::pauseFullQuranDownload,
            onResumeFullQuranDownload = viewModel::resumeFullQuranDownload,
            onCancelFullQuranDownload = viewModel::cancelFullQuranDownload,
            onRetryFailedFullQuranDownloads = viewModel::retryFailedFullQuranDownloads,
            onDismissFullQuranDownloadSummary = viewModel::dismissFullQuranDownloadSummary,
            onDownloadSingleSurah = viewModel::downloadSurahAudio,
            onCancelSingleSurah = viewModel::cancelSurahAudioDownload,
            onDeleteSingleSurah = viewModel::deleteDownloadedSurahForReciter,
            onOpenAmbientMode = viewModel::openAmbientMode,
            onOpenRecitersScreen = viewModel::openRecitersScreen,
            onSetQueueMode = viewModel::setAudioQueueMode,
            onToggleShuffleMode = viewModel::toggleAudioShuffleMode,
            onReshuffleQueue = viewModel::reshuffleAudioQueue,
            onMoveActiveQueueItem = viewModel::moveActiveQueueItem,
            onMoveActiveQueueItemToFirst = viewModel::moveActiveQueueItemToFirst,
            onMoveActiveQueueItemToLast = viewModel::moveActiveQueueItemToLast,
            onRemoveSurahFromActiveQueue = viewModel::removeSurahFromActiveQueue,
            onResetQueueToOriginal = viewModel::resetAudioQueueToOriginal,
            onMoveCustomQueueItem = viewModel::moveCustomQueueItem,
            onToggleCustomSurahExcluded = viewModel::toggleCustomSurahExcluded,
            onResetCustomQueueToMushaf = viewModel::resetCustomQueueToMushaf,
            onReverseCustomQueueOrder = viewModel::reverseCustomQueueOrder,
          )
        } else if (currentTab == AppTab.HOME && homeSubScreen == HomeSubScreen.PRAYER_TIMES) {
          PrayerTimesScreen(
            schedule = prayerSchedule,
            prayerSettings = prayerSettings,
            appSettings = settings,
            gpsStatus = gpsStatus,
            onSelectCountry = viewModel::selectPrayerCountry,
            onSelectCity = viewModel::selectPrayerCity,
            onEnableGpsMode = { requestGpsWithPermission(true) },
            onRetryGps = { requestGpsWithPermission(false) },
            onRequestLocationPermission = { requestGpsWithPermission(false) },
            onCheckDateRollover = viewModel::recalculatePrayerScheduleIfDateChanged,
            onBack = viewModel::closeHomeSubScreen,
            initialScroll = viewModel.getListScroll(com.example.viewmodel.ListUiStateMemory.KEY_PRAYER_TIMES),
            onSaveScroll = { idx, off ->
              viewModel.saveListScroll(com.example.viewmodel.ListUiStateMemory.KEY_PRAYER_TIMES, idx, off)
            },
          )
        } else if (currentTab == AppTab.HOME && homeSubScreen == HomeSubScreen.TASBEEH) {
          TasbeehScreen(
            tasbeehState = tasbeehState,
            activeLabel = viewModel.getActiveTasbeehLabel(tasbeehState),
            settings = settings,
            onTap = viewModel::tapTasbeeh,
            onSelectPreset = viewModel::selectTasbeehPreset,
            onUpdateCustomText = viewModel::updateTasbeehCustomText,
            onSelectTarget = viewModel::selectTasbeehTarget,
            onResetSession = viewModel::resetTasbeehSession,
            onBack = viewModel::closeHomeSubScreen,
          )
        } else if (currentTab == AppTab.HOME && homeSubScreen == HomeSubScreen.TAHFEEZ) {
          TahfeezScreen(
            tahfeezState = tahfeezState,
            surahs = surahSummaries,
            readingPosition = mushafReadingPosition,
            onSavePlan = viewModel::saveTahfeezPlan,
            onToggleDayCompleted = viewModel::toggleTahfeezDayCompleted,
            onResetPlan = viewModel::resetTahfeezPlan,
            onOpenPageInMushaf = viewModel::openPage,
            onBack = viewModel::closeHomeSubScreen,
            initialPlanScroll = viewModel.getListScroll(com.example.viewmodel.ListUiStateMemory.KEY_TAHFEEZ_PLAN),
            initialScheduleScroll = viewModel.getListScroll(com.example.viewmodel.ListUiStateMemory.KEY_TAHFEEZ_SCHEDULE),
            onSavePlanScroll = { idx, off ->
              viewModel.saveListScroll(com.example.viewmodel.ListUiStateMemory.KEY_TAHFEEZ_PLAN, idx, off)
            },
            onSaveScheduleScroll = { idx, off ->
              viewModel.saveListScroll(com.example.viewmodel.ListUiStateMemory.KEY_TAHFEEZ_SCHEDULE, idx, off)
            },
          )
        } else if (currentTab == AppTab.HOME && homeSubScreen == HomeSubScreen.KHATMAH) {
          KhatmahScreen(
            state = khatmahState,
            todayDateKey = viewModel.resolveCurrentFajrDayKey(),
            surahSummaries = surahSummaries,
            pageToSurahNameMap = pageToSurahNameMap,
            openWizardInitially = khatmahOpenWizardFlag,
            onConsumeOpenWizardFlag = viewModel::consumeKhatmahOpenWizardFlag,
            onBack = viewModel::closeHomeSubScreen,
            onOpenMushafPage = viewModel::openMushafAtPage,
            onStartNewKhatmah = viewModel::startNewKhatmah,
            onChangeFixedDays = viewModel::changeKhatmahFixedDays,
            onChangeOpenPagesPerDay = viewModel::changeKhatmahOpenPagesPerDay,
            onSetPaused = viewModel::setKhatmahPaused,
            onFinishKhatmah = viewModel::finishKhatmah,
            onSetReachedPage = viewModel::setKhatmahReachedPage,
            onToggleTodayWird = { checked -> viewModel.toggleKhatmahTodayWird(checked) },
          )
        } else {
          BackHandler(enabled = currentTab != AppTab.HOME) {
            snackbarHostState.currentSnackbarData?.dismiss()
            viewModel.selectTab(AppTab.HOME)
          }

          BackHandler(enabled = currentTab == AppTab.HOME) {
            val now = SystemClock.elapsedRealtime()
            if (now - lastBackPressAt <= 2500L) {
              snackbarHostState.currentSnackbarData?.dismiss()
              viewModel.flushPendingWrites()
              this@MainActivity.finish()
            } else {
              lastBackPressAt = now
              scope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                val result = snackbarHostState.showSnackbar(
                  message = "اضغط رجوع مرة أخرى للخروج من التطبيق",
                  actionLabel = "خروج",
                  duration = SnackbarDuration.Short,
                )
                if (result == SnackbarResult.ActionPerformed) {
                  viewModel.flushPendingWrites()
                  this@MainActivity.finish()
                }
              }
            }
          }

          AzkariMainShell(
            currentTab = currentTab,
            onSelectTab = viewModel::selectTab,
            snackbarHostState = snackbarHostState,
          ) { modifier ->
            when (currentTab) {
              AppTab.HOME -> HomeScreen(
                categories = categories,
                dailyProgress = dailyProgress,
                afterPrayerProgress = afterPrayerProgress,
                afterPrayerCycle = currentAfterPrayerCycle,
                prayerSchedule = prayerSchedule,
                prayerSettings = prayerSettings,
                tasbeehState = tasbeehState,
                tahfeezState = tahfeezState,
                mushafReadingPosition = mushafReadingPosition,
                settings = settings,
                onOpenCategory = { catId -> viewModel.openCategory(catId) },
                onOpenAllAdhkar = { viewModel.selectTab(AppTab.ADHKAR) },
                onOpenPrayerTimes = viewModel::openPrayerTimes,
                onOpenTasbeeh = viewModel::openTasbeeh,
                onOpenTahfeez = viewModel::openTahfeez,
                onOpenSurah = viewModel::openSurah,
                onResumeReading = viewModel::openResumeReading,
                onCheckDateRollover = viewModel::recalculatePrayerScheduleIfDateChanged,
                integrityWarning = integrityWarning,
                initialScroll = viewModel.getListScroll(com.example.viewmodel.ListUiStateMemory.KEY_HOME_MAIN),
                onSaveScroll = { idx, off ->
                  viewModel.saveListScroll(com.example.viewmodel.ListUiStateMemory.KEY_HOME_MAIN, idx, off)
                },
                dailyTasksState = dailyTasksState,
                dailyTasksStreakState = dailyTasksStreakState,
                khatmahState = khatmahState,
                pageToSurahNameMap = pageToSurahNameMap,
                onToggleDailyTask = viewModel::setDailyTaskCompleted,
                onToggleDailyOptionalTask = viewModel::setDailyOptionalTaskEnabled,
                onChangeDailyWirdPages = viewModel::setDailyWirdPages,
                onSetDailyTaskStreakDayCompleted = viewModel::setDailyTaskStreakDayCompleted,
                onOpenKhatmah = viewModel::openKhatmah,
                onOpenMushafPage = viewModel::openMushafAtPage,
                onSetKhatmahReachedPage = viewModel::setKhatmahReachedPage,
                onShowDailyTasksSavedMessage = {
                  scope.launch {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(
                      message = "تم حفظ مهامك",
                      duration = SnackbarDuration.Short,
                    )
                  }
                },
                availableUpdate = updateUiState.bannerRelease,
                onOpenUpdateDetails = { showUpdateDialog = true },
                onSnoozeUpdateBanner = viewModel::snoozeAvailableUpdate,
                modifier = modifier,
              )

              AppTab.MUSHAF -> {
                val mushafFilter = viewModel.getListFilter(com.example.viewmodel.ListUiStateMemory.KEY_MUSHAF_FILTER)
                MushafScreen(
                  surahs = surahSummaries,
                  readingPosition = mushafReadingPosition,
                  bookmarks = mushafBookmarks,
                  onOpenSurah = viewModel::openSurah,
                  onOpenPage = viewModel::openPage,
                  onRemoveBookmark = viewModel::removeMushafBookmark,
                  integrityWarning = integrityWarning,
                  audioUiState = audioUiState,
                  downloadedAudios = downloadedAudios,
                  onPlayDownloadedAudio = viewModel::playDownloadedSurahAudio,
                  onDeleteDownloadedAudio = viewModel::deleteDownloadedSurahAudio,
                  onClearAllDownloads = viewModel::clearAllDownloadedSurahAudio,
                  onPauseAudio = viewModel::pauseAudioPlayback,
                  onResumeAudio = viewModel::resumeAudioPlayback,
                  onStopAudio = viewModel::stopAudioPlayback,
                  onOpenListenScreen = viewModel::openQuranListen,
                  initialSelectedSubTab = mushafFilter.selectedSubTab,
                  initialSearchQuery = mushafFilter.searchQuery,
                  initialSurahsScroll = viewModel.getListScroll(com.example.viewmodel.ListUiStateMemory.KEY_MUSHAF_SURAHS),
                  initialBookmarksScroll = viewModel.getListScroll(com.example.viewmodel.ListUiStateMemory.KEY_MUSHAF_BOOKMARKS),
                  initialDownloadsScroll = viewModel.getListScroll(com.example.viewmodel.ListUiStateMemory.KEY_MUSHAF_DOWNLOADS),
                  pendingScrollToSurahId = pendingMushafScrollToSurahId,
                  onSaveSubTab = { tab ->
                    viewModel.saveListSubTab(com.example.viewmodel.ListUiStateMemory.KEY_MUSHAF_FILTER, tab)
                  },
                  onSaveSearchQuery = { q ->
                    viewModel.saveListSearch(com.example.viewmodel.ListUiStateMemory.KEY_MUSHAF_FILTER, q)
                  },
                  onSaveSurahsScroll = { idx, off ->
                    viewModel.saveListScroll(com.example.viewmodel.ListUiStateMemory.KEY_MUSHAF_SURAHS, idx, off)
                  },
                  onSaveBookmarksScroll = { idx, off ->
                    viewModel.saveListScroll(com.example.viewmodel.ListUiStateMemory.KEY_MUSHAF_BOOKMARKS, idx, off)
                  },
                  onSaveDownloadsScroll = { idx, off ->
                    viewModel.saveListScroll(com.example.viewmodel.ListUiStateMemory.KEY_MUSHAF_DOWNLOADS, idx, off)
                  },
                  onConsumePendingScrollToSurah = viewModel::consumePendingMushafScrollToSurah,
                  onOpenSurahFromList = { surahId ->
                    viewModel.openSurah(surahId, null, fromSurahList = true)
                  },
                  downloadProgressMap = downloadProgressMap,
                  downloadQueueState = downloadQueueState,
                  onStartFullQuranDownload = viewModel::openFullQuranDownloadReciterPicker,
                  onPauseFullQuranDownload = viewModel::pauseFullQuranDownload,
                  onResumeFullQuranDownload = viewModel::resumeFullQuranDownload,
                  onCancelFullQuranDownload = viewModel::cancelFullQuranDownload,
                  onRetryFailedFullQuranDownloads = viewModel::retryFailedFullQuranDownloads,
                  onDismissFullQuranDownloadSummary = viewModel::dismissFullQuranDownloadSummary,
                  onDownloadSingleSurah = viewModel::downloadSurahAudio,
                  onCancelSingleSurah = viewModel::cancelSurahAudioDownload,
                  onDeleteSingleSurah = viewModel::deleteDownloadedSurahForReciter,
                  onOpenAmbientMode = viewModel::openAmbientMode,
                  onOpenRecitersScreen = viewModel::openRecitersScreen,
                  onOpenKhatmah = viewModel::openKhatmah,
                  onToggleOfflineMode = viewModel::setAudioOfflineModeEnabled,
                  onPlaySurahAudio = viewModel::playOrToggleNormalSurahAudio,
                  onTapOfflineNotDownloaded = viewModel::showOfflineNotDownloadedMessage,
                  quranFontChoice = settings.dhikrFontChoice,
                  modifier = modifier,
                )
              }

              AppTab.ADHKAR -> AdhkarScreen(
                categories = categories,
                searchIndex = searchIndex,
                dailyProgress = dailyProgress,
                afterPrayerProgress = afterPrayerProgress,
                afterPrayerCycle = currentAfterPrayerCycle,
                headerAyahText = dhikrHeaderAyahText,
                onOpenCategory = { catId -> viewModel.openCategory(catId) },
                onOpenDhikr = viewModel::openCategoryAtItem,
                integrityWarning = integrityWarning,
                initialScroll = viewModel.getListScroll(com.example.viewmodel.ListUiStateMemory.KEY_ADHKAR_MAIN),
                initialSearchQuery = viewModel.getListFilter(com.example.viewmodel.ListUiStateMemory.KEY_ADHKAR_MAIN).searchQuery,
                onSaveScroll = { idx, off ->
                  viewModel.saveListScroll(com.example.viewmodel.ListUiStateMemory.KEY_ADHKAR_MAIN, idx, off)
                },
                onSaveSearchQuery = { q ->
                  viewModel.saveListSearch(com.example.viewmodel.ListUiStateMemory.KEY_ADHKAR_MAIN, q)
                },
                dhikrFontChoice = settings.dhikrFontChoice,
                modifier = modifier,
              )

              AppTab.SETTINGS -> when (settingsSubScreen) {
                SettingsSubScreen.MAIN -> SettingsScreen(
                  settings = settings,
                  prayerSettings = prayerSettings,
                  notificationSettings = notificationSettings,
                  hasNotificationPermission = hasNotifPermission,
                  hasLocationPermission = hasLocationPermission,
                  onOpenNotifications = { settingsSubScreen = SettingsSubScreen.NOTIFICATIONS },
                  onRequestNotificationPermission = requestNotificationPermissionOrOpenSettings,
                  onRequestLocationPermission = { requestGpsWithPermission(true) },
                  onOpenWhatsNew = viewModel::openWhatsNew,
                  onSelectTheme = viewModel::setThemeId,
                  onSelectMode = viewModel::setThemeMode,
                  onFontSizeChange = viewModel::setFontSize,
                  onFontChoiceChange = viewModel::setFontChoice,
                  onHapticEnabledChange = viewModel::setHapticEnabled,
                  onHapticStrengthChange = viewModel::setHapticStrength,
                  onSoundEnabledChange = viewModel::setSoundEnabled,
                  onAutoAdvanceChange = viewModel::setAutoAdvance,
                  onShowNoteChange = viewModel::setShowNote,
                  onShowHijriDateChange = viewModel::setShowHijriDate,
                  onSelectPrayerCountry = viewModel::selectPrayerCountry,
                  onEnableGpsLocation = { requestGpsWithPermission(true) },
                  onSelectPrayerMethod = viewModel::setPrayerCalculationMethod,
                  onSelectPrayerMadhab = viewModel::setPrayerMadhab,
                  onAdjustIqamaInterval = viewModel::adjustIqamaInterval,
                  onRestoreDefaultIqamaIntervals = viewModel::restoreDefaultIqamaIntervals,
                  onResetTodayProgress = viewModel::resetTodayAdhkarProgress,
                  onResetLifetimeTasbeeh = viewModel::resetLifetimeTasbeeh,
                  onExportBackupJson = viewModel::exportBackupJson,
                  onImportBackupJson = viewModel::importBackupJson,
                  integrityWarning = integrityWarning,
                  initialScroll = viewModel.getListScroll(com.example.viewmodel.ListUiStateMemory.KEY_SETTINGS_MAIN),
                  onSaveScroll = { idx, off ->
                    viewModel.saveListScroll(com.example.viewmodel.ListUiStateMemory.KEY_SETTINGS_MAIN, idx, off)
                  },
                  offlineModeEnabled = audioUiState.offlineModeEnabled,
                  downloadedAudiosCount = downloadedAudios.size,
                  downloadedAudiosBytes = com.example.audio.QuranDownloadLogic.computeTotalDownloadedBytes(downloadedAudios),
                  onToggleOfflineMode = viewModel::setAudioOfflineModeEnabled,
                  onClearAllDownloadedAudio = viewModel::clearAllDownloadedSurahAudio,
                  downloadedAudios = downloadedAudios,
                  onDeleteAllDownloadsForReciter = viewModel::deleteAllDownloadsForReciter,
                  timingsReadyCountByReciter = timingsReadyCountByReciter,
                  timingsBackfillState = timingsBackfillState,
                  isAudioNetworkAvailable = remember(audioUiState.offlineModeEnabled, timingsBackfillState) {
                    viewModel.isAudioNetworkAvailable()
                  },
                  onStartTimingsBackfillNow = viewModel::startTimingsBackfillNow,
                  perAyahReadyByReciter = perAyahReadyByReciter,
                  perAyahDownloadState = perAyahDownloadState,
                  onEstimatePerAyahSize = viewModel::estimatePerAyahRedownloadSize,
                  onStartPerAyahRedownload = viewModel::startPerAyahRedownloadForReciter,
                  onCancelPerAyahRedownload = viewModel::cancelPerAyahRedownload,
                  onOpenSyncDiagnostics = { settingsSubScreen = SettingsSubScreen.SYNC_DIAGNOSTICS },
                  ambientBackgroundState = ambientBackgroundState,
                  onSelectAmbientBackground = viewModel::selectAmbientBackground,
                  onAddCustomAmbientBackground = viewModel::addCustomAmbientBackground,
                  onDeleteCustomAmbientBackground = viewModel::deleteCustomAmbientBackground,
                  onClearAmbientBackgroundError = viewModel::clearAmbientBackgroundError,
                  onLoadCustomAmbientBitmap = viewModel::loadCustomAmbientBitmap,
                  updateUiState = updateUiState,
                  onToggleAutoUpdateCheck = viewModel::setAutoUpdateCheckEnabled,
                  onToggleUpdateNotify = viewModel::setUpdateNotifyEnabled,
                  onCheckForUpdatesManually = viewModel::checkForUpdatesManually,
                  onOpenUpdateDialog = { showUpdateDialog = true },
                  modifier = modifier,
                )

                SettingsSubScreen.NOTIFICATIONS -> NotificationsScreen(
                  notificationSettings = notificationSettings,
                  locationSummary = prayerSettings.resolvedLocationTitle(),
                  hasNotificationPermission = hasNotifPermission,
                  canScheduleExactAlarms = canExactAlarms,
                  exactAlarmFeedback = exactAlarmFeedback,
                  isBatteryUnrestricted = isBatteryUnrestricted,
                  onToggleType = viewModel::toggleNotificationType,
                  onTogglePrayerNotification = viewModel::togglePrayerNotification,
                  onToggleExactAlarm = { enabled ->
                    viewModel.onExactAlarmSwitchChanged(
                      enabled = enabled,
                      canScheduleExactNow = AzkarNotificationManager.canScheduleExactAlarms(context),
                      onNeedSystemPermission = openExactAlarmSettings,
                    )
                  },
                  onSelectAdhanSound = viewModel::selectAdhanSound,
                  onSelectAdhanPlaybackMode = viewModel::selectAdhanPlaybackMode,
                  onSelectAdhanMuezzin = viewModel::selectAdhanMuezzin,
                  downloadedMuezzinIds = downloadedMuezzinIds,
                  downloadingMuezzinId = downloadingMuezzinId,
                  adhanDownloadMessage = adhanDownloadMessage,
                  isFullAdhanPlaying = isFullAdhanPlaying,
                  adhanPreviewState = adhanPreviewState,
                  onPreviewNotificationSound = viewModel::previewNotificationSound,
                  onPreviewMuezzin = viewModel::previewMuezzin,
                  onStopAdhanPreview = viewModel::stopAdhanPreview,
                  onClearAdhanPreviewError = viewModel::clearAdhanPreviewError,
                  onDownloadMuezzin = viewModel::downloadMuezzin,
                  onDeleteMuezzin = viewModel::deleteMuezzin,
                  onTestFullAdhan = viewModel::testFullAdhanPlayback,
                  onStopFullAdhan = viewModel::stopFullAdhanPlayback,
                  onSendTestNotification = viewModel::sendTestNotification,
                  onRequestNotificationPermission = requestNotificationPermissionOrOpenSettings,
                  onOpenBatteryGuide = { settingsSubScreen = SettingsSubScreen.BATTERY_GUIDE },
                  onBack = {
                    viewModel.clearExactAlarmFeedback()
                    viewModel.clearAdhanDownloadMessage()
                    viewModel.clearAdhanPreviewError()
                    settingsSubScreen = SettingsSubScreen.MAIN
                  },
                  initialScroll = viewModel.getListScroll(com.example.viewmodel.ListUiStateMemory.KEY_SETTINGS_NOTIFICATIONS),
                  onSaveScroll = { idx, off ->
                    viewModel.saveListScroll(com.example.viewmodel.ListUiStateMemory.KEY_SETTINGS_NOTIFICATIONS, idx, off)
                  },
                  scrollToAdhanCard = scrollNotificationsToAdhanCard,
                  onConsumedScrollToAdhanCard = { scrollNotificationsToAdhanCard = false },
                  modifier = modifier,
                )

                SettingsSubScreen.BATTERY_GUIDE -> BatteryGuideScreen(
                  isBatteryUnrestricted = isBatteryUnrestricted,
                  onBack = { settingsSubScreen = SettingsSubScreen.NOTIFICATIONS },
                  initialScroll = viewModel.getListScroll(com.example.viewmodel.ListUiStateMemory.KEY_SETTINGS_BATTERY_GUIDE),
                  onSaveScroll = { idx, off ->
                    viewModel.saveListScroll(com.example.viewmodel.ListUiStateMemory.KEY_SETTINGS_BATTERY_GUIDE, idx, off)
                  },
                  modifier = modifier,
                )

                SettingsSubScreen.SYNC_DIAGNOSTICS -> com.example.ui.screens.SyncDiagnosticsScreen(
                  downloadedAudios = downloadedAudios,
                  perAyahReadyByReciter = perAyahReadyByReciter,
                  activeSurahId = audioUiState.activeSurahId,
                  isRunning = isRunningSyncDiagnostic,
                  progressMessage = syncDiagnosticProgress,
                  report = syncReport,
                  onRunTest = viewModel::runSyncAccuracyDiagnostic,
                  onBack = { settingsSubScreen = SettingsSubScreen.MAIN },
                  simulatedUpdateActive = updateUiState.isSimulated,
                  updateSimulationFeedback = updateSimFeedback,
                  onSimulateUpdateAvailable = viewModel::simulateUpdateForTesting,
                  onClearSimulatedUpdate = viewModel::clearSimulatedUpdate,
                  modifier = modifier,
                )
              }
            }
          }
        }

        if (isAmbientModeOpen) {
          com.example.ui.screens.QuranAmbientModeScreen(
            audioState = audioUiState,
            activeAyahText = activeAmbientAyahText,
            surahContent = activeAmbientSurahContent,
            tafsirMap = activeAmbientTafsirMap,
            syncedPrefs = ambientSyncedPrefs,
            backgroundState = ambientBackgroundState,
            onPlayPauseToggle = {
              val first = surahSummaries.firstOrNull()
              viewModel.toggleAudioPlayPause(
                fallbackSurahId = first?.id,
                fallbackSurahNameAr = first?.nameAr.orEmpty(),
              )
            },
            onPlayPrevSurah = viewModel::playPreviousSurahAudio,
            onPlayNextSurah = viewModel::playNextSurahAudio,
            onSeekTo = viewModel::seekAudioPlayback,
            onSelectBackground = viewModel::selectAmbientBackground,
            onAddCustomBackground = viewModel::addCustomAmbientBackground,
            onDeleteCustomBackground = viewModel::deleteCustomAmbientBackground,
            onClearBackgroundError = viewModel::clearAmbientBackgroundError,
            loadCustomBitmap = viewModel::loadCustomAmbientBitmap,
            onLoadTafsirForSurah = viewModel::loadAmbientTafsirForSurah,
            onSetDisplayMode = viewModel::setSyncedAyahDisplayMode,
            onSetFontSizeSp = viewModel::setSyncedAyahFontSizeSp,
            onSetShowTafsir = viewModel::setSyncedAyahShowTafsir,
            onSetShowPageNumber = viewModel::setSyncedAyahShowPageNumber,
            onSetKeepScreenOn = viewModel::setSyncedAyahKeepScreenOn,
            onSetWordHighlight = viewModel::setSyncedAyahWordHighlight,
            onRefreshPositionOnResume = viewModel::refreshAudioPlaybackPositionNow,
            quranFontChoice = settings.dhikrFontChoice,
            onExit = viewModel::closeAmbientMode,
          )
        }
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    pendingLaunchIntent = intent
  }
}

@Composable
private fun AzkariMainShell(
  currentTab: AppTab,
  onSelectTab: (AppTab) -> Unit,
  snackbarHostState: SnackbarHostState,
  content: @Composable (Modifier) -> Unit,
) {
  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val useRail = maxWidth >= 600.dp
    if (useRail) {
      Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = {
          SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.navigationBarsPadding(),
          )
        },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
      ) { innerPadding ->
        Row(
          modifier = Modifier
            .fillMaxSize()
            .padding(innerPadding),
        ) {
          NavigationRail(
            containerColor = LocalAzkarColors.current.navBarSurface,
          ) {
            Spacer(modifier = Modifier.height(16.dp))
            NavDestinations.forEach { dest ->
              val selected = currentTab == dest.tab
              NavigationRailItem(
                selected = selected,
                onClick = { onSelectTab(dest.tab) },
                icon = {
                  Icon(
                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                    contentDescription = dest.label,
                  )
                },
                label = { Text(dest.label) },
                colors = NavigationRailItemDefaults.colors(
                  selectedIconColor = MaterialTheme.colorScheme.primary,
                  selectedTextColor = MaterialTheme.colorScheme.primary,
                  indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                  unselectedIconColor = LocalAzkarColors.current.mutedText,
                  unselectedTextColor = LocalAzkarColors.current.mutedText,
                ),
                modifier = Modifier.testTag("nav_${dest.tab.name.lowercase()}"),
              )
              Spacer(modifier = Modifier.height(8.dp))
            }
          }
          VerticalDivider(
            modifier = Modifier.fillMaxHeight(),
            color = LocalAzkarColors.current.cardBorder.copy(alpha = 0.65f),
          )
          content(
            Modifier
              .weight(1f)
              .fillMaxSize()
              .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
              .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.End)),
          )
        }
      }
    } else {
      Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
          Column {
            HorizontalDivider(
              color = LocalAzkarColors.current.cardBorder.copy(alpha = 0.7f),
            )
            NavigationBar(
              containerColor = LocalAzkarColors.current.navBarSurface,
              tonalElevation = 0.dp,
            ) {
              NavDestinations.forEach { dest ->
                val selected = currentTab == dest.tab
                NavigationBarItem(
                  selected = selected,
                  onClick = { onSelectTab(dest.tab) },
                  icon = {
                    Icon(
                      imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                      contentDescription = dest.label,
                    )
                  },
                  label = { Text(dest.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                  colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.primary,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                    unselectedIconColor = LocalAzkarColors.current.mutedText,
                    unselectedTextColor = LocalAzkarColors.current.mutedText,
                  ),
                  modifier = Modifier.testTag("nav_${dest.tab.name.lowercase()}"),
                )
              }
            }
          }
        },
      ) { innerPadding ->
        content(Modifier.fillMaxSize().padding(innerPadding))
      }
    }
  }
}
