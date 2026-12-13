package com.example.data

import com.example.model.MushafPageTarget
import com.example.model.QuranVerse
import com.example.model.SurahRevelationType
import com.example.model.SurahSummary

data class ParsedQuranCatalog(
  val summaries: List<SurahSummary>,
  val versesBySurahId: Map<Int, List<QuranVerse>>,
  val basmalahText: String,
  val firstVerseByPage: Map<Int, MushafPageTarget> = emptyMap(),
)

object MushafDataParser {

  fun parsePagesJson(rawJson: String): Map<String, Int> {
    val cursor = JsonCursor(rawJson)
    cursor.expect('{')
    val result = LinkedHashMap<String, Int>(6250)
    cursor.skipWhitespace()
    if (!cursor.tryConsume('}')) {
      while (true) {
        val key = cursor.readString()
        cursor.expect(':')
        val page = cursor.readNumber().toInt()
        result[key] = page
        cursor.skipWhitespace()
        if (cursor.tryConsume(',')) continue
        cursor.expect('}')
        break
      }
    }
    return result
  }

  fun attachPages(
    catalog: ParsedQuranCatalog,
    pagesByKey: Map<String, Int>,
  ): ParsedQuranCatalog {
    val enrichedVerses = HashMap<Int, List<QuranVerse>>(catalog.versesBySurahId.size)
    val enrichedSummaries = ArrayList<SurahSummary>(catalog.summaries.size)
    val pageTargets = LinkedHashMap<Int, MushafPageTarget>(604)

    for (summary in catalog.summaries) {
      val originalVerses = catalog.versesBySurahId[summary.id].orEmpty()
      val updatedVerses = ArrayList<QuranVerse>(originalVerses.size)
      var minPage = Int.MAX_VALUE
      var maxPage = 0

      for (verse in originalVerses) {
        val page = pagesByKey["${summary.id}:${verse.id}"] ?: 0
        if (page > 0) {
          if (page < minPage) minPage = page
          if (page > maxPage) maxPage = page
          if (!pageTargets.containsKey(page)) {
            pageTargets[page] = MushafPageTarget(
              surahId = summary.id,
              surahNameAr = summary.nameAr,
              ayahId = verse.id,
              pageNumber = page,
            )
          }
        }
        updatedVerses.add(verse.copy(page = page))
      }

      enrichedVerses[summary.id] = updatedVerses
      enrichedSummaries.add(
        summary.copy(
          startPage = if (minPage == Int.MAX_VALUE) 0 else minPage,
          endPage = maxPage,
        ),
      )
    }

    return ParsedQuranCatalog(
      summaries = enrichedSummaries,
      versesBySurahId = enrichedVerses,
      basmalahText = catalog.basmalahText,
      firstVerseByPage = pageTargets,
    )
  }

  fun parseQuranJson(rawJson: String): ParsedQuranCatalog {
    val cursor = JsonCursor(rawJson)
    cursor.expect('[')

    val summaries = ArrayList<SurahSummary>(114)
    val versesMap = HashMap<Int, List<QuranVerse>>(114)
    var basmalah = ""

    cursor.skipWhitespace()
    if (!cursor.tryConsume(']')) {
      while (true) {
        cursor.expect('{')
        var id = 0
        var name = ""
        var transliteration = ""
        var typeStr = "meccan"
        var totalVerses = 0
        var verses: List<QuranVerse> = emptyList()

        cursor.skipWhitespace()
        if (!cursor.tryConsume('}')) {
          while (true) {
            val key = cursor.readString()
            cursor.expect(':')
            when (key) {
              "id" -> id = cursor.readNumber().toInt()
              "name" -> name = cursor.readString()
              "transliteration" -> transliteration = cursor.readString()
              "type" -> typeStr = cursor.readString()
              "total_verses" -> totalVerses = cursor.readNumber().toInt()
              "verses" -> verses = readVersesArray(cursor)
              else -> cursor.skipValue()
            }
            cursor.skipWhitespace()
            if (cursor.tryConsume(',')) continue
            cursor.expect('}')
            break
          }
        }

        if (id == 1 && verses.isNotEmpty()) {
          basmalah = verses[0].text
        }
        summaries.add(
          SurahSummary(
            id = id,
            nameAr = name,
            transliteration = transliteration,
            type = SurahRevelationType.fromId(typeStr),
            totalVerses = totalVerses,
          ),
        )
        versesMap[id] = verses

        cursor.skipWhitespace()
        if (cursor.tryConsume(',')) continue
        cursor.expect(']')
        break
      }
    }

    return ParsedQuranCatalog(
      summaries = summaries,
      versesBySurahId = versesMap,
      basmalahText = basmalah,
    )
  }

  private fun readVersesArray(cursor: JsonCursor): List<QuranVerse> {
    cursor.expect('[')
    val verses = ArrayList<QuranVerse>()
    cursor.skipWhitespace()
    if (cursor.tryConsume(']')) return verses

    while (true) {
      cursor.expect('{')
      var vId = 0
      var vText = ""
      cursor.skipWhitespace()
      if (!cursor.tryConsume('}')) {
        while (true) {
          val key = cursor.readString()
          cursor.expect(':')
          when (key) {
            "id" -> vId = cursor.readNumber().toInt()
            "text" -> vText = cursor.readString()
            else -> cursor.skipValue()
          }
          cursor.skipWhitespace()
          if (cursor.tryConsume(',')) continue
          cursor.expect('}')
          break
        }
      }
      verses.add(QuranVerse(id = vId, text = vText))
      cursor.skipWhitespace()
      if (cursor.tryConsume(',')) continue
      cursor.expect(']')
      break
    }
    return verses
  }

  fun parseSurahTafsirJson(rawJson: String): Map<Int, String> {
    val cursor = JsonCursor(rawJson)
    cursor.skipWhitespace()

    val rawByAyah = LinkedHashMap<Int, String>()
    when (cursor.peek()) {
      '[' -> readTafsirArray(cursor, rawByAyah)
      '{' -> {
        cursor.expect('{')
        cursor.skipWhitespace()
        if (!cursor.tryConsume('}')) {
          while (true) {
            val key = cursor.readString()
            cursor.expect(':')
            if (key == "ayahs") {
              readTafsirArray(cursor, rawByAyah)
            } else {
              cursor.skipValue()
            }
            cursor.skipWhitespace()
            if (cursor.tryConsume(',')) continue
            cursor.expect('}')
            break
          }
        }
      }
      else -> throw IllegalArgumentException("Unsupported tafsir JSON structure")
    }

    // Preserve exact text; if an ayah has blank text (merged in source), fall back to nearest preceding non-empty ayah
    val resolved = LinkedHashMap<Int, String>(rawByAyah.size)
    var lastNonEmptyAyah: Int? = null
    var lastNonEmptyText: String? = null
    val sortedKeys = rawByAyah.keys.sorted()
    for (ayahNum in sortedKeys) {
      val text = rawByAyah[ayahNum].orEmpty()
      if (text.isNotBlank()) {
        lastNonEmptyAyah = ayahNum
        lastNonEmptyText = text
        resolved[ayahNum] = text
      } else if (lastNonEmptyAyah != null && lastNonEmptyText != null) {
        resolved[ayahNum] = "تفسير مدمج مع الآية $lastNonEmptyAyah:\n\n$lastNonEmptyText"
      } else {
        resolved[ayahNum] = ""
      }
    }
    return resolved
  }

  private fun readTafsirArray(cursor: JsonCursor, out: MutableMap<Int, String>) {
    cursor.expect('[')
    cursor.skipWhitespace()
    if (cursor.tryConsume(']')) return
    while (true) {
      cursor.expect('{')
      var ayahNum = 0
      var text = ""
      cursor.skipWhitespace()
      if (!cursor.tryConsume('}')) {
        while (true) {
          val key = cursor.readString()
          cursor.expect(':')
          when (key) {
            "ayah" -> ayahNum = cursor.readNumber().toInt()
            "text" -> text = cursor.readString()
            else -> cursor.skipValue()
          }
          cursor.skipWhitespace()
          if (cursor.tryConsume(',')) continue
          cursor.expect('}')
          break
        }
      }
      if (ayahNum > 0) {
        out[ayahNum] = text
      }
      cursor.skipWhitespace()
      if (cursor.tryConsume(',')) continue
      cursor.expect(']')
      break
    }
  }
}

private class JsonCursor(private val src: String) {
  private var pos = 0

  fun skipWhitespace() {
    while (pos < src.length) {
      when (src[pos]) {
        ' ', '\t', '\r', '\n', '\uFEFF' -> pos++
        else -> return
      }
    }
  }

  fun peek(): Char {
    skipWhitespace()
    if (pos >= src.length) throw IllegalArgumentException("Unexpected end of JSON at $pos")
    return src[pos]
  }

  fun expect(expected: Char) {
    skipWhitespace()
    if (pos >= src.length || src[pos] != expected) {
      throw IllegalArgumentException("Expected '$expected' at index $pos")
    }
    pos++
  }

  fun tryConsume(expected: Char): Boolean {
    skipWhitespace()
    if (pos < src.length && src[pos] == expected) {
      pos++
      return true
    }
    return false
  }

  fun readString(): String {
    expect('"')
    val start = pos
    var hasEscape = false
    while (pos < src.length) {
      val ch = src[pos]
      if (ch == '"') {
        if (!hasEscape) {
          val s = src.substring(start, pos)
          pos++
          return s
        }
        break
      }
      if (ch == '\\') {
        hasEscape = true
        break
      } else {
        pos++
      }
    }
    // Slow path for strings containing escapes
    pos = start
    val sb = StringBuilder()
    while (pos < src.length) {
      val ch = src[pos++]
      when (ch) {
        '"' -> return sb.toString()
        '\\' -> {
          if (pos >= src.length) throw IllegalArgumentException("Unterminated escape")
          when (val esc = src[pos++]) {
            '"' -> sb.append('"')
            '\\' -> sb.append('\\')
            '/' -> sb.append('/')
            'b' -> sb.append('\b')
            'f' -> sb.append('\u000C')
            'n' -> sb.append('\n')
            'r' -> sb.append('\r')
            't' -> sb.append('\t')
            'u' -> {
              if (pos + 4 > src.length) throw IllegalArgumentException("Invalid unicode escape")
              val hex = src.substring(pos, pos + 4)
              sb.append(hex.toInt(16).toChar())
              pos += 4
            }
            else -> sb.append(esc)
          }
        }
        else -> sb.append(ch)
      }
    }
    throw IllegalArgumentException("Unterminated JSON string")
  }

  fun readNumber(): Long {
    skipWhitespace()
    val start = pos
    if (pos < src.length && src[pos] == '-') pos++
    val digitStart = pos
    while (pos < src.length && src[pos] in '0'..'9') pos++
    if (pos == digitStart) {
      throw IllegalArgumentException("Expected number at index $start")
    }
    if (pos < src.length && (src[pos] == '.' || src[pos] == 'e' || src[pos] == 'E')) {
      while (pos < src.length) {
        val c = src[pos]
        if (c in '0'..'9' || c == '.' || c == 'e' || c == 'E' || c == '+' || c == '-') pos++ else break
      }
      return src.substring(start, pos).toDoubleOrNull()?.toLong()
        ?: throw IllegalArgumentException("Invalid number at index $start")
    }
    return src.substring(start, pos).toLongOrNull()
      ?: throw IllegalArgumentException("Invalid number at index $start")
  }

  fun skipValue() {
    when (peek()) {
      '"' -> readString()
      '{' -> {
        expect('{')
        if (!tryConsume('}')) {
          while (true) {
            readString()
            expect(':')
            skipValue()
            if (tryConsume(',')) continue
            expect('}')
            break
          }
        }
      }
      '[' -> {
        expect('[')
        if (!tryConsume(']')) {
          while (true) {
            skipValue()
            if (tryConsume(',')) continue
            expect(']')
            break
          }
        }
      }
      't' -> { expectLiteral("true") }
      'f' -> { expectLiteral("false") }
      'n' -> { expectLiteral("null") }
      else -> readNumber()
    }
  }

  private fun expectLiteral(literal: String) {
    skipWhitespace()
    if (!src.startsWith(literal, pos)) {
      throw IllegalArgumentException("Expected '$literal' at index $pos")
    }
    pos += literal.length
  }
}
