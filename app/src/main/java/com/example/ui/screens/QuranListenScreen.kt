package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PersonSearch
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.ui.draw.alpha
import com.example.audio.QuranAudioPlayerController
import com.example.audio.QuranDownloadLogic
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
import com.example.ui.components.SleepTimerBottomSheet
import com.example.ui.components.SleepTimerStatusBar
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
  modifier: Modifier = Modifier,
) {
  var searchQuery by rememberSaveable { mutableStateOf(initialSearchQuery) }
  var downloadedOnlyFilter by rememberSaveable { mutableStateOf(false) }
  var showReciterPicker by rememberSaveable { mutableStateOf(false) }
  var showSleepTimerSheet by rememberSaveable { mutableStateOf(false) }
  var showSpeedRow by rememberSaveable { mutableStateOf(false) }
  var pendingDeleteSurah by remember { mutableStateOf<Pair<Int, String>?>(null) }

  val listState = rememberLazyListState(
    initialFirstVisibleItemIndex = initialScroll.firstVisibleItemIndex,
    initialFirstVisibleItemScrollOffset = initialScroll.firstVisibleItemScrollOffset,
  )

  BackHandler(
    enabled = !showReciterPicker && !showSleepTimerSheet,
    onBack = onBack,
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
      onDismiss = { pendingDeleteSurah = null },
      onConfirmDelete = {
        onDeleteSingleSurah(currentReciterKey, surahId)
        pendingDeleteSurah = null
      },
    )
  }

  val filteredSurahs = remember(surahs, searchQuery, downloadedOnlyFilter, downloadedSurahIds) {
    val q = normalizeArabicForSearch(searchQuery)
    surahs.filter { s ->
      val matchesSearch = q.isEmpty() ||
        normalizeArabicForSearch(s.nameAr).contains(q) ||
        s.transliteration.lowercase(Locale.ROOT).contains(q) ||
        s.id.toString() == q ||
        toArabicIndicDigits(s.id) == q
      val matchesDownload = !downloadedOnlyFilter || s.id in downloadedSurahIds
      matchesSearch && matchesDownload
    }
  }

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
              .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp)),
          ) {
            ArabesqueHeaderBackground(modifier = Modifier.matchParentSize())
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .padding(
                  top = statusBarTop + 12.dp,
                  bottom = 18.dp,
                  start = 12.dp,
                  end = 16.dp,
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
                  )
                }
                Spacer(modifier = Modifier.width(4.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = "استماع للقرآن",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                  )
                  val reciterName = audioState.selectedReciter()?.reciterName
                    ?: if (audioState.isCatalogLoading) "جاري تحميل القراء..." else "اختر القارئ"
                  Text(
                    text = reciterName,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.88f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                IconButton(
                  onClick = { showReciterPicker = true },
                  modifier = Modifier
                    .size(48.dp)
                    .testTag("listen_pick_reciter_top"),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.PersonSearch,
                    contentDescription = "تغيير القارئ",
                    tint = Color.White,
                  )
                }
              }
            }
          }
        }

        // Full Quran download card (prominent at top of QuranListenScreen)
        item(key = "listen_full_download_card") {
          FullQuranDownloadCard(
            reciterName = audioState.selectedReciter()?.reciterName.orEmpty(),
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

        // Offline mode toggle in QuranListenScreen header area
        item(key = "listen_offline_mode_row") {
          Surface(
            shape = RoundedCornerShape(16.dp),
            color = if (audioState.offlineModeEnabled) {
              gold.copy(alpha = 0.14f)
            } else {
              MaterialTheme.colorScheme.surface
            },
            border = BorderStroke(
              AzkarDimens.BorderWidth,
              if (audioState.offlineModeEnabled) gold.copy(alpha = 0.55f) else extended.cardBorder,
            ),
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 16.dp),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "وضع عدم الاتصال",
                  style = MaterialTheme.typography.bodyMedium,
                  fontWeight = FontWeight.SemiBold,
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                  text = if (audioState.offlineModeEnabled) {
                    "مفعّل • لا يتم إجراء أي اتصال صوتي بالإنترنت"
                  } else {
                    "تشغيل السور المحمّلة فقط بدون إنترنت"
                  },
                  style = MaterialTheme.typography.bodySmall,
                  color = extended.mutedText,
                )
              }
              Switch(
                checked = audioState.offlineModeEnabled,
                onCheckedChange = onToggleOfflineMode,
                modifier = Modifier.testTag("listen_offline_mode_switch"),
              )
            }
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

        // Inline auto-advance toggle row
        item(key = "listen_auto_advance_row") {
          Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(AzkarDimens.BorderWidth, extended.cardBorder),
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 16.dp),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "التشغيل التلقائي للسورة التالية",
                  style = MaterialTheme.typography.bodyMedium,
                  fontWeight = FontWeight.SemiBold,
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                  text = "يتوقف بعد سورة الناس ما لم يُفعّل «تكرار الكل»",
                  style = MaterialTheme.typography.bodySmall,
                  color = extended.mutedText,
                )
              }
              Switch(
                checked = audioState.autoAdvanceEnabled,
                onCheckedChange = onToggleAutoAdvance,
                modifier = Modifier.testTag("listen_auto_advance_switch"),
              )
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

        item(key = "listen_downloaded_filter") {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            FilterChip(
              selected = !downloadedOnlyFilter,
              onClick = { downloadedOnlyFilter = false },
              label = { Text("الكل (${toArabicIndicDigits(surahs.size)})") },
              colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = primary.copy(alpha = 0.16f),
                selectedLabelColor = primary,
              ),
              modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("listen_filter_all"),
            )
            FilterChip(
              selected = downloadedOnlyFilter,
              onClick = { downloadedOnlyFilter = true },
              label = { Text("المحمّل فقط (${toArabicIndicDigits(downloadedSurahIds.size)})") },
              colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = primary.copy(alpha = 0.16f),
                selectedLabelColor = primary,
              ),
              modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("listen_filter_downloaded_only"),
            )
          }
        }

        // 114 Surahs list
        items(filteredSurahs, key = { "listen_s_${it.id}" }) { surah ->
          val isCurrent = audioState.activeSurahId == surah.id
          val isDownloaded = surah.id in downloadedSurahIds
          val progressKey = QuranAudioPlayerController.downloadProgressKey(currentReciterKey, surah.id)
          val progress = downloadProgressMap[progressKey]
          val isDownloading = progress?.isActive == true
          val dimmedForOffline = audioState.offlineModeEnabled && !isDownloaded

          Card(
            onClick = {
              if (dimmedForOffline) {
                onTapOfflineNotDownloaded()
              } else {
                onPlaySurah(surah.id, surah.nameAr)
              }
            },
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(
              containerColor = if (isCurrent) extended.softPrimaryContainer else MaterialTheme.colorScheme.surface,
            ),
            border = BorderStroke(
              width = if (isCurrent) 1.5.dp else AzkarDimens.BorderWidth,
              color = if (isCurrent) gold.copy(alpha = 0.7f) else extended.cardBorder,
            ),
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 16.dp)
              .heightIn(min = 60.dp)
              .alpha(if (dimmedForOffline) 0.55f else 1f)
              .testTag("listen_surah_${surah.id}"),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Surface(
                shape = CircleShape,
                color = if (isCurrent) gold.copy(alpha = 0.22f) else extended.softPrimaryContainer,
                modifier = Modifier.size(40.dp),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Text(
                    text = toArabicIndicDigits(surah.id),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (isCurrent) gold else primary,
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
                )
                Text(
                  text = "${toArabicIndicDigits(surah.totalVerses)} آية",
                  style = MaterialTheme.typography.bodySmall,
                  color = extended.mutedText,
                )
              }

              when {
                isDownloading -> {
                  val pct = if (progress.progressFraction in 0f..1f) {
                    (progress.progressFraction * 100f).toInt()
                  } else {
                    -1
                  }
                  IconButton(
                    onClick = { onCancelSingleSurah(currentReciterKey, surah.id) },
                    modifier = Modifier
                      .size(48.dp)
                      .testTag("listen_surah_cancel_${surah.id}"),
                  ) {
                    Box(contentAlignment = Alignment.Center) {
                      if (pct >= 0) {
                        CircularProgressIndicator(
                          progress = { progress.progressFraction.coerceIn(0f, 1f) },
                          modifier = Modifier.size(30.dp),
                          strokeWidth = 2.5.dp,
                        )
                        Text(
                          text = "$pct%",
                          fontSize = 8.sp,
                          fontWeight = FontWeight.Bold,
                          color = primary,
                        )
                      } else {
                        CircularProgressIndicator(
                          modifier = Modifier.size(24.dp),
                          strokeWidth = 2.5.dp,
                        )
                      }
                    }
                  }
                }
                isDownloaded -> {
                  IconButton(
                    onClick = { pendingDeleteSurah = surah.id to surah.nameAr },
                    modifier = Modifier
                      .size(48.dp)
                      .testTag("listen_surah_downloaded_${surah.id}"),
                  ) {
                    Icon(
                      imageVector = Icons.Rounded.DownloadDone,
                      contentDescription = "محمّلة — اضغط للحذف",
                      tint = primary,
                    )
                  }
                }
                else -> {
                  IconButton(
                    onClick = { onDownloadSingleSurah(surah.id, surah.nameAr) },
                    modifier = Modifier
                      .size(48.dp)
                      .testTag("listen_surah_download_${surah.id}"),
                  ) {
                    Icon(
                      imageVector = Icons.Rounded.Download,
                      contentDescription = "تنزيل سورة ${surah.nameAr}",
                      tint = extended.mutedText,
                    )
                  }
                }
              }

              Icon(
                imageVector = when {
                  isCurrent && audioState.isPlaying -> Icons.Rounded.GraphicEq
                  else -> Icons.Rounded.PlayArrow
                },
                contentDescription = if (isCurrent && audioState.isPlaying) "يعمل الآن" else "تشغيل",
                tint = if (isCurrent) gold else extended.mutedText,
                modifier = Modifier.size(22.dp),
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
              when {
                audioState.activeSurahId == null -> {
                  val first = surahs.firstOrNull()
                  if (first != null) onPlaySurah(first.id, first.nameAr)
                }
                audioState.isPlaying -> onPause()
                else -> onResume()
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
