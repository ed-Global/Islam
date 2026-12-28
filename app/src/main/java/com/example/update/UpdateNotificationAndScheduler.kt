package com.example.update

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.MainActivity
import com.example.R
import com.example.notifications.AzkarAlarmReceiver
import com.example.notifications.AzkarNotificationManager
import com.example.notifications.NotificationScheduler
import com.example.security.IntentSecurityHelper

/**
 * Handles the quiet `app_updates` notification channel, once-per-version update notification,
 * and inexact daily AlarmManager scheduling (`setAndAllowWhileIdle`) reusing [AzkarAlarmReceiver].
 *
 * Intentionally avoids exact alarms, WorkManager, new permissions, and manifest changes.
 */
object UpdateNotificationAndScheduler {

  fun createUpdateChannel(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
      ?: return
    if (manager.getNotificationChannel(UpdateConfig.CHANNEL_ID_UPDATES) != null) return
    val channel = NotificationChannel(
      UpdateConfig.CHANNEL_ID_UPDATES,
      UpdateConfig.CHANNEL_NAME_UPDATES_AR,
      NotificationManager.IMPORTANCE_LOW,
    ).apply {
      description = UpdateConfig.CHANNEL_DESC_UPDATES_AR
      setSound(null, null)
      enableVibration(false)
      setShowBadge(false)
    }
    runCatching { manager.createNotificationChannel(channel) }
  }

  fun showUpdateNotification(
    context: Context,
    release: ReleaseInfo,
  ): Boolean {
    createUpdateChannel(context)
    if (!AzkarNotificationManager.hasNotificationPermission(context)) return false
    if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false

    val targetTab = "HOME"
    val authTag = IntentSecurityHelper.getCachedInstallSecret()?.let { secret ->
      IntentSecurityHelper.signUpdateDialogPayload(
        secretToken = secret,
        targetTab = targetTab,
        versionName = release.versionName,
      )
    } ?: return false

    val tapIntent = Intent(context, MainActivity::class.java).apply {
      action = IntentSecurityHelper.ACTION_OPEN_NOTIFICATION
      setPackage(context.packageName)
      flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
      putExtra(AzkarNotificationManager.EXTRA_TARGET_TAB, targetTab)
      putExtra(UpdateConfig.EXTRA_OPEN_UPDATE_DIALOG, true)
      putExtra(UpdateConfig.EXTRA_UPDATE_VERSION, release.versionName)
      putExtra(IntentSecurityHelper.EXTRA_INTENT_AUTH_TAG, authTag)
    }

    val pendingIntent = PendingIntent.getActivity(
      context,
      UpdateConfig.UPDATE_NOTIFICATION_REQUEST_CODE,
      tapIntent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    val bodyText = "الإصدار ${release.versionName} متاح. اضغط للاطلاع وتحديث التطبيق"
    val notification = NotificationCompat.Builder(context, UpdateConfig.CHANNEL_ID_UPDATES)
      .setSmallIcon(R.drawable.ic_stat_azkar)
      .setContentTitle("تحديث جديد لأذكاري")
      .setContentText(bodyText)
      .setStyle(NotificationCompat.BigTextStyle().bigText(bodyText))
      .setPriority(NotificationCompat.PRIORITY_LOW)
      .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
      .setSilent(true)
      .setAutoCancel(true)
      .setContentIntent(pendingIntent)
      .build()

    return try {
      NotificationManagerCompat.from(context).notify(UpdateConfig.UPDATE_NOTIFICATION_ID, notification)
      true
    } catch (_: SecurityException) {
      false
    } catch (_: Exception) {
      false
    }
  }

  fun cancelUpdateNotification(context: Context) {
    runCatching {
      NotificationManagerCompat.from(context).cancel(UpdateConfig.UPDATE_NOTIFICATION_ID)
    }
  }

  fun scheduleDailyUpdateCheck(
    context: Context,
    triggerAtMillis: Long,
  ) {
    try {
      val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
      val intent = Intent(context, AzkarAlarmReceiver::class.java).apply {
        action = NotificationScheduler.ACTION_TRIGGER_AZKARI_ALARM
        setPackage(context.packageName)
        putExtra(NotificationScheduler.EXTRA_TYPE_ID, UpdateConfig.TYPE_UPDATE_CHECK)
      }
      val pendingIntent = PendingIntent.getBroadcast(
        context,
        UpdateConfig.UPDATE_CHECK_REQUEST_CODE,
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
      alarmManager.setAndAllowWhileIdle(
        AlarmManager.RTC_WAKEUP,
        triggerAtMillis,
        pendingIntent,
      )
    } catch (_: Exception) {
      // Never affect prayer/adhkar scheduling or crash on OEM alarm limits
    }
  }

  suspend fun ensureDailyUpdateCheckScheduled(
    context: Context,
    forceNextDay: Boolean = false,
    nowMillis: Long = System.currentTimeMillis(),
  ) {
    runCatching {
      val manager = AppUpdateManager(context.applicationContext)
      val offsetMinutes = manager.getOrCreateDailyOffsetMinutes()
      val triggerAt = UpdateLogic.computeNextDailyCheckTriggerMillis(
        nowMillis = nowMillis,
        offsetMinutes = offsetMinutes,
        forceNextDay = forceNextDay,
      )
      scheduleDailyUpdateCheck(context.applicationContext, triggerAt)
    }
  }
}
