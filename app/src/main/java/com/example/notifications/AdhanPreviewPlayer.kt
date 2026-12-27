package com.example.notifications

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import androidx.compose.runtime.Immutable
import com.example.R
import com.example.audio.QuranAudioControllerHolder
import com.example.model.AdhanMuezzin
import com.example.model.NotificationSoundOption
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class MuezzinFilter(val id: String, val labelAr: String) {
  ALL("all", "الكل"),
  DOWNLOADED("downloaded", "المحمّلة"),
  HARAMAIN("haramain", "الحرمين"),
  EGYPT("egypt", "مصر"),
}

@Immutable
data class AdhanPreviewState(
  val activeKey: String? = null,
  val isLoading: Boolean = false,
  val isPlaying: Boolean = false,
  val playingTitle: String? = null,
  val playingSubtitle: String? = null,
  val isFallback: Boolean = false,
  val isMediaMuted: Boolean = false,
  val positionMs: Long = 0L,
  val durationMs: Long = 0L,
  val errorMessage: String? = null,
) {
  val isActive: Boolean get() = activeKey != null && (isLoading || isPlaying)

  val progressFraction: Float
    get() = if (durationMs <= 0L) {
      0f
    } else {
      (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    }
}

object AdhanPreviewLogic {
  fun soundKey(option: NotificationSoundOption): String = "sound:${option.id}"
  fun muezzinPreviewKey(muezzinId: String): String = "muezzin:$muezzinId"
  fun fullTestKey(muezzinId: String): String = "full_test:$muezzinId"

  fun formatPlaybackTime(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0L) / 1000L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return String.format(Locale.US, "%d:%02d", minutes, seconds)
  }

  fun bundledDurationHint(option: NotificationSoundOption): String = when (option) {
    NotificationSoundOption.DEFAULT -> "النظام"
    NotificationSoundOption.TAKBEER -> "~15 ث"
    NotificationSoundOption.ADHAN_SHORT -> "~19 ث"
    NotificationSoundOption.ABDULBASIT -> "~21 ث"
    NotificationSoundOption.DEGHREERI -> "~14 ث"
  }

  fun filterMuezzins(
    muezzins: List<AdhanMuezzin>,
    filter: MuezzinFilter,
    downloadedIds: Set<String>,
  ): List<AdhanMuezzin> = when (filter) {
    MuezzinFilter.ALL -> muezzins
    MuezzinFilter.DOWNLOADED -> muezzins.filter { it.id in downloadedIds }
    MuezzinFilter.HARAMAIN -> muezzins.filter {
      it.locationAr.contains("الحرم") || it.locationAr.contains("المدينة")
    }
    MuezzinFilter.EGYPT -> muezzins.filter {
      it.locationAr.contains("مصر") || it.locationAr.contains("القاهرة")
    }
  }
}

/**
 * Crash-proof in-process player for Adhan previews and in-app full Adhan testing.
 *
 * Uses [AudioAttributes.USAGE_MEDIA] so previews and interactive tests remain audible
 * even when notification/ringer volume is muted or on vibrate mode, and never invokes
 * `startForegroundService()` while the app is open in the foreground.
 */
class AdhanPreviewPlayer(
  context: Context,
  private val scope: CoroutineScope,
) {
  private val appContext = context.applicationContext
  private var mediaPlayer: MediaPlayer? = null
  private var progressJob: Job? = null

  private val _state = MutableStateFlow(AdhanPreviewState())
  val state: StateFlow<AdhanPreviewState> = _state.asStateFlow()

  fun toggleBundledSound(option: NotificationSoundOption) {
    val key = AdhanPreviewLogic.soundKey(option)
    if (_state.value.activeKey == key && _state.value.isActive) {
      stop()
      return
    }
    stopInternal(clearError = true)
    pauseQuranIfPlaying()

    val muted = isMediaStreamMuted()
    val rawResId = AzkarNotificationManager.rawResIdFor(option)
    if (rawResId != null) {
      startRawResource(
        key = key,
        rawResId = rawResId,
        title = option.labelAr,
        subtitle = "معاينة صوت الإشعار",
        isFallback = false,
        isMediaMuted = muted,
      )
    } else {
      startSystemDefaultTone(
        key = key,
        title = option.labelAr,
        subtitle = "نغمة الإشعارات الافتراضية في الهاتف",
        isMediaMuted = muted,
      )
    }
  }

  fun toggleMuezzinPreview(muezzin: AdhanMuezzin) {
    val key = AdhanPreviewLogic.muezzinPreviewKey(muezzin.id)
    if (_state.value.activeKey == key && _state.value.isActive) {
      stop()
      return
    }
    stopInternal(clearError = true)
    pauseQuranIfPlaying()

    val muted = isMediaStreamMuted()
    val localFile = AdhanAudioManager.getLocalFileIfReady(appContext, muezzin.id)
    if (localFile != null) {
      startPathOrUrl(
        key = key,
        source = localFile.absolutePath,
        isRemote = false,
        title = muezzin.nameAr,
        subtitle = "${muezzin.locationAr} • محفوظ على الجهاز",
        isFallback = false,
        isMediaMuted = muted,
        fallbackOnError = false,
      )
    } else {
      startPathOrUrl(
        key = key,
        source = muezzin.downloadUrl,
        isRemote = true,
        title = muezzin.nameAr,
        subtitle = "${muezzin.locationAr} • معاينة مباشرة عبر الإنترنت",
        isFallback = false,
        isMediaMuted = muted,
        fallbackOnError = false,
      )
    }
  }

  fun testFullAdhan(muezzin: AdhanMuezzin): Boolean {
    stopInternal(clearError = true)
    pauseQuranIfPlaying()

    val key = AdhanPreviewLogic.fullTestKey(muezzin.id)
    val muted = isMediaStreamMuted()
    val localFile = AdhanAudioManager.getLocalFileIfReady(appContext, muezzin.id)
    return if (localFile != null) {
      startPathOrUrl(
        key = key,
        source = localFile.absolutePath,
        isRemote = false,
        title = "تجربة الأذان — ${muezzin.nameAr}",
        subtitle = "${muezzin.locationAr} • يعمل من الجهاز",
        isFallback = false,
        isMediaMuted = muted,
        fallbackOnError = true,
      )
    } else {
      startRawResource(
        key = key,
        rawResId = R.raw.adhan_short,
        title = "تجربة الأذان المختصر",
        subtitle = "حمّل صوت ${muezzin.nameAr} لتجربة الأذان الكامل",
        isFallback = true,
        isMediaMuted = muted,
      )
    }
  }

  fun stop() {
    stopInternal(clearError = false)
  }

  fun clearError() {
    if (_state.value.errorMessage != null) {
      _state.value = _state.value.copy(errorMessage = null)
    }
  }

  private fun stopInternal(clearError: Boolean) {
    progressJob?.cancel()
    progressJob = null
    val old = mediaPlayer
    mediaPlayer = null
    if (old != null) {
      runCatching { old.setOnPreparedListener(null) }
      runCatching { old.setOnCompletionListener(null) }
      runCatching { old.setOnErrorListener(null) }
      runCatching { if (old.isPlaying) old.stop() }
      runCatching { old.release() }
    }
    _state.value = AdhanPreviewState(
      errorMessage = if (clearError) null else _state.value.errorMessage,
    )
  }

  private fun pauseQuranIfPlaying() {
    val controller = QuranAudioControllerHolder.activeController ?: return
    if (controller.uiState.value.isPlaying || controller.uiState.value.isBuffering) {
      runCatching { controller.pausePlayback() }
    }
  }

  private fun isMediaStreamMuted(): Boolean {
    return runCatching {
      val am = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
      am != null && am.getStreamVolume(AudioManager.STREAM_MUSIC) == 0
    }.getOrDefault(false)
  }

  private fun buildMediaAttributes(): AudioAttributes =
    AudioAttributes.Builder()
      .setUsage(AudioAttributes.USAGE_MEDIA)
      .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
      .build()

  private fun startRawResource(
    key: String,
    rawResId: Int,
    title: String,
    subtitle: String,
    isFallback: Boolean,
    isMediaMuted: Boolean,
  ): Boolean {
    var created: MediaPlayer? = null
    return try {
      val player = MediaPlayer()
      created = player
      player.setAudioAttributes(buildMediaAttributes())
      appContext.resources.openRawResourceFd(rawResId).use { afd ->
        player.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
      }
      attachAndPrepare(
        player = player,
        key = key,
        title = title,
        subtitle = subtitle,
        isFallback = isFallback,
        isMediaMuted = isMediaMuted,
        errorText = "تعذّر تشغيل الصوت المدمج على هذا الجهاز",
        fallbackOnError = false,
      )
      true
    } catch (_: Exception) {
      runCatching { created?.release() }
      mediaPlayer = null
      _state.value = AdhanPreviewState(
        isMediaMuted = isMediaMuted,
        errorMessage = "تعذّر تشغيل الصوت المدمج على هذا الجهاز",
      )
      false
    }
  }

  private fun startSystemDefaultTone(
    key: String,
    title: String,
    subtitle: String,
    isMediaMuted: Boolean,
  ): Boolean {
    var created: MediaPlayer? = null
    return try {
      val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
      if (uri == null) {
        _state.value = AdhanPreviewState(
          isMediaMuted = isMediaMuted,
          errorMessage = "لا توجد نغمة إشعار افتراضية متاحة في هذا الهاتف",
        )
        return false
      }
      val player = MediaPlayer()
      created = player
      player.setAudioAttributes(buildMediaAttributes())
      player.setDataSource(appContext, uri)
      attachAndPrepare(
        player = player,
        key = key,
        title = title,
        subtitle = subtitle,
        isFallback = false,
        isMediaMuted = isMediaMuted,
        errorText = "تعذّر تشغيل نغمة النظام الافتراضية",
        fallbackOnError = false,
      )
      true
    } catch (_: Exception) {
      runCatching { created?.release() }
      mediaPlayer = null
      _state.value = AdhanPreviewState(
        isMediaMuted = isMediaMuted,
        errorMessage = "تعذّر تشغيل نغمة النظام الافتراضية",
      )
      false
    }
  }

  private fun startPathOrUrl(
    key: String,
    source: String,
    isRemote: Boolean,
    title: String,
    subtitle: String,
    isFallback: Boolean,
    isMediaMuted: Boolean,
    fallbackOnError: Boolean,
  ): Boolean {
    var created: MediaPlayer? = null
    val errorText = if (isRemote) {
      "تعذّر تشغيل المعاينة — تحقّق من الاتصال بالإنترنت أو حمّل الصوت أولاً"
    } else {
      "تعذّر تشغيل ملف الأذان المحفوظ على الجهاز"
    }
    return try {
      val player = MediaPlayer()
      created = player
      player.setAudioAttributes(buildMediaAttributes())
      player.setDataSource(source)
      attachAndPrepare(
        player = player,
        key = key,
        title = title,
        subtitle = subtitle,
        isFallback = isFallback,
        isMediaMuted = isMediaMuted,
        errorText = errorText,
        fallbackOnError = fallbackOnError,
      )
      true
    } catch (_: Exception) {
      runCatching { created?.release() }
      mediaPlayer = null
      if (fallbackOnError) {
        startRawResource(
          key = key,
          rawResId = R.raw.adhan_short,
          title = "تجربة الأذان المختصر",
          subtitle = "تعذّر تشغيل الملف المحفوظ فتم تشغيل الأذان المختصر",
          isFallback = true,
          isMediaMuted = isMediaMuted,
        )
      } else {
        _state.value = AdhanPreviewState(
          isMediaMuted = isMediaMuted,
          errorMessage = errorText,
        )
        false
      }
    }
  }

  private fun attachAndPrepare(
    player: MediaPlayer,
    key: String,
    title: String,
    subtitle: String,
    isFallback: Boolean,
    isMediaMuted: Boolean,
    errorText: String,
    fallbackOnError: Boolean,
  ) {
    mediaPlayer = player
    _state.value = AdhanPreviewState(
      activeKey = key,
      isLoading = true,
      isPlaying = false,
      playingTitle = title,
      playingSubtitle = subtitle,
      isFallback = isFallback,
      isMediaMuted = isMediaMuted,
    )

    player.setOnPreparedListener { mp ->
      if (mediaPlayer !== mp) {
        runCatching { mp.release() }
        return@setOnPreparedListener
      }
      val started = runCatching { mp.start() }.isSuccess
      if (!started) {
        if (fallbackOnError) {
          stopInternal(clearError = true)
          startRawResource(
            key = key,
            rawResId = R.raw.adhan_short,
            title = "تجربة الأذان المختصر",
            subtitle = "تم تشغيل الأذان المختصر الاحتياطي",
            isFallback = true,
            isMediaMuted = isMediaMuted,
          )
        } else {
          stopInternal(clearError = true)
          _state.value = AdhanPreviewState(
            isMediaMuted = isMediaMuted,
            errorMessage = errorText,
          )
        }
        return@setOnPreparedListener
      }
      val duration = runCatching { mp.duration.toLong().coerceAtLeast(0L) }.getOrDefault(0L)
      _state.value = _state.value.copy(
        isLoading = false,
        isPlaying = true,
        durationMs = duration,
        positionMs = 0L,
      )
      startProgressPolling(mp)
    }

    player.setOnCompletionListener { mp ->
      if (mediaPlayer === mp) {
        stopInternal(clearError = true)
      } else {
        runCatching { mp.release() }
      }
    }

    player.setOnErrorListener { mp, _, _ ->
      if (mediaPlayer === mp) {
        if (fallbackOnError) {
          stopInternal(clearError = true)
          startRawResource(
            key = key,
            rawResId = R.raw.adhan_short,
            title = "تجربة الأذان المختصر",
            subtitle = "تم تشغيل الأذان المختصر الاحتياطي",
            isFallback = true,
            isMediaMuted = isMediaMuted,
          )
        } else {
          stopInternal(clearError = true)
          _state.value = AdhanPreviewState(
            isMediaMuted = isMediaMuted,
            errorMessage = errorText,
          )
        }
      } else {
        runCatching { mp.release() }
      }
      true
    }

    player.prepareAsync()
  }

  private fun startProgressPolling(targetPlayer: MediaPlayer) {
    progressJob?.cancel()
    progressJob = scope.launch(Dispatchers.Main.immediate) {
      while (isActive && mediaPlayer === targetPlayer) {
        val pos = runCatching { targetPlayer.currentPosition.toLong().coerceAtLeast(0L) }.getOrNull()
        val dur = runCatching { targetPlayer.duration.toLong().coerceAtLeast(0L) }.getOrNull()
        if (pos != null && dur != null) {
          _state.value = _state.value.copy(
            positionMs = pos.coerceAtMost(if (dur > 0L) dur else pos),
            durationMs = if (dur > 0L) dur else _state.value.durationMs,
          )
        }
        delay(250L)
      }
    }
  }
}
