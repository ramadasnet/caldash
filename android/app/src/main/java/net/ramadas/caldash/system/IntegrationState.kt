package net.ramadas.caldash.system

import net.ramadas.caldash.data.TaskItem
import net.ramadas.caldash.ui.DashboardRules
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

internal data class IntegrationPresence(val away: Boolean, val resumedAt: Instant? = null) {
    fun permitsReminder(triggerAt: Instant): Boolean =
        !away && (resumedAt == null || !triggerAt.isBefore(resumedAt))
}

internal data class TaskReminder(val tasks: List<TaskItem>, val expiresAt: Instant) {
    fun remainsVisible(now: Instant, eventReminderDue: Boolean): Boolean =
        !eventReminderDue && now.isBefore(expiresAt)

    companion object {
        fun create(tasks: List<TaskItem>, now: Instant, today: LocalDate): TaskReminder? {
            val overdue = tasks.distinctBy { it.key }.filter { DashboardRules.overdueDays(it, today) > 0 }.sortedBy { it.due }
            if (overdue.isEmpty()) return null
            return TaskReminder(overdue, now.plus(Duration.ofMinutes(30)))
        }
    }
}
