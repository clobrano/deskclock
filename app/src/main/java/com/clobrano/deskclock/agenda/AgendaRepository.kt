package com.clobrano.deskclock.agenda

import android.content.ContentUris
import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Instances
import android.util.Log
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * Reads events from Android's calendar provider, which Google Calendar sync keeps up to date.
 * Nothing here touches the network.
 */
class AgendaRepository(context: Context) {
    private val resolver = context.applicationContext.contentResolver

    /** Emits once at start and again whenever anything in the calendar provider changes. */
    fun changes(): Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }

            override fun onChange(selfChange: Boolean, uri: Uri?) {
                trySend(Unit)
            }
        }
        try {
            resolver.registerContentObserver(CalendarContract.CONTENT_URI, true, observer)
        } catch (e: SecurityException) {
            Log.w(TAG, "Cannot observe calendar provider", e)
        }
        trySend(Unit)
        awaitClose { resolver.unregisterContentObserver(observer) }
    }.conflate()

    fun calendars(): List<CalendarInfo> {
        val projection = arrayOf(
            Calendars._ID,
            Calendars.CALENDAR_DISPLAY_NAME,
            Calendars.ACCOUNT_NAME,
            Calendars.CALENDAR_COLOR,
            Calendars.VISIBLE,
        )
        val result = mutableListOf<CalendarInfo>()
        resolver.query(
            Calendars.CONTENT_URI, projection, "${Calendars.SYNC_EVENTS} = 1", null,
            "${Calendars.ACCOUNT_NAME} ASC, ${Calendars.CALENDAR_DISPLAY_NAME} ASC",
        )?.use { c ->
            while (c.moveToNext()) {
                result += CalendarInfo(
                    id = c.getLong(0),
                    name = c.getString(1) ?: "(unnamed)",
                    account = c.getString(2) ?: "",
                    color = c.getInt(3),
                    visible = c.getInt(4) == 1,
                )
            }
        }
        return result
    }

    /**
     * Instances overlapping [day] in [zone].
     *
     * @param calendarIds the calendars chosen in settings, or null for every calendar that is
     *   visible in the phone's calendar app.
     */
    fun eventsOn(day: LocalDate, zone: ZoneId, calendarIds: Set<Long>?): List<AgendaEvent> {
        if (calendarIds != null && calendarIds.isEmpty()) return emptyList()

        val dayStart = day.atStartOfDay(zone).toInstant()
        val dayEnd = day.plusDays(1).atStartOfDay(zone).toInstant()

        // All-day instances are stored at UTC midnight, so query a day wider on each side
        // and filter precisely below.
        val builder = Instances.CONTENT_URI.buildUpon()
        ContentUris.appendId(builder, dayStart.toEpochMilli() - DAY_MILLIS)
        ContentUris.appendId(builder, dayEnd.toEpochMilli() + DAY_MILLIS)

        val projection = arrayOf(
            Instances._ID,
            Instances.EVENT_ID,
            Instances.TITLE,
            Instances.BEGIN,
            Instances.END,
            Instances.ALL_DAY,
            Instances.CALENDAR_ID,
            Instances.DISPLAY_COLOR,
        )
        val calendarFilter = if (calendarIds == null) {
            "${Instances.VISIBLE} = 1"
        } else {
            "${Instances.CALENDAR_ID} IN (${calendarIds.joinToString(",")})"
        }
        val selection = "$calendarFilter AND (${Instances.STATUS} IS NULL OR ${Instances.STATUS} != " +
            "${CalendarContract.Events.STATUS_CANCELED})"

        val result = mutableListOf<AgendaEvent>()
        resolver.query(builder.build(), projection, selection, null, "${Instances.BEGIN} ASC")?.use { c ->
            while (c.moveToNext()) {
                val begin = Instant.ofEpochMilli(c.getLong(3))
                val end = Instant.ofEpochMilli(c.getLong(4))
                val allDay = c.getInt(5) == 1
                val event = if (allDay) {
                    val startDate = begin.atZone(ZoneOffset.UTC).toLocalDate()
                    val endDate = end.atZone(ZoneOffset.UTC).toLocalDate()
                    if (!AgendaBuilder.allDayCovers(startDate, endDate, day)) continue
                    AgendaEvent(
                        key = "${c.getLong(0)}", title = c.getString(2).orEmpty().ifBlank { "(no title)" },
                        begin = begin, end = end, allDay = true,
                        startDate = startDate, endDate = endDate,
                        color = c.getInt(7), calendarId = c.getLong(6),
                    )
                } else {
                    if (!AgendaBuilder.timedOverlaps(begin, end, dayStart, dayEnd)) continue
                    AgendaEvent(
                        key = "${c.getLong(0)}", title = c.getString(2).orEmpty().ifBlank { "(no title)" },
                        begin = begin, end = end, allDay = false,
                        color = c.getInt(7), calendarId = c.getLong(6),
                    )
                }
                result += event
            }
        }
        return result
    }

    private companion object {
        const val TAG = "AgendaRepository"
        const val DAY_MILLIS = 24L * 60 * 60 * 1000
    }
}
