package net.ramadas.caldash.demo

import android.content.Intent
import net.ramadas.caldash.data.CalendarEvent
import net.ramadas.caldash.data.CalendarInfo
import net.ramadas.caldash.data.DailyForecast
import net.ramadas.caldash.data.TaskItem
import net.ramadas.caldash.data.TaskListInfo
import net.ramadas.caldash.data.TaskSourceType
import net.ramadas.caldash.data.Weather
import net.ramadas.caldash.data.WeatherCondition
import net.ramadas.caldash.data.calendar.CalendarRepository
import net.ramadas.caldash.data.settings.DashboardView
import net.ramadas.caldash.data.settings.Settings
import net.ramadas.caldash.data.settings.ThemeMode
import net.ramadas.caldash.data.settings.ThemeStyle
import net.ramadas.caldash.data.tasks.TasksState
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * What the demo dashboard shows. Debug builds started with [EXTRA] (see [fromIntent]) use sample
 * data instead of the device's calendars, tasks and weather, and never save settings, e.g.
 * `adb shell am start -S -n net.ramadas.caldash/.MainActivity --ez caldash.demo true --es caldash.demo.view MONTH`.
 *
 * [overdueToday] drops today's events that haven't ended yet and draws tasks on the calendar, so an
 * overdue task is what keeps the dashboard on today.
 */
data class DemoOptions(
    val view: DashboardView = DashboardView.CALDASH,
    val style: ThemeStyle = ThemeStyle.MATERIAL,
    val mode: ThemeMode = ThemeMode.LIGHT,
    val overdueToday: Boolean = false,
) {
    companion object {
        const val EXTRA = "caldash.demo"
        const val EXTRA_VIEW = "caldash.demo.view"
        const val EXTRA_STYLE = "caldash.demo.style"
        const val EXTRA_MODE = "caldash.demo.mode"
        const val EXTRA_OVERDUE_TODAY = "caldash.demo.overdueToday"

        /** The options in [intent], or null when it doesn't ask for the demo. Unknown names keep the defaults. */
        fun fromIntent(intent: Intent?): DemoOptions? {
            if (intent?.getBooleanExtra(EXTRA, false) != true) return null
            val d = DemoOptions()
            return DemoOptions(
                view = enumOr(intent.getStringExtra(EXTRA_VIEW), d.view),
                style = enumOr(intent.getStringExtra(EXTRA_STYLE), d.style),
                mode = enumOr(intent.getStringExtra(EXTRA_MODE), d.mode),
                overdueToday = intent.getBooleanExtra(EXTRA_OVERDUE_TODAY, false),
            )
        }

        private inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E =
            enumValues<E>().firstOrNull { it.name == name } ?: default
    }
}

/** Sample calendars, events, tasks and weather around [now], like the iOS app's `DemoAgenda`. */
class DemoAgenda(val options: DemoOptions, now: Instant = Instant.now(), zone: ZoneId = ZoneId.systemDefault()) {
    private val today = now.atZone(zone).toLocalDate()

    val calendars: List<CalendarInfo> = listOf(
        calendar(1, "Family", 0x2A9D8F),
        calendar(2, "School", 0xE76F51),
        calendar(3, "Sports", 0xF4A261),
        calendar(4, "Work", 0x457B9D),
        calendar(5, "Holidays", 0x8E7DBE),
    )

    val taskLists: List<TaskListInfo> = listOf(
        TaskListInfo(HOME, "Home", ACCOUNT, TaskSourceType.OPEN_TASKS, 0xFF2A9D8F.toInt()),
        TaskListInfo(GROCERIES, "Groceries", ACCOUNT, TaskSourceType.OPEN_TASKS, 0xFFE9A23B.toInt()),
    )

    /** Every sample calendar and list chosen, weather and labels on, PRO unlocked and no reminder popups. */
    val settings: Settings = Settings(
        selectedCalendarIds = calendars.map { it.id }.toSet(),
        selectedTaskListIds = taskLists.map { it.id }.toSet(),
        allowTaskCompletion = true,
        // No reminder popup may cover a screenshot.
        remindersEnabled = false,
        weatherEnabled = true,
        showCalendarLabels = true,
        tasksOnCalendar = options.overdueToday,
        defaultView = options.view,
        themeStyle = options.style,
        themeMode = options.mode,
        debugForcePro = true,
    )

    /** Events from 10 days before to 40 days after today, sorted like [CalendarRepository.loadEvents]. */
    val events: List<CalendarEvent> = buildList {
        fun timed(day: Int, calendarId: Long, title: String, hour: Double, minutes: Long, location: String? = null) {
            val start = today.plusDays(day.toLong()).atStartOfDay(zone).toInstant().plusSeconds((hour * 3600).toLong())
            add(event(calendarId, title, start, start.plus(Duration.ofMinutes(minutes)), allDay = false, location, zone))
        }
        fun allDay(day: Int, calendarId: Long, title: String, days: Long = 1) {
            val start = today.plusDays(day.toLong()).atStartOfDay(java.time.ZoneOffset.UTC).toInstant()
            add(event(calendarId, title, start, start.plus(Duration.ofDays(days)), allDay = true, null, zone))
        }
        for (day in -10..40) {
            when (today.plusDays(day.toLong()).dayOfWeek) {
                DayOfWeek.MONDAY -> timed(day, SPORTS, "Swim practice", 17.0, 60, "City Pool")
                DayOfWeek.TUESDAY -> timed(day, WORK, "Team meeting", 9.5, 60)
                DayOfWeek.WEDNESDAY -> timed(day, SCHOOL, "Piano lesson", 16.5, 45)
                DayOfWeek.FRIDAY -> timed(day, FAMILY, "Pizza night", 19.0, 90)
                DayOfWeek.SATURDAY -> timed(day, SPORTS, "Football match", 10.0, 90, "Riverside Park")
                else -> Unit
            }
        }
        timed(0, FAMILY, "Dentist – Emma", 15.0, 45, "Smile Dental")
        timed(0, FAMILY, "Grocery pickup", 18.0, 30)
        timed(0, WORK, "Project review", 11.0, 60)
        timed(1, SCHOOL, "Parent-teacher meeting", 17.5, 30, "Oak Hill School")
        timed(1, FAMILY, "Yoga", 7.0, 60)
        allDay(2, FAMILY, "Grandma’s birthday")
        timed(2, FAMILY, "Birthday dinner", 19.0, 120, "Bella Vista")
        allDay(3, SCHOOL, "Museum field trip")
        allDay(5, FAMILY, "Weekend at the lake", days = 3)
        timed(4, FAMILY, "Dentist – Leo", 14.0, 45, "Smile Dental")
        timed(9, FAMILY, "Car service", 8.5, 60)
        timed(12, FAMILY, "Book club", 20.0, 90)
        allDay(16, HOLIDAYS, "Public holiday")
        timed(18, SCHOOL, "School concert", 18.0, 90, "Oak Hill School")
        timed(-3, FAMILY, "Movie night", 20.0, 120)
        allDay(-6, SCHOOL, "Sports day")
    }.filterNot { options.overdueToday && !it.allDay && it.occursOn(today) && it.end.isAfter(now) }
        .sortedWith(compareBy({ it.startDate }, { !it.allDay }, { it.start }, { it.title }))

    val tasks: List<TaskItem> = listOf(
        task(HOME, "Water the plants", -1, notes = "Living room and balcony"),
        task(HOME, "Pack swim bag", 0),
        task(HOME, "Sign field trip form", 1),
        task(HOME, "Book summer camp", 4),
        task(HOME, "Call the plumber", -1, completedAt = now.minus(Duration.ofDays(1))),
        task(GROCERIES, "Milk", 0),
        task(GROCERIES, "Bananas", 0),
        task(GROCERIES, "Birthday candles", 1),
    )

    val tasksState: TasksState = TasksState(availableLists = taskLists, items = tasks, openTasksAvailable = true, openTasksPermission = true)

    /** Mild sample weather for today and the next five days. */
    val weather: Weather = Weather(
        temperature = 18.0,
        condition = WeatherCondition.CLEAR,
        isDay = true,
        daily = listOf(
            WeatherCondition.CLEAR, WeatherCondition.PARTLY_CLOUDY, WeatherCondition.RAIN,
            WeatherCondition.PARTLY_CLOUDY, WeatherCondition.CLEAR, WeatherCondition.CLOUDY,
        ).mapIndexed { i, condition ->
            DailyForecast(
                date = today.plusDays(i.toLong()),
                min = 11.0 + i % 3,
                max = 19.0 + (i * 2) % 5,
                condition = condition,
                precipitationChance = if (condition == WeatherCondition.RAIN) 70 else 10,
            )
        },
        fetchedAt = now,
    )

    private fun calendar(id: Long, name: String, rgb: Int): CalendarInfo {
        val color = rgb or 0xFF000000.toInt()
        return CalendarInfo(id, name, ACCOUNT, "LOCAL", color, color, synced = true, writable = true)
    }

    private fun MutableList<CalendarEvent>.event(
        calendarId: Long, title: String, start: Instant, end: Instant, allDay: Boolean, location: String?, zone: ZoneId,
    ): CalendarEvent {
        val calendar = calendars.first { it.id == calendarId }
        val (startDate, endDate) = CalendarRepository.eventDates(start, end, allDay, zone)
        return CalendarEvent(
            key = "demo:$size", eventId = size + 1L, calendarId = calendarId, calendarName = calendar.name, title = title,
            start = start, end = end, allDay = allDay, startDate = startDate, endDate = endDate,
            location = location, description = null, organizer = null, color = calendar.color,
        )
    }

    private fun task(listId: String, title: String, dueDay: Int?, notes: String? = null, completedAt: Instant? = null): TaskItem {
        val list = taskLists.first { it.id == listId }
        val due: LocalDate? = dueDay?.let { today.plusDays(it.toLong()) }
        return TaskItem(
            key = "$listId/$title", listId = listId, listTitle = list.title, rawId = title, title = title, notes = notes,
            due = due, completed = completedAt != null, completedAt = completedAt, color = list.color,
        )
    }

    private companion object {
        const val ACCOUNT = "Demo"
        const val HOME = "ot:demo:home"
        const val GROCERIES = "ot:demo:groceries"
        const val FAMILY = 1L
        const val SCHOOL = 2L
        const val SPORTS = 3L
        const val WORK = 4L
        const val HOLIDAYS = 5L
    }
}
