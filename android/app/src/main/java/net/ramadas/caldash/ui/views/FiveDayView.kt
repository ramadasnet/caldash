package net.ramadas.caldash.ui.views

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import net.ramadas.caldash.data.CalendarEvent
import net.ramadas.caldash.ui.DashboardRules
import net.ramadas.caldash.data.DailyForecast
import net.ramadas.caldash.data.settings.TemperatureUnit
import net.ramadas.caldash.ui.components.EventChip
import net.ramadas.caldash.ui.components.LocalFormats
import net.ramadas.caldash.ui.components.WeatherIcon
import net.ramadas.caldash.ui.components.card
import net.ramadas.caldash.ui.components.pressable
import net.ramadas.caldash.ui.theme.Caldash
import net.ramadas.caldash.ui.theme.extraRoom
import net.ramadas.caldash.ui.theme.spaced
import net.ramadas.caldash.ui.theme.chip
import net.ramadas.caldash.ui.theme.todayBadge
import androidx.compose.foundation.border
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.max

private val TimeGutter = 52.dp

@Composable
fun FiveDayView(
    start: LocalDate,
    today: LocalDate,
    now: Instant,
    events: List<CalendarEvent>,
    forecast: Map<LocalDate, DailyForecast>,
    unit: TemperatureUnit,
    days: Int,
    onEvent: (CalendarEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Caldash.colors
    val f = LocalFormats.current
    val s = Caldash.textScale
    val gutter = TimeGutter * s
    val zone = ZoneId.systemDefault()
    val dates = (0 until days).map { start.plusDays(it.toLong()) }
    val perDay = remember(events, start, days) { DashboardRules.eventsByDay(events, start, days) }
    val timed = remember(perDay) { perDay.mapValues { (_, l) -> l.filter { !it.allDay && it.startDate == it.endDate } } }
    val allDay = remember(perDay) { perDay.mapValues { (_, l) -> l.filter { it.allDay || it.startDate != it.endDate } } }

    // Visible hour range adapts to the events, defaulting to 7:00–21:00.
    val firstHour = timed.values.flatten().minOfOrNull { it.start.atZone(zone).hour }?.coerceAtMost(7) ?: 7
    val lastHour = timed.values.flatten().maxOfOrNull {
        val end = it.end.atZone(zone)
        if (end.toLocalDate().isAfter(it.startDate)) 24
        else {
            val t = end.toLocalTime()
            if (t.minute > 0 || t.second > 0 || t.nano > 0) t.hour + 1 else t.hour
        }
    }?.coerceIn(21, 24) ?: 21

    Column(modifier.card().padding(top = 12.dp.spaced(), bottom = 4.dp.spaced())) {
        // Day headers
        Row(Modifier.fillMaxWidth().padding(end = 8.dp)) {
            Spacer(Modifier.width(gutter))
            dates.forEach { d ->
                val isToday = d == today
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            f.format(f.weekdayShort, d).trimEnd('.').uppercase(f.locale),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isToday) c.today else c.textSecondary,
                            fontWeight = FontWeight.Bold,
                        )
                        Box(
                            Modifier.size(32.dp * LocalDensity.current.fontScale).clip(CircleShape).background(if (isToday) c.todayBadge.background else Color.Transparent),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(d.dayOfMonth.toString(), style = MaterialTheme.typography.titleLarge, color = if (isToday) c.todayBadge.content else c.textPrimary)
                        }
                    }
                    forecast[d]?.let { fc ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
                            WeatherIcon(fc.condition, size = 20.dp)
                            Text(
                                "${f.temperature(fc.max, unit)} / ${f.temperature(fc.min, unit)}",
                                style = MaterialTheme.typography.labelSmall, color = c.textSecondary,
                                modifier = Modifier.padding(start = 4.dp),
                            )
                        }
                    }
                }
            }
        }
        // All-day strip
        if (allDay.values.any { it.isNotEmpty() }) {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp.spaced(), end = 8.dp).heightIn(max = 96.dp * s + extraRoom(24.dp))) {
                Spacer(Modifier.width(gutter))
                dates.forEach { d ->
                    Column(
                        Modifier.weight(1f).padding(horizontal = 3.dp.spaced()).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(3.dp.spaced()),
                    ) {
                        allDay[d].orEmpty().forEach { e -> EventChip(e, compact = true, today = today, onClick = { onEvent(e) }) }
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp.spaced()))
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val hours = lastHour - firstHour
            val hourHeight = max(56f * s, maxHeight.value / hours.coerceAtLeast(1)).dp
            val scroll = rememberScrollState()
            val density = LocalDensity.current
            LaunchedEffect(start, firstHour) {
                val nowHour = LocalTime.now().hour
                if (today in dates && nowHour > firstHour + 1) {
                    scroll.scrollTo(with(density) { (hourHeight * (nowHour - firstHour - 1)).roundToPx() })
                }
            }
            Row(Modifier.fillMaxWidth().verticalScroll(scroll).height(hourHeight * hours).padding(end = 8.dp)) {
                // Hour labels
                Box(Modifier.width(gutter).fillMaxHeight()) {
                    for (h in firstHour until lastHour) {
                        val label = f.clock(LocalDate.now().atTime(h, 0).atZone(zone).toInstant())
                        Text(
                            label,
                            style = MaterialTheme.typography.labelSmall,
                            color = c.textSecondary,
                            modifier = Modifier.offset(y = (hourHeight * (h - firstHour) - 7.dp * s).coerceAtLeast(0.dp)).padding(start = 10.dp),
                        )
                    }
                }
                dates.forEach { d ->
                    DayTimeline(
                        date = d,
                        events = timed[d].orEmpty(),
                        firstHour = firstHour,
                        hourHeight = hourHeight,
                        now = if (d == today) now else null,
                        zone = zone,
                        onEvent = onEvent,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                }
            }
        }
    }
}

@Composable
private fun DayTimeline(
    date: LocalDate,
    events: List<CalendarEvent>,
    firstHour: Int,
    hourHeight: Dp,
    now: Instant?,
    zone: ZoneId,
    onEvent: (CalendarEvent) -> Unit,
    modifier: Modifier,
) {
    val c = Caldash.colors
    val f = LocalFormats.current
    val s = Caldash.textScale
    val dayStart = date.atTime(firstHour, 0).atZone(zone).toInstant()
    val placements = remember(events) { TimelineLayout.place(events, { it.start }, { it.end }) }
    fun offsetOf(i: Instant): Dp = hourHeight * (Duration.between(dayStart, i).toMinutes().toFloat() / 60f)

    BoxWithConstraints(
        modifier.drawBehind {
            val step = hourHeight.toPx()
            var y = 0f
            while (y <= size.height) {
                drawLine(c.outline, Offset(0f, y), Offset(size.width, y), 1f)
                y += step
            }
            drawLine(c.outline, Offset(0f, 0f), Offset(0f, size.height), 1f)
        },
    ) {
        val width = maxWidth
        placements.forEach { p ->
            val e = p.item
            val top = offsetOf(maxOf(e.start, dayStart)).coerceAtLeast(0.dp)
            val height = (offsetOf(e.end) - top).coerceAtLeast(24.dp * s)
            val colWidth = width / p.columns
            val color = Color(e.color)
            val chip = c.chip(color)
            Column(
                Modifier
                    .offset(x = colWidth * p.column, y = top)
                    .width(colWidth)
                    .height(height)
                    .padding(horizontal = 2.dp.spaced(), vertical = 1.dp.spaced())
                    .clip(RoundedCornerShape(8.dp))
                    .background(chip.background)
                    .then(if (chip.border != null) Modifier.border(1.dp, chip.border, RoundedCornerShape(8.dp)) else Modifier)
                    .drawBehind { drawRect(color, size = size.copy(width = 4.dp.toPx())) }
                    .pressable { onEvent(e) }
                    .padding(start = 8.dp.spaced(), end = 4.dp.spaced(), top = 3.dp.spaced()),
            ) {
                Text(
                    e.title.ifBlank { "—" }, style = MaterialTheme.typography.labelLarge, color = chip.content,
                    maxLines = if (height > 48.dp * s) 2 else 1, overflow = TextOverflow.Ellipsis,
                )
                if (height > 40.dp * s) {
                    Text(f.time(e.start), style = MaterialTheme.typography.labelSmall, color = chip.content.copy(alpha = 0.75f), maxLines = 1)
                }
            }
        }
        if (now != null) {
            val y = offsetOf(now)
            if (y >= 0.dp) {
                Box(Modifier.offset(y = y - 1.dp).fillMaxWidth().height(2.dp).background(c.nowLine))
                Box(Modifier.offset(x = (-5).dp, y = y - 5.dp).size(10.dp).clip(CircleShape).background(c.nowLine))
            }
        }
    }
}
