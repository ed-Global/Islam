package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.VerticalAlignBottom
import androidx.compose.material.icons.rounded.VerticalAlignTop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.audio.QuranQueueManager
import com.example.audio.QuranQueueMode
import com.example.model.SurahRevelationType
import com.example.model.SurahSummary
import com.example.model.toArabicIndicDigits
import com.example.ui.components.ArabesqueHeaderBackground
import com.example.ui.theme.LocalAzkarColors
import kotlinx.coroutines.delay

@Composable
fun QuranQueueEditorScreen(
  surahs: List<SurahSummary>,
  queueMode: QuranQueueMode,
  activeOrder: List<Int>,
  customOrder: List<Int>,
  excludedSurahs: Set<Int>,
  activeSurahId: Int?,
  onMoveActiveItem: (fromIndex: Int, toIndex: Int) -> Unit,
  onMoveItemToFirst: (fromIndex: Int) -> Unit,
  onMoveItemToLast: (fromIndex: Int) -> Unit,
  onRemoveFromQueue: (surahId: Int) -> Unit,
  onReshuffle: () -> Unit,
  onResetToOriginal: () -> Unit,
  onReverseOrder: () -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onBack)

  val extended = LocalAzkarColors.current
  val primary = MaterialTheme.colorScheme.primary
  val gold = extended.gold
  val haptic = LocalHapticFeedback.current
  val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
  val surahById = remember(surahs) { surahs.associateBy { it.id } }

  val displayedIds = remember(queueMode, activeOrder, customOrder, excludedSurahs) {
    when (queueMode) {
      QuranQueueMode.SHUFFLE -> activeOrder.ifEmpty { QuranQueueManager.DEFAULT_MUSHAF_ORDER }
      QuranQueueMode.CUSTOM -> QuranQueueManager.buildCustomActiveOrder(customOrder, excludedSurahs)
      QuranQueueMode.MUSHAF_ORDER -> QuranQueueManager.DEFAULT_MUSHAF_ORDER
    }
  }
  val currentPlayingIndex = remember(displayedIds, activeSurahId) {
    activeSurahId?.let { displayedIds.indexOf(it) } ?: -1
  }

  var showResetConfirm by remember { mutableStateOf(false) }
  var showReshuffleConfirm by remember { mutableStateOf(false) }
  var expandedMenuSurahId by remember { mutableStateOf<Int?>(null) }

  val listState = rememberLazyListState()
  var draggingSurahId by remember { mutableStateOf<Int?>(null) }
  var dragOffsetY by remember { mutableFloatStateOf(0f) }
  var dragVelocityDir by remember { mutableIntStateOf(0) } // -1 up, 0 none, +1 down
  var estimatedRowHeightPx by remember { mutableIntStateOf(160) }

  val latestIds by rememberUpdatedState(displayedIds)
  val latestRowHeightPx by rememberUpdatedState(estimatedRowHeightPx)
  val latestOnMove by rememberUpdatedState(onMoveActiveItem)

  // Smooth auto-scroll when dragging near top or bottom edges of the list
  LaunchedEffect(draggingSurahId, dragVelocityDir) {
    if (draggingSurahId == null || dragVelocityDir == 0) return@LaunchedEffect
    while (draggingSurahId != null && dragVelocityDir != 0) {
      listState.scrollBy(dragVelocityDir * 24f)
      delay(16L)
    }
  }

  if (showResetConfirm) {
    AlertDialog(
      onDismissRequest = { showResetConfirm = false },
      icon = {
        Icon(
          imageVector = Icons.Rounded.FormatListNumbered,
          contentDescription = null,
          tint = primary,
        )
      },
      title = { Text("إعادة الترتيب الأصلي") },
      text = { Text("هل تريد إعادة قائمة السور إلى ترتيب المصحف الأصلي واستعادة أي سور محذوفة من القائمة؟") },
      confirmButton = {
        TextButton(
          onClick = {
            showResetConfirm = false
            onResetToOriginal()
          },
          modifier = Modifier.testTag("queue_editor_confirm_reset"),
        ) {
          Text("إعادة", fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { showResetConfirm = false }) {
          Text("إلغاء")
        }
      },
    )
  }

  if (showReshuffleConfirm) {
    AlertDialog(
      onDismissRequest = { showReshuffleConfirm = false },
      icon = {
        Icon(
          imageVector = Icons.Rounded.Shuffle,
          contentDescription = null,
          tint = gold,
        )
      },
      title = { Text("إعادة خلط السور") },
      text = { Text("سيتم إنشاء ترتيب عشوائي جديد يبدأ من السورة الحالية. هل تريد المتابعة؟") },
      confirmButton = {
        TextButton(
          onClick = {
            showReshuffleConfirm = false
            onReshuffle()
          },
          modifier = Modifier.testTag("queue_editor_confirm_reshuffle"),
        ) {
          Text("إعادة خلط", fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { showReshuffleConfirm = false }) {
          Text("إلغاء")
        }
      },
    )
  }

  Column(
    modifier = modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp)),
    ) {
      ArabesqueHeaderBackground(modifier = Modifier.matchParentSize())
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(top = statusBarTop + 10.dp, bottom = 14.dp, start = 10.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(
          onClick = onBack,
          modifier = Modifier
            .size(48.dp)
            .testTag("queue_editor_back_button"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = "رجوع",
            tint = Color.White,
          )
        }
        Spacer(modifier = Modifier.width(4.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "تعديل ترتيب السور",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = "${QuranQueueManager.modeIndicatorLabelAr(queueMode)} • ${toArabicIndicDigits(displayedIds.size)} سورة",
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.9f),
          )
        }
      }
    }

    // Action controls bar
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .widthIn(max = 760.dp)
        .padding(horizontal = 16.dp, vertical = 10.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      OutlinedButton(
        onClick = { showResetConfirm = true },
        shape = RoundedCornerShape(12.dp),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
        modifier = Modifier
          .weight(1f)
          .heightIn(min = 48.dp)
          .testTag("queue_editor_reset_mushaf"),
      ) {
        Icon(
          imageVector = Icons.Rounded.FormatListNumbered,
          contentDescription = "إعادة الترتيب الأصلي",
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text("إعادة الأصلي", maxLines = 1, fontSize = 12.sp, overflow = TextOverflow.Ellipsis)
      }

      if (queueMode == QuranQueueMode.SHUFFLE) {
        OutlinedButton(
          onClick = { showReshuffleConfirm = true },
          shape = RoundedCornerShape(12.dp),
          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
          modifier = Modifier
            .weight(1f)
            .heightIn(min = 48.dp)
            .testTag("queue_editor_reshuffle_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Shuffle,
            contentDescription = "إعادة خلط السور",
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text("إعادة خلط", maxLines = 1, fontSize = 12.sp, overflow = TextOverflow.Ellipsis)
        }
      } else {
        OutlinedButton(
          onClick = onReverseOrder,
          shape = RoundedCornerShape(12.dp),
          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
          modifier = Modifier
            .weight(1f)
            .heightIn(min = 48.dp)
            .testTag("queue_editor_reverse_order"),
        ) {
          Icon(
            imageVector = Icons.Rounded.SwapVert,
            contentDescription = "عكس الترتيب",
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text("عكس الترتيب", maxLines = 1, fontSize = 12.sp, overflow = TextOverflow.Ellipsis)
        }
      }
    }

    Text(
      text = "اسحب مطوّلًا من مقبض الخطوط الثلاثة لتحريك السورة فورًا، أو استخدم قائمة الخيارات (⋮).",
      style = MaterialTheme.typography.labelSmall,
      color = extended.mutedText,
      modifier = Modifier
        .fillMaxWidth()
        .widthIn(max = 760.dp)
        .padding(horizontal = 16.dp, vertical = 2.dp),
    )

    LazyColumn(
      state = listState,
      contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier
        .weight(1f)
        .fillMaxWidth()
        .widthIn(max = 760.dp)
        .testTag("queue_editor_list"),
    ) {
      itemsIndexed(
        items = displayedIds,
        key = { _, surahId -> surahId },
      ) { index, surahId ->
        val summary = surahById[surahId]
        val isDragging = draggingSurahId == surahId
        val isCurrent = surahId == activeSurahId
        val isPlayedBefore = queueMode == QuranQueueMode.SHUFFLE && currentPlayingIndex > 0 && index < currentPlayingIndex
        val canRemove = displayedIds.size > 1
        val elevation by animateDpAsState(if (isDragging) 10.dp else 0.dp, label = "queue_drag_elev")
        val scale by animateFloatAsState(if (isDragging) 1.03f else 1f, label = "queue_drag_scale")

        Card(
          shape = RoundedCornerShape(14.dp),
          colors = CardDefaults.cardColors(
            containerColor = when {
              isDragging -> MaterialTheme.colorScheme.primaryContainer
              isCurrent -> extended.softPrimaryContainer
              isPlayedBefore -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
              else -> MaterialTheme.colorScheme.surface
            },
          ),
          border = BorderStroke(
            width = if (isDragging || isCurrent) 1.5.dp else 1.dp,
            color = when {
              isDragging -> primary
              isCurrent -> primary.copy(alpha = 0.65f)
              else -> extended.cardBorder
            },
          ),
          elevation = CardDefaults.cardElevation(defaultElevation = elevation),
          modifier = Modifier
            .fillMaxWidth()
            .animateItem()
            .zIndex(if (isDragging) 2f else 0f)
            .graphicsLayer {
              scaleX = scale
              scaleY = scale
              if (isDragging) translationY = dragOffsetY * 0.25f
            }
            .onSizeChanged { if (it.height > 40) estimatedRowHeightPx = it.height },
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(start = 10.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            // Order number at start side
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = if (isCurrent) primary else extended.softPrimaryContainer,
              modifier = Modifier.size(34.dp),
            ) {
              Box(contentAlignment = Alignment.Center) {
                if (isCurrent) {
                  Icon(
                    imageVector = Icons.Rounded.GraphicEq,
                    contentDescription = "قيد التشغيل الآن",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(18.dp),
                  )
                } else {
                  Text(
                    text = toArabicIndicDigits(index + 1),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (isPlayedBefore) extended.mutedText else primary,
                  )
                }
              }
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = summary?.nameAr ?: "سورة ${toArabicIndicDigits(surahId)}",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold,
                color = if (isPlayedBefore) extended.mutedText else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              val statusLabel = when {
                isCurrent -> "قيد التشغيل الآن"
                isPlayedBefore -> "تم تشغيلها"
                queueMode == QuranQueueMode.SHUFFLE && currentPlayingIndex >= 0 && index > currentPlayingIndex -> "التالية في القائمة"
                summary != null -> {
                  val place = if (summary.type == SurahRevelationType.MECCAN) "مكية" else "مدنية"
                  "$place • ${toArabicIndicDigits(summary.totalVerses)} آية"
                }
                else -> ""
              }
              if (statusLabel.isNotBlank()) {
                Text(
                  text = statusLabel,
                  style = MaterialTheme.typography.labelSmall,
                  color = if (isCurrent) primary else extended.mutedText,
                  maxLines = 1,
                )
              }
            }

            // Overflow actions menu (⋮)
            Box {
              IconButton(
                onClick = { expandedMenuSurahId = surahId },
                modifier = Modifier
                  .size(48.dp)
                  .testTag("queue_more_menu_$surahId"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.MoreVert,
                  contentDescription = "خيارات ترتيب السورة",
                  tint = extended.mutedText,
                  modifier = Modifier.size(20.dp),
                )
              }
              DropdownMenu(
                expanded = expandedMenuSurahId == surahId,
                onDismissRequest = { expandedMenuSurahId = null },
              ) {
                DropdownMenuItem(
                  text = { Text("نقل لأعلى") },
                  leadingIcon = { Icon(Icons.Rounded.ArrowUpward, contentDescription = null, modifier = Modifier.size(18.dp)) },
                  enabled = index > 0,
                  onClick = {
                    expandedMenuSurahId = null
                    onMoveActiveItem(index, index - 1)
                  },
                )
                DropdownMenuItem(
                  text = { Text("نقل لأسفل") },
                  leadingIcon = { Icon(Icons.Rounded.ArrowDownward, contentDescription = null, modifier = Modifier.size(18.dp)) },
                  enabled = index < displayedIds.lastIndex,
                  onClick = {
                    expandedMenuSurahId = null
                    onMoveActiveItem(index, index + 1)
                  },
                )
                DropdownMenuItem(
                  text = { Text("نقل للأول") },
                  leadingIcon = { Icon(Icons.Rounded.VerticalAlignTop, contentDescription = null, modifier = Modifier.size(18.dp)) },
                  enabled = index > 0,
                  onClick = {
                    expandedMenuSurahId = null
                    onMoveItemToFirst(index)
                  },
                )
                DropdownMenuItem(
                  text = { Text("نقل للآخر") },
                  leadingIcon = { Icon(Icons.Rounded.VerticalAlignBottom, contentDescription = null, modifier = Modifier.size(18.dp)) },
                  enabled = index < displayedIds.lastIndex,
                  onClick = {
                    expandedMenuSurahId = null
                    onMoveItemToLast(index)
                  },
                )
                HorizontalDivider()
                DropdownMenuItem(
                  text = {
                    Text(
                      "حذف من القائمة",
                      color = if (canRemove) MaterialTheme.colorScheme.error else extended.mutedText,
                    )
                  },
                  leadingIcon = {
                    Icon(
                      Icons.Rounded.DeleteOutline,
                      contentDescription = null,
                      tint = if (canRemove) MaterialTheme.colorScheme.error else extended.mutedText,
                      modifier = Modifier.size(18.dp),
                    )
                  },
                  enabled = canRemove,
                  onClick = {
                    expandedMenuSurahId = null
                    onRemoveFromQueue(surahId)
                  },
                )
              }
            }

            // 3-line drag handle at end side
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .size(48.dp)
                .pointerInput(surahId) {
                  detectDragGesturesAfterLongPress(
                    onDragStart = {
                      draggingSurahId = surahId
                      dragOffsetY = 0f
                      dragVelocityDir = 0
                      haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    },
                    onDragEnd = {
                      draggingSurahId = null
                      dragOffsetY = 0f
                      dragVelocityDir = 0
                    },
                    onDragCancel = {
                      draggingSurahId = null
                      dragOffsetY = 0f
                      dragVelocityDir = 0
                    },
                    onDrag = { change, dragAmount ->
                      change.consume()
                      val currentList = latestIds
                      val currentIdx = currentList.indexOf(surahId)
                      if (currentIdx < 0) return@detectDragGesturesAfterLongPress
                      dragOffsetY += dragAmount.y
                      val threshold = (latestRowHeightPx * 0.65f).coerceAtLeast(52f)
                      if (dragOffsetY > threshold && currentIdx < currentList.lastIndex) {
                        latestOnMove(currentIdx, currentIdx + 1)
                        dragOffsetY -= threshold
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                      } else if (dragOffsetY < -threshold && currentIdx > 0) {
                        latestOnMove(currentIdx, currentIdx - 1)
                        dragOffsetY += threshold
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                      }

                      // Update edge auto-scroll direction
                      val layoutInfo = listState.layoutInfo
                      val draggedInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.key == surahId }
                      if (draggedInfo != null) {
                        val edgePx = 140
                        val itemTop = draggedInfo.offset
                        val itemBottom = draggedInfo.offset + draggedInfo.size
                        dragVelocityDir = when {
                          itemTop < layoutInfo.viewportStartOffset + edgePx && currentIdx > 0 -> -1
                          itemBottom > layoutInfo.viewportEndOffset - edgePx && currentIdx < currentList.lastIndex -> 1
                          else -> 0
                        }
                      } else {
                        dragVelocityDir = 0
                      }
                    },
                  )
                }
                .testTag("queue_drag_handle_$surahId"),
            ) {
              Icon(
                imageVector = Icons.Rounded.DragHandle,
                contentDescription = "سحب لإعادة الترتيب",
                tint = if (isDragging) primary else gold,
                modifier = Modifier.size(22.dp),
              )
            }
          }
        }
      }
    }
  }
}
