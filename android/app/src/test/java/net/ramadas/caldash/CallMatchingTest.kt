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
    fun matchesWholeCallerNamesAndVerifiedPhoneNumbers() {
        val callers = setOf("Alice", "+1 (555) 123-4567")
        assertTrue(allowed(emptySet(), WHATSAPP))
        assertTrue(allowed(callers, WHATSAPP, names = listOf(null, " alice ")))
        assertTrue(allowed(callers, WHATSAPP, names = listOf("\u200EAlice\u200E")))
        assertTrue(allowed(callers, WHATSAPP, uri = "tel:+15551234567"))
        assertTrue(allowed(callers, WHATSAPP, uri = "tel:%2B15551234567"))
        assertTrue(allowed(callers, WHATSAPP, uri = "TEL:%2B1%20555-123-4567"))
        assertTrue(allowed(callers, WHATSAPP, uri = "\u202Atel:+1\u00A0555-123-4567\u202C"))
        assertFalse(allowed(callers, WHATSAPP, names = listOf("Alice Smith", "1234567")))
        assertFalse(allowed(callers, WHATSAPP))
    }

    @Test
    fun phoneNumberEntriesIgnoreDisplayNames() {
        val callers = setOf("+1 (555) 123-4567")
        assertFalse(allowed(callers, WHATSAPP, names = listOf("+1 555 123 4567", "tel:+15551234567")))
        assertFalse(allowed(callers, SIGNAL, names = listOf("+15551234567"), uri = "tel:+15550000000"))
        assertFalse(allowed(callers, WHATSAPP, uri = "mailto:+15551234567"))
    }

    @Test
    fun telegramIgnoresDisplayNamesAndNeedsANumber() {
        assertFalse(allowed(setOf("Alice"), TELEGRAM, names = listOf("Alice", "Alice")))
        assertFalse(allowed(setOf("Alice"), TELEGRAM, names = listOf("Alice"), people = listOf("tel:15551234567")))
        val callers = setOf("1 (555) 123-4567")
        assertFalse(allowed(callers, TELEGRAM, names = listOf("Alice", "1 (555) 123-4567")))
        assertTrue(allowed(callers, TELEGRAM, names = listOf("Alice"), people = listOf("tel:15551234567")))
        assertFalse(allowed(callers, TELEGRAM, people = listOf("tel:15551234567", "tel:15551230000")))
    }

    private fun allowed(
        callers: Set<String>,
        packageName: String,
        names: List<CharSequence?> = emptyList(),
        uri: String? = null,
        people: List<String?> = emptyList(),
    ) = CallMatching.callerAllowed(callers, packageName, names, uri, people)

    private companion object {
        const val WHATSAPP = "com.whatsapp"
        const val SIGNAL = "org.thoughtcrime.securesms"
        const val TELEGRAM = "org.telegram.messenger"
    }
}
