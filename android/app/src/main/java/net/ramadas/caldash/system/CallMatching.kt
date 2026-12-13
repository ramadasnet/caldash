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

    /** Apps where any account can call and choose its own display name, so names don't identify a caller. */
    private val untrustedNameApps = setOf("org.telegram.messenger", "org.telegram.messenger.web")

    /**
     * Phone-number entries match only `tel:` URIs the calling app attaches (the caller person, or the only person
     * in the notification's people list), never free-text names, which a caller can set to any number. Other
     * entries match the caller's display names or app-provided URIs exactly, except in [untrustedNameApps].
     */
    fun callerAllowed(
        allowlist: Set<String>,
        packageName: String,
        names: List<CharSequence?>,
        callerUri: String?,
        peopleUris: List<String?> = emptyList(),
    ): Boolean {
        if (allowlist.isEmpty()) return true
        val uris = listOfNotNull(callerUri, peopleUris.singleOrNull())
        val numbers = uris.filter { stripFormatting(it).startsWith("tel:", ignoreCase = true) }.mapNotNull(::phoneNumber).toSet()
        val labels = (uris + if (packageName in untrustedNameApps) emptyList() else names.filterNotNull())
            .map { stripFormatting(it.toString()) }
            .filter { it.isNotEmpty() }
        return allowlist.any { entry ->
            val allowed = stripFormatting(entry)
            val number = phoneNumber(allowed)
            if (number != null) number in numbers else allowed.isNotEmpty() && labels.any { it.equals(allowed, ignoreCase = true) }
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
