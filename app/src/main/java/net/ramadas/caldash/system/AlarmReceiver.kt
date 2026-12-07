package net.ramadas.caldash.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import net.ramadas.caldash.CaldashApp

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as CaldashApp
        val pending = goAsync()
        app.container.coordinator.onAlarm { pending.finish() }
    }

    companion object {
        const val ACTION_TICK = "net.ramadas.caldash.TICK"
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in HANDLED) return
        // Touching the container starts the coordinator, which reschedules alarms.
        (context.applicationContext as CaldashApp).container.coordinator.start()
    }

    private companion object {
        val HANDLED = setOf(
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_TIME_CHANGED,
        )
    }
}
