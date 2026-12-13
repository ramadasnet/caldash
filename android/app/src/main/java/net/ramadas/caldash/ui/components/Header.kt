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
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Settings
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
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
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
import androidx.compose.ui.unit.sp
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
    val glass = LocalGlassBackdrop.current != null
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
            .let { if (glass) it.copy(fontSize = 21.sp) else it }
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
                val style = if (large) MaterialTheme.typography.displayMedium else MaterialTheme.typography.headlineLarge
                Text(
                    t,
                    style = if (glass) style.copy(fontSize = (if (large) 38 else 32).sp, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum", letterSpacing = 0.sp) else style,
                    color = c.textPrimary,
                )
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
            maxLines = 1, softWrap = false,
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
            if (glassState == null) Icon(Icons.Filled.ArrowDropDown, null, tint = c.textSecondary, modifier = Modifier.padding(start = 2.dp).size(20.dp))
        }
        val glass = glassState != null
        val menuShape = RoundedCornerShape(if (glass) 20.dp else 16.dp)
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

/**
 * Maximum width available for [PeriodBar]'s trailing slot after reserving navigation controls.
 * When [trailingYields] is true (e.g. scrollable calendar labels), the title keeps its full width
 * first and trailing receives only what remains, next to the navigation; otherwise trailing is capped
 * so the title keeps at least [minTitleWidth], and sits right after the title (e.g. the day's weather).
 */
internal fun periodBarTrailingBudget(
    totalWidth: Int,
    navWidth: Int,
    titleWidth: Int,
    trailingYields: Boolean,
    minTitleWidth: Int = 0,
): Int {
    val afterNav = (totalWidth - navWidth).coerceAtLeast(0)
    return if (trailingYields) (afterNav - titleWidth).coerceAtLeast(0)
    else (afterNav - minOf(afterNav, minTitleWidth)).coerceAtLeast(0)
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
    trailingYields: Boolean = true,
    compactTitle: Boolean = false,
    trailing: @Composable () -> Unit = {},
) {
    val c = Caldash.colors
    val animate = Caldash.animate
    val todaySource = remember { MutableInteractionSource() }
    val glass = LocalGlassBackdrop.current != null
    // Fixed height so every view's title sits at exactly the same position.
    Layout(
        content = {
            Box {
                AnimatedContent(
                    title,
                    transitionSpec = { fadeIn(motionOf(animate, 250)) togetherWith fadeOut(motionOf(animate, 150)) },
                    label = "period",
                ) { t ->
                    Text(
                        t,
                        style = when {
                            compactTitle -> MaterialTheme.typography.titleMedium
                            glass -> MaterialTheme.typography.titleLarge
                            else -> MaterialTheme.typography.headlineMedium
                        },
                        color = c.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Box { trailing() }
            if (showNavigation) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.width(8.dp))
                    RoundIconButton(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(R.string.previous), onPrev)
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier.height(44.dp).glassSurface(RoundedCornerShape(50), c.cardMuted, todaySource)
                            .pressableWithSource(todaySource, scaleOnPress = !glass, onClick = onToday)
                            .padding(horizontal = 18.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            stringResource(R.string.today),
                            modifier = Modifier.offset(y = 2.dp),
                            style = MaterialTheme.typography.labelLarge,
                            color = c.textPrimary,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    RoundIconButton(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.next), onNext)
                }
            }
        },
        modifier = modifier.fillMaxWidth().height(44.dp),
    ) { measurables, constraints ->
        val totalWidth = constraints.maxWidth
        val height = constraints.maxHeight
        val childConstraints = constraints.copy(minWidth = 0, minHeight = 0)
        val navPlaceable = measurables.getOrNull(2)?.measure(childConstraints)
        val navWidth = navPlaceable?.width ?: 0
        val afterNav = (totalWidth - navWidth).coerceAtLeast(0)
        val titlePlaceable: Placeable
        val trailingPlaceable: Placeable
        if (trailingYields) {
            titlePlaceable = measurables[0].measure(childConstraints.copy(maxWidth = afterNav))
            val trailingMax = periodBarTrailingBudget(totalWidth, navWidth, titlePlaceable.width, trailingYields = true)
            trailingPlaceable = measurables[1].measure(childConstraints.copy(maxWidth = trailingMax))
        } else {
            val trailingMax = periodBarTrailingBudget(totalWidth, navWidth, titleWidth = 0, trailingYields = false, minTitleWidth = 120.dp.roundToPx())
            trailingPlaceable = measurables[1].measure(childConstraints.copy(maxWidth = trailingMax))
            val titleMax = (afterNav - trailingPlaceable.width).coerceAtLeast(0)
            titlePlaceable = measurables[0].measure(childConstraints.copy(maxWidth = titleMax))
        }
        layout(totalWidth, height) {
            titlePlaceable.placeRelative(0, (height - titlePlaceable.height) / 2)
            if (trailingPlaceable.width > 0) {
                val x = if (trailingYields) totalWidth - navWidth - trailingPlaceable.width else titlePlaceable.width
                trailingPlaceable.placeRelative(x, (height - trailingPlaceable.height) / 2)
            }
            navPlaceable?.placeRelative(totalWidth - navWidth, (height - navPlaceable.height) / 2)
        }
    }
}

/** Coloured name tags that tell which colour belongs to which calendar. */
@Composable
fun CalendarLabels(
    calendars: List<net.ramadas.caldash.data.CalendarInfo>,
    modifier: Modifier = Modifier,
    maxWidth: Dp = Dp.Unspecified,
    isHidden: (net.ramadas.caldash.data.CalendarInfo) -> Boolean = { false },
    onToggle: (net.ramadas.caldash.data.CalendarInfo) -> Unit = {},
) {
    if (calendars.isEmpty()) return
    val c = Caldash.colors
    Row(
        modifier
            .then(if (maxWidth != Dp.Unspecified) Modifier.widthIn(max = maxWidth) else Modifier)
            .padding(start = 12.dp, end = 16.dp)
            .horizontalScroll(rememberScrollState()),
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
    RoundIconButton(
        if (LocalGlassBackdrop.current != null) Icons.Outlined.Settings else Icons.Filled.Settings,
        stringResource(R.string.settings),
        onClick,
    )
