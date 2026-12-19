package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import com.example.audio.QuranDownloadLogic
import com.example.model.AudioPlayerUiState
import com.example.model.DownloadedSurahAudio
import com.example.model.QuranReciterMoshaf
import com.example.model.toArabicIndicDigits
import com.example.ui.components.ConfirmDeleteReciterDownloadsDialog
import com.example.ui.components.ConfirmDeleteSingleSurahDialog
import com.example.ui.theme.LocalAzkarColors
import com.example.viewmodel.normalizeArabicForSearch

/**
 * Dedicated "القرّاء" screen allowing users to:
 * - Pick the active playback reciter via a radio circle
 * - See exact download count ("X من ١١٤ سورة • Y م.ب") per reciter
 * - Open any reciter to view ONLY that reciter's downloaded surahs, play them,
 *   delete individual surahs, start a full Quran download, or clear all downloads for that reciter.
 */
@Composable
fun RecitersScreen(
  audioState: AudioPlayerUiState,
  downloadedAudios: List<DownloadedSurahAudio>,
  onSelectReciter: (String) -> Unit,
  onRefreshReciters: () -> Unit,
  onPlayDownloadedAudio: (DownloadedSurahAudio) -> Unit,
  onPauseAudio: () -> Unit,
  onDeleteSingleDownload: (String) -> Unit,
  onDeleteAllForReciter: (String) -> Unit,
  onStartFullQuranDownloadForReciter: (QuranReciterMoshaf) -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var searchQuery by rememberSaveable { mutableStateOf("") }
  var downloadedOnlyFilter by rememberSaveable { mutableStateOf(false) }
  var selectedDetailReciterKey by rememberSaveable { mutableStateOf<String?>(null) }

  val downloadGroupsMap = remember(downloadedAudios) {
    QuranDownloadLogic.groupDownloadsByReciter(downloadedAudios).associateBy { it.reciterKey }
  }

  val activeDetailReciterKey = selectedDetailReciterKey
  if (activeDetailReciterKey != null) {
    val catalogReciter = audioState.reciters.firstOrNull { it.key == activeDetailReciterKey }
    val group = downloadGroupsMap[activeDetailReciterKey]
    val reciterName = catalogReciter?.reciterName ?: group?.reciterName ?: "قارئ غير محدد"
    val riwayahName = catalogReciter?.riwayahName ?: group?.riwayahName.orEmpty()

    ReciterDownloadsDetailView(
      reciterKey = activeDetailReciterKey,
      reciterName = reciterName,
      riwayahName = riwayahName,
      catalogReciter = catalogReciter,
      isActivePlaybackReciter = audioState.selectedReciterKey == activeDetailReciterKey,
      audioState = audioState,
      group = group,
      onSelectAsPlaybackReciter = { onSelectReciter(activeDetailReciterKey) },
      onPlayDownloadedAudio = onPlayDownloadedAudio,
      onPauseAudio = onPauseAudio,
      onDeleteSingleDownload = onDeleteSingleDownload,
      onDeleteAllForReciter = { onDeleteAllForReciter(activeDetailReciterKey) },
      onStartFullDownload = { catalogReciter?.let(onStartFullQuranDownloadForReciter) },
      onBack = { selectedDetailReciterKey = null },
      modifier = modifier,
    )
    return
  }

  BackHandler(onBack = onBack)

  val extended = LocalAzkarColors.current
  val primary = MaterialTheme.colorScheme.primary
  val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
  val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

  // Include catalog reciters + any orphan downloaded reciter keys not present in the catalog
  val mergedEntries = remember(audioState.reciters, downloadGroupsMap) {
    val seen = LinkedHashSet<String>()
    val list = ArrayList<ReciterListEntry>()
    for (reciter in audioState.reciters) {
      seen.add(reciter.key)
      val grp = downloadGroupsMap[reciter.key]
      list.add(
        ReciterListEntry(
          key = reciter.key,
          reciterName = reciter.reciterName,
          riwayahName = reciter.riwayahName,
          badgeLabelAr = reciter.badgeLabelAr,
          uniqueSurahCount = grp?.uniqueSurahCount ?: 0,
          totalBytes = grp?.totalBytes ?: 0L,
        ),
      )
    }
    for ((key, grp) in downloadGroupsMap) {
      if (key !in seen) {
        list.add(
          ReciterListEntry(
            key = key,
            reciterName = grp.reciterName,
            riwayahName = grp.riwayahName,
            badgeLabelAr = "محمّل محليًا",
            uniqueSurahCount = grp.uniqueSurahCount,
            totalBytes = grp.totalBytes,
          ),
        )
      }
    }
    list
  }

  val filteredEntries = remember(mergedEntries, searchQuery, downloadedOnlyFilter) {
    val q = normalizeArabicForSearch(searchQuery)
    mergedEntries.filter { entry ->
      val matchesSearch = q.isEmpty() ||
        normalizeArabicForSearch(entry.reciterName).contains(q) ||
        normalizeArabicForSearch(entry.riwayahName).contains(q)
      val matchesDownload = !downloadedOnlyFilter || entry.uniqueSurahCount > 0
      matchesSearch && matchesDownload
    }
  }

  Column(
    modifier = modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background)
      .padding(top = statusBarTop),
  ) {
    Surface(
      color = MaterialTheme.colorScheme.surface,
      shadowElevation = 2.dp,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(
          onClick = onBack,
          modifier = Modifier
            .size(48.dp)
            .testTag("reciters_back_button"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = "رجوع",
            tint = MaterialTheme.colorScheme.onSurface,
          )
        }
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "القرّاء",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
          )
          val totalDownloadedReciters = downloadGroupsMap.size
          Text(
            text = if (totalDownloadedReciters > 0) {
              "اختر قارئ التشغيل أو افتح قارئًا لعرض سورِه المحمّلة (${toArabicIndicDigits(totalDownloadedReciters)} قارئ لديهم تنزيلات)"
            } else {
              "اختر قارئ التشغيل أو اضغط على قارئ لإدارة تنزيلاته"
            },
            style = MaterialTheme.typography.labelSmall,
            color = extended.mutedText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        if (audioState.isCatalogLoading) {
          Box(
            modifier = Modifier.size(48.dp),
            contentAlignment = Alignment.Center,
          ) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
          }
        } else {
          IconButton(
            onClick = onRefreshReciters,
            modifier = Modifier
              .size(48.dp)
              .testTag("reciters_refresh_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Refresh,
              contentDescription = "تحديث قائمة القراء",
              tint = primary,
            )
          }
        }
      }
    }

    OutlinedTextField(
      value = searchQuery,
      onValueChange = { searchQuery = it },
      placeholder = { Text("ابحث عن قارئ أو رواية...") },
      leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
      trailingIcon = {
        if (searchQuery.isNotBlank()) {
          IconButton(
            onClick = { searchQuery = "" },
            modifier = Modifier.size(48.dp),
          ) {
            Icon(Icons.Rounded.Close, contentDescription = "مسح البحث")
          }
        }
      },
      singleLine = true,
      shape = RoundedCornerShape(14.dp),
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 10.dp)
        .testTag("reciters_search_input"),
    )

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
        label = { Text("الكل (${toArabicIndicDigits(mergedEntries.size)})") },
        modifier = Modifier
          .heightIn(min = 48.dp)
          .testTag("reciters_filter_all"),
      )
      FilterChip(
        selected = downloadedOnlyFilter,
        onClick = { downloadedOnlyFilter = true },
        label = { Text("المحمّل فقط (${toArabicIndicDigits(downloadGroupsMap.size)})") },
        modifier = Modifier
          .heightIn(min = 48.dp)
          .testTag("reciters_filter_downloaded"),
      )
    }

    Spacer(modifier = Modifier.height(6.dp))

    if (filteredEntries.isEmpty()) {
      Box(
        modifier = Modifier
          .weight(1f)
          .fillMaxWidth()
          .padding(24.dp),
        contentAlignment = Alignment.Center,
      ) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.RecordVoiceOver,
            contentDescription = null,
            tint = extended.mutedText,
            modifier = Modifier.size(40.dp),
          )
          Text(
            text = if (downloadedOnlyFilter) {
              "لا توجد تنزيلات لأي قارئ حتى الآن"
            } else {
              "لا يوجد قارئ مطابق للبحث"
            },
            style = MaterialTheme.typography.bodyMedium,
            color = extended.mutedText,
          )
        }
      }
    } else {
      LazyColumn(
        contentPadding = PaddingValues(
          start = 16.dp,
          end = 16.dp,
          top = 4.dp,
          bottom = 16.dp + navBottom,
        ),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.weight(1f),
      ) {
        items(filteredEntries, key = { it.key }) { entry ->
          val isSelected = entry.key == audioState.selectedReciterKey
          val hasDownloads = entry.uniqueSurahCount > 0
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = if (isSelected) {
              primary.copy(alpha = 0.08f)
            } else {
              MaterialTheme.colorScheme.surface
            },
            border = BorderStroke(
              width = if (isSelected) 1.5.dp else 1.dp,
              color = if (isSelected) primary.copy(alpha = 0.5f) else extended.cardBorder.copy(alpha = 0.7f),
            ),
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(14.dp))
              .clickable { selectedDetailReciterKey = entry.key }
              .testTag("reciter_row_${entry.key}"),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              IconButton(
                onClick = { onSelectReciter(entry.key) },
                modifier = Modifier
                  .size(48.dp)
                  .testTag("reciter_radio_${entry.key}"),
              ) {
                Icon(
                  imageVector = if (isSelected) {
                    Icons.Rounded.CheckCircle
                  } else {
                    Icons.Rounded.RadioButtonUnchecked
                  },
                  contentDescription = if (isSelected) {
                    "القارئ المختار للتشغيل: ${entry.reciterName}"
                  } else {
                    "اختيار ${entry.reciterName} للتشغيل"
                  },
                  tint = if (isSelected) primary else extended.mutedText,
                  modifier = Modifier.size(24.dp),
                )
              }

              Column(
                modifier = Modifier
                  .weight(1f)
                  .padding(horizontal = 6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
              ) {
                Text(
                  text = entry.reciterName,
                  style = MaterialTheme.typography.bodyMedium,
                  fontWeight = FontWeight.Bold,
                  color = MaterialTheme.colorScheme.onSurface,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                val subtitle = buildList {
                  if (entry.riwayahName.isNotBlank()) add(entry.riwayahName)
                  if (entry.badgeLabelAr.isNotBlank()) add(entry.badgeLabelAr)
                }.joinToString(" • ")
                if (subtitle.isNotBlank()) {
                  Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = extended.mutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                Text(
                  text = if (hasDownloads) {
                    "${toArabicIndicDigits(entry.uniqueSurahCount)} من ١١٤ سورة • ${QuranDownloadLogic.formatMegabytesAr(entry.totalBytes)}"
                  } else {
                    "غير محمّل"
                  },
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = if (hasDownloads) FontWeight.SemiBold else FontWeight.Normal,
                  color = if (hasDownloads) primary else extended.mutedText,
                  maxLines = 1,
                )
              }
            }
          }
        }
      }
    }
  }
}

private data class ReciterListEntry(
  val key: String,
  val reciterName: String,
  val riwayahName: String,
  val badgeLabelAr: String,
  val uniqueSurahCount: Int,
  val totalBytes: Long,
)

@Composable
private fun ReciterDownloadsDetailView(
  reciterKey: String,
  reciterName: String,
  riwayahName: String,
  catalogReciter: QuranReciterMoshaf?,
  isActivePlaybackReciter: Boolean,
  audioState: AudioPlayerUiState,
  group: QuranDownloadLogic.ReciterDownloadGroup?,
  onSelectAsPlaybackReciter: () -> Unit,
  onPlayDownloadedAudio: (DownloadedSurahAudio) -> Unit,
  onPauseAudio: () -> Unit,
  onDeleteSingleDownload: (String) -> Unit,
  onDeleteAllForReciter: () -> Unit,
  onStartFullDownload: () -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onBack)

  val extended = LocalAzkarColors.current
  val primary = MaterialTheme.colorScheme.primary
  val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
  val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

  var pendingDeleteSingle by remember { mutableStateOf<DownloadedSurahAudio?>(null) }
  var confirmDeleteAllForReciter by remember { mutableStateOf(false) }

  val items = group?.items.orEmpty()
  val uniqueCount = group?.uniqueSurahCount ?: 0
  val totalBytes = group?.totalBytes ?: 0L
  val totalSizeLabel = QuranDownloadLogic.formatMegabytesAr(totalBytes)

  pendingDeleteSingle?.let { item ->
    ConfirmDeleteSingleSurahDialog(
      surahNameAr = item.surahNameAr,
      reciterName = reciterName,
      onDismiss = { pendingDeleteSingle = null },
      onConfirmDelete = {
        onDeleteSingleDownload(item.id)
        pendingDeleteSingle = null
      },
    )
  }

  if (confirmDeleteAllForReciter && items.isNotEmpty()) {
    ConfirmDeleteReciterDownloadsDialog(
      reciterName = reciterName,
      surahCount = uniqueCount,
      totalSizeLabel = totalSizeLabel,
      onDismiss = { confirmDeleteAllForReciter = false },
      onConfirmDelete = {
        onDeleteAllForReciter()
        confirmDeleteAllForReciter = false
      },
    )
  }

  Column(
    modifier = modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background)
      .padding(top = statusBarTop),
  ) {
    Surface(
      color = MaterialTheme.colorScheme.surface,
      shadowElevation = 2.dp,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(
          onClick = onBack,
          modifier = Modifier
            .size(48.dp)
            .testTag("reciter_detail_back_button"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = "رجوع إلى القرّاء",
          )
        }
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = reciterName,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          val meta = buildList {
            if (riwayahName.isNotBlank()) add(riwayahName)
            add(
              if (uniqueCount > 0) {
                "${toArabicIndicDigits(uniqueCount)} من ١١٤ سورة • $totalSizeLabel"
              } else {
                "لا توجد سور محمّلة"
              },
            )
          }.joinToString(" • ")
          Text(
            text = meta,
            style = MaterialTheme.typography.labelSmall,
            color = extended.mutedText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }

    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Button(
          onClick = onSelectAsPlaybackReciter,
          enabled = !isActivePlaybackReciter,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier
            .weight(1f)
            .heightIn(min = 48.dp)
            .testTag("reciter_detail_set_active_button"),
        ) {
          Icon(
            imageVector = if (isActivePlaybackReciter) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(Modifier.width(6.dp))
          Text(
            text = if (isActivePlaybackReciter) "قارئ التشغيل الحالي" else "تعيين للتشغيل",
            maxLines = 1,
          )
        }

        if (catalogReciter != null) {
          OutlinedButton(
            onClick = onStartFullDownload,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
              .weight(1f)
              .heightIn(min = 48.dp)
              .testTag("reciter_detail_full_download_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.DownloadForOffline,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text("تنزيل الكل", maxLines = 1)
          }
        }
      }

      if (items.isNotEmpty()) {
        OutlinedButton(
          onClick = { confirmDeleteAllForReciter = true },
          shape = RoundedCornerShape(12.dp),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag("reciter_detail_delete_all_button"),
        ) {
          Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text("حذف كل ما لهذا القارئ ($totalSizeLabel)")
        }
      }
    }

    if (items.isEmpty()) {
      Box(
        modifier = Modifier
          .weight(1f)
          .fillMaxWidth()
          .padding(24.dp),
        contentAlignment = Alignment.Center,
      ) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.DownloadForOffline,
            contentDescription = null,
            tint = extended.mutedText,
            modifier = Modifier.size(40.dp),
          )
          Text(
            text = "لا توجد سور محمّلة لهذا القارئ حتى الآن",
            style = MaterialTheme.typography.bodyMedium,
            color = extended.mutedText,
          )
        }
      }
    } else {
      LazyColumn(
        contentPadding = PaddingValues(
          start = 16.dp,
          end = 16.dp,
          top = 4.dp,
          bottom = 16.dp + navBottom,
        ),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.weight(1f),
      ) {
        items(items, key = { it.id }) { item ->
          val isThisPlaying = audioState.activeSurahId == item.surahId &&
            audioState.activeReciterName == item.reciterName &&
            audioState.isPlaying
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, extended.cardBorder.copy(alpha = 0.7f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Box(
                modifier = Modifier
                  .size(36.dp)
                  .clip(CircleShape)
                  .background(primary.copy(alpha = 0.1f)),
                contentAlignment = Alignment.Center,
              ) {
                Text(
                  text = toArabicIndicDigits(item.surahId),
                  style = MaterialTheme.typography.labelMedium,
                  fontWeight = FontWeight.Bold,
                  color = primary,
                )
              }
              Spacer(Modifier.width(12.dp))
              Column(modifier = Modifier.weight(1f)) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  if (isThisPlaying) {
                    Icon(
                      imageVector = Icons.Rounded.GraphicEq,
                      contentDescription = null,
                      tint = primary,
                      modifier = Modifier.size(16.dp),
                    )
                  }
                  Text(
                    text = "سورة ${item.surahNameAr}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                val bitrateLabel = if (item.bitrateKbps > 0) "${item.bitrateKbps} kbps" else item.qualityTier.labelAr
                Text(
                  text = "${QuranDownloadLogic.formatMegabytesAr(item.fileSizeBytes)} • $bitrateLabel",
                  style = MaterialTheme.typography.labelSmall,
                  color = extended.mutedText,
                )
              }
              IconButton(
                onClick = {
                  if (isThisPlaying) onPauseAudio() else onPlayDownloadedAudio(item)
                },
                modifier = Modifier
                  .size(48.dp)
                  .testTag("reciter_detail_play_${reciterKey}_${item.surahId}"),
              ) {
                Icon(
                  imageVector = if (isThisPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                  contentDescription = if (isThisPlaying) "إيقاف مؤقت" else "تشغيل سورة ${item.surahNameAr}",
                  tint = primary,
                )
              }
              IconButton(
                onClick = { pendingDeleteSingle = item },
                modifier = Modifier
                  .size(48.dp)
                  .testTag("reciter_detail_delete_${reciterKey}_${item.surahId}"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.DeleteOutline,
                  contentDescription = "حذف سورة ${item.surahNameAr}",
                  tint = MaterialTheme.colorScheme.error,
                )
              }
            }
          }
        }
      }
    }
  }
}
