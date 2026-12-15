package com.example

import com.example.data.coerceFiniteDouble
import com.example.security.BackupIntegrityHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupValidationTest {

  private fun sampleBackupJsonString(): String =
    """
    {
      "exportedAt": "2026-12-15",
      "settings": {
        "themeId": "islamic_green",
        "themeMode": "auto",
        "dhikrFontSizeSp": 26.0
      },
      "tasbeeh": {
        "selectedPresetId": "subhanallah",
        "customText": "سبحان الله وبحمده",
        "target": 33,
        "lifetimeTotal": 500
      }
    }
    """.trimIndent()

  @Test
  fun coerceFiniteDouble_rejectsNaNAndInfinityAndClampsBounds() {
    assertNull(coerceFiniteDouble(Double.NaN, 20.0, 48.0))
    assertNull(coerceFiniteDouble(Double.POSITIVE_INFINITY, -89.9, 89.9))
    assertNull(coerceFiniteDouble(Double.NEGATIVE_INFINITY, -180.0, 180.0))

    assertEquals(20.0, coerceFiniteDouble(12.0, 20.0, 48.0)!!, 0.0)
    assertEquals(48.0, coerceFiniteDouble(64.0, 20.0, 48.0)!!, 0.0)
    assertEquals(30.5, coerceFiniteDouble(30.5, 20.0, 48.0)!!, 0.0)
    assertEquals(-89.9, coerceFiniteDouble(-95.0, -89.9, 89.9)!!, 0.0)
    assertEquals(180.0, coerceFiniteDouble(185.0, -180.0, 180.0)!!, 0.0)
  }

  @Test
  fun sealedV2Backup_verifiesCleanlyEvenWithPrettyFormatting() {
    val sealed = BackupIntegrityHelper.sealRawBackupJson(sampleBackupJsonString())
    assertTrue(sealed.contains("\"version\": 2"))
    assertTrue(sealed.contains("\"integrityMac\""))

    val result = BackupIntegrityHelper.verifyBackupEnvelope(sealed)
    assertTrue(result is BackupIntegrityHelper.VerificationResult.VerifiedV2)
  }

  @Test
  fun sealedV2Backup_rejectsTamperedFieldsAndStrippedMac() {
    val sealed = BackupIntegrityHelper.sealRawBackupJson(sampleBackupJsonString())

    // Tamper lifetimeTotal by 1
    val tamperedValue = sealed.replace("\"lifetimeTotal\": 500", "\"lifetimeTotal\": 501")
    assertFalse(tamperedValue == sealed)
    val res1 = BackupIntegrityHelper.verifyBackupEnvelope(tamperedValue)
    assertTrue(res1 is BackupIntegrityHelper.VerificationResult.Rejected)

    // Tamper themeId
    val tamperedTheme = sealed.replace("\"islamic_green\"", "\"royal_blue\"")
    val resTheme = BackupIntegrityHelper.verifyBackupEnvelope(tamperedTheme)
    assertTrue(resTheme is BackupIntegrityHelper.VerificationResult.Rejected)

    // Forged MAC
    val macIdx = sealed.indexOf("\"integrityMac\"")
    assertTrue(macIdx > 0)
    val forgedMac = sealed.substring(0, macIdx) + "\"integrityMac\": \"AAAA_FORGED\"\n}"
    val res3 = BackupIntegrityHelper.verifyBackupEnvelope(forgedMac)
    assertTrue(res3 is BackupIntegrityHelper.VerificationResult.Rejected)

    // Strip MAC while keeping version 2
    val strippedMac = sealed.replace(Regex(",\\s*\"integrityMac\":\\s*\"[^\"]+\""), "")
    val res2 = BackupIntegrityHelper.verifyBackupEnvelope(strippedMac)
    assertTrue(res2 is BackupIntegrityHelper.VerificationResult.Rejected)
  }

  @Test
  fun envelopeRejectsOversizedUnknownVersionAndAllowsLegacyV1() {
    val huge = "{\"settings\":{},\"pad\":\"" + "a".repeat(BackupIntegrityHelper.MAX_BACKUP_BYTES + 10) + "\"}"
    val resHuge = BackupIntegrityHelper.verifyBackupEnvelope(huge)
    assertTrue(resHuge is BackupIntegrityHelper.VerificationResult.Rejected)

    val badVersion = """{"version": 99, "settings": {}}"""
    val resBadVer = BackupIntegrityHelper.verifyBackupEnvelope(badVersion)
    assertTrue(resBadVer is BackupIntegrityHelper.VerificationResult.Rejected)

    val noSections = """{"version": 1, "unknown": 123}"""
    val resEmpty = BackupIntegrityHelper.verifyBackupEnvelope(noSections)
    assertTrue(resEmpty is BackupIntegrityHelper.VerificationResult.Rejected)

    val legacyV1 = """{"version": 1, "settings": {"themeId": "emerald"}}"""
    val resV1 = BackupIntegrityHelper.verifyBackupEnvelope(legacyV1)
    assertTrue(resV1 is BackupIntegrityHelper.VerificationResult.LegacyV1Allowed)
  }

  @Test
  fun sanitizeSingleLineTextAndCycleKeyValidationEnforceBounds() {
    assertEquals("سبحان الله", BackupIntegrityHelper.sanitizeSingleLineText("  سبحان\u0000\n الله  "))
    assertEquals(200, BackupIntegrityHelper.sanitizeSingleLineText("a".repeat(350)).length)

    assertTrue(BackupIntegrityHelper.isValidCycleKey("2026-12-15:fajr"))
    assertTrue(BackupIntegrityHelper.isValidCycleKey("2026-12-15:isha"))
    assertFalse(BackupIntegrityHelper.isValidCycleKey("2026-12-15:invalid"))
    assertFalse(BackupIntegrityHelper.isValidCycleKey("../etc/passwd:fajr"))

    assertTrue(BackupIntegrityHelper.isValidIsoDate("2026-12-15"))
    assertFalse(BackupIntegrityHelper.isValidIsoDate("2026/12/15"))
  }
}
