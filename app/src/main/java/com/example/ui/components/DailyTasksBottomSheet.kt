package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.DailyTaskKind
import com.example.model.DailyTaskStreakDayItem
import com.example.model.DailyTaskUiItem
import com.example.model.DailyTasksLogic
import com.example.model.DailyTasksSummary
import com.example.model.toArabicIndicDigits
import com.example.ui.screens.ReachedPageDialog
import com.example.ui.theme.LocalAzkarColors

/**
 * Compact header button labeled "المهام" with a progress ring/badge,
 * check mark when all tasks are complete, and a small alert dot when
 * a prayer time has entered without being checked off.
 */
@Composable
fun DailyTasksCompactIconButton(
  summary: DailyTasksSummary,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val extended = LocalAzkarColors.current
  val primary = MaterialTheme.colorScheme.primary
  val trackColor = extended.cardBorder.copy(alpha = 0.65f)
  val animatedProgress by animateFloatAsState(
    targetValue = summary.progressFraction,
    animationSpec = tween(durationMillis = 280),
    label = "daily_tasks_compact_ring",
  )

  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(14.dp),
    color = if (summary.isAllCompleted) extended.softPrimaryContainer else MaterialTheme.colorScheme.surface,
    border = BorderStroke(
      width = 1.dp,
      color = if (summary.isAllCompleted) primary.copy(alpha = 0.4f) else extended.cardBorder,
    ),
    modifier = modifier
      .heightIn(min = 48.dp)
      .testTag("home_daily_tasks_icon_button"),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Box(
        modifier = Modifier.size(30.dp),
        contentAlignment = Alignment.Center,
      ) {
        Canvas(modifier = Modifier.size(30.dp)) {
          val stroke = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
          drawArc(
            color = trackColor,
            startAngle = -90f,
            sweepAngle = 360f,
            useCenter = false,
            style = stroke,
          )
          drawArc(
            color = primary,
            startAngle = -90f,
            sweepAngle = 360f * animatedProgress,
            useCenter = false,
            style = stroke,
          )
        }
        if (summary.isAllCompleted) {
          Icon(
            imageVector = Icons.Rounded.Check,
            contentDescription = "اكتملت مهام اليوم",
            tint = primary,
            modifier = Modifier.size(16.dp),
          )
        } else {
          Icon(
            imageVector = Icons.Rounded.TaskAlt,
            contentDescription = null,
            tint = primary,
            modifier = Modifier.size(15.dp),
          )
        }
        if (summary.hasUncheckedEnteredPrayer && !summary.isAllCompleted) {
          Box(
            modifier = Modifier
              .align(Alignment.TopEnd)
              .size(8.dp)
              .clip(CircleShape)
              .background(MaterialTheme.colorScheme.error)
              .testTag("daily_tasks_alert_dot"),
          )
        }
      }
      Column {
        Text(
          text = "المهام",
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = "${toArabicIndicDigits(summary.completedCount)}/${toArabicIndicDigits(summary.totalCount)}",
          style = MaterialTheme.typography.labelSmall,
          color = if (summary.isAllCompleted) primary else extended.mutedText,
        )
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DailyTasksModalSheet(
  summary: DailyTasksSummary,
  dateDisplayLabelAr: String,
  streakCount: Int,
  streakDays: List<DailyTaskStreakDayItem>,
  khatmahStartPage: Int,
  onToggleTask: (taskId: String, checked: Boolean) -> Unit,
  onOpenAdhkarCategory: (String) -> Unit,
  onOpenWirdPage: (Int) -> Unit,
  onToggleOptionalTask: (taskId: String, enabled: Boolean) -> Unit,
  onOpenKhatmahWizard: () -> Unit,
  onOpenKhatmahScreen: () -> Unit,
  onSetKhatmahReachedPage: (Int) -> Unit,
  onDoneClick: () -> Unit,
  onDismiss: () -> Unit,
) {
  BackHandler { onDismiss() }

  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val extended = LocalAzkarColors.current
  val primary = MaterialTheme.colorScheme.primary
  var showEditDialog by rememberSaveable { mutableStateOf(false) }
  var showReachedPageDialog by rememberSaveable { mutableStateOf(false) }

  val animatedProgress by animateFloatAsState(
    targetValue = summary.progressFraction,
    animationSpec = tween(durationMillis = 280),
    label = "daily_tasks_sheet_progress",
  )

  val prayerItems = remember(summary.items) { summary.items.filter { it.kind == DailyTaskKind.PRAYER } }
  val adhkarItems = remember(summary.items) { summary.items.filter { it.kind == DailyTaskKind.ADHKAR } }
  val quranItems = remember(summary.items) { summary.items.filter { it.kind == DailyTaskKind.DAILY_WIRD } }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surface,
    modifier = Modifier.testTag("daily_tasks_bottom_sheet"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .navigationBarsPadding()
        .padding(horizontal = 16.dp)
        .padding(bottom = 14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      // Header
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          imageVector = Icons.Rounded.CheckCircle,
          contentDescription = null,
          tint = primary,
          modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "مهام اليوم",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = "$dateDisplayLabelAr • ${toArabicIndicDigits(summary.completedCount)}/${toArabicIndicDigits(summary.totalCount)}",
            style = MaterialTheme.typography.bodySmall,
            color = extended.mutedText,
          )
        }
        IconButton(
          onClick = { showEditDialog = true },
          modifier = Modifier
            .size(48.dp)
            .testTag("daily_tasks_sheet_edit_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Edit,
            contentDescription = "تعديل مهام اليوم",
            tint = primary,
          )
        }
      }

      LinearProgressIndicator(
        progress = { animatedProgress },
        color = primary,
        trackColor = extended.cardBorder.copy(alpha = 0.55f),
        modifier = Modifier
          .fillMaxWidth()
          .height(7.dp)
          .clip(RoundedCornerShape(999.dp))
          .testTag("daily_tasks_sheet_progress_bar"),
      )

      // Streak strip
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.LocalFireDepartment,
              contentDescription = null,
              tint = extended.gold,
              modifier = Modifier.size(18.dp),
            )
            Column {
              Text(
                text = "أيام متواصلة",
                style = MaterialTheme.typography.labelSmall,
                color = extended.mutedText,
              )
              Text(
                text = "${toArabicIndicDigits(streakCount)} يوم",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
          }
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            streakDays.forEach { day ->
              Box(
                modifier = Modifier
                  .size(26.dp)
                  .clip(CircleShape)
                  .background(
                    when {
                      day.isCompleted -> primary
                      day.isToday -> extended.softPrimaryContainer
                      else -> extended.cardBorder.copy(alpha = 0.45f)
                    },
                  ),
                contentAlignment = Alignment.Center,
              ) {
                Text(
                  text = day.shortLabelAr,
                  style = MaterialTheme.typography.labelSmall,
                  color = when {
                    day.isCompleted -> MaterialTheme.colorScheme.onPrimary
                    day.isToday -> primary
                    else -> extended.mutedText
                  },
                  fontWeight = if (day.isToday || day.isCompleted) FontWeight.Bold else FontWeight.Normal,
                )
              }
            }
          }
        }
      }

      // Scrollable task sections
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 380.dp)
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        SectionLabel("الصلوات")
        prayerItems.forEach { item ->
          SheetTaskRow(
            item = item,
            onToggle = { checked -> onToggleTask(item.id, checked) },
            onOpenTarget = {},
            extraAction = null,
          )
        }

        HorizontalDivider(
          color = extended.cardBorder.copy(alpha = 0.55f),
          modifier = Modifier.padding(vertical = 6.dp),
        )
        SectionLabel("الأذكار")
        adhkarItems.forEach { item ->
          SheetTaskRow(
            item = item,
            onToggle = { checked -> onToggleTask(item.id, checked) },
            onOpenTarget = {
              item.adhkarCategoryId?.let { catId ->
                onDismiss()
                onOpenAdhkarCategory(catId)
              }
            },
            extraAction = null,
          )
        }

        if (quranItems.isNotEmpty()) {
          HorizontalDivider(
            color = extended.cardBorder.copy(alpha = 0.55f),
            modifier = Modifier.padding(vertical = 6.dp),
          )
          SectionLabel("القرآن")
          quranItems.forEach { item ->
            SheetTaskRow(
              item = item,
              onToggle = { checked -> onToggleTask(item.id, checked) },
              onOpenTarget = {
                val targetPage = item.targetPage ?: khatmahStartPage.coerceIn(1, 604)
                onDismiss()
                onOpenWirdPage(targetPage)
              },
              extraAction = {
                TextButton(
                  onClick = { showReachedPageDialog = true },
                  modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("sheet_wird_reached_page_button"),
                ) {
                  Text("وصلت إلى صفحة...", style = MaterialTheme.typography.labelSmall)
                }
              },
            )
          }
        }
      }

      // Primary Done button
      Button(
        onClick = onDoneClick,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 48.dp)
          .testTag("daily_tasks_sheet_done_button"),
      ) {
        Text("تم", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
      }
    }
  }

  if (showEditDialog) {
    SheetEditOptionalTasksDialog(
      enabledOptionalIds = summary.enabledOptionalIds,
      isKhatmahWirdActive = summary.isKhatmahWirdActive,
      onToggleOptional = onToggleOptionalTask,
      onAddOrEditKhatmahWird = {
        showEditDialog = false
        onDismiss()
        if (summary.isKhatmahWirdActive) onOpenKhatmahScreen() else onOpenKhatmahWizard()
      },
      onDismiss = { showEditDialog = false },
    )
  }

  if (showReachedPageDialog) {
    ReachedPageDialog(
      minPage = khatmahStartPage.coerceIn(1, 604),
      currentPage = summary.khatmahWirdFirstUnreadPage ?: khatmahStartPage.coerceIn(1, 604),
      onDismiss = { showReachedPageDialog = false },
      onConfirm = { page ->
        onSetKhatmahReachedPage(page)
        showReachedPageDialog = false
      },
    )
  }
}

@Composable
private fun SectionLabel(text: String) {
  Text(
    text = text,
    style = MaterialTheme.typography.labelLarge,
    fontWeight = FontWeight.Bold,
    color = MaterialTheme.colorScheme.primary,
    modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
  )
}

@Composable
private fun SheetTaskRow(
  item: DailyTaskUiItem,
  onToggle: (Boolean) -> Unit,
  onOpenTarget: () -> Unit,
  extraAction: (@Composable () -> Unit)?,
) {
  val extended = LocalAzkarColors.current
  val primary = MaterialTheme.colorScheme.primary
  val hasTarget = item.kind == DailyTaskKind.ADHKAR || item.kind == DailyTaskKind.DAILY_WIRD

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .alpha(if (item.isEnabled) 1f else 0.55f),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(min = 48.dp)
        .clip(RoundedCornerShape(10.dp))
        .clickable(
          enabled = hasTarget || item.isEnabled,
          onClick = {
            if (hasTarget) {
              onOpenTarget()
            } else if (item.isEnabled) {
              onToggle(!item.isCompleted)
            }
          },
        )
        .padding(vertical = 2.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Checkbox(
        checked = item.isCompleted,
        onCheckedChange = if (item.isEnabled) onToggle else null,
        enabled = item.isEnabled,
        colors = CheckboxDefaults.colors(
          checkedColor = primary,
          uncheckedColor = extended.mutedText,
        ),
        modifier = Modifier
          .size(48.dp)
          .testTag("sheet_task_checkbox_${item.id}"),
      )
      Column(
        modifier = Modifier
          .weight(1f)
          .padding(horizontal = 4.dp),
      ) {
        Text(
          text = item.titleAr,
          style = MaterialTheme.typography.bodyMedium,
          fontWeight = if (item.isCompleted) FontWeight.Normal else FontWeight.SemiBold,
          color = if (item.isCompleted) extended.mutedText else MaterialTheme.colorScheme.onSurface,
          textDecoration = if (item.isCompleted) TextDecoration.LineThrough else TextDecoration.None,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        item.subtitleAr?.let { sub ->
          Text(
            text = sub,
            style = MaterialTheme.typography.labelSmall,
            color = if (item.isCompletedAutomatically) primary else extended.mutedText,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
      if (extraAction != null) {
        extraAction()
      }
    }
  }
}

@Composable
private fun SheetEditOptionalTasksDialog(
  enabledOptionalIds: Set<String>,
  isKhatmahWirdActive: Boolean,
  onToggleOptional: (String, Boolean) -> Unit,
  onAddOrEditKhatmahWird: () -> Unit,
  onDismiss: () -> Unit,
) {
  val adhkarOptional = remember {
    DailyTasksLogic.optionalTasks.filter { it.kind == DailyTaskKind.ADHKAR }
  }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("تعديل المهام الاختيارية") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = "المهام المخفية تُستبعد من إجمالي المهام اليومية.",
          style = MaterialTheme.typography.bodySmall,
          color = LocalAzkarColors.current.mutedText,
        )
        adhkarOptional.forEach { def ->
          val enabled = def.id in enabledOptionalIds
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(def.titleAr, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Switch(
              checked = enabled,
              onCheckedChange = { checked -> onToggleOptional(def.id, checked) },
              modifier = Modifier.testTag("sheet_optional_switch_${def.id}"),
            )
          }
        }
        HorizontalDivider()
        Surface(
          onClick = onAddOrEditKhatmahWird,
          shape = RoundedCornerShape(12.dp),
          color = LocalAzkarColors.current.softPrimaryContainer,
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag("sheet_add_wird_button"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(Icons.Rounded.Add, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(
              text = if (isKhatmahWirdActive) "إدارة الختمة والورد اليومي" else "إضافة ورد (بدء ختمة)",
              style = MaterialTheme.typography.bodyMedium,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.primary,
            )
          }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) { Text("تم") }
    },
  )
}
