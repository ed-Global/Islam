package com.example.audio

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.example.data.QuranAudioRepository
import com.example.notifications.AzkarAlarmReceiver
import com.example.model.AudioQualityTier
import com.example.model.DownloadedSurahAudio
import com.example.model.FullDownloadQueueState
import com.example.model.FullDownloadStatus
import com.example.model.QuranReciterMoshaf
import com.example.model.SurahDownloadProgress
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.json.JSONArray
import org.json.JSONObject

/**
 * Single unified process-scoped download queue manager for both full-Quran downloads
 * and individual surah downloads. Limits concurrency to 3 surahs, skips already-downloaded
 * surahs, retries transient errors with exponential backoff, respects Wi-Fi-only preference,
 * and persists queue state to `full_download_queue.json` for resume after close/reboot.
 */
object QuranDownloadQueueManager {

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  private val _queueState = MutableStateFlow(FullDownloadQueueState())
  val queueState: StateFlow<FullDownloadQueueState> = _queueState.asStateFlow()

  private val _singleProgressMap = MutableStateFlow<Map<Int, SurahDownloadProgress>>(emptyMap())
  val singleProgressMap: StateFlow<Map<Int, SurahDownloadProgress>> = _singleProgressMap.asStateFlow()

  private val _completedDownloadsCallback = MutableStateFlow<Long>(0L)
  val downloadsChangedSignal: StateFlow<Long> = _completedDownloadsCallback.asStateFlow()

  private val activeSingleJobs = ConcurrentHashMap<String, Job>()
  private val surahBytesReceived = ConcurrentHashMap<Int, Long>()

  @Volatile
  private var activeQueueJob: Job? = null

  @Volatile
  private var activeAppContext: Context? = null

  // Safe: QuranAudioRepository internally stores applicationContext only.
  @SuppressLint("StaticFieldLeak")
  @Volatile
  private var activeRepository: QuranAudioRepository? = null

  @Volatile
  private var surahNameResolver: ((Int) -> String)? = null

  @Volatile
  private var reciterResolver: ((String) -> QuranReciterMoshaf?)? = null

  @Volatile
  private var onDownloadCompletedListener: ((DownloadedSurahAudio) -> Unit)? = null

  @Volatile
  private var isPausedRequested = false

  @Volatile
  private var isCancelRequested = false

  private var initializedFromDisk = false

  fun attach(
    context: Context,
    repository: QuranAudioRepository,
    resolveSurahName: (Int) -> String,
    resolveReciter: (String) -> QuranReciterMoshaf?,
    onDownloadCompleted: (DownloadedSurahAudio) -> Unit,
  ) {
    activeAppContext = context.applicationContext
    activeRepository = repository
    surahNameResolver = resolveSurahName
    reciterResolver = resolveReciter
    onDownloadCompletedListener = onDownloadCompleted

    if (!initializedFromDisk) {
      initializedFromDisk = true
      scope.launch {
        restorePersistedQueueIfAny(repository)
      }
    }
  }

  private suspend fun restorePersistedQueueIfAny(repository: QuranAudioRepository) {
    val raw = repository.loadPersistedQueueJson()
    if (raw.isBlank()) return
    val restored = decodeQueueJson(raw) ?: return
    if (restored.status == FullDownloadStatus.RUNNING || restored.status == FullDownloadStatus.PAUSED) {
      val downloadedIds = QuranDownloadLogic.downloadedSurahIdsForReciter(
        repository.loadDownloadedAudios(),
        restored.reciterKey,
      )
      val doneInTarget = restored.targetSurahIds.filter { it in downloadedIds }.toSet()
      val remaining = restored.targetSurahIds.filter { it !in downloadedIds }
      if (remaining.isEmpty()) {
        repository.clearPersistedQueueJson()
        _queueState.value = restored.copy(
          status = FullDownloadStatus.COMPLETED,
          completedSurahIds = restored.completedSurahIds + doneInTarget,
          currentSurahProgressMap = emptyMap(),
          messageAr = "اكتمل تنزيل القرآن كاملًا.",
        )
      } else {
        val mergedCompleted = restored.completedSurahIds + doneInTarget
        val mergedCount = (mergedCompleted.size + restored.skippedSurahsCount).coerceAtMost(restored.totalSurahs)
        _queueState.value = restored.copy(
          status = FullDownloadStatus.PAUSED,
          completedSurahIds = mergedCompleted,
          currentSurahProgressMap = emptyMap(),
          messageAr = restored.messageAr ?: "لديك تنزيل غير مكتمل ($mergedCount من ${restored.totalSurahs}). اضغط استئناف للمتابعة.",
        )
      }
    }
  }

  fun startQueue(
    reciter: QuranReciterMoshaf,
    surahIds: List<Int>,
    qualityTier: AudioQualityTier,
    wifiOnly: Boolean,
    estimatedTotalBytes: Long,
    alreadyDownloadedCount: Int,
  ) {
    val repo = activeRepository ?: return
    val appCtx = activeAppContext ?: return

    if (surahIds.isEmpty()) {
      _queueState.value = FullDownloadQueueState(
        status = FullDownloadStatus.COMPLETED,
        reciterKey = reciter.key,
        reciterName = reciter.reciterName,
        qualityTier = qualityTier,
        totalSurahs = 114,
        skippedSurahsCount = alreadyDownloadedCount.coerceIn(0, 114),
        wifiOnly = wifiOnly,
        messageAr = "جميع سور هذا القارئ محمّلة بالفعل.",
        updatedAtMillis = System.currentTimeMillis(),
      )
      return
    }

    if (!repo.isNetworkAvailable()) {
      _queueState.value = FullDownloadQueueState(
        status = FullDownloadStatus.PAUSED,
        reciterKey = reciter.key,
        reciterName = reciter.reciterName,
        qualityTier = qualityTier,
        totalSurahs = 114,
        targetSurahIds = surahIds,
        skippedSurahsCount = alreadyDownloadedCount.coerceIn(0, 114),
        estimatedTotalBytes = estimatedTotalBytes,
        availableFreeBytes = repo.getAvailableFreeSpaceBytes(),
        wifiOnly = wifiOnly,
        messageAr = "لا يوجد اتصال بالإنترنت حاليًا. اتصل بالإنترنت ثم اضغط استئناف.",
        updatedAtMillis = System.currentTimeMillis(),
      )
      persistCurrentState(repo)
      return
    }

    if (wifiOnly && !repo.isUnmeteredWifiConnected()) {
      _queueState.value = FullDownloadQueueState(
        status = FullDownloadStatus.PAUSED,
        reciterKey = reciter.key,
        reciterName = reciter.reciterName,
        qualityTier = qualityTier,
        totalSurahs = 114,
        targetSurahIds = surahIds,
        skippedSurahsCount = alreadyDownloadedCount.coerceIn(0, 114),
        estimatedTotalBytes = estimatedTotalBytes,
        availableFreeBytes = repo.getAvailableFreeSpaceBytes(),
        wifiOnly = true,
        messageAr = "التنزيل مضبوط على Wi-Fi فقط. اتصل بشبكة Wi-Fi أو عطّل الخيار ثم اضغط استئناف.",
        updatedAtMillis = System.currentTimeMillis(),
      )
      persistCurrentState(repo)
      return
    }

    isPausedRequested = false
    isCancelRequested = false
    activeQueueJob?.cancel()
    surahBytesReceived.clear()

    val newState = FullDownloadQueueState(
      status = FullDownloadStatus.RUNNING,
      reciterKey = reciter.key,
      reciterName = reciter.reciterName,
      qualityTier = qualityTier,
      totalSurahs = 114,
      targetSurahIds = surahIds.distinct().sorted(),
      skippedSurahsCount = alreadyDownloadedCount.coerceIn(0, 114),
      completedSurahIds = emptySet(),
      failedSurahIds = emptySet(),
      currentSurahProgressMap = emptyMap(),
      downloadedBytes = 0L,
      estimatedTotalBytes = estimatedTotalBytes.coerceAtLeast(0L),
      availableFreeBytes = repo.getAvailableFreeSpaceBytes(),
      wifiOnly = wifiOnly,
      messageAr = "جارٍ تنزيل السور في الخلفية…",
      updatedAtMillis = System.currentTimeMillis(),
    )
    _queueState.value = newState
    persistCurrentState(repo)
    startOrUpdateService(appCtx, QuranDownloadService.ACTION_START_OR_UPDATE)

    activeQueueJob = scope.launch {
      executeQueue(repo, appCtx, reciter, newState.targetSurahIds, qualityTier, wifiOnly)
    }
  }

  fun pause() {
    val current = _queueState.value
    if (current.status != FullDownloadStatus.RUNNING) return
    isPausedRequested = true
    activeQueueJob?.cancel()
    activeQueueJob = null
    val updated = current.copy(
      status = FullDownloadStatus.PAUSED,
      currentSurahProgressMap = emptyMap(),
      messageAr = "تم إيقاف التنزيل مؤقتًا.",
      updatedAtMillis = System.currentTimeMillis(),
    )
    _queueState.value = updated
    activeRepository?.let { persistCurrentState(it) }
    activeAppContext?.let { stopServiceSafe(it) }
  }

  /**
   * Called from [QuranDownloadService.onTimeout] when Android 15+ enforces the
   * dataSync foreground-service execution limit. Saves progress cleanly, sets a clear
   * Arabic status message, and schedules an automatic resume via AlarmManager.
   */
  fun pauseForSystemTimeout(context: Context) {
    val appCtx = context.applicationContext
    val current = _queueState.value
    val repo = activeRepository ?: QuranAudioRepository(appCtx)
    val shouldSchedule = current.status == FullDownloadStatus.RUNNING ||
      (current.status == FullDownloadStatus.PAUSED && current.targetSurahIds.any { it !in current.completedSurahIds })

    if (current.status == FullDownloadStatus.RUNNING) {
      isPausedRequested = true
      activeQueueJob?.cancel()
      activeQueueJob = null
      val updated = current.copy(
        status = FullDownloadStatus.PAUSED,
        currentSurahProgressMap = emptyMap(),
        messageAr = "أوقف النظام التنزيل مؤقتًا بعد انتهاء المهلة، وسيُستأنف تلقائيًا من حيث توقف.",
        updatedAtMillis = System.currentTimeMillis(),
      )
      _queueState.value = updated
      scope.launch {
        repo.savePersistedQueueJson(encodeQueueJson(updated))
      }
    } else if (shouldSchedule) {
      val updated = current.copy(
        currentSurahProgressMap = emptyMap(),
        messageAr = "أوقف النظام التنزيل مؤقتًا بعد انتهاء المهلة، وسيُستأنف تلقائيًا من حيث توقف.",
        updatedAtMillis = System.currentTimeMillis(),
      )
      _queueState.value = updated
      scope.launch {
        repo.savePersistedQueueJson(encodeQueueJson(updated))
      }
    }

    if (shouldSchedule) {
      scheduleResumeAfterTimeoutAlarm(appCtx)
    }
  }

  /**
   * Resumes a download queue that was paused due to [QuranDownloadService.onTimeout].
   * Loads persisted state if the process was restarted, without resetting completed surahs.
   */
  suspend fun resumeAfterTimeout(context: Context) {
    val appCtx = context.applicationContext
    activeAppContext = appCtx
    val repo = activeRepository ?: QuranAudioRepository(appCtx).also { activeRepository = it }

    if (_queueState.value.status == FullDownloadStatus.IDLE) {
      restorePersistedQueueIfAny(repo)
    }
    val current = _queueState.value
    if (current.status != FullDownloadStatus.PAUSED) return
    val remaining = current.targetSurahIds.filter { it !in current.completedSurahIds }
    if (remaining.isEmpty()) return

    val resolvedReciter = reciterResolver?.invoke(current.reciterKey)
      ?: repo.loadRecitersCatalog(forceRefresh = false).reciters.firstOrNull { it.key == current.reciterKey }
      ?: return

    if (!repo.isNetworkAvailable() || (current.wifiOnly && !repo.isUnmeteredWifiConnected())) {
      _queueState.update {
        it.copy(
          messageAr = "بانتظار توفر الاتصال لاستئناف التنزيل تلقائيًا من حيث توقف.",
          updatedAtMillis = System.currentTimeMillis(),
        )
      }
      persistCurrentState(repo)
      return
    }

    resume(fallbackReciter = resolvedReciter)
  }

  private fun scheduleResumeAfterTimeoutAlarm(context: Context, delayMillis: Long = 15_000L) {
    try {
      val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
      val intent = Intent(context, AzkarAlarmReceiver::class.java).apply {
        action = QuranDownloadService.ACTION_RESUME_DOWNLOAD_AFTER_TIMEOUT
      }
      val pendingIntent = PendingIntent.getBroadcast(
        context,
        REQ_RESUME_AFTER_TIMEOUT,
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
      val triggerAt = SystemClock.elapsedRealtime() + delayMillis.coerceAtLeast(5_000L)
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
        alarmManager.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pendingIntent)
      } else {
        alarmManager.set(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pendingIntent)
      }
    } catch (_: Exception) {
      // Safe fallback: persisted queue remains ready to resume manually
    }
  }

  fun resume(fallbackReciter: QuranReciterMoshaf? = null) {
    val current = _queueState.value
    val repo = activeRepository ?: return
    val appCtx = activeAppContext ?: return
    if (current.status != FullDownloadStatus.PAUSED && current.status != FullDownloadStatus.COMPLETED_WITH_ERRORS) {
      return
    }
    val reciter = reciterResolver?.invoke(current.reciterKey)
      ?: fallbackReciter?.takeIf { it.key == current.reciterKey }
      ?: run {
        _queueState.update {
          it.copy(messageAr = "تعذر العثور على بيانات القارئ حاليًا. حدّث قائمة القراء ثم اضغط استئناف.")
        }
        return
      }

    if (!repo.isNetworkAvailable()) {
      _queueState.update {
        it.copy(messageAr = "لا يوجد اتصال بالإنترنت. اتصل ثم اضغط استئناف.")
      }
      return
    }
    if (current.wifiOnly && !repo.isUnmeteredWifiConnected()) {
      _queueState.update {
        it.copy(messageAr = "التنزيل مضبوط على Wi-Fi فقط. اتصل بشبكة Wi-Fi أو عطّل الخيار.")
      }
      return
    }

    val remaining = current.targetSurahIds.filter { it !in current.completedSurahIds }
    if (remaining.isEmpty()) {
      _queueState.update {
        it.copy(status = FullDownloadStatus.COMPLETED, currentSurahProgressMap = emptyMap(), messageAr = "اكتمل التنزيل.")
      }
      scope.launch { repo.clearPersistedQueueJson() }
      stopServiceSafe(appCtx)
      return
    }

    isPausedRequested = false
    isCancelRequested = false
    activeQueueJob?.cancel()

    val updated = current.copy(
      status = FullDownloadStatus.RUNNING,
      failedSurahIds = emptySet(),
      messageAr = "جارٍ استئناف التنزيل…",
      updatedAtMillis = System.currentTimeMillis(),
    )
    _queueState.value = updated
    persistCurrentState(repo)
    startOrUpdateService(appCtx, QuranDownloadService.ACTION_START_OR_UPDATE)

    activeQueueJob = scope.launch {
      executeQueue(repo, appCtx, reciter, remaining, current.qualityTier, current.wifiOnly)
    }
  }

  fun retryFailed(fallbackReciter: QuranReciterMoshaf? = null) {
    val current = _queueState.value
    val failed = current.failedSurahIds.sorted()
    if (failed.isEmpty()) return
    val repo = activeRepository ?: return
    val appCtx = activeAppContext ?: return
    val reciter = reciterResolver?.invoke(current.reciterKey)
      ?: fallbackReciter?.takeIf { it.key == current.reciterKey }
      ?: return

    if (!repo.isNetworkAvailable()) {
      _queueState.update { it.copy(messageAr = "لا يوجد اتصال بالإنترنت لإعادة المحاولة.") }
      return
    }

    isPausedRequested = false
    isCancelRequested = false
    activeQueueJob?.cancel()

    val updated = current.copy(
      status = FullDownloadStatus.RUNNING,
      failedSurahIds = emptySet(),
      messageAr = "جارٍ إعادة محاولة السور الفاشلة (${failed.size})…",
      updatedAtMillis = System.currentTimeMillis(),
    )
    _queueState.value = updated
    persistCurrentState(repo)
    startOrUpdateService(appCtx, QuranDownloadService.ACTION_START_OR_UPDATE)

    activeQueueJob = scope.launch {
      executeQueue(repo, appCtx, reciter, failed, current.qualityTier, current.wifiOnly)
    }
  }

  fun cancel() {
    isCancelRequested = true
    isPausedRequested = false
    activeQueueJob?.cancel()
    activeQueueJob = null
    surahBytesReceived.clear()
    val current = _queueState.value
    _queueState.value = FullDownloadQueueState(
      status = FullDownloadStatus.CANCELLED,
      reciterKey = current.reciterKey,
      reciterName = current.reciterName,
      qualityTier = current.qualityTier,
      totalSurahs = 114,
      skippedSurahsCount = current.skippedSurahsCount,
      completedSurahIds = current.completedSurahIds,
      wifiOnly = current.wifiOnly,
      messageAr = "تم إلغاء التنزيل الكامل (السور التي اكتملت محفوظة).",
      updatedAtMillis = System.currentTimeMillis(),
    )
    activeRepository?.let { repo ->
      scope.launch { repo.clearPersistedQueueJson() }
    }
    activeAppContext?.let { stopServiceSafe(it) }
  }

  fun dismissSummary() {
    val status = _queueState.value.status
    if (status == FullDownloadStatus.COMPLETED ||
      status == FullDownloadStatus.CANCELLED ||
      status == FullDownloadStatus.COMPLETED_WITH_ERRORS
    ) {
      _queueState.value = FullDownloadQueueState(wifiOnly = _queueState.value.wifiOnly)
    }
  }

  fun downloadSingleSurah(
    reciter: QuranReciterMoshaf,
    surahId: Int,
    surahNameAr: String,
    qualityTier: AudioQualityTier,
    onResult: (Result<DownloadedSurahAudio>) -> Unit = {},
  ) {
    val repo = activeRepository ?: return
    val jobKey = "${reciter.key}_$surahId"
    if (activeSingleJobs[jobKey]?.isActive == true) return

    val job = scope.launch {
      _singleProgressMap.update { map ->
        map + (surahId to SurahDownloadProgress(reciterKey = reciter.key, surahId = surahId, progressFraction = -1f, isActive = true))
      }
      try {
        val result = repo.downloadSurah(
          reciter = reciter,
          surahId = surahId,
          surahNameAr = surahNameAr,
          requestedTier = qualityTier,
          resumable = false,
          onProgress = { bytes, total ->
            val frac = if (total > 0L) (bytes.toFloat() / total.toFloat()).coerceIn(0f, 1f) else -1f
            _singleProgressMap.update { map ->
              map + (surahId to SurahDownloadProgress(reciter.key, surahId, frac, bytes, total, true))
            }
          },
        )
        result.onSuccess { done ->
          _singleProgressMap.update { it - surahId }
          onDownloadCompletedListener?.invoke(done.item)
          _completedDownloadsCallback.value = System.currentTimeMillis()
          onResult(Result.success(done.item))
        }.onFailure { err ->
          _singleProgressMap.update { map ->
            map + (surahId to SurahDownloadProgress(reciter.key, surahId, 0f, 0L, -1L, false, err.message))
          }
          onResult(Result.failure(err))
        }
      } catch (ce: CancellationException) {
        _singleProgressMap.update { it - surahId }
        throw ce
      } finally {
        activeSingleJobs.remove(jobKey)
      }
    }
    activeSingleJobs[jobKey] = job
  }

  fun cancelSingleSurah(reciterKey: String, surahId: Int) {
    val jobKey = "${reciterKey}_$surahId"
    activeSingleJobs.remove(jobKey)?.cancel()
    _singleProgressMap.update { it - surahId }
  }

  fun isSurahDownloading(surahId: Int): Boolean {
    return _singleProgressMap.value[surahId]?.isActive == true ||
      _queueState.value.currentSurahProgressMap[surahId]?.isActive == true
  }

  private suspend fun executeQueue(
    repo: QuranAudioRepository,
    appCtx: Context,
    reciter: QuranReciterMoshaf,
    surahIdsToFetch: List<Int>,
    qualityTier: AudioQualityTier,
    wifiOnly: Boolean,
  ) {
    val semaphore = Semaphore(QuranDownloadLogic.MAX_CONCURRENT_DOWNLOADS)
    val initialDownloaded = QuranDownloadLogic.downloadedSurahIdsForReciter(
      repo.loadDownloadedAudios(),
      reciter.key,
    )

    val pending = surahIdsToFetch.filter { it !in initialDownloaded }
    val skippedNow = surahIdsToFetch.filter { it in initialDownloaded }.toSet()
    if (skippedNow.isNotEmpty()) {
      _queueState.update { it.copy(completedSurahIds = it.completedSurahIds + skippedNow) }
    }

    var lastNotificationUpdateMs = 0L
    var pausedDueToNetwork = false

    try {
      kotlinx.coroutines.coroutineScope {
        pending.map { surahId ->
          async {
            semaphore.withPermit {
              if (isPausedRequested || isCancelRequested) return@withPermit

          if (!repo.isNetworkAvailable() || (wifiOnly && !repo.isUnmeteredWifiConnected())) {
            pausedDueToNetwork = true
            isPausedRequested = true
            return@withPermit
          }

          val surahName = surahNameResolver?.invoke(surahId) ?: "سورة $surahId"
          var success = false
          var lastError: String? = null

          for (attempt in 1..QuranDownloadLogic.MAX_RETRY_ATTEMPTS) {
            if (isPausedRequested || isCancelRequested) return@withPermit
            val result = repo.downloadSurah(
              reciter = reciter,
              surahId = surahId,
              surahNameAr = surahName,
              requestedTier = qualityTier,
              resumable = true,
              onProgress = { bytes, total ->
                val frac = if (total > 0L) (bytes.toFloat() / total.toFloat()).coerceIn(0f, 1f) else -1f
                surahBytesReceived[surahId] = bytes
                val totalReceived = surahBytesReceived.values.sum()
                _queueState.update { st ->
                  st.copy(
                    currentSurahProgressMap = st.currentSurahProgressMap + (
                      surahId to SurahDownloadProgress(reciter.key, surahId, frac, bytes, total, true)
                      ),
                    downloadedBytes = totalReceived,
                    updatedAtMillis = System.currentTimeMillis(),
                  )
                }
                val now = System.currentTimeMillis()
                if (now - lastNotificationUpdateMs >= 800L) {
                  lastNotificationUpdateMs = now
                  startOrUpdateService(appCtx, QuranDownloadService.ACTION_START_OR_UPDATE)
                }
              },
            )

            if (result.isSuccess) {
              val done = result.getOrNull()
              if (done != null) {
                surahBytesReceived[surahId] = done.item.fileSizeBytes
                onDownloadCompletedListener?.invoke(done.item)
                _completedDownloadsCallback.value = System.currentTimeMillis()
              }
              _queueState.update { st ->
                st.copy(
                  completedSurahIds = st.completedSurahIds + surahId,
                  failedSurahIds = st.failedSurahIds - surahId,
                  currentSurahProgressMap = st.currentSurahProgressMap - surahId,
                  downloadedBytes = surahBytesReceived.values.sum(),
                  updatedAtMillis = System.currentTimeMillis(),
                )
              }
              persistCurrentState(repo)
              startOrUpdateService(appCtx, QuranDownloadService.ACTION_START_OR_UPDATE)
              success = true
              break
            } else {
              lastError = result.exceptionOrNull()?.message
              val isDiskFull = lastError?.contains("مساحة التخزين غير كافية") == true
              if (isDiskFull) {
                pausedDueToNetwork = false
                isPausedRequested = true
                _queueState.update { st ->
                  st.copy(
                    status = FullDownloadStatus.PAUSED,
                    currentSurahProgressMap = st.currentSurahProgressMap - surahId,
                    messageAr = lastError,
                    updatedAtMillis = System.currentTimeMillis(),
                  )
                }
                persistCurrentState(repo)
                return@withPermit
              }
              if (attempt < QuranDownloadLogic.MAX_RETRY_ATTEMPTS && !isPausedRequested && !isCancelRequested) {
                delay(QuranDownloadLogic.retryDelayMillis(attempt))
              }
            }
          }

          if (!success && !isPausedRequested && !isCancelRequested) {
            _queueState.update { st ->
              st.copy(
                failedSurahIds = st.failedSurahIds + surahId,
                currentSurahProgressMap = st.currentSurahProgressMap - surahId,
                updatedAtMillis = System.currentTimeMillis(),
              )
            }
            persistCurrentState(repo)
          }
        }
      }
        }.awaitAll()
      }
    } catch (ce: CancellationException) {
      throw ce
    }

    if (isCancelRequested) return

    if (pausedDueToNetwork || isPausedRequested) {
      val reason = when {
        pausedDueToNetwork && wifiOnly && repo.isNetworkAvailable() ->
          "توقف التنزيل لأن اتصال Wi-Fi انقطع. اتصل بشبكة Wi-Fi ثم اضغط استئناف."
        pausedDueToNetwork ->
          "توقف التنزيل بسبب انقطاع الإنترنت. يمكنك الاستئناف فور عودة الاتصال."
        else -> _queueState.value.messageAr ?: "تم إيقاف التنزيل مؤقتًا."
      }
      _queueState.update { st ->
        st.copy(
          status = FullDownloadStatus.PAUSED,
          currentSurahProgressMap = emptyMap(),
          messageAr = reason,
          updatedAtMillis = System.currentTimeMillis(),
        )
      }
      persistCurrentState(repo)
      stopServiceSafe(appCtx)
      return
    }

    val finalState = _queueState.value
    if (finalState.failedSurahIds.isEmpty()) {
      _queueState.update { st ->
        st.copy(
          status = FullDownloadStatus.COMPLETED,
          currentSurahProgressMap = emptyMap(),
          messageAr = "اكتمل تنزيل السور بنجاح (${st.completedCount} من ${st.totalSurahs}).",
          updatedAtMillis = System.currentTimeMillis(),
        )
      }
      repo.clearPersistedQueueJson()
    } else {
      _queueState.update { st ->
        st.copy(
          status = FullDownloadStatus.COMPLETED_WITH_ERRORS,
          currentSurahProgressMap = emptyMap(),
          messageAr = "نجح تنزيل ${st.completedSurahIds.size} سورة وتعذر تنزيل ${st.failedSurahIds.size} سورة.",
          updatedAtMillis = System.currentTimeMillis(),
        )
      }
      persistCurrentState(repo)
    }
    stopServiceSafe(appCtx)
  }

  private fun startOrUpdateService(context: Context, action: String) {
    try {
      val intent = Intent(context, QuranDownloadService::class.java).apply { this.action = action }
      ContextCompat.startForegroundService(context, intent)
    } catch (_: Exception) {
      // Never crash if OS restricts FGS start or POST_NOTIFICATIONS is denied
    }
  }

  private fun stopServiceSafe(context: Context) {
    try {
      context.stopService(Intent(context, QuranDownloadService::class.java))
    } catch (_: Exception) {
      // Safe guard
    }
  }

  private fun persistCurrentState(repo: QuranAudioRepository) {
    val st = _queueState.value
    scope.launch {
      repo.savePersistedQueueJson(encodeQueueJson(st))
    }
  }

  internal fun encodeQueueJson(state: FullDownloadQueueState): String {
    val obj = JSONObject().apply {
      put("status", state.status.name)
      put("reciterKey", state.reciterKey)
      put("reciterName", state.reciterName)
      put("qualityTier", state.qualityTier.id)
      put("totalSurahs", state.totalSurahs)
      put("skippedSurahsCount", state.skippedSurahsCount)
      put("estimatedTotalBytes", state.estimatedTotalBytes)
      put("downloadedBytes", state.downloadedBytes)
      put("wifiOnly", state.wifiOnly)
      put("messageAr", state.messageAr.orEmpty())
      put("updatedAtMillis", state.updatedAtMillis)
      put("targetSurahIds", JSONArray().apply { state.targetSurahIds.forEach { put(it) } })
      put("completedSurahIds", JSONArray().apply { state.completedSurahIds.forEach { put(it) } })
      put("failedSurahIds", JSONArray().apply { state.failedSurahIds.forEach { put(it) } })
    }
    return obj.toString()
  }

  internal fun decodeQueueJson(raw: String): FullDownloadQueueState? {
    return try {
      val obj = JSONObject(raw)
      val statusName = obj.optString("status", FullDownloadStatus.IDLE.name)
      val status = FullDownloadStatus.entries.firstOrNull { it.name == statusName } ?: FullDownloadStatus.IDLE
      val targetArr = obj.optJSONArray("targetSurahIds") ?: JSONArray()
      val completedArr = obj.optJSONArray("completedSurahIds") ?: JSONArray()
      val failedArr = obj.optJSONArray("failedSurahIds") ?: JSONArray()
      FullDownloadQueueState(
        status = status,
        reciterKey = obj.optString("reciterKey", ""),
        reciterName = obj.optString("reciterName", ""),
        qualityTier = AudioQualityTier.fromId(obj.optString("qualityTier")),
        totalSurahs = obj.optInt("totalSurahs", 114).coerceIn(1, 114),
        skippedSurahsCount = obj.optInt("skippedSurahsCount", 0).coerceAtLeast(0),
        estimatedTotalBytes = obj.optLong("estimatedTotalBytes", 0L).coerceAtLeast(0L),
        downloadedBytes = obj.optLong("downloadedBytes", 0L).coerceAtLeast(0L),
        wifiOnly = obj.optBoolean("wifiOnly", true),
        messageAr = obj.optString("messageAr", "").takeIf { it.isNotBlank() },
        updatedAtMillis = obj.optLong("updatedAtMillis", 0L),
        targetSurahIds = (0 until targetArr.length()).mapNotNull { targetArr.optInt(it).takeIf { id -> id in 1..114 } },
        completedSurahIds = (0 until completedArr.length()).mapNotNull { completedArr.optInt(it).takeIf { id -> id in 1..114 } }.toSet(),
        failedSurahIds = (0 until failedArr.length()).mapNotNull { failedArr.optInt(it).takeIf { id -> id in 1..114 } }.toSet(),
      )
    } catch (_: Exception) {
      null
    }
  }

  private const val REQ_RESUME_AFTER_TIMEOUT = 4209
}
