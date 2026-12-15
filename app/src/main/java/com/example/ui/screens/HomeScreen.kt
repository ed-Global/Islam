package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.RadioButtonChecked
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.model.AdhkarCategory
import com.example.model.AfterPrayerCycleProgress
import com.example.model.AppSettings
import com.example.model.DailyAdhkarProgress
import com.example.model.TasbeehState
import com.example.ui.components.ArabesqueHeaderBackground
import com.example.ui.components.SecurityIntegrityBanner
import com.example.ui.components.categoryIcon
import com.example.ui.theme.LocalAzkarColors
import com.example.util.AFTER_PRAYER_CATEGORY_ID
import com.example.util.AfterPrayerCycle
import com.example.util.AfterPrayerCycleHelper
import com.example.util.ArabicDateFormatter
import com.example.viewmodel.SearchableDhikr
import com.example.viewmodel.normalizeArabicForSearch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun HomeScreen(
  categories: List<AdhkarCategory>,
  searchIndex: List<SearchableDhikr>,
  dailyProgress: DailyAdhkarProgress,
  afterPrayerProgress: AfterPrayerCycleProgress,
  afterPrayerCycle: AfterPrayerCycle,
  tasbeehState: TasbeehState,
  settings: AppSettings,
  onOpenCategory: (String) -> Unit,
  onOpenDhikr: (String, Int) -> Unit,
  onOpenTasbeeh: () -> Unit,
  integrityWarning: String? = null,
  modifier: Modifier = Modifier,
) {
  var resumeTick by remember { mutableIntStateOf(0) }
  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
    resumeTick++
  }
  val gregorianDate = remember(dailyProgress.date, resumeTick) { ArabicDateFormatter.formatGregorianArabic() }
  val hijriDate = remember(dailyProgress.date, resumeTick) { ArabicDateFormatter.formatHijriArabic() }
  val recommendedId = remember(dailyProgress.date, resumeTick) { ArabicDateFormatter.smartRecommendedCategoryId() }
  val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

  var searchQuery by rememberSaveable { mutableStateOf("") }

  val totalDailyAdhkar = remember(categories) { categories.sumOf { it.items.size } }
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
    val primaryIds = setOf("morning", "evening", "after_prayer", "sleep", "wake_up", "istighfar")
    categories.partition { it.id in primaryIds }
  }
  val chunkedPrimary = remember(primaryCategories) { primaryCategories.chunked(2) }
  val chunkedExtra = remember(extraCategories) { extraCategories.chunked(2) }
  val chunkedSearch = remember(searchResults) { searchResults.chunked(2) }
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
  val completedDailyAdhkar = remember(completedByCategory) {
    completedByCategory.values.sum()
  }
  val overallDailyProgress by animateFloatAsState(
    targetValue = if (totalDailyAdhkar > 0) completedDailyAdhkar.toFloat() / totalDailyAdhkar.toFloat() else 0f,
    animationSpec = spring(),
    label = "home_daily_progress",
  )

  val listState = rememberLazyListState()

  BoxWithConstraints(
    modifier = modifier.fillMaxSize(),
    contentAlignment = Alignment.TopCenter,
  ) {
    val isTabletGrid = maxWidth >= 680.dp
    val contentMaxWidth = if (maxWidth >= 900.dp) 1040.dp else 720.dp

    LazyColumn(
      state = listState,
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = contentMaxWidth),
      contentPadding = PaddingValues(bottom = 24.dp),
    ) {
      item(key = "home_header", contentType = "header") {
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp)),
        ) {
          ArabesqueHeaderBackground(
            modifier = Modifier.matchParentSize(),
          )
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(
                top = statusBarTop + 20.dp,
                bottom = 22.dp,
                start = 20.dp,
                end = 20.dp,
              ),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "أذكاري",
                  style = MaterialTheme.typography.headlineLarge,
                  color = Color.White,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                  text = gregorianDate,
                  style = MaterialTheme.typography.bodyMedium,
                  color = Color.White.copy(alpha = 0.9f),
                )
                if (settings.showHijriDate && hijriDate.isNotBlank()) {
                  Spacer(modifier = Modifier.height(2.dp))
                  Text(
                    text = hijriDate,
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalAzkarColors.current.accent.copy(alpha = 0.95f),
                    fontWeight = FontWeight.SemiBold,
                  )
                }
              }

              Surface(
                shape = CircleShape,
                color = Color.White.copy(alpha = 0.16f),
                modifier = Modifier.size(52.dp),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = LocalAzkarColors.current.accent,
                    modifier = Modifier.size(28.dp),
                  )
                }
              }
            }

            if (totalDailyAdhkar > 0) {
              Spacer(modifier = Modifier.height(16.dp))
              Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color.White.copy(alpha = 0.14f),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Text(
                      text = "إنجاز اليوم",
                      style = MaterialTheme.typography.labelLarge,
                      color = Color.White,
                    )
                    Text(
                      text = "$completedDailyAdhkar / $totalDailyAdhkar ذكر",
                      style = MaterialTheme.typography.labelMedium,
                      color = LocalAzkarColors.current.accent,
                      fontWeight = FontWeight.Bold,
                    )
                  }
                  Spacer(modifier = Modifier.height(6.dp))
                  LinearProgressIndicator(
                    progress = { overallDailyProgress },
                    modifier = Modifier
                      .fillMaxWidth()
                      .height(6.dp)
                      .clip(RoundedCornerShape(4.dp)),
                    color = LocalAzkarColors.current.accent,
                    trackColor = Color.White.copy(alpha = 0.22f),
                    strokeCap = StrokeCap.Round,
                  )
                }
              }
            }
          }
        }
      }

      if (!integrityWarning.isNullOrBlank()) {
        item(key = "home_integrity_banner", contentType = "integrity_banner") {
          Spacer(modifier = Modifier.height(12.dp))
          SecurityIntegrityBanner(
            warningMessage = integrityWarning,
            modifier = Modifier.padding(horizontal = 16.dp),
          )
        }
      }

      item(key = "home_search_bar", contentType = "search_bar") {
        Spacer(modifier = Modifier.height(14.dp))
        OutlinedTextField(
          value = searchQuery,
          onValueChange = { searchQuery = it },
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .testTag("home_search_input"),
          singleLine = true,
          keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
          shape = RoundedCornerShape(16.dp),
          placeholder = {
            Text(
              text = "ابحث في $totalDailyAdhkar ذكر ودعاء وحديث...",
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
                onClick = { searchQuery = "" },
                modifier = Modifier.testTag("home_search_clear"),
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
        item(key = "home_search_header", contentType = "section_title") {
          Spacer(modifier = Modifier.height(14.dp))
          Text(
            text = "نتائج البحث (${searchResults.size})",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
          )
        }

        if (searchResults.isEmpty()) {
          item(key = "home_empty_search", contentType = "empty_search") {
            Card(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
              shape = MaterialTheme.shapes.medium,
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
              border = BorderStroke(1.dp, LocalAzkarColors.current.cardBorder),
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
        } else if (isTabletGrid) {
          items(
            items = chunkedSearch,
            key = { pair -> "search_row_${pair.first().item.id}" },
            contentType = { "search_row" },
          ) { pair ->
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 5.dp),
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
            val isDone = remaining <= 0
            SearchResultCard(
              result = result,
              effectiveCount = effCount,
              isDone = isDone,
              onClick = { onOpenDhikr(result.categoryId, result.itemIndex) },
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 5.dp),
            )
          }
        }
      } else {
        item(key = "home_tasbeeh_banner", contentType = "tasbeeh_banner") {
          Spacer(modifier = Modifier.height(14.dp))
          TasbeehBannerCard(
            todayTotal = tasbeehState.todayTotal,
            lifetimeTotal = tasbeehState.lifetimeTotal,
            onClick = onOpenTasbeeh,
            modifier = Modifier.padding(horizontal = 16.dp),
          )
          Spacer(modifier = Modifier.height(20.dp))
          if (primaryCategories.isNotEmpty()) {
            Text(
              text = "الأذكار اليومية الأساسية",
              style = MaterialTheme.typography.titleLarge,
              color = MaterialTheme.colorScheme.onBackground,
              modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )
            Spacer(modifier = Modifier.height(6.dp))
          }
        }

        if (isTabletGrid) {
          items(
            items = chunkedPrimary,
            key = { pair -> "row_${pair.first().id}" },
            contentType = { "category_row" },
          ) { pair ->
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              pair.forEach { category ->
                val displaySubtitle = if (category.id == AFTER_PRAYER_CATEGORY_ID) {
                  "دورة صلاة ${afterPrayerCycle.displayPrayerNameAr}"
                } else {
                  category.subtitle
                }
                CategoryCard(
                  category = category,
                  subtitleOverride = displaySubtitle,
                  completedCount = completedByCategory[category.id] ?: 0,
                  totalCount = category.items.size,
                  isRecommended = category.id == recommendedId,
                  onClick = { onOpenCategory(category.id) },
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
            items = primaryCategories,
            key = { it.id },
            contentType = { "category_item" },
          ) { category ->
            val completedCount = completedByCategory[category.id] ?: 0
            val totalCount = category.items.size
            val isRecommended = category.id == recommendedId
            val displaySubtitle = if (category.id == AFTER_PRAYER_CATEGORY_ID) {
              "دورة صلاة ${afterPrayerCycle.displayPrayerNameAr}"
            } else {
              category.subtitle
            }

            CategoryCard(
              category = category,
              subtitleOverride = displaySubtitle,
              completedCount = completedCount,
              totalCount = totalCount,
              isRecommended = isRecommended,
              onClick = { onOpenCategory(category.id) },
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            )
          }
        }

        if (extraCategories.isNotEmpty()) {
          item(key = "home_extra_title", contentType = "section_title") {
            Spacer(modifier = Modifier.height(18.dp))
            Text(
              text = "أذكار وأحاديث وأدعية متنوعة",
              style = MaterialTheme.typography.titleLarge,
              color = MaterialTheme.colorScheme.onBackground,
              modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )
            Spacer(modifier = Modifier.height(6.dp))
          }

          if (isTabletGrid) {
            items(
              items = chunkedExtra,
              key = { pair -> "row_${pair.first().id}" },
              contentType = { "category_row" },
            ) { pair ->
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                pair.forEach { category ->
                  CategoryCard(
                    category = category,
                    completedCount = completedByCategory[category.id] ?: 0,
                    totalCount = category.items.size,
                    isRecommended = false,
                    onClick = { onOpenCategory(category.id) },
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
              items = extraCategories,
              key = { it.id },
              contentType = { "category_item" },
            ) { category ->
              val completedCount = completedByCategory[category.id] ?: 0
              val totalCount = category.items.size

              CategoryCard(
                category = category,
                completedCount = completedCount,
                totalCount = totalCount,
                isRecommended = false,
                onClick = { onOpenCategory(category.id) },
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 16.dp, vertical = 6.dp),
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun SearchResultCard(
  result: SearchableDhikr,
  effectiveCount: Int,
  isDone: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val primary = MaterialTheme.colorScheme.primary
  val accent = LocalAzkarColors.current.accent

  Card(
    onClick = onClick,
    modifier = modifier.testTag("search_result_${result.item.id}"),
    shape = MaterialTheme.shapes.medium,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, LocalAzkarColors.current.cardBorder),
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
          shape = RoundedCornerShape(8.dp),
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
          shape = RoundedCornerShape(8.dp),
          color = if (isDone) accent.copy(alpha = 0.18f) else primary.copy(alpha = 0.1f),
        ) {
          Text(
            text = if (isDone) "تمت القراءة" else "${effectiveCount}×",
            style = MaterialTheme.typography.labelSmall,
            color = if (isDone) accent else primary,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
          )
        }
      }

      Spacer(modifier = Modifier.height(8.dp))

      Text(
        text = result.item.text,
        style = MaterialTheme.typography.bodyLarge,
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

@Composable
private fun TasbeehBannerCard(
  todayTotal: Int,
  lifetimeTotal: Long,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val primary = MaterialTheme.colorScheme.primary
  val accent = LocalAzkarColors.current.accent

  Card(
    onClick = onClick,
    modifier = modifier
      .fillMaxWidth()
      .testTag("home_tasbeeh_card"),
    shape = MaterialTheme.shapes.large,
    colors = CardDefaults.cardColors(
      containerColor = MaterialTheme.colorScheme.surface,
    ),
    border = BorderStroke(1.dp, primary.copy(alpha = 0.28f)),
    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(18.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Surface(
        shape = RoundedCornerShape(16.dp),
        color = primary.copy(alpha = 0.12f),
        modifier = Modifier.size(54.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = Icons.Rounded.RadioButtonChecked,
            contentDescription = "السبحة الإلكترونية",
            tint = primary,
            modifier = Modifier.size(28.dp),
          )
        }
      }

      Spacer(modifier = Modifier.width(14.dp))

      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "السبحة الإلكترونية",
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
          text = "اليوم: $todayTotal  •  الإجمالي: $lifetimeTotal",
          style = MaterialTheme.typography.bodySmall,
          color = LocalAzkarColors.current.mutedText,
        )
      }

      Surface(
        shape = RoundedCornerShape(12.dp),
        color = accent.copy(alpha = 0.18f),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "سبّح",
            style = MaterialTheme.typography.labelLarge,
            color = primary,
          )
          Spacer(modifier = Modifier.width(2.dp))
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = primary,
            modifier = Modifier.size(18.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun CategoryCard(
  category: AdhkarCategory,
  completedCount: Int,
  totalCount: Int,
  isRecommended: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  subtitleOverride: String = category.subtitle,
) {
  val primary = MaterialTheme.colorScheme.primary
  val accent = LocalAzkarColors.current.accent
  val progressFraction = if (totalCount > 0) completedCount.toFloat() / totalCount.toFloat() else 0f
  val isDone = totalCount > 0 && completedCount == totalCount

  Card(
    onClick = onClick,
    modifier = modifier.testTag("category_card_${category.id}"),
    shape = MaterialTheme.shapes.medium,
    colors = CardDefaults.cardColors(
      containerColor = MaterialTheme.colorScheme.surface,
    ),
    border = BorderStroke(
      width = if (isRecommended) 1.6.dp else 1.dp,
      color = if (isRecommended) primary.copy(alpha = 0.55f) else LocalAzkarColors.current.cardBorder,
    ),
    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(16.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = if (isDone) {
            accent.copy(alpha = 0.18f)
          } else {
            LocalAzkarColors.current.softPrimaryContainer
          },
          modifier = Modifier.size(48.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = if (isDone) Icons.Rounded.CheckCircle else categoryIcon(category.id),
              contentDescription = category.title,
              tint = if (isDone) accent else primary,
              modifier = Modifier.size(26.dp),
            )
          }
        }

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              text = category.title,
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f, fill = false),
            )
            if (isRecommended && !isDone) {
              Surface(
                shape = RoundedCornerShape(8.dp),
                color = primary.copy(alpha = 0.14f),
              ) {
                Text(
                  text = "وقتها الآن",
                  style = MaterialTheme.typography.labelMedium,
                  color = primary,
                  maxLines = 1,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
              }
            }
          }
          if (subtitleOverride.isNotBlank()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
              text = subtitleOverride,
              style = MaterialTheme.typography.bodySmall,
              color = LocalAzkarColors.current.mutedText,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        Spacer(modifier = Modifier.width(8.dp))

        Text(
          text = "$completedCount / $totalCount",
          style = MaterialTheme.typography.labelLarge,
          color = if (isDone) primary else LocalAzkarColors.current.mutedText,
        )
      }

      Spacer(modifier = Modifier.height(12.dp))

      LinearProgressIndicator(
        progress = { progressFraction },
        modifier = Modifier
          .fillMaxWidth()
          .height(6.dp)
          .clip(RoundedCornerShape(4.dp)),
        color = if (isDone) accent else primary,
        trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
        strokeCap = StrokeCap.Round,
      )
    }
  }
}
