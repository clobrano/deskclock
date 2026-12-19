package com.clobrano.deskclock.agenda

import java.time.Instant
import java.time.LocalDate

/** One occurrence of a calendar event, as read from CalendarContract.Instances. */
data class AgendaEvent(
    val key: String,
    val title: String,
    val begin: Instant,
    val end: Instant,
    val allDay: Boolean,
    /** For all-day events: first day (inclusive) and last day (exclusive), as calendar dates. */
    val startDate: LocalDate? = null,
    val endDate: LocalDate? = null,
    val color: Int,
    val calendarId: Long,
)

/** A calendar the phone syncs, for the settings picker. */
data class CalendarInfo(
    val id: Long,
    val name: String,
    val account: String,
    val color: Int,
    val visible: Boolean,
)

/** ENDED events stay visible (dimmed) for the rest of the day. */
enum class Marker { ENDED, NOW, NEXT, NONE }

data class TimedItem(
    val event: AgendaEvent,
    val marker: Marker,
    /** Minutes until start, only set for the NEXT item. */
    val minutesUntil: Long? = null,
)

/** What the agenda panel shows at a given moment. */
data class AgendaUi(
    val allDay: List<AgendaEvent>,
    val timed: List<TimedItem>,
    /** Tomorrow's first event, shown dimmed when nothing is left today. */
    val tomorrowFirst: AgendaEvent?,
) {
    /** True when every timed event today has ended (or there were none). */
    val nothingLeftToday: Boolean get() = timed.all { it.marker == Marker.ENDED }
}
