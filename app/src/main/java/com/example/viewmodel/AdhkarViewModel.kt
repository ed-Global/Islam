package com.example.viewmodel

import android.app.Application
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AdhkarRepository
import com.example.model.AdhkarCategory
import com.example.model.AppSettings
import com.example.model.AppTab
import com.example.model.AppThemeId
import com.example.model.DailyAdhkarProgress
import com.example.model.DefaultTasbeehPresets
import com.example.model.DhikrFontChoice
import com.example.model.DhikrItem
import com.example.model.HapticStrength
import com.example.model.TasbeehState
import com.example.model.ThemeMode
import com.example.util.FeedbackHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Immutable
data class SearchableDhikr(
  val categoryId: String,
  val categoryTitle: String,
  val itemIndex: Int,
  val item: DhikrItem,
  val normalizedText: String,
)

private val ArabicDiacriticsRegex = Regex("[\\u064B-\\u065F\\u0670\\u06D6-\\u06ED\\u0640]")

fun normalizeArabicForSearch(input: String): String {
  if (input.isEmpty()) return ""
  return ArabicDiacriticsRegex.replace(input, "")
    .replace('أ', 'ا')
    .replace('إ', 'ا')
    .replace('آ', 'ا')
    .replace('ة', 'ه')
    .replace('ى', 'ي')
    .lowercase()
    .trim()
}

class AdhkarViewModel(application: Application) : AndroidViewModel(application) {

  private val repository = AdhkarRepository(application)
  private val feedback = FeedbackHelper(application)

  private val _categories = MutableStateFlow<List<AdhkarCategory>>(emptyList())
  val categories: StateFlow<List<AdhkarCategory>> = _categories.asStateFlow()

  private val _searchIndex = MutableStateFlow<List<SearchableDhikr>>(emptyList())
  val searchIndex: StateFlow<List<SearchableDhikr>> = _searchIndex.asStateFlow()

  private val _settings = MutableStateFlow(AppSettings())
  val settings: StateFlow<AppSettings> = _settings.asStateFlow()

  private val _dailyProgress = MutableStateFlow(
    DailyAdhkarProgress(date = repository.currentDateKey()),
  )
  val dailyProgress: StateFlow<DailyAdhkarProgress> = _dailyProgress.asStateFlow()

  private val _tasbeehState = MutableStateFlow(
    TasbeehState(lastDate = repository.currentDateKey()),
  )
  val tasbeehState: StateFlow<TasbeehState> = _tasbeehState.asStateFlow()

  private val _currentTab = MutableStateFlow(AppTab.HOME)
  val currentTab: StateFlow<AppTab> = _currentTab.asStateFlow()

  private val _activeCategoryId = MutableStateFlow<String?>(null)
  val activeCategoryId: StateFlow<String?> = _activeCategoryId.asStateFlow()

  private val _currentDhikrIndex = MutableStateFlow(0)
  val currentDhikrIndex: StateFlow<Int> = _currentDhikrIndex.asStateFlow()

  private val _showCategoryCompleted = MutableStateFlow(false)
  val showCategoryCompleted: StateFlow<Boolean> = _showCategoryCompleted.asStateFlow()

  private var autoAdvanceJob: Job? = null
  private var saveSettingsJob: Job? = null
  private var saveProgressJob: Job? = null
  private var saveTasbeehJob: Job? = null

  private var hasDirtySettings = false
  private var hasDirtyProgress = false
  private var hasDirtyTasbeeh = false

  init {
    viewModelScope.launch {
      val loadedCategories = repository.loadCategoriesAsync()
      _categories.value = loadedCategories

      launch(Dispatchers.Default) {
        val indexed = loadedCategories.flatMap { cat ->
          cat.items.mapIndexed { idx, item ->
            SearchableDhikr(
              categoryId = cat.id,
              categoryTitle = cat.title,
              itemIndex = idx,
              item = item,
              normalizedText = normalizeArabicForSearch("${cat.title} ${item.text} ${item.note.orEmpty()}"),
            )
          }
        }
        _searchIndex.value = indexed
      }
    }

    viewModelScope.launch(Dispatchers.IO) {
      val initialSettings = repository.settingsFlow.first()
      val initialProgress = repository.progressFlow.first()
      val initialTasbeeh = repository.tasbeehFlow.first()
      if (!hasDirtySettings) _settings.value = initialSettings
      if (!hasDirtyProgress) _dailyProgress.value = initialProgress
      if (!hasDirtyTasbeeh) _tasbeehState.value = initialTasbeeh
    }
  }

  fun refreshDateIfNeeded() {
    val latest = repository.currentDateKey()
    if (_dailyProgress.value.date != latest) {
      _dailyProgress.value = DailyAdhkarProgress(date = latest)
      scheduleSaveProgress()
    }
    val curTasbeeh = _tasbeehState.value
    if (curTasbeeh.lastDate != latest) {
      _tasbeehState.value = curTasbeeh.copy(todayTotal = 0, lastDate = latest)
      scheduleSaveTasbeeh()
    }
  }

  fun flushPendingWrites() {
    val flushSettings = hasDirtySettings
    val flushProgress = hasDirtyProgress
    val flushTasbeeh = hasDirtyTasbeeh
    if (!flushSettings && !flushProgress && !flushTasbeeh) return

    saveSettingsJob?.cancel()
    saveProgressJob?.cancel()
    saveTasbeehJob?.cancel()

    val settingsSnapshot = _settings.value
    val progressSnapshot = _dailyProgress.value
    val tasbeehSnapshot = _tasbeehState.value

    hasDirtySettings = false
    hasDirtyProgress = false
    hasDirtyTasbeeh = false

    viewModelScope.launch(Dispatchers.IO + NonCancellable) {
      if (flushSettings) repository.saveSettings(settingsSnapshot)
      if (flushProgress) repository.saveProgress(progressSnapshot)
      if (flushTasbeeh) repository.saveTasbeehState(tasbeehSnapshot)
    }
  }

  override fun onCleared() {
    super.onCleared()
    feedback.release()
  }

  private fun scheduleSaveSettings() {
    hasDirtySettings = true
    saveSettingsJob?.cancel()
    saveSettingsJob = viewModelScope.launch(Dispatchers.IO) {
      delay(220L)
      val snapshot = _settings.value
      hasDirtySettings = false
      repository.saveSettings(snapshot)
    }
  }

  private fun scheduleSaveProgress() {
    hasDirtyProgress = true
    saveProgressJob?.cancel()
    saveProgressJob = viewModelScope.launch(Dispatchers.IO) {
      delay(250L)
      val snapshot = _dailyProgress.value
      hasDirtyProgress = false
      repository.saveProgress(snapshot)
    }
  }

  private fun scheduleSaveTasbeeh() {
    hasDirtyTasbeeh = true
    saveTasbeehJob?.cancel()
    saveTasbeehJob = viewModelScope.launch(Dispatchers.IO) {
      delay(250L)
      val snapshot = _tasbeehState.value
      hasDirtyTasbeeh = false
      repository.saveTasbeehState(snapshot)
    }
  }

  fun selectTab(tab: AppTab) {
    autoAdvanceJob?.cancel()
    _activeCategoryId.value = null
    _showCategoryCompleted.value = false
    _currentTab.value = tab
  }

  fun openCategory(categoryId: String) {
    autoAdvanceJob?.cancel()
    val category = _categories.value.firstOrNull { it.id == categoryId } ?: return
    val progress = _dailyProgress.value.remainingByItem
    val firstIncomplete = category.items.indexOfFirst { item ->
      (progress[item.id] ?: item.count) > 0
    }
    _activeCategoryId.value = categoryId
    if (firstIncomplete == -1 && category.items.isNotEmpty()) {
      _currentDhikrIndex.value = category.items.lastIndex
      _showCategoryCompleted.value = true
    } else {
      _currentDhikrIndex.value = firstIncomplete.coerceAtLeast(0)
      _showCategoryCompleted.value = false
    }
  }

  fun openCategoryAtItem(categoryId: String, itemIndex: Int) {
    autoAdvanceJob?.cancel()
    val category = _categories.value.firstOrNull { it.id == categoryId } ?: return
    if (category.items.isEmpty()) return
    _activeCategoryId.value = categoryId
    _currentDhikrIndex.value = itemIndex.coerceIn(0, category.items.lastIndex)
    _showCategoryCompleted.value = false
  }

  fun closeCategory() {
    autoAdvanceJob?.cancel()
    _activeCategoryId.value = null
    _showCategoryCompleted.value = false
  }

  fun tapCurrentDhikr() {
    val catId = _activeCategoryId.value ?: return
    val category = _categories.value.firstOrNull { it.id == catId } ?: return
    val idx = _currentDhikrIndex.value
    val item = category.items.getOrNull(idx) ?: return

    val today = repository.currentDateKey()
    val currentProgress = if (_dailyProgress.value.date == today) {
      _dailyProgress.value
    } else {
      DailyAdhkarProgress(date = today)
    }
    val currentRemaining = currentProgress.remainingByItem[item.id] ?: item.count
    if (currentRemaining <= 0) return

    val nextRemaining = (currentRemaining - 1).coerceAtLeast(0)
    val updatedMap = currentProgress.remainingByItem.toMutableMap().apply {
      put(item.id, nextRemaining)
    }
    _dailyProgress.value = currentProgress.copy(remainingByItem = updatedMap)
    scheduleSaveProgress()

    val currentSettings = _settings.value
    if (nextRemaining == 0) {
      feedback.vibrateComplete(currentSettings.hapticEnabled, currentSettings.hapticStrength)
      feedback.playBeep(currentSettings.soundEnabled, isCompletion = true)

      val allDoneAfterThis = category.items.all { other ->
        (updatedMap[other.id] ?: other.count) <= 0
      }

      if (currentSettings.autoAdvance) {
        autoAdvanceJob?.cancel()
        autoAdvanceJob = viewModelScope.launch {
          delay(400L)
          if (allDoneAfterThis) {
            _showCategoryCompleted.value = true
          } else if (idx < category.items.lastIndex) {
            _currentDhikrIndex.value = idx + 1
          }
        }
      } else if (allDoneAfterThis) {
        _showCategoryCompleted.value = true
      }
    } else {
      feedback.vibrateTap(currentSettings.hapticEnabled, currentSettings.hapticStrength)
      feedback.playBeep(currentSettings.soundEnabled, isCompletion = false)
    }
  }

  fun previousDhikr() {
    autoAdvanceJob?.cancel()
    _showCategoryCompleted.value = false
    if (_currentDhikrIndex.value > 0) {
      _currentDhikrIndex.value -= 1
    }
  }

  fun nextDhikr() {
    autoAdvanceJob?.cancel()
    val catId = _activeCategoryId.value ?: return
    val category = _categories.value.firstOrNull { it.id == catId } ?: return
    if (_currentDhikrIndex.value < category.items.lastIndex) {
      _currentDhikrIndex.value += 1
    } else {
      _showCategoryCompleted.value = true
    }
  }

  fun jumpToDhikr(index: Int) {
    autoAdvanceJob?.cancel()
    val catId = _activeCategoryId.value ?: return
    val category = _categories.value.firstOrNull { it.id == catId } ?: return
    if (category.items.isNotEmpty()) {
      _showCategoryCompleted.value = false
      _currentDhikrIndex.value = index.coerceIn(0, category.items.lastIndex)
    }
  }

  fun resetCurrentDhikr() {
    autoAdvanceJob?.cancel()
    val catId = _activeCategoryId.value ?: return
    val category = _categories.value.firstOrNull { it.id == catId } ?: return
    val item = category.items.getOrNull(_currentDhikrIndex.value) ?: return
    _showCategoryCompleted.value = false

    val today = repository.currentDateKey()
    val cur = if (_dailyProgress.value.date == today) _dailyProgress.value else DailyAdhkarProgress(date = today)
    val updatedMap = cur.remainingByItem.toMutableMap().apply {
      put(item.id, item.count)
    }
    _dailyProgress.value = cur.copy(remainingByItem = updatedMap)
    scheduleSaveProgress()
  }

  fun restartCategoryFromBeginning() {
    autoAdvanceJob?.cancel()
    val catId = _activeCategoryId.value ?: return
    val category = _categories.value.firstOrNull { it.id == catId } ?: return
    _showCategoryCompleted.value = false
    _currentDhikrIndex.value = 0

    val today = repository.currentDateKey()
    val cur = if (_dailyProgress.value.date == today) _dailyProgress.value else DailyAdhkarProgress(date = today)
    val updatedMap = cur.remainingByItem.toMutableMap()
    category.items.forEach { item -> updatedMap[item.id] = item.count }
    _dailyProgress.value = cur.copy(remainingByItem = updatedMap)
    scheduleSaveProgress()
  }

  // Tasbeeh actions
  fun tapTasbeeh() {
    val currentSettings = _settings.value
    val today = repository.currentDateKey()
    val prev = _tasbeehState.value
    val baseToday = if (prev.lastDate == today) prev.todayTotal else 0
    val nextSession = prev.sessionCount + 1
    val target = prev.target
    val hitTarget = target > 0 && nextSession == target

    _tasbeehState.value = prev.copy(
      sessionCount = nextSession,
      todayTotal = baseToday + 1,
      lifetimeTotal = prev.lifetimeTotal + 1L,
      lastDate = today,
    )
    scheduleSaveTasbeeh()

    if (hitTarget) {
      feedback.vibrateComplete(currentSettings.hapticEnabled, currentSettings.hapticStrength)
      feedback.playBeep(currentSettings.soundEnabled, isCompletion = true)
    } else {
      feedback.vibrateTap(currentSettings.hapticEnabled, currentSettings.hapticStrength)
      feedback.playBeep(currentSettings.soundEnabled, isCompletion = false)
    }
  }

  fun selectTasbeehPreset(presetId: String) {
    _tasbeehState.value = _tasbeehState.value.copy(selectedPresetId = presetId, sessionCount = 0)
    scheduleSaveTasbeeh()
  }

  fun updateTasbeehCustomText(text: String) {
    _tasbeehState.value = _tasbeehState.value.copy(customText = text)
    scheduleSaveTasbeeh()
  }

  fun selectTasbeehTarget(target: Int) {
    _tasbeehState.value = _tasbeehState.value.copy(target = target.coerceAtLeast(0))
    scheduleSaveTasbeeh()
  }

  fun resetTasbeehSession() {
    _tasbeehState.value = _tasbeehState.value.copy(sessionCount = 0)
    scheduleSaveTasbeeh()
  }

  fun getActiveTasbeehLabel(state: TasbeehState): String {
    val preset = DefaultTasbeehPresets.firstOrNull { it.id == state.selectedPresetId }
    return if (preset?.isCustom == true) {
      state.customText.ifBlank { "ذكر مخصص" }
    } else {
      preset?.text ?: DefaultTasbeehPresets.first().text
    }
  }

  // Settings actions
  private inline fun updateSettingsState(transform: (AppSettings) -> AppSettings) {
    _settings.value = transform(_settings.value)
    scheduleSaveSettings()
  }

  fun setThemeId(themeId: AppThemeId) = updateSettingsState { it.copy(themeId = themeId) }

  fun setThemeMode(mode: ThemeMode) = updateSettingsState { it.copy(themeMode = mode) }

  fun setFontSize(sizeSp: Float) =
    updateSettingsState { it.copy(dhikrFontSizeSp = sizeSp.coerceIn(20f, 48f)) }

  fun setFontChoice(choice: DhikrFontChoice) = updateSettingsState { it.copy(dhikrFontChoice = choice) }

  fun setHapticEnabled(enabled: Boolean) = updateSettingsState { it.copy(hapticEnabled = enabled) }

  fun setHapticStrength(strength: HapticStrength) {
    updateSettingsState { it.copy(hapticStrength = strength) }
    feedback.vibrateTap(true, strength)
  }

  fun setSoundEnabled(enabled: Boolean) {
    updateSettingsState { it.copy(soundEnabled = enabled) }
    if (enabled) feedback.playBeep(true, isCompletion = false)
  }

  fun setAutoAdvance(enabled: Boolean) = updateSettingsState { it.copy(autoAdvance = enabled) }

  fun setShowNote(enabled: Boolean) = updateSettingsState { it.copy(showNote = enabled) }

  fun setShowHijriDate(enabled: Boolean) = updateSettingsState { it.copy(showHijriDate = enabled) }

  fun resetTodayAdhkarProgress(onDone: () -> Unit) {
    saveProgressJob?.cancel()
    hasDirtyProgress = false
    val today = repository.currentDateKey()
    _dailyProgress.value = DailyAdhkarProgress(date = today)
    viewModelScope.launch {
      withContext(Dispatchers.IO) {
        repository.resetTodayProgress()
      }
      onDone()
    }
  }

  fun resetLifetimeTasbeeh(onDone: () -> Unit) {
    saveTasbeehJob?.cancel()
    hasDirtyTasbeeh = false
    val today = repository.currentDateKey()
    _tasbeehState.value = _tasbeehState.value.copy(
      sessionCount = 0,
      todayTotal = 0,
      lifetimeTotal = 0L,
      lastDate = today,
    )
    viewModelScope.launch {
      withContext(Dispatchers.IO) {
        repository.resetLifetimeTasbeeh()
      }
      onDone()
    }
  }

  fun exportBackupJson(onResult: (String) -> Unit) {
    viewModelScope.launch {
      val json = withContext(Dispatchers.IO) {
        if (hasDirtySettings) {
          hasDirtySettings = false
          repository.saveSettings(_settings.value)
        }
        if (hasDirtyProgress) {
          hasDirtyProgress = false
          repository.saveProgress(_dailyProgress.value)
        }
        if (hasDirtyTasbeeh) {
          hasDirtyTasbeeh = false
          repository.saveTasbeehState(_tasbeehState.value)
        }
        repository.exportBackupJson()
      }
      onResult(json)
    }
  }

  fun importBackupJson(rawJson: String, onResult: (Result<Unit>) -> Unit) {
    viewModelScope.launch {
      val res = withContext(Dispatchers.IO) {
        repository.importBackupJson(rawJson)
      }
      if (res.isSuccess) {
        saveSettingsJob?.cancel()
        saveProgressJob?.cancel()
        saveTasbeehJob?.cancel()
        hasDirtySettings = false
        hasDirtyProgress = false
        hasDirtyTasbeeh = false
        withContext(Dispatchers.IO) {
          _settings.value = repository.settingsFlow.first()
          _dailyProgress.value = repository.progressFlow.first()
          _tasbeehState.value = repository.tasbeehFlow.first()
        }
      }
      onResult(res)
    }
  }
}
