package com.example.update

import java.net.URI
import org.json.JSONArray
import org.json.JSONObject

data class ReleaseInfo(
  val versionName: String,
  val rawTagName: String,
  val title: String,
  val releaseNotesPlain: String,
  val downloadUrl: String,
  val isApkAsset: Boolean,
  val htmlUrl: String,
)

sealed class UpdateCheckResult {
  data class UpdateAvailable(val release: ReleaseInfo) : UpdateCheckResult()
  data object UpToDate : UpdateCheckResult()
  data object Skipped : UpdateCheckResult()
  data class Error(val messageAr: String) : UpdateCheckResult()
}

/**
 * Pure JVM-testable logic for parsing GitHub Releases JSON (via built-in org.json,
 * requiring zero reflection or R8 keep rules), comparing semantic versions safely,
 * gating 24-hour/offline checks, and validating GitHub HTTPS download URLs.
 */
object UpdateLogic {

  private val VERSION_NUMBER_REGEX = Regex("^([0-9]+(?:\\.[0-9]+)*)(?:[+-].*)?$")
  private val EMBEDDED_VERSION_REGEX = Regex("(?<![0-9.])([0-9]+\\.[0-9]+(?:\\.[0-9]+)*)(?![0-9.])")
  private val MARKDOWN_LINK_REGEX = Regex("\\[([^\\]]+)]\\(([^)]+)\\)")
  private val MARKDOWN_HEADER_REGEX = Regex("(?m)^\\s{0,3}#{1,6}\\s*")
  private val MARKDOWN_EMPHASIS_REGEX = Regex("(\\*\\*|__|\\*|_|`+)")
  private val MULTI_BLANK_LINES_REGEX = Regex("\\n{3,}")

  private data class PickedApkAsset(
    val name: String,
    val url: String,
  )

  fun stripVersionPrefix(rawTag: String): String {
    val trimmed = rawTag.trim()
    return if (trimmed.startsWith('v') || trimmed.startsWith('V')) {
      trimmed.substring(1).trim()
    } else {
      trimmed
    }
  }

  /**
   * Extracts numeric dot-separated version segments (e.g. `v2.16.0` -> `[2, 16, 0]`).
   * Safely ignores optional pre-release/build suffix after `-` or `+`.
   * Returns `null` for malformed, blank, or non-numeric strings.
   */
  fun parseVersionParts(raw: String): List<Int>? {
    val stripped = stripVersionPrefix(raw)
    if (stripped.isEmpty()) return null
    val match = VERSION_NUMBER_REGEX.matchEntire(stripped) ?: return null
    val numericPart = match.groupValues[1]
    val segments = numericPart.split('.')
    if (segments.isEmpty()) return null
    val parsed = ArrayList<Int>(segments.size)
    for (seg in segments) {
      val value = seg.toIntOrNull() ?: return null
      if (value < 0) return null
      parsed.add(value)
    }
    return parsed
  }

  /**
   * Finds a dotted numeric version inside an asset name (e.g. `azkariv2.15.3.apk` -> `2.15.3`)
   * or a release title (e.g. `Azkari v2.15.3` -> `2.15.3`).
   */
  fun extractEmbeddedVersion(raw: String?): String? {
    if (raw.isNullOrBlank()) return null
    val cleaned = raw.trim().replace(Regex("\\.apk$", RegexOption.IGNORE_CASE), "")
    val match = EMBEDDED_VERSION_REGEX.find(cleaned) ?: return null
    val candidate = match.groupValues[1]
    return candidate.takeIf { parseVersionParts(it) != null }
  }

  private fun resolveReleaseVersion(
    rawTag: String,
    apkAssetName: String?,
    releaseTitle: String,
  ): String? {
    if (rawTag.isNotEmpty() && parseVersionParts(rawTag) != null) {
      return stripVersionPrefix(rawTag)
    }
    extractEmbeddedVersion(apkAssetName)?.let { return it }
    extractEmbeddedVersion(releaseTitle)?.let { return it }
    return null
  }

  /**
   * Compares two versions segment-by-segment.
   * Returns positive if [remoteTag] > [currentVersion], 0 if equal, negative if older,
   * or `null` if either string cannot be parsed safely.
   */
  fun compareVersions(remoteTag: String, currentVersion: String): Int? {
    val remote = parseVersionParts(remoteTag) ?: return null
    val current = parseVersionParts(currentVersion) ?: return null
    val maxLen = maxOf(remote.size, current.size)
    for (i in 0 until maxLen) {
      val r = remote.getOrElse(i) { 0 }
      val c = current.getOrElse(i) { 0 }
      if (r != c) return r.compareTo(c)
    }
    return 0
  }

  fun isRemoteVersionNewer(remoteTag: String, currentVersion: String): Boolean =
    compareVersions(remoteTag, currentVersion)?.let { it > 0 } == true

  /**
   * Allows ONLY `https://` URLs whose host is `github.com`, `*.github.com`,
   * `githubusercontent.com`, or `*.githubusercontent.com`, with no embedded credentials.
   */
  fun isAllowedGitHubHttpsUrl(rawUrl: String?): Boolean {
    if (rawUrl.isNullOrBlank()) return false
    val trimmed = rawUrl.trim()
    if (!trimmed.startsWith("https://", ignoreCase = true)) return false
    val uri = try {
      URI(trimmed)
    } catch (_: Exception) {
      return false
    }
    if (!uri.scheme.equals("https", ignoreCase = true)) return false
    if (!uri.userInfo.isNullOrEmpty()) return false
    val host = uri.host?.lowercase()?.trimEnd('.') ?: return false
    if (host.isEmpty()) return false
    return host == "github.com" ||
      host.endsWith(".github.com") ||
      host == "githubusercontent.com" ||
      host.endsWith(".githubusercontent.com")
  }

  /**
   * Converts Markdown release notes into clean plain text capped at [maxChars].
   */
  fun sanitizeReleaseNotesToPlainText(
    rawBody: String?,
    maxChars: Int = UpdateConfig.MAX_RELEASE_NOTES_CHARS,
  ): String {
    if (rawBody.isNullOrBlank()) return ""
    var text = rawBody.replace("\r\n", "\n").replace('\r', '\n')
    text = MARKDOWN_LINK_REGEX.replace(text, "$1")
    text = MARKDOWN_HEADER_REGEX.replace(text, "")
    text = MARKDOWN_EMPHASIS_REGEX.replace(text, "")
    text = text.lines().joinToString("\n") { line ->
      line.trimEnd().replace(Regex("^\\s*[-*+>]\\s+"), "• ")
    }
    text = MULTI_BLANK_LINES_REGEX.replace(text, "\n\n").trim()
    if (text.length <= maxChars) return text
    return text.substring(0, maxChars).trimEnd()
  }

  /**
   * Parses GitHub's `/releases/latest` JSON payload using built-in `org.json`.
   * Ignores `draft` and `prerelease` releases. Prefers `.apk` assets containing `release` in name,
   * falling back to the first `.apk` asset, and then to `html_url`.
   */
  fun parseLatestReleaseJson(
    rawJson: String,
    currentVersion: String,
  ): UpdateCheckResult {
    return try {
      val root = JSONObject(rawJson)
      if (root.optBoolean("draft", false) || root.optBoolean("prerelease", false)) {
        return UpdateCheckResult.Skipped
      }
      val rawTag = root.optString("tag_name", "").trim()
      val rawTitle = root.optString("name", "").trim()
      val pickedApk = pickBestApkAsset(root.optJSONArray("assets"))

      val cleanVersion = resolveReleaseVersion(
        rawTag = rawTag,
        apkAssetName = pickedApk?.name,
        releaseTitle = rawTitle,
      ) ?: return UpdateCheckResult.Error(
        "تعذر قراءة رقم الإصدار من GitHub. سمِّ الوسم (Tag) برقم الإصدار مثل v2.15.3.",
      )

      if (!isRemoteVersionNewer(cleanVersion, currentVersion)) {
        return UpdateCheckResult.UpToDate
      }
      val htmlUrl = root.optString("html_url", "").trim()
      val safeHtmlUrl = htmlUrl.takeIf { isAllowedGitHubHttpsUrl(it) }.orEmpty()

      val downloadUrl = when {
        pickedApk != null -> pickedApk.url
        safeHtmlUrl.isNotEmpty() -> safeHtmlUrl
        else -> return UpdateCheckResult.Error("رابط التحديث غير موثوق أو غير متوفر.")
      }

      val releaseTitle = rawTitle.ifBlank { "الإصدار $cleanVersion" }
      val plainNotes = sanitizeReleaseNotesToPlainText(
        if (root.isNull("body")) null else root.optString("body", ""),
      )

      UpdateCheckResult.UpdateAvailable(
        ReleaseInfo(
          versionName = cleanVersion,
          rawTagName = rawTag.ifBlank { cleanVersion },
          title = releaseTitle,
          releaseNotesPlain = plainNotes,
          downloadUrl = downloadUrl,
          isApkAsset = pickedApk != null,
          htmlUrl = safeHtmlUrl,
        ),
      )
    } catch (_: Exception) {
      UpdateCheckResult.Error("تعذر قراءة بيانات التحديث.")
    }
  }

  private fun pickBestApkAsset(assets: JSONArray?): PickedApkAsset? {
    if (assets == null || assets.length() == 0) return null
    var firstApk: PickedApkAsset? = null
    for (i in 0 until assets.length()) {
      val item = assets.optJSONObject(i) ?: continue
      val assetName = item.optString("name", "").trim()
      val url = item.optString("browser_download_url", "").trim()
      if (!assetName.endsWith(".apk", ignoreCase = true)) continue
      if (!isAllowedGitHubHttpsUrl(url)) continue
      val candidate = PickedApkAsset(name = assetName, url = url)
      if (assetName.contains("release", ignoreCase = true)) {
        return candidate
      }
      if (firstApk == null) {
        firstApk = candidate
      }
    }
    return firstApk
  }

  fun shouldRunAutomaticCheck(
    featureEnabled: Boolean,
    autoCheckEnabled: Boolean,
    isOfflineMode: Boolean,
    isNetworkAvailable: Boolean,
    lastCheckedAtMs: Long,
    nowMs: Long,
    intervalMs: Long = UpdateConfig.CHECK_INTERVAL_MS,
  ): Boolean {
    // Runs even when offline mode is enabled as long as there is an active network connection.
    if (!featureEnabled || !autoCheckEnabled || !isNetworkAvailable) {
      return false
    }
    if (lastCheckedAtMs <= 0L) return true
    return (nowMs - lastCheckedAtMs) >= intervalMs
  }

  fun shouldShowUpdateBanner(
    release: ReleaseInfo?,
    currentVersion: String,
    skippedVersion: String?,
    snoozedUntilMs: Long,
    nowMs: Long,
  ): Boolean {
    if (release == null) return false
    if (!isRemoteVersionNewer(release.versionName, currentVersion)) return false
    if (!isAllowedGitHubHttpsUrl(release.downloadUrl)) return false
    if (!skippedVersion.isNullOrBlank()) {
      val cmp = compareVersions(release.versionName, skippedVersion)
      if (cmp == 0 || (cmp == null && release.versionName.equals(skippedVersion.trim(), ignoreCase = true))) {
        return false
      }
    }
    if (snoozedUntilMs > nowMs) return false
    return true
  }

  fun encodeCachedRelease(release: ReleaseInfo): String = JSONObject().apply {
    put("versionName", release.versionName)
    put("rawTagName", release.rawTagName)
    put("title", release.title)
    put("releaseNotesPlain", release.releaseNotesPlain)
    put("downloadUrl", release.downloadUrl)
    put("isApkAsset", release.isApkAsset)
    put("htmlUrl", release.htmlUrl)
  }.toString()

  fun decodeCachedRelease(raw: String?): ReleaseInfo? {
    if (raw.isNullOrBlank()) return null
    return try {
      val obj = JSONObject(raw)
      val versionName = obj.optString("versionName", "").trim()
      val downloadUrl = obj.optString("downloadUrl", "").trim()
      if (versionName.isEmpty() || parseVersionParts(versionName) == null) return null
      if (!isAllowedGitHubHttpsUrl(downloadUrl)) return null
      val htmlUrl = obj.optString("htmlUrl", "").trim().takeIf { isAllowedGitHubHttpsUrl(it) }.orEmpty()
      ReleaseInfo(
        versionName = versionName,
        rawTagName = obj.optString("rawTagName", versionName),
        title = obj.optString("title", "الإصدار $versionName"),
        releaseNotesPlain = obj.optString("releaseNotesPlain", ""),
        downloadUrl = downloadUrl,
        isApkAsset = obj.optBoolean("isApkAsset", false),
        htmlUrl = htmlUrl,
      )
    } catch (_: Exception) {
      null
    }
  }

  /**
   * Maps any install seed deterministically to a minute offset in `0..600`, representing
   * a fixed daily local check time between 10:00 and 20:00 inclusive.
   */
  fun pickDailyCheckOffsetMinutes(seed: Long): Int {
    val span = UpdateConfig.DAILY_WINDOW_RANGE_MINUTES + 1
    val nonNegative = if (seed == Long.MIN_VALUE) 0L else kotlin.math.abs(seed)
    return (nonNegative % span.toLong()).toInt()
  }

  /**
   * Computes the next trigger timestamp at the install's fixed local time (10:00..20:00).
   * When [forceNextDay] is true (after a check ran), schedules ~24 hours later at the same time.
   */
  fun computeNextDailyCheckTriggerMillis(
    nowMillis: Long,
    offsetMinutes: Int,
    timeZone: java.util.TimeZone = java.util.TimeZone.getDefault(),
    forceNextDay: Boolean = false,
  ): Long {
    val safeOffset = offsetMinutes.coerceIn(0, UpdateConfig.DAILY_WINDOW_RANGE_MINUTES)
    val targetHour = UpdateConfig.DAILY_WINDOW_START_HOUR + (safeOffset / 60)
    val targetMinute = safeOffset % 60
    val cal = java.util.Calendar.getInstance(timeZone).apply {
      timeInMillis = nowMillis
      set(java.util.Calendar.HOUR_OF_DAY, targetHour)
      set(java.util.Calendar.MINUTE, targetMinute)
      set(java.util.Calendar.SECOND, 0)
      set(java.util.Calendar.MILLISECOND, 0)
    }
    if (forceNextDay) {
      cal.add(java.util.Calendar.DAY_OF_YEAR, 1)
    }
    val minFutureMillis = nowMillis + 60_000L
    while (cal.timeInMillis <= minFutureMillis) {
      cal.add(java.util.Calendar.DAY_OF_YEAR, 1)
    }
    return cal.timeInMillis
  }

  /**
   * Strict gate for the daily background alarm and app-open daily check:
   * blocks when feature is disabled, auto-check is off, offline mode is ON, or no network exists.
   * Existing [shouldRunAutomaticCheck] is intentionally kept unchanged for legacy unit tests.
   */
  fun shouldRunDailyBackgroundCheck(
    featureEnabled: Boolean,
    autoCheckEnabled: Boolean,
    isOfflineMode: Boolean,
    isNetworkAvailable: Boolean,
    lastSuccessCheckAtMs: Long,
    nowMs: Long,
    intervalMs: Long = UpdateConfig.CHECK_INTERVAL_MS,
  ): Boolean {
    if (!featureEnabled || !autoCheckEnabled || isOfflineMode || !isNetworkAvailable) {
      return false
    }
    if (lastSuccessCheckAtMs <= 0L) return true
    return (nowMs - lastSuccessCheckAtMs) >= intervalMs
  }

  fun isVersionSkipped(versionName: String, skippedVersion: String?): Boolean {
    if (skippedVersion.isNullOrBlank()) return false
    val cmp = compareVersions(versionName, skippedVersion)
    return cmp == 0 || (cmp == null && versionName.equals(skippedVersion.trim(), ignoreCase = true))
  }

  fun shouldSendUpdateNotification(
    release: ReleaseInfo?,
    currentVersion: String,
    notifyEnabled: Boolean,
    hasNotificationPermission: Boolean,
    skippedVersion: String?,
    lastNotifiedVersion: String?,
  ): Boolean {
    if (release == null || !notifyEnabled || !hasNotificationPermission) return false
    if (!isRemoteVersionNewer(release.versionName, currentVersion)) return false
    if (!isAllowedGitHubHttpsUrl(release.downloadUrl)) return false
    if (isVersionSkipped(release.versionName, skippedVersion)) return false
    if (!lastNotifiedVersion.isNullOrBlank()) {
      val cmp = compareVersions(release.versionName, lastNotifiedVersion)
      if (cmp == 0 || (cmp == null && release.versionName.equals(lastNotifiedVersion.trim(), ignoreCase = true))) {
        return false
      }
    }
    return true
  }

  fun shouldCancelUpdateNotification(
    currentVersion: String,
    lastNotifiedVersion: String?,
    cachedRelease: ReleaseInfo?,
  ): Boolean {
    if (!lastNotifiedVersion.isNullOrBlank()) {
      val cmp = compareVersions(currentVersion, lastNotifiedVersion)
      if (cmp != null && cmp >= 0) return true
    }
    if (cachedRelease != null) {
      val cmp = compareVersions(currentVersion, cachedRelease.versionName)
      if (cmp != null && cmp >= 0) return true
    }
    return false
  }

  fun shouldShowUpdateDialog(
    release: ReleaseInfo?,
    currentVersion: String,
    skippedVersion: String?,
    lastLaterAtMs: Long,
    snoozedUntilMs: Long,
    nowMs: Long,
    shownThisSession: Boolean,
    isEligibleScreenState: Boolean,
    intervalMs: Long = UpdateConfig.CHECK_INTERVAL_MS,
  ): Boolean {
    if (release == null || shownThisSession || !isEligibleScreenState) return false
    if (!isRemoteVersionNewer(release.versionName, currentVersion)) return false
    if (!isAllowedGitHubHttpsUrl(release.downloadUrl)) return false
    if (isVersionSkipped(release.versionName, skippedVersion)) return false
    if (lastLaterAtMs > 0L && (nowMs - lastLaterAtMs) < intervalMs) return false
    if (snoozedUntilMs > nowMs) return false
    return true
  }

  fun buildSimulatedRelease(): ReleaseInfo = ReleaseInfo(
    versionName = UpdateConfig.SIMULATED_UPDATE_VERSION,
    rawTagName = "v${UpdateConfig.SIMULATED_UPDATE_VERSION}",
    title = UpdateConfig.SIMULATED_UPDATE_TITLE,
    releaseNotesPlain = sanitizeReleaseNotesToPlainText(UpdateConfig.SIMULATED_UPDATE_NOTES_AR),
    downloadUrl = UpdateConfig.SIMULATED_UPDATE_URL,
    isApkAsset = false,
    htmlUrl = UpdateConfig.SIMULATED_UPDATE_URL,
  )
}
