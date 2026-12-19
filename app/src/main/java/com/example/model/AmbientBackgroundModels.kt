package com.example.model

import androidx.compose.runtime.Immutable

enum class AmbientBackgroundKind {
  BUILT_IN_DRAWABLE,
  BUILT_IN_GRADIENT,
  CUSTOM_IMAGE,
}

@Immutable
data class AmbientBackgroundItem(
  val id: String,
  val titleAr: String,
  val kind: AmbientBackgroundKind,
  val drawableKey: String? = null,
  val fileName: String? = null,
  val isCustom: Boolean = false,
  val addedAtMillis: Long = 0L,
)

object BuiltInAmbientBackgrounds {
  const val DEFAULT_ID = "builtin_night_sky"
  const val DRAWABLE_NIGHT_SKY = "img_ambient_night_sky"
  const val DRAWABLE_LANTERN = "img_ambient_lantern"
  const val DRAWABLE_GEOMETRIC = "img_ambient_geometric"
  const val GRADIENT_WARM_DARK = "gradient_warm_dark"

  val all: List<AmbientBackgroundItem> = listOf(
    AmbientBackgroundItem(
      id = "builtin_night_sky",
      titleAr = "سماء الليل",
      kind = AmbientBackgroundKind.BUILT_IN_DRAWABLE,
      drawableKey = DRAWABLE_NIGHT_SKY,
      isCustom = false,
    ),
    AmbientBackgroundItem(
      id = "builtin_lantern",
      titleAr = "فانوس المسجد",
      kind = AmbientBackgroundKind.BUILT_IN_DRAWABLE,
      drawableKey = DRAWABLE_LANTERN,
      isCustom = false,
    ),
    AmbientBackgroundItem(
      id = "builtin_geometric",
      titleAr = "زخرفة إسلامية",
      kind = AmbientBackgroundKind.BUILT_IN_DRAWABLE,
      drawableKey = DRAWABLE_GEOMETRIC,
      isCustom = false,
    ),
    AmbientBackgroundItem(
      id = "builtin_warm_gradient",
      titleAr = "تدرج داكن دافئ",
      kind = AmbientBackgroundKind.BUILT_IN_GRADIENT,
      drawableKey = GRADIENT_WARM_DARK,
      isCustom = false,
    ),
  )

  fun findById(id: String): AmbientBackgroundItem? = all.firstOrNull { it.id == id }
}

@Immutable
data class AmbientBackgroundState(
  val activeId: String = BuiltInAmbientBackgrounds.DEFAULT_ID,
  val customBackgrounds: List<AmbientBackgroundItem> = emptyList(),
  val isSavingImage: Boolean = false,
  val errorMessage: String? = null,
) {
  val allItems: List<AmbientBackgroundItem>
    get() = BuiltInAmbientBackgrounds.all + customBackgrounds

  fun activeItem(): AmbientBackgroundItem {
    return BuiltInAmbientBackgrounds.findById(activeId)
      ?: customBackgrounds.firstOrNull { it.id == activeId }
      ?: BuiltInAmbientBackgrounds.all.first()
  }

  fun hasBackground(id: String): Boolean {
    return BuiltInAmbientBackgrounds.findById(id) != null ||
      customBackgrounds.any { it.id == id }
  }
}

object AmbientBackgroundSerializer {
  private val SafeFileNameRegex = Regex("^[a-zA-Z0-9._-]+\\.(jpg|jpeg|png|webp)$", RegexOption.IGNORE_CASE)

  fun isSafeCustomFileName(fileName: String?): Boolean {
    if (fileName.isNullOrBlank()) return false
    if (fileName.contains('/') || fileName.contains('\\') || fileName.contains("..")) return false
    return SafeFileNameRegex.matches(fileName)
  }

  fun encodeCustomBackgroundsJson(items: List<AmbientBackgroundItem>): String {
    return buildString {
      append('[')
      var first = true
      for (item in items) {
        if (!item.isCustom || !isSafeCustomFileName(item.fileName)) continue
        if (!first) append(',')
        first = false
        append("{\"id\":\"")
        append(escapeJson(item.id))
        append("\",\"titleAr\":\"")
        append(escapeJson(item.titleAr))
        append("\",\"fileName\":\"")
        append(escapeJson(item.fileName.orEmpty()))
        append("\",\"addedAtMillis\":")
        append(item.addedAtMillis)
        append('}')
      }
      append(']')
    }
  }

  fun decodeCustomBackgroundsJson(raw: String?): List<AmbientBackgroundItem> {
    if (raw.isNullOrBlank()) return emptyList()
    return try {
      val trimmed = raw.trim()
      if (!trimmed.startsWith('[') || !trimmed.endsWith(']')) return emptyList()
      val objects = splitTopLevelObjects(trimmed.substring(1, trimmed.length - 1))
      buildList {
        for (objText in objects) {
          val fields = parseFlatObject(objText)
          val id = fields["id"].orEmpty().trim()
          val fileName = fields["fileName"].orEmpty().trim()
          if (id.isBlank() || !isSafeCustomFileName(fileName)) continue
          val title = fields["titleAr"].orEmpty().trim().ifBlank { "خلفية مخصصة" }
          val addedAt = fields["addedAtMillis"]?.toLongOrNull() ?: 0L
          add(
            AmbientBackgroundItem(
              id = id,
              titleAr = title,
              kind = AmbientBackgroundKind.CUSTOM_IMAGE,
              fileName = fileName,
              isCustom = true,
              addedAtMillis = addedAt,
            ),
          )
        }
      }
    } catch (_: Exception) {
      emptyList()
    }
  }

  private fun escapeJson(value: String): String = buildString(value.length) {
    for (ch in value) {
      when (ch) {
        '\\' -> append("\\\\")
        '"' -> append("\\\"")
        '\n' -> append("\\n")
        '\r' -> append("\\r")
        '\t' -> append("\\t")
        else -> append(ch)
      }
    }
  }

  private fun unescapeJson(value: String): String = buildString(value.length) {
    var i = 0
    while (i < value.length) {
      val ch = value[i]
      if (ch == '\\' && i + 1 < value.length) {
        when (val next = value[i + 1]) {
          '\\' -> append('\\')
          '"' -> append('"')
          'n' -> append('\n')
          'r' -> append('\r')
          't' -> append('\t')
          'u' -> {
            if (i + 5 < value.length) {
              val hex = value.substring(i + 2, i + 6)
              hex.toIntOrNull(16)?.let { append(it.toChar()) }
              i += 4
            }
          }
          else -> append(next)
        }
        i += 2
      } else {
        append(ch)
        i += 1
      }
    }
  }

  private fun splitTopLevelObjects(content: String): List<String> {
    val results = mutableListOf<String>()
    var inString = false
    var escaped = false
    var depth = 0
    var start = -1
    for (i in content.indices) {
      val ch = content[i]
      if (escaped) {
        escaped = false
        continue
      }
      if (inString) {
        if (ch == '\\') escaped = true
        else if (ch == '"') inString = false
        continue
      }
      when (ch) {
        '"' -> inString = true
        '{' -> {
          if (depth == 0) start = i
          depth += 1
        }
        '}' -> {
          depth -= 1
          if (depth == 0 && start >= 0) {
            results.add(content.substring(start + 1, i))
            start = -1
          }
        }
      }
    }
    return results
  }

  private fun parseFlatObject(body: String): Map<String, String> {
    val map = mutableMapOf<String, String>()
    var i = 0
    while (i < body.length) {
      while (i < body.length && (body[i].isWhitespace() || body[i] == ',')) i++
      if (i >= body.length || body[i] != '"') break
      val (key, afterKey) = readJsonString(body, i)
      i = afterKey
      while (i < body.length && (body[i].isWhitespace() || body[i] == ':')) i++
      if (i >= body.length) break
      if (body[i] == '"') {
        val (value, afterVal) = readJsonString(body, i)
        map[key] = value
        i = afterVal
      } else {
        val valStart = i
        while (i < body.length && body[i] != ',') i++
        map[key] = body.substring(valStart, i).trim()
      }
    }
    return map
  }

  private fun readJsonString(text: String, startQuote: Int): Pair<String, Int> {
    var i = startQuote + 1
    val sb = StringBuilder()
    var escaped = false
    while (i < text.length) {
      val ch = text[i]
      if (escaped) {
        sb.append('\\').append(ch)
        escaped = false
      } else if (ch == '\\') {
        escaped = true
      } else if (ch == '"') {
        return unescapeJson(sb.toString()) to (i + 1)
      } else {
        sb.append(ch)
      }
      i++
    }
    return unescapeJson(sb.toString()) to text.length
  }
}
