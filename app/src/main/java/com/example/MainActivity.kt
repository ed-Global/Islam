package com.example

import android.Manifest
import android.os.Bundle
import android.os.SystemClock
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
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.RadioButtonChecked
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.ui.text.style.TextOverflow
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.model.AppTab
import com.example.ui.screens.DhikrScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.PrayerTimesScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TasbeehScreen
import com.example.ui.theme.AzkariTheme
import com.example.util.LocationHelper
import com.example.viewmodel.AdhkarViewModel

private data class NavDestination(
  val tab: AppTab,
  val label: String,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
)

private val NavDestinations = listOf(
  NavDestination(AppTab.HOME, "الرئيسية", Icons.Rounded.Home, Icons.Outlined.Home),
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
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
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
      val currentTab by viewModel.currentTab.collectAsStateWithLifecycle()
      val activeCategoryId by viewModel.activeCategoryId.collectAsStateWithLifecycle()
      val currentDhikrIndex by viewModel.currentDhikrIndex.collectAsStateWithLifecycle()
      val showCompleted by viewModel.showCategoryCompleted.collectAsStateWithLifecycle()
      val snackbarHostState = remember { SnackbarHostState() }
      val scope = rememberCoroutineScope()
      val context = LocalContext.current
      var lastBackPressAt by remember { mutableLongStateOf(0L) }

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

      LaunchedEffect(currentTab, activeCategoryId) {
        lastBackPressAt = 0L
      }

      LaunchedEffect(prayerSettingsLoaded) {
        if (prayerSettingsLoaded) {
          viewModel.refreshGpsIfEnabled()
        }
      }

      LifecycleEventEffect(Lifecycle.Event.ON_START) {
        if (prayerSettingsLoaded) {
          viewModel.refreshGpsIfEnabled()
        }
      }

      LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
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

              AppTab.SETTINGS -> SettingsScreen(
                settings = settings,
                prayerSettings = prayerSettings,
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
            }
          }
        }
      }
    }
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
