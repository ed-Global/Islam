package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.audio.QuranDownloadLogic
import com.example.model.AudioQualityTier
import com.example.model.DownloadedSurahAudio
import com.example.model.FullDownloadEstimate
import com.example.model.FullDownloadQueueState
import com.example.model.FullDownloadStatus
import com.example.model.QuranReciterMoshaf
import com.example.model.ReciterAudioSource
import com.example.model.toArabicIndicDigits
import com.example.ui.theme.LocalAzkarColors
import com.example.util.QuranAudioJsonParser
import com.example.viewmodel.normalizeArabicForSearch

@Composable
fun FullQuranDownloadCard(
  reciterName: String,
  downloadedCountForReciter: Int,
  queueState: FullDownloadQueueState,
  onStartClick: () -> Unit,
  onPauseClick: () -> Unit,
  onResumeClick: () -> Unit,
  onCancelClick: () -> Unit,
  onRetryFailedClick: () -> Unit,
  onDismissSummaryClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val isRunning = queueState.status == FullDownloadStatus.RUNNING
  val isPaused = queueState.status == FullDownloadStatus.PAUSED
  val isPartialError = queueState.status == FullDownloadStatus.COMPLETED_WITH_ERRORS
  val isCompleted = queueState.status == FullDownloadStatus.COMPLETED
  val isCancelled = queueState.status == FullDownloadStatus.CANCELLED
  val allDownloaded = downloadedCountForReciter >= 114

  Card(
    modifier = modifier
      .fillMaxWidth()
      .testTag("full_quran_download_card"),
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.cardColors(
      containerColor = when {
        isPartialError -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
        isRunning || isPaused -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
      },
    ),
    border = BorderStroke(
      width = 1.dp,
      color = when {
        isPartialError -> MaterialTheme.colorScheme.error.copy(alpha = 0.4f)
        isRunning -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
        else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
      },
    ),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      when {
        isRunning || isPaused -> {
          val pct = (queueState.overallProgressFraction * 100f).toInt().coerceIn(0, 100)
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(
              modifier = Modifier.weight(1f),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = if (isRunning) Icons.Rounded.CloudDownload else Icons.Rounded.Pause,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
              )
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = if (isRunning) "جارٍ تنزيل القرآن كاملًا" else "تنزيل القرآن متوقف مؤقتًا",
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.Bold,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = queueState.reciterName.ifBlank { reciterName },
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
            ) {
              Text(
                text = "${toArabicIndicDigits(pct)}٪",
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
              )
            }
          }

          LinearProgressIndicator(
            progress = { queueState.overallProgressFraction },
            modifier = Modifier
              .fillMaxWidth()
              .height(8.dp)
              .clip(RoundedCornerShape(4.dp)),
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "${toArabicIndicDigits(queueState.completedCount)} من ${toArabicIndicDigits(queueState.totalSurahs)} سورة • ${QuranDownloadLogic.formatMegabytesAr(queueState.downloadedBytes)}",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (queueState.failedSurahIds.isNotEmpty()) {
              Text(
                text = "تعذر: ${toArabicIndicDigits(queueState.failedSurahIds.size)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
              )
            }
          }

          queueState.messageAr?.takeIf { isPaused }?.let { msg ->
            Text(
              text = msg,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            if (isRunning) {
              OutlinedButton(
                onClick = onPauseClick,
                modifier = Modifier
                  .weight(1f)
                  .heightIn(min = 48.dp)
                  .testTag("full_dl_pause_button"),
                shape = RoundedCornerShape(12.dp),
              ) {
                Icon(Icons.Rounded.Pause, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("إيقاف مؤقت", maxLines = 1)
              }
            } else {
              Button(
                onClick = onResumeClick,
                modifier = Modifier
                  .weight(1f)
                  .heightIn(min = 48.dp)
                  .testTag("full_dl_resume_button"),
                shape = RoundedCornerShape(12.dp),
              ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("استئناف", maxLines = 1)
              }
            }
            OutlinedButton(
              onClick = onCancelClick,
              modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .testTag("full_dl_cancel_button"),
              shape = RoundedCornerShape(12.dp),
              colors = ButtonDefaults.outlinedButtonColors(
                contentColor = MaterialTheme.colorScheme.error,
              ),
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)),
            ) {
              Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(6.dp))
              Text("إلغاء", maxLines = 1)
            }
          }
        }

        isPartialError -> {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(
              modifier = Modifier.weight(1f),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
              )
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "اكتمل مع بعض الأخطاء",
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.Bold,
                )
                Text(
                  text = "نجح ${toArabicIndicDigits(queueState.completedSurahIds.size)} • فشل ${toArabicIndicDigits(queueState.failedSurahIds.size)} سورة",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
            IconButton(
              onClick = onDismissSummaryClick,
              modifier = Modifier.testTag("full_dl_dismiss_summary"),
            ) {
              Icon(Icons.Rounded.Close, contentDescription = "إغلاق الملخص")
            }
          }
          Button(
            onClick = onRetryFailedClick,
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = 48.dp)
              .testTag("full_dl_retry_failed_button"),
            shape = RoundedCornerShape(12.dp),
          ) {
            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("إعادة محاولة الفاشل (${toArabicIndicDigits(queueState.failedSurahIds.size)})")
          }
        }

        isCompleted || isCancelled -> {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(
              modifier = Modifier.weight(1f),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = if (isCompleted) Icons.Rounded.CheckCircle else Icons.Rounded.CloudDownload,
                contentDescription = null,
                tint = if (isCompleted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Text(
                text = queueState.messageAr
                  ?: if (isCompleted) "اكتمل تنزيل القرآن كاملًا." else "تم إلغاء التنزيل الكامل.",
                style = MaterialTheme.typography.bodyMedium,
              )
            }
            IconButton(onClick = onDismissSummaryClick) {
              Icon(Icons.Rounded.Close, contentDescription = "إغلاق")
            }
          }
          if (!allDownloaded) {
            OutlinedButton(
              onClick = onStartClick,
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("full_dl_start_button"),
              shape = RoundedCornerShape(12.dp),
            ) {
              Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(6.dp))
              Text("تنزيل القرآن كاملًا")
            }
          }
        }

        else -> {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(
              imageVector = if (allDownloaded) Icons.Rounded.CheckCircle else Icons.Rounded.CloudDownload,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
            )
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = if (allDownloaded) "المصحف محمّل بالكامل" else "تنزيل القرآن كاملًا",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
              )
              Text(
                text = if (reciterName.isNotBlank()) {
                  "$reciterName • ${toArabicIndicDigits(downloadedCountForReciter)} من ${toArabicIndicDigits(114)} محمّلة"
                } else {
                  "${toArabicIndicDigits(downloadedCountForReciter)} من ${toArabicIndicDigits(114)} محمّلة"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
          if (!allDownloaded) {
            Button(
              onClick = onStartClick,
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("full_dl_start_button"),
              shape = RoundedCornerShape(12.dp),
            ) {
              Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(6.dp))
              Text("تنزيل القرآن كاملًا")
            }
          }
        }
      }
    }
  }
}

private enum class PickerStyleFilter(val labelAr: String) {
  ALL("الكل"),
  MURATTAL("مرتل"),
  MUJAWWAD("مجود"),
  MUALLIM("معلم"),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FullDownloadReciterPickerDialog(
  reciters: List<QuranReciterMoshaf>,
  downloadedAudios: List<DownloadedSurahAudio>,
  activeReciterKey: String,
  isCatalogLoading: Boolean,
  onDismiss: () -> Unit,
  onRefreshCatalog: () -> Unit,
  onSelectReciter: (QuranReciterMoshaf) -> Unit,
) {
  val extended = LocalAzkarColors.current
  val primary = MaterialTheme.colorScheme.primary
  val gold = extended.gold

  var searchQuery by rememberSaveable { mutableStateOf("") }
  var selectedStyle by rememberSaveable { mutableStateOf(PickerStyleFilter.ALL) }
  var selectedRiwayah by rememberSaveable { mutableStateOf<String?>(null) }

  val downloadedCountsByReciter = remember(downloadedAudios) {
    downloadedAudios
      .filter { it.fileSizeBytes >= 2_048L && it.surahId in 1..114 }
      .groupBy { it.reciterKey }
      .mapValues { (_, items) -> items.map { it.surahId }.toSet().size }
  }

  val availableRiwayat = remember(reciters) {
    val counts = LinkedHashMap<String, Int>()
    for (r in reciters) {
      val cat = QuranAudioJsonParser.extractRiwayahCategory(r.riwayahName)
      counts[cat] = (counts[cat] ?: 0) + 1
    }
    counts.entries.sortedByDescending { it.value }.map { it.key }
  }

  val filteredReciters = remember(reciters, searchQuery, selectedStyle, selectedRiwayah) {
    val q = normalizeArabicForSearch(searchQuery)
    reciters.filter { reciter ->
      val rNorm = normalizeArabicForSearch(reciter.riwayahName)
      val matchesStyle = when (selectedStyle) {
        PickerStyleFilter.ALL -> true
        PickerStyleFilter.MUJAWWAD -> rNorm.contains("مجود") || rNorm.contains("تجويد")
        PickerStyleFilter.MUALLIM -> rNorm.contains("معلم") || rNorm.contains("تعليم")
        PickerStyleFilter.MURATTAL ->
          !rNorm.contains("مجود") && !rNorm.contains("تجويد") &&
            !rNorm.contains("معلم") && !rNorm.contains("تعليم")
      }
      val matchesRiwayah = selectedRiwayah == null ||
        QuranAudioJsonParser.extractRiwayahCategory(reciter.riwayahName) == selectedRiwayah
      val matchesQuery = q.isEmpty() ||
        normalizeArabicForSearch(reciter.reciterName).contains(q) ||
        rNorm.contains(q) ||
        reciter.englishName.lowercase().contains(q)
      matchesStyle && matchesRiwayah && matchesQuery
    }
  }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      shape = RoundedCornerShape(24.dp),
      color = MaterialTheme.colorScheme.surface,
      border = BorderStroke(1.dp, extended.cardBorder),
      tonalElevation = 6.dp,
      modifier = Modifier
        .fillMaxWidth()
        .fillMaxHeight(0.86f)
        .padding(horizontal = 16.dp, vertical = 20.dp)
        .widthIn(max = 560.dp)
        .testTag("full_dl_reciter_picker_dialog"),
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
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "اختر قارئًا للتنزيل الكامل",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = if (reciters.isNotEmpty()) {
                "${toArabicIndicDigits(filteredReciters.size)} من ${toArabicIndicDigits(reciters.size)} قارئ • اختر القارئ لعرض التفاصيل والجودة"
              } else {
                "يتم جلب القراء من الإنترنت"
              },
              style = MaterialTheme.typography.bodySmall,
              color = extended.mutedText,
            )
          }
          Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
              onClick = onRefreshCatalog,
              modifier = Modifier
                .size(48.dp)
                .testTag("full_dl_refresh_reciters_button"),
            ) {
              Icon(Icons.Rounded.Refresh, contentDescription = "تحديث القراء", tint = primary)
            }
            IconButton(
              onClick = onDismiss,
              modifier = Modifier
                .size(48.dp)
                .testTag("full_dl_picker_close_button"),
            ) {
              Icon(Icons.Rounded.Close, contentDescription = "إغلاق", tint = extended.mutedText)
            }
          }
        }

        OutlinedTextField(
          value = searchQuery,
          onValueChange = { searchQuery = it },
          placeholder = { Text("ابحث باسم القارئ أو الرواية…") },
          leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = "بحث") },
          trailingIcon = {
            if (searchQuery.isNotEmpty()) {
              IconButton(
                onClick = { searchQuery = "" },
                modifier = Modifier.size(48.dp),
              ) {
                Icon(Icons.Rounded.Close, contentDescription = "مسح البحث")
              }
            }
          },
          singleLine = true,
          shape = RoundedCornerShape(16.dp),
          colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = primary,
            unfocusedBorderColor = extended.cardBorder,
          ),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("full_dl_reciter_search_input"),
        )

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items(PickerStyleFilter.entries, key = { "style_${it.name}" }) { style ->
            val selected = selectedStyle == style
            FilterChip(
              selected = selected,
              onClick = { selectedStyle = style },
              label = { Text(style.labelAr) },
              colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = primary.copy(alpha = 0.16f),
                selectedLabelColor = primary,
              ),
              modifier = Modifier.heightIn(min = 48.dp),
            )
          }
          if (availableRiwayat.size > 1) {
            items(availableRiwayat, key = { "riw_$it" }) { riwayah ->
              val selected = selectedRiwayah == riwayah
              FilterChip(
                selected = selected,
                onClick = {
                  selectedRiwayah = if (selected) null else riwayah
                },
                label = { Text(riwayah, maxLines = 1) },
                colors = FilterChipDefaults.filterChipColors(
                  selectedContainerColor = gold.copy(alpha = 0.18f),
                  selectedLabelColor = gold,
                ),
                modifier = Modifier.heightIn(min = 48.dp),
              )
            }
          }
        }

        HorizontalDivider(color = extended.cardBorder.copy(alpha = 0.55f))

        when {
          isCatalogLoading && reciters.isEmpty() -> {
            Box(
              modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
              contentAlignment = Alignment.Center,
            ) {
              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                CircularProgressIndicator(color = primary)
                Text(
                  text = "جارٍ تحميل قائمة القراء…",
                  style = MaterialTheme.typography.bodyMedium,
                  color = extended.mutedText,
                )
              }
            }
          }

          filteredReciters.isEmpty() -> {
            Box(
              modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
              contentAlignment = Alignment.Center,
            ) {
              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Text(
                  text = if (reciters.isEmpty()) "تعذر تحميل قائمة القراء" else "لا توجد نتائج مطابقة للبحث",
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.SemiBold,
                )
                if (reciters.isEmpty()) {
                  OutlinedButton(
                    onClick = onRefreshCatalog,
                    modifier = Modifier.heightIn(min = 48.dp),
                  ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("إعادة المحاولة")
                  }
                }
              }
            }
          }

          else -> {
            LazyColumn(
              modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
              verticalArrangement = Arrangement.spacedBy(8.dp),
              contentPadding = PaddingValues(bottom = 8.dp),
            ) {
              items(filteredReciters, key = { it.key }) { reciter ->
                val doneCount = downloadedCountsByReciter[reciter.key] ?: 0
                val isComplete = doneCount >= 114
                val isCurrent = reciter.key == activeReciterKey
                Surface(
                  onClick = { onSelectReciter(reciter) },
                  shape = RoundedCornerShape(18.dp),
                  color = if (isComplete) {
                    primary.copy(alpha = 0.08f)
                  } else if (isCurrent) {
                    gold.copy(alpha = 0.08f)
                  } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                  },
                  border = BorderStroke(
                    width = if (isCurrent || isComplete) 1.2.dp else 0.8.dp,
                    color = when {
                      isComplete -> primary.copy(alpha = 0.5f)
                      isCurrent -> gold.copy(alpha = 0.5f)
                      else -> extended.cardBorder.copy(alpha = 0.7f)
                    },
                  ),
                  modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 64.dp)
                    .testTag("full_dl_reciter_item_${reciter.key}"),
                ) {
                  Row(
                    modifier = Modifier
                      .fillMaxWidth()
                      .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    Column(
                      modifier = Modifier.weight(1f),
                      verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                      Text(
                        text = reciter.reciterName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                      )
                      FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                      ) {
                        if (reciter.badgeLabelAr.isNotBlank()) {
                          Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = gold.copy(alpha = 0.16f),
                          ) {
                            Text(
                              text = reciter.badgeLabelAr,
                              style = MaterialTheme.typography.labelSmall,
                              color = gold,
                              fontWeight = FontWeight.SemiBold,
                              modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            )
                          }
                        }
                        Surface(
                          shape = RoundedCornerShape(8.dp),
                          color = primary.copy(alpha = 0.12f),
                        ) {
                          Text(
                            text = reciter.riwayahName,
                            style = MaterialTheme.typography.labelSmall,
                            color = primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                          )
                        }
                      }
                      Text(
                        text = "الجودات: ${reciter.formatAvailableBitratesAr()}",
                        style = MaterialTheme.typography.labelSmall,
                        color = extended.mutedText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                    }

                    Surface(
                      shape = RoundedCornerShape(12.dp),
                      color = if (isComplete) {
                        primary.copy(alpha = 0.16f)
                      } else {
                        MaterialTheme.colorScheme.surface
                      },
                      border = BorderStroke(
                        0.8.dp,
                        if (isComplete) primary.copy(alpha = 0.45f) else extended.cardBorder,
                      ),
                    ) {
                      Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                      ) {
                        if (isComplete) {
                          Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = "مكتمل",
                            tint = primary,
                            modifier = Modifier.size(14.dp),
                          )
                        }
                        Text(
                          text = if (isComplete) {
                            "مكتمل"
                          } else {
                            "${toArabicIndicDigits(doneCount)}/${toArabicIndicDigits(114)}"
                          },
                          style = MaterialTheme.typography.labelSmall,
                          fontWeight = FontWeight.Bold,
                          color = if (isComplete) primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                      }
                    }
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FullQuranDownloadConfirmDialog(
  reciter: QuranReciterMoshaf?,
  reciterName: String,
  selectedQualityTier: AudioQualityTier,
  estimate: FullDownloadEstimate,
  isEstimating: Boolean,
  defaultWifiOnly: Boolean,
  onSelectQuality: (AudioQualityTier) -> Unit,
  onChangeReciter: () -> Unit,
  onDismiss: () -> Unit,
  onConfirmStart: (wifiOnly: Boolean) -> Unit,
) {
  val extended = LocalAzkarColors.current
  val primary = MaterialTheme.colorScheme.primary
  var wifiOnly by remember(defaultWifiOnly) { mutableStateOf(defaultWifiOnly) }
  val remainingCount = estimate.remainingSurahIds.size
  val hasEnoughSpace = QuranDownloadLogic.hasEnoughFreeSpace(
    availableBytes = estimate.availableFreeBytes,
    estimatedBytes = estimate.knownTotalBytes,
  )
  val canStart = remainingCount > 0 && hasEnoughSpace

  val qualityNotice = remember(reciter, selectedQualityTier) {
    if (reciter == null) return@remember null
    when (reciter.source) {
      ReciterAudioSource.QURAN_COM -> {
        if (reciter.hasMultiBitrateSupport && reciter.fallbackEditionIdentifier.isNotBlank()) {
          QuranAudioJsonParser.selectEffectiveBitrate(reciter.availableBitratesKbps, selectedQualityTier).second
        } else {
          when (selectedQualityTier) {
            AudioQualityTier.DATA_SAVER ->
              "هذا القارئ يوفّر جودة قياسية واحدة فقط من المصدر (~١٢٨ kbps)."
            AudioQualityTier.HIGHEST ->
              "أعلى جودة يوفّرها المصدر لهذا القارئ هي (~١٢٨ kbps)."
            AudioQualityTier.HIGH -> null
          }
        }
      }
      ReciterAudioSource.MP3QURAN -> {
        if (reciter.hasMultiBitrateSupport && reciter.fallbackEditionIdentifier.isNotBlank()) {
          QuranAudioJsonParser.selectEffectiveBitrate(reciter.availableBitratesKbps, selectedQualityTier).second
        } else {
          when (selectedQualityTier) {
            AudioQualityTier.DATA_SAVER ->
              "هذا القارئ يوفّر جودة قياسية واحدة فقط من المصدر (~١٢٨ kbps)."
            AudioQualityTier.HIGHEST ->
              "أعلى جودة يوفّرها المصدر لهذا القارئ هي (~١٢٨ kbps)."
            AudioQualityTier.HIGH -> null
          }
        }
      }
      ReciterAudioSource.ALQURAN_CLOUD -> {
        QuranAudioJsonParser.selectEffectiveBitrate(reciter.availableBitratesKbps, selectedQualityTier).second
      }
    }
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "تفاصيل تنزيل القرآن كاملًا",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.weight(1f),
        )
        TextButton(
          onClick = onChangeReciter,
          modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag("full_dl_change_reciter_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.SwapHoriz,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
          Spacer(Modifier.width(4.dp))
          Text("تغيير القارئ", maxLines = 1)
        }
      }
    },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = MaterialTheme.colorScheme.surfaceContainerHigh,
          border = BorderStroke(1.dp, extended.cardBorder.copy(alpha = 0.65f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Text(
              text = reciter?.reciterName ?: reciterName.ifBlank { "القارئ الحالي" },
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onSurface,
            )
            val metaLine = buildList {
              reciter?.riwayahName?.takeIf { it.isNotBlank() }?.let { add(it) }
              reciter?.badgeLabelAr?.takeIf { it.isNotBlank() }?.let { add(it) }
            }.joinToString(" • ")
            if (metaLine.isNotBlank()) {
              Text(
                text = metaLine,
                style = MaterialTheme.typography.bodySmall,
                color = extended.gold,
              )
            }
            if (reciter != null) {
              Text(
                text = "الجودات المتاحة من المصدر: ${reciter.formatAvailableBitratesAr()}",
                style = MaterialTheme.typography.labelSmall,
                color = extended.mutedText,
              )
            }
          }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            text = "اختر جودة التنزيل",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
          )
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            AudioQualityTier.entries.forEach { tier ->
              val isSelected = selectedQualityTier == tier
              val effBitrate = reciter?.let {
                QuranAudioJsonParser.selectEffectiveBitrate(it.availableBitratesKbps, tier).first
              }
              val chipText = if (effBitrate != null) {
                "${tier.shortLabelAr} (${toArabicIndicDigits(effBitrate)})"
              } else {
                tier.shortLabelAr
              }
              FilterChip(
                selected = isSelected,
                onClick = { onSelectQuality(tier) },
                label = { Text(chipText, maxLines = 1) },
                colors = FilterChipDefaults.filterChipColors(
                  selectedContainerColor = primary.copy(alpha = 0.18f),
                  selectedLabelColor = primary,
                ),
                modifier = Modifier
                  .heightIn(min = 48.dp)
                  .testTag("full_dl_quality_${tier.id}"),
              )
            }
          }
          if (!qualityNotice.isNullOrBlank()) {
            Text(
              text = qualityNotice,
              style = MaterialTheme.typography.labelSmall,
              color = extended.gold,
            )
          }
        }

        HorizontalDivider(color = extended.cardBorder.copy(alpha = 0.5f))

        InfoRow("السور المتبقية", "${toArabicIndicDigits(remainingCount)} سورة")

        if (isEstimating) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            Text(
              text = "جارٍ حساب الحجم الفعلي من المصدر… (${toArabicIndicDigits(estimate.probedCount)}/${toArabicIndicDigits(estimate.totalToProbe)})",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        } else {
          val sizeLabel = when {
            remainingCount == 0 -> "مكتمل (٠ م.ب)"
            estimate.knownTotalBytes <= 0L -> "غير مُعلن من الخادم"
            estimate.unknownSizeCount > 0 -> "${QuranDownloadLogic.formatMegabytesAr(estimate.knownTotalBytes)} + (${toArabicIndicDigits(estimate.unknownSizeCount)} سورة بدون حجم معلن)"
            else -> QuranDownloadLogic.formatMegabytesAr(estimate.knownTotalBytes)
          }
          InfoRow("الحجم المتوقع", sizeLabel)
        }

        InfoRow(
          "المساحة المتاحة على الجهاز",
          QuranDownloadLogic.formatMegabytesAr(estimate.availableFreeBytes),
        )

        if (remainingCount == 0) {
          Text(
            text = "جميع سور هذا القارئ محمّلة بالفعل.",
            style = MaterialTheme.typography.bodySmall,
            color = primary,
            fontWeight = FontWeight.Medium,
          )
        } else if (!hasEnoughSpace) {
          Surface(
            color = MaterialTheme.colorScheme.errorContainer,
            shape = RoundedCornerShape(10.dp),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                imageVector = Icons.Rounded.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
              )
              Text(
                text = "المساحة المتاحة غير كافية (يلزم هامش أمان ٥٠ م.ب). فرّغ مساحة أو احذف تلاوات قديمة قبل البدء.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
              )
            }
          }
        }

        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.Wifi,
              contentDescription = null,
              tint = primary,
            )
            Text(
              text = "التنزيل على Wi-Fi فقط",
              style = MaterialTheme.typography.bodyMedium,
            )
          }
          Switch(
            checked = wifiOnly,
            onCheckedChange = { wifiOnly = it },
            modifier = Modifier.testTag("full_dl_wifi_only_switch"),
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { onConfirmStart(wifiOnly) },
        enabled = canStart,
        modifier = Modifier
          .heightIn(min = 48.dp)
          .testTag("full_dl_confirm_start_button"),
      ) {
        Text("بدء التنزيل")
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.heightIn(min = 48.dp),
      ) {
        Text("إلغاء")
      }
    },
  )
}

@Composable
fun ConfirmDeleteSingleSurahDialog(
  surahNameAr: String,
  reciterName: String = "",
  onDismiss: () -> Unit,
  onConfirmDelete: () -> Unit,
) {
  val message = if (reciterName.isNotBlank()) {
    "هل تريد حذف ملف صوت سورة $surahNameAr للقارئ «$reciterName» من الجهاز؟"
  } else {
    "هل تريد حذف ملف صوت سورة $surahNameAr لهذا القارئ من الجهاز؟"
  }
  AlertDialog(
    onDismissRequest = onDismiss,
    icon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
    title = { Text("حذف التلاوة المحمّلة") },
    text = { Text(message) },
    confirmButton = {
      Button(
        onClick = onConfirmDelete,
        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
        modifier = Modifier.heightIn(min = 48.dp),
      ) {
        Text("حذف")
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.heightIn(min = 48.dp),
      ) {
        Text("إلغاء")
      }
    },
  )
}

@Composable
fun ConfirmDeleteReciterDownloadsDialog(
  reciterName: String,
  surahCount: Int,
  totalSizeLabel: String,
  onDismiss: () -> Unit,
  onConfirmDelete: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    icon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
    title = { Text("حذف تنزيلات القارئ") },
    text = {
      Text(
        "سيتم حذف جميع السور المحمّلة للقارئ «$reciterName» فقط (${toArabicIndicDigits(surahCount)} سورة • $totalSizeLabel) دون التأثير على بقية القراء."
      )
    },
    confirmButton = {
      Button(
        onClick = onConfirmDelete,
        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
        modifier = Modifier
          .heightIn(min = 48.dp)
          .testTag("confirm_delete_reciter_downloads_button"),
      ) {
        Text("حذف تنزيلات القارئ")
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.heightIn(min = 48.dp),
      ) {
        Text("إلغاء")
      }
    },
  )
}

@Composable
fun ConfirmClearAllDownloadsDialog(
  count: Int,
  totalSizeLabel: String,
  onDismiss: () -> Unit,
  onConfirmClear: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    icon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
    title = { Text("حذف كل الصوت المحمّل") },
    text = {
      Text("سيتم حذف جميع التلاوات المحمّلة (${toArabicIndicDigits(count)} ملف • $totalSizeLabel) لكل القراء من الجهاز.")
    },
    confirmButton = {
      Button(
        onClick = onConfirmClear,
        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
        modifier = Modifier
          .heightIn(min = 48.dp)
          .testTag("confirm_clear_all_downloads_button"),
      ) {
        Text("حذف الكل")
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.heightIn(min = 48.dp),
      ) {
        Text("إلغاء")
      }
    },
  )
}

@Composable
private fun InfoRow(label: String, value: String) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.width(8.dp))
    Text(
      text = value,
      style = MaterialTheme.typography.bodySmall,
      fontWeight = FontWeight.SemiBold,
    )
  }
}
