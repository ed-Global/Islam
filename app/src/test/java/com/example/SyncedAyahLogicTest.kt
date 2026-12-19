package com.example

import com.example.audio.QuranAudioLogic
import com.example.model.AyahTimingEntry
import com.example.model.SyncedAyahDisplayMode
import com.example.model.WordTimingSegment
import com.example.util.QuranAudioJsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncedAyahLogicTest {

  @Test
  fun parseQuranComSegments_parsesValidWordSegmentsAndIgnoresInvalidOnes() {
    val json = """
      {
        "audio_file": {
          "id": 1,
          "chapter_id": 1,
          "audio_url": "https://download.quranicaudio.com/quran/mishaari_raashid_al_3afaasee/001.mp3",
          "timestamps": [
            {
              "verse_key": "1:1",
              "timestamp_from": 0,
              "timestamp_to": 3500,
              "segments": [[1, 0, 800], [2, 800, 1700], [3, 1700, 2600], [4, 2600, 3500], [0, 100, 200], [5, 3000, 2900]]
            },
            {
              "verse_key": "1:2",
              "timestamp_from": 3500,
              "timestamp_to": 7200,
              "segments": []
            }
          ]
        }
      }
    """.trimIndent()

    val entries = QuranAudioJsonParser.parseQuranComChapterSegmentsJson(json, surahId = 1)
    assertEquals(2, entries.size)
    assertEquals(4, entries[0].wordSegments.size)
    assertEquals(WordTimingSegment(1, 0L, 800L), entries[0].wordSegments[0])
    assertEquals(WordTimingSegment(4, 2600L, 3500L), entries[0].wordSegments[3])
    assertTrue(entries[1].wordSegments.isEmpty())
  }

  @Test
  fun resolveSyncedAyahPosition_handlesBoundariesSpeedSeekAndRepeatUsingMediaTime() {
    val timings = listOf(
      AyahTimingEntry(
        surahId = 2,
        ayahId = 1,
        startMs = 4_000L,
        endMs = 9_000L,
        wordSegments = listOf(
          WordTimingSegment(1, 4_000L, 6_000L),
          WordTimingSegment(2, 6_000L, 9_000L),
        ),
      ),
      AyahTimingEntry(
        surahId = 2,
        ayahId = 2,
        startMs = 9_000L,
        endMs = 15_000L,
      ),
      AyahTimingEntry(
        surahId = 2,
        ayahId = 3,
        startMs = 15_500L, // small gap 15_000..15_500
        endMs = 20_000L,
      ),
    )

    // Pre-ayah-1 Basmalah window for Surah 2
    val basmalah = QuranAudioLogic.resolveSyncedAyahPosition(2, timings, 1_500L)
    assertNotNull(basmalah)
    assertTrue(basmalah!!.isRecitingBasmalah)
    assertNull(basmalah.activeWordIndex)

    // Exact boundary at start of ayah 1
    val atStart1 = QuranAudioLogic.resolveSyncedAyahPosition(2, timings, 4_000L)
    assertEquals(1, atStart1?.ayahId)
    assertFalse(atStart1?.isRecitingBasmalah ?: true)
    assertEquals(1, atStart1?.activeWordIndex)

    // Inside second word of ayah 1
    val word2 = QuranAudioLogic.resolveSyncedAyahPosition(2, timings, 7_200L)
    assertEquals(1, word2?.ayahId)
    assertEquals(2, word2?.activeWordIndex)

    // Seek forward directly to ayah 2 boundary
    val seek2 = QuranAudioLogic.resolveSyncedAyahPosition(2, timings, 9_000L)
    assertEquals(2, seek2?.ayahId)
    assertNull(seek2?.activeWordIndex)

    // Small gap between ayah 2 and 3 holds ayah 2
    val inGap = QuranAudioLogic.resolveSyncedAyahPosition(2, timings, 15_200L)
    assertEquals(2, inGap?.ayahId)

    // Repeat/seek backward to ayah 1 still resolves cleanly
    val repeatBack = QuranAudioLogic.resolveSyncedAyahPosition(2, timings, 4_500L)
    assertEquals(1, repeatBack?.ayahId)
    assertEquals(1, repeatBack?.activeWordIndex)

    // Media time beyond end stays safely on last ayah
    val pastEnd = QuranAudioLogic.resolveSyncedAyahPosition(2, timings, 99_000L)
    assertEquals(3, pastEnd?.ayahId)
  }

  @Test
  fun basmalahRule_respectsFatihahAndTawbah() {
    val timingsWithIntro = listOf(AyahTimingEntry(surahId = 1, ayahId = 1, startMs = 1_200L, endMs = 4_000L))
    // Al-Fatihah (1): verse 1 IS Basmalah -> never separate Basmalah window
    assertFalse(QuranAudioLogic.isRecitingBasmalahAtPositionMs(1, timingsWithIntro, 500L))
    // At-Tawbah (9): no Basmalah
    assertFalse(QuranAudioLogic.isRecitingBasmalahAtPositionMs(9, timingsWithIntro, 500L))
    // Other surah (36): has intro > 500ms -> true before first ayah start
    assertTrue(QuranAudioLogic.isRecitingBasmalahAtPositionMs(36, timingsWithIntro, 500L))
    assertFalse(QuranAudioLogic.isRecitingBasmalahAtPositionMs(36, timingsWithIntro, 1_200L))
    // Empty timings -> never guesses
    assertFalse(QuranAudioLogic.isRecitingBasmalahAtPositionMs(36, emptyList(), 500L))
  }

  @Test
  fun computeSyncedAyahFontSizeSp_handlesLongAyahsWithoutOverflowOrTinyText() {
    val shortSize = QuranAudioLogic.computeSyncedAyahFontSizeSp(30f, charCount = 40)
    val kursySize = QuranAudioLogic.computeSyncedAyahFontSizeSp(30f, charCount = 290)
    val daynSize = QuranAudioLogic.computeSyncedAyahFontSizeSp(30f, charCount = 650)
    val minFloor = QuranAudioLogic.computeSyncedAyahFontSizeSp(18f, charCount = 1_200)

    assertEquals(30f, shortSize, 0.01f)
    assertTrue(kursySize < shortSize)
    assertTrue(daynSize < kursySize)
    assertTrue(daynSize >= QuranAudioLogic.SYNCED_MIN_FONT_SIZE_SP)
    assertEquals(QuranAudioLogic.SYNCED_MIN_FONT_SIZE_SP, minFloor, 0.01f)
  }

  @Test
  fun syncedAyahDisplayMode_defaultsToSingleAyah() {
    assertEquals(SyncedAyahDisplayMode.SINGLE_AYAH, SyncedAyahDisplayMode.fromId(null))
    assertEquals(SyncedAyahDisplayMode.SINGLE_AYAH, SyncedAyahDisplayMode.fromId("unknown"))
    assertEquals(SyncedAyahDisplayMode.SCROLLING_LIST, SyncedAyahDisplayMode.fromId("scrolling_list"))
  }
}
