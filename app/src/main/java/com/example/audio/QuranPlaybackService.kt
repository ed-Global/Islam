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
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import androidx.core.graphics.toColorInt
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.MediaPlayer
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.view.KeyEvent
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.AdhkarRepository
import com.example.model.AdhanMuezzinCatalog
import com.example.model.AppThemeId
import com.example.model.AudioPlayerUiState
import com.example.model.NotificationSoundOption
import com.example.model.NotificationType
import com.example.notifications.AdhanAudioManager
import com.example.notifications.AzkarNotificationManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch

/**
 * Foreground media playback service using Android platform MediaSession and Notification.MediaStyle.
 * Keeps the existing silent low-importance channel ID (`quran_audio_playback_silent`) untouched.
 * Renders Surah cover artwork asynchronously off the main thread and caches it in memory only.
 */
class QuranPlaybackService : Service(), QuranPlaybackServiceBridge {

  private var mediaSession: MediaSession? = null
  private var isForegroundStarted = false
  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
  private var artworkJob: Job? = null
  private var cachedArtworkKey: String? = null
  private var cachedArtworkBitmap: Bitmap? = null
  private var cachedThemeId: AppThemeId = AppThemeId.ISLAMIC_GREEN
  private var lastState: AudioPlayerUiState? = null
  private var adhanPlayer: MediaPlayer? = null
  private var adhanWakeLock: PowerManager.WakeLock? = null
  private var adhanAudioFocusRequest: AudioFocusRequest? = null
  private var isAdhanForegroundStarted = false
  private var isAdhanActive = false
  private var adhanUsingFallback = false
  private var currentAdhanTitle: String = "الأذان"
  private var currentAdhanMuezzinId: String = AdhanMuezzinCatalog.DEFAULT_ID
  private var currentAdhanFallbackBody: String = "حان الآن وقت الصلاة"
  private var currentAdhanFallbackNotifId: Int = ADHAN_FALLBACK_NOTIFICATION_ID
  private var currentAdhanFallbackSound: NotificationSoundOption = NotificationSoundOption.ADHAN_SHORT
  private var currentAdhanFallbackTab: String = "PRAYER_TIMES"
  private var currentAdhanFallbackCategoryId: String? = null
  private var currentAdhanFallbackCycleKey: String? = null

  private val adhanFocusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
    if (focusChange == AudioManager.AUDIOFOCUS_LOSS && isAdhanActive) {
      stopAdhanPlayback(stopServiceIfIdle = true)
    }
  }

  override fun onCreate() {
    super.onCreate()
    ensureSilentPlaybackChannel()
    ensureAdhanPlaybackChannel()

    // Read active theme colors locally (zero network) for colorized notification & cover artwork
    serviceScope.launch(Dispatchers.IO) {
      val repo = AdhkarRepository(applicationContext)
      val settings = runCatching { repo.settingsFlow.firstOrNull() }.getOrNull()
      if (settings != null) {
        cachedThemeId = settings.themeId
        lastState?.let { st ->
          if (st.activeSurahId != null) {
            requestArtworkAsync(st)
          }
        }
      }
    }

    mediaSession = MediaSession(this, "AzkariQuranPlayback").apply {
      setCallback(
        object : MediaSession.Callback() {
          override fun onPlay() {
            if (isAdhanActive) stopAdhanPlayback(stopServiceIfIdle = false)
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

          override fun onRewind() {
            QuranAudioControllerHolder.activeController?.seekRelative(-QuranMediaNotificationLogic.SEEK_STEP_MS)
          }

          override fun onFastForward() {
            QuranAudioControllerHolder.activeController?.seekRelative(QuranMediaNotificationLogic.SEEK_STEP_MS)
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
    when (intent?.action) {
      ACTION_START_ADHAN -> {
        val title = intent.getStringExtra(EXTRA_ADHAN_TITLE)?.takeIf { it.isNotBlank() } ?: "الأذان"
        val muezzinId = intent.getStringExtra(EXTRA_ADHAN_MUEZZIN_ID) ?: AdhanMuezzinCatalog.DEFAULT_ID
        val fallbackBody = intent.getStringExtra(EXTRA_ADHAN_FALLBACK_BODY)?.takeIf { it.isNotBlank() }
          ?: "حان الآن وقت الصلاة"
        val fallbackNotifId = intent.getIntExtra(EXTRA_ADHAN_FALLBACK_NOTIF_ID, ADHAN_FALLBACK_NOTIFICATION_ID)
        val fallbackSound = AzkarNotificationManager.resolveFallbackAdhanSound(
          NotificationSoundOption.fromId(intent.getStringExtra(EXTRA_ADHAN_FALLBACK_SOUND_ID)),
        )
        val fallbackTab = intent.getStringExtra(EXTRA_ADHAN_FALLBACK_TARGET_TAB)?.takeIf { it.isNotBlank() }
          ?: "PRAYER_TIMES"
        val fallbackCat = intent.getStringExtra(EXTRA_ADHAN_FALLBACK_CATEGORY_ID)
        val fallbackCycle = intent.getStringExtra(EXTRA_ADHAN_FALLBACK_CYCLE_KEY)
        startAdhanPlayback(
          title = title,
          muezzinId = muezzinId,
          fallbackBody = fallbackBody,
          fallbackNotifId = fallbackNotifId,
          fallbackSound = fallbackSound,
          fallbackTab = fallbackTab,
          fallbackCategoryId = fallbackCat,
          fallbackCycleKey = fallbackCycle,
        )
        return START_NOT_STICKY
      }
      ACTION_STOP_ADHAN -> {
        stopAdhanPlayback(stopServiceIfIdle = true)
        return START_NOT_STICKY
      }
    }

    val controller = QuranAudioControllerHolder.activeController
    if (controller == null) {
      if (!isAdhanActive) {
        stopServiceGracefully()
      }
      return START_NOT_STICKY
    }

    when (intent?.action) {
      ACTION_PLAY_PAUSE -> {
        if (controller.uiState.value.isPlaying) {
          controller.pausePlayback()
        } else {
          if (isAdhanActive) stopAdhanPlayback(stopServiceIfIdle = false)
          controller.resumePlayback()
        }
      }
      ACTION_PREV -> controller.playPreviousSurah()
      ACTION_REWIND_10 -> controller.seekRelative(-QuranMediaNotificationLogic.SEEK_STEP_MS)
      ACTION_FORWARD_10 -> controller.seekRelative(QuranMediaNotificationLogic.SEEK_STEP_MS)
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
          if (!isAdhanActive) {
            stopServiceGracefully()
          }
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
    if (!isAdhanActive) {
      stopServiceGracefully()
    }
    super.onTaskRemoved(rootIntent)
  }

  override fun onPlaybackStateChanged(state: AudioPlayerUiState) {
    if (state.activeSurahId == null) {
      stopServiceGracefully()
      return
    }
    if (state.isPlaying && isAdhanActive) {
      stopAdhanPlayback(stopServiceIfIdle = false)
    }
    startOrUpdateNotification(state)
  }

  override fun onRequestStopService() {
    stopServiceGracefully()
  }

  private fun resolveThemeColors(): Triple<Int, Int, Int> {
    val theme = cachedThemeId
    val primary = if (theme == AppThemeId.ELEGANT_DARK) {
      "#1B1D22".toColorInt()
    } else {
      theme.primaryHex.toInt()
    }
    val primaryDark = if (theme == AppThemeId.ELEGANT_DARK) {
      "#121316".toColorInt()
    } else {
      theme.primaryDarkHex.toInt()
    }
    val accent = if (theme == AppThemeId.ELEGANT_DARK) {
      "#7FB69E".toColorInt()
    } else {
      theme.accentHex.toInt()
    }
    return Triple(primary, primaryDark, accent)
  }

  private fun requestArtworkAsync(state: AudioPlayerUiState) {
    val surahId = state.activeSurahId ?: return
    val (primary, primaryDark, accent) = resolveThemeColors()
    val key = QuranMediaNotificationLogic.artworkCacheKey(
      surahId = surahId,
      surahNameAr = state.activeSurahNameAr,
      primaryColorArgb = primary,
      accentColorArgb = accent,
    )
    if (key == cachedArtworkKey && cachedArtworkBitmap?.isRecycled == false) return
    artworkJob?.cancel()
    artworkJob = serviceScope.launch(Dispatchers.Default) {
      val bitmap = SurahArtworkGenerator.getOrGenerate(
        context = applicationContext,
        surahId = surahId,
        surahNameAr = state.activeSurahNameAr,
        primaryColorArgb = primary,
        primaryDarkColorArgb = primaryDark,
        accentColorArgb = accent,
      )
      if (bitmap != null) {
        cachedArtworkKey = key
        cachedArtworkBitmap = bitmap
        val latest = lastState
        if (latest != null && latest.activeSurahId == surahId && mediaSession != null) {
          serviceScope.launch(Dispatchers.Main.immediate) {
            if (mediaSession != null && lastState?.activeSurahId == surahId) {
              postOrUpdateNotificationOnly(latest)
            }
          }
        }
      }
    }
  }

  private fun startOrUpdateNotification(state: AudioPlayerUiState) {
    lastState = state
    requestArtworkAsync(state)
    updateMediaSession(state)
    val notification = buildMediaNotification(state)
    val pinAsForeground = QuranAudioLogic.shouldKeepForegroundNotificationPinned(
      isPlaying = state.isPlaying,
      isBuffering = state.isBuffering,
    )

    if (pinAsForeground && !isAdhanActive) {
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
      if (isForegroundStarted && !isAdhanActive) {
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

  private fun postOrUpdateNotificationOnly(state: AudioPlayerUiState) {
    updateMediaSession(state)
    if (canPostNotifications()) {
      runCatching {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        nm?.notify(NOTIFICATION_ID, buildMediaNotification(state))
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
    val fields = QuranMediaNotificationLogic.buildMetadataFields(
      surahId = state.activeSurahId,
      surahNameAr = state.activeSurahNameAr,
      activeReciterName = state.activeReciterName,
      fallbackReciterName = state.selectedReciter()?.reciterName.orEmpty(),
      activeAyahId = state.activeAyahId,
      isRecitingBasmalah = state.isRecitingBasmalah,
      sleepTimerRemainingSec = state.sleepTimerRemainingSec,
      sleepTimerUntilSurahEnd = state.sleepTimerUntilSurahEnd,
      durationMs = state.durationMs,
    )
    val metaBuilder = MediaMetadata.Builder()
      .putString(MediaMetadata.METADATA_KEY_TITLE, fields.title)
      .putString(MediaMetadata.METADATA_KEY_ARTIST, fields.artist)
      .putString(MediaMetadata.METADATA_KEY_ALBUM, fields.album)
      .putString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE, fields.title)
      .putString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE, fields.subText.ifBlank { fields.artist })
      .putLong(MediaMetadata.METADATA_KEY_DURATION, fields.durationMs)
    cachedArtworkBitmap?.takeIf { !it.isRecycled }?.let { bmp ->
      metaBuilder.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, bmp)
      metaBuilder.putBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON, bmp)
    }
    session.setMetadata(metaBuilder.build())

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
      PlaybackState.ACTION_REWIND or
      PlaybackState.ACTION_FAST_FORWARD or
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
      action = ACTION_OPEN_AUDIO_PLAYER
      flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    val contentPendingIntent = PendingIntent.getActivity(
      this,
      100,
      openAppIntent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    val prevPending = serviceActionPendingIntent(ACTION_PREV, 101)
    val rewindPending = serviceActionPendingIntent(ACTION_REWIND_10, 105)
    val playPausePending = serviceActionPendingIntent(ACTION_PLAY_PAUSE, 102)
    val forwardPending = serviceActionPendingIntent(ACTION_FORWARD_10, 106)
    val nextPending = serviceActionPendingIntent(ACTION_NEXT, 103)
    val stopPending = serviceActionPendingIntent(ACTION_STOP, 104)

    val fields = QuranMediaNotificationLogic.buildMetadataFields(
      surahId = state.activeSurahId,
      surahNameAr = state.activeSurahNameAr,
      activeReciterName = state.activeReciterName,
      fallbackReciterName = state.selectedReciter()?.reciterName.orEmpty(),
      activeAyahId = state.activeAyahId,
      isRecitingBasmalah = state.isRecitingBasmalah,
      sleepTimerRemainingSec = state.sleepTimerRemainingSec,
      sleepTimerUntilSurahEnd = state.sleepTimerUntilSurahEnd,
      durationMs = state.durationMs,
    )

    val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      Notification.Builder(this, CHANNEL_ID)
    } else {
      @Suppress("DEPRECATION")
      Notification.Builder(this)
    }

    val mediaStyle = Notification.MediaStyle()
      .setMediaSession(mediaSession?.sessionToken)
      // Compact view: Prev (0), Play/Pause (2), Next (4)
      .setShowActionsInCompactView(0, 2, 4)

    val playPauseIcon = if (state.isPlaying) {
      android.R.drawable.ic_media_pause
    } else {
      android.R.drawable.ic_media_play
    }
    val playPauseLabel = if (state.isPlaying) "إيقاف مؤقت" else "تشغيل"
    val (primaryColor, _, _) = resolveThemeColors()

    builder
      .setSmallIcon(android.R.drawable.ic_media_play)
      .setContentTitle(fields.title)
      .setContentText(fields.artist)
      .setContentIntent(contentPendingIntent)
      .setDeleteIntent(stopPending)
      .setOngoing(QuranAudioLogic.shouldKeepForegroundNotificationPinned(state.isPlaying, state.isBuffering))
      .setOnlyAlertOnce(true)
      .setVisibility(Notification.VISIBILITY_PUBLIC)
      .setColor(primaryColor)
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
          Icon.createWithResource(this, android.R.drawable.ic_media_rew),
          "رجوع ١٠ ثوانٍ",
          rewindPending,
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
          Icon.createWithResource(this, android.R.drawable.ic_media_ff),
          "تقديم ١٠ ثوانٍ",
          forwardPending,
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

    if (fields.subText.isNotBlank()) {
      builder.setSubText(fields.subText)
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      builder.setColorized(true)
    }
    cachedArtworkBitmap?.takeIf { !it.isRecycled }?.let { bmp ->
      builder.setLargeIcon(bmp)
    }
    return builder.build()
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

  private fun ensureAdhanPlaybackChannel() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
      if (nm.getNotificationChannel(ADHAN_CHANNEL_ID) != null) return
      val channel = NotificationChannel(
        ADHAN_CHANNEL_ID,
        "تشغيل الأذان الكامل بالصوت",
        NotificationManager.IMPORTANCE_HIGH,
      ).apply {
        description = "عرض إشعار مع زر إيقاف أثناء تشغيل صوت الأذان الكامل"
        setSound(null, null)
        enableVibration(true)
        setShowBadge(true)
      }
      nm.createNotificationChannel(channel)
    }
  }

  private fun startAdhanPlayback(
    title: String,
    muezzinId: String,
    fallbackBody: String = "حان الآن وقت الصلاة",
    fallbackNotifId: Int = ADHAN_FALLBACK_NOTIFICATION_ID,
    fallbackSound: NotificationSoundOption = NotificationSoundOption.ADHAN_SHORT,
    fallbackTab: String = "PRAYER_TIMES",
    fallbackCategoryId: String? = null,
    fallbackCycleKey: String? = null,
  ) {
    stopAdhanPlayback(stopServiceIfIdle = false, detachForeground = false)

    currentAdhanTitle = title
    currentAdhanMuezzinId = muezzinId
    currentAdhanFallbackBody = fallbackBody
    currentAdhanFallbackNotifId = fallbackNotifId
    currentAdhanFallbackSound = AzkarNotificationManager.resolveFallbackAdhanSound(fallbackSound)
    currentAdhanFallbackTab = fallbackTab
    currentAdhanFallbackCategoryId = fallbackCategoryId
    currentAdhanFallbackCycleKey = fallbackCycleKey
    isAdhanActive = true
    _isAdhanPlaying.value = true

    val muezzin = AdhanMuezzinCatalog.fromId(muezzinId)
    ensureAdhanPlaybackChannel()
    val initialNotification = buildAdhanNotification(
      title = title,
      subtitle = "بصوت ${muezzin.nameAr} (${muezzin.locationAr})",
    )
    try {
      val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
      } else {
        0
      }
      ServiceCompat.startForeground(this, ADHAN_NOTIFICATION_ID, initialNotification, fgsType)
      isAdhanForegroundStarted = true
      isForegroundStarted = false
    } catch (_: Exception) {
      isAdhanForegroundStarted = false
      isAdhanActive = false
      _isAdhanPlaying.value = false
      postAudibleAdhanFallbackNotification()
      if (!isForegroundStarted && lastState?.activeSurahId == null) {
        stopSelf()
      }
      return
    }

    // Pause Quran playback after promoting Adhan foreground notification so pause callback won't detach it.
    val controller = QuranAudioControllerHolder.activeController
    if (controller != null && (controller.uiState.value.isPlaying || controller.uiState.value.isBuffering)) {
      runCatching { controller.pausePlayback() }
    }

    val localFile = AdhanAudioManager.getLocalFileIfReady(applicationContext, muezzinId)
    adhanUsingFallback = localFile == null
    if (localFile == null && canPostNotifications()) {
      val fallbackNotification = buildAdhanNotification(
        title = title,
        subtitle = "الأذان المختصر (حمّل صوت المؤذن لسماع الأذان الكامل)",
      )
      runCatching {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        nm?.notify(ADHAN_NOTIFICATION_ID, fallbackNotification)
      }
    }

    acquireAdhanWakeLock()
    requestAdhanAudioFocus()
    prepareAndPlayAdhan(localFilePath = localFile?.absolutePath, allowFallback = localFile != null)
  }

  private fun prepareAndPlayAdhan(localFilePath: String?, allowFallback: Boolean) {
    releaseAdhanPlayerOnly()
    var created: MediaPlayer? = null
    try {
      val player = MediaPlayer()
      created = player
      player.setAudioAttributes(
        AudioAttributes.Builder()
          .setUsage(AudioAttributes.USAGE_ALARM)
          .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
          .build(),
      )
      if (localFilePath != null) {
        player.setDataSource(localFilePath)
      } else {
        resources.openRawResourceFd(R.raw.adhan_short).use { afd ->
          player.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
        }
      }
      player.setOnPreparedListener { mp ->
        if (!isAdhanActive || adhanPlayer !== mp) {
          runCatching { mp.release() }
          return@setOnPreparedListener
        }
        runCatching { mp.start() }.onFailure {
          if (allowFallback) {
            adhanUsingFallback = true
            updateAdhanNotificationFallbackText()
            prepareAndPlayAdhan(localFilePath = null, allowFallback = false)
          } else {
            postAudibleAdhanFallbackNotification()
            stopAdhanPlayback(stopServiceIfIdle = true)
          }
        }
      }
      player.setOnCompletionListener { mp ->
        if (!isAdhanActive || adhanPlayer !== mp) {
          runCatching { mp.release() }
          return@setOnCompletionListener
        }
        stopAdhanPlayback(stopServiceIfIdle = true)
      }
      player.setOnErrorListener { mp, _, _ ->
        if (!isAdhanActive || adhanPlayer !== mp) {
          runCatching { mp.release() }
          return@setOnErrorListener true
        }
        if (allowFallback) {
          adhanUsingFallback = true
          updateAdhanNotificationFallbackText()
          prepareAndPlayAdhan(localFilePath = null, allowFallback = false)
        } else {
          postAudibleAdhanFallbackNotification()
          stopAdhanPlayback(stopServiceIfIdle = true)
        }
        true
      }
      adhanPlayer = player
      player.prepareAsync()
    } catch (_: Exception) {
      runCatching { created?.release() }
      adhanPlayer = null
      if (allowFallback && isAdhanActive) {
        adhanUsingFallback = true
        updateAdhanNotificationFallbackText()
        prepareAndPlayAdhan(localFilePath = null, allowFallback = false)
      } else {
        postAudibleAdhanFallbackNotification()
        stopAdhanPlayback(stopServiceIfIdle = true)
      }
    }
  }

  private fun postAudibleAdhanFallbackNotification() {
    runCatching {
      AzkarNotificationManager.showNotification(
        context = applicationContext,
        type = NotificationType.ADHAN,
        title = currentAdhanTitle,
        body = currentAdhanFallbackBody,
        notificationId = currentAdhanFallbackNotifId,
        targetTab = currentAdhanFallbackTab,
        targetCategoryId = currentAdhanFallbackCategoryId,
        targetCycleKey = currentAdhanFallbackCycleKey,
        adhanSound = currentAdhanFallbackSound,
      )
    }
  }

  private fun updateAdhanNotificationFallbackText() {
    if (!canPostNotifications() || !isAdhanActive) return
    val notification = buildAdhanNotification(
      title = currentAdhanTitle,
      subtitle = "تم تشغيل الأذان المختصر الاحتياطي",
    )
    runCatching {
      val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
      nm?.notify(ADHAN_NOTIFICATION_ID, notification)
    }
  }

  private fun buildAdhanNotification(title: String, subtitle: String): Notification {
    val openAppIntent = Intent(this, MainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    val contentPending = PendingIntent.getActivity(
      this,
      200,
      openAppIntent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    val stopPending = serviceActionPendingIntent(ACTION_STOP_ADHAN, 201)
    val (primaryColor, _, _) = resolveThemeColors()

    val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      Notification.Builder(this, ADHAN_CHANNEL_ID)
    } else {
      @Suppress("DEPRECATION")
      Notification.Builder(this)
    }
    builder
      .setSmallIcon(R.drawable.ic_stat_azkar)
      .setContentTitle(title)
      .setContentText(subtitle)
      .setContentIntent(contentPending)
      .setDeleteIntent(stopPending)
      .setOngoing(true)
      .setOnlyAlertOnce(true)
      .setCategory(Notification.CATEGORY_ALARM)
      .setVisibility(Notification.VISIBILITY_PUBLIC)
      .setColor(primaryColor)
      .addAction(
        Notification.Action.Builder(
          Icon.createWithResource(this, android.R.drawable.ic_menu_close_clear_cancel),
          "إيقاف الأذان",
          stopPending,
        ).build(),
      )
    return builder.build()
  }

  private fun releaseAdhanPlayerOnly() {
    val old = adhanPlayer
    adhanPlayer = null
    if (old != null) {
      runCatching { if (old.isPlaying) old.stop() }
      runCatching { old.release() }
    }
  }

  private fun acquireAdhanWakeLock() {
    releaseAdhanWakeLock()
    try {
      val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
      adhanWakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "azkari:full_adhan_playback").apply {
        setReferenceCounted(false)
        acquire(ADHAN_WAKELOCK_TIMEOUT_MS)
      }
    } catch (_: Exception) {
      adhanWakeLock = null
    }
  }

  private fun releaseAdhanWakeLock() {
    try {
      if (adhanWakeLock?.isHeld == true) {
        adhanWakeLock?.release()
      }
    } catch (_: Exception) {
    }
    adhanWakeLock = null
  }

  private fun requestAdhanAudioFocus() {
    val am = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
    try {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
          .setAudioAttributes(
            AudioAttributes.Builder()
              .setUsage(AudioAttributes.USAGE_ALARM)
              .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
              .build(),
          )
          .setOnAudioFocusChangeListener(adhanFocusChangeListener)
          .build()
        adhanAudioFocusRequest = req
        am.requestAudioFocus(req)
      } else {
        @Suppress("DEPRECATION")
        am.requestAudioFocus(
          adhanFocusChangeListener,
          AudioManager.STREAM_ALARM,
          AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE,
        )
      }
    } catch (_: Exception) {
    }
  }

  private fun abandonAdhanAudioFocus() {
    val am = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
    try {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        adhanAudioFocusRequest?.let { am.abandonAudioFocusRequest(it) }
        adhanAudioFocusRequest = null
      } else {
        @Suppress("DEPRECATION")
        am.abandonAudioFocus(adhanFocusChangeListener)
      }
    } catch (_: Exception) {
    }
  }

  private fun stopAdhanPlayback(stopServiceIfIdle: Boolean, detachForeground: Boolean = true) {
    releaseAdhanPlayerOnly()
    abandonAdhanAudioFocus()
    releaseAdhanWakeLock()
    isAdhanActive = false
    adhanUsingFallback = false
    _isAdhanPlaying.value = false

    if (detachForeground) {
      runCatching {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        nm?.cancel(ADHAN_NOTIFICATION_ID)
      }

      if (isAdhanForegroundStarted) {
        isAdhanForegroundStarted = false
        val quranState = lastState
        if (quranState != null && quranState.activeSurahId != null &&
          QuranAudioLogic.shouldKeepForegroundNotificationPinned(quranState.isPlaying, quranState.isBuffering)
        ) {
          startOrUpdateNotification(quranState)
        } else {
          runCatching {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
          }
        }
      }
    }

    if (stopServiceIfIdle && !isForegroundStarted && lastState?.activeSurahId == null) {
      stopServiceGracefully()
    }
  }

  private fun stopServiceGracefully() {
    artworkJob?.cancel()
    artworkJob = null
    cachedArtworkBitmap = null
    cachedArtworkKey = null
    lastState = null
    QuranAudioControllerHolder.activeController?.attachServiceBridge(null)
    if (isAdhanActive) {
      runCatching {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        nm?.cancel(NOTIFICATION_ID)
      }
      return
    }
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
    releaseAdhanPlayerOnly()
    abandonAdhanAudioFocus()
    releaseAdhanWakeLock()
    isAdhanActive = false
    isAdhanForegroundStarted = false
    _isAdhanPlaying.value = false
    artworkJob?.cancel()
    artworkJob = null
    cachedArtworkBitmap = null
    cachedArtworkKey = null
    lastState = null
    serviceScope.cancel()
    QuranAudioControllerHolder.activeController?.let { controller ->
      controller.persistLastListenNow()
      controller.attachServiceBridge(null)
    }
    runCatching {
      val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
      nm?.cancel(NOTIFICATION_ID)
      nm?.cancel(ADHAN_NOTIFICATION_ID)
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
    const val ADHAN_CHANNEL_ID = "azkari_adhan_live_playback"
    const val ADHAN_NOTIFICATION_ID = 4205
    const val ADHAN_FALLBACK_NOTIFICATION_ID = 4206
    private const val ADHAN_WAKELOCK_TIMEOUT_MS = 5 * 60 * 1000L

    const val ACTION_OPEN_AUDIO_PLAYER = "com.example.audio.action.OPEN_AUDIO_PLAYER"
    const val ACTION_START_OR_UPDATE = "com.example.audio.action.START_OR_UPDATE"
    const val ACTION_PLAY_PAUSE = "com.example.audio.action.PLAY_PAUSE"
    const val ACTION_PREV = "com.example.audio.action.PREV"
    const val ACTION_REWIND_10 = "com.example.audio.action.REWIND_10"
    const val ACTION_FORWARD_10 = "com.example.audio.action.FORWARD_10"
    const val ACTION_NEXT = "com.example.audio.action.NEXT"
    const val ACTION_STOP = "com.example.audio.action.STOP"
    const val ACTION_START_ADHAN = "com.example.audio.action.START_ADHAN"
    const val ACTION_STOP_ADHAN = "com.example.audio.action.STOP_ADHAN"
    const val EXTRA_ADHAN_TITLE = "com.example.audio.extra.ADHAN_TITLE"
    const val EXTRA_ADHAN_MUEZZIN_ID = "com.example.audio.extra.ADHAN_MUEZZIN_ID"
    const val EXTRA_ADHAN_FALLBACK_BODY = "com.example.audio.extra.ADHAN_FALLBACK_BODY"
    const val EXTRA_ADHAN_FALLBACK_NOTIF_ID = "com.example.audio.extra.ADHAN_FALLBACK_NOTIF_ID"
    const val EXTRA_ADHAN_FALLBACK_SOUND_ID = "com.example.audio.extra.ADHAN_FALLBACK_SOUND_ID"
    const val EXTRA_ADHAN_FALLBACK_TARGET_TAB = "com.example.audio.extra.ADHAN_FALLBACK_TARGET_TAB"
    const val EXTRA_ADHAN_FALLBACK_CATEGORY_ID = "com.example.audio.extra.ADHAN_FALLBACK_CATEGORY_ID"
    const val EXTRA_ADHAN_FALLBACK_CYCLE_KEY = "com.example.audio.extra.ADHAN_FALLBACK_CYCLE_KEY"

    private val _isAdhanPlaying = MutableStateFlow(false)
    val isAdhanPlaying: StateFlow<Boolean> = _isAdhanPlaying.asStateFlow()

    fun startFullAdhan(
      context: Context,
      title: String,
      muezzinId: String,
      fallbackBody: String = "حان الآن وقت الصلاة",
      fallbackNotifId: Int = ADHAN_FALLBACK_NOTIFICATION_ID,
      fallbackSound: NotificationSoundOption = NotificationSoundOption.ADHAN_SHORT,
      fallbackTargetTab: String = "PRAYER_TIMES",
      fallbackCategoryId: String? = null,
      fallbackCycleKey: String? = null,
    ): Boolean {
      return try {
        val intent = Intent(context, QuranPlaybackService::class.java).apply {
          action = ACTION_START_ADHAN
          putExtra(EXTRA_ADHAN_TITLE, title)
          putExtra(EXTRA_ADHAN_MUEZZIN_ID, muezzinId)
          putExtra(EXTRA_ADHAN_FALLBACK_BODY, fallbackBody)
          putExtra(EXTRA_ADHAN_FALLBACK_NOTIF_ID, fallbackNotifId)
          putExtra(EXTRA_ADHAN_FALLBACK_SOUND_ID, AzkarNotificationManager.resolveFallbackAdhanSound(fallbackSound).id)
          putExtra(EXTRA_ADHAN_FALLBACK_TARGET_TAB, fallbackTargetTab)
          if (!fallbackCategoryId.isNullOrBlank()) {
            putExtra(EXTRA_ADHAN_FALLBACK_CATEGORY_ID, fallbackCategoryId)
          }
          if (!fallbackCycleKey.isNullOrBlank()) {
            putExtra(EXTRA_ADHAN_FALLBACK_CYCLE_KEY, fallbackCycleKey)
          }
        }
        ContextCompat.startForegroundService(context, intent)
        true
      } catch (_: Exception) {
        false
      }
    }

    fun stopFullAdhan(context: Context) {
      if (!_isAdhanPlaying.value) return
      try {
        val intent = Intent(context, QuranPlaybackService::class.java).apply {
          action = ACTION_STOP_ADHAN
        }
        context.startService(intent)
      } catch (_: Exception) {
      }
    }
  }
}
