package com.example.ui.screens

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.MushafBookmark
import com.example.model.MushafReadingPosition
import com.example.model.SurahSummary
import com.example.model.toArabicIndicDigits
import com.example.ui.components.ArabesqueHeaderBackground
import com.example.ui.components.SecurityIntegrityBanner
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.AmiriQuranFontFamily
import com.example.ui.theme.LocalAzkarColors
import com.example.viewmodel.normalizeArabicForSearch
import java.util.Locale

@Composable
fun MushafScreen(
  surahs: List<SurahSummary>,
  readingPosition: MushafReadingPosition?,
  bookmarks: List<MushafBookmark>,
  onOpenSurah: (surahId: Int, initialAyahId: Int?) -> Unit,
  onOpenPage: (Int) -> Unit,
  onRemoveBookmark: (surahId: Int, ayahId: Int) -> Unit,
  integrityWarning: String? = null,
  modifier: Modifier = Modifier,
) {
  val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
  var selectedSubTab by rememberSaveable { mutableIntStateOf(0) } // 0 = Surahs, 1 = Bookmarks
  var searchQuery by rememberSaveable { mutableStateOf("") }
  var showJumpPageDialog by rememberSaveable { mutableStateOf(false) }

  if (showJumpPageDialog) {
    JumpToPageDialog(
      initialPage = null,
      onDismiss = { showJumpPageDialog = false },
      onConfirm = { page ->
        showJumpPageDialog = false
        onOpenPage(page)
      },
    )
  }

  val filteredSurahs = remember(surahs, searchQuery) {
    val q = normalizeArabicForSearch(searchQuery)
    if (q.isEmpty()) {
      surahs
    } else {
      surahs.filter { surah ->
        normalizeArabicForSearch(surah.nameAr).contains(q) ||
          surah.transliteration.lowercase(Locale.ROOT).contains(q) ||
          surah.id.toString() == q ||
          toArabicIndicDigits(surah.id) == q
      }
    }
  }

  BoxWithConstraints(
    modifier = modifier.fillMaxSize(),
    contentAlignment = Alignment.TopCenter,
  ) {
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 760.dp),
      contentPadding = PaddingValues(bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item(key = "mushaf_header") {
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp)),
        ) {
          ArabesqueHeaderBackground(modifier = Modifier.matchParentSize())
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(
                top = statusBarTop + 18.dp,
                bottom = 20.dp,
                start = 20.dp,
                end = 20.dp,
              ),
          ) {
            Text(
              text = "المصحف الشريف",
              style = MaterialTheme.typography.headlineMedium,
              color = Color.White,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text = "قراءة وتفسير بدون إنترنت • اضغط على أي آية لعرض التفسير",
              style = MaterialTheme.typography.bodySmall,
              color = Color.White.copy(alpha = 0.88f),
            )
          }
        }
      }

      if (!integrityWarning.isNullOrBlank()) {
        item(key = "mushaf_integrity_banner") {
          SecurityIntegrityBanner(
            warningMessage = integrityWarning,
            modifier = Modifier.padding(horizontal = 16.dp),
          )
        }
      }

      item(key = "mushaf_sub_tabs") {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          FilterChip(
            selected = selectedSubTab == 0,
            onClick = { selectedSubTab = 0 },
            leadingIcon = {
              Icon(
                imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
            },
            label = {
              Text(
                if (surahs.isNotEmpty()) {
                  "السور (${toArabicIndicDigits(surahs.size)})"
                } else {
                  "السور"
                },
              )
            },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
              selectedLabelColor = MaterialTheme.colorScheme.primary,
            ),
            modifier = Modifier
              .weight(1f)
              .height(48.dp)
              .testTag("mushaf_tab_surahs"),
          )

          FilterChip(
            selected = selectedSubTab == 1,
            onClick = { selectedSubTab = 1 },
            leadingIcon = {
              Icon(
                imageVector = Icons.Rounded.Bookmark,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
            },
            label = {
              Text(
                if (bookmarks.isEmpty()) "العلامات"
                else "العلامات (${toArabicIndicDigits(bookmarks.size)})",
              )
            },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
              selectedLabelColor = MaterialTheme.colorScheme.primary,
            ),
            modifier = Modifier
              .weight(1f)
              .height(48.dp)
              .testTag("mushaf_tab_bookmarks"),
          )
        }
      }

      if (selectedSubTab == 0) {
        if (readingPosition != null) {
          item(key = "mushaf_continue_reading") {
            Card(
              onClick = {
                onOpenSurah(readingPosition.surahId, readingPosition.ayahId)
              },
              shape = MaterialTheme.shapes.large,
              colors = CardDefaults.cardColors(
                containerColor = LocalAzkarColors.current.softPrimaryContainer,
              ),
              border = BorderStroke(
                1.dp,
                MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
              ),
              elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .testTag("mushaf_continue_card"),
            ) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Surface(
                  shape = CircleShape,
                  color = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(42.dp),
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    Icon(
                      imageVector = Icons.Rounded.PlayArrow,
                      contentDescription = null,
                      tint = MaterialTheme.colorScheme.onPrimary,
                    )
                  }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = "متابعة القراءة",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                  )
                  Spacer(modifier = Modifier.height(2.dp))
                  val continuePageSuffix = if (readingPosition.pageNumber > 0) {
                    " • صفحة ${toArabicIndicDigits(readingPosition.pageNumber)}"
                  } else {
                    ""
                  }
                  Text(
                    text = "سورة ${readingPosition.surahNameAr} • الآية ${toArabicIndicDigits(readingPosition.ayahId)}$continuePageSuffix",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                }
                Icon(
                  imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                  contentDescription = "متابعة القراءة",
                  tint = MaterialTheme.colorScheme.primary,
                )
              }
            }
          }
        }

        item(key = "mushaf_search") {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedTextField(
              value = searchQuery,
              onValueChange = { searchQuery = it },
              placeholder = { Text("ابحث عن اسم السورة أو رقمها...") },
              leadingIcon = {
                Icon(Icons.Rounded.Search, contentDescription = null)
              },
              trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                  IconButton(
                    onClick = { searchQuery = "" },
                    modifier = Modifier.size(48.dp),
                  ) {
                    Icon(Icons.Rounded.Close, contentDescription = "مسح البحث")
                  }
                }
              },
              singleLine = true,
              keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
              shape = RoundedCornerShape(16.dp),
              colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = LocalAzkarColors.current.cardBorder,
              ),
              modifier = Modifier
                .fillMaxWidth()
                .testTag("mushaf_search_input"),
            )

            FilledTonalButton(
              onClick = { showJumpPageDialog = true },
              shape = RoundedCornerShape(16.dp),
              contentPadding = PaddingValues(horizontal = 16.dp),
              modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("mushaf_jump_page_button"),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = "اذهب إلى صفحة (١ - ٦٠٤)",
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }

        if (surahs.isEmpty()) {
          item(key = "mushaf_loading") {
            Box(
              modifier = Modifier
                .fillMaxWidth()
                .padding(40.dp),
              contentAlignment = Alignment.Center,
            ) {
              CircularProgressIndicator()
            }
          }
        } else if (filteredSurahs.isEmpty()) {
          item(key = "mushaf_empty_search") {
            Card(
              shape = MaterialTheme.shapes.large,
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
              border = BorderStroke(1.dp, LocalAzkarColors.current.cardBorder),
              elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            ) {
              Column(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
              ) {
                Text(
                  text = "لا توجد سورة مطابقة لبحثك",
                  style = MaterialTheme.typography.titleSmall,
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                  text = "جرّب البحث باسم السورة أو برقمها من ١ إلى ١١٤.",
                  style = MaterialTheme.typography.bodySmall,
                  color = LocalAzkarColors.current.mutedText,
                )
              }
            }
          }
        } else {
          items(
            items = filteredSurahs,
            key = { "surah_${it.id}" },
          ) { surah ->
            SurahRowCard(
              surah = surah,
              onClick = { onOpenSurah(surah.id, null) },
              modifier = Modifier.padding(horizontal = 16.dp),
            )
          }
        }
      } else {
        if (bookmarks.isEmpty()) {
          item(key = "mushaf_no_bookmarks") {
            Card(
              shape = MaterialTheme.shapes.large,
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
              border = BorderStroke(1.dp, LocalAzkarColors.current.cardBorder),
              elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            ) {
              Column(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
              ) {
                Icon(
                  imageVector = Icons.Rounded.Bookmark,
                  contentDescription = null,
                  tint = LocalAzkarColors.current.mutedText,
                  modifier = Modifier.size(36.dp),
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                  text = "لا توجد علامات محفوظة بعد",
                  style = MaterialTheme.typography.titleSmall,
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                  text = "اضغط على أي آية أثناء القراءة ثم اختر «إضافة علامة» لحفظ الموضع هنا.",
                  style = MaterialTheme.typography.bodySmall,
                  color = LocalAzkarColors.current.mutedText,
                )
              }
            }
          }
        } else {
          items(
            items = bookmarks,
            key = { "bookmark_${it.surahId}_${it.ayahId}" },
          ) { bookmark ->
            Card(
              onClick = { onOpenSurah(bookmark.surahId, bookmark.ayahId) },
              shape = MaterialTheme.shapes.large,
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
              border = BorderStroke(1.dp, LocalAzkarColors.current.cardBorder),
              elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .testTag("bookmark_item_${bookmark.surahId}_${bookmark.ayahId}"),
            ) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = "سورة ${bookmark.surahNameAr} • الآية ${toArabicIndicDigits(bookmark.ayahId)}",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                  )
                  Spacer(modifier = Modifier.height(4.dp))
                  Text(
                    text = bookmark.versePreview,
                    fontFamily = AmiriQuranFontFamily,
                    fontSize = 18.sp,
                    lineHeight = 32.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                }
                IconButton(
                  onClick = { onRemoveBookmark(bookmark.surahId, bookmark.ayahId) },
                  modifier = Modifier
                    .size(48.dp)
                    .testTag("delete_bookmark_${bookmark.surahId}_${bookmark.ayahId}"),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "حذف العلامة",
                    tint = MaterialTheme.colorScheme.error,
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

@Composable
private fun SurahRowCard(
  surah: SurahSummary,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Card(
    onClick = onClick,
    shape = MaterialTheme.shapes.large,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, LocalAzkarColors.current.cardBorder),
    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    modifier = modifier
      .fillMaxWidth()
      .testTag("surah_item_${surah.id}"),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 14.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = LocalAzkarColors.current.softPrimaryContainer,
        modifier = Modifier.size(44.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Text(
            text = toArabicIndicDigits(surah.id),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
          )
        }
      }

      Spacer(modifier = Modifier.width(14.dp))

      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = surah.nameAr,
          fontFamily = AmiriFontFamily,
          fontSize = 20.sp,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = "${surah.type.labelAr} • ${toArabicIndicDigits(surah.totalVerses)} آية",
          style = MaterialTheme.typography.bodySmall,
          color = LocalAzkarColors.current.mutedText,
        )
      }

      if (surah.startPage > 0) {
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = LocalAzkarColors.current.softPrimaryContainer,
        ) {
          Text(
            text = "ص ${toArabicIndicDigits(surah.startPage)}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
          )
        }
        Spacer(modifier = Modifier.width(6.dp))
      }

      Icon(
        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
        contentDescription = "فتح سورة ${surah.nameAr}",
        tint = LocalAzkarColors.current.mutedText,
      )
    }
  }
}

internal fun parseMushafPageInput(raw: String): Int? {
  val trimmed = raw.trim()
  if (trimmed.isEmpty()) return null
  val normalized = buildString(trimmed.length) {
    for (ch in trimmed) {
      when (ch) {
        in '0'..'9' -> append(ch)
        in '٠'..'٩' -> append(('0'.code + (ch - '٠')).toChar())
        in '۰'..'۹' -> append(('0'.code + (ch - '۰')).toChar())
        else -> return null
      }
    }
  }
  val page = normalized.toIntOrNull() ?: return null
  return page.takeIf { it in 1..604 }
}

@Composable
internal fun JumpToPageDialog(
  initialPage: Int?,
  onDismiss: () -> Unit,
  onConfirm: (Int) -> Unit,
) {
  var pageInput by rememberSaveable { mutableStateOf(initialPage?.toString() ?: "") }
  var showError by rememberSaveable { mutableStateOf(false) }

  val submit = {
    val parsed = parseMushafPageInput(pageInput)
    if (parsed != null) {
      onConfirm(parsed)
    } else {
      showError = true
    }
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("الانتقال إلى صفحة") },
    text = {
      Column {
        Text(
          text = "أدخل رقم الصفحة في مصحف المدينة (من ١ إلى ٦٠٤)",
          style = MaterialTheme.typography.bodySmall,
          color = LocalAzkarColors.current.mutedText,
        )
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedTextField(
          value = pageInput,
          onValueChange = {
            pageInput = it
            showError = false
          },
          singleLine = true,
          isError = showError,
          placeholder = { Text("مثال: ٢٩٣") },
          supportingText = if (showError) {
            { Text("يرجى إدخال رقم بين ١ و ٦٠٤") }
          } else {
            null
          },
          keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Number,
            imeAction = ImeAction.Go,
          ),
          keyboardActions = KeyboardActions(onGo = { submit() }),
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("jump_page_input"),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = submit,
        modifier = Modifier.testTag("jump_page_confirm_button"),
      ) {
        Text("انتقال")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("إلغاء")
      }
    },
  )
}
