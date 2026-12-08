package net.ramadas.caldash.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import net.ramadas.caldash.ui.theme.chip
import net.ramadas.caldash.ui.theme.onColor
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import net.ramadas.caldash.R
import net.ramadas.caldash.data.Weather
import net.ramadas.caldash.data.settings.DashboardView
import net.ramadas.caldash.data.settings.TemperatureUnit
import net.ramadas.caldash.ui.theme.Caldash
import net.ramadas.caldash.ui.theme.motionOf
import net.ramadas.caldash.ui.theme.springy
import java.time.Instant
import java.time.LocalDate

@Composable
fun ClockBlock(now: Instant, modifier: Modifier = Modifier, large: Boolean = true) {
    val c = Caldash.colors
    val f = LocalFormats.current
    val animate = Caldash.animate
    Column(modifier) {
        Row(verticalAlignment = Alignment.Bottom) {
            AnimatedContent(
                f.clock(now),
                transitionSpec = {
                    (slideInVertically(motionOf(animate, 300)) { it / 2 } + fadeIn(motionOf(animate, 300))) togetherWith
                        (slideOutVertically(motionOf(animate, 300)) { -it / 2 } + fadeOut(motionOf(animate, 200)))
                },
                label = "clock",
            ) { t ->
                Text(t, style = if (large) MaterialTheme.typography.displayMedium else MaterialTheme.typography.headlineLarge, color = c.textPrimary)
            }
            f.amPm(now)?.let {
                Text(it, style = MaterialTheme.typography.titleMedium, color = c.textSecondary, modifier = Modifier.padding(start = 6.dp, bottom = 8.dp))
            }
        }
        Text(
            f.format(f.fullDate, LocalDate.now()),
            style = MaterialTheme.typography.titleMedium,
            color = c.textSecondary,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
fun WeatherBlock(weather: Weather, unit: TemperatureUnit, days: Int, modifier: Modifier = Modifier) {
    val c = Caldash.colors
    val f = LocalFormats.current
    val today = LocalDate.now()
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        WeatherIcon(weather.condition, size = 52.dp, isDay = weather.isDay)
        Column(Modifier.padding(start = 8.dp, end = 16.dp)) {
            Text(f.temperature(weather.temperature, unit), style = MaterialTheme.typography.headlineLarge, color = c.textPrimary)
            weather.daily.firstOrNull { it.date == today }?.let {
                Text("${f.temperature(it.max, unit)} / ${f.temperature(it.min, unit)}", style = MaterialTheme.typography.labelMedium, color = c.textSecondary)
            }
        }
        weather.daily.filter { it.date.isAfter(today) }.take(days).forEach { d ->
            Column(Modifier.padding(horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(f.format(f.weekdayShort, d.date).trimEnd('.'), style = MaterialTheme.typography.labelMedium, color = c.textSecondary)
                WeatherIcon(d.condition, size = 26.dp)
                Text(f.temperature(d.max, unit), style = MaterialTheme.typography.labelMedium, color = c.textPrimary, fontWeight = FontWeight.SemiBold)
                Text(f.temperature(d.min, unit), style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
            }
        }
    }
}

data class ViewTab(val view: DashboardView, val icon: ImageVector, val label: Int)

val ViewTabs = listOf(
    ViewTab(DashboardView.MONTH, CaldashIcons.Month, R.string.view_month),
    ViewTab(DashboardView.FIVE_DAYS, CaldashIcons.FiveDays, R.string.view_five_days),
    ViewTab(DashboardView.SCHEDULE, CaldashIcons.Schedule, R.string.view_schedule),
    ViewTab(DashboardView.PER_CALENDAR, CaldashIcons.PerCalendar, R.string.view_per_calendar),
)

/** Segmented pill switcher with a sliding indicator. */
@Composable
fun ViewSwitcher(selected: DashboardView, onSelect: (DashboardView) -> Unit, showLabels: Boolean, modifier: Modifier = Modifier) {
    val c = Caldash.colors
    val index = ViewTabs.indexOfFirst { it.view == selected }.coerceAtLeast(0)
    BoxWithConstraints(
        modifier.clip(RoundedCornerShape(50)).background(c.cardMuted).padding(4.dp),
    ) {
        val tabWidth = maxWidth / ViewTabs.size
        val offset by animateDpAsState(tabWidth * index, springy(), label = "tab")
        Box(Modifier.offset { IntOffset(offset.roundToPx(), 0) }.width(tabWidth).height(44.dp).card(radius = 22.dp, elevation = 3.dp))
        Row(Modifier.fillMaxWidth().height(44.dp)) {
            ViewTabs.forEach { tab ->
                val active = tab.view == selected
                Row(
                    Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(50)).pressable { onSelect(tab.view) },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(tab.icon, null, tint = if (active) c.accent else c.textSecondary, modifier = Modifier.size(20.dp))
                    if (showLabels) {
                        Text(
                            stringResource(tab.label),
                            modifier = Modifier.padding(start = 6.dp),
                            style = MaterialTheme.typography.labelLarge,
                            color = if (active) c.textPrimary else c.textSecondary,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun RoundIconButton(icon: ImageVector, contentDescription: String?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = Caldash.colors
    Box(
        modifier.size(44.dp).clip(CircleShape).background(c.cardMuted).pressable(onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription, tint = c.textPrimary, modifier = Modifier.size(22.dp))
    }
}

/** Period title with previous / today / next controls. */
@Composable
fun PeriodBar(
    title: String,
    onPrev: () -> Unit,
    onToday: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
    showNavigation: Boolean = true,
    trailing: @Composable () -> Unit = {},
) {
    val c = Caldash.colors
    val animate = Caldash.animate
    // Fixed height so every view's title sits at exactly the same position.
    Row(modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
        AnimatedContent(
            title,
            transitionSpec = { fadeIn(motionOf(animate, 250)) togetherWith fadeOut(motionOf(animate, 150)) },
            label = "period",
            modifier = Modifier.weight(1f),
        ) { t -> Text(t, style = MaterialTheme.typography.headlineMedium, color = c.textPrimary, maxLines = 1) }
        trailing()
        if (!showNavigation) return@Row
        Spacer(Modifier.width(8.dp))
        RoundIconButton(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(R.string.previous), onPrev)
        Spacer(Modifier.width(8.dp))
        Text(
            stringResource(R.string.today),
            modifier = Modifier.height(44.dp).clip(RoundedCornerShape(50)).background(c.cardMuted).pressable(onToday).padding(horizontal = 18.dp, vertical = 12.dp),
            style = MaterialTheme.typography.labelLarge,
            color = c.textPrimary,
        )
        Spacer(Modifier.width(8.dp))
        RoundIconButton(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.next), onNext)
    }
}

/** Coloured name tags that tell which colour belongs to which calendar. */
@Composable
fun CalendarLabels(calendars: List<net.ramadas.caldash.data.CalendarInfo>, maxWidth: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier) {
    val c = Caldash.colors
    Row(
        modifier.widthIn(max = maxWidth).horizontalScroll(rememberScrollState()).padding(start = 12.dp, end = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        calendars.forEach { cal ->
            // Same treatment as event chips in the active style, so labels match what they explain.
            val chip = c.chip(androidx.compose.ui.graphics.Color(cal.color))
            val shape = RoundedCornerShape(50)
            Text(
                cal.name,
                modifier = Modifier.clip(shape).background(chip.background)
                    .then(if (chip.border != null) Modifier.border(1.dp, chip.border, shape) else Modifier)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                style = MaterialTheme.typography.labelLarge,
                color = chip.content,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun SettingsButton(onClick: () -> Unit) =
    RoundIconButton(Icons.Filled.Settings, stringResource(R.string.settings), onClick)
