package com.example.audio

import com.example.model.DownloadedSurahAudio
import com.example.model.QuranReciterMoshaf
import kotlin.math.min

/**
 * Pure-JVM helpers for downloaded audio file integrity verification,
 * download queue orchestration, retry backoff, disk space checks, and offline mode logic.
 */
object QuranDownloadLogic {

  const val MIN_VALID_AUDIO_BYTES = 2_048L
  const val SAFETY_FREE_SPACE_BUFFER_BYTES = 50L * 1024L * 1024L // 50 MB buffer
  const val MAX_CONCURRENT_DOWNLOADS = 3
  const val MAX_RETRY_ATTEMPTS = 3

  /**
   * Checks whether the downloaded byte count satisfies both minimum valid size
   * and the server-declared Content-Length (when provided).
   */
  fun isCompleteDownloadSize(downloadedBytes: Long, expectedTotalBytes: Long): Boolean {
    if (downloadedBytes < MIN_VALID_AUDIO_BYTES) return false
    if (expectedTotalBytes > 0L && downloadedBytes != expectedTotalBytes) return false
    return true
  }

  /**
   * Validates the leading bytes of a downloaded file to reject HTML/JSON/text error pages
   * even if served with a generic `application/octet-stream` content type.
   * Accepts ID3v2 tags, MPEG audio frame sync words (MP3/AAC ADTS), Ogg, FLAC, RIFF/WAV, and MP4/M4A.
   */
  fun isValidAudioHeaderBytes(header: ByteArray): Boolean {
    if (header.size < 4) return false
    val b0 = header[0].toInt() and 0xFF
    val b1 = header[1].toInt() and 0xFF
    val b2 = header[2].toInt() and 0xFF
    val b3 = header[3].toInt() and 0xFF

    // ID3v2 tag ("ID3")
    if (b0 == 'I'.code && b1 == 'D'.code && b2 == '3'.code) return true
    // MPEG audio frame sync (11 set bits: 0xFF and top 3 bits of b1 set)
    if (b0 == 0xFF && (b1 and 0xE0) == 0xE0) return true
    // Ogg ("OggS")
    if (b0 == 'O'.code && b1 == 'g'.code && b2 == 'g'.code && b3 == 'S'.code) return true
    // FLAC ("fLaC")
    if (b0 == 'f'.code && b1 == 'L'.code && b2 == 'a'.code && b3 == 'C'.code) return true
    // RIFF/WAV ("RIFF")
    if (b0 == 'R'.code && b1 == 'I'.code && b2 == 'F'.code && b3 == 'F'.code) return true
    // MP4/M4A box ("....ftyp")
    if (header.size >= 8 &&
      header[4].toInt() == 'f'.code &&
      header[5].toInt() == 't'.code &&
      header[6].toInt() == 'y'.code &&
      header[7].toInt() == 'p'.code
    ) {
      return true
    }
    return false
  }

  /**
   * Computes exponential backoff delay (ms) for download retry attempts (1-indexed).
   */
  fun retryDelayMillis(attempt: Int): Long {
    val safeAttempt = attempt.coerceAtLeast(1)
    return min(20_000L, 1_500L shl (safeAttempt - 1).coerceAtMost(4))
  }

  /**
   * Computes which surah IDs (1..114) remain to be downloaded for [reciterKey],
   * skipping already-downloaded surahs and honoring [availableSurahs] if non-empty.
   */
  fun computeRemainingSurahIds(
    allSurahIds: List<Int>,
    reciter: QuranReciterMoshaf,
    downloaded: List<DownloadedSurahAudio>,
  ): List<Int> {
    val alreadyDone = downloaded
      .asSequence()
      .filter { it.reciterKey == reciter.key && it.fileSizeBytes >= MIN_VALID_AUDIO_BYTES }
      .map { it.surahId }
      .toSet()
    return allSurahIds
      .filter { it in 1..114 && reciter.supportsSurah(it) && it !in alreadyDone }
      .distinct()
      .sorted()
  }

  /**
   * Checks if device free space is enough for [estimatedBytes] plus a safety buffer.
   */
  fun hasEnoughFreeSpace(
    availableBytes: Long,
    estimatedBytes: Long,
    bufferBytes: Long = SAFETY_FREE_SPACE_BUFFER_BYTES,
  ): Boolean {
    if (availableBytes <= 0L) return false
    if (estimatedBytes <= 0L) return availableBytes > bufferBytes
    return availableBytes >= estimatedBytes + bufferBytes
  }

  /**
   * Given current surah and offline mode, resolves the next downloaded surah when auto-advancing.
   * Returns null if none are downloaded ahead (or when looping is off and end reached).
   */
  fun resolveNextOfflineSurahId(
    currentSurahId: Int,
    downloadedSurahIds: Set<Int>,
    allowWrapAround: Boolean,
  ): Int? {
    if (downloadedSurahIds.isEmpty()) return null
    val clamped = currentSurahId.coerceIn(1, 114)
    val sorted = downloadedSurahIds.filter { it in 1..114 }.sorted()
    if (sorted.isEmpty()) return null
    val nextAfter = sorted.firstOrNull { it > clamped }
    if (nextAfter != null) return nextAfter
    return if (allowWrapAround) sorted.first() else null
  }

  /**
   * Resolves the previous downloaded surah in offline mode.
   */
  fun resolvePrevOfflineSurahId(
    currentSurahId: Int,
    downloadedSurahIds: Set<Int>,
    allowWrapAround: Boolean,
  ): Int? {
    if (downloadedSurahIds.isEmpty()) return null
    val clamped = currentSurahId.coerceIn(1, 114)
    val sorted = downloadedSurahIds.filter { it in 1..114 }.sorted()
    if (sorted.isEmpty()) return null
    val prevBefore = sorted.lastOrNull { it < clamped }
    if (prevBefore != null) return prevBefore
    return if (allowWrapAround) sorted.last() else null
  }

  /**
   * Computes total disk bytes used by all downloaded audio records.
   */
  fun computeTotalDownloadedBytes(downloads: List<DownloadedSurahAudio>): Long =
    downloads.sumOf { it.fileSizeBytes.coerceAtLeast(0L) }

  /**
   * Computes downloaded surah IDs for a specific reciter.
   */
  fun downloadedSurahIdsForReciter(
    downloads: List<DownloadedSurahAudio>,
    reciterKey: String,
  ): Set<Int> = downloads
    .asSequence()
    .filter { it.reciterKey == reciterKey && it.fileSizeBytes >= MIN_VALID_AUDIO_BYTES }
    .map { it.surahId }
    .toSet()

  /**
   * Formats bytes in megabytes using standard decimal MB label in Arabic.
   */
  fun formatMegabytesAr(bytes: Long): String {
    val safe = bytes.coerceAtLeast(0L)
    val mb = safe.toDouble() / (1024.0 * 1024.0)
    return if (mb >= 100.0) {
      String.format(java.util.Locale.US, "%.0f م.ب", mb)
    } else if (mb >= 1.0) {
      String.format(java.util.Locale.US, "%.1f م.ب", mb)
    } else {
      val kb = safe / 1024.0
      String.format(java.util.Locale.US, "%.0f ك.ب", kb)
    }
  }

  /**
   * Grouped download summary for a single reciter.
   */
  data class ReciterDownloadGroup(
    val reciterKey: String,
    val reciterName: String,
    val riwayahName: String,
    val items: List<DownloadedSurahAudio>,
    val totalBytes: Long,
    val uniqueSurahCount: Int,
  )

  /**
   * Result of migrating legacy index entries that have a blank reciterKey.
   */
  data class LegacyMigrationResult(
    val records: List<DownloadedSurahAudio>,
    val migratedCount: Int,
  )

  /**
   * Groups downloaded audio items strictly by [DownloadedSurahAudio.reciterKey],
   * sorting each reciter's surahs ascending by surahId and reciters descending by unique count then bytes.
   */
  fun groupDownloadsByReciter(
    downloads: List<DownloadedSurahAudio>,
  ): List<ReciterDownloadGroup> {
    if (downloads.isEmpty()) return emptyList()
    return downloads
      .filter { it.fileSizeBytes >= MIN_VALID_AUDIO_BYTES }
      .groupBy { it.reciterKey }
      .map { (key, list) ->
        val sortedItems = list.sortedWith(compareBy<DownloadedSurahAudio> { it.surahId }.thenByDescending { it.downloadedAtMillis })
        val firstNamed = sortedItems.firstOrNull { it.reciterName.isNotBlank() }
        val firstRiwayah = sortedItems.firstOrNull { it.riwayahName.isNotBlank() }
        ReciterDownloadGroup(
          reciterKey = key,
          reciterName = firstNamed?.reciterName?.takeIf { it.isNotBlank() } ?: key.ifBlank { "قارئ غير محدد" },
          riwayahName = firstRiwayah?.riwayahName.orEmpty(),
          items = sortedItems,
          totalBytes = computeTotalDownloadedBytes(sortedItems),
          uniqueSurahCount = sortedItems.map { it.surahId }.toSet().size,
        )
      }
      .sortedWith(
        compareByDescending<ReciterDownloadGroup> { it.uniqueSurahCount }
          .thenByDescending { it.totalBytes }
          .thenBy { it.reciterName },
      )
  }

  /**
   * Safely assigns a fallback reciterKey/reciterName to any legacy download record whose
   * reciterKey is blank without altering filenames, sizes, or surah IDs.
   */
  fun migrateLegacyBlankReciterKeys(
    records: List<DownloadedSurahAudio>,
    fallbackReciterKey: String,
    fallbackReciterName: String,
  ): LegacyMigrationResult {
    val safeKey = fallbackReciterKey.trim().ifBlank { "legacy_unknown" }
    val safeName = fallbackReciterName.trim().ifBlank { "قارئ غير محدد" }
    var migrated = 0
    val updated = records.map { item ->
      if (item.reciterKey.isBlank()) {
        migrated++
        item.copy(
          reciterKey = safeKey,
          reciterName = item.reciterName.ifBlank { safeName },
        )
      } else {
        item
      }
    }
    return LegacyMigrationResult(records = updated, migratedCount = migrated)
  }

  /**
   * Finds a downloaded item strictly matching BOTH [reciterKey] and [surahId].
   * Never falls back to another reciter's audio file.
   */
  fun findOfflineDownloadForReciterAndSurah(
    downloads: List<DownloadedSurahAudio>,
    reciterKey: String,
    surahId: Int,
  ): DownloadedSurahAudio? {
    if (reciterKey.isBlank() || surahId !in 1..114) return null
    return downloads
      .asSequence()
      .filter {
        it.reciterKey == reciterKey &&
          it.surahId == surahId &&
          it.fileSizeBytes >= MIN_VALID_AUDIO_BYTES
      }
      .maxByOrNull { it.downloadedAtMillis }
  }

  /**
   * Strict offline-mode completion resolver that never mixes reciters.
   */
  fun resolveNextOfflineSurahOnCompletion(
    currentSurahId: Int,
    downloadedSurahIdsForReciter: Set<Int>,
    autoAdvanceEnabled: Boolean,
    repeatMode: com.example.model.AudioRepeatMode,
  ): Int? {
    if (downloadedSurahIdsForReciter.isEmpty()) return null
    val clamped = currentSurahId.coerceIn(1, 114)
    return when (repeatMode) {
      com.example.model.AudioRepeatMode.REPEAT_SURAH ->
        clamped.takeIf { it in downloadedSurahIdsForReciter }
      com.example.model.AudioRepeatMode.REPEAT_ALL ->
        resolveNextOfflineSurahId(
          currentSurahId = clamped,
          downloadedSurahIds = downloadedSurahIdsForReciter,
          allowWrapAround = true,
        )
      com.example.model.AudioRepeatMode.OFF -> {
        if (autoAdvanceEnabled) {
          resolveNextOfflineSurahId(
            currentSurahId = clamped,
            downloadedSurahIds = downloadedSurahIdsForReciter,
            allowWrapAround = false,
          )
        } else {
          null
        }
      }
    }
  }
}
