package com.example.audio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.IBinder
import android.view.KeyEvent
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.model.AudioPlayerUiState

/**
 * Foreground media playback service using Android platform MediaSession and Notification.MediaStyle.
 * Zero external libraries added. Uses a brand-new silent low-importance notification channel so
 * existing prayer/adhkar notification channels remain completely untouched.
 */
class QuranPlaybackService : Service(), QuranPlaybackServiceBridge {

  private var mediaSession: MediaSession? = null
  private var isForegroundStarted = false

  override fun onCreate() {
    super.onCreate()
    ensureSilentPlaybackChannel()
    mediaSession = MediaSession(this, "AzkariQuranPlayback").apply {
      setCallback(
        object : MediaSession.Callback() {
          override fun onPlay() {
            QuranAudioControllerHolder.activeController?.resumePlayback()
          }

          override fun onPause() {
            QuranAudioControllerHolder.activeController?.pausePlayback()
          }

          override fun onStop() {
            QuranAudioControllerHolder.activeController?.stopPlayback()
            stopServiceGracefully()
          }

          override fun onSkipToNext() {
            QuranAudioControllerHolder.activeController?.playNextSurah(manual = true)
          }

          override fun onSkipToPrevious() {
            QuranAudioControllerHolder.activeController?.playPreviousSurah()
          }

          override fun onSeekTo(pos: Long) {
            QuranAudioControllerHolder.activeController?.seekTo(pos)
          }

          override fun onMediaButtonEvent(mediaButtonIntent: Intent): Boolean {
            val keyEvent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
              mediaButtonIntent.getParcelableExtra(Intent.EXTRA_KEY_EVENT, KeyEvent::class.java)
            } else {
              @Suppress("DEPRECATION")
              mediaButtonIntent.getParcelableExtra(Intent.EXTRA_KEY_EVENT)
            }
            if (keyEvent == null || keyEvent.action != KeyEvent.ACTION_DOWN) {
              return super.onMediaButtonEvent(mediaButtonIntent)
            }
            val controller = QuranAudioControllerHolder.activeController
              ?: return super.onMediaButtonEvent(mediaButtonIntent)
            val command = QuranAudioLogic.resolveMediaButtonCommand(keyEvent.keyCode)
              ?: return super.onMediaButtonEvent(mediaButtonIntent)
            when (command) {
              QuranAudioLogic.MediaButtonCommand.PLAY -> controller.resumePlayback()
              QuranAudioLogic.MediaButtonCommand.PAUSE -> controller.pausePlayback()
              QuranAudioLogic.MediaButtonCommand.PLAY_PAUSE -> {
                if (controller.uiState.value.isPlaying) {
                  controller.pausePlayback()
                } else {
                  controller.resumePlayback()
                }
              }
              QuranAudioLogic.MediaButtonCommand.NEXT -> controller.playNextSurah(manual = true)
              QuranAudioLogic.MediaButtonCommand.PREVIOUS -> controller.playPreviousSurah()
              QuranAudioLogic.MediaButtonCommand.STOP -> {
                controller.persistLastListenNow()
                controller.stopPlayback()
                stopServiceGracefully()
              }
            }
            return true
          }
        },
      )
      isActive = true
    }
    QuranAudioControllerHolder.activeController?.attachServiceBridge(this)
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    val controller = QuranAudioControllerHolder.activeController
    if (controller == null) {
      stopServiceGracefully()
      return START_NOT_STICKY
    }

    when (intent?.action) {
      ACTION_PLAY_PAUSE -> {
        if (controller.uiState.value.isPlaying) {
          controller.pausePlayback()
        } else {
          controller.resumePlayback()
        }
      }
      ACTION_PREV -> controller.playPreviousSurah()
      ACTION_NEXT -> controller.playNextSurah(manual = true)
      ACTION_STOP -> {
        controller.persistLastListenNow()
        controller.stopPlayback()
        stopServiceGracefully()
        return START_NOT_STICKY
      }
      else -> {
        val state = controller.uiState.value
        if (state.activeSurahId == null) {
          stopServiceGracefully()
          return START_NOT_STICKY
        }
        startOrUpdateNotification(state)
      }
    }
    return START_NOT_STICKY
  }

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onTaskRemoved(rootIntent: Intent?) {
    val controller = QuranAudioControllerHolder.activeController
    if (controller != null) {
      val state = controller.uiState.value
      val shouldStop = QuranAudioLogic.shouldStopPlaybackOnTaskRemoved(
        isPlaying = state.isPlaying,
        isBuffering = state.isBuffering,
        hasPreparedSession = state.activeSurahId != null,
        sleepTimerExpired = false,
      )
      if (shouldStop) {
        controller.stopAndReleaseForTaskRemoval()
      } else {
        controller.persistLastListenNow()
      }
    }
    stopServiceGracefully()
    super.onTaskRemoved(rootIntent)
  }

  override fun onPlaybackStateChanged(state: AudioPlayerUiState) {
    if (state.activeSurahId == null) {
      stopServiceGracefully()
      return
    }
    startOrUpdateNotification(state)
  }

  override fun onRequestStopService() {
    stopServiceGracefully()
  }

  private fun startOrUpdateNotification(state: AudioPlayerUiState) {
    updateMediaSession(state)
    val notification = buildMediaNotification(state)
    val pinAsForeground = QuranAudioLogic.shouldKeepForegroundNotificationPinned(
      isPlaying = state.isPlaying,
      isBuffering = state.isBuffering,
    )

    if (pinAsForeground) {
      if (!isForegroundStarted) {
        try {
          val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
          } else {
            0
          }
          ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
          isForegroundStarted = true
        } catch (_: Exception) {
          // On Android 14+ if system rejects FGS start, keep audio playing safely without crashing
          isForegroundStarted = false
        }
      } else if (canPostNotifications()) {
        runCatching {
          val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
          nm?.notify(NOTIFICATION_ID, notification)
        }
      }
    } else {
      if (isForegroundStarted) {
        runCatching {
          ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_DETACH)
        }
        isForegroundStarted = false
      }
      if (canPostNotifications()) {
        runCatching {
          val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
          nm?.notify(NOTIFICATION_ID, notification)
        }
      }
    }
  }

  private fun canPostNotifications(): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      ContextCompat.checkSelfPermission(
        this,
        android.Manifest.permission.POST_NOTIFICATIONS,
      ) == PackageManager.PERMISSION_GRANTED
    } else {
      true
    }
  }

  private fun updateMediaSession(state: AudioPlayerUiState) {
    val session = mediaSession ?: return
    val surahTitle = if (state.activeSurahNameAr.isNotBlank()) {
      "سورة ${state.activeSurahNameAr}"
    } else {
      "تلاوة القرآن الكريم"
    }
    val reciterSubtitle = state.activeReciterName.ifBlank {
      state.selectedReciter()?.reciterName ?: "أذكاري"
    }
    val metadata = MediaMetadata.Builder()
      .putString(MediaMetadata.METADATA_KEY_TITLE, surahTitle)
      .putString(MediaMetadata.METADATA_KEY_ARTIST, reciterSubtitle)
      .putLong(MediaMetadata.METADATA_KEY_DURATION, state.durationMs.coerceAtLeast(0L))
      .build()
    session.setMetadata(metadata)

    val pbState = when {
      state.isBuffering -> PlaybackState.STATE_BUFFERING
      state.isPlaying -> PlaybackState.STATE_PLAYING
      else -> PlaybackState.STATE_PAUSED
    }
    val actions = PlaybackState.ACTION_PLAY or
      PlaybackState.ACTION_PAUSE or
      PlaybackState.ACTION_PLAY_PAUSE or
      PlaybackState.ACTION_STOP or
      PlaybackState.ACTION_SKIP_TO_PREVIOUS or
      PlaybackState.ACTION_SKIP_TO_NEXT or
      PlaybackState.ACTION_SEEK_TO
    session.setPlaybackState(
      PlaybackState.Builder()
        .setActions(actions)
        .setState(pbState, state.currentPositionMs.coerceAtLeast(0L), state.playbackSpeed)
        .build(),
    )
  }

  private fun buildMediaNotification(state: AudioPlayerUiState): Notification {
    val openAppIntent = Intent(this, MainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    val contentPendingIntent = PendingIntent.getActivity(
      this,
      100,
      openAppIntent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    val prevPending = serviceActionPendingIntent(ACTION_PREV, 101)
    val playPausePending = serviceActionPendingIntent(ACTION_PLAY_PAUSE, 102)
    val nextPending = serviceActionPendingIntent(ACTION_NEXT, 103)
    val stopPending = serviceActionPendingIntent(ACTION_STOP, 104)

    val title = if (state.activeSurahNameAr.isNotBlank()) {
      "سورة ${state.activeSurahNameAr}"
    } else {
      "تلاوة القرآن الكريم"
    }
    val text = buildString {
      val reciter = state.activeReciterName.ifBlank {
        state.selectedReciter()?.reciterName.orEmpty()
      }
      if (reciter.isNotBlank()) append(reciter)
      if (state.activeAyahId != null) {
        if (isNotEmpty()) append(" • ")
        append("آية ${state.activeAyahId}")
      }
    }.ifBlank { "أذكاري" }

    val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      Notification.Builder(this, CHANNEL_ID)
    } else {
      @Suppress("DEPRECATION")
      Notification.Builder(this)
    }

    val mediaStyle = Notification.MediaStyle()
      .setMediaSession(mediaSession?.sessionToken)
      .setShowActionsInCompactView(0, 1, 2)

    val playPauseIcon = if (state.isPlaying) {
      android.R.drawable.ic_media_pause
    } else {
      android.R.drawable.ic_media_play
    }
    val playPauseLabel = if (state.isPlaying) "إيقاف مؤقت" else "تشغيل"

    return builder
      .setSmallIcon(android.R.drawable.ic_media_play)
      .setContentTitle(title)
      .setContentText(text)
      .setContentIntent(contentPendingIntent)
      .setDeleteIntent(stopPending)
      .setOngoing(state.isPlaying)
      .setOnlyAlertOnce(true)
      .setVisibility(Notification.VISIBILITY_PUBLIC)
      .setStyle(mediaStyle)
      .addAction(
        Notification.Action.Builder(
          Icon.createWithResource(this, android.R.drawable.ic_media_previous),
          "السورة السابقة",
          prevPending,
        ).build(),
      )
      .addAction(
        Notification.Action.Builder(
          Icon.createWithResource(this, playPauseIcon),
          playPauseLabel,
          playPausePending,
        ).build(),
      )
      .addAction(
        Notification.Action.Builder(
          Icon.createWithResource(this, android.R.drawable.ic_media_next),
          "السورة التالية",
          nextPending,
        ).build(),
      )
      .addAction(
        Notification.Action.Builder(
          Icon.createWithResource(this, android.R.drawable.ic_menu_close_clear_cancel),
          "إيقاف",
          stopPending,
        ).build(),
      )
      .build()
  }

  private fun serviceActionPendingIntent(action: String, requestCode: Int): PendingIntent {
    val intent = Intent(this, QuranPlaybackService::class.java).apply {
      this.action = action
    }
    return PendingIntent.getService(
      this,
      requestCode,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
  }

  private fun ensureSilentPlaybackChannel() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
      if (nm.getNotificationChannel(CHANNEL_ID) != null) return
      val channel = NotificationChannel(
        CHANNEL_ID,
        "تشغيل القرآن في الخلفية",
        NotificationManager.IMPORTANCE_LOW,
      ).apply {
        description = "عنصر تحكم صامت لتشغيل التلاوة في الخلفية وشاشة القفل"
        setSound(null, null)
        enableVibration(false)
        setShowBadge(false)
      }
      nm.createNotificationChannel(channel)
    }
  }

  private fun stopServiceGracefully() {
    QuranAudioControllerHolder.activeController?.attachServiceBridge(null)
    if (isForegroundStarted) {
      runCatching {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
      }
      isForegroundStarted = false
    }
    runCatching {
      val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
      nm?.cancel(NOTIFICATION_ID)
    }
    mediaSession?.let {
      runCatching { it.isActive = false }
      runCatching { it.release() }
    }
    mediaSession = null
    stopSelf()
  }

  override fun onDestroy() {
    QuranAudioControllerHolder.activeController?.let { controller ->
      controller.persistLastListenNow()
      controller.attachServiceBridge(null)
    }
    runCatching {
      val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
      nm?.cancel(NOTIFICATION_ID)
    }
    mediaSession?.let {
      runCatching { it.isActive = false }
      runCatching { it.release() }
    }
    mediaSession = null
    super.onDestroy()
  }

  companion object {
    const val CHANNEL_ID = "quran_audio_playback_silent"
    const val NOTIFICATION_ID = 4201
    const val ACTION_START_OR_UPDATE = "com.example.audio.action.START_OR_UPDATE"
    const val ACTION_PLAY_PAUSE = "com.example.audio.action.PLAY_PAUSE"
    const val ACTION_PREV = "com.example.audio.action.PREV"
    const val ACTION_NEXT = "com.example.audio.action.NEXT"
    const val ACTION_STOP = "com.example.audio.action.STOP"
  }
}
