package net.ramadas.caldash

import net.ramadas.caldash.data.settings.DashboardView
import net.ramadas.caldash.demo.DemoAgenda
import net.ramadas.caldash.demo.DemoOptions
import net.ramadas.caldash.ui.DashboardRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class DemoAgendaTest {
    private val zone = ZoneId.of("Europe/Amsterdam")
    private val today = LocalDate.of(2026, 12, 20)
    private val afternoon = today.atTime(16, 0).atZone(zone).toInstant()

    @Test
    fun samplesBelongToTheSampleCalendarsAndLists() {
        val demo = DemoAgenda(DemoOptions(), afternoon, zone)
        val calendarIds = demo.calendars.map { it.id }.toSet()
        val listIds = demo.taskLists.map { it.id }.toSet()
        assertTrue(demo.events.all { it.calendarId in calendarIds })
        assertTrue(demo.tasks.all { it.listId in listIds })
        assertEquals(calendarIds, demo.settings.selectedCalendarIds)
        assertEquals(listIds, demo.settings.selectedTaskListIds)
        assertEquals(6, demo.weather.daily.size)
        assertEquals(today, demo.weather.daily.first().date)
    }

    @Test
    fun demoSettingsFollowTheOptionsAndShowNoReminders() {
        val demo = DemoAgenda(DemoOptions(view = DashboardView.MONTH), afternoon, zone)
        assertEquals(DashboardView.MONTH, demo.settings.defaultView)
        assertFalse(demo.settings.remindersEnabled)
        assertFalse(demo.settings.tasksOnCalendar)
        assertTrue(demo.settings.debugForcePro)
    }

    @Test
    fun defaultDemoStaysOnTodayWhileAnEventIsAhead() {
        val demo = DemoAgenda(DemoOptions(), afternoon, zone)
        assertTrue(demo.events.any { it.occursOn(today) && it.end.isAfter(afternoon) })
        assertEquals(today, DashboardRules.effectiveToday(afternoon, zone, demo.events))
    }

    @Test
    fun overdueDemoKeepsTodayOnlyBecauseOfTheOverdueTask() {
        val demo = DemoAgenda(DemoOptions(overdueToday = true), afternoon, zone)
        assertTrue(demo.settings.tasksOnCalendar)
        val todays = demo.events.filter { it.occursOn(today) }
        assertTrue(todays.isNotEmpty())
        assertTrue(todays.none { it.end.isAfter(afternoon) })
        assertTrue(demo.tasks.any { !it.completed && it.due != null && it.due!!.isBefore(today) })
        // Today's events are over, so without the tasks the dashboard would already show tomorrow.
        assertEquals(today.plusDays(1), DashboardRules.effectiveToday(afternoon, zone, demo.events))
        assertEquals(today, DashboardRules.effectiveToday(afternoon, zone, demo.events, demo.tasks))
    }

    @Test
    fun allDayEventsCoverTheirDays() {
        val demo = DemoAgenda(DemoOptions(), Instant.parse("2026-12-20T10:00:00Z"), zone)
        val lake = demo.events.single { it.title == "Weekend at the lake" }
        assertEquals(today.plusDays(5), lake.startDate)
        assertEquals(today.plusDays(7), lake.endDate)
    }
}
