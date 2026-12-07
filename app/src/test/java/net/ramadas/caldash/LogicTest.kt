package net.ramadas.caldash

import net.ramadas.caldash.billing.Entitlement
import net.ramadas.caldash.data.CalendarEvent
import net.ramadas.caldash.data.WeatherCondition
import net.ramadas.caldash.data.calendar.CalendarRepository
import net.ramadas.caldash.data.settings.ScreenMode
import net.ramadas.caldash.data.weather.WeatherParser
import net.ramadas.caldash.system.ReminderPlanner
import net.ramadas.caldash.system.ScreenPolicy
import net.ramadas.caldash.data.TaskItem
import net.ramadas.caldash.data.tasks.TaskCleanup
import net.ramadas.caldash.ui.DashboardRules
import net.ramadas.caldash.ui.views.TimelineLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class LogicTest {
    private val t0 = Instant.parse("2026-12-07T10:00:00Z")
    private fun min(m: Long) = Duration.ofMinutes(m)

    private fun event(key: String, start: Instant, end: Instant, allDay: Boolean = false) = CalendarEvent(
        key = key, eventId = 1, calendarId = 1, calendarName = "c", title = key, start = start, end = end,
        allDay = allDay, startDate = LocalDate.of(2026, 12, 7), endDate = LocalDate.of(2026, 12, 7),
        location = null, description = null, organizer = null, color = 0,
    )

    @Test
    fun smartModeWakesThirtyMinutesAroundEvents() {
        val e = listOf(event("a", t0, t0 + min(60)))
        val old = t0 - min(300)
        assertFalse(ScreenPolicy.shouldBeAwake(t0 - min(31), ScreenMode.SMART, e, old))
        assertTrue(ScreenPolicy.shouldBeAwake(t0 - min(30), ScreenMode.SMART, e, old))
        assertTrue(ScreenPolicy.shouldBeAwake(t0 + min(89), ScreenMode.SMART, e, old))
        assertFalse(ScreenPolicy.shouldBeAwake(t0 + min(90), ScreenMode.SMART, e, old))
        assertEquals(t0 - min(30), ScreenPolicy.nextWake(t0 - min(100), ScreenMode.SMART, e))
    }

    @Test
    fun interactionKeepsScreenOnAndAllDayEventsAreIgnored() {
        val allDay = listOf(event("x", t0 - min(600), t0 + min(600), allDay = true))
        assertTrue(ScreenPolicy.shouldBeAwake(t0, ScreenMode.SMART, allDay, t0 - min(29)))
        assertFalse(ScreenPolicy.shouldBeAwake(t0, ScreenMode.SMART, allDay, t0 - min(30)))
        assertFalse(ScreenPolicy.shouldBeAwake(t0, ScreenMode.BATTERY_SAVER, allDay, t0 - min(3)))
        assertTrue(ScreenPolicy.shouldBeAwake(t0, ScreenMode.ALWAYS_ON, emptyList(), null))
        assertNull(ScreenPolicy.nextWake(t0, ScreenMode.SMART, allDay))
    }

    @Test
    fun batterySaverUsesOneMinuteWindows() {
        val e = listOf(event("a", t0, t0 + min(10)))
        assertFalse(ScreenPolicy.shouldBeAwake(t0 - min(2), ScreenMode.BATTERY_SAVER, e, null))
        assertTrue(ScreenPolicy.shouldBeAwake(t0 - min(1), ScreenMode.BATTERY_SAVER, e, null))
        assertFalse(ScreenPolicy.shouldBeAwake(t0 + min(11), ScreenMode.BATTERY_SAVER, e, null))
    }

    @Test
    fun remindersFireOnceWithinGrace() {
        val e = listOf(event("a", t0, t0 + min(60)))
        val offsets = listOf(60, 30, 5)
        val due = ReminderPlanner.due(t0 - min(30), e, offsets, emptySet())
        assertEquals(listOf(30), due.map { it.minutesBefore })
        assertTrue(ReminderPlanner.due(t0 - min(30), e, offsets, due.map { it.id }.toSet()).isEmpty())
        // Past the grace period nothing is shown.
        assertTrue(ReminderPlanner.due(t0 - min(27), e, offsets, emptySet()).isEmpty())
        assertEquals(t0 - min(5), ReminderPlanner.next(t0 - min(29), e, offsets))
    }

    @Test
    fun overlappingEventsShareColumnsPerCluster() {
        val a = event("a", t0, t0 + min(60))
        val b = event("b", t0 + min(30), t0 + min(90))
        val c = event("c", t0 + min(65), t0 + min(80))
        val d = event("d", t0 + min(120), t0 + min(150))
        val placed = TimelineLayout.place(listOf(d, c, b, a), { it.start }, { it.end }).associateBy { it.item.key }
        assertEquals(0, placed.getValue("a").column)
        assertEquals(1, placed.getValue("b").column)
        assertEquals(0, placed.getValue("c").column) // reuses a's column after it ends
        assertEquals(2, placed.getValue("a").columns)
        assertEquals(1, placed.getValue("d").columns)
    }

    @Test
    fun allDayDatesUseUtcAndExclusiveEnd() {
        val zone = ZoneId.of("America/Los_Angeles")
        val (s, e) = CalendarRepository.eventDates(
            Instant.parse("2026-12-07T00:00:00Z"), Instant.parse("2026-12-09T00:00:00Z"), true, zone,
        )
        assertEquals(LocalDate.of(2026, 12, 7), s)
        assertEquals(LocalDate.of(2026, 12, 8), e)
        val (ts, te) = CalendarRepository.eventDates(
            Instant.parse("2026-12-07T20:00:00Z"), Instant.parse("2026-12-08T08:00:00Z"), false, zone,
        )
        assertEquals(ts, te) // ends exactly at local midnight -> same day only
    }

    @Test
    fun weatherParsesCaldashAndOpenMeteoSchemas() {
        val caldash = WeatherParser.parse(
            """{"current":{"temperature":12.4,"code":61,"isDay":false},
               "daily":[{"date":"2026-12-08","min":3,"max":9.5,"condition":"partly-cloudy","precipitationChance":20}]}""",
        )
        assertEquals(12.4, caldash.temperature, 0.0)
        assertEquals(WeatherCondition.RAIN, caldash.condition)
        assertFalse(caldash.isDay)
        assertEquals(WeatherCondition.PARTLY_CLOUDY, caldash.daily.single().condition)

        val openMeteo = WeatherParser.parse(
            """{"current":{"temperature_2m":-1.0,"weather_code":71,"is_day":1},
               "daily":{"time":["2026-12-07","2026-12-08"],"weather_code":[0,95],
               "temperature_2m_max":[2,4],"temperature_2m_min":[-3,-1]}}""",
        )
        assertEquals(WeatherCondition.SNOW, openMeteo.condition)
        assertEquals(listOf(WeatherCondition.CLEAR, WeatherCondition.THUNDER), openMeteo.daily.map { it.condition })
    }

    @Test
    fun trialLastsSevenDays() {
        val install = Instant.parse("2026-12-01T12:00:00Z")
        val during = Entitlement.of(false, install, install + Duration.ofDays(6))
        assertTrue(during.unlocked)
        assertEquals(1, during.trialDaysLeft)
        assertFalse(Entitlement.of(false, install, install + Duration.ofDays(7)).unlocked)
        assertTrue(Entitlement.of(true, install, install + Duration.ofDays(30)).unlocked)
    }

    private val zone = ZoneId.of("Europe/Amsterdam")
    private val dec7 = LocalDate.of(2026, 12, 7)
    private fun at(h: Int, m: Int = 0, day: LocalDate = dec7) = day.atTime(h, m).atZone(zone).toInstant()
    private fun timed(start: Instant, end: Instant) = event("t$start", start, end).copy(
        startDate = start.atZone(zone).toLocalDate(), endDate = end.minusMillis(1).atZone(zone).toLocalDate(),
    )
    private val holiday = event("h", Instant.parse("2026-12-07T00:00:00Z"), Instant.parse("2026-12-08T00:00:00Z"), allDay = true)

    @Test
    fun dashboardMovesToTomorrowAfterLastEventEnds() {
        val events = listOf(timed(at(9), at(10)), timed(at(17), at(18, 30)))
        assertEquals(dec7, DashboardRules.effectiveToday(at(18, 29), zone, events))
        assertEquals(dec7.plusDays(1), DashboardRules.effectiveToday(at(18, 30), zone, events))
        assertEquals(dec7.plusDays(1), DashboardRules.effectiveToday(at(8), zone, emptyList()))
    }

    @Test
    fun allDayEventsKeepTodayUntilNinePm() {
        assertEquals(dec7, DashboardRules.effectiveToday(at(20, 59), zone, listOf(holiday)))
        assertEquals(dec7.plusDays(1), DashboardRules.effectiveToday(at(21), zone, listOf(holiday)))
        // A timed event ending after 21:00 still wins.
        val late = listOf(holiday, timed(at(20), at(22)))
        assertEquals(dec7, DashboardRules.effectiveToday(at(21, 30), zone, late))
        // An event running past midnight keeps today.
        assertEquals(dec7, DashboardRules.effectiveToday(at(23), zone, listOf(timed(at(22), at(1, 0, dec7.plusDays(1))))))
    }

    private fun task(id: String, due: LocalDate?, done: Boolean = false, completedAt: Instant? = null) = TaskItem(
        key = id, listId = "l", listTitle = "House", rawId = id, title = id, notes = null,
        due = due, completed = done, completedAt = completedAt, color = null,
    )

    @Test
    fun tasksBeyondHorizonAreHiddenAndUndatedComeFirst() {
        val tasks = listOf(
            task("far", dec7.plusDays(31)), task("soon", dec7.plusDays(2)), task("undated", null),
            task("edge", dec7.plusDays(30)), task("overdue", dec7.minusDays(3)), task("done", null, done = true),
        )
        val shown = DashboardRules.visibleTasks(tasks, dec7, 30).map { it.key }
        assertEquals(listOf("undated", "overdue", "soon", "edge", "done"), shown)
    }

    @Test
    fun tasksLandOnTheFocusDayWhenUndatedOrOverdue() {
        val focus = dec7.plusDays(1)
        assertEquals(focus, DashboardRules.taskDate(task("u", null), focus, zone))
        assertEquals(focus, DashboardRules.taskDate(task("o", dec7.minusDays(2)), focus, zone))
        assertEquals(dec7.plusDays(5), DashboardRules.taskDate(task("f", dec7.plusDays(5)), focus, zone))
        assertEquals(dec7.minusDays(2), DashboardRules.taskDate(task("d", dec7.minusDays(2), done = true), focus, zone))
        assertEquals(dec7, DashboardRules.taskDate(task("c", null, done = true, completedAt = at(10)), focus, zone))
    }

    @Test
    fun cleanupDeletesOnlyOldUndatedCompletedTasksAndProtectsParents() {
        val cutoff = at(12)
        val old = at(11)
        fun cand(id: String, parent: String? = null, done: Boolean = true, due: Boolean = false, at: Instant? = old) =
            TaskCleanup.Candidate(id, parent, done, due, at)
        val tasks = listOf(
            cand("old"), cand("recent", at = at(13)), cand("dated", due = true), cand("open", done = false),
            cand("noTime", at = null),
            cand("parentOk"), cand("childOk", parent = "parentOk"),
            cand("parentKept"), cand("childOpen", parent = "parentKept", done = false),
        )
        val result = TaskCleanup.deletable(tasks, cutoff)
        assertEquals(setOf("old", "parentOk", "childOk"), result.toSet())
        assertTrue(result.indexOf("childOk") < result.indexOf("parentOk"))
    }
}
