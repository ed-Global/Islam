package com.example

import com.example.audio.QuranMediaNotificationLogic
import com.example.model.toArabicIndicDigits
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuranMediaNotificationTest {

  @Test
  fun buildMetadataFields_populatesArabicTitleArtistAlbumAndSubText() {
    val fields = QuranMediaNotificationLogic.buildMetadataFields(
      surahId = 2,
      surahNameAr = "البقرة",
      activeReciterName = "مشاري راشد العفاسي",
      fallbackReciterName = "قارئ احتياطي",
      activeAyahId = 45,
      isRecitingBasmalah = false,
      sleepTimerRemainingSec = 0,
      sleepTimerUntilSurahEnd = false,
      durationMs = 1_234_000L,
    )

    assertEquals("سورة البقرة", fields.title)
    assertEquals("مشاري راشد العفاسي", fields.artist)
    assertEquals("القرآن الكريم", fields.album)
    assertEquals("الآية ${toArabicIndicDigits(45)} من ${toArabicIndicDigits(286)}", fields.subText)
    assertEquals(1_234_000L, fields.durationMs)
  }

  @Test
  fun buildSubText_includesSleepTimerAndHandlesUntilSurahEnd() {
    val withMinutes = QuranMediaNotificationLogic.buildSubText(
      surahId = 36,
      activeAyahId = 12,
      isRecitingBasmalah = false,
      sleepTimerRemainingSec = 125, // rounds up to 3 mins
      sleepTimerUntilSurahEnd = false,
    )
    assertTrue(withMinutes.contains("الآية ${toArabicIndicDigits(12)} من ${toArabicIndicDigits(83)}"))
    assertTrue(withMinutes.contains("النوم بعد ${toArabicIndicDigits(3)} د"))

    val untilEnd = QuranMediaNotificationLogic.buildSubText(
      surahId = 18,
      activeAyahId = 1,
      isRecitingBasmalah = false,
      sleepTimerRemainingSec = 0,
      sleepTimerUntilSurahEnd = true,
    )
    assertTrue(untilEnd.contains("إيقاف بعد السورة"))
  }

  @Test
  fun buildSubText_handlesBasmalahWindowWithoutMixingFatihahOrTawbah() {
    val baqarahBasmalah = QuranMediaNotificationLogic.buildSubText(
      surahId = 2,
      activeAyahId = 1,
      isRecitingBasmalah = true,
      sleepTimerRemainingSec = 0,
      sleepTimerUntilSurahEnd = false,
    )
    assertTrue(baqarahBasmalah.startsWith("البسملة"))

    val tawbah = QuranMediaNotificationLogic.buildSubText(
      surahId = 9,
      activeAyahId = 1,
      isRecitingBasmalah = true, // must be ignored for Tawbah
      sleepTimerRemainingSec = 0,
      sleepTimerUntilSurahEnd = false,
    )
    assertFalse(tawbah.contains("البسملة"))
    assertTrue(tawbah.contains("الآية ${toArabicIndicDigits(1)} من ${toArabicIndicDigits(129)}"))
  }

  @Test
  fun formatSleepTimerSubTextAr_returnsNullWhenInactive() {
    assertNull(QuranMediaNotificationLogic.formatSleepTimerSubTextAr(0, false))
    assertNull(QuranMediaNotificationLogic.formatSleepTimerSubTextAr(-5, false))
  }

  @Test
  fun safeArtworkTitleAndCacheKey_handleBlankInputsGracefully() {
    assertEquals("القرآن الكريم", QuranMediaNotificationLogic.safeArtworkTitle("   "))
    assertEquals("سورة الكهف", QuranMediaNotificationLogic.safeArtworkTitle("الكهف"))
    val key1 = QuranMediaNotificationLogic.artworkCacheKey(18, "الكهف", 0xFF0A4D35.toInt(), 0xFFD4AF37.toInt())
    val key2 = QuranMediaNotificationLogic.artworkCacheKey(18, "الكهف", 0xFF1B1D22.toInt(), 0xFF7FB69E.toInt())
    assertTrue(key1 != key2)
  }
}
