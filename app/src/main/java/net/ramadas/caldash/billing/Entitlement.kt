package net.ramadas.caldash.billing

import java.time.Duration
import java.time.Instant

data class Entitlement(
    val purchased: Boolean,
    val trialEndsAt: Instant,
    val now: Instant,
) {
    val trialActive: Boolean get() = !purchased && now.isBefore(trialEndsAt)
    val unlocked: Boolean get() = purchased || trialActive
    val trialDaysLeft: Int get() = if (!trialActive) 0 else
        ((Duration.between(now, trialEndsAt).toHours() + 23) / 24).toInt().coerceAtLeast(1)

    companion object {
        val TRIAL: Duration = Duration.ofDays(7)
        const val FREE_CALENDARS = 1
        const val FREE_TASK_LISTS = 1

        fun of(purchased: Boolean, firstInstall: Instant, now: Instant = Instant.now()) =
            Entitlement(purchased, firstInstall.plus(TRIAL), now)
    }
}

/** Applies free-tier limits to the user's selection, keeping the earliest-sorted items. */
fun <T : Comparable<T>> Set<T>.limitedTo(entitlement: Entitlement, freeLimit: Int): Set<T> =
    if (entitlement.unlocked) this else sorted().take(freeLimit).toSet()
