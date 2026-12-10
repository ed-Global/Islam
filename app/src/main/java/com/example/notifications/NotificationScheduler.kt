package com.example.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.AlarmManagerCompat
import com.example.model.NotificationSettings
import com.example.model.PrayerSettings
import com.example.model.ScheduledNotificationSpec
import com.example.util.NotificationPlanner

object NotificationScheduler {

  const val EXTRA_TYPE_ID = "extra_type_id"
  const val EXTRA_TITLE = "extra_title"
  const val EXTRA_BODY = "extra_body"
  const val EXTRA_NOTIF_ID = "extra_notif_id"
  const val EXTRA_TARGET_TAB = "extra_target_tab"
  const val EXTRA_TARGET_CATEGORY_ID = "extra_target_category_id"

  fun rescheduleAll(
    context: Context,
    prayerSettings: PrayerSettings,
    notificationSettings: NotificationSettings,
    nowMillis: Long = System.currentTimeMillis(),
  ) {
    AzkarNotificationManager.createChannels(context)
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return

    cancelAllScheduledAlarms(context, alarmManager)

    if (!notificationSettings.anyEnabled) return

    val specs = NotificationPlanner.build7DaySchedule(
      prayerSettings = prayerSettings,
      notificationSettings = notificationSettings,
      nowMillis = nowMillis,
    )

    val canExact = AzkarNotificationManager.canScheduleExactAlarms(context)
    for (spec in specs) {
      scheduleSingle(context, alarmManager, spec, canExact)
    }
  }

  private fun cancelAllScheduledAlarms(context: Context, alarmManager: AlarmManager) {
    val baseIntent = Intent(context, AzkarAlarmReceiver::class.java)
    val flags = PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
    for (offset in 0 until NotificationPlanner.TOTAL_SLOTS) {
      val code = NotificationPlanner.BASE_REQUEST_CODE + offset
      val existing = PendingIntent.getBroadcast(context, code, baseIntent, flags)
      if (existing != null) {
        alarmManager.cancel(existing)
        existing.cancel()
      }
    }
  }

  private fun scheduleSingle(
    context: Context,
    alarmManager: AlarmManager,
    spec: ScheduledNotificationSpec,
    useExact: Boolean,
  ) {
    val intent = Intent(context, AzkarAlarmReceiver::class.java).apply {
      putExtra(EXTRA_TYPE_ID, spec.type.id)
      putExtra(EXTRA_TITLE, spec.title)
      putExtra(EXTRA_BODY, spec.body)
      putExtra(EXTRA_NOTIF_ID, spec.requestCode)
      putExtra(EXTRA_TARGET_TAB, spec.targetTab)
      if (!spec.targetCategoryId.isNullOrBlank()) {
        putExtra(EXTRA_TARGET_CATEGORY_ID, spec.targetCategoryId)
      }
    }

    val pendingIntent = PendingIntent.getBroadcast(
      context,
      spec.requestCode,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    try {
      if (useExact) {
        AlarmManagerCompat.setExactAndAllowWhileIdle(
          alarmManager,
          AlarmManager.RTC_WAKEUP,
          spec.triggerAtMillis,
          pendingIntent,
        )
      } else {
        AlarmManagerCompat.setAndAllowWhileIdle(
          alarmManager,
          AlarmManager.RTC_WAKEUP,
          spec.triggerAtMillis,
          pendingIntent,
        )
      }
    } catch (_: SecurityException) {
      // Fallback to inexact idle-allowed alarm if exact permission revoked concurrently
      try {
        AlarmManagerCompat.setAndAllowWhileIdle(
          alarmManager,
          AlarmManager.RTC_WAKEUP,
          spec.triggerAtMillis,
          pendingIntent,
        )
      } catch (_: Exception) {
        // Never crash if alarm slots are unavailable
      }
    } catch (_: Exception) {
      // Guard against OEM alarm restrictions
    }
  }
}
