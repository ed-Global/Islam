package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.DoorFront
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Healing
import androidx.compose.material.icons.rounded.Mosque
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Stars
import androidx.compose.material.icons.rounded.VolunteerActivism
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalAzkarColors

@Composable
fun ArabesqueHeaderBackground(
  modifier: Modifier = Modifier,
) {
  val primary = MaterialTheme.colorScheme.primary
  val primaryDark = LocalAzkarColors.current.primaryDark
  val accent = LocalAzkarColors.current.accent

  Box(
    modifier = modifier.drawWithCache {
      val widthPx = size.width.toInt().coerceAtLeast(1)
      val heightPx = size.height.toInt().coerceAtLeast(1)
      val bitmap = ImageBitmap(widthPx, heightPx)
      val canvas = Canvas(bitmap)
      val drawScope = CanvasDrawScope()

      val gradientBrush = Brush.linearGradient(colors = listOf(primaryDark, primary))
      val step = 68.dp.toPx()
      val radius = step * 0.28f
      val half = (radius * 1.42f) / 2f
      val stroke = Stroke(width = 1.2.dp.toPx())
      val patternColor = Color.White.copy(alpha = 0.08f)
      val accentDot = accent.copy(alpha = 0.14f)
      val dotRadius = 2.dp.toPx()

      val unitSquare = Path().apply {
        moveTo(-half, -half)
        lineTo(half, -half)
        lineTo(half, half)
        lineTo(-half, half)
        close()
      }
      val rotatedSquare = Path().apply {
        addPath(unitSquare)
        transform(Matrix().apply { rotateZ(45f) })
      }
      val starTemplate = Path().apply {
        addPath(unitSquare)
        addPath(rotatedSquare)
      }
      val combinedStarsPath = Path()
      val dots = mutableListOf<Offset>()

      var y = 0f
      var row = 0
      while (y < size.height + step) {
        var x = if (row % 2 == 0) 0f else step / 2f
        while (x < size.width + step) {
          combinedStarsPath.addPath(starTemplate, Offset(x, y))
          dots.add(Offset(x, y))
          x += step
        }
        y += step * 0.72f
        row++
      }

      drawScope.draw(
        density = this,
        layoutDirection = layoutDirection,
        canvas = canvas,
        size = Size(widthPx.toFloat(), heightPx.toFloat()),
      ) {
        drawRect(brush = gradientBrush)
        drawPath(path = combinedStarsPath, color = patternColor, style = stroke)
        for (dot in dots) {
          drawCircle(color = accentDot, radius = dotRadius, center = dot)
        }
      }

      onDrawBehind {
        drawImage(bitmap)
      }
    }
  )
}

@Composable
fun CircularProgressCounterButton(
  remaining: Int,
  total: Int,
  isCompleted: Boolean,
  label: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  size: Dp = 128.dp,
  testTag: String = "counter_tap_button",
) {
  val interactionSource = remember { MutableInteractionSource() }
  val isPressed by interactionSource.collectIsPressedAsState()
  val scale by animateFloatAsState(
    targetValue = if (isPressed) 0.93f else 1f,
    animationSpec = spring(),
    label = "tap_scale",
  )

  val progressFraction = if (total > 0) {
    ((total - remaining).toFloat() / total.toFloat()).coerceIn(0f, 1f)
  } else {
    0f
  }
  val animatedProgress by animateFloatAsState(
    targetValue = progressFraction,
    animationSpec = spring(),
    label = "ring_progress",
  )

  val primaryColor = MaterialTheme.colorScheme.primary
  val accentColor = LocalAzkarColors.current.accent
  val trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)

  Box(
    modifier = modifier
      .size(size)
      .scale(scale)
      .clip(CircleShape)
      .clickable(
        interactionSource = interactionSource,
        indication = androidx.compose.material3.ripple(bounded = true),
        role = Role.Button,
        onClick = onClick,
      )
      .testTag(testTag),
    contentAlignment = Alignment.Center,
  ) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .drawWithCache {
          val stroke = Stroke(width = 8.dp.toPx(), cap = StrokeCap.Round)
          val inset = stroke.width / 2f + 2.dp.toPx()
          val topLeft = Offset(inset, inset)
          val arcSize = Size(this.size.width - inset * 2, this.size.height - inset * 2)
          val activeColor = if (isCompleted) accentColor else primaryColor

          onDrawBehind {
            drawArc(
              color = trackColor,
              startAngle = 0f,
              sweepAngle = 360f,
              useCenter = false,
              topLeft = topLeft,
              size = arcSize,
              style = stroke,
            )

            drawArc(
              color = activeColor,
              startAngle = -90f,
              sweepAngle = 360f * animatedProgress,
              useCenter = false,
              topLeft = topLeft,
              size = arcSize,
              style = stroke,
            )
          }
        },
    )

    Surface(
      modifier = Modifier.size(size - 24.dp),
      shape = CircleShape,
      color = if (isCompleted) accentColor.copy(alpha = 0.16f) else primaryColor.copy(alpha = 0.08f),
    ) {
      Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        if (isCompleted) {
          Icon(
            imageVector = Icons.Rounded.Check,
            contentDescription = "مكتمل",
            tint = primaryColor,
            modifier = Modifier.size(34.dp),
          )
          Text(
            text = "تم",
            style = MaterialTheme.typography.labelLarge,
            color = primaryColor,
          )
        } else {
          Text(
            text = remaining.toString(),
            fontSize = 32.sp,
            fontWeight = FontWeight.Bold,
            color = primaryColor,
          )
          Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = LocalAzkarColors.current.mutedText,
          )
        }
      }
    }
  }
}

fun categoryIcon(categoryId: String): ImageVector {
  return when (categoryId) {
    "morning" -> Icons.Rounded.WbSunny
    "evening" -> Icons.Rounded.NightsStay
    "after_prayer" -> Icons.Rounded.Mosque
    "sleep" -> Icons.Rounded.Bedtime
    "wake_up" -> Icons.Rounded.WbTwilight
    "istighfar" -> Icons.Rounded.Favorite
    "home_exit" -> Icons.Rounded.DoorFront
    "mosque_adhan" -> Icons.AutoMirrored.Rounded.VolumeUp
    "food_clothes" -> Icons.Rounded.Restaurant
    "relief_healing" -> Icons.Rounded.Healing
    "travel_nature" -> Icons.Rounded.Cloud
    "hadith_duas" -> Icons.AutoMirrored.Rounded.MenuBook
    "prayer_duas" -> Icons.Rounded.VolunteerActivism
    "quran_duas" -> Icons.Rounded.AutoStories
    "social_manners" -> Icons.Rounded.Groups
    "hadith_virtues" -> Icons.Rounded.Stars
    "hajj_fasting" -> Icons.Rounded.Explore
    else -> Icons.Rounded.AutoAwesome
  }
}
