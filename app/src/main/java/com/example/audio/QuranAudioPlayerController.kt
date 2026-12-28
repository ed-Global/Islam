package com.example.audio

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.os.SystemClock
import com.example.data.CatalogLoadResult
import com.example.data.QuranAudioRepository
import com.example.model.AudioPlaybackMode
import com.example.model.AudioPlayerUiState
import com.example.model.AudioQualityTier
import com.example.model.AudioRepeatMode
import com.example.model.AyahTimingEntry
import com.example.model.DownloadedSurahAudio
import com.example.model.LastListenSnapshot
import com.example.model.MemorizationConfig
import com.example.model.MemorizationPhase
import com.example.model.MemorizationRuntimeState
import com.example.model.MissingAyahTimingPrompt
import com.example.model.QuranReciterMoshaf
import com.example.model.ReciterAudioSource
import com.example.model.SurahDownloadProgress
import com.example.model.SurahSummary
import com.example.model.computeGlobalAyahNumber
import com.example.model.toArabicIndicDigits
import com.example.util.QuranAudioJsonParser
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

interface QuranPlaybackServiceBridge {
  fun onPlaybackStateChanged(state: AudioPlayerUiState)
  fun onRequestStopService()
}

/**
 * Process-local holder allowing [QuranPlaybackService] to interact with the exact same
 * active [QuranAudioPlayerController] instance for lock-screen & notification controls.
 */
object QuranAudioControllerHolder {
  private val lock = Any()
  private var processScope: CoroutineScope? = null

  @Volatile
  var activeController: QuranAudioPlayerController? = null

  fun getOrCreate(
    application: Application,
    surahSummariesProvider: () -> List<SurahSummary>,
  ): QuranAudioPlayerController {
    synchronized(lock) {
      val existing = activeController
      if (existing != null) {
        existing.updateSurahSummariesProvider(surahSummariesProvider)
        return existing
      }
      val scope = processScope ?: CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).also {
        processScope = it
      }
      return QuranAudioPlayerController(
        application = application,
        scope = scope,
        surahSummariesProvider = surahSummariesProvider,
      ).also {
        activeController = it
      }
    }
  }
}

private sealed class RetryablePlayRequest {
  data class FullSurah(
    val surahId: Int,
    val surahNameAr: String,
    val startPositionMs: Long = 0L,
  ) : RetryablePlayRequest()

  data class FromAyah(
    val surahId: Int,
    val surahNameAr: String,
    val startAyah: Int,
    val endAyah: Int?,
    val singleAyahOnly: Boolean,
    val repeatCount: Int,
  ) : RetryablePlayRequest()
}

class QuranAudioPlayerController(
  private val application: Application,
  private val scope: CoroutineScope,
  @Volatile private var surahSummariesProvider: () -> List<SurahSummary>,
) {
  fun updateSurahSummariesProvider(provider: () -> List<SurahSummary>) {
    val previous = surahSummariesProvider
    surahSummariesProvider = {
      val latest = provider()
      if (latest.isNotEmpty()) latest else previous()
    }
  }

  fun shouldKeepAliveInBackground(): Boolean {
    val state = _uiState.value
    return QuranAudioLogic.shouldKeepServiceAlive(
      isPlaying = state.isPlaying,
      isBuffering = state.isBuffering,
      hasPreparedSession = isPlayerPrepared && state.activeSurahId != null,
      sleepTimerExpired = currentSessionSleepExpired,
      stoppedByUser = currentSessionStopByUser,
      playlistFinished = currentSessionPlaylistFinished,
    )
  }

  fun persistLastListenNow() {
    maybePersistLastListenSnapshot(force = true)
  }

  private val repository = QuranAudioRepository(application)
  private val audioManager = application.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

  private val _uiState = MutableStateFlow(AudioPlayerUiState())
  val uiState: StateFlow<AudioPlayerUiState> = _uiState.asStateFlow()

  private val _downloadedAudios = MutableStateFlow<List<DownloadedSurahAudio>>(emptyList())
  val downloadedAudios: StateFlow<List<DownloadedSurahAudio>> = _downloadedAudios.asStateFlow()

  private val _downloadProgressMap = MutableStateFlow<Map<String, SurahDownloadProgress>>(emptyMap())
  val downloadProgressMap: StateFlow<Map<String, SurahDownloadProgress>> =
    _downloadProgressMap.asStateFlow()

  val downloadQueueState: StateFlow<com.example.model.FullDownloadQueueState> =
    QuranDownloadQueueManager.queueState

  private val _fullDownloadEstimate = MutableStateFlow<com.example.model.FullDownloadEstimate?>(null)
  val fullDownloadEstimate: StateFlow<com.example.model.FullDownloadEstimate?> =
    _fullDownloadEstimate.asStateFlow()

  private val _isEstimatingDownloadSize = MutableStateFlow(false)
  val isEstimatingDownloadSize: StateFlow<Boolean> = _isEstimatingDownloadSize.asStateFlow()

  private val _showFullDownloadReciterPicker = MutableStateFlow(false)
  val showFullDownloadReciterPicker: StateFlow<Boolean> =
    _showFullDownloadReciterPicker.asStateFlow()

  private val _selectedFullDownloadReciter = MutableStateFlow<QuranReciterMoshaf?>(null)
  val selectedFullDownloadReciter: StateFlow<QuranReciterMoshaf?> =
    _selectedFullDownloadReciter.asStateFlow()

  private val _selectedFullDownloadQuality = MutableStateFlow<AudioQualityTier?>(null)
  val selectedFullDownloadQuality: StateFlow<AudioQualityTier?> =
    _selectedFullDownloadQuality.asStateFlow()

  private val _timingsBackfillState = MutableStateFlow(TimingsBackfillState())
  val timingsBackfillState: StateFlow<TimingsBackfillState> = _timingsBackfillState.asStateFlow()

  private val _timingsReadyCountByReciter = MutableStateFlow<Map<String, Int>>(emptyMap())
  val timingsReadyCountByReciter: StateFlow<Map<String, Int>> = _timingsReadyCountByReciter.asStateFlow()

  private val _perAyahReadyByReciter = MutableStateFlow<Map<String, Set<Int>>>(emptyMap())
  val perAyahReadyByReciter: StateFlow<Map<String, Set<Int>>> = _perAyahReadyByReciter.asStateFlow()

  private val _perAyahDownloadState = MutableStateFlow(com.example.model.PerAyahDownloadState())
  val perAyahDownloadState: StateFlow<com.example.model.PerAyahDownloadState> =
    _perAyahDownloadState.asStateFlow()

  private val _syncReport = MutableStateFlow<SyncAccuracyReport?>(null)
  val syncReport: StateFlow<SyncAccuracyReport?> = _syncReport.asStateFlow()

  private val _isRunningSyncDiagnostic = MutableStateFlow(false)
  val isRunningSyncDiagnostic: StateFlow<Boolean> = _isRunningSyncDiagnostic.asStateFlow()

  private val _syncDiagnosticProgress = MutableStateFlow<String?>(null)
  val syncDiagnosticProgress: StateFlow<String?> = _syncDiagnosticProgress.asStateFlow()

  private var perAyahDownloadJob: Job? = null
  private var backfillJob: Job? = null
  private var estimateJob: Job? = null
  @Volatile private var activeTimingsReciterKey: String = ""
  @Volatile private var activePerAyahSession: PerAyahSessionState? = null
  private var nextGaplessPlayer: MediaPlayer? = null
  private var nextGaplessAyahId: Int? = null
  private val activeDownloadJobs = ConcurrentHashMap<String, Job>()
  private var mediaPlayer: MediaPlayer? = null
  private var preloadedNextPlayer: MediaPlayer? = null
  private var preloadedNextSource: String? = null
  private var isPreloadedNextReady = false
  private var isPlayerPrepared = false
  private val playbackGenerationGate = ColdStartPlayFromAyahSequencer.GenerationGate()
  private var playbackJob: Job? = null
  private var timingsFetchJob: Job? = null
  private var seekTimeoutJob: Job? = null
  private var tickerJob: Job? = null
  private var sleepTimerJob: Job? = null
  private var queueState = QuranQueueState()
  @Volatile private var queueInitializedFromPrefs = false
  private var readSkipSignal: CompletableDeferred<Unit>? = null
  private var lastRetryRequest: RetryablePlayRequest? = null
  private var lastPositionSavedAtMs: Long = 0L
  private var currentVolumeFactor: Float = 1.0f
  private var pausedByTransientFocusLoss: Boolean = false
  private var noisyReceiverRegistered: Boolean = false
  private var focusRequest: AudioFocusRequest? = null
  private var serviceBridge: QuranPlaybackServiceBridge? = null
  private var isFullSurahSession: Boolean = false
  private var currentSessionStopByUser: Boolean = false
  private var currentSessionSleepExpired: Boolean = false
  private var currentSessionPlaylistFinished: Boolean = false
  private var lastNotifiedAyahId: Int? = null
  private var lastNotifiedBasmalah: Boolean = false
  private var lastNotifiedSleepMinute: Int = -1
  @Volatile private var lastPlayPauseToggleElapsedMs: Long = 0L
  @Volatile private var pendingUserIntent: PendingPlaybackIntent = PendingPlaybackIntent.NONE
  @Volatile private var lastSyncRejectionDetailAr: String? = null
  @Volatile private var pendingSeekTargetMs: Long = -1L
  @Volatile private var pendingSeekUntilMs: Long = 0L

  private val audioFocusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
    when (focusChange) {
      AudioManager.AUDIOFOCUS_LOSS -> {
        pausedByTransientFocusLoss = false
        if (_uiState.value.isPlaying) {
          pausePlayback()
        }
      }
      AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
        if (_uiState.value.isPlaying) {
          pausedByTransientFocusLoss = true
          pausePlayback(keepAudioFocus = true)
        }
      }
      AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
        applyVolumeToActivePlayer((currentVolumeFactor * 0.3f).coerceIn(0f, 1f))
      }
      AudioManager.AUDIOFOCUS_GAIN -> {
        applyVolumeToActivePlayer(currentVolumeFactor)
        if (pausedByTransientFocusLoss && isPlayerPrepared && !_uiState.value.isPlaying) {
          pausedByTransientFocusLoss = false
          resumePlayback()
        }
      }
    }
  }

  private val becomingNoisyReceiver = object : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
      if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
        if (_uiState.value.isPlaying) {
          pausePlayback()
        }
      }
    }
  }

  init {
    QuranAudioControllerHolder.activeController = this

    QuranDownloadQueueManager.attach(
      context = application,
      repository = repository,
      resolveSurahName = { id -> resolveSurahNameAr(id) },
      resolveReciter = { key -> _uiState.value.reciters.firstOrNull { it.key == key } },
      onDownloadCompleted = { _ ->
        scope.launch(Dispatchers.IO) {
          val updated = repository.loadDownloadedAudios()
          _downloadedAudios.value = updated
          refreshTimingsReadinessInternal(updated)
        }
      },
    )

    scope.launch {
      QuranDownloadQueueManager.downloadsChangedSignal.collect { ts ->
        if (ts > 0L) {
          val updated = repository.loadDownloadedAudios()
          _downloadedAudios.value = updated
          refreshTimingsReadinessInternal(updated)
        }
      }
    }

    scope.launch {
      kotlinx.coroutines.flow.combine(
        QuranDownloadQueueManager.singleProgressMap,
        QuranDownloadQueueManager.queueState,
      ) { singleMap, queueState ->
        val merged = LinkedHashMap<String, SurahDownloadProgress>()
        for ((_, p) in singleMap) {
          merged[downloadProgressKey(p.reciterKey, p.surahId)] = p
        }
        for ((_, p) in queueState.currentSurahProgressMap) {
          merged[downloadProgressKey(p.reciterKey, p.surahId)] = p
        }
        merged
      }.collect { combined ->
        _downloadProgressMap.value = combined
      }
    }

    scope.launch(Dispatchers.IO) {
      val initialDownloads = repository.loadDownloadedAudios()
      _downloadedAudios.value = initialDownloads
      if (initialDownloads.any { it.reciterKey.isBlank() }) {
        val fallbackKey = _uiState.value.selectedReciterKey
        val fallbackName = _uiState.value.selectedReciter()?.reciterName.orEmpty()
        val migrated = repository.migrateLegacyDownloadsIfNeeded(
          defaultReciterKey = fallbackKey,
          defaultReciterName = fallbackName,
        )
        _downloadedAudios.value = migrated
        refreshTimingsReadinessInternal(migrated)
      } else {
        refreshTimingsReadinessInternal(initialDownloads)
      }
    }

    scope.launch {
      repository.preferencesFlow.collect { prefs ->
        val current = _uiState.value
        val resolvedKey = when {
          prefs.selectedReciterKey.isNotBlank() &&
            (current.reciters.isEmpty() || current.reciters.any { it.key == prefs.selectedReciterKey }) ->
            prefs.selectedReciterKey
          current.selectedReciterKey.isNotBlank() -> current.selectedReciterKey
          else -> pickDefaultReciterKey(current.reciters)
        }
        if (!queueInitializedFromPrefs) {
          queueInitializedFromPrefs = true
          val restoredMode = QuranQueueMode.fromId(prefs.queueModeId)
          val restoredCustom = QuranQueueManager.decodeOrderCsv(prefs.queueCustomOrderCsv)
          val restoredExcluded = QuranQueueManager.decodeIntSetCsv(prefs.queueCustomExcludedCsv)
          val restoredShuffle = if (prefs.queueShuffleOrderCsv.isNotBlank()) {
            QuranQueueManager.decodeRawOrderCsv(prefs.queueShuffleOrderCsv)
          } else {
            QuranQueueManager.DEFAULT_MUSHAF_ORDER
          }
          val restoredPrevMode = QuranQueueMode.fromId(prefs.queuePrevNonShuffleModeId).let {
            if (it == QuranQueueMode.SHUFFLE) QuranQueueMode.MUSHAF_ORDER else it
          }
          queueState = QuranQueueState(
            mode = restoredMode,
            activeOrder = when (restoredMode) {
              QuranQueueMode.MUSHAF_ORDER -> QuranQueueManager.DEFAULT_MUSHAF_ORDER
              QuranQueueMode.SHUFFLE -> restoredShuffle
              QuranQueueMode.CUSTOM -> QuranQueueManager.buildCustomActiveOrder(restoredCustom, restoredExcluded)
            },
            customOrder = restoredCustom,
            excludedSurahs = restoredExcluded,
            currentIndex = prefs.queueCurrentIndex,
            previousNonShuffleMode = restoredPrevMode,
          )
        }
        val nextPreviewId = computeNextPreviewSurahId(
          activeSurahId = current.activeSurahId,
          repeatMode = prefs.repeatMode,
          offlineModeEnabled = prefs.offlineModeEnabled,
          reciterKey = resolvedKey,
        )
        _uiState.value = current.copy(
          selectedReciterKey = resolvedKey,
          selectedQualityTier = prefs.qualityTier,
          playbackMode = prefs.playbackMode,
          playbackSpeed = prefs.playbackSpeed,
          memorizationReadSecondsPref = prefs.memorizationReadSeconds,
          memorizationRepeatsPref = prefs.memorizationRepeats,
          autoAdvanceEnabled = prefs.autoAdvanceEnabled,
          repeatMode = prefs.repeatMode,
          lastListenSnapshot = prefs.lastListenSnapshot ?: current.lastListenSnapshot,
          offlineModeEnabled = prefs.offlineModeEnabled,
          fullDownloadWifiOnly = prefs.fullDownloadWifiOnly,
          queueMode = queueState.mode,
          queueActiveOrder = queueState.effectiveOrder(),
          queueCustomOrder = queueState.customOrder,
          queueExcludedSurahs = queueState.excludedSurahs,
          queueCurrentIndex = queueState.currentIndex,
          nextSurahId = nextPreviewId,
          nextSurahNameAr = nextPreviewId?.let { resolveSurahNameAr(it) }.orEmpty(),
        )
      }
    }

    loadRecitersCatalog(forceRefresh = false)
  }

  fun attachServiceBridge(bridge: QuranPlaybackServiceBridge?) {
    serviceBridge = bridge
    if (bridge != null) {
      _uiState.value = _uiState.value.copy(isServiceActive = true)
      bridge.onPlaybackStateChanged(_uiState.value)
    } else {
      _uiState.value = _uiState.value.copy(isServiceActive = false)
    }
  }

  fun loadRecitersCatalog(forceRefresh: Boolean = false) {
    scope.launch {
      if (_uiState.value.offlineModeEnabled && forceRefresh) {
        _uiState.value = _uiState.value.copy(
          isCatalogLoading = false,
          statusNotice = "وضع عدم الاتصال مفعّل — يتم استخدام القائمة المحفوظة فقط.",
        )
        return@launch
      }
      _uiState.value = _uiState.value.copy(isCatalogLoading = true, catalogError = null)
      val allowRefresh = forceRefresh && !_uiState.value.offlineModeEnabled
      val result: CatalogLoadResult = repository.loadRecitersCatalog(allowRefresh)
      val riwayat = buildDistinctRiwayat(result.reciters)
      val current = _uiState.value
      val currentKey = current.selectedReciterKey
      val validKey = if (currentKey.isNotBlank() && result.reciters.any { it.key == currentKey }) {
        currentKey
      } else {
        pickDefaultReciterKey(result.reciters)
      }
      if (validKey.isNotBlank() && validKey != currentKey) {
        scope.launch(Dispatchers.IO) { repository.saveSelectedReciterKey(validKey) }
      }
      _uiState.value = current.copy(
        isCatalogLoading = false,
        catalogError = result.errorMessage,
        catalogFromCache = result.fromCache,
        catalogLastUpdatedMillis = result.updatedAtMillis,
        reciters = result.reciters,
        availableRiwayat = riwayat,
        selectedReciterKey = validKey,
      )
      maybeStartAutoTimingsBackfill()
    }
  }

  private fun buildDistinctRiwayat(reciters: List<QuranReciterMoshaf>): List<String> {
    if (reciters.isEmpty()) return emptyList()
    val counts = LinkedHashMap<String, Int>()
    for (r in reciters) {
      val cat = QuranAudioJsonParser.extractRiwayahCategory(r.riwayahName)
      counts[cat] = (counts[cat] ?: 0) + 1
    }
    return counts.entries.sortedByDescending { it.value }.map { it.key }
  }

  private fun pickDefaultReciterKey(reciters: List<QuranReciterMoshaf>): String {
    if (reciters.isEmpty()) return ""
    return reciters.firstOrNull { it.key.startsWith("qcom_") && it.reciterName.contains("العفاسي") }?.key
      ?: reciters.firstOrNull { it.popularityRank == 1 }?.key
      ?: reciters.firstOrNull { it.key == "aqc_ar.alafasy" }?.key
      ?: reciters.firstOrNull { it.reciterName.contains("العفاسي") }?.key
      ?: reciters.first().key
  }

  fun selectReciter(reciterKey: String) {
    val target = _uiState.value.reciters.firstOrNull { it.key == reciterKey } ?: return
    val current = _uiState.value
    if (current.selectedReciterKey == reciterKey) return
    val fallbackAlert = evaluateQualityCompatibilityNotice(target, current.selectedQualityTier)
    activeTimingsReciterKey = ""
    _uiState.value = current.copy(
      selectedReciterKey = reciterKey,
      activeAyahTimings = emptyList(),
      statusNotice = fallbackAlert,
      errorMessage = null,
    )
    scope.launch(Dispatchers.IO) {
      repository.saveSelectedReciterKey(reciterKey)
    }
  }

  fun selectQualityTier(tier: AudioQualityTier) {
    val current = _uiState.value
    val reciter = current.selectedReciter()
    val notice = reciter?.let { evaluateQualityCompatibilityNotice(it, tier) }
    _uiState.value = current.copy(
      selectedQualityTier = tier,
      statusNotice = notice,
      errorMessage = null,
    )
    scope.launch(Dispatchers.IO) {
      repository.saveQualityTier(tier)
    }
  }

  private fun evaluateQualityCompatibilityNotice(
    reciter: QuranReciterMoshaf,
    tier: AudioQualityTier,
  ): String? {
    return when (reciter.source) {
      ReciterAudioSource.QURAN_COM -> {
        if (reciter.hasMultiBitrateSupport && reciter.fallbackEditionIdentifier.isNotBlank()) {
          QuranAudioJsonParser.selectEffectiveBitrate(reciter.availableBitratesKbps, tier).second
        } else {
          when (tier) {
            AudioQualityTier.DATA_SAVER ->
              "ملاحظة: «${reciter.reciterName}» يوفّر بثًا رسميًا بجودة عالية قياسية (~١٢٨ kbps)."
            AudioQualityTier.HIGHEST -> null
            AudioQualityTier.HIGH -> null
          }
        }
      }
      ReciterAudioSource.MP3QURAN -> when (tier) {
        AudioQualityTier.DATA_SAVER ->
          "ملاحظة: «${reciter.reciterName}» يوفّر جودة قياسية واحدة فقط من المصدر (~١٢٨ kbps)، ولا يدعم بت ريت موفّر للبيانات."
        AudioQualityTier.HIGHEST ->
          "ملاحظة: أعلى جودة يوفّرها المصدر لهذا القارئ هي الجودة القياسية (~١٢٨ kbps)."
        AudioQualityTier.HIGH -> null
      }
      ReciterAudioSource.ALQURAN_CLOUD -> {
        QuranAudioJsonParser.selectEffectiveBitrate(reciter.availableBitratesKbps, tier).second
      }
    }
  }

  fun selectPlaybackMode(mode: AudioPlaybackMode) {
    val current = _uiState.value
    if (current.playbackMode == mode) return
    if (current.isPlaying || current.memorization.phase != MemorizationPhase.IDLE) {
      stopPlayback(keepNotice = false)
    }
    _uiState.value = _uiState.value.copy(
      playbackMode = mode,
      errorMessage = null,
    )
    scope.launch(Dispatchers.IO) {
      repository.savePlaybackMode(mode)
    }
  }

  fun setPlaybackSpeed(speed: Float) {
    val clamped = speed.coerceIn(0.75f, 2.0f)
    _uiState.value = _uiState.value.copy(playbackSpeed = clamped)
    applySpeedToActivePlayer(clamped)
    nextGaplessPlayer?.let { PerAyahGaplessHelper.applySpeedSafe(it, clamped) }
    scope.launch(Dispatchers.IO) {
      repository.savePlaybackSpeed(clamped)
    }
  }

  fun setAutoAdvanceEnabled(enabled: Boolean) {
    _uiState.value = _uiState.value.copy(autoAdvanceEnabled = enabled)
    scope.launch(Dispatchers.IO) {
      repository.saveAutoAdvanceEnabled(enabled)
    }
  }

  fun setRepeatMode(mode: AudioRepeatMode) {
    val cur = _uiState.value
    val nextId = computeNextPreviewSurahId(
      activeSurahId = cur.activeSurahId,
      repeatMode = mode,
      offlineModeEnabled = cur.offlineModeEnabled,
      reciterKey = cur.selectedReciter()?.key ?: cur.selectedReciterKey,
    )
    _uiState.value = cur.copy(
      repeatMode = mode,
      nextSurahId = nextId,
      nextSurahNameAr = nextId?.let { resolveSurahNameAr(it) }.orEmpty(),
    )
    scope.launch(Dispatchers.IO) {
      repository.saveRepeatMode(mode)
    }
  }

  fun cycleRepeatMode() {
    setRepeatMode(_uiState.value.repeatMode.next())
  }

  fun setQueueMode(mode: QuranQueueMode) {
    val activeSurahId = _uiState.value.activeSurahId
    if (mode == queueState.mode) return
    val updated = when (mode) {
      QuranQueueMode.MUSHAF_ORDER -> {
        val order = QuranQueueManager.DEFAULT_MUSHAF_ORDER
        val idx = activeSurahId?.let { order.indexOf(it).takeIf { i -> i >= 0 } } ?: 0
        queueState.copy(
          mode = mode,
          activeOrder = order,
          currentIndex = idx,
          previousNonShuffleMode = QuranQueueMode.MUSHAF_ORDER,
        )
      }
      QuranQueueMode.SHUFFLE -> {
        val prevNonShuffle = if (queueState.mode == QuranQueueMode.SHUFFLE) {
          queueState.previousNonShuffleMode
        } else {
          queueState.mode
        }
        val pool = if (prevNonShuffle == QuranQueueMode.CUSTOM) {
          QuranQueueManager.buildCustomActiveOrder(queueState.customOrder, queueState.excludedSurahs)
        } else {
          QuranQueueManager.DEFAULT_MUSHAF_ORDER
        }
        val fresh = QuranQueueManager.fisherYatesShuffle(
          pool = pool,
          previousOrder = emptyList(),
          anchorFirstSurahId = activeSurahId,
        )
        queueState.copy(
          mode = mode,
          activeOrder = fresh,
          currentIndex = 0,
          previousNonShuffleMode = prevNonShuffle,
        )
      }
      QuranQueueMode.CUSTOM -> {
        val order = QuranQueueManager.buildCustomActiveOrder(queueState.customOrder, queueState.excludedSurahs)
        val idx = activeSurahId?.let { order.indexOf(it).takeIf { i -> i >= 0 } } ?: 0
        queueState.copy(
          mode = mode,
          activeOrder = order,
          currentIndex = idx,
          previousNonShuffleMode = QuranQueueMode.CUSTOM,
        )
      }
    }
    commitQueueState(updated)
  }

  fun toggleShuffleMode() {
    if (queueState.mode == QuranQueueMode.SHUFFLE) {
      commitQueueState(
        QuranQueueManager.restorePreviousNonShuffleOrder(queueState, _uiState.value.activeSurahId),
      )
    } else {
      setQueueMode(QuranQueueMode.SHUFFLE)
    }
  }

  fun reshuffleQueue() {
    val activeSurahId = _uiState.value.activeSurahId
    val pool = if (queueState.previousNonShuffleMode == QuranQueueMode.CUSTOM) {
      QuranQueueManager.buildCustomActiveOrder(queueState.customOrder, queueState.excludedSurahs)
    } else {
      QuranQueueManager.DEFAULT_MUSHAF_ORDER
    }
    val fresh = QuranQueueManager.fisherYatesShuffle(
      pool = pool,
      previousOrder = queueState.activeOrder,
      anchorFirstSurahId = activeSurahId,
    )
    commitQueueState(
      queueState.copy(
        mode = QuranQueueMode.SHUFFLE,
        activeOrder = fresh,
        currentIndex = 0,
      ),
    )
  }

  /**
   * Reorders an item directly in the currently active queue:
   * - In SHUFFLE mode: updates the shuffled active order directly.
   * - In CUSTOM mode: updates custom order and keeps excluded surahs intact.
   * - In MUSHAF_ORDER mode: forks into CUSTOM order with the new placement.
   */
  fun moveActiveQueueItem(fromIndex: Int, toIndex: Int) {
    val activeId = _uiState.value.activeSurahId
    when (queueState.mode) {
      QuranQueueMode.SHUFFLE -> {
        val current = queueState.activeOrder.ifEmpty { QuranQueueManager.DEFAULT_MUSHAF_ORDER }
        val updated = QuranQueueManager.moveItemInOrder(current, fromIndex, toIndex)
        if (updated == current) return
        val idx = activeId?.let { updated.indexOf(it).takeIf { i -> i >= 0 } } ?: queueState.currentIndex.coerceIn(0, updated.lastIndex)
        commitQueueState(queueState.copy(activeOrder = updated, currentIndex = idx))
      }
      QuranQueueMode.MUSHAF_ORDER -> {
        val updated = QuranQueueManager.moveItemInOrder(QuranQueueManager.DEFAULT_MUSHAF_ORDER, fromIndex, toIndex)
        if (updated == QuranQueueManager.DEFAULT_MUSHAF_ORDER) return
        val idx = activeId?.let { updated.indexOf(it).takeIf { i -> i >= 0 } } ?: queueState.currentIndex
        commitQueueState(
          queueState.copy(
            mode = QuranQueueMode.CUSTOM,
            customOrder = updated,
            excludedSurahs = emptySet(),
            activeOrder = updated,
            previousNonShuffleMode = QuranQueueMode.CUSTOM,
            currentIndex = idx,
          ),
        )
      }
      QuranQueueMode.CUSTOM -> {
        val active = QuranQueueManager.buildCustomActiveOrder(queueState.customOrder, queueState.excludedSurahs)
        if (fromIndex !in active.indices || toIndex !in active.indices || fromIndex == toIndex) return
        val movedSurahId = active[fromIndex]
        val targetSurahId = active[toIndex]
        val fullFrom = queueState.customOrder.indexOf(movedSurahId)
        val fullTo = queueState.customOrder.indexOf(targetSurahId)
        if (fullFrom >= 0 && fullTo >= 0) {
          moveCustomQueueItem(fullFrom, fullTo)
        }
      }
    }
  }

  fun moveActiveQueueItemToFirst(fromIndex: Int) {
    if (fromIndex <= 0) return
    moveActiveQueueItem(fromIndex, 0)
  }

  fun moveActiveQueueItemToLast(fromIndex: Int) {
    val activeSize = queueState.effectiveOrder().size
    if (activeSize <= 1 || fromIndex >= activeSize - 1) return
    moveActiveQueueItem(fromIndex, activeSize - 1)
  }

  fun removeSurahFromActiveQueue(surahId: Int) {
    val updated = QuranQueueManager.removeFromActiveOrder(queueState, surahId)
    if (updated == queueState) return
    val activeId = _uiState.value.activeSurahId
    val effective = updated.effectiveOrder()
    val idx = activeId?.let { effective.indexOf(it).takeIf { i -> i >= 0 } } ?: updated.currentIndex
    commitQueueState(updated.copy(currentIndex = idx))
  }

  fun resetQueueToOriginal() {
    val order = QuranQueueManager.DEFAULT_MUSHAF_ORDER
    val activeId = _uiState.value.activeSurahId
    val idx = activeId?.let { order.indexOf(it).takeIf { i -> i >= 0 } } ?: 0
    commitQueueState(
      queueState.copy(
        mode = QuranQueueMode.MUSHAF_ORDER,
        activeOrder = order,
        customOrder = order,
        excludedSurahs = emptySet(),
        previousNonShuffleMode = QuranQueueMode.MUSHAF_ORDER,
        currentIndex = idx,
      ),
    )
  }

  fun moveCustomQueueItem(fromIndex: Int, toIndex: Int) {
    val newCustom = QuranQueueManager.moveCustomItem(queueState.customOrder, fromIndex, toIndex)
    val effective = QuranQueueManager.buildCustomActiveOrder(newCustom, queueState.excludedSurahs)
    val activeId = _uiState.value.activeSurahId
    val idx = activeId?.let { effective.indexOf(it).takeIf { i -> i >= 0 } } ?: queueState.currentIndex.coerceIn(0, (effective.size - 1).coerceAtLeast(0))
    commitQueueState(
      queueState.copy(
        customOrder = newCustom,
        activeOrder = if (queueState.mode == QuranQueueMode.CUSTOM) effective else queueState.activeOrder,
        currentIndex = idx,
      ),
    )
  }

  fun toggleCustomSurahExcluded(surahId: Int) {
    val newExcluded = QuranQueueManager.toggleExcluded(queueState.customOrder, queueState.excludedSurahs, surahId)
    if (newExcluded == queueState.excludedSurahs) return
    val effective = QuranQueueManager.buildCustomActiveOrder(queueState.customOrder, newExcluded)
    val activeId = _uiState.value.activeSurahId
    val idx = activeId?.let { effective.indexOf(it).takeIf { i -> i >= 0 } } ?: 0
    commitQueueState(
      queueState.copy(
        excludedSurahs = newExcluded,
        activeOrder = if (queueState.mode == QuranQueueMode.CUSTOM) effective else queueState.activeOrder,
        currentIndex = idx,
      ),
    )
  }

  fun resetCustomQueueToMushaf() {
    val order = QuranQueueManager.DEFAULT_MUSHAF_ORDER
    val activeId = _uiState.value.activeSurahId
    val idx = activeId?.let { order.indexOf(it).takeIf { i -> i >= 0 } } ?: 0
    commitQueueState(
      queueState.copy(
        customOrder = order,
        excludedSurahs = emptySet(),
        activeOrder = if (queueState.mode == QuranQueueMode.CUSTOM) order else queueState.activeOrder,
        currentIndex = idx,
      ),
    )
  }

  fun reverseCustomQueueOrder() {
    val reversed = QuranQueueManager.reverseCustomOrder(queueState.customOrder)
    val effective = QuranQueueManager.buildCustomActiveOrder(reversed, queueState.excludedSurahs)
    val activeId = _uiState.value.activeSurahId
    val idx = activeId?.let { effective.indexOf(it).takeIf { i -> i >= 0 } } ?: 0
    commitQueueState(
      queueState.copy(
        customOrder = reversed,
        activeOrder = if (queueState.mode == QuranQueueMode.CUSTOM) effective else queueState.activeOrder,
        currentIndex = idx,
      ),
    )
  }

  private fun commitQueueState(newQueue: QuranQueueState) {
    queueState = newQueue
    val cur = _uiState.value
    val nextId = computeNextPreviewSurahId(
      activeSurahId = cur.activeSurahId,
      repeatMode = cur.repeatMode,
      offlineModeEnabled = cur.offlineModeEnabled,
      reciterKey = cur.selectedReciter()?.key ?: cur.selectedReciterKey,
    )
    _uiState.value = cur.copy(
      queueMode = newQueue.mode,
      queueActiveOrder = newQueue.effectiveOrder(),
      queueCustomOrder = newQueue.customOrder,
      queueExcludedSurahs = newQueue.excludedSurahs,
      queueCurrentIndex = newQueue.currentIndex,
      nextSurahId = nextId,
      nextSurahNameAr = nextId?.let { resolveSurahNameAr(it) }.orEmpty(),
    )
    persistQueueStateAsync(newQueue)
  }

  private fun persistQueueStateAsync(snapshot: QuranQueueState) {
    val shuffleCsv = if (snapshot.mode == QuranQueueMode.SHUFFLE) {
      QuranQueueManager.encodeIntListCsv(snapshot.activeOrder)
    } else {
      ""
    }
    val customCsv = QuranQueueManager.encodeIntListCsv(snapshot.customOrder)
    val excludedCsv = QuranQueueManager.encodeIntListCsv(snapshot.excludedSurahs.toList().sorted())
    val prevModeId = if (snapshot.previousNonShuffleMode == QuranQueueMode.SHUFFLE) {
      QuranQueueMode.MUSHAF_ORDER.id
    } else {
      snapshot.previousNonShuffleMode.id
    }
    scope.launch(Dispatchers.IO) {
      repository.saveQueueState(
        modeId = snapshot.mode.id,
        shuffleOrderCsv = shuffleCsv,
        customOrderCsv = customCsv,
        customExcludedCsv = excludedCsv,
        currentIndex = snapshot.currentIndex,
        previousNonShuffleModeId = prevModeId,
      )
    }
  }

  private fun computeNextPreviewSurahId(
    activeSurahId: Int?,
    repeatMode: AudioRepeatMode,
    offlineModeEnabled: Boolean,
    reciterKey: String,
  ): Int? {
    val allowedOffline = if (offlineModeEnabled) {
      QuranDownloadLogic.downloadedSurahIdsForReciter(_downloadedAudios.value, reciterKey)
    } else {
      null
    }
    return QuranQueueManager.peekNextSurahId(
      state = queueState,
      currentSurahId = activeSurahId,
      repeatAll = repeatMode == AudioRepeatMode.REPEAT_ALL,
      allowedOfflineSurahs = allowedOffline,
    )
  }

  fun clearErrorAndNotice() {
    _uiState.value = _uiState.value.copy(errorMessage = null, statusNotice = null)
  }

  fun retryLastPlayback() {
    when (val req = lastRetryRequest) {
      is RetryablePlayRequest.FullSurah -> {
        playSurahFromPosition(req.surahId, req.surahNameAr, req.startPositionMs)
      }
      is RetryablePlayRequest.FromAyah -> {
        playFromAyah(
          surahId = req.surahId,
          surahNameAr = req.surahNameAr,
          startAyah = req.startAyah,
          endAyah = req.endAyah,
          singleAyahOnly = req.singleAyahOnly,
          repeatCount = req.repeatCount,
        )
      }
      null -> Unit
    }
  }

  fun playOrToggleNormalSurah(surahId: Int, surahNameAr: String) {
    val state = _uiState.value
    val reciter = state.selectedReciter()
    if (reciter == null) {
      val offlineForSelected = QuranDownloadLogic.findOfflineDownloadForReciterAndSurah(
        downloads = _downloadedAudios.value,
        reciterKey = state.selectedReciterKey,
        surahId = surahId,
      )
      if (offlineForSelected != null) {
        playDownloadedItem(offlineForSelected)
      } else {
        loadRecitersCatalog(forceRefresh = true)
        lastRetryRequest = RetryablePlayRequest.FullSurah(surahId, surahNameAr, 0L)
        _uiState.value = state.copy(
          errorMessage = if (state.offlineModeEnabled) {
            OFFLINE_NOT_DOWNLOADED_MSG
          } else {
            "يرجى انتظار تحميل قائمة القراء أو التحقق من الاتصال بالإنترنت."
          },
          canRetryLastPlayback = !state.offlineModeEnabled,
        )
      }
      return
    }

    val sameSurahAndActive =
      isFullSurahSession &&
        state.activeSurahId == surahId &&
        state.memorization.phase == MemorizationPhase.IDLE &&
        state.activeReciterName == reciter.reciterName &&
        !state.isSingleAyahMode &&
        state.activeAyahRangeEnd == null &&
        ((mediaPlayer != null && isPlayerPrepared) || state.isBuffering || state.currentPositionMs > 0L)

    if (sameSurahAndActive) {
      togglePlayPause(fallbackSurahId = surahId, fallbackSurahNameAr = surahNameAr)
      return
    }

    playSurahFromPosition(surahId, surahNameAr, startPositionMs = 0L)
  }

  fun playSurahFromPosition(surahId: Int, surahNameAr: String, startPositionMs: Long = 0L) {
    val state = _uiState.value
    val reciter = state.selectedReciter()
    if (reciter == null) {
      val offlineForSelected = QuranDownloadLogic.findOfflineDownloadForReciterAndSurah(
        downloads = _downloadedAudios.value,
        reciterKey = state.selectedReciterKey,
        surahId = surahId,
      )
      if (offlineForSelected != null) {
        playDownloadedItem(offlineForSelected, startPositionMs = startPositionMs)
      } else {
        loadRecitersCatalog(forceRefresh = true)
        lastRetryRequest = RetryablePlayRequest.FullSurah(surahId, surahNameAr, startPositionMs)
        _uiState.value = state.copy(
          errorMessage = if (state.offlineModeEnabled) {
            OFFLINE_NOT_DOWNLOADED_MSG
          } else {
            "يرجى انتظار تحميل قائمة القراء أو التحقق من الاتصال بالإنترنت."
          },
          canRetryLastPlayback = !state.offlineModeEnabled,
        )
      }
      return
    }

    if (!reciter.supportsSurah(surahId)) {
      _uiState.value = state.copy(
        errorMessage = "سورة $surahNameAr غير متوفرة لدى القارئ «${reciter.reciterName} (${reciter.riwayahName})». اختر قارئًا آخر.",
        canRetryLastPlayback = false,
      )
      return
    }

    // Sync queue cursor to the selected surah (in SHUFFLE, keeps remaining order without repeats)
    val aligned = QuranQueueManager.selectSurahInQueue(queueState, surahId)
    if (aligned != queueState) {
      commitQueueState(aligned)
    } else {
      val nextId = computeNextPreviewSurahId(
        activeSurahId = surahId,
        repeatMode = state.repeatMode,
        offlineModeEnabled = state.offlineModeEnabled,
        reciterKey = reciter.key,
      )
      _uiState.value = _uiState.value.copy(
        nextSurahId = nextId,
        nextSurahNameAr = nextId?.let { resolveSurahNameAr(it) }.orEmpty(),
      )
    }

    lastRetryRequest = RetryablePlayRequest.FullSurah(surahId, surahNameAr, startPositionMs)
    startNormalSurahPlayback(
      reciter = reciter,
      surahId = surahId,
      surahNameAr = surahNameAr,
      startPositionMs = startPositionMs,
    )
  }

  fun resumeFromLastListen() {
    val snapshot = _uiState.value.lastListenSnapshot ?: return
    if (!QuranAudioLogic.isValidLastListenSnapshot(snapshot)) return
    if (snapshot.reciterKey.isNotBlank() && _uiState.value.reciters.any { it.key == snapshot.reciterKey }) {
      selectReciter(snapshot.reciterKey)
    }
    playSurahFromPosition(
      surahId = snapshot.surahId,
      surahNameAr = snapshot.surahNameAr,
      startPositionMs = snapshot.positionMs,
    )
  }

  fun playNextSurah(manual: Boolean = true) {
    val state = _uiState.value
    val currentId = state.activeSurahId ?: return
    val allowedOffline = if (state.offlineModeEnabled) {
      QuranDownloadLogic.downloadedSurahIdsForReciter(
        _downloadedAudios.value,
        state.selectedReciter()?.key ?: state.selectedReciterKey,
      )
    } else {
      null
    }
    val advance = QuranQueueManager.resolveNext(
      state = queueState,
      currentSurahId = currentId,
      manual = manual,
      autoAdvanceEnabled = state.autoAdvanceEnabled,
      repeatAll = state.repeatMode == AudioRepeatMode.REPEAT_ALL,
      repeatSingleSurah = state.repeatMode == AudioRepeatMode.REPEAT_SURAH,
      sleepTimerUntilSurahEnd = state.sleepTimerUntilSurahEnd,
      allowedOfflineSurahs = allowedOffline,
    )
    val nextId = advance.nextSurahId
    if (nextId == null) {
      currentSessionPlaylistFinished = true
      stopPlayback(keepNotice = true, preserveSleepTimer = false)
      if (state.offlineModeEnabled) {
        _uiState.value = _uiState.value.copy(
          statusNotice = "لا توجد سور محمّلة أخرى تالية — توقف التشغيل في وضع عدم الاتصال.",
        )
      }
      return
    }
    val updatedQueue = if (advance.updatedShuffleOrder != null) {
      queueState.copy(activeOrder = advance.updatedShuffleOrder, currentIndex = advance.newIndex)
    } else {
      queueState.copy(currentIndex = advance.newIndex)
    }
    commitQueueState(updatedQueue)
    val nextName = resolveSurahNameAr(nextId)
    playSurahFromPosition(nextId, nextName, startPositionMs = 0L)
  }

  fun playPreviousSurah() {
    val state = _uiState.value
    val currentId = state.activeSurahId ?: return
    val allowedOffline = if (state.offlineModeEnabled) {
      QuranDownloadLogic.downloadedSurahIdsForReciter(
        _downloadedAudios.value,
        state.selectedReciter()?.key ?: state.selectedReciterKey,
      )
    } else {
      null
    }
    val prevId = QuranQueueManager.resolvePrevious(
      state = queueState,
      currentSurahId = currentId,
      repeatAll = state.repeatMode == AudioRepeatMode.REPEAT_ALL,
      allowedOfflineSurahs = allowedOffline,
    ) ?: run {
      seekTo(0L)
      return
    }
    val prevName = resolveSurahNameAr(prevId)
    playSurahFromPosition(prevId, prevName, startPositionMs = 0L)
  }

  private fun resolveSurahNameAr(surahId: Int): String =
    surahSummariesProvider().firstOrNull { it.id == surahId }?.nameAr
      ?: "سورة ${toArabicIndicDigits(surahId)}"

  fun playDownloadedItem(item: DownloadedSurahAudio, startPositionMs: Long = 0L) {
    val localPath = repository.resolveOfflineFilePath(item)
    if (localPath == null) {
      _uiState.value = _uiState.value.copy(
        errorMessage = "ملف التلاوة المحفوظ لم يعد موجودًا على الجهاز.",
      )
      scope.launch(Dispatchers.IO) {
        _downloadedAudios.value = repository.loadDownloadedAudios()
      }
      return
    }

    stopPlayback(keepNotice = false, preserveSleepTimer = true, fromInternalTransition = true)
    isFullSurahSession = true
    currentSessionStopByUser = false
    currentSessionSleepExpired = false
    currentSessionPlaylistFinished = false
    playbackJob = scope.launch {
      val resolvedReciter = ListenSyncStateLogic.resolveReciterForDownloadedPlayback(
        reciters = _uiState.value.reciters,
        item = item,
        selectedReciterKey = _uiState.value.selectedReciterKey,
      )
      if (resolvedReciter != null) {
        repository.saveSelectedReciterKey(resolvedReciter.key)
      }
      _uiState.value = _uiState.value.copy(
        selectedReciterKey = resolvedReciter?.key ?: _uiState.value.selectedReciterKey,
        playbackMode = AudioPlaybackMode.NORMAL,
        activeSurahId = item.surahId,
        activeSurahNameAr = item.surahNameAr,
        activeReciterName = item.reciterName,
        activeRiwayahName = item.riwayahName,
        activeQualityLabel = "أوفلاين • ${item.displayQualityAr()}",
        isBuffering = true,
        isPlayingOffline = true,
        activeAyahId = null,
        activeAyahTimings = emptyList(),
        activeAyahRangeStart = null,
        activeAyahRangeEnd = null,
        isSingleAyahMode = false,
        canRetryLastPlayback = false,
        statusNotice = null,
        errorMessage = null,
        syncUnavailableReason = null,
      )
      if (resolvedReciter != null) {
        launchTimingsPrefetch(resolvedReciter, item.surahId)
      }
      prepareAndPlaySingleSource(
        source = localPath,
        isLocal = true,
        speed = _uiState.value.playbackSpeed,
        startPositionMs = startPositionMs,
      )
    }
  }

  private fun startNormalSurahPlayback(
    reciter: QuranReciterMoshaf,
    surahId: Int,
    surahNameAr: String,
    startPositionMs: Long = 0L,
  ) {
    stopPlayback(keepNotice = false, preserveSleepTimer = true, fromInternalTransition = true)
    isFullSurahSession = true
    currentSessionStopByUser = false
    currentSessionSleepExpired = false
    currentSessionPlaylistFinished = false
    playbackJob = scope.launch {
      _uiState.value = _uiState.value.copy(
        activeSurahId = surahId,
        activeSurahNameAr = surahNameAr,
        activeReciterName = reciter.reciterName,
        activeRiwayahName = reciter.riwayahName,
        activeQualityLabel = _uiState.value.selectedQualityTier.shortLabelAr,
        isBuffering = true,
        isPlaying = false,
        isPlayingOffline = false,
        currentPositionMs = startPositionMs.coerceAtLeast(0L),
        durationMs = 0L,
        activeAyahId = null,
        activeAyahTimings = emptyList(),
        activeAyahRangeStart = null,
        activeAyahRangeEnd = null,
        isSingleAyahMode = false,
        activeAyahRepeatTotal = 1,
        activeAyahRepeatIndex = 1,
        canRetryLastPlayback = false,
        errorMessage = null,
        statusNotice = null,
        syncUnavailableReason = null,
        isPerAyahLocalPlayback = false,
      )

      // Option C (by-construction zero-drift): ALWAYS prefer complete local per-ayah files first!
      val perAyahManifest = repository.getPerAyahManifest(reciter.key, surahId)
      if (perAyahManifest != null) {
        val resolvedPos = PerAyahAudioStore.resolveAyahFromGlobalPositionMs(
          surahId = surahId,
          globalPositionMs = startPositionMs,
          ayahDurationsMs = perAyahManifest.ayahDurationsMs,
        )
        startPerAyahGaplessPlayback(
          reciter = reciter,
          manifest = perAyahManifest,
          surahNameAr = surahNameAr,
          startAyah = resolvedPos?.ayahId ?: 1,
          endAyah = perAyahManifest.expectedVerseCount,
          initialOffsetWithinAyahMs = resolvedPos?.offsetWithinAyahMs ?: 0L,
          repeatTotal = 1,
          isSingleAyah = false,
        )
        return@launch
      }

      val isOfflineMode = _uiState.value.offlineModeEnabled
      val resolved = repository.resolveTrackForPlayback(
        reciter = reciter,
        surahId = surahId,
        requestedTier = _uiState.value.selectedQualityTier,
        offlineModeEnabled = isOfflineMode,
      )

      if (resolved == null) {
        val msg = if (isOfflineMode) {
          OFFLINE_NOT_DOWNLOADED_MSG
        } else if (!repository.isNetworkAvailable()) {
          "لا يوجد اتصال بالإنترنت، وهذه السورة غير منزّلة أوفلاين لهذا القارئ."
        } else {
          "تعذر الوصول إلى ملف التلاوة لهذه السورة عند القارئ المختار. جرّب قارئًا آخر."
        }
        _uiState.value = _uiState.value.copy(
          isBuffering = false,
          isPlaying = false,
          errorMessage = msg,
          canRetryLastPlayback = !isOfflineMode,
        )
        notifyServiceState()
        return@launch
      }

      _uiState.value = _uiState.value.copy(
        activeQualityLabel = resolved.qualityLabelAr,
        isPlayingOffline = resolved.isLocalFile,
        statusNotice = resolved.qualityFallbackAlert,
      )
      launchTimingsPrefetch(reciter, surahId)
      prepareAndPlaySingleSource(
        source = resolved.streamOrLocalPath,
        isLocal = resolved.isLocalFile,
        speed = _uiState.value.playbackSpeed,
        startPositionMs = startPositionMs,
      )
    }
  }

  private fun launchTimingsPrefetch(reciter: QuranReciterMoshaf, surahId: Int) {
    val requestToken = playbackGenerationGate.current()
    timingsFetchJob?.cancel()
    timingsFetchJob = scope.launch {
      // Strictly read local persistent store first (zero network call when already stored).
      var timings = when (val local = repository.loadLocalTimingsForReciter(reciter, surahId)) {
        is TimingLoadResult.Ready -> local.data.entries
        else -> emptyList()
      }
      val onlineForFetch = !_uiState.value.offlineModeEnabled && repository.isNetworkAvailable()
      if (timings.isEmpty() && onlineForFetch) {
        // Same 3-second fetch timeout as playFromAyah so Listen & Mushaf behave consistently.
        val fetched = kotlinx.coroutines.withTimeoutOrNull(3_000L) {
          repository.fetchAndStoreTimingsForReciter(reciter, surahId, readTimeoutMs = 3_000)
        }
        if (fetched is com.example.data.TimingFetchResult.Success) {
          timings = fetched.stored.entries
          refreshTimingsReadiness()
        }
      }
      if (!playbackGenerationGate.isCurrent(requestToken)) return@launch

      if (timings.isNotEmpty()) {
        // Heavy I/O runs BEFORE _uiState.update; never capture/write back a stale snapshot.
        val localFile = repository.getLocalFullSurahFile(reciter.key, surahId)
        val tailCheck = if (localFile != null) {
          repository.validateTimingTailForPlayback(localFile, timings)
        } else {
          null
        }
        if (!playbackGenerationGate.isCurrent(requestToken)) return@launch

        if (tailCheck != null && !tailCheck.accepted) {
          activeTimingsReciterKey = ""
          lastSyncRejectionDetailAr = tailCheck.rejectionReasonAr
          _uiState.update { cur ->
            ListenSyncStateLogic.mergePrefetchedSyncIntoUiState(
              current = cur,
              isGenerationCurrent = playbackGenerationGate.isCurrent(requestToken),
              expectedSurahId = surahId,
              expectedReciterKey = reciter.key,
              currentReciterKey = cur.selectedReciter()?.key ?: cur.selectedReciterKey,
              timings = emptyList(),
              unavailableReason = SyncDiagnosticsLogic.UNAVAILABLE_SYNC_MESSAGE_AR,
            )
          }
          notifyServiceState()
          return@launch
        }

        lastSyncRejectionDetailAr = null
        var didCommitSync = false
        var committedAyahId: Int? = null
        var committedBasmalah = false
        _uiState.update { cur ->
          val curReciterKey = cur.selectedReciter()?.key ?: cur.selectedReciterKey
          val next = ListenSyncStateLogic.mergePrefetchedSyncIntoUiState(
            current = cur,
            isGenerationCurrent = playbackGenerationGate.isCurrent(requestToken),
            expectedSurahId = surahId,
            expectedReciterKey = reciter.key,
            currentReciterKey = curReciterKey,
            timings = timings,
            unavailableReason = null,
          )
          if (next !== cur) {
            didCommitSync = true
            committedAyahId = next.activeAyahId
            committedBasmalah = next.isRecitingBasmalah
          }
          next
        }
        if (didCommitSync) {
          activeTimingsReciterKey = reciter.key
          lastNotifiedAyahId = committedAyahId
          lastNotifiedBasmalah = committedBasmalah
          notifyServiceState()
        }
      } else {
        val currentState = _uiState.value
        val curReciterKey = currentState.selectedReciter()?.key ?: currentState.selectedReciterKey
        if (currentState.activeSurahId != surahId || curReciterKey != reciter.key || currentState.isPerAyahLocalPlayback) {
          return@launch
        }
        val missingAction = ListenSyncStateLogic.resolveListenMissingTimingsAction(
          isOfflineMode = currentState.offlineModeEnabled,
          isNetworkAvailable = repository.isNetworkAvailable(),
          isPlayingLocalFile = currentState.isPlayingOffline,
          supportsPerAyah = repository.supportsPerAyahDownload(reciter),
        )
        when (missingAction) {
          ListenMissingTimingsAction.FALLBACK_PER_AYAH_ONLINE -> {
            val totalVerses = surahSummariesProvider()
              .firstOrNull { it.id == surahId }?.totalVerses?.coerceAtLeast(1) ?: 286
            val fallbackStartAyah = (currentState.activeAyahId ?: 1).coerceIn(1, totalVerses)
            // Launch on parent scope so stopPlayback() cancelling timingsFetchJob doesn't abort the handoff.
            scope.launch {
              if (!playbackGenerationGate.isCurrent(requestToken)) return@launch
              val latest = _uiState.value
              val latestReciterKey = latest.selectedReciter()?.key ?: latest.selectedReciterKey
              if (latest.activeSurahId != surahId || latestReciterKey != reciter.key || latest.isPerAyahLocalPlayback || latest.isPlayingOffline) {
                return@launch
              }
              stopPlayback(keepNotice = false, preserveSleepTimer = true, fromInternalTransition = true)
              isFullSurahSession = false
              currentSessionStopByUser = false
              currentSessionSleepExpired = false
              currentSessionPlaylistFinished = false
              playbackJob = scope.launch {
                _uiState.update { st ->
                  st.copy(
                    activeSurahId = surahId,
                    activeReciterName = reciter.reciterName,
                    activeRiwayahName = reciter.riwayahName,
                    activeAyahId = fallbackStartAyah,
                    activeAyahTimings = emptyList(),
                    isBuffering = true,
                    syncUnavailableReason = null,
                  )
                }
                notifyServiceState()
                val played = runPerAyahStreamingLoop(
                  reciter = reciter,
                  surahId = surahId,
                  startAyah = fallbackStartAyah,
                  endAyah = totalVerses,
                  repeatTotal = 1,
                  isSingleAyah = false,
                )
                if (!played && isActive) {
                  _uiState.update { st ->
                    st.copy(
                      isBuffering = false,
                      isPlaying = false,
                      syncUnavailableReason = SyncDiagnosticsLogic.UNAVAILABLE_SYNC_MESSAGE_AR,
                    )
                  }
                  notifyServiceState()
                }
              }
            }
          }
          ListenMissingTimingsAction.SHOW_OFFLINE_MESSAGE -> {
            _uiState.update { cur ->
              ListenSyncStateLogic.mergePrefetchedSyncIntoUiState(
                current = cur,
                isGenerationCurrent = playbackGenerationGate.isCurrent(requestToken),
                expectedSurahId = surahId,
                expectedReciterKey = reciter.key,
                currentReciterKey = cur.selectedReciter()?.key ?: cur.selectedReciterKey,
                timings = emptyList(),
                unavailableReason = ListenSyncStateLogic.OFFLINE_SYNC_UNAVAILABLE_MESSAGE_AR,
              )
            }
            notifyServiceState()
          }
          ListenMissingTimingsAction.SHOW_UNAVAILABLE_MESSAGE -> {
            maybeStartAutoTimingsBackfill()
            _uiState.update { cur ->
              ListenSyncStateLogic.mergePrefetchedSyncIntoUiState(
                current = cur,
                isGenerationCurrent = playbackGenerationGate.isCurrent(requestToken),
                expectedSurahId = surahId,
                expectedReciterKey = reciter.key,
                currentReciterKey = cur.selectedReciter()?.key ?: cur.selectedReciterKey,
                timings = emptyList(),
                unavailableReason = SyncDiagnosticsLogic.UNAVAILABLE_SYNC_MESSAGE_AR,
              )
            }
            notifyServiceState()
          }
        }
      }
    }
  }

  /**
   * Phase أ & Phase هـ: Play from a specific ayah, play a single ayah with repeat count,
   * or repeat an ayah range (`startAyah..endAyah`). Uses official source timestamps when available
   * (supporting offline downloaded full-Surah MP3s too!) or per-ayah MP3 streams with next-ayah preloading.
   * Never estimates timestamps.
   */
  fun playFromAyah(
    surahId: Int,
    surahNameAr: String,
    startAyah: Int,
    endAyah: Int? = null,
    singleAyahOnly: Boolean = false,
    repeatCount: Int = 1, // 0 = infinite ("مفتوح")
  ) {
    val state = _uiState.value
    val reciter = state.selectedReciter()
    if (reciter == null) {
      loadRecitersCatalog(forceRefresh = true)
      lastRetryRequest = RetryablePlayRequest.FromAyah(surahId, surahNameAr, startAyah, endAyah, singleAyahOnly, repeatCount)
      _uiState.value = state.copy(
        errorMessage = "يرجى انتظار تحميل قائمة القراء أولاً أو التحقق من الاتصال.",
        canRetryLastPlayback = true,
      )
      return
    }

    val totalVerses = surahSummariesProvider().firstOrNull { it.id == surahId }?.totalVerses?.coerceAtLeast(1) ?: 286
    val safeStart = startAyah.coerceIn(1, totalVerses)
    val safeEnd = when {
      singleAyahOnly -> safeStart
      endAyah != null -> endAyah.coerceIn(safeStart, totalVerses)
      else -> null
    }
    val normalizedRepeat = if (repeatCount <= 0) QuranAudioLogic.REPEAT_INFINITE else repeatCount.coerceIn(1, 50)

    lastRetryRequest = RetryablePlayRequest.FromAyah(
      surahId = surahId,
      surahNameAr = surahNameAr,
      startAyah = safeStart,
      endAyah = safeEnd,
      singleAyahOnly = singleAyahOnly,
      repeatCount = normalizedRepeat,
    )

    // Capture previous surah/reciter timings BEFORE stopping or mutating UI state
    // (prevents reusing the previous surah's timestamps when switching surahs).
    val previousSurahId = state.activeSurahId
    val previousReciterKey = activeTimingsReciterKey
    val previousTimings = state.activeAyahTimings
    val reusableTimings = if (
      ColdStartPlayFromAyahSequencer.canReuseTimings(
        previousSurahId = previousSurahId,
        previousReciterKey = previousReciterKey,
        targetSurahId = surahId,
        targetReciterKey = reciter.key,
      ) && QuranAudioLogic.findStartPositionForAyah(previousTimings, safeStart) != null
    ) {
      previousTimings
    } else {
      emptyList()
    }

    stopPlayback(keepNotice = false, preserveSleepTimer = true, fromInternalTransition = true)
    val requestToken = playbackGenerationGate.current()
    isFullSurahSession = false
    currentSessionStopByUser = false
    currentSessionSleepExpired = false
    currentSessionPlaylistFinished = false

    playbackJob = scope.launch {
      _uiState.value = _uiState.value.copy(
        playbackMode = AudioPlaybackMode.NORMAL,
        activeSurahId = surahId,
        activeSurahNameAr = surahNameAr,
        activeReciterName = reciter.reciterName,
        activeRiwayahName = reciter.riwayahName,
        activeQualityLabel = _uiState.value.selectedQualityTier.shortLabelAr,
        // Keep activeAyahId uncommitted until player is prepared, sought, and started!
        activeAyahId = null,
        activeAyahTimings = reusableTimings,
        loadingSurahId = surahId,
        loadingAyahId = safeStart,
        activeAyahRangeStart = safeStart,
        activeAyahRangeEnd = safeEnd,
        activeAyahRepeatTotal = normalizedRepeat,
        activeAyahRepeatIndex = 1,
        isSingleAyahMode = singleAyahOnly,
        isBuffering = true,
        isPlaying = false,
        canRetryLastPlayback = false,
        errorMessage = null,
        statusNotice = null,
        missingAyahTimingPrompt = null,
        syncUnavailableReason = null,
        isPerAyahLocalPlayback = false,
      )
      notifyServiceState()

      // Option C: ZERO-DRIFT local per-ayah audio — exact ayah starts at 0 ms error offline!
      val perAyahManifest = repository.getPerAyahManifest(reciter.key, surahId)
      if (!playbackGenerationGate.isCurrent(requestToken)) return@launch
      if (perAyahManifest != null) {
        startPerAyahGaplessPlayback(
          reciter = reciter,
          manifest = perAyahManifest,
          surahNameAr = surahNameAr,
          startAyah = safeStart,
          endAyah = safeEnd ?: perAyahManifest.expectedVerseCount,
          initialOffsetWithinAyahMs = 0L,
          repeatTotal = normalizedRepeat,
          isSingleAyah = singleAyahOnly,
          expectedGeneration = requestToken,
        )
        return@launch
      }

      val isOfflineMode = _uiState.value.offlineModeEnabled
      val resolvedTrack = repository.resolveTrackForPlayback(
        reciter = reciter,
        surahId = surahId,
        requestedTier = _uiState.value.selectedQualityTier,
        offlineModeEnabled = isOfflineMode,
      )
      if (!playbackGenerationGate.isCurrent(requestToken)) return@launch

      // 1) Read timings strictly from local persistent store first (zero network call on playback path).
      var timings = reusableTimings.ifEmpty {
        when (val local = repository.loadLocalTimingsForReciter(reciter, surahId)) {
          is TimingLoadResult.Ready -> local.data.entries
          else -> emptyList()
        }
      }
      if (!playbackGenerationGate.isCurrent(requestToken)) return@launch
      var hasTargetStartTiming = QuranAudioLogic.findStartPositionForAyah(timings, safeStart) != null

      // If we have a local audio file or online track with ready local timings, play immediately!
      if (hasTargetStartTiming && resolvedTrack != null) {
        activeTimingsReciterKey = reciter.key
        _uiState.value = _uiState.value.copy(
          activeAyahTimings = timings,
          activeQualityLabel = resolvedTrack.qualityLabelAr,
          isPlayingOffline = resolvedTrack.isLocalFile,
          statusNotice = resolvedTrack.qualityFallbackAlert,
        )
        runTimedFullSurahFromAyah(
          source = resolvedTrack.streamOrLocalPath,
          isLocal = resolvedTrack.isLocalFile,
          timings = timings,
          startAyah = safeStart,
          endAyah = safeEnd,
          singleAyahOnly = singleAyahOnly,
          repeatTotal = normalizedRepeat,
          expectedGeneration = requestToken,
        )
        return@launch
      }

      val online = !isOfflineMode && repository.isNetworkAvailable()
      if (resolvedTrack == null && !online) {
        _uiState.value = _uiState.value.copy(
          isBuffering = false,
          isPlaying = false,
          loadingSurahId = null,
          loadingAyahId = null,
          errorMessage = if (isOfflineMode) {
            OFFLINE_NOT_DOWNLOADED_MSG
          } else {
            "لا يوجد اتصال بالإنترنت، وهذه السورة غير منزّلة أوفلاين لهذا القارئ."
          },
          canRetryLastPlayback = !isOfflineMode,
        )
        notifyServiceState()
        return@launch
      }

      // 2) Missing local timings: if online & offline mode OFF, fetch once with strict 3-second timeout.
      var sourceConfirmedUnavailable = false
      if (!hasTargetStartTiming && online) {
        val fetched = kotlinx.coroutines.withTimeoutOrNull(3_000L) {
          repository.fetchAndStoreTimingsForReciter(reciter, surahId, readTimeoutMs = 3_000)
        }
        if (!playbackGenerationGate.isCurrent(requestToken)) return@launch
        when (fetched) {
          is com.example.data.TimingFetchResult.Success -> {
            timings = fetched.stored.entries
            hasTargetStartTiming = QuranAudioLogic.findStartPositionForAyah(timings, safeStart) != null
            refreshTimingsReadiness()
          }
          is com.example.data.TimingFetchResult.SourceUnavailable -> {
            sourceConfirmedUnavailable = true
          }
          else -> {
            // Timeout or transient network failure -> queue background backfill
            maybeStartAutoTimingsBackfill()
          }
        }
      }

      if (hasTargetStartTiming && resolvedTrack != null) {
        activeTimingsReciterKey = reciter.key
        _uiState.value = _uiState.value.copy(
          activeAyahTimings = timings,
          activeQualityLabel = resolvedTrack.qualityLabelAr,
          isPlayingOffline = resolvedTrack.isLocalFile,
          statusNotice = resolvedTrack.qualityFallbackAlert,
        )
        runTimedFullSurahFromAyah(
          source = resolvedTrack.streamOrLocalPath,
          isLocal = resolvedTrack.isLocalFile,
          timings = timings,
          startAyah = safeStart,
          endAyah = safeEnd,
          singleAyahOnly = singleAyahOnly,
          repeatTotal = normalizedRepeat,
          expectedGeneration = requestToken,
        )
        return@launch
      }

      // Never fall back to streaming per-ayah MP3s when a full local download exists on device!
      // Never silently start from 0ms without explicit user confirmation.
      if (resolvedTrack?.isLocalFile != true && online && !sourceConfirmedUnavailable) {
        val targetEnd = safeEnd ?: totalVerses
        val playedViaPerAyah = runPerAyahStreamingLoop(
          reciter = reciter,
          surahId = surahId,
          startAyah = safeStart,
          endAyah = targetEnd,
          repeatTotal = normalizedRepeat,
          isSingleAyah = singleAyahOnly,
        )
        if (playedViaPerAyah || !isActive || !playbackGenerationGate.isCurrent(requestToken)) return@launch
      }

      val reason = AyahTimingsStore.resolveMissingTimingReason(
        offlineModeEnabled = isOfflineMode,
        isNetworkAvailable = repository.isNetworkAvailable(),
        sourceConfirmedUnavailable = sourceConfirmedUnavailable,
      )
      if (!isOfflineMode && repository.isNetworkAvailable() && !sourceConfirmedUnavailable) {
        maybeStartAutoTimingsBackfill()
      }
      _uiState.value = _uiState.value.copy(
        isBuffering = false,
        isPlaying = false,
        loadingSurahId = null,
        loadingAyahId = null,
        activeAyahTimings = timings,
        missingAyahTimingPrompt = MissingAyahTimingPrompt(
          surahId = surahId,
          surahNameAr = surahNameAr,
          ayahId = safeStart,
          messageAr = reason.messageAr(),
        ),
        canRetryLastPlayback = !isOfflineMode,
      )
      notifyServiceState()
    }
  }

  fun dismissMissingAyahTimingPrompt() {
    _uiState.value = _uiState.value.copy(missingAyahTimingPrompt = null)
  }

  fun confirmPlayFromSurahStartForPrompt() {
    val prompt = _uiState.value.missingAyahTimingPrompt ?: return
    _uiState.value = _uiState.value.copy(missingAyahTimingPrompt = null)
    playSurahFromPosition(prompt.surahId, prompt.surahNameAr, 0L)
  }

  private suspend fun runTimedFullSurahFromAyah(
    source: String,
    isLocal: Boolean,
    timings: List<AyahTimingEntry>,
    startAyah: Int,
    endAyah: Int?,
    singleAyahOnly: Boolean,
    repeatTotal: Int,
    expectedGeneration: Long = playbackGenerationGate.current(),
  ) {
    if (!playbackGenerationGate.isCurrent(expectedGeneration)) return
    val startTiming = QuranAudioLogic.findTimingForAyah(timings, startAyah) ?: return
    val endTiming = endAyah?.let { QuranAudioLogic.findTimingForAyah(timings, it) }

    if (endAyah == null && !singleAyahOnly) {
      // Continuous playback from startAyah through the rest of the surah (supports full-surah seek & auto-advance!)
      isFullSurahSession = true
      prepareAndPlaySingleSource(
        source = source,
        isLocal = isLocal,
        speed = _uiState.value.playbackSpeed,
        startPositionMs = startTiming.startMs,
        initialAyahId = startAyah,
        expectedGeneration = expectedGeneration,
      )
      return
    }

    // Single ayah or verse range repeat using exact source segment timestamps
    val loopEndMs = (endTiming?.endMs ?: startTiming.endMs).coerceAtLeast(startTiming.startMs + 200L)
    if (!requestAudioFocus()) {
      _uiState.value = _uiState.value.copy(
        isBuffering = false,
        isPlaying = false,
        loadingSurahId = null,
        loadingAyahId = null,
        errorMessage = "تعذر الحصول على أولوية الصوت من النظام.",
      )
      notifyServiceState()
      return
    }
    registerNoisyReceiver()

    val prepared = preparePlayerSuspended(source, isLocal)
    if (!playbackGenerationGate.isCurrent(expectedGeneration)) {
      releaseMediaPlayerOnly()
      return
    }
    if (!prepared) {
      _uiState.value = _uiState.value.copy(
        isBuffering = false,
        isPlaying = false,
        loadingSurahId = null,
        loadingAyahId = null,
        errorMessage = "تعذر تجهيز ملف الصوت.",
        canRetryLastPlayback = true,
      )
      notifyServiceState()
      return
    }

    var rep = 1
    while (scope.isActive && playbackGenerationGate.isCurrent(expectedGeneration) && (repeatTotal == QuranAudioLogic.REPEAT_INFINITE || rep <= repeatTotal)) {
      _uiState.value = _uiState.value.copy(
        isBuffering = false,
        isPlaying = true,
        loadingSurahId = null,
        loadingAyahId = null,
        activeAyahId = startAyah,
        activeAyahRepeatIndex = rep,
        activeAyahRepeatTotal = repeatTotal,
      )
      notifyServiceState()

      val completedNormally = playTimedSegmentWithPauseSupport(
        startMs = startTiming.startMs,
        endMs = loopEndMs,
        timings = timings,
      )
      if (!completedNormally || currentSessionSleepExpired || currentSessionStopByUser) {
        break
      }
      rep++
    }

    if (!currentSessionSleepExpired && !currentSessionStopByUser) {
      releaseMediaPlayerOnly()
      abandonAudioFocus()
      unregisterNoisyReceiver()
      _uiState.value = _uiState.value.copy(
        isBuffering = false,
        isPlaying = false,
        activeAyahRangeStart = null,
        activeAyahRangeEnd = null,
        isSingleAyahMode = false,
        activeAyahRepeatTotal = 1,
        activeAyahRepeatIndex = 1,
      )
      notifyServiceState()
    }
  }

  private suspend fun playTimedSegmentWithPauseSupport(
    startMs: Long,
    endMs: Long,
    timings: List<AyahTimingEntry>,
  ): Boolean {
    val mp = mediaPlayer ?: return false
    if (!isPlayerPrepared) return false
    val completion = CompletableDeferred<Unit>()
    mp.setOnCompletionListener {
      if (!completion.isCompleted) completion.complete(Unit)
    }
    val seekDone = CompletableDeferred<Unit>()
    runCatching {
      if (startMs > 0L) {
        mp.setOnSeekCompleteListener {
          it.setOnSeekCompleteListener(null)
          if (!seekDone.isCompleted) seekDone.complete(Unit)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
          mp.seekTo(startMs, MediaPlayer.SEEK_CLOSEST)
        } else {
          mp.seekTo(startMs.toInt().coerceAtLeast(0))
        }
      } else {
        seekDone.complete(Unit)
      }
    }.onFailure {
      mp.setOnSeekCompleteListener(null)
      return false
    }
    kotlinx.coroutines.withTimeoutOrNull(2_000L) { seekDone.await() }
    mp.setOnSeekCompleteListener(null)
    runCatching {
      applyVolumeToActivePlayer(currentVolumeFactor)
      mp.start()
    }.onFailure { return false }

    while (scope.isActive && !completion.isCompleted) {
      if (currentSessionSleepExpired || currentSessionStopByUser) return false
      val isPlayingNow = runCatching { mp.isPlaying }.getOrDefault(false)
      if (isPlayingNow) {
        val pos = runCatching { mp.currentPosition.toLong().coerceAtLeast(0L) }.getOrDefault(startMs)
        val dur = runCatching { mp.duration.toLong().coerceAtLeast(0L) }.getOrDefault(endMs)
        val activeAyah = QuranAudioLogic.findAyahAtPositionMs(timings, pos)
        _uiState.value = _uiState.value.copy(
          currentPositionMs = pos,
          durationMs = dur,
          activeAyahId = activeAyah ?: _uiState.value.activeAyahId,
          isPlaying = true,
        )
        maybePersistLastListenSnapshot(force = false)
        if (pos >= endMs) {
          runCatching { if (mp.isPlaying) mp.pause() }
          return true
        }
      }
      delay(90L)
    }
    return true
  }

  private suspend fun runPerAyahStreamingLoop(
    reciter: QuranReciterMoshaf,
    surahId: Int,
    startAyah: Int,
    endAyah: Int,
    repeatTotal: Int,
    isSingleAyah: Boolean,
  ): Boolean {
    val summaries = surahSummariesProvider()
    val tier = _uiState.value.selectedQualityTier

    // Resolve all URLs upfront for Quran.com reciters; otherwise resolve on-the-fly for AlQuran.cloud
    val qcomUrlMap = if (reciter.quranComAyahRecitationId > 0) {
      repository.resolveQuranComAyahAudioUrls(reciter, surahId)
    } else {
      emptyMap()
    }

    suspend fun resolveUrlForAyah(ayah: Int): String? {
      if (qcomUrlMap.isNotEmpty()) {
        qcomUrlMap[ayah]?.let { return it }
      }
      if (reciter.source == ReciterAudioSource.ALQURAN_CLOUD || reciter.fallbackEditionIdentifier.isNotBlank()) {
        val globalNum = computeGlobalAyahNumber(summaries, surahId, ayah)
        return repository.resolveAyahAudioUrl(reciter, globalNum, tier)?.first
      }
      return null
    }

    val firstUrl = resolveUrlForAyah(startAyah) ?: return false
    if (!requestAudioFocus()) {
      _uiState.value = _uiState.value.copy(
        isBuffering = false,
        isPlaying = false,
        errorMessage = "تعذر الحصول على أولوية الصوت من النظام.",
      )
      notifyServiceState()
      return true
    }
    registerNoisyReceiver()

    val totalLoops = if (repeatTotal == QuranAudioLogic.REPEAT_INFINITE) Int.MAX_VALUE else repeatTotal
    var currentLoop = 1
    var firstPlayPendingUrl: String? = firstUrl

    while (scope.isActive && currentLoop <= totalLoops) {
      for (ayah in startAyah..endAyah) {
        if (currentSessionSleepExpired || currentSessionStopByUser) return true

        val url = if (ayah == startAyah && firstPlayPendingUrl != null) {
          val u = firstPlayPendingUrl
          firstPlayPendingUrl = null
          u
        } else {
          resolveUrlForAyah(ayah)
        } ?: continue

        // Preload next ayah while this one plays (instant transitions!)
        val nextAyahToPreload = when {
          ayah < endAyah -> ayah + 1
          repeatTotal == QuranAudioLogic.REPEAT_INFINITE || currentLoop < totalLoops -> startAyah
          else -> null
        }
        val nextUrlPromise = if (nextAyahToPreload != null) {
          if (nextAyahToPreload == ayah) url else null
        } else null

        _uiState.value = _uiState.value.copy(
          isBuffering = !(preloadedNextSource == url && isPreloadedNextReady),
          activeAyahId = ayah,
          activeAyahRepeatIndex = currentLoop,
          activeAyahRepeatTotal = repeatTotal,
        )
        notifyServiceState()

        if (nextAyahToPreload != null) {
          scope.launch(Dispatchers.IO) {
            val nextUrl = nextUrlPromise ?: resolveUrlForAyah(nextAyahToPreload)
            if (nextUrl != null && nextUrl != preloadedNextSource) {
              withContext(Dispatchers.Main) {
                preloadNextAyahPlayer(nextUrl)
              }
            }
          }
        }

        val ok = playSingleUrlBlocking(url, isLocal = false, allowUsePreloaded = true)
        if (!ok) {
          if (currentSessionSleepExpired || currentSessionStopByUser) return true
          _uiState.value = _uiState.value.copy(
            isBuffering = false,
            isPlaying = false,
            errorMessage = "تعذر تشغيل الآية ${toArabicIndicDigits(ayah)}. تحقق من الاتصال ثم أعد المحاولة.",
            canRetryLastPlayback = true,
          )
          notifyServiceState()
          return true
        }
        if (isSingleAyah && repeatTotal == 1) break
      }
      currentLoop++
    }

    if (!currentSessionSleepExpired && !currentSessionStopByUser) {
      releaseMediaPlayerOnly()
      releasePreloadedPlayer()
      abandonAudioFocus()
      unregisterNoisyReceiver()
      _uiState.value = _uiState.value.copy(
        isBuffering = false,
        isPlaying = false,
        activeAyahRangeStart = null,
        activeAyahRangeEnd = null,
        isSingleAyahMode = false,
        activeAyahRepeatTotal = 1,
        activeAyahRepeatIndex = 1,
      )
      notifyServiceState()
    }
    return true
  }

  private fun preloadNextAyahPlayer(url: String) {
    if (!QuranAudioJsonParser.isAllowedAudioUrl(url)) return
    if (preloadedNextSource == url) return
    releasePreloadedPlayer()
    try {
      preloadedNextSource = url
      isPreloadedNextReady = false
      val mp = MediaPlayer().apply {
        setAudioAttributes(
          AudioAttributes.Builder()
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .build(),
        )
        setDataSource(url)
        setOnPreparedListener {
          if (preloadedNextSource == url) {
            isPreloadedNextReady = true
          }
        }
        setOnErrorListener { _, _, _ ->
          if (preloadedNextSource == url) {
            releasePreloadedPlayer()
          }
          true
        }
      }
      preloadedNextPlayer = mp
      mp.prepareAsync()
    } catch (_: Exception) {
      releasePreloadedPlayer()
    }
  }

  private fun releasePreloadedPlayer() {
    preloadedNextSource = null
    isPreloadedNextReady = false
    preloadedNextPlayer?.let { mp ->
      runCatching { mp.reset() }
      runCatching { mp.release() }
    }
    preloadedNextPlayer = null
  }

  private fun prepareAndPlaySingleSource(
    source: String,
    isLocal: Boolean,
    speed: Float,
    startPositionMs: Long = 0L,
    initialAyahId: Int? = null,
    expectedGeneration: Long = playbackGenerationGate.current(),
  ) {
    if (!playbackGenerationGate.isCurrent(expectedGeneration)) return
    seekTimeoutJob?.cancel()
    seekTimeoutJob = null
    releaseMediaPlayerOnly()
    releasePreloadedPlayer()
    try {
      if (!isLocal && !QuranAudioJsonParser.isAllowedAudioUrl(source)) {
        _uiState.value = _uiState.value.copy(
          isBuffering = false,
          loadingSurahId = null,
          loadingAyahId = null,
          errorMessage = "مصدر الصوت غير موثوق.",
          canRetryLastPlayback = false,
        )
        notifyServiceState()
        return
      }
      if (!requestAudioFocus()) {
        _uiState.value = _uiState.value.copy(
          isBuffering = false,
          isPlaying = false,
          loadingSurahId = null,
          loadingAyahId = null,
          errorMessage = "تعذر الحصول على أولوية الصوت من النظام.",
        )
        notifyServiceState()
        return
      }
      registerNoisyReceiver()

      val mp = MediaPlayer().apply {
        setAudioAttributes(
          AudioAttributes.Builder()
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .build(),
        )
        setDataSource(source)
        setOnPreparedListener { player ->
          if (!playbackGenerationGate.isCurrent(expectedGeneration) || mediaPlayer !== player) {
            runCatching { player.release() }
            return@setOnPreparedListener
          }
          isPlayerPrepared = true
          applySpeed(player, speed)
          applyVolumeToActivePlayer(currentVolumeFactor)
          val dur = runCatching { player.duration.toLong().coerceAtLeast(0L) }.getOrDefault(0L)
          val safeStart = if (dur > 0L) startPositionMs.coerceIn(0L, (dur - 500L).coerceAtLeast(0L)) else startPositionMs.coerceAtLeast(0L)
          fun beginPlaybackAfterSeek() {
            if (!playbackGenerationGate.isCurrent(expectedGeneration) || mediaPlayer !== player) return
            seekTimeoutJob?.cancel()
            seekTimeoutJob = null
            val intent = pendingUserIntent
            pendingUserIntent = PendingPlaybackIntent.NONE
            val shouldStart = intent != PendingPlaybackIntent.PAUSE
            if (shouldStart) {
              runCatching { player.start() }
            }
            val actualPos = runCatching { player.currentPosition.toLong().coerceAtLeast(0L) }.getOrDefault(safeStart)
            val commitPos = if (safeStart > 0L && actualPos <= 0L) safeStart else actualPos
            var activeAyah: Int? = initialAyahId
            var activeBasmalah = false
            _uiState.update { cur ->
              val synced = QuranAudioLogic.resolveSyncedAyahPosition(
                surahId = cur.activeSurahId,
                timings = cur.activeAyahTimings,
                positionMs = commitPos,
              )
              activeAyah = initialAyahId ?: synced?.ayahId
              activeBasmalah = synced?.isRecitingBasmalah ?: false
              cur.copy(
                isBuffering = false,
                isPlaying = shouldStart,
                loadingSurahId = null,
                loadingAyahId = null,
                durationMs = dur,
                currentPositionMs = commitPos,
                activeAyahId = activeAyah,
                activeWordIndex = synced?.activeWordIndex,
                isRecitingBasmalah = activeBasmalah,
                errorMessage = null,
                missingAyahTimingPrompt = null,
                canRetryLastPlayback = false,
              )
            }
            lastNotifiedAyahId = activeAyah
            lastNotifiedBasmalah = activeBasmalah
            notifyServiceState()
            maybePersistLastListenSnapshot(force = true)
            if (shouldStart) {
              startTicker()
            }
          }
          if (safeStart > 0L) {
            var started = false
            player.setOnSeekCompleteListener { soughtPlayer ->
              soughtPlayer.setOnSeekCompleteListener(null)
              if (!started && mediaPlayer === soughtPlayer && playbackGenerationGate.isCurrent(expectedGeneration)) {
                started = true
                beginPlaybackAfterSeek()
              }
            }
            val seekOk = runCatching {
              if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                player.seekTo(safeStart, MediaPlayer.SEEK_CLOSEST)
              } else {
                player.seekTo(safeStart.toInt())
              }
            }.isSuccess
            if (!seekOk && !started) {
              player.setOnSeekCompleteListener(null)
              started = true
              beginPlaybackAfterSeek()
            } else {
              // Cancellable safety net only if a device codec never emits onSeekComplete
              seekTimeoutJob?.cancel()
              seekTimeoutJob = scope.launch {
                kotlinx.coroutines.withTimeoutOrNull(2_000L) {
                  awaitCancellation()
                }
                if (!started && mediaPlayer === player && isPlayerPrepared && playbackGenerationGate.isCurrent(expectedGeneration)) {
                  player.setOnSeekCompleteListener(null)
                  started = true
                  beginPlaybackAfterSeek()
                }
              }
            }
          } else {
            beginPlaybackAfterSeek()
          }
        }
        setOnCompletionListener { finishedPlayer ->
          if (!playbackGenerationGate.isCurrent(expectedGeneration) || mediaPlayer !== finishedPlayer) return@setOnCompletionListener
          tickerJob?.cancel()
          handleFullSurahCompleted()
        }
        setOnInfoListener { infoPlayer, what, _ ->
          if (!playbackGenerationGate.isCurrent(expectedGeneration) || mediaPlayer !== infoPlayer) return@setOnInfoListener false
          when (what) {
            MediaPlayer.MEDIA_INFO_BUFFERING_START -> {
              _uiState.value = _uiState.value.copy(isBuffering = true)
              notifyServiceState()
            }
            MediaPlayer.MEDIA_INFO_BUFFERING_END -> {
              _uiState.value = _uiState.value.copy(isBuffering = false)
              notifyServiceState()
            }
          }
          false
        }
        setOnErrorListener { errPlayer, _, _ ->
          if (!playbackGenerationGate.isCurrent(expectedGeneration) || mediaPlayer !== errPlayer) return@setOnErrorListener true
          seekTimeoutJob?.cancel()
          seekTimeoutJob = null
          tickerJob?.cancel()
          isPlayerPrepared = false
          abandonAudioFocus()
          unregisterNoisyReceiver()
          _uiState.value = _uiState.value.copy(
            isBuffering = false,
            isPlaying = false,
            loadingSurahId = null,
            loadingAyahId = null,
            errorMessage = "تعذر تشغيل التلاوة. تحقق من الاتصال بالإنترنت أو اختر جودة أو قارئًا آخر.",
            canRetryLastPlayback = lastRetryRequest != null,
          )
          notifyServiceState()
          true
        }
      }
      mediaPlayer = mp
      mp.prepareAsync()
    } catch (_: Exception) {
      releaseMediaPlayerOnly()
      abandonAudioFocus()
      unregisterNoisyReceiver()
      _uiState.value = _uiState.value.copy(
        isBuffering = false,
        isPlaying = false,
        errorMessage = "حدث خطأ أثناء تهيئة مشغل الصوت.",
        canRetryLastPlayback = lastRetryRequest != null,
      )
      notifyServiceState()
    }
  }

  private fun handleFullSurahCompleted() {
    val state = _uiState.value
    if (state.sleepTimerUntilSurahEnd) {
      triggerSleepTimerExpired()
      return
    }
    if (currentSessionSleepExpired || currentSessionStopByUser) {
      return
    }
    val completedSurahId = state.activeSurahId ?: return
    val allowedOffline = if (state.offlineModeEnabled) {
      val reciterKey = state.selectedReciter()?.key ?: state.selectedReciterKey
      QuranDownloadLogic.downloadedSurahIdsForReciter(
        downloads = _downloadedAudios.value,
        reciterKey = reciterKey,
      )
    } else {
      null
    }
    val advance = QuranQueueManager.resolveNext(
      state = queueState,
      currentSurahId = completedSurahId,
      manual = false,
      autoAdvanceEnabled = state.autoAdvanceEnabled,
      repeatAll = state.repeatMode == AudioRepeatMode.REPEAT_ALL,
      repeatSingleSurah = state.repeatMode == AudioRepeatMode.REPEAT_SURAH,
      sleepTimerUntilSurahEnd = false,
      allowedOfflineSurahs = allowedOffline,
    )
    val nextSurahId = advance.nextSurahId
    if (nextSurahId != null) {
      val updatedQueue = if (advance.updatedShuffleOrder != null) {
        queueState.copy(activeOrder = advance.updatedShuffleOrder, currentIndex = advance.newIndex)
      } else {
        queueState.copy(currentIndex = advance.newIndex)
      }
      commitQueueState(updatedQueue)
      val nextName = resolveSurahNameAr(nextSurahId)
      playSurahFromPosition(nextSurahId, nextName, startPositionMs = 0L)
    } else {
      currentSessionPlaylistFinished = true
      val dur = state.durationMs
      maybePersistLastListenSnapshot(force = true, overridePositionMs = dur)
      tickerJob?.cancel()
      tickerJob = null
      releaseMediaPlayerOnly()
      releasePreloadedPlayer()
      abandonAudioFocus()
      unregisterNoisyReceiver()
      val endNotice = if (
        state.offlineModeEnabled &&
        (state.autoAdvanceEnabled || state.repeatMode == AudioRepeatMode.REPEAT_ALL)
      ) {
        "لا توجد سور محمّلة أخرى لهذا القارئ في وضع عدم الاتصال."
      } else {
        _uiState.value.statusNotice
      }
      _uiState.value = _uiState.value.copy(
        isPlaying = false,
        isBuffering = false,
        currentPositionMs = dur,
        statusNotice = endNotice,
      )
      notifyServiceState()
      serviceBridge?.onRequestStopService()
    }
  }

  fun startMemorizationSession(
    surahId: Int,
    surahNameAr: String,
    startAyah: Int,
    endAyah: Int,
    readSeconds: Int,
    repeats: Int,
    totalSurahVerses: Int,
  ) {
    val reciter = _uiState.value.selectedReciter()
    if (reciter == null) {
      loadRecitersCatalog(forceRefresh = true)
      _uiState.value = _uiState.value.copy(
        errorMessage = "يرجى انتظار تحميل قائمة القراء أولاً.",
      )
      return
    }
    if (!reciter.supportsSurah(surahId)) {
      _uiState.value = _uiState.value.copy(
        errorMessage = "سورة $surahNameAr غير متوفرة لدى هذا القارئ.",
      )
      return
    }

    val safeStart = startAyah.coerceIn(1, totalSurahVerses.coerceAtLeast(1))
    val safeEnd = endAyah.coerceIn(safeStart, totalSurahVerses.coerceAtLeast(1))
    val safeReadSec = readSeconds.coerceIn(3, 30)
    val safeRepeats = repeats.coerceIn(1, 10)
    val memConfig = MemorizationConfig(
      surahId = surahId,
      startAyah = safeStart,
      endAyah = safeEnd,
      readSeconds = safeReadSec,
      listenRepeats = safeRepeats,
    )

    scope.launch(Dispatchers.IO) {
      repository.saveMemorizationSettings(safeReadSec, safeRepeats)
    }

    stopPlayback(keepNotice = false, preserveSleepTimer = true, fromInternalTransition = true)
    isFullSurahSession = false
    currentSessionStopByUser = false
    currentSessionSleepExpired = false
    currentSessionPlaylistFinished = false
    playbackJob = scope.launch {
      _uiState.value = _uiState.value.copy(
        playbackMode = AudioPlaybackMode.MEMORIZATION_READ_THEN_LISTEN,
        activeSurahId = surahId,
        activeSurahNameAr = surahNameAr,
        activeReciterName = reciter.reciterName,
        activeRiwayahName = reciter.riwayahName,
        activeQualityLabel = _uiState.value.selectedQualityTier.shortLabelAr,
        isBuffering = true,
        isPlaying = false,
        errorMessage = null,
        statusNotice = null,
        memorizationReadSecondsPref = safeReadSec,
        memorizationRepeatsPref = safeRepeats,
        memorization = MemorizationRuntimeState(
          phase = MemorizationPhase.READING,
          currentAyah = safeStart,
          remainingReadSeconds = safeReadSec,
          currentRepeatIndex = 1,
          totalRepeats = safeRepeats,
          activeConfig = memConfig,
        ),
      )

      try {
        when (reciter.source) {
          ReciterAudioSource.QURAN_COM -> {
            runQuranComMemorizationLoop(reciter, surahId, memConfig)
          }
          ReciterAudioSource.ALQURAN_CLOUD -> {
            runAlQuranMemorizationLoop(reciter, surahId, memConfig)
          }
          ReciterAudioSource.MP3QURAN -> {
            runMp3QuranMemorizationLoop(reciter, surahId, memConfig)
          }
        }
      } catch (ce: CancellationException) {
        throw ce
      } catch (_: Exception) {
        _uiState.value = _uiState.value.copy(
          isBuffering = false,
          isPlaying = false,
          memorization = MemorizationRuntimeState(),
          errorMessage = "توقف وضع الحفظ بسبب خطأ في الاتصال أو الصوت.",
        )
        notifyServiceState()
      }
    }
  }

  private suspend fun runQuranComMemorizationLoop(
    reciter: QuranReciterMoshaf,
    surahId: Int,
    cfg: MemorizationConfig,
  ) {
    val isOffline = _uiState.value.offlineModeEnabled
    val canStreamOnline = QuranAudioLogic.canStreamMemorizationOnline(
      offlineModeEnabled = isOffline,
      isNetworkAvailable = repository.isNetworkAvailable(),
    )
    if (reciter.quranComAyahRecitationId > 0 && canStreamOnline) {
      val ayahMap = repository.resolveQuranComAyahAudioUrls(reciter, surahId)
      if (ayahMap.isNotEmpty()) {
        for (ayah in cfg.startAyah..cfg.endAyah) {
          val ayahUrl = ayahMap[ayah] ?: continue
          runReadingCountdown(ayah = ayah, seconds = cfg.readSeconds, cfg = cfg)
          for (rep in 1..cfg.listenRepeats) {
            _uiState.value = _uiState.value.copy(
              isBuffering = true,
              memorization = _uiState.value.memorization.copy(
                phase = MemorizationPhase.LISTENING,
                currentAyah = ayah,
                remainingReadSeconds = 0,
                currentRepeatIndex = rep,
                totalRepeats = cfg.listenRepeats,
              ),
            )
            val ok = playSingleUrlBlocking(ayahUrl, isLocal = false)
            if (!ok) {
              _uiState.value = _uiState.value.copy(
                isBuffering = false,
                isPlaying = false,
                memorization = MemorizationRuntimeState(),
                errorMessage = "تعذر تشغيل الآية ${toArabicIndicDigits(ayah)}. تحقق من الاتصال ثم أعد المحاولة.",
              )
              return
            }
          }
        }
        _uiState.value = _uiState.value.copy(
          isBuffering = false,
          isPlaying = false,
          memorization = MemorizationRuntimeState(),
          statusNotice = "بارك الله فيك! أتممت ورد الحفظ (من الآية ${toArabicIndicDigits(cfg.startAyah)} إلى ${toArabicIndicDigits(cfg.endAyah)}).",
        )
        return
      }
    }

    if (reciter.fallbackEditionIdentifier.isNotBlank() && canStreamOnline) {
      runAlQuranMemorizationLoop(reciter, surahId, cfg)
      return
    }

    if (reciter.moshafId > 0) {
      runMp3QuranMemorizationLoop(reciter, surahId, cfg)
      return
    }

    _uiState.value = _uiState.value.copy(
      isBuffering = false,
      isPlaying = false,
      memorization = MemorizationRuntimeState(),
      errorMessage = if (isOffline) {
        OFFLINE_NOT_DOWNLOADED_MSG
      } else {
        "التلاوة آية بآية غير متوفرة لهذا القارئ؛ يمكنك استخدام «التشغيل العادي» أو اختيار قارئ يدعم تلاوة الآيات (مثل العفاسي أو الحصري أو المنشاوي)."
      },
    )
  }

  private suspend fun runAlQuranMemorizationLoop(
    reciter: QuranReciterMoshaf,
    surahId: Int,
    cfg: MemorizationConfig,
  ) {
    val isOffline = _uiState.value.offlineModeEnabled
    if (!QuranAudioLogic.canStreamMemorizationOnline(isOffline, repository.isNetworkAvailable())) {
      _uiState.value = _uiState.value.copy(
        isBuffering = false,
        isPlaying = false,
        memorization = MemorizationRuntimeState(),
        errorMessage = if (isOffline) {
          OFFLINE_NOT_DOWNLOADED_MSG
        } else {
          "وضع الحفظ آية بآية مع هذا القارئ يحتاج اتصالاً بالإنترنت (أو نزّل السورة عند قارئ يدعم توقيت الآيات من MP3Quran)."
        },
      )
      return
    }

    val summaries = surahSummariesProvider()
    val tier = _uiState.value.selectedQualityTier

    for (ayah in cfg.startAyah..cfg.endAyah) {
      runReadingCountdown(ayah = ayah, seconds = cfg.readSeconds, cfg = cfg)

      _uiState.value = _uiState.value.copy(
        isBuffering = true,
        memorization = _uiState.value.memorization.copy(
          phase = MemorizationPhase.LISTENING,
          currentAyah = ayah,
          remainingReadSeconds = 0,
          currentRepeatIndex = 1,
        ),
      )

      val globalNum = computeGlobalAyahNumber(summaries, surahId, ayah)
      val resolved = repository.resolveAyahAudioUrl(reciter, globalNum, tier)
      if (resolved == null) {
        _uiState.value = _uiState.value.copy(
          isBuffering = false,
          isPlaying = false,
          memorization = MemorizationRuntimeState(),
          errorMessage = "تعذر تحميل صوت الآية ${toArabicIndicDigits(ayah)} عند هذا القارئ.",
        )
        return
      }
      val (ayahUrl, fallbackAlert) = resolved
      if (!fallbackAlert.isNullOrBlank() && _uiState.value.statusNotice == null) {
        _uiState.value = _uiState.value.copy(statusNotice = fallbackAlert)
      }

      for (rep in 1..cfg.listenRepeats) {
        _uiState.value = _uiState.value.copy(
          isBuffering = true,
          memorization = _uiState.value.memorization.copy(
            phase = MemorizationPhase.LISTENING,
            currentAyah = ayah,
            currentRepeatIndex = rep,
            totalRepeats = cfg.listenRepeats,
          ),
        )
        val ok = playSingleUrlBlocking(ayahUrl, isLocal = false)
        if (!ok) {
          _uiState.value = _uiState.value.copy(
            isBuffering = false,
            isPlaying = false,
            memorization = MemorizationRuntimeState(),
            errorMessage = "تعذر تشغيل الآية ${toArabicIndicDigits(ayah)}. تحقق من الاتصال ثم أعد المحاولة.",
          )
          return
        }
      }
    }

    _uiState.value = _uiState.value.copy(
      isBuffering = false,
      isPlaying = false,
      memorization = MemorizationRuntimeState(),
      statusNotice = "بارك الله فيك! أتممت ورد الحفظ (من الآية ${toArabicIndicDigits(cfg.startAyah)} إلى ${toArabicIndicDigits(cfg.endAyah)}).",
    )
  }

  private suspend fun runMp3QuranMemorizationLoop(
    reciter: QuranReciterMoshaf,
    surahId: Int,
    cfg: MemorizationConfig,
  ) {
    val localTimings = (repository.loadLocalTimingsForReciter(reciter, surahId) as? TimingLoadResult.Ready)
      ?.data?.entries.orEmpty()
    val timings: List<AyahTimingEntry> = localTimings.ifEmpty {
      if (!_uiState.value.offlineModeEnabled && repository.isNetworkAvailable()) {
        val fetched = repository.fetchAndStoreTimingsForReciter(reciter, surahId)
        if (fetched is com.example.data.TimingFetchResult.Success) {
          refreshTimingsReadiness()
          fetched.stored.entries
        } else {
          emptyList()
        }
      } else {
        emptyList()
      }
    }
    if (timings.isEmpty()) {
      _uiState.value = _uiState.value.copy(
        isBuffering = false,
        isPlaying = false,
        memorization = MemorizationRuntimeState(),
        errorMessage = "توقيت الآيات الفردية غير متوفر لهذا القارئ؛ يمكنك استخدام «التشغيل العادي» أو اختيار قارئ يدعم التلاوة آية بآية (مثل مشاري العفاسي أو الحصري).",
      )
      return
    }

    val isOfflineMode = _uiState.value.offlineModeEnabled
    val resolved = repository.resolveTrackForPlayback(
      reciter = reciter,
      surahId = surahId,
      requestedTier = _uiState.value.selectedQualityTier,
      offlineModeEnabled = isOfflineMode,
    )
    if (resolved == null) {
      _uiState.value = _uiState.value.copy(
        isBuffering = false,
        isPlaying = false,
        memorization = MemorizationRuntimeState(),
        errorMessage = if (isOfflineMode) {
          OFFLINE_NOT_DOWNLOADED_MSG
        } else if (!repository.isNetworkAvailable()) {
          "لا يوجد اتصال بالإنترنت، والسورة غير منزّلة أوفلاين لهذا القارئ."
        } else {
          "تعذر تحميل ملف السورة لوضع الحفظ."
        },
      )
      return
    }

    _uiState.value = _uiState.value.copy(
      isPlayingOffline = resolved.isLocalFile,
      activeQualityLabel = resolved.qualityLabelAr,
      statusNotice = resolved.qualityFallbackAlert,
    )

    val prepared = preparePlayerSuspended(resolved.streamOrLocalPath, resolved.isLocalFile)
    if (!prepared) {
      _uiState.value = _uiState.value.copy(
        isBuffering = false,
        isPlaying = false,
        memorization = MemorizationRuntimeState(),
        errorMessage = "تعذر تجهيز التلاوة لوضع الحفظ.",
      )
      return
    }

    for (ayah in cfg.startAyah..cfg.endAyah) {
      val seg = timings.firstOrNull { it.ayahId == ayah } ?: continue
      runReadingCountdown(ayah = ayah, seconds = cfg.readSeconds, cfg = cfg)

      for (rep in 1..cfg.listenRepeats) {
        _uiState.value = _uiState.value.copy(
          isBuffering = false,
          isPlaying = true,
          memorization = _uiState.value.memorization.copy(
            phase = MemorizationPhase.LISTENING,
            currentAyah = ayah,
            remainingReadSeconds = 0,
            currentRepeatIndex = rep,
            totalRepeats = cfg.listenRepeats,
          ),
        )
        playSegmentBlocking(startMs = seg.startMs, endMs = seg.endMs)
      }
    }

    releaseMediaPlayerOnly()
    _uiState.value = _uiState.value.copy(
      isBuffering = false,
      isPlaying = false,
      memorization = MemorizationRuntimeState(),
      statusNotice = "بارك الله فيك! أتممت ورد الحفظ (من الآية ${toArabicIndicDigits(cfg.startAyah)} إلى ${toArabicIndicDigits(cfg.endAyah)}).",
    )
  }

  private suspend fun runReadingCountdown(
    ayah: Int,
    seconds: Int,
    cfg: MemorizationConfig,
  ) {
    val signal = CompletableDeferred<Unit>()
    readSkipSignal = signal
    try {
      for (sec in seconds downTo 1) {
        _uiState.value = _uiState.value.copy(
          isBuffering = false,
          isPlaying = false,
          memorization = MemorizationRuntimeState(
            phase = MemorizationPhase.READING,
            currentAyah = ayah,
            remainingReadSeconds = sec,
            currentRepeatIndex = 1,
            totalRepeats = cfg.listenRepeats,
            activeConfig = cfg,
          ),
        )
        if (signal.isCompleted) break
        withContext(Dispatchers.Default) {
          val sleeper = scope.launch { delay(1000L) }
          while (sleeper.isActive && !signal.isCompleted) {
            delay(50L)
          }
          sleeper.cancel()
        }
        if (signal.isCompleted) break
      }
    } finally {
      if (readSkipSignal === signal) readSkipSignal = null
    }
  }

  fun skipMemorizationReadWait() {
    readSkipSignal?.complete(Unit)
  }

  private suspend fun preparePlayerSuspended(source: String, isLocal: Boolean): Boolean =
    suspendCancellableCoroutine { cont ->
      releaseMediaPlayerOnly()
      try {
        if (!isLocal && !QuranAudioJsonParser.isAllowedAudioUrl(source)) {
          cont.resume(false)
          return@suspendCancellableCoroutine
        }
        val mp = MediaPlayer().apply {
          setAudioAttributes(
            AudioAttributes.Builder()
              .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
              .setUsage(AudioAttributes.USAGE_MEDIA)
              .build(),
          )
          setDataSource(source)
          setOnPreparedListener { player ->
            isPlayerPrepared = true
            applySpeed(player, _uiState.value.playbackSpeed)
            applyVolumeToActivePlayer(currentVolumeFactor)
            if (cont.isActive) cont.resume(true)
          }
          setOnErrorListener { _, _, _ ->
            isPlayerPrepared = false
            if (cont.isActive) cont.resume(false)
            true
          }
        }
        mediaPlayer = mp
        mp.prepareAsync()
        cont.invokeOnCancellation {
          releaseMediaPlayerOnly()
        }
      } catch (_: Exception) {
        releaseMediaPlayerOnly()
        if (cont.isActive) cont.resume(false)
      }
    }

  private suspend fun playSegmentBlocking(startMs: Long, endMs: Long) {
    val mp = mediaPlayer ?: return
    if (!isPlayerPrepared) return
    val completion = CompletableDeferred<Unit>()
    mp.setOnCompletionListener {
      if (!completion.isCompleted) completion.complete(Unit)
    }
    PerAyahGaplessHelper.seekClosestSafe(mp, startMs)
    mp.start()
    while (scope.isActive && !completion.isCompleted) {
      val pos = runCatching { mp.currentPosition.toLong() }.getOrDefault(endMs)
      _uiState.value = _uiState.value.copy(
        currentPositionMs = pos,
        durationMs = runCatching { mp.duration.toLong() }.getOrDefault(endMs),
      )
      if (pos >= endMs) {
        runCatching { if (mp.isPlaying) mp.pause() }
        break
      }
      delay(80L)
    }
  }

  private suspend fun playSingleUrlBlocking(
    source: String,
    isLocal: Boolean,
    allowUsePreloaded: Boolean = false,
  ): Boolean =
    suspendCancellableCoroutine { cont ->
      val preloaded = if (allowUsePreloaded && preloadedNextSource == source && isPreloadedNextReady) {
        preloadedNextPlayer
      } else {
        null
      }

      if (preloaded != null) {
        releaseMediaPlayerOnly()
        preloadedNextPlayer = null
        preloadedNextSource = null
        isPreloadedNextReady = false
        try {
          mediaPlayer = preloaded
          isPlayerPrepared = true
          applySpeed(preloaded, _uiState.value.playbackSpeed)
          applyVolumeToActivePlayer(currentVolumeFactor)
          val dur = runCatching { preloaded.duration.toLong().coerceAtLeast(0L) }.getOrDefault(0L)
          preloaded.setOnCompletionListener {
            tickerJob?.cancel()
            releaseMediaPlayerOnly()
            if (cont.isActive) cont.resume(true)
          }
          preloaded.setOnErrorListener { _, _, _ ->
            tickerJob?.cancel()
            releaseMediaPlayerOnly()
            if (cont.isActive) cont.resume(false)
            true
          }
          preloaded.start()
          _uiState.value = _uiState.value.copy(
            isBuffering = false,
            isPlaying = true,
            durationMs = dur,
            currentPositionMs = 0L,
          )
          notifyServiceState()
          startTicker()
          cont.invokeOnCancellation {
            tickerJob?.cancel()
            releaseMediaPlayerOnly()
          }
          return@suspendCancellableCoroutine
        } catch (_: Exception) {
          releaseMediaPlayerOnly()
        }
      }

      releaseMediaPlayerOnly()
      try {
        if (!isLocal && !QuranAudioJsonParser.isAllowedAudioUrl(source)) {
          cont.resume(false)
          return@suspendCancellableCoroutine
        }
        val mp = MediaPlayer().apply {
          setAudioAttributes(
            AudioAttributes.Builder()
              .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
              .setUsage(AudioAttributes.USAGE_MEDIA)
              .build(),
          )
          setDataSource(source)
          setOnPreparedListener { player ->
            isPlayerPrepared = true
            applySpeed(player, _uiState.value.playbackSpeed)
            applyVolumeToActivePlayer(currentVolumeFactor)
            val dur = runCatching { player.duration.toLong().coerceAtLeast(0L) }.getOrDefault(0L)
            val intent = pendingUserIntent
            pendingUserIntent = PendingPlaybackIntent.NONE
            val shouldStart = intent != PendingPlaybackIntent.PAUSE
            if (shouldStart) {
              player.start()
            }
            _uiState.update { cur ->
              cur.copy(
                isBuffering = false,
                isPlaying = shouldStart,
                durationMs = dur,
                currentPositionMs = 0L,
              )
            }
            notifyServiceState()
            if (shouldStart) {
              startTicker()
            }
          }
          setOnCompletionListener {
            tickerJob?.cancel()
            releaseMediaPlayerOnly()
            if (cont.isActive) cont.resume(true)
          }
          setOnErrorListener { _, _, _ ->
            tickerJob?.cancel()
            releaseMediaPlayerOnly()
            if (cont.isActive) cont.resume(false)
            true
          }
        }
        mediaPlayer = mp
        mp.prepareAsync()
        cont.invokeOnCancellation {
          tickerJob?.cancel()
          releaseMediaPlayerOnly()
        }
      } catch (_: Exception) {
        releaseMediaPlayerOnly()
        if (cont.isActive) cont.resume(false)
      }
    }

  fun togglePlayPause(
    fallbackSurahId: Int? = null,
    fallbackSurahNameAr: String = "",
  ): PlayPauseAction = togglePlayPauseAt(
    fallbackSurahId = fallbackSurahId,
    fallbackSurahNameAr = fallbackSurahNameAr,
    nowElapsedMs = SystemClock.elapsedRealtime(),
  )

  internal fun togglePlayPauseAt(
    fallbackSurahId: Int? = null,
    fallbackSurahNameAr: String = "",
    nowElapsedMs: Long,
  ): PlayPauseAction {
    val state = _uiState.value
    val mp = mediaPlayer
    val hasPrepared = mp != null && isPlayerPrepared
    val liveIsPlaying = state.isPlaying || (hasPrepared && runCatching { mp.isPlaying }.getOrDefault(false))
    val action = PlayPauseDecisionLogic.resolveAction(
      activeSurahId = state.activeSurahId,
      isPlaying = liveIsPlaying,
      isBuffering = state.isBuffering,
      hasPreparedPlayer = hasPrepared,
      lastToggleElapsedMs = lastPlayPauseToggleElapsedMs,
      nowElapsedMs = nowElapsedMs,
    )
    if (action == PlayPauseAction.IGNORE_DEBOUNCE) {
      return action
    }
    lastPlayPauseToggleElapsedMs = nowElapsedMs
    when (action) {
      PlayPauseAction.PLAY_FIRST_SURAH -> {
        if (fallbackSurahId != null) {
          val resolvedName = fallbackSurahNameAr.ifBlank { resolveSurahNameAr(fallbackSurahId) }
          playSurahFromPosition(fallbackSurahId, resolvedName, 0L)
        } else {
          _uiState.value = state.copy(isPlaying = false, isBuffering = false)
          notifyServiceState()
        }
      }
      PlayPauseAction.PAUSE -> pausePlayback()
      PlayPauseAction.RESUME -> resumePlayback()
      PlayPauseAction.REPREPARE_AND_PLAY -> reprepareCurrentSession()
      PlayPauseAction.IGNORE_DEBOUNCE -> Unit
    }
    return action
  }

  fun pausePlayback(keepAudioFocus: Boolean = false) {
    val state = _uiState.value
    val mp = mediaPlayer
    val wasPrepared = mp != null && isPlayerPrepared
    val wasBufferingOrLoading = state.isBuffering || state.loadingSurahId != null || state.loadingAyahId != null
    if (!wasPrepared && wasBufferingOrLoading) {
      pendingUserIntent = PendingPlaybackIntent.PAUSE
      playbackGenerationGate.next()
    } else {
      pendingUserIntent = PendingPlaybackIntent.NONE
    }
    playbackJob?.cancel()
    playbackJob = null
    seekTimeoutJob?.cancel()
    seekTimeoutJob = null
    tickerJob?.cancel()
    tickerJob = null
    if (wasPrepared) {
      runCatching {
        if (mp.isPlaying) {
          mp.pause()
        }
      }
    }
    if (!keepAudioFocus) {
      pausedByTransientFocusLoss = false
      abandonAudioFocus()
    }
    _uiState.update { cur ->
      cur.copy(
        isPlaying = false,
        isBuffering = false,
        loadingSurahId = null,
        loadingAyahId = null,
      )
    }
    if (_uiState.value.activeSurahId != null) {
      maybePersistLastListenSnapshot(force = true)
    }
    notifyServiceState()
  }

  fun resumePlayback() {
    val mp = mediaPlayer
    if (mp != null && !isPlayerPrepared && playbackJob?.isActive == true) {
      // Still preparing asynchronously: record user's intent to play as soon as onPrepared fires.
      pendingUserIntent = PendingPlaybackIntent.PLAY
      _uiState.update { cur ->
        cur.copy(
          isBuffering = true,
          errorMessage = null,
        )
      }
      notifyServiceState()
      return
    }
    if (mp != null && isPlayerPrepared) {
      if (!requestAudioFocus()) {
        pendingUserIntent = PendingPlaybackIntent.NONE
        _uiState.update { cur ->
          cur.copy(
            isPlaying = false,
            isBuffering = false,
            loadingSurahId = null,
            loadingAyahId = null,
            errorMessage = "تعذر الحصول على أولوية الصوت من النظام.",
          )
        }
        notifyServiceState()
        return
      }
      pendingUserIntent = PendingPlaybackIntent.NONE
      registerNoisyReceiver()
      pausedByTransientFocusLoss = false
      val startResult = runCatching {
        applyVolumeToActivePlayer(currentVolumeFactor)
        mp.start()
        startTicker()
        _uiState.update { cur ->
          cur.copy(
            isPlaying = true,
            isBuffering = false,
            errorMessage = null,
          )
        }
        notifyServiceState()
      }
      if (startResult.isFailure) {
        reprepareCurrentSession()
      }
      return
    }
    pendingUserIntent = PendingPlaybackIntent.PLAY
    reprepareCurrentSession()
  }

  private fun reprepareCurrentSession() {
    val state = _uiState.value
    val perAyahSession = activePerAyahSession
    if (perAyahSession != null && state.isPerAyahLocalPlayback) {
      val reciter = state.reciters.firstOrNull { it.key == perAyahSession.reciterKey }
        ?: state.selectedReciter()
      if (reciter != null) {
        val resolved = PerAyahAudioStore.resolveAyahFromGlobalPositionMs(
          surahId = perAyahSession.surahId,
          globalPositionMs = state.currentPositionMs.coerceAtLeast(0L),
          ayahDurationsMs = perAyahSession.manifest.ayahDurationsMs,
        )
        val resumeAyah = resolved?.ayahId ?: perAyahSession.currentAyah
        val resumeOffsetMs = if (resolved?.ayahId == resumeAyah) resolved.offsetWithinAyahMs else 0L
        startPerAyahGaplessPlayback(
          reciter = reciter,
          manifest = perAyahSession.manifest,
          surahNameAr = state.activeSurahNameAr.ifBlank { resolveSurahNameAr(perAyahSession.surahId) },
          startAyah = resumeAyah,
          endAyah = perAyahSession.rangeEndAyah,
          initialOffsetWithinAyahMs = resumeOffsetMs,
          repeatTotal = perAyahSession.repeatTotal,
          isSingleAyah = perAyahSession.isSingleAyah,
          autoStart = true,
        )
        return
      }
    }

    when (val req = lastRetryRequest) {
      is RetryablePlayRequest.FullSurah -> {
        val resumePos = if (state.activeSurahId == req.surahId && state.currentPositionMs > 0L) {
          state.currentPositionMs
        } else {
          req.startPositionMs
        }
        playSurahFromPosition(req.surahId, req.surahNameAr, resumePos)
        return
      }
      is RetryablePlayRequest.FromAyah -> {
        playFromAyah(
          surahId = req.surahId,
          surahNameAr = req.surahNameAr,
          startAyah = req.startAyah,
          endAyah = req.endAyah,
          singleAyahOnly = req.singleAyahOnly,
          repeatCount = req.repeatCount,
        )
        return
      }
      null -> Unit
    }

    val activeSurahId = state.activeSurahId
    if (activeSurahId != null) {
      playSurahFromPosition(
        surahId = activeSurahId,
        surahNameAr = state.activeSurahNameAr.ifBlank { resolveSurahNameAr(activeSurahId) },
        startPositionMs = state.currentPositionMs.coerceAtLeast(0L),
      )
      return
    }

    _uiState.value = state.copy(
      isPlaying = false,
      isBuffering = false,
      loadingSurahId = null,
      loadingAyahId = null,
    )
    notifyServiceState()
  }

  fun seekTo(positionMs: Long) {
    val currentState = _uiState.value
    val perAyahSession = activePerAyahSession
    if (perAyahSession != null && currentState.isPerAyahLocalPlayback) {
      val resolved = PerAyahAudioStore.resolveAyahFromGlobalPositionMs(
        surahId = perAyahSession.surahId,
        globalPositionMs = positionMs,
        ayahDurationsMs = perAyahSession.manifest.ayahDurationsMs,
      ) ?: return
      val reciter = currentState.reciters.firstOrNull { it.key == perAyahSession.reciterKey }
        ?: currentState.selectedReciter() ?: return
      val targetEndAyah = if (!perAyahSession.isSingleAyah && perAyahSession.repeatTotal == 1) {
        maxOf(perAyahSession.rangeEndAyah, perAyahSession.manifest.expectedVerseCount)
      } else {
        perAyahSession.rangeEndAyah
      }
      val clampedAyah = resolved.ayahId.coerceIn(1, targetEndAyah)
      val clampedOffset = if (clampedAyah == resolved.ayahId) resolved.offsetWithinAyahMs else 0L
      val wasPlaying = currentState.isPlaying
      startPerAyahGaplessPlayback(
        reciter = reciter,
        manifest = perAyahSession.manifest,
        surahNameAr = currentState.activeSurahNameAr,
        startAyah = clampedAyah,
        endAyah = targetEndAyah,
        initialOffsetWithinAyahMs = clampedOffset,
        repeatTotal = perAyahSession.repeatTotal,
        isSingleAyah = perAyahSession.isSingleAyah,
        autoStart = wasPlaying,
      )
      return
    }

    val mp = mediaPlayer ?: return
    if (!isPlayerPrepared) return
    val clamped = positionMs.coerceIn(0L, currentState.durationMs.coerceAtLeast(0L))
    runCatching {
      pendingSeekTargetMs = clamped
      pendingSeekUntilMs = System.currentTimeMillis() + 1_200L
      PerAyahGaplessHelper.seekClosestSafe(mp, clamped)
      val synced = QuranAudioLogic.resolveSyncedAyahPosition(
        surahId = currentState.activeSurahId,
        timings = currentState.activeAyahTimings,
        positionMs = clamped,
      )
      _uiState.value = currentState.copy(
        currentPositionMs = clamped,
        activeAyahId = synced?.ayahId ?: currentState.activeAyahId,
        activeWordIndex = synced?.activeWordIndex,
        isRecitingBasmalah = synced?.isRecitingBasmalah ?: false,
      )
      lastNotifiedAyahId = _uiState.value.activeAyahId
      lastNotifiedBasmalah = _uiState.value.isRecitingBasmalah
      notifyServiceState()
      maybePersistLastListenSnapshot(force = true, overridePositionMs = clamped)
    }
  }

  fun seekRelative(deltaMs: Long) {
    val currentPos = _uiState.value.currentPositionMs
    val dur = _uiState.value.durationMs
    val target = if (dur > 0L) (currentPos + deltaMs).coerceIn(0L, dur) else (currentPos + deltaMs).coerceAtLeast(0L)
    seekTo(target)
  }

  // Phase ج: Real-time wall-clock Sleep Timer (always starts OFF every session)
  fun startSleepTimerMinutes(minutes: Int) {
    val clamped = minutes.coerceIn(QuranAudioLogic.MIN_SLEEP_MINUTES, QuranAudioLogic.MAX_SLEEP_MINUTES)
    val now = System.currentTimeMillis()
    val endEpoch = SleepTimerMath.computeEndEpochMs(now, clamped)
    currentSessionSleepExpired = false
    currentVolumeFactor = 1.0f
    applyVolumeToActivePlayer(1.0f)
    _uiState.value = _uiState.value.copy(
      sleepTimerEndEpochMs = endEpoch,
      sleepTimerUntilSurahEnd = false,
      sleepTimerRemainingSec = SleepTimerMath.remainingSeconds(endEpoch, now),
    )
    startSleepTimerLoop()
  }

  fun startSleepTimerUntilSurahEnd() {
    sleepTimerJob?.cancel()
    sleepTimerJob = null
    currentSessionSleepExpired = false
    currentVolumeFactor = 1.0f
    applyVolumeToActivePlayer(1.0f)
    _uiState.value = _uiState.value.copy(
      sleepTimerEndEpochMs = null,
      sleepTimerUntilSurahEnd = true,
      sleepTimerRemainingSec = 0,
    )
  }

  fun addSleepTimerMinutes(extraMinutes: Int = 5) {
    val currentEnd = _uiState.value.sleepTimerEndEpochMs ?: return
    val now = System.currentTimeMillis()
    val updatedEnd = SleepTimerMath.addMinutesToEndEpochMs(currentEnd, now, extraMinutes)
    currentVolumeFactor = 1.0f
    applyVolumeToActivePlayer(1.0f)
    _uiState.value = _uiState.value.copy(
      sleepTimerEndEpochMs = updatedEnd,
      sleepTimerRemainingSec = SleepTimerMath.remainingSeconds(updatedEnd, now),
    )
    if (sleepTimerJob?.isActive != true) {
      startSleepTimerLoop()
    }
  }

  fun cancelSleepTimer() {
    sleepTimerJob?.cancel()
    sleepTimerJob = null
    currentVolumeFactor = 1.0f
    applyVolumeToActivePlayer(1.0f)
    _uiState.value = _uiState.value.copy(
      sleepTimerEndEpochMs = null,
      sleepTimerUntilSurahEnd = false,
      sleepTimerRemainingSec = 0,
    )
  }

  private fun startSleepTimerLoop() {
    sleepTimerJob?.cancel()
    sleepTimerJob = scope.launch {
      while (isActive) {
        val endEpoch = _uiState.value.sleepTimerEndEpochMs ?: break
        val now = System.currentTimeMillis()
        val remMs = SleepTimerMath.remainingMs(endEpoch, now)
        if (remMs <= 0L) {
          triggerSleepTimerExpired()
          break
        }
        val remSec = SleepTimerMath.remainingSeconds(endEpoch, now)
        val fadeFactor = SleepTimerMath.fadeVolumeFactor(remMs)
        currentVolumeFactor = fadeFactor
        applyVolumeToActivePlayer(fadeFactor)
        _uiState.value = _uiState.value.copy(sleepTimerRemainingSec = remSec)
        val sleepMin = if (remSec > 0) (remSec + 59) / 60 else 0
        if (sleepMin != lastNotifiedSleepMinute) {
          lastNotifiedSleepMinute = sleepMin
          notifyServiceState()
        }
        delay(if (remMs <= QuranAudioLogic.SLEEP_FADE_DURATION_MS) 250L else 500L)
      }
    }
  }

  private fun triggerSleepTimerExpired() {
    currentSessionSleepExpired = true
    sleepTimerJob?.cancel()
    sleepTimerJob = null
    maybePersistLastListenSnapshot(force = true)
    stopPlayback(keepNotice = false, preserveSleepTimer = false, fromInternalTransition = true)
    currentVolumeFactor = 1.0f
    _uiState.value = _uiState.value.copy(
      sleepTimerEndEpochMs = null,
      sleepTimerUntilSurahEnd = false,
      sleepTimerRemainingSec = 0,
      statusNotice = "انتهى مؤقت النوم",
      errorMessage = null,
    )
    notifyServiceState()
    serviceBridge?.onRequestStopService()
  }

  fun stopPlayback(
    keepNotice: Boolean = false,
    preserveSleepTimer: Boolean = false,
    fromInternalTransition: Boolean = false,
  ) {
    if (!fromInternalTransition) {
      currentSessionStopByUser = true
      maybePersistLastListenSnapshot(force = true)
    }
    playbackGenerationGate.next()
    playbackJob?.cancel()
    playbackJob = null
    timingsFetchJob?.cancel()
    timingsFetchJob = null
    seekTimeoutJob?.cancel()
    seekTimeoutJob = null
    readSkipSignal?.cancel()
    readSkipSignal = null
    tickerJob?.cancel()
    tickerJob = null
    if (!preserveSleepTimer) {
      sleepTimerJob?.cancel()
      sleepTimerJob = null
      currentVolumeFactor = 1.0f
    }
    pausedByTransientFocusLoss = false
    pendingUserIntent = PendingPlaybackIntent.NONE
    lastSyncRejectionDetailAr = null
    activePerAyahSession = null
    activeTimingsReciterKey = ""
    releaseNextGaplessPlayer()
    releaseMediaPlayerOnly()
    releasePreloadedPlayer()
    abandonAudioFocus()
    unregisterNoisyReceiver()
    _uiState.value = _uiState.value.copy(
      isPlaying = false,
      isBuffering = false,
      isPlayingOffline = false,
      loadingSurahId = null,
      loadingAyahId = null,
      currentPositionMs = 0L,
      durationMs = 0L,
      activeAyahId = null,
      activeAyahTimings = emptyList(),
      activeWordIndex = null,
      isRecitingBasmalah = false,
      activeAyahRangeStart = null,
      activeAyahRangeEnd = null,
      isSingleAyahMode = false,
      activeAyahRepeatTotal = 1,
      activeAyahRepeatIndex = 1,
      memorization = MemorizationRuntimeState(),
      sleepTimerEndEpochMs = if (preserveSleepTimer) _uiState.value.sleepTimerEndEpochMs else null,
      sleepTimerUntilSurahEnd = if (preserveSleepTimer) _uiState.value.sleepTimerUntilSurahEnd else false,
      sleepTimerRemainingSec = if (preserveSleepTimer) _uiState.value.sleepTimerRemainingSec else 0,
      statusNotice = if (keepNotice) _uiState.value.statusNotice else null,
      errorMessage = null,
      canRetryLastPlayback = false,
      syncUnavailableReason = null,
      isPerAyahLocalPlayback = false,
    )
    lastNotifiedAyahId = null
    lastNotifiedBasmalah = false
    if (!preserveSleepTimer) {
      lastNotifiedSleepMinute = -1
    }
    if (!fromInternalTransition) {
      notifyServiceState()
      serviceBridge?.onRequestStopService()
    }
  }

  /**
   * Stops playback immediately and releases all player resources when the app task is swiped away
   * from Recents. Persists last listen position first so the user keeps their place.
   */
  fun stopAndReleaseForTaskRemoval() {
    persistLastListenNow()
    currentSessionStopByUser = true
    stopPlayback(keepNotice = false, preserveSleepTimer = false, fromInternalTransition = true)
    serviceBridge = null
  }

  fun refreshPlaybackPositionNow() {
    val mp = mediaPlayer ?: return
    if (!isPlayerPrepared) return
    val currentState = _uiState.value
    val reportedPos = runCatching { mp.currentPosition.toLong().coerceAtLeast(0L) }.getOrDefault(currentState.currentPositionMs)
    val nowMs = System.currentTimeMillis()
    val pos = if (
      QuranAudioLogic.shouldIgnorePreSeekPosition(
        reportedPosMs = reportedPos,
        pendingTargetMs = pendingSeekTargetMs,
        pendingUntilMs = pendingSeekUntilMs,
        nowMs = nowMs,
      )
    ) {
      pendingSeekTargetMs
    } else {
      pendingSeekTargetMs = -1L
      pendingSeekUntilMs = 0L
      reportedPos
    }
    val dur = runCatching { mp.duration.toLong().coerceAtLeast(0L) }.getOrDefault(currentState.durationMs)
    val synced = QuranAudioLogic.resolveSyncedAyahPosition(
      surahId = currentState.activeSurahId,
      timings = currentState.activeAyahTimings,
      positionMs = pos,
    )
    _uiState.value = currentState.copy(
      currentPositionMs = pos,
      durationMs = if (dur > 0L) dur else currentState.durationMs,
      activeAyahId = synced?.ayahId ?: currentState.activeAyahId,
      activeWordIndex = synced?.activeWordIndex,
      isRecitingBasmalah = synced?.isRecitingBasmalah ?: false,
    )
  }

  private fun startTicker() {
    tickerJob?.cancel()
    tickerJob = scope.launch {
      var lastPosEmitMs = 0L
      while (isActive) {
        val mp = mediaPlayer
        if (mp != null && isPlayerPrepared) {
          val currentState = _uiState.value
          val perAyahSession = activePerAyahSession
          val rawPos = runCatching { mp.currentPosition.toLong().coerceAtLeast(0L) }.getOrDefault(0L)
          val pos: Long
          val dur: Long
          val newAyah: Int?
          val newWord: Int?
          val newBasmalah: Boolean

          val nowMs = System.currentTimeMillis()
          if (perAyahSession != null && currentState.isPerAyahLocalPlayback) {
            pos = PerAyahAudioStore.computeGlobalPositionMs(
              ayahId = perAyahSession.currentAyah,
              offsetWithinAyahMs = rawPos,
              ayahDurationsMs = perAyahSession.manifest.ayahDurationsMs,
            )
            dur = perAyahSession.manifest.totalDurationMs
            newAyah = perAyahSession.currentAyah
            newWord = null
            newBasmalah = false
          } else {
            pos = if (
              QuranAudioLogic.shouldIgnorePreSeekPosition(
                reportedPosMs = rawPos,
                pendingTargetMs = pendingSeekTargetMs,
                pendingUntilMs = pendingSeekUntilMs,
                nowMs = nowMs,
              )
            ) {
              pendingSeekTargetMs
            } else {
              pendingSeekTargetMs = -1L
              pendingSeekUntilMs = 0L
              rawPos
            }
            val reportedDur = runCatching { mp.duration.toLong().coerceAtLeast(0L) }.getOrDefault(currentState.durationMs)
            dur = if (reportedDur > 0L) reportedDur else currentState.durationMs
            val synced = QuranAudioLogic.resolveSyncedAyahPosition(
              surahId = currentState.activeSurahId,
              timings = currentState.activeAyahTimings,
              positionMs = pos,
            )
            newAyah = synced?.ayahId ?: currentState.activeAyahId
            newWord = synced?.activeWordIndex
            newBasmalah = synced?.isRecitingBasmalah ?: false
          }

          val syncChanged = newAyah != currentState.activeAyahId ||
            newWord != currentState.activeWordIndex ||
            newBasmalah != currentState.isRecitingBasmalah
          // Emit immediately on ayah/word/basmalah change (≤ 50ms media-clock poll -> meets 150ms SLA at 2x!),
          // and throttle position-bar-only emissions to >= 180ms to avoid root recomposition flicker.
          if (syncChanged || nowMs - lastPosEmitMs >= 180L) {
            lastPosEmitMs = nowMs
            val updatedState = currentState.copy(
              currentPositionMs = pos,
              durationMs = dur,
              activeAyahId = newAyah,
              activeWordIndex = newWord,
              isRecitingBasmalah = newBasmalah,
            )
            _uiState.value = updatedState

            val sleepMin = if (updatedState.sleepTimerRemainingSec > 0) {
              (updatedState.sleepTimerRemainingSec + 59) / 60
            } else {
              0
            }
            if (newAyah != lastNotifiedAyahId || newBasmalah != lastNotifiedBasmalah || sleepMin != lastNotifiedSleepMinute) {
              lastNotifiedAyahId = newAyah
              lastNotifiedBasmalah = newBasmalah
              lastNotifiedSleepMinute = sleepMin
              notifyServiceState()
            }
          }

          maybePersistLastListenSnapshot(force = false, overridePositionMs = pos, overrideDurationMs = dur)
        }
        delay(50L)
      }
    }
  }

  private fun maybePersistLastListenSnapshot(
    force: Boolean,
    overridePositionMs: Long? = null,
    overrideDurationMs: Long? = null,
  ) {
    val state = _uiState.value
    val surahId = state.activeSurahId ?: return
    val surahName = state.activeSurahNameAr
    if (surahId !in 1..114 || surahName.isBlank()) return
    val now = System.currentTimeMillis()
    if (!force && now - lastPositionSavedAtMs < 4_000L) return
    lastPositionSavedAtMs = now
    val snapshot = LastListenSnapshot(
      surahId = surahId,
      surahNameAr = surahName,
      reciterKey = state.selectedReciterKey,
      reciterName = state.activeReciterName.ifBlank { state.selectedReciter()?.reciterName.orEmpty() },
      positionMs = (overridePositionMs ?: state.currentPositionMs).coerceAtLeast(0L),
      durationMs = (overrideDurationMs ?: state.durationMs).coerceAtLeast(0L),
      ayahId = state.activeAyahId,
      updatedAtMillis = now,
    )
    if (
      !QuranAudioLogic.shouldSavePositionOnServiceStop(
        surahId = surahId,
        surahNameAr = surahName,
        positionMs = (overridePositionMs ?: state.currentPositionMs).coerceAtLeast(0L),
      )
    ) {
      return
    }
    if (!QuranAudioLogic.isValidLastListenSnapshot(snapshot)) return
    _uiState.value = state.copy(lastListenSnapshot = snapshot)
    scope.launch(Dispatchers.IO + NonCancellable) {
      repository.saveLastListenSnapshot(snapshot)
    }
  }

  private fun requestAudioFocus(): Boolean {
    val am = audioManager ?: return true
    return try {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val req = focusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
          .setAudioAttributes(
            AudioAttributes.Builder()
              .setUsage(AudioAttributes.USAGE_MEDIA)
              .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
              .build(),
          )
          .setOnAudioFocusChangeListener(audioFocusChangeListener)
          .build()
          .also { focusRequest = it }
        am.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
      } else {
        @Suppress("DEPRECATION")
        am.requestAudioFocus(
          audioFocusChangeListener,
          AudioManager.STREAM_MUSIC,
          AudioManager.AUDIOFOCUS_GAIN,
        ) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
      }
    } catch (_: Exception) {
      true
    }
  }

  private fun abandonAudioFocus() {
    val am = audioManager ?: return
    runCatching {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        focusRequest?.let { am.abandonAudioFocusRequest(it) }
      } else {
        @Suppress("DEPRECATION")
        am.abandonAudioFocus(audioFocusChangeListener)
      }
    }
  }

  private fun registerNoisyReceiver() {
    if (noisyReceiverRegistered) return
    runCatching {
      val filter = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        application.registerReceiver(becomingNoisyReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
      } else {
        application.registerReceiver(becomingNoisyReceiver, filter)
      }
      noisyReceiverRegistered = true
    }
  }

  private fun unregisterNoisyReceiver() {
    if (!noisyReceiverRegistered) return
    runCatching {
      application.unregisterReceiver(becomingNoisyReceiver)
    }
    noisyReceiverRegistered = false
  }

  private fun notifyServiceState() {
    val state = _uiState.value
    val shouldStayAlive = QuranAudioLogic.shouldKeepServiceAlive(
      isPlaying = state.isPlaying,
      isBuffering = state.isBuffering,
      hasPreparedSession = isPlayerPrepared && state.activeSurahId != null,
      sleepTimerExpired = currentSessionSleepExpired,
      stoppedByUser = currentSessionStopByUser,
      playlistFinished = currentSessionPlaylistFinished,
    )
    val bridge = serviceBridge
    if (shouldStayAlive) {
      if (bridge != null) {
        bridge.onPlaybackStateChanged(state)
      } else {
        runCatching {
          val intent = Intent(application, QuranPlaybackService::class.java).apply {
            action = QuranPlaybackService.ACTION_START_OR_UPDATE
          }
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            application.startForegroundService(intent)
          } else {
            application.startService(intent)
          }
        }
      }
    } else {
      bridge?.onRequestStopService()
    }
  }

  private fun applySpeedToActivePlayer(speed: Float) {
    val mp = mediaPlayer ?: return
    if (!isPlayerPrepared) return
    applySpeed(mp, speed)
  }

  private fun applySpeed(mp: MediaPlayer, speed: Float) {
    runCatching {
      val wasPlaying = mp.isPlaying
      mp.playbackParams = mp.playbackParams.setSpeed(speed.coerceIn(0.75f, 1.5f))
      if (!wasPlaying && mp.isPlaying) {
        mp.pause()
      }
    }
  }

  private fun applyVolumeToActivePlayer(volume: Float) {
    val clamped = volume.coerceIn(0f, 1f)
    runCatching {
      mediaPlayer?.setVolume(clamped, clamped)
    }
  }

  private fun releaseMediaPlayerOnly() {
    isPlayerPrepared = false
    pendingSeekTargetMs = -1L
    pendingSeekUntilMs = 0L
    mediaPlayer?.let { mp ->
      runCatching { if (mp.isPlaying) mp.stop() }
      runCatching { mp.reset() }
      runCatching { mp.release() }
    }
    mediaPlayer = null
  }

  // Offline mode & Full-Quran Download controls (v2.7.0)
  fun setOfflineModeEnabled(enabled: Boolean) {
    _uiState.value = _uiState.value.copy(
      offlineModeEnabled = enabled,
      statusNotice = if (enabled) {
        "تم تفعيل وضع عدم الاتصال — سيتم تشغيل السور المحمّلة فقط دون أي استهلاك إنترنت."
      } else {
        "تم تعطيل وضع عدم الاتصال."
      },
      errorMessage = null,
    )
    if (enabled) {
      backfillJob?.cancel()
      backfillJob = null
      _timingsBackfillState.value = TimingsBackfillState(
        isRunning = false,
        messageAr = "عطّل وضع عدم الاتصال مؤقتًا ليتم تجهيزها",
      )
    }
    scope.launch(Dispatchers.IO) {
      repository.saveOfflineModeEnabled(enabled)
      if (!enabled) {
        maybeStartAutoTimingsBackfill()
      }
    }
  }

  fun isAudioNetworkAvailable(): Boolean = repository.isNetworkAvailable()

  fun refreshTimingsReadiness() {
    scope.launch(Dispatchers.IO) {
      refreshTimingsReadinessInternal(_downloadedAudios.value)
    }
  }

  private suspend fun refreshTimingsReadinessInternal(downloads: List<DownloadedSurahAudio>) {
    _timingsReadyCountByReciter.value = repository.countReadyTimingsByReciter(downloads)
    val allReciterKeys = (downloads.map { it.reciterKey } + _uiState.value.selectedReciterKey)
      .filter { it.isNotBlank() }
      .toSet()
    _perAyahReadyByReciter.value = repository.getPerAyahReadyByReciter(allReciterKeys)
  }

  // =========================================================================
  // v2.13.0: Gapless per-ayah local playback, diagnostics & exact re-download
  // =========================================================================

  private fun releaseNextGaplessPlayer() {
    nextGaplessAyahId = null
    nextGaplessPlayer?.let { mp ->
      runCatching { mp.reset() }
      runCatching { mp.release() }
    }
    nextGaplessPlayer = null
  }

  private fun resolveNextAyahInSession(session: PerAyahSessionState): Pair<Int, Int>? {
    if (session.currentAyah < session.rangeEndAyah) {
      return (session.currentAyah + 1) to session.repeatIndex
    }
    val canRepeat = session.repeatTotal == QuranAudioLogic.REPEAT_INFINITE || session.repeatIndex < session.repeatTotal
    if (canRepeat) {
      return session.rangeStartAyah to (session.repeatIndex + 1)
    }
    return null
  }

  private fun startPerAyahGaplessPlayback(
    reciter: QuranReciterMoshaf,
    manifest: PerAyahSurahManifest,
    surahNameAr: String,
    startAyah: Int,
    endAyah: Int,
    initialOffsetWithinAyahMs: Long,
    repeatTotal: Int,
    isSingleAyah: Boolean,
    autoStart: Boolean = true,
    expectedGeneration: Long = playbackGenerationGate.current(),
  ) {
    if (!playbackGenerationGate.isCurrent(expectedGeneration)) return
    releaseNextGaplessPlayer()
    releaseMediaPlayerOnly()
    releasePreloadedPlayer()

    val safeStart = startAyah.coerceIn(1, manifest.expectedVerseCount)
    val safeEnd = endAyah.coerceIn(safeStart, manifest.expectedVerseCount)
    val session = PerAyahSessionState(
      reciterKey = reciter.key,
      surahId = manifest.surahId,
      manifest = manifest,
      currentAyah = safeStart,
      rangeStartAyah = safeStart,
      rangeEndAyah = safeEnd,
      repeatTotal = repeatTotal,
      repeatIndex = 1,
      isSingleAyah = isSingleAyah,
    )
    activePerAyahSession = session
    activeTimingsReciterKey = ""

    if (!requestAudioFocus()) {
      _uiState.value = _uiState.value.copy(
        isBuffering = false,
        isPlaying = false,
        loadingSurahId = null,
        loadingAyahId = null,
        errorMessage = "تعذر الحصول على أولوية الصوت من النظام.",
      )
      notifyServiceState()
      return
    }
    registerNoisyReceiver()

    val startFile = repository.getPerAyahFile(reciter.key, manifest.surahId, safeStart)
    try {
      val currentMp = PerAyahGaplessHelper.buildLocalPlayer(
        file = startFile,
        speed = _uiState.value.playbackSpeed,
        volume = currentVolumeFactor,
      )
      if (!playbackGenerationGate.isCurrent(expectedGeneration)) {
        runCatching { currentMp.release() }
        return
      }
      if (initialOffsetWithinAyahMs > 0L) {
        PerAyahGaplessHelper.seekClosestSafe(currentMp, initialOffsetWithinAyahMs)
      }
      mediaPlayer = currentMp
      isPlayerPrepared = true
      attachPerAyahCompletionAndChainNext(currentMp, session)
      val intent = pendingUserIntent
      pendingUserIntent = PendingPlaybackIntent.NONE
      val effectiveAutoStart = autoStart && intent != PendingPlaybackIntent.PAUSE
      if (effectiveAutoStart) currentMp.start()

      val globalPos = PerAyahAudioStore.computeGlobalPositionMs(
        ayahId = safeStart,
        offsetWithinAyahMs = initialOffsetWithinAyahMs,
        ayahDurationsMs = manifest.ayahDurationsMs,
      )
      _uiState.update { cur ->
        cur.copy(
          activeSurahId = manifest.surahId,
          activeSurahNameAr = surahNameAr,
          activeReciterName = reciter.reciterName,
          activeRiwayahName = reciter.riwayahName,
          activeQualityLabel = "مزامنة دقيقة • محلي",
          isPlayingOffline = true,
          isPerAyahLocalPlayback = true,
          syncUnavailableReason = null,
          isBuffering = false,
          isPlaying = effectiveAutoStart,
          loadingSurahId = null,
          loadingAyahId = null,
          durationMs = manifest.totalDurationMs,
          currentPositionMs = globalPos,
          activeAyahId = safeStart,
          activeWordIndex = null,
          isRecitingBasmalah = false,
          activeAyahTimings = emptyList(),
          activeAyahRangeStart = if (safeStart > 1 || safeEnd < manifest.expectedVerseCount) safeStart else null,
          activeAyahRangeEnd = if (safeStart > 1 || safeEnd < manifest.expectedVerseCount) safeEnd else null,
          activeAyahRepeatTotal = repeatTotal,
          activeAyahRepeatIndex = 1,
          isSingleAyahMode = isSingleAyah,
          errorMessage = null,
          missingAyahTimingPrompt = null,
          canRetryLastPlayback = false,
        )
      }
      lastNotifiedAyahId = safeStart
      lastNotifiedBasmalah = false
      notifyServiceState()
      maybePersistLastListenSnapshot(force = true, overridePositionMs = globalPos, overrideDurationMs = manifest.totalDurationMs)
      if (effectiveAutoStart) startTicker()
    } catch (_: Exception) {
      activePerAyahSession = null
      releaseNextGaplessPlayer()
      releaseMediaPlayerOnly()
      _uiState.value = _uiState.value.copy(
        isBuffering = false,
        isPlaying = false,
        loadingSurahId = null,
        loadingAyahId = null,
        errorMessage = "تعذر تشغيل ملفات الآيات المحلية.",
      )
      notifyServiceState()
    }
  }

  private fun attachPerAyahCompletionAndChainNext(currentMp: MediaPlayer, session: PerAyahSessionState) {
    val nextPair = resolveNextAyahInSession(session)
    if (nextPair != null) {
      val (nextAyah, _) = nextPair
      val nextFile = repository.getPerAyahFile(session.reciterKey, session.surahId, nextAyah)
      if (nextFile.isFile) {
        runCatching {
          val nextMp = PerAyahGaplessHelper.buildLocalPlayer(
            file = nextFile,
            speed = _uiState.value.playbackSpeed,
            volume = currentVolumeFactor,
          )
          currentMp.setNextMediaPlayer(nextMp)
          nextGaplessPlayer = nextMp
          nextGaplessAyahId = nextAyah
        }
      }
    }

    currentMp.setOnCompletionListener { finishedMp ->
      val active = activePerAyahSession ?: return@setOnCompletionListener
      if (currentSessionSleepExpired || currentSessionStopByUser) {
        releaseNextGaplessPlayer()
        return@setOnCompletionListener
      }
      val upcoming = resolveNextAyahInSession(active)
      if (upcoming == null) {
        activePerAyahSession = null
        releaseNextGaplessPlayer()
        tickerJob?.cancel()
        releaseMediaPlayerOnly()
        handleFullSurahCompleted()
        return@setOnCompletionListener
      }

      val (nextAyah, nextRepeatIndex) = upcoming
      val updatedSession = active.copy(currentAyah = nextAyah, repeatIndex = nextRepeatIndex)
      activePerAyahSession = updatedSession

      val chained = nextGaplessPlayer?.takeIf { nextGaplessAyahId == nextAyah }
      runCatching { finishedMp.release() }
      nextGaplessPlayer = null
      nextGaplessAyahId = null

      val activePlayer = if (chained != null) {
        PerAyahGaplessHelper.applySpeedSafe(chained, _uiState.value.playbackSpeed)
        chained
      } else {
        val fallbackFile = repository.getPerAyahFile(active.reciterKey, active.surahId, nextAyah)
        runCatching {
          PerAyahGaplessHelper.buildLocalPlayer(
            file = fallbackFile,
            speed = _uiState.value.playbackSpeed,
            volume = currentVolumeFactor,
          ).also { it.start() }
        }.getOrNull()
      }

      if (activePlayer == null) {
        activePerAyahSession = null
        _uiState.value = _uiState.value.copy(
          isPlaying = false,
          errorMessage = "تعذر الانتقال إلى الآية ${toArabicIndicDigits(nextAyah)}.",
        )
        notifyServiceState()
        return@setOnCompletionListener
      }

      mediaPlayer = activePlayer
      isPlayerPrepared = true
      attachPerAyahCompletionAndChainNext(activePlayer, updatedSession)

      val globalPos = PerAyahAudioStore.computeGlobalPositionMs(nextAyah, 0L, active.manifest.ayahDurationsMs)
      _uiState.value = _uiState.value.copy(
        activeAyahId = nextAyah,
        activeAyahRepeatIndex = nextRepeatIndex,
        currentPositionMs = globalPos,
        durationMs = active.manifest.totalDurationMs,
        isPlaying = true,
      )
      lastNotifiedAyahId = nextAyah
      notifyServiceState()
    }
  }

  fun runSyncAccuracyDiagnostic(reciterKey: String, surahId: Int, surahNameAr: String) {
    if (_isRunningSyncDiagnostic.value) return
    _isRunningSyncDiagnostic.value = true
    _syncDiagnosticProgress.value = "جارٍ بدء الفحص…"
    _syncReport.value = null
    scope.launch {
      try {
        val reciter = _uiState.value.reciters.firstOrNull { it.key == reciterKey }
        val reciterName = reciter?.reciterName
          ?: _downloadedAudios.value.firstOrNull { it.reciterKey == reciterKey }?.reciterName
          ?: reciterKey
        val perAyahManifest = repository.getPerAyahManifest(reciterKey, surahId)
        val perAyahFirstFile = perAyahManifest?.let { repository.getPerAyahFile(reciterKey, surahId, 1) }
        val fullFile = repository.getLocalFullSurahFile(reciterKey, surahId)
        val timings = if (reciter != null) {
          (repository.loadLocalTimingsForReciter(reciter, surahId) as? TimingLoadResult.Ready)?.data?.entries.orEmpty()
        } else {
          emptyList()
        }
        val report = SyncDiagnosticsRunner.runDiagnostic(
          surahId = surahId,
          surahNameAr = surahNameAr,
          reciterName = reciterName,
          localFullSurahFile = fullFile,
          perAyahManifest = perAyahManifest,
          perAyahFirstFile = perAyahFirstFile,
          timings = timings,
          onProgress = { msg -> _syncDiagnosticProgress.value = msg },
        )
        _syncReport.value = report
      } finally {
        _isRunningSyncDiagnostic.value = false
        _syncDiagnosticProgress.value = null
      }
    }
  }

  fun estimatePerAyahRedownloadSize(reciterKey: String, onResult: (Long) -> Unit) {
    val reciter = _uiState.value.reciters.firstOrNull { it.key == reciterKey } ?: run {
      onResult(0L)
      return
    }
    _perAyahDownloadState.value = _perAyahDownloadState.value.copy(isEstimating = true, reciterKey = reciterKey)
    scope.launch {
      val bytes = repository.estimatePerAyahFullQuranBytes(
        reciter = reciter,
        requestedTier = _uiState.value.selectedQualityTier,
        surahSummaries = surahSummariesProvider(),
      )
      _perAyahDownloadState.value = _perAyahDownloadState.value.copy(
        isEstimating = false,
        estimatedTotalBytes = bytes,
      )
      onResult(bytes)
    }
  }

  fun startPerAyahRedownloadForReciter(reciterKey: String) {
    val reciter = _uiState.value.reciters.firstOrNull { it.key == reciterKey } ?: return
    if (_uiState.value.offlineModeEnabled) {
      _perAyahDownloadState.value = com.example.model.PerAyahDownloadState(
        isRunning = false,
        messageAr = "عطّل وضع عدم الاتصال أولًا لتنزيل ملفات المزامنة الدقيقة.",
      )
      return
    }
    if (!repository.supportsPerAyahDownload(reciter)) {
      _perAyahDownloadState.value = com.example.model.PerAyahDownloadState(
        isRunning = false,
        messageAr = SyncDiagnosticsLogic.UNAVAILABLE_SYNC_MESSAGE_AR,
      )
      return
    }
    perAyahDownloadJob?.cancel()
    perAyahDownloadJob = scope.launch(Dispatchers.IO) {
      val downloadedIds = _downloadedAudios.value
        .filter { it.reciterKey == reciterKey }
        .map { it.surahId }
        .distinct()
        .sorted()
      val targets = if (downloadedIds.isNotEmpty()) downloadedIds else (1..114).toList()
      var completed = 0
      _perAyahDownloadState.value = com.example.model.PerAyahDownloadState(
        isRunning = true,
        reciterKey = reciter.key,
        reciterName = reciter.reciterName,
        completedSurahs = 0,
        totalSurahs = targets.size,
        messageAr = "جارٍ التنزيل بمزامنة دقيقة (ملف لكل آية)…",
      )
      val summaries = surahSummariesProvider()
      try {
        for (surahId in targets) {
          if (_uiState.value.offlineModeEnabled || !repository.isNetworkAvailable()) {
            _perAyahDownloadState.value = _perAyahDownloadState.value.copy(
              isRunning = false,
              completedSurahs = completed,
              messageAr = "توقف التنزيل. يمكنك استئنافه لاحقًا دون فقدان ما اكتمل.",
            )
            return@launch
          }
          val res = repository.downloadSurahPerAyah(
            reciter = reciter,
            surahId = surahId,
            requestedTier = _uiState.value.selectedQualityTier,
            surahSummaries = summaries,
            onAyahProgress = { done, total ->
              _perAyahDownloadState.value = _perAyahDownloadState.value.copy(
                currentSurahId = surahId,
                currentAyah = done,
                currentSurahTotalAyahs = total,
                completedSurahs = completed,
              )
            },
          )
          if (res.isSuccess) {
            completed++
            refreshTimingsReadinessInternal(_downloadedAudios.value)
          }
        }
        _perAyahDownloadState.value = _perAyahDownloadState.value.copy(
          isRunning = false,
          completedSurahs = completed,
          messageAr = "اكتمل تنزيل ${toArabicIndicDigits(completed)} من ${toArabicIndicDigits(targets.size)} سورة بمزامنة دقيقة.",
        )
      } catch (ce: CancellationException) {
        _perAyahDownloadState.value = _perAyahDownloadState.value.copy(isRunning = false)
        throw ce
      }
    }
  }

  fun cancelPerAyahRedownload() {
    perAyahDownloadJob?.cancel()
    perAyahDownloadJob = null
    _perAyahDownloadState.value = _perAyahDownloadState.value.copy(
      isRunning = false,
      messageAr = "تم إيقاف التنزيل مؤقتًا (الملفات المكتملة محفوظة).",
    )
  }

  fun maybeStartAutoTimingsBackfill() {
    if (_uiState.value.offlineModeEnabled) return
    if (backfillJob?.isActive == true) return
    if (_downloadedAudios.value.isEmpty() || _uiState.value.reciters.isEmpty()) return
    startTimingsBackfillInternal(manualTrigger = false)
  }

  fun startTimingsBackfillNow() {
    if (_uiState.value.offlineModeEnabled) {
      _timingsBackfillState.value = TimingsBackfillState(
        isRunning = false,
        messageAr = "عطّل وضع عدم الاتصال مؤقتًا ليتم تجهيزها",
      )
      return
    }
    if (!repository.isNetworkAvailable()) {
      _timingsBackfillState.value = TimingsBackfillState(
        isRunning = false,
        messageAr = "لا يوجد اتصال بالإنترنت حاليًا. سيتم تجهيز المواضع عند توفر الاتصال.",
      )
      return
    }
    if (backfillJob?.isActive == true) return
    startTimingsBackfillInternal(manualTrigger = true)
  }

  private fun startTimingsBackfillInternal(manualTrigger: Boolean) {
    backfillJob?.cancel()
    backfillJob = scope.launch(Dispatchers.IO) {
      if (_uiState.value.offlineModeEnabled || !repository.isNetworkAvailable()) return@launch
      val downloads = _downloadedAudios.value
      val recitersByKey = _uiState.value.reciters.associateBy { it.key }
      val downloadedByReciter = downloads
        .filter { it.reciterKey in recitersByKey }
        .groupBy({ it.reciterKey }, { it.surahId })
        .mapValues { it.value.toSet() }

      val targets = AyahTimingsStore.findMissingBackfillTargets(
        downloadedByReciter = downloadedByReciter,
        offlineModeEnabled = _uiState.value.offlineModeEnabled,
        isNetworkAvailable = repository.isNetworkAvailable(),
        hasValidTimings = { key, surahId -> repository.hasValidLocalTimings(key, surahId) },
      )
      if (targets.isEmpty()) {
        refreshTimingsReadinessInternal(downloads)
        if (manualTrigger) {
          _timingsBackfillState.value = TimingsBackfillState(
            isRunning = false,
            messageAr = "جميع مواضع الآيات للسور المحمّلة جاهزة محليًا.",
          )
        }
        return@launch
      }

      var completed = 0
      var failed = 0
      var unavailable = 0
      _timingsBackfillState.value = TimingsBackfillState(
        isRunning = true,
        totalCount = targets.size,
        messageAr = "جارٍ تجهيز مواضع الآيات في الخلفية…",
      )

      try {
        for ((reciterKey, surahId) in targets) {
          if (_uiState.value.offlineModeEnabled || !repository.isNetworkAvailable()) {
            _timingsBackfillState.value = TimingsBackfillState(
              isRunning = false,
              completedCount = completed,
              totalCount = targets.size,
              failedCount = failed,
              unavailableCount = unavailable,
              messageAr = if (_uiState.value.offlineModeEnabled) {
                "توقف التجهيز لتفعيل وضع عدم الاتصال."
              } else {
                "توقف التجهيز لانقطاع الإنترنت وسيُستكمل تلقائيًا عند عودته."
              },
            )
            return@launch
          }
          val reciter = recitersByKey[reciterKey] ?: continue
          _timingsBackfillState.value = _timingsBackfillState.value.copy(
            currentReciterKey = reciterKey,
            currentSurahId = surahId,
            completedCount = completed,
          )

          var result = repository.fetchAndStoreTimingsForReciter(reciter, surahId, readTimeoutMs = 10_000)
          if (result is com.example.data.TimingFetchResult.NetworkOrError &&
            !_uiState.value.offlineModeEnabled &&
            repository.isNetworkAvailable()
          ) {
            delay(800L)
            result = repository.fetchAndStoreTimingsForReciter(reciter, surahId, readTimeoutMs = 10_000)
          }

          when (result) {
            is com.example.data.TimingFetchResult.Success -> {
              completed++
              refreshTimingsReadinessInternal(_downloadedAudios.value)
            }
            is com.example.data.TimingFetchResult.SourceUnavailable -> {
              unavailable++
            }
            is com.example.data.TimingFetchResult.NetworkOrError -> {
              failed++
            }
          }
          delay(120L)
        }
        refreshTimingsReadinessInternal(_downloadedAudios.value)
        _timingsBackfillState.value = TimingsBackfillState(
          isRunning = false,
          completedCount = completed,
          totalCount = targets.size,
          failedCount = failed,
          unavailableCount = unavailable,
          messageAr = buildString {
            append("تم تجهيز ")
            append(toArabicIndicDigits(completed))
            append(" سورة")
            if (unavailable > 0) {
              append(" • غير متوفر لدى المصدر: ")
              append(toArabicIndicDigits(unavailable))
            }
            if (failed > 0) {
              append(" • تعذر: ")
              append(toArabicIndicDigits(failed))
            }
          },
        )
      } catch (ce: CancellationException) {
        _timingsBackfillState.value = _timingsBackfillState.value.copy(isRunning = false)
        throw ce
      }
    }
  }

  fun setFullDownloadWifiOnly(wifiOnly: Boolean) {
    _uiState.value = _uiState.value.copy(fullDownloadWifiOnly = wifiOnly)
    scope.launch(Dispatchers.IO) {
      repository.saveFullDownloadWifiOnly(wifiOnly)
    }
  }

  fun showOfflineNotDownloadedMessage() {
    _uiState.value = _uiState.value.copy(
      errorMessage = OFFLINE_NOT_DOWNLOADED_MSG,
      canRetryLastPlayback = false,
    )
  }

  fun openFullQuranDownloadReciterPicker() {
    clearFullQuranDownloadEstimate()
    _showFullDownloadReciterPicker.value = true
  }

  fun closeFullQuranDownloadReciterPicker() {
    _showFullDownloadReciterPicker.value = false
  }

  fun selectReciterForFullQuranDownload(reciter: QuranReciterMoshaf) {
    _showFullDownloadReciterPicker.value = false
    val initialTier = _uiState.value.selectedQualityTier
    _selectedFullDownloadReciter.value = reciter
    _selectedFullDownloadQuality.value = initialTier
    prepareFullQuranDownloadEstimate(reciter = reciter, qualityTier = initialTier)
  }

  fun backToFullQuranDownloadReciterPicker() {
    clearFullQuranDownloadEstimate()
    _showFullDownloadReciterPicker.value = true
  }

  fun selectQualityForFullQuranDownload(qualityTier: AudioQualityTier) {
    val reciter = _selectedFullDownloadReciter.value ?: _uiState.value.selectedReciter() ?: return
    if (_selectedFullDownloadQuality.value == qualityTier) return
    _selectedFullDownloadReciter.value = reciter
    _selectedFullDownloadQuality.value = qualityTier
    prepareFullQuranDownloadEstimate(reciter = reciter, qualityTier = qualityTier)
  }

  fun prepareFullQuranDownloadEstimate() {
    val state = _uiState.value
    val reciter = state.selectedReciter() ?: run {
      _uiState.value = state.copy(errorMessage = "يرجى اختيار قارئ أولًا.")
      return
    }
    _selectedFullDownloadReciter.value = reciter
    _selectedFullDownloadQuality.value = state.selectedQualityTier
    prepareFullQuranDownloadEstimate(reciter = reciter, qualityTier = state.selectedQualityTier)
  }

  private fun prepareFullQuranDownloadEstimate(
    reciter: QuranReciterMoshaf,
    qualityTier: AudioQualityTier,
  ) {
    estimateJob?.cancel()
    val allIds = (1..114).toList()
    val remaining = QuranDownloadLogic.computeRemainingSurahIds(allIds, reciter, _downloadedAudios.value)
    val initialFree = repository.getAvailableFreeSpaceBytes()
    _fullDownloadEstimate.value = com.example.model.FullDownloadEstimate(
      reciterKey = reciter.key,
      remainingSurahIds = remaining,
      knownTotalBytes = 0L,
      unknownSizeCount = 0,
      probedCount = 0,
      totalToProbe = remaining.size,
      availableFreeBytes = initialFree,
      isComplete = remaining.isEmpty(),
    )
    if (remaining.isEmpty()) {
      _isEstimatingDownloadSize.value = false
      return
    }
    _isEstimatingDownloadSize.value = true
    estimateJob = scope.launch {
      val result = repository.estimateRemainingDownloadSize(
        reciter = reciter,
        remainingSurahIds = remaining,
        requestedTier = qualityTier,
        onProgress = { probed, total, knownBytes, unknownCount ->
          _fullDownloadEstimate.value = com.example.model.FullDownloadEstimate(
            reciterKey = reciter.key,
            remainingSurahIds = remaining,
            knownTotalBytes = knownBytes,
            unknownSizeCount = unknownCount,
            probedCount = probed,
            totalToProbe = total,
            availableFreeBytes = repository.getAvailableFreeSpaceBytes(),
            isComplete = false,
          )
        },
      )
      _fullDownloadEstimate.value = result
      _isEstimatingDownloadSize.value = false
    }
  }

  fun clearFullQuranDownloadEstimate() {
    estimateJob?.cancel()
    estimateJob = null
    _isEstimatingDownloadSize.value = false
    _fullDownloadEstimate.value = null
    _selectedFullDownloadReciter.value = null
    _selectedFullDownloadQuality.value = null
  }

  fun confirmStartFullQuranDownload(wifiOnly: Boolean) {
    val state = _uiState.value
    val reciter = _selectedFullDownloadReciter.value ?: state.selectedReciter() ?: return
    val qualityTier = _selectedFullDownloadQuality.value ?: state.selectedQualityTier
    val estimate = _fullDownloadEstimate.value
    val allIds = (1..114).toList()
    val remaining = estimate?.remainingSurahIds
      ?: QuranDownloadLogic.computeRemainingSurahIds(allIds, reciter, _downloadedAudios.value)
    val alreadyDoneCount = QuranDownloadLogic.downloadedSurahIdsForReciter(
      _downloadedAudios.value,
      reciter.key,
    ).size
    val freeBytes = repository.getAvailableFreeSpaceBytes()
    val knownBytes = estimate?.knownTotalBytes ?: 0L
    if (!QuranDownloadLogic.hasEnoughFreeSpace(freeBytes, knownBytes)) {
      _uiState.value = state.copy(
        errorMessage = "مساحة التخزين المتاحة غير كافية لتنزيل السور المتبقية.",
      )
      return
    }
    setFullDownloadWifiOnly(wifiOnly)
    _showFullDownloadReciterPicker.value = false
    clearFullQuranDownloadEstimate()
    QuranDownloadQueueManager.startQueue(
      reciter = reciter,
      surahIds = remaining,
      qualityTier = qualityTier,
      wifiOnly = wifiOnly,
      estimatedTotalBytes = knownBytes,
      alreadyDownloadedCount = alreadyDoneCount,
    )
  }

  fun pauseFullQuranDownload() = QuranDownloadQueueManager.pause()

  fun resumeFullQuranDownload() = QuranDownloadQueueManager.resume(_uiState.value.selectedReciter())

  fun cancelFullQuranDownload() = QuranDownloadQueueManager.cancel()

  fun retryFailedFullQuranDownloads() = QuranDownloadQueueManager.retryFailed(_uiState.value.selectedReciter())

  fun dismissFullQuranDownloadSummary() = QuranDownloadQueueManager.dismissSummary()

  // Downloads management (unified queue manager — existing files 100% preserved)
  fun downloadSurahForCurrentReciter(surahId: Int, surahNameAr: String) {
    val state = _uiState.value
    val reciter = state.selectedReciter()
    if (reciter == null) {
      _uiState.value = state.copy(errorMessage = "يرجى اختيار قارئ أولاً.")
      return
    }
    if (!reciter.supportsSurah(surahId)) {
      _uiState.value = state.copy(errorMessage = "هذه السورة غير متوفرة لدى القارئ المختار.")
      return
    }
    QuranDownloadQueueManager.downloadSingleSurah(
      reciter = reciter,
      surahId = surahId,
      surahNameAr = surahNameAr,
      qualityTier = state.selectedQualityTier,
      onResult = { res ->
        res.onSuccess { item ->
          _uiState.value = _uiState.value.copy(
            statusNotice = "تم تنزيل سورة $surahNameAr للاستماع أوفلاين (${item.displayQualityAr()}).",
            errorMessage = null,
          )
        }.onFailure { err ->
          _uiState.value = _uiState.value.copy(
            errorMessage = err.message ?: "تعذر إتمام التنزيل. يمكنك إعادة المحاولة.",
          )
        }
      },
    )
  }

  fun cancelDownload(reciterKey: String, surahId: Int) {
    QuranDownloadQueueManager.cancelSingleSurah(reciterKey, surahId)
  }

  fun dismissDownloadError(reciterKey: String, surahId: Int) {
    QuranDownloadQueueManager.cancelSingleSurah(reciterKey, surahId)
  }

  fun deleteDownloadedAudio(downloadId: String) {
    scope.launch {
      val updated = repository.deleteDownloadedAudio(downloadId)
      _downloadedAudios.value = updated
    }
  }

  fun deleteDownloadedSurahForReciter(reciterKey: String, surahId: Int) {
    scope.launch {
      val matches = _downloadedAudios.value.filter { it.reciterKey == reciterKey && it.surahId == surahId }
      var latest = _downloadedAudios.value
      for (item in matches) {
        latest = repository.deleteDownloadedAudio(item.id)
      }
      _downloadedAudios.value = latest
    }
  }

  fun deleteAllDownloadsForReciter(reciterKey: String) {
    scope.launch {
      val reciterName = _downloadedAudios.value.firstOrNull { it.reciterKey == reciterKey }?.reciterName
        ?: _uiState.value.reciters.firstOrNull { it.key == reciterKey }?.reciterName
        ?: "القارئ"
      val updated = repository.deleteAllDownloadsForReciter(reciterKey)
      _downloadedAudios.value = updated
      _uiState.value = _uiState.value.copy(
        statusNotice = "تم حذف جميع تنزيلات «$reciterName» بنجاح.",
      )
    }
  }

  fun clearAllDownloadedAudio() {
    scope.launch {
      QuranDownloadQueueManager.cancel()
      val updated = repository.clearAllDownloads()
      _downloadedAudios.value = updated
      _uiState.value = _uiState.value.copy(
        statusNotice = "تم حذف كل الصوت المحمّل بنجاح.",
      )
    }
  }

  fun release() {
    perAyahDownloadJob?.cancel()
    perAyahDownloadJob = null
    backfillJob?.cancel()
    backfillJob = null
    releaseNextGaplessPlayer()
    estimateJob?.cancel()
    activeDownloadJobs.values.forEach { it.cancel() }
    activeDownloadJobs.clear()
    stopPlayback(keepNotice = false, preserveSleepTimer = false)
    if (QuranAudioControllerHolder.activeController === this) {
      QuranAudioControllerHolder.activeController = null
    }
  }

  companion object {
    const val OFFLINE_NOT_DOWNLOADED_MSG =
      "هذه السورة غير محمّلة، عطّل وضع عدم الاتصال أو نزّلها أولًا"

    fun downloadProgressKey(reciterKey: String, surahId: Int): String = "$reciterKey:$surahId"
  }
}
