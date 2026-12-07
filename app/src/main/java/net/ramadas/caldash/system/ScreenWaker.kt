package net.ramadas.caldash.system

import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import net.ramadas.caldash.R

class CaldashAdminReceiver : DeviceAdminReceiver()

/** Turns the physical screen on (wake lock) and off (device admin lock), when allowed. */
class ScreenWaker(private val context: Context) {
    private val power = context.getSystemService(PowerManager::class.java)
    private val dpm = context.getSystemService(DevicePolicyManager::class.java)
    private val admin = ComponentName(context, CaldashAdminReceiver::class.java)

    val isInteractive: Boolean get() = power.isInteractive

    @Suppress("DEPRECATION")
    fun wakeScreen() {
        if (power.isInteractive) return
        // SCREEN_BRIGHT + ACQUIRE_CAUSES_WAKEUP needs TURN_SCREEN_ON on Android 14+.
        runCatching {
            power.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP or PowerManager.ON_AFTER_RELEASE,
                "caldash:wake",
            ).acquire(10_000)
        }
    }

    fun canTurnOff(): Boolean = dpm.isAdminActive(admin)

    fun turnOff(): Boolean {
        if (!canTurnOff() || !power.isInteractive) return false
        return runCatching { dpm.lockNow(); true }.getOrDefault(false)
    }

    fun adminRequestIntent(): Intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
        .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, admin)
        .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, context.getString(R.string.device_admin_description))

    fun removeAdmin() {
        runCatching { dpm.removeActiveAdmin(admin) }
    }
}
