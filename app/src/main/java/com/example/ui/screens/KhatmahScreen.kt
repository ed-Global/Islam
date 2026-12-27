package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.KhatmahHistoryEntry
import com.example.model.KhatmahPersistedState
import com.example.model.KhatmahStartType
import com.example.model.KhatmahStatus
import com.example.model.KhatmahType
import com.example.model.SurahSummary
import com.example.model.toArabicIndicDigits
import com.example.ui.theme.LocalAzkarColors
import com.example.util.KhatmahPlanner

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KhatmahScreen(
  state: KhatmahPersistedState,
  todayDateKey: String,
  surahSummaries: List<SurahSummary>,
  pageToSurahNameMap: Map<Int, String>,
  openWizardInitially: Boolean,
  onConsumeOpenWizardFlag: () -> Unit,
  onBack: () -> Unit,
  onOpenMushafPage: (Int) -> Unit,
  onStartNewKhatmah: (
    type: KhatmahType,
    startType: KhatmahStartType,
    startSurahId: Int,
    startPage: Int,
    totalDays: Int,
    openPagesPerDay: Int,
  ) -> Unit,
  onChangeFixedDays: (Int) -> Unit,
  onChangeOpenPagesPerDay: (Int) -> Unit,
  onSetPaused: (Boolean) -> Unit,
  onFinishKhatmah: (Boolean) -> Unit,
  onSetReachedPage: (Int) -> Unit,
  onToggleTodayWird: (Boolean) -> Unit,
) {
  BackHandler { onBack() }

  val extended = LocalAzkarColors.current
  val primary = MaterialTheme.colorScheme.primary
  var showWizard by rememberSaveable { mutableStateOf(false) }
  var showEditDialog by rememberSaveable { mutableStateOf(false) }
  var showReachedPageDialog by rememberSaveable { mutableStateOf(false) }
  var showFinishConfirm by rememberSaveable { mutableStateOf(false) }

  LaunchedEffect(openWizardInitially) {
    if (openWizardInitially) {
      showWizard = true
      onConsumeOpenWizardFlag()
    }
  }

  val todaySummary = remember(state, todayDateKey) {
    KhatmahPlanner.computeTodaySummary(state, todayDateKey)
  }
  val wirdRangeText = remember(todaySummary, pageToSurahNameMap) {
    if (todaySummary.isActive) {
      KhatmahPlanner.formatWirdRangeAr(
        startPage = todaySummary.rangeStartPage,
        endPage = todaySummary.rangeEndPage,
        pageToSurahName = { p -> pageToSurahNameMap[p].orEmpty() },
      )
    } else {
      ""
    }
  }

  Scaffold(
    topBar = {
      TopAppBar(
        title = {
          Text(
            text = "ختمتي",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
          )
        },
        navigationIcon = {
          IconButton(
            onClick = onBack,
            modifier = Modifier
              .size(48.dp)
              .testTag("khatmah_back_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
              contentDescription = "رجوع",
            )
          }
        },
        actions = {
          if (state.status == KhatmahStatus.ACTIVE || state.status == KhatmahStatus.PAUSED) {
            IconButton(
              onClick = { showEditDialog = true },
              modifier = Modifier
                .size(48.dp)
                .testTag("khatmah_edit_plan_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.Edit,
                contentDescription = "تعديل خطة الختمة",
              )
            }
          }
        },
        colors = TopAppBarDefaults.topAppBarColors(
          containerColor = MaterialTheme.colorScheme.background,
        ),
      )
    },
    containerColor = MaterialTheme.colorScheme.background,
  ) { innerPadding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      LazyColumn(
        modifier = Modifier
          .fillMaxSize()
          .widthIn(max = 600.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        when (state.status) {
          KhatmahStatus.NONE -> {
            item {
              Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, extended.cardBorder),
              ) {
                Column(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                  Icon(
                    imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                    contentDescription = null,
                    tint = primary,
                    modifier = Modifier.size(44.dp),
                  )
                  Text(
                    text = "ابدأ ختمتك الآن",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                  )
                  Text(
                    text = "اختر ختمة بمدة محددة أو ختمة مفتوحة بلا موعد، وسيظهر وردك اليومي تلقائيًا في المهام اليومية.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = extended.mutedText,
                  )
                  Button(
                    onClick = { showWizard = true },
                    modifier = Modifier
                      .fillMaxWidth()
                      .heightIn(min = 48.dp)
                      .testTag("khatmah_start_new_button"),
                  ) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("إنشاء ختمة جديدة")
                  }
                }
              }
            }
          }

          KhatmahStatus.COMPLETED -> {
            item {
              Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = extended.softPrimaryContainer),
                border = BorderStroke(1.dp, primary.copy(alpha = 0.35f)),
              ) {
                Column(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = primary,
                    modifier = Modifier.size(48.dp),
                  )
                  Text(
                    text = "ختمتَ القرآن، تقبل الله منك",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                  Text(
                    text = "أتممت ${toArabicIndicDigits(state.pagesCompleted)} صفحة. هل ترغب في بدء ختمة جديدة؟",
                    style = MaterialTheme.typography.bodyMedium,
                    color = extended.mutedText,
                  )
                  Button(
                    onClick = { showWizard = true },
                    modifier = Modifier
                      .fillMaxWidth()
                      .heightIn(min = 48.dp)
                      .testTag("khatmah_completed_new_button"),
                  ) {
                    Text("بدء ختمة جديدة")
                  }
                }
              }
            }
          }

          KhatmahStatus.ACTIVE, KhatmahStatus.PAUSED -> {
            item {
              Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, extended.cardBorder),
              ) {
                Column(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                  verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text(
                        text = if (state.type == KhatmahType.FIXED_DURATION) "ختمة بمدة محددة" else "ختمة مفتوحة",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                      )
                      Text(
                        text = "الحالة: ${state.status.labelAr}",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (state.status == KhatmahStatus.ACTIVE) primary else extended.mutedText,
                      )
                    }
                    Surface(
                      shape = RoundedCornerShape(12.dp),
                      color = extended.softPrimaryContainer,
                    ) {
                      Text(
                        text = "${toArabicIndicDigits(state.progressPercent)}٪",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = primary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                      )
                    }
                  }

                  LinearProgressIndicator(
                    progress = { state.progressFraction },
                    color = primary,
                    trackColor = extended.cardBorder.copy(alpha = 0.55f),
                    modifier = Modifier
                      .fillMaxWidth()
                      .height(10.dp)
                      .clip(RoundedCornerShape(999.dp))
                      .testTag("khatmah_progress_bar"),
                  )

                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                  ) {
                    StatColumn("المقروء", "${toArabicIndicDigits(state.pagesCompleted)} ص")
                    StatColumn("المتبقي", "${toArabicIndicDigits(state.remainingPages)} ص")
                    StatColumn(
                      "الورد اليومي",
                      if (state.status == KhatmahStatus.ACTIVE) {
                        "${toArabicIndicDigits(todaySummary.targetPagesToday)} ص"
                      } else {
                        "متوقف"
                      },
                    )
                  }

                  if (state.type == KhatmahType.OPEN && todaySummary.openEstimateLabelAr != null) {
                    Text(
                      text = todaySummary.openEstimateLabelAr,
                      style = MaterialTheme.typography.bodySmall,
                      color = extended.mutedText,
                    )
                  } else if (state.type == KhatmahType.FIXED_DURATION && todaySummary.remainingDays != null) {
                    Text(
                      text = "المتبقي من المدة: ${toArabicIndicDigits(todaySummary.remainingDays)} يومًا",
                      style = MaterialTheme.typography.bodySmall,
                      color = extended.mutedText,
                    )
                  }

                  if (wirdRangeText.isNotBlank()) {
                    Surface(
                      shape = RoundedCornerShape(12.dp),
                      color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                      modifier = Modifier.fillMaxWidth(),
                    ) {
                      Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                          text = "ورد اليوم",
                          style = MaterialTheme.typography.labelMedium,
                          color = extended.mutedText,
                        )
                        Text(
                          text = wirdRangeText,
                          style = MaterialTheme.typography.bodyMedium,
                          fontWeight = FontWeight.SemiBold,
                        )
                      }
                    }
                  }

                  Button(
                    onClick = { onOpenMushafPage(state.firstUnreadPage) },
                    modifier = Modifier
                      .fillMaxWidth()
                      .heightIn(min = 48.dp)
                      .testTag("khatmah_continue_reading_button"),
                  ) {
                    Icon(Icons.AutoMirrored.Rounded.MenuBook, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("أكمل القراءة من ص ${toArabicIndicDigits(state.firstUnreadPage)}")
                  }

                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    FilledTonalButton(
                      onClick = { onToggleTodayWird(!todaySummary.isTodayCompleted) },
                      enabled = state.status == KhatmahStatus.ACTIVE,
                      modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("khatmah_toggle_today_button"),
                    ) {
                      Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                      Spacer(Modifier.width(6.dp))
                      Text(if (todaySummary.isTodayCompleted) "تراجع" else "تم الورد")
                    }
                    OutlinedButton(
                      onClick = { showReachedPageDialog = true },
                      modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("khatmah_reached_page_button"),
                    ) {
                      Text("وصلت إلى صفحة...")
                    }
                  }

                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    OutlinedButton(
                      onClick = { onSetPaused(state.status == KhatmahStatus.ACTIVE) },
                      modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("khatmah_pause_resume_button"),
                    ) {
                      Icon(
                        imageVector = if (state.status == KhatmahStatus.ACTIVE) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                      )
                      Spacer(Modifier.width(6.dp))
                      Text(if (state.status == KhatmahStatus.ACTIVE) "إيقاف مؤقت" else "استئناف")
                    }
                    OutlinedButton(
                      onClick = { showFinishConfirm = true },
                      modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("khatmah_finish_button"),
                    ) {
                      Icon(Icons.Rounded.StopCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                      Spacer(Modifier.width(6.dp))
                      Text("إنهاء")
                    }
                  }
                }
              }
            }
          }
        }

        if (state.history.isNotEmpty()) {
          item {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier.padding(top = 6.dp),
            ) {
              Icon(Icons.Rounded.History, contentDescription = null, tint = primary)
              Text(
                text = "ختمات سابقة",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
              )
            }
          }
          items(items = state.history, key = { it.id }) { entry ->
            KhatmahHistoryCard(entry = entry)
          }
        }
      }
    }
  }

  if (showWizard) {
    KhatmahWizardDialog(
      surahSummaries = surahSummaries,
      initialType = if (state.status == KhatmahStatus.NONE) KhatmahType.FIXED_DURATION else state.type,
      initialFixedDays = state.totalDays,
      initialOpenPages = state.openPagesPerDay,
      onDismiss = { showWizard = false },
      onConfirm = { type, startType, startSurahId, startPage, days, openPages ->
        onStartNewKhatmah(type, startType, startSurahId, startPage, days, openPages)
        showWizard = false
      },
    )
  }

  if (showEditDialog) {
    KhatmahEditDialog(
      state = state,
      onDismiss = { showEditDialog = false },
      onSaveFixedDays = { days ->
        onChangeFixedDays(days)
        showEditDialog = false
      },
      onSaveOpenPages = { pages ->
        onChangeOpenPagesPerDay(pages)
        showEditDialog = false
      },
      onOpenNewWizard = {
        showEditDialog = false
        showWizard = true
      },
    )
  }

  if (showReachedPageDialog) {
    ReachedPageDialog(
      minPage = state.startPage,
      currentPage = state.firstUnreadPage,
      onDismiss = { showReachedPageDialog = false },
      onConfirm = { page ->
        onSetReachedPage(page)
        showReachedPageDialog = false
      },
    )
  }

  if (showFinishConfirm) {
    AlertDialog(
      onDismissRequest = { showFinishConfirm = false },
      title = { Text("إنهاء الختمة الحالية؟") },
      text = { Text("سيتم إغلاق الختمة الحالية وحفظها في سجل الختمات السابقة إن قرأت فيها.") },
      confirmButton = {
        TextButton(
          onClick = {
            onFinishKhatmah(true)
            showFinishConfirm = false
          },
          modifier = Modifier.testTag("khatmah_finish_confirm_button"),
        ) {
          Text("إنهاء")
        }
      },
      dismissButton = {
        TextButton(onClick = { showFinishConfirm = false }) { Text("إلغاء") }
      },
    )
  }
}

@Composable
private fun StatColumn(label: String, value: String) {
  Column(horizontalAlignment = Alignment.CenterHorizontally) {
    Text(
      text = value,
      style = MaterialTheme.typography.titleMedium,
      fontWeight = FontWeight.Bold,
    )
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = LocalAzkarColors.current.mutedText,
    )
  }
}

@Composable
private fun KhatmahHistoryCard(entry: KhatmahHistoryEntry) {
  val extended = LocalAzkarColors.current
  Card(
    shape = MaterialTheme.shapes.medium,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, extended.cardBorder),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(14.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = entry.type.labelAr,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text = "من ${entry.startDateKey} إلى ${entry.endDateKey}",
          style = MaterialTheme.typography.bodySmall,
          color = extended.mutedText,
        )
      }
      Text(
        text = "${toArabicIndicDigits(entry.totalPagesRead)} ص",
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.Bold,
      )
    }
  }
}

@Composable
fun ReachedPageDialog(
  minPage: Int,
  currentPage: Int,
  onDismiss: () -> Unit,
  onConfirm: (Int) -> Unit,
) {
  var rawPage by rememberSaveable { mutableStateOf(currentPage.coerceIn(minPage, 604).toString()) }
  val parsed = KhatmahPlanner.parseStrictIntInRange(rawPage, minPage, 604)
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("وصلت إلى صفحة...") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("أدخل رقم آخر صفحة أتممت قراءتها (${toArabicIndicDigits(minPage)}–٦٠٤)")
        OutlinedTextField(
          value = rawPage,
          onValueChange = { rawPage = it },
          singleLine = true,
          isError = parsed == null,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          label = { Text("رقم الصفحة") },
          modifier = Modifier
            .fillMaxWidth()
            .testTag("reached_page_input"),
        )
      }
    },
    confirmButton = {
      TextButton(
        onClick = { parsed?.let(onConfirm) },
        enabled = parsed != null,
        modifier = Modifier.testTag("reached_page_confirm_button"),
      ) { Text("حفظ") }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("إلغاء") }
    },
  )
}

@Composable
private fun KhatmahEditDialog(
  state: KhatmahPersistedState,
  onDismiss: () -> Unit,
  onSaveFixedDays: (Int) -> Unit,
  onSaveOpenPages: (Int) -> Unit,
  onOpenNewWizard: () -> Unit,
) {
  var selectedType by rememberSaveable { mutableStateOf(state.type) }
  var rawDays by rememberSaveable { mutableStateOf(state.totalDays.toString()) }
  var rawPages by rememberSaveable { mutableStateOf(state.openPagesPerDay.toString()) }
  val validDays = KhatmahPlanner.parseStrictIntInRange(rawDays, 1, 365)
  val validPages = KhatmahPlanner.parseStrictIntInRange(rawPages, 1, 60)

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("تعديل الختمة") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          FilterChip(
            selected = selectedType == KhatmahType.FIXED_DURATION,
            onClick = { selectedType = KhatmahType.FIXED_DURATION },
            label = { Text("مدة محددة") },
            modifier = Modifier.heightIn(min = 48.dp),
          )
          FilterChip(
            selected = selectedType == KhatmahType.OPEN,
            onClick = { selectedType = KhatmahType.OPEN },
            label = { Text("مفتوحة") },
            modifier = Modifier.heightIn(min = 48.dp),
          )
        }
        if (selectedType == KhatmahType.FIXED_DURATION) {
          OutlinedTextField(
            value = rawDays,
            onValueChange = { rawDays = it },
            label = { Text("المدة بالأيام (١–٣٦٥)") },
            singleLine = true,
            isError = validDays == null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
          )
          Text(
            text = "سيُعاد حساب الورد اليومي من الصفحات المتبقية (${toArabicIndicDigits(state.remainingPages)} ص) دون فقد أي تقدم.",
            style = MaterialTheme.typography.bodySmall,
            color = LocalAzkarColors.current.mutedText,
          )
        } else {
          OutlinedTextField(
            value = rawPages,
            onValueChange = { rawPages = it },
            label = { Text("صفحات يوميًا (١–٦٠)") },
            singleLine = true,
            isError = validPages == null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
          )
        }
        TextButton(
          onClick = onOpenNewWizard,
          modifier = Modifier.heightIn(min = 48.dp),
        ) {
          Text("بدء ختمة جديدة من نقطة أخرى")
        }
      }
    },
    confirmButton = {
      TextButton(
        onClick = {
          if (selectedType == KhatmahType.FIXED_DURATION) {
            validDays?.let(onSaveFixedDays)
          } else {
            validPages?.let(onSaveOpenPages)
          }
        },
        enabled = if (selectedType == KhatmahType.FIXED_DURATION) validDays != null else validPages != null,
      ) { Text("حفظ") }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("إلغاء") }
    },
  )
}

@Composable
private fun KhatmahWizardDialog(
  surahSummaries: List<SurahSummary>,
  initialType: KhatmahType,
  initialFixedDays: Int,
  initialOpenPages: Int,
  onDismiss: () -> Unit,
  onConfirm: (
    type: KhatmahType,
    startType: KhatmahStartType,
    startSurahId: Int,
    startPage: Int,
    totalDays: Int,
    openPagesPerDay: Int,
  ) -> Unit,
) {
  var selectedType by rememberSaveable { mutableStateOf(initialType) }
  var startType by rememberSaveable { mutableStateOf(KhatmahStartType.AL_FATIHAH) }
  var selectedSurahId by rememberSaveable { mutableIntStateOf(1) }
  var surahQuery by rememberSaveable { mutableStateOf("") }
  var rawStartPage by rememberSaveable { mutableStateOf("1") }
  var rawDays by rememberSaveable { mutableStateOf(initialFixedDays.coerceIn(1, 365).toString()) }
  var rawOpenPages by rememberSaveable { mutableStateOf(initialOpenPages.coerceIn(1, 60).toString()) }

  val validDays = KhatmahPlanner.parseStrictIntInRange(rawDays, 1, 365)
  val validOpenPages = KhatmahPlanner.parseStrictIntInRange(rawOpenPages, 1, 60)
  val validStartPage = KhatmahPlanner.parseStrictIntInRange(rawStartPage, 1, 604)

  val previewRemaining = when (startType) {
    KhatmahStartType.AL_FATIHAH -> 604
    KhatmahStartType.PAGE -> 604 - (validStartPage ?: 1) + 1
    KhatmahStartType.SURAH -> {
      val sp = surahSummaries.firstOrNull { it.id == selectedSurahId }?.startPage?.takeIf { it in 1..604 } ?: 1
      604 - sp + 1
    }
  }

  val filteredSurahs = remember(surahSummaries, surahQuery) {
    val q = surahQuery.trim()
    if (q.isEmpty()) surahSummaries.take(8) else {
      surahSummaries.filter { it.nameAr.contains(q) || it.id.toString() == q }.take(10)
    }
  }

  val canConfirm = when (selectedType) {
    KhatmahType.FIXED_DURATION -> validDays != null
    KhatmahType.OPEN -> validOpenPages != null
  } && (startType != KhatmahStartType.PAGE || validStartPage != null)

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("إنشاء ختمة جديدة") },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 460.dp)
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text("نوع الختمة", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          FilterChip(
            selected = selectedType == KhatmahType.FIXED_DURATION,
            onClick = { selectedType = KhatmahType.FIXED_DURATION },
            label = { Text("مدة محددة") },
            modifier = Modifier
              .heightIn(min = 48.dp)
              .testTag("khatmah_wizard_type_fixed"),
          )
          FilterChip(
            selected = selectedType == KhatmahType.OPEN,
            onClick = { selectedType = KhatmahType.OPEN },
            label = { Text("ختمة مفتوحة") },
            modifier = Modifier
              .heightIn(min = 48.dp)
              .testTag("khatmah_wizard_type_open"),
          )
        }

        if (selectedType == KhatmahType.FIXED_DURATION) {
          OutlinedTextField(
            value = rawDays,
            onValueChange = { rawDays = it },
            label = { Text("عدد الأيام (١–٣٦٥)") },
            singleLine = true,
            isError = validDays == null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("khatmah_wizard_days_input"),
          )
        } else {
          OutlinedTextField(
            value = rawOpenPages,
            onValueChange = { rawOpenPages = it },
            label = { Text("صفحات يوميًا (١–٦٠)") },
            singleLine = true,
            isError = validOpenPages == null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("khatmah_wizard_open_pages_input"),
          )
        }

        HorizontalDivider()
        Text("نقطة البداية", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)

        KhatmahStartType.entries.forEach { option ->
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = 48.dp)
              .clip(RoundedCornerShape(10.dp))
              .clickable(role = Role.RadioButton) { startType = option }
              .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            RadioButton(
              selected = startType == option,
              onClick = null,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(option.labelAr, style = MaterialTheme.typography.bodyMedium)
          }
        }

        when (startType) {
          KhatmahStartType.PAGE -> {
            OutlinedTextField(
              value = rawStartPage,
              onValueChange = { rawStartPage = it },
              label = { Text("رقم صفحة البداية (١–٦٠٤)") },
              singleLine = true,
              isError = validStartPage == null,
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
              modifier = Modifier.fillMaxWidth(),
            )
          }
          KhatmahStartType.SURAH -> {
            OutlinedTextField(
              value = surahQuery,
              onValueChange = { surahQuery = it },
              label = { Text("ابحث عن السورة") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
            filteredSurahs.forEach { s ->
              Surface(
                onClick = { selectedSurahId = s.id },
                shape = RoundedCornerShape(10.dp),
                color = if (selectedSurahId == s.id) {
                  LocalAzkarColors.current.softPrimaryContainer
                } else {
                  MaterialTheme.colorScheme.surface
                },
                modifier = Modifier
                  .fillMaxWidth()
                  .heightIn(min = 48.dp),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text(
                    text = "${toArabicIndicDigits(s.id)}. سورة ${s.nameAr}",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
            }
          }
          KhatmahStartType.AL_FATIHAH -> Unit
        }

        if (startType != KhatmahStartType.SURAH) {
          Text(
            text = "الصفحات المتبقية: ${toArabicIndicDigits(previewRemaining)} صفحة",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
          )
        }
      }
    },
    confirmButton = {
      TextButton(
        onClick = {
          onConfirm(
            selectedType,
            startType,
            selectedSurahId,
            validStartPage ?: 1,
            validDays ?: 30,
            validOpenPages ?: 2,
          )
        },
        enabled = canConfirm,
        modifier = Modifier.testTag("khatmah_wizard_confirm_button"),
      ) { Text("بدء الختمة") }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("إلغاء") }
    },
  )
}
