package com.example

import com.example.model.AudioRepeatMode
import com.example.model.SurahDownloadProgress
import com.example.model.WhatsNewReleases
import com.example.ui.components.QuranPlayerBarLogic
import com.example.ui.components.QuranPlayerDownloadVisual
import com.example.ui.components.QuranPlayerLayoutMode
import com.example.ui.components.QuranPlayerSeekDragState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuranPlayerBarLogicTest {

  @Test
  fun layoutModeFor_handlesRequiredWidthsAndShortHeights() {
    assertEquals(QuranPlayerLayoutMode.COMPACT, QuranPlayerBarLogic.layoutModeFor(320f, 640f))
    assertEquals(QuranPlayerLayoutMode.COMPACT, QuranPlayerBarLogic.layoutModeFor(360f, 780f))
    assertEquals(QuranPlayerLayoutMode.COMPACT, QuranPlayerBarLogic.layoutModeFor(412f, 915f))
    assertEquals(QuranPlayerLayoutMode.WIDE, QuranPlayerBarLogic.layoutModeFor(600f, 800f))
    assertEquals(QuranPlayerLayoutMode.WIDE, QuranPlayerBarLogic.layoutModeFor(840f, 900f))
    assertEquals(QuranPlayerLayoutMode.WIDE, QuranPlayerBarLogic.layoutModeFor(600f, 400f))

    // Short height cases (< 400dp) fall back to COMPACT per contract, while flagged as compact landscape when width >= 600dp
    assertEquals(QuranPlayerLayoutMode.COMPACT, QuranPlayerBarLogic.layoutModeFor(600f, 399f))
    assertEquals(QuranPlayerLayoutMode.COMPACT, QuranPlayerBarLogic.layoutModeFor(840f, 360f))
    assertTrue(QuranPlayerBarLogic.isCompactLandscape(600f, 399f))
    assertTrue(QuranPlayerBarLogic.isCompactLandscape(840f, 360f))
    assertFalse(QuranPlayerBarLogic.isCompactLandscape(840f, 400f))
    assertFalse(QuranPlayerBarLogic.isCompactLandscape(412f, 360f))
  }

  @Test
  fun formatPlayerTime_handlesZeroSecondsMinutesHoursAndNegatives() {
    assertEquals("00:00", QuranPlayerBarLogic.formatPlayerTime(0L))
    assertEquals("00:00", QuranPlayerBarLogic.formatPlayerTime(-5_000L))
    assertEquals("00:09", QuranPlayerBarLogic.formatPlayerTime(9_000L))
    assertEquals("01:05", QuranPlayerBarLogic.formatPlayerTime(65_000L))
    assertEquals("59:59", QuranPlayerBarLogic.formatPlayerTime(3_599_000L))
    assertEquals("1:00:00", QuranPlayerBarLogic.formatPlayerTime(3_600_000L))
    assertEquals("2:03:04", QuranPlayerBarLogic.formatPlayerTime(7_384_000L))

    // Safe zero-duration progress fraction (no divide-by-zero)
    assertEquals(0f, QuranPlayerBarLogic.progressFraction(10_000L, 0L), 0.0001f)
    assertEquals(0f, QuranPlayerBarLogic.progressFraction(10_000L, -100L), 0.0001f)
    assertEquals(0.5f, QuranPlayerBarLogic.progressFraction(50_000L, 100_000L), 0.0001f)
    assertEquals(1f, QuranPlayerBarLogic.progressFraction(200_000L, 100_000L), 0.0001f)
  }

  @Test
  fun ayahProgressLabel_formatsExpectedArabicTextAndHandlesInvalidInputs() {
    assertEquals("الآية ٣ من ٧", QuranPlayerBarLogic.ayahProgressLabel(3, 7))
    assertEquals("الآية ٣٦ من ٨٣", QuranPlayerBarLogic.ayahProgressLabel(36, 83))
    assertEquals("الآية ٧ من ٧", QuranPlayerBarLogic.ayahProgressLabel(12, 7))
    assertEquals("الآية ٥", QuranPlayerBarLogic.ayahProgressLabel(5, null))
    assertNull(QuranPlayerBarLogic.ayahProgressLabel(null, 7))
    assertNull(QuranPlayerBarLogic.ayahProgressLabel(0, 7))
  }

  @Test
  fun repeatModeLabelAndDescription_coverAllModes() {
    assertEquals("بدون تكرار", QuranPlayerBarLogic.repeatModeChipLabel(AudioRepeatMode.OFF))
    assertEquals("تكرار نفس السورة", QuranPlayerBarLogic.repeatModeChipLabel(AudioRepeatMode.REPEAT_SURAH))
    assertEquals("تكرار الكل", QuranPlayerBarLogic.repeatModeChipLabel(AudioRepeatMode.REPEAT_ALL))

    assertTrue(QuranPlayerBarLogic.repeatModeContentDescription(AudioRepeatMode.OFF).contains("متوقف"))
    assertTrue(QuranPlayerBarLogic.repeatModeContentDescription(AudioRepeatMode.REPEAT_SURAH).contains("تكرار نفس السورة"))
    assertTrue(QuranPlayerBarLogic.repeatModeContentDescription(AudioRepeatMode.REPEAT_ALL).contains("تكرار الكل"))
  }

  @Test
  fun downloadDisplayFor_mapsNotDownloadedDownloadingAndDownloadedStates() {
    val notDownloaded = QuranPlayerBarLogic.downloadDisplayFor(
      surahNameAr = "يس",
      isDownloaded = false,
      downloadProgress = null,
    )
    assertEquals(QuranPlayerDownloadVisual.NOT_DOWNLOADED, notDownloaded.visual)
    assertTrue(notDownloaded.contentDescriptionAr.contains("تنزيل"))

    val downloading = QuranPlayerBarLogic.downloadDisplayFor(
      surahNameAr = "يس",
      isDownloaded = false,
      downloadProgress = SurahDownloadProgress(
        reciterKey = "r1",
        surahId = 36,
        progressFraction = 0.5f,
        bytesDownloaded = 50L,
        totalBytes = 100L,
        isActive = true,
      ),
    )
    assertEquals(QuranPlayerDownloadVisual.DOWNLOADING, downloading.visual)
    assertEquals(0.5f, downloading.progressFraction ?: -1f, 0.001f)
    assertTrue(downloading.contentDescriptionAr.contains("جارٍ تنزيل"))

    val downloaded = QuranPlayerBarLogic.downloadDisplayFor(
      surahNameAr = "يس",
      isDownloaded = true,
      downloadProgress = null,
    )
    assertEquals(QuranPlayerDownloadVisual.DOWNLOADED, downloaded.visual)
    assertTrue(downloaded.contentDescriptionAr.contains("محمّلة"))
  }

  @Test
  fun seekDragState_defersSeekUntilFingerLiftAndClampsBounds() {
    val initial = QuranPlayerSeekDragState()
    assertEquals(10_000L, initial.displayedPositionMs(playerPositionMs = 10_000L, durationMs = 60_000L))

    // Finger lift when never dragged emits null target
    val (_, idleCommit) = initial.onDragFinished(durationMs = 60_000L)
    assertNull(idleCommit)

    // During drag, display follows drag position while player position remains unchanged
    val dragging = initial.onDragChange(newPositionMs = 42_000L, durationMs = 60_000L)
    assertTrue(dragging.isDragging)
    assertEquals(42_000L, dragging.displayedPositionMs(playerPositionMs = 10_000L, durationMs = 60_000L))

    // Out-of-bounds drag clamps safely to 0..duration
    val over = dragging.onDragChange(newPositionMs = 99_000L, durationMs = 60_000L)
    assertEquals(60_000L, over.displayedPositionMs(playerPositionMs = 10_000L, durationMs = 60_000L))
    val under = over.onDragChange(newPositionMs = -5_000L, durationMs = 60_000L)
    assertEquals(0L, under.displayedPositionMs(playerPositionMs = 10_000L, durationMs = 60_000L))

    // Commit happens strictly on finger lift
    val finalDrag = under.onDragChange(newPositionMs = 33_500L, durationMs = 60_000L)
    val (afterLift, seekTarget) = finalDrag.onDragFinished(durationMs = 60_000L)
    assertFalse(afterLift.isDragging)
    assertEquals(33_500L, seekTarget)
    assertEquals(10_000L, afterLift.displayedPositionMs(playerPositionMs = 10_000L, durationMs = 60_000L))

    // Reset clears mid-drag state cleanly (e.g. surah auto-advance)
    val resetState = finalDrag.reset()
    assertFalse(resetState.isDragging)
    assertEquals(0L, resetState.dragPositionMs)
  }

  @Test
  fun shouldIgnorePreSeekPosition_guardsOnlyWhileSeekingUntilLandedOrExpired() {
    val now = 10_000L
    val until = 11_200L
    // Stale position far from target within guard window is ignored
    assertTrue(
      com.example.audio.QuranAudioLogic.shouldIgnorePreSeekPosition(
        reportedPosMs = 5_000L,
        pendingTargetMs = 60_000L,
        pendingUntilMs = until,
        nowMs = now,
      ),
    )
    // Position close to target clears guard
    assertFalse(
      com.example.audio.QuranAudioLogic.shouldIgnorePreSeekPosition(
        reportedPosMs = 59_200L,
        pendingTargetMs = 60_000L,
        pendingUntilMs = until,
        nowMs = now,
      ),
    )
    // Expired guard window resumes normal tracking
    assertFalse(
      com.example.audio.QuranAudioLogic.shouldIgnorePreSeekPosition(
        reportedPosMs = 5_000L,
        pendingTargetMs = 60_000L,
        pendingUntilMs = until,
        nowMs = until,
      ),
    )
    // No pending seek never ignores
    assertFalse(
      com.example.audio.QuranAudioLogic.shouldIgnorePreSeekPosition(
        reportedPosMs = 5_000L,
        pendingTargetMs = -1L,
        pendingUntilMs = until,
        nowMs = now,
      ),
    )
  }

  @Test
  fun whatsNewForCurrentVersion_matchesNewPlayerBarRelease() {
    val currentRelease = WhatsNewReleases.forVersion(BuildConfig.VERSION_NAME)
    assertEquals(BuildConfig.VERSION_NAME, currentRelease.versionName)
    assertEquals(WhatsNewReleases.releases.first().versionName, currentRelease.versionName)
    assertTrue(currentRelease.features.size in 2..3)
  }
}
