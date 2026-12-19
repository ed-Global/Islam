package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.audio.QuranAudioLogic
import com.example.model.AmbientBackgroundItem
import com.example.model.SyncedAyahDisplayMode
import com.example.model.AmbientBackgroundKind
import com.example.model.AmbientBackgroundSerializer
import com.example.model.BuiltInAmbientBackgrounds
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

private val Context.ambientBackgroundDataStore: DataStore<Preferences> by preferencesDataStore(
  name = "ambient_background_prefs",
)

data class PersistedAmbientBackgroundPrefs(
  val activeId: String = BuiltInAmbientBackgrounds.DEFAULT_ID,
  val customBackgrounds: List<AmbientBackgroundItem> = emptyList(),
  val syncedDisplayMode: SyncedAyahDisplayMode = SyncedAyahDisplayMode.SINGLE_AYAH,
  val syncedFontSizeSp: Float = QuranAudioLogic.SYNCED_DEFAULT_FONT_SIZE_SP,
  val syncedShowTafsir: Boolean = false,
  val syncedShowPageNumber: Boolean = false,
  val syncedKeepScreenOn: Boolean = true,
  val syncedWordHighlight: Boolean = false,
)

class AmbientBackgroundRepository(
  private val context: Context,
) {
  private val activeBackgroundIdKey = stringPreferencesKey("active_background_id")
  private val customBackgroundsJsonKey = stringPreferencesKey("custom_backgrounds_json")
  // Brand-new keys for synced ayah full-screen mode (all existing keys untouched)
  private val syncedDisplayModeKey = stringPreferencesKey("synced_ayah_display_mode")
  private val syncedFontSizeSpKey = floatPreferencesKey("synced_ayah_font_size_sp")
  private val syncedShowTafsirKey = booleanPreferencesKey("synced_ayah_show_tafsir")
  private val syncedShowPageNumberKey = booleanPreferencesKey("synced_ayah_show_page_number")
  private val syncedKeepScreenOnKey = booleanPreferencesKey("synced_ayah_keep_screen_on")
  private val syncedWordHighlightKey = booleanPreferencesKey("synced_ayah_word_highlight")
  private val storageDir: File
    get() = File(context.filesDir, STORAGE_FOLDER_NAME).apply {
      if (!exists()) mkdirs()
    }

  val prefsFlow: Flow<PersistedAmbientBackgroundPrefs> =
    context.ambientBackgroundDataStore.data.map { prefs ->
      val customItems = AmbientBackgroundSerializer
        .decodeCustomBackgroundsJson(prefs[customBackgroundsJsonKey])
        .filter { item ->
          val fileName = item.fileName
          fileName != null && resolveSafeFile(fileName)?.exists() == true
        }
      val storedActiveId = prefs[activeBackgroundIdKey] ?: BuiltInAmbientBackgrounds.DEFAULT_ID
      val resolvedActiveId = if (
        BuiltInAmbientBackgrounds.findById(storedActiveId) != null ||
        customItems.any { it.id == storedActiveId }
      ) {
        storedActiveId
      } else {
        BuiltInAmbientBackgrounds.DEFAULT_ID
      }
      PersistedAmbientBackgroundPrefs(
        activeId = resolvedActiveId,
        customBackgrounds = customItems,
        syncedDisplayMode = SyncedAyahDisplayMode.fromId(prefs[syncedDisplayModeKey]),
        syncedFontSizeSp = (prefs[syncedFontSizeSpKey] ?: QuranAudioLogic.SYNCED_DEFAULT_FONT_SIZE_SP)
          .coerceIn(QuranAudioLogic.SYNCED_MIN_FONT_SIZE_SP, QuranAudioLogic.SYNCED_MAX_FONT_SIZE_SP),
        syncedShowTafsir = prefs[syncedShowTafsirKey] ?: false,
        syncedShowPageNumber = prefs[syncedShowPageNumberKey] ?: false,
        syncedKeepScreenOn = prefs[syncedKeepScreenOnKey] ?: true,
        syncedWordHighlight = prefs[syncedWordHighlightKey] ?: false,
      )
    }

  suspend fun selectBackground(id: String) = withContext(Dispatchers.IO) {
    context.ambientBackgroundDataStore.edit { prefs ->
      val customItems = AmbientBackgroundSerializer.decodeCustomBackgroundsJson(prefs[customBackgroundsJsonKey])
      val valid = BuiltInAmbientBackgrounds.findById(id) != null || customItems.any { it.id == id }
      prefs[activeBackgroundIdKey] = if (valid) id else BuiltInAmbientBackgrounds.DEFAULT_ID
    }
  }

  suspend fun setSyncedDisplayMode(mode: SyncedAyahDisplayMode) = withContext(Dispatchers.IO) {
    context.ambientBackgroundDataStore.edit { prefs ->
      prefs[syncedDisplayModeKey] = mode.id
    }
  }

  suspend fun setSyncedFontSizeSp(sizeSp: Float) = withContext(Dispatchers.IO) {
    context.ambientBackgroundDataStore.edit { prefs ->
      prefs[syncedFontSizeSpKey] = sizeSp.coerceIn(
        QuranAudioLogic.SYNCED_MIN_FONT_SIZE_SP,
        QuranAudioLogic.SYNCED_MAX_FONT_SIZE_SP,
      )
    }
  }

  suspend fun setSyncedShowTafsir(show: Boolean) = withContext(Dispatchers.IO) {
    context.ambientBackgroundDataStore.edit { prefs ->
      prefs[syncedShowTafsirKey] = show
    }
  }

  suspend fun setSyncedShowPageNumber(show: Boolean) = withContext(Dispatchers.IO) {
    context.ambientBackgroundDataStore.edit { prefs ->
      prefs[syncedShowPageNumberKey] = show
    }
  }

  suspend fun setSyncedKeepScreenOn(keepOn: Boolean) = withContext(Dispatchers.IO) {
    context.ambientBackgroundDataStore.edit { prefs ->
      prefs[syncedKeepScreenOnKey] = keepOn
    }
  }

  suspend fun setSyncedWordHighlight(enabled: Boolean) = withContext(Dispatchers.IO) {
    context.ambientBackgroundDataStore.edit { prefs ->
      prefs[syncedWordHighlightKey] = enabled
    }
  }

  suspend fun addCustomImageFromUri(uri: Uri): Result<AmbientBackgroundItem> = withContext(Dispatchers.IO) {
    runCatching {
      val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
      context.contentResolver.openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, bounds)
      } ?: error("تعذّر قراءة الصورة المختارة")

      if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
        error("الملف المختار ليس صورة صالحة")
      }

      val sampleSize = calculateInSampleSize(
        width = bounds.outWidth,
        height = bounds.outHeight,
        maxDimension = MAX_STORED_DIMENSION_PX,
      )
      val decodeOptions = BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inPreferredConfig = Bitmap.Config.ARGB_8888
      }
      val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, decodeOptions)
      } ?: error("تعذّر معالجة الصورة المختارة")

      val finalBitmap = scaleDownIfNeeded(decoded, MAX_STORED_DIMENSION_PX)
      val fileId = UUID.randomUUID().toString().replace("-", "").take(12)
      val fileName = "custom_$fileId.jpg"
      val targetFile = resolveSafeFile(fileName) ?: error("مسار حفظ غير صالح")
      val tempFile = File(storageDir, "$fileName.tmp")

      try {
        FileOutputStream(tempFile).use { out ->
          val saved = finalBitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)
          if (!saved) error("تعذّر حفظ الصورة محلياً")
          out.flush()
        }
        if (targetFile.exists()) targetFile.delete()
        if (!tempFile.renameTo(targetFile)) {
          tempFile.copyTo(targetFile, overwrite = true)
          tempFile.delete()
        }
      } finally {
        if (finalBitmap !== decoded && !decoded.isRecycled) {
          decoded.recycle()
        }
        if (!finalBitmap.isRecycled) {
          finalBitmap.recycle()
        }
        if (tempFile.exists()) tempFile.delete()
      }

      val newItem = AmbientBackgroundItem(
        id = "custom_$fileId",
        titleAr = "صورة مخصصة",
        kind = AmbientBackgroundKind.CUSTOM_IMAGE,
        fileName = fileName,
        isCustom = true,
        addedAtMillis = System.currentTimeMillis(),
      )

      context.ambientBackgroundDataStore.edit { prefs ->
        val existing = AmbientBackgroundSerializer
          .decodeCustomBackgroundsJson(prefs[customBackgroundsJsonKey])
        val next = listOf(newItem) + existing
        val numbered = next.mapIndexed { idx, item ->
          if (item.id == newItem.id) item.copy(titleAr = "صورتي ${next.size}") else item
        }
        prefs[customBackgroundsJsonKey] = AmbientBackgroundSerializer.encodeCustomBackgroundsJson(numbered)
        prefs[activeBackgroundIdKey] = newItem.id
      }

      newItem
    }
  }

  suspend fun deleteCustomImage(id: String) = withContext(Dispatchers.IO) {
    var fileNameToDelete: String? = null
    context.ambientBackgroundDataStore.edit { prefs ->
      val existing = AmbientBackgroundSerializer.decodeCustomBackgroundsJson(prefs[customBackgroundsJsonKey])
      val target = existing.firstOrNull { it.id == id }
      fileNameToDelete = target?.fileName
      val remaining = existing.filterNot { it.id == id }
      prefs[customBackgroundsJsonKey] = AmbientBackgroundSerializer.encodeCustomBackgroundsJson(remaining)
      if (prefs[activeBackgroundIdKey] == id) {
        prefs[activeBackgroundIdKey] = BuiltInAmbientBackgrounds.DEFAULT_ID
      }
    }
    fileNameToDelete?.let { fileName ->
      resolveSafeFile(fileName)?.takeIf { it.exists() }?.delete()
    }
  }

  suspend fun loadCustomBitmap(fileName: String): Bitmap? = withContext(Dispatchers.IO) {
    val file = resolveSafeFile(fileName) ?: return@withContext null
    if (!file.exists() || !file.isFile) return@withContext null
    try {
      val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
      BitmapFactory.decodeFile(file.absolutePath, bounds)
      if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null
      val options = BitmapFactory.Options().apply {
        inSampleSize = calculateInSampleSize(
          width = bounds.outWidth,
          height = bounds.outHeight,
          maxDimension = MAX_DISPLAY_DIMENSION_PX,
        )
        inPreferredConfig = Bitmap.Config.ARGB_8888
      }
      BitmapFactory.decodeFile(file.absolutePath, options)
    } catch (_: Exception) {
      null
    }
  }

  private fun resolveSafeFile(fileName: String): File? {
    if (!AmbientBackgroundSerializer.isSafeCustomFileName(fileName)) return null
    val dir = storageDir
    val candidate = File(dir, fileName)
    return try {
      val dirPath = dir.canonicalPath + File.separator
      if (candidate.canonicalPath.startsWith(dirPath)) candidate else null
    } catch (_: Exception) {
      null
    }
  }

  private fun calculateInSampleSize(width: Int, height: Int, maxDimension: Int): Int {
    var inSampleSize = 1
    val largest = maxOf(width, height)
    while (largest / inSampleSize > maxDimension * 2) {
      inSampleSize *= 2
    }
    return inSampleSize.coerceAtLeast(1)
  }

  private fun scaleDownIfNeeded(source: Bitmap, maxDimension: Int): Bitmap {
    val largest = maxOf(source.width, source.height)
    if (largest <= maxDimension) return source
    val scale = maxDimension.toFloat() / largest.toFloat()
    val matrix = Matrix().apply { postScale(scale, scale) }
    return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
  }

  companion object {
    private const val STORAGE_FOLDER_NAME = "ambient_backgrounds"
    private const val MAX_STORED_DIMENSION_PX = 1920
    private const val MAX_DISPLAY_DIMENSION_PX = 1600
  }
}
