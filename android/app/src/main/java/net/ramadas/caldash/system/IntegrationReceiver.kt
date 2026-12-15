package net.ramadas.caldash.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import net.ramadas.caldash.CaldashApp

class IntegrationReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val coordinator = (context.applicationContext as CaldashApp).container.coordinator
        when (intent.action) {
            ACTION_AWAY -> coordinator.onAway()
            ACTION_HOME -> {
                val pending = goAsync()
                coordinator.onHome { pending.finish() }
            }
            ACTION_TASK_REMINDERS -> {
                val pending = goAsync()
                coordinator.onTaskReminders { pending.finish() }
            }
        }
    }

    companion object {
        const val ACTION_AWAY = "net.ramadas.caldash.ACTION_AWAY"
        const val ACTION_HOME = "net.ramadas.caldash.ACTION_HOME"
        const val ACTION_TASK_REMINDERS = "net.ramadas.caldash.ACTION_TASK_REMINDERS"
    }
}
