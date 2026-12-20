package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.DailyTasksLogic
import com.example.model.DailyTasksPersistedState
import com.example.model.DailyTasksStreakState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

private val Context.dailyTasksDataStore: DataStore<Preferences> by preferencesDataStore(
  name = "daily_tasks_prefs",
)

/**
 * Isolated DataStore for Daily Tasks ("مهام اليوم") so existing DataStore keys
 * and downloaded audio storage remain completely untouched.
 */
class DailyTasksRepository(private val context: Context) {

  private object Keys {
    val DAY_KEY = stringPreferencesKey("daily_tasks_day_key")
    val COMPLETED_IDS = stringPreferencesKey("daily_tasks_completed_ids")
    val OPTIONAL_IDS = stringPreferencesKey("daily_tasks_optional_ids")
    val WIRD_PAGES = intPreferencesKey("daily_tasks_wird_pages")
    // Phase 3: new key for Fajr-anchored streak history (never alters existing keys)
    val STREAK_DAYS_V1 = stringPreferencesKey("daily_tasks_streak_days_v1")
  }

  val stateFlow: Flow<DailyTasksPersistedState> =
    context.dailyTasksDataStore.data.map { prefs ->
      DailyTasksPersistedState(
        dayKey = prefs[Keys.DAY_KEY].orEmpty(),
        manualCompletedIds = parseIdSet(prefs[Keys.COMPLETED_IDS]),
        enabledOptionalIds = DailyTasksLogic.sanitizeOptionalIds(parseIdSet(prefs[Keys.OPTIONAL_IDS])),
        dailyWirdPages = DailyTasksLogic.clampWirdPages(prefs[Keys.WIRD_PAGES] ?: 2),
      )
    }

  val streakStateFlow: Flow<DailyTasksStreakState> =
    context.dailyTasksDataStore.data.map { prefs ->
      DailyTasksStreakState(
        completedDayKeys = parseIdSet(prefs[Keys.STREAK_DAYS_V1]),
      )
    }

  suspend fun setStreakDayCompleted(dayKey: String, completed: Boolean) =
    withContext(Dispatchers.IO) {
      if (dayKey.isBlank()) return@withContext
      context.dailyTasksDataStore.edit { prefs ->
        val current = parseIdSet(prefs[Keys.STREAK_DAYS_V1]).toMutableSet()
        if (completed) {
          current.add(dayKey)
        } else {
          current.remove(dayKey)
        }
        val trimmed = current.sortedDescending().take(400)
        prefs[Keys.STREAK_DAYS_V1] = trimmed.joinToString(",")
      }
    }

  suspend fun setTaskCompleted(dayKey: String, taskId: String, completed: Boolean) =
    withContext(Dispatchers.IO) {
      context.dailyTasksDataStore.edit { prefs ->
        val currentDay = prefs[Keys.DAY_KEY].orEmpty()
        val baseSet = if (currentDay == dayKey) {
          parseIdSet(prefs[Keys.COMPLETED_IDS]).toMutableSet()
        } else {
          mutableSetOf()
        }
        if (completed) baseSet.add(taskId) else baseSet.remove(taskId)
        prefs[Keys.DAY_KEY] = dayKey
        prefs[Keys.COMPLETED_IDS] = baseSet.joinToString(",")
      }
    }

  suspend fun setOptionalTaskEnabled(taskId: String, enabled: Boolean) =
    withContext(Dispatchers.IO) {
      context.dailyTasksDataStore.edit { prefs ->
        val current = DailyTasksLogic.sanitizeOptionalIds(parseIdSet(prefs[Keys.OPTIONAL_IDS])).toMutableSet()
        if (enabled) current.add(taskId) else current.remove(taskId)
        prefs[Keys.OPTIONAL_IDS] = DailyTasksLogic.sanitizeOptionalIds(current).joinToString(",")
      }
    }

  suspend fun setDailyWirdPages(pages: Int) =
    withContext(Dispatchers.IO) {
      context.dailyTasksDataStore.edit { prefs ->
        prefs[Keys.WIRD_PAGES] = DailyTasksLogic.clampWirdPages(pages)
      }
    }

  private fun parseIdSet(raw: String?): Set<String> {
    if (raw.isNullOrBlank()) return emptySet()
    return raw.split(',')
      .map { it.trim() }
      .filter { it.isNotEmpty() }
      .toSet()
  }
}
