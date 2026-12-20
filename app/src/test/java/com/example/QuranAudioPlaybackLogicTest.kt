package com.example

import com.example.audio.QuranAudioLogic
import com.example.audio.SleepTimerMath
import com.example.model.AudioRepeatMode
import com.example.model.AyahTimingEntry
import com.example.model.LastListenSnapshot
import com.example.util.QuranAudioJsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuranAudioPlaybackLogicTest {

  @Test
  fun parseQuranComSegmentsAndMapAyahPositionsAccurately() {
    val json = """
      {
        "audio_file": {
          "chapter_id": 1,
          "audio_url": "https://download.quranicaudio.com/qdc/mishari_al_afasy/murattal/1.mp3",
          "timestamps": [
            {"verse_key": "1:1", "timestamp_from": 0, "timestamp_to": 5400},
            {"verse_key": "1:2", "timestamp_from": 5400, "timestamp_to": 10200},
            {"verse_key": "1:3", "timestamp_from": 10200, "timestamp_to": 14000},
            {"verse_key": "1:4", "timestamp_from": 15000, "timestamp_to": 15000}
          ]
        }
      }
    """.trimIndent()

    val timings = QuranAudioJsonParser.parseQuranComChapterSegmentsJson(json, surahId = 1)
    assertEquals(3, timings.size) // invalid zero-length ayah 4 ignored
    assertEquals(0L, QuranAudioLogic.findStartPositionForAyah(timings, 1))
    assertEquals(5400L, QuranAudioLogic.findStartPositionForAyah(timings, 2))
    assertEquals(10200L, QuranAudioLogic.findStartPositionForAyah(timings, 3))
    assertNull(QuranAudioLogic.findStartPositionForAyah(timings, 99))

    assertEquals(1, QuranAudioLogic.findAyahAtPositionMs(timings, 0L))
    assertEquals(1, QuranAudioLogic.findAyahAtPositionMs(timings, 5399L))
    assertEquals(2, QuranAudioLogic.findAyahAtPositionMs(timings, 5400L))
    assertEquals(3, QuranAudioLogic.findAyahAtPositionMs(timings, 12500L))
    assertEquals(3, QuranAudioLogic.findAyahAtPositionMs(timings, 20000L))
  }

  @Test
  fun surahBoundaryNavigationRespectsAutoAdvanceRepeatModeAndSleepUntilEnd() {
    // Completion: stops after An-Nas (114) unless REPEAT_ALL or REPEAT_SURAH
    assertEquals(
      2,
      QuranAudioLogic.resolveNextSurahOnCompletion(1, autoAdvanceEnabled = true, AudioRepeatMode.OFF, false),
    )
    assertNull(
      QuranAudioLogic.resolveNextSurahOnCompletion(114, autoAdvanceEnabled = true, AudioRepeatMode.OFF, false),
    )
    assertNull(
      QuranAudioLogic.resolveNextSurahOnCompletion(5, autoAdvanceEnabled = false, AudioRepeatMode.OFF, false),
    )
    assertEquals(
      5,
      QuranAudioLogic.resolveNextSurahOnCompletion(5, autoAdvanceEnabled = false, AudioRepeatMode.REPEAT_SURAH, false),
    )
    assertEquals(
      1,
      QuranAudioLogic.resolveNextSurahOnCompletion(114, autoAdvanceEnabled = false, AudioRepeatMode.REPEAT_ALL, false),
    )
    // Sleep timer "until end of surah" ALWAYS stops advancing even under REPEAT_ALL
    assertNull(
      QuranAudioLogic.resolveNextSurahOnCompletion(36, autoAdvanceEnabled = true, AudioRepeatMode.REPEAT_ALL, true),
    )

    // Manual next/prev buttons
    assertNull(QuranAudioLogic.resolveManualPrevSurahId(1, AudioRepeatMode.OFF))
    assertEquals(114, QuranAudioLogic.resolveManualPrevSurahId(1, AudioRepeatMode.REPEAT_ALL))
    assertEquals(113, QuranAudioLogic.resolveManualPrevSurahId(114, AudioRepeatMode.OFF))

    assertEquals(2, QuranAudioLogic.resolveManualNextSurahId(1, AudioRepeatMode.OFF))
    assertNull(QuranAudioLogic.resolveManualNextSurahId(114, AudioRepeatMode.OFF))
    assertEquals(1, QuranAudioLogic.resolveManualNextSurahId(114, AudioRepeatMode.REPEAT_ALL))

    // Repeat mode cycling
    assertEquals(AudioRepeatMode.REPEAT_SURAH, AudioRepeatMode.OFF.next())
    assertEquals(AudioRepeatMode.REPEAT_ALL, AudioRepeatMode.REPEAT_SURAH.next())
    assertEquals(AudioRepeatMode.OFF, AudioRepeatMode.REPEAT_ALL.next())
  }

  @Test
  fun localVsRemoteSelectionPrefersOfflineFilesCorrectly() {
    assertEquals(
      "/data/user/0/app/files/s001.mp3",
      QuranAudioLogic.shouldUseLocalSource(
        exactLocalPath = "/data/user/0/app/files/s001.mp3",
        anyOfflinePath = "/data/user/0/app/files/other.mp3",
        isNetworkAvailable = true,
      ),
    )
    assertEquals(
      "/data/user/0/app/files/other.mp3",
      QuranAudioLogic.shouldUseLocalSource(
        exactLocalPath = null,
        anyOfflinePath = "/data/user/0/app/files/other.mp3",
        isNetworkAvailable = false,
      ),
    )
    assertEquals(
      "/data/user/0/app/files/other.mp3",
      QuranAudioLogic.shouldUseLocalSource(
        exactLocalPath = null,
        anyOfflinePath = "/data/user/0/app/files/other.mp3",
        isNetworkAvailable = true,
      ),
    )
    assertNull(
      QuranAudioLogic.shouldUseLocalSource(
        exactLocalPath = null,
        anyOfflinePath = null,
        isNetworkAvailable = false,
      ),
    )
  }

  @Test
  fun sleepTimerValidationWallClockAnd15sFadeCurveWorkCorrectly() {
    assertEquals(1, SleepTimerMath.validateMinutes("1"))
    assertEquals(30, SleepTimerMath.validateMinutes("٣٠"))
    assertEquals(999, SleepTimerMath.validateMinutes("999"))
    assertNull(SleepTimerMath.validateMinutes("0"))
    assertNull(SleepTimerMath.validateMinutes("1000"))
    assertNull(SleepTimerMath.validateMinutes("-5"))
    assertNull(SleepTimerMath.validateMinutes("abc"))

    val now = 1_700_000_000_000L
    val end = SleepTimerMath.computeEndEpochMs(now, 15)
    assertEquals(900, SleepTimerMath.remainingSeconds(end, now))
    assertEquals(890, SleepTimerMath.remainingSeconds(end, now + 10_000L))
    assertEquals(0, SleepTimerMath.remainingSeconds(end, now + 900_000L))

    val extended = SleepTimerMath.addMinutesToEndEpochMs(end, now + 10_000L, 5)
    assertEquals(1_200_000L, extended - now)

    // Smooth fade over last 15 seconds
    assertEquals(1.0f, SleepTimerMath.fadeVolumeFactor(20_000L), 0.001f)
    assertEquals(1.0f, SleepTimerMath.fadeVolumeFactor(15_000L), 0.001f)
    assertEquals(0.5f, SleepTimerMath.fadeVolumeFactor(7_500L), 0.001f)
    assertEquals(0.0f, SleepTimerMath.fadeVolumeFactor(0L), 0.001f)
    assertEquals("05:09", SleepTimerMath.formatCountdownClock(309))
  }

  @Test
  fun lastListenSnapshotValidationRejectsCorruptEntries() {
    val valid = LastListenSnapshot(
      surahId = 18,
      surahNameAr = "الكهف",
      reciterKey = "qcom_7",
      reciterName = "مشاري العفاسي",
      positionMs = 123_456L,
      durationMs = 900_000L,
      ayahId = 12,
      updatedAtMillis = 1_700_000_000_000L,
    )
    assertTrue(QuranAudioLogic.isValidLastListenSnapshot(valid))
    assertFalse(QuranAudioLogic.isValidLastListenSnapshot(valid.copy(surahId = 0)))
    assertFalse(QuranAudioLogic.isValidLastListenSnapshot(valid.copy(surahId = 115)))
    assertFalse(QuranAudioLogic.isValidLastListenSnapshot(valid.copy(surahNameAr = "  ")))
    assertFalse(QuranAudioLogic.isValidLastListenSnapshot(valid.copy(positionMs = -1L)))
    assertFalse(QuranAudioLogic.isValidLastListenSnapshot(null))
  }

  @Test
  fun foregroundServiceLifecycleDeciderNeverLeavesOrphanServiceAlive() {
    assertTrue(
      QuranAudioLogic.shouldKeepServiceAlive(
        isPlaying = true,
        isBuffering = false,
        hasPreparedSession = true,
        sleepTimerExpired = false,
        stoppedByUser = false,
        playlistFinished = false,
      ),
    )
    assertTrue(
      QuranAudioLogic.shouldKeepServiceAlive(
        isPlaying = false,
        isBuffering = true,
        hasPreparedSession = false,
        sleepTimerExpired = false,
        stoppedByUser = false,
        playlistFinished = false,
      ),
    )
    // Paused active session stays alive so notification resume works
    assertTrue(
      QuranAudioLogic.shouldKeepServiceAlive(
        isPlaying = false,
        isBuffering = false,
        hasPreparedSession = true,
        sleepTimerExpired = false,
        stoppedByUser = false,
        playlistFinished = false,
      ),
    )
    // Must stop on sleep timer expiry, user stop, playlist completion, or idle state
    assertFalse(
      QuranAudioLogic.shouldKeepServiceAlive(
        isPlaying = true,
        isBuffering = false,
        hasPreparedSession = true,
        sleepTimerExpired = true,
        stoppedByUser = false,
        playlistFinished = false,
      ),
    )
    assertFalse(
      QuranAudioLogic.shouldKeepServiceAlive(
        isPlaying = true,
        isBuffering = false,
        hasPreparedSession = true,
        sleepTimerExpired = false,
        stoppedByUser = true,
        playlistFinished = false,
      ),
    )
    assertFalse(
      QuranAudioLogic.shouldKeepServiceAlive(
        isPlaying = false,
        isBuffering = false,
        hasPreparedSession = true,
        sleepTimerExpired = false,
        stoppedByUser = false,
        playlistFinished = true,
      ),
    )
    assertFalse(
      QuranAudioLogic.shouldKeepServiceAlive(
        isPlaying = false,
        isBuffering = false,
        hasPreparedSession = false,
        sleepTimerExpired = false,
        stoppedByUser = false,
        playlistFinished = false,
      ),
    )
  }

  @Test
  fun repeatLabelFormatHandlesFiniteAndInfinite() {
    assertEquals("مفتوح", QuranAudioLogic.formatRepeatLabelAr(0))
    assertEquals("مفتوح", QuranAudioLogic.formatRepeatLabelAr(-1))
    assertNotNull(QuranAudioLogic.formatRepeatLabelAr(3))
  }

  @Test
  fun emptyTimingsNeverEstimateAyahPositions() {
    val empty = emptyList<AyahTimingEntry>()
    assertNull(QuranAudioLogic.findStartPositionForAyah(empty, 1))
    assertNull(QuranAudioLogic.findAyahAtPositionMs(empty, 5000L))
  }
}
