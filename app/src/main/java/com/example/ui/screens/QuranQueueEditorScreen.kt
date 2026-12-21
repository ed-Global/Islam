package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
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
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.audio.QuranQueueManager
import com.example.model.SurahSummary
import com.example.model.toArabicIndicDigits
import com.example.ui.components.ArabesqueHeaderBackground
import com.example.ui.theme.LocalAzkarColors

@Composable
fun QuranQueueEditorScreen(
  surahs: List<SurahSummary>,
  customOrder: List<Int>,
  excludedSurahs: Set<Int>,
  onMoveItem: (fromIndex: Int, toIndex: Int) -> Unit,
  onToggleExcluded: (surahId: Int) -> Unit,
  onResetToMushaf: () -> Unit,
  onReverseOrder: () -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onBack)

  val extended = LocalAzkarColors.current
  val primary = MaterialTheme.colorScheme.primary
  val gold = extended.gold
  val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
  val surahById = remember(surahs) { surahs.associateBy { it.id } }
  val orderedIds = remember(customOrder) { QuranQueueManager.normalizeCustomOrder(customOrder) }
  val activeCount = remember(orderedIds, excludedSurahs) { orderedIds.count { it !in excludedSurahs } }

  val listState = rememberLazyListState()
  var draggingSurahId by remember { mutableStateOf<Int?>(null) }
  var dragAccumulatedPx by remember { mutableFloatStateOf(0f) }
  var estimatedRowHeightPx by remember { mutableIntStateOf(160) }
  val latestOrderedIds by rememberUpdatedState(orderedIds)
  val latestRowHeightPx by rememberUpdatedState(estimatedRowHeightPx)
  val latestOnMoveItem by rememberUpdatedState(onMoveItem)

  Column(
    modifier = modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    // Compact top header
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
            text = "الفعّال: ${toArabicIndicDigits(activeCount)} من ${toArabicIndicDigits(orderedIds.size)} سورة",
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.88f),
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
        onClick = onResetToMushaf,
        shape = RoundedCornerShape(12.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        modifier = Modifier
          .weight(1f)
          .heightIn(min = 48.dp)
          .testTag("queue_editor_reset_mushaf"),
      ) {
        Icon(
          imageVector = Icons.Rounded.FormatListNumbered,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text("ترتيب المصحف", maxLines = 1, fontSize = 13.sp, overflow = TextOverflow.Ellipsis)
      }

      OutlinedButton(
        onClick = onReverseOrder,
        shape = RoundedCornerShape(12.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        modifier = Modifier
          .weight(1f)
          .heightIn(min = 48.dp)
          .testTag("queue_editor_reverse_order"),
      ) {
        Icon(
          imageVector = Icons.Rounded.SwapVert,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text("عكس الترتيب", maxLines = 1, fontSize = 13.sp, overflow = TextOverflow.Ellipsis)
      }
    }

    Text(
      text = "اضغط مطوّلًا على أيقونة السحب لتحريك السورة، أو استخدم أزرار الأعلى والأسفل.",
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
        items = orderedIds,
        key = { _, surahId -> surahId },
      ) { index, surahId ->
        val summary = surahById[surahId]
        val isExcluded = surahId in excludedSurahs
        val isDragging = draggingSurahId == surahId
        val isOnlyRemainingActive = !isExcluded && activeCount <= 1

        Card(
          shape = RoundedCornerShape(14.dp),
          colors = CardDefaults.cardColors(
            containerColor = when {
              isDragging -> MaterialTheme.colorScheme.primaryContainer
              isExcluded -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
              else -> MaterialTheme.colorScheme.surface
            },
          ),
          border = BorderStroke(
            width = if (isDragging) 1.5.dp else 1.dp,
            color = if (isDragging) primary else extended.cardBorder,
          ),
          elevation = CardDefaults.cardElevation(defaultElevation = if (isDragging) 4.dp else 0.dp),
          modifier = Modifier
            .fillMaxWidth()
            .zIndex(if (isDragging) 1f else 0f)
            .onSizeChanged { if (it.height > 40) estimatedRowHeightPx = it.height },
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(start = 4.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Checkbox(
              checked = !isExcluded,
              enabled = !isOnlyRemainingActive,
              onCheckedChange = { onToggleExcluded(surahId) },
              modifier = Modifier
                .size(48.dp)
                .testTag("queue_item_checkbox_$surahId"),
            )

            Surface(
              shape = RoundedCornerShape(10.dp),
              color = if (isExcluded) MaterialTheme.colorScheme.surfaceVariant else extended.softPrimaryContainer,
              modifier = Modifier.size(32.dp),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Text(
                  text = toArabicIndicDigits(index + 1),
                  style = MaterialTheme.typography.labelMedium,
                  fontWeight = FontWeight.Bold,
                  color = if (isExcluded) extended.mutedText else primary,
                )
              }
            }

            Spacer(modifier = Modifier.width(6.dp))

            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = summary?.nameAr ?: "سورة ${toArabicIndicDigits(surahId)}",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (isExcluded) extended.mutedText else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              if (summary != null) {
                val place = if (summary.type == com.example.model.SurahRevelationType.MECCAN) "مكية" else "مدنية"
                Text(
                  text = "$place • ${toArabicIndicDigits(summary.totalVerses)} آية",
                  style = MaterialTheme.typography.labelSmall,
                  color = extended.mutedText,
                  maxLines = 1,
                )
              }
            }

            IconButton(
              onClick = { if (index > 0) onMoveItem(index, index - 1) },
              enabled = index > 0,
              modifier = Modifier
                .size(48.dp)
                .testTag("queue_move_up_$surahId"),
            ) {
              Icon(
                imageVector = Icons.Rounded.ArrowUpward,
                contentDescription = "تحريك للأعلى",
                modifier = Modifier.size(18.dp),
                tint = if (index > 0) gold else extended.mutedText.copy(alpha = 0.35f),
              )
            }

            IconButton(
              onClick = { if (index < orderedIds.lastIndex) onMoveItem(index, index + 1) },
              enabled = index < orderedIds.lastIndex,
              modifier = Modifier
                .size(48.dp)
                .testTag("queue_move_down_$surahId"),
            ) {
              Icon(
                imageVector = Icons.Rounded.ArrowDownward,
                contentDescription = "تحريك للأسفل",
                modifier = Modifier.size(18.dp),
                tint = if (index < orderedIds.lastIndex) gold else extended.mutedText.copy(alpha = 0.35f),
              )
            }

            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .size(48.dp)
                .pointerInput(surahId) {
                  detectDragGesturesAfterLongPress(
                    onDragStart = {
                      draggingSurahId = surahId
                      dragAccumulatedPx = 0f
                    },
                    onDragEnd = {
                      draggingSurahId = null
                      dragAccumulatedPx = 0f
                    },
                    onDragCancel = {
                      draggingSurahId = null
                      dragAccumulatedPx = 0f
                    },
                    onDrag = { change, dragAmount ->
                      change.consume()
                      val currentList = latestOrderedIds
                      val currentDragIdx = currentList.indexOf(surahId)
                      if (currentDragIdx < 0) return@detectDragGesturesAfterLongPress
                      dragAccumulatedPx += dragAmount.y
                      val threshold = (latestRowHeightPx * 0.65f).coerceAtLeast(56f)
                      if (dragAccumulatedPx > threshold && currentDragIdx < currentList.lastIndex) {
                        latestOnMoveItem(currentDragIdx, currentDragIdx + 1)
                        dragAccumulatedPx -= threshold
                      } else if (dragAccumulatedPx < -threshold && currentDragIdx > 0) {
                        latestOnMoveItem(currentDragIdx, currentDragIdx - 1)
                        dragAccumulatedPx += threshold
                      }
                    },
                  )
                }
                .testTag("queue_drag_handle_$surahId"),
            ) {
              Icon(
                imageVector = Icons.Rounded.DragHandle,
                contentDescription = "سحب لإعادة الترتيب",
                tint = if (isDragging) primary else extended.mutedText,
                modifier = Modifier.size(22.dp),
              )
            }
          }
        }
      }
    }
  }
}
