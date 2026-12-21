package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.SurahDownloadProgress
import com.example.model.SurahSummary
import com.example.model.toArabicIndicDigits
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.AzkarDimens
import com.example.ui.theme.LocalAzkarColors

enum class SurahRowMode {
  READ,
  LISTEN,
}

/**
 * Shared single-line Surah card used by both Reading (Mushaf) and Listening lists:
 * [Number Badge] [Name + "مكية/مدنية • N آية"] [One Play button] [One Download status button].
 */
@Composable
fun SharedSurahRowCard(
  surah: SurahSummary,
  mode: SurahRowMode,
  isCurrentPlaying: Boolean,
  isCurrentActive: Boolean,
  isDownloaded: Boolean,
  downloadProgress: SurahDownloadProgress?,
  dimmedForOffline: Boolean,
  onRowClick: () -> Unit,
  onPlayClick: () -> Unit,
  onDownloadClick: () -> Unit,
  onCancelDownloadClick: () -> Unit,
  onDeleteDownloadedClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val extended = LocalAzkarColors.current
  val primary = MaterialTheme.colorScheme.primary
  val gold = extended.gold
  val isDownloading = downloadProgress?.isActive == true
  val testPrefix = if (mode == SurahRowMode.LISTEN) "listen" else "mushaf"

  Card(
    onClick = onRowClick,
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(
      containerColor = if (isCurrentActive) extended.softPrimaryContainer else MaterialTheme.colorScheme.surface,
    ),
    border = BorderStroke(
      width = if (isCurrentActive) 1.5.dp else AzkarDimens.BorderWidth,
      color = if (isCurrentActive) gold.copy(alpha = 0.7f) else extended.cardBorder,
    ),
    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    modifier = modifier
      .fillMaxWidth()
      .heightIn(min = 60.dp)
      .alpha(if (dimmedForOffline) 0.55f else 1f)
      .testTag("${testPrefix}_surah_${surah.id}"),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(start = 10.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      // Compact 36dp number badge
      Surface(
        shape = CircleShape,
        color = if (isCurrentActive) gold.copy(alpha = 0.22f) else extended.softPrimaryContainer,
        modifier = Modifier.size(36.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Text(
            text = toArabicIndicDigits(surah.id),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = if (isCurrentActive) gold else primary,
          )
        }
      }

      Spacer(modifier = Modifier.width(10.dp))

      // Name + compact metadata (type • verses • page)
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "سورة ${surah.nameAr}",
          fontFamily = AmiriFontFamily,
          fontSize = 17.sp,
          lineHeight = 22.sp,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        val pagePart = if (surah.startPage > 0) " • ص ${toArabicIndicDigits(surah.startPage)}" else ""
        Text(
          text = "${surah.type.labelAr} • ${toArabicIndicDigits(surah.totalVerses)} آية$pagePart",
          style = MaterialTheme.typography.labelSmall,
          color = extended.mutedText,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      // Single Play button (22dp icon inside 48dp accessible touch target)
      IconButton(
        onClick = onPlayClick,
        modifier = Modifier
          .size(48.dp)
          .testTag("${testPrefix}_surah_play_${surah.id}"),
      ) {
        Icon(
          imageVector = if (isCurrentPlaying) Icons.Rounded.GraphicEq else Icons.Rounded.PlayArrow,
          contentDescription = if (isCurrentPlaying) "يعمل الآن" else "تشغيل سورة ${surah.nameAr}",
          tint = if (isCurrentActive) gold else primary,
          modifier = Modifier.size(22.dp),
        )
      }

      // Single Download status button (scoped strictly to the active reciter)
      when {
        isDownloading -> {
          val pct = if (downloadProgress.progressFraction in 0f..1f) {
            (downloadProgress.progressFraction * 100f).toInt()
          } else {
            -1
          }
          IconButton(
            onClick = onCancelDownloadClick,
            modifier = Modifier
              .size(48.dp)
              .testTag("${testPrefix}_surah_cancel_${surah.id}"),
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
                  color = primary,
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
              .testTag("${testPrefix}_surah_downloaded_${surah.id}"),
          ) {
            Icon(
              imageVector = Icons.Rounded.DownloadDone,
              contentDescription = "محمّلة لهذا القارئ — اضغط للحذف",
              tint = primary,
              modifier = Modifier.size(22.dp),
            )
          }
        }
        else -> {
          IconButton(
            onClick = onDownloadClick,
            modifier = Modifier
              .size(48.dp)
              .testTag("${testPrefix}_surah_download_${surah.id}"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Download,
              contentDescription = "تنزيل سورة ${surah.nameAr}",
              tint = extended.mutedText,
              modifier = Modifier.size(22.dp),
            )
          }
        }
      }
    }
  }
}

/**
 * Organized single-row bar bundling Reciter selector chip + status badge + consolidated Options menu
 * (Full Quran Download, Offline Mode, Downloaded-only Filter, Auto-Advance, Change Reciter).
 */
@Composable
fun SharedSurahListControlsBar(
  reciterName: String,
  downloadedCountForReciter: Int,
  offlineModeEnabled: Boolean,
  downloadedOnlyFilter: Boolean,
  autoAdvanceEnabled: Boolean?,
  showFullDownloadAction: Boolean,
  testTagPrefix: String,
  onOpenReciters: () -> Unit,
  onToggleOfflineMode: (Boolean) -> Unit,
  onToggleDownloadedOnlyFilter: (Boolean) -> Unit,
  onStartFullQuranDownload: () -> Unit,
  onToggleAutoAdvance: ((Boolean) -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val extended = LocalAzkarColors.current
  val primary = MaterialTheme.colorScheme.primary
  val gold = extended.gold
  var menuExpanded by remember { mutableStateOf(false) }

  Surface(
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(AzkarDimens.BorderWidth, extended.cardBorder),
    modifier = modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      // Active Reciter chip (opens Reciters screen)
      Surface(
        onClick = onOpenReciters,
        shape = RoundedCornerShape(12.dp),
        color = extended.softPrimaryContainer,
        modifier = Modifier
          .weight(1f)
          .heightIn(min = 48.dp)
          .testTag("${testTagPrefix}_reciter_chip"),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.Person,
            contentDescription = null,
            tint = primary,
            modifier = Modifier.size(18.dp),
          )
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = reciterName.ifBlank { "اختر القارئ" },
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onSurface,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = buildString {
                append("محمّل ${toArabicIndicDigits(downloadedCountForReciter)}/١١٤")
                if (offlineModeEnabled) append(" • بدون إنترنت")
                if (downloadedOnlyFilter) append(" • فلتر المحمّل")
              },
              style = MaterialTheme.typography.labelSmall,
              color = if (offlineModeEnabled) gold else extended.mutedText,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }

      if (offlineModeEnabled) {
        Icon(
          imageVector = Icons.Rounded.WifiOff,
          contentDescription = "وضع عدم الاتصال مفعّل",
          tint = gold,
          modifier = Modifier
            .padding(horizontal = 4.dp)
            .size(18.dp),
        )
      }

      Box {
        IconButton(
          onClick = { menuExpanded = true },
          modifier = Modifier
            .size(48.dp)
            .testTag("${testTagPrefix}_options_menu_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.MoreVert,
            contentDescription = "خيارات القائمة والتنزيل",
            tint = MaterialTheme.colorScheme.onSurface,
          )
        }

        DropdownMenu(
          expanded = menuExpanded,
          onDismissRequest = { menuExpanded = false },
        ) {
          DropdownMenuItem(
            text = { Text("القرّاء وتغيير القارئ") },
            leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null) },
            onClick = {
              menuExpanded = false
              onOpenReciters()
            },
            modifier = Modifier.testTag("${testTagPrefix}_menu_reciters"),
          )

          if (showFullDownloadAction) {
            DropdownMenuItem(
              text = { Text("تنزيل القرآن كاملًا") },
              leadingIcon = { Icon(Icons.Rounded.Download, contentDescription = null) },
              onClick = {
                menuExpanded = false
                onStartFullQuranDownload()
              },
              modifier = Modifier.testTag("${testTagPrefix}_menu_full_download"),
            )
          }

          HorizontalDivider()

          DropdownMenuItem(
            text = {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Text("وضع عدم الاتصال", modifier = Modifier.weight(1f))
                Switch(
                  checked = offlineModeEnabled,
                  onCheckedChange = null,
                )
              }
            },
            onClick = { onToggleOfflineMode(!offlineModeEnabled) },
            modifier = Modifier.testTag("${testTagPrefix}_menu_offline_mode"),
          )

          DropdownMenuItem(
            text = {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Text("عرض المحمّل فقط", modifier = Modifier.weight(1f))
                Switch(
                  checked = downloadedOnlyFilter,
                  onCheckedChange = null,
                )
              }
            },
            onClick = { onToggleDownloadedOnlyFilter(!downloadedOnlyFilter) },
            modifier = Modifier.testTag("${testTagPrefix}_menu_downloaded_filter"),
          )

          if (autoAdvanceEnabled != null && onToggleAutoAdvance != null) {
            DropdownMenuItem(
              text = {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Text("التشغيل التلقائي للتالية", modifier = Modifier.weight(1f))
                  Switch(
                    checked = autoAdvanceEnabled,
                    onCheckedChange = null,
                  )
                }
              },
              onClick = { onToggleAutoAdvance(!autoAdvanceEnabled) },
              modifier = Modifier.testTag("${testTagPrefix}_menu_auto_advance"),
            )
          }
        }
      }
    }
  }
}
