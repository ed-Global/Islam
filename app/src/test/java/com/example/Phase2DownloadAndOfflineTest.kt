package com.example

import com.example.audio.QuranDownloadLogic
import com.example.model.AudioQualityTier
import com.example.model.DownloadedSurahAudio
import com.example.model.QuranReciterMoshaf
import com.example.model.ReciterAudioSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase2DownloadAndOfflineTest {

  private fun fakeReciter(key: String, availableSurahs: Set<Int> = emptySet()) = QuranReciterMoshaf(
    key = key,
    source = ReciterAudioSource.QURAN_COM,
    reciterName = "قارئ تجريبي",
    riwayahName = "حفص عن عاصم",
    availableSurahs = availableSurahs,
  )

  private fun fakeDownload(
    reciterKey: String,
    surahId: Int,
    sizeBytes: Long = 100_000L,
  ) = DownloadedSurahAudio(
    id = "${reciterKey}_s${surahId}_high_128",
    reciterKey = reciterKey,
    reciterName = "قارئ",
    riwayahName = "حفص",
    surahId = surahId,
    surahNameAr = "سورة $surahId",
    qualityTier = AudioQualityTier.HIGH,
    bitrateKbps = 128,
    fileName = "${reciterKey}_s${surahId}_high_128.mp3",
    fileSizeBytes = sizeBytes,
    downloadedAtMillis = 1_700_000_000_000L,
  )

  @Test
  fun queueComputesRemainingSurahsAndSkipsAlreadyDownloadedAndRespectsReciterIsolation() {
    val reciterA = fakeReciter("rec_a")
    val downloads = listOf(
      fakeDownload("rec_a", 1, 50_000L),
      fakeDownload("rec_a", 2, 50_000L),
      fakeDownload("rec_b", 3, 50_000L), // different reciter MUST NOT skip surah 3 for reciter A
      fakeDownload("rec_a", 4, 500L), // undersized corrupt entry MUST be re-downloaded
    )
    val remaining = QuranDownloadLogic.computeRemainingSurahIds(
      allSurahIds = listOf(1, 2, 3, 4, 5),
      reciter = reciterA,
      downloaded = downloads,
    )
    assertEquals(listOf(3, 4, 5), remaining)

    val reciterADone = QuranDownloadLogic.downloadedSurahIdsForReciter(downloads, "rec_a")
    assertEquals(setOf(1, 2), reciterADone)

    val reciterBDone = QuranDownloadLogic.downloadedSurahIdsForReciter(downloads, "rec_b")
    assertEquals(setOf(3), reciterBDone)
  }

  @Test
  fun queueRespectsReciterAvailableSurahsSubset() {
    val partialReciter = fakeReciter("rec_partial", availableSurahs = setOf(1, 18, 36, 114))
    val downloads = listOf(fakeDownload("rec_partial", 1))
    val remaining = QuranDownloadLogic.computeRemainingSurahIds(
      allSurahIds = (1..114).toList(),
      reciter = partialReciter,
      downloaded = downloads,
    )
    assertEquals(listOf(18, 36, 114), remaining)
  }

  @Test
  fun exponentialBackoffScalesSafelyAndCapsAtTwentySeconds() {
    assertEquals(1_500L, QuranDownloadLogic.retryDelayMillis(1))
    assertEquals(3_000L, QuranDownloadLogic.retryDelayMillis(2))
    assertEquals(6_000L, QuranDownloadLogic.retryDelayMillis(3))
    assertEquals(12_000L, QuranDownloadLogic.retryDelayMillis(4))
    assertEquals(20_000L, QuranDownloadLogic.retryDelayMillis(5))
    assertEquals(20_000L, QuranDownloadLogic.retryDelayMillis(10))
  }

  @Test
  fun freeSpaceValidationRequiresEstimatePlusSafetyBuffer() {
    val buffer = QuranDownloadLogic.SAFETY_FREE_SPACE_BUFFER_BYTES
    val est = 500L * 1024L * 1024L // 500 MB

    assertFalse(QuranDownloadLogic.hasEnoughFreeSpace(0L, est))
    assertFalse(QuranDownloadLogic.hasEnoughFreeSpace(est, est)) // missing buffer
    assertFalse(QuranDownloadLogic.hasEnoughFreeSpace(est + buffer - 1L, est))
    assertTrue(QuranDownloadLogic.hasEnoughFreeSpace(est + buffer, est))
    assertTrue(QuranDownloadLogic.hasEnoughFreeSpace(est + buffer + 100_000_000L, est))

    // Unknown estimate (0L) still requires > buffer free
    assertFalse(QuranDownloadLogic.hasEnoughFreeSpace(buffer - 1L, 0L))
    assertTrue(QuranDownloadLogic.hasEnoughFreeSpace(buffer + 1L, 0L))
  }

  @Test
  fun offlineModeSkipsUndownloadedSurahsAndWrapsOnlyWhenAllowed() {
    val downloaded = setOf(1, 18, 36, 67)

    // Next without wrap
    assertEquals(18, QuranDownloadLogic.resolveNextOfflineSurahId(1, downloaded, allowWrapAround = false))
    assertEquals(36, QuranDownloadLogic.resolveNextOfflineSurahId(20, downloaded, allowWrapAround = false))
    assertNull(QuranDownloadLogic.resolveNextOfflineSurahId(67, downloaded, allowWrapAround = false))
    assertNull(QuranDownloadLogic.resolveNextOfflineSurahId(114, downloaded, allowWrapAround = false))

    // Next with wrap
    assertEquals(1, QuranDownloadLogic.resolveNextOfflineSurahId(67, downloaded, allowWrapAround = true))

    // Prev without/with wrap
    assertEquals(18, QuranDownloadLogic.resolvePrevOfflineSurahId(36, downloaded, allowWrapAround = false))
    assertNull(QuranDownloadLogic.resolvePrevOfflineSurahId(1, downloaded, allowWrapAround = false))
    assertEquals(67, QuranDownloadLogic.resolvePrevOfflineSurahId(1, downloaded, allowWrapAround = true))

    // Empty downloads always returns null
    assertNull(QuranDownloadLogic.resolveNextOfflineSurahId(1, emptySet(), allowWrapAround = true))
    assertNull(QuranDownloadLogic.resolvePrevOfflineSurahId(1, emptySet(), allowWrapAround = true))
  }

  @Test
  fun totalBytesAndArabicMegabyteFormattingAreAccurate() {
    val downloads = listOf(
      fakeDownload("a", 1, 2L * 1024L * 1024L),
      fakeDownload("b", 2, 3L * 1024L * 1024L + 512L * 1024L),
    )
    val total = QuranDownloadLogic.computeTotalDownloadedBytes(downloads)
    assertEquals(5L * 1024L * 1024L + 512L * 1024L, total)
    assertEquals("5.5 م.ب", QuranDownloadLogic.formatMegabytesAr(total))
    assertEquals("120 م.ب", QuranDownloadLogic.formatMegabytesAr(120L * 1024L * 1024L))
    assertEquals("512 ك.ب", QuranDownloadLogic.formatMegabytesAr(512L * 1024L))
  }
}
