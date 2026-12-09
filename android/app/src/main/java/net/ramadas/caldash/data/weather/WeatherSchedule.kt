package net.ramadas.caldash.data.weather

import java.time.Duration
import java.time.Instant

/**
 * When to ask the weather service again. Requests only happen while the screen is on (the caller
 * pauses otherwise); this decides how long to wait once it is.
 */
object WeatherSchedule {
    /** Successful data is refreshed at most once per hour. */
    val REFRESH: Duration = Duration.ofHours(1)

    /** After a failed request, wait this long before trying again. */
    val RETRY: Duration = Duration.ofMinutes(15)

    /** Cached weather older than this is not shown at all (e.g. after the tablet was off for a day). */
    val MAX_AGE: Duration = Duration.ofHours(6)

    /** The earliest time of the next request, given the last success and the last failure (either may be null). */
    fun nextFetch(lastSuccess: Instant?, lastFailure: Instant?): Instant {
        val afterSuccess = lastSuccess?.plus(REFRESH) ?: Instant.EPOCH
        if (lastFailure == null || (lastSuccess != null && !lastFailure.isAfter(lastSuccess))) return afterSuccess
        return maxOf(afterSuccess, lastFailure.plus(RETRY))
    }
}
