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
import kotlinx.coroutines.launch

class FeedbackHelper(private val context: Context) {

  private val soundScope = CoroutineScope(Dispatchers.Default)

  fun vibrateTap(enabled: Boolean, strength: HapticStrength) {
    if (!enabled) return
    vibrate(strength.durationMs, strength.amplitude)
  }

  fun vibrateComplete(enabled: Boolean, strength: HapticStrength) {
    if (!enabled) return
    val duration = (strength.durationMs * 2L).coerceAtMost(140L)
    val amplitude = (strength.amplitude + 60).coerceAtMost(255)
    vibrate(duration, amplitude)
  }

  private fun vibrate(durationMs: Long, amplitude: Int) {
    try {
      val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
        manager?.defaultVibrator
      } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
      }
      if (vibrator?.hasVibrator() == true) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
          vibrator.vibrate(VibrationEffect.createOneShot(durationMs, amplitude))
        } else {
          @Suppress("DEPRECATION")
          vibrator.vibrate(durationMs)
        }
      }
    } catch (_: Exception) {
      // Ignore on devices without vibrator
    }
  }

  fun playBeep(enabled: Boolean, isCompletion: Boolean = false) {
    if (!enabled) return
    soundScope.launch {
      try {
        val sampleRate = 22050
        val durationSec = if (isCompletion) 0.14 else 0.045
        val numSamples = (sampleRate * durationSec).toInt()
        val freq = if (isCompletion) 880.0 else 660.0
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

        track.write(samples, 0, samples.size)
        track.play()
        Thread.sleep((durationSec * 1000).toLong() + 30L)
        track.stop()
        track.release()
      } catch (_: Exception) {
        // Ignore audio playback errors
      }
    }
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

  fun formatGregorianArabic(date: Date = Date()): String {
    return try {
      val sdf = SimpleDateFormat("EEEE، d MMMM yyyy", Locale("ar"))
      sdf.format(date)
    } catch (_: Exception) {
      SimpleDateFormat("yyyy-MM-dd", Locale.US).format(date)
    }
  }

  fun formatHijriArabic(date: Date = Date()): String {
    return try {
      val calendar = IslamicCalendar(ULocale("ar-SA@calendar=islamic-umalqura"))
      calendar.time = date
      val day = calendar.get(IslamicCalendar.DAY_OF_MONTH)
      val monthIndex = calendar.get(IslamicCalendar.MONTH)
      val year = calendar.get(IslamicCalendar.YEAR)
      val monthName = islamicMonths.getOrElse(monthIndex) { "" }
      "$day $monthName $year هـ"
    } catch (_: Exception) {
      ""
    }
  }

  fun smartRecommendedCategoryId(): String {
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return when {
      hour < 12 -> "morning"
      hour >= 15 -> "evening"
      else -> ""
    }
  }
}
