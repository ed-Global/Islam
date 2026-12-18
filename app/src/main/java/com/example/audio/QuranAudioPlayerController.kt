package com.example.audio

import android.app.Application
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Build
import com.example.data.CatalogLoadResult
import com.example.data.QuranAudioRepository
import com.example.model.AudioPlaybackMode
import com.example.model.AudioPlayerUiState
import com.example.model.AudioQualityTier
import com.example.model.AyahTimingEntry
import com.example.model.DownloadedSurahAudio
import com.example.model.MemorizationConfig
import com.example.model.MemorizationPhase
import com.example.model.MemorizationRuntimeState
import com.example.model.QuranReciterMoshaf
import com.example.model.ReciterAudioSource
import com.example.model.SurahDownloadProgress
import com.example.model.SurahSummary
import com.example.model.computeGlobalAyahNumber
import com.example.model.toArabicIndicDigits
import com.example.util.QuranAudioJsonParser
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

class QuranAudioPlayerController(
  private val application: Application,
  private val scope: CoroutineScope,
  private val surahSummariesProvider: () -> List<SurahSummary>,
) {
  private val repository = QuranAudioRepository(application)

  private val _uiState = MutableStateFlow(AudioPlayerUiState())
  val uiState: StateFlow<AudioPlayerUiState> = _uiState.asStateFlow()

  private val _downloadedAudios = MutableStateFlow<List<DownloadedSurahAudio>>(emptyList())
  val downloadedAudios: StateFlow<List<DownloadedSurahAudio>> = _downloadedAudios.asStateFlow()

  private val _downloadProgressMap = MutableStateFlow<Map<String, SurahDownloadProgress>>(emptyMap())
  val downloadProgressMap: StateFlow<Map<String, SurahDownloadProgress>> =
    _downloadProgressMap.asStateFlow()

  private val activeDownloadJobs = ConcurrentHashMap<String, Job>()
  private var mediaPlayer: MediaPlayer? = null
  private var isPlayerPrepared = false
  private var playbackJob: Job? = null
  private var tickerJob: Job? = null
  private var readSkipSignal: CompletableDeferred<Unit>? = null

  init {
    scope.launch(Dispatchers.IO) {
      val initialDownloads = repository.loadDownloadedAudios()
      _downloadedAudios.value = initialDownloads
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
        _uiState.value = current.copy(
          selectedReciterKey = resolvedKey,
          selectedQualityTier = prefs.qualityTier,
          playbackMode = prefs.playbackMode,
          playbackSpeed = prefs.playbackSpeed,
          memorizationReadSecondsPref = prefs.memorizationReadSeconds,
          memorizationRepeatsPref = prefs.memorizationRepeats,
        )
      }
    }

    loadRecitersCatalog(forceRefresh = false)
  }

  fun loadRecitersCatalog(forceRefresh: Boolean = false) {
    scope.launch {
      _uiState.value = _uiState.value.copy(isCatalogLoading = true, catalogError = null)
      val result: CatalogLoadResult = repository.loadRecitersCatalog(forceRefresh)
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
    _uiState.value = current.copy(
      selectedReciterKey = reciterKey,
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
    val clamped = speed.coerceIn(0.75f, 1.5f)
    _uiState.value = _uiState.value.copy(playbackSpeed = clamped)
    applySpeedToActivePlayer(clamped)
    scope.launch(Dispatchers.IO) {
      repository.savePlaybackSpeed(clamped)
    }
  }

  fun clearErrorAndNotice() {
    _uiState.value = _uiState.value.copy(errorMessage = null, statusNotice = null)
  }

  fun playOrToggleNormalSurah(surahId: Int, surahNameAr: String) {
    val state = _uiState.value
    val reciter = state.selectedReciter()
    if (reciter == null) {
      // Allow playing any offline download for this surah even if reciter catalog wasn't fetched
      val offlineAny = _downloadedAudios.value.firstOrNull { it.surahId == surahId }
      if (offlineAny != null) {
        playDownloadedItem(offlineAny)
      } else {
        loadRecitersCatalog(forceRefresh = true)
        _uiState.value = state.copy(
          errorMessage = "يرجى انتظار تحميل قائمة القراء أو التحقق من الاتصال بالإنترنت.",
        )
      }
      return
    }

    val sameSurahAndActive =
      state.activeSurahId == surahId &&
        state.memorization.phase == MemorizationPhase.IDLE &&
        state.activeReciterName == reciter.reciterName &&
        mediaPlayer != null &&
        isPlayerPrepared

    if (sameSurahAndActive) {
      if (state.isPlaying) {
        pausePlayback()
      } else {
        resumePlayback()
      }
      return
    }

    if (!reciter.supportsSurah(surahId)) {
      _uiState.value = state.copy(
        errorMessage = "سورة $surahNameAr غير متوفرة لدى القارئ «${reciter.reciterName} (${reciter.riwayahName})». اختر قارئًا آخر.",
      )
      return
    }

    startNormalSurahPlayback(reciter = reciter, surahId = surahId, surahNameAr = surahNameAr)
  }

  fun playDownloadedItem(item: DownloadedSurahAudio) {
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

    stopPlayback(keepNotice = false)
    playbackJob = scope.launch {
      val matchingReciter = _uiState.value.reciters.firstOrNull { it.key == item.reciterKey }
      if (matchingReciter != null) {
        repository.saveSelectedReciterKey(matchingReciter.key)
      }
      _uiState.value = _uiState.value.copy(
        selectedReciterKey = matchingReciter?.key ?: _uiState.value.selectedReciterKey,
        playbackMode = AudioPlaybackMode.NORMAL,
        activeSurahId = item.surahId,
        activeSurahNameAr = item.surahNameAr,
        activeReciterName = item.reciterName,
        activeRiwayahName = item.riwayahName,
        activeQualityLabel = "أوفلاين • ${item.displayQualityAr()}",
        isBuffering = true,
        isPlayingOffline = true,
        statusNotice = null,
        errorMessage = null,
      )
      prepareAndPlaySingleSource(source = localPath, isLocal = true, speed = _uiState.value.playbackSpeed)
    }
  }

  private fun startNormalSurahPlayback(
    reciter: QuranReciterMoshaf,
    surahId: Int,
    surahNameAr: String,
  ) {
    stopPlayback(keepNotice = false)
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
        currentPositionMs = 0L,
        durationMs = 0L,
        errorMessage = null,
        statusNotice = null,
      )

      val resolved = repository.resolveTrackForPlayback(
        reciter = reciter,
        surahId = surahId,
        requestedTier = _uiState.value.selectedQualityTier,
      )

      if (resolved == null) {
        val online = repository.isNetworkAvailable()
        val msg = if (!online) {
          "لا يوجد اتصال بالإنترنت، وهذه السورة غير منزّلة أوفلاين لهذا القارئ."
        } else {
          "تعذر الوصول إلى ملف التلاوة لهذه السورة عند القارئ المختار. جرّب قارئًا آخر."
        }
        _uiState.value = _uiState.value.copy(
          isBuffering = false,
          isPlaying = false,
          errorMessage = msg,
        )
        return@launch
      }

      _uiState.value = _uiState.value.copy(
        activeQualityLabel = resolved.qualityLabelAr,
        isPlayingOffline = resolved.isLocalFile,
        statusNotice = resolved.qualityFallbackAlert,
      )
      prepareAndPlaySingleSource(
        source = resolved.streamOrLocalPath,
        isLocal = resolved.isLocalFile,
        speed = _uiState.value.playbackSpeed,
      )
    }
  }

  private fun prepareAndPlaySingleSource(source: String, isLocal: Boolean, speed: Float) {
    releaseMediaPlayerOnly()
    try {
      if (!isLocal && !QuranAudioJsonParser.isAllowedAudioUrl(source)) {
        _uiState.value = _uiState.value.copy(
          isBuffering = false,
          errorMessage = "مصدر الصوت غير موثوق.",
        )
        return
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
          applySpeed(player, speed)
          val dur = runCatching { player.duration.toLong().coerceAtLeast(0L) }.getOrDefault(0L)
          player.start()
          _uiState.value = _uiState.value.copy(
            isBuffering = false,
            isPlaying = true,
            durationMs = dur,
            currentPositionMs = 0L,
            errorMessage = null,
          )
          startTicker()
        }
        setOnCompletionListener {
          tickerJob?.cancel()
          val dur = _uiState.value.durationMs
          _uiState.value = _uiState.value.copy(
            isPlaying = false,
            isBuffering = false,
            currentPositionMs = dur,
          )
        }
        setOnInfoListener { _, what, _ ->
          when (what) {
            MediaPlayer.MEDIA_INFO_BUFFERING_START -> {
              _uiState.value = _uiState.value.copy(isBuffering = true)
            }
            MediaPlayer.MEDIA_INFO_BUFFERING_END -> {
              _uiState.value = _uiState.value.copy(isBuffering = false)
            }
          }
          false
        }
        setOnErrorListener { _, _, _ ->
          tickerJob?.cancel()
          isPlayerPrepared = false
          _uiState.value = _uiState.value.copy(
            isBuffering = false,
            isPlaying = false,
            errorMessage = "تعذر تشغيل التلاوة. تحقق من الاتصال بالإنترنت أو اختر جودة أو قارئًا آخر.",
          )
          true
        }
      }
      mediaPlayer = mp
      mp.prepareAsync()
    } catch (_: Exception) {
      releaseMediaPlayerOnly()
      _uiState.value = _uiState.value.copy(
        isBuffering = false,
        isPlaying = false,
        errorMessage = "حدث خطأ أثناء تهيئة مشغل الصوت.",
      )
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

    stopPlayback(keepNotice = false)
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
      }
    }
  }

  private suspend fun runQuranComMemorizationLoop(
    reciter: QuranReciterMoshaf,
    surahId: Int,
    cfg: MemorizationConfig,
  ) {
    // 1) Prefer native Quran.com API v4 ayah-by-ayah audio when matched
    if (reciter.quranComAyahRecitationId > 0 && repository.isNetworkAvailable()) {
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

    // 2) Fallback to merged AlQuran.cloud ayah-by-ayah edition if available
    if (reciter.fallbackEditionIdentifier.isNotBlank() && repository.isNetworkAvailable()) {
      runAlQuranMemorizationLoop(reciter, surahId, cfg)
      return
    }

    // 3) Fallback to merged MP3Quran ayah timings if available
    if (reciter.moshafId > 0) {
      runMp3QuranMemorizationLoop(reciter, surahId, cfg)
      return
    }

    _uiState.value = _uiState.value.copy(
      isBuffering = false,
      isPlaying = false,
      memorization = MemorizationRuntimeState(),
      errorMessage = "التلاوة آية بآية غير متوفرة لهذا القارئ؛ يمكنك استخدام «التشغيل العادي» أو اختيار قارئ يدعم تلاوة الآيات (مثل العفاسي أو الحصري أو المنشاوي).",
    )
  }

  private suspend fun runAlQuranMemorizationLoop(
    reciter: QuranReciterMoshaf,
    surahId: Int,
    cfg: MemorizationConfig,
  ) {
    if (!repository.isNetworkAvailable()) {
      _uiState.value = _uiState.value.copy(
        isBuffering = false,
        memorization = MemorizationRuntimeState(),
        errorMessage = "وضع الحفظ آية بآية مع هذا القارئ يحتاج اتصالاً بالإنترنت (أو نزّل السورة عند قارئ يدعم توقيت الآيات من MP3Quran).",
      )
      return
    }

    val summaries = surahSummariesProvider()
    val tier = _uiState.value.selectedQualityTier

    for (ayah in cfg.startAyah..cfg.endAyah) {
      // Phase 1: User reads first
      runReadingCountdown(ayah = ayah, seconds = cfg.readSeconds, cfg = cfg)

      // Phase 2: Resolve Ayah URL & play repeatCount times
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
    val timings: List<AyahTimingEntry> = repository.loadAyahTimingsForMp3Quran(reciter.moshafId, surahId)
    if (timings.isEmpty()) {
      _uiState.value = _uiState.value.copy(
        isBuffering = false,
        isPlaying = false,
        memorization = MemorizationRuntimeState(),
        errorMessage = "توقيت الآيات الفردية غير متوفر لهذا القارئ؛ يمكنك استخدام «التشغيل العادي» أو اختيار قارئ يدعم التلاوة آية بآية (مثل مشاري العفاسي أو الحصري).",
      )
      return
    }

    val resolved = repository.resolveTrackForPlayback(reciter, surahId, _uiState.value.selectedQualityTier)
    if (resolved == null) {
      _uiState.value = _uiState.value.copy(
        isBuffering = false,
        isPlaying = false,
        memorization = MemorizationRuntimeState(),
        errorMessage = if (!repository.isNetworkAvailable()) {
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
        val waitDone = withContext(Dispatchers.Default) {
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
    mp.seekTo(startMs.toInt().coerceAtLeast(0))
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

  private suspend fun playSingleUrlBlocking(source: String, isLocal: Boolean): Boolean =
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
            val dur = runCatching { player.duration.toLong().coerceAtLeast(0L) }.getOrDefault(0L)
            player.start()
            _uiState.value = _uiState.value.copy(
              isBuffering = false,
              isPlaying = true,
              durationMs = dur,
              currentPositionMs = 0L,
            )
            startTicker()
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

  fun pausePlayback() {
    val mp = mediaPlayer ?: return
    if (!isPlayerPrepared) return
    runCatching {
      if (mp.isPlaying) {
        mp.pause()
      }
    }
    tickerJob?.cancel()
    _uiState.value = _uiState.value.copy(isPlaying = false, isBuffering = false)
  }

  fun resumePlayback() {
    val mp = mediaPlayer ?: return
    if (!isPlayerPrepared) return
    runCatching {
      mp.start()
      startTicker()
      _uiState.value = _uiState.value.copy(isPlaying = true, isBuffering = false)
    }
  }

  fun seekTo(positionMs: Long) {
    val mp = mediaPlayer ?: return
    if (!isPlayerPrepared) return
    val clamped = positionMs.coerceIn(0L, _uiState.value.durationMs.coerceAtLeast(0L))
    runCatching {
      mp.seekTo(clamped.toInt())
      _uiState.value = _uiState.value.copy(currentPositionMs = clamped)
    }
  }

  fun stopPlayback(keepNotice: Boolean = false) {
    playbackJob?.cancel()
    playbackJob = null
    readSkipSignal?.cancel()
    readSkipSignal = null
    tickerJob?.cancel()
    tickerJob = null
    releaseMediaPlayerOnly()
    _uiState.value = _uiState.value.copy(
      isPlaying = false,
      isBuffering = false,
      isPlayingOffline = false,
      currentPositionMs = 0L,
      durationMs = 0L,
      memorization = MemorizationRuntimeState(),
      statusNotice = if (keepNotice) _uiState.value.statusNotice else null,
      errorMessage = null,
    )
  }

  private fun startTicker() {
    tickerJob?.cancel()
    tickerJob = scope.launch {
      while (isActive) {
        val mp = mediaPlayer
        if (mp != null && isPlayerPrepared) {
          val pos = runCatching { mp.currentPosition.toLong().coerceAtLeast(0L) }.getOrDefault(0L)
          val dur = runCatching { mp.duration.toLong().coerceAtLeast(0L) }.getOrDefault(_uiState.value.durationMs)
          _uiState.value = _uiState.value.copy(
            currentPositionMs = pos,
            durationMs = if (dur > 0L) dur else _uiState.value.durationMs,
          )
        }
        delay(250L)
      }
    }
  }

  private fun applySpeedToActivePlayer(speed: Float) {
    val mp = mediaPlayer ?: return
    if (!isPlayerPrepared) return
    applySpeed(mp, speed)
  }

  private fun applySpeed(mp: MediaPlayer, speed: Float) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
      runCatching {
        val wasPlaying = mp.isPlaying
        mp.playbackParams = mp.playbackParams.setSpeed(speed.coerceIn(0.75f, 1.5f))
        if (!wasPlaying && mp.isPlaying) {
          mp.pause()
        }
      }
    }
  }

  private fun releaseMediaPlayerOnly() {
    isPlayerPrepared = false
    mediaPlayer?.let { mp ->
      runCatching { if (mp.isPlaying) mp.stop() }
      runCatching { mp.reset() }
      runCatching { mp.release() }
    }
    mediaPlayer = null
  }

  // Downloads management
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

    val mapKey = downloadProgressKey(reciter.key, surahId)
    if (activeDownloadJobs.containsKey(mapKey)) return

    val job = scope.launch {
      updateDownloadProgress(
        mapKey,
        SurahDownloadProgress(
          reciterKey = reciter.key,
          surahId = surahId,
          progressFraction = -1f,
          isActive = true,
          errorMessage = null,
        ),
      )

      val result = repository.downloadSurah(
        reciter = reciter,
        surahId = surahId,
        surahNameAr = surahNameAr,
        requestedTier = state.selectedQualityTier,
        onProgress = { downloaded, total ->
          val frac = if (total > 0L) (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f) else -1f
          updateDownloadProgress(
            mapKey,
            SurahDownloadProgress(
              reciterKey = reciter.key,
              surahId = surahId,
              progressFraction = frac,
              bytesDownloaded = downloaded,
              totalBytes = total,
              isActive = true,
              errorMessage = null,
            ),
          )
        },
      )

      activeDownloadJobs.remove(mapKey)
      result.fold(
        onSuccess = { completed ->
          removeDownloadProgress(mapKey)
          _downloadedAudios.value = repository.loadDownloadedAudios()
          val alert = completed.qualityFallbackAlert
            ?: "تم تنزيل سورة $surahNameAr للاستماع أوفلاين (${completed.item.displayQualityAr()})."
          _uiState.value = _uiState.value.copy(statusNotice = alert, errorMessage = null)
        },
        onFailure = { err ->
          val msg = err.message ?: "تعذر إتمام التنزيل. يمكنك إعادة المحاولة."
          updateDownloadProgress(
            mapKey,
            SurahDownloadProgress(
              reciterKey = reciter.key,
              surahId = surahId,
              progressFraction = 0f,
              isActive = false,
              errorMessage = msg,
            ),
          )
        },
      )
    }
    activeDownloadJobs[mapKey] = job
  }

  fun cancelDownload(reciterKey: String, surahId: Int) {
    val key = downloadProgressKey(reciterKey, surahId)
    activeDownloadJobs.remove(key)?.cancel()
    removeDownloadProgress(key)
  }

  fun dismissDownloadError(reciterKey: String, surahId: Int) {
    removeDownloadProgress(downloadProgressKey(reciterKey, surahId))
  }

  fun deleteDownloadedAudio(downloadId: String) {
    scope.launch {
      val updated = repository.deleteDownloadedAudio(downloadId)
      _downloadedAudios.value = updated
    }
  }

  fun clearAllDownloadedAudio() {
    scope.launch {
      val updated = repository.clearAllDownloads()
      _downloadedAudios.value = updated
    }
  }

  private fun updateDownloadProgress(key: String, progress: SurahDownloadProgress) {
    _downloadProgressMap.value = _downloadProgressMap.value.toMutableMap().apply {
      put(key, progress)
    }
  }

  private fun removeDownloadProgress(key: String) {
    if (_downloadProgressMap.value.containsKey(key)) {
      _downloadProgressMap.value = _downloadProgressMap.value.toMutableMap().apply {
        remove(key)
      }
    }
  }

  fun release() {
    activeDownloadJobs.values.forEach { it.cancel() }
    activeDownloadJobs.clear()
    stopPlayback(keepNotice = false)
  }

  companion object {
    fun downloadProgressKey(reciterKey: String, surahId: Int): String = "$reciterKey:$surahId"
  }
}
