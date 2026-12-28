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
  const val CHANNEL_ID_UPDATES = "app_updates"
  const val CHANNEL_NAME_UPDATES_AR = "تحديثات التطبيق"
  const val CHANNEL_DESC_UPDATES_AR = "إشعار هادئ عند توفر إصدار جديد من أذكاري"
  const val UPDATE_NOTIFICATION_ID = 9950
  const val UPDATE_NOTIFICATION_REQUEST_CODE = 8906
  const val UPDATE_CHECK_REQUEST_CODE = 8905
  const val TYPE_UPDATE_CHECK = "UPDATE_CHECK"
  const val EXTRA_OPEN_UPDATE_DIALOG = "extra_open_update_dialog"
  const val EXTRA_UPDATE_VERSION = "extra_update_version"
  const val DAILY_WINDOW_START_HOUR = 10
  const val DAILY_WINDOW_END_HOUR = 20
  const val DAILY_WINDOW_RANGE_MINUTES = (DAILY_WINDOW_END_HOUR - DAILY_WINDOW_START_HOUR) * 60
  const val DAILY_ALARM_TOTAL_TIMEOUT_MS = 8_000L
  const val DAILY_ALARM_CONNECT_TIMEOUT_MS = 3_500
  const val DAILY_ALARM_READ_TIMEOUT_MS = 4_000
  const val SIMULATED_UPDATE_VERSION = "99.0.0"
  const val SIMULATED_UPDATE_TITLE = "تحديث تجريبي 99.0.0"
  const val SIMULATED_UPDATE_NOTES_AR =
    "هذه محاكاة محلية لاختبار الإشعار والنافذة المنبثقة دون أي اتصال بالإنترنت.\n• يمكنك تجربة زر «لاحقًا» أو «تخطي هذا الإصدار» ثم مسح المحاكاة."
  const val SIMULATED_UPDATE_URL = "https://github.com/ed-Global/Islam/releases"
  const val PRIVACY_NOTICE_AR =
    "عند فتح التطبيق قد يتصل بـ GitHub مرة يوميًا للتحقق من وجود تحديث، ويرى GitHub عنوان الـ IP مثل أي موقع"

  fun latestReleaseApiUrl(
    owner: String = REPO_OWNER,
    repo: String = REPO_NAME,
  ): String = "https://api.github.com/repos/$owner/$repo/releases/latest"

  fun userAgent(appVersion: String): String = "Azkari/$appVersion (Android)"
}
