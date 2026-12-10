package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.components.ArabesqueHeaderBackground
import com.example.ui.theme.LocalAzkarColors

@Composable
fun BatteryGuideScreen(
  isBatteryUnrestricted: Boolean,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onBack)

  val context = LocalContext.current
  val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
  var launchError by remember { mutableStateOf<String?>(null) }

  val openAppBatterySettings: () -> Unit = {
    launchError = null
    val appDetailsIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
      data = Uri.fromParts("package", context.packageName, null)
    }
    try {
      context.startActivity(appDetailsIntent)
    } catch (_: Exception) {
      try {
        context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
      } catch (_: Exception) {
        launchError = "تعذر فتح إعدادات البطارية تلقائياً، افتح إعدادات الهاتف ثم التطبيقات ← أذكاري ← البطارية."
      }
    }
  }

  val openSystemBatteryList: () -> Unit = {
    launchError = null
    try {
      context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
    } catch (_: Exception) {
      openAppBatterySettings()
    }
  }

  BoxWithConstraints(
    modifier = modifier.fillMaxSize(),
    contentAlignment = Alignment.TopCenter,
  ) {
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 720.dp),
      contentPadding = PaddingValues(bottom = 28.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      item(key = "battery_header") {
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
                top = statusBarTop + 12.dp,
                bottom = 20.dp,
                start = 16.dp,
                end = 20.dp,
              ),
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              IconButton(
                onClick = onBack,
                modifier = Modifier
                  .size(48.dp)
                  .testTag("battery_guide_back_button"),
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
                  text = "ضمان وصول الإشعارات في وقتها",
                  style = MaterialTheme.typography.titleLarge,
                  color = Color.White,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                  text = "استثناء التطبيق من قيود توفير البطارية في أندرويد",
                  style = MaterialTheme.typography.bodySmall,
                  color = Color.White.copy(alpha = 0.88f),
                )
              }
            }
          }
        }
      }

      item(key = "battery_status") {
        Card(
          shape = MaterialTheme.shapes.large,
          colors = CardDefaults.cardColors(
            containerColor = if (isBatteryUnrestricted) {
              LocalAzkarColors.current.softPrimaryContainer
            } else {
              MaterialTheme.colorScheme.surface
            },
          ),
          border = BorderStroke(
            width = 1.dp,
            color = if (isBatteryUnrestricted) {
              MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
            } else {
              LocalAzkarColors.current.cardBorder
            },
          ),
          elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = if (isBatteryUnrestricted) {
                Icons.Rounded.CheckCircle
              } else {
                Icons.Rounded.BatteryAlert
              },
              contentDescription = null,
              tint = if (isBatteryUnrestricted) {
                MaterialTheme.colorScheme.primary
              } else {
                MaterialTheme.colorScheme.error
              },
              modifier = Modifier.size(28.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = if (isBatteryUnrestricted) {
                  "حالة البطارية: غير مقيد (ممتاز)"
                } else {
                  "حالة البطارية: خاضع لتحسين البطارية"
                },
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Spacer(modifier = Modifier.height(2.dp))
              Text(
                text = if (isBatteryUnrestricted) {
                  "التطبيق مستثنى بالفعل من قيود النظام، وستعمل التنبيهات في مواعيدها بدقة بإذن الله."
                } else {
                  "تقوم بعض الهواتف بإيقاف أو تأخير منبهات التطبيقات في الخلفية لتوفير الطاقة، مما قد يؤخر تنبيه الصلاة أو الأذكار."
                },
                style = MaterialTheme.typography.bodySmall,
                color = LocalAzkarColors.current.mutedText,
              )
            }
          }
        }
      }

      item(key = "battery_steps") {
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
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Text(
              text = "خطوات استثناء تطبيق أذكاري",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )

            GuideStepItem(
              stepNumber = 1,
              title = "افتح إعدادات التطبيق",
              detail = "اضغط على زر \"فتح إعدادات البطارية للتطبيق\" بالأسفل للانتقال مباشرة إلى صفحة معلومات التطبيق.",
            )
            GuideStepItem(
              stepNumber = 2,
              title = "ادخل إلى قسم «البطارية»",
              detail = "اختر «البطارية» أو «استخدام البطارية» داخل صفحة التطبيق.",
            )
            GuideStepItem(
              stepNumber = 3,
              title = "اختر «غير مقيد» (Unrestricted)",
              detail = "غيّر الوضع من «محسّن» إلى «غير مقيد» أو «عدم التحسين» لضمان عدم إيقاف التنبيهات ليلاً أو عند قفل الشاشة.",
            )
            GuideStepItem(
              stepNumber = 4,
              title = "لهواتف سامسونج وشاومي وأوبو",
              detail = "في سامسونج: تأكد من عدم إدراج التطبيق في قائمة «التطبيقات الخاملة». وفي شاومي/أوبو: فعّل «التشغيل التلقائي» (Autostart) واختر «بلا قيود» في موفر البطارية.",
            )
          }
        }
      }

      item(key = "battery_actions") {
        Card(
          shape = MaterialTheme.shapes.large,
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, LocalAzkarColors.current.cardBorder),
          elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        ) {
          Column(modifier = Modifier.padding(16.dp)) {
            Button(
              onClick = openAppBatterySettings,
              shape = RoundedCornerShape(14.dp),
              modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("open_battery_settings_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.BatteryChargingFull,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = "فتح إعدادات البطارية للتطبيق",
                fontWeight = FontWeight.SemiBold,
              )
            }

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedButton(
              onClick = openSystemBatteryList,
              shape = RoundedCornerShape(14.dp),
              modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("open_system_battery_list_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.Settings,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text("قائمة تحسين البطارية في النظام")
            }

            launchError?.let { msg ->
              Spacer(modifier = Modifier.height(10.dp))
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Text(
                  text = msg,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onErrorContainer,
                  modifier = Modifier.padding(12.dp),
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
private fun GuideStepItem(
  stepNumber: Int,
  title: String,
  detail: String,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.Top,
  ) {
    Surface(
      shape = CircleShape,
      color = LocalAzkarColors.current.softPrimaryContainer,
      modifier = Modifier.size(28.dp),
    ) {
      Box(contentAlignment = Alignment.Center) {
        Text(
          text = stepNumber.toString(),
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.primary,
          fontWeight = FontWeight.Bold,
        )
      }
    }
    Spacer(modifier = Modifier.width(12.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Spacer(modifier = Modifier.height(2.dp))
      Text(
        text = detail,
        style = MaterialTheme.typography.bodySmall,
        color = LocalAzkarColors.current.mutedText,
      )
    }
  }
}
