package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.AdhkarCategory
import com.example.model.AppSettings
import com.example.model.DailyAdhkarProgress
import com.example.model.TasbeehState
import com.example.ui.components.ArabesqueHeaderBackground
import com.example.ui.components.categoryIcon
import com.example.ui.theme.LocalAzkarColors
import com.example.util.ArabicDateFormatter

@Composable
fun HomeScreen(
  categories: List<AdhkarCategory>,
  dailyProgress: DailyAdhkarProgress,
  tasbeehState: TasbeehState,
  settings: AppSettings,
  onOpenCategory: (String) -> Unit,
  onOpenTasbeeh: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val gregorianDate = remember(dailyProgress.date) { ArabicDateFormatter.formatGregorianArabic() }
  val hijriDate = remember(dailyProgress.date) { ArabicDateFormatter.formatHijriArabic() }
  val recommendedId = remember(dailyProgress.date) { ArabicDateFormatter.smartRecommendedCategoryId() }
  val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

  val totalDailyAdhkar = remember(categories) { categories.sumOf { it.items.size } }
  val completedDailyAdhkar = categories.sumOf { cat ->
    cat.items.count { item -> (dailyProgress.remainingByItem[item.id] ?: item.count) <= 0 }
  }
  val overallDailyProgress by animateFloatAsState(
    targetValue = if (totalDailyAdhkar > 0) completedDailyAdhkar.toFloat() / totalDailyAdhkar.toFloat() else 0f,
    animationSpec = spring(),
    label = "home_daily_progress",
  )

  Box(
    modifier = modifier.fillMaxSize(),
    contentAlignment = Alignment.TopCenter,
  ) {
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 640.dp),
      contentPadding = PaddingValues(bottom = 24.dp),
    ) {
      item {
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

      item {
        Spacer(modifier = Modifier.height(16.dp))
        TasbeehBannerCard(
          todayTotal = tasbeehState.todayTotal,
          lifetimeTotal = tasbeehState.lifetimeTotal,
          onClick = onOpenTasbeeh,
          modifier = Modifier.padding(horizontal = 16.dp),
        )
        Spacer(modifier = Modifier.height(20.dp))
        Text(
          text = "الأذكار اليومية",
          style = MaterialTheme.typography.titleLarge,
          color = MaterialTheme.colorScheme.onBackground,
          modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
        )
        Spacer(modifier = Modifier.height(6.dp))
      }

      items(categories, key = { it.id }) { category ->
        val completedCount = category.items.count { item ->
          (dailyProgress.remainingByItem[item.id] ?: item.count) <= 0
        }
        val totalCount = category.items.size
        val isRecommended = category.id == recommendedId

        CategoryCard(
          category = category,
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
    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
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
) {
  val primary = MaterialTheme.colorScheme.primary
  val accent = LocalAzkarColors.current.accent
  val progressFraction = if (totalCount > 0) completedCount.toFloat() / totalCount.toFloat() else 0f
  val animatedProgress by animateFloatAsState(
    targetValue = progressFraction,
    animationSpec = spring(),
    label = "cat_progress",
  )
  val isDone = totalCount > 0 && completedCount == totalCount

  Card(
    onClick = onClick,
    modifier = modifier.testTag("category_card_${category.id}"),
    shape = MaterialTheme.shapes.medium,
    colors = CardDefaults.cardColors(
      containerColor = if (isRecommended) {
        MaterialTheme.colorScheme.surface
      } else {
        MaterialTheme.colorScheme.surface
      },
    ),
    border = BorderStroke(
      width = if (isRecommended) 1.6.dp else 1.dp,
      color = if (isRecommended) primary.copy(alpha = 0.55f) else LocalAzkarColors.current.cardBorder,
    ),
    elevation = CardDefaults.cardElevation(defaultElevation = if (isRecommended) 3.dp else 1.dp),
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
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
              }
            }
          }
          if (category.subtitle.isNotBlank()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
              text = category.subtitle,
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
        progress = { animatedProgress },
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
