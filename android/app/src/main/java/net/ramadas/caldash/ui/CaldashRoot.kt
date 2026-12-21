package net.ramadas.caldash.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import dev.chrisbanes.haze.hazeSource
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import net.ramadas.caldash.R
import net.ramadas.caldash.data.CalendarEvent
import net.ramadas.caldash.data.settings.ClockPosition
import net.ramadas.caldash.data.settings.DashboardView
import net.ramadas.caldash.data.settings.Settings
import net.ramadas.caldash.ui.components.AppsDrawer
import net.ramadas.caldash.ui.components.CaldashIcons
import net.ramadas.caldash.ui.components.CaldashPanel
import net.ramadas.caldash.ui.components.CalendarLabels
import net.ramadas.caldash.ui.components.ClockBlock
import net.ramadas.caldash.ui.components.DateFirstClock
import net.ramadas.caldash.ui.components.DayDetails
import net.ramadas.caldash.ui.components.EventDetails
import net.ramadas.caldash.ui.components.LocalFormats
import net.ramadas.caldash.ui.components.LocalGlassBackdrop
import net.ramadas.caldash.ui.components.Overlay
import net.ramadas.caldash.ui.components.OverdueTasksPopup
import net.ramadas.caldash.ui.components.PeriodBar
import net.ramadas.caldash.ui.components.ReminderPopup
import net.ramadas.caldash.ui.components.RoundIconButton
import net.ramadas.caldash.ui.components.SettingsButton
import net.ramadas.caldash.ui.components.TaskDetails
import net.ramadas.caldash.ui.components.TasksPanel
import net.ramadas.caldash.ui.components.UpgradeDialog
import net.ramadas.caldash.ui.components.ViewMenuButton
import net.ramadas.caldash.ui.components.DayWeather
import net.ramadas.caldash.ui.components.card
import net.ramadas.caldash.ui.settings.SettingsActions
import net.ramadas.caldash.ui.settings.SettingsEnv
import net.ramadas.caldash.ui.settings.SettingsScreen
import net.ramadas.caldash.ui.theme.Caldash
import net.ramadas.caldash.ui.theme.motion
import net.ramadas.caldash.ui.theme.motionOf
import net.ramadas.caldash.ui.theme.tint
import net.ramadas.caldash.ui.theme.CaldashBackground
import net.ramadas.caldash.ui.theme.CaldashTheme
import net.ramadas.caldash.ui.theme.LocalSpacing
import net.ramadas.caldash.ui.theme.ScaledText
import net.ramadas.caldash.ui.theme.spaced
import net.ramadas.caldash.data.settings.ThemeStyle
import net.ramadas.caldash.ui.views.FiveDayView
import net.ramadas.caldash.ui.views.MonthView
import net.ramadas.caldash.ui.views.PerCalendarView
import net.ramadas.caldash.ui.views.ScheduleView
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.onStart
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

@Composable
fun CaldashRoot(
    vm: DashboardViewModel,
    settings: Settings,
    env: SettingsEnv,
    actions: SettingsActions,
    onEditEvent: (CalendarEvent) -> Unit,
) {
    val nav by vm.nav.collectAsStateWithLifecycle()
    val data by vm.data.collectAsStateWithLifecycle()
    val weatherState by vm.weather.collectAsStateWithLifecycle()
    val now by vm.clock.collectAsStateWithLifecycle()
    val entitlement by vm.entitlement.collectAsStateWithLifecycle()
    val tasksState by vm.tasksState.collectAsStateWithLifecycle()
    val reminders by vm.reminders.collectAsStateWithLifecycle()
    val overdueTasks by vm.overdueTasks.collectAsStateWithLifecycle()
    var viewMenuOpen by remember { mutableStateOf(false) }
    val calendarPermission by vm.calendarPermission.collectAsStateWithLifecycle()
    val price by vm.proPrice.collectAsStateWithLifecycle()

    val today = remember(now) { LocalDate.now() }
    val focusDay by vm.focusDay.collectAsStateWithLifecycle()
    val weather = weatherState.weather
    val forecast = remember(weather) { weather?.daily?.associateBy { it.date }.orEmpty() }
    val palette = Caldash.colors
    val tasks = remember(tasksState, settings, entitlement.unlocked, today, palette) {
        vm.visibleTasks(tasksState, settings, entitlement).map { t -> t.color?.let { t.copy(color = palette.tint(it)) } ?: t }
    }
    val showTasks = settings.showTasksPanel && settings.selectedTaskListIds.isNotEmpty() && !settings.tasksOnCalendar
    // With "tasks on the calendar", tasks become all-day entries and each list gets a per-calendar column.
    val accent = Caldash.colors.accent.toArgb()
    val taskLists = remember(tasks, settings.tasksOnCalendar, accent) {
        if (settings.tasksOnCalendar) DashboardRules.taskListCalendars(tasks, accent) else emptyMap()
    }
    // Styles may restyle calendar colours (Paper mutes them like colour e-ink).
    val events = remember(data.events, palette) { data.events.map { it.copy(color = palette.tint(it.color)) } }
    val columns = remember(data.visibleCalendars, taskLists, palette) {
        data.visibleCalendars.map { it.copy(color = palette.tint(it.color)) } + taskLists.values
    }
    val entries = remember(events, tasks, taskLists, focusDay) {
        if (taskLists.isEmpty()) events
        else (events + DashboardRules.tasksAsEvents(tasks, focusDay, ZoneId.systemDefault(), taskLists))
            .sortedWith(compareBy({ it.startDate }, { !it.allDay }, { it.task != null }, { it.start }, { it.title }))
    }
    val labelKeys = remember(taskLists) { taskLists.entries.associate { (listId, cal) -> cal.id to listId } }
    val labelKey = remember(labelKeys) { { id: Long -> labelKeys[id] ?: id.toString() } }
    val shownEntries = remember(entries, settings.hiddenCalendars, labelKey) {
        if (settings.hiddenCalendars.isEmpty()) entries else entries.filter { labelKey(it.calendarId) !in settings.hiddenCalendars }
    }
    val isCalendarHidden: (net.ramadas.caldash.data.CalendarInfo) -> Boolean = { labelKey(it.id) in settings.hiddenCalendars }
    val toggleCalendarLabel: (net.ramadas.caldash.data.CalendarInfo) -> Unit = { cal ->
        val key = labelKey(cal.id)
        vm.updateSettings { s -> s.copy(hiddenCalendars = if (key in s.hiddenCalendars) s.hiddenCalendars - key else s.hiddenCalendars + key) }
    }
    val onEntry: (CalendarEvent) -> Unit = { e -> e.task?.let { vm.openTask(it) } ?: vm.openEvent(e) }

    // Honor the user's "Time to take action" setting when hiding the header controls.
    val autoHide = settings.autoHideControls
    val accessibility = LocalAccessibilityManager.current
    // Taps go through a flow, not composition state, so a touch restarts the timer without recomposing the root.
    val touches = remember { MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST) }
    var controlsVisible by remember { mutableStateOf(true) }
    LaunchedEffect(autoHide, viewMenuOpen, nav.showSettings, nav.showApps, accessibility) {
        controlsVisible = true
        if (autoHide && !viewMenuOpen && !nav.showSettings && !nav.showApps) {
            touches.onStart { emit(Unit) }.collectLatest {
                controlsVisible = true
                delay(accessibility?.calculateRecommendedTimeoutMillis(
                    CONTROLS_AUTO_HIDE_MS, containsIcons = true, containsText = true, containsControls = true,
                ) ?: CONTROLS_AUTO_HIDE_MS)
                controlsVisible = false
            }
        }
    }
    // Observes touches before the dashboard handles them, without consuming: taps on events and days work as usual.
    val touchObserver = if (autoHide) Modifier.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                if (awaitPointerEvent(PointerEventPass.Initial).type == PointerEventType.Press) touches.tryEmit(Unit)
            }
        }
    } else Modifier

    var expandedOverdueDate by rememberSaveable(focusDay) { mutableStateOf<String?>(null) }
    var caldashTasksSelected by rememberSaveable { mutableStateOf(false) }
    val caldashScheduleState = rememberLazyListState()
    Box(Modifier.fillMaxSize().then(touchObserver)) {
        // The "Density" setting widens paddings and gaps of the dashboard surface (Dp.spaced()).
        CompositionLocalProvider(LocalSpacing provides settings.density.spacing) {
            // No caption bar: the system window handle floats over the empty middle of the header.
            val systemInsets = WindowInsets.navigationBars.union(WindowInsets.displayCutout).union(WindowInsets.ime)
            val contentInsets = if (settings.fullScreen) systemInsets else systemInsets.union(WindowInsets.statusBars)
            val glassBackdrop = LocalGlassBackdrop.current
            val blurBody = nav.dayDetails != null || nav.selectedEvent != null || nav.selectedTask != null || nav.showApps || nav.showUpgrade || reminders.isNotEmpty() || overdueTasks.isNotEmpty() || viewMenuOpen
            val bodySource = if (glassBackdrop != null && blurBody) Modifier.hazeSource(glassBackdrop, zIndex = 1f) else Modifier
            BoxWithConstraints(Modifier.fillMaxSize().then(bodySource).windowInsetsPadding(contentInsets).padding(start = 20.dp.spaced(), end = 20.dp.spaced(), bottom = 20.dp.spaced(), top = 12.dp.spaced())) {
                val width = maxWidth
                val landscape = maxWidth > maxHeight
                val narrow = maxWidth < 720.dp
                var previousLandscape by remember { mutableStateOf(landscape) }
                if (previousLandscape != landscape) {
                    SideEffect {
                        // The old offset can be taller than a compact row, even though the anchor index is unchanged.
                        caldashScheduleState.requestScrollToItem(caldashScheduleState.firstVisibleItemIndex)
                        previousLandscape = landscape
                    }
                }
                // Themes change the look only; the layout and navigation are identical for all of them.
                // The "Font size" setting scales the content (clock, weather, calendar, tasks) via ScaledText;
                // the view button, period bar, header buttons and popups keep the standard size.
                val textScale = settings.fontSize.scale
                val clock: @Composable (Boolean) -> Unit = { large ->
                    ScaledText(textScale) {
                        if (settings.clockPosition == ClockPosition.BEFORE_DATE) ClockBlock(now, inline = true, weather = weather, unit = settings.temperatureUnit)
                        else if (palette.skylightLayout) DateFirstClock(now, weather = weather, unit = settings.temperatureUnit)
                        else ClockBlock(now, large = large, weather = weather, unit = settings.temperatureUnit)
                    }
                }
                Column(Modifier.fillMaxSize()) {
                    // Header
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) { clock(landscape || !narrow) }
                        Spacer(Modifier.width(12.dp))
                        AutoHide(controlsVisible) {
                            HeaderButtons(env.homeEnabled, vm, nav.view, narrow, viewMenuOpen) { viewMenuOpen = it }
                        }
                    }
                    Spacer(Modifier.height(16.dp.spaced()))

                    // Body
                    val body: @Composable (Modifier) -> Unit = { m ->
                        Column(m) {
                            when {
                                !calendarPermission -> EmptyState(
                                    stringResource(R.string.welcome_title), stringResource(R.string.welcome_body),
                                    stringResource(R.string.grant_calendar_access), actions::requestCalendarPermission,
                                )
                                data.loaded && data.visibleCalendars.isEmpty() -> EmptyState(
                                    stringResource(R.string.choose_calendars_title), stringResource(R.string.choose_calendars_body),
                                    stringResource(R.string.open_settings), { vm.openSettings(true) },
                                )
                                else -> MainContent(vm, nav, entries, shownEntries, columns, forecast, settings, today, focusDay, now, narrow, !landscape, onEntry, isCalendarHidden, toggleCalendarLabel)
                            }
                        }
                    }
                    val calendarsReady = calendarPermission && (!data.loaded || data.visibleCalendars.isNotEmpty())
                    val showCaldash = nav.view == DashboardView.CALDASH && calendarsReady
                    val showSidePanel = showTasks || showCaldash
                    var panelIsCaldash by remember { mutableStateOf(showCaldash) }
                    if (showSidePanel) panelIsCaldash = showCaldash
                    if (landscape) {
                        Row(Modifier.fillMaxSize()) {
                            body(Modifier.weight(1f).fillMaxHeight())
                            AnimatedVisibility(showSidePanel, enter = fadeIn(motion()) + slideInHorizontally(motion()) { it }, exit = fadeOut(motion()) + slideOutHorizontally(motion()) { it }) {
                                Row {
                                    Spacer(Modifier.width(16.dp.spaced()))
                                    if (panelIsCaldash) CaldashPanel(
                                        today, focusDay, now, shownEntries, forecast, settings.temperatureUnit, onEntry,
                                        tasks, settings.allowTaskCompletion, vm::openTask,
                                        { vm.setTaskCompleted(it, !it.completed) },
                                        showTasksTab = showTasks,
                                        tasksSelected = caldashTasksSelected,
                                        onTasksSelectedChange = { caldashTasksSelected = it },
                                        scheduleListState = caldashScheduleState,
                                        expandedOverdueDate = expandedOverdueDate,
                                        onExpandedOverdueDateChange = { expandedOverdueDate = it },
                                        textScale = textScale,
                                        modifier = Modifier.width(if (width > 1100.dp) 340.dp else 280.dp).fillMaxHeight(),
                                    ) else ScaledText(textScale) {
                                        TasksPanel(
                                            tasks, today, settings.allowTaskCompletion, vm::openTask,
                                            { vm.setTaskCompleted(it, !it.completed) },
                                            Modifier.width(if (width > 1100.dp) 340.dp else 280.dp).fillMaxHeight(),
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        Column(Modifier.fillMaxSize()) {
                            body(Modifier.weight(if (showCaldash) 2f else 1f).fillMaxWidth())
                            if (showSidePanel) {
                                Spacer(Modifier.height(16.dp.spaced()))
                                if (showCaldash) CaldashPanel(
                                    today, focusDay, now, shownEntries, forecast, settings.temperatureUnit, onEntry,
                                    tasks, settings.allowTaskCompletion, vm::openTask,
                                    { vm.setTaskCompleted(it, !it.completed) },
                                    showTasksTab = showTasks,
                                    tasksSelected = caldashTasksSelected,
                                    onTasksSelectedChange = { caldashTasksSelected = it },
                                    scheduleListState = caldashScheduleState,
                                    expandedOverdueDate = expandedOverdueDate,
                                    onExpandedOverdueDateChange = { expandedOverdueDate = it },
                                    textScale = textScale,
                                    modifier = Modifier.fillMaxWidth().weight(1f),
                                    compactSchedule = true,
                                ) else ScaledText(textScale) {
                                    TasksPanel(
                                        tasks, today, settings.allowTaskCompletion, vm::openTask,
                                        { vm.setTaskCompleted(it, !it.completed) },
                                        Modifier.fillMaxWidth().height(260.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Overlays (lowest to highest priority)
        Overlay(nav.dayDetails != null, { vm.openDay(null) }) {
            nav.dayDetails?.let { d ->
                DayDetails(d, today, shownEntries.filter { it.occursOn(d) }, { vm.openDay(null); onEntry(it) }, { vm.openDay(null) })
            }
        }
        Overlay(nav.selectedEvent != null, { vm.openEvent(null) }) {
            nav.selectedEvent?.let { e ->
                // Show the latest copy, so notification changes synced while the popup is open appear right away.
                val live = shownEntries.firstOrNull { it.key == e.key } ?: e
                val defaults = if (settings.popupFor(live.calendarId)) settings.reminderMinutes else emptyList()
                // View-only shared calendars can't be edited; the calendar app would open a new event instead.
                val canEdit = settings.allowEventEditing && data.calendars.any { it.id == live.calendarId && it.writable }
                EventDetails(live, defaults, canEdit, { onEditEvent(live) }, { vm.openEvent(null) })
            }
        }
        // The closed task stays drawn while the popup fades out.
        var shownTask by remember { mutableStateOf(nav.selectedTask) }
        if (nav.selectedTask != null) shownTask = nav.selectedTask
        Overlay(nav.selectedTask != null, { vm.openTask(null) }) {
            shownTask?.let { t ->
                val live = tasksState.items.firstOrNull { it.key == t.key } ?: t
                TaskDetails(live, settings.allowTaskCompletion, { onSaved -> vm.setTaskCompleted(live, !live.completed, onSaved) }, { vm.openTask(null) })
            }
        }
        Overlay(nav.showApps, { vm.openApps(false) }) {
            AppsDrawer(settings.selectedLauncherApps, vm::updateSettings) { vm.openApps(false) }
        }

        AnimatedVisibility(
            nav.showSettings,
            enter = slideInHorizontally(motion(380)) { it / 4 } + fadeIn(motion(300)),
            exit = slideOutHorizontally(motion(300)) { it / 4 } + fadeOut(motion(220)),
        ) {
            // Styles apply to the dashboard only; settings always use the native Material look.
            CaldashTheme(settings.themeMode, ThemeStyle.MATERIAL, settings.animationsEnabled) {
                CaldashBackground {
                    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                        SettingsScreen(
                            settings, entitlement, data.calendars, tasksState, env.copy(price = price), actions,
                            vm::updateSettings, { vm.openUpgrade(true) }, { vm.openSettings(false) },
                        )
                    }
                }
            }
            androidx.activity.compose.BackHandler { vm.openSettings(false) }
        }
        Overlay(nav.showUpgrade, { vm.openUpgrade(false) }) {
            UpgradeDialog(entitlement, price, price != null, { actions.buyPro() }, { vm.openUpgrade(false) })
        }
        val reminder = reminders.firstOrNull()
        val dismissReminder = {
            if (overdueTasks.isNotEmpty()) vm.dismissTaskReminder() else reminder?.let { vm.dismissReminder(it.id) }
            Unit
        }
        Overlay(reminder != null || overdueTasks.isNotEmpty(), dismissReminder, dismissOnScrim = false) {
            if (overdueTasks.isNotEmpty()) OverdueTasksPopup(overdueTasks, dismissReminder)
            else if (reminder != null) ReminderPopup(reminder, now, dismissReminder)
        }
    }
}

/** How long the header buttons stay after the last touch when "Auto-hide buttons" is on. */
private const val CONTROLS_AUTO_HIDE_MS = 5_000L

/**
 * Fades [content] in and out (instantly when transitions are off) while keeping its space, so the header doesn't shift.
 * While hidden it ignores touches: the first tap on an invisible button only brings the buttons back.
 */
@Composable
private fun AutoHide(visible: Boolean, content: @Composable () -> Unit) {
    val alpha by animateFloatAsState(if (visible) 1f else 0f, motion(400), label = "controls")
    val blockTouches = if (!visible) Modifier.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
        }
    } else Modifier
    Box(Modifier.graphicsLayer { this.alpha = alpha }.then(blockTouches)) { content() }
}

@Composable
private fun HeaderButtons(home: Boolean, vm: DashboardViewModel, view: DashboardView, narrow: Boolean, viewMenuOpen: Boolean, onViewMenuOpenChange: (Boolean) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ViewMenuButton(view, vm::selectView, showLabel = !narrow, viewMenuOpen, onViewMenuOpenChange)
        SettingsButton { vm.openSettings(true) }
        if (home) RoundIconButton(CaldashIcons.Apps, stringResource(R.string.apps), { vm.openApps(true) })
    }
}

@Composable
private fun MainContent(
    vm: DashboardViewModel,
    nav: NavState,
    events: List<CalendarEvent>,
    shownEvents: List<CalendarEvent>,
    calendars: List<net.ramadas.caldash.data.CalendarInfo>,
    forecast: Map<LocalDate, net.ramadas.caldash.data.DailyForecast>,
    settings: Settings,
    today: LocalDate,
    focusDay: LocalDate,
    now: java.time.Instant,
    narrow: Boolean,
    portrait: Boolean,
    onEntry: (CalendarEvent) -> Unit,
    isHidden: (net.ramadas.caldash.data.CalendarInfo) -> Boolean,
    onToggle: (net.ramadas.caldash.data.CalendarInfo) -> Unit,
) {
    val f = LocalFormats.current
    val days = if (narrow) 3 else 5
    val month = YearMonth.from(today).plusMonths(nav.monthOffset)
    val fiveStart = focusDay.plusDays(nav.fiveDayOffset)
    val perDay = focusDay.plusDays(nav.perCalendarOffset)
    // Period bar (same component for every view, so titles line up exactly)
    val showLabels = settings.showCalendarLabels && calendars.isNotEmpty() &&
        (nav.view == DashboardView.MONTH || nav.view == DashboardView.CALDASH || nav.view == DashboardView.FIVE_DAYS)
    val labelsBelow = showLabels && portrait && narrow
    val inlineLabels: @Composable () -> Unit = {
        if (showLabels && !labelsBelow) CalendarLabels(calendars, isHidden = isHidden, onToggle = onToggle)
    }
    when (nav.view) {
        DashboardView.MONTH, DashboardView.CALDASH -> PeriodBar(
            f.format(f.monthYear, month), { vm.shiftMonth(-1) }, vm::goToday, { vm.shiftMonth(1) },
            compactTitle = portrait && narrow, trailing = inlineLabels,
        )
        DashboardView.FIVE_DAYS -> PeriodBar(
            "${f.format(f.dayMonth, fiveStart)} – ${f.format(f.dayMonth, fiveStart.plusDays(days - 1L))}",
            { vm.shiftFiveDays(-1, days) }, vm::goToday, { vm.shiftFiveDays(1, days) }, trailing = inlineLabels,
        )
        // Schedule and Per calendar already name the calendar on every entry, so no labels there; Per calendar shows the day's weather instead.
        DashboardView.SCHEDULE -> PeriodBar(stringResource(R.string.upcoming), {}, {}, {}, showNavigation = false)
        DashboardView.PER_CALENDAR -> PeriodBar(
            f.relativeDay(perDay, today), { vm.shiftPerCalendarDay(-1) }, vm::goToday, { vm.shiftPerCalendarDay(1) },
            trailingYields = false,
            trailing = { forecast[perDay]?.let { DayWeather(it, settings.temperatureUnit) } },
        )
    }
    if (labelsBelow) CalendarLabels(calendars, isHidden = isHidden, onToggle = onToggle)
    Spacer(Modifier.height(12.dp.spaced()))

    val swipe = remember { mutableFloatStateOf(0f) }
    val shift: (Long) -> Unit = { d ->
        when (nav.view) {
            DashboardView.MONTH, DashboardView.CALDASH -> vm.shiftMonth(d)
            DashboardView.FIVE_DAYS -> vm.shiftFiveDays(d, days)
            DashboardView.PER_CALENDAR -> vm.shiftPerCalendarDay(d)
            DashboardView.SCHEDULE -> Unit
        }
    }
    val pageKey: Comparable<*> = when (nav.view) {
        DashboardView.MONTH, DashboardView.CALDASH -> month
        DashboardView.FIVE_DAYS -> fiveStart
        DashboardView.PER_CALENDAR -> perDay
        DashboardView.SCHEDULE -> focusDay
    }
    val animate = Caldash.animate
    AnimatedContent(
        targetState = nav.view to pageKey,
        transitionSpec = {
            val (fromView, fromKey) = initialState
            val (toView, toKey) = targetState
            if (fromView != toView) {
                (fadeIn(motionOf(animate, 300)) + androidx.compose.animation.scaleIn(motionOf(animate, 300), initialScale = 0.98f)) togetherWith fadeOut(motionOf(animate, 150))
            } else {
                @Suppress("UNCHECKED_CAST")
                val forward = (toKey as Comparable<Any>) > fromKey
                val dir = if (forward) 1 else -1
                ContentTransform(
                    slideInHorizontally(motionOf(animate, 320)) { it / 6 * dir } + fadeIn(motionOf(animate, 320)),
                    slideOutHorizontally(motionOf(animate, 260)) { -it / 6 * dir } + fadeOut(motionOf(animate, 180)),
                )
            }
        },
        label = "view",
        modifier = Modifier.fillMaxSize().pointerInput(nav.view, days) {
            detectHorizontalDragGestures(
                onDragStart = { swipe.floatValue = 0f },
                onDragEnd = {
                    val dx = swipe.floatValue
                    if (dx > 140) shift(-1) else if (dx < -140) shift(1)
                },
            ) { _, amount -> swipe.floatValue += amount }
        },
    ) { (view, key) ->
        // Render from the transition's own key so outgoing pages keep their dates while animating.
        ScaledText(settings.fontSize.scale) {
            when (view) {
                DashboardView.MONTH, DashboardView.CALDASH -> MonthView(key as YearMonth, today, shownEvents, forecast, settings.temperatureUnit, narrow, onEntry, vm::openDay, Modifier.fillMaxSize())
                DashboardView.FIVE_DAYS -> FiveDayView(key as LocalDate, today, now, shownEvents, forecast, settings.temperatureUnit, days, onEntry, Modifier.fillMaxSize())
                DashboardView.SCHEDULE -> ScheduleView(today, key as LocalDate, now, DashboardViewModel.SCHEDULE_DAYS, events, forecast, settings.temperatureUnit, onEntry, Modifier.fillMaxSize())
                DashboardView.PER_CALENDAR -> PerCalendarView(key as LocalDate, today, now, calendars, events, onEntry, Modifier.fillMaxSize())
            }
        }
    }
}

@Composable
private fun EmptyState(title: String, body: String, action: String, onAction: () -> Unit) {
    val c = Caldash.colors
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = 520.dp).card(radius = 28.dp).padding(36.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            androidx.compose.material3.Icon(CaldashIcons.Month, null, tint = c.accent, modifier = Modifier.width(56.dp).height(56.dp))
            Text(title, style = MaterialTheme.typography.headlineMedium, color = c.textPrimary, textAlign = TextAlign.Center)
            Text(body, style = MaterialTheme.typography.bodyLarge, color = c.textSecondary, textAlign = TextAlign.Center)
            Button(onClick = onAction, modifier = Modifier.height(52.dp)) { Text(action) }
        }
    }
}
