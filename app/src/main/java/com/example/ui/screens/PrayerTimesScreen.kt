package com.example.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.LocationCity
import androidx.compose.material.icons.rounded.LocationOff
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.AllPrayerCities
import com.example.model.AppSettings
import com.example.model.GpsUiStatus
import com.example.model.NextPrayerCountdown
import com.example.model.PrayerCity
import com.example.model.PrayerCountry
import com.example.model.PrayerId
import com.example.model.PrayerSchedule
import com.example.model.PrayerSettings
import com.example.model.PrayerTimeEntry
import com.example.model.citiesForCountry
import com.example.ui.components.ArabesqueHeaderBackground
import com.example.ui.theme.LocalAzkarColors
import com.example.util.AdhanCalculator
import com.example.util.AfterPrayerCycleHelper
import com.example.util.ArabicDateFormatter
import com.example.viewmodel.normalizeArabicForSearch
import java.util.Calendar
import java.util.Locale
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrayerTimesScreen(
  schedule: PrayerSchedule,
  prayerSettings: PrayerSettings,
  appSettings: AppSettings,
  gpsStatus: GpsUiStatus,
  onSelectCountry: (PrayerCountry) -> Unit,
  onSelectCity: (String) -> Unit,
  onEnableGpsMode: () -> Unit,
  onRetryGps: () -> Unit,
  onRequestLocationPermission: () -> Unit,
  onCheckDateRollover: () -> Unit,
  onBack: (() -> Unit)? = null,
  initialScroll: com.example.viewmodel.ListScrollPosition = com.example.viewmodel.ListScrollPosition(),
  onSaveScroll: (Int, Int) -> Unit = { _, _ -> },
  modifier: Modifier = Modifier,
) {
  if (onBack != null) {
    BackHandler(onBack = onBack)
  }
  val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
  val context = LocalContext.current

  var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
  var showLocationSheet by rememberSaveable { mutableStateOf(false) }

  val resolvedTimeZone = remember(
    prayerSettings.useGpsLocation,
    prayerSettings.hasGpsCoordinates,
    prayerSettings.gpsLatitude,
    prayerSettings.gpsLongitude,
    prayerSettings.selectedCountry,
  ) { prayerSettings.resolvedTimeZone() }

  val nextMidnightMillis = remember(schedule.dateKey, resolvedTimeZone) {
    Calendar.getInstance(resolvedTimeZone).apply {
      add(Calendar.DAY_OF_MONTH, 1)
      set(Calendar.HOUR_OF_DAY, 0)
      set(Calendar.MINUTE, 0)
      set(Calendar.SECOND, 0)
      set(Calendar.MILLISECOND, 0)
    }.timeInMillis
  }

  LaunchedEffect(schedule.dateKey, resolvedTimeZone) {
    while (true) {
      val current = System.currentTimeMillis()
      nowMillis = current
      if (current >= nextMidnightMillis) {
        onCheckDateRollover()
      }
      val millisToNextSecond = 1000L - (current % 1000L)
      delay(millisToNextSecond.coerceIn(100L, 1000L))
    }
  }

  val countdown = remember(schedule, nowMillis / 1000L) {
    AdhanCalculator.computeNextPrayer(schedule, nowMillis)
  }
  val isFriday = remember(schedule.dateKey, resolvedTimeZone) {
    AfterPrayerCycleHelper.isFridayDateKey(schedule.dateKey, resolvedTimeZone)
  }
  val gregorianDate = remember(schedule.dateKey) { ArabicDateFormatter.formatGregorianArabic() }
  val hijriDate = remember(schedule.dateKey) { ArabicDateFormatter.formatHijriArabic() }

  val showGpsFallbackCard = prayerSettings.useGpsLocation && (
    gpsStatus == GpsUiStatus.PERMISSION_DENIED ||
      gpsStatus == GpsUiStatus.GPS_DISABLED ||
      gpsStatus == GpsUiStatus.UNAVAILABLE
    )

  if (showLocationSheet) {
    LocationPickerBottomSheet(
      prayerSettings = prayerSettings,
      gpsStatus = gpsStatus,
      onUseGps = {
        onEnableGpsMode()
        showLocationSheet = false
      },
      onSelectCountry = onSelectCountry,
      onSelectCity = { cityId ->
        onSelectCity(cityId)
        showLocationSheet = false
      },
      onDismiss = { showLocationSheet = false },
    )
  }

  val listState = rememberLazyListState(
    initialFirstVisibleItemIndex = initialScroll.firstVisibleItemIndex,
    initialFirstVisibleItemScrollOffset = initialScroll.firstVisibleItemScrollOffset,
  )
  LaunchedEffect(listState, schedule.entries.isNotEmpty()) {
    if (schedule.entries.isEmpty()) return@LaunchedEffect
    androidx.compose.runtime.snapshotFlow {
      listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
    }
      .collect { (index, offset) -> onSaveScroll(index, offset) }
  }

  BoxWithConstraints(
    modifier = modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background)
      .navigationBarsPadding(),
    contentAlignment = Alignment.TopCenter,
  ) {
    val isWidePane = maxWidth >= 740.dp
    val contentMaxWidth = if (isWidePane) 1080.dp else 680.dp

    Column(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = contentMaxWidth),
    ) {
      // Header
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
              top = statusBarTop + 16.dp,
              bottom = 18.dp,
              start = 20.dp,
              end = 20.dp,
            ),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            if (onBack != null) {
              Surface(
                onClick = onBack,
                shape = CircleShape,
                color = Color.White.copy(alpha = 0.16f),
                modifier = Modifier
                  .size(48.dp)
                  .testTag("prayer_back_button"),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "رجوع",
                    tint = Color.White,
                  )
                }
              }
              Spacer(modifier = Modifier.width(10.dp))
            }

            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "مواعيد الصلاة",
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White,
              )
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                text = gregorianDate,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.9f),
              )
              if (appSettings.showHijriDate && hijriDate.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                  text = hijriDate,
                  style = MaterialTheme.typography.bodySmall,
                  color = LocalAzkarColors.current.accent,
                  fontWeight = FontWeight.SemiBold,
                )
              }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Surface(
              onClick = { showLocationSheet = true },
              shape = RoundedCornerShape(14.dp),
              color = Color.White.copy(alpha = 0.16f),
              modifier = Modifier
                .widthIn(max = 200.dp)
                .testTag("prayer_location_button"),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Icon(
                  imageVector = if (prayerSettings.isUsingSavedGps()) {
                    Icons.Rounded.GpsFixed
                  } else {
                    Icons.Rounded.LocationOn
                  },
                  contentDescription = "تغيير الموقع",
                  tint = LocalAzkarColors.current.accent,
                  modifier = Modifier.size(18.dp),
                )
                Text(
                  text = prayerSettings.resolvedLocationTitle(),
                  style = MaterialTheme.typography.labelLarge,
                  color = Color.White,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.weight(1f, fill = false),
                )
                Icon(
                  imageVector = Icons.Rounded.KeyboardArrowDown,
                  contentDescription = null,
                  tint = Color.White.copy(alpha = 0.85f),
                  modifier = Modifier.size(18.dp),
                )
              }
            }
          }
        }
      }

      val onOpenDeviceLocationSettings: () -> Unit = {
        try {
          context.startActivity(
            Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
          )
        } catch (_: Exception) {
          // Device settings unavailable
        }
      }

      if (isWidePane) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .weight(1f)
            .padding(horizontal = 16.dp, vertical = 14.dp),
          horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
          Column(
            modifier = Modifier
              .weight(0.45f)
              .fillMaxHeight()
              .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            if (showGpsFallbackCard) {
              GpsStatusFallbackCard(
                gpsStatus = gpsStatus,
                prayerSettings = prayerSettings,
                onRetry = {
                  if (gpsStatus == GpsUiStatus.PERMISSION_DENIED) {
                    onRequestLocationPermission()
                  } else {
                    onRetryGps()
                  }
                },
                onOpenDeviceLocationSettings = onOpenDeviceLocationSettings,
                onOpenCities = { showLocationSheet = true },
              )
            }
            NextPrayerHeroCard(
              countdown = countdown,
              isFriday = isFriday,
              prayerSettings = prayerSettings,
              gpsStatus = gpsStatus,
              onOpenLocation = { showLocationSheet = true },
              onRefreshGps = {
                if (gpsStatus == GpsUiStatus.PERMISSION_DENIED) {
                  onRequestLocationPermission()
                } else {
                  onEnableGpsMode()
                }
              },
            )
          }

          LazyColumn(
            state = listState,
            modifier = Modifier
              .weight(0.55f)
              .fillMaxHeight(),
            contentPadding = PaddingValues(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            items(
              items = schedule.entries,
              key = { it.prayerId.id },
              contentType = { "prayer_row" },
            ) { entry ->
              val isIqamaActive = countdown.isIqamaCountdown && countdown.nextPrayerId == entry.prayerId
              val isNext = !countdown.isTomorrow && countdown.nextPrayerId == entry.prayerId
              val isPassed = entry.timeMillis <= nowMillis
              PrayerTimeRowCard(
                entry = entry,
                isFriday = isFriday,
                isNext = isNext,
                isIqamaActive = isIqamaActive,
                isPassed = isPassed,
              )
            }
          }
        }
      } else {
        LazyColumn(
          state = listState,
          modifier = Modifier
            .fillMaxWidth()
            .weight(1f),
          contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          if (showGpsFallbackCard) {
            item(key = "gps_fallback_banner", contentType = "gps_banner") {
              GpsStatusFallbackCard(
                gpsStatus = gpsStatus,
                prayerSettings = prayerSettings,
                onRetry = {
                  if (gpsStatus == GpsUiStatus.PERMISSION_DENIED) {
                    onRequestLocationPermission()
                  } else {
                    onRetryGps()
                  }
                },
                onOpenDeviceLocationSettings = onOpenDeviceLocationSettings,
                onOpenCities = { showLocationSheet = true },
              )
            }
          }

          item(key = "prayer_countdown_hero", contentType = "countdown_hero") {
            NextPrayerHeroCard(
              countdown = countdown,
              isFriday = isFriday,
              prayerSettings = prayerSettings,
              gpsStatus = gpsStatus,
              onOpenLocation = { showLocationSheet = true },
              onRefreshGps = {
                if (gpsStatus == GpsUiStatus.PERMISSION_DENIED) {
                  onRequestLocationPermission()
                } else {
                  onEnableGpsMode()
                }
              },
            )
            Spacer(modifier = Modifier.height(4.dp))
          }

          items(
            items = schedule.entries,
            key = { it.prayerId.id },
            contentType = { "prayer_row" },
          ) { entry ->
            val isIqamaActive = countdown.isIqamaCountdown && countdown.nextPrayerId == entry.prayerId
            val isNext = !countdown.isTomorrow && countdown.nextPrayerId == entry.prayerId
            val isPassed = entry.timeMillis <= nowMillis
            PrayerTimeRowCard(
              entry = entry,
              isFriday = isFriday,
              isNext = isNext,
              isIqamaActive = isIqamaActive,
              isPassed = isPassed,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun GpsStatusFallbackCard(
  gpsStatus: GpsUiStatus,
  prayerSettings: PrayerSettings,
  onRetry: () -> Unit,
  onOpenDeviceLocationSettings: () -> Unit,
  onOpenCities: () -> Unit,
) {
  val hasCachedGps = prayerSettings.isUsingSavedGps()
  val title = when (gpsStatus) {
    GpsUiStatus.PERMISSION_DENIED -> "إذن الموقع غير ممنوح"
    GpsUiStatus.GPS_DISABLED -> "خدمة الموقع (GPS) مغلقة"
    else -> "تعذر تحديد الموقع الحالي"
  }
  val body = when (gpsStatus) {
    GpsUiStatus.PERMISSION_DENIED -> if (hasCachedGps) {
      "يتم العرض بناءً على آخر موقع محفوظ (${prayerSettings.resolvedLocationTitle()}). يمكنك إعادة المحاولة أو اختيار مدينة."
    } else {
      "لم يُمنح إذن الموقع التقريبي. اضغط إعادة المحاولة لمنح الإذن أو اختر مدينتك من القائمة."
    }

    GpsUiStatus.GPS_DISABLED -> if (hasCachedGps) {
      "الموقع مغلق على الجهاز؛ يتم العرض حسب آخر موقع محفوظ (${prayerSettings.resolvedLocationTitle()})."
    } else {
      "يرجى تفعيل خدمة الموقع على الجهاز ثم الضغط على إعادة المحاولة، أو اختيار مدينتك من القائمة."
    }

    else -> if (hasCachedGps) {
      "تعذر التقاط إشارة موقع جديدة الآن؛ يتم العرض حسب آخر موقع محفوظ (${prayerSettings.resolvedLocationTitle()})."
    } else {
      "تعذر الحصول على إشارة موقع حالياً. يمكنك إعادة المحاولة أو اختيار مدينة من القائمة."
    }
  }

  Card(
    shape = MaterialTheme.shapes.large,
    colors = CardDefaults.cardColors(
      containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
    ),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("gps_fallback_banner"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Surface(
          shape = CircleShape,
          color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
          modifier = Modifier.size(36.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Rounded.LocationOff,
              contentDescription = title,
              tint = MaterialTheme.colorScheme.error,
              modifier = Modifier.size(20.dp),
            )
          }
        }

        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Spacer(modifier = Modifier.height(2.dp))
          Text(
            text = body,
            style = MaterialTheme.typography.bodySmall,
            color = LocalAzkarColors.current.mutedText,
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Button(
          onClick = onRetry,
          shape = RoundedCornerShape(12.dp),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
          modifier = Modifier
            .weight(1f)
            .height(48.dp)
            .testTag("retry_gps_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Refresh,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = "إعادة المحاولة",
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        OutlinedButton(
          onClick = onOpenCities,
          shape = RoundedCornerShape(12.dp),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
          modifier = Modifier
            .weight(1f)
            .height(48.dp)
            .testTag("fallback_cities_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.LocationCity,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = "قائمة المدن",
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      if (gpsStatus == GpsUiStatus.GPS_DISABLED) {
        TextButton(
          onClick = onOpenDeviceLocationSettings,
          modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("open_location_settings_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Settings,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text("فتح إعدادات الموقع في الجهاز")
        }
      }
    }
  }
}

@Composable
private fun NextPrayerHeroCard(
  countdown: NextPrayerCountdown,
  isFriday: Boolean,
  prayerSettings: PrayerSettings,
  gpsStatus: GpsUiStatus,
  onOpenLocation: () -> Unit,
  onRefreshGps: () -> Unit,
) {
  val primary = MaterialTheme.colorScheme.primary
  val accent = LocalAzkarColors.current.accent
  val prayerDisplayName = displayPrayerName(
    prayerId = countdown.nextPrayerId,
    isFriday = isFriday && !countdown.isTomorrow,
  )

  Card(
    shape = MaterialTheme.shapes.large,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.2.dp, primary.copy(alpha = 0.35f)),
    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(18.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = if (countdown.isIqamaCountdown) {
            accent.copy(alpha = 0.16f)
          } else {
            LocalAzkarColors.current.softPrimaryContainer
          },
        ) {
          Text(
            text = when {
              countdown.isIqamaCountdown -> "موعد الإقامة"
              countdown.nextPrayerId == PrayerId.SUNRISE -> "موعد الشروق القادم"
              countdown.isTomorrow -> "الصلاة القادمة (غداً)"
              else -> "الصلاة القادمة"
            },
            style = MaterialTheme.typography.labelLarge,
            color = if (countdown.isIqamaCountdown) accent else primary,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
          )
        }

        Text(
          text = if (countdown.isIqamaCountdown) {
            "الإقامة ${countdown.nextPrayerTimeFormatted}"
          } else {
            countdown.nextPrayerTimeFormatted
          },
          style = MaterialTheme.typography.titleMedium,
          color = accent,
          fontWeight = FontWeight.Bold,
        )
      }

      Spacer(modifier = Modifier.height(14.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = prayerDisplayName,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Bold,
          )
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            text = when {
              countdown.isIqamaCountdown -> "متبقي حتى إقامة الصلاة"
              countdown.nextPrayerId == PrayerId.SUNRISE -> "متبقي حتى الشروق"
              else -> "متبقي حتى الأذان"
            },
            style = MaterialTheme.typography.bodySmall,
            color = LocalAzkarColors.current.mutedText,
          )
        }

        Spacer(modifier = Modifier.width(8.dp))

        Surface(
          shape = RoundedCornerShape(16.dp),
          color = primary.copy(alpha = 0.1f),
        ) {
          Text(
            text = if (countdown.isIqamaCountdown) {
              "الإقامة بعد ${AdhanCalculator.formatIqamaCountdown(countdown.remainingMillis)}"
            } else {
              AdhanCalculator.formatCountdown(countdown.remainingMillis)
            },
            style = TextStyle(
              fontSize = if (countdown.isIqamaCountdown) 19.sp else 26.sp,
              fontWeight = FontWeight.Bold,
              fontFeatureSettings = "tnum",
            ),
            maxLines = 1,
            color = primary,
            modifier = Modifier
              .padding(horizontal = 14.dp, vertical = 10.dp)
              .testTag("prayer_countdown_text"),
          )
        }
      }

      Spacer(modifier = Modifier.height(14.dp))
      HorizontalDivider(color = LocalAzkarColors.current.cardBorder)
      Spacer(modifier = Modifier.height(12.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = prayerSettings.calculationMethod.labelAr,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Spacer(modifier = Modifier.height(2.dp))
          val latStr = String.format(Locale.US, "%.4f", prayerSettings.resolvedLatitude())
          val lonStr = String.format(Locale.US, "%.4f", prayerSettings.resolvedLongitude())
          val modeLabel = when {
            prayerSettings.isUsingSavedGps() && gpsStatus == GpsUiStatus.LOADING -> "جارٍ التحديث..."
            prayerSettings.isUsingSavedGps() -> "GPS"
            else -> "مدينة"
          }
          Surface(
            onClick = onOpenLocation,
            color = Color.Transparent,
            shape = RoundedCornerShape(8.dp),
          ) {
            Text(
              text = "$modeLabel: ${prayerSettings.resolvedLocationTitle()} ($latStr, $lonStr)",
              style = MaterialTheme.typography.bodySmall,
              color = LocalAzkarColors.current.mutedText,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.padding(vertical = 4.dp),
            )
          }
        }

        Spacer(modifier = Modifier.width(8.dp))

        FilledTonalIconButton(
          onClick = onRefreshGps,
          enabled = gpsStatus != GpsUiStatus.LOADING,
          modifier = Modifier
            .size(48.dp)
            .testTag("refresh_gps_icon_button"),
        ) {
          if (gpsStatus == GpsUiStatus.LOADING) {
            CircularProgressIndicator(
              modifier = Modifier.size(20.dp),
              strokeWidth = 2.2.dp,
            )
          } else {
            Icon(
              imageVector = Icons.Rounded.MyLocation,
              contentDescription = "تحديث الموقع عبر GPS",
            )
          }
        }
      }
    }
  }
}

@Composable
private fun PrayerTimeRowCard(
  entry: PrayerTimeEntry,
  isFriday: Boolean,
  isNext: Boolean,
  isIqamaActive: Boolean,
  isPassed: Boolean,
) {
  val primary = MaterialTheme.colorScheme.primary
  val accent = LocalAzkarColors.current.accent
  val prayerLabel = displayPrayerName(entry.prayerId, isFriday)

  Card(
    shape = MaterialTheme.shapes.large,
    colors = CardDefaults.cardColors(
      containerColor = if (isNext) {
        LocalAzkarColors.current.softPrimaryContainer
      } else {
        MaterialTheme.colorScheme.surface
      },
    ),
    border = BorderStroke(
      width = if (isNext) 1.6.dp else 1.dp,
      color = if (isNext) primary.copy(alpha = 0.6f) else LocalAzkarColors.current.cardBorder,
    ),
    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("prayer_row_${entry.prayerId.id}"),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 14.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (isNext) {
          primary
        } else if (isPassed) {
          MaterialTheme.colorScheme.surfaceVariant
        } else {
          LocalAzkarColors.current.softPrimaryContainer
        },
        modifier = Modifier.size(42.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = prayerIcon(entry.prayerId),
            contentDescription = prayerLabel,
            tint = if (isNext) {
              MaterialTheme.colorScheme.onPrimary
            } else if (isPassed) {
              LocalAzkarColors.current.mutedText
            } else {
              primary
            },
            modifier = Modifier.size(21.dp),
          )
        }
      }

      Spacer(modifier = Modifier.width(12.dp))

      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Text(
          text = prayerLabel,
          style = MaterialTheme.typography.titleMedium,
          color = if (isPassed && !isNext) {
            LocalAzkarColors.current.mutedText
          } else {
            MaterialTheme.colorScheme.onSurface
          },
          fontWeight = if (isNext) FontWeight.Bold else FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        if (isIqamaActive) {
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = accent.copy(alpha = 0.16f),
          ) {
            Text(
              text = "الإقامة الآن",
              style = MaterialTheme.typography.labelSmall,
              color = accent,
              fontWeight = FontWeight.Bold,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            )
          }
        } else if (isNext) {
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = primary.copy(alpha = 0.16f),
          ) {
            Text(
              text = "القادم",
              style = MaterialTheme.typography.labelSmall,
              color = primary,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            )
          }
        }
      }

      Spacer(modifier = Modifier.width(8.dp))

      if (entry.iqamaFormattedTime != null) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Column(horizontalAlignment = Alignment.End) {
            Text(
              text = "الأذان",
              style = MaterialTheme.typography.labelSmall,
              color = LocalAzkarColors.current.mutedText,
            )
            Text(
              text = entry.formattedTime,
              style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              softWrap = false,
              color = if (isNext && !isIqamaActive) {
                primary
              } else if (isPassed && !isNext) {
                LocalAzkarColors.current.mutedText
              } else {
                MaterialTheme.colorScheme.onSurface
              },
            )
          }

          Column(horizontalAlignment = Alignment.End) {
            Text(
              text = "الإقامة",
              style = MaterialTheme.typography.labelSmall,
              color = if (isIqamaActive) accent else LocalAzkarColors.current.mutedText,
            )
            Text(
              text = entry.iqamaFormattedTime,
              style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
              fontWeight = FontWeight.SemiBold,
              maxLines = 1,
              softWrap = false,
              color = when {
                isIqamaActive -> primary
                isNext -> primary
                isPassed -> LocalAzkarColors.current.mutedText
                else -> MaterialTheme.colorScheme.onSurfaceVariant
              },
            )
          }
        }
      } else {
        Text(
          text = entry.formattedTime,
          style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          softWrap = false,
          color = if (isNext) {
            primary
          } else if (isPassed) {
            LocalAzkarColors.current.mutedText
          } else {
            MaterialTheme.colorScheme.onSurface
          },
        )
      }
    }
  }
}

private fun displayPrayerName(prayerId: PrayerId, isFriday: Boolean): String =
  if (prayerId == PrayerId.DHUHR && isFriday) "الجمعة" else prayerId.labelAr

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LocationPickerBottomSheet(
  prayerSettings: PrayerSettings,
  gpsStatus: GpsUiStatus,
  onUseGps: () -> Unit,
  onSelectCountry: (PrayerCountry) -> Unit,
  onSelectCity: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surface,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 18.dp)
        .padding(bottom = 24.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "تحديد الموقع",
          style = MaterialTheme.typography.titleLarge,
          color = MaterialTheme.colorScheme.onSurface,
        )
        TextButton(onClick = onDismiss) {
          Text("إغلاق")
        }
      }

      Spacer(modifier = Modifier.height(8.dp))

      Surface(
        onClick = onUseGps,
        shape = RoundedCornerShape(14.dp),
        color = if (prayerSettings.useGpsLocation) {
          LocalAzkarColors.current.softPrimaryContainer
        } else {
          MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        },
        border = BorderStroke(
          width = if (prayerSettings.useGpsLocation) 1.4.dp else 1.dp,
          color = if (prayerSettings.useGpsLocation) {
            MaterialTheme.colorScheme.primary
          } else {
            LocalAzkarColors.current.cardBorder
          },
        ),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("picker_use_gps_button"),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = Icons.Rounded.MyLocation,
            contentDescription = "تحديد تلقائي عبر GPS",
            tint = MaterialTheme.colorScheme.primary,
          )
          Spacer(modifier = Modifier.width(12.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "تحديد تلقائي بالموقع الجغرافي (GPS)",
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onSurface,
            )
            val subtitle = when {
              gpsStatus == GpsUiStatus.LOADING -> "جارٍ الحصول على الموقع..."
              prayerSettings.hasGpsCoordinates -> {
                val nearest = prayerSettings.nearestCityFromGps()
                val latStr = String.format(Locale.US, "%.4f", prayerSettings.gpsLatitude)
                val lonStr = String.format(Locale.US, "%.4f", prayerSettings.gpsLongitude)
                if (nearest != null && nearest.distanceKm <= 250.0) {
                  "آخر موقع: بالقرب من ${nearest.city.nameAr} ($latStr, $lonStr)"
                } else {
                  "آخر موقع محفوظ: ($latStr, $lonStr)"
                }
              }
              else -> "يحدد دولتك وطريقة الحساب تلقائياً"
            }
            Text(
              text = subtitle,
              style = MaterialTheme.typography.bodySmall,
              color = LocalAzkarColors.current.mutedText,
            )
          }
          if (prayerSettings.useGpsLocation) {
            Icon(
              imageVector = Icons.Rounded.Check,
              contentDescription = "مفعّل",
              tint = MaterialTheme.colorScheme.primary,
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(12.dp))
      HorizontalDivider(color = LocalAzkarColors.current.cardBorder)
      Spacer(modifier = Modifier.height(10.dp))

      Text(
        text = "أو اختر الدولة والمدينة يدوياً",
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Spacer(modifier = Modifier.height(8.dp))

      CountryCityPickerSection(
        initialCountry = prayerSettings.selectedCountry,
        selectedCityId = if (!prayerSettings.useGpsLocation) prayerSettings.resolvedCity().id else null,
        onSelectCountry = onSelectCountry,
        onSelectCity = onSelectCity,
        listModifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 280.dp),
      )
    }
  }
}

@Composable
fun CountryCityPickerSection(
  initialCountry: PrayerCountry,
  selectedCityId: String?,
  onSelectCountry: (PrayerCountry) -> Unit,
  onSelectCity: (String) -> Unit,
  modifier: Modifier = Modifier,
  listModifier: Modifier = Modifier
    .fillMaxWidth()
    .heightIn(max = 280.dp),
) {
  var browsingCountry by rememberSaveable(initialCountry) { mutableStateOf(initialCountry) }
  var citySearch by rememberSaveable { mutableStateOf("") }

  val filteredCities = remember(citySearch, browsingCountry) {
    val q = normalizeArabicForSearch(citySearch)
    if (q.isEmpty()) {
      citiesForCountry(browsingCountry)
    } else {
      AllPrayerCities.filter {
        val matchesCountry = it.country == browsingCountry
        val matchesText =
          normalizeArabicForSearch("${it.nameAr} ${it.regionAr} ${it.country.nameAr}").contains(q)
        matchesCountry && matchesText
      }
    }
  }

  Column(modifier = modifier.fillMaxWidth()) {
    LazyRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      items(
        items = PrayerCountry.entries,
        key = { it.id },
      ) { country ->
        val selected = browsingCountry == country
        FilterChip(
          selected = selected,
          onClick = {
            browsingCountry = country
            citySearch = ""
            onSelectCountry(country)
          },
          label = { Text(country.nameAr, maxLines = 1) },
          colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
            selectedLabelColor = MaterialTheme.colorScheme.primary,
          ),
          modifier = Modifier.testTag("country_chip_${country.id}"),
        )
      }
    }

    Spacer(modifier = Modifier.height(4.dp))
    Text(
      text = "طريقة الحساب الافتراضية لـ ${browsingCountry.nameAr}: ${browsingCountry.defaultMethod.labelAr}",
      style = MaterialTheme.typography.bodySmall,
      color = LocalAzkarColors.current.mutedText,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )

    Spacer(modifier = Modifier.height(10.dp))

    OutlinedTextField(
      value = citySearch,
      onValueChange = { citySearch = it },
      singleLine = true,
      keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
      shape = RoundedCornerShape(14.dp),
      placeholder = { Text("ابحث عن مدينة في ${browsingCountry.nameAr}...") },
      leadingIcon = {
        Icon(Icons.Rounded.Search, contentDescription = "بحث")
      },
      trailingIcon = {
        if (citySearch.isNotEmpty()) {
          IconButton(onClick = { citySearch = "" }) {
            Icon(Icons.Rounded.Close, contentDescription = "مسح")
          }
        }
      },
      modifier = Modifier
        .fillMaxWidth()
        .testTag("city_search_input"),
    )

    Spacer(modifier = Modifier.height(10.dp))

    LazyColumn(
      modifier = listModifier,
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      if (filteredCities.isEmpty()) {
        item(key = "empty_city_search") {
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .padding(vertical = 20.dp),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = "لا توجد مدينة مطابقة لبحثك",
              style = MaterialTheme.typography.bodyMedium,
              color = LocalAzkarColors.current.mutedText,
            )
          }
        }
      } else {
        items(
          items = filteredCities,
          key = { it.id },
          contentType = { "city_item" },
        ) { city ->
          val isSelected = selectedCityId != null && selectedCityId == city.id
          CityPickerRow(
            city = city,
            isSelected = isSelected,
            onClick = { onSelectCity(city.id) },
          )
        }
      }
    }
  }
}

@Composable
private fun CityPickerRow(
  city: PrayerCity,
  isSelected: Boolean,
  onClick: () -> Unit,
) {
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(14.dp),
    color = if (isSelected) {
      LocalAzkarColors.current.softPrimaryContainer
    } else {
      MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
    },
    border = if (isSelected) {
      BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
    } else {
      null
    },
    modifier = Modifier
      .fillMaxWidth()
      .testTag("city_row_${city.id}"),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 14.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = city.nameAr,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
          color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = "${city.regionAr} • (${city.latitude}, ${city.longitude})",
          style = MaterialTheme.typography.bodySmall,
          color = LocalAzkarColors.current.mutedText,
        )
      }

      if (isSelected) {
        Surface(
          shape = CircleShape,
          color = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(28.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Rounded.Check,
              contentDescription = "مختار",
              tint = MaterialTheme.colorScheme.onPrimary,
              modifier = Modifier.size(18.dp),
            )
          }
        }
      }
    }
  }
}

private fun prayerIcon(prayerId: PrayerId): ImageVector {
  return when (prayerId) {
    PrayerId.FAJR -> Icons.Rounded.WbTwilight
    PrayerId.SUNRISE -> Icons.Rounded.WbSunny
    PrayerId.DHUHR -> Icons.Rounded.LightMode
    PrayerId.ASR -> Icons.Rounded.BrightnessMedium
    PrayerId.MAGHRIB -> Icons.Rounded.NightsStay
    PrayerId.ISHA -> Icons.Rounded.DarkMode
  }
}
