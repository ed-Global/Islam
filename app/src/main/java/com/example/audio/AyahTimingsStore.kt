package com.example.audio

import com.example.model.AyahTimingEntry
import com.example.model.WordTimingSegment
import com.example.model.getStandardSurahVerseCount
import java.io.File

/**
 * Origin of a persisted ayah timings record. Never allows estimated/equal-split timings.
 */
enum class TimingSourceType(val id: String, val labelAr: String) {
  OFFICIAL_QURAN_COM("official_quran_com", "توقيت رسمي (Quran.com)"),
  OFFICIAL_MP3QURAN("official_mp3quran", "توقيت رسمي (MP3Quran)"),
  LOCAL_FILE_DURATIONS("local_file_durations", "مدد ملفات الآيات المحلية");

  companion object {
    fun fromId(id: String?): TimingSourceType? =
      entries.firstOrNull { it.id == id }
  }
}

data class StoredAyahTimings(
  val version: Int = AyahTimingsStore.SCHEMA_VERSION,
  val reciterKey: String,
  val surahId: Int,
  val source: TimingSourceType,
  val expectedVerseCount: Int,
  val entries: List<AyahTimingEntry>,
  val savedAtMillis: Long = System.currentTimeMillis(),
)

sealed class TimingLoadResult {
  data class Ready(val data: StoredAyahTimings) : TimingLoadResult()
  data object Missing : TimingLoadResult()
  data class CorruptDeleted(val reason: String) : TimingLoadResult()
}

sealed class TimingValidationResult {
  data object Valid : TimingValidationResult()
  data class Invalid(val reason: String) : TimingValidationResult()
}

/**
 * Exact reason why ayah timings are unavailable when user asks to play from a specific ayah.
 */
enum class MissingTimingReason {
  OFFLINE_MODE_ON,
  NOT_DOWNLOADED_NO_INTERNET,
  SOURCE_UNAVAILABLE;

  fun messageAr(): String = when (this) {
    OFFLINE_MODE_ON ->
      "وضع عدم الاتصال مفعّل. عطّل وضع عدم الاتصال مؤقتًا لتجهيز مواضع آيات هذه السورة."
    NOT_DOWNLOADED_NO_INTERNET ->
      "مواضع آيات هذه السورة غير محمّلة بعد. سيتم تجهيزها عند توفر الاتصال"
    SOURCE_UNAVAILABLE ->
      "غير متوفرة لدى المصدر لهذا القارئ"
  }
}

data class TimingsBackfillState(
  val isRunning: Boolean = false,
  val currentReciterKey: String = "",
  val currentSurahId: Int = 0,
  val completedCount: Int = 0,
  val totalCount: Int = 0,
  val failedCount: Int = 0,
  val unavailableCount: Int = 0,
  val messageAr: String? = null,
) {
  val progressFraction: Float
    get() = if (totalCount <= 0) 0f else (completedCount.toFloat() / totalCount.toFloat()).coerceIn(0f, 1f)
}

data class SurahTimingInspectionRow(
  val surahId: Int,
  val hasLocalAudio: Boolean,
  val hasLocalTimings: Boolean,
  val source: TimingSourceType?,
  val officialSourceAvailable: Boolean?,
  val fileSizeBytes: Long,
)

/**
 * Pure-JVM versioned persistent store for ayah timings at:
 * `<baseDir>/{safeReciterKey}/{surahId}.json` (typically `filesDir/timings/{reciterId}/{surah}.json`).
 *
 * Guarantees:
 * - Zero estimation / equal-distribution logic.
 * - Strict integrity check on read (version, expected verse count, unique ayah IDs, monotonic timestamps, endMs > startMs).
 * - Automatic deletion of corrupt/truncated files so callers can re-fetch cleanly.
 * - Atomic write via temporary file rename.
 * - Pure Kotlin JSON serialization (no `org.json`) so JVM unit tests run natively.
 */
class AyahTimingsStore(
  private val baseDir: File,
) {

  companion object {
    const val SCHEMA_VERSION = 1

    fun safeReciterDirName(reciterKey: String): String {
      val trimmed = reciterKey.trim()
      if (trimmed.isEmpty()) return "unknown_reciter"
      val sanitized = trimmed.replace(Regex("[^A-Za-z0-9._-]"), "_").take(96)
      return if (sanitized.isBlank() || sanitized == "." || sanitized == "..") "unknown_reciter" else sanitized
    }

    /**
     * Validates that [entries] form a complete, strictly valid, non-estimated timing sequence
     * for [surahId] matching [expectedVerseCount].
     */
    fun validateTimings(
      surahId: Int,
      expectedVerseCount: Int,
      entries: List<AyahTimingEntry>,
    ): TimingValidationResult {
      if (surahId !in 1..114) return TimingValidationResult.Invalid("invalid_surah_id")
      if (expectedVerseCount <= 0) return TimingValidationResult.Invalid("invalid_expected_count")
      if (entries.isEmpty()) return TimingValidationResult.Invalid("empty_entries")
      if (entries.size != expectedVerseCount) {
        return TimingValidationResult.Invalid("verse_count_mismatch:${entries.size}!=$expectedVerseCount")
      }

      val sorted = entries.sortedBy { it.ayahId }
      val seenIds = HashSet<Int>(sorted.size)
      var prevStart = -1L

      for (entry in sorted) {
        if (entry.ayahId !in 1..expectedVerseCount) {
          return TimingValidationResult.Invalid("ayah_out_of_range:${entry.ayahId}")
        }
        if (!seenIds.add(entry.ayahId)) {
          return TimingValidationResult.Invalid("duplicate_ayah:${entry.ayahId}")
        }
        if (entry.startMs < 0L) {
          return TimingValidationResult.Invalid("negative_start:${entry.ayahId}")
        }
        if (entry.endMs <= entry.startMs) {
          return TimingValidationResult.Invalid("invalid_range:${entry.ayahId}")
        }
        if (prevStart >= 0L && entry.startMs < prevStart) {
          return TimingValidationResult.Invalid("non_monotonic:${entry.ayahId}")
        }
        for (seg in entry.wordSegments) {
          if (seg.wordIndex <= 0 || seg.startMs < 0L || seg.endMs <= seg.startMs) {
            return TimingValidationResult.Invalid("invalid_word_segment:${entry.ayahId}")
          }
        }
        prevStart = entry.startMs
      }

      return TimingValidationResult.Valid
    }

    /**
     * Pure helper for per-ayah local audio files: builds exact cumulative timestamps from real
     * decoded file durations (e.g. from `MediaMetadataRetriever` on local MP3 files) with ZERO
     * network calls and ZERO estimation.
     *
     * Returns null if any duration is `<= 0` or if count does not match the standard verse count.
     */
    fun buildTimingsFromPerAyahDurations(
      reciterKey: String,
      surahId: Int,
      ayahDurationsMs: List<Long>,
      expectedVerseCount: Int = getStandardSurahVerseCount(surahId),
      savedAtMillis: Long = System.currentTimeMillis(),
    ): StoredAyahTimings? {
      if (surahId !in 1..114 || expectedVerseCount <= 0) return null
      if (ayahDurationsMs.size != expectedVerseCount) return null
      var cursorMs = 0L
      val entries = ArrayList<AyahTimingEntry>(expectedVerseCount)
      for (i in 0 until expectedVerseCount) {
        val dur = ayahDurationsMs[i]
        if (dur <= 0L) return null
        val start = cursorMs
        val end = cursorMs + dur
        entries.add(
          AyahTimingEntry(
            surahId = surahId,
            ayahId = i + 1,
            startMs = start,
            endMs = end,
          ),
        )
        cursorMs = end
      }
      val check = validateTimings(surahId, expectedVerseCount, entries)
      if (check !is TimingValidationResult.Valid) return null
      return StoredAyahTimings(
        version = SCHEMA_VERSION,
        reciterKey = reciterKey,
        surahId = surahId,
        source = TimingSourceType.LOCAL_FILE_DURATIONS,
        expectedVerseCount = expectedVerseCount,
        entries = entries,
        savedAtMillis = savedAtMillis,
      )
    }

    /**
     * Builds the exact missing-timing reason when play-from-ayah cannot proceed immediately.
     */
    fun resolveMissingTimingReason(
      offlineModeEnabled: Boolean,
      isNetworkAvailable: Boolean,
      sourceConfirmedUnavailable: Boolean,
    ): MissingTimingReason = when {
      offlineModeEnabled -> MissingTimingReason.OFFLINE_MODE_ON
      sourceConfirmedUnavailable -> MissingTimingReason.SOURCE_UNAVAILABLE
      !isNetworkAvailable -> MissingTimingReason.NOT_DOWNLOADED_NO_INTERNET
      else -> MissingTimingReason.NOT_DOWNLOADED_NO_INTERNET
    }

    /**
     * Selects downloaded `(reciterKey, surahId)` pairs that are missing valid local timings,
     * for automatic background backfill when online and offline mode is disabled.
     */
    fun findMissingBackfillTargets(
      downloadedByReciter: Map<String, Set<Int>>,
      offlineModeEnabled: Boolean,
      isNetworkAvailable: Boolean,
      hasValidTimings: (reciterKey: String, surahId: Int) -> Boolean,
    ): List<Pair<String, Int>> {
      if (offlineModeEnabled || !isNetworkAvailable) return emptyList()
      val targets = ArrayList<Pair<String, Int>>()
      for ((reciterKey, surahIds) in downloadedByReciter) {
        if (reciterKey.isBlank()) continue
        for (surahId in surahIds.sorted()) {
          if (surahId in 1..114 && !hasValidTimings(reciterKey, surahId)) {
            targets.add(reciterKey to surahId)
          }
        }
      }
      return targets
    }

    /**
     * Generates a 114-surah inspection table for a reciter showing audio, local timings,
     * timing source, file size, and official source availability.
     */
    fun inspectReciter114Report(
      downloadedSurahIds: Set<Int>,
      loadTiming: (surahId: Int) -> StoredAyahTimings?,
      timingFileSizeBytes: (surahId: Int) -> Long,
      officialAvailabilityBySurah: Map<Int, Boolean> = emptyMap(),
    ): List<SurahTimingInspectionRow> {
      return (1..114).map { surahId ->
        val timing = loadTiming(surahId)
        SurahTimingInspectionRow(
          surahId = surahId,
          hasLocalAudio = surahId in downloadedSurahIds,
          hasLocalTimings = timing != null,
          source = timing?.source,
          officialSourceAvailable = officialAvailabilityBySurah[surahId],
          fileSizeBytes = if (timing != null) timingFileSizeBytes(surahId).coerceAtLeast(0L) else 0L,
        )
      }
    }

    /**
     * Pure Kotlin JSON encoder for [StoredAyahTimings].
     * Format: compact JSON with `v`, `r`, `s`, `src`, `n`, `t`, and `e` (array of `[ayah, start, end, [[w, ws, we], ...]]`).
     */
    fun encode(data: StoredAyahTimings): String {
      val sb = StringBuilder(data.entries.size * 36 + 128)
      sb.append("{\"v\":").append(data.version)
      sb.append(",\"r\":\"").append(escapeJsonString(data.reciterKey))
      sb.append("\",\"s\":").append(data.surahId)
      sb.append(",\"src\":\"").append(data.source.id)
      sb.append("\",\"n\":").append(data.expectedVerseCount)
      sb.append(",\"t\":").append(data.savedAtMillis)
      sb.append(",\"e\":[")
      val sorted = data.entries.sortedBy { it.ayahId }
      for (i in sorted.indices) {
        if (i > 0) sb.append(',')
        val entry = sorted[i]
        sb.append('[').append(entry.ayahId)
          .append(',').append(entry.startMs)
          .append(',').append(entry.endMs)
        if (entry.wordSegments.isNotEmpty()) {
          sb.append(",[")
          for (j in entry.wordSegments.indices) {
            if (j > 0) sb.append(',')
            val seg = entry.wordSegments[j]
            sb.append('[').append(seg.wordIndex)
              .append(',').append(seg.startMs)
              .append(',').append(seg.endMs)
              .append(']')
          }
          sb.append(']')
        }
        sb.append(']')
      }
      sb.append("]}")
      return sb.toString()
    }

    /**
     * Pure Kotlin JSON decoder for [StoredAyahTimings]. Returns null on syntax/schema errors.
     */
    fun decode(rawJson: String): StoredAyahTimings? {
      if (rawJson.isBlank()) return null
      return try {
        val parser = SimpleJsonReader(rawJson)
        val root = parser.parseValue() as? Map<*, *> ?: return null
        val version = (root["v"] as? Number)?.toInt() ?: return null
        if (version != SCHEMA_VERSION) return null
        val reciterKey = (root["r"] as? String)?.trim().orEmpty()
        if (reciterKey.isEmpty()) return null
        val surahId = (root["s"] as? Number)?.toInt() ?: return null
        val sourceId = root["src"] as? String
        val source = TimingSourceType.fromId(sourceId) ?: return null
        val expectedCount = (root["n"] as? Number)?.toInt() ?: return null
        val savedAt = (root["t"] as? Number)?.toLong() ?: 0L
        val rawEntries = root["e"] as? List<*> ?: return null
        val entries = ArrayList<AyahTimingEntry>(rawEntries.size)
        for (item in rawEntries) {
          val arr = item as? List<*> ?: return null
          if (arr.size < 3) return null
          val ayahId = (arr[0] as? Number)?.toInt() ?: return null
          val startMs = (arr[1] as? Number)?.toLong() ?: return null
          val endMs = (arr[2] as? Number)?.toLong() ?: return null
          val wordSegs = if (arr.size >= 4 && arr[3] is List<*>) {
            val rawSegs = arr[3] as List<*>
            val list = ArrayList<WordTimingSegment>(rawSegs.size)
            for (rawSeg in rawSegs) {
              val sArr = rawSeg as? List<*> ?: return null
              if (sArr.size < 3) return null
              val wIdx = (sArr[0] as? Number)?.toInt() ?: return null
              val wStart = (sArr[1] as? Number)?.toLong() ?: return null
              val wEnd = (sArr[2] as? Number)?.toLong() ?: return null
              list.add(WordTimingSegment(wIdx, wStart, wEnd))
            }
            list
          } else {
            emptyList()
          }
          entries.add(
            AyahTimingEntry(
              surahId = surahId,
              ayahId = ayahId,
              startMs = startMs,
              endMs = endMs,
              wordSegments = wordSegs,
            ),
          )
        }
        StoredAyahTimings(
          version = version,
          reciterKey = reciterKey,
          surahId = surahId,
          source = source,
          expectedVerseCount = expectedCount,
          entries = entries,
          savedAtMillis = savedAt,
        )
      } catch (_: Exception) {
        null
      }
    }

    private fun escapeJsonString(input: String): String {
      val sb = StringBuilder(input.length + 8)
      for (ch in input) {
        when (ch) {
          '\\' -> sb.append("\\\\")
          '"' -> sb.append("\\\"")
          '\n' -> sb.append("\\n")
          '\r' -> sb.append("\\r")
          '\t' -> sb.append("\\t")
          else -> sb.append(ch)
        }
      }
      return sb.toString()
    }
  }

  fun fileFor(reciterKey: String, surahId: Int): File {
    val reciterDir = File(baseDir, safeReciterDirName(reciterKey))
    return File(reciterDir, "$surahId.json")
  }

  fun readValidated(
    reciterKey: String,
    surahId: Int,
    expectedVerseCount: Int = getStandardSurahVerseCount(surahId),
  ): TimingLoadResult {
    if (reciterKey.isBlank() || surahId !in 1..114) return TimingLoadResult.Missing
    val file = fileFor(reciterKey, surahId)
    if (!file.isFile) return TimingLoadResult.Missing

    val raw = try {
      file.readText(Charsets.UTF_8)
    } catch (_: Exception) {
      deleteSafe(file)
      return TimingLoadResult.CorruptDeleted("unreadable_file")
    }

    val decoded = decode(raw)
    if (decoded == null) {
      deleteSafe(file)
      return TimingLoadResult.CorruptDeleted("invalid_json_or_version")
    }
    if (decoded.reciterKey != reciterKey || decoded.surahId != surahId) {
      deleteSafe(file)
      return TimingLoadResult.CorruptDeleted("key_mismatch")
    }
    if (decoded.expectedVerseCount != expectedVerseCount) {
      deleteSafe(file)
      return TimingLoadResult.CorruptDeleted("expected_count_mismatch")
    }

    val validation = validateTimings(surahId, expectedVerseCount, decoded.entries)
    if (validation is TimingValidationResult.Invalid) {
      deleteSafe(file)
      return TimingLoadResult.CorruptDeleted(validation.reason)
    }
    return TimingLoadResult.Ready(decoded)
  }

  fun saveValidated(data: StoredAyahTimings): Boolean {
    if (data.reciterKey.isBlank() || data.surahId !in 1..114) return false
    val expected = data.expectedVerseCount.takeIf { it > 0 } ?: getStandardSurahVerseCount(data.surahId)
    if (validateTimings(data.surahId, expected, data.entries) !is TimingValidationResult.Valid) {
      return false
    }
    val target = fileFor(data.reciterKey, data.surahId)
    val parent = target.parentFile ?: return false
    if (!parent.exists() && !parent.mkdirs()) return false
    val tmp = File(parent, "${target.name}.tmp")
    return try {
      tmp.writeText(encode(data.copy(version = SCHEMA_VERSION, expectedVerseCount = expected)), Charsets.UTF_8)
      if (target.exists()) target.delete()
      if (!tmp.renameTo(target)) {
        tmp.copyTo(target, overwrite = true)
        tmp.delete()
      }
      true
    } catch (_: Exception) {
      deleteSafe(tmp)
      false
    }
  }

  fun countReadyForSurahs(reciterKey: String, surahIds: Set<Int>): Int {
    if (reciterKey.isBlank() || surahIds.isEmpty()) return 0
    var ready = 0
    for (surahId in surahIds) {
      if (readValidated(reciterKey, surahId) is TimingLoadResult.Ready) {
        ready++
      }
    }
    return ready
  }

  fun getTimingFileSizeBytes(reciterKey: String, surahId: Int): Long {
    val file = fileFor(reciterKey, surahId)
    return if (file.isFile) file.length() else 0L
  }

  fun computeStorageStats(reciterKey: String): Pair<Long, Int> {
    val reciterDir = File(baseDir, safeReciterDirName(reciterKey))
    if (!reciterDir.isDirectory) return 0L to 0
    val files = reciterDir.listFiles { f -> f.isFile && f.name.endsWith(".json") }.orEmpty()
    return files.sumOf { it.length() } to files.size
  }

  fun deleteForSurah(reciterKey: String, surahId: Int) {
    deleteSafe(fileFor(reciterKey, surahId))
  }

  private fun deleteSafe(file: File) {
    try {
      if (file.exists()) file.delete()
    } catch (_: Exception) {
      // Ignore cleanup failures
    }
  }

  /**
   * Minimal strict pure-Kotlin JSON reader supporting objects, arrays, strings, numbers, booleans, null.
   */
  private class SimpleJsonReader(private val s: String) {
    private var i = 0

    fun parseValue(): Any? {
      skipWs()
      if (i >= s.length) throw IllegalArgumentException("eof")
      return when (s[i]) {
        '{' -> parseObject()
        '[' -> parseArray()
        '"' -> parseString()
        't' -> expect("true", true)
        'f' -> expect("false", false)
        'n' -> expect("null", null)
        '-', in '0'..'9' -> parseNumber()
        else -> throw IllegalArgumentException("bad_char")
      }
    }

    private fun parseObject(): Map<String, Any?> {
      i++ // '{'
      val map = LinkedHashMap<String, Any?>()
      skipWs()
      if (i < s.length && s[i] == '}') {
        i++
        return map
      }
      while (i < s.length) {
        skipWs()
        if (i >= s.length || s[i] != '"') throw IllegalArgumentException("expected_key")
        val key = parseString()
        skipWs()
        if (i >= s.length || s[i] != ':') throw IllegalArgumentException("expected_colon")
        i++
        map[key] = parseValue()
        skipWs()
        if (i >= s.length) throw IllegalArgumentException("unclosed_obj")
        if (s[i] == ',') {
          i++
          continue
        }
        if (s[i] == '}') {
          i++
          return map
        }
        throw IllegalArgumentException("bad_obj_sep")
      }
      throw IllegalArgumentException("unclosed_obj")
    }

    private fun parseArray(): List<Any?> {
      i++ // '['
      val list = ArrayList<Any?>()
      skipWs()
      if (i < s.length && s[i] == ']') {
        i++
        return list
      }
      while (i < s.length) {
        list.add(parseValue())
        skipWs()
        if (i >= s.length) throw IllegalArgumentException("unclosed_arr")
        if (s[i] == ',') {
          i++
          continue
        }
        if (s[i] == ']') {
          i++
          return list
        }
        throw IllegalArgumentException("bad_arr_sep")
      }
      throw IllegalArgumentException("unclosed_arr")
    }

    private fun parseString(): String {
      i++ // '"'
      val sb = StringBuilder()
      while (i < s.length) {
        val ch = s[i++]
        if (ch == '"') return sb.toString()
        if (ch == '\\') {
          if (i >= s.length) throw IllegalArgumentException("bad_escape")
          val esc = s[i++]
          when (esc) {
            '"' -> sb.append('"')
            '\\' -> sb.append('\\')
            '/' -> sb.append('/')
            'b' -> sb.append('\b')
            'f' -> sb.append('\u000C')
            'n' -> sb.append('\n')
            'r' -> sb.append('\r')
            't' -> sb.append('\t')
            'u' -> {
              if (i + 4 > s.length) throw IllegalArgumentException("bad_unicode")
              val code = s.substring(i, i + 4).toInt(16)
              sb.append(code.toChar())
              i += 4
            }
            else -> throw IllegalArgumentException("bad_escape")
          }
        } else {
          sb.append(ch)
        }
      }
      throw IllegalArgumentException("unclosed_str")
    }

    private fun parseNumber(): Number {
      val start = i
      if (s[i] == '-') i++
      while (i < s.length && s[i] in '0'..'9') i++
      var isFloat = false
      if (i < s.length && s[i] == '.') {
        isFloat = true
        i++
        while (i < s.length && s[i] in '0'..'9') i++
      }
      if (i < s.length && (s[i] == 'e' || s[i] == 'E')) {
        isFloat = true
        i++
        if (i < s.length && (s[i] == '+' || s[i] == '-')) i++
        while (i < s.length && s[i] in '0'..'9') i++
      }
      val token = s.substring(start, i)
      return if (isFloat) token.toDouble() else token.toLong()
    }

    private fun expect(literal: String, value: Any?): Any? {
      if (!s.startsWith(literal, i)) throw IllegalArgumentException("expected_$literal")
      i += literal.length
      return value
    }

    private fun skipWs() {
      while (i < s.length && s[i] <= ' ') i++
    }
  }
}
