package com.clobrano.deskclock.agenda

import java.time.Duration
import java.time.Instant
import java.time.LocalDate

/** Pure logic that turns raw instances into what the agenda shows. Unit tested. */
object AgendaBuilder {

    /**
     * @param today events overlapping today (both all-day and timed)
     * @param tomorrow events overlapping tomorrow, used for the empty-day preview
     */
    fun build(
        today: List<AgendaEvent>,
        tomorrow: List<AgendaEvent>,
        now: Instant,
    ): AgendaUi {
        val allDay = today.filter { it.allDay }.sortedWith(compareBy({ it.title.lowercase() }, { it.key }))

        // Every timed event of the day stays listed; ended ones are marked so they can be dimmed.
        val dayEvents = today
            .filter { !it.allDay }
            .sortedWith(compareBy({ it.begin }, { it.end }, { it.title.lowercase() }))

        val nextIndex = dayEvents.indexOfFirst { it.begin > now }
        val timed = dayEvents.mapIndexed { i, e ->
            when {
                effectiveEnd(e) <= now -> TimedItem(e, Marker.ENDED)
                e.begin <= now -> TimedItem(e, Marker.NOW)
                i == nextIndex -> TimedItem(e, Marker.NEXT, minutesUntil(now, e.begin))
                else -> TimedItem(e, Marker.NONE)
            }
        }

        val tomorrowFirst = if (timed.all { it.marker == Marker.ENDED }) {
            tomorrow.filter { !it.allDay }.minWithOrNull(compareBy({ it.begin }, { it.title }))
                ?: tomorrow.filter { it.allDay }.minByOrNull { it.title.lowercase() }
        } else null

        return AgendaUi(allDay, timed, tomorrowFirst)
    }

    /** Zero-length events stay visible for one minute after they start. */
    private fun effectiveEnd(e: AgendaEvent): Instant =
        if (e.end > e.begin) e.end else e.begin.plusSeconds(60)

    /** Whole minutes until [start], rounded up so "in 1 min" is shown until it starts. */
    fun minutesUntil(now: Instant, start: Instant): Long {
        val seconds = Duration.between(now, start).seconds
        return if (seconds <= 0) 0 else (seconds + 59) / 60
    }

    /** "in 25 min", "in 2h", "in 1h 15m". */
    fun relative(minutes: Long): String = when {
        minutes < 1 -> "now"
        minutes < 60 -> "in $minutes min"
        minutes % 60 == 0L -> "in ${minutes / 60}h"
        else -> "in ${minutes / 60}h ${minutes % 60}m"
    }

    /** Whether an all-day event, given by its dates (end exclusive), covers [day]. */
    fun allDayCovers(start: LocalDate, endExclusive: LocalDate, day: LocalDate): Boolean {
        val end = if (endExclusive > start) endExclusive else start.plusDays(1)
        return !day.isBefore(start) && day.isBefore(end)
    }

    /** Whether a timed event overlaps the half-open range [rangeStart, rangeEnd). */
    fun timedOverlaps(begin: Instant, end: Instant, rangeStart: Instant, rangeEnd: Instant): Boolean =
        if (end > begin) begin < rangeEnd && end > rangeStart
        else !begin.isBefore(rangeStart) && begin.isBefore(rangeEnd)
}
