package com.example

import com.example.audio.QuranAudioLogic
import com.example.audio.QuranAudioLogic.MediaButtonCommand
import com.example.viewmodel.ListScrollPosition
import com.example.viewmodel.ListUiStateMemory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScrollAndServiceMemoryTest {

  @Test
  fun saveAndRestoreScrollPositions_independentPerListKey() {
    val memory = ListUiStateMemory()

    memory.saveScroll(ListUiStateMemory.KEY_MUSHAF_SURAHS, 18, 142)
    memory.saveScroll(ListUiStateMemory.KEY_MUSHAF_BOOKMARKS, 3, 28)
    memory.saveScroll(ListUiStateMemory.KEY_MUSHAF_DOWNLOADS, 7, 64)
    memory.saveScroll(ListUiStateMemory.KEY_ADHKAR_MAIN, 5, 90)
    memory.saveScroll(ListUiStateMemory.KEY_QURAN_LISTEN, 22, 110)
    memory.saveScroll(ListUiStateMemory.KEY_SETTINGS_MAIN, 4, 300)
    memory.saveScroll(ListUiStateMemory.KEY_SETTINGS_NOTIFICATIONS, 2, 75)
    memory.saveScroll(ListUiStateMemory.KEY_SETTINGS_BATTERY_GUIDE, 1, 50)
    memory.saveScroll(ListUiStateMemory.KEY_HOME_MAIN, 3, 180)
    memory.saveScroll(ListUiStateMemory.KEY_PRAYER_TIMES, 2, 44)
    memory.saveScroll(ListUiStateMemory.KEY_TAHFEEZ_PLAN, 6, 120)
    memory.saveScroll(ListUiStateMemory.KEY_TAHFEEZ_SCHEDULE, 14, 210)

    assertEquals(ListScrollPosition(18, 142), memory.getScroll(ListUiStateMemory.KEY_MUSHAF_SURAHS))
    assertEquals(ListScrollPosition(3, 28), memory.getScroll(ListUiStateMemory.KEY_MUSHAF_BOOKMARKS))
    assertEquals(ListScrollPosition(7, 64), memory.getScroll(ListUiStateMemory.KEY_MUSHAF_DOWNLOADS))
    assertEquals(ListScrollPosition(5, 90), memory.getScroll(ListUiStateMemory.KEY_ADHKAR_MAIN))
    assertEquals(ListScrollPosition(22, 110), memory.getScroll(ListUiStateMemory.KEY_QURAN_LISTEN))
    assertEquals(ListScrollPosition(4, 300), memory.getScroll(ListUiStateMemory.KEY_SETTINGS_MAIN))
    assertEquals(ListScrollPosition(2, 75), memory.getScroll(ListUiStateMemory.KEY_SETTINGS_NOTIFICATIONS))
    assertEquals(ListScrollPosition(1, 50), memory.getScroll(ListUiStateMemory.KEY_SETTINGS_BATTERY_GUIDE))
    assertEquals(ListScrollPosition(3, 180), memory.getScroll(ListUiStateMemory.KEY_HOME_MAIN))
    assertEquals(ListScrollPosition(2, 44), memory.getScroll(ListUiStateMemory.KEY_PRAYER_TIMES))
    assertEquals(ListScrollPosition(6, 120), memory.getScroll(ListUiStateMemory.KEY_TAHFEEZ_PLAN))
    assertEquals(ListScrollPosition(14, 210), memory.getScroll(ListUiStateMemory.KEY_TAHFEEZ_SCHEDULE))
  }

  @Test
  fun freshMemoryInstance_startsAtZero_simulatesColdRestart() {
    val memory = ListUiStateMemory()
    assertEquals(ListScrollPosition(0, 0), memory.getScroll(ListUiStateMemory.KEY_MUSHAF_SURAHS))
    assertEquals("", memory.getFilter(ListUiStateMemory.KEY_MUSHAF_FILTER).searchQuery)
    assertEquals(0, memory.getFilter(ListUiStateMemory.KEY_MUSHAF_FILTER).selectedSubTab)
  }

  @Test
  fun searchQueriesAndSubTabs_preservedIndependently() {
    val memory = ListUiStateMemory()

    memory.saveSearchQuery(ListUiStateMemory.KEY_MUSHAF_FILTER, "البقرة")
    memory.saveSelectedSubTab(ListUiStateMemory.KEY_MUSHAF_FILTER, 2)
    memory.saveSearchQuery(ListUiStateMemory.KEY_ADHKAR_MAIN, "الصباح")
    memory.saveSearchQuery(ListUiStateMemory.KEY_QURAN_LISTEN, "يس")

    val mushafFilter = memory.getFilter(ListUiStateMemory.KEY_MUSHAF_FILTER)
    assertEquals("البقرة", mushafFilter.searchQuery)
    assertEquals(2, mushafFilter.selectedSubTab)
    assertEquals("الصباح", memory.getFilter(ListUiStateMemory.KEY_ADHKAR_MAIN).searchQuery)
    assertEquals("يس", memory.getFilter(ListUiStateMemory.KEY_QURAN_LISTEN).searchQuery)
  }

  @Test
  fun negativeScrollValues_clampedToZero() {
    val memory = ListUiStateMemory()
    memory.saveScroll(ListUiStateMemory.KEY_ADHKAR_MAIN, -5, -120)
    assertEquals(ListScrollPosition(0, 0), memory.getScroll(ListUiStateMemory.KEY_ADHKAR_MAIN))
  }

  @Test
  fun mushafReturnException_sameSurahReturnsNull_differentSurahReturnsNewIdOnce() {
    val memory = ListUiStateMemory()

    // Case 1: Opened surah 18 from list and returned directly without changing surah -> restore scroll
    memory.recordOpenedSurahFromList(18)
    assertNull(memory.consumePendingMushafTargetSurahId())

    // Case 2: Opened surah 18 from list, tapped Next to 19 then 20 -> scroll list to 20 once
    memory.recordOpenedSurahFromList(18)
    memory.recordReaderSurahChanged(19)
    memory.recordReaderSurahChanged(20)
    assertEquals(20, memory.consumePendingMushafTargetSurahId())
    // Consumed once -> subsequent call returns null
    assertNull(memory.consumePendingMushafTargetSurahId())

    // Case 3: Opened surah outside list (e.g. Home resume card), navigated Next -> no Mushaf list jump
    memory.clearSurahListOrigin()
    memory.recordReaderSurahChanged(55)
    assertNull(memory.consumePendingMushafTargetSurahId())
  }

  @Test
  fun foregroundServiceLifecycle_andViewModelClearGuard() {
    // Active playing session keeps service & controller alive across Back/finish()
    val keepWhenPlaying = QuranAudioLogic.shouldKeepServiceAlive(
      isPlaying = true,
      isBuffering = false,
      hasPreparedSession = true,
      sleepTimerExpired = false,
      stoppedByUser = false,
      playlistFinished = false,
    )
    assertTrue(keepWhenPlaying)
    assertFalse(QuranAudioLogic.shouldReleaseControllerOnViewModelClear(keepWhenPlaying))

    // User stop / sleep timer expiry / playlist finish stops service & allows controller release
    val keepWhenStopped = QuranAudioLogic.shouldKeepServiceAlive(
      isPlaying = false,
      isBuffering = false,
      hasPreparedSession = false,
      sleepTimerExpired = false,
      stoppedByUser = true,
      playlistFinished = false,
    )
    assertFalse(keepWhenStopped)
    assertTrue(QuranAudioLogic.shouldReleaseControllerOnViewModelClear(keepWhenStopped))

    val keepAfterSleep = QuranAudioLogic.shouldKeepServiceAlive(
      isPlaying = true,
      isBuffering = false,
      hasPreparedSession = true,
      sleepTimerExpired = true,
      stoppedByUser = false,
      playlistFinished = false,
    )
    assertFalse(keepAfterSleep)

    val keepAfterPlaylistEnd = QuranAudioLogic.shouldKeepServiceAlive(
      isPlaying = false,
      isBuffering = false,
      hasPreparedSession = true,
      sleepTimerExpired = false,
      stoppedByUser = false,
      playlistFinished = true,
    )
    assertFalse(keepAfterPlaylistEnd)
  }

  @Test
  fun savePositionOnServiceStop_validatesSurahAndPosition() {
    assertTrue(QuranAudioLogic.shouldSavePositionOnServiceStop(18, "الكهف", 12345L))
    assertTrue(QuranAudioLogic.shouldSavePositionOnServiceStop(1, "الفاتحة", 0L))
    assertFalse(QuranAudioLogic.shouldSavePositionOnServiceStop(null, "الفاتحة", 100L))
    assertFalse(QuranAudioLogic.shouldSavePositionOnServiceStop(0, "الفاتحة", 100L))
    assertFalse(QuranAudioLogic.shouldSavePositionOnServiceStop(115, "الناس", 100L))
    assertFalse(QuranAudioLogic.shouldSavePositionOnServiceStop(18, "", 100L))
    assertFalse(QuranAudioLogic.shouldSavePositionOnServiceStop(18, "الكهف", -1L))
  }

  @Test
  fun mediaButtonKeyCodes_mapToExpectedCommands() {
    assertEquals(MediaButtonCommand.PLAY, QuranAudioLogic.resolveMediaButtonCommand(126))
    assertEquals(MediaButtonCommand.PAUSE, QuranAudioLogic.resolveMediaButtonCommand(127))
    assertEquals(MediaButtonCommand.PLAY_PAUSE, QuranAudioLogic.resolveMediaButtonCommand(85))
    assertEquals(MediaButtonCommand.PLAY_PAUSE, QuranAudioLogic.resolveMediaButtonCommand(79))
    assertEquals(MediaButtonCommand.NEXT, QuranAudioLogic.resolveMediaButtonCommand(87))
    assertEquals(MediaButtonCommand.PREVIOUS, QuranAudioLogic.resolveMediaButtonCommand(88))
    assertEquals(MediaButtonCommand.STOP, QuranAudioLogic.resolveMediaButtonCommand(86))
    assertNull(QuranAudioLogic.resolveMediaButtonCommand(24)) // volume up untouched
  }

  @Test
  fun taskRemoved_stopsPlaybackWhenPlayingPausedAndAfterSleepTimer() {
    // Playing -> stop playback & service immediately
    assertTrue(
      QuranAudioLogic.shouldStopPlaybackOnTaskRemoved(
        isPlaying = true,
        isBuffering = false,
        hasPreparedSession = true,
        sleepTimerExpired = false,
      ),
    )
    // Buffering -> stop playback & service immediately
    assertTrue(
      QuranAudioLogic.shouldStopPlaybackOnTaskRemoved(
        isPlaying = false,
        isBuffering = true,
        hasPreparedSession = false,
        sleepTimerExpired = false,
      ),
    )
    // Paused -> stop playback & service immediately
    assertTrue(
      QuranAudioLogic.shouldStopPlaybackOnTaskRemoved(
        isPlaying = false,
        isBuffering = false,
        hasPreparedSession = true,
        sleepTimerExpired = false,
      ),
    )
    // After sleep timer expired -> stop playback & service cleanly
    assertTrue(
      QuranAudioLogic.shouldStopPlaybackOnTaskRemoved(
        isPlaying = false,
        isBuffering = false,
        hasPreparedSession = true,
        sleepTimerExpired = true,
      ),
    )
  }

  @Test
  fun foregroundNotificationPinned_onlyWhilePlayingOrBuffering() {
    assertTrue(QuranAudioLogic.shouldKeepForegroundNotificationPinned(isPlaying = true, isBuffering = false))
    assertTrue(QuranAudioLogic.shouldKeepForegroundNotificationPinned(isPlaying = false, isBuffering = true))
    assertFalse(QuranAudioLogic.shouldKeepForegroundNotificationPinned(isPlaying = false, isBuffering = false))
  }
}
