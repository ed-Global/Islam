package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.AdhanMuezzin
import com.example.model.AdhanMuezzinCatalog
import com.example.model.AdhanPlaybackMode
import com.example.model.NotificationSettings
import com.example.model.NotificationSoundOption
import com.example.model.PrayerId
import com.example.notifications.AdhanAudioManager
import com.example.notifications.AdhanPreviewLogic
import com.example.notifications.AdhanPreviewState
import com.example.notifications.MuezzinFilter
import com.example.ui.theme.LocalAzkarColors

@Composable
fun AdhanSoundSettingsCard(
  notificationSettings: NotificationSettings,
  downloadedMuezzinIds: Set<String>,
  downloadingMuezzinId: String?,
  adhanDownloadMessage: Pair<String, Boolean>?,
  isBackgroundAdhanPlaying: Boolean,
  previewState: AdhanPreviewState,
  onSelectAdhanPlaybackMode: (AdhanPlaybackMode) -> Unit,
  onSelectAdhanSound: (NotificationSoundOption) -> Unit,
  onSelectAdhanMuezzin: (String) -> Unit,
  onPreviewBundledSound: (NotificationSoundOption) -> Unit,
  onPreviewMuezzin: (AdhanMuezzin) -> Unit,
  onTestFullAdhan: () -> Boolean,
  onStopFullAdhan: () -> Unit,
  onStopPreview: () -> Unit,
  onClearPreviewError: () -> Unit,
  onDownloadMuezzin: (AdhanMuezzin) -> Unit,
  onDeleteMuezzin: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val azkarColors = LocalAzkarColors.current
  val activeMuezzin = remember(notificationSettings.selectedMuezzinId) {
    AdhanMuezzinCatalog.fromId(notificationSettings.selectedMuezzinId)
  }
  val isSelectedMuezzinDownloaded = activeMuezzin.id in downloadedMuezzinIds
  val isFullMode = notificationSettings.adhanPlaybackMode == AdhanPlaybackMode.FULL_ADHAN_AUDIO
  val anyPlayingOrLoading = previewState.isActive || isBackgroundAdhanPlaying
  val obligatoryPrayers = remember {
    listOf(PrayerId.FAJR, PrayerId.DHUHR, PrayerId.ASR, PrayerId.MAGHRIB, PrayerId.ISHA)
  }
  val enabledAdhanCount = obligatoryPrayers.count { notificationSettings.isAdhanEnabledFor(it) }
  var selectedFilterName by rememberSaveable { mutableStateOf(MuezzinFilter.ALL.name) }
  val selectedFilter = remember(selectedFilterName) {
    MuezzinFilter.entries.firstOrNull { it.name == selectedFilterName } ?: MuezzinFilter.ALL
  }
  val filteredMuezzins = remember(selectedFilter, downloadedMuezzinIds) {
    AdhanPreviewLogic.filterMuezzins(
      muezzins = AdhanMuezzinCatalog.muezzins,
      filter = selectedFilter,
      downloadedIds = downloadedMuezzinIds,
    )
  }

  Card(
    shape = RoundedCornerShape(22.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, azkarColors.cardBorder),
    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    modifier = modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(16.dp)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = azkarColors.softPrimaryContainer,
          modifier = Modifier.size(40.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(22.dp),
            )
          }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "صوت الأذان والتنبيهات",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = "استمع إلى الصوت وجرّبه قبل اعتماده",
            style = MaterialTheme.typography.bodySmall,
            color = azkarColors.mutedText,
          )
        }
      }

      Spacer(modifier = Modifier.height(12.dp))

      // Active configuration summary banner (WeMuslim-style quick status header)
      Surface(
        shape = RoundedCornerShape(18.dp),
        color = azkarColors.softPrimaryContainer.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
          Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(44.dp),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = if (anyPlayingOrLoading) {
                  Icons.Rounded.GraphicEq
                } else if (isFullMode) {
                  Icons.Rounded.RecordVoiceOver
                } else {
                  Icons.Rounded.NotificationsActive
                },
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(22.dp),
              )
            }
          }
          Spacer(modifier = Modifier.width(12.dp))
          Column(modifier = Modifier.weight(1f)) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
              ) {
                Text(
                  text = if (isFullMode) "الأذان الكامل" else "إشعار قصير",
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = FontWeight.Bold,
                  color = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
              }
              if (isFullMode) {
                Text(
                  text = if (isSelectedMuezzinDownloaded) "جاهز بدون إنترنت" else "مختصر احتياطي",
                  style = MaterialTheme.typography.labelSmall,
                  color = if (isSelectedMuezzinDownloaded) {
                    MaterialTheme.colorScheme.primary
                  } else {
                    azkarColors.mutedText
                  },
                )
              } else {
                Text(
                  text = AdhanPreviewLogic.bundledDurationHint(notificationSettings.adhanSound),
                  style = MaterialTheme.typography.labelSmall,
                  color = azkarColors.mutedText,
                )
              }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text = if (isFullMode) activeMuezzin.nameAr else notificationSettings.adhanSound.labelAr,
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onSurface,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = if (isFullMode) {
                activeMuezzin.locationAr
              } else {
                "مفعّل لـ $enabledAdhanCount من 5 صلوات"
              },
              style = MaterialTheme.typography.bodySmall,
              color = azkarColors.mutedText,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          Spacer(modifier = Modifier.width(6.dp))
          Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
            modifier = Modifier
              .size(48.dp)
              .clip(CircleShape)
              .clickable {
                if (anyPlayingOrLoading) {
                  onStopFullAdhan()
                } else if (isFullMode) {
                  onTestFullAdhan()
                } else {
                  onPreviewBundledSound(notificationSettings.adhanSound)
                }
              }
              .testTag("adhan_summary_quick_play_button"),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = if (anyPlayingOrLoading) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                contentDescription = if (anyPlayingOrLoading) "إيقاف الصوت" else "سماع الصوت الحالي",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp),
              )
            }
          }
        }
      }

      if (enabledAdhanCount == 0) {
        Spacer(modifier = Modifier.height(10.dp))
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.ErrorOutline,
              contentDescription = null,
              tint = azkarColors.mutedText,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = "تنبيهات الأذان متوقفة لكل الصلوات حالياً — فعّل صلاة واحدة على الأقل من الأعلى.",
              style = MaterialTheme.typography.bodySmall,
              color = azkarColors.mutedText,
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(14.dp))

      // Mode switcher cards
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        AdhanModeCard(
          mode = AdhanPlaybackMode.NOTIFICATION_ONLY,
          title = "إشعار قصير",
          subtitle = "4 أصوات مشهورة بجودة عالية",
          icon = Icons.Rounded.NotificationsActive,
          selected = !isFullMode,
          onClick = {
            onStopPreview()
            onClearPreviewError()
            onSelectAdhanPlaybackMode(AdhanPlaybackMode.NOTIFICATION_ONLY)
          },
          modifier = Modifier
            .weight(1f)
            .testTag("adhan_mode_${AdhanPlaybackMode.NOTIFICATION_ONLY.id}"),
        )
        AdhanModeCard(
          mode = AdhanPlaybackMode.FULL_ADHAN_AUDIO,
          title = "الأذان الكامل",
          subtitle = "14 مؤذناً مع تحميل أوفلاين",
          icon = Icons.Rounded.RecordVoiceOver,
          selected = isFullMode,
          onClick = {
            onStopPreview()
            onClearPreviewError()
            onSelectAdhanPlaybackMode(AdhanPlaybackMode.FULL_ADHAN_AUDIO)
          },
          modifier = Modifier
            .weight(1f)
            .testTag("adhan_mode_${AdhanPlaybackMode.FULL_ADHAN_AUDIO.id}"),
        )
      }

      // Live playback bar whenever any preview or in-app Adhan test is running
      AnimatedVisibility(
        visible = previewState.isActive,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
      ) {
        Column {
          Spacer(modifier = Modifier.height(12.dp))
          Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("adhan_live_player_bar"),
          ) {
            Column(modifier = Modifier.padding(12.dp)) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                if (previewState.isLoading) {
                  CircularProgressIndicator(
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.size(20.dp),
                  )
                } else {
                  Icon(
                    imageVector = Icons.Rounded.GraphicEq,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                  )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = previewState.playingTitle ?: "جاري التشغيل",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  previewState.playingSubtitle?.let { sub ->
                    Text(
                      text = if (previewState.isLoading) "جاري تجهيز الصوت..." else sub,
                      style = MaterialTheme.typography.bodySmall,
                      color = azkarColors.mutedText,
                      maxLines = 2,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }
                IconButton(
                  onClick = onStopFullAdhan,
                  modifier = Modifier
                    .size(48.dp)
                    .testTag("adhan_live_stop_button"),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Stop,
                    contentDescription = "إيقاف التشغيل",
                    tint = MaterialTheme.colorScheme.primary,
                  )
                }
              }
              if (previewState.durationMs > 0L && !previewState.isLoading) {
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(
                  progress = { previewState.progressFraction },
                  modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(4.dp)),
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Text(
                    text = AdhanPreviewLogic.formatPlaybackTime(previewState.positionMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = azkarColors.mutedText,
                  )
                  Text(
                    text = AdhanPreviewLogic.formatPlaybackTime(previewState.durationMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = azkarColors.mutedText,
                  )
                }
              }
            }
          }
        }
      }

      // Friendly warning when media volume is 0 so preview never appears broken
      AnimatedVisibility(
        visible = previewState.isMediaMuted && previewState.isActive,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
      ) {
        Column {
          Spacer(modifier = Modifier.height(8.dp))
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Rounded.VolumeOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = "صوت الوسائط مكتوم في الهاتف — ارفع الصوت لسماع المعاينة.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
              )
            }
          }
        }
      }

      previewState.errorMessage?.let { errorText ->
        Spacer(modifier = Modifier.height(8.dp))
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.errorContainer,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.ErrorOutline,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onErrorContainer,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = errorText,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onErrorContainer,
              modifier = Modifier.weight(1f),
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(14.dp))

      AnimatedVisibility(
        visible = !isFullMode,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
      ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            text = "اختر نغمة إشعار الأذان",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
          )
          NotificationSoundOption.entries.forEach { option ->
            val selected = notificationSettings.adhanSound == option
            val isThisActive = previewState.activeKey == AdhanPreviewLogic.soundKey(option) && previewState.isActive
            val isThisLoading = previewState.activeKey == AdhanPreviewLogic.soundKey(option) && previewState.isLoading
            BundledSoundOptionCard(
              option = option,
              selected = selected,
              isPlaying = isThisActive && !isThisLoading,
              isLoading = isThisLoading,
              onSelect = { onSelectAdhanSound(option) },
              onTogglePreview = { onPreviewBundledSound(option) },
            )
          }

          Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.RecordVoiceOver,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = "إشعارات النظام تدعم النغمات القصيرة المدمجة. للأذان بصوت أحد الـ 14 مؤذناً:",
                style = MaterialTheme.typography.bodySmall,
                color = azkarColors.mutedText,
                modifier = Modifier.weight(1f),
              )
              TextButton(
                onClick = {
                  onStopPreview()
                  onClearPreviewError()
                  onSelectAdhanPlaybackMode(AdhanPlaybackMode.FULL_ADHAN_AUDIO)
                },
                modifier = Modifier.heightIn(min = 48.dp),
              ) {
                Text("المؤذنون", fontWeight = FontWeight.Bold)
              }
            }
          }
        }
      }

      AnimatedVisibility(
        visible = isFullMode,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
      ) {
        Column {
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = "عند دخول وقت الصلاة يعمل الأذان بصوت المنبّه في الخلفية مع زر «إيقاف الأذان» في الإشعار. حمّل صوت المؤذن مرة واحدة ليعمل بدون إنترنت.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
              modifier = Modifier.padding(12.dp),
            )
          }

          Spacer(modifier = Modifier.height(10.dp))

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Button(
              onClick = {
                onClearPreviewError()
                onTestFullAdhan()
              },
              shape = RoundedCornerShape(14.dp),
              modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .testTag("test_full_adhan_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = "تجربة الأذان الكامل الآن",
                fontWeight = FontWeight.SemiBold,
              )
            }
            if (anyPlayingOrLoading) {
              OutlinedButton(
                onClick = onStopFullAdhan,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                  .heightIn(min = 48.dp)
                  .testTag("stop_full_adhan_button"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Stop,
                  contentDescription = "إيقاف الأذان",
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("إيقاف")
              }
            }
          }

          adhanDownloadMessage?.let { (message, isError) ->
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = if (isError) {
                MaterialTheme.colorScheme.errorContainer
              } else {
                azkarColors.softPrimaryContainer
              },
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = if (isError) {
                  MaterialTheme.colorScheme.onErrorContainer
                } else {
                  MaterialTheme.colorScheme.primary
                },
                modifier = Modifier.padding(10.dp),
              )
            }
          }

          Spacer(modifier = Modifier.height(14.dp))

          Text(
            text = "مكتبة المؤذنين (${AdhanMuezzinCatalog.muezzins.size})",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Spacer(modifier = Modifier.height(6.dp))

          Row(
            modifier = Modifier
              .fillMaxWidth()
              .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            MuezzinFilter.entries.forEach { filter ->
              val count = when (filter) {
                MuezzinFilter.ALL -> AdhanMuezzinCatalog.muezzins.size
                MuezzinFilter.DOWNLOADED -> downloadedMuezzinIds.size
                MuezzinFilter.HARAMAIN -> AdhanPreviewLogic.filterMuezzins(
                  AdhanMuezzinCatalog.muezzins,
                  MuezzinFilter.HARAMAIN,
                  downloadedMuezzinIds,
                ).size
                MuezzinFilter.EGYPT -> AdhanPreviewLogic.filterMuezzins(
                  AdhanMuezzinCatalog.muezzins,
                  MuezzinFilter.EGYPT,
                  downloadedMuezzinIds,
                ).size
              }
              FilterChip(
                selected = selectedFilter == filter,
                onClick = { selectedFilterName = filter.name },
                label = {
                  Text(
                    text = "${filter.labelAr} ($count)",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (selectedFilter == filter) FontWeight.Bold else FontWeight.Medium,
                  )
                },
                colors = FilterChipDefaults.filterChipColors(
                  selectedContainerColor = azkarColors.softPrimaryContainer,
                  selectedLabelColor = MaterialTheme.colorScheme.primary,
                ),
                modifier = Modifier
                  .heightIn(min = 48.dp)
                  .testTag("adhan_muezzin_filter_${filter.id}"),
              )
            }
          }

          Spacer(modifier = Modifier.height(8.dp))

          if (filteredMuezzins.isEmpty()) {
            Surface(
              shape = RoundedCornerShape(14.dp),
              color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(18.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Download,
                  contentDescription = null,
                  tint = azkarColors.mutedText,
                  modifier = Modifier.size(26.dp),
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                  text = "لا توجد أصوات مؤذنين محمّلة بعد",
                  style = MaterialTheme.typography.bodyMedium,
                  fontWeight = FontWeight.SemiBold,
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                  text = "اختر تبويب «الكل» واستمع لأي مؤذن ثم اضغط التحميل للاستخدام بدون إنترنت.",
                  style = MaterialTheme.typography.bodySmall,
                  color = azkarColors.mutedText,
                )
              }
            }
          } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              filteredMuezzins.forEach { muezzin ->
                val selected = notificationSettings.selectedMuezzinId == muezzin.id
                val isDownloaded = muezzin.id in downloadedMuezzinIds
                val isDownloading = downloadingMuezzinId == muezzin.id
                val muezzinKey = AdhanPreviewLogic.muezzinPreviewKey(muezzin.id)
                val isPreviewActive = previewState.activeKey == muezzinKey && previewState.isActive
                val isPreviewLoading = previewState.activeKey == muezzinKey && previewState.isLoading
                MuezzinRowCard(
                  muezzin = muezzin,
                  selected = selected,
                  isDownloaded = isDownloaded,
                  isDownloading = isDownloading,
                  downloadEnabled = downloadingMuezzinId == null,
                  isPreviewPlaying = isPreviewActive && !isPreviewLoading,
                  isPreviewLoading = isPreviewLoading,
                  onSelect = { onSelectAdhanMuezzin(muezzin.id) },
                  onTogglePreview = { onPreviewMuezzin(muezzin) },
                  onDownload = { onDownloadMuezzin(muezzin) },
                  onDelete = { onDeleteMuezzin(muezzin.id) },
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
private fun AdhanModeCard(
  mode: AdhanPlaybackMode,
  title: String,
  subtitle: String,
  icon: ImageVector,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val azkarColors = LocalAzkarColors.current
  val containerColor by animateColorAsState(
    targetValue = if (selected) {
      azkarColors.softPrimaryContainer
    } else {
      MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)
    },
    label = "adhan_mode_bg_${mode.id}",
  )
  val borderColor by animateColorAsState(
    targetValue = if (selected) {
      MaterialTheme.colorScheme.primary
    } else {
      azkarColors.cardBorder
    },
    label = "adhan_mode_border_${mode.id}",
  )

  Surface(
    shape = RoundedCornerShape(16.dp),
    color = containerColor,
    border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor),
    modifier = modifier
      .heightIn(min = 76.dp)
      .clip(RoundedCornerShape(16.dp))
      .clickable(onClick = onClick),
  ) {
    Column(
      verticalArrangement = Arrangement.Center,
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = if (selected) MaterialTheme.colorScheme.primary else azkarColors.mutedText,
          modifier = Modifier.size(20.dp),
        )
        if (selected) {
          Icon(
            imageVector = Icons.Rounded.CheckCircle,
            contentDescription = "مُختار",
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
          )
        }
      }
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.labelSmall,
        color = azkarColors.mutedText,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun BundledSoundOptionCard(
  option: NotificationSoundOption,
  selected: Boolean,
  isPlaying: Boolean,
  isLoading: Boolean,
  onSelect: () -> Unit,
  onTogglePreview: () -> Unit,
) {
  val azkarColors = LocalAzkarColors.current
  val containerColor by animateColorAsState(
    targetValue = if (selected) {
      azkarColors.softPrimaryContainer.copy(alpha = 0.65f)
    } else {
      MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
    },
    label = "bundled_sound_bg_${option.id}",
  )
  val borderColor by animateColorAsState(
    targetValue = if (selected) {
      MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
    } else {
      azkarColors.cardBorder
    },
    label = "bundled_sound_border_${option.id}",
  )
  val durationHint = remember(option) { AdhanPreviewLogic.bundledDurationHint(option) }

  Surface(
    shape = RoundedCornerShape(16.dp),
    color = containerColor,
    border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor),
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(16.dp))
      .clickable(onClick = onSelect)
      .testTag("adhan_sound_option_${option.id}"),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier
        .heightIn(min = 64.dp)
        .padding(start = 6.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
    ) {
      RadioButton(
        selected = selected,
        onClick = onSelect,
      )
      Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.size(36.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = when (option) {
              NotificationSoundOption.DEFAULT -> Icons.Rounded.NotificationsActive
              NotificationSoundOption.TAKBEER -> Icons.AutoMirrored.Rounded.VolumeUp
              NotificationSoundOption.ADHAN_SHORT -> Icons.Rounded.MusicNote
              NotificationSoundOption.ABDULBASIT -> Icons.Rounded.RecordVoiceOver
              NotificationSoundOption.DEGHREERI -> Icons.Rounded.GraphicEq
            },
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
          )
        }
      }
      Spacer(modifier = Modifier.width(10.dp))
      Column(modifier = Modifier.weight(1f)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            text = option.labelAr,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
          )
          Surface(
            shape = RoundedCornerShape(6.dp),
            color = MaterialTheme.colorScheme.surface,
          ) {
            Text(
              text = durationHint,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.primary,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
          }
        }
        Text(
          text = option.descriptionAr,
          style = MaterialTheme.typography.bodySmall,
          color = azkarColors.mutedText,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Spacer(modifier = Modifier.width(4.dp))
      IconButton(
        onClick = onTogglePreview,
        modifier = Modifier
          .size(48.dp)
          .testTag("adhan_sound_preview_${option.id}"),
      ) {
        if (isLoading) {
          CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
        } else {
          Surface(
            shape = CircleShape,
            color = if (isPlaying) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
            modifier = Modifier.size(36.dp),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = if (isPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                contentDescription = if (isPlaying) "إيقاف المعاينة" else "معاينة ${option.labelAr}",
                tint = if (isPlaying) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun MuezzinRowCard(
  muezzin: AdhanMuezzin,
  selected: Boolean,
  isDownloaded: Boolean,
  isDownloading: Boolean,
  downloadEnabled: Boolean,
  isPreviewPlaying: Boolean,
  isPreviewLoading: Boolean,
  onSelect: () -> Unit,
  onTogglePreview: () -> Unit,
  onDownload: () -> Unit,
  onDelete: () -> Unit,
) {
  val azkarColors = LocalAzkarColors.current
  val sizeLabel = remember(muezzin.approxBytes) {
    AdhanAudioManager.formatSizeLabelAr(muezzin.approxBytes)
  }
  val containerColor by animateColorAsState(
    targetValue = if (selected) {
      azkarColors.softPrimaryContainer.copy(alpha = 0.65f)
    } else {
      MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f)
    },
    label = "muezzin_bg_${muezzin.id}",
  )
  val borderColor by animateColorAsState(
    targetValue = if (selected) {
      MaterialTheme.colorScheme.primary.copy(alpha = 0.72f)
    } else {
      azkarColors.cardBorder
    },
    label = "muezzin_border_${muezzin.id}",
  )

  Surface(
    shape = RoundedCornerShape(16.dp),
    color = containerColor,
    border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor),
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(16.dp))
      .clickable(onClick = onSelect)
      .testTag("adhan_muezzin_${muezzin.id}"),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier
        .heightIn(min = 66.dp)
        .padding(start = 4.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
    ) {
      RadioButton(
        selected = selected,
        onClick = onSelect,
      )
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = muezzin.nameAr,
          style = MaterialTheme.typography.bodyLarge,
          fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.LocationOn,
            contentDescription = null,
            tint = azkarColors.mutedText,
            modifier = Modifier.size(13.dp),
          )
          Text(
            text = "${muezzin.locationAr} • $sizeLabel",
            style = MaterialTheme.typography.bodySmall,
            color = azkarColors.mutedText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          if (isDownloaded) {
            Icon(
              imageVector = Icons.Rounded.CheckCircle,
              contentDescription = "محمّل",
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(14.dp),
            )
            Text(
              text = "محمّل",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.primary,
              fontWeight = FontWeight.Bold,
            )
          }
        }
      }

      IconButton(
        onClick = onTogglePreview,
        modifier = Modifier
          .size(48.dp)
          .testTag("adhan_muezzin_preview_${muezzin.id}"),
      ) {
        if (isPreviewLoading) {
          CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
        } else {
          Surface(
            shape = CircleShape,
            color = if (isPreviewPlaying) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
            modifier = Modifier.size(36.dp),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = if (isPreviewPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                contentDescription = if (isPreviewPlaying) "إيقاف المعاينة" else "معاينة صوت ${muezzin.nameAr}",
                tint = if (isPreviewPlaying) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
              )
            }
          }
        }
      }

      if (isDownloading) {
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier.size(48.dp),
        ) {
          CircularProgressIndicator(strokeWidth = 2.5.dp, modifier = Modifier.size(22.dp))
        }
      } else if (isDownloaded) {
        IconButton(
          onClick = onDelete,
          modifier = Modifier
            .size(48.dp)
            .testTag("adhan_muezzin_delete_${muezzin.id}"),
        ) {
          Icon(
            imageVector = Icons.Rounded.DeleteOutline,
            contentDescription = "حذف أذان ${muezzin.nameAr}",
            tint = MaterialTheme.colorScheme.error,
          )
        }
      } else {
        IconButton(
          onClick = onDownload,
          enabled = downloadEnabled,
          modifier = Modifier
            .size(48.dp)
            .testTag("adhan_muezzin_download_${muezzin.id}"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Download,
            contentDescription = "تحميل أذان ${muezzin.nameAr}",
            tint = if (downloadEnabled) {
              MaterialTheme.colorScheme.primary
            } else {
              azkarColors.mutedText.copy(alpha = 0.45f)
            },
          )
        }
      }
    }
  }
}
