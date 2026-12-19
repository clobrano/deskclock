package com.clobrano.deskclock.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clobrano.deskclock.TasksState
import com.clobrano.deskclock.agenda.AgendaBuilder
import com.clobrano.deskclock.agenda.AgendaEvent
import com.clobrano.deskclock.agenda.AgendaUi
import com.clobrano.deskclock.agenda.Marker
import com.clobrano.deskclock.agenda.TimedItem
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

private val hhmm = DateTimeFormatter.ofPattern("HH:mm")

private val TitleSize = 22.sp
private val LabelSize = 15.sp

@Composable
fun AgendaPanel(
    now: ZonedDateTime,
    agenda: AgendaUi?,
    tasks: TasksState,
    modifier: Modifier = Modifier,
) {
    val zone = now.zone
    val today = now.toLocalDate()
    val rows = buildList {
        if (agenda != null) {
            if (agenda.allDay.isNotEmpty()) {
                add(FitRow(counts = false) { Label("ALL DAY", DeskColors.Secondary) })
                agenda.allDay.forEach { e -> add(FitRow { EventRow(e.color) { Title(e.title) } }) }
                add(FitRow(counts = false) { Divider() })
            }
            // All of today's events stay listed; ended ones are dimmed and, if space runs
            // out, are the first to give way so upcoming events stay visible.
            agenda.timed.forEach { item ->
                add(FitRow(droppable = item.marker == Marker.ENDED) { TimedRow(item, zone) })
            }
            if (agenda.nothingLeftToday) {
                add(FitRow(counts = false) {
                    Text("Nothing else today", color = DeskColors.Secondary, fontSize = TitleSize,
                        modifier = Modifier.padding(vertical = 6.dp))
                })
                agenda.tomorrowFirst?.let { e ->
                    add(FitRow(counts = false) { TomorrowRow(e, zone) })
                }
            }
        }
        when (tasks) {
            is TasksState.Ready -> if (tasks.tasks.isNotEmpty()) {
                add(FitRow(counts = false) { Divider() })
                add(FitRow(counts = false) { Label("TASKS", DeskColors.Secondary) })
                tasks.tasks.forEach { t ->
                    add(FitRow {
                        val overdue = t.isOverdue(today)
                        EventRow(if (overdue) DeskColors.Overdue else DeskColors.Dim) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("○ ", color = DeskColors.Secondary, fontSize = TitleSize)
                                Title(t.title, Modifier.weight(1f, fill = false))
                                if (overdue) {
                                    Spacer(Modifier.width(8.dp))
                                    Text("overdue", color = DeskColors.Overdue, fontSize = LabelSize)
                                }
                            }
                        }
                    })
                }
            }
            is TasksState.NeedsSignIn -> {
                add(FitRow(counts = false) { Divider() })
                add(FitRow(counts = false) {
                    Label("Tasks: sign in again from settings (long press)", DeskColors.Dim)
                })
            }
            is TasksState.Error -> {
                add(FitRow(counts = false) { Divider() })
                add(FitRow(counts = false) { Label("Tasks unavailable", DeskColors.Dim) })
            }
            TasksState.Disabled, TasksState.Loading -> Unit
        }
    }

    FittingColumn(
        rows = rows,
        modifier = modifier,
        earlier = { dropped ->
            Text("$dropped earlier", color = DeskColors.Dim, fontSize = LabelSize,
                modifier = Modifier.padding(vertical = 4.dp))
        },
    ) { hidden ->
        Text("+$hidden more", color = DeskColors.Secondary, fontSize = LabelSize,
            modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun TimedRow(item: TimedItem, zone: java.time.ZoneId) {
    val e = item.event
    val start = e.begin.atZone(zone).format(hhmm)
    val end = e.end.atZone(zone).format(hhmm)
    when (item.marker) {
        Marker.ENDED -> EventRow(Color(e.color).copy(alpha = 0.35f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(start, color = DeskColors.Dim, fontSize = TitleSize,
                    style = TextStyle(fontFeatureSettings = "tnum"))
                Spacer(Modifier.width(12.dp))
                Title(e.title, color = DeskColors.Dim)
            }
        }
        Marker.NOW -> EventRow(e.color, highlight = DeskColors.Now) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Label("NOW", DeskColors.Now, bold = true)
                    Spacer(Modifier.width(10.dp))
                    Label("$start–$end", DeskColors.Secondary)
                }
                Title(e.title, bold = true)
            }
        }
        Marker.NEXT -> EventRow(e.color, highlight = DeskColors.Next) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Label("NEXT", DeskColors.Next, bold = true)
                    Spacer(Modifier.width(10.dp))
                    Label(start, DeskColors.Secondary)
                    item.minutesUntil?.let {
                        Spacer(Modifier.width(8.dp))
                        Label(AgendaBuilder.relative(it), DeskColors.Next)
                    }
                }
                Title(e.title)
            }
        }
        Marker.NONE -> EventRow(e.color) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(start, color = DeskColors.Secondary, fontSize = TitleSize,
                    style = TextStyle(fontFeatureSettings = "tnum"))
                Spacer(Modifier.width(12.dp))
                Title(e.title)
            }
        }
    }
}

@Composable
private fun TomorrowRow(e: AgendaEvent, zone: java.time.ZoneId) {
    val text = if (e.allDay) "Tomorrow: ${e.title}"
    else "Tomorrow ${e.begin.atZone(zone).format(hhmm)}  ${e.title}"
    Text(text, color = DeskColors.Dim, fontSize = LabelSize, maxLines = 1,
        overflow = TextOverflow.Ellipsis)
}

/** A row with a thin strip in the calendar's colour on its left. */
@Composable
private fun EventRow(
    color: Int,
    highlight: Color? = null,
    content: @Composable () -> Unit,
) = EventRow(Color(color), highlight, content)

@Composable
private fun EventRow(
    color: Color,
    highlight: Color? = null,
    content: @Composable () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .padding(vertical = 5.dp),
    ) {
        Box(
            Modifier
                .width(4.dp)
                .fillMaxHeight()
                .background(if (color.alpha == 0f) color.copy(alpha = 1f) else color),
        )
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f)) { content() }
    }
}

@Composable
private fun Title(
    text: String,
    modifier: Modifier = Modifier,
    bold: Boolean = false,
    color: Color = DeskColors.Primary,
) {
    Text(
        text,
        modifier = modifier,
        color = color,
        fontSize = TitleSize,
        fontWeight = if (bold) FontWeight.Medium else FontWeight.Normal,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun Label(text: String, color: Color, bold: Boolean = false) {
    Text(
        text,
        color = color,
        fontSize = LabelSize,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        letterSpacing = 1.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun Divider() {
    Box(
        Modifier
            .padding(vertical = 6.dp)
            .fillMaxWidth()
            .height(1.dp)
            .background(DeskColors.Divider),
    )
}
