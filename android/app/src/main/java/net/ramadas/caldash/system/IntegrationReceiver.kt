package net.ramadas.caldash.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import net.ramadas.caldash.CaldashApp

/**
 * Home, Away and task reminder broadcasts from automation apps. The receiver is exported, so any
 * installed app can send them; they are ignored unless "Allow automation" is on in the settings.
 */
class IntegrationReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val coordinator = (context.applicationContext as CaldashApp).container.coordinator
        val pending = goAsync()
        coordinator.onIntegration(intent.action) { pending.finish() }
    }

    companion object {
        const val ACTION_AWAY = "net.ramadas.caldash.ACTION_AWAY"
        const val ACTION_HOME = "net.ramadas.caldash.ACTION_HOME"
        const val ACTION_TASK_REMINDERS = "net.ramadas.caldash.ACTION_TASK_REMINDERS"
    }
}
