package net.ramadas.caldash.ui.views

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import net.ramadas.caldash.R
import net.ramadas.caldash.data.CalendarEvent
import net.ramadas.caldash.data.DailyForecast
import net.ramadas.caldash.data.settings.TemperatureUnit
import net.ramadas.caldash.ui.DashboardRules
import net.ramadas.caldash.ui.components.EventChip
import net.ramadas.caldash.ui.components.LocalFormats
import net.ramadas.caldash.ui.components.TaskMark
import net.ramadas.caldash.ui.components.WeatherIcon
import net.ramadas.caldash.ui.components.card
import net.ramadas.caldash.ui.components.pressable
import net.ramadas.caldash.ui.theme.Caldash
import net.ramadas.caldash.ui.theme.legibleOn
import net.ramadas.caldash.ui.theme.spaced
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

/**
 * Width of the time column: just wide enough for a start time (e.g. "22:48" or "10:48 PM") and the longest
 * word of "All day" in the current locale and font size, plus a gap that is narrower in Compact density.
 * Longer labels such as "From 10:00" wrap at the space.
 */
@Composable
private fun timeColumnWidth(): Dp {
    val f = LocalFormats.current
    val measurer = rememberTextMeasurer()
    val time = MaterialTheme.typography.titleMedium
    val label = MaterialTheme.typography.titleSmall
    val sample = f.time(LocalTime.of(22, 48))
    val allDay = stringResource(R.string.all_day)
    val density = LocalDensity.current
    val text = remember(sample, allDay, time, label, density) {
        val widest = maxOf(
            measurer.measure(sample, time).size.width,
            allDay.split(' ').maxOf { measurer.measure(it, label).size.width },
        )
        with(density) { widest.toDp() }
    }
    return text + 10.dp.spaced()
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ScheduleView(
    today: LocalDate,
    startDay: LocalDate,
    now: Instant,
    days: Int,
    events: List<CalendarEvent>,
    forecast: Map<LocalDate, DailyForecast>,
    unit: TemperatureUnit,
    onEvent: (CalendarEvent) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    collapseOverdue: Boolean = false,
    listState: LazyListState = rememberLazyListState(),
    expandedOverdueDate: String? = null,
    onExpandedOverdueDateChange: (String?) -> Unit = {},
) {
    val c = Caldash.colors
    val f = LocalFormats.current
    val byDay = remember(events, startDay, days) { DashboardRules.eventsByDay(events, startDay, days) }
    val grouped = remember(byDay, today, startDay, now, days, collapseOverdue) {
        (0 until days).map { startDay.plusDays(it.toLong()) }
            .map { d ->
                val entries = byDay[d].orEmpty()
                d to if (d == today) entries.filter { it.allDay || it.end.isAfter(now) } else entries
            }
            .filter { (d, l) -> l.isNotEmpty() || d == startDay }
            .map { (date, entries) ->
                val (other, overdue) = if (collapseOverdue) DashboardRules.splitScheduleOverdue(entries, date, today) else entries to emptyList()
                Triple(date, other, overdue)
            }
    }
    val timeColumn = timeColumnWidth()
    val headerBackground = c.textPrimary.copy(alpha = if (c.isDark) 0.08f else 0.02f).compositeOver(c.surface)
    BoxWithConstraints(modifier.card()) {
        val columns = if (compact && maxWidth >= 280.dp * LocalDensity.current.fontScale) 2 else 1
        LazyColumn(
            Modifier.fillMaxSize(),
            state = listState,
            contentPadding = PaddingValues(bottom = 8.dp.spaced()),
        ) {
            grouped.forEachIndexed { index, (date, other, overdue) ->
                val expanded = expandedOverdueDate == date.toString()
                val remaining = (overdue.size - 3).coerceAtLeast(0)
                val list = other + if (expanded) overdue else overdue.take(3)
                stickyHeader(key = "h$date") {
                    Row(
                        Modifier.fillMaxWidth()
                            .background(headerBackground)
                            .drawBehind {
                                val stroke = 1.dp.toPx()
                                if (index > 0) drawLine(c.outline, Offset(0f, 0f), Offset(size.width, 0f), stroke)
                                drawLine(c.outline, Offset(0f, size.height), Offset(size.width, size.height), stroke)
                            }
                            .padding(horizontal = (if (compact) 10.dp else 16.dp).spaced(), vertical = (if (compact) 5.dp else 10.dp).spaced()),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val label = when (date) {
                            today -> stringResource(R.string.today)
                            today.plusDays(1) -> stringResource(R.string.tomorrow)
                            else -> f.format(f.weekdayLong, date)
                        }
                        Text(
                            label,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = when (date) {
                                today -> c.today
                                today.plusDays(1) -> c.accent
                                else -> c.textPrimary
                            },
                        )
                        Spacer(Modifier.width(10.dp.spaced()))
                        Text(f.format(f.dayMonthFull, date), style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
                        Spacer(Modifier.weight(1f))
                        forecast[date]?.let { fc ->
                            WeatherIcon(fc.condition, size = 22.dp)
                            Text(
                                "${f.temperature(fc.max, unit)} / ${f.temperature(fc.min, unit)}",
                                style = MaterialTheme.typography.labelMedium, color = c.textSecondary,
                                modifier = Modifier.padding(start = 6.dp),
                            )
                        }
                    }
                }
                if (list.isEmpty()) {
                    item(key = "e$date") {
                        Text(
                            stringResource(R.string.nothing_planned),
                            modifier = Modifier.padding(horizontal = 16.dp.spaced(), vertical = 14.dp.spaced()),
                            style = MaterialTheme.typography.bodyLarge,
                            color = c.textSecondary,
                        )
                    }
                } else {
                    // Keep each lazy item's key and entries the same in both Caldash orientations.
                    val entriesPerItem = if (collapseOverdue) 2 else 1
                    list.chunked(entriesPerItem).forEach { entries ->
                        item(key = "r$date-${entries.first().key}") {
                            Column {
                                if (compact) {
                                    entries.chunked(columns).forEach { row ->
                                        Row(
                                            Modifier.padding(horizontal = 8.dp.spaced(), vertical = 3.dp.spaced()),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp.spaced()),
                                        ) {
                                            row.forEach { event ->
                                                EventChip(
                                                    event, Modifier.weight(1f).heightIn(min = 48.dp),
                                                    timeLabel = when {
                                                        event.allDay -> null
                                                        event.startDate != event.endDate && date == event.startDate -> stringResource(R.string.from_time, f.time(event.start))
                                                        event.startDate != event.endDate && date == event.endDate -> stringResource(R.string.until_time, f.time(event.end))
                                                        event.startDate == date -> f.time(event.start)
                                                        else -> null
                                                    },
                                                    compact = true,
                                                    today = today,
                                                    maxTitleLines = 2,
                                                ) { onEvent(event) }
                                            }
                                            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                                        }
                                    }
                                } else {
                                    entries.forEach { e ->
                                        ScheduleRow(e, date, today, timeColumn, onEvent)
                                        if (e.key != list.last().key) Box(Modifier.padding(start = 32.dp.spaced() + timeColumn).fillMaxWidth().height(1.dp).background(c.outline))
                                    }
                                }
                            }
                        }
                    }
                }
                if (remaining > 0) {
                    item(key = "more$date") {
                        TextButton(
                            onClick = { onExpandedOverdueDateChange(if (expanded) null else date.toString()) },
                            modifier = Modifier.padding(horizontal = 8.dp.spaced()),
                        ) {
                            Text(
                                if (expanded) stringResource(R.string.schedule_show_fewer) else stringResource(R.string.schedule_show_more, remaining),
                                color = c.accent.legibleOn(c.surface),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScheduleRow(e: CalendarEvent, date: LocalDate, today: LocalDate, timeColumn: Dp, onEvent: (CalendarEvent) -> Unit) {
    val c = Caldash.colors
    val f = LocalFormats.current
    Row(
        Modifier.fillMaxWidth().pressable { onEvent(e) }.padding(horizontal = 16.dp.spaced(), vertical = 12.dp.spaced()),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.width(timeColumn)) {
            when {
                e.task != null -> TaskMark(e, today, stackOverdue = true)
                e.allDay || (e.startDate != date && e.endDate != date) ->
                    Text(stringResource(R.string.all_day), style = MaterialTheme.typography.titleSmall, color = c.textSecondary)
                e.startDate != e.endDate && date == e.startDate ->
                    Text(stringResource(R.string.from_time, f.time(e.start)), style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                e.startDate != e.endDate && date == e.endDate ->
                    Text(stringResource(R.string.until_time, f.time(e.end)), style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                else -> {
                    Text(f.time(e.start), style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                    Text(f.time(e.end), style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                }
            }
        }
        Box(Modifier.width(5.dp).height(40.dp).clip(RoundedCornerShape(3.dp)).background(Color(e.color)))
        Spacer(Modifier.width(14.dp.spaced()))
        Column(Modifier.weight(1f)) {
            Text(
                e.title.ifBlank { stringResource(R.string.untitled_event) }, style = MaterialTheme.typography.titleMedium,
                color = if (e.task?.completed == true) c.textSecondary else c.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                textDecoration = if (e.task?.completed == true) TextDecoration.LineThrough else null,
            )
            val sub = listOfNotNull(e.location, e.calendarName).joinToString("  ·  ")
            Text(sub, style = MaterialTheme.typography.bodyMedium, color = c.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
