package com.example

import com.example.security.AppIntegrityGuard
import com.example.security.AssetIntegrityManifest
import com.example.security.IntentSecurityHelper
import com.example.util.ArabicDateFormatter
import com.example.viewmodel.normalizeArabicForSearch
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Date
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SecurityAndBugFixTest {

  private fun resolveAssetsRoot(): File {
    val candidates = listOf(
      File("src/main/assets"),
      File("app/src/main/assets"),
    )
    return candidates.firstOrNull { it.isDirectory }
      ?: error("Unable to locate app/src/main/assets directory")
  }

  @Test
  fun intentSecurityHelper_signsAndRejectsForgedNavigationIntents() {
    val secret = IntentSecurityHelper.generateSecretToken()
    val otherSecret = IntentSecurityHelper.generateSecretToken()
    val tag = IntentSecurityHelper.signNavigationPayload(
      secretToken = secret,
      targetTab = "HOME",
      targetCategoryId = "after_prayer",
      targetCycleKey = "2026-12-15:asr",
    )
    assertNotNull(tag)

    // Authentic navigation passes
    assertTrue(
      IntentSecurityHelper.verifyNavigationPayload(
        secretToken = secret,
        suppliedTag = tag,
        targetTab = "HOME",
        targetCategoryId = "after_prayer",
        targetCycleKey = "2026-12-15:asr",
      ),
    )

    // Wrong install secret fails
    assertFalse(
      IntentSecurityHelper.verifyNavigationPayload(
        secretToken = otherSecret,
        suppliedTag = tag,
        targetTab = "HOME",
        targetCategoryId = "after_prayer",
        targetCycleKey = "2026-12-15:asr",
      ),
    )

    // Tampered tab fails
    assertFalse(
      IntentSecurityHelper.verifyNavigationPayload(
        secretToken = secret,
        suppliedTag = tag,
        targetTab = "SETTINGS",
        targetCategoryId = "after_prayer",
        targetCycleKey = "2026-12-15:asr",
      ),
    )

    // Tampered categoryId fails
    assertFalse(
      IntentSecurityHelper.verifyNavigationPayload(
        secretToken = secret,
        suppliedTag = tag,
        targetTab = "HOME",
        targetCategoryId = "morning",
        targetCycleKey = "2026-12-15:asr",
      ),
    )

    // Missing or unlisted tab fails
    val bogusTabTag = IntentSecurityHelper.signNavigationPayload(
      secretToken = secret,
      targetTab = "EVIL_TAB",
      targetCategoryId = null,
      targetCycleKey = null,
    )
    assertFalse(
      IntentSecurityHelper.verifyNavigationPayload(
        secretToken = secret,
        suppliedTag = bogusTabTag,
        targetTab = "EVIL_TAB",
        targetCategoryId = null,
        targetCycleKey = null,
      ),
    )
  }

  @Test
  fun buildTimeAssetManifestMatchesActualCoreAssetsAndAll114TafsirFiles() {
    val assetsRoot = resolveAssetsRoot()

    // Core religious assets match build-time generated SHA-256 digests
    assertEquals(4, AssetIntegrityManifest.coreAssetSha256.size)
    for ((relPath, expectedHash) in AssetIntegrityManifest.coreAssetSha256) {
      val file = File(assetsRoot, relPath)
      assertTrue("Missing asset $relPath", file.isFile)
      val actualHash = file.inputStream().use { AppIntegrityGuard.sha256Hex(it) }
      assertTrue(
        "SHA-256 mismatch for $relPath",
        AppIntegrityGuard.constantTimeEqualsHex(expectedHash, actualHash),
      )
    }

    // Altered bytes must fail SHA-256 check
    val quranExpected = AssetIntegrityManifest.coreAssetSha256.getValue("data/quran.json")
    val fakeHash = AppIntegrityGuard.sha256Hex(
      ByteArrayInputStream("tampered".toByteArray(StandardCharsets.UTF_8)),
    )
    assertFalse(AppIntegrityGuard.constantTimeEqualsHex(quranExpected, fakeHash))

    // Sorted 114-surah tafsir manifest hash matches
    val tafsirDir = File(assetsRoot, "data/tafsir/ar-tafsir-muyassar")
    val tafsirFiles = tafsirDir.listFiles()
      ?.filter { it.isFile && it.extension == "json" }
      ?.sortedBy { it.name }
      .orEmpty()
    assertEquals(114, tafsirFiles.size)
    assertEquals(114, AssetIntegrityManifest.TAFSIR_MUYASSAR_FILE_COUNT)

    val digest = MessageDigest.getInstance("SHA-256")
    for (file in tafsirFiles) {
      val fileHash = file.inputStream().use { AppIntegrityGuard.sha256Hex(it) }
      digest.update("${file.name}:$fileHash\n".toByteArray(StandardCharsets.UTF_8))
    }
    val actualManifest = digest.digest().joinToString("") { "%02x".format(it) }
    assertTrue(
      AppIntegrityGuard.constantTimeEqualsHex(
        AssetIntegrityManifest.TAFSIR_MUYASSAR_MANIFEST_SHA256,
        actualManifest,
      ),
    )
  }

  @Test
  fun arabicDateFormatter_doesNotCorruptTodayCacheWhenFormattingHistoricalDate() {
    val todayFormatted = ArabicDateFormatter.formatGregorianArabic(Date())
    val pastFormatted = ArabicDateFormatter.formatGregorianArabic(Date(1_577_836_800_000L)) // 2020-01-01
    val todayAfterPast = ArabicDateFormatter.formatGregorianArabic(Date())

    assertTrue(todayFormatted.isNotBlank())
    assertTrue(pastFormatted.isNotBlank())
    assertEquals(todayFormatted, todayAfterPast)
    assertFalse(todayAfterPast == pastFormatted)
  }

  @Test
  fun normalizeArabicForSearch_isLocaleInvariantForLatinCharacters() {
    val previousLocale = Locale.getDefault()
    try {
      Locale.setDefault(Locale.forLanguageTag("tr-TR"))
      assertEquals("al-fatihah", normalizeArabicForSearch("Al-Fatihah"))
      assertEquals("islam", normalizeArabicForSearch("ISLAM"))
    } finally {
      Locale.setDefault(previousLocale)
    }
  }
}
