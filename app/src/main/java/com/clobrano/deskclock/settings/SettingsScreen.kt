package com.clobrano.deskclock.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Switch
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clobrano.deskclock.UpdateState
import com.clobrano.deskclock.agenda.CalendarInfo
import com.clobrano.deskclock.display.DisplayPrefs
import com.clobrano.deskclock.display.DisplayRules
import com.clobrano.deskclock.tasks.TaskList
import com.clobrano.deskclock.ui.DeskColors

/** F6: choose calendars and Google Tasks lists. Opened with a long press on the clock. */
@Composable
fun SettingsScreen(
    hasCalendarPermission: Boolean,
    calendars: List<CalendarInfo>,
    selectedCalendarIds: Set<Long>?,
    tasksEnabled: Boolean,
    taskLists: List<TaskList>,
    selectedTaskListIds: Set<String>?,
    taskListsError: String?,
    signInMessage: String?,
    onCalendarChecked: (Long, Boolean) -> Unit,
    onResetCalendars: () -> Unit,
    onTaskListChecked: (String, Boolean) -> Unit,
    onConnectTasks: () -> Unit,
    onDisconnectTasks: () -> Unit,
    onGrantPermission: () -> Unit,
    onDone: () -> Unit,
    displayPrefs: DisplayPrefs = DisplayPrefs(),
    onNightEnabled: (Boolean) -> Unit = {},
    onNightWindow: (Int, Int) -> Unit = { _, _ -> },
    onBurnInShift: (Boolean) -> Unit = {},
    onBlinkColon: (Boolean) -> Unit = {},
    onShowSeconds: (Boolean) -> Unit = {},
    currentVersion: String = "",
    checkUpdates: Boolean = true,
    update: UpdateState = UpdateState.Idle,
    onCheckUpdates: (Boolean) -> Unit = {},
    onCheckNow: () -> Unit = {},
    onDownloadUpdate: () -> Unit = {},
    onInstallUpdate: () -> Unit = {},
    onOpenReleasePage: (String) -> Unit = {},
    onSaveToDownloads: () -> Unit = {},
    updateMessage: String? = null,
) {
    // Which night-mode time is being edited: "start", "end" or null.
    var editing by remember { mutableStateOf<String?>(null) }
    editing?.let { which ->
        val initial = if (which == "start") displayPrefs.nightStartMinute else displayPrefs.nightEndMinute
        TimeDialog(
            title = if (which == "start") "Night starts at" else "Night ends at",
            initialMinute = initial,
            onDismiss = { editing = null },
            onConfirm = { minute ->
                if (which == "start") onNightWindow(minute, displayPrefs.nightEndMinute)
                else onNightWindow(displayPrefs.nightStartMinute, minute)
                editing = null
            },
        )
    }

    LazyColumn(
        Modifier
            .fillMaxSize()
            .background(DeskColors.Background)
            .padding(horizontal = 24.dp, vertical = 16.dp),
    ) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Settings", color = DeskColors.Primary, fontSize = 28.sp,
                    modifier = Modifier.weight(1f))
                Button(onClick = onDone) { Text("Done") }
            }
        }

        item { SectionHeader("Calendars") }
        if (!hasCalendarPermission) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Hint("Calendar access is off.", Modifier.weight(1f))
                    TextButton(onClick = onGrantPermission) { Text("Grant access") }
                }
            }
        } else if (calendars.isEmpty()) {
            item { Hint("No synced calendars found. Check that Google Calendar sync is on.") }
        } else {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Hint(
                        if (selectedCalendarIds == null) "Showing every calendar visible in your calendar app."
                        else "Showing the calendars ticked below.",
                        Modifier.weight(1f),
                    )
                    if (selectedCalendarIds != null) {
                        TextButton(onClick = onResetCalendars) { Text("Use defaults") }
                    }
                }
            }
            val byAccount = calendars.groupBy { it.account }
            byAccount.forEach { (account, list) ->
                item(key = "acct-$account") { AccountLabel(account) }
                items(list, key = { "cal-${it.id}" }) { cal ->
                    val checked = selectedCalendarIds?.contains(cal.id) ?: cal.visible
                    CheckRow(
                        label = cal.name,
                        color = Color(cal.color),
                        checked = checked,
                        onChecked = { onCalendarChecked(cal.id, it) },
                    )
                }
            }
        }

        item { SectionHeader("Display") }
        item {
            SwitchRow(
                label = "Blinking colon",
                detail = "Flash the colon between hours and minutes once per second.",
                checked = displayPrefs.blinkColon,
                onChecked = onBlinkColon,
            )
        }
        item {
            SwitchRow(
                label = "Show seconds",
                detail = "Small seconds after the minutes. Makes the clock a little smaller.",
                checked = displayPrefs.showSeconds,
                onChecked = onShowSeconds,
            )
        }
        item {
            SwitchRow(
                label = "Night mode",
                detail = "Dim to a low-contrast clock and hide the agenda.",
                checked = displayPrefs.nightEnabled,
                onChecked = onNightEnabled,
            )
        }
        if (displayPrefs.nightEnabled) {
            item {
                Row(Modifier.fillMaxWidth().padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Hint("From", Modifier.padding(end = 4.dp))
                    TextButton(onClick = { editing = "start" }) {
                        Text(DisplayRules.formatMinute(displayPrefs.nightStartMinute), fontSize = 17.sp)
                    }
                    Hint("to", Modifier.padding(horizontal = 4.dp))
                    TextButton(onClick = { editing = "end" }) {
                        Text(DisplayRules.formatMinute(displayPrefs.nightEndMinute), fontSize = 17.sp)
                    }
                }
            }
        }
        item {
            SwitchRow(
                label = "Burn-in protection",
                detail = "Move the whole display a few pixels every few minutes.",
                checked = displayPrefs.burnInShift,
                onChecked = onBurnInShift,
            )
        }

        item { SectionHeader("Google Tasks") }
        if (!tasksEnabled) {
            item {
                Hint(
                    "Show tasks due today or overdue below your events. This signs in to your " +
                        "Google account and reads tasks over the internet (read-only).",
                )
            }
            item {
                Button(onClick = onConnectTasks, modifier = Modifier.padding(vertical = 8.dp)) {
                    Text("Sign in with Google")
                }
            }
        } else {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Hint("Connected.", Modifier.weight(1f))
                    TextButton(onClick = onConnectTasks) { Text("Sign in again") }
                    TextButton(onClick = onDisconnectTasks) { Text("Turn off") }
                }
            }
            if (taskListsError != null) item { Hint(taskListsError, color = DeskColors.Overdue) }
            items(taskLists, key = { "tl-${it.id}" }) { list ->
                CheckRow(
                    label = list.title,
                    color = null,
                    checked = selectedTaskListIds?.contains(list.id) ?: true,
                    onChecked = { onTaskListChecked(list.id, it) },
                )
            }
        }
        if (signInMessage != null) item { Hint(signInMessage, color = DeskColors.Overdue) }

        item { SectionHeader("Updates") }
        item {
            SwitchRow(
                label = "Check for updates automatically",
                detail = "Looks for a new release on GitHub at start and every 12 hours.",
                checked = checkUpdates,
                onChecked = onCheckUpdates,
            )
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val status = when (update) {
                    UpdateState.Idle -> "Version $currentVersion."
                    UpdateState.Checking -> "Version $currentVersion. Checking…"
                    is UpdateState.UpToDate -> "Version $currentVersion is the latest."
                    is UpdateState.Available -> "Version ${update.release.version} is available (you have $currentVersion)."
                    is UpdateState.Downloading -> "Downloading ${update.release.version}" +
                        (update.progress?.let { " ${(it * 100).toInt()}%" } ?: "…")
                    is UpdateState.ReadyToInstall -> "Version ${update.release.version} is downloaded."
                    is UpdateState.Error -> update.message
                }
                Hint(
                    status, Modifier.weight(1f),
                    color = if (update is UpdateState.Error) DeskColors.Overdue else DeskColors.Secondary,
                )
                when (update) {
                    is UpdateState.Available -> {
                        TextButton(onClick = { onOpenReleasePage(update.release.pageUrl) }) { Text("What's new") }
                        Button(onClick = onDownloadUpdate) { Text("Download and install") }
                    }
                    is UpdateState.ReadyToInstall -> Button(onClick = onInstallUpdate) { Text("Install") }
                    is UpdateState.Downloading, UpdateState.Checking -> Unit
                    else -> TextButton(onClick = onCheckNow) { Text("Check now") }
                }
            }
        }
        val savable = when (update) {
            is UpdateState.Available, is UpdateState.UpToDate, is UpdateState.ReadyToInstall -> true
            else -> false
        }
        if (savable) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Hint(
                        "Or save the APK to Downloads and install it yourself, " +
                            "for example after uninstalling this app.",
                        Modifier.weight(1f),
                    )
                    TextButton(onClick = onSaveToDownloads) { Text("Save to Downloads") }
                }
            }
        }
        if (updateMessage != null) item { Hint(updateMessage) }

        item { Spacer(Modifier.padding(16.dp)) }
        item {
            Hint(
                "Calendar events are read on the phone and never leave it. " +
                    "Long press the clock to come back here.",
                color = DeskColors.Dim,
            )
        }
    }
}

@Composable
private fun SwitchRow(label: String, detail: String, checked: Boolean, onChecked: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onChecked(!checked) }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, color = DeskColors.Primary, fontSize = 17.sp)
            Text(detail, color = DeskColors.Secondary, fontSize = 14.sp)
        }
        Switch(checked = checked, onCheckedChange = onChecked)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(
    title: String,
    initialMinute: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    val state = rememberTimePickerState(
        initialHour = initialMinute / 60,
        initialMinute = initialMinute % 60,
        is24Hour = true,
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { TimePicker(state = state) },
        confirmButton = {
            TextButton(onClick = { onConfirm(state.hour * 60 + state.minute) }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text.uppercase(),
        color = DeskColors.Next,
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.sp,
        modifier = Modifier.padding(top = 24.dp, bottom = 8.dp),
    )
}

@Composable
private fun AccountLabel(text: String) {
    Text(text, color = DeskColors.Secondary, fontSize = 14.sp,
        modifier = Modifier.padding(top = 8.dp, bottom = 2.dp))
}

@Composable
private fun Hint(text: String, modifier: Modifier = Modifier, color: Color = DeskColors.Secondary) {
    Text(text, color = color, fontSize = 15.sp, modifier = modifier.padding(vertical = 4.dp))
}

@Composable
private fun CheckRow(label: String, color: Color?, checked: Boolean, onChecked: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onChecked(!checked) },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start,
    ) {
        Checkbox(checked = checked, onCheckedChange = onChecked)
        if (color != null) {
            Box(Modifier.size(12.dp).clip(CircleShape).background(color.copy(alpha = 1f)))
            Spacer(Modifier.width(10.dp))
        }
        Text(label, color = DeskColors.Primary, fontSize = 17.sp)
    }
}
