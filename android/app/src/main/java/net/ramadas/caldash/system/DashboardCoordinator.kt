package net.ramadas.caldash.system

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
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
import net.ramadas.caldash.BuildConfig
import net.ramadas.caldash.MainActivity
import net.ramadas.caldash.R
import net.ramadas.caldash.billing.Entitlement
import net.ramadas.caldash.billing.limitedTo
import net.ramadas.caldash.data.CalendarEvent
import net.ramadas.caldash.data.calendar.CalendarRepository
import net.ramadas.caldash.data.settings.ScreenMode
import net.ramadas.caldash.data.settings.Settings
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
    private val alarms: AlarmScheduler,
    private val waker: ScreenWaker,
    private val sounds: SoundPlayer,
) {
    private val _keepScreenOn = MutableStateFlow(true)
    val keepScreenOn: StateFlow<Boolean> = _keepScreenOn.asStateFlow()

    private val _reminders = MutableStateFlow<List<ReminderPlanner.Reminder>>(emptyList())
    val reminders: StateFlow<List<ReminderPlanner.Reminder>> = _reminders.asStateFlow()

    @Volatile var activityVisible = false
    private var lastInteraction: Instant? = null
    private var upcoming: List<CalendarEvent>? = null
    private val shown = mutableSetOf<String>()
    private val lock = Mutex()
    private var started = false
    private var expiryJob: Job? = null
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
    }

    fun onPermissionsChanged() {
        permissionsVersion.update { it + 1 }
    }

    fun onInteraction() {
        lastInteraction = Instant.now()
        if (!_keepScreenOn.value) scope.launch { evaluate(fromAlarm = false) }
    }

    fun onAlarm(done: () -> Unit) = refreshAndEvaluate(fromAlarm = true, done = done)

    fun onSystemChange(done: () -> Unit) = refreshAndEvaluate(fromAlarm = false, done = done)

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
        if (_reminders.value.isEmpty()) sounds.stop()
        scheduleExpiry()
    }

    fun previewReminder(event: CalendarEvent) {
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

    private suspend fun evaluate(fromAlarm: Boolean, refreshedEvents: List<CalendarEvent>? = null) = lock.withLock {
        if (refreshedEvents != null) upcoming = refreshedEvents
        val s = settingsFlow.value ?: return@withLock
        val events = upcoming ?: return@withLock
        val now = Instant.now()

        val zone = ZoneId.systemDefault()
        val quiet = DoNotDisturb.isActive(now, zone, s)
        val awake = ScreenPolicy.shouldBeAwake(now, s.screenMode, events, lastInteraction)
        val wasAwake = _keepScreenOn.value
        _keepScreenOn.value = awake
        // During Do not disturb only a wake alarm of the screen schedule turns the screen on, never a reminder or rollover alarm.
        val wakeAllowed = !quiet || ScreenPolicy.wakeDue(now, s.screenMode, events)
        if (awake && fromAlarm && s.screenMode != ScreenMode.ALWAYS_ON && wakeAllowed) waker.wakeScreen()
        if (!awake && wasAwake && activityVisible) waker.turnOff()

        // A new reminder replaces the popup on screen; otherwise it closes after ReminderPlanner.POPUP_TIMEOUT.
        // Each calendar can override the popup, sound and Do not disturb of the global settings.
        // During Do not disturb, reminders that fall due are dropped (no popup, sound, wake-up or notification).
        val reminderEvents = events.filter { s.popupFor(it.calendarId) }
        val fired = ReminderPlanner.due(now, reminderEvents, s.reminderMinutes, shown)
        fired.forEach { shown += it.id }
        val quietNow: (ReminderPlanner.Reminder) -> Boolean = { DoNotDisturb.isActive(now, zone, s, it.event.calendarId) }
        val due = fired.filterNot { quietNow(it) || DoNotDisturb.isActive(it.triggerAt, zone, s, it.event.calendarId) }
        val hadPopup = _reminders.value.isNotEmpty()
        _reminders.value = ReminderPlanner.queue(now, _reminders.value, due, quietNow)
        if (hadPopup && _reminders.value.isEmpty()) sounds.stop()
        scheduleExpiry()
        if (due.isNotEmpty()) {
            waker.wakeScreen()
            lastInteraction = now
            _keepScreenOn.value = true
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

    private fun notify(r: ReminderPlanner.Reminder) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE,
        )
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
        private const val CHANNEL = "reminders"
    }
}
