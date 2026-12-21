package com.example.audio

import java.security.SecureRandom

/**
 * Playback ordering mode for Quran listening queue.
 */
enum class QuranQueueMode(val id: String, val labelAr: String) {
  MUSHAF_ORDER("mushaf", "ترتيب المصحف"),
  SHUFFLE("shuffle", "عشوائي"),
  CUSTOM("custom", "مخصّص"),
  ;

  companion object {
    fun fromId(id: String?): QuranQueueMode =
      entries.firstOrNull { it.id == id } ?: MUSHAF_ORDER
  }
}

/**
 * Immutable snapshot of the listening queue state.
 */
data class QuranQueueState(
  val mode: QuranQueueMode = QuranQueueMode.MUSHAF_ORDER,
  val activeOrder: List<Int> = QuranQueueManager.DEFAULT_MUSHAF_ORDER,
  val customOrder: List<Int> = QuranQueueManager.DEFAULT_MUSHAF_ORDER,
  val excludedSurahs: Set<Int> = emptySet(),
  val currentIndex: Int = 0,
) {
  fun effectiveOrder(): List<Int> = when (mode) {
    QuranQueueMode.MUSHAF_ORDER -> QuranQueueManager.DEFAULT_MUSHAF_ORDER
    QuranQueueMode.SHUFFLE -> activeOrder.ifEmpty { QuranQueueManager.DEFAULT_MUSHAF_ORDER }
    QuranQueueMode.CUSTOM -> QuranQueueManager.buildCustomActiveOrder(customOrder, excludedSurahs)
  }
}

/**
 * Result of advancing to the next surah in the queue (carries reshuffled order on cycle wrap).
 */
data class QueueAdvanceResult(
  val nextSurahId: Int?,
  val newIndex: Int,
  val updatedShuffleOrder: List<Int>? = null,
)

/**
 * Pure-JVM manager for Mushaf, Fisher-Yates Shuffle, and Custom listening queues.
 * Zero Android dependencies so every invariant is unit-testable directly on JVM.
 */
object QuranQueueManager {

  const val SURAH_COUNT = 114
  val DEFAULT_MUSHAF_ORDER: List<Int> = (1..SURAH_COUNT).toList()

  private val secureRandom = SecureRandom()

  /**
   * True Fisher-Yates shuffle using [randomNextInt] (defaults to [SecureRandom] — never fixed seed).
   * Guarantees the result differs from [previousOrder] whenever the pool has >= 2 distinct items.
   * If [anchorFirstSurahId] is in [pool], it is placed at index 0 while the remaining items are
   * freshly shuffled with zero repeats before the full cycle completes.
   */
  fun fisherYatesShuffle(
    pool: List<Int> = DEFAULT_MUSHAF_ORDER,
    previousOrder: List<Int> = emptyList(),
    anchorFirstSurahId: Int? = null,
    randomNextInt: (bound: Int) -> Int = { bound -> secureRandom.nextInt(bound) },
  ): List<Int> {
    val uniquePool = pool.filter { it in 1..SURAH_COUNT }.distinct()
    if (uniquePool.size <= 1) return uniquePool

    val anchored = anchorFirstSurahId?.takeIf { it in uniquePool }
    val remainder = if (anchored != null) uniquePool.filter { it != anchored } else uniquePool

    fun shuffleOnce(input: List<Int>): List<Int> {
      val arr = input.toIntArray()
      for (i in arr.lastIndex downTo 1) {
        val j = randomNextInt(i + 1).coerceIn(0, i)
        val tmp = arr[i]
        arr[i] = arr[j]
        arr[j] = tmp
      }
      return arr.toList()
    }

    var candidate = if (anchored != null) {
      listOf(anchored) + shuffleOnce(remainder)
    } else {
      shuffleOnce(remainder)
    }

    if (previousOrder.isNotEmpty() && candidate == previousOrder) {
      var attempts = 0
      while (candidate == previousOrder && attempts < 8) {
        candidate = if (anchored != null) {
          listOf(anchored) + shuffleOnce(remainder)
        } else {
          shuffleOnce(remainder)
        }
        attempts++
      }
      // Deterministic fallback swap if RNG happened to collide repeatedly
      if (candidate == previousOrder) {
        val mutable = candidate.toMutableList()
        val swapStart = if (anchored != null && mutable.size >= 3) 1 else 0
        if (swapStart + 1 < mutable.size) {
          val t = mutable[swapStart]
          mutable[swapStart] = mutable[swapStart + 1]
          mutable[swapStart + 1] = t
          candidate = mutable
        }
      }
    }
    return candidate
  }

  fun normalizeCustomOrder(order: List<Int>): List<Int> {
    val seen = LinkedHashSet<Int>(SURAH_COUNT)
    for (id in order) {
      if (id in 1..SURAH_COUNT) seen.add(id)
    }
    for (id in 1..SURAH_COUNT) {
      seen.add(id)
    }
    return seen.toList()
  }

  fun buildCustomActiveOrder(customOrder: List<Int>, excludedSurahs: Set<Int>): List<Int> {
    val normalized = normalizeCustomOrder(customOrder)
    val filtered = normalized.filter { it !in excludedSurahs }
    return if (filtered.isNotEmpty()) filtered else listOf(normalized.first())
  }

  fun moveCustomItem(order: List<Int>, fromIndex: Int, toIndex: Int): List<Int> {
    val normalized = normalizeCustomOrder(order).toMutableList()
    if (fromIndex !in normalized.indices || toIndex !in normalized.indices || fromIndex == toIndex) {
      return normalized
    }
    val item = normalized.removeAt(fromIndex)
    normalized.add(toIndex, item)
    return normalized
  }

  fun toggleExcluded(
    customOrder: List<Int>,
    excludedSurahs: Set<Int>,
    surahId: Int,
  ): Set<Int> {
    if (surahId !in 1..SURAH_COUNT) return excludedSurahs
    if (surahId in excludedSurahs) {
      return excludedSurahs - surahId
    }
    // Always keep at least one surah enabled in the custom queue
    val activeCount = normalizeCustomOrder(customOrder).count { it !in excludedSurahs }
    if (activeCount <= 1) return excludedSurahs
    return excludedSurahs + surahId
  }

  fun reverseCustomOrder(order: List<Int>): List<Int> =
    normalizeCustomOrder(order).reversed()

  /**
   * Aligns [currentIndex] to [surahId] inside the active queue order (for manual surah taps).
   * In SHUFFLE mode, if [surahId] isn't found (corrupt state), creates a fresh shuffle anchored on it.
   */
  fun selectSurahInQueue(
    state: QuranQueueState,
    surahId: Int,
  ): QuranQueueState {
    if (surahId !in 1..SURAH_COUNT) return state
    val effective = state.effectiveOrder()
    val idx = effective.indexOf(surahId)
    return when {
      idx >= 0 -> state.copy(currentIndex = idx, activeOrder = effective)
      state.mode == QuranQueueMode.SHUFFLE -> {
        val fresh = fisherYatesShuffle(
          pool = DEFAULT_MUSHAF_ORDER,
          previousOrder = state.activeOrder,
          anchorFirstSurahId = surahId,
        )
        state.copy(activeOrder = fresh, currentIndex = 0)
      }
      else -> state
    }
  }

  fun resolveNext(
    state: QuranQueueState,
    currentSurahId: Int,
    manual: Boolean,
    autoAdvanceEnabled: Boolean,
    repeatAll: Boolean,
    repeatSingleSurah: Boolean,
    sleepTimerUntilSurahEnd: Boolean,
    allowedOfflineSurahs: Set<Int>? = null,
    randomNextInt: (bound: Int) -> Int = { bound -> secureRandom.nextInt(bound) },
  ): QueueAdvanceResult {
    if (!manual && sleepTimerUntilSurahEnd) {
      return QueueAdvanceResult(nextSurahId = null, newIndex = state.currentIndex)
    }
    if (!manual && repeatSingleSurah) {
      return QueueAdvanceResult(nextSurahId = currentSurahId, newIndex = state.currentIndex)
    }
    if (!manual && !autoAdvanceEnabled && !repeatAll) {
      return QueueAdvanceResult(nextSurahId = null, newIndex = state.currentIndex)
    }

    val baseOrder = state.effectiveOrder()
    val playbackOrder = if (allowedOfflineSurahs != null) {
      baseOrder.filter { it in allowedOfflineSurahs }
    } else {
      baseOrder
    }
    if (playbackOrder.isEmpty()) {
      return QueueAdvanceResult(nextSurahId = null, newIndex = 0)
    }

    val currentPos = playbackOrder.indexOf(currentSurahId)
    if (currentPos >= 0 && currentPos + 1 < playbackOrder.size) {
      val nextId = playbackOrder[currentPos + 1]
      return QueueAdvanceResult(
        nextSurahId = nextId,
        newIndex = baseOrder.indexOf(nextId).coerceAtLeast(0),
      )
    }

    // End of queue cycle reached
    val allowWrap = manual || repeatAll
    if (!allowWrap) {
      return QueueAdvanceResult(nextSurahId = null, newIndex = currentPos.coerceAtLeast(0))
    }

    if (state.mode == QuranQueueMode.SHUFFLE) {
      val reshuffled = fisherYatesShuffle(
        pool = DEFAULT_MUSHAF_ORDER,
        previousOrder = state.activeOrder,
        randomNextInt = randomNextInt,
      )
      val filteredReshuffled = if (allowedOfflineSurahs != null) {
        reshuffled.filter { it in allowedOfflineSurahs }
      } else {
        reshuffled
      }
      val nextId = filteredReshuffled.firstOrNull()
      return QueueAdvanceResult(
        nextSurahId = nextId,
        newIndex = if (nextId != null) reshuffled.indexOf(nextId).coerceAtLeast(0) else 0,
        updatedShuffleOrder = reshuffled,
      )
    }

    val wrappedId = playbackOrder.first()
    return QueueAdvanceResult(
      nextSurahId = wrappedId,
      newIndex = baseOrder.indexOf(wrappedId).coerceAtLeast(0),
    )
  }

  fun resolvePrevious(
    state: QuranQueueState,
    currentSurahId: Int,
    repeatAll: Boolean,
    allowedOfflineSurahs: Set<Int>? = null,
  ): Int? {
    val baseOrder = state.effectiveOrder()
    val playbackOrder = if (allowedOfflineSurahs != null) {
      baseOrder.filter { it in allowedOfflineSurahs }
    } else {
      baseOrder
    }
    if (playbackOrder.isEmpty()) return null
    val currentPos = playbackOrder.indexOf(currentSurahId)
    return when {
      currentPos > 0 -> playbackOrder[currentPos - 1]
      currentPos == 0 && repeatAll -> playbackOrder.last()
      currentPos < 0 -> playbackOrder.firstOrNull()
      else -> null
    }
  }

  fun peekNextSurahId(
    state: QuranQueueState,
    currentSurahId: Int?,
    repeatAll: Boolean,
    allowedOfflineSurahs: Set<Int>? = null,
  ): Int? {
    val baseOrder = state.effectiveOrder()
    val playbackOrder = if (allowedOfflineSurahs != null) {
      baseOrder.filter { it in allowedOfflineSurahs }
    } else {
      baseOrder
    }
    if (playbackOrder.isEmpty()) return null
    if (currentSurahId == null) return playbackOrder.firstOrNull()
    val idx = playbackOrder.indexOf(currentSurahId)
    return when {
      idx >= 0 && idx + 1 < playbackOrder.size -> playbackOrder[idx + 1]
      repeatAll && playbackOrder.size > 1 -> playbackOrder.first()
      else -> null
    }
  }

  fun encodeIntListCsv(items: List<Int>): String =
    items.filter { it in 1..SURAH_COUNT }.joinToString(",")

  fun decodeOrderCsv(csv: String?): List<Int> {
    if (csv.isNullOrBlank()) return DEFAULT_MUSHAF_ORDER
    val parsed = csv.split(',').mapNotNull { it.trim().toIntOrNull() }
    return if (parsed.isEmpty()) DEFAULT_MUSHAF_ORDER else normalizeCustomOrder(parsed)
  }

  fun decodeIntSetCsv(csv: String?): Set<Int> {
    if (csv.isNullOrBlank()) return emptySet()
    return csv.split(',').mapNotNull { it.trim().toIntOrNull() }.filter { it in 1..SURAH_COUNT }.toSet()
  }
}
