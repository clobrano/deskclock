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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.clobrano.deskclock.TasksState
import com.clobrano.deskclock.agenda.AgendaUi
import kotlinx.coroutines.delay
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
    blinkColon: Boolean = false,
    showSeconds: Boolean = false,
    updateVersion: String? = null,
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
                now, Modifier.fillMaxSize(), blinkColon = blinkColon, showSeconds = showSeconds,
                clockColor = DeskColors.NightClock, dateColor = DeskColors.NightDate,
            )
        } else if (!hasCalendarPermission) {
            Column(Modifier.fillMaxSize()) {
                ClockFace(now, Modifier.weight(1f).fillMaxWidth(), blinkColon = blinkColon, showSeconds = showSeconds)
                PermissionNote(onGrantPermission)
            }
        } else if (landscape) {
            Row(Modifier.fillMaxSize()) {
                ClockFace(now, Modifier.weight(2f).fillMaxHeight(), blinkColon = blinkColon, showSeconds = showSeconds)
                Spacer(Modifier.width(24.dp))
                AgendaPanel(now, agenda, tasks, Modifier.weight(1f).fillMaxHeight())
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                ClockFace(now, Modifier.weight(1f).fillMaxWidth(), blinkColon = blinkColon, showSeconds = showSeconds)
                Spacer(Modifier.height(16.dp))
                AgendaPanel(now, agenda, tasks, Modifier.weight(1.3f).fillMaxWidth())
            }
        }
        if (updateVersion != null && !night) {
            // A quiet note in the corner; the update itself is in settings.
            Text(
                "Update $updateVersion available · long press",
                color = DeskColors.Dim,
                fontSize = 13.sp,
                modifier = Modifier.align(Alignment.BottomStart),
            )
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
    blinkColon: Boolean = false,
    showSeconds: Boolean = false,
) {
    val locale = Locale.getDefault()
    // Wall-clock time, updated every half second, only when something needs it.
    val millis = if (blinkColon || showSeconds) rememberHalfSecondTicks() else null
    val colonVisible = millis == null || !blinkColon || millis % 1000 < 500
    val seconds = millis?.let { "%02d".format((it / 1000) % 60) }
    // The colon is hidden by making it transparent, so the digits never move.
    val time = buildAnnotatedString {
        append(now.format(DateTimeFormatter.ofPattern("HH")))
        withStyle(SpanStyle(color = if (colonVisible) clockColor else Color.Transparent)) { append(":") }
        append(now.format(DateTimeFormatter.ofPattern("mm")))
    }
    val datePattern = DateFormat.getBestDateTimePattern(locale, "EEEEdMMMM")
    val date = now.format(DateTimeFormatter.ofPattern(datePattern, locale))
        .replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }

    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        // "HH:MM" in tabular digits is about 2.8 em wide; small seconds add about 0.4 em.
        // Leave room for the date line.
        val clockSize = min(maxWidth / if (showSeconds) 3.3f else 2.9f, maxHeight * 0.6f)
        val secondsSize = clockSize * 0.3f
        val dateSize = clockSize * 0.13f
        val density = LocalDensity.current
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Row {
            Text(
                modifier = Modifier.alignByBaseline(),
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
            if (showSeconds && seconds != null) {
                // Opt-in: small seconds after the minutes, sharing their baseline.
                Text(
                    modifier = Modifier.alignByBaseline().padding(start = clockSize * 0.04f),
                    text = seconds,
                    color = dateColor,
                    maxLines = 1,
                    softWrap = false,
                    style = TextStyle(
                        fontFamily = FontFamily.SansSerif,
                        fontSize = with(density) { secondsSize.toSp() },
                        fontFeatureSettings = tabular,
                    ),
                )
            }
          }
            Text(
                text = date,
                color = dateColor,
                maxLines = 1,
                style = TextStyle(fontSize = with(density) { dateSize.toSp() }),
            )
        }
    }
}

/**
 * The wall-clock time in epoch millis, updated on every half-second boundary: drives the
 * blinking colon (on for the first half of each second) and the optional seconds.
 */
@Composable
private fun rememberHalfSecondTicks(): Long {
    var millis by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            val nowMs = System.currentTimeMillis()
            millis = nowMs
            delay(500 - nowMs % 500)
        }
    }
    return millis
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
