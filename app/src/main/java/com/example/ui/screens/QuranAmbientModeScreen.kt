package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.net.Uri
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.model.AmbientBackgroundState
import com.example.model.AudioPlayerUiState
import com.example.model.toArabicIndicDigits
import com.example.ui.components.AmbientBackgroundQuickSheet
import com.example.ui.components.AmbientBackgroundRenderer
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.AmiriQuranFontFamily
import com.example.ui.theme.LocalAzkarColors
import com.example.util.QuranAudioJsonParser
import kotlinx.coroutines.delay

private tailrec fun Context.findActivity(): Activity? = when (this) {
  is Activity -> this
  is ContextWrapper -> baseContext.findActivity()
  else -> null
}

@Composable
fun QuranAmbientModeScreen(
  audioState: AudioPlayerUiState,
  activeAyahText: String?,
  backgroundState: AmbientBackgroundState,
  onPlayPauseToggle: () -> Unit,
  onPlayPrevSurah: () -> Unit,
  onPlayNextSurah: () -> Unit,
  onSeekTo: (Long) -> Unit,
  onSelectBackground: (String) -> Unit,
  onAddCustomBackground: (Uri) -> Unit,
  onDeleteCustomBackground: (String) -> Unit,
  onClearBackgroundError: () -> Unit,
  loadCustomBitmap: suspend (String) -> Bitmap?,
  onExit: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val view = LocalView.current
  val gold = LocalAzkarColors.current.gold

  var controlsVisible by remember { mutableStateOf(true) }
  var interactionTick by remember { mutableIntStateOf(0) }
  var showBackgroundSheet by remember { mutableStateOf(false) }
  var isDraggingSeek by remember { mutableStateOf(false) }
  var dragPositionMs by remember { mutableStateOf(0L) }

  BackHandler(enabled = true) {
    if (showBackgroundSheet) {
      showBackgroundSheet = false
    } else {
      onExit()
    }
  }

  // Keep screen awake and hide system UI bars cleanly while ambient mode is active
  DisposableEffect(view) {
    val activity = context.findActivity()
    val window = activity?.window
    val prevKeepScreenOn = view.keepScreenOn
    view.keepScreenOn = true
    if (window != null) {
      window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
      val insetsController = WindowCompat.getInsetsController(window, view)
      insetsController.systemBarsBehavior =
        WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
      insetsController.hide(WindowInsetsCompat.Type.systemBars())
    }

    onDispose {
      view.keepScreenOn = prevKeepScreenOn
      if (window != null) {
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val insetsController = WindowCompat.getInsetsController(window, view)
        insetsController.show(WindowInsetsCompat.Type.systemBars())
      }
    }
  }

  // Auto-hide controls after inactivity when sheet is closed and not scrubbing
  LaunchedEffect(controlsVisible, interactionTick, showBackgroundSheet, isDraggingSeek) {
    if (controlsVisible && !showBackgroundSheet && !isDraggingSeek) {
      delay(4_500L)
      controlsVisible = false
    }
  }

  val touchInteraction = {
    controlsVisible = true
    interactionTick += 1
  }

  val activeBackground = backgroundState.activeItem()
  val surahLabel = if (audioState.activeSurahNameAr.isNotBlank()) {
    "سورة ${audioState.activeSurahNameAr}"
  } else {
    "استماع هادئ"
  }
  val reciterLabel = audioState.activeReciterName.ifBlank {
    audioState.selectedReciter()?.reciterName ?: "القرآن الكريم"
  }
  val riwayahLabel = audioState.selectedReciter()?.riwayahName.orEmpty()
  val playbackStatusLabel = when {
    audioState.isBuffering -> "جاري التحميل..."
    audioState.isPlaying -> "جاري التلاوة"
    audioState.activeSurahId != null -> "متوقف مؤقتاً"
    else -> "جاهز للتشغيل"
  }
  val durationMs = audioState.durationMs
  val currentPosMs = if (isDraggingSeek) {
    dragPositionMs
  } else {
    audioState.currentPositionMs.coerceIn(0L, durationMs.coerceAtLeast(1L))
  }
  val progressFraction = if (durationMs > 0L) {
    (currentPosMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
  } else {
    0f
  }

  val softTextShadow = remember {
    Shadow(
      color = Color(0xCC000000),
      offset = Offset(0f, 2f),
      blurRadius = 10f,
    )
  }

  if (showBackgroundSheet) {
    AmbientBackgroundQuickSheet(
      state = backgroundState,
      onSelectBackground = { id ->
        onSelectBackground(id)
        interactionTick += 1
      },
      onAddCustomImage = onAddCustomBackground,
      onDeleteCustomImage = onDeleteCustomBackground,
      onClearError = onClearBackgroundError,
      loadCustomBitmap = loadCustomBitmap,
      onDismiss = {
        showBackgroundSheet = false
        interactionTick += 1
      },
    )
  }

  Box(
    modifier = modifier
      .fillMaxSize()
      .background(Color(0xFF050E0B))
      .clickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = null,
      ) {
        controlsVisible = !controlsVisible
        if (controlsVisible) interactionTick += 1
      }
      .testTag("ambient_mode_root"),
  ) {
    AmbientBackgroundRenderer(
      item = activeBackground,
      loadCustomBitmap = loadCustomBitmap,
      animateMotion = true,
      showReadabilityOverlay = true,
      modifier = Modifier.fillMaxSize(),
    )

    BoxWithConstraints(
      modifier = Modifier
        .fillMaxSize()
        .safeDrawingPadding(),
    ) {
      val isLandscapeWide = maxWidth > maxHeight && maxWidth >= 560.dp

      // Always-visible ambient core display
      if (isLandscapeWide) {
        Row(
          modifier = Modifier
            .fillMaxSize()
            .padding(
              horizontal = 40.dp,
              vertical = if (controlsVisible) 86.dp else 32.dp,
            ),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(32.dp),
        ) {
          Column(
            modifier = Modifier.weight(0.45f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
          ) {
            AmbientStatusPill(
              label = playbackStatusLabel,
              isPlaying = audioState.isPlaying,
              gold = gold,
            )
            Spacer(modifier = Modifier.height(14.dp))
            Text(
              text = surahLabel,
              fontFamily = AmiriFontFamily,
              fontSize = 38.sp,
              fontWeight = FontWeight.Bold,
              color = Color.White,
              style = MaterialTheme.typography.displaySmall.copy(shadow = softTextShadow),
              textAlign = TextAlign.Center,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              text = if (riwayahLabel.isNotBlank() && audioState.activeSurahId != null) {
                "$reciterLabel • $riwayahLabel"
              } else {
                reciterLabel
              },
              style = MaterialTheme.typography.titleMedium.copy(shadow = softTextShadow),
              color = gold.copy(alpha = 0.95f),
              textAlign = TextAlign.Center,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
            if (audioState.activeAyahId != null) {
              Spacer(modifier = Modifier.height(10.dp))
              Text(
                text = "الآية ${toArabicIndicDigits(audioState.activeAyahId)}",
                style = MaterialTheme.typography.labelLarge.copy(shadow = softTextShadow),
                color = Color.White.copy(alpha = 0.85f),
              )
            }
          }

          if (!activeAyahText.isNullOrBlank()) {
            Box(
              modifier = Modifier
                .weight(0.55f)
                .fillMaxHeight(),
              contentAlignment = Alignment.Center,
            ) {
              AmbientAyahCard(
                ayahText = activeAyahText,
                ayahNumber = audioState.activeAyahId,
                modifier = Modifier.fillMaxWidth(),
              )
            }
          }
        }
      } else {
        Column(
          modifier = Modifier
            .fillMaxSize()
            .padding(
              horizontal = 24.dp,
              vertical = if (controlsVisible) 110.dp else 44.dp,
            ),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.Center,
        ) {
          AmbientStatusPill(
            label = playbackStatusLabel,
            isPlaying = audioState.isPlaying,
            gold = gold,
          )
          Spacer(modifier = Modifier.height(18.dp))
          Text(
            text = surahLabel,
            fontFamily = AmiriFontFamily,
            fontSize = 40.sp,
            lineHeight = 52.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            style = MaterialTheme.typography.displaySmall.copy(shadow = softTextShadow),
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
          Spacer(modifier = Modifier.height(8.dp))
          Text(
            text = reciterLabel,
            style = MaterialTheme.typography.titleMedium.copy(shadow = softTextShadow),
            color = gold.copy(alpha = 0.95f),
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
          if (riwayahLabel.isNotBlank() && audioState.activeSurahId != null) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
              text = riwayahLabel,
              style = MaterialTheme.typography.bodySmall.copy(shadow = softTextShadow),
              color = Color.White.copy(alpha = 0.78f),
              textAlign = TextAlign.Center,
            )
          }
          if (!activeAyahText.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(26.dp))
            AmbientAyahCard(
              ayahText = activeAyahText,
              ayahNumber = audioState.activeAyahId,
              modifier = Modifier.widthIn(max = 560.dp),
            )
          } else if (audioState.activeAyahId != null) {
            Spacer(modifier = Modifier.height(16.dp))
            Text(
              text = "الآية الحالية: ${toArabicIndicDigits(audioState.activeAyahId)}",
              style = MaterialTheme.typography.bodyMedium.copy(shadow = softTextShadow),
              color = Color.White.copy(alpha = 0.85f),
            )
          }
        }
      }

      // Subtle hairline progress bar stays visible even when controls auto-hide
      if (!controlsVisible && durationMs > 0L) {
        LinearProgressIndicator(
          progress = { progressFraction },
          color = gold.copy(alpha = 0.7f),
          trackColor = Color.White.copy(alpha = 0.14f),
          modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 18.dp)
            .height(2.5.dp),
        )
      }

      // Auto-hiding Top Controls Bar (Exit + Quick Background Switcher)
      AnimatedVisibility(
        visible = controlsVisible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier
          .align(Alignment.TopCenter)
          .fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Surface(
            onClick = {
              touchInteraction()
              onExit()
            },
            shape = CircleShape,
            color = Color(0x6606130F),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
            modifier = Modifier
              .size(48.dp)
              .testTag("ambient_exit_button"),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.Rounded.FullscreenExit,
                contentDescription = "الخروج من وضع الاستماع الهادئ",
                tint = Color.White,
                modifier = Modifier.size(24.dp),
              )
            }
          }

          Text(
            text = "وضع الاستماع الهادئ",
            style = MaterialTheme.typography.labelLarge.copy(shadow = softTextShadow),
            color = Color.White.copy(alpha = 0.85f),
            maxLines = 1,
          )

          Surface(
            onClick = {
              touchInteraction()
              showBackgroundSheet = true
            },
            shape = CircleShape,
            color = Color(0x6606130F),
            border = BorderStroke(1.dp, gold.copy(alpha = 0.45f)),
            modifier = Modifier
              .size(48.dp)
              .testTag("ambient_background_switcher_button"),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.Rounded.Wallpaper,
                contentDescription = "تغيير الخلفية",
                tint = gold,
                modifier = Modifier.size(22.dp),
              )
            }
          }
        }
      }

      // Auto-hiding Bottom Playback Controls
      AnimatedVisibility(
        visible = controlsVisible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier
          .align(Alignment.BottomCenter)
          .fillMaxWidth(),
      ) {
        Surface(
          color = Color(0x7006140F),
          border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
          shape = RoundedCornerShape(24.dp),
          modifier = Modifier
            .padding(horizontal = 18.dp, vertical = 14.dp)
            .widthIn(max = 560.dp)
            .fillMaxWidth()
            .clickable(
              interactionSource = remember { MutableInteractionSource() },
              indication = null,
            ) { touchInteraction() },
        ) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            if (audioState.activeSurahId != null && durationMs > 0L) {
              Slider(
                value = currentPosMs.toFloat(),
                onValueChange = { value ->
                  isDraggingSeek = true
                  dragPositionMs = value.toLong()
                  touchInteraction()
                },
                onValueChangeFinished = {
                  onSeekTo(dragPositionMs)
                  isDraggingSeek = false
                  touchInteraction()
                },
                valueRange = 0f..durationMs.coerceAtLeast(1L).toFloat(),
                colors = SliderDefaults.colors(
                  thumbColor = gold,
                  activeTrackColor = gold,
                  inactiveTrackColor = Color.White.copy(alpha = 0.28f),
                ),
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("ambient_seek_slider"),
              )
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(
                  text = QuranAudioJsonParser.formatDurationClock(currentPosMs),
                  style = MaterialTheme.typography.labelSmall,
                  color = Color.White.copy(alpha = 0.8f),
                )
                Text(
                  text = "-${QuranAudioJsonParser.formatDurationClock((durationMs - currentPosMs).coerceAtLeast(0L))}",
                  style = MaterialTheme.typography.labelSmall,
                  color = Color.White.copy(alpha = 0.8f),
                )
              }
            }

            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
              IconButton(
                onClick = {
                  touchInteraction()
                  onPlayPrevSurah()
                },
                enabled = audioState.activeSurahId != null,
                modifier = Modifier
                  .size(52.dp)
                  .testTag("ambient_prev_surah_button"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.SkipPrevious,
                  contentDescription = "السورة السابقة",
                  tint = if (audioState.activeSurahId != null) Color.White else Color.White.copy(alpha = 0.35f),
                  modifier = Modifier.size(30.dp),
                )
              }

              Surface(
                onClick = {
                  touchInteraction()
                  onPlayPauseToggle()
                },
                shape = CircleShape,
                color = gold,
                modifier = Modifier
                  .size(64.dp)
                  .testTag("ambient_play_pause_button"),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  when {
                    audioState.isBuffering -> CircularProgressIndicator(
                      strokeWidth = 2.5.dp,
                      color = Color(0xFF0A1D16),
                      modifier = Modifier.size(26.dp),
                    )
                    audioState.isPlaying -> Icon(
                      imageVector = Icons.Rounded.Pause,
                      contentDescription = "إيقاف مؤقت",
                      tint = Color(0xFF0A1D16),
                      modifier = Modifier.size(34.dp),
                    )
                    else -> Icon(
                      imageVector = Icons.Rounded.PlayArrow,
                      contentDescription = "تشغيل",
                      tint = Color(0xFF0A1D16),
                      modifier = Modifier.size(34.dp),
                    )
                  }
                }
              }

              IconButton(
                onClick = {
                  touchInteraction()
                  onPlayNextSurah()
                },
                enabled = audioState.activeSurahId != null,
                modifier = Modifier
                  .size(52.dp)
                  .testTag("ambient_next_surah_button"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.SkipNext,
                  contentDescription = "السورة التالية",
                  tint = if (audioState.activeSurahId != null) Color.White else Color.White.copy(alpha = 0.35f),
                  modifier = Modifier.size(30.dp),
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun AmbientStatusPill(
  label: String,
  isPlaying: Boolean,
  gold: Color,
) {
  Surface(
    shape = RoundedCornerShape(999.dp),
    color = Color(0x5506140F),
    border = BorderStroke(1.dp, if (isPlaying) gold.copy(alpha = 0.5f) else Color.White.copy(alpha = 0.22f)),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Icon(
        imageVector = Icons.Rounded.GraphicEq,
        contentDescription = null,
        tint = if (isPlaying) gold else Color.White.copy(alpha = 0.72f),
        modifier = Modifier.size(16.dp),
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Medium,
        color = Color.White.copy(alpha = 0.92f),
      )
    }
  }
}

@Composable
private fun AmbientAyahCard(
  ayahText: String,
  ayahNumber: Int?,
  modifier: Modifier = Modifier,
) {
  val gold = LocalAzkarColors.current.gold
  Surface(
    shape = RoundedCornerShape(22.dp),
    color = Color(0x5C06130F),
    border = BorderStroke(1.dp, gold.copy(alpha = 0.24f)),
    modifier = modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 22.dp, vertical = 20.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text(
        text = "﴿ $ayahText ﴾",
        fontFamily = AmiriQuranFontFamily,
        fontSize = 24.sp,
        lineHeight = 44.sp,
        color = Color.White,
        textAlign = TextAlign.Center,
      )
      if (ayahNumber != null) {
        Text(
          text = "آية ${toArabicIndicDigits(ayahNumber)}",
          style = MaterialTheme.typography.labelMedium,
          color = gold.copy(alpha = 0.9f),
          fontWeight = FontWeight.SemiBold,
        )
      }
    }
  }
}
