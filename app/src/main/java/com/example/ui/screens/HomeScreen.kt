package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.Stars
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.model.AdhkarCategory
import com.example.model.AfterPrayerCycleProgress
import com.example.model.AppSettings
import com.example.model.DailyAdhkarProgress
import com.example.model.DailyTasksLogic
import com.example.model.DailyTasksPersistedState
import com.example.model.DailyTasksStreakState
import com.example.model.KhatmahPersistedState
import com.example.model.KhatmahStatus
import com.example.model.MushafReadingPosition
import com.example.model.NextPrayerCountdown
import com.example.model.PrayerId
import com.example.model.PrayerSchedule
import com.example.model.PrayerSettings
import com.example.model.PrayerTimeEntry
import com.example.model.TahfeezPersistedState
import com.example.model.TasbeehState
import com.example.model.toArabicIndicDigits
import com.example.ui.components.ArabesqueHeaderBackground
import com.example.ui.components.DailyTasksCompactIconButton
import com.example.ui.components.DailyTasksModalSheet
import com.example.ui.components.SecurityIntegrityBanner
import com.example.ui.components.categoryIcon
import com.example.ui.theme.AzkarDimens
import com.example.ui.theme.LocalAzkarColors
import com.example.util.AFTER_PRAYER_CATEGORY_ID
import com.example.util.AdhanCalculator
import com.example.util.AfterPrayerCycle
import com.example.util.AfterPrayerCycleHelper
import com.example.util.ArabicDateFormatter
import com.example.util.KhatmahPlanner
import java.util.Calendar
import kotlinx.coroutines.delay

object HomeQuickAccessSurahs {
  const val SURAH_AL_BAQARAH_ID = 2
  const val SURAH_AL_KAHF_ID = 18
  const val SURAH_AL_MULK_ID = 67
}

fun greetingForHour(hourOfDay: Int): Pair<String, Boolean> {
  val isMorning = hourOfDay in 0..11
  return (if (isMorning) "صباح الخير" else "مساء الخير") to isMorning
}

@Composable
fun HomeScreen(
  categories: List<AdhkarCategory>,
  dailyProgress: DailyAdhkarProgress,
  afterPrayerProgress: AfterPrayerCycleProgress,
  afterPrayerCycle: AfterPrayerCycle,
  prayerSchedule: PrayerSchedule,
  prayerSettings: PrayerSettings,
  tasbeehState: TasbeehState,
  tahfeezState: TahfeezPersistedState,
  mushafReadingPosition: MushafReadingPosition?,
  settings: AppSettings,
  onOpenCategory: (String) -> Unit,
  onOpenAllAdhkar: () -> Unit,
  onOpenPrayerTimes: () -> Unit,
  onOpenTasbeeh: () -> Unit,
  onOpenTahfeez: () -> Unit,
  onOpenSurah: (Int, Int?) -> Unit,
  onResumeReading: () -> Unit,
  onCheckDateRollover: () -> Unit,
  integrityWarning: String? = null,
  initialScroll: com.example.viewmodel.ListScrollPosition = com.example.viewmodel.ListScrollPosition(),
  onSaveScroll: (Int, Int) -> Unit = { _, _ -> },
  dailyTasksState: DailyTasksPersistedState = DailyTasksPersistedState(),
  dailyTasksStreakState: DailyTasksStreakState = DailyTasksStreakState(),
  khatmahState: KhatmahPersistedState = KhatmahPersistedState(),
  pageToSurahNameMap: Map<Int, String> = emptyMap(),
  onToggleDailyTask: (dayKey: String, taskId: String, checked: Boolean) -> Unit = { _, _, _ -> },
  onToggleDailyOptionalTask: (taskId: String, enabled: Boolean) -> Unit = { _, _ -> },
  onChangeDailyWirdPages: (Int) -> Unit = {},
  onSetDailyTaskStreakDayCompleted: (dayKey: String, completed: Boolean) -> Unit = { _, _ -> },
  onOpenKhatmah: (startWizard: Boolean) -> Unit = {},
  onOpenMushafPage: (Int) -> Unit = {},
  onSetKhatmahReachedPage: (Int) -> Unit = {},
  onShowDailyTasksSavedMessage: () -> Unit = {},
  availableUpdate: com.example.update.ReleaseInfo? = null,
  onOpenUpdateDetails: () -> Unit = {},
  onSnoozeUpdateBanner: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  var resumeTick by remember { mutableIntStateOf(0) }
  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
    resumeTick++
  }

  var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
  var showTasksSheet by rememberSaveable { mutableStateOf(false) }

  val resolvedTimeZone = remember(
    prayerSettings.useGpsLocation,
    prayerSettings.hasGpsCoordinates,
    prayerSettings.gpsLatitude,
    prayerSettings.gpsLongitude,
    prayerSettings.selectedCountry,
  ) { prayerSettings.resolvedTimeZone() }

  val nextMidnightMillis = remember(prayerSchedule.dateKey, resolvedTimeZone) {
    Calendar.getInstance(resolvedTimeZone).apply {
      add(Calendar.DAY_OF_MONTH, 1)
      set(Calendar.HOUR_OF_DAY, 0)
      set(Calendar.MINUTE, 0)
      set(Calendar.SECOND, 0)
      set(Calendar.MILLISECOND, 0)
    }.timeInMillis
  }

  LaunchedEffect(prayerSchedule.dateKey, resolvedTimeZone) {
    while (true) {
      val current = System.currentTimeMillis()
      nowMillis = current
      if (current >= nextMidnightMillis) {
        onCheckDateRollover()
      }
      val millisToNextSecond = 1000L - (current % 1000L)
      delay(millisToNextSecond.coerceIn(100L, 1000L))
    }
  }

  val countdown = remember(prayerSchedule, nowMillis / 1000L) {
    AdhanCalculator.computeNextPrayer(prayerSchedule, nowMillis)
  }
  val isFriday = remember(prayerSchedule.dateKey, resolvedTimeZone) {
    AfterPrayerCycleHelper.isFridayDateKey(prayerSchedule.dateKey, resolvedTimeZone)
  }
  val (greetingText, isMorningGreeting) = remember(nowMillis / 60_000L, resolvedTimeZone) {
    val cal = Calendar.getInstance(resolvedTimeZone).apply { timeInMillis = nowMillis }
    greetingForHour(cal.get(Calendar.HOUR_OF_DAY))
  }

  val gregorianDate = remember(dailyProgress.date, resumeTick) { ArabicDateFormatter.formatGregorianArabic() }
  val hijriDate = remember(dailyProgress.date, resumeTick) { ArabicDateFormatter.formatHijriArabic() }
  val recommendedId = remember(dailyProgress.date, resumeTick) { ArabicDateFormatter.smartRecommendedCategoryId() }
  val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

  val totalDailyAdhkar = remember(categories) { categories.sumOf { it.items.size } }
  val dailyOverviewCategories = remember(categories) {
    val coreIds = listOf("morning", "evening", "after_prayer", "sleep")
    val byId = categories.associateBy { it.id }
    coreIds.mapNotNull { byId[it] }
  }
  val completedByCategory = remember(categories, dailyProgress, afterPrayerProgress, afterPrayerCycle) {
    categories.associate { cat ->
      cat.id to AfterPrayerCycleHelper.completedCountForCategory(
        categoryId = cat.id,
        items = cat.items,
        dailyProgress = dailyProgress,
        afterPrayerProgress = afterPrayerProgress,
        afterPrayerCycle = afterPrayerCycle,
      )
    }
  }
  val completedDailyAdhkar = remember(completedByCategory) {
    completedByCategory.values.sum()
  }

  val listState = rememberLazyListState(
    initialFirstVisibleItemIndex = initialScroll.firstVisibleItemIndex,
    initialFirstVisibleItemScrollOffset = initialScroll.firstVisibleItemScrollOffset,
  )
  LaunchedEffect(listState, categories.isNotEmpty()) {
    if (categories.isEmpty()) return@LaunchedEffect
    androidx.compose.runtime.snapshotFlow {
      listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
    }
      .collect { (index, offset) -> onSaveScroll(index, offset) }
  }

  BoxWithConstraints(
    modifier = modifier.fillMaxSize(),
    contentAlignment = Alignment.TopCenter,
  ) {
    val isTabletGrid = maxWidth >= 680.dp
    val contentMaxWidth = if (maxWidth >= 900.dp) 1040.dp else 720.dp

    LazyColumn(
      state = listState,
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = contentMaxWidth),
      contentPadding = PaddingValues(bottom = 28.dp),
    ) {
      item(key = "home_header", contentType = "header") {
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .clip(
              RoundedCornerShape(
                bottomStart = AzkarDimens.HeaderBottomCorner,
                bottomEnd = AzkarDimens.HeaderBottomCorner,
              ),
            ),
        ) {
          ArabesqueHeaderBackground(modifier = Modifier.matchParentSize())

          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(
                top = statusBarTop + 18.dp,
                bottom = 20.dp,
                start = 20.dp,
                end = 20.dp,
              ),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.Top,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  Icon(
                    imageVector = if (isMorningGreeting) Icons.Rounded.WbSunny else Icons.Rounded.NightsStay,
                    contentDescription = null,
                    tint = LocalAzkarColors.current.gold,
                    modifier = Modifier.size(18.dp),
                  )
                  Text(
                    text = greetingText,
                    style = MaterialTheme.typography.titleMedium,
                    color = LocalAzkarColors.current.gold,
                    fontWeight = FontWeight.Bold,
                  )
                }

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                  text = "أذكاري",
                  style = MaterialTheme.typography.headlineLarge,
                  color = Color.White,
                )

                Spacer(modifier = Modifier.height(6.dp))

                Surface(
                  onClick = onOpenPrayerTimes,
                  shape = RoundedCornerShape(12.dp),
                  color = Color.White.copy(alpha = 0.14f),
                  modifier = Modifier.testTag("home_location_chip"),
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                  ) {
                    Icon(
                      imageVector = if (prayerSettings.isUsingSavedGps()) {
                        Icons.Rounded.GpsFixed
                      } else {
                        Icons.Rounded.LocationOn
                      },
                      contentDescription = "الموقع الحالي",
                      tint = LocalAzkarColors.current.gold,
                      modifier = Modifier.size(15.dp),
                    )
                    Text(
                      text = prayerSettings.resolvedLocationTitle(),
                      style = MaterialTheme.typography.labelMedium,
                      color = Color.White,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }
              }

              Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Text(
                  text = gregorianDate,
                  style = MaterialTheme.typography.bodySmall,
                  color = Color.White.copy(alpha = 0.9f),
                  textAlign = TextAlign.End,
                )
                if (settings.showHijriDate && hijriDate.isNotBlank()) {
                  Text(
                    text = hijriDate,
                    style = MaterialTheme.typography.labelMedium,
                    color = LocalAzkarColors.current.gold,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.End,
                  )
                }
                if (totalDailyAdhkar > 0) {
                  Spacer(modifier = Modifier.height(2.dp))
                  Surface(
                    onClick = onOpenAllAdhkar,
                    shape = RoundedCornerShape(10.dp),
                    color = Color.White.copy(alpha = 0.14f),
                  ) {
                    Text(
                      text = "إنجاز اليوم: $completedDailyAdhkar / $totalDailyAdhkar",
                      style = MaterialTheme.typography.labelSmall,
                      color = Color.White,
                      modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                    )
                  }
                }
              }
            }
          }
        }
      }

      if (availableUpdate != null) {
        item(key = "home_update_banner", contentType = "update_banner") {
          Spacer(modifier = Modifier.height(12.dp))
          com.example.ui.components.UpdateAvailableBanner(
            release = availableUpdate,
            onOpenDetails = onOpenUpdateDetails,
            onDismissLater = onSnoozeUpdateBanner,
            modifier = Modifier.padding(horizontal = AzkarDimens.ScreenHorizontal),
          )
        }
      }

      if (!integrityWarning.isNullOrBlank()) {
        item(key = "home_integrity_banner", contentType = "integrity_banner") {
          Spacer(modifier = Modifier.height(12.dp))
          SecurityIntegrityBanner(
            warningMessage = integrityWarning,
            modifier = Modifier.padding(horizontal = AzkarDimens.ScreenHorizontal),
          )
        }
      }

      item(key = "home_next_prayer_card", contentType = "next_prayer") {
        Spacer(modifier = Modifier.height(16.dp))
        HomeNextPrayerHeroCard(
          countdown = countdown,
          isFriday = isFriday,
          onClick = onOpenPrayerTimes,
          modifier = Modifier.padding(horizontal = AzkarDimens.ScreenHorizontal),
        )
      }

      item(key = "home_prayer_strip", contentType = "prayer_strip") {
        Spacer(modifier = Modifier.height(18.dp))
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "أوقات الصلاة",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
          )
          Surface(
            onClick = onOpenPrayerTimes,
            shape = RoundedCornerShape(12.dp),
            color = LocalAzkarColors.current.softPrimaryContainer,
            modifier = Modifier.testTag("home_all_prayers_button"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
              Text(
                text = "التفاصيل",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
              )
              Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                contentDescription = "عرض كل مواعيد الصلاة",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp),
              )
            }
          }
        }

        Spacer(modifier = Modifier.height(10.dp))

        LazyRow(
          contentPadding = PaddingValues(horizontal = AzkarDimens.ScreenHorizontal),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          items(
            items = prayerSchedule.entries,
            key = { it.prayerId.id },
          ) { entry ->
            val isNext = !countdown.isTomorrow && countdown.nextPrayerId == entry.prayerId
            val isIqamaNow = countdown.isIqamaCountdown && countdown.nextPrayerId == entry.prayerId
            HomePrayerStripTile(
              entry = entry,
              isFriday = isFriday,
              isNext = isNext,
              isIqamaActive = isIqamaNow,
              onClick = onOpenPrayerTimes,
            )
          }
        }
      }

      item(key = "home_quick_access", contentType = "quick_access") {
        val completedCategoryIds = remember(categories, completedByCategory) {
          categories.filter { cat ->
            cat.items.isNotEmpty() && (completedByCategory[cat.id] ?: 0) >= cat.items.size
          }.mapTo(mutableSetOf()) { it.id }
        }
        val todayFajrMillis = remember(prayerSchedule) {
          prayerSchedule.entries.firstOrNull { it.prayerId == PrayerId.FAJR }?.timeMillis ?: 0L
        }
        val activeFajrDayKey = remember(nowMillis / 60_000L, todayFajrMillis, resolvedTimeZone) {
          DailyTasksLogic.resolveFajrDayKey(
            nowMillis = nowMillis,
            todayFajrMillis = todayFajrMillis,
            timeZone = resolvedTimeZone,
          )
        }
        val khatmahTodaySummary = remember(khatmahState, activeFajrDayKey) {
          KhatmahPlanner.computeTodaySummary(khatmahState, activeFajrDayKey)
        }
        val khatmahRangeLabel = remember(khatmahTodaySummary, pageToSurahNameMap) {
          if (khatmahTodaySummary.isActive) {
            KhatmahPlanner.formatWirdRangeAr(
              startPage = khatmahTodaySummary.rangeStartPage,
              endPage = khatmahTodaySummary.rangeEndPage,
              pageToSurahName = { p -> pageToSurahNameMap[p].orEmpty() },
            )
          } else {
            null
          }
        }
        val dailyTasksSummary = remember(
          dailyTasksState,
          prayerSchedule,
          nowMillis / 60_000L,
          completedCategoryIds,
          resolvedTimeZone,
          khatmahTodaySummary,
          khatmahRangeLabel,
        ) {
          DailyTasksLogic.buildSummary(
            persisted = dailyTasksState,
            prayerSchedule = prayerSchedule,
            nowMillis = nowMillis,
            completedAdhkarCategoryIds = completedCategoryIds,
            timeZone = resolvedTimeZone,
            useKhatmahSource = true,
            khatmahSummary = khatmahTodaySummary,
            khatmahRangeLabelAr = khatmahRangeLabel,
          )
        }

        val isTodayMarkedInStreak = dailyTasksSummary.dayKey in dailyTasksStreakState.completedDayKeys
        LaunchedEffect(dailyTasksSummary.dayKey, dailyTasksSummary.isAllCompleted) {
          if (dailyTasksSummary.totalCount > 0 && dailyTasksSummary.isAllCompleted != isTodayMarkedInStreak) {
            onSetDailyTaskStreakDayCompleted(dailyTasksSummary.dayKey, dailyTasksSummary.isAllCompleted)
          }
        }

        val streakCount = remember(dailyTasksStreakState.completedDayKeys, dailyTasksSummary.dayKey, resolvedTimeZone) {
          DailyTasksLogic.computeStreakCount(
            completedDayKeys = dailyTasksStreakState.completedDayKeys,
            activeDayKey = dailyTasksSummary.dayKey,
            timeZone = resolvedTimeZone,
          )
        }
        val streakDays = remember(dailyTasksStreakState.completedDayKeys, dailyTasksSummary.dayKey, resolvedTimeZone) {
          DailyTasksLogic.buildLast7DaysStrip(
            completedDayKeys = dailyTasksStreakState.completedDayKeys,
            activeDayKey = dailyTasksSummary.dayKey,
            timeZone = resolvedTimeZone,
          )
        }

        Spacer(modifier = Modifier.height(20.dp))
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "وصول سريع",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
          )
          DailyTasksCompactIconButton(
            summary = dailyTasksSummary,
            onClick = { showTasksSheet = true },
          )
        }
        Spacer(modifier = Modifier.height(10.dp))

        if (showTasksSheet) {
          DailyTasksModalSheet(
            summary = dailyTasksSummary,
            dateDisplayLabelAr = gregorianDate,
            streakCount = streakCount,
            streakDays = streakDays,
            khatmahStartPage = khatmahState.startPage,
            onToggleTask = { taskId, checked ->
              onToggleDailyTask(dailyTasksSummary.dayKey, taskId, checked)
            },
            onOpenAdhkarCategory = onOpenCategory,
            onOpenWirdPage = onOpenMushafPage,
            onToggleOptionalTask = onToggleDailyOptionalTask,
            onOpenKhatmahWizard = { onOpenKhatmah(true) },
            onOpenKhatmahScreen = { onOpenKhatmah(false) },
            onSetKhatmahReachedPage = onSetKhatmahReachedPage,
            onDoneClick = {
              showTasksSheet = false
              onShowDailyTasksSavedMessage()
            },
            onDismiss = { showTasksSheet = false },
          )
        }

        val resumeSubtitle = mushafReadingPosition?.let { pos ->
          pos.surahNameAr
        } ?: "الفاتحة"
        val tahfeezSubtitle = if (tahfeezState.hasSavedPlan) {
          val doneCount = tahfeezState.completedDayIndices.size
          if (doneCount > 0) "أُنجز ${toArabicIndicDigits(doneCount)} يوم" else "خطة نشطة"
        } else {
          "جدول الحفظ"
        }

        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AzkarDimens.ScreenHorizontal),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            QuickAccessTile(
              title = "السبحة",
              subtitle = "اليوم: ${tasbeehState.todayTotal}",
              icon = Icons.Rounded.RadioButtonChecked,
              accentColor = LocalAzkarColors.current.gold,
              onClick = onOpenTasbeeh,
              modifier = Modifier
                .weight(1f)
                .testTag("quick_access_tasbeeh"),
            )
            QuickAccessTile(
              title = "تحفيظ القرآن",
              subtitle = tahfeezSubtitle,
              icon = Icons.Rounded.BookmarkAdded,
              accentColor = MaterialTheme.colorScheme.primary,
              onClick = onOpenTahfeez,
              modifier = Modifier
                .weight(1f)
                .testTag("quick_access_tahfeez"),
            )
            QuickAccessTile(
              title = "سورة الكهف",
              subtitle = "١١٠ آية",
              icon = Icons.AutoMirrored.Rounded.MenuBook,
              accentColor = LocalAzkarColors.current.gold,
              onClick = { onOpenSurah(HomeQuickAccessSurahs.SURAH_AL_KAHF_ID, null) },
              modifier = Modifier
                .weight(1f)
                .testTag("quick_access_kahf"),
            )
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            QuickAccessTile(
              title = "سورة الملك",
              subtitle = "٣٠ آية",
              icon = Icons.Rounded.Stars,
              accentColor = LocalAzkarColors.current.gold,
              onClick = { onOpenSurah(HomeQuickAccessSurahs.SURAH_AL_MULK_ID, null) },
              modifier = Modifier
                .weight(1f)
                .testTag("quick_access_mulk"),
            )
            QuickAccessTile(
              title = "سورة البقرة",
              subtitle = "٢٨٦ آية",
              icon = Icons.Rounded.AutoStories,
              accentColor = MaterialTheme.colorScheme.primary,
              onClick = { onOpenSurah(HomeQuickAccessSurahs.SURAH_AL_BAQARAH_ID, null) },
              modifier = Modifier
                .weight(1f)
                .testTag("quick_access_baqarah"),
            )
            QuickAccessTile(
              title = "متابعة القراءة",
              subtitle = resumeSubtitle,
              icon = Icons.Rounded.BookmarkAdded,
              accentColor = MaterialTheme.colorScheme.primary,
              onClick = onResumeReading,
              modifier = Modifier
                .weight(1f)
                .testTag("quick_access_resume"),
            )
          }

          Surface(
            onClick = { onOpenKhatmah(false) },
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, LocalAzkarColors.current.cardBorder),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("quick_access_khatmah"),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Icon(
                  imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(22.dp),
                )
                Column {
                  Text(
                    text = "ختمتي",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                  Text(
                    text = when (khatmahState.status) {
                      KhatmahStatus.ACTIVE -> "مقروء ${toArabicIndicDigits(khatmahState.pagesCompleted)} من ${toArabicIndicDigits(khatmahState.totalPagesToRead)} صفحة"
                      KhatmahStatus.PAUSED -> "متوقفة مؤقتًا • اضغط للاستئناف"
                      KhatmahStatus.COMPLETED -> "ختمتَ القرآن، تقبل الله منك"
                      KhatmahStatus.NONE -> "ابدأ ختمة بمدة محددة أو مفتوحة"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalAzkarColors.current.mutedText,
                  )
                }
              }
              if (khatmahState.status == KhatmahStatus.ACTIVE) {
                Text(
                  text = "${toArabicIndicDigits(khatmahState.progressPercent)}٪",
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = FontWeight.Bold,
                  color = MaterialTheme.colorScheme.primary,
                )
              } else {
                Icon(
                  imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                  contentDescription = "فتح ختمتي",
                  tint = MaterialTheme.colorScheme.primary,
                )
              }
            }
          }
        }
      }

      if (dailyOverviewCategories.isNotEmpty()) {
        item(key = "home_daily_adhkar_title", contentType = "section_title") {
          Spacer(modifier = Modifier.height(20.dp))
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "أذكار اليوم",
              style = MaterialTheme.typography.titleLarge,
              color = MaterialTheme.colorScheme.onBackground,
            )
            Surface(
              onClick = onOpenAllAdhkar,
              shape = RoundedCornerShape(12.dp),
              color = LocalAzkarColors.current.softPrimaryContainer,
              modifier = Modifier.testTag("home_all_adhkar_button"),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
              ) {
                Text(
                  text = "كل الأذكار",
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.primary,
                )
                Icon(
                  imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                  contentDescription = "عرض كل الأذكار",
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(16.dp),
                )
              }
            }
          }
          Spacer(modifier = Modifier.height(8.dp))
        }

        if (isTabletGrid) {
          val chunked = dailyOverviewCategories.chunked(2)
          items(
            items = chunked,
            key = { row -> "home_daily_row_${row.first().id}" },
            contentType = { "category_row" },
          ) { row ->
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AzkarDimens.ScreenHorizontal, vertical = 5.dp),
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              row.forEach { category ->
                val subtitleOverride = if (category.id == AFTER_PRAYER_CATEGORY_ID) {
                  "دورة صلاة ${afterPrayerCycle.displayPrayerNameAr}"
                } else {
                  category.subtitle
                }
                DailyCategoryProgressCard(
                  category = category,
                  subtitleOverride = subtitleOverride,
                  completedCount = completedByCategory[category.id] ?: 0,
                  totalCount = category.items.size,
                  isRecommended = category.id == recommendedId,
                  onClick = { onOpenCategory(category.id) },
                  modifier = Modifier.weight(1f),
                )
              }
              if (row.size == 1) {
                Spacer(modifier = Modifier.weight(1f))
              }
            }
          }
        } else {
          items(
            items = dailyOverviewCategories,
            key = { "home_daily_${it.id}" },
            contentType = { "category_item" },
          ) { category ->
            val subtitleOverride = if (category.id == AFTER_PRAYER_CATEGORY_ID) {
              "دورة صلاة ${afterPrayerCycle.displayPrayerNameAr}"
            } else {
              category.subtitle
            }
            DailyCategoryProgressCard(
              category = category,
              subtitleOverride = subtitleOverride,
              completedCount = completedByCategory[category.id] ?: 0,
              totalCount = category.items.size,
              isRecommended = category.id == recommendedId,
              onClick = { onOpenCategory(category.id) },
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AzkarDimens.ScreenHorizontal, vertical = 5.dp),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun HomeNextPrayerHeroCard(
  countdown: NextPrayerCountdown,
  isFriday: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val primary = MaterialTheme.colorScheme.primary
  val gold = LocalAzkarColors.current.gold
  val prayerDisplayName = if (countdown.nextPrayerId == PrayerId.DHUHR && isFriday && !countdown.isTomorrow) {
    "الجمعة"
  } else {
    countdown.nextPrayerId.labelAr
  }

  Card(
    onClick = onClick,
    shape = MaterialTheme.shapes.large,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(AzkarDimens.BorderWidth, LocalAzkarColors.current.cardBorder),
    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    modifier = modifier
      .fillMaxWidth()
      .testTag("home_next_prayer_card"),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 18.dp, vertical = 16.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = when {
            countdown.isIqamaCountdown -> "موعد الإقامة"
            countdown.nextPrayerId == PrayerId.SUNRISE -> "الشروق القادم"
            countdown.isTomorrow -> "الصلاة القادمة (غداً)"
            else -> "الصلاة القادمة"
          },
          style = MaterialTheme.typography.labelMedium,
          color = LocalAzkarColors.current.mutedText,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = homePrayerIcon(countdown.nextPrayerId),
            contentDescription = null,
            tint = gold,
            modifier = Modifier.size(22.dp),
          )
          Text(
            text = prayerDisplayName,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Bold,
          )
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = if (countdown.isIqamaCountdown) {
            "الإقامة ${countdown.nextPrayerTimeFormatted}"
          } else {
            countdown.nextPrayerTimeFormatted
          },
          style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
          color = primary,
          fontWeight = FontWeight.SemiBold,
        )
      }

      Spacer(modifier = Modifier.width(12.dp))

      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
          text = if (countdown.isIqamaCountdown) {
            "الإقامة بعد ${AdhanCalculator.formatIqamaCountdown(countdown.remainingMillis)}"
          } else {
            AdhanCalculator.formatCountdown(countdown.remainingMillis)
          },
          style = TextStyle(
            fontSize = if (countdown.isIqamaCountdown) 17.sp else 26.sp,
            fontWeight = FontWeight.Bold,
            fontFeatureSettings = "tnum",
          ),
          color = gold,
          maxLines = 1,
          modifier = Modifier.testTag("home_prayer_countdown"),
        )
        Text(
          text = if (countdown.isIqamaCountdown) "متبقي للإقامة" else "المتبقي",
          style = MaterialTheme.typography.labelSmall,
          color = LocalAzkarColors.current.mutedText,
        )
      }
    }
  }
}

@Composable
private fun HomePrayerStripTile(
  entry: PrayerTimeEntry,
  isFriday: Boolean,
  isNext: Boolean,
  isIqamaActive: Boolean,
  onClick: () -> Unit,
) {
  val primary = MaterialTheme.colorScheme.primary
  val gold = LocalAzkarColors.current.gold
  val label = if (entry.prayerId == PrayerId.DHUHR && isFriday) "الجمعة" else entry.prayerId.labelAr

  Card(
    onClick = onClick,
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(
      containerColor = if (isNext) {
        LocalAzkarColors.current.softPrimaryContainer
      } else {
        MaterialTheme.colorScheme.surface
      },
    ),
    border = BorderStroke(
      width = if (isNext) 1.5.dp else AzkarDimens.BorderWidth,
      color = when {
        isIqamaActive -> gold
        isNext -> primary.copy(alpha = 0.7f)
        else -> LocalAzkarColors.current.cardBorder
      },
    ),
    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    modifier = Modifier
      .width(86.dp)
      .testTag("home_prayer_strip_${entry.prayerId.id}"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 8.dp, vertical = 10.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Icon(
        imageVector = homePrayerIcon(entry.prayerId),
        contentDescription = label,
        tint = if (isNext || isIqamaActive) gold else LocalAzkarColors.current.mutedText,
        modifier = Modifier.size(18.dp),
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        color = if (isNext) MaterialTheme.colorScheme.onSurface else LocalAzkarColors.current.mutedText,
        fontWeight = if (isNext) FontWeight.Bold else FontWeight.Medium,
        maxLines = 1,
      )
      Text(
        text = entry.formattedTime,
        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
        color = if (isNext) primary else MaterialTheme.colorScheme.onSurface,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
      )
    }
  }
}

@Composable
private fun QuickAccessTile(
  title: String,
  subtitle: String,
  icon: ImageVector,
  accentColor: Color,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Card(
    onClick = onClick,
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(AzkarDimens.BorderWidth, LocalAzkarColors.current.cardBorder),
    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    modifier = modifier.heightIn(min = 78.dp),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 8.dp, vertical = 8.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
    ) {
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = accentColor.copy(alpha = 0.14f),
        modifier = Modifier.size(36.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = icon,
            contentDescription = title,
            tint = accentColor,
            modifier = Modifier.size(20.dp),
          )
        }
      }
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      if (subtitle.isNotBlank()) {
        Text(
          text = subtitle,
          style = MaterialTheme.typography.labelSmall,
          color = LocalAzkarColors.current.mutedText,
          textAlign = TextAlign.Center,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@Composable
private fun DailyCategoryProgressCard(
  category: AdhkarCategory,
  completedCount: Int,
  totalCount: Int,
  isRecommended: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  subtitleOverride: String = category.subtitle,
) {
  val primary = MaterialTheme.colorScheme.primary
  val gold = LocalAzkarColors.current.gold
  val progressFraction = if (totalCount > 0) completedCount.toFloat() / totalCount.toFloat() else 0f
  val animatedProgress by animateFloatAsState(
    targetValue = progressFraction,
    animationSpec = spring(),
    label = "daily_cat_progress",
  )
  val isDone = totalCount > 0 && completedCount == totalCount

  Card(
    onClick = onClick,
    modifier = modifier.testTag("category_card_${category.id}"),
    shape = MaterialTheme.shapes.large,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(
      width = if (isRecommended) 1.5.dp else AzkarDimens.BorderWidth,
      color = if (isRecommended) gold.copy(alpha = 0.65f) else LocalAzkarColors.current.cardBorder,
    ),
    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(16.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = if (isDone) gold.copy(alpha = 0.18f) else LocalAzkarColors.current.softPrimaryContainer,
          modifier = Modifier.size(46.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = if (isDone) Icons.Rounded.CheckCircle else categoryIcon(category.id),
              contentDescription = category.title,
              tint = if (isDone) gold else primary,
              modifier = Modifier.size(24.dp),
            )
          }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              text = category.title,
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f, fill = false),
            )
            if (isRecommended && !isDone) {
              Surface(
                shape = RoundedCornerShape(8.dp),
                color = gold.copy(alpha = 0.18f),
              ) {
                Text(
                  text = "وقتها الآن",
                  style = MaterialTheme.typography.labelSmall,
                  color = gold,
                  maxLines = 1,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
              }
            }
          }
          if (subtitleOverride.isNotBlank()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
              text = subtitleOverride,
              style = MaterialTheme.typography.bodySmall,
              color = LocalAzkarColors.current.mutedText,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        Spacer(modifier = Modifier.width(8.dp))

        Text(
          text = "$completedCount / $totalCount",
          style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
          color = if (isDone) gold else primary,
        )
      }

      Spacer(modifier = Modifier.height(12.dp))

      LinearProgressIndicator(
        progress = { animatedProgress },
        modifier = Modifier
          .fillMaxWidth()
          .height(6.dp)
          .clip(RoundedCornerShape(4.dp)),
        color = if (isDone) gold else primary,
        trackColor = LocalAzkarColors.current.cardBorder.copy(alpha = 0.5f),
        strokeCap = StrokeCap.Round,
      )
    }
  }
}

private fun homePrayerIcon(prayerId: PrayerId): ImageVector {
  return when (prayerId) {
    PrayerId.FAJR -> Icons.Rounded.WbTwilight
    PrayerId.SUNRISE -> Icons.Rounded.WbSunny
    PrayerId.DHUHR -> Icons.Rounded.LightMode
    PrayerId.ASR -> Icons.Rounded.BrightnessMedium
    PrayerId.MAGHRIB -> Icons.Rounded.NightsStay
    PrayerId.ISHA -> Icons.Rounded.DarkMode
  }
}
