package com.example.util

import android.content.Context
import android.icu.util.IslamicCalendar
import android.icu.util.ULocale
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.example.model.HapticStrength
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class FeedbackHelper(private val context: Context) {

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
  private val audioChannel = Channel<Boolean>(Channel.CONFLATED)

  private val vibrator: Vibrator? by lazy {
    try {
      val v = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
        manager?.defaultVibrator
      } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
      }
      if (v?.hasVibrator() == true) v else null
    } catch (_: Exception) {
      null
    }
  }

  private val tapSamples: ShortArray by lazy { synthesizeTone(freq = 660.0, durationSec = 0.045) }
  private val completeSamples: ShortArray by lazy { synthesizeTone(freq = 880.0, durationSec = 0.14) }

  init {
    scope.launch {
      for (isCompletion in audioChannel) {
        playToneSync(isCompletion)
      }
    }
  }

  fun vibrateTap(enabled: Boolean, strength: HapticStrength) {
    if (!enabled) return
    triggerVibration(strength.durationMs, strength.amplitude)
  }

  fun vibrateSubtle(enabled: Boolean) {
    if (!enabled) return
    triggerVibration(durationMs = 16L, amplitude = 65)
  }

  fun vibrateComplete(enabled: Boolean, strength: HapticStrength) {
    if (!enabled) return
    val duration = (strength.durationMs * 2L).coerceAtMost(140L)
    val amplitude = (strength.amplitude + 60).coerceAtMost(255)
    triggerVibration(duration, amplitude)
  }

  private fun triggerVibration(durationMs: Long, amplitude: Int) {
    scope.launch {
      try {
        val v = vibrator ?: return@launch
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
          v.vibrate(VibrationEffect.createOneShot(durationMs, amplitude))
        } else {
          @Suppress("DEPRECATION")
          v.vibrate(durationMs)
        }
      } catch (_: Exception) {
        // Ignore on devices without vibrator
      }
    }
  }

  fun playBeep(enabled: Boolean, isCompletion: Boolean = false) {
    if (!enabled) return
    audioChannel.trySend(isCompletion)
  }

  private suspend fun playToneSync(isCompletion: Boolean) {
    try {
      val sampleRate = 22050
      val samples = if (isCompletion) completeSamples else tapSamples
      val durationMs = if (isCompletion) 150L else 55L

      val track = AudioTrack.Builder()
        .setAudioAttributes(
          AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        )
        .setAudioFormat(
          AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(sampleRate)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()
        )
        .setBufferSizeInBytes(samples.size * 2)
        .setTransferMode(AudioTrack.MODE_STATIC)
        .build()

      try {
        track.write(samples, 0, samples.size)
        track.play()
        delay(durationMs)
        track.stop()
      } finally {
        track.release()
      }
    } catch (_: Exception) {
      // Ignore audio playback errors
    }
  }

  fun release() {
    audioChannel.close()
    scope.cancel()
  }

  private fun synthesizeTone(freq: Double, durationSec: Double): ShortArray {
    val sampleRate = 22050
    val numSamples = (sampleRate * durationSec).toInt()
    val samples = ShortArray(numSamples)
    for (i in 0 until numSamples) {
      val envelope = if (i < numSamples * 0.15) {
        i / (numSamples * 0.15)
      } else {
        1.0 - ((i - numSamples * 0.15) / (numSamples * 0.85))
      }
      val angle = 2.0 * PI * i * freq / sampleRate
      samples[i] = (sin(angle) * envelope * Short.MAX_VALUE * 0.25).toInt().toShort()
    }
    return samples
  }
}

object ArabicDateFormatter {
  private val islamicMonths = listOf(
    "محرم",
    "صفر",
    "ربيع الأول",
    "ربيع الآخر",
    "جمادى الأولى",
    "جمادى الآخرة",
    "رجب",
    "شعبان",
    "رمضان",
    "شوال",
    "ذو القعدة",
    "ذو الحجة",
  )

  private data class DateCacheSnapshot(
    val key: String,
    val gregorian: String,
    val hijri: String,
  )

  @Volatile
  private var cachedSnapshot: DateCacheSnapshot? = null

  private fun computeOrGetSnapshot(date: Date): DateCacheSnapshot {
    val tz = java.util.TimeZone.getDefault()
    val dayKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
      timeZone = tz
    }.format(date)
    val key = "$dayKey@${tz.id}"

    val existing = cachedSnapshot
    if (existing != null && existing.key == key && existing.gregorian.isNotEmpty()) {
      return existing
    }

    return synchronized(this) {
      val doubleCheck = cachedSnapshot
      if (doubleCheck != null && doubleCheck.key == key && doubleCheck.gregorian.isNotEmpty()) {
        return@synchronized doubleCheck
      }

      val gregorian = try {
        SimpleDateFormat("EEEE، d MMMM yyyy", Locale.forLanguageTag("ar")).apply {
          timeZone = tz
        }.format(date)
      } catch (_: Exception) {
        dayKey
      }

      val hijri = try {
        val calendar = IslamicCalendar(ULocale("ar-SA@calendar=islamic-umalqura"))
        calendar.timeZone = android.icu.util.TimeZone.getTimeZone(tz.id)
        calendar.time = date
        val day = calendar.get(IslamicCalendar.DAY_OF_MONTH)
        val monthIndex = calendar.get(IslamicCalendar.MONTH)
        val year = calendar.get(IslamicCalendar.YEAR)
        val monthName = islamicMonths.getOrElse(monthIndex) { "" }
        "$day $monthName $year هـ"
      } catch (_: Exception) {
        ""
      }

      val fresh = DateCacheSnapshot(key = key, gregorian = gregorian, hijri = hijri)
      val todayDayKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
        timeZone = tz
      }.format(Date())
      if (dayKey == todayDayKey) {
        cachedSnapshot = fresh
      }
      fresh
    }
  }

  fun formatGregorianArabic(date: Date = Date()): String = computeOrGetSnapshot(date).gregorian

  fun formatHijriArabic(date: Date = Date()): String = computeOrGetSnapshot(date).hijri

  fun smartRecommendedCategoryId(): String {
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return when {
      hour < 12 -> "morning"
      hour >= 15 -> "evening"
      else -> ""
    }
  }
}
