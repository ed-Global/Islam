package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.model.AdhkarCategory
import com.example.model.AfterPrayerCycleProgress
import com.example.model.DailyAdhkarProgress
import com.example.model.DhikrFontChoice
import com.example.ui.components.ArabesqueHeaderBackground
import com.example.ui.components.SecurityIntegrityBanner
import com.example.ui.components.categoryIcon
import com.example.ui.theme.AdhkarTilePalettes
import com.example.ui.theme.AzkarDimens
import com.example.ui.theme.LocalAzkarColors
import com.example.ui.theme.fontFamilyForDhikrChoice
import com.example.ui.theme.fontFamilyForQuranChoice
import com.example.util.QuranDisplayTextFormatter
import com.example.util.AFTER_PRAYER_CATEGORY_ID
import com.example.util.AfterPrayerCycle
import com.example.util.AfterPrayerCycleHelper
import com.example.util.ArabicDateFormatter
import com.example.viewmodel.ListScrollPosition
import com.example.viewmodel.SearchableDhikr
import com.example.viewmodel.normalizeArabicForSearch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext

@Composable
fun AdhkarScreen(
  categories: List<AdhkarCategory>,
  searchIndex: List<SearchableDhikr>,
  dailyProgress: DailyAdhkarProgress,
  afterPrayerProgress: AfterPrayerCycleProgress,
  afterPrayerCycle: AfterPrayerCycle,
  headerAyahText: String,
  onOpenCategory: (String) -> Unit,
  onOpenDhikr: (String, Int) -> Unit,
  integrityWarning: String? = null,
  initialScroll: ListScrollPosition = ListScrollPosition(),
  initialSearchQuery: String = "",
  onSaveScroll: (Int, Int) -> Unit = { _, _ -> },
  onSaveSearchQuery: (String) -> Unit = {},
  dhikrFontChoice: DhikrFontChoice = DhikrFontChoice.AMIRI,
  modifier: Modifier = Modifier,
) {
  var resumeTick by remember { mutableIntStateOf(0) }
  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
    resumeTick++
  }

  val recommendedId = remember(dailyProgress.date, resumeTick) {
    ArabicDateFormatter.smartRecommendedCategoryId()
  }
  val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

  val listState = rememberLazyListState(
    initialFirstVisibleItemIndex = initialScroll.firstVisibleItemIndex,
    initialFirstVisibleItemScrollOffset = initialScroll.firstVisibleItemScrollOffset,
  )

  var searchQuery by rememberSaveable { mutableStateOf(initialSearchQuery) }
  val normalizedQuery = remember(searchQuery) { normalizeArabicForSearch(searchQuery) }
  val searchResults by produceState(
    initialValue = emptyList<SearchableDhikr>(),
    key1 = normalizedQuery,
    key2 = searchIndex,
  ) {
    value = if (normalizedQuery.isEmpty()) {
      emptyList()
    } else {
      withContext(Dispatchers.Default) {
        searchIndex.filter { it.normalizedText.contains(normalizedQuery) }
      }
    }
  }

  val (primaryCategories, extraCategories) = remember(categories) {
    val primaryIds = listOf("morning", "evening", "after_prayer", "sleep", "wake_up", "istighfar")
    val primarySet = primaryIds.toSet()
    val byId = categories.associateBy { it.id }
    val orderedPrimary = primaryIds.mapNotNull { byId[it] }
    val remaining = categories.filterNot { it.id in primarySet }
    orderedPrimary to remaining
  }

  val completedByCategory = remember(categories, dailyProgress, afterPrayerProgress, afterPrayerCycle) {
    categories.associate { cat ->
      cat.id to AfterPrayerCycleHelper.completedCountForCategory(
        categoryId = cat.id,
        items = cat.items,
        dailyProgress = dailyProgress,
        afterPrayerProgress = afterPrayerProgress,
        afterPrayerCycle = afterPrayerCycle,
      )
    }
  }

  val totalDailyAdhkar = remember(categories) { categories.sumOf { it.items.size } }

  BoxWithConstraints(
    modifier = modifier.fillMaxSize(),
    contentAlignment = Alignment.TopCenter,
  ) {
    val columnCount = if (maxWidth >= 700.dp) 3 else 2
    val contentMaxWidth = if (maxWidth >= 900.dp) 1040.dp else 720.dp
    val chunkedPrimary = remember(primaryCategories, columnCount) { primaryCategories.chunked(columnCount) }
    val chunkedExtra = remember(extraCategories, columnCount) { extraCategories.chunked(columnCount) }
    val chunkedSearch = remember(searchResults, maxWidth) {
      if (maxWidth >= 680.dp) searchResults.chunked(2) else emptyList()
    }

    val canSaveScroll = categories.isNotEmpty() && (normalizedQuery.isEmpty() || searchResults.isNotEmpty())
    LaunchedEffect(listState, canSaveScroll) {
      if (!canSaveScroll) return@LaunchedEffect
      snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
        .distinctUntilChanged()
        .collect { (index, offset) -> onSaveScroll(index, offset) }
    }

    LazyColumn(
      state = listState,
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = contentMaxWidth),
      contentPadding = PaddingValues(bottom = 28.dp),
    ) {
      item(key = "adhkar_header", contentType = "header") {
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .clip(
              RoundedCornerShape(
                bottomStart = AzkarDimens.HeaderBottomCorner,
                bottomEnd = AzkarDimens.HeaderBottomCorner,
              ),
            ),
        ) {
          ArabesqueHeaderBackground(modifier = Modifier.matchParentSize())
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(
                top = statusBarTop + 20.dp,
                bottom = 22.dp,
                start = 20.dp,
                end = 20.dp,
              ),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Text(
              text = "الأذكار",
              style = MaterialTheme.typography.headlineLarge,
              color = Color.White,
            )
            if (headerAyahText.isNotBlank()) {
              Spacer(modifier = Modifier.height(6.dp))
              Text(
                text = QuranDisplayTextFormatter.formatForQuranDisplay(headerAyahText, dhikrFontChoice),
                fontFamily = fontFamilyForQuranChoice(dhikrFontChoice),
                fontSize = 19.sp,
                lineHeight = 32.sp,
                color = LocalAzkarColors.current.gold,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("adhkar_header_ayah"),
              )
            }
          }
        }
      }

      if (!integrityWarning.isNullOrBlank()) {
        item(key = "adhkar_integrity_banner", contentType = "integrity_banner") {
          Spacer(modifier = Modifier.height(12.dp))
          SecurityIntegrityBanner(
            warningMessage = integrityWarning,
            modifier = Modifier.padding(horizontal = AzkarDimens.ScreenHorizontal),
          )
        }
      }

      item(key = "adhkar_search_bar", contentType = "search_bar") {
        Spacer(modifier = Modifier.height(16.dp))
        OutlinedTextField(
          value = searchQuery,
          onValueChange = {
            searchQuery = it
            onSaveSearchQuery(it)
          },
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AzkarDimens.ScreenHorizontal)
            .testTag("adhkar_search_input"),
          singleLine = true,
          keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
          shape = RoundedCornerShape(AzkarDimens.ControlCorner),
          placeholder = {
            Text(
              text = "ابحث في $totalDailyAdhkar ذكر ودعاء...",
              style = MaterialTheme.typography.bodyMedium,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          },
          leadingIcon = {
            Icon(
              imageVector = Icons.Rounded.Search,
              contentDescription = "بحث",
              tint = MaterialTheme.colorScheme.primary,
            )
          },
          trailingIcon = {
            if (searchQuery.isNotEmpty()) {
              IconButton(
                onClick = {
                  searchQuery = ""
                  onSaveSearchQuery("")
                },
                modifier = Modifier.testTag("adhkar_search_clear"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Close,
                  contentDescription = "مسح البحث",
                )
              }
            }
          },
          colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surface,
            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = LocalAzkarColors.current.cardBorder,
          ),
        )
      }

      if (normalizedQuery.isNotEmpty()) {
        item(key = "adhkar_search_header", contentType = "section_title") {
          Spacer(modifier = Modifier.height(14.dp))
          Text(
            text = "نتائج البحث (${searchResults.size})",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
          )
        }

        if (searchResults.isEmpty()) {
          item(key = "adhkar_empty_search", contentType = "empty_search") {
            Card(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AzkarDimens.ScreenHorizontal, vertical = 12.dp),
              shape = MaterialTheme.shapes.large,
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
              border = BorderStroke(AzkarDimens.BorderWidth, LocalAzkarColors.current.cardBorder),
            ) {
              Column(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
              ) {
                Text(
                  text = "لا توجد نتائج مطابقة لبحثك",
                  style = MaterialTheme.typography.titleMedium,
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                  text = "جرّب كلمات أخرى مثل: استغفار، الكرسي، الصباح، الرزق",
                  style = MaterialTheme.typography.bodySmall,
                  color = LocalAzkarColors.current.mutedText,
                )
              }
            }
          }
        } else if (chunkedSearch.isNotEmpty()) {
          items(
            items = chunkedSearch,
            key = { pair -> "adhkar_search_row_${pair.first().item.id}" },
            contentType = { "search_row" },
          ) { pair ->
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AzkarDimens.ScreenHorizontal, vertical = 5.dp),
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              pair.forEach { result ->
                val effCount = AfterPrayerCycleHelper.effectiveItemCount(
                  categoryId = result.categoryId,
                  item = result.item,
                  prayerId = afterPrayerCycle.prayerId,
                )
                val remaining = AfterPrayerCycleHelper.remainingForItem(
                  categoryId = result.categoryId,
                  item = result.item,
                  dailyProgress = dailyProgress,
                  afterPrayerProgress = afterPrayerProgress,
                  afterPrayerCycle = afterPrayerCycle,
                )
                SearchResultCard(
                  result = result,
                  effectiveCount = effCount,
                  isDone = remaining <= 0,
                  dhikrFontChoice = dhikrFontChoice,
                  onClick = { onOpenDhikr(result.categoryId, result.itemIndex) },
                  modifier = Modifier.weight(1f),
                )
              }
              if (pair.size == 1) {
                Spacer(modifier = Modifier.weight(1f))
              }
            }
          }
        } else {
          items(
            items = searchResults,
            key = { it.item.id },
            contentType = { "search_item" },
          ) { result ->
            val effCount = AfterPrayerCycleHelper.effectiveItemCount(
              categoryId = result.categoryId,
              item = result.item,
              prayerId = afterPrayerCycle.prayerId,
            )
            val remaining = AfterPrayerCycleHelper.remainingForItem(
              categoryId = result.categoryId,
              item = result.item,
              dailyProgress = dailyProgress,
              afterPrayerProgress = afterPrayerProgress,
              afterPrayerCycle = afterPrayerCycle,
            )
            SearchResultCard(
              result = result,
              effectiveCount = effCount,
              isDone = remaining <= 0,
              dhikrFontChoice = dhikrFontChoice,
              onClick = { onOpenDhikr(result.categoryId, result.itemIndex) },
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AzkarDimens.ScreenHorizontal, vertical = 5.dp),
            )
          }
        }
      } else {
        item(key = "adhkar_primary_title", contentType = "section_title") {
          Spacer(modifier = Modifier.height(16.dp))
        }

        items(
          items = chunkedPrimary,
          key = { row -> "primary_grid_${row.first().id}" },
          contentType = { "category_grid_row" },
        ) { row ->
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = AzkarDimens.ScreenHorizontal, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            row.forEachIndexed { colIndex, category ->
              val flatIndex = chunkedPrimary.indexOf(row) * columnCount + colIndex
              val subtitleOverride = if (category.id == AFTER_PRAYER_CATEGORY_ID) {
                "دورة ${afterPrayerCycle.displayPrayerNameAr}"
              } else {
                category.subtitle
              }
              AdhkarGridCategoryCard(
                category = category,
                paletteIndex = flatIndex,
                subtitleOverride = subtitleOverride,
                completedCount = completedByCategory[category.id] ?: 0,
                totalCount = category.items.size,
                isRecommended = category.id == recommendedId,
                onClick = { onOpenCategory(category.id) },
                modifier = Modifier.weight(1f),
              )
            }
            repeat(columnCount - row.size) {
              Spacer(modifier = Modifier.weight(1f))
            }
          }
        }

        if (extraCategories.isNotEmpty()) {
          item(key = "adhkar_extra_title", contentType = "section_title") {
            Spacer(modifier = Modifier.height(18.dp))
            Text(
              text = "أذكار ومناسبات متنوعة",
              style = MaterialTheme.typography.titleLarge,
              color = MaterialTheme.colorScheme.onBackground,
              modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )
            Spacer(modifier = Modifier.height(6.dp))
          }

          items(
            items = chunkedExtra,
            key = { row -> "extra_grid_${row.first().id}" },
            contentType = { "category_grid_row" },
          ) { row ->
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AzkarDimens.ScreenHorizontal, vertical = 6.dp),
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              row.forEachIndexed { colIndex, category ->
                val flatIndex = primaryCategories.size + chunkedExtra.indexOf(row) * columnCount + colIndex
                AdhkarGridCategoryCard(
                  category = category,
                  paletteIndex = flatIndex,
                  subtitleOverride = category.subtitle,
                  completedCount = completedByCategory[category.id] ?: 0,
                  totalCount = category.items.size,
                  isRecommended = false,
                  onClick = { onOpenCategory(category.id) },
                  modifier = Modifier.weight(1f),
                )
              }
              repeat(columnCount - row.size) {
                Spacer(modifier = Modifier.weight(1f))
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun AdhkarGridCategoryCard(
  category: AdhkarCategory,
  paletteIndex: Int,
  completedCount: Int,
  totalCount: Int,
  isRecommended: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  subtitleOverride: String = category.subtitle,
) {
  val extended = LocalAzkarColors.current
  val palette = AdhkarTilePalettes[paletteIndex % AdhkarTilePalettes.size]
  val containerColor = if (extended.isDark) palette.containerDark else palette.containerLight
  val accentColor = if (extended.isDark) palette.contentAccentDark else palette.contentAccentLight
  val progressFraction = if (totalCount > 0) completedCount.toFloat() / totalCount.toFloat() else 0f
  val isDone = totalCount > 0 && completedCount == totalCount

  Card(
    onClick = onClick,
    modifier = modifier
      .heightIn(min = 136.dp)
      .testTag("category_card_${category.id}"),
    shape = RoundedCornerShape(AzkarDimens.TileCorner),
    colors = CardDefaults.cardColors(containerColor = containerColor),
    border = BorderStroke(
      width = if (isRecommended) 1.5.dp else AzkarDimens.BorderWidth,
      color = if (isRecommended) accentColor.copy(alpha = 0.75f) else accentColor.copy(alpha = 0.28f),
    ),
    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(14.dp),
      verticalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Surface(
          shape = CircleShape,
          color = accentColor.copy(alpha = 0.18f),
          modifier = Modifier.size(40.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = if (isDone) Icons.Rounded.CheckCircle else categoryIcon(category.id),
              contentDescription = category.title,
              tint = accentColor,
              modifier = Modifier.size(22.dp),
            )
          }
        }

        Surface(
          shape = RoundedCornerShape(10.dp),
          color = accentColor.copy(alpha = 0.18f),
        ) {
          Text(
            text = if (isDone) "تم ✓" else "$totalCount",
            style = MaterialTheme.typography.labelMedium,
            color = accentColor,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
          )
        }
      }

      Spacer(modifier = Modifier.height(14.dp))

      Column {
        Text(
          text = category.title,
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )

        val helperLine = when {
          isRecommended && !isDone -> "وقتها الآن"
          category.id == AFTER_PRAYER_CATEGORY_ID -> subtitleOverride
          else -> ""
        }
        if (helperLine.isNotBlank()) {
          Spacer(modifier = Modifier.height(2.dp))
          Text(
            text = helperLine,
            style = MaterialTheme.typography.labelSmall,
            color = accentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        Spacer(modifier = Modifier.height(10.dp))

        LinearProgressIndicator(
          progress = { progressFraction },
          modifier = Modifier
            .fillMaxWidth()
            .height(5.dp)
            .clip(RoundedCornerShape(4.dp)),
          color = accentColor,
          trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
          strokeCap = StrokeCap.Round,
        )
      }
    }
  }
}

@Composable
internal fun SearchResultCard(
  result: SearchableDhikr,
  effectiveCount: Int,
  isDone: Boolean,
  onClick: () -> Unit,
  dhikrFontChoice: DhikrFontChoice = DhikrFontChoice.AMIRI,
  modifier: Modifier = Modifier,
) {
  val primary = MaterialTheme.colorScheme.primary
  val gold = LocalAzkarColors.current.gold

  Card(
    onClick = onClick,
    modifier = modifier.testTag("search_result_${result.item.id}"),
    shape = MaterialTheme.shapes.large,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(AzkarDimens.BorderWidth, LocalAzkarColors.current.cardBorder),
    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(14.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = LocalAzkarColors.current.softPrimaryContainer,
        ) {
          Text(
            text = result.categoryTitle,
            style = MaterialTheme.typography.labelMedium,
            color = primary,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
          )
        }
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = if (isDone) gold.copy(alpha = 0.18f) else primary.copy(alpha = 0.12f),
        ) {
          Text(
            text = if (isDone) "تمت القراءة" else "${effectiveCount}×",
            style = MaterialTheme.typography.labelSmall,
            color = if (isDone) gold else primary,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
          )
        }
      }

      Spacer(modifier = Modifier.height(8.dp))

      Text(
        text = result.item.text,
        style = MaterialTheme.typography.bodyLarge,
        fontFamily = fontFamilyForDhikrChoice(dhikrFontChoice),
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 3,
        overflow = TextOverflow.Ellipsis,
      )

      val itemNote = result.item.note
      if (!itemNote.isNullOrBlank()) {
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = itemNote,
          style = MaterialTheme.typography.bodySmall,
          color = LocalAzkarColors.current.mutedText,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}
