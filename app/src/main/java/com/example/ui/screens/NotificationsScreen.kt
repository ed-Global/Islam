package com.example.ui.screens

import android.media.AudioAttributes
import android.media.MediaPlayer
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.NotificationSettings
import com.example.model.NotificationSoundOption
import com.example.model.NotificationType
import com.example.model.PrayerId
import com.example.notifications.AzkarNotificationManager
import com.example.ui.components.ArabesqueHeaderBackground
import com.example.ui.theme.LocalAzkarColors

@Composable
fun NotificationsScreen(
  notificationSettings: NotificationSettings,
  locationSummary: String,
  hasNotificationPermission: Boolean,
  canScheduleExactAlarms: Boolean,
  exactAlarmFeedback: String?,
  isBatteryUnrestricted: Boolean,
  onToggleType: (NotificationType, Boolean) -> Unit,
  onTogglePrayerNotification: (NotificationType, PrayerId, Boolean) -> Unit,
  onToggleExactAlarm: (Boolean) -> Unit,
  onSelectAdhanSound: (NotificationSoundOption) -> Unit = {},
  onSendTestNotification: () -> Boolean,
  onRequestNotificationPermission: () -> Unit,
  onOpenBatteryGuide: () -> Unit,
  onBack: () -> Unit,
  initialScroll: com.example.viewmodel.ListScrollPosition = com.example.viewmodel.ListScrollPosition(),
  onSaveScroll: (Int, Int) -> Unit = { _, _ -> },
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onBack)

  val context = LocalContext.current
  val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
  var testFeedback by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
  var previewingSound by remember { mutableStateOf<NotificationSoundOption?>(null) }
  var activePreviewPlayer by remember { mutableStateOf<MediaPlayer?>(null) }

  val stopPreview: () -> Unit = {
    try {
      activePreviewPlayer?.stop()
    } catch (_: Exception) {
    }
    try {
      activePreviewPlayer?.release()
    } catch (_: Exception) {
    }
    activePreviewPlayer = null
    previewingSound = null
  }

  val togglePreview: (NotificationSoundOption) -> Unit = { option ->
    if (previewingSound == option) {
      stopPreview()
    } else {
      stopPreview()
      val soundUri = AzkarNotificationManager.resolveSoundUri(context, option)
      if (soundUri != null) {
        var createdPlayer: MediaPlayer? = null
        try {
          val player = MediaPlayer()
          createdPlayer = player
          player.setAudioAttributes(
            AudioAttributes.Builder()
              .setUsage(AudioAttributes.USAGE_NOTIFICATION)
              .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
              .build(),
          )
          player.setDataSource(context, soundUri)
          player.setOnCompletionListener {
            stopPreview()
          }
          player.setOnErrorListener { _, _, _ ->
            stopPreview()
            true
          }
          player.prepare()
          player.start()
          activePreviewPlayer = player
          previewingSound = option
        } catch (_: Exception) {
          try {
            createdPlayer?.release()
          } catch (_: Exception) {
          }
          stopPreview()
        }
      }
    }
  }

  DisposableEffect(Unit) {
    onDispose { stopPreview() }
  }

  val listState = androidx.compose.foundation.lazy.rememberLazyListState(
    initialFirstVisibleItemIndex = initialScroll.firstVisibleItemIndex,
    initialFirstVisibleItemScrollOffset = initialScroll.firstVisibleItemScrollOffset,
  )
  LaunchedEffect(listState) {
    androidx.compose.runtime.snapshotFlow {
      listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
    }
      .collect { (index, offset) -> onSaveScroll(index, offset) }
  }

  LaunchedEffect(hasNotificationPermission) {
    if (hasNotificationPermission && testFeedback?.second == true) {
      testFeedback = null
    }
  }

  BoxWithConstraints(
    modifier = modifier.fillMaxSize(),
    contentAlignment = Alignment.TopCenter,
  ) {
    LazyColumn(
      state = listState,
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 720.dp),
      contentPadding = PaddingValues(bottom = 28.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      item(key = "notif_header") {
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
                bottom = 20.dp,
                start = 16.dp,
                end = 20.dp,
              ),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
            ) {
              IconButton(
                onClick = onBack,
                modifier = Modifier
                  .size(48.dp)
                  .testTag("notifications_back_button"),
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
                  text = "الإشعارات",
                  style = MaterialTheme.typography.headlineSmall,
                  color = Color.White,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                  text = "مربوطة تلقائياً بمواقيت الصلاة لموقعك ($locationSummary) • بدون إنترنت",
                  style = MaterialTheme.typography.bodySmall,
                  color = Color.White.copy(alpha = 0.88f),
                )
              }
            }
          }
        }
      }

      if (!hasNotificationPermission) {
        item(key = "notif_perm_warning") {
          PermissionAlertBanner(
            icon = Icons.Rounded.NotificationsOff,
            title = "إذن الإشعارات غير مفعّل",
            description = "لتصلك أذكار الصباح والمساء وتنبيهات الصلاة في وقتها.",
            actionLabel = "تفعيل",
            onAction = onRequestNotificationPermission,
            testTag = "retry_notification_permission_button",
            modifier = Modifier.padding(horizontal = 16.dp),
          )
        }
      }

      item(key = "notif_types_card") {
        Card(
          shape = MaterialTheme.shapes.large,
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, LocalAzkarColors.current.cardBorder),
          elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        ) {
          Column(modifier = Modifier.padding(16.dp)) {
            Text(
              text = "تنبيهات الصلاة والأذكار التلقائية",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text = "يتم تحديث المواعيد تلقائياً لـ 7 أيام قادمة مع تغير الفصول أو الموقع، ولكل نوع قناة مستقلة في إعدادات النظام.",
              style = MaterialTheme.typography.bodySmall,
              color = LocalAzkarColors.current.mutedText,
            )
            Spacer(modifier = Modifier.height(12.dp))

            NotificationType.entries.forEachIndexed { index, type ->
              if (index > 0) {
                HorizontalDivider(
                  color = LocalAzkarColors.current.cardBorder,
                  modifier = Modifier.padding(vertical = 8.dp),
                )
              }
              if (type == NotificationType.ADHAN || type == NotificationType.IQAMA) {
                PerPrayerNotificationGroup(
                  type = type,
                  icon = iconForNotificationType(type),
                  notificationSettings = notificationSettings,
                  onTogglePrayer = { prayerId, enabled ->
                    onTogglePrayerNotification(type, prayerId, enabled)
                  },
                )
              } else {
                NotificationToggleRow(
                  type = type,
                  icon = iconForNotificationType(type),
                  checked = notificationSettings.isEnabled(type),
                  onCheckedChange = { enabled -> onToggleType(type, enabled) },
                )
              }
            }
          }
        }
      }

      item(key = "notif_accuracy_card") {
        val exactAlarmChecked = notificationSettings.shouldUseExactAlarms(canScheduleExactAlarms)
        Card(
          shape = MaterialTheme.shapes.large,
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, LocalAzkarColors.current.cardBorder),
          elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        ) {
          Column(modifier = Modifier.padding(16.dp)) {
            Text(
              text = "دقة الإشعارات",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable { onToggleExactAlarm(!exactAlarmChecked) }
                .padding(vertical = 6.dp, horizontal = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = LocalAzkarColors.current.softPrimaryContainer,
                modifier = Modifier.size(38.dp),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = Icons.Rounded.Alarm,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                  )
                }
              }
              Spacer(modifier = Modifier.width(12.dp))
              Text(
                text = "تنبيه دقيق",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
              )
              if (exactAlarmChecked) {
                Surface(
                  shape = RoundedCornerShape(10.dp),
                  color = LocalAzkarColors.current.softPrimaryContainer,
                ) {
                  Text(
                    text = "مفعّل",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                  )
                }
                Spacer(modifier = Modifier.width(8.dp))
              }
              Switch(
                checked = exactAlarmChecked,
                onCheckedChange = onToggleExactAlarm,
                modifier = Modifier.testTag("notif_exact_alarm_switch"),
              )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              text = "يضمن وصول الإشعار في وقته بالضبط. يتطلب منحه إذنًا من إعدادات النظام، وقد يستهلك بطارية أكثر قليلًا. إن تركته مغلقًا قد يتأخر الإشعار بضع دقائق أحيانًا",
              style = MaterialTheme.typography.bodySmall,
              color = LocalAzkarColors.current.mutedText,
            )
            if (!exactAlarmFeedback.isNullOrBlank()) {
              Spacer(modifier = Modifier.height(10.dp))
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.75f),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Text(
                  text = exactAlarmFeedback,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onErrorContainer,
                  modifier = Modifier
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag("notif_exact_alarm_feedback"),
                )
              }
            }
          }
        }
      }

      item(key = "notif_sound_card") {
        Card(
          shape = MaterialTheme.shapes.large,
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, LocalAzkarColors.current.cardBorder),
          elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        ) {
          Column(modifier = Modifier.padding(16.dp)) {
            Text(
              text = "صوت إشعار الأذان",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text = "ينطبق على إشعار الأذان عند دخول وقت الصلاة وعلى زر «اختبار الإشعار»",
              style = MaterialTheme.typography.bodySmall,
              color = LocalAzkarColors.current.mutedText,
            )
            Spacer(modifier = Modifier.height(10.dp))
            NotificationSoundOption.entries.forEachIndexed { index, option ->
              if (index > 0) {
                HorizontalDivider(
                  color = LocalAzkarColors.current.cardBorder.copy(alpha = 0.6f),
                  modifier = Modifier.padding(vertical = 2.dp),
                )
              }
              val selected = notificationSettings.adhanSound == option
              val isPlaying = previewingSound == option
              val hasPreview = AzkarNotificationManager.rawResIdFor(option) != null
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .heightIn(min = 52.dp)
                  .clip(RoundedCornerShape(12.dp))
                  .clickable { onSelectAdhanSound(option) }
                  .padding(vertical = 6.dp, horizontal = 4.dp)
                  .testTag("adhan_sound_option_${option.id}"),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                RadioButton(
                  selected = selected,
                  onClick = { onSelectAdhanSound(option) },
                )
                Spacer(modifier = Modifier.width(6.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = option.labelAr,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                  Text(
                    text = option.descriptionAr,
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalAzkarColors.current.mutedText,
                  )
                }
                if (hasPreview) {
                  IconButton(
                    onClick = { togglePreview(option) },
                    modifier = Modifier
                      .size(48.dp)
                      .testTag("adhan_sound_preview_${option.id}"),
                  ) {
                    Icon(
                      imageVector = if (isPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                      contentDescription = if (isPlaying) "إيقاف المعاينة" else "معاينة الصوت",
                      tint = MaterialTheme.colorScheme.primary,
                    )
                  }
                }
              }
            }
          }
        }
      }

      item(key = "notif_test_card") {
        Card(
          shape = MaterialTheme.shapes.large,
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, LocalAzkarColors.current.cardBorder),
          elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        ) {
          Column(modifier = Modifier.padding(16.dp)) {
            Button(
              onClick = {
                if (!hasNotificationPermission) {
                  testFeedback = "يرجى تفعيل إذن الإشعارات أولاً لإرسال إشعار تجريبي" to true
                  onRequestNotificationPermission()
                } else {
                  val sent = onSendTestNotification()
                  testFeedback = if (sent) {
                    "تم إرسال إشعار تجريبي فوري بنجاح" to false
                  } else {
                    "تعذر عرض الإشعار — تأكد من تفعيل إشعارات التطبيق في النظام" to true
                  }
                }
              },
              shape = RoundedCornerShape(14.dp),
              modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("test_notification_button"),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Rounded.Send,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = "اختبار الإشعار",
                fontWeight = FontWeight.SemiBold,
              )
            }

            testFeedback?.let { (message, isError) ->
              Spacer(modifier = Modifier.height(10.dp))
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isError) {
                  MaterialTheme.colorScheme.errorContainer
                } else {
                  LocalAzkarColors.current.softPrimaryContainer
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
                  modifier = Modifier.padding(12.dp),
                )
              }
            }
          }
        }
      }

      item(key = "notif_battery_guide_card") {
        Card(
          onClick = onOpenBatteryGuide,
          shape = MaterialTheme.shapes.large,
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(
            width = 1.dp,
            color = if (isBatteryUnrestricted) {
              LocalAzkarColors.current.cardBorder
            } else {
              MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
            },
          ),
          elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .testTag("open_battery_guide_button"),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = if (isBatteryUnrestricted) {
                LocalAzkarColors.current.softPrimaryContainer
              } else {
                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f)
              },
              modifier = Modifier.size(44.dp),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = if (isBatteryUnrestricted) {
                    Icons.Rounded.BatteryChargingFull
                  } else {
                    Icons.Rounded.BatteryAlert
                  },
                  contentDescription = null,
                  tint = if (isBatteryUnrestricted) {
                    MaterialTheme.colorScheme.primary
                  } else {
                    MaterialTheme.colorScheme.error
                  },
                )
              }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "ضمان وصول الإشعارات في وقتها",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Spacer(modifier = Modifier.height(2.dp))
              Text(
                text = if (isBatteryUnrestricted) {
                  "التطبيق مستثنى حالياً من توفير البطارية • عرض التفاصيل"
                } else {
                  "قد يؤخر توفير البطارية بعض التنبيهات • اضغط لطريقة الاستثناء"
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (isBatteryUnrestricted) {
                  MaterialTheme.colorScheme.primary
                } else {
                  LocalAzkarColors.current.mutedText
                },
              )
            }
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
              contentDescription = "فتح الدليل",
              tint = MaterialTheme.colorScheme.primary,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun NotificationToggleRow(
  type: NotificationType,
  icon: ImageVector,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(12.dp))
      .clickable { onCheckedChange(!checked) }
      .padding(vertical = 8.dp, horizontal = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Surface(
      shape = RoundedCornerShape(10.dp),
      color = LocalAzkarColors.current.softPrimaryContainer,
      modifier = Modifier.size(38.dp),
    ) {
      Box(contentAlignment = Alignment.Center) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(20.dp),
        )
      }
    }
    Spacer(modifier = Modifier.width(12.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = type.titleAr,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Spacer(modifier = Modifier.height(2.dp))
      Text(
        text = type.scheduleHintAr,
        style = MaterialTheme.typography.bodySmall,
        color = LocalAzkarColors.current.mutedText,
      )
    }
    Spacer(modifier = Modifier.width(10.dp))
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      modifier = Modifier.testTag("notif_switch_${type.id}"),
    )
  }
}

@Composable
private fun PermissionAlertBanner(
  icon: ImageVector,
  title: String,
  description: String,
  actionLabel: String,
  onAction: () -> Unit,
  testTag: String,
  modifier: Modifier = Modifier,
) {
  Card(
    shape = MaterialTheme.shapes.large,
    colors = CardDefaults.cardColors(
      containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
    ),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f)),
    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    modifier = modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(16.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.error,
          modifier = Modifier.size(22.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = title,
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onErrorContainer,
        )
      }
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = description,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onErrorContainer,
      )
      Spacer(modifier = Modifier.height(10.dp))
      OutlinedButton(
        onClick = onAction,
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.outlinedButtonColors(
          contentColor = MaterialTheme.colorScheme.error,
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)),
        modifier = Modifier
          .fillMaxWidth()
          .height(48.dp)
          .testTag(testTag),
      ) {
        Text(actionLabel)
      }
    }
  }
}

@Composable
private fun PerPrayerNotificationGroup(
  type: NotificationType,
  icon: ImageVector,
  notificationSettings: NotificationSettings,
  onTogglePrayer: (PrayerId, Boolean) -> Unit,
) {
  val obligatoryPrayers = remember {
    listOf(
      PrayerId.FAJR,
      PrayerId.DHUHR,
      PrayerId.ASR,
      PrayerId.MAGHRIB,
      PrayerId.ISHA,
    )
  }
  val isChecked: (PrayerId) -> Boolean = { prayerId ->
    if (type == NotificationType.ADHAN) {
      notificationSettings.isAdhanEnabledFor(prayerId)
    } else {
      notificationSettings.isIqamaEnabledFor(prayerId)
    }
  }
  val enabledCount = obligatoryPrayers.count { isChecked(it) }

  Column(modifier = Modifier.fillMaxWidth()) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(vertical = 6.dp, horizontal = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Surface(
        shape = RoundedCornerShape(10.dp),
        color = LocalAzkarColors.current.softPrimaryContainer,
        modifier = Modifier.size(38.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp),
          )
        }
      }
      Spacer(modifier = Modifier.width(12.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = type.titleAr,
          style = MaterialTheme.typography.bodyLarge,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = type.scheduleHintAr,
          style = MaterialTheme.typography.bodySmall,
          color = LocalAzkarColors.current.mutedText,
        )
      }
      Spacer(modifier = Modifier.width(8.dp))
      Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (enabledCount > 0) {
          LocalAzkarColors.current.softPrimaryContainer
        } else {
          MaterialTheme.colorScheme.surfaceVariant
        },
      ) {
        Text(
          text = "$enabledCount / 5",
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.Bold,
          color = if (enabledCount > 0) {
            MaterialTheme.colorScheme.primary
          } else {
            LocalAzkarColors.current.mutedText
          },
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
      }
    }

    Spacer(modifier = Modifier.height(4.dp))

    Surface(
      shape = RoundedCornerShape(14.dp),
      color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
      border = BorderStroke(1.dp, LocalAzkarColors.current.cardBorder),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
        obligatoryPrayers.forEachIndexed { index, prayerId ->
          if (index > 0) {
            HorizontalDivider(color = LocalAzkarColors.current.cardBorder.copy(alpha = 0.7f))
          }
          val checked = isChecked(prayerId)
          val label = if (prayerId == PrayerId.DHUHR) "الظهر (والجمعة)" else prayerId.labelAr
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = 48.dp)
              .clip(RoundedCornerShape(10.dp))
              .clickable { onTogglePrayer(prayerId, !checked) }
              .padding(vertical = 4.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = label,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurface,
              fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Normal,
              modifier = Modifier.weight(1f),
            )
            Switch(
              checked = checked,
              onCheckedChange = { onTogglePrayer(prayerId, it) },
              modifier = Modifier.testTag("notif_${type.id}_${prayerId.id}"),
            )
          }
        }
      }
    }
  }
}

private fun iconForNotificationType(type: NotificationType): ImageVector = when (type) {
  NotificationType.PRE_PRAYER -> Icons.Rounded.Schedule
  NotificationType.ADHAN -> Icons.Rounded.NotificationsActive
  NotificationType.IQAMA -> Icons.Rounded.Timer
  NotificationType.AFTER_PRAYER -> Icons.Rounded.AutoAwesome
  NotificationType.MORNING_ADHKAR -> Icons.Rounded.WbSunny
  NotificationType.EVENING_ADHKAR -> Icons.Rounded.NightsStay
  NotificationType.SLEEP_ADHKAR -> Icons.Rounded.Bedtime
  NotificationType.FRIDAY_KAHF -> Icons.AutoMirrored.Rounded.MenuBook
  NotificationType.FASTING -> Icons.Rounded.DarkMode
}
