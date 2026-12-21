package com.example.model

import androidx.compose.runtime.Immutable

enum class AudioQualityTier(
  val id: String,
  val labelAr: String,
  val shortLabelAr: String,
  val descriptionAr: String,
  val preferredBitrates: List<Int>,
) {
  DATA_SAVER(
    id = "data_saver",
    labelAr = "متوسطة (موّفرة للبيانات)",
    shortLabelAr = "موّفرة للبيانات",
    descriptionAr = "بت ريت منخفض لتقليل استهلاك البيانات وحجم التنزيل (مثل ٦٤ kbps)",
    preferredBitrates = listOf(64, 48, 40, 32),
  ),
  HIGH(
    id = "high",
    labelAr = "عالية (١٢٨ kbps)",
    shortLabelAr = "عالية",
    descriptionAr = "جودة متوازنة وصافية للاستماع والتحميل اليومي",
    preferredBitrates = listOf(128, 64, 48),
  ),
  HIGHEST(
    id = "highest",
    labelAr = "أعلى جودة متاحة",
    shortLabelAr = "أعلى جودة",
    descriptionAr = "أعلى نقاء صوتي متاح من المصدر (حتى ١٩٢ kbps)",
    preferredBitrates = listOf(192, 128, 64),
  );

  companion object {
    fun fromId(id: String?): AudioQualityTier =
      entries.firstOrNull { it.id == id } ?: HIGH
  }
}

enum class AudioPlaybackMode(val id: String, val labelAr: String, val shortLabelAr: String) {
  NORMAL("normal", "التشغيل العادي", "عادي"),
  MEMORIZATION_READ_THEN_LISTEN("memorization", "وضع الحفظ (اقرأ ثم اسمع)", "اقرأ ثم اسمع");

  companion object {
    fun fromId(id: String?): AudioPlaybackMode =
      entries.firstOrNull { it.id == id } ?: NORMAL
  }
}

enum class MemorizationPhase {
  IDLE,
  READING,
  LISTENING,
}

enum class AudioRepeatMode(val id: String, val labelAr: String) {
  OFF("off", "بدون تكرار"),
  REPEAT_SURAH("repeat_surah", "تكرار السورة"),
  REPEAT_ALL("repeat_all", "تكرار الكل");

  fun next(): AudioRepeatMode = when (this) {
    OFF -> REPEAT_SURAH
    REPEAT_SURAH -> REPEAT_ALL
    REPEAT_ALL -> OFF
  }

  companion object {
    fun fromId(id: String?): AudioRepeatMode =
      entries.firstOrNull { it.id == id } ?: OFF
  }
}

@Immutable
data class LastListenSnapshot(
  val surahId: Int,
  val surahNameAr: String,
  val reciterKey: String = "",
  val reciterName: String = "",
  val positionMs: Long = 0L,
  val durationMs: Long = 0L,
  val ayahId: Int? = null,
  val updatedAtMillis: Long = 0L,
)

enum class ReciterAudioSource(val id: String, val labelAr: String) {
  QURAN_COM("quran_com", "Quran.com"),
  MP3QURAN("mp3quran", "MP3Quran"),
  ALQURAN_CLOUD("alquran_cloud", "AlQuran Cloud");

  companion object {
    fun fromId(id: String?): ReciterAudioSource =
      entries.firstOrNull { it.id == id } ?: QURAN_COM
  }
}

@Immutable
data class QuranReciterMoshaf(
  val key: String,
  val source: ReciterAudioSource,
  val reciterName: String,
  val englishName: String = "",
  val riwayahName: String,
  val moshafId: Int = 0,
  val serverUrl: String = "",
  val editionIdentifier: String = "",
  val availableSurahs: Set<Int> = emptySet(),
  val availableBitratesKbps: List<Int> = emptyList(),
  val hasMultiBitrateSupport: Boolean = false,
  val supportsDirectAyahFiles: Boolean = false,
  val quranComChapterReciterId: Int = 0,
  val quranComAyahRecitationId: Int = 0,
  val popularityRank: Int = Int.MAX_VALUE,
  val badgeLabelAr: String = "",
  val fallbackServerUrl: String = "",
  val fallbackEditionIdentifier: String = "",
) {
  fun supportsSurah(surahId: Int): Boolean =
    availableSurahs.isEmpty() || surahId in availableSurahs

  fun formatAvailableBitratesAr(): String {
    return if (availableBitratesKbps.isNotEmpty()) {
      availableBitratesKbps.sortedDescending().joinToString(" • ") { "${toArabicIndicDigits(it)} kbps" }
    } else {
      "جودة المصدر القياسية"
    }
  }
}

@Immutable
data class ResolvedAudioTrack(
  val streamOrLocalPath: String,
  val isLocalFile: Boolean,
  val effectiveQualityTier: AudioQualityTier,
  val effectiveBitrateKbps: Int,
  val qualityFallbackAlert: String? = null,
  val qualityLabelAr: String,
)

@Immutable
data class WordTimingSegment(
  val wordIndex: Int, // 1-indexed word position from official source segments
  val startMs: Long,
  val endMs: Long,
)

@Immutable
data class AyahTimingEntry(
  val surahId: Int,
  val ayahId: Int,
  val startMs: Long,
  val endMs: Long,
  val wordSegments: List<WordTimingSegment> = emptyList(),
)

enum class SyncedAyahDisplayMode(val id: String, val labelAr: String) {
  SINGLE_AYAH("single_ayah", "آية واحدة"),
  SCROLLING_LIST("scrolling_list", "قائمة متتابعة");

  companion object {
    fun fromId(id: String?): SyncedAyahDisplayMode =
      entries.firstOrNull { it.id == id } ?: SINGLE_AYAH
  }
}

@Immutable
data class SyncedAyahPosition(
  val surahId: Int,
  val ayahId: Int,
  val positionMs: Long,
  val activeWordIndex: Int? = null,
  val isRecitingBasmalah: Boolean = false,
)

@Immutable
data class DownloadedSurahAudio(
  val id: String,
  val reciterKey: String,
  val reciterName: String,
  val riwayahName: String,
  val surahId: Int,
  val surahNameAr: String,
  val qualityTier: AudioQualityTier,
  val bitrateKbps: Int,
  val fileName: String,
  val fileSizeBytes: Long,
  val downloadedAtMillis: Long,
) {
  fun displayQualityAr(): String {
    return if (bitrateKbps > 0) {
      "${qualityTier.shortLabelAr} (${toArabicIndicDigits(bitrateKbps)} kbps)"
    } else {
      qualityTier.shortLabelAr
    }
  }
}

@Immutable
data class SurahDownloadProgress(
  val reciterKey: String,
  val surahId: Int,
  val progressFraction: Float = 0f, // -1f means indeterminate bytes received
  val bytesDownloaded: Long = 0L,
  val totalBytes: Long = -1L,
  val isActive: Boolean = false,
  val errorMessage: String? = null,
)

@Immutable
data class MemorizationConfig(
  val surahId: Int = 1,
  val startAyah: Int = 1,
  val endAyah: Int = 7,
  val readSeconds: Int = 8,
  val listenRepeats: Int = 2,
)

@Immutable
data class MemorizationRuntimeState(
  val phase: MemorizationPhase = MemorizationPhase.IDLE,
  val currentAyah: Int = 1,
  val remainingReadSeconds: Int = 0,
  val currentRepeatIndex: Int = 1,
  val totalRepeats: Int = 2,
  val activeConfig: MemorizationConfig = MemorizationConfig(),
)

enum class FullDownloadStatus {
  IDLE,
  ESTIMATING,
  RUNNING,
  PAUSED,
  COMPLETED,
  COMPLETED_WITH_ERRORS,
  CANCELLED,
}

@Immutable
data class FullDownloadEstimate(
  val reciterKey: String,
  val remainingSurahIds: List<Int>,
  val knownTotalBytes: Long,
  val unknownSizeCount: Int,
  val probedCount: Int,
  val totalToProbe: Int,
  val availableFreeBytes: Long,
  val isComplete: Boolean,
)

@Immutable
data class FullDownloadQueueState(
  val status: FullDownloadStatus = FullDownloadStatus.IDLE,
  val reciterKey: String = "",
  val reciterName: String = "",
  val qualityTier: AudioQualityTier = AudioQualityTier.HIGH,
  val totalSurahs: Int = 114,
  val targetSurahIds: List<Int> = emptyList(),
  val skippedSurahsCount: Int = 0,
  val completedSurahIds: Set<Int> = emptySet(),
  val failedSurahIds: Set<Int> = emptySet(),
  val currentSurahProgressMap: Map<Int, SurahDownloadProgress> = emptyMap(),
  val downloadedBytes: Long = 0L,
  val estimatedTotalBytes: Long = 0L,
  val availableFreeBytes: Long = 0L,
  val wifiOnly: Boolean = true,
  val messageAr: String? = null,
  val updatedAtMillis: Long = 0L,
) {
  val completedCount: Int
    get() = (skippedSurahsCount + completedSurahIds.size).coerceAtMost(totalSurahs)

  val overallProgressFraction: Float
    get() {
      if (totalSurahs <= 0) return 0f
      val inFlightFraction = currentSurahProgressMap.values
        .filter { it.isActive && it.progressFraction in 0f..1f }
        .sumOf { it.progressFraction.toDouble() }
        .toFloat()
      return ((completedCount + inFlightFraction) / totalSurahs.toFloat()).coerceIn(0f, 1f)
    }

  val isActiveOrPaused: Boolean
    get() = status == FullDownloadStatus.RUNNING || status == FullDownloadStatus.PAUSED
}

@Immutable
data class MissingAyahTimingPrompt(
  val surahId: Int,
  val surahNameAr: String,
  val ayahId: Int,
  val messageAr: String = "تعذّر تحديد موضع هذه الآية في الصوت",
)

@Immutable
data class AudioPlayerUiState(
  val isCatalogLoading: Boolean = false,
  val catalogError: String? = null,
  val catalogFromCache: Boolean = false,
  val catalogLastUpdatedMillis: Long = 0L,
  val reciters: List<QuranReciterMoshaf> = emptyList(),
  val availableRiwayat: List<String> = emptyList(),
  val selectedReciterKey: String = "",
  val selectedQualityTier: AudioQualityTier = AudioQualityTier.HIGH,
  val playbackMode: AudioPlaybackMode = AudioPlaybackMode.NORMAL,
  val playbackSpeed: Float = 1.0f,
  val activeSurahId: Int? = null,
  val activeSurahNameAr: String = "",
  val activeReciterName: String = "",
  val activeRiwayahName: String = "",
  val activeQualityLabel: String = "",
  val isPlaying: Boolean = false,
  val isBuffering: Boolean = false,
  val isPlayingOffline: Boolean = false,
  val currentPositionMs: Long = 0L,
  val durationMs: Long = 0L,
  val statusNotice: String? = null,
  val errorMessage: String? = null,
  val missingAyahTimingPrompt: MissingAyahTimingPrompt? = null,
  val memorization: MemorizationRuntimeState = MemorizationRuntimeState(),
  val memorizationReadSecondsPref: Int = 8,
  val memorizationRepeatsPref: Int = 2,
  // Phase أ: ayah-level playback, range repeat & highlight
  val activeAyahId: Int? = null,
  val activeAyahTimings: List<AyahTimingEntry> = emptyList(),
  val activeWordIndex: Int? = null,
  val isRecitingBasmalah: Boolean = false,
  val activeAyahRangeStart: Int? = null,
  val activeAyahRangeEnd: Int? = null,
  val activeAyahRepeatTotal: Int = 1, // 0 = infinite ("مفتوح")
  val activeAyahRepeatIndex: Int = 1,
  val isSingleAyahMode: Boolean = false,
  val canRetryLastPlayback: Boolean = false,
  // Phase ب: dedicated listening mode controls & resume
  val autoAdvanceEnabled: Boolean = true,
  val repeatMode: AudioRepeatMode = AudioRepeatMode.OFF,
  val lastListenSnapshot: LastListenSnapshot? = null,
  // Phase ج: real-time wall-clock sleep timer (always starts OFF per session)
  val sleepTimerEndEpochMs: Long? = null,
  val sleepTimerUntilSurahEnd: Boolean = false,
  val sleepTimerRemainingSec: Int = 0,
  // Phase د: background media service status
  val isServiceActive: Boolean = false,
  // Phase 2 (v2.7.0): offline mode & full Quran download preferences
  val offlineModeEnabled: Boolean = false,
  val fullDownloadWifiOnly: Boolean = true,
  // v2.13.0: exact-sync status (null = available or idle; non-null = show exact message)
  val syncUnavailableReason: String? = null,
  val isPerAyahLocalPlayback: Boolean = false,
  // v2.14.0 (Phase 2): tracks the ayah currently preparing/seeking during cold-start play-from-ayah
  val loadingSurahId: Int? = null,
  val loadingAyahId: Int? = null,
  // v2.14.0 (Phase 3): listening queue state (Mushaf / Shuffle / Custom)
  val queueMode: com.example.audio.QuranQueueMode = com.example.audio.QuranQueueMode.MUSHAF_ORDER,
  val queueActiveOrder: List<Int> = emptyList(),
  val queueCustomOrder: List<Int> = emptyList(),
  val queueExcludedSurahs: Set<Int> = emptySet(),
  val queueCurrentIndex: Int = 0,
  val nextSurahId: Int? = null,
  val nextSurahNameAr: String = "",
) {
  fun selectedReciter(): QuranReciterMoshaf? =
    reciters.firstOrNull { it.key == selectedReciterKey } ?: reciters.firstOrNull()

  val isSleepTimerActive: Boolean
    get() = sleepTimerUntilSurahEnd || (sleepTimerEndEpochMs != null && sleepTimerRemainingSec > 0)
}

@Immutable
data class PerAyahDownloadState(
  val isEstimating: Boolean = false,
  val isRunning: Boolean = false,
  val reciterKey: String = "",
  val reciterName: String = "",
  val completedSurahs: Int = 0,
  val totalSurahs: Int = 0,
  val currentSurahId: Int = 0,
  val currentAyah: Int = 0,
  val currentSurahTotalAyahs: Int = 0,
  val estimatedTotalBytes: Long = 0L,
  val messageAr: String? = null,
) {
  val progressFraction: Float
    get() = if (totalSurahs <= 0) 0f else (completedSurahs.toFloat() / totalSurahs.toFloat()).coerceIn(0f, 1f)
}

private val StandardSurahVerseCounts = intArrayOf(
  7, 286, 200, 176, 120, 165, 206, 75, 129, 109,
  123, 111, 43, 52, 99, 128, 111, 110, 98, 135,
  112, 78, 118, 64, 77, 227, 93, 88, 69, 60,
  34, 30, 73, 54, 45, 83, 182, 88, 75, 85,
  54, 53, 89, 59, 37, 35, 38, 29, 18, 45,
  60, 49, 62, 55, 78, 96, 29, 22, 24, 13,
  14, 11, 11, 18, 12, 12, 30, 52, 52, 44,
  28, 28, 20, 56, 40, 31, 50, 40, 46, 42,
  29, 19, 36, 25, 22, 17, 19, 26, 30, 20,
  15, 21, 11, 8, 8, 19, 5, 8, 8, 11,
  11, 8, 3, 9, 5, 4, 7, 3, 6, 3,
  5, 4, 5, 6,
)

fun getStandardSurahVerseCount(surahId: Int): Int {
  if (surahId !in 1..114) return 0
  return StandardSurahVerseCounts[surahId - 1]
}

fun computeGlobalAyahNumber(
  summaries: List<SurahSummary>,
  surahId: Int,
  ayahId: Int,
): Int {
  val clampedSurah = surahId.coerceIn(1, 114)
  var offset = 0
  if (summaries.size >= 114) {
    for (s in summaries) {
      if (s.id < clampedSurah) {
        offset += s.totalVerses.coerceAtLeast(1)
      }
    }
    val maxAyah = summaries.firstOrNull { it.id == clampedSurah }?.totalVerses ?: StandardSurahVerseCounts[clampedSurah - 1]
    return offset + ayahId.coerceIn(1, maxAyah.coerceAtLeast(1))
  }
  for (i in 0 until (clampedSurah - 1)) {
    offset += StandardSurahVerseCounts[i]
  }
  return offset + ayahId.coerceIn(1, StandardSurahVerseCounts[clampedSurah - 1])
}
