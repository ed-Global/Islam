package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.DailyTaskKind
import com.example.model.DailyTaskUiItem
import com.example.model.DailyTasksLogic
import com.example.model.DailyTasksSummary
import com.example.model.toArabicIndicDigits
import com.example.ui.theme.LocalAzkarColors
import kotlin.math.roundToInt

@Composable
fun DailyTasksCard(
  summary: DailyTasksSummary,
  onToggleTask: (taskId: String, checked: Boolean) -> Unit,
  onOpenAdhkarCategory: (String) -> Unit,
  onOpenDailyWird: () -> Unit,
  onToggleOptionalTask: (taskId: String, enabled: Boolean) -> Unit,
  onChangeDailyWirdPages: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  val extended = LocalAzkarColors.current
  val primary = MaterialTheme.colorScheme.primary
  var showEditDialog by remember { mutableStateOf(false) }

  val animatedProgress by animateFloatAsState(
    targetValue = summary.progressFraction,
    label = "daily_tasks_progress",
  )

  if (showEditDialog) {
    EditDailyTasksDialog(
      enabledOptionalIds = summary.enabledOptionalIds,
      dailyWirdPages = summary.dailyWirdPages,
      onToggleOptional = onToggleOptionalTask,
      onChangeWirdPages = onChangeDailyWirdPages,
      onDismiss = { showEditDialog = false },
    )
  }

  Card(
    shape = MaterialTheme.shapes.large,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, extended.cardBorder),
    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    modifier = modifier
      .fillMaxWidth()
      .testTag("home_daily_tasks_card"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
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
        Spacer(modifier = Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "مهام اليوم",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = "${toArabicIndicDigits(summary.completedCount)} من ${toArabicIndicDigits(summary.totalCount)} • تبدأ من الفجر",
            style = MaterialTheme.typography.bodySmall,
            color = extended.mutedText,
          )
        }
        IconButton(
          onClick = { showEditDialog = true },
          modifier = Modifier
            .size(48.dp)
            .testTag("daily_tasks_edit_button"),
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
          .testTag("daily_tasks_progress_bar"),
      )

      Column(modifier = Modifier.fillMaxWidth()) {
        summary.items.forEachIndexed { index, item ->
          DailyTaskRow(
            item = item,
            onToggle = { checked -> onToggleTask(item.id, checked) },
            onOpenTarget = {
              when (item.kind) {
                DailyTaskKind.ADHKAR -> item.adhkarCategoryId?.let(onOpenAdhkarCategory)
                DailyTaskKind.DAILY_WIRD -> onOpenDailyWird()
                DailyTaskKind.PRAYER -> if (item.isEnabled) onToggleTask(item.id, !item.isCompleted)
              }
            },
          )
          if (index < summary.items.lastIndex) {
            HorizontalDivider(
              color = extended.cardBorder.copy(alpha = 0.45f),
              modifier = Modifier.padding(horizontal = 4.dp),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun DailyTaskRow(
  item: DailyTaskUiItem,
  onToggle: (Boolean) -> Unit,
  onOpenTarget: () -> Unit,
) {
  val extended = LocalAzkarColors.current
  val primary = MaterialTheme.colorScheme.primary
  val rowAlpha = if (item.isEnabled) 1f else 0.48f

  Row(
    modifier = Modifier
      .fillMaxWidth()
      .heightIn(min = 48.dp)
      .alpha(rowAlpha)
      .clip(RoundedCornerShape(12.dp))
      .clickable(
        enabled = item.isEnabled || item.kind != DailyTaskKind.PRAYER,
        onClick = onOpenTarget,
      )
      .padding(horizontal = 2.dp, vertical = 2.dp)
      .testTag("daily_task_row_${item.id}"),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Checkbox(
      checked = item.isCompleted,
      onCheckedChange = { checked -> onToggle(checked) },
      enabled = item.isEnabled,
      colors = CheckboxDefaults.colors(
        checkedColor = primary,
        uncheckedColor = extended.mutedText,
      ),
      modifier = Modifier
        .size(48.dp)
        .testTag("daily_task_check_${item.id}"),
    )

    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = item.titleAr,
        style = MaterialTheme.typography.bodyLarge,
        fontWeight = if (item.isCompleted) FontWeight.Medium else FontWeight.SemiBold,
        color = if (item.isCompleted) extended.mutedText else MaterialTheme.colorScheme.onSurface,
        textDecoration = if (item.isCompleted) TextDecoration.LineThrough else TextDecoration.None,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      if (!item.subtitleAr.isNullOrBlank()) {
        Text(
          text = item.subtitleAr,
          style = MaterialTheme.typography.labelSmall,
          color = if (item.isCompletedAutomatically) primary else extended.mutedText,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@Composable
private fun EditDailyTasksDialog(
  enabledOptionalIds: Set<String>,
  dailyWirdPages: Int,
  onToggleOptional: (String, Boolean) -> Unit,
  onChangeWirdPages: (Int) -> Unit,
  onDismiss: () -> Unit,
) {
  val extended = LocalAzkarColors.current
  val isWirdEnabled = DailyTasksLogic.TASK_DAILY_WIRD in enabledOptionalIds

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Text(
        text = "تخصيص مهام اليوم",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
      )
    },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(
          text = "الصلوات الخمس وأذكار الصباح والمساء مهام أساسية يومية. يمكنك إظهار أو إخفاء المهام الاختيارية التالية:",
          style = MaterialTheme.typography.bodySmall,
          color = extended.mutedText,
        )

        DailyTasksLogic.optionalTasks.forEach { def ->
          val enabled = def.id in enabledOptionalIds
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = def.titleAr,
              style = MaterialTheme.typography.bodyMedium,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.weight(1f),
            )
            Switch(
              checked = enabled,
              onCheckedChange = { onToggleOptional(def.id, it) },
              modifier = Modifier.testTag("daily_tasks_optional_switch_${def.id}"),
            )
          }
        }

        if (isWirdEnabled) {
          HorizontalDivider(color = extended.cardBorder)
          Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = "عدد صفحات الورد اليومي",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
              )
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                FilledTonalIconButton(
                  onClick = { onChangeWirdPages((dailyWirdPages - 1).coerceAtLeast(1)) },
                  modifier = Modifier.size(48.dp),
                ) {
                  Icon(Icons.Rounded.Remove, contentDescription = "إنقاص الصفحات")
                }
                Text(
                  text = "${toArabicIndicDigits(dailyWirdPages)}",
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.Bold,
                  color = MaterialTheme.colorScheme.primary,
                )
                FilledTonalIconButton(
                  onClick = { onChangeWirdPages((dailyWirdPages + 1).coerceAtMost(60)) },
                  modifier = Modifier.size(48.dp),
                ) {
                  Icon(Icons.Rounded.Add, contentDescription = "زيادة الصفحات")
                }
              }
            }
            Slider(
              value = dailyWirdPages.toFloat(),
              onValueChange = { onChangeWirdPages(it.roundToInt().coerceIn(1, 60)) },
              valueRange = 1f..60f,
              modifier = Modifier
                .fillMaxWidth()
                .testTag("daily_tasks_wird_pages_slider"),
            )
          }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) {
        Text("تم")
      }
    },
  )
}
