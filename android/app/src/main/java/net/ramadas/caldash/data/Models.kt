package net.ramadas.caldash.data

import java.time.Instant
import java.time.LocalDate

data class CalendarInfo(
    val id: Long,
    val name: String,
    val accountName: String,
    val accountType: String,
    val deviceColor: Int,
    val color: Int,
    /** False when the account's sync adapter does not download this calendar's events to the device. */
    val synced: Boolean,
    /** True when the user may change events in this calendar (contributor access or higher, not view-only shares). */
    val writable: Boolean = false,
)

data class CalendarEvent(
    val key: String,
    val eventId: Long,
    val calendarId: Long,
    val calendarName: String,
    val title: String,
    val start: Instant,
    val end: Instant,
    val allDay: Boolean,
    /** Inclusive local dates covered by the event. */
    val startDate: LocalDate,
    val endDate: LocalDate,
    val location: String?,
    val description: String?,
    val organizer: String?,
    val color: Int,
    /** Set when this entry is a task drawn on the calendar. */
    val task: TaskItem? = null,
    /** Minutes before the start of the event's own notifications in the calendar; empty uses Caldash's reminder times. */
    val alertMinutes: List<Int> = emptyList(),
) {
    fun occursOn(date: LocalDate): Boolean = !date.isBefore(startDate) && !date.isAfter(endDate)
}

enum class TaskSourceType { GOOGLE, OPEN_TASKS }

data class TaskListInfo(
    /** Globally unique id, prefixed with the source (e.g. "g:abc" or "ot:org.dmfs.tasks:3"). */
    val id: String,
    val title: String,
    val account: String,
    val source: TaskSourceType,
    val color: Int?,
)

data class TaskItem(
    val key: String,
    val listId: String,
    val listTitle: String,
    val rawId: String,
    val title: String,
    val notes: String?,
    val due: LocalDate?,
    val completed: Boolean,
    val completedAt: Instant?,
    val color: Int?,
)

data class DailyForecast(
    val date: LocalDate,
    val min: Double,
    val max: Double,
    val condition: WeatherCondition,
    val precipitationChance: Int?,
)

data class Weather(
    val temperature: Double,
    val condition: WeatherCondition,
    val isDay: Boolean,
    val daily: List<DailyForecast>,
    val fetchedAt: Instant,
)

enum class WeatherCondition { CLEAR, PARTLY_CLOUDY, CLOUDY, FOG, DRIZZLE, RAIN, SNOW, THUNDER }
