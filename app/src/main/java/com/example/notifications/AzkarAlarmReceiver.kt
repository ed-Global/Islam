package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import com.example.audio.QuranDownloadQueueManager
import com.example.audio.QuranDownloadService
import com.example.audio.QuranPlaybackService
import com.example.data.AdhkarRepository
import com.example.data.QuranAudioRepository
import com.example.model.AdhanPlaybackMode
import com.example.model.NotificationSoundOption
import com.example.model.NotificationType
import com.example.model.PrayerId
import com.example.security.BackupIntegrityHelper
import com.example.security.IntentSecurityHelper
import com.example.update.AppUpdateManager
import com.example.update.UpdateConfig
import com.example.update.UpdateNotificationAndScheduler
import com.example.widgets.PrayerWidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class AzkarAlarmReceiver : BroadcastReceiver() {

  override fun onReceive(context: Context, intent: Intent) {
    if (intent.action == QuranDownloadService.ACTION_RESUME_DOWNLOAD_AFTER_TIMEOUT) {
      val appContext = context.applicationContext
      val pendingResult = goAsync()
      CoroutineScope(Dispatchers.IO).launch {
        try {
          QuranDownloadQueueManager.resumeAfterTimeout(appContext)
        } catch (_: Exception) {
          // Never crash when resuming download in background
        } finally {
          pendingResult.finish()
        }
      }
      return
    }
    if (
      intent.action != null &&
      intent.action != NotificationScheduler.ACTION_TRIGGER_AZKARI_ALARM
    ) {
      return
    }
    val typeId = intent.getStringExtra(NotificationScheduler.EXTRA_TYPE_ID) ?: return
    if (typeId == UpdateConfig.TYPE_UPDATE_CHECK) {
      handleDailyUpdateCheckAlarm(context.applicationContext)
      return
    }
    val type = NotificationType.fromId(typeId) ?: return
    val rawTitle = intent.getStringExtra(NotificationScheduler.EXTRA_TITLE) ?: type.titleAr
    val rawBody = intent.getStringExtra(NotificationScheduler.EXTRA_BODY) ?: type.channelDescAr
    val title = BackupIntegrityHelper.sanitizeSingleLineText(rawTitle, 140).ifBlank { type.titleAr }
    val body = BackupIntegrityHelper.sanitizeSingleLineText(rawBody, 400).ifBlank { type.channelDescAr }
    val notifId = intent.getIntExtra(NotificationScheduler.EXTRA_NOTIF_ID, 2000)
      .coerceIn(1000, 99_999)
    val rawTab = intent.getStringExtra(NotificationScheduler.EXTRA_TARGET_TAB) ?: "HOME"
    val targetTab = rawTab.takeIf { it in IntentSecurityHelper.ALLOWED_NOTIFICATION_TABS } ?: "HOME"
    val targetCategoryId = intent.getStringExtra(NotificationScheduler.EXTRA_TARGET_CATEGORY_ID)
      ?.takeIf { it.isNotBlank() && it.length <= 64 }
    val targetCycleKey = intent.getStringExtra(NotificationScheduler.EXTRA_TARGET_CYCLE_KEY)
      ?.takeIf { BackupIntegrityHelper.isValidCycleKey(it) }
    val prayerId = intent.getStringExtra(NotificationScheduler.EXTRA_PRAYER_ID)?.let { raw ->
      PrayerId.entries.firstOrNull { it.id == raw }
    }

    val appContext = context.applicationContext
    val wakeLock = acquireTimedWakeLock(appContext, "azkari:alarm_receiver")
    val pendingResult = goAsync()

    CoroutineScope(Dispatchers.IO).launch {
      var notificationAttempted = false
      try {
        val repo = AdhkarRepository(appContext)
        if (IntentSecurityHelper.getCachedInstallSecret() == null) {
          repo.ensureInternalIntentSecret()
        }
        val prayerSettings = repo.prayerSettingsFlow.first()
        val notificationSettings = repo.notificationSettingsFlow.first()

        if (notificationSettings.isEnabledFor(type, prayerId)) {
          notificationAttempted = true
          val shouldPlayFullAdhan = type == NotificationType.ADHAN &&
            notificationSettings.adhanPlaybackMode == AdhanPlaybackMode.FULL_ADHAN_AUDIO
          val fallbackSound = if (shouldPlayFullAdhan) {
            AzkarNotificationManager.resolveFallbackAdhanSound(notificationSettings.adhanSound)
          } else {
            notificationSettings.adhanSound
          }
          val startedFullAdhan = if (shouldPlayFullAdhan) {
            QuranPlaybackService.startFullAdhan(
              context = appContext,
              title = title,
              muezzinId = notificationSettings.selectedMuezzinId,
              fallbackBody = body,
              fallbackNotifId = notifId,
              fallbackSound = fallbackSound,
              fallbackTargetTab = targetTab,
              fallbackCategoryId = targetCategoryId,
              fallbackCycleKey = targetCycleKey,
            )
          } else {
            false
          }
          if (!startedFullAdhan) {
            AzkarNotificationManager.showNotification(
              context = appContext,
              type = type,
              title = title,
              body = body,
              notificationId = notifId,
              targetTab = targetTab,
              targetCategoryId = targetCategoryId,
              targetCycleKey = targetCycleKey,
              adhanSound = fallbackSound,
            )
          }
        }

        // Keep the rolling 7-day alarm window and home-screen widgets up to date
        try {
          val now = System.currentTimeMillis()
          PrayerWidgetUpdater.updateAllWidgets(appContext, prayerSettings, now)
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
            adhanSound = if (type == NotificationType.ADHAN) {
              NotificationSoundOption.ADHAN_SHORT
            } else {
              NotificationSoundOption.DEFAULT
            },
          )
        }
      } finally {
        releaseWakeLockSafely(wakeLock)
        pendingResult.finish()
      }
    }
  }

  private fun handleDailyUpdateCheckAlarm(appContext: Context) {
    val wakeLock = acquireTimedWakeLock(appContext, "azkari:update_check")
    val pendingResult = goAsync()
    CoroutineScope(Dispatchers.IO).launch {
      try {
        withTimeoutOrNull(UpdateConfig.DAILY_ALARM_TOTAL_TIMEOUT_MS) {
          val repo = AdhkarRepository(appContext)
          if (IntentSecurityHelper.getCachedInstallSecret() == null) {
            repo.ensureInternalIntentSecret()
          }
          val audioRepo = QuranAudioRepository(appContext)
          val offlineEnabled = runCatching {
            audioRepo.preferencesFlow.first().offlineModeEnabled
          }.getOrDefault(false)
          val networkAvailable = audioRepo.isNetworkAvailable()
          val updateManager = AppUpdateManager(appContext)
          val foundRelease = updateManager.checkFromDailyAlarm(
            isOfflineMode = offlineEnabled,
            isNetworkAvailable = networkAvailable,
            totalTimeoutMs = UpdateConfig.DAILY_ALARM_TOTAL_TIMEOUT_MS,
          )
          updateManager.maybeShowUpdateNotification(foundRelease)
        }
      } catch (_: Exception) {
        // Silently ignore background update check errors
      } finally {
        runCatching {
          UpdateNotificationAndScheduler.ensureDailyUpdateCheckScheduled(
            context = appContext,
            forceNextDay = true,
          )
        }
        releaseWakeLockSafely(wakeLock)
        pendingResult.finish()
      }
    }
  }

  private fun acquireTimedWakeLock(context: Context, tag: String): PowerManager.WakeLock? {
    return try {
      val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return null
      pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, tag).apply {
        setReferenceCounted(false)
        acquire(WAKE_LOCK_TIMEOUT_MS)
      }
    } catch (_: Exception) {
      null
    }
  }

  private fun releaseWakeLockSafely(wakeLock: PowerManager.WakeLock?) {
    try {
      if (wakeLock?.isHeld == true) {
        wakeLock.release()
      }
    } catch (_: Exception) {
      // Ignore already-released wake lock
    }
  }

  companion object {
    private const val WAKE_LOCK_TIMEOUT_MS = 10_000L
  }
}
