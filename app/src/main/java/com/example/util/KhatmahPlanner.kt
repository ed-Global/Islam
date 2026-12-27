package com.example.util

import com.example.model.KhatmahDayLog
import com.example.model.KhatmahHistoryEntry
import com.example.model.KhatmahPersistedState
import com.example.model.KhatmahStartType
import com.example.model.KhatmahStatus
import com.example.model.KhatmahTodayCheckSnapshot
import com.example.model.KhatmahTodaySummary
import com.example.model.KhatmahType
import com.example.model.toArabicIndicDigits
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.ceil

object KhatmahPlanner {

  const val MIN_PAGE = 1
  const val MAX_PAGE = 604
  const val MIN_FIXED_DAYS = 1
  const val MAX_FIXED_DAYS = 365
  const val MIN_OPEN_PAGES = 1
  const val MAX_OPEN_PAGES = 60
  private const val MAX_DAY_LOGS = 400
  private const val MAX_HISTORY = 50
  private const val SERIAL_VERSION = "v1"

  fun clampPage(page: Int): Int = page.coerceIn(MIN_PAGE, MAX_PAGE)

  fun clampFixedDays(days: Int): Int = days.coerceIn(MIN_FIXED_DAYS, MAX_FIXED_DAYS)

  fun clampOpenPages(pages: Int): Int = pages.coerceIn(MIN_OPEN_PAGES, MAX_OPEN_PAGES)

  /**
   * Parses user-typed Arabic or ASCII integer strictly. Returns null on blank, negative, zero, or out-of-bounds.
   */
  fun parseStrictIntInRange(raw: String, min: Int, max: Int): Int? {
    val normalized = raw.trim().map { ch ->
      when (ch) {
        in '٠'..'٩' -> '0' + (ch - '٠')
        in '۰'..'۹' -> '0' + (ch - '۰')
        else -> ch
      }
    }.joinToString("")
    if (normalized.isEmpty()) return null
    val parsed = normalized.toIntOrNull() ?: return null
    return parsed.takeIf { it in min..max }
  }

  /**
   * Computes calendar-day difference (toDateKey - fromDateKey) ignoring DST shifts.
   */
  fun daysBetweenDateKeys(fromDateKey: String, toDateKey: String): Int {
    val from = parseDateKeyToEpochDay(fromDateKey) ?: return 0
    val to = parseDateKeyToEpochDay(toDateKey) ?: return 0
    return (to - from).toInt()
  }

  private fun parseDateKeyToEpochDay(dateKey: String): Long? {
    val parts = dateKey.trim().split('-')
    if (parts.size != 3) return null
    val y = parts[0].toIntOrNull() ?: return null
    val m = parts[1].toIntOrNull() ?: return null
    val d = parts[2].toIntOrNull() ?: return null
    if (m !in 1..12 || d !in 1..31) return null
    val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
      clear()
      set(Calendar.YEAR, y)
      set(Calendar.MONTH, m - 1)
      set(Calendar.DAY_OF_MONTH, d)
      set(Calendar.HOUR_OF_DAY, 12)
    }
    return cal.timeInMillis / 86_400_000L
  }

  fun createNewKhatmah(
    existing: KhatmahPersistedState,
    id: String,
    type: KhatmahType,
    startType: KhatmahStartType,
    startSurahId: Int,
    startPage: Int,
    totalDays: Int,
    openPagesPerDay: Int,
    todayDateKey: String,
    migratedFromSimpleWird: Boolean = existing.migratedFromSimpleWird,
  ): KhatmahPersistedState {
    val safeStart = clampPage(startPage)
    val safeDays = clampFixedDays(totalDays)
    val safeOpen = clampOpenPages(openPagesPerDay)
    val safeSurah = startSurahId.coerceIn(1, 114)
    return KhatmahPersistedState(
      id = id.ifBlank { "khatmah_$todayDateKey" },
      status = KhatmahStatus.ACTIVE,
      type = type,
      startType = startType,
      startSurahId = safeSurah,
      startPage = safeStart,
      pagesCompleted = 0,
      startDateKey = todayDateKey,
      completedDateKey = "",
      totalDays = safeDays,
      recalcAnchorDateKey = todayDateKey,
      recalcRemainingDays = safeDays,
      openPagesPerDay = safeOpen,
      dayLogs = emptyList(),
      todayCheckSnapshot = null,
      history = existing.history.take(MAX_HISTORY),
      migratedFromSimpleWird = migratedFromSimpleWird,
    )
  }

  fun migrateFromSimpleWirdIfNeeded(
    existing: KhatmahPersistedState,
    alreadyMigrated: Boolean,
    legacyWirdEnabled: Boolean,
    legacyWirdPages: Int,
    lastReadingPage: Int,
    todayDateKey: String,
  ): KhatmahPersistedState? {
    if (alreadyMigrated || existing.migratedFromSimpleWird) return null
    if (existing.status != KhatmahStatus.NONE || existing.id.isNotBlank()) return null
    if (!legacyWirdEnabled) return null
    val startPage = if (lastReadingPage in MIN_PAGE..MAX_PAGE) lastReadingPage else MIN_PAGE
    return createNewKhatmah(
      existing = existing,
      id = "migrated_$todayDateKey",
      type = KhatmahType.OPEN,
      startType = if (startPage == MIN_PAGE) KhatmahStartType.AL_FATIHAH else KhatmahStartType.PAGE,
      startSurahId = 1,
      startPage = startPage,
      totalDays = 30,
      openPagesPerDay = clampOpenPages(legacyWirdPages),
      todayDateKey = todayDateKey,
      migratedFromSimpleWird = true,
    )
  }

  fun computeTodaySummary(
    state: KhatmahPersistedState,
    todayDateKey: String,
  ): KhatmahTodaySummary {
    val isActive = state.status == KhatmahStatus.ACTIVE && state.remainingPages > 0
    val remaining = state.remainingPages
    val todayLog = state.dayLogs.firstOrNull { it.dateKey == todayDateKey }?.pagesRead ?: 0
    val isCheckedToday = state.todayCheckSnapshot?.dateKey == todayDateKey

    if (!isActive) {
      return KhatmahTodaySummary(
        isActive = false,
        dateKey = todayDateKey,
        targetPagesToday = 0,
        pagesReadToday = todayLog,
        isTodayCompleted = state.status == KhatmahStatus.COMPLETED,
        rangeStartPage = state.firstUnreadPage,
        rangeEndPage = state.firstUnreadPage,
        remainingPages = remaining,
        remainingDays = null,
        estimatedDaysOpen = null,
        openEstimateLabelAr = null,
        firstUnreadPage = state.firstUnreadPage,
      )
    }

    val safeRemainingDays: Int?
    val targetToday: Int
    val estDaysOpen: Int?
    val openLabel: String?

    if (state.type == KhatmahType.FIXED_DURATION) {
      val anchor = state.recalcAnchorDateKey.ifBlank { state.startDateKey }
      val elapsed = daysBetweenDateKeys(anchor, todayDateKey).coerceAtLeast(0)
      val baseRemDays = clampFixedDays(state.recalcRemainingDays)
      val remDays = (baseRemDays - elapsed).coerceAtLeast(1)
      safeRemainingDays = remDays
      // Add back pages already read today so targetToday stays stable after checking today's wird.
      val remainingAtStartOfDay = (remaining + if (isCheckedToday) todayLog else 0).coerceAtLeast(1)
      val base = remainingAtStartOfDay / remDays
      val rem = remainingAtStartOfDay % remDays
      targetToday = (base + if (rem > 0) 1 else 0).coerceIn(1, remainingAtStartOfDay)
      estDaysOpen = null
      openLabel = null
    } else {
      val rate = clampOpenPages(state.openPagesPerDay)
      val remainingAtStartOfDay = (remaining + if (isCheckedToday) todayLog else 0).coerceAtLeast(1)
      targetToday = minOf(rate, remainingAtStartOfDay).coerceAtLeast(1)
      safeRemainingDays = null
      estDaysOpen = ceil(remaining.toDouble() / rate.toDouble()).toInt().coerceAtLeast(1)
      openLabel = "على هذا المعدل تنتهي خلال حوالي ${toArabicIndicDigits(estDaysOpen)} يومًا"
    }

    val checkSnap = state.todayCheckSnapshot
    val rangeStart = if (checkSnap != null && checkSnap.dateKey == todayDateKey) {
      (state.startPage + checkSnap.previousPagesCompleted).coerceIn(MIN_PAGE, MAX_PAGE)
    } else {
      state.firstUnreadPage
    }
    val rangeEnd = (rangeStart + targetToday - 1).coerceIn(rangeStart, MAX_PAGE)

    return KhatmahTodaySummary(
      isActive = true,
      dateKey = todayDateKey,
      targetPagesToday = targetToday,
      pagesReadToday = todayLog,
      isTodayCompleted = isCheckedToday || todayLog >= targetToday,
      rangeStartPage = rangeStart,
      rangeEndPage = rangeEnd,
      remainingPages = remaining,
      remainingDays = safeRemainingDays,
      estimatedDaysOpen = estDaysOpen,
      openEstimateLabelAr = openLabel,
      firstUnreadPage = state.firstUnreadPage,
    )
  }

  /**
   * Fairly spreads remaining pages across fixed days and returns the list of daily allocations.
   */
  fun distributeRemainingPages(remainingPages: Int, remainingDays: Int): List<Int> {
    val safePages = remainingPages.coerceAtLeast(0)
    val safeDays = remainingDays.coerceAtLeast(1)
    if (safePages == 0) return List(safeDays) { 0 }
    val base = safePages / safeDays
    val rem = safePages % safeDays
    return List(safeDays) { idx -> base + if (idx < rem) 1 else 0 }
  }

  fun changeFixedDuration(
    state: KhatmahPersistedState,
    newTotalDays: Int,
    todayDateKey: String,
  ): KhatmahPersistedState {
    if (state.status == KhatmahStatus.NONE || state.status == KhatmahStatus.COMPLETED) return state
    val safeDays = clampFixedDays(newTotalDays)
    return state.copy(
      type = KhatmahType.FIXED_DURATION,
      totalDays = safeDays,
      recalcAnchorDateKey = todayDateKey,
      recalcRemainingDays = safeDays,
      todayCheckSnapshot = if (state.todayCheckSnapshot?.dateKey == todayDateKey) {
        state.todayCheckSnapshot
      } else {
        null
      },
    )
  }

  fun changeOpenPagesPerDay(
    state: KhatmahPersistedState,
    newPagesPerDay: Int,
  ): KhatmahPersistedState {
    if (state.status == KhatmahStatus.NONE || state.status == KhatmahStatus.COMPLETED) return state
    return state.copy(
      type = KhatmahType.OPEN,
      openPagesPerDay = clampOpenPages(newPagesPerDay),
    )
  }

  fun setPaused(state: KhatmahPersistedState, paused: Boolean): KhatmahPersistedState {
    return when {
      paused && state.status == KhatmahStatus.ACTIVE -> state.copy(status = KhatmahStatus.PAUSED)
      !paused && state.status == KhatmahStatus.PAUSED -> state.copy(status = KhatmahStatus.ACTIVE)
      else -> state
    }
  }

  /**
   * Idempotent toggle for today's Daily Tasks wird checkbox.
   * Checking advances by today's wird pages and records an exact undo snapshot.
   * Unchecking reverts strictly back to the saved snapshot.
   */
  fun toggleTodayWird(
    state: KhatmahPersistedState,
    todayDateKey: String,
    checked: Boolean,
  ): KhatmahPersistedState {
    val snap = state.todayCheckSnapshot
    if (checked) {
      if (state.status != KhatmahStatus.ACTIVE) return state
      if (snap?.dateKey == todayDateKey) return state // double-tap idempotency
      val summary = computeTodaySummary(state, todayDateKey)
      if (summary.targetPagesToday <= 0) return state
      val prevCompleted = state.pagesCompleted.coerceIn(0, state.totalPagesToRead)
      val delta = summary.targetPagesToday.coerceAtMost(state.remainingPages)
      val newCompleted = (prevCompleted + delta).coerceIn(0, state.totalPagesToRead)
      val prevLog = state.dayLogs.firstOrNull { it.dateKey == todayDateKey }?.pagesRead ?: 0
      val updatedLogs = upsertDayLog(state.dayLogs, todayDateKey, prevLog + delta)
      val next = state.copy(
        pagesCompleted = newCompleted,
        dayLogs = updatedLogs,
        todayCheckSnapshot = KhatmahTodayCheckSnapshot(
          dateKey = todayDateKey,
          previousPagesCompleted = prevCompleted,
          appliedPagesDelta = delta,
          previousDayLogPages = prevLog,
        ),
      )
      return finalizeIfCompleted(next, todayDateKey)
    } else {
      if (snap == null || snap.dateKey != todayDateKey) {
        // Fallback: undo today's logged pages if no snapshot exists
        val todayLog = state.dayLogs.firstOrNull { it.dateKey == todayDateKey }?.pagesRead ?: 0
        if (todayLog <= 0 && state.status != KhatmahStatus.COMPLETED) return state
        val revertedCompleted = (state.pagesCompleted - todayLog).coerceIn(0, state.totalPagesToRead)
        val updatedLogs = upsertDayLog(state.dayLogs, todayDateKey, 0)
        return state.copy(
          status = if (state.status == KhatmahStatus.COMPLETED && revertedCompleted < state.totalPagesToRead) {
            KhatmahStatus.ACTIVE
          } else {
            state.status
          },
          completedDateKey = if (revertedCompleted < state.totalPagesToRead) "" else state.completedDateKey,
          pagesCompleted = revertedCompleted,
          dayLogs = updatedLogs,
          todayCheckSnapshot = null,
          history = if (revertedCompleted < state.totalPagesToRead) {
            state.history.filterNot { it.id == state.id }
          } else {
            state.history
          },
        )
      }
      val restoredCompleted = snap.previousPagesCompleted.coerceIn(0, state.totalPagesToRead)
      val updatedLogs = upsertDayLog(state.dayLogs, todayDateKey, snap.previousDayLogPages)
      val wasCompleted = state.status == KhatmahStatus.COMPLETED
      return state.copy(
        status = if (wasCompleted && restoredCompleted < state.totalPagesToRead) {
          KhatmahStatus.ACTIVE
        } else {
          state.status
        },
        completedDateKey = if (wasCompleted && restoredCompleted < state.totalPagesToRead) "" else state.completedDateKey,
        pagesCompleted = restoredCompleted,
        dayLogs = updatedLogs,
        todayCheckSnapshot = null,
        history = if (wasCompleted && restoredCompleted < state.totalPagesToRead) {
          state.history.filterNot { it.id == state.id }
        } else {
          state.history
        },
      )
    }
  }

  /**
   * Handles "وصلت إلى صفحة..." user input cleanly, clamped to [startPage..604].
   */
  fun setReachedPage(
    state: KhatmahPersistedState,
    reachedPage: Int,
    todayDateKey: String,
  ): KhatmahPersistedState {
    if (state.status == KhatmahStatus.NONE) return state
    val summaryBefore = computeTodaySummary(state, todayDateKey)
    val safeStart = clampPage(state.startPage)
    val clampedReached = reachedPage.coerceIn(safeStart, MAX_PAGE)
    val newCompleted = (clampedReached - safeStart + 1).coerceIn(0, state.totalPagesToRead)
    val delta = newCompleted - state.pagesCompleted.coerceIn(0, state.totalPagesToRead)
    val prevLog = state.dayLogs.firstOrNull { it.dateKey == todayDateKey }?.pagesRead ?: 0
    val updatedLogValue = (prevLog + delta).coerceAtLeast(0)
    val updatedLogs = upsertDayLog(state.dayLogs, todayDateKey, updatedLogValue)
    val reachedTodayGoal = updatedLogValue >= summaryBefore.targetPagesToday && summaryBefore.targetPagesToday > 0
    val reachedKhatmahEnd = newCompleted >= state.totalPagesToRead
    val next = state.copy(
      status = if (state.status == KhatmahStatus.COMPLETED && newCompleted < state.totalPagesToRead) {
        KhatmahStatus.ACTIVE
      } else {
        state.status
      },
      completedDateKey = if (newCompleted < state.totalPagesToRead) "" else state.completedDateKey,
      pagesCompleted = newCompleted,
      dayLogs = updatedLogs,
      todayCheckSnapshot = if (
        delta > 0 &&
        (reachedTodayGoal || reachedKhatmahEnd) &&
        state.todayCheckSnapshot?.dateKey != todayDateKey
      ) {
        KhatmahTodayCheckSnapshot(
          dateKey = todayDateKey,
          previousPagesCompleted = state.pagesCompleted.coerceIn(0, state.totalPagesToRead),
          appliedPagesDelta = delta,
          previousDayLogPages = prevLog,
        )
      } else if (newCompleted < state.pagesCompleted) {
        null
      } else {
        state.todayCheckSnapshot
      },
      history = if (newCompleted < state.totalPagesToRead) {
        state.history.filterNot { it.id == state.id }
      } else {
        state.history
      },
    )
    return finalizeIfCompleted(next, todayDateKey)
  }

  /**
   * Marks the current Khatmah finished manually (records history entry once if desired).
   */
  fun finishKhatmah(
    state: KhatmahPersistedState,
    todayDateKey: String,
    recordInHistory: Boolean = state.pagesCompleted > 0,
  ): KhatmahPersistedState {
    if (state.status == KhatmahStatus.NONE) return state
    val nextHistory = if (recordInHistory && state.id.isNotBlank() && state.history.none { it.id == state.id }) {
      listOf(
        KhatmahHistoryEntry(
          id = state.id,
          type = state.type,
          startDateKey = state.startDateKey.ifBlank { todayDateKey },
          endDateKey = todayDateKey,
          startPage = clampPage(state.startPage),
          totalPagesRead = state.pagesCompleted.coerceIn(0, state.totalPagesToRead),
        ),
      ) + state.history.take(MAX_HISTORY - 1)
    } else {
      state.history
    }
    return state.copy(
      status = KhatmahStatus.COMPLETED,
      completedDateKey = todayDateKey,
      history = nextHistory,
    )
  }

  private fun finalizeIfCompleted(
    state: KhatmahPersistedState,
    todayDateKey: String,
  ): KhatmahPersistedState {
    if (state.pagesCompleted < state.totalPagesToRead) return state
    val alreadyLogged = state.history.any { it.id == state.id }
    val updatedHistory = if (!alreadyLogged && state.id.isNotBlank()) {
      listOf(
        KhatmahHistoryEntry(
          id = state.id,
          type = state.type,
          startDateKey = state.startDateKey.ifBlank { todayDateKey },
          endDateKey = todayDateKey,
          startPage = clampPage(state.startPage),
          totalPagesRead = state.totalPagesToRead,
        ),
      ) + state.history.take(MAX_HISTORY - 1)
    } else {
      state.history
    }
    return state.copy(
      status = KhatmahStatus.COMPLETED,
      pagesCompleted = state.totalPagesToRead,
      completedDateKey = state.completedDateKey.ifBlank { todayDateKey },
      history = updatedHistory,
    )
  }

  private fun upsertDayLog(
    logs: List<KhatmahDayLog>,
    dateKey: String,
    pagesRead: Int,
  ): List<KhatmahDayLog> {
    val safePages = pagesRead.coerceAtLeast(0)
    val filtered = logs.filterNot { it.dateKey == dateKey }
    val updated = if (safePages > 0) {
      filtered + KhatmahDayLog(dateKey, safePages)
    } else {
      filtered
    }
    return updated.sortedByDescending { it.dateKey }.take(MAX_DAY_LOGS)
  }

  fun formatWirdRangeAr(
    startPage: Int,
    endPage: Int,
    pageToSurahName: (Int) -> String,
  ): String {
    val sPage = clampPage(startPage)
    val ePage = clampPage(endPage).coerceAtLeast(sPage)
    val sSurah = pageToSurahName(sPage).ifBlank { "الفاتحة" }
    val eSurah = pageToSurahName(ePage).ifBlank { sSurah }
    return if (sPage == ePage) {
      "سورة $sSurah ص ${toArabicIndicDigits(sPage)}"
    } else {
      "من سورة $sSurah ص ${toArabicIndicDigits(sPage)} إلى سورة $eSurah ص ${toArabicIndicDigits(ePage)}"
    }
  }

  fun encodeState(state: KhatmahPersistedState): String {
    fun esc(s: String): String = s.replace("|", "").replace("\n", "").replace(";", "").replace(":", "").replace(",", "")
    val logsStr = state.dayLogs.take(MAX_DAY_LOGS).joinToString(",") { "${esc(it.dateKey)}@${it.pagesRead.coerceAtLeast(0)}" }
    val snapStr = state.todayCheckSnapshot?.let {
      "${esc(it.dateKey)}@${it.previousPagesCompleted}@${it.appliedPagesDelta}@${it.previousDayLogPages}"
    }.orEmpty()
    val histStr = state.history.take(MAX_HISTORY).joinToString(",") {
      "${esc(it.id)}@${it.type.id}@${esc(it.startDateKey)}@${esc(it.endDateKey)}@${it.startPage}@${it.totalPagesRead}"
    }
    return listOf(
      SERIAL_VERSION,
      esc(state.id),
      state.status.id,
      state.type.id,
      state.startType.id,
      state.startSurahId.coerceIn(1, 114).toString(),
      clampPage(state.startPage).toString(),
      state.pagesCompleted.coerceIn(0, MAX_PAGE).toString(),
      esc(state.startDateKey),
      esc(state.completedDateKey),
      clampFixedDays(state.totalDays).toString(),
      esc(state.recalcAnchorDateKey),
      clampFixedDays(state.recalcRemainingDays).toString(),
      clampOpenPages(state.openPagesPerDay).toString(),
      logsStr,
      snapStr,
      histStr,
      state.migratedFromSimpleWird.toString(),
    ).joinToString("|")
  }

  fun decodeState(raw: String?): KhatmahPersistedState {
    if (raw.isNullOrBlank()) return KhatmahPersistedState()
    return try {
      val parts = raw.split('|')
      if (parts.size < 18 || parts[0] != SERIAL_VERSION) return KhatmahPersistedState()
      val startPage = clampPage(parts[6].toIntOrNull() ?: 1)
      val maxReadable = (MAX_PAGE - startPage + 1).coerceAtLeast(1)
      val logs = if (parts[14].isBlank()) emptyList() else {
        parts[14].split(',').mapNotNull { entry ->
          val kv = entry.split('@')
          if (kv.size != 2) null else {
            val pages = kv[1].toIntOrNull() ?: return@mapNotNull null
            KhatmahDayLog(kv[0], pages.coerceAtLeast(0))
          }
        }.take(MAX_DAY_LOGS)
      }
      val snap = if (parts[15].isBlank()) null else {
        val sp = parts[15].split('@')
        if (sp.size != 4) null else {
          val prevComp = sp[1].toIntOrNull() ?: 0
          val delta = sp[2].toIntOrNull() ?: 0
          val prevLog = sp[3].toIntOrNull() ?: 0
          KhatmahTodayCheckSnapshot(sp[0], prevComp, delta, prevLog)
        }
      }
      val history = if (parts[16].isBlank()) emptyList() else {
        parts[16].split(',').mapNotNull { entry ->
          val hp = entry.split('@')
          if (hp.size != 6) null else {
            KhatmahHistoryEntry(
              id = hp[0],
              type = KhatmahType.fromId(hp[1]),
              startDateKey = hp[2],
              endDateKey = hp[3],
              startPage = clampPage(hp[4].toIntOrNull() ?: 1),
              totalPagesRead = (hp[5].toIntOrNull() ?: 0).coerceIn(0, MAX_PAGE),
            )
          }
        }.take(MAX_HISTORY)
      }
      KhatmahPersistedState(
        id = parts[1],
        status = KhatmahStatus.fromId(parts[2]),
        type = KhatmahType.fromId(parts[3]),
        startType = KhatmahStartType.fromId(parts[4]),
        startSurahId = (parts[5].toIntOrNull() ?: 1).coerceIn(1, 114),
        startPage = startPage,
        pagesCompleted = (parts[7].toIntOrNull() ?: 0).coerceIn(0, maxReadable),
        startDateKey = parts[8],
        completedDateKey = parts[9],
        totalDays = clampFixedDays(parts[10].toIntOrNull() ?: 30),
        recalcAnchorDateKey = parts[11],
        recalcRemainingDays = clampFixedDays(parts[12].toIntOrNull() ?: 30),
        openPagesPerDay = clampOpenPages(parts[13].toIntOrNull() ?: 2),
        dayLogs = logs,
        todayCheckSnapshot = snap,
        history = history,
        migratedFromSimpleWird = parts[17] == "true",
      )
    } catch (_: Exception) {
      KhatmahPersistedState()
    }
  }
}
