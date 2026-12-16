package net.ramadas.caldash

import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import net.ramadas.caldash.data.TaskItem
import net.ramadas.caldash.data.settings.Settings
import net.ramadas.caldash.system.IntegrationCommand
import net.ramadas.caldash.system.IntegrationPresence
import net.ramadas.caldash.system.IntegrationReceiver
import net.ramadas.caldash.system.TaskReminder
import net.ramadas.caldash.system.withinOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

class IntegrationTest {
    private val now = Instant.parse("2026-12-07T10:00:00Z")
    private val today = LocalDate.of(2026, 12, 7)

    private fun task(key: String, due: LocalDate?, completed: Boolean = false) = TaskItem(
        key = key, listId = "list", listTitle = "Tasks", rawId = key, title = key, notes = null,
        due = due, completed = completed, completedAt = null, color = null,
    )

    @Test
    fun awaySuppressesRemindersAndHomeDoesNotReplayMissedReminders() {
        val beforeHome = now.minusSeconds(30)
        assertTrue(IntegrationPresence(away = false).permitsReminder(beforeHome))
        assertFalse(IntegrationPresence(away = true).permitsReminder(beforeHome))
        val home = IntegrationPresence(away = false, resumedAt = now)
        assertFalse(home.permitsReminder(beforeHome))
        assertTrue(home.permitsReminder(now))
        assertTrue(home.permitsReminder(now.plusSeconds(30)))
    }

    @Test
    fun broadcastsAreIgnoredUnlessAutomationIsAllowed() {
        assertFalse(Settings().allowAutomation)
        val actions = listOf(
            IntegrationReceiver.ACTION_AWAY to IntegrationCommand.AWAY,
            IntegrationReceiver.ACTION_HOME to IntegrationCommand.HOME,
            IntegrationReceiver.ACTION_TASK_REMINDERS to IntegrationCommand.TASK_REMINDERS,
        )
        for ((action, command) in actions) {
            assertNull(IntegrationCommand.from(action, automationAllowed = false))
            assertEquals(command, IntegrationCommand.from(action, automationAllowed = true))
        }
        assertNull(IntegrationCommand.from("net.ramadas.caldash.ACTION_OTHER", automationAllowed = true))
        assertNull(IntegrationCommand.from(null, automationAllowed = true))
    }

    @Test
    fun turningAutomationOffLeavesAwayWithoutReplayingMissedReminders() {
        val away = IntegrationPresence(away = true)
        assertEquals(away, away.withAutomation(allowed = true, now = now))
        val left = away.withAutomation(allowed = false, now = now)
        assertEquals(IntegrationPresence(away = false, resumedAt = now), left)
        assertFalse(left.permitsReminder(now.minusSeconds(1)))
        val home = IntegrationPresence(away = false)
        assertEquals(home, home.withAutomation(allowed = false, now = now))
    }

    @Test
    fun popupListsOnlyIncompleteOverdueTasksOldestFirst() {
        val oldest = task("oldest", today.minusDays(7))
        val recent = task("recent", today.minusDays(1))
        val tasks = listOf(
            recent, task("done", today.minusDays(1), completed = true), task("today", today),
            task("future", today.plusDays(1)), task("undated", null), oldest,
        )
        assertEquals(listOf(oldest, recent), TaskReminder.create(tasks, now, today)?.tasks)
    }

    @Test
    fun popupDeduplicatesTasksByKey() {
        val fresh = task("dup", today.minusDays(2))
        val stale = task("dup", today.minusDays(5))
        val completedFresh = task("done-dup", today.minusDays(1), completed = true)
        val incompleteStale = task("done-dup", today.minusDays(1), completed = false)
        assertEquals(
            listOf(fresh),
            TaskReminder.create(listOf(fresh, stale, completedFresh, incompleteStale), now, today)?.tasks,
        )
    }

    @Test
    fun noPopupForEmptyInputOrNoOverdueTasks() {
        assertNull(TaskReminder.create(emptyList(), now, today))
        assertNull(TaskReminder.create(listOf(task("today", today)), now, today))
    }

    @Test
    fun popupClosesAtThirtyMinutesOrWhenNextEventReminderIsDue() {
        val popup = requireNotNull(TaskReminder.create(listOf(task("overdue", today.minusDays(1))), now, today))
        val expiresAt = now.plus(Duration.ofMinutes(30))
        assertTrue(popup.remainsVisible(expiresAt.minusMillis(1), eventReminderDue = false))
        assertFalse(popup.remainsVisible(expiresAt, eventReminderDue = false))
        assertFalse(popup.remainsVisible(now.plusSeconds(1), eventReminderDue = true))
    }

    @Test
    fun homeReloadFallsBackToCachedEventsWhenSlowOrFailing() = runBlocking {
        assertEquals("fresh", withinOrNull(1_000) { "fresh" })
        assertNull(withinOrNull<String>(50) { awaitCancellation() })
        var error: Exception? = null
        assertNull(withinOrNull<String>(1_000, onError = { error = it }) { throw IllegalStateException("no calendar") })
        assertNotNull(error)
    }
}
