package net.ramadas.caldash.ui

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import net.ramadas.caldash.CaldashApp
import net.ramadas.caldash.billing.Entitlement
import net.ramadas.caldash.billing.limitedTo
import net.ramadas.caldash.data.CalendarEvent
import net.ramadas.caldash.data.CalendarInfo
import net.ramadas.caldash.data.TaskItem
import net.ramadas.caldash.data.Weather
import net.ramadas.caldash.data.settings.DashboardView
import net.ramadas.caldash.data.settings.Settings
import net.ramadas.caldash.data.tasks.TasksState
import net.ramadas.caldash.data.weather.WeatherSchedule
import java.io.IOException
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import java.time.temporal.WeekFields
import java.util.Locale

/**
 * Navigation is stored as offsets from the current month / dashboard day, so the views
 * follow midnight and the automatic switch to tomorrow until the user pages away.
 */
data class NavState(
    val view: DashboardView = DashboardView.CALDASH,
    val monthOffset: Long = 0,
    val fiveDayOffset: Long = 0,
    val perCalendarOffset: Long = 0,
    val showSettings: Boolean = false,
    val selectedEvent: CalendarEvent? = null,
    val selectedTask: TaskItem? = null,
    val dayDetails: LocalDate? = null,
    val showApps: Boolean = false,
    val showUpgrade: Boolean = false,
)

data class DataState(
    val calendars: List<CalendarInfo> = emptyList(),
    val visibleCalendars: List<CalendarInfo> = emptyList(),
    val events: List<CalendarEvent> = emptyList(),
    val loaded: Boolean = false,
)

data class WeatherState(val weather: Weather? = null, val error: Boolean = false, val loading: Boolean = false)

@OptIn(ExperimentalCoroutinesApi::class)
class DashboardViewModel(app: Application) : AndroidViewModel(app) {
    val container = (app as CaldashApp).container
    private val settingsRepo = container.settingsRepository
    private val calendarRepo = container.calendarRepository
    private val tasksRepo = container.tasksRepository

    val settings: StateFlow<Settings?> = container.settings
    val entitlement: StateFlow<Entitlement> = container.entitlement
    val clock = container.clock
    val reminders = container.coordinator.reminders
    val overdueTasks = container.coordinator.overdueTasks
    val keepScreenOn = container.coordinator.keepScreenOn
    val tasksState: StateFlow<TasksState> = tasksRepo.state
    val proPrice = container.billing.price

    private val _nav = MutableStateFlow(NavState())
    val nav: StateFlow<NavState> = _nav.asStateFlow()

    private val _data = MutableStateFlow(DataState())
    val data: StateFlow<DataState> = _data.asStateFlow()

    /**
     * Tasks drawn on the calendar ("tasks on the calendar"). Hidden lists count too: like the events,
     * they still appear in the Schedule and Per calendar views, which aren't filtered by labels.
     */
    private val calendarTasks = combine(tasksState, settings.filterNotNull(), entitlement) { state, s, ent ->
        if (!s.tasksOnCalendar) emptyList()
        else {
            val allowed = state.allowedLists(s.selectedTaskListIds, ent)
            state.items.filter { it.listId in allowed }
        }
    }

    /** The day the dashboard focuses on: today, or tomorrow once today's events are over and no shown task is overdue. */
    val focusDay: StateFlow<LocalDate> = combine(clock, _data, calendarTasks) { now, d, tasks ->
        if (!d.loaded) LocalDate.now() else DashboardRules.effectiveToday(now, ZoneId.systemDefault(), d.events, tasks)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, LocalDate.now())

    private val _weather = MutableStateFlow(WeatherState())
    val weather: StateFlow<WeatherState> = _weather.asStateFlow()

    private val _permissionsVersion = MutableStateFlow(0)
    private val _calendarPermission = MutableStateFlow(calendarRepo.hasPermission())
    val calendarPermission: StateFlow<Boolean> = _calendarPermission.asStateFlow()

    private val _tasksRefresh = MutableStateFlow(0)
    private val googleAccountMutex = Mutex()
    private val _pendingGoogleAutoSelect = MutableStateFlow<PendingGoogleAutoSelect?>(null)
    private var nextGoogleAutoSelectId = 0L

    init {
        viewModelScope.launch {
            val s = settings.filterNotNull().first()
            _nav.update { it.copy(view = s.defaultView) }
        }
        observeEvents()
        observeTasks()
        observeWeather()
    }

    // --- Events -------------------------------------------------------------------------------

    /** Covers every view for both possible dashboard days (today or tomorrow). */
    private fun rangeFor(n: NavState, today: LocalDate): Pair<LocalDate, LocalDate> {
        val gridStart = monthGridStart(YearMonth.from(today).plusMonths(n.monthOffset))
        val five = today.plusDays(n.fiveDayOffset)
        val per = today.plusDays(n.perCalendarOffset)
        val starts = listOf(gridStart, today.minusDays(1), five, per)
        val ends = listOf(gridStart.plusDays(42), today.plusDays(SCHEDULE_DAYS + 2L), five.plusDays(6), per.plusDays(2))
        return starts.min() to ends.max()
    }

    private fun observeEvents() {
        viewModelScope.launch {
            val today = clock.map { LocalDate.now() }.distinctUntilChanged()
            val range = combine(_nav, today) { n, t -> rangeFor(n, t) }.distinctUntilChanged()
            val selection = combine(settings.filterNotNull(), entitlement) { s, ent ->
                s.selectedCalendarIds.limitedTo(ent, Entitlement.FREE_CALENDARS) to s.calendarColors
            }.distinctUntilChanged()
            val changes = _permissionsVersion.flatMapLatest { calendarRepo.changes }
            combine(range, selection, changes) { r, calendars, _ -> r to calendars }.collectLatest { (r, calendars) ->
                val (selected, colors) = calendars
                _calendarPermission.value = calendarRepo.hasPermission()
                val all = calendarRepo.loadCalendars(colors)
                val visible = all.filter { it.id in selected }
                val events = calendarRepo.withAlerts(calendarRepo.loadEvents(r.first, r.second, visible))
                _data.value = DataState(all, visible, events, loaded = true)
            }
        }
    }

    // --- Tasks --------------------------------------------------------------------------------

    private fun observeTasks() {
        viewModelScope.launch {
            val otChanges = _permissionsVersion.flatMapLatest {
                if (tasksRepo.hasOpenTasksPermission()) tasksRepo.openTasksChanges().onStart { emit(Unit) } else emptyFlow<Unit>().onStart { emit(Unit) }
            }
            val config = combine(settings.filterNotNull(), _nav.map { it.showSettings }.distinctUntilChanged()) { s, inSettings ->
                TasksConfig(
                    s.selectedTaskListIds,
                    s.googleTasksAccount,
                    if (s.autoDeleteCompleted && !inSettings) s.autoDeleteAfterDays else null,
                )
            }.distinctUntilChanged()
            combine(config, otChanges, _tasksRefresh) { c, _, _ -> c }.collectLatest { c ->
                // Refresh at least every 5 minutes so Google Tasks stays current.
                while (true) {
                    val pending = _pendingGoogleAutoSelect.value
                    val refreshed = try {
                        tasksRepo.refresh(c.selected, c.googleAccount)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        null
                    }
                    if (refreshed != null) maybeSelectSingleGoogleList(c.googleAccount, pending, refreshed)
                    c.autoDeleteDays?.let { days ->
                        delay(CLEANUP_DELAY_MS)
                        val lists = tasksRepo.state.value.allowedLists(c.selected, entitlement.value)
                        runCatching { tasksRepo.cleanupCompleted(tasksRepo.state.value.availableLists.filter { it.id in lists }, days) }
                    }
                    delay(5 * 60_000L)
                }
            }
        }
    }

    private data class TasksConfig(val selected: Set<String>, val googleAccount: String?, val autoDeleteDays: Int?)
    private data class PendingGoogleAutoSelect(val id: Long, val account: String)

    fun visibleTasks(state: TasksState, s: Settings, ent: Entitlement): List<TaskItem> {
        val allowed = state.allowedLists(s.selectedTaskListIds, ent)
        return DashboardRules.visibleTasks(state.items.filter { it.listId in allowed }, LocalDate.now(), s.taskHorizonDays)
    }

    fun refreshTasks() = _tasksRefresh.update { it + 1 }

    fun connectGoogleAccount(account: String) {
        viewModelScope.launch {
            googleAccountMutex.withLock {
                if (settings.value?.googleTasksAccount != account) tasksRepo.clearGoogle()
                var newlyConnected = false
                settingsRepo.update { s ->
                    newlyConnected = s.googleTasksAccount != account
                    if (newlyConnected) {
                        _pendingGoogleAutoSelect.value = PendingGoogleAutoSelect(++nextGoogleAutoSelectId, account)
                    }
                    // List ids belong to one account, so drop Google selections when switching.
                    val keep = if (!newlyConnected) s.selectedTaskListIds
                    else s.selectedTaskListIds.filterNot { it.startsWith("g:") }.toSet()
                    s.copy(googleTasksAccount = account, selectedTaskListIds = keep)
                }
                if (!newlyConnected || settings.value?.googleTasksAccount == account) refreshTasks()
            }
        }
    }

    fun disconnectGoogleAccount() {
        viewModelScope.launch {
            googleAccountMutex.withLock {
                _pendingGoogleAutoSelect.value = null
                tasksRepo.clearGoogle()
                settingsRepo.update { s ->
                    s.copy(googleTasksAccount = null, selectedTaskListIds = s.selectedTaskListIds.filterNot { it.startsWith("g:") }.toSet())
                }
            }
        }
    }

    private suspend fun maybeSelectSingleGoogleList(account: String?, pending: PendingGoogleAutoSelect?, state: TasksState) {
        if (account == null || pending == null || pending.account != account) return
        if (_pendingGoogleAutoSelect.value != pending) return
        val ids = DashboardRules.freshGoogleListIds(state, account) ?: return
        withContext(NonCancellable) {
            if (!_pendingGoogleAutoSelect.compareAndSet(pending, null)) return@withContext
            settingsRepo.update { it.withSingleGoogleListFor(account, ids, entitlement.value.unlocked) }
        }
    }

    /** Saves the task's new state; [onResult] gets whether it was saved (a failed save is rolled back). */
    fun setTaskCompleted(task: TaskItem, completed: Boolean, onResult: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val saved = tasksRepo.setCompleted(task, completed)
            if (saved) _nav.update { n -> n.selectedTask?.let { if (it.key == task.key) n.copy(selectedTask = it.copy(completed = completed)) else n } ?: n }
            onResult(saved)
        }
    }

    // --- Weather ------------------------------------------------------------------------------

    /**
     * Weather refreshes at most once per hour ([WeatherSchedule]), and only while the screen is on:
     * when it turns off the loop pauses, and when it comes back on stale data is fetched right away.
     * The last result is kept on disk, so restarting the app does not cause an extra request.
     */
    private fun observeWeather() {
        viewModelScope.launch {
            container.weatherRepository.cached()?.let { cached -> if (_weather.value.weather == null) _weather.value = WeatherState(cached) }
            var lastFailure: Instant? = null
            val enabled = combine(settings.filterNotNull(), entitlement, _permissionsVersion) { s, e, _ ->
                s.weatherEnabled && e.unlocked && container.weatherRepository.hasLocationPermission()
            }.distinctUntilChanged()
            combine(enabled, container.visible) { on, visible -> on to visible }.distinctUntilChanged().collectLatest { (on, visible) ->
                if (!on) {
                    _weather.value = WeatherState()
                    lastFailure = null
                    return@collectLatest
                }
                if (!visible) return@collectLatest // Screen off: keep showing the last weather, no requests.
                dropExpiredWeather() // Waking up after a long screen-off period: hide weather older than MAX_AGE.
                while (true) {
                    val next = WeatherSchedule.nextFetch(_weather.value.weather?.fetchedAt, lastFailure)
                    val wait = Duration.between(Instant.now(), next).toMillis()
                    if (wait > 0) delay(wait)
                    _weather.update { it.copy(loading = true) }
                    val result = try {
                        Result.success(container.weatherRepository.fetch())
                    } catch (e: CancellationException) {
                        // Cancelled by collectLatest (screen off, weather disabled): not a fetch failure.
                        _weather.update { it.copy(loading = false) }
                        throw e
                    } catch (e: Exception) {
                        Result.failure(e)
                    }
                    result.onFailure {
                        lastFailure = Instant.now()
                        Log.w("CaldashWeather", "Weather refresh failed", it)
                    }.onSuccess { lastFailure = null }
                    _weather.update { w ->
                        result.fold({ WeatherState(it, error = false) }, { WeatherState(w.weather, error = true) })
                    }
                    if (result.isFailure) dropExpiredWeather()
                }
            }
        }
    }

    /** Clears in-memory weather older than [WeatherSchedule.MAX_AGE], keeping the error flag. */
    private fun dropExpiredWeather(now: Instant = Instant.now()) {
        _weather.update { w ->
            val fetchedAt = w.weather?.fetchedAt ?: return@update w
            if (Duration.between(fetchedAt, now) > WeatherSchedule.MAX_AGE) w.copy(weather = null) else w
        }
    }

    // --- Navigation ---------------------------------------------------------------------------

    fun selectView(view: DashboardView) = _nav.update { it.copy(view = view) }
    fun shiftMonth(delta: Long) = _nav.update { it.copy(monthOffset = it.monthOffset + delta) }
    fun shiftFiveDays(delta: Long, days: Int) = _nav.update { it.copy(fiveDayOffset = it.fiveDayOffset + days * delta) }
    fun shiftPerCalendarDay(delta: Long) = _nav.update { it.copy(perCalendarOffset = it.perCalendarOffset + delta) }
    fun goToday() = _nav.update { it.copy(monthOffset = 0, fiveDayOffset = 0, perCalendarOffset = 0) }

    fun openEvent(e: CalendarEvent?) = _nav.update { it.copy(selectedEvent = e) }
    fun openTask(t: TaskItem?) = _nav.update { it.copy(selectedTask = t) }
    fun openDay(d: LocalDate?) = _nav.update { it.copy(dayDetails = d) }
    fun openSettings(show: Boolean) = _nav.update { it.copy(showSettings = show) }
    fun openApps(show: Boolean) = _nav.update { it.copy(showApps = show) }
    fun openUpgrade(show: Boolean) = _nav.update { it.copy(showUpgrade = show) }

    fun dismissReminder(id: String) = container.coordinator.dismissReminder(id)
    fun dismissTaskReminder() = container.coordinator.dismissTaskReminder()

    fun onInteraction() = container.coordinator.onInteraction()

    fun onPermissionsChanged() {
        _calendarPermission.value = calendarRepo.hasPermission()
        _permissionsVersion.update { it + 1 }
        container.coordinator.onPermissionsChanged()
    }

    fun updateSettings(transform: (Settings) -> Settings) {
        viewModelScope.launch {
            try {
                settingsRepo.update(transform)
            } catch (e: IOException) {
                Log.w("CaldashSettings", "Settings update failed", e)
            }
        }
    }

    companion object {
        const val SCHEDULE_DAYS = 45
        private const val CLEANUP_DELAY_MS = 5_000L

        fun firstDayOfWeek(): DayOfWeek = WeekFields.of(Locale.getDefault()).firstDayOfWeek

        fun monthGridStart(month: YearMonth): LocalDate =
            month.atDay(1).with(TemporalAdjusters.previousOrSame(firstDayOfWeek()))
    }
}
