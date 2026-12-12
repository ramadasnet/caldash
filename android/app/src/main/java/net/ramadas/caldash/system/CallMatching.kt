package net.ramadas.caldash.system

import android.app.Notification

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

    fun isIncoming(packageName: String, category: String?, callType: Int): Boolean =
        packageName in supportedApps && when (callType) {
            Notification.CallStyle.CALL_TYPE_INCOMING -> true
            Notification.CallStyle.CALL_TYPE_UNKNOWN -> category == Notification.CATEGORY_CALL
            else -> false
        }

    fun answerActionIndex(labels: List<CharSequence?>): Int =
        labels.indexOfFirst { it?.toString()?.trim()?.lowercase() in answerLabels }

    fun callerAllowed(allowlist: Set<String>, vararg callers: CharSequence?): Boolean =
        allowlist.isEmpty() || callers.filterNotNull().any { caller ->
            val value = caller.toString().trim()
            allowlist.any { entry ->
                val number = phoneNumber(entry)
                value.isNotEmpty() && (value.equals(entry.trim(), ignoreCase = true) || (number != null && phoneNumber(value) == number))
            }
        }

    private fun phoneNumber(value: String): String? {
        val trimmed = value.trim().removePrefix("tel:")
        return trimmed.filterNot { it.isWhitespace() || it in "-()." }
            .takeIf { it.isNotEmpty() && it.removePrefix("+").isNotEmpty() && it.removePrefix("+").all { c -> c in '0'..'9' } }
    }
}
