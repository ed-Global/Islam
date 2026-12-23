package com.example.ui.components

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.model.AudioPlayerUiState
import com.example.model.AudioRepeatMode
import com.example.model.SurahDownloadProgress
import com.example.model.toArabicIndicDigits
import com.example.ui.theme.LocalAzkarColors

private const val ACTION_VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION"

/**
 * Adaptive bottom Quran audio player bar:
 * - WIDE (>= 600dp width & >= 400dp height): single RTL horizontal row with badge, title/reciter,
 *   transport controls, slim seek slider with timestamps (or "الآية x من y"), repeat chip, download
 *   state icon, volume slider (STREAM_MUSIC, zero permissions), and compact overflow menu.
 * - COMPACT LANDSCAPE (>= 600dp width & < 400dp height): compact-height horizontal row without
 *   volume slider.
 * - COMPACT (< 600dp width): collapsed ~72dp row + 3dp progress line, expandable via arrow button
 *   (saved via rememberSaveable) to reveal seek slider and scrollable action chips.
 */
@Composable
fun QuranPlayerBar(
  audioState: AudioPlayerUiState,
  containerWidthDp: Float,
  containerHeightDp: Float,
  activeSurahTotalVerses: Int?,
  isActiveSurahDownloaded: Boolean,
  activeSurahDownloadProgress: SurahDownloadProgress?,
  onPlayPauseToggle: () -> Unit,
  onPlayPrevSurah: () -> Unit,
  onPlayNextSurah: () -> Unit,
  onSeekTo: (Long) -> Unit,
  onCycleRepeatMode: () -> Unit,
  onDownloadActiveSurah: () -> Unit,
  onCancelActiveDownload: () -> Unit,
  onDeleteActiveDownload: () -> Unit,
  onSetSpeed: (Float) -> Unit,
  onOpenSleepTimer: () -> Unit,
  onAddSleepTimerFiveMin: () -> Unit,
  onCancelSleepTimer: () -> Unit,
  onOpenQueueEditor: () -> Unit,
  onOpenAmbientMode: () -> Unit,
  onRetryLastPlayback: () -> Unit,
  onClearMessages: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val extended = LocalAzkarColors.current
  val primary = MaterialTheme.colorScheme.primary
  val onPrimary = MaterialTheme.colorScheme.onPrimary

  val latestState by rememberUpdatedState(audioState)
  val latestOnPlayPause by rememberUpdatedState(onPlayPauseToggle)
  val latestOnPrev by rememberUpdatedState(onPlayPrevSurah)
  val latestOnNext by rememberUpdatedState(onPlayNextSurah)
  val latestOnSeekTo by rememberUpdatedState(onSeekTo)
  val latestOnCycleRepeat by rememberUpdatedState(onCycleRepeatMode)
  val latestOnDownload by rememberUpdatedState(onDownloadActiveSurah)
  val latestOnCancelDownload by rememberUpdatedState(onCancelActiveDownload)
  val latestOnDeleteDownload by rememberUpdatedState(onDeleteActiveDownload)
  val latestOnSetSpeed by rememberUpdatedState(onSetSpeed)
  val latestOnOpenSleepTimer by rememberUpdatedState(onOpenSleepTimer)
  val latestOnOpenQueueEditor by rememberUpdatedState(onOpenQueueEditor)
  val latestOnOpenAmbient by rememberUpdatedState(onOpenAmbientMode)

  val layoutMode = QuranPlayerBarLogic.layoutModeFor(containerWidthDp, containerHeightDp)
  val compactLandscape = QuranPlayerBarLogic.isCompactLandscape(containerWidthDp, containerHeightDp)
  val useHorizontalWide = layoutMode == QuranPlayerLayoutMode.WIDE || compactLandscape
  val showVolumeSlider = layoutMode == QuranPlayerLayoutMode.WIDE

  var isExpanded by rememberSaveable { mutableStateOf(false) }
  var seekDragState by remember { mutableStateOf(QuranPlayerSeekDragState()) }

  // Reset pending drag if active surah changes mid-drag
  LaunchedEffect(audioState.activeSurahId) {
    seekDragState = seekDragState.reset()
  }

  val hasActiveSurah = audioState.activeSurahId != null
  val surahBadgeText = audioState.activeSurahId?.toString() ?: "—"
  val surahTitle = if (audioState.activeSurahNameAr.isNotBlank()) {
    "سورة ${audioState.activeSurahNameAr}"
  } else {
    "اختر سورة للاستماع"
  }
  val reciterSubtitle = audioState.activeReciterName.ifBlank {
    audioState.selectedReciter()?.reciterName ?: "اختر القارئ"
  }

  val downloadDisplay = QuranPlayerBarLogic.downloadDisplayFor(
    surahNameAr = audioState.activeSurahNameAr,
    isDownloaded = isActiveSurahDownloaded,
    downloadProgress = activeSurahDownloadProgress,
  )

  val onDownloadClick = {
    if (hasActiveSurah) {
      when (downloadDisplay.visual) {
        QuranPlayerDownloadVisual.DOWNLOADING -> latestOnCancelDownload()
        QuranPlayerDownloadVisual.DOWNLOADED -> latestOnDeleteDownload()
        QuranPlayerDownloadVisual.NOT_DOWNLOADED -> latestOnDownload()
      }
    }
  }

  val bannerText = audioState.errorMessage ?: audioState.statusNotice
  val isErrorBanner = audioState.errorMessage != null

  Surface(
    color = MaterialTheme.colorScheme.surface,
    tonalElevation = 0.dp,
    shadowElevation = 4.dp,
    modifier = modifier
      .fillMaxWidth()
      .testTag("listen_fixed_player"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom)),
    ) {
      // Subtle 1dp top hairline
      HorizontalDivider(
        thickness = 1.dp,
        color = extended.cardBorder.copy(alpha = 0.85f),
      )

      // Optional transient error/notice banner
      if (!bannerText.isNullOrBlank()) {
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = if (isErrorBanner) MaterialTheme.colorScheme.errorContainer else extended.goldContainer,
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(start = 10.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = bannerText,
              style = MaterialTheme.typography.bodySmall,
              color = if (isErrorBanner) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f),
            )
            if (isErrorBanner && latestState.canRetryLastPlayback) {
              FilledTonalButton(
                onClick = onRetryLastPlayback,
                contentPadding = PaddingValues(horizontal = 10.dp),
                modifier = Modifier.heightIn(min = 48.dp),
              ) {
                Text("إعادة", fontSize = 12.sp, maxLines = 1)
              }
            }
            IconButton(
              onClick = onClearMessages,
              modifier = Modifier.size(48.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "إغلاق التنبيه",
                modifier = Modifier.size(18.dp),
              )
            }
          }
        }
      }

      if (audioState.isSleepTimerActive) {
        Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
          SleepTimerStatusBar(
            audioState = audioState,
            onAddFiveMinutes = onAddSleepTimerFiveMin,
            onCancelTimer = onCancelSleepTimer,
          )
        }
      }

      if (useHorizontalWide) {
        WidePlayerBarRow(
          audioState = audioState,
          containerWidthDp = containerWidthDp,
          surahBadgeText = surahBadgeText,
          surahTitle = surahTitle,
          reciterSubtitle = reciterSubtitle,
          activeSurahTotalVerses = activeSurahTotalVerses,
          hasActiveSurah = hasActiveSurah,
          compactLandscape = compactLandscape,
          showVolumeSlider = showVolumeSlider,
          downloadDisplay = downloadDisplay,
          seekDragState = seekDragState,
          onSeekDragStateChange = { seekDragState = it },
          onSeekCommit = { targetMs -> latestOnSeekTo(targetMs) },
          onPlayPause = { latestOnPlayPause() },
          onPrev = { latestOnPrev() },
          onNext = { latestOnNext() },
          onCycleRepeat = { latestOnCycleRepeat() },
          onDownloadClick = onDownloadClick,
          onSetSpeed = { latestOnSetSpeed(it) },
          onOpenSleepTimer = { latestOnOpenSleepTimer() },
          onOpenQueueEditor = { latestOnOpenQueueEditor() },
          onOpenAmbientMode = { latestOnOpenAmbient() },
          primary = primary,
          onPrimary = onPrimary,
          mutedText = extended.mutedText,
          cardBorder = extended.cardBorder,
        )
      } else {
        CompactPlayerBarContent(
          audioState = audioState,
          surahBadgeText = surahBadgeText,
          surahTitle = surahTitle,
          reciterSubtitle = reciterSubtitle,
          activeSurahTotalVerses = activeSurahTotalVerses,
          hasActiveSurah = hasActiveSurah,
          isExpanded = isExpanded,
          onToggleExpand = { isExpanded = !isExpanded },
          downloadDisplay = downloadDisplay,
          seekDragState = seekDragState,
          onSeekDragStateChange = { seekDragState = it },
          onSeekCommit = { targetMs -> latestOnSeekTo(targetMs) },
          onPlayPause = { latestOnPlayPause() },
          onPrev = { latestOnPrev() },
          onNext = { latestOnNext() },
          onCycleRepeat = { latestOnCycleRepeat() },
          onDownloadClick = onDownloadClick,
          onSetSpeed = { latestOnSetSpeed(it) },
          onOpenSleepTimer = { latestOnOpenSleepTimer() },
          onOpenQueueEditor = { latestOnOpenQueueEditor() },
          onOpenAmbientMode = { latestOnOpenAmbient() },
          primary = primary,
          onPrimary = onPrimary,
          mutedText = extended.mutedText,
          cardBorder = extended.cardBorder,
        )
      }
    }
  }
}

@Composable
private fun WidePlayerBarRow(
  audioState: AudioPlayerUiState,
  containerWidthDp: Float,
  surahBadgeText: String,
  surahTitle: String,
  reciterSubtitle: String,
  activeSurahTotalVerses: Int?,
  hasActiveSurah: Boolean,
  compactLandscape: Boolean,
  showVolumeSlider: Boolean,
  downloadDisplay: QuranPlayerDownloadDisplay,
  seekDragState: QuranPlayerSeekDragState,
  onSeekDragStateChange: (QuranPlayerSeekDragState) -> Unit,
  onSeekCommit: (Long) -> Unit,
  onPlayPause: () -> Unit,
  onPrev: () -> Unit,
  onNext: () -> Unit,
  onCycleRepeat: () -> Unit,
  onDownloadClick: () -> Unit,
  onSetSpeed: (Float) -> Unit,
  onOpenSleepTimer: () -> Unit,
  onOpenQueueEditor: () -> Unit,
  onOpenAmbientMode: () -> Unit,
  primary: Color,
  onPrimary: Color,
  mutedText: Color,
  cardBorder: Color,
) {
  var showOverflowMenu by remember { mutableStateOf(false) }
  val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
  val isRoomyWide = containerWidthDp >= 840f
  val showRepeatLabel = containerWidthDp >= 780f
  val useInlineSeek = containerWidthDp >= 740f
  val badgeSize = if (compactLandscape) 40.dp else 48.dp
  val verticalPad = if (compactLandscape) 6.dp else 10.dp
  val horizontalPad = if (isRoomyWide) 14.dp else 8.dp
  val itemGap = if (isRoomyWide) 10.dp else 4.dp
  val playVisualSize = if (compactLandscape) 44.dp else 48.dp
  val titleMaxWidth = when {
    isRoomyWide -> 168.dp
    containerWidthDp >= 720f -> 116.dp
    else -> 88.dp
  }
  val volumeSliderWidth = if (isRoomyWide) 96.dp else 64.dp

  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = horizontalPad, vertical = verticalPad)
      .heightIn(min = if (compactLandscape) 56.dp else 64.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(itemGap),
  ) {
    // 1) Surah badge (48dp rounded square, primary 15% bg)
    SurahNumberBadge(
      text = surahBadgeText,
      size = badgeSize,
      primary = primary,
    )

    // 2) Surah title & reciter subtitle (1 line each with ellipsis)
    Column(
      modifier = Modifier.widthIn(min = 68.dp, max = titleMaxWidth),
      verticalArrangement = Arrangement.Center,
    ) {
      Text(
        text = surahTitle,
        fontSize = 16.sp,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = reciterSubtitle,
        fontSize = 13.sp,
        color = mutedText,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }

    // 3) Previous / Play-Pause / Next cluster
    Row(verticalAlignment = Alignment.CenterVertically) {
      IconButton(
        onClick = onPrev,
        enabled = hasActiveSurah,
        modifier = Modifier
          .size(48.dp)
          .testTag("listen_prev_surah"),
      ) {
        Icon(
          imageVector = Icons.Rounded.SkipPrevious,
          contentDescription = "السورة السابقة",
          tint = if (hasActiveSurah) MaterialTheme.colorScheme.onSurface else mutedText.copy(alpha = 0.4f),
          modifier = Modifier
            .size(24.dp)
            .graphicsLayer { if (isRtl) scaleX = -1f },
        )
      }

      PlayerPlayPauseButton(
        isPlaying = audioState.isPlaying,
        isBuffering = audioState.isBuffering,
        visualSize = playVisualSize,
        primary = primary,
        onPrimary = onPrimary,
        onClick = onPlayPause,
      )

      IconButton(
        onClick = onNext,
        enabled = hasActiveSurah,
        modifier = Modifier
          .size(48.dp)
          .testTag("listen_next_surah"),
      ) {
        Icon(
          imageVector = Icons.Rounded.SkipNext,
          contentDescription = "السورة التالية",
          tint = if (hasActiveSurah) MaterialTheme.colorScheme.onSurface else mutedText.copy(alpha = 0.4f),
          modifier = Modifier
            .size(24.dp)
            .graphicsLayer { if (isRtl) scaleX = -1f },
        )
      }
    }

    // 4) Progress slider with timestamps OR "الآية x من y"
    Box(
      modifier = Modifier
        .weight(1f)
        .padding(horizontal = 4.dp),
      contentAlignment = Alignment.Center,
    ) {
      PlayerSeekSection(
        audioState = audioState,
        activeSurahTotalVerses = activeSurahTotalVerses,
        hasActiveSurah = hasActiveSurah,
        seekDragState = seekDragState,
        onSeekDragStateChange = onSeekDragStateChange,
        onSeekCommit = onSeekCommit,
        inlineWide = useInlineSeek,
        primary = primary,
        mutedText = mutedText,
        trackInactiveColor = cardBorder,
      )
    }

    // 5) Repeat chip ("تكرار نفس السورة" / "تكرار الكل" / "بدون تكرار")
    val repeatActive = audioState.repeatMode != AudioRepeatMode.OFF
    val repeatIcon = if (audioState.repeatMode == AudioRepeatMode.REPEAT_SURAH) {
      Icons.Rounded.RepeatOne
    } else {
      Icons.Rounded.Repeat
    }
    val repeatLabel = QuranPlayerBarLogic.repeatModeChipLabel(audioState.repeatMode)
    val repeatDesc = QuranPlayerBarLogic.repeatModeContentDescription(audioState.repeatMode)

    if (showRepeatLabel) {
      Surface(
        onClick = onCycleRepeat,
        shape = RoundedCornerShape(12.dp),
        color = if (repeatActive) primary.copy(alpha = 0.14f) else Color.Transparent,
        modifier = Modifier
          .heightIn(min = 48.dp)
          .semantics { contentDescription = repeatDesc }
          .testTag("listen_repeat_mode_button"),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Icon(
            imageVector = repeatIcon,
            contentDescription = null,
            tint = if (repeatActive) primary else mutedText,
            modifier = Modifier.size(20.dp),
          )
          Text(
            text = repeatLabel,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (repeatActive) FontWeight.SemiBold else FontWeight.Normal,
            color = if (repeatActive) primary else mutedText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 128.dp),
          )
        }
      }
    } else {
      IconButton(
        onClick = onCycleRepeat,
        modifier = Modifier
          .size(48.dp)
          .semantics { contentDescription = repeatDesc }
          .testTag("listen_repeat_mode_button"),
      ) {
        Icon(
          imageVector = repeatIcon,
          contentDescription = null,
          tint = if (repeatActive) primary else mutedText,
          modifier = Modifier.size(22.dp),
        )
      }
    }

    // 6) Download icon reflecting state
    PlayerDownloadIconButton(
      enabled = hasActiveSurah,
      display = downloadDisplay,
      primary = primary,
      mutedText = mutedText,
      onClick = onDownloadClick,
    )

    // 7) Volume icon + STREAM_MUSIC slider (WIDE tablet only)
    if (showVolumeSlider) {
      PlayerVolumeControl(
        sliderWidth = volumeSliderWidth,
        primary = primary,
        mutedText = mutedText,
        trackInactiveColor = cardBorder,
      )
    }

    // Compact overflow menu for Speed / Sleep Timer / Queue Editor / Ambient Fullscreen
    Box {
      IconButton(
        onClick = { showOverflowMenu = true },
        modifier = Modifier
          .size(48.dp)
          .testTag("listen_player_more_button"),
      ) {
        Icon(
          imageVector = Icons.Rounded.MoreVert,
          contentDescription = "خيارات المشغّل",
          tint = mutedText,
          modifier = Modifier.size(20.dp),
        )
      }
      DropdownMenu(
        expanded = showOverflowMenu,
        onDismissRequest = { showOverflowMenu = false },
      ) {
        DropdownMenuItem(
          text = { Text("سرعة التشغيل: ${audioState.playbackSpeed}×") },
          leadingIcon = { Icon(Icons.Rounded.Speed, contentDescription = null, modifier = Modifier.size(18.dp)) },
          onClick = {
            showOverflowMenu = false
            onSetSpeed(QuranPlayerBarLogic.nextSpeed(audioState.playbackSpeed))
          },
        )
        DropdownMenuItem(
          text = {
            Text(if (audioState.isSleepTimerActive) "مؤقت النوم (نشط)" else "مؤقت النوم")
          },
          leadingIcon = { Icon(Icons.Rounded.Bedtime, contentDescription = null, modifier = Modifier.size(18.dp)) },
          onClick = {
            showOverflowMenu = false
            onOpenSleepTimer()
          },
        )
        DropdownMenuItem(
          text = { Text("قائمة التشغيل") },
          leadingIcon = {
            Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = null, modifier = Modifier.size(18.dp))
          },
          onClick = {
            showOverflowMenu = false
            onOpenQueueEditor()
          },
        )
        DropdownMenuItem(
          text = { Text("وضع ملء الشاشة الهادئ") },
          leadingIcon = { Icon(Icons.Rounded.Fullscreen, contentDescription = null, modifier = Modifier.size(18.dp)) },
          onClick = {
            showOverflowMenu = false
            onOpenAmbientMode()
          },
        )
      }
    }
  }
}

@Composable
private fun CompactPlayerBarContent(
  audioState: AudioPlayerUiState,
  surahBadgeText: String,
  surahTitle: String,
  reciterSubtitle: String,
  activeSurahTotalVerses: Int?,
  hasActiveSurah: Boolean,
  isExpanded: Boolean,
  onToggleExpand: () -> Unit,
  downloadDisplay: QuranPlayerDownloadDisplay,
  seekDragState: QuranPlayerSeekDragState,
  onSeekDragStateChange: (QuranPlayerSeekDragState) -> Unit,
  onSeekCommit: (Long) -> Unit,
  onPlayPause: () -> Unit,
  onPrev: () -> Unit,
  onNext: () -> Unit,
  onCycleRepeat: () -> Unit,
  onDownloadClick: () -> Unit,
  onSetSpeed: (Float) -> Unit,
  onOpenSleepTimer: () -> Unit,
  onOpenQueueEditor: () -> Unit,
  onOpenAmbientMode: () -> Unit,
  primary: Color,
  onPrimary: Color,
  mutedText: Color,
  cardBorder: Color,
) {
  val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
  val progressRatio = QuranPlayerBarLogic.progressFraction(
    positionMs = if (seekDragState.isDragging) seekDragState.dragPositionMs else audioState.currentPositionMs,
    durationMs = audioState.durationMs,
  )

  Column(modifier = Modifier.fillMaxWidth()) {
    // Collapsed main row (~72dp total with 3dp bar)
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(min = 68.dp)
        .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      SurahNumberBadge(
        text = surahBadgeText,
        size = 40.dp,
        primary = primary,
      )

      Spacer(modifier = Modifier.width(8.dp))

      Column(
        modifier = Modifier
          .weight(1f)
          .padding(end = 4.dp),
        verticalArrangement = Arrangement.Center,
      ) {
        Text(
          text = surahTitle,
          fontSize = 15.sp,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = reciterSubtitle,
          fontSize = 12.sp,
          color = mutedText,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      IconButton(
        onClick = onPrev,
        enabled = hasActiveSurah,
        modifier = Modifier
          .size(48.dp)
          .testTag("listen_prev_surah"),
      ) {
        Icon(
          imageVector = Icons.Rounded.SkipPrevious,
          contentDescription = "السورة السابقة",
          tint = if (hasActiveSurah) MaterialTheme.colorScheme.onSurface else mutedText.copy(alpha = 0.4f),
          modifier = Modifier
            .size(22.dp)
            .graphicsLayer { if (isRtl) scaleX = -1f },
        )
      }

      PlayerPlayPauseButton(
        isPlaying = audioState.isPlaying,
        isBuffering = audioState.isBuffering,
        visualSize = 44.dp,
        primary = primary,
        onPrimary = onPrimary,
        onClick = onPlayPause,
      )

      IconButton(
        onClick = onNext,
        enabled = hasActiveSurah,
        modifier = Modifier
          .size(48.dp)
          .testTag("listen_next_surah"),
      ) {
        Icon(
          imageVector = Icons.Rounded.SkipNext,
          contentDescription = "السورة التالية",
          tint = if (hasActiveSurah) MaterialTheme.colorScheme.onSurface else mutedText.copy(alpha = 0.4f),
          modifier = Modifier
            .size(22.dp)
            .graphicsLayer { if (isRtl) scaleX = -1f },
        )
      }

      IconButton(
        onClick = onToggleExpand,
        modifier = Modifier
          .size(48.dp)
          .testTag("listen_player_expand_button"),
      ) {
        Icon(
          imageVector = if (isExpanded) Icons.Rounded.KeyboardArrowDown else Icons.Rounded.KeyboardArrowUp,
          contentDescription = if (isExpanded) "طي شريط المشغّل" else "توسيع شريط المشغّل",
          tint = mutedText,
          modifier = Modifier.size(22.dp),
        )
      }
    }

    // Thin 3dp display-only progress line across full width when collapsed
    if (!isExpanded) {
      LinearProgressIndicator(
        progress = { progressRatio },
        color = primary,
        trackColor = cardBorder.copy(alpha = 0.45f),
        modifier = Modifier
          .fillMaxWidth()
          .height(3.dp)
          .testTag("listen_compact_progress_line"),
      )
    }

    // Expandable panel: draggable seek bar + horizontally scrollable action chips
    AnimatedVisibility(
      visible = isExpanded,
      enter = expandVertically(),
      exit = shrinkVertically(),
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        HorizontalDivider(color = cardBorder.copy(alpha = 0.5f))

        PlayerSeekSection(
          audioState = audioState,
          activeSurahTotalVerses = activeSurahTotalVerses,
          hasActiveSurah = hasActiveSurah,
          seekDragState = seekDragState,
          onSeekDragStateChange = onSeekDragStateChange,
          onSeekCommit = onSeekCommit,
          inlineWide = false,
          primary = primary,
          mutedText = mutedText,
          trackInactiveColor = cardBorder,
        )

        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          val repeatActive = audioState.repeatMode != AudioRepeatMode.OFF
          val repeatIcon = if (audioState.repeatMode == AudioRepeatMode.REPEAT_SURAH) {
            Icons.Rounded.RepeatOne
          } else {
            Icons.Rounded.Repeat
          }
          CompactActionChip(
            label = QuranPlayerBarLogic.repeatModeChipLabel(audioState.repeatMode),
            icon = repeatIcon,
            active = repeatActive,
            contentDescriptionAr = QuranPlayerBarLogic.repeatModeContentDescription(audioState.repeatMode),
            primary = primary,
            mutedText = mutedText,
            borderColor = cardBorder,
            onClick = onCycleRepeat,
            testTag = "listen_repeat_mode_button",
          )

          CompactDownloadChip(
            display = downloadDisplay,
            enabled = hasActiveSurah,
            primary = primary,
            mutedText = mutedText,
            borderColor = cardBorder,
            onClick = onDownloadClick,
          )

          val speedActive = kotlin.math.abs(audioState.playbackSpeed - 1.0f) >= 0.05f
          CompactActionChip(
            label = "السرعة ${audioState.playbackSpeed}×",
            icon = Icons.Rounded.Speed,
            active = speedActive,
            contentDescriptionAr = "سرعة التشغيل الحالية ${audioState.playbackSpeed}×. اضغط للتبديل",
            primary = primary,
            mutedText = mutedText,
            borderColor = cardBorder,
            onClick = { onSetSpeed(QuranPlayerBarLogic.nextSpeed(audioState.playbackSpeed)) },
            testTag = "listen_speed_chip",
          )

          CompactActionChip(
            label = if (audioState.isSleepTimerActive) "المؤقت نشط" else "مؤقت النوم",
            icon = Icons.Rounded.Bedtime,
            active = audioState.isSleepTimerActive,
            contentDescriptionAr = if (audioState.isSleepTimerActive) "مؤقت النوم نشط. اضغط للتعديل" else "فتح مؤقت النوم",
            primary = primary,
            mutedText = mutedText,
            borderColor = cardBorder,
            onClick = onOpenSleepTimer,
            testTag = "listen_sleep_timer_chip",
          )

          CompactActionChip(
            label = "قائمة التشغيل",
            icon = Icons.AutoMirrored.Rounded.QueueMusic,
            active = false,
            contentDescriptionAr = "فتح قائمة التشغيل وإعادة الترتيب",
            primary = primary,
            mutedText = mutedText,
            borderColor = cardBorder,
            onClick = onOpenQueueEditor,
            testTag = "listen_queue_editor_chip",
          )

          CompactActionChip(
            label = "ملء الشاشة",
            icon = Icons.Rounded.Fullscreen,
            active = false,
            contentDescriptionAr = "فتح وضع الاستماع الهادئ بملء الشاشة",
            primary = primary,
            mutedText = mutedText,
            borderColor = cardBorder,
            onClick = onOpenAmbientMode,
            testTag = "listen_fullscreen_chip",
          )
        }
      }
    }
  }
}

@Composable
private fun SurahNumberBadge(
  text: String,
  size: Dp,
  primary: Color,
) {
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = primary.copy(alpha = 0.15f),
    modifier = Modifier
      .size(size)
      .semantics {
        contentDescription = if (text == "—") "لا توجد سورة نشطة" else "سورة رقم $text"
      },
  ) {
    Box(contentAlignment = Alignment.Center) {
      Text(
        text = text,
        color = primary,
        fontWeight = FontWeight.Bold,
        fontSize = if (size >= 48.dp) 16.sp else 14.sp,
        maxLines = 1,
      )
    }
  }
}

@Composable
private fun PlayerPlayPauseButton(
  isPlaying: Boolean,
  isBuffering: Boolean,
  visualSize: Dp,
  primary: Color,
  onPrimary: Color,
  onClick: () -> Unit,
) {
  Box(
    contentAlignment = Alignment.Center,
    modifier = Modifier
      .size(48.dp)
      .clip(CircleShape)
      .clickable(onClick = onClick)
      .testTag("listen_play_pause_button"),
  ) {
    Surface(
      shape = CircleShape,
      color = primary,
      modifier = Modifier.size(visualSize),
    ) {
      Box(contentAlignment = Alignment.Center) {
        when {
          isBuffering -> CircularProgressIndicator(
            strokeWidth = 2.5.dp,
            color = onPrimary,
            modifier = Modifier.size(20.dp),
          )
          isPlaying -> Icon(
            imageVector = Icons.Rounded.Pause,
            contentDescription = "إيقاف مؤقت",
            tint = onPrimary,
            modifier = Modifier.size(24.dp),
          )
          else -> Icon(
            imageVector = Icons.Rounded.PlayArrow,
            contentDescription = "تشغيل",
            tint = onPrimary,
            modifier = Modifier.size(24.dp),
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlayerSeekSection(
  audioState: AudioPlayerUiState,
  activeSurahTotalVerses: Int?,
  hasActiveSurah: Boolean,
  seekDragState: QuranPlayerSeekDragState,
  onSeekDragStateChange: (QuranPlayerSeekDragState) -> Unit,
  onSeekCommit: (Long) -> Unit,
  inlineWide: Boolean,
  primary: Color,
  mutedText: Color,
  trackInactiveColor: Color,
) {
  val durationMs = audioState.durationMs
  val latestSeekState by rememberUpdatedState(seekDragState)
  val latestDurationMs by rememberUpdatedState(durationMs)
  val ayahLabel = QuranPlayerBarLogic.ayahProgressLabel(audioState.activeAyahId, activeSurahTotalVerses)

  if (hasActiveSurah && durationMs > 0L) {
    val displayedMs = seekDragState.displayedPositionMs(audioState.currentPositionMs, durationMs)
    val startClock = QuranPlayerBarLogic.formatPlayerTime(displayedMs)
    val endClock = QuranPlayerBarLogic.formatPlayerTime(durationMs)
    val sliderRange = 0f..durationMs.toFloat().coerceAtLeast(1f)
    val interactionSource = remember { MutableInteractionSource() }

    val sliderComposable: @Composable (Modifier) -> Unit = { mod ->
      Slider(
        value = displayedMs.toFloat().coerceIn(sliderRange.start, sliderRange.endInclusive),
        onValueChange = { value ->
          onSeekDragStateChange(latestSeekState.onDragChange(value.toLong(), latestDurationMs))
        },
        onValueChangeFinished = {
          val (resetState, targetMs) = latestSeekState.onDragFinished(latestDurationMs)
          onSeekDragStateChange(resetState)
          if (targetMs != null) {
            onSeekCommit(targetMs)
          }
        },
        valueRange = sliderRange,
        interactionSource = interactionSource,
        thumb = {
          Box(
            modifier = Modifier
              .size(12.dp)
              .clip(CircleShape)
              .background(primary),
          )
        },
        track = { sliderState ->
          val frac = QuranPlayerBarLogic.progressFraction(
            sliderState.value.toLong(),
            latestDurationMs,
          )
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .height(4.dp)
              .clip(CircleShape)
              .background(trackInactiveColor.copy(alpha = 0.65f)),
          ) {
            Box(
              modifier = Modifier
                .fillMaxWidth(frac)
                .height(4.dp)
                .clip(CircleShape)
                .background(primary),
            )
          }
        },
        modifier = mod
          .semantics {
            contentDescription = "شريط تقدم التلاوة، $startClock من $endClock"
          }
          .testTag("listen_seek_slider"),
      )
    }

    if (inlineWide) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          text = startClock,
          fontSize = 12.sp,
          color = mutedText,
          maxLines = 1,
        )
        sliderComposable(Modifier.weight(1f))
        Text(
          text = endClock,
          fontSize = 12.sp,
          color = mutedText,
          maxLines = 1,
        )
      }
    } else {
      Column(modifier = Modifier.fillMaxWidth()) {
        sliderComposable(Modifier.fillMaxWidth())
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(text = startClock, fontSize = 12.sp, color = mutedText, maxLines = 1)
          if (ayahLabel != null) {
            Text(
              text = ayahLabel,
              fontSize = 12.sp,
              fontWeight = FontWeight.SemiBold,
              color = primary,
              maxLines = 1,
            )
          }
          Text(text = endClock, fontSize = 12.sp, color = mutedText, maxLines = 1)
        }
      }
    }
  } else {
    val fallbackText = when {
      !hasActiveSurah -> "00:00"
      ayahLabel != null -> ayahLabel
      else -> "00:00 / 00:00"
    }
    Text(
      text = fallbackText,
      fontSize = 13.sp,
      fontWeight = if (ayahLabel != null) FontWeight.SemiBold else FontWeight.Normal,
      color = if (ayahLabel != null) primary else mutedText,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.testTag("listen_ayah_progress_label"),
    )
  }
}

@Composable
private fun PlayerDownloadIconButton(
  enabled: Boolean,
  display: QuranPlayerDownloadDisplay,
  primary: Color,
  mutedText: Color,
  onClick: () -> Unit,
) {
  IconButton(
    onClick = onClick,
    enabled = enabled,
    modifier = Modifier
      .size(48.dp)
      .testTag("listen_player_download_button"),
  ) {
    when (display.visual) {
      QuranPlayerDownloadVisual.DOWNLOADING -> {
        val frac = display.progressFraction
        if (frac != null) {
          CircularProgressIndicator(
            progress = { frac },
            strokeWidth = 2.5.dp,
            color = primary,
            modifier = Modifier
              .size(20.dp)
              .semantics { contentDescription = display.contentDescriptionAr },
          )
        } else {
          CircularProgressIndicator(
            strokeWidth = 2.5.dp,
            color = primary,
            modifier = Modifier
              .size(20.dp)
              .semantics { contentDescription = display.contentDescriptionAr },
          )
        }
      }
      QuranPlayerDownloadVisual.DOWNLOADED -> Icon(
        imageVector = Icons.Rounded.DownloadDone,
        contentDescription = display.contentDescriptionAr,
        tint = if (enabled) primary else mutedText.copy(alpha = 0.4f),
        modifier = Modifier.size(22.dp),
      )
      QuranPlayerDownloadVisual.NOT_DOWNLOADED -> Icon(
        imageVector = Icons.Rounded.Download,
        contentDescription = display.contentDescriptionAr,
        tint = if (enabled) mutedText else mutedText.copy(alpha = 0.4f),
        modifier = Modifier.size(22.dp),
      )
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlayerVolumeControl(
  sliderWidth: Dp,
  primary: Color,
  mutedText: Color,
  trackInactiveColor: Color,
) {
  val context = LocalContext.current
  val audioManager = remember(context) {
    runCatching { context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }.getOrNull()
  }
  val maxVolume = remember(audioManager) {
    runCatching { audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15 }
      .getOrDefault(15)
      .coerceAtLeast(1)
  }
  var currentVolume by remember(audioManager) {
    mutableIntStateOf(
      runCatching { audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: maxVolume }
        .getOrDefault(maxVolume)
        .coerceIn(0, maxVolume),
    )
  }
  var lastNonZeroVolume by remember { mutableIntStateOf(currentVolume.coerceAtLeast(1)) }
  var sliderValue by remember { mutableFloatStateOf(currentVolume.toFloat() / maxVolume.toFloat()) }

  DisposableEffect(audioManager, context) {
    if (audioManager == null) {
      return@DisposableEffect onDispose {}
    }
    val receiver = object : BroadcastReceiver() {
      override fun onReceive(ctx: Context?, intent: Intent?) {
        val vol = runCatching { audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) }
          .getOrNull() ?: return
        val clamped = vol.coerceIn(0, maxVolume)
        currentVolume = clamped
        if (clamped > 0) lastNonZeroVolume = clamped
        sliderValue = clamped.toFloat() / maxVolume.toFloat()
      }
    }
    runCatching {
      ContextCompat.registerReceiver(
        context,
        receiver,
        IntentFilter(ACTION_VOLUME_CHANGED),
        ContextCompat.RECEIVER_NOT_EXPORTED,
      )
    }
    onDispose {
      runCatching { context.unregisterReceiver(receiver) }
    }
  }

  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(2.dp),
    modifier = Modifier.testTag("listen_volume_control"),
  ) {
    IconButton(
      onClick = {
        val manager = audioManager ?: return@IconButton
        val target = if (currentVolume > 0) {
          lastNonZeroVolume = currentVolume
          0
        } else {
          lastNonZeroVolume.coerceIn(1, maxVolume)
        }
        runCatching { manager.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0) }
        currentVolume = target
        sliderValue = target.toFloat() / maxVolume.toFloat()
      },
      modifier = Modifier.size(48.dp),
    ) {
      Icon(
        imageVector = if (currentVolume == 0) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
        contentDescription = if (currentVolume == 0) "إلغاء كتم الصوت" else "كتم الصوت",
        tint = mutedText,
        modifier = Modifier.size(20.dp),
      )
    }

    Slider(
      value = sliderValue.coerceIn(0f, 1f),
      onValueChange = { value ->
        val clamped = value.coerceIn(0f, 1f)
        sliderValue = clamped
        val target = kotlin.math.round(clamped * maxVolume).toInt().coerceIn(0, maxVolume)
        currentVolume = target
        if (target > 0) lastNonZeroVolume = target
        runCatching { audioManager?.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0) }
      },
      thumb = {
        Box(
          modifier = Modifier
            .size(12.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.onSurface),
        )
      },
      track = { state ->
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .height(4.dp)
            .clip(CircleShape)
            .background(trackInactiveColor.copy(alpha = 0.65f)),
        ) {
          Box(
            modifier = Modifier
              .fillMaxWidth(state.value.coerceIn(0f, 1f))
              .height(4.dp)
              .clip(CircleShape)
              .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)),
          )
        }
      },
      colors = SliderDefaults.colors(
        activeTrackColor = primary,
        thumbColor = primary,
      ),
      modifier = Modifier
        .width(sliderWidth)
        .semantics {
          contentDescription = "مستوى صوت الوسائط ${toArabicIndicDigits((sliderValue * 100).toInt())} بالمئة"
        },
    )
  }
}

@Composable
private fun CompactActionChip(
  label: String,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  active: Boolean,
  contentDescriptionAr: String,
  primary: Color,
  mutedText: Color,
  borderColor: Color,
  onClick: () -> Unit,
  testTag: String,
) {
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(14.dp),
    color = if (active) primary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
    border = BorderStroke(1.dp, if (active) primary.copy(alpha = 0.6f) else borderColor.copy(alpha = 0.7f)),
    modifier = Modifier
      .heightIn(min = 48.dp)
      .semantics { contentDescription = contentDescriptionAr }
      .testTag(testTag),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = if (active) primary else mutedText,
        modifier = Modifier.size(18.dp),
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        color = if (active) primary else MaterialTheme.colorScheme.onSurface,
        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
        maxLines = 1,
      )
    }
  }
}

@Composable
private fun CompactDownloadChip(
  display: QuranPlayerDownloadDisplay,
  enabled: Boolean,
  primary: Color,
  mutedText: Color,
  borderColor: Color,
  onClick: () -> Unit,
) {
  val active = display.visual != QuranPlayerDownloadVisual.NOT_DOWNLOADED
  Surface(
    onClick = onClick,
    enabled = enabled,
    shape = RoundedCornerShape(14.dp),
    color = if (active) primary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
    border = BorderStroke(1.dp, if (active) primary.copy(alpha = 0.6f) else borderColor.copy(alpha = 0.7f)),
    modifier = Modifier
      .heightIn(min = 48.dp)
      .semantics { contentDescription = display.contentDescriptionAr }
      .testTag("listen_player_download_chip"),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      when (display.visual) {
        QuranPlayerDownloadVisual.DOWNLOADING -> CircularProgressIndicator(
          strokeWidth = 2.dp,
          color = primary,
          modifier = Modifier.size(16.dp),
        )
        QuranPlayerDownloadVisual.DOWNLOADED -> Icon(
          imageVector = Icons.Rounded.DownloadDone,
          contentDescription = null,
          tint = primary,
          modifier = Modifier.size(18.dp),
        )
        QuranPlayerDownloadVisual.NOT_DOWNLOADED -> Icon(
          imageVector = Icons.Rounded.Download,
          contentDescription = null,
          tint = if (enabled) mutedText else mutedText.copy(alpha = 0.4f),
          modifier = Modifier.size(18.dp),
        )
      }
      Text(
        text = display.labelAr,
        style = MaterialTheme.typography.labelLarge,
        color = when {
          !enabled -> mutedText.copy(alpha = 0.45f)
          active -> primary
          else -> MaterialTheme.colorScheme.onSurface
        },
        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
        maxLines = 1,
      )
    }
  }
}
