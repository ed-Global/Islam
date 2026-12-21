package com.example

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.example.audio.PlayPauseAction
import com.example.audio.PlayPauseDecisionLogic
import com.example.audio.QuranAudioPlayerController
import com.example.data.AmbientBackgroundRepository
import com.example.model.AudioPlayerUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AmbientPlaybackToggleTest {

  @Test
  fun decisionLogic_toggleFromPausedPrepared_resumes() {
    val action = PlayPauseDecisionLogic.resolveAction(
      activeSurahId = 1,
      isPlaying = false,
      isBuffering = false,
      hasPreparedPlayer = true,
      lastToggleElapsedMs = 0L,
      nowElapsedMs = 1_000L,
    )
    assertEquals(PlayPauseAction.RESUME, action)
  }

  @Test
  fun decisionLogic_toggleFromPausedUnprepared_repreparesAndPlays() {
    val action = PlayPauseDecisionLogic.resolveAction(
      activeSurahId = 2,
      isPlaying = false,
      isBuffering = false,
      hasPreparedPlayer = false,
      lastToggleElapsedMs = 0L,
      nowElapsedMs = 1_000L,
    )
    assertEquals(PlayPauseAction.REPREPARE_AND_PLAY, action)
  }

  @Test
  fun decisionLogic_toggleFromBuffering_pausesImmediately() {
    val action = PlayPauseDecisionLogic.resolveAction(
      activeSurahId = 18,
      isPlaying = false,
      isBuffering = true,
      hasPreparedPlayer = false,
      lastToggleElapsedMs = 0L,
      nowElapsedMs = 1_000L,
    )
    assertEquals(PlayPauseAction.PAUSE, action)
  }

  @Test
  fun decisionLogic_toggleWithNoActiveSurah_playsFirstSurah() {
    val action = PlayPauseDecisionLogic.resolveAction(
      activeSurahId = null,
      isPlaying = false,
      isBuffering = false,
      hasPreparedPlayer = false,
      lastToggleElapsedMs = 0L,
      nowElapsedMs = 1_000L,
    )
    assertEquals(PlayPauseAction.PLAY_FIRST_SURAH, action)
  }

  @Test
  fun decisionLogic_rapidDoubleTap_isDebouncedAndIdempotent() {
    val first = PlayPauseDecisionLogic.resolveAction(
      activeSurahId = 1,
      isPlaying = false,
      isBuffering = false,
      hasPreparedPlayer = true,
      lastToggleElapsedMs = 0L,
      nowElapsedMs = 1_000L,
    )
    val rapidSecond = PlayPauseDecisionLogic.resolveAction(
      activeSurahId = 1,
      isPlaying = true,
      isBuffering = false,
      hasPreparedPlayer = true,
      lastToggleElapsedMs = 1_000L,
      nowElapsedMs = 1_200L,
    )
    val afterWindow = PlayPauseDecisionLogic.resolveAction(
      activeSurahId = 1,
      isPlaying = true,
      isBuffering = false,
      hasPreparedPlayer = true,
      lastToggleElapsedMs = 1_000L,
      nowElapsedMs = 1_000L + PlayPauseDecisionLogic.PLAY_PAUSE_DEBOUNCE_MS,
    )
    assertEquals(PlayPauseAction.RESUME, first)
    assertEquals(PlayPauseAction.IGNORE_DEBOUNCE, rapidSecond)
    assertEquals(PlayPauseAction.PAUSE, afterWindow)
  }

  @Test
  fun controller_toggleFromBufferingWithoutPreparedPlayer_clearsBufferingAndIsDebounced() {
    val app = ApplicationProvider.getApplicationContext<Application>()
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    try {
      val controller = QuranAudioPlayerController(
        application = app,
        scope = scope,
        surahSummariesProvider = { emptyList() },
      )
      val uiStateField = controller.javaClass.getDeclaredField("_uiState").apply { isAccessible = true }
      @Suppress("UNCHECKED_CAST")
      val mutableUiState = uiStateField.get(controller) as MutableStateFlow<AudioPlayerUiState>
      mutableUiState.value = mutableUiState.value.copy(
        activeSurahId = 1,
        activeSurahNameAr = "الفاتحة",
        isPlaying = false,
        isBuffering = true,
        loadingSurahId = 1,
      )

      val firstAction = controller.togglePlayPauseAt(nowElapsedMs = 5_000L)
      assertEquals(PlayPauseAction.PAUSE, firstAction)
      assertFalse(controller.uiState.value.isBuffering)
      assertFalse(controller.uiState.value.isPlaying)
      assertNull(controller.uiState.value.loadingSurahId)

      val rapidSecond = controller.togglePlayPauseAt(nowElapsedMs = 5_100L)
      assertEquals(PlayPauseAction.IGNORE_DEBOUNCE, rapidSecond)
    } finally {
      scope.cancel()
    }
  }

  @Test
  fun controller_resumeWhenNotPrepared_triggersFallbackAndUpdatesStateWithoutSilentNoOp() {
    val app = ApplicationProvider.getApplicationContext<Application>()
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    try {
      val controller = QuranAudioPlayerController(
        application = app,
        scope = scope,
        surahSummariesProvider = { emptyList() },
      )
      val uiStateField = controller.javaClass.getDeclaredField("_uiState").apply { isAccessible = true }
      @Suppress("UNCHECKED_CAST")
      val mutableUiState = uiStateField.get(controller) as MutableStateFlow<AudioPlayerUiState>
      mutableUiState.value = mutableUiState.value.copy(
        activeSurahId = 1,
        activeSurahNameAr = "الفاتحة",
        reciters = emptyList(),
        selectedReciterKey = "missing_reciter",
        isPlaying = false,
        isBuffering = false,
        errorMessage = null,
      )

      val action = controller.togglePlayPauseAt(nowElapsedMs = 10_000L)
      assertEquals(PlayPauseAction.REPREPARE_AND_PLAY, action)
      // Fallback invoked playSurahFromPosition which updates errorMessage/canRetry instead of silent return
      assertTrue(!controller.uiState.value.errorMessage.isNullOrBlank())
      assertFalse(controller.uiState.value.isPlaying)
    } finally {
      scope.cancel()
    }
  }

  @Test
  fun selectingAmbientBackground_doesNotAlterAudioPlaybackState() = runBlocking {
    val app = ApplicationProvider.getApplicationContext<Application>()
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    try {
      val controller = QuranAudioPlayerController(
        application = app,
        scope = scope,
        surahSummariesProvider = { emptyList() },
      )
      val bgRepo = AmbientBackgroundRepository(app)

      val uiStateField = controller.javaClass.getDeclaredField("_uiState").apply { isAccessible = true }
      @Suppress("UNCHECKED_CAST")
      val mutableUiState = uiStateField.get(controller) as MutableStateFlow<AudioPlayerUiState>
      mutableUiState.value = mutableUiState.value.copy(
        activeSurahId = 36,
        activeSurahNameAr = "يس",
        activeAyahId = 12,
        currentPositionMs = 45_000L,
        isPlaying = true,
        isBuffering = false,
      )

      val before = controller.uiState.value
      bgRepo.selectBackground("builtin_lantern")
      val prefsAfterFirst = bgRepo.prefsFlow.first()
      assertEquals("builtin_lantern", prefsAfterFirst.activeId)

      bgRepo.selectBackground("builtin_geometric")
      val prefsAfterSecond = bgRepo.prefsFlow.first()
      assertEquals("builtin_geometric", prefsAfterSecond.activeId)

      val after = controller.uiState.value
      assertEquals(before.activeSurahId, after.activeSurahId)
      assertEquals(before.activeAyahId, after.activeAyahId)
      assertEquals(before.currentPositionMs, after.currentPositionMs)
      assertEquals(before.isPlaying, after.isPlaying)
      assertEquals(before.isBuffering, after.isBuffering)
    } finally {
      scope.cancel()
    }
  }
}
