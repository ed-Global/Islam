package com.example.viewmodel

import android.app.Application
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
import com.example.model.HapticStrength
import com.example.model.TasbeehState
import com.example.model.ThemeMode
import com.example.util.FeedbackHelper
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AdhkarViewModel(application: Application) : AndroidViewModel(application) {

  private val repository = AdhkarRepository(application)
  private val feedback = FeedbackHelper(application)

  val categories: List<AdhkarCategory> = repository.loadCategories()

  private val currentDateFlow = MutableStateFlow(repository.currentDateKey())

  val settings: StateFlow<AppSettings> =
    repository.settingsFlow.stateIn(
      scope = viewModelScope,
      started = SharingStarted.Eagerly,
      initialValue = AppSettings(),
    )

  val dailyProgress: StateFlow<DailyAdhkarProgress> =
    combine(repository.progressFlow, currentDateFlow) { progress, today ->
      if (progress.date == today) progress else DailyAdhkarProgress(date = today)
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.Eagerly,
      initialValue = DailyAdhkarProgress(date = repository.currentDateKey()),
    )

  val tasbeehState: StateFlow<TasbeehState> =
    combine(repository.tasbeehFlow, currentDateFlow) { tasbeeh, today ->
      if (tasbeeh.lastDate == today) tasbeeh else tasbeeh.copy(todayTotal = 0, lastDate = today)
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.Eagerly,
      initialValue = TasbeehState(lastDate = repository.currentDateKey()),
    )

  fun refreshDateIfNeeded() {
    val latest = repository.currentDateKey()
    if (currentDateFlow.value != latest) {
      currentDateFlow.value = latest
    }
  }

  private val _currentTab = MutableStateFlow(AppTab.HOME)
  val currentTab: StateFlow<AppTab> = _currentTab.asStateFlow()

  private val _activeCategoryId = MutableStateFlow<String?>(null)
  val activeCategoryId: StateFlow<String?> = _activeCategoryId.asStateFlow()

  private val _currentDhikrIndex = MutableStateFlow(0)
  val currentDhikrIndex: StateFlow<Int> = _currentDhikrIndex.asStateFlow()

  private val _showCategoryCompleted = MutableStateFlow(false)
  val showCategoryCompleted: StateFlow<Boolean> = _showCategoryCompleted.asStateFlow()

  private var autoAdvanceJob: Job? = null

  fun selectTab(tab: AppTab) {
    autoAdvanceJob?.cancel()
    _activeCategoryId.value = null
    _showCategoryCompleted.value = false
    _currentTab.value = tab
  }

  fun openCategory(categoryId: String) {
    autoAdvanceJob?.cancel()
    val category = categories.firstOrNull { it.id == categoryId } ?: return
    val progress = dailyProgress.value.remainingByItem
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
    val category = categories.firstOrNull { it.id == categoryId } ?: return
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

  fun getCategoryProgress(category: AdhkarCategory, progress: DailyAdhkarProgress): Pair<Int, Int> {
    val total = category.items.size
    val completed = category.items.count { item ->
      (progress.remainingByItem[item.id] ?: item.count) <= 0
    }
    return completed to total
  }

  fun tapCurrentDhikr() {
    val catId = _activeCategoryId.value ?: return
    val category = categories.firstOrNull { it.id == catId } ?: return
    val idx = _currentDhikrIndex.value
    val item = category.items.getOrNull(idx) ?: return
    val currentRemaining = dailyProgress.value.remainingByItem[item.id] ?: item.count
    if (currentRemaining <= 0) return

    val nextRemaining = (currentRemaining - 1).coerceAtLeast(0)
    val currentSettings = settings.value

    viewModelScope.launch {
      repository.setItemRemaining(item.id, nextRemaining)
    }

    if (nextRemaining == 0) {
      feedback.vibrateComplete(currentSettings.hapticEnabled, currentSettings.hapticStrength)
      feedback.playBeep(currentSettings.soundEnabled, isCompletion = true)

      val allDoneAfterThis = category.items.all { other ->
        if (other.id == item.id) {
          true
        } else {
          (dailyProgress.value.remainingByItem[other.id] ?: other.count) <= 0
        }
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
    val category = categories.firstOrNull { it.id == catId } ?: return
    if (_currentDhikrIndex.value < category.items.lastIndex) {
      _currentDhikrIndex.value += 1
    } else {
      _showCategoryCompleted.value = true
    }
  }

  fun jumpToDhikr(index: Int) {
    autoAdvanceJob?.cancel()
    val catId = _activeCategoryId.value ?: return
    val category = categories.firstOrNull { it.id == catId } ?: return
    if (category.items.isNotEmpty()) {
      _showCategoryCompleted.value = false
      _currentDhikrIndex.value = index.coerceIn(0, category.items.lastIndex)
    }
  }

  fun resetCurrentDhikr() {
    autoAdvanceJob?.cancel()
    val catId = _activeCategoryId.value ?: return
    val category = categories.firstOrNull { it.id == catId } ?: return
    val item = category.items.getOrNull(_currentDhikrIndex.value) ?: return
    _showCategoryCompleted.value = false
    viewModelScope.launch {
      repository.setItemRemaining(item.id, item.count)
    }
  }

  fun restartCategoryFromBeginning() {
    autoAdvanceJob?.cancel()
    val catId = _activeCategoryId.value ?: return
    val category = categories.firstOrNull { it.id == catId } ?: return
    _showCategoryCompleted.value = false
    _currentDhikrIndex.value = 0
    viewModelScope.launch {
      category.items.forEach { item ->
        repository.setItemRemaining(item.id, item.count)
      }
    }
  }

  // Tasbeeh actions
  fun tapTasbeeh() {
    val currentSettings = settings.value
    val currentTasbeeh = tasbeehState.value
    val newSession = currentTasbeeh.sessionCount + 1
    val target = currentTasbeeh.target
    val hitTarget = target > 0 && newSession == target

    if (hitTarget) {
      feedback.vibrateComplete(currentSettings.hapticEnabled, currentSettings.hapticStrength)
      feedback.playBeep(currentSettings.soundEnabled, isCompletion = true)
    } else {
      feedback.vibrateTap(currentSettings.hapticEnabled, currentSettings.hapticStrength)
      feedback.playBeep(currentSettings.soundEnabled, isCompletion = false)
    }

    viewModelScope.launch {
      repository.updateTasbeeh { state ->
        state.copy(
          sessionCount = state.sessionCount + 1,
          todayTotal = state.todayTotal + 1,
          lifetimeTotal = state.lifetimeTotal + 1L,
        )
      }
    }
  }

  fun selectTasbeehPreset(presetId: String) {
    viewModelScope.launch {
      repository.updateTasbeeh { it.copy(selectedPresetId = presetId, sessionCount = 0) }
    }
  }

  fun updateTasbeehCustomText(text: String) {
    viewModelScope.launch {
      repository.updateTasbeeh { it.copy(customText = text) }
    }
  }

  fun selectTasbeehTarget(target: Int) {
    viewModelScope.launch {
      repository.updateTasbeeh { it.copy(target = target.coerceAtLeast(0)) }
    }
  }

  fun resetTasbeehSession() {
    viewModelScope.launch {
      repository.updateTasbeeh { it.copy(sessionCount = 0) }
    }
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
  fun setThemeId(themeId: AppThemeId) {
    viewModelScope.launch { repository.updateSettings { it.copy(themeId = themeId) } }
  }

  fun setThemeMode(mode: ThemeMode) {
    viewModelScope.launch { repository.updateSettings { it.copy(themeMode = mode) } }
  }

  fun setFontSize(sizeSp: Float) {
    viewModelScope.launch {
      repository.updateSettings { it.copy(dhikrFontSizeSp = sizeSp.coerceIn(20f, 48f)) }
    }
  }

  fun setFontChoice(choice: DhikrFontChoice) {
    viewModelScope.launch { repository.updateSettings { it.copy(dhikrFontChoice = choice) } }
  }

  fun setHapticEnabled(enabled: Boolean) {
    viewModelScope.launch { repository.updateSettings { it.copy(hapticEnabled = enabled) } }
  }

  fun setHapticStrength(strength: HapticStrength) {
    viewModelScope.launch {
      repository.updateSettings { it.copy(hapticStrength = strength) }
    }
    feedback.vibrateTap(true, strength)
  }

  fun setSoundEnabled(enabled: Boolean) {
    viewModelScope.launch { repository.updateSettings { it.copy(soundEnabled = enabled) } }
    if (enabled) feedback.playBeep(true, isCompletion = false)
  }

  fun setAutoAdvance(enabled: Boolean) {
    viewModelScope.launch { repository.updateSettings { it.copy(autoAdvance = enabled) } }
  }

  fun setShowNote(enabled: Boolean) {
    viewModelScope.launch { repository.updateSettings { it.copy(showNote = enabled) } }
  }

  fun setShowHijriDate(enabled: Boolean) {
    viewModelScope.launch { repository.updateSettings { it.copy(showHijriDate = enabled) } }
  }

  fun resetTodayAdhkarProgress(onDone: () -> Unit) {
    viewModelScope.launch {
      repository.resetTodayProgress()
      onDone()
    }
  }

  fun resetLifetimeTasbeeh(onDone: () -> Unit) {
    viewModelScope.launch {
      repository.resetLifetimeTasbeeh()
      onDone()
    }
  }

  fun exportBackupJson(onResult: (String) -> Unit) {
    viewModelScope.launch {
      val json = repository.exportBackupJson()
      onResult(json)
    }
  }

  fun importBackupJson(rawJson: String, onResult: (Result<Unit>) -> Unit) {
    viewModelScope.launch {
      val res = repository.importBackupJson(rawJson)
      onResult(res)
    }
  }
}
