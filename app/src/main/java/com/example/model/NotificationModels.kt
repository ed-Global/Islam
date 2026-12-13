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
    scheduleHintAr = "إشعار عند دخول وقت الفجر والظهر والعصر والمغرب والعشاء",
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
) {
  fun isEnabled(type: NotificationType): Boolean = when (type) {
    NotificationType.PRE_PRAYER -> prePrayerEnabled
    NotificationType.ADHAN -> adhanEnabled
    NotificationType.AFTER_PRAYER -> afterPrayerEnabled
    NotificationType.MORNING_ADHKAR -> morningAdhkarEnabled
    NotificationType.EVENING_ADHKAR -> eveningAdhkarEnabled
    NotificationType.SLEEP_ADHKAR -> sleepAdhkarEnabled
    NotificationType.FRIDAY_KAHF -> fridayKahfEnabled
    NotificationType.FASTING -> fastingEnabled
  }

  fun withEnabled(type: NotificationType, enabled: Boolean): NotificationSettings = when (type) {
    NotificationType.PRE_PRAYER -> copy(prePrayerEnabled = enabled)
    NotificationType.ADHAN -> copy(adhanEnabled = enabled)
    NotificationType.AFTER_PRAYER -> copy(afterPrayerEnabled = enabled)
    NotificationType.MORNING_ADHKAR -> copy(morningAdhkarEnabled = enabled)
    NotificationType.EVENING_ADHKAR -> copy(eveningAdhkarEnabled = enabled)
    NotificationType.SLEEP_ADHKAR -> copy(sleepAdhkarEnabled = enabled)
    NotificationType.FRIDAY_KAHF -> copy(fridayKahfEnabled = enabled)
    NotificationType.FASTING -> copy(fastingEnabled = enabled)
  }

  val anyEnabled: Boolean
    get() = prePrayerEnabled ||
      adhanEnabled ||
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
)

@Immutable
data class OnboardingFlags(
  val hasShownWelcome: Boolean = false,
  val welcomeInstallTimeMillis: Long = 0L,
  val askedOsNotifPerm: Boolean = false,
  val askedOsLocationPerm: Boolean = false,
)
