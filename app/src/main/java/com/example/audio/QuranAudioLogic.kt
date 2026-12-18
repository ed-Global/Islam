package com.example.audio

import com.example.model.AudioRepeatMode
import com.example.model.AyahTimingEntry
import com.example.model.LastListenSnapshot
import com.example.model.toArabicIndicDigits

/**
 * Pure, JVM-testable logic for Quran audio navigation, ayah-timestamp mapping,
 * local-vs-remote source selection, sleep timer math, and service lifecycle decisions.
 */
object QuranAudioLogic {

  const val SLEEP_FADE_DURATION_MS = 15_000L
  const val MIN_SLEEP_MINUTES = 1
  const val MAX_SLEEP_MINUTES = 999
  const val REPEAT_INFINITE = 0

  /**
   * Returns the official timing entry for [ayahId] if present in source-provided [timings].
   * Never estimates or fabricates timestamps.
   */
  fun findTimingForAyah(
    timings: List<AyahTimingEntry>,
    ayahId: Int,
  ): AyahTimingEntry? {
    if (timings.isEmpty() || ayahId <= 0) return null
    return timings.firstOrNull { it.ayahId == ayahId && it.endMs > it.startMs }
  }

  /**
   * Maps a (surah, ayah) to its exact playback start position in ms from source-provided [timings].
   */
  fun findStartPositionForAyah(
    timings: List<AyahTimingEntry>,
    ayahId: Int,
  ): Long? = findTimingForAyah(timings, ayahId)?.startMs?.coerceAtLeast(0L)

  /**
   * Maps a playback position in ms to the currently active ayah number using source-provided [timings].
   * Returns null if [timings] is empty or position is before the first valid segment.
   */
  fun findAyahAtPositionMs(
    timings: List<AyahTimingEntry>,
    positionMs: Long,
  ): Int? {
    if (timings.isEmpty()) return null
    val pos = positionMs.coerceAtLeast(0L)
    val sorted = timings.sortedWith(compareBy<AyahTimingEntry> { it.startMs }.thenBy { it.ayahId })

    // Exact match within [startMs, endMs)
    for (entry in sorted) {
      if (pos >= entry.startMs && pos < entry.endMs) {
        return entry.ayahId
      }
    }

    // If position sits in a small gap between ayahs, report the latest started ayah
    var lastStarted: AyahTimingEntry? = null
    for (entry in sorted) {
      if (pos >= entry.startMs) {
        lastStarted = entry
      } else {
        break
      }
    }
    if (lastStarted != null) {
      return lastStarted.ayahId
    }

    return sorted.first().ayahId
  }

  /**
   * Determines whether the next surah should be played automatically after [currentSurahId] completes.
   * Stops after Surah An-Nas (114) unless [repeatMode] is [AudioRepeatMode.REPEAT_ALL].
   */
  fun resolveNextSurahOnCompletion(
    currentSurahId: Int,
    autoAdvanceEnabled: Boolean,
    repeatMode: AudioRepeatMode,
    sleepTimerUntilSurahEnd: Boolean,
  ): Int? {
    if (sleepTimerUntilSurahEnd) return null
    val clamped = currentSurahId.coerceIn(1, 114)
    return when (repeatMode) {
      AudioRepeatMode.REPEAT_SURAH -> clamped
      AudioRepeatMode.REPEAT_ALL -> if (clamped < 114) clamped + 1 else 1
      AudioRepeatMode.OFF -> {
        if (!autoAdvanceEnabled) null
        else if (clamped < 114) clamped + 1
        else null
      }
    }
  }

  /**
   * Determines the target surah for the manual "Next Surah" button.
   */
  fun resolveManualNextSurahId(
    currentSurahId: Int,
    repeatMode: AudioRepeatMode,
  ): Int? {
    val clamped = currentSurahId.coerceIn(1, 114)
    return when {
      clamped < 114 -> clamped + 1
      repeatMode == AudioRepeatMode.REPEAT_ALL -> 1
      else -> null
    }
  }

  /**
   * Determines the target surah for the manual "Previous Surah" button.
   */
  fun resolveManualPrevSurahId(
    currentSurahId: Int,
    repeatMode: AudioRepeatMode,
  ): Int? {
    val clamped = currentSurahId.coerceIn(1, 114)
    return when {
      clamped > 1 -> clamped - 1
      repeatMode == AudioRepeatMode.REPEAT_ALL -> 114
      else -> null
    }
  }

  /**
   * Chooses whether playback should use a local offline file instead of remote streaming.
   * Always prefers local when a valid downloaded file exists for the requested reciter/quality,
   * or when offline and any local copy exists for the surah.
   */
  fun shouldUseLocalSource(
    exactLocalPath: String?,
    anyOfflinePath: String?,
    isNetworkAvailable: Boolean,
  ): String? {
    if (!exactLocalPath.isNullOrBlank()) return exactLocalPath
    if (!isNetworkAvailable && !anyOfflinePath.isNullOrBlank()) return anyOfflinePath
    return null
  }

  /**
   * Formats a repeat count for Arabic UI labels (`0` or negative = infinite/"مفتوح").
   */
  fun formatRepeatLabelAr(repeatCount: Int): String =
    if (repeatCount <= 0) "مفتوح" else "${toArabicIndicDigits(repeatCount)}×"

  /**
   * Decides whether the foreground media playback service should remain active.
   * Never leaves the service alive when there is no active audio or after sleep timer / user stop.
   */
  fun shouldKeepServiceAlive(
    isPlaying: Boolean,
    isBuffering: Boolean,
    hasPreparedSession: Boolean,
    sleepTimerExpired: Boolean,
    stoppedByUser: Boolean,
    playlistFinished: Boolean,
  ): Boolean {
    if (stoppedByUser || sleepTimerExpired || playlistFinished) return false
    return isPlaying || isBuffering || hasPreparedSession
  }

  /**
   * Validates a last-listen snapshot before saving or restoring.
   */
  fun isValidLastListenSnapshot(snapshot: LastListenSnapshot?): Boolean {
    if (snapshot == null) return false
    return snapshot.surahId in 1..114 &&
      snapshot.surahNameAr.isNotBlank() &&
      snapshot.positionMs >= 0L &&
      snapshot.durationMs >= 0L
  }
}

object SleepTimerMath {

  /**
   * Validates user-entered sleep timer minutes (`1..999`). Returns null if invalid.
   */
  fun validateMinutes(rawInput: String): Int? {
    val normalized = rawInput.trim().map { ch ->
      when (ch) {
        in '٠'..'٩' -> ('0' + (ch - '٠'))
        in '۰'..'۹' -> ('0' + (ch - '۰'))
        else -> ch
      }
    }.joinToString("")
    val parsed = normalized.toIntOrNull() ?: return null
    return parsed.takeIf { it in QuranAudioLogic.MIN_SLEEP_MINUTES..QuranAudioLogic.MAX_SLEEP_MINUTES }
  }

  fun computeEndEpochMs(nowEpochMs: Long, minutes: Int): Long {
    val clamped = minutes.coerceIn(QuranAudioLogic.MIN_SLEEP_MINUTES, QuranAudioLogic.MAX_SLEEP_MINUTES)
    return nowEpochMs + clamped * 60_000L
  }

  fun addMinutesToEndEpochMs(currentEndEpochMs: Long, nowEpochMs: Long, extraMinutes: Int): Long {
    val base = maxOf(currentEndEpochMs, nowEpochMs)
    return base + extraMinutes.coerceAtLeast(1) * 60_000L
  }

  fun remainingMs(endEpochMs: Long?, nowEpochMs: Long): Long {
    if (endEpochMs == null || endEpochMs <= 0L) return 0L
    return (endEpochMs - nowEpochMs).coerceAtLeast(0L)
  }

  fun remainingSeconds(endEpochMs: Long?, nowEpochMs: Long): Int {
    val rem = remainingMs(endEpochMs, nowEpochMs)
    if (rem <= 0L) return 0
    return ((rem + 999L) / 1000L).toInt()
  }

  /**
   * Computes smooth linear volume attenuation factor `[0f..1f]` during the last 15 seconds.
   * Returns `1f` when more than 15s remain, `0f` when expired.
   */
  fun fadeVolumeFactor(remainingMs: Long): Float {
    if (remainingMs <= 0L) return 0f
    if (remainingMs >= QuranAudioLogic.SLEEP_FADE_DURATION_MS) return 1f
    return (remainingMs.toFloat() / QuranAudioLogic.SLEEP_FADE_DURATION_MS.toFloat()).coerceIn(0f, 1f)
  }

  fun formatCountdownClock(remainingSeconds: Int): String {
    val safe = remainingSeconds.coerceAtLeast(0)
    val mins = safe / 60
    val secs = safe % 60
    return String.format(java.util.Locale.US, "%02d:%02d", mins, secs)
  }
}
