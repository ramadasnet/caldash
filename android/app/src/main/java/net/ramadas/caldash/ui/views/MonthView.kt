package net.ramadas.caldash.ui.views

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.ramadas.caldash.ui.DashboardRules
import net.ramadas.caldash.R
import net.ramadas.caldash.data.CalendarEvent
import net.ramadas.caldash.data.DailyForecast
import net.ramadas.caldash.ui.DashboardViewModel
import net.ramadas.caldash.ui.components.EventChip
import net.ramadas.caldash.ui.components.LocalFormats
import net.ramadas.caldash.ui.components.WeatherIcon
import net.ramadas.caldash.ui.components.card
import net.ramadas.caldash.ui.theme.Caldash
import net.ramadas.caldash.ui.theme.extraRoom
import net.ramadas.caldash.ui.theme.spaced
import net.ramadas.caldash.ui.theme.todayBadge
import net.ramadas.caldash.ui.theme.todayCellOutline
import net.ramadas.caldash.ui.theme.todayCellTint
import net.ramadas.caldash.data.settings.ThemeStyle
import net.ramadas.caldash.data.settings.TemperatureUnit
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun MonthView(
    month: YearMonth,
    today: LocalDate,
    events: List<CalendarEvent>,
    forecast: Map<LocalDate, DailyForecast>,
    unit: TemperatureUnit,
    compact: Boolean,
    onEvent: (CalendarEvent) -> Unit,
    onDay: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Caldash.colors
    val f = LocalFormats.current
    val gridStart = DashboardViewModel.monthGridStart(month)
    val weeks = run {
        val last = month.atEndOfMonth()
        var n = 0
        while (gridStart.plusDays(7L * n) <= last) n++
        n
    }
    val byDay = remember(events, month) {
        (0 until weeks * 7).associate { i ->
            val d = gridStart.plusDays(i.toLong())
            d to events.filter { it.occursOn(d) }
        }
    }
    Column(modifier.card().padding(8.dp.spaced())) {
        Row(Modifier.fillMaxWidth().padding(bottom = 4.dp.spaced())) {
            for (i in 0 until 7) {
                val d = gridStart.plusDays(i.toLong())
                Text(
                    f.format(f.weekdayShort, d).trimEnd('.').uppercase(f.locale),
                    modifier = Modifier.weight(1f).padding(start = 8.dp.spaced()),
                    style = MaterialTheme.typography.labelMedium,
                    color = c.textSecondary,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            }
        }
        Column(Modifier.fillMaxSize()) {
            for (w in 0 until weeks) {
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    for (i in 0 until 7) {
                        val date = gridStart.plusDays((w * 7 + i).toLong())
                        DayCell(
                            date = date,
                            today = today,
                            inMonth = YearMonth.from(date) == month,
                            isToday = date == today,
                            isPast = date.isBefore(today),
                            events = byDay[date].orEmpty(),
                            forecast = forecast[date],
                            unit = unit,
                            compact = compact,
                            onEvent = onEvent,
                            onDay = { onDay(date) },
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCell(
    date: LocalDate,
    today: LocalDate,
    inMonth: Boolean,
    isToday: Boolean,
    isPast: Boolean,
    events: List<CalendarEvent>,
    forecast: DailyForecast?,
    unit: TemperatureUnit,
    compact: Boolean,
    onEvent: (CalendarEvent) -> Unit,
    onDay: () -> Unit,
    modifier: Modifier,
) {
    val c = Caldash.colors
    val f = LocalFormats.current
    val highlightToday = isToday && c.style == ThemeStyle.GLASS
    val countColor = if (highlightToday) c.today else c.accent
    val weekend = date.dayOfWeek == DayOfWeek.SATURDAY || date.dayOfWeek == DayOfWeek.SUNDAY
    val cell = if (c.skylightLayout) {
        // Ruled grid like a wall calendar; today gets a soft wash instead of a tile.
        modifier
            .drawBehind {
                val stroke = 1.dp.toPx()
                drawLine(c.outline, Offset(size.width, 0f), Offset(size.width, size.height), stroke)
                drawLine(c.outline, Offset(0f, size.height), Offset(size.width, size.height), stroke)
            }
            .background(if (isToday) c.accent.copy(alpha = 0.08f) else Color.Transparent)
            .clickable(onClick = onDay)
            .padding(6.dp.spaced())
    } else {
        modifier
            .padding(2.dp.spaced())
            .clip(MaterialTheme.shapes.small)
            .background(if (isToday) c.todayCellTint else if (weekend) c.weekend else Color.Transparent)
            .then(if (isToday) Modifier.border(1.5.dp, c.todayCellOutline, MaterialTheme.shapes.small) else Modifier)
            .clickable(onClick = onDay)
            .padding(horizontal = (if (compact) 2.dp else 4.dp).spaced(), vertical = if (compact) 0.dp else 4.dp.spaced())
    }
    Box(cell) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val density = LocalDensity.current
            // Rows grow with the font size setting, so fewer events fit and "+N more" kicks in sooner.
            // Default density leaves more room around the cell, between chips and inside each chip.
            val s = Caldash.textScale
            val gap = 2.dp.spaced()
            val rowHeight = (if (compact) 16.dp else 22.dp) * s + extraRoom(3.dp) + gap
            val preferredHeaderHeight = 26.dp * s + extraRoom(2.dp)
            val narrowCell = maxWidth < 44.dp * s
            val preferredCountHeight = with(density) { 16.sp.toDp() }
            val countHeight = if (narrowCell) {
                DashboardRules.narrowMonthCountHeight(maxHeight.value, preferredCountHeight.value).dp
            } else preferredCountHeight
            val inlineCount = !narrowCell && maxHeight < preferredHeaderHeight + countHeight
            val headerHeight = if (narrowCell && events.isNotEmpty()) {
                minOf(preferredHeaderHeight, (maxHeight - countHeight).coerceAtLeast(0.dp))
            } else preferredHeaderHeight
            val shown = if (narrowCell || inlineCount) 0 else with(density) {
                // "+N more" is one labelSmall line (11sp, ~16sp tall), so it scales with the font size too.
                DashboardRules.chipsShown(events.size, (maxHeight - headerHeight).toPx(), rowHeight.toPx(), gap.toPx(), countHeight.toPx())
            }
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.height(headerHeight).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(24.dp * s).clip(CircleShape).background(if (isToday) c.todayBadge.background else Color.Transparent),
                        contentAlignment = Alignment.Center,
                    ) {
                        val dateStyle = MaterialTheme.typography.labelLarge.copy(
                            color = when {
                                isToday -> c.todayBadge.content
                                !inMonth -> c.textSecondary.copy(alpha = 0.45f)
                                isPast -> c.textSecondary
                                else -> c.textPrimary
                            },
                            fontWeight = if (isToday) FontWeight.Bold else FontWeight.SemiBold,
                        )
                        BasicText(
                            date.dayOfMonth.toString(),
                            style = if (narrowCell && (headerHeight < preferredHeaderHeight || density.fontScale > 1f)) {
                                dateStyle.copy(lineHeight = TextUnit.Unspecified)
                            } else dateStyle,
                            autoSize = if (narrowCell) TextAutoSize.StepBased(minFontSize = 5.sp, maxFontSize = dateStyle.fontSize) else null,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    if (inlineCount && events.isNotEmpty()) {
                        MoreEvents(events.size, short = true, color = countColor)
                    } else if (forecast != null && !compact) {
                        WeatherIcon(forecast.condition, size = 18.dp)
                        Text(
                            f.temperature(forecast.max, unit),
                            style = MaterialTheme.typography.labelSmall,
                            color = c.textSecondary,
                            modifier = Modifier.padding(start = 2.dp),
                        )
                    }
                }
                val alpha = if (inMonth || highlightToday) 1f else 0.5f
                Column(verticalArrangement = Arrangement.spacedBy(gap), modifier = Modifier.fillMaxWidth().alpha(alpha)) {
                    events.take(shown).forEach { e ->
                        EventChip(
                            e,
                            compact = true,
                            today = today,
                            timeLabel = if (!e.allDay && e.startDate == date && !compact) f.time(e.start) else null,
                            onClick = { onEvent(e) },
                            modifier = Modifier.height(rowHeight - gap),
                        )
                    }
                    val more = events.size - shown
                    if (more > 0 && !inlineCount) {
                        MoreEvents(
                            more, short = narrowCell || compact, color = countColor,
                            modifier = if (narrowCell) Modifier.height(countHeight) else Modifier.padding(start = 4.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MoreEvents(count: Int, short: Boolean, color: Color, modifier: Modifier = Modifier) {
    val label = pluralStringResource(R.plurals.more_events, count, count)
    BasicText(
        if (short) "+$count" else label,
        style = MaterialTheme.typography.labelSmall.copy(color = color, fontWeight = FontWeight.Bold).let {
            if (short) it.copy(lineHeight = TextUnit.Unspecified) else it
        },
        autoSize = if (short) TextAutoSize.StepBased(minFontSize = 5.sp, maxFontSize = MaterialTheme.typography.labelSmall.fontSize) else null,
        maxLines = 1,
        softWrap = false,
        modifier = modifier.then(if (short) Modifier.semantics { contentDescription = label } else Modifier),
    )
}
