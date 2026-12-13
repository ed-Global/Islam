package com.example

import com.example.data.DhikrInfoParser
import com.example.model.DhikrInfoField
import com.example.model.DhikrItem
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DhikrInfoParserTest {

  private fun resolveInfoAssetFile(): File {
    val candidates = listOf(
      File("app/src/main/assets/data/adhkar-info.json"),
      File("src/main/assets/data/adhkar-info.json"),
    )
    return candidates.firstOrNull { it.exists() }
      ?: error("Could not locate data/adhkar-info.json from ${File(".").absolutePath}")
  }

  @Test
  fun bundledEmptyAdhkarInfoJsonParsesSafelyWithoutCrash() {
    val file = resolveInfoAssetFile()
    val parsed = DhikrInfoParser.parse(file.readText(Charsets.UTF_8))
    assertTrue("Bundled adhkar-info.json must start empty", parsed.isEmpty())

    // Edge empty / malformed inputs also never crash
    assertTrue(DhikrInfoParser.parse(null).isEmpty())
    assertTrue(DhikrInfoParser.parse("").isEmpty())
    assertTrue(DhikrInfoParser.parse("   \n\t ").isEmpty())
    assertTrue(DhikrInfoParser.parse("{}").isEmpty())
    assertTrue(DhikrInfoParser.parse("\uFEFF{}").isEmpty())
    assertTrue(DhikrInfoParser.parse("[]").isEmpty())
    assertTrue(DhikrInfoParser.parse("{invalid-json").isEmpty())

    val itemWithoutNote = DhikrItem(id = "m_1", text = "أصبحنا وأصبح الملك لله", count = 1, note = null)
    val fieldsWhenEmpty = DhikrInfoParser.resolveDisplayFields(itemWithoutNote, parsed[itemWithoutNote.id])
    assertTrue("No fields should be shown when info is empty and item.note is null", fieldsWhenEmpty.isEmpty())
  }

  @Test
  fun entryWithSingleFieldDisplaysOnlyThatField() {
    val json = """
      {
        "m_1": {
          "virtue": "فضل الذكر المعتمد"
        }
      }
    """.trimIndent()

    val parsed = DhikrInfoParser.parse(json)
    assertEquals(1, parsed.size)

    val item = DhikrItem(id = "m_1", text = "نص الذكر", count = 3, note = null)
    val fields = DhikrInfoParser.resolveDisplayFields(item, parsed["m_1"])

    assertEquals(listOf(DhikrInfoField(DhikrInfoParser.LABEL_VIRTUE, "فضل الذكر المعتمد")), fields)
  }

  @Test
  fun partialBlankAndNullFieldsAreOmittedAndShortItemNoteFallsBackToNoteLabel() {
    val json = """
      {
        "e_5": {
          "when": "   ",
          "virtue": null,
          "source": "رواه مسلم",
          "grading": "",
          "extra_unknown": { "nested": [1, 2, 3] }
        },
        "p_3": {
          "when": "دبر كل صلاة",
          "note": "ملاحظة مفصلة من الملف"
        }
      }
    """.trimIndent()

    val parsed = DhikrInfoParser.parse(json)
    assertEquals(2, parsed.size)

    // e_5 has source from adhkar-info.json + fallback short note from adhkar.json
    val itemE5 = DhikrItem(id = "e_5", text = "ذكر المساء", count = 1, note = "ملاحظة قصيرة من adhkar.json")
    val fieldsE5 = DhikrInfoParser.resolveDisplayFields(itemE5, parsed["e_5"])
    assertEquals(
      listOf(
        DhikrInfoField(DhikrInfoParser.LABEL_SOURCE, "رواه مسلم"),
        DhikrInfoField(DhikrInfoParser.LABEL_NOTE, "ملاحظة قصيرة من adhkar.json"),
      ),
      fieldsE5,
    )

    // p_3 overrides short item.note with the detailed note from adhkar-info.json
    val itemP3 = DhikrItem(id = "p_3", text = "ذكر بعد الصلاة", count = 3, note = "ملاحظة قصيرة")
    val fieldsP3 = DhikrInfoParser.resolveDisplayFields(itemP3, parsed["p_3"])
    assertEquals(
      listOf(
        DhikrInfoField(DhikrInfoParser.LABEL_WHEN, "دبر كل صلاة"),
        DhikrInfoField(DhikrInfoParser.LABEL_NOTE, "ملاحظة مفصلة من الملف"),
      ),
      fieldsP3,
    )
    assertFalse(fieldsP3.any { it.value == "ملاحظة قصيرة" })
  }

  @Test
  fun sectionCountAndShareTextFormatCorrectly() {
    assertEquals("أذكار الصباح، يُقال مرة واحدة", DhikrInfoParser.formatSectionAndCount("أذكار الصباح", 1))
    assertEquals("أذكار الصباح، يُقال مرتين", DhikrInfoParser.formatSectionAndCount("أذكار الصباح", 2))
    assertEquals("أذكار الصباح، يُقال 3 مرات", DhikrInfoParser.formatSectionAndCount("أذكار الصباح", 3))
    assertEquals("أذكار الاستغفار، يُقال 100 مرة", DhikrInfoParser.formatSectionAndCount("أذكار الاستغفار", 100))

    val item = DhikrItem(id = "m_1", text = "نص الذكر", count = 3, note = null)
    val fields = listOf(DhikrInfoField(DhikrInfoParser.LABEL_SOURCE, "صحيح البخاري"))
    val shareText = DhikrInfoParser.formatInfoForCopyOrShare(
      item = item,
      categoryTitle = "أذكار الصباح",
      effectiveCount = 3,
      fields = fields,
    )
    assertTrue(shareText.contains("نص الذكر"))
    assertTrue(shareText.contains("أذكار الصباح، يُقال 3 مرات"))
    assertTrue(shareText.contains("المصدر: صحيح البخاري"))
  }
}
