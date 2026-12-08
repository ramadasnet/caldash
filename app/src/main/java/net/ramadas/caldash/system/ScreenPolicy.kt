package net.ramadas.caldash.system

import net.ramadas.caldash.data.CalendarEvent
import net.ramadas.caldash.data.settings.ScreenMode
import java.time.Duration
import java.time.Instant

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
}

/** Pure rules for "XXX starts in YYY minutes" popups. */
object ReminderPlanner {

    data class Reminder(val event: CalendarEvent, val minutesBefore: Int, val triggerAt: Instant) {
        val id: String get() = "${event.key}@$minutesBefore"
    }

    /** How late a reminder may still be shown after its trigger time (e.g. after a doze delay). */
    val GRACE: Duration = Duration.ofMinutes(2)

    fun all(events: List<CalendarEvent>, offsets: List<Int>): Sequence<Reminder> =
        events.asSequence().filter { !it.allDay }.flatMap { e ->
            offsets.asSequence().map { m -> Reminder(e, m, e.start.minus(Duration.ofMinutes(m.toLong()))) }
        }

    fun due(now: Instant, events: List<CalendarEvent>, offsets: List<Int>, alreadyShown: Set<String>): List<Reminder> =
        all(events, offsets)
            .filter { !now.isBefore(it.triggerAt) && now.isBefore(it.triggerAt.plus(GRACE)) && now.isBefore(it.event.start) }
            .filter { it.id !in alreadyShown }
            .sortedBy { it.event.start }
            .toList()

    fun next(now: Instant, events: List<CalendarEvent>, offsets: List<Int>): Instant? =
        all(events, offsets).map { it.triggerAt }.filter { it.isAfter(now) }.minOrNull()
}
