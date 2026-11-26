package mobos.kiosk.core

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller

/** Hears how a self-update install went. On success Android restarts us via MY_PACKAGE_REPLACED. */
class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        EventLog.init(context)
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: ""
        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                // Only happens on NON-owner test phones: show Android's "Update app?" screen.
                EventLog.add("update", "needs user confirmation")
                @Suppress("DEPRECATION")
                val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                if (confirm != null) try {
                    context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (_: Exception) { }
            }
            PackageInstaller.STATUS_SUCCESS -> EventLog.add("update", "installed")
            else -> {
                EventLog.add("update", "install failed: status $status $msg")
                Hardening.applyAll(context) // put "no installs" back
            }
        }
        java.io.File(context.cacheDir, "update.apk").takeIf { status != PackageInstaller.STATUS_PENDING_USER_ACTION }?.delete()
    }
}
