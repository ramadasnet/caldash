package net.ramadas.caldash

import android.app.Notification
import android.app.Notification.CallStyle
import net.ramadas.caldash.data.settings.Settings
import net.ramadas.caldash.system.CallMatching
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CallMatchingTest {
    @Test
    fun autoAnswerStartsOffWithThreeSecondDelay() {
        assertFalse(Settings().autoAnswerEnabled)
        assertEquals(3, Settings().autoAnswerDelaySeconds)
        assertTrue(Settings().autoAnswerCallers.isEmpty())
    }

    @Test
    fun recognizesCallStyleAndLegacyCallNotificationsFromSupportedApps() {
        assertTrue(CallMatching.isIncoming("com.whatsapp", null, CallStyle.CALL_TYPE_INCOMING))
        assertTrue(CallMatching.isIncoming("org.thoughtcrime.securesms", Notification.CATEGORY_CALL, CallStyle.CALL_TYPE_UNKNOWN))
        assertTrue(CallMatching.isIncoming("com.google.android.apps.tachyon", Notification.CATEGORY_CALL, CallStyle.CALL_TYPE_UNKNOWN))
        assertFalse(CallMatching.isIncoming("example.app", Notification.CATEGORY_CALL, CallStyle.CALL_TYPE_INCOMING))
        assertFalse(CallMatching.isIncoming("com.whatsapp", Notification.CATEGORY_MESSAGE, CallStyle.CALL_TYPE_UNKNOWN))
        assertFalse(CallMatching.isIncoming("com.whatsapp", Notification.CATEGORY_MISSED_CALL, CallStyle.CALL_TYPE_UNKNOWN))
        assertFalse(CallMatching.isIncoming("com.whatsapp", Notification.CATEGORY_CALL, CallStyle.CALL_TYPE_ONGOING))
        assertFalse(CallMatching.isIncoming("com.whatsapp", Notification.CATEGORY_CALL, CallStyle.CALL_TYPE_SCREENING))
    }

    @Test
    fun selectsOnlyExplicitAnswerActions() {
        assertEquals(1, CallMatching.answerActionIndex(listOf("Decline", " Answer video call ", "Message")))
        assertEquals(0, CallMatching.answerActionIndex(listOf("ACCEPTER", "Refuser")))
        assertEquals(-1, CallMatching.answerActionIndex(listOf("Decline", "Call back", "Answer with message", null)))
    }

    @Test
    fun matchesWholeCallerNamesAndFormattedPhoneNumbers() {
        val callers = setOf("Alice", "+1 (555) 123-4567")
        assertTrue(CallMatching.callerAllowed(emptySet(), null))
        assertTrue(CallMatching.callerAllowed(callers, null, " alice "))
        assertTrue(CallMatching.callerAllowed(callers, "tel:+15551234567"))
        assertTrue(CallMatching.callerAllowed(callers, "tel:%2B15551234567"))
        assertTrue(CallMatching.callerAllowed(callers, "TEL:%2B1%20555-123-4567"))
        assertTrue(CallMatching.callerAllowed(callers, "\u202A+1\u00A0555-123-4567\u202C"))
        assertTrue(CallMatching.callerAllowed(callers, "\u200EAlice\u200E"))
        assertFalse(CallMatching.callerAllowed(callers, null, "Alice Smith", "1234567"))
        assertFalse(CallMatching.callerAllowed(callers, null))
    }

    @Test
    fun matchesTelegramNumberWhenOnlyTheNotificationPeopleListContainsIt() {
        val callers = setOf("1 (555) 123-4567")
        assertFalse(CallMatching.callerAllowed(callers, "Alice", null, "Alice"))
        assertTrue(CallMatching.callerAllowed(callers, "Alice", null, "Alice", peopleUris = listOf("tel:15551234567")))
        assertFalse(CallMatching.callerAllowed(
            callers, "Alice", null, "Alice", peopleUris = listOf("tel:15551234567", "tel:15551230000"),
        ))
    }
}
