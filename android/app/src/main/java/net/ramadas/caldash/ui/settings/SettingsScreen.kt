package net.ramadas.caldash.ui.settings

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import net.ramadas.caldash.BuildConfig
import net.ramadas.caldash.R
import net.ramadas.caldash.billing.Entitlement
import net.ramadas.caldash.data.CalendarInfo
import net.ramadas.caldash.data.TaskListInfo
import net.ramadas.caldash.data.TaskSourceType
import net.ramadas.caldash.data.settings.ClockPosition
import net.ramadas.caldash.data.settings.DashboardView
import net.ramadas.caldash.data.settings.FontSize
import net.ramadas.caldash.data.settings.LayoutDensity
import net.ramadas.caldash.data.settings.CalendarAlerts
import net.ramadas.caldash.data.settings.ReminderSound
import net.ramadas.caldash.data.settings.ScreenMode
import net.ramadas.caldash.data.settings.Settings
import net.ramadas.caldash.data.settings.TemperatureUnit
import net.ramadas.caldash.data.settings.ThemeMode
import net.ramadas.caldash.data.settings.ThemeStyle
import net.ramadas.caldash.ui.theme.CaldashBackground
import net.ramadas.caldash.ui.theme.LocalCaldashColors
import net.ramadas.caldash.ui.theme.caldashColors
import net.ramadas.caldash.ui.theme.chip
import net.ramadas.caldash.ui.theme.tint
import androidx.compose.runtime.CompositionLocalProvider
import net.ramadas.caldash.data.tasks.GoogleTasksStatus
import net.ramadas.caldash.data.tasks.TasksState
import net.ramadas.caldash.ui.components.ColorDot
import net.ramadas.caldash.ui.components.LocalFormats
import net.ramadas.caldash.ui.components.Pill
import net.ramadas.caldash.ui.components.RoundIconButton
import net.ramadas.caldash.ui.components.card
import net.ramadas.caldash.ui.components.pressable
import net.ramadas.caldash.ui.theme.Caldash
import net.ramadas.caldash.ui.theme.CalendarPalette
import java.time.LocalTime

/** Activity-bound operations the settings screen can trigger. */
interface SettingsActions {
    fun requestCalendarPermission()
    fun syncCalendar(calendar: CalendarInfo)
    fun requestTasksPermission()
    fun requestLocationPermission()
    fun requestNotificationPermission()
    fun openCallNotificationSettings()
    fun requestPhoneCallPermissions()
    fun connectGoogleTasks()
    fun disconnectGoogleTasks()
    fun setScreenOffAllowed(allowed: Boolean)
    fun setHomeApp(enabled: Boolean)
    fun openHomeSettings()
    fun openExactAlarmSettings()
    fun previewSound(sound: ReminderSound)
    fun testReminder()
    fun buyPro()
}

data class SettingsEnv(
    val calendarPermission: Boolean,
    val locationPermission: Boolean,
    val notificationPermission: Boolean,
    val callNotificationAccess: Boolean,
    val canMakePhoneCalls: Boolean,
    val phoneCallPermissions: Boolean,
    val screenOffAllowed: Boolean,
    val homeEnabled: Boolean,
    val isDefaultHome: Boolean,
    val exactAlarms: Boolean,
    val weatherConfigured: Boolean,
    val price: String?,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: Settings,
    entitlement: Entitlement,
    calendars: List<CalendarInfo>,
    tasks: TasksState,
    env: SettingsEnv,
    actions: SettingsActions,
    onUpdate: ((Settings) -> Settings) -> Unit,
    onUpgrade: () -> Unit,
    onBack: () -> Unit,
) {
    val c = Caldash.colors
    val focusManager = LocalFocusManager.current
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundIconButton(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back), { focusManager.clearFocus(); onBack() })
            Spacer(Modifier.width(16.dp))
            Text(stringResource(R.string.settings), style = MaterialTheme.typography.headlineMedium, color = c.textPrimary)
        }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 48.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            item { ProSection(entitlement, env.price, actions::buyPro) }
            item { CalendarsSection(settings, entitlement, calendars, env.calendarPermission, actions, onUpdate, onUpgrade) }
            item { TasksSection(settings, entitlement, tasks, actions, onUpdate, onUpgrade) }
            item { DisplaySection(settings, onUpdate) }
            item { ScreenSection(settings, env, actions, onUpdate) }
            item { RemindersSection(settings, calendars.filter { it.id in settings.selectedCalendarIds }, env, actions, onUpdate) }
            item { WeatherSection(settings, entitlement, env, actions, onUpdate, onUpgrade) }
            item { AutoAnswerSection(settings, entitlement, env, actions, onUpdate, onUpgrade) }
            item { EditingSection(settings, tasks, onUpdate) }
            item { AboutSection(settings, onUpdate) }
        }
    }
}

@Composable
private fun Section(title: String, subtitle: String? = null, content: @Composable () -> Unit) {
    val c = Caldash.colors
    Column(Modifier.widthIn(max = 880.dp).fillMaxWidth().card().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge, color = c.textPrimary)
        subtitle?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = c.textSecondary) }
        content()
    }
}

@Composable
private fun ToggleRow(title: String, checked: Boolean, subtitle: String? = null, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    val c = Caldash.colors
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).pressable { if (enabled) onChange(!checked) }.padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = if (enabled) c.textPrimary else c.textSecondary)
            subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = c.textSecondary) }
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

@Composable
private fun <T> ChoiceRow(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    @OptIn(ExperimentalLayoutApi::class)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (value, label) ->
            FilterChip(
                selected = value == selected,
                onClick = { onSelect(value) },
                label = { Text(label) },
                leadingIcon = if (value == selected) ({ Icon(Icons.Filled.Check, null, Modifier.size(18.dp)) }) else null,
            )
        }
    }
}

/** A round icon button sized and coloured like the selected input chips next to it. */
@Composable
private fun ChipIconButton(icon: ImageVector, contentDescription: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier.size(32.dp),
    ) {
        Box(contentAlignment = Alignment.Center) { Icon(icon, contentDescription, Modifier.size(18.dp)) }
    }
}

/** Keeps a minimum wrap gap in FlowRow while pushing a two-item single line to opposite edges. */
private data class SpaceBetweenAtLeast(override val spacing: Dp) : Arrangement.Horizontal {
    override fun Density.arrange(totalSize: Int, sizes: IntArray, layoutDirection: LayoutDirection, outPositions: IntArray) {
        with(Arrangement.SpaceBetween) { arrange(totalSize, sizes, layoutDirection, outPositions) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Hint(text: String, action: String? = null, onAction: () -> Unit = {}) {
    val c = Caldash.colors
    FlowRow(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.cardMuted).padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = SpaceBetweenAtLeast(8.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = MaterialTheme.typography.bodyMedium, color = c.textPrimary)
        action?.let { TextButton(onClick = onAction) { Text(it) } }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProSection(entitlement: Entitlement, price: String?, onBuy: () -> Unit) {
    val c = Caldash.colors
    Section(stringResource(R.string.pro_title)) {
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = SpaceBetweenAtLeast(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                when {
                    entitlement.purchased -> stringResource(R.string.pro_owned)
                    entitlement.trialActive -> pluralStringResource(R.plurals.trial_days_left, entitlement.trialDaysLeft, entitlement.trialDaysLeft)
                    else -> stringResource(R.string.free_version_limits)
                },
                style = MaterialTheme.typography.bodyLarge, color = c.textPrimary,
            )
            if (!entitlement.purchased) {
                Button(onClick = onBuy, enabled = price != null) {
                    Text(price?.let { stringResource(R.string.buy_pro_price, it) } ?: stringResource(R.string.buy_pro_unavailable))
                }
            }
        }
    }
}

@Composable
private fun CalendarsSection(
    settings: Settings, entitlement: Entitlement, calendars: List<CalendarInfo>, permission: Boolean,
    actions: SettingsActions, onUpdate: ((Settings) -> Settings) -> Unit, onUpgrade: () -> Unit,
) {
    val c = Caldash.colors
    var editing by remember { mutableStateOf<Long?>(null) }
    Section(stringResource(R.string.calendars), stringResource(R.string.calendars_subtitle)) {
        if (!permission) {
            Hint(stringResource(R.string.calendar_permission_needed), stringResource(R.string.grant), actions::requestCalendarPermission)
            return@Section
        }
        if (calendars.isEmpty()) Text(stringResource(R.string.no_calendars), color = c.textSecondary)
        if (!entitlement.unlocked) Hint(stringResource(R.string.free_calendar_limit), stringResource(R.string.upgrade), onUpgrade)
        calendars.groupBy { it.accountName }.forEach { (account, list) ->
            Text(account, style = MaterialTheme.typography.labelLarge, color = c.textSecondary, modifier = Modifier.padding(top = 4.dp))
            list.forEach { cal ->
                val checked = cal.id in settings.selectedCalendarIds
                Column {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { on ->
                                if (on && !cal.synced) actions.syncCalendar(cal)
                                if (on && !entitlement.unlocked && settings.selectedCalendarIds.isNotEmpty()) {
                                    // Free version: selecting another calendar replaces the current one.
                                    onUpdate { it.copy(selectedCalendarIds = setOf(cal.id)) }
                                } else {
                                    onUpdate { s -> s.copy(selectedCalendarIds = if (on) s.selectedCalendarIds + cal.id else s.selectedCalendarIds - cal.id) }
                                }
                            },
                            colors = CheckboxDefaults.colors(checkedColor = Color(cal.color)),
                        )
                        Column(Modifier.weight(1f)) {
                            Text(cal.name, style = MaterialTheme.typography.bodyLarge, color = c.textPrimary)
                            if (!cal.synced) {
                                Text(stringResource(R.string.calendar_not_synced), style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                            }
                        }
                        Box(
                            Modifier.size(34.dp).clip(CircleShape).background(Color(cal.color))
                                .border(3.dp, c.card, CircleShape).pressable { editing = if (editing == cal.id) null else cal.id },
                        )
                    }
                    AnimatedVisibility(editing == cal.id, enter = expandVertically(), exit = shrinkVertically()) {
                        ColorPicker(
                            current = cal.color,
                            deviceColor = cal.deviceColor,
                            onPick = { color ->
                                onUpdate { s ->
                                    s.copy(calendarColors = if (color == null) s.calendarColors - cal.id else s.calendarColors + (cal.id to color))
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColorPicker(current: Int, deviceColor: Int, onPick: (Int?) -> Unit) {
    Column(Modifier.padding(start = 48.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            CalendarPalette.forEach { color ->
                Box(
                    Modifier.size(36.dp).clip(CircleShape).background(Color(color)).pressable { onPick(color) },
                    contentAlignment = Alignment.Center,
                ) { if (color == current) Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(20.dp)) }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            ColorDot(Color(deviceColor), 16.dp)
            TextButton(onClick = { onPick(null) }) { Text(stringResource(R.string.use_device_color)) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TasksSection(
    settings: Settings, entitlement: Entitlement, tasks: TasksState, actions: SettingsActions,
    onUpdate: ((Settings) -> Settings) -> Unit, onUpgrade: () -> Unit,
) {
    val c = Caldash.colors
    Section(stringResource(R.string.task_lists), stringResource(R.string.task_lists_subtitle)) {
        // Google Tasks
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = SpaceBetweenAtLeast(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(stringResource(R.string.google_tasks), style = MaterialTheme.typography.bodyLarge, color = c.textPrimary)
                Text(
                    when {
                        settings.googleTasksAccount == null -> stringResource(R.string.not_connected)
                        tasks.google == GoogleTasksStatus.NEEDS_CONSENT -> stringResource(R.string.google_reconnect_needed)
                        tasks.google == GoogleTasksStatus.ERROR -> stringResource(R.string.google_error)
                        else -> settings.googleTasksAccount.ifBlank { stringResource(R.string.connected) }
                    },
                    style = MaterialTheme.typography.bodySmall, color = c.textSecondary,
                )
            }
            if (settings.googleTasksAccount == null || tasks.google == GoogleTasksStatus.NEEDS_CONSENT) {
                Button(onClick = actions::connectGoogleTasks) { Text(stringResource(R.string.connect)) }
            } else {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = actions::connectGoogleTasks) { Text(stringResource(R.string.change_account)) }
                    OutlinedButton(onClick = actions::disconnectGoogleTasks) { Text(stringResource(R.string.disconnect)) }
                }
            }
        }
        // OpenTasks / Tasks.org
        when {
            !tasks.openTasksAvailable -> Text(stringResource(R.string.opentasks_not_installed), style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
            !tasks.openTasksPermission -> Hint(stringResource(R.string.opentasks_permission_needed), stringResource(R.string.grant), actions::requestTasksPermission)
        }
        if (!entitlement.unlocked && tasks.availableLists.isNotEmpty()) Hint(stringResource(R.string.free_task_limit), stringResource(R.string.upgrade), onUpgrade)
        tasks.availableLists.groupBy { it.source to it.account }.forEach { (key, lists) ->
            val label = if (key.first == TaskSourceType.GOOGLE) stringResource(R.string.google_tasks) else stringResource(R.string.device_tasks)
            Text(listOf(label, key.second).filter { it.isNotBlank() }.joinToString(" · "), style = MaterialTheme.typography.labelLarge, color = c.textSecondary)
            lists.forEach { list -> TaskListRow(list, settings, entitlement, onUpdate) }
        }
        if (tasks.availableLists.isNotEmpty()) {
            ToggleRow(stringResource(R.string.tasks_on_calendar), settings.tasksOnCalendar, stringResource(R.string.tasks_on_calendar_desc)) { v ->
                onUpdate { it.copy(tasksOnCalendar = v) }
            }
            DaysRow(stringResource(R.string.task_horizon), stringResource(R.string.task_horizon_desc), settings.taskHorizonDays) { d ->
                onUpdate { it.copy(taskHorizonDays = d) }
            }
            ToggleRow(stringResource(R.string.auto_delete_completed), settings.autoDeleteCompleted, stringResource(R.string.auto_delete_completed_desc)) { v ->
                onUpdate { it.copy(autoDeleteCompleted = v) }
            }
            AnimatedVisibility(settings.autoDeleteCompleted, enter = expandVertically(), exit = shrinkVertically()) {
                DaysRow(stringResource(R.string.auto_delete_after), stringResource(R.string.auto_delete_after_desc), settings.autoDeleteAfterDays) { d ->
                    onUpdate { it.copy(autoDeleteAfterDays = d) }
                }
            }
        }
    }
}

@Composable
private fun DaysRow(title: String, description: String, days: Int, onChange: (Int) -> Unit) {
    val c = Caldash.colors
    val focusManager = LocalFocusManager.current
    var input by remember { mutableStateOf(days.toString()) }
    var hadFocus by remember { mutableStateOf(false) }
    val latestDays by rememberUpdatedState(days)
    val latestOnChange by rememberUpdatedState(onChange)
    LaunchedEffect(days) { input = days.toString() }

    fun commit(resetInvalid: Boolean) {
        val parsed = input.toIntOrNull()?.takeIf { it in 1..3650 }
        if (parsed != null) {
            if (parsed != latestDays) latestOnChange(parsed)
        } else if (resetInvalid) {
            input = latestDays.toString()
        }
    }

    DisposableEffect(Unit) {
        onDispose { commit(resetInvalid = false) }
    }

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = c.textPrimary)
            Text(description, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
        }
        Spacer(Modifier.width(12.dp))
        OutlinedTextField(
            value = input,
            onValueChange = { v -> input = v.filter(Char::isDigit).take(4) },
            label = { Text(stringResource(R.string.days)) },
            singleLine = true,
            isError = input.toIntOrNull()?.let { it !in 1..3650 } ?: true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = {
                commit(resetInvalid = true)
                focusManager.clearFocus()
            }),
            modifier = Modifier.width(120.dp).onFocusChanged { state ->
                if (hadFocus && !state.isFocused) commit(resetInvalid = true)
                hadFocus = state.isFocused
            },
        )
    }
}

@Composable
private fun TaskListRow(list: TaskListInfo, settings: Settings, entitlement: Entitlement, onUpdate: ((Settings) -> Settings) -> Unit) {
    val checked = list.id in settings.selectedTaskListIds
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = checked, onCheckedChange = { on ->
            if (on && !entitlement.unlocked && settings.selectedTaskListIds.isNotEmpty()) {
                onUpdate { it.copy(selectedTaskListIds = setOf(list.id)) }
            } else {
                onUpdate { s -> s.copy(selectedTaskListIds = if (on) s.selectedTaskListIds + list.id else s.selectedTaskListIds - list.id) }
            }
        })
        list.color?.let { ColorDot(Color(it), 12.dp); Spacer(Modifier.width(8.dp)) }
        Text(list.title, style = MaterialTheme.typography.bodyLarge, color = Caldash.colors.textPrimary)
    }
}

@Composable
private fun DisplaySection(settings: Settings, onUpdate: ((Settings) -> Settings) -> Unit) {
    val c = Caldash.colors
    Section(stringResource(R.string.display)) {
        Text(stringResource(R.string.default_view), style = MaterialTheme.typography.labelLarge, color = c.textSecondary)
        ChoiceRow(
            listOf(
                DashboardView.CALDASH to stringResource(R.string.view_caldash),
                DashboardView.MONTH to stringResource(R.string.view_month),
                DashboardView.FIVE_DAYS to stringResource(R.string.view_five_days),
                DashboardView.SCHEDULE to stringResource(R.string.view_schedule),
                DashboardView.PER_CALENDAR to stringResource(R.string.view_per_calendar),
            ),
            settings.defaultView,
        ) { v -> onUpdate { it.copy(defaultView = v) } }
        Text(stringResource(R.string.theme_style), style = MaterialTheme.typography.labelLarge, color = c.textSecondary)
        StylePicker(settings.themeStyle, c.isDark) { v -> onUpdate { it.copy(themeStyle = v) } }
        Text(stringResource(R.string.theme), style = MaterialTheme.typography.labelLarge, color = c.textSecondary)
        ChoiceRow(
            listOf(ThemeMode.LIGHT to stringResource(R.string.theme_light), ThemeMode.DARK to stringResource(R.string.theme_dark), ThemeMode.SYSTEM to stringResource(R.string.theme_system)),
            settings.themeMode,
        ) { v -> onUpdate { it.copy(themeMode = v) } }
        Text(stringResource(R.string.font_size), style = MaterialTheme.typography.labelLarge, color = c.textSecondary)
        ChoiceRow(
            listOf(
                FontSize.SMALL to stringResource(R.string.font_size_small),
                FontSize.DEFAULT to stringResource(R.string.font_size_default),
                FontSize.LARGE to stringResource(R.string.font_size_large),
            ),
            settings.fontSize,
        ) { v -> onUpdate { it.copy(fontSize = v) } }
        Text(stringResource(R.string.font_size_note), style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
        Text(stringResource(R.string.density), style = MaterialTheme.typography.labelLarge, color = c.textSecondary)
        ChoiceRow(
            listOf(
                LayoutDensity.DEFAULT to stringResource(R.string.density_default),
                LayoutDensity.COMPACT to stringResource(R.string.density_compact),
            ),
            settings.density,
        ) { v -> onUpdate { it.copy(density = v) } }
        Text(stringResource(R.string.density_note), style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
        Text(stringResource(R.string.clock_position), style = MaterialTheme.typography.labelLarge, color = c.textSecondary)
        ChoiceRow(
            listOf(
                ClockPosition.ABOVE_DATE to stringResource(R.string.clock_position_above),
                ClockPosition.BEFORE_DATE to stringResource(R.string.clock_position_before),
            ),
            settings.clockPosition,
        ) { v -> onUpdate { it.copy(clockPosition = v) } }
        ToggleRow(stringResource(R.string.animations), settings.animationsEnabled, stringResource(R.string.animations_subtitle)) { v -> onUpdate { it.copy(animationsEnabled = v) } }
        ToggleRow(stringResource(R.string.full_screen), settings.fullScreen, stringResource(R.string.full_screen_subtitle)) { v -> onUpdate { it.copy(fullScreen = v) } }
        ToggleRow(stringResource(R.string.auto_hide_controls), settings.autoHideControls, stringResource(R.string.auto_hide_controls_desc)) { v ->
            onUpdate { it.copy(autoHideControls = v) }
        }
        ToggleRow(stringResource(R.string.show_tasks_panel), settings.showTasksPanel) { v -> onUpdate { it.copy(showTasksPanel = v) } }
        ToggleRow(stringResource(R.string.show_calendar_labels), settings.showCalendarLabels, stringResource(R.string.show_calendar_labels_desc)) { v ->
            onUpdate { it.copy(showCalendarLabels = v, hiddenCalendars = emptySet()) }
        }
    }
}

/** Four live mini-previews of each style, drawn with that style's own palette. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StylePicker(selected: ThemeStyle, dark: Boolean, onSelect: (ThemeStyle) -> Unit) {
    val names = mapOf(
        ThemeStyle.MATERIAL to R.string.style_material, ThemeStyle.GLASS to R.string.style_glass,
        ThemeStyle.STARLIGHT to R.string.style_starlight, ThemeStyle.PAPER to R.string.style_paper,
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ThemeStyle.entries.forEach { style ->
            val p = caldashColors(style, dark)
            val active = style == selected
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.pressable { onSelect(style) }) {
                Box(
                    Modifier.size(150.dp, 96.dp).clip(RoundedCornerShape(16.dp))
                        .border(if (active) 3.dp else 1.dp, if (active) Caldash.colors.accent else Caldash.colors.outline, RoundedCornerShape(16.dp)),
                ) {
                    CompositionLocalProvider(LocalCaldashColors provides p) {
                        CaldashBackground {
                            Column(
                                Modifier.padding(10.dp).fillMaxSize().card(radius = p.radius * 0.5f).padding(8.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Box(Modifier.size(28.dp, 6.dp).clip(RoundedCornerShape(3.dp)).background(p.textPrimary.copy(alpha = 0.8f)))
                                listOf(0xFFE76F51, 0xFF4D96FF, 0xFF8AB17D).forEachIndexed { i, raw ->
                                    val chip = p.chip(Color(p.tint(raw.toInt())), solid = i == 0)
                                    Box(
                                        Modifier.fillMaxWidth(if (i == 1) 0.7f else 1f).height(11.dp).clip(RoundedCornerShape(4.dp))
                                            .background(chip.background)
                                            .then(if (chip.border != null) Modifier.border(1.dp, chip.border, RoundedCornerShape(4.dp)) else Modifier),
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    stringResource(names.getValue(style)), style = MaterialTheme.typography.labelLarge,
                    color = if (active) Caldash.colors.accent else Caldash.colors.textPrimary,
                )
            }
        }
    }
}

@Composable
private fun ScreenSection(settings: Settings, env: SettingsEnv, actions: SettingsActions, onUpdate: ((Settings) -> Settings) -> Unit) {
    val c = Caldash.colors
    Section(stringResource(R.string.screen_control)) {
        listOf(
            Triple(ScreenMode.ALWAYS_ON, R.string.screen_always_on, R.string.screen_always_on_desc),
            Triple(ScreenMode.SMART, R.string.screen_smart, R.string.screen_smart_desc),
            Triple(ScreenMode.BATTERY_SAVER, R.string.screen_battery, R.string.screen_battery_desc),
        ).forEach { (mode, title, desc) ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).pressable { onUpdate { it.copy(screenMode = mode) } }.padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = settings.screenMode == mode, onClick = { onUpdate { it.copy(screenMode = mode) } })
                Column {
                    Text(stringResource(title), style = MaterialTheme.typography.bodyLarge, color = c.textPrimary)
                    Text(stringResource(desc), style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                }
            }
        }
        if (settings.screenMode != ScreenMode.ALWAYS_ON) {
            ToggleRow(stringResource(R.string.allow_screen_off), env.screenOffAllowed, stringResource(R.string.allow_screen_off_desc)) { actions.setScreenOffAllowed(it) }
            if (!env.exactAlarms) Hint(stringResource(R.string.exact_alarm_needed), stringResource(R.string.grant), actions::openExactAlarmSettings)
        }
        ToggleRow(stringResource(R.string.use_as_home), env.homeEnabled, stringResource(R.string.use_as_home_desc)) { actions.setHomeApp(it) }
        if (env.homeEnabled && !env.isDefaultHome) Hint(stringResource(R.string.choose_home_hint), stringResource(R.string.choose), actions::openHomeSettings)
        ToggleRow(stringResource(R.string.allow_automation), settings.allowAutomation, stringResource(R.string.allow_automation_desc)) { v ->
            onUpdate { it.copy(allowAutomation = v) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RemindersSection(
    settings: Settings, calendars: List<CalendarInfo>, env: SettingsEnv, actions: SettingsActions, onUpdate: ((Settings) -> Settings) -> Unit,
) {
    val c = Caldash.colors
    Section(stringResource(R.string.reminders), stringResource(R.string.reminders_subtitle)) {
        ToggleRow(stringResource(R.string.reminder_popup), settings.remindersEnabled) { v -> onUpdate { it.copy(remindersEnabled = v) } }
        // A calendar can turn its popups on while they are off globally, and then uses the times, sound and hours below.
        if (settings.anyPopups) GlobalReminderSettings(settings, env, actions, onUpdate)
        if (calendars.isNotEmpty()) CalendarAlertsList(settings, calendars, actions, onUpdate)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GlobalReminderSettings(settings: Settings, env: SettingsEnv, actions: SettingsActions, onUpdate: ((Settings) -> Settings) -> Unit) {
    val c = Caldash.colors
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            settings.reminderMinutes.forEach { m ->
                InputChip(
                    selected = true,
                    onClick = { onUpdate { s -> s.copy(reminderMinutes = s.reminderMinutes - m) } },
                    label = { Text(pluralStringResource(R.plurals.minutes_before, m, m)) },
                    trailingIcon = { Icon(Icons.Filled.Close, stringResource(R.string.remove), Modifier.size(16.dp)) },
                )
            }
            var adding by remember { mutableStateOf(false) }
            if (adding) {
                var input by remember { mutableStateOf("") }
                val focus = remember { FocusRequester() }
                fun confirm() {
                    input.toIntOrNull()?.let { m -> onUpdate { s -> s.withReminder(m) } }
                    adding = false
                }
                BackHandler { adding = false }
                LaunchedEffect(Unit) { focus.requestFocus() }
                OutlinedTextField(
                    value = input,
                    onValueChange = { v -> input = v.filter(Char::isDigit).take(4) },
                    label = { Text(stringResource(R.string.minutes)) },
                    singleLine = true,
                    isError = input.toIntOrNull()?.let { it !in 1..Settings.MAX_REMINDER_MINUTES || it in settings.reminderMinutes } ?: false,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { confirm() }),
                    modifier = Modifier.width(140.dp).focusRequester(focus),
                )
                ChipIconButton(Icons.Filled.Check, stringResource(android.R.string.ok), ::confirm)
            } else if (settings.reminderMinutes.size < Settings.MAX_REMINDERS) {
                ChipIconButton(Icons.Filled.Add, stringResource(R.string.add)) { adding = true }
            }
        }
        ToggleRow(stringResource(R.string.reminder_sound), settings.reminderSoundEnabled) { v -> onUpdate { it.copy(reminderSoundEnabled = v) } }
        if (settings.reminderSoundEnabled) {
            ReminderSound.entries.forEach { sound ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = settings.reminderSound == sound, onClick = { onUpdate { it.copy(reminderSound = sound) }; actions.previewSound(sound) })
                    Text(stringResource(sound.label), style = MaterialTheme.typography.bodyLarge, color = c.textPrimary, modifier = Modifier.weight(1f))
                    RoundIconButton(Icons.Filled.PlayArrow, stringResource(R.string.preview), { actions.previewSound(sound) })
                }
            }
        }
        ToggleRow(stringResource(R.string.dnd), settings.dndEnabled, stringResource(R.string.dnd_desc)) { v -> onUpdate { it.copy(dndEnabled = v) } }
        if (settings.dndEnabled) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TimeField(stringResource(R.string.dnd_from), settings.dndStartMinute) { m -> onUpdate { it.copy(dndStartMinute = m) } }
                TimeField(stringResource(R.string.dnd_until), settings.dndEndMinute) { m -> onUpdate { it.copy(dndEndMinute = m) } }
            }
        }
        if (!env.notificationPermission) Hint(stringResource(R.string.notification_permission_hint), stringResource(R.string.grant), actions::requestNotificationPermission)
        OutlinedButton(onClick = actions::testReminder) { Text(stringResource(R.string.test_reminder)) }
    }
}

private val ReminderSound.label: Int
    get() = when (this) {
        ReminderSound.CHIME -> R.string.sound_chime
        ReminderSound.MARIMBA -> R.string.sound_marimba
        ReminderSound.BELL -> R.string.sound_bell
        ReminderSound.BUBBLE -> R.string.sound_bubble
        ReminderSound.HARP -> R.string.sound_harp
        ReminderSound.KALIMBA -> R.string.sound_kalimba
        ReminderSound.DOORBELL -> R.string.sound_doorbell
        ReminderSound.TWINKLE -> R.string.sound_twinkle
        ReminderSound.BOWL -> R.string.sound_bowl
        ReminderSound.PIZZICATO -> R.string.sound_pizzicato
    }

/** Selected calendars; tap one to override the global popup, sound or Do not disturb for it. */
@Composable
private fun CalendarAlertsList(settings: Settings, calendars: List<CalendarInfo>, actions: SettingsActions, onUpdate: ((Settings) -> Settings) -> Unit) {
    val c = Caldash.colors
    var editing by remember { mutableStateOf<Long?>(null) }
    Text(stringResource(R.string.calendar_alerts), style = MaterialTheme.typography.labelLarge, color = c.textSecondary, modifier = Modifier.padding(top = 8.dp))
    Text(stringResource(R.string.calendar_alerts_desc), style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
    calendars.forEach { cal ->
        val alerts = settings.alertsFor(cal.id)
        Column {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).pressable { editing = if (editing == cal.id) null else cal.id }.padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ColorDot(Color(cal.color), 16.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(cal.name, style = MaterialTheme.typography.bodyLarge, color = c.textPrimary)
                    Text(
                        stringResource(if (alerts.isDefault) R.string.calendar_alerts_default else R.string.calendar_alerts_custom),
                        style = MaterialTheme.typography.bodySmall, color = c.textSecondary,
                    )
                }
                Icon(if (editing == cal.id) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, null, tint = c.textSecondary)
            }
            AnimatedVisibility(editing == cal.id, enter = expandVertically(), exit = shrinkVertically()) {
                CalendarAlertsEditor(alerts, actions) { update -> onUpdate { it.withCalendarAlerts(cal.id, update(it.alertsFor(cal.id))) } }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CalendarAlertsEditor(alerts: CalendarAlerts, actions: SettingsActions, onChange: ((CalendarAlerts) -> CalendarAlerts) -> Unit) {
    val c = Caldash.colors
    val default = stringResource(R.string.alerts_default)
    val on = stringResource(R.string.alerts_on)
    val off = stringResource(R.string.alerts_off)
    Column(Modifier.padding(start = 28.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.reminder_popup), style = MaterialTheme.typography.labelLarge, color = c.textSecondary)
        ChoiceRow(listOf(null to default, true to on, false to off), alerts.popup) { v -> onChange { it.copy(popup = v) } }

        // Default follows the global sound, Off mutes this calendar, a sound plays only for this calendar.
        Text(stringResource(R.string.reminder_sound), style = MaterialTheme.typography.labelLarge, color = c.textSecondary)
        val soundChoice: Any? = if (alerts.soundEnabled == true) alerts.sound else alerts.soundEnabled
        ChoiceRow(
            listOf<Pair<Any?, String>>(null to default, false to off) + ReminderSound.entries.map { it to stringResource(it.label) },
            soundChoice,
        ) { v ->
            when (v) {
                is ReminderSound -> { onChange { it.copy(soundEnabled = true, sound = v) }; actions.previewSound(v) }
                else -> onChange { it.copy(soundEnabled = v as Boolean?, sound = null) }
            }
        }

        Text(stringResource(R.string.dnd), style = MaterialTheme.typography.labelLarge, color = c.textSecondary)
        ChoiceRow(listOf(null to default, false to off, true to stringResource(R.string.dnd_own_hours)), alerts.dnd) { v -> onChange { it.copy(dnd = v) } }
        if (alerts.dnd == true) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TimeField(stringResource(R.string.dnd_from), alerts.dndStartMinute) { m -> onChange { it.copy(dndStartMinute = m) } }
                TimeField(stringResource(R.string.dnd_until), alerts.dndEndMinute) { m -> onChange { it.copy(dndEndMinute = m) } }
            }
        }
    }
}

/** A labelled time of day (minutes after midnight) that opens a clock picker in the device's 12/24-hour format. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeField(label: String, minuteOfDay: Int, onChange: (Int) -> Unit) {
    val c = Caldash.colors
    val formats = LocalFormats.current
    var picking by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = c.textSecondary)
        OutlinedButton(onClick = { picking = true }) { Text(formats.time(LocalTime.of(minuteOfDay / 60, minuteOfDay % 60))) }
    }
    if (picking) {
        val state = rememberTimePickerState(minuteOfDay / 60, minuteOfDay % 60, formats.is24h)
        AlertDialog(
            onDismissRequest = { picking = false },
            title = { Text(label) },
            text = { TimePicker(state) },
            confirmButton = {
                TextButton(onClick = { onChange(state.hour * 60 + state.minute); picking = false }) { Text(stringResource(android.R.string.ok)) }
            },
            dismissButton = { TextButton(onClick = { picking = false }) { Text(stringResource(android.R.string.cancel)) } },
        )
    }
}

@Composable
private fun WeatherSection(
    settings: Settings, entitlement: Entitlement, env: SettingsEnv, actions: SettingsActions,
    onUpdate: ((Settings) -> Settings) -> Unit, onUpgrade: () -> Unit,
) {
    val c = Caldash.colors
    Section(stringResource(R.string.weather)) {
        if (!entitlement.unlocked) {
            Hint(stringResource(R.string.weather_pro_only), stringResource(R.string.upgrade), onUpgrade)
            return@Section
        }
        ToggleRow(stringResource(R.string.show_weather), settings.weatherEnabled) { v ->
            onUpdate { it.copy(weatherEnabled = v) }
            if (v && !env.locationPermission) actions.requestLocationPermission()
        }
        if (settings.weatherEnabled) {
            if (!env.locationPermission) Hint(stringResource(R.string.location_permission_needed), stringResource(R.string.grant), actions::requestLocationPermission)
            if (!env.weatherConfigured) Hint(stringResource(R.string.weather_not_configured))
            Text(stringResource(R.string.temperature_unit), style = MaterialTheme.typography.labelLarge, color = c.textSecondary)
            ChoiceRow(listOf(TemperatureUnit.CELSIUS to "°C", TemperatureUnit.FAHRENHEIT to "°F"), settings.temperatureUnit) { v -> onUpdate { it.copy(temperatureUnit = v) } }
        }
    }
}

@Composable
private fun AutoAnswerSection(
    settings: Settings, entitlement: Entitlement, env: SettingsEnv, actions: SettingsActions,
    onUpdate: ((Settings) -> Settings) -> Unit, onUpgrade: () -> Unit,
) {
    Section(stringResource(R.string.call_auto_answer)) {
        if (!entitlement.unlocked) {
            Hint(stringResource(R.string.call_auto_answer_pro), stringResource(R.string.upgrade), onUpgrade)
            return@Section
        }
        val needsPhonePermissions = env.canMakePhoneCalls && !env.phoneCallPermissions && settings.autoAnswerCallers.isEmpty()
        ToggleRow(stringResource(R.string.call_auto_answer_toggle), settings.autoAnswerEnabled, stringResource(R.string.call_auto_answer_detail)) { enabled ->
            onUpdate { it.copy(autoAnswerEnabled = enabled) }
            if (enabled && needsPhonePermissions) actions.requestPhoneCallPermissions()
        }
        if (settings.autoAnswerEnabled && !env.callNotificationAccess) {
            Hint(stringResource(R.string.call_notification_access), stringResource(R.string.grant), actions::openCallNotificationSettings)
        }
        if (settings.autoAnswerEnabled && needsPhonePermissions) {
            Hint(stringResource(R.string.call_phone_permission), stringResource(R.string.grant), actions::requestPhoneCallPermissions)
        }
        Text(stringResource(R.string.call_answer_delay), style = MaterialTheme.typography.labelLarge, color = Caldash.colors.textSecondary)
        ChoiceRow(Settings.AUTO_ANSWER_DELAYS.map { it to stringResource(R.string.call_delay_seconds, it) }, settings.autoAnswerDelaySeconds) { delay ->
            onUpdate { it.copy(autoAnswerDelaySeconds = delay) }
        }
        CallAllowlist(settings.autoAnswerCallers) { callers -> onUpdate { it.copy(autoAnswerCallers = callers) } }
    }
}

@Composable
private fun CallAllowlist(callers: Set<String>, onSave: (Set<String>) -> Unit) {
    var draft by remember { mutableStateOf<String?>(null) }
    Hint(
        stringResource(if (callers.isEmpty()) R.string.call_allowlist_all else R.string.call_allowlist_selected),
        stringResource(R.string.call_allowlist_edit),
    ) { draft = callers.sorted().joinToString("\n") }
    val text = draft ?: return
    AlertDialog(
        onDismissRequest = { draft = null },
        title = { Text(stringResource(R.string.call_allowlist_edit)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.call_allowlist_help))
                OutlinedTextField(
                    value = text,
                    onValueChange = { draft = it },
                    label = { Text(stringResource(R.string.call_allowlist_entries)) },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                    maxLines = 4,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toSet())
                draft = null
            }) { Text(stringResource(R.string.call_allowlist_save)) }
        },
        dismissButton = { TextButton(onClick = { draft = null }) { Text(stringResource(android.R.string.cancel)) } },
    )
}

@Composable
private fun EditingSection(settings: Settings, tasks: TasksState, onUpdate: ((Settings) -> Settings) -> Unit) {
    Section(stringResource(R.string.editing), stringResource(R.string.editing_subtitle)) {
        ToggleRow(stringResource(R.string.allow_event_editing), settings.allowEventEditing, stringResource(R.string.allow_event_editing_desc)) { v -> onUpdate { it.copy(allowEventEditing = v) } }
        val hasTasks = tasks.hasSource(settings.googleTasksAccount)
        ToggleRow(
            stringResource(R.string.allow_task_completion),
            settings.allowTaskCompletion && hasTasks,
            stringResource(if (hasTasks) R.string.allow_task_completion_desc else R.string.allow_task_completion_no_tasks),
            enabled = hasTasks,
        ) { v -> onUpdate { it.copy(allowTaskCompletion = v) } }
    }
}

@Composable
private fun AboutSection(settings: Settings, onUpdate: ((Settings) -> Settings) -> Unit) {
    val c = Caldash.colors
    val context = LocalContext.current
    Section(stringResource(R.string.about)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Caldash ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodyLarge, color = c.textPrimary, modifier = Modifier.weight(1f))
            if (BuildConfig.DEBUG) Pill("debug", c.today)
        }
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).pressable {
                try {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(PRIVACY_POLICY_URL)))
                } catch (_: ActivityNotFoundException) {
                    // No browser available to show the policy.
                }
            }.padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.privacy_policy), style = MaterialTheme.typography.bodyLarge, color = c.textPrimary)
        }
        if (BuildConfig.DEBUG) {
            ToggleRow("Simulate PRO (debug builds only)", settings.debugForcePro) { v -> onUpdate { it.copy(debugForcePro = v) } }
        }
    }
}

private const val PRIVACY_POLICY_URL = "https://caldash.ramadas.net/privacy"
