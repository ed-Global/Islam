package com.example.model

import androidx.compose.runtime.Immutable

enum class NotificationType(
  val id: String,
  val channelId: String,
  val channelNameAr: String,
  val channelDescAr: String,
  val titleAr: String,
  val scheduleHintAr: String,
  val isHighImportance: Boolean = false,
) {
  PRE_PRAYER(
    id = "pre_prayer",
    channelId = "azkari_pre_prayer",
    channelNameAr = "تذكير قبل الصلاة",
    channelDescAr = "تنبيه قبل أذان الصلوات الخمس بـ 10 دقائق",
    titleAr = "قبل الصلاة",
    scheduleHintAr = "تذكير قبل كل صلاة من الصلوات الخمس بـ 10 دقايق",
    isHighImportance = true,
  ),
  ADHAN(
    id = "adhan",
    channelId = "azkari_adhan",
    channelNameAr = "إشعار الأذان",
    channelDescAr = "إشعار عند دخول وقت كل صلاة من الصلوات الخمس",
    titleAr = "عند الأذان",
    scheduleHintAr = "إشعار عند دخول وقت الصلاة — تفعيل لكل صلاة",
    isHighImportance = true,
  ),
  IQAMA(
    id = "iqama",
    channelId = "azkari_iqama",
    channelNameAr = "إشعار الإقامة",
    channelDescAr = "إشعار عند دخول موعد إقامة الصلوات الخمس",
    titleAr = "عند الإقامة",
    scheduleHintAr = "إشعار عند موعد إقامة الصلاة بعد الأذان — تفعيل لكل صلاة",
    isHighImportance = true,
  ),
  AFTER_PRAYER(
    id = "after_prayer",
    channelId = "azkari_after_prayer",
    channelNameAr = "أذكار بعد الصلاة",
    channelDescAr = "تذكير بأذكار ما بعد الصلاة بعد الأذان بـ 10 دقائق",
    titleAr = "أذكار بعد الصلاة",
    scheduleHintAr = "بعد كل صلاة من الخمس بـ 10 دقايق • يفتح القسم مباشرة",
  ),
  MORNING_ADHKAR(
    id = "morning_adhkar",
    channelId = "azkari_morning_adhkar",
    channelNameAr = "أذكار الصباح",
    channelDescAr = "تذكير يومي بأذكار الصباح بعد الفجر بـ 30 دقيقة",
    titleAr = "أذكار الصباح",
    scheduleHintAr = "بعد صلاة الفجر بـ 30 دقيقة (وقبل الشروق)",
  ),
  EVENING_ADHKAR(
    id = "evening_adhkar",
    channelId = "azkari_evening_adhkar",
    channelNameAr = "أذكار المساء",
    channelDescAr = "تذكير يومي بأذكار المساء بعد العصر بـ 45 دقيقة",
    titleAr = "أذكار المساء",
    scheduleHintAr = "بعد صلاة العصر بـ 45 دقيقة",
  ),
  SLEEP_ADHKAR(
    id = "sleep_adhkar",
    channelId = "azkari_sleep_adhkar",
    channelNameAr = "أذكار النوم",
    channelDescAr = "تذكير يومي بأذكار النوم بعد العشاء بـ 45 دقيقة",
    titleAr = "أذكار النوم",
    scheduleHintAr = "بعد صلاة العشاء بـ 45 دقيقة",
  ),
  FRIDAY_KAHF(
    id = "friday_kahf",
    channelId = "azkari_friday_kahf",
    channelNameAr = "تذكير يوم الجمعة",
    channelDescAr = "تذكير بقراءة سورة الكهف والصلاة على النبي ﷺ يوم الجمعة",
    titleAr = "تذكير يوم الجمعة",
    scheduleHintAr = "يوم الجمعة بعد الفجر (سورة الكهف والصلاة على النبي ﷺ)",
  ),
  FASTING(
    id = "fasting",
    channelId = "azkari_fasting",
    channelNameAr = "تذكير بالصيام",
    channelDescAr = "تذكير بصيام الاثنين والخميس والأيام البيض",
    titleAr = "تذكير بالصيام",
    scheduleHintAr = "مساء الأحد والأربعاء ومساء 12 و13 و14 من كل شهر هجري",
  );

  companion object {
    fun fromId(id: String): NotificationType? = entries.firstOrNull { it.id == id }
  }
}

val DefaultObligatoryPrayerIds: Set<PrayerId> = setOf(
  PrayerId.FAJR,
  PrayerId.DHUHR,
  PrayerId.ASR,
  PrayerId.MAGHRIB,
  PrayerId.ISHA,
)

enum class NotificationSoundOption(
  val id: String,
  val labelAr: String,
  val descriptionAr: String,
) {
  DEFAULT(
    id = "default",
    labelAr = "نغمة النظام الافتراضية",
    descriptionAr = "صوت الإشعارات المعتاد في الهاتف",
  ),
  TAKBEER(
    id = "takbeer",
    labelAr = "تكبيرة (الله أكبر)",
    descriptionAr = "تكبيرة قصيرة عند دخول وقت الصلاة (~3 ثوانٍ)",
  ),
  ADHAN_SHORT(
    id = "adhan_short",
    labelAr = "بداية الأذان",
    descriptionAr = "أول مقطع من الأذان عند دخول وقت الصلاة (~15 ثانية)",
  );

  companion object {
    fun fromId(id: String?): NotificationSoundOption =
      entries.firstOrNull { it.id == id } ?: DEFAULT
  }
}

@Immutable
data class NotificationSettings(
  val prePrayerEnabled: Boolean = true,
  val adhanEnabled: Boolean = true,
  val afterPrayerEnabled: Boolean = true,
  val morningAdhkarEnabled: Boolean = true,
  val eveningAdhkarEnabled: Boolean = true,
  val sleepAdhkarEnabled: Boolean = true,
  val fridayKahfEnabled: Boolean = true,
  val fastingEnabled: Boolean = true,
  val hasPromptedNotificationPermissions: Boolean = false,
  val iqamaEnabled: Boolean = false,
  val adhanPrayers: Set<PrayerId> = DefaultObligatoryPrayerIds,
  val iqamaPrayers: Set<PrayerId> = emptySet(),
  val exactAlarmEnabled: Boolean = false,
  val exactAlarmUserDisabled: Boolean = false,
  val adhanSound: NotificationSoundOption = NotificationSoundOption.DEFAULT,
) {
  fun shouldUseExactAlarms(canScheduleExact: Boolean): Boolean =
    exactAlarmEnabled && canScheduleExact

  fun isAdhanEnabledFor(prayerId: PrayerId): Boolean =
    prayerId in DefaultObligatoryPrayerIds && adhanEnabled && prayerId in adhanPrayers

  fun isIqamaEnabledFor(prayerId: PrayerId): Boolean =
    prayerId in DefaultObligatoryPrayerIds && iqamaEnabled && prayerId in iqamaPrayers

  fun isEnabled(type: NotificationType): Boolean = when (type) {
    NotificationType.PRE_PRAYER -> prePrayerEnabled
    NotificationType.ADHAN -> adhanEnabled && adhanPrayers.any { it in DefaultObligatoryPrayerIds }
    NotificationType.IQAMA -> iqamaEnabled && iqamaPrayers.any { it in DefaultObligatoryPrayerIds }
    NotificationType.AFTER_PRAYER -> afterPrayerEnabled
    NotificationType.MORNING_ADHKAR -> morningAdhkarEnabled
    NotificationType.EVENING_ADHKAR -> eveningAdhkarEnabled
    NotificationType.SLEEP_ADHKAR -> sleepAdhkarEnabled
    NotificationType.FRIDAY_KAHF -> fridayKahfEnabled
    NotificationType.FASTING -> fastingEnabled
  }

  fun isEnabledFor(type: NotificationType, prayerId: PrayerId?): Boolean = when {
    type == NotificationType.ADHAN && prayerId != null -> isAdhanEnabledFor(prayerId)
    type == NotificationType.IQAMA && prayerId != null -> isIqamaEnabledFor(prayerId)
    else -> isEnabled(type)
  }

  fun withPrayerEnabled(
    type: NotificationType,
    prayerId: PrayerId,
    enabled: Boolean,
  ): NotificationSettings {
    if (prayerId !in DefaultObligatoryPrayerIds) return this
    return when (type) {
      NotificationType.ADHAN -> {
        val updated = if (enabled) adhanPrayers + prayerId else adhanPrayers - prayerId
        copy(
          adhanPrayers = updated,
          adhanEnabled = updated.isNotEmpty(),
        )
      }
      NotificationType.IQAMA -> {
        val updated = if (enabled) iqamaPrayers + prayerId else iqamaPrayers - prayerId
        copy(
          iqamaPrayers = updated,
          iqamaEnabled = updated.isNotEmpty(),
        )
      }
      else -> withEnabled(type, enabled)
    }
  }

  fun withEnabled(type: NotificationType, enabled: Boolean): NotificationSettings = when (type) {
    NotificationType.PRE_PRAYER -> copy(prePrayerEnabled = enabled)
    NotificationType.ADHAN -> {
      val updatedPrayers = if (enabled && adhanPrayers.isEmpty()) DefaultObligatoryPrayerIds else adhanPrayers
      copy(adhanEnabled = enabled, adhanPrayers = updatedPrayers)
    }
    NotificationType.IQAMA -> {
      val updatedPrayers = if (enabled && iqamaPrayers.isEmpty()) DefaultObligatoryPrayerIds else iqamaPrayers
      copy(iqamaEnabled = enabled, iqamaPrayers = updatedPrayers)
    }
    NotificationType.AFTER_PRAYER -> copy(afterPrayerEnabled = enabled)
    NotificationType.MORNING_ADHKAR -> copy(morningAdhkarEnabled = enabled)
    NotificationType.EVENING_ADHKAR -> copy(eveningAdhkarEnabled = enabled)
    NotificationType.SLEEP_ADHKAR -> copy(sleepAdhkarEnabled = enabled)
    NotificationType.FRIDAY_KAHF -> copy(fridayKahfEnabled = enabled)
    NotificationType.FASTING -> copy(fastingEnabled = enabled)
  }

  val anyEnabled: Boolean
    get() = prePrayerEnabled ||
      isEnabled(NotificationType.ADHAN) ||
      isEnabled(NotificationType.IQAMA) ||
      afterPrayerEnabled ||
      morningAdhkarEnabled ||
      eveningAdhkarEnabled ||
      sleepAdhkarEnabled ||
      fridayKahfEnabled ||
      fastingEnabled
}

@Immutable
data class ScheduledNotificationSpec(
  val requestCode: Int,
  val triggerAtMillis: Long,
  val type: NotificationType,
  val title: String,
  val body: String,
  val targetTab: String,
  val targetCategoryId: String?,
  val targetCycleKey: String? = null,
  val targetPrayerId: PrayerId? = null,
)

@Immutable
data class OnboardingFlags(
  val hasShownWelcome: Boolean = false,
  val welcomeInstallTimeMillis: Long = 0L,
  val askedOsNotifPerm: Boolean = false,
  val askedOsLocationPerm: Boolean = false,
)
