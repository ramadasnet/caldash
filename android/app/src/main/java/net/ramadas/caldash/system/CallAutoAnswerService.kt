package net.ramadas.caldash.system

import android.annotation.SuppressLint
import android.app.ActivityOptions
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Person
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.os.BundleCompat
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import net.ramadas.caldash.CaldashApp
import net.ramadas.caldash.data.settings.Settings

class CallAutoAnswerService : NotificationListenerService() {
    private val attempts = mutableMapOf<String, Job>()

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val originalAction = sbn.answerAction()
        if (originalAction == null) {
            attempts.remove(sbn.key)?.cancel()
            return
        }
        if (sbn.key in attempts) return
        val container = (application as CaldashApp).container
        var job: Job? = null
        job = container.scope.launch(start = CoroutineStart.LAZY) {
            var sent = false
            try {
                val settings = container.settings.filterNotNull().first()
                if (!settings.autoAnswerEnabled || !container.entitlementFor(settings).unlocked || !sbn.callerAllowed(settings)) {
                    return@launch
                }
                delay(settings.autoAnswerDelaySeconds * 1_000L)
                val current = container.settings.value ?: return@launch
                if (!current.autoAnswerEnabled || !container.entitlementFor(current).unlocked || !hasAccess(this@CallAutoAnswerService)) return@launch
                val active = runCatching { getActiveNotifications(arrayOf(sbn.key)) }.getOrNull()?.singleOrNull() ?: return@launch
                val action = active.answerAction() ?: return@launch
                if (action == originalAction && active.callerAllowed(current)) {
                    sent = runCatching { action.sendAllowingActivityStart() }.isSuccess
                }
            } finally {
                if (!sent && attempts[sbn.key] === job) attempts.remove(sbn.key)
            }
        }
        attempts[sbn.key] = job
        job.start()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        attempts.remove(sbn.key)?.cancel()
    }

    override fun onListenerDisconnected() {
        cancelAttempts()
    }

    override fun onDestroy() {
        cancelAttempts()
        super.onDestroy()
    }

    private fun cancelAttempts() {
        cancelCallAttempts(attempts)
    }

    @SuppressLint("InlinedApi") // CallStyle uses EXTRA_CALL_TYPE on Android 12+, before the key became public.
    private fun StatusBarNotification.answerAction(): PendingIntent? {
        val extras = notification.extras
        val callType = extras.getInt(Notification.EXTRA_CALL_TYPE)
        if (!CallMatching.isIncoming(packageName, notification.category, callType)) return null
        val action = if (callType == Notification.CallStyle.CALL_TYPE_INCOMING) {
            BundleCompat.getParcelable(extras, Notification.EXTRA_ANSWER_INTENT, PendingIntent::class.java)
        } else {
            val actions = notification.actions ?: return null
            actions.getOrNull(CallMatching.answerActionIndex(actions.map { it.title }))?.actionIntent
        }
        return action?.takeIf { it.creatorPackage == packageName }
    }

    private fun StatusBarNotification.callerAllowed(settings: Settings): Boolean {
        val extras = notification.extras
        val caller = BundleCompat.getParcelable(extras, Notification.EXTRA_CALL_PERSON, Person::class.java)
        val people = BundleCompat.getParcelableArrayList(extras, Notification.EXTRA_PEOPLE_LIST, Person::class.java)
        return CallMatching.callerAllowed(
            settings.autoAnswerCallers,
            packageName,
            names = listOf(caller?.name, extras.getCharSequence(Notification.EXTRA_TITLE)),
            callerUri = caller?.uri,
            peopleUris = people.orEmpty().map { it.uri },
        )
    }

    companion object {
        /**
         * Since Android 14, apps targeting API 34+ no longer lend their background activity launch privileges
         * to PendingIntents they send unless they opt in, so answer actions that open the caller's call screen
         * could be silently blocked. Opt in explicitly, as sending a pre-14 PendingIntent did by default.
         */
        @Suppress("DEPRECATION") // MODE_BACKGROUND_ACTIVITY_START_ALLOWED is the only opt-in on Android 14 and 15.
        private fun PendingIntent.sendAllowingActivityStart() {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return send()
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
                ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOW_ALWAYS
            } else {
                ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
            }
            send(ActivityOptions.makeBasic().setPendingIntentBackgroundActivityStartMode(mode).toBundle())
        }

        fun hasAccess(context: Context): Boolean = context.getSystemService(NotificationManager::class.java)
            .isNotificationListenerAccessGranted(ComponentName(context, CallAutoAnswerService::class.java))
    }
}

internal fun cancelCallAttempts(attempts: MutableMap<String, Job>) {
    val pending = attempts.values.toList()
    attempts.clear()
    pending.forEach { it.cancel() }
}
