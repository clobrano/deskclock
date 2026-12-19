package com.clobrano.deskclock.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.clobrano.deskclock.TasksState
import com.clobrano.deskclock.agenda.AgendaBuilder
import com.clobrano.deskclock.agenda.AgendaEvent
import com.clobrano.deskclock.tasks.TaskItem
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Renders the main screen with sample data to PNGs in app/build/screenshots, to check the layout
 * without a phone. Not a pixel-comparison test.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreenshotTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val zone = ZoneId.of("Europe/Rome")
    private val day = LocalDate.of(2026, 12, 17)
    private val now = ZonedDateTime.of(day, LocalTime.of(12, 24), zone)

    private fun at(h: Int, m: Int = 0): Instant = day.atTime(h, m).atZone(zone).toInstant()
    private fun ev(title: String, from: Instant, to: Instant, color: Long) =
        AgendaEvent(title, title, from, to, false, color = color.toInt(), calendarId = 1)

    private val events = listOf(
        AgendaEvent("off", "Team offsite", Instant.EPOCH, Instant.EPOCH, true, day, day.plusDays(1),
            0xFF7986CB.toInt(), 2),
        ev("Breakfast with Anna", at(8), at(9), 0xFFF4511E),
        ev("Design review", at(12), at(13), 0xFF33B679),
        ev("1:1 with Marco", at(14, 30), at(15), 0xFF039BE5),
        ev("Standup", at(16), at(16, 15), 0xFF039BE5),
        ev("Gym", at(18, 30), at(19, 30), 0xFFF4511E),
    )
    private val tasks = TasksState.Ready(
        listOf(
            TaskItem("1", "Pay electricity bill", day.minusDays(2), "My Tasks"),
            TaskItem("2", "Call the plumber", day, "My Tasks"),
        ),
    )

    private fun shoot(
        name: String,
        ticking: Boolean = false,
        content: @androidx.compose.runtime.Composable () -> Unit,
    ) {
        // A ticking clock never goes idle, so step frames by hand instead of waiting.
        if (ticking) compose.mainClock.autoAdvance = false
        compose.setContent { DeskClockTheme { content() } }
        if (ticking) repeat(5) { compose.mainClock.advanceTimeByFrame() } else compose.waitForIdle()
        val view = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        val dir = File("build/screenshots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    @Config(qualifiers = "w800dp-h400dp-land-xhdpi")
    fun landscape() = shoot("landscape") {
        ClockScreen(now, true, AgendaBuilder.build(events, emptyList(), now.toInstant()), tasks, {}, {})
    }

    @Test
    @Config(qualifiers = "w400dp-h800dp-port-xhdpi")
    fun portrait() = shoot("portrait") {
        ClockScreen(now, true, AgendaBuilder.build(events, emptyList(), now.toInstant()), tasks, {}, {})
    }

    @Test
    @Config(qualifiers = "w800dp-h400dp-land-xhdpi")
    fun overflow() {
        val many = (8..20).map { ev("Meeting $it", at(it, 30), at(it + 1), 0xFF8E24AA) }
        shoot("overflow") {
            ClockScreen(now, true, AgendaBuilder.build(many, emptyList(), now.toInstant()), tasks, {}, {})
        }
    }

    @Test
    @Config(qualifiers = "w800dp-h400dp-land-xhdpi")
    fun emptyDay() {
        val evening = ZonedDateTime.of(day, LocalTime.of(21, 5), zone)
        val tomorrow = listOf(ev("Dentist", at(9).plusSeconds(86_400), at(10).plusSeconds(86_400), 0xFF039BE5))
        shoot("empty-day") {
            ClockScreen(evening, true, AgendaBuilder.build(events.drop(1), tomorrow, evening.toInstant()),
                TasksState.Disabled, {}, {})
        }
    }

    @Test
    @Config(qualifiers = "w800dp-h400dp-land-xhdpi")
    fun night() {
        val late = ZonedDateTime.of(day, LocalTime.of(23, 42), zone)
        shoot("night") {
            ClockScreen(late, true, AgendaBuilder.build(events, emptyList(), late.toInstant()), tasks, {}, {},
                night = true, burnInOffset = 4 to -4)
        }
    }

    @Test
    @Config(qualifiers = "w800dp-h400dp-land-xhdpi")
    fun settings() = shoot("settings") {
        com.clobrano.deskclock.settings.SettingsScreen(
            hasCalendarPermission = true,
            calendars = listOf(
                com.clobrano.deskclock.agenda.CalendarInfo(1, "Personal", "me@example.com", 0xFF039BE5.toInt(), true),
            ),
            selectedCalendarIds = null,
            tasksEnabled = false, taskLists = emptyList(), selectedTaskListIds = null,
            taskListsError = null, signInMessage = null,
            onCalendarChecked = { _, _ -> }, onResetCalendars = {}, onTaskListChecked = { _, _ -> },
            onConnectTasks = {}, onDisconnectTasks = {}, onGrantPermission = {}, onDone = {},
        )
    }

    @Test
    @Config(qualifiers = "w800dp-h400dp-land-xhdpi")
    fun seconds() = shoot("seconds", ticking = true) {
        ClockScreen(now, true, AgendaBuilder.build(events, emptyList(), now.toInstant()), tasks, {}, {},
            blinkColon = true, showSeconds = true)
    }

    @Test
    @Config(qualifiers = "w800dp-h400dp-land-xhdpi")
    fun updateAvailable() = shoot("update-available") {
        ClockScreen(now, true, AgendaBuilder.build(events, emptyList(), now.toInstant()), tasks, {}, {},
            updateVersion = "0.4.0")
    }

    @Test
    @Config(qualifiers = "w600dp-h1400dp-port-mdpi")
    fun settingsUpdates() = shoot("settings-updates") {
        com.clobrano.deskclock.settings.SettingsScreen(
            hasCalendarPermission = true, calendars = emptyList(), selectedCalendarIds = null,
            tasksEnabled = false, taskLists = emptyList(), selectedTaskListIds = null,
            taskListsError = null, signInMessage = null,
            onCalendarChecked = { _, _ -> }, onResetCalendars = {}, onTaskListChecked = { _, _ -> },
            onConnectTasks = {}, onDisconnectTasks = {}, onGrantPermission = {}, onDone = {},
            currentVersion = "0.2.0",
            update = com.clobrano.deskclock.UpdateState.Available(
                com.clobrano.deskclock.update.ReleaseInfo("0.3.0", "v0.3.0", "https://x", "https://x.apk", 1),
            ),
        )
    }

    @Test
    @Config(qualifiers = "w800dp-h400dp-land-xhdpi")
    fun noPermission() = shoot("no-permission") {
        ClockScreen(now, false, null, TasksState.Disabled, {}, {})
    }
}
