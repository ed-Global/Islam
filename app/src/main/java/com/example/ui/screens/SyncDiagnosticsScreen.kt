package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.audio.SyncAccuracyReport
import com.example.audio.SyncDiagnosticsLogic
import com.example.model.DownloadedSurahAudio
import com.example.model.toArabicIndicDigits
import com.example.ui.theme.LocalAzkarColors

@Composable
fun SyncDiagnosticsScreen(
  downloadedAudios: List<DownloadedSurahAudio>,
  perAyahReadyByReciter: Map<String, Set<Int>>,
  activeSurahId: Int?,
  isRunning: Boolean,
  progressMessage: String?,
  report: SyncAccuracyReport?,
  onRunTest: (reciterKey: String, surahId: Int, surahNameAr: String) -> Unit,
  onBack: () -> Unit,
  simulatedUpdateActive: Boolean = false,
  updateSimulationFeedback: String? = null,
  onSimulateUpdateAvailable: () -> Unit = {},
  onClearSimulatedUpdate: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onBack)

  val context = LocalContext.current
  val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
  val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
  val extended = LocalAzkarColors.current

  val candidates = remember(downloadedAudios, perAyahReadyByReciter) {
    val map = LinkedHashMap<String, Triple<String, Int, String>>()
    for (item in downloadedAudios) {
      val key = "${item.reciterKey}:${item.surahId}"
      if (key !in map) {
        map[key] = Triple(item.reciterKey, item.surahId, item.surahNameAr)
      }
    }
    for ((recKey, surahIds) in perAyahReadyByReciter) {
      for (sid in surahIds.sorted()) {
        val key = "$recKey:$sid"
        if (key !in map) {
          map[key] = Triple(recKey, sid, "سورة ${toArabicIndicDigits(sid)}")
        }
      }
    }
    map.values.sortedWith(compareBy({ it.second }, { it.first }))
  }

  var selectedCandidateKey by remember(candidates, activeSurahId) {
    val preferred = activeSurahId?.let { sid ->
      candidates.firstOrNull { it.second == sid }
    } ?: candidates.firstOrNull()
    mutableStateOf(preferred?.let { "${it.first}:${it.second}" })
  }
  var copiedNotice by remember { mutableStateOf(false) }

  LaunchedEffect(report) {
    copiedNotice = false
  }

  val selectedCandidate = candidates.firstOrNull { "${it.first}:${it.second}" == selectedCandidateKey }
    ?: candidates.firstOrNull()

  Scaffold(
    modifier = modifier.fillMaxSize(),
    containerColor = MaterialTheme.colorScheme.background,
    topBar = {
      Surface(
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, extended.cardBorder),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(top = statusTop + 6.dp, bottom = 6.dp, start = 4.dp, end = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          IconButton(
            onClick = onBack,
            modifier = Modifier
              .size(48.dp)
              .testTag("sync_diagnostics_back_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
              contentDescription = "رجوع",
            )
          }
          Icon(
            imageVector = Icons.Rounded.BugReport,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = "تشخيص دقة المزامنة",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
          )
        }
      }
    },
  ) { innerPadding ->
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
      contentPadding = PaddingValues(
        start = 16.dp,
        end = 16.dp,
        top = 14.dp,
        bottom = navBottom + 24.dp,
      ),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item {
        Card(
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, extended.cardBorder),
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
              text = "اختر سورة محمّلة لإجراء القياس الفعلي:",
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.SemiBold,
            )
            if (candidates.isEmpty()) {
              Text(
                text = "لا توجد سور محمّلة محليًا على الجهاز حاليًا.",
                style = MaterialTheme.typography.bodySmall,
                color = extended.mutedText,
              )
            } else {
              LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(candidates, key = { "${it.first}:${it.second}" }) { cand ->
                  val key = "${cand.first}:${cand.second}"
                  val isPerAyah = cand.second in (perAyahReadyByReciter[cand.first].orEmpty())
                  FilterChip(
                    selected = selectedCandidate?.let { "${it.first}:${it.second}" } == key,
                    onClick = { selectedCandidateKey = key },
                    label = {
                      Text(
                        if (isPerAyah) "${cand.third} • آيات" else cand.third,
                        maxLines = 1,
                      )
                    },
                  )
                }
              }
            }

            Button(
              onClick = {
                selectedCandidate?.let { onRunTest(it.first, it.second, it.third) }
              },
              enabled = selectedCandidate != null && !isRunning,
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("run_sync_accuracy_test_button"),
            ) {
              Icon(Icons.Rounded.PlayArrow, contentDescription = null)
              Spacer(modifier = Modifier.width(6.dp))
              Text(if (isRunning) "جارٍ القياس…" else "اختبار دقة المزامنة")
            }

            if (isRunning) {
              LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
              if (!progressMessage.isNullOrBlank()) {
                Text(
                  text = progressMessage,
                  style = MaterialTheme.typography.bodySmall,
                  color = extended.mutedText,
                )
              }
            }
          }
        }
      }

      if (report != null) {
        item {
          Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, extended.cardBorder),
          ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = "نتائج القياس — ${report.surahNameAr}",
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.Bold,
                )
                OutlinedButton(
                  onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    val text = SyncDiagnosticsLogic.formatReportText(report)
                    clipboard?.setPrimaryClip(ClipData.newPlainText("sync_report", text))
                    copiedNotice = true
                  },
                  modifier = Modifier
                    .height(48.dp)
                    .testTag("copy_sync_report_button"),
                ) {
                  Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(4.dp))
                  Text(if (copiedNotice) "تم النسخ" else "نسخ التقرير")
                }
              }

              DiagRow("نمط التشغيل", report.audioModeLabelAr)
              DiagRow("نوع الملف / معدل البت", "${report.headerAnalysis.formatLabel} • ${report.headerAnalysis.bitrateModeLabelAr}")
              DiagRow("جدول التقديم", report.headerAnalysis.seekTableLabelAr)
              DiagRow("مدة المشغّل", "${report.playerReportedDurationMs} ms")
              DiagRow("المدة الفعلية (إطارات)", "${report.extractorActualDurationMs} ms (فرق: ${report.durationDiffMs} ms)")
              report.timingMatch?.let { tm ->
                DiagRow(
                  "نهاية التوقيتات مقابل الفعلية",
                  "${tm.diffMs} ms (${String.format(java.util.Locale.US, "%.2f", tm.diffPercent)}٪) • ${if (tm.matchesWithinHalfPercent) "مطابق" else "غير مطابق"}",
                )
                if (!tm.matchesWithinHalfPercent) {
                  DiagRow(
                    "سبب رفض المزامنة",
                    SyncDiagnosticsLogic.formatTimingRejectionLineAr(tm),
                  )
                }
              }

              HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
              Text(
                text = "التشخيص والسبب:",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
              )
              Text(
                text = report.rootCauseSummaryAr,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
          }
        }

        if (report.seekPoints.isNotEmpty()) {
          item {
            Card(
              shape = RoundedCornerShape(16.dp),
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
              border = BorderStroke(1.dp, extended.cardBorder),
            ) {
              Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                  text = "اختبار التقديم (${toArabicIndicDigits(report.seekPoints.size)} آيات موزعة)",
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.Bold,
                )
                Text(
                  text = if (report.driftGrowsWithPosition) {
                    "الخطأ يكبر مع الموضع (انحراف متراكم مؤكد)"
                  } else {
                    "لا يوجد انحراف متراكم متزايد"
                  },
                  style = MaterialTheme.typography.bodySmall,
                  color = if (report.driftGrowsWithPosition) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier = Modifier.height(2.dp))
                report.seekPoints.forEach { p ->
                  DiagRow(
                    "آية ${toArabicIndicDigits(p.ayahId)}",
                    "مطلوب ${p.targetMs} | فعلي ${p.actualMs} | خطأ ${p.errorMs} ms",
                  )
                }
              }
            }
          }
        }

        if (report.speedResults.isNotEmpty()) {
          item {
            Card(
              shape = RoundedCornerShape(16.dp),
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
              border = BorderStroke(1.dp, extended.cardBorder),
            ) {
              Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                  text = "نتيجة التزامن عند السرعات",
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.Bold,
                )
                report.speedResults.forEach { sp ->
                  DiagRow(
                    "سرعة ${sp.speed}x",
                    "فعلي ${sp.advancedMediaMs} / متوقع ${sp.expectedMediaMs} ms • ${if (sp.passed) "نجح" else "تحذير"}",
                  )
                }
              }
            }
          }
        }
      }

      item {
        Card(
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, extended.cardBorder),
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
              text = "اختبار التحديثات",
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = if (simulatedUpdateActive) {
                "الحالة: محاكاة نشطة لإصدار ${com.example.update.UpdateConfig.SIMULATED_UPDATE_VERSION}"
              } else {
                "الحالة: لا توجد محاكاة نشطة. يعمل هذا القسم محليًا دون اتصال بالإنترنت."
              },
              style = MaterialTheme.typography.bodySmall,
              color = extended.mutedText,
            )
            Button(
              onClick = onSimulateUpdateAvailable,
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("simulate_update_available_button"),
            ) {
              Text("محاكاة وجود تحديث")
            }
            OutlinedButton(
              onClick = onClearSimulatedUpdate,
              enabled = simulatedUpdateActive,
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("clear_simulated_update_button"),
            ) {
              Text("مسح المحاكاة")
            }
            if (!updateSimulationFeedback.isNullOrBlank()) {
              Text(
                text = updateSimulationFeedback,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.testTag("update_simulation_feedback"),
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun DiagRow(label: String, value: String) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodySmall,
      color = LocalAzkarColors.current.mutedText,
      modifier = Modifier.weight(0.42f),
    )
    Spacer(modifier = Modifier.width(8.dp))
    Text(
      text = value,
      style = MaterialTheme.typography.bodySmall,
      fontWeight = FontWeight.Medium,
      color = MaterialTheme.colorScheme.onSurface,
      modifier = Modifier.weight(0.58f),
    )
  }
}
