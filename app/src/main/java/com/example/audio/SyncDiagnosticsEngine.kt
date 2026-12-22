package com.example.audio

import android.media.AudioAttributes
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.os.Build
import com.example.model.AyahTimingEntry
import com.example.model.toArabicIndicDigits
import java.io.File
import java.io.RandomAccessFile
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Pure-JVM + Android on-device sync accuracy diagnostics engine.
 * Measures real MP3 headers (CBR vs VBR, Xing/VBRI/Info), true frame-counted duration
 * vs MediaPlayer duration, timings end vs actual duration (< 0.5% gate),
 * 10-point seek error distribution across the surah, and 1x/1.5x/2x playback clock accuracy.
 */
data class Mp3HeaderAnalysis(
  val formatLabel: String,
  val isVbr: Boolean,
  val hasXingOrInfoHeader: Boolean,
  val hasVbriHeader: Boolean,
  val minBitrateKbps: Int,
  val maxBitrateKbps: Int,
  val sampledFrames: Int,
) {
  val bitrateModeLabelAr: String
    get() = when {
      sampledFrames == 0 -> "غير معروف"
      isVbr -> "VBR متغير (${minBitrateKbps}–${maxBitrateKbps} kbps)"
      else -> "CBR ثابت (${maxBitrateKbps} kbps)"
    }

  val seekTableLabelAr: String
    get() = when {
      hasXingOrInfoHeader && hasVbriHeader -> "موجود (Xing/Info + VBRI)"
      hasXingOrInfoHeader -> "موجود (Xing/Info)"
      hasVbriHeader -> "موجود (VBRI)"
      isVbr -> "غير موجود (سبب محتمل للانحراف!)"
      else -> "غير مطلوب (CBR)"
    }
}

data class SeekPointDiagnostic(
  val ayahId: Int,
  val targetMs: Long,
  val actualMs: Long,
  val errorMs: Long,
)

data class SpeedSyncDiagnostic(
  val speed: Float,
  val elapsedWallMs: Long,
  val advancedMediaMs: Long,
  val expectedMediaMs: Long,
  val ratioErrorPercent: Double,
  val passed: Boolean,
)

data class TimingDurationMatchResult(
  val timingEndMs: Long,
  val actualDurationMs: Long,
  val diffMs: Long,
  val diffPercent: Double,
  val matchesWithinHalfPercent: Boolean,
)

data class PlaybackTailCheckResult(
  val timingEndMs: Long,
  val actualDurationMs: Long,
  val diffMs: Long,
  val allowedTailMs: Long,
  val accepted: Boolean,
  val ruleLabelAr: String,
  val rejectionReasonAr: String?,
)

data class SyncAccuracyReport(
  val surahId: Int,
  val surahNameAr: String,
  val reciterName: String,
  val audioModeLabelAr: String,
  val headerAnalysis: Mp3HeaderAnalysis,
  val playerReportedDurationMs: Long,
  val extractorActualDurationMs: Long,
  val durationDiffMs: Long,
  val timingMatch: TimingDurationMatchResult?,
  val seekPoints: List<SeekPointDiagnostic>,
  val driftGrowsWithPosition: Boolean,
  val speedResults: List<SpeedSyncDiagnostic>,
  val rootCauseSummaryAr: String,
  val testedAtMillis: Long = System.currentTimeMillis(),
)

object SyncDiagnosticsLogic {

  const val MAX_ACCEPTABLE_SEEK_ERROR_MS = 150L
  const val MAX_TIMING_DURATION_DIFF_PERCENT = 0.5
  const val MAX_PLAYBACK_TIMING_OVERRUN_MS = 1_000L
  const val MIN_PLAYBACK_TAIL_TOLERANCE_MS = 4_000L
  const val MAX_PLAYBACK_TAIL_RATIO = 0.005
  const val UNAVAILABLE_SYNC_MESSAGE_AR =
    "المزامنة الدقيقة غير متوفرة لهذه السورة مع هذا القارئ"

  private val BITRATE_V1_L3 = intArrayOf(0, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320, 0)
  private val BITRATE_V2_L3 = intArrayOf(0, 8, 16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 144, 160, 0)

  /**
   * Pure validation gate checking whether official timing end matches actual audio duration
   * within [MAX_TIMING_DURATION_DIFF_PERCENT] (0.5%).
   */
  fun evaluateTimingDurationMatch(
    timingEndMs: Long,
    actualDurationMs: Long,
  ): TimingDurationMatchResult {
    if (actualDurationMs <= 0L || timingEndMs <= 0L) {
      return TimingDurationMatchResult(timingEndMs, actualDurationMs, 0L, 100.0, false)
    }
    val diff = timingEndMs - actualDurationMs
    val absPct = (kotlin.math.abs(diff).toDouble() / actualDurationMs.toDouble()) * 100.0
    return TimingDurationMatchResult(
      timingEndMs = timingEndMs,
      actualDurationMs = actualDurationMs,
      diffMs = diff,
      diffPercent = absPct,
      matchesWithinHalfPercent = absPct <= MAX_TIMING_DURATION_DIFF_PERCENT,
    )
  }

  /**
   * Asymmetric playback-only tail gate used by the Listen screen (separate from the strict 0.5%
   * diagnostic gate [evaluateTimingDurationMatch]).
   *
   * Thresholds:
   * - Invalid values: rejected when `timingEndMs <= 0` or `actualDurationMs <= 0`.
   * - Overrun: rejected when `timingEndMs - actualDurationMs > 1000 ms` ([MAX_PLAYBACK_TIMING_OVERRUN_MS]),
   *   since timings ending well past the file indicate mismatched edition/reciter or truncated audio.
   * - Trailing silence/outro: rejected when `actualDurationMs - timingEndMs > max(actualDurationMs * 0.005, 4000 ms)`
   *   ([MAX_PLAYBACK_TAIL_RATIO], [MIN_PLAYBACK_TAIL_TOLERANCE_MS]), preventing false rejections on short surahs
   *   with a brief trailing pause while still blocking genuinely mismatched timing sets.
   */
  fun evaluateTimingTailForPlayback(
    timingEndMs: Long,
    actualDurationMs: Long,
  ): PlaybackTailCheckResult {
    if (timingEndMs <= 0L || actualDurationMs <= 0L) {
      val rule = "قيم غير صالحة (≤ 0 ms)"
      return PlaybackTailCheckResult(
        timingEndMs = timingEndMs,
        actualDurationMs = actualDurationMs,
        diffMs = 0L,
        allowedTailMs = 0L,
        accepted = false,
        ruleLabelAr = rule,
        rejectionReasonAr = "نهاية التوقيت ($timingEndMs ms) أو مدة الملف ($actualDurationMs ms) غير صالحة | القاعدة: $rule",
      )
    }
    val diff = timingEndMs - actualDurationMs
    val allowedTail = maxOf((actualDurationMs * MAX_PLAYBACK_TAIL_RATIO).toLong(), MIN_PLAYBACK_TAIL_TOLERANCE_MS)
    if (diff > MAX_PLAYBACK_TIMING_OVERRUN_MS) {
      val rule = "تجاوز نهاية التوقيت > ${MAX_PLAYBACK_TIMING_OVERRUN_MS} ms"
      return PlaybackTailCheckResult(
        timingEndMs = timingEndMs,
        actualDurationMs = actualDurationMs,
        diffMs = diff,
        allowedTailMs = allowedTail,
        accepted = false,
        ruleLabelAr = rule,
        rejectionReasonAr = "نهاية التوقيت=$timingEndMs ms | مدة الملف=$actualDurationMs ms | الفرق=+$diff ms | القاعدة: $rule",
      )
    }
    val tailGap = actualDurationMs - timingEndMs
    if (tailGap > allowedTail) {
      val rule = "ذيل صوتي > max(0.5%, ${MIN_PLAYBACK_TAIL_TOLERANCE_MS} ms) = $allowedTail ms"
      return PlaybackTailCheckResult(
        timingEndMs = timingEndMs,
        actualDurationMs = actualDurationMs,
        diffMs = diff,
        allowedTailMs = allowedTail,
        accepted = false,
        ruleLabelAr = rule,
        rejectionReasonAr = "نهاية التوقيت=$timingEndMs ms | مدة الملف=$actualDurationMs ms | الفرق=-$tailGap ms | القاعدة: $rule",
      )
    }
    return PlaybackTailCheckResult(
      timingEndMs = timingEndMs,
      actualDurationMs = actualDurationMs,
      diffMs = diff,
      allowedTailMs = allowedTail,
      accepted = true,
      ruleLabelAr = "مقبول للتشغيل (تجاوز ≤ ${MAX_PLAYBACK_TIMING_OVERRUN_MS} ms، ذيل ≤ $allowedTail ms)",
      rejectionReasonAr = null,
    )
  }

  /**
   * Formats a diagnostic line explaining why strict timing validation rejected a surah.
   */
  fun formatTimingRejectionLineAr(timingMatch: TimingDurationMatchResult): String {
    val pct = String.format(java.util.Locale.US, "%.2f", timingMatch.diffPercent)
    return "نهاية التوقيت=${timingMatch.timingEndMs} ms | مدة الملف=${timingMatch.actualDurationMs} ms | الفرق=${timingMatch.diffMs} ms ($pct%) | القاعدة: فرق ≤ ${MAX_TIMING_DURATION_DIFF_PERCENT}%"
  }

  /**
   * Picks up to 10 evenly distributed ayah entries across the surah (first..middle..last).
   */
  fun selectTenDistributedAyahs(timings: List<AyahTimingEntry>): List<AyahTimingEntry> {
    if (timings.isEmpty()) return emptyList()
    val sorted = timings.sortedBy { it.ayahId }
    if (sorted.size <= 10) return sorted
    val out = ArrayList<AyahTimingEntry>(10)
    val lastIdx = sorted.lastIndex
    for (i in 0 until 10) {
      val idx = ((i.toLong() * lastIdx.toLong()) / 9L).toInt().coerceIn(0, lastIdx)
      if (out.isEmpty() || out.last().ayahId != sorted[idx].ayahId) {
        out.add(sorted[idx])
      }
    }
    return out
  }

  /**
   * Detects whether absolute seek error grows noticeably from the first half to the second half.
   */
  fun detectGrowingDrift(points: List<SeekPointDiagnostic>): Boolean {
    if (points.size < 4) return false
    val mid = points.size / 2
    val earlyAvg = points.take(mid).map { kotlin.math.abs(it.errorMs) }.average()
    val lateAvg = points.drop(mid).map { kotlin.math.abs(it.errorMs) }.average()
    return lateAvg > MAX_ACCEPTABLE_SEEK_ERROR_MS && lateAvg > earlyAvg + 120.0
  }

  /**
   * Pure byte-level MP3 frame scanner inspecting CBR/VBR and Xing/Info/VBRI seek headers.
   */
  fun analyzeMp3FileBytes(file: File): Mp3HeaderAnalysis {
    if (!file.isFile || file.length() < 128L) {
      return Mp3HeaderAnalysis("غير صالح", false, false, false, 0, 0, 0)
    }
    return try {
      RandomAccessFile(file, "r").use { raf ->
        val headerLimit = minOf(raf.length().toInt(), 96 * 1024)
        val buf = ByteArray(headerLimit)
        raf.readFully(buf)

        var offset = 0
        // Skip ID3v2 tag if present
        if (buf.size >= 10 && buf[0] == 'I'.code.toByte() && buf[1] == 'D'.code.toByte() && buf[2] == '3'.code.toByte()) {
          val tagSize = ((buf[6].toInt() and 0x7F) shl 21) or
            ((buf[7].toInt() and 0x7F) shl 14) or
            ((buf[8].toInt() and 0x7F) shl 7) or
            (buf[9].toInt() and 0x7F)
          offset = (10 + tagSize).coerceAtLeast(10)
        }

        val scanEnd = minOf(buf.size - 4, offset + 16_384)
        val hasXing = containsAscii(buf, offset, scanEnd, "Xing") || containsAscii(buf, offset, scanEnd, "Info")
        val hasVbri = containsAscii(buf, offset, scanEnd, "VBRI")

        var minBr = Int.MAX_VALUE
        var maxBr = 0
        var frames = 0
        var pos = offset
        while (pos + 4 < buf.size && frames < 120) {
          val b0 = buf[pos].toInt() and 0xFF
          val b1 = buf[pos + 1].toInt() and 0xFF
          val b2 = buf[pos + 2].toInt() and 0xFF
          if (b0 == 0xFF && (b1 and 0xE0) == 0xE0) {
            val versionBits = (b1 shr 3) and 0x03 // 3=MPEG1, 2=MPEG2, 0=MPEG2.5
            val layerBits = (b1 shr 1) and 0x03   // 1=Layer III
            val brIdx = (b2 shr 4) and 0x0F
            val srIdx = (b2 shr 2) and 0x03
            if (versionBits != 1 && layerBits == 1 && brIdx in 1..14 && srIdx != 3) {
              val br = if (versionBits == 3) BITRATE_V1_L3[brIdx] else BITRATE_V2_L3[brIdx]
              val sr = when (versionBits) {
                3 -> intArrayOf(44100, 48000, 32000)[srIdx]
                2 -> intArrayOf(22050, 24000, 16000)[srIdx]
                else -> intArrayOf(11025, 12000, 8000)[srIdx]
              }
              val padding = (b2 shr 1) and 0x01
              val frameLen = if (versionBits == 3) (144 * br * 1000) / sr + padding else (72 * br * 1000) / sr + padding
              if (br > 0 && frameLen >= 24) {
                minBr = minOf(minBr, br)
                maxBr = maxOf(maxBr, br)
                frames++
                pos += frameLen
                continue
              }
            }
          }
          pos++
        }

        val isVbr = frames >= 2 && minBr != maxBr
        Mp3HeaderAnalysis(
          formatLabel = "MP3",
          isVbr = isVbr,
          hasXingOrInfoHeader = hasXing,
          hasVbriHeader = hasVbri,
          minBitrateKbps = if (frames > 0) minBr else 0,
          maxBitrateKbps = if (frames > 0) maxBr else 0,
          sampledFrames = frames,
        )
      }
    } catch (_: Exception) {
      Mp3HeaderAnalysis("غير معروف", false, false, false, 0, 0, 0)
    }
  }

  private fun containsAscii(buf: ByteArray, start: Int, end: Int, needle: String): Boolean {
    val bytes = needle.toByteArray(Charsets.US_ASCII)
    val safeStart = start.coerceIn(0, buf.size)
    val safeEnd = minOf(end, buf.size - bytes.size)
    for (i in safeStart..safeEnd) {
      var match = true
      for (j in bytes.indices) {
        if (buf[i + j] != bytes[j]) {
          match = false
          break
        }
      }
      if (match) return true
    }
    return false
  }

  fun diagnoseRootCause(
    isPerAyahMode: Boolean,
    header: Mp3HeaderAnalysis,
    durationDiffMs: Long,
    timingMatch: TimingDurationMatchResult?,
    driftGrows: Boolean,
    maxSeekErrorMs: Long,
  ): String {
    if (isPerAyahMode) {
      return "الوضع الحالي ملف صوت لكل آية: المزامنة دقيقة بالبناء (0 مللي ثانية انحراف متراكم)."
    }
    val reasons = ArrayList<String>()
    if (header.isVbr && !header.hasXingOrInfoHeader && !header.hasVbriHeader) {
      reasons.add("ملف VBR بلا جدول تقديم (Xing/VBRI) — يسبب انحرافًا متراكمًا عند التقديم.")
    }
    if (kotlin.math.abs(durationDiffMs) > 500L) {
      reasons.add("فرق كبير بين مدة المشغّل والمدة الفعلية (${durationDiffMs} مللي ثانية).")
    }
    if (timingMatch != null && !timingMatch.matchesWithinHalfPercent) {
      reasons.add(
        "نهاية التوقيتات لا تطابق مدة الملف الفعلية (فرق ${String.format(java.util.Locale.US, "%.2f", timingMatch.diffPercent)}٪ > 0.5٪) — توقيتات لتسجيل مختلف أو غير متوافقة.",
      )
    }
    if (driftGrows) {
      reasons.add("خطأ التقديم يزداد مع التقدّم في السورة (انحراف متراكم مؤكد).")
    } else if (maxSeekErrorMs > MAX_ACCEPTABLE_SEEK_ERROR_MS) {
      reasons.add("أقصى خطأ تقديم (${maxSeekErrorMs} مللي ثانية) يتجاوز حد 150 مللي ثانية.")
    }
    return if (reasons.isEmpty()) {
      "الملف والتوقيتات متسقان ضمن حد الدقة المطلوب (≤ 150 مللي ثانية)."
    } else {
      reasons.joinToString("\n• ", prefix = "• ")
    }
  }

  fun formatReportText(report: SyncAccuracyReport): String = buildString {
    appendLine("=== تقرير دقة مزامنة الآيات ===")
    appendLine("السورة: ${report.surahNameAr} (${report.surahId})")
    appendLine("القارئ: ${report.reciterName}")
    appendLine("النمط: ${report.audioModeLabelAr}")
    appendLine("الصيغة: ${report.headerAnalysis.formatLabel} | معدل البت: ${report.headerAnalysis.bitrateModeLabelAr}")
    appendLine("جدول التقديم: ${report.headerAnalysis.seekTableLabelAr}")
    appendLine("مدة المشغّل: ${report.playerReportedDurationMs} ms | المدة الفعلية (إطارات): ${report.extractorActualDurationMs} ms | الفرق: ${report.durationDiffMs} ms")
    report.timingMatch?.let { tm ->
      appendLine(
        "نهاية آخر آية: ${tm.timingEndMs} ms | الفرق عن المدة الفعلية: ${tm.diffMs} ms (${
          String.format(java.util.Locale.US, "%.2f", tm.diffPercent)
        }%) | مطابقة (<0.5%): ${if (tm.matchesWithinHalfPercent) "نعم" else "لا"}",
      )
      if (!tm.matchesWithinHalfPercent) {
        appendLine("سبب رفض المزامنة: ${formatTimingRejectionLineAr(tm)}")
      }
    }
    if (report.seekPoints.isNotEmpty()) {
      appendLine("--- اختبار التقديم (10 آيات) ---")
      for (p in report.seekPoints) {
        appendLine("آية ${p.ayahId}: مطلوب=${p.targetMs}ms | فعلي=${p.actualMs}ms | خطأ=${p.errorMs}ms")
      }
      appendLine("هل يكبر الخطأ مع الموضع؟ ${if (report.driftGrowsWithPosition) "نعم (انحراف متراكم)" else "لا"}")
    }
    if (report.speedResults.isNotEmpty()) {
      appendLine("--- اختبار السرعات ---")
      for (sp in report.speedResults) {
        appendLine(
          "سرعة ${sp.speed}x: تقدم وسائط=${sp.advancedMediaMs}ms | متوقع=${sp.expectedMediaMs}ms | خطأ=${
            String.format(java.util.Locale.US, "%.1f", sp.ratioErrorPercent)
          }% | ${if (sp.passed) "نجح" else "تحذير"}",
        )
      }
    }
    appendLine("السبب والتشخيص:")
    appendLine(report.rootCauseSummaryAr)
  }
}

object SyncDiagnosticsRunner {

  private val extractorDurationCache = ConcurrentHashMap<Triple<String, Long, Long>, Long>()

  /**
   * Computes true audio duration in ms by scanning actual frame timestamps via MediaExtractor.
   * Cached in memory by `(path, sizeBytes, lastModifiedMs)` to avoid repeated heavy scans.
   */
  fun measureExtractorDurationMs(file: File): Long {
    if (!file.isFile) return 0L
    val cacheKey = Triple(file.absolutePath, file.length(), file.lastModified())
    extractorDurationCache[cacheKey]?.let { return it }
    val extractor = MediaExtractor()
    val measured = try {
      extractor.setDataSource(file.absolutePath)
      var trackIndex = -1
      for (i in 0 until extractor.trackCount) {
        val fmt = extractor.getTrackFormat(i)
        val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
        if (mime.startsWith("audio/")) {
          trackIndex = i
          break
        }
      }
      if (trackIndex < 0) return 0L
      extractor.selectTrack(trackIndex)
      var lastSampleTimeUs = 0L
      while (true) {
        val t = extractor.sampleTime
        if (t < 0L) break
        if (t > lastSampleTimeUs) lastSampleTimeUs = t
        if (!extractor.advance()) break
      }
      (lastSampleTimeUs / 1_000L).coerceAtLeast(0L)
    } catch (_: Exception) {
      0L
    } finally {
      runCatching { extractor.release() }
    }
    if (measured > 0L) {
      extractorDurationCache[cacheKey] = measured
    }
    return measured
  }

  /**
   * Runs the full on-device sync accuracy diagnostic on a downloaded surah.
   */
  suspend fun runDiagnostic(
    surahId: Int,
    surahNameAr: String,
    reciterName: String,
    localFullSurahFile: File?,
    perAyahManifest: PerAyahSurahManifest?,
    perAyahFirstFile: File?,
    timings: List<AyahTimingEntry>,
    onProgress: (String) -> Unit,
  ): SyncAccuracyReport = withContext(Dispatchers.IO) {
    if (perAyahManifest != null && perAyahFirstFile != null && perAyahFirstFile.isFile) {
      onProgress("فحص ملفات الآيات المنفصلة…")
      val header = SyncDiagnosticsLogic.analyzeMp3FileBytes(perAyahFirstFile)
      val totalDur = perAyahManifest.totalDurationMs
      val sampleSeekPoints = (1..perAyahManifest.expectedVerseCount)
        .let { range ->
          val list = range.toList()
          if (list.size <= 10) list else (0 until 10).map { i ->
            list[((i.toLong() * list.lastIndex) / 9L).toInt().coerceIn(0, list.lastIndex)]
          }
        }
        .map { ayah ->
          val target = PerAyahAudioStore.computeGlobalPositionMs(ayah, 0L, perAyahManifest.ayahDurationsMs)
          SeekPointDiagnostic(ayahId = ayah, targetMs = target, actualMs = target, errorMs = 0L)
        }

      onProgress("اختبار السرعات 1x و1.5x و2x…")
      val speedResults = runSpeedCheck(perAyahFirstFile, onProgress)

      return@withContext SyncAccuracyReport(
        surahId = surahId,
        surahNameAr = surahNameAr,
        reciterName = reciterName,
        audioModeLabelAr = "ملف صوت لكل آية (${toArabicIndicDigits(perAyahManifest.expectedVerseCount)} ملف)",
        headerAnalysis = header,
        playerReportedDurationMs = totalDur,
        extractorActualDurationMs = totalDur,
        durationDiffMs = 0L,
        timingMatch = TimingDurationMatchResult(totalDur, totalDur, 0L, 0.0, true),
        seekPoints = sampleSeekPoints,
        driftGrowsWithPosition = false,
        speedResults = speedResults,
        rootCauseSummaryAr = SyncDiagnosticsLogic.diagnoseRootCause(
          isPerAyahMode = true,
          header = header,
          durationDiffMs = 0L,
          timingMatch = null,
          driftGrows = false,
          maxSeekErrorMs = 0L,
        ),
      )
    }

    val file = localFullSurahFile ?: return@withContext SyncAccuracyReport(
      surahId = surahId,
      surahNameAr = surahNameAr,
      reciterName = reciterName,
      audioModeLabelAr = "ملف غير متوفر",
      headerAnalysis = Mp3HeaderAnalysis("غير متوفر", false, false, false, 0, 0, 0),
      playerReportedDurationMs = 0L,
      extractorActualDurationMs = 0L,
      durationDiffMs = 0L,
      timingMatch = null,
      seekPoints = emptyList(),
      driftGrowsWithPosition = false,
      speedResults = emptyList(),
      rootCauseSummaryAr = "لا يوجد ملف صوت محمّل لهذه السورة على الجهاز.",
    )

    onProgress("تحليل ترويسة MP3 (CBR/VBR وجدول التقديم)…")
    val header = SyncDiagnosticsLogic.analyzeMp3FileBytes(file)

    onProgress("حساب المدة الفعلية بعدّ الإطارات…")
    val actualDur = measureExtractorDurationMs(file)

    var playerDur = 0L
    val seekResults = ArrayList<SeekPointDiagnostic>()
    val speedResults = ArrayList<SpeedSyncDiagnostic>()

    val mp = MediaPlayer()
    try {
      mp.setAudioAttributes(
        AudioAttributes.Builder()
          .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
          .setUsage(AudioAttributes.USAGE_MEDIA)
          .build(),
      )
      mp.setDataSource(file.absolutePath)
      mp.prepare()
      mp.setVolume(0f, 0f) // Silent diagnostic test
      playerDur = mp.duration.toLong().coerceAtLeast(0L)

      val testAyahs = SyncDiagnosticsLogic.selectTenDistributedAyahs(timings)
      if (testAyahs.isNotEmpty()) {
        onProgress("اختبار التقديم لـ ${toArabicIndicDigits(testAyahs.size)} آيات موزعة…")
        for (entry in testAyahs) {
          val done = CompletableDeferred<Unit>()
          mp.setOnSeekCompleteListener {
            it.setOnSeekCompleteListener(null)
            if (!done.isCompleted) done.complete(Unit)
          }
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            mp.seekTo(entry.startMs, MediaPlayer.SEEK_CLOSEST)
          } else {
            mp.seekTo(entry.startMs.toInt().coerceAtLeast(0))
          }
          withTimeoutOrNull(2_000L) { done.await() }
          mp.setOnSeekCompleteListener(null)
          val actualPos = runCatching { mp.currentPosition.toLong() }.getOrDefault(entry.startMs)
          seekResults.add(
            SeekPointDiagnostic(
              ayahId = entry.ayahId,
              targetMs = entry.startMs,
              actualMs = actualPos,
              errorMs = actualPos - entry.startMs,
            ),
          )
        }
      }

      onProgress("اختبار السرعات 1x و1.5x و2x…")
      speedResults.addAll(runSpeedCheckOnPreparedPlayer(mp))
    } catch (_: Exception) {
      // Leave partial results cleanly
    } finally {
      runCatching { mp.reset() }
      runCatching { mp.release() }
    }

    val effectiveActual = if (actualDur > 0L) actualDur else playerDur
    val timingEnd = timings.maxOfOrNull { it.endMs } ?: 0L
    val timingMatch = if (timingEnd > 0L && effectiveActual > 0L) {
      SyncDiagnosticsLogic.evaluateTimingDurationMatch(timingEnd, effectiveActual)
    } else {
      null
    }
    val durDiff = playerDur - effectiveActual
    val driftGrows = SyncDiagnosticsLogic.detectGrowingDrift(seekResults)
    val maxSeekErr = seekResults.maxOfOrNull { kotlin.math.abs(it.errorMs) } ?: 0L

    SyncAccuracyReport(
      surahId = surahId,
      surahNameAr = surahNameAr,
      reciterName = reciterName,
      audioModeLabelAr = "ملف سورة كاملة (قديم)",
      headerAnalysis = header,
      playerReportedDurationMs = playerDur,
      extractorActualDurationMs = effectiveActual,
      durationDiffMs = durDiff,
      timingMatch = timingMatch,
      seekPoints = seekResults,
      driftGrowsWithPosition = driftGrows,
      speedResults = speedResults,
      rootCauseSummaryAr = SyncDiagnosticsLogic.diagnoseRootCause(
        isPerAyahMode = false,
        header = header,
        durationDiffMs = durDiff,
        timingMatch = timingMatch,
        driftGrows = driftGrows,
        maxSeekErrorMs = maxSeekErr,
      ),
    )
  }

  private suspend fun runSpeedCheck(file: File, onProgress: (String) -> Unit): List<SpeedSyncDiagnostic> {
    val mp = MediaPlayer()
    return try {
      mp.setAudioAttributes(
        AudioAttributes.Builder()
          .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
          .setUsage(AudioAttributes.USAGE_MEDIA)
          .build(),
      )
      mp.setDataSource(file.absolutePath)
      mp.prepare()
      mp.setVolume(0f, 0f)
      onProgress("قياس تقدم الوسائط عند 1x و1.5x و2x…")
      runSpeedCheckOnPreparedPlayer(mp)
    } catch (_: Exception) {
      emptyList()
    } finally {
      runCatching { mp.reset() }
      runCatching { mp.release() }
    }
  }

  private suspend fun runSpeedCheckOnPreparedPlayer(mp: MediaPlayer): List<SpeedSyncDiagnostic> {
    val speeds = listOf(1.0f, 1.5f, 2.0f)
    val out = ArrayList<SpeedSyncDiagnostic>(speeds.size)
    val totalDur = mp.duration.toLong().coerceAtLeast(0L)
    if (totalDur < 1_000L) return out

    for (spd in speeds) {
      runCatching {
        mp.seekTo(0)
        mp.playbackParams = PlaybackParams().setSpeed(spd)
        if (!mp.isPlaying) mp.start()
        val p0 = mp.currentPosition.toLong()
        val t0 = System.nanoTime()
        delay(350L)
        val p1 = mp.currentPosition.toLong()
        val elapsedMs = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L)
        mp.pause()
        val advanced = (p1 - p0).coerceAtLeast(0L)
        val expected = (elapsedMs * spd).toLong().coerceAtLeast(1L)
        val errPct = (kotlin.math.abs(advanced - expected).toDouble() / expected.toDouble()) * 100.0
        out.add(
          SpeedSyncDiagnostic(
            speed = spd,
            elapsedWallMs = elapsedMs,
            advancedMediaMs = advanced,
            expectedMediaMs = expected,
            ratioErrorPercent = errPct,
            passed = errPct <= 25.0,
          ),
        )
      }
    }
    return out
  }
}
