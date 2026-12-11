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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.RadioButtonChecked
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.model.AppTab
import com.example.notifications.AzkarNotificationManager
import com.example.ui.screens.BatteryGuideScreen
import com.example.ui.screens.DhikrScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.MushafScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.PrayerTimesScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SurahReaderScreen
import com.example.ui.screens.TasbeehScreen
import com.example.ui.screens.WhatsNewDialog
import com.example.ui.theme.AzkariTheme
import com.example.util.LocationHelper
import com.example.viewmodel.AdhkarViewModel
import kotlinx.coroutines.launch

private enum class SettingsSubScreen {
  MAIN,
  NOTIFICATIONS,
  BATTERY_GUIDE,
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
    "المصحف",
    Icons.AutoMirrored.Rounded.MenuBook,
    Icons.AutoMirrored.Outlined.MenuBook,
  ),
  NavDestination(AppTab.PRAYER_TIMES, "المواقيت", Icons.Rounded.Schedule, Icons.Outlined.Schedule),
  NavDestination(
    AppTab.TASBEEH,
    "السبحة",
    Icons.Rounded.RadioButtonChecked,
    Icons.Outlined.RadioButtonChecked,
  ),
  NavDestination(AppTab.SETTINGS, "الإعدادات", Icons.Rounded.Settings, Icons.Outlined.Settings),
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
      val searchIndex by viewModel.searchIndex.collectAsStateWithLifecycle()
      val settings by viewModel.settings.collectAsStateWithLifecycle()
      val dailyProgress by viewModel.dailyProgress.collectAsStateWithLifecycle()
      val tasbeehState by viewModel.tasbeehState.collectAsStateWithLifecycle()
      val prayerSettings by viewModel.prayerSettings.collectAsStateWithLifecycle()
      val prayerSchedule by viewModel.prayerSchedule.collectAsStateWithLifecycle()
      val gpsStatus by viewModel.gpsStatus.collectAsStateWithLifecycle()
      val prayerSettingsLoaded by viewModel.prayerSettingsLoaded.collectAsStateWithLifecycle()
      val notificationSettings by viewModel.notificationSettings.collectAsStateWithLifecycle()
      val notificationSettingsLoaded by viewModel.notificationSettingsLoaded.collectAsStateWithLifecycle()
      val currentTab by viewModel.currentTab.collectAsStateWithLifecycle()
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
      val mushafReadingPosition by viewModel.mushafReadingPosition.collectAsStateWithLifecycle()
      val mushafBookmarks by viewModel.mushafBookmarks.collectAsStateWithLifecycle()
      val showWhatsNew by viewModel.showWhatsNew.collectAsStateWithLifecycle()

      val snackbarHostState = remember { SnackbarHostState() }
      val scope = rememberCoroutineScope()
      val context = LocalContext.current
      var lastBackPressAt by remember { mutableLongStateOf(0L) }
      var settingsSubScreen by rememberSaveable { mutableStateOf(SettingsSubScreen.MAIN) }

      var hasNotifPermission by remember {
        mutableStateOf(AzkarNotificationManager.hasNotificationPermission(context))
      }
      var canExactAlarms by remember {
        mutableStateOf(AzkarNotificationManager.canScheduleExactAlarms(context))
      }
      var isBatteryUnrestricted by remember {
        mutableStateOf(AzkarNotificationManager.isIgnoringBatteryOptimizations(context))
      }
      var notifOnboardingStep by rememberSaveable { mutableIntStateOf(0) }
      var notifPermRequestedOnce by rememberSaveable { mutableStateOf(false) }

      val openExactAlarmSettings: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
          val alarmIntent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
            data = Uri.fromParts("package", context.packageName, null)
          }
          try {
            startActivity(alarmIntent)
          } catch (_: Exception) {
            try {
              startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                  data = Uri.fromParts("package", context.packageName, null)
                },
              )
            } catch (_: Exception) {
            }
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

      val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
      ) { granted ->
        hasNotifPermission = granted || AzkarNotificationManager.hasNotificationPermission(context)
        notifPermRequestedOnce = true
        if (granted) {
          viewModel.rescheduleNotifications()
        }
        if (!notificationSettings.hasPromptedNotificationPermissions) {
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !AzkarNotificationManager.canScheduleExactAlarms(context)) {
            notifOnboardingStep = 2
          } else {
            notifOnboardingStep = 0
            viewModel.markNotificationPermissionsPrompted()
          }
        }
      }

      val requestNotificationPermissionOrOpenSettings: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          val canShowRationale = ActivityCompat.shouldShowRequestPermissionRationale(
            this@MainActivity,
            Manifest.permission.POST_NOTIFICATIONS,
          )
          if (notifPermRequestedOnce && !canShowRationale) {
            openAppNotificationSettings()
          } else {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
          }
        } else {
          openAppNotificationSettings()
        }
      }

      val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
      ) { permissions ->
        val granted = permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true ||
          permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true
        if (granted) {
          viewModel.refreshGpsLocation()
        } else {
          viewModel.onLocationPermissionDenied()
        }
      }

      val requestGpsWithPermission: (Boolean) -> Unit = { forceEnableGps ->
        if (LocationHelper.hasLocationPermission(context)) {
          if (forceEnableGps) {
            viewModel.enableGpsAndRefresh()
          } else {
            viewModel.refreshGpsLocation()
          }
        } else {
          viewModel.markLocationPermissionPrompted()
          locationPermissionLauncher.launch(
            arrayOf(
              Manifest.permission.ACCESS_COARSE_LOCATION,
              Manifest.permission.ACCESS_FINE_LOCATION,
            ),
          )
        }
      }

      LaunchedEffect(pendingLaunchIntent, categories) {
        val launchIntent = pendingLaunchIntent ?: return@LaunchedEffect
        val targetCatId = launchIntent.getStringExtra(AzkarNotificationManager.EXTRA_TARGET_CATEGORY_ID)
        val targetTab = launchIntent.getStringExtra(AzkarNotificationManager.EXTRA_TARGET_TAB)

        if (!targetCatId.isNullOrBlank()) {
          if (categories.isEmpty()) return@LaunchedEffect
          launchIntent.removeExtra(AzkarNotificationManager.EXTRA_TARGET_CATEGORY_ID)
          launchIntent.removeExtra(AzkarNotificationManager.EXTRA_TARGET_TAB)
          pendingLaunchIntent = null
          viewModel.selectTab(AppTab.HOME)
          viewModel.openCategory(targetCatId)
        } else if (!targetTab.isNullOrBlank()) {
          launchIntent.removeExtra(AzkarNotificationManager.EXTRA_TARGET_TAB)
          pendingLaunchIntent = null
          val destTab = when (targetTab) {
            "PRAYER_TIMES" -> AppTab.PRAYER_TIMES
            "TASBEEH" -> AppTab.TASBEEH
            "SETTINGS" -> AppTab.SETTINGS
            else -> AppTab.HOME
          }
          viewModel.selectTab(destTab)
        } else {
          pendingLaunchIntent = null
        }
      }

      LaunchedEffect(currentTab) {
        if (currentTab != AppTab.SETTINGS) {
          settingsSubScreen = SettingsSubScreen.MAIN
        }
      }

      LaunchedEffect(currentTab, activeCategoryId) {
        lastBackPressAt = 0L
      }

      LaunchedEffect(prayerSettingsLoaded, notificationSettingsLoaded) {
        if (prayerSettingsLoaded) {
          viewModel.refreshGpsIfEnabled()
        }
        if (prayerSettingsLoaded && notificationSettingsLoaded) {
          viewModel.rescheduleNotifications()
        }
      }

      // Auto-complete notification onboarding silently if OS version requires no runtime prompt
      LaunchedEffect(
        prayerSettingsLoaded,
        notificationSettingsLoaded,
        prayerSettings.hasPromptedLocationPermission,
        notificationSettings.hasPromptedNotificationPermissions,
        hasNotifPermission,
        canExactAlarms,
      ) {
        if (
          prayerSettingsLoaded &&
          notificationSettingsLoaded &&
          prayerSettings.hasPromptedLocationPermission &&
          !notificationSettings.hasPromptedNotificationPermissions
        ) {
          val needsPostNotif = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPermission
          val needsExactAlarm = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !canExactAlarms
          if (!needsPostNotif && !needsExactAlarm) {
            viewModel.markNotificationPermissionsPrompted()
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
        canExactAlarms = AzkarNotificationManager.canScheduleExactAlarms(context)
        isBatteryUnrestricted = AzkarNotificationManager.isIgnoringBatteryOptimizations(context)
        viewModel.refreshDateIfNeeded()
      }

      LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
        viewModel.flushPendingWrites()
      }

      AzkariTheme(settings = settings) {
        if (prayerSettingsLoaded && !prayerSettings.hasPromptedLocationPermission) {
          AlertDialog(
            onDismissRequest = { viewModel.onLocationPermissionDenied() },
            title = { Text("تحديد الموقع لمواقيت الصلاة") },
            text = {
              Text(
                "يحتاج التطبيق إلى إذن الموقع التقريبي لتحديد بلدك وأقرب مدينة وحساب مواقيت الصلاة تلقائياً بدون إنترنت. يمكنك أيضاً اختيار مدينتك يدوياً في أي وقت.",
              )
            },
            confirmButton = {
              Button(
                onClick = {
                  viewModel.markLocationPermissionPrompted()
                  locationPermissionLauncher.launch(
                    arrayOf(
                      Manifest.permission.ACCESS_COARSE_LOCATION,
                      Manifest.permission.ACCESS_FINE_LOCATION,
                    ),
                  )
                },
                modifier = Modifier.testTag("allow_location_dialog_button"),
              ) {
                Text("السماح بالموقع")
              }
            },
            dismissButton = {
              TextButton(
                onClick = { viewModel.onLocationPermissionDenied() },
                modifier = Modifier.testTag("skip_location_dialog_button"),
              ) {
                Text("اختيار المدينة يدوياً")
              }
            },
          )
        } else if (
          prayerSettingsLoaded &&
          notificationSettingsLoaded &&
          prayerSettings.hasPromptedLocationPermission &&
          !notificationSettings.hasPromptedNotificationPermissions
        ) {
          val needsPostNotif =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPermission
          val needsExactAlarm =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !canExactAlarms

          if (notifOnboardingStep == 0 && needsPostNotif) {
            AlertDialog(
              onDismissRequest = {
                if (needsExactAlarm) {
                  notifOnboardingStep = 2
                } else {
                  viewModel.markNotificationPermissionsPrompted()
                }
              },
              title = { Text("تنبيهات الصلاة والأذكار") },
              text = {
                Text(
                  "يرسل التطبيق إشعارات محلية تلقائية بدون إنترنت لتذكيرك بالصلوات قبل الأذان وعند الأذان وأذكار الصباح والمساء والنوم وصيام الأيام الفاضلة. هل تسمح بإرسال الإشعارات؟",
                )
              },
              confirmButton = {
                Button(
                  onClick = {
                    notifOnboardingStep = 1
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                  },
                  modifier = Modifier.testTag("allow_notifications_dialog_button"),
                ) {
                  Text("السماح بالإشعارات")
                }
              },
              dismissButton = {
                TextButton(
                  onClick = {
                    if (needsExactAlarm) {
                      notifOnboardingStep = 2
                    } else {
                      viewModel.markNotificationPermissionsPrompted()
                    }
                  },
                  modifier = Modifier.testTag("skip_notifications_dialog_button"),
                ) {
                  Text("لاحقاً")
                }
              },
            )
          } else if ((notifOnboardingStep == 2 || !needsPostNotif) && notifOnboardingStep != 1 && needsExactAlarm) {
            AlertDialog(
              onDismissRequest = {
                notifOnboardingStep = 0
                viewModel.markNotificationPermissionsPrompted()
                viewModel.rescheduleNotifications()
              },
              title = { Text("دقة مواعيد الأذان والمنبهات") },
              text = {
                Text(
                  "يتطلب نظام أندرويد السماح بإذن «المنبهات والتذكيرات» لكي تصل إشعارات الأذان والأذكار في وقتها الدقيق دون تأخير من النظام. يمكنك منحه الآن من الصفحة التالية.",
                )
              },
              confirmButton = {
                Button(
                  onClick = {
                    notifOnboardingStep = 0
                    viewModel.markNotificationPermissionsPrompted()
                    viewModel.rescheduleNotifications()
                    openExactAlarmSettings()
                  },
                  modifier = Modifier.testTag("allow_exact_alarm_dialog_button"),
                ) {
                  Text("فتح إعداد المنبهات")
                }
              },
              dismissButton = {
                TextButton(
                  onClick = {
                    notifOnboardingStep = 0
                    viewModel.markNotificationPermissionsPrompted()
                    viewModel.rescheduleNotifications()
                  },
                  modifier = Modifier.testTag("skip_exact_alarm_dialog_button"),
                ) {
                  Text("لاحقاً")
                }
              },
            )
          }
        }

        val needsPostNotifForWhatsNew =
          Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPermission
        val needsExactAlarmForWhatsNew =
          Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !canExactAlarms
        val isLocationOnboardingActive =
          prayerSettingsLoaded && !prayerSettings.hasPromptedLocationPermission
        val isNotifOnboardingActive =
          prayerSettingsLoaded &&
            notificationSettingsLoaded &&
            prayerSettings.hasPromptedLocationPermission &&
            !notificationSettings.hasPromptedNotificationPermissions &&
            ((notifOnboardingStep == 0 && needsPostNotifForWhatsNew) ||
              ((notifOnboardingStep == 2 || !needsPostNotifForWhatsNew) &&
                notifOnboardingStep != 1 &&
                needsExactAlarmForWhatsNew))

        if (showWhatsNew && !isLocationOnboardingActive && !isNotifOnboardingActive) {
          WhatsNewDialog(onDismiss = viewModel::dismissWhatsNew)
        }

        val activeCategory = activeCategoryId?.let { id ->
          categories.firstOrNull { it.id == id }
        }

        if (activeCategory != null) {
          DhikrScreen(
            category = activeCategory,
            currentIndex = currentDhikrIndex,
            showCompletedView = showCompleted,
            dailyProgress = dailyProgress,
            settings = settings,
            onTapCount = viewModel::tapCurrentDhikr,
            onPrevious = viewModel::previousDhikr,
            onNext = viewModel::nextDhikr,
            onJumpToDhikr = viewModel::jumpToDhikr,
            onResetDhikr = viewModel::resetCurrentDhikr,
            onRestartCategory = viewModel::restartCategoryFromBeginning,
            onBack = viewModel::closeCategory,
          )
        } else if (activeSurahContent != null || isSurahLoading) {
          SurahReaderScreen(
            surahContent = activeSurahContent,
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
            onOpenPage = viewModel::openPage,
            onBack = viewModel::closeSurah,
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
                searchIndex = searchIndex,
                dailyProgress = dailyProgress,
                tasbeehState = tasbeehState,
                settings = settings,
                onOpenCategory = viewModel::openCategory,
                onOpenDhikr = viewModel::openCategoryAtItem,
                onOpenTasbeeh = { viewModel.selectTab(AppTab.TASBEEH) },
                modifier = modifier,
              )

              AppTab.MUSHAF -> MushafScreen(
                surahs = surahSummaries,
                readingPosition = mushafReadingPosition,
                bookmarks = mushafBookmarks,
                onOpenSurah = viewModel::openSurah,
                onOpenPage = viewModel::openPage,
                onRemoveBookmark = viewModel::removeMushafBookmark,
                modifier = modifier,
              )

              AppTab.PRAYER_TIMES -> PrayerTimesScreen(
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
                modifier = modifier,
              )

              AppTab.TASBEEH -> TasbeehScreen(
                tasbeehState = tasbeehState,
                activeLabel = viewModel.getActiveTasbeehLabel(tasbeehState),
                settings = settings,
                onTap = viewModel::tapTasbeeh,
                onSelectPreset = viewModel::selectTasbeehPreset,
                onUpdateCustomText = viewModel::updateTasbeehCustomText,
                onSelectTarget = viewModel::selectTasbeehTarget,
                onResetSession = viewModel::resetTasbeehSession,
                modifier = modifier,
              )

              AppTab.SETTINGS -> when (settingsSubScreen) {
                SettingsSubScreen.MAIN -> SettingsScreen(
                  settings = settings,
                  prayerSettings = prayerSettings,
                  notificationSettings = notificationSettings,
                  hasNotificationPermission = hasNotifPermission,
                  canScheduleExactAlarms = canExactAlarms,
                  onOpenNotifications = { settingsSubScreen = SettingsSubScreen.NOTIFICATIONS },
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
                  onResetTodayProgress = viewModel::resetTodayAdhkarProgress,
                  onResetLifetimeTasbeeh = viewModel::resetLifetimeTasbeeh,
                  onExportBackupJson = viewModel::exportBackupJson,
                  onImportBackupJson = viewModel::importBackupJson,
                  modifier = modifier,
                )

                SettingsSubScreen.NOTIFICATIONS -> NotificationsScreen(
                  notificationSettings = notificationSettings,
                  locationSummary = prayerSettings.resolvedLocationTitle(),
                  hasNotificationPermission = hasNotifPermission,
                  canScheduleExactAlarms = canExactAlarms,
                  isBatteryUnrestricted = isBatteryUnrestricted,
                  onToggleType = viewModel::toggleNotificationType,
                  onSendTestNotification = viewModel::sendTestNotification,
                  onRequestNotificationPermission = requestNotificationPermissionOrOpenSettings,
                  onRequestExactAlarmPermission = openExactAlarmSettings,
                  onOpenBatteryGuide = { settingsSubScreen = SettingsSubScreen.BATTERY_GUIDE },
                  onBack = { settingsSubScreen = SettingsSubScreen.MAIN },
                  modifier = modifier,
                )

                SettingsSubScreen.BATTERY_GUIDE -> BatteryGuideScreen(
                  isBatteryUnrestricted = isBatteryUnrestricted,
                  onBack = { settingsSubScreen = SettingsSubScreen.NOTIFICATIONS },
                  modifier = modifier,
                )
              }
            }
          }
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
            containerColor = MaterialTheme.colorScheme.surface,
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
                modifier = Modifier.testTag("nav_${dest.tab.name.lowercase()}"),
              )
              Spacer(modifier = Modifier.height(8.dp))
            }
          }
          VerticalDivider(
            modifier = Modifier.fillMaxHeight(),
            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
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
          NavigationBar(
            containerColor = MaterialTheme.colorScheme.surface,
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
                modifier = Modifier.testTag("nav_${dest.tab.name.lowercase()}"),
              )
            }
          }
        },
      ) { innerPadding ->
        content(Modifier.fillMaxSize().padding(innerPadding))
      }
    }
  }
}
