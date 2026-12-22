package com.example.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.StatFs
import android.os.storage.StorageManager
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.BuildConfig
import com.example.model.AudioPlaybackMode
import com.example.model.AudioQualityTier
import com.example.model.AudioRepeatMode
import com.example.model.AyahTimingEntry
import com.example.model.DownloadedSurahAudio
import com.example.model.LastListenSnapshot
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
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

private val Context.quranAudioDataStore by preferencesDataStore(name = "quran_audio_prefs")

data class AudioPreferences(
  val selectedReciterKey: String = "",
  val qualityTier: AudioQualityTier = AudioQualityTier.HIGH,
  val playbackMode: AudioPlaybackMode = AudioPlaybackMode.NORMAL,
  val playbackSpeed: Float = 1.0f,
  val memorizationReadSeconds: Int = 8,
  val memorizationRepeats: Int = 2,
  // New listening preferences (stored in brand-new keys only)
  val autoAdvanceEnabled: Boolean = true,
  val repeatMode: AudioRepeatMode = AudioRepeatMode.OFF,
  val lastListenSnapshot: LastListenSnapshot? = null,
  // Phase 2 (v2.7.0) brand-new keys only
  val offlineModeEnabled: Boolean = false,
  val fullDownloadWifiOnly: Boolean = true,
  // Phase 3 (v2.14.0) brand-new keys only (listening queue)
  val queueModeId: String = "mushaf",
  val queueShuffleOrderCsv: String = "",
  val queueCustomOrderCsv: String = "",
  val queueCustomExcludedCsv: String = "",
  val queueCurrentIndex: Int = 0,
  // v2.15.0 brand-new key only (restores previous order when shuffle is disabled)
  val queuePrevNonShuffleModeId: String = "mushaf",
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

sealed class TimingFetchResult {
  data class Success(val stored: com.example.audio.StoredAyahTimings) : TimingFetchResult()
  data object SourceUnavailable : TimingFetchResult()
  data object NetworkOrError : TimingFetchResult()
}

class QuranAudioRepository(appContext: Context) {

  private val context: Context = appContext.applicationContext ?: appContext

  companion object {
    private const val QURAN_COM_CHAPTER_RECITERS_URL =
      "https://api.quran.com/api/v4/resources/chapter_reciters?language=ar"
    private const val QURAN_COM_AYAH_RECITATIONS_URL =
      "https://api.quran.com/api/v4/resources/recitations?language=ar"
    private const val MP3QURAN_RECITERS_URL = "https://www.mp3quran.net/api/v3/reciters?language=ar"
    private const val ALQURAN_EDITIONS_URL = "https://api.alquran.cloud/v1/edition/format/audio"
    private const val CDN_SURAH_INFO_URL = "https://cdn.islamic.network/quran/info/by-surah/info.json"
    private const val CDN_AYAH_INFO_URL = "https://cdn.islamic.network/quran/info/by-ayah/info.json"
    private const val CATALOG_SCHEMA_VERSION = "4"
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
    // Brand-new keys added for listening screen & resume (existing keys untouched)
    val AUTO_ADVANCE_ENABLED = booleanPreferencesKey("audio_auto_advance_enabled")
    val REPEAT_MODE = stringPreferencesKey("audio_repeat_mode")
    val LAST_LISTEN_SURAH_ID = intPreferencesKey("audio_last_listen_surah_id")
    val LAST_LISTEN_SURAH_NAME = stringPreferencesKey("audio_last_listen_surah_name")
    val LAST_LISTEN_RECITER_KEY = stringPreferencesKey("audio_last_listen_reciter_key")
    val LAST_LISTEN_RECITER_NAME = stringPreferencesKey("audio_last_listen_reciter_name")
    val LAST_LISTEN_POSITION_MS = longPreferencesKey("audio_last_listen_position_ms")
    val LAST_LISTEN_DURATION_MS = longPreferencesKey("audio_last_listen_duration_ms")
    val LAST_LISTEN_AYAH_ID = intPreferencesKey("audio_last_listen_ayah_id")
    val LAST_LISTEN_UPDATED_AT = longPreferencesKey("audio_last_listen_updated_at")
    // Phase 2 (v2.7.0) brand-new keys only (all existing keys strictly untouched)
    val OFFLINE_MODE_ENABLED = booleanPreferencesKey("audio_offline_mode_enabled")
    val FULL_DL_WIFI_ONLY = booleanPreferencesKey("audio_full_dl_wifi_only")
    // Phase 3 (v2.14.0) brand-new keys only (listening queue — existing keys strictly untouched)
    val QUEUE_MODE = stringPreferencesKey("audio_queue_mode_v1")
    val QUEUE_SHUFFLE_ORDER = stringPreferencesKey("audio_queue_shuffle_order_v1")
    val QUEUE_CUSTOM_ORDER = stringPreferencesKey("audio_queue_custom_order_v1")
    val QUEUE_CUSTOM_EXCLUDED = stringPreferencesKey("audio_queue_custom_excluded_v1")
    val QUEUE_CURRENT_INDEX = intPreferencesKey("audio_queue_current_index_v1")
    // v2.15.0 brand-new key only
    val QUEUE_PREV_NON_SHUFFLE_MODE = stringPreferencesKey("audio_queue_prev_mode_v2")
  }

  private val rootDir = File(context.filesDir, "quran_audio")
  private val downloadsDir = File(rootDir, "downloads")
  private val perAyahDir = File(rootDir, "per_ayah")
  private val perAyahStore = com.example.audio.PerAyahAudioStore(perAyahDir)
  private val timingsDir = File(rootDir, "timings") // Legacy cache (read-only migration fallback)
  private val persistentTimingsDir = File(context.filesDir, "timings")
  private val ayahTimingsStore = com.example.audio.AyahTimingsStore(persistentTimingsDir)
  private val quranComChaptersCacheFile = File(rootDir, "catalog_qurancom_chapters_ar.json")
  private val quranComAyahRecsCacheFile = File(rootDir, "catalog_qurancom_ayah_recs_ar.json")
  private val mp3QuranCacheFile = File(rootDir, "catalog_mp3quran_ar.json")
  private val alQuranEditionsCacheFile = File(rootDir, "catalog_alquran_editions.json")
  private val cdnSurahInfoCacheFile = File(rootDir, "catalog_cdn_surah_info.json")
  private val cdnAyahInfoCacheFile = File(rootDir, "catalog_cdn_ayah_info.json")
  private val catalogTimestampFile = File(rootDir, "catalog_updated_at.txt")
  private val catalogSchemaFile = File(rootDir, "catalog_schema_version.txt")
  private val downloadsIndexFile = File(rootDir, "downloads_index.json")
  private val downloadsIndexBackupFile = File(rootDir, "downloads_index.json.bak")
  private val persistedQueueFile = File(rootDir, "full_download_queue.json")

  private val catalogMutex = Mutex()
  private val downloadsMutex = Mutex()
  private val verifiedUrlCache = ConcurrentHashMap<String, Boolean>()
  private val quranComChapterAudioUrlCache = ConcurrentHashMap<String, String>()
  private val quranComAyahUrlsCache = ConcurrentHashMap<String, Map<Int, String>>()

  val preferencesFlow: Flow<AudioPreferences> = context.quranAudioDataStore.data.map { prefs ->
    val lastSurahId = prefs[Keys.LAST_LISTEN_SURAH_ID] ?: 0
    val lastSurahName = prefs[Keys.LAST_LISTEN_SURAH_NAME].orEmpty()
    val snapshot = if (lastSurahId in 1..114 && lastSurahName.isNotBlank()) {
      LastListenSnapshot(
        surahId = lastSurahId,
        surahNameAr = lastSurahName,
        reciterKey = prefs[Keys.LAST_LISTEN_RECITER_KEY].orEmpty(),
        reciterName = prefs[Keys.LAST_LISTEN_RECITER_NAME].orEmpty(),
        positionMs = (prefs[Keys.LAST_LISTEN_POSITION_MS] ?: 0L).coerceAtLeast(0L),
        durationMs = (prefs[Keys.LAST_LISTEN_DURATION_MS] ?: 0L).coerceAtLeast(0L),
        ayahId = prefs[Keys.LAST_LISTEN_AYAH_ID]?.takeIf { it > 0 },
        updatedAtMillis = (prefs[Keys.LAST_LISTEN_UPDATED_AT] ?: 0L).coerceAtLeast(0L),
      )
    } else {
      null
    }
    AudioPreferences(
      selectedReciterKey = prefs[Keys.SELECTED_RECITER_KEY].orEmpty(),
      qualityTier = AudioQualityTier.fromId(prefs[Keys.QUALITY_TIER]),
      playbackMode = AudioPlaybackMode.fromId(prefs[Keys.PLAYBACK_MODE]),
      playbackSpeed = (prefs[Keys.PLAYBACK_SPEED] ?: 1.0f).coerceIn(0.75f, 1.5f),
      memorizationReadSeconds = (prefs[Keys.MEM_READ_SECONDS] ?: 8).coerceIn(3, 30),
      memorizationRepeats = (prefs[Keys.MEM_REPEATS] ?: 2).coerceIn(1, 10),
      autoAdvanceEnabled = prefs[Keys.AUTO_ADVANCE_ENABLED] ?: true,
      repeatMode = AudioRepeatMode.fromId(prefs[Keys.REPEAT_MODE]),
      lastListenSnapshot = snapshot,
      offlineModeEnabled = prefs[Keys.OFFLINE_MODE_ENABLED] ?: false,
      fullDownloadWifiOnly = prefs[Keys.FULL_DL_WIFI_ONLY] ?: true,
      queueModeId = prefs[Keys.QUEUE_MODE] ?: "mushaf",
      queueShuffleOrderCsv = prefs[Keys.QUEUE_SHUFFLE_ORDER].orEmpty(),
      queueCustomOrderCsv = prefs[Keys.QUEUE_CUSTOM_ORDER].orEmpty(),
      queueCustomExcludedCsv = prefs[Keys.QUEUE_CUSTOM_EXCLUDED].orEmpty(),
      queueCurrentIndex = (prefs[Keys.QUEUE_CURRENT_INDEX] ?: 0).coerceAtLeast(0),
      queuePrevNonShuffleModeId = prefs[Keys.QUEUE_PREV_NON_SHUFFLE_MODE] ?: "mushaf",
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

  suspend fun saveAutoAdvanceEnabled(enabled: Boolean) {
    context.quranAudioDataStore.edit { it[Keys.AUTO_ADVANCE_ENABLED] = enabled }
  }

  suspend fun saveRepeatMode(mode: AudioRepeatMode) {
    context.quranAudioDataStore.edit { it[Keys.REPEAT_MODE] = mode.id }
  }

  suspend fun saveLastListenSnapshot(snapshot: LastListenSnapshot) {
    if (snapshot.surahId !in 1..114 || snapshot.surahNameAr.isBlank()) return
    context.quranAudioDataStore.edit {
      it[Keys.LAST_LISTEN_SURAH_ID] = snapshot.surahId
      it[Keys.LAST_LISTEN_SURAH_NAME] = snapshot.surahNameAr
      it[Keys.LAST_LISTEN_RECITER_KEY] = snapshot.reciterKey
      it[Keys.LAST_LISTEN_RECITER_NAME] = snapshot.reciterName
      it[Keys.LAST_LISTEN_POSITION_MS] = snapshot.positionMs.coerceAtLeast(0L)
      it[Keys.LAST_LISTEN_DURATION_MS] = snapshot.durationMs.coerceAtLeast(0L)
      if (snapshot.ayahId != null && snapshot.ayahId > 0) {
        it[Keys.LAST_LISTEN_AYAH_ID] = snapshot.ayahId
      } else {
        it.remove(Keys.LAST_LISTEN_AYAH_ID)
      }
      it[Keys.LAST_LISTEN_UPDATED_AT] = snapshot.updatedAtMillis
    }
  }

  suspend fun saveOfflineModeEnabled(enabled: Boolean) {
    context.quranAudioDataStore.edit { it[Keys.OFFLINE_MODE_ENABLED] = enabled }
  }

  suspend fun saveFullDownloadWifiOnly(wifiOnly: Boolean) {
    context.quranAudioDataStore.edit { it[Keys.FULL_DL_WIFI_ONLY] = wifiOnly }
  }

  suspend fun saveQueueState(
    modeId: String,
    shuffleOrderCsv: String,
    customOrderCsv: String,
    customExcludedCsv: String,
    currentIndex: Int,
    previousNonShuffleModeId: String = "mushaf",
  ) {
    context.quranAudioDataStore.edit {
      it[Keys.QUEUE_MODE] = modeId
      it[Keys.QUEUE_SHUFFLE_ORDER] = shuffleOrderCsv
      it[Keys.QUEUE_CUSTOM_ORDER] = customOrderCsv
      it[Keys.QUEUE_CUSTOM_EXCLUDED] = customExcludedCsv
      it[Keys.QUEUE_CURRENT_INDEX] = currentIndex.coerceAtLeast(0)
      it[Keys.QUEUE_PREV_NON_SHUFFLE_MODE] = previousNonShuffleModeId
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

  fun isUnmeteredWifiConnected(): Boolean {
    return try {
      val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
      val network = cm.activeNetwork ?: return false
      val caps = cm.getNetworkCapabilities(network) ?: return false
      val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
      val isWifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
      val isUnmetered = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
      hasInternet && (isWifi || isUnmetered)
    } catch (_: Exception) {
      false
    }
  }

  fun getAvailableFreeSpaceBytes(): Long {
    return try {
      ensureDirectories()
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val sm = context.getSystemService(Context.STORAGE_SERVICE) as? StorageManager
        if (sm != null) {
          val uuid = sm.getUuidForPath(downloadsDir)
          val allocatable = sm.getAllocatableBytes(uuid)
          if (allocatable >= 0L) return allocatable
        }
      }
      StatFs(downloadsDir.absolutePath).availableBytes.coerceAtLeast(0L)
    } catch (_: Exception) {
      try {
        StatFs(downloadsDir.absolutePath).availableBytes.coerceAtLeast(0L)
      } catch (_: Exception) {
        0L
      }
    }
  }

  suspend fun savePersistedQueueJson(json: String) = withContext(Dispatchers.IO) {
    downloadsMutex.withLock {
      writeAtomicText(persistedQueueFile, json)
    }
  }

  suspend fun loadPersistedQueueJson(): String = withContext(Dispatchers.IO) {
    downloadsMutex.withLock {
      if (persistedQueueFile.isFile) readTextSafe(persistedQueueFile) else ""
    }
  }

  suspend fun clearPersistedQueueJson() = withContext(Dispatchers.IO) {
    downloadsMutex.withLock {
      if (persistedQueueFile.exists()) persistedQueueFile.delete()
    }
  }

  /**
   * Probes actual Content-Length via HTTP HEAD (no guessing!) for remaining surahs.
   */
  suspend fun estimateRemainingDownloadSize(
    reciter: QuranReciterMoshaf,
    remainingSurahIds: List<Int>,
    requestedTier: AudioQualityTier,
    onProgress: (probedCount: Int, totalCount: Int, knownBytes: Long, unknownCount: Int) -> Unit,
  ): com.example.model.FullDownloadEstimate = withContext(Dispatchers.IO) {
    val total = remainingSurahIds.size
    val freeBytes = getAvailableFreeSpaceBytes()
    if (total == 0 || !isNetworkAvailable()) {
      return@withContext com.example.model.FullDownloadEstimate(
        reciterKey = reciter.key,
        remainingSurahIds = remainingSurahIds,
        knownTotalBytes = 0L,
        unknownSizeCount = total,
        probedCount = 0,
        totalToProbe = total,
        availableFreeBytes = freeBytes,
        isComplete = total == 0,
      )
    }

    val semaphore = kotlinx.coroutines.sync.Semaphore(6)
    val probed = java.util.concurrent.atomic.AtomicInteger(0)
    val knownBytes = java.util.concurrent.atomic.AtomicLong(0L)
    val unknownCount = java.util.concurrent.atomic.AtomicInteger(0)

    coroutineScope {
      remainingSurahIds.map { surahId ->
        async {
          semaphore.acquire()
          try {
            currentCoroutineContext().ensureActive()
            val len = probeTrackContentLength(reciter, surahId, requestedTier)
            if (len > 0L) {
              knownBytes.addAndGet(len)
            } else {
              unknownCount.incrementAndGet()
            }
            val done = probed.incrementAndGet()
            if (done % 3 == 0 || done == total) {
              onProgress(done, total, knownBytes.get(), unknownCount.get())
            }
          } finally {
            semaphore.release()
          }
        }
      }.forEach { it.await() }
    }

    com.example.model.FullDownloadEstimate(
      reciterKey = reciter.key,
      remainingSurahIds = remainingSurahIds,
      knownTotalBytes = knownBytes.get(),
      unknownSizeCount = unknownCount.get(),
      probedCount = total,
      totalToProbe = total,
      availableFreeBytes = getAvailableFreeSpaceBytes(),
      isComplete = true,
    )
  }

  private suspend fun probeTrackContentLength(
    reciter: QuranReciterMoshaf,
    surahId: Int,
    requestedTier: AudioQualityTier,
  ): Long {
    return try {
      val resolved = resolveTrackForPlayback(
        reciter = reciter,
        surahId = surahId,
        requestedTier = requestedTier,
        offlineModeEnabled = false,
      ) ?: return -1L
      if (resolved.isLocalFile) return 0L
      val url = resolved.streamOrLocalPath
      if (!QuranAudioJsonParser.isAllowedAudioUrl(url)) return -1L
      var conn: HttpURLConnection? = null
      try {
        conn = openSafeHttpConnection(url, "HEAD", PROBE_TIMEOUT_MS) ?: return -1L
        val code = conn.responseCode
        if (code in 200..299) {
          conn.contentLengthLong.takeIf { it > 0L } ?: -1L
        } else {
          -1L
        }
      } finally {
        conn?.disconnect()
      }
    } catch (ce: CancellationException) {
      throw ce
    } catch (_: Exception) {
      -1L
    }
  }

  suspend fun loadRecitersCatalog(forceRefresh: Boolean = false): CatalogLoadResult =
    withContext(Dispatchers.IO) {
      catalogMutex.withLock {
        ensureDirectories()
        val cached = readCachedCatalogLocked()
        val schemaMatches = catalogSchemaFile.isFile &&
          readTextSafe(catalogSchemaFile).trim() == CATALOG_SCHEMA_VERSION
        if (!forceRefresh && schemaMatches && cached.reciters.isNotEmpty() && !isNetworkAvailable()) {
          return@withLock cached
        }
        // Serve cached immediately if schema matches and fresh (< 24h)
        val cacheAgeMs = System.currentTimeMillis() - cached.updatedAtMillis
        if (!forceRefresh && schemaMatches && cached.reciters.isNotEmpty() && cacheAgeMs in 0L..86_400_000L) {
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

        // Fetch Quran.com API v4 + MP3Quran v3 + AlQuran.cloud + CDN metadata in parallel
        val fetched = coroutineScope {
          val qcomChaptersJob = async { fetchJsonOrNull(QURAN_COM_CHAPTER_RECITERS_URL) }
          val qcomAyahsJob = async { fetchJsonOrNull(QURAN_COM_AYAH_RECITATIONS_URL) }
          val mp3Job = async { fetchJsonOrNull(MP3QURAN_RECITERS_URL) }
          val aqcJob = async { fetchJsonOrNull(ALQURAN_EDITIONS_URL) }
          val surahInfoJob = async { fetchJsonOrNull(CDN_SURAH_INFO_URL) }
          val ayahInfoJob = async { fetchJsonOrNull(CDN_AYAH_INFO_URL) }
          listOf(
            qcomChaptersJob.await(),
            qcomAyahsJob.await(),
            mp3Job.await(),
            aqcJob.await(),
            surahInfoJob.await(),
            ayahInfoJob.await(),
          )
        }

        val qcomChaptersRaw = fetched[0]
        val qcomAyahsRaw = fetched[1]
        val mp3Raw = fetched[2]
        val aqcRaw = fetched[3]
        val surahInfoRaw = fetched[4]
        val ayahInfoRaw = fetched[5]

        val qcomChapters = qcomChaptersRaw
          ?.let { QuranAudioJsonParser.parseQuranComChapterRecitersJson(it) }
          .orEmpty()
        val qcomAyahs = qcomAyahsRaw
          ?.let { QuranAudioJsonParser.parseQuranComAyahRecitationsJson(it) }
          .orEmpty()
        val mp3Reciters = mp3Raw
          ?.let { QuranAudioJsonParser.parseMp3QuranRecitersJson(it) }
          .orEmpty()
        val surahBitrates = surahInfoRaw
          ?.let { QuranAudioJsonParser.parseCdnBitrateInfoJson(it) }
          ?.takeIf { it.isNotEmpty() }
          ?: cachedSurahBitratesLocked()
        val ayahBitrates = ayahInfoRaw
          ?.let { QuranAudioJsonParser.parseCdnBitrateInfoJson(it) }
          ?.takeIf { it.isNotEmpty() }
          ?: cachedAyahBitratesLocked()
        val aqcReciters = aqcRaw?.let {
          QuranAudioJsonParser.parseAlQuranAudioEditionsJson(it, surahBitrates, ayahBitrates)
        }.orEmpty()

        val merged = QuranAudioJsonParser.mergeReciterCatalogs(
          mp3QuranReciters = mp3Reciters,
          alQuranEditions = aqcReciters,
          quranComReciters = qcomChapters,
          quranComAyahRecitations = qcomAyahs,
        )
        if (merged.isNotEmpty()) {
          if (qcomChaptersRaw != null && qcomChapters.isNotEmpty()) {
            writeAtomicText(quranComChaptersCacheFile, qcomChaptersRaw)
          }
          if (qcomAyahsRaw != null && qcomAyahs.isNotEmpty()) {
            writeAtomicText(quranComAyahRecsCacheFile, qcomAyahsRaw)
          }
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
          writeAtomicText(catalogSchemaFile, CATALOG_SCHEMA_VERSION)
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
    val qcomChapters = if (quranComChaptersCacheFile.isFile) {
      QuranAudioJsonParser.parseQuranComChapterRecitersJson(readTextSafe(quranComChaptersCacheFile))
    } else {
      emptyList()
    }
    val qcomAyahs = if (quranComAyahRecsCacheFile.isFile) {
      QuranAudioJsonParser.parseQuranComAyahRecitationsJson(readTextSafe(quranComAyahRecsCacheFile))
    } else {
      emptyList()
    }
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
    val merged = QuranAudioJsonParser.mergeReciterCatalogs(
      mp3QuranReciters = mp3,
      alQuranEditions = aqc,
      quranComReciters = qcomChapters,
      quranComAyahRecitations = qcomAyahs,
    )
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

  /**
   * Safely migrates any legacy index entries with a blank reciterKey without moving or deleting
   * any audio files on disk. Creates a one-time backup (`downloads_index.json.bak`) before updating.
   */
  suspend fun migrateLegacyDownloadsIfNeeded(
    defaultReciterKey: String,
    defaultReciterName: String,
  ): List<DownloadedSurahAudio> = withContext(Dispatchers.IO) {
    downloadsMutex.withLock {
      ensureDirectories()
      if (!downloadsIndexFile.isFile) return@withLock emptyList()
      val rawJson = readTextSafe(downloadsIndexFile)
      val decoded = QuranAudioJsonParser.decodeDownloadedAudiosJson(rawJson)
      val valid = decoded.filter { item ->
        val f = File(downloadsDir, item.fileName)
        f.isFile && f.length() >= MIN_VALID_MP3_BYTES
      }
      val migration = com.example.audio.QuranDownloadLogic.migrateLegacyBlankReciterKeys(
        records = valid,
        fallbackReciterKey = defaultReciterKey,
        fallbackReciterName = defaultReciterName,
      )
      if (migration.migratedCount > 0) {
        if (!downloadsIndexBackupFile.exists()) {
          writeAtomicText(downloadsIndexBackupFile, rawJson)
        }
        writeAtomicText(
          downloadsIndexFile,
          QuranAudioJsonParser.encodeDownloadedAudiosJson(migration.records),
        )
      }
      migration.records.sortedByDescending { it.downloadedAtMillis }
    }
  }

  private fun cleanupStalePartFilesLocked() {
    // Keep .part files alive if a resumable full-Quran queue is persisted on disk
    if (persistedQueueFile.isFile && persistedQueueFile.length() > 10L) return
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
    offlineModeEnabled: Boolean = false,
  ): ResolvedAudioTrack? = withContext(Dispatchers.IO) {
    val downloads = loadDownloadedAudios().filter { it.reciterKey == reciter.key && it.surahId == surahId }
    val exactOffline = downloads.firstOrNull { it.qualityTier == requestedTier }
      ?.let { File(downloadsDir, it.fileName) }
      ?.takeIf { it.isFile && it.length() >= MIN_VALID_MP3_BYTES }

    val anyOfflineItem = downloads.firstOrNull()
    val anyOfflineFile = anyOfflineItem
      ?.let { File(downloadsDir, it.fileName) }
      ?.takeIf { it.isFile && it.length() >= MIN_VALID_MP3_BYTES }

    val online = !offlineModeEnabled && isNetworkAvailable()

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

    // Local-first rule: ALWAYS use any valid downloaded copy for this (reciter, surah)
    // regardless of whether offline mode is ON or OFF, or whether quality tier differs.
    if (anyOfflineItem != null && anyOfflineFile != null) {
      return@withContext QuranAudioJsonParser.resolveAudioTrackForReciter(
        reciter = reciter,
        surahId = surahId,
        requestedTier = requestedTier,
        anyOfflineDownload = anyOfflineItem,
        anyOfflinePath = anyOfflineFile.absolutePath,
        isNetworkAvailable = online,
      )
    }

    if (!online) return@withContext null

    when (reciter.source) {
      ReciterAudioSource.QURAN_COM -> {
        resolveVerifiedQuranComTrack(reciter, surahId, requestedTier)
      }

      ReciterAudioSource.ALQURAN_CLOUD -> {
        resolveVerifiedAlQuranTrack(
          reciter = reciter,
          surahId = surahId,
          requestedTier = requestedTier,
        ) ?: reciter.fallbackServerUrl.takeIf { it.isNotBlank() }?.let { server ->
          resolveVerifiedMp3QuranUrl(server, surahId, requestedTier, reciter.riwayahName)
        }
      }

      ReciterAudioSource.MP3QURAN -> {
        if (requestedTier != AudioQualityTier.HIGH &&
          reciter.hasMultiBitrateSupport &&
          reciter.fallbackEditionIdentifier.isNotBlank()
        ) {
          resolveVerifiedAlQuranEdition(
            editionIdentifier = reciter.fallbackEditionIdentifier,
            knownBitrates = reciter.availableBitratesKbps,
            surahId = surahId,
            requestedTier = requestedTier,
            strictTopMatchOnly = true,
          )?.let { return@withContext it }
        }
        resolveVerifiedMp3QuranUrl(reciter.serverUrl, surahId, requestedTier, reciter.riwayahName)
          ?: reciter.fallbackEditionIdentifier.takeIf { it.isNotBlank() }?.let { ed ->
            resolveVerifiedAlQuranEdition(ed, reciter.availableBitratesKbps, surahId, requestedTier)
          }
      }
    }
  }

  private fun resolveVerifiedQuranComTrack(
    reciter: QuranReciterMoshaf,
    surahId: Int,
    requestedTier: AudioQualityTier,
  ): ResolvedAudioTrack? {
    // If user explicitly asked for data saver or highest and a multi-bitrate fallback edition exists, try it first
    if (requestedTier != AudioQualityTier.HIGH &&
      reciter.hasMultiBitrateSupport &&
      reciter.fallbackEditionIdentifier.isNotBlank()
    ) {
      val preferredAlt = resolveVerifiedAlQuranEdition(
        editionIdentifier = reciter.fallbackEditionIdentifier,
        knownBitrates = reciter.availableBitratesKbps,
        surahId = surahId,
        requestedTier = requestedTier,
        strictTopMatchOnly = true,
      )
      if (preferredAlt != null) return preferredAlt
    }

    // Primary modern source: Quran.com API v4 chapter audio URL (hosted on download.quranicaudio.com / qurancdn)
    if (reciter.quranComChapterReciterId > 0) {
      val cacheKey = "${reciter.quranComChapterReciterId}:$surahId"
      val resolvedUrl = quranComChapterAudioUrlCache[cacheKey] ?: run {
        val apiUrl = "https://api.quran.com/api/v4/chapter_recitations/${reciter.quranComChapterReciterId}/$surahId"
        val raw = fetchJsonOrNull(apiUrl)
        val parsed = raw?.let { QuranAudioJsonParser.parseQuranComChapterAudioUrl(it, surahId) }
        if (parsed != null) {
          quranComChapterAudioUrlCache[cacheKey] = parsed
        }
        parsed
      }
      if (resolvedUrl != null && isUrlReachable(resolvedUrl)) {
        val alert = when (requestedTier) {
          AudioQualityTier.DATA_SAVER ->
            "المصدر يوفّر جودة قياسية نقية (~١٢٨ kbps) لهذا القارئ."
          AudioQualityTier.HIGHEST ->
            "يتم التشغيل بأعلى جودة متاحة من المصدر الرسمي (~١٢٨ kbps)."
          AudioQualityTier.HIGH -> null
        }
        return ResolvedAudioTrack(
          streamOrLocalPath = resolvedUrl,
          isLocalFile = false,
          effectiveQualityTier = AudioQualityTier.HIGH,
          effectiveBitrateKbps = 128,
          qualityFallbackAlert = alert,
          qualityLabelAr = "جودة عالية • Quran.com",
        )
      }
    }

    // Automatic fallback 1: verified Islamic Network edition if merged
    if (reciter.fallbackEditionIdentifier.isNotBlank()) {
      resolveVerifiedAlQuranEdition(
        editionIdentifier = reciter.fallbackEditionIdentifier,
        knownBitrates = reciter.availableBitratesKbps,
        surahId = surahId,
        requestedTier = requestedTier,
      )?.let { return it }
    }

    // Automatic fallback 2: MP3Quran mirror if merged
    if (reciter.fallbackServerUrl.isNotBlank()) {
      resolveVerifiedMp3QuranUrl(
        serverUrl = reciter.fallbackServerUrl,
        surahId = surahId,
        requestedTier = requestedTier,
        riwayahName = reciter.riwayahName,
      )?.let { return it }
    }

    return null
  }

  private fun resolveVerifiedMp3QuranUrl(
    serverUrl: String,
    surahId: Int,
    requestedTier: AudioQualityTier,
    riwayahName: String,
  ): ResolvedAudioTrack? {
    val url = QuranAudioJsonParser.buildMp3QuranSurahUrl(serverUrl, surahId) ?: return null
    if (!isUrlReachable(url)) return null
    val fallbackMsg = when (requestedTier) {
      AudioQualityTier.DATA_SAVER ->
        "الجودة الموّفرة للبيانات غير متوفرة لهذا القارئ من المصدر؛ تم التشغيل بالجودة المتاحة ($riwayahName)."
      AudioQualityTier.HIGHEST ->
        "هذا القارئ يوفّر بثًا بجودة قياسية واحدة من المصدر (~١٢٨ kbps)."
      AudioQualityTier.HIGH -> null
    }
    return ResolvedAudioTrack(
      streamOrLocalPath = url,
      isLocalFile = false,
      effectiveQualityTier = AudioQualityTier.HIGH,
      effectiveBitrateKbps = 128,
      qualityFallbackAlert = fallbackMsg,
      qualityLabelAr = "جودة قياسية (~١٢٨ kbps)",
    )
  }

  private fun resolveVerifiedAlQuranTrack(
    reciter: QuranReciterMoshaf,
    surahId: Int,
    requestedTier: AudioQualityTier,
  ): ResolvedAudioTrack? {
    return resolveVerifiedAlQuranEdition(
      editionIdentifier = reciter.editionIdentifier,
      knownBitrates = reciter.availableBitratesKbps,
      surahId = surahId,
      requestedTier = requestedTier,
    )
  }

  private fun resolveVerifiedAlQuranEdition(
    editionIdentifier: String,
    knownBitrates: List<Int>,
    surahId: Int,
    requestedTier: AudioQualityTier,
    strictTopMatchOnly: Boolean = false,
  ): ResolvedAudioTrack? {
    val orderedCandidates = if (strictTopMatchOnly) {
      listOfNotNull(requestedTier.preferredBitrates.firstOrNull { it in knownBitrates })
    } else {
      buildList {
        requestedTier.preferredBitrates.forEach { if (it in knownBitrates && it !in this) add(it) }
        knownBitrates.sortedDescending().forEach { if (it !in this) add(it) }
        if (isEmpty()) {
          listOf(128, 64, 192).forEach { add(it) }
        }
      }
    }

    for (bitrate in orderedCandidates) {
      val url = QuranAudioJsonParser.buildAlQuranSurahUrl(editionIdentifier, surahId, bitrate)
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

  suspend fun resolveQuranComAyahAudioUrls(
    reciter: QuranReciterMoshaf,
    surahId: Int,
  ): Map<Int, String> = withContext(Dispatchers.IO) {
    val recitationId = reciter.quranComAyahRecitationId
    if (recitationId <= 0 || surahId !in 1..114) return@withContext emptyMap()
    val cacheKey = "$recitationId:$surahId"
    quranComAyahUrlsCache[cacheKey]?.let { if (it.isNotEmpty()) return@withContext it }
    if (!isNetworkAvailable()) return@withContext emptyMap()

    val url = "https://api.quran.com/api/v4/recitations/$recitationId/by_chapter/$surahId?per_page=300"
    val raw = fetchJsonOrNull(url) ?: return@withContext emptyMap()
    val parsed = QuranAudioJsonParser.parseQuranComAyahAudioUrlsJson(raw)
    if (parsed.isNotEmpty()) {
      quranComAyahUrlsCache[cacheKey] = parsed
    }
    parsed
  }

  suspend fun resolveAyahAudioUrl(
    reciter: QuranReciterMoshaf,
    globalAyahNumber: Int,
    requestedTier: AudioQualityTier,
  ): Pair<String, String?>? = withContext(Dispatchers.IO) {
    val editionId = when {
      reciter.source == ReciterAudioSource.ALQURAN_CLOUD -> reciter.editionIdentifier
      reciter.fallbackEditionIdentifier.isNotBlank() -> reciter.fallbackEditionIdentifier
      else -> return@withContext null
    }
    val candidates = buildList {
      requestedTier.preferredBitrates.forEach { if (it !in this) add(it) }
      reciter.availableBitratesKbps.sortedDescending().forEach { if (it !in this) add(it) }
      listOf(128, 64, 192, 48, 32).forEach { if (it !in this) add(it) }
    }
    for (bitrate in candidates) {
      val url = QuranAudioJsonParser.buildAlQuranAyahUrl(editionId, globalAyahNumber, bitrate)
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

  /**
   * Fetches and caches official source-provided ayah timestamps from Quran.com API v4
   * (`?segments=true`). Stored under a separate new cache filename (`qcom_segments_*`).
   * Never alters existing downloads or MP3Quran timing caches.
   */
  suspend fun loadAyahTimingsForQuranCom(
    chapterReciterId: Int,
    surahId: Int,
  ): List<AyahTimingEntry> = withContext(Dispatchers.IO) {
    if (chapterReciterId <= 0 || surahId !in 1..114) return@withContext emptyList()
    ensureDirectories()
    val cacheFile = File(timingsDir, "qcom_segments_${chapterReciterId}_s${surahId}.json")
    if (cacheFile.isFile) {
      val cachedRaw = readTextSafe(cacheFile)
      val cached = QuranAudioJsonParser.parseQuranComChapterSegmentsJson(cachedRaw, surahId)
      if (cached.isNotEmpty()) {
        QuranAudioJsonParser.parseQuranComChapterAudioUrl(cachedRaw, surahId)?.let { url ->
          quranComChapterAudioUrlCache["$chapterReciterId:$surahId"] = url
        }
        return@withContext cached
      }
    }
    if (!isNetworkAvailable()) return@withContext emptyList()

    val url = "https://api.quran.com/api/v4/chapter_recitations/$chapterReciterId/$surahId?segments=true"
    val raw = fetchJsonOrNull(url) ?: return@withContext emptyList()
    val parsed = QuranAudioJsonParser.parseQuranComChapterSegmentsJson(raw, surahId)
    if (parsed.isNotEmpty()) {
      writeAtomicText(cacheFile, raw)
      QuranAudioJsonParser.parseQuranComChapterAudioUrl(raw, surahId)?.let { audioUrl ->
        quranComChapterAudioUrlCache["$chapterReciterId:$surahId"] = audioUrl
      }
    }
    parsed
  }

  /**
   * Loads validated ayah timings strictly from local persistent storage (`filesDir/timings/{reciter}/{surah}.json`).
   * Automatically migrates valid legacy cached timings if present (zero network calls).
   * Deletes any corrupt/truncated file discovered on read.
   */
  suspend fun loadLocalTimingsForReciter(
    reciter: QuranReciterMoshaf,
    surahId: Int,
  ): com.example.audio.TimingLoadResult = withContext(Dispatchers.IO) {
    if (surahId !in 1..114) return@withContext com.example.audio.TimingLoadResult.Missing
    ensureDirectories()
    val expectedCount = com.example.model.getStandardSurahVerseCount(surahId)

    when (val primary = ayahTimingsStore.readValidated(reciter.key, surahId, expectedCount)) {
      is com.example.audio.TimingLoadResult.Ready -> return@withContext primary
      is com.example.audio.TimingLoadResult.CorruptDeleted -> {
        // Attempt migration from legacy cache only if valid; otherwise return CorruptDeleted
        val migrated = tryMigrateLegacyTimingToStore(reciter, surahId, expectedCount)
        return@withContext if (migrated != null) {
          com.example.audio.TimingLoadResult.Ready(migrated)
        } else {
          primary
        }
      }
      is com.example.audio.TimingLoadResult.Missing -> {
        val migrated = tryMigrateLegacyTimingToStore(reciter, surahId, expectedCount)
        return@withContext if (migrated != null) {
          com.example.audio.TimingLoadResult.Ready(migrated)
        } else {
          com.example.audio.TimingLoadResult.Missing
        }
      }
    }
  }

  private fun tryMigrateLegacyTimingToStore(
    reciter: QuranReciterMoshaf,
    surahId: Int,
    expectedCount: Int,
  ): com.example.audio.StoredAyahTimings? {
    if (reciter.quranComChapterReciterId > 0) {
      val qcomFile = File(timingsDir, "qcom_segments_${reciter.quranComChapterReciterId}_s${surahId}.json")
      if (qcomFile.isFile) {
        val parsed = QuranAudioJsonParser.parseQuranComChapterSegmentsJson(readTextSafe(qcomFile), surahId)
        val stored = com.example.audio.StoredAyahTimings(
          reciterKey = reciter.key,
          surahId = surahId,
          source = com.example.audio.TimingSourceType.OFFICIAL_QURAN_COM,
          expectedVerseCount = expectedCount,
          entries = parsed,
        )
        if (ayahTimingsStore.saveValidated(stored)) return stored
      }
    }
    if (reciter.moshafId > 0) {
      val mp3File = File(timingsDir, "moshaf_${reciter.moshafId}_s${surahId}.json")
      if (mp3File.isFile) {
        val parsed = QuranAudioJsonParser.parseMp3QuranAyahTimingsJson(readTextSafe(mp3File), surahId)
        val stored = com.example.audio.StoredAyahTimings(
          reciterKey = reciter.key,
          surahId = surahId,
          source = com.example.audio.TimingSourceType.OFFICIAL_MP3QURAN,
          expectedVerseCount = expectedCount,
          entries = parsed,
        )
        if (ayahTimingsStore.saveValidated(stored)) return stored
      }
    }
    return null
  }

  /**
   * Fetches official source-provided ayah timings with an explicit [readTimeoutMs] and persists
   * valid records to `filesDir/timings/{reciter}/{surah}.json`. Never estimates timestamps.
   */
  suspend fun fetchAndStoreTimingsForReciter(
    reciter: QuranReciterMoshaf,
    surahId: Int,
    readTimeoutMs: Int = READ_TIMEOUT_MS,
  ): TimingFetchResult = withContext(Dispatchers.IO) {
    if (surahId !in 1..114) return@withContext TimingFetchResult.SourceUnavailable
    if (reciter.quranComChapterReciterId <= 0 && reciter.moshafId <= 0) {
      return@withContext TimingFetchResult.SourceUnavailable
    }
    if (!isNetworkAvailable()) return@withContext TimingFetchResult.NetworkOrError
    ensureDirectories()

    val expectedCount = com.example.model.getStandardSurahVerseCount(surahId)
    var sawSuccessfulHttpWithoutTimings = false
    var sawNetworkError = false

    if (reciter.quranComChapterReciterId > 0) {
      val url = "https://api.quran.com/api/v4/chapter_recitations/${reciter.quranComChapterReciterId}/$surahId?segments=true"
      val (httpOk, raw) = fetchJsonWithStatus(url, readTimeoutMs)
      if (!httpOk) {
        sawNetworkError = true
      } else if (raw != null) {
        val parsed = QuranAudioJsonParser.parseQuranComChapterSegmentsJson(raw, surahId)
        if (parsed.isNotEmpty()) {
          val stored = com.example.audio.StoredAyahTimings(
            reciterKey = reciter.key,
            surahId = surahId,
            source = com.example.audio.TimingSourceType.OFFICIAL_QURAN_COM,
            expectedVerseCount = expectedCount,
            entries = parsed,
          )
          if (ayahTimingsStore.saveValidated(stored)) {
            QuranAudioJsonParser.parseQuranComChapterAudioUrl(raw, surahId)?.let { audioUrl ->
              quranComChapterAudioUrlCache["${reciter.quranComChapterReciterId}:$surahId"] = audioUrl
            }
            return@withContext TimingFetchResult.Success(stored)
          }
          sawSuccessfulHttpWithoutTimings = true
        } else {
          sawSuccessfulHttpWithoutTimings = true
        }
      } else {
        sawSuccessfulHttpWithoutTimings = true
      }
    }

    if (reciter.moshafId > 0) {
      val url = "https://www.mp3quran.net/api/v3/ayat_timing?surah=$surahId&read=${reciter.moshafId}"
      val (httpOk, raw) = fetchJsonWithStatus(url, readTimeoutMs)
      if (!httpOk) {
        sawNetworkError = true
      } else if (raw != null) {
        val parsed = QuranAudioJsonParser.parseMp3QuranAyahTimingsJson(raw, surahId)
        if (parsed.isNotEmpty()) {
          val stored = com.example.audio.StoredAyahTimings(
            reciterKey = reciter.key,
            surahId = surahId,
            source = com.example.audio.TimingSourceType.OFFICIAL_MP3QURAN,
            expectedVerseCount = expectedCount,
            entries = parsed,
          )
          if (ayahTimingsStore.saveValidated(stored)) {
            return@withContext TimingFetchResult.Success(stored)
          }
          sawSuccessfulHttpWithoutTimings = true
        } else {
          sawSuccessfulHttpWithoutTimings = true
        }
      } else {
        sawSuccessfulHttpWithoutTimings = true
      }
    }

    when {
      sawSuccessfulHttpWithoutTimings && !sawNetworkError -> TimingFetchResult.SourceUnavailable
      else -> TimingFetchResult.NetworkOrError
    }
  }

  fun hasValidLocalTimings(reciterKey: String, surahId: Int): Boolean =
    ayahTimingsStore.readValidated(reciterKey, surahId) is com.example.audio.TimingLoadResult.Ready

  suspend fun countReadyTimingsByReciter(
    downloads: List<DownloadedSurahAudio>,
  ): Map<String, Int> = withContext(Dispatchers.IO) {
    ensureDirectories()
    val grouped = downloads.groupBy({ it.reciterKey }, { it.surahId })
    val result = LinkedHashMap<String, Int>(grouped.size)
    for ((reciterKey, surahIds) in grouped) {
      if (reciterKey.isBlank()) continue
      result[reciterKey] = ayahTimingsStore.countReadyForSurahs(reciterKey, surahIds.toSet())
    }
    result
  }

  suspend fun computeTimingsStorageStats(reciterKey: String): Pair<Long, Int> = withContext(Dispatchers.IO) {
    ensureDirectories()
    ayahTimingsStore.computeStorageStats(reciterKey)
  }

  suspend fun inspectReciter114Report(
    reciter: QuranReciterMoshaf,
    downloadedAudios: List<DownloadedSurahAudio>,
  ): List<com.example.audio.SurahTimingInspectionRow> = withContext(Dispatchers.IO) {
    ensureDirectories()
    val downloadedIds = downloadedAudios
      .filter { it.reciterKey == reciter.key }
      .map { it.surahId }
      .toSet()
    com.example.audio.AyahTimingsStore.inspectReciter114Report(
      downloadedSurahIds = downloadedIds,
      loadTiming = { surahId ->
        (ayahTimingsStore.readValidated(reciter.key, surahId) as? com.example.audio.TimingLoadResult.Ready)?.data
      },
      timingFileSizeBytes = { surahId ->
        ayahTimingsStore.getTimingFileSizeBytes(reciter.key, surahId)
      },
    )
  }

  /**
   * Loads official source-provided ayah timestamps for any reciter, reading the persistent
   * validated local store first and only fetching over network if missing.
   */
  suspend fun loadAyahTimingsForReciter(
    reciter: QuranReciterMoshaf,
    surahId: Int,
  ): List<AyahTimingEntry> = withContext(Dispatchers.IO) {
    when (val local = loadLocalTimingsForReciter(reciter, surahId)) {
      is com.example.audio.TimingLoadResult.Ready -> return@withContext local.data.entries
      else -> Unit
    }
    when (val fetched = fetchAndStoreTimingsForReciter(reciter, surahId)) {
      is TimingFetchResult.Success -> fetched.stored.entries
      else -> emptyList()
    }
  }

  /**
   * Loads official source-provided ayah timestamps strictly from local disk storage (zero network calls).
   * Safe to use in offline mode.
   */
  suspend fun loadCachedAyahTimingsForReciter(
    reciter: QuranReciterMoshaf,
    surahId: Int,
  ): List<AyahTimingEntry> = withContext(Dispatchers.IO) {
    when (val local = loadLocalTimingsForReciter(reciter, surahId)) {
      is com.example.audio.TimingLoadResult.Ready -> local.data.entries
      else -> emptyList()
    }
  }

  // =========================================================================
  // v2.13.0: Per-ayah zero-drift local audio store & parallel downloader
  // (NEVER deletes or modifies legacy full-surah downloads in downloadsDir)
  // =========================================================================

  suspend fun getLocalFullSurahFile(reciterKey: String, surahId: Int): File? =
    withContext(Dispatchers.IO) {
      val match = loadDownloadedAudios().firstOrNull { it.reciterKey == reciterKey && it.surahId == surahId }
        ?: return@withContext null
      File(downloadsDir, match.fileName).takeIf { it.isFile && it.length() >= MIN_VALID_MP3_BYTES }
    }

  suspend fun getPerAyahManifest(reciterKey: String, surahId: Int): com.example.audio.PerAyahSurahManifest? =
    withContext(Dispatchers.IO) {
      ensureDirectories()
      perAyahStore.readValidatedManifest(reciterKey, surahId)
    }

  fun getPerAyahFile(reciterKey: String, surahId: Int, ayahId: Int): File =
    perAyahStore.ayahFile(reciterKey, surahId, ayahId)

  suspend fun getPerAyahReadyByReciter(reciterKeys: Set<String>): Map<String, Set<Int>> =
    withContext(Dispatchers.IO) {
      ensureDirectories()
      val out = LinkedHashMap<String, Set<Int>>()
      for (key in reciterKeys) {
        if (key.isBlank()) continue
        val ids = perAyahStore.listReadySurahIds(key)
        if (ids.isNotEmpty()) out[key] = ids
      }
      out
    }

  fun supportsPerAyahDownload(reciter: QuranReciterMoshaf): Boolean =
    reciter.quranComAyahRecitationId > 0 ||
      reciter.source == ReciterAudioSource.ALQURAN_CLOUD ||
      reciter.fallbackEditionIdentifier.isNotBlank()

  /**
   * Checks whether [timings] match the actual frame-counted duration of [localFile] within 0.5%.
   */
  suspend fun validateTimingMatchesLocalAudio(
    localFile: File,
    timings: List<AyahTimingEntry>,
  ): com.example.audio.TimingDurationMatchResult = withContext(Dispatchers.IO) {
    val timingEnd = timings.maxOfOrNull { it.endMs } ?: 0L
    val actualDur = com.example.audio.SyncDiagnosticsRunner.measureExtractorDurationMs(localFile)
    com.example.audio.SyncDiagnosticsLogic.evaluateTimingDurationMatch(timingEnd, actualDur)
  }

  /**
   * Checks whether [timings] pass the asymmetric playback tail check for [localFile].
   */
  suspend fun validateTimingTailForPlayback(
    localFile: File,
    timings: List<AyahTimingEntry>,
  ): com.example.audio.PlaybackTailCheckResult = withContext(Dispatchers.IO) {
    val timingEnd = timings.maxOfOrNull { it.endMs } ?: 0L
    val actualDur = com.example.audio.SyncDiagnosticsRunner.measureExtractorDurationMs(localFile)
    com.example.audio.SyncDiagnosticsLogic.evaluateTimingTailForPlayback(timingEnd, actualDur)
  }

  /**
   * Estimates the total full-Quran download size for per-ayah files by probing real file sizes
   * of Surah Al-Fatihah (7 ayahs) from the reciter's actual per-ayah source.
   */
  suspend fun estimatePerAyahFullQuranBytes(
    reciter: QuranReciterMoshaf,
    requestedTier: AudioQualityTier,
    surahSummaries: List<com.example.model.SurahSummary>,
  ): Long = withContext(Dispatchers.IO) {
    if (!isNetworkAvailable() || !supportsPerAyahDownload(reciter)) return@withContext 0L
    val urls = resolvePerAyahSurahUrls(reciter, 1, requestedTier, surahSummaries)?.first ?: return@withContext 0L
    var sampleBytes = 0L
    var sampleCount = 0
    for (ayah in 1..minOf(7, urls.size)) {
      val url = urls[ayah] ?: continue
      val len = probeContentLengthOrNull(url)
      if (len != null && len > 0L) {
        sampleBytes += len
        sampleCount++
      }
    }
    com.example.audio.PerAyahAudioStore.estimateFullQuranBytes(sampleBytes, sampleCount)
  }

  private suspend fun resolvePerAyahSurahUrls(
    reciter: QuranReciterMoshaf,
    surahId: Int,
    requestedTier: AudioQualityTier,
    surahSummaries: List<com.example.model.SurahSummary>,
  ): Pair<Map<Int, String>, com.example.audio.PerAyahSourceType>? {
    val expected = com.example.model.getStandardSurahVerseCount(surahId)
    if (expected <= 0) return null

    if (reciter.quranComAyahRecitationId > 0) {
      val qcom = resolveQuranComAyahAudioUrls(reciter, surahId)
      if (qcom.size >= expected) {
        return qcom to com.example.audio.PerAyahSourceType.QURAN_COM_BY_CHAPTER
      }
    }

    val editionId = when {
      reciter.source == ReciterAudioSource.ALQURAN_CLOUD -> reciter.editionIdentifier
      reciter.fallbackEditionIdentifier.isNotBlank() -> reciter.fallbackEditionIdentifier
      else -> return null
    }
    val bitrate = resolveEffectivePerAyahBitrate(reciter, editionId, requestedTier, surahSummaries)
    val map = LinkedHashMap<Int, String>(expected)
    for (ayah in 1..expected) {
      val globalNum = com.example.model.computeGlobalAyahNumber(surahSummaries, surahId, ayah)
      val url = QuranAudioJsonParser.buildAlQuranAyahUrl(editionId, globalNum, bitrate) ?: return null
      map[ayah] = url
    }
    return map to com.example.audio.PerAyahSourceType.ISLAMIC_NETWORK_CDN
  }

  private fun resolveEffectivePerAyahBitrate(
    reciter: QuranReciterMoshaf,
    editionId: String,
    requestedTier: AudioQualityTier,
    surahSummaries: List<com.example.model.SurahSummary>,
  ): Int {
    val probeGlobal = com.example.model.computeGlobalAyahNumber(surahSummaries, 1, 1)
    val candidates = buildList {
      requestedTier.preferredBitrates.forEach { if (it !in this) add(it) }
      reciter.availableBitratesKbps.sortedDescending().forEach { if (it !in this) add(it) }
      listOf(128, 64, 192, 48, 32).forEach { if (it !in this) add(it) }
    }
    for (br in candidates) {
      val url = QuranAudioJsonParser.buildAlQuranAyahUrl(editionId, probeGlobal, br) ?: continue
      if (isUrlReachable(url)) return br
    }
    return 128
  }

  /**
   * Downloads all ayahs of [surahId] as separate local MP3 files using 4 concurrent connections,
   * resuming existing valid files, verifying headers & real durations, and writing `manifest.json`.
   */
  suspend fun downloadSurahPerAyah(
    reciter: QuranReciterMoshaf,
    surahId: Int,
    requestedTier: AudioQualityTier,
    surahSummaries: List<com.example.model.SurahSummary>,
    onAyahProgress: (doneAyahs: Int, totalAyahs: Int) -> Unit,
  ): Result<com.example.audio.PerAyahSurahManifest> = withContext(Dispatchers.IO) {
    if (!isNetworkAvailable()) {
      return@withContext Result.failure(IOException("لا يوجد اتصال بالإنترنت."))
    }
    if (!supportsPerAyahDownload(reciter)) {
      return@withContext Result.failure(IOException("هذا القارئ لا يدعم التنزيل آية بآية."))
    }
    ensureDirectories()

    val existing = perAyahStore.readValidatedManifest(reciter.key, surahId)
    if (existing != null) {
      onAyahProgress(existing.expectedVerseCount, existing.expectedVerseCount)
      return@withContext Result.success(existing)
    }

    val (urlMap, sourceType) = resolvePerAyahSurahUrls(reciter, surahId, requestedTier, surahSummaries)
      ?: return@withContext Result.failure(IOException("تعذر الحصول على روابط الآيات لهذا القارئ."))

    val expected = com.example.model.getStandardSurahVerseCount(surahId)
    val dir = perAyahStore.surahDir(reciter.key, surahId)
    if (!dir.exists()) dir.mkdirs()

    val semaphore = Semaphore(4)
    val durations = LongArray(expected)
    val sizes = LongArray(expected)
    val completedCounter = java.util.concurrent.atomic.AtomicInteger(0)
    var firstError: Throwable? = null

    coroutineScope {
      (1..expected).map { ayah ->
        async {
          semaphore.withPermit {
            currentCoroutineContext().ensureActive()
            val targetFile = perAyahStore.ayahFile(reciter.key, surahId, ayah)
            if (targetFile.isFile && targetFile.length() >= com.example.audio.PerAyahAudioStore.MIN_VALID_AYAH_BYTES && hasValidAudioHeader(targetFile)) {
              val dur = measureLocalAyahDurationMs(targetFile)
              if (dur > 0L) {
                durations[ayah - 1] = dur
                sizes[ayah - 1] = targetFile.length()
                onAyahProgress(completedCounter.incrementAndGet(), expected)
                return@withPermit
              }
            }

            val url = urlMap[ayah] ?: run {
              firstError = IOException("رابط الآية $ayah غير متوفر.")
              return@withPermit
            }
            var ok = false
            for (attempt in 1..3) {
              if (downloadSingleAyahFile(url, targetFile)) {
                val dur = measureLocalAyahDurationMs(targetFile)
                if (dur > 0L) {
                  durations[ayah - 1] = dur
                  sizes[ayah - 1] = targetFile.length()
                  ok = true
                  break
                } else {
                  runCatching { targetFile.delete() }
                }
              }
              if (attempt < 3) kotlinx.coroutines.delay(350L)
            }
            if (!ok) {
              if (firstError == null) {
                firstError = IOException("تعذر تنزيل الآية $ayah من سورة $surahId.")
              }
            } else {
              onAyahProgress(completedCounter.incrementAndGet(), expected)
            }
          }
        }
      }.forEach { it.await() }
    }

    val err = firstError
    if (err != null || durations.any { it <= 0L }) {
      return@withContext Result.failure(err ?: IOException("بعض ملفات الآيات لم تكتمل."))
    }

    val manifest = com.example.audio.PerAyahSurahManifest(
      reciterKey = reciter.key,
      surahId = surahId,
      source = sourceType,
      expectedVerseCount = expected,
      ayahDurationsMs = durations.toList(),
      totalBytes = sizes.sum(),
    )
    if (!perAyahStore.saveManifest(manifest)) {
      return@withContext Result.failure(IOException("تعذر حفظ فهرس الآيات محليًا."))
    }
    Result.success(manifest)
  }

  private fun downloadSingleAyahFile(urlString: String, target: File): Boolean {
    if (!QuranAudioJsonParser.isAllowedAudioUrl(urlString)) return false
    val tmp = File(target.parentFile, "${target.name}.part")
    val conn = openSafeHttpConnection(urlString, "GET", readTimeoutMs = 15_000, connectTimeoutMs = 8_000)
      ?: return false
    return try {
      if (conn.responseCode !in 200..299) return false
      conn.inputStream.use { input ->
        FileOutputStream(tmp).use { output ->
          val buf = ByteArray(16 * 1024)
          while (true) {
            val n = input.read(buf)
            if (n <= 0) break
            output.write(buf, 0, n)
          }
          output.flush()
        }
      }
      if (tmp.length() < com.example.audio.PerAyahAudioStore.MIN_VALID_AYAH_BYTES || !hasValidAudioHeader(tmp)) {
        runCatching { tmp.delete() }
        return false
      }
      if (target.exists()) target.delete()
      if (!tmp.renameTo(target)) {
        tmp.copyTo(target, overwrite = true)
        tmp.delete()
      }
      true
    } catch (_: Exception) {
      runCatching { tmp.delete() }
      false
    } finally {
      conn.disconnect()
    }
  }

  private fun measureLocalAyahDurationMs(file: File): Long {
    val mmr = android.media.MediaMetadataRetriever()
    val fromMmr = try {
      mmr.setDataSource(file.absolutePath)
      mmr.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
    } catch (_: Exception) {
      0L
    } finally {
      runCatching { mmr.release() }
    }
    if (fromMmr > 0L) return fromMmr
    return com.example.audio.SyncDiagnosticsRunner.measureExtractorDurationMs(file)
  }

  private fun probeContentLengthOrNull(urlString: String): Long? {
    if (!QuranAudioJsonParser.isAllowedAudioUrl(urlString)) return null
    val conn = openSafeHttpConnection(urlString, "HEAD", readTimeoutMs = PROBE_TIMEOUT_MS, connectTimeoutMs = PROBE_TIMEOUT_MS)
      ?: return null
    return try {
      if (conn.responseCode in 200..299) {
        conn.contentLengthLong.takeIf { it > 0L }
      } else {
        null
      }
    } catch (_: Exception) {
      null
    } finally {
      conn.disconnect()
    }
  }

  suspend fun downloadSurah(
    reciter: QuranReciterMoshaf,
    surahId: Int,
    surahNameAr: String,
    requestedTier: AudioQualityTier,
    onProgress: (bytesDownloaded: Long, totalBytes: Long) -> Unit,
    resumable: Boolean = false,
  ): Result<DownloadCompletedResult> = withContext(Dispatchers.IO) {
    if (!isNetworkAvailable()) {
      return@withContext Result.failure(IOException("لا يوجد اتصال بالإنترنت للتنزيل الآن."))
    }
    val resolved = resolveTrackForPlayback(
      reciter = reciter,
      surahId = surahId,
      requestedTier = requestedTier,
      offlineModeEnabled = false,
    ) ?: return@withContext Result.failure(IOException("تعذر الوصول إلى رابط التلاوة لهذه السورة عند القارئ المختار."))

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
    val existingPartLen = if (resumable && partFile.isFile) partFile.length().coerceAtLeast(0L) else {
      if (partFile.exists()) partFile.delete()
      0L
    }

    try {
      val extraHeaders = if (existingPartLen > 0L) {
        mapOf("Range" to "bytes=$existingPartLen-")
      } else {
        emptyMap()
      }
      val conn = openSafeHttpConnection(
        initialUrl = resolved.streamOrLocalPath,
        method = "GET",
        readTimeoutMs = READ_TIMEOUT_MS,
        extraHeaders = extraHeaders,
      ) ?: return@withContext Result.failure(IOException("تعذر فتح الاتصال الآمن بالخادم"))

      try {
        val code = conn.responseCode
        if (code == 416 && existingPartLen > 0L) {
          // Server reports range already satisfied — verify existing part file
          if (com.example.audio.QuranDownloadLogic.isCompleteDownloadSize(existingPartLen, -1L) &&
            hasValidAudioHeader(partFile)
          ) {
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
            return@withContext Result.success(DownloadCompletedResult(record, resolved.qualityFallbackAlert))
          } else {
            partFile.delete()
            return@withContext Result.failure(IOException("الملف المؤقت غير صالح؛ يرجى إعادة المحاولة"))
          }
        }

        if (code !in 200..299 && code != 206) {
          return@withContext Result.failure(IOException("استجابة غير متوقعة من الخادم ($code)"))
        }
        val contentType = conn.contentType.orEmpty().lowercase()
        if (contentType.contains("text/html") || contentType.contains("application/json")) {
          return@withContext Result.failure(IOException("الملف المطلوب غير متاح كملف صوتي لهذا القارئ"))
        }

        val isResumed206 = code == 206 && existingPartLen > 0L
        val resumeOffset = if (isResumed206) existingPartLen else 0L
        if (!isResumed206 && partFile.exists()) {
          partFile.delete()
        }

        val responseContentLen = conn.contentLengthLong.takeIf { it > 0L } ?: -1L
        val totalBytes = if (isResumed206 && responseContentLen > 0L) {
          resumeOffset + responseContentLen
        } else {
          // Parse Content-Range total if provided (e.g. bytes 100-999/1000)
          val rangeTotal = if (isResumed206) {
            conn.getHeaderField("Content-Range")
              ?.substringAfterLast('/')
              ?.trim()
              ?.toLongOrNull()
              ?.takeIf { it > 0L }
          } else {
            null
          }
          rangeTotal ?: responseContentLen
        }

        var downloaded = resumeOffset
        var lastReportBytes = downloaded
        var lastReportTime = 0L

        conn.inputStream.use { input ->
          FileOutputStream(partFile, isResumed206).use { output ->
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

        if (!com.example.audio.QuranDownloadLogic.isCompleteDownloadSize(downloaded, totalBytes)) {
          partFile.delete()
          return@withContext Result.failure(IOException("حجم الملف المُنزَّل غير مكتمل؛ يرجى إعادة المحاولة"))
        }

        if (!hasValidAudioHeader(partFile)) {
          partFile.delete()
          return@withContext Result.failure(IOException("الملف المُنزَّل تالف أو ليس ملفًا صوتيًا صالحًا"))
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

        // Fetch and store official ayah timings in the same task without failing audio download.
        if (loadLocalTimingsForReciter(reciter, surahId) !is com.example.audio.TimingLoadResult.Ready) {
          runCatching { fetchAndStoreTimingsForReciter(reciter, surahId, readTimeoutMs = 10_000) }
        }

        Result.success(DownloadCompletedResult(record, resolved.qualityFallbackAlert))
      } finally {
        conn.disconnect()
      }
    } catch (ce: CancellationException) {
      if (!resumable) partFile.delete()
      throw ce
    } catch (e: IOException) {
      // Keep .part file on resumable queue downloads unless disk is full
      val isFullDisk = e.message?.contains("ENOSPC", ignoreCase = true) == true ||
        e.message?.contains("No space", ignoreCase = true) == true
      if (!resumable || isFullDisk) partFile.delete()
      val msg = if (isFullDisk) {
        "مساحة التخزين غير كافية لإكمال التنزيل."
      } else {
        "انقطع التنزيل بسبب خطأ في الشبكة. يمكنك إعادة المحاولة."
      }
      Result.failure(IOException(msg))
    } catch (_: Exception) {
      if (!resumable) partFile.delete()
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

  suspend fun deleteAllDownloadsForReciter(reciterKey: String): List<DownloadedSurahAudio> =
    withContext(Dispatchers.IO) {
      downloadsMutex.withLock {
        val current = loadAndReconcileDownloadsLocked()
        val toDelete = current.filter { it.reciterKey == reciterKey }
        for (item in toDelete) {
          val f = File(downloadsDir, item.fileName)
          if (f.exists()) f.delete()
        }
        val updated = current.filterNot { it.reciterKey == reciterKey }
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

  private fun hasValidAudioHeader(file: File): Boolean {
    if (!file.isFile || file.length() < 8L) return false
    return try {
      val header = ByteArray(12)
      val read = java.io.FileInputStream(file).use { it.read(header) }
      if (read < 4) return false
      val slice = if (read == header.size) header else header.copyOf(read)
      com.example.audio.QuranDownloadLogic.isValidAudioHeaderBytes(slice)
    } catch (_: Exception) {
      false
    }
  }

  private fun isUrlReachable(urlString: String): Boolean {
    verifiedUrlCache[urlString]?.let { if (it) return true }
    if (!QuranAudioJsonParser.isAllowedAudioUrl(urlString)) return false

    var headConn: HttpURLConnection? = null
    var shouldTryRangeGet = false
    try {
      headConn = openSafeHttpConnection(urlString, "HEAD", PROBE_TIMEOUT_MS)
      if (headConn != null) {
        val code = headConn.responseCode
        val contentType = headConn.contentType.orEmpty().lowercase()
        val isBadType = contentType.contains("text/html") || contentType.contains("application/json")
        if (code in 200..299 && !isBadType) {
          verifiedUrlCache[urlString] = true
          return true
        }
        if (code == 400 || code == 403 || code == 405 || code == 501) {
          shouldTryRangeGet = true
        } else {
          return false
        }
      } else {
        shouldTryRangeGet = true
      }
    } catch (_: Exception) {
      shouldTryRangeGet = true
    } finally {
      headConn?.disconnect()
    }

    if (!shouldTryRangeGet) return false

    var getConn: HttpURLConnection? = null
    return try {
      getConn = openSafeHttpConnection(
        initialUrl = urlString,
        method = "GET",
        readTimeoutMs = PROBE_TIMEOUT_MS,
        extraHeaders = mapOf("Range" to "bytes=0-1"),
      ) ?: return false
      val code = getConn.responseCode
      val contentType = getConn.contentType.orEmpty().lowercase()
      val isBadType = contentType.contains("text/html") || contentType.contains("application/json")
      val ok = (code in 200..299 || code == 206) && !isBadType
      if (ok) verifiedUrlCache[urlString] = true
      ok
    } catch (_: Exception) {
      false
    } finally {
      getConn?.disconnect()
    }
  }

  private fun fetchJsonOrNull(urlString: String): String? =
    fetchJsonWithStatus(urlString, READ_TIMEOUT_MS).second

  private fun fetchJsonWithStatus(urlString: String, readTimeoutMs: Int): Pair<Boolean, String?> {
    if (!QuranAudioJsonParser.isAllowedAudioUrl(urlString)) return false to null
    val connectTimeout = minOf(CONNECT_TIMEOUT_MS, readTimeoutMs.coerceAtLeast(1_000))
    val conn = openSafeHttpConnection(
      initialUrl = urlString,
      method = "GET",
      readTimeoutMs = readTimeoutMs,
      connectTimeoutMs = connectTimeout,
    ) ?: return false to null
    return try {
      val code = conn.responseCode
      if (code == 404) return true to null
      if (code !in 200..299) return false to null
      val body = conn.inputStream.use { input ->
        val buffer = ByteArray(16 * 1024)
        val out = java.io.ByteArrayOutputStream()
        var total = 0
        while (true) {
          val n = input.read(buffer)
          if (n <= 0) break
          total += n
          if (total > MAX_JSON_RESPONSE_BYTES) return false to null
          out.write(buffer, 0, n)
        }
        out.toString(Charsets.UTF_8.name())
      }
      true to body
    } catch (_: Exception) {
      false to null
    } finally {
      conn.disconnect()
    }
  }

  private fun openSafeHttpConnection(
    initialUrl: String,
    method: String,
    readTimeoutMs: Int,
    extraHeaders: Map<String, String> = emptyMap(),
    connectTimeoutMs: Int = CONNECT_TIMEOUT_MS,
  ): HttpURLConnection? {
    var currentUrl = QuranAudioJsonParser.normalizeHttpsAudioUrl(initialUrl) ?: return null
    for (hop in 0 until 4) {
      if (!QuranAudioJsonParser.isAllowedAudioUrl(currentUrl)) return null
      val conn = (URL(currentUrl).openConnection() as? HttpURLConnection) ?: return null
      conn.instanceFollowRedirects = false
      conn.requestMethod = method
      conn.connectTimeout = connectTimeoutMs
      conn.readTimeout = readTimeoutMs
      conn.setRequestProperty("User-Agent", "AzkariApp/${BuildConfig.VERSION_NAME} (Android)")
      conn.setRequestProperty("Accept", "*/*")
      for ((k, v) in extraHeaders) {
        conn.setRequestProperty(k, v)
      }
      conn.connect()
      val code = conn.responseCode
      if (code in 300..399) {
        val location = conn.getHeaderField("Location").orEmpty().trim()
        conn.disconnect()
        if (location.isBlank()) return null
        val nextUrl = when {
          location.startsWith("//") -> "https:$location"
          location.startsWith("/") -> {
            val base = URL(currentUrl)
            "https://${base.host}$location"
          }
          else -> location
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
    if (!perAyahDir.exists()) perAyahDir.mkdirs()
    if (!timingsDir.exists()) timingsDir.mkdirs()
    if (!persistentTimingsDir.exists()) persistentTimingsDir.mkdirs()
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
