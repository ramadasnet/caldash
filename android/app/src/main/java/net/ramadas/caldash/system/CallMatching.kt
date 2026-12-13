package net.ramadas.caldash.system

import android.app.Notification
import java.util.Locale

internal object CallMatching {
    private val supportedApps = setOf(
        "com.whatsapp", "com.whatsapp.w4b", "org.thoughtcrime.securesms", "com.google.android.apps.tachyon",
        "com.google.android.apps.meetings", "org.telegram.messenger", "org.telegram.messenger.web",
    )

    private val answerLabels = setOf(
        "answer", "accept", "answer call", "accept call", "answer video call", "answer voice call",
        "annehmen", "abheben", "accepteren", "opnemen", "répondre", "accepter", "responder",
        "aceptar", "atender", "aceitar",
    )

    private val percentEncoded = Regex("%([0-9A-Fa-f]{2})")

    fun isIncoming(packageName: String, category: String?, callType: Int): Boolean =
        packageName in supportedApps && when (callType) {
            Notification.CallStyle.CALL_TYPE_INCOMING -> true
            Notification.CallStyle.CALL_TYPE_UNKNOWN -> category == Notification.CATEGORY_CALL
            else -> false
        }

    fun answerActionIndex(labels: List<CharSequence?>): Int =
        labels.indexOfFirst { it?.toString()?.trim()?.lowercase(Locale.ROOT) in answerLabels }

    fun callerAllowed(allowlist: Set<String>, vararg callers: CharSequence?, peopleUris: List<String?> = emptyList()): Boolean {
        val listedNumber = peopleUris.singleOrNull()?.takeIf { it.startsWith("tel:", ignoreCase = true) }
        return allowlist.isEmpty() || (callers.asSequence() + listedNumber).filterNotNull().any { caller ->
            val value = stripFormatting(caller.toString())
            allowlist.any { entry ->
                val allowed = stripFormatting(entry)
                val number = phoneNumber(allowed)
                value.isNotEmpty() && (value.equals(allowed, ignoreCase = true) || (number != null && phoneNumber(value) == number))
            }
        }
    }

    private fun stripFormatting(value: String): String =
        value.filterNot { it.category == CharCategory.FORMAT }.trim()

    private fun phoneNumber(value: String): String? {
        val stripped = stripFormatting(value)
        val raw = if (stripped.startsWith("tel:", ignoreCase = true)) {
            percentEncoded.replace(stripped.substring(4)) { it.groupValues[1].toInt(16).toChar().toString() }
        } else {
            stripped
        }
        return raw.filterNot { it.isWhitespace() || it in "-()." || it.category == CharCategory.FORMAT }
            .takeIf { it.isNotEmpty() && it.removePrefix("+").isNotEmpty() && it.removePrefix("+").all { c -> c in '0'..'9' } }
    }
}
