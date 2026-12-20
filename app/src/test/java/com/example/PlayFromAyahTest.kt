package com.example

import com.example.audio.QuranAudioLogic
import com.example.model.AyahTimingEntry
import com.example.model.MissingAyahTimingPrompt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayFromAyahTest {

  private fun buildTimings(surahId: Int, totalAyahs: Int, stepMs: Long = 4_000L, basmalahOffsetMs: Long = 0L): List<AyahTimingEntry> {
    return (1..totalAyahs).map { ayah ->
      val start = basmalahOffsetMs + (ayah - 1) * stepMs
      AyahTimingEntry(
        surahId = surahId,
        ayahId = ayah,
        startMs = start,
        endMs = start + stepMs,
      )
    }
  }

  @Test
  fun testStartPositionForFirstMiddleLastAcrossRequiredSurahs() {
    data class Case(val surahId: Int, val name: String, val total: Int, val mid: Int, val basmalahOffset: Long)
    val cases = listOf(
      Case(1, "الفاتحة", 7, 4, 0L),
      Case(112, "الإخلاص", 4, 2, 2_500L),
      Case(18, "الكهف", 110, 55, 3_000L),
      Case(36, "يس", 83, 42, 2_800L),
      Case(2, "البقرة", 286, 255, 3_200L),
    )

    for (c in cases) {
      val timings = buildTimings(c.surahId, c.total, stepMs = 5_000L, basmalahOffsetMs = c.basmalahOffset)

      val first = QuranAudioLogic.findStartPositionForAyah(timings, 1)
      val mid = QuranAudioLogic.findStartPositionForAyah(timings, c.mid)
      val last = QuranAudioLogic.findStartPositionForAyah(timings, c.total)

      assertEquals("${c.name} first ayah", c.basmalahOffset, first)
      assertEquals("${c.name} mid ayah ${c.mid}", c.basmalahOffset + (c.mid - 1) * 5_000L, mid)
      assertEquals("${c.name} last ayah ${c.total}", c.basmalahOffset + (c.total - 1) * 5_000L, last)

      // Out-of-range ayah must return null, never 0ms
      assertNull("${c.name} ayah 0", QuranAudioLogic.findStartPositionForAyah(timings, 0))
      assertNull("${c.name} ayah beyond end", QuranAudioLogic.findStartPositionForAyah(timings, c.total + 1))
    }
  }

  @Test
  fun testMissingOrInvalidTimingsNeverFallbackToZero() {
    assertNull(QuranAudioLogic.findStartPositionForAyah(emptyList(), 1))
    assertNull(QuranAudioLogic.findStartPositionForAyah(emptyList(), 255))

    val invalidEntry = listOf(
      AyahTimingEntry(surahId = 2, ayahId = 255, startMs = 10_000L, endMs = 10_000L),
      AyahTimingEntry(surahId = 2, ayahId = 256, startMs = 20_000L, endMs = 15_000L),
    )
    assertNull(QuranAudioLogic.findStartPositionForAyah(invalidEntry, 255))
    assertNull(QuranAudioLogic.findStartPositionForAyah(invalidEntry, 256))

    val prompt = MissingAyahTimingPrompt(surahId = 18, surahNameAr = "الكهف", ayahId = 55)
    assertEquals("تعذّر تحديد موضع هذه الآية في الصوت", prompt.messageAr)
    assertEquals(18, prompt.surahId)
    assertEquals(55, prompt.ayahId)
  }

  @Test
  fun testResolveReaderPlayActionPrioritizesSelectedAyah() {
    // Selecting ayah 255 in Al-Baqarah while stopped -> play from ayah 255
    val action1 = QuranAudioLogic.resolveReaderPlayAction(
      surahId = 2,
      activeSurahId = null,
      activeAyahId = null,
      selectedAyahId = 255,
      isSameSurahActive = false,
      lastListenSurahId = 2,
      lastListenPositionMs = 45_000L,
    )
    assertEquals(QuranAudioLogic.ReaderPlayAction.PlayFromAyah(255), action1)

    // Selecting ayah 10 while surah 18 is actively playing ayah 3 -> jump to ayah 10
    val action2 = QuranAudioLogic.resolveReaderPlayAction(
      surahId = 18,
      activeSurahId = 18,
      activeAyahId = 3,
      selectedAyahId = 10,
      isSameSurahActive = true,
      lastListenSurahId = 18,
      lastListenPositionMs = 12_000L,
    )
    assertEquals(QuranAudioLogic.ReaderPlayAction.PlayFromAyah(10), action2)

    // Selecting the exact same active ayah -> toggle play/pause
    val action3 = QuranAudioLogic.resolveReaderPlayAction(
      surahId = 36,
      activeSurahId = 36,
      activeAyahId = 42,
      selectedAyahId = 42,
      isSameSurahActive = true,
      lastListenSurahId = 36,
      lastListenPositionMs = 99_000L,
    )
    assertEquals(QuranAudioLogic.ReaderPlayAction.ToggleCurrent, action3)
  }

  @Test
  fun testResolveReaderPlayActionWithoutSelectionResumesOrStartsAtZero() {
    val resume = QuranAudioLogic.resolveReaderPlayAction(
      surahId = 36,
      activeSurahId = null,
      activeAyahId = null,
      selectedAyahId = null,
      isSameSurahActive = false,
      lastListenSurahId = 36,
      lastListenPositionMs = 120_000L,
    )
    assertEquals(QuranAudioLogic.ReaderPlayAction.PlayFromPosition(120_000L), resume)

    val startFresh = QuranAudioLogic.resolveReaderPlayAction(
      surahId = 112,
      activeSurahId = null,
      activeAyahId = null,
      selectedAyahId = null,
      isSameSurahActive = false,
      lastListenSurahId = 36,
      lastListenPositionMs = 120_000L,
    )
    assertEquals(QuranAudioLogic.ReaderPlayAction.PlayFromPosition(0L), startFresh)

    val toggle = QuranAudioLogic.resolveReaderPlayAction(
      surahId = 1,
      activeSurahId = 1,
      activeAyahId = 4,
      selectedAyahId = null,
      isSameSurahActive = true,
      lastListenSurahId = 1,
      lastListenPositionMs = 5_000L,
    )
    assertEquals(QuranAudioLogic.ReaderPlayAction.ToggleCurrent, toggle)
  }

  @Test
  fun testShouldReuseActiveTimings() {
    val timings = buildTimings(surahId = 18, totalAyahs = 110)

    assertTrue(
      QuranAudioLogic.shouldReuseActiveTimings(
        activeSurahId = 18,
        targetSurahId = 18,
        activeReciterKey = "qc_mishary",
        targetReciterKey = "qc_mishary",
        activeTimings = timings,
        targetAyahId = 55,
      ),
    )

    assertFalse(
      QuranAudioLogic.shouldReuseActiveTimings(
        activeSurahId = 18,
        targetSurahId = 18,
        activeReciterKey = "qc_mishary",
        targetReciterKey = "qc_husary",
        activeTimings = timings,
        targetAyahId = 55,
      ),
    )

    assertFalse(
      QuranAudioLogic.shouldReuseActiveTimings(
        activeSurahId = 18,
        targetSurahId = 36,
        activeReciterKey = "qc_mishary",
        targetReciterKey = "qc_mishary",
        activeTimings = timings,
        targetAyahId = 10,
      ),
    )

    assertFalse(
      QuranAudioLogic.shouldReuseActiveTimings(
        activeSurahId = 18,
        targetSurahId = 18,
        activeReciterKey = "qc_mishary",
        targetReciterKey = "qc_mishary",
        activeTimings = timings,
        targetAyahId = 111,
      ),
    )
  }

  @Test
  fun testLocalVsStreamedSourceSelectionWithTimings() {
    val localPath = "/data/user/0/app/files/audio/002.mp3"
    assertEquals(
      localPath,
      QuranAudioLogic.shouldUseLocalSource(
        exactLocalPath = localPath,
        anyOfflinePath = null,
        isNetworkAvailable = true,
      ),
    )
    assertEquals(
      localPath,
      QuranAudioLogic.shouldUseLocalSource(
        exactLocalPath = null,
        anyOfflinePath = localPath,
        isNetworkAvailable = false,
      ),
    )
    assertEquals(
      localPath,
      QuranAudioLogic.shouldUseLocalSource(
        exactLocalPath = null,
        anyOfflinePath = localPath,
        isNetworkAvailable = true,
      ),
    )
    assertNotNull(
      QuranAudioLogic.findStartPositionForAyah(buildTimings(2, 286, stepMs = 3_000L), 286),
    )
  }
}
