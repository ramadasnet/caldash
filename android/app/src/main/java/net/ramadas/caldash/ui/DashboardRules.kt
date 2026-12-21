package net.ramadas.caldash.ui

import net.ramadas.caldash.data.CalendarEvent
import net.ramadas.caldash.data.CalendarInfo
import net.ramadas.caldash.data.TaskItem
import net.ramadas.caldash.data.TaskSourceType
import net.ramadas.caldash.data.tasks.GoogleTasksStatus
import net.ramadas.caldash.data.tasks.TasksState
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

/** Pure rules that decide which day the dashboard treats as "today" and how tasks are shown. */
object DashboardRules {

    fun narrowMonthCountHeight(available: Float, preferred: Float): Float =
        minOf(preferred, available / 2)

    /**
     * How many event chips fit in a month cell. [row] is one chip plus the gap below it.
     * All chips are shown if they fit (the last one needs no gap); otherwise as many as fit
     * above the "+N more" line, which is [moreLine] tall.
     */
    fun chipsShown(count: Int, available: Float, row: Float, gap: Float, moreLine: Float): Int {
        if (count * row - gap <= available) return count
        return ((available - moreLine) / row).toInt().coerceIn(0, count)
    }

    /** Keep display order and clip multi-day entries to the visible window. */
    fun eventsByDay(events: List<CalendarEvent>, start: LocalDate, days: Int): Map<LocalDate, List<CalendarEvent>> {
        val byDay = mutableMapOf<LocalDate, MutableList<CalendarEvent>>()
        val end = start.plusDays(days.toLong())
        for (event in events) {
            var day = maxOf(start, event.startDate)
            while (day < end && day <= event.endDate) {
                byDay.getOrPut(day) { mutableListOf() }.add(event)
                day = day.plusDays(1)
            }
        }
        return byDay
    }

    /** With all-day events and no timed events left, the day ends at this time. */
    val ALL_DAY_CUTOFF: LocalTime = LocalTime.of(21, 0)

    /**
     * The day the dashboard focuses on. Becomes tomorrow once today's last timed event has
     * ended (or immediately when today has no events). All-day events keep today until
     * [ALL_DAY_CUTOFF]. Open [tasks] due today or earlier keep today all day, so overdue
     * tasks aren't listed under tomorrow; undated tasks don't count.
     */
    fun effectiveToday(now: Instant, zone: ZoneId, events: List<CalendarEvent>, tasks: List<TaskItem> = emptyList()): LocalDate {
        val today = now.atZone(zone).toLocalDate()
        if (tasks.any { !it.completed && it.due != null && !it.due.isAfter(today) }) return today
        val todays = events.filter { it.task == null && it.occursOn(today) }
        var cutoff: Instant? = todays.filter { !it.allDay }.maxOfOrNull { it.end }
        if (todays.any { it.allDay }) {
            val allDayCutoff = today.atTime(ALL_DAY_CUTOFF).atZone(zone).toInstant()
            cutoff = cutoff?.let { maxOf(it, allDayCutoff) } ?: allDayCutoff
        }
        return if (cutoff == null || !now.isBefore(cutoff)) today.plusDays(1) else today
    }

    /**
     * Drops tasks due more than [horizonDays] after [today] and orders the rest:
     * open tasks first; within each group, tasks without a due date first, then by due date.
     */
    fun visibleTasks(tasks: List<TaskItem>, today: LocalDate, horizonDays: Int): List<TaskItem> {
        val last = today.plusDays(horizonDays.toLong())
        return tasks.filter { it.due == null || !it.due.isAfter(last) }
            .sortedWith(compareBy<TaskItem>({ it.completed }, { it.due != null }, { it.due }))
    }

    /** Google list ids for [account] once a fresh [GoogleTasksStatus.CONNECTED] refresh succeeds, or null while pending. */
    fun freshGoogleListIds(state: TasksState, account: String): List<String>? =
        if (state.google != GoogleTasksStatus.CONNECTED) null
        else state.availableLists.filter { it.source == TaskSourceType.GOOGLE && it.account == account }.map { it.id }

    /** Whole days since an open task was due, or 0 when it is done, undated or not overdue. */
    fun overdueDays(task: TaskItem, today: LocalDate): Int =
        if (task.completed || task.due == null || !task.due.isBefore(today)) 0 else ChronoUnit.DAYS.between(task.due, today).toInt()

    fun splitScheduleOverdue(entries: List<CalendarEvent>, date: LocalDate, today: LocalDate): Pair<List<CalendarEvent>, List<CalendarEvent>> {
        val (overdue, other) = entries.partition { entry ->
            val task = entry.task
            task != null && overdueDays(task, minOf(date, today)) > 0
        }
        return other to overdue.sortedBy { it.task?.due }
    }

    /** Date on which a task is drawn in calendar views. */
    fun taskDate(task: TaskItem, focusDay: LocalDate, zone: ZoneId): LocalDate = when {
        task.completed -> task.due ?: task.completedAt?.atZone(zone)?.toLocalDate() ?: focusDay
        task.due == null || task.due.isBefore(focusDay) -> focusDay
        else -> task.due
    }

    /** Pseudo-calendars (negative ids), keyed by task list id, for the per-calendar view. */
    fun taskListCalendars(tasks: List<TaskItem>, fallbackColor: Int): Map<String, CalendarInfo> =
        tasks.distinctBy { it.listId }.sortedBy { it.listTitle }
            .mapIndexed { i, t ->
                val color = t.color ?: fallbackColor
                t.listId to CalendarInfo(
                    id = -(i + 1L), name = t.listTitle, accountName = "", accountType = "",
                    deviceColor = color, color = color, synced = true,
                )
            }.toMap()

    /** Tasks rendered as all-day calendar entries. */
    fun tasksAsEvents(tasks: List<TaskItem>, focusDay: LocalDate, zone: ZoneId, lists: Map<String, CalendarInfo>): List<CalendarEvent> =
        tasks.map { t ->
            val date = taskDate(t, focusDay, zone)
            val cal = lists[t.listId]
            CalendarEvent(
                key = "task:${t.key}", eventId = -1, calendarId = cal?.id ?: -1, calendarName = t.listTitle,
                title = t.title, start = date.atStartOfDay(ZoneOffset.UTC).toInstant(),
                end = date.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant(), allDay = true,
                startDate = date, endDate = date, location = null, description = t.notes, organizer = null,
                color = cal?.color ?: t.color ?: 0, task = t,
            )
        }
}
