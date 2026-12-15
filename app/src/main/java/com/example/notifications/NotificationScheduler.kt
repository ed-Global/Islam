package com.example.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.example.model.NotificationSettings
import com.example.model.PrayerSettings
import com.example.model.ScheduledNotificationSpec
import com.example.util.NotificationPlanner

object NotificationScheduler {

  const val ACTION_TRIGGER_AZKARI_ALARM = "com.aistudio.azkari.action.TRIGGER_ALARM"
  const val EXTRA_TYPE_ID = "extra_type_id"
  const val EXTRA_TITLE = "extra_title"
  const val EXTRA_BODY = "extra_body"
  const val EXTRA_NOTIF_ID = "extra_notif_id"
  const val EXTRA_TARGET_TAB = "extra_target_tab"
  const val EXTRA_TARGET_CATEGORY_ID = "extra_target_category_id"
  const val EXTRA_TARGET_CYCLE_KEY = "extra_target_cycle_key"
  const val EXTRA_PRAYER_ID = "extra_prayer_id"

  @Synchronized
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

    for (spec in specs) {
      scheduleSingle(
        context = context,
        alarmManager = alarmManager,
        spec = spec,
        exactAlarmEnabled = notificationSettings.exactAlarmEnabled,
      )
    }
  }

  private fun cancelAllScheduledAlarms(context: Context, alarmManager: AlarmManager) {
    val baseIntent = Intent(context, AzkarAlarmReceiver::class.java).apply {
      action = ACTION_TRIGGER_AZKARI_ALARM
      setPackage(context.packageName)
    }
    val legacyIntent = Intent(context, AzkarAlarmReceiver::class.java)
    val flags = PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
    for (offset in 0 until NotificationPlanner.TOTAL_SLOTS) {
      val code = NotificationPlanner.BASE_REQUEST_CODE + offset
      PendingIntent.getBroadcast(context, code, baseIntent, flags)?.let { existing ->
        alarmManager.cancel(existing)
        existing.cancel()
      }
      PendingIntent.getBroadcast(context, code, legacyIntent, flags)?.let { legacyExisting ->
        alarmManager.cancel(legacyExisting)
        legacyExisting.cancel()
      }
    }
  }

  private fun scheduleSingle(
    context: Context,
    alarmManager: AlarmManager,
    spec: ScheduledNotificationSpec,
    exactAlarmEnabled: Boolean,
  ) {
    val intent = Intent(context, AzkarAlarmReceiver::class.java).apply {
      action = ACTION_TRIGGER_AZKARI_ALARM
      setPackage(context.packageName)
      putExtra(EXTRA_TYPE_ID, spec.type.id)
      putExtra(EXTRA_TITLE, spec.title)
      putExtra(EXTRA_BODY, spec.body)
      putExtra(EXTRA_NOTIF_ID, spec.requestCode)
      putExtra(EXTRA_TARGET_TAB, spec.targetTab)
      if (!spec.targetCategoryId.isNullOrBlank()) {
        putExtra(EXTRA_TARGET_CATEGORY_ID, spec.targetCategoryId)
      }
      if (!spec.targetCycleKey.isNullOrBlank()) {
        putExtra(EXTRA_TARGET_CYCLE_KEY, spec.targetCycleKey)
      }
      if (spec.targetPrayerId != null) {
        putExtra(EXTRA_PRAYER_ID, spec.targetPrayerId.id)
      }
    }

    val pendingIntent = PendingIntent.getBroadcast(
      context,
      spec.requestCode,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    scheduleAlarmWithExactCheck(
      triggerAtMillis = spec.triggerAtMillis,
      exactAlarmEnabled = exactAlarmEnabled,
      canScheduleExact = { AzkarNotificationManager.canScheduleExactAlarms(context) },
      scheduleExact = { triggerAt ->
        alarmManager.setExactAndAllowWhileIdle(
          AlarmManager.RTC_WAKEUP,
          triggerAt,
          pendingIntent,
        )
      },
      scheduleFallback = { triggerAt ->
        alarmManager.setAndAllowWhileIdle(
          AlarmManager.RTC_WAKEUP,
          triggerAt,
          pendingIntent,
        )
      },
    )
  }

  internal fun scheduleAlarmWithExactCheck(
    triggerAtMillis: Long,
    exactAlarmEnabled: Boolean = false,
    canScheduleExact: () -> Boolean,
    scheduleExact: (Long) -> Unit,
    scheduleFallback: (Long) -> Unit,
  ): Boolean {
    return try {
      if (exactAlarmEnabled && canScheduleExact()) {
        scheduleExact(triggerAtMillis)
        true
      } else {
        scheduleFallback(triggerAtMillis)
        false
      }
    } catch (_: SecurityException) {
      try {
        scheduleFallback(triggerAtMillis)
      } catch (_: Exception) {
        // Never crash if alarm slots are unavailable
      }
      false
    } catch (_: Exception) {
      // Guard against OEM alarm restrictions
      false
    }
  }
}
