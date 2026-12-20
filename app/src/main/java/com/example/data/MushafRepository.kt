package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.MushafBookmark
import com.example.model.MushafPageTarget
import com.example.model.MushafReadingPosition
import com.example.model.SurahContent
import com.example.model.SurahSummary
import com.example.model.TafsirSources
import com.example.model.TahfeezPersistedState
import com.example.security.BackupIntegrityHelper
import com.example.util.TahfeezPlanner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private val Context.mushafDataStore by preferencesDataStore(name = "mushaf_prefs")

class MushafRepository(private val context: Context) {

  private object Keys {
    val LAST_SURAH_ID = intPreferencesKey("mushaf_last_surah_id")
    val LAST_SURAH_NAME = stringPreferencesKey("mushaf_last_surah_name")
    val LAST_AYAH_ID = intPreferencesKey("mushaf_last_ayah_id")
    val LAST_PAGE_NUMBER = intPreferencesKey("mushaf_last_page_number")
    val LAST_UPDATED_AT = longPreferencesKey("mushaf_last_updated_at")
    val BOOKMARKS_JSON = stringPreferencesKey("mushaf_bookmarks_json")
    val TAHFEEZ_PLAN_JSON = stringPreferencesKey("tahfeez_plan_json")
  }

  private val cacheMutex = Mutex()
  private var cachedCatalog: ParsedQuranCatalog? = null
  private val tafsirCache = LinkedHashMap<String, Map<Int, String>>()

  private suspend fun ensureCatalogLoaded(): ParsedQuranCatalog? = cacheMutex.withLock {
    cachedCatalog?.let { return it }
    return try {
      val rawQuran = context.assets.open("data/quran.json").bufferedReader(Charsets.UTF_8).use {
        it.readText()
      }
      val parsedQuran = MushafDataParser.parseQuranJson(rawQuran)
      val pagesMap = try {
        val rawPages = context.assets.open("data/pages.json").bufferedReader(Charsets.UTF_8).use {
          it.readText()
        }
        MushafDataParser.parsePagesJson(rawPages)
      } catch (_: Exception) {
        emptyMap()
      }
      val enriched = MushafDataParser.attachPages(parsedQuran, pagesMap)
      cachedCatalog = enriched
      enriched
    } catch (_: Exception) {
      null
    }
  }

  suspend fun loadSurahSummaries(): List<SurahSummary> = withContext(Dispatchers.IO) {
    ensureCatalogLoaded()?.summaries ?: emptyList()
  }

  suspend fun findPageTarget(pageNumber: Int): MushafPageTarget? = withContext(Dispatchers.IO) {
    ensureCatalogLoaded()?.firstVerseByPage?.get(pageNumber)
  }

  suspend fun findPageForAyah(surahId: Int, ayahId: Int): Int = withContext(Dispatchers.IO) {
    ensureCatalogLoaded()?.versesBySurahId?.get(surahId)
      ?.firstOrNull { it.id == ayahId }
      ?.page
      ?: 0
  }

  suspend fun findStartPageForSurah(surahId: Int): Int = withContext(Dispatchers.IO) {
    val page = ensureCatalogLoaded()?.versesBySurahId?.get(surahId)
      ?.firstOrNull()
      ?.page
      ?: 0
    if (page in 1..604) page else 1
  }

  suspend fun buildPageToSurahNameMap(): Map<Int, String> = withContext(Dispatchers.IO) {
    val map = ensureCatalogLoaded()?.firstVerseByPage ?: return@withContext emptyMap()
    map.mapValues { (_, target) -> target.surahNameAr }
  }

  suspend fun loadSurahContent(surahId: Int): SurahContent? = withContext(Dispatchers.IO) {
    val catalog = ensureCatalogLoaded() ?: return@withContext null
    val summary = catalog.summaries.firstOrNull { it.id == surahId } ?: return@withContext null
    val verses = catalog.versesBySurahId[surahId] ?: return@withContext null
    // Show separate Basmalah header for all surahs except Al-Fatihah (where verse 1 already is Basmalah in quran-json) and At-Tawbah (9)
    val basmalah = if (surahId != 1 && surahId != 9) catalog.basmalahText.takeIf { it.isNotBlank() } else null
    SurahContent(
      summary = summary,
      verses = verses,
      basmalahText = basmalah,
    )
  }

  suspend fun getSurahAyahText(surahId: Int, ayahId: Int): String? = withContext(Dispatchers.IO) {
    ensureCatalogLoaded()?.versesBySurahId?.get(surahId)
      ?.firstOrNull { it.id == ayahId }
      ?.text
  }

  suspend fun loadSurahTafsir(editionSlug: String, surahId: Int): Map<Int, String> =
    withContext(Dispatchers.IO) {
      val allowedSlug = TafsirSources.entries.firstOrNull { it.slug == editionSlug }?.slug
        ?: return@withContext emptyMap()
      if (surahId !in 1..114) return@withContext emptyMap()

      val cacheKey = "$allowedSlug:$surahId"
      cacheMutex.withLock {
        tafsirCache[cacheKey]?.let { return@withContext it }
      }
      val assetPath = "data/tafsir/$allowedSlug/$surahId.json"
      val raw = try {
        context.assets.open(assetPath).bufferedReader(Charsets.UTF_8).use {
          it.readText()
        }
      } catch (_: Exception) {
        return@withContext emptyMap()
      }
      val parsed = MushafDataParser.parseSurahTafsirJson(raw)
      cacheMutex.withLock {
        if (tafsirCache.size >= 16) {
          val eldestKey = tafsirCache.keys.firstOrNull()
          if (eldestKey != null) tafsirCache.remove(eldestKey)
        }
        tafsirCache[cacheKey] = parsed
      }
      parsed
    }

  val readingPositionFlow: Flow<MushafReadingPosition?> =
    context.mushafDataStore.data.map { prefs ->
      val surahId = prefs[Keys.LAST_SURAH_ID] ?: return@map null
      val surahName = prefs[Keys.LAST_SURAH_NAME] ?: return@map null
      val ayahId = (prefs[Keys.LAST_AYAH_ID] ?: 1).coerceAtLeast(1)
      val savedPage = prefs[Keys.LAST_PAGE_NUMBER] ?: 0
      val resolvedPage = if (savedPage > 0) savedPage else findPageForAyah(surahId, ayahId)
      val updatedAt = prefs[Keys.LAST_UPDATED_AT] ?: 0L
      MushafReadingPosition(
        surahId = surahId,
        surahNameAr = surahName,
        ayahId = ayahId,
        pageNumber = resolvedPage,
        updatedAtMillis = updatedAt,
      )
    }.distinctUntilChanged()

  val bookmarksFlow: Flow<List<MushafBookmark>> =
    context.mushafDataStore.data.map { prefs ->
      parseBookmarks(prefs[Keys.BOOKMARKS_JSON] ?: "[]")
    }.distinctUntilChanged()

  val tahfeezStateFlow: Flow<TahfeezPersistedState> =
    context.mushafDataStore.data.map { prefs ->
      TahfeezPlanner.decodePersistedState(prefs[Keys.TAHFEEZ_PLAN_JSON])
    }.distinctUntilChanged()

  suspend fun saveTahfeezState(state: TahfeezPersistedState) {
    val encoded = TahfeezPlanner.encodePersistedState(state)
    context.mushafDataStore.edit { prefs ->
      prefs[Keys.TAHFEEZ_PLAN_JSON] = encoded
    }
  }

  suspend fun saveReadingPosition(position: MushafReadingPosition) {
    val safeSurahId = position.surahId.coerceIn(1, 114)
    val safeAyahId = position.ayahId.coerceIn(1, 286)
    val safeName = BackupIntegrityHelper.sanitizeSingleLineText(position.surahNameAr, 80)
    val pageToSave = if (position.pageNumber in 1..604) {
      position.pageNumber
    } else {
      findPageForAyah(safeSurahId, safeAyahId)
    }
    context.mushafDataStore.edit { prefs ->
      prefs[Keys.LAST_SURAH_ID] = safeSurahId
      prefs[Keys.LAST_SURAH_NAME] = safeName
      prefs[Keys.LAST_AYAH_ID] = safeAyahId
      prefs[Keys.LAST_PAGE_NUMBER] = pageToSave.coerceIn(0, 604)
      prefs[Keys.LAST_UPDATED_AT] = position.updatedAtMillis.coerceAtLeast(0L)
    }
  }

  suspend fun saveBookmarks(bookmarks: List<MushafBookmark>) {
    val sanitized = bookmarks
      .filter { it.surahId in 1..114 && it.ayahId in 1..286 }
      .take(500)
      .map { bm ->
        bm.copy(
          surahNameAr = BackupIntegrityHelper.sanitizeSingleLineText(bm.surahNameAr, 80),
          versePreview = BackupIntegrityHelper.sanitizeSingleLineText(bm.versePreview, 300),
          savedAtMillis = bm.savedAtMillis.coerceAtLeast(0L),
        )
      }
    context.mushafDataStore.edit { prefs ->
      prefs[Keys.BOOKMARKS_JSON] = encodeBookmarks(sanitized)
    }
  }

  private fun parseBookmarks(raw: String): List<MushafBookmark> {
    return try {
      val array = JSONArray(raw)
      val maxCount = array.length().coerceAtMost(500)
      buildList(maxCount) {
        for (i in 0 until maxCount) {
          val obj = array.optJSONObject(i) ?: continue
          val surahId = obj.optInt("surahId", -1)
          val ayahId = obj.optInt("ayahId", -1)
          if (surahId !in 1..114 || ayahId !in 1..286) continue
          val surahNameAr = BackupIntegrityHelper.sanitizeSingleLineText(
            obj.optString("surahNameAr", ""),
            80,
          )
          if (surahNameAr.isBlank()) continue
          add(
            MushafBookmark(
              surahId = surahId,
              surahNameAr = surahNameAr,
              ayahId = ayahId,
              versePreview = BackupIntegrityHelper.sanitizeSingleLineText(
                obj.optString("versePreview", ""),
                300,
              ),
              savedAtMillis = obj.optLong("savedAtMillis", 0L).coerceAtLeast(0L),
            ),
          )
        }
      }
    } catch (_: Exception) {
      emptyList()
    }
  }

  private fun encodeBookmarks(bookmarks: List<MushafBookmark>): String {
    val array = JSONArray()
    bookmarks.forEach { bm ->
      array.put(
        JSONObject().apply {
          put("surahId", bm.surahId)
          put("surahNameAr", bm.surahNameAr)
          put("ayahId", bm.ayahId)
          put("versePreview", bm.versePreview)
          put("savedAtMillis", bm.savedAtMillis)
        },
      )
    }
    return array.toString()
  }
}
