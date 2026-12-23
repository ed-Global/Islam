package com.example.model

import androidx.compose.runtime.Immutable

enum class AppTab {
  HOME,
  MUSHAF,
  ADHKAR,
  SETTINGS,
}

enum class HomeSubScreen {
  NONE,
  PRAYER_TIMES,
  TASBEEH,
  TAHFEEZ,
  KHATMAH,
}

enum class AppThemeId(
  val id: String,
  val labelAr: String,
  val primaryHex: Long,
  val primaryDarkHex: Long,
  val accentHex: Long,
  val isAlwaysDark: Boolean = false,
) {
  ISLAMIC_GREEN("islamic_green", "أخضر إسلامي", 0xFF0B6B4A, 0xFF074D35, 0xFFD4AF37),
  EMERALD("emerald", "زمردي", 0xFF059669, 0xFF047857, 0xFFF59E0B),
  ROYAL_BLUE("royal_blue", "أزرق", 0xFF1D4ED8, 0xFF1E3A8A, 0xFF38BDF8),
  PURPLE("purple", "بنفسجي", 0xFF6D28D9, 0xFF4C1D95, 0xFFF472B6),
  GOLD("gold", "ذهبي", 0xFFB45309, 0xFF78350F, 0xFFFBBF24),
  ROSE("rose", "وردي", 0xFFBE185D, 0xFF831843, 0xFFFB7185),
  BROWN("brown", "بني", 0xFF6D4C41, 0xFF4E342E, 0xFFD7CCC8),
  AMOLED_DARK("amoled", "داكن ليلي", 0xFF10B981, 0xFF059669, 0xFFD4AF37, isAlwaysDark = true),
  ELEGANT_DARK("elegant_dark", "داكن أنيق", 0xFF7FB69E, 0xFF1E2128, 0xFF7FB69E, isAlwaysDark = true);

  companion object {
    fun fromId(id: String): AppThemeId = entries.firstOrNull { it.id == id } ?: ISLAMIC_GREEN
  }
}

enum class ThemeMode(val id: String, val labelAr: String) {
  LIGHT("light", "فاتح"),
  DARK("dark", "داكن"),
  AUTO("auto", "تلقائي");

  companion object {
    fun fromId(id: String): ThemeMode = entries.firstOrNull { it.id == id } ?: AUTO
  }
}

enum class DhikrFontChoice(val id: String, val labelAr: String) {
  AMIRI("amiri", "الرسم العثماني"),
  CAIRO("cairo", "Cairo");

  companion object {
    fun fromId(id: String): DhikrFontChoice = entries.firstOrNull { it.id == id } ?: AMIRI
  }
}

enum class HapticStrength(val id: String, val labelAr: String, val durationMs: Long, val amplitude: Int) {
  LIGHT("light", "خفيف", 18L, 70),
  MEDIUM("medium", "متوسط", 32L, 140),
  STRONG("strong", "قوي", 50L, 230);

  companion object {
    fun fromId(id: String): HapticStrength = entries.firstOrNull { it.id == id } ?: MEDIUM
  }
}

@Immutable
sealed class DhikrSegment {
  abstract val text: String

  @Immutable
  data class PlainText(override val text: String) : DhikrSegment()

  @Immutable
  data class QuranVerse(
    val surahId: Int,
    val fromAyah: Int,
    val toAyah: Int,
    val fullRange: Boolean,
    override val text: String,
  ) : DhikrSegment()
}

@Immutable
data class DhikrItem(
  val id: String,
  val text: String,
  val count: Int,
  val note: String? = null,
  val segments: List<DhikrSegment> = emptyList(),
)

@Immutable
data class DhikrInfo(
  val whenToSay: String? = null,
  val virtue: String? = null,
  val source: String? = null,
  val grading: String? = null,
  val note: String? = null,
)

@Immutable
data class DhikrInfoField(
  val label: String,
  val value: String,
)

@Immutable
data class AdhkarCategory(
  val id: String,
  val title: String,
  val subtitle: String,
  val items: List<DhikrItem>,
)

@Immutable
data class AppSettings(
  val themeId: AppThemeId = AppThemeId.ISLAMIC_GREEN,
  val themeMode: ThemeMode = ThemeMode.DARK,
  val dhikrFontSizeSp: Float = 26f,
  val dhikrFontChoice: DhikrFontChoice = DhikrFontChoice.AMIRI,
  val hapticEnabled: Boolean = true,
  val hapticStrength: HapticStrength = HapticStrength.MEDIUM,
  val soundEnabled: Boolean = false,
  val autoAdvance: Boolean = true,
  val showNote: Boolean = true,
  val showHijriDate: Boolean = true,
)

@Immutable
data class TasbeehPreset(
  val id: String,
  val text: String,
  val isCustom: Boolean = false,
)

val DefaultTasbeehPresets = listOf(
  TasbeehPreset("subhanallah", "سبحان الله"),
  TasbeehPreset("alhamdulillah", "الحمد لله"),
  TasbeehPreset("allahuakbar", "الله أكبر"),
  TasbeehPreset("lailaha", "لا إله إلا الله"),
  TasbeehPreset("astaghfirullah", "أستغفر الله"),
  TasbeehPreset("hawqala", "لا حول ولا قوة إلا بالله"),
  TasbeehPreset("salawat", "اللهم صل على نبينا محمد"),
  TasbeehPreset("custom", "ذكر مخصص", isCustom = true),
)

@Immutable
data class TasbeehState(
  val selectedPresetId: String = "subhanallah",
  val customText: String = "سبحان الله وبحمده",
  val target: Int = 33, // 0 means open (no limit)
  val sessionCount: Int = 0,
  val todayTotal: Int = 0,
  val lifetimeTotal: Long = 0L,
  val lastDate: String = "",
)

@Immutable
data class DailyAdhkarProgress(
  val date: String = "",
  // Map of dhikrId -> remaining count (if absent, defaults to item.count)
  val remainingByItem: Map<String, Int> = emptyMap(),
)

@Immutable
data class AfterPrayerCycleProgress(
  // Map of cycleKey ("yyyy-MM-dd:prayerId") -> Map of dhikrId -> remaining count
  val cyclesByKey: Map<String, Map<String, Int>> = emptyMap(),
)
