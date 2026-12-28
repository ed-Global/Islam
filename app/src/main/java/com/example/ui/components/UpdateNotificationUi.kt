package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalAzkarColors
import com.example.update.ReleaseInfo

@Composable
fun UpdateAvailableBanner(
  release: ReleaseInfo,
  onOpenDetails: () -> Unit,
  onDismissLater: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val extended = LocalAzkarColors.current
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = extended.softPrimaryContainer,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
    modifier = modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(14.dp))
      .clickable(onClick = onOpenDetails)
      .testTag("home_update_banner"),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(min = 48.dp)
        .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        imageVector = Icons.Rounded.SystemUpdate,
        contentDescription = "تحديث متاح",
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(20.dp),
      )
      Spacer(modifier = Modifier.width(10.dp))
      Text(
        text = "تحديث جديد ${release.versionName} متاح",
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
      )
      IconButton(
        onClick = onDismissLater,
        modifier = Modifier
          .size(48.dp)
          .testTag("home_update_banner_dismiss"),
      ) {
        Icon(
          imageVector = Icons.Rounded.Close,
          contentDescription = "إخفاء إشعار التحديث لاحقًا",
          tint = extended.mutedText,
          modifier = Modifier.size(18.dp),
        )
      }
    }
  }
}

@Composable
fun UpdateDetailsDialog(
  release: ReleaseInfo,
  currentVersion: String,
  onDownload: () -> Unit,
  onLater: () -> Unit,
  onSkipVersion: () -> Unit,
  onDismiss: () -> Unit,
) {
  val extended = LocalAzkarColors.current
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = MaterialTheme.colorScheme.surface,
    icon = {
      Icon(
        imageVector = Icons.Rounded.SystemUpdate,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
      )
    },
    title = {
      Text(
        text = "تحديث جديد متاح",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
      )
    },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = "الإصدار الجديد",
            style = MaterialTheme.typography.bodyMedium,
            color = extended.mutedText,
          )
          Text(
            text = release.versionName,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
          )
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = "الإصدار الحالي",
            style = MaterialTheme.typography.bodyMedium,
            color = extended.mutedText,
          )
          Text(
            text = currentVersion,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )
        }

        if (release.releaseNotesPlain.isNotBlank()) {
          HorizontalDivider(color = extended.cardBorder)
          Text(
            text = "ملاحظات الإصدار",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = release.releaseNotesPlain,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
          )
        }

        Text(
          text = if (release.isApkAsset) {
            "سيُفتح رابط تنزيل ملف APK الرسمي من GitHub في المتصفح."
          } else {
            "سيُفتح صفحة الإصدار الرسمية على GitHub في المتصفح."
          },
          style = MaterialTheme.typography.labelSmall,
          color = extended.mutedText,
        )

        Spacer(modifier = Modifier.height(2.dp))

        Column(
          modifier = Modifier.fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          OutlinedButton(
            onClick = onLater,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = 48.dp)
              .testTag("update_dialog_later_button"),
          ) {
            Text("لاحقًا")
          }
          TextButton(
            onClick = onSkipVersion,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = 48.dp)
              .testTag("update_dialog_skip_button"),
          ) {
            Text("تخطي هذا الإصدار")
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = onDownload,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
          .heightIn(min = 48.dp)
          .testTag("update_dialog_download_button"),
      ) {
        Icon(
          imageVector = Icons.Rounded.Download,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text("تنزيل")
      }
    },
  )
}
