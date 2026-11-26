package mobos.kiosk.core

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import mobos.kiosk.ui.HostActivity

/**
 * After a reboot or after we updated ourselves: re-apply security, restart the watchdog, and
 * open the kiosk. On owner phones the kiosk is also the HOME screen, so it opens anyway; this is
 * a second safety net (and the only way for non-owner test phones).
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        EventLog.init(context)
        EventLog.add("boot", intent.action ?: "?")
        try {
            Hardening.applyAll(context)
            WatchdogJob.schedule(context)
            if (DeviceOwner.isOwner(context)) {
                context.startActivity(Intent(context, HostActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        } catch (e: Throwable) {
            EventLog.error("boot", "start failed", e)
        }
    }
}
