package com.example.data

import com.example.model.DhikrInfo
import com.example.model.DhikrInfoField
import com.example.model.DhikrItem

object DhikrInfoParser {

  const val LABEL_WHEN = "متى يُقال"
  const val LABEL_VIRTUE = "الفضل"
  const val LABEL_SOURCE = "المصدر"
  const val LABEL_GRADING = "درجة الحديث"
  const val LABEL_NOTE = "ملاحظة"

  /**
   * Parses `assets/data/adhkar-info.json` safely.
   * Accepts an empty file, `{}` or partial entries without throwing.
   */
  fun parse(rawJson: String?): Map<String, DhikrInfo> {
    if (rawJson.isNullOrBlank()) return emptyMap()
    return try {
      val cursor = InfoJsonCursor(rawJson)
      cursor.skipWhitespace()
      if (!cursor.hasNext()) return emptyMap()
      if (cursor.peek() != '{') return emptyMap()

      cursor.expect('{')
      cursor.skipWhitespace()
      if (cursor.tryConsume('}')) return emptyMap()

      val result = LinkedHashMap<String, DhikrInfo>()
      while (cursor.hasNext()) {
        val dhikrId = cursor.readString().trim()
        cursor.expect(':')
        cursor.skipWhitespace()
        if (cursor.hasNext() && cursor.peek() == '{') {
          val entry = readInfoEntry(cursor)
          if (dhikrId.isNotEmpty() && !entry.isEmpty()) {
            result[dhikrId] = entry
          }
        } else {
          cursor.skipValue()
        }
        cursor.skipWhitespace()
        if (cursor.tryConsume(',')) {
          cursor.skipWhitespace()
          if (cursor.peekOrNull() == '}') {
            cursor.expect('}')
            break
          }
          continue
        }
        cursor.expect('}')
        break
      }
      result
    } catch (_: Exception) {
      emptyMap()
    }
  }

  private fun DhikrInfo.isEmpty(): Boolean =
    whenToSay == null && virtue == null && source == null && grading == null && note == null

  private fun readInfoEntry(cursor: InfoJsonCursor): DhikrInfo {
    cursor.expect('{')
    cursor.skipWhitespace()
    if (cursor.tryConsume('}')) return DhikrInfo()

    var whenToSay: String? = null
    var virtue: String? = null
    var source: String? = null
    var grading: String? = null
    var note: String? = null

    while (cursor.hasNext()) {
      val key = cursor.readString()
      cursor.expect(':')
      cursor.skipWhitespace()
      when (key) {
        "when" -> whenToSay = cursor.readOptionalTrimmedString()
        "virtue" -> virtue = cursor.readOptionalTrimmedString()
        "source" -> source = cursor.readOptionalTrimmedString()
        "grading" -> grading = cursor.readOptionalTrimmedString()
        "note" -> note = cursor.readOptionalTrimmedString()
        else -> cursor.skipValue()
      }
      cursor.skipWhitespace()
      if (cursor.tryConsume(',')) {
        cursor.skipWhitespace()
        if (cursor.peekOrNull() == '}') {
          cursor.expect('}')
          break
        }
        continue
      }
      cursor.expect('}')
      break
    }

    return DhikrInfo(
      whenToSay = whenToSay,
      virtue = virtue,
      source = source,
      grading = grading,
      note = note,
    )
  }

  fun resolveDisplayFields(
    item: DhikrItem,
    info: DhikrInfo?,
  ): List<DhikrInfoField> = buildList {
    info?.whenToSay?.takeIf { it.isNotBlank() }?.let {
      add(DhikrInfoField(LABEL_WHEN, it.trim()))
    }
    info?.virtue?.takeIf { it.isNotBlank() }?.let {
      add(DhikrInfoField(LABEL_VIRTUE, it.trim()))
    }
    info?.source?.takeIf { it.isNotBlank() }?.let {
      add(DhikrInfoField(LABEL_SOURCE, it.trim()))
    }
    info?.grading?.takeIf { it.isNotBlank() }?.let {
      add(DhikrInfoField(LABEL_GRADING, it.trim()))
    }
    val resolvedNote = info?.note?.takeIf { it.isNotBlank() }
      ?: item.note?.takeIf { it.isNotBlank() }
    resolvedNote?.let {
      add(DhikrInfoField(LABEL_NOTE, it.trim()))
    }
  }

  fun formatRepeatPhrase(count: Int): String {
    val safe = count.coerceAtLeast(1)
    return when {
      safe == 1 -> "يُقال مرة واحدة"
      safe == 2 -> "يُقال مرتين"
      safe in 3..10 -> "يُقال $safe مرات"
      else -> "يُقال $safe مرة"
    }
  }

  fun formatSectionAndCount(categoryTitle: String, count: Int): String =
    "$categoryTitle، ${formatRepeatPhrase(count)}"

  fun formatInfoForCopyOrShare(
    item: DhikrItem,
    categoryTitle: String,
    effectiveCount: Int,
    fields: List<DhikrInfoField>,
  ): String = buildString {
    append(item.text)
    append("\n\n")
    append(formatSectionAndCount(categoryTitle, effectiveCount))
    for (field in fields) {
      append("\n")
      append(field.label)
      append(": ")
      append(field.value)
    }
  }

  private class InfoJsonCursor(private val src: String) {
    private var pos = 0

    init {
      if (src.isNotEmpty() && src[0] == '\uFEFF') {
        pos = 1
      }
    }

    fun hasNext(): Boolean = pos < src.length

    fun peek(): Char {
      if (pos >= src.length) throw IllegalStateException("Unexpected end of JSON")
      return src[pos]
    }

    fun peekOrNull(): Char? = if (pos < src.length) src[pos] else null

    fun skipWhitespace() {
      while (pos < src.length) {
        val c = src[pos]
        if (c == ' ' || c == '\t' || c == '\r' || c == '\n') {
          pos++
        } else {
          break
        }
      }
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

    fun readOptionalTrimmedString(): String? {
      skipWhitespace()
      if (!hasNext()) return null
      return when (src[pos]) {
        '"' -> readString().trim().takeIf { it.isNotEmpty() }
        else -> {
          skipValue()
          null
        }
      }
    }

    fun readString(): String {
      expect('"')
      val sb = StringBuilder()
      while (pos < src.length) {
        val c = src[pos++]
        when (c) {
          '"' -> return sb.toString()
          '\\' -> {
            if (pos >= src.length) throw IllegalStateException("Unterminated escape")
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
                if (pos + 4 > src.length) throw IllegalStateException("Invalid unicode escape")
                val code = src.substring(pos, pos + 4).toInt(16)
                sb.append(code.toChar())
                pos += 4
              }
              else -> sb.append(esc)
            }
          }
          else -> sb.append(c)
        }
      }
      throw IllegalStateException("Unterminated JSON string")
    }

    fun skipValue() {
      skipWhitespace()
      if (!hasNext()) throw IllegalStateException("Unexpected EOF while skipping value")
      when (src[pos]) {
        '"' -> readString()
        '{' -> {
          pos++
          skipWhitespace()
          if (tryConsume('}')) return
          while (hasNext()) {
            readString()
            expect(':')
            skipValue()
            skipWhitespace()
            if (tryConsume(',')) {
              skipWhitespace()
              if (peekOrNull() == '}') {
                expect('}')
                return
              }
              continue
            }
            expect('}')
            return
          }
        }
        '[' -> {
          pos++
          skipWhitespace()
          if (tryConsume(']')) return
          while (hasNext()) {
            skipValue()
            skipWhitespace()
            if (tryConsume(',')) {
              skipWhitespace()
              if (peekOrNull() == ']') {
                expect(']')
                return
              }
              continue
            }
            expect(']')
            return
          }
        }
        't' -> expectLiteral("true")
        'f' -> expectLiteral("false")
        'n' -> expectLiteral("null")
        else -> skipNumber()
      }
    }

    private fun skipNumber() {
      val start = pos
      if (pos < src.length && src[pos] == '-') pos++
      var hasDigits = false
      while (pos < src.length && src[pos] in '0'..'9') {
        pos++
        hasDigits = true
      }
      if (!hasDigits) {
        throw IllegalArgumentException("Expected number at index $start")
      }
      if (pos < src.length && src[pos] == '.') {
        pos++
        var fracDigits = false
        while (pos < src.length && src[pos] in '0'..'9') {
          pos++
          fracDigits = true
        }
        if (!fracDigits) throw IllegalArgumentException("Malformed decimal at index $pos")
      }
      if (pos < src.length && (src[pos] == 'e' || src[pos] == 'E')) {
        pos++
        if (pos < src.length && (src[pos] == '+' || src[pos] == '-')) pos++
        var expDigits = false
        while (pos < src.length && src[pos] in '0'..'9') {
          pos++
          expDigits = true
        }
        if (!expDigits) throw IllegalArgumentException("Malformed exponent at index $pos")
      }
    }

    private fun expectLiteral(literal: String) {
      if (!src.startsWith(literal, pos)) {
        throw IllegalArgumentException("Expected '$literal' at index $pos")
      }
      pos += literal.length
    }
  }
}
