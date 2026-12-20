package com.example.model

import androidx.compose.runtime.Immutable

enum class KhatmahStatus(val id: String, val labelAr: String) {
  NONE("none", "لا توجد ختمة"),
  ACTIVE("active", "نشطة"),
  PAUSED("paused", "متوقفة مؤقتًا"),
  COMPLETED("completed", "مكتملة");

  companion object {
    fun fromId(id: String?): KhatmahStatus =
      entries.firstOrNull { it.id == id } ?: NONE
  }
}

enum class KhatmahType(val id: String, val labelAr: String) {
  FIXED_DURATION("fixed_duration", "بمدة محددة"),
  OPEN("open", "ختمة مفتوحة");

  companion object {
    fun fromId(id: String?): KhatmahType =
      entries.firstOrNull { it.id == id } ?: OPEN
  }
}

enum class KhatmahStartType(val id: String, val labelAr: String) {
  AL_FATIHAH("al_fatihah", "من الفاتحة (ص ١)"),
  SURAH("surah", "من سورة محددة"),
  PAGE("page", "من صفحة محددة");

  companion object {
    fun fromId(id: String?): KhatmahStartType =
      entries.firstOrNull { it.id == id } ?: AL_FATIHAH
  }
}

@Immutable
data class KhatmahDayLog(
  val dateKey: String,
  val pagesRead: Int,
)

@Immutable
data class KhatmahTodayCheckSnapshot(
  val dateKey: String,
  val previousPagesCompleted: Int,
  val appliedPagesDelta: Int,
  val previousDayLogPages: Int,
)

@Immutable
data class KhatmahHistoryEntry(
  val id: String,
  val type: KhatmahType,
  val startDateKey: String,
  val endDateKey: String,
  val startPage: Int,
  val totalPagesRead: Int,
)

@Immutable
data class KhatmahPersistedState(
  val id: String = "",
  val status: KhatmahStatus = KhatmahStatus.NONE,
  val type: KhatmahType = KhatmahType.OPEN,
  val startType: KhatmahStartType = KhatmahStartType.AL_FATIHAH,
  val startSurahId: Int = 1,
  val startPage: Int = 1,
  val pagesCompleted: Int = 0,
  val startDateKey: String = "",
  val completedDateKey: String = "",
  val totalDays: Int = 30,
  val recalcAnchorDateKey: String = "",
  val recalcRemainingDays: Int = 30,
  val openPagesPerDay: Int = 2,
  val dayLogs: List<KhatmahDayLog> = emptyList(),
  val todayCheckSnapshot: KhatmahTodayCheckSnapshot? = null,
  val history: List<KhatmahHistoryEntry> = emptyList(),
  val migratedFromSimpleWird: Boolean = false,
) {
  val totalPagesToRead: Int
    get() = (MUSHAF_LAST_PAGE - startPage.coerceIn(1, MUSHAF_LAST_PAGE) + 1).coerceAtLeast(1)

  val remainingPages: Int
    get() = (totalPagesToRead - pagesCompleted.coerceIn(0, totalPagesToRead)).coerceAtLeast(0)

  val firstUnreadPage: Int
    get() = (startPage.coerceIn(1, MUSHAF_LAST_PAGE) + pagesCompleted.coerceIn(0, totalPagesToRead))
      .coerceIn(1, MUSHAF_LAST_PAGE)

  val lastReadPage: Int
    get() = if (pagesCompleted <= 0) {
      0
    } else {
      (startPage.coerceIn(1, MUSHAF_LAST_PAGE) + pagesCompleted - 1).coerceIn(1, MUSHAF_LAST_PAGE)
    }

  val progressFraction: Float
    get() = (pagesCompleted.toFloat() / totalPagesToRead.toFloat()).coerceIn(0f, 1f)

  val progressPercent: Int
    get() = (progressFraction * 100f).toInt().coerceIn(0, 100)

  companion object {
    const val MUSHAF_FIRST_PAGE = 1
    const val MUSHAF_LAST_PAGE = 604
  }
}

@Immutable
data class KhatmahTodaySummary(
  val isActive: Boolean,
  val dateKey: String,
  val targetPagesToday: Int,
  val pagesReadToday: Int,
  val isTodayCompleted: Boolean,
  val rangeStartPage: Int,
  val rangeEndPage: Int,
  val remainingPages: Int,
  val remainingDays: Int?,
  val estimatedDaysOpen: Int?,
  val openEstimateLabelAr: String?,
  val firstUnreadPage: Int,
)
