package com.example

import com.example.audio.Mp3HeaderAnalysis
import com.example.audio.PerAyahAudioStore
import com.example.audio.PerAyahSourceType
import com.example.audio.PerAyahSurahManifest
import com.example.audio.QuranAudioLogic
import com.example.audio.SeekPointDiagnostic
import com.example.audio.SyncAccuracyReport
import com.example.audio.SyncDiagnosticsLogic
import com.example.model.AyahTimingEntry
import com.example.model.getStandardSurahVerseCount
import java.io.File
import kotlin.io.path.createTempDirectory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncAccuracyAndPerAyahTest {

  private fun syntheticDurations(count: Int, seedBaseMs: Long = 3_200L): List<Long> =
    List(count) { idx -> seedBaseMs + ((idx * 373L) % 6_500L) }

  private fun writeSyntheticMp3Frame(
    out: java.io.ByteArrayOutputStream,
    bitrateIdx: Int,
    sampleRateIdx: Int = 0, // 44100 Hz
    payloadMarker: ByteArray? = null,
  ) {
    // MPEG1 Layer III bitrate table
    val bitrates = intArrayOf(0, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320, 0)
    val br = bitrates[bitrateIdx]
    val frameLen = (144 * br * 1000) / 44_100
    val frame = ByteArray(frameLen)
    frame[0] = 0xFF.toByte()
    frame[1] = 0xFB.toByte() // MPEG1, Layer III, no CRC
    frame[2] = ((bitrateIdx shl 4) or (sampleRateIdx shl 2)).toByte()
    frame[3] = 0x00.toByte()
    if (payloadMarker != null && payloadMarker.size + 36 < frame.size) {
      System.arraycopy(payloadMarker, 0, frame, 36, payloadMarker.size)
    }
    out.write(frame)
  }

  @Test
  fun baqarah_globalPositionRoundTrip_startMiddleEnd_exactZeroDrift() {
    val durations = syntheticDurations(getStandardSurahVerseCount(2), 4_500L)
    assertEquals(286, durations.size)
    val total = durations.sum()

    val sampleAyahs = listOf(1, 2, 143, 255, 285, 286)
    for (ayah in sampleAyahs) {
      val startGlobal = PerAyahAudioStore.computeGlobalPositionMs(ayah, 0L, durations)
      val resolvedStart = PerAyahAudioStore.resolveAyahFromGlobalPositionMs(2, startGlobal, durations)
      assertNotNull(resolvedStart)
      assertEquals(2, resolvedStart!!.surahId)
      assertEquals(ayah, resolvedStart.ayahId)
      assertEquals(0L, resolvedStart.offsetWithinAyahMs)
      assertEquals(total, resolvedStart.totalDurationMs)

      val midOffset = durations[ayah - 1] / 2L
      val midGlobal = PerAyahAudioStore.computeGlobalPositionMs(ayah, midOffset, durations)
      val resolvedMid = PerAyahAudioStore.resolveAyahFromGlobalPositionMs(2, midGlobal, durations)
      assertEquals(ayah, resolvedMid?.ayahId)
      assertEquals(midOffset, resolvedMid?.offsetWithinAyahMs)
    }

    // Boundary transition: 1ms before ayah 144 -> ayah 143; exact start of ayah 144 -> ayah 144
    val start144 = PerAyahAudioStore.computeGlobalPositionMs(144, 0L, durations)
    assertEquals(143, PerAyahAudioStore.resolveAyahFromGlobalPositionMs(2, start144 - 1L, durations)?.ayahId)
    assertEquals(144, PerAyahAudioStore.resolveAyahFromGlobalPositionMs(2, start144, durations)?.ayahId)

    // Beyond total clamps safely to last ayah
    val clampedEnd = PerAyahAudioStore.resolveAyahFromGlobalPositionMs(2, total + 5_000L, durations)
    assertEquals(286, clampedEnd?.ayahId)
    assertEquals(total, clampedEnd?.globalPositionMs)
  }

  @Test
  fun all114Surahs_perAyahConsistencyAndTotalVerses() {
    var totalVerses = 0
    for (surahId in 1..114) {
      val count = getStandardSurahVerseCount(surahId)
      assertTrue("Surah $surahId must have positive verse count", count > 0)
      totalVerses += count

      val durations = syntheticDurations(count, 2_000L + surahId * 17L)
      val expectedTotal = durations.sum()
      var prevGlobal = -1L

      for (ayah in 1..count) {
        val g = PerAyahAudioStore.computeGlobalPositionMs(ayah, 0L, durations)
        assertTrue("Monotonic global position failed for $surahId:$ayah", g > prevGlobal)
        prevGlobal = g
        val back = PerAyahAudioStore.resolveAyahFromGlobalPositionMs(surahId, g, durations)
        assertNotNull(back)
        assertEquals(surahId, back!!.surahId)
        assertEquals(ayah, back.ayahId)
        assertEquals(0L, back.offsetWithinAyahMs)
        assertEquals(expectedTotal, back.totalDurationMs)
      }

      val lastEnd = PerAyahAudioStore.computeGlobalPositionMs(count, durations.last(), durations)
      assertEquals(expectedTotal, lastEnd)
    }
    assertEquals(PerAyahAudioStore.TOTAL_QURAN_AYAHS, totalVerses)
  }

  @Test
  fun manifestEncodeDecode_roundTripAndValidation() {
    val tmp = createTempDirectory("per_ayah_test").toFile()
    try {
      val store = PerAyahAudioStore(tmp)
      val durations = syntheticDurations(7, 3_000L)
      val manifest = PerAyahSurahManifest(
        reciterKey = "qc_7",
        surahId = 1,
        source = PerAyahSourceType.QURAN_COM_BY_CHAPTER,
        expectedVerseCount = 7,
        ayahDurationsMs = durations,
        totalBytes = 120_000L,
        savedAtMillis = 1_700_000_000_000L,
      )
      assertTrue(PerAyahAudioStore.isValidManifest(manifest))
      val encoded = PerAyahAudioStore.encodeManifest(manifest)
      val decoded = PerAyahAudioStore.decodeManifest(encoded)
      assertEquals(manifest, decoded)

      // Reject mismatched verse count
      val wrongCount = manifest.copy(expectedVerseCount = 6, ayahDurationsMs = durations.take(6))
      assertFalse(PerAyahAudioStore.isValidManifest(wrongCount))
      assertNull(PerAyahAudioStore.decodeManifest(PerAyahAudioStore.encodeManifest(wrongCount)))

      // Reject zero/negative duration
      val zeroDur = manifest.copy(ayahDurationsMs = listOf(0L) + durations.drop(1))
      assertFalse(PerAyahAudioStore.isValidManifest(zeroDur))

      // Missing files -> readValidatedManifest returns null
      assertTrue(store.saveManifest(manifest))
      assertNull(store.readValidatedManifest("qc_7", 1))

      // Write all 7 valid files >= MIN_VALID_AYAH_BYTES -> validated manifest succeeds
      for (ayah in 1..7) {
        val f = store.ayahFile("qc_7", 1, ayah)
        f.parentFile?.mkdirs()
        f.writeBytes(ByteArray(1024) { 0x55 })
      }
      val validated = store.readValidatedManifest("qc_7", 1)
      assertNotNull(validated)
      assertEquals(setOf(1), store.listReadySurahIds("qc_7"))
      assertEquals(mapOf("qc_7" to 1), store.countReadySurahsByReciter(setOf("qc_7")))
    } finally {
      tmp.deleteRecursively()
    }
  }

  @Test
  fun estimateFullQuranBytes_scalesFromRealSample() {
    val sampleBytes = 100_000L
    val sampleCount = 10
    val estimate = PerAyahAudioStore.estimateFullQuranBytes(sampleBytes, sampleCount)
    assertEquals(10_000L * PerAyahAudioStore.TOTAL_QURAN_AYAHS, estimate)
    assertEquals(0L, PerAyahAudioStore.estimateFullQuranBytes(0L, 10))
    assertEquals(0L, PerAyahAudioStore.estimateFullQuranBytes(1000L, 0))
  }

  @Test
  fun timingDurationMatch_strictHalfPercentGate() {
    val passExact = SyncDiagnosticsLogic.evaluateTimingDurationMatch(100_000L, 100_000L)
    assertTrue(passExact.matchesWithinHalfPercent)
    assertEquals(0.0, passExact.diffPercent, 0.0001)

    val passBoundary = SyncDiagnosticsLogic.evaluateTimingDurationMatch(100_500L, 100_000L)
    assertTrue(passBoundary.matchesWithinHalfPercent)

    val failOver = SyncDiagnosticsLogic.evaluateTimingDurationMatch(100_501L, 100_000L)
    assertFalse(failOver.matchesWithinHalfPercent)

    val failLarge = SyncDiagnosticsLogic.evaluateTimingDurationMatch(1_120_000L, 1_000_000L)
    assertFalse(failLarge.matchesWithinHalfPercent)
    assertEquals(12.0, failLarge.diffPercent, 0.01)

    val invalid = SyncDiagnosticsLogic.evaluateTimingDurationMatch(0L, 100_000L)
    assertFalse(invalid.matchesWithinHalfPercent)
  }

  @Test
  fun selectTenDistributedAyahs_and_detectGrowingDrift() {
    val timings = (1..286).map { ayah ->
      val start = (ayah - 1) * 5_000L
      AyahTimingEntry(surahId = 2, ayahId = ayah, startMs = start, endMs = start + 5_000L)
    }
    val selected = SyncDiagnosticsLogic.selectTenDistributedAyahs(timings)
    assertEquals(10, selected.size)
    assertEquals(1, selected.first().ayahId)
    assertEquals(286, selected.last().ayahId)
    assertTrue(selected.zipWithNext().all { (a, b) -> a.ayahId < b.ayahId })

    val flatSmallError = selected.mapIndexed { idx, e ->
      SeekPointDiagnostic(e.ayahId, e.startMs, e.startMs + 25L, 25L)
    }
    assertFalse(SyncDiagnosticsLogic.detectGrowingDrift(flatSmallError))

    val growingError = selected.mapIndexed { idx, e ->
      val drift = idx * 140L
      SeekPointDiagnostic(e.ayahId, e.startMs, e.startMs + drift, drift)
    }
    assertTrue(SyncDiagnosticsLogic.detectGrowingDrift(growingError))
  }

  @Test
  fun analyzeMp3FileBytes_detectsCbrAndVbrHeaders() {
    val tmp = createTempDirectory("mp3_scan_test").toFile()
    try {
      // CBR 128 kbps (idx 9)
      val cbrOut = java.io.ByteArrayOutputStream()
      repeat(10) { writeSyntheticMp3Frame(cbrOut, bitrateIdx = 9) }
      val cbrFile = File(tmp, "cbr.mp3").apply { writeBytes(cbrOut.toByteArray()) }
      val cbrRes = SyncDiagnosticsLogic.analyzeMp3FileBytes(cbrFile)
      assertFalse(cbrRes.isVbr)
      assertEquals(128, cbrRes.minBitrateKbps)
      assertEquals(128, cbrRes.maxBitrateKbps)

      // VBR without Xing/VBRI seek table
      val vbrRawOut = java.io.ByteArrayOutputStream()
      repeat(5) { idx ->
        writeSyntheticMp3Frame(vbrRawOut, bitrateIdx = 7 + (idx % 4))
      }
      val vbrRawFile = File(tmp, "vbr_no_table.mp3").apply { writeBytes(vbrRawOut.toByteArray()) }
      val vbrRawRes = SyncDiagnosticsLogic.analyzeMp3FileBytes(vbrRawFile)
      assertTrue(vbrRawRes.isVbr)
      assertFalse(vbrRawRes.hasXingOrInfoHeader)
      assertFalse(vbrRawRes.hasVbriHeader)

      // VBR with Xing header
      val vbrXingOut = java.io.ByteArrayOutputStream()
      writeSyntheticMp3Frame(vbrXingOut, bitrateIdx = 9, payloadMarker = "Xing".toByteArray())
      writeSyntheticMp3Frame(vbrXingOut, bitrateIdx = 11)
      val vbrXingFile = File(tmp, "vbr_xing.mp3").apply { writeBytes(vbrXingOut.toByteArray()) }
      val vbrXingRes = SyncDiagnosticsLogic.analyzeMp3FileBytes(vbrXingFile)
      assertTrue(vbrXingRes.isVbr)
      assertTrue(vbrXingRes.hasXingOrInfoHeader)

      // VBR with VBRI header
      val vbrVbriOut = java.io.ByteArrayOutputStream()
      writeSyntheticMp3Frame(vbrVbriOut, bitrateIdx = 8, payloadMarker = "VBRI".toByteArray())
      writeSyntheticMp3Frame(vbrVbriOut, bitrateIdx = 12)
      val vbrVbriFile = File(tmp, "vbr_vbri.mp3").apply { writeBytes(vbrVbriOut.toByteArray()) }
      val vbrVbriRes = SyncDiagnosticsLogic.analyzeMp3FileBytes(vbrVbriFile)
      assertTrue(vbrVbriRes.isVbr)
      assertTrue(vbrVbriRes.hasVbriHeader)

      // Diagnosis flags VBR without seek table
      val cause = SyncDiagnosticsLogic.diagnoseRootCause(
        isPerAyahMode = false,
        header = vbrRawRes,
        durationDiffMs = 0L,
        timingMatch = SyncDiagnosticsLogic.evaluateTimingDurationMatch(102_000L, 100_000L),
        driftGrows = true,
        maxSeekErrorMs = 1_260L,
      )
      assertTrue(cause.contains("VBR"))
      assertTrue(cause.contains("0.5"))
      assertTrue(cause.contains("انحراف متراكم"))

      val reportText = SyncDiagnosticsLogic.formatReportText(
        SyncAccuracyReport(
          surahId = 2,
          surahNameAr = "البقرة",
          reciterName = "مشاري العفاسي",
          audioModeLabelAr = "ملف سورة كاملة (قديم)",
          headerAnalysis = vbrRawRes,
          playerReportedDurationMs = 100_000L,
          extractorActualDurationMs = 100_000L,
          durationDiffMs = 0L,
          timingMatch = SyncDiagnosticsLogic.evaluateTimingDurationMatch(102_000L, 100_000L),
          seekPoints = listOf(SeekPointDiagnostic(1, 0L, 0L, 0L)),
          driftGrowsWithPosition = true,
          speedResults = emptyList(),
          rootCauseSummaryAr = cause,
        ),
      )
      assertTrue(reportText.contains("البقرة"))
      assertTrue(reportText.contains("Xing/VBRI"))
    } finally {
      tmp.deleteRecursively()
    }
  }

  @Test
  fun speeds_seek_repeat_and_basmalahRules() {
    val timings = listOf(
      AyahTimingEntry(surahId = 18, ayahId = 1, startMs = 3_800L, endMs = 8_000L),
      AyahTimingEntry(surahId = 18, ayahId = 2, startMs = 8_000L, endMs = 14_000L),
      AyahTimingEntry(surahId = 18, ayahId = 3, startMs = 14_000L, endMs = 19_000L),
    )

    // Simulated media clock progression at 1x, 1.5x, 2x (50ms poll interval)
    for (speed in listOf(1.0f, 1.5f, 2.0f)) {
      val mediaStepMs = (50f * speed).toLong() // 50ms, 75ms, 100ms — all <= 150ms!
      assertTrue("Media step at ${speed}x must be <= 150ms", mediaStepMs <= 150L)

      val posBefore = 8_000L - mediaStepMs
      val posAfter = 8_000L
      assertEquals(1, QuranAudioLogic.resolveSyncedAyahPosition(18, timings, posBefore)?.ayahId)
      assertEquals(2, QuranAudioLogic.resolveSyncedAyahPosition(18, timings, posAfter)?.ayahId)
    }

    // Play-from-ayah seek accuracy (exact start boundary)
    assertEquals(8_000L, QuranAudioLogic.findStartPositionForAyah(timings, 2))
    assertEquals(14_000L, QuranAudioLogic.findStartPositionForAyah(timings, 3))

    // Repeat back to ayah 1
    assertEquals(3_800L, QuranAudioLogic.findStartPositionForAyah(timings, 1))
    assertEquals(1, QuranAudioLogic.resolveSyncedAyahPosition(18, timings, 3_800L)?.ayahId)

    // Basmalah rules: Al-Fatihah (1) verse 1 IS Basmalah, At-Tawbah (9) has NO Basmalah, Al-Kahf (18) HAS pre-ayah-1 Basmalah
    val fatihahTimings = listOf(AyahTimingEntry(surahId = 1, ayahId = 1, startMs = 500L, endMs = 3_500L))
    assertFalse(QuranAudioLogic.isRecitingBasmalahAtPositionMs(1, fatihahTimings, 200L))
    assertFalse(QuranAudioLogic.isRecitingBasmalahAtPositionMs(9, fatihahTimings, 200L))
    assertTrue(QuranAudioLogic.isRecitingBasmalahAtPositionMs(18, timings, 1_500L))
    assertFalse(QuranAudioLogic.isRecitingBasmalahAtPositionMs(18, timings, 3_800L))
  }
}
