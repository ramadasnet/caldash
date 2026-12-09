package net.ramadas.caldash.ui.views

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import net.ramadas.caldash.R
import net.ramadas.caldash.data.CalendarEvent
import net.ramadas.caldash.data.CalendarInfo
import net.ramadas.caldash.ui.components.LocalFormats
import net.ramadas.caldash.ui.components.TaskMark
import net.ramadas.caldash.ui.components.card
import net.ramadas.caldash.ui.components.pressable
import net.ramadas.caldash.ui.theme.Caldash
import net.ramadas.caldash.ui.theme.spaced
import net.ramadas.caldash.ui.theme.chip
import androidx.compose.foundation.border
import net.ramadas.caldash.ui.theme.onColor
import java.time.Instant
import java.time.LocalDate

/** Skylight-style "profiles" view: one column per calendar for the selected day. */
@Composable
fun PerCalendarView(
    day: LocalDate,
    today: LocalDate,
    now: Instant,
    calendars: List<CalendarInfo>,
    events: List<CalendarEvent>,
    onEvent: (CalendarEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val byCalendar = remember(events, day) { events.filter { it.occursOn(day) }.groupBy { it.calendarId } }
    BoxWithConstraints(modifier.fillMaxSize()) {
        val minColumn = 220.dp * Caldash.textScale
        val fits = calendars.isEmpty() || maxWidth / calendars.size >= minColumn
        val rowModifier = if (fits) Modifier.fillMaxSize() else Modifier.fillMaxHeight().horizontalScroll(rememberScrollState())
        Row(rowModifier, horizontalArrangement = Arrangement.spacedBy(12.dp.spaced())) {
            calendars.forEach { cal ->
                val colModifier = if (fits) Modifier.weight(1f) else Modifier.width(minColumn)
                CalendarColumn(cal, byCalendar[cal.id].orEmpty(), now, day, today, onEvent, colModifier.fillMaxHeight())
            }
        }
    }
}

@Composable
private fun CalendarColumn(
    cal: CalendarInfo,
    events: List<CalendarEvent>,
    now: Instant,
    day: LocalDate,
    today: LocalDate,
    onEvent: (CalendarEvent) -> Unit,
    modifier: Modifier,
) {
    val c = Caldash.colors
    val f = LocalFormats.current
    val color = Color(cal.color)
    Column(modifier.card()) {
        Row(
            Modifier.fillMaxWidth().background(color).padding(horizontal = 14.dp.spaced(), vertical = 12.dp.spaced()),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(36.dp * Caldash.textScale).clip(CircleShape).background(color.onColor().copy(alpha = 0.22f)), contentAlignment = Alignment.Center) {
                Text(cal.name.take(1).uppercase(), style = MaterialTheme.typography.titleMedium, color = color.onColor(), fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(10.dp.spaced()))
            Column(Modifier.weight(1f)) {
                Text(cal.name, style = MaterialTheme.typography.titleMedium, color = color.onColor(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    androidx.compose.ui.res.pluralStringResource(R.plurals.event_count, events.size, events.size),
                    style = MaterialTheme.typography.labelMedium, color = color.onColor().copy(alpha = 0.8f),
                )
            }
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp.spaced()),
            verticalArrangement = Arrangement.spacedBy(8.dp.spaced()),
        ) {
            if (events.isEmpty()) {
                Text(
                    stringResource(R.string.nothing_planned),
                    style = MaterialTheme.typography.bodyLarge, color = c.textSecondary,
                    modifier = Modifier.padding(8.dp),
                )
            }
            events.forEach { e ->
                val past = (!e.allDay && e.end.isBefore(now)) || e.task?.completed == true
                val chip = c.chip(color)
                Row(
                    Modifier.fillMaxWidth()
                        .alpha(if (past) 0.5f else 1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(chip.background)
                        .then(if (chip.border != null) Modifier.border(1.dp, chip.border, RoundedCornerShape(12.dp)) else Modifier)
                        .pressable { onEvent(e) }
                        .padding(12.dp.spaced()),
                ) {
                    Box(Modifier.width(4.dp).height(36.dp).clip(RoundedCornerShape(2.dp)).background(color))
                    Spacer(Modifier.width(10.dp.spaced()))
                    Column {
                        if (e.task != null) TaskMark(e, today, onSolid = chip.solid)
                        else Text(f.eventTime(e, day), style = MaterialTheme.typography.labelMedium, color = chip.content.copy(alpha = 0.8f))
                        Text(
                            e.title.ifBlank { stringResource(R.string.untitled_event) },
                            style = MaterialTheme.typography.titleMedium, color = chip.content,
                            maxLines = 2, overflow = TextOverflow.Ellipsis,
                            textDecoration = if (e.task?.completed == true) androidx.compose.ui.text.style.TextDecoration.LineThrough else null,
                        )
                        e.location?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = chip.content.copy(alpha = 0.75f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
