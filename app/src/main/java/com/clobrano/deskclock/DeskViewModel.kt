package com.clobrano.deskclock

import android.Manifest
import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.clobrano.deskclock.agenda.AgendaBuilder
import com.clobrano.deskclock.agenda.AgendaEvent
import com.clobrano.deskclock.agenda.AgendaRepository
import com.clobrano.deskclock.agenda.AgendaUi
import com.clobrano.deskclock.agenda.CalendarInfo
import com.clobrano.deskclock.clock.minuteTicks
import com.clobrano.deskclock.display.DisplayPrefs
import com.clobrano.deskclock.display.DisplayRules
import com.clobrano.deskclock.settings.SettingsStore
import com.clobrano.deskclock.tasks.SignInRequiredException
import com.clobrano.deskclock.tasks.TaskItem
import com.clobrano.deskclock.tasks.TaskList
import com.clobrano.deskclock.tasks.TasksRepository
import android.app.PendingIntent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZonedDateTime

/** Status of the Google Tasks section. */
sealed interface TasksState {
    data object Disabled : TasksState
    data object Loading : TasksState
    data class Ready(val tasks: List<TaskItem>) : TasksState
    data class NeedsSignIn(val pendingIntent: PendingIntent?) : TasksState
    data class Error(val message: String) : TasksState
}

private data class RawDay(val today: List<AgendaEvent>, val tomorrow: List<AgendaEvent>)

@OptIn(ExperimentalCoroutinesApi::class)
class DeskViewModel(app: Application) : AndroidViewModel(app) {
    private val settings = SettingsStore(app)
    private val agendaRepo = AgendaRepository(app)
    private val tasksRepo = TasksRepository(app)

    private val _hasCalendarPermission = MutableStateFlow(checkPermission())
    val hasCalendarPermission: StateFlow<Boolean> = _hasCalendarPermission.asStateFlow()

    val now: StateFlow<ZonedDateTime> = minuteTicks(app)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ZonedDateTime.now())

    val displayPrefs: StateFlow<DisplayPrefs> = settings.displayPrefs
        .stateIn(viewModelScope, SharingStarted.Eagerly, DisplayPrefs())

    /** F9: true between the night-mode hours, when only a dim clock is shown. */
    val isNight: StateFlow<Boolean> = combine(now, displayPrefs) { time, prefs ->
        DisplayRules.isNight(time, prefs)
    }.distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun setNightEnabled(enabled: Boolean) {
        viewModelScope.launch { settings.setNightEnabled(enabled) }
    }

    fun setNightWindow(startMinute: Int, endMinute: Int) {
        viewModelScope.launch { settings.setNightWindow(startMinute, endMinute) }
    }

    fun setBurnInShift(enabled: Boolean) {
        viewModelScope.launch { settings.setBurnInShift(enabled) }
    }

    fun setBlinkColon(enabled: Boolean) {
        viewModelScope.launch { settings.setBlinkColon(enabled) }
    }

    fun setShowSeconds(enabled: Boolean) {
        viewModelScope.launch { settings.setShowSeconds(enabled) }
    }

    private val calendarChanges = _hasCalendarPermission.flatMapLatest { granted ->
        if (granted) agendaRepo.changes().map { System.nanoTime() } else flowOf(0L)
    }

    /** F2/F3: re-queried on provider changes, every minute and at midnight (via [now]). */
    val agenda: StateFlow<AgendaUi?> = combine(
        _hasCalendarPermission, settings.calendarIds, now, calendarChanges,
    ) { granted, ids, time, _ -> Triple(granted, ids, time) }
        .mapLatest { (granted, ids, time) ->
            if (!granted) return@mapLatest null
            val raw = try {
                val zone = time.zone
                val day = time.toLocalDate()
                RawDay(
                    today = agendaRepo.eventsOn(day, zone, ids),
                    tomorrow = agendaRepo.eventsOn(day.plusDays(1), zone, ids),
                )
            } catch (e: SecurityException) {
                Log.w(TAG, "Calendar permission lost", e)
                _hasCalendarPermission.value = false
                return@mapLatest null
            }
            AgendaBuilder.build(raw.today, raw.tomorrow, time.toInstant())
        }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val tasksRefresh = MutableStateFlow(0)

    private val today = now.map { it.toLocalDate() }.distinctUntilChanged()

    /** F12: tasks due today or overdue, refreshed every few minutes. */
    val tasks: StateFlow<TasksState> = combine(
        settings.tasksEnabled, settings.taskListIds, today, tasksRefresh,
    ) { enabled, lists, day, _ -> Triple(enabled, lists, day) }
        .flatMapLatest { (enabled, lists, day) ->
            if (!enabled) flowOf(TasksState.Disabled) else pollTasks(day, lists)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TasksState.Loading)

    private fun pollTasks(day: LocalDate, lists: Set<String>?) = flow {
        var last: TasksState = TasksState.Loading
        emit(last)
        while (true) {
            val next = try {
                TasksState.Ready(tasksRepo.dueTasks(day, lists))
            } catch (e: SignInRequiredException) {
                TasksState.NeedsSignIn(e.pendingIntent)
            } catch (e: Exception) {
                Log.w(TAG, "Tasks refresh failed", e)
                // Keep showing the last good list through a transient failure.
                if (last is TasksState.Ready) last else TasksState.Error(e.message ?: "Could not load tasks")
            }
            last = next
            emit(next)
            delay(TASKS_REFRESH_MILLIS)
        }
    }

    // ---- Settings screen support ----

    val calendarIds = settings.calendarIds.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val taskListIds = settings.taskListIds.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val tasksEnabled = settings.tasksEnabled.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val _calendars = MutableStateFlow<List<CalendarInfo>>(emptyList())
    val calendars: StateFlow<List<CalendarInfo>> = _calendars.asStateFlow()

    private val _taskLists = MutableStateFlow<List<TaskList>>(emptyList())
    val taskLists: StateFlow<List<TaskList>> = _taskLists.asStateFlow()

    private val _taskListsError = MutableStateFlow<String?>(null)
    val taskListsError: StateFlow<String?> = _taskListsError.asStateFlow()

    fun loadSettingsData() {
        viewModelScope.launch(Dispatchers.IO) {
            if (checkPermission()) {
                _calendars.value = runCatching { agendaRepo.calendars() }.getOrDefault(emptyList())
            }
        }
        if (tasksEnabled.value) loadTaskLists()
    }

    private fun loadTaskLists() {
        viewModelScope.launch {
            try {
                _taskLists.value = tasksRepo.taskLists()
                _taskListsError.value = null
            } catch (e: SignInRequiredException) {
                _taskListsError.value = "Sign in to Google again to load your task lists."
            } catch (e: Exception) {
                _taskListsError.value = e.message ?: "Could not load task lists"
            }
        }
    }

    fun setCalendarChecked(id: Long, checked: Boolean) {
        viewModelScope.launch {
            val all = _calendars.value
            val current = calendarIds.value ?: all.filter { it.visible }.map { it.id }.toSet()
            settings.setCalendarIds(if (checked) current + id else current - id)
        }
    }

    fun resetCalendars() {
        viewModelScope.launch { settings.setCalendarIds(null) }
    }

    fun setTaskListChecked(id: String, checked: Boolean) {
        viewModelScope.launch {
            val current = taskListIds.value ?: _taskLists.value.map { it.id }.toSet()
            settings.setTaskListIds(if (checked) current + id else current - id)
        }
    }

    /**
     * Starts Google sign-in for Tasks. Returns the consent screen to launch, or null if access
     * was already granted (Tasks is then enabled straight away).
     */
    suspend fun startTasksSignIn(): Result<PendingIntent?> = try {
        tasksRepo.authorize()
        onTasksAuthorized()
        Result.success(null)
    } catch (e: SignInRequiredException) {
        if (e.pendingIntent != null) Result.success(e.pendingIntent)
        else Result.failure(e)
    } catch (e: Exception) {
        Log.w(TAG, "Authorization failed", e)
        Result.failure(e)
    }

    fun completeTasksSignIn(data: Intent?): Result<Unit> = try {
        tasksRepo.completeAuthorization(data)
        onTasksAuthorized()
        Result.success(Unit)
    } catch (e: Exception) {
        Log.w(TAG, "Authorization not completed", e)
        Result.failure(e)
    }

    private fun onTasksAuthorized() {
        viewModelScope.launch {
            settings.setTasksEnabled(true)
            tasksRefresh.value++
            loadTaskLists()
        }
    }

    fun disableTasks() {
        viewModelScope.launch {
            settings.setTasksEnabled(false)
            _taskLists.value = emptyList()
        }
    }

    fun refreshPermission() {
        _hasCalendarPermission.value = checkPermission()
    }

    private fun checkPermission() = ContextCompat.checkSelfPermission(
        getApplication(), Manifest.permission.READ_CALENDAR,
    ) == PackageManager.PERMISSION_GRANTED

    private companion object {
        const val TAG = "DeskViewModel"
        const val TASKS_REFRESH_MILLIS = 5L * 60 * 1000
    }
}
