package com.example.security

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Debug
import com.example.BuildConfig
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Locale

data class IntegrityAuditReport(
  val isTrusted: Boolean,
  val failedChecks: List<String>,
) {
  val warningMessageAr: String?
    get() = if (isTrusted) {
      null
    } else {
      "تنبيه أمني: تم رصد تعديل غير مصرح به في ملفات التطبيق أو بيئة التشغيل. " +
        "للحفاظ على سلامة النصوص القرآنية والأذكار، يُنصح بإعادة تثبيت التطبيق من مصدر موثوق."
    }
}

object AppIntegrityGuard {

  private const val TAFSIR_ASSET_DIR = "data/tafsir/ar-tafsir-muyassar"

  @Volatile
  private var cachedReport: IntegrityAuditReport? = null

  fun verifyAppIntegrity(context: Context): IntegrityAuditReport {
    cachedReport?.let { existing ->
      // Still re-check runtime debugger flag if previously trusted
      if (!existing.isTrusted || isDebuggerActive()) {
        val current = runFullVerification(context)
        cachedReport = current
        return current
      }
      return existing
    }
    return runFullVerification(context).also { cachedReport = it }
  }

  private fun runFullVerification(context: Context): IntegrityAuditReport {
    val failures = mutableListOf<String>()

    // 1. Package identity check against compiled Application ID
    if (context.packageName != BuildConfig.APPLICATION_ID) {
      failures.add("package_mismatch")
    }

    // 2. Release-mode anti-debug & anti-repackaging check
    if (!BuildConfig.DEBUG) {
      val appFlags = context.applicationInfo.flags
      if ((appFlags and ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
        failures.add("debuggable_release_build")
      }
      if (isDebuggerActive()) {
        failures.add("debugger_attached")
      }
    }

    // 3. Package signing info presence check
    if (!hasValidSigningCertificates(context)) {
      failures.add("missing_signing_certificates")
    }

    // 4. Core religious texts & asset manifest SHA-256 verification
    for ((assetPath, expectedSha) in AssetIntegrityManifest.coreAssetSha256) {
      val actualSha = try {
        context.assets.open(assetPath).use { sha256Hex(it) }
      } catch (_: Exception) {
        null
      }
      if (actualSha == null || !constantTimeEqualsHex(expectedSha, actualSha)) {
        failures.add("asset_integrity:$assetPath")
      }
    }

    // 5. Complete Tafsir directory manifest check (all 114 surahs)
    val actualTafsirManifest = computeTafsirManifestHash(context)
    if (
      actualTafsirManifest == null ||
      !constantTimeEqualsHex(AssetIntegrityManifest.TAFSIR_MUYASSAR_MANIFEST_SHA256, actualTafsirManifest)
    ) {
      failures.add("tafsir_manifest_integrity")
    }

    return IntegrityAuditReport(
      isTrusted = failures.isEmpty(),
      failedChecks = failures,
    )
  }

  private fun isDebuggerActive(): Boolean {
    return !BuildConfig.DEBUG && (Debug.isDebuggerConnected() || Debug.waitingForDebugger())
  }

  private fun hasValidSigningCertificates(context: Context): Boolean {
    return try {
      val pm = context.packageManager
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val info = pm.getPackageInfo(
          context.packageName,
          PackageManager.GET_SIGNING_CERTIFICATES,
        )
        val signingInfo = info.signingInfo ?: return false
        val signers = if (signingInfo.hasMultipleSigners()) {
          signingInfo.apkContentsSigners
        } else {
          signingInfo.signingCertificateHistory
        }
        signers != null && signers.any { it.toByteArray().isNotEmpty() }
      } else {
        @Suppress("DEPRECATION")
        val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
        @Suppress("DEPRECATION")
        val signatures = info.signatures
        signatures != null && signatures.any { it.toByteArray().isNotEmpty() }
      }
    } catch (_: Exception) {
      false
    }
  }

  private fun computeTafsirManifestHash(context: Context): String? {
    return try {
      val names = context.assets.list(TAFSIR_ASSET_DIR)
        ?.filter { it.endsWith(".json") }
        ?.sorted()
        ?: return null
      if (names.size != AssetIntegrityManifest.TAFSIR_MUYASSAR_FILE_COUNT) return null
      val manifestDigest = MessageDigest.getInstance("SHA-256")
      for (name in names) {
        val fileHash = context.assets.open("$TAFSIR_ASSET_DIR/$name").use { sha256Hex(it) }
        manifestDigest.update("$name:$fileHash\n".toByteArray(StandardCharsets.UTF_8))
      }
      manifestDigest.digest().joinToString("") { "%02x".format(it) }
    } catch (_: Exception) {
      null
    }
  }

  internal fun sha256Hex(input: InputStream): String {
    val digest = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(16 * 1024)
    var read = input.read(buffer)
    while (read > 0) {
      digest.update(buffer, 0, read)
      read = input.read(buffer)
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
  }

  internal fun constantTimeEqualsHex(expectedHex: String, actualHex: String): Boolean {
    return MessageDigest.isEqual(
      expectedHex.lowercase(Locale.ROOT).toByteArray(StandardCharsets.US_ASCII),
      actualHex.lowercase(Locale.ROOT).toByteArray(StandardCharsets.US_ASCII),
    )
  }
}
