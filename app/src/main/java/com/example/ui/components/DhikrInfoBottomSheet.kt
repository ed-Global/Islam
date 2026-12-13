package com.example.ui.components

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.DhikrInfoParser
import com.example.model.AppSettings
import com.example.model.DhikrFontChoice
import com.example.model.DhikrInfo
import com.example.model.DhikrItem
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.CairoFontFamily
import com.example.ui.theme.LocalAzkarColors
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DhikrInfoBottomSheet(
  item: DhikrItem,
  info: DhikrInfo?,
  categoryTitle: String,
  effectiveCount: Int,
  settings: AppSettings,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val context = LocalContext.current
  @Suppress("DEPRECATION")
  val clipboardManager = LocalClipboardManager.current
  var actionStatus by remember(item.id) { mutableStateOf<String?>(null) }

  LaunchedEffect(actionStatus) {
    if (actionStatus != null) {
      delay(2200L)
      actionStatus = null
    }
  }

  val dhikrFontFamily = when (settings.dhikrFontChoice) {
    DhikrFontChoice.AMIRI -> AmiriFontFamily
    DhikrFontChoice.CAIRO -> CairoFontFamily
  }
  val infoBodyFontSp = (settings.dhikrFontSizeSp * 0.62f).coerceIn(14f, 26f)
  val infoLabelFontSp = (settings.dhikrFontSizeSp * 0.52f).coerceIn(12f, 22f)

  val displayFields = remember(item.id, item.note, info) {
    DhikrInfoParser.resolveDisplayFields(item = item, info = info)
  }
  val sectionAndCountText = remember(categoryTitle, effectiveCount) {
    DhikrInfoParser.formatSectionAndCount(categoryTitle, effectiveCount)
  }
  val formattedInfoText = remember(item, categoryTitle, effectiveCount, displayFields) {
    DhikrInfoParser.formatInfoForCopyOrShare(
      item = item,
      categoryTitle = categoryTitle,
      effectiveCount = effectiveCount,
      fields = displayFields,
    )
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surface,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .navigationBarsPadding()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp)
        .padding(bottom = 24.dp)
        .testTag("dhikr_info_bottom_sheet"),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "معلومات الذكر",
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.weight(1f),
        )
        IconButton(
          onClick = onDismiss,
          modifier = Modifier
            .size(48.dp)
            .testTag("dhikr_info_close_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Close,
            contentDescription = "إغلاق معلومات الذكر",
            tint = LocalAzkarColors.current.mutedText,
          )
        }
      }

      Spacer(modifier = Modifier.height(6.dp))

      // Section name and required repeat count
      Surface(
        shape = RoundedCornerShape(10.dp),
        color = LocalAzkarColors.current.softPrimaryContainer,
        modifier = Modifier.testTag("dhikr_info_section_count"),
      ) {
        Text(
          text = sectionAndCountText,
          fontSize = infoLabelFontSp.sp,
          lineHeight = (infoLabelFontSp * 1.45f).sp,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.primary,
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
      }

      Spacer(modifier = Modifier.height(12.dp))

      // Full dhikr text using current dhikr font family and size
      Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, LocalAzkarColors.current.cardBorder),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          text = item.text,
          fontFamily = dhikrFontFamily,
          fontSize = settings.dhikrFontSizeSp.sp,
          lineHeight = (settings.dhikrFontSizeSp * 1.65f).sp,
          color = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag("dhikr_info_full_text"),
        )
      }

      if (displayFields.isNotEmpty()) {
        Spacer(modifier = Modifier.height(14.dp))
        Column(
          modifier = Modifier.fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          displayFields.forEach { field ->
            Surface(
              shape = RoundedCornerShape(14.dp),
              color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
              border = BorderStroke(1.dp, LocalAzkarColors.current.cardBorder.copy(alpha = 0.8f)),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 14.dp, vertical = 12.dp),
              ) {
                Text(
                  text = field.label,
                  fontSize = infoLabelFontSp.sp,
                  lineHeight = (infoLabelFontSp * 1.4f).sp,
                  fontWeight = FontWeight.Bold,
                  color = MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                  text = field.value,
                  fontSize = infoBodyFontSp.sp,
                  lineHeight = (infoBodyFontSp * 1.6f).sp,
                  color = MaterialTheme.colorScheme.onSurface,
                )
              }
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(16.dp))
      HorizontalDivider(color = LocalAzkarColors.current.cardBorder)
      Spacer(modifier = Modifier.height(14.dp))

      FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedButton(
          onClick = {
            try {
              clipboardManager.setText(AnnotatedString(item.text))
              actionStatus = "تم نسخ الذكر"
            } catch (_: Exception) {
              actionStatus = "تعذر النسخ"
            }
          },
          shape = RoundedCornerShape(12.dp),
          contentPadding = PaddingValues(horizontal = 14.dp),
          modifier = Modifier
            .height(48.dp)
            .testTag("dhikr_info_copy_dhikr_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.ContentCopy,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text("نسخ الذكر")
        }

        OutlinedButton(
          onClick = {
            try {
              clipboardManager.setText(AnnotatedString(formattedInfoText))
              actionStatus = "تم نسخ المعلومات"
            } catch (_: Exception) {
              actionStatus = "تعذر النسخ"
            }
          },
          shape = RoundedCornerShape(12.dp),
          contentPadding = PaddingValues(horizontal = 14.dp),
          modifier = Modifier
            .height(48.dp)
            .testTag("dhikr_info_copy_all_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.ContentCopy,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text("نسخ المعلومات")
        }

        FilledTonalButton(
          onClick = {
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
              type = "text/plain"
              putExtra(Intent.EXTRA_TEXT, formattedInfoText)
            }
            try {
              context.startActivity(Intent.createChooser(shareIntent, "مشاركة الذكر ومعلوماته"))
            } catch (_: Exception) {
              actionStatus = "تعذر فتح المشاركة"
            }
          },
          shape = RoundedCornerShape(12.dp),
          contentPadding = PaddingValues(horizontal = 14.dp),
          modifier = Modifier
            .height(48.dp)
            .testTag("dhikr_info_share_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Share,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text("مشاركة")
        }
      }

      actionStatus?.let { message ->
        Spacer(modifier = Modifier.height(10.dp))
        Text(
          text = message,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.primary,
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(LocalAzkarColors.current.softPrimaryContainer)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        )
      }
    }
  }
}
