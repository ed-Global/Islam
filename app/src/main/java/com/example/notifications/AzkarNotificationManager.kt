package com.example.notifications

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.model.NotificationSoundOption
import com.example.model.NotificationType
import com.example.security.IntentSecurityHelper

object AzkarNotificationManager {

  const val EXTRA_TARGET_TAB = "extra_target_tab"
  const val EXTRA_TARGET_CATEGORY_ID = "extra_target_category_id"
  const val EXTRA_TARGET_CYCLE_KEY = "extra_target_cycle_key"
  private const val TEST_NOTIFICATION_ID = 9999

  fun hasNotificationPermission(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.POST_NOTIFICATIONS,
      ) == PackageManager.PERMISSION_GRANTED
    } else {
      NotificationManagerCompat.from(context).areNotificationsEnabled()
    }
  }

  fun canScheduleExactAlarms(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
      alarmManager?.canScheduleExactAlarms() == true
    } else {
      true
    }
  }

  fun isIgnoringBatteryOptimizations(context: Context): Boolean {
    val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
    return pm.isIgnoringBatteryOptimizations(context.packageName)
  }

  private const val ADHAN_SOUND_CHANNEL_SUFFIX = "_v3"
  internal val LEGACY_ADHAN_CHANNEL_IDS = listOf(
    "azkari_adhan_takbeer",
    "azkari_adhan_short",
    "azkari_adhan_adhan_short",
    "azkari_adhan_abdulbasit_short",
    "azkari_adhan_deghreri_short",
    "azkari_adhan_takbeer_v2",
    "azkari_adhan_adhan_short_v2",
    "azkari_adhan_abdulbasit_short_v2",
    "azkari_adhan_deghreri_short_v2",
    "azkari_adhan_short_v2",
    "azkari_adhan_abdulbasit_v2",
    "azkari_adhan_deghreri_v2",
  )

  fun resolveFallbackAdhanSound(adhanSound: NotificationSoundOption): NotificationSoundOption =
    if (adhanSound != NotificationSoundOption.DEFAULT) {
      adhanSound
    } else {
      NotificationSoundOption.ADHAN_SHORT
    }

  fun channelIdFor(
    type: NotificationType,
    adhanSound: NotificationSoundOption = NotificationSoundOption.DEFAULT,
  ): String {
    return if (type == NotificationType.ADHAN && adhanSound != NotificationSoundOption.DEFAULT) {
      "${type.channelId}_${adhanSound.id}$ADHAN_SOUND_CHANNEL_SUFFIX"
    } else {
      type.channelId
    }
  }

  fun rawResIdFor(sound: NotificationSoundOption): Int? = when (sound) {
    NotificationSoundOption.DEFAULT -> null
    NotificationSoundOption.TAKBEER -> R.raw.adhan_takbeer
    NotificationSoundOption.ADHAN_SHORT -> R.raw.adhan_short
    NotificationSoundOption.ABDULBASIT -> R.raw.adhan_abdulbasit_short
    NotificationSoundOption.DEGHREERI -> R.raw.adhan_deghreri_short
  }

  fun resolveSoundUri(context: Context, sound: NotificationSoundOption): Uri? {
    val rawResId = rawResIdFor(sound) ?: return null
    return Uri.parse("android.resource://${context.packageName}/$rawResId")
  }

  fun createChannels(
    context: Context,
    adhanSound: NotificationSoundOption = NotificationSoundOption.DEFAULT,
  ) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
      ?: return

    val missingBaseChannels = NotificationType.entries.filter { type ->
      manager.getNotificationChannel(type.channelId) == null
    }
    if (missingBaseChannels.isNotEmpty()) {
      val channels = missingBaseChannels.map { type ->
        val importance = if (type.isHighImportance) {
          NotificationManager.IMPORTANCE_HIGH
        } else {
          NotificationManager.IMPORTANCE_DEFAULT
        }
        NotificationChannel(type.channelId, type.channelNameAr, importance).apply {
          description = type.channelDescAr
          enableVibration(true)
          setShowBadge(true)
        }
      }
      manager.createNotificationChannels(channels)
    }

    LEGACY_ADHAN_CHANNEL_IDS.forEach { legacyId ->
      runCatching {
        if (manager.getNotificationChannel(legacyId) != null) {
          manager.deleteNotificationChannel(legacyId)
        }
      }
    }

    if (adhanSound != NotificationSoundOption.DEFAULT) {
      val variantChannelId = channelIdFor(NotificationType.ADHAN, adhanSound)
      if (manager.getNotificationChannel(variantChannelId) == null) {
        val soundUri = resolveSoundUri(context, adhanSound)
        val audioAttributes = AudioAttributes.Builder()
          .setUsage(AudioAttributes.USAGE_ALARM)
          .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
          .build()
        val channel = NotificationChannel(
          variantChannelId,
          "${NotificationType.ADHAN.channelNameAr} — ${adhanSound.labelAr}",
          NotificationManager.IMPORTANCE_HIGH,
        ).apply {
          description = NotificationType.ADHAN.channelDescAr
          enableVibration(true)
          setShowBadge(true)
          if (soundUri != null) {
            setSound(soundUri, audioAttributes)
          }
        }
        manager.createNotificationChannel(channel)
      }
    }
  }

  fun showNotification(
    context: Context,
    type: NotificationType,
    title: String,
    body: String,
    notificationId: Int,
    targetTab: String,
    targetCategoryId: String?,
    targetCycleKey: String? = null,
    adhanSound: NotificationSoundOption = NotificationSoundOption.DEFAULT,
  ): Boolean {
    createChannels(context, adhanSound)
    if (!hasNotificationPermission(context)) return false
    if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false

    val safeTab = targetTab.takeIf { it in IntentSecurityHelper.ALLOWED_NOTIFICATION_TABS } ?: "HOME"
    val authTag = IntentSecurityHelper.getCachedInstallSecret()?.let { secret ->
      IntentSecurityHelper.signNavigationPayload(
        secretToken = secret,
        targetTab = safeTab,
        targetCategoryId = targetCategoryId,
        targetCycleKey = targetCycleKey,
      )
    }

    val tapIntent = Intent(context, MainActivity::class.java).apply {
      action = IntentSecurityHelper.ACTION_OPEN_NOTIFICATION
      setPackage(context.packageName)
      flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
      putExtra(EXTRA_TARGET_TAB, safeTab)
      if (!targetCategoryId.isNullOrBlank()) {
        putExtra(EXTRA_TARGET_CATEGORY_ID, targetCategoryId)
      }
      if (!targetCycleKey.isNullOrBlank()) {
        putExtra(EXTRA_TARGET_CYCLE_KEY, targetCycleKey)
      }
      if (!authTag.isNullOrBlank()) {
        putExtra(IntentSecurityHelper.EXTRA_INTENT_AUTH_TAG, authTag)
      }
    }

    val pendingIntent = PendingIntent.getActivity(
      context,
      notificationId,
      tapIntent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    val resolvedChannelId = channelIdFor(type, adhanSound)
    val builder = NotificationCompat.Builder(context, resolvedChannelId)
      .setSmallIcon(R.drawable.ic_stat_azkar)
      .setContentTitle(title)
      .setContentText(body)
      .setStyle(NotificationCompat.BigTextStyle().bigText(body))
      .setPriority(
        if (type.isHighImportance) NotificationCompat.PRIORITY_MAX else NotificationCompat.PRIORITY_DEFAULT,
      )
      .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
      .setCategory(
        if (type.isHighImportance) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_REMINDER,
      )
      .setAutoCancel(true)
      .setContentIntent(pendingIntent)

    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O && type == NotificationType.ADHAN) {
      resolveSoundUri(context, adhanSound)?.let { uri ->
        builder.setSound(uri, AudioManager.STREAM_ALARM)
      }
    }

    return try {
      NotificationManagerCompat.from(context).notify(notificationId, builder.build())
      true
    } catch (_: SecurityException) {
      false
    }
  }

  fun sendTestNotification(
    context: Context,
    adhanSound: NotificationSoundOption = NotificationSoundOption.DEFAULT,
  ): Boolean {
    val soundLabel = if (adhanSound != NotificationSoundOption.DEFAULT) {
      " (${adhanSound.labelAr})"
    } else {
      ""
    }
    return showNotification(
      context = context,
      type = NotificationType.ADHAN,
      title = "اختبار إشعار الأذان$soundLabel",
      body = "الإشعارات تعمل بنجاح! ستصلك تنبيهات الصلاة والأذكار في مواعيدها تلقائياً.",
      notificationId = TEST_NOTIFICATION_ID,
      targetTab = "PRAYER_TIMES",
      targetCategoryId = null,
      adhanSound = adhanSound,
    )
  }
}
