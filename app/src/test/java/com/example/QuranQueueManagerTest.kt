package com.example

import com.example.audio.QuranQueueManager
import com.example.audio.QuranQueueMode
import com.example.audio.QuranQueueState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuranQueueManagerTest {

  @Test
  fun shuffle_containsAll114UniqueWithNoRepeatBeforeFullCycle() {
    val shuffled = QuranQueueManager.fisherYatesShuffle()
    assertEquals(114, shuffled.size)
    assertEquals(114, shuffled.toSet().size)
    assertTrue(shuffled.all { it in 1..114 })
  }

  @Test
  fun shuffle_eachNewOrderDiffersFromPreviousEvenOnCollision() {
    val first = QuranQueueManager.DEFAULT_MUSHAF_ORDER
    // Force RNG to always return current index (identity permutation) to verify collision safeguard
    val second = QuranQueueManager.fisherYatesShuffle(
      pool = first,
      previousOrder = first,
      randomNextInt = { bound -> bound - 1 },
    )
    assertNotEquals(first, second)
    assertEquals(114, second.toSet().size)

    // Real non-seeded consecutive shuffles also differ
    val s1 = QuranQueueManager.fisherYatesShuffle()
    val s2 = QuranQueueManager.fisherYatesShuffle(previousOrder = s1)
    assertNotEquals(s1, s2)
  }

  @Test
  fun shuffle_selectingSpecificSurahContinuesWithoutRepeats() {
    val shuffled = QuranQueueManager.fisherYatesShuffle()
    val state = QuranQueueState(mode = QuranQueueMode.SHUFFLE, activeOrder = shuffled, currentIndex = 0)

    val picked = 36
    val aligned = QuranQueueManager.selectSurahInQueue(state, picked)
    assertEquals(shuffled.indexOf(picked), aligned.currentIndex)
    assertEquals(shuffled, aligned.effectiveOrder())

    val visited = mutableSetOf<Int>()
    var cursor = aligned
    var current = picked
    for (step in 0 until 114) {
      assertTrue("Duplicate surah encountered before cycle ended: $current", visited.add(current))
      val next = QuranQueueManager.resolveNext(
        state = cursor,
        currentSurahId = current,
        manual = true,
        autoAdvanceEnabled = true,
        repeatAll = true,
        repeatSingleSurah = false,
        sleepTimerUntilSurahEnd = false,
      )
      assertNotNull(next.nextSurahId)
      if (next.updatedShuffleOrder != null) {
        // Wrapped end of cycle -> reset loop check
        break
      }
      current = next.nextSurahId!!
      cursor = cursor.copy(currentIndex = next.newIndex)
    }
    assertTrue(visited.isNotEmpty())
  }

  @Test
  fun shuffle_repeatAllAutoReshufflesAtCycleEnd() {
    val order = QuranQueueManager.fisherYatesShuffle()
    val lastSurah = order.last()
    val state = QuranQueueState(mode = QuranQueueMode.SHUFFLE, activeOrder = order, currentIndex = 113)

    val advance = QuranQueueManager.resolveNext(
      state = state,
      currentSurahId = lastSurah,
      manual = false,
      autoAdvanceEnabled = true,
      repeatAll = true,
      repeatSingleSurah = false,
      sleepTimerUntilSurahEnd = false,
    )
    assertNotNull(advance.updatedShuffleOrder)
    assertNotEquals(order, advance.updatedShuffleOrder)
    assertEquals(advance.updatedShuffleOrder!!.first(), advance.nextSurahId)
  }

  @Test
  fun customOrder_moveExcludeResetReverseAndSleepTimer() {
    var order = QuranQueueManager.DEFAULT_MUSHAF_ORDER
    order = QuranQueueManager.moveCustomItem(order, fromIndex = 0, toIndex = 3)
    assertEquals(1, order[3])
    assertEquals(2, order[0])

    val reversed = QuranQueueManager.reverseCustomOrder(order)
    assertEquals(order.first(), reversed.last())
    assertEquals(order.last(), reversed.first())

    var excluded = emptySet<Int>()
    excluded = QuranQueueManager.toggleExcluded(order, excluded, surahId = 2)
    assertTrue(2 in excluded)
    val state = QuranQueueState(mode = QuranQueueMode.CUSTOM, customOrder = order, excludedSurahs = excluded)
    assertTrue(2 !in state.effectiveOrder())

    // Sleep timer until surah end stops auto-advance
    val sleepStop = QuranQueueManager.resolveNext(
      state = state,
      currentSurahId = state.effectiveOrder().first(),
      manual = false,
      autoAdvanceEnabled = true,
      repeatAll = true,
      repeatSingleSurah = false,
      sleepTimerUntilSurahEnd = true,
    )
    assertNull(sleepStop.nextSurahId)

    // Repeat single surah repeats same surah on completion
    val repeatOne = QuranQueueManager.resolveNext(
      state = state,
      currentSurahId = 18,
      manual = false,
      autoAdvanceEnabled = true,
      repeatAll = false,
      repeatSingleSurah = true,
      sleepTimerUntilSurahEnd = false,
    )
    assertEquals(18, repeatOne.nextSurahId)

    // Previous from index 0 wraps only when repeatAll=true
    assertNull(
      QuranQueueManager.resolvePrevious(
        state = state,
        currentSurahId = state.effectiveOrder().first(),
        repeatAll = false,
      ),
    )
    assertEquals(
      state.effectiveOrder().last(),
      QuranQueueManager.resolvePrevious(
        state = state,
        currentSurahId = state.effectiveOrder().first(),
        repeatAll = true,
      ),
    )
  }

  @Test
  fun csvPersistenceRoundTrip_preservesOrderAndExcludedSet() {
    val shuffled = QuranQueueManager.fisherYatesShuffle()
    val excluded = setOf(2, 18, 36, 114)
    val orderCsv = QuranQueueManager.encodeIntListCsv(shuffled)
    val excludedCsv = QuranQueueManager.encodeIntListCsv(excluded.toList().sorted())

    assertEquals(shuffled, QuranQueueManager.decodeOrderCsv(orderCsv))
    assertEquals(excluded, QuranQueueManager.decodeIntSetCsv(excludedCsv))
    // Blank CSV falls back cleanly to 1..114 and empty set
    assertEquals(QuranQueueManager.DEFAULT_MUSHAF_ORDER, QuranQueueManager.decodeOrderCsv(""))
    assertTrue(QuranQueueManager.decodeIntSetCsv("").isEmpty())
  }

  @Test
  fun v215_moveFirstLastRemoveAndRestorePreviousMode() {
    val sample = listOf(10, 20, 30, 40)
    assertEquals(listOf(30, 10, 20, 40), QuranQueueManager.moveItemToFirst(sample, 2))
    assertEquals(listOf(10, 30, 40, 20), QuranQueueManager.moveItemToLast(sample, 1))
    assertEquals("الترتيب: أصلي", QuranQueueManager.modeIndicatorLabelAr(QuranQueueMode.MUSHAF_ORDER))
    assertEquals("الترتيب: مخصص", QuranQueueManager.modeIndicatorLabelAr(QuranQueueMode.CUSTOM))
    assertEquals("الترتيب: عشوائي", QuranQueueManager.modeIndicatorLabelAr(QuranQueueMode.SHUFFLE))

    // Removing from shuffle preserves remaining order and refuses to drop the last item
    val shuffleState = QuranQueueState(
      mode = QuranQueueMode.SHUFFLE,
      activeOrder = listOf(5, 18, 36),
      customOrder = listOf(36, 18, 5) + (1..114).filterNot { it in listOf(36, 18, 5) },
      previousNonShuffleMode = QuranQueueMode.CUSTOM,
      currentIndex = 0,
    )
    val afterRemove = QuranQueueManager.removeFromActiveOrder(shuffleState, 18)
    assertEquals(listOf(5, 36), afterRemove.activeOrder)
    assertEquals(listOf(5, 36), QuranQueueManager.decodeRawOrderCsv(QuranQueueManager.encodeIntListCsv(afterRemove.activeOrder)))

    val singleItemShuffle = shuffleState.copy(activeOrder = listOf(5))
    assertEquals(listOf(5), QuranQueueManager.removeFromActiveOrder(singleItemShuffle, 5).activeOrder)

    // Restoring previous non-shuffle mode brings back CUSTOM order intact
    val restored = QuranQueueManager.restorePreviousNonShuffleOrder(shuffleState, activeSurahId = 18)
    assertEquals(QuranQueueMode.CUSTOM, restored.mode)
    assertEquals(listOf(36, 18, 5), restored.effectiveOrder().take(3))
    assertEquals(1, restored.currentIndex)
  }
}
