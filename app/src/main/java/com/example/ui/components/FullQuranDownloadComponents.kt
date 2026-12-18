package com.example.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.audio.QuranDownloadLogic
import com.example.model.FullDownloadEstimate
import com.example.model.FullDownloadQueueState
import com.example.model.FullDownloadStatus
import com.example.model.toArabicIndicDigits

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

@Composable
fun FullQuranDownloadConfirmDialog(
  reciterName: String,
  qualityLabelAr: String,
  estimate: FullDownloadEstimate,
  isEstimating: Boolean,
  defaultWifiOnly: Boolean,
  onDismiss: () -> Unit,
  onConfirmStart: (wifiOnly: Boolean) -> Unit,
) {
  var wifiOnly by remember(defaultWifiOnly) { mutableStateOf(defaultWifiOnly) }
  val remainingCount = estimate.remainingSurahIds.size
  val hasEnoughSpace = QuranDownloadLogic.hasEnoughFreeSpace(
    availableBytes = estimate.availableFreeBytes,
    estimatedBytes = estimate.knownTotalBytes,
  )
  val canStart = remainingCount > 0 && hasEnoughSpace

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Text(
        text = "تأكيد تنزيل القرآن كاملًا",
        fontWeight = FontWeight.Bold,
      )
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        InfoRow("القارئ", reciterName.ifBlank { "القارئ الحالي" })
        InfoRow("الجودة", qualityLabelAr)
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
            color = MaterialTheme.colorScheme.primary,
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
              tint = MaterialTheme.colorScheme.primary,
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
  onDismiss: () -> Unit,
  onConfirmDelete: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    icon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
    title = { Text("حذف التلاوة المحمّلة") },
    text = { Text("هل تريد حذف ملف صوت سورة $surahNameAr لهذا القارئ من الجهاز؟") },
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
