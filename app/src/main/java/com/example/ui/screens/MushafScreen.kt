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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PersonSearch
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.TrackChanges
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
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
import com.example.ui.components.GoToAyahDialog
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
import com.example.ui.components.SharedSurahRowCard
import com.example.ui.components.SurahRowMode
import com.example.model.DhikrFontChoice
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.AzkarDimens
import com.example.ui.theme.LocalAzkarColors
import com.example.ui.theme.fontFamilyForQuranChoice
import com.example.util.QuranAudioJsonParser
import com.example.util.QuranDisplayTextFormatter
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
  onOpenRecitersScreen: () -> Unit = {},
  onOpenKhatmah: () -> Unit = {},
  onToggleOfflineMode: (Boolean) -> Unit = {},
  onPlaySurahAudio: (surahId: Int, surahNameAr: String) -> Unit = { _, _ -> },
  onTapOfflineNotDownloaded: () -> Unit = {},
  quranFontChoice: DhikrFontChoice = DhikrFontChoice.AMIRI,
  modifier: Modifier = Modifier,
) {
  val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
  var selectedSubTab by rememberSaveable { mutableIntStateOf(initialSelectedSubTab) } // 0 = Surahs, 1 = Bookmarks, 2 = Downloads
  var searchQuery by rememberSaveable { mutableStateOf(initialSearchQuery) }
  var isSearchExpanded by rememberSaveable { mutableStateOf(initialSearchQuery.isNotBlank()) }
  var revelationFilter by rememberSaveable { mutableIntStateOf(0) } // 0=الكل, 1=مكية, 2=مدنية, 3=المحمّل
  var showOverflowMenu by remember { mutableStateOf(false) }
  var downloadedOnlyFilter by rememberSaveable { mutableStateOf(false) }
  var showJumpPageDialog by rememberSaveable { mutableStateOf(false) }
  var showGoToAyahDialog by rememberSaveable { mutableStateOf(false) }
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

  if (showGoToAyahDialog) {
    GoToAyahDialog(
      surahs = surahs,
      initialSurahId = readingPosition?.surahId ?: 1,
      onDismiss = { showGoToAyahDialog = false },
      onConfirm = { surahId, ayahId ->
        showGoToAyahDialog = false
        onOpenSurah(surahId, ayahId)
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
      reciterName = audioUiState.selectedReciter()?.reciterName.orEmpty(),
      onDismiss = { pendingDeleteSurah = null },
      onConfirmDelete = {
        onDeleteSingleSurah(currentReciterKey, surahId)
        pendingDeleteSurah = null
      },
    )
  }

  val filteredSurahs = remember(surahs, searchQuery, downloadedOnlyFilter, revelationFilter, downloadedSurahIdsForReciter) {
    val q = normalizeArabicForSearch(searchQuery)
    surahs.filter { surah ->
      val matchesSearch = q.isEmpty() ||
        normalizeArabicForSearch(surah.nameAr).contains(q) ||
        surah.transliteration.lowercase(Locale.ROOT).contains(q) ||
        surah.id.toString() == q ||
        toArabicIndicDigits(surah.id) == q
      val matchesChip = when (revelationFilter) {
        1 -> surah.type == com.example.model.SurahRevelationType.MECCAN
        2 -> surah.type == com.example.model.SurahRevelationType.MEDINAN
        3 -> surah.id in downloadedSurahIdsForReciter
        else -> true
      }
      val matchesDownload = !downloadedOnlyFilter || surah.id in downloadedSurahIdsForReciter
      matchesSearch && matchesChip && matchesDownload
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

  BoxWithConstraints(
    modifier = modifier.fillMaxSize(),
    contentAlignment = Alignment.TopCenter,
  ) {
    val isWideScreen = maxWidth >= 600.dp
    val effectiveMaxWidth = if (isWideScreen) 1040.dp else 760.dp
    val pairedSurahs = remember(filteredSurahs, isWideScreen) {
      if (isWideScreen) filteredSurahs.chunked(2) else emptyList()
    }

    // Exception: when returning from SurahReader after changing surah via Prev/Next,
    // scroll the surah list to the surah the reader ended on.
    LaunchedEffect(
      pendingScrollToSurahId,
      surahs,
      filteredSurahs,
      selectedSubTab,
      isSearchExpanded,
      hasActiveAudioBar,
      readingPosition,
      downloadQueueState.status,
      isWideScreen,
    ) {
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
        if (existsInAll && (searchQuery.isNotEmpty() || revelationFilter != 0 || downloadedOnlyFilter)) {
          searchQuery = ""
          revelationFilter = 0
          downloadedOnlyFilter = false
          onSaveSearchQuery("")
          return@LaunchedEffect
        }
        onConsumePendingScrollToSurah()
        return@LaunchedEffect
      }
      val prefixItems = 1 +
        (if (!integrityWarning.isNullOrBlank()) 1 else 0) +
        (if (isSearchExpanded) 1 else 0) +
        1 +
        (if (hasActiveAudioBar) 1 else 0) +
        (if (readingPosition != null) 1 else 0) +
        1 +
        (if (downloadQueueState.status != com.example.model.FullDownloadStatus.IDLE) 1 else 0)
      val rowOffset = if (isWideScreen) idxInFiltered / 2 else idxInFiltered
      val targetListIndex = prefixItems + rowOffset
      surahsListState.scrollToItem(targetListIndex, 0)
      onSaveSurahsScroll(targetListIndex, 0)
      onConsumePendingScrollToSurah()
    }

    LazyColumn(
      state = activeListState,
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = effectiveMaxWidth),
      contentPadding = PaddingValues(bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      // 1) Compact Top Bar (~56dp content height): title "القرآن", search icon, overflow menu ⋮
      item(key = "mushaf_header") {
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp)),
        ) {
          ArabesqueHeaderBackground(modifier = Modifier.matchParentSize())
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(
                top = statusBarTop + 6.dp,
                bottom = 8.dp,
                start = 16.dp,
                end = 4.dp,
              ),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "القرآن",
              style = MaterialTheme.typography.titleLarge,
              fontWeight = FontWeight.Bold,
              color = Color.White,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f),
            )
            IconButton(
              onClick = {
                isSearchExpanded = !isSearchExpanded
                if (!isSearchExpanded && searchQuery.isNotEmpty()) {
                  searchQuery = ""
                  onSaveSearchQuery("")
                }
              },
              modifier = Modifier
                .size(48.dp)
                .testTag("mushaf_toggle_search_button"),
            ) {
              Icon(
                imageVector = if (isSearchExpanded) Icons.Rounded.Close else Icons.Rounded.Search,
                contentDescription = if (isSearchExpanded) "إغلاق البحث" else "بحث عن سورة",
                tint = Color.White,
                modifier = Modifier.size(24.dp),
              )
            }
            Box {
              IconButton(
                onClick = { showOverflowMenu = true },
                modifier = Modifier
                  .size(48.dp)
                  .testTag("mushaf_overflow_menu_button"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.MoreVert,
                  contentDescription = "خيارات إضافية",
                  tint = Color.White,
                  modifier = Modifier.size(24.dp),
                )
              }
              DropdownMenu(
                expanded = showOverflowMenu,
                onDismissRequest = { showOverflowMenu = false },
              ) {
                DropdownMenuItem(
                  text = { Text("تنزيل القرآن كاملاً") },
                  leadingIcon = { Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(20.dp)) },
                  onClick = {
                    showOverflowMenu = false
                    onStartFullQuranDownload()
                  },
                )
                DropdownMenuItem(
                  text = { Text("وضع عدم الاتصال") },
                  leadingIcon = {
                    Icon(
                      imageVector = if (audioUiState.offlineModeEnabled) Icons.Rounded.Check else Icons.Rounded.CloudOff,
                      contentDescription = null,
                      modifier = Modifier.size(20.dp),
                    )
                  },
                  onClick = {
                    showOverflowMenu = false
                    onToggleOfflineMode(!audioUiState.offlineModeEnabled)
                  },
                )
                DropdownMenuItem(
                  text = { Text("المحمّل فقط") },
                  leadingIcon = {
                    Icon(
                      imageVector = if (downloadedOnlyFilter || revelationFilter == 3) Icons.Rounded.Check else Icons.Rounded.DownloadDone,
                      contentDescription = null,
                      modifier = Modifier.size(20.dp),
                    )
                  },
                  onClick = {
                    showOverflowMenu = false
                    val next = !(downloadedOnlyFilter || revelationFilter == 3)
                    downloadedOnlyFilter = next
                    revelationFilter = if (next) 3 else 0
                  },
                )
                HorizontalDivider()
                DropdownMenuItem(
                  text = {
                    Text(
                      if (downloadedAudios.isEmpty()) "إدارة التنزيلات"
                      else "إدارة التنزيلات (${toArabicIndicDigits(downloadedAudios.size)})",
                    )
                  },
                  leadingIcon = { Icon(Icons.Rounded.LibraryMusic, contentDescription = null, modifier = Modifier.size(20.dp)) },
                  onClick = {
                    showOverflowMenu = false
                    selectedSubTab = 2
                    onSaveSubTab(2)
                  },
                )
                DropdownMenuItem(
                  text = { Text("إدارة القرّاء") },
                  leadingIcon = { Icon(Icons.Rounded.PersonSearch, contentDescription = null, modifier = Modifier.size(20.dp)) },
                  onClick = {
                    showOverflowMenu = false
                    onOpenRecitersScreen()
                  },
                )
                DropdownMenuItem(
                  text = { Text("اذهب إلى صفحة") },
                  leadingIcon = { Icon(Icons.AutoMirrored.Rounded.MenuBook, contentDescription = null, modifier = Modifier.size(20.dp)) },
                  onClick = {
                    showOverflowMenu = false
                    showJumpPageDialog = true
                  },
                )
              }
            }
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

      // Expandable compact search field (shown when search icon is tapped or query non-empty)
      if (isSearchExpanded && selectedSubTab == 0) {
        item(key = "mushaf_inline_search") {
          OutlinedTextField(
            value = searchQuery,
            onValueChange = {
              searchQuery = it
              onSaveSearchQuery(it)
            },
            placeholder = { Text("ابحث عن اسم السورة أو رقمها...", fontSize = 14.sp) },
            leadingIcon = {
              Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(20.dp))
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
                  Icon(Icons.Rounded.Close, contentDescription = "مسح البحث", modifier = Modifier.size(20.dp))
                }
              }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
              focusedContainerColor = MaterialTheme.colorScheme.surface,
              unfocusedContainerColor = MaterialTheme.colorScheme.surface,
              focusedBorderColor = MaterialTheme.colorScheme.primary,
              unfocusedBorderColor = LocalAzkarColors.current.cardBorder,
            ),
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 16.dp)
              .testTag("mushaf_search_input"),
          )
        }
      }

      // 2) Single horizontal quick actions row (~72dp height, items 64-72dp wide; spread evenly on wide screens)
      item(key = "mushaf_quick_actions_row") {
        val actions = listOf(
          Triple("استماع", Icons.Rounded.Headphones, onOpenListenScreen),
          Triple("ختمتي", Icons.Rounded.TrackChanges, onOpenKhatmah),
          Triple("اذهب إلى", Icons.Rounded.MyLocation) { showGoToAyahDialog = true },
          Triple(
            "العلامات",
            Icons.Rounded.Bookmark,
          ) {
            selectedSubTab = if (selectedSubTab == 1) 0 else 1
            onSaveSubTab(selectedSubTab)
          },
          Triple("القارئ", Icons.Rounded.PersonSearch, onOpenRecitersScreen),
        )
        val extended = LocalAzkarColors.current
        val primary = MaterialTheme.colorScheme.primary
        val gold = extended.gold
        val rowModifier = if (isWideScreen) {
          Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
        } else {
          Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
        }
        Row(
          modifier = rowModifier,
          horizontalArrangement = if (isWideScreen) Arrangement.SpaceEvenly else Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          actions.forEachIndexed { idx, (label, icon, onClick) ->
            val isHighlighted = (idx == 3 && selectedSubTab == 1)
            val tint = when {
              isHighlighted -> gold
              idx == 0 -> primary
              idx == 1 -> gold
              else -> primary
            }
            val itemTag = when (idx) {
              0 -> "mushaf_open_listen_button"
              1 -> "mushaf_quick_khatmah"
              2 -> "mushaf_go_to_ayah_button"
              3 -> "mushaf_tab_bookmarks"
              else -> "mushaf_quick_reciter"
            }
            Surface(
              onClick = onClick,
              shape = RoundedCornerShape(14.dp),
              color = if (isHighlighted) extended.goldContainer else MaterialTheme.colorScheme.surface,
              border = BorderStroke(
                1.dp,
                if (isHighlighted) gold.copy(alpha = 0.6f) else extended.cardBorder,
              ),
              modifier = Modifier
                .widthIn(min = 64.dp, max = 80.dp)
                .heightIn(min = 68.dp)
                .testTag(itemTag),
            ) {
              Column(
                modifier = Modifier
                  .fillMaxSize()
                  .padding(horizontal = 4.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
              ) {
                Surface(
                  shape = CircleShape,
                  color = tint.copy(alpha = 0.14f),
                  modifier = Modifier.size(34.dp),
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    Icon(
                      imageVector = icon,
                      contentDescription = label,
                      tint = tint,
                      modifier = Modifier.size(20.dp),
                    )
                  }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                  text = label,
                  style = MaterialTheme.typography.labelSmall,
                  fontSize = 11.sp,
                  fontWeight = FontWeight.Medium,
                  color = MaterialTheme.colorScheme.onSurface,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
        }
      }

      // Return pill when inside Bookmarks (1) or Downloads (2) sub-tabs
      if (selectedSubTab != 0) {
        item(key = "mushaf_subtab_header") {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            FilterChip(
              selected = false,
              onClick = {
                selectedSubTab = 0
                onSaveSubTab(0)
              },
              label = { Text("السور (${toArabicIndicDigits(surahs.size)})", fontSize = 12.sp) },
              modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("mushaf_tab_surahs"),
            )
            FilterChip(
              selected = selectedSubTab == 1,
              onClick = {
                selectedSubTab = 1
                onSaveSubTab(1)
              },
              label = { Text("العلامات (${toArabicIndicDigits(bookmarks.size)})", fontSize = 12.sp) },
              modifier = Modifier.heightIn(min = 48.dp),
            )
            FilterChip(
              selected = selectedSubTab == 2,
              onClick = {
                selectedSubTab = 2
                onSaveSubTab(2)
              },
              label = { Text("التنزيلات (${toArabicIndicDigits(downloadedAudios.size)})", fontSize = 12.sp) },
              modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("mushaf_tab_downloads"),
            )
          }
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
        // 3) Compact "متابعة القراءة" card (single row, <= 64dp height)
        if (readingPosition != null) {
          item(key = "mushaf_continue_reading") {
            Card(
              onClick = {
                onOpenSurah(readingPosition.surahId, readingPosition.ayahId)
              },
              shape = RoundedCornerShape(16.dp),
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
                .heightIn(min = 54.dp)
                .padding(horizontal = 16.dp)
                .testTag("mushaf_continue_card"),
            ) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Surface(
                  shape = CircleShape,
                  color = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(34.dp),
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    Icon(
                      imageVector = Icons.Rounded.PlayArrow,
                      contentDescription = null,
                      tint = MaterialTheme.colorScheme.onPrimary,
                      modifier = Modifier.size(18.dp),
                    )
                  }
                }
                Spacer(modifier = Modifier.width(10.dp))
                val continuePageSuffix = if (readingPosition.pageNumber > 0) {
                  " • ص ${toArabicIndicDigits(readingPosition.pageNumber)}"
                } else {
                  ""
                }
                Text(
                  text = "متابعة: سورة ${readingPosition.surahNameAr} • آية ${toArabicIndicDigits(readingPosition.ayahId)}$continuePageSuffix",
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.SemiBold,
                  color = MaterialTheme.colorScheme.onSurface,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.weight(1f),
                )
                Icon(
                  imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                  contentDescription = "متابعة القراءة",
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(20.dp),
                )
              }
            }
          }
        }

        // 4) Compact filter chips in a single horizontal scrollable row ("الكل / مكية / مدنية / المحمّل")
        item(key = "mushaf_filter_chips") {
          val chips = listOf(
            0 to "الكل",
            1 to "مكية",
            2 to "مدنية",
            3 to "المحمّل",
          )
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .horizontalScroll(rememberScrollState())
              .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            chips.forEach { (id, label) ->
              val selected = revelationFilter == id
              FilterChip(
                selected = selected,
                onClick = {
                  revelationFilter = id
                  downloadedOnlyFilter = (id == 3)
                },
                label = {
                  Text(
                    text = if (id == 3 && downloadedSurahIdsForReciter.isNotEmpty()) {
                      "$label (${toArabicIndicDigits(downloadedSurahIdsForReciter.size)})"
                    } else {
                      label
                    },
                    fontSize = 12.sp,
                    maxLines = 1,
                  )
                },
                colors = FilterChipDefaults.filterChipColors(
                  selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                  selectedLabelColor = MaterialTheme.colorScheme.primary,
                ),
                modifier = Modifier
                  .heightIn(min = 48.dp)
                  .testTag("mushaf_filter_$id"),
              )
            }
          }
        }

        if (downloadQueueState.status != com.example.model.FullDownloadStatus.IDLE) {
          item(key = "mushaf_full_download_card") {
            FullQuranDownloadCard(
              reciterName = downloadQueueState.reciterName.ifBlank {
                audioUiState.selectedReciter()?.reciterName.orEmpty()
              },
              downloadedCountForReciter = downloadedSurahIdsForReciter.size,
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
        } else if (isWideScreen) {
          // 2-column grid on tablets/wide/landscape screens
          items(
            items = pairedSurahs,
            key = { pair -> "surah_pair_${pair.first().id}" },
          ) { pair ->
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              pair.forEach { surah ->
                val progressKey = QuranAudioPlayerController.downloadProgressKey(currentReciterKey, surah.id)
                val isDownloaded = surah.id in downloadedSurahIdsForReciter
                val isCurrent = audioUiState.activeSurahId == surah.id
                val dimmedForOffline = audioUiState.offlineModeEnabled && !isDownloaded
                SharedSurahRowCard(
                  surah = surah,
                  mode = SurahRowMode.READ,
                  isCurrentPlaying = isCurrent && audioUiState.isPlaying,
                  isCurrentActive = isCurrent,
                  isDownloaded = isDownloaded,
                  downloadProgress = downloadProgressMap[progressKey],
                  dimmedForOffline = false,
                  onRowClick = { onOpenSurahFromList(surah.id) },
                  onPlayClick = {
                    if (dimmedForOffline) onTapOfflineNotDownloaded()
                    else onPlaySurahAudio(surah.id, surah.nameAr)
                  },
                  onDownloadClick = { onDownloadSingleSurah(surah.id, surah.nameAr) },
                  onCancelDownloadClick = { onCancelSingleSurah(currentReciterKey, surah.id) },
                  onDeleteDownloadedClick = { pendingDeleteSurah = surah.id to surah.nameAr },
                  modifier = Modifier.weight(1f),
                )
              }
              if (pair.size == 1) {
                Spacer(modifier = Modifier.weight(1f))
              }
            }
          }
        } else {
          items(
            items = filteredSurahs,
            key = { "surah_${it.id}" },
          ) { surah ->
            val progressKey = QuranAudioPlayerController.downloadProgressKey(currentReciterKey, surah.id)
            val isDownloaded = surah.id in downloadedSurahIdsForReciter
            val isCurrent = audioUiState.activeSurahId == surah.id
            val dimmedForOffline = audioUiState.offlineModeEnabled && !isDownloaded
            SharedSurahRowCard(
              surah = surah,
              mode = SurahRowMode.READ,
              isCurrentPlaying = isCurrent && audioUiState.isPlaying,
              isCurrentActive = isCurrent,
              isDownloaded = isDownloaded,
              downloadProgress = downloadProgressMap[progressKey],
              dimmedForOffline = false,
              onRowClick = { onOpenSurahFromList(surah.id) },
              onPlayClick = {
                if (dimmedForOffline) onTapOfflineNotDownloaded()
                else onPlaySurahAudio(surah.id, surah.nameAr)
              },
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
                    text = QuranDisplayTextFormatter.formatForQuranDisplay(bookmark.versePreview, quranFontChoice),
                    fontFamily = fontFamilyForQuranChoice(quranFontChoice),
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
