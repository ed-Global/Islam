package com.example.ui.components

import android.graphics.Bitmap
import android.net.Uri
import android.util.LruCache
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AmbientBackgroundItem
import com.example.model.AmbientBackgroundKind
import com.example.model.AmbientBackgroundState
import com.example.model.BuiltInAmbientBackgrounds
import com.example.ui.theme.LocalAzkarColors

private object AmbientImageBitmapCache {
  private val cache = object : LruCache<String, ImageBitmap>(8) {}

  fun get(key: String): ImageBitmap? = cache.get(key)

  fun put(key: String, bitmap: ImageBitmap) {
    cache.put(key, bitmap)
  }

  fun remove(key: String) {
    cache.remove(key)
  }
}

private fun resolveBuiltInDrawableRes(drawableKey: String?): Int? = when (drawableKey) {
  BuiltInAmbientBackgrounds.DRAWABLE_NIGHT_SKY -> R.drawable.img_ambient_night_sky
  BuiltInAmbientBackgrounds.DRAWABLE_LANTERN -> R.drawable.img_ambient_lantern
  BuiltInAmbientBackgrounds.DRAWABLE_GEOMETRIC -> R.drawable.img_ambient_geometric
  else -> null
}

@Composable
private fun rememberCustomAmbientImageBitmap(
  fileName: String?,
  loadCustomBitmap: suspend (String) -> Bitmap?,
): ImageBitmap? {
  var imageBitmap by remember(fileName) {
    mutableStateOf(fileName?.let { AmbientImageBitmapCache.get(it) })
  }
  LaunchedEffect(fileName) {
    if (fileName.isNullOrBlank()) {
      imageBitmap = null
      return@LaunchedEffect
    }
    val cached = AmbientImageBitmapCache.get(fileName)
    if (cached != null) {
      imageBitmap = cached
      return@LaunchedEffect
    }
    val loaded = loadCustomBitmap(fileName)?.asImageBitmap()
    if (loaded != null) {
      AmbientImageBitmapCache.put(fileName, loaded)
      imageBitmap = loaded
    }
  }
  return imageBitmap
}

@Composable
fun AmbientBackgroundRenderer(
  item: AmbientBackgroundItem,
  loadCustomBitmap: suspend (String) -> Bitmap?,
  animateMotion: Boolean,
  showReadabilityOverlay: Boolean = true,
  modifier: Modifier = Modifier,
) {
  val motionScale: Float
  val motionTranslateX: Float
  val motionTranslateY: Float

  if (animateMotion) {
    val infinite = rememberInfiniteTransition(label = "ambient_motion")
    motionScale = infinite.animateFloat(
      initialValue = 1.0f,
      targetValue = 1.09f,
      animationSpec = infiniteRepeatable(
        animation = tween(durationMillis = 28_000, easing = FastOutSlowInEasing),
        repeatMode = RepeatMode.Reverse,
      ),
      label = "ambient_scale",
    ).value
    motionTranslateX = infinite.animateFloat(
      initialValue = -16f,
      targetValue = 16f,
      animationSpec = infiniteRepeatable(
        animation = tween(durationMillis = 36_000, easing = LinearEasing),
        repeatMode = RepeatMode.Reverse,
      ),
      label = "ambient_tx",
    ).value
    motionTranslateY = infinite.animateFloat(
      initialValue = -10f,
      targetValue = 10f,
      animationSpec = infiniteRepeatable(
        animation = tween(durationMillis = 31_000, easing = LinearEasing),
        repeatMode = RepeatMode.Reverse,
      ),
      label = "ambient_ty",
    ).value
  } else {
    motionScale = 1.0f
    motionTranslateX = 0f
    motionTranslateY = 0f
  }

  Box(
    modifier = modifier
      .fillMaxSize()
      .background(Color(0xFF071612)),
  ) {
    Crossfade(
      targetState = item,
      animationSpec = tween(durationMillis = 650),
      label = "ambient_crossfade",
      modifier = Modifier.fillMaxSize(),
    ) { currentItem ->
      val motionModifier = Modifier
        .fillMaxSize()
        .graphicsLayer {
          scaleX = motionScale
          scaleY = motionScale
          translationX = motionTranslateX
          translationY = motionTranslateY
        }

      when (currentItem.kind) {
        AmbientBackgroundKind.BUILT_IN_GRADIENT -> {
          WarmDarkEmeraldGradientBackground(
            animateGlow = animateMotion,
            modifier = Modifier.fillMaxSize(),
          )
        }
        AmbientBackgroundKind.BUILT_IN_DRAWABLE -> {
          val resId = resolveBuiltInDrawableRes(currentItem.drawableKey)
          if (resId != null) {
            Image(
              painter = painterResource(id = resId),
              contentDescription = null,
              contentScale = ContentScale.Crop,
              modifier = motionModifier,
            )
          } else {
            WarmDarkEmeraldGradientBackground(
              animateGlow = animateMotion,
              modifier = Modifier.fillMaxSize(),
            )
          }
        }
        AmbientBackgroundKind.CUSTOM_IMAGE -> {
          val customBitmap = rememberCustomAmbientImageBitmap(
            fileName = currentItem.fileName,
            loadCustomBitmap = loadCustomBitmap,
          )
          if (customBitmap != null) {
            Image(
              bitmap = customBitmap,
              contentDescription = null,
              contentScale = ContentScale.Crop,
              modifier = motionModifier,
            )
          } else {
            WarmDarkEmeraldGradientBackground(
              animateGlow = animateMotion,
              modifier = Modifier.fillMaxSize(),
            )
          }
        }
      }
    }

    if (showReadabilityOverlay) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(
            Brush.verticalGradient(
              colors = listOf(
                Color(0x8A050E0B),
                Color(0x4D050E0B),
                Color(0x6B050E0B),
                Color(0xBA040B09),
              ),
            ),
          ),
      )
    }
  }
}

@Composable
private fun WarmDarkEmeraldGradientBackground(
  animateGlow: Boolean,
  modifier: Modifier = Modifier,
) {
  val glowShift = if (animateGlow) {
    val infinite = rememberInfiniteTransition(label = "warm_gradient_glow")
    infinite.animateFloat(
      initialValue = 0f,
      targetValue = 1f,
      animationSpec = infiniteRepeatable(
        animation = tween(durationMillis = 20_000, easing = FastOutSlowInEasing),
        repeatMode = RepeatMode.Reverse,
      ),
      label = "warm_glow_shift",
    ).value
  } else {
    0.5f
  }

  Box(
    modifier = modifier
      .background(
        Brush.linearGradient(
          colors = listOf(
            Color(0xFF061511),
            Color(0xFF0B2720),
            Color(0xFF142A22),
            Color(0xFF091310),
          ),
          start = Offset(0f, 0f),
          end = Offset(1000f, 1800f),
        ),
      )
      .background(
        Brush.radialGradient(
          colors = listOf(
            Color(0x38C79B46),
            Color(0x160E6B4F),
            Color.Transparent,
          ),
          center = Offset(
            x = 260f + glowShift * 420f,
            y = 420f + glowShift * 360f,
          ),
          radius = 900f,
        ),
      )
      .background(
        Brush.radialGradient(
          colors = listOf(
            Color(0x281B6A50),
            Color.Transparent,
          ),
          center = Offset(
            x = 760f - glowShift * 340f,
            y = 1150f - glowShift * 260f,
          ),
          radius = 850f,
        ),
      ),
  )
}

@Composable
fun AmbientBackgroundPickerContent(
  state: AmbientBackgroundState,
  onSelectBackground: (String) -> Unit,
  onAddCustomImage: (Uri) -> Unit,
  onDeleteCustomImage: (String) -> Unit,
  onClearError: () -> Unit,
  loadCustomBitmap: suspend (String) -> Bitmap?,
  isDarkSheetSurface: Boolean = false,
  modifier: Modifier = Modifier,
) {
  val extended = LocalAzkarColors.current
  val gold = extended.gold
  val titleColor = if (isDarkSheetSurface) Color.White else MaterialTheme.colorScheme.onSurface
  val mutedColor = if (isDarkSheetSurface) Color.White.copy(alpha = 0.72f) else extended.mutedText

  var pendingDelete by remember { mutableStateOf<AmbientBackgroundItem?>(null) }

  val photoPickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia(),
  ) { uri ->
    if (uri != null) {
      onAddCustomImage(uri)
    }
  }

  pendingDelete?.let { itemToDelete ->
    AlertDialog(
      onDismissRequest = { pendingDelete = null },
      title = { Text("حذف الخلفية") },
      text = { Text("هل تريد حذف الصورة المخصصة «${itemToDelete.titleAr}» من الجهاز؟") },
      confirmButton = {
        TextButton(
          onClick = {
            itemToDelete.fileName?.let { AmbientImageBitmapCache.remove(it) }
            onDeleteCustomImage(itemToDelete.id)
            pendingDelete = null
          },
          colors = ButtonDefaults.textButtonColors(
            contentColor = MaterialTheme.colorScheme.error,
          ),
        ) {
          Text("حذف")
        }
      },
      dismissButton = {
        TextButton(onClick = { pendingDelete = null }) {
          Text("إلغاء")
        }
      },
    )
  }

  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "الخلفية النشطة: ${state.activeItem().titleAr}",
          style = MaterialTheme.typography.bodyMedium,
          fontWeight = FontWeight.SemiBold,
          color = titleColor,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = "تُحفظ الصور محلياً على جهازك وتعمل بدون إنترنت",
          style = MaterialTheme.typography.bodySmall,
          color = mutedColor,
        )
      }

      Spacer(modifier = Modifier.width(8.dp))

      FilledTonalButton(
        onClick = {
          photoPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
          )
        },
        enabled = !state.isSavingImage,
        shape = RoundedCornerShape(12.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        colors = if (isDarkSheetSurface) {
          ButtonDefaults.filledTonalButtonColors(
            containerColor = gold.copy(alpha = 0.22f),
            contentColor = Color.White,
          )
        } else {
          ButtonDefaults.filledTonalButtonColors()
        },
        modifier = Modifier
          .height(48.dp)
          .testTag("ambient_add_custom_image_button"),
      ) {
        if (state.isSavingImage) {
          CircularProgressIndicator(
            strokeWidth = 2.dp,
            color = if (isDarkSheetSurface) Color.White else MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
          )
        } else {
          Icon(
            imageVector = Icons.Rounded.AddPhotoAlternate,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
        }
        Spacer(modifier = Modifier.width(6.dp))
        Text("إضافة صورة", fontWeight = FontWeight.SemiBold)
      }
    }

    if (!state.errorMessage.isNullOrBlank()) {
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = state.errorMessage,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.weight(1f),
          )
          IconButton(
            onClick = onClearError,
            modifier = Modifier.size(48.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.Close,
              contentDescription = "إغلاق التنبيه",
              tint = MaterialTheme.colorScheme.onErrorContainer,
              modifier = Modifier.size(18.dp),
            )
          }
        }
      }
    }

    LazyRow(
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      contentPadding = PaddingValues(vertical = 4.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      items(
        items = state.allItems,
        key = { it.id },
      ) { item ->
        val isActive = state.activeItem().id == item.id
        AmbientBackgroundThumbnailCard(
          item = item,
          isActive = isActive,
          isDarkSheetSurface = isDarkSheetSurface,
          loadCustomBitmap = loadCustomBitmap,
          onSelect = { onSelectBackground(item.id) },
          onRequestDelete = { pendingDelete = item },
        )
      }
    }
  }
}

@Composable
private fun AmbientBackgroundThumbnailCard(
  item: AmbientBackgroundItem,
  isActive: Boolean,
  isDarkSheetSurface: Boolean,
  loadCustomBitmap: suspend (String) -> Bitmap?,
  onSelect: () -> Unit,
  onRequestDelete: () -> Unit,
) {
  val extended = LocalAzkarColors.current
  val gold = extended.gold
  val borderColor = if (isActive) {
    gold
  } else if (isDarkSheetSurface) {
    Color.White.copy(alpha = 0.22f)
  } else {
    extended.cardBorder
  }
  val labelColor = if (isActive) {
    gold
  } else if (isDarkSheetSurface) {
    Color.White.copy(alpha = 0.88f)
  } else {
    MaterialTheme.colorScheme.onSurface
  }

  Column(
    modifier = Modifier
      .width(104.dp)
      .clip(RoundedCornerShape(14.dp))
      .clickable(onClick = onSelect)
      .testTag("ambient_bg_item_${item.id}"),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .aspectRatio(0.8f)
        .clip(RoundedCornerShape(14.dp))
        .border(
          width = if (isActive) 2.5.dp else 1.dp,
          color = borderColor,
          shape = RoundedCornerShape(14.dp),
        ),
    ) {
      when (item.kind) {
        AmbientBackgroundKind.BUILT_IN_GRADIENT -> {
          WarmDarkEmeraldGradientBackground(
            animateGlow = false,
            modifier = Modifier.fillMaxSize(),
          )
        }
        AmbientBackgroundKind.BUILT_IN_DRAWABLE -> {
          val resId = resolveBuiltInDrawableRes(item.drawableKey)
          if (resId != null) {
            Image(
              painter = painterResource(id = resId),
              contentDescription = item.titleAr,
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxSize(),
            )
          } else {
            WarmDarkEmeraldGradientBackground(
              animateGlow = false,
              modifier = Modifier.fillMaxSize(),
            )
          }
        }
        AmbientBackgroundKind.CUSTOM_IMAGE -> {
          val bitmap = rememberCustomAmbientImageBitmap(
            fileName = item.fileName,
            loadCustomBitmap = loadCustomBitmap,
          )
          if (bitmap != null) {
            Image(
              bitmap = bitmap,
              contentDescription = item.titleAr,
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxSize(),
            )
          } else {
            Box(
              modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF10241D)),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.Rounded.Wallpaper,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.5f),
              )
            }
          }
        }
      }

      if (isActive) {
        Box(
          modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(6.dp)
            .size(22.dp)
            .clip(CircleShape)
            .background(gold),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Rounded.Check,
            contentDescription = "الخلفية المحددة",
            tint = Color(0xFF0A1D16),
            modifier = Modifier.size(14.dp),
          )
        }
      }

      if (item.isCustom) {
        IconButton(
          onClick = onRequestDelete,
          modifier = Modifier
            .align(Alignment.BottomStart)
            .size(48.dp)
            .testTag("ambient_delete_custom_${item.id}"),
        ) {
          Box(
            modifier = Modifier
              .size(26.dp)
              .clip(CircleShape)
              .background(Color(0xB3000000)),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Rounded.DeleteOutline,
              contentDescription = "حذف ${item.titleAr}",
              tint = Color(0xFFFFB4AB),
              modifier = Modifier.size(15.dp),
            )
          }
        }
      }
    }

    Text(
      text = item.titleAr,
      style = MaterialTheme.typography.labelSmall,
      fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
      color = labelColor,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      textAlign = TextAlign.Center,
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 2.dp),
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AmbientBackgroundQuickSheet(
  state: AmbientBackgroundState,
  onSelectBackground: (String) -> Unit,
  onAddCustomImage: (Uri) -> Unit,
  onDeleteCustomImage: (String) -> Unit,
  onClearError: () -> Unit,
  loadCustomBitmap: suspend (String) -> Bitmap?,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = Color(0xEE0B1D17),
    contentColor = Color.White,
    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 18.dp)
        .padding(bottom = 26.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.Wallpaper,
            contentDescription = null,
            tint = LocalAzkarColors.current.gold,
          )
          Text(
            text = "خلفيات الاستماع الهادئ",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = Color.White,
          )
        }
        IconButton(
          onClick = onDismiss,
          modifier = Modifier.size(48.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.Close,
            contentDescription = "إغلاق",
            tint = Color.White.copy(alpha = 0.8f),
          )
        }
      }

      AmbientBackgroundPickerContent(
        state = state,
        onSelectBackground = onSelectBackground,
        onAddCustomImage = onAddCustomImage,
        onDeleteCustomImage = onDeleteCustomImage,
        onClearError = onClearError,
        loadCustomBitmap = loadCustomBitmap,
        isDarkSheetSurface = true,
      )
    }
  }
}
