package com.example.util

import com.example.model.NotificationSettings
import com.example.model.NotificationType
import com.example.model.PrayerId
import com.example.model.PrayerSettings
import com.example.model.ScheduledNotificationSpec
import java.util.Calendar
import java.util.TimeZone

object NotificationPlanner {

  const val DAYS_TO_SCHEDULE = 7
  const val SLOTS_PER_DAY = 25
  const val BASE_REQUEST_CODE = 2000
  const val TOTAL_SLOTS = DAYS_TO_SCHEDULE * SLOTS_PER_DAY

  private val fivePrayers = listOf(
    PrayerId.FAJR,
    PrayerId.DHUHR,
    PrayerId.ASR,
    PrayerId.MAGHRIB,
    PrayerId.ISHA,
  )

  fun build7DaySchedule(
    prayerSettings: PrayerSettings,
    notificationSettings: NotificationSettings,
    nowMillis: Long = System.currentTimeMillis(),
    timeZone: TimeZone = prayerSettings.resolvedTimeZone(),
  ): List<ScheduledNotificationSpec> {
    if (!notificationSettings.anyEnabled) return emptyList()

    val baseCal = Calendar.getInstance(timeZone).apply {
      timeInMillis = nowMillis
      set(Calendar.HOUR_OF_DAY, 12)
      set(Calendar.MINUTE, 0)
      set(Calendar.SECOND, 0)
      set(Calendar.MILLISECOND, 0)
    }

    val results = mutableListOf<ScheduledNotificationSpec>()

    for (dayOffset in 0 until DAYS_TO_SCHEDULE) {
      val dayCal = (baseCal.clone() as Calendar).apply {
        add(Calendar.DAY_OF_MONTH, dayOffset)
      }
      val schedule = AdhanCalculator.calculateSchedule(
        settings = prayerSettings,
        nowMillis = dayCal.timeInMillis,
        timeZone = timeZone,
      )
      val byId = schedule.entries.associateBy { it.prayerId }
      val dayBaseCode = BASE_REQUEST_CODE + dayOffset * SLOTS_PER_DAY

      val fajrMillis = byId[PrayerId.FAJR]?.timeMillis
      val sunriseMillis = byId[PrayerId.SUNRISE]?.timeMillis
      val asrMillis = byId[PrayerId.ASR]?.timeMillis
      val maghribMillis = byId[PrayerId.MAGHRIB]?.timeMillis
      val ishaMillis = byId[PrayerId.ISHA]?.timeMillis

      val isFriday = dayCal.get(Calendar.DAY_OF_WEEK) == Calendar.FRIDAY

      // 1-4: Pre-prayer (-10m), Adhan (exact), After-prayer (+10m), and Iqama for the 5 prayers
      fivePrayers.forEachIndexed { prayerIndex, prayerId ->
        val entry = byId[prayerId] ?: return@forEachIndexed
        val prayerMillis = entry.timeMillis
        val prayerDisplayName = if (prayerId == PrayerId.DHUHR && isFriday) "الجمعة" else prayerId.labelAr

        if (notificationSettings.prePrayerEnabled) {
          val triggerAt = prayerMillis - 10 * 60_000L
          if (triggerAt > nowMillis + 2_000L) {
            results.add(
              ScheduledNotificationSpec(
                requestCode = dayBaseCode + prayerIndex,
                triggerAtMillis = triggerAt,
                type = NotificationType.PRE_PRAYER,
                title = "اقترب أذان $prayerDisplayName",
                body = "باقي 10 دقائق على أذان $prayerDisplayName",
                targetTab = "PRAYER_TIMES",
                targetCategoryId = null,
                targetPrayerId = prayerId,
              ),
            )
          }
        }

        if (notificationSettings.isAdhanEnabledFor(prayerId)) {
          if (prayerMillis > nowMillis + 2_000L) {
            results.add(
              ScheduledNotificationSpec(
                requestCode = dayBaseCode + 5 + prayerIndex,
                triggerAtMillis = prayerMillis,
                type = NotificationType.ADHAN,
                title = "أذان $prayerDisplayName",
                body = "حان الآن موعد أذان $prayerDisplayName",
                targetTab = "PRAYER_TIMES",
                targetCategoryId = null,
                targetPrayerId = prayerId,
              ),
            )
          }
        }

        if (notificationSettings.isIqamaEnabledFor(prayerId)) {
          val iqamaMillis = entry.iqamaTimeMillis
          if (iqamaMillis != null && iqamaMillis > nowMillis + 2_000L) {
            results.add(
              ScheduledNotificationSpec(
                requestCode = dayBaseCode + 20 + prayerIndex,
                triggerAtMillis = iqamaMillis,
                type = NotificationType.IQAMA,
                title = "إقامة صلاة $prayerDisplayName",
                body = "حان الآن موعد إقامة صلاة $prayerDisplayName",
                targetTab = "PRAYER_TIMES",
                targetCategoryId = null,
                targetPrayerId = prayerId,
              ),
            )
          }
        }

        if (notificationSettings.afterPrayerEnabled) {
          val triggerAt = prayerMillis + 10 * 60_000L
          if (triggerAt > nowMillis + 2_000L) {
            results.add(
              ScheduledNotificationSpec(
                requestCode = dayBaseCode + 10 + prayerIndex,
                triggerAtMillis = triggerAt,
                type = NotificationType.AFTER_PRAYER,
                title = "أذكار بعد صلاة $prayerDisplayName",
                body = "لا تنسَ أذكار ما بعد الصلاة المفروضة — اضغط للقراءة",
                targetTab = "HOME",
                targetCategoryId = "after_prayer",
                targetCycleKey = AfterPrayerCycleHelper.buildCycleKey(schedule.dateKey, prayerId),
                targetPrayerId = prayerId,
              ),
            )
          }
        }
      }

      // 4: Morning Adhkar: Fajr + 30 min, strictly before Sunrise
      if (notificationSettings.morningAdhkarEnabled && fajrMillis != null && sunriseMillis != null) {
        val morningTime = fajrMillis + 30 * 60_000L
        if (morningTime < sunriseMillis && morningTime > nowMillis + 2_000L) {
          results.add(
            ScheduledNotificationSpec(
              requestCode = dayBaseCode + 15,
              triggerAtMillis = morningTime,
              type = NotificationType.MORNING_ADHKAR,
              title = "أذكار الصباح",
              body = "أصبحنا وأصبح الملك لله — ابدأ يومك بأذكار الصباح",
              targetTab = "HOME",
              targetCategoryId = "morning",
            ),
          )
        }
      }

      // 5: Evening Adhkar: Asr + 45 min
      if (notificationSettings.eveningAdhkarEnabled && asrMillis != null) {
        val eveningTime = asrMillis + 45 * 60_000L
        if (eveningTime > nowMillis + 2_000L) {
          results.add(
            ScheduledNotificationSpec(
              requestCode = dayBaseCode + 16,
              triggerAtMillis = eveningTime,
              type = NotificationType.EVENING_ADHKAR,
              title = "أذكار المساء",
              body = "أمسينا وأمسى الملك لله — حان وقت أذكار المساء",
              targetTab = "HOME",
              targetCategoryId = "evening",
            ),
          )
        }
      }

      // 6: Sleep Adhkar: Isha + 45 min
      if (notificationSettings.sleepAdhkarEnabled && ishaMillis != null) {
        val sleepTime = ishaMillis + 45 * 60_000L
        if (sleepTime > nowMillis + 2_000L) {
          results.add(
            ScheduledNotificationSpec(
              requestCode = dayBaseCode + 17,
              triggerAtMillis = sleepTime,
              type = NotificationType.SLEEP_ADHKAR,
              title = "أذكار النوم",
              body = "باسمك ربي وضعت جنبي — حافظ على أذكار النوم",
              targetTab = "HOME",
              targetCategoryId = "sleep",
            ),
          )
        }
      }

      // 7: Friday after Fajr: Surah Al-Kahf & Salawat
      val dayOfWeek = dayCal.get(Calendar.DAY_OF_WEEK)
      if (notificationSettings.fridayKahfEnabled && dayOfWeek == Calendar.FRIDAY && fajrMillis != null) {
        val fridayTime = if (sunriseMillis != null) {
          maxOf(fajrMillis + 60 * 60_000L, sunriseMillis + 15 * 60_000L)
        } else {
          fajrMillis + 60 * 60_000L
        }
        if (fridayTime > nowMillis + 2_000L) {
          results.add(
            ScheduledNotificationSpec(
              requestCode = dayBaseCode + 18,
              triggerAtMillis = fridayTime,
              type = NotificationType.FRIDAY_KAHF,
              title = "جمعة مباركة",
              body = "تذكير يوم الجمعة: لا تنسَ قراءة سورة الكهف والإكثار من الصلاة على النبي ﷺ",
              targetTab = "HOME",
              targetCategoryId = null,
            ),
          )
        }
      }

      // 8: Fasting reminder: Sunday evening (before Mon), Wednesday evening (before Thu),
      // and Hijri 12/13/14 evenings (before White Days 13/14/15 via islamic-umalqura)
      if (notificationSettings.fastingEnabled && maghribMillis != null) {
        val isSunday = dayOfWeek == Calendar.SUNDAY
        val isWednesday = dayOfWeek == Calendar.WEDNESDAY
        val hijri = UmmAlQuraCalendarHelper.getHijriDate(dayCal.timeInMillis, timeZone)
        val isWhiteDayEve = hijri.day in 12..14

        if (isSunday || isWednesday || isWhiteDayEve) {
          val fastingTime = maghribMillis + 45 * 60_000L
          if (fastingTime > nowMillis + 2_000L) {
            val reasons = buildList {
              if (isSunday) add("صيام الاثنين غداً")
              if (isWednesday) add("صيام الخميس غداً")
              if (isWhiteDayEve) {
                add("صيام غد من الأيام البيض (${hijri.day + 1} ${hijri.monthNameAr})")
              }
            }
            val body = "تذكير بالصيام: ${reasons.joinToString(" • ")} — جدّد النية وتَسحَّر."
            results.add(
              ScheduledNotificationSpec(
                requestCode = dayBaseCode + 19,
                triggerAtMillis = fastingTime,
                type = NotificationType.FASTING,
                title = "تذكير بصيام التطوع",
                body = body,
                targetTab = "HOME",
                targetCategoryId = "hajj_fasting",
              ),
            )
          }
        }
      }
    }

    return results.sortedBy { it.triggerAtMillis }
  }
}
