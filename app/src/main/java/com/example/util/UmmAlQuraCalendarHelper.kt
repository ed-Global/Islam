package com.example.util

import android.annotation.SuppressLint
import android.icu.util.IslamicCalendar
import android.icu.util.ULocale
import android.os.Build
import java.time.Instant
import java.time.ZoneId
import java.time.chrono.HijrahChronology
import java.time.temporal.ChronoField
import java.util.Date
import java.util.TimeZone

data class HijriDayInfo(
  val year: Int,
  val month: Int,
  val day: Int,
  val monthNameAr: String,
)

object UmmAlQuraCalendarHelper {

  private val islamicMonths = listOf(
    "محرم",
    "صفر",
    "ربيع الأول",
    "ربيع الآخر",
    "جمادى الأولى",
    "جمادى الآخرة",
    "رجب",
    "شعبان",
    "رمضان",
    "شوال",
    "ذو القعدة",
    "ذو الحجة",
  )

  fun getHijriDate(epochMillis: Long, timeZone: TimeZone): HijriDayInfo {
    return try {
      val icuTimeZone = android.icu.util.TimeZone.getTimeZone(timeZone.id)
      val cal = IslamicCalendar(ULocale("ar-SA@calendar=islamic-umalqura"))
      cal.timeZone = icuTimeZone
      cal.time = Date(epochMillis)
      val year = cal.get(IslamicCalendar.YEAR)
      val month = cal.get(IslamicCalendar.MONTH) + 1
      val day = cal.get(IslamicCalendar.DAY_OF_MONTH)
      HijriDayInfo(
        year = year,
        month = month,
        day = day,
        monthNameAr = islamicMonths.getOrElse(month - 1) { "" },
      )
    } catch (_: Throwable) {
      // Fallback for JVM unit tests where android.icu is stubbed
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O || Build.VERSION.SDK_INT == 0) {
        fallbackHijrahDate(epochMillis, timeZone)
      } else {
        HijriDayInfo(year = 1448, month = 1, day = 1, monthNameAr = islamicMonths.first())
      }
    }
  }

  @SuppressLint("NewApi")
  private fun fallbackHijrahDate(epochMillis: Long, timeZone: TimeZone): HijriDayInfo {
    val localDate = Instant.ofEpochMilli(epochMillis)
      .atZone(ZoneId.of(timeZone.id))
      .toLocalDate()
    val hijrah = HijrahChronology.INSTANCE.date(localDate)
    val year = hijrah.get(ChronoField.YEAR_OF_ERA)
    val month = hijrah.get(ChronoField.MONTH_OF_YEAR)
    val day = hijrah.get(ChronoField.DAY_OF_MONTH)
    return HijriDayInfo(
      year = year,
      month = month,
      day = day,
      monthNameAr = islamicMonths.getOrElse(month - 1) { "" },
    )
  }
}
