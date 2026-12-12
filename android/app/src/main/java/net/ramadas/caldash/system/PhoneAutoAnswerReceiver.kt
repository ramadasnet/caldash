package net.ramadas.caldash.system

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.telecom.TelecomManager
import android.telephony.TelephonyManager
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import net.ramadas.caldash.CaldashApp

class PhoneAutoAnswerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return
        if (intent.getStringExtra(TelephonyManager.EXTRA_STATE) != TelephonyManager.EXTRA_STATE_RINGING) {
            attempt?.cancel()
            return
        }
        if (attempt?.isActive == true || !hasPermissions(context)) return

        val result = goAsync()
        val container = (context.applicationContext as CaldashApp).container
        attempt = container.scope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                val settings = withTimeoutOrNull(2_000) { container.settings.filterNotNull().first() } ?: return@launch
                if (!settings.autoAnswerEnabled || !container.entitlementFor(settings).unlocked || settings.autoAnswerCallers.isNotEmpty()) return@launch
                delay(settings.autoAnswerDelaySeconds * 1_000L)
                val current = container.settings.value ?: return@launch
                if (!current.autoAnswerEnabled || !container.entitlementFor(current).unlocked || current.autoAnswerCallers.isNotEmpty()) return@launch
                answerIfRinging(context)
            } finally {
                result.finish()
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun answerIfRinging(context: Context) {
        if (context.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED ||
            context.checkSelfPermission(Manifest.permission.ANSWER_PHONE_CALLS) != PackageManager.PERMISSION_GRANTED
        ) return
        runCatching {
            if (context.getSystemService(TelephonyManager::class.java)?.callState == TelephonyManager.CALL_STATE_RINGING) {
                context.getSystemService(TelecomManager::class.java)?.acceptRingingCall()
            }
        }
    }

    companion object {
        private var attempt: Job? = null
        val permissions = arrayOf(Manifest.permission.READ_PHONE_STATE, Manifest.permission.ANSWER_PHONE_CALLS)

        fun hasPermissions(context: Context) =
            permissions.all { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
    }
}
