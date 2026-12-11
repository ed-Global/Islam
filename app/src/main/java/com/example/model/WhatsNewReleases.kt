package com.example.model

import androidx.compose.runtime.Immutable

@Immutable
data class WhatsNewFeature(
  val title: String,
  val description: String,
)

@Immutable
data class WhatsNewRelease(
  val versionName: String,
  val headline: String,
  val features: List<WhatsNewFeature>,
)

/**
 * ملف موحّد لنصوص شاشة «ما الجديد».
 * لإضافة تحديث جديد لاحقًا، أضف إدخالًا جديدًا في [releases] بنفس قيمة versionName.
 */
object WhatsNewReleases {

  val releases: List<WhatsNewRelease> = listOf(
    WhatsNewRelease(
      versionName = "2.1.2",
      headline = "أهلاً بك في التحديث الجديد من أذكاري",
      features = listOf(
        WhatsNewFeature(
          title = "المصحف مع التفسير",
          description = "تلاوة القرآن الكريم بدون إنترنت مع التفسير الميسر عند الضغط على أي آية.",
        ),
        WhatsNewFeature(
          title = "أرقام الصفحات",
          description = "ترقيم صفحات مصحف المدينة (٦٠٤ صفحة) مع الانتقال السريع لأي صفحة.",
        ),
        WhatsNewFeature(
          title = "زر الآية التالية والسابقة",
          description = "تصفّح الآيات وتفسيرها تباعًا بالأزرار أو السحب الأفقي حتى بين السور.",
        ),
        WhatsNewFeature(
          title = "التواصل مع المطوّر",
          description = "زر مباشر عبر تليجرام للإبلاغ عن أي خطأ أو اقتراح ميزة جديدة.",
        ),
        WhatsNewFeature(
          title = "مشاركة التطبيق",
          description = "شارك تطبيق أذكاري مع عائلتك وأصدقائك بضغطة واحدة من الإعدادات.",
        ),
      ),
    ),
  )

  fun forVersion(versionName: String): WhatsNewRelease =
    releases.firstOrNull { it.versionName == versionName } ?: releases.first()
}
