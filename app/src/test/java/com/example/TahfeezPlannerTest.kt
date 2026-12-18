package com.example

import com.example.data.MushafDataParser
import com.example.model.QuranJuzData
import com.example.model.TahfeezBreakMode
import com.example.model.TahfeezPersistedState
import com.example.model.TahfeezPlanConfig
import com.example.model.TahfeezPlanMode
import com.example.model.TahfeezStartType
import com.example.util.TahfeezPlanner
import java.io.File
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TahfeezPlannerTest {

  private fun resolveAssetsDir(): File {
    val candidates = listOf(
      File("src/main/assets"),
      File("app/src/main/assets"),
    )
    return candidates.first { it.isDirectory }
  }

  @Test
  fun parsePositiveIntInput_supportsAsciiArabicIndicAndRejectsInvalid() {
    assertEquals(12, TahfeezPlanner.parsePositiveIntInput("12", 1, 120))
    assertEquals(6, TahfeezPlanner.parsePositiveIntInput("  ٦  ", 1, 120))
    assertEquals(604, TahfeezPlanner.parsePositiveIntInput("٦٠٤", 100, 1200))
    assertEquals(null, TahfeezPlanner.parsePositiveIntInput("0", 1, 120))
    assertEquals(null, TahfeezPlanner.parsePositiveIntInput("121", 1, 120))
    assertEquals(null, TahfeezPlanner.parsePositiveIntInput("abc", 1, 120))
    assertEquals(null, TahfeezPlanner.parsePositiveIntInput("", 1, 120))
  }

  @Test
  fun byMonthsPlan_coversExactRangeContinuouslyWithoutGapsOrOverlaps() {
    val config = TahfeezPlanConfig(
      mode = TahfeezPlanMode.BY_MONTHS,
      targetMonths = 6,
      totalMushafPages = 604,
      startType = TahfeezStartType.FROM_FATIHAH,
      breakWeekdays = setOf(Calendar.FRIDAY),
      breakMode = TahfeezBreakMode.REVIEW,
      startWeekday = Calendar.SATURDAY,
    )
    val summary = TahfeezPlanner.buildPlan(config)

    assertEquals(1, summary.effectiveStartPage)
    assertEquals(604, summary.totalMushafPages)
    assertEquals(604, summary.pagesToMemorize)
    assertTrue(summary.breakDaysCount > 0)

    val memDays = summary.days.filter { !it.isBreakDay }
    assertEquals(summary.memorizationDaysCount, memDays.size)
    assertEquals(1, memDays.first().startPage)
    assertEquals(604, memDays.last().endPage)
    assertEquals(604, memDays.sumOf { it.pageCount })

    for (i in 1 until memDays.size) {
      assertEquals(memDays[i - 1].endPage + 1, memDays[i].startPage)
    }

    val fridayEntries = summary.days.filter { it.weekdayCalendar == Calendar.FRIDAY }
    assertTrue(fridayEntries.isNotEmpty())
    assertTrue(fridayEntries.all { it.isBreakDay && it.breakMode == TahfeezBreakMode.REVIEW })
  }

  @Test
  fun byDailyPagesPlan_computesExpectedDaysAndMonthsAndLocksMushafTo604() {
    val standard = TahfeezPlanner.buildPlan(
      TahfeezPlanConfig(
        mode = TahfeezPlanMode.BY_DAILY_PAGES,
        dailyPagesTarget = 2,
        totalMushafPages = 604,
        breakWeekdays = emptySet(),
      ),
    )
    assertEquals(604, standard.totalMushafPages)
    assertEquals(302, standard.memorizationDaysCount)
    assertEquals(0, standard.breakDaysCount)
    assertEquals(302, standard.totalScheduleDays)
    assertEquals(302.0 / 30.0, standard.estimatedMonths, 0.001)

    val lockedEvenIfConfigDiffers = TahfeezPlanner.buildPlan(
      TahfeezPlanConfig(
        mode = TahfeezPlanMode.BY_DAILY_PAGES,
        dailyPagesTarget = 5,
        totalMushafPages = 500,
        breakWeekdays = emptySet(),
      ),
    )
    assertEquals(604, lockedEvenIfConfigDiffers.totalMushafPages)
    assertEquals(121, lockedEvenIfConfigDiffers.memorizationDaysCount)
  }

  @Test
  fun startPoints_resolveFatihahJuzAndLastMemorizedProperly() {
    assertEquals(
      1,
      TahfeezPlanner.resolveStartPageForConfig(
        TahfeezPlanConfig(startType = TahfeezStartType.FROM_FATIHAH),
        lastMemorizedPage = 45,
      ),
    )
    assertEquals(
      1,
      TahfeezPlanner.resolveStartPageForConfig(
        TahfeezPlanConfig(startType = TahfeezStartType.FROM_JUZ, startJuz = 1),
        lastMemorizedPage = 0,
      ),
    )
    assertEquals(
      282,
      TahfeezPlanner.resolveStartPageForConfig(
        TahfeezPlanConfig(startType = TahfeezStartType.FROM_JUZ, startJuz = 15),
        lastMemorizedPage = 0,
      ),
    )
    assertEquals(
      582,
      TahfeezPlanner.resolveStartPageForConfig(
        TahfeezPlanConfig(startType = TahfeezStartType.FROM_JUZ, startJuz = 30),
        lastMemorizedPage = 0,
      ),
    )
    assertEquals(
      101,
      TahfeezPlanner.resolveStartPageForConfig(
        TahfeezPlanConfig(startType = TahfeezStartType.FROM_LAST_MEMORIZED),
        lastMemorizedPage = 100,
      ),
    )
    assertEquals(
      1,
      TahfeezPlanner.resolveStartPageForConfig(
        TahfeezPlanConfig(startType = TahfeezStartType.FROM_LAST_MEMORIZED),
        lastMemorizedPage = QuranJuzData.DEFAULT_TOTAL_PAGES,
      ),
    )
  }

  @Test
  fun persistedStateJsonRoundTrip_preservesConfigCompletedDaysAndLastMemorized() {
    val original = TahfeezPersistedState(
      hasSavedPlan = true,
      config = TahfeezPlanConfig(
        mode = TahfeezPlanMode.BY_DAILY_PAGES,
        targetMonths = 12,
        dailyPagesTarget = 3,
        totalMushafPages = 604,
        startType = TahfeezStartType.FROM_JUZ,
        startJuz = 28,
        startPageOverride = 542,
        breakWeekdays = setOf(Calendar.FRIDAY, Calendar.SATURDAY),
        breakMode = TahfeezBreakMode.REST,
        startWeekday = Calendar.SUNDAY,
        createdAtMillis = 1_750_000_000_000L,
      ),
      completedDayIndices = setOf(1, 2, 4),
      lastMemorizedPage = 550,
    )

    val json = TahfeezPlanner.encodePersistedState(original)
    val decoded = TahfeezPlanner.decodePersistedState(json)

    assertTrue(decoded.hasSavedPlan)
    assertEquals(original.config, decoded.config)
    assertEquals(original.completedDayIndices, decoded.completedDayIndices)
    assertEquals(original.lastMemorizedPage, decoded.lastMemorizedPage)
    assertFalse(TahfeezPlanner.decodePersistedState("not-json").hasSavedPlan)
  }

  @Test
  fun findSurahNameForPage_mapsRealQuranAssetsAccurately() {
    val assets = resolveAssetsDir()
    val rawCatalog = MushafDataParser.parseQuranJson(File(assets, "data/quran.json").readText())
    val pagesMap = MushafDataParser.parsePagesJson(File(assets, "data/pages.json").readText())
    val surahs = MushafDataParser.attachPages(rawCatalog, pagesMap).summaries
    assertEquals("الفاتحة", TahfeezPlanner.findSurahNameForPage(surahs, 1))
    assertEquals("البقرة", TahfeezPlanner.findSurahNameForPage(surahs, 2))
    assertEquals("الإسراء", TahfeezPlanner.findSurahNameForPage(surahs, 293))
    assertEquals("الكهف", TahfeezPlanner.findSurahNameForPage(surahs, 294))
    assertEquals("الملك", TahfeezPlanner.findSurahNameForPage(surahs, 562))
  }
}
