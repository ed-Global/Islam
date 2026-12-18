package com.example.util

import com.example.model.AudioQualityTier
import com.example.model.AyahTimingEntry
import com.example.model.DownloadedSurahAudio
import com.example.model.QuranReciterMoshaf
import com.example.model.ReciterAudioSource
import com.example.model.ResolvedAudioTrack
import com.example.model.toArabicIndicDigits
import java.util.Locale

object QuranAudioJsonParser {

  private val ALLOWED_EXACT_OR_SUFFIX_HOSTS = listOf(
    "mp3quran.net",
    "alquran.cloud",
    "islamic.network",
    "everyayah.com",
    "quranicaudio.com",
  )

  private val IPV4_REGEX = Regex("^\\d{1,3}(\\.\\d{1,3}){3}$")
  private val BITRATE_KEY_REGEX = Regex("^\\d{2,3}$")

  fun isAllowedAudioUrl(rawUrl: String): Boolean {
    val trimmed = rawUrl.trim()
    if (!trimmed.startsWith("https://", ignoreCase = true)) return false
    val afterScheme = trimmed.substring(8)
    val authority = afterScheme.substringBefore('/').substringBefore('?').substringBefore('#')
    if (authority.isBlank() || authority.contains('@')) return false
    val host = authority.substringBefore(':').lowercase(Locale.ROOT)
    if (host.isBlank() || host == "localhost" || host.startsWith("[") || IPV4_REGEX.matches(host)) {
      return false
    }
    return ALLOWED_EXACT_OR_SUFFIX_HOSTS.any { allowed ->
      host == allowed || host.endsWith(".$allowed")
    }
  }

  fun normalizeHttpsAudioUrl(rawUrl: String): String? {
    val trimmed = rawUrl.trim()
    if (trimmed.isEmpty()) return null
    val upgraded = if (trimmed.startsWith("http://", ignoreCase = true)) {
      "https://" + trimmed.substring(7)
    } else {
      trimmed
    }
    return upgraded.takeIf { isAllowedAudioUrl(it) }
  }

  fun parseMp3QuranRecitersJson(rawJson: String): List<QuranReciterMoshaf> {
    if (rawJson.isBlank()) return emptyList()
    return try {
      val root = PureJson(rawJson).parseRoot() as? Map<*, *> ?: return emptyList()
      val recitersArray = root["reciters"] as? List<*> ?: return emptyList()
      val results = ArrayList<QuranReciterMoshaf>(recitersArray.size * 2)

      for (entry in recitersArray) {
        val obj = entry as? Map<*, *> ?: continue
        val reciterName = (obj["name"] as? String)?.trim().orEmpty()
        if (reciterName.isBlank()) continue
        val moshafList = obj["moshaf"] as? List<*> ?: continue

        for (moshafAny in moshafList) {
          val moshaf = moshafAny as? Map<*, *> ?: continue
          val moshafId = (moshaf["id"] as? Number)?.toInt() ?: 0
          val rawServer = (moshaf["server"] as? String).orEmpty()
          val normalizedServer = normalizeHttpsAudioUrl(rawServer) ?: continue
          val serverWithSlash = if (normalizedServer.endsWith('/')) normalizedServer else "$normalizedServer/"

          val riwayahRaw = (moshaf["name"] as? String)?.trim().orEmpty()
          val riwayahName = riwayahRaw.ifBlank { "حفص عن عاصم" }

          val surahListRaw = (moshaf["surah_list"] as? String).orEmpty()
          val surahs = parseSurahListCsv(surahListRaw)
          if (surahs.isEmpty()) continue

          val keyId = if (moshafId > 0) "mp3q_$moshafId" else "mp3q_${serverWithSlash.hashCode().toUInt()}"
          results.add(
            QuranReciterMoshaf(
              key = keyId,
              source = ReciterAudioSource.MP3QURAN,
              reciterName = reciterName,
              riwayahName = riwayahName,
              moshafId = moshafId,
              serverUrl = serverWithSlash,
              availableSurahs = surahs,
              availableBitratesKbps = listOf(128),
              hasMultiBitrateSupport = false,
              supportsDirectAyahFiles = false,
            ),
          )
        }
      }
      results
    } catch (_: Exception) {
      emptyList()
    }
  }

  fun parseSurahListCsv(raw: String): Set<Int> {
    if (raw.isBlank()) return emptySet()
    val out = LinkedHashSet<Int>(114)
    for (part in raw.split(',')) {
      val id = part.trim().toIntOrNull()
      if (id != null && id in 1..114) {
        out.add(id)
      }
    }
    return out
  }

  fun parseMp3QuranAyahTimingsJson(rawJson: String, surahId: Int): List<AyahTimingEntry> {
    if (rawJson.isBlank()) return emptyList()
    return try {
      val parsed = PureJson(rawJson).parseRoot()
      val items: List<*> = when (parsed) {
        is List<*> -> parsed
        is Map<*, *> -> (parsed["ayat"] as? List<*>) ?: (parsed["timings"] as? List<*>) ?: emptyList<Any>()
        else -> emptyList<Any>()
      }
      val entries = ArrayList<AyahTimingEntry>(items.size)
      for (item in items) {
        val obj = item as? Map<*, *> ?: continue
        val ayah = (obj["ayah"] as? Number)?.toInt() ?: continue
        if (ayah <= 0) continue
        val start = (obj["start_time"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: continue
        val end = (obj["end_time"] as? Number)?.toLong() ?: continue
        if (end <= start) continue
        entries.add(
          AyahTimingEntry(
            surahId = surahId,
            ayahId = ayah,
            startMs = start,
            endMs = end,
          ),
        )
      }
      entries.sortedWith(compareBy<AyahTimingEntry> { it.ayahId }.thenBy { it.startMs })
    } catch (_: Exception) {
      emptyList()
    }
  }

  fun parseCdnBitrateInfoJson(rawJson: String): Map<String, List<Int>> {
    if (rawJson.isBlank()) return emptyMap()
    return try {
      val root = PureJson(rawJson).parseRoot() as? Map<*, *> ?: return emptyMap()
      val bitratesByEdition = LinkedHashMap<String, MutableSet<Int>>()

      fun addPair(edition: String, bitrate: Int) {
        if (edition.isBlank() || bitrate !in 16..320) return
        bitratesByEdition.getOrPut(edition.trim()) { LinkedHashSet() }.add(bitrate)
      }

      fun inspectNode(node: Any?) {
        val map = node as? Map<*, *> ?: return
        for ((kAny, vAny) in map) {
          val key = kAny?.toString()?.trim().orEmpty()
          when {
            BITRATE_KEY_REGEX.matches(key) && vAny is List<*> -> {
              val br = key.toIntOrNull() ?: continue
              for (edAny in vAny) {
                if (edAny is String) addPair(edAny, br)
              }
            }
            key.startsWith("ar.") && vAny is List<*> -> {
              for (brAny in vAny) {
                val br = when (brAny) {
                  is Number -> brAny.toInt()
                  is String -> brAny.trim().toIntOrNull()
                  else -> null
                }
                if (br != null) addPair(key, br)
              }
            }
            vAny is Map<*, *> -> inspectNode(vAny)
          }
        }
      }

      inspectNode(root)
      bitratesByEdition.mapValues { (_, set) -> set.sortedDescending() }
    } catch (_: Exception) {
      emptyMap()
    }
  }

  fun parseAlQuranAudioEditionsJson(
    rawJson: String,
    surahBitratesByEdition: Map<String, List<Int>> = emptyMap(),
    ayahBitratesByEdition: Map<String, List<Int>> = emptyMap(),
  ): List<QuranReciterMoshaf> {
    if (rawJson.isBlank()) return emptyList()
    return try {
      val root = PureJson(rawJson).parseRoot() as? Map<*, *> ?: return emptyList()
      val dataList = root["data"] as? List<*> ?: return emptyList()
      val all114 = (1..114).toSet()
      val results = ArrayList<QuranReciterMoshaf>(dataList.size)

      for (item in dataList) {
        val obj = item as? Map<*, *> ?: continue
        val format = (obj["format"] as? String)?.trim().orEmpty()
        val language = (obj["language"] as? String)?.trim().orEmpty()
        val type = (obj["type"] as? String)?.trim().orEmpty()
        val identifier = (obj["identifier"] as? String)?.trim().orEmpty()
        if (format != "audio" || language != "ar" || identifier.isBlank()) continue
        // Skip non-recitation tafsir/translation audio if marked "translation"
        if (type == "translation") continue

        val rawName = (obj["name"] as? String)?.trim().orEmpty()
        val englishName = (obj["englishName"] as? String)?.trim().orEmpty()
        if (rawName.isBlank()) continue

        val isMujawwad = identifier.contains("mujawwad", ignoreCase = true) ||
          rawName.contains("مجود") ||
          rawName.contains("المجود")
        val isMuallim = identifier.contains("minshawi", ignoreCase = true) &&
          rawName.contains("معلم")
        val riwayahLabel = when {
          isMujawwad -> "حفص عن عاصم - مجود"
          isMuallim -> "حفص عن عاصم - معلم"
          else -> "حفص عن عاصم"
        }

        val combinedBitrates = buildSet {
          surahBitratesByEdition[identifier]?.let { addAll(it) }
          ayahBitratesByEdition[identifier]?.let { addAll(it) }
        }.sortedDescending()

        val effectiveBitrates = if (combinedBitrates.isNotEmpty()) {
          combinedBitrates
        } else {
          listOf(128, 64)
        }

        results.add(
          QuranReciterMoshaf(
            key = "aqc_$identifier",
            source = ReciterAudioSource.ALQURAN_CLOUD,
            reciterName = rawName,
            englishName = englishName,
            riwayahName = riwayahLabel,
            editionIdentifier = identifier,
            availableSurahs = all114,
            availableBitratesKbps = effectiveBitrates,
            hasMultiBitrateSupport = effectiveBitrates.size > 1,
            supportsDirectAyahFiles = true,
          ),
        )
      }
      results
    } catch (_: Exception) {
      emptyList()
    }
  }

  fun mergeReciterCatalogs(
    mp3QuranReciters: List<QuranReciterMoshaf>,
    alQuranEditions: List<QuranReciterMoshaf>,
  ): List<QuranReciterMoshaf> {
    // Keep all distinct MP3Quran reciter+moshaf entries AND all AlQuran.cloud editions (since AlQuran.cloud supports multi-bitrate & direct Ayah-by-Ayah)
    val seenKeys = HashSet<String>(mp3QuranReciters.size + alQuranEditions.size)
    val combined = ArrayList<QuranReciterMoshaf>(mp3QuranReciters.size + alQuranEditions.size)
    for (r in mp3QuranReciters) {
      if (seenKeys.add(r.key)) combined.add(r)
    }
    for (r in alQuranEditions) {
      if (seenKeys.add(r.key)) combined.add(r)
    }
    return combined.sortedWith(
      compareBy<QuranReciterMoshaf> { it.reciterName }
        .thenBy { it.riwayahName }
        .thenBy { it.source.ordinal },
    )
  }

  fun extractRiwayahCategory(riwayahName: String): String {
    val normalized = riwayahName.trim()
    return when {
      normalized.contains("حفص") -> "حفص عن عاصم"
      normalized.contains("ورش") -> "ورش عن نافع"
      normalized.contains("قالون") -> "قالون عن نافع"
      normalized.contains("الدوري") -> "الدوري عن أبي عمرو"
      normalized.contains("السوسي") -> "السوسي عن أبي عمرو"
      normalized.contains("شعبة") -> "شعبة عن عاصم"
      normalized.contains("خلف") -> "خلف عن حمزة"
      normalized.contains("البزي") || normalized.contains("قنبل") -> "ابن كثير"
      else -> normalized.substringBefore('-').trim().ifBlank { "أخرى" }
    }
  }

  fun buildMp3QuranSurahUrl(serverUrl: String, surahId: Int): String? {
    val safeServer = normalizeHttpsAudioUrl(serverUrl) ?: return null
    val base = if (safeServer.endsWith('/')) safeServer else "$safeServer/"
    val padded = surahId.coerceIn(1, 114).toString().padStart(3, '0')
    val url = "$base$padded.mp3"
    return url.takeIf { isAllowedAudioUrl(it) }
  }

  fun buildAlQuranSurahUrl(editionIdentifier: String, surahId: Int, bitrateKbps: Int): String? {
    if (editionIdentifier.isBlank() || surahId !in 1..114 || bitrateKbps !in 16..320) return null
    val cleanId = editionIdentifier.trim()
    val url = "https://cdn.islamic.network/quran/audio-surah/$bitrateKbps/$cleanId/$surahId.mp3"
    return url.takeIf { isAllowedAudioUrl(it) }
  }

  fun buildAlQuranAyahUrl(editionIdentifier: String, globalAyahNumber: Int, bitrateKbps: Int): String? {
    if (editionIdentifier.isBlank() || globalAyahNumber !in 1..6236 || bitrateKbps !in 16..320) return null
    val cleanId = editionIdentifier.trim()
    val url = "https://cdn.islamic.network/quran/audio/$bitrateKbps/$cleanId/$globalAyahNumber.mp3"
    return url.takeIf { isAllowedAudioUrl(it) }
  }

  fun selectEffectiveBitrate(
    availableBitrates: List<Int>,
    requestedTier: AudioQualityTier,
  ): Pair<Int, String?> {
    val clean = availableBitrates.filter { it in 16..320 }.distinct().sortedDescending()
    if (clean.isEmpty()) {
      return 128 to if (requestedTier == AudioQualityTier.DATA_SAVER) {
        "الجودة الموّفرة للبيانات غير متوفرة من المصدر لهذا القارئ؛ يتم التشغيل بالجودة القياسية المتاحة."
      } else {
        null
      }
    }

    for (candidate in requestedTier.preferredBitrates) {
      if (candidate in clean) {
        val exactTopMatch = candidate == requestedTier.preferredBitrates.first()
        val alert = if (!exactTopMatch) {
          "الجودة المطلوبة (${toArabicIndicDigits(requestedTier.preferredBitrates.first())} kbps) غير متوفرة لهذا القارئ؛ يتم استخدام ${toArabicIndicDigits(candidate)} kbps."
        } else {
          null
        }
        return candidate to alert
      }
    }

    val fallbackBitrate = when (requestedTier) {
      AudioQualityTier.DATA_SAVER -> clean.minOrNull() ?: 128
      AudioQualityTier.HIGH -> clean.minByOrNull { kotlin.math.abs(it - 128) } ?: clean.first()
      AudioQualityTier.HIGHEST -> clean.maxOrNull() ?: 128
    }
    val alert = "الجودة المطلوبة (${requestedTier.shortLabelAr}) غير متوفرة لهذا القارئ؛ يتم استخدام المتاح (${toArabicIndicDigits(fallbackBitrate)} kbps)."
    return fallbackBitrate to alert
  }

  fun resolveAudioTrackForReciter(
    reciter: QuranReciterMoshaf,
    surahId: Int,
    requestedTier: AudioQualityTier,
    exactLocalPath: String? = null,
    anyOfflineDownload: DownloadedSurahAudio? = null,
    anyOfflinePath: String? = null,
    isNetworkAvailable: Boolean = true,
  ): ResolvedAudioTrack? {
    if (!exactLocalPath.isNullOrBlank()) {
      val exactBitrate = selectEffectiveBitrate(reciter.availableBitratesKbps, requestedTier).first
      return ResolvedAudioTrack(
        streamOrLocalPath = exactLocalPath,
        isLocalFile = true,
        effectiveQualityTier = requestedTier,
        effectiveBitrateKbps = exactBitrate,
        qualityFallbackAlert = null,
        qualityLabelAr = "محفوظ أوفلاين • ${requestedTier.shortLabelAr}",
      )
    }

    if (!isNetworkAvailable && anyOfflineDownload != null && !anyOfflinePath.isNullOrBlank()) {
      val alert = if (anyOfflineDownload.qualityTier != requestedTier) {
        "أنت الآن بدون اتصال بالإنترنت؛ تم تشغيل النسخة المحفوظة محليًا بجودة ${anyOfflineDownload.displayQualityAr()}."
      } else {
        null
      }
      return ResolvedAudioTrack(
        streamOrLocalPath = anyOfflinePath,
        isLocalFile = true,
        effectiveQualityTier = anyOfflineDownload.qualityTier,
        effectiveBitrateKbps = anyOfflineDownload.bitrateKbps,
        qualityFallbackAlert = alert,
        qualityLabelAr = "أوفلاين • ${anyOfflineDownload.displayQualityAr()}",
      )
    }

    return when (reciter.source) {
      ReciterAudioSource.MP3QURAN -> {
        val url = buildMp3QuranSurahUrl(reciter.serverUrl, surahId) ?: return null
        val fallbackMsg = when (requestedTier) {
          AudioQualityTier.DATA_SAVER ->
            "الجودة الموّفرة للبيانات غير متوفرة لهذا القارئ من المصدر؛ تم التشغيل بالجودة المتاحة (${reciter.riwayahName}). يمكنك اختيار قارئ يدعم الجودة المتعددة."
          AudioQualityTier.HIGHEST ->
            "هذا القارئ يوفّر بثًا بجودة قياسية واحدة من المصدر (~١٢٨ kbps)."
          AudioQualityTier.HIGH -> null
        }
        ResolvedAudioTrack(
          streamOrLocalPath = url,
          isLocalFile = false,
          effectiveQualityTier = AudioQualityTier.HIGH,
          effectiveBitrateKbps = 128,
          qualityFallbackAlert = fallbackMsg,
          qualityLabelAr = "جودة قياسية (~١٢٨ kbps)",
        )
      }

      ReciterAudioSource.ALQURAN_CLOUD -> {
        val (bitrate, fallbackMsg) = selectEffectiveBitrate(
          availableBitrates = reciter.availableBitratesKbps,
          requestedTier = requestedTier,
        )
        val url = buildAlQuranSurahUrl(reciter.editionIdentifier, surahId, bitrate) ?: return null
        val effectiveTier = when {
          bitrate <= 64 -> AudioQualityTier.DATA_SAVER
          bitrate >= 192 -> AudioQualityTier.HIGHEST
          else -> AudioQualityTier.HIGH
        }
        ResolvedAudioTrack(
          streamOrLocalPath = url,
          isLocalFile = false,
          effectiveQualityTier = effectiveTier,
          effectiveBitrateKbps = bitrate,
          qualityFallbackAlert = fallbackMsg,
          qualityLabelAr = "${effectiveTier.shortLabelAr} (${toArabicIndicDigits(bitrate)} kbps)",
        )
      }
    }
  }

  fun safeAudioFileName(
    reciterKey: String,
    surahId: Int,
    qualityTier: AudioQualityTier,
    bitrateKbps: Int,
  ): String {
    val cleanKey = reciterKey.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(48)
    val safeSurah = surahId.coerceIn(1, 114).toString().padStart(3, '0')
    val safeBitrate = bitrateKbps.coerceIn(16, 320)
    return "${cleanKey}_s${safeSurah}_${qualityTier.id}_${safeBitrate}.mp3"
  }

  fun encodeDownloadedAudiosJson(items: List<DownloadedSurahAudio>): String {
    val sb = StringBuilder(items.size * 180 + 16)
    sb.append('[')
    items.forEachIndexed { idx, item ->
      if (idx > 0) sb.append(',')
      sb.append('{')
      sb.append("\"id\":").append(quoteJson(item.id)).append(',')
      sb.append("\"reciterKey\":").append(quoteJson(item.reciterKey)).append(',')
      sb.append("\"reciterName\":").append(quoteJson(item.reciterName)).append(',')
      sb.append("\"riwayahName\":").append(quoteJson(item.riwayahName)).append(',')
      sb.append("\"surahId\":").append(item.surahId).append(',')
      sb.append("\"surahNameAr\":").append(quoteJson(item.surahNameAr)).append(',')
      sb.append("\"qualityTier\":").append(quoteJson(item.qualityTier.id)).append(',')
      sb.append("\"bitrateKbps\":").append(item.bitrateKbps).append(',')
      sb.append("\"fileName\":").append(quoteJson(item.fileName)).append(',')
      sb.append("\"fileSizeBytes\":").append(item.fileSizeBytes).append(',')
      sb.append("\"downloadedAtMillis\":").append(item.downloadedAtMillis)
      sb.append('}')
    }
    sb.append(']')
    return sb.toString()
  }

  fun decodeDownloadedAudiosJson(rawJson: String?): List<DownloadedSurahAudio> {
    if (rawJson.isNullOrBlank()) return emptyList()
    return try {
      val list = PureJson(rawJson).parseRoot() as? List<*> ?: return emptyList()
      list.mapNotNull { entry ->
        val obj = entry as? Map<*, *> ?: return@mapNotNull null
        val id = (obj["id"] as? String)?.trim().orEmpty()
        val reciterKey = (obj["reciterKey"] as? String)?.trim().orEmpty()
        val reciterName = (obj["reciterName"] as? String)?.trim().orEmpty()
        val riwayahName = (obj["riwayahName"] as? String)?.trim().orEmpty()
        val surahId = (obj["surahId"] as? Number)?.toInt() ?: -1
        val surahNameAr = (obj["surahNameAr"] as? String)?.trim().orEmpty()
        val qualityTier = AudioQualityTier.fromId(obj["qualityTier"] as? String)
        val bitrateKbps = (obj["bitrateKbps"] as? Number)?.toInt() ?: 128
        val fileName = (obj["fileName"] as? String)?.trim().orEmpty()
        val fileSizeBytes = (obj["fileSizeBytes"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L
        val downloadedAtMillis = (obj["downloadedAtMillis"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L
        if (
          id.isBlank() ||
          reciterKey.isBlank() ||
          reciterName.isBlank() ||
          surahId !in 1..114 ||
          fileName.isBlank() ||
          fileName.contains('/') ||
          fileName.contains('\\') ||
          fileName.contains("..")
        ) {
          return@mapNotNull null
        }
        DownloadedSurahAudio(
          id = id,
          reciterKey = reciterKey,
          reciterName = reciterName,
          riwayahName = riwayahName.ifBlank { "حفص عن عاصم" },
          surahId = surahId,
          surahNameAr = surahNameAr.ifBlank { "سورة ${toArabicIndicDigits(surahId)}" },
          qualityTier = qualityTier,
          bitrateKbps = bitrateKbps,
          fileName = fileName,
          fileSizeBytes = fileSizeBytes,
          downloadedAtMillis = downloadedAtMillis,
        )
      }
    } catch (_: Exception) {
      emptyList()
    }
  }

  fun formatFileSizeAr(bytes: Long): String {
    if (bytes <= 0L) return "٠ ك.ب"
    val kb = bytes / 1024.0
    if (kb < 1024.0) {
      return "${toArabicIndicDigits(kb.toInt().coerceAtLeast(1))} ك.ب"
    }
    val mb = bytes / (1024.0 * 1024.0)
    return String.format(Locale.US, "%.1f م.ب", mb)
  }

  fun formatDurationClock(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0L) / 1000L).toInt()
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
      String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
      String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
  }

  private fun quoteJson(value: String): String {
    val sb = StringBuilder(value.length + 2)
    sb.append('"')
    for (ch in value) {
      when (ch) {
        '"' -> sb.append("\\\"")
        '\\' -> sb.append("\\\\")
        '\n' -> sb.append("\\n")
        '\r' -> sb.append("\\r")
        '\t' -> sb.append("\\t")
        else -> if (ch.code < 0x20) {
          sb.append(String.format(Locale.US, "\\u%04x", ch.code))
        } else {
          sb.append(ch)
        }
      }
    }
    sb.append('"')
    return sb.toString()
  }

  private class PureJson(private val src: String) {
    private var idx = 0

    fun parseRoot(): Any? {
      val value = parseValue(0)
      skipWhitespace()
      return value
    }

    private fun skipWhitespace() {
      while (idx < src.length) {
        when (src[idx]) {
          ' ', '\n', '\r', '\t', '\uFEFF' -> idx++
          else -> return
        }
      }
    }

    private fun parseValue(depth: Int): Any? {
      if (depth > 32) throw IllegalArgumentException("Nested too deep")
      skipWhitespace()
      if (idx >= src.length) throw IllegalArgumentException("EOF")
      return when (src[idx]) {
        '{' -> parseObject(depth)
        '[' -> parseArray(depth)
        '"' -> parseString()
        't' -> {
          if (!src.startsWith("true", idx)) throw IllegalArgumentException("bool")
          idx += 4
          true
        }
        'f' -> {
          if (!src.startsWith("false", idx)) throw IllegalArgumentException("bool")
          idx += 5
          false
        }
        'n' -> {
          if (!src.startsWith("null", idx)) throw IllegalArgumentException("null")
          idx += 4
          null
        }
        '-', in '0'..'9' -> parseNumber()
        else -> throw IllegalArgumentException("Unexpected char at $idx")
      }
    }

    private fun parseObject(depth: Int): Map<String, Any?> {
      idx++ // '{'
      val map = LinkedHashMap<String, Any?>()
      skipWhitespace()
      if (idx < src.length && src[idx] == '}') {
        idx++
        return map
      }
      while (true) {
        skipWhitespace()
        if (idx >= src.length || src[idx] != '"') throw IllegalArgumentException("Key")
        val key = parseString()
        skipWhitespace()
        if (idx >= src.length || src[idx] != ':') throw IllegalArgumentException(":")
        idx++
        map[key] = parseValue(depth + 1)
        skipWhitespace()
        if (idx >= src.length) throw IllegalArgumentException("Unterminated object")
        when (src[idx]) {
          ',' -> idx++
          '}' -> {
            idx++
            return map
          }
          else -> throw IllegalArgumentException("Expected , or }")
        }
      }
    }

    private fun parseArray(depth: Int): List<Any?> {
      idx++ // '['
      val list = ArrayList<Any?>()
      skipWhitespace()
      if (idx < src.length && src[idx] == ']') {
        idx++
        return list
      }
      while (true) {
        list.add(parseValue(depth + 1))
        skipWhitespace()
        if (idx >= src.length) throw IllegalArgumentException("Unterminated array")
        when (src[idx]) {
          ',' -> idx++
          ']' -> {
            idx++
            return list
          }
          else -> throw IllegalArgumentException("Expected , or ]")
        }
      }
    }

    private fun parseString(): String {
      idx++ // '"'
      val start = idx
      while (idx < src.length) {
        val c = src[idx]
        if (c == '"') {
          val raw = src.substring(start, idx)
          idx++
          return raw
        }
        if (c == '\\') break
        idx++
      }
      idx = start
      val sb = StringBuilder()
      while (idx < src.length) {
        val c = src[idx++]
        when (c) {
          '"' -> return sb.toString()
          '\\' -> {
            if (idx >= src.length) throw IllegalArgumentException("Escape")
            when (val esc = src[idx++]) {
              '"' -> sb.append('"')
              '\\' -> sb.append('\\')
              '/' -> sb.append('/')
              'b' -> sb.append('\b')
              'f' -> sb.append('\u000C')
              'n' -> sb.append('\n')
              'r' -> sb.append('\r')
              't' -> sb.append('\t')
              'u' -> {
                if (idx + 4 > src.length) throw IllegalArgumentException("Unicode")
                sb.append(src.substring(idx, idx + 4).toInt(16).toChar())
                idx += 4
              }
              else -> sb.append(esc)
            }
          }
          else -> sb.append(c)
        }
      }
      throw IllegalArgumentException("Unterminated string")
    }

    private fun parseNumber(): Number {
      val start = idx
      var isFloat = false
      if (src[idx] == '-') idx++
      val digitStart = idx
      while (idx < src.length && src[idx] in '0'..'9') idx++
      if (idx == digitStart) throw IllegalArgumentException("Number")
      if (idx < src.length && src[idx] == '.') {
        isFloat = true
        idx++
        while (idx < src.length && src[idx] in '0'..'9') idx++
      }
      if (idx < src.length && (src[idx] == 'e' || src[idx] == 'E')) {
        isFloat = true
        idx++
        if (idx < src.length && (src[idx] == '+' || src[idx] == '-')) idx++
        while (idx < src.length && src[idx] in '0'..'9') idx++
      }
      val token = src.substring(start, idx)
      return if (isFloat) token.toDouble() else token.toLongOrNull() ?: token.toDouble()
    }
  }
}
