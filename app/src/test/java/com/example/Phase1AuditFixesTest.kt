package com.example

import com.example.audio.QuranDownloadLogic
import com.example.model.NotificationSettings
import com.example.model.PrayerCalculationMethod
import com.example.model.PrayerCountry
import com.example.model.PrayerSettings
import com.example.util.NotificationPlanner
import java.util.Calendar
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase1AuditFixesTest {

  @Test
  fun downloadIntegrityRejectsTruncatedStreamAndUndersizedFiles() {
    // Undersized (< 2048 bytes) rejected even if Content-Length matches
    assertFalse(QuranDownloadLogic.isCompleteDownloadSize(1_024L, 1_024L))
    assertFalse(QuranDownloadLogic.isCompleteDownloadSize(0L, -1L))

    // Truncated (> 2048 bytes but smaller than Content-Length) rejected
    assertFalse(QuranDownloadLogic.isCompleteDownloadSize(50_000L, 120_000L))
    assertFalse(QuranDownloadLogic.isCompleteDownloadSize(120_001L, 120_000L))

    // Exact Content-Length match accepted
    assertTrue(QuranDownloadLogic.isCompleteDownloadSize(120_000L, 120_000L))

    // Unknown Content-Length (-1L) accepted when above minimum threshold
    assertTrue(QuranDownloadLogic.isCompleteDownloadSize(8_192L, -1L))
  }

  @Test
  fun audioHeaderValidationAcceptsRealAudioAndRejectsTextErrorPayloads() {
    // ID3v2 MP3 header
    assertTrue(
      QuranDownloadLogic.isValidAudioHeaderBytes(
        byteArrayOf('I'.code.toByte(), 'D'.code.toByte(), '3'.code.toByte(), 0x03, 0x00, 0x00, 0x00, 0x00)
      )
    )
    // MPEG ADTS / MP3 frame sync (0xFFFB)
    assertTrue(
      QuranDownloadLogic.isValidAudioHeaderBytes(
        byteArrayOf(0xFF.toByte(), 0xFB.toByte(), 0x90.toByte(), 0x00)
      )
    )
    // OggS
    assertTrue(
      QuranDownloadLogic.isValidAudioHeaderBytes("OggS\u0000\u0002\u0000\u0000".toByteArray())
    )
    // fLaC
    assertTrue(
      QuranDownloadLogic.isValidAudioHeaderBytes("fLaC\u0000\u0000\u0000\u0022".toByteArray())
    )
    // RIFF/WAV
    assertTrue(
      QuranDownloadLogic.isValidAudioHeaderBytes("RIFF\u0024\u0000\u0000\u0000".toByteArray())
    )
    // MP4 / M4A ("....ftyp")
    assertTrue(
      QuranDownloadLogic.isValidAudioHeaderBytes(
        byteArrayOf(0x00, 0x00, 0x00, 0x20, 'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte())
      )
    )

    // HTML / JSON / plain text / too-short payloads must be rejected
    assertFalse(QuranDownloadLogic.isValidAudioHeaderBytes("<!DOCTYPE html>".toByteArray()))
    assertFalse(QuranDownloadLogic.isValidAudioHeaderBytes("{\"error\":\"not found\"}".toByteArray()))
    assertFalse(QuranDownloadLogic.isValidAudioHeaderBytes("Access Denied".toByteArray()))
    assertFalse(QuranDownloadLogic.isValidAudioHeaderBytes(byteArrayOf(0x00, 0x01, 0x02)))
  }

  @Test
  fun notificationScheduleHasNoPastAlarmsAndNoDuplicateRequestCodes() {
    val tz = TimeZone.getTimeZone("Africa/Cairo")
    val nowCal = Calendar.getInstance(tz).apply {
      clear()
      set(2026, Calendar.DECEMBER, 18, 13, 30, 0)
    }
    val nowMillis = nowCal.timeInMillis
    val specs = NotificationPlanner.build7DaySchedule(
      prayerSettings = PrayerSettings(
        selectedCountry = PrayerCountry.EGYPT,
        calculationMethod = PrayerCalculationMethod.EGYPTIAN,
        selectedCityId = "cairo",
        useGpsLocation = false,
      ),
      notificationSettings = NotificationSettings(
        iqamaEnabled = true,
      ),
      nowMillis = nowMillis,
      timeZone = tz,
    )

    assertTrue(specs.isNotEmpty())
    assertTrue("No alarm should be in the past", specs.all { it.triggerAtMillis > nowMillis })

    val requestCodes = specs.map { it.requestCode }
    assertEquals("All notification requestCodes must be unique", requestCodes.size, requestCodes.toSet().size)
  }
}
