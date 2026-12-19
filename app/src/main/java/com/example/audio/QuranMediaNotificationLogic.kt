package com.example.audio

import com.example.model.getStandardSurahVerseCount
import com.example.model.toArabicIndicDigits

/**
 * Pure-JVM helpers for building rich, consistent Quran media notification metadata,
 * subText (ayah progress + sleep timer), theme artwork color palettes, and launch routing.
 */
object QuranMediaNotificationLogic {

  const val ALBUM_TITLE_AR = "القرآن الكريم"
  const val SEEK_STEP_MS = 10_000L

  data class MediaMetadataFields(
    val title: String,
    val artist: String,
    val album: String,
    val subText: String,
    val durationMs: Long,
  )

  fun buildTitle(surahNameAr: String): String {
    val clean = surahNameAr.trim()
    return if (clean.isNotBlank()) "سورة $clean" else "تلاوة القرآن الكريم"
  }

  fun buildArtist(activeReciterName: String, fallbackReciterName: String = ""): String {
    return activeReciterName.trim()
      .ifBlank { fallbackReciterName.trim() }
      .ifBlank { "أذكاري" }
  }

  /**
   * Formats remaining sleep timer at 1-minute resolution for the notification subText.
   * Returns null when the sleep timer is not active.
   */
  fun formatSleepTimerSubTextAr(
    remainingSec: Int,
    untilSurahEnd: Boolean,
  ): String? {
    if (untilSurahEnd) return "إيقاف بعد السورة"
    if (remainingSec <= 0) return null
    val mins = (remainingSec + 59) / 60
    return "النوم بعد ${toArabicIndicDigits(mins)} د"
  }

  /**
   * Builds the concise Arabic subText shown on the media notification & Android 13+ player:
   * - Includes "الآية X من Y" from shared playback state when ayah is known
   * - Shows "البسملة" when reciting the pre-ayah-1 Basmalah window
   * - Appends sleep timer remaining (minute precision) when active
   */
  fun buildSubText(
    surahId: Int?,
    activeAyahId: Int?,
    isRecitingBasmalah: Boolean,
    sleepTimerRemainingSec: Int,
    sleepTimerUntilSurahEnd: Boolean,
    totalAyahsOverride: Int = 0,
  ): String {
    val totalAyahs = when {
      totalAyahsOverride > 0 -> totalAyahsOverride
      surahId != null && surahId in 1..114 -> getStandardSurahVerseCount(surahId)
      else -> 0
    }
    val parts = ArrayList<String>(3)
    when {
      isRecitingBasmalah && surahId != null && surahId != 1 && surahId != 9 -> {
        parts.add("البسملة")
        if (totalAyahs > 0) {
          parts.add("${toArabicIndicDigits(totalAyahs)} آية")
        }
      }
      activeAyahId != null && activeAyahId > 0 && totalAyahs > 0 -> {
        parts.add("الآية ${toArabicIndicDigits(activeAyahId)} من ${toArabicIndicDigits(totalAyahs)}")
      }
      activeAyahId != null && activeAyahId > 0 -> {
        parts.add("الآية ${toArabicIndicDigits(activeAyahId)}")
      }
      surahId != null && surahId in 1..114 && totalAyahs > 0 -> {
        parts.add("سورة ${toArabicIndicDigits(surahId)} • ${toArabicIndicDigits(totalAyahs)} آية")
      }
    }
    formatSleepTimerSubTextAr(sleepTimerRemainingSec, sleepTimerUntilSurahEnd)?.let {
      parts.add(it)
    }
    return parts.joinToString(" • ")
  }

  fun buildMetadataFields(
    surahId: Int?,
    surahNameAr: String,
    activeReciterName: String,
    fallbackReciterName: String,
    activeAyahId: Int?,
    isRecitingBasmalah: Boolean,
    sleepTimerRemainingSec: Int,
    sleepTimerUntilSurahEnd: Boolean,
    durationMs: Long,
    totalAyahsOverride: Int = 0,
  ): MediaMetadataFields {
    return MediaMetadataFields(
      title = buildTitle(surahNameAr),
      artist = buildArtist(activeReciterName, fallbackReciterName),
      album = ALBUM_TITLE_AR,
      subText = buildSubText(
        surahId = surahId,
        activeAyahId = activeAyahId,
        isRecitingBasmalah = isRecitingBasmalah,
        sleepTimerRemainingSec = sleepTimerRemainingSec,
        sleepTimerUntilSurahEnd = sleepTimerUntilSurahEnd,
        totalAyahsOverride = totalAyahsOverride,
      ),
      durationMs = durationMs.coerceAtLeast(0L),
    )
  }

  /**
   * Produces a stable cache key for the Surah cover bitmap.
   */
  fun artworkCacheKey(
    surahId: Int,
    surahNameAr: String,
    primaryColorArgb: Int,
    accentColorArgb: Int,
  ): String = "${surahId}_${surahNameAr}_${primaryColorArgb}_${accentColorArgb}"

  /**
   * Safe display text fallback when font/title inputs are blank.
   */
  fun safeArtworkTitle(surahNameAr: String): String {
    val clean = surahNameAr.trim()
    return if (clean.isNotBlank()) "سورة $clean" else ALBUM_TITLE_AR
  }
}
