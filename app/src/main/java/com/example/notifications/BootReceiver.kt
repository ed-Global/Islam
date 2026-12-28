package com.example.notifications

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import com.example.data.AdhkarRepository
import com.example.security.IntentSecurityHelper
import com.example.widgets.PrayerWidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {

  override fun onReceive(context: Context, intent: Intent) {
    val action = intent.action ?: return
    val isExactAlarmStateChanged =
      Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        action == AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED
    val isSupported = action == Intent.ACTION_BOOT_COMPLETED ||
      action == Intent.ACTION_MY_PACKAGE_REPLACED ||
      action == Intent.ACTION_TIME_CHANGED ||
      action == Intent.ACTION_TIMEZONE_CHANGED ||
      isExactAlarmStateChanged

    if (!isSupported) return

    val appContext = context.applicationContext
    val wakeLock = try {
      val pm = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
      pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "azkari:boot_reschedule")?.apply {
        setReferenceCounted(false)
        acquire(WAKE_LOCK_TIMEOUT_MS)
      }
    } catch (_: Exception) {
      null
    }
    val pendingResult = goAsync()

    CoroutineScope(Dispatchers.IO).launch {
      try {
        val repo = AdhkarRepository(appContext)
        if (IntentSecurityHelper.getCachedInstallSecret() == null) {
          repo.ensureInternalIntentSecret()
        }
        val prayerSettings = repo.prayerSettingsFlow.first()
        var notificationSettings = repo.notificationSettingsFlow.first()
        if (isExactAlarmStateChanged) {
          val canExact = AzkarNotificationManager.canScheduleExactAlarms(appContext)
          val updated = when {
            !canExact && notificationSettings.exactAlarmEnabled -> {
              notificationSettings.copy(exactAlarmEnabled = false)
            }
            canExact && !notificationSettings.exactAlarmEnabled && !notificationSettings.exactAlarmUserDisabled -> {
              notificationSettings.copy(exactAlarmEnabled = true)
            }
            else -> notificationSettings
          }
          if (updated != notificationSettings) {
            repo.saveNotificationSettings(updated)
            notificationSettings = updated
          }
        }
        val now = System.currentTimeMillis()
        PrayerWidgetUpdater.updateAllWidgets(appContext, prayerSettings, now)
        NotificationScheduler.rescheduleAll(
          context = appContext,
          prayerSettings = prayerSettings,
          notificationSettings = notificationSettings,
          nowMillis = now,
        )
        repo.markScheduledState(now, repo.getPackageFirstInstallTimeMillis())
        runCatching {
          com.example.update.UpdateNotificationAndScheduler.ensureDailyUpdateCheckScheduled(appContext)
        }
        if (action == Intent.ACTION_BOOT_COMPLETED) {
          val audioRepo = com.example.data.QuranAudioRepository(appContext)
          val rawQueue = audioRepo.loadPersistedQueueJson()
          if (rawQueue.isNotBlank()) {
            val decoded = com.example.audio.QuranDownloadQueueManager.decodeQueueJson(rawQueue)
            if (decoded != null && decoded.status == com.example.model.FullDownloadStatus.RUNNING) {
              val paused = decoded.copy(
                status = com.example.model.FullDownloadStatus.PAUSED,
                currentSurahProgressMap = emptyMap(),
                messageAr = "توقف التنزيل عند إعادة تشغيل الجهاز — اضغط استئناف للمتابعة.",
                updatedAtMillis = System.currentTimeMillis(),
              )
              audioRepo.savePersistedQueueJson(com.example.audio.QuranDownloadQueueManager.encodeQueueJson(paused))
            }
          }
        }
      } catch (_: Exception) {
        // Safe guard
      } finally {
        try {
          if (wakeLock?.isHeld == true) {
            wakeLock.release()
          }
        } catch (_: Exception) {
          // Ignore already-released wake lock
        }
        pendingResult.finish()
      }
    }
  }

  companion object {
    private const val WAKE_LOCK_TIMEOUT_MS = 10_000L
  }
}
