package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PersonSearch
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.QuranAudioPlayerController
import com.example.model.AudioPlaybackMode
import com.example.model.AudioPlayerUiState
import com.example.model.AudioQualityTier
import com.example.model.DownloadedSurahAudio
import com.example.model.MemorizationPhase
import com.example.model.QuranReciterMoshaf
import com.example.model.ReciterAudioSource
import com.example.model.SurahDownloadProgress
import com.example.model.toArabicIndicDigits
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.AzkarDimens
import com.example.ui.theme.LocalAzkarColors
import com.example.util.QuranAudioJsonParser
import com.example.viewmodel.normalizeArabicForSearch

@Composable
fun QuranAudioDockBar(
  surahId: Int,
  surahNameAr: String,
  audioState: AudioPlayerUiState,
  downloadedAudios: List<DownloadedSurahAudio>,
  downloadProgressMap: Map<String, SurahDownloadProgress>,
  onPlayOrToggleNormal: () -> Unit,
  onSkipMemorizationRead: () -> Unit,
  onStopPlayback: () -> Unit,
  onDownloadSurah: () -> Unit,
  onOpenControlsSheet: () -> Unit,
  onOpenReciterPicker: () -> Unit,
  onOpenAmbientMode: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val extended = LocalAzkarColors.current
  val primary = MaterialTheme.colorScheme.primary
  val gold = extended.gold
  val selectedReciter = audioState.selectedReciter()
  val isCurrentSurahPlaying = audioState.activeSurahId == surahId && audioState.isPlaying
  val isCurrentSurahBuffering = audioState.activeSurahId == surahId && audioState.isBuffering
  val memPhase = if (audioState.activeSurahId == surahId) audioState.memorization.phase else MemorizationPhase.IDLE

  val dlKey = selectedReciter?.let { QuranAudioPlayerController.downloadProgressKey(it.key, surahId) }
  val activeDownload = dlKey?.let { downloadProgressMap[it] }
  val isCurrentSurahDownloaded = remember(downloadedAudios, selectedReciter?.key, surahId) {
    if (selectedReciter != null) {
      downloadedAudios.any { it.reciterKey == selectedReciter.key && it.surahId == surahId }
    } else {
      downloadedAudios.any { it.surahId == surahId }
    }
  }

  Surface(
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(AzkarDimens.BorderWidth, extended.cardBorder),
    shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
    modifier = modifier
      .fillMaxWidth()
      .testTag("audio_dock_bar"),
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      if (activeDownload != null && activeDownload.isActive) {
        if (activeDownload.progressFraction >= 0f) {
          LinearProgressIndicator(
            progress = { activeDownload.progressFraction },
            color = gold,
            trackColor = extended.cardBorder.copy(alpha = 0.5f),
            modifier = Modifier
              .fillMaxWidth()
              .height(3.dp),
          )
        } else {
          LinearProgressIndicator(
            color = gold,
            trackColor = extended.cardBorder.copy(alpha = 0.5f),
            modifier = Modifier
              .fillMaxWidth()
              .height(3.dp),
          )
        }
      } else if (audioState.activeSurahId == surahId && audioState.durationMs > 0L) {
        val ratio = (audioState.currentPositionMs.toFloat() / audioState.durationMs.toFloat()).coerceIn(0f, 1f)
        LinearProgressIndicator(
          progress = { ratio },
          color = primary,
          trackColor = extended.cardBorder.copy(alpha = 0.45f),
          modifier = Modifier
            .fillMaxWidth()
            .height(3.dp),
        )
      }

      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        // Primary Play/Pause or Buffering button
        Surface(
          onClick = {
            if (memPhase != MemorizationPhase.IDLE) {
              onOpenControlsSheet()
            } else {
              onPlayOrToggleNormal()
            }
          },
          shape = CircleShape,
          color = if (isCurrentSurahPlaying || memPhase != MemorizationPhase.IDLE) primary else extended.softPrimaryContainer,
          modifier = Modifier
            .size(48.dp)
            .testTag("audio_dock_play_pause"),
        ) {
          Box(contentAlignment = Alignment.Center) {
            when {
              isCurrentSurahBuffering -> CircularProgressIndicator(
                strokeWidth = 2.5.dp,
                color = if (isCurrentSurahPlaying) MaterialTheme.colorScheme.onPrimary else primary,
                modifier = Modifier.size(20.dp),
              )
              memPhase != MemorizationPhase.IDLE -> Icon(
                imageVector = Icons.Rounded.GraphicEq,
                contentDescription = "وضع الحفظ نشط",
                tint = MaterialTheme.colorScheme.onPrimary,
              )
              isCurrentSurahPlaying -> Icon(
                imageVector = Icons.Rounded.Pause,
                contentDescription = "إيقاف مؤقت",
                tint = MaterialTheme.colorScheme.onPrimary,
              )
              else -> Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = "تشغيل سورة $surahNameAr",
                tint = primary,
              )
            }
          }
        }

        Spacer(modifier = Modifier.width(8.dp))

        // Reciter & mode summary (clickable to open reciter picker or controls)
        Surface(
          onClick = onOpenControlsSheet,
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.surface,
          modifier = Modifier
            .weight(1f)
            .heightIn(min = 48.dp)
            .testTag("audio_dock_info_button"),
        ) {
          Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.Center,
          ) {
            when (memPhase) {
              MemorizationPhase.READING -> {
                Text(
                  text = "وضع الحفظ: اقرأ الآية ${toArabicIndicDigits(audioState.memorization.currentAyah)} (${toArabicIndicDigits(audioState.memorization.remainingReadSeconds)} ث)",
                  style = MaterialTheme.typography.labelLarge,
                  color = gold,
                  fontWeight = FontWeight.Bold,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              MemorizationPhase.LISTENING -> {
                Text(
                  text = "اسمع الآية ${toArabicIndicDigits(audioState.memorization.currentAyah)} (${toArabicIndicDigits(audioState.memorization.currentRepeatIndex)}/${toArabicIndicDigits(audioState.memorization.totalRepeats)})",
                  style = MaterialTheme.typography.labelLarge,
                  color = primary,
                  fontWeight = FontWeight.Bold,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              MemorizationPhase.IDLE -> {
                val reciterTitle = selectedReciter?.reciterName ?: if (audioState.isCatalogLoading) {
                  "جاري تحميل القراء..."
                } else {
                  "اختر القارئ"
                }
                Text(
                  text = reciterTitle,
                  style = MaterialTheme.typography.labelLarge,
                  color = MaterialTheme.colorScheme.onSurface,
                  fontWeight = FontWeight.Bold,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }

            val subLabel = buildString {
              if (selectedReciter != null) {
                append(selectedReciter.riwayahName)
                append(" • ")
              }
              append(audioState.selectedQualityTier.shortLabelAr)
              if (isCurrentSurahDownloaded) {
                append(" • أوفلاين")
              }
            }
            Text(
              text = subLabel,
              style = MaterialTheme.typography.bodySmall,
              color = if (isCurrentSurahDownloaded) gold else extended.mutedText,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        if (memPhase == MemorizationPhase.READING) {
          FilledTonalButton(
            onClick = onSkipMemorizationRead,
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 10.dp),
            modifier = Modifier
              .height(48.dp)
              .testTag("audio_dock_skip_read"),
          ) {
            Text("سمّع الآن", fontSize = 12.sp)
          }
          Spacer(modifier = Modifier.width(2.dp))
        } else {
          // Reciter quick switch
          IconButton(
            onClick = onOpenReciterPicker,
            modifier = Modifier
              .size(48.dp)
              .testTag("audio_dock_reciter_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.PersonSearch,
              contentDescription = "تغيير القارئ",
              tint = gold,
            )
          }

          // Quick download button
          IconButton(
            onClick = {
              if (activeDownload != null && activeDownload.isActive) {
                onOpenControlsSheet()
              } else if (isCurrentSurahDownloaded) {
                onOpenControlsSheet()
              } else {
                onDownloadSurah()
              }
            },
            modifier = Modifier
              .size(48.dp)
              .testTag("audio_dock_download_button"),
          ) {
            when {
              activeDownload != null && activeDownload.isActive -> {
                CircularProgressIndicator(
                  strokeWidth = 2.5.dp,
                  color = gold,
                  modifier = Modifier.size(20.dp),
                )
              }
              isCurrentSurahDownloaded -> {
                Icon(
                  imageVector = Icons.Rounded.DownloadDone,
                  contentDescription = "السورة محفوظة أوفلاين",
                  tint = primary,
                )
              }
              else -> {
                Icon(
                  imageVector = Icons.Rounded.Download,
                  contentDescription = "تنزيل سورة $surahNameAr للاستماع أوفلاين",
                  tint = extended.mutedText,
                )
              }
            }
          }
        }

        if (audioState.activeSurahId == surahId) {
          IconButton(
            onClick = onOpenAmbientMode,
            modifier = Modifier
              .size(48.dp)
              .testTag("audio_dock_fullscreen_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Fullscreen,
              contentDescription = "وضع ملء الشاشة الهادئ",
              tint = gold,
            )
          }
        }

        if (isCurrentSurahPlaying || memPhase != MemorizationPhase.IDLE) {
          IconButton(
            onClick = onStopPlayback,
            modifier = Modifier
              .size(48.dp)
              .testTag("audio_dock_stop_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Stop,
              contentDescription = "إيقاف التشغيل",
              tint = MaterialTheme.colorScheme.error,
            )
          }
        } else {
          IconButton(
            onClick = onOpenControlsSheet,
            modifier = Modifier
              .size(48.dp)
              .testTag("audio_dock_expand_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Tune,
              contentDescription = "إعدادات التلاوة والحفظ",
              tint = MaterialTheme.colorScheme.onSurface,
            )
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun QuranAudioControlsSheet(
  surahId: Int,
  surahNameAr: String,
  totalSurahVerses: Int,
  audioState: AudioPlayerUiState,
  downloadedAudios: List<DownloadedSurahAudio>,
  downloadProgressMap: Map<String, SurahDownloadProgress>,
  onDismiss: () -> Unit,
  onOpenReciterPicker: () -> Unit,
  onOpenDownloadsManager: () -> Unit,
  onSelectQualityTier: (AudioQualityTier) -> Unit,
  onSelectPlaybackMode: (AudioPlaybackMode) -> Unit,
  onPlayOrToggleNormal: () -> Unit,
  onSeekTo: (Long) -> Unit,
  onSetSpeed: (Float) -> Unit,
  onStopPlayback: () -> Unit,
  onStartMemorization: (startAyah: Int, endAyah: Int, readSeconds: Int, repeats: Int) -> Unit,
  onSkipMemorizationRead: () -> Unit,
  onDownloadSurah: () -> Unit,
  onCancelDownload: (reciterKey: String, surahId: Int) -> Unit,
  onPlayDownloadedItem: (DownloadedSurahAudio) -> Unit,
  onOpenSleepTimer: (() -> Unit)? = null,
  onAddSleepTimerFiveMin: () -> Unit = {},
  onCancelSleepTimer: () -> Unit = {},
) {
  val extended = LocalAzkarColors.current
  val primary = MaterialTheme.colorScheme.primary
  val gold = extended.gold
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val selectedReciter = audioState.selectedReciter()

  var memStartAyah by rememberSaveable(surahId) { mutableIntStateOf(1) }
  var memEndAyah by rememberSaveable(surahId) { mutableIntStateOf(totalSurahVerses.coerceAtMost(5).coerceAtLeast(1)) }
  var memReadSeconds by rememberSaveable { mutableIntStateOf(audioState.memorizationReadSecondsPref) }
  var memRepeats by rememberSaveable { mutableIntStateOf(audioState.memorizationRepeatsPref) }

  val dlKey = selectedReciter?.let { QuranAudioPlayerController.downloadProgressKey(it.key, surahId) }
  val activeDownload = dlKey?.let { downloadProgressMap[it] }
  val savedForThisSurah = remember(downloadedAudios, selectedReciter?.key, surahId) {
    downloadedAudios.filter {
      it.surahId == surahId && (selectedReciter == null || it.reciterKey == selectedReciter.key)
    }
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surface,
    modifier = Modifier.testTag("audio_controls_sheet"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp)
        .padding(bottom = 26.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      // Sheet header + Saved Downloads quick button
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "التلاوة الصوتية والحفظ",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = "سورة $surahNameAr (${toArabicIndicDigits(totalSurahVerses)} آية)",
            style = MaterialTheme.typography.bodySmall,
            color = extended.mutedText,
          )
        }
        OutlinedButton(
          onClick = onOpenDownloadsManager,
          shape = RoundedCornerShape(14.dp),
          contentPadding = PaddingValues(horizontal = 12.dp),
          modifier = Modifier
            .height(48.dp)
            .testTag("audio_open_downloads_button"),
        ) {
          Icon(Icons.Rounded.LibraryMusic, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("المحفوظات (${toArabicIndicDigits(downloadedAudios.size)})")
        }
      }

      // Alerts: Fallback notice or error
      audioState.statusNotice?.let { notice ->
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = extended.goldContainer,
          border = BorderStroke(1.dp, gold.copy(alpha = 0.45f)),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("audio_quality_notice_banner"),
        ) {
          Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = gold, modifier = Modifier.size(20.dp))
            Text(
              text = notice,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
        }
      }

      audioState.errorMessage?.let { err ->
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = MaterialTheme.colorScheme.errorContainer,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("audio_error_banner"),
        ) {
          Text(
            text = err,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.padding(12.dp),
          )
        }
      }

      if (audioState.activeSurahId != null) {
        val sourceLabel = if (audioState.isPlayingOffline) "محلي" else "إنترنت"
        val sourceColor = if (audioState.isPlayingOffline) primary else extended.mutedText
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = if (audioState.isPlayingOffline) primary.copy(alpha = 0.10f) else MaterialTheme.colorScheme.surfaceContainerLow,
          border = BorderStroke(
            1.dp,
            if (audioState.isPlayingOffline) primary.copy(alpha = 0.35f) else extended.cardBorder.copy(alpha = 0.6f),
          ),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("audio_source_indicator"),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = "مصدر الصوت",
              style = MaterialTheme.typography.labelMedium,
              color = extended.mutedText,
            )
            Text(
              text = sourceLabel,
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.Bold,
              color = sourceColor,
            )
          }
        }
      }

      // Selected Reciter Card
      Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(AzkarDimens.BorderWidth, extended.cardBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(14.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "القارئ المختار",
              style = MaterialTheme.typography.labelSmall,
              color = extended.mutedText,
            )
            Text(
              text = selectedReciter?.reciterName ?: if (audioState.isCatalogLoading) "جاري جلب المشايخ..." else "لم يُختر قارئ",
              fontFamily = AmiriFontFamily,
              fontSize = 19.sp,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onSurface,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            if (selectedReciter != null) {
              Text(
                text = "${selectedReciter.riwayahName} • ${selectedReciter.formatAvailableBitratesAr()}",
                style = MaterialTheme.typography.bodySmall,
                color = gold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
          Spacer(modifier = Modifier.width(8.dp))
          FilledTonalButton(
            onClick = onOpenReciterPicker,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
              .height(48.dp)
              .testTag("audio_change_reciter_button"),
          ) {
            Icon(Icons.Rounded.PersonSearch, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("تغيير القارئ")
          }
        }
      }

      // Quality selection BEFORE Play or Download
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = "جودة الصوت (تُطبّق على الاستماع والتنزيل)",
          style = MaterialTheme.typography.labelLarge,
          color = extended.mutedText,
        )
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          AudioQualityTier.entries.forEach { tier ->
            val selected = audioState.selectedQualityTier == tier
            FilterChip(
              selected = selected,
              onClick = { onSelectQualityTier(tier) },
              label = { Text(tier.shortLabelAr) },
              colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = primary.copy(alpha = 0.18f),
                selectedLabelColor = primary,
              ),
              modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("audio_quality_${tier.id}"),
            )
          }
        }
        Text(
          text = audioState.selectedQualityTier.descriptionAr,
          style = MaterialTheme.typography.bodySmall,
          color = extended.mutedText,
        )
      }

      // Offline Download card for this Surah
      Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)),
        border = BorderStroke(AzkarDimens.BorderWidth, extended.cardBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          if (activeDownload != null && activeDownload.isActive) {
            val pct = if (activeDownload.progressFraction >= 0f) {
              "${toArabicIndicDigits((activeDownload.progressFraction * 100f).toInt())}٪"
            } else {
              "جاري التنزيل..."
            }
            val bytesInfo = buildString {
              append(QuranAudioJsonParser.formatFileSizeAr(activeDownload.bytesDownloaded))
              if (activeDownload.totalBytes > 0L) {
                append(" / ")
                append(QuranAudioJsonParser.formatFileSizeAr(activeDownload.totalBytes))
              }
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "جاري تنزيل سورة $surahNameAr ($pct)",
                style = MaterialTheme.typography.labelLarge,
                color = gold,
                fontWeight = FontWeight.Bold,
              )
              Text(
                text = bytesInfo,
                style = MaterialTheme.typography.bodySmall,
                color = extended.mutedText,
              )
            }
            if (activeDownload.progressFraction >= 0f) {
              LinearProgressIndicator(
                progress = { activeDownload.progressFraction },
                color = gold,
                trackColor = extended.cardBorder,
                strokeCap = StrokeCap.Round,
                modifier = Modifier
                  .fillMaxWidth()
                  .height(7.dp)
                  .clip(RoundedCornerShape(6.dp)),
              )
            } else {
              LinearProgressIndicator(
                color = gold,
                trackColor = extended.cardBorder,
                strokeCap = StrokeCap.Round,
                modifier = Modifier
                  .fillMaxWidth()
                  .height(7.dp)
                  .clip(RoundedCornerShape(6.dp)),
              )
            }
            OutlinedButton(
              onClick = { onCancelDownload(activeDownload.reciterKey, surahId) },
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("audio_cancel_download_button"),
            ) {
              Text("إلغاء التنزيل")
            }
          } else {
            val matchingSaved = savedForThisSurah.firstOrNull {
              it.qualityTier == audioState.selectedQualityTier
            } ?: savedForThisSurah.firstOrNull()

            if (matchingSaved != null) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  modifier = Modifier.weight(1f),
                ) {
                  Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = primary)
                  Column {
                    Text(
                      text = "السورة محفوظة للاستماع أوفلاين",
                      style = MaterialTheme.typography.labelLarge,
                      color = primary,
                      fontWeight = FontWeight.Bold,
                    )
                    Text(
                      text = "${matchingSaved.displayQualityAr()} • ${QuranAudioJsonParser.formatFileSizeAr(matchingSaved.fileSizeBytes)}",
                      style = MaterialTheme.typography.bodySmall,
                      color = extended.mutedText,
                    )
                  }
                }
                FilledTonalButton(
                  onClick = { onPlayDownloadedItem(matchingSaved) },
                  shape = RoundedCornerShape(12.dp),
                  modifier = Modifier.height(48.dp),
                ) {
                  Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("تشغيل أوفلاين")
                }
              }
            }

            if (activeDownload?.errorMessage != null) {
              Text(
                text = activeDownload.errorMessage,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
              )
            }

            if (matchingSaved == null || matchingSaved.qualityTier != audioState.selectedQualityTier) {
              OutlinedButton(
                onClick = onDownloadSurah,
                enabled = selectedReciter != null && selectedReciter.supportsSurah(surahId),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                  .fillMaxWidth()
                  .height(48.dp)
                  .testTag("audio_download_surah_button"),
              ) {
                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                  text = if (activeDownload?.errorMessage != null) {
                    "إعادة محاولة التنزيل (${audioState.selectedQualityTier.shortLabelAr})"
                  } else {
                    "تحميل السورة أوفلاين (${audioState.selectedQualityTier.shortLabelAr})"
                  },
                )
              }
            }
          }
        }
      }

      HorizontalDivider(color = extended.cardBorder.copy(alpha = 0.7f))

      // Playback Mode Segmented Switcher
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = "وضع التشغيل",
          style = MaterialTheme.typography.labelLarge,
          color = extended.mutedText,
        )
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
          AudioPlaybackMode.entries.forEachIndexed { idx, mode ->
            SegmentedButton(
              selected = audioState.playbackMode == mode,
              onClick = { onSelectPlaybackMode(mode) },
              shape = SegmentedButtonDefaults.itemShape(
                index = idx,
                count = AudioPlaybackMode.entries.size,
              ),
              modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("audio_mode_${mode.id}"),
              label = {
                Text(
                  text = mode.labelAr,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              },
            )
          }
        }
      }

      if (audioState.playbackMode == AudioPlaybackMode.NORMAL) {
        // Normal playback controls (Seekbar + Play/Pause/Stop + Speed)
        val isThisSurahActive = audioState.activeSurahId == surahId &&
          audioState.memorization.phase == MemorizationPhase.IDLE
        val dur = if (isThisSurahActive) audioState.durationMs else 0L
        val seekDragStateHolder = remember(surahId, audioState.activeSurahId) {
          mutableStateOf(QuranPlayerSeekDragState())
        }
        val latestDur by rememberUpdatedState(dur)
        val latestOnSeekTo by rememberUpdatedState(onSeekTo)
        LaunchedEffect(isThisSurahActive) {
          if (!isThisSurahActive) {
            seekDragStateHolder.value = seekDragStateHolder.value.reset()
          }
        }
        val pos = if (isThisSurahActive && dur > 0L) {
          seekDragStateHolder.value.displayedPositionMs(audioState.currentPositionMs, dur)
        } else {
          0L
        }

        if (isThisSurahActive && dur > 0L) {
          val sliderRange = 0f..dur.toFloat().coerceAtLeast(1f)
          val startClock = QuranAudioJsonParser.formatDurationClock(pos)
          val endClock = QuranAudioJsonParser.formatDurationClock(dur)
          Column {
            if (audioState.activeAyahId != null) {
              val repSuffix = if (audioState.activeAyahRangeEnd != null) {
                val repLabel = if (audioState.activeAyahRepeatTotal <= 0) "مفتوح" else "${toArabicIndicDigits(audioState.activeAyahRepeatIndex)}/${toArabicIndicDigits(audioState.activeAyahRepeatTotal)}"
                " • تكرار ($repLabel)"
              } else ""
              Text(
                text = "الآية الحالية: ${toArabicIndicDigits(audioState.activeAyahId)}$repSuffix",
                style = MaterialTheme.typography.labelMedium,
                color = gold,
                fontWeight = FontWeight.Bold,
              )
            }
            Slider(
              value = pos.toFloat().coerceIn(sliderRange.start, sliderRange.endInclusive),
              onValueChange = { value ->
                seekDragStateHolder.value = seekDragStateHolder.value.onDragChange(
                  newPositionMs = value.toLong(),
                  durationMs = latestDur,
                )
              },
              onValueChangeFinished = {
                val (resetState, targetMs) = seekDragStateHolder.value.onDragFinished(latestDur)
                seekDragStateHolder.value = resetState
                if (targetMs != null) {
                  latestOnSeekTo(targetMs)
                }
              },
              valueRange = sliderRange,
              colors = SliderDefaults.colors(
                thumbColor = gold,
                activeTrackColor = primary,
              ),
              modifier = Modifier
                .fillMaxWidth()
                .semantics {
                  contentDescription = "شريط تقديم وتأخير التلاوة، $startClock من $endClock"
                }
                .testTag("audio_sheet_seek_slider"),
            )
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = startClock,
                style = MaterialTheme.typography.labelMedium,
                color = extended.mutedText,
              )
              Text(
                text = endClock,
                style = MaterialTheme.typography.labelMedium,
                color = extended.mutedText,
              )
            }
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Button(
            onClick = onPlayOrToggleNormal,
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
              containerColor = extended.ctaPrimary,
              contentColor = extended.onCtaPrimary,
            ),
            modifier = Modifier
              .weight(1f)
              .height(50.dp)
              .testTag("audio_sheet_play_button"),
          ) {
            if (isThisSurahActive && audioState.isBuffering) {
              CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
            } else {
              Icon(
                imageVector = if (isThisSurahActive && audioState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = null,
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = if (isThisSurahActive && audioState.isPlaying) "إيقاف مؤقت" else "تشغيل السورة",
                fontWeight = FontWeight.Bold,
              )
            }
          }

          if (isThisSurahActive && (audioState.isPlaying || audioState.isBuffering || pos > 0L)) {
            OutlinedButton(
              onClick = onStopPlayback,
              shape = RoundedCornerShape(16.dp),
              modifier = Modifier
                .height(50.dp)
                .testTag("audio_sheet_stop_button"),
            ) {
              Icon(Icons.Rounded.Stop, contentDescription = "إيقاف")
            }
          }

          if (onOpenSleepTimer != null) {
            OutlinedButton(
              onClick = onOpenSleepTimer,
              shape = RoundedCornerShape(16.dp),
              modifier = Modifier
                .height(50.dp)
                .testTag("audio_sheet_sleep_timer_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.Bedtime,
                contentDescription = "مؤقت النوم",
                tint = if (audioState.isSleepTimerActive) gold else MaterialTheme.colorScheme.onSurface,
              )
            }
          }
        }

        if (audioState.isSleepTimerActive) {
          SleepTimerStatusBar(
            audioState = audioState,
            onAddFiveMinutes = onAddSleepTimerFiveMin,
            onCancelTimer = onCancelSleepTimer,
          )
        }

        // Speed selector
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(
            text = "السرعة:",
            style = MaterialTheme.typography.labelMedium,
            color = extended.mutedText,
          )
          listOf(0.75f to "٠.٧٥x", 1.0f to "١.٠x", 1.25f to "١.٢٥x", 1.5f to "١.٥x").forEach { (spd, label) ->
            FilterChip(
              selected = kotlin.math.abs(audioState.playbackSpeed - spd) < 0.05f,
              onClick = { onSetSpeed(spd) },
              label = { Text(label) },
              modifier = Modifier.heightIn(min = 48.dp),
            )
          }
        }
      } else {
        // Memorization "اقرأ ثم اسمع" controls
        Text(
          text = "يمنحك التطبيق مهلة لقراءة كل آية أولاً ثم يشغّلها بصوت القارئ بالتكرار المختار لتثبيت الحفظ.",
          style = MaterialTheme.typography.bodySmall,
          color = extended.mutedText,
        )

        val mem = audioState.memorization
        if (mem.phase != MemorizationPhase.IDLE && audioState.activeSurahId == surahId) {
          Card(
            shape = MaterialTheme.shapes.medium,
            colors = CardDefaults.cardColors(containerColor = extended.goldContainer),
            border = BorderStroke(1.2.dp, gold),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
          ) {
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(
                text = if (mem.phase == MemorizationPhase.READING) {
                  "الآية ${toArabicIndicDigits(mem.currentAyah)}: اقرأ الآية الآن — متبقٍ ${toArabicIndicDigits(mem.remainingReadSeconds)} ث"
                } else {
                  "الآية ${toArabicIndicDigits(mem.currentAyah)}: استمع وردد (التكرار ${toArabicIndicDigits(mem.currentRepeatIndex)} من ${toArabicIndicDigits(mem.totalRepeats)})"
                },
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
              )
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                if (mem.phase == MemorizationPhase.READING) {
                  Button(
                    onClick = onSkipMemorizationRead,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                      .weight(1f)
                      .height(48.dp),
                  ) {
                    Text("سمّع الآن")
                  }
                }
                OutlinedButton(
                  onClick = onStopPlayback,
                  shape = RoundedCornerShape(12.dp),
                  modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                ) {
                  Text("إيقاف الحفظ")
                }
              }
            }
          }
        } else {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            AyahRangeStepperCard(
              title = "من الآية",
              value = memStartAyah,
              onDecrement = {
                if (memStartAyah > 1) {
                  memStartAyah--
                  if (memEndAyah < memStartAyah) memEndAyah = memStartAyah
                }
              },
              onIncrement = {
                if (memStartAyah < totalSurahVerses) {
                  memStartAyah++
                  if (memEndAyah < memStartAyah) memEndAyah = memStartAyah
                }
              },
              modifier = Modifier.weight(1f),
            )
            AyahRangeStepperCard(
              title = "إلى الآية",
              value = memEndAyah,
              onDecrement = {
                if (memEndAyah > memStartAyah) memEndAyah--
              },
              onIncrement = {
                if (memEndAyah < totalSurahVerses) memEndAyah++
              },
              modifier = Modifier.weight(1f),
            )
          }

          Text(
            text = "مهلة القراءة قبل الاستماع:",
            style = MaterialTheme.typography.labelMedium,
            color = extended.mutedText,
          )
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            listOf(5, 8, 12, 15).forEach { sec ->
              FilterChip(
                selected = memReadSeconds == sec,
                onClick = { memReadSeconds = sec },
                label = { Text("${toArabicIndicDigits(sec)} ثوانٍ") },
                modifier = Modifier.heightIn(min = 48.dp),
              )
            }
          }

          Text(
            text = "تكرار الاستماع لكل آية:",
            style = MaterialTheme.typography.labelMedium,
            color = extended.mutedText,
          )
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            listOf(1, 2, 3, 5).forEach { rep ->
              FilterChip(
                selected = memRepeats == rep,
                onClick = { memRepeats = rep },
                label = { Text("${toArabicIndicDigits(rep)}×") },
                modifier = Modifier.heightIn(min = 48.dp),
              )
            }
          }

          Button(
            onClick = {
              onStartMemorization(memStartAyah, memEndAyah, memReadSeconds, memRepeats)
            },
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
              containerColor = extended.ctaPrimary,
              contentColor = extended.onCtaPrimary,
            ),
            modifier = Modifier
              .fillMaxWidth()
              .height(50.dp)
              .testTag("audio_mem_start_button"),
          ) {
            Icon(Icons.Rounded.Headphones, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("بدء جلسة الحفظ (اقرأ ثم اسمع)", fontWeight = FontWeight.Bold)
          }
        }
      }
    }
  }
}

@Composable
private fun AyahRangeStepperCard(
  title: String,
  value: Int,
  onDecrement: () -> Unit,
  onIncrement: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val extended = LocalAzkarColors.current
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surfaceVariant,
    border = BorderStroke(AzkarDimens.BorderWidth, extended.cardBorder),
    modifier = modifier,
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(
        text = title,
        style = MaterialTheme.typography.labelSmall,
        color = extended.mutedText,
      )
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth(),
      ) {
        IconButton(
          onClick = onDecrement,
          modifier = Modifier.size(48.dp),
        ) {
          Icon(Icons.Rounded.Remove, contentDescription = "إنقاص $title")
        }
        Text(
          text = toArabicIndicDigits(value),
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
          color = extended.gold,
        )
        IconButton(
          onClick = onIncrement,
          modifier = Modifier.size(48.dp),
        ) {
          Icon(Icons.Rounded.Add, contentDescription = "زيادة $title")
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReciterPickerBottomSheet(
  audioState: AudioPlayerUiState,
  onDismiss: () -> Unit,
  onSelectReciter: (String) -> Unit,
  onRefreshCatalog: () -> Unit,
) {
  val extended = LocalAzkarColors.current
  val primary = MaterialTheme.colorScheme.primary
  val gold = extended.gold
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

  var searchQuery by rememberSaveable { mutableStateOf("") }
  var selectedRiwayahFilter by rememberSaveable { mutableStateOf<String?>(null) }
  var onlyAyahByAyah by rememberSaveable { mutableStateOf(false) }

  val filteredReciters = remember(
    audioState.reciters,
    searchQuery,
    selectedRiwayahFilter,
    onlyAyahByAyah,
  ) {
    val q = normalizeArabicForSearch(searchQuery)
    audioState.reciters.filter { reciter ->
      val matchesRiwayah = selectedRiwayahFilter == null ||
        QuranAudioJsonParser.extractRiwayahCategory(reciter.riwayahName) == selectedRiwayahFilter
      val matchesMode = !onlyAyahByAyah || reciter.supportsDirectAyahFiles
      val matchesQuery = q.isEmpty() ||
        normalizeArabicForSearch(reciter.reciterName).contains(q) ||
        normalizeArabicForSearch(reciter.riwayahName).contains(q) ||
        reciter.englishName.lowercase().contains(q)
      matchesRiwayah && matchesMode && matchesQuery
    }
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surface,
    modifier = Modifier.testTag("audio_reciter_picker_sheet"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 18.dp)
        .padding(bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "قائمة القراء والروايات",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = if (audioState.reciters.isNotEmpty()) {
              "${toArabicIndicDigits(audioState.reciters.size)} مصحف وقارئ متاح" +
                if (audioState.catalogFromCache) " (نسخة محفوظة)" else " (محدّث)"
            } else {
              "يُجلب القراء مباشرة من الإنترنت"
            },
            style = MaterialTheme.typography.bodySmall,
            color = extended.mutedText,
          )
        }
        IconButton(
          onClick = onRefreshCatalog,
          modifier = Modifier
            .size(48.dp)
            .testTag("audio_refresh_reciters_button"),
        ) {
          Icon(Icons.Rounded.Refresh, contentDescription = "تحديث قائمة القراء", tint = primary)
        }
      }

      OutlinedTextField(
        value = searchQuery,
        onValueChange = { searchQuery = it },
        placeholder = { Text("ابحث باسم القارئ أو الرواية...") },
        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = "بحث") },
        trailingIcon = {
          if (searchQuery.isNotEmpty()) {
            IconButton(onClick = { searchQuery = "" }, modifier = Modifier.size(48.dp)) {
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
          .testTag("audio_reciter_search_input"),
      )

      LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        item(key = "filter_all") {
          FilterChip(
            selected = selectedRiwayahFilter == null && !onlyAyahByAyah,
            onClick = {
              selectedRiwayahFilter = null
              onlyAyahByAyah = false
            },
            label = { Text("الكل") },
            modifier = Modifier.heightIn(min = 48.dp),
          )
        }
        item(key = "filter_ayah") {
          FilterChip(
            selected = onlyAyahByAyah,
            onClick = { onlyAyahByAyah = !onlyAyahByAyah },
            label = { Text("تلاوة آية بآية") },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = extended.goldContainer,
              selectedLabelColor = gold,
            ),
            modifier = Modifier.heightIn(min = 48.dp),
          )
        }
        items(audioState.availableRiwayat, key = { "riwayah_$it" }) { riwayah ->
          FilterChip(
            selected = selectedRiwayahFilter == riwayah,
            onClick = {
              selectedRiwayahFilter = if (selectedRiwayahFilter == riwayah) null else riwayah
            },
            label = { Text(riwayah) },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = primary.copy(alpha = 0.16f),
              selectedLabelColor = primary,
            ),
            modifier = Modifier.heightIn(min = 48.dp),
          )
        }
      }

      if (audioState.isCatalogLoading && audioState.reciters.isEmpty()) {
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .height(220.dp),
          contentAlignment = Alignment.Center,
        ) {
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator()
            Spacer(modifier = Modifier.height(10.dp))
            Text(
              text = "جاري جلب قائمة القراء والروايات...",
              style = MaterialTheme.typography.bodySmall,
              color = extended.mutedText,
            )
          }
        }
      } else if (audioState.reciters.isEmpty()) {
        Card(
          shape = MaterialTheme.shapes.medium,
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Text(
              text = audioState.catalogError ?: "تعذر تحميل قائمة القراء",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Button(
              onClick = onRefreshCatalog,
              modifier = Modifier.height(48.dp),
            ) {
              Text("إعادة المحاولة")
            }
          }
        }
      } else if (filteredReciters.isEmpty()) {
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .padding(24.dp),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = "لا توجد نتائج مطابقة للبحث والفلترة.",
            style = MaterialTheme.typography.bodyMedium,
            color = extended.mutedText,
          )
        }
      } else {
        LazyColumn(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 420.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          items(filteredReciters, key = { it.key }) { reciter ->
            val isSelected = reciter.key == audioState.selectedReciterKey
            Surface(
              onClick = {
                onSelectReciter(reciter.key)
                onDismiss()
              },
              shape = RoundedCornerShape(16.dp),
              color = if (isSelected) extended.softPrimaryContainer else MaterialTheme.colorScheme.surfaceVariant,
              border = BorderStroke(
                width = if (isSelected) 1.5.dp else AzkarDimens.BorderWidth,
                color = if (isSelected) primary else extended.cardBorder,
              ),
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 60.dp)
                .testTag("audio_reciter_option_${reciter.key}"),
            ) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    Text(
                      text = reciter.reciterName,
                      fontFamily = AmiriFontFamily,
                      fontSize = 19.sp,
                      fontWeight = FontWeight.Bold,
                      color = MaterialTheme.colorScheme.onSurface,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                      modifier = Modifier.weight(1f, fill = false),
                    )
                    if (reciter.badgeLabelAr.isNotBlank()) {
                      Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = extended.goldContainer,
                        border = BorderStroke(0.5.dp, gold.copy(alpha = 0.45f)),
                      ) {
                        Text(
                          text = reciter.badgeLabelAr,
                          style = MaterialTheme.typography.labelSmall,
                          color = gold,
                          maxLines = 1,
                          modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                      }
                    }
                  }
                  Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Text(
                      text = reciter.riwayahName,
                      style = MaterialTheme.typography.bodySmall,
                      color = gold,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      text = "•",
                      style = MaterialTheme.typography.bodySmall,
                      color = extended.mutedText,
                    )
                    val metaText = when {
                      reciter.source == ReciterAudioSource.QURAN_COM && reciter.supportsDirectAyahFiles ->
                        "رسمي • آية بآية"
                      reciter.source == ReciterAudioSource.QURAN_COM ->
                        "مصدر رسمي • ${toArabicIndicDigits(reciter.availableSurahs.size)} سورة"
                      reciter.source == ReciterAudioSource.ALQURAN_CLOUD && reciter.hasMultiBitrateSupport ->
                        "متعدد الجودات • آية بآية"
                      reciter.source == ReciterAudioSource.ALQURAN_CLOUD ->
                        "آية بآية • ${toArabicIndicDigits(reciter.availableSurahs.size)} سورة"
                      else ->
                        "${toArabicIndicDigits(reciter.availableSurahs.size)} سورة"
                    }
                    Text(
                      text = metaText,
                      style = MaterialTheme.typography.bodySmall,
                      color = extended.mutedText,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }
                if (isSelected) {
                  Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "القارئ المختار",
                    tint = primary,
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavedDownloadsBottomSheet(
  downloadedAudios: List<DownloadedSurahAudio>,
  activeSurahId: Int?,
  isPlaying: Boolean,
  onDismiss: () -> Unit,
  onPlayDownloaded: (DownloadedSurahAudio) -> Unit,
  onDeleteDownloaded: (String) -> Unit,
  onClearAllDownloads: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surface,
    modifier = Modifier.testTag("audio_downloads_sheet"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 18.dp)
        .padding(bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = "التنزيلات المحفوظة",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
      )
      SavedAudioDownloadsList(
        downloadedAudios = downloadedAudios,
        activeSurahId = activeSurahId,
        isPlaying = isPlaying,
        onPlayDownloaded = {
          onPlayDownloaded(it)
          onDismiss()
        },
        onDeleteDownloaded = onDeleteDownloaded,
        onClearAllDownloads = onClearAllDownloads,
        listModifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 440.dp),
      )
    }
  }
}

@Composable
fun SavedAudioDownloadsList(
  downloadedAudios: List<DownloadedSurahAudio>,
  activeSurahId: Int?,
  isPlaying: Boolean,
  onPlayDownloaded: (DownloadedSurahAudio) -> Unit,
  onDeleteDownloaded: (String) -> Unit,
  onClearAllDownloads: () -> Unit,
  modifier: Modifier = Modifier,
  listModifier: Modifier = Modifier,
) {
  val extended = LocalAzkarColors.current
  val primary = MaterialTheme.colorScheme.primary
  val gold = extended.gold
  var confirmClearAll by rememberSaveable { mutableStateOf(false) }

  if (confirmClearAll) {
    AlertDialog(
      onDismissRequest = { confirmClearAll = false },
      title = { Text("مسح جميع التنزيلات") },
      text = { Text("هل تريد حذف جميع السور الصوتية المنزّلة من الجهاز؟") },
      confirmButton = {
        Button(
          onClick = {
            confirmClearAll = false
            onClearAllDownloads()
          },
        ) {
          Text("حذف الكل")
        }
      },
      dismissButton = {
        TextButton(onClick = { confirmClearAll = false }) {
          Text("إلغاء")
        }
      },
    )
  }

  val totalBytes = remember(downloadedAudios) {
    downloadedAudios.sumOf { it.fileSizeBytes }
  }

  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    if (downloadedAudios.isEmpty()) {
      Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(AzkarDimens.BorderWidth, extended.cardBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(24.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.LibraryMusic,
            contentDescription = null,
            tint = extended.mutedText,
            modifier = Modifier.size(36.dp),
          )
          Text(
            text = "لا توجد تنزيلات صوتية محفوظة بعد",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = "افتح أي سورة ثم اضغط على أيقونة التنزيل لحفظها والاستماع إليها بدون إنترنت.",
            style = MaterialTheme.typography.bodySmall,
            color = extended.mutedText,
          )
        }
      }
    } else {
      Surface(
        shape = RoundedCornerShape(16.dp),
        color = extended.softPrimaryContainer,
        border = BorderStroke(1.dp, primary.copy(alpha = 0.25f)),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "${toArabicIndicDigits(downloadedAudios.size)} سورة محفوظة",
              style = MaterialTheme.typography.titleSmall,
              color = primary,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = "المساحة المستخدمة: ${QuranAudioJsonParser.formatFileSizeAr(totalBytes)}",
              style = MaterialTheme.typography.bodySmall,
              color = extended.mutedText,
            )
          }
          TextButton(
            onClick = { confirmClearAll = true },
            modifier = Modifier.height(48.dp),
          ) {
            Text("مسح الكل", color = MaterialTheme.colorScheme.error)
          }
        }
      }

      LazyColumn(
        modifier = listModifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        items(downloadedAudios, key = { it.id }) { item ->
          DownloadedSurahCard(
            item = item,
            isCurrentlyPlaying = isPlaying && activeSurahId == item.surahId,
            onPlay = { onPlayDownloaded(item) },
            onDelete = { onDeleteDownloaded(item.id) },
          )
        }
      }
    }
  }
}

@Composable
fun DownloadedSurahCard(
  item: DownloadedSurahAudio,
  isCurrentlyPlaying: Boolean,
  onPlay: () -> Unit,
  onDelete: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val extended = LocalAzkarColors.current
  val primary = MaterialTheme.colorScheme.primary
  val gold = extended.gold

  Card(
    shape = MaterialTheme.shapes.large,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(
      width = if (isCurrentlyPlaying) 1.5.dp else AzkarDimens.BorderWidth,
      color = if (isCurrentlyPlaying) primary else extended.cardBorder,
    ),
    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    modifier = modifier
      .fillMaxWidth()
      .testTag("downloaded_audio_item_${item.surahId}"),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(start = 12.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Surface(
        onClick = onPlay,
        shape = CircleShape,
        color = if (isCurrentlyPlaying) primary else extended.softPrimaryContainer,
        modifier = Modifier
          .size(48.dp)
          .testTag("play_downloaded_${item.id}"),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = if (isCurrentlyPlaying) Icons.Rounded.GraphicEq else Icons.Rounded.PlayArrow,
            contentDescription = "تشغيل سورة ${item.surahNameAr} أوفلاين",
            tint = if (isCurrentlyPlaying) MaterialTheme.colorScheme.onPrimary else primary,
          )
        }
      }

      Spacer(modifier = Modifier.width(10.dp))

      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "سورة ${item.surahNameAr}",
          fontFamily = AmiriFontFamily,
          fontSize = 19.sp,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = "${item.reciterName} • ${item.riwayahName}",
          style = MaterialTheme.typography.bodySmall,
          color = gold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = "${item.displayQualityAr()} • ${QuranAudioJsonParser.formatFileSizeAr(item.fileSizeBytes)}",
          style = MaterialTheme.typography.labelSmall,
          color = extended.mutedText,
        )
      }

      IconButton(
        onClick = onDelete,
        modifier = Modifier
          .size(48.dp)
          .testTag("delete_downloaded_${item.id}"),
      ) {
        Icon(
          imageVector = Icons.Rounded.DeleteOutline,
          contentDescription = "حذف التلاوة المحفوظة",
          tint = MaterialTheme.colorScheme.error,
        )
      }
    }
  }
}
