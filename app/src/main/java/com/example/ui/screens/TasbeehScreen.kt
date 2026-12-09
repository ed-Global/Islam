package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.AppSettings
import com.example.model.DefaultTasbeehPresets
import com.example.model.DhikrFontChoice
import com.example.model.TasbeehState
import com.example.ui.components.ArabesqueHeaderBackground
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.CairoFontFamily
import com.example.ui.theme.LocalAzkarColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TasbeehScreen(
  tasbeehState: TasbeehState,
  activeLabel: String,
  settings: AppSettings,
  onTap: () -> Unit,
  onSelectPreset: (String) -> Unit,
  onUpdateCustomText: (String) -> Unit,
  onSelectTarget: (Int) -> Unit,
  onResetSession: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
  var showResetDialog by remember { mutableStateOf(false) }
  var showCustomTargetDialog by remember { mutableStateOf(false) }
  var customTargetInput by remember { mutableStateOf("100") }

  val targetOptions = listOf(33, 100, 500, 1000, 0)
  val isPresetTarget = tasbeehState.target in targetOptions

  val dhikrFontFamily = when (settings.dhikrFontChoice) {
    DhikrFontChoice.AMIRI -> AmiriFontFamily
    DhikrFontChoice.CAIRO -> CairoFontFamily
  }

  if (showResetDialog) {
    AlertDialog(
      onDismissRequest = { showResetDialog = false },
      title = { Text("تصفير عداد الجلسة") },
      text = { Text("هل تريد تصفير عداد التسبيح الحالي؟ سيبقى إجمالي اليوم والإجمالي الكلي محفوظين.") },
      confirmButton = {
        Button(
          onClick = {
            onResetSession()
            showResetDialog = false
          },
          modifier = Modifier.testTag("confirm_reset_tasbeeh"),
        ) {
          Text("نعم، تصفير")
        }
      },
      dismissButton = {
        TextButton(onClick = { showResetDialog = false }) {
          Text("إلغاء")
        }
      },
    )
  }

  if (showCustomTargetDialog) {
    AlertDialog(
      onDismissRequest = { showCustomTargetDialog = false },
      title = { Text("تحديد هدف مخصص") },
      text = {
        OutlinedTextField(
          value = customTargetInput,
          onValueChange = { input ->
            customTargetInput = input.filter { it.isDigit() }.take(5)
          },
          label = { Text("العدد المستهدف") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          modifier = Modifier.fillMaxWidth(),
        )
      },
      confirmButton = {
        Button(
          onClick = {
            val parsed = customTargetInput.toIntOrNull()
            if (parsed != null && parsed > 0) {
              onSelectTarget(parsed)
            }
            showCustomTargetDialog = false
          },
        ) {
          Text("حفظ")
        }
      },
      dismissButton = {
        TextButton(onClick = { showCustomTargetDialog = false }) {
          Text("إلغاء")
        }
      },
    )
  }

  Box(
    modifier = modifier.fillMaxSize(),
    contentAlignment = Alignment.TopCenter,
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 640.dp)
        .verticalScroll(rememberScrollState())
        .padding(bottom = 24.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      // Header
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp)),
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
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Text(
            text = "السبحة الإلكترونية",
            style = MaterialTheme.typography.headlineMedium,
            color = Color.White,
          )
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text = activeLabel,
            fontFamily = dhikrFontFamily,
            fontSize = 24.sp,
            color = LocalAzkarColors.current.accent,
            textAlign = TextAlign.Center,
          )
        }
      }

      Spacer(modifier = Modifier.height(16.dp))

      // Stats Row
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        StatBox(
          title = "الجلسة",
          value = tasbeehState.sessionCount.toString(),
          modifier = Modifier.weight(1f),
        )
        StatBox(
          title = "اليوم",
          value = tasbeehState.todayTotal.toString(),
          modifier = Modifier.weight(1f),
        )
        StatBox(
          title = "الإجمالي",
          value = tasbeehState.lifetimeTotal.toString(),
          modifier = Modifier.weight(1f),
        )
      }

      Spacer(modifier = Modifier.height(24.dp))

      // Big Tap Counter Ring
      TasbeehTapCircle(
        count = tasbeehState.sessionCount,
        target = tasbeehState.target,
        onClick = onTap,
      )

      Spacer(modifier = Modifier.height(18.dp))

      // Reset session button
      OutlinedButton(
        onClick = { showResetDialog = true },
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
          .height(48.dp)
          .testTag("tasbeeh_reset_button"),
        contentPadding = PaddingValues(horizontal = 20.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.Refresh,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text("تصفير الجلسة")
      }

      Spacer(modifier = Modifier.height(22.dp))

      // Presets Card
      Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, LocalAzkarColors.current.cardBorder),
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp),
      ) {
        Column(modifier = Modifier.padding(16.dp)) {
          Text(
            text = "اختر الذكر",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Spacer(modifier = Modifier.height(10.dp))
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            DefaultTasbeehPresets.forEach { preset ->
              val selected = tasbeehState.selectedPresetId == preset.id
              FilterChip(
                selected = selected,
                onClick = { onSelectPreset(preset.id) },
                label = { Text(preset.text) },
                colors = FilterChipDefaults.filterChipColors(
                  selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                  selectedLabelColor = MaterialTheme.colorScheme.primary,
                ),
                modifier = Modifier.testTag("tasbeeh_preset_${preset.id}"),
              )
            }
          }

          if (tasbeehState.selectedPresetId == "custom") {
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
              value = tasbeehState.customText,
              onValueChange = onUpdateCustomText,
              label = { Text("نص الذكر المخصص") },
              singleLine = true,
              modifier = Modifier
                .fillMaxWidth()
                .testTag("tasbeeh_custom_text_input"),
            )
          }

          Spacer(modifier = Modifier.height(16.dp))

          Text(
            text = "الهدف",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Spacer(modifier = Modifier.height(10.dp))
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            targetOptions.forEach { targetVal ->
              val label = if (targetVal == 0) "مفتوح" else targetVal.toString()
              FilterChip(
                selected = tasbeehState.target == targetVal,
                onClick = { onSelectTarget(targetVal) },
                label = { Text(label) },
                colors = FilterChipDefaults.filterChipColors(
                  selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                  selectedLabelColor = MaterialTheme.colorScheme.primary,
                ),
                modifier = Modifier.testTag("tasbeeh_target_$targetVal"),
              )
            }
            FilterChip(
              selected = !isPresetTarget,
              onClick = {
                customTargetInput = if (tasbeehState.target > 0) tasbeehState.target.toString() else "100"
                showCustomTargetDialog = true
              },
              label = {
                Text(if (!isPresetTarget) "مخصص (${tasbeehState.target})" else "رقم مخصص")
              },
              colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                selectedLabelColor = MaterialTheme.colorScheme.primary,
              ),
              modifier = Modifier.testTag("tasbeeh_target_custom"),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun StatBox(
  title: String,
  value: String,
  modifier: Modifier = Modifier,
) {
  Card(
    modifier = modifier,
    shape = MaterialTheme.shapes.medium,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, LocalAzkarColors.current.cardBorder),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(vertical = 12.dp, horizontal = 8.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(
        text = title,
        style = MaterialTheme.typography.bodySmall,
        color = LocalAzkarColors.current.mutedText,
      )
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = value,
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.primary,
      )
    }
  }
}

@Composable
private fun TasbeehTapCircle(
  count: Int,
  target: Int,
  onClick: () -> Unit,
) {
  val interactionSource = remember { MutableInteractionSource() }
  val isPressed by interactionSource.collectIsPressedAsState()
  val scale by animateFloatAsState(
    targetValue = if (isPressed) 0.94f else 1f,
    animationSpec = spring(),
    label = "tasbeeh_scale",
  )

  val progress = if (target > 0) {
    (count.toFloat() / target.toFloat()).coerceIn(0f, 1f)
  } else {
    ((count % 33).toFloat() / 33f)
  }
  val animatedProgress by animateFloatAsState(
    targetValue = progress,
    animationSpec = spring(),
    label = "tasbeeh_ring",
  )

  val primary = MaterialTheme.colorScheme.primary
  val accent = LocalAzkarColors.current.accent
  val trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
  val targetReached = target > 0 && count >= target

  Box(
    modifier = Modifier
      .size(214.dp)
      .scale(scale)
      .clip(CircleShape)
      .clickable(
        interactionSource = interactionSource,
        indication = androidx.compose.material3.ripple(bounded = true),
        role = Role.Button,
        onClick = onClick,
      )
      .testTag("tasbeeh_tap_circle"),
    contentAlignment = Alignment.Center,
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val strokePx = 11.dp.toPx()
      val inset = strokePx / 2f + 4.dp.toPx()
      val arcSize = Size(this.size.width - inset * 2, this.size.height - inset * 2)

      drawArc(
        color = trackColor,
        startAngle = 0f,
        sweepAngle = 360f,
        useCenter = false,
        topLeft = Offset(inset, inset),
        size = arcSize,
        style = Stroke(width = strokePx, cap = StrokeCap.Round),
      )

      drawArc(
        color = if (targetReached) accent else primary,
        startAngle = -90f,
        sweepAngle = 360f * animatedProgress,
        useCenter = false,
        topLeft = Offset(inset, inset),
        size = arcSize,
        style = Stroke(width = strokePx, cap = StrokeCap.Round),
      )
    }

    Surface(
      shape = CircleShape,
      color = if (targetReached) accent.copy(alpha = 0.16f) else primary.copy(alpha = 0.08f),
      modifier = Modifier.size(174.dp),
    ) {
      Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Text(
          text = count.toString(),
          fontSize = 46.sp,
          fontWeight = FontWeight.Bold,
          color = primary,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = if (target > 0) "من $target" else "اضغط للتسبيح",
          style = MaterialTheme.typography.labelLarge,
          color = if (targetReached) primary else LocalAzkarColors.current.mutedText,
        )
      }
    }
  }
}
