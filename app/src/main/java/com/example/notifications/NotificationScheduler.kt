package com.example.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.example.MainActivity
import com.example.model.NotificationSettings
import com.example.model.NotificationType
import com.example.model.PrayerSettings
import com.example.model.ScheduledNotificationSpec
import com.example.security.IntentSecurityHelper
import com.example.util.NotificationPlanner

object NotificationScheduler {

  private const val PREFS_NAME = "azkari_alarm_scheduler_prefs"
  private const val KEY_LEGACY_ALARMS_CLEARED = "legacy_alarms_cleared_v1"
  private const val ALARM_CLOCK_SHOW_REQUEST_CODE = 8899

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
    AzkarNotificationManager.createChannels(context, notificationSettings.adhanSound)
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return

    cancelAllScheduledAlarms(context, alarmManager)

    if (!notificationSettings.anyEnabled) return

    val specs = NotificationPlanner.build7DaySchedule(
      prayerSettings = prayerSettings,
      notificationSettings = notificationSettings,
      nowMillis = nowMillis,
    )

    val showPendingIntent = buildAlarmClockShowIntent(context)
    for (spec in specs) {
      scheduleSingle(
        context = context,
        alarmManager = alarmManager,
        spec = spec,
        exactAlarmEnabled = notificationSettings.exactAlarmEnabled,
        showPendingIntent = showPendingIntent,
      )
    }
  }

  private fun buildAlarmClockShowIntent(context: Context): PendingIntent {
    val targetTab = "PRAYER_TIMES"
    val authTag = IntentSecurityHelper.getCachedInstallSecret()?.let { secret ->
      IntentSecurityHelper.signNavigationPayload(
        secretToken = secret,
        targetTab = targetTab,
        targetCategoryId = null,
        targetCycleKey = null,
      )
    }
    val showIntent = Intent(context, MainActivity::class.java).apply {
      action = IntentSecurityHelper.ACTION_OPEN_NOTIFICATION
      setPackage(context.packageName)
      flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
      putExtra(AzkarNotificationManager.EXTRA_TARGET_TAB, targetTab)
      if (!authTag.isNullOrBlank()) {
        putExtra(IntentSecurityHelper.EXTRA_INTENT_AUTH_TAG, authTag)
      }
    }
    return PendingIntent.getActivity(
      context,
      ALARM_CLOCK_SHOW_REQUEST_CODE,
      showIntent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
  }

  private fun cancelAllScheduledAlarms(context: Context, alarmManager: AlarmManager) {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val shouldClearLegacy = !prefs.getBoolean(KEY_LEGACY_ALARMS_CLEARED, false)

    val baseIntent = Intent(context, AzkarAlarmReceiver::class.java).apply {
      action = ACTION_TRIGGER_AZKARI_ALARM
      setPackage(context.packageName)
    }
    val legacyIntent = if (shouldClearLegacy) {
      Intent(context, AzkarAlarmReceiver::class.java)
    } else {
      null
    }
    val flags = PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
    for (offset in 0 until NotificationPlanner.TOTAL_SLOTS) {
      val code = NotificationPlanner.BASE_REQUEST_CODE + offset
      PendingIntent.getBroadcast(context, code, baseIntent, flags)?.let { existing ->
        alarmManager.cancel(existing)
        existing.cancel()
      }
      if (legacyIntent != null) {
        PendingIntent.getBroadcast(context, code, legacyIntent, flags)?.let { legacyExisting ->
          alarmManager.cancel(legacyExisting)
          legacyExisting.cancel()
        }
      }
    }
    if (shouldClearLegacy) {
      prefs.edit().putBoolean(KEY_LEGACY_ALARMS_CLEARED, true).apply()
    }
  }

  private fun scheduleSingle(
    context: Context,
    alarmManager: AlarmManager,
    spec: ScheduledNotificationSpec,
    exactAlarmEnabled: Boolean,
    showPendingIntent: PendingIntent,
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

    val useAlarmClock = shouldUseAlarmClock(spec.type)
    scheduleAlarmWithExactCheck(
      triggerAtMillis = spec.triggerAtMillis,
      exactAlarmEnabled = exactAlarmEnabled,
      canScheduleExact = { AzkarNotificationManager.canScheduleExactAlarms(context) },
      scheduleExact = { triggerAt ->
        if (useAlarmClock) {
          alarmManager.setAlarmClock(
            AlarmManager.AlarmClockInfo(triggerAt, showPendingIntent),
            pendingIntent,
          )
        } else {
          alarmManager.setExactAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            triggerAt,
            pendingIntent,
          )
        }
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

  internal fun shouldUseAlarmClock(type: NotificationType): Boolean {
    return type == NotificationType.ADHAN ||
      type == NotificationType.PRE_PRAYER ||
      type == NotificationType.IQAMA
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
