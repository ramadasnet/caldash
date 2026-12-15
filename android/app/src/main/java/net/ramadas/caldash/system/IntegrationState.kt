package net.ramadas.caldash.system

import net.ramadas.caldash.data.TaskItem
import net.ramadas.caldash.ui.DashboardRules
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

internal data class IntegrationPresence(val away: Boolean, val resumedAt: Instant? = null) {
    fun permitsReminder(triggerAt: Instant): Boolean =
        !away && (resumedAt == null || !triggerAt.isBefore(resumedAt))

    /**
     * Away can only be left through automation, so turning automation off (or never allowing it)
     * returns to Home at [now] instead of leaving the screen schedule and reminders paused.
     */
    fun withAutomation(allowed: Boolean, now: Instant): IntegrationPresence =
        if (away && !allowed) IntegrationPresence(away = false, resumedAt = now) else this
}

/** A broadcast of [IntegrationReceiver] that Caldash acts on. */
internal enum class IntegrationCommand {
    AWAY, HOME, TASK_REMINDERS;

    companion object {
        /** The command for [action], or null when it is unknown or automation isn't allowed in the settings. */
        fun from(action: String?, automationAllowed: Boolean): IntegrationCommand? {
            if (!automationAllowed) return null
            return when (action) {
                IntegrationReceiver.ACTION_AWAY -> AWAY
                IntegrationReceiver.ACTION_HOME -> HOME
                IntegrationReceiver.ACTION_TASK_REMINDERS -> TASK_REMINDERS
                else -> null
            }
        }
    }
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
