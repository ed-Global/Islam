package com.example.audio

import com.example.model.AudioPlayerUiState
import com.example.model.AudioRepeatMode
import com.example.model.AyahTimingEntry
import com.example.model.DownloadedSurahAudio
import com.example.model.LastListenSnapshot
import com.example.model.QuranReciterMoshaf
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
   * Maps a playback position in ms to the 1-indexed active word index using official source-provided
   * [AyahTimingEntry.wordSegments]. Returns null when the source provides no word segments.
   */
  fun findWordAtPositionMs(
    timing: AyahTimingEntry?,
    positionMs: Long,
  ): Int? {
    val segments = timing?.wordSegments
    if (segments.isNullOrEmpty()) return null
    val pos = positionMs.coerceAtLeast(0L)
    for (seg in segments) {
      if (pos >= seg.startMs && pos < seg.endMs) {
        return seg.wordIndex
      }
    }
    var lastStarted: com.example.model.WordTimingSegment? = null
    for (seg in segments) {
      if (pos >= seg.startMs) {
        lastStarted = seg
      } else {
        break
      }
    }
    return lastStarted?.wordIndex
  }

  /**
   * Determines from real source timestamps whether playback is currently in the pre-ayah-1
   * Basmalah recitation window. Never guesses:
   * - Surah Al-Fatihah (1): verse 1 IS the Basmalah -> returns false.
   * - Surah At-Tawbah (9): no Basmalah -> returns false.
   * - Other surahs: returns true only when first timing starts after 500ms and positionMs < firstStartMs.
   */
  fun isRecitingBasmalahAtPositionMs(
    surahId: Int,
    timings: List<AyahTimingEntry>,
    positionMs: Long,
  ): Boolean {
    if (surahId == 1 || surahId == 9 || timings.isEmpty()) return false
    val firstStartMs = timings.minOfOrNull { it.startMs } ?: return false
    if (firstStartMs <= 500L) return false
    val pos = positionMs.coerceAtLeast(0L)
    return pos < firstStartMs
  }

  /**
   * Single source of truth converting media playback position into synced (surah, ayah, word, basmalah).
   * Never estimates or fabricates timestamps.
   */
  fun resolveSyncedAyahPosition(
    surahId: Int?,
    timings: List<AyahTimingEntry>,
    positionMs: Long,
  ): com.example.model.SyncedAyahPosition? {
    if (surahId == null || surahId !in 1..114 || timings.isEmpty()) return null
    val safePos = positionMs.coerceAtLeast(0L)
    val basmalah = isRecitingBasmalahAtPositionMs(surahId, timings, safePos)
    val ayahId = findAyahAtPositionMs(timings, safePos) ?: return null
    val timing = findTimingForAyah(timings, ayahId)
    val wordIndex = if (basmalah) null else findWordAtPositionMs(timing, safePos)
    return com.example.model.SyncedAyahPosition(
      surahId = surahId,
      ayahId = ayahId,
      positionMs = safePos,
      activeWordIndex = wordIndex,
      isRecitingBasmalah = basmalah,
    )
  }

  sealed class ReaderPlayAction {
    data object ToggleCurrent : ReaderPlayAction()
    data class PlayFromAyah(val ayahId: Int) : ReaderPlayAction()
    data class PlayFromPosition(val startPositionMs: Long) : ReaderPlayAction()
  }

  /**
   * Decides what the reader's play button should do:
   * 1) If an ayah is selected and not already actively playing that exact ayah, play from it.
   * 2) If this surah is already active in full-surah playback, toggle play/pause.
   * 3) Otherwise resume from the last saved position for this surah, or start at 0ms.
   */
  fun resolveReaderPlayAction(
    surahId: Int,
    activeSurahId: Int?,
    activeAyahId: Int?,
    selectedAyahId: Int?,
    isSameSurahActive: Boolean,
    lastListenSurahId: Int?,
    lastListenPositionMs: Long,
  ): ReaderPlayAction {
    if (selectedAyahId != null && selectedAyahId > 0) {
      if (isSameSurahActive && activeSurahId == surahId && activeAyahId == selectedAyahId) {
        return ReaderPlayAction.ToggleCurrent
      }
      return ReaderPlayAction.PlayFromAyah(selectedAyahId)
    }
    if (isSameSurahActive && activeSurahId == surahId) {
      return ReaderPlayAction.ToggleCurrent
    }
    if (lastListenSurahId == surahId && lastListenPositionMs > 0L) {
      return ReaderPlayAction.PlayFromPosition(lastListenPositionMs)
    }
    return ReaderPlayAction.PlayFromPosition(0L)
  }

  fun shouldReuseActiveTimings(
    activeSurahId: Int?,
    targetSurahId: Int,
    activeReciterKey: String,
    targetReciterKey: String,
    activeTimings: List<AyahTimingEntry>,
    targetAyahId: Int,
  ): Boolean {
    return activeSurahId == targetSurahId &&
      activeReciterKey.isNotBlank() &&
      activeReciterKey == targetReciterKey &&
      activeTimings.isNotEmpty() &&
      findStartPositionForAyah(activeTimings, targetAyahId) != null
  }

  const val SYNCED_MIN_FONT_SIZE_SP = 18f
  const val SYNCED_MAX_FONT_SIZE_SP = 42f
  const val SYNCED_DEFAULT_FONT_SIZE_SP = 28f
  const val SYNCED_FONT_STEP_SP = 2f

  /**
   * Auto-scales font size down slightly for long verses (e.g., Ayat al-Kursi or Al-Baqarah 282)
   * while guaranteeing a readable floor so text is never truncated or unreadably tiny.
   */
  fun computeSyncedAyahFontSizeSp(
    baseFontSizeSp: Float,
    charCount: Int,
  ): Float {
    val safeBase = baseFontSizeSp.coerceIn(SYNCED_MIN_FONT_SIZE_SP, SYNCED_MAX_FONT_SIZE_SP)
    val scale = when {
      charCount <= 90 -> 1.0f
      charCount <= 180 -> 0.88f
      charCount <= 320 -> 0.78f
      charCount <= 520 -> 0.70f
      else -> 0.64f
    }
    return (safeBase * scale).coerceAtLeast(SYNCED_MIN_FONT_SIZE_SP)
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
   * Always prefers a valid downloaded file for the requested reciter/surah regardless of
   * whether network is available or offline mode is enabled.
   */
  fun shouldUseLocalSource(
    exactLocalPath: String?,
    anyOfflinePath: String?,
    isNetworkAvailable: Boolean,
  ): String? {
    if (!exactLocalPath.isNullOrBlank()) return exactLocalPath
    if (!anyOfflinePath.isNullOrBlank()) return anyOfflinePath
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
   * Spotify-like Recents behavior: whenever the user swipes the app away from Recents,
   * stop playback immediately, release player & MediaSession, dismiss the notification,
   * and stop the playback service (even when playing, buffering, paused, or after sleep timer expiry).
   */
  fun shouldStopPlaybackOnTaskRemoved(
    isPlaying: Boolean,
    isBuffering: Boolean,
    hasPreparedSession: Boolean,
    sleepTimerExpired: Boolean,
  ): Boolean = true

  /**
   * Keep the media notification pinned as a foreground notification only while playing or buffering.
   * When paused, detach from foreground so the user can swipe it away to dismiss and stop the service.
   */
  fun shouldKeepForegroundNotificationPinned(
    isPlaying: Boolean,
    isBuffering: Boolean,
  ): Boolean = isPlaying || isBuffering

  /**
   * Decides whether [AdhkarViewModel.onCleared] should release the audio controller.
   * When audio is actively playing, buffering, or paused in a foreground session,
   * keep the controller alive so background playback survives Activity.finish() / Back exit.
   */
  fun shouldReleaseControllerOnViewModelClear(
    keepAliveInBackground: Boolean,
  ): Boolean = !keepAliveInBackground

  /**
   * Decides whether the last listen position should be persisted when the service stops.
   */
  fun shouldSavePositionOnServiceStop(
    surahId: Int?,
    surahNameAr: String,
    positionMs: Long,
  ): Boolean = surahId != null && surahId in 1..114 && surahNameAr.isNotBlank() && positionMs >= 0L

  /**
   * Maps Android KeyEvent media key codes (Bluetooth/wired headsets) to logical playback actions.
   */
  enum class MediaButtonCommand {
    PLAY,
    PAUSE,
    PLAY_PAUSE,
    NEXT,
    PREVIOUS,
    STOP,
  }

  fun resolveMediaButtonCommand(keyCode: Int): MediaButtonCommand? = when (keyCode) {
    126 -> MediaButtonCommand.PLAY         // KeyEvent.KEYCODE_MEDIA_PLAY
    127 -> MediaButtonCommand.PAUSE        // KeyEvent.KEYCODE_MEDIA_PAUSE
    85, 79 -> MediaButtonCommand.PLAY_PAUSE // KEYCODE_MEDIA_PLAY_PAUSE, KEYCODE_HEADSETHOOK
    87 -> MediaButtonCommand.NEXT          // KeyEvent.KEYCODE_MEDIA_NEXT
    88 -> MediaButtonCommand.PREVIOUS      // KeyEvent.KEYCODE_MEDIA_PREVIOUS
    86 -> MediaButtonCommand.STOP          // KeyEvent.KEYCODE_MEDIA_STOP
    else -> null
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

  /**
   * Returns true while an async native seek is still landing so the ticker does not briefly
   * overwrite the UI position back to the old pre-seek timestamp.
   */
  fun shouldIgnorePreSeekPosition(
    reportedPosMs: Long,
    pendingTargetMs: Long,
    pendingUntilMs: Long,
    nowMs: Long,
    toleranceMs: Long = 1_500L,
  ): Boolean {
    if (pendingTargetMs < 0L || nowMs >= pendingUntilMs) return false
    return kotlin.math.abs(reportedPosMs - pendingTargetMs) > toleranceMs
  }

  /**
   * Returns true only when online streaming for memorization mode is permitted:
   * strictly blocked whenever offline mode is enabled, even if network is available.
   */
  fun canStreamMemorizationOnline(
    offlineModeEnabled: Boolean,
    isNetworkAvailable: Boolean,
  ): Boolean = !offlineModeEnabled && isNetworkAvailable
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

enum class PlayPauseAction {
  PLAY_FIRST_SURAH,
  PAUSE,
  RESUME,
  REPREPARE_AND_PLAY,
  IGNORE_DEBOUNCE,
}

object PlayPauseDecisionLogic {
  const val PLAY_PAUSE_DEBOUNCE_MS = 350L

  fun resolveAction(
    activeSurahId: Int?,
    isPlaying: Boolean,
    isBuffering: Boolean,
    hasPreparedPlayer: Boolean,
    lastToggleElapsedMs: Long,
    nowElapsedMs: Long,
    debounceMs: Long = PLAY_PAUSE_DEBOUNCE_MS,
  ): PlayPauseAction {
    if (lastToggleElapsedMs > 0L && (nowElapsedMs - lastToggleElapsedMs) in 0L until debounceMs) {
      return PlayPauseAction.IGNORE_DEBOUNCE
    }
    if (activeSurahId == null) {
      return PlayPauseAction.PLAY_FIRST_SURAH
    }
    if (isPlaying || isBuffering) {
      return PlayPauseAction.PAUSE
    }
    return if (hasPreparedPlayer) {
      PlayPauseAction.RESUME
    } else {
      PlayPauseAction.REPREPARE_AND_PLAY
    }
  }
}

enum class PendingPlaybackIntent {
  NONE,
  PLAY,
  PAUSE,
}

enum class ListenMissingTimingsAction {
  FALLBACK_PER_AYAH_ONLINE,
  SHOW_OFFLINE_MESSAGE,
  SHOW_UNAVAILABLE_MESSAGE,
}

object ListenSyncStateLogic {

  const val OFFLINE_SYNC_UNAVAILABLE_MESSAGE_AR =
    "المزامنة غير متاحة دون اتصال: حمّل توقيتات الآيات أو الملف الصوتي بنمط آية بآية عند توفر الإنترنت."

  /**
   * Pure atomic state merge used by `launchTimingsPrefetch`.
   * Touches ONLY sync fields (`activeAyahTimings`, `activeAyahId`, `activeWordIndex`,
   * `isRecitingBasmalah`, `syncUnavailableReason`) and never overwrites live playback fields
   * (`isBuffering`, `isPlaying`, `durationMs`, `currentPositionMs`, `loadingSurahId`, `loadingAyahId`).
   */
  fun mergePrefetchedSyncIntoUiState(
    current: AudioPlayerUiState,
    isGenerationCurrent: Boolean,
    expectedSurahId: Int,
    expectedReciterKey: String,
    currentReciterKey: String,
    timings: List<AyahTimingEntry>,
    unavailableReason: String?,
  ): AudioPlayerUiState {
    if (!isGenerationCurrent) return current
    if (current.activeSurahId != expectedSurahId) return current
    if (currentReciterKey != expectedReciterKey) return current
    if (current.isPerAyahLocalPlayback) return current

    return if (timings.isNotEmpty()) {
      val synced = QuranAudioLogic.resolveSyncedAyahPosition(
        surahId = expectedSurahId,
        timings = timings,
        positionMs = current.currentPositionMs,
      )
      current.copy(
        activeAyahTimings = timings,
        activeAyahId = synced?.ayahId,
        activeWordIndex = synced?.activeWordIndex,
        isRecitingBasmalah = synced?.isRecitingBasmalah ?: false,
        syncUnavailableReason = null,
      )
    } else {
      current.copy(
        activeAyahTimings = emptyList(),
        activeAyahId = null,
        activeWordIndex = null,
        isRecitingBasmalah = false,
        syncUnavailableReason = unavailableReason,
      )
    }
  }

  /**
   * Decides what the Listen screen should do when neither local nor freshly fetched timings
   * are available for the active surah/reciter.
   */
  fun resolveListenMissingTimingsAction(
    isOfflineMode: Boolean,
    isNetworkAvailable: Boolean,
    isPlayingLocalFile: Boolean,
    supportsPerAyah: Boolean,
  ): ListenMissingTimingsAction {
    val online = !isOfflineMode && isNetworkAvailable
    if (!online) return ListenMissingTimingsAction.SHOW_OFFLINE_MESSAGE
    if (!isPlayingLocalFile && supportsPerAyah) {
      return ListenMissingTimingsAction.FALLBACK_PER_AYAH_ONLINE
    }
    return ListenMissingTimingsAction.SHOW_UNAVAILABLE_MESSAGE
  }

  /**
   * Safely links a downloaded surah item to a reciter entry for timing prefetch when the exact
   * key match is unavailable, without ever associating a different reciter's timings.
   */
  fun resolveReciterForDownloadedPlayback(
    reciters: List<QuranReciterMoshaf>,
    item: DownloadedSurahAudio,
    selectedReciterKey: String,
  ): QuranReciterMoshaf? {
    reciters.firstOrNull { it.key == item.reciterKey }?.let { return it }
    if (item.reciterName.isNotBlank()) {
      reciters.firstOrNull {
        it.reciterName == item.reciterName &&
          (item.riwayahName.isBlank() || it.riwayahName == item.riwayahName)
      }?.let { return it }
      reciters.firstOrNull { it.reciterName == item.reciterName }?.let { return it }
    }
    if (selectedReciterKey == item.reciterKey) {
      return reciters.firstOrNull { it.key == selectedReciterKey }
    }
    return null
  }
}
