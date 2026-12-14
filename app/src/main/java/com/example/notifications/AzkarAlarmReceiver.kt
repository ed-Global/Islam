package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.AdhkarRepository
import com.example.model.NotificationType
import com.example.model.PrayerId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class AzkarAlarmReceiver : BroadcastReceiver() {

  override fun onReceive(context: Context, intent: Intent) {
    val typeId = intent.getStringExtra(NotificationScheduler.EXTRA_TYPE_ID) ?: return
    val type = NotificationType.fromId(typeId) ?: return
    val title = intent.getStringExtra(NotificationScheduler.EXTRA_TITLE) ?: type.titleAr
    val body = intent.getStringExtra(NotificationScheduler.EXTRA_BODY) ?: type.channelDescAr
    val notifId = intent.getIntExtra(NotificationScheduler.EXTRA_NOTIF_ID, 2000)
    val targetTab = intent.getStringExtra(NotificationScheduler.EXTRA_TARGET_TAB) ?: "HOME"
    val targetCategoryId = intent.getStringExtra(NotificationScheduler.EXTRA_TARGET_CATEGORY_ID)
    val targetCycleKey = intent.getStringExtra(NotificationScheduler.EXTRA_TARGET_CYCLE_KEY)
    val prayerId = intent.getStringExtra(NotificationScheduler.EXTRA_PRAYER_ID)?.let { raw ->
      PrayerId.entries.firstOrNull { it.id == raw }
    }

    val appContext = context.applicationContext
    val pendingResult = goAsync()

    CoroutineScope(Dispatchers.IO).launch {
      var notificationAttempted = false
      try {
        val repo = AdhkarRepository(appContext)
        val prayerSettings = repo.prayerSettingsFlow.first()
        val notificationSettings = repo.notificationSettingsFlow.first()

        if (notificationSettings.isEnabledFor(type, prayerId)) {
          notificationAttempted = true
          AzkarNotificationManager.showNotification(
            context = appContext,
            type = type,
            title = title,
            body = body,
            notificationId = notifId,
            targetTab = targetTab,
            targetCategoryId = targetCategoryId,
            targetCycleKey = targetCycleKey,
          )
        }

        // Keep the rolling 7-day alarm window topped up automatically
        try {
          val now = System.currentTimeMillis()
          NotificationScheduler.rescheduleAll(
            context = appContext,
            prayerSettings = prayerSettings,
            notificationSettings = notificationSettings,
            nowMillis = now,
          )
          repo.markScheduledState(now, repo.getPackageFirstInstallTimeMillis())
        } catch (_: Exception) {
          // Rescheduling failure should never trigger a duplicate notification
        }
      } catch (_: Exception) {
        if (!notificationAttempted) {
          AzkarNotificationManager.showNotification(
            context = appContext,
            type = type,
            title = title,
            body = body,
            notificationId = notifId,
            targetTab = targetTab,
            targetCategoryId = targetCategoryId,
            targetCycleKey = targetCycleKey,
          )
        }
      } finally {
        pendingResult.finish()
      }
    }
  }
}
