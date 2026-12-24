package com.example.notifications

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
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

  fun createChannels(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
      ?: return

    val allChannelsExist = NotificationType.entries.all { type ->
      manager.getNotificationChannel(type.channelId) != null
    }
    if (allChannelsExist) return

    val channels = NotificationType.entries.map { type ->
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

  fun showNotification(
    context: Context,
    type: NotificationType,
    title: String,
    body: String,
    notificationId: Int,
    targetTab: String,
    targetCategoryId: String?,
    targetCycleKey: String? = null,
  ): Boolean {
    createChannels(context)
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

    val notification = NotificationCompat.Builder(context, type.channelId)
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
      .build()

    return try {
      NotificationManagerCompat.from(context).notify(notificationId, notification)
      true
    } catch (_: SecurityException) {
      false
    }
  }

  fun sendTestNotification(context: Context): Boolean {
    return showNotification(
      context = context,
      type = NotificationType.PRE_PRAYER,
      title = "اختبار إشعارات أذكاري",
      body = "الإشعارات تعمل بنجاح! ستصلك تنبيهات الصلاة والأذكار في مواعيدها تلقائياً.",
      notificationId = TEST_NOTIFICATION_ID,
      targetTab = "PRAYER_TIMES",
      targetCategoryId = null,
    )
  }
}
