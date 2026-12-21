package com.example

import com.example.ui.util.AyahScrollCentering
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AyahScrollCenteringTest {

  @Test
  fun standaloneItem_centersVerticallyInViewport() {
    val offset = AyahScrollCentering.computeStandaloneItemScrollOffset(
      viewportHeightPx = 1000,
      itemHeightPx = 200,
    )
    // itemTop = -offset => 400, itemCenter = 500 (viewport center)
    assertEquals(-400, offset)
  }

  @Test
  fun standaloneItem_longAyahAnchorsNearTop() {
    val offset = AyahScrollCentering.computeStandaloneItemScrollOffset(
      viewportHeightPx = 1000,
      itemHeightPx = 920,
    )
    // Long ayah (>= 80% viewport) starts slightly below top edge so opening lines are visible
    assertEquals(-80, offset)
  }

  @Test
  fun paragraphChunk_startMiddleAndEndOfPageCenterCorrectly() {
    val viewport = 1000
    val headerPx = 80
    val totalChunkHeight = 2400

    // Ayah near start of chunk
    val startOffset = AyahScrollCentering.computeParagraphAyahScrollOffset(
      viewportHeightPx = viewport,
      chunkHeaderOffsetPx = headerPx,
      ayahTopPx = 0f,
      ayahBottomPx = 120f,
      totalItemHeightPx = totalChunkHeight,
    )
    // midpoint = 80 + 60 = 140 => 140 - 500 = -360
    assertEquals(-360, startOffset)

    // Ayah near middle of chunk
    val middleOffset = AyahScrollCentering.computeParagraphAyahScrollOffset(
      viewportHeightPx = viewport,
      chunkHeaderOffsetPx = headerPx,
      ayahTopPx = 1000f,
      ayahBottomPx = 1160f,
      totalItemHeightPx = totalChunkHeight,
    )
    // midpoint = 80 + 1080 = 1160 => 1160 - 500 = 660
    assertEquals(660, middleOffset)

    // Ayah near end of chunk
    val endOffset = AyahScrollCentering.computeParagraphAyahScrollOffset(
      viewportHeightPx = viewport,
      chunkHeaderOffsetPx = headerPx,
      ayahTopPx = 2000f,
      ayahBottomPx = 2160f,
      totalItemHeightPx = totalChunkHeight,
    )
    // midpoint = 80 + 2080 = 2160 => 2160 - 500 = 1660
    assertEquals(1660, endOffset)
  }

  @Test
  fun paragraphChunk_ayahAdDaynStyleLongVerse_anchorsOpeningLinesNearTop() {
    val viewport = 1000
    val headerPx = 60
    // Simulates Ayah ad-Dayn (2:282) spanning ~1300px (> 80% of 1000px viewport)
    val offset = AyahScrollCentering.computeParagraphAyahScrollOffset(
      viewportHeightPx = viewport,
      chunkHeaderOffsetPx = headerPx,
      ayahTopPx = 300f,
      ayahBottomPx = 1600f,
      totalItemHeightPx = 1800,
    )
    // safeTop = 360, anchor = 360 - 140 = 220 (opening line sits at 14% from viewport top)
    assertEquals(220, offset)
  }

  @Test
  fun paragraphChunk_shortSurah_clampsNegativeOffsetGracefully() {
    val offset = AyahScrollCentering.computeParagraphAyahScrollOffset(
      viewportHeightPx = 1200,
      chunkHeaderOffsetPx = 0,
      ayahTopPx = 0f,
      ayahBottomPx = 60f,
      totalItemHeightPx = 240,
    )
    // raw = 30 - 600 = -570; clamped to -48% of viewport (-576) so -570 stays in bounds
    assertEquals(-570, offset)
  }

  @Test
  fun centerDeltaPx_computesExactSmoothScrollDelta() {
    // Normal ayah currently near top (100..220 in 1000px viewport): midpoint 160, needs -340px scroll
    val deltaUp = AyahScrollCentering.computeCenterDeltaPx(
      viewportHeightPx = 1000,
      targetTopInViewportPx = 100f,
      targetBottomInViewportPx = 220f,
    )
    assertEquals(-340f, deltaUp, 0.01f)

    // Normal ayah currently near bottom (820..980 in 1000px viewport): midpoint 900, needs +400px scroll
    val deltaDown = AyahScrollCentering.computeCenterDeltaPx(
      viewportHeightPx = 1000,
      targetTopInViewportPx = 820f,
      targetBottomInViewportPx = 980f,
    )
    assertEquals(400f, deltaDown, 0.01f)

    // Already centered ayah: delta 0
    val deltaCentered = AyahScrollCentering.computeCenterDeltaPx(
      viewportHeightPx = 1000,
      targetTopInViewportPx = 430f,
      targetBottomInViewportPx = 570f,
    )
    assertEquals(0f, deltaCentered, 0.01f)

    // Very long ayah (2:282): anchors opening line at 140px
    val deltaLong = AyahScrollCentering.computeCenterDeltaPx(
      viewportHeightPx = 1000,
      targetTopInViewportPx = 400f,
      targetBottomInViewportPx = 1500f,
    )
    assertEquals(260f, deltaLong, 0.01f)
  }

  @Test
  fun autoFollowState_manualDragPausesAndResumeRestores() {
    var state = AyahScrollCentering.AutoFollowState()
    assertTrue(state.shouldCenterOnAyahChange(surahId = 2, ayahId = 1))

    state = state.markCentered(surahId = 2, ayahId = 1)
    // Same ayah must NOT re-trigger centering (no continuous scrolling)
    assertFalse(state.shouldCenterOnAyahChange(surahId = 2, ayahId = 1))
    // Next ayah triggers centering once
    assertTrue(state.shouldCenterOnAyahChange(surahId = 2, ayahId = 2))

    // User drags manually -> pauses auto-follow even on new ayahs
    state = state.onManualScrollStarted()
    assertFalse(state.isEnabled)
    assertFalse(state.shouldCenterOnAyahChange(surahId = 2, ayahId = 2))
    assertFalse(state.shouldCenterOnAyahChange(surahId = 2, ayahId = 3))

    // User clicks "العودة إلى الآية الحالية" -> resumes auto-follow
    state = state.onResumeClicked()
    assertTrue(state.isEnabled)
    assertTrue(state.shouldCenterOnAyahChange(surahId = 2, ayahId = 3))

    // User explicitly starts playing a new ayah -> resumes and marks centered
    state = state.onManualScrollStarted()
    assertFalse(state.isEnabled)
    state = state.onExplicitPlayAyah(surahId = 2, ayahId = 255)
    assertTrue(state.isEnabled)
    assertFalse(state.shouldCenterOnAyahChange(surahId = 2, ayahId = 255))
    assertTrue(state.shouldCenterOnAyahChange(surahId = 2, ayahId = 256))
  }
}
