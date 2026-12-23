package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.net.Uri
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.launch
import kotlin.math.abs
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.audio.QuranAudioLogic
import com.example.data.PersistedAmbientBackgroundPrefs
import com.example.model.AmbientBackgroundState
import com.example.model.AudioPlayerUiState
import com.example.model.SurahContent
import com.example.model.SyncedAyahDisplayMode
import com.example.model.toArabicIndicDigits
import com.example.ui.components.AmbientBackgroundQuickSheet
import com.example.ui.util.AyahScrollCentering
import com.example.ui.components.AmbientBackgroundRenderer
import com.example.model.DhikrFontChoice
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.LocalAzkarColors
import com.example.ui.theme.fontFamilyForQuranChoice
import com.example.util.QuranAudioJsonParser
import com.example.util.QuranDisplayTextFormatter
import kotlinx.coroutines.delay

private tailrec fun Context.findActivity(): Activity? = when (this) {
  is Activity -> this
  is ContextWrapper -> baseContext.findActivity()
  else -> null
}

private fun isReducedMotionEnabled(context: Context): Boolean {
  return runCatching {
    Settings.Global.getFloat(
      context.contentResolver,
      Settings.Global.ANIMATOR_DURATION_SCALE,
      1f,
    ) == 0f
  }.getOrDefault(false)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuranAmbientModeScreen(
  audioState: AudioPlayerUiState,
  activeAyahText: String?,
  surahContent: SurahContent? = null,
  tafsirMap: Map<Int, String> = emptyMap(),
  syncedPrefs: PersistedAmbientBackgroundPrefs = PersistedAmbientBackgroundPrefs(),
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
  onLoadTafsirForSurah: (Int) -> Unit = {},
  onSetDisplayMode: (SyncedAyahDisplayMode) -> Unit = {},
  onSetFontSizeSp: (Float) -> Unit = {},
  onSetShowTafsir: (Boolean) -> Unit = {},
  onSetShowPageNumber: (Boolean) -> Unit = {},
  onSetKeepScreenOn: (Boolean) -> Unit = {},
  onSetWordHighlight: (Boolean) -> Unit = {},
  onRefreshPositionOnResume: () -> Unit = {},
  onExit: () -> Unit,
  quranFontChoice: DhikrFontChoice = DhikrFontChoice.AMIRI,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val view = LocalView.current
  val gold = LocalAzkarColors.current.gold
  val reducedMotion = remember(context) { isReducedMotionEnabled(context) }

  var controlsVisible by remember { mutableStateOf(true) }
  var interactionTick by remember { mutableIntStateOf(0) }
  var showBackgroundSheet by remember { mutableStateOf(false) }
  var showOptionsSheet by remember { mutableStateOf(false) }
  var tafsirDialogAyahId by remember { mutableStateOf<Int?>(null) }
  var isDraggingSeek by remember { mutableStateOf(false) }
  var dragPositionMs by remember { mutableStateOf(0L) }
  LaunchedEffect(audioState.activeSurahId) {
    isDraggingSeek = false
    dragPositionMs = 0L
  }

  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
    onRefreshPositionOnResume()
  }

  // Load tafsir lazily from local assets only when user turns it on or taps an ayah
  LaunchedEffect(surahContent?.summary?.id, syncedPrefs.syncedShowTafsir, tafsirDialogAyahId) {
    val sId = surahContent?.summary?.id ?: return@LaunchedEffect
    if ((syncedPrefs.syncedShowTafsir || tafsirDialogAyahId != null) && tafsirMap.isEmpty()) {
      onLoadTafsirForSurah(sId)
    }
  }

  BackHandler(enabled = true) {
    when {
      tafsirDialogAyahId != null -> tafsirDialogAyahId = null
      showOptionsSheet -> showOptionsSheet = false
      showBackgroundSheet -> showBackgroundSheet = false
      else -> onExit()
    }
  }

  // Hide system UI bars cleanly while ambient mode is active
  DisposableEffect(view) {
    val activity = context.findActivity()
    val window = activity?.window
    if (window != null) {
      val insetsController = WindowCompat.getInsetsController(window, view)
      insetsController.systemBarsBehavior =
        WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
      insetsController.hide(WindowInsetsCompat.Type.systemBars())
    }
    onDispose {
      view.keepScreenOn = false
      if (window != null) {
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val insetsController = WindowCompat.getInsetsController(window, view)
        insetsController.show(WindowInsetsCompat.Type.systemBars())
      }
    }
  }

  // Keep screen awake ONLY while visible, enabled by user, AND audio is actively playing
  val shouldKeepAwake = syncedPrefs.syncedKeepScreenOn && audioState.isPlaying
  DisposableEffect(view, shouldKeepAwake) {
    val window = context.findActivity()?.window
    view.keepScreenOn = shouldKeepAwake
    if (window != null) {
      if (shouldKeepAwake) {
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
      } else {
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
      }
    }
    onDispose {
      view.keepScreenOn = false
      window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
  }

  // Auto-hide controls after inactivity when sheets/dialogs are closed and not scrubbing
  LaunchedEffect(controlsVisible, interactionTick, showBackgroundSheet, showOptionsSheet, tafsirDialogAyahId, isDraggingSeek) {
    if (controlsVisible && !showBackgroundSheet && !showOptionsSheet && tafsirDialogAyahId == null && !isDraggingSeek) {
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

  val hasSourceTimings = audioState.activeAyahTimings.isNotEmpty()
  val hasWordSegments = remember(audioState.activeAyahTimings) {
    audioState.activeAyahTimings.any { it.wordSegments.isNotEmpty() }
  }
  val activeAyahId = audioState.activeAyahId
  val activeVerse = remember(surahContent, activeAyahId) {
    if (surahContent != null && activeAyahId != null) {
      surahContent.verses.firstOrNull { it.id == activeAyahId }
    } else {
      null
    }
  }
  val resolvedAyahText = when {
    audioState.isRecitingBasmalah && surahContent?.basmalahText != null -> surahContent.basmalahText
    activeVerse != null -> activeVerse.text
    !activeAyahText.isNullOrBlank() -> activeAyahText
    else -> null
  }
  val activePageNumber = activeVerse?.page ?: 0
  val activeTafsirText = if (
    syncedPrefs.syncedShowTafsir &&
    !audioState.isRecitingBasmalah &&
    activeAyahId != null
  ) {
    tafsirMap[activeAyahId]
  } else {
    null
  }

  val durationMs = audioState.durationMs
  val maxPosMs = durationMs.coerceAtLeast(1L)
  val currentPosMs = if (isDraggingSeek) {
    dragPositionMs.coerceIn(0L, durationMs.coerceAtLeast(0L))
  } else {
    audioState.currentPositionMs.coerceIn(0L, maxPosMs)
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

  // Tafsir dialog on tapping an ayah (preserving Mushaf behavior)
  tafsirDialogAyahId?.let { ayahId ->
    val verseText = surahContent?.verses?.firstOrNull { it.id == ayahId }?.text ?: activeAyahText.orEmpty()
    val tafsirBody = tafsirMap[ayahId] ?: "جاري تحميل التفسير من الجهاز..."
    AlertDialog(
      onDismissRequest = { tafsirDialogAyahId = null },
      title = {
        Text(
          text = "تفسير الآية ${toArabicIndicDigits(ayahId)} • $surahLabel",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
        )
      },
      text = {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 360.dp)
            .verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          if (verseText.isNotBlank()) {
            Text(
              text = "﴿ ${QuranDisplayTextFormatter.formatForQuranDisplay(verseText, quranFontChoice)} ﴾",
              fontFamily = fontFamilyForQuranChoice(quranFontChoice),
              fontSize = 20.sp,
              lineHeight = 34.sp,
              color = MaterialTheme.colorScheme.primary,
              textAlign = TextAlign.Center,
              modifier = Modifier.fillMaxWidth(),
            )
          }
          Text(
            text = tafsirBody,
            style = MaterialTheme.typography.bodyMedium,
            lineHeight = 24.sp,
          )
        }
      },
      confirmButton = {
        TextButton(onClick = { tafsirDialogAyahId = null }) {
          Text("إغلاق")
        }
      },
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

  if (showOptionsSheet) {
    ModalBottomSheet(
      onDismissRequest = {
        showOptionsSheet = false
        interactionTick += 1
      },
      containerColor = Color(0xFF141817),
      contentColor = Color(0xFFF2F0EA),
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 20.dp, vertical = 8.dp)
          .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Text(
          text = "خيارات العرض المتزامن",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
          color = Color.White,
        )

        // Display mode selector
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          SyncedAyahDisplayMode.entries.forEach { mode ->
            val selected = syncedPrefs.syncedDisplayMode == mode
            Surface(
              onClick = { onSetDisplayMode(mode) },
              shape = RoundedCornerShape(12.dp),
              color = if (selected) gold.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.08f),
              border = BorderStroke(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) gold else Color.White.copy(alpha = 0.16f),
              ),
              modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .testTag("ambient_mode_option_${mode.id}"),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Text(
                  text = mode.labelAr,
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = FontWeight.SemiBold,
                  color = if (selected) gold else Color.White,
                )
              }
            }
          }
        }

        // Font size +/- control
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = "حجم خط الآية (${toArabicIndicDigits(syncedPrefs.syncedFontSizeSp.toInt())})",
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White,
          )
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Surface(
              onClick = {
                onSetFontSizeSp(syncedPrefs.syncedFontSizeSp - QuranAudioLogic.SYNCED_FONT_STEP_SP)
              },
              shape = CircleShape,
              color = Color.White.copy(alpha = 0.12f),
              modifier = Modifier
                .size(48.dp)
                .testTag("ambient_font_minus_button"),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Remove, contentDescription = "تصغير الخط", tint = Color.White)
              }
            }
            Surface(
              onClick = {
                onSetFontSizeSp(syncedPrefs.syncedFontSizeSp + QuranAudioLogic.SYNCED_FONT_STEP_SP)
              },
              shape = CircleShape,
              color = Color.White.copy(alpha = 0.12f),
              modifier = Modifier
                .size(48.dp)
                .testTag("ambient_font_plus_button"),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Add, contentDescription = "تكبير الخط", tint = Color.White)
              }
            }
          }
        }

        AmbientOptionSwitchRow(
          label = "إظهار التفسير أسفل الآية",
          checked = syncedPrefs.syncedShowTafsir,
          onCheckedChange = onSetShowTafsir,
          testTag = "ambient_toggle_tafsir",
        )
        AmbientOptionSwitchRow(
          label = "إظهار رقم الصفحة",
          checked = syncedPrefs.syncedShowPageNumber,
          onCheckedChange = onSetShowPageNumber,
          testTag = "ambient_toggle_page_number",
        )
        AmbientOptionSwitchRow(
          label = "إبقاء الشاشة مضيئة أثناء التلاوة",
          checked = syncedPrefs.syncedKeepScreenOn,
          onCheckedChange = onSetKeepScreenOn,
          testTag = "ambient_toggle_keep_screen_on",
        )
        if (hasWordSegments) {
          AmbientOptionSwitchRow(
            label = "تظليل الكلمات",
            checked = syncedPrefs.syncedWordHighlight,
            onCheckedChange = onSetWordHighlight,
            testTag = "ambient_toggle_word_highlight",
          )
        }
      }
    }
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
      animateMotion = !reducedMotion,
      showReadabilityOverlay = true,
      modifier = Modifier.fillMaxSize(),
    )

    BoxWithConstraints(
      modifier = Modifier
        .fillMaxSize()
        .safeDrawingPadding(),
    ) {
      val isLandscapeWide = maxWidth > maxHeight && maxWidth >= 560.dp
      val syncUnavailableReason = audioState.syncUnavailableReason
      val showScrollingList =
        syncUnavailableReason.isNullOrBlank() &&
          syncedPrefs.syncedDisplayMode == SyncedAyahDisplayMode.SCROLLING_LIST &&
          surahContent != null &&
          surahContent.verses.isNotEmpty()

      val fadeDurationMs = if (reducedMotion) 0 else 320

      if (showScrollingList) {
        Column(
          modifier = Modifier
            .fillMaxSize()
            .padding(
              horizontal = 20.dp,
              vertical = if (controlsVisible) 84.dp else 28.dp,
            ),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Text(
            text = "$surahLabel • $reciterLabel",
            style = MaterialTheme.typography.titleSmall.copy(shadow = softTextShadow),
            color = gold.copy(alpha = 0.95f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          if (syncedPrefs.syncedShowPageNumber && activePageNumber > 0) {
            Text(
              text = "صفحة ${toArabicIndicDigits(activePageNumber)}",
              style = MaterialTheme.typography.labelSmall.copy(shadow = softTextShadow),
              color = Color.White.copy(alpha = 0.8f),
            )
          }
          Spacer(modifier = Modifier.height(10.dp))
          SyncedAyahScrollingList(
            surahContent = surahContent,
            activeAyahId = activeAyahId,
            activeWordIndex = if (syncedPrefs.syncedWordHighlight) audioState.activeWordIndex else null,
            isRecitingBasmalah = audioState.isRecitingBasmalah,
            baseFontSizeSp = syncedPrefs.syncedFontSizeSp,
            quranFontChoice = quranFontChoice,
            reducedMotion = reducedMotion,
            gold = gold,
            onTapAyah = { ayahId ->
              touchInteraction()
              tafsirDialogAyahId = ayahId
            },
            modifier = Modifier
              .weight(1f)
              .widthIn(max = 680.dp)
              .fillMaxWidth(),
          )
          if (!activeTafsirText.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            AmbientInlineTafsirCard(
              tafsirText = activeTafsirText,
              gold = gold,
              modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxWidth(),
            )
          }
        }
      } else if (isLandscapeWide) {
        Row(
          modifier = Modifier
            .fillMaxSize()
            .padding(
              horizontal = 36.dp,
              vertical = if (controlsVisible) 82.dp else 28.dp,
            ),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(28.dp),
        ) {
          Column(
            modifier = Modifier.weight(0.38f),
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
              fontSize = 36.sp,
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
              style = MaterialTheme.typography.titleSmall.copy(shadow = softTextShadow),
              color = gold.copy(alpha = 0.95f),
              textAlign = TextAlign.Center,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
            if (activeAyahId != null && !audioState.isRecitingBasmalah) {
              Spacer(modifier = Modifier.height(8.dp))
              val totalV = surahContent?.summary?.totalVerses ?: 0
              Text(
                text = if (totalV > 0) {
                  "الآية ${toArabicIndicDigits(activeAyahId)} من ${toArabicIndicDigits(totalV)}"
                } else {
                  "الآية ${toArabicIndicDigits(activeAyahId)}"
                },
                style = MaterialTheme.typography.labelLarge.copy(shadow = softTextShadow),
                color = Color.White.copy(alpha = 0.85f),
              )
            }
            if (syncedPrefs.syncedShowPageNumber && activePageNumber > 0) {
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                text = "صفحة ${toArabicIndicDigits(activePageNumber)}",
                style = MaterialTheme.typography.labelSmall.copy(shadow = softTextShadow),
                color = Color.White.copy(alpha = 0.78f),
              )
            }
          }

          Box(
            modifier = Modifier
              .weight(0.62f)
              .fillMaxHeight(),
            contentAlignment = Alignment.Center,
          ) {
            AnimatedContent(
              targetState = Triple(
                if (audioState.isRecitingBasmalah) 0 else activeAyahId,
                if (!syncUnavailableReason.isNullOrBlank()) null else resolvedAyahText,
                audioState.activeWordIndex,
              ),
              transitionSpec = {
                if (fadeDurationMs == 0) {
                  fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                } else {
                  fadeIn(tween(fadeDurationMs)) togetherWith fadeOut(tween(fadeDurationMs))
                }
              },
              contentKey = { it.first to it.second },
              label = "ambient_ayah_fade_landscape",
            ) { (_, text, wordIdx) ->
              if (!syncUnavailableReason.isNullOrBlank()) {
                Text(
                  text = syncUnavailableReason,
                  style = MaterialTheme.typography.titleMedium.copy(shadow = softTextShadow),
                  color = Color.White.copy(alpha = 0.88f),
                  textAlign = TextAlign.Center,
                  modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .testTag("ambient_sync_unavailable_message"),
                )
              } else if (!text.isNullOrBlank()) {
                Column(
                  modifier = Modifier.fillMaxWidth(),
                  verticalArrangement = Arrangement.spacedBy(10.dp),
                  horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                  AmbientAyahCard(
                    ayahText = text,
                    ayahNumber = if (audioState.isRecitingBasmalah) null else activeAyahId,
                    isBasmalah = audioState.isRecitingBasmalah,
                    baseFontSizeSp = syncedPrefs.syncedFontSizeSp,
                    quranFontChoice = quranFontChoice,
                    activeWordIndex = if (syncedPrefs.syncedWordHighlight) wordIdx else null,
                    pageNumber = if (syncedPrefs.syncedShowPageNumber) activePageNumber else 0,
                    onTapAyah = {
                      if (!audioState.isRecitingBasmalah && activeAyahId != null) {
                        touchInteraction()
                        tafsirDialogAyahId = activeAyahId
                      }
                    },
                    modifier = Modifier.fillMaxWidth(),
                  )
                  if (!activeTafsirText.isNullOrBlank()) {
                    AmbientInlineTafsirCard(
                      tafsirText = activeTafsirText,
                      gold = gold,
                      modifier = Modifier.fillMaxWidth(),
                    )
                  }
                }
              }
            }
          }
        }
      } else {
        Column(
          modifier = Modifier
            .fillMaxSize()
            .padding(
              horizontal = 22.dp,
              vertical = if (controlsVisible) 98.dp else 36.dp,
            ),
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
            fontSize = 36.sp,
            lineHeight = 48.sp,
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
            style = MaterialTheme.typography.titleSmall.copy(shadow = softTextShadow),
            color = gold.copy(alpha = 0.95f),
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
          if (!syncUnavailableReason.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(18.dp))
            Text(
              text = syncUnavailableReason,
              style = MaterialTheme.typography.bodyLarge.copy(shadow = softTextShadow),
              color = Color.White.copy(alpha = 0.88f),
              textAlign = TextAlign.Center,
              modifier = Modifier
                .widthIn(max = 520.dp)
                .padding(horizontal = 16.dp)
                .testTag("ambient_sync_unavailable_message"),
            )
          } else if (!resolvedAyahText.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(18.dp))
            AnimatedContent(
              targetState = Triple(
                if (audioState.isRecitingBasmalah) 0 else activeAyahId,
                resolvedAyahText,
                audioState.activeWordIndex,
              ),
              transitionSpec = {
                if (fadeDurationMs == 0) {
                  fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                } else {
                  fadeIn(tween(fadeDurationMs)) togetherWith fadeOut(tween(fadeDurationMs))
                }
              },
              contentKey = { it.first to it.second },
              label = "ambient_ayah_fade_portrait",
              modifier = Modifier
                .weight(1f, fill = false)
                .widthIn(max = 560.dp),
            ) { (_, text, wordIdx) ->
              AmbientAyahCard(
                ayahText = text,
                ayahNumber = if (audioState.isRecitingBasmalah) null else activeAyahId,
                isBasmalah = audioState.isRecitingBasmalah,
                baseFontSizeSp = syncedPrefs.syncedFontSizeSp,
                quranFontChoice = quranFontChoice,
                activeWordIndex = if (syncedPrefs.syncedWordHighlight) wordIdx else null,
                pageNumber = if (syncedPrefs.syncedShowPageNumber) activePageNumber else 0,
                onTapAyah = {
                  if (!audioState.isRecitingBasmalah && activeAyahId != null) {
                    touchInteraction()
                    tafsirDialogAyahId = activeAyahId
                  }
                },
                modifier = Modifier.fillMaxWidth(),
              )
            }
            if (!activeTafsirText.isNullOrBlank()) {
              Spacer(modifier = Modifier.height(10.dp))
              AmbientInlineTafsirCard(
                tafsirText = activeTafsirText,
                gold = gold,
                modifier = Modifier
                  .widthIn(max = 560.dp)
                  .fillMaxWidth(),
              )
            }
          } else if (activeAyahId != null) {
            Spacer(modifier = Modifier.height(16.dp))
            Text(
              text = "الآية الحالية: ${toArabicIndicDigits(activeAyahId)}",
              style = MaterialTheme.typography.bodyMedium.copy(shadow = softTextShadow),
              color = Color.White.copy(alpha = 0.85f),
            )
          } else if (!hasSourceTimings && audioState.activeSurahId != null) {
            Spacer(modifier = Modifier.height(14.dp))
            Text(
              text = "هذا القارئ لا يوفّر توقيتات آيات من المصدر لهذه السورة",
              style = MaterialTheme.typography.bodySmall.copy(shadow = softTextShadow),
              color = Color.White.copy(alpha = 0.72f),
              textAlign = TextAlign.Center,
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

      // Auto-hiding Top Controls Bar (Exit + Mode toggle + Options + Background Switcher)
      AnimatedVisibility(
        visible = controlsVisible,
        enter = fadeIn(tween(if (reducedMotion) 0 else 220)),
        exit = fadeOut(tween(if (reducedMotion) 0 else 220)),
        modifier = Modifier
          .align(Alignment.TopCenter)
          .fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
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

          Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Surface(
              onClick = {
                touchInteraction()
                val next = if (syncedPrefs.syncedDisplayMode == SyncedAyahDisplayMode.SINGLE_AYAH) {
                  SyncedAyahDisplayMode.SCROLLING_LIST
                } else {
                  SyncedAyahDisplayMode.SINGLE_AYAH
                }
                onSetDisplayMode(next)
              },
              shape = CircleShape,
              color = Color(0x6606130F),
              border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
              modifier = Modifier
                .size(48.dp)
                .testTag("ambient_toggle_display_mode_button"),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = if (syncedPrefs.syncedDisplayMode == SyncedAyahDisplayMode.SINGLE_AYAH) {
                    Icons.AutoMirrored.Rounded.FormatListBulleted
                  } else {
                    Icons.Rounded.TextFields
                  },
                  contentDescription = if (syncedPrefs.syncedDisplayMode == SyncedAyahDisplayMode.SINGLE_AYAH) {
                    "التبديل إلى قائمة متتابعة"
                  } else {
                    "التبديل إلى آية واحدة"
                  },
                  tint = Color.White,
                  modifier = Modifier.size(22.dp),
                )
              }
            }

            Surface(
              onClick = {
                touchInteraction()
                showOptionsSheet = true
              },
              shape = CircleShape,
              color = Color(0x6606130F),
              border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
              modifier = Modifier
                .size(48.dp)
                .testTag("ambient_options_button"),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = Icons.Rounded.Tune,
                  contentDescription = "خيارات العرض",
                  tint = Color.White,
                  modifier = Modifier.size(22.dp),
                )
              }
            }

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
      }

      // Auto-hiding Bottom Playback Controls
      AnimatedVisibility(
        visible = controlsVisible,
        enter = fadeIn(tween(if (reducedMotion) 0 else 220)),
        exit = fadeOut(tween(if (reducedMotion) 0 else 220)),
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
              val sliderMax = durationMs.coerceAtLeast(1L).toFloat()
              Slider(
                value = currentPosMs.toFloat().coerceIn(0f, sliderMax),
                onValueChange = { value ->
                  isDraggingSeek = true
                  dragPositionMs = value.toLong().coerceIn(0L, durationMs.coerceAtLeast(0L))
                  touchInteraction()
                },
                onValueChangeFinished = {
                  val targetMs = dragPositionMs.coerceIn(0L, durationMs.coerceAtLeast(0L))
                  onSeekTo(targetMs)
                  isDraggingSeek = false
                  touchInteraction()
                },
                valueRange = 0f..sliderMax,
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
private fun AmbientOptionSwitchRow(
  label: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  testTag: String,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .heightIn(min = 48.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodyMedium,
      color = Color.White,
      modifier = Modifier.weight(1f),
    )
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      modifier = Modifier.testTag(testTag),
    )
  }
}

private fun buildHighlightedAyahAnnotatedString(
  rawText: String,
  activeWordIndex: Int?,
  highlightColor: Color,
): AnnotatedString {
  if (activeWordIndex == null || activeWordIndex <= 0) {
    return AnnotatedString("﴿ $rawText ﴾")
  }
  val tokens = rawText.split(' ')
  return buildAnnotatedString {
    append("﴿ ")
    var wordCounter = 0
    tokens.forEachIndexed { idx, token ->
      val isRealWord = token.isNotBlank()
      if (isRealWord) wordCounter++
      if (isRealWord && wordCounter == activeWordIndex) {
        pushStyle(SpanStyle(color = highlightColor, fontWeight = FontWeight.Bold))
        append(token)
        pop()
      } else {
        append(token)
      }
      if (idx < tokens.lastIndex) append(' ')
    }
    append(" ﴾")
  }
}

@Composable
private fun SyncedAyahScrollingList(
  surahContent: SurahContent,
  activeAyahId: Int?,
  activeWordIndex: Int?,
  isRecitingBasmalah: Boolean,
  baseFontSizeSp: Float,
  quranFontChoice: DhikrFontChoice = DhikrFontChoice.AMIRI,
  reducedMotion: Boolean,
  gold: Color,
  onTapAyah: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  val listState = rememberLazyListState()
  val coroutineScope = rememberCoroutineScope()
  val hasBasmalahHeader = surahContent.basmalahText != null
  var autoFollowState by remember(surahContent.summary.id) {
    mutableStateOf(AyahScrollCentering.AutoFollowState())
  }

  LaunchedEffect(listState) {
    listState.interactionSource.interactions.collect { interaction ->
      if (interaction is DragInteraction.Start) {
        autoFollowState = autoFollowState.onManualScrollStarted()
      }
    }
  }

  suspend fun centerItem(targetIdx: Int, animate: Boolean) {
    if (targetIdx < 0) return
    val viewportHeight = listState.layoutInfo.viewportSize.height
    if (viewportHeight <= 0) {
      listState.scrollToItem(targetIdx, 0)
      return
    }
    var visible = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == targetIdx }
    if (visible == null) {
      listState.scrollToItem(targetIdx, 0)
      withFrameNanos {}
      visible = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == targetIdx }
    }
    if (visible != null) {
      val delta = AyahScrollCentering.computeCenterDeltaPx(
        viewportHeightPx = viewportHeight,
        targetTopInViewportPx = visible.offset.toFloat(),
        targetBottomInViewportPx = (visible.offset + visible.size).toFloat(),
      )
      if (abs(delta) > 4f) {
        if (animate && !reducedMotion) {
          listState.animateScrollBy(
            value = delta,
            animationSpec = tween(durationMillis = AyahScrollCentering.SMOOTH_SCROLL_DURATION_MS),
          )
        } else {
          listState.scrollBy(delta)
        }
      }
    }
  }

  val targetIdx = when {
    isRecitingBasmalah && hasBasmalahHeader -> 0
    activeAyahId != null -> {
      val vIdx = surahContent.verses.indexOfFirst { it.id == activeAyahId }
      if (vIdx >= 0) vIdx + if (hasBasmalahHeader) 1 else 0 else -1
    }
    else -> -1
  }

  LaunchedEffect(activeAyahId, isRecitingBasmalah, surahContent.summary.id, autoFollowState.isEnabled) {
    val logicalAyah = if (isRecitingBasmalah) 0 else activeAyahId
    if (targetIdx < 0 || !autoFollowState.shouldCenterOnAyahChange(surahContent.summary.id, logicalAyah)) {
      return@LaunchedEffect
    }
    autoFollowState = autoFollowState.markCentered(surahContent.summary.id, logicalAyah ?: 0)
    centerItem(targetIdx = targetIdx, animate = !reducedMotion)
  }

  Box(modifier = modifier) {
    LazyColumn(
      state = listState,
      contentPadding = PaddingValues(vertical = 24.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
      modifier = Modifier
        .fillMaxSize()
        .testTag("ambient_scrolling_ayah_list"),
    ) {
      val basmalah = surahContent.basmalahText
      if (basmalah != null) {
        item(key = "basmalah") {
          val alpha = if (isRecitingBasmalah) 1f else 0.45f
          Text(
            text = QuranDisplayTextFormatter.formatForQuranDisplay(basmalah, quranFontChoice),
            fontFamily = fontFamilyForQuranChoice(quranFontChoice),
            fontSize = if (isRecitingBasmalah) (baseFontSizeSp.coerceIn(22f, 36f)).sp else 20.sp,
            lineHeight = 42.sp,
            color = if (isRecitingBasmalah) gold else Color.White.copy(alpha = alpha),
            textAlign = TextAlign.Center,
            modifier = Modifier
              .fillMaxWidth()
              .padding(vertical = 6.dp),
          )
        }
      }

      items(surahContent.verses, key = { it.id }) { verse ->
        val isActive = !isRecitingBasmalah && verse.id == activeAyahId
        val effectiveSize = if (isActive) {
          QuranAudioLogic.computeSyncedAyahFontSizeSp(baseFontSizeSp, verse.text.length)
        } else {
          (baseFontSizeSp * 0.72f).coerceIn(16f, 24f)
        }
        Surface(
          shape = RoundedCornerShape(18.dp),
          color = if (isActive) Color(0x7806150F) else Color.Transparent,
          border = if (isActive) BorderStroke(1.dp, gold.copy(alpha = 0.42f)) else null,
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable {
              autoFollowState = AyahScrollCentering.AutoFollowState(isEnabled = true)
              onTapAyah(verse.id)
            },
        ) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 16.dp, vertical = if (isActive) 14.dp else 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Text(
              text = buildHighlightedAyahAnnotatedString(
                rawText = QuranDisplayTextFormatter.formatForQuranDisplay(verse.text, quranFontChoice),
                activeWordIndex = if (isActive) activeWordIndex else null,
                highlightColor = gold,
              ),
              fontFamily = fontFamilyForQuranChoice(quranFontChoice),
              fontSize = effectiveSize.sp,
              lineHeight = (effectiveSize * 1.78f).sp,
              color = if (isActive) Color.White else Color.White.copy(alpha = 0.42f),
              textAlign = TextAlign.Center,
            )
            Text(
              text = "آية ${toArabicIndicDigits(verse.id)}",
              style = MaterialTheme.typography.labelSmall,
              color = if (isActive) gold else Color.White.copy(alpha = 0.35f),
            )
          }
        }
      }
    }

    AnimatedVisibility(
      visible = !autoFollowState.isEnabled && targetIdx >= 0,
      enter = fadeIn(tween(180)),
      exit = fadeOut(tween(180)),
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .padding(bottom = 12.dp),
    ) {
      Surface(
        onClick = {
          autoFollowState = autoFollowState.onResumeClicked()
          coroutineScope.launch {
            centerItem(targetIdx = targetIdx, animate = !reducedMotion)
          }
        },
        shape = RoundedCornerShape(999.dp),
        color = Color(0xCC0A221A),
        contentColor = Color.White,
        border = BorderStroke(1.dp, gold.copy(alpha = 0.55f)),
        modifier = Modifier
          .heightIn(min = 48.dp)
          .testTag("ambient_return_to_active_ayah_button"),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.CenterFocusStrong,
            contentDescription = "العودة إلى الآية الحالية",
            tint = gold,
            modifier = Modifier.size(18.dp),
          )
          Text(
            text = "العودة إلى الآية الحالية",
            style = MaterialTheme.typography.labelLarge,
            color = Color.White,
          )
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
  isBasmalah: Boolean,
  baseFontSizeSp: Float,
  quranFontChoice: DhikrFontChoice = DhikrFontChoice.AMIRI,
  activeWordIndex: Int?,
  pageNumber: Int,
  onTapAyah: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val gold = LocalAzkarColors.current.gold
  val formattedAyahText = remember(ayahText, quranFontChoice) {
    QuranDisplayTextFormatter.formatForQuranDisplay(ayahText, quranFontChoice)
  }
  val resolvedFontSizeSp = remember(formattedAyahText, baseFontSizeSp) {
    QuranAudioLogic.computeSyncedAyahFontSizeSp(baseFontSizeSp, formattedAyahText.length)
  }
  val displayText = remember(formattedAyahText, activeWordIndex, isBasmalah, gold) {
    if (isBasmalah) {
      AnnotatedString(formattedAyahText)
    } else {
      buildHighlightedAyahAnnotatedString(formattedAyahText, activeWordIndex, gold)
    }
  }
  Surface(
    shape = RoundedCornerShape(22.dp),
    color = Color(0x6406130F),
    border = BorderStroke(1.dp, gold.copy(alpha = 0.28f)),
    modifier = modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(22.dp))
      .clickable(enabled = !isBasmalah && ayahNumber != null) { onTapAyah() }
      .testTag("ambient_ayah_card"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(max = 360.dp)
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 22.dp, vertical = 18.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text(
        text = displayText,
        fontFamily = fontFamilyForQuranChoice(quranFontChoice),
        fontSize = resolvedFontSizeSp.sp,
        lineHeight = (resolvedFontSizeSp * 1.82f).sp,
        color = Color.White,
        textAlign = TextAlign.Center,
      )
      Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (isBasmalah) {
          Text(
            text = "البسملة",
            style = MaterialTheme.typography.labelMedium,
            color = gold.copy(alpha = 0.92f),
            fontWeight = FontWeight.SemiBold,
          )
        } else if (ayahNumber != null) {
          Text(
            text = "آية ${toArabicIndicDigits(ayahNumber)}",
            style = MaterialTheme.typography.labelMedium,
            color = gold.copy(alpha = 0.92f),
            fontWeight = FontWeight.SemiBold,
          )
        }
        if (pageNumber > 0) {
          Text(
            text = "• صفحة ${toArabicIndicDigits(pageNumber)}",
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.78f),
          )
        }
      }
    }
  }
}

@Composable
private fun AmbientInlineTafsirCard(
  tafsirText: String,
  gold: Color,
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = Color(0x6E071310),
    border = BorderStroke(1.dp, gold.copy(alpha = 0.2f)),
    modifier = modifier.testTag("ambient_inline_tafsir_card"),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(max = 120.dp)
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 14.dp, vertical = 10.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.Top,
    ) {
      Icon(
        imageVector = Icons.AutoMirrored.Rounded.MenuBook,
        contentDescription = null,
        tint = gold.copy(alpha = 0.85f),
        modifier = Modifier
          .padding(top = 2.dp)
          .size(16.dp),
      )
      Text(
        text = tafsirText,
        style = MaterialTheme.typography.bodySmall,
        lineHeight = 20.sp,
        color = Color.White.copy(alpha = 0.9f),
      )
    }
  }
}
