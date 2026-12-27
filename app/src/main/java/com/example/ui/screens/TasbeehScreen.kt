package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import com.example.util.KhatmahPlanner
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.AppSettings
import com.example.model.DefaultTasbeehPresets
import com.example.model.TasbeehState
import com.example.ui.components.ArabesqueHeaderBackground
import com.example.ui.theme.LocalAzkarColors
import com.example.ui.theme.fontFamilyForDhikrChoice

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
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
  onBack: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  if (onBack != null) {
    BackHandler(onBack = onBack)
  }
  val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
  var showResetDialog by rememberSaveable { mutableStateOf(false) }
  var showCustomTargetDialog by rememberSaveable { mutableStateOf(false) }
  var showOptionsSheet by rememberSaveable { mutableStateOf(false) }
  var customTargetInput by rememberSaveable { mutableStateOf("100") }

  val targetOptions = listOf(33, 100, 500, 1000, 0)
  val isPresetTarget = tasbeehState.target in targetOptions

  val dhikrFontFamily = fontFamilyForDhikrChoice(settings.dhikrFontChoice)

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
    val parsedTarget = KhatmahPlanner.parseStrictIntInRange(customTargetInput, 1, 99_999)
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
          isError = customTargetInput.isNotEmpty() && parsedTarget == null,
          supportingText = if (customTargetInput.isNotEmpty() && parsedTarget == null) {
            { Text("أدخل رقمًا بين ١ و٩٩٩٩٩") }
          } else {
            null
          },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          modifier = Modifier.fillMaxWidth(),
        )
      },
      confirmButton = {
        Button(
          enabled = parsedTarget != null,
          onClick = {
            if (parsedTarget != null) {
              onSelectTarget(parsedTarget)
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

  if (showOptionsSheet) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
      onDismissRequest = { showOptionsSheet = false },
      sheetState = sheetState,
      containerColor = MaterialTheme.colorScheme.surface,
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp)
          .padding(bottom = 24.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "اختيار الذكر والهدف",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
          )
          TextButton(onClick = { showOptionsSheet = false }) {
            Text("إغلاق")
          }
        }
        Spacer(modifier = Modifier.height(8.dp))
        HorizontalDivider(color = LocalAzkarColors.current.cardBorder)
        Spacer(modifier = Modifier.height(14.dp))

        Text(
          text = "الأذكار",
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
              onClick = {
                onSelectPreset(preset.id)
                if (!preset.isCustom) {
                  showOptionsSheet = false
                }
              },
              label = {
                Text(
                  text = preset.text,
                  fontFamily = if (!preset.isCustom) dhikrFontFamily else null,
                )
              },
              colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                selectedLabelColor = MaterialTheme.colorScheme.primary,
              ),
              modifier = Modifier.testTag("tasbeeh_preset_${preset.id}"),
            )
          }
        }

        if (tasbeehState.selectedPresetId == "custom") {
          Spacer(modifier = Modifier.height(12.dp))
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

        Spacer(modifier = Modifier.height(18.dp))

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
              onClick = {
                onSelectTarget(targetVal)
                showOptionsSheet = false
              },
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

        Spacer(modifier = Modifier.height(18.dp))
        Button(
          onClick = { showOptionsSheet = false },
          modifier = Modifier
            .fillMaxWidth()
            .height(50.dp),
          shape = RoundedCornerShape(14.dp),
        ) {
          Text("تم — العودة للتسبيح")
        }
      }
    }
  }

  BoxWithConstraints(
    modifier = modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background)
      .navigationBarsPadding(),
    contentAlignment = Alignment.TopCenter,
  ) {
    val isWideOrLandscape = maxWidth >= 680.dp || (maxWidth >= 520.dp && maxHeight < 640.dp)
    val contentMaxWidth = if (isWideOrLandscape) 1040.dp else 640.dp

    val statsRow: @Composable (Modifier) -> Unit = { statsModifier ->
      Row(
        modifier = statsModifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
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
    }

    val optionsStrip: @Composable (Modifier) -> Unit = { stripModifier ->
      Card(
        onClick = { showOptionsSheet = true },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
        modifier = stripModifier
          .fillMaxWidth()
          .pointerInput(Unit) {
            detectVerticalDragGestures { _, dragAmount ->
              if (dragAmount > 16f || dragAmount < -16f) {
                showOptionsSheet = true
              }
            }
          }
          .testTag("tasbeeh_options_strip"),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = Icons.Rounded.Tune,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp),
          )
          Spacer(modifier = Modifier.width(10.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "الأذكار والهدف",
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = "الهدف: ${if (tasbeehState.target > 0) tasbeehState.target else "مفتوح"} • اضغط أو اسحب للتغيير",
              style = MaterialTheme.typography.bodySmall,
              color = LocalAzkarColors.current.mutedText,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          Icon(
            imageVector = Icons.Rounded.KeyboardArrowDown,
            contentDescription = "فتح قائمة الأذكار",
            tint = MaterialTheme.colorScheme.primary,
          )
        }
      }
    }

    val tapPadCard: @Composable (Modifier, Boolean) -> Unit = { padModifier, alignBottomForThumb ->
      Card(
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomStart = 20.dp, bottomEnd = 20.dp),
        colors = CardDefaults.cardColors(
          containerColor = MaterialTheme.colorScheme.surface,
        ),
        border = BorderStroke(1.dp, LocalAzkarColors.current.cardBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = padModifier
          .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomStart = 20.dp, bottomEnd = 20.dp))
          .clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = androidx.compose.material3.ripple(),
            role = Role.Button,
            onClick = onTap,
          )
          .testTag("tasbeeh_thumb_pad"),
      ) {
        BoxWithConstraints(
          modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        ) {
          val availableForCircle = minOf(maxHeight - 84.dp, maxWidth - 36.dp)
          val circleSize = availableForCircle.coerceIn(104.dp, 212.dp)
          val showHelperText = maxHeight >= 220.dp

          FilledTonalIconButton(
            onClick = { showResetDialog = true },
            modifier = Modifier
              .align(Alignment.TopEnd)
              .size(48.dp)
              .testTag("tasbeeh_reset_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Refresh,
              contentDescription = "تصفير الجلسة",
            )
          }

          if (tasbeehState.target > 0 && tasbeehState.sessionCount >= tasbeehState.target) {
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = LocalAzkarColors.current.accent.copy(alpha = 0.2f),
              modifier = Modifier
                .align(Alignment.TopStart)
                .padding(end = 56.dp),
            ) {
              Text(
                text = "أتممت الهدف (${tasbeehState.target}) ✓",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
              )
            }
          }

          Column(
            modifier = Modifier
              .align(if (alignBottomForThumb) Alignment.BottomCenter else Alignment.Center)
              .padding(top = if (alignBottomForThumb) 36.dp else 44.dp, bottom = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            TasbeehTapCircle(
              count = tasbeehState.sessionCount,
              target = tasbeehState.target,
              circleSize = circleSize,
              onClick = onTap,
            )
            if (showHelperText) {
              Spacer(modifier = Modifier.height(8.dp))
              Text(
                text = "اضغط في أي مكان بهذه المساحة للتسبيح",
                style = MaterialTheme.typography.bodySmall,
                color = LocalAzkarColors.current.mutedText,
                textAlign = TextAlign.Center,
              )
            }
          }
        }
      }
    }

    Column(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = contentMaxWidth),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      // Compact Header
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp)),
      ) {
        ArabesqueHeaderBackground(modifier = Modifier.matchParentSize())
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .padding(
              top = statusBarTop + 14.dp,
              bottom = 16.dp,
              start = 20.dp,
              end = 20.dp,
            ),
        ) {
          if (onBack != null) {
            Surface(
              onClick = onBack,
              shape = CircleShape,
              color = Color.White.copy(alpha = 0.16f),
              modifier = Modifier
                .align(Alignment.TopStart)
                .size(48.dp)
                .testTag("tasbeeh_back_button"),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                  contentDescription = "رجوع",
                  tint = Color.White,
                )
              }
            }
          }

          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = if (onBack != null) 54.dp else 0.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Text(
              text = "السبحة الإلكترونية",
              style = MaterialTheme.typography.titleLarge,
              color = Color.White,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text = activeLabel,
              fontFamily = dhikrFontFamily,
              fontSize = 23.sp,
              color = LocalAzkarColors.current.accent,
              textAlign = TextAlign.Center,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(12.dp))

      if (isWideOrLandscape) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .weight(1f)
            .padding(horizontal = 16.dp)
            .padding(bottom = 14.dp),
          horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
          Column(
            modifier = Modifier
              .weight(0.45f)
              .fillMaxHeight()
              .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            statsRow(Modifier)
            optionsStrip(Modifier)
          }

          tapPadCard(
            Modifier
              .weight(0.55f)
              .fillMaxHeight(),
            false,
          )
        }
      } else {
        statsRow(Modifier.padding(horizontal = 16.dp))
        Spacer(modifier = Modifier.height(10.dp))
        optionsStrip(Modifier.padding(horizontal = 16.dp))
        Spacer(modifier = Modifier.height(10.dp))
        tapPadCard(
          Modifier
            .fillMaxWidth()
            .weight(1f)
            .padding(horizontal = 14.dp)
            .padding(bottom = 12.dp),
          true,
        )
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
        .padding(vertical = 8.dp, horizontal = 6.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(
        text = title,
        style = MaterialTheme.typography.bodySmall,
        color = LocalAzkarColors.current.mutedText,
      )
      Spacer(modifier = Modifier.height(2.dp))
      Text(
        text = value,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
      )
    }
  }
}

@Composable
private fun TasbeehTapCircle(
  count: Int,
  target: Int,
  circleSize: androidx.compose.ui.unit.Dp,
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
      .size(circleSize)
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
    Box(
      modifier = Modifier
        .fillMaxSize()
        .drawWithCache {
          val stroke = Stroke(width = 10.dp.toPx(), cap = StrokeCap.Round)
          val inset = stroke.width / 2f + 4.dp.toPx()
          val topLeft = Offset(inset, inset)
          val arcSize = Size(this.size.width - inset * 2, this.size.height - inset * 2)
          val activeColor = if (targetReached) accent else primary

          onDrawBehind {
            drawArc(
              color = trackColor,
              startAngle = 0f,
              sweepAngle = 360f,
              useCenter = false,
              topLeft = topLeft,
              size = arcSize,
              style = stroke,
            )

            drawArc(
              color = activeColor,
              startAngle = -90f,
              sweepAngle = 360f * animatedProgress,
              useCenter = false,
              topLeft = topLeft,
              size = arcSize,
              style = stroke,
            )
          }
        },
    )

    Surface(
      shape = CircleShape,
      color = if (targetReached) accent.copy(alpha = 0.16f) else primary.copy(alpha = 0.08f),
      modifier = Modifier.size(circleSize - 34.dp),
    ) {
      Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Text(
          text = count.toString(),
          fontSize = if (circleSize < 140.dp) 32.sp else 44.sp,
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
