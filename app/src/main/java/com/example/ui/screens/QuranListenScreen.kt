package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PersonSearch
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.VerticalAlignBottom
import androidx.compose.material.icons.rounded.VerticalAlignTop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.TextButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.compose.material.icons.rounded.Download
import androidx.compose.ui.draw.alpha
import com.example.audio.QuranAudioPlayerController
import com.example.audio.QuranDownloadLogic
import com.example.audio.QuranQueueManager
import com.example.audio.QuranQueueMode
import kotlinx.coroutines.delay
import com.example.model.AudioPlayerUiState
import com.example.model.AudioRepeatMode
import com.example.model.DownloadedSurahAudio
import com.example.model.FullDownloadQueueState
import com.example.model.SurahDownloadProgress
import com.example.model.SurahSummary
import com.example.model.toArabicIndicDigits
import com.example.ui.components.ArabesqueHeaderBackground
import com.example.ui.components.ConfirmDeleteSingleSurahDialog
import com.example.ui.components.FullQuranDownloadCard
import com.example.ui.components.ReciterPickerBottomSheet
import com.example.ui.components.SharedSurahListControlsBar
import com.example.ui.components.SharedSurahRowCard
import com.example.ui.components.SleepTimerBottomSheet
import com.example.ui.components.SleepTimerStatusBar
import com.example.ui.components.SurahRowMode
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.AzkarDimens
import com.example.ui.theme.LocalAzkarColors
import com.example.util.QuranAudioJsonParser
import com.example.viewmodel.ListScrollPosition
import com.example.viewmodel.normalizeArabicForSearch
import java.util.Locale
import kotlinx.coroutines.flow.distinctUntilChanged

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuranListenScreen(
  surahs: List<SurahSummary>,
  audioState: AudioPlayerUiState,
  downloadedAudios: List<DownloadedSurahAudio>,
  onPlaySurah: (surahId: Int, surahNameAr: String) -> Unit,
  onResumeLastListen: () -> Unit,
  onPause: () -> Unit,
  onResume: () -> Unit,
  onPlayPauseToggle: (() -> Unit)? = null,
  onSeekTo: (Long) -> Unit,
  onSeekRelative: (Long) -> Unit,
  onPlayPrevSurah: () -> Unit,
  onPlayNextSurah: () -> Unit,
  onSetSpeed: (Float) -> Unit,
  onToggleAutoAdvance: (Boolean) -> Unit,
  onCycleRepeatMode: () -> Unit,
  onSelectReciter: (String) -> Unit,
  onRefreshReciters: () -> Unit,
  onStartSleepTimerMinutes: (Int) -> Unit,
  onStartSleepTimerUntilSurahEnd: () -> Unit,
  onAddSleepTimerFiveMin: () -> Unit,
  onCancelSleepTimer: () -> Unit,
  onRetryLastPlayback: () -> Unit,
  onClearMessages: () -> Unit,
  onBack: () -> Unit,
  initialScroll: ListScrollPosition = ListScrollPosition(),
  initialSearchQuery: String = "",
  onSaveScroll: (Int, Int) -> Unit = { _, _ -> },
  onSaveSearchQuery: (String) -> Unit = {},
  downloadProgressMap: Map<String, SurahDownloadProgress> = emptyMap(),
  downloadQueueState: FullDownloadQueueState = FullDownloadQueueState(),
  onToggleOfflineMode: (Boolean) -> Unit = {},
  onTapOfflineNotDownloaded: () -> Unit = {},
  onStartFullQuranDownload: () -> Unit = {},
  onPauseFullQuranDownload: () -> Unit = {},
  onResumeFullQuranDownload: () -> Unit = {},
  onCancelFullQuranDownload: () -> Unit = {},
  onRetryFailedFullQuranDownloads: () -> Unit = {},
  onDismissFullQuranDownloadSummary: () -> Unit = {},
  onDownloadSingleSurah: (surahId: Int, surahNameAr: String) -> Unit = { _, _ -> },
  onCancelSingleSurah: (reciterKey: String, surahId: Int) -> Unit = { _, _ -> },
  onDeleteSingleSurah: (reciterKey: String, surahId: Int) -> Unit = { _, _ -> },
  onOpenAmbientMode: () -> Unit = {},
  onOpenRecitersScreen: () -> Unit = {},
  onSetQueueMode: (QuranQueueMode) -> Unit = {},
  onToggleShuffleMode: () -> Unit = {},
  onReshuffleQueue: () -> Unit = {},
  onMoveActiveQueueItem: (fromIndex: Int, toIndex: Int) -> Unit = { _, _ -> },
  onMoveActiveQueueItemToFirst: (fromIndex: Int) -> Unit = {},
  onMoveActiveQueueItemToLast: (fromIndex: Int) -> Unit = {},
  onRemoveSurahFromActiveQueue: (surahId: Int) -> Unit = {},
  onResetQueueToOriginal: () -> Unit = {},
  onMoveCustomQueueItem: (fromIndex: Int, toIndex: Int) -> Unit = { _, _ -> },
  onToggleCustomSurahExcluded: (surahId: Int) -> Unit = {},
  onResetCustomQueueToMushaf: () -> Unit = {},
  onReverseCustomQueueOrder: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  var searchQuery by rememberSaveable { mutableStateOf(initialSearchQuery) }
  var downloadedOnlyFilter by rememberSaveable { mutableStateOf(false) }
  var showReciterPicker by rememberSaveable { mutableStateOf(false) }
  var showSleepTimerSheet by rememberSaveable { mutableStateOf(false) }
  var showSpeedRow by rememberSaveable { mutableStateOf(false) }
  var showQueueEditor by rememberSaveable { mutableStateOf(false) }
  var isInlineReorderMode by rememberSaveable { mutableStateOf(false) }
  var showReshuffleConfirm by remember { mutableStateOf(false) }
  var showResetOrderConfirm by remember { mutableStateOf(false) }
  var expandedMenuSurahId by remember { mutableStateOf<Int?>(null) }
  var pendingDeleteSurah by remember { mutableStateOf<Pair<Int, String>?>(null) }

  if (showQueueEditor) {
    QuranQueueEditorScreen(
      surahs = surahs,
      queueMode = audioState.queueMode,
      activeOrder = audioState.queueActiveOrder,
      customOrder = audioState.queueCustomOrder,
      excludedSurahs = audioState.queueExcludedSurahs,
      activeSurahId = audioState.activeSurahId,
      onMoveActiveItem = onMoveActiveQueueItem,
      onMoveItemToFirst = onMoveActiveQueueItemToFirst,
      onMoveItemToLast = onMoveActiveQueueItemToLast,
      onRemoveFromQueue = onRemoveSurahFromActiveQueue,
      onReshuffle = onReshuffleQueue,
      onResetToOriginal = onResetQueueToOriginal,
      onReverseOrder = onReverseCustomQueueOrder,
      onBack = { showQueueEditor = false },
      modifier = modifier,
    )
    return
  }

  val listState = rememberLazyListState(
    initialFirstVisibleItemIndex = initialScroll.firstVisibleItemIndex,
    initialFirstVisibleItemScrollOffset = initialScroll.firstVisibleItemScrollOffset,
  )

  val haptic = LocalHapticFeedback.current
  var draggingSurahId by remember { mutableStateOf<Int?>(null) }
  var dragOffsetY by remember { mutableFloatStateOf(0f) }
  var dragVelocityDir by remember { mutableIntStateOf(0) }
  var estimatedRowHeightPx by remember { mutableIntStateOf(160) }

  LaunchedEffect(draggingSurahId, dragVelocityDir) {
    if (draggingSurahId == null || dragVelocityDir == 0) return@LaunchedEffect
    while (draggingSurahId != null && dragVelocityDir != 0) {
      listState.scrollBy(dragVelocityDir * 24f)
      delay(16L)
    }
  }

  BackHandler(
    enabled = !showReciterPicker && !showSleepTimerSheet && !showQueueEditor,
    onBack = {
      if (isInlineReorderMode) {
        isInlineReorderMode = false
      } else {
        onBack()
      }
    },
  )

  val extended = LocalAzkarColors.current
  val primary = MaterialTheme.colorScheme.primary
  val gold = extended.gold
  val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
  val currentReciterKey = audioState.selectedReciter()?.key ?: audioState.selectedReciterKey

  val downloadedSurahIds = remember(downloadedAudios, currentReciterKey) {
    QuranDownloadLogic.downloadedSurahIdsForReciter(downloadedAudios, currentReciterKey)
  }

  pendingDeleteSurah?.let { (surahId, surahName) ->
    ConfirmDeleteSingleSurahDialog(
      surahNameAr = surahName,
      reciterName = audioState.selectedReciter()?.reciterName.orEmpty(),
      onDismiss = { pendingDeleteSurah = null },
      onConfirmDelete = {
        onDeleteSingleSurah(currentReciterKey, surahId)
        pendingDeleteSurah = null
      },
    )
  }

  if (showReshuffleConfirm) {
    AlertDialog(
      onDismissRequest = { showReshuffleConfirm = false },
      icon = { Icon(Icons.Rounded.Shuffle, contentDescription = null, tint = gold) },
      title = { Text("إعادة خلط السور") },
      text = { Text("سيتم إنشاء ترتيب عشوائي جديد يبدأ من السورة الحالية. هل تريد المتابعة؟") },
      confirmButton = {
        TextButton(
          onClick = {
            showReshuffleConfirm = false
            onReshuffleQueue()
          },
          modifier = Modifier.testTag("listen_confirm_reshuffle"),
        ) {
          Text("إعادة خلط", fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { showReshuffleConfirm = false }) { Text("إلغاء") }
      },
    )
  }

  if (showResetOrderConfirm) {
    AlertDialog(
      onDismissRequest = { showResetOrderConfirm = false },
      icon = { Icon(Icons.Rounded.FormatListNumbered, contentDescription = null, tint = primary) },
      title = { Text("إعادة الترتيب الأصلي") },
      text = { Text("هل تريد إعادة قائمة الاستماع إلى ترتيب المصحف الأصلي واستعادة السور المحذوفة من القائمة؟") },
      confirmButton = {
        TextButton(
          onClick = {
            showResetOrderConfirm = false
            isInlineReorderMode = false
            onResetQueueToOriginal()
          },
          modifier = Modifier.testTag("listen_confirm_reset_order"),
        ) {
          Text("إعادة", fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { showResetOrderConfirm = false }) { Text("إلغاء") }
      },
    )
  }

  val orderedSurahs = remember(surahs, audioState.queueMode, audioState.queueActiveOrder) {
    val byId = surahs.associateBy { it.id }
    val activeIds = audioState.queueActiveOrder
    if (audioState.queueMode == QuranQueueMode.MUSHAF_ORDER || activeIds.isEmpty()) {
      surahs
    } else {
      activeIds.mapNotNull { byId[it] }
    }
  }
  val activeQueueIndex = remember(orderedSurahs, audioState.activeSurahId) {
    audioState.activeSurahId?.let { id -> orderedSurahs.indexOfFirst { it.id == id } } ?: -1
  }

  val filteredSurahs = remember(orderedSurahs, searchQuery, downloadedOnlyFilter, downloadedSurahIds, isInlineReorderMode) {
    if (isInlineReorderMode) {
      orderedSurahs
    } else {
      val q = normalizeArabicForSearch(searchQuery)
      orderedSurahs.filter { s ->
        val matchesSearch = q.isEmpty() ||
          normalizeArabicForSearch(s.nameAr).contains(q) ||
          s.transliteration.lowercase(Locale.ROOT).contains(q) ||
          s.id.toString() == q ||
          toArabicIndicDigits(s.id) == q
        val matchesDownload = !downloadedOnlyFilter || s.id in downloadedSurahIds
        matchesSearch && matchesDownload
      }
    }
  }

  val latestOrderedSurahs by rememberUpdatedState(orderedSurahs)
  val latestRowHeightPx by rememberUpdatedState(estimatedRowHeightPx)
  val latestOnMoveActive by rememberUpdatedState(onMoveActiveQueueItem)

  if (showReciterPicker) {
    ReciterPickerBottomSheet(
      audioState = audioState,
      onDismiss = { showReciterPicker = false },
      onSelectReciter = onSelectReciter,
      onRefreshCatalog = onRefreshReciters,
    )
  }

  if (showSleepTimerSheet) {
    SleepTimerBottomSheet(
      audioState = audioState,
      onDismiss = { showSleepTimerSheet = false },
      onStartMinutes = onStartSleepTimerMinutes,
      onStartUntilSurahEnd = onStartSleepTimerUntilSurahEnd,
      onAddFiveMinutes = onAddSleepTimerFiveMin,
      onCancelTimer = onCancelSleepTimer,
    )
  }

  Column(
    modifier = modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background),
  ) {
    // Scrollable header + resume card + search + 114 surahs list
    BoxWithConstraints(
      modifier = Modifier
        .weight(1f)
        .fillMaxWidth(),
      contentAlignment = Alignment.TopCenter,
    ) {
      LaunchedEffect(listState, surahs.isNotEmpty()) {
        if (surahs.isEmpty()) return@LaunchedEffect
        snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
          .distinctUntilChanged()
          .collect { (index, offset) -> onSaveScroll(index, offset) }
      }

      LazyColumn(
        state = listState,
        modifier = Modifier
          .fillMaxSize()
          .widthIn(max = 760.dp),
        contentPadding = PaddingValues(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        item(key = "listen_header") {
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp)),
          ) {
            ArabesqueHeaderBackground(modifier = Modifier.matchParentSize())
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .padding(
                  top = statusBarTop + 6.dp,
                  bottom = 10.dp,
                  start = 8.dp,
                  end = 12.dp,
                ),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                IconButton(
                  onClick = onBack,
                  modifier = Modifier
                    .size(48.dp)
                    .testTag("listen_back_button"),
                ) {
                  Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "رجوع",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp),
                  )
                }
                Spacer(modifier = Modifier.width(4.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = "استماع للقرآن",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  val reciterName = audioState.selectedReciter()?.reciterName
                    ?: if (audioState.isCatalogLoading) "جاري تحميل القراء..." else "اختر القارئ"
                  Text(
                    text = reciterName,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.88f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                IconButton(
                  onClick = onOpenRecitersScreen,
                  modifier = Modifier
                    .size(48.dp)
                    .testTag("listen_pick_reciter_top"),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.PersonSearch,
                    contentDescription = "القرّاء وتغيير القارئ",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp),
                  )
                }
              }
            }
          }
        }

        // Consolidated header controls bar (reciter chip + options menu)
        item(key = "listen_controls_bar") {
          SharedSurahListControlsBar(
            reciterName = audioState.selectedReciter()?.reciterName.orEmpty(),
            downloadedCountForReciter = downloadedSurahIds.size,
            offlineModeEnabled = audioState.offlineModeEnabled,
            downloadedOnlyFilter = downloadedOnlyFilter,
            autoAdvanceEnabled = audioState.autoAdvanceEnabled,
            showFullDownloadAction = true,
            testTagPrefix = "listen",
            onOpenReciters = onOpenRecitersScreen,
            onToggleOfflineMode = onToggleOfflineMode,
            onToggleDownloadedOnlyFilter = { downloadedOnlyFilter = it },
            onStartFullQuranDownload = onStartFullQuranDownload,
            onToggleAutoAdvance = onToggleAutoAdvance,
            modifier = Modifier.padding(horizontal = 16.dp),
          )
        }

        // Queue mode indicator + selector bar (Mushaf / Shuffle / Custom) + contextual action pills
        item(key = "listen_queue_mode_bar") {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = when (audioState.queueMode) {
                  QuranQueueMode.SHUFFLE -> gold.copy(alpha = 0.16f)
                  QuranQueueMode.CUSTOM -> primary.copy(alpha = 0.14f)
                  QuranQueueMode.MUSHAF_ORDER -> MaterialTheme.colorScheme.surfaceVariant
                },
                modifier = Modifier.testTag("listen_queue_order_indicator"),
              ) {
                Text(
                  text = QuranQueueManager.modeIndicatorLabelAr(audioState.queueMode),
                  style = MaterialTheme.typography.labelMedium,
                  fontWeight = FontWeight.SemiBold,
                  color = when (audioState.queueMode) {
                    QuranQueueMode.SHUFFLE -> gold
                    QuranQueueMode.CUSTOM -> primary
                    QuranQueueMode.MUSHAF_ORDER -> MaterialTheme.colorScheme.onSurfaceVariant
                  },
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
              }

              // Inline "تعديل الترتيب" toggle button
              FilledTonalButton(
                onClick = { isInlineReorderMode = !isInlineReorderMode },
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier
                  .heightIn(min = 48.dp)
                  .testTag("listen_toggle_reorder_mode"),
              ) {
                Icon(
                  imageVector = if (isInlineReorderMode) Icons.Rounded.Check else Icons.Rounded.Edit,
                  contentDescription = if (isInlineReorderMode) "إنهاء تعديل الترتيب" else "تعديل الترتيب",
                  modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                  text = if (isInlineReorderMode) "تم" else "تعديل الترتيب",
                  fontSize = 12.sp,
                  fontWeight = FontWeight.SemiBold,
                  maxLines = 1,
                )
              }
            }

            Row(
              modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              QuranQueueMode.entries.forEach { mode ->
                val selected = audioState.queueMode == mode
                FilterChip(
                  selected = selected,
                  onClick = {
                    if (mode == QuranQueueMode.SHUFFLE) {
                      onToggleShuffleMode()
                    } else {
                      onSetQueueMode(mode)
                    }
                  },
                  label = { Text(text = mode.labelAr, maxLines = 1, fontSize = 12.sp) },
                  leadingIcon = if (mode == QuranQueueMode.SHUFFLE) {
                    {
                      Icon(
                        imageVector = Icons.Rounded.Shuffle,
                        contentDescription = if (selected) "الترتيب العشوائي مفعّل" else "تفعيل الترتيب العشوائي",
                        modifier = Modifier.size(16.dp),
                      )
                    }
                  } else null,
                  colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = primary.copy(alpha = 0.16f),
                    selectedLabelColor = primary,
                    selectedLeadingIconColor = primary,
                  ),
                  modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("listen_queue_mode_${mode.id}"),
                )
              }

              if (audioState.queueMode == QuranQueueMode.SHUFFLE) {
                OutlinedButton(
                  onClick = { showReshuffleConfirm = true },
                  shape = RoundedCornerShape(12.dp),
                  contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                  modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("listen_reshuffle_button"),
                ) {
                  Icon(Icons.Rounded.Refresh, contentDescription = "إعادة خلط السور", modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("إعادة خلط", fontSize = 12.sp, maxLines = 1)
                }
              }

              if (audioState.queueMode != QuranQueueMode.MUSHAF_ORDER) {
                OutlinedButton(
                  onClick = { showResetOrderConfirm = true },
                  shape = RoundedCornerShape(12.dp),
                  contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                  modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("listen_reset_original_order_button"),
                ) {
                  Icon(Icons.Rounded.FormatListNumbered, contentDescription = "إعادة الترتيب الأصلي", modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("إعادة الترتيب الأصلي", fontSize = 12.sp, maxLines = 1)
                }
              }
            }

            if (isInlineReorderMode) {
              Text(
                text = "اسحب مطوّلًا من مقبض الخطوط الثلاثة (≡) لتحريك السورة، أو استخدم قائمة الخيارات (⋮).",
                style = MaterialTheme.typography.labelSmall,
                color = extended.mutedText,
              )
            }
          }
        }

        // Show full download progress card only when an active/paused/completed/failed download exists
        if (downloadQueueState.status != com.example.model.FullDownloadStatus.IDLE) {
          item(key = "listen_full_download_card") {
            FullQuranDownloadCard(
              reciterName = downloadQueueState.reciterName.ifBlank {
                audioState.selectedReciter()?.reciterName.orEmpty()
              },
              downloadedCountForReciter = downloadedSurahIds.size,
              queueState = downloadQueueState,
              onStartClick = onStartFullQuranDownload,
              onPauseClick = onPauseFullQuranDownload,
              onResumeClick = onResumeFullQuranDownload,
              onCancelClick = onCancelFullQuranDownload,
              onRetryFailedClick = onRetryFailedFullQuranDownloads,
              onDismissSummaryClick = onDismissFullQuranDownloadSummary,
              modifier = Modifier.padding(horizontal = 16.dp),
            )
          }
        }

        // Resume listening card ("أكمل من حيث توقفت")
        audioState.lastListenSnapshot?.let { snapshot ->
          item(key = "listen_resume_card") {
            Card(
              onClick = onResumeLastListen,
              shape = RoundedCornerShape(20.dp),
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
              border = BorderStroke(1.dp, gold.copy(alpha = 0.5f)),
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .testTag("listen_resume_card"),
            ) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                Surface(
                  shape = CircleShape,
                  color = gold.copy(alpha = 0.18f),
                  modifier = Modifier.size(44.dp),
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    Icon(
                      imageVector = Icons.Rounded.Headphones,
                      contentDescription = null,
                      tint = gold,
                    )
                  }
                }
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = "أكمل من حيث توقفت",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = gold,
                  )
                  val posText = if (snapshot.positionMs > 0L) {
                    " • ${QuranAudioJsonParser.formatDurationClock(snapshot.positionMs)}"
                  } else if (snapshot.ayahId != null) {
                    " • آية ${toArabicIndicDigits(snapshot.ayahId)}"
                  } else ""
                  Text(
                    text = "سورة ${snapshot.surahNameAr}$posText",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  if (snapshot.reciterName.isNotBlank()) {
                    Text(
                      text = snapshot.reciterName,
                      style = MaterialTheme.typography.bodySmall,
                      color = extended.mutedText,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }
                Icon(
                  imageVector = Icons.Rounded.PlayArrow,
                  contentDescription = "استكمال الاستماع",
                  tint = primary,
                )
              }
            }
          }
        }


        // Search box
        item(key = "listen_search_field") {
          OutlinedTextField(
            value = searchQuery,
            onValueChange = {
              searchQuery = it
              onSaveSearchQuery(it)
            },
            placeholder = { Text("ابحث باسم السورة أو رقمها...") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = if (searchQuery.isNotBlank()) {
              {
                IconButton(
                  onClick = {
                    searchQuery = ""
                    onSaveSearchQuery("")
                  },
                  modifier = Modifier.size(48.dp),
                ) {
                  Icon(Icons.Rounded.Close, contentDescription = "مسح البحث")
                }
              }
            } else null,
            singleLine = true,
            shape = RoundedCornerShape(18.dp),
            colors = OutlinedTextFieldDefaults.colors(
              focusedBorderColor = primary,
              unfocusedBorderColor = extended.cardBorder,
              focusedContainerColor = MaterialTheme.colorScheme.surface,
              unfocusedContainerColor = MaterialTheme.colorScheme.surface,
            ),
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 16.dp)
              .testTag("listen_search_input"),
          )
        }

        // Surahs list (in active playback order!) with inline Spotify-style drag-and-drop mode
        itemsIndexed(filteredSurahs, key = { _, it -> "listen_s_${it.id}" }) { index, surah ->
          val isCurrent = audioState.activeSurahId == surah.id
          val isShuffleMode = audioState.queueMode == QuranQueueMode.SHUFFLE
          val isPlayedBefore = isShuffleMode && activeQueueIndex > 0 && index < activeQueueIndex
          val isDragging = draggingSurahId == surah.id

          if (isInlineReorderMode) {
            val elevation by animateDpAsState(if (isDragging) 10.dp else 0.dp, label = "listen_drag_elev")
            val scale by animateFloatAsState(if (isDragging) 1.03f else 1f, label = "listen_drag_scale")
            val canRemove = filteredSurahs.size > 1

            Card(
              shape = RoundedCornerShape(14.dp),
              colors = CardDefaults.cardColors(
                containerColor = when {
                  isDragging -> MaterialTheme.colorScheme.primaryContainer
                  isCurrent -> extended.softPrimaryContainer
                  isPlayedBefore -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                  else -> MaterialTheme.colorScheme.surface
                },
              ),
              border = BorderStroke(
                width = if (isDragging || isCurrent) 1.5.dp else 1.dp,
                color = if (isDragging) primary else if (isCurrent) primary.copy(alpha = 0.65f) else extended.cardBorder,
              ),
              elevation = CardDefaults.cardElevation(defaultElevation = elevation),
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .animateItem()
                .zIndex(if (isDragging) 2f else 0f)
                .graphicsLayer {
                  scaleX = scale
                  scaleY = scale
                  if (isDragging) translationY = dragOffsetY * 0.25f
                }
                .onSizeChanged { if (it.height > 40) estimatedRowHeightPx = it.height }
                .testTag("listen_reorder_row_${surah.id}"),
            ) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(start = 10.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                // Order number at start side
                Surface(
                  shape = RoundedCornerShape(10.dp),
                  color = if (isCurrent) primary else extended.softPrimaryContainer,
                  modifier = Modifier.size(34.dp),
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    if (isCurrent) {
                      Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = "قيد التشغيل الآن",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                      )
                    } else {
                      Text(
                        text = toArabicIndicDigits(index + 1),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (isPlayedBefore) extended.mutedText else primary,
                      )
                    }
                  }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = surah.nameAr,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold,
                    color = if (isPlayedBefore) extended.mutedText else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  val sub = when {
                    isCurrent -> "قيد التشغيل الآن"
                    isPlayedBefore -> "تم تشغيلها"
                    isShuffleMode && activeQueueIndex >= 0 && index > activeQueueIndex -> "التالية في الترتيب العشوائي"
                    else -> "سورة ${toArabicIndicDigits(surah.id)} • ${toArabicIndicDigits(surah.totalVerses)} آية"
                  }
                  Text(
                    text = sub,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isCurrent) primary else extended.mutedText,
                    maxLines = 1,
                  )
                }

                Box {
                  IconButton(
                    onClick = { expandedMenuSurahId = surah.id },
                    modifier = Modifier
                      .size(48.dp)
                      .testTag("listen_row_menu_${surah.id}"),
                  ) {
                    Icon(
                      imageVector = Icons.Rounded.MoreVert,
                      contentDescription = "خيارات ترتيب السورة",
                      tint = extended.mutedText,
                      modifier = Modifier.size(20.dp),
                    )
                  }
                  DropdownMenu(
                    expanded = expandedMenuSurahId == surah.id,
                    onDismissRequest = { expandedMenuSurahId = null },
                  ) {
                    DropdownMenuItem(
                      text = { Text("نقل لأعلى") },
                      leadingIcon = { Icon(Icons.Rounded.ArrowUpward, contentDescription = null, modifier = Modifier.size(18.dp)) },
                      enabled = index > 0,
                      onClick = {
                        expandedMenuSurahId = null
                        onMoveActiveQueueItem(index, index - 1)
                      },
                    )
                    DropdownMenuItem(
                      text = { Text("نقل لأسفل") },
                      leadingIcon = { Icon(Icons.Rounded.ArrowDownward, contentDescription = null, modifier = Modifier.size(18.dp)) },
                      enabled = index < filteredSurahs.lastIndex,
                      onClick = {
                        expandedMenuSurahId = null
                        onMoveActiveQueueItem(index, index + 1)
                      },
                    )
                    DropdownMenuItem(
                      text = { Text("نقل للأول") },
                      leadingIcon = { Icon(Icons.Rounded.VerticalAlignTop, contentDescription = null, modifier = Modifier.size(18.dp)) },
                      enabled = index > 0,
                      onClick = {
                        expandedMenuSurahId = null
                        onMoveActiveQueueItemToFirst(index)
                      },
                    )
                    DropdownMenuItem(
                      text = { Text("نقل للآخر") },
                      leadingIcon = { Icon(Icons.Rounded.VerticalAlignBottom, contentDescription = null, modifier = Modifier.size(18.dp)) },
                      enabled = index < filteredSurahs.lastIndex,
                      onClick = {
                        expandedMenuSurahId = null
                        onMoveActiveQueueItemToLast(index)
                      },
                    )
                    HorizontalDivider()
                    DropdownMenuItem(
                      text = {
                        Text(
                          "حذف من القائمة",
                          color = if (canRemove) MaterialTheme.colorScheme.error else extended.mutedText,
                        )
                      },
                      leadingIcon = {
                        Icon(
                          Icons.Rounded.DeleteOutline,
                          contentDescription = null,
                          tint = if (canRemove) MaterialTheme.colorScheme.error else extended.mutedText,
                          modifier = Modifier.size(18.dp),
                        )
                      },
                      enabled = canRemove,
                      onClick = {
                        expandedMenuSurahId = null
                        onRemoveSurahFromActiveQueue(surah.id)
                      },
                    )
                  }
                }

                Box(
                  contentAlignment = Alignment.Center,
                  modifier = Modifier
                    .size(48.dp)
                    .pointerInput(surah.id) {
                      detectDragGesturesAfterLongPress(
                        onDragStart = {
                          draggingSurahId = surah.id
                          dragOffsetY = 0f
                          dragVelocityDir = 0
                          haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        },
                        onDragEnd = {
                          draggingSurahId = null
                          dragOffsetY = 0f
                          dragVelocityDir = 0
                        },
                        onDragCancel = {
                          draggingSurahId = null
                          dragOffsetY = 0f
                          dragVelocityDir = 0
                        },
                        onDrag = { change, dragAmount ->
                          change.consume()
                          val curList = latestOrderedSurahs
                          val curIdx = curList.indexOfFirst { it.id == surah.id }
                          if (curIdx < 0) return@detectDragGesturesAfterLongPress
                          dragOffsetY += dragAmount.y
                          val threshold = (latestRowHeightPx * 0.65f).coerceAtLeast(52f)
                          if (dragOffsetY > threshold && curIdx < curList.lastIndex) {
                            latestOnMoveActive(curIdx, curIdx + 1)
                            dragOffsetY -= threshold
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                          } else if (dragOffsetY < -threshold && curIdx > 0) {
                            latestOnMoveActive(curIdx, curIdx - 1)
                            dragOffsetY += threshold
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                          }
                          val layoutInfo = listState.layoutInfo
                          val itemInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.key == "listen_s_${surah.id}" }
                          if (itemInfo != null) {
                            val edgePx = 150
                            dragVelocityDir = when {
                              itemInfo.offset < layoutInfo.viewportStartOffset + edgePx && curIdx > 0 -> -1
                              itemInfo.offset + itemInfo.size > layoutInfo.viewportEndOffset - edgePx && curIdx < curList.lastIndex -> 1
                              else -> 0
                            }
                          } else {
                            dragVelocityDir = 0
                          }
                        },
                      )
                    }
                    .testTag("listen_drag_handle_${surah.id}"),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.DragHandle,
                    contentDescription = "سحب لإعادة ترتيب السورة",
                    tint = if (isDragging) primary else gold,
                    modifier = Modifier.size(22.dp),
                  )
                }
              }
            }
          } else {
            val isDownloaded = surah.id in downloadedSurahIds
            val progressKey = QuranAudioPlayerController.downloadProgressKey(currentReciterKey, surah.id)
            val progress = downloadProgressMap[progressKey]
            val dimmedForOffline = audioState.offlineModeEnabled && !isDownloaded
            val showQueuePos = audioState.queueMode != QuranQueueMode.MUSHAF_ORDER && searchQuery.isBlank() && !downloadedOnlyFilter

            Column(
              modifier = Modifier
                .animateItem()
                .alpha(if (isPlayedBefore && !isCurrent) 0.65f else 1f),
            ) {
              if (showQueuePos) {
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 1.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Text(
                    text = "رقم ${toArabicIndicDigits(index + 1)} في القائمة",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isCurrent) primary else extended.mutedText,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                  )
                  if (isCurrent) {
                    Text(
                      text = "قيد التشغيل الآن",
                      style = MaterialTheme.typography.labelSmall,
                      color = primary,
                      fontWeight = FontWeight.Bold,
                    )
                  } else if (isPlayedBefore) {
                    Text(
                      text = "تم تشغيلها",
                      style = MaterialTheme.typography.labelSmall,
                      color = extended.mutedText,
                    )
                  } else if (isShuffleMode && activeQueueIndex >= 0 && index == activeQueueIndex + 1) {
                    Text(
                      text = "التالية",
                      style = MaterialTheme.typography.labelSmall,
                      color = gold,
                      fontWeight = FontWeight.SemiBold,
                    )
                  }
                }
              }
              SharedSurahRowCard(
                surah = surah,
                mode = SurahRowMode.LISTEN,
                isCurrentPlaying = isCurrent && audioState.isPlaying,
                isCurrentActive = isCurrent,
                isDownloaded = isDownloaded,
                downloadProgress = progress,
                dimmedForOffline = dimmedForOffline,
                onRowClick = {
                  if (dimmedForOffline) onTapOfflineNotDownloaded()
                  else onPlaySurah(surah.id, surah.nameAr)
                },
                onPlayClick = {
                  if (dimmedForOffline) onTapOfflineNotDownloaded()
                  else onPlaySurah(surah.id, surah.nameAr)
                },
                onDownloadClick = { onDownloadSingleSurah(surah.id, surah.nameAr) },
                onCancelDownloadClick = { onCancelSingleSurah(currentReciterKey, surah.id) },
                onDeleteDownloadedClick = { pendingDeleteSurah = surah.id to surah.nameAr },
                modifier = Modifier.padding(horizontal = 16.dp),
              )
            }
          }
        }
      }
    }

    // Docked fixed bottom audio player
    Surface(
      color = MaterialTheme.colorScheme.surface,
      border = BorderStroke(AzkarDimens.BorderWidth, extended.cardBorder),
      shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
      shadowElevation = 6.dp,
      modifier = Modifier
        .fillMaxWidth()
        .testTag("listen_fixed_player"),
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .navigationBarsPadding()
          .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        // Error or Notice banner (including "انتهى مؤقت النوم")
        val bannerText = audioState.errorMessage ?: audioState.statusNotice
        val isError = audioState.errorMessage != null
        if (!bannerText.isNullOrBlank()) {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = if (isError) MaterialTheme.colorScheme.errorContainer else extended.goldContainer,
            modifier = Modifier.fillMaxWidth(),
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
                color = if (isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
              )
              if (isError && audioState.canRetryLastPlayback) {
                FilledTonalButton(
                  onClick = onRetryLastPlayback,
                  contentPadding = PaddingValues(horizontal = 8.dp),
                  modifier = Modifier.heightIn(min = 48.dp),
                ) {
                  Text("إعادة", fontSize = 11.sp)
                }
              }
              IconButton(
                onClick = onClearMessages,
                modifier = Modifier.size(48.dp),
              ) {
                Icon(Icons.Rounded.Close, contentDescription = "إغلاق التنبيه", modifier = Modifier.size(18.dp))
              }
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

        // Surah name & reciter
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            val title = if (audioState.activeSurahNameAr.isNotBlank()) {
              "سورة ${audioState.activeSurahNameAr}"
            } else {
              "اختر سورة للاستماع"
            }
            Text(
              text = title,
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onSurface,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            val subtitle = audioState.activeReciterName.ifBlank {
              audioState.selectedReciter()?.reciterName ?: "اختر القارئ"
            }
            Text(
              text = subtitle,
              style = MaterialTheme.typography.bodySmall,
              color = extended.mutedText,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            if (audioState.nextSurahNameAr.isNotBlank()) {
              Text(
                text = "التالي: سورة ${audioState.nextSurahNameAr}",
                style = MaterialTheme.typography.labelSmall,
                color = gold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("listen_next_surah_preview"),
              )
            }
          }

          // Sleep timer button
          IconButton(
            onClick = { showSleepTimerSheet = true },
            modifier = Modifier
              .size(48.dp)
              .testTag("listen_sleep_timer_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Bedtime,
              contentDescription = "مؤقت النوم",
              tint = if (audioState.isSleepTimerActive) gold else MaterialTheme.colorScheme.onSurface,
            )
          }

          // Shuffle mode toggle button (reflects active state clearly)
          val shuffleActive = audioState.queueMode == QuranQueueMode.SHUFFLE
          IconButton(
            onClick = onToggleShuffleMode,
            modifier = Modifier
              .size(48.dp)
              .testTag("listen_player_shuffle_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Shuffle,
              contentDescription = if (shuffleActive) "إيقاف الترتيب العشوائي" else "تشغيل الترتيب العشوائي",
              tint = if (shuffleActive) primary else extended.mutedText,
            )
          }

          // Repeat mode 3-state button
          IconButton(
            onClick = onCycleRepeatMode,
            modifier = Modifier
              .size(48.dp)
              .testTag("listen_repeat_mode_button"),
          ) {
            val (icon, tint) = when (audioState.repeatMode) {
              AudioRepeatMode.OFF -> Icons.Rounded.Repeat to extended.mutedText
              AudioRepeatMode.REPEAT_SURAH -> Icons.Rounded.RepeatOne to gold
              AudioRepeatMode.REPEAT_ALL -> Icons.Rounded.Repeat to primary
            }
            Icon(
              imageVector = icon,
              contentDescription = audioState.repeatMode.labelAr,
              tint = tint,
            )
          }

          // Full-Screen Ambient Mode toggle button
          IconButton(
            onClick = onOpenAmbientMode,
            modifier = Modifier
              .size(48.dp)
              .testTag("listen_fullscreen_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Fullscreen,
              contentDescription = "وضع ملء الشاشة الهادئ",
              tint = MaterialTheme.colorScheme.onSurface,
            )
          }
        }

        // Progress bar + elapsed & remaining time (or ayah number if duration unavailable)
        val dur = audioState.durationMs
        val pos = audioState.currentPositionMs.coerceIn(0L, dur.coerceAtLeast(1L))
        if (audioState.activeSurahId != null && dur > 0L) {
          Slider(
            value = pos.toFloat(),
            onValueChange = { onSeekTo(it.toLong()) },
            valueRange = 0f..dur.toFloat().coerceAtLeast(1f),
            colors = SliderDefaults.colors(
              thumbColor = gold,
              activeTrackColor = primary,
            ),
            modifier = Modifier
              .fillMaxWidth()
              .height(28.dp)
              .testTag("listen_seek_slider"),
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = QuranAudioJsonParser.formatDurationClock(pos),
              style = MaterialTheme.typography.labelSmall,
              color = extended.mutedText,
            )
            if (audioState.activeAyahId != null) {
              Text(
                text = "آية ${toArabicIndicDigits(audioState.activeAyahId)}",
                style = MaterialTheme.typography.labelSmall,
                color = gold,
                fontWeight = FontWeight.Bold,
              )
            }
            Text(
              text = "-${QuranAudioJsonParser.formatDurationClock((dur - pos).coerceAtLeast(0L))}",
              style = MaterialTheme.typography.labelSmall,
              color = extended.mutedText,
            )
          }
        } else if (audioState.activeAyahId != null) {
          Text(
            text = "الآية الحالية: ${toArabicIndicDigits(audioState.activeAyahId)}",
            style = MaterialTheme.typography.labelSmall,
            color = gold,
            fontWeight = FontWeight.Bold,
          )
        }

        // Primary transport controls: Prev Surah | -10s | Play/Pause | +10s | Next Surah | Speed
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
          IconButton(
            onClick = onPlayPrevSurah,
            enabled = audioState.activeSurahId != null,
            modifier = Modifier
              .size(48.dp)
              .testTag("listen_prev_surah"),
          ) {
            Icon(Icons.Rounded.SkipPrevious, contentDescription = "السورة السابقة")
          }

          IconButton(
            onClick = { onSeekRelative(-10_000L) },
            enabled = audioState.activeSurahId != null && dur > 0L,
            modifier = Modifier
              .size(48.dp)
              .testTag("listen_rewind_10"),
          ) {
            Icon(Icons.Rounded.Replay10, contentDescription = "تأخير ١٠ ثوانٍ")
          }

          Surface(
            onClick = {
              if (onPlayPauseToggle != null) {
                onPlayPauseToggle()
              } else {
                when {
                  audioState.activeSurahId == null -> {
                    val first = surahs.firstOrNull()
                    if (first != null) onPlaySurah(first.id, first.nameAr)
                  }
                  audioState.isPlaying || audioState.isBuffering -> onPause()
                  else -> onResume()
                }
              }
            },
            shape = CircleShape,
            color = extended.ctaPrimary,
            modifier = Modifier
              .size(56.dp)
              .testTag("listen_play_pause_button"),
          ) {
            Box(contentAlignment = Alignment.Center) {
              when {
                audioState.isBuffering -> CircularProgressIndicator(
                  strokeWidth = 2.5.dp,
                  color = extended.onCtaPrimary,
                  modifier = Modifier.size(22.dp),
                )
                audioState.isPlaying -> Icon(
                  imageVector = Icons.Rounded.Pause,
                  contentDescription = "إيقاف مؤقت",
                  tint = extended.onCtaPrimary,
                  modifier = Modifier.size(28.dp),
                )
                else -> Icon(
                  imageVector = Icons.Rounded.PlayArrow,
                  contentDescription = "تشغيل",
                  tint = extended.onCtaPrimary,
                  modifier = Modifier.size(28.dp),
                )
              }
            }
          }

          IconButton(
            onClick = { onSeekRelative(10_000L) },
            enabled = audioState.activeSurahId != null && dur > 0L,
            modifier = Modifier
              .size(48.dp)
              .testTag("listen_forward_10"),
          ) {
            Icon(Icons.Rounded.Forward10, contentDescription = "تقديم ١٠ ثوانٍ")
          }

          IconButton(
            onClick = onPlayNextSurah,
            enabled = audioState.activeSurahId != null,
            modifier = Modifier
              .size(48.dp)
              .testTag("listen_next_surah"),
          ) {
            Icon(Icons.Rounded.SkipNext, contentDescription = "السورة التالية")
          }

          IconButton(
            onClick = { showSpeedRow = !showSpeedRow },
            modifier = Modifier
              .size(48.dp)
              .testTag("listen_speed_toggle"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Speed,
              contentDescription = "سرعة التشغيل",
              tint = if (audioState.playbackSpeed != 1.0f || showSpeedRow) gold else MaterialTheme.colorScheme.onSurface,
            )
          }
        }

        if (showSpeedRow) {
          HorizontalDivider(color = extended.cardBorder.copy(alpha = 0.5f))
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            listOf(0.75f, 1.0f, 1.25f, 1.5f).forEach { speed ->
              val selected = kotlin.math.abs(audioState.playbackSpeed - speed) < 0.05f
              FilterChip(
                selected = selected,
                onClick = { onSetSpeed(speed) },
                label = { Text("${speed}×") },
                colors = FilterChipDefaults.filterChipColors(
                  selectedContainerColor = gold.copy(alpha = 0.2f),
                  selectedLabelColor = gold,
                ),
                modifier = Modifier.heightIn(min = 48.dp),
              )
            }
            OutlinedButton(
              onClick = onCycleRepeatMode,
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.heightIn(min = 48.dp),
            ) {
              Text(audioState.repeatMode.labelAr, fontSize = 12.sp)
            }
          }
        }
      }
    }
  }
}
