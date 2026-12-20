package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.KhatmahPersistedState
import com.example.util.KhatmahPlanner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

private val Context.khatmahDataStore: DataStore<Preferences> by preferencesDataStore(
  name = "khatmah_prefs",
)

/**
 * Isolated DataStore for Khatmah ("ختمتي") so no existing DataStore key
 * or downloaded audio storage is ever modified.
 */
class KhatmahRepository(private val context: Context) {

  private object Keys {
    val STATE_V1 = stringPreferencesKey("khatmah_state_v1")
    val MIGRATED_FROM_WIRD_V1 = booleanPreferencesKey("khatmah_migrated_from_wird_v1")
  }

  val stateFlow: Flow<KhatmahPersistedState> =
    context.khatmahDataStore.data.map { prefs ->
      KhatmahPlanner.decodeState(prefs[Keys.STATE_V1])
    }.distinctUntilChanged()

  suspend fun hasMigratedFromSimpleWird(): Boolean = withContext(Dispatchers.IO) {
    context.khatmahDataStore.data.first()[Keys.MIGRATED_FROM_WIRD_V1] ?: false
  }

  suspend fun saveState(state: KhatmahPersistedState) = withContext(Dispatchers.IO) {
    val encoded = KhatmahPlanner.encodeState(state)
    context.khatmahDataStore.edit { prefs ->
      prefs[Keys.STATE_V1] = encoded
    }
  }

  suspend fun markMigrationChecked(migratedState: KhatmahPersistedState? = null) = withContext(Dispatchers.IO) {
    context.khatmahDataStore.edit { prefs ->
      prefs[Keys.MIGRATED_FROM_WIRD_V1] = true
      if (migratedState != null) {
        prefs[Keys.STATE_V1] = KhatmahPlanner.encodeState(migratedState)
      }
    }
  }
}
