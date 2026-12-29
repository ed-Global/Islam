package com.example.security

import com.example.BuildConfig
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

object BackupIntegrityHelper {

  const val CURRENT_BACKUP_VERSION = 2
  const val MAX_BACKUP_BYTES = 131_072 // 128 KB max JSON size
  const val MAX_COLLECTION_ENTRIES = 250
  const val MAX_AFTER_PRAYER_CYCLES = 30
  const val MAX_TEXT_LENGTH = 200
  const val MAX_KEY_LENGTH = 64

  private val EXPECTED_APP_ID: String
    get() = BuildConfig.APPLICATION_ID
  private const val HMAC_ALGORITHM = "HmacSHA256"

  private val CYCLE_KEY_REGEX = Regex("^\\d{4}-\\d{2}-\\d{2}:(fajr|dhuhr|asr|maghrib|isha)$")
  private val ISO_DATE_REGEX = Regex("^\\d{4}-\\d{2}-\\d{2}$")

  sealed interface VerificationResult {
    data object VerifiedV2 : VerificationResult
    data object LegacyV1Allowed : VerificationResult
    data class Rejected(val reasonAr: String) : VerificationResult
  }

  fun sealRawBackupJson(rawJson: String, appId: String = EXPECTED_APP_ID): String {
    val parsed = parseJsonObject(rawJson)
      ?: throw IllegalArgumentException("تعذر قراءة بنية النسخة الاحتياطية")
    val sealedMap = LinkedHashMap<String, Any?>(parsed.size + 2)
    sealedMap["version"] = CURRENT_BACKUP_VERSION.toLong()
    for ((k, v) in parsed) {
      if (k != "version" && k != "integrityMac") {
        sealedMap[k] = v
      }
    }
    val canonical = canonicalizeValue(sealedMap)
    val mac = computeMacBytes(canonical, appId)
    sealedMap["integrityMac"] = encodeBase64Url(mac)
    return formatPrettyJson(sealedMap)
  }

  fun verifyBackupEnvelope(
    rawJson: String,
    appId: String = EXPECTED_APP_ID,
  ): VerificationResult {
    val trimmed = rawJson.trim()
    if (trimmed.isEmpty()) {
      return VerificationResult.Rejected("يرجى لصق نص JSON صالح أولاً")
    }
    if (trimmed.toByteArray(StandardCharsets.UTF_8).size > MAX_BACKUP_BYTES) {
      return VerificationResult.Rejected("حجم النسخة الاحتياطية يتجاوز الحد المسموح")
    }

    val root = parseJsonObject(trimmed)
      ?: return VerificationResult.Rejected("فشل التحقق: صيغة JSON غير صالحة")

    val hasAnySection =
      root.containsKey("settings") ||
        root.containsKey("tasbeeh") ||
        root.containsKey("progress") ||
        root.containsKey("prayer") ||
        root.containsKey("notifications")
    if (!hasAnySection) {
      return VerificationResult.Rejected("بنية ملف النسخة الاحتياطية غير صالحة")
    }

    val rawVersion = root["version"]
    val version = when {
      !root.containsKey("version") -> 1
      rawVersion is Number -> rawVersion.toInt()
      else -> -1
    }
    if (version != 1 && version != CURRENT_BACKUP_VERSION) {
      return VerificationResult.Rejected("إصدار النسخة الاحتياطية غير مدعوم")
    }

    val macValue = root["integrityMac"]
    val hasMac = root.containsKey("integrityMac") && macValue != null
    if (version >= CURRENT_BACKUP_VERSION || hasMac) {
      val suppliedMac = (macValue as? String)?.trim().orEmpty()
      if (suppliedMac.isEmpty()) {
        return VerificationResult.Rejected(
          "فشل التحقق: النسخة الاحتياطية تفتقد توقيع السلامة",
        )
      }
      val decodedSupplied = decodeBase64Url(suppliedMac)
        ?: return VerificationResult.Rejected(
          "فشل التحقق: تم تعديل ملف النسخة الاحتياطية أو تلف محتواه",
        )

      val unsignedMap = LinkedHashMap<String, Any?>(root.size)
      for ((k, v) in root) {
        if (k != "integrityMac") {
          unsignedMap[k] = v
        }
      }
      val expectedMac = computeMacBytes(canonicalizeValue(unsignedMap), appId)
      if (!MessageDigest.isEqual(expectedMac, decodedSupplied)) {
        return VerificationResult.Rejected(
          "فشل التحقق: تم تعديل ملف النسخة الاحتياطية أو تلف محتواه",
        )
      }
      return VerificationResult.VerifiedV2
    }

    return VerificationResult.LegacyV1Allowed
  }

  fun sanitizeSingleLineText(raw: String, maxLen: Int = MAX_TEXT_LENGTH): String {
    val cleaned = buildString(raw.length.coerceAtMost(maxLen)) {
      for (ch in raw) {
        if (length >= maxLen) break
        if (!ch.isISOControl() || ch == ' ') {
          append(ch)
        }
      }
    }
    return cleaned.trim()
  }

  fun isValidCycleKey(key: String): Boolean =
    key.length <= MAX_KEY_LENGTH && CYCLE_KEY_REGEX.matches(key)

  fun isValidIsoDate(date: String): Boolean =
    ISO_DATE_REGEX.matches(date)

  internal fun parseJsonObject(raw: String): Map<String, Any?>? {
    return try {
      val parser = PureJsonParser(raw)
      val value = parser.parseValue(depth = 0)
      parser.skipWhitespace()
      if (parser.hasMore()) return null
      @Suppress("UNCHECKED_CAST")
      value as? Map<String, Any?>
    } catch (_: Exception) {
      null
    }
  }

  private fun canonicalizeValue(value: Any?): String {
    return when (value) {
      null -> "null"
      is Map<*, *> -> {
        val sortedKeys = value.keys.filterIsInstance<String>().sorted()
        buildString {
          append('{')
          sortedKeys.forEachIndexed { index, key ->
            if (index > 0) append(',')
            append(quoteJsonString(key))
            append(':')
            append(canonicalizeValue(value[key]))
          }
          append('}')
        }
      }
      is List<*> -> {
        buildString {
          append('[')
          value.forEachIndexed { index, elem ->
            if (index > 0) append(',')
            append(canonicalizeValue(elem))
          }
          append(']')
        }
      }
      is String -> quoteJsonString(value)
      is Boolean -> value.toString()
      is Double -> {
        if (!value.isFinite()) "null"
        else if (value % 1.0 == 0.0 && value >= Long.MIN_VALUE.toDouble() && value <= Long.MAX_VALUE.toDouble()) {
          value.toLong().toString()
        } else {
          value.toString()
        }
      }
      is Number -> value.toString()
      else -> quoteJsonString(value.toString())
    }
  }

  private fun formatPrettyJson(value: Any?, indent: Int = 0): String {
    val pad = "  ".repeat(indent)
    val childPad = "  ".repeat(indent + 1)
    return when (value) {
      null -> "null"
      is Map<*, *> -> {
        if (value.isEmpty()) return "{}"
        buildString {
          append("{\n")
          val entries = value.entries.toList()
          entries.forEachIndexed { idx, (k, v) ->
            append(childPad)
            append(quoteJsonString(k.toString()))
            append(": ")
            append(formatPrettyJson(v, indent + 1))
            if (idx < entries.lastIndex) append(',')
            append('\n')
          }
          append(pad)
          append('}')
        }
      }
      is List<*> -> {
        if (value.isEmpty()) return "[]"
        buildString {
          append("[\n")
          value.forEachIndexed { idx, elem ->
            append(childPad)
            append(formatPrettyJson(elem, indent + 1))
            if (idx < value.lastIndex) append(',')
            append('\n')
          }
          append(pad)
          append(']')
        }
      }
      is String -> quoteJsonString(value)
      is Boolean -> value.toString()
      is Number -> canonicalizeValue(value)
      else -> quoteJsonString(value.toString())
    }
  }

  private fun quoteJsonString(s: String): String {
    val sb = StringBuilder(s.length + 2)
    sb.append('"')
    for (ch in s) {
      when (ch) {
        '"' -> sb.append("\\\"")
        '\\' -> sb.append("\\\\")
        '\b' -> sb.append("\\b")
        '\u000C' -> sb.append("\\f")
        '\n' -> sb.append("\\n")
        '\r' -> sb.append("\\r")
        '\t' -> sb.append("\\t")
        else -> {
          if (ch.code < 0x20) {
            sb.append(String.format("\\u%04x", ch.code))
          } else {
            sb.append(ch)
          }
        }
      }
    }
    sb.append('"')
    return sb.toString()
  }

  private fun deriveBackupKey(appId: String): ByteArray {
    val digest = MessageDigest.getInstance("SHA-256")
    val segments = listOf(
      "azkari",
      appId.ifBlank { EXPECTED_APP_ID },
      "backup-seal",
      "v2",
      "integrity-verification",
    )
    var state = ByteArray(0)
    for (round in 1..4) {
      digest.reset()
      digest.update(state)
      digest.update(round.toByte())
      for (seg in segments) {
        digest.update(0.toByte())
        digest.update(seg.toByteArray(StandardCharsets.UTF_8))
      }
      state = digest.digest()
    }
    return state
  }

  private fun computeMacBytes(canonicalPayload: String, appId: String): ByteArray {
    val key = SecretKeySpec(deriveBackupKey(appId), HMAC_ALGORITHM)
    val mac = Mac.getInstance(HMAC_ALGORITHM)
    mac.init(key)
    return mac.doFinal(canonicalPayload.toByteArray(StandardCharsets.UTF_8))
  }

  internal fun encodeBase64Url(bytes: ByteArray): String {
    val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"
    val out = StringBuilder(((bytes.size + 2) / 3) * 4)
    var i = 0
    while (i < bytes.size) {
      val b0 = bytes[i].toInt() and 0xFF
      val hasB1 = i + 1 < bytes.size
      val hasB2 = i + 2 < bytes.size
      val b1 = if (hasB1) bytes[i + 1].toInt() and 0xFF else 0
      val b2 = if (hasB2) bytes[i + 2].toInt() and 0xFF else 0

      out.append(alphabet[b0 ushr 2])
      out.append(alphabet[((b0 and 0x03) shl 4) or (b1 ushr 4)])
      if (hasB1) out.append(alphabet[((b1 and 0x0F) shl 2) or (b2 ushr 6)])
      if (hasB2) out.append(alphabet[b2 and 0x3F])
      i += 3
    }
    return out.toString()
  }

  internal fun decodeBase64Url(input: String): ByteArray? {
    if (input.isEmpty() || input.length > 128) return null
    val lookup = IntArray(128) { -1 }
    val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"
    for (idx in alphabet.indices) {
      lookup[alphabet[idx].code] = idx
    }
    val mod = input.length % 4
    if (mod == 1) return null

    val out = ByteArray((input.length * 3) / 4)
    var outIdx = 0
    var i = 0
    while (i < input.length) {
      val c0 = input.getOrNull(i)?.code?.takeIf { it < 128 }?.let { lookup[it] } ?: -1
      val c1 = input.getOrNull(i + 1)?.code?.takeIf { it < 128 }?.let { lookup[it] } ?: -1
      if (c0 < 0 || c1 < 0) return null

      val hasC2 = i + 2 < input.length
      val hasC3 = i + 3 < input.length
      val c2 = if (hasC2) input[i + 2].code.takeIf { it < 128 }?.let { lookup[it] } ?: -1 else 0
      val c3 = if (hasC3) input[i + 3].code.takeIf { it < 128 }?.let { lookup[it] } ?: -1 else 0
      if (c2 < 0 || c3 < 0) return null

      out[outIdx++] = ((c0 shl 2) or (c1 ushr 4)).toByte()
      if (hasC2) {
        out[outIdx++] = (((c1 and 0x0F) shl 4) or (c2 ushr 2)).toByte()
      }
      if (hasC3) {
        out[outIdx++] = (((c2 and 0x03) shl 6) or c3).toByte()
      }
      i += 4
    }
    return out.copyOf(outIdx)
  }

  private class PureJsonParser(private val src: String) {
    private var idx = 0

    fun hasMore(): Boolean = idx < src.length

    fun skipWhitespace() {
      while (idx < src.length) {
        val c = src[idx]
        if (c == ' ' || c == '\n' || c == '\r' || c == '\t') idx++ else break
      }
    }

    fun parseValue(depth: Int): Any? {
      if (depth > 16) throw IllegalArgumentException("JSON too deeply nested")
      skipWhitespace()
      if (idx >= src.length) throw IllegalArgumentException("Unexpected end of JSON")
      return when (val c = src[idx]) {
        '{' -> parseObject(depth)
        '[' -> parseArray(depth)
        '"' -> parseString()
        't', 'f' -> parseBoolean()
        'n' -> parseNull()
        '-', in '0'..'9' -> parseNumber()
        else -> throw IllegalArgumentException("Unexpected char '$c'")
      }
    }

    private fun parseObject(depth: Int): Map<String, Any?> {
      idx++ // consume '{'
      val map = LinkedHashMap<String, Any?>()
      skipWhitespace()
      if (idx < src.length && src[idx] == '}') {
        idx++
        return map
      }
      while (true) {
        skipWhitespace()
        if (idx >= src.length || src[idx] != '"') {
          throw IllegalArgumentException("Expected object key")
        }
        val key = parseString()
        skipWhitespace()
        if (idx >= src.length || src[idx] != ':') {
          throw IllegalArgumentException("Expected ':'")
        }
        idx++
        val value = parseValue(depth + 1)
        map[key] = value
        skipWhitespace()
        if (idx >= src.length) throw IllegalArgumentException("Unterminated object")
        when (src[idx]) {
          ',' -> idx++
          '}' -> {
            idx++
            return map
          }
          else -> throw IllegalArgumentException("Expected ',' or '}'")
        }
      }
    }

    private fun parseArray(depth: Int): List<Any?> {
      idx++ // consume '['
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
          else -> throw IllegalArgumentException("Expected ',' or ']'")
        }
      }
    }

    private fun parseString(): String {
      idx++ // consume opening '"'
      val sb = StringBuilder()
      while (idx < src.length) {
        val c = src[idx++]
        when (c) {
          '"' -> return sb.toString()
          '\\' -> {
            if (idx >= src.length) throw IllegalArgumentException("Unterminated escape")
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
                if (idx + 4 > src.length) throw IllegalArgumentException("Bad unicode escape")
                val hex = src.substring(idx, idx + 4)
                idx += 4
                sb.append(hex.toInt(16).toChar())
              }
              else -> throw IllegalArgumentException("Unknown escape '\\$esc'")
            }
          }
          else -> sb.append(c)
        }
      }
      throw IllegalArgumentException("Unterminated string")
    }

    private fun parseBoolean(): Boolean {
      return if (src.startsWith("true", idx)) {
        idx += 4
        true
      } else if (src.startsWith("false", idx)) {
        idx += 5
        false
      } else {
        throw IllegalArgumentException("Invalid boolean")
      }
    }

    private fun parseNull(): Any? {
      if (src.startsWith("null", idx)) {
        idx += 4
        return null
      }
      throw IllegalArgumentException("Invalid null")
    }

    private fun parseNumber(): Number {
      val start = idx
      var isFloat = false
      if (src[idx] == '-') idx++
      if (idx >= src.length || src[idx] !in '0'..'9') {
        throw IllegalArgumentException("Invalid number")
      }
      while (idx < src.length && src[idx] in '0'..'9') idx++
      if (idx < src.length && src[idx] == '.') {
        isFloat = true
        idx++
        if (idx >= src.length || src[idx] !in '0'..'9') {
          throw IllegalArgumentException("Invalid fraction")
        }
        while (idx < src.length && src[idx] in '0'..'9') idx++
      }
      if (idx < src.length && (src[idx] == 'e' || src[idx] == 'E')) {
        isFloat = true
        idx++
        if (idx < src.length && (src[idx] == '+' || src[idx] == '-')) idx++
        if (idx >= src.length || src[idx] !in '0'..'9') {
          throw IllegalArgumentException("Invalid exponent")
        }
        while (idx < src.length && src[idx] in '0'..'9') idx++
      }
      val numStr = src.substring(start, idx)
      return if (isFloat) {
        numStr.toDouble()
      } else {
        numStr.toLongOrNull() ?: numStr.toDouble()
      }
    }
  }
}
