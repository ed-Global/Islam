package com.example.audio

import java.util.concurrent.atomic.AtomicLong

/**
 * Pure-JVM deterministic sequencer for cold-start "play from ayah" transitions (e.g. switching from
 * Surah A to Surah B and immediately requesting a middle/first/last ayah).
 *
 * Guarantees strict step ordering without fixed `delay()` calls:
 *   1. Increment monotonic generation token and cancel/stop previous playback.
 *   2. Resolve surah audio track + ayah timings (checking generation after suspend point).
 *   3. Wait for player readiness (`prepare`).
 *   4. Wait for exact seek completion (`seekToMs`) when `startMs > 0L`.
 *   5. Start playback (`start`).
 *   6. Only THEN emit the active ayah state.
 */
object ColdStartPlayFromAyahSequencer {

  data class Request(
    val surahId: Int,
    val reciterKey: String,
    val ayahId: Int,
    val startMs: Long,
    val isLocal: Boolean,
  )

  data class StepResult(
    val generation: Long,
    val status: Status,
    val committedAyahId: Int? = null,
    val actualStartPositionMs: Long = 0L,
  )

  enum class Status {
    STARTED,
    CANCELLED,
    FAILED_PREPARE,
    FAILED_SEEK,
    FAILED_START,
  }

  interface PlayerAdapter {
    suspend fun stopAndRelease()
    suspend fun prepare(surahId: Int, reciterKey: String, isLocal: Boolean): Boolean
    suspend fun seekToAndAwait(positionMs: Long): Long?
    fun start(): Boolean
  }

  class GenerationGate {
    private val counter = AtomicLong(0L)

    fun next(): Long = counter.incrementAndGet()

    fun current(): Long = counter.get()

    fun isCurrent(token: Long): Boolean = counter.get() == token
  }

  /**
   * Decides whether cached `activeAyahTimings` belong to the target `(surahId, reciterKey)`.
   * Crucially takes the PREVIOUS `surahId` captured BEFORE updating UI state to the new surah!
   */
  fun canReuseTimings(
    previousSurahId: Int?,
    previousReciterKey: String,
    targetSurahId: Int,
    targetReciterKey: String,
  ): Boolean {
    return previousSurahId != null &&
      previousSurahId == targetSurahId &&
      previousReciterKey.isNotBlank() &&
      previousReciterKey == targetReciterKey
  }

  /**
   * Executes the deterministic cold-start sequence against [player].
   * Every async boundary checks [gate.isCurrent(token)] so rapid consecutive requests cancel
   * older transitions cleanly without mutating shared active ayah state.
   */
  suspend fun execute(
    gate: GenerationGate,
    token: Long,
    request: Request,
    player: PlayerAdapter,
    onLoadingState: (surahId: Int, ayahId: Int?) -> Unit,
    onCommitStarted: (surahId: Int, ayahId: Int, positionMs: Long) -> Unit,
  ): StepResult {
    if (!gate.isCurrent(token)) {
      return StepResult(generation = token, status = Status.CANCELLED)
    }

    onLoadingState(request.surahId, request.ayahId)
    player.stopAndRelease()
    if (!gate.isCurrent(token)) {
      return StepResult(generation = token, status = Status.CANCELLED)
    }

    val prepared = player.prepare(
      surahId = request.surahId,
      reciterKey = request.reciterKey,
      isLocal = request.isLocal,
    )
    if (!gate.isCurrent(token)) {
      player.stopAndRelease()
      return StepResult(generation = token, status = Status.CANCELLED)
    }
    if (!prepared) {
      onLoadingState(request.surahId, null)
      return StepResult(generation = token, status = Status.FAILED_PREPARE)
    }

    val targetPosMs = request.startMs.coerceAtLeast(0L)
    val postSeekPosMs = if (targetPosMs > 0L) {
      val sought = player.seekToAndAwait(targetPosMs)
      if (!gate.isCurrent(token)) {
        player.stopAndRelease()
        return StepResult(generation = token, status = Status.CANCELLED)
      }
      if (sought == null) {
        onLoadingState(request.surahId, null)
        return StepResult(generation = token, status = Status.FAILED_SEEK)
      }
      sought
    } else {
      0L
    }

    val started = player.start()
    if (!gate.isCurrent(token)) {
      player.stopAndRelease()
      return StepResult(generation = token, status = Status.CANCELLED)
    }
    if (!started) {
      onLoadingState(request.surahId, null)
      return StepResult(generation = token, status = Status.FAILED_START)
    }

    onLoadingState(request.surahId, null)
    onCommitStarted(request.surahId, request.ayahId, postSeekPosMs)
    return StepResult(
      generation = token,
      status = Status.STARTED,
      committedAyahId = request.ayahId,
      actualStartPositionMs = postSeekPosMs,
    )
  }
}
