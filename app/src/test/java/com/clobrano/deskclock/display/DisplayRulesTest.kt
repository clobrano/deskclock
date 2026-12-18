package com.clobrano.deskclock.display

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class DisplayRulesTest {
    private val start = 23 * 60
    private val end = 7 * 60

    @Test
    fun nightWrapsPastMidnight() {
        assertFalse(DisplayRules.isNight(LocalTime.of(22, 59), start, end))
        assertTrue(DisplayRules.isNight(LocalTime.of(23, 0), start, end))
        assertTrue(DisplayRules.isNight(LocalTime.of(3, 0), start, end))
        assertTrue(DisplayRules.isNight(LocalTime.of(6, 59), start, end))
        assertFalse(DisplayRules.isNight(LocalTime.of(7, 0), start, end))
        assertFalse(DisplayRules.isNight(LocalTime.of(12, 0), start, end))
    }

    @Test
    fun nightWithinOneDay() {
        assertTrue(DisplayRules.isNight(LocalTime.of(1, 30), 60, 6 * 60))
        assertFalse(DisplayRules.isNight(LocalTime.of(0, 30), 60, 6 * 60))
        assertFalse(DisplayRules.isNight(LocalTime.of(6, 0), 60, 6 * 60))
    }

    @Test
    fun equalStartAndEndMeansNoNight() {
        assertFalse(DisplayRules.isNight(LocalTime.of(23, 0), start, start))
    }

    @Test
    fun disabledNightModeIsNeverNight() {
        val t = ZonedDateTime.of(2026, 12, 17, 2, 0, 0, 0, ZoneId.of("Europe/Rome"))
        assertTrue(DisplayRules.isNight(t, DisplayPrefs()))
        assertFalse(DisplayRules.isNight(t, DisplayPrefs(nightEnabled = false)))
    }

    @Test
    fun burnInOffsetMovesEveryFewMinutesAndStaysSmall() {
        val zone = ZoneId.of("Europe/Rome")
        val base = ZonedDateTime.of(2026, 12, 17, 12, 0, 0, 0, zone)
        val offsets = (0 until 60).map { DisplayRules.burnInOffset(base.plusMinutes(it.toLong()), true) }
        // Constant within a step, different from one step to the next.
        assertEquals(offsets[0], offsets[2])
        assertNotEquals(offsets[2], offsets[3])
        assertTrue(offsets.all { (x, y) -> x in -4..4 && y in -4..4 })
        assertTrue(offsets.toSet().size > 5)
    }

    @Test
    fun burnInOffsetOffIsZero() {
        val t = ZonedDateTime.of(2026, 12, 17, 12, 4, 0, 0, ZoneId.of("Europe/Rome"))
        assertEquals(0 to 0, DisplayRules.burnInOffset(t, false))
    }
}
