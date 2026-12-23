package com.example.ui.components

import com.example.model.AudioRepeatMode
import com.example.model.SurahDownloadProgress
import com.example.model.toArabicIndicDigits
import java.util.Locale

enum class QuranPlayerLayoutMode {
  WIDE,
  COMPACT,
}

enum class QuranPlayerDownloadVisual {
  NOT_DOWNLOADED,
  DOWNLOADING,
  DOWNLOADED,
}

data class QuranPlayerDownloadDisplay(
  val visual: QuranPlayerDownloadVisual,
  val labelAr: String,
  val contentDescriptionAr: String,
  val progressFraction: Float?,
)

/**
 * Pure drag state for deferred seeking: updates only the displayed position during drag, and
 * emits a seek target strictly on finger lift ([onDragFinished]).
 */
data class QuranPlayerSeekDragState(
  val isDragging: Boolean = false,
  val dragPositionMs: Long = 0L,
) {
  fun displayedPositionMs(playerPositionMs: Long, durationMs: Long): Long {
    val maxMs = durationMs.coerceAtLeast(0L)
    val raw = if (isDragging) dragPositionMs else playerPositionMs
    return raw.coerceIn(0L, maxMs)
  }

  fun onDragChange(newPositionMs: Long, durationMs: Long): QuranPlayerSeekDragState {
    val maxMs = durationMs.coerceAtLeast(0L)
    return copy(
      isDragging = true,
      dragPositionMs = newPositionMs.coerceIn(0L, maxMs),
    )
  }

  fun onDragFinished(durationMs: Long): Pair<QuranPlayerSeekDragState, Long?> {
    if (!isDragging) return this to null
    val target = dragPositionMs.coerceIn(0L, durationMs.coerceAtLeast(0L))
    return QuranPlayerSeekDragState(isDragging = false, dragPositionMs = 0L) to target
  }

  fun reset(): QuranPlayerSeekDragState = QuranPlayerSeekDragState()
}

object QuranPlayerBarLogic {

  const val WIDE_MIN_WIDTH_DP = 600f
  const val WIDE_MIN_HEIGHT_DP = 400f

  val SPEED_OPTIONS: List<Float> = listOf(0.75f, 1.0f, 1.25f, 1.5f)

  /**
   * Returns [QuranPlayerLayoutMode.WIDE] when [widthDp] >= 600 and [heightDp] >= 400,
   * otherwise [QuranPlayerLayoutMode.COMPACT].
   */
  fun layoutModeFor(widthDp: Float, heightDp: Float): QuranPlayerLayoutMode =
    if (widthDp >= WIDE_MIN_WIDTH_DP && heightDp >= WIDE_MIN_HEIGHT_DP) {
      QuranPlayerLayoutMode.WIDE
    } else {
      QuranPlayerLayoutMode.COMPACT
    }

  /**
   * Phone landscape detection: horizontal wide bar is used without volume slider and with compact
   * vertical height.
   */
  fun isCompactLandscape(widthDp: Float, heightDp: Float): Boolean =
    widthDp >= WIDE_MIN_WIDTH_DP && heightDp < WIDE_MIN_HEIGHT_DP

  /**
   * Formats duration in milliseconds as `mm:ss`, or `h:mm:ss` when >= 1 hour.
   * Negative values are clamped to 0 (`00:00`).
   */
  fun formatPlayerTime(ms: Long): String {
    val totalSeconds = ms.coerceAtLeast(0L) / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
      String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
      String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
  }

  /**
   * Safe progress fraction in `0f..1f`. Returns `0f` when [durationMs] <= 0.
   */
  fun progressFraction(positionMs: Long, durationMs: Long): Float {
    if (durationMs <= 0L) return 0f
    return (positionMs.coerceAtLeast(0L).toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
  }

  /**
   * Returns `"الآية x من y"` when total duration is unavailable (e.g., per-ayah playback).
   */
  fun ayahProgressLabel(currentAyah: Int?, totalAyahs: Int?): String? {
    val ayah = currentAyah ?: return null
    if (ayah <= 0) return null
    val total = totalAyahs ?: 0
    return if (total > 0) {
      val clamped = ayah.coerceIn(1, total)
      "الآية ${toArabicIndicDigits(clamped)} من ${toArabicIndicDigits(total)}"
    } else {
      "الآية ${toArabicIndicDigits(ayah)}"
    }
  }

  fun repeatModeChipLabel(mode: AudioRepeatMode): String = when (mode) {
    AudioRepeatMode.OFF -> "بدون تكرار"
    AudioRepeatMode.REPEAT_SURAH -> "تكرار نفس السورة"
    AudioRepeatMode.REPEAT_ALL -> "تكرار الكل"
  }

  fun repeatModeContentDescription(mode: AudioRepeatMode): String = when (mode) {
    AudioRepeatMode.OFF -> "التكرار: متوقف. اضغط للتبديل إلى تكرار نفس السورة"
    AudioRepeatMode.REPEAT_SURAH -> "التكرار: تكرار نفس السورة. اضغط للتبديل إلى تكرار الكل"
    AudioRepeatMode.REPEAT_ALL -> "التكرار: تكرار الكل. اضغط لإيقاف التكرار"
  }

  fun downloadDisplayFor(
    surahNameAr: String,
    isDownloaded: Boolean,
    downloadProgress: SurahDownloadProgress?,
  ): QuranPlayerDownloadDisplay {
    val targetLabel = if (surahNameAr.isNotBlank()) "سورة $surahNameAr" else "السورة"
    return when {
      downloadProgress != null && downloadProgress.isActive -> {
        val frac = downloadProgress.progressFraction.takeIf { it in 0f..1f }
        val pct = frac?.let { " ${(it * 100f).toInt()}%" }.orEmpty()
        QuranPlayerDownloadDisplay(
          visual = QuranPlayerDownloadVisual.DOWNLOADING,
          labelAr = "جارٍ التنزيل$pct",
          contentDescriptionAr = "جارٍ تنزيل $targetLabel$pct. اضغط لإلغاء التنزيل",
          progressFraction = frac,
        )
      }
      isDownloaded -> QuranPlayerDownloadDisplay(
        visual = QuranPlayerDownloadVisual.DOWNLOADED,
        labelAr = "محمّلة",
        contentDescriptionAr = "$targetLabel محمّلة للاستماع دون إنترنت",
        progressFraction = 1f,
      )
      else -> QuranPlayerDownloadDisplay(
        visual = QuranPlayerDownloadVisual.NOT_DOWNLOADED,
        labelAr = "تنزيل",
        contentDescriptionAr = "تنزيل $targetLabel للاستماع دون إنترنت",
        progressFraction = null,
      )
    }
  }

  fun nextSpeed(currentSpeed: Float): Float {
    val idx = SPEED_OPTIONS.indexOfFirst { kotlin.math.abs(it - currentSpeed) < 0.05f }
    return if (idx < 0 || idx == SPEED_OPTIONS.lastIndex) {
      SPEED_OPTIONS.first()
    } else {
      SPEED_OPTIONS[idx + 1]
    }
  }
}
