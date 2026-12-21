package com.example

import com.example.model.DhikrItem
import com.example.model.PrayerId
import com.example.util.AFTER_PRAYER_CATEGORY_ID
import com.example.util.AfterPrayerCycleHelper
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AdhkarDataTest {

  private fun resolveAdhkarFile(): File {
    val candidates = listOf(
      File("app/src/main/assets/adhkar.json"),
      File("src/main/assets/adhkar.json"),
    )
    return candidates.firstOrNull { it.exists() }
      ?: error("Could not locate adhkar.json from ${File(".").absolutePath}")
  }

  private data class ParsedAdhkarCategory(
    val id: String,
    val title: String,
    val items: List<DhikrItem>,
  )

  @Suppress("UNCHECKED_CAST")
  private fun parseAdhkarJsonPureJvm(rawJson: String): List<ParsedAdhkarCategory> {
    val root = PureJsonParser(rawJson).parseValue() as List<Map<String, Any?>>
    return root.map { catObj ->
      val catId = catObj["id"] as String
      val catTitle = catObj["title"] as String
      val rawItems = catObj["items"] as List<Map<String, Any?>>
      val items = rawItems.map { itemObj ->
        DhikrItem(
          id = itemObj["id"] as String,
          text = itemObj["text"] as String,
          count = (itemObj["count"] as Number).toInt(),
          note = itemObj["note"] as? String,
        )
      }
      ParsedAdhkarCategory(id = catId, title = catTitle, items = items)
    }
  }

  @Test
  fun bundledAdhkarJsonHasAll17Categories300UniqueItemsAndValidCounts() {
    val file = resolveAdhkarFile()
    val categories = parseAdhkarJsonPureJvm(file.readText(Charsets.UTF_8))
    assertEquals(17, categories.size)

    val seenCategoryIds = HashSet<String>()
    val seenItemIds = HashSet<String>()
    val itemsByCat = HashMap<String, List<DhikrItem>>()
    var totalItems = 0

    for (cat in categories) {
      assertTrue("Duplicate category id: ${cat.id}", seenCategoryIds.add(cat.id))
      assertTrue("Blank category title: ${cat.id}", cat.title.isNotBlank())
      assertTrue("Empty category: ${cat.id}", cat.items.isNotEmpty())

      for (item in cat.items) {
        assertTrue("Duplicate dhikr id: ${item.id}", seenItemIds.add(item.id))
        assertTrue("Blank text for ${item.id}", item.text.isNotBlank())
        assertTrue("Invalid count for ${item.id}: ${item.count}", item.count >= 1)
        totalItems++
      }
      itemsByCat[cat.id] = cat.items
    }

    assertEquals(302, totalItems)
    assertEquals(302, seenItemIds.size)

    val afterPrayerItems = itemsByCat[AFTER_PRAYER_CATEGORY_ID] ?: error("Missing after_prayer")
    assertEquals(18, afterPrayerItems.size)
    val qulIds = listOf("p_10", "p_11", "p_12")
    for (qulId in qulIds) {
      val item = afterPrayerItems.first { it.id == qulId }
      // Raw JSON remains untouched (count == 1) while programmatic rule overrides per prayer
      assertEquals(1, item.count)
      assertEquals(3, AfterPrayerCycleHelper.effectiveItemCount(AFTER_PRAYER_CATEGORY_ID, item, PrayerId.FAJR))
      assertEquals(1, AfterPrayerCycleHelper.effectiveItemCount(AFTER_PRAYER_CATEGORY_ID, item, PrayerId.DHUHR))
      assertEquals(1, AfterPrayerCycleHelper.effectiveItemCount(AFTER_PRAYER_CATEGORY_ID, item, PrayerId.ASR))
      assertEquals(3, AfterPrayerCycleHelper.effectiveItemCount(AFTER_PRAYER_CATEGORY_ID, item, PrayerId.MAGHRIB))
      assertEquals(1, AfterPrayerCycleHelper.effectiveItemCount(AFTER_PRAYER_CATEGORY_ID, item, PrayerId.ISHA))
    }

    // Non-after-prayer categories ignore prayerId overrides
    val morningItem = itemsByCat.getValue("morning").first()
    assertEquals(morningItem.count, AfterPrayerCycleHelper.effectiveItemCount("morning", morningItem, PrayerId.FAJR))
    assertEquals(morningItem.count, AfterPrayerCycleHelper.effectiveItemCount("morning", morningItem, PrayerId.DHUHR))
  }

  internal class PureJsonParser(private val src: String) {
    private var pos = 0

    private fun skipWs() {
      while (pos < src.length && src[pos] in charArrayOf(' ', '\t', '\r', '\n', '\uFEFF')) pos++
    }

    fun parseValue(): Any? {
      skipWs()
      if (pos >= src.length) error("Unexpected EOF")
      return when (src[pos]) {
        '{' -> parseObject()
        '[' -> parseArray()
        '"' -> parseString()
        't' -> { expectLiteral("true"); true }
        'f' -> { expectLiteral("false"); false }
        'n' -> { expectLiteral("null"); null }
        else -> parseNumber()
      }
    }

    private fun parseObject(): Map<String, Any?> {
      pos++ // '{'
      val map = LinkedHashMap<String, Any?>()
      skipWs()
      if (pos < src.length && src[pos] == '}') {
        pos++
        return map
      }
      while (true) {
        skipWs()
        val key = parseString()
        skipWs()
        require(src[pos] == ':')
        pos++
        map[key] = parseValue()
        skipWs()
        if (src[pos] == ',') {
          pos++
          continue
        }
        require(src[pos] == '}')
        pos++
        return map
      }
    }

    private fun parseArray(): List<Any?> {
      pos++ // '['
      val list = ArrayList<Any?>()
      skipWs()
      if (pos < src.length && src[pos] == ']') {
        pos++
        return list
      }
      while (true) {
        list.add(parseValue())
        skipWs()
        if (src[pos] == ',') {
          pos++
          continue
        }
        require(src[pos] == ']')
        pos++
        return list
      }
    }

    private fun parseString(): String {
      require(src[pos] == '"')
      pos++
      val sb = StringBuilder()
      while (pos < src.length) {
        val c = src[pos++]
        when (c) {
          '"' -> return sb.toString()
          '\\' -> {
            val esc = src[pos++]
            when (esc) {
              '"' -> sb.append('"')
              '\\' -> sb.append('\\')
              '/' -> sb.append('/')
              'b' -> sb.append('\b')
              'f' -> sb.append('\u000C')
              'n' -> sb.append('\n')
              'r' -> sb.append('\r')
              't' -> sb.append('\t')
              'u' -> {
                sb.append(src.substring(pos, pos + 4).toInt(16).toChar())
                pos += 4
              }
              else -> sb.append(esc)
            }
          }
          else -> sb.append(c)
        }
      }
      error("Unterminated string")
    }

    private fun parseNumber(): Number {
      val start = pos
      if (src[pos] == '-') pos++
      while (pos < src.length && src[pos] in '0'..'9') pos++
      return src.substring(start, pos).toLong()
    }

    private fun expectLiteral(lit: String) {
      require(src.startsWith(lit, pos))
      pos += lit.length
    }
  }
}
