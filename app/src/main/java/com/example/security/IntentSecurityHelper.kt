package com.example.security

import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

object IntentSecurityHelper {

  const val ACTION_OPEN_NOTIFICATION = "com.aistudio.azkari.action.OPEN_NOTIFICATION"
  const val EXTRA_INTENT_AUTH_TAG = "extra_intent_auth_tag"

  private const val HMAC_ALGORITHM = "HmacSHA256"
  private const val SECRET_BYTES = 32

  val ALLOWED_NOTIFICATION_TABS: Set<String> = setOf(
    "HOME",
    "MUSHAF",
    "ADHKAR",
    "PRAYER_TIMES",
    "TASBEEH",
    "TAHFEEZ",
    "SETTINGS",
  )

  @Volatile
  private var cachedInstallSecret: String? = null

  fun generateSecretToken(): String {
    val bytes = ByteArray(SECRET_BYTES)
    SecureRandom().nextBytes(bytes)
    return BackupIntegrityHelper.encodeBase64Url(bytes)
  }

  fun cacheInstallSecret(secret: String) {
    if (secret.isNotBlank()) {
      cachedInstallSecret = secret
    }
  }

  fun getCachedInstallSecret(): String? = cachedInstallSecret

  fun signNavigationPayload(
    secretToken: String,
    targetTab: String,
    targetCategoryId: String?,
    targetCycleKey: String?,
  ): String? {
    val secretBytes = BackupIntegrityHelper.decodeBase64Url(secretToken) ?: return null
    val payload = buildCanonicalPayload(targetTab, targetCategoryId, targetCycleKey)
    val mac = Mac.getInstance(HMAC_ALGORITHM)
    mac.init(SecretKeySpec(secretBytes, HMAC_ALGORITHM))
    val tag = mac.doFinal(payload.toByteArray(StandardCharsets.UTF_8))
    return BackupIntegrityHelper.encodeBase64Url(tag)
  }

  fun verifyNavigationPayload(
    secretToken: String?,
    suppliedTag: String?,
    targetTab: String?,
    targetCategoryId: String?,
    targetCycleKey: String?,
  ): Boolean {
    if (secretToken.isNullOrBlank() || suppliedTag.isNullOrBlank() || targetTab.isNullOrBlank()) {
      return false
    }
    if (targetTab !in ALLOWED_NOTIFICATION_TABS) {
      return false
    }
    val expectedTag = signNavigationPayload(
      secretToken = secretToken,
      targetTab = targetTab,
      targetCategoryId = targetCategoryId,
      targetCycleKey = targetCycleKey,
    ) ?: return false

    val expectedBytes = BackupIntegrityHelper.decodeBase64Url(expectedTag) ?: return false
    val suppliedBytes = BackupIntegrityHelper.decodeBase64Url(suppliedTag) ?: return false
    return MessageDigest.isEqual(expectedBytes, suppliedBytes)
  }

  private fun buildCanonicalPayload(
    targetTab: String,
    targetCategoryId: String?,
    targetCycleKey: String?,
  ): String {
    val safeTab = targetTab.trim()
    val safeCat = targetCategoryId?.trim().orEmpty()
    val safeCycle = targetCycleKey?.trim().orEmpty()
    return "v1|$safeTab|$safeCat|$safeCycle"
  }

  fun signUpdateDialogPayload(
    secretToken: String,
    targetTab: String,
    versionName: String,
  ): String? {
    val secretBytes = BackupIntegrityHelper.decodeBase64Url(secretToken) ?: return null
    val payload = "v1|update_dialog|${targetTab.trim()}|${versionName.trim()}"
    val mac = Mac.getInstance(HMAC_ALGORITHM)
    mac.init(SecretKeySpec(secretBytes, HMAC_ALGORITHM))
    val tag = mac.doFinal(payload.toByteArray(StandardCharsets.UTF_8))
    return BackupIntegrityHelper.encodeBase64Url(tag)
  }

  fun verifyUpdateDialogPayload(
    secretToken: String?,
    suppliedTag: String?,
    targetTab: String?,
    versionName: String?,
  ): Boolean {
    if (secretToken.isNullOrBlank() || suppliedTag.isNullOrBlank() || targetTab.isNullOrBlank() || versionName.isNullOrBlank()) {
      return false
    }
    if (targetTab !in ALLOWED_NOTIFICATION_TABS) {
      return false
    }
    val expectedTag = signUpdateDialogPayload(
      secretToken = secretToken,
      targetTab = targetTab,
      versionName = versionName,
    ) ?: return false
    val expectedBytes = BackupIntegrityHelper.decodeBase64Url(expectedTag) ?: return false
    val suppliedBytes = BackupIntegrityHelper.decodeBase64Url(suppliedTag) ?: return false
    return MessageDigest.isEqual(expectedBytes, suppliedBytes)
  }
}
