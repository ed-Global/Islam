package com.example

import com.example.audio.AyahTimingsStore
import com.example.audio.MissingTimingReason
import com.example.audio.QuranAudioLogic
import com.example.audio.StoredAyahTimings
import com.example.audio.TimingLoadResult
import com.example.audio.TimingSourceType
import com.example.audio.TimingValidationResult
import com.example.model.AudioQualityTier
import com.example.model.AyahTimingEntry
import com.example.model.DownloadedSurahAudio
import com.example.model.QuranReciterMoshaf
import com.example.model.ReciterAudioSource
import com.example.model.WordTimingSegment
import com.example.model.getStandardSurahVerseCount
import com.example.util.QuranAudioJsonParser
import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalFirstAndTimingsStoreTest {

  private fun sampleReciter(key: String = "qcom_7", name: String = "مشاري العفاسي") =
    QuranReciterMoshaf(
      key = key,
      source = ReciterAudioSource.QURAN_COM,
      reciterName = name,
      riwayahName = "حفص عن عاصم",
      quranComChapterReciterId = 7,
      availableSurahs = (1..114).toSet(),
    )

  private fun buildValidEntries(surahId: Int, stepMs: Long = 3_000L): List<AyahTimingEntry> {
    val count = getStandardSurahVerseCount(surahId)
    return (1..count).map { ayah ->
      val start = (ayah - 1) * stepMs
      AyahTimingEntry(
        surahId = surahId,
        ayahId = ayah,
        startMs = start,
        endMs = start + stepMs,
        wordSegments = listOf(
          WordTimingSegment(1, start, start + stepMs / 2),
          WordTimingSegment(2, start + stepMs / 2, start + stepMs),
        ),
      )
    }
  }

  @Test
  fun localFirstSelectionUsesDownloadedFileEvenWhenOnlineAndQualityDiffers() {
    val reciter = sampleReciter()
    val saved = DownloadedSurahAudio(
      id = "${reciter.key}_s18_data_saver_64",
      reciterKey = reciter.key,
      reciterName = reciter.reciterName,
      riwayahName = reciter.riwayahName,
      surahId = 18,
      surahNameAr = "الكهف",
      qualityTier = AudioQualityTier.DATA_SAVER,
      bitrateKbps = 64,
      fileName = "qcom_7_s18_data_saver_64.mp3",
      fileSizeBytes = 12_345_678L,
      downloadedAtMillis = 1_000L,
    )
    val localPath = "/files/quran_audio/downloads/qcom_7_s18_data_saver_64.mp3"

    // Online + different requested quality (HIGH vs saved DATA_SAVER) -> STILL local!
    val resolvedOnline = QuranAudioJsonParser.resolveAudioTrackForReciter(
      reciter = reciter,
      surahId = 18,
      requestedTier = AudioQualityTier.HIGH,
      exactLocalPath = null,
      anyOfflineDownload = saved,
      anyOfflinePath = localPath,
      isNetworkAvailable = true,
    )
    assertNotNull(resolvedOnline)
    assertTrue(resolvedOnline!!.isLocalFile)
    assertEquals(localPath, resolvedOnline.streamOrLocalPath)

    // Offline mode -> STILL local!
    val resolvedOffline = QuranAudioJsonParser.resolveAudioTrackForReciter(
      reciter = reciter,
      surahId = 18,
      requestedTier = AudioQualityTier.HIGHEST,
      exactLocalPath = null,
      anyOfflineDownload = saved,
      anyOfflinePath = localPath,
      isNetworkAvailable = false,
    )
    assertNotNull(resolvedOffline)
    assertTrue(resolvedOffline!!.isLocalFile)
    assertEquals(localPath, resolvedOffline.streamOrLocalPath)
  }

  @Test
  fun switchingRecitersNeverReusesTimingsAcrossReciters() {
    val timings = buildValidEntries(surahId = 18)
    assertFalse(
      QuranAudioLogic.shouldReuseActiveTimings(
        activeSurahId = 18,
        targetSurahId = 18,
        activeReciterKey = "qcom_7",
        targetReciterKey = "qcom_2",
        activeTimings = timings,
        targetAyahId = 10,
      ),
    )
    assertTrue(
      QuranAudioLogic.shouldReuseActiveTimings(
        activeSurahId = 18,
        targetSurahId = 18,
        activeReciterKey = "qcom_7",
        targetReciterKey = "qcom_7",
        activeTimings = timings,
        targetAyahId = 10,
      ),
    )
  }

  @Test
  fun timingsStoreRoundTripSaveReadAndValidation() {
    val dir = Files.createTempDirectory("timings_test").toFile()
    try {
      val store = AyahTimingsStore(dir)
      val entries = buildValidEntries(surahId = 112, stepMs = 2_500L) // Al-Ikhlas: 4 verses
      val stored = StoredAyahTimings(
        reciterKey = "qcom_7",
        surahId = 112,
        source = TimingSourceType.OFFICIAL_QURAN_COM,
        expectedVerseCount = 4,
        entries = entries,
        savedAtMillis = 123_456L,
      )
      assertTrue(store.saveValidated(stored))
      val file = store.fileFor("qcom_7", 112)
      assertTrue(file.isFile)
      assertTrue(file.length() > 0L)

      val loaded = store.readValidated("qcom_7", 112)
      assertTrue(loaded is TimingLoadResult.Ready)
      val ready = (loaded as TimingLoadResult.Ready).data
      assertEquals(AyahTimingsStore.SCHEMA_VERSION, ready.version)
      assertEquals(TimingSourceType.OFFICIAL_QURAN_COM, ready.source)
      assertEquals(4, ready.entries.size)
      assertEquals(5_000L, QuranAudioLogic.findStartPositionForAyah(ready.entries, 3))
      assertEquals(2, ready.entries[2].wordSegments.size)
    } finally {
      dir.deleteRecursively()
    }
  }

  @Test
  fun timingsStoreDeletesCorruptOrTruncatedOrWrongCountOrNonMonotonicFiles() {
    val dir = Files.createTempDirectory("timings_corrupt_test").toFile()
    try {
      val store = AyahTimingsStore(dir)
      val target = store.fileFor("qcom_7", 1)
      target.parentFile?.mkdirs()

      // 1) Truncated/corrupt JSON -> deleted on read
      target.writeText("{\"v\":1,\"r\":\"qcom_7\"", Charsets.UTF_8)
      assertTrue(store.readValidated("qcom_7", 1) is TimingLoadResult.CorruptDeleted)
      assertFalse(target.exists())

      // 2) Wrong schema version -> deleted on read
      target.writeText("{\"v\":99,\"r\":\"qcom_7\",\"s\":1,\"src\":\"official_quran_com\",\"n\":7,\"t\":0,\"e\":[]}", Charsets.UTF_8)
      assertTrue(store.readValidated("qcom_7", 1) is TimingLoadResult.CorruptDeleted)
      assertFalse(target.exists())

      // 3) Verse count mismatch -> rejected on save & deleted if written on disk
      val wrongCount = buildValidEntries(1).dropLast(1)
      assertTrue(AyahTimingsStore.validateTimings(1, 7, wrongCount) is TimingValidationResult.Invalid)
      assertFalse(
        store.saveValidated(
          StoredAyahTimings(
            reciterKey = "qcom_7",
            surahId = 1,
            source = TimingSourceType.OFFICIAL_MP3QURAN,
            expectedVerseCount = 7,
            entries = wrongCount,
          ),
        ),
      )

      // 4) Non-monotonic timestamps -> rejected
      val nonMono = listOf(
        AyahTimingEntry(112, 1, 0L, 2_000L),
        AyahTimingEntry(112, 2, 5_000L, 7_000L),
        AyahTimingEntry(112, 3, 3_000L, 4_000L),
        AyahTimingEntry(112, 4, 7_000L, 9_000L),
      )
      assertTrue(AyahTimingsStore.validateTimings(112, 4, nonMono) is TimingValidationResult.Invalid)

      // 5) endMs <= startMs -> rejected
      val badRange = listOf(
        AyahTimingEntry(112, 1, 0L, 0L),
        AyahTimingEntry(112, 2, 2_000L, 4_000L),
        AyahTimingEntry(112, 3, 4_000L, 6_000L),
        AyahTimingEntry(112, 4, 6_000L, 8_000L),
      )
      assertTrue(AyahTimingsStore.validateTimings(112, 4, badRange) is TimingValidationResult.Invalid)
    } finally {
      dir.deleteRecursively()
    }
  }

  @Test
  fun perAyahLocalDurationsBuilderComputesExactCumulativeTimingsWithoutNetwork() {
    val durations = listOf(2_100L, 3_400L, 2_900L, 4_600L) // Al-Ikhlas (4 ayahs)
    val built = AyahTimingsStore.buildTimingsFromPerAyahDurations(
      reciterKey = "local_per_ayah",
      surahId = 112,
      ayahDurationsMs = durations,
    )
    assertNotNull(built)
    assertEquals(TimingSourceType.LOCAL_FILE_DURATIONS, built!!.source)
    assertEquals(0L, built.entries[0].startMs)
    assertEquals(2_100L, built.entries[0].endMs)
    assertEquals(2_100L, built.entries[1].startMs)
    assertEquals(5_500L, built.entries[1].endMs)
    assertEquals(5_500L, built.entries[2].startMs)
    assertEquals(8_400L, built.entries[2].endMs)
    assertEquals(8_400L, built.entries[3].startMs)
    assertEquals(13_000L, built.entries[3].endMs)

    // Invalid (zero duration or wrong verse count) -> returns null (never estimates!)
    assertNull(
      AyahTimingsStore.buildTimingsFromPerAyahDurations("local_per_ayah", 112, listOf(2_100L, 0L, 2_900L, 4_600L)),
    )
    assertNull(
      AyahTimingsStore.buildTimingsFromPerAyahDurations("local_per_ayah", 112, listOf(2_100L, 3_400L)),
    )
  }

  @Test
  fun backfillDiscoveryTargetsOnlyMissingSurahsAndRespectsOfflineMode() {
    val downloads = mapOf("qcom_7" to setOf(1, 2, 18, 112))
    val alreadyReady = setOf("qcom_7:1", "qcom_7:112")

    // Online + offlineMode OFF -> returns only 2 and 18
    val targets = AyahTimingsStore.findMissingBackfillTargets(
      downloadedByReciter = downloads,
      offlineModeEnabled = false,
      isNetworkAvailable = true,
      hasValidTimings = { k, s -> "$k:$s" in alreadyReady },
    )
    assertEquals(listOf("qcom_7" to 2, "qcom_7" to 18), targets)

    // Offline mode ON -> NEVER fetches
    val offlineModeTargets = AyahTimingsStore.findMissingBackfillTargets(
      downloadedByReciter = downloads,
      offlineModeEnabled = true,
      isNetworkAvailable = true,
      hasValidTimings = { k, s -> "$k:$s" in alreadyReady },
    )
    assertTrue(offlineModeTargets.isEmpty())

    // No network -> NEVER fetches
    val noNetTargets = AyahTimingsStore.findMissingBackfillTargets(
      downloadedByReciter = downloads,
      offlineModeEnabled = false,
      isNetworkAvailable = false,
      hasValidTimings = { k, s -> "$k:$s" in alreadyReady },
    )
    assertTrue(noNetTargets.isEmpty())
  }

  @Test
  fun missingTimingReasonMessagesMatchRequiredArabicTextExactly() {
    assertEquals(
      MissingTimingReason.OFFLINE_MODE_ON,
      AyahTimingsStore.resolveMissingTimingReason(
        offlineModeEnabled = true,
        isNetworkAvailable = false,
        sourceConfirmedUnavailable = false,
      ),
    )
    assertTrue(MissingTimingReason.OFFLINE_MODE_ON.messageAr().contains("وضع عدم الاتصال مفعّل"))

    assertEquals(
      MissingTimingReason.NOT_DOWNLOADED_NO_INTERNET,
      AyahTimingsStore.resolveMissingTimingReason(
        offlineModeEnabled = false,
        isNetworkAvailable = false,
        sourceConfirmedUnavailable = false,
      ),
    )
    assertEquals(
      "مواضع آيات هذه السورة غير محمّلة بعد. سيتم تجهيزها عند توفر الاتصال",
      MissingTimingReason.NOT_DOWNLOADED_NO_INTERNET.messageAr(),
    )

    assertEquals(
      MissingTimingReason.SOURCE_UNAVAILABLE,
      AyahTimingsStore.resolveMissingTimingReason(
        offlineModeEnabled = false,
        isNetworkAvailable = true,
        sourceConfirmedUnavailable = true,
      ),
    )
    assertEquals(
      "غير متوفرة لدى المصدر لهذا القارئ",
      MissingTimingReason.SOURCE_UNAVAILABLE.messageAr(),
    )
  }

  @Test
  fun inspectionReportCoversAll114SurahsAndMeasuresFullQuranSize() {
    val dir = Files.createTempDirectory("timings_114_test").toFile()
    try {
      val store = AyahTimingsStore(dir)
      var totalBytes = 0L
      for (surahId in 1..114) {
        val count = getStandardSurahVerseCount(surahId)
        assertTrue("Expected positive verse count for surah $surahId", count > 0)
        val entries = buildValidEntries(surahId)
        val stored = StoredAyahTimings(
          reciterKey = "qcom_7",
          surahId = surahId,
          source = TimingSourceType.OFFICIAL_QURAN_COM,
          expectedVerseCount = count,
          entries = entries,
        )
        assertTrue(store.saveValidated(stored))
        totalBytes += store.getTimingFileSizeBytes("qcom_7", surahId)
      }

      val report = AyahTimingsStore.inspectReciter114Report(
        downloadedSurahIds = (1..114).toSet(),
        loadTiming = { s -> (store.readValidated("qcom_7", s) as? TimingLoadResult.Ready)?.data },
        timingFileSizeBytes = { s -> store.getTimingFileSizeBytes("qcom_7", s) },
        officialAvailabilityBySurah = (1..114).associateWith { true },
      )
      assertEquals(114, report.size)
      assertTrue(report.all { it.hasLocalAudio && it.hasLocalTimings && it.source == TimingSourceType.OFFICIAL_QURAN_COM })
      assertEquals(totalBytes, store.computeStorageStats("qcom_7").first)
      assertEquals(114, store.computeStorageStats("qcom_7").second)
      // Sanity check exact encoded size of 6,236 ayah timings with 2 word segments each stays compact (< 1.5 MB)
      assertTrue("Expected compact full-Quran timings JSON, got $totalBytes bytes", totalBytes in 100_000L..1_500_000L)
    } finally {
      dir.deleteRecursively()
    }
  }
}
