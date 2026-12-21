package com.example

import com.example.audio.ColdStartPlayFromAyahSequencer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ColdStartPlayFromAyahTest {

  private class FakePlayerAdapter(
    private val prepareResult: Boolean = true,
    private val seekResultMs: Long? = null,
    private val startResult: Boolean = true,
    private val prepareGate: CompletableDeferred<Boolean>? = null,
    private val seekGate: CompletableDeferred<Long?>? = null,
  ) : ColdStartPlayFromAyahSequencer.PlayerAdapter {
    val events = mutableListOf<String>()

    override suspend fun stopAndRelease() {
      events.add("stop")
    }

    override suspend fun prepare(surahId: Int, reciterKey: String, isLocal: Boolean): Boolean {
      events.add("prepare:$surahId:$reciterKey:${if (isLocal) "local" else "stream"}")
      return prepareGate?.await() ?: prepareResult
    }

    override suspend fun seekToAndAwait(positionMs: Long): Long? {
      events.add("seek:$positionMs")
      return seekGate?.await() ?: seekResultMs ?: positionMs
    }

    override fun start(): Boolean {
      events.add("start")
      return startResult
    }
  }

  @Test
  fun canReuseTimings_blocksCrossSurahAndCrossReciterReuse() {
    assertFalse(
      ColdStartPlayFromAyahSequencer.canReuseTimings(
        previousSurahId = 2,
        previousReciterKey = "reciter_a",
        targetSurahId = 36,
        targetReciterKey = "reciter_a",
      ),
    )
    assertFalse(
      ColdStartPlayFromAyahSequencer.canReuseTimings(
        previousSurahId = 36,
        previousReciterKey = "reciter_a",
        targetSurahId = 36,
        targetReciterKey = "reciter_b",
      ),
    )
    assertFalse(
      ColdStartPlayFromAyahSequencer.canReuseTimings(
        previousSurahId = null,
        previousReciterKey = "reciter_a",
        targetSurahId = 36,
        targetReciterKey = "reciter_a",
      ),
    )
    assertTrue(
      ColdStartPlayFromAyahSequencer.canReuseTimings(
        previousSurahId = 36,
        previousReciterKey = "reciter_a",
        targetSurahId = 36,
        targetReciterKey = "reciter_a",
      ),
    )
  }

  @Test
  fun newSurahMiddleAyah_executesStrictOrderAndCommitsAfterStart() = runBlocking {
    val gate = ColdStartPlayFromAyahSequencer.GenerationGate()
    val token = gate.next()
    val player = FakePlayerAdapter()
    val log = mutableListOf<String>()

    val result = ColdStartPlayFromAyahSequencer.execute(
      gate = gate,
      token = token,
      request = ColdStartPlayFromAyahSequencer.Request(
        surahId = 36,
        reciterKey = "alafasy",
        ayahId = 40,
        startMs = 123_450L,
        isLocal = true,
      ),
      player = player,
      onLoadingState = { s, a -> log.add("loading:$s:$a") },
      onCommitStarted = { s, a, pos ->
        log.add("commit:$s:$a:$pos")
        player.events.add("commit:$a")
      },
    )

    assertEquals(ColdStartPlayFromAyahSequencer.Status.STARTED, result.status)
    assertEquals(40, result.committedAyahId)
    assertEquals(123_450L, result.actualStartPositionMs)
    assertEquals(
      listOf("stop", "prepare:36:alafasy:local", "seek:123450", "start", "commit:40"),
      player.events,
    )
    assertEquals(listOf("loading:36:40", "loading:36:null", "commit:36:40:123450"), log)
  }

  @Test
  fun firstAyahAtZeroMs_skipsSeekAndStartsCleanly() = runBlocking {
    val gate = ColdStartPlayFromAyahSequencer.GenerationGate()
    val token = gate.next()
    val player = FakePlayerAdapter()
    var committedAyah: Int? = null

    val result = ColdStartPlayFromAyahSequencer.execute(
      gate = gate,
      token = token,
      request = ColdStartPlayFromAyahSequencer.Request(
        surahId = 1,
        reciterKey = "husary",
        ayahId = 1,
        startMs = 0L,
        isLocal = false,
      ),
      player = player,
      onLoadingState = { _, _ -> },
      onCommitStarted = { _, a, _ -> committedAyah = a },
    )

    assertEquals(ColdStartPlayFromAyahSequencer.Status.STARTED, result.status)
    assertEquals(1, committedAyah)
    assertEquals(listOf("stop", "prepare:1:husary:stream", "start"), player.events)
  }

  @Test
  fun lastAyah_streaming_seeksToExactMs() = runBlocking {
    val gate = ColdStartPlayFromAyahSequencer.GenerationGate()
    val token = gate.next()
    val player = FakePlayerAdapter(seekResultMs = 452_100L)

    val result = ColdStartPlayFromAyahSequencer.execute(
      gate = gate,
      token = token,
      request = ColdStartPlayFromAyahSequencer.Request(
        surahId = 18,
        reciterKey = "minshawi",
        ayahId = 110,
        startMs = 452_000L,
        isLocal = false,
      ),
      player = player,
      onLoadingState = { _, _ -> },
      onCommitStarted = { _, _, _ -> },
    )

    assertEquals(ColdStartPlayFromAyahSequencer.Status.STARTED, result.status)
    assertEquals(110, result.committedAyahId)
    assertEquals(452_100L, result.actualStartPositionMs)
  }

  @Test
  fun rapidConsecutiveRequests_cancelOlderTransitionWithoutStaleCommit() = runBlocking {
    val gate = ColdStartPlayFromAyahSequencer.GenerationGate()
    val slowPrepare = CompletableDeferred<Boolean>()
    val firstPlayer = FakePlayerAdapter(prepareGate = slowPrepare)
    val secondPlayer = FakePlayerAdapter()
    val commits = mutableListOf<String>()

    val firstToken = gate.next()
    val firstJob = async(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
      ColdStartPlayFromAyahSequencer.execute(
        gate = gate,
        token = firstToken,
        request = ColdStartPlayFromAyahSequencer.Request(2, "alafasy", 255, 1_000_000L, isLocal = true),
        player = firstPlayer,
        onLoadingState = { _, _ -> },
        onCommitStarted = { s, a, _ -> commits.add("$s:$a") },
      )
    }

    // Before first finishes preparing, user switches to Surah 67 ayah 5
    val secondToken = gate.next()
    val secondResult = ColdStartPlayFromAyahSequencer.execute(
      gate = gate,
      token = secondToken,
      request = ColdStartPlayFromAyahSequencer.Request(67, "alafasy", 5, 42_000L, isLocal = true),
      player = secondPlayer,
      onLoadingState = { _, _ -> },
      onCommitStarted = { s, a, _ -> commits.add("$s:$a") },
    )

    // First prepare now completes late -> must be discarded cleanly!
    slowPrepare.complete(true)
    val firstResult = firstJob.await()

    assertEquals(ColdStartPlayFromAyahSequencer.Status.CANCELLED, firstResult.status)
    assertNull(firstResult.committedAyahId)
    assertEquals(ColdStartPlayFromAyahSequencer.Status.STARTED, secondResult.status)
    assertEquals(listOf("67:5"), commits)
    assertEquals("stop", firstPlayer.events.last())
  }

  @Test
  fun failedPrepare_clearsLoadingAndDoesNotCommitAyah() = runBlocking {
    val gate = ColdStartPlayFromAyahSequencer.GenerationGate()
    val token = gate.next()
    val player = FakePlayerAdapter(prepareResult = false)
    val loadingEvents = mutableListOf<Int?>()
    var committed = false

    val result = ColdStartPlayFromAyahSequencer.execute(
      gate = gate,
      token = token,
      request = ColdStartPlayFromAyahSequencer.Request(36, "alafasy", 12, 30_000L, isLocal = false),
      player = player,
      onLoadingState = { _, a -> loadingEvents.add(a) },
      onCommitStarted = { _, _, _ -> committed = true },
    )

    assertEquals(ColdStartPlayFromAyahSequencer.Status.FAILED_PREPARE, result.status)
    assertFalse(committed)
    assertEquals(listOf(12, null), loadingEvents)
  }
}
