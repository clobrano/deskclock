package com.clobrano.deskclock.ui

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.clobrano.deskclock.TasksState
import com.clobrano.deskclock.agenda.AgendaUi
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * The main display: a big clock and today's agenda. Landscape puts the clock in the left
 * two-thirds; portrait stacks the clock above the agenda. Long press opens settings.
 */
@Composable
fun ClockScreen(
    now: ZonedDateTime,
    hasCalendarPermission: Boolean,
    agenda: AgendaUi?,
    tasks: TasksState,
    onGrantPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    night: Boolean = false,
    burnInOffset: Pair<Int, Int> = 0 to 0,
) {
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(DeskColors.Background)
            .pointerInput(Unit) { detectTapGestures(onLongPress = { onOpenSettings() }) }
            .padding(24.dp)
            // F9: move everything a few pixels every few minutes against OLED burn-in.
            .offset(burnInOffset.first.dp, burnInOffset.second.dp),
    ) {
        val landscape = maxWidth > maxHeight
        if (night) {
            // F9: night mode shows only a dim clock.
            ClockFace(
                now, Modifier.fillMaxSize(),
                clockColor = DeskColors.NightClock, dateColor = DeskColors.NightDate,
            )
        } else if (!hasCalendarPermission) {
            Column(Modifier.fillMaxSize()) {
                ClockFace(now, Modifier.weight(1f).fillMaxWidth())
                PermissionNote(onGrantPermission)
            }
        } else if (landscape) {
            Row(Modifier.fillMaxSize()) {
                ClockFace(now, Modifier.weight(2f).fillMaxHeight())
                Spacer(Modifier.width(24.dp))
                AgendaPanel(now, agenda, tasks, Modifier.weight(1f).fillMaxHeight())
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                ClockFace(now, Modifier.weight(1f).fillMaxWidth())
                Spacer(Modifier.height(16.dp))
                AgendaPanel(now, agenda, tasks, Modifier.weight(1.3f).fillMaxWidth())
            }
        }
    }
}

private val tabular = "tnum"

@Composable
fun ClockFace(
    now: ZonedDateTime,
    modifier: Modifier = Modifier,
    clockColor: Color = DeskColors.Clock,
    dateColor: Color = DeskColors.Secondary,
) {
    val locale = Locale.getDefault()
    val time = now.format(DateTimeFormatter.ofPattern("HH:mm"))
    val datePattern = DateFormat.getBestDateTimePattern(locale, "EEEEdMMMM")
    val date = now.format(DateTimeFormatter.ofPattern(datePattern, locale))
        .replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }

    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        // "HH:MM" in tabular digits is about 2.8 em wide; leave room for the date line.
        val clockSize = min(maxWidth / 2.9f, maxHeight * 0.6f)
        val dateSize = clockSize * 0.13f
        val density = LocalDensity.current
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = time,
                color = clockColor,
                maxLines = 1,
                softWrap = false,
                style = TextStyle(
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.Normal,
                    fontSize = with(density) { clockSize.toSp() },
                    lineHeight = with(density) { (clockSize * 1.05f).toSp() },
                    fontFeatureSettings = tabular,
                    textAlign = TextAlign.Center,
                ),
            )
            Text(
                text = date,
                color = dateColor,
                maxLines = 1,
                style = TextStyle(fontSize = with(density) { dateSize.toSp() }),
            )
        }
    }
}

@Composable
private fun PermissionNote(onGrant: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "Calendar access is off, so only the clock is shown.",
            color = DeskColors.Secondary,
            fontSize = 16.sp,
        )
        Spacer(Modifier.width(16.dp))
        OutlinedButton(onClick = onGrant) { Text("Grant calendar access") }
    }
}
