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
    labelAr = "علي بن أحمد ملا (الحرم المكي)",
    descriptionAr = "بداية الأذان والتكبيرة بجودة عالية نقية (~15 ثانية)",
  ),
  ADHAN_SHORT(
    id = "adhan_short",
    labelAr = "مشاري راشد العفاسي (الكويت)",
    descriptionAr = "بداية الأذان الشهيرة بصوت نقي (~19 ثانية)",
  ),
  ABDULBASIT(
    id = "abdulbasit_short",
    labelAr = "عبد الباسط عبد الصمد (مصر)",
    descriptionAr = "تكبيرة وبداية الأذان الخالدة بجودة نقية (~21 ثانية)",
  ),
  DEGHREERI(
    id = "deghreri_short",
    labelAr = "حمد الدغريري (السعودية)",
    descriptionAr = "بداية أذان حديثة وعذبة (~14 ثانية)",
  );

  companion object {
    fun fromId(id: String?): NotificationSoundOption =
      entries.firstOrNull { it.id == id } ?: DEFAULT
  }
}

enum class AdhanPlaybackMode(
  val id: String,
  val labelAr: String,
  val descriptionAr: String,
) {
  NOTIFICATION_ONLY(
    id = "notification",
    labelAr = "إشعار فقط",
    descriptionAr = "إشعار بنغمة قصيرة (افتراضي النظام أو تكبيرة أو بداية الأذان)",
  ),
  FULL_ADHAN_AUDIO(
    id = "full_audio",
    labelAr = "الأذان الكامل بالصوت",
    descriptionAr = "تشغيل صوت المؤذن المختار كاملًا في الخلفية مع زر إيقاف",
  );

  companion object {
    fun fromId(id: String?): AdhanPlaybackMode =
      entries.firstOrNull { it.id == id } ?: NOTIFICATION_ONLY
  }
}

@Immutable
data class AdhanMuezzin(
  val id: String,
  val nameAr: String,
  val locationAr: String,
  val approxBytes: Long,
  val downloadUrl: String,
)

object AdhanMuezzinCatalog {
  const val DEFAULT_ID = "ali_mulla"

  val muezzins: List<AdhanMuezzin> = listOf(
    AdhanMuezzin(
      id = "ali_mulla",
      nameAr = "علي بن أحمد ملا",
      locationAr = "الحرم المكي",
      approxBytes = 3_171_055L,
      downloadUrl = "https://raw.githubusercontent.com/Kiwifu/adhan-mp3/main/Ali_Ibn_Ahmad_Mala_HQ.mp3",
    ),
    AdhanMuezzin(
      id = "haram_madani",
      nameAr = "أذان الحرم المدني",
      locationAr = "المدينة المنورة",
      approxBytes = 379_784L,
      downloadUrl = "https://raw.githubusercontent.com/Kiwifu/adhan-mp3/main/Adhan_Al_Haram_Al_Madani_-_Al_Madinah_1_%28%D8%A3%D8%B0%D8%A7%D9%86_%D8%A7%D9%84%D8%AD%D8%B1%D9%85_%D8%A7%D9%84%D9%85%D8%AF%D9%86%D9%8A_-_%D8%A7%D9%84%D9%85%D8%AF%D9%8A%D9%86%D8%A9_%D8%A7%D9%84%D9%85%D9%86%D9%88%D8%B1%D8%A9%29.mp3",
    ),
    AdhanMuezzin(
      id = "mishary_alafasy",
      nameAr = "مشاري راشد العفاسي",
      locationAr = "الكويت",
      approxBytes = 2_062_113L,
      downloadUrl = "https://raw.githubusercontent.com/Kiwifu/adhan-mp3/main/Mishary_Rashid_Alafasy_2_-_Kuwait_%28%D9%85%D8%B4%D8%A7%D8%B1%D9%8A_%D8%B1%D8%A7%D8%B4%D8%AF_%D8%A7%D9%84%D8%B9%D9%81%D8%A7%D8%B3%D9%8A_-_%D8%A7%D9%84%D9%83%D9%88%D9%8A%D8%AA%29.mp3",
    ),
    AdhanMuezzin(
      id = "abdulbasit",
      nameAr = "عبد الباسط عبد الصمد",
      locationAr = "مصر",
      approxBytes = 4_495_998L,
      downloadUrl = "https://raw.githubusercontent.com/Kiwifu/adhan-mp3/main/Abdulbasit_Abdusamad_3_-_Egypt_%28%D8%B9%D8%A8%D8%AF_%D8%A7%D9%84%D8%A8%D8%A7%D8%B3%D8%B7_%D8%B9%D8%A8%D8%AF_%D8%A7%D9%84%D8%B5%D9%85%D8%AF_-_%D9%85%D8%B5%D8%B1%29.mp3",
    ),
    AdhanMuezzin(
      id = "nasser_qatami",
      nameAr = "ناصر القطامي",
      locationAr = "السعودية",
      approxBytes = 2_117_341L,
      downloadUrl = "https://raw.githubusercontent.com/Kiwifu/adhan-mp3/main/Nasser_Al_Qatami_1_-_Saudi_Arabia_%28%D9%86%D8%A7%D8%B5%D8%B1_%D8%A7%D9%84%D9%82%D8%B7%D8%A7%D9%85%D9%8A_-_%D8%A7%D9%84%D9%85%D9%85%D9%84%D9%83%D8%A9_%D8%A7%D9%84%D8%B9%D8%B1%D8%A8%D9%8A%D8%A9_%D8%A7%D9%84%D8%B3%D8%B9%D9%88%D8%AF%D9%8A%D8%A9%29.mp3",
    ),
    AdhanMuezzin(
      id = "muhammad_refaat",
      nameAr = "محمد رفعت",
      locationAr = "القاهرة",
      approxBytes = 411_318L,
      downloadUrl = "https://raw.githubusercontent.com/Kiwifu/adhan-mp3/main/Muhammad_Refaat_-_Cairo_%28%D9%85%D8%AD%D9%85%D8%AF_%D8%B1%D9%81%D8%B9%D8%AA_-_%D8%A7%D9%84%D9%82%D8%A7%D9%87%D8%B1%D8%A9%29.mp3",
    ),
    AdhanMuezzin(
      id = "minshawi",
      nameAr = "محمد صديق المنشاوي",
      locationAr = "مصر",
      approxBytes = 503_264L,
      downloadUrl = "https://raw.githubusercontent.com/Kiwifu/adhan-mp3/main/Mohamed_Siddiq_El-Minshawi_-_Egypt_1_%28%D9%85%D8%AD%D9%85%D8%AF_%D8%B5%D8%AF%D9%8A%D9%82_%D8%A7%D9%84%D9%85%D9%86%D8%B4%D8%A7%D9%88%D9%8A_-_%D9%85%D8%B5%D8%B1%29.mp3",
    ),
    AdhanMuezzin(
      id = "hussary",
      nameAr = "محمود خليل الحصري",
      locationAr = "القاهرة",
      approxBytes = 258_926L,
      downloadUrl = "https://raw.githubusercontent.com/Kiwifu/adhan-mp3/main/Mahmoud_Khalil_Al_Hussary_-_Cairo_%28%D9%85%D8%AD%D9%85%D9%88%D8%AF_%D8%AE%D9%84%D9%8A%D9%84_%D8%A7%D9%84%D8%AD%D8%B5%D8%B1%D9%8A_-_%D8%A7%D9%84%D9%82%D8%A7%D9%87%D8%B1%D8%A9%29.mp3",
    ),
    AdhanMuezzin(
      id = "ali_banna",
      nameAr = "محمود علي البنا",
      locationAr = "القاهرة",
      approxBytes = 335_954L,
      downloadUrl = "https://raw.githubusercontent.com/Kiwifu/adhan-mp3/main/Mahmoud_Ali_Al_Banna_-_Cairo_%28%D9%85%D8%AD%D9%85%D9%88%D8%AF_%D8%B9%D9%84%D9%8A_%D8%A7%D9%84%D8%A8%D9%86%D8%A7_-_%D8%A7%D9%84%D9%82%D8%A7%D9%87%D8%B1%D8%A9%29.mp3",
    ),
    AdhanMuezzin(
      id = "mustafa_ismail",
      nameAr = "مصطفى إسماعيل",
      locationAr = "مصر",
      approxBytes = 739_896L,
      downloadUrl = "https://raw.githubusercontent.com/Kiwifu/adhan-mp3/main/Mustafa_Ismail_-_Egypt_%28%D9%85%D8%B5%D8%B7%D9%81%D9%89_%D8%A5%D8%B3%D9%85%D8%A7%D8%B9%D9%8A%D9%84_-_%D9%85%D8%B5%D8%B1%29.mp3",
    ),
    AdhanMuezzin(
      id = "yasser_dosari",
      nameAr = "ياسر الدوسري",
      locationAr = "السعودية",
      approxBytes = 1_462_921L,
      downloadUrl = "https://raw.githubusercontent.com/Kiwifu/adhan-mp3/main/Yasser_Al-Dosari_-_Saudi_Arabia_%28%D9%8A%D8%A7%D8%B3%D8%B1_%D8%A7%D9%84%D8%AF%D9%88%D8%B3%D8%B1%D9%8A_-_%D8%A7%D9%84%D9%85%D9%85%D9%84%D9%83%D8%A9_%D8%A7%D9%84%D8%B9%D8%B1%D8%A8%D9%8A%D8%A9_%D8%A7%D9%84%D8%B3%D8%B9%D9%88%D8%AF%D9%8A%D8%A9%29.mp3",
    ),
    AdhanMuezzin(
      id = "al_aqsa",
      nameAr = "أذان المسجد الأقصى",
      locationAr = "القدس",
      approxBytes = 307_298L,
      downloadUrl = "https://raw.githubusercontent.com/Kiwifu/adhan-mp3/main/Adhan_Al_Aqsa_-_Jerusalem_%28%D8%A3%D8%B0%D8%A7%D9%86_%D8%A7%D9%84%D9%85%D8%B3%D8%AC%D8%AF_%D8%A7%D9%84%D8%A3%D9%82%D8%B5%D9%89_-_%D8%A7%D9%84%D9%82%D8%AF%D8%B3%29.mp3",
    ),
    AdhanMuezzin(
      id = "faruq_hadrawe",
      nameAr = "فاروق حضراوي",
      locationAr = "الحرم المكي",
      approxBytes = 559_496L,
      downloadUrl = "https://raw.githubusercontent.com/Kiwifu/adhan-mp3/main/Faruq_Abdul_Rahman_Hadrawe_-_Al_Haram_Al_Maki_%28%D9%81%D8%A7%D8%B1%D9%88%D9%82_%D8%B9%D8%A8%D8%AF%D8%A7%D9%84%D8%B1%D8%AD%D9%85%D9%86_%D8%AD%D8%B6%D8%B1%D8%A7%D9%88%D9%8A_-_%D8%A7%D9%84%D8%AD%D8%B1%D9%85_%D8%A7%D9%84%D9%85%D9%83%D9%8A%29.mp3",
    ),
    AdhanMuezzin(
      id = "nayf_fedah",
      nameAr = "نايف فداح",
      locationAr = "الحرم المكي",
      approxBytes = 421_256L,
      downloadUrl = "https://raw.githubusercontent.com/Kiwifu/adhan-mp3/main/Nayf_Fedah_-_Al_Haram_Al_Maki_%28%D9%86%D8%A7%D9%8A%D9%81_%D9%81%D8%AF%D8%A7%D8%AD_-_%D8%A7%D9%84%D8%AD%D8%B1%D9%85_%D8%A7%D9%84%D9%85%D9%83%D9%8A%29.mp3",
    ),
  )

  fun fromId(id: String?): AdhanMuezzin =
    muezzins.firstOrNull { it.id == id } ?: muezzins.first()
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
  val adhanPlaybackMode: AdhanPlaybackMode = AdhanPlaybackMode.NOTIFICATION_ONLY,
  val selectedMuezzinId: String = AdhanMuezzinCatalog.DEFAULT_ID,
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
  val hasShownAdhanFeaturePromptV216: Boolean = false,
)
