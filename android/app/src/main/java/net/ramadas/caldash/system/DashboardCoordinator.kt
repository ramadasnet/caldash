package net.ramadas.caldash.system

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import net.ramadas.caldash.BuildConfig
import net.ramadas.caldash.MainActivity
import net.ramadas.caldash.R
import net.ramadas.caldash.billing.Entitlement
import net.ramadas.caldash.billing.limitedTo
import net.ramadas.caldash.data.CalendarEvent
import net.ramadas.caldash.data.TaskItem
import net.ramadas.caldash.data.calendar.CalendarRepository
import net.ramadas.caldash.data.settings.ScreenMode
import net.ramadas.caldash.data.settings.Settings
import net.ramadas.caldash.data.tasks.TaskSnapshot
import net.ramadas.caldash.data.tasks.TaskSources
import net.ramadas.caldash.data.tasks.TasksRepository
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Process-wide brain that decides screen state, fires event reminders and
 * schedules the next alarm so it all keeps working while the screen is off.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class DashboardCoordinator(
    private val context: Context,
    private val scope: CoroutineScope,
    private val settingsFlow: StateFlow<Settings?>,
    private val entitlement: StateFlow<Entitlement>,
    private val clock: StateFlow<Instant>,
    private val calendars: CalendarRepository,
    private val tasks: TasksRepository,
    private val alarms: AlarmScheduler,
    private val waker: ScreenWaker,
    private val sounds: SoundPlayer,
) {
    private val presencePrefs = context.getSharedPreferences("integration_presence", Context.MODE_PRIVATE)
    private var presence = IntegrationPresence(
        away = presencePrefs.getBoolean("away", false),
        resumedAt = presencePrefs.getLong("resumed_at", 0).takeUnless { it == 0L }?.let(Instant::ofEpochMilli),
    )
    private val _keepScreenOn = MutableStateFlow(!presence.away)
    val keepScreenOn: StateFlow<Boolean> = _keepScreenOn.asStateFlow()

    private val _reminders = MutableStateFlow<List<ReminderPlanner.Reminder>>(emptyList())
    val reminders: StateFlow<List<ReminderPlanner.Reminder>> = _reminders.asStateFlow()

    private val _overdueTasks = MutableStateFlow<List<TaskItem>>(emptyList())
    val overdueTasks: StateFlow<List<TaskItem>> = _overdueTasks.asStateFlow()

    @Volatile var activityVisible = false
    private var lastInteraction: Instant? = null
    private var upcoming: List<CalendarEvent>? = null
    private val shown = mutableSetOf<String>()
    private val lock = Mutex()
    private var started = false
    private var expiryJob: Job? = null
    private var taskReminder: TaskReminder? = null
    private var taskExpiryJob: Job? = null
    private var pendingHomeWake = false
    /** Home intents still reloading events; until they finish, only fresh events may consume [pendingHomeWake]. */
    private var homeReloads = 0
    private val permissionsVersion = MutableStateFlow(0)

    fun start() {
        if (started) return
        started = true
        createChannel()
        scope.launch {
            val day = clock.map { LocalDate.now() }.distinctUntilChanged()
            val changes = permissionsVersion.flatMapLatest { calendars.changes }
            combine(settingsFlow.filterNotNull(), entitlement.map { it.unlocked }.distinctUntilChanged(), changes, day) { s, unlocked, _, today ->
                Triple(s, unlocked, today)
            }.collectLatest { (s, _, today) ->
                val events = loadUpcoming(s, entitlement.value, today)
                evaluate(fromAlarm = false, refreshedEvents = events)
            }
        }
        scope.launch { clock.collect { evaluate(fromAlarm = false) } }
        scope.launch {
            settingsFlow.filterNotNull().map { it.allowAutomation }.distinctUntilChanged().collect { allowed ->
                val next = presence.withAutomation(allowed, Instant.now())
                if (next == presence) return@collect
                // Nothing in the app leaves Away, so without automation it would stay paused for good.
                Log.i(TAG, "Automation is off; leaving Away")
                updatePresence(next)
                evaluate(fromAlarm = false)
            }
        }
    }

    fun onPermissionsChanged() {
        permissionsVersion.update { it + 1 }
    }

    fun onInteraction() {
        if (presence.away) return
        lastInteraction = Instant.now()
        if (!_keepScreenOn.value) scope.launch { evaluate(fromAlarm = false) }
    }

    fun onAlarm(done: () -> Unit) = refreshAndEvaluate(fromAlarm = true, done = done)

    fun onSystemChange(done: () -> Unit) = refreshAndEvaluate(fromAlarm = false, done = done)

    /**
     * Handles a broadcast of [IntegrationReceiver]. Unless automation is allowed in the settings it is
     * only logged, and nothing changes. [done] runs once the broadcast has been handled.
     */
    fun onIntegration(action: String?, done: () -> Unit) {
        val loaded = settingsFlow.value
        if (loaded != null) return handleIntegration(action, loaded, done)
        scope.launch {
            val s = try {
                withTimeoutOrNull(BROADCAST_TIMEOUT_MS) { settingsFlow.filterNotNull().first() }
            } catch (e: CancellationException) {
                done()
                throw e
            }
            handleIntegration(action, s, done)
        }
    }

    private fun handleIntegration(action: String?, s: Settings?, done: () -> Unit) {
        when (IntegrationCommand.from(action, s?.allowAutomation == true)) {
            IntegrationCommand.AWAY -> try {
                onAway()
            } finally {
                done()
            }
            IntegrationCommand.HOME -> onHome(done)
            IntegrationCommand.TASK_REMINDERS -> onTaskReminders(done)
            null -> {
                Log.i(TAG, "Ignored integration broadcast $action: automation is not allowed in the settings")
                done()
            }
        }
    }

    private fun onAway() {
        pendingHomeWake = false
        updatePresence(IntegrationPresence(away = true))
        lastInteraction = null
        _reminders.value = emptyList()
        scheduleExpiry()
        clearTaskReminder()
        sounds.stop()
        _keepScreenOn.value = false
        alarms.scheduleAt(null)
        waker.turnOff()
    }

    private fun onHome(done: () -> Unit) {
        if (presence.away) updatePresence(IntegrationPresence(away = false, resumedAt = Instant.now()))
        pendingHomeWake = true
        val requestedPresence = presence
        runIntegration(done) {
            // Always reload: alarms (including the midnight rollover) were cancelled while away, so cached events may be stale.
            // If reloading fails or is too slow, evaluate the cached events instead, leaving time before the broadcast ends.
            homeReloads++
            val events = try {
                withinOrNull(HOME_RELOAD_TIMEOUT_MS, onError = { Log.w(TAG, "Could not reload events for Home", it) }) {
                    val (s, ent) = awaitState()
                    loadUpcoming(s, ent, LocalDate.now())
                }
            } finally {
                homeReloads--
            }
            if (presence === requestedPresence) evaluate(fromAlarm = false, refreshedEvents = events)
        }
    }

    private fun updatePresence(value: IntegrationPresence) {
        presence = value
        presencePrefs.edit().putBoolean("away", value.away)
            .putLong("resumed_at", value.resumedAt?.toEpochMilli() ?: 0L).apply()
    }

    private fun onTaskReminders(done: () -> Unit) {
        val requestedPresence = presence
        runIntegration(done) {
            if (requestedPresence.away) return@runIntegration
            val zone = ZoneId.systemDefault()
            val (s, _) = awaitState()
            if (s.selectedTaskListIds.isEmpty() || DoNotDisturb.isActive(Instant.now(), zone, s)) return@runIntegration
            val snapshot = loadTaskReminderSources(s.selectedTaskListIds, s.googleTasksAccount)
            val now = Instant.now()
            val current = settingsFlow.value ?: return@runIntegration
            if (presence !== requestedPresence || current.selectedTaskListIds != s.selectedTaskListIds ||
                current.googleTasksAccount != s.googleTasksAccount || DoNotDisturb.isActive(now, zone, current)
            ) return@runIntegration
            val allowed = snapshot.allowedLists(current.selectedTaskListIds, entitlement.value)
            val reminder = TaskReminder.create(snapshot.items.filter { it.listId in allowed }, now, now.atZone(zone).toLocalDate())
                ?: return@runIntegration
            _reminders.value = emptyList()
            scheduleExpiry()
            taskReminder = reminder
            _overdueTasks.value = reminder.tasks
            taskExpiryJob?.cancel()
            taskExpiryJob = scope.launch {
                delay(Duration.between(now, reminder.expiresAt).toMillis())
                dismissTaskReminder()
            }
            waker.wakeScreen()
            lastInteraction = now
            _keepScreenOn.value = true
            sounds.play(current.reminderSound)
            if (!activityVisible) notifyOverdueTasks(reminder)
        }
    }

    /**
     * Reads only the sources holding [selected] lists. Google Tasks gets [GOOGLE_TASKS_TIMEOUT_MS] (its HTTP timeouts are
     * much longer than the broadcast's) and then falls back to its last known tasks, so local overdue tasks still show.
     */
    private suspend fun loadTaskReminderSources(selected: Set<String>, googleAccount: String?): TaskSnapshot {
        val account = googleAccount?.takeIf { TaskSources.needsGoogle(selected, it) }
        // Not a child of this call: a blocking HTTP call would otherwise hold the timeout until it finishes.
        val google = account?.let { scope.async { tasks.googleSnapshot(selected, it) } }
        try {
            val local = if (!TaskSources.needsLocal(selected)) TaskSnapshot() else try {
                tasks.localSnapshot(selected)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Could not load local tasks for reminders", e)
                TaskSnapshot()
            }
            if (google == null || account == null) return local
            val remote = withinOrNull(GOOGLE_TASKS_TIMEOUT_MS, onError = { Log.w(TAG, "Could not load Google Tasks for reminders", it) }) {
                google.await()
            } ?: tasks.cachedGoogleSnapshot(selected, account).also { Log.w(TAG, "Google Tasks unavailable for reminders; using cached tasks") }
            return local + remote
        } finally {
            google?.cancel()
        }
    }

    private fun runIntegration(done: () -> Unit, action: suspend () -> Unit) {
        scope.launch {
            val work = scope.async { action() }
            try {
                withTimeoutOrNull(BROADCAST_TIMEOUT_MS) { work.await() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Could not handle integration intent", e)
            } finally {
                work.cancel()
                done()
            }
        }
    }

    fun dismissTaskReminder() {
        clearTaskReminder()
        scope.launch { evaluate(fromAlarm = false) }
    }

    private fun clearTaskReminder() {
        if (taskReminder == null) return
        taskReminder = null
        _overdueTasks.value = emptyList()
        val previous = taskExpiryJob
        taskExpiryJob = null
        previous?.cancel()
        sounds.stop()
        context.getSystemService(NotificationManager::class.java).cancel(TASKS_NOTIFICATION_TAG, 0)
    }

    private fun refreshAndEvaluate(fromAlarm: Boolean, done: () -> Unit) {
        start()
        scope.launch {
            try {
                val (s, ent) = awaitState()
                val events = loadUpcoming(s, ent, LocalDate.now())
                evaluate(fromAlarm = fromAlarm, refreshedEvents = events)
            } finally {
                done()
            }
        }
    }

    private suspend fun awaitState(): Pair<Settings, Entitlement> =
        combine(settingsFlow.filterNotNull(), entitlement) { s, ent -> s to ent }
            .first { (s, ent) -> !(s.proPurchased || (BuildConfig.DEBUG && s.debugForcePro)) || ent.purchased }

    private suspend fun loadUpcoming(s: Settings, ent: Entitlement, today: LocalDate): List<CalendarEvent> {
        val selected = s.selectedCalendarIds.limitedTo(ent, Entitlement.FREE_CALENDARS)
        val cals = calendars.loadCalendars(s.calendarColors).filter { it.id in selected }
        // Reaches far enough ahead that an event's own multi-day notification is known when it falls due.
        return calendars.withAlerts(calendars.loadEvents(today.minusDays(1), today.plusDays(ReminderPlanner.MAX_ALERT_DAYS + 1L), cals))
    }

    fun dismissReminder(id: String) {
        _reminders.value = ReminderPlanner.dismiss(Instant.now(), _reminders.value, id)
        if (_reminders.value.isEmpty() && taskReminder == null) sounds.stop()
        scheduleExpiry()
    }

    fun previewReminder(event: CalendarEvent) {
        if (presence.away) return
        _reminders.value = listOf(ReminderPlanner.Reminder(event, 5, Instant.now(), preview = true))
        settingsFlow.value?.soundFor(event.calendarId)?.let(sounds::play)
        scheduleExpiry()
    }

    /** Re-evaluates exactly when the popup on screen should close by itself (the clock only ticks per minute). */
    private fun scheduleExpiry() {
        val at = ReminderPlanner.expiresAt(_reminders.value)
        val previous = expiryJob
        expiryJob = at?.let {
            scope.launch {
                delay(Duration.between(Instant.now(), it).toMillis().coerceAtLeast(0) + 50)
                evaluate(fromAlarm = false)
            }
        }
        previous?.cancel()
    }

    private suspend fun evaluate(
        fromAlarm: Boolean,
        refreshedEvents: List<CalendarEvent>? = null,
    ) = lock.withLock {
        if (refreshedEvents != null) upcoming = refreshedEvents
        if (presence.away) return@withLock
        val s = settingsFlow.value ?: return@withLock
        val events = upcoming ?: return@withLock
        val wakeIfAwake = pendingHomeWake && (refreshedEvents != null || homeReloads == 0)
        if (wakeIfAwake) pendingHomeWake = false
        val now = Instant.now()

        val zone = ZoneId.systemDefault()
        val quiet = DoNotDisturb.isActive(now, zone, s)

        // A new reminder replaces the popup on screen; otherwise it closes after ReminderPlanner.POPUP_TIMEOUT.
        // Each calendar can override the popup, sound and Do not disturb of the global settings.
        // During Do not disturb, reminders that fall due are dropped (no popup, sound, wake-up or notification).
        val reminderEvents = events.filter { s.popupFor(it.calendarId) }
        val fired = ReminderPlanner.due(now, reminderEvents, s.reminderMinutes, shown)
        fired.forEach { shown += it.id }
        val quietNow: (ReminderPlanner.Reminder) -> Boolean = { DoNotDisturb.isActive(now, zone, s, it.event.calendarId) }
        val due = fired.filter {
            presence.permitsReminder(it.triggerAt) && !quietNow(it) && !DoNotDisturb.isActive(it.triggerAt, zone, s, it.event.calendarId)
        }
        if (taskReminder?.remainsVisible(now, due.isNotEmpty()) == false) clearTaskReminder()
        val awake = taskReminder != null || ScreenPolicy.shouldBeAwake(now, s.screenMode, events, lastInteraction)
        val wasAwake = _keepScreenOn.value
        _keepScreenOn.value = awake || due.isNotEmpty()
        // During Do not disturb only a wake alarm of the screen schedule turns the screen on, never a reminder or rollover alarm.
        val wakeAllowed = !quiet || ScreenPolicy.wakeDue(now, s.screenMode, events)
        if (due.isEmpty() && awake && (wakeIfAwake || (fromAlarm && s.screenMode != ScreenMode.ALWAYS_ON && wakeAllowed))) waker.wakeScreen()
        if (!_keepScreenOn.value && wasAwake && activityVisible) waker.turnOff()
        val hadPopup = _reminders.value.isNotEmpty()
        _reminders.value = ReminderPlanner.queue(now, _reminders.value, due, quietNow)
        if (hadPopup && _reminders.value.isEmpty() && taskReminder == null) sounds.stop()
        scheduleExpiry()
        if (due.isNotEmpty()) {
            waker.wakeScreen()
            lastInteraction = now
            // Play the first arriving reminder's sound so a muted popup on screen does not silence another due with it.
            _reminders.value.firstNotNullOfOrNull { s.soundFor(it.event.calendarId) }?.let(sounds::play)
            if (!activityVisible) due.forEach { notify(it) }
        }

        alarms.scheduleAt(
            ScreenPolicy.nextAlarm(
                now, zone, s.screenMode, events, s.anyPopups, s.reminderMinutes,
                quiet = { DoNotDisturb.isActive(it.triggerAt, zone, s, it.event.calendarId) },
                reminderEvents = reminderEvents,
            ),
        )
    }

    private fun createChannel() {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.reminder_channel), NotificationManager.IMPORTANCE_HIGH),
        )
    }

    private fun canNotify(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun openApp(): PendingIntent = PendingIntent.getActivity(
        context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_IMMUTABLE,
    )

    /** Like [notify] for event reminders; the popup's sound already played. Removed when the popup closes ([clearTaskReminder]). */
    private fun notifyOverdueTasks(reminder: TaskReminder) {
        if (!canNotify()) return
        val titles = reminder.tasks.map { it.title.ifBlank { context.getString(R.string.untitled_event) } }
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.resources.getQuantityString(R.plurals.overdue_tasks_count, titles.size, titles.size))
            .setContentText(titles.joinToString(", "))
            .setStyle(NotificationCompat.BigTextStyle().bigText(titles.joinToString("\n")))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(openApp())
            .setAutoCancel(true)
            .setSilent(true)
            .build()
        context.getSystemService(NotificationManager::class.java).notify(TASKS_NOTIFICATION_TAG, 0, n)
    }

    private fun notify(r: ReminderPlanner.Reminder) {
        if (!canNotify()) return
        val open = openApp()
        val title = r.event.title.ifBlank { context.getString(R.string.untitled_event) }
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(
                if (r.minutesBefore > 0) context.resources.getQuantityString(R.plurals.starts_in_minutes, r.minutesBefore, title, r.minutesBefore)
                else context.getString(R.string.starting_now),
            )
            .setColor(r.event.color)
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .setContentIntent(open)
            .setAutoCancel(true)
            .setSilent(true)
            .build()
        context.getSystemService(NotificationManager::class.java).notify(r.id.hashCode(), n)
    }

    companion object {
        private const val TAG = "Caldash"
        private const val CHANNEL = "reminders"
        private const val TASKS_NOTIFICATION_TAG = "overdue_tasks"
        private const val BROADCAST_TIMEOUT_MS = 7_000L
        private const val HOME_RELOAD_TIMEOUT_MS = 5_000L
        /** Leaves time within [BROADCAST_TIMEOUT_MS] to show the local overdue tasks when Google Tasks is slow. */
        private const val GOOGLE_TASKS_TIMEOUT_MS = 4_000L
    }
}

/** Runs [block] for at most [timeoutMs]; returns null when it times out or fails (cancellation still propagates). */
internal suspend fun <T : Any> withinOrNull(
    timeoutMs: Long,
    onError: (Exception) -> Unit = {},
    block: suspend () -> T,
): T? = try {
    withTimeoutOrNull(timeoutMs) { block() }
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    onError(e)
    null
}
