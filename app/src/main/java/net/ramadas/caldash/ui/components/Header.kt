package net.ramadas.caldash.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import net.ramadas.caldash.ui.theme.chip
import net.ramadas.caldash.ui.theme.onColor
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import net.ramadas.caldash.R
import net.ramadas.caldash.data.DailyForecast
import net.ramadas.caldash.data.Weather
import net.ramadas.caldash.data.settings.DashboardView
import net.ramadas.caldash.data.settings.TemperatureUnit
import net.ramadas.caldash.ui.theme.Caldash
import net.ramadas.caldash.ui.theme.motionOf
import dev.chrisbanes.haze.HazeInput
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@Composable
fun ClockBlock(now: Instant, modifier: Modifier = Modifier, large: Boolean = true, inline: Boolean = false, weather: Weather? = null, unit: TemperatureUnit = TemperatureUnit.CELSIUS) {
    val c = Caldash.colors
    val f = LocalFormats.current
    val animate = Caldash.animate
    val dateAndWeather: @Composable RowScope.() -> Unit = {
        Text(
            f.format(f.fullDate, LocalDate.now()),
            style = MaterialTheme.typography.titleMedium,
            color = c.textSecondary,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (weather != null) {
            Spacer(Modifier.width(12.dp))
            CurrentWeather(weather, unit, iconSize = 24.dp, style = MaterialTheme.typography.titleMedium)
        }
    }
    if (inline) {
        val style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum")
        val density = LocalDensity.current
        val measurer = rememberTextMeasurer()
        val clockWidth = remember(f, style, density) {
            val zone = ZoneId.systemDefault()
            val today = LocalDate.now(zone)
            val labels = (0..23).map { hour ->
                val at = today.atTime(hour, 0).atZone(zone).toInstant()
                listOfNotNull(f.clock(at), f.amPm(at)).joinToString(" ")
            }
            val candidates = labels.flatMap { label ->
                listOf(label) + ('0'..'9').map { digit -> label.map { if (it.isDigit()) digit else it }.joinToString("") }
            }.distinct()
            val width = candidates.maxOf { measurer.measure(it, style = style, maxLines = 1, softWrap = false).size.width }
            with(density) { width.toDp() }
        }
        Row(modifier, verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(clockWidth)) {
                AnimatedContent(
                    listOfNotNull(f.clock(now), f.amPm(now)).joinToString(" "),
                    transitionSpec = {
                        (slideInVertically(motionOf(animate, 300)) { it / 2 } + fadeIn(motionOf(animate, 300))) togetherWith
                            (slideOutVertically(motionOf(animate, 300)) { -it / 2 } + fadeOut(motionOf(animate, 200)))
                    },
                    label = "clock",
                ) { t ->
                    Text(t, style = style, color = c.textPrimary, maxLines = 1, softWrap = false)
                }
            }
            Spacer(Modifier.width(16.dp))
            dateAndWeather()
        }
        return
    }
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
        Row(verticalAlignment = Alignment.CenterVertically) {
            dateAndWeather()
        }
    }
}

/** The weather right now (icon and temperature), shown next to the date in the clock block. */
@Composable
fun CurrentWeather(weather: Weather, unit: TemperatureUnit, iconSize: Dp, style: TextStyle, modifier: Modifier = Modifier) {
    val f = LocalFormats.current
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        WeatherIcon(weather.condition, size = iconSize, isDay = weather.isDay)
        Text(f.temperature(weather.temperature, unit), style = style, color = Caldash.colors.textPrimary, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 4.dp))
    }
}

/** Weather of a single day (icon with max / min), shown in the period bar of single-day views. */
@Composable
fun DayWeather(forecast: DailyForecast, unit: TemperatureUnit, modifier: Modifier = Modifier) {
    val c = Caldash.colors
    val f = LocalFormats.current
    Row(modifier.padding(start = 12.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        WeatherIcon(forecast.condition, size = 28.dp)
        Text(
            "${f.temperature(forecast.max, unit)} / ${f.temperature(forecast.min, unit)}",
            style = MaterialTheme.typography.labelLarge, color = c.textPrimary,
            modifier = Modifier.padding(start = 6.dp),
        )
    }
}

data class ViewTab(val view: DashboardView, val icon: ImageVector, val label: Int)

val ViewTabs = listOf(
    ViewTab(DashboardView.CALDASH, CaldashIcons.Caldash, R.string.view_caldash),
    ViewTab(DashboardView.MONTH, CaldashIcons.Month, R.string.view_month),
    ViewTab(DashboardView.FIVE_DAYS, CaldashIcons.FiveDays, R.string.view_five_days),
    ViewTab(DashboardView.SCHEDULE, CaldashIcons.Schedule, R.string.view_schedule),
    ViewTab(DashboardView.PER_CALENDAR, CaldashIcons.PerCalendar, R.string.view_per_calendar),
)

/** Button with the current view; tapping it opens a menu with all views. */
@Composable
fun ViewMenuButton(
    selected: DashboardView,
    onSelect: (DashboardView) -> Unit,
    showLabel: Boolean,
    open: Boolean,
    onOpenChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Caldash.colors
    val current = ViewTabs.firstOrNull { it.view == selected } ?: ViewTabs.first()
    val glassState = LocalGlassBackdrop.current
    val source = remember { MutableInteractionSource() }
    Box(modifier) {
        Row(
            Modifier.height(44.dp).glassSurface(RoundedCornerShape(50), c.cardMuted, source)
                .pressableWithSource(source, scaleOnPress = glassState == null) { onOpenChange(true) }
                .padding(horizontal = if (showLabel) 16.dp else 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(current.icon, if (showLabel) null else stringResource(current.label), tint = c.textPrimary, modifier = Modifier.size(22.dp))
            if (showLabel) Text(stringResource(current.label), modifier = Modifier.padding(start = 8.dp), style = MaterialTheme.typography.labelLarge, color = c.textPrimary, maxLines = 1)
            Icon(Icons.Filled.ArrowDropDown, null, tint = c.textSecondary, modifier = Modifier.padding(start = 2.dp).size(20.dp))
        }
        val glass = glassState != null
        val menuShape = RoundedCornerShape(if (glass) 24.dp else 16.dp)
        // DropdownMenu animates via MaterialTheme.motionScheme; swap in an instant scheme when effects are off.
        MaterialTheme(motionScheme = if (Caldash.animate) MaterialTheme.motionScheme else InstantMotionScheme) {
            DropdownMenu(
                expanded = open,
                onDismissRequest = { onOpenChange(false) },
                shape = menuShape,
                containerColor = if (glass) Color.Transparent else MenuDefaults.containerColor,
                shadowElevation = if (glass) 0.dp else MenuDefaults.ShadowElevation,
                tonalElevation = if (glass) 0.dp else MenuDefaults.TonalElevation,
            ) {
                val items: @Composable () -> Unit = {
                    ViewTabs.forEach { tab ->
                        val active = tab.view == selected
                        DropdownMenuItem(
                            text = { Text(stringResource(tab.label), style = MaterialTheme.typography.labelLarge, fontWeight = if (active) FontWeight.SemiBold else null) },
                            leadingIcon = { Icon(tab.icon, null, tint = if (active) c.accent else c.textSecondary, modifier = Modifier.size(20.dp)) },
                            trailingIcon = if (active) ({ Icon(Icons.Filled.Check, null, tint = c.accent, modifier = Modifier.size(18.dp)) }) else null,
                            onClick = { onOpenChange(false); onSelect(tab.view) },
                        )
                    }
                }
                if (glass) {
                    Column(
                        Modifier.glassSurface(
                            menuShape, Color.Transparent, panel = true,
                            input = HazeInput.Sources(glassState),
                        ),
                    ) { items() }
                } else {
                    items()
                }
            }
        }
    }
}

/** Motion scheme whose specs all snap, for Material components when transitions and effects are off. */
private object InstantMotionScheme : MotionScheme {
    override fun <T> defaultSpatialSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> fastSpatialSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> slowSpatialSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> defaultEffectsSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> fastEffectsSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> slowEffectsSpec(): FiniteAnimationSpec<T> = snap()
}

@Composable
fun RoundIconButton(icon: ImageVector, contentDescription: String?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = Caldash.colors
    val source = remember { MutableInteractionSource() }
    val glass = LocalGlassBackdrop.current != null
    Box(
        modifier.size(44.dp).glassSurface(CircleShape, c.cardMuted, source).pressableWithSource(source, scaleOnPress = !glass, onClick = onClick),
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
    val todaySource = remember { MutableInteractionSource() }
    val glass = LocalGlassBackdrop.current != null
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
            modifier = Modifier.height(44.dp).glassSurface(RoundedCornerShape(50), c.cardMuted, todaySource)
                .pressableWithSource(todaySource, scaleOnPress = !glass, onClick = onToday)
                .padding(horizontal = 18.dp, vertical = 12.dp),
            style = MaterialTheme.typography.labelLarge,
            color = c.textPrimary,
        )
        Spacer(Modifier.width(8.dp))
        RoundIconButton(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.next), onNext)
    }
}

/** Coloured name tags that tell which colour belongs to which calendar. */
@Composable
fun CalendarLabels(
    calendars: List<net.ramadas.caldash.data.CalendarInfo>,
    maxWidth: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
    isHidden: (net.ramadas.caldash.data.CalendarInfo) -> Boolean = { false },
    onToggle: (net.ramadas.caldash.data.CalendarInfo) -> Unit = {},
) {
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
            val hidden = isHidden(cal)
            Text(
                cal.name,
                modifier = Modifier.clip(shape).alpha(if (hidden) 0.45f else 1f).background(chip.background)
                    .then(if (chip.border != null) Modifier.border(1.dp, chip.border, shape) else Modifier)
                    .semantics {
                        role = Role.Checkbox
                        toggleableState = ToggleableState(!hidden)
                    }
                    .pressable { onToggle(cal) }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                style = MaterialTheme.typography.labelLarge,
                color = chip.content,
                textDecoration = if (hidden) TextDecoration.LineThrough else null,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun SettingsButton(onClick: () -> Unit) =
    RoundIconButton(Icons.Filled.Settings, stringResource(R.string.settings), onClick)
