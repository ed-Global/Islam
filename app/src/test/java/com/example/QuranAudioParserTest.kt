package com.example

import com.example.model.AudioQualityTier
import com.example.model.DownloadedSurahAudio
import com.example.model.QuranReciterMoshaf
import com.example.model.ReciterAudioSource
import com.example.model.SurahRevelationType
import com.example.model.SurahSummary
import com.example.model.computeGlobalAyahNumber
import com.example.util.QuranAudioJsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuranAudioParserTest {

  @Test
  fun parseMp3QuranRecitersJson_normalizesHttpsAndFiltersBadHosts() {
    val json = """
      {
        "reciters": [
          {
            "id": 1,
            "name": "مشاري راشد العفاسي",
            "moshaf": [
              {
                "id": 101,
                "name": "حفص عن عاصم - مرتل",
                "server": "http://server8.mp3quran.net/afs/",
                "surah_list": "1,2,3,114"
              },
              {
                "id": 102,
                "name": "مصدر غير موثوق",
                "server": "https://evil.example.org/audio/",
                "surah_list": "1,2"
              }
            ]
          },
          {
            "id": 2,
            "name": "محمود خليل الحصري",
            "moshaf": [
              {
                "id": 201,
                "name": "ورش عن نافع",
                "server": "https://server13.mp3quran.net/husr/Rewayah-Warsh",
                "surah_list": "1, 18, 112, 999"
              }
            ]
          }
        ]
      }
    """.trimIndent()

    val parsed = QuranAudioJsonParser.parseMp3QuranRecitersJson(json)
    assertEquals(2, parsed.size)

    val afasy = parsed[0]
    assertEquals("mp3q_101", afasy.key)
    assertEquals(ReciterAudioSource.MP3QURAN, afasy.source)
    assertEquals("مشاري راشد العفاسي", afasy.reciterName)
    assertEquals("https://server8.mp3quran.net/afs/", afasy.serverUrl)
    assertEquals(setOf(1, 2, 3, 114), afasy.availableSurahs)
    assertTrue(afasy.supportsSurah(114))
    assertFalse(afasy.supportsSurah(4))

    val husary = parsed[1]
    assertEquals("https://server13.mp3quran.net/husr/Rewayah-Warsh/", husary.serverUrl)
    assertEquals(setOf(1, 18, 112), husary.availableSurahs)
  }

  @Test
  fun parseMp3QuranAyahTimingsJson_sortsAndDropsInvalidRanges() {
    val json = """
      [
        {"ayah": 3, "start_time": 12000, "end_time": 18500},
        {"ayah": 1, "start_time": 0, "end_time": 5400},
        {"ayah": 2, "start_time": 5400, "end_time": 12000},
        {"ayah": 4, "start_time": 20000, "end_time": 19000},
        {"ayah": 0, "start_time": 0, "end_time": 1000}
      ]
    """.trimIndent()

    val timings = QuranAudioJsonParser.parseMp3QuranAyahTimingsJson(json, surahId = 1)
    assertEquals(3, timings.size)
    assertEquals(listOf(1, 2, 3), timings.map { it.ayahId })
    assertEquals(0L, timings[0].startMs)
    assertEquals(18500L, timings[2].endMs)
  }

  @Test
  fun parseAlQuranAudioEditionsAndCdnBitrates_attachesBitratesAndFiltersNonAudioOrTranslation() {
    val cdnInfoJson = """
      {
        "192": ["ar.alafasy", "ar.husary"],
        "128": ["ar.alafasy", "ar.minshawi", "ar.husarymujawwad"],
        "64": ["ar.alafasy", "ar.husary", "ar.minshawi", "ar.husarymujawwad"]
      }
    """.trimIndent()
    val bitratesMap = QuranAudioJsonParser.parseCdnBitrateInfoJson(cdnInfoJson)
    assertEquals(listOf(192, 128, 64), bitratesMap["ar.alafasy"])
    assertEquals(listOf(192, 64), bitratesMap["ar.husary"])

    val editionsJson = """
      {
        "code": 200,
        "data": [
          {
            "identifier": "ar.alafasy",
            "language": "ar",
            "name": "مشاري العفاسي",
            "englishName": "Alafasy",
            "format": "audio",
            "type": "versebyverse"
          },
          {
            "identifier": "ar.husarymujawwad",
            "language": "ar",
            "name": "محمود خليل الحصري (المجود)",
            "englishName": "Husary Mujawwad",
            "format": "audio",
            "type": "versebyverse"
          },
          {
            "identifier": "en.walk",
            "language": "en",
            "name": "Ibrahim Walk",
            "englishName": "Ibrahim Walk",
            "format": "audio",
            "type": "translation"
          },
          {
            "identifier": "ar.muyassar",
            "language": "ar",
            "name": "تفسير الميسر",
            "englishName": "Muyassar",
            "format": "text",
            "type": "tafsir"
          }
        ]
      }
    """.trimIndent()

    val editions = QuranAudioJsonParser.parseAlQuranAudioEditionsJson(
      rawJson = editionsJson,
      surahBitratesByEdition = bitratesMap,
    )
    assertEquals(2, editions.size)
    assertEquals("aqc_ar.alafasy", editions[0].key)
    assertTrue(editions[0].hasMultiBitrateSupport)
    assertTrue(editions[0].supportsDirectAyahFiles)
    assertEquals(listOf(192, 128, 64), editions[0].availableBitratesKbps)
    assertEquals("حفص عن عاصم - مجود", editions[1].riwayahName)
  }

  @Test
  fun parseCdnBitrateInfoAndAlQuranEditions_handlesDataArrayAndExcludesAyahOnlyEditions() {
    val arrayInfoJson = """
      {
        "data": [
          {"identifier": "ar.alafasy", "bitrates": [128, 64]},
          {"identifier": "ar.husary", "bitrates": ["128", "64"]}
        ]
      }
    """.trimIndent()
    val parsedMap = QuranAudioJsonParser.parseCdnBitrateInfoJson(arrayInfoJson)
    assertEquals(listOf(128, 64), parsedMap["ar.alafasy"])
    assertEquals(listOf(128, 64), parsedMap["ar.husary"])

    val editionsJson = """
      {
        "code": 200,
        "data": [
          {
            "identifier": "ar.alafasy",
            "language": "ar",
            "name": "مشاري العفاسي",
            "englishName": "Alafasy",
            "format": "audio",
            "type": "versebyverse"
          },
          {
            "identifier": "ar.ayahonlybroken",
            "language": "ar",
            "name": "قارئ آيات فقط",
            "englishName": "AyahOnly",
            "format": "audio",
            "type": "versebyverse"
          }
        ]
      }
    """.trimIndent()

    val filtered = QuranAudioJsonParser.parseAlQuranAudioEditionsJson(
      rawJson = editionsJson,
      surahBitratesByEdition = parsedMap,
    )
    assertEquals(1, filtered.size)
    assertEquals("ar.alafasy", filtered.first().editionIdentifier)
  }

  @Test
  fun parseQuranComParsers_handlesChapterRecitersAudioUrlsAndAyahFiles() {
    val chaptersJson = """
      {
        "chapter_reciters": [
          {
            "id": 7,
            "name": "Mishari Rashid al-`Afasy",
            "arabic_name": "مشاري راشد العفاسي",
            "style": {"name": "Murattal"},
            "qirat": {"name": "Hafs"}
          },
          {
            "id": 92,
            "name": "Yasser Al-Dosari",
            "translated_name": {"name": "ياسر الدوسري", "language_name": "arabic"},
            "style": "Murattal"
          }
        ]
      }
    """.trimIndent()
    val parsedChapters = QuranAudioJsonParser.parseQuranComChapterRecitersJson(chaptersJson)
    assertEquals(2, parsedChapters.size)
    assertEquals("qcom_7", parsedChapters[0].key)
    assertEquals(ReciterAudioSource.QURAN_COM, parsedChapters[0].source)
    assertEquals("حفص عن عاصم - مرتل", parsedChapters[0].riwayahName)
    assertEquals("ياسر الدوسري", parsedChapters[1].reciterName)
    assertEquals("الأكثر شهرة", parsedChapters[1].badgeLabelAr)

    val singleAudioJson = """
      {"audio_file": {"chapter_id": 1, "audio_url": "//download.quranicaudio.com/qdc/mishari_al_afasy/murattal/1.mp3"}}
    """.trimIndent()
    assertEquals(
      "https://download.quranicaudio.com/qdc/mishari_al_afasy/murattal/1.mp3",
      QuranAudioJsonParser.parseQuranComChapterAudioUrl(singleAudioJson, surahId = 1),
    )

    val badHostJson = """
      {"audio_file": {"chapter_id": 1, "audio_url": "https://evil.example.net/1.mp3"}}
    """.trimIndent()
    assertNull(QuranAudioJsonParser.parseQuranComChapterAudioUrl(badHostJson, surahId = 1))

    val listAudioJson = """
      {"audio_files": [
        {"chapter_id": 2, "audio_url": "https://audio.qurancdn.com/afs/2.mp3"},
        {"chapter_id": 18, "audio_url": "https://audio.qurancdn.com/afs/18.mp3"}
      ]}
    """.trimIndent()
    assertEquals(
      "https://audio.qurancdn.com/afs/18.mp3",
      QuranAudioJsonParser.parseQuranComChapterAudioUrl(listAudioJson, surahId = 18),
    )

    val ayahAudioJson = """
      {"audio_files": [
        {"verse_key": "1:1", "url": "Alafasy/mp3/001001.mp3"},
        {"verse_key": "1:2", "url": "//verses.quran.foundation/Alafasy/mp3/001002.mp3"}
      ]}
    """.trimIndent()
    val ayahUrls = QuranAudioJsonParser.parseQuranComAyahAudioUrlsJson(ayahAudioJson)
    assertEquals("https://verses.quran.foundation/Alafasy/mp3/001001.mp3", ayahUrls[1])
    assertEquals("https://verses.quran.foundation/Alafasy/mp3/001002.mp3", ayahUrls[2])
  }

  @Test
  fun mergeReciterCatalogs_ranksFamousFirstDeduplicatesSafelyAndPreservesFallbacks() {
    val qcom = QuranAudioJsonParser.parseQuranComChapterRecitersJson(
      """
      {
        "reciters": [
          {"id": 7, "name": "Mishari Rashid al-Afasy", "arabic_name": "مشاري راشد العفاسي", "style": "Murattal"},
          {"id": 1, "name": "AbdulBaset AbdulSamad", "arabic_name": "عبد الباسط عبد الصمد", "style": "Mujawwad"}
        ]
      }
      """.trimIndent(),
    )
    val qcomAyahs = QuranAudioJsonParser.parseQuranComAyahRecitationsJson(
      """
      {
        "recitations": [
          {"id": 7, "reciter_name": "Mishari Rashid al-Afasy", "style": "Murattal", "translated_name": {"name": "مشاري العفاسي"}}
        ]
      }
      """.trimIndent(),
    )
    val mp3 = QuranAudioJsonParser.parseMp3QuranRecitersJson(
      """
      {
        "reciters": [
          {
            "id": 10, "name": "إبراهيم غير معروف",
            "moshaf": [{"id": 900, "name": "حفص عن عاصم - مرتل", "server": "https://server6.mp3quran.net/xyz/", "surah_list": "1,2,3"}]
          },
          {
            "id": 11, "name": "مشاري العفاسي",
            "moshaf": [{"id": 101, "name": "حفص عن عاصم - مرتل", "server": "https://server8.mp3quran.net/afs/", "surah_list": "${(1..114).joinToString(",")}"}]
          },
          {
            "id": 12, "name": "إسلام صبحي",
            "moshaf": [{"id": 505, "name": "حفص عن عاصم - مرتل", "server": "https://server14.mp3quran.net/islam/", "surah_list": "${(1..114).joinToString(",")}"}]
          },
          {
            "id": 13, "name": "سعد الغامدي",
            "moshaf": [{"id": 601, "name": "حفص عن عاصم - مرتل", "server": "https://server7.mp3quran.net/s_gmd/", "surah_list": "${(1..114).joinToString(",")}"}]
          },
          {
            "id": 14, "name": "خالد الغامدي",
            "moshaf": [{"id": 602, "name": "حفص عن عاصم - مرتل", "server": "https://server10.mp3quran.net/k_gmd/", "surah_list": "${(1..114).joinToString(",")}"}]
          }
        ]
      }
      """.trimIndent(),
    )

    val merged = QuranAudioJsonParser.mergeReciterCatalogs(
      mp3QuranReciters = mp3,
      alQuranEditions = emptyList(),
      quranComReciters = qcom,
      quranComAyahRecitations = qcomAyahs,
    )

    // Famous reciters MUST appear before obscure alphabetical ones
    assertEquals("مشاري راشد العفاسي", merged[0].reciterName)
    assertEquals(ReciterAudioSource.QURAN_COM, merged[0].source)
    assertEquals("https://server8.mp3quran.net/afs/", merged[0].fallbackServerUrl)
    assertEquals(101, merged[0].moshafId)
    assertEquals(7, merged[0].quranComAyahRecitationId)
    assertTrue(merged[0].supportsDirectAyahFiles)

    // AbdulBasit (rank 4) before Saad Al-Ghamdi (rank 9) before Islam Sobhi (rank 12)
    val abdulBasitIdx = merged.indexOfFirst { it.reciterName.contains("عبد الباسط") }
    val saadIdx = merged.indexOfFirst { it.reciterName == "سعد الغامدي" }
    val islamIdx = merged.indexOfFirst { it.reciterName == "إسلام صبحي" }
    val obscureIdx = merged.indexOfFirst { it.reciterName == "إبراهيم غير معروف" }
    assertTrue(abdulBasitIdx < saadIdx)
    assertTrue(saadIdx < islamIdx)
    assertTrue(islamIdx < obscureIdx)

    // Different reciters with the same surname ("سعد الغامدي" vs "خالد الغامدي") must NOT merge!
    assertEquals(1, merged.count { it.reciterName == "سعد الغامدي" })
    assertEquals(1, merged.count { it.reciterName == "خالد الغامدي" })
  }

  @Test
  fun isAllowedAudioUrl_enforcesHttpsAllowlist() {
    assertTrue(QuranAudioJsonParser.isAllowedAudioUrl("https://api.quran.com/api/v4/resources/chapter_reciters?language=ar"))
    assertTrue(QuranAudioJsonParser.isAllowedAudioUrl("https://download.quranicaudio.com/qdc/mishari_al_afasy/murattal/1.mp3"))
    assertTrue(QuranAudioJsonParser.isAllowedAudioUrl("https://audio.qurancdn.com/afs/001.mp3"))
    assertTrue(QuranAudioJsonParser.isAllowedAudioUrl("https://verses.quran.foundation/Alafasy/mp3/001001.mp3"))
    assertTrue(QuranAudioJsonParser.isAllowedAudioUrl("https://server8.mp3quran.net/afs/001.mp3"))
    assertTrue(QuranAudioJsonParser.isAllowedAudioUrl("https://cdn.islamic.network/quran/audio/128/ar.alafasy/1.mp3"))
    assertTrue(QuranAudioJsonParser.isAllowedAudioUrl("https://api.alquran.cloud/v1/edition/format/audio"))

    assertFalse(QuranAudioJsonParser.isAllowedAudioUrl("http://server8.mp3quran.net/afs/001.mp3"))
    assertFalse(QuranAudioJsonParser.isAllowedAudioUrl("http://download.quranicaudio.com/1.mp3"))
    assertFalse(QuranAudioJsonParser.isAllowedAudioUrl("https://localhost/001.mp3"))
    assertFalse(QuranAudioJsonParser.isAllowedAudioUrl("https://127.0.0.1/001.mp3"))
    assertFalse(QuranAudioJsonParser.isAllowedAudioUrl("https://mp3quran.net@evil.com/001.mp3"))
    assertFalse(QuranAudioJsonParser.isAllowedAudioUrl("https://attacker.com/quran.com/001.mp3"))
  }

  @Test
  fun selectEffectiveBitrateAndResolveTrack_handlesFallbackAndOfflineFiles() {
    val reciterMulti = QuranReciterMoshaf(
      key = "aqc_ar.husary",
      source = ReciterAudioSource.ALQURAN_CLOUD,
      reciterName = "محمود خليل الحصري",
      riwayahName = "حفص عن عاصم",
      editionIdentifier = "ar.husary",
      availableSurahs = (1..114).toSet(),
      availableBitratesKbps = listOf(128, 64),
      hasMultiBitrateSupport = true,
      supportsDirectAyahFiles = true,
    )

    // Requested HIGHEST (192 preferred) -> unavailable -> falls back to 128 with non-null alert
    val trackHighestFallback = QuranAudioJsonParser.resolveAudioTrackForReciter(
      reciter = reciterMulti,
      surahId = 1,
      requestedTier = AudioQualityTier.HIGHEST,
    )
    assertNotNull(trackHighestFallback)
    assertEquals(128, trackHighestFallback!!.effectiveBitrateKbps)
    assertNotNull(trackHighestFallback.qualityFallbackAlert)
    assertEquals(
      "https://cdn.islamic.network/quran/audio-surah/128/ar.husary/1.mp3",
      trackHighestFallback.streamOrLocalPath,
    )

    // Exact tier HIGH -> 128 without alert
    val trackExactHigh = QuranAudioJsonParser.resolveAudioTrackForReciter(
      reciter = reciterMulti,
      surahId = 1,
      requestedTier = AudioQualityTier.HIGH,
    )
    assertNotNull(trackExactHigh)
    assertEquals(128, trackExactHigh!!.effectiveBitrateKbps)
    assertNull(trackExactHigh.qualityFallbackAlert)

    // Offline fallback when network is unavailable
    val savedItem = DownloadedSurahAudio(
      id = "dl_1",
      reciterKey = "aqc_ar.husary",
      reciterName = "محمود خليل الحصري",
      riwayahName = "حفص عن عاصم",
      surahId = 1,
      surahNameAr = "الفاتحة",
      qualityTier = AudioQualityTier.DATA_SAVER,
      bitrateKbps = 64,
      fileName = "aqc_ar.husary_s001_data_saver_64.mp3",
      fileSizeBytes = 512_000L,
      downloadedAtMillis = 1_700_000_000_000L,
    )
    val offlineFallback = QuranAudioJsonParser.resolveAudioTrackForReciter(
      reciter = reciterMulti,
      surahId = 1,
      requestedTier = AudioQualityTier.HIGH,
      exactLocalPath = null,
      anyOfflineDownload = savedItem,
      anyOfflinePath = "/data/user/0/app/files/quran_audio/downloads/aqc_ar.husary_s001_data_saver_64.mp3",
      isNetworkAvailable = false,
    )
    assertNotNull(offlineFallback)
    assertTrue(offlineFallback!!.isLocalFile)
    assertEquals(64, offlineFallback.effectiveBitrateKbps)
    assertNotNull(offlineFallback.qualityFallbackAlert)
  }

  @Test
  fun downloadedAudiosJsonRoundTrip_rejectsPathTraversalEntries() {
    val valid = DownloadedSurahAudio(
      id = "id_1",
      reciterKey = "mp3q_101",
      reciterName = "مشاري العفاسي",
      riwayahName = "حفص عن عاصم",
      surahId = 18,
      surahNameAr = "الكهف",
      qualityTier = AudioQualityTier.HIGH,
      bitrateKbps = 128,
      fileName = QuranAudioJsonParser.safeAudioFileName("mp3q_101", 18, AudioQualityTier.HIGH, 128),
      fileSizeBytes = 12_345_678L,
      downloadedAtMillis = 1_750_000_000_000L,
    )
    val encoded = QuranAudioJsonParser.encodeDownloadedAudiosJson(listOf(valid))
    val decoded = QuranAudioJsonParser.decodeDownloadedAudiosJson(encoded)
    assertEquals(1, decoded.size)
    assertEquals(valid, decoded.first())

    val traversalJson = """
      [
        {
          "id": "bad",
          "reciterKey": "mp3q_1",
          "reciterName": "قارئ",
          "riwayahName": "حفص",
          "surahId": 1,
          "surahNameAr": "الفاتحة",
          "qualityTier": "high",
          "bitrateKbps": 128,
          "fileName": "../../etc/passwd",
          "fileSizeBytes": 100,
          "downloadedAtMillis": 1000
        }
      ]
    """.trimIndent()
    assertTrue(QuranAudioJsonParser.decodeDownloadedAudiosJson(traversalJson).isEmpty())
  }

  @Test
  fun computeGlobalAyahNumber_matchesStandardMushafIndexing() {
    val emptySummaries = emptyList<SurahSummary>()
    assertEquals(1, computeGlobalAyahNumber(emptySummaries, surahId = 1, ayahId = 1))
    assertEquals(8, computeGlobalAyahNumber(emptySummaries, surahId = 2, ayahId = 1))
    assertEquals(262, computeGlobalAyahNumber(emptySummaries, surahId = 2, ayahId = 255))
    assertEquals(6236, computeGlobalAyahNumber(emptySummaries, surahId = 114, ayahId = 6))

    val fullSummaries = listOf(
      SurahSummary(1, "الفاتحة", "Al-Fatihah", SurahRevelationType.MECCAN, 7, 1),
      SurahSummary(2, "البقرة", "Al-Baqarah", SurahRevelationType.MEDINAN, 286, 2),
    )
    // Falls back gracefully when < 114 items in partial list
    assertEquals(262, computeGlobalAyahNumber(fullSummaries, surahId = 2, ayahId = 255))
  }

  @Test
  fun mergeReciterCatalogs_deduplicatesHonorificsLineageAndCompoundNamesWithoutFalseMerges() {
    val all114 = (1..114).toSet()
    val aqc = listOf(
      QuranReciterMoshaf(
        key = "aqc_1",
        source = ReciterAudioSource.ALQURAN_CLOUD,
        reciterName = "الشيخ أحمد بن علي الشمري",
        riwayahName = "حفص عن عاصم - مرتل",
        editionIdentifier = "ar.shamari",
        availableSurahs = all114,
        availableBitratesKbps = listOf(64),
        hasMultiBitrateSupport = false,
      ),
      QuranReciterMoshaf(
        key = "aqc_2",
        source = ReciterAudioSource.ALQURAN_CLOUD,
        reciterName = "عبدالله محمد القحطاني",
        riwayahName = "حفص عن عاصم - مرتل",
        editionIdentifier = "ar.qahtani2",
        availableSurahs = all114,
        availableBitratesKbps = listOf(128, 64),
        hasMultiBitrateSupport = true,
      ),
      QuranReciterMoshaf(
        key = "aqc_3",
        source = ReciterAudioSource.ALQURAN_CLOUD,
        reciterName = "سالم الشمري",
        riwayahName = "حفص عن عاصم - مرتل",
        editionIdentifier = "ar.salemshamari",
        availableSurahs = all114,
        availableBitratesKbps = listOf(128),
      ),
      QuranReciterMoshaf(
        key = "aqc_4",
        source = ReciterAudioSource.ALQURAN_CLOUD,
        reciterName = "محمد صديق المنشاوي (مجود)",
        riwayahName = "حفص عن عاصم",
        editionIdentifier = "ar.minshawimujawwad",
        availableSurahs = all114,
        availableBitratesKbps = listOf(64),
      ),
    )
    val mp3 = listOf(
      QuranReciterMoshaf(
        key = "mp3q_1",
        source = ReciterAudioSource.MP3QURAN,
        reciterName = "أحمد علي الشمري",
        riwayahName = "حفص عن عاصم - مرتل",
        moshafId = 701,
        serverUrl = "https://server11.mp3quran.net/shamari/",
        availableSurahs = all114,
        availableBitratesKbps = listOf(128),
      ),
      QuranReciterMoshaf(
        key = "mp3q_2",
        source = ReciterAudioSource.MP3QURAN,
        reciterName = "عبد الله محمد القحطاني (مرتل)",
        riwayahName = "حفص عن عاصم - مرتل",
        moshafId = 702,
        serverUrl = "https://server11.mp3quran.net/qahtani2/",
        availableSurahs = all114,
        availableBitratesKbps = listOf(128),
      ),
      QuranReciterMoshaf(
        key = "mp3q_3",
        source = ReciterAudioSource.MP3QURAN,
        reciterName = "محمد صديق المنشاوي",
        riwayahName = "حفص عن عاصم - مجود",
        moshafId = 703,
        serverUrl = "https://server10.mp3quran.net/minsh/Almusshaf-Al-Mojawwad/",
        availableSurahs = all114,
        availableBitratesKbps = listOf(128),
      ),
      QuranReciterMoshaf(
        key = "mp3q_4",
        source = ReciterAudioSource.MP3QURAN,
        reciterName = "محمد صديق المنشاوي",
        riwayahName = "حفص عن عاصم - مرتل",
        moshafId = 704,
        serverUrl = "https://server10.mp3quran.net/minsh/",
        availableSurahs = all114,
        availableBitratesKbps = listOf(128),
      ),
    )

    val merged = QuranAudioJsonParser.mergeReciterCatalogs(
      mp3QuranReciters = mp3,
      alQuranEditions = aqc,
    )

    // Honorific + lineage merged into 1 entry with unioned bitrates [128, 64]
    val shamariMatches = merged.filter { it.reciterName.contains("أحمد") && it.reciterName.contains("الشمري") }
    assertEquals(1, shamariMatches.size)
    assertEquals(listOf(128, 64), shamariMatches.first().availableBitratesKbps)
    assertTrue(shamariMatches.first().hasMultiBitrateSupport)
    assertEquals("ar.shamari", shamariMatches.first().fallbackEditionIdentifier)

    // Different given name with same surname MUST remain separate
    assertEquals(1, merged.count { it.reciterName.contains("سالم الشمري") })

    // Compound name + parenthetical (مرتل) merged into 1 entry
    val qahtaniMatches = merged.filter { it.reciterName.contains("القحطاني") }
    assertEquals(1, qahtaniMatches.size)
    assertEquals(listOf(128, 64), qahtaniMatches.first().availableBitratesKbps)

    // Style inside reciterName "(مجود)" merges with hafs_mujawwad and stays distinct from hafs_murattal
    val minshawiEntries = merged.filter { it.reciterName.contains("المنشاوي") }
    assertEquals(2, minshawiEntries.size)
    val minshawiMujawwad = minshawiEntries.first { it.riwayahName.contains("مجود") }
    assertEquals(listOf(128, 64), minshawiMujawwad.availableBitratesKbps)
    assertTrue(minshawiMujawwad.hasMultiBitrateSupport)
    assertEquals("ar.minshawimujawwad", minshawiMujawwad.fallbackEditionIdentifier)
  }

  @Test
  fun mergeReciterCatalogs_unionsQuranComAndAlQuranCloudBitrates() {
    val all114 = (1..114).toSet()
    val qcom = listOf(
      QuranReciterMoshaf(
        key = "qcom_1",
        source = ReciterAudioSource.QURAN_COM,
        reciterName = "عبد الباسط عبد الصمد",
        englishName = "AbdulBaset AbdulSamad",
        riwayahName = "حفص عن عاصم - مرتل",
        availableSurahs = all114,
        availableBitratesKbps = listOf(128),
        hasMultiBitrateSupport = false,
        quranComChapterReciterId = 2,
      ),
    )
    val aqc = listOf(
      QuranReciterMoshaf(
        key = "aqc_ar.abdulbasitmurattal",
        source = ReciterAudioSource.ALQURAN_CLOUD,
        reciterName = "عبد الباسط عبد الصمد مرتل",
        englishName = "Abdul Basit",
        riwayahName = "حفص عن عاصم - مرتل",
        editionIdentifier = "ar.abdulbasitmurattal",
        availableSurahs = all114,
        availableBitratesKbps = listOf(192, 64),
        hasMultiBitrateSupport = true,
      ),
    )

    val merged = QuranAudioJsonParser.mergeReciterCatalogs(
      mp3QuranReciters = emptyList(),
      alQuranEditions = aqc,
      quranComReciters = qcom,
    )

    assertEquals(1, merged.size)
    assertEquals("qcom_1", merged[0].key)
    assertEquals(listOf(192, 128, 64), merged[0].availableBitratesKbps)
    assertTrue(merged[0].hasMultiBitrateSupport)
    assertEquals("ar.abdulbasitmurattal", merged[0].fallbackEditionIdentifier)
  }

  @Test
  fun abdulBasit_removesLiteralDuplicatesButPreservesMurattalMujawwadWarshAndDistinctPerson() {
    val all114 = (1..114).toSet()
    val qcom = QuranAudioJsonParser.parseQuranComChapterRecitersJson(
      """
      {
        "chapter_reciters": [
          {"id": 1, "name": "AbdulBaset AbdulSamad", "arabic_name": "عبد الباسط عبد الصمد", "style": {"name": "Mujawwad"}, "qirat": {"name": "Hafs"}},
          {"id": 2, "name": "AbdulBaset AbdulSamad", "arabic_name": "عبد الباسط عبد الصمد", "style": {"name": "Murattal"}, "qirat": {"name": "Hafs"}},
          {"id": 999, "name": "AbdulBaset AbdulSamad", "arabic_name": "عبدالباسط عبدالصمد", "style": {"name": "Murattal"}, "qirat": {"name": "حفص عن عاصم"}},
          {"id": 174, "name": "AbdulBaset AbdulSamad", "arabic_name": "عبد الباسط عبد الصمد", "style": {"name": "Murattal"}, "qirat": {"name": "ورش عن نافع"}}
        ]
      }
      """.trimIndent(),
    )
    val aqc = QuranAudioJsonParser.parseAlQuranAudioEditionsJson(
      """
      {
        "code": 200,
        "data": [
          {"identifier": "ar.abdulbasitmurattal", "language": "ar", "name": "عبد الباسط عبد الصمد مرتل", "englishName": "Abdul Basit", "format": "audio", "type": "versebyverse"},
          {"identifier": "ar.abdulsamad", "language": "ar", "name": "عبد الباسط عبد الصمد", "englishName": "Abdul Samad", "format": "audio", "type": "versebyverse"},
          {"identifier": "ar.husarymuallim", "language": "ar", "name": "محمود خليل الحصري", "englishName": "Husary Muallim", "format": "audio", "type": "versebyverse"}
        ]
      }
      """.trimIndent(),
      surahBitratesByEdition = mapOf(
        "ar.abdulbasitmurattal" to listOf(192, 64),
        "ar.abdulsamad" to listOf(64),
        "ar.husarymuallim" to listOf(128),
      ),
    )
    val mp3 = listOf(
      QuranReciterMoshaf(
        key = "mp3q_51",
        source = ReciterAudioSource.MP3QURAN,
        reciterName = "عبدالباسط عبدالصمد",
        riwayahName = "حفص عن عاصم - مرتل",
        moshafId = 51,
        serverUrl = "https://server7.mp3quran.net/basit/",
        availableSurahs = all114,
      ),
      QuranReciterMoshaf(
        key = "mp3q_52_partial",
        source = ReciterAudioSource.MP3QURAN,
        reciterName = "عبدالباسط عبدالصمد",
        riwayahName = "حفص عن عاصم - مجود",
        moshafId = 52,
        serverUrl = "https://server7.mp3quran.net/basit/partial/",
        availableSurahs = setOf(1, 2, 3),
      ),
      QuranReciterMoshaf(
        key = "mp3q_53",
        source = ReciterAudioSource.MP3QURAN,
        reciterName = "عبدالباسط عبدالصمد",
        riwayahName = "ورش عن نافع",
        moshafId = 53,
        serverUrl = "https://server7.mp3quran.net/basit/Rewayah-Warsh/",
        availableSurahs = all114,
      ),
      QuranReciterMoshaf(
        key = "mp3q_hashim",
        source = ReciterAudioSource.MP3QURAN,
        reciterName = "عبد الباسط هاشم",
        riwayahName = "حفص عن عاصم - مرتل",
        moshafId = 900,
        serverUrl = "https://server11.mp3quran.net/hashim/",
        availableSurahs = all114,
      ),
    )

    val merged = QuranAudioJsonParser.mergeReciterCatalogs(
      mp3QuranReciters = mp3,
      alQuranEditions = aqc,
      quranComReciters = qcom,
    )

    // Abdul Basit Abdus Samad keeps EXACTLY 3 entries: Murattal, Mujawwad, Warsh (no literal duplicates!)
    val abdulBasitEntries = merged.filter { it.reciterName.contains("عبد الصمد") || it.reciterName.contains("عبدالصمد") }
    assertEquals(3, abdulBasitEntries.size)

    val murattal = abdulBasitEntries.single { it.riwayahName == "حفص عن عاصم - مرتل" }
    val mujawwad = abdulBasitEntries.single { it.riwayahName == "حفص عن عاصم - مجود" }
    val warsh = abdulBasitEntries.single { it.riwayahName.contains("ورش") }

    // ar.abdulbasitmurattal -> Murattal, ar.abdulsamad -> Mujawwad (NOT Murattal!)
    assertEquals("ar.abdulbasitmurattal", murattal.fallbackEditionIdentifier)
    assertEquals("ar.abdulsamad", mujawwad.fallbackEditionIdentifier)
    assertEquals(51, murattal.moshafId)
    // Partial MP3Quran moshaf (only 3 surahs) must NOT pollute complete Quran.com Mujawwad!
    assertEquals(0, mujawwad.moshafId)
    assertEquals("", mujawwad.fallbackServerUrl)
    // Warsh kept separate and linked to complete Warsh server
    assertEquals(53, warsh.moshafId)

    // Different person ("عبد الباسط هاشم") MUST NOT be merged into Abdul Basit Abdus Samad!
    assertEquals(1, merged.count { it.reciterName == "عبد الباسط هاشم" })

    // ar.husarymuallim MUST be labeled معلم (not مرتل)
    val husaryMuallim = merged.single { it.key == "aqc_ar.husarymuallim" }
    assertEquals("حفص عن عاصم - معلم", husaryMuallim.riwayahName)
  }

  @Test
  fun mergeReciterCatalogs_deduplicatesLiteralDuplicatesForNonFamousRecitersAndArabicQirat() {
    val all114 = (1..114).toSet()
    val qcom = QuranAudioJsonParser.parseQuranComChapterRecitersJson(
      """
      {
        "chapter_reciters": [
          {"id": 501, "name": "Sheikh Test Reciter", "arabic_name": "الشيخ فلان الفلاني", "style": "Murattal", "qirat": "قالون عن نافع"},
          {"id": 502, "name": "Test Reciter", "arabic_name": "فلان الفلاني", "style": "Murattal", "qirat": "قالون عن نافع"}
        ]
      }
      """.trimIndent(),
    )
    val mp3 = listOf(
      QuranReciterMoshaf(
        key = "mp3q_801",
        source = ReciterAudioSource.MP3QURAN,
        reciterName = "فلان الفلاني",
        riwayahName = "حفص عن عاصم - مرتل",
        moshafId = 801,
        serverUrl = "https://server9.mp3quran.net/test/",
        availableSurahs = all114,
      ),
      QuranReciterMoshaf(
        key = "mp3q_802",
        source = ReciterAudioSource.MP3QURAN,
        reciterName = "فلان الفلاني (مرتل)",
        riwayahName = "حفص عن عاصم - مرتل",
        moshafId = 802,
        serverUrl = "https://server9.mp3quran.net/test2/",
        availableSurahs = all114,
      ),
    )

    val merged = QuranAudioJsonParser.mergeReciterCatalogs(
      mp3QuranReciters = mp3,
      alQuranEditions = emptyList(),
      quranComReciters = qcom,
    )

    // Exactly 1 Qaloon + 1 Hafs Murattal (Arabic Qaloon was NOT falsely merged into Hafs!)
    assertEquals(2, merged.size)
    assertEquals(1, merged.count { it.riwayahName.contains("قالون") })
    assertEquals(1, merged.count { it.riwayahName.contains("حفص") })
  }
}
