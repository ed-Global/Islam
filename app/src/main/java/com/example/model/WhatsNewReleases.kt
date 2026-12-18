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
      versionName = "2.4.1",
      headline = "تحديث مصدر التلاوات الصوتية وترتيب أشهر القراء أولًا",
      features = listOf(
        WhatsNewFeature(
          title = "اعتماد API حديث ومستقر (Quran.com v4)",
          description = "تم ربط المشغّل بـ Quran.com API v4 كمصدر أساسي بجانب MP3Quran v3 والتحقق من الروابط قبل التشغيل لضمان عمل التلاوات وتقليل الأعطال.",
        ),
        WhatsNewFeature(
          title = "أشهر القراء القدامى والجدد في المقدمة",
          description = "ترتيب قائمة القراء لعرض المشاهير من كبار القراء والجيل الجديد أولًا، مع إزالة التكرار المربك ودعم البحث السريع.",
        ),
        WhatsNewFeature(
          title = "تحويل احتياطي تلقائي عند تعذر الخادم",
          description = "في حال تعذر رابط أحد المصادر يتحول المشغّل تلقائيًا لمصدر بديل موثوق لنفس القارئ إن توفر.",
        ),
      ),
    ),
    WhatsNewRelease(
      versionName = "2.4.0",
      headline = "تلاوات القرآن الكريم بعدة قراء وجودات وحفظ أوفلاين",
      features = listOf(
        WhatsNewFeature(
          title = "مكتبة القراء والروايات من الإنترنت",
          description = "تصفّح وابحث في قائمة شاملة للمشايخ والروايات يتم جلبها ديناميكيًا، مع حفظ آخر قارئ مختار تلقائيًا.",
        ),
        WhatsNewFeature(
          title = "اختيار الجودة وتنزيل السور أوفلاين",
          description = "اختر الجودة المناسبة قبل الاستماع أو التنزيل، وأدر تنزيلاتك الصوتية بسهولة من تبويب «التنزيلات» في المصحف.",
        ),
        WhatsNewFeature(
          title = "وضع الحفظ (اقرأ ثم اسمع)",
          description = "اقرأ الآية أولًا خلال المهلة المحددة ثم استمع إليها بالتكرار المطلوب لتثبيت الحفظ، مع اعتماد مصحف ٦٠٤ صفحة في التحفيظ.",
        ),
      ),
    ),
    WhatsNewRelease(
      versionName = "2.3.0",
      headline = "تحفيظ القرآن والتنقل السريع بين السور",
      features = listOf(
        WhatsNewFeature(
          title = "ميزة تحفيظ القرآن الكريم",
          description = "أنشئ خطتك بالمدة (بالأشهر) أو بالورد اليومي (بالصفحات) مع ملخص فوري وجدول يومي وأيام راحة ومراجعة أسبوعية.",
        ),
        WhatsNewFeature(
          title = "التنقل السريع بين السور",
          description = "بدّل بين جميع السور الـ ١١٤ فورًا من داخل القارئ عبر الشريط السفلي أو نافذة البحث السريع عن السور.",
        ),
      ),
    ),
    WhatsNewRelease(
      versionName = "2.2.0",
      headline = "تصميم جديد متكامل وهوية بصرية هادئة ومريحة للعين",
      features = listOf(
        WhatsNewFeature(
          title = "مظهر أخضر داكن افتراضي ولمسات ذهبية",
          description = "نظام ألوان وأبعاد موحّد ببطاقات مستديرة وتباين مريح مع الإبقاء على كافة الثيمات والوضع الفاتح والداكن.",
        ),
        WhatsNewFeature(
          title = "الرئيسية الجديدة وبوابة الأذكار",
          description = "بطاقة الصلاة القادمة بعدّادها الحي، وشريط المواقيت ووصول سريع، وقسم مستقل للأذكار ببطاقات ملونة وبحث فوري.",
        ),
        WhatsNewFeature(
          title = "تطوير قارئ المصحف الشريف",
          description = "بطاقة تعريفية في أعلى السورة، وترقيم دائري ذهبي واضح للآيات، وشريط سفلي لرقم الصفحة واسم السورة.",
        ),
      ),
    ),
    WhatsNewRelease(
      versionName = "2.1.9",
      headline = "تعزيز الحماية وموثوقية النصوص وإصلاحات شاملة",
      features = listOf(
        WhatsNewFeature(
          title = "حماية النصوص القرآنية والأذكار",
          description = "تحقق تلقائي من سلامة نصوص المصحف والتفسير والأذكار المدمجة لضمان عدم العبث أو التعديل عليها داخل التطبيق.",
        ),
        WhatsNewFeature(
          title = "تأمين النسخ الاحتياطي والإشعارات",
          description = "توقيع رقمي لملفات النسخ الاحتياطي والتحقق من صحة الإشعارات والروابط الداخلية ضد أي تعديل أو تزوير.",
        ),
        WhatsNewFeature(
          title = "تحسين الاستقرار والأداء",
          description = "إصلاح تزامن تحميل التفسير، وتحسين دقة جلب الموقع على مختلف الأجهزة، وضبط تنسيق التواريخ والبحث.",
        ),
      ),
    ),
    WhatsNewRelease(
      versionName = "2.1.8",
      headline = "تحسين خيارات دقة الإشعارات",
      features = listOf(
        WhatsNewFeature(
          title = "خيار «تنبيه دقيق» اختياريًا من الإعدادات",
          description = "يعتمد التطبيق افتراضيًا على المنبهات العادية دون طلب أي إذن إضافي، ويمكنك تفعيل «تنبيه دقيق» اختياريًا من الإعدادات ← الإشعارات لوصول التنبيهات في وقتها بالضبط.",
        ),
      ),
    ),
    WhatsNewRelease(
      versionName = "2.1.7",
      headline = "إقامة الصلاة وتخصيص تنبيهات الصلوات",
      features = listOf(
        WhatsNewFeature(
          title = "مواقيت الإقامة والعدّاد الحي",
          description = "عرض وقت الإقامة لكل صلاة من الخمس، مع عدّاد حي من لحظة الأذان حتى الإقامة.",
        ),
        WhatsNewFeature(
          title = "تخصيص مدة الإقامة وإشعاراتها",
          description = "تحكم بمدة الإقامة من ٥ إلى ٦٠ دقيقة لكل صلاة، مع مفاتيح مستقلة لإشعار الأذان والإقامة لكل صلاة.",
        ),
        WhatsNewFeature(
          title = "تحسين نصوص إشعار الأذان",
          description = "تحديث نص إشعار الأذان لصيغة «حان الآن موعد أذان ...» ودعم صلاة الجمعة في المواقيت والإشعارات.",
        ),
      ),
    ),
    WhatsNewRelease(
      versionName = "2.1.6",
      headline = "معلومات الذكر بالضغط المطوّل",
      features = listOf(
        WhatsNewFeature(
          title = "نافذة معلومات الذكر",
          description = "اضغط مطولًا على أي ذكر لعرض نصه الكامل والقسم والعدد المطلوب والملاحظات، مع النسخ والمشاركة بسهولة.",
        ),
        WhatsNewFeature(
          title = "اهتزاز خفيف وتجربة مريحة",
          description = "استجابة لمسية لطيفة عند الضغط المطول حسب إعدادات الاهتزاز، مع تلميح لمرة واحدة فقط.",
        ),
      ),
    ),
    WhatsNewRelease(
      versionName = "2.1.5",
      headline = "تجدد أذكار بعد الصلاة مع كل صلاة وتحسينات شاملة",
      features = listOf(
        WhatsNewFeature(
          title = "دورة مستقلة لأذكار بعد الصلاة",
          description = "تتجدد أذكار ما بعد الصلاة تلقائيًا مع دخول كل صلاة (بما في ذلك اسم صلاة الجمعة)، وتبقى دورة العشاء نشطة بعد منتصف الليل حتى الفجر.",
        ),
        WhatsNewFeature(
          title = "تكرار المعوّذات حسب السنة",
          description = "قراءة الإخلاص والفلق والناس ٣ مرات بعد الفجر والمغرب، ومرة واحدة بعد الظهر والعصر والعشاء، مع حفظ كل إشعار لدورته.",
        ),
        WhatsNewFeature(
          title = "تحسينات الدقة واستقرار الواجهة",
          description = "تحديث تلقائي عند تغيّر الوقت أو المنطقة الزمنية، ودعم أدق لخطوط العرض العليا والشاشات الصغيرة.",
        ),
      ),
    ),
    WhatsNewRelease(
      versionName = "2.1.4",
      headline = "تحسينات الدقة واستقرار الإشعارات",
      features = listOf(
        WhatsNewFeature(
          title = "اختيار المدينة والموقع من الترحيب",
          description = "إعداد سريع لموقعك أو مدينتك من أول فتح لضبط مواقيت الصلاة بدقة.",
        ),
        WhatsNewFeature(
          title = "ثبات شاشة الترحيب بعد إعادة التثبيت",
          description = "ضمان ظهور خطوات الإعداد والأذونات بشكل صحيح عند التثبيت الجديد على جميع الأجهزة.",
        ),
        WhatsNewFeature(
          title = "جدولة أدق للتنبيهات",
          description = "دعم المنبهات الدقيقة وإعادة الجدولة التلقائية مع إشعار تجريبي للتأكد من عمل التنبيهات.",
        ),
        WhatsNewFeature(
          title = "المصحف مع التفسير وترقيم الصفحات",
          description = "قراءة القرآن الكريم بدون إنترنت مع التفسير الميسر وأرقام صفحات مصحف المدينة (٦٠٤ صفحة).",
        ),
      ),
    ),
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
