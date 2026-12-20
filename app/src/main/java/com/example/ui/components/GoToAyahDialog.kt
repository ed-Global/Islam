package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.SurahSummary
import com.example.model.toArabicIndicDigits
import com.example.ui.theme.LocalAzkarColors
import com.example.util.GoToAyahParser

@Composable
fun GoToAyahDialog(
  surahs: List<SurahSummary>,
  initialSurahId: Int = 1,
  onDismiss: () -> Unit,
  onConfirm: (surahId: Int, ayahId: Int) -> Unit,
) {
  var selectedSurahId by rememberSaveable { mutableIntStateOf(initialSurahId.coerceIn(1, 114)) }
  var surahQuery by rememberSaveable { mutableStateOf("") }
  var ayahInput by rememberSaveable { mutableStateOf("") }

  val selectedSurah = remember(surahs, selectedSurahId) {
    surahs.firstOrNull { it.id == selectedSurahId }
  }
  val maxVerses = remember(surahs, selectedSurahId) {
    GoToAyahParser.verseCountFor(selectedSurahId, surahs)
  }
  val parsedTarget = remember(ayahInput, selectedSurahId, surahs) {
    GoToAyahParser.parse(ayahInput, selectedSurahId, surahs)
  }
  val filteredSurahs = remember(surahs, surahQuery) {
    val q = surahQuery.trim()
    if (q.isEmpty()) {
      val current = surahs.firstOrNull { it.id == selectedSurahId }
      val rest = surahs.filterNot { it.id == selectedSurahId }.take(6)
      listOfNotNull(current) + rest
    } else {
      val qNum = GoToAyahParser.normalizeDigits(q).toIntOrNull()
      surahs.filter { s ->
        s.nameAr.contains(q) || (qNum != null && s.id == qNum)
      }.take(8)
    }
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("اذهب إلى آية") },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 420.dp)
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedTextField(
          value = ayahInput,
          onValueChange = { ayahInput = it },
          label = { Text("رقم الآية أو 2:255") },
          placeholder = { Text("مثال: 2:255 أو ${toArabicIndicDigits(1)}–${toArabicIndicDigits(maxVerses)}") },
          singleLine = true,
          isError = ayahInput.isNotBlank() && parsedTarget == null,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
          supportingText = {
            val target = parsedTarget
            if (target != null) {
              val targetName = surahs.firstOrNull { it.id == target.surahId }?.nameAr ?: "سورة ${target.surahId}"
              Text("الانتقال إلى: سورة $targetName — آية ${toArabicIndicDigits(target.ayahId)}")
            } else {
              val label = selectedSurah?.nameAr ?: "السورة المختارة"
              Text("$label: ١ إلى ${toArabicIndicDigits(maxVerses)}")
            }
          },
          modifier = Modifier
            .fillMaxWidth()
            .testTag("go_to_ayah_input"),
        )

        OutlinedTextField(
          value = surahQuery,
          onValueChange = { surahQuery = it },
          label = { Text("ابحث عن السورة") },
          leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
          singleLine = true,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("go_to_ayah_surah_search"),
        )

        filteredSurahs.forEach { s ->
          val isSelected = s.id == selectedSurahId
          Surface(
            onClick = { selectedSurahId = s.id },
            shape = RoundedCornerShape(10.dp),
            color = if (isSelected) {
              LocalAzkarColors.current.softPrimaryContainer
            } else {
              MaterialTheme.colorScheme.surface
            },
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = 48.dp)
              .testTag("go_to_ayah_surah_${s.id}"),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "${toArabicIndicDigits(s.id)}. سورة ${s.nameAr}",
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = "${toArabicIndicDigits(s.totalVerses)} آية",
                style = MaterialTheme.typography.labelSmall,
                color = LocalAzkarColors.current.mutedText,
              )
            }
          }
        }
      }
    },
    confirmButton = {
      TextButton(
        onClick = {
          parsedTarget?.let { onConfirm(it.surahId, it.ayahId) }
        },
        enabled = parsedTarget != null,
        modifier = Modifier.testTag("go_to_ayah_confirm_button"),
      ) {
        Text("انتقال")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("إلغاء") }
    },
  )
}
