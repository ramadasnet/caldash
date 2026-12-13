package net.ramadas.caldash

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import net.ramadas.caldash.system.cancelCallAttempts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CallAutoAnswerServiceTest {
    @Test
    fun disconnectCancelsBothAttemptsEvenWhenCleanupRunsInline() {
        val attempts = mutableMapOf<String, Job>()
        val cleanedUp = mutableSetOf<String>()
        val scope = CoroutineScope(Dispatchers.Unconfined)
        val jobs = listOf("first", "second").map { key ->
            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                try {
                    awaitCancellation()
                } finally {
                    cleanedUp.add(key)
                    if (attempts[key] === coroutineContext[Job]) attempts.remove(key)
                }
            }.also { attempts[key] = it }
        }

        cancelCallAttempts(attempts)

        assertTrue(attempts.isEmpty())
        assertTrue(jobs.all { it.isCancelled })
        assertEquals(setOf("first", "second"), cleanedUp)
    }
}
