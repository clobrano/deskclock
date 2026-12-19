package com.clobrano.deskclock.agenda

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class AgendaBuilderTest {
    private val zone = ZoneId.of("Europe/Rome")
    private val day = LocalDate.of(2026, 12, 17)

    private fun at(h: Int, m: Int = 0, d: LocalDate = day): Instant =
        d.atTime(LocalTime.of(h, m)).atZone(zone).toInstant()

    private fun timed(title: String, from: Instant, to: Instant) =
        AgendaEvent(title, title, from, to, allDay = false, color = 0, calendarId = 1)

    private fun allDay(title: String) = AgendaEvent(
        title, title, Instant.EPOCH, Instant.EPOCH, allDay = true,
        startDate = day, endDate = day.plusDays(1), color = 0, calendarId = 1,
    )

    @Test
    fun marksNowAndNextAndKeepsEndedEvents() {
        val events = listOf(
            timed("Standup", at(16), at(16, 15)),
            timed("Breakfast", at(8), at(9)),
            timed("Design review", at(12), at(13)),
            timed("1:1", at(14, 30), at(15)),
        )
        val ui = AgendaBuilder.build(events, emptyList(), at(12, 24))

        assertEquals(listOf("Breakfast", "Design review", "1:1", "Standup"), ui.timed.map { it.event.title })
        assertEquals(listOf(Marker.ENDED, Marker.NOW, Marker.NEXT, Marker.NONE), ui.timed.map { it.marker })
        assertEquals(126L, ui.timed[2].minutesUntil)
        assertFalse(ui.nothingLeftToday)
        assertNull(ui.tomorrowFirst)
    }

    @Test
    fun allDayEventsComeSeparately() {
        val ui = AgendaBuilder.build(listOf(allDay("Team offsite"), timed("Gym", at(18, 30), at(19, 30))),
            emptyList(), at(10))
        assertEquals(listOf("Team offsite"), ui.allDay.map { it.title })
        assertEquals(listOf("Gym"), ui.timed.map { it.event.title })
        assertEquals(Marker.NEXT, ui.timed.single().marker)
    }

    @Test
    fun overlappingEventsCanBothBeNow() {
        val ui = AgendaBuilder.build(
            listOf(timed("A", at(9), at(11)), timed("B", at(10), at(12)), timed("C", at(13), at(14))),
            emptyList(), at(10, 30),
        )
        assertEquals(listOf(Marker.NOW, Marker.NOW, Marker.NEXT), ui.timed.map { it.marker })
    }

    @Test
    fun eventEndingNowCountsAsEnded() {
        val ui = AgendaBuilder.build(listOf(timed("A", at(9), at(10))), emptyList(), at(10))
        assertEquals(Marker.ENDED, ui.timed.single().marker)
        assertTrue(ui.nothingLeftToday)
    }

    @Test
    fun emptyDayShowsTomorrowFirst() {
        val tomorrow = day.plusDays(1)
        val ui = AgendaBuilder.build(
            listOf(timed("Done", at(8), at(9))),
            listOf(timed("Late", at(15, d = tomorrow), at(16, d = tomorrow)),
                timed("Early", at(9, d = tomorrow), at(10, d = tomorrow))),
            at(20),
        )
        assertTrue(ui.nothingLeftToday)
        // The finished event is still listed, dimmed.
        assertEquals(listOf(Marker.ENDED), ui.timed.map { it.marker })
        assertEquals("Early", ui.tomorrowFirst?.title)
    }

    @Test
    fun relativeTimes() {
        assertEquals("in 1 min", AgendaBuilder.relative(1))
        assertEquals("in 25 min", AgendaBuilder.relative(25))
        assertEquals("in 2h", AgendaBuilder.relative(120))
        assertEquals("in 1h 15m", AgendaBuilder.relative(75))
    }

    @Test
    fun minutesUntilRoundsUp() {
        assertEquals(1L, AgendaBuilder.minutesUntil(at(9).minusSeconds(10), at(9)))
        assertEquals(30L, AgendaBuilder.minutesUntil(at(8, 30), at(9)))
    }

    @Test
    fun allDayCoverage() {
        assertTrue(AgendaBuilder.allDayCovers(day, day.plusDays(1), day))
        assertFalse(AgendaBuilder.allDayCovers(day, day.plusDays(1), day.plusDays(1)))
        assertTrue(AgendaBuilder.allDayCovers(day.minusDays(2), day.plusDays(1), day))
        // Malformed zero-length all-day event still covers its start day.
        assertTrue(AgendaBuilder.allDayCovers(day, day, day))
    }

    @Test
    fun timedOverlap() {
        val start = at(0)
        val end = at(0, d = day.plusDays(1))
        // Crosses midnight from yesterday.
        assertTrue(AgendaBuilder.timedOverlaps(at(23, d = day.minusDays(1)), at(1), start, end))
        // Ends exactly at midnight: not today.
        assertFalse(AgendaBuilder.timedOverlaps(at(22, d = day.minusDays(1)), start, start, end))
        // Zero-length at midnight belongs to today.
        assertTrue(AgendaBuilder.timedOverlaps(start, start, start, end))
    }
}
