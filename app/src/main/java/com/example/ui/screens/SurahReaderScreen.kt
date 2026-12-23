package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.DragInteraction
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.layout.onSizeChanged
import kotlinx.coroutines.launch
import kotlin.math.abs
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.AppSettings
import com.example.model.AudioPlaybackMode
import com.example.model.AudioPlayerUiState
import com.example.model.AudioQualityTier
import com.example.model.DownloadedSurahAudio
import com.example.model.MemorizationPhase
import com.example.model.MushafBookmark
import com.example.model.QuranVerse
import com.example.model.SurahContent
import com.example.model.SurahDownloadProgress
import com.example.model.SurahSummary
import com.example.model.TafsirSources
import com.example.model.toArabicIndicDigits
import com.example.audio.QuranAudioLogic
import com.example.ui.util.AyahScrollCentering
import com.example.ui.components.ArabesqueHeaderBackground
import com.example.ui.components.AyahActionsBottomSheet
import com.example.ui.components.AyahRangeRepeatBottomSheet
import com.example.ui.components.GoToAyahDialog
import com.example.ui.components.QuranAudioControlsSheet
import com.example.ui.components.QuranAudioDockBar
import com.example.ui.components.ReciterPickerBottomSheet
import com.example.ui.components.SavedDownloadsBottomSheet
import com.example.ui.components.SleepTimerBottomSheet
import com.example.ui.components.SleepTimerStatusBar
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.AzkarDimens
import com.example.ui.theme.CairoFontFamily
import com.example.ui.theme.LocalAzkarColors
import com.example.ui.theme.fontFamilyForQuranChoice
import com.example.util.QuranDisplayTextFormatter
import com.example.viewmodel.normalizeArabicForSearch
import java.util.Locale
import kotlinx.coroutines.flow.distinctUntilChanged

private const val AYAH_TAG = "AYAH"
private const val VERSES_PER_CHUNK = 14
private const val PROGRESSIVE_BATCH_SIZE = 42

private data class PageVerseChunk(
  val page: Int,
  val verses: List<QuranVerse>,
  val isPageStart: Boolean,
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SurahReaderScreen(
  surahContent: SurahContent?,
  surahs: List<SurahSummary>,
  isSurahLoading: Boolean,
  tafsirMap: Map<Int, String>,
  activeTafsirSlug: String,
  isTafsirLoading: Boolean,
  selectedAyahId: Int?,
  pendingScrollToAyahId: Int?,
  bookmarks: List<MushafBookmark>,
  settings: AppSettings,
  onSelectAyah: (Int) -> Unit,
  onNavigatePrevAyah: () -> Unit,
  onNavigateNextAyah: () -> Unit,
  onDismissTafsir: () -> Unit,
  onSelectTafsirSource: (String) -> Unit,
  onToggleBookmark: (QuranVerse) -> Unit,
  onUpdateReadingPosition: (surahId: Int, surahNameAr: String, ayahId: Int) -> Unit,
  onClearPendingScroll: () -> Unit,
  onOpenSurah: (Int) -> Unit,
  onOpenSurahAtAyah: (surahId: Int, ayahId: Int) -> Unit = { sId, _ -> onOpenSurah(sId) },
  onOpenPage: (Int) -> Unit,
  onBack: () -> Unit,
  audioUiState: AudioPlayerUiState = AudioPlayerUiState(),
  downloadedAudios: List<DownloadedSurahAudio> = emptyList(),
  downloadProgressMap: Map<String, SurahDownloadProgress> = emptyMap(),
  onRefreshAudioReciters: () -> Unit = {},
  onSelectAudioReciter: (String) -> Unit = {},
  onSelectAudioQualityTier: (AudioQualityTier) -> Unit = {},
  onSelectAudioPlaybackMode: (AudioPlaybackMode) -> Unit = {},
  onSetAudioSpeed: (Float) -> Unit = {},
  onPlayOrToggleNormalSurah: (surahId: Int, surahNameAr: String) -> Unit = { _, _ -> },
  onSeekAudio: (Long) -> Unit = {},
  onStopAudio: () -> Unit = {},
  onStartMemorization: (surahId: Int, surahNameAr: String, startAyah: Int, endAyah: Int, readSeconds: Int, repeats: Int, totalSurahVerses: Int) -> Unit = { _, _, _, _, _, _, _ -> },
  onSkipMemorizationRead: () -> Unit = {},
  onDownloadSurahAudio: (surahId: Int, surahNameAr: String) -> Unit = { _, _ -> },
  onCancelSurahDownload: (reciterKey: String, surahId: Int) -> Unit = { _, _ -> },
  onPlayDownloadedAudio: (DownloadedSurahAudio) -> Unit = {},
  onDeleteDownloadedAudio: (String) -> Unit = {},
  onClearAllDownloads: () -> Unit = {},
  onClearAudioMessages: () -> Unit = {},
  onPlayFromAyah: (surahId: Int, surahNameAr: String, startAyah: Int, endAyah: Int?, singleAyahOnly: Boolean, repeatCount: Int) -> Unit = { _, _, _, _, _, _ -> },
  onDismissMissingAyahTimingPrompt: () -> Unit = {},
  onConfirmPlayFromSurahStartForPrompt: () -> Unit = {},
  onRetryAudio: () -> Unit = {},
  onAyahLongPressHaptic: () -> Unit = {},
  onStartSleepTimerMinutes: (Int) -> Unit = {},
  onStartSleepTimerUntilSurahEnd: () -> Unit = {},
  onAddSleepTimerFiveMin: () -> Unit = {},
  onCancelSleepTimer: () -> Unit = {},
  onOpenAmbientMode: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  var showJumpPageDialog by rememberSaveable { mutableStateOf(false) }
  var showGoToAyahDialog by rememberSaveable { mutableStateOf(false) }
  var showSurahPickerSheet by rememberSaveable { mutableStateOf(false) }
  var showAudioControlsSheet by rememberSaveable { mutableStateOf(false) }
  var showReciterPickerSheet by rememberSaveable { mutableStateOf(false) }
  var showDownloadsSheet by rememberSaveable { mutableStateOf(false) }
  var showSleepTimerSheet by rememberSaveable { mutableStateOf(false) }
  var longPressedAyahId by rememberSaveable { mutableStateOf<Int?>(null) }
  var rangeRepeatInitialAyahId by rememberSaveable { mutableStateOf<Int?>(null) }

  BackHandler(
    enabled = selectedAyahId == null &&
      longPressedAyahId == null &&
      rangeRepeatInitialAyahId == null &&
      !showSleepTimerSheet &&
      !showSurahPickerSheet &&
      !showAudioControlsSheet &&
      !showReciterPickerSheet &&
      !showDownloadsSheet,
    onBack = onBack,
  )

  val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
  val context = LocalContext.current
  @Suppress("DEPRECATION")
  val clipboardManager = LocalClipboardManager.current
  val listState = rememberLazyListState()
  val coroutineScope = rememberCoroutineScope()
  val density = LocalDensity.current
  val chunkCardTopPaddingPx = remember(density) { with(density) { 14.dp.roundToPx() } }
  val chunkAyahBounds = remember(surahContent?.summary?.id) {
    mutableStateMapOf<Int, Pair<Float, Float>>()
  }
  val chunkHeaderHeightPx = remember(surahContent?.summary?.id) {
    mutableStateMapOf<Int, Int>()
  }
  var autoFollowState by remember(surahContent?.summary?.id) {
    mutableStateOf(AyahScrollCentering.AutoFollowState())
  }

  LaunchedEffect(listState) {
    listState.interactionSource.interactions.collect { interaction ->
      if (interaction is DragInteraction.Start) {
        autoFollowState = autoFollowState.onManualScrollStarted()
      }
    }
  }

  val totalVerses = surahContent?.verses?.size ?: 0
  var loadedVerseCount by remember(surahContent?.summary?.id) {
    val startMin = if (pendingScrollToAyahId != null) {
      (pendingScrollToAyahId + VERSES_PER_CHUNK).coerceAtLeast(PROGRESSIVE_BATCH_SIZE)
    } else {
      PROGRESSIVE_BATCH_SIZE
    }
    mutableIntStateOf(startMin.coerceAtMost(totalVerses.coerceAtLeast(PROGRESSIVE_BATCH_SIZE)))
  }

  LaunchedEffect(pendingScrollToAyahId, totalVerses) {
    if (pendingScrollToAyahId != null && totalVerses > 0 && pendingScrollToAyahId > loadedVerseCount) {
      loadedVerseCount = (pendingScrollToAyahId + VERSES_PER_CHUNK).coerceAtMost(totalVerses)
    }
  }

  val visibleVerses = remember(surahContent, loadedVerseCount) {
    val all = surahContent?.verses ?: emptyList()
    all.take(loadedVerseCount.coerceAtMost(all.size))
  }
  val pageChunks = remember(visibleVerses) {
    buildList {
      if (visibleVerses.isEmpty()) return@buildList
      var currentPage = visibleVerses.first().page
      val currentGroup = ArrayList<QuranVerse>()
      fun flushGroup() {
        if (currentGroup.isEmpty()) return
        currentGroup.chunked(VERSES_PER_CHUNK).forEachIndexed { idx, subChunk ->
          add(
            PageVerseChunk(
              page = currentPage,
              verses = subChunk,
              isPageStart = idx == 0 && currentPage > 0,
            ),
          )
        }
        currentGroup.clear()
      }
      for (verse in visibleVerses) {
        if (verse.page != currentPage && currentGroup.isNotEmpty()) {
          flushGroup()
          currentPage = verse.page
        }
        currentGroup.add(verse)
      }
      flushGroup()
    }
  }

  var currentVisiblePage by remember(surahContent?.summary?.id) {
    val initialPage = if (pendingScrollToAyahId != null) {
      surahContent?.verses?.firstOrNull { it.id == pendingScrollToAyahId }?.page
    } else {
      surahContent?.verses?.firstOrNull()?.page
    } ?: surahContent?.summary?.startPage ?: 0
    mutableIntStateOf(initialPage)
  }

  if (showJumpPageDialog) {
    JumpToPageDialog(
      initialPage = currentVisiblePage.takeIf { it > 0 },
      onDismiss = { showJumpPageDialog = false },
      onConfirm = { page ->
        showJumpPageDialog = false
        onOpenPage(page)
      },
    )
  }

  if (showGoToAyahDialog) {
    GoToAyahDialog(
      surahs = surahs,
      initialSurahId = surahContent?.summary?.id ?: 1,
      onDismiss = { showGoToAyahDialog = false },
      onConfirm = { surahId, ayahId ->
        showGoToAyahDialog = false
        if (surahContent?.summary?.id == surahId) {
          onSelectAyah(ayahId)
          onOpenSurahAtAyah(surahId, ayahId)
        } else {
          onOpenSurahAtAyah(surahId, ayahId)
        }
      },
    )
  }

  if (showSurahPickerSheet && surahs.isNotEmpty()) {
    QuickSurahPickerBottomSheet(
      surahs = surahs,
      currentSurahId = surahContent?.summary?.id,
      onDismiss = { showSurahPickerSheet = false },
      onSelectSurah = { surahId ->
        showSurahPickerSheet = false
        onOpenSurah(surahId)
      },
    )
  }

  suspend fun centerAyahInReader(targetAyah: Int, animate: Boolean) {
    val content = surahContent ?: return
    val chunkIndex = pageChunks.indexOfFirst { chunk -> chunk.verses.any { it.id == targetAyah } }
    if (chunkIndex < 0) return
    val headerItemCount = 1 + if (content.basmalahText != null) 1 else 0
    val itemIndex = chunkIndex + headerItemCount
    val viewportHeight = listState.layoutInfo.viewportSize.height
    if (viewportHeight <= 0) {
      listState.scrollToItem(itemIndex, 0)
      return
    }

    val alreadyVisible = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == itemIndex }
    val knownBounds = chunkAyahBounds[targetAyah]
    if (alreadyVisible == null && knownBounds != null) {
      val headerPx = (chunkHeaderHeightPx[chunkIndex] ?: 0) + chunkCardTopPaddingPx
      val offset = AyahScrollCentering.computeParagraphAyahScrollOffset(
        viewportHeightPx = viewportHeight,
        chunkHeaderOffsetPx = headerPx,
        ayahTopPx = knownBounds.first,
        ayahBottomPx = knownBounds.second,
      )
      listState.scrollToItem(itemIndex, offset)
      return
    }

    if (alreadyVisible == null) {
      listState.scrollToItem(itemIndex, 0)
      withFrameNanos {}
    }

    var attempts = 0
    while (chunkAyahBounds[targetAyah] == null && attempts < 2) {
      withFrameNanos {}
      attempts++
    }

    val visibleInfo = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == itemIndex }
    val bounds = chunkAyahBounds[targetAyah]
    val headerPx = (chunkHeaderHeightPx[chunkIndex] ?: 0) + chunkCardTopPaddingPx
    if (visibleInfo != null && bounds != null) {
      val targetTopInViewport = visibleInfo.offset + headerPx + bounds.first
      val targetBottomInViewport = visibleInfo.offset + headerPx + bounds.second
      val delta = AyahScrollCentering.computeCenterDeltaPx(
        viewportHeightPx = viewportHeight,
        targetTopInViewportPx = targetTopInViewport,
        targetBottomInViewportPx = targetBottomInViewport,
      )
      if (abs(delta) > 4f) {
        if (animate) {
          listState.animateScrollBy(
            value = delta,
            animationSpec = tween(durationMillis = AyahScrollCentering.SMOOTH_SCROLL_DURATION_MS),
          )
        } else {
          listState.scrollBy(delta)
        }
      }
    } else if (visibleInfo != null) {
      val offset = AyahScrollCentering.computeStandaloneItemScrollOffset(
        viewportHeightPx = viewportHeight,
        itemHeightPx = visibleInfo.size,
      )
      if (animate) {
        listState.animateScrollToItem(itemIndex, offset)
      } else {
        listState.scrollToItem(itemIndex, offset)
      }
    }
  }

  // Scroll to top when opening a new Surah without a specific target Ayah
  LaunchedEffect(surahContent?.summary?.id) {
    if (surahContent != null && pendingScrollToAyahId == null) {
      listState.scrollToItem(0)
    }
  }

  // Scroll to bookmarked/resumed ayah once loaded (vertically centered in viewport)
  LaunchedEffect(surahContent?.summary?.id, pendingScrollToAyahId, pageChunks.size) {
    val targetAyah = pendingScrollToAyahId ?: return@LaunchedEffect
    val content = surahContent ?: return@LaunchedEffect
    if (pageChunks.isEmpty()) return@LaunchedEffect
    val chunkIndex = pageChunks.indexOfFirst { chunk -> chunk.verses.any { it.id == targetAyah } }
    if (chunkIndex >= 0) {
      autoFollowState = autoFollowState.onExplicitPlayAyah(content.summary.id, targetAyah)
      centerAyahInReader(targetAyah = targetAyah, animate = false)
      val targetPage = pageChunks[chunkIndex].page
      if (targetPage > 0) currentVisiblePage = targetPage
      onClearPendingScroll()
    }
  }

  val activeMemorizedAyahId = remember(
    audioUiState.memorization.phase,
    audioUiState.memorization.currentAyah,
    audioUiState.activeAyahId,
    audioUiState.isPlaying,
    audioUiState.isBuffering,
    audioUiState.activeSurahId,
    surahContent?.summary?.id,
  ) {
    val activeSurah = surahContent?.summary?.id
    if (activeSurah != null && audioUiState.activeSurahId == activeSurah) {
      when {
        audioUiState.memorization.phase != MemorizationPhase.IDLE ->
          audioUiState.memorization.currentAyah
        audioUiState.activeAyahId != null && (audioUiState.isPlaying || audioUiState.isBuffering || audioUiState.activeAyahRangeEnd != null) ->
          audioUiState.activeAyahId
        else -> null
      }
    } else {
      null
    }
  }

  val loadingAyahIdForSurah = remember(
    audioUiState.loadingSurahId,
    audioUiState.loadingAyahId,
    surahContent?.summary?.id,
  ) {
    val activeSurah = surahContent?.summary?.id
    if (activeSurah != null && audioUiState.loadingSurahId == activeSurah) {
      audioUiState.loadingAyahId
    } else {
      null
    }
  }

  LaunchedEffect(activeMemorizedAyahId, totalVerses, pageChunks.size, autoFollowState.isEnabled) {
    val memAyah = activeMemorizedAyahId ?: return@LaunchedEffect
    val content = surahContent ?: return@LaunchedEffect
    if (!autoFollowState.shouldCenterOnAyahChange(content.summary.id, memAyah)) return@LaunchedEffect
    if (memAyah > loadedVerseCount && totalVerses > 0) {
      loadedVerseCount = (memAyah + VERSES_PER_CHUNK).coerceAtMost(totalVerses)
      return@LaunchedEffect
    }
    val chunkIndex = pageChunks.indexOfFirst { chunk -> chunk.verses.any { it.id == memAyah } }
    if (chunkIndex >= 0) {
      autoFollowState = autoFollowState.markCentered(content.summary.id, memAyah)
      centerAyahInReader(targetAyah = memAyah, animate = true)
    }
  }

  // Progressive chunk expansion & automatic reading-position/page tracking as user scrolls
  val currentPendingScroll by rememberUpdatedState(pendingScrollToAyahId)
  LaunchedEffect(listState, surahContent?.summary?.id, pageChunks.size, totalVerses) {
    if (surahContent == null) return@LaunchedEffect
    val headerItemCount = 1 + if (surahContent.basmalahText != null) 1 else 0
    snapshotFlow {
      val firstVisible = listState.firstVisibleItemIndex
      val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
      firstVisible to lastVisible
    }
      .distinctUntilChanged()
      .collect { (firstVisible, lastVisible) ->
        if (lastVisible >= pageChunks.lastIndex + headerItemCount - 1 && loadedVerseCount < totalVerses) {
          loadedVerseCount = (loadedVerseCount + PROGRESSIVE_BATCH_SIZE).coerceAtMost(totalVerses)
        }
        if (currentPendingScroll != null) return@collect
        val chunkIdx = (firstVisible - headerItemCount).coerceIn(0, (pageChunks.size - 1).coerceAtLeast(0))
        val topChunk = pageChunks.getOrNull(chunkIdx)
        val topVerseId = topChunk?.verses?.firstOrNull()?.id
        if (topChunk != null && topChunk.page > 0) {
          currentVisiblePage = topChunk.page
        }
        if (topVerseId != null) {
          onUpdateReadingPosition(surahContent.summary.id, surahContent.summary.nameAr, topVerseId)
        }
      }
  }

  val bookmarkedAyahIds = remember(bookmarks, surahContent?.summary?.id) {
    val surahId = surahContent?.summary?.id ?: return@remember emptySet()
    bookmarks.filter { it.surahId == surahId }.map { it.ayahId }.toSet()
  }

  Surface(
    color = MaterialTheme.colorScheme.background,
    modifier = modifier.fillMaxSize(),
  ) {
    BoxWithConstraints(
      modifier = Modifier.fillMaxSize(),
      contentAlignment = Alignment.TopCenter,
    ) {
      Column(
        modifier = Modifier
          .fillMaxSize()
          .widthIn(max = 820.dp),
      ) {
        // Surah top header
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp)),
        ) {
          ArabesqueHeaderBackground(modifier = Modifier.matchParentSize())
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(
                top = statusBarTop + 10.dp,
                bottom = 14.dp,
                start = 12.dp,
                end = 14.dp,
              ),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            IconButton(
              onClick = onBack,
              modifier = Modifier
                .size(48.dp)
                .testTag("reader_back_button"),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "العودة لقائمة السور",
                tint = Color.White,
              )
            }
            Spacer(modifier = Modifier.width(4.dp))
            Surface(
              onClick = { if (surahs.isNotEmpty()) showSurahPickerSheet = true },
              enabled = surahs.isNotEmpty(),
              shape = RoundedCornerShape(14.dp),
              color = Color.Transparent,
              modifier = Modifier
                .weight(1f)
                .testTag("reader_header_surah_picker"),
            ) {
              Column(modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  Text(
                    text = surahContent?.summary?.let { "سورة ${it.nameAr}" } ?: "جاري التحميل...",
                    fontFamily = AmiriFontFamily,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  if (surahs.isNotEmpty()) {
                    Icon(
                      imageVector = Icons.Rounded.ExpandMore,
                      contentDescription = "تبديل السورة",
                      tint = LocalAzkarColors.current.gold,
                      modifier = Modifier.size(20.dp),
                    )
                  }
                }
                if (surahContent != null) {
                  Text(
                    text = "${surahContent.summary.type.labelAr} • ${toArabicIndicDigits(surahContent.summary.totalVerses)} آية • اضغط على آية للتفسير",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.88f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
            }
            Spacer(modifier = Modifier.width(6.dp))
            Surface(
              onClick = { showGoToAyahDialog = true },
              shape = RoundedCornerShape(14.dp),
              color = Color.White.copy(alpha = 0.18f),
              border = BorderStroke(1.dp, Color.White.copy(alpha = 0.32f)),
              modifier = Modifier
                .height(48.dp)
                .testTag("reader_go_to_ayah_button"),
            ) {
              Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.padding(horizontal = 10.dp),
              ) {
                Text(
                  text = "آية",
                  style = MaterialTheme.typography.labelLarge,
                  color = Color.White,
                  fontWeight = FontWeight.Bold,
                )
              }
            }
            if (currentVisiblePage > 0) {
              Spacer(modifier = Modifier.width(6.dp))
              Surface(
                onClick = { showJumpPageDialog = true },
                shape = RoundedCornerShape(14.dp),
                color = Color.White.copy(alpha = 0.18f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.32f)),
                modifier = Modifier
                  .height(48.dp)
                  .testTag("reader_page_chip"),
              ) {
                Box(
                  contentAlignment = Alignment.Center,
                  modifier = Modifier.padding(horizontal = 10.dp),
                ) {
                  Text(
                    text = "ص ${toArabicIndicDigits(currentVisiblePage)}",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                  )
                }
              }
            }
          }
        }

        if (isSurahLoading && surahContent == null) {
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .weight(1f),
            contentAlignment = Alignment.Center,
          ) {
            CircularProgressIndicator()
          }
        } else if (surahContent != null) {
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .weight(1f),
          ) {
            LazyColumn(
              state = listState,
              modifier = Modifier.fillMaxSize(),
              contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              item(key = "surah_info_header") {
                SurahInfoHeaderCard(summary = surahContent.summary)
              }

              val basmalah = surahContent.basmalahText
              if (basmalah != null) {
                item(key = "basmalah_header") {
                  Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(
                      containerColor = LocalAzkarColors.current.softPrimaryContainer,
                    ),
                    border = BorderStroke(
                      1.dp,
                      LocalAzkarColors.current.gold.copy(alpha = 0.35f),
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    modifier = Modifier
                      .fillMaxWidth()
                      .padding(bottom = 4.dp),
                  ) {
                    Text(
                      text = QuranDisplayTextFormatter.formatForQuranDisplay(basmalah, settings.dhikrFontChoice),
                      fontFamily = fontFamilyForQuranChoice(settings.dhikrFontChoice),
                      fontSize = (settings.dhikrFontSizeSp + 2f).coerceIn(22f, 44f).sp,
                      lineHeight = ((settings.dhikrFontSizeSp + 2f) * 1.9f).sp,
                      color = LocalAzkarColors.current.gold,
                      textAlign = TextAlign.Center,
                      modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                        .testTag("surah_basmalah_text"),
                    )
                  }
                }
              }

              itemsIndexed(
                items = pageChunks,
                key = { idx, chunk ->
                  "chunk_${surahContent.summary.id}_p${chunk.page}_${chunk.verses.firstOrNull()?.id ?: idx}"
                },
              ) { chunkIdx, chunk ->
                Column(modifier = Modifier.fillMaxWidth()) {
                  if (chunk.isPageStart) {
                    Row(
                      modifier = Modifier
                        .fillMaxWidth()
                        .onSizeChanged { chunkHeaderHeightPx[chunkIdx] = it.height }
                        .padding(top = 6.dp, bottom = 6.dp),
                      verticalAlignment = Alignment.CenterVertically,
                    ) {
                      HorizontalDivider(
                        modifier = Modifier.weight(1f),
                        color = LocalAzkarColors.current.cardBorder,
                      )
                      Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = LocalAzkarColors.current.goldContainer,
                        border = BorderStroke(
                          1.dp,
                          LocalAzkarColors.current.gold.copy(alpha = 0.4f),
                        ),
                        modifier = Modifier.padding(horizontal = 10.dp),
                      ) {
                        Text(
                          text = "صفحة ${toArabicIndicDigits(chunk.page)}",
                          style = MaterialTheme.typography.labelMedium,
                          color = LocalAzkarColors.current.gold,
                          fontWeight = FontWeight.SemiBold,
                          modifier = Modifier
                            .padding(horizontal = 10.dp, vertical = 3.dp)
                            .testTag("mushaf_page_marker_${chunk.page}"),
                        )
                      }
                      HorizontalDivider(
                        modifier = Modifier.weight(1f),
                        color = LocalAzkarColors.current.cardBorder,
                      )
                    }
                  }
                  QuranChunkParagraph(
                    verses = chunk.verses,
                    selectedAyahId = selectedAyahId,
                    memorizedAyahId = activeMemorizedAyahId,
                    loadingAyahId = loadingAyahIdForSurah,
                    bookmarkedAyahIds = bookmarkedAyahIds,
                    fontSizeSp = settings.dhikrFontSizeSp,
                    fontChoice = settings.dhikrFontChoice,
                    onTapAyah = onSelectAyah,
                    onLongPressAyah = { ayahId ->
                      onAyahLongPressHaptic()
                      longPressedAyahId = ayahId
                    },
                    onAyahBoundsChanged = { reported ->
                      reported.forEach { (ayahId, bounds) ->
                        chunkAyahBounds[ayahId] = bounds
                      }
                    },
                  )
                }
              }

              if (loadedVerseCount < totalVerses) {
                item(key = "loading_more_verses") {
                  Box(
                    modifier = Modifier
                      .fillMaxWidth()
                      .padding(vertical = 16.dp),
                    contentAlignment = Alignment.Center,
                  ) {
                    OutlinedButton(
                      onClick = {
                        loadedVerseCount = (loadedVerseCount + PROGRESSIVE_BATCH_SIZE).coerceAtMost(totalVerses)
                      },
                      modifier = Modifier.height(48.dp),
                    ) {
                      Text(
                        "تحميل المزيد (${toArabicIndicDigits(loadedVerseCount)} من ${toArabicIndicDigits(totalVerses)})",
                      )
                    }
                  }
                }
              }
            }

            androidx.compose.animation.AnimatedVisibility(
              visible = !autoFollowState.isEnabled && activeMemorizedAyahId != null,
              enter = fadeIn(tween(180)),
              exit = fadeOut(tween(180)),
              modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 14.dp),
            ) {
              Surface(
                onClick = {
                  val target = activeMemorizedAyahId ?: return@Surface
                  autoFollowState = autoFollowState.onResumeClicked()
                  coroutineScope.launch {
                    if (target > loadedVerseCount && totalVerses > 0) {
                      loadedVerseCount = (target + VERSES_PER_CHUNK).coerceAtMost(totalVerses)
                      withFrameNanos {}
                    }
                    centerAyahInReader(targetAyah = target, animate = true)
                  }
                },
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                shadowElevation = 4.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                modifier = Modifier
                  .heightIn(min = 48.dp)
                  .testTag("reader_return_to_active_ayah_button"),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.CenterFocusStrong,
                    contentDescription = "العودة إلى الآية الحالية",
                    modifier = Modifier.size(18.dp),
                  )
                  Text(
                    text = "العودة إلى الآية الحالية",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                  )
                }
              }
            }
          }

          val currentSurahId = surahContent.summary.id
          val currentSurahName = surahContent.summary.nameAr
          val inlineAudioAlert = if (!showAudioControlsSheet) {
            audioUiState.errorMessage ?: audioUiState.statusNotice
          } else {
            null
          }
          val isInlineError = audioUiState.errorMessage != null
          if (!inlineAudioAlert.isNullOrBlank()) {
            Surface(
              color = if (isInlineError) {
                MaterialTheme.colorScheme.errorContainer
              } else {
                LocalAzkarColors.current.goldContainer
              },
              modifier = Modifier
                .fillMaxWidth()
                .testTag("audio_inline_alert_banner"),
            ) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Text(
                  text = inlineAudioAlert,
                  style = MaterialTheme.typography.bodySmall,
                  color = if (isInlineError) {
                    MaterialTheme.colorScheme.onErrorContainer
                  } else {
                    MaterialTheme.colorScheme.onSurface
                  },
                  modifier = Modifier.weight(1f),
                )
                if (isInlineError && audioUiState.canRetryLastPlayback) {
                  FilledTonalButton(
                    onClick = onRetryAudio,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier
                      .heightIn(min = 48.dp)
                      .testTag("audio_retry_button"),
                  ) {
                    Text("إعادة المحاولة", fontSize = 11.sp, maxLines = 1)
                  }
                }
                IconButton(
                  onClick = onClearAudioMessages,
                  modifier = Modifier.size(48.dp),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "إغلاق التنبيه",
                  )
                }
              }
            }
          }

          if (audioUiState.isSleepTimerActive && audioUiState.activeSurahId == currentSurahId) {
            SleepTimerStatusBar(
              audioState = audioUiState,
              onAddFiveMinutes = onAddSleepTimerFiveMin,
              onCancelTimer = onCancelSleepTimer,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            )
          }

          QuranAudioDockBar(
            surahId = currentSurahId,
            surahNameAr = currentSurahName,
            audioState = audioUiState,
            downloadedAudios = downloadedAudios,
            downloadProgressMap = downloadProgressMap,
            onPlayOrToggleNormal = {
              val isSameActive = audioUiState.activeSurahId == currentSurahId && (audioUiState.isPlaying || audioUiState.isBuffering)
              when (
                val action = QuranAudioLogic.resolveReaderPlayAction(
                  surahId = currentSurahId,
                  activeSurahId = audioUiState.activeSurahId,
                  activeAyahId = audioUiState.activeAyahId,
                  selectedAyahId = selectedAyahId,
                  isSameSurahActive = isSameActive,
                  lastListenSurahId = audioUiState.lastListenSnapshot?.surahId,
                  lastListenPositionMs = audioUiState.lastListenSnapshot?.positionMs ?: 0L,
                )
              ) {
                is QuranAudioLogic.ReaderPlayAction.PlayFromAyah -> {
                  autoFollowState = AyahScrollCentering.AutoFollowState(isEnabled = true)
                  onPlayFromAyah(currentSurahId, currentSurahName, action.ayahId, null, false, 1)
                }
                else -> onPlayOrToggleNormalSurah(currentSurahId, currentSurahName)
              }
            },
            onSkipMemorizationRead = onSkipMemorizationRead,
            onStopPlayback = onStopAudio,
            onDownloadSurah = {
              onDownloadSurahAudio(currentSurahId, currentSurahName)
            },
            onOpenControlsSheet = { showAudioControlsSheet = true },
            onOpenReciterPicker = { showReciterPickerSheet = true },
            onOpenAmbientMode = onOpenAmbientMode,
          )

          SurahReaderFooterBar(
            surahId = currentSurahId,
            surahName = currentSurahName,
            currentPage = currentVisiblePage,
            hasSurahList = surahs.isNotEmpty(),
            onPrevSurah = {
              if (currentSurahId > 1) {
                onOpenSurah(currentSurahId - 1)
              }
            },
            onNextSurah = {
              if (currentSurahId < 114) {
                onOpenSurah(currentSurahId + 1)
              }
            },
            onOpenSurahPicker = { showSurahPickerSheet = true },
            onJumpPage = { showJumpPageDialog = true },
          )
        }
      }

      if (showAudioControlsSheet && surahContent != null) {
        val currentSurahId = surahContent.summary.id
        val currentSurahName = surahContent.summary.nameAr
        QuranAudioControlsSheet(
          surahId = currentSurahId,
          surahNameAr = currentSurahName,
          totalSurahVerses = surahContent.summary.totalVerses,
          audioState = audioUiState,
          downloadedAudios = downloadedAudios,
          downloadProgressMap = downloadProgressMap,
          onDismiss = { showAudioControlsSheet = false },
          onOpenReciterPicker = { showReciterPickerSheet = true },
          onOpenDownloadsManager = {
            showAudioControlsSheet = false
            showDownloadsSheet = true
          },
          onSelectQualityTier = onSelectAudioQualityTier,
          onSelectPlaybackMode = onSelectAudioPlaybackMode,
          onPlayOrToggleNormal = {
            val isSameActive = audioUiState.activeSurahId == currentSurahId && (audioUiState.isPlaying || audioUiState.isBuffering)
            when (
              val action = QuranAudioLogic.resolveReaderPlayAction(
                surahId = currentSurahId,
                activeSurahId = audioUiState.activeSurahId,
                activeAyahId = audioUiState.activeAyahId,
                selectedAyahId = selectedAyahId,
                isSameSurahActive = isSameActive,
                lastListenSurahId = audioUiState.lastListenSnapshot?.surahId,
                lastListenPositionMs = audioUiState.lastListenSnapshot?.positionMs ?: 0L,
              )
            ) {
              is QuranAudioLogic.ReaderPlayAction.PlayFromAyah -> {
                autoFollowState = AyahScrollCentering.AutoFollowState(isEnabled = true)
                onPlayFromAyah(currentSurahId, currentSurahName, action.ayahId, null, false, 1)
              }
              else -> onPlayOrToggleNormalSurah(currentSurahId, currentSurahName)
            }
          },
          onSeekTo = onSeekAudio,
          onSetSpeed = onSetAudioSpeed,
          onStopPlayback = onStopAudio,
          onStartMemorization = { startAyah, endAyah, readSec, repeats ->
            onStartMemorization(
              currentSurahId,
              currentSurahName,
              startAyah,
              endAyah,
              readSec,
              repeats,
              surahContent.summary.totalVerses,
            )
          },
          onSkipMemorizationRead = onSkipMemorizationRead,
          onDownloadSurah = {
            onDownloadSurahAudio(currentSurahId, currentSurahName)
          },
          onCancelDownload = onCancelSurahDownload,
          onPlayDownloadedItem = { item ->
            onPlayDownloadedAudio(item)
            if (item.surahId != currentSurahId) {
              onOpenSurah(item.surahId)
            }
          },
          onOpenSleepTimer = {
            showAudioControlsSheet = false
            showSleepTimerSheet = true
          },
          onAddSleepTimerFiveMin = onAddSleepTimerFiveMin,
          onCancelSleepTimer = onCancelSleepTimer,
        )
      }

      if (showSleepTimerSheet) {
        SleepTimerBottomSheet(
          audioState = audioUiState,
          onDismiss = { showSleepTimerSheet = false },
          onStartMinutes = onStartSleepTimerMinutes,
          onStartUntilSurahEnd = onStartSleepTimerUntilSurahEnd,
          onAddFiveMinutes = onAddSleepTimerFiveMin,
          onCancelTimer = onCancelSleepTimer,
        )
      }

      val longPressedVerse = if (longPressedAyahId != null && surahContent != null) {
        surahContent.verses.firstOrNull { it.id == longPressedAyahId }
      } else {
        null
      }
      if (longPressedVerse != null && surahContent != null) {
        val lpSurahId = surahContent.summary.id
        val lpSurahName = surahContent.summary.nameAr
        AyahActionsBottomSheet(
          surahNameAr = lpSurahName,
          verse = longPressedVerse,
          isBookmarked = bookmarkedAyahIds.contains(longPressedVerse.id),
          quranFontChoice = settings.dhikrFontChoice,
          onDismiss = { longPressedAyahId = null },
          onPlayFromHere = {
            longPressedAyahId = null
            autoFollowState = AyahScrollCentering.AutoFollowState(isEnabled = true)
            onPlayFromAyah(lpSurahId, lpSurahName, longPressedVerse.id, null, false, 1)
          },
          onPlayThisAyahOnly = {
            longPressedAyahId = null
            autoFollowState = AyahScrollCentering.AutoFollowState(isEnabled = true)
            onPlayFromAyah(lpSurahId, lpSurahName, longPressedVerse.id, longPressedVerse.id, true, 1)
          },
          onOpenRangeRepeat = {
            longPressedAyahId = null
            rangeRepeatInitialAyahId = longPressedVerse.id
          },
          onOpenTafsir = {
            val targetId = longPressedVerse.id
            longPressedAyahId = null
            onSelectAyah(targetId)
          },
          onCopyAyah = {
            try {
              clipboardManager.setText(
                AnnotatedString(
                  "${longPressedVerse.text} ﴿${toArabicIndicDigits(longPressedVerse.id)}﴾ [سورة $lpSurahName]",
                ),
              )
            } catch (_: Exception) {
            }
            longPressedAyahId = null
          },
          onToggleBookmark = {
            onToggleBookmark(longPressedVerse)
            longPressedAyahId = null
          },
        )
      }

      if (rangeRepeatInitialAyahId != null && surahContent != null) {
        val rrSurahId = surahContent.summary.id
        val rrSurahName = surahContent.summary.nameAr
        val rrStart = rangeRepeatInitialAyahId ?: 1
        AyahRangeRepeatBottomSheet(
          surahNameAr = rrSurahName,
          totalVerses = surahContent.summary.totalVerses,
          initialStartAyah = rrStart,
          onDismiss = { rangeRepeatInitialAyahId = null },
          onStartRangeRepeat = { startAyah, endAyah, repeatCount ->
            autoFollowState = AyahScrollCentering.AutoFollowState(isEnabled = true)
            onPlayFromAyah(rrSurahId, rrSurahName, startAyah, endAyah, false, repeatCount)
          },
        )
      }

      if (showReciterPickerSheet) {
        ReciterPickerBottomSheet(
          audioState = audioUiState,
          onDismiss = { showReciterPickerSheet = false },
          onSelectReciter = onSelectAudioReciter,
          onRefreshCatalog = onRefreshAudioReciters,
        )
      }

      audioUiState.missingAyahTimingPrompt?.let { prompt ->
        AlertDialog(
          onDismissRequest = onDismissMissingAyahTimingPrompt,
          title = { Text("تعذّر تحديد موضع الآية") },
          text = {
            Text(
              "${prompt.messageAr}\n\n(سورة ${prompt.surahNameAr} - الآية ${toArabicIndicDigits(prompt.ayahId)})",
            )
          },
          confirmButton = {
            TextButton(
              onClick = onConfirmPlayFromSurahStartForPrompt,
              modifier = Modifier.testTag("missing_timing_start_from_beginning_button"),
            ) {
              Text("ابدأ من أول السورة")
            }
          },
          dismissButton = {
            TextButton(
              onClick = onDismissMissingAyahTimingPrompt,
              modifier = Modifier.testTag("missing_timing_cancel_button"),
            ) {
              Text("إلغاء")
            }
          },
        )
      }

      if (showDownloadsSheet) {
        SavedDownloadsBottomSheet(
          downloadedAudios = downloadedAudios,
          activeSurahId = audioUiState.activeSurahId,
          isPlaying = audioUiState.isPlaying,
          onDismiss = { showDownloadsSheet = false },
          onPlayDownloaded = { item ->
            onPlayDownloadedAudio(item)
            if (item.surahId != surahContent?.summary?.id) {
              onOpenSurah(item.surahId)
            }
          },
          onDeleteDownloaded = onDeleteDownloadedAudio,
          onClearAllDownloads = onClearAllDownloads,
        )
      }

      // Tafsir Bottom Sheet when an ayah is selected
      val activeVerse = if (selectedAyahId != null && surahContent != null) {
        surahContent.verses.firstOrNull { it.id == selectedAyahId }
      } else {
        null
      }

      if (activeVerse != null && surahContent != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val sheetScrollState = rememberScrollState()
        val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        val swipeThresholdPx = with(LocalDensity.current) { 64.dp.toPx() }
        var actionStatus by remember(surahContent.summary.id, activeVerse.id) { mutableStateOf<String?>(null) }
        var totalDragX by remember(surahContent.summary.id, activeVerse.id) { mutableFloatStateOf(0f) }

        val canGoPrev = !(surahContent.summary.id == 1 && activeVerse.id == 1)
        val canGoNext = !(surahContent.summary.id == 114 && activeVerse.id >= surahContent.summary.totalVerses)
        val isBookmarked = bookmarkedAyahIds.contains(activeVerse.id)
        val tafsirText = tafsirMap[activeVerse.id]
        val activeSource = TafsirSources.entries.firstOrNull { it.slug == activeTafsirSlug }
          ?: TafsirSources.defaultSource

        LaunchedEffect(surahContent.summary.id, activeVerse.id) {
          sheetScrollState.scrollTo(0)
        }

        ModalBottomSheet(
          onDismissRequest = onDismissTafsir,
          sheetState = sheetState,
          containerColor = MaterialTheme.colorScheme.surface,
          modifier = Modifier.testTag("tafsir_bottom_sheet"),
        ) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .pointerInput(surahContent.summary.id, activeVerse.id, canGoPrev, canGoNext, isRtl) {
                detectHorizontalDragGestures(
                  onDragStart = { totalDragX = 0f },
                  onDragCancel = { totalDragX = 0f },
                  onHorizontalDrag = { _, dragAmount ->
                    totalDragX += dragAmount
                  },
                  onDragEnd = {
                    val isNextSwipe = if (isRtl) {
                      totalDragX > swipeThresholdPx
                    } else {
                      totalDragX < -swipeThresholdPx
                    }
                    val isPrevSwipe = if (isRtl) {
                      totalDragX < -swipeThresholdPx
                    } else {
                      totalDragX > swipeThresholdPx
                    }
                    if (isNextSwipe && canGoNext) {
                      onNavigateNextAyah()
                    } else if (isPrevSwipe && canGoPrev) {
                      onNavigatePrevAyah()
                    }
                    totalDragX = 0f
                  },
                )
              }
              .verticalScroll(sheetScrollState)
              .padding(horizontal = 20.dp)
              .padding(bottom = 24.dp),
          ) {
            // Sheet Header + Previous/Next Ayah navigation (supports cross-surah boundaries)
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                val pageSuffix = if (activeVerse.page > 0) {
                  " • صفحة ${toArabicIndicDigits(activeVerse.page)}"
                } else {
                  ""
                }
                Text(
                  text = "سورة ${surahContent.summary.nameAr} • الآية ${toArabicIndicDigits(activeVerse.id)}$pageSuffix",
                  style = MaterialTheme.typography.titleMedium,
                  color = MaterialTheme.colorScheme.primary,
                  fontWeight = FontWeight.Bold,
                )
              }
              IconButton(
                onClick = onNavigatePrevAyah,
                enabled = canGoPrev,
                modifier = Modifier
                  .size(48.dp)
                  .testTag("tafsir_prev_ayah"),
              ) {
                Icon(
                  imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                  contentDescription = "الآية السابقة",
                )
              }
              IconButton(
                onClick = onNavigateNextAyah,
                enabled = canGoNext,
                modifier = Modifier
                  .size(48.dp)
                  .testTag("tafsir_next_ayah"),
              ) {
                Icon(
                  imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                  contentDescription = "الآية التالية",
                )
              }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Selected Ayah text
            Surface(
              shape = RoundedCornerShape(16.dp),
              color = LocalAzkarColors.current.softPrimaryContainer,
              border = BorderStroke(
                1.dp,
                MaterialTheme.colorScheme.primary.copy(alpha = 0.25f),
              ),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(
                text = "${QuranDisplayTextFormatter.formatForQuranDisplay(activeVerse.text, settings.dhikrFontChoice)} ﴿${toArabicIndicDigits(activeVerse.id)}﴾",
                fontFamily = fontFamilyForQuranChoice(settings.dhikrFontChoice),
                fontSize = settings.dhikrFontSizeSp.coerceIn(20f, 38f).sp,
                lineHeight = (settings.dhikrFontSizeSp.coerceIn(20f, 38f) * 1.9f).sp,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(14.dp),
              )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Prominent 48dp Previous / Next Ayah buttons (supports cross-surah)
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              OutlinedButton(
                onClick = onNavigatePrevAyah,
                enabled = canGoPrev,
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 12.dp),
                modifier = Modifier
                  .weight(1f)
                  .height(48.dp)
                  .testTag("tafsir_prev_ayah_button"),
              ) {
                Icon(
                  imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("الآية السابقة")
              }

              FilledTonalButton(
                onClick = onNavigateNextAyah,
                enabled = canGoNext,
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 12.dp),
                modifier = Modifier
                  .weight(1f)
                  .height(48.dp)
                  .testTag("tafsir_next_ayah_button"),
              ) {
                Text("الآية التالية")
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                  imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
              }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Audio controls inside Tafsir sheet: "استماع" + "كرر هذه الآية" (1, 3, 5, مفتوح)
            var showRepeatOptions by remember(surahContent.summary.id, activeVerse.id) { mutableStateOf(false) }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              FilledTonalButton(
                onClick = {
                  onPlayFromAyah(
                    surahContent.summary.id,
                    surahContent.summary.nameAr,
                    activeVerse.id,
                    null,
                    false,
                    1,
                  )
                  onDismissTafsir()
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                  .weight(1f)
                  .heightIn(min = 48.dp)
                  .testTag("tafsir_listen_ayah_button"),
              ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("استماع")
              }

              OutlinedButton(
                onClick = { showRepeatOptions = !showRepeatOptions },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                  .weight(1f)
                  .heightIn(min = 48.dp)
                  .testTag("tafsir_repeat_ayah_button"),
              ) {
                Icon(Icons.Rounded.Repeat, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("كرر هذه الآية")
              }
            }

            if (showRepeatOptions) {
              Spacer(modifier = Modifier.height(6.dp))
              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                listOf(1, 3, 5, QuranAudioLogic.REPEAT_INFINITE).forEach { rep ->
                  val label = if (rep == QuranAudioLogic.REPEAT_INFINITE) "مفتوح" else "${toArabicIndicDigits(rep)}×"
                  FilterChip(
                    selected = false,
                    onClick = {
                      onPlayFromAyah(
                        surahContent.summary.id,
                        surahContent.summary.nameAr,
                        activeVerse.id,
                        activeVerse.id,
                        true,
                        rep,
                      )
                      onDismissTafsir()
                    },
                    label = { Text(label) },
                    modifier = Modifier
                      .heightIn(min = 48.dp)
                      .testTag("tafsir_repeat_option_$rep"),
                  )
                }
              }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Tafsir Source Selector (tabs appear when multiple tafsir sources exist)
            if (TafsirSources.entries.size > 1) {
              val selectedTabIndex = TafsirSources.entries
                .indexOfFirst { it.slug == activeTafsirSlug }
                .coerceAtLeast(0)
              TabRow(selectedTabIndex = selectedTabIndex) {
                TafsirSources.entries.forEach { source ->
                  Tab(
                    selected = source.slug == activeTafsirSlug,
                    onClick = { onSelectTafsirSource(source.slug) },
                    text = { Text(source.nameAr) },
                  )
                }
              }
              Spacer(modifier = Modifier.height(12.dp))
            } else {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                FilterChip(
                  selected = true,
                  onClick = {},
                  label = { Text(activeSource.nameAr) },
                  colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                    selectedLabelColor = MaterialTheme.colorScheme.primary,
                  ),
                )
              }
              Spacer(modifier = Modifier.height(8.dp))
            }

            // Tafsir Body (follows user font size setting)
            val tafsirFontSize = (settings.dhikrFontSizeSp * 0.72f).coerceIn(15f, 30f)
            if (isTafsirLoading) {
              Box(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(vertical = 20.dp),
                contentAlignment = Alignment.Center,
              ) {
                CircularProgressIndicator(modifier = Modifier.size(28.dp))
              }
            } else if (!tafsirText.isNullOrBlank()) {
              Text(
                text = tafsirText,
                style = MaterialTheme.typography.bodyLarge.copy(
                  fontSize = tafsirFontSize.sp,
                  lineHeight = (tafsirFontSize * 1.65f).sp,
                ),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("tafsir_body_text"),
              )
            } else {
              Text(
                text = "تعذر العثور على نص التفسير لهذه الآية.",
                style = MaterialTheme.typography.bodyMedium,
                color = LocalAzkarColors.current.mutedText,
              )
            }

            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider(color = LocalAzkarColors.current.cardBorder)
            Spacer(modifier = Modifier.height(14.dp))

            // Actions: Copy Ayah, Copy Tafsir, Bookmark, Share
            FlowRow(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              OutlinedButton(
                onClick = {
                  try {
                    clipboardManager.setText(
                      AnnotatedString(
                        "${activeVerse.text} ﴿${toArabicIndicDigits(activeVerse.id)}﴾ [سورة ${surahContent.summary.nameAr}]",
                      ),
                    )
                    actionStatus = "تم نسخ الآية الكريمة"
                  } catch (_: Exception) {
                    actionStatus = "تعذر النسخ"
                  }
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                  .height(48.dp)
                  .testTag("copy_ayah_button"),
              ) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("نسخ الآية")
              }

              OutlinedButton(
                onClick = {
                  if (!tafsirText.isNullOrBlank()) {
                    try {
                      clipboardManager.setText(
                        AnnotatedString(
                          "${activeSource.nameAr} — سورة ${surahContent.summary.nameAr} (${activeVerse.id}):\n$tafsirText",
                        ),
                      )
                      actionStatus = "تم نسخ التفسير"
                    } catch (_: Exception) {
                      actionStatus = "تعذر النسخ"
                    }
                  }
                },
                enabled = !tafsirText.isNullOrBlank(),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                  .height(48.dp)
                  .testTag("copy_tafsir_button"),
              ) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("نسخ التفسير")
              }

              FilledTonalButton(
                onClick = {
                  onToggleBookmark(activeVerse)
                  actionStatus = if (isBookmarked) "تمت إزالة العلامة" else "تم حفظ العلامة"
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                  .height(48.dp)
                  .testTag("bookmark_ayah_button"),
              ) {
                Icon(
                  imageVector = if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (isBookmarked) "إزالة العلامة" else "إضافة علامة")
              }

              OutlinedButton(
                onClick = {
                  val shareText = buildString {
                    append("${activeVerse.text} ﴿${toArabicIndicDigits(activeVerse.id)}﴾\n")
                    append("— سورة ${surahContent.summary.nameAr}\n")
                    if (!tafsirText.isNullOrBlank()) {
                      append("\n${activeSource.nameAr}:\n$tafsirText")
                    }
                  }
                  val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, shareText)
                  }
                  try {
                    context.startActivity(Intent.createChooser(shareIntent, "مشاركة الآية والتفسير"))
                  } catch (_: Exception) {
                  }
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                  .height(48.dp)
                  .testTag("share_ayah_button"),
              ) {
                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("مشاركة")
              }
            }

            actionStatus?.let { msg ->
              Spacer(modifier = Modifier.height(10.dp))
              Text(
                text = msg,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                  .fillMaxWidth()
                  .clip(RoundedCornerShape(8.dp))
                  .background(LocalAzkarColors.current.softPrimaryContainer)
                  .padding(horizontal = 12.dp, vertical = 8.dp),
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun SurahInfoHeaderCard(
  summary: SurahSummary,
  modifier: Modifier = Modifier,
) {
  val gold = LocalAzkarColors.current.gold
  val goldContainer = LocalAzkarColors.current.goldContainer

  Card(
    shape = MaterialTheme.shapes.large,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.2.dp, gold.copy(alpha = 0.45f)),
    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    modifier = modifier
      .fillMaxWidth()
      .testTag("surah_info_header_card"),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.weight(1f),
      ) {
        Text(
          text = "ترتيبها",
          style = MaterialTheme.typography.labelSmall,
          color = LocalAzkarColors.current.mutedText,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = toArabicIndicDigits(summary.id),
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.Bold,
          color = gold,
        )
      }

      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.weight(1.6f),
      ) {
        Text(
          text = "سُورَةُ",
          style = MaterialTheme.typography.labelSmall,
          color = LocalAzkarColors.current.mutedText,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = goldContainer,
          border = BorderStroke(1.dp, gold.copy(alpha = 0.55f)),
        ) {
          Text(
            text = summary.nameAr,
            fontFamily = AmiriFontFamily,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = gold,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
          )
        }
      }

      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.weight(1f),
      ) {
        Text(
          text = "آياتها",
          style = MaterialTheme.typography.labelSmall,
          color = LocalAzkarColors.current.mutedText,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = toArabicIndicDigits(summary.totalVerses),
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.Bold,
          color = gold,
        )
      }
    }
  }
}

@Composable
private fun SurahReaderFooterBar(
  surahId: Int,
  surahName: String,
  currentPage: Int,
  hasSurahList: Boolean,
  onPrevSurah: () -> Unit,
  onNextSurah: () -> Unit,
  onOpenSurahPicker: () -> Unit,
  onJumpPage: () -> Unit,
) {
  val extended = LocalAzkarColors.current
  val canPrev = surahId > 1
  val canNext = surahId < 114
  Surface(
    color = extended.navBarSurface,
    tonalElevation = 0.dp,
    modifier = Modifier
      .fillMaxWidth()
      .navigationBarsPadding(),
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      HorizontalDivider(color = extended.cardBorder.copy(alpha = 0.7f))
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
          modifier = Modifier.weight(1f),
        ) {
          IconButton(
            onClick = onPrevSurah,
            enabled = canPrev,
            modifier = Modifier
              .size(48.dp)
              .testTag("reader_prev_surah_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
              contentDescription = "السورة السابقة",
              tint = if (canPrev) MaterialTheme.colorScheme.primary else extended.mutedText.copy(alpha = 0.4f),
            )
          }

          Surface(
            onClick = onOpenSurahPicker,
            enabled = hasSurahList,
            shape = RoundedCornerShape(12.dp),
            color = extended.softPrimaryContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
            modifier = Modifier
              .heightIn(min = 48.dp)
              .weight(1f, fill = false)
              .testTag("reader_bottom_surah_picker"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Text(
                text = surahName,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
              )
              if (hasSurahList) {
                Icon(
                  imageVector = Icons.Rounded.ExpandMore,
                  contentDescription = "اختيار سورة",
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(18.dp),
                )
              }
            }
          }

          IconButton(
            onClick = onNextSurah,
            enabled = canNext,
            modifier = Modifier
              .size(48.dp)
              .testTag("reader_next_surah_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
              contentDescription = "السورة التالية",
              tint = if (canNext) MaterialTheme.colorScheme.primary else extended.mutedText.copy(alpha = 0.4f),
            )
          }
        }

        if (currentPage > 0) {
          Spacer(modifier = Modifier.width(6.dp))
          Surface(
            onClick = onJumpPage,
            shape = RoundedCornerShape(12.dp),
            color = extended.goldContainer,
            border = BorderStroke(1.dp, extended.gold.copy(alpha = 0.35f)),
            modifier = Modifier
              .heightIn(min = 48.dp)
              .testTag("reader_bottom_page_button"),
          ) {
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
              Text(
                text = "${toArabicIndicDigits(currentPage)} / ٦٠٤",
                style = MaterialTheme.typography.labelLarge,
                color = extended.gold,
                fontWeight = FontWeight.Bold,
              )
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuickSurahPickerBottomSheet(
  surahs: List<SurahSummary>,
  currentSurahId: Int?,
  onDismiss: () -> Unit,
  onSelectSurah: (Int) -> Unit,
) {
  val extended = LocalAzkarColors.current
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var query by rememberSaveable { mutableStateOf("") }

  val filteredSurahs = remember(surahs, query) {
    val q = normalizeArabicForSearch(query)
    if (q.isEmpty()) {
      surahs
    } else {
      surahs.filter { surah ->
        normalizeArabicForSearch(surah.nameAr).contains(q) ||
          surah.transliteration.lowercase(Locale.ROOT).contains(q) ||
          surah.id.toString() == q ||
          toArabicIndicDigits(surah.id) == q
      }
    }
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surface,
    modifier = Modifier.testTag("reader_surah_picker_sheet"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 18.dp)
        .padding(bottom = 22.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text(
        text = "التنقل السريع بين السور",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
      )

      OutlinedTextField(
        value = query,
        onValueChange = { query = it },
        placeholder = { Text("ابحث باسم السورة أو رقمها...") },
        leadingIcon = {
          Icon(
            imageVector = Icons.Rounded.Search,
            contentDescription = "بحث",
          )
        },
        trailingIcon = {
          if (query.isNotEmpty()) {
            IconButton(
              onClick = { query = "" },
              modifier = Modifier.size(48.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "مسح البحث",
              )
            }
          }
        },
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        colors = OutlinedTextFieldDefaults.colors(
          focusedBorderColor = MaterialTheme.colorScheme.primary,
          unfocusedBorderColor = extended.cardBorder,
        ),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("reader_surah_picker_search"),
      )

      LazyColumn(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 420.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        items(filteredSurahs, key = { it.id }) { surah ->
          val isCurrent = surah.id == currentSurahId
          Surface(
            onClick = { onSelectSurah(surah.id) },
            shape = RoundedCornerShape(16.dp),
            color = if (isCurrent) extended.softPrimaryContainer else MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(
              width = if (isCurrent) 1.5.dp else AzkarDimens.BorderWidth,
              color = if (isCurrent) MaterialTheme.colorScheme.primary else extended.cardBorder,
            ),
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = 56.dp)
              .testTag("reader_surah_option_${surah.id}"),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f),
              ) {
                Surface(
                  shape = RoundedCornerShape(10.dp),
                  color = if (isCurrent) MaterialTheme.colorScheme.primary else extended.goldContainer,
                  modifier = Modifier.size(36.dp),
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    Text(
                      text = toArabicIndicDigits(surah.id),
                      style = MaterialTheme.typography.labelLarge,
                      fontWeight = FontWeight.Bold,
                      color = if (isCurrent) MaterialTheme.colorScheme.onPrimary else extended.gold,
                    )
                  }
                }
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = "سورة ${surah.nameAr}",
                    fontFamily = AmiriFontFamily,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text = "${surah.type.labelAr} • ${toArabicIndicDigits(surah.totalVerses)} آية",
                    style = MaterialTheme.typography.bodySmall,
                    color = extended.mutedText,
                  )
                }
              }
              if (surah.startPage > 0) {
                Text(
                  text = "ص ${toArabicIndicDigits(surah.startPage)}",
                  style = MaterialTheme.typography.labelMedium,
                  color = extended.gold,
                  fontWeight = FontWeight.SemiBold,
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun QuranChunkParagraph(
  verses: List<QuranVerse>,
  selectedAyahId: Int?,
  memorizedAyahId: Int?,
  loadingAyahId: Int? = null,
  bookmarkedAyahIds: Set<Int>,
  fontSizeSp: Float,
  fontChoice: com.example.model.DhikrFontChoice = com.example.model.DhikrFontChoice.AMIRI,
  onTapAyah: (Int) -> Unit,
  onLongPressAyah: (Int) -> Unit = {},
  onAyahBoundsChanged: (Map<Int, Pair<Float, Float>>) -> Unit = {},
) {
  val primary = MaterialTheme.colorScheme.primary
  val gold = LocalAzkarColors.current.gold
  val highlightBg = primary.copy(alpha = 0.22f)
  val memorizedBg = gold.copy(alpha = 0.26f)
  val bookmarkBg = gold.copy(alpha = 0.14f)
  val onSurface = MaterialTheme.colorScheme.onSurface
  val quranFontFamily = fontFamilyForQuranChoice(fontChoice)

  val annotated = remember(verses, selectedAyahId, memorizedAyahId, bookmarkedAyahIds, primary, gold, onSurface, fontChoice) {
    buildAnnotatedString {
      verses.forEachIndexed { idx, verse ->
        val isSelected = verse.id == selectedAyahId
        val isMemorizedActive = verse.id == memorizedAyahId
        val isBookmarked = bookmarkedAyahIds.contains(verse.id)

        pushStringAnnotation(tag = AYAH_TAG, annotation = verse.id.toString())
        val verseStyle = when {
          isSelected -> SpanStyle(color = primary, background = highlightBg)
          isMemorizedActive -> SpanStyle(color = gold, background = memorizedBg)
          isBookmarked -> SpanStyle(color = onSurface, background = bookmarkBg)
          else -> SpanStyle(color = onSurface)
        }
        withStyle(verseStyle) {
          append(QuranDisplayTextFormatter.formatForQuranDisplay(verse.text, fontChoice))
          append(" ")
        }
        appendInlineContent(
          id = "ayah_${verse.id}",
          alternateText = "﴿${toArabicIndicDigits(verse.id)}﴾",
        )
        pop()

        if (idx < verses.lastIndex) {
          append("  ")
        }
      }
    }
  }

  val inlineContent = remember(verses, selectedAyahId, memorizedAyahId, loadingAyahId, fontSizeSp, primary, gold) {
    val badgeSizeSp = (fontSizeSp * 1.18f).coerceIn(22f, 44f)
    verses.associate { verse ->
      val isSelected = verse.id == selectedAyahId
      val isMemorizedActive = verse.id == memorizedAyahId
      val isLoadingThisAyah = verse.id == loadingAyahId
      val ringColor = if (isSelected || isLoadingThisAyah) primary else gold
      val labelScale = when {
        verse.id >= 100 -> 0.42f
        verse.id >= 10 -> 0.48f
        else -> 0.56f
      }
      val numberTextSize = (fontSizeSp * labelScale).coerceIn(10f, 18f).sp

      "ayah_${verse.id}" to InlineTextContent(
        placeholder = Placeholder(
          width = badgeSizeSp.sp,
          height = badgeSizeSp.sp,
          placeholderVerticalAlign = PlaceholderVerticalAlign.Center,
        ),
      ) {
        Box(
          modifier = Modifier.fillMaxSize(),
          contentAlignment = Alignment.Center,
        ) {
          Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = (size.minDimension / 2f) * 0.88f
            val outerStroke = Stroke(width = (size.minDimension * 0.08f).coerceAtLeast(1.4f))
            val innerStroke = Stroke(width = (size.minDimension * 0.045f).coerceAtLeast(0.8f))
            drawCircle(
              color = ringColor.copy(alpha = if (isSelected) 0.22f else 0.12f),
              radius = radius,
            )
            drawCircle(
              color = ringColor,
              radius = radius,
              style = outerStroke,
            )
            drawCircle(
              color = ringColor.copy(alpha = 0.5f),
              radius = radius * 0.78f,
              style = innerStroke,
            )
          }
          if (isLoadingThisAyah) {
            CircularProgressIndicator(
              color = primary,
              strokeWidth = 2.dp,
              modifier = Modifier
                .fillMaxSize()
                .padding(2.dp)
                .testTag("ayah_loading_spinner_${verse.id}"),
            )
          } else {
            Text(
              text = toArabicIndicDigits(verse.id),
              fontFamily = CairoFontFamily,
              fontWeight = FontWeight.Bold,
              fontSize = numberTextSize,
              lineHeight = numberTextSize,
              color = ringColor,
              textAlign = TextAlign.Center,
              maxLines = 1,
            )
          }
        }
      }
    }
  }

  var layoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }

  Card(
    shape = MaterialTheme.shapes.large,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(AzkarDimens.BorderWidth, LocalAzkarColors.current.cardBorder),
    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Text(
      text = annotated,
      inlineContent = inlineContent,
      style = TextStyle(
        fontFamily = quranFontFamily,
        fontSize = fontSizeSp.sp,
        lineHeight = (fontSizeSp * 2.15f).sp,
        textAlign = TextAlign.Start,
      ),
      onTextLayout = { result ->
        layoutResult = result
        if (annotated.isNotEmpty() && verses.isNotEmpty()) {
          val maxIdx = (annotated.length - 1).coerceAtLeast(0)
          val annotationsByAyah = annotated
            .getStringAnnotations(tag = AYAH_TAG, start = 0, end = annotated.length)
            .associateBy { it.item }
          val bounds = HashMap<Int, Pair<Float, Float>>(verses.size)
          for (verse in verses) {
            val range = annotationsByAyah[verse.id.toString()] ?: continue
            val startIdx = range.start.coerceIn(0, maxIdx)
            val endIdx = (range.end - 1).coerceIn(startIdx, maxIdx)
            val startLine = result.getLineForOffset(startIdx)
            val endLine = result.getLineForOffset(endIdx)
            bounds[verse.id] = result.getLineTop(startLine) to result.getLineBottom(endLine)
          }
          onAyahBoundsChanged(bounds)
        }
      },
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 14.dp)
        .pointerInput(annotated) {
          detectTapGestures(
            onTap = { offset ->
              val layout = layoutResult ?: return@detectTapGestures
              val position = layout.getOffsetForPosition(offset)
              val tappedId = annotated
                .getStringAnnotations(tag = AYAH_TAG, start = position, end = position)
                .firstOrNull()
                ?.item
                ?.toIntOrNull()
              if (tappedId != null) {
                onTapAyah(tappedId)
              }
            },
            onLongPress = { offset ->
              val layout = layoutResult ?: return@detectTapGestures
              val position = layout.getOffsetForPosition(offset)
              val pressedId = annotated
                .getStringAnnotations(tag = AYAH_TAG, start = position, end = position)
                .firstOrNull()
                ?.item
                ?.toIntOrNull()
              if (pressedId != null) {
                onLongPressAyah(pressedId)
              }
            },
          )
        },
    )
  }
}
