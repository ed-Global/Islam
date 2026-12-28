package com.example.data

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.BuildConfig
import com.example.model.AdhkarCategory
import com.example.model.AfterPrayerCycleProgress
import com.example.model.AllPrayerCities
import com.example.model.AppSettings
import com.example.model.AppThemeId
import com.example.model.DailyAdhkarProgress
import com.example.model.DefaultObligatoryPrayerIds
import com.example.model.DefaultTasbeehPresets
import com.example.model.DhikrFontChoice
import com.example.model.DhikrInfo
import com.example.model.DhikrItem
import com.example.model.DhikrSegment
import com.example.model.HapticStrength
import com.example.util.QuranTextResolver
import com.example.model.IqamaIntervals
import com.example.model.NotificationSettings
import com.example.model.NotificationSoundOption
import com.example.model.OnboardingFlags
import com.example.model.PrayerCalculationMethod
import com.example.model.PrayerCountry
import com.example.model.PrayerId
import com.example.model.PrayerMadhab
import com.example.model.PrayerSettings
import com.example.model.TasbeehState
import com.example.model.ThemeMode
import com.example.model.findPrayerCity
import com.example.security.BackupIntegrityHelper
import com.example.security.IntentSecurityHelper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private val Context.azkarDataStore by preferencesDataStore(name = "azkari_prefs")
private val Context.installStateDataStore by preferencesDataStore(name = "azkari_install_state")

class AdhkarRepository(private val context: Context) {

  private object Keys {
    val THEME_ID = stringPreferencesKey("theme_id")
    val THEME_ID_V2 = stringPreferencesKey("theme_id_v2")
    val THEME_MODE = stringPreferencesKey("theme_mode")
    val FONT_SIZE = floatPreferencesKey("font_size")
    val FONT_CHOICE = stringPreferencesKey("font_choice")
    val HAPTIC_ENABLED = booleanPreferencesKey("haptic_enabled")
    val HAPTIC_STRENGTH = stringPreferencesKey("haptic_strength")
    val SOUND_ENABLED = booleanPreferencesKey("sound_enabled")
    val AUTO_ADVANCE = booleanPreferencesKey("auto_advance")
    val SHOW_NOTE = booleanPreferencesKey("show_note")
    val SHOW_HIJRI = booleanPreferencesKey("show_hijri")

    val PROGRESS_DATE = stringPreferencesKey("progress_date")
    val PROGRESS_JSON = stringPreferencesKey("progress_json")
    val AFTER_PRAYER_CYCLES_JSON = stringPreferencesKey("after_prayer_cycles_json")

    val TASBEEH_PRESET = stringPreferencesKey("tasbeeh_preset")
    val TASBEEH_CUSTOM_TEXT = stringPreferencesKey("tasbeeh_custom_text")
    val TASBEEH_TARGET = intPreferencesKey("tasbeeh_target")
    val TASBEEH_SESSION = intPreferencesKey("tasbeeh_session")
    val TASBEEH_TODAY = intPreferencesKey("tasbeeh_today")
    val TASBEEH_LIFETIME = longPreferencesKey("tasbeeh_lifetime")
    val TASBEEH_DATE = stringPreferencesKey("tasbeeh_date")

    val PRAYER_COUNTRY = stringPreferencesKey("prayer_country")
    val PRAYER_METHOD = stringPreferencesKey("prayer_method")
    val PRAYER_METHOD_OVERRIDDEN = booleanPreferencesKey("prayer_method_overridden")
    val PRAYER_MADHAB = stringPreferencesKey("prayer_madhab")
    val PRAYER_CITY_ID = stringPreferencesKey("prayer_city_id")
    val PRAYER_USE_GPS = booleanPreferencesKey("prayer_use_gps")
    val PRAYER_HAS_GPS = booleanPreferencesKey("prayer_has_gps")
    val PRAYER_GPS_LAT = doublePreferencesKey("prayer_gps_lat")
    val PRAYER_GPS_LON = doublePreferencesKey("prayer_gps_lon")
    val PRAYER_GPS_UPDATED_AT = longPreferencesKey("prayer_gps_updated_at")
    val PRAYER_PROMPTED_LOCATION = booleanPreferencesKey("prayer_prompted_location")
    val IQAMA_FAJR = intPreferencesKey("iqama_fajr")
    val IQAMA_DHUHR = intPreferencesKey("iqama_dhuhr")
    val IQAMA_ASR = intPreferencesKey("iqama_asr")
    val IQAMA_MAGHRIB = intPreferencesKey("iqama_maghrib")
    val IQAMA_ISHA = intPreferencesKey("iqama_isha")

    val NOTIF_PRE_PRAYER = booleanPreferencesKey("notif_pre_prayer")
    val NOTIF_ADHAN = booleanPreferencesKey("notif_adhan")
    val NOTIF_IQAMA = booleanPreferencesKey("notif_iqama")
    val NOTIF_ADHAN_PRAYERS = stringPreferencesKey("notif_adhan_prayers")
    val NOTIF_IQAMA_PRAYERS = stringPreferencesKey("notif_iqama_prayers")
    val NOTIF_AFTER_PRAYER = booleanPreferencesKey("notif_after_prayer")
    val NOTIF_MORNING = booleanPreferencesKey("notif_morning")
    val NOTIF_EVENING = booleanPreferencesKey("notif_evening")
    val NOTIF_SLEEP = booleanPreferencesKey("notif_sleep")
    val NOTIF_FRIDAY = booleanPreferencesKey("notif_friday")
    val NOTIF_FASTING = booleanPreferencesKey("notif_fasting")
    val NOTIF_PROMPTED_PERMS = booleanPreferencesKey("notif_prompted_perms")
    val NOTIF_EXACT_ALARM = booleanPreferencesKey("notif_exact_alarm")
    val NOTIF_EXACT_ALARM_USER_DISABLED = booleanPreferencesKey("notif_exact_alarm_user_disabled")
    val NOTIF_ADHAN_SOUND = stringPreferencesKey("notif_adhan_sound")
    val NOTIF_ADHAN_PLAYBACK_MODE = stringPreferencesKey("notif_adhan_playback_mode")
    val NOTIF_ADHAN_MUEZZIN_ID = stringPreferencesKey("notif_adhan_muezzin_id")

    val LAST_SEEN_VERSION_NAME = stringPreferencesKey("last_seen_version_name")
    val HAS_SEEN_DHIKR_INFO_HINT = booleanPreferencesKey("has_seen_dhikr_info_hint")
    val ADHKAR_CUSTOM_ORDER_JSON_V1 = stringPreferencesKey("adhkar_custom_order_json_v1")
  }

  private object InstallKeys {
    val HAS_SHOWN_WELCOME_ONBOARDING = booleanPreferencesKey("has_shown_welcome_onboarding")
    val WELCOME_INSTALL_TIME = longPreferencesKey("welcome_install_time")
    val ASKED_OS_NOTIF_PERM = booleanPreferencesKey("asked_os_notif_perm")
    val ASKED_OS_LOCATION_PERM = booleanPreferencesKey("asked_os_location_perm")
    val LAST_RESCHEDULED_AT = longPreferencesKey("last_rescheduled_at")
    val LAST_RESCHEDULED_INSTALL_TIME = longPreferencesKey("last_rescheduled_install_time")
    val INTERNAL_INTENT_TOKEN = stringPreferencesKey("internal_intent_token")
    val HAS_SHOWN_ADHAN_FEATURE_PROMPT_V216 = booleanPreferencesKey("has_shown_adhan_feature_prompt_v216")
  }

  suspend fun ensureInternalIntentSecret(): String {
    IntentSecurityHelper.getCachedInstallSecret()?.let { return it }
    var resolved = ""
    context.installStateDataStore.edit { prefs ->
      val existing = prefs[InstallKeys.INTERNAL_INTENT_TOKEN]
      if (!existing.isNullOrBlank() && BackupIntegrityHelper.decodeBase64Url(existing) != null) {
        resolved = existing
      } else {
        resolved = IntentSecurityHelper.generateSecretToken()
        prefs[InstallKeys.INTERNAL_INTENT_TOKEN] = resolved
      }
    }
    IntentSecurityHelper.cacheInstallSecret(resolved)
    return resolved
  }

  fun getPackageFirstInstallTimeMillis(): Long {
    return try {
      val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        context.packageManager.getPackageInfo(
          context.packageName,
          PackageManager.PackageInfoFlags.of(0),
        )
      } else {
        @Suppress("DEPRECATION")
        context.packageManager.getPackageInfo(context.packageName, 0)
      }
      info.firstInstallTime
    } catch (_: Exception) {
      0L
    }
  }

  fun currentDateKey(): String {
    return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
  }

  suspend fun loadCategoriesAsync(): List<AdhkarCategory> = withContext(Dispatchers.IO) {
    loadCategories()
  }

  fun loadCategories(): List<AdhkarCategory> {
    return try {
      val quranMap = try {
        val quranJson = context.assets.open("data/quran.json").bufferedReader(Charsets.UTF_8).use {
          it.readText()
        }
        QuranTextResolver.parseQuranJson(quranJson)
      } catch (_: Exception) {
        emptyMap()
      }
      val jsonText = context.assets.open("adhkar.json").bufferedReader(Charsets.UTF_8).use {
        it.readText()
      }
      val array = JSONArray(jsonText)
      buildList {
        for (i in 0 until array.length()) {
          val catObj = array.getJSONObject(i)
          val itemsArr = catObj.getJSONArray("items")
          val items = buildList {
            for (j in 0 until itemsArr.length()) {
              val itemObj = itemsArr.getJSONObject(j)
              val note = if (itemObj.has("note") && !itemObj.isNull("note")) {
                itemObj.getString("note").takeIf { it.isNotBlank() }
              } else {
                null
              }
              val segmentsArr = itemObj.optJSONArray("segments")
              val segments = if (segmentsArr != null && segmentsArr.length() > 0) {
                buildList {
                  for (s in 0 until segmentsArr.length()) {
                    val segObj = segmentsArr.optJSONObject(s) ?: continue
                    val segType = segObj.optString("type", "text")
                    val fallbackText = segObj.optString("text", "")
                    if (segType == "quran") {
                      val surahId = segObj.optInt("surahId", -1)
                      val fromAyah = segObj.optInt("fromAyah", -1)
                      val toAyah = segObj.optInt("toAyah", fromAyah)
                      val fullRange = segObj.optBoolean("fullRange", false)
                      val resolved = if (surahId in 1..114 && fromAyah > 0 && toAyah >= fromAyah) {
                        QuranTextResolver.resolveSegmentText(
                          quranMap = quranMap,
                          surahId = surahId,
                          fromAyah = fromAyah,
                          toAyah = toAyah,
                          fullRange = fullRange,
                          fallbackText = fallbackText,
                        )
                      } else {
                        fallbackText
                      }
                      add(
                        DhikrSegment.QuranVerse(
                          surahId = surahId,
                          fromAyah = fromAyah,
                          toAyah = toAyah,
                          fullRange = fullRange,
                          text = resolved,
                        )
                      )
                    } else if (fallbackText.isNotEmpty()) {
                      add(DhikrSegment.PlainText(fallbackText))
                    }
                  }
                }
              } else {
                emptyList()
              }
              val displayText = if (segments.isNotEmpty()) {
                segments.joinToString("") { it.text }
              } else {
                itemObj.getString("text")
              }
              add(
                DhikrItem(
                  id = itemObj.getString("id"),
                  text = displayText,
                  count = itemObj.getInt("count").coerceAtLeast(1),
                  note = note,
                  segments = segments,
                )
              )
            }
          }
          add(
            AdhkarCategory(
              id = catObj.getString("id"),
              title = catObj.getString("title"),
              subtitle = catObj.optString("subtitle", ""),
              items = items,
            )
          )
        }
      }
    } catch (_: Exception) {
      emptyList()
    }
  }

  val customAdhkarOrderFlow: Flow<Map<String, List<String>>> =
    context.azkarDataStore.data
      .map { prefs -> prefs[Keys.ADHKAR_CUSTOM_ORDER_JSON_V1] ?: "{}" }
      .distinctUntilChanged()
      .map { raw -> parseCustomAdhkarOrderMap(raw) }
      .distinctUntilChanged()

  suspend fun saveCustomOrderForCategory(categoryId: String, orderedItemIds: List<String>) {
    if (categoryId.isBlank() || orderedItemIds.isEmpty()) return
    context.azkarDataStore.edit { prefs ->
      val current = parseCustomAdhkarOrderMap(prefs[Keys.ADHKAR_CUSTOM_ORDER_JSON_V1] ?: "{}").toMutableMap()
      current[categoryId] = orderedItemIds.distinct()
      prefs[Keys.ADHKAR_CUSTOM_ORDER_JSON_V1] = encodeCustomAdhkarOrderMap(current)
    }
  }

  suspend fun resetCustomOrderForCategory(categoryId: String) {
    if (categoryId.isBlank()) return
    context.azkarDataStore.edit { prefs ->
      val current = parseCustomAdhkarOrderMap(prefs[Keys.ADHKAR_CUSTOM_ORDER_JSON_V1] ?: "{}").toMutableMap()
      current.remove(categoryId)
      prefs[Keys.ADHKAR_CUSTOM_ORDER_JSON_V1] = encodeCustomAdhkarOrderMap(current)
    }
  }

  private fun parseCustomAdhkarOrderMap(raw: String): Map<String, List<String>> {
    return try {
      val obj = JSONObject(raw)
      buildMap {
        val keys = obj.keys()
        while (keys.hasNext()) {
          val catId = keys.next()
          val arr = obj.optJSONArray(catId) ?: continue
          val ids = buildList {
            for (i in 0 until arr.length()) {
              val id = arr.optString(i, "")
              if (id.isNotBlank()) add(id)
            }
          }
          if (ids.isNotEmpty()) put(catId, ids.distinct())
        }
      }
    } catch (_: Exception) {
      emptyMap()
    }
  }

  private fun encodeCustomAdhkarOrderMap(map: Map<String, List<String>>): String {
    val obj = JSONObject()
    map.forEach { (catId, ids) ->
      val arr = JSONArray()
      ids.forEach { arr.put(it) }
      obj.put(catId, arr)
    }
    return obj.toString()
  }

  suspend fun loadDhikrInfoMapAsync(): Map<String, DhikrInfo> = withContext(Dispatchers.IO) {
    loadDhikrInfoMap()
  }

  fun loadDhikrInfoMap(): Map<String, DhikrInfo> {
    return try {
      val jsonText = context.assets.open("data/adhkar-info.json")
        .bufferedReader(Charsets.UTF_8)
        .use { it.readText() }
      DhikrInfoParser.parse(jsonText)
    } catch (_: Exception) {
      emptyMap()
    }
  }

  val settingsFlow: Flow<AppSettings> =
    context.azkarDataStore.data.map { prefs ->
      AppSettings(
        themeId = when {
          prefs[Keys.THEME_ID_V2] == AppThemeId.ELEGANT_DARK.id -> AppThemeId.ELEGANT_DARK
          else -> AppThemeId.fromId(prefs[Keys.THEME_ID] ?: AppThemeId.ISLAMIC_GREEN.id)
        },
        themeMode = ThemeMode.fromId(prefs[Keys.THEME_MODE] ?: ThemeMode.DARK.id),
        dhikrFontSizeSp = (prefs[Keys.FONT_SIZE] ?: 26f).coerceIn(20f, 48f),
        dhikrFontChoice = DhikrFontChoice.fromId(prefs[Keys.FONT_CHOICE] ?: DhikrFontChoice.AMIRI.id),
        hapticEnabled = prefs[Keys.HAPTIC_ENABLED] ?: true,
        hapticStrength = HapticStrength.fromId(prefs[Keys.HAPTIC_STRENGTH] ?: HapticStrength.MEDIUM.id),
        soundEnabled = prefs[Keys.SOUND_ENABLED] ?: false,
        autoAdvance = prefs[Keys.AUTO_ADVANCE] ?: true,
        showNote = prefs[Keys.SHOW_NOTE] ?: true,
        showHijriDate = prefs[Keys.SHOW_HIJRI] ?: true,
      )
    }.distinctUntilChanged()

  val progressFlow: Flow<DailyAdhkarProgress> =
    context.azkarDataStore.data
      .map { prefs ->
        val storedDate = prefs[Keys.PROGRESS_DATE] ?: ""
        val raw = prefs[Keys.PROGRESS_JSON] ?: "{}"
        storedDate to raw
      }
      .distinctUntilChanged()
      .map { (storedDate, raw) ->
        val today = currentDateKey()
        if (storedDate != today) {
          DailyAdhkarProgress(date = today, remainingByItem = emptyMap())
        } else {
          DailyAdhkarProgress(
            date = today,
            remainingByItem = parseProgressMap(raw).filterKeys { !it.startsWith("p_") },
          )
        }
      }
      .distinctUntilChanged()

  val afterPrayerProgressFlow: Flow<AfterPrayerCycleProgress> =
    context.azkarDataStore.data
      .map { prefs -> prefs[Keys.AFTER_PRAYER_CYCLES_JSON] ?: "{}" }
      .distinctUntilChanged()
      .map { raw -> AfterPrayerCycleProgress(cyclesByKey = parseAfterPrayerCyclesMap(raw)) }
      .distinctUntilChanged()

  val tasbeehFlow: Flow<TasbeehState> =
    context.azkarDataStore.data.map { prefs ->
      val today = currentDateKey()
      val storedDate = prefs[Keys.TASBEEH_DATE] ?: ""
      val todayTotal = if (storedDate == today) (prefs[Keys.TASBEEH_TODAY] ?: 0) else 0
      TasbeehState(
        selectedPresetId = prefs[Keys.TASBEEH_PRESET] ?: "subhanallah",
        customText = prefs[Keys.TASBEEH_CUSTOM_TEXT] ?: "سبحان الله وبحمده",
        target = prefs[Keys.TASBEEH_TARGET] ?: 33,
        sessionCount = prefs[Keys.TASBEEH_SESSION] ?: 0,
        todayTotal = todayTotal,
        lifetimeTotal = prefs[Keys.TASBEEH_LIFETIME] ?: 0L,
        lastDate = today,
      )
    }.distinctUntilChanged()

  val prayerSettingsFlow: Flow<PrayerSettings> =
    context.azkarDataStore.data.map { prefs ->
      val cityId = prefs[Keys.PRAYER_CITY_ID] ?: "cairo"
      val country = prefs[Keys.PRAYER_COUNTRY]?.let { PrayerCountry.fromId(it) }
        ?: findPrayerCity(cityId).country
      PrayerSettings(
        selectedCountry = country,
        calculationMethod = PrayerCalculationMethod.fromId(
          prefs[Keys.PRAYER_METHOD] ?: country.defaultMethod.id,
        ),
        isMethodManuallyOverridden = prefs[Keys.PRAYER_METHOD_OVERRIDDEN] ?: false,
        madhab = PrayerMadhab.fromId(prefs[Keys.PRAYER_MADHAB] ?: PrayerMadhab.SHAFI.id),
        selectedCityId = cityId,
        useGpsLocation = prefs[Keys.PRAYER_USE_GPS] ?: true,
        hasGpsCoordinates = prefs[Keys.PRAYER_HAS_GPS] ?: false,
        gpsLatitude = (prefs[Keys.PRAYER_GPS_LAT] ?: 30.0444).coerceIn(-89.9, 89.9),
        gpsLongitude = (prefs[Keys.PRAYER_GPS_LON] ?: 31.2357).coerceIn(-180.0, 180.0),
        gpsUpdatedAtMillis = prefs[Keys.PRAYER_GPS_UPDATED_AT] ?: 0L,
        hasPromptedLocationPermission = prefs[Keys.PRAYER_PROMPTED_LOCATION] ?: false,
        iqamaIntervals = IqamaIntervals(
          fajrMinutes = (prefs[Keys.IQAMA_FAJR] ?: IqamaIntervals.DEFAULT_FAJR_MINUTES)
            .coerceIn(IqamaIntervals.MIN_MINUTES, IqamaIntervals.MAX_MINUTES),
          dhuhrMinutes = (prefs[Keys.IQAMA_DHUHR] ?: IqamaIntervals.DEFAULT_DHUHR_MINUTES)
            .coerceIn(IqamaIntervals.MIN_MINUTES, IqamaIntervals.MAX_MINUTES),
          asrMinutes = (prefs[Keys.IQAMA_ASR] ?: IqamaIntervals.DEFAULT_ASR_MINUTES)
            .coerceIn(IqamaIntervals.MIN_MINUTES, IqamaIntervals.MAX_MINUTES),
          maghribMinutes = (prefs[Keys.IQAMA_MAGHRIB] ?: IqamaIntervals.DEFAULT_MAGHRIB_MINUTES)
            .coerceIn(IqamaIntervals.MIN_MINUTES, IqamaIntervals.MAX_MINUTES),
          ishaMinutes = (prefs[Keys.IQAMA_ISHA] ?: IqamaIntervals.DEFAULT_ISHA_MINUTES)
            .coerceIn(IqamaIntervals.MIN_MINUTES, IqamaIntervals.MAX_MINUTES),
        ),
      )
    }.distinctUntilChanged()

  val notificationSettingsFlow: Flow<NotificationSettings> =
    context.azkarDataStore.data.map { prefs ->
      val adhanPrayers = prefs[Keys.NOTIF_ADHAN_PRAYERS]?.let { parsePrayerIdSet(it) }
        ?: DefaultObligatoryPrayerIds
      val iqamaPrayers = prefs[Keys.NOTIF_IQAMA_PRAYERS]?.let { parsePrayerIdSet(it) }
        ?: emptySet()
      val adhanEnabled = prefs[Keys.NOTIF_ADHAN] ?: true
      val iqamaEnabled = prefs[Keys.NOTIF_IQAMA] ?: iqamaPrayers.isNotEmpty()
      NotificationSettings(
        prePrayerEnabled = prefs[Keys.NOTIF_PRE_PRAYER] ?: true,
        adhanEnabled = adhanEnabled,
        afterPrayerEnabled = prefs[Keys.NOTIF_AFTER_PRAYER] ?: true,
        morningAdhkarEnabled = prefs[Keys.NOTIF_MORNING] ?: true,
        eveningAdhkarEnabled = prefs[Keys.NOTIF_EVENING] ?: true,
        sleepAdhkarEnabled = prefs[Keys.NOTIF_SLEEP] ?: true,
        fridayKahfEnabled = prefs[Keys.NOTIF_FRIDAY] ?: true,
        fastingEnabled = prefs[Keys.NOTIF_FASTING] ?: true,
        hasPromptedNotificationPermissions = prefs[Keys.NOTIF_PROMPTED_PERMS] ?: false,
        iqamaEnabled = iqamaEnabled,
        adhanPrayers = adhanPrayers,
        iqamaPrayers = iqamaPrayers,
        exactAlarmEnabled = prefs[Keys.NOTIF_EXACT_ALARM] ?: false,
        exactAlarmUserDisabled = prefs[Keys.NOTIF_EXACT_ALARM_USER_DISABLED] ?: false,
        adhanSound = NotificationSoundOption.fromId(prefs[Keys.NOTIF_ADHAN_SOUND]),
        adhanPlaybackMode = com.example.model.AdhanPlaybackMode.fromId(prefs[Keys.NOTIF_ADHAN_PLAYBACK_MODE]),
        selectedMuezzinId = com.example.model.AdhanMuezzinCatalog.fromId(prefs[Keys.NOTIF_ADHAN_MUEZZIN_ID]).id,
      )
    }.distinctUntilChanged()

  val lastSeenVersionNameFlow: Flow<String?> =
    context.azkarDataStore.data.map { prefs ->
      prefs[Keys.LAST_SEEN_VERSION_NAME]
    }.distinctUntilChanged()

  val hasSeenDhikrInfoHintFlow: Flow<Boolean> =
    context.azkarDataStore.data.map { prefs ->
      prefs[Keys.HAS_SEEN_DHIKR_INFO_HINT] ?: false
    }.distinctUntilChanged()

  val onboardingFlagsFlow: Flow<OnboardingFlags> =
    context.installStateDataStore.data.map { prefs ->
      OnboardingFlags(
        hasShownWelcome = prefs[InstallKeys.HAS_SHOWN_WELCOME_ONBOARDING] ?: false,
        welcomeInstallTimeMillis = prefs[InstallKeys.WELCOME_INSTALL_TIME] ?: 0L,
        askedOsNotifPerm = prefs[InstallKeys.ASKED_OS_NOTIF_PERM] ?: false,
        askedOsLocationPerm = prefs[InstallKeys.ASKED_OS_LOCATION_PERM] ?: false,
        hasShownAdhanFeaturePromptV216 = prefs[InstallKeys.HAS_SHOWN_ADHAN_FEATURE_PROMPT_V216] ?: false,
      )
    }.distinctUntilChanged()

  suspend fun saveSettings(updated: AppSettings) {
    context.azkarDataStore.edit { prefs ->
      if (updated.themeId == AppThemeId.ELEGANT_DARK) {
        prefs[Keys.THEME_ID_V2] = AppThemeId.ELEGANT_DARK.id
      } else {
        prefs.remove(Keys.THEME_ID_V2)
        prefs[Keys.THEME_ID] = updated.themeId.id
      }
      prefs[Keys.THEME_MODE] = updated.themeMode.id
      prefs[Keys.FONT_SIZE] = updated.dhikrFontSizeSp.coerceIn(20f, 48f)
      prefs[Keys.FONT_CHOICE] = updated.dhikrFontChoice.id
      prefs[Keys.HAPTIC_ENABLED] = updated.hapticEnabled
      prefs[Keys.HAPTIC_STRENGTH] = updated.hapticStrength.id
      prefs[Keys.SOUND_ENABLED] = updated.soundEnabled
      prefs[Keys.AUTO_ADVANCE] = updated.autoAdvance
      prefs[Keys.SHOW_NOTE] = updated.showNote
      prefs[Keys.SHOW_HIJRI] = updated.showHijriDate
    }
  }

  suspend fun saveProgress(progress: DailyAdhkarProgress) {
    val today = currentDateKey()
    val mapToSave = if (progress.date == today) {
      progress.remainingByItem.filterKeys { !it.startsWith("p_") }
    } else {
      emptyMap()
    }
    context.azkarDataStore.edit { prefs ->
      prefs[Keys.PROGRESS_DATE] = today
      prefs[Keys.PROGRESS_JSON] = encodeProgressMap(mapToSave)
    }
  }

  suspend fun saveAfterPrayerProgress(progress: AfterPrayerCycleProgress) {
    val pruned = pruneAfterPrayerCycles(progress.cyclesByKey)
    context.azkarDataStore.edit { prefs ->
      prefs[Keys.AFTER_PRAYER_CYCLES_JSON] = encodeAfterPrayerCyclesMap(pruned)
    }
  }

  suspend fun resetTodayProgress(
    activeCycleKey: String? = null,
    activeCycleDateKey: String? = null,
  ) {
    val today = currentDateKey()
    context.azkarDataStore.edit { prefs ->
      prefs[Keys.PROGRESS_DATE] = today
      prefs[Keys.PROGRESS_JSON] = "{}"
      val existingCycles = parseAfterPrayerCyclesMap(prefs[Keys.AFTER_PRAYER_CYCLES_JSON] ?: "{}")
      val filteredCycles = existingCycles.filterKeys { cycleKey ->
        com.example.util.AfterPrayerCycleHelper.shouldKeepCycleOnDailyReset(
          cycleKey = cycleKey,
          activeCycleKey = activeCycleKey,
          todayDateKey = today,
          activeCycleDateKey = activeCycleDateKey,
        )
      }
      prefs[Keys.AFTER_PRAYER_CYCLES_JSON] = encodeAfterPrayerCyclesMap(filteredCycles)
    }
  }

  suspend fun saveTasbeehState(updated: TasbeehState) {
    val today = currentDateKey()
    context.azkarDataStore.edit { prefs ->
      prefs[Keys.TASBEEH_PRESET] = updated.selectedPresetId
      prefs[Keys.TASBEEH_CUSTOM_TEXT] = updated.customText
      prefs[Keys.TASBEEH_TARGET] = updated.target
      prefs[Keys.TASBEEH_SESSION] = updated.sessionCount.coerceAtLeast(0)
      prefs[Keys.TASBEEH_TODAY] = if (updated.lastDate == today) updated.todayTotal.coerceAtLeast(0) else 0
      prefs[Keys.TASBEEH_LIFETIME] = updated.lifetimeTotal.coerceAtLeast(0L)
      prefs[Keys.TASBEEH_DATE] = today
    }
  }

  suspend fun resetLifetimeTasbeeh() {
    val today = currentDateKey()
    context.azkarDataStore.edit { prefs ->
      prefs[Keys.TASBEEH_SESSION] = 0
      prefs[Keys.TASBEEH_TODAY] = 0
      prefs[Keys.TASBEEH_LIFETIME] = 0L
      prefs[Keys.TASBEEH_DATE] = today
    }
  }

  suspend fun savePrayerSettings(updated: PrayerSettings) {
    context.azkarDataStore.edit { prefs ->
      prefs[Keys.PRAYER_COUNTRY] = updated.selectedCountry.id
      prefs[Keys.PRAYER_METHOD] = updated.calculationMethod.id
      prefs[Keys.PRAYER_METHOD_OVERRIDDEN] = updated.isMethodManuallyOverridden
      prefs[Keys.PRAYER_MADHAB] = updated.madhab.id
      prefs[Keys.PRAYER_CITY_ID] = updated.selectedCityId
      prefs[Keys.PRAYER_USE_GPS] = updated.useGpsLocation
      prefs[Keys.PRAYER_HAS_GPS] = updated.hasGpsCoordinates
      prefs[Keys.PRAYER_GPS_LAT] = updated.gpsLatitude.coerceIn(-89.9, 89.9)
      prefs[Keys.PRAYER_GPS_LON] = updated.gpsLongitude.coerceIn(-180.0, 180.0)
      prefs[Keys.PRAYER_GPS_UPDATED_AT] = updated.gpsUpdatedAtMillis.coerceAtLeast(0L)
      prefs[Keys.PRAYER_PROMPTED_LOCATION] = updated.hasPromptedLocationPermission
      prefs[Keys.IQAMA_FAJR] = updated.iqamaIntervals.fajrMinutes
        .coerceIn(IqamaIntervals.MIN_MINUTES, IqamaIntervals.MAX_MINUTES)
      prefs[Keys.IQAMA_DHUHR] = updated.iqamaIntervals.dhuhrMinutes
        .coerceIn(IqamaIntervals.MIN_MINUTES, IqamaIntervals.MAX_MINUTES)
      prefs[Keys.IQAMA_ASR] = updated.iqamaIntervals.asrMinutes
        .coerceIn(IqamaIntervals.MIN_MINUTES, IqamaIntervals.MAX_MINUTES)
      prefs[Keys.IQAMA_MAGHRIB] = updated.iqamaIntervals.maghribMinutes
        .coerceIn(IqamaIntervals.MIN_MINUTES, IqamaIntervals.MAX_MINUTES)
      prefs[Keys.IQAMA_ISHA] = updated.iqamaIntervals.ishaMinutes
        .coerceIn(IqamaIntervals.MIN_MINUTES, IqamaIntervals.MAX_MINUTES)
    }
  }

  suspend fun saveNotificationSettings(updated: NotificationSettings) {
    context.azkarDataStore.edit { prefs ->
      prefs[Keys.NOTIF_PRE_PRAYER] = updated.prePrayerEnabled
      prefs[Keys.NOTIF_ADHAN] = updated.adhanEnabled
      prefs[Keys.NOTIF_IQAMA] = updated.iqamaEnabled
      prefs[Keys.NOTIF_ADHAN_PRAYERS] = encodePrayerIdSet(updated.adhanPrayers)
      prefs[Keys.NOTIF_IQAMA_PRAYERS] = encodePrayerIdSet(updated.iqamaPrayers)
      prefs[Keys.NOTIF_AFTER_PRAYER] = updated.afterPrayerEnabled
      prefs[Keys.NOTIF_MORNING] = updated.morningAdhkarEnabled
      prefs[Keys.NOTIF_EVENING] = updated.eveningAdhkarEnabled
      prefs[Keys.NOTIF_SLEEP] = updated.sleepAdhkarEnabled
      prefs[Keys.NOTIF_FRIDAY] = updated.fridayKahfEnabled
      prefs[Keys.NOTIF_FASTING] = updated.fastingEnabled
      prefs[Keys.NOTIF_PROMPTED_PERMS] = updated.hasPromptedNotificationPermissions
      prefs[Keys.NOTIF_EXACT_ALARM] = updated.exactAlarmEnabled
      prefs[Keys.NOTIF_EXACT_ALARM_USER_DISABLED] = updated.exactAlarmUserDisabled
      prefs[Keys.NOTIF_ADHAN_SOUND] = updated.adhanSound.id
      prefs[Keys.NOTIF_ADHAN_PLAYBACK_MODE] = updated.adhanPlaybackMode.id
      prefs[Keys.NOTIF_ADHAN_MUEZZIN_ID] = com.example.model.AdhanMuezzinCatalog.fromId(updated.selectedMuezzinId).id
    }
  }

  suspend fun saveLastSeenVersionName(versionName: String) {
    context.azkarDataStore.edit { prefs ->
      prefs[Keys.LAST_SEEN_VERSION_NAME] = versionName
    }
  }

  suspend fun markDhikrInfoHintSeen() {
    context.azkarDataStore.edit { prefs ->
      prefs[Keys.HAS_SEEN_DHIKR_INFO_HINT] = true
    }
  }

  suspend fun markWelcomeOnboardingShown(installTimeMillis: Long) {
    context.installStateDataStore.edit { prefs ->
      prefs[InstallKeys.HAS_SHOWN_WELCOME_ONBOARDING] = true
      prefs[InstallKeys.WELCOME_INSTALL_TIME] = installTimeMillis
    }
    context.azkarDataStore.edit { prefs ->
      prefs[Keys.PRAYER_PROMPTED_LOCATION] = true
      prefs[Keys.NOTIF_PROMPTED_PERMS] = true
    }
  }

  suspend fun markAskedOsNotifPerm() {
    context.installStateDataStore.edit { prefs ->
      prefs[InstallKeys.ASKED_OS_NOTIF_PERM] = true
    }
  }

  suspend fun markAskedOsLocationPerm() {
    context.installStateDataStore.edit { prefs ->
      prefs[InstallKeys.ASKED_OS_LOCATION_PERM] = true
    }
  }

  suspend fun markAdhanFeaturePromptV216Shown() {
    context.installStateDataStore.edit { prefs ->
      prefs[InstallKeys.HAS_SHOWN_ADHAN_FEATURE_PROMPT_V216] = true
    }
  }

  suspend fun markScheduledState(timestampMillis: Long, installTimeMillis: Long) {
    context.installStateDataStore.edit { prefs ->
      prefs[InstallKeys.LAST_RESCHEDULED_AT] = timestampMillis
      prefs[InstallKeys.LAST_RESCHEDULED_INSTALL_TIME] = installTimeMillis
    }
  }

  suspend fun exportBackupJson(): String {
    val settings = settingsFlow.first()
    val progress = progressFlow.first()
    val afterPrayer = afterPrayerProgressFlow.first()
    val tasbeeh = tasbeehFlow.first()
    val prayer = prayerSettingsFlow.first()
    val notifications = notificationSettingsFlow.first()

    val root = JSONObject()
    root.put("version", BackupIntegrityHelper.CURRENT_BACKUP_VERSION)
    root.put("exportedAt", currentDateKey())

    val settingsObj = JSONObject().apply {
      put("themeId", settings.themeId.id)
      put("themeMode", settings.themeMode.id)
      put("dhikrFontSizeSp", settings.dhikrFontSizeSp.toDouble())
      put("dhikrFontChoice", settings.dhikrFontChoice.id)
      put("hapticEnabled", settings.hapticEnabled)
      put("hapticStrength", settings.hapticStrength.id)
      put("soundEnabled", settings.soundEnabled)
      put("autoAdvance", settings.autoAdvance)
      put("showNote", settings.showNote)
      put("showHijriDate", settings.showHijriDate)
    }
    root.put("settings", settingsObj)

    val progressObj = JSONObject().apply {
      put("date", progress.date)
      val itemsObj = JSONObject()
      progress.remainingByItem.forEach { (k, v) -> itemsObj.put(k, v) }
      put("remainingByItem", itemsObj)
    }
    root.put("progress", progressObj)

    val cyclesObj = JSONObject()
    afterPrayer.cyclesByKey.forEach { (cycleKey, itemMap) ->
      val itemObj = JSONObject()
      itemMap.forEach { (id, rem) -> itemObj.put(id, rem) }
      cyclesObj.put(cycleKey, itemObj)
    }
    root.put("afterPrayerCycles", cyclesObj)

    val tasbeehObj = JSONObject().apply {
      put("selectedPresetId", tasbeeh.selectedPresetId)
      put("customText", BackupIntegrityHelper.sanitizeSingleLineText(tasbeeh.customText))
      put("target", tasbeeh.target)
      put("sessionCount", tasbeeh.sessionCount)
      put("todayTotal", tasbeeh.todayTotal)
      put("lifetimeTotal", tasbeeh.lifetimeTotal)
      put("lastDate", tasbeeh.lastDate)
    }
    root.put("tasbeeh", tasbeehObj)

    val prayerObj = JSONObject().apply {
      put("selectedCountry", prayer.selectedCountry.id)
      put("calculationMethod", prayer.calculationMethod.id)
      put("isMethodManuallyOverridden", prayer.isMethodManuallyOverridden)
      put("madhab", prayer.madhab.id)
      put("selectedCityId", prayer.selectedCityId)
      put("useGpsLocation", prayer.useGpsLocation)
      put("hasGpsCoordinates", prayer.hasGpsCoordinates)
      put("gpsLatitude", prayer.gpsLatitude)
      put("gpsLongitude", prayer.gpsLongitude)
      put("gpsUpdatedAtMillis", prayer.gpsUpdatedAtMillis)
      put("hasPromptedLocationPermission", prayer.hasPromptedLocationPermission)
      val iqamaObj = JSONObject().apply {
        put("fajrMinutes", prayer.iqamaIntervals.fajrMinutes)
        put("dhuhrMinutes", prayer.iqamaIntervals.dhuhrMinutes)
        put("asrMinutes", prayer.iqamaIntervals.asrMinutes)
        put("maghribMinutes", prayer.iqamaIntervals.maghribMinutes)
        put("ishaMinutes", prayer.iqamaIntervals.ishaMinutes)
      }
      put("iqamaIntervals", iqamaObj)
    }
    root.put("prayer", prayerObj)

    val notifObj = JSONObject().apply {
      put("prePrayerEnabled", notifications.prePrayerEnabled)
      put("adhanEnabled", notifications.adhanEnabled)
      put("iqamaEnabled", notifications.iqamaEnabled)
      put("adhanPrayers", JSONArray(notifications.adhanPrayers.map { it.id }))
      put("iqamaPrayers", JSONArray(notifications.iqamaPrayers.map { it.id }))
      put("afterPrayerEnabled", notifications.afterPrayerEnabled)
      put("morningAdhkarEnabled", notifications.morningAdhkarEnabled)
      put("eveningAdhkarEnabled", notifications.eveningAdhkarEnabled)
      put("sleepAdhkarEnabled", notifications.sleepAdhkarEnabled)
      put("fridayKahfEnabled", notifications.fridayKahfEnabled)
      put("fastingEnabled", notifications.fastingEnabled)
      put("adhanSound", notifications.adhanSound.id)
      put("adhanPlaybackMode", notifications.adhanPlaybackMode.id)
      put("selectedMuezzinId", com.example.model.AdhanMuezzinCatalog.fromId(notifications.selectedMuezzinId).id)
    }
    root.put("notifications", notifObj)

    return BackupIntegrityHelper.sealRawBackupJson(root.toString(), BuildConfig.APPLICATION_ID)
  }

  suspend fun importBackupJson(rawJson: String): Result<Unit> {
    return try {
      val verification = BackupIntegrityHelper.verifyBackupEnvelope(
        rawJson = rawJson,
        appId = BuildConfig.APPLICATION_ID,
      )
      if (verification is BackupIntegrityHelper.VerificationResult.Rejected) {
        return Result.failure(IllegalArgumentException(verification.reasonAr))
      }
      val root = JSONObject(rawJson.trim())

      val settingsObj = root.optJSONObject("settings")
      val progressObj = root.optJSONObject("progress")
      val tasbeehObj = root.optJSONObject("tasbeeh")
      val prayerObj = root.optJSONObject("prayer")
      val notifObj = root.optJSONObject("notifications")

      val validatedTheme = settingsObj?.optString("themeId")?.let { AppThemeId.fromId(it) }
      val validatedMode = settingsObj?.optString("themeMode")?.let { ThemeMode.fromId(it) }
      val validatedSize = settingsObj
        ?.takeIf { it.has("dhikrFontSizeSp") }
        ?.optDouble("dhikrFontSizeSp", Double.NaN)
        ?.let { coerceFiniteDouble(it, 20.0, 48.0)?.toFloat() }
      val validatedFont = settingsObj?.optString("fontChoice")?.ifBlank { null }
        ?: settingsObj?.optString("dhikrFontChoice")

      val today = currentDateKey()
      val importedMap = mutableMapOf<String, Int>()
      if (progressObj != null) {
        val pDate = progressObj.optString("date", "")
        val remObj = progressObj.optJSONObject("remainingByItem")
        if (BackupIntegrityHelper.isValidIsoDate(pDate) && pDate == today && remObj != null) {
          val keys = remObj.keys()
          while (keys.hasNext() && importedMap.size < BackupIntegrityHelper.MAX_COLLECTION_ENTRIES) {
            val key = keys.next()
            if (
              key.isNotBlank() &&
              key.length <= BackupIntegrityHelper.MAX_KEY_LENGTH &&
              !key.startsWith("p_")
            ) {
              (remObj.opt(key) as? Number)?.toInt()?.coerceIn(0, 10_000)?.let {
                importedMap[key] = it
              }
            }
          }
        }
      }
      val cyclesObj = root.optJSONObject("afterPrayerCycles")
      val importedCycles = cyclesObj?.let { parseAfterPrayerCyclesJsonObject(it) }

      val validPresetIds = DefaultTasbeehPresets.map { it.id }.toSet()
      val validCityIds = AllPrayerCities.map { it.id }.toSet()

      context.azkarDataStore.edit { prefs ->
        if (settingsObj != null) {
          if (validatedTheme != null) prefs[Keys.THEME_ID] = validatedTheme.id
          if (validatedMode != null) prefs[Keys.THEME_MODE] = validatedMode.id
          if (validatedSize != null) prefs[Keys.FONT_SIZE] = validatedSize
          if (!validatedFont.isNullOrBlank()) {
            prefs[Keys.FONT_CHOICE] = DhikrFontChoice.fromId(validatedFont).id
          }
          if (settingsObj.has("hapticEnabled")) {
            prefs[Keys.HAPTIC_ENABLED] = settingsObj.optBoolean("hapticEnabled", true)
          }
          if (settingsObj.has("hapticStrength")) {
            prefs[Keys.HAPTIC_STRENGTH] =
              HapticStrength.fromId(settingsObj.optString("hapticStrength", "")).id
          }
          if (settingsObj.has("soundEnabled")) {
            prefs[Keys.SOUND_ENABLED] = settingsObj.optBoolean("soundEnabled", false)
          }
          if (settingsObj.has("autoAdvance")) {
            prefs[Keys.AUTO_ADVANCE] = settingsObj.optBoolean("autoAdvance", true)
          }
          if (settingsObj.has("showNote")) {
            prefs[Keys.SHOW_NOTE] = settingsObj.optBoolean("showNote", true)
          }
          if (settingsObj.has("showHijriDate")) {
            prefs[Keys.SHOW_HIJRI] = settingsObj.optBoolean("showHijriDate", true)
          }
        }

        if (progressObj != null) {
          prefs[Keys.PROGRESS_DATE] = today
          prefs[Keys.PROGRESS_JSON] = encodeProgressMap(importedMap)
        }

        if (importedCycles != null) {
          prefs[Keys.AFTER_PRAYER_CYCLES_JSON] =
            encodeAfterPrayerCyclesMap(pruneAfterPrayerCycles(importedCycles))
        }

        if (tasbeehObj != null) {
          if (tasbeehObj.has("selectedPresetId")) {
            val rawPreset = tasbeehObj.optString("selectedPresetId", "")
            if (rawPreset in validPresetIds) {
              prefs[Keys.TASBEEH_PRESET] = rawPreset
            }
          }
          if (tasbeehObj.has("customText")) {
            val sanitizedCustom = BackupIntegrityHelper.sanitizeSingleLineText(
              tasbeehObj.optString("customText", ""),
            )
            if (sanitizedCustom.isNotBlank()) {
              prefs[Keys.TASBEEH_CUSTOM_TEXT] = sanitizedCustom
            }
          }
          if (tasbeehObj.has("target")) {
            prefs[Keys.TASBEEH_TARGET] = tasbeehObj.optInt("target", 33).coerceIn(0, 1_000_000)
          }
          if (tasbeehObj.has("sessionCount")) {
            prefs[Keys.TASBEEH_SESSION] = tasbeehObj.optInt("sessionCount", 0).coerceIn(0, 1_000_000)
          }
          if (tasbeehObj.has("todayTotal")) {
            val tDate = tasbeehObj.optString("lastDate", today)
            prefs[Keys.TASBEEH_TODAY] = if (tDate == today) {
              tasbeehObj.optInt("todayTotal", 0).coerceIn(0, 1_000_000)
            } else {
              0
            }
            prefs[Keys.TASBEEH_DATE] = today
          }
          if (tasbeehObj.has("lifetimeTotal")) {
            prefs[Keys.TASBEEH_LIFETIME] =
              tasbeehObj.optLong("lifetimeTotal", 0L).coerceIn(0L, 100_000_000L)
          }
        }

        if (prayerObj != null) {
          var resolvedCountry = PrayerCountry.EGYPT
          if (prayerObj.has("selectedCountry")) {
            resolvedCountry = PrayerCountry.fromId(prayerObj.optString("selectedCountry", ""))
            prefs[Keys.PRAYER_COUNTRY] = resolvedCountry.id
          }
          if (prayerObj.has("calculationMethod")) {
            prefs[Keys.PRAYER_METHOD] =
              PrayerCalculationMethod.fromId(prayerObj.optString("calculationMethod", "")).id
          }
          if (prayerObj.has("isMethodManuallyOverridden")) {
            prefs[Keys.PRAYER_METHOD_OVERRIDDEN] =
              prayerObj.optBoolean("isMethodManuallyOverridden", false)
          }
          if (prayerObj.has("madhab")) {
            prefs[Keys.PRAYER_MADHAB] = PrayerMadhab.fromId(prayerObj.optString("madhab", "")).id
          }
          if (prayerObj.has("selectedCityId")) {
            val cityCandidate = prayerObj.optString("selectedCityId", "")
            prefs[Keys.PRAYER_CITY_ID] = if (cityCandidate in validCityIds) {
              cityCandidate
            } else {
              resolvedCountry.defaultCityId
            }
          }
          if (prayerObj.has("useGpsLocation")) {
            prefs[Keys.PRAYER_USE_GPS] = prayerObj.optBoolean("useGpsLocation", true)
          }
          if (prayerObj.has("hasGpsCoordinates")) {
            prefs[Keys.PRAYER_HAS_GPS] = prayerObj.optBoolean("hasGpsCoordinates", false)
          }
          if (prayerObj.has("gpsLatitude")) {
            coerceFiniteDouble(prayerObj.optDouble("gpsLatitude", Double.NaN), -89.9, 89.9)
              ?.let { prefs[Keys.PRAYER_GPS_LAT] = it }
          }
          if (prayerObj.has("gpsLongitude")) {
            coerceFiniteDouble(prayerObj.optDouble("gpsLongitude", Double.NaN), -180.0, 180.0)
              ?.let { prefs[Keys.PRAYER_GPS_LON] = it }
          }
          if (prayerObj.has("gpsUpdatedAtMillis")) {
            prefs[Keys.PRAYER_GPS_UPDATED_AT] =
              prayerObj.optLong("gpsUpdatedAtMillis", 0L).coerceAtLeast(0L)
          }
          if (prayerObj.has("hasPromptedLocationPermission")) {
            prefs[Keys.PRAYER_PROMPTED_LOCATION] =
              prayerObj.optBoolean("hasPromptedLocationPermission", false)
          }
          prayerObj.optJSONObject("iqamaIntervals")?.let { iqamaObj ->
            if (iqamaObj.has("fajrMinutes")) {
              prefs[Keys.IQAMA_FAJR] = iqamaObj.optInt("fajrMinutes", IqamaIntervals.DEFAULT_FAJR_MINUTES)
                .coerceIn(IqamaIntervals.MIN_MINUTES, IqamaIntervals.MAX_MINUTES)
            }
            if (iqamaObj.has("dhuhrMinutes")) {
              prefs[Keys.IQAMA_DHUHR] = iqamaObj.optInt("dhuhrMinutes", IqamaIntervals.DEFAULT_DHUHR_MINUTES)
                .coerceIn(IqamaIntervals.MIN_MINUTES, IqamaIntervals.MAX_MINUTES)
            }
            if (iqamaObj.has("asrMinutes")) {
              prefs[Keys.IQAMA_ASR] = iqamaObj.optInt("asrMinutes", IqamaIntervals.DEFAULT_ASR_MINUTES)
                .coerceIn(IqamaIntervals.MIN_MINUTES, IqamaIntervals.MAX_MINUTES)
            }
            if (iqamaObj.has("maghribMinutes")) {
              prefs[Keys.IQAMA_MAGHRIB] = iqamaObj.optInt("maghribMinutes", IqamaIntervals.DEFAULT_MAGHRIB_MINUTES)
                .coerceIn(IqamaIntervals.MIN_MINUTES, IqamaIntervals.MAX_MINUTES)
            }
            if (iqamaObj.has("ishaMinutes")) {
              prefs[Keys.IQAMA_ISHA] = iqamaObj.optInt("ishaMinutes", IqamaIntervals.DEFAULT_ISHA_MINUTES)
                .coerceIn(IqamaIntervals.MIN_MINUTES, IqamaIntervals.MAX_MINUTES)
            }
          }
        }

        if (notifObj != null) {
          if (notifObj.has("prePrayerEnabled")) {
            prefs[Keys.NOTIF_PRE_PRAYER] = notifObj.optBoolean("prePrayerEnabled", true)
          }
          if (notifObj.has("adhanEnabled")) {
            prefs[Keys.NOTIF_ADHAN] = notifObj.optBoolean("adhanEnabled", true)
          }
          if (notifObj.has("iqamaEnabled")) {
            prefs[Keys.NOTIF_IQAMA] = notifObj.optBoolean("iqamaEnabled", false)
          }
          notifObj.optJSONArray("adhanPrayers")?.let { arr ->
            prefs[Keys.NOTIF_ADHAN_PRAYERS] = encodePrayerIdSet(parsePrayerIdArray(arr))
          }
          notifObj.optJSONArray("iqamaPrayers")?.let { arr ->
            prefs[Keys.NOTIF_IQAMA_PRAYERS] = encodePrayerIdSet(parsePrayerIdArray(arr))
          }
          if (notifObj.has("afterPrayerEnabled")) {
            prefs[Keys.NOTIF_AFTER_PRAYER] = notifObj.optBoolean("afterPrayerEnabled", true)
          }
          if (notifObj.has("morningAdhkarEnabled")) {
            prefs[Keys.NOTIF_MORNING] = notifObj.optBoolean("morningAdhkarEnabled", true)
          }
          if (notifObj.has("eveningAdhkarEnabled")) {
            prefs[Keys.NOTIF_EVENING] = notifObj.optBoolean("eveningAdhkarEnabled", true)
          }
          if (notifObj.has("sleepAdhkarEnabled")) {
            prefs[Keys.NOTIF_SLEEP] = notifObj.optBoolean("sleepAdhkarEnabled", true)
          }
          if (notifObj.has("fridayKahfEnabled")) {
            prefs[Keys.NOTIF_FRIDAY] = notifObj.optBoolean("fridayKahfEnabled", true)
          }
          if (notifObj.has("adhanSound")) {
            prefs[Keys.NOTIF_ADHAN_SOUND] =
              NotificationSoundOption.fromId(notifObj.optString("adhanSound")).id
          }
          if (notifObj.has("adhanPlaybackMode")) {
            prefs[Keys.NOTIF_ADHAN_PLAYBACK_MODE] =
              com.example.model.AdhanPlaybackMode.fromId(notifObj.optString("adhanPlaybackMode")).id
          }
          if (notifObj.has("selectedMuezzinId")) {
            prefs[Keys.NOTIF_ADHAN_MUEZZIN_ID] =
              com.example.model.AdhanMuezzinCatalog.fromId(notifObj.optString("selectedMuezzinId")).id
          }
          if (notifObj.has("fastingEnabled")) {
            prefs[Keys.NOTIF_FASTING] = notifObj.optBoolean("fastingEnabled", true)
          }
        }
      }
      Result.success(Unit)
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  private fun parseProgressMap(raw: String): Map<String, Int> {
    return try {
      val obj = JSONObject(raw)
      buildMap {
        val keys = obj.keys()
        while (keys.hasNext() && size < BackupIntegrityHelper.MAX_COLLECTION_ENTRIES) {
          val k = keys.next()
          if (k.length <= BackupIntegrityHelper.MAX_KEY_LENGTH) {
            val num = obj.opt(k) as? Number
            if (num != null) {
              put(k, num.toInt().coerceIn(0, 10_000))
            }
          }
        }
      }
    } catch (_: Exception) {
      emptyMap()
    }
  }

  private fun encodeProgressMap(map: Map<String, Int>): String {
    val obj = JSONObject()
    map.forEach { (k, v) -> obj.put(k, v) }
    return obj.toString()
  }

  private fun parseAfterPrayerCyclesMap(raw: String): Map<String, Map<String, Int>> {
    return try {
      parseAfterPrayerCyclesJsonObject(JSONObject(raw))
    } catch (_: Exception) {
      emptyMap()
    }
  }

  private fun parseAfterPrayerCyclesJsonObject(obj: JSONObject): Map<String, Map<String, Int>> {
    return buildMap {
      val cycleKeys = obj.keys()
      while (cycleKeys.hasNext() && size < BackupIntegrityHelper.MAX_AFTER_PRAYER_CYCLES) {
        val cycleKey = cycleKeys.next()
        if (!BackupIntegrityHelper.isValidCycleKey(cycleKey)) continue
        val itemObj = obj.optJSONObject(cycleKey) ?: continue
        val itemMap = buildMap {
          val itemKeys = itemObj.keys()
          while (itemKeys.hasNext() && size < 50) {
            val itemKey = itemKeys.next()
            if (itemKey.length <= BackupIntegrityHelper.MAX_KEY_LENGTH) {
              val num = itemObj.opt(itemKey) as? Number
              if (num != null) {
                put(itemKey, num.toInt().coerceIn(0, 10_000))
              }
            }
          }
        }
        if (itemMap.isNotEmpty()) {
          put(cycleKey, itemMap)
        }
      }
    }
  }

  private fun encodeAfterPrayerCyclesMap(map: Map<String, Map<String, Int>>): String {
    val obj = JSONObject()
    map.forEach { (cycleKey, itemMap) ->
      val itemObj = JSONObject()
      itemMap.forEach { (itemKey, rem) -> itemObj.put(itemKey, rem) }
      obj.put(cycleKey, itemObj)
    }
    return obj.toString()
  }

  private fun pruneAfterPrayerCycles(
    map: Map<String, Map<String, Int>>,
    maxCyclesToKeep: Int = 15,
  ): Map<String, Map<String, Int>> {
    if (map.size <= maxCyclesToKeep) return map
    return map.entries
      .sortedByDescending { it.key }
      .take(maxCyclesToKeep)
      .associate { it.key to it.value }
  }
  private fun encodePrayerIdSet(prayers: Set<PrayerId>): String =
    prayers.filter { it in DefaultObligatoryPrayerIds }.joinToString(",") { it.id }

  private fun parsePrayerIdSet(raw: String): Set<PrayerId> {
    if (raw.isBlank()) return emptySet()
    return raw.split(',')
      .mapNotNull { token ->
        val trimmed = token.trim()
        PrayerId.entries.firstOrNull { it in DefaultObligatoryPrayerIds && it.id == trimmed }
      }
      .toSet()
  }

  private fun parsePrayerIdArray(arr: JSONArray): Set<PrayerId> {
    return buildSet {
      for (i in 0 until arr.length()) {
        val raw = arr.optString(i, "")
        val match = PrayerId.entries.firstOrNull { it in DefaultObligatoryPrayerIds && it.id == raw }
        if (match != null) add(match)
      }
    }
  }
}

internal fun coerceFiniteDouble(value: Double, min: Double, max: Double): Double? =
  value.takeIf { it.isFinite() }?.coerceIn(min, max)
