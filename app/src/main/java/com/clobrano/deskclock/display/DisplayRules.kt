package com.clobrano.deskclock.display

import java.time.LocalTime
import java.time.ZonedDateTime

/** Night mode and burn-in settings. Times are minutes since midnight. */
data class DisplayPrefs(
    val nightEnabled: Boolean = true,
    val nightStartMinute: Int = 23 * 60,
    val nightEndMinute: Int = 7 * 60,
    val burnInShift: Boolean = true,
    val blinkColon: Boolean = true,
    val showSeconds: Boolean = false,
)

/** Pure rules for F9, unit tested. */
object DisplayRules {

    /**
     * Whether [time] falls in the night window [start, end). The window may wrap past midnight
     * (23:00–07:00). Equal start and end means no night at all.
     */
    fun isNight(time: LocalTime, startMinute: Int, endMinute: Int): Boolean {
        val m = time.hour * 60 + time.minute
        return when {
            startMinute == endMinute -> false
            startMinute < endMinute -> m in startMinute until endMinute
            else -> m >= startMinute || m < endMinute
        }
    }

    fun isNight(now: ZonedDateTime, prefs: DisplayPrefs): Boolean =
        prefs.nightEnabled && isNight(now.toLocalTime(), prefs.nightStartMinute, prefs.nightEndMinute)

    /** How often the layout moves, in minutes. */
    const val SHIFT_EVERY_MINUTES = 3L

    /**
     * Offsets (in dp) the whole layout cycles through, a few pixels around the centre, so no
     * pixel shows the same thing for long.
     */
    private val SHIFTS = listOf(
        0 to 0, 4 to 2, 2 to -4, -4 to -2, -2 to 4, 4 to -4, -4 to 4, 0 to -4, 0 to 4, -4 to 0, 4 to 0,
    )

    /** The layout offset in dp for [now]; (0, 0) when the shift is off. */
    fun burnInOffset(now: ZonedDateTime, enabled: Boolean): Pair<Int, Int> {
        if (!enabled) return 0 to 0
        val step = now.toEpochSecond() / 60 / SHIFT_EVERY_MINUTES
        return SHIFTS[Math.floorMod(step, SHIFTS.size.toLong()).toInt()]
    }

    fun formatMinute(minute: Int): String = "%02d:%02d".format(minute / 60, minute % 60)
}
