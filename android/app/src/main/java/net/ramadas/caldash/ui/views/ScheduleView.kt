package net.ramadas.caldash.ui.views

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import net.ramadas.caldash.ui.components.LocalFormats
import net.ramadas.caldash.ui.components.TaskMark
import net.ramadas.caldash.ui.components.WeatherIcon
import net.ramadas.caldash.ui.components.card
import net.ramadas.caldash.ui.components.pressable
import net.ramadas.caldash.ui.theme.Caldash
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
) {
    val c = Caldash.colors
    val f = LocalFormats.current
    val grouped = remember(events, today, startDay, now) {
        (0 until days).map { startDay.plusDays(it.toLong()) }
            .map { d -> d to events.filter { it.occursOn(d) && (d != today || it.allDay || it.end.isAfter(now)) } }
            .filter { (d, l) -> l.isNotEmpty() || d == startDay }
    }
    val timeColumn = timeColumnWidth()
    val headerBackground = c.textPrimary.copy(alpha = if (c.isDark) 0.08f else 0.02f).compositeOver(c.surface)
    Box(modifier.card()) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 8.dp.spaced()),
        ) {
            grouped.forEachIndexed { index, (date, list) ->
                stickyHeader(key = "h$date") {
                    Row(
                        Modifier.fillMaxWidth()
                            .background(headerBackground)
                            .drawBehind {
                                val stroke = 1.dp.toPx()
                                if (index > 0) drawLine(c.outline, Offset(0f, 0f), Offset(size.width, 0f), stroke)
                                drawLine(c.outline, Offset(0f, size.height), Offset(size.width, size.height), stroke)
                            }
                            .padding(horizontal = 16.dp.spaced(), vertical = 10.dp.spaced()),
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
                    list.forEachIndexed { i, e ->
                        item(key = "r$date-${e.key}") {
                            Column {
                                ScheduleRow(e, date, today, timeColumn, onEvent)
                                if (i < list.lastIndex) Box(Modifier.padding(start = 32.dp.spaced() + timeColumn).fillMaxWidth().height(1.dp).background(c.outline))
                            }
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
