package com.example.ui.util

import kotlin.math.roundToInt

/**
 * Pure-JVM vertical centering math for LazyColumn scroll offsets (`scrollOffset` parameter of
 * `LazyListState.animateScrollToItem` / `scrollToItem`).
 *
 * Remember LazyListState semantics:
 *   itemTopInViewport = -scrollOffset
 * Therefore:
 *   scrollOffset = targetOffsetWithinItem - desiredYInViewport
 *
 * A negative `scrollOffset` pushes the item downward toward the center of the viewport.
 */
object AyahScrollCentering {

  const val SMOOTH_SCROLL_DURATION_MS = 300
  private const val LONG_AYAH_VIEWPORT_RATIO = 0.80f
  private const val LONG_AYAH_TOP_ANCHOR_RATIO = 0.14f

  /**
   * Computes `LazyListState` `scrollOffset` to vertically center a standalone ayah item
   * (e.g. fullscreen `SyncedAyahScrollingList`). If the ayah is taller than ~80% of the viewport,
   * aligns its top slightly below the top edge so the start of the ayah is visible immediately.
   */
  fun computeStandaloneItemScrollOffset(
    viewportHeightPx: Int,
    itemHeightPx: Int,
  ): Int {
    if (viewportHeightPx <= 0 || itemHeightPx <= 0) return 0
    return if (itemHeightPx >= (viewportHeightPx * LONG_AYAH_VIEWPORT_RATIO).roundToInt()) {
      -(viewportHeightPx * 0.08f).roundToInt()
    } else {
      (itemHeightPx - viewportHeightPx) / 2
    }
  }

  /**
   * Computes `LazyListState` `scrollOffset` for a `PageVerseChunk` item that contains multiple
   * verses inside a single `Text` paragraph (with an optional page header and card padding above).
   *
   * @param viewportHeightPx Visible viewport height of the LazyColumn in px.
   * @param chunkHeaderOffsetPx Vertical offset from the top of the LazyColumn item to the top of
   *   the `Text` paragraph (page marker height + card top padding).
   * @param ayahTopPx Top Y of the ayah relative to the `Text` paragraph layout.
   * @param ayahBottomPx Bottom Y of the ayah relative to the `Text` paragraph layout.
   * @param totalItemHeightPx Total measured height of the LazyColumn item (used for clamping when
   *   near top/bottom if provided).
   */
  fun computeParagraphAyahScrollOffset(
    viewportHeightPx: Int,
    chunkHeaderOffsetPx: Int,
    ayahTopPx: Float,
    ayahBottomPx: Float,
    totalItemHeightPx: Int = 0,
  ): Int {
    if (viewportHeightPx <= 0) return 0
    val safeTop = (chunkHeaderOffsetPx + ayahTopPx).coerceAtLeast(0f)
    val safeBottom = (chunkHeaderOffsetPx + ayahBottomPx).coerceAtLeast(safeTop)
    val ayahHeight = safeBottom - safeTop

    val desiredScrollOffset = if (ayahHeight >= viewportHeightPx * LONG_AYAH_VIEWPORT_RATIO) {
      // Very long ayah (e.g. Ayah ad-Dayn 2:282): show the opening lines near top so reading starts cleanly.
      safeTop - (viewportHeightPx * LONG_AYAH_TOP_ANCHOR_RATIO)
    } else {
      // Standard ayah: vertically center its midpoint in the viewport.
      val ayahCenter = (safeTop + safeBottom) / 2f
      ayahCenter - (viewportHeightPx / 2f)
    }

    val raw = desiredScrollOffset.roundToInt()
    // For LazyListState.scrollToItem(index, offset): positive offset scrolls PAST the start of the item,
    // negative offset shifts the item down. Keep negative offset bounded by half viewport, and never
    // scroll past the bottom of the item.
    val minOffset = -((viewportHeightPx * 0.48f).roundToInt())
    val maxOffset = if (totalItemHeightPx > 0) {
      (totalItemHeightPx - 48).coerceAtLeast(0)
    } else {
      Int.MAX_VALUE
    }
    return raw.coerceIn(minOffset, maxOffset)
  }

  /**
   * Computes relative delta (`animateScrollBy(deltaPx)`) to smoothly center an already-visible
   * item or ayah range inside the viewport in ~300ms.
   */
  fun computeCenterDeltaPx(
    viewportHeightPx: Int,
    targetTopInViewportPx: Float,
    targetBottomInViewportPx: Float,
  ): Float {
    if (viewportHeightPx <= 0) return 0f
    val height = (targetBottomInViewportPx - targetTopInViewportPx).coerceAtLeast(0f)
    return if (height >= viewportHeightPx * LONG_AYAH_VIEWPORT_RATIO) {
      targetTopInViewportPx - (viewportHeightPx * LONG_AYAH_TOP_ANCHOR_RATIO)
    } else {
      val currentCenter = (targetTopInViewportPx + targetBottomInViewportPx) / 2f
      currentCenter - (viewportHeightPx / 2f)
    }
  }

  /**
   * Lightweight state machine tracking auto-follow pause on manual drag and resume on explicit
   * user action or playing a new ayah.
   */
  data class AutoFollowState(
    val isEnabled: Boolean = true,
    val lastCenteredAyahId: Int? = null,
    val lastCenteredSurahId: Int? = null,
  ) {
    fun onManualScrollStarted(): AutoFollowState = copy(isEnabled = false)

    fun onResumeClicked(): AutoFollowState = copy(isEnabled = true)

    fun onExplicitPlayAyah(surahId: Int, ayahId: Int): AutoFollowState =
      copy(isEnabled = true, lastCenteredSurahId = surahId, lastCenteredAyahId = ayahId)

    fun shouldCenterOnAyahChange(surahId: Int, ayahId: Int?): Boolean {
      if (!isEnabled || ayahId == null) return false
      return surahId != lastCenteredSurahId || ayahId != lastCenteredAyahId
    }

    fun markCentered(surahId: Int, ayahId: Int): AutoFollowState =
      copy(lastCenteredSurahId = surahId, lastCenteredAyahId = ayahId)
  }
}
