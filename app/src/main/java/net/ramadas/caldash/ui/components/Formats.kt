package net.ramadas.caldash.ui.components

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.runtime.staticCompositionLocalOf
import net.ramadas.caldash.R
import net.ramadas.caldash.data.CalendarEvent
import net.ramadas.caldash.data.settings.TemperatureUnit
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAccessor
import java.util.Locale
import kotlin.math.roundToInt

/** Locale- and 12/24h-aware formatting shared by all views. */
class Formats(private val context: Context) {
    val locale: Locale = context.resources.configuration.locales[0] ?: Locale.getDefault()
    val zone: ZoneId get() = ZoneId.systemDefault()
    val is24h: Boolean = DateFormat.is24HourFormat(context)

    private fun best(skeleton: String) = DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale)

    private val timeFmt = best(if (is24h) "Hm" else "hma")
    private val clockFmt = if (is24h) best("Hm") else DateTimeFormatter.ofPattern("h:mm", locale)
    private val ampmFmt = DateTimeFormatter.ofPattern("a", locale)
    val fullDate = best("EEEEdMMMM")
    val monthYear = best("MMMMy")
    val weekdayShort = best("EEE")
    val weekdayLong = best("EEEE")
    val dayMonth = best("dMMM")
    val dayMonthFull = best("dMMMM")
    val dayMonthLong = best("EEEEdMMMMy")

    fun time(i: Instant): String = timeFmt.format(i.atZone(zone))
    fun time(t: LocalTime): String = timeFmt.format(t)
    fun clock(i: Instant): String = clockFmt.format(i.atZone(zone))
    fun amPm(i: Instant): String? = if (is24h) null else ampmFmt.format(i.atZone(zone))
    fun format(f: DateTimeFormatter, t: TemporalAccessor): String = f.format(t).replaceFirstChar { it.titlecase(locale) }

    fun eventTime(e: CalendarEvent, on: LocalDate? = null): String {
        if (e.allDay) return context.getString(R.string.all_day)
        val sameDay = e.startDate == e.endDate
        return when {
            sameDay -> "${time(e.start)} – ${time(e.end)}"
            on != null && on != e.startDate && on != e.endDate -> context.getString(R.string.all_day)
            on != null && on == e.endDate && on != e.startDate -> context.getString(R.string.until_time, time(e.end))
            on != null && on == e.startDate -> context.getString(R.string.from_time, time(e.start))
            else -> "${format(dayMonth, e.start.atZone(zone))} ${time(e.start)} – ${format(dayMonth, e.end.atZone(zone))} ${time(e.end)}"
        }
    }

    fun eventDetailsTime(e: CalendarEvent): String {
        if (e.allDay) {
            return if (e.startDate == e.endDate) format(dayMonthLong, e.startDate)
            else "${format(dayMonthLong, e.startDate)} – ${format(dayMonthLong, e.endDate)}"
        }
        return if (e.startDate == e.endDate) "${format(dayMonthLong, e.startDate)} · ${time(e.start)} – ${time(e.end)}"
        else "${format(dayMonthLong, e.startDate)} ${time(e.start)} – ${format(dayMonthLong, e.endDate)} ${time(e.end)}"
    }

    fun relativeDay(date: LocalDate, today: LocalDate): String = when (date) {
        today -> context.getString(R.string.today)
        today.plusDays(1) -> context.getString(R.string.tomorrow)
        today.minusDays(1) -> context.getString(R.string.yesterday)
        else -> format(fullDate, date)
    }

    fun temperature(celsius: Double, unit: TemperatureUnit): String {
        val v = if (unit == TemperatureUnit.FAHRENHEIT) celsius * 9 / 5 + 32 else celsius
        return "${v.roundToInt()}°"
    }
}

val LocalFormats = staticCompositionLocalOf<Formats> { error("Formats not provided") }
