package com.example.model

import androidx.compose.runtime.Immutable
import java.util.TimeZone
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

enum class PrayerId(val id: String, val labelAr: String) {
  FAJR("fajr", "الفجر"),
  SUNRISE("sunrise", "الشروق"),
  DHUHR("dhuhr", "الظهر"),
  ASR("asr", "العصر"),
  MAGHRIB("maghrib", "المغرب"),
  ISHA("isha", "العشاء");

  companion object {
    fun fromId(id: String): PrayerId = entries.firstOrNull { it.id == id } ?: FAJR
  }
}

enum class PrayerCalculationMethod(
  val id: String,
  val labelAr: String,
  val subtitleAr: String,
  val fajrAngle: Double,
  val ishaAngle: Double,
  val ishaIntervalMinutes: Int = 0,
  val dhuhrAdjustmentMin: Int = 1,
  val sunriseAdjustmentMin: Int = 0,
  val asrAdjustmentMin: Int = 0,
  val maghribAdjustmentMin: Int = 0,
) {
  EGYPTIAN(
    id = "egyptian",
    labelAr = "الهيئة المصرية العامة للمساحة",
    subtitleAr = "الفجر 19.5° • العشاء 17.5°",
    fajrAngle = 19.5,
    ishaAngle = 17.5,
    dhuhrAdjustmentMin = 1,
  ),
  KUWAIT(
    id = "kuwait",
    labelAr = "الكويت (Kuwait)",
    subtitleAr = "الفجر 18° • العشاء 17.5°",
    fajrAngle = 18.0,
    ishaAngle = 17.5,
    dhuhrAdjustmentMin = 0,
  ),
  UMM_AL_QURA(
    id = "umm_al_qura",
    labelAr = "أم القرى (السعودية)",
    subtitleAr = "الفجر 18.5° • العشاء بعد المغرب بـ 90 دقيقة",
    fajrAngle = 18.5,
    ishaAngle = 0.0,
    ishaIntervalMinutes = 90,
    dhuhrAdjustmentMin = 0,
  ),
  DUBAI(
    id = "dubai",
    labelAr = "دبي / الإمارات",
    subtitleAr = "الفجر 18.2° • العشاء 18.2°",
    fajrAngle = 18.2,
    ishaAngle = 18.2,
    dhuhrAdjustmentMin = 3,
    sunriseAdjustmentMin = -3,
    asrAdjustmentMin = 3,
    maghribAdjustmentMin = 3,
  ),
  QATAR(
    id = "qatar",
    labelAr = "قطر",
    subtitleAr = "الفجر 18° • العشاء بعد المغرب بـ 90 دقيقة",
    fajrAngle = 18.0,
    ishaAngle = 0.0,
    ishaIntervalMinutes = 90,
    dhuhrAdjustmentMin = 0,
  ),
  OMAN(
    id = "oman",
    labelAr = "سلطنة عُمان (وزارة الأوقاف)",
    subtitleAr = "الفجر 18° • العشاء 18°",
    fajrAngle = 18.0,
    ishaAngle = 18.0,
    dhuhrAdjustmentMin = 5,
    sunriseAdjustmentMin = 1,
    asrAdjustmentMin = 5,
    maghribAdjustmentMin = 5,
  ),
  JORDAN(
    id = "jordan",
    labelAr = "الأردن (وزارة الأوقاف)",
    subtitleAr = "الفجر 18° • العشاء 18°",
    fajrAngle = 18.0,
    ishaAngle = 18.0,
    dhuhrAdjustmentMin = 1,
    maghribAdjustmentMin = 5,
  ),
  MUSLIM_WORLD_LEAGUE(
    id = "mwl",
    labelAr = "رابطة العالم الإسلامي",
    subtitleAr = "الفجر 18° • العشاء 17°",
    fajrAngle = 18.0,
    ishaAngle = 17.0,
    dhuhrAdjustmentMin = 1,
  ),
  KARACHI(
    id = "karachi",
    labelAr = "جامعة العلوم الإسلامية بكراتشي",
    subtitleAr = "الفجر 18° • العشاء 18°",
    fajrAngle = 18.0,
    ishaAngle = 18.0,
    dhuhrAdjustmentMin = 1,
  ),
  NORTH_AMERICA(
    id = "isna",
    labelAr = "الجمعية الإسلامية لأمريكا الشمالية (ISNA)",
    subtitleAr = "الفجر 15° • العشاء 15°",
    fajrAngle = 15.0,
    ishaAngle = 15.0,
    dhuhrAdjustmentMin = 1,
  );

  companion object {
    fun fromId(id: String): PrayerCalculationMethod =
      entries.firstOrNull { it.id == id } ?: EGYPTIAN
  }
}

enum class PrayerCountry(
  val id: String,
  val nameAr: String,
  val defaultMethod: PrayerCalculationMethod,
  val defaultCityId: String,
  val timeZoneId: String,
) {
  EGYPT(
    id = "egypt",
    nameAr = "مصر",
    defaultMethod = PrayerCalculationMethod.EGYPTIAN,
    defaultCityId = "cairo",
    timeZoneId = "Africa/Cairo",
  ),
  KUWAIT(
    id = "kuwait",
    nameAr = "الكويت",
    defaultMethod = PrayerCalculationMethod.KUWAIT,
    defaultCityId = "kw_kuwait_city",
    timeZoneId = "Asia/Kuwait",
  ),
  SAUDI_ARABIA(
    id = "saudi_arabia",
    nameAr = "السعودية",
    defaultMethod = PrayerCalculationMethod.UMM_AL_QURA,
    defaultCityId = "sa_riyadh",
    timeZoneId = "Asia/Riyadh",
  ),
  UAE(
    id = "uae",
    nameAr = "الإمارات",
    defaultMethod = PrayerCalculationMethod.DUBAI,
    defaultCityId = "ae_dubai",
    timeZoneId = "Asia/Dubai",
  ),
  QATAR(
    id = "qatar",
    nameAr = "قطر",
    defaultMethod = PrayerCalculationMethod.QATAR,
    defaultCityId = "qa_doha",
    timeZoneId = "Asia/Qatar",
  ),
  BAHRAIN(
    id = "bahrain",
    nameAr = "البحرين",
    defaultMethod = PrayerCalculationMethod.UMM_AL_QURA,
    defaultCityId = "bh_manama",
    timeZoneId = "Asia/Bahrain",
  ),
  OMAN(
    id = "oman",
    nameAr = "عُمان",
    defaultMethod = PrayerCalculationMethod.OMAN,
    defaultCityId = "om_muscat",
    timeZoneId = "Asia/Muscat",
  ),
  JORDAN(
    id = "jordan",
    nameAr = "الأردن",
    defaultMethod = PrayerCalculationMethod.JORDAN,
    defaultCityId = "jo_amman",
    timeZoneId = "Asia/Amman",
  );

  companion object {
    fun fromId(id: String): PrayerCountry =
      entries.firstOrNull { it.id == id } ?: EGYPT
  }
}

enum class PrayerMadhab(val id: String, val labelAr: String, val shadowFactor: Int) {
  SHAFI("shafi", "الجمهور (الشافعي والمالكي والحنبلي)", 1),
  HANAFI("hanafi", "الحنفي", 2);

  companion object {
    fun fromId(id: String): PrayerMadhab = entries.firstOrNull { it.id == id } ?: SHAFI
  }
}

enum class LocationMode {
  GPS_LIVE,
  GPS_CACHED,
  CITY_MANUAL,
}

enum class GpsUiStatus {
  IDLE,
  LOADING,
  READY,
  PERMISSION_DENIED,
  GPS_DISABLED,
  UNAVAILABLE,
}

@Immutable
data class PrayerCity(
  val id: String,
  val country: PrayerCountry,
  val nameAr: String,
  val regionAr: String,
  val latitude: Double,
  val longitude: Double,
)

val AllPrayerCities: List<PrayerCity> = listOf(
  // مصر
  PrayerCity("cairo", PrayerCountry.EGYPT, "القاهرة", "القاهرة", 30.0444, 31.2357),
  PrayerCity("giza", PrayerCountry.EGYPT, "الجيزة", "الجيزة", 30.0131, 31.2089),
  PrayerCity("alexandria", PrayerCountry.EGYPT, "الإسكندرية", "الإسكندرية", 31.2001, 29.9187),
  PrayerCity("qalyubia", PrayerCountry.EGYPT, "بنها", "القليوبية", 30.4660, 31.1848),
  PrayerCity("portsaid", PrayerCountry.EGYPT, "بورسعيد", "بورسعيد", 31.2653, 32.3019),
  PrayerCity("suez", PrayerCountry.EGYPT, "السويس", "السويس", 29.9668, 32.5498),
  PrayerCity("ismailia", PrayerCountry.EGYPT, "الإسماعيلية", "الإسماعيلية", 30.5965, 32.2715),
  PrayerCity("tanta", PrayerCountry.EGYPT, "طنطا", "الغربية", 30.7865, 31.0004),
  PrayerCity("mansoura", PrayerCountry.EGYPT, "المنصورة", "الدقهلية", 31.0409, 31.3785),
  PrayerCity("zagazig", PrayerCountry.EGYPT, "الزقازيق", "الشرقية", 30.5765, 31.5041),
  PrayerCity("damanhour", PrayerCountry.EGYPT, "دمنهور", "البحيرة", 31.0409, 30.4700),
  PrayerCity("kafr_elsheikh", PrayerCountry.EGYPT, "كفر الشيخ", "كفر الشيخ", 31.1107, 30.9388),
  PrayerCity("shibin_elkom", PrayerCountry.EGYPT, "شبين الكوم", "المنوفية", 30.5503, 31.0106),
  PrayerCity("damietta", PrayerCountry.EGYPT, "دمياط", "دمياط", 31.4175, 31.8144),
  PrayerCity("faiyum", PrayerCountry.EGYPT, "الفيوم", "الفيوم", 29.3084, 30.8428),
  PrayerCity("beni_suef", PrayerCountry.EGYPT, "بني سويف", "بني سويف", 29.0661, 31.0994),
  PrayerCity("minya", PrayerCountry.EGYPT, "المنيا", "المنيا", 28.0871, 30.7618),
  PrayerCity("asyut", PrayerCountry.EGYPT, "أسيوط", "أسيوط", 27.1783, 31.1859),
  PrayerCity("sohag", PrayerCountry.EGYPT, "سوهاج", "سوهاج", 26.5590, 31.6957),
  PrayerCity("qena", PrayerCountry.EGYPT, "قنا", "قنا", 26.1551, 32.7160),
  PrayerCity("luxor", PrayerCountry.EGYPT, "الأقصر", "الأقصر", 25.6872, 32.6396),
  PrayerCity("aswan", PrayerCountry.EGYPT, "أسوان", "أسوان", 24.0889, 32.8998),
  PrayerCity("hurghada", PrayerCountry.EGYPT, "الغردقة", "البحر الأحمر", 27.2579, 33.8116),
  PrayerCity("sharm_elsheikh", PrayerCountry.EGYPT, "شرم الشيخ", "جنوب سيناء", 27.9158, 34.3299),
  PrayerCity("marsa_matruh", PrayerCountry.EGYPT, "مرسى مطروح", "مطروح", 31.3543, 27.2373),
  PrayerCity("arish", PrayerCountry.EGYPT, "العريش", "شمال سيناء", 31.1321, 33.8033),
  PrayerCity("kharga", PrayerCountry.EGYPT, "الخارجة", "الوادي الجديد", 25.4390, 30.5586),

  // الكويت
  PrayerCity("kw_kuwait_city", PrayerCountry.KUWAIT, "مدينة الكويت", "العاصمة", 29.3759, 47.9774),
  PrayerCity("kw_hawalli", PrayerCountry.KUWAIT, "حولي", "حولي", 29.3328, 48.0286),
  PrayerCity("kw_salmiya", PrayerCountry.KUWAIT, "السالمية", "حولي", 29.3339, 48.0761),
  PrayerCity("kw_farwaniya", PrayerCountry.KUWAIT, "الفروانية", "الفروانية", 29.2775, 47.9586),
  PrayerCity("kw_ahmadi", PrayerCountry.KUWAIT, "الأحمدي", "الأحمدي", 29.0769, 48.0839),
  PrayerCity("kw_jahra", PrayerCountry.KUWAIT, "الجهراء", "الجهراء", 29.3375, 47.6581),
  PrayerCity("kw_mubarak", PrayerCountry.KUWAIT, "مبارك الكبير", "مبارك الكبير", 29.2564, 48.0606),

  // السعودية
  PrayerCity("sa_riyadh", PrayerCountry.SAUDI_ARABIA, "الرياض", "منطقة الرياض", 24.7136, 46.6753),
  PrayerCity("sa_makkah", PrayerCountry.SAUDI_ARABIA, "مكة المكرمة", "منطقة مكة", 21.3891, 39.8579),
  PrayerCity("sa_madinah", PrayerCountry.SAUDI_ARABIA, "المدينة المنورة", "منطقة المدينة", 24.5247, 39.5692),
  PrayerCity("sa_jeddah", PrayerCountry.SAUDI_ARABIA, "جدة", "منطقة مكة", 21.4858, 39.1925),
  PrayerCity("sa_dammam", PrayerCountry.SAUDI_ARABIA, "الدمام", "المنطقة الشرقية", 26.4207, 50.0888),
  PrayerCity("sa_khobar", PrayerCountry.SAUDI_ARABIA, "الخبر", "المنطقة الشرقية", 26.2172, 50.1971),
  PrayerCity("sa_taif", PrayerCountry.SAUDI_ARABIA, "الطائف", "منطقة مكة", 21.2703, 40.4158),
  PrayerCity("sa_tabuk", PrayerCountry.SAUDI_ARABIA, "تبوك", "منطقة تبوك", 28.3835, 36.5662),
  PrayerCity("sa_abha", PrayerCountry.SAUDI_ARABIA, "أبها", "منطقة عسير", 18.2164, 42.5053),
  PrayerCity("sa_buraidah", PrayerCountry.SAUDI_ARABIA, "بريدة", "منطقة القصيم", 26.3260, 43.9750),
  PrayerCity("sa_hail", PrayerCountry.SAUDI_ARABIA, "حائل", "منطقة حائل", 27.5114, 41.7208),
  PrayerCity("sa_jazan", PrayerCountry.SAUDI_ARABIA, "جازان", "منطقة جازان", 16.8892, 42.5511),
  PrayerCity("sa_najran", PrayerCountry.SAUDI_ARABIA, "نجران", "منطقة نجران", 17.5656, 44.2289),

  // الإمارات
  PrayerCity("ae_dubai", PrayerCountry.UAE, "دبي", "إمارة دبي", 25.2048, 55.2708),
  PrayerCity("ae_abudhabi", PrayerCountry.UAE, "أبوظبي", "إمارة أبوظبي", 24.4539, 54.3773),
  PrayerCity("ae_sharjah", PrayerCountry.UAE, "الشارقة", "إمارة الشارقة", 25.3463, 55.4209),
  PrayerCity("ae_ajman", PrayerCountry.UAE, "عجمان", "إمارة عجمان", 25.4052, 55.5136),
  PrayerCity("ae_rak", PrayerCountry.UAE, "رأس الخيمة", "إمارة رأس الخيمة", 25.7895, 55.9432),
  PrayerCity("ae_fujairah", PrayerCountry.UAE, "الفجيرة", "إمارة الفجيرة", 25.1288, 56.3265),
  PrayerCity("ae_uaq", PrayerCountry.UAE, "أم القيوين", "إمارة أم القيوين", 25.5647, 55.5552),
  PrayerCity("ae_alain", PrayerCountry.UAE, "العين", "إمارة أبوظبي", 24.1302, 55.8023),

  // قطر
  PrayerCity("qa_doha", PrayerCountry.QATAR, "الدوحة", "الدوحة", 25.2854, 51.5310),
  PrayerCity("qa_rayyan", PrayerCountry.QATAR, "الريان", "الريان", 25.2919, 51.4244),
  PrayerCity("qa_wakrah", PrayerCountry.QATAR, "الوكرة", "الوكرة", 25.1715, 51.6034),
  PrayerCity("qa_alkhor", PrayerCountry.QATAR, "الخور", "الخور والذخيرة", 25.6804, 51.4969),
  PrayerCity("qa_shamal", PrayerCountry.QATAR, "الشمال", "الشمال", 26.1156, 51.2175),
  PrayerCity("qa_mesaieed", PrayerCountry.QATAR, "مسيعيد", "الوكرة", 24.9922, 51.5467),

  // البحرين
  PrayerCity("bh_manama", PrayerCountry.BAHRAIN, "المنامة", "العاصمة", 26.2285, 50.5860),
  PrayerCity("bh_muharraq", PrayerCountry.BAHRAIN, "المحرق", "المحرق", 26.2572, 50.6119),
  PrayerCity("bh_riffa", PrayerCountry.BAHRAIN, "الرفاع", "الجنوبية", 26.1300, 50.5550),
  PrayerCity("bh_hamad_town", PrayerCountry.BAHRAIN, "مدينة حمد", "الشمالية", 26.1153, 50.5069),
  PrayerCity("bh_isa_town", PrayerCountry.BAHRAIN, "مدينة عيسى", "الجنوبية", 26.1736, 50.5478),
  PrayerCity("bh_sitra", PrayerCountry.BAHRAIN, "سترة", "العاصمة", 26.1547, 50.6206),

  // عُمان
  PrayerCity("om_muscat", PrayerCountry.OMAN, "مسقط", "محافظة مسقط", 23.5880, 58.3829),
  PrayerCity("om_salalah", PrayerCountry.OMAN, "صلالة", "محافظة ظفار", 17.0151, 54.0924),
  PrayerCity("om_sohar", PrayerCountry.OMAN, "صحار", "شمال الباطنة", 24.3643, 56.7468),
  PrayerCity("om_nizwa", PrayerCountry.OMAN, "نزوى", "محافظة الداخلية", 22.9333, 57.5333),
  PrayerCity("om_sur", PrayerCountry.OMAN, "صور", "جنوب الشرقية", 22.5667, 59.5289),
  PrayerCity("om_buraimi", PrayerCountry.OMAN, "البريمي", "محافظة البريمي", 24.2509, 55.7931),
  PrayerCity("om_ibri", PrayerCountry.OMAN, "عبري", "محافظة الظاهرة", 23.2257, 56.5157),

  // الأردن
  PrayerCity("jo_amman", PrayerCountry.JORDAN, "عمّان", "محافظة العاصمة", 31.9454, 35.9284),
  PrayerCity("jo_zarqa", PrayerCountry.JORDAN, "الزرقاء", "محافظة الزرقاء", 32.0728, 36.0880),
  PrayerCity("jo_irbid", PrayerCountry.JORDAN, "إربد", "محافظة إربد", 32.5568, 35.8469),
  PrayerCity("jo_aqaba", PrayerCountry.JORDAN, "العقبة", "محافظة العقبة", 29.5321, 35.0063),
  PrayerCity("jo_salt", PrayerCountry.JORDAN, "السلط", "محافظة البلقاء", 32.0392, 35.7272),
  PrayerCity("jo_madaba", PrayerCountry.JORDAN, "مأدبا", "محافظة مأدبا", 31.7160, 35.7939),
  PrayerCity("jo_karak", PrayerCountry.JORDAN, "الكرك", "محافظة الكرك", 31.1853, 35.7048),
  PrayerCity("jo_mafraq", PrayerCountry.JORDAN, "المفرق", "محافظة المفرق", 32.3429, 36.2080),
  PrayerCity("jo_jerash", PrayerCountry.JORDAN, "جرش", "محافظة جرش", 32.2747, 35.8961),
  PrayerCity("jo_maan", PrayerCountry.JORDAN, "معان", "محافظة معان", 30.1927, 35.7342),
)

fun citiesForCountry(country: PrayerCountry): List<PrayerCity> =
  AllPrayerCities.filter { it.country == country }

fun findPrayerCity(cityId: String): PrayerCity =
  AllPrayerCities.firstOrNull { it.id == cityId } ?: AllPrayerCities.first()

data class NearestCityMatch(
  val city: PrayerCity,
  val distanceKm: Double,
)

fun findNearestCity(latitude: Double, longitude: Double): NearestCityMatch {
  var bestCity = AllPrayerCities.first()
  var bestDistance = Double.MAX_VALUE
  for (city in AllPrayerCities) {
    val d = haversineKm(latitude, longitude, city.latitude, city.longitude)
    if (d < bestDistance) {
      bestDistance = d
      bestCity = city
    }
  }
  return NearestCityMatch(bestCity, bestDistance)
}

private fun haversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
  val r = 6371.0
  val dLat = Math.toRadians(lat2 - lat1)
  val dLon = Math.toRadians(lon2 - lon1)
  val a = sin(dLat / 2.0).pow(2) +
    cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2.0).pow(2)
  val c = 2.0 * atan2(sqrt(a), sqrt(1.0 - a))
  return r * c
}

@Immutable
data class IqamaIntervals(
  val fajrMinutes: Int = DEFAULT_FAJR_MINUTES,
  val dhuhrMinutes: Int = DEFAULT_DHUHR_MINUTES,
  val asrMinutes: Int = DEFAULT_ASR_MINUTES,
  val maghribMinutes: Int = DEFAULT_MAGHRIB_MINUTES,
  val ishaMinutes: Int = DEFAULT_ISHA_MINUTES,
) {
  fun minutesFor(prayerId: PrayerId): Int? = when (prayerId) {
    PrayerId.FAJR -> fajrMinutes.coerceIn(MIN_MINUTES, MAX_MINUTES)
    PrayerId.SUNRISE -> null
    PrayerId.DHUHR -> dhuhrMinutes.coerceIn(MIN_MINUTES, MAX_MINUTES)
    PrayerId.ASR -> asrMinutes.coerceIn(MIN_MINUTES, MAX_MINUTES)
    PrayerId.MAGHRIB -> maghribMinutes.coerceIn(MIN_MINUTES, MAX_MINUTES)
    PrayerId.ISHA -> ishaMinutes.coerceIn(MIN_MINUTES, MAX_MINUTES)
  }

  fun withMinutes(prayerId: PrayerId, minutes: Int): IqamaIntervals {
    val clamped = minutes.coerceIn(MIN_MINUTES, MAX_MINUTES)
    return when (prayerId) {
      PrayerId.FAJR -> copy(fajrMinutes = clamped)
      PrayerId.SUNRISE -> this
      PrayerId.DHUHR -> copy(dhuhrMinutes = clamped)
      PrayerId.ASR -> copy(asrMinutes = clamped)
      PrayerId.MAGHRIB -> copy(maghribMinutes = clamped)
      PrayerId.ISHA -> copy(ishaMinutes = clamped)
    }
  }

  companion object {
    const val MIN_MINUTES = 5
    const val MAX_MINUTES = 60
    const val DEFAULT_FAJR_MINUTES = 20
    const val DEFAULT_DHUHR_MINUTES = 20
    const val DEFAULT_ASR_MINUTES = 20
    const val DEFAULT_MAGHRIB_MINUTES = 10
    const val DEFAULT_ISHA_MINUTES = 20
  }
}

@Immutable
data class PrayerSettings(
  val selectedCountry: PrayerCountry = PrayerCountry.EGYPT,
  val calculationMethod: PrayerCalculationMethod = PrayerCalculationMethod.EGYPTIAN,
  val isMethodManuallyOverridden: Boolean = false,
  val madhab: PrayerMadhab = PrayerMadhab.SHAFI,
  val selectedCityId: String = "cairo",
  val useGpsLocation: Boolean = true,
  val hasGpsCoordinates: Boolean = false,
  val gpsLatitude: Double = 30.0444,
  val gpsLongitude: Double = 31.2357,
  val gpsUpdatedAtMillis: Long = 0L,
  val hasPromptedLocationPermission: Boolean = false,
  val iqamaIntervals: IqamaIntervals = IqamaIntervals(),
) {
  fun resolvedCity(): PrayerCity {
    val exact = AllPrayerCities.firstOrNull { it.id == selectedCityId }
    return if (exact != null && exact.country == selectedCountry) {
      exact
    } else {
      findPrayerCity(selectedCountry.defaultCityId)
    }
  }

  fun nearestCityFromGps(): NearestCityMatch? =
    if (hasGpsCoordinates) findNearestCity(gpsLatitude, gpsLongitude) else null

  fun isUsingSavedGps(): Boolean = useGpsLocation && hasGpsCoordinates

  fun resolvedLatitude(): Double =
    if (isUsingSavedGps()) gpsLatitude else resolvedCity().latitude

  fun resolvedLongitude(): Double =
    if (isUsingSavedGps()) gpsLongitude else resolvedCity().longitude

  fun resolvedTimeZone(): TimeZone {
    if (isUsingSavedGps()) {
      val nearest = findNearestCity(gpsLatitude, gpsLongitude)
      return if (nearest.distanceKm <= 250.0) {
        TimeZone.getTimeZone(nearest.city.country.timeZoneId)
      } else {
        TimeZone.getDefault()
      }
    }
    return TimeZone.getTimeZone(selectedCountry.timeZoneId)
  }

  fun resolvedLocationTitle(): String {
    if (isUsingSavedGps()) {
      val nearest = findNearestCity(gpsLatitude, gpsLongitude)
      return if (nearest.distanceKm <= 250.0) {
        "بالقرب من ${nearest.city.nameAr}، ${nearest.city.country.nameAr}"
      } else {
        "الموقع عبر GPS"
      }
    }
    return "${resolvedCity().nameAr}، ${selectedCountry.nameAr}"
  }
}

@Immutable
data class PrayerTimeEntry(
  val prayerId: PrayerId,
  val timeMillis: Long,
  val formattedTime: String,
  val iqamaTimeMillis: Long? = null,
  val iqamaFormattedTime: String? = null,
)

@Immutable
data class PrayerSchedule(
  val dateKey: String,
  val entries: List<PrayerTimeEntry>,
  val tomorrowFajrMillis: Long,
  val tomorrowFajrFormatted: String,
)

@Immutable
data class NextPrayerCountdown(
  val nextPrayerId: PrayerId,
  val nextPrayerTimeFormatted: String,
  val remainingMillis: Long,
  val isTomorrow: Boolean,
  val isIqamaCountdown: Boolean = false,
)
