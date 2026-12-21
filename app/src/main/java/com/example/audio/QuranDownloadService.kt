package com.example.audio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import com.example.MainActivity
import com.example.model.FullDownloadQueueState
import com.example.model.FullDownloadStatus

/**
 * Foreground dataSync service that keeps full-Quran downloads alive in the background
 * using a brand-new silent low-importance notification channel.
 * Continues safely without crashing even when POST_NOTIFICATIONS is denied.
 */
class QuranDownloadService : Service() {

  private var isForegroundStarted = false

  override fun onCreate() {
    super.onCreate()
    ensureSilentDownloadChannel()
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    when (intent?.action) {
      ACTION_PAUSE -> {
        QuranDownloadQueueManager.pause()
        stopGracefully()
        return START_NOT_STICKY
      }
      ACTION_RESUME -> {
        QuranDownloadQueueManager.resume()
      }
      ACTION_CANCEL -> {
        QuranDownloadQueueManager.cancel()
        stopGracefully()
        return START_NOT_STICKY
      }
    }

    val state = QuranDownloadQueueManager.queueState.value
    if (state.status != FullDownloadStatus.RUNNING) {
      stopGracefully()
      return START_NOT_STICKY
    }

    val notification = buildNotification(state)
    try {
      if (!isForegroundStarted) {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
          ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        } else {
          0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
        isForegroundStarted = true
      } else {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        nm?.notify(NOTIFICATION_ID, notification)
      }
    } catch (_: Exception) {
      // Never crash if OS rejects foreground promotion or POST_NOTIFICATIONS is denied
    }
    return START_NOT_STICKY
  }

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onTimeout(startId: Int, fgsType: Int) {
    try {
      QuranDownloadQueueManager.pauseForSystemTimeout(applicationContext)
    } catch (_: Exception) {
      // Never crash during system timeout callback
    }
    stopGracefully()
  }

  override fun onDestroy() {
    isForegroundStarted = false
    super.onDestroy()
  }

  private fun stopGracefully() {
    try {
      ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
    } catch (_: Exception) {
      // Safe guard
    }
    isForegroundStarted = false
    stopSelf()
  }

  private fun ensureSilentDownloadChannel() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
      if (nm.getNotificationChannel(CHANNEL_ID) != null) return
      val channel = NotificationChannel(
        CHANNEL_ID,
        "تنزيل التلاوات الصوتية",
        NotificationManager.IMPORTANCE_LOW,
      ).apply {
        description = "إشعار صامت لتقدم تنزيل المصحف الصوتي في الخلفية"
        setShowBadge(false)
        setSound(null, null)
        enableVibration(false)
        enableLights(false)
      }
      nm.createNotificationChannel(channel)
    }
  }

  private fun buildNotification(state: FullDownloadQueueState): Notification {
    val openIntent = Intent(this, MainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    val openPending = PendingIntent.getActivity(
      this,
      REQ_OPEN,
      openIntent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    val pauseIntent = Intent(this, QuranDownloadService::class.java).apply { action = ACTION_PAUSE }
    val pausePending = PendingIntent.getService(
      this,
      REQ_PAUSE,
      pauseIntent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    val cancelIntent = Intent(this, QuranDownloadService::class.java).apply { action = ACTION_CANCEL }
    val cancelPending = PendingIntent.getService(
      this,
      REQ_CANCEL,
      cancelIntent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    val sizeText = QuranDownloadLogic.formatMegabytesAr(state.downloadedBytes)
    val contentText = "${state.completedCount} من ${state.totalSurahs} سورة • $sizeText"
    val progressPct = (state.overallProgressFraction * 100f).toInt().coerceIn(0, 100)

    val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      Notification.Builder(this, CHANNEL_ID)
    } else {
      @Suppress("DEPRECATION")
      Notification.Builder(this)
    }

    return builder
      .setSmallIcon(android.R.drawable.stat_sys_download)
      .setContentTitle("تنزيل القرآن كاملًا • ${state.reciterName}")
      .setContentText(contentText)
      .setProgress(100, progressPct, false)
      .setOngoing(true)
      .setOnlyAlertOnce(true)
      .setContentIntent(openPending)
      .addAction(
        Notification.Action.Builder(
          android.R.drawable.ic_media_pause,
          "إيقاف مؤقت",
          pausePending,
        ).build(),
      )
      .addAction(
        Notification.Action.Builder(
          android.R.drawable.ic_menu_close_clear_cancel,
          "إلغاء",
          cancelPending,
        ).build(),
      )
      .build()
  }

  companion object {
    const val CHANNEL_ID = "quran_audio_downloads_silent"
    const val NOTIFICATION_ID = 4102
    const val ACTION_START_OR_UPDATE = "com.example.audio.action.DL_START_UPDATE"
    const val ACTION_PAUSE = "com.example.audio.action.DL_PAUSE"
    const val ACTION_RESUME = "com.example.audio.action.DL_RESUME"
    const val ACTION_CANCEL = "com.example.audio.action.DL_CANCEL"
    const val ACTION_RESUME_DOWNLOAD_AFTER_TIMEOUT = "com.example.audio.action.DL_RESUME_AFTER_TIMEOUT"

    private const val REQ_OPEN = 4201
    private const val REQ_PAUSE = 4202
    private const val REQ_CANCEL = 4203
  }
}
