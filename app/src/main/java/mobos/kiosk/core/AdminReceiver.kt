package mobos.kiosk.core

import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.os.PersistableBundle
import mobos.kiosk.ui.HostActivity

/**
 * The "device admin" Android talks to. QR setup makes this component the Device Owner.
 *
 * Settings can be baked into the setup QR (tools/make_qr.py --mode/--policy-url/...). Android
 * hands them to us as the "admin extras bundle". Keys we read: see [applyExtras].
 */
class AdminReceiver : DeviceAdminReceiver() {

    override fun onProfileProvisioningComplete(context: Context, intent: Intent) {
        EventLog.init(context)
        EventLog.add("setup", "provisioning complete")
        applyExtras(context, extrasFrom(intent))
        Hardening.applyAll(context)
        WatchdogJob.schedule(context)
        try {
            context.startActivity(Intent(context, HostActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
            // Android 10+ may block starting activities here; the kiosk opens as the home screen anyway.
        }
    }

    override fun onEnabled(context: Context, intent: Intent) {
        EventLog.init(context)
        EventLog.add("setup", "device admin enabled")
    }

    companion object {
        fun extrasFrom(intent: Intent?): PersistableBundle? = try {
            @Suppress("DEPRECATION")
            intent?.getParcelableExtra(DevicePolicyManager.EXTRA_PROVISIONING_ADMIN_EXTRAS_BUNDLE) as? PersistableBundle
        } catch (_: Exception) { null }

        /**
         * Reads settings from the setup QR. All optional:
         *   policy_url, update_url, mode, language, device_name, shop_name, upi_id, setup_pin_hash
         */
        fun applyExtras(ctx: Context, b: PersistableBundle?) {
            if (b == null) return
            val p = Prefs(ctx)
            b.getString("policy_url")?.takeIf { it.startsWith("https://") }?.let { p.policyUrl = it }
            b.getString("update_url")?.takeIf { it.startsWith("https://") }?.let { p.updateUrl = it }
            b.getString("mode")?.let { p.mode = it }
            b.getString("language")?.let { p.language = it }
            b.getString("device_name")?.let { p.deviceName = it }
            b.getString("shop_name")?.let { p.shopName = it }
            b.getString("upi_id")?.let { p.upiId = it }
            b.getString("setup_pin_hash")?.takeIf { it.startsWith("pbkdf2:") }?.let { p.pinHash = it }
            EventLog.add("setup", "applied QR settings: ${b.keySet().sorted().joinToString()}")
        }
    }
}
