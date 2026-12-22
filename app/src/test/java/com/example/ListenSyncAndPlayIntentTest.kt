package com.example

import android.app.Application
import android.content.Context
import android.media.AudioManager
import android.media.MediaPlayer
import androidx.test.core.app.ApplicationProvider
import com.example.audio.ListenMissingTimingsAction
import com.example.audio.ListenSyncStateLogic
import com.example.audio.PendingPlaybackIntent
import com.example.audio.QuranAudioPlayerController
import com.example.audio.SyncAccuracyReport
import com.example.audio.SyncDiagnosticsLogic
import com.example.model.AudioPlayerUiState
import com.example.model.AudioQualityTier
import com.example.model.AyahTimingEntry
import com.example.model.DownloadedSurahAudio
import com.example.model.QuranReciterMoshaf
import com.example.model.ReciterAudioSource
import com.example.model.WhatsNewReleases
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ListenSyncAndPlayIntentTest {

  private fun sampleReciter(
    key: String = "mp3q_1",
    name: String = "مشاري العفاسي",
    riwayah: String = "حفص عن عاصم",
  ) = QuranReciterMoshaf(
    key = key,
    source = ReciterAudioSource.MP3QURAN,
    reciterName = name,
    riwayahName = riwayah,
    moshafId = 1,
    serverUrl = "https://server.example.com/afs/",
  )

  private fun sampleDownloaded(
    reciterKey: String = "mp3q_1",
    reciterName: String = "مشاري العفاسي",
    riwayah: String = "حفص عن عاصم",
  ) = DownloadedSurahAudio(
    id = "dl_1",
    reciterKey = reciterKey,
    reciterName = reciterName,
    riwayahName = riwayah,
    surahId = 93,
    surahNameAr = "الضحى",
    qualityTier = AudioQualityTier.HIGH,
    bitrateKbps = 128,
    fileName = "093.mp3",
    fileSizeBytes = 500_000L,
    downloadedAtMillis = 1_700_000_000_000L,
  )

  @Test
  fun mergePrefetchedSync_preservesLivePlaybackFieldsAndComputesAyahFromCurrentPosition() {
    val timings = listOf(
      AyahTimingEntry(surahId = 93, ayahId = 1, startMs = 2_000L, endMs = 6_000L),
      AyahTimingEntry(surahId = 93, ayahId = 2, startMs = 6_000L, endMs = 11_000L),
      AyahTimingEntry(surahId = 93, ayahId = 3, startMs = 11_000L, endMs = 16_000L),
    )
    // Simulate live state AFTER MediaPlayer.onPrepared has flipped buffering->false, playing->true, duration->50_000L
    val liveState = AudioPlayerUiState(
      activeSurahId = 93,
      selectedReciterKey = "mp3q_1",
      isBuffering = false,
      isPlaying = true,
      durationMs = 50_000L,
      currentPositionMs = 7_500L,
      loadingSurahId = null,
      loadingAyahId = null,
      syncUnavailableReason = SyncDiagnosticsLogic.UNAVAILABLE_SYNC_MESSAGE_AR,
    )

    val merged = ListenSyncStateLogic.mergePrefetchedSyncIntoUiState(
      current = liveState,
      isGenerationCurrent = true,
      expectedSurahId = 93,
      expectedReciterKey = "mp3q_1",
      currentReciterKey = "mp3q_1",
      timings = timings,
      unavailableReason = null,
    )

    assertFalse(merged.isBuffering)
    assertTrue(merged.isPlaying)
    assertEquals(50_000L, merged.durationMs)
    assertEquals(7_500L, merged.currentPositionMs)
    assertNull(merged.loadingSurahId)
    assertNull(merged.loadingAyahId)
    assertEquals(2, merged.activeAyahId)
    assertEquals(timings, merged.activeAyahTimings)
    assertNull(merged.syncUnavailableReason)
  }

  @Test
  fun mergePrefetchedSync_rejectsStaleGenerationSurahReciterOrPerAyah() {
    val timings = listOf(AyahTimingEntry(surahId = 93, ayahId = 1, startMs = 0L, endMs = 4_000L))
    val live = AudioPlayerUiState(
      activeSurahId = 93,
      selectedReciterKey = "mp3q_1",
      isBuffering = false,
      isPlaying = true,
      durationMs = 40_000L,
      currentPositionMs = 1_000L,
    )

    assertSame(
      live,
      ListenSyncStateLogic.mergePrefetchedSyncIntoUiState(
        current = live,
        isGenerationCurrent = false,
        expectedSurahId = 93,
        expectedReciterKey = "mp3q_1",
        currentReciterKey = "mp3q_1",
        timings = timings,
        unavailableReason = null,
      ),
    )
    assertSame(
      live,
      ListenSyncStateLogic.mergePrefetchedSyncIntoUiState(
        current = live,
        isGenerationCurrent = true,
        expectedSurahId = 108,
        expectedReciterKey = "mp3q_1",
        currentReciterKey = "mp3q_1",
        timings = timings,
        unavailableReason = null,
      ),
    )
    assertSame(
      live,
      ListenSyncStateLogic.mergePrefetchedSyncIntoUiState(
        current = live,
        isGenerationCurrent = true,
        expectedSurahId = 93,
        expectedReciterKey = "mp3q_other",
        currentReciterKey = "mp3q_1",
        timings = timings,
        unavailableReason = null,
      ),
    )
    val perAyahLive = live.copy(isPerAyahLocalPlayback = true)
    assertSame(
      perAyahLive,
      ListenSyncStateLogic.mergePrefetchedSyncIntoUiState(
        current = perAyahLive,
        isGenerationCurrent = true,
        expectedSurahId = 93,
        expectedReciterKey = "mp3q_1",
        currentReciterKey = "mp3q_1",
        timings = timings,
        unavailableReason = null,
      ),
    )
  }

  @Test
  fun mergePrefetchedSync_unavailableReasonDoesNotRevertIsBufferingOrIsPlaying() {
    val live = AudioPlayerUiState(
      activeSurahId = 93,
      selectedReciterKey = "mp3q_1",
      isBuffering = false,
      isPlaying = true,
      durationMs = 50_000L,
      currentPositionMs = 12_000L,
    )
    val merged = ListenSyncStateLogic.mergePrefetchedSyncIntoUiState(
      current = live,
      isGenerationCurrent = true,
      expectedSurahId = 93,
      expectedReciterKey = "mp3q_1",
      currentReciterKey = "mp3q_1",
      timings = emptyList(),
      unavailableReason = SyncDiagnosticsLogic.UNAVAILABLE_SYNC_MESSAGE_AR,
    )

    assertFalse(merged.isBuffering)
    assertTrue(merged.isPlaying)
    assertEquals(50_000L, merged.durationMs)
    assertEquals(12_000L, merged.currentPositionMs)
    assertEquals(SyncDiagnosticsLogic.UNAVAILABLE_SYNC_MESSAGE_AR, merged.syncUnavailableReason)
  }

  @Test
  fun evaluateTimingTailForPlayback_acceptsShortSurahTailAndRejectsOverrunLargeTailAndZero() {
    // 50s file, 48.2s timing end -> tail 1.8s <= max(0.25s, 4s) = 4s -> accepted
    val acceptedShortTail = SyncDiagnosticsLogic.evaluateTimingTailForPlayback(48_200L, 50_000L)
    assertTrue(acceptedShortTail.accepted)
    assertNull(acceptedShortTail.rejectionReasonAr)

    // Timing end exceeds file by 1.2s (> 1.0s max overrun) -> rejected
    val rejectedOverrun = SyncDiagnosticsLogic.evaluateTimingTailForPlayback(51_200L, 50_000L)
    assertFalse(rejectedOverrun.accepted)
    assertNotNull(rejectedOverrun.rejectionReasonAr)
    assertTrue(rejectedOverrun.rejectionReasonAr!!.contains("51200"))
    assertTrue(rejectedOverrun.rejectionReasonAr!!.contains("50000"))

    // Excessively large trailing gap: 50s file, 40s timing end (gap 10s > 4s) -> rejected
    val rejectedLargeTailShort = SyncDiagnosticsLogic.evaluateTimingTailForPlayback(40_000L, 50_000L)
    assertFalse(rejectedLargeTailShort.accepted)
    assertNotNull(rejectedLargeTailShort.rejectionReasonAr)

    // Long file (1,000s): 0.5% = 5,000ms > 4,000ms; 4.5s tail accepted, 6s tail rejected
    assertTrue(SyncDiagnosticsLogic.evaluateTimingTailForPlayback(995_500L, 1_000_000L).accepted)
    assertFalse(SyncDiagnosticsLogic.evaluateTimingTailForPlayback(994_000L, 1_000_000L).accepted)

    // Zero or negative values -> rejected
    assertFalse(SyncDiagnosticsLogic.evaluateTimingTailForPlayback(0L, 50_000L).accepted)
    assertFalse(SyncDiagnosticsLogic.evaluateTimingTailForPlayback(48_000L, 0L).accepted)
    assertFalse(SyncDiagnosticsLogic.evaluateTimingTailForPlayback(-5L, 50_000L).accepted)
  }

  @Test
  fun resolveListenMissingTimingsAction_coversPerAyahFallbackOfflineAndUnavailable() {
    assertEquals(
      ListenMissingTimingsAction.FALLBACK_PER_AYAH_ONLINE,
      ListenSyncStateLogic.resolveListenMissingTimingsAction(
        isOfflineMode = false,
        isNetworkAvailable = true,
        isPlayingLocalFile = false,
        supportsPerAyah = true,
      ),
    )
    assertEquals(
      ListenMissingTimingsAction.SHOW_OFFLINE_MESSAGE,
      ListenSyncStateLogic.resolveListenMissingTimingsAction(
        isOfflineMode = true,
        isNetworkAvailable = true,
        isPlayingLocalFile = true,
        supportsPerAyah = true,
      ),
    )
    assertEquals(
      ListenMissingTimingsAction.SHOW_OFFLINE_MESSAGE,
      ListenSyncStateLogic.resolveListenMissingTimingsAction(
        isOfflineMode = false,
        isNetworkAvailable = false,
        isPlayingLocalFile = true,
        supportsPerAyah = true,
      ),
    )
    assertEquals(
      ListenMissingTimingsAction.SHOW_UNAVAILABLE_MESSAGE,
      ListenSyncStateLogic.resolveListenMissingTimingsAction(
        isOfflineMode = false,
        isNetworkAvailable = true,
        isPlayingLocalFile = true,
        supportsPerAyah = true,
      ),
    )
    assertEquals(
      ListenMissingTimingsAction.SHOW_UNAVAILABLE_MESSAGE,
      ListenSyncStateLogic.resolveListenMissingTimingsAction(
        isOfflineMode = false,
        isNetworkAvailable = true,
        isPlayingLocalFile = false,
        supportsPerAyah = false,
      ),
    )
    assertTrue(ListenSyncStateLogic.OFFLINE_SYNC_UNAVAILABLE_MESSAGE_AR.contains("دون اتصال"))
  }

  @Test
  fun resolveReciterForDownloadedPlayback_matchesKeyOrExactNameWithoutCrossingReciters() {
    val reciterA = sampleReciter(key = "mp3q_1", name = "مشاري العفاسي", riwayah = "حفص عن عاصم")
    val reciterB = sampleReciter(key = "qc_7", name = "ماهر المعيقلي", riwayah = "حفص عن عاصم")

    val exactKey = ListenSyncStateLogic.resolveReciterForDownloadedPlayback(
      reciters = listOf(reciterA, reciterB),
      item = sampleDownloaded(reciterKey = "mp3q_1", reciterName = "مشاري العفاسي"),
      selectedReciterKey = "qc_7",
    )
    assertEquals(reciterA, exactKey)

    val byName = ListenSyncStateLogic.resolveReciterForDownloadedPlayback(
      reciters = listOf(reciterA, reciterB),
      item = sampleDownloaded(reciterKey = "legacy_key", reciterName = "مشاري العفاسي"),
      selectedReciterKey = "qc_7",
    )
    assertEquals(reciterA, byName)

    val noCrossMatch = ListenSyncStateLogic.resolveReciterForDownloadedPlayback(
      reciters = listOf(reciterB),
      item = sampleDownloaded(reciterKey = "legacy_key", reciterName = "قارئ غير موجود"),
      selectedReciterKey = "qc_7",
    )
    assertNull(noCrossMatch)
  }

  @Test
  fun controller_pendingPlayPauseIntentDuringBuffering_andAudioFocusRejection() {
    val app = ApplicationProvider.getApplicationContext<Application>()
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    try {
      val controller = QuranAudioPlayerController(
        application = app,
        scope = scope,
        surahSummariesProvider = { emptyList() },
      )
      val cls = controller.javaClass
      @Suppress("UNCHECKED_CAST")
      val mutableUiState = cls.getDeclaredField("_uiState").apply { isAccessible = true }
        .get(controller) as MutableStateFlow<AudioPlayerUiState>
      val pendingIntentField = cls.getDeclaredField("pendingUserIntent").apply { isAccessible = true }
      val mpField = cls.getDeclaredField("mediaPlayer").apply { isAccessible = true }
      val preparedField = cls.getDeclaredField("isPlayerPrepared").apply { isAccessible = true }
      val jobField = cls.getDeclaredField("playbackJob").apply { isAccessible = true }

      // Case 1: pause while buffering/preparing records PAUSE intent and clears spinner
      mutableUiState.value = mutableUiState.value.copy(
        activeSurahId = 93,
        activeSurahNameAr = "الضحى",
        isPlaying = false,
        isBuffering = true,
        loadingSurahId = 93,
      )
      preparedField.setBoolean(controller, false)
      controller.pausePlayback()
      assertEquals(PendingPlaybackIntent.PAUSE, pendingIntentField.get(controller))
      assertFalse(controller.uiState.value.isBuffering)
      assertFalse(controller.uiState.value.isPlaying)

      // Case 2: resume while active prepareAsync is in flight records PLAY intent and shows buffering
      val dummyMp = MediaPlayer()
      val activeJob = Job()
      mpField.set(controller, dummyMp)
      preparedField.setBoolean(controller, false)
      jobField.set(controller, activeJob)
      controller.resumePlayback()
      assertEquals(PendingPlaybackIntent.PLAY, pendingIntentField.get(controller))
      assertTrue(controller.uiState.value.isBuffering)

      // Case 3: resume when prepared & audio focus rejected updates uiState with Arabic error
      val audioManager = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
      Shadows.shadowOf(audioManager).setNextFocusRequestResponse(AudioManager.AUDIOFOCUS_REQUEST_FAILED)
      preparedField.setBoolean(controller, true)
      controller.resumePlayback()
      assertFalse(controller.uiState.value.isPlaying)
      assertFalse(controller.uiState.value.isBuffering)
      assertEquals(PendingPlaybackIntent.NONE, pendingIntentField.get(controller))
      assertTrue(controller.uiState.value.errorMessage?.contains("أولوية الصوت") == true)

      activeJob.cancel()
      dummyMp.release()
      mpField.set(controller, null)
    } finally {
      scope.cancel()
    }
  }

  @Test
  fun formatReportText_includesNumericSyncRejectionReasonWhenMismatch() {
    val mismatch = SyncDiagnosticsLogic.evaluateTimingDurationMatch(52_000L, 50_000L)
    assertFalse(mismatch.matchesWithinHalfPercent)
    val report = SyncAccuracyReport(
      surahId = 93,
      surahNameAr = "الضحى",
      reciterName = "مشاري العفاسي",
      audioModeLabelAr = "ملف سورة كاملة (قديم)",
      headerAnalysis = com.example.audio.Mp3HeaderAnalysis("MP3", false, false, false, 128, 128, 10),
      playerReportedDurationMs = 50_000L,
      extractorActualDurationMs = 50_000L,
      durationDiffMs = 0L,
      timingMatch = mismatch,
      seekPoints = emptyList(),
      driftGrowsWithPosition = false,
      speedResults = emptyList(),
      rootCauseSummaryAr = "اختبار",
    )
    val text = SyncDiagnosticsLogic.formatReportText(report)
    assertTrue(text.contains("سبب رفض المزامنة:"))
    assertTrue(text.contains("52000"))
    assertTrue(text.contains("50000"))
    assertTrue(text.contains("2000"))
  }

  @Test
  fun whatsNewReleases_containsCurrentBuildVersionFirst() {
    val first = WhatsNewReleases.releases.first()
    assertEquals(BuildConfig.VERSION_NAME, first.versionName)
    assertEquals(first.versionName, WhatsNewReleases.forVersion(BuildConfig.VERSION_NAME).versionName)
    assertTrue(first.features.size in 2..3)
  }
}
