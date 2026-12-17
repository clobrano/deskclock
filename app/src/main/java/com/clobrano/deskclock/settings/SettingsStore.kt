package com.clobrano.deskclock.settings

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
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
    }
}
