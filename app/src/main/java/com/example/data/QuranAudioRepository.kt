package com.example.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.BuildConfig
import com.example.model.AudioPlaybackMode
import com.example.model.AudioQualityTier
import com.example.model.AyahTimingEntry
import com.example.model.DownloadedSurahAudio
import com.example.model.QuranReciterMoshaf
import com.example.model.ReciterAudioSource
import com.example.model.ResolvedAudioTrack
import com.example.model.toArabicIndicDigits
import com.example.util.QuranAudioJsonParser
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private val Context.quranAudioDataStore by preferencesDataStore(name = "quran_audio_prefs")

data class AudioPreferences(
  val selectedReciterKey: String = "",
  val qualityTier: AudioQualityTier = AudioQualityTier.HIGH,
  val playbackMode: AudioPlaybackMode = AudioPlaybackMode.NORMAL,
  val playbackSpeed: Float = 1.0f,
  val memorizationReadSeconds: Int = 8,
  val memorizationRepeats: Int = 2,
)

data class CatalogLoadResult(
  val reciters: List<QuranReciterMoshaf>,
  val fromCache: Boolean,
  val updatedAtMillis: Long,
  val errorMessage: String? = null,
)

data class DownloadCompletedResult(
  val item: DownloadedSurahAudio,
  val qualityFallbackAlert: String? = null,
)

class QuranAudioRepository(private val context: Context) {

  companion object {
    private const val MP3QURAN_RECITERS_URL = "https://www.mp3quran.net/api/v3/reciters?language=ar"
    private const val ALQURAN_EDITIONS_URL = "https://api.alquran.cloud/v1/edition/format/audio"
    private const val CDN_SURAH_INFO_URL = "https://cdn.islamic.network/quran/info/by-surah/info.json"
    private const val CDN_AYAH_INFO_URL = "https://cdn.islamic.network/quran/info/by-ayah/info.json"
    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 25_000
    private const val PROBE_TIMEOUT_MS = 4_500
    private const val MIN_VALID_MP3_BYTES = 2_048L
    private const val MAX_JSON_RESPONSE_BYTES = 4 * 1024 * 1024
  }

  private object Keys {
    val SELECTED_RECITER_KEY = stringPreferencesKey("audio_selected_reciter_key")
    val QUALITY_TIER = stringPreferencesKey("audio_quality_tier")
    val PLAYBACK_MODE = stringPreferencesKey("audio_playback_mode")
    val PLAYBACK_SPEED = floatPreferencesKey("audio_playback_speed")
    val MEM_READ_SECONDS = intPreferencesKey("audio_mem_read_seconds")
    val MEM_REPEATS = intPreferencesKey("audio_mem_repeats")
  }

  private val rootDir = File(context.filesDir, "quran_audio")
  private val downloadsDir = File(rootDir, "downloads")
  private val timingsDir = File(rootDir, "timings")
  private val mp3QuranCacheFile = File(rootDir, "catalog_mp3quran_ar.json")
  private val alQuranEditionsCacheFile = File(rootDir, "catalog_alquran_editions.json")
  private val cdnSurahInfoCacheFile = File(rootDir, "catalog_cdn_surah_info.json")
  private val cdnAyahInfoCacheFile = File(rootDir, "catalog_cdn_ayah_info.json")
  private val catalogTimestampFile = File(rootDir, "catalog_updated_at.txt")
  private val downloadsIndexFile = File(rootDir, "downloads_index.json")

  private val catalogMutex = Mutex()
  private val downloadsMutex = Mutex()
  private val verifiedUrlCache = ConcurrentHashMap<String, Boolean>()

  val preferencesFlow: Flow<AudioPreferences> = context.quranAudioDataStore.data.map { prefs ->
    AudioPreferences(
      selectedReciterKey = prefs[Keys.SELECTED_RECITER_KEY].orEmpty(),
      qualityTier = AudioQualityTier.fromId(prefs[Keys.QUALITY_TIER]),
      playbackMode = AudioPlaybackMode.fromId(prefs[Keys.PLAYBACK_MODE]),
      playbackSpeed = (prefs[Keys.PLAYBACK_SPEED] ?: 1.0f).coerceIn(0.75f, 1.5f),
      memorizationReadSeconds = (prefs[Keys.MEM_READ_SECONDS] ?: 8).coerceIn(3, 30),
      memorizationRepeats = (prefs[Keys.MEM_REPEATS] ?: 2).coerceIn(1, 10),
    )
  }.distinctUntilChanged()

  suspend fun saveSelectedReciterKey(key: String) {
    context.quranAudioDataStore.edit { it[Keys.SELECTED_RECITER_KEY] = key }
  }

  suspend fun saveQualityTier(tier: AudioQualityTier) {
    context.quranAudioDataStore.edit { it[Keys.QUALITY_TIER] = tier.id }
  }

  suspend fun savePlaybackMode(mode: AudioPlaybackMode) {
    context.quranAudioDataStore.edit { it[Keys.PLAYBACK_MODE] = mode.id }
  }

  suspend fun savePlaybackSpeed(speed: Float) {
    context.quranAudioDataStore.edit { it[Keys.PLAYBACK_SPEED] = speed.coerceIn(0.75f, 1.5f) }
  }

  suspend fun saveMemorizationSettings(readSeconds: Int, repeats: Int) {
    context.quranAudioDataStore.edit {
      it[Keys.MEM_READ_SECONDS] = readSeconds.coerceIn(3, 30)
      it[Keys.MEM_REPEATS] = repeats.coerceIn(1, 10)
    }
  }

  fun isNetworkAvailable(): Boolean {
    return try {
      val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
      val network = cm.activeNetwork ?: return false
      val caps = cm.getNetworkCapabilities(network) ?: return false
      caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    } catch (_: Exception) {
      false
    }
  }

  suspend fun loadRecitersCatalog(forceRefresh: Boolean = false): CatalogLoadResult =
    withContext(Dispatchers.IO) {
      catalogMutex.withLock {
        ensureDirectories()
        val cached = readCachedCatalogLocked()
        if (!forceRefresh && cached.reciters.isNotEmpty() && !isNetworkAvailable()) {
          return@withLock cached
        }
        // Serve cached immediately if fresh (< 24h) and not forceRefresh, otherwise try network
        val cacheAgeMs = System.currentTimeMillis() - cached.updatedAtMillis
        if (!forceRefresh && cached.reciters.isNotEmpty() && cacheAgeMs in 0L..86_400_000L) {
          return@withLock cached
        }

        if (!isNetworkAvailable()) {
          return@withLock if (cached.reciters.isNotEmpty()) {
            cached
          } else {
            CatalogLoadResult(
              reciters = emptyList(),
              fromCache = false,
              updatedAtMillis = 0L,
              errorMessage = "لا يوجد اتصال بالإنترنت لجلب قائمة القراء. اتصل بالإنترنت ثم اضغط «إعادة المحاولة».",
            )
          }
        }

        // Fetch MP3Quran v3 + AlQuran.cloud Audio Editions + CDN bitrates dynamically in parallel
        val fetched = coroutineScope {
          val mp3Job = async { fetchJsonOrNull(MP3QURAN_RECITERS_URL) }
          val aqcJob = async { fetchJsonOrNull(ALQURAN_EDITIONS_URL) }
          val surahInfoJob = async { fetchJsonOrNull(CDN_SURAH_INFO_URL) }
          val ayahInfoJob = async { fetchJsonOrNull(CDN_AYAH_INFO_URL) }
          listOf(mp3Job.await(), aqcJob.await(), surahInfoJob.await(), ayahInfoJob.await())
        }

        val mp3Raw = fetched[0]
        val aqcRaw = fetched[1]
        val surahInfoRaw = fetched[2]
        val ayahInfoRaw = fetched[3]

        val mp3Reciters = mp3Raw?.let { QuranAudioJsonParser.parseMp3QuranRecitersJson(it) }.orEmpty()
        val surahBitrates = surahInfoRaw?.let { QuranAudioJsonParser.parseCdnBitrateInfoJson(it) }
          ?: cachedSurahBitratesLocked()
        val ayahBitrates = ayahInfoRaw?.let { QuranAudioJsonParser.parseCdnBitrateInfoJson(it) }
          ?: cachedAyahBitratesLocked()
        val aqcReciters = aqcRaw?.let {
          QuranAudioJsonParser.parseAlQuranAudioEditionsJson(it, surahBitrates, ayahBitrates)
        }.orEmpty()

        val merged = QuranAudioJsonParser.mergeReciterCatalogs(mp3Reciters, aqcReciters)
        if (merged.isNotEmpty()) {
          if (mp3Raw != null && mp3Reciters.isNotEmpty()) {
            writeAtomicText(mp3QuranCacheFile, mp3Raw)
          }
          if (aqcRaw != null && aqcReciters.isNotEmpty()) {
            writeAtomicText(alQuranEditionsCacheFile, aqcRaw)
          }
          if (surahInfoRaw != null) {
            writeAtomicText(cdnSurahInfoCacheFile, surahInfoRaw)
          }
          if (ayahInfoRaw != null) {
            writeAtomicText(cdnAyahInfoCacheFile, ayahInfoRaw)
          }
          val now = System.currentTimeMillis()
          writeAtomicText(catalogTimestampFile, now.toString())
          return@withLock CatalogLoadResult(
            reciters = merged,
            fromCache = false,
            updatedAtMillis = now,
            errorMessage = null,
          )
        }

        if (cached.reciters.isNotEmpty()) {
          return@withLock cached.copy(
            errorMessage = "تعذر تحديث قائمة القراء الآن؛ يتم عرض القائمة المحفوظة مؤقتًا.",
          )
        }

        CatalogLoadResult(
          reciters = emptyList(),
          fromCache = false,
          updatedAtMillis = 0L,
          errorMessage = "تعذر جلب قائمة القراء من الخادم. تأكد من الاتصال بالإنترنت ثم أعد المحاولة.",
        )
      }
    }

  private fun readCachedCatalogLocked(): CatalogLoadResult {
    val mp3 = if (mp3QuranCacheFile.isFile) {
      QuranAudioJsonParser.parseMp3QuranRecitersJson(readTextSafe(mp3QuranCacheFile))
    } else {
      emptyList()
    }
    val surahBitrates = cachedSurahBitratesLocked()
    val ayahBitrates = cachedAyahBitratesLocked()
    val aqc = if (alQuranEditionsCacheFile.isFile) {
      QuranAudioJsonParser.parseAlQuranAudioEditionsJson(
        readTextSafe(alQuranEditionsCacheFile),
        surahBitrates,
        ayahBitrates,
      )
    } else {
      emptyList()
    }
    val merged = QuranAudioJsonParser.mergeReciterCatalogs(mp3, aqc)
    val ts = if (catalogTimestampFile.isFile) {
      readTextSafe(catalogTimestampFile).trim().toLongOrNull() ?: 0L
    } else {
      0L
    }
    return CatalogLoadResult(
      reciters = merged,
      fromCache = merged.isNotEmpty(),
      updatedAtMillis = ts,
    )
  }

  private fun cachedSurahBitratesLocked(): Map<String, List<Int>> {
    return if (cdnSurahInfoCacheFile.isFile) {
      QuranAudioJsonParser.parseCdnBitrateInfoJson(readTextSafe(cdnSurahInfoCacheFile))
    } else {
      emptyMap()
    }
  }

  private fun cachedAyahBitratesLocked(): Map<String, List<Int>> {
    return if (cdnAyahInfoCacheFile.isFile) {
      QuranAudioJsonParser.parseCdnBitrateInfoJson(readTextSafe(cdnAyahInfoCacheFile))
    } else {
      emptyMap()
    }
  }

  suspend fun loadDownloadedAudios(): List<DownloadedSurahAudio> = withContext(Dispatchers.IO) {
    downloadsMutex.withLock {
      loadAndReconcileDownloadsLocked()
    }
  }

  private fun loadAndReconcileDownloadsLocked(): List<DownloadedSurahAudio> {
    ensureDirectories()
    cleanupStalePartFilesLocked()
    if (!downloadsIndexFile.isFile) return emptyList()
    val decoded = QuranAudioJsonParser.decodeDownloadedAudiosJson(readTextSafe(downloadsIndexFile))
    val valid = decoded.filter { item ->
      val f = File(downloadsDir, item.fileName)
      f.isFile && f.length() >= MIN_VALID_MP3_BYTES
    }
    if (valid.size != decoded.size) {
      writeAtomicText(downloadsIndexFile, QuranAudioJsonParser.encodeDownloadedAudiosJson(valid))
    }
    return valid.sortedByDescending { it.downloadedAtMillis }
  }

  private fun cleanupStalePartFilesLocked() {
    val files = downloadsDir.listFiles() ?: return
    val cutoff = System.currentTimeMillis() - 3_600_000L
    for (file in files) {
      if (file.name.endsWith(".part") && file.lastModified() < cutoff) {
        file.delete()
      }
    }
  }

  suspend fun resolveTrackForPlayback(
    reciter: QuranReciterMoshaf,
    surahId: Int,
    requestedTier: AudioQualityTier,
  ): ResolvedAudioTrack? = withContext(Dispatchers.IO) {
    val downloads = loadDownloadedAudios().filter { it.reciterKey == reciter.key && it.surahId == surahId }
    val exactOffline = downloads.firstOrNull { it.qualityTier == requestedTier }
      ?.let { File(downloadsDir, it.fileName) }
      ?.takeIf { it.isFile && it.length() >= MIN_VALID_MP3_BYTES }

    val anyOfflineItem = downloads.firstOrNull()
    val anyOfflineFile = anyOfflineItem
      ?.let { File(downloadsDir, it.fileName) }
      ?.takeIf { it.isFile && it.length() >= MIN_VALID_MP3_BYTES }

    val online = isNetworkAvailable()

    // Prefer exact offline match immediately
    if (exactOffline != null) {
      return@withContext QuranAudioJsonParser.resolveAudioTrackForReciter(
        reciter = reciter,
        surahId = surahId,
        requestedTier = requestedTier,
        exactLocalPath = exactOffline.absolutePath,
        isNetworkAvailable = online,
      )
    }

    // If offline and any saved quality exists for this reciter+surah, play it cleanly
    if (!online && anyOfflineItem != null && anyOfflineFile != null) {
      return@withContext QuranAudioJsonParser.resolveAudioTrackForReciter(
        reciter = reciter,
        surahId = surahId,
        requestedTier = requestedTier,
        anyOfflineDownload = anyOfflineItem,
        anyOfflinePath = anyOfflineFile.absolutePath,
        isNetworkAvailable = false,
      )
    }

    if (!online) return@withContext null

    // When online, verify exact AlQuran.cloud CDN bitrate availability so unavailable bitrates trigger explicit alert
    if (reciter.source == ReciterAudioSource.ALQURAN_CLOUD) {
      return@withContext resolveVerifiedAlQuranTrack(
        reciter = reciter,
        surahId = surahId,
        requestedTier = requestedTier,
      )
    }

    QuranAudioJsonParser.resolveAudioTrackForReciter(
      reciter = reciter,
      surahId = surahId,
      requestedTier = requestedTier,
      isNetworkAvailable = true,
    )
  }

  private fun resolveVerifiedAlQuranTrack(
    reciter: QuranReciterMoshaf,
    surahId: Int,
    requestedTier: AudioQualityTier,
  ): ResolvedAudioTrack? {
    val allKnown = reciter.availableBitratesKbps.ifEmpty { listOf(192, 128, 64, 48, 32) }
    val orderedCandidates = buildList {
      requestedTier.preferredBitrates.forEach { if (it !in this) add(it) }
      allKnown.sortedDescending().forEach { if (it !in this) add(it) }
      listOf(128, 64, 192, 48, 32).forEach { if (it !in this) add(it) }
    }

    for (bitrate in orderedCandidates) {
      val url = QuranAudioJsonParser.buildAlQuranSurahUrl(reciter.editionIdentifier, surahId, bitrate)
        ?: continue
      if (isUrlReachable(url)) {
        val exactMatch = bitrate == requestedTier.preferredBitrates.firstOrNull()
        val effectiveTier = when {
          bitrate <= 64 -> AudioQualityTier.DATA_SAVER
          bitrate >= 192 -> AudioQualityTier.HIGHEST
          else -> AudioQualityTier.HIGH
        }
        val alert = if (!exactMatch) {
          "الجودة المطلوبة (${requestedTier.shortLabelAr}) غير متوفرة لهذه السورة عند هذا القارئ؛ يتم استخدام ${toArabicIndicDigits(bitrate)} kbps."
        } else {
          null
        }
        return ResolvedAudioTrack(
          streamOrLocalPath = url,
          isLocalFile = false,
          effectiveQualityTier = effectiveTier,
          effectiveBitrateKbps = bitrate,
          qualityFallbackAlert = alert,
          qualityLabelAr = "${effectiveTier.shortLabelAr} (${toArabicIndicDigits(bitrate)} kbps)",
        )
      }
    }
    return null
  }

  suspend fun resolveAyahAudioUrl(
    reciter: QuranReciterMoshaf,
    globalAyahNumber: Int,
    requestedTier: AudioQualityTier,
  ): Pair<String, String?>? = withContext(Dispatchers.IO) {
    if (reciter.source != ReciterAudioSource.ALQURAN_CLOUD) return@withContext null
    val candidates = buildList {
      requestedTier.preferredBitrates.forEach { if (it !in this) add(it) }
      reciter.availableBitratesKbps.sortedDescending().forEach { if (it !in this) add(it) }
      listOf(128, 64, 192, 48, 32).forEach { if (it !in this) add(it) }
    }
    for (bitrate in candidates) {
      val url = QuranAudioJsonParser.buildAlQuranAyahUrl(reciter.editionIdentifier, globalAyahNumber, bitrate)
        ?: continue
      if (isUrlReachable(url)) {
        val exactMatch = bitrate == requestedTier.preferredBitrates.firstOrNull()
        val alert = if (!exactMatch) {
          "الجودة المطلوبة (${requestedTier.shortLabelAr}) غير متوفرة لهذه التلاوة؛ تم استخدام ${toArabicIndicDigits(bitrate)} kbps."
        } else {
          null
        }
        return@withContext url to alert
      }
    }
    null
  }

  suspend fun loadAyahTimingsForMp3Quran(
    moshafId: Int,
    surahId: Int,
  ): List<AyahTimingEntry> = withContext(Dispatchers.IO) {
    if (moshafId <= 0 || surahId !in 1..114) return@withContext emptyList()
    ensureDirectories()
    val cacheFile = File(timingsDir, "moshaf_${moshafId}_s${surahId}.json")
    if (cacheFile.isFile) {
      val cached = QuranAudioJsonParser.parseMp3QuranAyahTimingsJson(readTextSafe(cacheFile), surahId)
      if (cached.isNotEmpty()) return@withContext cached
    }
    if (!isNetworkAvailable()) return@withContext emptyList()

    val url = "https://www.mp3quran.net/api/v3/ayat_timing?surah=$surahId&read=$moshafId"
    val raw = fetchJsonOrNull(url) ?: return@withContext emptyList()
    val parsed = QuranAudioJsonParser.parseMp3QuranAyahTimingsJson(raw, surahId)
    if (parsed.isNotEmpty()) {
      writeAtomicText(cacheFile, raw)
    }
    parsed
  }

  suspend fun downloadSurah(
    reciter: QuranReciterMoshaf,
    surahId: Int,
    surahNameAr: String,
    requestedTier: AudioQualityTier,
    onProgress: (bytesDownloaded: Long, totalBytes: Long) -> Unit,
  ): Result<DownloadCompletedResult> = withContext(Dispatchers.IO) {
    if (!isNetworkAvailable()) {
      return@withContext Result.failure(IOException("لا يوجد اتصال بالإنترنت للتنزيل الآن."))
    }
    val resolved = resolveTrackForPlayback(reciter, surahId, requestedTier)
      ?: return@withContext Result.failure(IOException("تعذر الوصول إلى رابط التلاوة لهذه السورة عند القارئ المختار."))

    if (resolved.isLocalFile) {
      val existing = loadDownloadedAudios().firstOrNull {
        it.reciterKey == reciter.key && it.surahId == surahId && it.qualityTier == requestedTier
      }
      if (existing != null) {
        return@withContext Result.success(
          DownloadCompletedResult(existing, resolved.qualityFallbackAlert),
        )
      }
    }

    if (!QuranAudioJsonParser.isAllowedAudioUrl(resolved.streamOrLocalPath)) {
      return@withContext Result.failure(SecurityException("رابط غير موثوق"))
    }

    ensureDirectories()
    val finalFileName = QuranAudioJsonParser.safeAudioFileName(
      reciterKey = reciter.key,
      surahId = surahId,
      qualityTier = resolved.effectiveQualityTier,
      bitrateKbps = resolved.effectiveBitrateKbps,
    )
    val finalFile = File(downloadsDir, finalFileName)
    val partFile = File(downloadsDir, "$finalFileName.part")
    if (partFile.exists()) partFile.delete()

    try {
      val conn = openSafeHttpConnection(resolved.streamOrLocalPath, "GET", READ_TIMEOUT_MS)
        ?: return@withContext Result.failure(IOException("تعذر فتح الاتصال الآمن بالخادم"))

      try {
        val code = conn.responseCode
        if (code !in 200..299) {
          return@withContext Result.failure(IOException("استجابة غير متوقعة من الخادم ($code)"))
        }
        val contentType = conn.contentType.orEmpty().lowercase()
        if (contentType.contains("text/html") || contentType.contains("application/json")) {
          return@withContext Result.failure(IOException("الملف المطلوب غير متاح كملف صوتي لهذا القارئ"))
        }

        val totalBytes = conn.contentLengthLong.takeIf { it > 0L } ?: -1L
        var downloaded = 0L
        var lastReportBytes = 0L
        var lastReportTime = 0L

        conn.inputStream.use { input ->
          FileOutputStream(partFile).use { output ->
            val buf = ByteArray(16 * 1024)
            while (true) {
              currentCoroutineContext().ensureActive()
              val read = input.read(buf)
              if (read <= 0) break
              output.write(buf, 0, read)
              downloaded += read
              val now = System.currentTimeMillis()
              if (downloaded - lastReportBytes >= 49_152L || now - lastReportTime >= 150L) {
                lastReportBytes = downloaded
                lastReportTime = now
                onProgress(downloaded, totalBytes)
              }
            }
            output.flush()
          }
        }
        onProgress(downloaded, totalBytes.takeIf { it > 0L } ?: downloaded)

        if (downloaded < MIN_VALID_MP3_BYTES) {
          partFile.delete()
          return@withContext Result.failure(IOException("حجم الملف المُنزَّل غير مكتمل؛ يرجى إعادة المحاولة"))
        }

        if (finalFile.exists()) finalFile.delete()
        if (!partFile.renameTo(finalFile)) {
          partFile.copyTo(finalFile, overwrite = true)
          partFile.delete()
        }

        val itemId = "${reciter.key}_s${surahId}_${resolved.effectiveQualityTier.id}_${resolved.effectiveBitrateKbps}"
        val record = DownloadedSurahAudio(
          id = itemId,
          reciterKey = reciter.key,
          reciterName = reciter.reciterName,
          riwayahName = reciter.riwayahName,
          surahId = surahId,
          surahNameAr = surahNameAr,
          qualityTier = resolved.effectiveQualityTier,
          bitrateKbps = resolved.effectiveBitrateKbps,
          fileName = finalFileName,
          fileSizeBytes = finalFile.length(),
          downloadedAtMillis = System.currentTimeMillis(),
        )

        downloadsMutex.withLock {
          val current = loadAndReconcileDownloadsLocked().filterNot { it.id == itemId }
          val updated = listOf(record) + current
          writeAtomicText(downloadsIndexFile, QuranAudioJsonParser.encodeDownloadedAudiosJson(updated))
        }

        Result.success(DownloadCompletedResult(record, resolved.qualityFallbackAlert))
      } finally {
        conn.disconnect()
      }
    } catch (ce: CancellationException) {
      partFile.delete()
      throw ce
    } catch (_: Exception) {
      partFile.delete()
      Result.failure(IOException("انقطع التنزيل بسبب خطأ في الشبكة. يمكنك إعادة المحاولة."))
    }
  }

  suspend fun deleteDownloadedAudio(downloadId: String): List<DownloadedSurahAudio> =
    withContext(Dispatchers.IO) {
      downloadsMutex.withLock {
        val current = loadAndReconcileDownloadsLocked()
        val target = current.firstOrNull { it.id == downloadId }
        if (target != null) {
          val f = File(downloadsDir, target.fileName)
          if (f.exists()) f.delete()
        }
        val updated = current.filterNot { it.id == downloadId }
        writeAtomicText(downloadsIndexFile, QuranAudioJsonParser.encodeDownloadedAudiosJson(updated))
        updated
      }
    }

  suspend fun clearAllDownloads(): List<DownloadedSurahAudio> =
    withContext(Dispatchers.IO) {
      downloadsMutex.withLock {
        downloadsDir.listFiles()?.forEach { it.delete() }
        writeAtomicText(downloadsIndexFile, "[]")
        emptyList()
      }
    }

  fun resolveOfflineFilePath(item: DownloadedSurahAudio): String? {
    val file = File(downloadsDir, item.fileName)
    return file.absolutePath.takeIf { file.isFile && file.length() >= MIN_VALID_MP3_BYTES }
  }

  private fun isUrlReachable(urlString: String): Boolean {
    verifiedUrlCache[urlString]?.let { return it }
    if (!QuranAudioJsonParser.isAllowedAudioUrl(urlString)) return false
    var conn: HttpURLConnection? = null
    return try {
      conn = openSafeHttpConnection(urlString, "HEAD", PROBE_TIMEOUT_MS) ?: return false
      val ok = conn.responseCode in 200..299
      if (ok) verifiedUrlCache[urlString] = true
      ok
    } catch (_: Exception) {
      false
    } finally {
      conn?.disconnect()
    }
  }

  private fun fetchJsonOrNull(urlString: String): String? {
    if (!QuranAudioJsonParser.isAllowedAudioUrl(urlString)) return null
    val conn = openSafeHttpConnection(urlString, "GET", READ_TIMEOUT_MS) ?: return null
    return try {
      if (conn.responseCode !in 200..299) return null
      conn.inputStream.use { input ->
        val buffer = ByteArray(16 * 1024)
        val out = java.io.ByteArrayOutputStream()
        var total = 0
        while (true) {
          val n = input.read(buffer)
          if (n <= 0) break
          total += n
          if (total > MAX_JSON_RESPONSE_BYTES) return null
          out.write(buffer, 0, n)
        }
        out.toString(Charsets.UTF_8.name())
      }
    } catch (_: Exception) {
      null
    } finally {
      conn.disconnect()
    }
  }

  private fun openSafeHttpConnection(
    initialUrl: String,
    method: String,
    readTimeoutMs: Int,
  ): HttpURLConnection? {
    var currentUrl = QuranAudioJsonParser.normalizeHttpsAudioUrl(initialUrl) ?: return null
    for (hop in 0 until 3) {
      if (!QuranAudioJsonParser.isAllowedAudioUrl(currentUrl)) return null
      val conn = (URL(currentUrl).openConnection() as? HttpURLConnection) ?: return null
      conn.instanceFollowRedirects = false
      conn.requestMethod = method
      conn.connectTimeout = CONNECT_TIMEOUT_MS
      conn.readTimeout = readTimeoutMs
      conn.setRequestProperty("User-Agent", "AzkariApp/${BuildConfig.VERSION_NAME} (Android)")
      conn.connect()
      val code = conn.responseCode
      if (code in 300..399) {
        val location = conn.getHeaderField("Location").orEmpty()
        conn.disconnect()
        if (location.isBlank()) return null
        val nextUrl = if (location.startsWith("/")) {
          val base = URL(currentUrl)
          "https://${base.host}$location"
        } else {
          location
        }
        currentUrl = QuranAudioJsonParser.normalizeHttpsAudioUrl(nextUrl) ?: return null
        continue
      }
      return conn
    }
    return null
  }

  private fun ensureDirectories() {
    if (!rootDir.exists()) rootDir.mkdirs()
    if (!downloadsDir.exists()) downloadsDir.mkdirs()
    if (!timingsDir.exists()) timingsDir.mkdirs()
  }

  private fun readTextSafe(file: File): String = try {
    file.readText(Charsets.UTF_8)
  } catch (_: Exception) {
    ""
  }

  private fun writeAtomicText(target: File, content: String) {
    ensureDirectories()
    val tmp = File(target.parentFile, "${target.name}.tmp")
    tmp.writeText(content, Charsets.UTF_8)
    if (target.exists()) target.delete()
    if (!tmp.renameTo(target)) {
      tmp.copyTo(target, overwrite = true)
      tmp.delete()
    }
  }
}
