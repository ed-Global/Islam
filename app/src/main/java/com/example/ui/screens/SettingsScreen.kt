package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.net.toUri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.RadioButton
import com.example.BuildConfig
import com.example.model.AppLinks
import com.example.model.AppSettings
import com.example.model.AppThemeId
import com.example.model.DhikrFontChoice
import com.example.model.HapticStrength
import com.example.model.IqamaIntervals
import com.example.model.NotificationSettings
import com.example.model.NotificationType
import com.example.model.PrayerCalculationMethod
import com.example.model.PrayerCountry
import com.example.model.PrayerId
import com.example.model.PrayerMadhab
import com.example.model.PrayerSettings
import com.example.model.ThemeMode
import com.example.ui.components.ArabesqueHeaderBackground
import com.example.ui.components.SecurityIntegrityBanner
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.CairoFontFamily
import com.example.ui.theme.LocalAzkarColors
import com.example.ui.theme.fontFamilyForQuranChoice
import com.example.util.QuranDisplayTextFormatter
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
  settings: AppSettings,
  prayerSettings: PrayerSettings,
  notificationSettings: NotificationSettings,
  hasNotificationPermission: Boolean,
  hasLocationPermission: Boolean,
  onOpenNotifications: () -> Unit,
  onRequestNotificationPermission: () -> Unit,
  onRequestLocationPermission: () -> Unit,
  onOpenWhatsNew: () -> Unit,
  onSelectTheme: (AppThemeId) -> Unit,
  onSelectMode: (ThemeMode) -> Unit,
  onFontSizeChange: (Float) -> Unit,
  onFontChoiceChange: (DhikrFontChoice) -> Unit,
  onHapticEnabledChange: (Boolean) -> Unit,
  onHapticStrengthChange: (HapticStrength) -> Unit,
  onSoundEnabledChange: (Boolean) -> Unit,
  onAutoAdvanceChange: (Boolean) -> Unit,
  onShowNoteChange: (Boolean) -> Unit,
  onShowHijriDateChange: (Boolean) -> Unit,
  onSelectPrayerCountry: (PrayerCountry) -> Unit,
  onEnableGpsLocation: () -> Unit,
  onSelectPrayerMethod: (PrayerCalculationMethod) -> Unit,
  onSelectPrayerMadhab: (PrayerMadhab) -> Unit,
  onAdjustIqamaInterval: (PrayerId, Int) -> Unit,
  onRestoreDefaultIqamaIntervals: () -> Unit,
  onResetTodayProgress: (() -> Unit) -> Unit,
  onResetLifetimeTasbeeh: (() -> Unit) -> Unit,
  onExportBackupJson: ((Result<String>) -> Unit) -> Unit,
  onImportBackupJson: (String, (Result<Unit>) -> Unit) -> Unit,
  integrityWarning: String? = null,
  initialScroll: com.example.viewmodel.ListScrollPosition = com.example.viewmodel.ListScrollPosition(),
  onSaveScroll: (Int, Int) -> Unit = { _, _ -> },
  offlineModeEnabled: Boolean = false,
  downloadedAudiosCount: Int = 0,
  downloadedAudiosBytes: Long = 0L,
  onToggleOfflineMode: (Boolean) -> Unit = {},
  onClearAllDownloadedAudio: () -> Unit = {},
  downloadedAudios: List<com.example.model.DownloadedSurahAudio> = emptyList(),
  onDeleteAllDownloadsForReciter: (String) -> Unit = {},
  timingsReadyCountByReciter: Map<String, Int> = emptyMap(),
  timingsBackfillState: com.example.audio.TimingsBackfillState = com.example.audio.TimingsBackfillState(),
  isAudioNetworkAvailable: Boolean = true,
  onStartTimingsBackfillNow: () -> Unit = {},
  perAyahReadyByReciter: Map<String, Set<Int>> = emptyMap(),
  perAyahDownloadState: com.example.model.PerAyahDownloadState = com.example.model.PerAyahDownloadState(),
  onEstimatePerAyahSize: (String, (Long) -> Unit) -> Unit = { _, _ -> },
  onStartPerAyahRedownload: (String) -> Unit = {},
  onCancelPerAyahRedownload: () -> Unit = {},
  onOpenSyncDiagnostics: () -> Unit = {},
  ambientBackgroundState: com.example.model.AmbientBackgroundState = com.example.model.AmbientBackgroundState(),
  onSelectAmbientBackground: (String) -> Unit = {},
  onAddCustomAmbientBackground: (Uri) -> Unit = {},
  onDeleteCustomAmbientBackground: (String) -> Unit = {},
  onClearAmbientBackgroundError: () -> Unit = {},
  onLoadCustomAmbientBitmap: suspend (String) -> android.graphics.Bitmap? = { null },
  updateUiState: com.example.update.AppUpdateUiState = com.example.update.AppUpdateUiState(),
  onToggleAutoUpdateCheck: (Boolean) -> Unit = {},
  onCheckForUpdatesManually: () -> Unit = {},
  onOpenUpdateDialog: () -> Unit = {},
  analyticsEnabled: Boolean = true,
  onToggleAnalyticsEnabled: (Boolean) -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
  val context = LocalContext.current
  @Suppress("DEPRECATION")
  val clipboardManager = LocalClipboardManager.current

  var confirmResetToday by rememberSaveable { mutableStateOf(false) }
  var confirmResetLifetime by rememberSaveable { mutableStateOf(false) }
  var confirmClearAllDownloads by rememberSaveable { mutableStateOf(false) }
  var pendingDeleteReciterGroup by remember { mutableStateOf<com.example.audio.QuranDownloadLogic.ReciterDownloadGroup?>(null) }
  var pendingPerAyahReciterGroup by remember { mutableStateOf<com.example.audio.QuranDownloadLogic.ReciterDownloadGroup?>(null) }
  var pendingPerAyahEstimatedBytes by remember { mutableStateOf<Long?>(null) }
  var pendingPerAyahEstimating by remember { mutableStateOf(false) }
  var versionTapCount by remember { mutableStateOf(0) }
  var lastVersionTapAtMs by remember { mutableStateOf(0L) }
  var showCountryDialog by rememberSaveable { mutableStateOf(false) }
  var showMethodDialog by rememberSaveable { mutableStateOf(false) }
  var backupInput by rememberSaveable { mutableStateOf("") }
  var statusMessage by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
  var telegramOpenFailed by remember { mutableStateOf(false) }
  var telegramCopied by remember { mutableStateOf(false) }
  var aboutShareError by remember { mutableStateOf(false) }

  if (confirmClearAllDownloads) {
    com.example.ui.components.ConfirmClearAllDownloadsDialog(
      count = downloadedAudiosCount,
      totalSizeLabel = com.example.audio.QuranDownloadLogic.formatMegabytesAr(downloadedAudiosBytes),
      onDismiss = { confirmClearAllDownloads = false },
      onConfirmClear = {
        confirmClearAllDownloads = false
        onClearAllDownloadedAudio()
      },
    )
  }

  pendingDeleteReciterGroup?.let { grp ->
    com.example.ui.components.ConfirmDeleteReciterDownloadsDialog(
      reciterName = grp.reciterName,
      surahCount = grp.uniqueSurahCount,
      totalSizeLabel = com.example.audio.QuranDownloadLogic.formatMegabytesAr(grp.totalBytes),
      onDismiss = { pendingDeleteReciterGroup = null },
      onConfirmDelete = {
        onDeleteAllDownloadsForReciter(grp.reciterKey)
        pendingDeleteReciterGroup = null
      },
    )
  }

  pendingPerAyahReciterGroup?.let { grp ->
    AlertDialog(
      onDismissRequest = {
        pendingPerAyahReciterGroup = null
        pendingPerAyahEstimatedBytes = null
        pendingPerAyahEstimating = false
      },
      title = { Text("إعادة التنزيل بمزامنة دقيقة") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            text = "سيتم تنزيل تلاوة ${grp.reciterName} كملف صوت مستقل لكل آية في مجلد جديد، ما يضمن مزامنة دقيقة بالبناء بدون أي انحراف متراكم أو الحاجة لتوقيتات خارجية.",
            style = MaterialTheme.typography.bodyMedium,
          )
          val sizeText = when {
            pendingPerAyahEstimating -> "جارٍ حساب الحجم المتوقع من المصدر…"
            pendingPerAyahEstimatedBytes != null && pendingPerAyahEstimatedBytes!! > 0L ->
              "الحجم التقريبي للمصحف كاملاً: ${com.example.audio.QuranDownloadLogic.formatMegabytesAr(pendingPerAyahEstimatedBytes!!)}"
            else -> "تعذّر تقدير الحجم حالياً (قد لا يدعم هذا القارئ التنزيل لكل آية أو لا يوجد اتصال)."
          }
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = sizeText,
              style = MaterialTheme.typography.bodySmall,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.primary,
              modifier = Modifier.padding(10.dp),
            )
          }
          Text(
            text = "لن يتم حذف الملفات المحمّلة القديمة تلقائياً؛ ستبقى كما هي إلى أن تقرر حذفها بنفسك.",
            style = MaterialTheme.typography.labelSmall,
            color = LocalAzkarColors.current.mutedText,
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            val key = grp.reciterKey
            pendingPerAyahReciterGroup = null
            pendingPerAyahEstimatedBytes = null
            pendingPerAyahEstimating = false
            onStartPerAyahRedownload(key)
          },
          enabled = !offlineModeEnabled && isAudioNetworkAvailable && !perAyahDownloadState.isRunning,
          modifier = Modifier.testTag("settings_confirm_per_ayah_redownload_button"),
        ) {
          Text("بدء التنزيل")
        }
      },
      dismissButton = {
        TextButton(
          onClick = {
            pendingPerAyahReciterGroup = null
            pendingPerAyahEstimatedBytes = null
            pendingPerAyahEstimating = false
          },
        ) {
          Text("إلغاء")
        }
      },
    )
  }

  if (showCountryDialog) {
    AlertDialog(
      onDismissRequest = { showCountryDialog = false },
      title = { Text("اختيار الدولة") },
      text = {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          PrayerCountry.entries.forEach { country ->
            val selected = prayerSettings.selectedCountry == country
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable {
                  onSelectPrayerCountry(country)
                  showCountryDialog = false
                }
                .padding(vertical = 8.dp, horizontal = 6.dp)
                .testTag("settings_country_option_${country.id}"),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              RadioButton(
                selected = selected,
                onClick = {
                  onSelectPrayerCountry(country)
                  showCountryDialog = false
                },
              )
              Spacer(modifier = Modifier.width(6.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = country.nameAr,
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                  text = country.defaultMethod.labelAr,
                  style = MaterialTheme.typography.bodySmall,
                  color = LocalAzkarColors.current.mutedText,
                )
              }
            }
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { showCountryDialog = false }) { Text("إغلاق") }
      },
    )
  }

  if (showMethodDialog) {
    AlertDialog(
      onDismissRequest = { showMethodDialog = false },
      title = { Text("طريقة حساب مواقيت الصلاة") },
      text = {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          PrayerCalculationMethod.entries.forEach { method ->
            val selected = prayerSettings.calculationMethod == method
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable {
                  onSelectPrayerMethod(method)
                  showMethodDialog = false
                }
                .padding(vertical = 8.dp, horizontal = 6.dp)
                .testTag("prayer_method_option_${method.id}"),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              RadioButton(
                selected = selected,
                onClick = {
                  onSelectPrayerMethod(method)
                  showMethodDialog = false
                },
              )
              Spacer(modifier = Modifier.width(6.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = method.labelAr,
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                  text = method.subtitleAr,
                  style = MaterialTheme.typography.bodySmall,
                  color = LocalAzkarColors.current.mutedText,
                )
              }
            }
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { showMethodDialog = false }) { Text("إغلاق") }
      },
    )
  }

  if (confirmResetToday) {
    AlertDialog(
      onDismissRequest = { confirmResetToday = false },
      title = { Text("إعادة تعيين أذكار اليوم") },
      text = { Text("سيتم تصفير تقدم الأذكار المسجل لهذا اليوم فقط.") },
      confirmButton = {
        Button(
          onClick = {
            onResetTodayProgress {
              statusMessage = "تم تصفير تقدم اليوم" to false
            }
            confirmResetToday = false
          },
        ) { Text("تأكيد") }
      },
      dismissButton = {
        TextButton(onClick = { confirmResetToday = false }) { Text("إلغاء") }
      },
    )
  }

  if (confirmResetLifetime) {
    AlertDialog(
      onDismissRequest = { confirmResetLifetime = false },
      title = { Text("تصفير إجمالي السبحة") },
      text = { Text("سيتم حذف إجمالي التسبيح التراكمي والعداد اليومي للسبحة بشكل نهائي.") },
      confirmButton = {
        Button(
          onClick = {
            onResetLifetimeTasbeeh {
              statusMessage = "تم تصفير إجمالي السبحة" to false
            }
            confirmResetLifetime = false
          },
          colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
        ) { Text("حذف وتصفير") }
      },
      dismissButton = {
        TextButton(onClick = { confirmResetLifetime = false }) { Text("إلغاء") }
      },
    )
  }

  val listState = rememberLazyListState(
    initialFirstVisibleItemIndex = initialScroll.firstVisibleItemIndex,
    initialFirstVisibleItemScrollOffset = initialScroll.firstVisibleItemScrollOffset,
  )
  androidx.compose.runtime.LaunchedEffect(listState) {
    androidx.compose.runtime.snapshotFlow {
      listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
    }
      .collect { (index, offset) -> onSaveScroll(index, offset) }
  }

  BoxWithConstraints(
    modifier = modifier.fillMaxSize(),
    contentAlignment = Alignment.TopCenter,
  ) {
    val isTwoColumn = maxWidth >= 780.dp
    val contentMaxWidth = if (isTwoColumn) 1040.dp else 680.dp

    val appearanceSection: @Composable (Modifier) -> Unit = { sectionModifier ->
        SettingsSectionCard(
          title = "المظهر",
          icon = Icons.Rounded.Palette,
          modifier = sectionModifier,
        ) {
        Text(
          text = "لون السمة",
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(10.dp))

        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          AppThemeId.entries.forEach { themeItem ->
            val selected = settings.themeId == themeItem
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .clickable { onSelectTheme(themeItem) }
                .padding(4.dp)
                .testTag("theme_swatch_${themeItem.id}"),
            ) {
              val isElegant = themeItem == AppThemeId.ELEGANT_DARK
              Box(
                modifier = Modifier
                  .size(44.dp)
                  .clip(CircleShape)
                  .background(
                    when {
                      isElegant -> com.example.ui.theme.ElegantDarkBackground
                      themeItem.isAlwaysDark -> Color.Black
                      else -> Color(themeItem.primaryHex)
                    },
                  )
                  .border(
                    width = if (selected) 3.dp else 1.5.dp,
                    color = if (selected) {
                      LocalAzkarColors.current.accent
                    } else {
                      LocalAzkarColors.current.cardBorder
                    },
                    shape = CircleShape,
                  ),
                contentAlignment = Alignment.Center,
              ) {
                if (isElegant && !selected) {
                  Column(
                    modifier = Modifier
                      .size(28.dp)
                      .clip(RoundedCornerShape(8.dp))
                      .background(com.example.ui.theme.ElegantDarkCardSurface)
                      .padding(4.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                  ) {
                    Box(
                      modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(com.example.ui.theme.ElegantDarkTextPrimary),
                    )
                    Box(
                      modifier = Modifier
                        .fillMaxWidth(0.7f)
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(com.example.ui.theme.ElegantDarkTextMuted),
                    )
                    Box(
                      modifier = Modifier
                        .fillMaxWidth(0.55f)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(com.example.ui.theme.ElegantDarkAccent),
                    )
                  }
                } else if (selected) {
                  Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = themeItem.labelAr,
                    tint = if (isElegant) com.example.ui.theme.ElegantDarkAccent else Color.White,
                    modifier = Modifier.size(22.dp),
                  )
                } else if (themeItem.isAlwaysDark) {
                  Box(
                    modifier = Modifier
                      .size(14.dp)
                      .clip(CircleShape)
                      .background(Color(themeItem.primaryHex)),
                  )
                }
              }
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                text = themeItem.labelAr,
                style = MaterialTheme.typography.bodySmall,
                color = if (selected) {
                  MaterialTheme.colorScheme.primary
                } else {
                  LocalAzkarColors.current.mutedText
                },
              )
            }
          }
        }

        Spacer(modifier = Modifier.height(14.dp))
        HorizontalDivider(color = LocalAzkarColors.current.cardBorder)
        Spacer(modifier = Modifier.height(14.dp))

        Text(
          text = "وضع العرض",
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          ThemeMode.entries.forEach { mode ->
            FilterChip(
              selected = settings.themeMode == mode,
              onClick = { onSelectMode(mode) },
              enabled = !settings.themeId.isAlwaysDark,
              label = { Text(mode.labelAr, maxLines = 1, overflow = TextOverflow.Ellipsis) },
              colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                selectedLabelColor = MaterialTheme.colorScheme.primary,
              ),
              modifier = Modifier
                .weight(1f)
                .testTag("theme_mode_${mode.id}"),
            )
          }
        }

        Spacer(modifier = Modifier.height(14.dp))
        HorizontalDivider(color = LocalAzkarColors.current.cardBorder)
        Spacer(modifier = Modifier.height(14.dp))

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "حجم خط المصحف والأذكار",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = "${settings.dhikrFontSizeSp.roundToInt()} sp",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
          )
        }
        Slider(
          value = settings.dhikrFontSizeSp,
          onValueChange = onFontSizeChange,
          valueRange = 20f..48f,
          modifier = Modifier.testTag("font_size_slider"),
        )

        val previewFont = if (settings.dhikrFontChoice == DhikrFontChoice.AMIRI) {
          AmiriFontFamily
        } else {
          CairoFontFamily
        }
        val quranPreviewFont = fontFamilyForQuranChoice(settings.dhikrFontChoice)
        val previewAyah = remember(settings.dhikrFontChoice) {
          QuranDisplayTextFormatter.formatForQuranDisplay(
            "بِسۡمِ ٱللَّهِ ٱلرَّحۡمَٰنِ ٱلرَّحِيمِ",
            settings.dhikrFontChoice,
          )
        }
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = LocalAzkarColors.current.softPrimaryContainer,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              text = previewAyah,
              fontFamily = quranPreviewFont,
              fontSize = settings.dhikrFontSizeSp.sp,
              lineHeight = (settings.dhikrFontSizeSp * 1.65f).sp,
              color = MaterialTheme.colorScheme.primary,
              textAlign = TextAlign.Center,
              modifier = Modifier.fillMaxWidth(),
            )
            HorizontalDivider(color = LocalAzkarColors.current.cardBorder)
            Text(
              text = "سُبْحَانَ اللَّهِ وَبِحَمْدِهِ، سُبْحَانَ اللَّهِ الْعَظِيمِ",
              fontFamily = previewFont,
              fontSize = settings.dhikrFontSizeSp.sp,
              lineHeight = (settings.dhikrFontSizeSp * 1.5f).sp,
              color = MaterialTheme.colorScheme.onSurface,
              textAlign = TextAlign.Center,
              modifier = Modifier.fillMaxWidth(),
            )
          }
        }

        Spacer(modifier = Modifier.height(14.dp))
        Text(
          text = "نوع الخط",
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          DhikrFontChoice.entries.forEach { choice ->
            FilterChip(
              selected = settings.dhikrFontChoice == choice,
              onClick = { onFontChoiceChange(choice) },
              label = { Text(choice.labelAr, maxLines = 1, overflow = TextOverflow.Ellipsis) },
              colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                selectedLabelColor = MaterialTheme.colorScheme.primary,
              ),
              modifier = Modifier
                .weight(1f)
                .testTag("font_choice_${choice.id}"),
            )
          }
        }
        }
      }

      val behaviorSection: @Composable (Modifier) -> Unit = { sectionModifier ->
        SettingsSectionCard(
          title = "السلوك",
          icon = Icons.Rounded.Tune,
          modifier = sectionModifier,
        ) {
          SettingsSwitchRow(
            title = "الاهتزاز عند الضغط",
            subtitle = "تنبيه لمسي خفيف مع كل تسبيحة وذكر",
            checked = settings.hapticEnabled,
            onCheckedChange = onHapticEnabledChange,
            testTag = "switch_haptic",
          )

          if (settings.hapticEnabled) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              HapticStrength.entries.forEach { strength ->
                FilterChip(
                  selected = settings.hapticStrength == strength,
                  onClick = { onHapticStrengthChange(strength) },
                  label = { Text(strength.labelAr, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                colors = FilterChipDefaults.filterChipColors(
                  selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                  selectedLabelColor = MaterialTheme.colorScheme.primary,
                ),
                modifier = Modifier
                  .weight(1f)
                  .testTag("haptic_strength_${strength.id}"),
              )
            }
          }
        }

        HorizontalDivider(
          color = LocalAzkarColors.current.cardBorder,
          modifier = Modifier.padding(vertical = 10.dp),
        )

        SettingsSwitchRow(
          title = "صوت النقر",
          subtitle = "نغمة هادئة مدمجة عند العد والاكتمال",
          checked = settings.soundEnabled,
          onCheckedChange = onSoundEnabledChange,
          testTag = "switch_sound",
        )

        HorizontalDivider(
          color = LocalAzkarColors.current.cardBorder,
          modifier = Modifier.padding(vertical = 10.dp),
        )

        SettingsSwitchRow(
          title = "الانتقال التلقائي للذكر التالي",
          subtitle = "ينتقل بعد اكتمال العدد خلال 400 مللي ثانية",
          checked = settings.autoAdvance,
          onCheckedChange = onAutoAdvanceChange,
          testTag = "switch_auto_advance",
        )

        HorizontalDivider(
          color = LocalAzkarColors.current.cardBorder,
          modifier = Modifier.padding(vertical = 10.dp),
        )

        SettingsSwitchRow(
          title = "إظهار الفضل والمصدر",
          subtitle = "عرض الملاحظة والحديث أسفل نص الذكر",
          checked = settings.showNote,
          onCheckedChange = onShowNoteChange,
          testTag = "switch_show_note",
        )

        HorizontalDivider(
          color = LocalAzkarColors.current.cardBorder,
          modifier = Modifier.padding(vertical = 10.dp),
        )

          SettingsSwitchRow(
            title = "إظهار التاريخ الهجري",
            subtitle = "عرض التاريخ الهجري مع الميلادي في الرئيسية",
            checked = settings.showHijriDate,
            onCheckedChange = onShowHijriDateChange,
            testTag = "switch_show_hijri",
          )
        }
      }

      val dataSection: @Composable (Modifier) -> Unit = { sectionModifier ->
        SettingsSectionCard(
          title = "البيانات والنسخ الاحتياطي",
          icon = Icons.Rounded.Storage,
          modifier = sectionModifier,
        ) {
        OutlinedButton(
          onClick = { confirmResetToday = true },
          modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("reset_today_button"),
          shape = RoundedCornerShape(14.dp),
        ) {
          Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text("إعادة تعيين تقدم أذكار اليوم")
        }

        Spacer(modifier = Modifier.height(10.dp))

        OutlinedButton(
          onClick = { confirmResetLifetime = true },
          modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("reset_lifetime_button"),
          shape = RoundedCornerShape(14.dp),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
        ) {
          Icon(Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text("تصفير إجمالي السبحة الكلي")
        }

        Spacer(modifier = Modifier.height(14.dp))
        HorizontalDivider(color = LocalAzkarColors.current.cardBorder)
        Spacer(modifier = Modifier.height(14.dp))

        Button(
          onClick = {
            onExportBackupJson { result ->
              result.onSuccess { json ->
                try {
                  clipboardManager.setText(AnnotatedString(json))
                  backupInput = json
                  statusMessage = "تم نسخ النسخة الاحتياطية الموقّعة JSON للحافظة" to false
                } catch (_: Exception) {
                  backupInput = json
                  statusMessage = "تم تجهيز النص في الصندوق أدناه" to false
                }
              }.onFailure { err ->
                statusMessage = (err.message ?: "تعذر تصدير النسخة الاحتياطية") to true
              }
            }
          },
          modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("copy_backup_button"),
          shape = RoundedCornerShape(14.dp),
        ) {
          Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text("نسخ نسخة احتياطية JSON")
        }

        Spacer(modifier = Modifier.height(12.dp))

        OutlinedTextField(
          value = backupInput,
          onValueChange = { backupInput = it },
          label = { Text("الصق نص JSON هنا للاستعادة") },
          minLines = 3,
          maxLines = 6,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("restore_backup_input"),
        )

        Spacer(modifier = Modifier.height(10.dp))

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedButton(
            onClick = {
              try {
                val clip = clipboardManager.getText()?.text
                if (!clip.isNullOrBlank()) {
                  backupInput = clip
                  statusMessage = "تم لصق النص من الحافظة" to false
                } else {
                  statusMessage = "الحافظة فارغة" to true
                }
              } catch (_: Exception) {
                statusMessage = "تعذر القراءة من الحافظة" to true
              }
            },
            modifier = Modifier
              .height(48.dp)
              .testTag("paste_backup_button"),
            shape = RoundedCornerShape(14.dp),
          ) {
            Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("لصق")
          }

          OutlinedButton(
            onClick = {
              if (backupInput.isBlank()) {
                statusMessage = "يرجى لصق نص JSON صالح أولاً" to true
              } else {
                onImportBackupJson(backupInput) { result ->
                  result.onSuccess {
                    statusMessage = "تمت استعادة البيانات والإعدادات بنجاح" to false
                  }.onFailure { err ->
                    statusMessage = (err.message?.takeIf { it.isNotBlank() } ?: "فشل التحقق: صيغة JSON غير صالحة") to true
                  }
                }
              }
            },
            modifier = Modifier
              .weight(1f)
              .height(48.dp)
              .testTag("restore_backup_button"),
            shape = RoundedCornerShape(14.dp),
          ) {
            Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("استعادة النسخة")
          }
        }

        statusMessage?.let { (msg, isError) ->
          Spacer(modifier = Modifier.height(10.dp))
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = if (isError) {
              MaterialTheme.colorScheme.errorContainer
            } else {
              LocalAzkarColors.current.softPrimaryContainer
            },
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = msg,
              style = MaterialTheme.typography.bodySmall,
              color = if (isError) {
                MaterialTheme.colorScheme.onErrorContainer
              } else {
                MaterialTheme.colorScheme.primary
              },
              modifier = Modifier.padding(12.dp),
            )
          }
        }
        }
      }

      val prayerSection: @Composable (Modifier) -> Unit = { sectionModifier ->
        SettingsSectionCard(
          title = "مواعيد الصلاة",
          icon = Icons.Rounded.Schedule,
          modifier = sectionModifier,
        ) {
          if (!hasLocationPermission) {
            SettingsPermissionEnableCard(
              title = "إذن الموقع التقريبي غير مفعّل",
              description = "لحساب مواقيت الصلاة بدقة حسب مكانك، ولا يغادر موقعك جهازك.",
              onEnable = onRequestLocationPermission,
              testTag = "settings_enable_location_button",
            )
            Spacer(modifier = Modifier.height(12.dp))
          }

          Text(
            text = "الدولة والموقع",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Spacer(modifier = Modifier.height(8.dp))
          Surface(
            onClick = { showCountryDialog = true },
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            border = BorderStroke(1.dp, LocalAzkarColors.current.cardBorder),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("settings_prayer_country_button"),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = if (prayerSettings.isUsingSavedGps()) {
                    "تلقائي عبر GPS (${prayerSettings.selectedCountry.nameAr})"
                  } else {
                    prayerSettings.selectedCountry.nameAr
                  },
                  style = MaterialTheme.typography.titleSmall,
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                  text = "الموقع الحالي: ${prayerSettings.resolvedLocationTitle()}",
                  style = MaterialTheme.typography.bodySmall,
                  color = LocalAzkarColors.current.mutedText,
                )
              }
              Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = "تغيير الدولة",
                tint = MaterialTheme.colorScheme.primary,
              )
            }
          }

          if (!prayerSettings.useGpsLocation) {
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(
              onClick = onEnableGpsLocation,
              shape = RoundedCornerShape(14.dp),
              modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("settings_enable_gps_button"),
            ) {
              Text("العودة للتحديد التلقائي بالموقع (GPS)")
            }
          }

          Spacer(modifier = Modifier.height(14.dp))
          HorizontalDivider(color = LocalAzkarColors.current.cardBorder)
          Spacer(modifier = Modifier.height(14.dp))

          Text(
            text = "طريقة الحساب",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Spacer(modifier = Modifier.height(8.dp))
          Surface(
            onClick = { showMethodDialog = true },
            shape = RoundedCornerShape(14.dp),
            color = LocalAzkarColors.current.softPrimaryContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("settings_prayer_method_button"),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = prayerSettings.calculationMethod.labelAr,
                  style = MaterialTheme.typography.titleSmall,
                  color = MaterialTheme.colorScheme.primary,
                )
                Text(
                  text = if (prayerSettings.isMethodManuallyOverridden) {
                    "${prayerSettings.calculationMethod.subtitleAr} • اختيار يدوي"
                  } else {
                    "${prayerSettings.calculationMethod.subtitleAr} • تلقائي حسب الدولة"
                  },
                  style = MaterialTheme.typography.bodySmall,
                  color = LocalAzkarColors.current.mutedText,
                )
              }
              Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = "تغيير طريقة الحساب",
                tint = MaterialTheme.colorScheme.primary,
              )
            }
          }

          Spacer(modifier = Modifier.height(14.dp))
          HorizontalDivider(color = LocalAzkarColors.current.cardBorder)
          Spacer(modifier = Modifier.height(14.dp))

          Text(
            text = "مذهب صلاة العصر",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Spacer(modifier = Modifier.height(8.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            PrayerMadhab.entries.forEach { madhab ->
              FilterChip(
                selected = prayerSettings.madhab == madhab,
                onClick = { onSelectPrayerMadhab(madhab) },
                label = {
                  Text(
                    text = if (madhab == PrayerMadhab.SHAFI) "الجمهور (الشافعي)" else "الحنفي",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                },
                colors = FilterChipDefaults.filterChipColors(
                  selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                  selectedLabelColor = MaterialTheme.colorScheme.primary,
                ),
                modifier = Modifier
                  .weight(1f)
                  .testTag("prayer_madhab_${madhab.id}"),
              )
            }
          }
        }
      }

      val iqamaSection: @Composable (Modifier) -> Unit = { sectionModifier ->
        val intervals = prayerSettings.iqamaIntervals
        val isDefaultIntervals = intervals == IqamaIntervals()
        val obligatoryPrayers = remember {
          listOf(
            PrayerId.FAJR,
            PrayerId.DHUHR,
            PrayerId.ASR,
            PrayerId.MAGHRIB,
            PrayerId.ISHA,
          )
        }
        SettingsSectionCard(
          title = "الإقامة",
          icon = Icons.Rounded.Timer,
          modifier = sectionModifier,
        ) {
          Text(
            text = "تحديد مدة الإقامة بعد الأذان لكل صلاة (٥ إلى ٦٠ دقيقة)، دون أي تغيير في أوقات الأذان.",
            style = MaterialTheme.typography.bodySmall,
            color = LocalAzkarColors.current.mutedText,
          )
          Spacer(modifier = Modifier.height(12.dp))

          obligatoryPrayers.forEachIndexed { index, prayerId ->
            if (index > 0) {
              HorizontalDivider(
                color = LocalAzkarColors.current.cardBorder,
                modifier = Modifier.padding(vertical = 8.dp),
              )
            }
            val currentMinutes = intervals.minutesFor(prayerId) ?: IqamaIntervals.DEFAULT_FAJR_MINUTES
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = prayerId.labelAr,
                  style = MaterialTheme.typography.bodyLarge,
                  color = MaterialTheme.colorScheme.onSurface,
                  fontWeight = FontWeight.Medium,
                )
                if (prayerId == PrayerId.DHUHR) {
                  Text(
                    text = "يُطبّق أيضاً لصلاة الجمعة",
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalAzkarColors.current.mutedText,
                  )
                }
              }

              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                FilledTonalIconButton(
                  onClick = { onAdjustIqamaInterval(prayerId, -1) },
                  enabled = currentMinutes > IqamaIntervals.MIN_MINUTES,
                  modifier = Modifier
                    .size(48.dp)
                    .testTag("iqama_dec_${prayerId.id}"),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Remove,
                    contentDescription = "إنقاص مدة إقامة ${prayerId.labelAr}",
                  )
                }

                Text(
                  text = "$currentMinutes د",
                  style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                  fontWeight = FontWeight.Bold,
                  color = MaterialTheme.colorScheme.primary,
                  textAlign = TextAlign.Center,
                  modifier = Modifier
                    .widthIn(min = 50.dp)
                    .testTag("iqama_value_${prayerId.id}"),
                )

                FilledTonalIconButton(
                  onClick = { onAdjustIqamaInterval(prayerId, 1) },
                  enabled = currentMinutes < IqamaIntervals.MAX_MINUTES,
                  modifier = Modifier
                    .size(48.dp)
                    .testTag("iqama_inc_${prayerId.id}"),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "زيادة مدة إقامة ${prayerId.labelAr}",
                  )
                }
              }
            }
          }

          Spacer(modifier = Modifier.height(14.dp))
          OutlinedButton(
            onClick = onRestoreDefaultIqamaIntervals,
            enabled = !isDefaultIntervals,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
              .fillMaxWidth()
              .height(48.dp)
              .testTag("iqama_restore_defaults_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.RestartAlt,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("استعادة الافتراضي")
          }
        }
      }

      val enabledNotificationCount = NotificationType.entries.count {
        notificationSettings.isEnabled(it)
      }
      val needsNotificationAttention = !hasNotificationPermission

      val notificationsSection: @Composable (Modifier) -> Unit = { sectionModifier ->
        SettingsSectionCard(
          title = "الإشعارات",
          icon = Icons.Rounded.NotificationsActive,
          modifier = sectionModifier,
        ) {
          if (!hasNotificationPermission) {
            SettingsPermissionEnableCard(
              title = "إذن الإشعارات غير مفعّل",
              description = "لتصلك أذكار الصباح والمساء وتنبيهات الصلاة في وقتها.",
              onEnable = onRequestNotificationPermission,
              testTag = "settings_enable_notifications_button",
            )
            Spacer(modifier = Modifier.height(12.dp))
          }

          Surface(
            onClick = onOpenNotifications,
            shape = RoundedCornerShape(14.dp),
            color = if (needsNotificationAttention) {
              MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
            } else {
              LocalAzkarColors.current.softPrimaryContainer
            },
            border = BorderStroke(
              width = 1.dp,
              color = if (needsNotificationAttention) {
                MaterialTheme.colorScheme.error.copy(alpha = 0.4f)
              } else {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
              },
            ),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("settings_open_notifications_button"),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "إدارة تنبيهات الصلاة والأذكار",
                  style = MaterialTheme.typography.titleSmall,
                  color = if (needsNotificationAttention) {
                    MaterialTheme.colorScheme.onErrorContainer
                  } else {
                    MaterialTheme.colorScheme.primary
                  },
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                  text = if (needsNotificationAttention) {
                    "تنبيه: فعّل إذن الإشعارات ليصلك الأذان والأذكار في وقتها"
                  } else {
                    "مفعّل $enabledNotificationCount من ${NotificationType.entries.size} • تلقائية حسب مواقيت الصلاة"
                  },
                  style = MaterialTheme.typography.bodySmall,
                  color = if (needsNotificationAttention) {
                    MaterialTheme.colorScheme.onErrorContainer
                  } else {
                    LocalAzkarColors.current.mutedText
                  },
                )
              }
              Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = "فتح إعدادات الإشعارات",
                tint = if (needsNotificationAttention) {
                  MaterialTheme.colorScheme.error
                } else {
                  MaterialTheme.colorScheme.primary
                },
              )
            }
          }

          Spacer(modifier = Modifier.height(12.dp))

          var appDetailsError by remember { mutableStateOf(false) }
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            border = BorderStroke(1.dp, LocalAzkarColors.current.cardBorder),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(
                text = "لضمان وصول الإشعارات",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = "افتح معلومات التطبيق ← البطارية ← اختر «غير مقيّد» لضمان وصول تنبيهات الأذان والأذكار في موعدها دون تأخير من النظام.",
                style = MaterialTheme.typography.bodySmall,
                color = LocalAzkarColors.current.mutedText,
              )
              OutlinedButton(
                onClick = {
                  val appInfoIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", context.packageName, null)
                  }
                  try {
                    context.startActivity(appInfoIntent)
                    appDetailsError = false
                  } catch (_: Exception) {
                    appDetailsError = true
                  }
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                  .fillMaxWidth()
                  .height(48.dp)
                  .testTag("settings_battery_app_info_button"),
              ) {
                Text("فتح معلومات التطبيق")
              }
              if (appDetailsError) {
                Text(
                  text = "تعذر فتح معلومات التطبيق، افتح إعدادات الهاتف ← التطبيقات ← أذكاري ← البطارية ← غير مقيّد.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.error,
                )
              }
            }
          }
        }
      }

      val downloadedAudioSection: @Composable (Modifier) -> Unit = { sectionModifier ->
        SettingsSectionCard(
          title = "الصوت المحمّل",
          icon = Icons.Rounded.DownloadDone,
          modifier = sectionModifier,
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "وضع عدم الاتصال",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = "عند التفعيل لن يستهلك الصوت أي إنترنت، وستعمل السور المحمّلة فقط دون التأثير على القراءة والتفسير والأذكار والمواقيت.",
                style = MaterialTheme.typography.bodySmall,
                color = LocalAzkarColors.current.mutedText,
              )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Switch(
              checked = offlineModeEnabled,
              onCheckedChange = onToggleOfflineMode,
              modifier = Modifier.testTag("settings_offline_mode_switch"),
            )
          }

          Spacer(modifier = Modifier.height(12.dp))
          InfoLine(
            label = "عدد الملفات المحمّلة",
            value = "${com.example.model.toArabicIndicDigits(downloadedAudiosCount)} ملف",
          )
          Spacer(modifier = Modifier.height(8.dp))
          InfoLine(
            label = "المساحة المستخدمة",
            value = com.example.audio.QuranDownloadLogic.formatMegabytesAr(downloadedAudiosBytes),
          )
          val reciterGroups = remember(downloadedAudios) {
            com.example.audio.QuranDownloadLogic.groupDownloadsByReciter(downloadedAudios)
          }
          if (reciterGroups.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            Text(
              text = "التنزيلات حسب القارئ",
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
              reciterGroups.forEach { grp ->
                Surface(
                  shape = RoundedCornerShape(12.dp),
                  color = MaterialTheme.colorScheme.surfaceContainerLow,
                  border = BorderStroke(1.dp, LocalAzkarColors.current.cardBorder.copy(alpha = 0.6f)),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                      modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 4.dp),
                      verticalAlignment = Alignment.CenterVertically,
                    ) {
                      Column(modifier = Modifier.weight(1f)) {
                        Text(
                          text = grp.reciterName,
                          style = MaterialTheme.typography.bodyMedium,
                          fontWeight = FontWeight.SemiBold,
                          color = MaterialTheme.colorScheme.onSurface,
                          maxLines = 1,
                          overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        )
                        val readyTimingsCount = (timingsReadyCountByReciter[grp.reciterKey] ?: 0)
                          .coerceIn(0, grp.uniqueSurahCount)
                        val perAyahReadyCount = perAyahReadyByReciter[grp.reciterKey]?.size ?: 0
                        Text(
                          text = "الصوت: ${com.example.model.toArabicIndicDigits(grp.uniqueSurahCount)} من ١١٤ • ${com.example.audio.QuranDownloadLogic.formatMegabytesAr(grp.totalBytes)}",
                          style = MaterialTheme.typography.labelSmall,
                          color = LocalAzkarColors.current.mutedText,
                        )
                        Text(
                          text = "مواضع الآيات جاهزة: ${com.example.model.toArabicIndicDigits(readyTimingsCount)} من ١١٤",
                          style = MaterialTheme.typography.labelSmall,
                          color = if (readyTimingsCount >= grp.uniqueSurahCount && grp.uniqueSurahCount > 0) {
                            MaterialTheme.colorScheme.primary
                          } else {
                            LocalAzkarColors.current.mutedText
                          },
                        )
                        if (perAyahReadyCount > 0) {
                          Text(
                            text = "مزامنة دقيقة (ملف لكل آية): ${com.example.model.toArabicIndicDigits(perAyahReadyCount)} من ١١٤",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                          )
                        }
                      }
                      androidx.compose.material3.IconButton(
                        onClick = { pendingDeleteReciterGroup = grp },
                        modifier = Modifier
                          .size(48.dp)
                          .testTag("settings_delete_reciter_${grp.reciterKey}"),
                      ) {
                        Icon(
                          imageVector = Icons.Rounded.DeleteOutline,
                          contentDescription = "حذف تنزيلات ${grp.reciterName}",
                          tint = MaterialTheme.colorScheme.error,
                        )
                      }
                    }
                    Row(
                      modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
                    ) {
                      OutlinedButton(
                        onClick = {
                          pendingPerAyahReciterGroup = grp
                          pendingPerAyahEstimatedBytes = null
                          pendingPerAyahEstimating = true
                          onEstimatePerAyahSize(grp.reciterKey) { bytes ->
                            pendingPerAyahEstimatedBytes = bytes
                            pendingPerAyahEstimating = false
                          }
                        },
                        enabled = !offlineModeEnabled && isAudioNetworkAvailable && !perAyahDownloadState.isRunning,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                          .fillMaxWidth()
                          .height(48.dp)
                          .testTag("settings_per_ayah_redownload_${grp.reciterKey}"),
                      ) {
                        Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("إعادة التنزيل بمزامنة دقيقة")
                      }
                    }
                  }
                }
              }
            }

            if (perAyahDownloadState.isRunning || !perAyahDownloadState.messageAr.isNullOrBlank()) {
              Spacer(modifier = Modifier.height(10.dp))
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Column(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                  verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  if (perAyahDownloadState.isRunning) {
                    Text(
                      text = "جارٍ التنزيل بمزامنة دقيقة (${perAyahDownloadState.reciterName}): ${com.example.model.toArabicIndicDigits(perAyahDownloadState.completedSurahs)} من ${com.example.model.toArabicIndicDigits(perAyahDownloadState.totalSurahs)}",
                      style = MaterialTheme.typography.bodySmall,
                      fontWeight = FontWeight.SemiBold,
                    )
                    androidx.compose.material3.LinearProgressIndicator(
                      progress = { perAyahDownloadState.progressFraction },
                      modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_per_ayah_download_progress"),
                    )
                    if (perAyahDownloadState.currentSurahId > 0) {
                      Text(
                        text = "السورة ${com.example.model.toArabicIndicDigits(perAyahDownloadState.currentSurahId)} • الآية ${com.example.model.toArabicIndicDigits(perAyahDownloadState.currentAyah)} من ${com.example.model.toArabicIndicDigits(perAyahDownloadState.currentSurahTotalAyahs)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = LocalAzkarColors.current.mutedText,
                      )
                    }
                    OutlinedButton(
                      onClick = onCancelPerAyahRedownload,
                      shape = RoundedCornerShape(10.dp),
                      modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("settings_cancel_per_ayah_download_button"),
                    ) {
                      Text("إيقاف مؤقت")
                    }
                  } else if (!perAyahDownloadState.messageAr.isNullOrBlank()) {
                    Text(
                      text = perAyahDownloadState.messageAr,
                      style = MaterialTheme.typography.labelSmall,
                      color = LocalAzkarColors.current.mutedText,
                    )
                  }
                }
              }
            }

            val anyMissingTimings = reciterGroups.any { grp ->
              val ready = timingsReadyCountByReciter[grp.reciterKey] ?: 0
              ready < grp.uniqueSurahCount
            }
            if (anyMissingTimings || timingsBackfillState.isRunning || !timingsBackfillState.messageAr.isNullOrBlank()) {
              Spacer(modifier = Modifier.height(10.dp))
              if (offlineModeEnabled && anyMissingTimings) {
                Text(
                  text = "عطّل وضع عدم الاتصال مؤقتًا ليتم تجهيزها",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.tertiary,
                )
                Spacer(modifier = Modifier.height(6.dp))
              }
              if (timingsBackfillState.isRunning) {
                androidx.compose.material3.LinearProgressIndicator(
                  progress = { timingsBackfillState.progressFraction },
                  modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_timings_backfill_progress"),
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                  text = "جارٍ تجهيز مواضع الآيات: ${com.example.model.toArabicIndicDigits(timingsBackfillState.completedCount)} من ${com.example.model.toArabicIndicDigits(timingsBackfillState.totalCount)}",
                  style = MaterialTheme.typography.labelSmall,
                  color = LocalAzkarColors.current.mutedText,
                )
                Spacer(modifier = Modifier.height(6.dp))
              } else if (!timingsBackfillState.messageAr.isNullOrBlank() && !offlineModeEnabled) {
                Text(
                  text = timingsBackfillState.messageAr,
                  style = MaterialTheme.typography.labelSmall,
                  color = LocalAzkarColors.current.mutedText,
                )
                Spacer(modifier = Modifier.height(6.dp))
              }
              FilledTonalButton(
                onClick = onStartTimingsBackfillNow,
                enabled = !offlineModeEnabled && isAudioNetworkAvailable && !timingsBackfillState.isRunning,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                  .fillMaxWidth()
                  .height(48.dp)
                  .testTag("settings_prepare_ayah_timings_button"),
              ) {
                Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("تجهيز مزامنة الآيات الآن")
              }
            }
          }
          Spacer(modifier = Modifier.height(12.dp))
          OutlinedButton(
            onClick = { confirmClearAllDownloads = true },
            enabled = downloadedAudiosCount > 0,
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.outlinedButtonColors(
              contentColor = MaterialTheme.colorScheme.error,
            ),
            border = BorderStroke(
              1.dp,
              if (downloadedAudiosCount > 0) MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
              else MaterialTheme.colorScheme.outlineVariant,
            ),
            modifier = Modifier
              .fillMaxWidth()
              .height(48.dp)
              .testTag("settings_clear_all_downloads_button"),
          ) {
            Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("حذف كل الصوت المحمّل")
          }
        }
      }

      val ambientBackgroundSection: @Composable (Modifier) -> Unit = { sectionModifier ->
        SettingsSectionCard(
          title = "خلفية الاستماع الهادئ",
          icon = Icons.Rounded.Wallpaper,
          modifier = sectionModifier.testTag("settings_ambient_background_section"),
        ) {
          com.example.ui.components.AmbientBackgroundPickerContent(
            state = ambientBackgroundState,
            onSelectBackground = onSelectAmbientBackground,
            onAddCustomImage = onAddCustomAmbientBackground,
            onDeleteCustomImage = onDeleteCustomAmbientBackground,
            onClearError = onClearAmbientBackgroundError,
            loadCustomBitmap = onLoadCustomAmbientBitmap,
            isDarkSheetSurface = false,
          )
        }
      }

      val privacySection: @Composable (Modifier) -> Unit = { sectionModifier ->
        SettingsSectionCard(
          title = "الخصوصية",
          icon = Icons.Rounded.Lock,
          modifier = sectionModifier.testTag("settings_privacy_section"),
        ) {
          SettingsSwitchRow(
            title = "المشاركة في الإحصاءات المجهولة",
            subtitle = com.example.analytics.AnalyticsConfig.PRIVACY_NOTICE_AR,
            checked = analyticsEnabled,
            onCheckedChange = onToggleAnalyticsEnabled,
            testTag = "privacy_anonymous_analytics_switch",
          )
        }
      }

      val aboutSection: @Composable (Modifier) -> Unit = { sectionModifier ->
        SettingsSectionCard(
          title = "حول التطبيق",
          icon = Icons.Rounded.Info,
          modifier = sectionModifier,
        ) {
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(8.dp))
              .clickable(
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                indication = null,
              ) {
                val now = android.os.SystemClock.elapsedRealtime()
                if (now - lastVersionTapAtMs > 3_000L) {
                  versionTapCount = 1
                } else {
                  versionTapCount += 1
                }
                lastVersionTapAtMs = now
                if (versionTapCount >= 7) {
                  versionTapCount = 0
                  onOpenSyncDiagnostics()
                }
              }
              .padding(vertical = 4.dp)
              .testTag("settings_version_tap_target"),
          ) {
            InfoLine(label = "الإصدار", value = BuildConfig.VERSION_NAME)
          }
          Spacer(modifier = Modifier.height(8.dp))
          InfoLine(label = "المطور", value = "مصطفى محمد إسماعيل")
          Spacer(modifier = Modifier.height(8.dp))
          InfoLine(label = "مصدر الأذكار", value = "حصن المسلم - سعيد بن علي بن وهف القحطاني")
          Spacer(modifier = Modifier.height(8.dp))
          InfoLine(label = "نص المصحف", value = "حزمة quran-json")
          Spacer(modifier = Modifier.height(8.dp))
          InfoLine(
            label = "التفسير الميسر",
            value = "مجمع الملك فهد لطباعة المصحف الشريف عبر مشروع tafsir_api",
          )
          Spacer(modifier = Modifier.height(8.dp))
          InfoLine(
            label = "ترقيم الصفحات",
            value = "مصحف المدينة (٦٠٤ صفحة) عبر alquran.cloud",
          )
          Spacer(modifier = Modifier.height(8.dp))
          InfoLine(
            label = "التلاوات الصوتية",
            value = "Quran.com API v4 و MP3Quran و AlQuran Cloud",
          )
          Spacer(modifier = Modifier.height(10.dp))
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = "يرجى مراجعة النصوص من مصحف مطبوع موثوق",
              style = MaterialTheme.typography.bodySmall,
              color = LocalAzkarColors.current.mutedText,
              textAlign = TextAlign.Center,
              modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            )
          }

          Spacer(modifier = Modifier.height(12.dp))

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            OutlinedButton(
              onClick = onOpenWhatsNew,
              shape = RoundedCornerShape(14.dp),
              contentPadding = PaddingValues(horizontal = 12.dp),
              modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .testTag("about_whats_new_button"),
            ) {
              Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("ما الجديد", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }

            FilledTonalButton(
              onClick = {
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                  type = "text/plain"
                  putExtra(Intent.EXTRA_TEXT, AppLinks.buildShareAppText())
                }
                try {
                  context.startActivity(Intent.createChooser(shareIntent, "مشاركة تطبيق أذكاري"))
                  aboutShareError = false
                } catch (_: Exception) {
                  aboutShareError = true
                }
              },
              shape = RoundedCornerShape(14.dp),
              contentPadding = PaddingValues(horizontal = 12.dp),
              modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .testTag("about_share_app_button"),
            ) {
              Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("شارك التطبيق", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
          }

          if (aboutShareError) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
              text = "تعذر فتح قائمة المشاركة على هذا الجهاز.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.error,
            )
          }

          Spacer(modifier = Modifier.height(14.dp))
          HorizontalDivider(color = LocalAzkarColors.current.cardBorder)
          Spacer(modifier = Modifier.height(14.dp))

          Text(
            text = "تواصل مع المطوّر",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Spacer(modifier = Modifier.height(8.dp))

          Button(
            onClick = {
              val parsedUri = AppLinks.DEVELOPER_TELEGRAM_URL.toUri()
              if (parsedUri.scheme == "https" && parsedUri.host == "t.me") {
                val telegramIntent = Intent(Intent.ACTION_VIEW, parsedUri).apply {
                  addCategory(Intent.CATEGORY_BROWSABLE)
                }
                try {
                  context.startActivity(telegramIntent)
                  telegramOpenFailed = false
                } catch (_: Exception) {
                  telegramOpenFailed = true
                  telegramCopied = false
                }
              } else {
                telegramOpenFailed = true
                telegramCopied = false
              }
            },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
              .fillMaxWidth()
              .height(48.dp)
              .testTag("about_telegram_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.Send,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("راسلني على تليجرام")
          }

          Spacer(modifier = Modifier.height(8.dp))
          Text(
            text = "للإبلاغ عن خطأ في آية أو تفسير أو لاقتراح ميزة جديدة",
            style = MaterialTheme.typography.bodySmall,
            color = LocalAzkarColors.current.mutedText,
          )

          if (telegramOpenFailed) {
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = MaterialTheme.colorScheme.errorContainer,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Text(
                  text = if (telegramCopied) {
                    "تم نسخ رابط تليجرام إلى الحافظة."
                  } else {
                    "تعذر فتح تطبيق تليجرام أو المتصفح على هذا الجهاز."
                  },
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onErrorContainer,
                )
                OutlinedButton(
                  onClick = {
                    try {
                      clipboardManager.setText(AnnotatedString(AppLinks.DEVELOPER_TELEGRAM_URL))
                      telegramCopied = true
                    } catch (_: Exception) {
                    }
                  },
                  shape = RoundedCornerShape(12.dp),
                  modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("about_copy_telegram_button"),
                ) {
                  Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("نسخ الرابط")
                }
              }
            }
          }

          Spacer(modifier = Modifier.height(14.dp))
          HorizontalDivider(color = LocalAzkarColors.current.cardBorder)
          Spacer(modifier = Modifier.height(12.dp))

          SettingsSwitchRow(
            title = "التحقق التلقائي من التحديثات",
            subtitle = "يفحص وجود إصدار أحدث عند فتح التطبيق مرة يوميًا",
            checked = updateUiState.autoCheckEnabled,
            onCheckedChange = onToggleAutoUpdateCheck,
            testTag = "about_auto_update_switch",
          )
          Spacer(modifier = Modifier.height(8.dp))
          OutlinedButton(
            onClick = onCheckForUpdatesManually,
            enabled = !updateUiState.isCheckingManually,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
              .fillMaxWidth()
              .height(48.dp)
              .testTag("about_check_updates_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.SystemUpdate,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              if (updateUiState.isCheckingManually) "جارٍ التحقق…" else "التحقق من التحديثات",
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }

          val manualMsg = updateUiState.manualCheckMessage
          if (!manualMsg.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
              text = manualMsg,
              style = MaterialTheme.typography.bodySmall,
              color = when {
                updateUiState.manualCheckIsError -> MaterialTheme.colorScheme.error
                updateUiState.manualCheckFoundUpdate -> MaterialTheme.colorScheme.primary
                else -> LocalAzkarColors.current.mutedText
              },
              modifier = Modifier.testTag("about_check_updates_status"),
            )
            if (updateUiState.manualCheckFoundUpdate && updateUiState.latestKnownRelease != null) {
              Spacer(modifier = Modifier.height(6.dp))
              TextButton(
                onClick = onOpenUpdateDialog,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                  .height(48.dp)
                  .testTag("about_open_update_dialog_button"),
              ) {
                Text("عرض تفاصيل التحديث")
              }
            }
          }

          Spacer(modifier = Modifier.height(8.dp))
          Text(
            text = com.example.update.UpdateConfig.PRIVACY_NOTICE_AR,
            style = MaterialTheme.typography.bodySmall,
            color = LocalAzkarColors.current.mutedText,
            modifier = Modifier.testTag("about_update_privacy_notice"),
          )
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text = com.example.analytics.AnalyticsConfig.PRIVACY_NOTICE_AR,
            style = MaterialTheme.typography.bodySmall,
            color = LocalAzkarColors.current.mutedText,
            modifier = Modifier.testTag("about_anonymous_analytics_notice"),
          )
        }
      }

      var settingsSearchQuery by rememberSaveable { mutableStateOf("") }
      val normalizedQuery = settingsSearchQuery.trim()
      fun matches(vararg keywords: String): Boolean {
        if (normalizedQuery.isEmpty()) return true
        return keywords.any { it.contains(normalizedQuery, ignoreCase = true) }
      }
      val showAppearance = matches("المظهر", "الثيم", "السمة", "داكن", "فاتح", "خط", "حجم")
      val showNotifications = matches("الإشعارات", "إشعار", "تنبيه", "أذان", "صوت", "منبه")
      val showPrayer = matches("مواقيت", "الصلاة", "الموقع", "مدينة", "حساب", "مذهب", "تعديل")
      val showIqama = matches("الإقامة", "إقامة", "دقائق")
      val showBehavior = matches("المهام", "الختمة", "السلوك", "اهتزاز", "نقر", "انتقال تلقائي", "الفضل", "هجري")
      val showAudio = matches("القرآن", "الصوت", "المحمّل", "تنزيل", "حذف", "ذاكرة")
      val showAmbient = matches("خلفية", "استماع", "هادئ", "ملء الشاشة", "قرآن")
      val showData = matches("البيانات", "نسخ", "احتياطي", "استعادة", "تصفير", "السبحة", "حذف")
      val showPrivacy = matches("الخصوصية", "إحصاءات", "احصاءات", "مجهول", "مشاركة", "بيانات", "عدد المستخدمين")
      val showAbout = matches("حول", "التطبيق", "إصدار", "تحديث", "تحديثات", "سياسة", "مشاركة", "تواصل")
      val anyMatch = showAppearance || showNotifications || showPrayer || showIqama ||
        showBehavior || showAudio || showAmbient || showData || showPrivacy || showAbout

      LazyColumn(
        state = listState,
        modifier = Modifier
          .fillMaxSize()
          .widthIn(max = contentMaxWidth),
        contentPadding = PaddingValues(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        item(key = "settings_header", contentType = "header") {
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
                text = "الملف",
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White,
              )
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                text = "الإعدادات والتخصيص والنسخ الاحتياطي",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.88f),
              )
            }
          }
        }

        if (!integrityWarning.isNullOrBlank()) {
          item(key = "settings_integrity_banner") {
            SecurityIntegrityBanner(
              warningMessage = integrityWarning,
              modifier = Modifier.padding(horizontal = 16.dp),
            )
          }
        }

        item(key = "settings_search_bar", contentType = "search") {
          OutlinedTextField(
            value = settingsSearchQuery,
            onValueChange = { settingsSearchQuery = it },
            placeholder = { Text("ابحث في الإعدادات...") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
              if (settingsSearchQuery.isNotEmpty()) {
                androidx.compose.material3.IconButton(
                  onClick = { settingsSearchQuery = "" },
                  modifier = Modifier.size(48.dp),
                ) {
                  Icon(Icons.Rounded.Close, contentDescription = "مسح البحث")
                }
              }
            },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 16.dp)
              .testTag("settings_search_input"),
          )
        }

        if (!anyMatch) {
          item(key = "settings_no_results") {
            Text(
              text = "لا توجد إعدادات مطابقة لـ «$normalizedQuery»",
              style = MaterialTheme.typography.bodyMedium,
              color = LocalAzkarColors.current.mutedText,
              textAlign = TextAlign.Center,
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 20.dp),
            )
          }
        } else if (isTwoColumn && normalizedQuery.isEmpty()) {
          item(key = "settings_row_top", contentType = "settings_row") {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
              horizontalArrangement = Arrangement.spacedBy(14.dp),
              verticalAlignment = Alignment.Top,
            ) {
              appearanceSection(Modifier.weight(1f))
              behaviorSection(Modifier.weight(1f))
            }
          }
          item(key = "settings_row_mid", contentType = "settings_row") {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
              horizontalArrangement = Arrangement.spacedBy(14.dp),
              verticalAlignment = Alignment.Top,
            ) {
              notificationsSection(Modifier.weight(1f))
              Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(14.dp),
              ) {
                prayerSection(Modifier.fillMaxWidth())
                iqamaSection(Modifier.fillMaxWidth())
              }
            }
          }
          item(key = "settings_row_bottom", contentType = "settings_row") {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
              horizontalArrangement = Arrangement.spacedBy(14.dp),
              verticalAlignment = Alignment.Top,
            ) {
              Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(14.dp),
              ) {
                downloadedAudioSection(Modifier.fillMaxWidth())
                ambientBackgroundSection(Modifier.fillMaxWidth())
                privacySection(Modifier.fillMaxWidth())
                aboutSection(Modifier.fillMaxWidth())
              }
              dataSection(Modifier.weight(1f))
            }
          }
        } else {
          if (showAppearance) {
            item(key = "settings_group_appearance") {
              SettingsGroupHeader("المظهر والثيمات", Icons.Rounded.Palette)
            }
            item(key = "settings_appearance", contentType = "settings_appearance") {
              appearanceSection(Modifier.padding(horizontal = 16.dp))
            }
          }
          if (showNotifications || showPrayer || showIqama) {
            item(key = "settings_group_notifications") {
              SettingsGroupHeader("الإشعارات والمواقيت", Icons.Rounded.NotificationsActive)
            }
            if (showNotifications) {
              item(key = "settings_notifications", contentType = "settings_notifications") {
                notificationsSection(Modifier.padding(horizontal = 16.dp))
              }
            }
            if (showPrayer) {
              item(key = "settings_prayer", contentType = "settings_prayer") {
                prayerSection(Modifier.padding(horizontal = 16.dp))
              }
            }
            if (showIqama) {
              item(key = "settings_iqama", contentType = "settings_iqama") {
                iqamaSection(Modifier.padding(horizontal = 16.dp))
              }
            }
          }
          if (showAudio || showAmbient) {
            item(key = "settings_group_quran_audio") {
              SettingsGroupHeader("القرآن والصوت", Icons.Rounded.Wallpaper)
            }
            if (showAudio) {
              item(key = "settings_downloaded_audio", contentType = "settings_downloaded_audio") {
                downloadedAudioSection(Modifier.padding(horizontal = 16.dp))
              }
            }
            if (showAmbient) {
              item(key = "settings_ambient_background", contentType = "settings_ambient_background") {
                ambientBackgroundSection(Modifier.padding(horizontal = 16.dp))
              }
            }
          }
          if (showBehavior) {
            item(key = "settings_group_tasks_khatmah") {
              SettingsGroupHeader("المهام والختمة", Icons.Rounded.Tune)
            }
            item(key = "settings_behavior", contentType = "settings_behavior") {
              behaviorSection(Modifier.padding(horizontal = 16.dp))
            }
          }
          if (showData) {
            item(key = "settings_group_data") {
              SettingsGroupHeader("البيانات والنسخ الاحتياطي", Icons.Rounded.Storage)
            }
            item(key = "settings_data", contentType = "settings_data") {
              dataSection(Modifier.padding(horizontal = 16.dp))
            }
          }
          if (showPrivacy) {
            item(key = "settings_group_privacy") {
              SettingsGroupHeader("الخصوصية", Icons.Rounded.Lock)
            }
            item(key = "settings_privacy", contentType = "settings_privacy") {
              privacySection(Modifier.padding(horizontal = 16.dp))
            }
          }
          if (showAbout) {
            item(key = "settings_group_about") {
              SettingsGroupHeader("حول التطبيق", Icons.Rounded.Info)
            }
            item(key = "settings_about", contentType = "settings_about") {
              aboutSection(Modifier.padding(horizontal = 16.dp))
            }
          }
        }
      }
    }
  }

@Composable
private fun SettingsGroupHeader(title: String, icon: ImageVector) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(start = 20.dp, end = 20.dp, top = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.primary,
      modifier = Modifier.size(18.dp),
    )
    Text(
      text = title,
      style = MaterialTheme.typography.titleSmall,
      fontWeight = FontWeight.Bold,
      color = MaterialTheme.colorScheme.primary,
    )
  }
}

@Composable
private fun SettingsSectionCard(
  title: String,
  icon: ImageVector,
  modifier: Modifier = Modifier,
  content: @Composable () -> Unit,
) {
  Card(
    shape = MaterialTheme.shapes.large,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, LocalAzkarColors.current.cardBorder),
    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    modifier = modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(16.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = LocalAzkarColors.current.softPrimaryContainer,
          modifier = Modifier.size(36.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = icon,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(20.dp),
            )
          }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text(
          text = title,
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )
      }
      Spacer(modifier = Modifier.height(14.dp))
      content()
    }
  }
}

@Composable
private fun SettingsSwitchRow(
  title: String,
  subtitle: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  testTag: String,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clickable { onCheckedChange(!checked) }
      .padding(vertical = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = LocalAzkarColors.current.mutedText,
      )
    }
    Spacer(modifier = Modifier.width(12.dp))
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      modifier = Modifier.testTag(testTag),
    )
  }
}

@Composable
private fun InfoLine(label: String, value: String) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.Top,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodyMedium,
      color = LocalAzkarColors.current.mutedText,
    )
    Spacer(modifier = Modifier.width(16.dp))
    Text(
      text = value,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurface,
      textAlign = TextAlign.End,
      modifier = Modifier.weight(1f),
    )
  }
}

@Composable
private fun SettingsPermissionEnableCard(
  title: String,
  description: String,
  onEnable: () -> Unit,
  testTag: String,
) {
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onErrorContainer,
      )
      Text(
        text = description,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onErrorContainer,
      )
      Button(
        onClick = onEnable,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
          .fillMaxWidth()
          .height(48.dp)
          .testTag(testTag),
      ) {
        Text("تفعيل")
      }
    }
  }
}
