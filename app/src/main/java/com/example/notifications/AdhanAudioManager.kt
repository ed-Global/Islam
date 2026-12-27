package com.example.notifications

import android.content.Context
import com.example.model.AdhanMuezzin
import com.example.model.AdhanMuezzinCatalog
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Manages real downloadable full Adhan MP3 files cached locally under `filesDir/adhan_audio/`.
 * Uses strictly allowlisted HTTPS URLs from [AdhanMuezzinCatalog] with atomic temp-file writes.
 */
object AdhanAudioManager {

  private const val CACHE_DIR_NAME = "adhan_audio"
  private const val MIN_VALID_AUDIO_BYTES = 32L * 1024L
  private const val MAX_ALLOWED_AUDIO_BYTES = 12L * 1024L * 1024L
  private const val CONNECT_TIMEOUT_MS = 15_000
  private const val READ_TIMEOUT_MS = 30_000
  private const val ALLOWED_URL_PREFIX = "https://raw.githubusercontent.com/Kiwifu/adhan-mp3/main/"
  private val SAFE_ID_REGEX = Regex("^[a-z0-9_]+$")

  fun cacheDir(context: Context): File = File(context.filesDir, CACHE_DIR_NAME)

  fun localFileFor(context: Context, muezzinId: String): File {
    val safeId = AdhanMuezzinCatalog.fromId(muezzinId).id
    return File(cacheDir(context), "$safeId.mp3")
  }

  fun isDownloaded(context: Context, muezzinId: String): Boolean {
    val file = localFileFor(context, muezzinId)
    return file.exists() && file.isFile && file.length() >= MIN_VALID_AUDIO_BYTES
  }

  fun getLocalFileIfReady(context: Context, muezzinId: String): File? {
    val file = localFileFor(context, muezzinId)
    return file.takeIf { it.exists() && it.isFile && it.length() >= MIN_VALID_AUDIO_BYTES }
  }

  fun downloadedIds(context: Context): Set<String> {
    val dir = cacheDir(context)
    if (!dir.exists() || !dir.isDirectory) return emptySet()
    return AdhanMuezzinCatalog.muezzins
      .filter { isDownloaded(context, it.id) }
      .mapTo(mutableSetOf()) { it.id }
  }

  fun deleteMuezzin(context: Context, muezzinId: String): Boolean {
    val file = localFileFor(context, muezzinId)
    val tmp = File(file.parentFile, "${file.name}.tmp")
    if (tmp.exists()) {
      runCatching { tmp.delete() }
    }
    return !file.exists() || runCatching { file.delete() }.getOrDefault(false)
  }

  internal fun isAllowedDownloadUrl(url: String): Boolean =
    url.startsWith(ALLOWED_URL_PREFIX) &&
      url.endsWith(".mp3") &&
      !url.contains("..") &&
      !url.contains('?') &&
      !url.contains('#') &&
      !url.contains('\\')

  fun formatSizeLabelAr(bytes: Long): String {
    val safe = bytes.coerceAtLeast(0L)
    return if (safe >= 1024L * 1024L) {
      val mb = safe.toDouble() / (1024.0 * 1024.0)
      String.format(java.util.Locale.US, "%.1f م.ب", mb)
    } else {
      val kb = (safe / 1024L).coerceAtLeast(1L)
      "$kb ك.ب"
    }
  }

  suspend fun downloadMuezzin(
    context: Context,
    muezzin: AdhanMuezzin,
  ): Result<File> = withContext(Dispatchers.IO) {
    if (!isAllowedDownloadUrl(muezzin.downloadUrl)) {
      return@withContext Result.failure(IllegalArgumentException("رابط الصوت غير مسموح"))
    }
    val dir = cacheDir(context)
    if (!dir.exists() && !dir.mkdirs()) {
      return@withContext Result.failure(IllegalStateException("تعذّر إنشاء مجلد حفظ صوت الأذان"))
    }
    if (!SAFE_ID_REGEX.matches(muezzin.id)) {
      return@withContext Result.failure(IllegalArgumentException("معرّف المؤذن غير صالح"))
    }
    val targetFile = File(dir, "${muezzin.id}.mp3")
    val tempFile = File(dir, "${muezzin.id}.mp3.tmp")
    var connection: HttpURLConnection? = null
    try {
      val url = URL(muezzin.downloadUrl)
      connection = (url.openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        instanceFollowRedirects = true
        connectTimeout = CONNECT_TIMEOUT_MS
        readTimeout = READ_TIMEOUT_MS
        setRequestProperty("Accept", "audio/mpeg, */*")
      }
      val code = connection.responseCode
      if (code != HttpURLConnection.HTTP_OK) {
        return@withContext Result.failure(IllegalStateException("تعذّر تحميل الصوت (رمز $code)"))
      }
      val contentLength = connection.contentLengthLong
      if (contentLength > MAX_ALLOWED_AUDIO_BYTES) {
        return@withContext Result.failure(IllegalStateException("حجم ملف الصوت أكبر من الحد المسموح"))
      }

      var totalRead = 0L
      connection.inputStream.use { input ->
        FileOutputStream(tempFile).use { output ->
          val buffer = ByteArray(16 * 1024)
          while (true) {
            val count = input.read(buffer)
            if (count <= 0) break
            totalRead += count
            if (totalRead > MAX_ALLOWED_AUDIO_BYTES) {
              throw IllegalStateException("تجاوز ملف الصوت الحد المسموح")
            }
            output.write(buffer, 0, count)
          }
          output.fd.sync()
        }
      }

      if (totalRead < MIN_VALID_AUDIO_BYTES) {
        runCatching { tempFile.delete() }
        return@withContext Result.failure(IllegalStateException("الملف المحمّل غير مكتمل"))
      }
      if (targetFile.exists()) {
        runCatching { targetFile.delete() }
      }
      if (!tempFile.renameTo(targetFile)) {
        tempFile.copyTo(targetFile, overwrite = true)
        runCatching { tempFile.delete() }
      }
      Result.success(targetFile)
    } catch (e: Exception) {
      runCatching { tempFile.delete() }
      Result.failure(e)
    } finally {
      connection?.disconnect()
    }
  }
}
