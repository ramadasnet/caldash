package net.ramadas.caldash.system

import net.ramadas.caldash.data.CalendarEvent
import net.ramadas.caldash.data.settings.ScreenMode
import net.ramadas.caldash.data.settings.Settings
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/** Pure rules deciding when the dashboard screen should be awake. */
object ScreenPolicy {

    data class Windows(val lead: Duration, val trail: Duration, val interaction: Duration)

    fun windowsFor(mode: ScreenMode): Windows? = when (mode) {
        ScreenMode.ALWAYS_ON -> null
        ScreenMode.SMART -> Windows(Duration.ofMinutes(30), Duration.ofMinutes(30), Duration.ofMinutes(30))
        ScreenMode.BATTERY_SAVER -> Windows(Duration.ofMinutes(1), Duration.ofMinutes(1), Duration.ofMinutes(2))
    }

    /** All-day events are ignored, otherwise the screen would stay on all day. */
    private fun relevant(events: List<CalendarEvent>) = events.asSequence().filter { !it.allDay }

    fun shouldBeAwake(now: Instant, mode: ScreenMode, events: List<CalendarEvent>, lastInteraction: Instant?): Boolean {
        val w = windowsFor(mode) ?: return true
        if (lastInteraction != null && now.isBefore(lastInteraction.plus(w.interaction))) return true
        return relevant(events).any { e ->
            !now.isBefore(e.start.minus(w.lead)) && now.isBefore(e.end.plus(w.trail))
        }
    }

    /** Next instant after [now] at which the screen must be woken up, if any. */
    fun nextWake(now: Instant, mode: ScreenMode, events: List<CalendarEvent>): Instant? {
        val w = windowsFor(mode) ?: return null
        return relevant(events).map { it.start.minus(w.lead) }.filter { it.isAfter(now) }.minOrNull()
    }

    /** How late a wake alarm may fire (e.g. after a doze delay) and still count as the start of an awake window. */
    val WAKE_GRACE: Duration = Duration.ofMinutes(2)

    /** Whether an awake window started within [WAKE_GRACE] before [now], i.e. a wake alarm is due. */
    fun wakeDue(now: Instant, mode: ScreenMode, events: List<CalendarEvent>): Boolean {
        val w = windowsFor(mode) ?: return false
        return relevant(events).map { it.start.minus(w.lead) }.any { !now.isBefore(it) && now.isBefore(it.plus(WAKE_GRACE)) }
    }

    /**
     * Next alarm instant: the earliest wake or reminder, capped at next local midnight so the
     * coordinator reloads its event window (up to [ReminderPlanner.MAX_ALERT_DAYS] ahead) even while
     * the device sleeps in Doze. With reminders on, the rollover is kept even when nothing is due yet,
     * so calendar notifications on later days are still picked up.
     * Only [reminderEvents] (events of calendars with reminder popups) get reminder alarms.
     * Reminders falling in [quiet] hours (Do not disturb) are dropped anyway, so they get no alarm.
     */
    fun nextAlarm(
        now: Instant,
        zone: ZoneId,
        mode: ScreenMode,
        events: List<CalendarEvent>,
        remindersEnabled: Boolean,
        reminderMinutes: List<Int>,
        quiet: (ReminderPlanner.Reminder) -> Boolean = { false },
        reminderEvents: List<CalendarEvent> = events,
    ): Instant? {
        if (mode == ScreenMode.ALWAYS_ON && !remindersEnabled) return null
        val nextWake = nextWake(now, mode, events)
        val nextReminder = if (remindersEnabled) ReminderPlanner.next(now, reminderEvents, reminderMinutes, quiet) else null
        val rollover = now.atZone(zone).toLocalDate().plusDays(1).atStartOfDay(zone).toInstant()
        return listOfNotNull(nextWake, nextReminder, rollover).minOrNull()
    }
}

/** Pure rules for "XXX starts in YYY minutes" popups. */
object ReminderPlanner {

    /** [shownAt] is when the popup appeared on screen; it starts its auto-close timer. */
    data class Reminder(
        val event: CalendarEvent,
        val minutesBefore: Int,
        val triggerAt: Instant,
        val shownAt: Instant = triggerAt,
        val preview: Boolean = false,
    ) {
        val id: String get() = "${event.key}@$minutesBefore"
    }

    /** How long a reminder popup stays on screen before it closes by itself. */
    val POPUP_TIMEOUT: Duration = Duration.ofMinutes(5)

    /** Furthest ahead an event's own notification may be (Google Calendar allows up to 4 weeks). */
    const val MAX_ALERT_DAYS = 28

    /** How late a reminder may still be shown after its trigger time (e.g. after a doze delay). */
    val GRACE: Duration = Duration.ofMinutes(2)

    /** An event's own notification times replace [offsets], which apply only to events without any. */
    fun all(events: List<CalendarEvent>, offsets: List<Int>): Sequence<Reminder> =
        events.asSequence().filter { !it.allDay }.flatMap { e ->
            e.alertMinutes.ifEmpty { offsets }.asSequence().map { m -> Reminder(e, m, e.start.minus(Duration.ofMinutes(m.toLong()))) }
        }

    fun due(now: Instant, events: List<CalendarEvent>, offsets: List<Int>, alreadyShown: Set<String>): List<Reminder> =
        all(events, offsets)
            .filter { !now.isBefore(it.triggerAt) && now.isBefore(it.triggerAt.plus(GRACE)) && (it.minutesBefore == 0 || now.isBefore(it.event.start)) }
            .filter { it.id !in alreadyShown }
            .sortedBy { it.event.start }
            .toList()

    /** Next reminder trigger after [now], skipping those that fall in [quiet] hours at their trigger time. */
    fun next(now: Instant, events: List<CalendarEvent>, offsets: List<Int>, quiet: (Reminder) -> Boolean = { false }): Instant? =
        all(events, offsets).filter { it.triggerAt.isAfter(now) && !quiet(it) }.map { it.triggerAt }.minOrNull()

    /**
     * The popup queue after time passes or new reminders fire. Only the first reminder is on screen.
     * - Newly [due] reminders replace the whole queue, so a popup closes as soon as the next one fires.
     *   Each event gets at most one popup.
     * - Real reminders in [quiet] hours right now (Do not disturb of their calendar) are cleared or not shown,
     *   while manual preview popups stay until timeout.
     * - The popup on screen closes [POPUP_TIMEOUT] after it appeared (or once its event started that
     *   long ago); the next one in the queue then gets its own full time on screen.
     */
    fun queue(now: Instant, current: List<Reminder>, due: List<Reminder>, quiet: (Reminder) -> Boolean = { false }): List<Reminder> {
        val kept = current.filter { it.preview || !quiet(it) }
        val active = if (kept.firstOrNull()?.id != current.firstOrNull()?.id) kept.showFirst(now) else kept
        // One popup per event: if several offsets fired together (e.g. after doze), keep the latest.
        val fresh = due.filterNot(quiet).groupBy { it.event.key }.values.map { rs -> rs.minBy { it.minutesBefore } }
        var q = if (fresh.isNotEmpty()) fresh.sortedBy { it.event.start }.showFirst(now) else active
        while (q.isNotEmpty() && !now.isBefore(expiry(q.first()))) q = q.drop(1).showFirst(now)
        return q
    }

    /** Removes the reminder the user dismissed; the next one in the queue starts its own timer. */
    fun dismiss(now: Instant, current: List<Reminder>, id: String): List<Reminder> {
        val rest = current.filterNot { it.id == id }
        return if (current.firstOrNull()?.id == id) rest.showFirst(now) else rest
    }

    /** When the popup on screen closes by itself, or null when there is none. */
    fun expiresAt(queue: List<Reminder>): Instant? = queue.firstOrNull()?.let(::expiry)

    private fun expiry(r: Reminder): Instant = minOf(r.shownAt.plus(POPUP_TIMEOUT), r.event.start.plus(POPUP_TIMEOUT))

    private fun List<Reminder>.showFirst(now: Instant) = mapIndexed { i, r -> if (i == 0) r.copy(shownAt = now) else r }
}

/** Quiet hours: no reminder popups or sounds inside the daily window. */
object DoNotDisturb {
    /**
     * Whether [minuteOfDay] (0..1439) falls in the window from [startMinute] (inclusive) to [endMinute] (exclusive).
     * A window whose end is before its start crosses midnight (22:00–07:00). Equal start and end mean the whole day.
     */
    fun isActive(minuteOfDay: Int, startMinute: Int, endMinute: Int): Boolean = when {
        startMinute == endMinute -> true
        startMinute < endMinute -> minuteOfDay in startMinute until endMinute
        else -> minuteOfDay >= startMinute || minuteOfDay < endMinute
    }

    /** Whether [now] is in the quiet hours of [calendarId]: its own override, or the global setting when it has none. */
    fun isActive(now: Instant, zone: ZoneId, s: Settings, calendarId: Long? = null): Boolean {
        val own = calendarId?.let { s.calendarAlerts[it] }?.takeIf { it.dnd != null }
        if (!(own?.dnd ?: s.dndEnabled)) return false
        val t = now.atZone(zone).toLocalTime()
        return if (own != null) isActive(t.hour * 60 + t.minute, own.dndStartMinute, own.dndEndMinute)
        else isActive(t.hour * 60 + t.minute, s.dndStartMinute, s.dndEndMinute)
    }
}
