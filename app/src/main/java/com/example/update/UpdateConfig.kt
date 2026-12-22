package com.example.update

/**
 * Single configuration point for in-app GitHub Releases update checks.
 *
 * Set [UPDATE_CHECK_ENABLED] to `false` manually before publishing to Google Play.
 */
object UpdateConfig {
  const val UPDATE_CHECK_ENABLED = true
  const val REPO_OWNER = "ed-Global"
  const val REPO_NAME = "Islam"
  const val CHECK_INTERVAL_MS = 24L * 60L * 60L * 1000L
  const val CONNECT_TIMEOUT_MS = 8_000
  const val READ_TIMEOUT_MS = 8_000
  const val MAX_RELEASE_NOTES_CHARS = 400
  const val PRIVACY_NOTICE_AR =
    "عند فتح التطبيق قد يتصل بـ GitHub مرة يوميًا للتحقق من وجود تحديث، ويرى GitHub عنوان الـ IP مثل أي موقع"

  fun latestReleaseApiUrl(
    owner: String = REPO_OWNER,
    repo: String = REPO_NAME,
  ): String = "https://api.github.com/repos/$owner/$repo/releases/latest"

  fun userAgent(appVersion: String): String = "Azkari/$appVersion (Android)"
}
