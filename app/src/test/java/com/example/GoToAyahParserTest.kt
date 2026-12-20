package com.example

import com.example.util.GoToAyahParser
import com.example.util.GoToAyahTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GoToAyahParserTest {

  @Test
  fun testPlainAyahNumberValidation() {
    assertEquals(GoToAyahTarget(2, 255), GoToAyahParser.parse("255", selectedSurahId = 2))
    assertEquals(GoToAyahTarget(2, 255), GoToAyahParser.parse("٢٥٥", selectedSurahId = 2))
    assertEquals(GoToAyahTarget(1, 7), GoToAyahParser.parse("7", selectedSurahId = 1))
    assertNull(GoToAyahParser.parse("8", selectedSurahId = 1))
    assertNull(GoToAyahParser.parse("0", selectedSurahId = 2))
    assertNull(GoToAyahParser.parse("-3", selectedSurahId = 2))
    assertNull(GoToAyahParser.parse("", selectedSurahId = 2))
  }

  @Test
  fun testSurahColonAyahFormatAndBounds() {
    assertEquals(GoToAyahTarget(2, 255), GoToAyahParser.parse("2:255", selectedSurahId = 1))
    assertEquals(GoToAyahTarget(2, 255), GoToAyahParser.parse("٢:٢٥٥", selectedSurahId = 1))
    assertEquals(GoToAyahTarget(18, 110), GoToAyahParser.parse("18:110", selectedSurahId = 1))
    assertEquals(GoToAyahTarget(112, 4), GoToAyahParser.parse("112:4", selectedSurahId = 1))
    assertNull(GoToAyahParser.parse("112:5", selectedSurahId = 1))
    assertNull(GoToAyahParser.parse("115:1", selectedSurahId = 1))
    assertNull(GoToAyahParser.parse("0:1", selectedSurahId = 1))
    assertNull(GoToAyahParser.parse("2:255:1", selectedSurahId = 1))
    assertNull(GoToAyahParser.parse("abc", selectedSurahId = 1))
  }
}
