package com.clobrano.deskclock.settings

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.clobrano.deskclock.display.DisplayPrefs
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "settings")

/**
 * The user's choices. A null set means "not customised": every visible calendar, every task list.
 */
class SettingsStore(context: Context) {
    private val store = context.applicationContext.dataStore

    val calendarIds: Flow<Set<Long>?> = store.data
        .map { prefs -> prefs[CALENDAR_IDS]?.mapNotNull { it.toLongOrNull() }?.toSet() }
        .distinctUntilChanged()

    val taskListIds: Flow<Set<String>?> = store.data
        .map { it[TASK_LIST_IDS] }
        .distinctUntilChanged()

    val tasksEnabled: Flow<Boolean> = store.data
        .map { it[TASKS_ENABLED] ?: false }
        .distinctUntilChanged()

    val displayPrefs: Flow<DisplayPrefs> = store.data
        .map { prefs ->
            val d = DisplayPrefs()
            DisplayPrefs(
                nightEnabled = prefs[NIGHT_ENABLED] ?: d.nightEnabled,
                nightStartMinute = prefs[NIGHT_START] ?: d.nightStartMinute,
                nightEndMinute = prefs[NIGHT_END] ?: d.nightEndMinute,
                burnInShift = prefs[BURN_IN_SHIFT] ?: d.burnInShift,
                blinkColon = prefs[BLINK_COLON] ?: d.blinkColon,
                showSeconds = prefs[SHOW_SECONDS] ?: d.showSeconds,
            )
        }
        .distinctUntilChanged()

    suspend fun setNightEnabled(enabled: Boolean) {
        store.edit { it[NIGHT_ENABLED] = enabled }
    }

    suspend fun setNightWindow(startMinute: Int, endMinute: Int) {
        store.edit {
            it[NIGHT_START] = startMinute
            it[NIGHT_END] = endMinute
        }
    }

    suspend fun setBurnInShift(enabled: Boolean) {
        store.edit { it[BURN_IN_SHIFT] = enabled }
    }

    suspend fun setBlinkColon(enabled: Boolean) {
        store.edit { it[BLINK_COLON] = enabled }
    }

    suspend fun setShowSeconds(enabled: Boolean) {
        store.edit { it[SHOW_SECONDS] = enabled }
    }

    val checkUpdates: Flow<Boolean> = store.data
        .map { it[CHECK_UPDATES] ?: true }
        .distinctUntilChanged()

    suspend fun setCheckUpdates(enabled: Boolean) {
        store.edit { it[CHECK_UPDATES] = enabled }
    }

    suspend fun setCalendarIds(ids: Set<Long>?) {
        store.edit { prefs ->
            if (ids == null) prefs.remove(CALENDAR_IDS) else prefs[CALENDAR_IDS] = ids.map { it.toString() }.toSet()
        }
    }

    suspend fun setTaskListIds(ids: Set<String>?) {
        store.edit { prefs ->
            if (ids == null) prefs.remove(TASK_LIST_IDS) else prefs[TASK_LIST_IDS] = ids
        }
    }

    suspend fun setTasksEnabled(enabled: Boolean) {
        store.edit { it[TASKS_ENABLED] = enabled }
    }

    private companion object {
        val CALENDAR_IDS = stringSetPreferencesKey("calendar_ids")
        val TASK_LIST_IDS = stringSetPreferencesKey("task_list_ids")
        val TASKS_ENABLED = booleanPreferencesKey("tasks_enabled")
        val NIGHT_ENABLED = booleanPreferencesKey("night_enabled")
        val NIGHT_START = intPreferencesKey("night_start_minute")
        val NIGHT_END = intPreferencesKey("night_end_minute")
        val BURN_IN_SHIFT = booleanPreferencesKey("burn_in_shift")
        val BLINK_COLON = booleanPreferencesKey("blink_colon")
        val SHOW_SECONDS = booleanPreferencesKey("show_seconds")
        val CHECK_UPDATES = booleanPreferencesKey("check_updates")
    }
}
