package com.example.audio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.util.LruCache
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.createBitmap
import com.example.R
import com.example.model.toArabicIndicDigits
import kotlin.math.cos
import kotlin.math.sin

/**
 * Generates crisp 512x512 Surah cover artwork purely on-device using Canvas:
 * - Gradient background from active theme colors
 * - Subtle Islamic 8-point geometric pattern drawn procedurally
 * - Surah name rendered with bundled Amiri Quran font (graceful fallback if unavailable)
 * - Cached in memory only (LruCache). Always falls back safely to the app launcher icon on error.
 * Must be called from a background thread (Dispatchers.Default / IO).
 */
object SurahArtworkGenerator {

  private const val ARTWORK_SIZE_PX = 512
  private const val MAX_CACHE_ENTRIES = 16

  private val cache = object : LruCache<String, Bitmap>(MAX_CACHE_ENTRIES) {}

  fun getOrGenerate(
    context: Context,
    surahId: Int,
    surahNameAr: String,
    primaryColorArgb: Int,
    primaryDarkColorArgb: Int,
    accentColorArgb: Int,
  ): Bitmap? {
    val key = QuranMediaNotificationLogic.artworkCacheKey(
      surahId = surahId,
      surahNameAr = surahNameAr,
      primaryColorArgb = primaryColorArgb,
      accentColorArgb = accentColorArgb,
    )
    synchronized(cache) {
      cache.get(key)?.takeIf { !it.isRecycled }?.let { return it }
    }

    val generated = try {
      renderArtworkBitmap(
        context = context,
        surahId = surahId,
        surahNameAr = surahNameAr,
        primaryColorArgb = primaryColorArgb,
        primaryDarkColorArgb = primaryDarkColorArgb,
        accentColorArgb = accentColorArgb,
      )
    } catch (_: Throwable) {
      null
    }

    if (generated != null) {
      synchronized(cache) {
        cache.put(key, generated)
      }
      return generated
    }

    return runCatching {
      BitmapFactory.decodeResource(context.resources, R.mipmap.ic_launcher)
    }.getOrNull()
  }

  private fun renderArtworkBitmap(
    context: Context,
    surahId: Int,
    surahNameAr: String,
    primaryColorArgb: Int,
    primaryDarkColorArgb: Int,
    accentColorArgb: Int,
  ): Bitmap {
    val size = ARTWORK_SIZE_PX
    val bitmap = createBitmap(size, size)
    val canvas = Canvas(bitmap)

    // 1. Gradient background
    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      shader = LinearGradient(
        0f,
        0f,
        size.toFloat(),
        size.toFloat(),
        intArrayOf(primaryDarkColorArgb, primaryColorArgb, darkenColor(primaryDarkColorArgb, 0.72f)),
        floatArrayOf(0f, 0.55f, 1f),
        Shader.TileMode.CLAMP,
      )
    }
    canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), bgPaint)

    // 2. Subtle Islamic 8-point geometric star pattern
    val patternColor = Color.argb(30, Color.red(accentColorArgb), Color.green(accentColorArgb), Color.blue(accentColorArgb))
    val patternPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = patternColor
      style = Paint.Style.STROKE
      strokeWidth = 2.5f
    }
    val center = size / 2f
    drawEightPointStar(canvas, center, center, size * 0.42f, patternPaint)
    drawEightPointStar(canvas, center, center, size * 0.34f, patternPaint)

    // Corner decorative geometric rings
    val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.argb(24, 255, 255, 255)
      style = Paint.Style.STROKE
      strokeWidth = 2f
    }
    canvas.drawCircle(center, center, size * 0.46f, ringPaint)

    // Subtle double frame around artwork
    val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.argb(60, Color.red(accentColorArgb), Color.green(accentColorArgb), Color.blue(accentColorArgb))
      style = Paint.Style.STROKE
      strokeWidth = 3f
    }
    canvas.drawRoundRect(RectF(24f, 24f, size - 24f, size - 24f), 40f, 40f, framePaint)

    // 3. Load bundled Amiri Quran font safely with fallback
    val quranTypeface = runCatching {
      ResourcesCompat.getFont(context, R.font.amiri_quran)
    }.getOrNull() ?: Typeface.DEFAULT_BOLD
    val labelTypeface = runCatching {
      ResourcesCompat.getFont(context, R.font.cairo)
    }.getOrNull() ?: Typeface.DEFAULT_BOLD

    // 4. Surah number pill at top
    if (surahId in 1..114) {
      val pillText = "سورة رقم ${toArabicIndicDigits(surahId)}"
      val pillTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = accentColorArgb
        textSize = 24f
        textAlign = Paint.Align.CENTER
        typeface = labelTypeface
      }
      val pillWidth = pillTextPaint.measureText(pillText) + 52f
      val pillTop = 108f
      val pillRect = RectF(center - pillWidth / 2f, pillTop, center + pillWidth / 2f, pillTop + 50f)
      val pillBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(64, 0, 0, 0)
        style = Paint.Style.FILL
      }
      canvas.drawRoundRect(pillRect, 25f, 25f, pillBgPaint)
      canvas.drawRoundRect(pillRect, 25f, 25f, framePaint)
      val baseline = pillRect.centerY() - (pillTextPaint.descent() + pillTextPaint.ascent()) / 2f
      canvas.drawText(pillText, center, baseline, pillTextPaint)
    }

    // 5. Main Surah name centered in Amiri Quran
    val displayTitle = QuranMediaNotificationLogic.safeArtworkTitle(surahNameAr)
    val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.WHITE
      textAlign = Paint.Align.CENTER
      typeface = quranTypeface
      textSize = if (displayTitle.length > 14) 56f else 68f
      setShadowLayer(12f, 0f, 4f, Color.argb(150, 0, 0, 0))
    }
    val titleY = center - (titlePaint.descent() + titlePaint.ascent()) / 2f + 16f
    canvas.drawText(displayTitle, center, titleY, titlePaint)

    // 6. Bottom subtitle: القرآن الكريم
    val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.argb(215, 255, 255, 255)
      textSize = 26f
      textAlign = Paint.Align.CENTER
      typeface = labelTypeface
    }
    canvas.drawText(QuranMediaNotificationLogic.ALBUM_TITLE_AR, center, size - 78f, subtitlePaint)

    return bitmap
  }

  private fun drawEightPointStar(
    canvas: Canvas,
    cx: Float,
    cy: Float,
    radius: Float,
    paint: Paint,
  ) {
    val path = Path()
    for (square in 0..1) {
      val offsetAngle = square * (Math.PI / 4.0)
      for (corner in 0 until 4) {
        val angle = offsetAngle + corner * (Math.PI / 2.0)
        val x = cx + (radius * cos(angle)).toFloat()
        val y = cy + (radius * sin(angle)).toFloat()
        if (corner == 0) path.moveTo(x, y) else path.lineTo(x, y)
      }
      path.close()
    }
    canvas.drawPath(path, paint)
  }

  private fun darkenColor(color: Int, factor: Float): Int {
    val r = (Color.red(color) * factor).toInt().coerceIn(0, 255)
    val g = (Color.green(color) * factor).toInt().coerceIn(0, 255)
    val b = (Color.blue(color) * factor).toInt().coerceIn(0, 255)
    return Color.argb(Color.alpha(color), r, g, b)
  }
}
