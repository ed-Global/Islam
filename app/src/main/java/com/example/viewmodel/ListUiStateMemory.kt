package com.example.viewmodel

/**
 * In-memory scroll position for a LazyColumn list.
 * Intentionally NOT persisted to disk/DataStore: survives tab switches,
 * sub-screen navigation, and Activity recreation/rotation via ViewModel,
 * and resets naturally when the app process is closed.
 */
data class ListScrollPosition(
    val firstVisibleItemIndex: Int = 0,
    val firstVisibleItemScrollOffset: Int = 0
)

/**
 * In-memory filter/search/sub-tab state associated with a list screen.
 */
data class ListFilterState(
    val searchQuery: String = "",
    val selectedSubTab: Int = 0
)

/**
 * Centralized, process-memory-only holder for list scroll positions,
 * search queries, and sub-tab selections, plus the Mushaf reader return target
 * exception (when user changes surah via Prev/Next inside SurahReaderScreen).
 */
class ListUiStateMemory {
    private val scrollPositions = mutableMapOf<String, ListScrollPosition>()
    private val filterStates = mutableMapOf<String, ListFilterState>()

    // Exception tracking for Surah list -> SurahReaderScreen -> Prev/Next -> Back.
    private var readerOpenedFromSurahList: Boolean = false
    private var readerInitialSurahId: Int? = null
    private var readerCurrentSurahId: Int? = null

    fun saveScroll(key: String, firstVisibleItemIndex: Int, firstVisibleItemScrollOffset: Int) {
        val safeIndex = firstVisibleItemIndex.coerceAtLeast(0)
        val safeOffset = firstVisibleItemScrollOffset.coerceAtLeast(0)
        scrollPositions[key] = ListScrollPosition(safeIndex, safeOffset)
    }

    fun getScroll(key: String): ListScrollPosition =
        scrollPositions[key] ?: ListScrollPosition()

    fun saveSearchQuery(key: String, query: String) {
        val current = filterStates[key] ?: ListFilterState()
        filterStates[key] = current.copy(searchQuery = query)
    }

    fun saveSelectedSubTab(key: String, tabIndex: Int) {
        val current = filterStates[key] ?: ListFilterState()
        filterStates[key] = current.copy(selectedSubTab = tabIndex.coerceAtLeast(0))
    }

    fun getFilter(key: String): ListFilterState =
        filterStates[key] ?: ListFilterState()

    /**
     * Records that a surah was opened directly from the Mushaf surah list.
     */
    fun recordOpenedSurahFromList(surahId: Int) {
        readerOpenedFromSurahList = true
        readerInitialSurahId = surahId
        readerCurrentSurahId = surahId
    }

    /**
     * Records that a surah was opened outside the Mushaf surah list
     * (e.g., Home resume card, Quick Access, bookmark shortcut).
     */
    fun clearSurahListOrigin() {
        readerOpenedFromSurahList = false
        readerInitialSurahId = null
        readerCurrentSurahId = null
    }

    /**
     * Updates the currently viewed surah while the reader is active
     * (e.g., user tapped Previous/Next surah inside SurahReaderScreen).
     */
    fun recordReaderSurahChanged(surahId: Int) {
        if (readerOpenedFromSurahList) {
            readerCurrentSurahId = surahId
        }
    }

    /**
     * Returns the target surah ID to scroll the Mushaf surah list to IF AND ONLY IF
     * the user opened a surah from the list AND navigated to a different surah
     * inside SurahReaderScreen before returning.
     * Clears tracking after consumption so subsequent returns restore normal scroll.
     */
    fun consumePendingMushafTargetSurahId(): Int? {
        val target = if (
            readerOpenedFromSurahList &&
            readerInitialSurahId != null &&
            readerCurrentSurahId != null &&
            readerCurrentSurahId != readerInitialSurahId
        ) {
            readerCurrentSurahId
        } else {
            null
        }
        clearSurahListOrigin()
        return target
    }

    companion object {
        const val KEY_MUSHAF_SURAHS = "mushaf_surahs"
        const val KEY_MUSHAF_BOOKMARKS = "mushaf_bookmarks"
        const val KEY_MUSHAF_DOWNLOADS = "mushaf_downloads"
        const val KEY_MUSHAF_FILTER = "mushaf_filter"
        const val KEY_ADHKAR_MAIN = "adhkar_main"
        const val KEY_QURAN_LISTEN = "quran_listen"
        const val KEY_SETTINGS_MAIN = "settings_main"
        const val KEY_SETTINGS_NOTIFICATIONS = "settings_notifications"
        const val KEY_SETTINGS_BATTERY_GUIDE = "settings_battery_guide"
        const val KEY_HOME_MAIN = "home_main"
        const val KEY_PRAYER_TIMES = "prayer_times"
        const val KEY_TAHFEEZ_PLAN = "tahfeez_plan"
        const val KEY_TAHFEEZ_SCHEDULE = "tahfeez_schedule"
    }
}
