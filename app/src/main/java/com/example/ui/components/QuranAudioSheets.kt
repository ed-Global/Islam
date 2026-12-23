package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.BookmarkRemove
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.QuranAudioLogic
import com.example.audio.SleepTimerMath
import com.example.model.AudioPlayerUiState
import com.example.model.QuranVerse
import com.example.model.toArabicIndicDigits
import com.example.model.DhikrFontChoice
import com.example.ui.theme.AzkarDimens
import com.example.ui.theme.LocalAzkarColors
import com.example.ui.theme.fontFamilyForQuranChoice
import com.example.util.QuranDisplayTextFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AyahActionsBottomSheet(
  surahNameAr: String,
  verse: QuranVerse,
  isBookmarked: Boolean,
  onDismiss: () -> Unit,
  onPlayFromHere: () -> Unit,
  onPlayThisAyahOnly: () -> Unit,
  onOpenRangeRepeat: () -> Unit,
  onOpenTafsir: () -> Unit,
  onCopyAyah: () -> Unit,
  onToggleBookmark: () -> Unit,
  quranFontChoice: DhikrFontChoice = DhikrFontChoice.AMIRI,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val extended = LocalAzkarColors.current
  val primary = MaterialTheme.colorScheme.primary
  val gold = extended.gold

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surface,
    modifier = Modifier.testTag("ayah_actions_bottom_sheet"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp)
        .padding(bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text(
        text = "سورة $surahNameAr • الآية ${toArabicIndicDigits(verse.id)}",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = primary,
      )

      Surface(
        shape = RoundedCornerShape(16.dp),
        color = extended.softPrimaryContainer,
        border = BorderStroke(AzkarDimens.BorderWidth, extended.cardBorder),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          text = "${QuranDisplayTextFormatter.formatForQuranDisplay(verse.text, quranFontChoice)} ﴿${toArabicIndicDigits(verse.id)}﴾",
          fontFamily = fontFamilyForQuranChoice(quranFontChoice),
          fontSize = 18.sp,
          lineHeight = 32.sp,
          maxLines = 3,
          overflow = TextOverflow.Ellipsis,
          color = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.padding(12.dp),
        )
      }

      AyahActionRow(
        icon = Icons.Rounded.PlayArrow,
        title = "استمع من هذه الآية",
        subtitle = "يبدأ التشغيل من هذه الآية ويستمر لباقي السورة",
        accentColor = primary,
        testTag = "ayah_action_play_from_here",
        onClick = onPlayFromHere,
      )

      AyahActionRow(
        icon = Icons.Rounded.GraphicEq,
        title = "استمع لهذه الآية فقط",
        subtitle = "تشغيل الآية الحالية ثم التوقف تلقائيًا",
        accentColor = gold,
        testTag = "ayah_action_play_single",
        onClick = onPlayThisAyahOnly,
      )

      AyahActionRow(
        icon = Icons.Rounded.Repeat,
        title = "تكرار نطاق",
        subtitle = "اختر آية البداية والنهاية وعدد مرات التكرار للحفظ",
        accentColor = gold,
        testTag = "ayah_action_range_repeat",
        onClick = onOpenRangeRepeat,
      )

      HorizontalDivider(color = extended.cardBorder.copy(alpha = 0.7f))

      AyahActionRow(
        icon = Icons.AutoMirrored.Rounded.MenuBook,
        title = "التفسير",
        subtitle = "عرض تفسير الآية الميسر",
        accentColor = primary,
        testTag = "ayah_action_tafsir",
        onClick = onOpenTafsir,
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedButton(
          onClick = onCopyAyah,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier
            .weight(1f)
            .heightIn(min = 48.dp)
            .testTag("ayah_action_copy"),
        ) {
          Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("نسخ الآية")
        }

        OutlinedButton(
          onClick = onToggleBookmark,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier
            .weight(1f)
            .heightIn(min = 48.dp)
            .testTag("ayah_action_bookmark"),
        ) {
          Icon(
            imageVector = if (isBookmarked) Icons.Rounded.BookmarkRemove else Icons.Rounded.BookmarkAdd,
            contentDescription = null,
            tint = if (isBookmarked) gold else primary,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(if (isBookmarked) "إزالة العلامة" else "إضافة علامة")
        }
      }
    }
  }
}

@Composable
private fun AyahActionRow(
  icon: ImageVector,
  title: String,
  subtitle: String,
  accentColor: androidx.compose.ui.graphics.Color,
  testTag: String,
  onClick: () -> Unit,
) {
  val extended = LocalAzkarColors.current
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(AzkarDimens.BorderWidth, extended.cardBorder),
    modifier = Modifier
      .fillMaxWidth()
      .heightIn(min = 56.dp)
      .testTag(testTag),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 14.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = accentColor,
        modifier = Modifier.size(22.dp),
      )
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = title,
          style = MaterialTheme.typography.bodyLarge,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = extended.mutedText,
        )
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AyahRangeRepeatBottomSheet(
  surahNameAr: String,
  totalVerses: Int,
  initialStartAyah: Int,
  onDismiss: () -> Unit,
  onStartRangeRepeat: (startAyah: Int, endAyah: Int, repeatCount: Int) -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val extended = LocalAzkarColors.current
  val primary = MaterialTheme.colorScheme.primary
  val gold = extended.gold
  val maxV = totalVerses.coerceAtLeast(1)
  var startAyah by rememberSaveable(surahNameAr, initialStartAyah) {
    mutableIntStateOf(initialStartAyah.coerceIn(1, maxV))
  }
  var endAyah by rememberSaveable(surahNameAr, initialStartAyah) {
    mutableIntStateOf((initialStartAyah + 2).coerceIn(startAyah, maxV))
  }
  var selectedRepeat by rememberSaveable { mutableIntStateOf(3) } // 0 = infinite ("مفتوح")
  val repeatOptions = listOf(3, 5, 10, QuranAudioLogic.REPEAT_INFINITE)

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surface,
    modifier = Modifier.testTag("ayah_range_repeat_sheet"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp)
        .padding(bottom = 26.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Column {
        Text(
          text = "تكرار نطاق من الآيات",
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = "سورة $surahNameAr • اختر آية البداية والنهاية وعدد مرات التكرار",
          style = MaterialTheme.typography.bodySmall,
          color = extended.mutedText,
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        AyahNumberStepperCard(
          label = "من آية",
          value = startAyah,
          canDecrease = startAyah > 1,
          canIncrease = startAyah < maxV,
          onDecrease = {
            startAyah = (startAyah - 1).coerceAtLeast(1)
          },
          onIncrease = {
            val next = (startAyah + 1).coerceAtMost(maxV)
            startAyah = next
            if (endAyah < next) endAyah = next
          },
          modifier = Modifier.weight(1f),
        )
        AyahNumberStepperCard(
          label = "إلى آية",
          value = endAyah,
          canDecrease = endAyah > startAyah,
          canIncrease = endAyah < maxV,
          onDecrease = {
            endAyah = (endAyah - 1).coerceAtLeast(startAyah)
          },
          onIncrease = {
            endAyah = (endAyah + 1).coerceAtMost(maxV)
          },
          modifier = Modifier.weight(1f),
        )
      }

      Text(
        text = "عدد مرات التكرار",
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
      )
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        repeatOptions.forEach { count ->
          val label = if (count == QuranAudioLogic.REPEAT_INFINITE) {
            "مفتوح"
          } else {
            "${toArabicIndicDigits(count)} مرات"
          }
          FilterChip(
            selected = selectedRepeat == count,
            onClick = { selectedRepeat = count },
            label = { Text(label) },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = gold.copy(alpha = 0.2f),
              selectedLabelColor = gold,
            ),
            modifier = Modifier
              .heightIn(min = 48.dp)
              .testTag("range_repeat_chip_$count"),
          )
        }
      }

      Button(
        onClick = {
          onStartRangeRepeat(startAyah, endAyah, selectedRepeat)
          onDismiss()
        },
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 52.dp)
          .testTag("range_repeat_start_button"),
      ) {
        Icon(Icons.Rounded.Repeat, contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(8.dp))
        val repText = if (selectedRepeat == QuranAudioLogic.REPEAT_INFINITE) "مفتوح" else "${toArabicIndicDigits(selectedRepeat)}×"
        Text("ابدأ التكرار (${toArabicIndicDigits(startAyah)}–${toArabicIndicDigits(endAyah)} • $repText)")
      }
    }
  }
}

@Composable
private fun AyahNumberStepperCard(
  label: String,
  value: Int,
  canDecrease: Boolean,
  canIncrease: Boolean,
  onDecrease: () -> Unit,
  onIncrease: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val extended = LocalAzkarColors.current
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = extended.softPrimaryContainer,
    border = BorderStroke(AzkarDimens.BorderWidth, extended.cardBorder),
    modifier = modifier,
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
    ) {
      Text(label, style = MaterialTheme.typography.labelMedium, color = extended.mutedText)
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth(),
      ) {
        IconButton(
          onClick = onDecrease,
          enabled = canDecrease,
          modifier = Modifier.size(48.dp),
        ) {
          Icon(Icons.Rounded.Remove, contentDescription = "إنقاص")
        }
        Text(
          text = toArabicIndicDigits(value),
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onSurface,
        )
        IconButton(
          onClick = onIncrease,
          enabled = canIncrease,
          modifier = Modifier.size(48.dp),
        ) {
          Icon(Icons.Rounded.Add, contentDescription = "زيادة")
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SleepTimerBottomSheet(
  audioState: AudioPlayerUiState,
  onDismiss: () -> Unit,
  onStartMinutes: (Int) -> Unit,
  onStartUntilSurahEnd: () -> Unit,
  onAddFiveMinutes: () -> Unit,
  onCancelTimer: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val extended = LocalAzkarColors.current
  val primary = MaterialTheme.colorScheme.primary
  val gold = extended.gold

  var inputText by rememberSaveable { mutableStateOf("30") }
  var validationError by rememberSaveable { mutableStateOf<String?>(null) }
  var selectedUntilEnd by rememberSaveable { mutableStateOf(false) }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surface,
    modifier = Modifier.testTag("sleep_timer_sheet"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp)
        .padding(bottom = 26.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(Icons.Rounded.Bedtime, contentDescription = null, tint = gold)
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "مؤقت النوم",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = "ينخفض الصوت تدريجيًا خلال آخر ١٥ ثانية ثم يتوقف التشغيل",
            style = MaterialTheme.typography.bodySmall,
            color = extended.mutedText,
          )
        }
      }

      if (audioState.isSleepTimerActive) {
        SleepTimerStatusBar(
          audioState = audioState,
          onAddFiveMinutes = onAddFiveMinutes,
          onCancelTimer = {
            onCancelTimer()
            onDismiss()
          },
        )
      }

      OutlinedTextField(
        value = inputText,
        onValueChange = {
          inputText = it
          selectedUntilEnd = false
          validationError = null
        },
        label = { Text("المدة بالدقائق (١ - ٩٩٩)") },
        singleLine = true,
        isError = validationError != null,
        supportingText = validationError?.let { err -> { Text(err) } },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
          focusedBorderColor = gold,
          unfocusedBorderColor = extended.cardBorder,
        ),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("sleep_timer_minutes_input"),
      )

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        listOf(15, 30, 45, 60).forEach { min ->
          val isSelected = !selectedUntilEnd && SleepTimerMath.validateMinutes(inputText) == min
          FilterChip(
            selected = isSelected,
            onClick = {
              inputText = min.toString()
              selectedUntilEnd = false
              validationError = null
            },
            label = { Text("${toArabicIndicDigits(min)} د") },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = gold.copy(alpha = 0.2f),
              selectedLabelColor = gold,
            ),
            modifier = Modifier
              .heightIn(min = 48.dp)
              .testTag("sleep_timer_chip_$min"),
          )
        }

        FilterChip(
          selected = selectedUntilEnd,
          onClick = {
            selectedUntilEnd = true
            validationError = null
          },
          label = { Text("حتى نهاية السورة الحالية") },
          colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = primary.copy(alpha = 0.18f),
            selectedLabelColor = primary,
          ),
          modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag("sleep_timer_until_surah_end_chip"),
        )
      }

      Button(
        onClick = {
          if (selectedUntilEnd) {
            onStartUntilSurahEnd()
            onDismiss()
          } else {
            val validMin = SleepTimerMath.validateMinutes(inputText)
            if (validMin == null) {
              validationError = "أدخل رقمًا صحيحًا بين ١ و ٩٩٩ دقيقة"
            } else {
              onStartMinutes(validMin)
              onDismiss()
            }
          }
        },
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 52.dp)
          .testTag("sleep_timer_start_button"),
      ) {
        Text("ابدأ")
      }
    }
  }
}

@Composable
fun SleepTimerStatusBar(
  audioState: AudioPlayerUiState,
  onAddFiveMinutes: () -> Unit,
  onCancelTimer: () -> Unit,
  modifier: Modifier = Modifier,
) {
  if (!audioState.isSleepTimerActive) return
  val extended = LocalAzkarColors.current
  val gold = extended.gold
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = extended.goldContainer,
    border = BorderStroke(1.dp, gold.copy(alpha = 0.45f)),
    modifier = modifier
      .fillMaxWidth()
      .testTag("sleep_timer_active_banner"),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Icon(
        imageVector = Icons.Rounded.Bedtime,
        contentDescription = null,
        tint = gold,
        modifier = Modifier.size(18.dp),
      )
      Text(
        text = if (audioState.sleepTimerUntilSurahEnd) {
          "النوم: عند نهاية السورة"
        } else {
          "النوم: ${SleepTimerMath.formatCountdownClock(audioState.sleepTimerRemainingSec)}"
        },
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
      )
      if (!audioState.sleepTimerUntilSurahEnd) {
        FilledTonalButton(
          onClick = onAddFiveMinutes,
          shape = RoundedCornerShape(10.dp),
          contentPadding = PaddingValues(horizontal = 8.dp),
          modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag("sleep_timer_add_5_button"),
        ) {
          Text("إضافة ٥ دقايق", fontSize = 11.sp, maxLines = 1)
        }
      }
      TextButton(
        onClick = onCancelTimer,
        modifier = Modifier
          .heightIn(min = 48.dp)
          .testTag("sleep_timer_cancel_button"),
      ) {
        Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(2.dp))
        Text("إلغاء", fontSize = 11.sp, maxLines = 1)
      }
    }
  }
}
