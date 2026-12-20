package com.example.audio

import com.example.model.getStandardSurahVerseCount
import java.io.File

/**
 * Pure-JVM manifest & path store for gapless per-ayah local audio files:
 * `<baseDir>/{safeReciterKey}/{surahId}/manifest.json`
 * `<baseDir>/{safeReciterKey}/{surahId}/{ayahId}.mp3`
 *
 * Typically `<baseDir>` = `filesDir/quran_audio/per_ayah`.
 * NEVER touches or deletes legacy full-surah downloads in `filesDir/quran_audio/downloads/`.
 */
enum class PerAyahSourceType(val id: String, val labelAr: String) {
  QURAN_COM_BY_CHAPTER("quran_com_by_chapter", "Quran.com (ملف لكل آية)"),
  ISLAMIC_NETWORK_CDN("islamic_network_cdn", "Islamic Network CDN (ملف لكل آية)");

  companion object {
    fun fromId(id: String?): PerAyahSourceType? = entries.firstOrNull { it.id == id }
  }
}

data class PerAyahSurahManifest(
  val version: Int = PerAyahAudioStore.SCHEMA_VERSION,
  val reciterKey: String,
  val surahId: Int,
  val source: PerAyahSourceType,
  val expectedVerseCount: Int,
  val ayahDurationsMs: List<Long>,
  val totalBytes: Long,
  val savedAtMillis: Long = System.currentTimeMillis(),
) {
  val totalDurationMs: Long
    get() = ayahDurationsMs.sum()
}

data class PerAyahGlobalPosition(
  val surahId: Int,
  val ayahId: Int,
  val offsetWithinAyahMs: Long,
  val globalPositionMs: Long,
  val totalDurationMs: Long,
)

class PerAyahAudioStore(
  private val baseDir: File,
) {
  companion object {
    const val SCHEMA_VERSION = 1
    const val MIN_VALID_AYAH_BYTES = 512L
    const val TOTAL_QURAN_AYAHS = 6_236

    fun surahDirName(surahId: Int): String = surahId.toString().padStart(3, '0')

    /**
     * Converts `(ayahId, offsetWithinAyahMs)` into the global surah position using real
     * measured per-ayah durations (zero estimation, zero cumulative drift).
     */
    fun computeGlobalPositionMs(
      ayahId: Int,
      offsetWithinAyahMs: Long,
      ayahDurationsMs: List<Long>,
    ): Long {
      if (ayahDurationsMs.isEmpty()) return 0L
      val idx = (ayahId - 1).coerceIn(0, ayahDurationsMs.lastIndex)
      var sum = 0L
      for (i in 0 until idx) {
        sum += ayahDurationsMs[i].coerceAtLeast(0L)
      }
      val safeOffset = offsetWithinAyahMs.coerceIn(0L, ayahDurationsMs[idx].coerceAtLeast(0L))
      return sum + safeOffset
    }

    /**
     * Converts a global seek position in ms back into `(surahId, ayahId, offsetWithinAyahMs)`
     * using exact cumulative durations of the per-ayah local MP3 files.
     */
    fun resolveAyahFromGlobalPositionMs(
      surahId: Int,
      globalPositionMs: Long,
      ayahDurationsMs: List<Long>,
    ): PerAyahGlobalPosition? {
      if (surahId !in 1..114 || ayahDurationsMs.isEmpty()) return null
      val total = ayahDurationsMs.sumOf { it.coerceAtLeast(0L) }
      if (total <= 0L) return null
      val clamped = globalPositionMs.coerceIn(0L, total)
      var cursor = 0L
      for (i in ayahDurationsMs.indices) {
        val dur = ayahDurationsMs[i].coerceAtLeast(0L)
        val end = cursor + dur
        val isLast = i == ayahDurationsMs.lastIndex
        if (clamped < end || isLast) {
          return PerAyahGlobalPosition(
            surahId = surahId,
            ayahId = i + 1,
            offsetWithinAyahMs = (clamped - cursor).coerceIn(0L, dur),
            globalPositionMs = clamped,
            totalDurationMs = total,
          )
        }
        cursor = end
      }
      return null
    }

    /**
     * Estimates full-Quran per-ayah storage bytes from real measured sample ayah files.
     */
    fun estimateFullQuranBytes(sampleBytesTotal: Long, sampleAyahCount: Int): Long {
      if (sampleBytesTotal <= 0L || sampleAyahCount <= 0) return 0L
      val avgBytesPerAyah = sampleBytesTotal.toDouble() / sampleAyahCount.toDouble()
      return (avgBytesPerAyah * TOTAL_QURAN_AYAHS).toLong().coerceAtLeast(0L)
    }

    fun isValidManifest(manifest: PerAyahSurahManifest): Boolean {
      if (manifest.version != SCHEMA_VERSION) return false
      if (manifest.reciterKey.isBlank() || manifest.surahId !in 1..114) return false
      val stdCount = getStandardSurahVerseCount(manifest.surahId)
      if (manifest.expectedVerseCount != stdCount) return false
      if (manifest.ayahDurationsMs.size != stdCount) return false
      if (manifest.ayahDurationsMs.any { it <= 0L }) return false
      return true
    }

    fun encodeManifest(m: PerAyahSurahManifest): String {
      val sb = StringBuilder(m.ayahDurationsMs.size * 8 + 128)
      sb.append("{\"v\":").append(m.version)
      sb.append(",\"r\":\"").append(escape(m.reciterKey))
      sb.append("\",\"s\":").append(m.surahId)
      sb.append(",\"src\":\"").append(m.source.id)
      sb.append("\",\"n\":").append(m.expectedVerseCount)
      sb.append(",\"b\":").append(m.totalBytes)
      sb.append(",\"t\":").append(m.savedAtMillis)
      sb.append(",\"d\":[")
      for (i in m.ayahDurationsMs.indices) {
        if (i > 0) sb.append(',')
        sb.append(m.ayahDurationsMs[i])
      }
      sb.append("]}")
      return sb.toString()
    }

    fun decodeManifest(raw: String): PerAyahSurahManifest? {
      if (raw.isBlank()) return null
      return try {
        val v = extractIntField(raw, "\"v\":") ?: return null
        if (v != SCHEMA_VERSION) return null
        val r = extractStringField(raw, "\"r\":\"") ?: return null
        val s = extractIntField(raw, "\"s\":") ?: return null
        val srcId = extractStringField(raw, "\"src\":\"") ?: return null
        val src = PerAyahSourceType.fromId(srcId) ?: return null
        val n = extractIntField(raw, "\"n\":") ?: return null
        val b = extractLongField(raw, "\"b\":") ?: 0L
        val t = extractLongField(raw, "\"t\":") ?: 0L
        val dStart = raw.indexOf("\"d\":[")
        if (dStart < 0) return null
        val arrStart = dStart + 5
        val arrEnd = raw.indexOf(']', arrStart)
        if (arrEnd < 0) return null
        val arrBody = raw.substring(arrStart, arrEnd).trim()
        val durations = if (arrBody.isEmpty()) {
          emptyList()
        } else {
          arrBody.split(',').map { it.trim().toLong() }
        }
        val manifest = PerAyahSurahManifest(
          version = v,
          reciterKey = r,
          surahId = s,
          source = src,
          expectedVerseCount = n,
          ayahDurationsMs = durations,
          totalBytes = b,
          savedAtMillis = t,
        )
        manifest.takeIf { isValidManifest(it) }
      } catch (_: Exception) {
        null
      }
    }

    private fun extractStringField(raw: String, marker: String): String? {
      val idx = raw.indexOf(marker)
      if (idx < 0) return null
      val start = idx + marker.length
      val sb = StringBuilder()
      var i = start
      while (i < raw.length) {
        val ch = raw[i++]
        if (ch == '"') return sb.toString()
        if (ch == '\\' && i < raw.length) {
          sb.append(raw[i++])
        } else {
          sb.append(ch)
        }
      }
      return null
    }

    private fun extractLongField(raw: String, marker: String): Long? {
      val idx = raw.indexOf(marker)
      if (idx < 0) return null
      var i = idx + marker.length
      while (i < raw.length && raw[i] <= ' ') i++
      val start = i
      while (i < raw.length && (raw[i] in '0'..'9' || raw[i] == '-')) i++
      if (i == start) return null
      return raw.substring(start, i).toLongOrNull()
    }

    private fun extractIntField(raw: String, marker: String): Int? =
      extractLongField(raw, marker)?.toInt()

    private fun escape(input: String): String = input
      .replace("\\", "\\\\")
      .replace("\"", "\\\"")
  }

  fun surahDir(reciterKey: String, surahId: Int): File {
    val safeReciter = AyahTimingsStore.safeReciterDirName(reciterKey)
    return File(File(baseDir, safeReciter), surahDirName(surahId))
  }

  fun ayahFile(reciterKey: String, surahId: Int, ayahId: Int): File =
    File(surahDir(reciterKey, surahId), "${ayahId.toString().padStart(3, '0')}.mp3")

  fun manifestFile(reciterKey: String, surahId: Int): File =
    File(surahDir(reciterKey, surahId), "manifest.json")

  fun readValidatedManifest(reciterKey: String, surahId: Int): PerAyahSurahManifest? {
    if (reciterKey.isBlank() || surahId !in 1..114) return null
    val mf = manifestFile(reciterKey, surahId)
    if (!mf.isFile) return null
    val decoded = try {
      decodeManifest(mf.readText(Charsets.UTF_8))
    } catch (_: Exception) {
      null
    } ?: return null
    if (decoded.reciterKey != reciterKey || decoded.surahId != surahId) return null

    // Verify all ayah audio files exist and meet minimum size
    for (ayah in 1..decoded.expectedVerseCount) {
      val f = ayahFile(reciterKey, surahId, ayah)
      if (!f.isFile || f.length() < MIN_VALID_AYAH_BYTES) {
        return null
      }
    }
    return decoded
  }

  fun saveManifest(manifest: PerAyahSurahManifest): Boolean {
    if (!isValidManifest(manifest)) return false
    val dir = surahDir(manifest.reciterKey, manifest.surahId)
    if (!dir.exists() && !dir.mkdirs()) return false
    val target = manifestFile(manifest.reciterKey, manifest.surahId)
    val tmp = File(dir, "manifest.json.tmp")
    return try {
      tmp.writeText(encodeManifest(manifest), Charsets.UTF_8)
      if (target.exists()) target.delete()
      if (!tmp.renameTo(target)) {
        tmp.copyTo(target, overwrite = true)
        tmp.delete()
      }
      true
    } catch (_: Exception) {
      runCatching { tmp.delete() }
      false
    }
  }

  fun listReadySurahIds(reciterKey: String): Set<Int> {
    if (reciterKey.isBlank()) return emptySet()
    val recDir = File(baseDir, AyahTimingsStore.safeReciterDirName(reciterKey))
    if (!recDir.isDirectory) return emptySet()
    val out = LinkedHashSet<Int>()
    for (surahId in 1..114) {
      if (readValidatedManifest(reciterKey, surahId) != null) {
        out.add(surahId)
      }
    }
    return out
  }

  fun countReadySurahsByReciter(reciterKeys: Set<String>): Map<String, Int> {
    val result = LinkedHashMap<String, Int>()
    for (key in reciterKeys) {
      if (key.isBlank()) continue
      result[key] = listReadySurahIds(key).size
    }
    return result
  }

  fun computeReciterTotalBytes(reciterKey: String): Long {
    val recDir = File(baseDir, AyahTimingsStore.safeReciterDirName(reciterKey))
    if (!recDir.isDirectory) return 0L
    return recDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
  }
}
