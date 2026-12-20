package net.ramadas.caldash.data.calendar

import android.Manifest
import android.accounts.Account
import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import net.ramadas.caldash.data.CalendarEvent
import net.ramadas.caldash.data.CalendarInfo
import net.ramadas.caldash.data.observeChanges
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

class CalendarRepository(private val context: Context) {
    private val resolver = context.contentResolver

    /** Sample calendars and events of the debug demo mode, shown instead of the device's. */
    @Volatile private var demo: Pair<List<CalendarInfo>, List<CalendarEvent>>? = null

    fun startDemo(calendars: List<CalendarInfo>, events: List<CalendarEvent>) {
        demo = calendars to events
    }

    fun hasPermission(): Boolean = demo != null ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    /** Emits whenever the calendar provider reports a change. */
    val changes: Flow<Unit> = resolver.observeChanges(CalendarContract.CONTENT_URI)

    suspend fun loadCalendars(colorOverrides: Map<Long, Int>): List<CalendarInfo> = withContext(Dispatchers.IO) {
        demo?.let { (calendars, _) -> return@withContext calendars }
        if (!hasPermission()) return@withContext emptyList()
        val projection = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
            CalendarContract.Calendars.ACCOUNT_NAME,
            CalendarContract.Calendars.CALENDAR_COLOR,
            CalendarContract.Calendars.ACCOUNT_TYPE,
            CalendarContract.Calendars.SYNC_EVENTS,
            CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL,
        )
        val result = mutableListOf<CalendarInfo>()
        // List every calendar, not only those marked visible in another calendar app:
        // Caldash keeps its own selection, and unsynced ones can be enabled from settings.
        runCatching {
            resolver.query(
                CalendarContract.Calendars.CONTENT_URI, projection, null, null,
                "${CalendarContract.Calendars.ACCOUNT_NAME} ASC, ${CalendarContract.Calendars.CALENDAR_DISPLAY_NAME} ASC",
            )?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getLong(0)
                    val deviceColor = if (c.isNull(3)) DEFAULT_COLOR else c.getInt(3) or 0xFF000000.toInt()
                    result += CalendarInfo(
                        id = id,
                        name = c.getString(1).orEmpty().ifBlank { c.getString(2).orEmpty() },
                        accountName = c.getString(2).orEmpty(),
                        accountType = c.getString(4).orEmpty(),
                        deviceColor = deviceColor,
                        color = colorOverrides[id] ?: deviceColor,
                        synced = c.isNull(5) || c.getInt(5) == 1,
                        writable = !c.isNull(6) && c.getInt(6) >= CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR,
                    )
                }
            }
        }
        result.sortedBy { isHolidayCalendar(it.name) }
    }

    fun hasWritePermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CALENDAR) == PackageManager.PERMISSION_GRANTED

    /**
     * Turns on event sync for [calendar] (the same switch as "Sync" in Google Calendar)
     * and asks the account's sync adapter to download its events right away.
     */
    suspend fun enableSync(calendar: CalendarInfo): Boolean = withContext(Dispatchers.IO) {
        if (!hasWritePermission()) return@withContext false
        val values = ContentValues().apply { put(CalendarContract.Calendars.SYNC_EVENTS, 1) }
        val uri = ContentUris.withAppendedId(CalendarContract.Calendars.CONTENT_URI, calendar.id)
        val updated = runCatching { resolver.update(uri, values, null, null) > 0 }.getOrDefault(false)
        if (updated) requestSync(calendar)
        updated
    }

    fun requestSync(calendar: CalendarInfo) {
        if (calendar.accountName.isBlank() || calendar.accountType == CalendarContract.ACCOUNT_TYPE_LOCAL) return
        val extras = Bundle().apply {
            putBoolean(ContentResolver.SYNC_EXTRAS_MANUAL, true)
            putBoolean(ContentResolver.SYNC_EXTRAS_EXPEDITED, true)
        }
        runCatching {
            ContentResolver.requestSync(Account(calendar.accountName, calendar.accountType), CalendarContract.AUTHORITY, extras)
        }
    }

    suspend fun loadEvents(
        from: LocalDate,
        toExclusive: LocalDate,
        calendars: List<CalendarInfo>,
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<CalendarEvent> = withContext(Dispatchers.IO) {
        demo?.let { (_, events) ->
            val ids = calendars.mapTo(mutableSetOf()) { it.id }
            return@withContext events.filter { it.calendarId in ids && it.endDate >= from && it.startDate < toExclusive }
        }
        if (!hasPermission() || calendars.isEmpty()) return@withContext emptyList()
        val byId = calendars.associateBy { it.id }
        val begin = from.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = toExclusive.atStartOfDay(zone).toInstant().toEpochMilli()
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, begin)
            ContentUris.appendId(it, end)
        }.build()
        val projection = arrayOf(
            CalendarContract.Instances._ID,
            CalendarContract.Instances.EVENT_ID,
            CalendarContract.Instances.CALENDAR_ID,
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY,
            CalendarContract.Instances.EVENT_LOCATION,
            CalendarContract.Instances.DESCRIPTION,
            CalendarContract.Instances.ORGANIZER,
            CalendarContract.Instances.STATUS,
            CalendarContract.Instances.SELF_ATTENDEE_STATUS,
        )
        val selection = "${CalendarContract.Instances.CALENDAR_ID} IN (${calendars.joinToString(",") { it.id.toString() }})"
        val events = mutableListOf<CalendarEvent>()
        runCatching {
            resolver.query(uri, projection, selection, null, "${CalendarContract.Instances.BEGIN} ASC")?.use { c ->
                while (c.moveToNext()) {
                    val status = if (c.isNull(10)) -1 else c.getInt(10)
                    val selfStatus = if (c.isNull(11)) -1 else c.getInt(11)
                    if (status == CalendarContract.Events.STATUS_CANCELED) continue
                    if (selfStatus == CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED) continue
                    val calendar = byId[c.getLong(2)] ?: continue
                    val startMs = c.getLong(4)
                    val endMs = if (c.isNull(5)) startMs else c.getLong(5)
                    val allDay = c.getInt(6) == 1
                    val startInstant = Instant.ofEpochMilli(startMs)
                    val endInstant = Instant.ofEpochMilli(maxOf(endMs, startMs))
                    val (startDate, endDate) = eventDates(startInstant, endInstant, allDay, zone)
                    events += CalendarEvent(
                        key = "${c.getLong(1)}_${startMs}_${c.getLong(0)}",
                        eventId = c.getLong(1),
                        calendarId = calendar.id,
                        calendarName = calendar.name,
                        title = c.getString(3).orEmpty().trim(),
                        start = startInstant,
                        end = endInstant,
                        allDay = allDay,
                        startDate = startDate,
                        endDate = endDate,
                        location = c.getString(7)?.trim()?.takeIf { it.isNotEmpty() },
                        description = c.getString(8)?.trim()?.takeIf { it.isNotEmpty() },
                        organizer = c.getString(9)?.takeIf { it.isNotBlank() },
                        color = calendar.color,
                    )
                }
            }
        }
        events.sortedWith(compareBy({ it.startDate }, { !it.allDay }, { it.start }, { it.title }))
    }

    /**
     * Adds each event's own notification times (pop-up and alarm reminders, not email or SMS).
     * The provider stores calendar default notifications as reminder rows too, and [changes] fires
     * when a sync updates them, so no polling is needed.
     */
    suspend fun withAlerts(events: List<CalendarEvent>): List<CalendarEvent> = withContext(Dispatchers.IO) {
        if (demo != null) return@withContext events
        val ids = events.filter { it.task == null && !it.allDay }.map { it.eventId }.distinct()
        if (ids.isEmpty()) return@withContext events
        val methods = listOf(
            CalendarContract.Reminders.METHOD_DEFAULT, CalendarContract.Reminders.METHOD_ALERT, CalendarContract.Reminders.METHOD_ALARM,
        )
        val minutes = mutableMapOf<Long, MutableSet<Int>>()
        // Chunked so weeks of events never build an oversized query.
        ids.chunked(ALERT_QUERY_CHUNK).forEach { chunk ->
            val selection = "${CalendarContract.Reminders.EVENT_ID} IN (${chunk.joinToString(",")}) AND " +
                "${CalendarContract.Reminders.METHOD} IN (${methods.joinToString(",")}) AND ${CalendarContract.Reminders.MINUTES} >= 0"
            runCatching {
                resolver.query(
                    CalendarContract.Reminders.CONTENT_URI,
                    arrayOf(CalendarContract.Reminders.EVENT_ID, CalendarContract.Reminders.MINUTES),
                    selection, null, null,
                )?.use { c -> while (c.moveToNext()) minutes.getOrPut(c.getLong(0)) { mutableSetOf() } += c.getInt(1) }
            }
        }
        events.map { e -> minutes[e.eventId]?.let { e.copy(alertMinutes = it.sortedDescending()) } ?: e }
    }

    companion object {
        const val DEFAULT_COLOR = 0xFF2F6F73.toInt()
        private const val ALERT_QUERY_CHUNK = 500
        private val HOLIDAY_WORDS = listOf("holiday", "feiertag", "feestdag", "férié", "ferie", "festivo", "festività", "feriado")

        /** Holiday calendars (by name, in the supported languages) are listed after all other calendars. */
        fun isHolidayCalendar(name: String): Boolean = name.lowercase().let { n -> HOLIDAY_WORDS.any { it in n } }

        /**
         * All-day instants are stored at UTC midnight; timed events use the device zone.
         * Returned end date is inclusive.
         */
        fun eventDates(start: Instant, end: Instant, allDay: Boolean, zone: ZoneId): Pair<LocalDate, LocalDate> =
            if (allDay) {
                val s = start.atZone(ZoneOffset.UTC).toLocalDate()
                val e = end.atZone(ZoneOffset.UTC).toLocalDate().minusDays(1)
                s to maxOf(s, e)
            } else {
                val s = start.atZone(zone).toLocalDate()
                // An event ending exactly at midnight does not occupy the next day.
                val e = end.minusMillis(1).atZone(zone).toLocalDate()
                s to maxOf(s, e)
            }
    }
}
