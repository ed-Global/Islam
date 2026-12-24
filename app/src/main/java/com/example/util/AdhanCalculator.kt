package com.example.util

import com.example.model.NextPrayerCountdown
import com.example.model.PrayerCalculationMethod
import com.example.model.PrayerId
import com.example.model.PrayerMadhab
import com.example.model.PrayerSchedule
import com.example.model.PrayerSettings
import com.example.model.PrayerTimeEntry
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.tan

/**
 * Pure Kotlin offline astronomical calculator implementing Batoul Apps' Adhan algorithm
 * (Julian day, 3-day Meeus solar interpolation, Egyptian Survey & regional method presets,
 * Shafi/Hanafi Asr shadow factors, and high-latitude fallback).
 */
object AdhanCalculator {

  private data class SolarCoordinates(
    val declination: Double,
    val rightAscension: Double,
    val apparentSiderealTime: Double,
  )

  private data class RawPrayerInstants(
    val fajr: Long,
    val sunrise: Long,
    val dhuhr: Long,
    val asr: Long,
    val maghrib: Long,
    val isha: Long,
  )

  fun calculateSchedule(
    settings: PrayerSettings,
    nowMillis: Long = System.currentTimeMillis(),
    timeZone: TimeZone = settings.resolvedTimeZone(),
  ): PrayerSchedule {
    val cal = Calendar.getInstance(timeZone).apply {
      timeInMillis = nowMillis
    }
    val year = cal.get(Calendar.YEAR)
    val month = cal.get(Calendar.MONTH) + 1
    val day = cal.get(Calendar.DAY_OF_MONTH)
    val dateKey = String.format(Locale.US, "%04d-%02d-%02d", year, month, day)

    val lat = settings.resolvedLatitude().coerceIn(-89.9, 89.9)
    val lon = settings.resolvedLongitude().coerceIn(-180.0, 180.0)

    val todayRaw = computeForDate(
      year = year,
      month = month,
      day = day,
      latitude = lat,
      longitude = lon,
      method = settings.calculationMethod,
      madhab = settings.madhab,
      timeZone = timeZone,
    )

    val tomorrowCal = (cal.clone() as Calendar).apply {
      add(Calendar.DAY_OF_MONTH, 1)
    }
    val tomorrowRaw = computeForDate(
      year = tomorrowCal.get(Calendar.YEAR),
      month = tomorrowCal.get(Calendar.MONTH) + 1,
      day = tomorrowCal.get(Calendar.DAY_OF_MONTH),
      latitude = lat,
      longitude = lon,
      method = settings.calculationMethod,
      madhab = settings.madhab,
      timeZone = timeZone,
    )

    val formatter = SimpleDateFormat("hh:mm a", Locale.forLanguageTag("ar")).apply {
      this.timeZone = timeZone
    }

    fun buildEntry(prayerId: PrayerId, timeMillis: Long): PrayerTimeEntry {
      val iqamaMillis = settings.iqamaIntervals.minutesFor(prayerId)?.let { minutes ->
        timeMillis + minutes * 60_000L
      }
      return PrayerTimeEntry(
        prayerId = prayerId,
        timeMillis = timeMillis,
        formattedTime = formatPrayerTime(formatter, timeMillis),
        iqamaTimeMillis = iqamaMillis,
        iqamaFormattedTime = iqamaMillis?.let { formatPrayerTime(formatter, it) },
      )
    }

    val entries = listOf(
      buildEntry(PrayerId.FAJR, todayRaw.fajr),
      buildEntry(PrayerId.SUNRISE, todayRaw.sunrise),
      buildEntry(PrayerId.DHUHR, todayRaw.dhuhr),
      buildEntry(PrayerId.ASR, todayRaw.asr),
      buildEntry(PrayerId.MAGHRIB, todayRaw.maghrib),
      buildEntry(PrayerId.ISHA, todayRaw.isha),
    )

    val tomorrowFajrMillis = maxOf(tomorrowRaw.fajr, todayRaw.isha + 60_000L)
    return PrayerSchedule(
      dateKey = dateKey,
      entries = entries,
      tomorrowFajrMillis = tomorrowFajrMillis,
      tomorrowFajrFormatted = formatPrayerTime(formatter, tomorrowFajrMillis),
    )
  }

  fun computeNextPrayer(
    schedule: PrayerSchedule,
    nowMillis: Long,
  ): NextPrayerCountdown {
    for (index in schedule.entries.indices) {
      val entry = schedule.entries[index]
      val iqamaMillis = entry.iqamaTimeMillis ?: continue
      val nextBoundary = if (index < schedule.entries.lastIndex) {
        schedule.entries[index + 1].timeMillis
      } else {
        schedule.tomorrowFajrMillis
      }
      val effectiveIqamaEnd = minOf(iqamaMillis, nextBoundary)
      if (nowMillis >= entry.timeMillis && nowMillis < effectiveIqamaEnd) {
        return NextPrayerCountdown(
          nextPrayerId = entry.prayerId,
          nextPrayerTimeFormatted = entry.iqamaFormattedTime ?: entry.formattedTime,
          remainingMillis = (effectiveIqamaEnd - nowMillis).coerceAtLeast(0L),
          isTomorrow = false,
          isIqamaCountdown = true,
        )
      }
    }

    val upcoming = schedule.entries.firstOrNull { it.timeMillis > nowMillis }
    return if (upcoming != null) {
      NextPrayerCountdown(
        nextPrayerId = upcoming.prayerId,
        nextPrayerTimeFormatted = upcoming.formattedTime,
        remainingMillis = (upcoming.timeMillis - nowMillis).coerceAtLeast(0L),
        isTomorrow = false,
        isIqamaCountdown = false,
      )
    } else {
      NextPrayerCountdown(
        nextPrayerId = PrayerId.FAJR,
        nextPrayerTimeFormatted = schedule.tomorrowFajrFormatted,
        remainingMillis = (schedule.tomorrowFajrMillis - nowMillis).coerceAtLeast(0L),
        isTomorrow = true,
        isIqamaCountdown = false,
      )
    }
  }

  fun formatCountdown(remainingMillis: Long): String {
    val totalSeconds = (remainingMillis.coerceAtLeast(0L) / 1000L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
  }

  fun formatIqamaCountdown(remainingMillis: Long): String {
    val totalSeconds = (remainingMillis.coerceAtLeast(0L) / 1000L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return String.format(Locale.US, "%02d:%02d", minutes, seconds)
  }

  private fun formatPrayerTime(formatter: SimpleDateFormat, millis: Long): String {
    return formatter.format(Date(millis))
      .replace("AM", "ص")
      .replace("PM", "م")
  }

  private fun computeForDate(
    year: Int,
    month: Int,
    day: Int,
    latitude: Double,
    longitude: Double,
    method: PrayerCalculationMethod,
    madhab: PrayerMadhab,
    timeZone: TimeZone,
  ): RawPrayerInstants {
    val utcMidnightCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
      clear()
      set(year, month - 1, day, 0, 0, 0)
      set(Calendar.MILLISECOND, 0)
    }
    val utcMidnightMillis = utcMidnightCal.timeInMillis
    val jd = julianDay(year, month, day)

    val prevSolar = solarCoordinates(jd - 1.0)
    val solar = solarCoordinates(jd)
    val nextSolar = solarCoordinates(jd + 1.0)

    val utcOffsetHours = timeZone.getOffset(utcMidnightMillis + 43_200_000L) / 3_600_000.0
    val targetTransitM = 0.5 - utcOffsetHours / 24.0
    var m0 = unwindAngle(solar.rightAscension - longitude - solar.apparentSiderealTime) / 360.0
    while (m0 - targetTransitM > 0.5) m0 -= 1.0
    while (m0 - targetTransitM < -0.5) m0 += 1.0

    val transitM = refineTransitM(m0, longitude, prevSolar, solar, nextSolar)
    val transitHours = 24.0 * transitM
    val transitDecl = interpolateLinear(transitM, prevSolar.declination, solar.declination, nextSolar.declination)

    val solarDepression = -50.0 / 60.0
    val sunriseHours = hourAngleHours(
      m0 = transitM,
      altitudeDeg = solarDepression,
      afterTransit = false,
      latitude = latitude,
      longitude = longitude,
      prevSolar = prevSolar,
      solar = solar,
      nextSolar = nextSolar,
    ) ?: (transitHours - 6.0)

    val maghribHours = hourAngleHours(
      m0 = transitM,
      altitudeDeg = solarDepression,
      afterTransit = true,
      latitude = latitude,
      longitude = longitude,
      prevSolar = prevSolar,
      solar = solar,
      nextSolar = nextSolar,
    ) ?: (transitHours + 6.0)

    val asrZenithDeg = abs(latitude - transitDecl)
    val asrHours = if (asrZenithDeg >= 89.5) {
      (transitHours + maghribHours) / 2.0
    } else {
      val asrTangent = madhab.shadowFactor.toDouble() + tan(degToRad(asrZenithDeg))
      val asrAltitude = radToDeg(atan(1.0 / asrTangent))
      val computedAsr = hourAngleHours(
        m0 = transitM,
        altitudeDeg = asrAltitude,
        afterTransit = true,
        latitude = latitude,
        longitude = longitude,
        prevSolar = prevSolar,
        solar = solar,
        nextSolar = nextSolar,
      )
      if (computedAsr != null && computedAsr > transitHours && computedAsr < maghribHours) {
        computedAsr
      } else {
        (transitHours + maghribHours) / 2.0
      }
    }

    var nextM0 = unwindAngle(nextSolar.rightAscension - longitude - nextSolar.apparentSiderealTime) / 360.0
    while (nextM0 - targetTransitM > 0.5) nextM0 -= 1.0
    while (nextM0 - targetTransitM < -0.5) nextM0 += 1.0
    val tomorrowSunriseHours = hourAngleHours(
      m0 = nextM0,
      altitudeDeg = solarDepression,
      afterTransit = false,
      latitude = latitude,
      longitude = longitude,
      prevSolar = solar,
      solar = nextSolar,
      nextSolar = solarCoordinates(jd + 2.0),
    )?.plus(24.0) ?: (sunriseHours + 24.0)
    val nightHours = (tomorrowSunriseHours - maghribHours).coerceAtLeast(1.0)

    val fajrHours = hourAngleHours(
      m0 = transitM,
      altitudeDeg = -method.fajrAngle,
      afterTransit = false,
      latitude = latitude,
      longitude = longitude,
      prevSolar = prevSolar,
      solar = solar,
      nextSolar = nextSolar,
    ) ?: (sunriseHours - nightHours / 2.0)

    val ishaIntervalMinutes = resolveIshaIntervalMinutes(
      method = method,
      utcMidnightMillis = utcMidnightMillis,
      timeZone = timeZone,
    )
    val ishaHours = if (ishaIntervalMinutes > 0) {
      maghribHours + (ishaIntervalMinutes / 60.0)
    } else {
      hourAngleHours(
        m0 = transitM,
        altitudeDeg = -method.ishaAngle,
        afterTransit = true,
        latitude = latitude,
        longitude = longitude,
        prevSolar = prevSolar,
        solar = solar,
        nextSolar = nextSolar,
      ) ?: (maghribHours + nightHours / 2.0)
    }

    val rawFajr = toRoundedLocalMillis(utcMidnightMillis, fajrHours, 0)
    val rawSunrise = toRoundedLocalMillis(utcMidnightMillis, sunriseHours, method.sunriseAdjustmentMin)
    val rawDhuhr = toRoundedLocalMillis(utcMidnightMillis, transitHours, method.dhuhrAdjustmentMin)
    val rawAsr = toRoundedLocalMillis(utcMidnightMillis, asrHours, method.asrAdjustmentMin)
    val rawMaghrib = toRoundedLocalMillis(utcMidnightMillis, maghribHours, method.maghribAdjustmentMin)
    val rawIsha = toRoundedLocalMillis(utcMidnightMillis, ishaHours, 0)

    val sunrise = maxOf(rawSunrise, rawFajr + 60_000L)
    val dhuhr = maxOf(rawDhuhr, sunrise + 60_000L)
    val maghrib = maxOf(rawMaghrib, dhuhr + 120_000L)
    val asr = if (rawAsr in (dhuhr + 1L) until maghrib) {
      rawAsr
    } else {
      (dhuhr + maghrib) / 2L
    }
    val isha = maxOf(rawIsha, maghrib + 60_000L)

    return RawPrayerInstants(
      fajr = rawFajr,
      sunrise = sunrise,
      dhuhr = dhuhr,
      asr = asr,
      maghrib = maghrib,
      isha = isha,
    )
  }

  private fun resolveIshaIntervalMinutes(
    method: PrayerCalculationMethod,
    utcMidnightMillis: Long,
    timeZone: TimeZone,
  ): Int {
    if (method.ishaIntervalMinutes <= 0) return 0
    if (method == PrayerCalculationMethod.UMM_AL_QURA || method == PrayerCalculationMethod.QATAR) {
      val hijriMonth = UmmAlQuraCalendarHelper.getHijriDate(
        epochMillis = utcMidnightMillis + 43_200_000L,
        timeZone = timeZone,
      ).month
      if (hijriMonth == 9) {
        return method.ishaIntervalMinutes + 30
      }
    }
    return method.ishaIntervalMinutes
  }

  private fun toRoundedLocalMillis(
    utcMidnightMillis: Long,
    utcHours: Double,
    methodOffsetMinutes: Int,
  ): Long {
    val rawMillis = utcMidnightMillis + (utcHours * 3_600_000.0).roundToLong()
    val roundedMinute = ((rawMillis + 30_000L) / 60_000L) * 60_000L
    return roundedMinute + methodOffsetMinutes * 60_000L
  }

  private fun julianDay(year: Int, month: Int, day: Int): Double {
    val y = if (month > 2) year else year - 1
    val m = if (month > 2) month else month + 12
    val a = floor(y / 100.0)
    val b = 2.0 - a + floor(a / 4.0)
    return floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + day + b - 1524.5
  }

  private fun solarCoordinates(jd: Double): SolarCoordinates {
    val t = (jd - 2451545.0) / 36525.0
    val l0 = unwindAngle(280.4664567 + 36000.76983 * t + 0.0003032 * t * t)
    val m = unwindAngle(357.52911 + 35999.05029 * t - 0.0001537 * t * t)
    val omega = unwindAngle(125.04 - 1934.136 * t)

    val mRad = degToRad(m)
    val eqCenter = (1.914602 - 0.004817 * t - 0.000014 * t * t) * sin(mRad) +
      (0.019993 - 0.000101 * t) * sin(2.0 * mRad) +
      0.000289 * sin(3.0 * mRad)

    val trueLongitude = unwindAngle(l0 + eqCenter)
    val apparentLongitude = unwindAngle(trueLongitude - 0.00569 - 0.00478 * sin(degToRad(omega)))

    val eps0 = 23.0 + (26.0 + ((21.448 - t * (46.8150 + t * (0.00059 - t * 0.001813))) / 60.0)) / 60.0
    val eps = eps0 + 0.00256 * cos(degToRad(omega))

    val epsRad = degToRad(eps)
    val appLonRad = degToRad(apparentLongitude)

    val declination = radToDeg(asin(sin(epsRad) * sin(appLonRad)))
    val rightAscension = unwindAngle(radToDeg(atan2(cos(epsRad) * sin(appLonRad), cos(appLonRad))))

    val sidereal0 = unwindAngle(
      280.46061837 +
        360.98564736629 * (jd - 2451545.0) +
        0.000387933 * t * t -
        (t * t * t) / 38710000.0,
    )
    val meanLunarLon = unwindAngle(218.3165 + 481267.8813 * t)
    val nutationLongitude = (-17.2 / 3600.0) * sin(degToRad(omega)) -
      (1.32 / 3600.0) * sin(2.0 * degToRad(l0)) -
      (0.23 / 3600.0) * sin(2.0 * degToRad(meanLunarLon)) +
      (0.21 / 3600.0) * sin(2.0 * degToRad(omega))
    val apparentSiderealTime = unwindAngle(sidereal0 + nutationLongitude * cos(epsRad))

    return SolarCoordinates(
      declination = declination,
      rightAscension = rightAscension,
      apparentSiderealTime = apparentSiderealTime,
    )
  }

  private fun refineTransitM(
    m0: Double,
    longitude: Double,
    prevSolar: SolarCoordinates,
    solar: SolarCoordinates,
    nextSolar: SolarCoordinates,
  ): Double {
    var m = m0
    repeat(2) {
      val theta = unwindAngle(solar.apparentSiderealTime + 360.985647 * m)
      val alpha = interpolateAngles(m, prevSolar.rightAscension, solar.rightAscension, nextSolar.rightAscension)
      val localHourAngle = limitAngle180(theta + longitude - alpha)
      m -= localHourAngle / 360.0
    }
    return m
  }

  private fun hourAngleHours(
    m0: Double,
    altitudeDeg: Double,
    afterTransit: Boolean,
    latitude: Double,
    longitude: Double,
    prevSolar: SolarCoordinates,
    solar: SolarCoordinates,
    nextSolar: SolarCoordinates,
  ): Double? {
    val latRad = degToRad(latitude)
    val declRad = degToRad(solar.declination)
    val cosH0 = (sin(degToRad(altitudeDeg)) - sin(latRad) * sin(declRad)) /
      (cos(latRad) * cos(declRad))
    if (cosH0 < -1.0 || cosH0 > 1.0) return null

    val h0 = radToDeg(acos(cosH0))
    var m = if (afterTransit) m0 + h0 / 360.0 else m0 - h0 / 360.0

    repeat(2) {
      val theta = unwindAngle(solar.apparentSiderealTime + 360.985647 * m)
      val alpha = interpolateAngles(m, prevSolar.rightAscension, solar.rightAscension, nextSolar.rightAscension)
      val delta = interpolateLinear(m, prevSolar.declination, solar.declination, nextSolar.declination)
      val localHourAngle = limitAngle180(theta + longitude - alpha)

      val dRad = degToRad(delta)
      val lhaRad = degToRad(localHourAngle)
      val currentAltitude = radToDeg(
        asin(sin(latRad) * sin(dRad) + cos(latRad) * cos(dRad) * cos(lhaRad)),
      )
      val denom = 360.0 * cos(dRad) * cos(latRad) * sin(lhaRad)
      if (abs(denom) > 1e-9) {
        val deltaM = (currentAltitude - altitudeDeg) / denom
        m += deltaM
      }
    }

    return 24.0 * m
  }

  private fun interpolateLinear(n: Double, y1: Double, y2: Double, y3: Double): Double {
    val a = y2 - y1
    val b = y3 - y2
    val c = b - a
    return y2 + (n / 2.0) * (a + b + n * c)
  }

  private fun interpolateAngles(n: Double, y1: Double, y2: Double, y3: Double): Double {
    val a = limitAngle180(y2 - y1)
    val b = limitAngle180(y3 - y2)
    val c = b - a
    return unwindAngle(y2 + (n / 2.0) * (a + b + n * c))
  }

  private fun unwindAngle(angle: Double): Double {
    val mod = angle % 360.0
    return if (mod < 0.0) mod + 360.0 else mod
  }

  private fun limitAngle180(angle: Double): Double {
    var a = unwindAngle(angle)
    if (a > 180.0) a -= 360.0
    return a
  }

  private fun degToRad(deg: Double): Double = deg * PI / 180.0

  private fun radToDeg(rad: Double): Double = rad * 180.0 / PI
}
