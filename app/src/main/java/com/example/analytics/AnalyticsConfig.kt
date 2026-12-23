package com.example.analytics

/**
 * Single configuration point for anonymous daily active user counting via Supabase REST.
 *
 * Replace [SUPABASE_URL] and [SUPABASE_ANON_KEY] with your project's public values before release.
 * Set [ANALYTICS_ENABLED] to `false` to disable all pings globally.
 */
object AnalyticsConfig {
  const val ANALYTICS_ENABLED = true
  const val SUPABASE_URL = "https://wnohzmqwuchfvbzbeqvb.supabase.co"
  const val SUPABASE_ANON_KEY = "sb_publishable_6KDnleBhBgu1ZJjrXoPgYA_Zxx1n9_m"

  const val PING_ENDPOINT_PATH = "/rest/v1/app_pings"
  const val CONNECT_TIMEOUT_MS = 8_000
  const val READ_TIMEOUT_MS = 8_000
  const val MAX_ATTEMPTS = 3
  const val RETRY_DELAY_MS = 1_500L

  const val PRIVACY_NOTICE_AR =
    "يرسل التطبيق مرة يوميًا رقمًا عشوائيًا مجهولًا ورقم الإصدار فقط، لنعرف عدد المستخدمين. لا يُرسل أي اسم أو موقع أو بيانات شخصية. ويرى الخادم عنوان الـ IP كأي موقع."

  fun pingEndpointUrl(baseUrl: String = SUPABASE_URL): String =
    "${baseUrl.trim().trimEnd('/')}$PING_ENDPOINT_PATH"

  fun isConfigured(
    baseUrl: String = SUPABASE_URL,
    anonKey: String = SUPABASE_ANON_KEY,
  ): Boolean {
    val cleanUrl = baseUrl.trim()
    val cleanKey = anonKey.trim()
    if (!cleanUrl.startsWith("https://", ignoreCase = true)) return false
    if (cleanUrl.contains("YOUR_PROJECT_REF", ignoreCase = true)) return false
    if (cleanKey.isEmpty()) return false
    if (cleanKey.contains("YOUR_SUPABASE_ANON_KEY", ignoreCase = true)) return false
    return true
  }
}
