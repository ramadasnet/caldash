package net.ramadas.caldash

import net.ramadas.caldash.billing.Entitlement
import net.ramadas.caldash.billing.limitedTo
import net.ramadas.caldash.data.CalendarEvent
import net.ramadas.caldash.data.WeatherCondition
import net.ramadas.caldash.data.calendar.CalendarRepository
import net.ramadas.caldash.data.settings.ScreenMode
import net.ramadas.caldash.data.weather.WeatherParser
import net.ramadas.caldash.data.weather.WeatherSchedule
import net.ramadas.caldash.data.weather.WeatherSigner
import net.ramadas.caldash.data.settings.CalendarAlerts
import net.ramadas.caldash.data.settings.ReminderSound
import net.ramadas.caldash.data.settings.Settings
import net.ramadas.caldash.system.DoNotDisturb
import net.ramadas.caldash.system.ReminderPlanner
import net.ramadas.caldash.system.ScreenPolicy
import net.ramadas.caldash.data.TaskItem
import net.ramadas.caldash.data.TaskListInfo
import net.ramadas.caldash.data.TaskSourceType
import net.ramadas.caldash.data.settings.ThemeStyle
import net.ramadas.caldash.data.tasks.GoogleTasksStatus
import net.ramadas.caldash.data.tasks.TaskCleanup
import net.ramadas.caldash.data.tasks.TasksState
import net.ramadas.caldash.ui.DashboardRules
import net.ramadas.caldash.ui.components.periodBarTrailingBudget
import net.ramadas.caldash.ui.views.TimelineLayout
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import net.ramadas.caldash.ui.theme.caldashColors
import net.ramadas.caldash.ui.theme.chip
import net.ramadas.caldash.ui.theme.contrast
import net.ramadas.caldash.ui.theme.filled
import net.ramadas.caldash.ui.theme.legibleContent
import net.ramadas.caldash.ui.theme.legibleOn
import net.ramadas.caldash.ui.theme.onColor
import net.ramadas.caldash.ui.theme.overdueBadge
import net.ramadas.caldash.ui.theme.todayBadge
import net.ramadas.caldash.ui.theme.todayCellOutline
import net.ramadas.caldash.ui.theme.todayCellTint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import okhttp3.HttpUrl.Companion.toHttpUrl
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
    fun nextAlarmRollsOverAtLocalMidnightWhenNoEarlierEvent() {
        val now = at(14, 0, dec7)
        val midnight = at(0, 0, dec7.plusDays(1))
        // Quiet window with screen control or reminders enabled still schedules a midnight rollover.
        assertEquals(midnight, ScreenPolicy.nextAlarm(now, zone, ScreenMode.SMART, emptyList(), false, emptyList()))
        assertEquals(midnight, ScreenPolicy.nextAlarm(now, zone, ScreenMode.ALWAYS_ON, emptyList(), true, listOf(15)))
        // Reminders on with no default times still roll over, so calendar notifications on later days are loaded.
        assertEquals(midnight, ScreenPolicy.nextAlarm(now, zone, ScreenMode.ALWAYS_ON, emptyList(), true, emptyList()))
        // Nothing active -> no alarm.
        assertNull(ScreenPolicy.nextAlarm(now, zone, ScreenMode.ALWAYS_ON, emptyList(), false, listOf(15)))
        // An event earlier today wins over midnight; an event two days out still rolls over at midnight.
        val todayEvent = listOf(timed(at(16, 0, dec7), at(17, 0, dec7)))
        assertEquals(at(15, 30, dec7), ScreenPolicy.nextAlarm(now, zone, ScreenMode.SMART, todayEvent, true, listOf(15)))
        val laterEvent = listOf(timed(at(10, 0, dec7.plusDays(2)), at(11, 0, dec7.plusDays(2))))
        assertEquals(midnight, ScreenPolicy.nextAlarm(now, zone, ScreenMode.SMART, laterEvent, true, listOf(15)))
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
    fun eventNotificationsReplaceDefaultReminderTimes() {
        val own = event("own", t0, t0 + min(60)).copy(alertMinutes = listOf(10, 0))
        val plain = event("plain", t0 + min(120), t0 + min(180))
        val offsets = listOf(60, 5)
        assertEquals(
            listOf("own@10", "own@0", "plain@60", "plain@5"),
            ReminderPlanner.all(listOf(own, plain), offsets).map { it.id }.toList(),
        )
        assertEquals(listOf(0), ReminderPlanner.due(t0, listOf(own), offsets, emptySet()).map { it.minutesBefore })
        // An event's own notification still schedules an alarm when the default times are all removed.
        val zone = ZoneId.of("UTC")
        assertEquals(t0 - min(10), ScreenPolicy.nextAlarm(t0 - min(30), zone, ScreenMode.ALWAYS_ON, listOf(own), true, emptyList()))
        // Multi-day notifications (up to Google Calendar's 4 weeks) fire days before the event.
        val week = 7 * 24 * 60
        val far = event("far", t0 + min(4L * week), t0 + min(4L * week + 60)).copy(alertMinutes = listOf(4 * week))
        assertEquals(listOf("far@${4 * week}"), ReminderPlanner.due(t0, listOf(far), offsets, emptySet()).map { it.id })
        assertTrue(4 * week <= ReminderPlanner.MAX_ALERT_DAYS * 24 * 60)
    }

    @Test
    fun reminderPopupClosesAfterFiveMinutes() {
        val a = event("a", t0, t0 + min(60))
        val shown = ReminderPlanner.queue(t0 - min(30), emptyList(), ReminderPlanner.due(t0 - min(30), listOf(a), listOf(30), emptySet()))
        assertEquals(listOf("a@30"), shown.map { it.id })
        assertEquals(t0 - min(25), ReminderPlanner.expiresAt(shown))
        assertEquals(shown, ReminderPlanner.queue(t0 - min(26), shown, emptyList()))
        assertTrue(ReminderPlanner.queue(t0 - min(25), shown, emptyList()).isEmpty())
    }

    @Test
    fun nextReminderReplacesPopupOnScreen() {
        val a = event("a", t0, t0 + min(60))
        val b = event("b", t0 + min(2), t0 + min(60))
        val first = ReminderPlanner.queue(t0 - min(5), emptyList(), ReminderPlanner.due(t0 - min(5), listOf(a, b), listOf(5), emptySet()))
        assertEquals(listOf("a@5"), first.map { it.id })
        // Two minutes later b's reminder fires and takes over at once, before a's five minutes are up.
        val second = ReminderPlanner.queue(t0 - min(3), first, ReminderPlanner.due(t0 - min(3), listOf(a, b), listOf(5), setOf("a@5")))
        assertEquals(listOf("b@5"), second.map { it.id })
        assertEquals(t0 + min(2), ReminderPlanner.expiresAt(second))
    }

    @Test
    fun queuedReminderGetsItsOwnTimeOnScreen() {
        val a = event("a", t0, t0 + min(60))
        val b = event("b", t0 + min(1), t0 + min(60))
        // At t0-9 a's 10- and 11-minute reminders are both still within grace; only the latest is kept.
        val q = ReminderPlanner.queue(t0 - min(9), emptyList(), ReminderPlanner.due(t0 - min(9), listOf(a, b), listOf(11, 10), emptySet()))
        assertEquals(listOf("a@10", "b@10"), q.map { it.id })
        // Dismissing a shows b, whose five minutes start now.
        val afterDismiss = ReminderPlanner.dismiss(t0 - min(8), q, "a@10")
        assertEquals(listOf("b@10"), afterDismiss.map { it.id })
        assertEquals(t0 - min(3), ReminderPlanner.expiresAt(afterDismiss))
        // Without dismissing, b takes over when a times out.
        val afterTimeout = ReminderPlanner.queue(t0 - min(4), q, emptyList())
        assertEquals(listOf("b@10"), afterTimeout.map { it.id })
        assertEquals(t0 + min(1), ReminderPlanner.expiresAt(afterTimeout))
    }

    @Test
    fun monthCellShowsAllChipsThatFitOrLeavesRoomForMore() {
        // 2 chips of 25 + 2 gap: 52 tall (no gap under the last one).
        assertEquals(2, DashboardRules.chipsShown(2, available = 52f, row = 27f, gap = 2f, moreLine = 16f))
        // A third chip does not fit: show what fits above the "+N more" line, never zero if one fits.
        assertEquals(1, DashboardRules.chipsShown(3, available = 52f, row = 27f, gap = 2f, moreLine = 16f))
        assertEquals(0, DashboardRules.chipsShown(3, available = 30f, row = 27f, gap = 2f, moreLine = 16f))
        assertEquals(0, DashboardRules.chipsShown(0, available = 10f, row = 27f, gap = 2f, moreLine = 16f))
        // Compact layout as before: 60dp, rows of 24 -> two chips, or one plus "+N more".
        assertEquals(2, DashboardRules.chipsShown(2, available = 60f, row = 24f, gap = 2f, moreLine = 16f))
        assertEquals(1, DashboardRules.chipsShown(4, available = 60f, row = 24f, gap = 2f, moreLine = 16f))
    }

    @Test
    fun narrowMonthCellKeepsAtLeastHalfItsHeightForTheDate() {
        assertEquals(24f, DashboardRules.narrowMonthCountHeight(64f, preferred = 24f))
        assertEquals(11f, DashboardRules.narrowMonthCountHeight(22f, preferred = 24f))
    }

    @Test
    fun calendarColoursBecomeLegibleOnDialogs() {
        val white = Color(0xFFFCFCFE)
        val night = Color(0xFF363A47)
        val yellow = Color(0xFFF9D45C)
        // Yellow text on a light dialog is unreadable as is, and gets darkened until it is.
        assertTrue(contrast(yellow, white) < 2f)
        assertTrue(contrast(yellow.legibleOn(white), white) >= 4.5f)
        assertTrue(contrast(yellow.legibleOn(white, 3f), white) >= 3f)
        // On a dark dialog yellow already reads well and stays untouched.
        assertEquals(yellow, yellow.legibleOn(night))
        // Dark navy on a dark dialog gets lightened.
        val navy = Color(0xFF1F2A60)
        assertTrue(contrast(navy.legibleOn(night), night) >= 4.5f)
        // Header text picks whichever of dark/white reads better.
        assertTrue(contrast(yellow.legibleContent(), yellow) >= 4.5f)
        assertTrue(contrast(navy.legibleContent(), navy) >= 4.5f)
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
    fun holidayCalendarsAreDetectedAndSortLast() {
        listOf("Holidays in Germany", "Feiertage in Deutschland", "Jours fériés en France", "Feriados em Portugal", "Días festivos")
            .forEach { assertTrue(CalendarRepository.isHolidayCalendar(it)) }
        listOf("Family", "Work").forEach { assertFalse(CalendarRepository.isHolidayCalendar(it)) }
        assertEquals(
            listOf("Anna", "Family", "Holidays"),
            listOf("Holidays", "Anna", "Family").sortedBy { CalendarRepository.isHolidayCalendar(it) },
        )
    }

    @Test
    fun weatherParsesMultiweatherResponses() {
        val now = """{"provider":"openmeteo","latitude":52.37,"longitude":4.9,"condition":"heavy-rain","isDay":false,
            "temperature":8.4,"feelsLike":5.7,"cloudCover":100,"precipitationProbability":null,"aqi":2}"""
        val forecast = """{"provider":"openmeteo","days":[
            {"date":"2026-12-09","condition":"windy","temperatureMin":4,"temperatureMax":9.5,"cloudCover":10,"precipitationProbability":null,"hours":[]},
            {"date":"2026-12-08","condition":"mostly-clear","temperatureMin":3.2,"temperatureMax":8,"precipitationProbability":20,"hours":[]},
            {"date":"2026-12-10","condition":"sleet","temperatureMin":-1,"temperatureMax":2,"precipitationProbability":80,"hours":[]}]}"""
        val w = WeatherParser.parse(now, forecast, t0)
        assertEquals(8.4, w.temperature, 0.0)
        assertEquals(WeatherCondition.RAIN, w.condition)
        assertFalse(w.isDay)
        assertEquals(t0, w.fetchedAt)
        // Days are sorted; "windy" falls back to the cloud cover.
        assertEquals(listOf("2026-12-08", "2026-12-09", "2026-12-10"), w.daily.map { it.date.toString() })
        assertEquals(listOf(WeatherCondition.PARTLY_CLOUDY, WeatherCondition.CLEAR, WeatherCondition.SNOW), w.daily.map { it.condition })
        assertEquals(listOf(20, null, 80), w.daily.map { it.precipitationChance })
        assertEquals(-1.0, w.daily.last().min, 0.0)
    }

    @Test
    fun weatherRefreshesAtMostHourlyAndRetriesAfterFailures() {
        // Nothing fetched yet: right away.
        assertEquals(Instant.EPOCH, WeatherSchedule.nextFetch(null, null))
        // Fresh data: one hour after it was fetched.
        assertEquals(t0 + min(60), WeatherSchedule.nextFetch(t0, null))
        // A failure without data: retry after 15 minutes.
        assertEquals(t0 + min(15), WeatherSchedule.nextFetch(null, t0))
        // A failed refresh of old data: retry 15 minutes after the failure.
        assertEquals(t0 + min(75), WeatherSchedule.nextFetch(t0, t0 + min(60)))
        // A success after a failure: the failure no longer matters.
        assertEquals(t0 + min(80), WeatherSchedule.nextFetch(t0 + min(20), t0))
    }

    @Test
    fun trialLastsThirtyDays() {
        val install = Instant.parse("2026-12-01T12:00:00Z")
        val end = install + Duration.ofDays(30)
        assertEquals(30, Entitlement.of(false, install, install).trialDaysLeft)
        assertEquals(30, Entitlement.of(false, install, install.plusSeconds(3599)).trialDaysLeft)
        assertEquals(23, Entitlement.of(false, install, install + Duration.ofDays(7)).trialDaysLeft)
        val during = Entitlement.of(false, install, end.minusMillis(1))
        assertTrue(during.unlocked)
        assertEquals(1, during.trialDaysLeft)
        assertFalse(Entitlement.of(false, install, end).unlocked)
        assertEquals(0, Entitlement.of(false, install, end).trialDaysLeft)
        assertTrue(Entitlement.of(true, install, install + Duration.ofDays(365)).unlocked)
    }

    /** The trial used to last 14 days. An install past that gets PRO back, with everything it had selected. */
    @Test
    fun endedFourteenDayTrialResumesUntilDayThirty() {
        val install = Instant.parse("2026-12-01T12:00:00Z")
        val selected = setOf(1L, 2L, 3L)
        val resumed = Entitlement.of(false, install, install + Duration.ofDays(20))
        assertTrue(resumed.trialActive)
        assertEquals(10, resumed.trialDaysLeft)
        assertEquals(selected, selected.limitedTo(resumed, Entitlement.FREE_CALENDARS))
        val ended = Entitlement.of(false, install, install + Duration.ofDays(31))
        assertEquals(setOf(1L), selected.limitedTo(ended, Entitlement.FREE_CALENDARS))
    }

    private val zone = ZoneId.of("Europe/Amsterdam")
    private val dec7 = LocalDate.of(2026, 12, 7)
    private fun at(h: Int, m: Int = 0, day: LocalDate = dec7) = day.atTime(h, m).atZone(zone).toInstant()
    private fun timed(start: Instant, end: Instant) = event("t$start", start, end).copy(
        startDate = start.atZone(zone).toLocalDate(), endDate = end.minusMillis(1).atZone(zone).toLocalDate(),
    )
    private val holiday = event("h", Instant.parse("2026-12-07T00:00:00Z"), Instant.parse("2026-12-08T00:00:00Z"), allDay = true)

    @Test
    fun eventsByDayClipsToTheWindowAndKeepsOrderAtMidnight() {
        val next = dec7.plusDays(1)
        val spanning = timed(at(22, day = dec7.minusDays(1)), at(10, day = dec7.plusDays(5)))
        val late = timed(at(21), at(0, day = next))
        val outside = timed(at(9, day = dec7.plusDays(2)), at(10, day = dec7.plusDays(2)))
        val grouped = DashboardRules.eventsByDay(listOf(holiday, spanning, late, outside), dec7, 2)
        assertEquals(mapOf(dec7 to listOf(holiday, spanning, late), next to listOf(spanning)), grouped)
    }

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
    fun openTasksDueByTodayKeepTodayAfterLastEvent() {
        val events = listOf(timed(at(9), at(10)))
        val tomorrow = dec7.plusDays(1)
        assertEquals(dec7, DashboardRules.effectiveToday(at(18), zone, events, listOf(task("o", dec7.minusDays(2)))))
        assertEquals(dec7, DashboardRules.effectiveToday(at(23), zone, emptyList(), listOf(task("t", dec7))))
        // Done, undated and future tasks still let the dashboard move on.
        val other = listOf(task("d", dec7.minusDays(2), done = true), task("u", null), task("f", tomorrow))
        assertEquals(tomorrow, DashboardRules.effectiveToday(at(18), zone, events, other))
    }

    @Test
    fun newlyConnectedSingleGoogleListIsSelected() {
        val existing = Settings(selectedTaskListIds = setOf("ot:x"))
        assertEquals(setOf("ot:x", "g:1"), existing.withSingleGoogleList(listOf("g:1"), unlocked = true).selectedTaskListIds)
        assertEquals(existing, existing.withSingleGoogleList(listOf("g:1", "g:2"), unlocked = true))
        assertEquals(existing, existing.withSingleGoogleList(listOf("g:1"), unlocked = false))
        assertEquals(setOf("g:1"), Settings().withSingleGoogleList(listOf("g:1"), unlocked = false).selectedTaskListIds)
    }

    @Test
    fun singleGoogleListSelectionIgnoresStaleAccountAndUnconnectedStates() {
        val listA = TaskListInfo("g:a1", "My Tasks", "a@example.com", TaskSourceType.GOOGLE, null)
        val listB = TaskListInfo("g:b1", "My Tasks", "b@example.com", TaskSourceType.GOOGLE, null)
        val openList = TaskListInfo("ot:1", "Local", "", TaskSourceType.OPEN_TASKS, null)
        val connected = TasksState(availableLists = listOf(listA, listB, openList), google = GoogleTasksStatus.CONNECTED)
        val errored = connected.copy(google = GoogleTasksStatus.ERROR)

        assertNull(DashboardRules.freshGoogleListIds(errored, "a@example.com"))
        assertEquals(listOf("g:a1"), DashboardRules.freshGoogleListIds(connected, "a@example.com"))

        // Stale refresh for account A must not write after disconnect or switch to account B.
        val disconnected = Settings(googleTasksAccount = null)
        assertEquals(disconnected, disconnected.withSingleGoogleListFor("a@example.com", listOf("g:a1"), unlocked = false))
        val switchedToB = Settings(googleTasksAccount = "b@example.com")
        assertEquals(switchedToB, switchedToB.withSingleGoogleListFor("a@example.com", listOf("g:a1"), unlocked = false))
        assertEquals(setOf("g:b1"), switchedToB.withSingleGoogleListFor("b@example.com", listOf("g:b1"), unlocked = false).selectedTaskListIds)
    }

    @Test
    fun periodBarTrailingYieldsToTitleAndNavigationControls() {
        // Caldash body (~700px) with 220px nav and 240px title leaves 240px for calendar labels.
        assertEquals(240, periodBarTrailingBudget(totalWidth = 700, navWidth = 220, titleWidth = 240, trailingYields = true))
        // When title and navigation fill the bar, trailing collapses instead of pushing controls off screen.
        assertEquals(0, periodBarTrailingBudget(totalWidth = 420, navWidth = 220, titleWidth = 240, trailingYields = true))
        // Non-yielding trailing (day weather) still reserves minimum width for the title.
        assertEquals(360, periodBarTrailingBudget(totalWidth = 700, navWidth = 220, titleWidth = 0, trailingYields = false, minTitleWidth = 120))
        assertEquals(0, periodBarTrailingBudget(totalWidth = 300, navWidth = 220, titleWidth = 0, trailingYields = false, minTitleWidth = 120))
    }

    @Test
    fun overdueBadgeMaintainsContrastOnSolidChipsAcrossThemes() {
        ThemeStyle.entries.forEach { style ->
            listOf(false, true).forEach { dark ->
                val colors = caldashColors(style, dark)
                val badge = colors.overdueBadge(onSolid = true)
                assertTrue(
                    "Low contrast for $style dark=$dark",
                    contrast(badge.content, badge.background) >= 4.5f,
                )
            }
        }
        // Starlight always renders solid chips; Material tinted task chips stay non-solid.
        assertTrue(caldashColors(ThemeStyle.STARLIGHT, dark = false).chip(Color(0xFF7C5CFC)).solid)
        assertTrue(caldashColors(ThemeStyle.STARLIGHT, dark = true).chip(Color(0xFFA28BFF)).solid)
        assertFalse(caldashColors(ThemeStyle.MATERIAL, dark = false).chip(Color(0xFF2F6F73)).solid)
    }

    @Test
    fun glassTodayAndOverdueMarkersMeetContrastInBothModes() {
        listOf(false, true).forEach { dark ->
            val colors = caldashColors(ThemeStyle.GLASS, dark)
            val today = colors.todayBadge
            val overdue = colors.overdueBadge(onSolid = false)
            assertEquals(1f, today.background.alpha)
            assertEquals(1f, overdue.background.alpha)
            assertTrue(contrast(today.content, today.background) >= 4.5f)
            assertTrue(contrast(overdue.content, overdue.background) >= 4.5f)
            val header = colors.textPrimary.copy(alpha = if (dark) 0.08f else 0.02f).compositeOver(colors.surface)
            assertTrue(contrast(colors.today, header) >= 4.5f)
            (colors.glow + colors.canvas).forEach { backdrop ->
                val panel = colors.card.compositeOver(backdrop)
                val cell = colors.todayCellTint.compositeOver(panel)
                val outline = colors.todayCellOutline.compositeOver(cell)
                assertTrue(contrast(colors.today, panel) >= 4.5f)
                assertTrue(contrast(colors.today, cell) >= 4.5f)
                assertTrue(contrast(outline, cell) >= 3f)
                assertTrue(contrast(outline, panel) >= 3f)
            }
        }
    }

    @Test
    fun popupHeadersUseSolidChipTextWithEnoughContrast() {
        // Google Calendar's event colours, plus extremes.
        val palette = listOf(
            0xFF039BE5, 0xFF7986CB, 0xFF33B679, 0xFF8E24AA, 0xFFE67C73, 0xFFF6BF26, 0xFFF4511E,
            0xFF616161, 0xFF3F51B5, 0xFF0B8043, 0xFFD50000, 0xFFFFFFFF, 0xFF000000, 0xFFFFFF00,
        ).map { Color(it) }
        ThemeStyle.entries.forEach { style ->
            listOf(false, true).forEach { dark ->
                val colors = caldashColors(style, dark)
                palette.forEach { color ->
                    val filled = colors.filled(color)
                    val expectedContent = colors.chip(color, solid = true).let { if (it.solid) it.content else color.onColor() }
                    assertEquals(expectedContent, filled.content)
                    assertTrue("Low contrast for $color in $style dark=$dark", contrast(filled.content, filled.background) >= 4.5f)
                }
            }
        }
        // Google's blue keeps white text like its solid chips; only the fill gets a little darker.
        val blue = caldashColors(ThemeStyle.MATERIAL, dark = false).filled(Color(0xFF039BE5))
        assertEquals(Color.White, blue.content)
        // Translucent Glass chips keep solid popup headers paired with onColor() text.
        val glassLight = caldashColors(ThemeStyle.GLASS, dark = false)
        assertEquals(Color.White, glassLight.filled(glassLight.accent).content)
        val glassDark = caldashColors(ThemeStyle.GLASS, dark = true)
        assertEquals(Color(0xFF1F1F1F), glassDark.filled(Color(0xFFF6BF26)).content)
    }

    @Test
    fun overdueTasksCountWholeDays() {
        assertEquals(1, DashboardRules.overdueDays(task("y", dec7.minusDays(1)), dec7))
        assertEquals(5, DashboardRules.overdueDays(task("o", dec7.minusDays(5)), dec7))
        assertEquals(0, DashboardRules.overdueDays(task("t", dec7), dec7))
        assertEquals(0, DashboardRules.overdueDays(task("d", dec7.minusDays(5), done = true), dec7))
        assertEquals(0, DashboardRules.overdueDays(task("u", null), dec7))
    }

    @Test
    fun scheduleSeparatesOnlyOverdueTasksAndOrdersOldestFirst() {
        val tasks = listOf(
            task("newest", dec7.minusDays(1)), task("due_today", dec7),
            task("oldest", dec7.minusDays(10)), task("undated", null),
            task("middle", dec7.minusDays(2)), task("older", dec7.minusDays(5)),
            task("completed", dec7.minusDays(4), done = true),
        )
        val entries = DashboardRules.tasksAsEvents(tasks, dec7, zone, emptyMap())
        val meeting = event("meeting", at(10), at(11))
        val (other, overdue) = DashboardRules.splitScheduleOverdue(entries + meeting, dec7, dec7)
        assertEquals(listOf("due_today", "undated", "completed"), other.mapNotNull { it.task?.key })
        assertEquals(meeting, other.last())
        assertEquals(listOf("oldest", "older", "middle", "newest"), overdue.mapNotNull { it.task?.key })
    }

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

    @Test
    fun weatherSigningMatchesServerVectors() {
        val token = "test-token-123"
        val ts = 1796755200L
        assertEquals(
            "c04aa27375a7895a24c8f5dc186fba1f802b1359e40a7a60a72c790f78c9cbcb",
            WeatherSigner.sign(token, ts, "GET", "/now?lat=52.37&lon=4.90"),
        )
        assertEquals(
            "60f9d47f86c631ac61e3a432ec6d2c418fb149602764bc9a07c1480b20ccd2e3",
            WeatherSigner.sign(token, ts, "GET", "/forecast?lat=52.37&lon=4.90&days=6"),
        )
        assertEquals(
            "7d182233444522bd8b6fd74b9cbf1f014c1f6e58737b38229c574931c55ef194",
            WeatherSigner.sign(token, ts, "get", "/weather/now?lat=-33.87&lon=151.21"),
        )
    }

    @Test
    fun weatherSigningUsesTheRawPathAndQuery() {
        val url = "https://example.com/weather".toHttpUrl().newBuilder()
            .addPathSegment("now")
            .addQueryParameter("lat", "-33.87")
            .addQueryParameter("lon", "151.21")
            .build()
        assertEquals("/weather/now?lat=-33.87&lon=151.21", WeatherSigner.pathAndQuery(url))
        assertEquals("/weather/now", WeatherSigner.pathAndQuery("https://example.com/weather/now".toHttpUrl()))
    }

    @Test
    fun doNotDisturbWindowWithinOneDay() {
        val (start, end) = 13 * 60 to 15 * 60
        assertFalse(DoNotDisturb.isActive(12 * 60 + 59, start, end))
        assertTrue(DoNotDisturb.isActive(13 * 60, start, end))
        assertTrue(DoNotDisturb.isActive(14 * 60 + 59, start, end))
        assertFalse(DoNotDisturb.isActive(15 * 60, start, end))
    }

    @Test
    fun doNotDisturbWindowCrossesMidnight() {
        val (start, end) = 22 * 60 to 7 * 60
        assertFalse(DoNotDisturb.isActive(21 * 60 + 59, start, end))
        assertTrue(DoNotDisturb.isActive(22 * 60, start, end))
        assertTrue(DoNotDisturb.isActive(23 * 60 + 59, start, end))
        assertTrue(DoNotDisturb.isActive(0, start, end))
        assertTrue(DoNotDisturb.isActive(6 * 60 + 59, start, end))
        assertFalse(DoNotDisturb.isActive(7 * 60, start, end))
        assertFalse(DoNotDisturb.isActive(12 * 60, start, end))
    }

    @Test
    fun doNotDisturbSameStartAndEndCoversTheWholeDay() {
        assertTrue(DoNotDisturb.isActive(0, 8 * 60, 8 * 60))
        assertTrue(DoNotDisturb.isActive(12 * 60, 8 * 60, 8 * 60))
    }

    @Test
    fun doNotDisturbFollowsTheSettingAndLocalTime() {
        val zone = ZoneId.of("Europe/Lisbon")
        val night = Instant.parse("2026-12-07T23:30:00Z") // 23:30 in Lisbon (WET, UTC+0)
        val day = Instant.parse("2026-12-07T10:00:00Z")
        val on = Settings(dndEnabled = true)
        assertTrue(DoNotDisturb.isActive(night, zone, on))
        assertFalse(DoNotDisturb.isActive(day, zone, on))
        assertFalse(DoNotDisturb.isActive(night, zone, Settings()))
        val berlin = ZoneId.of("Europe/Berlin")
        assertTrue(DoNotDisturb.isActive(Instant.parse("2026-12-07T21:30:00Z"), berlin, on)) // 22:30 in Berlin
    }

    @Test
    fun nextAlarmSkipsRemindersInQuietHours() {
        val now = at(14, 0, dec7)
        val e = listOf(timed(at(16, 0, dec7), at(17, 0, dec7)))
        val quietAround1555: (ReminderPlanner.Reminder) -> Boolean = { !it.triggerAt.isBefore(at(15, 50, dec7)) && it.triggerAt.isBefore(at(16, 0, dec7)) }
        // Battery saver wakes at 15:59; the 5-minute reminder at 15:55 is quiet, so no alarm for it.
        assertEquals(at(15, 55, dec7), ScreenPolicy.nextAlarm(now, zone, ScreenMode.BATTERY_SAVER, e, true, listOf(5)))
        assertEquals(at(15, 59, dec7), ScreenPolicy.nextAlarm(now, zone, ScreenMode.BATTERY_SAVER, e, true, listOf(5), quietAround1555))
        // A later reminder outside quiet hours is still scheduled.
        assertEquals(at(15, 45, dec7), ScreenPolicy.nextAlarm(now, zone, ScreenMode.ALWAYS_ON, e, true, listOf(5, 15), quietAround1555))
    }

    @Test
    fun wakeIsDueOnlyRightAfterAnAwakeWindowStarts() {
        val e = listOf(event("a", t0, t0 + min(60)))
        // Smart mode opens its window 30 minutes before the event.
        assertFalse(ScreenPolicy.wakeDue(t0 - min(31), ScreenMode.SMART, e))
        assertTrue(ScreenPolicy.wakeDue(t0 - min(30), ScreenMode.SMART, e))
        assertTrue(ScreenPolicy.wakeDue(t0 - min(29), ScreenMode.SMART, e))
        // A 5-minute reminder alarm inside the window is not a wake alarm.
        assertFalse(ScreenPolicy.wakeDue(t0 - min(5), ScreenMode.SMART, e))
        assertFalse(ScreenPolicy.wakeDue(t0 - min(30), ScreenMode.ALWAYS_ON, e))
    }

    @Test
    fun doNotDisturbClearsRealRemindersButKeepsPreview() {
        val real = ReminderPlanner.Reminder(event("real", t0, t0 + min(60)), 5, t0 - min(5))
        val preview = ReminderPlanner.Reminder(event("preview-1", t0, t0 + min(60)), 5, t0 - min(5), preview = true)
        assertTrue(ReminderPlanner.queue(t0 - min(4), listOf(real), emptyList(), quiet = { true }).isEmpty())
        assertEquals(listOf(preview), ReminderPlanner.queue(t0 - min(4), listOf(preview), emptyList(), quiet = { true }))
        assertTrue(ReminderPlanner.queue(t0, listOf(preview), emptyList(), quiet = { true }).isEmpty())
    }

    @Test
    fun quietHoursApplyPerCalendar() {
        val quietCal = ReminderPlanner.Reminder(event("a", t0, t0 + min(60)), 5, t0 - min(5))
        val loudCal = ReminderPlanner.Reminder(event("b", t0, t0 + min(60)).copy(calendarId = 2), 5, t0 - min(5))
        val q = ReminderPlanner.queue(t0 - min(5), emptyList(), listOf(quietCal, loudCal), quiet = { it.event.calendarId == 1L })
        assertEquals(listOf("b@5"), q.map { it.id })
    }

    @Test
    fun removingQuietHeadRestartsPromotedPopupTimer() {
        val head = ReminderPlanner.Reminder(event("a", t0, t0 + min(60)), 15, t0 - min(15), shownAt = t0 - min(15))
        val next = ReminderPlanner.Reminder(event("b", t0, t0 + min(60)).copy(calendarId = 2), 15, t0 - min(15), shownAt = t0 - min(15))
        val promotedAt = t0 - min(10)
        val promoted = ReminderPlanner.queue(promotedAt, listOf(head, next), emptyList(), quiet = { it.event.calendarId == 1L })
        assertEquals(listOf("b@15"), promoted.map { it.id })
        assertEquals(promotedAt, promoted.first().shownAt)
        val keptHead = ReminderPlanner.queue(t0 - min(12), listOf(head, next), emptyList(), quiet = { it.event.calendarId == 2L })
        assertEquals(listOf("a@15"), keptHead.map { it.id })
        assertEquals(t0 - min(15), keptHead.first().shownAt)
    }

    @Test
    fun calendarAlertsOverrideTheGlobalSettings() {
        val zone = ZoneId.of("Europe/Lisbon")
        val night = Instant.parse("2026-12-07T23:30:00Z")
        val noon = Instant.parse("2026-12-07T12:30:00Z")
        val s = Settings(dndEnabled = true, reminderSoundEnabled = true, reminderSound = ReminderSound.BELL)
            .withCalendarAlerts(2, CalendarAlerts(popup = false, soundEnabled = false, dnd = false))
            .withCalendarAlerts(3, CalendarAlerts(soundEnabled = true, sound = ReminderSound.KALIMBA, dnd = true, dndStartMinute = 12 * 60, dndEndMinute = 13 * 60))
        // Calendar 1 has no overrides and follows the global settings.
        assertTrue(s.popupFor(1))
        assertEquals(ReminderSound.BELL, s.soundFor(1))
        assertTrue(DoNotDisturb.isActive(night, zone, s, 1))
        // Calendar 2 has no popups, no sound and ignores Do not disturb.
        assertFalse(s.popupFor(2))
        assertNull(s.soundFor(2))
        assertFalse(DoNotDisturb.isActive(night, zone, s, 2))
        // Calendar 3 has its own sound and quiet hours.
        assertEquals(ReminderSound.KALIMBA, s.soundFor(3))
        assertFalse(DoNotDisturb.isActive(night, zone, s, 3))
        assertTrue(DoNotDisturb.isActive(noon, zone, s, 3))
        // A selected calendar can have popups while they are off globally, while deselected overrides are ignored.
        val onlyOne = Settings(selectedCalendarIds = setOf(4L), remindersEnabled = false).withCalendarAlerts(4, CalendarAlerts(popup = true))
        assertTrue(onlyOne.anyPopups)
        assertFalse(onlyOne.copy(selectedCalendarIds = emptySet()).anyPopups)
        assertTrue(onlyOne.popupFor(4))
        assertFalse(onlyOne.popupFor(1))
        // Back to all defaults removes the entry.
        assertTrue(s.withCalendarAlerts(2, CalendarAlerts()).calendarAlerts.keys == setOf(3L))
    }

    @Test
    fun taskSourceNeedsGoogleAccountOrReadableOpenTasks() {
        assertFalse(TasksState().hasSource(null))
        assertTrue(TasksState().hasSource("me@example.com"))
        assertFalse(TasksState(openTasksAvailable = true).hasSource(null))
        assertTrue(TasksState(openTasksAvailable = true, openTasksPermission = true).hasSource(null))
    }

    @Test
    fun remindersStopAtFourAndSkipInvalidOrDuplicateMinutes() {
        val d = Settings()
        assertEquals(listOf(60, 30, 5), d.reminderMinutes)
        val four = d.withReminder(15)
        assertEquals(listOf(60, 30, 15, 5), four.reminderMinutes)
        assertEquals(four, four.withReminder(10))
        assertEquals(d, d.withReminder(30))
        assertEquals(d, d.withReminder(0))
        assertEquals(d, d.withReminder(Settings.MAX_REMINDER_MINUTES + 1))
    }
}
