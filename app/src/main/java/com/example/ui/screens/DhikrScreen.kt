package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VerticalAlignBottom
import androidx.compose.material.icons.rounded.VerticalAlignTop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.model.AdhkarCategory
import com.example.model.AfterPrayerCycleProgress
import com.example.model.AppSettings
import com.example.model.DailyAdhkarProgress
import com.example.model.DhikrInfo
import com.example.model.DhikrSegment
import com.example.ui.components.CircularProgressCounterButton
import com.example.ui.components.DhikrInfoBottomSheet
import com.example.ui.theme.fontFamilyForDhikrChoice
import com.example.ui.theme.fontFamilyForQuranChoice
import com.example.ui.theme.LocalAzkarColors
import com.example.util.QuranDisplayTextFormatter
import kotlinx.coroutines.delay
import com.example.util.AFTER_PRAYER_CATEGORY_ID
import com.example.util.AfterPrayerCycle
import com.example.util.AfterPrayerCycleHelper
import kotlinx.coroutines.launch

private object NoOpHapticFeedback : HapticFeedback {
  override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) = Unit
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun DhikrScreen(
  category: AdhkarCategory,
  currentIndex: Int,
  showCompletedView: Boolean,
  dailyProgress: DailyAdhkarProgress,
  afterPrayerProgress: AfterPrayerCycleProgress,
  afterPrayerCycle: AfterPrayerCycle,
  dhikrInfoMap: Map<String, DhikrInfo>,
  hasSeenDhikrInfoHint: Boolean,
  settings: AppSettings,
  onTapCount: () -> Unit,
  onDhikrInfoHintShown: () -> Unit,
  onDhikrLongPressHaptic: () -> Unit,
  onPrevious: () -> Unit,
  onNext: () -> Unit,
  onJumpToDhikr: (Int) -> Unit,
  onResetDhikr: () -> Unit,
  onRestartCategory: () -> Unit,
  onBack: () -> Unit,
  isCustomOrderActive: Boolean = false,
  onMoveDhikrItem: (fromIndex: Int, toIndex: Int) -> Unit = { _, _ -> },
  onMoveDhikrItemToFirst: (fromIndex: Int) -> Unit = {},
  onMoveDhikrItemToLast: (fromIndex: Int) -> Unit = {},
  onResetCategoryOrder: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onBack)

  val snackbarHostState = remember { SnackbarHostState() }
  val scope = rememberCoroutineScope()
  val context = LocalContext.current
  @Suppress("DEPRECATION")
  val clipboardManager = LocalClipboardManager.current
  var showIndexSheet by rememberSaveable { mutableStateOf(false) }
  var selectedInfoItemId by rememberSaveable(category.id) { mutableStateOf<String?>(null) }
  var showLongPressHintInVisit by rememberSaveable(category.id) { mutableStateOf(false) }

  LaunchedEffect(hasSeenDhikrInfoHint, showCompletedView, category.id) {
    if (!hasSeenDhikrInfoHint && !showCompletedView && category.items.isNotEmpty()) {
      showLongPressHintInVisit = true
      onDhikrInfoHintShown()
    }
  }

  LaunchedEffect(showCompletedView) {
    if (showCompletedView) {
      selectedInfoItemId = null
    }
  }

  val isAfterPrayer = category.id == AFTER_PRAYER_CATEGORY_ID
  val displayTitle = if (isAfterPrayer) afterPrayerCycle.headerTitle else category.title

  val totalItems = category.items.size
  val completedItems = AfterPrayerCycleHelper.completedCountForCategory(
    categoryId = category.id,
    items = category.items,
    dailyProgress = dailyProgress,
    afterPrayerProgress = afterPrayerProgress,
    afterPrayerCycle = afterPrayerCycle,
  )
  val overallProgress by animateFloatAsState(
    targetValue = if (totalItems > 0) completedItems.toFloat() / totalItems.toFloat() else 0f,
    animationSpec = spring(),
    label = "overall_dhikr_progress",
  )

  val dhikrFontFamily = fontFamilyForDhikrChoice(settings.dhikrFontChoice)

  if (showIndexSheet) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var isReorderMode by rememberSaveable(category.id) { mutableStateOf(false) }
    var showResetOrderDialog by remember { mutableStateOf(false) }
    var expandedItemMenuId by remember { mutableStateOf<String?>(null) }
    val indexListState = rememberLazyListState()
    var draggingItemId by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var dragVelocityDir by remember { mutableIntStateOf(0) }
    var rowHeightPx by remember { mutableIntStateOf(150) }
    val haptic = LocalHapticFeedback.current
    val latestItems by rememberUpdatedState(category.items)
    val latestRowHeight by rememberUpdatedState(rowHeightPx)
    val latestOnMove by rememberUpdatedState(onMoveDhikrItem)

    LaunchedEffect(draggingItemId, dragVelocityDir) {
      if (draggingItemId == null || dragVelocityDir == 0) return@LaunchedEffect
      while (draggingItemId != null && dragVelocityDir != 0) {
        indexListState.scrollBy(dragVelocityDir * 22f)
        delay(16L)
      }
    }

    if (showResetOrderDialog) {
      AlertDialog(
        onDismissRequest = { showResetOrderDialog = false },
        icon = { Icon(Icons.Rounded.FormatListNumbered, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text("إعادة الترتيب الأصلي") },
        text = { Text("هل تريد إعادة ترتيب أذكار «$displayTitle» إلى الترتيب الأصلي؟") },
        confirmButton = {
          TextButton(
            onClick = {
              showResetOrderDialog = false
              isReorderMode = false
              onResetCategoryOrder()
            },
            modifier = Modifier.testTag("dhikr_confirm_reset_order"),
          ) {
            Text("إعادة", fontWeight = FontWeight.Bold)
          }
        },
        dismissButton = {
          TextButton(onClick = { showResetOrderDialog = false }) { Text("إلغاء") }
        },
      )
    }

    ModalBottomSheet(
      onDismissRequest = { showIndexSheet = false },
      sheetState = sheetState,
      containerColor = MaterialTheme.colorScheme.surface,
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "فهرس $displayTitle ($completedItems / $totalItems)",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = if (isCustomOrderActive) "الترتيب: مخصص" else "الترتيب: أصلي",
              style = MaterialTheme.typography.labelSmall,
              color = if (isCustomOrderActive) MaterialTheme.colorScheme.primary else LocalAzkarColors.current.mutedText,
            )
          }
          FilledTonalButton(
            onClick = { isReorderMode = !isReorderMode },
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            modifier = Modifier
              .heightIn(min = 48.dp)
              .testTag("dhikr_toggle_reorder_mode"),
          ) {
            Icon(
              imageVector = if (isReorderMode) Icons.Rounded.Check else Icons.Rounded.Edit,
              contentDescription = if (isReorderMode) "إنهاء تعديل الترتيب" else "تعديل الترتيب",
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(if (isReorderMode) "تم" else "تعديل الترتيب", fontSize = 12.sp, maxLines = 1)
          }
        }
        if (isCustomOrderActive) {
          OutlinedButton(
            onClick = { showResetOrderDialog = true },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
              .fillMaxWidth()
              .padding(bottom = 8.dp)
              .heightIn(min = 48.dp)
              .testTag("dhikr_reset_order_button"),
          ) {
            Icon(Icons.Rounded.FormatListNumbered, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("إعادة الترتيب الأصلي", fontSize = 13.sp)
          }
        }
        HorizontalDivider(color = LocalAzkarColors.current.cardBorder)
        LazyColumn(
          state = indexListState,
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 400.dp),
        ) {
          itemsIndexed(
            items = category.items,
            key = { _, it -> it.id },
            contentType = { _, _ -> "index_row" },
          ) { index, entry ->
            val effCount = AfterPrayerCycleHelper.effectiveItemCount(
              categoryId = category.id,
              item = entry,
              prayerId = afterPrayerCycle.prayerId,
            )
            val rem = AfterPrayerCycleHelper.remainingForItem(
              categoryId = category.id,
              item = entry,
              dailyProgress = dailyProgress,
              afterPrayerProgress = afterPrayerProgress,
              afterPrayerCycle = afterPrayerCycle,
            )
            val isDone = rem <= 0
            val isCurrent = index == currentIndex && !showCompletedView
            val isDragging = draggingItemId == entry.id
            val elev by animateDpAsState(if (isDragging) 8.dp else 0.dp, label = "dhikr_drag_elev")
            val scale by animateFloatAsState(if (isDragging) 1.02f else 1f, label = "dhikr_drag_scale")

            Surface(
              color = if (isDragging) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
              shadowElevation = elev,
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier
                .fillMaxWidth()
                .animateItem()
                .zIndex(if (isDragging) 2f else 0f)
                .graphicsLayer {
                  scaleX = scale
                  scaleY = scale
                  if (isDragging) translationY = dragOffsetY * 0.2f
                }
                .onSizeChanged { if (it.height > 40) rowHeightPx = it.height },
            ) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .clip(RoundedCornerShape(12.dp))
                  .clickable(enabled = !isReorderMode) {
                    onJumpToDhikr(index)
                    showIndexSheet = false
                  }
                  .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Surface(
                  shape = CircleShape,
                  color = if (isCurrent) {
                    MaterialTheme.colorScheme.primary
                  } else if (isDone) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                  } else {
                    MaterialTheme.colorScheme.surfaceVariant
                  },
                  modifier = Modifier.size(32.dp),
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    if (isDone && !isCurrent && !isReorderMode) {
                      Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "مكتمل",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                      )
                    } else {
                      Text(
                        text = "${index + 1}",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isCurrent) {
                          MaterialTheme.colorScheme.onPrimary
                        } else {
                          MaterialTheme.colorScheme.onSurfaceVariant
                        },
                      )
                    }
                  }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                  text = entry.text.replace("\n", " "),
                  style = MaterialTheme.typography.bodyMedium,
                  fontFamily = dhikrFontFamily,
                  color = MaterialTheme.colorScheme.onSurface,
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(6.dp))
                if (isReorderMode) {
                  Box {
                    IconButton(
                      onClick = { expandedItemMenuId = entry.id },
                      modifier = Modifier.size(48.dp),
                    ) {
                      Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "خيارات ترتيب الذكر",
                        tint = LocalAzkarColors.current.mutedText,
                        modifier = Modifier.size(20.dp),
                      )
                    }
                    DropdownMenu(
                      expanded = expandedItemMenuId == entry.id,
                      onDismissRequest = { expandedItemMenuId = null },
                    ) {
                      DropdownMenuItem(
                        text = { Text("نقل لأعلى") },
                        leadingIcon = { Icon(Icons.Rounded.ArrowUpward, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        enabled = index > 0,
                        onClick = {
                          expandedItemMenuId = null
                          onMoveDhikrItem(index, index - 1)
                        },
                      )
                      DropdownMenuItem(
                        text = { Text("نقل لأسفل") },
                        leadingIcon = { Icon(Icons.Rounded.ArrowDownward, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        enabled = index < category.items.lastIndex,
                        onClick = {
                          expandedItemMenuId = null
                          onMoveDhikrItem(index, index + 1)
                        },
                      )
                      DropdownMenuItem(
                        text = { Text("نقل للأول") },
                        leadingIcon = { Icon(Icons.Rounded.VerticalAlignTop, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        enabled = index > 0,
                        onClick = {
                          expandedItemMenuId = null
                          onMoveDhikrItemToFirst(index)
                        },
                      )
                      DropdownMenuItem(
                        text = { Text("نقل للآخر") },
                        leadingIcon = { Icon(Icons.Rounded.VerticalAlignBottom, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        enabled = index < category.items.lastIndex,
                        onClick = {
                          expandedItemMenuId = null
                          onMoveDhikrItemToLast(index)
                        },
                      )
                    }
                  }
                  Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                      .size(48.dp)
                      .pointerInput(entry.id) {
                        detectDragGesturesAfterLongPress(
                          onDragStart = {
                            draggingItemId = entry.id
                            dragOffsetY = 0f
                            dragVelocityDir = 0
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                          },
                          onDragEnd = {
                            draggingItemId = null
                            dragOffsetY = 0f
                            dragVelocityDir = 0
                          },
                          onDragCancel = {
                            draggingItemId = null
                            dragOffsetY = 0f
                            dragVelocityDir = 0
                          },
                          onDrag = { change, dragAmount ->
                            change.consume()
                            val curItems = latestItems
                            val curIdx = curItems.indexOfFirst { it.id == entry.id }
                            if (curIdx < 0) return@detectDragGesturesAfterLongPress
                            dragOffsetY += dragAmount.y
                            val threshold = (latestRowHeight * 0.65f).coerceAtLeast(48f)
                            if (dragOffsetY > threshold && curIdx < curItems.lastIndex) {
                              latestOnMove(curIdx, curIdx + 1)
                              dragOffsetY -= threshold
                              haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            } else if (dragOffsetY < -threshold && curIdx > 0) {
                              latestOnMove(curIdx, curIdx - 1)
                              dragOffsetY += threshold
                              haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            val layoutInfo = indexListState.layoutInfo
                            val itemInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.key == entry.id }
                            if (itemInfo != null) {
                              dragVelocityDir = when {
                                itemInfo.offset < layoutInfo.viewportStartOffset + 100 && curIdx > 0 -> -1
                                itemInfo.offset + itemInfo.size > layoutInfo.viewportEndOffset - 100 && curIdx < curItems.lastIndex -> 1
                                else -> 0
                              }
                            } else {
                              dragVelocityDir = 0
                            }
                          },
                        )
                      },
                  ) {
                    Icon(
                      imageVector = Icons.Rounded.DragHandle,
                      contentDescription = "سحب لإعادة ترتيب الذكر",
                      tint = if (isDragging) MaterialTheme.colorScheme.primary else LocalAzkarColors.current.gold,
                      modifier = Modifier.size(22.dp),
                    )
                  }
                } else {
                  Text(
                    text = if (isDone) "تم" else "$rem/$effCount",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isDone) {
                      MaterialTheme.colorScheme.primary
                    } else {
                      LocalAzkarColors.current.mutedText
                    },
                  )
                }
              }
            }
            HorizontalDivider(color = LocalAzkarColors.current.cardBorder.copy(alpha = 0.5f))
          }
        }
        Spacer(modifier = Modifier.height(16.dp))
      }
    }
  }

  val selectedInfoItem = selectedInfoItemId?.let { targetId ->
    category.items.firstOrNull { it.id == targetId }
  }
  if (selectedInfoItem != null) {
    val selectedEffectiveCount = AfterPrayerCycleHelper.effectiveItemCount(
      categoryId = category.id,
      item = selectedInfoItem,
      prayerId = afterPrayerCycle.prayerId,
    )
    DhikrInfoBottomSheet(
      item = selectedInfoItem,
      info = dhikrInfoMap[selectedInfoItem.id],
      categoryTitle = displayTitle,
      effectiveCount = selectedEffectiveCount,
      settings = settings,
      onDismiss = { selectedInfoItemId = null },
    )
  }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    containerColor = MaterialTheme.colorScheme.background,
    snackbarHost = { SnackbarHost(snackbarHostState) },
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
  ) { innerPadding ->
    BoxWithConstraints(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      val isWidePane = maxWidth >= 740.dp
      val isNarrowPortrait = maxWidth < 400.dp
      val isCompactHeight = maxHeight < 560.dp
      val contentMaxWidth = if (isWidePane) 1080.dp else 680.dp

      Column(
        modifier = Modifier
          .fillMaxSize()
          .widthIn(max = contentMaxWidth)
          .statusBarsPadding()
          .navigationBarsPadding()
          .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)),
      ) {
        // Top Bar
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          IconButton(
            onClick = onBack,
            modifier = Modifier
              .size(48.dp)
              .testTag("dhikr_back_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
              contentDescription = "رجوع للرئيسية",
              tint = MaterialTheme.colorScheme.onBackground,
            )
          }

          Column(
            modifier = Modifier
              .weight(1f)
              .padding(horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Text(
              text = displayTitle,
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onBackground,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }

          Surface(
            onClick = { showIndexSheet = true },
            shape = RoundedCornerShape(12.dp),
            color = LocalAzkarColors.current.softPrimaryContainer,
            modifier = Modifier.testTag("dhikr_index_button"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Rounded.FormatListBulleted,
                contentDescription = "فهرس الأذكار",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
              )
              Text(
                text = "${(currentIndex + 1).coerceAtMost(totalItems)} / $totalItems",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
              )
            }
          }
        }

        LinearProgressIndicator(
          progress = { overallProgress },
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .height(5.dp)
            .clip(RoundedCornerShape(4.dp)),
          color = MaterialTheme.colorScheme.primary,
          trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
          strokeCap = StrokeCap.Round,
        )

        Spacer(modifier = Modifier.height(12.dp))

        AnimatedVisibility(
          visible = showLongPressHintInVisit && !showCompletedView && category.items.isNotEmpty(),
          enter = fadeIn(animationSpec = tween(200)),
          exit = fadeOut(animationSpec = tween(150)),
        ) {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = LocalAzkarColors.current.softPrimaryContainer,
            border = BorderStroke(
              1.dp,
              MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
            ),
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 20.dp)
              .padding(bottom = 10.dp)
              .testTag("dhikr_long_press_hint"),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                imageVector = Icons.Rounded.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = "اضغط مطولًا على أي ذكر لمعرفة المزيد",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f),
              )
              IconButton(
                onClick = { showLongPressHintInVisit = false },
                modifier = Modifier
                  .size(48.dp)
                  .testTag("dhikr_long_press_hint_dismiss"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Close,
                  contentDescription = "إخفاء التلميح",
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(16.dp),
                )
              }
            }
          }
        }

        if (showCompletedView || category.items.isEmpty()) {
          // Completion screen
          Box(
            modifier = Modifier
              .fillMaxSize()
              .padding(24.dp),
            contentAlignment = Alignment.Center,
          ) {
            Card(
              shape = MaterialTheme.shapes.extraLarge,
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
              border = BorderStroke(1.dp, LocalAzkarColors.current.cardBorder),
              elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
              modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth(),
            ) {
              Column(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
              ) {
                Surface(
                  shape = CircleShape,
                  color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                  modifier = Modifier.size(84.dp),
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    Icon(
                      imageVector = Icons.Rounded.CheckCircle,
                      contentDescription = "تم إتمام الأذكار",
                      tint = MaterialTheme.colorScheme.primary,
                      modifier = Modifier.size(48.dp),
                    )
                  }
                }
                Spacer(modifier = Modifier.height(20.dp))
                Text(
                  text = "تقبل الله طاعتكم",
                  style = MaterialTheme.typography.headlineMedium,
                  color = MaterialTheme.colorScheme.onSurface,
                  textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                  text = if (isAfterPrayer) {
                    "أتممت $displayTitle كاملة، جعلها الله في ميزان حسناتك."
                  } else {
                    "أتممت ${category.title} كاملة لهذا اليوم، جعلها الله في ميزان حسناتك."
                  },
                  style = MaterialTheme.typography.bodyMedium,
                  color = LocalAzkarColors.current.mutedText,
                  textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(28.dp))
                Button(
                  onClick = onBack,
                  modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("completion_home_button"),
                  shape = RoundedCornerShape(16.dp),
                ) {
                  Text("العودة للرئيسية", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(
                  onClick = onRestartCategory,
                  modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("completion_restart_button"),
                  shape = RoundedCornerShape(16.dp),
                ) {
                  Text("إعادة قراءة الأذكار", style = MaterialTheme.typography.labelLarge)
                }
              }
            }
          }
        } else {
          val safeIndex = currentIndex.coerceIn(0, category.items.lastIndex)
          val item = category.items[safeIndex]
          val effectiveItemCount = AfterPrayerCycleHelper.effectiveItemCount(
            categoryId = category.id,
            item = item,
            prayerId = afterPrayerCycle.prayerId,
          )
          val remaining = AfterPrayerCycleHelper.remainingForItem(
            categoryId = category.id,
            item = item,
            dailyProgress = dailyProgress,
            afterPrayerProgress = afterPrayerProgress,
            afterPrayerCycle = afterPrayerCycle,
          )
          val isItemDone = remaining <= 0

          val readingCard: @Composable (Modifier) -> Unit = { cardModifier ->
            CompositionLocalProvider(LocalHapticFeedback provides NoOpHapticFeedback) {
              Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(
                  width = if (isItemDone) 1.5.dp else 1.dp,
                  color = if (isItemDone) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                  } else {
                    LocalAzkarColors.current.cardBorder
                  },
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                modifier = cardModifier
                  .clip(MaterialTheme.shapes.large)
                  .combinedClickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = androidx.compose.material3.ripple(),
                    onClickLabel = "عدّ الذكر",
                    onClick = onTapCount,
                    onLongClickLabel = "معلومات الذكر",
                    onLongClick = {
                      showLongPressHintInVisit = false
                      onDhikrInfoHintShown()
                      onDhikrLongPressHaptic()
                      selectedInfoItemId = item.id
                    },
                  )
                  .testTag("dhikr_card_tap_area"),
              ) {
              AnimatedContent(
                targetState = item,
                contentKey = { it.id },
                transitionSpec = {
                  (fadeIn(animationSpec = tween(140)) togetherWith fadeOut(animationSpec = tween(110)))
                    .using(SizeTransform(clip = false))
                },
                label = "dhikr_text_transition",
                modifier = Modifier.fillMaxSize(),
              ) { animatedItem ->
                val animatedCount = AfterPrayerCycleHelper.effectiveItemCount(
                  categoryId = category.id,
                  item = animatedItem,
                  prayerId = afterPrayerCycle.prayerId,
                )
                Column(
                  modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 24.dp),
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.Center,
                ) {
                  Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = LocalAzkarColors.current.softPrimaryContainer,
                  ) {
                    Text(
                      text = "التكرار المطلوب: $animatedCount",
                      style = MaterialTheme.typography.labelMedium,
                      color = MaterialTheme.colorScheme.primary,
                      modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    )
                  }

                  Spacer(modifier = Modifier.height(20.dp))

                  if (animatedItem.segments.isNotEmpty()) {
                    val quranFontFamily = fontFamilyForQuranChoice(settings.dhikrFontChoice)
                    val styledText = remember(animatedItem, dhikrFontFamily, quranFontFamily, settings.dhikrFontChoice, settings.dhikrFontSizeSp) {
                      buildAnnotatedString {
                        animatedItem.segments.forEach { seg ->
                          when (seg) {
                            is DhikrSegment.QuranVerse -> withStyle(
                              SpanStyle(
                                fontFamily = quranFontFamily,
                                fontSize = (settings.dhikrFontSizeSp + 1f).sp,
                              ),
                            ) {
                              append(QuranDisplayTextFormatter.formatForQuranDisplay(seg.text, settings.dhikrFontChoice))
                            }
                            is DhikrSegment.PlainText -> withStyle(
                              SpanStyle(
                                fontFamily = dhikrFontFamily,
                                fontSize = settings.dhikrFontSizeSp.sp,
                              ),
                            ) {
                              append(seg.text)
                            }
                          }
                        }
                      }
                    }
                    Text(
                      text = styledText,
                      lineHeight = (settings.dhikrFontSizeSp * 1.75f).sp,
                      fontWeight = FontWeight.Normal,
                      color = MaterialTheme.colorScheme.onSurface,
                      textAlign = TextAlign.Center,
                    )
                  } else {
                    Text(
                      text = animatedItem.text,
                      fontFamily = dhikrFontFamily,
                      fontSize = settings.dhikrFontSizeSp.sp,
                      lineHeight = (settings.dhikrFontSizeSp * 1.65f).sp,
                      fontWeight = FontWeight.Normal,
                      color = MaterialTheme.colorScheme.onSurface,
                      textAlign = TextAlign.Center,
                    )
                  }

                  if (settings.showNote && !animatedItem.note.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(20.dp))
                    Surface(
                      shape = RoundedCornerShape(14.dp),
                      color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                      modifier = Modifier.fillMaxWidth(),
                    ) {
                      Text(
                        text = animatedItem.note,
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalAzkarColors.current.mutedText,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                      )
                    }
                  }
                }
              }
            }
            }
          }

          val utilityButtons: @Composable () -> Unit = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              FilledTonalIconButton(
                onClick = onResetDhikr,
                modifier = Modifier
                  .size(48.dp)
                  .testTag("dhikr_reset_button"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Refresh,
                  contentDescription = "إعادة عداد هذا الذكر",
                )
              }

              FilledTonalIconButton(
                onClick = {
                  try {
                    clipboardManager.setText(AnnotatedString(item.text))
                    scope.launch {
                      snackbarHostState.showSnackbar("تم نسخ الذكر")
                    }
                  } catch (_: Exception) {
                    scope.launch {
                      snackbarHostState.showSnackbar("تعذر النسخ")
                    }
                  }
                },
                modifier = Modifier
                  .size(48.dp)
                  .testTag("dhikr_copy_button"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.ContentCopy,
                  contentDescription = "نسخ الذكر",
                )
              }

              FilledTonalIconButton(
                onClick = {
                  try {
                    val shareText = buildString {
                      append(item.text)
                      if (!item.note.isNullOrBlank()) {
                        append("\n\n— ")
                        append(item.note)
                      }
                    }
                    val intent = Intent(Intent.ACTION_SEND).apply {
                      type = "text/plain"
                      putExtra(Intent.EXTRA_TEXT, shareText)
                    }
                    context.startActivity(Intent.createChooser(intent, "مشاركة الذكر"))
                  } catch (_: Exception) {
                    scope.launch {
                      snackbarHostState.showSnackbar("تعذر فتح المشاركة")
                    }
                  }
                },
                modifier = Modifier
                  .size(48.dp)
                  .testTag("dhikr_share_button"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Share,
                  contentDescription = "مشاركة الذكر",
                )
              }
            }
          }

          if (isWidePane) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 20.dp)
                .padding(bottom = 16.dp),
              horizontalArrangement = Arrangement.spacedBy(20.dp),
            ) {
              readingCard(
                Modifier
                  .weight(1.35f)
                  .fillMaxHeight(),
              )

              Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, LocalAzkarColors.current.cardBorder),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                modifier = Modifier
                  .weight(0.85f)
                  .fillMaxHeight(),
              ) {
                  Column(
                    modifier = Modifier
                      .fillMaxSize()
                      .verticalScroll(rememberScrollState())
                      .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween,
                  ) {
                    Spacer(modifier = Modifier.height(4.dp))

                    CircularProgressCounterButton(
                      remaining = remaining,
                      total = effectiveItemCount,
                      isCompleted = isItemDone,
                      label = if (effectiveItemCount > 1) "من $effectiveItemCount" else "متبقي",
                      onClick = onTapCount,
                      size = if (isCompactHeight) 124.dp else 156.dp,
                      testTag = "dhikr_counter_button",
                    )

                    Column(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalAlignment = Alignment.CenterHorizontally,
                      verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                      utilityButtons()

                      Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                      ) {
                        OutlinedButton(
                          onClick = onPrevious,
                          enabled = safeIndex > 0,
                          modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("dhikr_prev_button"),
                          shape = RoundedCornerShape(14.dp),
                          contentPadding = PaddingValues(horizontal = 10.dp),
                        ) {
                          Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                            contentDescription = "السابق",
                          )
                          Spacer(modifier = Modifier.width(4.dp))
                          Text("السابق", maxLines = 1)
                        }

                        Button(
                          onClick = onNext,
                          modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("dhikr_next_button"),
                          shape = RoundedCornerShape(14.dp),
                          contentPadding = PaddingValues(horizontal = 10.dp),
                        ) {
                          Text(
                            text = if (safeIndex == totalItems - 1) "إنهاء" else "التالي",
                            maxLines = 1,
                          )
                          Spacer(modifier = Modifier.width(4.dp))
                          Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = "التالي",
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
                  .fillMaxWidth()
                  .weight(1f)
                  .padding(horizontal = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
              ) {
                readingCard(
                  Modifier
                    .fillMaxWidth()
                    .weight(1f),
                )

                Spacer(modifier = Modifier.height(if (isCompactHeight) 10.dp else 18.dp))

                CircularProgressCounterButton(
                  remaining = remaining,
                  total = effectiveItemCount,
                  isCompleted = isItemDone,
                  label = if (effectiveItemCount > 1) "من $effectiveItemCount" else "متبقي",
                  onClick = onTapCount,
                  size = if (isCompactHeight) 96.dp else 124.dp,
                  testTag = "dhikr_counter_button",
                )

                Spacer(modifier = Modifier.height(if (isCompactHeight) 10.dp else 14.dp))

                if (isNarrowPortrait) {
                  Column(
                    modifier = Modifier
                      .fillMaxWidth()
                      .padding(bottom = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    utilityButtons()

                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                      OutlinedButton(
                        onClick = onPrevious,
                        enabled = safeIndex > 0,
                        modifier = Modifier
                          .weight(1f)
                          .height(48.dp)
                          .testTag("dhikr_prev_button"),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                      ) {
                        Icon(
                          imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                          contentDescription = "السابق",
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("السابق", maxLines = 1, overflow = TextOverflow.Ellipsis)
                      }

                      Button(
                        onClick = onNext,
                        modifier = Modifier
                          .weight(1f)
                          .height(48.dp)
                          .testTag("dhikr_next_button"),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                      ) {
                        Text(
                          text = if (safeIndex == totalItems - 1) "إنهاء" else "التالي",
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                          imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                          contentDescription = "التالي",
                        )
                      }
                    }
                  }
                } else {
                  Row(
                    modifier = Modifier
                      .fillMaxWidth()
                      .padding(bottom = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    OutlinedButton(
                      onClick = onPrevious,
                      enabled = safeIndex > 0,
                      modifier = Modifier
                        .height(48.dp)
                        .testTag("dhikr_prev_button"),
                      shape = RoundedCornerShape(14.dp),
                      contentPadding = PaddingValues(horizontal = 12.dp),
                    ) {
                      Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        contentDescription = "السابق",
                      )
                      Spacer(modifier = Modifier.width(2.dp))
                      Text("السابق", maxLines = 1)
                    }

                    utilityButtons()

                    Button(
                      onClick = onNext,
                      modifier = Modifier
                        .height(48.dp)
                        .testTag("dhikr_next_button"),
                      shape = RoundedCornerShape(14.dp),
                      contentPadding = PaddingValues(horizontal = 12.dp),
                    ) {
                      Text(
                        text = if (safeIndex == totalItems - 1) "إنهاء" else "التالي",
                        maxLines = 1,
                      )
                      Spacer(modifier = Modifier.width(2.dp))
                      Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = "التالي",
                      )
                    }
                  }
                }
              }
            }
          }
        }
      }
    }
  }
