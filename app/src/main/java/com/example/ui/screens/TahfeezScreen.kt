package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.MushafReadingPosition
import com.example.model.QuranJuzData
import com.example.model.SurahSummary
import com.example.model.TahfeezBreakMode
import com.example.model.TahfeezDayEntry
import com.example.model.TahfeezPersistedState
import com.example.model.TahfeezPlanConfig
import com.example.model.TahfeezPlanMode
import com.example.model.TahfeezPlanSummary
import com.example.model.TahfeezStartType
import com.example.model.TahfeezWeekday
import com.example.model.toArabicIndicDigits
import com.example.ui.components.ArabesqueHeaderBackground
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.AzkarDimens
import com.example.ui.theme.LocalAzkarColors
import com.example.util.TahfeezPlanner
import java.util.Calendar
import kotlin.math.roundToInt

private enum class TahfeezScheduleFilter(val labelAr: String) {
  ALL("الكل"),
  REMAINING("المتبقي"),
  COMPLETED("المكتمل"),
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TahfeezScreen(
  tahfeezState: TahfeezPersistedState,
  surahs: List<SurahSummary>,
  readingPosition: MushafReadingPosition?,
  onSavePlan: (TahfeezPlanConfig) -> Unit,
  onToggleDayCompleted: (dayIndex: Int, planSummary: TahfeezPlanSummary) -> Unit,
  onResetPlan: (clearLastMemorized: Boolean) -> Unit,
  onOpenPageInMushaf: (Int) -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var isEditMode by rememberSaveable { mutableStateOf(false) }

  BackHandler {
    if (isEditMode && tahfeezState.hasSavedPlan) {
      isEditMode = false
    } else {
      onBack()
    }
  }

  val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
  val extended = LocalAzkarColors.current
  val showSetup = !tahfeezState.hasSavedPlan || isEditMode

  // Draft setup state (initialized from saved config when available)
  var draftModeId by rememberSaveable { mutableStateOf(tahfeezState.config.mode.id) }
  var draftMonths by rememberSaveable { mutableIntStateOf(tahfeezState.config.targetMonths) }
  var draftMonthsText by rememberSaveable { mutableStateOf(tahfeezState.config.targetMonths.toString()) }
  var draftDailyPages by rememberSaveable { mutableIntStateOf(tahfeezState.config.dailyPagesTarget) }
  var draftDailyPagesText by rememberSaveable { mutableStateOf(tahfeezState.config.dailyPagesTarget.toString()) }
  var draftTotalPages by rememberSaveable { mutableIntStateOf(tahfeezState.config.totalMushafPages) }
  var draftTotalPagesText by rememberSaveable { mutableStateOf(tahfeezState.config.totalMushafPages.toString()) }
  var draftStartTypeId by rememberSaveable { mutableStateOf(tahfeezState.config.startType.id) }
  var draftStartJuz by rememberSaveable { mutableIntStateOf(tahfeezState.config.startJuz) }
  var draftBreakModeId by rememberSaveable { mutableStateOf(tahfeezState.config.breakMode.id) }
  var draftBreakWeekdaysList by rememberSaveable {
    mutableStateOf(tahfeezState.config.breakWeekdays.sorted())
  }
  var draftStartWeekday by rememberSaveable { mutableIntStateOf(tahfeezState.config.startWeekday) }

  var showJuzPickerSheet by rememberSaveable { mutableStateOf(false) }
  var showResetConfirmDialog by rememberSaveable { mutableStateOf(false) }
  var clearMemorizedOnReset by rememberSaveable { mutableStateOf(false) }
  var scheduleFilter by rememberSaveable { mutableStateOf(TahfeezScheduleFilter.ALL) }

  fun syncDraftFromConfig(cfg: TahfeezPlanConfig) {
    draftModeId = cfg.mode.id
    draftMonths = cfg.targetMonths
    draftMonthsText = cfg.targetMonths.toString()
    draftDailyPages = cfg.dailyPagesTarget
    draftDailyPagesText = cfg.dailyPagesTarget.toString()
    draftTotalPages = cfg.totalMushafPages
    draftTotalPagesText = cfg.totalMushafPages.toString()
    draftStartTypeId = cfg.startType.id
    draftStartJuz = cfg.startJuz
    draftBreakModeId = cfg.breakMode.id
    draftBreakWeekdaysList = cfg.breakWeekdays.sorted()
    draftStartWeekday = cfg.startWeekday
  }

  LaunchedEffect(tahfeezState.hasSavedPlan) {
    if (!tahfeezState.hasSavedPlan) {
      syncDraftFromConfig(tahfeezState.config)
    }
  }

  val draftConfig = remember(
    draftModeId,
    draftMonths,
    draftDailyPages,
    draftTotalPages,
    draftStartTypeId,
    draftStartJuz,
    draftBreakModeId,
    draftBreakWeekdaysList,
    draftStartWeekday,
  ) {
    TahfeezPlanConfig(
      mode = TahfeezPlanMode.fromId(draftModeId),
      targetMonths = draftMonths.coerceIn(1, TahfeezPlanner.MAX_MONTHS),
      dailyPagesTarget = draftDailyPages.coerceIn(1, draftTotalPages.coerceAtLeast(1)),
      totalMushafPages = draftTotalPages.coerceIn(
        QuranJuzData.MIN_TOTAL_PAGES,
        QuranJuzData.MAX_TOTAL_PAGES,
      ),
      startType = TahfeezStartType.fromId(draftStartTypeId),
      startJuz = draftStartJuz.coerceIn(1, 30),
      breakWeekdays = TahfeezPlanner.sanitizeBreakWeekdays(draftBreakWeekdaysList.toSet()),
      breakMode = TahfeezBreakMode.fromId(draftBreakModeId),
      startWeekday = draftStartWeekday,
    )
  }

  val fallbackReadingPage = readingPosition?.pageNumber ?: 0
  val draftSummary = remember(draftConfig, tahfeezState.lastMemorizedPage, fallbackReadingPage) {
    TahfeezPlanner.buildPlan(
      config = draftConfig,
      lastMemorizedPage = tahfeezState.lastMemorizedPage,
      fallbackReadingPage = fallbackReadingPage,
      useFrozenOverride = false,
    )
  }

  val savedSummary = remember(tahfeezState.hasSavedPlan, tahfeezState.config, tahfeezState.lastMemorizedPage) {
    if (!tahfeezState.hasSavedPlan) {
      null
    } else {
      TahfeezPlanner.buildPlan(
        config = tahfeezState.config,
        lastMemorizedPage = tahfeezState.lastMemorizedPage,
        fallbackReadingPage = fallbackReadingPage,
        useFrozenOverride = true,
      )
    }
  }

  if (showJuzPickerSheet) {
    val juzSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
      onDismissRequest = { showJuzPickerSheet = false },
      sheetState = juzSheetState,
      containerColor = MaterialTheme.colorScheme.surface,
      modifier = Modifier.testTag("tahfeez_juz_picker_sheet"),
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 20.dp)
          .padding(bottom = 24.dp),
      ) {
        Text(
          text = "اختر جزء البداية",
          style = MaterialTheme.typography.titleLarge,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = "تبدأ الخطة من أول صفحة في الجزء المختار حتى نهاية المصحف",
          style = MaterialTheme.typography.bodySmall,
          color = extended.mutedText,
        )
        Spacer(modifier = Modifier.height(12.dp))
        LazyColumn(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 420.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          items(QuranJuzData.entries, key = { it.number }) { juz ->
            val selected = juz.number == draftStartJuz
            val mappedPage = QuranJuzData.startPageForJuz(juz.number, draftTotalPages)
            Surface(
              onClick = {
                draftStartJuz = juz.number
                draftStartTypeId = TahfeezStartType.FROM_JUZ.id
                showJuzPickerSheet = false
              },
              shape = RoundedCornerShape(16.dp),
              color = if (selected) extended.softPrimaryContainer else MaterialTheme.colorScheme.surfaceVariant,
              border = BorderStroke(
                width = if (selected) 1.5.dp else AzkarDimens.BorderWidth,
                color = if (selected) MaterialTheme.colorScheme.primary else extended.cardBorder,
              ),
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .testTag("tahfeez_juz_option_${juz.number}"),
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
                  modifier = Modifier.weight(1f),
                ) {
                  Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) MaterialTheme.colorScheme.primary else extended.goldContainer,
                    modifier = Modifier.size(34.dp),
                  ) {
                    Box(contentAlignment = Alignment.Center) {
                      Text(
                        text = toArabicIndicDigits(juz.number),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (selected) MaterialTheme.colorScheme.onPrimary else extended.gold,
                      )
                    }
                  }
                  Text(
                    text = juz.nameAr,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                Text(
                  text = "ص ${toArabicIndicDigits(mappedPage)}",
                  style = MaterialTheme.typography.labelMedium,
                  color = extended.gold,
                  fontWeight = FontWeight.SemiBold,
                )
              }
            }
          }
        }
      }
    }
  }

  if (showResetConfirmDialog) {
    AlertDialog(
      onDismissRequest = { showResetConfirmDialog = false },
      title = { Text("إعادة ضبط خطة التحفيظ") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text("هل تريد حذف الخطة الحالية للبدء بخطة جديدة؟")
          if (tahfeezState.lastMemorizedPage > 0) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable { clearMemorizedOnReset = !clearMemorizedOnReset }
                .padding(vertical = 4.dp),
            ) {
              Checkbox(
                checked = clearMemorizedOnReset,
                onCheckedChange = { clearMemorizedOnReset = it },
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = "تصفير آخر صفحة محفوظة (ص ${toArabicIndicDigits(tahfeezState.lastMemorizedPage)})",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            onResetPlan(clearMemorizedOnReset)
            clearMemorizedOnReset = false
            isEditMode = false
            showResetConfirmDialog = false
          },
          modifier = Modifier.testTag("tahfeez_confirm_reset_button"),
        ) {
          Text("إعادة ضبط")
        }
      },
      dismissButton = {
        TextButton(onClick = { showResetConfirmDialog = false }) {
          Text("إلغاء")
        }
      },
    )
  }

  Surface(
    color = MaterialTheme.colorScheme.background,
    modifier = modifier.fillMaxSize(),
  ) {
    BoxWithConstraints(
      modifier = Modifier.fillMaxSize(),
      contentAlignment = Alignment.TopCenter,
    ) {
      Column(
        modifier = Modifier
          .fillMaxSize()
          .widthIn(max = 760.dp),
      ) {
        // Header
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = AzkarDimens.HeaderBottomCorner, bottomEnd = AzkarDimens.HeaderBottomCorner)),
        ) {
          ArabesqueHeaderBackground(modifier = Modifier.matchParentSize())
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(
                top = statusBarTop + 12.dp,
                bottom = 16.dp,
                start = 12.dp,
                end = 18.dp,
              ),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            IconButton(
              onClick = {
                if (isEditMode && tahfeezState.hasSavedPlan) {
                  isEditMode = false
                } else {
                  onBack()
                }
              },
              modifier = Modifier
                .size(48.dp)
                .testTag("tahfeez_back_button"),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "رجوع",
                tint = Color.White,
              )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "تحفيظ القرآن الكريم",
                fontFamily = AmiriFontFamily,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
              )
              Text(
                text = if (showSetup) {
                  "صمّم خطة الحفظ والمراجعة المناسبة ليومك"
                } else {
                  "متابعة الورد اليومي والتقدّم في الحفظ"
                },
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.88f),
              )
            }
            if (tahfeezState.hasSavedPlan && !showSetup) {
              IconButton(
                onClick = {
                  syncDraftFromConfig(tahfeezState.config)
                  isEditMode = true
                },
                modifier = Modifier
                  .size(48.dp)
                  .testTag("tahfeez_header_edit_button"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Tune,
                  contentDescription = "تعديل الخطة",
                  tint = extended.gold,
                )
              }
            }
          }
        }

        if (showSetup) {
          TahfeezSetupContent(
            draftMode = TahfeezPlanMode.fromId(draftModeId),
            draftMonths = draftMonths,
            draftMonthsText = draftMonthsText,
            draftDailyPages = draftDailyPages,
            draftDailyPagesText = draftDailyPagesText,
            draftTotalPages = draftTotalPages,
            draftTotalPagesText = draftTotalPagesText,
            draftStartType = TahfeezStartType.fromId(draftStartTypeId),
            draftStartJuz = draftStartJuz,
            draftBreakMode = TahfeezBreakMode.fromId(draftBreakModeId),
            draftBreakWeekdays = draftBreakWeekdaysList.toSet(),
            lastMemorizedPage = tahfeezState.lastMemorizedPage,
            fallbackReadingPage = fallbackReadingPage,
            draftSummary = draftSummary,
            surahs = surahs,
            isEditingExisting = isEditMode && tahfeezState.hasSavedPlan,
            onSelectMode = { draftModeId = it.id },
            onSelectMonthsPreset = { m ->
              draftMonths = m
              draftMonthsText = m.toString()
            },
            onMonthsInputChanged = { input ->
              draftMonthsText = input
              TahfeezPlanner.parsePositiveIntInput(input, 1, TahfeezPlanner.MAX_MONTHS)?.let { parsed ->
                draftMonths = parsed
              }
            },
            onSelectDailyPagesPreset = { p ->
              draftDailyPages = p
              draftDailyPagesText = p.toString()
            },
            onDailyPagesInputChanged = { input ->
              draftDailyPagesText = input
              TahfeezPlanner.parsePositiveIntInput(input, 1, draftTotalPages.coerceAtLeast(1))?.let { parsed ->
                draftDailyPages = parsed
              }
            },
            onTotalPagesInputChanged = { input ->
              draftTotalPagesText = input
              TahfeezPlanner.parsePositiveIntInput(
                input,
                QuranJuzData.MIN_TOTAL_PAGES,
                QuranJuzData.MAX_TOTAL_PAGES,
              )?.let { parsed ->
                draftTotalPages = parsed
                if (draftDailyPages > parsed) {
                  draftDailyPages = parsed
                  draftDailyPagesText = parsed.toString()
                }
              }
            },
            onResetTotalPagesDefault = {
              draftTotalPages = QuranJuzData.DEFAULT_TOTAL_PAGES
              draftTotalPagesText = QuranJuzData.DEFAULT_TOTAL_PAGES.toString()
            },
            onSelectStartType = { st ->
              draftStartTypeId = st.id
              if (st == TahfeezStartType.FROM_JUZ) {
                showJuzPickerSheet = true
              }
            },
            onOpenJuzPicker = { showJuzPickerSheet = true },
            onSelectBreakMode = { draftBreakModeId = it.id },
            onToggleBreakWeekday = { wd ->
              val next = draftBreakWeekdaysList.toMutableSet()
              if (wd in next) {
                next.remove(wd)
              } else {
                if (next.size < 6) {
                  next.add(wd)
                }
              }
              draftBreakWeekdaysList = next.sorted()
            },
            onApplyBreakPreset = { presetSet, mode ->
              draftBreakWeekdaysList = presetSet.sorted()
              draftBreakModeId = mode.id
            },
            onSave = {
              onSavePlan(draftConfig)
              isEditMode = false
              scheduleFilter = TahfeezScheduleFilter.ALL
            },
            onCancelEdit = { isEditMode = false },
            modifier = Modifier
              .fillMaxWidth()
              .weight(1f),
          )
        } else if (savedSummary != null) {
          TahfeezTrackingContent(
            tahfeezState = tahfeezState,
            summary = savedSummary,
            surahs = surahs,
            scheduleFilter = scheduleFilter,
            onChangeFilter = { scheduleFilter = it },
            onToggleDayCompleted = { dayIndex ->
              onToggleDayCompleted(dayIndex, savedSummary)
            },
            onOpenPageInMushaf = onOpenPageInMushaf,
            onEditPlan = {
              syncDraftFromConfig(tahfeezState.config)
              isEditMode = true
            },
            onRequestReset = { showResetConfirmDialog = true },
            modifier = Modifier
              .fillMaxWidth()
              .weight(1f),
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TahfeezSetupContent(
  draftMode: TahfeezPlanMode,
  draftMonths: Int,
  draftMonthsText: String,
  draftDailyPages: Int,
  draftDailyPagesText: String,
  draftTotalPages: Int,
  draftTotalPagesText: String,
  draftStartType: TahfeezStartType,
  draftStartJuz: Int,
  draftBreakMode: TahfeezBreakMode,
  draftBreakWeekdays: Set<Int>,
  lastMemorizedPage: Int,
  fallbackReadingPage: Int,
  draftSummary: TahfeezPlanSummary,
  surahs: List<SurahSummary>,
  isEditingExisting: Boolean,
  onSelectMode: (TahfeezPlanMode) -> Unit,
  onSelectMonthsPreset: (Int) -> Unit,
  onMonthsInputChanged: (String) -> Unit,
  onSelectDailyPagesPreset: (Int) -> Unit,
  onDailyPagesInputChanged: (String) -> Unit,
  onTotalPagesInputChanged: (String) -> Unit,
  onResetTotalPagesDefault: () -> Unit,
  onSelectStartType: (TahfeezStartType) -> Unit,
  onOpenJuzPicker: () -> Unit,
  onSelectBreakMode: (TahfeezBreakMode) -> Unit,
  onToggleBreakWeekday: (Int) -> Unit,
  onApplyBreakPreset: (Set<Int>, TahfeezBreakMode) -> Unit,
  onSave: () -> Unit,
  onCancelEdit: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val extended = LocalAzkarColors.current
  val primary = MaterialTheme.colorScheme.primary
  val gold = extended.gold

  val monthsValid = TahfeezPlanner.parsePositiveIntInput(draftMonthsText, 1, TahfeezPlanner.MAX_MONTHS) != null
  val dailyValid = TahfeezPlanner.parsePositiveIntInput(draftDailyPagesText, 1, draftTotalPages) != null
  val totalValid = TahfeezPlanner.parsePositiveIntInput(
    draftTotalPagesText,
    QuranJuzData.MIN_TOTAL_PAGES,
    QuranJuzData.MAX_TOTAL_PAGES,
  ) != null

  LazyColumn(
    modifier = modifier.navigationBarsPadding(),
    contentPadding = PaddingValues(horizontal = AzkarDimens.ScreenHorizontal, vertical = 16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    // Mode selector card
    item(key = "tahfeez_mode_selector") {
      Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(AzkarDimens.BorderWidth, extended.cardBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(AzkarDimens.CardPadding),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Text(
            text = "اختر طريقة التخطيط",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
          )
          SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            TahfeezPlanMode.entries.forEachIndexed { index, mode ->
              val selected = mode == draftMode
              SegmentedButton(
                selected = selected,
                onClick = { onSelectMode(mode) },
                shape = SegmentedButtonDefaults.itemShape(
                  index = index,
                  count = TahfeezPlanMode.entries.size,
                ),
                modifier = Modifier
                  .heightIn(min = 48.dp)
                  .testTag("tahfeez_mode_${mode.id}"),
                label = {
                  Text(
                    text = if (mode == TahfeezPlanMode.BY_MONTHS) "تحديد المدة بالأشهر" else "الورد اليومي بالصفحات",
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                },
              )
            }
          }

          HorizontalDivider(color = extended.cardBorder.copy(alpha = 0.6f))

          if (draftMode == TahfeezPlanMode.BY_MONTHS) {
            Text(
              text = "المدة المستهدفة بالأشهر",
              style = MaterialTheme.typography.labelLarge,
              color = extended.mutedText,
            )
            val monthPresets = listOf(1, 3, 6, 12, 24)
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              monthPresets.forEach { months ->
                val isSelected = draftMonths == months && draftMonthsText.trim() == months.toString()
                FilterChip(
                  selected = isSelected,
                  onClick = { onSelectMonthsPreset(months) },
                  label = {
                    val label = when (months) {
                      1 -> "شهر"
                      else -> "${toArabicIndicDigits(months)} شهر"
                    }
                    Text(label)
                  },
                  colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = primary.copy(alpha = 0.18f),
                    selectedLabelColor = primary,
                  ),
                  modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("tahfeez_months_preset_$months"),
                )
              }
            }
            OutlinedTextField(
              value = draftMonthsText,
              onValueChange = onMonthsInputChanged,
              label = { Text("أو اكتب عدد الأشهر (١ - ١٢٠)") },
              singleLine = true,
              isError = !monthsValid,
              supportingText = if (!monthsValid) {
                { Text("أدخل رقمًا صحيحًا بين ١ و ١٢٠") }
              } else {
                null
              },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
              modifier = Modifier
                .fillMaxWidth()
                .testTag("tahfeez_months_input"),
            )
          } else {
            Text(
              text = "عدد الصفحات اليومية",
              style = MaterialTheme.typography.labelLarge,
              color = extended.mutedText,
            )
            val pagePresets = listOf(1, 2, 5, 10)
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              pagePresets.forEach { pages ->
                val isSelected = draftDailyPages == pages && draftDailyPagesText.trim() == pages.toString()
                FilterChip(
                  selected = isSelected,
                  onClick = { onSelectDailyPagesPreset(pages) },
                  label = {
                    Text(
                      if (pages == 1) "صفحة واحدة" else "${toArabicIndicDigits(pages)} صفحات",
                    )
                  },
                  colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = primary.copy(alpha = 0.18f),
                    selectedLabelColor = primary,
                  ),
                  modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("tahfeez_daily_preset_$pages"),
                )
              }
            }
            OutlinedTextField(
              value = draftDailyPagesText,
              onValueChange = onDailyPagesInputChanged,
              label = { Text("أو اكتب عدد الصفحات يوميًا") },
              singleLine = true,
              isError = !dailyValid,
              supportingText = if (!dailyValid) {
                { Text("أدخل عددًا صحيحًا بين ١ و ${toArabicIndicDigits(draftTotalPages)}") }
              } else {
                null
              },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
              modifier = Modifier
                .fillMaxWidth()
                .testTag("tahfeez_daily_pages_input"),
            )
          }

          // Editable total Mushaf pages (available in both modes, emphasized in daily pages mode)
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            OutlinedTextField(
              value = draftTotalPagesText,
              onValueChange = onTotalPagesInputChanged,
              label = { Text("إجمالي صفحات المصحف") },
              singleLine = true,
              isError = !totalValid,
              supportingText = if (!totalValid) {
                { Text("النطاق: ١٠٠ - ١٢٠٠ صفحة") }
              } else {
                null
              },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
              modifier = Modifier
                .weight(1f)
                .testTag("tahfeez_total_pages_input"),
            )
            if (draftTotalPages != QuranJuzData.DEFAULT_TOTAL_PAGES) {
              OutlinedButton(
                onClick = onResetTotalPagesDefault,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.height(48.dp),
              ) {
                Text("٦٠٤ الافتراضي")
              }
            }
          }
        }
      }
    }

    // Starting point selector
    item(key = "tahfeez_start_point") {
      Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(AzkarDimens.BorderWidth, extended.cardBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(AzkarDimens.CardPadding),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Text(
            text = "نقطة البداية",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
          )

          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            TahfeezStartType.entries.forEach { startType ->
              val selected = draftStartType == startType
              FilterChip(
                selected = selected,
                onClick = { onSelectStartType(startType) },
                label = { Text(startType.labelAr) },
                colors = FilterChipDefaults.filterChipColors(
                  selectedContainerColor = primary.copy(alpha = 0.18f),
                  selectedLabelColor = primary,
                ),
                modifier = Modifier
                  .heightIn(min = 48.dp)
                  .testTag("tahfeez_start_${startType.id}"),
              )
            }
          }

          when (draftStartType) {
            TahfeezStartType.FROM_JUZ -> {
              val juzInfo = QuranJuzData.entries.firstOrNull { it.number == draftStartJuz } ?: QuranJuzData.entries.first()
              val mappedPage = QuranJuzData.startPageForJuz(draftStartJuz, draftTotalPages)
              Surface(
                onClick = onOpenJuzPicker,
                shape = RoundedCornerShape(16.dp),
                color = extended.softPrimaryContainer,
                border = BorderStroke(1.dp, primary.copy(alpha = 0.35f)),
                modifier = Modifier
                  .fillMaxWidth()
                  .heightIn(min = 52.dp)
                  .testTag("tahfeez_open_juz_picker"),
              ) {
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = juzInfo.nameAr,
                      style = MaterialTheme.typography.titleSmall,
                      color = primary,
                      fontWeight = FontWeight.Bold,
                    )
                    Text(
                      text = "يبدأ من صفحة ${toArabicIndicDigits(mappedPage)}",
                      style = MaterialTheme.typography.bodySmall,
                      color = extended.mutedText,
                    )
                  }
                  Icon(
                    imageVector = Icons.Rounded.ExpandMore,
                    contentDescription = "تغيير الجزء",
                    tint = primary,
                  )
                }
              }
            }

            TahfeezStartType.FROM_LAST_MEMORIZED -> {
              val resolvedPage = TahfeezPlanner.resolveStartPageForConfig(
                config = TahfeezPlanConfig(
                  startType = TahfeezStartType.FROM_LAST_MEMORIZED,
                  totalMushafPages = draftTotalPages,
                ),
                lastMemorizedPage = lastMemorizedPage,
                fallbackReadingPage = fallbackReadingPage,
              )
              val note = when {
                lastMemorizedPage > 0 ->
                  "آخر صفحة محفوظة: ص ${toArabicIndicDigits(lastMemorizedPage)} • تبدأ الخطة من ص ${toArabicIndicDigits(resolvedPage)}"
                fallbackReadingPage > 0 ->
                  "لا يوجد حفظ سابق مسجّل؛ سيتم البدء من موضع القراءة الحالي (ص ${toArabicIndicDigits(resolvedPage)})"
                else ->
                  "لا يوجد سجل حفظ سابق بعد؛ ستبدأ الخطة من الفاتحة (ص ١)"
              }
              Text(
                text = note,
                style = MaterialTheme.typography.bodySmall,
                color = gold,
              )
            }

            TahfeezStartType.FROM_FATIHAH -> {
              Text(
                text = "تبدأ الخطة من بداية المصحف (سورة الفاتحة — صفحة ١)",
                style = MaterialTheme.typography.bodySmall,
                color = extended.mutedText,
              )
            }
          }
        }
      }
    }

    // Rest & weekly review days card
    item(key = "tahfeez_break_days") {
      Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(AzkarDimens.BorderWidth, extended.cardBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(AzkarDimens.CardPadding),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Text(
            text = "أيام الراحة والمراجعة الأسبوعية",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = "اختر نوع يوم التوقف عن الحفظ الجديد والأيام الأسبوعية المخصصة له (اختياري)",
            style = MaterialTheme.typography.bodySmall,
            color = extended.mutedText,
          )

          SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            TahfeezBreakMode.entries.forEachIndexed { index, mode ->
              SegmentedButton(
                selected = draftBreakMode == mode,
                onClick = { onSelectBreakMode(mode) },
                shape = SegmentedButtonDefaults.itemShape(
                  index = index,
                  count = TahfeezBreakMode.entries.size,
                ),
                modifier = Modifier
                  .heightIn(min = 48.dp)
                  .testTag("tahfeez_break_mode_${mode.id}"),
                label = { Text(mode.labelAr, maxLines = 1, overflow = TextOverflow.Ellipsis) },
              )
            }
          }

          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            TahfeezWeekday.entries.forEach { day ->
              val selected = day.calendarValue in draftBreakWeekdays
              FilterChip(
                selected = selected,
                onClick = { onToggleBreakWeekday(day.calendarValue) },
                label = { Text(day.labelAr) },
                colors = FilterChipDefaults.filterChipColors(
                  selectedContainerColor = extended.goldContainer,
                  selectedLabelColor = gold,
                ),
                modifier = Modifier
                  .heightIn(min = 48.dp)
                  .testTag("tahfeez_weekday_${day.calendarValue}"),
              )
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedButton(
              onClick = { onApplyBreakPreset(setOf(Calendar.FRIDAY), TahfeezBreakMode.REVIEW) },
              shape = RoundedCornerShape(14.dp),
              modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp),
            ) {
              Text("الجمعة للمراجعة", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            OutlinedButton(
              onClick = { onApplyBreakPreset(emptySet(), draftBreakMode) },
              shape = RoundedCornerShape(14.dp),
              modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp),
            ) {
              Text("بدون أيام راحة", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
          }
        }
      }
    }

    // Live instant summary card
    item(key = "tahfeez_live_summary") {
      TahfeezLiveSummaryCard(
        summary = draftSummary,
        surahs = surahs,
        breakMode = draftBreakMode,
      )
    }

    // Primary save CTA
    item(key = "tahfeez_save_cta") {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Button(
          onClick = onSave,
          shape = RoundedCornerShape(18.dp),
          colors = ButtonDefaults.buttonColors(
            containerColor = extended.ctaPrimary,
            contentColor = extended.onCtaPrimary,
          ),
          modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .testTag("tahfeez_save_plan_button"),
        ) {
          Text(
            text = if (isEditingExisting) "حفظ تعديلات الخطة" else "اعتماد الخطة وبدء الحفظ",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
        }

        if (isEditingExisting) {
          OutlinedButton(
            onClick = onCancelEdit,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
              .fillMaxWidth()
              .height(48.dp)
              .testTag("tahfeez_cancel_edit_button"),
          ) {
            Text("إلغاء والعودة للخطة الحالية")
          }
        }
      }
    }
  }
}

@Composable
private fun TahfeezLiveSummaryCard(
  summary: TahfeezPlanSummary,
  surahs: List<SurahSummary>,
  breakMode: TahfeezBreakMode,
) {
  val extended = LocalAzkarColors.current
  val primary = MaterialTheme.colorScheme.primary
  val gold = extended.gold
  val startSurah = remember(surahs, summary.effectiveStartPage, summary.totalMushafPages) {
    TahfeezPlanner.findSurahNameForPage(surahs, summary.effectiveStartPage, summary.totalMushafPages)
  }

  Card(
    shape = MaterialTheme.shapes.large,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.4.dp, gold.copy(alpha = 0.55f)),
    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    modifier = Modifier.testTag("tahfeez_live_summary_card"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(AzkarDimens.CardPadding),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = extended.goldContainer,
          modifier = Modifier.size(38.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Rounded.AutoStories,
              contentDescription = null,
              tint = gold,
              modifier = Modifier.size(20.dp),
            )
          }
        }
        Column {
          Text(
            text = "ملخص الخطة الفوري",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = "من صفحة ${toArabicIndicDigits(summary.effectiveStartPage)}" +
              (startSurah?.let { " ($it)" } ?: "") +
              " إلى ${toArabicIndicDigits(summary.totalMushafPages)} (${toArabicIndicDigits(summary.pagesToMemorize)} صفحة)",
            style = MaterialTheme.typography.bodySmall,
            color = extended.mutedText,
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        SummaryMetricTile(
          icon = Icons.Rounded.Today,
          title = "الورد اليومي",
          primaryValue = TahfeezPlanner.formatDailyPagesSummary(summary),
          secondaryValue = TahfeezPlanner.formatApproxJuzAndRub(summary),
          accentColor = primary,
          modifier = Modifier.weight(1f),
        )
        SummaryMetricTile(
          icon = Icons.Rounded.CalendarMonth,
          title = "المدة المتوقعة",
          primaryValue = "${toArabicIndicDigits(summary.totalScheduleDays)} يومًا",
          secondaryValue = TahfeezPlanner.formatEstimatedMonths(summary.estimatedMonths),
          accentColor = gold,
          modifier = Modifier.weight(1f),
        )
      }

      if (summary.breakDaysCount > 0) {
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = extended.goldContainer.copy(alpha = 0.7f),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = "تتضمن الخطة ${toArabicIndicDigits(summary.memorizationDaysCount)} يومًا للحفظ و${toArabicIndicDigits(summary.breakDaysCount)} يومًا لـ ${breakMode.labelAr}.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
          )
        }
      }

      val previewDays = summary.days.take(3)
      if (previewDays.isNotEmpty()) {
        HorizontalDivider(color = extended.cardBorder.copy(alpha = 0.6f))
        Text(
          text = "معاينة الأيام الأولى:",
          style = MaterialTheme.typography.labelLarge,
          color = extended.mutedText,
        )
        previewDays.forEach { day ->
          val weekdayName = TahfeezWeekday.labelFor(day.weekdayCalendar)
          val lineText = if (day.isBreakDay) {
            "اليوم ${toArabicIndicDigits(day.dayIndex)} ($weekdayName): ${day.breakMode?.labelAr ?: "مراجعة"}"
          } else {
            val sName = TahfeezPlanner.findSurahNameForPage(surahs, day.startPage, summary.totalMushafPages)
            val range = if (day.startPage == day.endPage) {
              "صفحة ${toArabicIndicDigits(day.startPage)}"
            } else {
              "من صفحة ${toArabicIndicDigits(day.startPage)} إلى ${toArabicIndicDigits(day.endPage)}"
            }
            "اليوم ${toArabicIndicDigits(day.dayIndex)} ($weekdayName): $range" + (sName?.let { " • $it" } ?: "")
          }
          Text(
            text = "• $lineText",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
  }
}

@Composable
private fun SummaryMetricTile(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  title: String,
  primaryValue: String,
  secondaryValue: String,
  accentColor: Color,
  modifier: Modifier = Modifier,
) {
  val extended = LocalAzkarColors.current
  Surface(
    shape = RoundedCornerShape(18.dp),
    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
    border = BorderStroke(AzkarDimens.BorderWidth, extended.cardBorder),
    modifier = modifier,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = accentColor,
          modifier = Modifier.size(16.dp),
        )
        Text(
          text = title,
          style = MaterialTheme.typography.labelMedium,
          color = extended.mutedText,
        )
      }
      Text(
        text = primaryValue,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text = secondaryValue,
        style = MaterialTheme.typography.bodySmall,
        color = accentColor,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TahfeezTrackingContent(
  tahfeezState: TahfeezPersistedState,
  summary: TahfeezPlanSummary,
  surahs: List<SurahSummary>,
  scheduleFilter: TahfeezScheduleFilter,
  onChangeFilter: (TahfeezScheduleFilter) -> Unit,
  onToggleDayCompleted: (Int) -> Unit,
  onOpenPageInMushaf: (Int) -> Unit,
  onEditPlan: () -> Unit,
  onRequestReset: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val extended = LocalAzkarColors.current
  val primary = MaterialTheme.colorScheme.primary
  val gold = extended.gold

  val completedCount = tahfeezState.completedDayIndices.count { idx ->
    summary.days.any { it.dayIndex == idx }
  }
  val completedPages = remember(summary, tahfeezState.completedDayIndices) {
    TahfeezPlanner.computeCompletedPages(summary, tahfeezState.completedDayIndices)
  }
  val progressFraction = if (summary.pagesToMemorize > 0) {
    (completedPages.toFloat() / summary.pagesToMemorize.toFloat()).coerceIn(0f, 1f)
  } else {
    0f
  }
  val animatedProgress by animateFloatAsState(
    targetValue = progressFraction,
    animationSpec = spring(),
    label = "tahfeez_overall_progress",
  )
  val progressPct = (progressFraction * 100f).roundToInt()

  val nextPendingDay = remember(summary, tahfeezState.completedDayIndices) {
    summary.days.firstOrNull { it.dayIndex !in tahfeezState.completedDayIndices }
  }

  val filteredDays = remember(summary.days, scheduleFilter, tahfeezState.completedDayIndices) {
    when (scheduleFilter) {
      TahfeezScheduleFilter.ALL -> summary.days
      TahfeezScheduleFilter.REMAINING ->
        summary.days.filter { it.dayIndex !in tahfeezState.completedDayIndices }
      TahfeezScheduleFilter.COMPLETED ->
        summary.days.filter { it.dayIndex in tahfeezState.completedDayIndices }
    }
  }

  LazyColumn(
    modifier = modifier.navigationBarsPadding(),
    contentPadding = PaddingValues(horizontal = AzkarDimens.ScreenHorizontal, vertical = 16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    // Overall progress & quick actions
    item(key = "tahfeez_progress_card") {
      Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(AzkarDimens.BorderWidth, extended.cardBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier.testTag("tahfeez_progress_card"),
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(AzkarDimens.CardPadding),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column {
              Text(
                text = "نسبة الإنجاز الكلية",
                style = MaterialTheme.typography.labelLarge,
                color = extended.mutedText,
              )
              Text(
                text = "${toArabicIndicDigits(completedPages)} من ${toArabicIndicDigits(summary.pagesToMemorize)} صفحة",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
            Surface(
              shape = RoundedCornerShape(14.dp),
              color = extended.goldContainer,
              border = BorderStroke(1.dp, gold.copy(alpha = 0.4f)),
            ) {
              Text(
                text = "${toArabicIndicDigits(progressPct)}٪",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = gold,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
              )
            }
          }

          LinearProgressIndicator(
            progress = { animatedProgress },
            modifier = Modifier
              .fillMaxWidth()
              .height(8.dp)
              .clip(RoundedCornerShape(6.dp)),
            color = gold,
            trackColor = extended.cardBorder.copy(alpha = 0.55f),
            strokeCap = StrokeCap.Round,
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "الأيام المنجزة: ${toArabicIndicDigits(completedCount)} من ${toArabicIndicDigits(summary.totalScheduleDays)}",
              style = MaterialTheme.typography.bodySmall,
              color = extended.mutedText,
            )
            Text(
              text = TahfeezPlanner.formatDailyPagesSummary(summary),
              style = MaterialTheme.typography.labelMedium,
              color = primary,
              fontWeight = FontWeight.SemiBold,
            )
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            OutlinedButton(
              onClick = onEditPlan,
              shape = RoundedCornerShape(14.dp),
              modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .testTag("tahfeez_edit_plan_button"),
            ) {
              Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("تعديل الخطة")
            }
            OutlinedButton(
              onClick = onRequestReset,
              shape = RoundedCornerShape(14.dp),
              modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .testTag("tahfeez_reset_plan_button"),
            ) {
              Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("إعادة ضبط")
            }
          }
        }
      }
    }

    // Today's Wird Hero Card (or completion card)
    item(key = "tahfeez_today_wird") {
      if (nextPendingDay != null) {
        val weekdayName = TahfeezWeekday.labelFor(nextPendingDay.weekdayCalendar)
        val surahAtStart = if (!nextPendingDay.isBreakDay) {
          TahfeezPlanner.findSurahNameForPage(surahs, nextPendingDay.startPage, summary.totalMushafPages)
        } else if (nextPendingDay.reviewFromPage > 0) {
          TahfeezPlanner.findSurahNameForPage(surahs, nextPendingDay.reviewFromPage, summary.totalMushafPages)
        } else {
          null
        }
        Card(
          shape = MaterialTheme.shapes.large,
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.5.dp, gold.copy(alpha = 0.65f)),
          elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
          modifier = Modifier.testTag("tahfeez_today_wird_card"),
        ) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(AzkarDimens.CardPadding),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = extended.goldContainer,
              ) {
                Text(
                  text = "ورد اليوم • اليوم ${toArabicIndicDigits(nextPendingDay.dayIndex)}",
                  style = MaterialTheme.typography.labelLarge,
                  color = gold,
                  fontWeight = FontWeight.Bold,
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
              }
              Text(
                text = weekdayName,
                style = MaterialTheme.typography.labelLarge,
                color = extended.mutedText,
              )
            }

            if (nextPendingDay.isBreakDay) {
              val isReview = nextPendingDay.breakMode != TahfeezBreakMode.REST
              Text(
                text = nextPendingDay.breakMode?.labelAr ?: "مراجعة أسبوعية",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
              )
              if (isReview && nextPendingDay.reviewToPage >= nextPendingDay.reviewFromPage && nextPendingDay.reviewFromPage > 0) {
                Text(
                  text = "مراجعة من صفحة ${toArabicIndicDigits(nextPendingDay.reviewFromPage)} إلى ${toArabicIndicDigits(nextPendingDay.reviewToPage)}" +
                    (surahAtStart?.let { " • تبدأ من $it" } ?: ""),
                  style = MaterialTheme.typography.bodyMedium,
                  color = extended.mutedText,
                )
              }
            } else {
              val pageTitle = if (nextPendingDay.startPage == nextPendingDay.endPage) {
                "صفحة ${toArabicIndicDigits(nextPendingDay.startPage)}"
              } else {
                "من صفحة ${toArabicIndicDigits(nextPendingDay.startPage)} إلى ${toArabicIndicDigits(nextPendingDay.endPage)}"
              }
              Text(
                text = pageTitle,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
              )
              val detailsLine = buildString {
                if (surahAtStart != null) append("سورة $surahAtStart • ")
                append(TahfeezPlanner.formatArabicPageCount(nextPendingDay.pageCount))
              }
              Text(
                text = detailsLine,
                style = MaterialTheme.typography.bodyMedium,
                color = extended.mutedText,
              )
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              val targetOpenPage = when {
                !nextPendingDay.isBreakDay -> nextPendingDay.startPage
                nextPendingDay.reviewFromPage > 0 -> nextPendingDay.reviewFromPage
                else -> 0
              }
              if (targetOpenPage > 0) {
                FilledTonalButton(
                  onClick = { onOpenPageInMushaf(targetOpenPage) },
                  shape = RoundedCornerShape(14.dp),
                  modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("tahfeez_today_open_mushaf"),
                ) {
                  Icon(
                    imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                  )
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("فتح في المصحف")
                }
              }
              Button(
                onClick = { onToggleDayCompleted(nextPendingDay.dayIndex) },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                  containerColor = extended.ctaPrimary,
                  contentColor = extended.onCtaPrimary,
                ),
                modifier = Modifier
                  .weight(1f)
                  .height(48.dp)
                  .testTag("tahfeez_today_mark_done"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Check,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                  text = when {
                    !nextPendingDay.isBreakDay -> "تم الحفظ"
                    nextPendingDay.breakMode == TahfeezBreakMode.REVIEW -> "تمت المراجعة"
                    else -> "تم اليوم"
                  },
                )
              }
            }
          }
        }
      } else {
        Card(
          shape = MaterialTheme.shapes.large,
          colors = CardDefaults.cardColors(containerColor = extended.softPrimaryContainer),
          border = BorderStroke(1.5.dp, gold.copy(alpha = 0.65f)),
          elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
          modifier = Modifier.testTag("tahfeez_completed_card"),
        ) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(AzkarDimens.CardPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.BookmarkAdded,
              contentDescription = null,
              tint = gold,
              modifier = Modifier.size(34.dp),
            )
            Text(
              text = "بارك الله لك! أتممت خطة الحفظ بالكامل",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = "نسأل الله أن يثبّت القرآن في قلبك ويجعله نورًا لك.",
              style = MaterialTheme.typography.bodySmall,
              color = extended.mutedText,
            )
          }
        }
      }
    }

    // Schedule header & filter chips
    item(key = "tahfeez_schedule_header") {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "جدول الأيام",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
          )
          Text(
            text = TahfeezPlanner.formatApproxJuzAndRub(summary),
            style = MaterialTheme.typography.labelMedium,
            color = gold,
          )
        }

        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          TahfeezScheduleFilter.entries.forEach { filter ->
            FilterChip(
              selected = scheduleFilter == filter,
              onClick = { onChangeFilter(filter) },
              label = { Text(filter.labelAr) },
              colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = primary.copy(alpha = 0.16f),
                selectedLabelColor = primary,
              ),
              modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("tahfeez_filter_${filter.name.lowercase()}"),
            )
          }
        }
      }
    }

    if (filteredDays.isEmpty()) {
      item(key = "tahfeez_empty_filter") {
        Card(
          shape = MaterialTheme.shapes.large,
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(AzkarDimens.BorderWidth, extended.cardBorder),
        ) {
          Text(
            text = "لا توجد أيام في هذا التصنيف حاليًا.",
            style = MaterialTheme.typography.bodyMedium,
            color = extended.mutedText,
            modifier = Modifier
              .fillMaxWidth()
              .padding(20.dp),
          )
        }
      }
    } else {
      items(
        items = filteredDays,
        key = { "tahfeez_day_${it.dayIndex}" },
      ) { day ->
        val isCompleted = day.dayIndex in tahfeezState.completedDayIndices
        val isNextPending = nextPendingDay?.dayIndex == day.dayIndex
        val surahName = if (!day.isBreakDay) {
          TahfeezPlanner.findSurahNameForPage(surahs, day.startPage, summary.totalMushafPages)
        } else {
          null
        }
        TahfeezDayRowCard(
          day = day,
          surahName = surahName,
          isCompleted = isCompleted,
          isNextPending = isNextPending,
          onToggleCompleted = { onToggleDayCompleted(day.dayIndex) },
          onOpenPageInMushaf = onOpenPageInMushaf,
        )
      }
    }
  }
}

@Composable
private fun TahfeezDayRowCard(
  day: TahfeezDayEntry,
  surahName: String?,
  isCompleted: Boolean,
  isNextPending: Boolean,
  onToggleCompleted: () -> Unit,
  onOpenPageInMushaf: (Int) -> Unit,
) {
  val extended = LocalAzkarColors.current
  val primary = MaterialTheme.colorScheme.primary
  val gold = extended.gold
  val weekdayName = TahfeezWeekday.labelFor(day.weekdayCalendar)

  Card(
    shape = MaterialTheme.shapes.large,
    colors = CardDefaults.cardColors(
      containerColor = if (isCompleted) {
        extended.softPrimaryContainer.copy(alpha = 0.55f)
      } else {
        MaterialTheme.colorScheme.surface
      },
    ),
    border = BorderStroke(
      width = if (isNextPending) 1.5.dp else AzkarDimens.BorderWidth,
      color = when {
        isNextPending -> gold.copy(alpha = 0.7f)
        isCompleted -> primary.copy(alpha = 0.45f)
        else -> extended.cardBorder
      },
    ),
    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("tahfeez_day_card_${day.dayIndex}"),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 14.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = when {
          isCompleted -> primary.copy(alpha = 0.18f)
          day.isBreakDay -> extended.goldContainer
          else -> MaterialTheme.colorScheme.surfaceVariant
        },
        modifier = Modifier.size(44.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          if (isCompleted) {
            Icon(
              imageVector = Icons.Rounded.CheckCircle,
              contentDescription = "مكتمل",
              tint = primary,
              modifier = Modifier.size(22.dp),
            )
          } else {
            Text(
              text = toArabicIndicDigits(day.dayIndex),
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.Bold,
              color = if (day.isBreakDay) gold else MaterialTheme.colorScheme.onSurface,
            )
          }
        }
      }

      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            text = "اليوم ${toArabicIndicDigits(day.dayIndex)} • $weekdayName",
            style = MaterialTheme.typography.labelMedium,
            color = extended.mutedText,
          )
          if (isNextPending) {
            Surface(
              shape = RoundedCornerShape(6.dp),
              color = extended.goldContainer,
            ) {
              Text(
                text = "التالي",
                style = MaterialTheme.typography.labelSmall,
                color = gold,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
              )
            }
          }
        }

        if (day.isBreakDay) {
          Text(
            text = day.breakMode?.labelAr ?: "مراجعة أسبوعية",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = gold,
          )
          if (day.breakMode != TahfeezBreakMode.REST && day.reviewFromPage > 0 && day.reviewToPage >= day.reviewFromPage) {
            Text(
              text = "مراجعة ص ${toArabicIndicDigits(day.reviewFromPage)} - ${toArabicIndicDigits(day.reviewToPage)}",
              style = MaterialTheme.typography.bodySmall,
              color = extended.mutedText,
            )
          }
        } else {
          val rangeTitle = if (day.startPage == day.endPage) {
            "صفحة ${toArabicIndicDigits(day.startPage)}"
          } else {
            "من صفحة ${toArabicIndicDigits(day.startPage)} إلى ${toArabicIndicDigits(day.endPage)}"
          }
          Text(
            text = rangeTitle,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = buildString {
              if (surahName != null) append("سورة $surahName • ")
              append(TahfeezPlanner.formatArabicPageCount(day.pageCount))
            },
            style = MaterialTheme.typography.bodySmall,
            color = extended.mutedText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      val openPage = when {
        !day.isBreakDay -> day.startPage
        day.reviewFromPage > 0 -> day.reviewFromPage
        else -> 0
      }
      if (openPage > 0) {
        IconButton(
          onClick = { onOpenPageInMushaf(openPage) },
          modifier = Modifier
            .size(48.dp)
            .testTag("tahfeez_day_open_${day.dayIndex}"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.MenuBook,
            contentDescription = "فتح في المصحف",
            tint = gold,
          )
        }
      }

      FilledTonalButton(
        onClick = onToggleCompleted,
        shape = RoundedCornerShape(12.dp),
        contentPadding = PaddingValues(horizontal = 12.dp),
        modifier = Modifier
          .height(48.dp)
          .testTag("tahfeez_day_toggle_${day.dayIndex}"),
      ) {
        Text(
          text = when {
            isCompleted -> "تم ✓"
            !day.isBreakDay -> "تم الحفظ"
            day.breakMode == TahfeezBreakMode.REVIEW -> "تمت المراجعة"
            else -> "تم"
          },
          maxLines = 1,
        )
      }
    }
  }
}
