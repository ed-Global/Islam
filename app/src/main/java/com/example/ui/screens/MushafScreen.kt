package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import com.example.audio.QuranAudioPlayerController
import com.example.audio.QuranDownloadLogic
import com.example.model.AudioPlayerUiState
import com.example.model.DownloadedSurahAudio
import com.example.model.FullDownloadQueueState
import com.example.model.MushafBookmark
import com.example.model.MushafReadingPosition
import com.example.model.SurahDownloadProgress
import com.example.model.SurahSummary
import com.example.model.toArabicIndicDigits
import com.example.ui.components.ArabesqueHeaderBackground
import com.example.ui.components.ConfirmDeleteSingleSurahDialog
import com.example.ui.components.DownloadedSurahCard
import com.example.ui.components.FullQuranDownloadCard
import com.example.ui.components.SecurityIntegrityBanner
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.AmiriQuranFontFamily
import com.example.ui.theme.AzkarDimens
import com.example.ui.theme.LocalAzkarColors
import com.example.util.QuranAudioJsonParser
import com.example.viewmodel.ListScrollPosition
import com.example.viewmodel.normalizeArabicForSearch
import java.util.Locale
import kotlinx.coroutines.flow.distinctUntilChanged

@Composable
fun MushafScreen(
  surahs: List<SurahSummary>,
  readingPosition: MushafReadingPosition?,
  bookmarks: List<MushafBookmark>,
  onOpenSurah: (surahId: Int, initialAyahId: Int?) -> Unit,
  onOpenPage: (Int) -> Unit,
  onRemoveBookmark: (surahId: Int, ayahId: Int) -> Unit,
  integrityWarning: String? = null,
  audioUiState: AudioPlayerUiState = AudioPlayerUiState(),
  downloadedAudios: List<DownloadedSurahAudio> = emptyList(),
  onPlayDownloadedAudio: (DownloadedSurahAudio) -> Unit = {},
  onDeleteDownloadedAudio: (String) -> Unit = {},
  onClearAllDownloads: () -> Unit = {},
  onPauseAudio: () -> Unit = {},
  onResumeAudio: () -> Unit = {},
  onStopAudio: () -> Unit = {},
  onOpenListenScreen: () -> Unit = {},
  initialSelectedSubTab: Int = 0,
  initialSearchQuery: String = "",
  initialSurahsScroll: ListScrollPosition = ListScrollPosition(),
  initialBookmarksScroll: ListScrollPosition = ListScrollPosition(),
  initialDownloadsScroll: ListScrollPosition = ListScrollPosition(),
  pendingScrollToSurahId: Int? = null,
  onSaveSubTab: (Int) -> Unit = {},
  onSaveSearchQuery: (String) -> Unit = {},
  onSaveSurahsScroll: (Int, Int) -> Unit = { _, _ -> },
  onSaveBookmarksScroll: (Int, Int) -> Unit = { _, _ -> },
  onSaveDownloadsScroll: (Int, Int) -> Unit = { _, _ -> },
  onConsumePendingScrollToSurah: () -> Unit = {},
  onOpenSurahFromList: (surahId: Int) -> Unit = { onOpenSurah(it, null) },
  downloadProgressMap: Map<String, SurahDownloadProgress> = emptyMap(),
  downloadQueueState: FullDownloadQueueState = FullDownloadQueueState(),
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
  modifier: Modifier = Modifier,
) {
  val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
  var selectedSubTab by rememberSaveable { mutableIntStateOf(initialSelectedSubTab) } // 0 = Surahs, 1 = Bookmarks, 2 = Downloads
  var searchQuery by rememberSaveable { mutableStateOf(initialSearchQuery) }
  var downloadedOnlyFilter by rememberSaveable { mutableStateOf(false) }
  var showJumpPageDialog by rememberSaveable { mutableStateOf(false) }
  var confirmClearAllDownloads by rememberSaveable { mutableStateOf(false) }
  var pendingDeleteSurah by remember { mutableStateOf<Pair<Int, String>?>(null) }

  val currentReciterKey = audioUiState.selectedReciter()?.key ?: audioUiState.selectedReciterKey
  val downloadedSurahIdsForReciter = remember(downloadedAudios, currentReciterKey) {
    QuranDownloadLogic.downloadedSurahIdsForReciter(downloadedAudios, currentReciterKey)
  }

  val surahsListState = rememberLazyListState(
    initialFirstVisibleItemIndex = initialSurahsScroll.firstVisibleItemIndex,
    initialFirstVisibleItemScrollOffset = initialSurahsScroll.firstVisibleItemScrollOffset,
  )
  val bookmarksListState = rememberLazyListState(
    initialFirstVisibleItemIndex = initialBookmarksScroll.firstVisibleItemIndex,
    initialFirstVisibleItemScrollOffset = initialBookmarksScroll.firstVisibleItemScrollOffset,
  )
  val downloadsListState = rememberLazyListState(
    initialFirstVisibleItemIndex = initialDownloadsScroll.firstVisibleItemIndex,
    initialFirstVisibleItemScrollOffset = initialDownloadsScroll.firstVisibleItemScrollOffset,
  )

  if (showJumpPageDialog) {
    JumpToPageDialog(
      initialPage = null,
      onDismiss = { showJumpPageDialog = false },
      onConfirm = { page ->
        showJumpPageDialog = false
        onOpenPage(page)
      },
    )
  }

  if (confirmClearAllDownloads) {
    AlertDialog(
      onDismissRequest = { confirmClearAllDownloads = false },
      title = { Text("مسح جميع التنزيلات") },
      text = { Text("هل تريد حذف جميع السور الصوتية المنزّلة من الجهاز؟") },
      confirmButton = {
        Button(
          onClick = {
            confirmClearAllDownloads = false
            onClearAllDownloads()
          },
          modifier = Modifier.testTag("mushaf_confirm_clear_downloads"),
        ) {
          Text("حذف الكل")
        }
      },
      dismissButton = {
        TextButton(onClick = { confirmClearAllDownloads = false }) {
          Text("إلغاء")
        }
      },
    )
  }

  pendingDeleteSurah?.let { (surahId, surahName) ->
    ConfirmDeleteSingleSurahDialog(
      surahNameAr = surahName,
      onDismiss = { pendingDeleteSurah = null },
      onConfirmDelete = {
        onDeleteSingleSurah(currentReciterKey, surahId)
        pendingDeleteSurah = null
      },
    )
  }

  val filteredSurahs = remember(surahs, searchQuery, downloadedOnlyFilter, downloadedSurahIdsForReciter) {
    val q = normalizeArabicForSearch(searchQuery)
    surahs.filter { surah ->
      val matchesSearch = q.isEmpty() ||
        normalizeArabicForSearch(surah.nameAr).contains(q) ||
        surah.transliteration.lowercase(Locale.ROOT).contains(q) ||
        surah.id.toString() == q ||
        toArabicIndicDigits(surah.id) == q
      val matchesDownload = !downloadedOnlyFilter || surah.id in downloadedSurahIdsForReciter
      matchesSearch && matchesDownload
    }
  }

  val activeAudioSurahId = audioUiState.activeSurahId
  val hasActiveAudioBar = activeAudioSurahId != null && (
    audioUiState.isPlaying || audioUiState.isBuffering || audioUiState.currentPositionMs > 0L
  )

  val activeListState = when (selectedSubTab) {
    0 -> surahsListState
    1 -> bookmarksListState
    else -> downloadsListState
  }

  LaunchedEffect(surahsListState, surahs.isNotEmpty(), selectedSubTab) {
    if (surahs.isEmpty() || selectedSubTab != 0) return@LaunchedEffect
    snapshotFlow { surahsListState.firstVisibleItemIndex to surahsListState.firstVisibleItemScrollOffset }
      .distinctUntilChanged()
      .collect { (index, offset) -> onSaveSurahsScroll(index, offset) }
  }
  LaunchedEffect(bookmarksListState, bookmarks.isNotEmpty(), selectedSubTab) {
    if (bookmarks.isEmpty() || selectedSubTab != 1) return@LaunchedEffect
    snapshotFlow { bookmarksListState.firstVisibleItemIndex to bookmarksListState.firstVisibleItemScrollOffset }
      .distinctUntilChanged()
      .collect { (index, offset) -> onSaveBookmarksScroll(index, offset) }
  }
  LaunchedEffect(downloadsListState, downloadedAudios.isNotEmpty(), selectedSubTab) {
    if (downloadedAudios.isEmpty() || selectedSubTab != 2) return@LaunchedEffect
    snapshotFlow { downloadsListState.firstVisibleItemIndex to downloadsListState.firstVisibleItemScrollOffset }
      .distinctUntilChanged()
      .collect { (index, offset) -> onSaveDownloadsScroll(index, offset) }
  }

  // Exception: when returning from SurahReader after changing surah via Prev/Next,
  // scroll the surah list to the surah the reader ended on.
  LaunchedEffect(pendingScrollToSurahId, surahs, filteredSurahs, selectedSubTab) {
    val targetId = pendingScrollToSurahId ?: return@LaunchedEffect
    if (surahs.isEmpty()) return@LaunchedEffect
    if (selectedSubTab != 0) {
      selectedSubTab = 0
      onSaveSubTab(0)
      return@LaunchedEffect
    }
    val idxInFiltered = filteredSurahs.indexOfFirst { it.id == targetId }
    if (idxInFiltered < 0) {
      val existsInAll = surahs.any { it.id == targetId }
      if (existsInAll && searchQuery.isNotEmpty()) {
        searchQuery = ""
        onSaveSearchQuery("")
        return@LaunchedEffect
      }
      onConsumePendingScrollToSurah()
      return@LaunchedEffect
    }
    val prefixItems = 1 +
      (if (!integrityWarning.isNullOrBlank()) 1 else 0) +
      1 +
      (if (hasActiveAudioBar) 1 else 0) +
      (if (readingPosition != null) 1 else 0) +
      1
    val targetListIndex = prefixItems + idxInFiltered
    surahsListState.scrollToItem(targetListIndex, 0)
    onSaveSurahsScroll(targetListIndex, 0)
    onConsumePendingScrollToSurah()
  }

  BoxWithConstraints(
    modifier = modifier.fillMaxSize(),
    contentAlignment = Alignment.TopCenter,
  ) {
    LazyColumn(
      state = activeListState,
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 760.dp),
      contentPadding = PaddingValues(bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item(key = "mushaf_header") {
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp)),
        ) {
          ArabesqueHeaderBackground(modifier = Modifier.matchParentSize())
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(
                top = statusBarTop + 18.dp,
                bottom = 20.dp,
                start = 20.dp,
                end = 20.dp,
              ),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = "المصحف الشريف",
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White,
                modifier = Modifier.weight(1f),
              )
              FilledTonalButton(
                onClick = onOpenListenScreen,
                shape = RoundedCornerShape(16.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                modifier = Modifier
                  .heightIn(min = 48.dp)
                  .testTag("mushaf_open_listen_button"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Headphones,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                  text = "استماع",
                  fontWeight = FontWeight.Bold,
                  maxLines = 1,
                )
              }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              text = "قراءة وتفسير بدون إنترنت • اضغط مطولًا على أي آية للاستماع أو التكرار",
              style = MaterialTheme.typography.bodySmall,
              color = Color.White.copy(alpha = 0.88f),
            )
          }
        }
      }

      if (!integrityWarning.isNullOrBlank()) {
        item(key = "mushaf_integrity_banner") {
          SecurityIntegrityBanner(
            warningMessage = integrityWarning,
            modifier = Modifier.padding(horizontal = 16.dp),
          )
        }
      }

      item(key = "mushaf_sub_tabs") {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          FilterChip(
            selected = selectedSubTab == 0,
            onClick = {
              selectedSubTab = 0
              onSaveSubTab(0)
            },
            label = {
              Text(
                text = if (surahs.isNotEmpty()) {
                  "السور (${toArabicIndicDigits(surahs.size)})"
                } else {
                  "السور"
                },
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
              )
            },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
              selectedLabelColor = MaterialTheme.colorScheme.primary,
            ),
            modifier = Modifier
              .weight(1f)
              .heightIn(min = 48.dp)
              .testTag("mushaf_tab_surahs"),
          )

          FilterChip(
            selected = selectedSubTab == 1,
            onClick = {
              selectedSubTab = 1
              onSaveSubTab(1)
            },
            label = {
              Text(
                text = if (bookmarks.isEmpty()) "العلامات"
                else "العلامات (${toArabicIndicDigits(bookmarks.size)})",
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
              )
            },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
              selectedLabelColor = MaterialTheme.colorScheme.primary,
            ),
            modifier = Modifier
              .weight(1f)
              .heightIn(min = 48.dp)
              .testTag("mushaf_tab_bookmarks"),
          )

          FilterChip(
            selected = selectedSubTab == 2,
            onClick = {
              selectedSubTab = 2
              onSaveSubTab(2)
            },
            label = {
              Text(
                text = if (downloadedAudios.isEmpty()) "التنزيلات"
                else "التنزيلات (${toArabicIndicDigits(downloadedAudios.size)})",
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
              )
            },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
              selectedLabelColor = MaterialTheme.colorScheme.primary,
            ),
            modifier = Modifier
              .weight(1f)
              .heightIn(min = 48.dp)
              .testTag("mushaf_tab_downloads"),
          )
        }
      }

      val activeSurahId = audioUiState.activeSurahId
      if (activeSurahId != null && (audioUiState.isPlaying || audioUiState.isBuffering || audioUiState.currentPositionMs > 0L)) {
        item(key = "mushaf_active_audio_bar") {
          Card(
            onClick = { onOpenSurah(activeSurahId, null) },
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = LocalAzkarColors.current.goldContainer),
            border = BorderStroke(1.2.dp, LocalAzkarColors.current.gold.copy(alpha = 0.6f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 16.dp)
              .testTag("mushaf_active_audio_bar"),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                imageVector = Icons.Rounded.GraphicEq,
                contentDescription = null,
                tint = LocalAzkarColors.current.gold,
                modifier = Modifier.size(22.dp),
              )
              Spacer(modifier = Modifier.width(10.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "سورة ${audioUiState.activeSurahNameAr}",
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.Bold,
                  color = MaterialTheme.colorScheme.onSurface,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = "${audioUiState.activeReciterName} • ${audioUiState.activeQualityLabel}",
                  style = MaterialTheme.typography.bodySmall,
                  color = LocalAzkarColors.current.mutedText,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              IconButton(
                onClick = onOpenAmbientMode,
                modifier = Modifier
                  .size(48.dp)
                  .testTag("mushaf_audio_fullscreen_button"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Fullscreen,
                  contentDescription = "وضع ملء الشاشة الهادئ",
                  tint = LocalAzkarColors.current.gold,
                )
              }
              IconButton(
                onClick = {
                  if (audioUiState.isPlaying) onPauseAudio() else onResumeAudio()
                },
                modifier = Modifier.size(48.dp),
              ) {
                Icon(
                  imageVector = if (audioUiState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                  contentDescription = if (audioUiState.isPlaying) "إيقاف مؤقت" else "استئناف التلاوة",
                  tint = MaterialTheme.colorScheme.primary,
                )
              }
              IconButton(
                onClick = onStopAudio,
                modifier = Modifier.size(48.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Stop,
                  contentDescription = "إيقاف التلاوة",
                  tint = MaterialTheme.colorScheme.error,
                )
              }
            }
          }
        }
      }

      if (selectedSubTab == 0) {
        if (readingPosition != null) {
          item(key = "mushaf_continue_reading") {
            Card(
              onClick = {
                onOpenSurah(readingPosition.surahId, readingPosition.ayahId)
              },
              shape = MaterialTheme.shapes.large,
              colors = CardDefaults.cardColors(
                containerColor = LocalAzkarColors.current.softPrimaryContainer,
              ),
              border = BorderStroke(
                1.dp,
                MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
              ),
              elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .testTag("mushaf_continue_card"),
            ) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Surface(
                  shape = CircleShape,
                  color = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(42.dp),
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    Icon(
                      imageVector = Icons.Rounded.PlayArrow,
                      contentDescription = null,
                      tint = MaterialTheme.colorScheme.onPrimary,
                    )
                  }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = "متابعة القراءة",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                  )
                  Spacer(modifier = Modifier.height(2.dp))
                  val continuePageSuffix = if (readingPosition.pageNumber > 0) {
                    " • صفحة ${toArabicIndicDigits(readingPosition.pageNumber)}"
                  } else {
                    ""
                  }
                  Text(
                    text = "سورة ${readingPosition.surahNameAr} • الآية ${toArabicIndicDigits(readingPosition.ayahId)}$continuePageSuffix",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                }
                Icon(
                  imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                  contentDescription = "متابعة القراءة",
                  tint = MaterialTheme.colorScheme.primary,
                )
              }
            }
          }
        }

        item(key = "mushaf_search") {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedTextField(
              value = searchQuery,
              onValueChange = {
                searchQuery = it
                onSaveSearchQuery(it)
              },
              placeholder = { Text("ابحث عن اسم السورة أو رقمها...") },
              leadingIcon = {
                Icon(Icons.Rounded.Search, contentDescription = null)
              },
              trailingIcon = {
                if (searchQuery.isNotEmpty()) {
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
              },
              singleLine = true,
              keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
              shape = RoundedCornerShape(16.dp),
              colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = LocalAzkarColors.current.cardBorder,
              ),
              modifier = Modifier
                .fillMaxWidth()
                .testTag("mushaf_search_input"),
            )

            FilledTonalButton(
              onClick = { showJumpPageDialog = true },
              shape = RoundedCornerShape(16.dp),
              contentPadding = PaddingValues(horizontal = 16.dp),
              modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("mushaf_jump_page_button"),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = "اذهب إلى صفحة (١ - ٦٠٤)",
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }

            FullQuranDownloadCard(
              reciterName = audioUiState.selectedReciter()?.reciterName.orEmpty(),
              downloadedCountForReciter = downloadedSurahIdsForReciter.size,
              queueState = downloadQueueState,
              onStartClick = onStartFullQuranDownload,
              onPauseClick = onPauseFullQuranDownload,
              onResumeClick = onResumeFullQuranDownload,
              onCancelClick = onCancelFullQuranDownload,
              onRetryFailedClick = onRetryFailedFullQuranDownloads,
              onDismissSummaryClick = onDismissFullQuranDownloadSummary,
            )

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              FilterChip(
                selected = !downloadedOnlyFilter,
                onClick = { downloadedOnlyFilter = false },
                label = { Text("الكل (${toArabicIndicDigits(surahs.size)})") },
                colors = FilterChipDefaults.filterChipColors(
                  selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                  selectedLabelColor = MaterialTheme.colorScheme.primary,
                ),
                modifier = Modifier
                  .heightIn(min = 48.dp)
                  .testTag("mushaf_filter_all"),
              )
              FilterChip(
                selected = downloadedOnlyFilter,
                onClick = { downloadedOnlyFilter = true },
                label = { Text("المحمّل فقط (${toArabicIndicDigits(downloadedSurahIdsForReciter.size)})") },
                colors = FilterChipDefaults.filterChipColors(
                  selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                  selectedLabelColor = MaterialTheme.colorScheme.primary,
                ),
                modifier = Modifier
                  .heightIn(min = 48.dp)
                  .testTag("mushaf_filter_downloaded_only"),
              )
            }
          }
        }

        if (surahs.isEmpty()) {
          item(key = "mushaf_loading") {
            Box(
              modifier = Modifier
                .fillMaxWidth()
                .padding(40.dp),
              contentAlignment = Alignment.Center,
            ) {
              CircularProgressIndicator()
            }
          }
        } else if (filteredSurahs.isEmpty()) {
          item(key = "mushaf_empty_search") {
            Card(
              shape = MaterialTheme.shapes.large,
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
              border = BorderStroke(1.dp, LocalAzkarColors.current.cardBorder),
              elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            ) {
              Column(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
              ) {
                Text(
                  text = "لا توجد سورة مطابقة لبحثك",
                  style = MaterialTheme.typography.titleSmall,
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                  text = "جرّب البحث باسم السورة أو برقمها من ١ إلى ١١٤.",
                  style = MaterialTheme.typography.bodySmall,
                  color = LocalAzkarColors.current.mutedText,
                )
              }
            }
          }
        } else {
          items(
            items = filteredSurahs,
            key = { "surah_${it.id}" },
          ) { surah ->
            val progressKey = QuranAudioPlayerController.downloadProgressKey(currentReciterKey, surah.id)
            SurahRowCard(
              surah = surah,
              isDownloaded = surah.id in downloadedSurahIdsForReciter,
              downloadProgress = downloadProgressMap[progressKey],
              onClick = { onOpenSurahFromList(surah.id) },
              onDownloadClick = { onDownloadSingleSurah(surah.id, surah.nameAr) },
              onCancelDownloadClick = { onCancelSingleSurah(currentReciterKey, surah.id) },
              onDeleteDownloadedClick = { pendingDeleteSurah = surah.id to surah.nameAr },
              modifier = Modifier.padding(horizontal = 16.dp),
            )
          }
        }
      } else if (selectedSubTab == 1) {
        if (bookmarks.isEmpty()) {
          item(key = "mushaf_no_bookmarks") {
            Card(
              shape = MaterialTheme.shapes.large,
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
              border = BorderStroke(1.dp, LocalAzkarColors.current.cardBorder),
              elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            ) {
              Column(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
              ) {
                Icon(
                  imageVector = Icons.Rounded.Bookmark,
                  contentDescription = null,
                  tint = LocalAzkarColors.current.mutedText,
                  modifier = Modifier.size(36.dp),
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                  text = "لا توجد علامات محفوظة بعد",
                  style = MaterialTheme.typography.titleSmall,
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                  text = "اضغط على أي آية أثناء القراءة ثم اختر «إضافة علامة» لحفظ الموضع هنا.",
                  style = MaterialTheme.typography.bodySmall,
                  color = LocalAzkarColors.current.mutedText,
                )
              }
            }
          }
        } else {
          items(
            items = bookmarks,
            key = { "bookmark_${it.surahId}_${it.ayahId}" },
          ) { bookmark ->
            Card(
              onClick = { onOpenSurah(bookmark.surahId, bookmark.ayahId) },
              shape = MaterialTheme.shapes.large,
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
              border = BorderStroke(1.dp, LocalAzkarColors.current.cardBorder),
              elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .testTag("bookmark_item_${bookmark.surahId}_${bookmark.ayahId}"),
            ) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = "سورة ${bookmark.surahNameAr} • الآية ${toArabicIndicDigits(bookmark.ayahId)}",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                  )
                  Spacer(modifier = Modifier.height(4.dp))
                  Text(
                    text = bookmark.versePreview,
                    fontFamily = AmiriQuranFontFamily,
                    fontSize = 18.sp,
                    lineHeight = 32.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                }
                IconButton(
                  onClick = { onRemoveBookmark(bookmark.surahId, bookmark.ayahId) },
                  modifier = Modifier
                    .size(48.dp)
                    .testTag("delete_bookmark_${bookmark.surahId}_${bookmark.ayahId}"),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "حذف العلامة",
                    tint = MaterialTheme.colorScheme.error,
                  )
                }
              }
            }
          }
        }
      } else {
        if (downloadedAudios.isEmpty()) {
          item(key = "mushaf_no_downloads") {
            Card(
              shape = MaterialTheme.shapes.large,
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
              border = BorderStroke(AzkarDimens.BorderWidth, LocalAzkarColors.current.cardBorder),
              elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .testTag("mushaf_downloads_empty"),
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
                  tint = LocalAzkarColors.current.mutedText,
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
                  color = LocalAzkarColors.current.mutedText,
                )
              }
            }
          }
        } else {
          item(key = "mushaf_downloads_summary") {
            val totalBytes = remember(downloadedAudios) {
              downloadedAudios.sumOf { it.fileSizeBytes }
            }
            Surface(
              shape = RoundedCornerShape(16.dp),
              color = LocalAzkarColors.current.softPrimaryContainer,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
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
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                  )
                  Text(
                    text = "المساحة المستخدمة: ${QuranAudioJsonParser.formatFileSizeAr(totalBytes)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalAzkarColors.current.mutedText,
                  )
                }
                TextButton(
                  onClick = { confirmClearAllDownloads = true },
                  modifier = Modifier
                    .height(48.dp)
                    .testTag("mushaf_clear_all_downloads_button"),
                ) {
                  Text("مسح الكل", color = MaterialTheme.colorScheme.error)
                }
              }
            }
          }

          items(
            items = downloadedAudios,
            key = { "mushaf_dl_${it.id}" },
          ) { item ->
            DownloadedSurahCard(
              item = item,
              isCurrentlyPlaying = audioUiState.isPlaying && audioUiState.activeSurahId == item.surahId,
              onPlay = {
                onPlayDownloadedAudio(item)
                onOpenSurah(item.surahId, null)
              },
              onDelete = { onDeleteDownloadedAudio(item.id) },
              modifier = Modifier.padding(horizontal = 16.dp),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun SurahRowCard(
  surah: SurahSummary,
  isDownloaded: Boolean = false,
  downloadProgress: SurahDownloadProgress? = null,
  onClick: () -> Unit,
  onDownloadClick: () -> Unit = {},
  onCancelDownloadClick: () -> Unit = {},
  onDeleteDownloadedClick: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val isDownloading = downloadProgress?.isActive == true
  Card(
    onClick = onClick,
    shape = MaterialTheme.shapes.large,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, LocalAzkarColors.current.cardBorder),
    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    modifier = modifier
      .fillMaxWidth()
      .testTag("surah_item_${surah.id}"),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = LocalAzkarColors.current.softPrimaryContainer,
        modifier = Modifier.size(44.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Text(
            text = toArabicIndicDigits(surah.id),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
          )
        }
      }

      Spacer(modifier = Modifier.width(12.dp))

      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = surah.nameAr,
          fontFamily = AmiriFontFamily,
          fontSize = 20.sp,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = "${surah.type.labelAr} • ${toArabicIndicDigits(surah.totalVerses)} آية",
          style = MaterialTheme.typography.bodySmall,
          color = LocalAzkarColors.current.mutedText,
        )
      }

      if (surah.startPage > 0) {
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = LocalAzkarColors.current.softPrimaryContainer,
        ) {
          Text(
            text = "ص ${toArabicIndicDigits(surah.startPage)}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
          )
        }
      }

      when {
        isDownloading -> {
          val pct = if (downloadProgress.progressFraction in 0f..1f) {
            (downloadProgress.progressFraction * 100f).toInt()
          } else -1
          IconButton(
            onClick = onCancelDownloadClick,
            modifier = Modifier
              .size(48.dp)
              .testTag("mushaf_surah_cancel_${surah.id}"),
          ) {
            Box(contentAlignment = Alignment.Center) {
              if (pct >= 0) {
                CircularProgressIndicator(
                  progress = { downloadProgress.progressFraction.coerceIn(0f, 1f) },
                  modifier = Modifier.size(28.dp),
                  strokeWidth = 2.5.dp,
                )
                Text(
                  text = "$pct%",
                  fontSize = 8.sp,
                  fontWeight = FontWeight.Bold,
                  color = MaterialTheme.colorScheme.primary,
                )
              } else {
                CircularProgressIndicator(
                  modifier = Modifier.size(22.dp),
                  strokeWidth = 2.5.dp,
                )
              }
            }
          }
        }
        isDownloaded -> {
          IconButton(
            onClick = onDeleteDownloadedClick,
            modifier = Modifier
              .size(48.dp)
              .testTag("mushaf_surah_downloaded_${surah.id}"),
          ) {
            Icon(
              imageVector = Icons.Rounded.DownloadDone,
              contentDescription = "محمّلة — اضغط للحذف",
              tint = MaterialTheme.colorScheme.primary,
            )
          }
        }
        else -> {
          IconButton(
            onClick = onDownloadClick,
            modifier = Modifier
              .size(48.dp)
              .testTag("mushaf_surah_download_${surah.id}"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Download,
              contentDescription = "تنزيل سورة ${surah.nameAr}",
              tint = LocalAzkarColors.current.mutedText,
            )
          }
        }
      }

      Icon(
        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
        contentDescription = "فتح سورة ${surah.nameAr}",
        tint = LocalAzkarColors.current.mutedText,
      )
    }
  }
}

internal fun parseMushafPageInput(raw: String): Int? {
  val trimmed = raw.trim()
  if (trimmed.isEmpty()) return null
  val normalized = buildString(trimmed.length) {
    for (ch in trimmed) {
      when (ch) {
        in '0'..'9' -> append(ch)
        in '٠'..'٩' -> append(('0'.code + (ch - '٠')).toChar())
        in '۰'..'۹' -> append(('0'.code + (ch - '۰')).toChar())
        else -> return null
      }
    }
  }
  val page = normalized.toIntOrNull() ?: return null
  return page.takeIf { it in 1..604 }
}

@Composable
internal fun JumpToPageDialog(
  initialPage: Int?,
  onDismiss: () -> Unit,
  onConfirm: (Int) -> Unit,
) {
  var pageInput by rememberSaveable { mutableStateOf(initialPage?.toString() ?: "") }
  var showError by rememberSaveable { mutableStateOf(false) }

  val submit = {
    val parsed = parseMushafPageInput(pageInput)
    if (parsed != null) {
      onConfirm(parsed)
    } else {
      showError = true
    }
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("الانتقال إلى صفحة") },
    text = {
      Column {
        Text(
          text = "أدخل رقم الصفحة في مصحف المدينة (من ١ إلى ٦٠٤)",
          style = MaterialTheme.typography.bodySmall,
          color = LocalAzkarColors.current.mutedText,
        )
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedTextField(
          value = pageInput,
          onValueChange = {
            pageInput = it
            showError = false
          },
          singleLine = true,
          isError = showError,
          placeholder = { Text("مثال: ٢٩٣") },
          supportingText = if (showError) {
            { Text("يرجى إدخال رقم بين ١ و ٦٠٤") }
          } else {
            null
          },
          keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Number,
            imeAction = ImeAction.Go,
          ),
          keyboardActions = KeyboardActions(onGo = { submit() }),
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("jump_page_input"),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = submit,
        modifier = Modifier.testTag("jump_page_confirm_button"),
      ) {
        Text("انتقال")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("إلغاء")
      }
    },
  )
}
