package com.example

import com.example.audio.QuranDownloadLogic
import com.example.model.AudioQualityTier
import com.example.model.AudioRepeatMode
import com.example.model.DownloadedSurahAudio
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReciterIsolationTest {

  private fun sampleDownload(
    id: String,
    reciterKey: String,
    reciterName: String,
    surahId: Int,
    surahNameAr: String = "سورة $surahId",
    riwayahName: String = "حفص عن عاصم",
    fileSizeBytes: Long = 1024L * 1024L,
    fileName: String = "${reciterKey}_$surahId.mp3",
    downloadedAtMillis: Long = 1000L,
  ) = DownloadedSurahAudio(
    id = id,
    reciterKey = reciterKey,
    reciterName = reciterName,
    riwayahName = riwayahName,
    surahId = surahId,
    surahNameAr = surahNameAr,
    qualityTier = AudioQualityTier.HIGH,
    bitrateKbps = 128,
    fileName = fileName,
    fileSizeBytes = fileSizeBytes,
    downloadedAtMillis = downloadedAtMillis,
  )

  @Test
  fun groupDownloadsByReciter_separatesCountsAndBytesAndOrdersDescending() {
    val downloads = listOf(
      sampleDownload("a1", "reciter_a", "القارئ أ", 1, fileSizeBytes = 2_000_000L),
      sampleDownload("b1", "reciter_b", "القارئ ب", 1, fileSizeBytes = 1_500_000L),
      sampleDownload("b2", "reciter_b", "القارئ ب", 2, fileSizeBytes = 3_500_000L),
      sampleDownload("b3", "reciter_b", "القارئ ب", 36, fileSizeBytes = 2_000_000L),
      sampleDownload("b2_dup", "reciter_b", "القارئ ب", 2, fileSizeBytes = 500_000L, downloadedAtMillis = 2000L),
    )

    val groups = QuranDownloadLogic.groupDownloadsByReciter(downloads)
    assertEquals(2, groups.size)

    // Reciter B has 3 unique surahs so comes first
    val first = groups[0]
    assertEquals("reciter_b", first.reciterKey)
    assertEquals(3, first.uniqueSurahCount)
    assertEquals(7_500_000L, first.totalBytes)
    assertEquals(listOf(1, 2, 2, 36), first.items.map { it.surahId })

    val second = groups[1]
    assertEquals("reciter_a", second.reciterKey)
    assertEquals(1, second.uniqueSurahCount)
    assertEquals(2_000_000L, second.totalBytes)
  }

  @Test
  fun migrateLegacyBlankReciterKeys_assignsFallbackWithoutAlteringFiles() {
    val legacy = listOf(
      sampleDownload(
        id = "old_1",
        reciterKey = "",
        reciterName = "",
        surahId = 18,
        fileName = "legacy_kahf.mp3",
        fileSizeBytes = 8_000_000L,
      ),
      sampleDownload(
        id = "new_1",
        reciterKey = "husary",
        reciterName = "محمود خليل الحصري",
        surahId = 2,
        fileName = "husary_2.mp3",
        fileSizeBytes = 12_000_000L,
      ),
    )

    val result = QuranDownloadLogic.migrateLegacyBlankReciterKeys(
      records = legacy,
      fallbackReciterKey = "alafasy",
      fallbackReciterName = "مشاري راشد العفاسي",
    )

    assertEquals(1, result.migratedCount)
    val migrated = result.records.first { it.id == "old_1" }
    assertEquals("alafasy", migrated.reciterKey)
    assertEquals("مشاري راشد العفاسي", migrated.reciterName)
    assertEquals("legacy_kahf.mp3", migrated.fileName)
    assertEquals(8_000_000L, migrated.fileSizeBytes)
    assertEquals(18, migrated.surahId)

    val untouched = result.records.first { it.id == "new_1" }
    assertEquals("husary", untouched.reciterKey)
    assertEquals("محمود خليل الحصري", untouched.reciterName)
  }

  @Test
  fun migrateLegacyBlankReciterKeys_usesUnknownFallbackWhenDefaultBlank() {
    val legacy = listOf(
      sampleDownload(id = "old_2", reciterKey = "   ", reciterName = "", surahId = 36),
    )
    val result = QuranDownloadLogic.migrateLegacyBlankReciterKeys(
      records = legacy,
      fallbackReciterKey = "",
      fallbackReciterName = "",
    )
    assertEquals(1, result.migratedCount)
    assertEquals("legacy_unknown", result.records.first().reciterKey)
    assertEquals("قارئ غير محدد", result.records.first().reciterName)
  }

  @Test
  fun perReciterStatusAndLookup_neverMixReciters() {
    val downloads = listOf(
      sampleDownload("a_2", "reciter_a", "القارئ أ", 2),
      sampleDownload("a_18", "reciter_a", "القارئ أ", 18),
      sampleDownload("b_1", "reciter_b", "القارئ ب", 1),
    )

    val idsForA = QuranDownloadLogic.downloadedSurahIdsForReciter(downloads, "reciter_a")
    val idsForB = QuranDownloadLogic.downloadedSurahIdsForReciter(downloads, "reciter_b")

    assertTrue(2 in idsForA)
    assertFalse(2 in idsForB)
    assertTrue(1 in idsForB)
    assertFalse(1 in idsForA)

    assertNotNull(QuranDownloadLogic.findOfflineDownloadForReciterAndSurah(downloads, "reciter_a", 2))
    assertNull(QuranDownloadLogic.findOfflineDownloadForReciterAndSurah(downloads, "reciter_b", 2))
    assertNull(QuranDownloadLogic.findOfflineDownloadForReciterAndSurah(downloads, "", 2))
  }

  @Test
  fun resolveNextOfflineSurahOnCompletion_respectsSelectedReciterAndModes() {
    val reciterBDownloaded = setOf(1, 36, 114)

    // Auto-advance skips non-downloaded surahs strictly within reciter B
    assertEquals(
      36,
      QuranDownloadLogic.resolveNextOfflineSurahOnCompletion(
        currentSurahId = 1,
        downloadedSurahIdsForReciter = reciterBDownloaded,
        autoAdvanceEnabled = true,
        repeatMode = AudioRepeatMode.OFF,
      ),
    )
    // At last downloaded surah with repeat OFF -> stops (null)
    assertNull(
      QuranDownloadLogic.resolveNextOfflineSurahOnCompletion(
        currentSurahId = 114,
        downloadedSurahIdsForReciter = reciterBDownloaded,
        autoAdvanceEnabled = true,
        repeatMode = AudioRepeatMode.OFF,
      ),
    )
    // Repeat ALL wraps strictly to first downloaded surah of reciter B
    assertEquals(
      1,
      QuranDownloadLogic.resolveNextOfflineSurahOnCompletion(
        currentSurahId = 114,
        downloadedSurahIdsForReciter = reciterBDownloaded,
        autoAdvanceEnabled = true,
        repeatMode = AudioRepeatMode.REPEAT_ALL,
      ),
    )
    // Repeat SURAH replays current surah only if downloaded for reciter B
    assertEquals(
      36,
      QuranDownloadLogic.resolveNextOfflineSurahOnCompletion(
        currentSurahId = 36,
        downloadedSurahIdsForReciter = reciterBDownloaded,
        autoAdvanceEnabled = false,
        repeatMode = AudioRepeatMode.REPEAT_SURAH,
      ),
    )
    assertNull(
      QuranDownloadLogic.resolveNextOfflineSurahOnCompletion(
        currentSurahId = 2,
        downloadedSurahIdsForReciter = reciterBDownloaded,
        autoAdvanceEnabled = true,
        repeatMode = AudioRepeatMode.REPEAT_SURAH,
      ),
    )
    // Auto-advance OFF & repeat OFF -> stops
    assertNull(
      QuranDownloadLogic.resolveNextOfflineSurahOnCompletion(
        currentSurahId = 1,
        downloadedSurahIdsForReciter = reciterBDownloaded,
        autoAdvanceEnabled = false,
        repeatMode = AudioRepeatMode.OFF,
      ),
    )
  }
}
