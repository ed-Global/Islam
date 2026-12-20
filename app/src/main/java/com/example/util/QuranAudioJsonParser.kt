package com.example.util

import com.example.model.AudioQualityTier
import com.example.model.AyahTimingEntry
import com.example.model.DownloadedSurahAudio
import com.example.model.QuranReciterMoshaf
import com.example.model.ReciterAudioSource
import com.example.model.ResolvedAudioTrack
import com.example.model.toArabicIndicDigits
import java.util.Locale

object QuranAudioJsonParser {

  private val ALLOWED_EXACT_OR_SUFFIX_HOSTS = listOf(
    "quran.com",
    "qurancdn.com",
    "quran.foundation",
    "quranicaudio.com",
    "mp3quran.net",
    "alquran.cloud",
    "islamic.network",
    "everyayah.com",
  )

  private const val QURAN_FOUNDATION_VERSES_BASE = "https://verses.quran.foundation/"

  private val IPV4_REGEX = Regex("^\\d{1,3}(\\.\\d{1,3}){3}$")
  private val BITRATE_KEY_REGEX = Regex("^\\d{2,3}$")
  private val ARABIC_DIACRITICS_REGEX = Regex("[\\u0610-\\u061A\\u064B-\\u065F\\u0670\\u06D6-\\u06ED\\u0640]")
  private val NON_WORD_REGEX = Regex("[^\\p{L}\\p{N}]+")

  /**
   * Verified Islamic Network Surah-audio editions used ONLY as a safety allowlist
   * when the live CDN `by-surah/info.json` metadata cannot be fetched.
   */
  private val VERIFIED_ALQURAN_SURAH_EDITIONS: Map<String, List<Int>> = mapOf(
    "ar.alafasy" to listOf(128, 64),
    "ar.abdulbasitmurattal" to listOf(192, 64),
    "ar.abdulsamad" to listOf(64),
    "ar.abdurrahmaansudais" to listOf(192, 64),
    "ar.saoodshuraym" to listOf(64),
    "ar.mahermuaiqly" to listOf(128),
    "ar.husary" to listOf(128, 64),
    "ar.husarymujawwad" to listOf(128, 64),
    "ar.minshawi" to listOf(128),
    "ar.minshawimujawwad" to listOf(64),
    "ar.ahmedajamy" to listOf(128, 64),
    "ar.shaatree" to listOf(128, 64),
    "ar.hudhaify" to listOf(128, 64),
    "ar.muhammadayyoub" to listOf(128),
    "ar.muhammadjibreel" to listOf(128),
    "ar.hanirifai" to listOf(192, 64),
    "ar.abdullahbasfar" to listOf(192, 64, 32),
    "ar.ibrahimakhbar" to listOf(32),
    "ar.aymanswoaid" to listOf(64),
    "ar.parhizgar" to listOf(48),
  )

  data class QuranComAyahRecitationInfo(
    val id: Int,
    val arabicName: String,
    val englishName: String,
    val style: String,
    val canonicalKey: String,
    val styleBucket: String,
  )

  private data class FamousReciterProfile(
    val canonicalKey: String,
    val rank: Int,
    val badgeAr: String,
    val matchTokens: List<String>,
  )

  private val FAMOUS_RECITERS: List<FamousReciterProfile> = listOf(
    FamousReciterProfile("afasy", 1, "الأكثر شهرة", listOf("مشاري العفاسي", "مشاري راشد", "العفاسي", "mishari", "mishary", "afasy", "alafasy")),
    FamousReciterProfile("yasser_dosari", 2, "الأكثر شهرة", listOf("ياسر الدوسري", "yasser al dosari", "yasser dosari", "yasser_ad_dussary")),
    FamousReciterProfile("maher_muaiqly", 3, "الأكثر شهرة", listOf("ماهر المعيقلي", "المعيقلي", "maher al muaiqly", "maher al mueaqly", "muaiqly", "mueaqly")),
    FamousReciterProfile(
      "abdulbasit",
      4,
      "كبار القراء",
      listOf(
        "عبد الباسط عبد الصمد",
        "عبدالباسط عبدالصمد",
        "عبد الباسط عبدالصمد",
        "عبدالباسط عبد الصمد",
        "abdulbaset",
        "abdulbasit abdulsamad",
        "abdul basit abdul samad",
        "abdulsamad",
        "abdul samad",
      ),
    ),
    FamousReciterProfile("husary", 5, "كبار القراء", listOf("الحصري", "husary", "hussary", "hosari")),
    FamousReciterProfile("minshawi", 6, "كبار القراء", listOf("المنشاوي", "minshawi", "minshawy", "menshawi")),
    FamousReciterProfile("sudais", 7, "الأكثر شهرة", listOf("السديس", "sudais", "sudays")),
    FamousReciterProfile("shuraim", 8, "الأكثر شهرة", listOf("الشريم", "shuraim", "shuraym")),
    FamousReciterProfile("saad_ghamdi", 9, "الأكثر شهرة", listOf("سعد الغامدي", "saad al ghamdi", "saad ghamdi", "saad_al_ghamadi")),
    FamousReciterProfile("ahmed_ajamy", 10, "الأكثر شهرة", listOf("احمد العجمي", "احمد بن علي العجمي", "ahmed al ajmi", "ahmed ajamy", "ajamy")),
    FamousReciterProfile("nasser_qatami", 11, "الأكثر شهرة", listOf("ناصر القطامي", "nasser al qatami", "nasser qatami")),
    FamousReciterProfile("islam_sobhi", 12, "جيل جديد", listOf("اسلام صبحي", "islam sobhi")),
    FamousReciterProfile("hazza_balushi", 13, "جيل جديد", listOf("هزاع البلوشي", "hazza al balushi", "hazza balushi", "hazza")),
    FamousReciterProfile("luhaidan", 14, "الأكثر شهرة", listOf("محمد اللحيدان", "muhammad al luhaidan", "luhaidan", "luhaydan")),
    FamousReciterProfile("fares_abbad", 15, "الأكثر شهرة", listOf("فارس عباد", "fares abbad", "faris abbad")),
    FamousReciterProfile("idris_abkar", 16, "جيل جديد", listOf("ادريس ابكر", "idris abkar")),
    FamousReciterProfile("raad_kurdi", 17, "جيل جديد", listOf("رعد الكردي", "رعد محمد الكردي", "raad al kurdi", "raad kurdi")),
    FamousReciterProfile("khalid_jalil", 18, "جيل جديد", listOf("خالد الجليل", "khalid al jalil", "khalid jalil", "khalid jaleel")),
    FamousReciterProfile("bandar_baleela", 19, "الأكثر شهرة", listOf("بندر بليله", "بندر بليلة", "bandar baleela", "baleela", "balila")),
    FamousReciterProfile("juhany", 20, "الأكثر شهرة", listOf("عبد الله الجهني", "عبدالله الجهني", "عواد الجهني", "abdullah al juhany", "awad al juhany", "juhany")),
    FamousReciterProfile("shatri", 21, "الأكثر شهرة", listOf("ابو بكر الشاطري", "الشاطري", "shatri", "shaatree", "ash shatree")),
    FamousReciterProfile("ali_jaber", 22, "كبار القراء", listOf("علي جابر", "ali jaber", "ali jabir")),
    FamousReciterProfile("muhammad_ayyub", 23, "كبار القراء", listOf("محمد ايوب", "muhammad ayyub", "muhammad ayyoub")),
    FamousReciterProfile("mustafa_ismail", 24, "كبار القراء", listOf("مصطفي اسماعيل", "مصطفى إسماعيل", "mustafa ismail")),
    FamousReciterProfile("hudhaify", 25, "كبار القراء", listOf("الحذيفي", "hudhaify", "hudhayfi", "huthaify")),
    FamousReciterProfile("muhammad_rifat", 26, "كبار القراء", listOf("محمد رفعت", "muhammad rifat", "rifat", "refat")),
    FamousReciterProfile("abdullah_kamel", 27, "جيل جديد", listOf("عبد الله كامل", "عبدالله كامل", "abdullah kamel")),
    FamousReciterProfile("badr_turki", 28, "جيل جديد", listOf("بدر التركي", "badr al turki", "badr turki")),
    FamousReciterProfile("sherif_mostafa", 29, "جيل جديد", listOf("شريف مصطفي", "شريف مصطفى", "sherif mostafa", "sharif mustafa")),
    FamousReciterProfile("abdulrahman_mossad", 30, "جيل جديد", listOf("عبد الرحمن مسعد", "عبدالرحمن مسعد", "abdulrahman mossad", "abdul rahman musaad")),
    FamousReciterProfile("omar_hisham", 31, "جيل جديد", listOf("عمر هشام", "omar hisham")),
    FamousReciterProfile("wadee_yamani", 32, "جيل جديد", listOf("وديع اليمني", "wadee al yamani", "wadee yamani")),
    FamousReciterProfile("salah_bukhatir", 33, "الأكثر شهرة", listOf("صلاح بو خاطر", "صلاح بوخاطر", "bukhatir", "bu khatir")),
    FamousReciterProfile("muhammad_jibreel", 34, "كبار القراء", listOf("محمد جبريل", "muhammad jibreel", "muhammad jibril")),
    FamousReciterProfile("khalid_qahtani", 35, "الأكثر شهرة", listOf("خالد القحطاني", "khalid al qahtani", "khalid qahtani")),
    FamousReciterProfile("arkani", 36, "الأكثر شهرة", listOf("عبد الولي الاركاني", "عبدالولي الاركاني", "arkani")),
    FamousReciterProfile("basfar", 37, "كبار القراء", listOf("عبد الله بصفر", "عبدالله بصفر", "basfar")),
    FamousReciterProfile("hani_rifai", 38, "الأكثر شهرة", listOf("هاني الرفاعي", "hani ar rifai", "hani rifai")),
    FamousReciterProfile("tawfiq_sayegh", 39, "الأكثر شهرة", listOf("توفيق الصايغ", "tawfiq as sayegh", "sayegh")),
    FamousReciterProfile("yahya_hawwa", 40, "جيل جديد", listOf("يحيي حوي", "يحيى حوى", "yahya hawwa")),
    FamousReciterProfile("banna", 41, "كبار القراء", listOf("محمود علي البنا", "mahmoud ali al banna", "al banna")),
    FamousReciterProfile("tablawi", 42, "كبار القراء", listOf("الطبلاوي", "tablawi", "tablawy")),
    FamousReciterProfile("salah_budair", 43, "الأكثر شهرة", listOf("صلاح البدير", "salah budair", "salah al budair")),
    FamousReciterProfile("ahmad_nufais", 44, "جيل جديد", listOf("احمد النفيس", "ahmad al nufais", "ahmad nufais")),
    FamousReciterProfile("haitham_dokhin", 45, "جيل جديد", listOf("هيثم الدخين", "haitham al dokhin", "haitham dokhin", "dukhein")),
    FamousReciterProfile("mansour_salimi", 46, "جيل جديد", listOf("منصور السالمي", "mansour al salimi", "mansour salimi")),
    FamousReciterProfile("hassan_saleh", 47, "جيل جديد", listOf("حسن صالح", "hassan saleh")),
    FamousReciterProfile("abdulmohsen_qasim", 48, "الأكثر شهرة", listOf("عبد المحسن القاسم", "عبدالمحسن القاسم", "abdul mohsen al qasim")),
    FamousReciterProfile("abdullah_matroud", 49, "الأكثر شهرة", listOf("عبد الله المطرود", "عبدالله المطرود", "abdullah matroud")),
    FamousReciterProfile("khalifa_tunaiji", 50, "الأكثر شهرة", listOf("خليفه الطنيجي", "خليفة الطنيجي", "khalifa al tunaiji", "tunaiji")),
    FamousReciterProfile("sahl_yassin", 51, "", listOf("سهل ياسين", "sahl yassin")),
    FamousReciterProfile("zaki_daghistani", 52, "كبار القراء", listOf("زكي داغستاني", "zaki daghistani")),
    FamousReciterProfile("abdullah_khayat", 53, "كبار القراء", listOf("عبد الله خياط", "عبدالله خياط", "abdullah khayat")),
  )

  fun isAllowedAudioUrl(rawUrl: String): Boolean {
    val trimmed = rawUrl.trim()
    if (!trimmed.startsWith("https://", ignoreCase = true)) return false
    val afterScheme = trimmed.substring(8)
    val authority = afterScheme.substringBefore('/').substringBefore('?').substringBefore('#')
    if (authority.isBlank() || authority.contains('@')) return false
    val host = authority.substringBefore(':').lowercase(Locale.ROOT)
    if (host.isBlank() || host == "localhost" || host.startsWith("[") || IPV4_REGEX.matches(host)) {
      return false
    }
    return ALLOWED_EXACT_OR_SUFFIX_HOSTS.any { allowed ->
      host == allowed || host.endsWith(".$allowed")
    }
  }

  fun normalizeHttpsAudioUrl(rawUrl: String): String? {
    val trimmed = rawUrl.trim()
    if (trimmed.isEmpty()) return null
    val upgraded = when {
      trimmed.startsWith("//") -> "https:$trimmed"
      trimmed.startsWith("http://", ignoreCase = true) -> "https://" + trimmed.substring(7)
      else -> trimmed
    }
    return upgraded.takeIf { isAllowedAudioUrl(it) }
  }

  fun resolveQuranFoundationAyahUrl(rawUrl: String): String? {
    val trimmed = rawUrl.trim()
    if (trimmed.isEmpty()) return null
    val full = when {
      trimmed.startsWith("https://", ignoreCase = true) -> trimmed
      trimmed.startsWith("http://", ignoreCase = true) -> "https://" + trimmed.substring(7)
      trimmed.startsWith("//") -> "https:$trimmed"
      trimmed.startsWith("/") -> QURAN_FOUNDATION_VERSES_BASE.trimEnd('/') + trimmed
      else -> QURAN_FOUNDATION_VERSES_BASE + trimmed
    }
    return full.takeIf { isAllowedAudioUrl(it) }
  }

  fun parseQuranComChapterRecitersJson(rawJson: String): List<QuranReciterMoshaf> {
    if (rawJson.isBlank()) return emptyList()
    return try {
      val root = PureJson(rawJson).parseRoot() as? Map<*, *> ?: return emptyList()
      val recitersArray = (root["chapter_reciters"] as? List<*>)
        ?: (root["reciters"] as? List<*>)
        ?: return emptyList()
      val all114 = (1..114).toSet()
      val results = ArrayList<QuranReciterMoshaf>(recitersArray.size)

      for (entry in recitersArray) {
        val obj = entry as? Map<*, *> ?: continue
        val id = (obj["id"] as? Number)?.toInt() ?: continue
        if (id <= 0) continue

        val translatedObj = obj["translated_name"] as? Map<*, *>
        val translatedName = (translatedObj?.get("name") as? String)?.trim().orEmpty()
        val arabicNameField = (obj["arabic_name"] as? String)?.trim().orEmpty()
        val englishName = (obj["name"] as? String)?.trim()
          ?.ifBlank { (obj["reciter_name"] as? String)?.trim().orEmpty() }
          .orEmpty()
        val displayName = arabicNameField
          .ifBlank { translatedName }
          .ifBlank { englishName }
        if (displayName.isBlank()) continue

        val styleRaw = extractNamedValue(obj["style"])
        val qiratRaw = extractNamedValue(obj["qirat"])
        val riwayahName = formatQuranComStyleAndQiratAr(styleRaw, qiratRaw)
        val profile = matchFamousProfile(displayName, englishName)

        results.add(
          QuranReciterMoshaf(
            key = "qcom_$id",
            source = ReciterAudioSource.QURAN_COM,
            reciterName = displayName,
            englishName = englishName,
            riwayahName = riwayahName,
            availableSurahs = all114,
            availableBitratesKbps = listOf(128),
            hasMultiBitrateSupport = false,
            supportsDirectAyahFiles = false,
            quranComChapterReciterId = id,
            popularityRank = profile?.rank ?: Int.MAX_VALUE,
            badgeLabelAr = profile?.badgeAr.orEmpty(),
          ),
        )
      }
      results
    } catch (_: Exception) {
      emptyList()
    }
  }

  fun parseQuranComChapterAudioUrl(rawJson: String, surahId: Int? = null): String? {
    if (rawJson.isBlank()) return null
    return try {
      val root = PureJson(rawJson).parseRoot() as? Map<*, *> ?: return null
      val single = root["audio_file"] as? Map<*, *>
      if (single != null) {
        val rawUrl = (single["audio_url"] as? String)
          ?: (single["url"] as? String)
          ?: ""
        normalizeHttpsAudioUrl(rawUrl)?.let { return it }
      }
      val list = root["audio_files"] as? List<*>
      if (list != null) {
        val matching = if (surahId != null) {
          list.firstOrNull { item ->
            val map = item as? Map<*, *> ?: return@firstOrNull false
            (map["chapter_id"] as? Number)?.toInt() == surahId
          } ?: list.firstOrNull()
        } else {
          list.firstOrNull()
        }
        val map = matching as? Map<*, *>
        val rawUrl = (map?.get("audio_url") as? String)
          ?: (map?.get("url") as? String)
          ?: ""
        return normalizeHttpsAudioUrl(rawUrl)
      }
      null
    } catch (_: Exception) {
      null
    }
  }

  /**
   * Parses official source-provided ayah timestamps from Quran.com API v4
   * `GET /api/v4/chapter_recitations/{id}/{surahId}?segments=true`.
   * Only returns valid entries with `timestamp_to > timestamp_from`. Never estimates timestamps.
   */
  fun parseQuranComChapterSegmentsJson(rawJson: String, surahId: Int): List<AyahTimingEntry> {
    if (rawJson.isBlank() || surahId !in 1..114) return emptyList()
    return try {
      val root = PureJson(rawJson).parseRoot() as? Map<*, *> ?: return emptyList()
      val audioFile = root["audio_file"] as? Map<*, *> ?: return emptyList()
      val rawTimestamps = audioFile["timestamps"] as? List<*> ?: return emptyList()
      val out = ArrayList<AyahTimingEntry>(rawTimestamps.size)
      for (entry in rawTimestamps) {
        val obj = entry as? Map<*, *> ?: continue
        val verseKey = (obj["verse_key"] as? String)?.trim().orEmpty()
        val ayahId = verseKey.substringAfter(':', "").toIntOrNull() ?: continue
        if (ayahId <= 0) continue
        val start = (obj["timestamp_from"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: continue
        val end = (obj["timestamp_to"] as? Number)?.toLong() ?: continue
        if (end <= start) continue
        val wordSegments = ArrayList<com.example.model.WordTimingSegment>()
        val rawSegments = obj["segments"] as? List<*>
        if (rawSegments != null) {
          for (seg in rawSegments) {
            val arr = seg as? List<*> ?: continue
            if (arr.size < 3) continue
            val wordIdx = (arr[0] as? Number)?.toInt() ?: continue
            val segStart = (arr[1] as? Number)?.toLong()?.coerceAtLeast(0L) ?: continue
            val segEnd = (arr[2] as? Number)?.toLong() ?: continue
            if (wordIdx > 0 && segEnd > segStart) {
              wordSegments.add(
                com.example.model.WordTimingSegment(
                  wordIndex = wordIdx,
                  startMs = segStart,
                  endMs = segEnd,
                ),
              )
            }
          }
          wordSegments.sortBy { it.startMs }
        }
        out.add(
          AyahTimingEntry(
            surahId = surahId,
            ayahId = ayahId,
            startMs = start,
            endMs = end,
            wordSegments = wordSegments,
          ),
        )
      }
      out.sortedWith(compareBy<AyahTimingEntry> { it.ayahId }.thenBy { it.startMs })
    } catch (_: Exception) {
      emptyList()
    }
  }

  fun parseQuranComAyahRecitationsJson(rawJson: String): List<QuranComAyahRecitationInfo> {
    if (rawJson.isBlank()) return emptyList()
    return try {
      val root = PureJson(rawJson).parseRoot() as? Map<*, *> ?: return emptyList()
      val items = root["recitations"] as? List<*> ?: return emptyList()
      val out = ArrayList<QuranComAyahRecitationInfo>(items.size)
      for (entry in items) {
        val obj = entry as? Map<*, *> ?: continue
        val id = (obj["id"] as? Number)?.toInt() ?: continue
        if (id <= 0) continue
        val translatedObj = obj["translated_name"] as? Map<*, *>
        val arabicName = (translatedObj?.get("name") as? String)?.trim().orEmpty()
        val englishName = (obj["reciter_name"] as? String)?.trim().orEmpty()
        val style = extractNamedValue(obj["style"])
        val displayAr = arabicName.ifBlank { englishName }
        if (displayAr.isBlank()) continue
        val canonicalKey = canonicalIdentityKey(displayAr, englishName)
        val styleBucket = extractStyleBucket(formatQuranComStyleAndQiratAr(style, ""), displayAr)
        out.add(
          QuranComAyahRecitationInfo(
            id = id,
            arabicName = displayAr,
            englishName = englishName,
            style = style,
            canonicalKey = canonicalKey,
            styleBucket = styleBucket,
          ),
        )
      }
      out
    } catch (_: Exception) {
      emptyList()
    }
  }

  fun parseQuranComAyahAudioUrlsJson(rawJson: String): Map<Int, String> {
    if (rawJson.isBlank()) return emptyMap()
    return try {
      val root = PureJson(rawJson).parseRoot() as? Map<*, *> ?: return emptyMap()
      val files = root["audio_files"] as? List<*> ?: return emptyMap()
      val map = LinkedHashMap<Int, String>(files.size)
      for (entry in files) {
        val obj = entry as? Map<*, *> ?: continue
        val verseKey = (obj["verse_key"] as? String)?.trim().orEmpty()
        val ayahNum = verseKey.substringAfter(':', "").toIntOrNull() ?: continue
        val rawUrl = (obj["url"] as? String)?.trim().orEmpty()
        val resolved = resolveQuranFoundationAyahUrl(rawUrl) ?: continue
        if (ayahNum > 0) {
          map[ayahNum] = resolved
        }
      }
      map
    } catch (_: Exception) {
      emptyMap()
    }
  }

  private fun extractNamedValue(raw: Any?): String {
    return when (raw) {
      is String -> raw.trim()
      is Map<*, *> -> ((raw["name"] as? String) ?: (raw["language_name"] as? String) ?: "").trim()
      else -> ""
    }
  }

  private fun formatQuranComStyleAndQiratAr(styleRaw: String, qiratRaw: String): String {
    val styleLower = styleRaw.lowercase(Locale.ROOT)
    val qiratLower = qiratRaw.lowercase(Locale.ROOT)
    val qiratNorm = normalizeIdentityText(qiratRaw)
    val riwayahBase = when {
      qiratLower.contains("warsh") || qiratNorm.contains("ورش") -> "ورش عن نافع"
      qiratLower.contains("qaloon") || qiratLower.contains("qalun") || qiratNorm.contains("قالون") -> "قالون عن نافع"
      qiratLower.contains("douri") || qiratLower.contains("duri") || qiratNorm.contains("دوري") -> "الدوري عن أبي عمرو"
      qiratLower.contains("sousi") || qiratLower.contains("susi") || qiratNorm.contains("سوسي") -> "السوسي عن أبي عمرو"
      qiratLower.contains("shubah") || qiratLower.contains("shu'bah") || qiratNorm.contains("شعبه") -> "شعبة عن عاصم"
      qiratLower.contains("khalaf") || qiratNorm.contains("خلف") -> "خلف عن حمزة"
      qiratLower.contains("bazzi") || qiratNorm.contains("بزي") -> "البزي عن ابن كثير"
      qiratLower.contains("qunbul") || qiratNorm.contains("قنبل") -> "قنبل عن ابن كثير"
      qiratLower.contains("ruways") || qiratNorm.contains("رويس") -> "رويس عن يعقوب"
      qiratLower.contains("rawh") || qiratNorm.contains("روح") -> "روح عن يعقوب"
      qiratLower.contains("hisham") || qiratNorm.contains("هشام") -> "هشام عن ابن عامر"
      qiratLower.contains("dhakwan") || qiratNorm.contains("ذكوان") -> "ابن ذكوان عن ابن عامر"
      qiratLower.contains("khallad") || qiratNorm.contains("خلاد") -> "خلاد عن حمزة"
      qiratLower.contains("wardan") || qiratNorm.contains("وردان") -> "ابن وردان عن أبي جعفر"
      qiratLower.contains("jammaz") || qiratNorm.contains("جماز") -> "ابن جماز عن أبي جعفر"
      else -> "حفص عن عاصم"
    }
    return when {
      styleLower.contains("mujawwad") || styleRaw.contains("مجود") || styleRaw.contains("المجود") -> "$riwayahBase - مجود"
      styleLower.contains("muallim") || styleLower.contains("teacher") || styleRaw.contains("معلم") || styleRaw.contains("المعلم") ->
        "$riwayahBase - معلم"
      styleLower.contains("murattal") || styleRaw.contains("مرتل") || styleRaw.contains("المرتل") -> "$riwayahBase - مرتل"
      else -> riwayahBase
    }
  }

  fun parseMp3QuranRecitersJson(rawJson: String): List<QuranReciterMoshaf> {
    if (rawJson.isBlank()) return emptyList()
    return try {
      val root = PureJson(rawJson).parseRoot() as? Map<*, *> ?: return emptyList()
      val recitersArray = root["reciters"] as? List<*> ?: return emptyList()
      val results = ArrayList<QuranReciterMoshaf>(recitersArray.size * 2)

      for (entry in recitersArray) {
        val obj = entry as? Map<*, *> ?: continue
        val reciterName = (obj["name"] as? String)?.trim().orEmpty()
        if (reciterName.isBlank()) continue
        val moshafList = obj["moshaf"] as? List<*> ?: continue
        val profile = matchFamousProfile(reciterName, "")

        for (moshafAny in moshafList) {
          val moshaf = moshafAny as? Map<*, *> ?: continue
          val moshafId = (moshaf["id"] as? Number)?.toInt() ?: 0
          val rawServer = (moshaf["server"] as? String).orEmpty()
          val normalizedServer = normalizeHttpsAudioUrl(rawServer) ?: continue
          val serverWithSlash = if (normalizedServer.endsWith('/')) normalizedServer else "$normalizedServer/"

          val riwayahRaw = (moshaf["name"] as? String)?.trim().orEmpty()
          val riwayahName = riwayahRaw.ifBlank { "حفص عن عاصم" }

          val surahListRaw = (moshaf["surah_list"] as? String).orEmpty()
          val surahs = parseSurahListCsv(surahListRaw)
          if (surahs.isEmpty()) continue

          val keyId = if (moshafId > 0) "mp3q_$moshafId" else "mp3q_${serverWithSlash.hashCode().toUInt()}"
          results.add(
            QuranReciterMoshaf(
              key = keyId,
              source = ReciterAudioSource.MP3QURAN,
              reciterName = reciterName,
              riwayahName = riwayahName,
              moshafId = moshafId,
              serverUrl = serverWithSlash,
              availableSurahs = surahs,
              availableBitratesKbps = listOf(128),
              hasMultiBitrateSupport = false,
              supportsDirectAyahFiles = false,
              popularityRank = profile?.rank ?: Int.MAX_VALUE,
              badgeLabelAr = profile?.badgeAr.orEmpty(),
            ),
          )
        }
      }
      results
    } catch (_: Exception) {
      emptyList()
    }
  }

  fun parseSurahListCsv(raw: String): Set<Int> {
    if (raw.isBlank()) return emptySet()
    val out = LinkedHashSet<Int>(114)
    for (part in raw.split(',')) {
      val id = part.trim().toIntOrNull()
      if (id != null && id in 1..114) {
        out.add(id)
      }
    }
    return out
  }

  fun parseMp3QuranAyahTimingsJson(rawJson: String, surahId: Int): List<AyahTimingEntry> {
    if (rawJson.isBlank()) return emptyList()
    return try {
      val parsed = PureJson(rawJson).parseRoot()
      val items: List<*> = when (parsed) {
        is List<*> -> parsed
        is Map<*, *> -> (parsed["ayat"] as? List<*>) ?: (parsed["timings"] as? List<*>) ?: emptyList<Any>()
        else -> emptyList<Any>()
      }
      val entries = ArrayList<AyahTimingEntry>(items.size)
      for (item in items) {
        val obj = item as? Map<*, *> ?: continue
        val ayah = (obj["ayah"] as? Number)?.toInt() ?: continue
        if (ayah <= 0) continue
        val start = (obj["start_time"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: continue
        val end = (obj["end_time"] as? Number)?.toLong() ?: continue
        if (end <= start) continue
        entries.add(
          AyahTimingEntry(
            surahId = surahId,
            ayahId = ayah,
            startMs = start,
            endMs = end,
          ),
        )
      }
      entries.sortedWith(compareBy<AyahTimingEntry> { it.ayahId }.thenBy { it.startMs })
    } catch (_: Exception) {
      emptyList()
    }
  }

  fun parseCdnBitrateInfoJson(rawJson: String): Map<String, List<Int>> {
    if (rawJson.isBlank()) return emptyMap()
    return try {
      val root = PureJson(rawJson).parseRoot()
      val bitratesByEdition = LinkedHashMap<String, MutableSet<Int>>()

      fun addPair(edition: String, bitrate: Int) {
        if (edition.isBlank() || bitrate !in 16..320) return
        bitratesByEdition.getOrPut(edition.trim()) { LinkedHashSet() }.add(bitrate)
      }

      fun inspectArray(list: List<*>) {
        for (item in list) {
          val obj = item as? Map<*, *> ?: continue
          val identifier = (obj["identifier"] as? String)?.trim().orEmpty()
          if (identifier.isBlank()) continue
          val bitratesList = (obj["bitrates"] as? List<*>)
            ?: (obj["available_bitrates"] as? List<*>)
            ?: emptyList<Any>()
          for (brAny in bitratesList) {
            val br = when (brAny) {
              is Number -> brAny.toInt()
              is String -> brAny.trim().toIntOrNull()
              else -> null
            }
            if (br != null) addPair(identifier, br)
          }
          val singleBr = when (val rawBr = obj["bitrate"]) {
            is Number -> rawBr.toInt()
            is String -> rawBr.trim().toIntOrNull()
            else -> null
          }
          if (singleBr != null) addPair(identifier, singleBr)
        }
      }

      fun inspectNode(node: Any?) {
        when (node) {
          is List<*> -> inspectArray(node)
          is Map<*, *> -> {
            for ((kAny, vAny) in node) {
              val key = kAny?.toString()?.trim().orEmpty()
              when {
                BITRATE_KEY_REGEX.matches(key) && vAny is List<*> -> {
                  val br = key.toIntOrNull() ?: continue
                  for (edAny in vAny) {
                    if (edAny is String) addPair(edAny, br)
                  }
                }
                key.startsWith("ar.") && vAny is List<*> -> {
                  for (brAny in vAny) {
                    val br = when (brAny) {
                      is Number -> brAny.toInt()
                      is String -> brAny.trim().toIntOrNull()
                      else -> null
                    }
                    if (br != null) addPair(key, br)
                  }
                }
                vAny is List<*> -> inspectArray(vAny)
                vAny is Map<*, *> -> inspectNode(vAny)
              }
            }
          }
        }
      }

      inspectNode(root)
      bitratesByEdition.mapValues { (_, set) -> set.sortedDescending() }
    } catch (_: Exception) {
      emptyMap()
    }
  }

  fun parseAlQuranAudioEditionsJson(
    rawJson: String,
    surahBitratesByEdition: Map<String, List<Int>> = emptyMap(),
    ayahBitratesByEdition: Map<String, List<Int>> = emptyMap(),
  ): List<QuranReciterMoshaf> {
    if (rawJson.isBlank()) return emptyList()
    return try {
      val root = PureJson(rawJson).parseRoot() as? Map<*, *> ?: return emptyList()
      val dataList = root["data"] as? List<*> ?: return emptyList()
      val all114 = (1..114).toSet()
      val hasVerifiedSurahInfo = surahBitratesByEdition.isNotEmpty()
      val results = ArrayList<QuranReciterMoshaf>(dataList.size)

      for (item in dataList) {
        val obj = item as? Map<*, *> ?: continue
        val format = (obj["format"] as? String)?.trim().orEmpty()
        val language = (obj["language"] as? String)?.trim().orEmpty()
        val type = (obj["type"] as? String)?.trim().orEmpty()
        val identifier = (obj["identifier"] as? String)?.trim().orEmpty()
        if (format != "audio" || language != "ar" || identifier.isBlank()) continue
        if (type == "translation") continue

        // Strict verification: only include editions confirmed to actually provide full-Surah audio.
        // This prevents dozens of ayah-only editions from causing 404 errors on play.
        val verifiedSurahBitrates = if (hasVerifiedSurahInfo) {
          surahBitratesByEdition[identifier]
        } else {
          VERIFIED_ALQURAN_SURAH_EDITIONS[identifier]
        } ?: continue

        val effectiveBitrates = verifiedSurahBitrates
          .filter { it in 16..320 }
          .distinct()
          .sortedDescending()
        if (effectiveBitrates.isEmpty()) continue

        val rawName = (obj["name"] as? String)?.trim().orEmpty()
        val englishName = (obj["englishName"] as? String)?.trim().orEmpty()
        if (rawName.isBlank()) continue

        val isMujawwad = identifier.equals("ar.abdulsamad", ignoreCase = true) ||
          identifier.contains("mujawwad", ignoreCase = true) ||
          rawName.contains("مجود") ||
          rawName.contains("المجود")
        val isMuallim = identifier.contains("muallim", ignoreCase = true) ||
          rawName.contains("معلم") ||
          rawName.contains("المعلم")
        val riwayahLabel = when {
          isMujawwad -> "حفص عن عاصم - مجود"
          isMuallim -> "حفص عن عاصم - معلم"
          else -> "حفص عن عاصم - مرتل"
        }

        val profile = matchFamousProfile(rawName, englishName)
        val hasDirectAyah = ayahBitratesByEdition.isEmpty() || ayahBitratesByEdition.containsKey(identifier)

        results.add(
          QuranReciterMoshaf(
            key = "aqc_$identifier",
            source = ReciterAudioSource.ALQURAN_CLOUD,
            reciterName = rawName,
            englishName = englishName,
            riwayahName = riwayahLabel,
            editionIdentifier = identifier,
            availableSurahs = all114,
            availableBitratesKbps = effectiveBitrates,
            hasMultiBitrateSupport = effectiveBitrates.size > 1,
            supportsDirectAyahFiles = hasDirectAyah,
            popularityRank = profile?.rank ?: Int.MAX_VALUE,
            badgeLabelAr = profile?.badgeAr.orEmpty(),
          ),
        )
      }
      results
    } catch (_: Exception) {
      emptyList()
    }
  }

  fun mergeReciterCatalogs(
    mp3QuranReciters: List<QuranReciterMoshaf>,
    alQuranEditions: List<QuranReciterMoshaf>,
    quranComReciters: List<QuranReciterMoshaf> = emptyList(),
    quranComAyahRecitations: List<QuranComAyahRecitationInfo> = emptyList(),
  ): List<QuranReciterMoshaf> {
    // Merge duplicates of the exact same (reciter, style/riwayah) while preserving
    // fallback servers, multi-bitrate metadata, MP3Quran ayah timings, and Quran.com ayah IDs.
    val ayahByCanonicalAndStyle = LinkedHashMap<String, QuranComAyahRecitationInfo>()
    val ayahByCanonicalFallback = LinkedHashMap<String, QuranComAyahRecitationInfo>()
    for (rec in quranComAyahRecitations) {
      if (rec.canonicalKey.isNotBlank()) {
        ayahByCanonicalAndStyle.putIfAbsent("${rec.canonicalKey}|${rec.styleBucket}", rec)
        ayahByCanonicalFallback.putIfAbsent(rec.canonicalKey, rec)
      }
    }

    val deduped = LinkedHashMap<String, QuranReciterMoshaf>()

    fun mergeInto(candidate: QuranReciterMoshaf) {
      val canonical = canonicalIdentityKey(candidate.reciterName, candidate.englishName)
      val bucket = extractStyleBucket(candidate.riwayahName, candidate.reciterName)
      val mergeKey = if (canonical.isNotBlank()) "$canonical|$bucket" else candidate.key

      val existing = deduped[mergeKey]
      if (existing == null) {
        val ayahMatch = if (candidate.source == ReciterAudioSource.QURAN_COM && canonical.isNotBlank()) {
          ayahByCanonicalAndStyle["$canonical|$bucket"]
            ?: if (bucket == "hafs_murattal") ayahByCanonicalFallback[canonical] else null
        } else {
          null
        }
        deduped[mergeKey] = candidate.copy(
          quranComAyahRecitationId = if (candidate.quranComAyahRecitationId > 0) {
            candidate.quranComAyahRecitationId
          } else {
            ayahMatch?.id ?: 0
          },
          supportsDirectAyahFiles = candidate.supportsDirectAyahFiles || ayahMatch != null,
        )
        return
      }

      // Prefer QURAN_COM > ALQURAN_CLOUD > MP3QURAN, except keep whichever has fuller surah coverage
      val primary = choosePreferredReciter(existing, candidate)
      val secondary = if (primary === existing) candidate else existing

      val combinedSurahs = if (primary.availableSurahs.size >= secondary.availableSurahs.size) {
        primary.availableSurahs
      } else {
        secondary.availableSurahs
      }

      val bestAyahId = when {
        primary.quranComAyahRecitationId > 0 -> primary.quranComAyahRecitationId
        secondary.quranComAyahRecitationId > 0 -> secondary.quranComAyahRecitationId
        else -> ayahByCanonicalAndStyle["$canonical|$bucket"]?.id ?: 0
      }

      val mergedBitrates = (primary.availableBitratesKbps + secondary.availableBitratesKbps)
        .filter { it in 16..320 }
        .distinct()
        .sortedDescending()
        .ifEmpty { primary.availableBitratesKbps }

      val canUseSecondaryMp3 = secondary.availableSurahs.size >= 110 || primary.availableSurahs.size < 110
      val fallbackServer = when {
        primary.fallbackServerUrl.isNotBlank() -> primary.fallbackServerUrl
        canUseSecondaryMp3 && secondary.source == ReciterAudioSource.MP3QURAN && secondary.serverUrl.isNotBlank() -> secondary.serverUrl
        canUseSecondaryMp3 && secondary.fallbackServerUrl.isNotBlank() -> secondary.fallbackServerUrl
        else -> ""
      }

      val fallbackEdition = when {
        primary.fallbackEditionIdentifier.isNotBlank() -> primary.fallbackEditionIdentifier
        secondary.source == ReciterAudioSource.ALQURAN_CLOUD && secondary.editionIdentifier.isNotBlank() -> secondary.editionIdentifier
        secondary.fallbackEditionIdentifier.isNotBlank() -> secondary.fallbackEditionIdentifier
        else -> ""
      }

      val preferredArabicName = if (containsArabic(primary.reciterName)) {
        primary.reciterName
      } else if (containsArabic(secondary.reciterName)) {
        secondary.reciterName
      } else {
        primary.reciterName
      }

      val preferredEnglishName = primary.englishName.ifBlank { secondary.englishName }

      val mergedRank = minOf(primary.popularityRank, secondary.popularityRank)
      val mergedBadge = primary.badgeLabelAr.ifBlank { secondary.badgeLabelAr }
      val mergedMoshafId = when {
        primary.moshafId > 0 -> primary.moshafId
        canUseSecondaryMp3 && secondary.moshafId > 0 -> secondary.moshafId
        else -> 0
      }

      deduped[mergeKey] = primary.copy(
        reciterName = preferredArabicName,
        englishName = preferredEnglishName,
        moshafId = mergedMoshafId,
        availableSurahs = combinedSurahs,
        availableBitratesKbps = mergedBitrates,
        hasMultiBitrateSupport = mergedBitrates.size > 1,
        supportsDirectAyahFiles = primary.supportsDirectAyahFiles ||
          secondary.supportsDirectAyahFiles ||
          bestAyahId > 0,
        quranComAyahRecitationId = bestAyahId,
        popularityRank = mergedRank,
        badgeLabelAr = mergedBadge,
        fallbackServerUrl = fallbackServer,
        fallbackEditionIdentifier = fallbackEdition,
      )
    }

    // Feed highest-reliability source first
    for (r in quranComReciters) mergeInto(r)
    for (r in alQuranEditions) mergeInto(r)
    for (r in mp3QuranReciters) mergeInto(r)

    // Safety pass: remove any remaining literal duplicates sharing the exact normalized
    // display name + style/riwayah bucket (never merges distinct styles or riwayahs).
    val literalDeduped = LinkedHashMap<String, QuranReciterMoshaf>(deduped.size)
    for (item in deduped.values) {
      val normName = normalizeForDedup(item.reciterName)
        .ifBlank { normalizeForDedup(item.englishName) }
        .replace(" ", "")
      val bucket = extractStyleBucket(item.riwayahName, item.reciterName)
      val literalKey = if (normName.isNotBlank()) "$normName|$bucket" else item.key
      val prev = literalDeduped[literalKey]
      if (prev == null) {
        literalDeduped[literalKey] = item
      } else {
        val primary = choosePreferredReciter(prev, item)
        val secondary = if (primary === prev) item else prev
        val mergedBitrates = (primary.availableBitratesKbps + secondary.availableBitratesKbps)
          .filter { it in 16..320 }
          .distinct()
          .sortedDescending()
          .ifEmpty { primary.availableBitratesKbps }
        val canUseSecondaryMp3 = secondary.availableSurahs.size >= 110 || primary.availableSurahs.size < 110
        literalDeduped[literalKey] = primary.copy(
          moshafId = when {
            primary.moshafId > 0 -> primary.moshafId
            canUseSecondaryMp3 && secondary.moshafId > 0 -> secondary.moshafId
            else -> 0
          },
          availableBitratesKbps = mergedBitrates,
          hasMultiBitrateSupport = mergedBitrates.size > 1,
          popularityRank = minOf(primary.popularityRank, secondary.popularityRank),
          badgeLabelAr = primary.badgeLabelAr.ifBlank { secondary.badgeLabelAr },
          fallbackServerUrl = when {
            primary.fallbackServerUrl.isNotBlank() -> primary.fallbackServerUrl
            canUseSecondaryMp3 && secondary.source == ReciterAudioSource.MP3QURAN && secondary.serverUrl.isNotBlank() -> secondary.serverUrl
            canUseSecondaryMp3 && secondary.fallbackServerUrl.isNotBlank() -> secondary.fallbackServerUrl
            else -> ""
          },
          fallbackEditionIdentifier = when {
            primary.fallbackEditionIdentifier.isNotBlank() -> primary.fallbackEditionIdentifier
            secondary.source == ReciterAudioSource.ALQURAN_CLOUD && secondary.editionIdentifier.isNotBlank() -> secondary.editionIdentifier
            secondary.fallbackEditionIdentifier.isNotBlank() -> secondary.fallbackEditionIdentifier
            else -> ""
          },
          quranComAyahRecitationId = if (primary.quranComAyahRecitationId > 0) primary.quranComAyahRecitationId else secondary.quranComAyahRecitationId,
          supportsDirectAyahFiles = primary.supportsDirectAyahFiles || secondary.supportsDirectAyahFiles,
        )
      }
    }

    return literalDeduped.values.sortedWith(
      compareBy<QuranReciterMoshaf> { it.popularityRank }
        .thenBy { styleSortOrder(it.riwayahName) }
        .thenBy { it.source.ordinal }
        .thenBy { it.reciterName },
    )
  }

  private fun choosePreferredReciter(
    a: QuranReciterMoshaf,
    b: QuranReciterMoshaf,
  ): QuranReciterMoshaf {
    // If one has significantly fewer surahs (e.g., partial juz recording), prefer the complete one
    val aComplete = a.availableSurahs.size >= 110
    val bComplete = b.availableSurahs.size >= 110
    if (aComplete != bComplete) return if (aComplete) a else b
    if (a.availableSurahs.size != b.availableSurahs.size) {
      return if (a.availableSurahs.size > b.availableSurahs.size) a else b
    }
    return if (a.source.ordinal <= b.source.ordinal) a else b
  }

  private fun matchFamousProfile(arabicName: String, englishName: String): FamousReciterProfile? {
    val normAr = normalizeIdentityText(arabicName)
    val normEn = normalizeIdentityText(englishName)
    for (profile in FAMOUS_RECITERS) {
      for (token in profile.matchTokens) {
        val normTok = normalizeIdentityText(token)
        if (normTok.isBlank()) continue
        if ((normAr.isNotBlank() && normAr.contains(normTok)) ||
          (normEn.isNotBlank() && normEn.contains(normTok))
        ) {
          return profile
        }
      }
    }
    return null
  }

  fun canonicalIdentityKey(arabicName: String, englishName: String = ""): String {
    matchFamousProfile(arabicName, englishName)?.let { return it.canonicalKey }
    val norm = normalizeForDedup(arabicName).ifBlank { normalizeForDedup(englishName) }
    return norm.replace(" ", "")
  }

  private val PARENTHETICAL_REGEX = Regex("[\\(\\[（]([^\\)\\]）]*)[\\)\\]）]")
  private val STYLE_DESCRIPTOR_KEYWORDS = listOf(
    "مرتل", "مجود", "معلم", "تجويد", "ترتيل", "تعليم",
    "حفص", "ورش", "قالون", "دوري", "سوسي", "شعبه", "خلف", "بزي", "قنبل", "رويس", "روح",
    "روايه", "بروايه", "قصر", "توسط", "طريق", "مصحف", "كامل",
    "murattal", "mujawwad", "muallim", "teacher", "hafs", "warsh", "qaloon", "qalun",
  )
  private val DEDUP_STRIP_WORDS = setOf(
    "الشيخ", "شيخ", "القارئ", "القاري", "الامام", "امام",
    "د", "دكتور", "الدكتور", "الاستاذ", "استاذ", "الحافظ",
    "بن", "ابن",
    "sheikh", "shaykh", "shaikh", "imam", "qari", "dr",
  )

  private fun normalizeForDedup(raw: String): String {
    if (raw.isBlank()) return ""
    // Strip parenthetical descriptors that indicate style/riwayah rather than a different person
    var cleaned = PARENTHETICAL_REGEX.replace(raw) { match ->
      val insideNorm = normalizeIdentityText(match.groupValues[1])
      if (STYLE_DESCRIPTOR_KEYWORDS.any { insideNorm.contains(it) }) " " else " ${match.groupValues[1]} "
    }
    // Strip trailing "- مرتل" / "- مجود" / "- حفص عن عاصم" style suffixes in reciter names
    val dashParts = cleaned.split('-', '–', '—')
    if (dashParts.size > 1) {
      val tailNorm = normalizeIdentityText(dashParts.last())
      if (tailNorm.isNotBlank() && STYLE_DESCRIPTOR_KEYWORDS.any { tailNorm.contains(it) }) {
        cleaned = dashParts.dropLast(1).joinToString(" ")
      }
    }
    val base = normalizeIdentityText(cleaned)
    if (base.isBlank()) return ""
    val filteredTokens = base
      .split(' ')
      .filter { token -> token.isNotBlank() && token !in DEDUP_STRIP_WORDS }
      .map { token -> if (token == "ابي") "ابو" else token }
    if (filteredTokens.isEmpty()) return base
    return filteredTokens.joinToString(" ")
      .replace("عبدالرحمان", "عبدالرحمن")
      .replace("عبد الرحمان", "عبدالرحمن")
      .replace("عبد ", "عبد")
      .replace("ابو ", "ابو")
      .replace("بو ", "بو")
      .replace("ذو ", "ذو")
      .trim()
  }

  private fun normalizeIdentityText(raw: String): String {
    if (raw.isBlank()) return ""
    return raw
      .replace(ARABIC_DIACRITICS_REGEX, "")
      .replace('أ', 'ا')
      .replace('إ', 'ا')
      .replace('آ', 'ا')
      .replace('ى', 'ي')
      .replace('ة', 'ه')
      .replace('ؤ', 'و')
      .replace('ئ', 'ي')
      .lowercase(Locale.ROOT)
      .replace(NON_WORD_REGEX, " ")
      .trim()
  }

  private fun containsArabic(text: String): Boolean =
    text.any { it in '\u0600'..'\u06FF' }

  private fun extractStyleBucket(riwayahName: String, reciterName: String = ""): String {
    val normRiwayah = normalizeIdentityText(riwayahName)
    val normName = normalizeIdentityText(reciterName)
    fun detectCategory(text: String): String? = when {
      text.contains("ورش") -> "warsh"
      text.contains("قالون") -> "qaloon"
      text.contains("الدوري") || text.contains("دوري") -> "douri"
      text.contains("السوسي") || text.contains("سوسي") -> "sousi"
      text.contains("شعبه") -> "shubah"
      text.contains("خلف") -> "khalaf"
      text.contains("خلاد") -> "khallad"
      text.contains("البزي") || text.contains("بزي") -> "bazzi"
      text.contains("قنبل") -> "qunbul"
      text.contains("رويس") -> "ruways"
      text.contains("روح") -> "rawh"
      text.contains("هشام") -> "hisham"
      text.contains("ذكوان") -> "ibn_dhakwan"
      text.contains("وردان") -> "ibn_wardan"
      text.contains("جماز") -> "ibn_jammaz"
      text.contains("حارث") -> "abu_harith"
      text.contains("حفص") -> "hafs"
      else -> null
    }
    fun detectStyle(text: String): String? = when {
      text.contains("مجود") || text.contains("تجويد") || text.contains("mujawwad") -> "mujawwad"
      text.contains("معلم") || text.contains("تعليم") || text.contains("muallim") -> "muallim"
      text.contains("مرتل") || text.contains("murattal") -> "murattal"
      else -> null
    }
    val category = detectCategory(normRiwayah) ?: detectCategory(normName) ?: "hafs"
    val riwayahStyle = detectStyle(normRiwayah)
    val nameStyle = detectStyle(normName)
    // Prefer an explicit special style (مجود/معلم) in the reciter's own name over a default "مرتل"
    val style = when {
      riwayahStyle == "mujawwad" || riwayahStyle == "muallim" -> riwayahStyle
      nameStyle == "mujawwad" || nameStyle == "muallim" -> nameStyle
      riwayahStyle != null -> riwayahStyle
      nameStyle != null -> nameStyle
      else -> "murattal"
    }
    return "${category}_${style}"
  }

  private fun styleSortOrder(riwayahName: String): Int {
    val norm = riwayahName.trim()
    return when {
      norm.contains("مجود") || norm.contains("المجود") -> 1
      norm.contains("معلم") || norm.contains("المعلم") -> 2
      norm.contains("حفص") -> 0
      else -> 3
    }
  }

  fun extractRiwayahCategory(riwayahName: String): String {
    val normalized = riwayahName.trim()
    return when {
      normalized.contains("حفص") -> "حفص عن عاصم"
      normalized.contains("ورش") -> "ورش عن نافع"
      normalized.contains("قالون") -> "قالون عن نافع"
      normalized.contains("الدوري") -> "الدوري عن أبي عمرو"
      normalized.contains("السوسي") -> "السوسي عن أبي عمرو"
      normalized.contains("شعبة") -> "شعبة عن عاصم"
      normalized.contains("خلف") -> "خلف عن حمزة"
      normalized.contains("البزي") || normalized.contains("قنبل") -> "ابن كثير"
      else -> normalized.substringBefore('-').trim().ifBlank { "أخرى" }
    }
  }

  fun buildMp3QuranSurahUrl(serverUrl: String, surahId: Int): String? {
    val safeServer = normalizeHttpsAudioUrl(serverUrl) ?: return null
    val base = if (safeServer.endsWith('/')) safeServer else "$safeServer/"
    val padded = surahId.coerceIn(1, 114).toString().padStart(3, '0')
    val url = "$base$padded.mp3"
    return url.takeIf { isAllowedAudioUrl(it) }
  }

  fun buildAlQuranSurahUrl(editionIdentifier: String, surahId: Int, bitrateKbps: Int): String? {
    if (editionIdentifier.isBlank() || surahId !in 1..114 || bitrateKbps !in 16..320) return null
    val cleanId = editionIdentifier.trim()
    val url = "https://cdn.islamic.network/quran/audio-surah/$bitrateKbps/$cleanId/$surahId.mp3"
    return url.takeIf { isAllowedAudioUrl(it) }
  }

  fun buildAlQuranAyahUrl(editionIdentifier: String, globalAyahNumber: Int, bitrateKbps: Int): String? {
    if (editionIdentifier.isBlank() || globalAyahNumber !in 1..6236 || bitrateKbps !in 16..320) return null
    val cleanId = editionIdentifier.trim()
    val url = "https://cdn.islamic.network/quran/audio/$bitrateKbps/$cleanId/$globalAyahNumber.mp3"
    return url.takeIf { isAllowedAudioUrl(it) }
  }

  fun selectEffectiveBitrate(
    availableBitrates: List<Int>,
    requestedTier: AudioQualityTier,
  ): Pair<Int, String?> {
    val clean = availableBitrates.filter { it in 16..320 }.distinct().sortedDescending()
    if (clean.isEmpty()) {
      return 128 to if (requestedTier == AudioQualityTier.DATA_SAVER) {
        "الجودة الموّفرة للبيانات غير متوفرة من المصدر لهذا القارئ؛ يتم التشغيل بالجودة القياسية المتاحة."
      } else {
        null
      }
    }

    for (candidate in requestedTier.preferredBitrates) {
      if (candidate in clean) {
        val exactTopMatch = candidate == requestedTier.preferredBitrates.first()
        val alert = if (!exactTopMatch) {
          "الجودة المطلوبة (${toArabicIndicDigits(requestedTier.preferredBitrates.first())} kbps) غير متوفرة لهذا القارئ؛ يتم استخدام ${toArabicIndicDigits(candidate)} kbps."
        } else {
          null
        }
        return candidate to alert
      }
    }

    val fallbackBitrate = when (requestedTier) {
      AudioQualityTier.DATA_SAVER -> clean.minOrNull() ?: 128
      AudioQualityTier.HIGH -> clean.minByOrNull { kotlin.math.abs(it - 128) } ?: clean.first()
      AudioQualityTier.HIGHEST -> clean.maxOrNull() ?: 128
    }
    val alert = "الجودة المطلوبة (${requestedTier.shortLabelAr}) غير متوفرة لهذا القارئ؛ يتم استخدام المتاح (${toArabicIndicDigits(fallbackBitrate)} kbps)."
    return fallbackBitrate to alert
  }

  fun resolveAudioTrackForReciter(
    reciter: QuranReciterMoshaf,
    surahId: Int,
    requestedTier: AudioQualityTier,
    exactLocalPath: String? = null,
    anyOfflineDownload: DownloadedSurahAudio? = null,
    anyOfflinePath: String? = null,
    isNetworkAvailable: Boolean = true,
  ): ResolvedAudioTrack? {
    if (!exactLocalPath.isNullOrBlank()) {
      val exactBitrate = selectEffectiveBitrate(reciter.availableBitratesKbps, requestedTier).first
      return ResolvedAudioTrack(
        streamOrLocalPath = exactLocalPath,
        isLocalFile = true,
        effectiveQualityTier = requestedTier,
        effectiveBitrateKbps = exactBitrate,
        qualityFallbackAlert = null,
        qualityLabelAr = "محفوظ أوفلاين • ${requestedTier.shortLabelAr}",
      )
    }

    if (anyOfflineDownload != null && !anyOfflinePath.isNullOrBlank()) {
      val alert = if (anyOfflineDownload.qualityTier != requestedTier) {
        "تم تشغيل النسخة المحفوظة محليًا بجودة ${anyOfflineDownload.displayQualityAr()} (تختلف عن الجودة المختارة ${requestedTier.shortLabelAr})."
      } else {
        null
      }
      return ResolvedAudioTrack(
        streamOrLocalPath = anyOfflinePath,
        isLocalFile = true,
        effectiveQualityTier = anyOfflineDownload.qualityTier,
        effectiveBitrateKbps = anyOfflineDownload.bitrateKbps,
        qualityFallbackAlert = alert,
        qualityLabelAr = "أوفلاين • ${anyOfflineDownload.displayQualityAr()}",
      )
    }

    return when (reciter.source) {
      ReciterAudioSource.QURAN_COM -> {
        val fallbackUrl = reciter.fallbackServerUrl.takeIf { it.isNotBlank() }
          ?.let { buildMp3QuranSurahUrl(it, surahId) }
          ?: reciter.fallbackEditionIdentifier.takeIf { it.isNotBlank() }
            ?.let { buildAlQuranSurahUrl(it, surahId, 128) }
        if (fallbackUrl == null) return null
        val fallbackMsg = if (requestedTier == AudioQualityTier.DATA_SAVER) {
          "المصدر يوفّر جودة قياسية نقية (~١٢٨ kbps) لهذا القارئ."
        } else {
          null
        }
        ResolvedAudioTrack(
          streamOrLocalPath = fallbackUrl,
          isLocalFile = false,
          effectiveQualityTier = AudioQualityTier.HIGH,
          effectiveBitrateKbps = 128,
          qualityFallbackAlert = fallbackMsg,
          qualityLabelAr = "جودة عالية (~١٢٨ kbps)",
        )
      }

      ReciterAudioSource.MP3QURAN -> {
        val url = buildMp3QuranSurahUrl(reciter.serverUrl, surahId) ?: return null
        val fallbackMsg = when (requestedTier) {
          AudioQualityTier.DATA_SAVER ->
            "الجودة الموّفرة للبيانات غير متوفرة لهذا القارئ من المصدر؛ تم التشغيل بالجودة المتاحة (${reciter.riwayahName}). يمكنك اختيار قارئ يدعم الجودة المتعددة."
          AudioQualityTier.HIGHEST ->
            "هذا القارئ يوفّر بثًا بجودة قياسية واحدة من المصدر (~١٢٨ kbps)."
          AudioQualityTier.HIGH -> null
        }
        ResolvedAudioTrack(
          streamOrLocalPath = url,
          isLocalFile = false,
          effectiveQualityTier = AudioQualityTier.HIGH,
          effectiveBitrateKbps = 128,
          qualityFallbackAlert = fallbackMsg,
          qualityLabelAr = "جودة قياسية (~١٢٨ kbps)",
        )
      }

      ReciterAudioSource.ALQURAN_CLOUD -> {
        val (bitrate, fallbackMsg) = selectEffectiveBitrate(
          availableBitrates = reciter.availableBitratesKbps,
          requestedTier = requestedTier,
        )
        val url = buildAlQuranSurahUrl(reciter.editionIdentifier, surahId, bitrate) ?: return null
        val effectiveTier = when {
          bitrate <= 64 -> AudioQualityTier.DATA_SAVER
          bitrate >= 192 -> AudioQualityTier.HIGHEST
          else -> AudioQualityTier.HIGH
        }
        ResolvedAudioTrack(
          streamOrLocalPath = url,
          isLocalFile = false,
          effectiveQualityTier = effectiveTier,
          effectiveBitrateKbps = bitrate,
          qualityFallbackAlert = fallbackMsg,
          qualityLabelAr = "${effectiveTier.shortLabelAr} (${toArabicIndicDigits(bitrate)} kbps)",
        )
      }
    }
  }

  fun safeAudioFileName(
    reciterKey: String,
    surahId: Int,
    qualityTier: AudioQualityTier,
    bitrateKbps: Int,
  ): String {
    val cleanKey = reciterKey.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(48)
    val safeSurah = surahId.coerceIn(1, 114).toString().padStart(3, '0')
    val safeBitrate = bitrateKbps.coerceIn(16, 320)
    return "${cleanKey}_s${safeSurah}_${qualityTier.id}_${safeBitrate}.mp3"
  }

  fun encodeDownloadedAudiosJson(items: List<DownloadedSurahAudio>): String {
    val sb = StringBuilder(items.size * 180 + 16)
    sb.append('[')
    items.forEachIndexed { idx, item ->
      if (idx > 0) sb.append(',')
      sb.append('{')
      sb.append("\"id\":").append(quoteJson(item.id)).append(',')
      sb.append("\"reciterKey\":").append(quoteJson(item.reciterKey)).append(',')
      sb.append("\"reciterName\":").append(quoteJson(item.reciterName)).append(',')
      sb.append("\"riwayahName\":").append(quoteJson(item.riwayahName)).append(',')
      sb.append("\"surahId\":").append(item.surahId).append(',')
      sb.append("\"surahNameAr\":").append(quoteJson(item.surahNameAr)).append(',')
      sb.append("\"qualityTier\":").append(quoteJson(item.qualityTier.id)).append(',')
      sb.append("\"bitrateKbps\":").append(item.bitrateKbps).append(',')
      sb.append("\"fileName\":").append(quoteJson(item.fileName)).append(',')
      sb.append("\"fileSizeBytes\":").append(item.fileSizeBytes).append(',')
      sb.append("\"downloadedAtMillis\":").append(item.downloadedAtMillis)
      sb.append('}')
    }
    sb.append(']')
    return sb.toString()
  }

  fun decodeDownloadedAudiosJson(rawJson: String?): List<DownloadedSurahAudio> {
    if (rawJson.isNullOrBlank()) return emptyList()
    return try {
      val list = PureJson(rawJson).parseRoot() as? List<*> ?: return emptyList()
      list.mapNotNull { entry ->
        val obj = entry as? Map<*, *> ?: return@mapNotNull null
        val id = (obj["id"] as? String)?.trim().orEmpty()
        val reciterKey = (obj["reciterKey"] as? String)?.trim().orEmpty()
        val reciterName = (obj["reciterName"] as? String)?.trim().orEmpty()
        val riwayahName = (obj["riwayahName"] as? String)?.trim().orEmpty()
        val surahId = (obj["surahId"] as? Number)?.toInt() ?: -1
        val surahNameAr = (obj["surahNameAr"] as? String)?.trim().orEmpty()
        val qualityTier = AudioQualityTier.fromId(obj["qualityTier"] as? String)
        val bitrateKbps = (obj["bitrateKbps"] as? Number)?.toInt() ?: 128
        val fileName = (obj["fileName"] as? String)?.trim().orEmpty()
        val fileSizeBytes = (obj["fileSizeBytes"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L
        val downloadedAtMillis = (obj["downloadedAtMillis"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L
        if (
          id.isBlank() ||
          reciterKey.isBlank() ||
          reciterName.isBlank() ||
          surahId !in 1..114 ||
          fileName.isBlank() ||
          fileName.contains('/') ||
          fileName.contains('\\') ||
          fileName.contains("..")
        ) {
          return@mapNotNull null
        }
        DownloadedSurahAudio(
          id = id,
          reciterKey = reciterKey,
          reciterName = reciterName,
          riwayahName = riwayahName.ifBlank { "حفص عن عاصم" },
          surahId = surahId,
          surahNameAr = surahNameAr.ifBlank { "سورة ${toArabicIndicDigits(surahId)}" },
          qualityTier = qualityTier,
          bitrateKbps = bitrateKbps,
          fileName = fileName,
          fileSizeBytes = fileSizeBytes,
          downloadedAtMillis = downloadedAtMillis,
        )
      }
    } catch (_: Exception) {
      emptyList()
    }
  }

  fun formatFileSizeAr(bytes: Long): String {
    if (bytes <= 0L) return "٠ ك.ب"
    val kb = bytes / 1024.0
    if (kb < 1024.0) {
      return "${toArabicIndicDigits(kb.toInt().coerceAtLeast(1))} ك.ب"
    }
    val mb = bytes / (1024.0 * 1024.0)
    return String.format(Locale.US, "%.1f م.ب", mb)
  }

  fun formatDurationClock(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0L) / 1000L).toInt()
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
      String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
      String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
  }

  private fun quoteJson(value: String): String {
    val sb = StringBuilder(value.length + 2)
    sb.append('"')
    for (ch in value) {
      when (ch) {
        '"' -> sb.append("\\\"")
        '\\' -> sb.append("\\\\")
        '\n' -> sb.append("\\n")
        '\r' -> sb.append("\\r")
        '\t' -> sb.append("\\t")
        else -> if (ch.code < 0x20) {
          sb.append(String.format(Locale.US, "\\u%04x", ch.code))
        } else {
          sb.append(ch)
        }
      }
    }
    sb.append('"')
    return sb.toString()
  }

  private class PureJson(private val src: String) {
    private var idx = 0

    fun parseRoot(): Any? {
      val value = parseValue(0)
      skipWhitespace()
      return value
    }

    private fun skipWhitespace() {
      while (idx < src.length) {
        when (src[idx]) {
          ' ', '\n', '\r', '\t', '\uFEFF' -> idx++
          else -> return
        }
      }
    }

    private fun parseValue(depth: Int): Any? {
      if (depth > 32) throw IllegalArgumentException("Nested too deep")
      skipWhitespace()
      if (idx >= src.length) throw IllegalArgumentException("EOF")
      return when (src[idx]) {
        '{' -> parseObject(depth)
        '[' -> parseArray(depth)
        '"' -> parseString()
        't' -> {
          if (!src.startsWith("true", idx)) throw IllegalArgumentException("bool")
          idx += 4
          true
        }
        'f' -> {
          if (!src.startsWith("false", idx)) throw IllegalArgumentException("bool")
          idx += 5
          false
        }
        'n' -> {
          if (!src.startsWith("null", idx)) throw IllegalArgumentException("null")
          idx += 4
          null
        }
        '-', in '0'..'9' -> parseNumber()
        else -> throw IllegalArgumentException("Unexpected char at $idx")
      }
    }

    private fun parseObject(depth: Int): Map<String, Any?> {
      idx++ // '{'
      val map = LinkedHashMap<String, Any?>()
      skipWhitespace()
      if (idx < src.length && src[idx] == '}') {
        idx++
        return map
      }
      while (true) {
        skipWhitespace()
        if (idx >= src.length || src[idx] != '"') throw IllegalArgumentException("Key")
        val key = parseString()
        skipWhitespace()
        if (idx >= src.length || src[idx] != ':') throw IllegalArgumentException(":")
        idx++
        map[key] = parseValue(depth + 1)
        skipWhitespace()
        if (idx >= src.length) throw IllegalArgumentException("Unterminated object")
        when (src[idx]) {
          ',' -> idx++
          '}' -> {
            idx++
            return map
          }
          else -> throw IllegalArgumentException("Expected , or }")
        }
      }
    }

    private fun parseArray(depth: Int): List<Any?> {
      idx++ // '['
      val list = ArrayList<Any?>()
      skipWhitespace()
      if (idx < src.length && src[idx] == ']') {
        idx++
        return list
      }
      while (true) {
        list.add(parseValue(depth + 1))
        skipWhitespace()
        if (idx >= src.length) throw IllegalArgumentException("Unterminated array")
        when (src[idx]) {
          ',' -> idx++
          ']' -> {
            idx++
            return list
          }
          else -> throw IllegalArgumentException("Expected , or ]")
        }
      }
    }

    private fun parseString(): String {
      idx++ // '"'
      val start = idx
      while (idx < src.length) {
        val c = src[idx]
        if (c == '"') {
          val raw = src.substring(start, idx)
          idx++
          return raw
        }
        if (c == '\\') break
        idx++
      }
      idx = start
      val sb = StringBuilder()
      while (idx < src.length) {
        val c = src[idx++]
        when (c) {
          '"' -> return sb.toString()
          '\\' -> {
            if (idx >= src.length) throw IllegalArgumentException("Escape")
            when (val esc = src[idx++]) {
              '"' -> sb.append('"')
              '\\' -> sb.append('\\')
              '/' -> sb.append('/')
              'b' -> sb.append('\b')
              'f' -> sb.append('\u000C')
              'n' -> sb.append('\n')
              'r' -> sb.append('\r')
              't' -> sb.append('\t')
              'u' -> {
                if (idx + 4 > src.length) throw IllegalArgumentException("Unicode")
                sb.append(src.substring(idx, idx + 4).toInt(16).toChar())
                idx += 4
              }
              else -> sb.append(esc)
            }
          }
          else -> sb.append(c)
        }
      }
      throw IllegalArgumentException("Unterminated string")
    }

    private fun parseNumber(): Number {
      val start = idx
      var isFloat = false
      if (src[idx] == '-') idx++
      val digitStart = idx
      while (idx < src.length && src[idx] in '0'..'9') idx++
      if (idx == digitStart) throw IllegalArgumentException("Number")
      if (idx < src.length && src[idx] == '.') {
        isFloat = true
        idx++
        while (idx < src.length && src[idx] in '0'..'9') idx++
      }
      if (idx < src.length && (src[idx] == 'e' || src[idx] == 'E')) {
        isFloat = true
        idx++
        if (idx < src.length && (src[idx] == '+' || src[idx] == '-')) idx++
        while (idx < src.length && src[idx] in '0'..'9') idx++
      }
      val token = src.substring(start, idx)
      return if (isFloat) token.toDouble() else token.toLongOrNull() ?: token.toDouble()
    }
  }
}
